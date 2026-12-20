package com.gcmb.backend.booking.service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

final class SePayEInvoiceClient {
    private static final Duration API_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration TOKEN_TIMEOUT = Duration.ofSeconds(25);
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofSeconds(45);
    private static final Set<Integer> DOCUMENT_REDIRECTS = Set.of(301, 302, 303, 307, 308);
    private static final String REFERENCE_PATTERN = "[A-Za-z0-9-]{1,100}";

    static final class UnsupportedIssuer extends MeInvoiceClient.Failure {
        UnsupportedIssuer(String message) { super(false, message); }
    }

    static final class AccountDetailsUnavailable extends MeInvoiceClient.Failure {
        AccountDetailsUnavailable(String message) { super(false, message); }
    }

    static final class InvoiceLookupNotFound extends MeInvoiceClient.Failure {
        InvoiceLookupNotFound(String message) { super(false, message); }
    }

    private static final class ExpiredSession extends MeInvoiceClient.Failure {
        ExpiredSession(String message) { super(false, message); }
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
        var account = get("/provider-accounts/" + settings.sePayAccountId, "kiểm tra tài khoản phát hành");
        if (!settings.sePayAccountId.equalsIgnoreCase(account.path("id").asText()) || !account.path("active").asBoolean()) {
            throw new MeInvoiceClient.Failure(false, "Tài khoản nhà cung cấp SePay eInvoice chưa hoạt động.");
        }
        String issuingProvider = account.path("provider").asText().trim();
        if (issuingProvider.isEmpty()) {
            throw new UnsupportedIssuer("SePay chưa trả thông tin nhà phát hành của tài khoản đã cấu hình.");
        }
        if (!settings.sandbox() && "matbao".equalsIgnoreCase(issuingProvider)) {
            throw new UnsupportedIssuer("Mắt Bão Invoice qua SePay hiện chỉ được dùng cho demo Sandbox trong GCMB.");
        }
        return account;
    }

    String publish(Map<String,Object> invoice) {
        if (templates().stream().noneMatch(template -> invoice.get("InvSeries").equals(template.get("InvSeries")))) {
            throw new MeInvoiceClient.Failure(false, "Ký hiệu GTGT đã chọn không còn khả dụng trên SePay eInvoice.");
        }
        String authorization = "Bearer " + accessToken();
        //truyền nội dung hóa đơn cho SePay.
        var data = request("POST", "/invoices/create", authorization, createBody(invoice), true,
                API_TIMEOUT, "gửi yêu cầu phát hành");
                //SePay đã tiếp nhận yêu cầu và trả tracking_code. Backend lưu mã này, đặt trạng thái chờ rồi trả kết quả cho React.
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
        return get("/invoices/create/check/" + reference(tracking), "tra cứu trạng thái phát hành");
    }

    JsonNode invoice(String reference) {
        return get("/invoices/" + reference(reference), "tra cứu hóa đơn");
    }

