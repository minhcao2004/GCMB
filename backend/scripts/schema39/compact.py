"""Build the V83 prototype in the dedicated local PostgreSQL cluster."""

import argparse
import json
import os
from pathlib import Path
import re
import subprocess


NATIVE = set("""
    attendance attendance_issue attendance_period bank_transaction
    booking booking_charge branch_manager_assignment business_adjustment cash_closing_handover
    cash_closing_report cash_drawer_funding daily_cash_closing deposit deposit_entry employee
    employee_assignment employee_pay_rate fb_order financial_account financial_entry financial_period
    financial_transaction order_line payment payroll_period room room_allocation scheduled_shift
    shift_assignment shift_cash_dispatch shift_cash_handover stock_balance stock_movement user_account
""".split())

GROUPS = {
    "administration_records": """
        branch role permission role_permission auth_rate_limit attachment room_type price_rule
        combo combo_item room_operating_status_history operating_policy audit_event auth_token
    """.split(),
    "booking_records": """
        booking_event booking_hourly_meter booking_combo_item bill bill_line payment_request
        refund_request checkout_cash_reclassification tax_invoice_request tax_invoice_read
    """.split(),
    "inventory_records": """
        unit inventory_item menu_item room_qr_session stock_receipt stock_receipt_line asset_category
        equipment_asset_code_counter asset asset_incident asset_incident_progress asset_repair asset_transfer
    """.split(),
    "workforce_records": """
        shift_template employee_attendance_closing branch_employee_pay_rate payroll_setting
        payroll_calendar_year payroll_calendar branch_payroll_submission payroll_entry payroll_component
        salary_advance advance_application salary_payment salary_payment_evidence salary_payment_batch
        salary_payment_batch_evidence
    """.split(),
    "finance_records": """
        cash_reconciliation cash_closing_evidence cash_closing_report_revision cash_closing_revision_evidence
        cash_closing_notification cash_drawer_remittance
        finance_fund_transfer finance_expense_category finance_expense_request finance_attachment
        finance_request_history finance_expense_allocation finance_recurring_expense
        finance_recurring_expense_period finance_recurring_expense_notice finance_request_stock_receipt
        fund_transfer expense expense_line expense_category expense_approval expense_evidence
        expense_payment export_job source_import_batch source_import_record
    """.split(),
}

