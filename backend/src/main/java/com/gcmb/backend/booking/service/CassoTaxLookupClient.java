package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class CassoTaxLookupClient {
    public record Business(String taxCode, String buyerName, String buyerAddress) {}
    private record Token(String value, Instant refreshAt) {}

    private static final Duration TIMEOUT = Duration.ofSeconds(6);
    private final ObjectMapper mapper;
    private final String appId;
    private final String appSecret;
    private final HttpClient http;
    private final URI base;
    private Token token;

    @Autowired
    public CassoTaxLookupClient(ObjectMapper mapper, @Value("${CASSO_APP_ID:}") String appId,
                                @Value("${CASSO_APP_SECRET:}") String appSecret) {
        this(mapper, appId, appSecret, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build(), URI.create("https://openapi.casso.vn"));
    }

    CassoTaxLookupClient(ObjectMapper mapper, String appId, String appSecret, HttpClient http, URI base) {
        this.mapper = mapper;
        this.appId = appId;
        this.appSecret = appSecret;
        this.http = http;
        this.base = base;
    }

    public Business findBusiness(String input) {
        String code = input == null ? "" : input.strip();
        if (!TaxInvoiceService.BUSINESS_TAX_CODE.matcher(code).matches()) {
            throw error(400, "Nhập mã số thuế doanh nghiệp 10 số hoặc mã chi nhánh 13 số để tra cứu.");
        }
        code = TaxInvoiceService.normalizeTaxCode(code);
        if (appId.isBlank() || appSecret.isBlank()) {
            throw error(503, "Chưa cấu hình tra cứu mã số thuế. Bạn có thể nhập thông tin thủ công.");
        }

        Token current = token(null);
        var response = lookup(code, current);
        if (response.statusCode() == 401) response = lookup(code, token(current));
        if (response.statusCode() == 404) {
            throw error(404, "Không tìm thấy đơn vị theo mã số thuế này. Hãy kiểm tra lại mã.");
        }
        if (response.statusCode() == 400) {
            throw error(400, "Casso không nhận diện mã số thuế này. Hãy kiểm tra lại mã.");
        }
        var business = responseJson(response).path("business");
        String registeredCode = TaxInvoiceService.normalizeTaxCode(business.path("taxCode").asText().strip());
        String name = business.path("name").asText().strip();
        String address = business.path("address").asText().strip();
        if (!code.equals(registeredCode) || name.isBlank() || address.isBlank() || name.length() > 200 || address.length() > 2000) {
            throw error(502, "Casso chưa trả đủ thông tin đơn vị khớp với mã đã nhập. Bạn có thể nhập thủ công.");
        }
        return new Business(code, name, address);
    }

    private HttpResponse<String> lookup(String code, Token access) {
        return send(request("/idkit/v1/business/" + code).header("Authorization", "Bearer " + access.value()).GET().build());
    }

    private synchronized Token token(Token rejected) {
        if (token != null && token != rejected && Instant.now().isBefore(token.refreshAt())) return token;
        var json = mapper.writeValueAsString(Map.of("app_id", appId, "app_secret", appSecret));
        var response = send(request("/oauth/token").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build());
        var data = responseJson(response);
        String value = data.path("access_token").asText();
        if (!value.matches("[A-Za-z0-9._~-]+")) throw unavailable();
        long validFor = Math.max(0, Math.min(data.path("expires_in").asLong(0), 900) - 15);
        token = new Token(value, Instant.now().plusSeconds(validFor));
        return token;
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(base.resolve(path)).timeout(TIMEOUT).header("Accept", "application/json");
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
