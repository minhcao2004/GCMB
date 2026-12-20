package com.gcmb.backend.booking.service;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** MISA integration API, HSM SignType2. No automatic retry of invoice publishing. */
@Component
public class MeInvoiceClient {
    private final MeInvoiceSettings settings;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final URI base;
    private final SePayEInvoiceClient sePay;

    @org.springframework.beans.factory.annotation.Autowired
    public MeInvoiceClient(MeInvoiceSettings settings, ObjectMapper mapper) {
        this(settings,mapper,HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER).build(),settings.endpoint());
    }
    MeInvoiceClient(MeInvoiceSettings settings,ObjectMapper mapper,HttpClient http,URI base) {
        this.settings=settings;this.mapper=mapper;this.http=http;this.base=base;
        this.sePay = settings.sePay() ? new SePayEInvoiceClient(settings, mapper, http, URI.create(settings.sandbox()
            ? "https://einvoice-api-sandbox.sepay.vn" : "https://einvoice-api.sepay.vn")) : null;
    }

    public static class Failure extends RuntimeException {
        final boolean uncertain;
        Failure(boolean uncertain) { super(uncertain
            ?"Chưa xác định kết quả từ MISA. Hãy tra cứu trạng thái trước khi thử lại."
            :"MISA từ chối yêu cầu. Kiểm tra tài khoản, ký hiệu và thông tin hóa đơn.");this.uncertain=uncertain; }
        Failure(boolean uncertain, String message) { super(message); this.uncertain=uncertain; }
    }

    List<Map<String,Object>> templates() {
        if (sePay != null) return sePay.templates();
        if(settings.mock()) return List.of(Map.of("InvSeries","MOCK-2026","TemplateName","Mẫu mô phỏng - không có giá trị hóa đơn thuế"));
        var response=send("GET","/templates?invoiceWithCode=true&ticket=false",null);
        return maps(decode(property(response,"data")));
    }

    Map<String,Object> publish(Map<String,Object> payload) {
        String ref=payload.get("RefID").toString();
        if(settings.mock()) return Map.of("RefID",ref,"TransactionID","MOCK-"+ref,
            "InvNo","MOCK-"+ref.substring(0,8),"InvSeries",payload.get("InvSeries"),"mock",true);
        var root=send("POST","",Map.of("SignType",2,"InvoiceData",List.of(providerInvoiceData(payload))));
        var matches=maps(decode(property(root,"publishInvoiceResult"))).stream()
            .filter(item->ref.equals(Objects.toString(item.get("RefID"),""))).toList();
        if(matches.size()!=1) throw new Failure(true);
        var result=matches.get(0);
        if(!Objects.toString(result.get("ErrorCode"),"").isBlank()) throw new Failure(true);
        if(Objects.toString(result.get("TransactionID"),"").isBlank()
                || Objects.toString(result.get("InvNo"),"").isBlank()) throw new Failure(true);
        return result;
    }

    // Gửi dữ liệu hóa đơn qua POST /v1/invoices/create và trả mã tracking_code để tra cứu kết quả.
    String publishSePay(Map<String,Object> payload) { return sePay.publish(payload); }

    // Đọc tài khoản phát hành đã cấu hình. Nếu tài khoản ngừng hoạt động hoặc không được hỗ trợ, hàm ném lỗi.
    void requireSePayAccount() { sePay.supportedAccount(); }

    // Dùng tracking_code do SePay cấp để tra trạng thái của lần phát hành và trả kết quả dưới dạng JSON.
    JsonNode sePayStatus(String tracking) { return sePay.status(tracking); }

    // Tra chi tiết hóa đơn bằng reference_code mà GCMB đã gửi cho SePay (UUID của booking).
    JsonNode sePayInvoice(String reference) { return sePay.invoice(reference); }

    // Đọc lịch sử email, chọn lượt gửi mới nhất khớp mã tham chiếu và địa chỉ người nhận.
    Map<String,String> sePayEmailStatus(String reference, String recipient) { return sePay.emailStatus(reference, recipient); }

    // Tải nội dung PDF/XML dưới dạng byte[]. Trong Sandbox, ưu tiên đường dẫn tệp hợp lệ do SePay trả về.
    byte[] sePayFile(String tracking, String type, String downloadUrl) {
        return sePay.download(tracking, type, downloadUrl);
    }

    int sendEmail(String transaction, String recipientName, String recipientEmail) {
        var recipient = Map.of("TransactionID", transaction, "ReceiverName", recipientName, "ReceiverEmail", recipientEmail);
        var root = request("POST", "/sendemail", Map.of("SendEmailDatas", List.of(recipient),
            "IsInvoiceCode", true, "IsInvoiceCalculatingMachine", false));
        // MISA may report a successful individual send with success=false on the enclosing batch.
        var result = transactionRow(root, transaction);
        int status = property(result, "SendEmailStatus").asInt(-1);
        if (status < 0 || status > 4 || (status != 2 && !property(result, "ErrorCode").asText("").isBlank())) {
            throw new Failure(true);
        }
        return status;
    }

    boolean emailSent(String transaction) {
        var root = send("POST", "/status?invoiceWithCode=true&invoiceCalcu=false&inputType=1", List.of(transaction));
        var sent = property(transactionRow(root, transaction), "IsSentEmail");
        if (!sent.isBoolean()) throw new Failure(true);
        return sent.asBoolean();
    }

    private JsonNode transactionRow(JsonNode root, String transaction) {
        var rows = decode(property(root, "data"));
        if (!rows.isArray()) throw new Failure(true);
        JsonNode match = null;
        for (var row : rows) {
            if (transaction.equals(property(row, "TransactionID").asText(""))) {
                if (match != null) throw new Failure(true);
                match = row;
            }
        }
        if (match == null) throw new Failure(true);
        return match;
    }

    String view(String transaction) {
        return invoiceUrl(send("POST", "/publishview", List.of(transaction)));
    }

    String templatePreview(Map<String,Object> payload) {
        return invoiceUrl(send("POST", "/unpublishview", providerInvoiceData(payload)));
    }

    private Map<String,Object> providerInvoiceData(Map<String,Object> payload) {
        var data = new LinkedHashMap<>(payload);
        if (data.containsKey("InvoiceDetail")) data.put("OriginalInvoiceDetail", data.remove("InvoiceDetail"));
        return data;
    }

    private String invoiceUrl(JsonNode root) {
        String result = property(root, "data").asText("");
        try {
            var uri = URI.create(result);
            String host = Objects.toString(uri.getHost(), "").toLowerCase(Locale.ROOT);
            if (!"https".equals(uri.getScheme()) || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)
                || !(host.equals("meinvoice.vn") || host.endsWith(".meinvoice.vn"))) {
                throw new Failure(false);
            }
        } catch(IllegalArgumentException error) { throw new Failure(false); }
        return result;
    }

    private JsonNode send(String method,String path,Object body) {
        var root = request(method, path, body);
        if (!property(root, "success").asBoolean(false)) {
            // Reconcile an uncertain operation by RefID before any resubmission.
            throw new Failure(true);
        }
        return root;
    }

    private JsonNode request(String method, String path, Object body) {
        settings.requireReady();
        try {
            var request=HttpRequest.newBuilder(URI.create(base.toString()+path)).timeout(Duration.ofSeconds(45))
                .header("Authorization","Bearer "+settings.token).header("Content-Type","application/json");
            if("GET".equals(method)) request.GET();
            else request.POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
            var response=http.send(request.build(),HttpResponse.BodyHandlers.ofString());
            if(response.statusCode()<200 || response.statusCode()>=300)
                throw new Failure(response.statusCode()>=500 || response.statusCode()==408);
            var root=mapper.readTree(response.body());
            if (root == null || !root.isObject()) throw new Failure(true);
            return root;
        } catch(Failure failure) { throw failure; }
        catch(InterruptedException error) { Thread.currentThread().interrupt();throw new Failure(true); }
        catch(Exception error) { throw new Failure(true); }
    }

    private JsonNode decode(JsonNode node) {
        if(node.isTextual()) { try {return mapper.readTree(node.asText());} catch(Exception error){throw new Failure(true);} }
        return node;
    }
    private List<Map<String,Object>> maps(JsonNode array) {
        if(!array.isArray()) throw new Failure(true);
        var result=new ArrayList<Map<String,Object>>();
        for(var node:array) result.add(mapper.convertValue(node,Map.class));
        return result;
    }
    static JsonNode property(JsonNode object,String key) {
        for(var item:object.properties()) if(item.getKey().equalsIgnoreCase(key)) return item.getValue();
        return object.path(key);
    }
}
