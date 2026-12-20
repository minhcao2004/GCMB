package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.service.AuthValidation;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.JsonNode;

/** Persist the issuance claim before network I/O; payments are never modified here. */
@Service
public class MeInvoiceService {
    private static final Set<String> PENDING_EMAIL = Set.of("SENDING", "QUEUED", "UNKNOWN");
    private static final String SEPAY_RESEND = "sePayResend";

    public record EmailCommand(Long version, String recipientName, String recipientEmail, Boolean confirmed) {}
    public enum SePayResendReason { SEPAY_FAILED, CUSTOMER_REQUEST, SANDBOX_DEMO }
    public record SePayResendCommand(Long version, SePayResendReason reason, Boolean confirmed) {}

    private static final String SEPAY_REQUIRED = "Chức năng hóa đơn thuế yêu cầu kết nối SePay eInvoice.";

    public void requireInvoiceConfiguration() {
        if (!settings.sePay()) {
            throw new AuthFailure(409, "form", SEPAY_REQUIRED);
        }
        settings.requireReady();
    }

    private record EmailClaim(UUID branchId, String transactionId, Map<String,Object> delivery) {}
    private record SePayEmailClaim(UUID branchId, String documentKey, String issuedEmail, Map<String,Object> delivery) {}
    private record SampleEmailClaim(UUID branchId, String document, Map<String,Object> delivery) {}

    private final TaxInvoiceService invoices;
    private final TaxInvoiceRepository repository;
    private final MeInvoiceSettings settings;
    private final MeInvoicePayload builder;
    private final MeInvoiceClient client;
    private final MeInvoiceSampleMailer sampleMailer;
    private final SePayInvoiceMailer sePayMailer;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaction;

    public MeInvoiceService(TaxInvoiceService invoices,TaxInvoiceRepository repository,
            MeInvoiceSettings settings,MeInvoicePayload builder,MeInvoiceClient client,
            MeInvoiceSampleMailer sampleMailer, SePayInvoiceMailer sePayMailer,
            ObjectMapper mapper,PlatformTransactionManager manager) {
        this.invoices=invoices;this.repository=repository;this.settings=settings;
        this.builder=builder;this.client=client;this.sampleMailer=sampleMailer;this.mapper=mapper;
        this.sePayMailer=sePayMailer;
        this.transaction=new TransactionTemplate(manager);
    }

    public Map<String,Object> configuration(Identity actor) {
        if(actor==null || !"ACCOUNTANT".equals(actor.role())
            || !repository.isActiveAccountInScope(actor.id(),actor.role(),actor.branchId())) throw denied();
        var result = new LinkedHashMap<>(settings.description());
        boolean sandboxAccountLookupFailed = false;
        if (!settings.sePay()) {
            result.put("ready", false);
            result.put("reason", SEPAY_REQUIRED);
        }
        if (settings.sePay() && Boolean.TRUE.equals(result.get("ready"))) {
            try {
                client.requireSePayAccount();
            } catch (MeInvoiceClient.Failure failure) {
                sandboxAccountLookupFailed = settings.sandbox()
                    && failure instanceof SePayEInvoiceClient.AccountDetailsUnavailable;
                result.put("ready", false);
                result.put("reason", failure.getMessage());
            }
        }
        result.put("sampleEmailEnabled", settings.mock() && sampleMailer.enabled());
        result.put("sampleEmailReady", Boolean.TRUE.equals(result.get("ready")) && settings.mock() && sampleMailer.ready());
        result.put("localDemoAvailable", settings.localDemoAvailable());
        boolean smtpReady = settings.sePay() && sePayMailer.ready();
        result.put("sePaySmtpReady", smtpReady);
        result.put("sePayResendReady", smtpReady
            && (Boolean.TRUE.equals(result.get("ready")) || sandboxAccountLookupFailed));
        return result;
    }

    public List<Map<String,Object>> templates(Identity actor,UUID id) {
        transaction.execute(status->{invoices.invoiceScope(actor,id,false);return null;});
        settings.requireReady();
        try {
            var templates = client.templates();
            if (settings.mock() || settings.templateSeries.isBlank()) return templates;
            var selected = templates.stream().filter(template -> settings.templateSeries.equals(template.get("InvSeries"))).toList();
            if (selected.isEmpty()) throw new AuthFailure(409, "form", "Ký hiệu GTGT đã cấu hình chưa có trong tài khoản nhà cung cấp.");
            return selected;
        } catch (SePayEInvoiceClient.UnsupportedIssuer error) {
            throw new AuthFailure(409, "form", error.getMessage());
        } catch (MeInvoiceClient.Failure error) {
            throw new AuthFailure(502, "form", error.getMessage());
        }
    }
//kiểm tra quyền của người dùng, lấy dữ liệu
    public Map<String,Object> preview(Identity actor,UUID id,MeInvoicePayload.Command input) {
        settings.requireReady();
        return transaction.execute(status->{
            invoices.invoiceScope(actor,id,false);
            var detail=invoices.detail(actor,id);
            var request=request(detail);
            checkVersion(request,input);
            var payload=payload(id,detail,input);
            return Map.of("mode",settings.mode,"mock",settings.mock(),"payload",payload,
                "previewHash",hash(payload),"notice",settings.mock()
                    ?"MÔ PHỎNG - KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ. Dùng VAT đã chốt trước thanh toán."
                    : settings.sePay() && settings.sandbox() ? "SePay Sandbox mô phỏng gửi email đến địa chỉ thử hiển thị bên dưới."
                        : "Kiểm tra thông tin và thuế suất trước khi xác nhận phát hành.");
        });
    }

