# Trạng thái nhân viên phục vụ order

## Cách sử dụng

Trong **Lễ tân → Order & yêu cầu món**, khối **Nhân viên phục vụ trong ca** hiển thị từng người và trạng thái:

- **Sẵn sàng (READY):** nhân viên đủ điều kiện trong ca, không có order `ACCEPTED` thuộc booking `IN_HOUSE` được giao cho mình.
- **Đang phục vụ (BUSY):** còn ít nhất một order như trên. Hiển thị số order đang xử lý và mã các phòng đang phục vụ.
- Người không trong ca hoặc không đủ điều kiện không nằm trong danh sách phân công; không hiểu là sẵn sàng.

Trạng thái được tính từ ca làm và order, không nhập tay và không phải trạng thái hồ sơ nhân sự `ACTIVE/INACTIVE`. Giữ quy tắc BR-123: người được phân công là lễ tân có tài khoản/hồ sơ hoạt động, phân công cơ sở còn hiệu lực và có lượt phân ca `CONFIRMED` trong ca `OPEN` đang diễn ra tại cơ sở của booking.

Trạng thái cũng xuất hiện ở lựa chọn nhân viên trong cửa sổ nhận order QR tại **Tổng quan phòng**, cửa sổ gọi món tại phòng và cửa sổ **Ghi nhận order**. Có thể chọn bất kỳ nhân viên nào đủ điều kiện trong ca, kể cả người đang phục vụ một hoặc nhiều đơn. Nơi có chọn sẵn sẽ ưu tiên người sẵn sàng, rồi đến người có ít đơn đang xử lý theo thứ tự API trả về.

Danh sách chọn hiển thị phòng ngay bên cạnh trạng thái. Khi đã chọn nhân viên, các phòng được hiển thị thêm dưới ô chọn để dễ đọc. Mỗi phòng chỉ hiện một lần dù có nhiều order. Sau khi khách đổi phòng, danh sách dùng phòng khách đang sử dụng của booking.

Khi xác nhận order khách hoặc ghi nhận order mới, số đơn đang phục vụ tăng thêm. Khi **Đánh dấu đã phục vụ**, hủy order qua luồng hiện có hoặc booking kết thúc, khối lượng phục vụ giảm tương ứng. Hoàn tất một đơn chỉ đổi trạng thái của đơn đó. Nhân viên trở lại sẵn sàng khi số đơn đang phục vụ về 0.

Giao diện tải lại trạng thái mỗi 5 giây và ngay sau thao tác. Nếu trạng thái chưa tải được, chức năng phân công bị khóa kèm thông báo. Phản hồi tải cũ không ghi đè phản hồi mới hơn. Backend kiểm tra lại điều kiện trong ca tại thời điểm xác nhận.

## API và xử lý đồng thời

`GET /api/v1/reception/orders/serving-employees` giữ `id`, `fullName`, bổ sung:

```json
{
  "id": "employee-uuid",
  "fullName": "Tên nhân viên",
  "serviceStatus": "READY",
  "activeOrderCount": 0,
  "servingRoomCodes": []
}
```

Kết quả chỉ trong cơ sở của lễ tân, ưu tiên người sẵn sàng. `activeOrderCount` và `servingRoomCodes` được tính từ các order đang phục vụ tại cơ sở, kể cả khi danh sách order trên giao diện đang lọc theo ngày, phòng hoặc trạng thái.

Hai API `POST /api/v1/reception/orders` và `POST /api/v1/reception/orders/{orderId}/confirm` kiểm tra nhân viên đang trong ca hợp lệ tại cơ sở của booking. Có thể phân công đồng thời hai đơn khác nhau cho cùng một người. Các bước khóa booking, xử lý xác nhận theo từng order và trừ tồn kho vẫn thực hiện trong transaction.

Lặp lại order STAFF với cùng `idempotencyKey`, hoặc xác nhận lại order QR đã `ACCEPTED`, vẫn trả order cũ mà không trừ tồn kho hoặc tăng thêm số đơn.

DEF-UT-066 (FSM-058, BR-123): `PUT /api/v1/reception/orders/{orderId}/service-status` yêu cầu tài khoản lễ tân được phân công phụ trách chính order đó. Nếu tài khoản khác hoặc order chưa có người phụ trách, API trả HTTP 403 với MSG76 **“Chỉ Lễ tân được phân công phụ trách đơn này mới có thể cập nhật tiến độ phục vụ.”** trước khi gọi lệnh ghi `SERVED`. Lễ tân được giao đơn vẫn cần có ca hợp lệ theo quy tắc hiện hành.

