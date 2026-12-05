# Phiếu thanh toán và hóa đơn GTGT qua Mắt Bão Sandbox

Database hiện hành có 39 bảng trong `gcmb_store`, V86. Cấu hình local dùng `REAL` + `sandbox`, nhà cung cấp `MATBAO_SANDBOX`. [Cấu hình đang dùng](Database%2039%20Tables%20Active.md)

## Luồng hiện hành từ ngày 05/12/2026

Lễ tân nhập yêu cầu hóa đơn trên booking đã tất toán. Kế toán vào **Hóa đơn thuế**, đối chiếu người mua, email và số tiền, chọn ký hiệu GTGT rồi xác nhận **Phát hành qua Mắt Bão Sandbox**. Backend lấy token và gọi API nhà cung cấp để tạo kèm phát hành, chuyển email người nhận trong `NMua_DCTDTu`. PDF lấy trực tiếp từ Mắt Bão. Việc gửi thư và kết quả cấp mã phụ thuộc tài khoản Sandbox Mắt Bão. Chỉ ghi nhận giao thư khi có bằng chứng từ nhà cung cấp hoặc hộp thư nhận.

Màn hình và API công khai đã gỡ thao tác tạo/gửi mẫu MISA, gửi mẫu SMTP và xem HTML mô phỏng. Các bản `MOCK` cũ được hiển thị là yêu cầu chờ phát hành qua Mắt Bão. Khi phát hành, kết quả mẫu trước đó nằm trong `einvoice.previousSimulation` và lịch sử audit. Kế toán có thể sửa thông tin người mua của yêu cầu mô phỏng cũ trước khi gửi nhà cung cấp. Không cần migration hoặc xóa dữ liệu yêu cầu.

`npm start` sử dụng Mắt Bão Sandbox ở cổng 3000/8080. Bản validation tiếp tục dùng 30059/18059. `MATBAO_SANDBOX_BOOKING_ID` là bộ lọc tùy chọn, để trống cho phép thử nhiều booking. `MATBAO_SANDBOX_RECIPIENT` vẫn giới hạn đúng hộp thư nhóm đã xác nhận. Tài khoản demo dùng tên, địa chỉ và mô tả hàng giả khi truyền sang nhà cung cấp. Tên tệp tài liệu và một số tên lớp/đường dẫn `meinvoice` được giữ để tương thích liên kết cũ.

## Phạm vi đã xác nhận

Đơn vị dùng phương pháp khấu trừ, xuất hóa đơn GTGT. Giá phòng theo combo, theo giờ, phần thuê thêm, giá đồ ăn, thức uống và phụ thu dịch vụ đều đã gồm VAT. Phòng Music Box phục vụ nghe nhạc và giải trí. Bản tích hợp hiện dùng tài khoản Proxy demo Mắt Bão; tài khoản thử không yêu cầu thông tin người bán của doanh nghiệp GCMB.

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
5. Kế toán mở **Hóa đơn thuế**, kiểm tra người mua và hộp thư nhóm đã được xác nhận, chọn ký hiệu GTGT do Mắt Bão trả về và ngày hóa đơn. Dùng **Xem trước hóa đơn** để đối chiếu số tiền và VAT.
6. Đánh dấu xác nhận rồi bấm **Phát hành qua Mắt Bão Sandbox**. GCMB gọi API tạo kèm phát hành của Mắt Bão, truyền email nhận cùng dữ liệu kiểm thử. Không gửi hóa đơn bằng SMTP của GCMB.
7. Dùng **Tra cứu trạng thái Mắt Bão** và **Lấy PDF từ Mắt Bão**. Có số hóa đơn chưa đồng nghĩa đã cấp mã hoặc gửi email. Xác minh thư trong hộp nhận; hiện tài liệu Proxy demo không có API riêng để gửi lại hoặc tra kết quả gửi thư.

Bill lịch sử không có snapshot VAT giữ nguyên số tiền, thanh toán và tiền cọc. Luồng meInvoice mới chặn những bill này để kế toán xử lý riêng, không tự cộng thuế hồi tố.

## Cấu hình backend

Các khóa nằm trong `backend/.env` hoặc biến môi trường; không đặt thông tin xác thực ở frontend, log hay Git.

