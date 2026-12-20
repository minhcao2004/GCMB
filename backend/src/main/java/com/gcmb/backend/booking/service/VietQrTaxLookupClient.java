package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class VietQrTaxLookupClient {
    // Ba thuộc tính này trở thành JSON mà frontend dùng để điền form.
    public record Business(String taxCode, String buyerName, String buyerAddress) {}

    // Giới hạn thời gian chờ cho request tra cứu gửi sang VietQR.
    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final URI base;

    @Autowired
    public VietQrTaxLookupClient(ObjectMapper mapper) {
        // Giới hạn thời gian thiết lập kết nối đến nhà cung cấp.
        this(mapper, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                // Dùng máy chủ VietQR và giữ nguyên đích request khi gặp chuyển hướ khai báo địa chchỉ API
                .followRedirects(HttpClient.Redirect.NEVER).build(), URI.create("https://api.vietqr.io"));
    }

    VietQrTaxLookupClient(ObjectMapper mapper, HttpClient http, URI base) {
        this.mapper = mapper;
        this.http = http;
        this.base = base;
    }

    public Business findBusiness(String input) {
        // Chuẩn hóa đầu vào rỗng và bỏ khoảng trắng hai đầu.
        String code = input == null ? "" : input.strip();
        // Chỉ gọi VietQR với MST doanh nghiệp hoặc chi nhánh.
        if (!TaxInvoiceService.BUSINESS_TAX_CODE.matcher(code).matches()) {
            // Trả 400 nếu mã nhập không thuộc hai dạng dùng để tra cứu.
            throw error(400, "Nhập mã số thuế doanh nghiệp 10 số hoặc mã chi nhánh 13 số để tra cứu.");
        }
        // Đưa mã chi nhánh về dạng chuẩn trước khi ghép đường dẫn.
        code = TaxInvoiceService.normalizeTaxCode(code);
        // Ghép mã vào endpoint /v2/business/{taxCode}.
        var request = HttpRequest.newBuilder(base.resolve("/v2/business/" + code))
                // Dùng GET, yêu cầu phản hồi JSON và áp dụng thời gian chờ.
                .timeout(TIMEOUT).header("Accept", "application/json").GET().build();
        // Gửi HTTP từ backend và lấy phản hồi VietQR.
        var response = send(request);
        // HTTP 404 cho biết VietQR chưa tìm thấy đơn vị theo mã này.
        if (response.statusCode() == 404) {
            throw error(404, "Không tìm thấy đơn vị theo mã số thuế này. Hãy kiểm tra lại mã.");
        }
        // HTTP 400 cho biết VietQR không nhận diện mã đã gửi.
        if (response.statusCode() == 400) {
            throw error(400, "VietQR không nhận diện mã số thuế này. Hãy kiểm tra lại mã.");
        }
        // Kiểm tra HTTP và đọc nội dung JSON trước khi xét mã kết quả nghiệp vụ.
        var body = responseJson(response);
        // Đọc code trong JSON của VietQR, tách biệt với mã trạng thái HTTP.
        switch (body.path("code").asText()) {
            // Mã 51 được chuyển thành lỗi đầu vào của trường MST.
            case "51" -> throw error(400, "VietQR không nhận diện mã số thuế này. Hãy kiểm tra lại mã.");
            // Mã 52 được chuyển thành lỗi không tìm thấy đơn vị.
            case "52" -> throw error(404, "Không tìm thấy đơn vị theo mã số thuế này. Hãy kiểm tra lại mã.");
            // Mã 00 cho phép tiếp tục lấy thông tin doanh nghiệp.
            case "00" -> { }
            // Với mã chưa xử lý, báo dịch vụ tra cứu chưa sẵn sàng.
            default -> throw unavailable();
        }
        // Lấy đối tượng doanh nghiệp từ thuộc tính data.
        var business = body.path("data");
        // Chuẩn hóa MST VietQR trả về để đối chiếu cả phần chi nhánh.
        String registeredCode = TaxInvoiceService.normalizeTaxCode(business.path("id").asText().strip());
        // Lấy tên đăng ký của đơn vị và bỏ khoảng trắng hai đầu.
        String name = business.path("name").asText().strip();
        // Lấy địa chỉ đăng ký từ dữ liệu doanh nghiệp.
        String address = business.path("address").asText().strip();
        // Đòi hỏi mã khớp và tên, địa chỉ đủ thông tin, nằm trong giới hạn của form.
        if (!code.equals(registeredCode) || name.isBlank() || address.isBlank() || name.length() > 200 || address.length() > 2000) {
            // Trả lỗi 502 khi dữ liệu nhà cung cấp chưa dùng được, lễ tân có thể nhập tay.
            throw error(502, "Thông tin từ VietQR không khớp mã đã nhập hoặc chưa đầy đủ. Bạn có thể nhập thủ công.");
        }
        // Trả ba giá trị đã kiểm tra về controller rồi đến callback onFound trên frontend.
        return new Business(code, name, address);
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            // Gửi yêu cầu qua HttpClient và đọc nội dung trả về dưới dạng chuỗi.
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (HttpTimeoutException failure) {
            // Trả lỗi 504 nếu VietQR không phản hồi trong thời gian cho phép.
            throw error(504, "Tra cứu mã số thuế quá thời gian chờ. Hãy thử lại hoặc nhập thông tin thủ công.");
        } catch (IOException failure) {
            throw unavailable();
        }
    }

    private JsonNode responseJson(HttpResponse<String> response) {
        // Nhận diện trường hợp VietQR giới hạn lượt tra cứu.
        if (response.statusCode() == 429) {
            // Frontend nhận thông báo để lễ tân có thể thử lại hoặc nhập tay.
            throw error(503, "Dịch vụ tra cứu đang giới hạn lượt gọi. Hãy thử lại sau hoặc nhập thông tin thủ công.");
        }
        if (response.statusCode() != 200) throw unavailable();
        JsonNode result;
        try {
            // Parse phần body thành JSON để đọc code và data.
            result = mapper.readTree(response.body());
        } catch (RuntimeException failure) {
            throw unavailable();
        }
        if (result == null || !result.isObject()) throw unavailable();
        return result;
    }

    private static AuthFailure unavailable() {
        return error(502, "Chưa kết nối được dịch vụ tra cứu mã số thuế. Hãy thử lại hoặc nhập thông tin thủ công.");
    }

    private static AuthFailure error(int status, String message) {
        return new AuthFailure(status, "taxCode", message);
    }
}
