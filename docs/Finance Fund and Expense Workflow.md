# Quỹ kế toán, đề nghị thanh toán và hoàn ứng

## Accountant financial overview data

The accountant overview reads canonical accounting transactions first and fills branches without canonical income from imported source records for the selected date range. When both Kiot invoices and booking rows exist for a branch, invoice rows take precedence to avoid counting the same revenue twice. Synthetic source rows remain labeled as simulated; imported files do not provide operating expense figures. The overview filters by day, month, year, date range, and branch. All cash-flow figures use transaction dates; there is no separate date-basis selector. Shift filtering is unavailable because the accounting transaction feed does not contain an operational shift field.

### Spreadsheet source imports

Booking workbooks and KiotViet invoice exports can be retained in `gcmb.source_import_batch` and `gcmb.source_import_record`. Batches are scoped to a branch and identified by source-file SHA-256; source rows retain their workbook sheet/row, business date, source key, and original values as JSONB. `backend/scripts/import_september_2026_source_records.py` imports the supplied September 2026 workbooks for Hồ Tây (branch code `HO_TAY`, displayed name GenZ Cinema Nhật Chiêu), Hoàng Công Chất, and Hoa Bằng. `backend/scripts/generate_september_2026_other_branch_data.py` creates clearly marked synthetic booking and invoice rows for the remaining 16 branches (60 of each per branch); `backend/scripts/generate_november_2026_all_branches_data.py` inserts 60 synthetic bookings and 60 synthetic invoices for each of the 19 active branches for 01–21 November 2026. These rows use source system `SYNTHETIC_DEMO`. The **Báo cáo & thống kê** report reads these import tables and labels synthetic rows in the detail table. For branches without imported invoices in the selected range, it also reads settled operational bills and their payments; this fallback does not duplicate branches that already have imported invoice rows. Its expense totals and expense analysis come from the paid operating-expense report. Source imports do not create canonical `booking`, `bill`, `payment`, or financial-ledger rows, so they do not appear in operational booking/payment screens. The accountant overview uses imported source income as a fallback only for branches without canonical income; source costs are unavailable there. Reconcile source totals before any future promotion to operational records to avoid duplicate revenue. The import schema is in `backend/scripts/source_import_schema.sql`; it was applied directly because the connected database has a later Flyway version than this checkout.

This document describes the operational finance workflows delivered for UC102–UC120. It supersedes the earlier branch-fund allocation interpretation for UC103.

## Roles and scope

- **Head Office Manager:** records transfers to the accountant's chain-wide operating fund, approves payment requests above the configured threshold and reimbursements above 3,000,000 VND, and views requests and supporting documents from every branch.
- **Accountant:** confirms receipt of incoming transfers, owns the shared expense categories, reviews eligible requests, records completed payments, and views chain-wide expense history.
- **Branch Manager:** creates payment requests and requests reimbursement for business expenses they paid personally; can see only the currently assigned branch's requests.
- **Receptionist:** has no permission to create reimbursement or payment requests in this workflow.

## Fund received from Head Office (UC102–UC104)

1. Head Office Manager enters the amount and transfer date and may record the bank transaction reference. Saving the transfer request does not depend on the optional receipt upload.
2. The request is stored with a generated business code in `FUND-YYMMDD-XXXXXXXX` format and immediately appears in the accountant queue. The transfer receipt can be uploaded with the request or added later while it is awaiting confirmation.
3. The receipt is stored on the backend's local attachment directory and can be previewed in the authenticated application. The Accountant checks the receipt when present, verifies the incoming bank transaction, and confirms receipt. The available accountant balance increases only after this confirmation. A missing receipt does not prevent manual bank verification and confirmation.
4. This is one chain-wide fund. There is no branch allocation step. The displayed balance equals confirmed incoming transfers less completed expense payments.

Database UUIDs remain the technical primary keys. `FUND`, `EXP`, and `CAT` codes are human-readable identifiers; the random suffix avoids collisions within a date.

## Expense categories (UC115–UC119)

Accountant creates and updates shared categories such as food purchases, beverage purchases, and repairs. Removing a category deactivates it instead of deleting its database row, so historical expenses keep their original category. Deactivated categories cannot be selected for new requests.

## Nộp tiền khỏi két và bàn giao ca