```dotenv
CHECKOUT_VAT_ENABLED=true
MEINVOICE_ENABLED=true
MEINVOICE_MODE=REAL
MEINVOICE_ENVIRONMENT=sandbox
MEINVOICE_PROVIDER=MATBAO_SANDBOX
MEINVOICE_SAMPLE_EMAIL_ENABLED=false
MEINVOICE_PRICING_CONFIRMED=true
MEINVOICE_TEMPLATE_SERIES=C26TAT
MATBAO_SANDBOX_TAX_CODE=
MATBAO_SANDBOX_USERNAME=
MATBAO_SANDBOX_PASSWORD=
MATBAO_SANDBOX_RECIPIENT=
MATBAO_SANDBOX_TEMPLATE_SERIES=C26TAT
MATBAO_SANDBOX_BOOKING_ID=
```

Dùng thông tin tài khoản thử do nhà cung cấp công bố/cấp quyền. `REAL` nghĩa là gọi mạng tới nhà cung cấp thật; `sandbox` vẫn là môi trường thử nghiệm. `MATBAO_SANDBOX_RECIPIENT` giới hạn hộp nhận thử được đồng ý; backend từ chối email khác. `MATBAO_SANDBOX_BOOKING_ID` tùy chọn, để trống không giới hạn một booking. Khởi động lại ứng dụng khi đổi biến môi trường.

API công khai không còn cho phát hành MOCK, lấy mẫu MISA hoặc gửi mẫu SMTP. Các lớp và trường meInvoice cũ còn trong mã để đọc dữ liệu đã lưu, nhưng màn hình hiện hành chỉ cho phát hành Mắt Bão Sandbox.

## API thử trực tiếp của Mắt Bão

