"""Exercise booking edits and versioned equipment repairs in the isolated API lab."""

from datetime import datetime, timedelta
from pathlib import Path
from secrets import token_urlsafe
import sys
from uuid import uuid4

BACKEND = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(BACKEND / "scripts" / "schema39"))
from api_test import PNG, VIETNAM, Suite, check


def repair_workflow(suite):
    manager = suite.users["manager"]
    receptionist = suite.users["reception"]
    outside = suite.users["other"]
    head = suite.users["head"]
    category = head.request("POST", "/head-office/equipment-categories", {
        "code": suite.label, "name": suite.label, "description": "Repair integration fixture",
    })
    assets = "/branch-management/equipment-assets"
    room = next(room for room in manager.request("GET", assets + "/options")["rooms"])
    asset = manager.request("POST", assets, {
        "code": "0001", "name": suite.label, "categoryId": category["id"], "roomId": room["id"],
        "status": "IN_USE", "purchaseValue": 100000,
    })
    reception_path = "/reception/equipment-incidents"
    manager_path = "/branch-management/equipment-incidents"
    issue = {"assetId": asset["id"], "description": "Máy không lên nguồn", "severity": "HIGH",
             "priority": "NORMAL", "roomUnusable": False}
    rejected = receptionist.request("POST", reception_path, issue, files={})
    manager.request("PUT", f"{manager_path}/{rejected}/review", {"approved": False, "note": "Trùng phiếu"})
    incident = receptionist.request("POST", reception_path, issue, files={
        "evidence": ("incident.png", "image/png", PNG),
    })
    path = f"{manager_path}/{incident}"
    receptionist.request("PUT", f"{reception_path}/{incident}/suggestion", {"solution": "Thay nguồn"})
    manager.request("PUT", path + "/review", {"approved": True})
    manager.request("PUT", path + "/assessment", {
        "plan": "REPAIR", "note": "Đã kiểm tra thiết bị",
        "planningDetails": {"serviceProvider": "Xưởng A", "estimatedCost": 200000,
                            "expectedCompletionOn": (suite.today + timedelta(days=1)).isoformat()},
    })
    command = {"vendorName": "Xưởng A", "outcome": "Đã thay nguồn", "actualCost": 180000,
               "completedOn": suite.today.isoformat(), "assetCondition": "IN_USE"}
    documents = {part: (part + ".png", "image/png", PNG) for part in ("invoice", "transferProof")}
    manager.request("POST", path + "/repair-outcome", {**command, "actualCost": -100}, files=documents, expected=(400,))
    saved = manager.request("POST", path + "/repair-outcome", command, files=documents)
    check(saved["hasInvoice"] and saved["hasTransferProof"], "Missing stored repair documents")
    check(manager.request("GET", path + "/repair-documents/invoice") == PNG, "Invoice content changed")
    check(receptionist.request("GET", f"{reception_path}/{incident}/repair-documents/transfer-proof") == PNG,
          "Transfer evidence content changed")
    outside.request("GET", f"{reception_path}/{incident}/repair-documents/invoice", expected=(404,))
    manager.request("GET", path + "/repair-documents/unrecognized", expected=(404,))
    version = {"version": saved["repairVersion"]}
    update = {**command, "assetCondition": "REPAIRING", "outcome": "Cần kiểm tra thêm"}
    current = manager.request("PUT", path + "/repair-outcome", update, query=version, files={})
    check(current["repairVersion"] != version["version"], "Repair version did not advance")
    manager.request("PUT", path + "/repair-outcome", update, query=version, files={}, expected=(409,))
    cases = manager.request("GET", manager_path, query={"status": "VERIFIED", "search": suite.label})
    matching = next(row for row in cases if row["id"] == incident)
    check(matching["outcome"] == update["outcome"] and matching["assetCondition"] == "REPAIRING",
          "Updated outcome was not returned by incident search")
    progress = manager.request("GET", path + "/progress")
    check(any(update["outcome"] in str(change) for change in progress), "Repair update missing from history")
    return category["id"]