- Khi chuyển từ **Nộp tiền khỏi két** về **Báo cáo cuối ngày**, màn hình tải lại báo cáo theo ngày đang chọn. Số dư và hạn mức nộp chỉ dùng cho tab nộp tiền. Việc chuyển tab không ghi nhận giao dịch.
- Quản lý cơ sở vào **Chốt quỹ cuối ngày → Nộp tiền khỏi két** và chọn ngày nguồn từ hôm qua trở về trước theo giờ của cơ sở. Có thể chọn ngày đã chốt quỹ. Quy tắc nhắc nộp theo chu kỳ 5 ngày đã được bỏ.
- Số có thể nộp là số tiền còn trong két đến hết ngày nguồn, trừ các khoản tiền ra sau ngày đó, tối đa bằng số dư két hiện tại. Tiền thu hoặc cấp vào két sau ngày nguồn chỉ đủ điều kiện khi chọn một ngày nguồn bao gồm các khoản đó và ngày đã kết thúc.
- Khoản nộp được ghi ở thời điểm tiền thực sự rời két, làm giảm số dư hiện tại và xuất hiện trong báo cáo của ngày ghi nhận. Kỳ tài chính của thời điểm ghi nhận phải đang mở. Báo cáo đã gửi của ngày nguồn giữ số liệu đã lưu.
- Quản lý cơ sở gửi được yêu cầu cấp lại tiền két khi số dư két tại thời điểm gửi bằng 0đ hoặc âm và chưa có yêu cầu chờ thanh toán. Số tiền đề nghị từ 500.000đ đến 1.000.000đ.
- Số tiền dự kiến giao ở ca chưa gửi trong ngày hiện tại lấy từ số dư két lúc xem hoặc xác nhận. Nếu tiền được nộp sau khi đã gửi bàn giao, số dự kiến nhận trừ khoản nộp phát sinh đến hết ngày của ca nhận. Các phiếu giao và nhận đã lưu vẫn tra cứu được theo số tiền tại lúc xác nhận.
- `GET /api/v1/branch-management/cash-closing/remittances/preview` trả số dư hiện tại, số có thể nộp và ngày nguồn muộn nhất. Trường `date` của API ghi khoản nộp là ngày nguồn. `fullSweep` là cờ tùy chọn và mặc định là `false`. Migration `V80__drawer_remittance_source_date.sql` lưu ngày nguồn cạnh thời điểm ghi nhận, còn các phiếu cũ giữ dữ liệu đã ghi.

## Payment requests and reimbursements (UC107–UC114)

Trong **Chi phí & đề nghị** của Quản lý cơ sở, biểu mẫu đặt thông tin khoản chi cạnh tệp đính kèm trên màn hình rộng và chuyển về một cột trên màn hình hẹp. Lịch sử và số đề nghị theo trạng thái nằm ngay bên dưới. Dữ liệu đề nghị được lưu trước khi tải tệp. Có thể bổ sung tệp tải lỗi từ lịch sử.

- **Đề nghị thanh toán** của cơ sở thu tên người nhận, ngân hàng và số tài khoản. API `POST /api/v1/branch-management/finance/requests` nhận `beneficiaryName`, `bankName` và `bankAccount`. Kế toán thấy sẵn cả ba trường khi chọn chuyển khoản. Với đề nghị cũ còn thiếu thông tin, quản lý đã gửi dùng **Bổ sung thông tin nhận tiền** trong lịch sử. API `PUT /api/v1/branch-management/finance/requests/{id}/recipient` áp dụng cho đề nghị chưa kết thúc thuộc kỳ mở và ghi lại người bổ sung cùng thời điểm. Kế toán tải lại danh sách để thấy thông tin đã lưu.
- **Hoàn ứng tiền đã chi** lấy tên chủ tài khoản, ngân hàng và số tài khoản từ hồ sơ của chính quản lý đang gửi. Hệ thống lưu thông tin theo đề nghị và dùng ngày gửi theo giờ Việt Nam khi không có `expenseOn`. Nội dung mua là tùy chọn. Quản lý cập nhật thông tin ngân hàng tại **Thông tin tài khoản**. Khoản **trên 3.000.000 ₫** qua Quản lý cấp cao duyệt trước khi Kế toán thanh toán. Khoản **đến 3.000.000 ₫** chuyển thẳng vào hàng chờ Kế toán. Khi chọn phiếu nhập kho, backend tính ngưỡng theo tổng giá trị phiếu đã xác thực.
- Đề nghị thanh toán vẫn dùng ngưỡng từ **Chính sách vận hành**. Migration V77 chuyển các khoản hoàn ứng trên ngưỡng chưa thanh toán hoặc từ chối, còn ở hàng chờ Kế toán hoặc đã được Kế toán duyệt, sang **Chờ quản lý cấp cao duyệt** nếu chưa có lượt duyệt của Quản lý cấp cao.
- Rejection records the actor, time, and reason. Review and approval can occur before payment. The Accountant's combined approval and payment action requires a payment proof file before either step is recorded.
- The Accountant provides payment proof and may enter a bank reference. The system checks the shared balance under a transaction lock, rejects insufficient funds, records the payment in the branch/category history, and deducts the amount once. Missing payment proof returns MSG95.
- UC120 history is read-only. Head Office Manager and Accountant can see all branches; a Branch Manager sees their assigned branch only.

Khi lập phiếu trong **Kho hàng → Ghi nhận nhập hàng**, Quản lý cơ sở nhập **Tên phiếu nhập** (tối đa 200 ký tự) để mô tả nội dung mua. Danh sách chọn phiếu trong **Hoàn ứng tiền đã chi** hiển thị tên ở dòng chính, mã phiếu, nhà cung cấp và thời điểm nhận ở dòng dưới. Lịch sử đề nghị cũng hiển thị tên cùng mã của phiếu đã liên kết.

