# GCMB trên VPS ngày 29/11/2026

Đã triển khai commit `b83b6b9c9ae348fc9961cc95d10acb155d29a668` cùng snapshot PostgreSQL local tạo lúc 18:24 ngày 29/11/2026 theo giờ Việt Nam.

- Website tại https://gcmb.103.78.1.178.sslip.io, thư mục ứng dụng `/opt/gcmb`, Compose project `gcmb`.
- Database đang phục vụ là `gcmb_release_20261129_112359`. Database VPS trước đó vẫn được giữ tên `gcmb`.
- Đã restore và đối chiếu 111 bảng. Snapshot có 18 cơ sở, 88.204 booking, 85.267 hóa đơn, 239 tài khoản, 263 nhân viên, 122.174 giao dịch tài chính và 194 phiếu nhập kho. Số bản ghi sau khởi động khớp snapshot.
- Đã kiểm tra SHA-256 của các archive chuyển lên và từng tệp trong 1.820 tệp đính kèm local. Tệp được nhập vào volume `gcmb_attachments`. Các tệp Cloudinary tiếp tục dùng cấu hình cloud của local.
- Đã đối chiếu dấu kiểm tra ID, tên đăng nhập và hash mật khẩu giữa local và VPS. Người dùng đăng nhập bằng tài khoản GCMB local. Các token phiên và khôi phục cũ trong `gcmb.auth_token` được loại khỏi bản chuyển lên.
- Backend dùng profile `prod`, lịch sử Flyway tại `public.flyway_schema_history`, phiên bản hiện tại V80. Location tương thích là `db/migration`, `db/migration-notifications-first` và `db/migration-checkout-first`. `SPRING_FLYWAY_OUT_OF_ORDER=false`.

## Sao lưu và khôi phục

Thư mục private của lần triển khai là `/opt/gcmb/private/20261129-112359/`. Thư mục có quyền 700 và cấu hình môi trường có quyền 600.

- `gcmb-local.dump` là snapshot local dùng để triển khai.
- `server-at-switch.dump` là backup database VPS ngay sau khi dừng ghi để chuyển phiên bản.
- `server-source-before.tar.gz`, `server-before.env` và `server-attachments-at-switch/` giữ source, cấu hình và tệp của bản trước.
- `verification.json` ghi số bảng, số tệp và số bản ghi đã kiểm tra.
- `rollback.sh` khôi phục source, cấu hình và image cũ rồi chuyển về database `gcmb`. Chỉ dùng script này cho lần triển khai này sau khi đánh giá dữ liệu phát sinh trên bản mới.
- Các image cũ còn được gắn tag `gcmb-backend:before-20261129-112359` và `gcmb-web:before-20261129-112359`.

Bản snapshot local và bản sao lưu của VPS nằm trong thư mục Git bỏ qua `backend/secrets/deploy/20261129-112359/` trên máy triển khai. Dữ liệu giữa local và VPS độc lập sau thời điểm snapshot.

## Kiểm tra

Backend và frontend đã build trực tiếp trên VPS. Backend được khởi động thử với database mới trước khi chuyển website. Sau chuyển, backend và PostgreSQL healthy.

HTTPS, trang đăng nhập và các đường dẫn React sâu trả HTTP 200 với bundle mới. API health trả `UP`. Cookie CSRF có `Secure`, API kế toán chặn truy cập ẩn danh bằng 401, yêu cầu đăng nhập với tài khoản giả trả 401 và POST thiếu CSRF trả 403.

Frontend build còn cảnh báo hook có sẵn ở `BookingEditDialog.js`. Lần triển khai này kiểm tra khởi động, dữ liệu, tệp, HTTPS và xác thực cơ bản. Các giao dịch SePay thật, gửi email thật, toàn bộ nghiệp vụ theo vai trò và tải đồng thời chưa được kiểm thử trong lần triển khai.

## Bản cập nhật giao diện và hóa đơn thuế

Bản `20261129-ui-1edb10` cập nhật màn thanh toán, điều kiện gửi yêu cầu hóa đơn thuế, form nhận khách tại quầy và phân trang booking, thiết bị. VPS tiếp tục dùng database `gcmb_release_20261129_112359` với Flyway V80.

- Đã kiểm tra API health trả `UP`, trang đăng nhập, booking và hóa đơn thuế trả HTTP 200. Mã băm bundle công khai `main.c813283a.js` khớp image web.
- Bản sao lưu PostgreSQL đã được kiểm tra bằng `pg_restore --list`. Mã nguồn trước khi chuyển bản và kết quả xác minh nằm trong `/opt/gcmb/private/20261129-ui-1edb10/`.
- Image trước khi cập nhật được giữ ở `gcmb-backend:before-20261129-ui-1edb10` và `gcmb-web:before-20261129-ui-1edb10`.

