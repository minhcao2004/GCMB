# Report 4 – Database Design và luồng nghiệp vụ GCMB

**PostgreSQL V86** · Catalog local xác nhận 39 bảng vật lý trong `gcmb_store` và 120 view trong `gcmb`.

- [Package Diagram tổng thể của GCMB](package-diagram/README.md)
- [Bản Word tiếng Anh cho mục 3 của Report 4](GCMB-Report4-Database-Design-V86.docx)
- [Table Definitions V86 cho FE01–FE05, bản Word](GCMB-Report4-Table-Definitions-V86.docx) và [bản Markdown](table-definitions-v86.md)
- [Bộ 6 ERD hiện đầy đủ thuộc tính, gồm sơ đồ tổng thể và FE01–FE05](erd-columns/README.md)
- [Sơ đồ chỉnh sửa được bằng draw.io](GCMB-Report4-Database-Design-V86.drawio)
- [ERD vật lý đầy đủ 39 bảng](GCMB-V86-Physical-ERD.svg)
- [Từ điển đầy đủ 1.189 cột, khóa và 314 khóa ngoại](schema-v86.md)
- [Report 4 gốc, mục Database Design](https://docs.google.com/document/d/1xMz7Vi0z-2Hu6D7X8tPgaCztSCvVeqxz/edit#heading=h.v4x4lw6q0c2)

## Cách đọc hai lớp schema

Backend truy cập `gcmb.<tên view>`. Mỗi view tương thích lọc một `kind` trong bảng lưu trữ. Ví dụ `gcmb.bill` đọc và ghi các dòng `kind='bill'` của `gcmb_store.booking`. Cột logic `bill.booking_id` có tên vật lý `bill__booking_id`. Hai đầu của một FK có thể cùng nằm ở một bảng vật lý. Ví dụ `booking.bill__booking_id` trỏ đến `booking.booking__id`.

Sơ đồ ERD dùng mũi tên **nguồn FK → khóa được tham chiếu**. Một đường có nhãn đếm gộp các FK cùng cặp bảng. Trong draw.io, tooltip của đường nối liệt kê các FK và toàn bộ cột khóa ghép. Mũi tên trong hình nghiệp vụ thể hiện trình tự hoặc nhánh xử lý. Bảng dưới từng hình nêu các khóa nối. Dòng ghi **JOIN ứng dụng** mô tả điều kiện nối được thực hiện trong code.

Các bảng vật lý dùng UNIQUE theo loại bản ghi, bao gồm khóa đơn và khóa ghép. Ví dụ mỗi booking có tối đa một bill nhờ unique index trên `bill__booking_id`. Một booking có thể có nhiều chặng phòng. Ràng buộc loại trừ kiểm soát các khoảng giữ phòng chồng lấn.

![Tổng quan 39 bảng theo FE](figures/erd-overview.png)

Các ERD theo nhóm đi từ bảng giữ khóa ngoại đến bảng được tham chiếu. Ảnh minh họa các liên kết chính. Trang theo FE trong draw.io chứa tất cả khóa ngoại đi ra từ nhóm đó.

- [FE-01 Quản trị và cấu hình](figures/erd-fe01.png)
- [FE-02 Đặt phòng và thanh toán](figures/erd-fe02.png)
- [FE-03 F&B, kho và thiết bị](figures/erd-fe03.png)
- [FE-04 Nhân sự và tiền lương](figures/erd-fe04.png)
- [FE-05 Tài chính và báo cáo](figures/erd-fe05.png)

## Luồng nghiệp vụ

- 01. Tài khoản, phân quyền và phạm vi cơ sở · [Hình PNG](figures/flow-01.png)
- 02. Cấu hình phòng, bảng giá và combo · [Hình PNG](figures/flow-02.png)
- 03. Đặt phòng, nhận phòng và sử dụng phòng · [Hình PNG](figures/flow-03.png)
- 04. Thu cọc, áp cọc và hoàn cọc · [Hình PNG](figures/flow-04.png)
- 05. Đặt món QR, phân công phục vụ và trừ kho · [Hình PNG](figures/flow-05.png)
- 06. Trả phòng, lập bill và tất toán · [Hình PNG](figures/flow-06.png)
- 07. Yêu cầu và phát hành hóa đơn GTGT · [Hình PNG](figures/flow-07.png)
- 08. Nhập kho và truy vết tồn kho · [Hình PNG](figures/flow-08.png)
- 09. Sự cố, sửa chữa và điều chuyển thiết bị · [Hình PNG](figures/flow-09.png)
- 10. Phân công nhân sự, xếp ca và chấm công · [Hình PNG](figures/flow-10.png)
- 11. Tính lương, ứng lương và trả lương · [Hình PNG](figures/flow-11.png)
- 12. Cấp két, nộp két và bàn giao giữa ca · [Hình PNG](figures/flow-12.png)
- 13. Chốt quỹ cuối ngày và đối soát · [Hình PNG](figures/flow-13.png)
- 14. Quỹ kế toán, đề nghị thanh toán và hoàn ứng · [Hình PNG](figures/flow-14.png)
- 15. Khóa kỳ tài chính, báo cáo và xuất dữ liệu · [Hình PNG](figures/flow-15.png)

### 01. Tài khoản, phân quyền và phạm vi cơ sở

FE-01 · Account administration and authentication

![Tài khoản, phân quyền và phạm vi cơ sở](figures/flow-01.png)

Tài khoản mang vai trò. Vai trò đi qua bảng nối để lấy quyền. Một quản lý có thể phụ trách nhiều cơ sở. Phiên chỉ chọn được cơ sở đang hoạt động và đã được phân công.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `employee(user_id) → user_account(id)` | Gắn hồ sơ nhân viên với tài khoản. |
| `user_account(role_id) → role(id)` | Xác định vai trò tài khoản. |
| `role_permission(role_id) → role(id)` | Một vai trò có thể được cấp nhiều quyền. |
| `role_permission(permission_id) → permission(id)` | Hoàn tất liên kết nhiều–nhiều. |
| `branch_manager_assignment(user_id) → user_account(id)` | Xác định quản lý được phân công. |
| `branch_manager_assignment(branch_id) → branch(id)` | Xác định cơ sở được quản lý. |
| `auth_token(selected_branch_id) → branch(id)` | Lưu cơ sở đang chọn theo phiên. |

**Bảng vật lý** `employee` (employee), `user_account` (user_account), `access_catalog` (role, permission), `assignment` (branch_manager_assignment, role_permission), `security_record` (auth_token, auth_rate_limit), `branch` (branch), `activity_history` (audit_event).

**Đối chiếu mã nguồn** `AuthService, AccountAccessService, BranchAdministrationService`.

### 02. Cấu hình phòng, bảng giá và combo

FE-01 · Room category, room, pricing and combo configuration

![Cấu hình phòng, bảng giá và combo](figures/flow-02.png)

Cơ sở và hạng phòng là ngữ cảnh báo giá. Giá giờ hoặc combo tạo dòng tiền phòng. Món đi kèm tham chiếu thực đơn. Dữ liệu đã ghi cho booking giữ thông tin giá và món tại thời điểm chốt.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `room(room_type_id) → room_type(id)` | Xác định hạng phòng để tìm phòng. |
| `room(branch_id) → branch(id)` | Phòng vật lý thuộc một cơ sở. |
| `price_rule(room_type_id) → room_type(id)` | Áp bảng giá giờ theo hạng. |
| `combo_item(combo_id) → combo(id)` | Xác định các dòng món của combo. |
| `combo_item(menu_item_id) → menu_item(id)` | Tham chiếu món trong thực đơn. |
| `booking_charge(combo_id) → combo(id)` | Giữ tham chiếu combo của dòng tiền phòng. |
| `booking_charge(price_rule_id) → price_rule(id)` | Giữ tham chiếu giá giờ của dòng tiền phòng. |

**Bảng vật lý** `catalog_entry` (room_type), `branch` (branch), `room` (room), `price_offer` (price_rule, combo), `offer_item` (combo_item), `product` (menu_item), `sale_line` (booking_charge).

**Đối chiếu mã nguồn** `RoomCatalogService, BranchRoomService, BookingPricingService`.

### 03. Đặt phòng, nhận phòng và sử dụng phòng

UC-34, UC-37, UC-38 · Includes room change and extension

![Đặt phòng, nhận phòng và sử dụng phòng](figures/flow-03.png)

Đặt trước giữ chỗ theo hạng. Khi nhận phòng, lễ tân mới chọn phòng cụ thể. Khách vãng lai có thể tạo booking và nhận phòng trong một thao tác. Đổi phòng/gia hạn giữ mã booking và cập nhật lượt sử dụng. Hủy trước nhận phòng là nhánh kết thúc, có thể dẫn tới yêu cầu hoàn cọc.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `booking(room_type_id) → room_type(id)` | Lưu hạng phòng đã đặt. |
| `room_allocation(booking_id, branch_id) → booking(id, branch_id)` | Ràng buộc chặng phòng và booking cùng cơ sở. |
| `room_allocation(room_id, branch_id) → room(id, branch_id)` | Ràng buộc phòng thực tế thuộc cùng cơ sở. |
| `booking_charge(booking_id) → booking(id)` | Cho phép ghi giá trước khi gán phòng. |
| `booking_charge(allocation_id, booking_id) → room_allocation(id, booking_id)` | Gắn khoản phí vào đúng chặng của booking. |
| `booking_event(booking_id) → booking(id)` | Lưu lịch sử thay đổi của booking. |

**Bảng vật lý** `room` (room), `room_allocation` (room_allocation), `booking` (booking, booking_hourly_meter), `sale_line` (booking_charge), `activity_history` (booking_event), `catalog_entry` (room_type).

**Đối chiếu mã nguồn** `BookingService.create, openWalkIn, checkIn, changeRoom, extendStay, cancel`.

### 04. Thu cọc, áp cọc và hoàn cọc

UC-42, UC-43, UC-44

![Thu cọc, áp cọc và hoàn cọc](figures/flow-04.png)

Nếu thu cọc, số cọc bằng 30% báo giá, làm tròn lên bội số 1.000 đồng. Tạo QR mới chỉ tạo yêu cầu thu. Sau khi đối chiếu giao dịch ngân hàng, hệ thống mới ghi nhận tiền cọc. Khi checkout, cọc khả dụng được áp vào bill. Hủy đủ điều kiện, cọc dư hoặc chuyển thừa có thể dẫn tới hoàn tiền.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `deposit(booking_id) → booking(id)` | Gắn sổ cọc vào booking. |
| `payment(request_id, booking_id) → payment_request(id, booking_id)` | Nối khoản nhận qua QR với đúng yêu cầu. |
| `payment(bank_transaction_id) → bank_transaction(id)` | Truy ngược giao dịch ngân hàng. |
| `deposit_entry(payment_id) → payment(id)` | Nối bút toán RECEIVE tới khoản thu. |
| `deposit_entry(deposit_id) → deposit(id)` | Mọi phát sinh cọc thuộc sổ cọc. |
| `deposit_entry(bill_id) → bill(id)` | Xác định bill đã áp cọc. |
| `deposit_entry(refund_id) → refund_request(id)` | Nối khoản xuất cọc với hồ sơ hoàn. |
| `refund_request(evidence_id) → attachment(id)` | Tham chiếu chứng từ hoàn đã lưu. |

**Bảng vật lý** `booking` (booking, deposit, bill), `customer_money_record` (payment_request, payment, deposit_entry, refund_request), `bank_transaction` (bank_transaction), `ledger_transaction` (financial_transaction), `file_record` (attachment).

**Đối chiếu mã nguồn** `BookingService, CheckoutService.webhook, DepositManagementService.completeRefund`.

### 05. Đặt món QR, phân công phục vụ và trừ kho

UC-51, UC-53 · Includes reception orders

![Đặt món QR, phân công phục vụ và trừ kho](figures/flow-05.png)

Phiên QR bám theo chặng phòng đang dùng. Lễ tân có thể nhận một phần, từ chối, hoặc tạo đơn trực tiếp. Hàng có liên kết kho phát sinh SALE khi xác nhận. Checkout hủy đơn chưa phục vụ và hoàn lại tồn đã trừ khi đủ điều kiện. Quà combo chọn lúc nhận phòng được xuất kho khi tất toán.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `room_qr_session(allocation_id, booking_id) → room_allocation(id, booking_id)` | Phiên QR thuộc đúng chặng và booking. |
| `fb_order(qr_session_id) → room_qr_session(id)` | Ghi phiên nguồn nếu khách gọi bằng QR. |
| `fb_order(assigned_employee_id) → employee(id)` | Lưu người phụ trách phục vụ. |
| `order_line(order_id, booking_id) → fb_order(id, booking_id)` | Dòng món thuộc đúng đơn và booking. |
| `menu_item(inventory_item_id, branch_id) → inventory_item(id, branch_id)` | Món hàng hóa dùng đúng kho của cơ sở. |
| `stock_movement(order_line_id) → order_line(id)` | Truy vết xuất kho theo dòng món. |
| `bill_line(order_line_id) → order_line(id)` | Truy vết tiền món đã phục vụ. |

**Bảng vật lý** `security_record` (room_qr_session), `fb_order` (fb_order), `sale_line` (order_line, bill_line), `product` (menu_item, stock_balance, inventory_item), `employee` (employee), `shift_record` (shift_assignment), `stock_movement` (stock_movement), `room_allocation` (room_allocation).

**Đối chiếu mã nguồn** `FoodOrderService.openRoomSession, submitRoomRequest, confirmRequest, updateServiceStatus`.

### 06. Trả phòng, lập bill và tất toán

UC-41 · Cash, transfer and mixed payment

![Trả phòng, lập bill và tất toán](figures/flow-06.png)

Lập bill chốt các dòng tính tiền và snapshot VAT. Khi bật VAT, giá niêm yết trong code hiện hành đã gồm thuế. Chuyển khoản cần khớp giao dịch ngân hàng. Tiền mặt dự kiến chỉ thành khoản thu chính thức ở bước tất toán. Khi đủ tiền, hệ thống hoàn tất booking và kết thúc lượt giữ phòng.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `bill(booking_id, branch_id) → booking(id, branch_id)` | Bill thuộc đúng booking và cơ sở. |
| `bill_line(bill_id) → bill(id)` | Nối dòng tiền đến bill đã lập. |
| `bill_line(booking_charge_id) → booking_charge(id)` | Giữ nguồn tiền phòng nếu có. |
| `payment(bill_id, booking_id) → bill(id, booking_id)` | Khoản thu gắn đúng bill của booking. |
| `financial_transaction(payment_id) → payment(id)` | Nối giao dịch sổ cái với khoản thu. |
| `financial_entry(transaction_id) → financial_transaction(id)` | Nối từng bút toán có dấu với giao dịch. |
| `financial_entry(account_id) → financial_account(id)` | Xác định tài khoản nhận bút toán. |

**Bảng vật lý** `sale_line` (booking_charge, order_line, bill_line), `booking` (booking_hourly_meter, bill, booking), `customer_money_record` (deposit_entry, payment_request, payment), `bank_transaction` (bank_transaction), `room_allocation` (room_allocation), `ledger_transaction` (financial_transaction), `financial_entry` (financial_entry), `financial_account` (financial_account).

**Đối chiếu mã nguồn** `CheckoutService.preview, issue, plan, webhook, complete`.

### 07. Yêu cầu và phát hành hóa đơn GTGT

FE-02 · Tax invoice request and meInvoice

![Yêu cầu và phát hành hóa đơn GTGT](figures/flow-07.png)

Yêu cầu hóa đơn lưu khóa booking. Tra bill tương ứng qua booking_id. Snapshot VAT thuộc bản ghi bill, còn kết quả tích hợp thuộc yêu cầu hóa đơn. Cấu hình local dùng MOCK để tạo bản mẫu. Gửi và theo dõi giao nhận là bước riêng sau phát hành.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `tax_invoice_request(booking_id) → booking(id)` | Yêu cầu GTGT thuộc booking. |
| **JOIN ứng dụng** `tax_invoice_request(booking_id) → bill(booking_id)` | Truy vấn bill qua cùng mã booking. |
| `tax_invoice_read(booking_id) → tax_invoice_request(booking_id)` | Khóa ngoại đến booking_id duy nhất của yêu cầu. |
| `tax_invoice_read(user_id) → user_account(id)` | Ghi người đã đọc yêu cầu. |

**Bảng vật lý** `booking` (bill, tax_invoice_request, booking), `recipient_event` (tax_invoice_read), `user_account` (user_account).

**Đối chiếu mã nguồn** `TaxInvoiceService.create, MeInvoiceService, TaxInvoiceRepository, store39 V85–V86`.

### 08. Nhập kho và truy vết tồn kho

UC-58 · Includes stock adjustments and reimbursable receipts

![Nhập kho và truy vết tồn kho](figures/flow-08.png)

Phiếu nhập lưu chứng từ, số lượng và giá nhập. Khi xác nhận, hệ thống tăng tồn và ghi lịch sử từng dòng. Hoàn ứng là luồng riêng, có bảng nối từ đề nghị về phiếu nhập đã xác minh.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `inventory_item(unit_id) → unit(id)` | Xác định đơn vị tính của mặt hàng. |
| `stock_receipt_line(receipt_id, branch_id) → stock_receipt(id, branch_id)` | Dòng nhập thuộc đúng phiếu và cơ sở. |
| `stock_receipt_line(inventory_item_id, branch_id) → inventory_item(id, branch_id)` | Mặt hàng nhập thuộc đúng cơ sở. |
| `stock_movement(receipt_line_id) → stock_receipt_line(id)` | Truy vết lần tăng tồn tới dòng nhập. |
| `stock_balance(inventory_item_id) → inventory_item(id)` | Xác định tồn hiện tại của mặt hàng. |
| `finance_request_stock_receipt(receipt_id) → stock_receipt(id)` | Nối phiếu nhập với hồ sơ hoàn ứng nếu có. |
| `finance_request_stock_receipt(request_id) → finance_expense_request(id)` | Xác định đề nghị hoàn ứng được gắn phiếu. |

**Bảng vật lý** `product` (inventory_item, stock_balance), `catalog_entry` (unit), `stock_document` (stock_receipt, stock_receipt_line), `stock_movement` (stock_movement), `expense_detail` (finance_request_stock_receipt), `expense_record` (finance_expense_request).

**Đối chiếu mã nguồn** `InventoryService.receive, InventoryRepository, FinanceService.createRequest`.

### 09. Sự cố, sửa chữa và điều chuyển thiết bị

UC-70, UC-71, UC-73, UC-74, UC-75, UC-76

![Sự cố, sửa chữa và điều chuyển thiết bị](figures/flow-09.png)

Sự cố thuộc một tài sản. Nếu phòng không thể phục vụ, hệ thống chuyển phòng sang bảo trì và ghi lịch sử. Kết quả sửa chữa lưu vào hồ sơ sự cố. Điều chuyển là nhánh riêng, cơ sở nguồn bàn giao rồi cơ sở đích nhận. Khi nhận, cơ sở và vị trí tài sản được cập nhật.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `asset_incident(asset_id) → asset(id)` | Xác định thiết bị gặp sự cố. |
| `asset_incident(affected_room_id) → room(id)` | Xác định phòng bị ảnh hưởng nếu có. |
| `asset_incident_progress(incident_id) → asset_incident(id)` | Ghi các mốc xử lý. |
| `asset_repair(incident_id) → asset_incident(id)` | Nối kết quả sửa chữa đến sự cố. |
| `asset_transfer(asset_id) → asset(id)` | Xác định tài sản đang điều chuyển. |
| `asset_transfer(from_branch_id) → branch(id)` | Xác định cơ sở giao. |
| `asset_transfer(to_branch_id) → branch(id)` | Xác định cơ sở nhận. |

**Bảng vật lý** `asset` (asset), `asset_case` (asset_incident, asset_repair, asset_transfer), `activity_history` (asset_incident_progress), `room` (room), `branch` (branch).

**Đối chiếu mã nguồn** `EquipmentIncidentService.create, assess, repair, transfer, handover, receive`.

### 10. Phân công nhân sự, xếp ca và chấm công

FE-04 · Employee, shift and attendance management

![Phân công nhân sự, xếp ca và chấm công](figures/flow-10.png)

Phân công nhân viên xác định phạm vi cơ sở. Bảng phân ca nối người với ca được công bố. Chấm công ghi giờ làm thực tế theo phân ca. Khi chốt tháng, hệ thống lưu kỳ công và dữ liệu chốt theo nhân viên để làm đầu vào tính lương.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `employee_assignment(employee_id) → employee(id)` | Gắn lịch sử phân công với nhân viên. |
| `employee_assignment(branch_id) → branch(id)` | Xác định cơ sở làm việc. |
| `scheduled_shift(template_id) → shift_template(id)` | Tham chiếu mẫu ca. |
| `shift_assignment(shift_id) → scheduled_shift(id)` | Xác định ca thực tế. |
| `shift_assignment(employee_id) → employee(id)` | Xác định người được xếp ca. |
| `attendance(assignment_id) → shift_assignment(id)` | Nối giờ công thực tế với phân ca. |
| `attendance(period_id) → attendance_period(id)` | Gom chấm công vào kỳ công. |

**Bảng vật lý** `employee` (employee), `assignment` (employee_assignment), `shift_record` (shift_template, scheduled_shift, shift_assignment, attendance, attendance_issue), `period_control` (attendance_period, employee_attendance_closing), `branch` (branch).

**Đối chiếu mã nguồn** `StaffService.assign, ShiftService.publish/register, AttendanceService.record/close`.

### 11. Tính lương, ứng lương và trả lương

FE-04 · Payroll preparation, advances and payment batches

![Tính lương, ứng lương và trả lương](figures/flow-11.png)

Tính lương dựa vào giờ công, đơn giá và quy tắc có hiệu lực. Các thành phần giữ nguồn tính. Khoản ứng đã chi được áp vào dòng lương của nhân viên. Trả lương có thể theo từng người hoặc theo lô, còn ứng lương và trả cuối kỳ tạo bút toán riêng.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `payroll_entry(period_id) → payroll_period(id)` | Gom dòng lương theo kỳ. |
| `payroll_component(payroll_entry_id) → payroll_entry(id)` | Nối thành phần với dòng tổng lương. |
| `payroll_component(attendance_id) → attendance(id)` | Truy về bản ghi chấm công khi có. |
| `advance_application(advance_id) → salary_advance(id)` | Xác định khoản ứng đã chi. |
| `advance_application(payroll_entry_id) → payroll_entry(id)` | Khấu trừ vào đúng dòng lương. |
| `salary_payment(payroll_entry_id) → payroll_entry(id)` | Gắn khoản đã trả với dòng lương. |
| `salary_payment(batch_id) → salary_payment_batch(id)` | Nối khoản trả vào lô nếu trả hàng loạt. |
| `financial_transaction(salary_payment_id) → salary_payment(id)` | Truy bút toán trả lương tới khoản thanh toán. |

**Bảng vật lý** `payroll_calculation` (branch_payroll_submission, payroll_entry, payroll_component), `period_control` (payroll_period), `payroll_disbursement` (salary_advance, advance_application, salary_payment, salary_payment_batch), `ledger_transaction` (financial_transaction), `financial_entry` (financial_entry), `shift_record` (attendance).

**Đối chiếu mã nguồn** `PayrollService.branchSettlement, calculate, confirm, advance, pay, payBatchWithEvidence`.

### 12. Cấp két, nộp két và bàn giao giữa ca

FE-05 · Branch cash drawer operations

![Cấp két, nộp két và bàn giao giữa ca](figures/flow-12.png)

Cấp và nộp két là hai phát sinh dòng tiền. Phiếu giao và phiếu nhận là hai bản ghi giữ cùng ngày nghiệp vụ và số thứ tự ca giao. Phiếu lưu số dự kiến và số thực đếm. Quản lý cơ sở xử lý chênh lệch. Báo cáo chốt quỹ đọc dữ liệu phát sinh trong két.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `cash_drawer_funding(account_id) → financial_account(id)` | Xác định tài khoản két được cấp. |
| `cash_drawer_remittance(account_id) → financial_account(id)` | Xác định két nguồn của khoản nộp. |
| `shift_cash_dispatch(branch_id) → branch(id)` | Ghi cơ sở của ca giao. |
| `shift_cash_handover(branch_id) → branch(id)` | Ghi cơ sở của ca nhận. |
| **JOIN ứng dụng** `shift_cash_handover(branch_id, business_date, shift_number) → shift_cash_dispatch(branch_id, business_date, shift_number)` | Ghép phiếu nhận với phiếu giao theo cơ sở, ngày nghiệp vụ và thứ tự ca giao. |

**Bảng vật lý** `financial_account` (financial_account), `drawer_operation` (cash_drawer_funding, cash_drawer_remittance, shift_cash_dispatch, shift_cash_handover), `file_record` (finance_attachment), `branch` (branch).

**Đối chiếu mã nguồn** `DrawerFundingService, ShiftCashHandoverService, CashClosingService.remit`.

### 13. Chốt quỹ cuối ngày và đối soát

UC-98, UC-101

![Chốt quỹ cuối ngày và đối soát](figures/flow-13.png)

Chốt quỹ so sánh tiền két theo hệ thống với số đếm thực tế trong ngày nghiệp vụ. Báo cáo trỏ đến phiên bản đang hiệu lực. Nếu kế toán trả báo cáo, cơ sở gửi phiên bản mới và dữ liệu phiên bản cũ vẫn tra cứu được.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `daily_cash_closing(account_id) → financial_account(id)` | Xác định két được chốt. |
| `cash_closing_report_revision(closing_id) → daily_cash_closing(id)` | Gom các lần nộp vào một phiếu chốt. |
| `cash_closing_report(closing_id, revision) → cash_closing_report_revision(closing_id, revision)` | Trỏ đến đúng số phiên bản bằng khóa ghép. |
| `cash_closing_revision_evidence(closing_id, revision) → cash_closing_report_revision(closing_id, revision)` | Chứng từ thuộc đúng phiên bản. |
| `cash_reconciliation(closing_id) → daily_cash_closing(id)` | Gắn lần đối soát vào phiếu chốt. |

**Bảng vật lý** `financial_account` (financial_account), `cash_closing_record` (daily_cash_closing, cash_closing_report_revision, cash_closing_revision_evidence, cash_closing_report, cash_reconciliation).

**Đối chiếu mã nguồn** `CashClosingService.preview, submit, reconcile, returnReport`.

### 14. Quỹ kế toán, đề nghị thanh toán và hoàn ứng

UC-102, UC-104, UC-107–UC-114 · Includes recurring expenses

![Quỹ kế toán, đề nghị thanh toán và hoàn ứng](figures/flow-14.png)

Quỹ chung tính theo tiền đã xác nhận nhận và các khoản đã chi. Đề nghị có thể gắn phiếu nhập hoặc phát sinh từ kỳ chi định kỳ. Kiểu đề nghị và ngưỡng quyết định cấp duyệt. Chứng từ dùng loại chủ sở hữu và ID do ứng dụng đối chiếu. Trạng thái đã chi lưu ngay trên bản ghi đề nghị.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `finance_expense_request(category_id) → finance_expense_category(id)` | Phân loại đề nghị để duyệt và tổng hợp. |
| `finance_request_history(request_id) → finance_expense_request(id)` | Lưu lịch sử duyệt và thanh toán. |
| `finance_expense_allocation(request_id) → finance_expense_request(id)` | Gắn các dòng phân bổ khoản chi nếu có. |
| `finance_recurring_expense_period(recurring_id) → finance_recurring_expense(id)` | Nối kỳ đến lịch chi lặp lại. |
| `finance_recurring_expense_period(request_id) → finance_expense_request(id)` | Gắn đề nghị chi đã tạo với kỳ. |
| **JOIN ứng dụng** `finance_attachment(owner_id) → finance_expense_request(id)` | Nối chứng từ theo owner_id với owner_type = EXPENSE_REQUEST. |
| **JOIN ứng dụng** `finance_attachment(owner_id) → finance_fund_transfer(id)` | Nối chứng từ nhận quỹ với owner_type = FUND_TRANSFER. |

**Bảng vật lý** `fund_transfer_record` (finance_fund_transfer), `expense_record` (finance_expense_request, finance_recurring_expense_period, finance_recurring_expense), `catalog_entry` (finance_expense_category), `activity_history` (finance_request_history), `effective_rule` (operating_policy), `file_record` (finance_attachment), `expense_detail` (finance_expense_allocation).

**Đối chiếu mã nguồn** `FinanceService.createFundTransfer, confirmFundTransfer, createRequest, review, pay, RecurringExpenseService`.

### 15. Khóa kỳ tài chính, báo cáo và xuất dữ liệu

UC-105, UC-123, UC-125

![Khóa kỳ tài chính, báo cáo và xuất dữ liệu](figures/flow-15.png)

Sổ cái tổng hợp bút toán theo tài khoản và truy được nguồn. Khóa kỳ kiểm tra chốt quỹ, chốt công, bảng lương, đề nghị chi, hoàn cọc và giao dịch SePay chưa xử lý. Báo cáo lọc theo kỳ và cơ sở. Xuất bảng tính đọc từ view nghiệp vụ và dữ liệu import.

| Khóa hoặc điều kiện nối ở view `gcmb` | Ý nghĩa |
| --- | --- |
| `financial_transaction(period_id) → financial_period(id)` | Gắn giao dịch với kỳ tài chính. |
| `financial_entry(transaction_id) → financial_transaction(id)` | Gom bút toán theo giao dịch. |
| `financial_entry(branch_id) → branch(id)` | Gắn bút toán với cơ sở nếu có. |
| `bank_transaction(account_id) → financial_account(id)` | Xác định tài khoản của giao dịch ngân hàng. |
| `source_import_record(batch_id) → source_import_batch(id)` | Truy bản ghi nguồn về đợt nhập. |
| `business_adjustment(period_id) → financial_period(id)` | Gắn điều chỉnh nghiệp vụ vào kỳ tài chính. |

**Bảng vật lý** `ledger_transaction` (financial_transaction, business_adjustment), `financial_entry` (financial_entry), `booking` (bill), `bank_transaction` (bank_transaction), `cash_closing_record` (daily_cash_closing), `period_control` (financial_period), `activity_history` (audit_event), `expense_record` (finance_expense_request), `report_io` (source_import_record, source_import_batch), `customer_money_record` (deposit_entry), `expense_detail` (expense_payment), `branch` (branch), `financial_account` (financial_account).

**Đối chiếu mã nguồn** `FinancialPeriodService, MonthlyPerformanceService, AccountingWorkbookService`.

## Điểm cần thống nhất khi ghép vào Report 4

- Đổi mô tả mục 3.4 sang 39 bảng vật lý. Các tên cũ trên sequence diagram có thể giữ dưới dạng tên view `gcmb`.
- Report 4 gốc liệt kê 110 loại bản ghi. Catalog V86 có thêm `operating_policy` trong `effective_rule` và `salary_payment_batch_evidence` trong `payroll_disbursement`.
- Snapshot VAT và trạng thái meInvoice lưu ở `gcmb_store.booking`, lần lượt trong dòng `kind='bill'` và `kind='tax_invoice_request'`.
- Thu tiền, chi tiền, ghi nhận nhập kho và ghi nhận hóa đơn là các nghiệp vụ riêng. Đọc khóa nguồn của giao dịch để phân biệt nguồn phát sinh khi lập báo cáo.
- Nguồn đối chiếu trong repo gồm [trạng thái triển khai V86](../Database%2039%20Tables%20Active.md), [luồng quỹ và chi phí](../Finance%20Fund%20and%20Expense%20Workflow.md), [trạng thái nhân viên phục vụ](../Food%20Order%20Staff%20Availability.md), [sự cố thiết bị](../Equipment%20Incidents%20UC70-UC76.md) và [MISA meInvoice](../MISA%20meInvoice%20Integration.md).