CATALOG = """
SET search_path TO pg_catalog;
WITH relations AS (
  SELECT c.oid, c.relname AS name, c.relkind AS kind FROM pg_class c
  JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='gcmb' AND c.relkind IN ('r','v')
), details AS (
  SELECT t.name,
    (SELECT jsonb_agg(jsonb_build_object('name',a.attname, 'type',format_type(a.atttypid,a.atttypmod),
      'required',a.attnotnull, 'generated',a.attgenerated, 'identity',a.attidentity,
      'expression',pg_get_expr(d.adbin,d.adrelid)) ORDER BY a.attnum)
     FROM pg_attribute a LEFT JOIN pg_attrdef d ON d.adrelid=a.attrelid AND d.adnum=a.attnum
     WHERE a.attrelid=t.oid AND a.attnum>0 AND NOT a.attisdropped) AS columns,
    ARRAY(SELECT jsonb_build_object('name',k.conname,'kind',k.contype,'definition',pg_get_constraintdef(k.oid),
      'reference',r.name,'delete',k.confdeltype,'update',k.confupdtype,'match',k.confmatchtype,
      'validated',k.convalidated,'deferrable',k.condeferrable,'deferred',k.condeferred,
      'delete_columns',k.confdelsetcols,
      'columns',ARRAY(SELECT a.attname FROM unnest(k.conkey) WITH ORDINALITY f(num,pos)
                     JOIN pg_attribute a ON a.attrelid=t.oid AND a.attnum=f.num ORDER BY f.pos),
      'ref_columns',ARRAY(SELECT a.attname FROM unnest(k.confkey) WITH ORDINALITY f(num,pos)
                         JOIN pg_attribute a ON a.attrelid=r.oid AND a.attnum=f.num ORDER BY f.pos))
      FROM pg_constraint k LEFT JOIN relations r ON r.oid=k.confrelid
      WHERE k.conrelid=t.oid ORDER BY k.conname) AS constraints,
    ARRAY(SELECT jsonb_build_object('name',c.relname,'definition',pg_get_indexdef(i.indexrelid),
      'unique',i.indisunique,'valid',i.indisvalid,'immediate',i.indimmediate,
      'nulls_equal',i.indnullsnotdistinct,'expressions',i.indexprs IS NOT NULL)
      FROM pg_index i JOIN pg_class c ON c.oid=i.indexrelid
      WHERE i.indrelid=t.oid ORDER BY c.relname) AS indexes,
    ARRAY(SELECT jsonb_build_object('name',tgr.tgname,'type',tgr.tgtype,'enabled',tgr.tgenabled,
      'function',p.proname,'schema',n.nspname,'has_condition',tgr.tgqual IS NOT NULL,'args',tgr.tgnargs)
      FROM pg_trigger tgr JOIN pg_proc p ON p.oid=tgr.tgfoid JOIN pg_namespace n ON n.oid=p.pronamespace
      WHERE tgr.tgrelid=t.oid AND NOT tgr.tgisinternal ORDER BY tgr.tgname) AS triggers
  FROM relations t WHERE t.kind='r'
)
SELECT jsonb_build_object(
  'tables',(SELECT jsonb_object_agg(name,to_jsonb(details)-'name') FROM details),
  'views',(SELECT jsonb_object_agg(v.name,jsonb_build_object('sql',pg_get_viewdef(v.oid),
     'dependencies',ARRAY(SELECT DISTINCT dep.name FROM pg_rewrite rw JOIN pg_depend d
        ON d.classid='pg_rewrite'::regclass AND d.objid=rw.oid AND d.refclassid='pg_class'::regclass
        JOIN relations dep ON dep.oid=d.refobjid AND dep.kind='v' AND dep.oid<>v.oid
        WHERE rw.ev_class=v.oid))) FROM relations v WHERE v.kind='v'),
  'functions',ARRAY(SELECT jsonb_build_object('sql',pg_get_functiondef(p.oid),
      'tables',array_agg(DISTINCT t.name)) FROM pg_proc p JOIN pg_depend d
        ON d.classid='pg_proc'::regclass AND d.objid=p.oid AND d.refclassid='pg_class'::regclass
      JOIN relations t ON t.oid=d.refobjid AND t.kind='r' GROUP BY p.oid),
  'version',(SELECT version FROM public.flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1),
  'port',inet_server_port(),'database',current_database(),'data_dir',current_setting('data_directory'));
"""

GUARD = """
DO $$ BEGIN
  IF current_database() <> 'gcmb_schema39' OR inet_server_port() <> 55439
     OR current_setting('data_directory') NOT LIKE '%/schema39-lab/pgdata' THEN
    RAISE EXCEPTION 'Expected the isolated schema39 database and cluster';
  END IF;
END $$;
"""

IMMUTABLE = {
    "reject_history_mutation", "retain_till_report_history", "retain_employee_closing",
}
FK_ACTIONS = {"a": "NO ACTION", "r": "RESTRICT", "c": "CASCADE", "n": "SET NULL", "d": "SET DEFAULT"}
TOKEN = re.compile(r"'(?:''|[^'])*'|\"(?:\"\"|[^\"])*\"|[a-zA-Z_][a-zA-Z_0-9$]*")


def identifier(value):
    return '"' + value.replace('"', '""') + '"'


def literal(value):
    return "'" + value.replace("'", "''") + "'"


def relation(name):
    return "gcmb." + identifier(name)


def rewrite(expression, columns):
    return TOKEN.sub(lambda token: identifier(columns[token[0].strip('"')])
                     if token[0].strip('"') in columns else token[0], expression)