API nhập kho nhận và trả về `receiptName`. Yêu cầu từ phiên bản cũ không gửi trường này nhận tên mặc định **Phiếu nhập kho**. API hoàn ứng trả về `receipt_name` cho các phiếu có thể chọn và các phiếu đã liên kết. Migration `V78__stock_receipt_names.sql` bổ sung tên cho phiếu cũ từ tối đa hai mặt hàng trong phiếu, kèm số mặt hàng còn lại khi có. Phiếu thiếu thông tin mặt hàng dùng tên mặc định.

## Đơn giá giờ tại cơ sở

- Trong **Ca làm và chấm công → Đơn giá giờ**, chọn nhân viên để tự điền mức đang áp dụng vào ô **Đơn giá (đ/giờ)** theo **Ngày hiệu lực** trên form. Đổi ngày sẽ tải mức áp dụng cho ngày mới. Nếu ngày đó chưa có mức giá, ô để trống để quản lý nhập.
- `GET /api/v1/branch-management/payroll/hourly-rates` nhận `employeeId` và `effectiveFrom` (`YYYY-MM-DD`), đọc theo cơ sở trong phiên và trả `{ "amount": ... }` hoặc `{}` nếu chưa có mức giá áp dụng. Chỉ khi bấm **Lưu đơn giá** thì form mới gửi yêu cầu ghi.

## Ứng lương và thanh toán cuối kỳ

- **Lương nhân viên → Ghi nhận ứng lương** mở theo cơ sở đang lọc trên bảng lương. Kế toán có thể đổi cơ sở hoặc xem tất cả. Danh sách chỉ gồm nhân viên đang hoạt động có phân công hiện hành. Khi chọn người, form hiển thị ngân hàng, số tài khoản và chủ tài khoản trong hồ sơ cùng hạn mức có thể ứng. Thông tin còn thiếu hiện “Chưa cập nhật”. Đổi cơ sở sẽ bỏ chọn nhân viên. Đổi người nhận sẽ xóa số tiền, kết quả, mã tham chiếu và thông tin nhận lương cũ.
- API Kế toán `GET /api/v1/accounting/payroll/options` trả thêm `employees[].branch_id`. Chỉ khi chọn nhân viên, `GET /api/v1/accounting/payroll/{month}/available/{employee}` mới trả thêm `recipient` gồm `branch_id`, `bank_name`, `bank_account`, `bank_holder`. Form gửi thêm `branchId` trong `POST /api/v1/accounting/payroll/{month}/advance`. Khi ghi khoản đã chi, backend kiểm tra cơ sở này với phân công hiện hành. Yêu cầu cũ thiếu `branchId` vẫn dùng cơ sở hiện hành.
- Sau khi Quản lý cơ sở gửi bảng lương, kế toán vẫn có thể ghi nhận ứng lương nếu nhân viên chưa nhận lương cuối kỳ của tháng đó. Khoản ứng phải nằm trong số lương còn có thể ứng và số còn phải trả.
- Khoản ứng đã chi được ghi riêng, trừ quỹ một lần và khấu trừ vào số lương còn phải trả. Lương gốc giữ nguyên. Ví dụ lương 440.000đ đã ứng 100.000đ thì còn phải trả 340.000đ.
- Khi lương cuối kỳ đã được ghi nhận thanh toán thành công, hệ thống chặn ứng thêm cho nhân viên đó trong cùng kỳ.

### Thưởng theo giờ công

- Quản lý cấp cao vào **Chính sách vận hành → Thưởng theo giờ công** để đặt số tiền thưởng, ngưỡng giờ công theo tháng và chọn **Có hiệu lực từ ngày**. Cấu hình mặc định thưởng 100.000 ₫ khi tổng giờ công đã ghi nhận vượt 100 giờ. Số tiền 0 ₫ tắt khoản thưởng từ ngày hiệu lực.
- Ngưỡng là số nguyên từ 1 đến 744 giờ. Nhân viên đúng bằng ngưỡng chưa được thưởng. Hệ thống tính một khoản thưởng cho mỗi nhân viên trong tháng, cộng giờ công ở tất cả cơ sở. Xem trước, tổng hợp lương và hạn mức ứng dùng cùng chính sách theo tháng. Các bảng lương đã gửi tiếp tục dùng kết quả đã lưu.
- Mỗi thay đổi có hiệu lực từ ngày đầu tháng sau hoặc một tháng về sau và được lưu vào lịch sử cùng lý do. `GET /api/v1/head-office/operating-policies` trả thêm `thresholdHours`. `PUT /api/v1/head-office/operating-policies/ATTENDANCE_REWARD` nhận `thresholdHours` cùng các trường `amount`, `effectiveFrom`, `reason`, `expectedLatestId`. Migration dùng chung `V75__configurable_attendance_reward.sql` bổ sung cấu hình mặc định cho cả hai bộ lịch sử Flyway.

### Tiền phạt đi muộn

