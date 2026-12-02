# Trạng thái nhân viên phục vụ order

## Cách sử dụng

Trong **Lễ tân → Order & yêu cầu món**, khối **Nhân viên phục vụ trong ca** hiển thị từng người và trạng thái:

- **Sẵn sàng (READY):** nhân viên đủ điều kiện trong ca, không có order `ACCEPTED` thuộc booking `IN_HOUSE` được giao cho mình.
- **Đang phục vụ (BUSY):** còn ít nhất một order như trên. Hiển thị số order đang xử lý.
- Người không trong ca hoặc không đủ điều kiện không nằm trong danh sách phân công; không hiểu là sẵn sàng.

Trạng thái được tính từ ca làm và order, không nhập tay và không phải trạng thái hồ sơ nhân sự `ACTIVE/INACTIVE`. Giữ quy tắc BR-123: người được phân công là lễ tân có tài khoản/hồ sơ hoạt động, phân công cơ sở còn hiệu lực và có lượt phân ca `CONFIRMED` trong ca `OPEN` đang diễn ra tại cơ sở của booking.

Trạng thái cũng xuất hiện ở lựa chọn nhân viên trong cửa sổ nhận order QR tại **Tổng quan phòng**, cửa sổ gọi món tại phòng và cửa sổ **Ghi nhận order**. Nhân viên bận vẫn được hiển thị để lễ tân biết, nhưng không thể chọn để giao order mới. Nếu mọi người đều bận, để yêu cầu chờ, tiếp tục phân công khi có người sẵn sàng; không tự từ chối hoặc tự giao order.

Khi xác nhận order khách hoặc ghi nhận order mới, nhân viên chuyển sang bận. Khi **Đánh dấu đã phục vụ**, hủy order qua luồng hiện có hoặc booking kết thúc, khối lượng phục vụ giảm tương ứng. Nhân viên chỉ trở lại sẵn sàng khi không còn order đang xử lý. Các order cũ đã giao nhiều đơn cho một người vẫn được giữ nguyên; không sửa hay xóa lịch sử để áp quy tắc mới.

Giao diện tải lại trạng thái mỗi 5 giây và ngay sau thao tác. Nếu trạng thái chưa tải được, chức năng phân công bị khóa kèm thông báo. Phản hồi tải cũ không ghi đè phản hồi mới hơn. Backend luôn kiểm tra lại lúc xác nhận, nên trạng thái trên máy khác có thể cập nhật sau tối đa một lượt polling nhưng không cho giao trùng.

## API và xử lý đồng thời

`GET /api/v1/reception/orders/serving-employees` giữ `id`, `fullName`, bổ sung:

```json
{
  "id": "employee-uuid",
  "fullName": "Tên nhân viên",
  "serviceStatus": "READY",
  "activeOrderCount": 0
}
```

Kết quả chỉ trong cơ sở của lễ tân, ưu tiên người sẵn sàng. `activeOrderCount` không phụ thuộc bộ lọc ngày/phòng/trạng thái của danh sách order trên giao diện.

Hai API `POST /api/v1/reception/orders` và `POST /api/v1/reception/orders/{orderId}/confirm` kiểm tra ca và khóa dòng `employee` trong transaction trước khi đọc lại số order. Hai yêu cầu ở hai phòng khác nhau cùng chọn một người chỉ có tối đa một yêu cầu nhận phân công; yêu cầu còn lại trả **409** và yêu cầu chọn nhân viên sẵn sàng. Khóa và đọc số order là hai statement riêng để thấy kết quả transaction vừa commit ở PostgreSQL READ COMMITTED.

Lặp lại order STAFF với cùng `idempotencyKey`, hoặc xác nhận lại order QR đã `ACCEPTED`, vẫn trả order cũ. Không áp kiểm tra bận lần nữa vào những lần gửi lặp này; không trừ tồn kho hoặc phân công thêm.

Không thêm bảng, cột hoặc migration cho tính năng này. Truy vấn làm việc qua các tên logic `gcmb.employee`, `gcmb.fb_order`, `gcmb.booking`, `gcmb.scheduled_shift`, `gcmb.shift_assignment`; dữ liệu lưu trữ 39 bảng giữ nguyên.

## Các file chính

- Backend: `FoodOrderDtos.java`, `FoodOrderRepository.java`, `FoodOrderService.java` trong feature inventory.
- Frontend: `ServingEmployeeSelect.js` và CSS dùng chung; `ReceptionOrdersPage.js`, `IncomingRoomOrderDialog.js`, `RoomOverviewPage.js`.
- Kiểm thử: `FoodOrderServiceAvailabilityTest.java`, `ServingEmployeeSelect.test.js`, `ReceptionOrdersPage.test.js`, `staff_availability_smoke.py`.

## Kiểm thử và môi trường

```powershell
cd backend
./mvnw.cmd "-Dtest=FoodOrderServiceAvailabilityTest" test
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

Script API tạo ca làm hiện tại và dữ liệu order thử, giữ nguyên mật khẩu, dọn phiên tạm. Không gọi ngân hàng, MISA hoặc gửi thư. Chạy lại trên bản sao mới hoặc giải quyết các order thử còn bận trước khi chạy lại; script không tự xóa giao dịch để làm sạch dữ liệu.

Ngày 02/12/2026: 6 kiểm thử Java, 6 kiểm thử giao diện và 13 kiểm tra API đã qua. API kiểm tra phân công đồng thời hai phòng, bận/sẵn sàng, quyền/cơ sở, gửi lặp và giữ đúng 39 bảng. Build frontend thành công, có cảnh báo hook sẵn có ở BookingEditDialog.js:130. Edge headless kiểm tra luồng phục vụ xong → sẵn sàng → nhận order mới → bận, desktop/mobile375/ngang812, reduced motion, cỡ chữ lớn và dark preference; ứng dụng giữ giao diện sáng theo theme hiện có.

## Tình trạng chạy trên database thật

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
