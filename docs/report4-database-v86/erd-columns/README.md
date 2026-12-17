# ERD vật lý GCMB V86

Sơ đồ tổng thể thể hiện đủ **39 bảng, 1.189 cột và 314 khóa ngoại** của schema PostgreSQL `gcmb_store`. Mỗi bảng có tên cột, kiểu PostgreSQL và dấu nhận diện khóa. Các đường nối đi từ dòng chứa khóa ngoại đến dòng chứa khóa được tham chiếu.

| Sơ đồ | Bảng đầy đủ | Cột trong nhóm | Khóa ngoại đi ra | SVG phóng to | PNG |
| --- | ---: | ---: | ---: | --- | --- |
| Tổng thể | 39 | 1.189 | 314 | [SVG](GCMB-V86-ERD-39-Full.svg) | [PNG](GCMB-V86-ERD-39-Full.png) |
| FE01 Quản trị và cấu hình | 11 | 258 | 41 | [SVG](GCMB-V86-ERD-FE01.svg) | [PNG](GCMB-V86-ERD-FE01.png) |
| FE02 Đặt phòng và thanh toán | 5 | 200 | 76 | [SVG](GCMB-V86-ERD-FE02.svg) | [PNG](GCMB-V86-ERD-FE02.png) |
| FE03 F&B, kho và thiết bị | 7 | 165 | 56 | [SVG](GCMB-V86-ERD-FE03.svg) | [PNG](GCMB-V86-ERD-FE03.png) |
| FE04 Nhân sự và tiền lương | 6 | 215 | 53 | [SVG](GCMB-V86-ERD-FE04.svg) | [PNG](GCMB-V86-ERD-FE04.png) |
| FE05 Tài chính và báo cáo | 10 | 351 | 88 | [SVG](GCMB-V86-ERD-FE05.svg) | [PNG](GCMB-V86-ERD-FE05.png) |

[Tệp draw.io có 6 trang, chỉnh sửa được](GCMB-V86-ERD-6-Diagrams.drawio).

## Cách đọc sơ đồ

- **FK** đánh dấu cột tham gia khóa ngoại. **UK** đánh dấu cột tham gia chỉ mục duy nhất. **NN** đánh dấu `NOT NULL` ở mức vật lý. Một số cột bắt buộc theo `kind` thông qua `CHECK`.
- Đường của khóa ghép neo ở cột đầu tiên mỗi phía. Các ràng buộc trùng hai điểm neo dùng chung đường nối. Di chuột trên đường nối trong SVG hoặc draw.io để xem tên ràng buộc và toàn bộ cột khóa, kể cả khóa ghép.
- Mỗi FE hiển thị đầy đủ thuộc tính của bảng thuộc nhóm. Thẻ **Reference keys** hiện các cột được tham chiếu từ bảng thuộc FE khác. Số bảng và cột trong bảng trên tính theo FE sở hữu bảng.
- Các bảng vật lý chứa các loại bản ghi theo `kind`. Ví dụ `gcmb_store.booking` chứa cả dòng booking và dòng bill. Ràng buộc `bill__booking_id → booking__id` xuất hiện thành đường nối giữa hai dòng thuộc cùng bảng.
- Đối chiếu phần định nghĩa chi tiết, chỉ mục và `CHECK` tại [từ điển schema V86](../schema-v86.md). Liên hệ theo nghiệp vụ có trong [15 luồng của Report 4](../README.md#luồng-nghiệp-vụ).
