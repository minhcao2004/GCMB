# Quản lý sự cố và điều chuyển thiết bị UC70–UC76

## Phạm vi triển khai

- UC70: Lễ tân hoặc quản lý cơ sở báo sự cố cho thiết bị đang hoạt động tại cơ sở được phân quyền.
- Lễ tân chọn thiết bị, mô tả sự cố, mức độ nghiêm trọng và mức độ khẩn cấp. Có thể đánh dấu phòng không phục vụ được và đính kèm **Ảnh sự cố**. Việc chọn phương án xử lý được thực hiện ở bước đánh giá của quản lý cơ sở.
- Biểu mẫu báo sự cố của lễ tân và quản lý cơ sở mở với ô **Mức độ nghiêm trọng** ở giá trị **Chọn mức độ**. Khi gửi mà chưa chọn, biểu mẫu hiển thị lời nhắc tại ô này và chờ người dùng bổ sung.
- UC71: Quản lý cơ sở ghi kết quả, đơn vị sửa, chi phí thực tế, ngày hoàn tất và tình trạng thiết bị sau sửa chữa.
- UC72: Tìm kiếm, lọc, xem tiến độ và chi tiết sự cố theo cơ sở.
- UC73: Quản lý cơ sở chọn sửa chữa, thay thế hoặc không cần xử lý; nhập ghi chú đánh giá. Sự cố ảnh hưởng khả dụng phòng ghi nhận trạng thái phòng bảo trì theo BR-43.
- UC74 — Quản lý cấp cao tạo yêu cầu điều chuyển giữa hai cơ sở và chọn ngày điều chuyển.
- UC75: Quản lý cơ sở nguồn xác nhận bàn giao; tài sản chuyển sang trạng thái đang vận chuyển.
- UC76 — Quản lý cơ sở đích xác nhận tiếp nhận với phòng hoặc vị trí nhận. Xác nhận thành công cập nhật cơ sở, vị trí thiết bị và lưu lịch sử điều chuyển.

## Quy tắc nghiệp vụ

Áp dụng BR-41/42/43/44/45/46/47/48/49/50/51, BR-110/111/115/116/165/177/196/200/205 trong Report-3. Phạm vi chi nhánh được kiểm tra ở backend. Báo cáo đánh dấu **Phòng không thể phục vụ** chuyển phòng sang **Bảo trì** ngay khi gửi và ghi lịch sử trạng thái. Phòng bảo trì không được chọn để nhận booking hoặc check-in. Booking đã có vẫn được giữ để lễ tân xử lý. Khi lưu kết quả **Sẵn sàng sử dụng**, phòng được mở lại nếu đang bảo trì do sự cố thiết bị và không còn sự cố nào khác cản trở. Với báo cáo bị từ chối, quản lý có thể xác nhận và mở lại phòng trong danh mục phòng.

Trả phòng vẫn hoàn tất hóa đơn và giải phóng lượt sử dụng. Phòng đang bảo trì tiếp tục bị chặn nhận khách. Flyway V81 lưu phòng bị ảnh hưởng trên báo cáo, áp dụng trạng thái bảo trì cho phòng còn sự cố mở và bổ sung hàm chuẩn hóa tìm kiếm.

## API

- `GET /api/v1/branch-management/equipment-incidents` — tìm kiếm/lọc sự cố.
- `GET /api/v1/branch-management/equipment-incidents/assets` — lựa chọn tài sản đang hoạt động.
- `POST /api/v1/branch-management/equipment-incidents` — báo sự cố.
- `POST /api/v1/reception/equipment-incidents` — báo sự cố của lễ tân. Có thể bỏ `expectedCompletionOn`, `estimatedCost`, `serviceProvider`, `handlingPlan`, `replacementDetails` và `proposedSolution` khỏi `command`.
- `PUT /api/v1/branch-management/equipment-incidents/{id}/review` — duyệt bằng `approved: true`, ghi chú tùy chọn. Với `approved: false`, cần gửi lý do từ chối trong `note`.
- `PUT /api/v1/branch-management/equipment-incidents/{id}/assessment` — đánh giá và chọn phương án. Có thể gửi thêm `planningDetails` gồm `serviceProvider`, `expectedCompletionOn` (`yyyy-MM-dd`) và `estimatedCost` (số nguyên VND từ 0, tối đa 18 chữ số). Gửi `null` trong nhóm này để xóa giá trị tương ứng. Các ứng dụng bỏ qua `planningDetails` giữ thông tin kế hoạch đã lưu.
- `GET /api/v1/{branch-management|head-office|reception}/equipment-incidents/{id}/progress` — đọc lịch sử xử lý. API `PUT /progress` đã được gỡ cùng thao tác **Bắt đầu xử lý**.
- `PUT /api/v1/branch-management/equipment-incidents/{id}/close` — xác nhận đóng sự cố với ghi chú bắt buộc.
- `POST /api/v1/branch-management/equipment-incidents/{id}/repair-outcome` — ghi nhận kết quả sửa chữa, chi phí, ngày hoàn tất và trạng thái sau sửa.
- `PUT /api/v1/branch-management/equipment-incidents/{id}/repair-outcome?version=...` — cập nhật kết quả đã lưu của sự cố thuộc cơ sở. Dùng `repairVersion` từ API danh sách hoặc lần lưu gần nhất. Gửi tệp mới để thay chứng từ tương ứng. Phiên bản cũ nhận lỗi 409 và cần tải lại chi tiết.
- `POST /api/v1/head-office/equipment-transfers` — tạo yêu cầu với `transferDate` dạng `yyyy-MM-dd`. Khi ứng dụng gọi API bỏ qua trường này, hệ thống dùng ngày tạo phiếu theo múi giờ Việt Nam.
- `GET /api/v1/{branch-management|head-office}/equipment-transfers` — trả danh sách và ngày điều chuyển trong `transferDate`. Phiếu cũ dùng ngày tạo theo múi giờ Việt Nam. Quản lý cơ sở xem phiếu liên quan đến cơ sở của mình. Quản lý cấp cao xem toàn chuỗi khi bỏ qua `branchId`.
- `PUT /api/v1/branch-management/equipment-transfers/{id}/handover` — xác nhận bàn giao nguồn.
- `PUT /api/v1/branch-management/equipment-transfers/{id}/receipt` — gửi `toRoomId` hoặc `note` (vị trí nhận, tối đa 200 ký tự). Nếu chọn phòng, phòng phải thuộc cơ sở đích và chưa ở trạng thái `INACTIVE`. Khi nguồn đã bàn giao, thiếu cả phòng và vị trí nhận trả HTTP 400.

