# Làm sạch database local ngày 13/11/2026

Bộ dữ liệu đang dùng ngày 27/11/2026 trên cổng 5432 được mô tả trong [Dữ liệu báo cáo local](Local%20Business%20Data%202026-11-27.md).

## Phạm vi đã được xác nhận

Theo yêu cầu trực tiếp của người dùng, database PostgreSQL `gcmb` tại `localhost:5432` đã được thay toàn bộ bằng seed nền hiện hành trong source. Tài liệu tham chiếu là `GCMB_Thanh_test_data.md`; đây là danh mục seed/test, không phải bản dump để import trực tiếp.

Trước khi thay: 25 cơ sở, 124 phòng, 15 tài khoản, 40 booking. Sau khi thay: 18 cơ sở, 108 phòng đều `AVAILABLE`, 6 tài khoản và 6 hồ sơ nhân viên seed. Có 16 combo, 2 quy tắc giá, 3 loại phòng, 4 vai trò, 4 khung ca và 8 đơn vị tồn kho. Có 19 tài khoản quỹ nền; không có giao dịch hoặc số dư đầu kỳ được tự tạo.

Tất cả bảng trong schema `gcmb` đã được đếm lại: ngoài các bảng seed nền và phân công, các bảng còn lại đều trống, bao gồm booking, thanh toán, cọc, hóa đơn, F&B, tồn kho phát sinh, tài sản, lịch ca phát sinh, lương và giao dịch tài chính.

## Tài khoản và đăng nhập

Sáu username còn lại: `letan.hoabang`, `letan.nguyenluongbang`, `qlcs.hoabang`, `qlcs.nguyenluongbang`, `qlcc`, `ketoan`.

Giữ nguyên password hash trước reset của đúng sáu tài khoản này; kiểm tra so sánh hash đã đạt. Không lưu mật khẩu hoặc hash trong tài liệu. Vai trò, cơ sở và phân công được nạp lại theo migration, không giữ những chỉnh sửa phân quyền local trước đây. Các tài khoản khác và mọi phiên đăng nhập cũ đã bị loại bỏ. Người dùng cần đăng nhập lại; nếu backend đang dừng thì khởi động theo README.

## Cách thực hiện và kiểm tra

- Tạo bản sao lưu đầy đủ bằng `pg_dump -Fc` trước khi thay dữ liệu; kiểm tra danh mục archive bằng `pg_restore --list` thành công.
- Tạm giữ schema và lịch sử Flyway cũ trong cùng database trong thời gian nạp mới, chỉ xóa bản tạm sau khi mọi kiểm tra thành công. Bản dump vẫn được giữ lại.
- Flyway chạy mới toàn bộ 58 migration từ source, sau đó `validate()` thành công; phiên bản cuối là V58. Không sửa file migration hoặc checksum của lịch sử cũ.
- Kiểm tra tự động số lượng cơ sở/phòng/tài khoản, các bảng booking/thanh toán/cọc/phiên trống và mật khẩu được giữ nguyên. Truy vấn độc lập sau reset xác nhận lại trạng thái phòng, lịch sử Flyway và số bản ghi của mọi bảng.
- Không chạy các fixture UC34–44 lịch sử, không nhập mock frontend hoặc thêm ba nhân viên tùy chọn. Không chạy toàn bộ test ứng dụng hay kiểm tra đăng nhập qua giao diện trong tác vụ này.

## Bản sao lưu và giới hạn khôi phục

File local: `backend/secrets/database-backups/gcmb-before-reset-20261113.dump` (783.294 byte).

SHA-256: `9BCF110DA4EB50C3624AFEE53AE9F11B05E58C95B86E2D3C20A30EB9B929378B`.

Thư mục `backend/secrets/` đã được Git bỏ qua; không commit hoặc gửi bản dump vì có dữ liệu tài khoản và nghiệp vụ cũ. Bản dump chứa database trước reset, gồm schema, dữ liệu và metadata Flyway cũ; không chứa file upload nằm ngoài PostgreSQL. File upload hiện hữu không bị xóa trong tác vụ này và có thể không còn bản ghi tham chiếu trong database mới.