def check_catalog(catalog, *, port=55439, database="gcmb_schema39", data_dir=None):
    grouped = [table for tables in GROUPS.values() for table in tables]
    expected = NATIVE | set(grouped)
    expected_directory = (Path(catalog["data_dir"]).resolve() == Path(data_dir).resolve()
                          if data_dir is not None else
                          catalog["data_dir"].replace("\\", "/").endswith("/schema39-lab/pgdata"))
    if catalog["port"] != port or catalog["database"] != database or not expected_directory:
        raise ValueError(f"Expected {database} in its isolated cluster on port {port}")
    if len(expected) != 112 or len(grouped) != 78 or len(NATIVE) + len(GROUPS) != 39:
        raise ValueError("The map must cover 112 logical tables with 39 physical tables")
    actual = set(catalog["tables"])
    if catalog["version"] != "83" or actual != expected:
        raise ValueError(f"Expected V83's 112-table schema. Missing {expected - actual}; extra {actual - expected}")


def physical_mapping(tables):
    mapping = {name: (name, {column["name"]: column["name"] for column in table["columns"]})
               for name, table in tables.items()}
    for group, names in GROUPS.items():
        for sequence, name in enumerate(names, 1):
            mapping[name] = (group, {column["name"]: f"t{sequence}_{column['name']}"
                                     for column in tables[name]["columns"]})
    return mapping


def guard_for(name, table, marker, columns):
    mandatory = [f"{identifier(columns[col['name']])} IS NOT NULL" for col in table["columns"]
                 if col["required"] and col["name"] != marker]
    optional_fields = [identifier(columns[col["name"]]) for col in table["columns"]
                       if not col["generated"] and col["name"] != marker]
    key = identifier(columns[marker])
    constraints = [f"CONSTRAINT {identifier(name + '_typed_fields')} CHECK ({key} IS NOT NULL"
                   f" OR num_nonnulls({', '.join(optional_fields)}) = 0)"] if optional_fields else []
    if mandatory:
        constraints.append(f"CONSTRAINT {identifier(name + '_required_fields')} CHECK ("
                           f"{key} IS NULL OR ({' AND '.join(mandatory)}))")
    for constraint in table["constraints"]:
        if constraint["kind"] == "c":
            check = constraint["definition"].removeprefix("CHECK (").removesuffix(")")
            constraints.append(f"CONSTRAINT {identifier(constraint['name'])} CHECK ("
                               f"{key} IS NULL OR ({rewrite(check, columns)}))")
        elif constraint["kind"] not in {"p", "u", "f", "n"}:
            raise ValueError(f"Unsupported moved constraint on {name}: {constraint}")
        if not constraint["validated"]:
            raise ValueError(f"Unvalidated moved constraint on {name}: {constraint['name']}")
    return constraints


def restore_foreign_key(name, constraint, mapping):
    source, source_columns = mapping[name]
    target, target_columns = mapping[constraint["reference"]]
    fields = ", ".join(identifier(source_columns[column]) for column in constraint["columns"])
    refs = ", ".join(identifier(target_columns[column]) for column in constraint["ref_columns"])
    if constraint["match"] not in {"s", "f"} or constraint["delete_columns"]:
        raise ValueError(f"Unsupported foreign key option on {name}: {constraint}")
    result = (f"ALTER TABLE {relation(source)} ADD CONSTRAINT {identifier(constraint['name'])} "
              f"FOREIGN KEY ({fields}) REFERENCES {relation(target)} ({refs}) "
              f"MATCH {'FULL' if constraint['match'] == 'f' else 'SIMPLE'} "
              f"ON UPDATE {FK_ACTIONS[constraint['update']]} ON DELETE {FK_ACTIONS[constraint['delete']]}")
    if constraint["deferrable"]:
        result += " DEFERRABLE INITIALLY " + ("DEFERRED" if constraint["deferred"] else "IMMEDIATE")
    return result + (" NOT VALID" if not constraint["validated"] else "") + ";"


