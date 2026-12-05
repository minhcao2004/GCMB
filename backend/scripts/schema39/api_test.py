"""Replay role-scoped API checks against the isolated V83 reference and schema39."""

import argparse
import base64
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
import hashlib
from http.cookiejar import CookieJar
from io import BytesIO
import json
import os
from pathlib import Path
import secrets
import subprocess
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import HTTPCookieProcessor, Request, build_opener
from uuid import uuid4
from zipfile import ZipFile


BASES = {"reference": (18040, "gcmb_schema39_reference"), "prototype": (18039, "gcmb_schema39")}
USERS = {
    "head": ("qlcc", "HEAD_OFFICE_MANAGER"),
    "manager": ("qlcs.hoabang", "BRANCH_MANAGER"),
    "accountant": ("ketoan", "ACCOUNTANT"),
    "reception": ("letan.hoabang", "RECEPTIONIST"),
    "other": ("letan.nguyenluongbang", "RECEPTIONIST"),
}
VIETNAM = timezone(timedelta(hours=7))
PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+a9FEAAAAASUVORK5CYII=")


class Api:
    def __init__(self, port):
        self.base = f"http://127.0.0.1:{port}/api/v1"
        self.client = build_opener(HTTPCookieProcessor(CookieJar()))
        self.calls = 0

    def request(self, method, path, payload=None, *, query=None, expected=(200,), files=None, headers=None):
        headers = dict(headers or {})
        if method not in {"GET", "HEAD"} and path != "/payments/sepay/webhook":
            csrf = self.request("GET", "/auth/csrf")
            headers[csrf["headerName"]] = csrf["token"]
        data = None
        if files is not None:
            boundary = uuid4().hex
            chunks = []
            if payload is not None:
                chunks.append((f'--{boundary}\r\nContent-Disposition: form-data; name="command"\r\n'
                               'Content-Type: application/json\r\n\r\n').encode() + json.dumps(payload).encode() + b"\r\n")
            for field, (name, content_type, content) in files.items():
                chunks.append((f'--{boundary}\r\nContent-Disposition: form-data; name="{field}"; filename="{name}"\r\n'
                               f'Content-Type: {content_type}\r\n\r\n').encode() + content + b"\r\n")
            data = b"".join(chunks) + f"--{boundary}--\r\n".encode()
            headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"
        elif payload is not None:
            data = json.dumps(payload).encode()
            headers["Content-Type"] = "application/json"
        url = self.base + path + ("?" + urlencode(query) if query else "")
        self.calls += 1
        try:
            response = self.client.open(Request(url, data=data, headers=headers, method=method), timeout=15)
        except HTTPError as error:
            response = error
        with response:
            status, body = response.code, response.read()
            result = json.loads(body) if body and response.headers.get_content_type() == "application/json" else body
        if status not in expected:
            detail = json.dumps(result, ensure_ascii=False) if isinstance(result, (dict, list)) else str(result[:200])
            raise AssertionError(f"{method} {path} returned {status}, expected {expected}: {detail[:350]}")
        return result

    def login(self, username, password):
        return self.request("POST", "/auth/login", {"username": username, "password": password, "remember": False})


def fixture(psql, database, password):
    if database not in {target for _, target in BASES.values()}:
        raise ValueError("Invalid lab database name")
    salt = os.urandom(16)
    # AuthCrypto uses Spring Security's legacy four-argument constructor, which selects SHA-1.
    key = hashlib.pbkdf2_hmac("sha1", password.encode(), salt, 600_000, 32)
    encoded = "{pbkdf2-gcmb}" + (salt + key).hex()
    usernames = ", ".join(f"'{username}'" for username, _ in USERS.values())
    sql = f"""BEGIN;
    DO $$ BEGIN
      IF current_database() <> '{database}' OR inet_server_port() <> 55439
         OR current_setting('data_directory') NOT LIKE '%/schema39-lab/pgdata' THEN
        RAISE EXCEPTION 'Expected the isolated API test cluster';
      END IF;
    END $$;
    UPDATE gcmb.user_account SET password_hash='{encoded}' WHERE username IN ({usernames});
    COMMIT;"""
    subprocess.run([psql, "-X", "-w", "-q", "-h", "127.0.0.1", "-p", "55439", "-U", "gcmb_lab",
                    "-d", database, "-v", "ON_ERROR_STOP=1"], input=sql, text=True, check=True)


