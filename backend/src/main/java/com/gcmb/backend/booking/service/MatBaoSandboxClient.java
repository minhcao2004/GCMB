package com.gcmb.backend.booking.service;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Adapter for the public Mắt Bão demo Proxy API. No production endpoint is supported. */
final class MatBaoSandboxClient {
    private static final String HOST = "https://demo-api-hddt.matbao.in:11443";
    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final String FORM = "1";
    private final String taxCode;
    private final String username;
    private final String password;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final String recipient;

    MatBaoSandboxClient(String taxCode, String username, String password, ObjectMapper mapper,
                        HttpClient http, String recipient) {
        if (http.followRedirects() != HttpClient.Redirect.NEVER) {
            throw new IllegalArgumentException("Mắt Bão Sandbox HTTP redirects must be disabled.");
        }
        this.taxCode = taxCode;
        this.username = username;
        this.password = password;
        this.mapper = mapper;
        this.http = http;
        this.recipient = recipient;
    }

    List<Map<String, Object>> templates(int year) {
        if (year < 2000 || year > 9999) throw failure(false);
        JsonNode data = success(request("GET", "/api/invoice/templates?year=" + year, null, token(), false), false);
        if (!data.isArray()) throw failure(false);
        Map<String, Map<String, Object>> templates = new LinkedHashMap<>();
        for (JsonNode template : data) {
            String series = text(template, "khhDon");
            if (FORM.equals(text(template, "khmshDon")) && validSeries(series)
                    && template.path("cLai").asInt(1) > 0) {
                String name = text(template, "thDon");
                templates.putIfAbsent(series, Map.of("InvSeries", series, "TemplateName",
                    name.isBlank() ? "Mẫu GTGT Mắt Bão Sandbox" : name));
            }
        }
        return List.copyOf(templates.values());
    }

    Map<String, Object> publish(Map<String, Object> payload) {
        Map<String, Object> demoInvoice = invoice(payload);
        JsonNode items = success(request("POST", "/api/invoice/create-invoice", List.of(demoInvoice), token(), true), true);
        if (!items.isArray() || items.size() != 1) throw failure(true);
        JsonNode result = success(items.get(0), true);
        String series = demoInvoice.get("KHHDon").toString();
        String ref = demoInvoice.get("MTChieu").toString();
        if (!matchesInvoice(result, ref, series)) throw failure(true);
        return normalized(result, true);
    }

    Map<String, Object> status(String ref, String series, LocalDate date) {
        if (!validSeries(series) || date == null) throw failure(false);
        String providerRef = demoReference(ref);
        Map<String, Object> query = Map.of("KHMSHDon", FORM, "KHHDon", series, "SHDon", 0,
            "TNLap", date.toString(), "DNLap", date.toString(), "LoaiHDon", -1, "TThaiHDon", -1, "TTKhachHang", providerRef);
        JsonNode data = success(request("POST", "/api/invoice/invoice-detail", query, token(), false), false);
        if (!data.isArray()) throw failure(false);
        JsonNode match = null;
        for (JsonNode row : data) {
            if (matchesInvoice(row, providerRef, series)) {
                if (match != null) throw failure(true);
                match = row;
            }
        }
        return match == null ? Map.of() : normalized(match, true);
    }

    byte[] pdf(String transactionId, String lookupCode) {
        if (transactionId == null || transactionId.isBlank() || lookupCode == null || lookupCode.isBlank()) {
            throw failure(false);
        }
        JsonNode data = success(request("POST", "/api/invoice/download-invoice",
            Map.of("MaTraCuu", lookupCode, "MaSoHDon", transactionId), token(), false), false);
        String encoded = text(data, "data_PDF_Base64");
        try {
            byte[] pdf = Base64.getDecoder().decode(encoded);
            if (pdf.length < 5 || pdf[0] != '%' || pdf[1] != 'P' || pdf[2] != 'D' || pdf[3] != 'F' || pdf[4] != '-') {
                throw failure(false);
            }
            return pdf;
        } catch (IllegalArgumentException exception) {
            throw failure(false);
        }
    }