Không thêm bảng, cột hoặc migration cho tính năng này. Truy vấn làm việc qua các tên logic `gcmb.employee`, `gcmb.fb_order`, `gcmb.booking`, `gcmb.scheduled_shift`, `gcmb.shift_assignment`; dữ liệu lưu trữ 39 bảng giữ nguyên.

## Các file chính

- Backend: `FoodOrderDtos.java`, `FoodOrderRepository.java`, `FoodOrderService.java` trong feature inventory.
- Frontend: `ServingEmployeeSelect.js` và CSS dùng chung; `ReceptionOrdersPage.js`, `IncomingRoomOrderDialog.js`, `RoomOverviewPage.js`.
- Kiểm thử trên nhánh `Cao`: `FoodOrderContractReportTest.java`, `FoodOrderPositiveReportTest.java`, `ServingEmployeeSelect.test.js`, `ReceptionOrdersPage.test.js`, `staff_availability_smoke.py`.

## Kiểm thử và môi trường

Nhánh `Cao` giữ bộ kiểm thử từ trước khi merge `main`. Các test cũ về phân công nhân viên cần được cập nhật theo API và quy tắc cho phép một nhân viên phụ trách nhiều đơn trước khi dùng để xác nhận luồng hiện hành.

```powershell
cd backend
./mvnw.cmd "-Dtest=FoodOrderContractReportTest,FoodOrderPositiveReportTest" test
cd ../frontend
npm.cmd test -- --watchAll=false --runInBand --runTestsByPath src/features/inventory/components/ServingEmployeeSelect.test.js src/features/inventory/pages/ReceptionOrdersPage.test.js
```

Kiểm tra API dùng bản sao demo **39 bảng/86 view**, database `gcmb_staff_availability_test`, PostgreSQL `55439`, backend `18059`; không sử dụng database vận hành `55459/gcmb`:

```powershell
./backend/scripts/schema39/run-staff-validation.ps1
# Ở terminal khác sau khi backend sẵn sàng:
python -B backend/scripts/schema39/staff_availability_smoke.py
```

Runner chỉ tạo database có tên cố định trên cụm lab đã xác minh, không ghi đè database có sẵn và không đọc/sửa `backend/.env`. Nó dùng seed prototype39 V83 rồi nâng V84/V85 từ `migration-wide39`, tách với nhánh `migration-store39` của project hiện tại. Không dùng runner lab để triển khai database thật.

Với bản sao của database `gcmb_store` hiện hành, chạy backend bằng `run-validation.ps1`, sau đó `python -B backend/scripts/schema39/staff_availability_smoke.py --store39`. Chế độ này yêu cầu `55459/gcmb_schema39_validation`, thư mục `GCMB_LOCAL_PGDATA` đã cấu hình, 39 bảng và 120 view. Script tạo thêm phòng thử khi bản sao thiếu phòng trống để kiểm tra phân công đồng thời giữa hai booking.

Script API tạo ca làm và dữ liệu thử trên bản sao, giữ nguyên mật khẩu và dọn phiên tạm. Phiên bản script trên `Cao` vẫn kiểm tra quy tắc cũ chỉ cho phép một đơn đang phục vụ; ca phân công đồng thời cần được cập nhật theo quy tắc hiện hành.

Ngày 02/12/2026: 6 kiểm thử Java, 6 kiểm thử giao diện và 13 kiểm tra API đã qua. API kiểm tra phân công đồng thời hai phòng, bận/sẵn sàng, quyền/cơ sở, gửi lặp và giữ đúng 39 bảng. Build frontend thành công, có cảnh báo hook sẵn có ở BookingEditDialog.js:130. Edge headless kiểm tra luồng phục vụ xong → sẵn sàng → nhận order mới → bận, desktop/mobile375/ngang812, reduced motion, cỡ chữ lớn và dark preference; ứng dụng giữ giao diện sáng theo theme hiện có.

## Dữ liệu thử tại Hoa Bằng ngày 08/12/2026

Bộ dữ liệu thử sau đây đã được xóa khỏi database local `55459/gcmb` theo yêu cầu ngày 08/12/2026:

| Phòng | Booking thử | Mã order | Món |
| --- | --- | --- | --- |
| Q03 | `BK-20261208-8E79E2B9` | `OD-91A35B92` | 1 Khoai tây chiên |
| Q02 | `BK-20261208-EC2686D7` | `OD-0EA62457` | 2 Khoai tây chiên |

Đã xóa hai order, hai booking mang tên `TEST F&B nhiều đơn` và lượt phân ca thử của **Lâm Đức Duy** trong ca 12:00–18:00. Để thử lại, tạo hai đơn mới tại **Lễ tân → Order F&B** và giao cho cùng một nhân viên trong ca. Sau khi xác nhận đơn thứ hai, trạng thái hiển thị **Đang phục vụ (2 order)**. Đánh dấu từng đơn **Đã phục vụ** để kiểm tra số đơn giảm còn 1 rồi về 0.

## Lịch sử triển khai

Project chạy trên `55459/gcmb`, dùng 39 bảng trong `gcmb_store`. Nguồn 112 bảng, mốc dữ liệu và thư mục khôi phục được ghi trong [Database39 đang dùng](Database%2039%20Tables%20Active.md). Chức năng sẵn sàng/bận đã qua 13 kiểm tra API trên bản validation theo thiết kế này ngày 02/12/2026.

Ngày 03/12/2026 đã bổ sung 16 lượt phân ca `CONFIRMED` tại **GenZ Cinema Hoa Bằng** trên database chính. Hai nhân viên mỗi ca trong ngày 03 và 04/12/2026, theo giờ Việt Nam:

| Ca | Tài khoản đã phân ca |
| --- | --- |
| 00:00–07:00 | `builanhan`, `hoangbaohuyen` |
| 07:00–12:00 | `hoangthanhthinh`, `huynhlanyen` |
| 12:00–18:00 | `huynhnhulan`, `lamducduy` |
| 18:00–00:00 | `lamthaoloan`, `nguyenminhdung` |

Mở **Lễ tân → Order & yêu cầu món** tại cơ sở Hoa Bằng trong giờ của ca để xem danh sách. Khi có booking và order phù hợp, giao order cho một người sẵn sàng rồi đánh dấu đã phục vụ để kiểm tra chuyển trạng thái. Lượt phân ca thử có lý do `TEST F&B - phan ca Hoa Bang 2026-12-03`. Đây là phân ca thực trong lịch, nên quản lý cơ sở có thể nhận biết và xử lý trước khi dùng lịch để chấm công thực tế.

Ngày 03/12/2026, hồ sơ **Nhân viên phục vụ thử** và hai lượt phân ca của hồ sơ này đã được gỡ khỏi database chính theo yêu cầu. Tài khoản `phucvu.test.hoabang` ở trạng thái `REVOKED` để giữ liên kết với hai sự kiện cập nhật trạng thái order đã ghi trong nhật ký. Hai tài khoản hiện có `builanhan` và `hoangbaohuyen` đã được cấp mật khẩu mới, đóng phiên đăng nhập cũ và kiểm tra đăng nhập thành công. Hai nhân viên vẫn sử dụng vai trò Lễ tân và lịch ca Hoa Bằng ở trên. Sau khi được giao order, đăng nhập rồi mở **Order F&B → Đang chuẩn bị → Đánh dấu đã phục vụ**.

Tại thời điểm kiểm tra ngày 02/12/2026, cấu hình project trỏ `127.0.0.1:55459/gcmb` nhưng cổng không nhận kết nối. Thư mục `.local/schema39-live/pgdata` không còn tệp dữ liệu, gồm cả `PG_VERSION` và `global/pg_control`; các thư mục sao lưu trong `.local/schema39-live` cũng không còn file dump. Không khởi tạo đè hoặc thay dữ liệu bằng bộ seed. Cần bản sao lưu mới nhất do chủ dự án xác định để khôi phục đúng dữ liệu trước khi restart/áp dụng tính năng trên database thật.

Ghi chú trên về thư mục cũ là lịch sử sự cố ngày02/12, không phải cấu hình vận hành hiện tại. Tính năng trạng thái nhân viên không cần thêm migration riêng; lần kích hoạt lại database đã chọn nhánh `store39` và giữ nguyên các thay đổi mã nguồn của tính năng.