    public String localDemo(Identity actor, UUID id) {
        return transaction.execute(status -> {
            invoices.invoiceScope(actor, id, false);
            if (!settings.localDemoAvailable()) {
                throw new AuthFailure(409, "form", "Hóa đơn mô phỏng chỉ có trong chế độ SePay Sandbox.");
            }
            var detail = invoices.detail(actor, id);
            request(detail);
            var bill = (Map<String,Object>) detail.get("bill");
            if (bill == null) throw MeInvoicePayload.fail("Booking chưa có bill.");
            var buyer = Map.<String,Object>of("buyerName", "Khách kiểm thử GCMB", "buyerAddress", "Địa chỉ demo",
                "taxCode", "0000000000", "contactEmail", "gcmb-demo@example.invalid");
            String series = settings.templateSeries.isBlank() ? "DEMO" : settings.templateSeries;
            var command = new MeInvoicePayload.Command(null, series, LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")),
                null, false, null);
            var demo = builder.build(id, buyer, bill, (List<Map<String,Object>>) bill.get("lines"), command, settings);
            demo.put("InvSeries", "DEMO");
            demo.put("SellerLegalName", "GCMB · Đơn vị mô phỏng");
            demo.keySet().removeAll(Set.of("BuyerTaxCode", "SellerTaxCode", "SellerAddress", "RoomNo", "CheckIn", "CheckOut"));
            for (var line : (List<Map<String,Object>>) demo.get("InvoiceDetail")) {
                line.put("ItemName", "Hàng hóa hoặc dịch vụ demo " + line.get("LineNumber"));
            }
            return MeInvoiceSample.render(mapper.valueToTree(Map.of("invoiceNumber", "GCMB-DEMO-" + id.toString().substring(0, 8),
                "payload", demo)));
        });
    }

    public Map<String,Object> templatePreview(Identity actor, UUID id, MeInvoicePayload.Command input) {
        settings.requireReady();
        if (settings.mock() || !"sandbox".equals(settings.environment)) {
            throw new AuthFailure(409, "form", "Liên kết xem trước mẫu MISA cần kết nối MISA Sandbox.");
        }
        var invoice = transaction.execute(status -> {
            invoices.invoiceScope(actor, id, true);
            var current = lockInvoiceRequest(id);
            checkVersion(current, input);
            String existing = Objects.toString(state(current.get("einvoice")).get("state"), "");
            if (Set.of("SENDING", "UNKNOWN", "PUBLISHED", "ISSUED", "CANCELLED").contains(existing)
                || Set.of("ISSUED", "DELIVERED").contains(Objects.toString(current.get("status")))) {
                throw new AuthFailure(409, "form", "Chỉ xem mẫu Sandbox trước khi gửi phát hành hóa đơn.");
            }
            var payload = payload(id, invoices.detail(actor, id), input);
            if (!hash(payload).equals(input.previewHash())) {
                throw new AuthFailure(409, "form", "Nội dung đã thay đổi. Vui lòng xem trước hóa đơn lại.");
            }
            return payload;
        });
        try { return Map.of("url", client.templatePreview(invoice), "expiresInSeconds", 30); }
        catch (MeInvoiceClient.Failure failure) { throw new AuthFailure(502, "form", "Chưa lấy được mẫu xem trước từ MISA Sandbox."); }
    }

