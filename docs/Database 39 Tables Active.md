# Database39 đang dùng cho project GCMB

[Report 4 – ERD V86, từ điển 39 bảng và 15 luồng nghiệp vụ](report4-database-v86/README.md)

## Cấu hình hiện hành

Project gốc dùng thiết kế trong `D:/GenZ_TOTNGHIEP/gcmb-39-erd.sql`: **39 bảng nghiệp vụ vật lý trong schema `gcmb_store`**. Schema `gcmb` giữ **120 view** (112 tên nghiệp vụ tương thích và8 view báo cáo), giúp các API hiện có tiếp tục đọc/ghi dữ liệu.

| Thành phần | Giá trị |
| --- | --- |
| Database chính | `127.0.0.1:55459/gcmb` |
| User PostgreSQL | `gcmb_dev` |
| Thư mục dữ liệu trên máy hiện tại | `backend/secrets/local-gcmb-recovery-20261203/pgdata` |
| Schema chứa39 bảng | `gcmb_store` |
| Backend / frontend | `127.0.0.1:8080` / `127.0.0.1:3000` |
| Bản kiểm thử riêng | `127.0.0.1:55459/gcmb_schema39_validation`, backend18059 |
| Phiên bản migration | V86, nhánh `equipment-first` + `salary-first` + `store39` |

Đây là phương án39 bảng theo file ERD, khác với prototype34 bảng riêng +5 bảng dùng chung trong schema `gcmb`. Thư mục `.local/schema39-live/pgdata` của phương án cũ không còn được dùng để chạy project.

Trong pgAdmin, mở **GCMB -39 bảng → Databases → gcmb → Schemas → gcmb_store → Tables** để thấy39 bảng. Các tên như `gcmb.asset`, `gcmb.bill`, `gcmb.user_account` nằm trong **gcmb → Views**. INSERT qua những view này lưu vào bảng vật lý tương ứng trong `gcmb_store`.

## Khởi động và lỗi cổng

```powershell
cd D:/GenZ_TOTNGHIEP/GCMB/frontend
npm.cmd start
```

`EADDRINUSE` ở8080 xảy ra khi backend cũ còn chạy và người dùng mở thêm một phiên. Launcher hiện kiểm tra PID/câu lệnh của cả backend8080 và frontend3000 có thuộc đúng thư mục project, cả hai trả health/HTTP200, rồi kiểm tra lại cụm PostgreSQL/schema. Nếu hợp lệ, `npm start` thông báo **GCMB đang chạy sẵn** và thoát thành công, không tạo server thứ hai. Nếu cổng thuộc ứng dụng khác hoặc phiên thiếu một server, tiếp tục báo lỗi, không tự dừng tiến trình đó.

Để nạp lại mã backend, dừng đúng terminal cũ bằng Ctrl+C rồi khởi động lại. Không dừng tất cả Java/Node trên máy và không tự đổi sang cổng khác.

Nếu Node báo `SyntaxError: Unexpected end of input` trong `scripts/start-project.cjs`, kiểm tra cú pháp bằng `node --check scripts/start-project.cjs` từ thư mục `frontend`. Bản sửa ngày 05/12/2026 bổ sung dấu `}` đóng hàm `projectAlreadyRunning` bị thiếu trước hàm `reuseRunningProject`.

Launcher đọc `backend/.env`, bật đúng cụm PostgreSQL local, kiểm tra đúng thư mục dữ liệu và39 bảng ở schema cấu hình, rồi chạy backend/frontend. Thông báo xác minh có dạng `Đã xác minh gcmb:39 bảng vật lý trong gcmb_store`.

```dotenv
DB_URL=jdbc:postgresql://127.0.0.1:55459/gcmb
DB_USERNAME=gcmb_dev
GCMB_LOCAL_PGDATA=secrets/local-gcmb-recovery-20261203/pgdata
GCMB_LOCAL_PG_CTL="C:/Program Files/PostgreSQL/18/bin/pg_ctl.exe"
GCMB_SCHEMA39_REQUIRED=true
GCMB_SCHEMA39_STORAGE_SCHEMA=gcmb_store
SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/migration-equipment-first,classpath:db/migration-salary-first,classpath:db/migration-store39
```

Mật khẩu giữ trong `backend/.env`, không đưa vào tài liệu hoặc frontend. Trong pgAdmin dùng host127.0.0.1, port55459, maintenance database `gcmb`, username `gcmb_dev`, mật khẩu cấu hình hiện có. `connection timeout expired` có nghĩa chưa kết nối được máy chủ; không đủ căn cứ kết luận mật khẩu sai. PostgreSQL phải đang chạy thì pgAdmin mới kết nối được. Bấm Cancel ở thông báo cũ rồi kết nối lại sau khi project khởi động.

## Nguồn dữ liệu và sao lưu

Nguồn được xác minh là bản112 bảng ở `127.0.0.1:55433/gcmb`, thư mục `backend/target/gcmb-2026-realdata-pgdata`, V83. Nguồn có34.037 booking,64.501 thanh toán,239 nhân viên; booking mới nhất có trong bản này là29/11/2026. Mật khẩu ứng dụng được chuyển dưới dạng hash, không đặt lại tài khoản.

