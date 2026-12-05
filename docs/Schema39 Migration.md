# Chuyển dữ liệu vận hành của GCMB sang schema39

**Cấu hình hiện hành đã chuyển sang phương án `gcmb_store` theo file ERD39 bảng**, thư mục dữ liệu `backend/data/postgres-schema39`. Xem [Database39 đang dùng](Database%2039%20Tables%20Active.md). Phần dưới lưu lịch sử phương án34+5 trước đây; không dùng đường dẫn `.local/schema39-live/pgdata` để khởi động project hiện tại.

Theo lựa chọn của người dùng ngày 02/12/2026, đợt chuyển đổi này áp dụng vào project gốc `D:/GenZ_TOTNGHIEP/GCMB`. Database đích dùng dữ liệu từ database 112 bảng đang được cấu hình cho project. Không dùng bộ seed hoặc SQL demo của bản Git `GCMB_SCHEMA39` làm dữ liệu thay thế.

## Nguồn, đích và cấu trúc

| Thành phần | Giá trị |
| --- | --- |
| Database nguồn 112 bảng | `127.0.0.1:55433/gcmb` |
| Thư mục cụm nguồn | `backend/target/gcmb-2026-realdata-pgdata` |
| Database đích schema39 | `127.0.0.1:55459/gcmb` |
| Thư mục cụm đích | `.local/schema39-live/pgdata` |
| Giao diện project gốc | `http://localhost:3000/dang-nhap` |
| Backend project gốc | `http://127.0.0.1:8080/api/v1` |

Schema đích có 34 bảng nghiệp vụ chuyên biệt và 5 bảng chứa nhiều loại bản ghi: `administration_records`, `booking_records`, `inventory_records`, `workforce_records`, `finance_records`. Tổng cộng là 39 bảng vật lý trong schema `gcmb`. Có thêm 78 view tương thích mang các tên quan hệ cũ và 8 view tính toán, báo cáo. Bảng quản lý `public.flyway_schema_history` được tính riêng.

Các cột trong năm bảng gộp giữ kiểu PostgreSQL, khóa và quan hệ đã ánh xạ. View chọn đúng cột và loại bản ghi tương ứng. SQL Java hiện có vẫn đọc, thêm, sửa và xóa qua tên quan hệ nghiệp vụ; dữ liệu được lưu trong 39 bảng vật lý. [ERD schema39](database-design-39/README.md) mô tả cấu trúc này.

## Nguyên tắc chuyển và đối chiếu

Database nguồn được sao lưu bằng `pg_dump` trước khi chuyển cấu hình. Bản sao lưu và cấu hình kết nối trước chuyển đổi được bảo quản trong thư mục local bị Git bỏ qua; không đưa mật khẩu, dump vận hành hoặc dữ liệu khách hàng vào commit.

## Công cụ và các bước đã chuẩn bị

Các lệnh dưới đây chạy tại `D:/GenZ_TOTNGHIEP/GCMB`. Đây là quy trình cho đợt chuyển đổi, không phải lệnh khởi động hằng ngày. `prepare` từ chối ghi đè database đích đã tồn tại; sau khi đã kích hoạt thì dùng `npm.cmd start`.

1. Dừng ứng dụng đang dùng nguồn `55433`, rồi sao lưu, phục hồi, chuyển schema và đối chiếu dữ liệu:

   ```powershell
   python -B backend/scripts/schema39/migrate_live.py prepare
   ```

2. Chạy backend kiểm tra trên database sao chép `gcmb_schema39_validation` trong một terminal riêng:

   ```powershell
   powershell.exe -NoProfile -ExecutionPolicy Bypass -File backend/scripts/schema39/run-validation.ps1
   ```

3. Kiểm tra API qua cổng thử `18059`:

   ```powershell
   python -B backend/scripts/schema39/verify_live_api.py --port 18059 --database gcmb_schema39_validation --month 2026-11
   ```

4. Sau khi xem kết quả đối chiếu và kiểm thử thành công, chuyển cấu hình project gốc rồi khởi động:

   ```powershell
   python -B backend/scripts/schema39/migrate_live.py activate
   npm.cmd start
   ```

