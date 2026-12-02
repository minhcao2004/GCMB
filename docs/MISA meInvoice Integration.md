# MISA meInvoice và VAT trước thanh toán

**Database hiện hành:**39 bảng trong `gcmb_store`, V86, thư mục `backend/data/postgres-schema39`. Xem [cấu hình đang dùng](Database%2039%20Tables%20Active.md). meInvoice tiếp tục chạy MOCK.

## Phạm vi đã xác nhận

Đơn vị dùng phương pháp khấu trừ, xuất hóa đơn GTGT. Giá phòng, F&B và phụ thu **chưa gồm VAT**. Phòng Music Box chỉ nghe nhạc/giải trí, không có karaoke. Người dùng chưa có tài khoản MISA sandbox hoặc hình thức ký số; ứng dụng hiện dùng **MOCK**.

VAT được tính, cộng vào số phải thu và lưu cố định khi lập bill. Phát hành meInvoice đọc lại chính snapshot này, không cho đổi thuế suất sau khi khách đã thanh toán. Nút in ở thanh toán mang tên **In phiếu thanh toán**; phiếu này không thay thế hóa đơn GTGT.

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
2. Phân loại F&B, phụ thu; nhập chiết khấu nếu có. Backend báo lại tiền trước VAT, VAT, tổng sau VAT và phần còn thu sau cọc.
3. Nhấn **Tiếp tục thanh toán** sau khi báo giá VAT thành công. Server tính lại trong transaction, lưu VAT cùng bill và áp dụng cọc sau VAT.
4. Hoàn tất tiền mặt/chuyển khoản theo luồng hiện có. Yêu cầu hóa đơn thuế chỉ tạo khi bill đã tất toán.
5. Kế toán mở **Hóa đơn thuế**, chọn ký hiệu/ngày, xem trước, kiểm tra người mua và xác nhận **Tạo bản mô phỏng**.
6. Khi có tài khoản MISA thật, thực hiện cấu hình và kiểm thử sandbox trước khi bật production.

Bill lịch sử không có snapshot VAT giữ nguyên số tiền, thanh toán và tiền cọc. Luồng meInvoice mới chặn những bill này để kế toán xử lý riêng, không tự cộng thuế hồi tố.

## Cấu hình backend

Các khóa nằm trong `backend/.env` hoặc biến môi trường; không đặt token ở frontend, log hay Git.

```dotenv
CHECKOUT_VAT_ENABLED=true
MEINVOICE_ENABLED=true
MEINVOICE_MODE=MOCK
MEINVOICE_ENVIRONMENT=sandbox
MEINVOICE_ACCESS_TOKEN=
MEINVOICE_SELLER_TAX_CODE=
MEINVOICE_SELLER_NAME=
MEINVOICE_SELLER_ADDRESS=
MEINVOICE_PRICING_CONFIRMED=true
```

`CHECKOUT_VAT_ENABLED` độc lập với tích hợp MISA: VAT cần cộng khi thu tiền dù không phát hành qua nhà cung cấp. Giá trị mặc định trong ví dụ môi trường là false để tránh áp chính sách khi chưa xác nhận loại hình kinh doanh; cấu hình local của project này bật theo các thông tin người dùng đã xác nhận.

`MOCK` không gọi MISA, không ký số, không gửi cơ quan thuế hoặc email. Số mang tiền tố `MOCK-`, trạng thái `SIMULATED`, nhãn **KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ**. Yêu cầu chỉ ở `PREPARING`, không được đánh dấu giao hóa đơn thật hay tải PDF thuế thật.

Khung `REAL` hỗ trợ HSM đồng bộ `SignType=2`, hóa đơn có mã. Host cố định: sandbox `https://testapi.meinvoice.vn/api/integration/invoice`; production `https://api.meinvoice.vn/api/integration/invoice`. Cần bearer token do MISA cấp, thông tin người bán, ký hiệu/mẫu đã đăng ký và `MEINVOICE_PRICING_CONFIRMED=true`.

Chưa triển khai cấp/refresh token tự động, USB token, điều chỉnh/thay thế/hủy hóa đơn hoặc gửi lại email. `IsSendEmail=false`; giao khách là bước độc lập. Cấu hình tương ứng một pháp nhân; cơ sở có MST riêng cần bổ sung cấu hình tenant theo cơ sở trước khi dùng thật. API MISA thật và tài khoản HSM chưa được xác minh do chưa có tài khoản.

## Số tiền và dữ liệu