    private Map<String, Object> invoice(Map<String, Object> payload) {
        String series = string(payload.get("InvSeries"));
        String buyerEmail = string(payload.get("BuyerEmail")).trim();
        if (!validSeries(series) || recipient == null || recipient.isBlank() || !recipient.equalsIgnoreCase(buyerEmail)) {
            throw failure(false);
        }
        String reference = demoReference(string(payload.get("RefID")));
        LocalDate date;
        try {
            date = LocalDate.parse(string(payload.get("InvDate")));
        } catch (java.time.DateTimeException exception) {
            throw failure(false);
        }
        var details = new ArrayList<Map<String, Object>>();
        if (!(payload.get("InvoiceDetail") instanceof List<?> lines) || lines.isEmpty()) throw failure(false);
        for (Object item : lines) {
            if (!(item instanceof Map<?, ?> line)) throw failure(false);
            details.add(demoLine(line, details.size() + 1));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("KHMSHDon", FORM);
        data.put("KHHDon", series);
        data.put("MaTraCuu", reference);
        data.put("MTChieu", reference);
        data.put("KTraMTChieuTrung", 1);
        data.put("NLap", date + "T00:00:00");
        data.put("LoaiHDon", 1);
        data.put("TCHDon", 0);
        data.put("LoaiTraHang", 0);
        data.put("DVTTe", 704);
        data.put("TGia", 1);
        data.put("HTTToan", "TM");
        data.put("GChu", "GCMB – KIỂM THỬ MẮT BÃO SANDBOX");
        data.put("NMua_Ten", "Khách thử GCMB");
        data.put("NMua_MST", "");
        data.put("NMua_DChi", "Địa chỉ kiểm thử");
        data.put("NMua_DCTDTu", recipient);
        data.put("NMua_HVTNMHang", "Khách thử GCMB");
        data.put("DSHHDVu", details);
        data.put("TTCKTMai", 0);
        data.put("TGTKhac", 0);
        data.put("TgThTien", amount(payload.get("TotalAmountWithoutVATOC")));
        data.put("TgTThue", amount(payload.get("TotalVATAmountOC")));
        BigDecimal total = amount(payload.get("TotalAmountOC"));
        data.put("TgTTTBSo", total);
        data.put("TgTTTBChu", InvoiceAmountWords.vnd(total));
        return data;
    }

    private Map<String, Object> demoLine(Map<?, ?> line, int ordinal) {
        BigDecimal net = amount(line.get("AmountWithoutVATOC"));
        BigDecimal vat = amount(line.get("VATAmountOC"));
        String rate = string(line.get("VATRateName"));
        if (!rate.matches("(?:0|5|8|10)%")) throw failure(false);
        return Map.ofEntries(Map.entry("TChat", 1), Map.entry("STT", ordinal),
            Map.entry("MHHDVu", "DEMO-" + ordinal), Map.entry("THHDVu", "Dịch vụ thử GCMB " + ordinal),
            Map.entry("DVTinh", "Lần"), Map.entry("SLuong", 1), Map.entry("DGia", net),
            Map.entry("ThTienChuaCK", net), Map.entry("TLCKhau", 0), Map.entry("STCKhau", 0),
            Map.entry("ThTien", net), Map.entry("TSuat", Integer.parseInt(rate.substring(0, rate.length() - 1))),
            Map.entry("TThue", vat), Map.entry("TgTien", net.add(vat)));
    }

    private Map<String, Object> normalized(JsonNode data, boolean uncertain) {
        String transaction = text(data, "maSoHDon");
        String lookup = text(data, "maTraCuu");
        String number = text(data, "shDon");
        String series = text(data, "khhDon");
        if (transaction.isBlank() || lookup.isBlank() || number.isBlank() || !validSeries(series)) throw failure(uncertain);
        return Map.of("TransactionID", transaction, "LookupCode", lookup, "InvNo", number, "InvSeries", series,
            "InvoiceCode", text(data, "mccqt"), "ProviderStatus", text(data, "tenTThaiHDon"));
    }

    private String token() {
        JsonNode root = request("POST", "/api/auth/login", Map.of("MST", taxCode, "TDNhap", username, "MKhau", password),
            null, false);
        String token = text(success(root, false), "accessToken");
        if (token.isBlank()) throw failure(false);
        return token;
    }

    private JsonNode request(String method, String path, Object body, String token, boolean mutatesInvoice) {
        try {
            var request = HttpRequest.newBuilder(URI.create(HOST + path)).timeout(TIMEOUT)
                .header("Accept", "application/json");
            if (token != null) request.header("Authorization", "Bearer " + token);
            if ("GET".equals(method)) request.GET();
            else request.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
            var response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
            int code = response.statusCode();
            if (code < 200 || code >= 300) {
                throw failure(mutatesInvoice && (code < 400 || code == 408 || code == 409 || code >= 500));
            }
            return mapper.readTree(response.body());
        } catch (MeInvoiceClient.Failure failure) {
            throw failure;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw failure(mutatesInvoice);
        } catch (Exception exception) {
            throw failure(mutatesInvoice);
        }
    }

    private static JsonNode success(JsonNode root, boolean uncertain) {
        if (root == null || !root.isObject() || !root.path("success").asBoolean(false)) throw failure(uncertain);
        return root.path("data");
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isTextual() || value.isNumber() ? value.asText() : "";
    }

    private static String string(Object value) {
        return Objects.toString(value, "");
    }

    private static boolean validSeries(String value) {
        return value != null && value.matches("[A-Z][0-9]{2}[A-Z0-9]{3}");
    }

    private static boolean matchesInvoice(JsonNode data, String ref, String series) {
        return series.equals(text(data, "khhDon"))
            && (ref.equals(text(data, "mtChieu")) || ref.equals(text(data, "maTraCuu")));
    }

    private static String demoReference(String ref) {
        try {
            UUID id = UUID.fromString(ref);
            // The shared demo tenant receives only a bounded derivative of the booking ID.
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(id.toString().getBytes(StandardCharsets.UTF_8));
            return "GZ" + HexFormat.of().withUpperCase().formatHex(hash, 0, 9);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        } catch (IllegalArgumentException exception) {
            throw failure(false);
        }
    }

    private static BigDecimal amount(Object value) {
        try {
            BigDecimal amount = new BigDecimal(string(value));
            if (amount.signum() < 0) throw failure(false);
            return amount;
        } catch (NumberFormatException exception) {
            throw failure(false);
        }
    }

    private static MeInvoiceClient.Failure failure(boolean uncertain) {
        return new MeInvoiceClient.Failure(uncertain, uncertain
            ? "Chưa xác định kết quả từ Mắt Bão Sandbox. Hãy tra cứu trước khi thử lại."
            : "Mắt Bão Sandbox chưa xử lý được yêu cầu. Kiểm tra tài khoản, mẫu và địa chỉ thử đã cấu hình.");
    }
}