def transfer_workflow(suite, category_id):
    head = suite.users["head"]
    source = suite.users["manager"]
    destination = suite.users["destination"]
    source_branch = source.request("GET", "/auth/me")["branchId"]
    destination_branch = destination.request("GET", "/auth/me")["branchId"]
    assets = "/branch-management/equipment-assets"
    room = source.request("GET", assets + "/options")["rooms"][0]
    asset = source.request("POST", assets, {
        "code": "0001", "name": suite.label + " điều chuyển", "categoryId": category_id, "roomId": room["id"],
        "status": "IN_USE", "purchaseValue": 100000,
    })
    transfers = "/head-office/equipment-transfers"
    command = {"assetId": asset["id"], "toBranchId": destination_branch, "reason": "Thiết bị dự phòng"}
    head.request("POST", transfers, {**command, "toBranchId": source_branch}, expected=(400,))
    ticket = head.request("POST", transfers, command)
    branch_transfers = "/branch-management/equipment-transfers"
    receipt = f"{branch_transfers}/{ticket}/receipt"
    handover = f"{branch_transfers}/{ticket}/handover"
    destination.request("PUT", handover, {}, expected=(403,))
    destination.request("PUT", receipt, {}, expected=(409,))
    source.request("PUT", handover, {})
    source.request("PUT", handover, {}, expected=(409,))
    destination.request("PUT", receipt, {}, expected=(400,))
    destination.request("PUT", receipt, {"note": "x" * 201}, expected=(400,))
    destination.request("PUT", receipt, {"toRoomId": room["id"]}, expected=(409,))
    destination.request("PUT", receipt, {"note": "  Kho thiết bị dự phòng  "})
    recorded = next(row for row in destination.request("GET", branch_transfers) if row["id"] == ticket)
    check(recorded["status"] == "COMPLETED" and recorded["transferDate"] == suite.today.isoformat(),
          "Transfer did not reach receiving branch on the expected day")
    scheduled = (suite.today + timedelta(days=1)).isoformat()
    returned = head.request("POST", transfers, {**command, "toBranchId": source_branch, "transferDate": scheduled})
    destination.request("PUT", f"{branch_transfers}/{returned}/handover", {})
    source.request("PUT", f"{branch_transfers}/{returned}/receipt", {"toRoomId": room["id"]})
    return_record = next(row for row in source.request("GET", branch_transfers) if row["id"] == returned)
    check(return_record["status"] == "COMPLETED" and return_record["transferDate"] == scheduled
          and return_record["toRoomId"] == room["id"], "Transfer back lost scheduled date or destination room")


def booking_edit_workflow(suite):
    reception = suite.users["reception"]
    outside = suite.users["other"]
    route = "/reception/bookings"
    room_type = reception.request("GET", "/reception/booking-options")["roomTypes"][0]["id"]
    start = (datetime.now(VIETNAM) + timedelta(days=8)).replace(hour=14, minute=0, second=0, microsecond=0)
    schedule = {"roomTypeId": room_type, "plannedStart": start.isoformat(),
                "plannedEnd": (start + timedelta(hours=1)).isoformat(), "pricingMode": "HOURLY"}
    available = reception.request("GET", "/reception/availability", query=schedule)
    booking = reception.request("POST", route, {
        **schedule, "contactName": suite.label, "contactPhone": "0900000002", "guestCount": 1, "channel": "ZALO",
        "paymentMethod": "CASH", "depositAmount": available["quote"]["depositRequired"],
    })
    path = f"{route}/{booking['booking']['id']}"
    outside.request("PATCH", path, {"note": "Other branch"}, expected=(403,))
    changed = reception.request("PATCH", path, {"contactName": "Ca kiểm thử đổi thông tin", "note": "Yêu cầu phòng yên tĩnh"})
    check(changed["booking"]["contactName"] == "Ca kiểm thử đổi thông tin", "Contact edit was lost")
    check(changed["note"] == "Yêu cầu phòng yên tĩnh", "Booking note edit was lost")
    check(changed["deposit"]["balance"] == booking["deposit"]["balance"], "Edit changed the collected deposit")
    moved_start = start + timedelta(hours=2)
    moved_end = moved_start + timedelta(hours=2)
    move = {"plannedStart": moved_start.isoformat(), "plannedEnd": moved_end.isoformat(), "pricingMode": "HOURLY"}
    reception.request("PATCH", path, {**move, "plannedEnd": moved_start.isoformat()}, expected=(400,))
    updated = reception.request("PATCH", path, move)
    check(datetime.fromisoformat(updated["booking"]["plannedStart"]) == moved_start, "Booking did not move")
    check(datetime.fromisoformat(updated["booking"]["plannedEnd"]) == moved_end, "Booking end did not move")
    check(updated["deposit"]["balance"] == booking["deposit"]["balance"], "Rescheduling changed a settled deposit")


if __name__ == "__main__":
    # This standalone integration case uses the lab fixture's own database and directory guard.
    import api_test

    database = "gcmb_cao_coverage_api_full_8931f2c2"
    port = 18174
    api_test.BASES = {"cao": (port, database)}
    api_test.USERS = {**api_test.USERS, "destination": ("qlcs.nguyenluongbang", "BRANCH_MANAGER")}
    password = "Lab!8" + token_urlsafe(22)
    psql = BACKEND / "target/pg18-cao-lab/pgsql/bin/psql.exe"
    api_test.fixture(str(psql), database, password)
    suite = Suite(port, password, "RP-" + uuid4().hex[:8].upper(), -1)
    try:
        for role in ("head", "manager", "destination", "reception", "other"):
            suite.sign_in(role)
        category_id = repair_workflow(suite)
        print("PASS equipment repair, evidence, branch scope and concurrent update")
        booking_edit_workflow(suite)
        print("PASS booking contact, reschedule, deposit preservation and branch scope")
        transfer_workflow(suite, category_id)
        print("PASS equipment transfer and receiving permissions, validation and stored state")
    finally:
        for client in suite.users.values():
            if client.calls:
                client.request("POST", "/auth/logout")