GCMB hỗ trợ thêm `MEINVOICE_PROVIDER=MATBAO_SANDBOX` với `REAL` + `sandbox`. Spring đăng nhập vào API Proxy demo Mắt Bão tại `https://demo-api-hddt.matbao.in:11443`, lấy token, xem mẫu GTGT và gọi tạo kèm phát hành. Mắt Bão dựng PDF. Ứng dụng tải PDF qua API nhà cung cấp rồi trả cho lễ tân hoặc kế toán có quyền xem booking. [Tài liệu và Postman collection chính thức của Mắt Bão](https://matbao.in/thong-tin-api)

Thêm `MATBAO_SANDBOX_TAX_CODE`, `MATBAO_SANDBOX_USERNAME` và `MATBAO_SANDBOX_PASSWORD` của tài khoản demo vào `backend/.env`. Đặt `MATBAO_SANDBOX_RECIPIENT` bằng hộp thư thử mà bạn kiểm soát, `MATBAO_SANDBOX_BOOKING_ID` tùy chọn bằng UUID của booking giả đã tất toán và `MATBAO_SANDBOX_TEMPLATE_SERIES` bằng ký hiệu mẫu GTGT demo đang dùng, chẳng hạn `C26TAT` cho thử nghiệm năm 2026. Không đưa khóa vào Git hoặc frontend.

```powershell
powershell.exe -NoProfile -File .\backend\scripts\schema39\run-validation.ps1 -MatBaoSandbox
```

Launcher dùng bản `gcmb_schema39_validation` trên cổng PostgreSQL 55459 và chạy backend validation ở cổng 18059. Bản chính cũng dùng Mắt Bão qua cấu hình `.env`. Để mở giao diện demo, dùng frontend cổng 30059 theo hướng dẫn kiểm thử bên dưới. Lễ tân nhập email thử đã cấu hình cho yêu cầu. Kế toán xem trước, xác nhận **Phát hành thử qua Mắt Bão** và lấy **PDF từ Mắt Bão Sandbox**. API chuyển email trong `NMua_DCTDTu` cùng số tiền/VAT đã chốt và thông tin người mua giả. Nhà cung cấp quản lý việc gửi thư. Bộ tài liệu Sandbox hiện dùng chưa có thao tác API gửi lại hoặc tra trạng thái gửi riêng. `PUBLISHED` ghi nhận số hóa đơn, còn nhận email cần xác minh tại hộp thư thử.

GCMB lưu phản hồi Mắt Bão vào `gcmb.tax_invoice_request.einvoice`, tương ứng cột `gcmb_store.booking.tax_invoice_request__einvoice`. Các trường `provider`, `transactionId`, `invoiceNumber`, `series`, `lookupCode` và trạng thái tra cứu giữ liên kết với chứng từ thử. Yêu cầu nghiệp vụ vẫn `PREPARING` trong môi trường `sandbox`. PDF thử đi qua `GET /api/v1/{accounting|reception}/tax-invoices/{id}/matbao/pdf` sau khi kiểm tra quyền xem và liên kết nhà cung cấp.

Ngày 05/12/2026, xác thực trực tiếp và lấy mẫu 2026 thành công. API Mắt Bão tạo hóa đơn thử số `12612`, ký hiệu `C26TAT`, tổng `162.000 ₫`, với dữ liệu giả độc lập. Client Java của GCMB xác thực, đọc mẫu và tải được PDF. API tra cứu xác nhận đã ghi email thử và trả trạng thái `Không đủ đk cấp mã/tiếp nhận` với lỗi `20118` về phiên bản thông điệp. Gmail chưa nhận email hóa đơn. Nhóm đã gửi yêu cầu hỗ trợ Mắt Bão để xác minh cấu hình Sandbox và khả năng gửi thư.

`npm start` mở bản chính ở `localhost:3000` với backend 8080. Cả bản chính và bản validation đều chạy Mắt Bão Sandbox. Dữ liệu booking của hai database có thể khác nhau.

Cập nhật chuyển nhà cung cấp sau đó đã xác minh phát hành xuyên qua API GCMB cho booking thử trên. Mắt Bão trả số `12618`, ký hiệu `C26TAT`. Kết quả tra cứu lưu `Chưa gửi CQT`. Lượt tải PDF qua GCMB chưa thành công do nhà cung cấp chưa trả dữ liệu PDF hợp lệ. Chưa có bằng chứng email đến hộp nhận. API mẫu cũ trả `410 Gone`. Bản chính xác nhận `MATBAO_SANDBOX`, `REAL`, `sandbox`, sẵn sàng và tắt gửi mẫu SMTP.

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
| `POST .../{bookingId}/meinvoice/template-preview` | Đã gỡ, trả `410 Gone` |
| `POST .../{bookingId}/meinvoice/issue` | Xác nhận tạo kèm phát hành qua Mắt Bão Sandbox |
| `POST .../{bookingId}/meinvoice/sync` | Tra trạng thái theo RefID |
| `POST .../{bookingId}/meinvoice/view` | Trả đường dẫn API lấy PDF từ Mắt Bão; kế toán và lễ tân được xem |
| `GET .../{bookingId}/meinvoice/sample` | Đã gỡ, trả `410 Gone` |
| `PUT /api/v1/accounting/tax-invoices/{bookingId}/buyer` | Sửa thông tin người mua trước phát hành, kiểm tra `version` |
| `POST .../{bookingId}/meinvoice/send-email` | Đã gỡ, trả `410 Gone` |
| `POST .../{bookingId}/meinvoice/sample-email` | Đã gỡ, trả `410 Gone` |
| `POST .../{bookingId}/meinvoice/sync-email` | Đã gỡ, trả `410 Gone` |

Body VAT quote gồm `quotedAt`, `quoteToken`, `discountPercent`, `vatProfiles` ánh xạ `taxKey → FNB_STANDARD/FNB_EXCLUDED/FEE_SERVICE/FEE_COMPENSATION`, và `surcharges: [{reason,amount,taxProfile}]`. Body chốt bill thêm xác nhận kiểm tra phòng/quá giờ/order và `payableAmount`. Báo giá có hiệu lực tối đa5 phút; khi hết hạn dùng **Cập nhật tiền phòng**.

Body xem trước meInvoice:

```json
{
  "version": 0,
  "series": "C26TAT",
  "invoiceDate": "2026-12-05"
}
```

Không gửi `vatRates`; nếu gửi lựa chọn thuế sau thu tiền backend từ chối. Phát hành thêm `confirmed: true` và `previewHash`.

Backend kiểm tra quyền/cơ sở, bill tất toán, optimistic version, hash và ghi claim trong transaction. Gọi mạng ngoài transaction. `RefID` cố định theo booking; gửi trùng không phát hành lại. `SENDING`/`UNKNOWN` chặn gửi mới, yêu cầu tra trạng thái. Không tự retry POST khi timeout/lỗi máy chủ. Kết quả vẫn được lưu theo claim đã cấp quyền nếu tài khoản/cơ sở bị tạm ngừng trong lúc nhà cung cấp xử lý.

Mắt Bão trả số/mã tra cứu trước khi xác minh cấp mã: lưu `PUBLISHED`. Phản hồi tra cứu được lưu trong `providerStatus`. Yêu cầu nghiệp vụ vẫn `PREPARING` ở Sandbox. Việc tra cứu và tải PDF không đánh dấu đã gửi thư khi chưa có bằng chứng.

Tên `MeInvoicePanel`, `MeInvoiceService`, payload `InvoiceDetail` và đường dẫn `/meinvoice/*` còn giữ để tương thích. Adapter `MatBaoSandboxClient` chuyển dữ liệu sang `DSHHDVu`, chuyển email vào `NMua_DCTDTu`, dùng tên/địa chỉ/mô tả hàng giả và mã tham chiếu thử cố định theo booking. Snapshot và số tiền đã chốt trong GCMB giữ nguyên. Kết quả MOCK cũ được lưu trong `previousSimulation` khi phát hành thành công qua nhà cung cấp mới.

## Migration schema39

| Migration | Dữ liệu vật lý mới | View tương thích |
| --- | --- | --- |
| V85 (`migration-store39`) | `gcmb_store.booking.tax_invoice_request__einvoice` JSONB | `tax_invoice_request.einvoice` |
| V86 (`migration-store39`) | `gcmb_store.booking.bill__vat_amount`, `bill__vat_snapshot` | `bill.vat_amount`, `bill.vat_snapshot` |

V86 cập nhật `v_bill_balance` để số còn phải thu gồm VAT, giữ nguyên các cột cũ của view. Cột mới nullable, không sửa dữ liệu bill cũ. Tổng hiện tại là **39 bảng vật lý,120 view** (112 tương thích +8 báo cáo).

Nhánh cũ34+5 giữ nguyên V84/V85 trong `migration-wide39`, với các cột `booking_records.t9_einvoice`, `t4_vat_amount`, `t4_vat_snapshot`; nhánh đó cũng hỗ trợ112 bảng native. Chọn đúng một nhánh Flyway lưu trữ, không chạy cả `store39` và `wide39`. Không sửa checksum migration đã áp dụng hoặc chạy lại công cụ gộp trên database đang vận hành.

## Kiểm thử hiện hành

```powershell
cd backend
./mvnw.cmd "-Dtest=MatBaoSandboxClientTest,MeInvoicePayloadTest,MeInvoiceClientTest,MeInvoiceServiceTest" test
cd ../frontend
npm.cmd test -- --watchAll=false --runInBand --runTestsByPath src/features/booking/components/MeInvoicePanel.test.js
```

Ngày 05/12/2026: 38 kiểm thử Java và 4 kiểm thử React của luồng Mắt Bão đạt. Backend biên dịch và frontend khởi động thành công. Kiểm tra API thực tế xác nhận cấu hình REAL/Sandbox, lưu hóa đơn `12618` và các endpoint demo cũ trả 410. Không xác nhận gửi thư thành công.

Chạy backend bản sao bằng `run-validation.ps1 -MatBaoSandbox`; frontend validation cấu hình `REACT_APP_API_BASE_URL=http://127.0.0.1:18059/api/v1`, cổng 30059. Bản chính chạy `npm start` trong thư mục frontend. Không chạy các smoke script MOCK/SMTP cũ để xác minh luồng hiện tại.

## Lịch sử kiểm thử trước khi chuyển nhà cung cấp

Các kết quả dưới đây mô tả bản triển khai tại thời điểm kiểm tra. Chức năng MOCK, mẫu MISA và SMTP nêu trong lịch sử đã gỡ khỏi luồng công khai ngày 05/12/2026.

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