## Tìm kiếm, tạo và tiếp nhận phiếu điều chuyển

- Ở mục **Phiếu điều chuyển**, cả hai vai trò có thể tìm theo mã phiếu, mã hoặc tên thiết bị, tên cơ sở và lý do. Tìm kiếm hỗ trợ chữ tiếng Việt không dấu. Bộ lọc nhận ngày, tháng hoặc năm của ngày điều chuyển và có thể dùng cùng từ khóa.
- Quản lý cấp cao tạo phiếu với **Ngày điều chuyển**. Form điền sẵn ngày hiện tại theo múi giờ Việt Nam. Ngày trên form và danh sách hiển thị theo `dd/MM/yyyy`.
- Migration Flyway `V76__equipment_transfer_date.sql` thêm ngày điều chuyển và điền ngày tạo theo múi giờ Việt Nam cho phiếu cũ.
- Quản lý cơ sở thấy **Từ** và tên cơ sở gửi trên phiếu đến. Phiếu đi hiển thị **Đến** và tên cơ sở nhận. Khi phiếu đến còn `REQUESTED`, nút **Xác nhận tiếp nhận** chờ cơ sở nguồn bàn giao. Khi phiếu chuyển sang `IN_TRANSIT`, quản lý mở form, chọn **Phòng nhận** hoặc nhập **Vị trí khác**, rồi bấm **Lưu tiếp nhận**. Danh sách tự cập nhật mỗi 15 giây hoặc khi người dùng quay lại tab.
- Hệ thống lưu phòng nhận trên phiếu nếu có và thay vị trí cũ trên hồ sơ thiết bị bằng thông tin nhận mới trong cùng giao dịch.

## Bố cục Thiết bị & sự cố của Quản lý cơ sở

- Danh sách thiết bị và sự cố hiển thị tối đa 15 bản ghi mỗi trang. Danh sách điều chuyển hiển thị tối đa 10. Các bộ lọc co theo chiều rộng màn hình. Bảng có vùng cuộn ngang riêng khi chiều rộng hẹp.
- Cột **Thiết bị** hiển thị tên thiết bị. Chọn tên để mở **Chi tiết sự cố**, xem mã và mô tả. Số bản ghi phản ánh cả ngày báo cáo đang chọn.

- **Duyệt báo cáo** thực hiện ngay và hiện thông báo **Duyệt thành công**. Khi báo cáo chưa có phương án, tình trạng thiết bị được cập nhật ở bước đánh giá. Phiếu cũ có phương án vẫn được xử lý theo phương án khi duyệt.
- Sau khi duyệt, quản lý nhập phương án, ghi chú, đơn vị, ngày dự kiến và chi phí dự kiến. Ngày dự kiến nhận ngày hôm nay hoặc sau đó. Sau khi lưu đánh giá sửa chữa hoặc thay thế, khối **Kết quả sửa chữa** cho nhập chi phí thực tế, đơn vị, ngày hoàn tất, tình trạng và chứng từ. Ngày hoàn tất được chọn đến hôm nay theo giờ Việt Nam.
- **Chi tiết sự cố** hiển thị nội dung báo cáo, đánh giá và kết quả sửa chữa. Lịch sử thao tác tiếp tục được ghi ở backend và có thể đọc qua API `/progress`.
- Màn sự cố hiển thị ngày đã lưu theo `dd/MM/yyyy`. Trường chọn lịch hiển thị theo thiết lập trình duyệt, gửi `yyyy-MM-dd` đến API. Mốc thời gian dùng múi giờ Việt Nam.
- **Lưu kết quả** ghi nhận kết quả trực tiếp và hiển thị **Lưu kết quả thành công** trong chi tiết. Với phương án **Không cần xử lý**, lưu đánh giá hoàn tất báo cáo. Các bản ghi cũ đã đóng vẫn tra cứu được.
- **Sửa kết quả** mở biểu mẫu với dữ liệu đã lưu. Để trống ô tải tệp khi giữ hóa đơn hoặc chứng từ chuyển khoản đã có. Hai lựa chọn tình trạng là **Sẵn sàng sử dụng** và **Cần sửa tiếp**. Đổi sang **Cần sửa tiếp** sẽ đưa phòng bị ảnh hưởng trở lại bảo trì nếu đây là sự cố còn điều khiển tình trạng của thiết bị. Flyway V83 lưu tình trạng theo kết quả sửa chữa.
- Khi lưu thất bại, biểu mẫu giữ nội dung đã nhập và hiển thị lỗi. Khi lưu thành công, danh sách cập nhật trạng thái và chi tiết hiển thị kết quả.

