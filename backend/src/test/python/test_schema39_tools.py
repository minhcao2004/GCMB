import hashlib
import io
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import Mock, patch

from backend.scripts.schema39 import compact, export, s3_stub

with patch.dict("sys.modules", {"compact": compact}):
    from backend.scripts.schema39 import migrate_live


def column(name, required=False, expression=None, generated=False, identity=False):
    return {
        "name": name, "type": "integer", "required": required,
        "expression": expression, "generated": generated, "identity": identity,
    }


def table(columns=None, constraints=None, indexes=None, triggers=None):
    return {
        "columns": columns or [column("id", required=True)],
        "constraints": [{"kind": "p", "columns": ["id"], "validated": True}, *(constraints or [])],
        "indexes": indexes or [], "triggers": triggers or [],
    }


def relation_catalog(directory):
    names = sorted(compact.NATIVE | {name for group in compact.GROUPS.values() for name in group})
    return {"port": 55439, "database": "gcmb_schema39", "data_dir": str(directory),
            "version": "83", "tables": {name: table() for name in names}, "views": {}, "functions": []}


class ObjectStorageStubTest(unittest.TestCase):
    def test_namespaces_are_isolated_and_delete_is_idempotent(self):
        def request(method, path, content=b"", length=None):
            handler = s3_stub.Storage.__new__(s3_stub.Storage)
            handler.path = path
            handler.headers = {"Content-Length": str(len(content) if length is None else length)}
            handler.rfile = io.BytesIO(content)
            handler.wfile = io.BytesIO()
            handler.send_error = Mock()
            handler.send_response = Mock()
            handler.send_header = Mock()
            handler.end_headers = Mock()
            getattr(handler, "do_" + method)()
            if handler.send_error.called:
                handler.send_response.assert_not_called()
                return handler.send_error.call_args.args[0], b""
            handler.send_header.assert_called_once_with("Content-Length", str(len(handler.wfile.getvalue())))
            return handler.send_response.call_args.args[0], handler.wfile.getvalue()

        with TemporaryDirectory() as directory, patch.object(s3_stub, "ROOT", Path(directory)):
            reference = "/schema39-18040/evidence/invoice.pdf"
            prototype = "/schema39-18039/evidence/invoice.pdf"
            self.assertEqual(404, request("GET", reference)[0])
            self.assertEqual(404, request("PUT", "/wrong-bucket/invoice.pdf", b"file")[0])
            self.assertEqual(400, request("PUT", reference)[0])
            self.assertEqual(400, request("PUT", reference, length=20_000_001)[0])
            self.assertEqual((200, b""), request("PUT", reference, b"ref"))
            self.assertEqual((200, b""), request("PUT", prototype, b"new"))
            self.assertEqual((200, b"ref"), request("GET", reference + "?signed=fixture"))
            self.assertEqual((200, b"new"), request("GET", prototype))
            self.assertEqual((204, b""), request("DELETE", reference))
            self.assertEqual((204, b""), request("DELETE", reference))
            self.assertEqual(404, request("GET", reference)[0])
            self.assertEqual((200, b"new"), request("GET", prototype))


