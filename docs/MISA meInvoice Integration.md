# Phiếu thanh toán và hóa đơn GTGT qua SePay eInvoice

Database hiện hành có 39 bảng trong `gcmb_store`, V86. Cấu hình local chọn `SEPAY_EINVOICE` với `REAL` + `sandbox`. [Cấu hình cơ sở dữ liệu](Database%2039%20Tables%20Active.md)

## Luồng hiện hành

Lễ tân nhập yêu cầu hóa đơn trên booking đã tất toán. Kế toán mở **Hóa đơn thuế** để xem ngay bản xem trước hóa đơn GTGT. Khi kế toán bấm phát hành, backend gửi yêu cầu đến SePay eInvoice kèm địa chỉ `buyer.email`. GCMB tự tra cứu theo mã theo dõi để lấy số hóa đơn và đối chiếu số tiền. Khi SePay xác nhận, màn hình kế toán hiển thị **Đã phát hành**, tự lấy bản PDF gốc và mở sẵn phần gửi email. GCMB dành tối đa 45 giây cho mỗi lượt tải tệp từ SePay.

Khi kế toán mở yêu cầu, bản xem trước và thao tác phát hành mặc định dùng tên, mã số thuế/CCCD, địa chỉ và email người mua đang lưu trên yêu cầu của lễ tân. Trong Sandbox, kế toán có thể bỏ chọn ô dùng thông tin trên yêu cầu để thử với tên và địa chỉ mẫu, để trống mã số thuế/CCCD. Email vẫn lấy từ yêu cầu. GCMB lưu email vào payload lúc phát hành và gửi giá trị đó trong trường SePay `buyer.email`. Hóa đơn dùng dữ liệu từ bill đã tất toán. SePay Sandbox mô phỏng lịch sử gửi, kể cả trạng thái `sent`. Trên Production, `sent` là kết quả gửi do SePay báo, còn việc thư đến hộp nhận cần đối chiếu riêng. [Sandbox SePay eInvoice](https://developer.sepay.vn/vi/einvoice-api/v1/sandbox) · [Lịch sử email](https://developer.sepay.vn/vi/einvoice-api/v1/lich-su-gui-email)

Phiên `npm start` đọc cấu hình từ `backend/.env`. GCMB chỉ gọi API SePay eInvoice để phát hành, đồng bộ trạng thái và tải PDF/XML. Hồ sơ thuộc tích hợp đã ngừng chỉ hiển thị số hóa đơn, ký hiệu và trạng thái đã lưu để kế toán đối chiếu tại nơi phát hành. Dùng một booking đã tất toán chưa phát hành để kiểm thử SePay. Kế toán vẫn có thể sửa thông tin người mua của yêu cầu mô phỏng `MOCK` cũ. Khi chuyển yêu cầu đó sang SePay, bản mô phỏng được lưu trong `einvoice.previousSimulation`. Thay đổi này dùng cột JSONB hiện có.

## Phạm vi đã xác nhận

Đơn vị dùng phương pháp khấu trừ, xuất hóa đơn GTGT. Giá phòng theo combo, theo giờ, phần thuê thêm, giá đồ ăn, thức uống và phụ thu dịch vụ đều đã gồm VAT. Phòng Music Box phục vụ nghe nhạc và giải trí.

Khi lập bill, ứng dụng thu theo giá đã niêm yết sau chiết khấu và lưu VAT của tiền phòng, F&B và phụ thu dịch vụ trong snapshot. Phiếu thanh toán bỏ dòng VAT khi số VAT cộng thêm bằng 0 và bỏ dòng điều chỉnh làm tròn. Phiếu theo giá đã gồm thuế hiển thị ghi chú **VAT đã bao gồm trong giá dịch vụ**. Dòng **Tổng cộng** dùng số tiền đã chốt sau làm tròn. Hóa đơn GTGT dùng tiền hàng chưa VAT và VAT tính từ số tiền đã chốt. [Giá tính VAT khi giá thanh toán đã gồm thuế](https://datafiles.chinhphu.vn/cpp/files/vbpq/2026/11/67-vbhn-btc.signed.pdf#page=14)

Màn **Thanh toán** ẩn dòng **VAT cộng thêm** khi giá trị bằng 0. Phiếu in liệt kê tổng **F&B** và **Phụ phí** theo các dòng trên phiếu trước giảm giá, rồi hiển thị **Tổng tiền hàng** và **Giảm giá**. Phiếu hiển thị họ tên và mã nhân viên đã tất toán theo sự kiện checkout. Với bill cũ thiếu sự kiện, phiếu dùng thông tin nhân viên lập bill nếu còn liên kết hồ sơ. Chi tiết bill trên API trả hai trường `receiptEmployeeName` và `receiptEmployeeCode`.

## Chính sách cho năm 2026

Đây là cách triển khai dựa trên thông tin hoạt động mà chủ dự án xác nhận.

| Loại dòng | Phân loại trong ứng dụng | Xử lý |
| --- | --- | --- |
| Phòng giải trí không karaoke, thuộc nhóm 10% được giảm | Tự gán `ROOM_ENTERTAINMENT` | VAT 8% |
| F&B theo cấu hình thực đơn của dự án | Gộp thành **Tiền món F&B** trên hóa đơn GTGT | VAT 8% trong cùng kỳ áp dụng với tiền phòng |
| Phụ thu gắn với dịch vụ giải trí thuộc diện giảm | `FEE_SERVICE` | VAT 8% |
| Khoản bồi thường thực sự bằng tiền, không phải tiền bán hàng/cung cấp dịch vụ | `FEE_COMPENSATION` | Thu bằng chứng từ riêng, loại khỏi hóa đơn GTGT |

Chính sách giảm 2% được đối chiếu theo [Nghị định 174/2025/NĐ-CP](https://datafiles.chinhphu.vn/cpp/files/vbpq/2025/7/174nd.signed.pdf), áp dụng đến 31/12/2026. Karaoke thuộc nhóm loại trừ; cấu hình phòng 8% dựa trên xác nhận **không karaoke** của người dùng.

Khoản bồi thường không liên quan bán hàng/cung cấp dịch vụ được xử lý theo nguyên tắc tại Điều 14 Nghị định 181/2025/NĐ-CP và [hướng dẫn Bộ Tài chính](https://portal.mof.gov.vn/hoidapcstc/home/cthoidap/166459). Nếu khoản thu thực chất là phí dịch vụ thì phải chọn loại dịch vụ phù hợp, không dùng lựa chọn bồi thường.

Lễ tân chọn phân loại thuế cho phụ phí khi thanh toán. Checkout giữ từng món F&B ở giá niêm yết và phân bổ chiết khấu theo từng dòng thanh toán. Với bill mới, GCMB tách VAT 8% từ tổng F&B sau chiết khấu và lưu một khoản tổng hợp trong `bill.vat_snapshot.fnb`. Hóa đơn SePay dùng dòng **Tiền món F&B** ở cả Sandbox và Production. Backend chặn lập bill mới ngoài năm 2026 cho đến khi đội phát triển cập nhật chính sách.

## Luồng sử dụng

1. Lễ tân mở checkout, kiểm tra phòng và order đã phục vụ.
2. Ghi nhận thêm món với số lượng và giá áp dụng. Chọn loại thuế cho phụ phí trong **Phụ phí** và nhập chiết khấu nếu có. Tiền F&B được cộng vào tổng thanh toán theo giá niêm yết. Số phải thu được tính sau chiết khấu và tiền cọc đã áp dụng.
3. Nhấn **Tiếp tục thanh toán**. Server kiểm tra lại trong transaction, lưu snapshot, áp dụng cọc và làm tròn phần còn thu theo quy tắc checkout.
4. Sau khi tất toán, lễ tân tạo yêu cầu với tên người mua hoặc đơn vị, mã số thuế hoặc số định danh cá nhân, địa chỉ và email nhận hóa đơn. Form gợi ý tên người đặt dịch vụ. Kế toán có thể sửa thông tin người mua trước phát hành. [Nội dung hóa đơn](https://vanban.chinhphu.vn/?docid=213179&lang=vi&pageid=27160) · [Đăng ký thuế](https://vanban.chinhphu.vn/?classid=1&docid=212208&pageid=27160)
   - Với mã doanh nghiệp 10 số hoặc mã chi nhánh 13 số, khi lễ tân rời ô mã số thuế hoặc bấm **Tra cứu mã số thuế**, backend gọi VietQR và chỉ tự điền tên đơn vị, địa chỉ khi kết quả có đủ thông tin và khớp chính xác mã đã nhập. Kết quả trả về mã công ty mẹ cho mã chi nhánh được xem là không khớp. Lễ tân có thể sửa kết quả và tự nhập email nhận hóa đơn. Khi sửa sang mã khác, form bỏ những giá trị điền tự động còn nguyên từ lần tra cứu cũ. [API tra cứu mã số thuế VietQR](https://www.vietqr.io/tra-cuu-mst)
   - Với số định danh cá nhân 12 số, lễ tân nhập thông tin trực tiếp trên form. Khi API chưa trả kết quả, có thể thử lại hoặc điền thông tin thủ công rồi kiểm tra trước khi gửi kế toán.
5. Từ danh sách **Hóa đơn thuế**, mở yêu cầu cần xử lý. Khi tải được chi tiết, GCMB tự đánh dấu yêu cầu đang xem là đã đọc cho tài khoản kế toán đó và cập nhật số chưa đọc trên nút **Hóa đơn thuế**. **Xem trước hóa đơn** tự tải ở đầu phần SePay khi đủ thông tin người mua, dữ liệu bill và kết nối sẵn sàng. Loại hóa đơn mặc định là **Hóa đơn giá trị gia tăng**. GCMB chọn ký hiệu GTGT đầu tiên do tài khoản phát hành cung cấp. Nếu có nhiều ký hiệu, kế toán có thể đổi và bản xem trước tự cập nhật. Ngày lập dùng giờ Việt Nam. Người mua, email, các dòng hàng, VAT và tổng tiền nằm chung trong một bản xem trước.
6. Sau khi kiểm tra bản xem trước, bấm **Phát hành thử qua SePay** trên Sandbox hoặc **Phát hành qua SePay** trên Production. GCMB gửi hóa đơn một lần với mã tham chiếu cố định theo booking, rồi tự tra cứu tối đa ba lần nếu SePay còn xử lý. Nếu lượt tra cứu trả HTTP 404 khi kết quả vẫn đang chờ xác nhận, màn hình giữ trạng thái chờ và tiếp tục các lượt tra cứu còn lại. Bấm **Tra cứu kết quả phát hành** nếu cần kiểm tra tiếp. [Theo dõi trạng thái xuất hóa đơn](https://developer.sepay.vn/vi/einvoice-api/v1/theo-doi-trang-thai-xuat-hoa-don)
7. Khi SePay xác nhận phát hành, màn hình kế toán tải tệp PDF gốc và hiển thị thao tác mở PDF, gửi email. Nếu tải PDF lỗi, kế toán có thể thử tải lại. Mục lịch sử email hiển thị kết quả đã lưu từ SePay và không có nút cập nhật thủ công. Yêu cầu nghiệp vụ trong GCMB vẫn ở **Đang chuẩn bị** khi chạy Sandbox.
8. Ở Production, SePay gửi vào email khách đã lưu tại lúc phát hành. Kế toán chỉ dùng **Gửi lại email từ GCMB** khi SePay đã hết lượt gửi (`permanent_failed`) hoặc khách yêu cầu nhận lại. GCMB kiểm tra hóa đơn đã phát hành từ tài khoản hiện tại và địa chỉ đã lưu trên SePay, rồi dùng SMTP của GCMB để đính kèm riêng tệp PDF gốc và thêm đường dẫn HTTPS từ `pdf_url`. Trạng thái `SMTP_ACCEPTED` ghi nhận máy chủ SMTP đã nhận thư. Kết quả gửi trực tiếp của SePay được theo dõi độc lập.

Trong chi tiết yêu cầu đã phát hành, **Email đã chuyển sang SePay** đọc `recipientEmail` hoặc `payload.BuyerEmail` của hóa đơn đã gửi. Phần thông tin người mua hiển thị email hiện lưu trên yêu cầu. **Lịch sử email SePay** hoặc **Lịch sử email Sandbox** hiển thị trạng thái và thời điểm gửi. Hóa đơn cũ giữ địa chỉ đã gửi cho nhà cung cấp để kế toán đối chiếu.

Sau khi SePay xác nhận phát hành hóa đơn Production, kế toán có thể mở mục thu gọn **Ghi nhận giao khách** ngay dưới **Lịch sử email SePay** ở cột bên phải. Chọn kết quả giao thành công hoặc chưa thành công, bấm **Kiểm tra thông tin**, rồi **Xác nhận cập nhật** để lưu.

Với hóa đơn đã phát hành trên Sandbox, mục **Gửi hóa đơn cho khách** hiển thị ngay dưới phần tải PDF. Kế toán kiểm tra địa chỉ rồi bấm **Gửi email hóa đơn**. GCMB đối chiếu hóa đơn và email đã gửi lúc phát hành với SePay, rồi gửi qua SMTP đến email trên yêu cầu trong GCMB. Cách này hỗ trợ hồ sơ cũ từng phát hành bằng hộp thư thử cố định. Tiêu đề thư là `[GCMB] Hóa đơn điện tử {số hóa đơn}`. Thư có một tệp đính kèm `hoa-don-{số hóa đơn}.pdf` và nút **Tra cứu hóa đơn** trên cổng nhà phát hành. Lịch sử email mô phỏng của SePay Sandbox hiển thị riêng với kết quả gửi qua SMTP của GCMB. Với hóa đơn Production và SMTP sẵn sàng, kế toán chọn lý do rồi bấm **Gửi lại hóa đơn** để gửi đến địa chỉ đã lưu khi phát hành.

Trang chi tiết của kế toán dùng bố cục hai cột trên màn hình rộng. Thông tin người mua, bill và lịch sử ở cột thông tin, còn phát hành, tổng tiền, PDF và gửi lại email ở cột SePay. Màn hình nhỏ xếp các phần thành một cột. Mã booking và trạng thái được đặt tại đầu trang. Cấu hình email Sandbox cố định đã được gỡ, mỗi yêu cầu dùng email của người mua trên chính yêu cầu đó.

Bill chưa phát hành có snapshot VAT nhưng thiếu phần F&B được xem trước và phát hành trên cả Sandbox và Production. GCMB tính dòng tổng hợp **Tiền món F&B** ở mức 8% theo số tiền và chiết khấu đã chốt, còn snapshot của bill giữ nguyên. Bill lịch sử đã lưu thuế suất F&B tiếp tục dùng dữ liệu đã chốt. Hóa đơn đã phát hành hiển thị theo dữ liệu nhà cung cấp đã lưu. Với bill lịch sử thiếu toàn bộ snapshot VAT, kế toán xử lý hóa đơn riêng.

## Cấu hình backend

Tra cứu mã số thuế sử dụng API công khai `GET https://api.vietqr.io/v2/business/{taxCode}`. Backend chỉ gửi mã số thuế doanh nghiệp hoặc chi nhánh. API công khai có giới hạn lượt gọi. Khi VietQR giới hạn lượt, lễ tân có thể thử lại sau hoặc nhập thủ công. [Tài liệu API VietQR](https://www.vietqr.io/tra-cuu-mst)

Các khóa nằm trong `backend/.env` hoặc biến môi trường; không đặt thông tin xác thực ở frontend, log hay Git.

```dotenv
CHECKOUT_VAT_ENABLED=true
MEINVOICE_ENABLED=true
MEINVOICE_MODE=REAL
MEINVOICE_ENVIRONMENT=sandbox
MEINVOICE_PROVIDER=SEPAY_EINVOICE
MEINVOICE_SAMPLE_EMAIL_ENABLED=false
MEINVOICE_PRICING_CONFIRMED=true
MEINVOICE_TEMPLATE_SERIES=
SEPAY_EINVOICE_CLIENT_ID=
SEPAY_EINVOICE_CLIENT_SECRET=
SEPAY_EINVOICE_PROVIDER_ACCOUNT_ID=
```

Dùng `client_id` và `client_secret` của SePay eInvoice, lấy UUID tài khoản qua `GET /v1/provider-accounts`. Để trống `MEINVOICE_TEMPLATE_SERIES` để chọn ký hiệu GTGT do SePay trả về. Khởi động lại backend qua `npm start` sau khi đổi cấu hình. [Lấy token](https://developer.sepay.vn/vi/einvoice-api/v1/tao-token) · [Danh sách tài khoản](https://developer.sepay.vn/vi/einvoice-api/v1/danh-sach-tai-khoan)

`SEPAY_EINVOICE_PROVIDER_ACCOUNT_ID` trỏ tới tài khoản phát hành đang hoạt động và có mẫu GTGT do API SePay trả về. Demo đồ án dùng tài khoản Mắt Bão Invoice (`provider=matbao`) đã liên kết trong SePay Sandbox. GCMB dùng API SePay để lấy mẫu, phát hành thử, tra cứu và tải PDF/XML. Mẫu hóa đơn thử do tài khoản phát hành liên kết cung cấp. Phạm vi cho phép nhà phát hành này chỉ áp dụng cho Sandbox. Production cần cấu hình phát hành riêng. Sandbox mô phỏng lịch sử gửi email.

Cấu hình tự tạo `SEPAY_EINVOICE_DIRECT_PROVIDER_CODE` trước đây đã được gỡ vì chưa có đặc tả tương ứng từ SePay. API cấu hình kế toán hiện kiểm tra tài khoản liên kết thực tế trước khi trả `ready=true`. Màn hình hiển thị nguyên nhân chưa sẵn sàng ngay khi mở yêu cầu. Lỗi JSON trong phản hồi tải tệp được giải mã để giao diện phân biệt lỗi nhà phát hành với lỗi mạng. Phát hành, đồng bộ và tải tệp tiếp tục đối chiếu tài khoản đã lưu trên yêu cầu với tài khoản hiện tại.

Khi SePay lỗi ở bước lấy token hoặc kiểm tra tài khoản, thông báo ghi rõ bước và mã HTTP nếu API có trả phản hồi. Dùng **Thử lại kết nối SePay** trong chi tiết yêu cầu để tải lại cấu hình và các mẫu khả dụng. Nút này chỉ kiểm tra kết nối và đọc thông tin mẫu. Yêu cầu phát hành cần kế toán xác nhận riêng. [Xử lý lỗi SePay eInvoice](https://developer.sepay.vn/vi/einvoice-api/v1/xu-ly-loi)

GCMB chờ tối đa 25 giây cho API cấp token. Khi SePay trả lỗi 5xx với mã `CF-Ray`, ứng dụng hiển thị mã đó để đối chiếu với SePay. Nếu một API đọc trả `401`, backend làm mới token và thử lại thao tác đọc một lần. Yêu cầu tạo hóa đơn tiếp tục tra cứu theo mã tham chiếu khi kết quả chưa xác định.

Trong Sandbox, nếu API chi tiết tài khoản trả `GET_EINVOICE_PROVIDER_ACCOUNT_FAIL`, GCMB vẫn cho tra cứu các hồ sơ đã gửi và tải hoặc gửi email cho hóa đơn đã phát hành thuộc cùng tài khoản đã lưu. Các thao tác này vẫn cần token hợp lệ và phản hồi từ API hóa đơn. Phát hành hóa đơn mới cần kiểm tra tài khoản và mẫu thành công. GCMB xác thực định dạng tệp khi tải PDF/XML và khi đính kèm PDF vào email.

Khi tải tệp hóa đơn Sandbox, GCMB tra chi tiết bằng mã tham chiếu và đối chiếu số hóa đơn đã phát hành. Với mẫu Mắt Bão liên kết trong SePay, ứng dụng ưu tiên các liên kết PDF/XML hợp lệ do SePay trả về và kiểm tra lại địa chỉ chuyển hướng của PDF. Token SePay chỉ dùng trên máy chủ API SePay. Nếu liên kết chưa có hoặc tệp chưa lấy được, GCMB gọi API tải tệp theo mã theo dõi hoặc mã tham chiếu đã lưu. Hai thao tác tải PDF trên giao diện và đính kèm PDF vào email dùng chung cách lấy tệp. [Chi tiết hóa đơn SePay](https://developer.sepay.vn/vi/einvoice-api/v1/chi-tiet-hoa-don) · [API tải hóa đơn](https://developer.sepay.vn/vi/einvoice-api/v1/tai-hoa-don)

Trong SePay Sandbox, kế toán có thể chọn **Tải hóa đơn demo nội bộ** trên yêu cầu có bill đã tất toán và đã chốt VAT. Tệp HTML giữ số tiền đã chốt và dùng thông tin người mua, người bán và dòng hàng mô phỏng. Tệp có thể mở hoặc in từ trình duyệt. Thao tác chỉ đọc dữ liệu GCMB và hiển thị nhãn mô phỏng. Việc cấp token, phát hành qua SePay và gửi email vẫn chạy theo luồng riêng.

Kiểm tra lại ngày 08/12/2026 qua phiên kế toán trong database validation xác nhận `ready=true`, mẫu `C26TSE`, hóa đơn Sandbox đã phát hành số `359408` và lịch sử email mô phỏng `sent`. Hai API tải tệp của GCMB nhận PDF gốc 358.798 byte và XML 5.408 byte. Form kế toán bản chính cũng đã lấy được mẫu từ SePay. Các kiểm tra này dùng hóa đơn Sandbox đã có, chưa xác nhận gửi email Production.

Khi triển khai thật, đặt `MEINVOICE_ENVIRONMENT=production` cùng thông tin xác thực và tài khoản phát hành Production đã được kích hoạt. Kiểm tra `provider` và mẫu GTGT của tài khoản trên SePay trước khi cấu hình. Ở môi trường này, SePay nhận email đã lưu trong yêu cầu hóa đơn. Cá nhân lấy tên, địa chỉ và CCCD từ yêu cầu. Đơn vị lấy tên pháp lý, địa chỉ và mã số thuế từ yêu cầu. Booking lưu tên người đặt, còn địa chỉ, CCCD hoặc mã số thuế và email được lưu trên yêu cầu hóa đơn. Hệ thống giữ quyền xác nhận phát hành cho kế toán và tra lịch sử gửi theo địa chỉ đã gửi sang SePay.

Luồng gửi email từ GCMB dùng cấu hình SMTP hiện có (`SMTP_HOST`, `SMTP_FROM` và thông tin xác thực nếu máy chủ thư yêu cầu). `POST /api/v1/accounting/tax-invoices/{id}/sepay/resend` nhận `version`, `reason` và `confirmed`. `SANDBOX_DEMO` dành cho hóa đơn Sandbox, còn `CUSTOMER_REQUEST` và `SEPAY_FAILED` dành cho Production. Kết quả lượt gửi gần nhất được lưu ở `einvoice.sePayResend` và nhật ký có yêu cầu, lý do, cùng kết quả gửi. `SMTP_ACCEPTED` ghi nhận máy chủ thư đã nhận email để xử lý.

## Số tiền và dữ liệu

- `bill.net_amount = gross_amount - discount_amount` là tổng thu sau giảm theo bảng giá đã gồm VAT, trước cọc và làm tròn. `bill.vat_amount = 0` ở bill mới. Trường API `preTaxAmount` vẫn trả `bill.net_amount` để tương thích. Báo cáo cần tiền trước thuế đọc `base` theo dòng và từ `fnb.base` khi snapshot có khoản F&B tổng hợp.
- Các dòng phòng và phụ thu chịu thuế trong `bill.vat_snapshot` lưu `priceBasis=INCLUSIVE`, giá đã gồm VAT, chiết khấu, tiền hàng chưa thuế, VAT và tổng dòng. Trường `priceBasis` cấp snapshot vẫn là `EXCLUSIVE` theo ràng buộc V85/V86. Chiết khấu phân bổ theo giá trị từng dòng thanh toán, kể cả F&B, bằng phần dư lớn nhất. Tiền hàng chưa VAT của dòng chịu thuế bằng giá sau giảm chia `1 + thuế suất`, làm tròn VND theo HALF_UP. Phần chênh là VAT.
- Tổng tiền hàng, chiết khấu và tổng sau giảm trên snapshot bao gồm F&B, tính trước khi trừ cọc và làm tròn. `bill.vat_snapshot.fnb` lưu tiền món trước và sau chiết khấu, thuế suất 8%, tiền chưa VAT và tiền VAT. `embeddedVatAmount` và `totalVatAmount` của bill mới cộng cả VAT của khoản F&B tổng hợp.
- Tiền cọc trừ sau VAT; khoản làm tròn nghìn chỉ điều chỉnh quyết toán sau cọc. Khoản làm tròn không thêm vào hóa đơn GTGT.
- Hóa đơn dùng chiết khấu và VAT đã chốt cho các dòng có trong snapshot. Tổng hóa đơn tính trước khi trừ cọc. Khoản bồi thường bằng tiền được thể hiện là khoản thu riêng.
- Phòng giá 108.000 ₫ và tiền món 54.000 ₫ đều đã gồm VAT 8%. Phiếu thanh toán ghi tổng 162.000 ₫. Cọc 50.000 ₫ làm số còn phải thu là 112.000 ₫. Hóa đơn GTGT ghi tiền hàng 150.000 ₫ và VAT 12.000 ₫, trong đó VAT F&B là 4.000 ₫.
- Tích hợp meInvoice không sửa bill/payment/deposit/bút toán; phần checkout mới là nơi ghi VAT trước thu tiền.
- Snapshot VAT bất biến sau khi lập bill. Bill đã chốt theo chính sách cũ tiếp tục in và phát hành theo số tiền đã thu. Bill lịch sử thiếu snapshot vẫn cần kế toán xử lý riêng.

## API

| API | Chức năng |
| --- | --- |
| `GET /api/v1/reception/bookings/{id}/checkout` | Báo giá gốc, khóa thời điểm/HMAC, `vatRequired`, `vatPolicy` gồm `roomRate` và `fnbRate`, cùng `taxKey` của dòng phòng hoặc phụ phí |
| `POST .../{id}/checkout/vat-quote` | Tính chiết khấu trên các dòng thanh toán và VAT cho phòng, F&B, phụ thu qua `vatSnapshot`. Chỉ đọc. |
| `POST .../{id}/checkout` | Chốt lại VAT, bill và cọc trong transaction |
| `GET /api/v1/accounting/tax-invoices/meinvoice/config` | Chế độ/sẵn sàng, không trả token |
| `POST /api/v1/reception/tax-invoices/{id}/tax-code-lookup` | Tra cứu `{taxCode}`, trả `taxCode`, `buyerName`, `buyerAddress`. Áp dụng cho lễ tân đúng cơ sở khi booking đã tất toán và chưa tạo yêu cầu. |
| `GET /api/v1/accounting/tax-invoices/{id}/meinvoice/local-demo` | API trả HTML mô phỏng cho kế toán trong SePay Sandbox. Màn hình phát hành đã gỡ thao tác tải bản này. |
| `GET /api/v1/accounting/tax-invoices/{bookingId}/meinvoice/templates` | Ký hiệu/mẫu |
| `POST .../{bookingId}/meinvoice/preview` | Payload từ bill tất toán và hash nội dung |
| `POST .../{bookingId}/meinvoice/template-preview` | Đã gỡ, trả `410 Gone` |
| `POST .../{bookingId}/meinvoice/issue` | Xác nhận tạo kèm phát hành, lưu mã theo dõi SePay |
| `POST .../{bookingId}/meinvoice/sync` | Tra phát hành và trạng thái email SePay theo mã tham chiếu |
| `POST .../{bookingId}/meinvoice/view` | Trả đường dẫn PDF/XML SePay cho người có quyền xem yêu cầu |
| `GET /api/v1/{accounting\|reception}/tax-invoices/{bookingId}/sepay/{pdf\|xml}` | Tải nội dung hóa đơn từ SePay qua backend |
| `GET .../{bookingId}/meinvoice/sample` | Đã gỡ, trả `410 Gone` |
| `PUT /api/v1/accounting/tax-invoices/{bookingId}/buyer` | Sửa thông tin người mua trước phát hành, kiểm tra `version` |
| `POST .../{bookingId}/meinvoice/send-email` | Đã gỡ, trả `410 Gone` |
| `POST .../{bookingId}/meinvoice/sample-email` | Đã gỡ, trả `410 Gone` |
| `POST .../{bookingId}/meinvoice/sync-email` | Đã gỡ, trả `410 Gone` |

Body VAT quote gồm `quotedAt`, `quoteToken`, `discountPercent`, `vatProfiles` và `surcharges: [{reason,amount,taxProfile}]`. `vatProfiles` ánh xạ `taxKey` của các dòng phụ phí có sẵn đến `FEE_SERVICE` hoặc `FEE_COMPENSATION`. Backend bỏ qua mục F&B do ứng dụng khách cũ gửi. Body chốt bill thêm xác nhận kiểm tra phòng/quá giờ/order và `payableAmount`. Báo giá có hiệu lực tối đa 5 phút. Khi hết hạn, dùng **Cập nhật tiền phòng**.

Body xem trước meInvoice:

```json
{
  "version": 0,
  "series": "C26TSE",
  "invoiceDate": "2026-12-07"
}
```

Không gửi `vatRates`; nếu gửi lựa chọn thuế sau thu tiền backend từ chối. Phát hành thêm `confirmed: true` và `previewHash`.

Backend kiểm tra quyền/cơ sở, bill tất toán, optimistic version, hash và ghi claim trong transaction. Gọi mạng ngoài transaction. `RefID` cố định theo booking; gửi trùng không phát hành lại. `SENDING`/`UNKNOWN` chặn gửi mới, yêu cầu tra trạng thái. Không tự retry POST khi timeout/lỗi máy chủ. Kết quả vẫn được lưu theo claim đã cấp quyền nếu tài khoản/cơ sở bị tạm ngừng trong lúc nhà cung cấp xử lý.

SePay trả về `tracking_code` trước khi hoàn tất phát hành. GCMB ưu tiên `GET /v1/invoices/create/check/{tracking_code}`, kể cả khi mã theo dõi trùng mã booking. Nếu chưa có mã theo dõi hoặc API trạng thái trả HTTP 404 với mã trùng booking, GCMB tra chi tiết theo mã tham chiếu và đối chiếu email. GCMB đối chiếu tiền hàng, VAT và tổng tiền trước khi ghi `ISSUED` trong dữ liệu nhà cung cấp. `GET /v1/email-logs` đối chiếu mã tham chiếu và email để lưu `emailStatus` và `emailSentAt`. Trạng thái gửi do SePay trả về không tự cập nhật yêu cầu sang **Đã giao khách**. [Chi tiết hóa đơn theo mã tham chiếu](https://developer.sepay.vn/vi/einvoice-api/v1/chi-tiet-hoa-don)

`SePayEInvoiceClient` chuyển các dòng VAT đã chốt thành `items`, phân bổ chiết khấu theo số đã lưu, gửi thuế suất, tiền VAT và tổng sau thuế. Tên `MeInvoicePanel`, `MeInvoiceService`, payload `InvoiceDetail` và đường dẫn `/meinvoice/*` tiếp tục được các màn hình hiện có sử dụng. Hồ sơ cũ vẫn gắn với nhà cung cấp đã phát hành.

SePay yêu cầu mã hàng trên mỗi dòng dịch vụ. GCMB tạo mã `GCMB-<số thứ tự dòng>` theo số dòng hóa đơn. SePay nhận số lượng có tối đa hai chữ số thập phân. Với dòng có độ chính xác cao hơn, GCMB gửi một **Lượt** với đúng tiền trước chiết khấu, tiền chiết khấu và VAT đã chốt. Nếu SePay trả mã lỗi API, GCMB hiển thị mã để kế toán đối chiếu. [Đặc tả tạo hóa đơn SePay](https://developer.sepay.vn/vi/einvoice-api/v1/xuat-hoa-don-dien-tu)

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
./mvnw.cmd "-Dtest=SePayEInvoiceClientTest,MeInvoicePayloadTest,MeInvoiceClientTest,MeInvoiceServiceTest,MeInvoiceSampleMailerTest" test
cd ../frontend
npm.cmd test -- --watchAll=false --runInBand --runTestsByPath src/features/booking/components/MeInvoicePanel.test.js
```

Để kiểm thử SePay từ GCMB, chạy `npm start` tại thư mục gốc với cấu hình Sandbox nêu trên và một booking thử đã tất toán. Có thể mở backend kiểm thử riêng với `powershell.exe -NoProfile -File .\backend\scripts\schema39\run-validation.ps1 -SePaySandbox` khi đã có bản cơ sở dữ liệu validation trên cổng 55459. Launcher dùng backend cổng 18059 và vô hiệu SMTP bên ngoài.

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