- Mục **Người báo** trong chi tiết hiển thị họ tên từ hồ sơ nhân viên hoặc tên đăng nhập nếu tài khoản chưa có họ tên. API danh sách bổ sung `reporterName` bên cạnh mã tài khoản `reportedBy`.
- Chi tiết hiển thị ghi chú đánh giá và thiết bị thay thế đã chọn. API danh sách trả `planningDetails` với `estimatedCost` dạng chuỗi VND nguyên để giữ đủ chữ số. Các trường kế hoạch ở cấp ngoài vẫn dùng định dạng cũ. Ghi chú gần nhất lấy từ `latestProgressNote`. Thông tin tài sản thay thế nằm trong `replacementAssetId`, `replacementAssetCode` và `replacementAssetName`.


## Ghi chú


Chứng cứ báo sự cố là tùy chọn; kết quả sửa chữa bắt buộc có chứng từ. File được kiểm tra nội dung và dung lượng theo BR-115/BR-116. Màn hình hiện nhận một file mỗi lần báo cáo (số lượng này nằm trong giới hạn tối đa năm ảnh của Lễ tân theo BR-196). Thanh toán chi phí sửa chữa vẫn thuộc quy trình kế toán hiện có, theo BR-47; tạo liên kết đề nghị thanh toán từ kết quả sửa chữa là bước tích hợp tiếp theo.

Chứng cứ báo sự cố là tùy chọn; kết quả sửa chữa bắt buộc có chứng từ. File được kiểm tra nội dung và dung lượng theo BR-115/BR-116, lưu trên thư mục local của backend (`GCMB_ATTACHMENT_STORAGE_DIR`, mặc định `./data/attachments`) và xem trực tiếp qua API đã xác thực. Quản lý cấp cao xem được chứng từ của tất cả cơ sở; quản lý cơ sở và lễ tân chỉ xem trong phạm vi cơ sở được phân quyền. Màn hình báo cáo nhận tối đa một file chứng cứ cho sự cố; kết quả sửa chữa nhận một hóa đơn và một chứng từ chuyển khoản (số lượng này nằm trong giới hạn tối đa năm ảnh của Lễ tân theo BR-196). Thanh toán chi phí sửa chữa vẫn thuộc quy trình kế toán hiện có, theo BR-47; tạo liên kết đề nghị thanh toán từ kết quả sửa chữa là bước tích hợp tiếp theo.

Migration V37 mở rộng tập trạng thái sự cố để hỗ trợ chờ duyệt và từ chối. V38 thêm đơn vị sửa chữa/thay thế, mô tả hạng mục thay thế và chi phí dự kiến. Cần áp dụng Flyway V39 trước khi triển khai backend mới.

## Khuyến nghị vận hành

- Dùng severity để đo hậu quả/khu vực ảnh hưởng; dùng priority để quyết định thứ tự phản hồi theo thời gian. Ví dụ thiết bị hỏng nhẹ nhưng phục vụ phòng sắp check-in có thể severity thấp, priority cao.
- Khi quản lý cơ sở báo sự cố, nhập ngày dự kiến hoàn tất. Có thể cập nhật ngày bằng **Sửa đánh giá** nếu nhà cung cấp đổi lịch hoặc để trống nếu chưa xác định được lịch. Lịch sử giữ các mốc đã ghi.
- Mã tài sản được cấp tự động theo [quy tắc UC65–UC69](Equipment%20Assets%20UC65-UC69.md#quy-tắc-cấp-mã-thiết-bị) và giữ nguyên khi điều chuyển. Dùng mã nhóm `EQ-{LOẠI}`.
- Lễ tân báo cáo sự cố. Quản lý cơ sở duyệt hoặc từ chối, chọn phương án rồi lưu kết quả và chi phí trực tiếp. Báo cáo có severity `CRITICAL` hoặc priority `URGENT` cần được ưu tiên xử lý ngay và kiểm tra tình trạng phòng liên quan.

