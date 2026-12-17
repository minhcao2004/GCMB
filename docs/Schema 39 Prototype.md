# Thử nghiệm GCMB với 39 bảng vật lý

Prototype dùng schema Flyway V83 và dữ liệu seed mới của dự án. Cụm PostgreSQL thử nghiệm chạy ở `127.0.0.1:55439`. Ứng dụng dùng `gcmb_schema39` qua HTTP `127.0.0.1:18039` và dùng `gcmb_schema39_reference` ở `127.0.0.1:18040` để đối chứng. Hai database đều thuộc cụm thử nghiệm. Script lấy mật khẩu và kết nối từ cấu hình thử riêng.

## Cấu trúc lưu trữ

| Thành phần | Số lượng |
| --- | ---: |
| Bảng vật lý chuyên biệt | 34 |
| Bảng vật lý chứa nhiều loại bản ghi | 5 |
| View tương thích cho các quan hệ được gộp | 78 |
| View tính toán và báo cáo có sẵn | 8 |
| Khóa ngoại thực | 314 |
| Ràng buộc `EXCLUDE` | 5 |
| Trigger nghiệp vụ | 41 |
| Chỉ mục | 464 |

[Bộ ERD schema39](database-design-39/README.md) có ảnh tổng quan, SVG đầy đủ cột và file Draw.io bảy trang để chỉnh sửa. Catalog dùng để vẽ xác nhận 39 bảng, 1.147 cột và 314 FK.

