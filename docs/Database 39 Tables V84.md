# Gộp database còn 39 bảng (V84, 02/12/2026)


Với cụm GCMB tại `127.0.0.1:55459/gcmb` đã chạy đến V86, cấu hình Flyway dùng `classpath:db/migration,classpath:db/migration-equipment-first,classpath:db/migration-salary-first,classpath:db/migration-store39`. V84 nằm ở thư mục migration chung và hai migration đã áp dụng cho meInvoice và VAT nằm ở `migration-store39`. Lịch sử và checksum của các migration này phải khớp trước khi khởi động backend.

**Cấu hình vận hành hiện tại:** `127.0.0.1:55459/gcmb`,39 bảng trong `gcmb_store`, dữ liệu ở `backend/data/postgres-schema39`, Flyway V86. Xem [nguồn dữ liệu và kiểm chứng hiện hành](Database%2039%20Tables%20Active.md). Migration gộp đã chuyển nguyên checksum sang thư mục `db/migration-store39`; các mục bên dưới ghi lại thiết kế và các lần thử trước, không thay cho cấu hình hiện hành.


## Kết quả

Migration `V84__consolidate_into_39_store_tables.sql` chuyển toàn bộ dữ liệu nghiệp vụ từ 112 bảng trong schema `gcmb` sang **39 bảng vật lý** trong schema `gcmb_store`, theo thiết kế `gcmb-39-erd.sql`.

- Mỗi bảng cũ trở thành một `kind` trong một bảng gộp; cột cũ `x` của bảng `t` nằm ở cột `t__x`. Ví dụ `gcmb.payment.amount` → `gcmb_store.customer_money_record.payment__amount` với `kind = 'payment'`.
- 112 tên bảng cũ trong `gcmb` được giữ lại dưới dạng **view tự cập nhật** (không chứa dữ liệu). Code Java, API, frontend không phải sửa: `SELECT/INSERT/UPDATE/DELETE`, `ON CONFLICT`, `FOR UPDATE`, `LOCK TABLE` qua view ghi thẳng vào 39 bảng.
- Không mất dữ liệu hoặc lịch sử: migration đếm lại từng bảng trong cùng transaction và dừng nếu lệch.

## Giữ nguyên nghiệp vụ

File `gcmb-39-erd.sql` chỉ có bảng, khóa, CHECK, FK, EXCLUDE. V84 bổ sung các phần file thiếu để không mất quy tắc:

| Thành phần | Số lượng | Cách giữ |
| --- | --- | --- |
| Default cột (id, created_at, trạng thái…) | 271 | Đặt trên view |
| Index phụ (18 unique nghiệp vụ, vd. một lần trả lương, username không phân biệt hoa thường) | 249 | Tạo trên bảng gộp; index thường giới hạn theo `kind` |
| Trigger nghiệp vụ (bất biến lịch sử, khóa kỳ, ghi tồn kho, cọc, thanh toán…) | 41 | Chép sang bảng gộp, chỉ chạy cho đúng `kind`, đọc NEW/OLD theo cột cũ |
| View báo cáo (`v_bill_balance`, `v_account_balance`…) | 8 | Tạo lại nguyên văn |
| Hàm `room_has_blocking_incident` | 1 | Tạo lại sau khi đổi bảng |

Trigger `_assign_kind` điền `kind` khi INSERT qua view. Lỗi cú pháp trong file nguồn (dòng 1930, CHECK `operating_policy_threshold_hours_check` bị cắt cụt) đã được khôi phục theo định nghĩa gốc.

## Kiểm thử (dump thật 02/12/2026: 88.204 booking, 118.666 thanh toán, 1.791.201 dòng)

- Dữ liệu: checksum toàn bộ nội dung 121 bảng/view trước và sau V84 trùng khớp.
- API: 161 GET endpoint × 4 vai trò (kế toán, QLCC, quản lý cơ sở, lễ tân) so với backend chạy schema cũ: 525 phản hồi giống hệt. Khác biệt còn lại chỉ là CSRF token ngẫu nhiên, nhật ký do chính lượt test tạo, thời điểm tạo file xlsx, và thứ tự các dòng **trùng khóa sắp xếp** (xem bên dưới).
- Ghi dữ liệu: 17 kịch bản (bất biến thanh toán/audit/tồn kho, cơ sở ngừng hoạt động, tồn kho âm, cọc vượt số dư, khóa kỳ tài chính, upsert bộ đếm mã thiết bị, khóa tài khoản khi nhân viên nghỉ, bàn giao tiền ca, cột generated, FK, `LOCK TABLE`) cho kết quả giống schema cũ.
- Cài mới V1→V84 trên database trống: khởi động thành công, đủ 39 bảng.
- Hiệu năng sau `ANALYZE`: tổng thời gian toàn bộ GET bằng schema cũ (tỉ lệ 0,99). V84 tự chạy `ANALYZE` ở cuối.
- V84 mất khoảng 50–90 giây với dump trên.

