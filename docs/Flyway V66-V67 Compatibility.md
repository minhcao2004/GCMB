# Tương thích lịch sử Flyway V66–V73

## Phạm vi

Các database đã áp dụng migration theo thứ tự khác nhau trước khi source được hợp nhất. Chọn location theo lịch sử của từng database, giữ nguyên phiên bản, checksum và bật validation.

`db/migration` chứa V1–V65 và các phiên bản dùng chung từ V74. Flyway nạp thư mục này cùng một location cho V66/V67 và một location cho V68–V73.

| Location | Thứ tự migration |
| --- | --- |
| `db/migration-equipment-first` (mặc định) | V66 bộ đếm mã thiết bị, V67 thông báo chốt quỹ |
| `db/migration-notifications-first` | V66 thông báo chốt quỹ, V67 bộ đếm mã thiết bị |
| `db/migration-checkout-first` (mặc định) | V68 hoàn cọc, V69 trả lương theo lô, V72 giải phóng phòng giữ trước check-in, V73 hủy đơn F&B chưa phục vụ sau chốt bill |
| `db/migration-salary-first` | V68 trả lương theo lô, V69 giải phóng phòng giữ trước check-in, V70 hủy đơn F&B chưa phục vụ sau chốt bill, V71 hoàn cọc |

Cấu hình mặc định nằm trong `application.yaml`, dùng chung cho dev, prod và profile kiểm thử. `validate-on-migrate` vẫn bật trong dev/prod; thiếu thư mục migration được cấu hình sẽ làm startup thất bại.

## Chọn đúng bộ cho database hiện có

Đọc lịch sử trước khi thay cấu hình:

```sql
SELECT version, description, script, checksum, success
FROM public.flyway_schema_history
WHERE version IN ('66', '67', '68', '69', '70', '71', '72', '73')
ORDER BY installed_rank;
```

Chọn từng location độc lập. Dùng tên script V66 để chọn bộ V66/V67 và tên script V68 để chọn bộ V68–V73. Nếu chưa chạy tới một trong hai mốc, dùng location mặc định cho mốc đó. Nếu đã ghi nhận các phiên bản sau mốc, đối chiếu cả tên script và checksum với bộ đã chọn. Lịch sử khác các bộ trên cần được đối chiếu riêng.

Đặt `SPRING_FLYWAY_LOCATIONS` trong `backend/.env` khi chạy `npm start`, hoặc trong môi trường của tiến trình backend khi chạy trực tiếp. Với V66 `cash_closing_notifications` và V68 `checkout_deposit_refunds`, dùng:

```dotenv
SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/migration-notifications-first,classpath:db/migration-checkout-first
```

Sau khi đổi location, khởi động lại backend. `npm.cmd start` từ `frontend/` dựng lại tài nguyên migration trong `backend/target/classes/db/`. Khi chạy Maven trực tiếp sau khi migration đổi thư mục, dọn riêng tài nguyên sinh ra ở `backend/target/classes/db/` trước khi build. Giữ thư mục PostgreSQL dưới `backend/target/` nếu cụm vẫn dùng dữ liệu ở đó.

## Database local cổng 55433 (29/11/2026)

`127.0.0.1:55433/gcmb` đã ghi nhận V66 `equipment_asset_code_counters` và V68 `salary_payment_batches` (checksum `1475596078`). Chạy với `checkout-first` khiến V69 cố tạo lại bảng `gcmb.salary_payment_batch` và dừng với SQLSTATE `42P07`. Cấu hình đúng cho database này:

```dotenv
SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/migration-equipment-first,classpath:db/migration-salary-first
```

Bỏ giá trị `SPRING_FLYWAY_VALIDATE_ON_MIGRATE=false` từng dùng sau restore. Flyway tiếp tục bằng V69 giải phóng phòng giữ trước check-in, V70 hủy đơn F&B chưa phục vụ, V71 hoàn cọc và V74 cấu hình chính sách vận hành.

Đã tạo bản sao lưu local trước khi khởi động. Flyway xác thực 72 migration và áp dụng bốn migration còn thiếu, lên V74. Sau khi chạy, số booking (34.036), hóa đơn (30.473) và lượt trả lương (1.935) khớp số đếm ban đầu. Backend và proxy frontend trả `UP`, trang đăng nhập trả HTTP 200.

