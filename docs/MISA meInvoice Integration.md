# Phiếu thanh toán và hóa đơn GTGT qua MISA meInvoice

Database hiện hành có 39 bảng trong `gcmb_store`, V86. Môi trường local đang chạy `MOCK`. [Cấu hình đang dùng](Database%2039%20Tables%20Active.md)

## Phạm vi đã xác nhận

Đơn vị dùng phương pháp khấu trừ, xuất hóa đơn GTGT. Giá phòng theo combo, theo giờ, phần thuê thêm, giá đồ ăn, thức uống và phụ thu dịch vụ đều đã gồm VAT. Phòng Music Box phục vụ nghe nhạc và giải trí. Bản tích hợp sandbox cần thông tin MISA và HSM đã cấp cho đơn vị.

Khi lập bill, ứng dụng thu theo giá đã niêm yết sau chiết khấu và tách phần VAT nằm trong từng dòng chịu thuế để lưu snapshot. Phiếu thanh toán in **VAT = 0 ₫ (VAT đã bao gồm trong giá dịch vụ)**. Hóa đơn GTGT sử dụng tiền hàng chưa VAT và VAT thực tế theo snapshot đã chốt. [Giá tính VAT khi giá thanh toán đã gồm thuế](https://datafiles.chinhphu.vn/cpp/files/vbpq/2026/11/67-vbhn-btc.signed.pdf#page=14)

## Chính sách cho năm 2026

Đây là cách triển khai dựa trên thông tin hoạt động mà chủ dự án xác nhận. Việc phân loại từng mặt hàng vẫn cần dữ liệu thực tế, không thể suy ra chỉ từ tên món.

| Loại dòng | Phân loại trong ứng dụng | Xử lý |
| --- | --- | --- |
| Phòng giải trí không karaoke, thuộc nhóm 10% được giảm | Tự gán `ROOM_ENTERTAINMENT` | VAT 8% |
| F&B thông thường thuộc nhóm 10% đủ điều kiện giảm | `FNB_STANDARD` | VAT 8% |
| F&B thuộc nhóm 10% nhưng không được giảm, như bia/rượu hoặc nước giải khát theo TCVN có đường trên 5g/100ml | `FNB_EXCLUDED` | VAT 10% |
| Phụ thu gắn với dịch vụ giải trí thuộc diện giảm | `FEE_SERVICE` | VAT 8% |
| Khoản bồi thường thực sự bằng tiền, không phải tiền bán hàng/cung cấp dịch vụ | `FEE_COMPENSATION` | Thu bằng chứng từ riêng, loại khỏi hóa đơn GTGT |

Chính sách giảm 2% được đối chiếu theo [Nghị định 174/2025/NĐ-CP](https://datafiles.chinhphu.vn/cpp/files/vbpq/2025/7/174nd.signed.pdf), áp dụng đến 31/12/2026. Karaoke thuộc nhóm loại trừ; cấu hình phòng 8% dựa trên xác nhận **không karaoke** của người dùng.

Theo [hướng dẫn Bộ Tài chính về nước giải khát có đường](https://portal.mof.gov.vn/hoidapcstc/home/cthoidap/156795), nước giải khát thuộc tiêu chuẩn và ngưỡng đường nêu trên không được giảm 2% VAT trong năm 2026. Không mặc định toàn bộ đồ uống là 8%, và không tự phân loại bằng từ khóa sản phẩm.

Khoản bồi thường không liên quan bán hàng/cung cấp dịch vụ được xử lý theo nguyên tắc tại Điều 14 Nghị định 181/2025/NĐ-CP và [hướng dẫn Bộ Tài chính](https://portal.mof.gov.vn/hoidapcstc/home/cthoidap/166459). Nếu khoản thu thực chất là phí dịch vụ thì phải chọn loại dịch vụ phù hợp, không dùng lựa chọn bồi thường.

Giao diện yêu cầu lễ tân chọn phân loại F&B/phụ thu trước thanh toán; mặt hàng chưa xác định phải đối chiếu với kế toán. Chưa xây dựng danh mục thuế theo mã hàng, các nhóm thuế đặc thù 5%, 0%, KCT hoặc hoạt động karaoke. Không dùng hai lựa chọn F&B hiện tại cho những mặt hàng thuộc nhóm đó. Backend chặn lập bill mới ngoài năm 2026 cho đến khi đội phát triển cập nhật chính sách; không tự kéo dài mức 8% sang 2027.

## Luồng sử dụng

1. Lễ tân mở checkout, kiểm tra phòng và order đã phục vụ.
2. Phân loại F&B và phụ thu để lưu thuế suất dùng khi xuất hóa đơn GTGT. Màn thanh toán hiển thị VAT cộng thêm 0 ₫ và tính số phải thu theo giá đã gồm VAT. Nhập chiết khấu nếu có.
3. Nhấn **Tiếp tục thanh toán**. Server kiểm tra lại trong transaction, lưu snapshot, áp dụng cọc và làm tròn phần còn thu theo quy tắc checkout.
4. Sau khi tất toán, lễ tân tạo yêu cầu với tên người mua hoặc đơn vị, mã số thuế hoặc số định danh cá nhân, địa chỉ và email nhận hóa đơn. Form gợi ý tên người đặt dịch vụ. Kế toán có thể sửa thông tin người mua trước phát hành. [Nội dung hóa đơn](https://vanban.chinhphu.vn/?docid=213179&lang=vi&pageid=27160) · [Đăng ký thuế](https://vanban.chinhphu.vn/?classid=1&docid=212208&pageid=27160)
5. Kế toán mở **Hóa đơn thuế**, chọn mẫu GTGT theo ký hiệu đã đăng ký trên MISA và chọn ngày. Dùng **Xem trước hóa đơn** để đối chiếu người đặt, người mua, mã phòng, ngày đến, ngày đi, tiền hàng và VAT từng dòng. Dùng **Lấy PDF mẫu từ MISA Sandbox** để đối chiếu bố cục với mẫu tham chiếu trước khi xác nhận phát hành. Liên kết xem mẫu có hiệu lực 30 giây. [API xem mẫu MISA](https://doc.meinvoice.vn/itg/Doc/ViewInvoiceUnPublish.html)
6. Sau **Tạo bản mô phỏng** ở local, dùng **Xem hóa đơn mẫu GCMB** để mở bản HTML từ dữ liệu đã chốt. Có thể in hoặc lưu PDF qua trình duyệt. Bản mẫu có nhãn mô phỏng và mở được lại sau khi tải trang. Với hóa đơn đã phát hành qua MISA, dùng liên kết PDF của MISA.
7. Khi MISA xác nhận phát hành, kế toán kiểm tra email từ yêu cầu của khách rồi bấm **Gửi email thử qua MISA** trong sandbox hoặc **Gửi hóa đơn qua email** trong production. MISA gửi bản theo đúng ký hiệu đã phát hành. Nếu đang xử lý, dùng **Tra cứu trạng thái gửi email**. Với hóa đơn mẫu local và SMTP đã bật, dùng **Gửi email hóa đơn mẫu**.

Bill lịch sử không có snapshot VAT giữ nguyên số tiền, thanh toán và tiền cọc. Luồng meInvoice mới chặn những bill này để kế toán xử lý riêng, không tự cộng thuế hồi tố.

## Cấu hình backend

Các khóa nằm trong `backend/.env` hoặc biến môi trường; không đặt token ở frontend, log hay Git.

```dotenv
CHECKOUT_VAT_ENABLED=true
MEINVOICE_ENABLED=true
MEINVOICE_MODE=MOCK
MEINVOICE_ENVIRONMENT=sandbox
MEINVOICE_SAMPLE_EMAIL_ENABLED=false
MEINVOICE_ACCESS_TOKEN=
MEINVOICE_SELLER_TAX_CODE=
MEINVOICE_SELLER_NAME=
MEINVOICE_SELLER_ADDRESS=
MEINVOICE_TEMPLATE_SERIES=
MEINVOICE_PRICING_CONFIRMED=true
```

`CHECKOUT_VAT_ENABLED` bật tính VAT và lưu snapshot độc lập với tích hợp MISA. Cấu hình local của dự án bật để áp dụng chính sách đã xác nhận; môi trường mới dùng giá trị mặc định trong tệp ví dụ.

`MOCK` tạo hóa đơn mẫu GCMB với số `MOCK-`, trạng thái phát hành `SIMULATED` và yêu cầu nghiệp vụ `PREPARING`. Có thể in mẫu HTML hoặc lưu PDF từ trình duyệt. Khi `MEINVOICE_SAMPLE_EMAIL_ENABLED=true` và SMTP được cấu hình, nút **Gửi email hóa đơn mẫu** chuyển thư thật qua máy chủ SMTP, có tệp `hoa-don-mau-gcmb.html` đính kèm và nhãn mô phỏng trong cả tiêu đề, nội dung thư và hóa đơn. SMTP dùng các biến `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_FROM`, `SMTP_AUTH` và `SMTP_STARTTLS` đang dùng cho gửi email của dự án. Xác nhận gửi là thao tác riêng của kế toán.

Kết quả gửi bản mẫu nằm trong `request.eInvoice.sampleDelivery`. Trạng thái `SMTP_ACCEPTED` nghĩa là máy chủ SMTP đã chấp nhận thư. Kết quả trong hộp thư đến phụ thuộc hệ thống mail người nhận. Phiên đã chấp nhận hoặc chưa rõ kết quả được giữ lại để tránh gửi trùng. Mẫu gửi qua SMTP giữ trạng thái nghiệp vụ `PREPARING`; hóa đơn GTGT chính thức được phát hành và gửi qua MISA production. [Quy trình phát hành và gửi qua MISA](https://doc.meinvoice.vn/itg/intro.html)

`REAL` với `MEINVOICE_ENVIRONMENT=sandbox` dùng HSM `SignType=2` trên `https://testapi.meinvoice.vn/api/integration/invoice`; cấu hình production dùng `https://api.meinvoice.vn/api/integration/invoice`. Cần bearer token, thông tin người bán, ký hiệu/mẫu đã đăng ký, quyền ký số và `MEINVOICE_PRICING_CONFIRMED=true`. Dùng địa chỉ email kiểm thử khi chạy sandbox. Thử nghiệm local trong dự án dùng `MOCK` và hợp đồng HTTP mô phỏng. [Bắt đầu tích hợp MISA](https://doc.meinvoice.vn/itg/intro.html)

Để sử dụng bố cục tham chiếu, chọn mẫu GTGT trên tài khoản MISA có trường **Phòng số**, **Ngày đến**, **Ngày đi** và cột **Đơn vị tính**. Dùng mẫu hỗ trợ nhiều thuế suất nếu bill có nhiều mức thuế. Đặt `MEINVOICE_TEMPLATE_SERIES` bằng ký hiệu được cấp cho mẫu đó trong môi trường tương ứng. Khi có cấu hình, hệ thống chỉ cho chọn và phát hành theo ký hiệu này. Khi để trống và tài khoản có nhiều mẫu, kế toán chọn mẫu trước khi xem trước. MISA dựng PDF, mã tra cứu và chữ ký số từ mẫu đã đăng ký. [Danh sách mẫu MISA](https://doc.meinvoice.vn/itg/Doc/GetTemplate.html) · [Các trường dữ liệu](https://doc.meinvoice.vn/itg/Doc/Info/InvoiceData.html)

`IsSendEmail=false` khi phát hành vì gửi khách là bước xác nhận độc lập. Gửi email qua `/sendemail`, tra cứu qua API trạng thái. MISA báo đang gửi hoặc đã nhận yêu cầu thì ứng dụng ghi `QUEUED`; khi xác nhận gửi thành công mới ghi `SENT`. Chỉ lượt gửi production thành công cập nhật nghiệp vụ thành `DELIVERED`. Kết quả chưa rõ yêu cầu tra cứu trước khi gửi lại. Cấu hình tương ứng một pháp nhân; cơ sở có MST riêng cần cấu hình tenant riêng trước khi sử dụng. [API gửi email của MISA](https://doc.meinvoice.vn/itg/Doc/SendEmail.html)

## Số tiền và dữ liệu

- `bill.net_amount = gross_amount - discount_amount` là tổng thu sau giảm theo bảng giá đã gồm VAT, trước cọc và làm tròn. `bill.vat_amount = 0` ở bill mới. Trường API `preTaxAmount` vẫn trả `bill.net_amount` để tương thích. Báo cáo cần tiền trước thuế đọc `base` theo dòng trong snapshot GTGT.
- Từng dòng chịu thuế của `bill.vat_snapshot` lưu `priceBasis=INCLUSIVE`, giá đã gồm VAT, chiết khấu, tiền hàng chưa thuế, VAT và tổng dòng. Trường `priceBasis` cấp snapshot vẫn là `EXCLUSIVE` theo ràng buộc V85/V86. Chiết khấu phân bổ theo giá trị từng dòng bằng phần dư lớn nhất. Tiền hàng chưa VAT bằng giá sau giảm chia `1 + thuế suất`, làm tròn VND theo HALF_UP. Phần chênh là VAT. `embeddedVatAmount` và `totalVatAmount` đều bằng tổng VAT đã nằm trong giá.
- Tiền cọc trừ sau VAT; khoản làm tròn nghìn chỉ điều chỉnh quyết toán sau cọc. Khoản làm tròn không thêm vào hóa đơn GTGT.
- Hóa đơn meInvoice lấy tiền hàng sau chiết khấu + VAT từ snapshot. Không trừ cọc lần nữa. Khoản bồi thường bằng tiền được loại khỏi hóa đơn và thể hiện là khoản thu riêng.
- Ví dụ phòng giá 108.000 ₫ và món giá 54.000 ₫ đều đã gồm VAT 8%. Phiếu thanh toán ghi đúng hai giá niêm yết, VAT 0 ₫ và tổng 162.000 ₫. Hóa đơn GTGT thể hiện tiền hàng 150.000 ₫ và VAT 12.000 ₫. Cọc 50.000 ₫ làm số còn thu còn 112.000 ₫.
- Tích hợp meInvoice không sửa bill/payment/deposit/bút toán; phần checkout mới là nơi ghi VAT trước thu tiền.
- Snapshot VAT bất biến sau khi lập bill. Bill đã chốt theo chính sách cũ tiếp tục in và phát hành theo số tiền đã thu. Bill lịch sử thiếu snapshot vẫn cần kế toán xử lý riêng.

## API

| API | Chức năng |
| --- | --- |
| `GET /api/v1/reception/bookings/{id}/checkout` | Báo giá gốc, khóa thời điểm/HMAC, `vatRequired`, `vatPolicy`, `lines[].taxKey` |
| `POST .../{id}/checkout/vat-quote` | Tính VAT trên giá/chiết khấu/phụ thu; chỉ đọc |
| `POST .../{id}/checkout` | Chốt lại VAT, bill và cọc trong transaction |
| `GET /api/v1/accounting/tax-invoices/meinvoice/config` | Chế độ/sẵn sàng, không trả token |
| `GET /api/v1/accounting/tax-invoices/{bookingId}/meinvoice/templates` | Ký hiệu/mẫu |
| `POST .../{bookingId}/meinvoice/preview` | Payload từ bill tất toán và hash nội dung |
| `POST .../{bookingId}/meinvoice/template-preview` | Kế toán lấy PDF trước phát hành ở MISA Sandbox, dùng `version`, `series`, `invoiceDate`, `previewHash` từ lần xem trước. Trả `url`, `expiresInSeconds` |
| `POST .../{bookingId}/meinvoice/issue` | Xác nhận phát hành/mô phỏng |
| `POST .../{bookingId}/meinvoice/sync` | Tra trạng thái theo RefID |
| `POST .../{bookingId}/meinvoice/view` | PDF có hạn; kế toán và lễ tân được xem |
| `GET .../{bookingId}/meinvoice/sample` | HTML của hóa đơn đã mô phỏng, có kiểm tra quyền kế toán hoặc lễ tân cùng cơ sở |
| `PUT /api/v1/accounting/tax-invoices/{bookingId}/buyer` | Sửa thông tin người mua trước phát hành, kiểm tra `version` |
| `POST .../{bookingId}/meinvoice/send-email` | Gửi hoặc mô phỏng gửi sau phát hành, body `version`, `recipientName`, `recipientEmail`, `confirmed` |
| `POST .../{bookingId}/meinvoice/sample-email` | Gửi bản mẫu đã lưu thật qua SMTP, dùng cùng bốn trường xác nhận. Kết quả ở `request.eInvoice.sampleDelivery` |
| `POST .../{bookingId}/meinvoice/sync-email` | Tra kết quả gửi đang xử lý; đọc trạng thái trong `request.eInvoice.delivery` |

Body VAT quote gồm `quotedAt`, `quoteToken`, `discountPercent`, `vatProfiles` ánh xạ `taxKey → FNB_STANDARD/FNB_EXCLUDED/FEE_SERVICE/FEE_COMPENSATION`, và `surcharges: [{reason,amount,taxProfile}]`. Body chốt bill thêm xác nhận kiểm tra phòng/quá giờ/order và `payableAmount`. Báo giá có hiệu lực tối đa5 phút; khi hết hạn dùng **Cập nhật tiền phòng**.

Body xem trước meInvoice:

```json
{
  "version": 0,
  "series": "MOCK-2026",
  "invoiceDate": "2026-12-02"
}
```

Không gửi `vatRates`; nếu gửi lựa chọn thuế sau thu tiền backend từ chối. Phát hành thêm `confirmed: true` và `previewHash`.

Backend kiểm tra quyền/cơ sở, bill tất toán, optimistic version, hash và ghi claim trong transaction. Gọi mạng ngoài transaction. `RefID` cố định theo booking; gửi trùng không phát hành lại. `SENDING`/`UNKNOWN` chặn gửi mới, yêu cầu tra trạng thái. Không tự retry POST khi timeout/lỗi máy chủ. Kết quả vẫn được lưu theo claim đã cấp quyền nếu tài khoản/cơ sở bị tạm ngừng trong lúc nhà cung cấp xử lý.

HSM trả số/mã tra cứu trước khi xác minh cơ quan thuế: lưu `PUBLISHED`. Chỉ chuyển trạng thái nhà cung cấp sang `ISSUED` khi API xác nhận phát hành/cấp mã và hóa đơn còn hiệu lực. Yêu cầu nghiệp vụ chỉ chuyển sang `ISSUED` với production. Liên kết PDF có thời hạn được lấy mới từ MISA mỗi lần.

Client MISA đổi tên mảng chi tiết nghiệp vụ `InvoiceDetail` thành `OriginalInvoiceDetail` khi gửi phát hành hoặc lấy PDF mẫu. Dữ liệu đang dùng trong frontend, snapshot đã lưu và hash xem trước vẫn dùng `InvoiceDetail`.

Payload mẫu GTGT có `RoomNo` từ mã phòng cuối, `CheckIn` và `CheckOut` từ ngày giờ nhận phòng/chốt bill theo múi giờ cơ sở, cùng `UnitName` theo dòng hàng hoặc dịch vụ. Bản mô phỏng GCMB cũng hiển thị các trường này.

## Migration schema39

| Migration | Dữ liệu vật lý mới | View tương thích |
| --- | --- | --- |
| V85 (`migration-store39`) | `gcmb_store.booking.tax_invoice_request__einvoice` JSONB | `tax_invoice_request.einvoice` |
| V86 (`migration-store39`) | `gcmb_store.booking.bill__vat_amount`, `bill__vat_snapshot` | `bill.vat_amount`, `bill.vat_snapshot` |

V86 cập nhật `v_bill_balance` để số còn phải thu gồm VAT, giữ nguyên các cột cũ của view. Cột mới nullable, không sửa dữ liệu bill cũ. Tổng hiện tại là **39 bảng vật lý,120 view** (112 tương thích +8 báo cáo).

Nhánh cũ34+5 giữ nguyên V84/V85 trong `migration-wide39`, với các cột `booking_records.t9_einvoice`, `t4_vat_amount`, `t4_vat_snapshot`; nhánh đó cũng hỗ trợ112 bảng native. Chọn đúng một nhánh Flyway lưu trữ, không chạy cả `store39` và `wide39`. Không sửa checksum migration đã áp dụng hoặc chạy lại công cụ gộp trên database đang vận hành.

## Kiểm thử

```powershell
cd backend
./mvnw.cmd "-Dtest=CheckoutVatPolicyTest,MeInvoicePayloadTest,MeInvoiceClientTest,MeInvoiceServiceTest,CheckoutServiceDiscountTest" test
cd ../frontend
npm.cmd test -- --watchAll=false --runInBand --runTestsByPath src/features/booking/components/MeInvoicePanel.test.js src/features/booking/pages/CheckoutPage.test.js
```

`run-validation.ps1` cưỡng bức MOCK, bật VAT, xóa token MISA trong tiến trình, dùng `gcmb_schema39_validation`, cổng18059. Khi sẵn sàng:

```powershell
python -B backend/scripts/schema39/meinvoice_smoke.py
```

Kiểm thử gửi thư trong môi trường validation dùng máy thu SMTP nội bộ tại `127.0.0.1:18025`. Chạy `run-validation.ps1 -SampleEmailSmtpTest`, sau đó `python -B backend/scripts/schema39/meinvoice_smoke.py --sample-email`. Máy chủ thử chỉ dùng địa chỉ `example.invalid`; cấu hình Gmail của ứng dụng chính không được dùng trong phép thử này.

Script không chấp nhận database thật; dùng phiên tạm không đổi mật khẩu, tạo booking/bill thử trên bản sao. Hai dòng F&B đã phục vụ được seed làm fixture để kiểm thử checkout/hóa đơn, không phải kiểm thử hoàn kho/phục vụ món. Ca kiểm tra gồm VAT8/10, chiết khấu, chứng từ thu riêng, tiền cọc/hoàn cọc sau VAT, bất biến snapshot, không phát hành trùng và quyền truy cập. Báo cáo `.local/schema39-live/meinvoice-api-verification.json`.

Ngày 02/12/2026: Java 36/36, API giả lập 29/29, giao diện React 10/10. Build thành công với cảnh báo có sẵn ở BookingEditDialog.js:130. Kiểm tra Edge desktop/mobile/ngang, phóng chữ 200%, reduced-motion không phát hiện lỗi runtime hoặc tràn trang trong panel. Checkout được kiểm tra bố cục riêng với fixture giao diện; luồng ghi thanh toán được kiểm tra bằng API trên bản sao. Kết quả này không xác nhận tài khoản hay API MISA thật.

Ngày 03/12/2026: Java 49/49, React 12/12 và 38/38 kiểm tra API trên `gcmb_schema39_validation`. Các ca xác minh tiền phòng đã gồm VAT, đối soát phiếu in, dữ liệu người mua, phân quyền, xác nhận gửi, gửi lặp và trạng thái `SIMULATED`. Các test HTTP giả kiểm tra hợp đồng endpoint gửi email. Xác nhận sandbox thực tế cần token và cấu hình HSM MISA của đơn vị.

Bổ sung xem hóa đơn mẫu ngày 03/12/2026: Java 43/43, React 13/13 và API 42/42 trên bản `gcmb_schema39_validation`. Đã xác minh hai vai trò được mở mẫu đã lưu, tài khoản ngoài phạm vi bị từ chối, mẫu vẫn giữ nguyên sau mô phỏng gửi, và hồ sơ xem trước được gửi đúng định dạng qua HTTP giả lập. Bản local đang dùng MOCK; việc lấy PDF và gửi thử trực tiếp từ MISA cần thông tin sandbox của đơn vị.

Bổ sung gửi email mẫu qua SMTP ngày 03/12/2026: Java 42/42, React 14/14, API 44/44 trên `gcmb_schema39_validation`. Máy thu SMTP nội bộ nhận đúng một email có tệp HTML mẫu khi gọi lại cùng yêu cầu. Cấu hình Gmail SMTP của ứng dụng chính đã qua xác thực TLS và kiểm tra kết nối. Ứng dụng chính bật gửi mẫu qua SMTP; việc gửi cho một địa chỉ thực tế bắt đầu sau thao tác xác nhận của kế toán.

Ngày 04/12/2026: Java 63/63, React 14/14 và API mô phỏng 44/44 trên `gcmb_schema39_validation`. Đã đối chiếu tiền thu gồm VAT từ giá niêm yết, chiết khấu, tiền cọc, phiếu in và các trường bổ sung cho mẫu MISA. Việc xem đúng bố cục PDF và gửi email trên sandbox cần token, HSM và ký hiệu mẫu đã đăng ký trên tài khoản MISA.

Project gốc đã áp dụng V85 và bật VAT, giữ meInvoice ở MOCK. Bản sao lưu trước cập nhật nằm trong `.local/schema39-live/before-checkout-vat-20261202-191043/`; báo cáo `.local/schema39-live/checkout-vat-deployment.json` xác nhận toàn bộ dữ liệu cũ của 112 quan hệ nghiệp vụ và 8 view báo cáo khớp trước/sau, vẫn 39 bảng vật lý và 86 view. Tệp dump và bản chụp cấu hình là dữ liệu riêng, không đưa lên Git.

## Tài liệu MISA

- [Integration API](https://doc.meinvoice.vn/itg/intro.html)
- [HSM SignType2](https://doc.meinvoice.vn/itg/Doc/publish/SignType2.html)
- [Dữ liệu hóa đơn](https://doc.meinvoice.vn/itg/Doc/Info/InvoiceData.html)
- [Kết quả phát hành](https://doc.meinvoice.vn/itg/Doc/Info/PublishInvoiceResult.html)
- [Tra trạng thái](https://doc.meinvoice.vn/itg/Doc/GetStatusInvoice.html)
- [Liên kết PDF](https://doc.meinvoice.vn/itg/Doc/ViewInvoicePublish.html)
- [Liên kết PDF trước phát hành](https://doc.meinvoice.vn/itg/Doc/ViewInvoiceUnPublish.html)
- [Gửi hóa đơn qua email](https://doc.meinvoice.vn/itg/Doc/SendEmail.html)