`activate` kiểm tra lại nguồn và đích so với snapshot, xác nhận `backend/.env` chưa bị sửa sau khi sao lưu, rồi thay đúng các khóa kết nối bằng thao tác đổi tệp. Nó giữ các giá trị mật khẩu và tích hợp hiện có. Công cụ không chạy DDL lên database nguồn.

Nếu `prepare` bị gián đoạn sau khi tạo snapshot, có thể tiếp tục bằng đúng thư mục snapshot đã xem xét, ví dụ:

```powershell
python -B backend/scripts/schema39/migrate_live.py prepare --resume .local/schema39-live/migration-20261202-170025
```

Lệnh tiếp tục chỉ chấp nhận snapshot trong thư mục local của project, nguồn và cấu hình còn khớp snapshot, cùng cụm đích chưa có database `gcmb` hoặc `gcmb_schema39_validation`. Nó không tự xóa hoặc ghi đè database đang tồn tại.

## Bản sao lưu và kết quả đối chiếu dữ liệu

Đợt ngày 02/12/2026 lưu snapshot tại `.local/schema39-live/migration-20261202-170025/`:

| Tệp | Nội dung |
| --- | --- |
| `source112.dump` | Bản sao lưu đầy đủ nguồn 112 bảng, trước chuyển cấu hình |
| `schema39-full.dump` | Bản sao lưu đích sau khi chuyển schema và đối chiếu |
| `backend.env.before` | Cấu hình trước chuyển; có thông tin riêng, giữ ngoài Git |
| `source-fingerprints.json` | Số dòng và SHA-256 của dữ liệu nguồn theo từng quan hệ |
| `target-fingerprints.json` | Kết quả tương ứng của đích schema39 |
| `schema39.sql` | SQL sinh từ catalog thật và chạy trên bản phục hồi |

Báo cáo tổng hợp nằm tại `.local/schema39-live/migration-report.json`; kết quả API nằm tại `.local/schema39-live/api-verification.json`. SHA-256 của hai tệp dump được lưu trong báo cáo tổng hợp để kiểm tra tính toàn vẹn khi lưu trữ hoặc phục hồi.

Sau bước chuẩn bị, báo cáo xác nhận **1.092.567 dòng nghiệp vụ** trên **112 quan hệ logic**, cùng **8 view báo cáo** và toàn bộ `public.flyway_schema_history`, có số dòng và SHA-256 khớp giữa nguồn và đích. Dấu vân tay được tính từ `COPY` binary với thứ tự xác định, gồm mọi cột, `NULL` và dòng trùng. Hash mật khẩu tài khoản giữ nguyên và nguồn được đối chiếu lại để xác nhận không đổi trong đợt chuyển.

Catalog đích xác nhận 39 bảng nghiệp vụ, 86 view, 314 khóa ngoại, 5 ràng buộc chống chồng khoảng thời gian, không có ràng buộc chưa validate hoặc chỉ mục không hợp lệ. Các kết quả này phản ánh snapshot trước khi ứng dụng phát sinh nghiệp vụ mới; chúng không thay cho kết quả kiểm thử API.

Quy trình phục hồi bản sao 112 bảng vào cụm đích riêng rồi sinh SQL gộp từ catalog của chính bản phục hồi. Không import schema hoặc lịch sử Flyway của bản demo lên dữ liệu thật. Trong transaction chuyển đổi, từng quan hệ được gộp được so sánh hai chiều bằng `EXCEPT ALL` trước khi bỏ bảng trung gian; 34 bảng chuyên biệt được giữ nguyên tại chỗ trong database đích. Việc chuyển cấu hình chỉ được thực hiện sau khi đối chiếu dữ liệu và ràng buộc thành công.

Phạm vi đối chiếu cần bao gồm đủ 112 quan hệ logic, số dòng và nội dung từng dòng, lịch sử Flyway, hash mật khẩu tài khoản, cùng các khoản tiền, cọc, tồn kho và dữ liệu lương. Tổng số dòng vật lý sau gộp không thay thế cho đối chiếu từng quan hệ, vì một bảng gộp chứa nhiều loại bản ghi.

