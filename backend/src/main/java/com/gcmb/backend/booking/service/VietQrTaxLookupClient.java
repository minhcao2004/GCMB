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
    public record Business(String taxCode, String buyerName, String buyerAddress) {}

    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final URI base;

    @Autowired
    public VietQrTaxLookupClient(ObjectMapper mapper) {
        this(mapper, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build(), URI.create("https://api.vietqr.io"));
    }

    VietQrTaxLookupClient(ObjectMapper mapper, HttpClient http, URI base) {
        this.mapper = mapper;
        this.http = http;
        this.base = base;
    }

    public Business findBusiness(String input) {
        String code = input == null ? "" : input.strip();
        if (!TaxInvoiceService.BUSINESS_TAX_CODE.matcher(code).matches()) {
            throw error(400, "Nhập mã số thuế doanh nghiệp 10 số hoặc mã chi nhánh 13 số để tra cứu.");
        }
        code = TaxInvoiceService.normalizeTaxCode(code);
        var request = HttpRequest.newBuilder(base.resolve("/v2/business/" + code))
                .timeout(TIMEOUT).header("Accept", "application/json").GET().build();
        var response = send(request);
        if (response.statusCode() == 404) {
            throw error(404, "Không tìm thấy đơn vị theo mã số thuế này. Hãy kiểm tra lại mã.");
        }
        if (response.statusCode() == 400) {
            throw error(400, "VietQR không nhận diện mã số thuế này. Hãy kiểm tra lại mã.");
        }
        var body = responseJson(response);
        switch (body.path("code").asText()) {
            case "51" -> throw error(400, "VietQR không nhận diện mã số thuế này. Hãy kiểm tra lại mã.");
            case "52" -> throw error(404, "Không tìm thấy đơn vị theo mã số thuế này. Hãy kiểm tra lại mã.");
            case "00" -> { }
            default -> throw unavailable();
        }
        var business = body.path("data");
        String registeredCode = TaxInvoiceService.normalizeTaxCode(business.path("id").asText().strip());
        String name = business.path("name").asText().strip();
        String address = business.path("address").asText().strip();
        if (!code.equals(registeredCode) || name.isBlank() || address.isBlank() || name.length() > 200 || address.length() > 2000) {
            throw error(502, "Thông tin từ VietQR không khớp mã đã nhập hoặc chưa đầy đủ. Bạn có thể nhập thủ công.");
        }
        return new Business(code, name, address);
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw unavailable();
        } catch (HttpTimeoutException failure) {
            throw error(504, "Tra cứu mã số thuế quá thời gian chờ. Hãy thử lại hoặc nhập thông tin thủ công.");
        } catch (IOException failure) {
            throw unavailable();
        }
    }

    private JsonNode responseJson(HttpResponse<String> response) {
        if (response.statusCode() == 429) {
            throw error(503, "Dịch vụ tra cứu đang giới hạn lượt gọi. Hãy thử lại sau hoặc nhập thông tin thủ công.");
        }
        if (response.statusCode() != 200) throw unavailable();
        JsonNode result;
        try {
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