Không thể xác nhận/khôi phục các phát sinh sau mốc của bản nguồn từ thư mục cũ đã thiếu tệp. Nếu có backup mới hơn, đối chiếu và nhập bổ sung trước khi coi đây là toàn bộ lịch sử đến hiện tại. Database `5432/gcmb` được giữ nguyên; kiểm tra thực tế tại thời điểm chuyển thấy106 bảng,35 booking,12 thanh toán, nên không chọn nó để thay cho bản nguồn đầy đủ hơn.

Sao lưu riêng của đợt chuyển:

- `backend/secrets/database-backups/store39-20261202-235519/gcmb-source112.dump`: nguồn trước chuyển.
- Cùng thư mục: `backend.env.before`, fingerprint của từng quan hệ và `gcmb-store39-baseline.dump`.
- Baseline39 được chụp trước khi tạo bất kỳ phiên/giao dịch thử nào trong bản validation; database `gcmb` chính phục hồi từ baseline này.
- Trạng thái/đường dẫn kiểm chứng trong `backend/target/store39-activation/state.json`; dữ liệu backup và password không commit Git.

Ngày 03/12/2026, PostgreSQL mất tệp trong thư mục `backend/data/postgres-schema39` sau khi đổi nhánh. Cụm hiện tại được khôi phục tại đường dẫn trong bảng trên từ ảnh chụp cục bộ lúc 00:31 ngày 03/12/2026. PostgreSQL chạy phục hồi WAL thành công. Đã xác minh 39 bảng vật lý, 120 view, 34.037 booking và 64.501 khoản thanh toán, rồi lưu `backend/secrets/local-gcmb-recovery-20261203/gcmb-before-shift-seed.dump` trước khi nạp các ca thử. Các phát sinh sau ảnh chụp chưa được đối chiếu.

Giá trị `GCMB_LOCAL_PGDATA` trỏ tới cụm của máy đang chạy. Giữ thư mục PostgreSQL và bản sao ngoài các đường dẫn được Git theo dõi ở những nhánh sử dụng. File ERD chỉ mô tả cấu trúc. Sao lưu database riêng trước khi chuyển máy.

## Migration và giữ chức năng

Tách riêng hai phương án lưu trữ để tránh trùng V84:

| Thư mục | Nội dung | Dùng khi |
| --- | --- | --- |
| `db/migration` | Các migration chung đếnV83 | Cả hai phương án |
| `db/migration-store39` | V84 gộp đúng39 bảng của ERD; V85 meInvoice; V86 VAT checkout | Cấu hình project hiện tại |
| `db/migration-wide39` | V84 meInvoice +V85 VAT cũ, giữ nguyên checksum | Phục hồi prototype34+5 hoặc nhánh112 bảng cũ |

Chọn đúng một nhánh lưu trữ; không thêm cả `store39` và `wide39` vào cùng Flyway locations. Các SQL đã có chỉ chuyển thư mục, không sửa checksum. Thứ tự các nhánh V66/V67/V68+ tiếp tục phải khớp lịch sử database nguồn.

File ERD gốc không có đủ default/index/trigger/view nghiệp vụ và có CHECK `operating_policy_threshold_hours_check` bị cắt. Migration V84 đã có trong repository bổ sung đầy đủ các thành phần này, sửa CHECK theo định nghĩa gốc và đối chiếu số dòng trong transaction. Không chạy thẳng file ERD lên database đang có dữ liệu.

Để giữ VAT và meInvoice đã thêm, bổ sung ba cột trên bảng có sẵn `gcmb_store.booking`: `tax_invoice_request__einvoice`, `bill__vat_amount`, `bill__vat_snapshot`. Các cột mới được mở qua view logic; không thêm bảng vật lý và không cộng VAT hồi tố lên bill cũ. meInvoice tiếp tục dùng MOCK.

## Kiểm tra bằng SQL

```sql
SELECT current_database(), current_user, inet_server_port();

SELECT schemaname, count(*) AS physical_tables
FROM pg_tables
WHERE schemaname IN ('gcmb', 'gcmb_store')
GROUP BY schemaname;
-- gcmb_store =39; gcmb không có bảng vật lý.

SELECT count(*) AS views FROM pg_views WHERE schemaname='gcmb';
--120

SELECT code, name FROM gcmb.room LIMIT 20;
```

Đợt chuyển dữ liệu đối chiếu 120 quan hệ logic, chiếu đúng các cột gốc và so SHA-256 của COPY binary đã sắp xếp. Kiểm thử thêm booking, thanh toán và phiên giả lập dùng database validation. Dữ liệu phân ca Hoa Bằng do người dùng yêu cầu được nạp riêng trên database chính và được ghi trong [Trạng thái nhân viên phục vụ order](Food%20Order%20Staff%20Availability.md).

Baseline validation khớp120/120 quan hệ trước khi ứng dụng mở cho người dùng. Sau khi ứng dụng chính chạy, có phát sinh ca làm và đăng nhập; giữ nguyên các phát sinh đó, đối chiếu lại từng dòng gốc của những bảng liên quan. Timestamps `last_login_at` thay đổi khi đăng nhập không phải sai lệch mật khẩu hoặc mất dữ liệu.

Đã qua50 kiểm tra API đọc/quyền,29 kiểm tra thanh toán/VAT/meInvoice MOCK,13 kiểm tra phân công trên bản validation, cùng42 kiểm thử Java liên quan. Backend/frontend trảHTTP200; bảng vật lý khớp đủ39 tên bảng của file ERD. Sau restore, đã ANALYZE lại39 bảng để các báo cáo dùng thống kê hiện tại.