- Flyway chạy `V87__attendance_late_penalty.sql` khi backend khởi động. Trên store39, cột `gcmb_store.shift_record.attendance__late_penalty` được đưa ra view `gcmb.attendance` với tên `late_penalty`. Với cấu trúc dùng bảng `gcmb.attendance`, migration thêm cột trực tiếp. Các ghi chú cũ được giữ nguyên và không tạo khoản phạt.
- `POST /api/v1/branch-management/attendance/{assignmentId}/record` nhận `latePenalty` cho từng ca. Giá trị null hoặc thiếu trường nghĩa là không đánh dấu đi muộn. Số nguyên từ 0 đến 15 chữ số biểu thị đi muộn với số tiền tương ứng bằng đồng, chỉ áp dụng khi `status` là `WORKED`. Bảng công ngày và tháng trả lại trường này trên từng dòng. Ghi lại cùng phân công thay thế số tiền cũ.
- `GET /api/v1/branch-management/payroll/{month}/summary` cộng các khoản theo nhân viên tại cơ sở đang chọn vào `penalty`, điền sẵn `reason` khi có phạt và trừ một lần vào `net`. Ví dụ hai ca phạt 20.000đ và 30.000đ thì ô **Tiền phạt** hiện 50.000đ. Nếu quản lý sửa thành 10.000đ, lương chỉ trừ 10.000đ.
- Chốt công khóa các ca. Số tiền chỉnh ở **Thưởng / phạt** chỉ lưu khi gửi kế toán. API `preview` và `submit` dùng `penalty` làm tổng phạt cuối cùng, kể cả khi sửa về 0. Phần lương đã gửi dùng số đã lưu. Vẫn có thể điều chỉnh khi chờ cơ sở khác theo quy tắc hiện hành.

## Evidence storage and access

Finance receipts and supporting documents are stored on the backend host in `GCMB_ATTACHMENT_STORAGE_DIR` (default: `./data/attachments`) and are not uploaded to Google Drive. Equipment asset images and incident evidence use the same local attachment directory. Configure this path on a persistent local volume for deployments where backend containers or instances can be replaced. Binary files stay out of Git; metadata and a SHA-256 hash are stored in PostgreSQL. Authenticated attachment endpoints stream files inline after role and branch-scope checks. The frontend fetches evidence with the session cookie and shows it in an in-app preview dialog, avoiding direct browser navigation to the protected API URL. Existing records that reference files previously stored on Drive are not migrated automatically; upload those files again to create local copies.

The Accountant sidebar groups destinations under **Tổng quan**, **Thu chi & thanh toán**, **Đối soát & kiểm soát**, and **Nhân sự & chi phí**. Each group expands to its existing route; the top-level destination set remains Tổng quan tài chính, Báo cáo & thống kê, Thu & cấp quỹ, Chi & hoàn ứng, Hoàn tiền cọc, Hóa đơn thuế, Đối soát chốt quỹ, Lương nhân viên, and Báo cáo chi phí. The financial overview and report share a compact ledger-focused design with KPI cards, trend charts, tables, and labeled filters. The overview reads live accounting APIs and has no sample-data mode. It filters by day, month, year, date range, and branch. It shows cash comparisons with the preceding calendar period, income and expense trends, pending work, expense composition, branch revenue, and recent transactions. Payment-method breakdowns remain in Báo cáo & thống kê. The detailed cash-closing table, SePay exception queue, expense/reimbursement table, and period status panel are not shown on the overview; SePay exception review remains available in **Báo cáo & thống kê → Giao dịch**. The **Giao dịch gần đây trong kỳ** table supports the selected range and branch, an optional transaction date, page-size selection, and pagination. **Báo cáo & thống kê** places period, year, date-range, and branch controls directly below the page title. These filters apply to the five report views, summary figures, transaction ledger, and operating-expense analysis; the ledger supports search and 10/25/50-row pagination. Expense analysis shows cost structure, cost by branch, and a grouped comparison of branch income, expense, and net operating difference. Selecting a cost category filters its trend; its detail action opens the expense report with the selected dates, category, and branch scope. The payroll category opens the salary register for the selected month and, when one branch is selected, that branch. The period-close view summarizes passed and pending checks before locking and shows the current status of each financial period. The report page omits the duplicate monthly results table and comparison panel. The fund page shows the shared balance and three tabs: incoming transfers (including transfer date and request-created timestamp), outgoing requests, and expense category maintenance. Categories can be created, edited, and deactivated; deactivation preserves references in historical requests. The expense page remains separate with two views: requests waiting for accountant action and closed history (paid or rejected), each filterable by branch or chain-wide. Incoming, outgoing, request, reimbursement, and history tables scroll vertically within a bounded area with sticky column headers; each request remains a single horizontal row. Approval and rejection use an in-app confirmation dialog. Branch managers can create requests and upload supporting evidence, but cannot approve or record payment.

Trong **Báo cáo & thống kê → Chốt kỳ**, Kế toán bấm **Mở lại kỳ** ở dòng tháng đã khóa trong **Danh sách kỳ tài chính**, nhập lý do (tối đa 1.000 ký tự) và xác nhận. Màn hình chuyển đến tháng vừa được mở lại. Trạng thái **Đang mở** hiển thị riêng với số điều kiện khóa kỳ đã đạt. Khi khóa lại, hệ thống kiểm tra toàn bộ điều kiện chốt kỳ. Các khóa kỳ công và kỳ lương vẫn do luồng nghiệp vụ riêng quản lý.

