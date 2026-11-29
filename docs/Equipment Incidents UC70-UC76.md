# Quản lý sự cố và điều chuyển thiết bị UC70–UC76

## Phạm vi triển khai

- UC70: Lễ tân hoặc quản lý cơ sở báo sự cố cho thiết bị đang hoạt động tại cơ sở được phân quyền.
- UC71: Quản lý cơ sở ghi kết quả, đơn vị sửa, chi phí thực tế, ngày hoàn tất và tình trạng thiết bị sau sửa chữa.
- UC72: Tìm kiếm, lọc, xem tiến độ và chi tiết sự cố theo cơ sở.
- UC73: Quản lý cơ sở chọn sửa chữa, thay thế hoặc không cần xử lý; nhập ghi chú đánh giá. Sự cố ảnh hưởng khả dụng phòng ghi nhận trạng thái phòng bảo trì theo BR-43.
- UC74: Chỉ quản lý cấp cao tạo yêu cầu điều chuyển giữa hai cơ sở; cơ sở thiết bị chưa đổi tại thời điểm tạo.
- UC75: Quản lý cơ sở nguồn xác nhận bàn giao; tài sản chuyển sang trạng thái đang vận chuyển.
- UC76: Quản lý cơ sở đích xác nhận tiếp nhận và vị trí; chỉ khi xác nhận, cơ sở/vị trí thiết bị mới đổi và lịch sử điều chuyển được giữ lại.

## Quy tắc nghiệp vụ

Áp dụng BR-41/42/43/44/45/46/47/48/49/50/51, BR-110/111/115/116/165/177/196/200/205 trong Report-3. Phạm vi chi nhánh được kiểm tra ở backend; nhân viên cơ sở không thể báo cáo hoặc xác nhận ở cơ sở khác. Báo cáo lưu người tạo và thời điểm; sửa chữa được nghiệm thu trước khi thiết bị có thể trở lại trạng thái sử dụng bình thường. Việc sửa thiết bị không tự mở lại phòng.

## API

- `GET /api/v1/branch-management/equipment-incidents` — tìm kiếm/lọc sự cố.
- `GET /api/v1/branch-management/equipment-incidents/assets` — lựa chọn tài sản đang hoạt động.
- `POST /api/v1/branch-management/equipment-incidents` — báo sự cố.
- `PUT /api/v1/branch-management/equipment-incidents/{id}/assessment` — đánh giá và chọn phương án.
- `PUT /api/v1/branch-management/equipment-incidents/{id}/progress` — bắt đầu xử lý hoặc ghi tiến trình với ghi chú và ngày dự kiến nếu có.
- `PUT /api/v1/branch-management/equipment-incidents/{id}/close` — xác nhận đóng sự cố với ghi chú bắt buộc.
- `POST /api/v1/branch-management/equipment-incidents/{id}/repair-outcome` — ghi nhận kết quả sửa chữa, chi phí, ngày hoàn tất và trạng thái sau sửa.
- `POST /api/v1/head-office/equipment-transfers` — tạo yêu cầu điều chuyển.
- `GET /api/v1/{branch-management|head-office}/equipment-transfers` — xem phiếu theo cơ sở liên quan.
- `PUT /api/v1/branch-management/equipment-transfers/{id}/handover` — xác nhận bàn giao nguồn.
- `PUT /api/v1/branch-management/equipment-transfers/{id}/receipt` — xác nhận tiếp nhận và phòng đích.

## Thao tác điều chuyển trên dashboard quản lý cơ sở

- Với phiếu gửi tới cơ sở đang chọn, luôn hiển thị vị trí nhận và nút **Xác nhận tiếp nhận** trong cột Thao tác. Khi phiếu còn `REQUESTED`, nút bị khóa và ghi rõ đang chờ cơ sở nguồn bàn giao; quản lý đích có thể chuẩn bị chọn phòng nhận trước.
- Sau khi cơ sở nguồn xác nhận bàn giao, danh sách tự cập nhật mỗi 15 giây hoặc khi người dùng quay lại tab. Với phiếu `IN_TRANSIT`, nút tiếp nhận hoạt động khi đã chọn phòng thuộc cơ sở đích.
- Bấm **Xác nhận tiếp nhận** gọi API UC-76; backend kiểm tra phòng thuộc cơ sở đích và chưa ở trạng thái `INACTIVE`. Chỉ sau khi xác nhận thành công, cơ sở và vị trí của thiết bị mới chuyển sang cơ sở đích.

## Bố cục Thiết bị & sự cố của Quản lý cơ sở