## Bản cập nhật sự cố thiết bị và tìm kiếm

Bản `20261129-incidents-85a175` được triển khai lên cùng database `gcmb_release_20261129_112359`. Flyway đã áp dụng V81 và ghi nhận phòng bị ảnh hưởng cho 12 báo cáo hiện có. Bản build web công khai dùng `main.e2fa1622.js`.

- Bản sao PostgreSQL đã qua kiểm tra migration, khóa phòng khi báo cáo, giữ trạng thái bảo trì sau checkout và tự mở lại khi sự cố cản trở cuối cùng được xử lý. Kiểm tra SQL cũng xác nhận điều kiện trùng món và liên kết kho.
- Sau khi chuyển bản, API health trả `UP`, các trang đăng nhập, booking, sự cố và thanh toán trả HTTP 200. API thực đơn công khai tìm được món có tên tiếng Việt khi gửi từ khóa không dấu.
- Bản sao lưu, mã nguồn trước khi chuyển và kết quả xác minh nằm trong `/opt/gcmb/private/20261129-incidents-85a175/`. Image trước được giữ bằng tag `before-20261129-incidents-85a175` của từng service.

## Bản cập nhật chấm công và chứng từ lô lương

Bản `20261129-payroll-7f6718` chạy trên database `gcmb_release_20261129_112359` với Flyway V82. Bundle công khai là `main.cd899f9e.js`. API health trả `UP`; trang lương Kế toán và trang Quản lý chi nhánh trả HTTP 200. API tải chứng từ lô yêu cầu đăng nhập.

Luồng chọn đúng nhân viên và tải chứng từ được kiểm tra với dữ liệu giả lập. Migration V82 đã qua kiểm tra trên bản sao PostgreSQL với cả chứng từ lô mới và dữ liệu tham chiếu cũ. Bản sao lưu và kết quả xác minh nằm trong `/opt/gcmb/private/20261129-payroll-7f6718/`. Image trước được giữ bằng tag `before-20261129-payroll-7f6718` của từng service.

## Bản cập nhật mở lại kỳ tài chính, thông tin nhận tiền và kết quả sự cố

Bản `20261129-period-expense-fe4336` chạy trên database `gcmb_release_20261129_112359` với Flyway V82. Bundle công khai `main.101e866e.js` khớp mã băm của image web. API health trả `UP`. Các trang Chốt kỳ, Chi & hoàn ứng, Chi phí cơ sở và Sự cố trả HTTP 200. API nghiệp vụ trả 401 khi chưa đăng nhập.

Đã chạy 40 kiểm thử frontend và 25 kiểm thử backend. Bản sao PostgreSQL xác nhận có thể mở lại kỳ đã khóa, lưu lý do, ghi bút toán vào kỳ cũ và bổ sung thông tin nhận tiền cho đề nghị đang chờ thanh toán. Các thao tác kiểm tra dữ liệu chạy trên bản sao tạm. Kỳ 11/2026 đang mở và kỳ 08/2026 đã khóa tại thời điểm đối chiếu trước triển khai.

Bản sao lưu và kết quả xác minh nằm trong `/opt/gcmb/private/20261129-period-expense-fe4336/`. Image trước khi chuyển bản được giữ bằng tag `before-20261129-period-expense-fe4336` cho từng service.

## Bản gỡ thao tác bắt đầu xử lý sự cố

Bản `20261129-incident-start-e8164e` đã gỡ hộp thoại cũ và API ghi tiến trình thủ công. Quản lý lưu kết quả trực tiếp sau bước đánh giá. VPS chạy Flyway V82, API health trả `UP`, các trang Thiết bị & sự cố của Quản lý cơ sở và Lễ tân trả HTTP 200. Bundle `main.101e866e.js` khớp image web. Bản sao lưu và kết quả xác minh nằm trong `/opt/gcmb/private/20261129-incident-start-e8164e/`.

## Bản chặn điều chỉnh kỳ đã khóa và phục hồi phiếu đối soát tháng 02/2026

Bản `20261129-period-lock-c4181c` chặn ghi điều chỉnh vào giao dịch thuộc kỳ gốc đã khóa và tách số phiếu chờ đối soát khỏi số ngày–quỹ chưa lập phiếu. Bản backend `20261129-cash-review-c454b7` sửa lỗi xác nhận hoặc trả lại phiếu lịch sử. VPS chạy Flyway V82. Bundle công khai `main.66b2a81b.js` khớp image web và API health trả `UP`.