    // Phát hành hóa đơn thuế dùng dữ liệu đã chốt của bill và lưu phản hồi nhà cung cấp vào yêu cầu.
    public Map<String,Object> issue(Identity actor,UUID id,MeInvoicePayload.Command input) {
        settings.requireReady();
        if(input==null || !Boolean.TRUE.equals(input.confirmed())) throw MeInvoicePayload.fail("Vui lòng xác nhận đã kiểm tra hóa đơn.");
        var claim=transaction.execute(status->{
            var scope=invoices.invoiceScope(actor,id,true);
            var rows=repository.lockRequestProgress(id);
            if(rows.isEmpty()) throw MeInvoicePayload.fail("Cần yêu cầu hóa đơn từ lễ tân trước.");
            var current=rows.get(0);var state=state(current.get("einvoice"));
            String existing=Objects.toString(state.get("state"),"");
            boolean simulated = "MOCK".equals(state.get("mode")) && "SIMULATED".equals(existing);
            if (settings.sePay() && !existing.isEmpty() && !simulated && !MeInvoiceSettings.SEPAY.equals(state.get("provider"))) {
                throw new AuthFailure(409, "form", "Yêu cầu thuộc hồ sơ hóa đơn cũ. Kiểm tra chứng từ tại nơi phát hành trước khi xử lý.");
            }
            boolean sameHash=Objects.equals(input.previewHash(),state.get("previewHash"));
            if(Set.of("ISSUED","PUBLISHED").contains(existing)
                || ("SIMULATED".equals(existing)&&settings.mock()&&sameHash)) return Map.<String,Object>of();
            if(Set.of("SENDING","UNKNOWN").contains(existing)) throw new AuthFailure(409,"form",
                "Yêu cầu đã gửi hoặc chưa rõ kết quả. Tra cứu trạng thái, không phát hành lại.");
            if (MeInvoiceSettings.SEPAY.equals(state.get("provider")) && state.containsKey("transactionId")) {
                throw new AuthFailure(409, "form", "SePay đã nhận mã tham chiếu này. Vui lòng đối chiếu với SePay trước khi phát hành lại.");
            }
            if(state.isEmpty() && Set.of("ISSUED","DELIVERED").contains(Objects.toString(current.get("status"))))
                throw new AuthFailure(409,"form","Yêu cầu đã được ghi nhận phát hành bên ngoài.");
            checkVersion(current,input);
            var detail=invoices.detail(actor,id);var payload=payload(id,detail,input);
            String hash=hash(payload);
            if(!hash.equals(input.previewHash())) throw new AuthFailure(409,"form","Nội dung đã thay đổi. Xem trước lại trước khi phát hành.");
            var next=new LinkedHashMap<String,Object>();
            if (settings.sePay() && simulated) {
                next.put("previousSimulation", state);
            }
            next.put("provider",settings.provider);next.put("mode",settings.mode);next.put("environment",settings.environment);next.put("state","SENDING");
            next.put("operationId",UUID.randomUUID().toString());next.put("refId",id.toString());
            next.put("branchId",scope.get("branch_id").toString());
            if (settings.sePay()) {
                next.put("providerAccountId", settings.sePayAccountId);
                next.put("recipientEmail", payload.get("BuyerEmail"));
            }
            next.put("previewHash",hash);next.put("payload",payload);next.put("updatedAt",Instant.now().toString());
            save(actor,id,next,scope,"REQUEST_MEINVOICE_ISSUE");
            return next;
        });
        if(claim.isEmpty()) return invoices.detail(actor,id);
        var finalState=new LinkedHashMap<String,Object>(claim);
        try {
            var invoice = (Map<String,Object>) claim.get("payload");
            if (settings.sePay()) {
                finalState.put("transactionId", client.publishSePay(invoice));
                finalState.put("state", "UNKNOWN");
                finalState.put("providerStatus", "Pending");
                finalState.put("series", invoice.get("InvSeries"));
                finalState.put("message", "SePay eInvoice đã nhận yêu cầu. Tra cứu để lấy kết quả phát hành.");
            } else {
                var result = client.publish(invoice);
                finalState.put("state", settings.mock() ? "SIMULATED" : "PUBLISHED");
                finalState.put("transactionId", Objects.toString(result.get("TransactionID"), ""));
                finalState.put("invoiceNumber", Objects.toString(result.get("InvNo"), ""));
                finalState.put("series", Objects.toString(result.get("InvSeries"), ""));
                finalState.put("message", settings.mock() ? "Bản mô phỏng, không gửi MISA và không có giá trị hóa đơn thuế."
                    : "MISA đã trả số hóa đơn. Cần tra cứu kết quả cấp mã cơ quan thuế.");
            }
        } catch(MeInvoiceClient.Failure failure) {
            finalState.put("state",failure.uncertain?"UNKNOWN":"REJECTED");
            finalState.put("message",failure.getMessage());
        }
        transaction.execute(status->{
            // The authorized claim must be finalized even if the branch/account
            // is suspended while the external provider is processing it.
            var scope=Map.<String,Object>of("branch_id",UUID.fromString(claim.get("branchId").toString()));
            var current=state(repository.lockRequestProgress(id).get(0).get("einvoice"));
            if(Objects.equals(current.get("operationId"),claim.get("operationId"))
                    && Set.of("SENDING","UNKNOWN").contains(current.get("state")))
                save(actor,id,finalState,scope,"RESULT_MEINVOICE_ISSUE");
            return null;
        });
        return invoices.detail(actor,id);
    }
// kiểm tra quyền của người dùndùng, cấu hình, đọc dữ liệu ở db
    public Map<String,Object> synchronize(Identity actor,UUID id) {
        requireInvoiceConfiguration();
        var snapshot=transaction.execute(status->{
            invoices.invoiceScope(actor,id,true);
            var rows=repository.lockRequestProgress(id);
            if(rows.isEmpty()) throw MeInvoicePayload.fail("Không có yêu cầu hóa đơn.");
            var row=rows.get(0);var state=state(row.get("einvoice"));
            if(state.isEmpty()) throw MeInvoicePayload.fail("Yêu cầu chưa gửi SePay eInvoice.");
            requireSameProvider(state);
            if(!Objects.equals(settings.mode,state.get("mode"))) throw MeInvoicePayload.fail("Chế độ hiện tại khác chế độ đã gửi hóa đơn.");
            if(!Objects.equals(settings.environment,state.get("environment")))
                throw MeInvoicePayload.fail("Môi trường hiện tại khác môi trường đã gửi hóa đơn.");
            if("SENDING".equals(state.get("state")) && Instant.parse(state.get("updatedAt").toString()).plusSeconds(90).isAfter(Instant.now()))
                throw new AuthFailure(409,"form","Đang chờ kết quả phát hành. Vui lòng tra cứu lại sau.");
            state.put("requestVersion",row.get("version"));return state;
        });
        return synchronizeSePay(actor, id, snapshot);
    }

    private Map<String,Object> synchronizeSePay(Identity actor, UUID id, Map<String,Object> snapshot) {
        if (!(snapshot.get("payload") instanceof Map<?,?> payload)) {
            throw new AuthFailure(409, "form", "Thiếu dữ liệu đã chốt để đối chiếu hóa đơn SePay.");
        }
        var next = new LinkedHashMap<>(snapshot);
        next.remove("requestVersion");
        requireExistingSePayAccount();
        try {
            if (!"ISSUED".equals(next.get("state"))) {
                lookupSePayIssue(next, id, payload);
            }
        } catch (SePayEInvoiceClient.InvoiceLookupNotFound failure) {
            String localState = Objects.toString(snapshot.get("state"), "");
            String progress = Objects.toString(snapshot.get("providerStatus"), "");
            if (Set.of("UNKNOWN", "SENDING", "PUBLISHED").contains(localState)
                    && (progress.isBlank() || "Pending".equalsIgnoreCase(progress))) {
                return invoices.detail(actor, id);
            }
            throw new AuthFailure(502, "form", failure.getMessage());
        } catch (MeInvoiceClient.Failure failure) {
            throw new AuthFailure(502, "form", failure.getMessage());
        }
        if ("ISSUED".equals(next.get("state"))) {
            try {
                String recipient = Objects.toString(payload.get("BuyerEmail"), "");
                next.put("recipientEmail", recipient);
                var email = client.sePayEmailStatus(id.toString(), recipient);
                next.put("emailStatus", email.get("status"));
                next.put("emailSentAt", email.getOrDefault("sentAt", ""));
                next.remove("emailLookupFailed");
            } catch (MeInvoiceClient.Failure failure) {
                next.put("emailLookupFailed", true);
            }
        }
        transaction.executeWithoutResult(status -> {
            var scope = invoices.invoiceScope(actor, id, true);
            var row = lockInvoiceRequest(id);
            if (((Number) row.get("version")).longValue() == ((Number) snapshot.get("requestVersion")).longValue()) {
                save(actor, id, next, scope, "SYNC_MEINVOICE_STATUS");
            }
        });
        return invoices.detail(actor, id);
    }