def check(condition, message):
    if not condition:
        raise AssertionError(message)


class Suite:
    def __init__(self, port, password, label, date_offset):
        self.port = port
        self.anonymous = Api(port)
        self.users = {role: Api(port) for role in USERS}
        self.parallel_clients = []
        self.password = password
        self.label = label
        self.today = datetime.now(VIETNAM).date()
        self.cash_date = self.today + timedelta(days=date_offset)
        self.month = self.today.strftime("%Y-%m")
        self.results = []

    def case(self, name, action):
        try:
            evidence = action()
            self.results.append({"name": name, "passed": True, "evidence": evidence})
        except (AssertionError, KeyError, IndexError, TypeError, StopIteration, OSError, ValueError) as error:
            self.results.append({"name": name, "passed": False, "error": str(error) or type(error).__name__})
        result = self.results[-1]
        print(f"{'PASS' if result['passed'] else 'FAIL'} {name} {result.get('error', '')}", flush=True)

    def sign_in(self, role):
        username, expected = USERS[role]
        api = self.users[role]
        identity = api.login(username, self.password)
        check(api.request("GET", "/auth/me") == identity, f"Session identity differs for {role}")
        check(identity["role"] == expected, f"Wrong role for {role}")
        return expected

    def second_session(self, role):
        client = Api(self.port)
        client.login(USERS[role][0], self.password)
        self.parallel_clients.append(client)
        return client

    def read_routes(self):
        routes = {
            "head": ("/head-office/branches", "/head-office/accounts/options", "/head-office/staff/options",
                     "/head-office/room-types", "/head-office/price-rules", "/head-office/room-prices",
                     "/head-office/audit-logs", "/head-office/equipment-incidents", "/head-office/equipment-transfers",
                     "/head-office/finance/requests/pending", "/head-office/dashboard", "/head-office/operating-policies"),
            "manager": ("/auth/branches", "/branch-management/rooms", "/branch-management/dashboard", "/branch-management/staff",
                        "/branch-management/shifts", "/branch-management/attendance", "/branch-management/attendance/month",
                        "/branch-management/inventory/items", "/branch-management/equipment-assets/options",
                        "/branch-management/finance", "/branch-management/cash-closing/funding", "/branch-management/cash-handovers"),
            "accountant": ("/accounting/payroll/options", f"/accounting/payroll/{self.month}", "/accounting/payroll/payment-history",
                           "/accounting/finance/categories", "/accounting/finance/requests", "/accounting/finance/recurring-expenses",
                           "/accounting/cash-closing/statuses", "/accounting/cash-closing/notifications", "/accounting/financial-periods",
                           "/accounting/deposits/refund-requests", "/accounting/tax-invoices/unread"),
            "reception": ("/reception/booking-options", "/reception/bookings", "/reception/rooms", "/reception/deposits",
                           "/reception/orders", "/reception/bills", "/reception/tax-invoices", "/reception/work-records"),
        }
        needs_month = {"/head-office/dashboard", "/branch-management/dashboard", "/accounting/payroll/payment-history"}
        for role, paths in routes.items():
            for path in paths:
                self.case(f"GET {path}", lambda api=self.users[role], route=path:
                          type(api.request("GET", route, query={"month": self.month} if route in needs_month else None)).__name__)

    def stock(self):
        api = self.users["manager"]
        url = "/branch-management/inventory"
        metadata = api.request("GET", url + "/metadata")
        command = {"sku": self.label, "name": self.label, "category": metadata["categories"][0],
                   "unitId": metadata["units"][0]["id"], "trackingMode": "AUTO_ON_SALE", "minimumQuantity": 2, "active": True}
        expiry_date = (self.today + timedelta(days=7)).isoformat()
        if command["category"].casefold() in {"đồ ăn", "đồ uống"}:
            command["initialExpiryDate"] = expiry_date
        item = api.request("POST", url + "/items/with-menu", {"item": command, "salePrice": 15000})
        target = url + "/items/" + item["id"]
        received = api.request("POST", url + "/receipts", {
            "supplierName": "Schema39 Test", "receiptName": self.label, "receivedAt": datetime.now(timezone.utc).isoformat(),
            "items": [{"inventoryItemId": item["id"], "quantity": 10, "unitCost": 7000,
                       "expiryDate": expiry_date}],
        }, files={"evidence": ("receipt.png", "image/png", PNG)})
        check(received["totalValue"] == 70000, "Incorrect stock receipt total")
        history = api.request("GET", target + "/movements")
        received_movement = next(row for row in history if row["kind"] == "RECEIPT")
        content = api.request("GET", f"{target}/movements/{received_movement['id']}/evidence")
        check(content == PNG, "Stock receipt evidence bytes differ")
        current = api.request("GET", target)
        check(current["quantity"] == 10, "Stock after receipt should be 10")
        adjustment = {"inventoryItemId": item["id"], "expectedStockVersion": current["stockVersion"],
                      "expectedQuantity": 10, "actualQuantity": 9, "reason": "Lab counted quantity",
                      "occurredAt": datetime.now(timezone.utc).isoformat()}
        api.request("POST", url + "/adjustments", adjustment, files={})
        api.request("POST", url + "/adjustments", adjustment, files={}, expected=(409,))
        return api.request("GET", target)["quantity"]

    def equipment(self):
        api = self.users["manager"]
        categories = "/head-office/equipment-categories"
        category = self.users["head"].request("POST", categories, {
            "code": self.label, "name": self.label, "description": "Lab equipment",
        })
        assets = "/branch-management/equipment-assets"
        rooms = api.request("GET", assets + "/options")["rooms"]
        commands = [{"code": "0001", "name": f"{self.label} {index}", "categoryId": category["id"], "roomId": rooms[-1]["id"],
                     "status": "IN_USE", "purchaseValue": 100000} for index in range(2)]
        clients = (api, self.second_session("manager"))
        with ThreadPoolExecutor(max_workers=2) as workers:
            futures = [workers.submit(client.request, "POST", assets, command)
                       for client, command in zip(clients, commands, strict=True)]
        created = [future.result() for future in futures]
        check(created[0]["code"] != created[1]["code"], "Concurrent assets received one code")
        target = assets + "/" + created[0]["id"] + "/image"
        api.request("POST", target, files={"image": ("asset.png", "image/png", PNG)})
        check(api.request("GET", target) == PNG, "Equipment image bytes differ")
        incidents = "/branch-management/equipment-incidents"
        incident = api.request("POST", incidents, {"assetId": created[0]["id"], "description": "Schema39 lab incident",
                               "severity": "LOW", "priority": "LOW", "roomUnusable": False,
                               "handlingPlan": "REPAIR", "serviceProvider": "Lab repair",
                               "expectedCompletionOn": (self.today + timedelta(days=1)).isoformat()}, files={})
        check(len(api.request("GET", f"{incidents}/{incident}/progress")) >= 1, "Missing incident progress")
        return "distinct asset codes, image and progress"

    def walk_in(self, concurrent=False):
        api = self.users["reception"]
        rooms = api.request("GET", "/reception/rooms")
        branch_rooms = self.users["manager"].request("GET", "/branch-management/rooms")
        ready = {room["id"]: room for room in branch_rooms if room["bookingStatus"] == "READY"}
        room = next(room for room in rooms if room["id"] in ready
                    and room["operatingStatus"] == "AVAILABLE" and room["capacity"] >= 2)
        payload = {
            "roomId": room["id"], "durationMinutes": 60, "pricingMode": "HOURLY", "guestCount": 2,
            "contactName": self.label, "contactPhone": "0900000001",
        }
        if concurrent:
            clients = (api, self.second_session("reception"))
            with ThreadPoolExecutor(max_workers=2) as workers:
                futures = [workers.submit(client.request, "POST", "/reception/bookings/walk-in", payload,
                                          expected=(200, 409)) for client in clients]
            results = [future.result() for future in futures]
            success = [body for body in results if "booking" in body]
            check(len(success) == 1, "Concurrent walk-ins did not leave exactly one booking for the same room")
            booking = success[0]
        else:
            booking = api.request("POST", "/reception/bookings/walk-in", payload)
        return booking["booking"]["id"], ready[room["id"]].get("mrCode")

    def issue_bill(self, booking):
        api = self.users["reception"]
        path = f"/reception/bookings/{booking}/checkout"
        quote = api.request("GET", path)
        return api.request("POST", path, {
            "inspected": True, "inspectionNote": "Lab", "surcharges": [{"reason": "Lab fee", "amount": 10000}],
            "overtimeConfirmed": True,
            "overtimeAmount": quote["overtimeAmount"], "unservedConfirmed": True, "quotedAt": quote["checkoutAt"],
            "quoteToken": quote["quoteToken"], "payableAmount": quote["payableAmount"] + 10000,
        })
    def checkout(self):
        api = self.users["reception"]
        booking, _ = self.walk_in(concurrent=True)
        self.users["other"].request("GET", f"/reception/bookings/{booking}", expected=(403,))
        bill = self.issue_bill(booking)
        bill_path = f"/reception/bills/{bill['id']}"
        api.request("POST", bill_path + "/payment-plan", {"method": "CASH", "cashAmount": bill["remaining"],
                    "cashTendered": bill["remaining"]})
        paid = api.request("POST", bill_path + "/complete")
        retry = api.request("POST", bill_path + "/complete")
        check(paid["status"] == retry["status"] == "SETTLED" and paid["remaining"] == 0, "Bill did not settle")
        check(len(paid["payments"]) == len(retry["payments"]) == 1, "Checkout was posted more than once")
        self.paid_booking = booking
        return {"paid": paid["paid"], "payments": len(paid["payments"])}

    def qr_checkout(self):
        api = self.users["reception"]
        booking, mr_code = self.walk_in()
        target = "/public/mr/" + mr_code
        session = self.anonymous.request("POST", target + "/session")
        item = next(row for row in session["items"] if row["name"] == self.label)
        headers = {"X-GCMB-QR-SESSION": session["sessionToken"]}
        order = {"items": [{"menuItemId": item["id"], "quantity": 1}], "idempotencyKey": self.label + "-qr"}
        first = self.anonymous.request("POST", target + "/orders", order, headers=headers)
        second = self.anonymous.request("POST", target + "/orders", order, headers=headers)
        check(first["code"] == second["code"] and first["status"] == "PENDING", "QR order retry created a second order")
        bill = self.issue_bill(booking)
        bill_path = f"/reception/bills/{bill['id']}"
        planned = api.request("POST", bill_path + "/payment-plan", {"method": "BANK_TRANSFER"})["request"]
        deposit = {"id": int(self.label[4:], 16) + 1, "gateway": "LABBANK", "accountNumber": "9039000000",
                   "transactionDate": datetime.now(VIETNAM).strftime("%Y-%m-%d %H:%M:%S"),
                   "content": planned["reference"], "transferType": "in", "transferAmount": planned["amount"]}
        headers = {"Authorization": "Apikey schema39-local-webhook"}
        webhook = "/payments/sepay/webhook"
        self.anonymous.request("POST", webhook, deposit, expected=(401,))
        for _ in range(2):
            self.anonymous.request("POST", webhook, deposit, headers=headers)
        paid = api.request("POST", bill_path + "/complete")
        check(paid["status"] == "SETTLED" and paid["remaining"] == 0, "SePay bill did not settle")
        check(len(paid["payments"]) == 1 and paid["payments"][0]["method"] == "BANK_TRANSFER", "SePay was posted more than once")
        return {"paid": paid["paid"], "payments": len(paid["payments"])}

    def deposit_refund(self):
        api, accounting = (self.users[role] for role in ("reception", "accountant"))
        room = api.request("GET", "/reception/booking-options")["roomTypes"][0]
        start = (datetime.now(VIETNAM) + timedelta(days=3)).replace(hour=14, minute=0, second=0, microsecond=0)
        schedule = {"roomTypeId": room["id"], "plannedStart": start.isoformat(),
                    "plannedEnd": (start + timedelta(hours=1)).isoformat(), "pricingMode": "HOURLY"}
        availability = api.request("GET", "/reception/availability", query=schedule)
        amount = availability["quote"]["depositRequired"]
        check(amount > 0, "Expected a positive required deposit")
        booking = api.request("POST", "/reception/bookings", {
            **schedule, "contactName": self.label, "contactPhone": "0900000002", "guestCount": 1, "channel": "ZALO",
            "paymentMethod": "CASH", "depositAmount": amount,
        })
        check(booking["deposit"]["balance"] == amount, "Deposit balance differs from received amount")
        target = "/reception/bookings/" + booking["booking"]["id"]
        cancelled = api.request("POST", target + "/cancel", {"reason": "Cancelled in lab", "beneficiaryName": "Lab Guest",
                                "bankAccount": "0000000001", "bankName": "Lab Bank"})
        check(cancelled["depositOutcome"] == "REFUND_ELIGIBLE", "Early cancellation did not create a refundable deposit")
        refund = "/accounting/deposits/refund-requests/" + cancelled["refundRequestId"]
        files = {"image": ("refund.png", "image/png", PNG)}
        result = accounting.request("POST", refund + "/complete", query={"externalReference": self.label}, files=files)
        check(result["status"] == "PAID" and result["amount"] == amount, "Incorrect deposit refund")
        check(accounting.request("GET", refund + "/evidence") == PNG, "Refund evidence bytes differ")
        accounting.request("POST", refund + "/complete", query={"externalReference": self.label}, files=files, expected=(409,))
        check(api.request("GET", target)["deposit"]["balance"] == 0, "Deposit balance did not return to zero")
        return {"status": result["status"], "amount": amount}

    def tax_invoice(self):
        api, accounting = (self.users[role] for role in ("reception", "accountant"))
        booking = getattr(self, "paid_booking", None)
        check(booking, "Requires the settled cash booking from the preceding case")
        request = api.request("POST", f"/reception/tax-invoices/{booking}", {
            "buyerName": "GCMB Lab", "taxCode": "0100000000", "buyerAddress": "Địa chỉ kiểm thử",
            "contactEmail": "test@example.invalid",
        })["request"]
        route = f"/accounting/tax-invoices/{booking}"
        check(request["status"] == "REQUESTED", "Tax invoice request not created")
        accounting.request("POST", route + "/read")
        progress = accounting.request("PUT", route, {"status": "PREPARING", "version": request["version"]})["request"]
        check(progress["status"] == "PREPARING" and progress["version"] > request["version"], "Incorrect tax invoice version")
        return progress["status"]

    def payroll_rate(self):
        api = self.users["manager"]
        employees = api.request("GET", "/branch-management/payroll/employees")
        entry = {"employeeId": employees[0]["id"], "amount": 28000,
                 "effectiveFrom": (self.today + timedelta(days=1)).isoformat(), "reason": "Lab rate"}
        route = "/branch-management/payroll/hourly-rates"
        api.request("POST", route, entry)
        entry["amount"] = 29000
        api.request("POST", route, entry)
        return "rate updated through ON CONFLICT"

    def finance(self):
        accounting, head, manager = (self.users[role] for role in ("accountant", "head", "manager"))
        category = accounting.request("POST", "/accounting/finance/categories", {
            "name": self.label, "categoryGroup": "OTHER", "costType": "OPEX", "costNature": "VARIABLE",
            "recognitionMode": "IMMEDIATE", "invoiceRequired": False, "reimbursementAllowed": True,
        })
        transfer = head.request("POST", "/head-office/finance/fund-transfers", {
            "amount": 500000, "sentOn": self.today.isoformat(), "reference": self.label,
        })
        accounting.request("POST", f"/accounting/finance/fund-transfers/{transfer['id']}/confirm")
        request = manager.request("POST", "/branch-management/finance/requests", {
            "kind": "PAYMENT", "categoryId": category["id"], "amount": 90000, "expenseOn": self.today.isoformat(),
            "description": self.label, "beneficiaryName": "Lab Supplier", "bankAccount": "0000000001", "bankName": "Lab Bank",
        })
        target = f"/accounting/finance/requests/{request['id']}/review"
        accounting.request("POST", target, {"approve": False, "note": "Rejected in lab"})
        return "fund confirmed and expense request reviewed"

    def cash_closing(self):
        manager, accounting = (self.users[role] for role in ("manager", "accountant"))
        target = "/branch-management/cash-closing"
        day = self.cash_date.isoformat()
        preview = manager.request("GET", target + "/preview", query={"date": day})
        command = {"date": day, "actual": preview["expected"], "revision": preview["revision"], "reportVersion": 0}
        submitted = manager.request("POST", target, command, files={"evidence": ("closing.png", "image/png", PNG)})
        lab_id = submitted["id"]
        target = f"/accounting/cash-closing/{lab_id}"
        saved = accounting.request("GET", target + "/evidence", query={"revision": 1})
        check(saved == PNG, "Cash closing evidence bytes differ")
        accounting.request("POST", target + "/return", {"resolved": False, "conclusion": "Correct the lab report"})
        target_manager = "/branch-management/cash-closing"
        second_preview = manager.request("GET", target_manager + "/preview", query={"date": day})
        command.update(revision=second_preview["revision"], reportVersion=1)
        revised = manager.request("POST", target_manager, command, files={})
        check(revised["report_version"] == 2, "Expected second immutable report revision")
        reconciled = accounting.request("POST", target + "/reconcile", {"resolved": True, "conclusion": "Lab reconciliation"})
        check(reconciled["status"] == "RECONCILED", "Cash closing not reconciled")
        return {"status": reconciled["status"], "version": reconciled["report_version"]}

    def workbook(self):
        api = self.users["accountant"]
        api.request("GET", "/accounting/reports/cash-flow", query={"from": self.today.isoformat(), "to": self.today.isoformat()})
        content = api.request("GET", "/accounting/reports/monthly-workbook.xlsx", query={"month": self.month})
        with ZipFile(BytesIO(content)) as workbook:
            check("xl/workbook.xml" in workbook.namelist(), "Invalid XLSX response")
            return sum(name.startswith("xl/worksheets/sheet") and name.endswith(".xml") for name in workbook.namelist())

    def run(self):
        self.case("Health", lambda: self.anonymous.request("GET", "/auth/health"))
        self.case("Anonymous protection", lambda: self.anonymous.request("GET", "/reception/bookings", expected=(401,))["message"])
        for role in USERS:
            self.case(f"Login and session {role}", lambda name=role: self.sign_in(name))
        self.case("Role protection", lambda: self.users["reception"].request("GET", "/accounting/finance", expected=(403,))["message"])
        self.read_routes()
        for name, action in (("Inventory create, receive, evidence, adjust and stale version", self.stock),
                             ("Equipment concurrent codes, image and incident", self.equipment),
                             ("Concurrent walk-in, branch isolation, cash checkout and retry", self.checkout),
                             ("Guest QR order and duplicate SePay webhook", self.qr_checkout),
                             ("Payroll hourly rate insert and update", self.payroll_rate),
                             ("Fund receipt and expense review", self.finance),
                             ("Cash deposit, cancellation, refund evidence and retry", self.deposit_refund),
                             ("Tax invoice request, mark read and update", self.tax_invoice),
                             ("Cash closing submit, evidence, revise and reconcile", self.cash_closing),
                             ("Financial cash flow and Excel", self.workbook)):
            self.case(name, action)
        for role, api in self.users.items():
            self.case(f"Logout {role}", lambda client=api: client.request("POST", "/auth/logout")["message"])
        clients = [self.anonymous, *self.users.values(), *self.parallel_clients]
        return {"cases": self.results, "apiCalls": sum(api.calls for api in clients)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--psql", default=r"C:\Program Files\PostgreSQL\18\bin\psql.exe")
    parser.add_argument("--output", type=Path, default=Path("backend/target/schema39-lab/api-results.json"))
    parser.add_argument("--cash-day-offset", type=int, default=-1)
    args = parser.parse_args()
    report = {}
    label = "LAB-" + uuid4().hex[:8].upper()
    for schema, (port, database) in BASES.items():
        print(f"Testing {schema} on {port}", flush=True)
        password = "Lab!8" + secrets.token_urlsafe(22)
        fixture(args.psql, database, password)
        report[schema] = Suite(port, password, label, args.cash_day_offset).run()
    baseline = report["reference"]["cases"]
    prototype = report["prototype"]["cases"]
    report["differences"] = [left["name"] for left, right in zip(baseline, prototype, strict=True) if left != right]
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(report, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    for schema in BASES:
        cases = report[schema]["cases"]
        print(f"{schema}: {sum(case['passed'] for case in cases)}/{len(cases)} cases, {report[schema]['apiCalls']} HTTP requests")
    print(f"Differences between reference and prototype: {report['differences']}")
    if report["differences"] or any(not case["passed"] for case in baseline + prototype):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