def group_ddl(group, names, tables, mapping, markers):
    fields, checks = [], []
    for name in names:
        table = tables[name]
        columns = mapping[name][1]
        marker = next(constraint["columns"][0] for constraint in table["constraints"] if constraint["kind"] == "p")
        markers[name] = marker
        for column in table["columns"]:
            definition = f"{identifier(columns[column['name']])} {column['type']}"
            if column["identity"]:
                raise ValueError(f"Unexpected moved identity: {name}.{column['name']}")
            if column["generated"]:
                expression = rewrite(column["expression"], columns)
                definition += f" GENERATED ALWAYS AS ({expression}) STORED"
            fields.append(definition)
        checks.extend(guard_for(name, table, marker, columns))
    kind_fields = [identifier(mapping[name][1][markers[name]]) for name in names]
    body = ",\n  ".join(fields + checks + [f"CHECK (num_nonnulls({', '.join(kind_fields)}) = 1)"])
    return f"CREATE TABLE {relation(group)} (\n  {body}\n);"


def restore_indexes_and_triggers(name, table, group, columns, key):
    result = []
    for index in table["indexes"]:
        if not index["valid"] or not index["immediate"] or index["nulls_equal"]:
            raise ValueError(f"Unsupported moved index on {name}: {index}")
        tail = rewrite(index["definition"].split(" USING ", 1)[1], columns)
        if not index["unique"] or index["expressions"]:
            columns_clause, separator, predicate = tail.partition(" WHERE ")
            tail = f"{columns_clause} WHERE {key} IS NOT NULL"
            if separator:
                tail += f" AND ({predicate})"
        modifier = "UNIQUE " if index["unique"] else ""
        result.append(f"CREATE {modifier}INDEX {identifier(index['name'])} ON {relation(group)} USING {tail};")
    for trigger in table["triggers"]:
        if (trigger["type"] != 27 or trigger["enabled"] != "O" or trigger["has_condition"]
                or trigger["args"] or trigger["function"] not in IMMUTABLE or trigger["schema"] != "gcmb"):
            raise ValueError(f"Unsupported moved trigger on {name}: {trigger}")
        function = relation(trigger["function"]) + "()"
        if trigger["function"] == "reject_history_mutation":
            function = f"gcmb.schema39_reject_history_mutation({literal(name)})"
        result.append(f"CREATE TRIGGER {identifier(trigger['name'])} BEFORE UPDATE OR DELETE ON {relation(group)} "
                      f"FOR EACH ROW WHEN (OLD.{key} IS NOT NULL) EXECUTE FUNCTION {function};")
    return result