    private void lookupSePayIssue(Map<String,Object> next, UUID id, Map<?,?> payload) {
        String reference = id.toString();
        String tracking = Objects.toString(next.get("transactionId"), "");
        if (!tracking.isBlank()) {
            try {
                applySePayStatus(next, client.sePayStatus(tracking), id, payload);
                return;
            } catch (SePayEInvoiceClient.InvoiceLookupNotFound failure) {
                // Some older records stored the booking reference instead of a tracking code.
                if (!reference.equals(tracking)) throw failure;
            }
        }
        recoverSePayInvoice(next, client.sePayInvoice(reference), id, payload);
    }

    private void applySePayStatus(Map<String,Object> next, JsonNode remote, UUID id, Map<?,?> payload) {
        String reference = remote.path("reference_code").asText();
        if (!reference.isBlank() && !id.toString().equals(reference)) {
            throw new MeInvoiceClient.Failure(true, "Mã tham chiếu SePay eInvoice không khớp yêu cầu đã gửi.");
        }
        String progress = remote.path("status").asText();
        next.put("providerStatus", progress);
        next.put("series", payload.get("InvSeries"));
        next.put("state", "UNKNOWN");
        next.put("message", "SePay eInvoice đang xử lý hoặc chưa xác nhận kết quả. Tra cứu lại trước khi xử lý tiếp.");
        if ("failed".equalsIgnoreCase(progress)) {
            next.put("message", "SePay eInvoice báo lỗi xử lý. Đối chiếu mã tham chiếu trên SePay trước khi xử lý tiếp.");
        } else if ("success".equalsIgnoreCase(progress)) {
            applyIssuedSePayInvoice(next, remote.path("invoice"), id, reference, payload);
        }
    }

    private void recoverSePayInvoice(Map<String,Object> next, JsonNode invoice, UUID id, Map<?,?> payload) {
        String recipient = Objects.toString(payload.get("BuyerEmail"), "");
        if (!id.toString().equals(invoice.path("reference_code").asText())
                || recipient.isBlank() || !recipient.equalsIgnoreCase(invoice.path("buyer").path("email").asText())) {
            throw new MeInvoiceClient.Failure(true, "Thông tin hóa đơn SePay không khớp yêu cầu đã gửi.");
        }
        next.remove("transactionId");
        next.put("refId", id.toString());
        next.put("series", payload.get("InvSeries"));
        next.put("providerStatus", invoice.path("status").asText());
        next.put("state", "UNKNOWN");
        next.put("message", "Đã tìm thấy hóa đơn theo mã tham chiếu. SePay chưa xác nhận phát hành thành công.");
        applyIssuedSePayInvoice(next, invoice, id, "", payload);
    }

    private void applyIssuedSePayInvoice(Map<String,Object> next, JsonNode invoice, UUID id, String reference, Map<?,?> payload) {
        String number = invoice.path("invoice_number").asText();
        if (!"issued".equalsIgnoreCase(invoice.path("status").asText()) || number.isBlank() || number.matches("0+")) return;
        if (!id.toString().equals(invoice.path("reference_code").asText(reference))
                || !sePayAmountMatches(invoice, "total_before_tax", payload.get("TotalAmountWithoutVATOC"))
                || !sePayAmountMatches(invoice, "tax_amount", payload.get("TotalVATAmountOC"))
                || !sePayAmountMatches(invoice, "total_amount", payload.get("TotalAmountOC"))) {
            next.put("message", "Kết quả phát hành SePay không khớp hóa đơn đã đối chiếu. Cần kiểm tra trên SePay.");
            return;
        }
        next.put("state", "ISSUED");
        next.put("invoiceNumber", number);
        next.put("message", "SePay eInvoice đã phát hành hóa đơn.");
    }

    private boolean sePayAmountMatches(JsonNode invoice, String field, Object expected) {
        try {
            return new java.math.BigDecimal(invoice.path(field).asText()).compareTo(MeInvoicePayload.decimal(expected)) == 0;
        } catch (NumberFormatException error) {
            return false;
        }
    }

    public Map<String,Object> view(Identity actor,UUID id) {
        var detail=invoices.detail(actor,id); // Reception may read an invoice within its branch.
        var invoice = (Map<String,Object>) request(detail).get("eInvoice");
        requireSePayDocument(invoice, id);
        requireExistingSePayAccount();
        String role = "ACCOUNTANT".equals(actor.role()) ? "accounting" : "reception";
        String path = "/api/v1/" + role + "/tax-invoices/" + id + "/sepay/";
        return Map.of("url", path + "pdf", "xmlUrl", path + "xml");
    }

    public byte[] sePayFile(Identity actor, UUID id, String type) {
        var invoice = (Map<String,Object>) request(invoices.detail(actor, id)).get("eInvoice");
        String documentKey = requireSePayDocument(invoice, id);
        requireExistingSePayAccount();
        try {
            JsonNode remote = settings.sandbox() ? sePayInvoiceForDownload(id) : null;
            if (remote != null && !matchesIssuedSePayInvoice(remote, id, Objects.toString(invoice.get("invoiceNumber"), ""))) {
                throw new MeInvoiceClient.Failure(false, "Hóa đơn trên SePay chưa khớp với hồ sơ GCMB.");
            }
            return client.sePayFile(documentKey, type, remote == null ? "" : remote.path(type + "_url").asText());
        } catch (MeInvoiceClient.Failure failure) {
            throw new AuthFailure(502, "form", failure.getMessage());
        }
    }

    private JsonNode sePayInvoiceForDownload(UUID id) {
        try {
            return client.sePayInvoice(id.toString());
        } catch (MeInvoiceClient.Failure failure) {
            // The authenticated download endpoint can still be available during a detail lookup failure.
            return null;
        }
    }

    private boolean matchesIssuedSePayInvoice(JsonNode remote, UUID id, String number) {
        return id.toString().equals(remote.path("reference_code").asText())
            && "issued".equalsIgnoreCase(remote.path("status").asText())
            && !number.isBlank() && number.equals(remote.path("invoice_number").asText());
    }