Khi chuyển từ nhánh `Trong` dùng một thư mục `db/migration` về nhánh `main`, đặt lại `SPRING_FLYWAY_LOCATIONS` theo cấu hình cổng 55433 ở trên. Cùng một checkout dùng chung file `backend/.env` khi đổi nhánh. Thiếu cấu hình này trên `main` sẽ dùng `checkout-first` và báo khác checksum ở V68/V69 khi xác thực database `salary-first`.

Lần kiểm tra sau khi chuyển về `main`, Flyway xác thực 73 migration và áp dụng riêng V75 `configurable_attendance_reward`. Đã sao lưu database local trước khi áp dụng. Số đếm trước và sau khớp nhau ở 34.037 booking, 30.474 hóa đơn và 1.935 lượt trả lương. Backend và proxy frontend trả `UP`, trang đăng nhập trả HTTP 200.

## Database local đã đối chiếu ngày 26/11/2026

Database `localhost:5432/gcmb` có V66 notifications (checksum `639331970`) và V67 equipment (checksum `-1240487493`), cả hai đã thành công. Lần kiểm tra ngày 26/11 chọn `migration-notifications-first` trong `backend/.env`. Lịch sử Flyway, schema và dữ liệu nghiệp vụ đã được giữ nguyên trong lần kiểm tra đó.

Đã tạo bản sao lưu dạng custom archive trong `backend/secrets/database-backups/` trước khi kiểm tra khởi động. Thư mục này bị Git bỏ qua; không gửi hoặc commit bản dump vì có dữ liệu tài khoản và nghiệp vụ.

Kiểm tra sau sửa: Flyway xác thực thành công 67 migration, báo schema V67 đã cập nhật và không cần chạy migration mới. Backend health trả `UP`; trang đăng nhập trả HTTP 200 với header HTML và proxy API qua frontend trả `UP` với header JSON. Dấu kiểm tra toàn bộ bảng lịch sử Flyway giữ nguyên; số booking 34.038 và hóa đơn 30.471 không đổi. Không chạy lại bộ unit test toàn dự án hoặc triển khai VPS trong lần sửa này.

## Quy tắc cho thay đổi tiếp theo

Thêm thay đổi schema sau V74 trong thư mục dùng chung. Giữ nguyên nội dung và số phiên bản của các migration tương thích đã phát hành.

### Database local đã chạy V78 trước V76 và V77

Nếu lịch sử đã ghi nhận `V78__stock_receipt_names.sql` nhưng chưa có V76 và V77 của `main`, chạy backend một lần với `SPRING_FLYWAY_OUT_OF_ORDER=true` để Flyway áp dụng các phiên bản còn thiếu. V76 bổ sung ngày điều chuyển thiết bị. V77 chuyển những khoản hoàn ứng trên ngưỡng đủ điều kiện sang hàng chờ Quản lý cấp cao. Sao lưu database trước lần chạy này. Sau khi Flyway xác nhận V76 và V77 đều thành công, bỏ biến môi trường đó cho các lần khởi động tiếp theo. Database chạy migration theo thứ tự V76, V77 rồi V78 dùng cấu hình thông thường.

## Trùng V68 sau merge ngày 28/11/2026

Source sau merge có hai file V68 cho hoàn cọc checkout và trả lương theo lô. Database local `localhost:5432/gcmb` đã áp dụng thành công `V68__checkout_deposit_refunds.sql` với checksum `-373126470`, chưa có bảng `gcmb.salary_payment_batch`. Giữ V68 hoàn cọc và chuyển migration trả lương sang `V69__salary_payment_batches.sql`, giữ nguyên nội dung SQL.

Thứ tự này hiện nằm trong `migration-checkout-first`. Database đã áp dụng `V68__salary_payment_batches.sql` dùng `migration-salary-first` theo hướng dẫn ở trên.

Đã kiểm tra cả hai bộ location có 69 phiên bản duy nhất. Chạy launcher thành công trên database local, Flyway xác thực 69 migration và áp dụng V69. Backend health và health qua proxy frontend trả `UP`, trang đăng nhập trả HTTP 200, frontend biên dịch thành công. Đã dừng phiên kiểm tra và xác nhận cổng 3000/8080 được giải phóng. Phạm vi kiểm tra là khởi động ứng dụng, chưa kiểm thử nghiệp vụ trả lương theo lô.
