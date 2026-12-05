# ERD GCMB với 39 bảng vật lý

Sơ đồ được dựng từ PostgreSQL `gcmb_schema39` tại cổng `55439`, phiên bản schema V83. Catalog xác nhận 39 bảng ứng dụng, 1.147 cột và 314 khóa ngoại. File `public.flyway_schema_history` được tính riêng. Nguồn schema tương ứng nằm trong [bộ SQL schema39](../../backend/scripts/schema39/sql/gcmb_schema39_v83.sql).

![ERD tổng quan 39 bảng](gcmb-erd-39.png)

## Các tệp sơ đồ

| Tệp | Nội dung |
| --- | --- |
| [PNG tổng quan](gcmb-erd-39.png) | Đủ 39 bảng và 132 đường nối gộp theo cặp bảng vật lý. |
| [SVG tổng quan](gcmb-erd-39.svg) | Bản vector có thể phóng to và xem tooltip trên đường nối. |
| [SVG đầy đủ cột](gcmb-erd-39-full.svg) | Đủ 1.147 cột và 314 khóa ngoại, neo theo cột đầu của từng khóa ghép. |
| [Draw.io chỉnh sửa được](gcmb-erd-39.drawio) | Bảy trang gồm tổng quan, chi tiết đầy đủ và năm nhóm nghiệp vụ. |

## Đọc sơ đồ

Mũi tên đi từ bảng chứa FK sang bảng chứa khóa được tham chiếu. Trên các trang tổng quan, nhiều FK cùng trỏ giữa hai bảng được gộp thành một đường nối. Nhãn `6 FK` biểu thị sáu ràng buộc. Đường không có nhãn đếm biểu thị một FK. Đường quay lại cùng bảng biểu diễn FK giữa các loại bản ghi trong cùng bảng vật lý hoặc một quan hệ tự tham chiếu.

Trang chi tiết dùng `PK` cho khóa chính, `UK` cho cột thuộc chỉ mục duy nhất, `FK` cho khóa ngoại và `NN` cho `NOT NULL`. Các khóa ghép cần được đọc cùng toàn bộ danh sách cột của ràng buộc. Di chuột trên đường nối trong SVG hoặc Draw.io để xem tên và định nghĩa FK. Các điều kiện bắt buộc theo loại bản ghi được lưu bằng `CHECK`; chúng có trong tooltip bảng của bản Draw.io.

Năm bảng `*_records` có nhiều bộ cột theo loại bản ghi. Chúng dùng khóa duy nhất của từng loại. Bản tổng quan ghi số loại bản ghi và số cột cho từng bảng, còn bản chi tiết hiển thị đúng tên cột vật lý như `t4_booking_id`. Có thể tra tên nghiệp vụ tương ứng trong [table-map.json](../../backend/scripts/schema39/sql/table-map.json).

Các nhãn `0..N`, `0..1` và `1` ở trang chi tiết được suy ra từ tính nullable của cột FK và chỉ mục duy nhất. Với bảng chứa nhiều loại bản ghi, cần đọc thêm điều kiện `CHECK` để biết yêu cầu của từng loại. Bộ 86 view có thể tra trong SQL và tài liệu prototype.

## Theo nhóm nghiệp vụ

| Nhóm | Bảng thuộc nhóm | Sơ đồ |
| --- | ---: | --- |
| Quản trị và cấu hình | 4 | [PNG](gcmb-erd-39-administration.png), [SVG](gcmb-erd-39-administration.svg) |
| Booking, cọc và thanh toán | 7 | [PNG](gcmb-erd-39-booking.png), [SVG](gcmb-erd-39-booking.svg) |
| F&B, kho và thiết bị | 5 | [PNG](gcmb-erd-39-inventory.png), [SVG](gcmb-erd-39-inventory.svg) |
| Nhân sự và tiền lương | 10 | [PNG](gcmb-erd-39-workforce.png), [SVG](gcmb-erd-39-workforce.svg) |
| Quỹ và sổ kế toán | 13 | [PNG](gcmb-erd-39-finance.png), [SVG](gcmb-erd-39-finance.svg) |

Các thẻ xám trên trang nghiệp vụ là bảng được tham chiếu từ nhóm khác. Mỗi bảng vật lý chỉ được tính vào một nhóm trong cột số lượng.

## Dựng lại sơ đồ

Script [erd.cjs](../../backend/scripts/schema39/erd.cjs) dùng `@viz-js/viz` để bố trí đồ thị và `sharp` để tạo PNG. Các thư viện có trong runtime artifact đi kèm Codex, có thể cung cấp qua biến `NODE_PATH`.

Catalog đầu vào nằm ở `backend/target/schema39-lab/erd/catalog.json`, được đọc bằng truy vấn `CATALOG` của [compact.py](../../backend/scripts/schema39/compact.py) trong transaction `READ ONLY` trên cụm thử. Khi schema thay đổi, đọc lại catalog trước khi chạy script để đồng bộ hình với database.

```powershell
node backend/scripts/schema39/erd.cjs
```

Script kiểm tra 39 bảng, 314 FK và số lượng node/edge trên từng trang. Trang tổng quan gộp 314 FK thành 132 đường nối. Trang chi tiết giữ đủ 314 đường nối. `backend/target/schema39-lab/erd/manifest.json` lưu số lượng đã xác minh.