    Map<String,String> emailStatus(String reference, String recipient) {
        var rows = get("/email-logs?per_page=100&reference_code=" + reference(reference), "tra cứu lịch sử email").path("items");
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

    byte[] download(String tracking, String type, String downloadUrl) {
        if (!Set.of("pdf", "xml").contains(type)) throw failure(false);
        URI link = settings.sandbox() ? sandboxDocumentUri(downloadUrl, type) : null;
        if (link != null) {
            try {
                return downloadSandboxDocument(link, type);
            } catch (IOException | MeInvoiceClient.Failure ignored) {
                // An unavailable or invalid partner file can still be served by SePay's download API.
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                throw new MeInvoiceClient.Failure(false, "Tải tệp hóa đơn SePay eInvoice bị gián đoạn.");
            }
        }
        var data = get("/invoices/" + reference(tracking) + "/download?type=" + type,
                "tải tệp " + type.toUpperCase(Locale.ROOT), DOWNLOAD_TIMEOUT);
        try {
            if (!type.equals(data.path("file_type").asText())) throw failure(false);
            return verifyDocument(Base64.getDecoder().decode(data.path("content").asText()), type);
        } catch (IllegalArgumentException error) {
            throw failure(false);
        }
    }

    private byte[] downloadSandboxDocument(URI link, String type) throws IOException, InterruptedException {
        var response = requestDocument(link, type);
        if (DOCUMENT_REDIRECTS.contains(response.statusCode())) {
            URI redirected;
            try {
                redirected = sandboxDocumentUri(link.resolve(response.headers().firstValue("Location").orElse("")).toString(), type);
            } catch (IllegalArgumentException error) {
                throw failure(false);
            }
            if (redirected == null || redirected.equals(link)) throw failure(false);
            response = requestDocument(redirected, type);
        }
        if (response.statusCode() != 200) throw failure(false);
        return verifyDocument(response.body(), type);
    }

    private HttpResponse<byte[]> requestDocument(URI link, String type) throws IOException, InterruptedException {
        // The client does not follow redirects. Each partner URL is checked before requesting it.
        return http.send(HttpRequest.newBuilder(link).timeout(DOWNLOAD_TIMEOUT)
            .header("Accept", "pdf".equals(type) ? "application/pdf" : "application/xml, text/xml")
            .GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private URI sandboxDocumentUri(String value, String type) {
        if (value == null || value.isBlank()) return null;
        try {
            URI link = URI.create(value);
            if (!"https".equalsIgnoreCase(link.getScheme()) || link.getHost() == null || link.getUserInfo() != null
                    || link.getFragment() != null || (link.getPort() != -1 && link.getPort() != 443)) return null;
            String host = link.getHost().toLowerCase(Locale.ROOT);
            String path = link.getRawPath();
            if ("beta-portalv2.mifi.vn".equals(host)
                    && ("pdf".equals(type) ? "/DownloadPDFCA.aspx" : "/DownloadXml.aspx").equalsIgnoreCase(path)) return link;
            if ("demo.matbao.in".equals(host) && "pdf".equals(type) && "/api/ViewInvTemplate.aspx".equalsIgnoreCase(path)) {
                return link;
            }
        } catch (IllegalArgumentException ignored) {
            // The SePay API remains available for invoices without a supported partner link.
        }
        return null;
    }

    private byte[] verifyDocument(byte[] file, String type) {
        if (file.length == 0 || ("pdf".equals(type) && !new String(file, 0, Math.min(file.length, 5),
                StandardCharsets.US_ASCII).equals("%PDF-"))) throw failure(false);
        if ("xml".equals(type)) verifyInvoiceXml(file);
        return file;
    }

    private void verifyInvoiceXml(byte[] file) {
        var factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        try {
            var reader = factory.createXMLStreamReader(new ByteArrayInputStream(file));
            try {
                if (reader.nextTag() != XMLStreamConstants.START_ELEMENT || "html".equalsIgnoreCase(reader.getLocalName())) {
                    throw new XMLStreamException("Expected invoice XML");
                }
                while (reader.hasNext()) reader.next();
            } finally {
                reader.close();
            }
        } catch (XMLStreamException error) {
            throw new MeInvoiceClient.Failure(false, "Tệp XML hóa đơn từ SePay không hợp lệ. Hãy thử tải lại.");
        }
    }

    private JsonNode get(String path, String action) {
        return get(path, action, API_TIMEOUT);
    }

    private JsonNode get(String path, String action, Duration timeout) {
        String authorization = "Bearer " + accessToken();
        try {
            return request("GET", path, authorization, null, false, timeout, action);
        } catch (ExpiredSession ignored) {
            return request("GET", path, "Bearer " + accessToken(), null, false, timeout, action);
        }
    }

    private synchronized String accessToken() {
        if (Instant.now().isBefore(tokenExpiry)) return token;
        String basic = Base64.getEncoder().encodeToString((settings.sePayClientId + ":" + settings.sePayClientSecret)
                .getBytes(StandardCharsets.UTF_8));
        var data = request("POST", "/token", "Basic " + basic, null, false, TOKEN_TIMEOUT, "lấy token xác thực");
        String value = data.path("access_token").asText();
        if (value.isBlank()) throw new MeInvoiceClient.Failure(false, "Phản hồi lấy token của SePay eInvoice thiếu mã xác thực.");
        token = value;
        tokenExpiry = Instant.now().plusSeconds(Math.max(0, data.path("expires_in").asLong(0) - 60));
        return token;
    }
// hàm nhận 
    private JsonNode request(String method, String path, String authorization, Object body, boolean publication,
                             Duration timeout, String action) {
        var call = HttpRequest.newBuilder(base.resolve("/v1" + path)).timeout(timeout)
                .header("Authorization", authorization).header("Accept", "application/json");
        if (body == null) call.method(method, HttpRequest.BodyPublishers.noBody());
        else call.header("Content-Type", "application/json").method(method,
                HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
        HttpResponse<String> response;
        try {
        // hàm gửi dữ liệu sang sepay và nhận dữ liệu từ sepay.
            response = http.send(call.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw requestFailure(publication, "Kết nối SePay eInvoice bị gián đoạn khi " + action + ".");
        } catch (HttpTimeoutException error) {
            throw requestFailure(publication, "Quá thời gian chờ SePay eInvoice khi " + action + ".");
        } catch (java.io.IOException error) {
            throw requestFailure(publication, "Không kết nối được SePay eInvoice khi " + action + ".");
        }
        int status = response.statusCode();
        if (status == 401) {
            String message = "SePay eInvoice từ chối xác thực khi " + action + ". Kiểm tra thông tin API và môi trường.";
            if (!authorization.startsWith("Bearer ")) throw new MeInvoiceClient.Failure(false, message);
            synchronized (this) {
                if (authorization.equals("Bearer " + token)) tokenExpiry = Instant.EPOCH;
            }
            throw new ExpiredSession(message);
        }
        if (status == 404 && !publication) {
            String message = "SePay eInvoice chưa tìm thấy dữ liệu khi " + action + " (HTTP 404).";
            if ("GET".equals(method) && path.matches("/invoices/(?:create/check/)?" + REFERENCE_PATTERN)) {
                throw new InvoiceLookupNotFound(message);
            }
            throw new MeInvoiceClient.Failure(false, message);
        }
        if (status < 200 || status >= 300) {
            boolean uncertain = publication && (status == 408 || status == 409 || status >= 500);
            String code = errorCode(response.body());
            String message = "SePay eInvoice trả lỗi HTTP " + status + " khi " + action + "."
                    + (code.isEmpty() ? "" : " Mã SePay " + code + ".");
            if (status >= 500) {
                message += response.headers().firstValue("CF-Ray").filter(value -> value.matches("[a-zA-Z0-9-]{1,70}"))
                    .map(value -> " Mã tra cứu " + value + ".").orElse("");
                if (path.startsWith("/provider-accounts/") && "GET_EINVOICE_PROVIDER_ACCOUNT_FAIL".equals(code)) {
                    throw new AccountDetailsUnavailable(message);
                }
            }
            throw requestFailure(uncertain, message);
        }
        JsonNode root;
        try {
            root = mapper.readTree(response.body());
        } catch (RuntimeException error) {
            throw requestFailure(publication, "SePay eInvoice trả phản hồi không hợp lệ khi " + action + ".");
        }
        if (root == null || !root.path("data").isObject() || (root.has("success") && !root.path("success").asBoolean())) {
            String code = errorCode(response.body());
            throw requestFailure(publication, "SePay eInvoice trả phản hồi không hợp lệ khi " + action + "."
                    + (code.isEmpty() ? "" : " Mã SePay " + code + "."));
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
        return value.matches(REFERENCE_PATTERN);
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

    private static MeInvoiceClient.Failure requestFailure(boolean uncertain, String message) {
        return new MeInvoiceClient.Failure(uncertain, uncertain
                ? message + " Chưa xác định kết quả phát hành. Tra cứu trước khi xử lý tiếp."
                : message);
    }
}
