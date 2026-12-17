"""Check migrated data through GET APIs on a disposable validation database.

This tool never changes account passwords. It creates temporary session tokens
only in gcmb_schema39_validation on the dedicated local cluster, then removes
them. Run the preservation comparison before starting application traffic.
"""

import argparse
from datetime import datetime, timedelta, timezone
import hashlib
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen
from uuid import UUID, uuid4


ROOT = Path(__file__).resolve().parents[3]
LAB = ROOT / ".local" / "schema39-live"
DATABASE = "gcmb_schema39_validation"
DATABASE_PORT = 55459
DATABASE_USER = "gcmb_dev"
ROLES = ("HEAD_OFFICE_MANAGER", "BRANCH_MANAGER", "ACCOUNTANT", "RECEPTIONIST")
VIETNAM = timezone(timedelta(hours=7))


def literal(value):
    return "'" + value.replace("'", "''") + "'"


def read_configuration():
    """Read local configuration without executing or displaying .env content."""
    values = {}
    for line in (ROOT / "backend" / ".env").read_text(encoding="utf-8-sig").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in "\"'":
            value = value[1:-1]
        values[key.strip().removeprefix("export ")] = value
    if values.get("DB_USERNAME", DATABASE_USER) != DATABASE_USER:
        raise RuntimeError("The validation tool requires the dedicated gcmb_dev cluster role.")
    if not values.get("DB_PASSWORD"):
        raise RuntimeError("DB_PASSWORD is missing from backend/.env.")
    return values


class Database:
    def __init__(self, psql, database, storage_schema=None):
        if database != DATABASE:
            raise ValueError("Only the disposable validation database is allowed.")
        self.database = database
        self.command = [str(psql), "-X", "-w", "-qAt", "-h", "127.0.0.1", "-p",
                        str(DATABASE_PORT), "-U", DATABASE_USER, "-d", database,
                        "-v", "ON_ERROR_STOP=1"]
        configuration = read_configuration()
        self.environment = {**os.environ, "PGPASSWORD": configuration["DB_PASSWORD"], "PGCLIENTENCODING": "UTF8"}
        if storage_schema is None:
            storage_schema = 'gcmb_store' if configuration.get('GCMB_SCHEMA39_STORAGE_SCHEMA') == 'gcmb_store' else 'gcmb'
        if storage_schema not in {'gcmb', 'gcmb_store'}:
            raise ValueError('Unsupported39-table layout.')
        self.storage_schema = storage_schema
        data_directory = LAB / 'pgdata'
        if storage_schema == 'gcmb_store':
            configured_directory = configuration.get('GCMB_LOCAL_PGDATA')
            if not configured_directory:
                raise RuntimeError('GCMB_LOCAL_PGDATA is required for store39 validation.')
            data_directory = ROOT / 'backend' / configured_directory
        expected = data_directory.resolve().as_posix()
        view_count = 120 if storage_schema == 'gcmb_store' else 86
        self.guard = f"""
DO $$ BEGIN
  IF current_database() <> {literal(database)} OR inet_server_port() <> {DATABASE_PORT}
     OR current_user <> {literal(DATABASE_USER)}
     OR lower(replace(current_setting('data_directory'),chr(92),'/')) <> lower({literal(expected)})
     OR (SELECT count(*) FROM pg_tables WHERE schemaname='{storage_schema}') <> 39
     OR (SELECT count(*) FROM pg_tables WHERE schemaname IN ('gcmb','gcmb_store') AND schemaname<>'{storage_schema}') <> 0
     OR (SELECT count(*) FROM pg_views WHERE schemaname='gcmb') <> {view_count} THEN
    RAISE EXCEPTION 'Expected the disposable schema39 validation database in this checkout';
  END IF;
END $$;
"""

    def sql(self, statement, *, write=False):
        sql = self.guard + statement
        if write:
            sql = "BEGIN;\n" + sql + "\nCOMMIT;"
        result = subprocess.run(self.command, input=sql, text=True, encoding="utf-8",
                                env=self.environment, capture_output=True, check=False)
        if result.returncode:
            # SQL error context can contain token hashes. Do not expose stderr.
            raise RuntimeError("Validation database command failed; verify the guarded database and local credentials.")
        return result.stdout.strip()

    def password_state(self):
        return json.loads(self.sql("SELECT jsonb_object_agg(id::text,password_hash) FROM gcmb.user_account;"))

    def accounts(self):
        sql = """
SELECT COALESCE(jsonb_agg(to_jsonb(chosen)), '[]'::jsonb) FROM (
  SELECT DISTINCT ON (r.code) u.id, r.code AS role,
         CASE WHEN r.code='BRANCH_MANAGER' THEN bma.branch_id ELSE u.branch_id END AS branch_id
  FROM gcmb.user_account u JOIN gcmb.role r ON r.id=u.role_id
  LEFT JOIN LATERAL (
    SELECT a.branch_id FROM gcmb.branch_manager_assignment a
    JOIN gcmb.branch b ON b.id=a.branch_id
    WHERE a.user_id=u.id AND b.status IN ('ACTIVE','SUSPENDED')
    ORDER BY (a.branch_id=u.branch_id) DESC NULLS LAST,b.name,b.id LIMIT 1
  ) bma ON TRUE
  WHERE u.status='ACTIVE'
    AND r.code IN ('HEAD_OFFICE_MANAGER','BRANCH_MANAGER','ACCOUNTANT','RECEPTIONIST')
    AND (r.code<>'BRANCH_MANAGER' OR bma.branch_id IS NOT NULL)
  ORDER BY r.code,
    CASE WHEN u.username IN ('qlcc','qlcs.hoabang','ketoan','letan.hoabang') THEN 0 ELSE 1 END,u.id
) chosen;
"""
        accounts = json.loads(self.sql(sql))
        if {account["role"] for account in accounts} != set(ROLES):
            raise RuntimeError("The validation copy needs an active account for each of the four business roles.")
        return accounts