class CompactSchemaTest(unittest.TestCase):
    def test_catalog_rejects_wrong_cluster_version_and_missing_model(self):
        with TemporaryDirectory() as directory:
            catalog = relation_catalog(directory)
            compact.check_catalog(catalog, data_dir=directory)
            for invalid, error in (
                ({"port": 5432}, "isolated cluster"),
                ({"database": "production"}, "isolated cluster"),
                ({"version": "86"}, "V83"),
                ({"tables": {}}, "Missing"),
            ):
                with self.subTest(invalid=invalid), self.assertRaisesRegex(ValueError, error):
                    compact.check_catalog({**catalog, **invalid}, data_dir=directory)

    def test_compaction_retains_defaults_constraints_and_view_dependency_order(self):
        with TemporaryDirectory() as directory:
            catalog = relation_catalog(directory)
            group, names = next(iter(compact.GROUPS.items()))
            first = names[0]
            target = next(iter(compact.NATIVE))
            constraint = {
                "kind": "f", "name": "parent_ref", "reference": target, "columns": ["parent_id"],
                "ref_columns": ["id"], "match": "s", "update": "a", "delete": "r",
                "delete_columns": [], "deferrable": True, "deferred": True, "validated": False,
            }
            catalog["tables"][first] = table(
                [column("id", required=True), column("parent_id", required=True, expression="0"),
                 column("derived", expression="parent_id + 1", generated=True)],
                [{**constraint, "validated": True}, {"kind": "c", "name": "positive",
                  "definition": "CHECK (parent_id >= 0)", "validated": True}],
                [{"valid": True, "immediate": True, "nulls_equal": False, "unique": False,
                  "expressions": False, "name": "parent_index",
                  "definition": "CREATE INDEX parent_index ON old USING btree (parent_id) WHERE parent_id > 3"}],
                [{"type": 27, "enabled": "O", "has_condition": False, "args": "",
                  "function": "reject_history_mutation", "schema": "gcmb", "name": "keep_history"}],
            )
            catalog["views"] = {
                "outer_view": {"dependencies": ["inner_view"], "sql": "SELECT * FROM gcmb.inner_view"},
                "inner_view": {"dependencies": [], "sql": "SELECT 1 AS id"},
            }
            compact.check_catalog(catalog, data_dir=directory)
            sql = compact.build_sql(catalog, guard_sql="SELECT 'guarded test destination';")

        self.assertTrue(sql.startswith("BEGIN;\nSELECT 'guarded test destination';"))
        self.assertIn("CREATE TABLE gcmb." + compact.identifier(group), sql)
        self.assertIn('"t1_derived" integer GENERATED ALWAYS AS ("t1_parent_id" + 1) STORED', sql)
        self.assertIn('ALTER COLUMN "parent_id" SET DEFAULT 0', sql)
        self.assertIn('CHECK ("t1_id" IS NULL OR ("t1_parent_id" >= 0))', sql)
        self.assertIn('WHERE "t1_id" IS NOT NULL AND ("t1_parent_id" > 3)', sql)
        self.assertIn("DEFERRABLE INITIALLY DEFERRED", sql)
        self.assertIn("WITH LOCAL CHECK OPTION", sql)
        self.assertIn("EXCEPT ALL", sql)
        self.assertIn("schema39_reject_history_mutation(" + compact.literal(first) + ")", sql)
        self.assertLess(sql.index('CREATE VIEW gcmb."inner_view"'), sql.index('CREATE VIEW gcmb."outer_view"'))
        self.assertTrue(sql.endswith("COMMIT;\n"))

    def test_compaction_rejects_reporting_view_cycles(self):
        catalog = relation_catalog("/test/schema39-lab/pgdata")
        catalog["views"] = {
            "alpha": {"dependencies": ["beta"], "sql": "SELECT * FROM beta"},
            "beta": {"dependencies": ["alpha"], "sql": "SELECT * FROM alpha"},
        }
        with self.assertRaisesRegex(ValueError, "Cycle among reporting views"):
            compact.build_sql(catalog)

    def test_ddl_escapes_identifiers_and_literal_default_values(self):
        self.assertEqual('"a""b"', compact.identifier('a"b'))
        self.assertEqual("'O''Neil'", compact.literal("O'Neil"))
        self.assertEqual('"t1_total" > 0', compact.rewrite("total > 0", {"total": "t1_total"}))

    def test_foreign_key_rejects_unsupported_match_and_partial_delete(self):
        relation = {"child": ("child", {"parent_id": "p"}), "parent": ("parent", {"id": "id"})}
        base = {"reference": "parent", "columns": ["parent_id"], "ref_columns": ["id"]}
        for extra in ({"match": "p"}, {"match": "s", "delete_columns": ["parent_id"]}):
            with self.subTest(extra=extra), self.assertRaisesRegex(ValueError, "Unsupported foreign key"):
                compact.restore_foreign_key("child", {**base, **extra}, relation)


