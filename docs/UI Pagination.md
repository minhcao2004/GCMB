# Phân trang giao diện

## Quy tắc

- Danh sách có dòng dài, nhiều thông tin hoặc thao tác: 5 bản ghi/trang.
- Danh sách ngắn, danh mục đơn giản: 10 bản ghi/trang.
- Bộ lọc được áp dụng trước khi chia trang. Tổng số bản ghi và tổng tiền vẫn tính trên toàn bộ dữ liệu trong phạm vi lọc; xuất báo cáo không giới hạn ở trang đang xem.
- Lịch tuần, sơ đồ phòng, biểu đồ và các dòng đang nhập trong biểu mẫu không chia trang như danh sách tra cứu.
- Đổi trang chỉ đổi phần hiển thị, không ghi dữ liệu nghiệp vụ.

## Thành phần dùng chung

`frontend/src/shared/components/Pagination.js` cung cấp `usePagination`, `Pagination`, `PaginatedTable` và `PaginatedList`; giao diện nằm trong `frontend/src/shared/styles/pagination.css`.

Danh sách đã được chia trang từ API hoặc từ state của màn hình dùng `Pagination` để tránh chia dữ liệu hai lần. `PaginatedTable` và `PaginatedList` phù hợp với danh sách đã tải đầy đủ. Khi chuyển bộ lọc hoặc phạm vi dữ liệu, màn hình cần đặt lại trang hoặc truyền `resetKey` phù hợp. Dòng chi tiết đi cùng bản ghi cha không được tính thành một bản ghi độc lập.

## Phạm vi tích hợp

Các nhóm màn hình sử dụng thành phần dùng chung gồm tài khoản/nhật ký, đặt phòng và thu/hoàn cọc, cơ sở/phòng, báo cáo, quỹ/chi phí/bàn giao, kho/F&B/thiết bị và nhân sự/công/lương. Đây là phân trang hiển thị; không thay đổi hợp đồng API thành phân trang phía máy chủ.

- Kho hàng gộp quản lý danh mục và tồn kho trong một bảng, 5 mặt hàng/trang. Ô **Tìm kiếm mặt hàng** nhận mã, tên, nhóm hoặc đơn vị và hỗ trợ tiếng Việt có dấu hoặc không dấu. Từ khóa kết hợp với các bộ lọc trước khi chia trang. Thêm/sửa và xem lịch sử đều quay lại màn Kho hàng.
- Giao dịch kế toán: 5 giao dịch/trang, giữ bộ lọc và định dạng bảng của nhánh main. Lịch sử điều chỉnh dài: 5 lần/trang.
- **Danh sách thiết bị** của Quản lý cơ sở và Quản lý cấp cao hiển thị tối đa 15 thiết bị/trang. Sau khi thêm, sửa hoặc xóa thiết bị, danh sách giữ trang đang xem nếu trang đó còn tồn tại.
- **Sự cố thiết bị** hiển thị tối đa 15 sự cố/trang. Danh sách giữ trang khi lưu thay đổi và chỉ chuyển về trang đầu khi đổi từ khóa, trạng thái, cơ sở hoặc ngày báo cáo.
- Chọn quà combo dùng chung cho đặt phòng và khách đang sử dụng phòng: 10 lựa chọn/trang, giữ kiểm tra tồn và số lượng đã chọn.
- Bảng chi phí: 5 yêu cầu/trang; chi tiết phân bổ: 10 tháng/trang.
- **Hoàn tiền cọc** của Kế toán hiển thị 10 yêu cầu/trang sau khi áp dụng bộ lọc.
- **Đối soát quỹ** của Kế toán dùng một bảng 10 dòng/trang cho cả chế độ ngày và khoảng ngày. Thông báo gửi báo cáo có 5 mục/trang. **Chi định kỳ** và **Cấp tiền két** hiển thị 5 dòng/trang sau khi lọc.
- **Lương nhân viên** của Kế toán hiển thị 10 nhân viên/trang và 10 giao dịch/trang trong lịch sử. Chọn tất cả nhân viên đủ điều kiện áp dụng trên mọi trang của bộ lọc hiện tại. Các nhân viên được chọn vẫn được giữ khi chuyển trang.
- Booking Lễ tân hiển thị tối đa 10 booking/trang. Trên desktop, bảng co theo số dòng và cuộn khi vượt chiều cao khả dụng. Sau khi hủy hoặc làm mới danh sách, trang đang xem được giữ nếu còn tồn tại. Khi số trang giảm, danh sách chuyển về trang cuối còn dữ liệu. Đổi bộ lọc đưa danh sách về trang đầu.
- Tổng quan Quản lý cấp cao: **Top 5 cơ sở** hiển thị tối đa 5 dòng theo chỉ số được chọn. Bảng **So sánh hiệu quả các cơ sở** lọc và sắp xếp trước khi chia 5 cơ sở mỗi trang. **Ưu tiên điều hành** hiển thị 3 cảnh báo mỗi trang và đưa cảnh báo khẩn lên đầu. **Đề nghị chi chờ duyệt** hiển thị 5 đề nghị mỗi trang.

## Kiểm tra khi thay đổi

Kiểm tra trang đầu/cuối, bộ lọc, danh sách rỗng, thao tác trên trang sau, dữ liệu bị xóa làm giảm số trang, và tổng tiền/xuất báo cáo. Kiểm tra riêng các nhóm bản ghi có dòng chi tiết và bộ chọn dùng trong nhiều màn hình.

Kết quả kiểm tra sau merge ngày 23/11/2026 được ghi trong [biên bản merge](Merge%20Resolution%202026-11-23.md).