Bấm **Xem giao dịch kỳ này** để chọn giao dịch sổ tiền có thể điều chỉnh. Nhập số tiền tăng hoặc giảm và lý do. Đối với kỳ cũ đang mở, hệ thống ghi bút toán riêng vào ngày ghi sổ của giao dịch gốc và lưu ngày thực hiện, người thực hiện, lý do, chứng từ nếu có. Giao dịch thuộc kỳ đã khóa cần mở lại kỳ gốc trước khi điều chỉnh. API từ chối thao tác với HTTP 409 nếu kỳ gốc đang khóa.

Điều kiện **Đối soát tiền mặt** hiển thị riêng số phiếu đã lập đang chờ đối soát hoặc bổ sung và số cặp ngày–quỹ có phát sinh tiền mặt chưa lập phiếu. **Xem phiếu chờ đối soát** mở danh sách phiếu đã lập của tháng đang chọn. Khi khóa lại, toàn bộ điều kiện phải đạt.

Hai nút **Xem giao dịch kỳ này** và **Xem phiếu chờ đối soát** nằm cùng một nhóm thao tác ngay dưới tiêu đề Chốt kỳ và tự xuống hàng khi màn hình hẹp.

Kế toán có thể xác nhận hoặc trả lại phiếu lịch sử ở kỳ đang mở. API kiểm tra ngày phiếu theo định dạng `YYYY-MM-DD`, khóa bản ghi kỳ khi xác nhận và so sánh số tiền nguồn theo giá trị VND để các biểu diễn như `120000` và `120000.00` được xem là cùng số tiền.

**Lịch sử khóa và mở kỳ** hiển thị từng lần thao tác, trạng thái, tài khoản, thời gian theo giờ Việt Nam và lý do hoặc ghi chú. API `POST /api/v1/accounting/financial-periods/{month}/reopen` yêu cầu `confirmed: true` và `reason`. Kế toán tra cứu lịch sử qua `GET /api/v1/accounting/financial-periods/history`. Migration `V79__allow_financial_period_reopen.sql` điều chỉnh trigger riêng của kỳ tài chính và bổ sung nhật ký cho những kỳ đã khóa từ trước mà chưa có bản ghi khóa kỳ.

The Head Office Manager opens **Cấp quỹ và phê duyệt chi → Cấp quỹ** to see pending fund requests and transfer history. **Cấp Quỹ kế toán** opens a dialog for the amount, transfer date, bank reference and optional receipt. Submitting sends the request to the Accountant for confirmation. The transfer list scrolls vertically with a fixed header. The separate payment and reimbursement tab supports branch filtering before review.

Trên **Tổng quan** của Quản lý cấp cao, chuông vàng nổi trên màn hình và nhấp nháy khi có cảnh báo chưa đọc. Có thể kéo chuông hoặc dùng phím mũi tên khi nút được chọn. Bấm chuông để xem mức độ, phạm vi và nội dung cảnh báo. Mỗi trang cảnh báo được đánh dấu đã đọc khi mở. Đóng bảng bằng nút **Đóng**, bấm ra ngoài hoặc nhấn **Escape**. Chuông tự ẩn khi đã đọc hết và hiện lại khi báo cáo tải được cảnh báo mới hoặc nội dung cảnh báo thay đổi. Trạng thái đã đọc được lưu theo tài khoản trên trình duyệt. Chế độ giảm chuyển động hiển thị chuông vàng tĩnh cùng số cảnh báo chưa đọc. Từ danh sách **Đề nghị chi chờ duyệt**, chọn **Xem đề nghị** để mở **Cấp quỹ và phê duyệt chi → Đề nghị thanh toán và hoàn ứng**.

Chọn **Phạm vi báo cáo** cho toàn chuỗi hoặc một cơ sở và chọn kỳ ngày, tháng hoặc năm. **Xuất CSV** tải báo cáo tài chính theo phạm vi và kỳ đang xem. Biểu đồ **Xu hướng kinh doanh** hiển thị doanh thu, chi phí và lợi nhuận. Bật **So sánh kỳ trước** để xem thêm doanh thu và lợi nhuận kỳ trước. Có thể xếp hạng cơ sở theo doanh thu, lợi nhuận hoặc tỷ lệ lấp đầy và chọn tên cơ sở để xem chi tiết.

**Ưu tiên điều hành** hiển thị cảnh báo vận hành, lợi nhuận âm và các trường hợp doanh thu hoặc lợi nhuận giảm từ 20% so với kỳ trước. **Xem chi tiết** mở báo cáo, cơ sở hoặc sự cố thiết bị liên quan. **Cơ cấu doanh thu** phân tách tiền mặt, chuyển khoản và cọc tịch thu theo số tiền thực tế.

### So sánh chỉ số của Quản lý cấp cao