def build_sql(catalog, guard_sql=GUARD):
    tables, views = catalog["tables"], catalog["views"]
    mapping = physical_mapping(tables)
    markers = {}
    moved = sorted(set(tables) - NATIVE)
    statements = ["BEGIN;", guard_sql, "SET LOCAL search_path TO pg_catalog;", "SET LOCAL lock_timeout TO '10s';"]
    statements += ["DROP VIEW " + ", ".join(map(relation, views)) + ";"]
    affected = [(name, constraint) for name, table in tables.items() for constraint in table["constraints"]
                if constraint["kind"] == "f" and (name in moved or constraint["reference"] in moved)]
    statements.extend(f"ALTER TABLE {relation(name)} DROP CONSTRAINT {identifier(constraint['name'])};"
                      for name, constraint in affected)
    for group, names in GROUPS.items():
        statements.append(group_ddl(group, names, tables, mapping, markers))
    for name in moved:
        group, columns = mapping[name]
        input_columns = [identifier(col["name"]) for col in tables[name]["columns"] if not col["generated"]]
        dest = [identifier(columns[col["name"]]) for col in tables[name]["columns"] if not col["generated"]]
        statements.append(f"ALTER TABLE {relation(name)} RENAME TO {identifier('schema39_old_' + name)};")
        statements.append(f"INSERT INTO {relation(group)} ({', '.join(dest)}) "
                          f"SELECT {', '.join(input_columns)} FROM {relation('schema39_old_' + name)};")
        projection = ", ".join(f"{identifier(dest_name)} AS {identifier(source_name)}"
                               for source_name, dest_name in columns.items())
        key = identifier(columns[markers[name]])
        statements.append(f"CREATE VIEW {relation(name)} AS SELECT {projection} FROM {relation(group)} "
                          f"WHERE {key} IS NOT NULL WITH LOCAL CHECK OPTION;")
        for column in tables[name]["columns"]:
            if column["expression"] and not column["generated"]:
                statements.append(f"ALTER VIEW {relation(name)} ALTER COLUMN {identifier(column['name'])} "
                                  f"SET DEFAULT {column['expression']};")
        old = relation("schema39_old_" + name)
        new = relation(name)
        statements.append(f"DO $$ BEGIN IF EXISTS ((TABLE {old} EXCEPT ALL TABLE {new}) "
                          f"UNION ALL (TABLE {new} EXCEPT ALL TABLE {old})) THEN "
                          f"RAISE EXCEPTION 'Data changed in {name}'; END IF; END $$;")
    statements.extend(function["sql"].rstrip().rstrip(';') + ";" for function in catalog["functions"]
                      if set(function["tables"]) & set(moved))
    statements.extend(f"DROP TABLE {relation('schema39_old_' + name)};" for name in moved)
    statements.append("""CREATE FUNCTION gcmb.schema39_reject_history_mutation() RETURNS trigger
      LANGUAGE plpgsql AS $$ BEGIN
        RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', TG_ARGV[0];
      END $$;""")
    for name in moved:
        group, columns = mapping[name]
        statements.extend(restore_indexes_and_triggers(name, tables[name], group, columns,
                                                       identifier(columns[markers[name]])))
    statements.extend(restore_foreign_key(name, constraint, mapping) for name, constraint in affected)
    restored = set()
    while len(restored) < len(views):
        ready = [name for name, view in views.items() if name not in restored
                 and set(view["dependencies"]) <= restored]
        if not ready:
            raise ValueError("Cycle among reporting views")
        for name in ready:
            statements.append(f"CREATE VIEW {relation(name)} AS {views[name]['sql'].rstrip(';')};")
        restored.update(ready)
    statements += ["""DO $$ BEGIN
      IF (SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
          WHERE n.nspname='gcmb' AND c.relkind IN ('r','p','f','m')) <> 39 THEN
        RAISE EXCEPTION 'Expected exactly 39 physical relations';
      END IF;
    END $$;""", "COMMIT;"]
    return "\n".join(statements) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--psql", default=r"C:\Program Files\PostgreSQL\18\bin\psql.exe")
    parser.add_argument("--output", type=Path, default=Path("backend/target/schema39-lab"))
    parser.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    command = [args.psql, "-X", "-w", "-h", "127.0.0.1", "-p", "55439", "-U", "gcmb_lab",
               "-d", "gcmb_schema39", "-v", "ON_ERROR_STOP=1", "-qAt"]
    env = {**os.environ, "PGCLIENTENCODING": "UTF8"}
    catalog = json.loads(subprocess.check_output(command, input=CATALOG, encoding="utf-8", env=env))
    check_catalog(catalog)
    sql = build_sql(catalog)
    args.output.mkdir(parents=True, exist_ok=True)
    destination = args.output / "schema39.sql"
    destination.write_text(sql, encoding="utf-8")
    (args.output / "table-map.json").write_text(json.dumps(
        {name: {"storage": group, "columns": columns}
         for name, (group, columns) in physical_mapping(catalog["tables"]).items()}, indent=2) + "\n", encoding="utf-8")
    if args.apply:
        subprocess.run(command + ["-f", str(destination)], env=env, check=True)
    print(f"{destination}: 34 dedicated tables + 5 shared tables, 78 compatibility views")


if __name__ == "__main__":
    main()