Khôi phục cần dừng backend và các client ghi dữ liệu, rồi thay database/schema bằng bản dump qua công cụ PostgreSQL. Không import chồng lên seed mới bằng chế độ mặc định. Chỉ kiểm tra danh mục archive trong tác vụ này, chưa diễn tập restore bản dump sang database riêng.

## Lịch sử database local

Thao tác ngày 13/11 là thao tác một lần trên database local, không phải migration mới hoặc thay đổi API. Khác với seed V15 nguyên bản, mật khẩu hiện tại của sáu tài khoản seed được giữ lại để tiếp tục sử dụng. Thời điểm reset, các bảng nghiệp vụ phát sinh đều trống; trạng thái hiện tại sau khi nạp fixture xem trước được ghi ở phần dưới.

## Bộ dữ liệu xem trước dashboard quản lý cơ sở và cấp cao (22/11/2026)

Theo yêu cầu xem giao diện, database local `gcmb` đã được nạp fixture tại `backend/scripts/seed_branch_dashboard_preview.sql`. Fixture chỉ thuộc cơ sở **Hoa Bằng** (`qlcs.hoabang`), dùng mã `PV-DASH`, chạy trong transaction và có thể chạy lại mà không nhân đôi các dòng đã tạo. Không chạy trên VPS hoặc môi trường có dữ liệu thật.

Fixture thêm 10 booking đã hoàn tất cùng phân bổ phòng, phí phòng, đơn F&B, hóa đơn đã thanh toán và thanh toán tiền mặt liên kết. Năm hóa đơn nằm trong tháng hiện tại; năm hóa đơn khác trải từ tháng trước đến năm tháng trước đó để xem biểu đồ tháng/năm. Thêm một mặt hàng tồn thấp, hai ca sáng đã chấm công hôm nay, một đề nghị chi 5.800.000 ₫ chờ quản lý cấp cao duyệt và danh mục chi chỉ dành cho demo. Tổng xác nhận sau khi nạp: 10 hóa đơn xem trước, doanh thu tháng 1.525.000 ₫, doanh thu F&B 300.000 ₫, một mặt hàng tồn thấp, hai nhân viên có mặt trên hai người được phân ca, một đề nghị chi chờ duyệt. Đề nghị chưa được thanh toán và không được duyệt.

Các con số này là dữ liệu hư cấu chỉ để xem giao diện và làm thay đổi báo cáo tài chính/hàng chờ phê duyệt của database local. Cảnh báo demo khai thác mặt hàng tồn thấp; các sự cố thiết bị mức cao hiện có ở Hoa Bằng tạo cảnh báo đỏ. Các bảng sự cố/điều chuyển và phòng hiện hữu được giữ nguyên; fixture không thêm dữ liệu lên hệ thống triển khai. Có thể xóa các dòng `PV-DASH` bằng `backend/scripts/cleanup_branch_dashboard_preview.sql` trước khi dùng database này cho nghiệp vụ thật.

## Bản dump vận hành 10 tháng (23/11/2026)

Theo yêu cầu của người dùng, file `GCMB_du_lieu_10_thang_2026.sql` được khôi phục vào một cụm PostgreSQL 18 riêng, database `gcmb`, chỉ lắng nghe trên `127.0.0.1:55433`. Không nhập chồng lên `localhost:5432/gcmb`; database cũ và fixture xem trước vẫn nguyên trạng. Dữ liệu khôi phục được lưu trong thư mục build bị Git bỏ qua `backend/target/gcmb-2026-realdata-pgdata`.