    private void requireExistingSePayAccount() {
        try {
            checkExistingSePayAccount();
        } catch (SePayEInvoiceClient.UnsupportedIssuer failure) {
            throw new AuthFailure(409, "form", failure.getMessage());
        } catch (MeInvoiceClient.Failure failure) {
            throw new AuthFailure(502, "form", failure.getMessage());
        }
    }

    private void checkExistingSePayAccount() {
        try {
            client.requireSePayAccount();
        } catch (SePayEInvoiceClient.AccountDetailsUnavailable failure) {
            // The recorded Sandbox invoice still requires an authenticated, scoped invoice lookup.
            if (!settings.sandbox()) throw failure;
        }
    }

    public Map<String,Object> resendSePay(Identity actor, UUID id, SePayResendCommand input) {
        requireInvoiceConfiguration();
        if (input == null || input.reason() == null || !Boolean.TRUE.equals(input.confirmed())) {
            throw MeInvoicePayload.fail("Xác nhận trước khi gửi hóa đơn qua email.");
        }
        boolean sandbox = settings.sandbox();
        if (sandbox != (input.reason() == SePayResendReason.SANDBOX_DEMO)) {
            throw new AuthFailure(409, "form", "Lý do gửi email không phù hợp với môi trường của hóa đơn.");
        }
        if (!sePayMailer.ready()) throw new AuthFailure(503, "form", "Chưa cấu hình máy chủ thư của GCMB.");

        var claim = transaction.execute(status -> {
            var scope = invoices.invoiceScope(actor, id, true);
            var row = lockInvoiceRequest(id);
            checkVersion(row, input.version());
            var invoice = state(row.get("einvoice"));
            String documentKey = requireSePayDocument(invoice, id);
            var previous = delivery(invoice, SEPAY_RESEND);
            String previousStatus = Objects.toString(previous.get("status"), "");
            if ("SENDING".equals(previousStatus) && Instant.parse(previous.get("requestedAt").toString())
                    .plusSeconds(300).isAfter(Instant.now())) {
                throw new AuthFailure(409, "form", "GCMB đang xử lý lượt gửi email. Vui lòng tải lại để kiểm tra.");
            }
            if (input.reason() == SePayResendReason.SEPAY_FAILED && !Set.of("", "FAILED").contains(previousStatus)) {
                throw new AuthFailure(409, "form", "GCMB đã có lượt gửi lại. Kiểm tra kết quả trước khi xử lý tiếp.");
            }
            if (!(invoice.get("payload") instanceof Map<?,?> payload)) {
                throw new AuthFailure(409, "form", "Chưa có thông tin người nhận đã gửi cho SePay.");
            }
            String issuedEmail = recipientEmail(Objects.toString(payload.get("BuyerEmail"), ""));
            String recipient = sandbox ? recipientEmail(Objects.toString(row.get("contact_email"), "")) : issuedEmail;
            String number = Objects.toString(invoice.get("invoiceNumber"), "");
            if (!number.matches("[0-9]{1,30}") || number.matches("0+")) {
                throw new AuthFailure(409, "form", "Chưa có số hóa đơn hợp lệ từ SePay.");
            }
            var next = new LinkedHashMap<String,Object>();
            next.put("operationId", UUID.randomUUID().toString());
            next.put("invoiceNumber", number);
            next.put("recipientEmail", recipient);
            next.put("reason", input.reason().name());
            next.put("requestedAt", Instant.now().toString());
            next.put("status", "SENDING");
            next.put("message", "GCMB đang chuẩn bị tệp hóa đơn để gửi qua email.");
            UUID branchId = (UUID) scope.get("branch_id");
            persistDelivery(actor, id, branchId, invoice, SEPAY_RESEND, next, "REQUEST_SEPAY_RESEND", false);
            return new SePayEmailClaim(branchId, documentKey, issuedEmail, next);
        });

        var result = new LinkedHashMap<>(claim.delivery());
        try {
            checkExistingSePayAccount();
            String recipient = result.get("recipientEmail").toString();
            String number = result.get("invoiceNumber").toString();
            if (input.reason() == SePayResendReason.SEPAY_FAILED
                    && !"permanent_failed".equals(client.sePayEmailStatus(id.toString(), recipient).get("status"))) {
                throw new MeInvoiceClient.Failure(false, "SePay chưa báo đã hết lượt gửi. Hãy tra cứu lại trạng thái email.");
            }
            var remote = client.sePayInvoice(id.toString());
            if (!matchesIssuedSePayInvoice(remote, id, number)
                    || !claim.issuedEmail().equalsIgnoreCase(remote.path("buyer").path("email").asText())) {
                throw new MeInvoiceClient.Failure(false, "Hóa đơn hoặc email hiện tại trên SePay chưa khớp với hồ sơ GCMB.");
            }
            var link = sePayDocumentLink(remote.path("pdf_url").asText());
            byte[] pdf = client.sePayFile(claim.documentKey(), "pdf", sandbox ? remote.path("pdf_url").asText() : "");
            sePayMailer.send(recipient, number, link, pdf);
            result.put("status", "SMTP_ACCEPTED");
            result.put("acceptedAt", Instant.now().toString());
            result.put("message", "Máy chủ thư GCMB đã tiếp nhận email hóa đơn. Vui lòng kiểm tra hộp thư người nhận.");
        } catch (MeInvoiceClient.Failure failure) {
            result.put("status", "FAILED");
            result.put("message", failure.getMessage());
        } catch (SePayInvoiceMailer.MailFailure failure) {
            result.put("status", failure.uncertain ? "UNKNOWN" : "FAILED");
            result.put("message", failure.uncertain ? "Chưa xác định kết quả gửi email. Kiểm tra hộp thư khách trước khi gửi tiếp."
                : "Máy chủ thư chưa nhận email. Kiểm tra cấu hình rồi thử lại.");
        }
        transaction.executeWithoutResult(status -> {
            var invoice = state(lockInvoiceRequest(id).get("einvoice"));
            var latest = delivery(invoice, SEPAY_RESEND);
            if (Objects.equals(latest.get("operationId"), result.get("operationId")) && "SENDING".equals(latest.get("status"))) {
                persistDelivery(actor, id, claim.branchId(), invoice, SEPAY_RESEND, result, "RESULT_SEPAY_RESEND", false);
            }
        });
        return invoices.detail(actor, id);
    }