- `bill.net_amount = gross_amount - discount_amount` vẫn là số tiền trước VAT để giữ cách tính doanh thu hiện có.
- `bill.vat_amount` là VAT cộng thêm; tổng thu trước làm tròn = `net_amount + vat_amount`.
- Chiết khấu phân bổ theo giá trị từng dòng bằng phần dư lớn nhất, đúng tổng VND. VAT từng dòng làm tròn đến đồng, HALF_UP.
- Tiền cọc trừ sau VAT; khoản làm tròn nghìn chỉ điều chỉnh quyết toán sau cọc. Khoản làm tròn không thêm vào hóa đơn GTGT.
- Hóa đơn meInvoice lấy tiền hàng sau chiết khấu + VAT từ snapshot. Không trừ cọc lần nữa. Khoản bồi thường bằng tiền được loại khỏi hóa đơn và thể hiện là khoản thu riêng.
- Ví dụ: phòng 100.000đ VAT 8.000đ, F&B 50.000đ VAT 4.000đ, hàng không giảm 30.000đ VAT 3.000đ → tổng 195.000đ. Cọc 50.000đ → còn 145.000đ. Bồi thường 20.000đ nếu có làm tổng thu 215.000đ; hóa đơn GTGT vẫn 195.000đ.
- Tích hợp meInvoice không sửa bill/payment/deposit/bút toán; phần checkout mới là nơi ghi VAT trước thu tiền.
- Snapshot VAT không được sửa sau khi bill được lập, được bảo vệ cả ở database. Đây chưa phải hệ thống kê khai thuế hoặc sổ kế toán thuế GTGT đầu ra; các báo cáo doanh thu vẫn dùng số trước VAT.

## API

| API | Chức năng |
| --- | --- |
| `GET /api/v1/reception/bookings/{id}/checkout` | Báo giá gốc, khóa thời điểm/HMAC, `vatRequired`, `vatPolicy`, `lines[].taxKey` |
| `POST .../{id}/checkout/vat-quote` | Tính VAT trên giá/chiết khấu/phụ thu; chỉ đọc |
| `POST .../{id}/checkout` | Chốt lại VAT, bill và cọc trong transaction |
| `GET /api/v1/accounting/tax-invoices/meinvoice/config` | Chế độ/sẵn sàng, không trả token |
| `GET /api/v1/accounting/tax-invoices/{bookingId}/meinvoice/templates` | Ký hiệu/mẫu |
| `POST .../{bookingId}/meinvoice/preview` | Payload từ bill tất toán và hash nội dung |
| `POST .../{bookingId}/meinvoice/issue` | Xác nhận phát hành/mô phỏng |
| `POST .../{bookingId}/meinvoice/sync` | Tra trạng thái theo RefID |
| `POST .../{bookingId}/meinvoice/view` | PDF có hạn; kế toán và lễ tân được xem |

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

HSM trả số/mã tra cứu trước khi xác minh cơ quan thuế: lưu `PUBLISHED`. Chỉ chuyển `ISSUED` khi API trạng thái xác nhận phát hành/cấp mã và chưa bị xóa. Trạng thái nội bộ phát hành thật chỉ áp dụng production. HTTP200/cờ success đơn lẻ không đủ kết luận đã phát hành. Liên kết PDF lấy mới từ MISA mỗi lần, không lưu URL có hạn.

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

Script không chấp nhận database thật; dùng phiên tạm không đổi mật khẩu, tạo booking/bill thử trên bản sao. Hai dòng F&B đã phục vụ được seed làm fixture để kiểm thử checkout/hóa đơn, không phải kiểm thử hoàn kho/phục vụ món. Ca kiểm tra gồm VAT8/10, chiết khấu, chứng từ thu riêng, tiền cọc/hoàn cọc sau VAT, bất biến snapshot, không phát hành trùng và quyền truy cập. Báo cáo `.local/schema39-live/meinvoice-api-verification.json`.

Ngày 02/12/2026: Java 36/36, API giả lập 29/29, giao diện React 10/10. Build thành công với cảnh báo có sẵn ở BookingEditDialog.js:130. Kiểm tra Edge desktop/mobile/ngang, phóng chữ 200%, reduced-motion không phát hiện lỗi runtime hoặc tràn trang trong panel. Checkout được kiểm tra bố cục riêng với fixture giao diện; luồng ghi thanh toán được kiểm tra bằng API trên bản sao. Kết quả này không xác nhận tài khoản hay API MISA thật.

Project gốc đã áp dụng V85 và bật VAT, giữ meInvoice ở MOCK. Bản sao lưu trước cập nhật nằm trong `.local/schema39-live/before-checkout-vat-20261202-191043/`; báo cáo `.local/schema39-live/checkout-vat-deployment.json` xác nhận toàn bộ dữ liệu cũ của 112 quan hệ nghiệp vụ và 8 view báo cáo khớp trước/sau, vẫn 39 bảng vật lý và 86 view. Tệp dump và bản chụp cấu hình là dữ liệu riêng, không đưa lên Git.

## Tài liệu MISA

- [Integration API](https://doc.meinvoice.vn/itg/intro.html)
- [HSM SignType2](https://doc.meinvoice.vn/itg/Doc/publish/SignType2.html)
- [Dữ liệu hóa đơn](https://doc.meinvoice.vn/itg/Doc/Info/InvoiceData.html)
- [Kết quả phát hành](https://doc.meinvoice.vn/itg/Doc/Info/PublishInvoiceResult.html)
- [Tra trạng thái](https://doc.meinvoice.vn/itg/Doc/GetStatusInvoice.html)
- [Liên kết PDF](https://doc.meinvoice.vn/itg/Doc/ViewInvoicePublish.html)