def routes(month):
    return {
        "HEAD_OFFICE_MANAGER": (
            "/head-office/branches", "/head-office/accounts/options", "/head-office/staff/options",
            "/head-office/room-types", "/head-office/price-rules", "/head-office/room-prices",
            "/head-office/audit-logs", "/head-office/equipment-incidents", "/head-office/equipment-transfers",
            "/head-office/finance/requests/pending", "/head-office/dashboard", "/head-office/operating-policies",
        ),
        "BRANCH_MANAGER": (
            "/auth/branches", "/branch-management/rooms", "/branch-management/dashboard",
            "/branch-management/staff", "/branch-management/shifts", "/branch-management/attendance",
            "/branch-management/attendance/month", "/branch-management/inventory/items",
            "/branch-management/equipment-assets/options", "/branch-management/finance",
            "/branch-management/cash-closing/funding", "/branch-management/cash-handovers",
        ),
        "ACCOUNTANT": (
            "/accounting/payroll/options", f"/accounting/payroll/{month}",
            "/accounting/payroll/payment-history", "/accounting/finance/categories",
            "/accounting/finance/requests", "/accounting/finance/recurring-expenses",
            "/accounting/cash-closing/statuses", "/accounting/cash-closing/notifications",
            "/accounting/financial-periods", "/accounting/deposits/refund-requests",
            "/accounting/tax-invoices/unread",
        ),
        "RECEPTIONIST": (
            "/reception/booking-options", "/reception/bookings", "/reception/rooms",
            "/reception/deposits", "/reception/orders", "/reception/bills",
            "/reception/tax-invoices", "/reception/work-records",
        ),
    }