class LiveMigrationGuardTest(unittest.TestCase):
    def test_database_guard_requires_exact_database_port_directory_and_table_count(self):
        with TemporaryDirectory() as directory:
            db = migrate_live.Database(55459, "test-user", "test-only", "test-db", readonly=True)
            expected = {"database": "test-db", "port": 55459, "directory": directory, "tables": 39}
            self.assertIn("default_transaction_read_only=on", db.env["PGOPTIONS"])
            with patch.object(migrate_live.subprocess, "check_output", return_value=json.dumps(expected)) as shell:
                self.assertEqual(expected, db.guard(directory, 39))
                self.assertEqual(["-w", "-d", "test-db"], shell.call_args.args[0][-3:])
            for change in ({"database": "foreign-db"}, {"port": 5432}, {"directory": directory + "-other"}, {"tables": 112}):
                with self.subTest(change=change), patch.object(db, "json", return_value={**expected, **change}):
                    with self.assertRaisesRegex(ValueError, "Unexpected database identity"):
                        db.guard(directory, 39)

    def test_snapshot_checks_detect_extra_or_changed_relations_and_hash_raw_bytes(self):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "fixture.json"
            migrate_live.write_json(path, {"table": "Đơn hàng"})
            self.assertEqual({"table": "Đơn hàng"}, json.loads(path.read_text(encoding="utf-8")))
            self.assertEqual(hashlib.sha256(path.read_bytes()).hexdigest(), migrate_live.digest(path))
        for actual in ({"a": 7, "b": 1}, {"a": 8}, {}):
            with self.subTest(actual=actual), self.assertRaisesRegex(ValueError, "data mismatch"):
                migrate_live.assert_equal({"a": 7}, actual, "verified snapshot")
        migrate_live.assert_equal({"a": 7}, {"a": 7}, "verified snapshot")

    def test_preflight_rejects_active_connections_and_unsupported_catalog_features(self):
        source = Mock()
        source.sql.return_value = "1"
        with self.assertRaisesRegex(ValueError, "Stop applications"):
            migrate_live.preflight(source)
        source.guard.assert_called_once_with(migrate_live.SOURCE_DATA, 112)
        source.json.assert_not_called()
        source.sql.return_value = "0"
        with TemporaryDirectory() as directory:
            catalog = {**relation_catalog(directory), "port": migrate_live.SOURCE_PORT, "database": migrate_live.DATABASE}
            with patch.object(migrate_live, "SOURCE_DATA", Path(directory)):
                source.json.side_effect = [catalog, {"rls": 1}]
                with self.assertRaisesRegex(ValueError, "Custom source features"):
                    migrate_live.preflight(source)
                source.json.side_effect = [catalog, {"rls": 0}]
                self.assertEqual(catalog, migrate_live.preflight(source))

    def test_cluster_refuses_existing_data_and_removes_init_password_after_failure(self):
        with TemporaryDirectory() as directory:
            local = Path(directory)
            data = local / "pgdata"
            config = {"DB_USERNAME": "test-user", "DB_PASSWORD": "fixture-password"}
            locale = {"collate": "C", "ctype": "C"}
            data.mkdir()
            with patch.multiple(migrate_live, LOCAL=local, DATA=data), patch.object(migrate_live.subprocess, "run") as run:
                with self.assertRaisesRegex(ValueError, "already exists"):
                    migrate_live.start_cluster(config, locale)
                run.assert_not_called()
                data.rmdir()
                run.side_effect = OSError("test launch failed")
                with self.assertRaisesRegex(OSError, "test launch failed"):
                    migrate_live.start_cluster(config, locale)
                self.assertFalse((local / "init-password.private").exists())

    def test_restore_checks_destination_before_creating_database_and_restores_atomically(self):
        db = migrate_live.Database(55459, "test-user", "test-only", "restored")
        with patch.object(migrate_live.Database, "guard") as guard:
            with patch.object(migrate_live.subprocess, "run") as run:
                guard.side_effect = ValueError("wrong destination")
                with self.assertRaisesRegex(ValueError, "wrong destination"):
                    migrate_live.restore(db, Path("fixture.dump"))
                run.assert_not_called()
                guard.side_effect = None
                migrate_live.restore(db, Path("fixture.dump"))
        self.assertIn("restored", run.call_args_list[0].args[0])
        self.assertIn("--single-transaction", run.call_args_list[1].args[0])

    def test_fingerprint_computes_binary_hash_and_row_count_without_loading_rows_as_json(self):
        db = Mock(env={})
        db.command.return_value = ["mock-psql"]
        db.sql.return_value = "2"
        process = Mock(stdout=io.BytesIO(b"fixture-copy"), stderr=io.BytesIO())
        process.wait.return_value = 0
        connection = Mock()
        connection.__enter__ = Mock(return_value=process)
        connection.__exit__ = Mock(return_value=False)
        with patch.object(migrate_live.subprocess, "Popen", return_value=connection) as popen:
            result = migrate_live.fingerprint(db, [("gcmb", "report")])
        self.assertEqual({"gcmb.report": {"rows": 2, "sha256": hashlib.sha256(b"fixture-copy").hexdigest()}}, result)
        self.assertIn('ORDER BY row_to_json(t)::text COLLATE "C"', popen.call_args.args[0][-1])

    def test_activation_refuses_an_unverified_report_before_reading_application_configuration(self):
        with TemporaryDirectory() as directory:
            local = Path(directory)
            for activated in (True, False):
                (local / "migration-report.json").write_text(json.dumps({"activated": activated}))
                (local / "api-verification.json").write_text(json.dumps({"success": False}))
                with patch.object(migrate_live, "LOCAL", local), patch.object(migrate_live, "config") as config:
                    with self.assertRaises(ValueError):
                        migrate_live.activate()
                    config.assert_not_called()

    def test_prepare_uses_readonly_source_and_verifies_each_copy_before_writing_report(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            backend = root / "backend"
            backend.mkdir()
            source_config = backend / ".env"
            source_config.write_text("FIXTURE_ONLY=true\n", encoding="utf-8")
            local = root / "migration"
            data = local / "pgdata"
            catalog = relation_catalog(data)
            target_catalog = {**catalog, "port": migrate_live.TARGET_PORT, "database": migrate_live.DATABASE}
            stats = {"tables": 39, "views": 86, "foreignKeys": 314, "exclusions": 5,
                     "unvalidatedConstraints": 0, "invalidIndexes": 0}
            cfg = {"DB_URL": "jdbc:postgresql://127.0.0.1:55433/gcmb", "DB_USERNAME": "fixture",
                   "DB_PASSWORD": "test-only", "SPRING_FLYWAY_LOCATIONS": "classpath:fixture"}
            source = Mock(env={})
            source.sql.return_value = "4096"
            source.json.return_value = {"collate": "C", "ctype": "C"}
            source.connection.return_value = ["--dbname=source-fixture"]
            target = Mock(env={})
            target.connection.return_value = ["--dbname=target-fixture"]
            target.command.return_value = ["psql", "--dbname=target-fixture"]
            target.json.side_effect = [target_catalog, stats]
            validation = Mock(env={})
            validated = {"gcmb." + name: {"rows": 1, "sha256": "fixture"} for name in catalog["tables"]}

            def simulate_dump(command, **options):
                if "-Fc" in command:
                    Path(command[-1]).write_bytes(b"isolated fixture archive")

            with patch.multiple(migrate_live, ROOT=root, LOCAL=local, DATA=data, SOURCE_DATA=root / "origin"):
                with patch.object(migrate_live, "config", return_value=cfg):
                    with patch.object(migrate_live, "Database", side_effect=[source, target, validation]) as connect:
                        with patch.object(migrate_live, "preflight", return_value=catalog), \
                             patch.object(migrate_live, "fingerprint", return_value=validated) as fingerprint, \
                             patch.object(migrate_live, "start_cluster") as start, \
                             patch.object(migrate_live, "restore") as restore, \
                             patch.object(migrate_live.shutil, "disk_usage", return_value=Mock(free=3_000_000_000)), \
                             patch.object(migrate_live.subprocess, "run", side_effect=simulate_dump), \
                             patch("builtins.print"):
                            migrate_live.prepare()
            report = json.loads((local / "migration-report.json").read_text(encoding="utf-8"))
            self.assertFalse(report["activated"])
            self.assertTrue(report["fingerprintsMatched"])
            self.assertEqual(112, report["businessRows"])
            self.assertEqual(stats, report["statistics"])
            self.assertEqual(source_config.read_bytes(), Path(report["configurationSnapshot"]).read_bytes())
            self.assertEqual(digest_fixture(), report["schema39ArchiveSha256"])
            self.assertEqual({"readonly": True}, connect.call_args_list[0].kwargs)
            self.assertEqual([source, target, target, source, validation], [args.args[0] for args in fingerprint.call_args_list])
            self.assertEqual([target, validation], [args.args[0] for args in restore.call_args_list])
            start.assert_called_once_with(cfg, {"collate": "C", "ctype": "C"})
            target.guard.assert_any_call(data, 112)
            target.guard.assert_any_call(data, 39)
            validation.guard.assert_called_once_with(data, 39)

    def test_activation_updates_only_fixture_configuration_after_verified_fingerprints(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            local = root / "lab"
            local.mkdir()
            backend = root / "backend"
            backend.mkdir()
            env = backend / ".env"
            env.write_text("DB_URL=old-fixture\nOTHER_FIELD=keep\n", encoding="utf-8")
            saved = local / "env.before"
            saved.write_bytes(env.read_bytes())
            fingerprints = local / "fingerprints.json"
            fingerprints.write_text('{"gcmb.fixture":{"rows":1}}', encoding="utf-8")
            path = local / "migration-report.json"
            path.write_text(json.dumps({"activated": False, "configurationSnapshot": str(saved),
                                        "sourceFingerprints": str(fingerprints)}), encoding="utf-8")
            (local / "api-verification.json").write_text(json.dumps({
                "success": True, "passed": 50, "total": 50, "validationDatabase": migrate_live.CHECK_DATABASE,
                "databasePort": migrate_live.TARGET_PORT, "backendPort": 18059,
                "passwordHashesUnchanged": True, "month": "2026-11",
            }), encoding="utf-8")
            with patch.multiple(migrate_live, ROOT=root, LOCAL=local, DATA=local / "pgdata"), \
                 patch.object(migrate_live, "config", return_value={"DB_USERNAME": "fixture", "DB_PASSWORD": "test-only"}), \
                 patch.object(migrate_live, "Database", side_effect=[Mock(), Mock()]), \
                 patch.object(migrate_live, "preflight"), \
                 patch.object(migrate_live, "fingerprint", return_value={"gcmb.fixture": {"rows": 1}}), \
                 patch("builtins.print"):
                migrate_live.activate()
            config = env.read_text(encoding="utf-8")
            self.assertIn("DB_URL=jdbc:postgresql://127.0.0.1:55459/gcmb\n", config)
            self.assertIn("OTHER_FIELD=keep\n", config)
            self.assertIn("GCMB_SCHEMA39_REQUIRED=true\n", config)
            self.assertTrue(json.loads(path.read_text(encoding="utf-8"))["activated"])


def digest_fixture():
    return hashlib.sha256(b"isolated fixture archive").hexdigest()


class ExportSchemaTest(unittest.TestCase):
    def test_guarded_export_writes_schema_history_and_mapping_into_the_chosen_fixture(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            script_file = root / "backend" / "scripts" / "schema39" / "export.py"
            lab = root / "backend" / "target" / "schema39-lab"
            lab.mkdir(parents=True)
            mapping = {str(index): {"storage": str(index % 39)} for index in range(112)}
            (lab / "table-map.json").write_text(json.dumps(mapping), encoding="utf-8")
            source = {"database": "gcmb_schema39", "port": 55439, "tables": 39, "version": "83",
                      "directory": str(lab / "pgdata")}

            def write_dump(command, **options):
                destination = Path(command[-1])
                destination.write_bytes(b"FLYWAY HISTORY" if "--data-only" in command else b"SCHEMA")

            with patch.object(export, "__file__", str(script_file)), \
                 patch.object(export.subprocess, "check_output", return_value=json.dumps(source)), \
                 patch.object(export.subprocess, "run", side_effect=write_dump) as dump, \
                 patch("sys.argv", ["export.py"]), patch("builtins.print"):
                export.main()
            schema = script_file.parent / "sql" / "gcmb_schema39_v83.sql"
            self.assertIn(b"BEGIN;\nSCHEMA\nFLYWAY HISTORY\nCOMMIT;", schema.read_bytes())
            self.assertEqual(mapping, json.loads((schema.parent / "table-map.json").read_text(encoding="utf-8")))
            self.assertEqual(3, dump.call_count)
            self.assertTrue((lab / "exports" / "gcmb_schema39_demo.sql").exists())

    def test_guarded_export_refuses_a_database_with_wrong_identity_without_creating_artifacts(self):
        with TemporaryDirectory() as directory:
            script_file = Path(directory) / "backend" / "scripts" / "schema39" / "export.py"
            with patch.object(export, "__file__", str(script_file)), \
                 patch.object(export.subprocess, "check_output", return_value='{"database":"not-a-test-copy"}'), \
                 patch.object(export.subprocess, "run") as dump, patch("sys.argv", ["export.py"]):
                with self.assertRaisesRegex(ValueError, "isolated schema39"):
                    export.main()
            dump.assert_not_called()
            self.assertFalse(script_file.parent.exists())


if __name__ == "__main__":
    unittest.main()