- **Tổng quan** hiển thị sáu thẻ gồm Doanh thu vận hành, Chi phí vận hành, Lợi nhuận vận hành, Biên lợi nhuận, Tỷ lệ lấp đầy và Lượt đặt không hủy. Ba thẻ đầu so sánh với kỳ liền trước. Tỷ lệ lấp đầy và lượt đặt không hủy tính theo tháng ghi trên thẻ. Khi xem theo năm, hai thẻ này dùng tháng hiện tại cho năm nay và tháng 12 cho năm trước.
- **Báo cáo kinh doanh** mở thẳng phần Báo cáo & thống kê với bốn thẻ **Thu chi**, **Doanh thu**, **Chi phí** và **So sánh cơ sở**. Bộ lọc **Xem theo** cho phép chọn Ngày, Tháng hoặc Năm. Có thể thu hẹp khoảng ngày trong tháng hoặc năm. Bốn chỉ số Doanh Thu, Chi phí vận hành, Lợi Nhuận và Giao dịch đều so với kỳ liền trước trên cùng phạm vi cơ sở.
- Doanh Thu của báo cáo lấy tiền khách đã trả trên hóa đơn nguồn hoặc hóa đơn vận hành đã tất toán theo quy tắc nguồn ở trên. Lợi Nhuận lấy khoản thu này trừ chi phí vận hành đã thanh toán. Giao dịch đếm các dòng booking và hóa đơn trong báo cáo nguồn. Các kỳ dùng cùng cách tính.
- Kỳ ngày so với ngày liền trước. Tháng đầy đủ so với cả tháng trước. Khoảng ngày trong tháng hoặc năm được lùi theo lịch và giới hạn ở ngày cuối của tháng tương ứng nếu cần. Tỷ lệ được tính bằng chênh lệch chia cho trị tuyệt đối của giá trị kỳ trước. Dấu **—** biểu thị thiếu số liệu hoặc giá trị kỳ trước bằng 0. Chi phí giảm dùng màu xanh, chi phí tăng dùng màu đỏ.
- API `GET /api/v1/accounting/reports/financial-overview` hỗ trợ thêm `compare=previous-day|previous-month|previous-year` cho các kỳ theo lịch. API `GET /api/v1/accounting/reports/source-imports` cho phép Quản lý cấp cao xem tối đa 366 ngày. Tham số `summaryOnly=true` trả về `receipts` và `recordCount` để đối chiếu kỳ trước theo cùng quy tắc chọn nguồn.

## API overview

- `/api/v1/head-office/finance`: chain view, create incoming fund transfer, upload its receipt to local storage separately, approve/reject high-value request.
- `GET /api/v1/head-office/finance/requests/pending`: Head Office Manager only. Returns the requests in `WAITING_HEAD_OFFICE`, `WAITING_APPROVAL` or `WAITING_MANAGER`, with the same row shape as `requests` in `/head-office/finance` (attachments, history, allocations, stock receipts). The chain dashboard uses it instead of downloading every request.
- `/api/v1/head-office/dashboard/revenue-mix`: Head Office Manager payment-method totals for an inclusive date range, optionally scoped to a branch.
- `/api/v1/accounting/dashboard-details`: accountant payment-method totals over an inclusive `from`/`to` date range, optionally scoped to a branch; omitting dates returns the selected month.
- `/api/v1/accounting/finance`: accountant balance, fund confirmation, category maintenance, request review and payment.
- `/api/v1/branch-management/finance`: branch view and payment/reimbursement request creation.
- `/api/v1/finance/attachments/{id}`: authenticated inline local evidence access.

V40 adds finance transfers, categories, requests, attachments and request history. It does not modify deposit/refund records or branch balances.

### Bộ lọc và danh sách phê duyệt quản lý cấp cao

Hai tab Cấp quỹ và Đề nghị thanh toán/hoàn ứng có bộ lọc khoảng ngày; bảng kết quả hiển thị dạng danh sách cuộn trong khung có tiêu đề cột cố định. Báo cáo chi phí của quản lý cấp cao mở trực tiếp từ menu và hiển thị 5 nhóm chi mỗi trang. Biểu mẫu chi và hoàn ứng chỉ cho chọn hạng mục chi vận hành, không liệt kê nhóm CAPEX/Đầu tư.

Trong **Báo cáo chi phí** của Quản lý cấp cao, thẻ **Tổng chi phí** nằm ngay dưới tiêu đề và phía trên bộ lọc. Thẻ hiển thị tổng tiền vận hành và đầu tư trong phạm vi lọc, kèm số khoản chi ở chế độ **Theo ngày chi** hoặc số dòng ghi nhận ở chế độ **Theo phân bổ**. Nút **Tải lại** nằm cạnh tiêu đề. Bảng hiển thị nhãn nhóm chi theo từng dòng, căn phải các cột số và cho phép cuộn ngang trong khung bảng trên màn hình hẹp.

Hai tab phê duyệt cấp quỹ và đề nghị chi dùng chung ngôn ngữ giao diện: tiêu đề phân cấp theo vai trò, tóm tắt số liệu, bộ lọc nằm trong một vùng riêng, bảng cuộn có tiêu đề cố định và thao tác rõ ràng. Trên màn hình nhỏ, bộ lọc và chỉ số chuyển thành một cột để tránh tràn ngang.

### Báo cáo, hoàn cọc và đề nghị chi của Kế toán