Đối chiếu sau restore: 18 cơ sở, 108 phòng, 34.034 booking, 30.471 hóa đơn, 64.499 khoản thanh toán và 239 tài khoản; hóa đơn đã thanh toán có ngày từ 01/02/2026 đến 21/11/2026. `flyway_schema_history` ở V59 (`salary payment evidence`), trong khi source hiện có migration đến V58. Đã áp dụng `backend/scripts/source_import_schema.sql` vào database riêng để các API báo cáo có đủ bảng provenance; báo cáo dùng hóa đơn và khoản thanh toán vận hành làm dữ liệu thay thế khi cơ sở chưa có invoice nhập nguồn. `backend/.env` local trỏ đến database nhập riêng và tắt Flyway validate cho môi trường này; không chuyển tùy chọn đó sang database khác. Bản dump gốc nằm ngoài repository và không được thêm vào Git.

### Khởi động cụm dữ liệu đã khôi phục trên Windows

Với `DB_URL=jdbc:postgresql://127.0.0.1:55433/gcmb`, đặt cấu hình sau trong `backend/.env` và chạy `npm.cmd start` từ `frontend/`.

```dotenv
GCMB_LOCAL_PGDATA=target/gcmb-2026-realdata-pgdata
GCMB_LOCAL_PG_CTL="C:/Program Files/PostgreSQL/18/bin/pg_ctl.exe"
SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/migration-equipment-first,classpath:db/migration-salary-first
```


Launcher dùng `pg_ctl` và `pg_isready` từ cùng bộ cài PostgreSQL. Trên Windows, launcher dùng `Start-Process` của PowerShell để khởi động cụm trong console ẩn riêng. PostgreSQL tiếp tục chạy sau khi dừng ứng dụng bằng Ctrl+C. Nếu `pg_ctl status` báo cụm đã dừng trong khi cổng vẫn có tiến trình lắng nghe, launcher đối chiếu PID của cổng với `postmaster.pid` và chờ PostgreSQL nhận kết nối trước khi dùng lại. Nếu cụm không sẵn sàng, kiểm tra `backend/target/gcmb-2026-realdata-pgdata.log`.

Database này đã ghi nhận V68 `salary_payment_batches`. Bỏ `SPRING_FLYWAY_VALIDATE_ON_MIGRATE=false` nếu còn từ lần khôi phục ban đầu để dùng validation mặc định. Đối với database khác, xem cách chọn location theo lịch sử. [Hướng dẫn tương thích Flyway](Flyway%20V66-V67%20Compatibility.md)

Launcher dùng `pg_ctl` của PostgreSQL 18 để bật cụm hiện có và chờ cụm sẵn sàng trước khi chạy Spring Boot. Nếu cụm đã chạy đúng địa chỉ, launcher dùng lại tiến trình đó. Sau khi dừng ứng dụng bằng Ctrl+C, PostgreSQL tiếp tục chạy. Nếu PostgreSQL không khởi động, xem `backend/target/gcmb-2026-realdata-pgdata.log`.


Khi kiểm tra bản sửa khởi động trên máy này, Flyway áp dụng migration V65 có sẵn trong source. Lần khởi động kế tiếp xác nhận schema đã cập nhật, API health trả `UP` và trang `/dang-nhap` trả HTTP 200.

### Đồng bộ phiên bản migration V66–V67 (25/11/2026)

Database local đã áp dụng thành công V66 `equipment_asset_code_counters` ngày 24/11/2026. Source được sắp xếp lại để giữ nguyên nội dung đó ở V66; V67 là migration `cash_closing_notifications`, vốn trước đây mang số V59 nhưng trùng với `salary_payment_evidence`. Nếu V66 bị gán lại cho thông báo chốt quỹ và bộ đếm bị đưa sang V67, lần khởi động tiếp theo sẽ cố tạo lại bảng `gcmb.equipment_asset_code_counter` và backend dừng. Không sửa lịch sử Flyway hoặc xóa bảng/dữ liệu để xử lý trường hợp này.

Vì thư mục dữ liệu đang nằm dưới `backend/target/`, hãy sao lưu hoặc chuyển cụm sang thư mục dữ liệu riêng và cập nhật `GCMB_LOCAL_PGDATA` trước khi chạy Maven `clean`.