    private URI sePayDocumentLink(String url) {
        try {
            var link = URI.create(url);
            if ("https".equalsIgnoreCase(link.getScheme()) && link.getHost() != null && link.getUserInfo() == null) return link;
        } catch (IllegalArgumentException ignored) {
            // A usable link comes from the authenticated invoice detail response.
        }
        throw new MeInvoiceClient.Failure(false, "SePay chưa trả đường dẫn HTTPS để khách mở hóa đơn.");
    }

    private String requireSePayDocument(Map<String,Object> invoice, UUID id) {
        requireInvoiceConfiguration();
        requireSameProvider(invoice);
        String documentKey = Objects.toString(invoice.get("transactionId"), "");
        if (documentKey.isBlank() && id.toString().equals(invoice.get("refId"))) documentKey = id.toString();
        if (!settings.environment.equals(invoice.get("environment"))
                || !"ISSUED".equals(invoice.get("state")) || documentKey.isBlank()) {
            throw new AuthFailure(409, "form", "Chưa có hóa đơn SePay eInvoice đã phát hành trong môi trường hiện tại.");
        }
        return documentKey;
    }

    private void requireSameProvider(Map<String,Object> invoice) {
        if (!settings.provider.equals(Objects.toString(invoice.get("provider"), MeInvoiceSettings.MISA))) {
            throw MeInvoicePayload.fail("Cấu hình nhà cung cấp khác với yêu cầu đã phát hành.");
        }
        if (settings.sePay() && !settings.sePayAccountId.equals(invoice.get("providerAccountId"))) {
            throw MeInvoicePayload.fail("Tài khoản SePay eInvoice hiện tại khác tài khoản đã gửi yêu cầu.");
        }
    }

    public String simulatedDocument(Identity actor, UUID id) {
        String document = transaction.execute(status -> {
            invoices.requireInvoiceReadAccess(actor, id);
            return repository.findSimulatedDocument(id);
        });
        if (document == null) throw new AuthFailure(409, "form", "Chưa có bản hóa đơn mô phỏng để xem.");
        return MeInvoiceSample.render(mapper.readTree(document));
    }

    public Map<String,Object> sendSampleEmail(Identity actor, UUID id, EmailCommand input) {
        settings.requireReady();
        if (!settings.mock() || !sampleMailer.enabled()) {
            throw new AuthFailure(409, "form", "Chức năng gửi email mẫu SMTP chưa được bật cho chế độ hiện tại.");
        }
        if (!sampleMailer.ready()) {
            throw new AuthFailure(503, "form", "Chưa có cấu hình máy chủ thư và địa chỉ gửi email mẫu.");
        }
        if (input == null || !Boolean.TRUE.equals(input.confirmed())) {
            throw MeInvoicePayload.fail("Vui lòng xác nhận địa chỉ sẽ nhận bản hóa đơn mẫu.");
        }
        String name = AuthValidation.required(input.recipientName(), "recipientName", "tên người nhận", 200, true);
        String email = recipientEmail(input.recipientEmail());
        var claim = transaction.execute(status -> {
            var scope = invoices.invoiceScope(actor, id, true);
            var row = lockInvoiceRequest(id);
            var invoice = state(row.get("einvoice"));
            if (!"MOCK".equals(invoice.get("mode")) || !"SIMULATED".equals(invoice.get("state"))
                    || !(invoice.get("payload") instanceof Map<?, ?>)) {
                throw new AuthFailure(409, "form", "Tạo bản hóa đơn mô phỏng trước khi gửi email mẫu.");
            }
            var previous = delivery(invoice, "sampleDelivery");
            String previousStatus = Objects.toString(previous.get("status"), "");
            if (PENDING_EMAIL.contains(previousStatus) || "SMTP_ACCEPTED".equals(previousStatus)) {
                if (email.equals(previous.get("recipientEmail"))) return null;
                throw new AuthFailure(409, "form", "Đã có lượt gửi email mẫu đến địa chỉ khác.");
            }
            checkVersion(row, input.version());
            var next = new LinkedHashMap<String,Object>();
            next.put("operationId", UUID.randomUUID().toString());
            next.put("recipientName", name);
            next.put("recipientEmail", email);
            next.put("requestedAt", Instant.now().toString());
            next.put("status", "SENDING");
            next.put("message", "Đang chờ máy chủ thư xác nhận nhận email mẫu.");
            UUID branchId = (UUID) scope.get("branch_id");
            persistDelivery(actor, id, branchId, invoice, "sampleDelivery", next, "REQUEST_SAMPLE_EMAIL", false);
            return new SampleEmailClaim(branchId, row.get("einvoice").toString(), next);
        });
        if (claim == null) return invoices.detail(actor, id);

        var result = new LinkedHashMap<>(claim.delivery());
        try {
            sampleMailer.send(name, email, mapper.readTree(claim.document()));
            result.put("status", "SMTP_ACCEPTED");
            result.put("acceptedAt", Instant.now().toString());
            result.put("message", "Máy chủ thư đã chấp nhận email hóa đơn mẫu. Người nhận có thể kiểm tra hộp thư đến và thư rác.");
        } catch (MeInvoiceSampleMailer.MailFailure failure) {
            result.put("status", failure.uncertain() ? "UNKNOWN" : "FAILED");
            result.put("message", failure.uncertain() ? "Chưa rõ kết quả gửi. Kiểm tra hộp thư người nhận trước khi xử lý tiếp."
                : "Máy chủ thư chưa nhận email mẫu. Kiểm tra cấu hình gửi thư và địa chỉ người nhận rồi thử lại.");
        }
        transaction.executeWithoutResult(status -> {
            var invoice = state(lockInvoiceRequest(id).get("einvoice"));
            var latest = delivery(invoice, "sampleDelivery");
            if (Objects.equals(latest.get("operationId"), claim.delivery().get("operationId"))
                    && "SENDING".equals(latest.get("status"))) {
                persistDelivery(actor, id, claim.branchId(), invoice, "sampleDelivery", result, "RESULT_SAMPLE_EMAIL", false);
            }
        });
        return invoices.detail(actor, id);
    }

