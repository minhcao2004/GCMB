package com.gcmb.backend.booking.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class SePayEInvoiceClient {
    private static final Duration API_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofSeconds(45);

    static final class UnsupportedIssuer extends MeInvoiceClient.Failure {
        UnsupportedIssuer(String message) { super(false, message); }
    }

    private final MeInvoiceSettings settings;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final URI base;
    private String token = "";
    private Instant tokenExpiry = Instant.EPOCH;

    SePayEInvoiceClient(MeInvoiceSettings settings, ObjectMapper mapper, HttpClient http, URI base) {
        this.settings = settings;
        this.mapper = mapper;
        this.http = http;
        this.base = base;
    }

    List<Map<String,Object>> templates() {
        var account = supportedAccount();
        String issuingProvider = account.path("provider").asText().trim();
        if (!settings.sandbox() && "matbao".equalsIgnoreCase(issuingProvider)) {
            throw new UnsupportedIssuer("Mắt Bão Invoice qua SePay hiện chỉ được dùng cho demo Sandbox trong GCMB.");
        }
        List<Map<String,Object>> result = new ArrayList<>();
        for (var template : account.path("templates")) {
            String series = template.path("invoice_series").asText();
            if ("1".equals(template.path("template_code").asText()) && !series.isBlank()) {
                result.add(Map.of("InvSeries", series, "IssuingProvider", issuingProvider,
                        "TemplateName", template.path("invoice_label").asText("Hóa đơn GTGT")));
            }
        }
        return result;
    }

    JsonNode supportedAccount() {
        var account = get("/provider-accounts/" + settings.sePayAccountId);
        if (!settings.sePayAccountId.equalsIgnoreCase(account.path("id").asText()) || !account.path("active").asBoolean()) {
            throw new MeInvoiceClient.Failure(false, "Tài khoản nhà cung cấp SePay eInvoice chưa hoạt động.");
        }
        String issuingProvider = account.path("provider").asText().trim();
        if (issuingProvider.isEmpty()) {
            throw new UnsupportedIssuer("SePay chưa trả thông tin nhà phát hành của tài khoản đã cấu hình.");
        }
        return account;
    }

    String publish(Map<String,Object> invoice) {
        if (templates().stream().noneMatch(template -> invoice.get("InvSeries").equals(template.get("InvSeries")))) {
            throw new MeInvoiceClient.Failure(false, "Ký hiệu GTGT đã chọn không còn khả dụng trên SePay eInvoice.");
        }
        String authorization = "Bearer " + accessToken();
        var data = request("POST", "/invoices/create", authorization, createBody(invoice), true, API_TIMEOUT);
        String tracking = data.path("tracking_code").asText();
        if (!validReference(tracking)) throw failure(true);
        return tracking;
    }

    @SuppressWarnings("unchecked")
    Map<String,Object> createBody(Map<String,Object> invoice) {
        var buyer = new LinkedHashMap<String,Object>();
        buyer.put("email", invoice.get("BuyerEmail"));
        buyer.put("address", invoice.get("BuyerAddress"));
        String code = Objects.toString(invoice.get("BuyerTaxCode"), "");
        boolean nationalId = code.matches("[0-9]{12}");
        String buyerName = invoice.get("BuyerLegalName").toString();
        buyer.put("name", buyerName);
        if (nationalId || code.isBlank()) {
            buyer.put("type", "personal");
            if (nationalId) buyer.put("national_id", code);
        } else {
            buyer.put("legal_name", buyerName);
            buyer.put("tax_code", code);
        }

        var items = new ArrayList<Map<String,Object>>();
        for (var line : (List<Map<String,Object>>) invoice.get("InvoiceDetail")) {
            var item = new LinkedHashMap<String,Object>();
            var quantity = MeInvoicePayload.decimal(line.get("Quantity")).stripTrailingZeros();
            // SePay accepts up to two fractional digits. A single service line preserves the settled amounts.
            boolean singleCharge = quantity.scale() > 2;
            item.put("line_number", line.get("LineNumber"));
            item.put("line_type", 1);
            item.put("item_code", "GCMB-" + line.get("LineNumber"));
            item.put("item_name", line.get("ItemName"));
            item.put("unit", singleCharge ? "Lượt" : Objects.toString(line.get("UnitName"), "Đơn vị"));
            item.put("quantity", singleCharge ? 1 : quantity);
            item.put("unit_price", line.get(singleCharge ? "AmountOC" : "UnitPrice"));
            item.put("before_discount_and_tax_amount", line.get("AmountOC"));
            item.put("discount_amount", line.get("DiscountAmountOC"));
            item.put("tax_rate", Integer.parseInt(line.get("VATRateName").toString().replace("%", "")));
            item.put("tax_amount", line.get("VATAmountOC"));
            items.add(item);
        }

        var body = new LinkedHashMap<String,Object>();
        body.put("template_code", "1");
        body.put("invoice_series", invoice.get("InvSeries"));
        body.put("issued_date", invoice.get("InvDate") + " 00:00:00");
        body.put("currency", "VND");
        body.put("payment_method", "TM/CK");
        body.put("provider_account_id", settings.sePayAccountId);
        body.put("reference_code", invoice.get("RefID"));
        body.put("is_draft", false);
        body.put("buyer", buyer);
        body.put("items", items);
        body.put("total_amount", invoice.get("TotalAmountOC"));
        return body;
    }

    JsonNode status(String tracking) {
        return get("/invoices/create/check/" + reference(tracking));
    }

    JsonNode invoice(String reference) {
        return get("/invoices/" + reference(reference));
    }

    Map<String,String> emailStatus(String reference, String recipient) {
        var rows = get("/email-logs?per_page=100&reference_code=" + reference(reference)).path("items");
        if (!rows.isArray()) throw failure(false);
        JsonNode latest = null;
        for (var row : rows) {
            if (reference.equals(row.path("reference_code").asText())
                    && recipient.equalsIgnoreCase(row.path("to_email").asText())
                    && (latest == null || row.path("created_at").asText().compareTo(latest.path("created_at").asText()) > 0)) {
                latest = row;
            }
        }
        if (latest == null) return Map.of("status", "not_found");
        return Map.of("status", latest.path("status").asText("unknown"), "sentAt", latest.path("sent_at").asText(""));
    }

    byte[] download(String tracking, String type) {
        if (!Set.of("pdf", "xml").contains(type)) throw failure(false);
        var data = request("GET", "/invoices/" + reference(tracking) + "/download?type=" + type,
                "Bearer " + accessToken(), null, false, DOWNLOAD_TIMEOUT);
        try {
            if (!type.equals(data.path("file_type").asText())) throw failure(false);
            byte[] file = Base64.getDecoder().decode(data.path("content").asText());
            if (file.length == 0 || ("pdf".equals(type) && !new String(file, 0, Math.min(file.length, 5),
                    StandardCharsets.US_ASCII).equals("%PDF-"))) throw failure(false);
            return file;
        } catch (IllegalArgumentException error) {
            throw failure(false);
        }
    }

    private JsonNode get(String path) {
        return request("GET", path, "Bearer " + accessToken(), null, false, API_TIMEOUT);
    }

    private synchronized String accessToken() {
        if (Instant.now().isBefore(tokenExpiry)) return token;
        String basic = Base64.getEncoder().encodeToString((settings.sePayClientId + ":" + settings.sePayClientSecret)
                .getBytes(StandardCharsets.UTF_8));
        var data = request("POST", "/token", "Basic " + basic, null, false, API_TIMEOUT);
        String value = data.path("access_token").asText();
        if (value.isBlank()) throw failure(false);
        token = value;
        tokenExpiry = Instant.now().plusSeconds(Math.max(0, data.path("expires_in").asLong(0) - 60));
        return token;
    }

    private JsonNode request(String method, String path, String authorization, Object body, boolean publication,
                             Duration timeout) {
        var call = HttpRequest.newBuilder(base.resolve("/v1" + path)).timeout(timeout)
                .header("Authorization", authorization).header("Accept", "application/json");
        if (body == null) call.method(method, HttpRequest.BodyPublishers.noBody());
        else call.header("Content-Type", "application/json").method(method,
                HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
        HttpResponse<String> response;
        try {
            response = http.send(call.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw failure(publication);
        } catch (java.io.IOException error) {
            throw failure(publication);
        }
        int status = response.statusCode();
        if (status == 401) {
            synchronized (this) { tokenExpiry = Instant.EPOCH; }
            throw new MeInvoiceClient.Failure(false, "SePay eInvoice từ chối xác thực. Kiểm tra thông tin API và môi trường.");
        }
        if (status == 404 && !publication) {
            throw new MeInvoiceClient.Failure(false, "SePay eInvoice chưa trả dữ liệu cho yêu cầu này.");
        }
        if (status < 200 || status >= 300) {
            boolean uncertain = publication && (status == 408 || status == 409 || status >= 500);
            var fallback = failure(uncertain);
            String code = errorCode(response.body());
            throw code.isEmpty() ? fallback : new MeInvoiceClient.Failure(uncertain, fallback.getMessage() + " Mã SePay " + code + ".");
        }
        JsonNode root;
        try {
            root = mapper.readTree(response.body());
        } catch (RuntimeException error) {
            throw failure(publication);
        }
        if (root == null || !root.path("data").isObject() || (root.has("success") && !root.path("success").asBoolean())) {
            throw failure(publication);
        }
        return root.path("data");
    }

    private String errorCode(String response) {
        try {
            String code = mapper.readTree(response).path("error").path("code").asText();
            return code.matches("[A-Z][A-Z0-9_]{1,59}") ? code : "";
        } catch (RuntimeException error) {
            return "";
        }
    }

    private static boolean validReference(String value) {
        return value.matches("[A-Za-z0-9-]{1,100}");
    }

    private static String reference(String value) {
        if (!validReference(value)) throw failure(false);
        return value;
    }

    private static MeInvoiceClient.Failure failure(boolean uncertain) {
        return new MeInvoiceClient.Failure(uncertain, uncertain
                ? "Chưa xác định kết quả từ SePay eInvoice. Tra cứu trước khi xử lý tiếp."
                : "Không lấy được kết quả từ SePay eInvoice. Kiểm tra kết nối, tài khoản và dữ liệu hóa đơn.");
    }
}