Đã khôi phục 433 phiếu tháng 02/2026 từ `local-workflow-thin-20261127.dump`, sau khi đối chiếu số dư đầu ngày, tiền thu và tiền chi của từng phiếu với sổ nguồn. 431 phiếu khôi phục kèm trạng thái và lịch sử đã đối soát. Hai phiếu ngày 28/02/2026 của GenZ Cinema Nguyễn Lương Bằng và GenZ Cinema Nguyễn Văn Lộc được đưa về hàng chờ để thao tác thử. Kỳ trên VPS đang mở, có 493 phiếu đã đối soát và 2 phiếu chờ. Đã diễn tập xử lý hai phiếu và khóa lại kỳ trên bản sao PostgreSQL.

Script dữ liệu `backend/scripts/restore_february_2026_cash_closings.sql` chỉ áp dụng cho bộ dữ liệu khớp đủ 433 phiếu. Bản sao lưu, SQL kèm trích xuất phiếu tháng 02 và kết quả xác minh nằm trong `/opt/gcmb/private/20261129-cash-review-c454b7/`. Đã chạy 40 kiểm thử frontend và 17 kiểm thử backend trên các file sẵn có.

## Phục hồi dữ liệu chốt kỳ tháng 03–11 và cập nhật hai nút thao tác

Bản `20261129-period-data-27a0d7` dùng CSS công khai `main.806c9dbc.css`. Hai nút Chốt kỳ đã qua kiểm tra desktop và chiều rộng 360 px. Các đường dẫn Chốt kỳ tháng 10 và tháng 11 trả HTTP 200. Ba kiểm thử dashboard hiện có đều đạt.

Đã khôi phục 4.101 phiếu tháng 03–11 từ bản lưu ngày 27/11 theo `backend/scripts/restore_remaining_2026_cash_closings.sql`. Mỗi phiếu đã được đối chiếu số tiền đầu ngày, thu và chi với sổ nguồn. Tháng 03–09 hết mục chờ trong các điều kiện chốt kỳ. Tháng 10 đang mở, còn hai phiếu ngày 31/10 của GenZ Cinema Âu Cơ và GenZ Cinema Nguyễn Thái Bình. Đã diễn tập xử lý hai phiếu và khóa kỳ tháng 10 trên bản sao PostgreSQL.

Tháng 11 đã hoàn tất các phiếu tiền mặt mô phỏng ngày 20–21/11 và đóng 12 đề nghị chi, 68 yêu cầu hoàn cọc và 4 ngoại lệ SePay khớp dấu hiệu dữ liệu mô phỏng. Ở nhóm tiền mặt còn hai ngày chưa có phiếu, 25/11 tại Music Box Quận 10 và 29/11 tại GenZ Cinema Nguyễn Lương Bằng 86-88. Kỳ tháng 11 còn điều kiện hết tháng, 18 cơ sở chờ chốt công, một kỳ lương chưa xác nhận, hai đề nghị chi và năm yêu cầu hoàn cọc đang mở.

Bản sao lưu trước khi áp dụng, SQL kèm dữ liệu trích từ archive và kết quả kiểm tra VPS nằm trong `/opt/gcmb/private/20261129-period-data-27a0d7/`.

## Bản cập nhật sửa kết quả sự cố đã lưu

Bản `20261129-incident-edit-866286` chạy trên database `gcmb_release_20261129_112359` với Flyway V83. API health trả `UP`. Trang đăng nhập, Thiết bị & sự cố của Quản lý cơ sở và trang Sự cố của Lễ tân trả HTTP 200. Bundle công khai `main.191d28ed.js` khớp mã băm của image web.

Đã chạy 40 kiểm thử frontend và 17 kiểm thử backend hiện có. Kiểm tra API với vai trò Quản lý cơ sở trên bản sao PostgreSQL xác nhận lưu lần đầu, sửa kết quả đã lưu, giữ hoặc thay chứng từ, chặn phiên bản cũ và từ chối tình trạng **Chưa khắc phục**. Backend trước đó đã khởi động thử với database V83 để xác minh khả năng quay lại image cũ.

Bản sao lưu và kết quả xác minh nằm trong `/opt/gcmb/private/20261129-incident-edit-866286/`. Image trước khi chuyển bản được giữ bằng tag `before-20261129-incident-edit-866286` của từng service.

## Ngoài tài liệu hiện có

Code và dữ liệu hiện tại đã được đưa lên website công khai. Database cũ và các bản sao lưu vẫn được giữ để khôi phục. Cấu hình Compose tiếp tục được quản lý trong `.env` riêng của VPS.