    public Map<String,Object> sendEmail(Identity actor, UUID id, EmailCommand input) {
        settings.requireReady();
        if (input == null || !Boolean.TRUE.equals(input.confirmed())) {
            throw MeInvoicePayload.fail("Vui lòng xác nhận địa chỉ sẽ nhận hóa đơn.");
        }
        String name = AuthValidation.required(input.recipientName(), "recipientName", "tên người nhận", 200, true);
        String email = recipientEmail(input.recipientEmail());
        var claim = transaction.execute(status -> {
            var scope = invoices.invoiceScope(actor, id, true);
            var row = lockInvoiceRequest(id);
            var invoice = state(row.get("einvoice"));
            String lookup = sendableTransaction(invoice);
            var previous = delivery(invoice);
            String previousStatus = Objects.toString(previous.get("status"), "");
            if (PENDING_EMAIL.contains(previousStatus) || Set.of("SIMULATED", "SENT").contains(previousStatus)) {
                if (email.equals(previous.get("recipientEmail"))) return null;
                throw new AuthFailure(409, "form", "Hóa đơn đã có lượt gửi tới một địa chỉ khác. Kiểm tra kết quả trước khi thay đổi người nhận.");
            }
            checkVersion(row, input.version());
            var next = new LinkedHashMap<String,Object>();
            next.put("operationId", UUID.randomUUID().toString());
            next.put("mode", settings.mode);
            next.put("environment", settings.mock() ? "local" : settings.environment);
            next.put("recipientName", name);
            next.put("recipientEmail", email);
            next.put("requestedAt", Instant.now().toString());
            next.put("status", settings.mock() ? "SIMULATED" : "SENDING");
            next.put("message", settings.mock() ? "Đã mô phỏng gửi hóa đơn. Email chưa được gửi ra ngoài ứng dụng."
                : "Đang chờ phản hồi gửi hóa đơn từ MISA.");
            var branchId = (UUID) scope.get("branch_id");
            saveDelivery(actor, id, branchId, invoice, next, settings.mock() ? "SIMULATE_MEINVOICE_EMAIL" : "REQUEST_MEINVOICE_EMAIL");
            return settings.mock() ? null : new EmailClaim(branchId, lookup, next);
        });
        if (claim == null) return invoices.detail(actor, id);

        var result = new LinkedHashMap<>(claim.delivery());
        try {
            int providerStatus = client.sendEmail(claim.transactionId(), name, email);
            result.put("providerStatus", providerStatus);
            switch (providerStatus) {
                case 3 -> markEmailSent(result, "MISA xác nhận đã gửi email hóa đơn.");
                case 1, 4 -> {
                    result.put("status", "QUEUED");
                    result.put("message", "MISA đang xử lý gửi email. Tra cứu lại để xác nhận kết quả.");
                }
                default -> {
                    result.put("status", "FAILED");
                    result.put("message", "MISA báo email chưa gửi thành công. Kiểm tra địa chỉ trước khi thử lại.");
                }
            }
        } catch (MeInvoiceClient.Failure failure) {
            result.put("status", failure.uncertain ? "UNKNOWN" : "FAILED");
            result.put("message", failure.uncertain ? "Chưa xác định kết quả gửi email. Hãy tra cứu trạng thái trước khi thử lại."
                : "MISA từ chối gửi email. Kiểm tra cấu hình và địa chỉ nhận.");
        }
        finalizeEmail(actor, id, claim, result, "RESULT_MEINVOICE_EMAIL");
        return invoices.detail(actor, id);
    }

    public Map<String,Object> synchronizeEmail(Identity actor, UUID id) {
        settings.requireReady();
        var claim = transaction.execute(status -> {
            var scope = invoices.invoiceScope(actor, id, true);
            var invoice = state(lockInvoiceRequest(id).get("einvoice"));
            String lookup = sendableTransaction(invoice);
            var existing = delivery(invoice);
            String currentStatus = Objects.toString(existing.get("status"), "");
            if (settings.mock() || !PENDING_EMAIL.contains(currentStatus)) return null;
            if ("SENDING".equals(currentStatus)
                && Instant.parse(existing.get("requestedAt").toString()).plusSeconds(90).isAfter(Instant.now())) {
                throw new AuthFailure(409, "form", "Đang chờ kết quả gửi. Vui lòng tra cứu lại sau.");
            }
            return new EmailClaim((UUID) scope.get("branch_id"), lookup, existing);
        });
        if (claim == null) return invoices.detail(actor, id);

        boolean sent;
        try { sent = client.emailSent(claim.transactionId()); }
        catch (MeInvoiceClient.Failure failure) { throw new AuthFailure(502, "form", "Chưa tra được kết quả gửi email từ MISA."); }
        var result = new LinkedHashMap<>(claim.delivery());
        if (sent) {
            markEmailSent(result, "MISA xác nhận email hóa đơn đã được gửi.");
            finalizeEmail(actor, id, claim, result, "SYNC_MEINVOICE_EMAIL");
        } else if ("SENDING".equals(result.get("status"))) {
            result.put("status", "UNKNOWN");
            result.put("message", "MISA chưa xác nhận đã gửi. Hãy tra cứu lại kết quả.");
            finalizeEmail(actor, id, claim, result, "SYNC_MEINVOICE_EMAIL");
        }
        return invoices.detail(actor, id);
    }