Database nguồn ở cổng `55433` được giữ nguyên cấu trúc 112 bảng. Sau khi project chuyển sang đích, các ghi nhận nghiệp vụ mới thuộc database `55459`; hai bản không tự đồng bộ. Khi cần quay lại sau khi đã phát sinh dữ liệu mới, phải xử lý các ghi nhận đó trước khi chuyển kết nối.

## Cấu hình chạy project gốc

Báo cáo local ghi nhận đã kích hoạt kết nối schema39 lúc **17:09:41 ngày 02/12/2026 (Asia/Saigon)**. Thao tác này chuyển `backend/.env` của project gốc sang database đích; database nguồn vẫn giữ tại cổng `55433`.

Các khóa sau trong `backend/.env` xác định kết nối đích. Giữ giá trị `DB_USERNAME`, `DB_PASSWORD` và cấu hình tích hợp của dự án theo bản cấu hình đã xác minh; không dùng mật khẩu tài khoản demo của prototype.

```dotenv
DB_URL=jdbc:postgresql://127.0.0.1:55459/gcmb
GCMB_LOCAL_PGDATA=../.local/schema39-live/pgdata
GCMB_LOCAL_PG_CTL="C:/Program Files/PostgreSQL/18/bin/pg_ctl.exe"
GCMB_SCHEMA39_REQUIRED=true
SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/migration-equipment-first,classpath:db/migration-salary-first
```

Ba location Flyway trên giữ đúng nhánh lịch sử của nguồn đang vận hành. Giữ nguyên `public.flyway_schema_history`, bật validation và không chạy `repair` để bỏ qua sai khác. Vị trí cụm đích nằm ngoài `backend/target` để việc dọn Maven không xóa dữ liệu đích.

Từ thư mục gốc project, chạy:

```powershell
npm.cmd start
```

Launcher hiện có đọc `backend/.env`, bật cụm PostgreSQL đã cấu hình và chạy backend cùng frontend. Các tài khoản và hash mật khẩu được chuyển cùng dữ liệu, vì vậy người dùng tiếp tục sử dụng thông tin đăng nhập hiện có. Không đặt lại tài khoản vận hành thành `Schema39@2026`.

Khi `GCMB_SCHEMA39_REQUIRED=true`, launcher kiểm tra database có đúng 39 bảng nghiệp vụ và `data_directory` khớp cụm local đã cấu hình trước khi khởi động Java. Nó dừng nếu kết nối nhầm cụm hoặc schema.

Project vẫn ở cùng thư mục gốc, nên kho tệp local và các tích hợp cloud tiếp tục dùng cấu hình hiện có. Database chỉ chứa metadata hoặc khóa tệp; giữ nguyên các tệp thực và quyền truy cập tương ứng. Sao lưu database không thay thế sao lưu kho tệp.

## Kiểm thử và phạm vi xác nhận

Không chạy `backend/scripts/schema39/api_test.py` trực tiếp trên database đích chứa dữ liệu vận hành: hàm fixture của bộ ca thay mật khẩu tài khoản và các ca tạo giao dịch giả lập. Nếu cần kiểm thử ghi, tạo bản sao dùng riêng cho kiểm thử và chạy backend thử kết nối tới bản sao đó. Kiểm tra trực tiếp trên đích phải tránh tạo dữ liệu thử hoặc thay đổi mật khẩu.

`verify_live_api.py` chỉ chấp nhận backend thử `18059` và database `gcmb_schema39_validation`. Bộ kiểm tra dùng phiên tạm trong bản sao để gọi API đọc và kiểm tra bảo vệ truy cập; nó không cần thay hash mật khẩu tài khoản, và dọn phiên tạm khi kết thúc. Backend kiểm tra tắt AI và dùng SMTP local không gửi thư thật. Dữ liệu đích `gcmb` không được dùng để tạo các phiên thử này.