def verify(database, port, month):
    before = database.password_state()
    cases, tokens, session_ids = [], {}, []

    def get(path, role=None, *, expected=(200,), query=None, identity=None):
        headers = {"Accept": "application/json"}
        if role:
            headers["Cookie"] = "GCMB_SESSION=" + tokens[role]
        suffix = "?" + urlencode(query) if query else ""
        url = f"http://127.0.0.1:{port}/api/v1{path}{suffix}"
        case = {"method": "GET", "path": path + suffix, "role": role or "ANONYMOUS"}
        try:
            try:
                response = urlopen(Request(url, headers=headers), timeout=30)
            except HTTPError as failure:
                response = failure
            with response:
                status = response.code
                body = response.read()
                content_type = response.headers.get_content_type()
            case["status"] = status
            case["passed"] = status in expected
            parsed = json.loads(body) if status == 200 else None
            if identity is not None and case["passed"]:
                case["passed"] = parsed.get("role") == role and parsed.get("id") == identity
            if path == "/auth/health" and case["passed"]:
                case["passed"] = parsed.get("status") == "UP"
            if status == 200 and content_type != "application/json":
                case["passed"] = False
        except (URLError, TimeoutError, OSError, ValueError, AttributeError):
            case["passed"] = False
            case["error"] = "Request failed or returned an invalid response."
        cases.append(case)

    try:
        accounts = database.accounts()
        insert = []
        for account in accounts:
            user_id = str(UUID(account["id"]))
            token = secrets.token_urlsafe(32)
            if not re.fullmatch(r"[A-Za-z0-9_-]{43}", token):
                raise RuntimeError("Unexpected temporary session token format.")
            digest = hashlib.sha256(token.encode("utf-8")).hexdigest()
            session_id = str(uuid4())
            selected = "NULL" if account["branch_id"] is None else literal(str(UUID(account["branch_id"]))) + "::uuid"
            insert.append("INSERT INTO gcmb.auth_token(id,user_id,token_hash,kind,expires_at,selected_branch_id) "
                          f"VALUES('{session_id}'::uuid,'{user_id}'::uuid,'{digest}','SESSION','infinity',{selected});")
            tokens[account["role"]] = token
            session_ids.append(session_id)
        database.sql("\n".join(insert), write=True)

        get("/auth/health")
        get("/auth/me", expected=(401,))
        for account in accounts:
            get("/auth/me", account["role"], identity=account["id"])
        needs_month = {"/head-office/dashboard", "/branch-management/dashboard", "/accounting/payroll/payment-history"}
        for role, paths in routes(month).items():
            for path in paths:
                get(path, role, query={"month": month} if path in needs_month else None)
        get("/head-office/branches", "RECEPTIONIST", expected=(403,))
    finally:
        if session_ids:
            ids = ",".join(literal(value) + "::uuid" for value in session_ids)
            remaining = database.sql(
                f"DELETE FROM gcmb.auth_token WHERE id IN ({ids}) AND kind='SESSION';"
                f"SELECT count(*) FROM gcmb.auth_token WHERE id IN ({ids});", write=True)
            if remaining != "0":
                raise RuntimeError("Temporary validation sessions were not completely removed.")
        tokens.clear()
        unchanged = database.password_state() == before

    return {
        "validationDatabase": database.database, "databasePort": DATABASE_PORT, "backendPort": port,
        "month": month, "cases": cases, "passed": sum(case["passed"] for case in cases),
        "total": len(cases), "passwordHashesUnchanged": unchanged,
        "temporarySessionsRemoved": len(session_ids),
        "success": bool(cases) and all(case["passed"] for case in cases) and unchanged,
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, choices=(18059,), default=18059)
    parser.add_argument("--database", choices=(DATABASE,), default=DATABASE)
    parser.add_argument("--psql", type=Path, default=Path(r"C:/Program Files/PostgreSQL/18/bin/psql.exe"))
    parser.add_argument("--month", default=datetime.now(VIETNAM).strftime("%Y-%m"))
    parser.add_argument("--output", type=Path, default=LAB / "api-verification.json")
    args = parser.parse_args()
    try:
        if not re.fullmatch(r"\d{4}-\d{2}", args.month):
            raise ValueError("Invalid month format")
        datetime.strptime(args.month, "%Y-%m")
    except ValueError:
        parser.error("--month must use YYYY-MM format.")
    output = args.output.resolve()
    if not output.is_relative_to(LAB.resolve()):
        parser.error("--output must stay inside .local/schema39-live/.")
    try:
        report = verify(Database(args.psql, args.database), args.port, args.month)
    except (OSError, ValueError, RuntimeError):
        # Keep exceptions generic: credentials and SQL context must not enter reports.
        report = {"success": False, "error": "Validation could not complete; check the validation database, accounts and local backend."}
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"Validation GET APIs: {report.get('passed', 0)}/{report.get('total', 0)}; report: {output}")
    if not report["success"]:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