    private String sendableTransaction(Map<String,Object> invoice) {
        requireSameProvider(invoice);
        String expectedState = settings.mock() ? "SIMULATED" : "ISSUED";
        String lookup = Objects.toString(invoice.get("transactionId"), "");
        if (!expectedState.equals(invoice.get("state")) || !settings.mode.equals(invoice.get("mode"))
            || (!settings.mock() && !settings.environment.equals(invoice.get("environment"))) || lookup.isBlank()) {
            throw new AuthFailure(409, "form", "Cần hoàn tất phát hành hóa đơn trong đúng chế độ và môi trường trước khi gửi.");
        }
        return lookup;
    }

    @SuppressWarnings("unchecked")
    private Map<String,Object> delivery(Map<String,Object> invoice, String field) {
        return invoice.get(field) instanceof Map<?,?> stored ? (Map<String,Object>) stored : Map.of();
    }

    private Map<String,Object> delivery(Map<String,Object> invoice) {
        return delivery(invoice, "delivery");
    }

    private Map<String,Object> lockInvoiceRequest(UUID id) {
        var rows = repository.lockRequestProgress(id);
        if (rows.isEmpty()) throw new AuthFailure(404, "form", "Booking chưa có yêu cầu hóa đơn thuế.");
        return rows.get(0);
    }

    private static String recipientEmail(String input) {
        try { return AuthValidation.email(input); }
        catch (AuthFailure invalid) { throw new AuthFailure(400, "recipientEmail", invalid.getMessage()); }
    }

    private static void markEmailSent(Map<String,Object> result, String message) {
        result.put("status", "SENT");
        result.put("sentAt", Instant.now().toString());
        result.put("message", message);
    }

    private void finalizeEmail(Identity actor, UUID id, EmailClaim claim, Map<String,Object> result, String action) {
        transaction.executeWithoutResult(status -> {
            var invoice = state(lockInvoiceRequest(id).get("einvoice"));
            var latest = delivery(invoice);
            if (Objects.equals(latest.get("operationId"), claim.delivery().get("operationId"))
                && PENDING_EMAIL.contains(Objects.toString(latest.get("status"), ""))) {
                saveDelivery(actor, id, claim.branchId(), invoice, result, action);
            }
        });
    }

    private void saveDelivery(Identity actor, UUID id, UUID branchId, Map<String,Object> invoice,
                              Map<String,Object> result, String action) {
        boolean delivered = "SENT".equals(result.get("status")) && "production".equals(result.get("environment"))
            && "ISSUED".equals(invoice.get("state"));
        persistDelivery(actor, id, branchId, invoice, "delivery", result, action, delivered);
    }

    private void persistDelivery(Identity actor, UUID id, UUID branchId, Map<String,Object> invoice, String field,
                                 Map<String,Object> result, String action, boolean delivered) {
        result.put("updatedAt", Instant.now().toString());
        invoice.put(field, result);
        repository.updateEInvoiceDelivery(id, mapper.writeValueAsString(invoice), delivered, actor.id());
        var audit = new LinkedHashMap<>(result);
        audit.remove("recipientName");
        audit.remove("recipientEmail");
        repository.insertAudit(actor.id(), branchId, action, id, mapper.writeValueAsString(audit));
    }

    private Map<String,Object> payload(UUID id,Map<String,Object> detail,MeInvoicePayload.Command input) {
        var bill=(Map<String,Object>)detail.get("bill");
        if(bill==null) throw MeInvoicePayload.fail("Booking chưa có bill.");
        var payload = builder.build(id,request(detail),bill,(List<Map<String,Object>>)bill.get("lines"),input,settings);
        if (settings.sePay()) {
            if (!LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).equals(input.invoiceDate())) {
                throw MeInvoicePayload.fail("SePay eInvoice yêu cầu ngày lập hóa đơn là ngày hiện tại theo giờ Việt Nam.");
            }
            if (settings.sandbox()) {
                if (!Boolean.TRUE.equals(input.useSandboxBuyer())) {
                    payload.put("BuyerFullName", "Khách kiểm thử");
                    payload.put("BuyerLegalName", "Khách kiểm thử");
                    payload.put("BuyerAddress", "Địa chỉ kiểm thử");
                    payload.put("BuyerTaxCode", "");
                }
            }
            payload.put("ProviderAccountId", settings.sePayAccountId);
            payload.put("ProviderEnvironment", settings.environment);
        }
        return payload;
    }
    private Map<String,Object> request(Map<String,Object> detail) {
        if(!(detail.get("request") instanceof Map)) throw MeInvoicePayload.fail("Cần yêu cầu hóa đơn từ lễ tân trước.");
        return (Map<String,Object>)detail.get("request");
    }
    private void checkVersion(Map<String,Object> row,MeInvoicePayload.Command input) {
        checkVersion(row, input == null ? null : input.version());
    }
    private void checkVersion(Map<String,Object> row, Long version) {
        if(version==null || version.longValue()!=((Number)row.get("version")).longValue())
            throw new AuthFailure(409,"form","Yêu cầu đã thay đổi. Vui lòng tải lại.");
    }
    private Map<String,Object> state(Object value) {return value==null?new LinkedHashMap<>():new LinkedHashMap<>(mapper.readValue(value.toString(),Map.class));}
    private String hash(Object value) {
        try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsString(value).getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException error){throw new IllegalStateException(error);}
    }
    private void save(Identity actor,UUID id,Map<String,Object> state,Map<String,Object> scope,String action) {
        state.put("updatedAt",Instant.now().toString());
        repository.updateEInvoice(id,mapper.writeValueAsString(state),"ISSUED".equals(state.get("state"))
            && "production".equals(state.get("environment")),actor.id());
        var audit=new LinkedHashMap<>(state);audit.remove("payload");
        audit.remove("previousSimulation");
        audit.remove("delivery");
        audit.remove("sampleDelivery");
        audit.remove(SEPAY_RESEND);
        audit.remove("recipientEmail");
        repository.insertAudit(actor.id(),scope.get("branch_id"),action,id,mapper.writeValueAsString(audit));
    }
    private static AuthFailure denied(){return new AuthFailure(403,"form","Chỉ kế toán được phát hành hóa đơn qua meInvoice.");}
}