Ngày 02/12/2026, backend thử đã validate thành công **81 migration đến V83** với nhánh `equipment-first` và `salary-first` của nguồn. Bộ kiểm tra API trên bản sao dữ liệu thật đạt **50/50 ca**, dùng tháng báo cáo `2026-11`, xác nhận hash mật khẩu không đổi và đã dọn đủ 4 phiên tạm. Kết quả được lưu trong `.local/schema39-live/api-verification.json`. Các ca này kiểm tra API đọc và bảo vệ truy cập; chúng không phải lượt tạo giao dịch vận hành hoặc kiểm tra các dịch vụ gửi thư, thanh toán ngân hàng thật.

Kết quả 66 ca API trong [tài liệu prototype](Schema%2039%20Prototype.md) thuộc bộ seed thử nghiệm. Chúng không tự chứng minh kết quả chuyển dữ liệu thật. Báo cáo của lần chuyển dữ liệu vận hành cần ghi riêng nguồn, thời điểm sao lưu, số lượng đối chiếu, sai khác và kiểm tra backend thực tế.

## Quay lại database nguồn

Dừng phiên ứng dụng trước khi đổi kết nối. Xác định đúng bản chụp `backend/.env` trước chuyển đổi trong báo cáo local; đợt này là `.local/schema39-live/migration-20261202-170025/backend.env.before`. Phục hồi toàn bộ bản cấu hình đó vào `backend/.env` rồi chạy lại `npm.cmd start`. Bản chụp đồng thời loại bỏ cờ `GCMB_SCHEMA39_REQUIRED` đã thêm khi kích hoạt; nếu chỉ sửa cổng mà giữ cờ này, launcher sẽ từ chối nguồn 112 bảng. Cấu hình nguồn dùng `DB_URL=jdbc:postgresql://127.0.0.1:55433/gcmb` và `GCMB_LOCAL_PGDATA=target/gcmb-2026-realdata-pgdata`.

Không xóa cụm nguồn hoặc bản sao lưu sau chuyển đổi. Bản nguồn giữ dữ liệu tại thời điểm chuyển; nó không chứa các nghiệp vụ phát sinh sau đó ở database đích.

## Handoff cho đội phát triển

Sau mốc chuyển V83, tính năng VAT trước thanh toán và meInvoice bổ sung migration V84/V85 trên cùng schema39. V84 thêm `booking_records.t9_einvoice`; V85 thêm `t4_vat_amount` và `t4_vat_snapshot`, mở qua các view tương thích. Không tạo thêm bảng vật lý: vẫn 39 bảng, 86 view. Bill lịch sử không bị cộng VAT hồi tố. Quy tắc, API, cấu hình, giới hạn và kiểm thử được cập nhật trong [MISA meInvoice Integration](MISA%20meInvoice%20Integration.md).

Schema gộp giữ API và DTO hiện có thông qua lớp view. Khi thêm migration sau V83, kiểm tra đối tượng bị tác động là bảng hay view, cập nhật bảng lưu trữ và ánh xạ tương ứng, rồi kiểm thử ràng buộc, truy vấn và thao tác ghi. Migration vốn giả định 112 bảng vật lý cần được đánh giá riêng trước khi chạy trên schema39. Không sửa checksum của migration đã áp dụng.

## Project gốc đã chạy sau chuyển đổi

Ngày 02/12/2026, `npm.cmd start` tại `D:/GenZ_TOTNGHIEP/GCMB` đã chạy backend ở cổng `8080`, kết nối `127.0.0.1:55459/gcmb`, validate 81 migration đến V83 và biên dịch React thành công ở cổng `3000`. Trang `http://localhost:3000/dang-nhap`, health API backend và health API qua proxy frontend đều trả HTTP 200. Dùng tài khoản và mật khẩu vận hành hiện có.

Cụm nguồn `55433` đã được dừng sạch sau khi đối chiếu và chuyển kết nối. Toàn bộ thư mục dữ liệu nguồn cùng bản dump vẫn được giữ để dự phòng. Cụm đích `.local/schema39-live/pgdata` tiếp tục chạy và giữ dữ liệu khi dừng ứng dụng. Bản Git riêng `GCMB_SCHEMA39` tạo trước đó không tham gia kết nối của project gốc trong lần chuyển này.