- **Báo cáo chi phí** hiển thị thẻ **Tổng chi** phía trên các bộ lọc. Thẻ cộng tiền đã thanh toán cho cả vận hành và đầu tư theo phạm vi lọc, còn cột **Nhóm chi** nhận diện từng khoản trong bảng.
- **Hoàn tiền cọc** lọc theo cơ sở và khoảng ngày gửi yêu cầu theo giờ Việt Nam, gồm cả ngày đầu và ngày cuối. Có thể chỉ nhập một đầu khoảng. Phạm vi này áp dụng cho các số liệu tổng quan. Danh sách kết hợp thêm bộ lọc trạng thái và từ khóa trước khi chia 10 yêu cầu mỗi trang. `GET /api/v1/accounting/deposits/refund-requests` trả thêm `branchId` để lọc theo mã định danh của cơ sở.
- Tệp minh chứng hoàn cọc ưu tiên Cloudinary khi bật, sau đó dùng S3 nếu đã cấu hình bucket. Khi tắt Cloudinary và để trống bucket S3, backend lưu tệp trong `GCMB_ATTACHMENT_STORAGE_DIR`. Tệp vẫn được kiểm tra định dạng và giới hạn 20 MB, sau đó được mở qua API có xác thực.
- **Chi và hoàn ứng → Đề nghị thanh toán và hoàn ứng** lọc theo ngày trên đề nghị, tức ngày gửi với đề nghị thanh toán mới và ngày đã chi với đề nghị hoàn ứng. Hai bộ lọc **Từ ngày** và **Đến ngày** kết hợp với cơ sở và trạng thái trước khi chia trang. Tab **Lịch sử thanh toán và hoàn ứng** dùng cùng trường ngày.

### Chuyển khoản lương theo lô (UC-91–97)

1. Trong **Lương nhân viên → Bảng lương**, chọn tháng lương và một cơ sở. Có thể lọc thêm theo trạng thái hoặc nhân viên. **Chọn tất cả** chọn toàn bộ kết quả đủ điều kiện theo bộ lọc qua mọi trang. Có thể bỏ chọn từng người. Các dòng đã trả, có thực nhận bằng 0 hoặc thiếu thông tin tài khoản nhận không được đưa vào lô.
2. Chọn **Lập lô chuyển khoản** để kiểm tra tài khoản nhận và tổng tiền. **Tải Excel người nhận** xuất đúng các nhân viên đã chọn dưới dạng bảng đối chiếu chung, gồm ngân hàng nhận, số tài khoản dạng văn bản, chủ tài khoản, số tiền và nội dung. Dùng mẫu của ngân hàng chuyển nếu cổng ngân hàng yêu cầu định dạng riêng. Kế toán lập lệnh ở ngân hàng và đối chiếu kết quả tại đó.
3. Sau khi ngân hàng chuyển thành công cho toàn bộ người nhận trong lô, chọn **Ngày thanh toán**, tải một **Chứng từ chuyển khoản** dạng ảnh hoặc PDF tối đa 20 MB, rồi xác nhận một lần. Nếu chỉ một phần giao dịch thành công, chỉ chọn những người đã nhận tiền để ghi nhận. Có thể dùng **Ghi nhận kết quả từng người** từ chi tiết lương để lưu từng kết quả và chứng từ.
4. Backend kiểm tra phiên bản bảng lương, cơ sở, số dư quỹ đủ cho cả lô và kỳ tài chính đang mở tại ngày thanh toán. Hệ thống lưu lô, đánh dấu tất cả người nhận đã trả và ghi một bút toán chi lương cho mỗi người trong cùng giao dịch. Yêu cầu gửi lại cùng mã và nội dung trả về lô đã lưu. Lương của nhân viên làm ở nhiều cơ sở vẫn được trả một lần cho mỗi tháng, theo số thực nhận đã chốt.
5. **Lịch sử thanh toán** lọc theo tháng thanh toán thực tế, độc lập với tháng tính lương. Kế toán mở **Chi tiết lô chuyển khoản** để xem người nhận và tải chứng từ chung. Lịch sử tìm được theo tên tệp hoặc tên người nhận. Mã và ngân hàng của các lô ghi theo mẫu cũ tiếp tục tra cứu được. Với giao dịch riêng lẻ chưa thành công, lịch sử dùng ngày ghi nhận.

API chỉ dành cho Kế toán. `POST /api/v1/accounting/payroll/{month}/payment-batches` nhận multipart với `command` JSON gồm `requestId`, `selection` (`version`, `branchId`, `employeeIds`), `paymentDate` và một phần `proof` chứa tệp. Yêu cầu JSON cũ tiếp tục nhận `bankName` và `reference`. Endpoint xuất XLSX nhận trực tiếp `selection`. Lịch sử trả `batch_id` và `batch_evidence_name` cho lô có chứng từ. Kế toán tải tệp qua `GET /api/v1/accounting/payroll/payment-batches/{id}/evidence`. Flyway V82 lưu một chứng từ cho mỗi lô và giữ dữ liệu tham chiếu của các lô cũ. [Hướng dẫn tương thích Flyway](Flyway%20V66-V67%20Compatibility.md)