Năm bảng lưu trữ dùng chung là `administration_records`, `booking_records`, `inventory_records`, `workforce_records` và `finance_records`. Mỗi loại bản ghi có bộ cột đúng kiểu PostgreSQL và một cột khóa riêng làm dấu nhận diện. View theo tên cũ chỉ hiển thị cột của loại đó. PostgreSQL chuyển thao tác ghi của view xuống bảng vật lý, vì vậy backend vẫn dùng SQL và DTO hiện có, kể cả `ON CONFLICT` và khóa dòng. Cơ chế này giữ 112 quan hệ nghiệp vụ dưới dạng 34 bảng chuyên biệt và 78 view tương thích. Mức giảm vật lý ròng là 73 bảng. `public.flyway_schema_history` được tính riêng. [Tài liệu PostgreSQL 18 về view có thể ghi](https://www.postgresql.org/docs/18/sql-createview.html)

Tệp `backend/target/schema39-lab/table-map.json` cung cấp ánh xạ từng quan hệ và cột. `compact.py` lưu và khôi phục khóa ngoại, chỉ mục duy nhất, mặc định, `CHECK` và trigger lịch sử tương ứng. Các bảng có trigger phức tạp, gồm phân bổ phòng, thanh toán, biến động kho và sổ cái, giữ kiểu lưu trữ chuyên biệt. Script đối chiếu toàn bộ dòng qua `EXCEPT ALL` và thực hiện chuyển đổi trong một transaction. Nó kiểm tra tên database, cổng, thư mục cụm, phiên bản Flyway và danh sách bảng trước khi thực hiện DDL.

## Bộ SQL có thể import

| Tệp | Nội dung |
| --- | --- |
| `backend/scripts/schema39/sql/gcmb_schema39_v83.sql` | Schema với 39 bảng ứng dụng, 86 view, function, trigger, index và 81 dòng lịch sử Flyway. Database sau khi import cần được nạp danh mục và tài khoản ban đầu. |
| `backend/scripts/schema39/sql/table-map.json` | Ánh xạ đầy đủ 112 quan hệ nghiệp vụ và từng cột sang 39 bảng lưu trữ. |
| `backend/target/schema39-lab/exports/gcmb_schema39_demo.sql` | Bản đầy đủ của database thử với danh mục seed, tài khoản thử và dữ liệu của các ca API đã chạy. File đính kèm được lưu riêng tại cụm lưu trữ thử. |

Tạo lại các tệp xuất từ prototype đang chạy bằng lệnh sau tại thư mục gốc.

```powershell
python backend/scripts/schema39/export.py
```

Khi import vào một database PostgreSQL 18 mới, chọn một trong hai tệp SQL theo mục đích sử dụng. Ví dụ dưới đây dùng cụm thử riêng và database mới mang tên `gcmb_schema39_import`.

```powershell
$pg = 'C:/Program Files/PostgreSQL/18/bin'
& "$pg/createdb.exe" -h 127.0.0.1 -p 55439 -U gcmb_lab -w gcmb_schema39_import
& "$pg/psql.exe" -X -v ON_ERROR_STOP=1 -h 127.0.0.1 -p 55439 -U gcmb_lab -w -d gcmb_schema39_import -f backend/scripts/schema39/sql/gcmb_schema39_v83.sql
```

Tệp schema có transaction bao quanh toàn bộ cấu trúc và lịch sử migration. Bản demo đầy đủ có thể import với `psql --single-transaction -v ON_ERROR_STOP=1`. Các tệp dùng lịch sử Flyway V83 của bộ location `db/migration`, `db/migration-equipment-first` và `db/migration-checkout-first`. Backend cần chọn đúng ba location đó khi kết nối database được import.

Ngày 01/12/2026 đã import độc lập hai tệp vào `gcmb_schema39_structure_check` và `gcmb_schema39_demo_check`. Mỗi bản xác nhận đủ 39 bảng, 86 view, 81 migration thành công, 314 khóa ngoại đã validate và 5 ràng buộc `EXCLUDE`. Backend kết nối bản demo import lại đã validate Flyway thành công và trả kết quả đúng ở health, đăng nhập, phiên cookie, danh sách cơ sở, chính sách vận hành và dashboard.

## Mức thay đổi code khi dùng chính thức

| Cách dùng schema39 | Phạm vi sửa code |
| --- | --- |
| Giữ 78 view tương thích theo thiết kế hiện tại | Các ca API đã chạy với Java và React hiện có. Công việc đưa vào sử dụng tập trung vào chuyển dữ liệu, cấu hình kết nối, chọn lịch sử Flyway, quyền database và kiểm thử trên dữ liệu đại diện. |
| Truy cập trực tiếp 39 bảng lưu trữ | Phải đổi SQL đọc và ghi sang cột của từng loại bản ghi, rồi kiểm tra lại function, trigger và các báo cáo. Rà soát source hiện tại tìm thấy 37 repository Java tham chiếu 78 quan hệ đã thành view. Đây là danh sách file có thể bị ảnh hưởng, chưa phải ước lượng số dòng cần sửa. |

Cấu trúc hiện tại vẫn biểu diễn 112 quan hệ nghiệp vụ. Năm bảng dùng chung có từ 107 đến 261 cột, với mỗi loại bản ghi chỉ sử dụng bộ cột của nó. Số chỉ mục vẫn là 464. Việc giảm số bảng cần được đánh giá cùng khả năng bảo trì, kế hoạch truy vấn và tải thực tế.

Đưa dữ liệu đang vận hành sang schema39 cần diễn tập trên bản sao của đúng database đích, đối chiếu toàn bộ số dòng, khóa và các số dư tiền, cọc, tồn, lương trước khi chuyển kết nối ứng dụng. Các migration tương lai tác động vào quan hệ đã thành view cần được viết theo cấu trúc lưu trữ mới. Bộ thử hiện tại đã xác nhận 66 ca API bằng dữ liệu seed và giao dịch giả lập.

## Chạy lại trên Windows

Yêu cầu PostgreSQL 18, Python 3.10+, Java và Maven của dự án. Từ thư mục gốc chạy:

```powershell
& ./backend/scripts/schema39/start-cluster.ps1
& ./backend/scripts/schema39/run-backend.ps1
```

Sau khi backend trả `UP` tại `http://127.0.0.1:18039/api/v1/auth/health`, dừng backend thử bằng Ctrl+C rồi chạy:

```powershell
& ./backend/scripts/schema39/start-cluster.ps1 -CloneReference
python backend/scripts/schema39/compact.py --apply
```

Chạy mỗi lệnh dưới đây trong một terminal riêng:

```powershell
python backend/scripts/schema39/s3_stub.py
& ./backend/scripts/schema39/run-backend.ps1
& ./backend/scripts/schema39/run-backend.ps1 -Reference
```

Maven có sẵn trong cache có thể dùng với `-Offline -Maven 'C:/đường-dẫn/bin/mvn.cmd'`. Lưu trữ giả lập tại `127.0.0.1:19139` nhận các tệp thử của hai backend. Webhook SePay dùng cấu hình mô phỏng và chỉ gọi HTTP loopback. Tài khoản seed trong hai database được gán mật khẩu ngẫu nhiên phục vụ mỗi lượt kiểm thử.

```powershell
python backend/scripts/schema39/api_test.py
```

Kết quả lưu ở `backend/target/schema39-lab/api-results.json`. Bộ kiểm thử tạo booking, hàng kho, thiết bị, hồ sơ quỹ và chi phí giả lập. Dùng database thử mới cho một lượt chạy độc lập. Báo cáo chốt quỹ đã đối soát được giữ lại sau kiểm thử và không thể nộp lại cùng ngày. Thư mục dữ liệu PostgreSQL thử nằm trong `backend/target/schema39-lab/pgdata`. Sao lưu hoặc dừng và bảo quản cụm này trước khi dọn `backend/target`.

## Chạy giao diện schema39

Sau khi backend ở cổng `18039` sẵn sàng, chạy lệnh sau từ thư mục gốc trong một terminal riêng.

```powershell
node backend/scripts/schema39/run-frontend.cjs
```

Mở `http://127.0.0.1:30039/dang-nhap`. Script chạy React của dự án và đặt proxy API sang `http://127.0.0.1:18039` trong bộ nhớ của tiến trình. Cookie phiên đi qua cùng cổng giao diện. `run-backend.ps1` vẫn dùng cấu hình cụm schema39 riêng.

Phiên dùng thử ngày 01/12/2026 đã gán mật khẩu `Schema39@2026` cho các tài khoản seed `qlcc`, `qlcs.hoabang`, `ketoan`, `letan.hoabang` và `letan.nguyenluongbang` trong `gcmb_schema39`. Bốn vai trò đã đăng nhập thành công qua proxy giao diện, gửi `Origin` của cổng `30039`, nhận cookie phiên và đọc lại danh tính. Chạy lại bộ `api_test.py` sẽ gán lại mật khẩu ngẫu nhiên cho những tài khoản thử này.

Giao diện biên dịch thành công với một cảnh báo ESLint có sẵn tại `BookingEditDialog.js`, dòng 130, về dependency `form.roomTypeId` của `useEffect`.

## Phạm vi xác nhận

Lượt chạy ngày 01/12/2026 đạt **66/66 ca và 183 yêu cầu HTTP trên mỗi backend**. Các giá trị có kiểm tra trong hai bản cho kết quả khớp. Bộ ca gồm đăng nhập bốn vai trò và phủ định quyền cơ sở, hai yêu cầu cùng nhận một phòng, checkout tiền mặt, đặt món QR, webhook SePay gửi hai lần, thu và hoàn cọc, cập nhật yêu cầu hóa đơn thuế, nhập và điều chỉnh tồn, cấp mã thiết bị đồng thời, lịch ca và chấm công, cập nhật giá giờ lương, cấp quỹ và duyệt chi, chốt quỹ hai phiên bản, báo cáo và tệp Excel. Các ca chứng từ đối chiếu nội dung tệp đọc lại.

Kết quả dùng dữ liệu seed và giao dịch giả lập do bộ kiểm thử tạo. Các phần cần xác nhận tiếp gồm ghi nhận chuyển lương theo lô, gửi email, kết nối S3 và SePay trực tiếp, độ bao phủ toàn bộ use case và hiệu năng trên dữ liệu đại diện. Thiết kế V83 cần chuyển đổi riêng cho migration Flyway tương lai tác động trực tiếp lên cấu trúc của quan hệ đã thành view.

Cụm thử trên máy có thể liệt kê thêm một bản đối chứng của lượt 64 ca và mục `gcmb_schema39_interrupted` từ lần dừng thao tác reset thử. Hai endpoint sử dụng tên database `gcmb_schema39` và `gcmb_schema39_reference` ở đầu tài liệu.