## Lưu ý cho team

- **Không thay đổi so với tài liệu cũ về API hoặc luồng nghiệp vụ.** Thay đổi nằm ở lưu trữ.
- Thông báo lỗi database có thể nêu tên bảng gộp (vd. `catalog_entry` thay vì `room_type`); thiếu cột bắt buộc nay báo qua CHECK `lab_required_<bảng>` (SQLSTATE 23514 thay vì 23502). Code hiện chỉ đọc tên ràng buộc `no_room_overlap`, `no_booking_parallel_rooms` và thông điệp trigger, đều giữ nguyên.
- Một số danh sách sắp xếp theo `created_at` không có tiêu chí phụ (vd. `/api/v1/reception/bookings`, `/api/v1/reception/bills`, danh sách đề nghị chi, cảnh báo tồn kho trên dashboard `LIMIT 24`). Khi nhiều dòng trùng thời điểm, thứ tự hoặc các dòng được chọn có thể khác trước. Đây là hành vi vốn không xác định; thêm `, id` vào `ORDER BY` nếu cần ổn định.
- **Migration mới sau V84:** không `ALTER TABLE gcmb.<bảng cũ>` nữa vì đó là view. Thêm cột vào bảng gộp với tên `<kind>__<cột>`, rồi `CREATE OR REPLACE VIEW gcmb.<kind>` thêm cột đó ở cuối. Bảng mới có thể tạo trực tiếp (sẽ làm tăng số bảng).
- Sao lưu database trước khi deploy. V84 chạy trong một transaction; lỗi sẽ rollback toàn bộ.
- `gcmb_store` không có PRIMARY KEY, chỉ UNIQUE theo thiết kế file 39 bảng; FK vẫn hoạt động.

## Áp dụng trên database local `localhost:5432/gcmb` (02/12/2026)

- Sao lưu trước khi chạy: `db-backups/gcmb_before_v84.dump` (định dạng custom của `pg_dump`, 121 MB). Thư mục này không commit; khôi phục bằng `pg_restore` nếu cần quay lại V83.
- Database này dùng lịch sử V66 notifications + V68 checkout, nên `backend/.env` phải có `SPRING_FLYWAY_LOCATIONS=classpath:db/migration,classpath:db/migration-notifications-first,classpath:db/migration-checkout-first` (xem [Flyway V66-V67 Compatibility](Flyway%20V66-V67%20Compatibility.md)). Thiếu dòng này, Flyway báo sai checksum V66/V67 và không chạy V84.
- Flyway áp dụng V84 trong 1 phút 43 giây. Sau đó: 39 bảng vật lý trong `gcmb_store`, 0 bảng vật lý trong `gcmb`, 120 view (112 view tên bảng cũ + 8 view báo cáo).
- Số dòng của cả 112 bảng cũ trước và sau trùng khớp từng bảng (tổng 1.670.266 dòng), và đúng bằng tổng số dòng trong 39 bảng.
- INSERT/UPDATE/DELETE qua view `gcmb.permission` ghi đúng vào `gcmb_store.access_catalog` với `kind='permission'`, tự điền `id`/`created_at`, không chạm dòng `kind='role'`. CHECK `role_code_check` vẫn chặn mã vai trò không hợp lệ. Trigger bất biến vẫn chặn UPDATE `payment` và `audit_event`. Các thử nghiệm ghi chạy trong transaction và đã rollback.
- Backend khởi động với DB V84: Flyway validate 82 migration, Hibernate `ddl-auto: validate` đạt, Tomcat chạy cổng 8080. Endpoint đăng nhập/CSRF trả kết quả đúng, không có lỗi SQL. Chưa kiểm thử các API cần đăng nhập vì môi trường kiểm thử không có mật khẩu tài khoản seed.