### Quản lý hạng mục chi phí

Màn hình hạng mục có danh sách tra cứu theo tên, nhóm và trạng thái. Nút **Thêm hạng mục** hoặc **Sửa** mở biểu mẫu bên cạnh danh sách. Biểu mẫu gồm tên, nhóm, cách ghi nhận, số tháng khi phân bổ, mô tả tùy chọn và hai quy tắc hóa đơn/hoàn ứng. Loại và tính chất được lưu theo dữ liệu sẵn có khi sửa. Hạng mục mới dùng giá trị mặc định vận hành và biến đổi. Hạng mục đã được tham chiếu có thể ngừng dùng để giữ lịch sử.

### Theo dõi quỹ và chi định kỳ của Kế toán

- **Đối soát quỹ** dùng một bảng theo ngày kinh doanh, gồm cơ sở, tiền dự kiến, thực đếm, chênh lệch, trạng thái và thời điểm gửi. Chế độ **Ngày** có cả các cơ sở chưa gửi. **Khoảng ngày** tra cứu báo cáo đã có trong sổ theo cơ sở, trạng thái và từ khóa. Các dòng đã gửi mở báo cáo, minh chứng và lịch sử phiên bản. Thông báo gửi báo cáo mở được bản tương ứng.
- API `GET /api/v1/accounting/cash-closing/statuses` trả ngày kinh doanh ở dạng `YYYY-MM-DD`, trạng thái đối soát hiện tại và ba số tiền từ phiên bản mới nhất. API danh sách và chi tiết trả `business_date` cùng định dạng. `GET /api/v1/accounting/cash-closing/unreconciled-count` nhận `from`, `to` và `branchId` tùy chọn để đếm báo cáo chờ đối soát hoặc cần bổ sung.
- **Chi định kỳ** có hai tab **Kỳ thanh toán** và **Mẫu chi định kỳ**. Cả hai dùng bộ lọc cơ sở. Kỳ thanh toán lọc theo tháng đến hạn và trạng thái. Mẫu chi lọc theo khoảng ngày tạo theo giờ Việt Nam, gồm cả ngày đầu và ngày cuối. Tạo và sửa mẫu mở biểu mẫu bên cạnh danh sách, gồm người nhận, số tiền, lịch đến hạn và cách ghi nhận.
- Khi thanh toán **Kỳ chi định kỳ** (UC-131), chứng từ chuyển khoản luôn bắt buộc. Nếu hạng mục bật **Bắt buộc hóa đơn**, kế toán phải đính kèm thêm hóa đơn. Thiếu hóa đơn trong trường hợp này, API trả HTTP 400, kỳ chi vẫn chờ và số dư quỹ giữ nguyên. Hạng mục không bật yêu cầu vẫn thanh toán bằng chứng từ chuyển khoản như trước.
- Biểu mẫu thanh toán **Kỳ chi định kỳ** hiển thị số dư quỹ khả dụng từ lần tải dữ liệu tài chính gần nhất. Khi kế toán xác nhận, backend đối chiếu lại số dư thực tế trước khi ghi thanh toán.
- **Cấp tiền két** hiển thị số dư quỹ, số yêu cầu chờ xử lý và lịch sử. Biểu mẫu ghi nhận tập trung vào người nhận, số tiền, mã giao dịch hoặc minh chứng và xác nhận đã chuyển. Hành động từ chối được bỏ khỏi biểu mẫu Kế toán. Lịch sử yêu cầu đã từ chối vẫn tra cứu được.

### So sánh dòng tiền trên Tổng quan tài chính

- **Tiền thực thu**, **Tiền thực chi** và **Chênh lệch thu − chi** so sánh với ngày, tháng hoặc năm liền trước trên cùng phạm vi cơ sở. Khoảng ngày thu hẹp được dịch theo kỳ lịch tương ứng. Tỷ lệ bằng chênh lệch chia cho trị tuyệt đối của số kỳ trước. Giá trị gốc bằng 0 hiển thị **—**. Tăng chi hiển thị màu cảnh báo.
- API `GET /api/v1/accounting/reports/cash-flow` nhận khoảng `from`–`to` tối đa 366 ngày, `branchId` tùy chọn và `compare=previous-day|previous-month|previous-year`. Cả hai kỳ lấy giao dịch theo ngày thực tế tại Việt Nam, kể cả ngày thực chuyển của lô lương. Số dư đầu kỳ được loại khỏi các dòng tiền. Giao dịch điều chỉnh xuất hiện theo thời điểm ghi nhận. Khi một cơ sở thiếu khoản thu thanh toán trong sổ ở kỳ đang xét, hệ thống dùng quy tắc bổ sung từ hóa đơn và booking nguồn.
- **Cơ cấu khoản chi** thay phần thu theo phương thức ở Tổng quan. Bảng cho biết số giao dịch, số tiền và tỷ trọng của từng nhóm tiền thực chi, như chi phí và hoàn ứng, lương và ứng lương, hoàn tiền. Phân tích phương thức thu vẫn có trong Báo cáo & thống kê.