- Danh sách thiết bị, sự cố và điều chuyển hiển thị tối đa 10 bản ghi mỗi trang với khoảng cách dòng gọn. Các bộ lọc co theo chiều rộng màn hình. Bảng có vùng cuộn ngang riêng khi chiều rộng hẹp.
- Danh sách sự cố trình bày mã sự cố và tên thiết bị. Mở **Chi tiết sự cố** để đọc mô tả. Số bản ghi trong bộ lọc phản ánh cả ngày báo cáo đang chọn.

- **Ghi tiến trình** và **Bắt đầu xử lý** mở cùng một hộp thoại trong ứng dụng. Nhập nội dung bắt buộc và có thể chỉnh ngày dự kiến hoàn tất ngay trong hộp thoại. Ngày hiện tại của sự cố được điền sẵn nếu đã có.
- **Đóng sự cố** mở hộp thoại xác nhận có mã, thiết bị và trạng thái hiện tại. Quản lý phải nhập ghi chú trước khi xác nhận chuyển sự cố sang **Đã đóng**.
- **Hủy** hoặc phím **Esc** quay về chi tiết trước khi gửi. Nếu lưu thất bại, hộp thoại giữ nội dung đã nhập và hiển thị lỗi. Khi lưu thành công, danh sách được cập nhật và hiển thị thông báo xác nhận.

- Mục **Người báo** trong chi tiết hiển thị họ tên từ hồ sơ nhân viên hoặc tên đăng nhập nếu tài khoản chưa có họ tên. API danh sách bổ sung `reporterName` bên cạnh mã tài khoản `reportedBy`.
- Khi sự cố đủ điều kiện đóng, Quản lý cơ sở bấm **Đóng sự cố** để gửi yêu cầu ngay. Lịch sử ghi người đóng, thời điểm và ghi chú mặc định **Đã đóng sự cố.**


## Ghi chú


Chứng cứ báo sự cố là tùy chọn; kết quả sửa chữa bắt buộc có chứng từ. File được kiểm tra nội dung và dung lượng theo BR-115/BR-116. Màn hình hiện nhận một file mỗi lần báo cáo (số lượng này nằm trong giới hạn tối đa năm ảnh của Lễ tân theo BR-196). Thanh toán chi phí sửa chữa vẫn thuộc quy trình kế toán hiện có, theo BR-47; tạo liên kết đề nghị thanh toán từ kết quả sửa chữa là bước tích hợp tiếp theo.

Chứng cứ báo sự cố là tùy chọn; kết quả sửa chữa bắt buộc có chứng từ. File được kiểm tra nội dung và dung lượng theo BR-115/BR-116, lưu trên thư mục local của backend (`GCMB_ATTACHMENT_STORAGE_DIR`, mặc định `./data/attachments`) và xem trực tiếp qua API đã xác thực. Quản lý cấp cao xem được chứng từ của tất cả cơ sở; quản lý cơ sở và lễ tân chỉ xem trong phạm vi cơ sở được phân quyền. Màn hình báo cáo nhận tối đa một file chứng cứ cho sự cố; kết quả sửa chữa nhận một hóa đơn và một chứng từ chuyển khoản (số lượng này nằm trong giới hạn tối đa năm ảnh của Lễ tân theo BR-196). Thanh toán chi phí sửa chữa vẫn thuộc quy trình kế toán hiện có, theo BR-47; tạo liên kết đề nghị thanh toán từ kết quả sửa chữa là bước tích hợp tiếp theo.

Migration V37 mở rộng tập trạng thái sự cố để hỗ trợ chờ duyệt và từ chối. V38 thêm đơn vị sửa chữa/thay thế, mô tả hạng mục thay thế và chi phí dự kiến. Cần áp dụng Flyway V39 trước khi triển khai backend mới.

## Khuyến nghị vận hành

- Dùng severity để đo hậu quả/khu vực ảnh hưởng; dùng priority để quyết định thứ tự phản hồi theo thời gian. Ví dụ thiết bị hỏng nhẹ nhưng phục vụ phòng sắp check-in có thể severity thấp, priority cao.
- Khi báo sự cố, nhập ngày dự kiến hoàn tất. Khi ghi tiến trình, cập nhật ngày và ghi chú nếu nhà cung cấp đổi lịch. Có thể để trống ngày khi chưa xác định được lịch. Đừng xóa các mốc cũ khỏi nhật ký.
- Mã tài sản được cấp tự động theo [quy tắc UC65–UC69](Equipment%20Assets%20UC65-UC69.md#quy-tắc-cấp-mã-thiết-bị) và giữ nguyên khi điều chuyển. Dùng mã nhóm `EQ-{LOẠI}`.
- Lễ tân báo cáo, chọn phương án và hạn dự kiến; quản lý cơ sở duyệt/từ chối, cập nhật tiến trình, chi phí, nghiệm thu rồi đóng. Báo cáo có severity `CRITICAL` hoặc priority `URGENT` cần được ưu tiên xử lý ngay và kiểm tra tình trạng phòng liên quan.

