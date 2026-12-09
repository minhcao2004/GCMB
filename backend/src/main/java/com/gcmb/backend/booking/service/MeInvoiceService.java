package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.service.AuthValidation;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

/** Persist the issuance claim before network I/O; payments are never modified here. */
@Service
public class MeInvoiceService {
    private static final Set<String> PENDING_EMAIL = Set.of("SENDING", "QUEUED", "UNKNOWN");

    public record EmailCommand(Long version, String recipientName, String recipientEmail, Boolean confirmed) {}

    public void requireMatBaoConfiguration() {
        settings.requireReady();
        if (!settings.matBao()) throw new AuthFailure(409, "form", "Chức năng hóa đơn thuế yêu cầu kết nối Mắt Bão Sandbox.");
    }

    private record EmailClaim(UUID branchId, String transactionId, Map<String,Object> delivery) {}
    private record SampleEmailClaim(UUID branchId, String document, Map<String,Object> delivery) {}

    private final TaxInvoiceService invoices;
    private final TaxInvoiceRepository repository;
    private final MeInvoiceSettings settings;
    private final MeInvoicePayload builder;
    private final MeInvoiceClient client;
    private final MeInvoiceSampleMailer sampleMailer;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaction;

    public MeInvoiceService(TaxInvoiceService invoices,TaxInvoiceRepository repository,
            MeInvoiceSettings settings,MeInvoicePayload builder,MeInvoiceClient client,
            MeInvoiceSampleMailer sampleMailer, ObjectMapper mapper,PlatformTransactionManager manager) {
        this.invoices=invoices;this.repository=repository;this.settings=settings;
        this.builder=builder;this.client=client;this.sampleMailer=sampleMailer;this.mapper=mapper;
        this.transaction=new TransactionTemplate(manager);
    }

    public Map<String,Object> configuration(Identity actor) {
        if(actor==null || !"ACCOUNTANT".equals(actor.role())
            || !repository.isActiveAccountInScope(actor.id(),actor.role(),actor.branchId())) throw denied();
        var result = new LinkedHashMap<>(settings.description());
        result.put("sampleEmailEnabled", settings.mock() && sampleMailer.enabled());
        result.put("sampleEmailReady", Boolean.TRUE.equals(result.get("ready")) && settings.mock() && sampleMailer.ready());
        return result;
    }

    public List<Map<String,Object>> templates(Identity actor,UUID id) {
        transaction.execute(status->{invoices.invoiceScope(actor,id,false);return null;});
        settings.requireReady();
        settings.requireMatBaoTestBooking(id);
        try {
            var templates = client.templates();
            if (settings.mock() || settings.templateSeries.isBlank()) return templates;
            var selected = templates.stream().filter(template -> settings.templateSeries.equals(template.get("InvSeries"))).toList();
            if (selected.isEmpty()) throw new AuthFailure(409, "form", "Ký hiệu GTGT đã cấu hình chưa có trong tài khoản nhà cung cấp.");
            return selected;
        } catch (MeInvoiceClient.Failure error) {
            throw new AuthFailure(502, "form", error.getMessage());
        }
    }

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
                    : settings.matBao() ? "Mắt Bão Sandbox nhận số tiền, dữ liệu người mua giả và email thử đã cấu hình."
                        : "Kiểm tra thông tin và thuế suất trước khi xác nhận phát hành.");
        });
    }

    public Map<String,Object> templatePreview(Identity actor, UUID id, MeInvoicePayload.Command input) {
        settings.requireReady();
        if (settings.mock() || settings.matBao() || !"sandbox".equals(settings.environment)) {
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
            boolean sameHash=Objects.equals(input.previewHash(),state.get("previewHash"));
            if(Set.of("ISSUED","PUBLISHED").contains(existing)
                || ("SIMULATED".equals(existing)&&settings.mock()&&sameHash)) return Map.<String,Object>of();
            if(Set.of("SENDING","UNKNOWN").contains(existing)) throw new AuthFailure(409,"form",
                "Yêu cầu đã gửi hoặc chưa rõ kết quả. Tra cứu trạng thái, không phát hành lại.");
            if(state.isEmpty() && Set.of("ISSUED","DELIVERED").contains(Objects.toString(current.get("status"))))
                throw new AuthFailure(409,"form","Yêu cầu đã được phát hành bên ngoài, không phát hành thêm qua MISA.");
            checkVersion(current,input);
            var detail=invoices.detail(actor,id);var payload=payload(id,detail,input);
            String hash=hash(payload);
            if(!hash.equals(input.previewHash())) throw new AuthFailure(409,"form","Nội dung đã thay đổi. Xem trước lại trước khi phát hành.");
            var next=new LinkedHashMap<String,Object>();
            if (settings.matBao() && "MOCK".equals(state.get("mode")) && "SIMULATED".equals(existing)) {
                next.put("previousSimulation", state);
            }
            next.put("provider",settings.provider);next.put("mode",settings.mode);next.put("environment",settings.environment);next.put("state","SENDING");
            next.put("operationId",UUID.randomUUID().toString());next.put("refId",id.toString());
            next.put("branchId",scope.get("branch_id").toString());
            next.put("previewHash",hash);next.put("payload",payload);next.put("updatedAt",Instant.now().toString());
            save(actor,id,next,scope,"REQUEST_MEINVOICE_ISSUE");
            return next;
        });
        if(claim.isEmpty()) return invoices.detail(actor,id);
        var finalState=new LinkedHashMap<String,Object>(claim);
        try {
            var result=client.publish((Map<String,Object>)claim.get("payload"));
            finalState.put("state",settings.mock()?"SIMULATED":"PUBLISHED");
            finalState.put("transactionId",Objects.toString(result.get("TransactionID"),""));
            finalState.put("invoiceNumber",Objects.toString(result.get("InvNo"),""));
            finalState.put("series",Objects.toString(result.get("InvSeries"),""));
            finalState.put("message",settings.mock()?"Bản mô phỏng, không gửi MISA và không có giá trị hóa đơn thuế."
                :"MISA đã trả số hóa đơn. Cần tra cứu kết quả cấp mã cơ quan thuế.");
            if (settings.matBao()) applyMatBaoResult(finalState, result);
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

    public Map<String,Object> synchronize(Identity actor,UUID id) {
        settings.requireReady();
        var snapshot=transaction.execute(status->{
            invoices.invoiceScope(actor,id,true);
            var rows=repository.lockRequestProgress(id);
            if(rows.isEmpty()) throw MeInvoicePayload.fail("Không có yêu cầu hóa đơn.");
            var row=rows.get(0);var state=state(row.get("einvoice"));
            if(state.isEmpty()) throw MeInvoicePayload.fail("Yêu cầu chưa gửi meInvoice.");
            requireSameProvider(state);
            settings.requireMatBaoTestBooking(id);
            if(!Objects.equals(settings.mode,state.get("mode"))) throw MeInvoicePayload.fail("Chế độ hiện tại khác chế độ đã gửi hóa đơn.");
            if(!settings.mock() && !Objects.equals(settings.environment,state.get("environment")))
                throw MeInvoicePayload.fail("Môi trường hiện tại khác môi trường đã gửi hóa đơn.");
            if("SENDING".equals(state.get("state")) && Instant.parse(state.get("updatedAt").toString()).plusSeconds(90).isAfter(Instant.now()))
                throw new AuthFailure(409,"form","Đang chờ kết quả phát hành. Vui lòng tra cứu lại sau.");
            state.put("requestVersion",row.get("version"));return state;
        });
        if(settings.mock()) return invoices.detail(actor,id);
        Map<String,Object> remote;
        try {
            if (settings.matBao()) {
                var invoice = (Map<?,?>) snapshot.get("payload");
                remote = client.matBaoStatus(id.toString(), invoice.get("InvSeries").toString(),
                    LocalDate.parse(invoice.get("InvDate").toString()));
            } else {
                remote=client.status(id.toString());
            }
        }
        catch(MeInvoiceClient.Failure failure){throw new AuthFailure(502,"form",failure.getMessage());}
        if (settings.matBao() && remote.isEmpty()) {
            throw new AuthFailure(409, "form", "Mắt Bão chưa trả kết quả cho mã tham chiếu này. Hãy tra cứu lại trước khi phát hành.");
        }
        transaction.execute(status->{
            var scope=invoices.invoiceScope(actor,id,true);
            var row=repository.lockRequestProgress(id).get(0);
            if(!Objects.equals(((Number)row.get("version")).longValue(),((Number)snapshot.get("requestVersion")).longValue())) return null;
            var state=state(row.get("einvoice"));
            if (settings.matBao()) {
                applyMatBaoResult(state, remote);
                save(actor, id, state, scope, "SYNC_MEINVOICE_STATUS");
                return null;
            }
            boolean published=integer(remote.get("PublishStatus"))==1;
            boolean taxApproved=integer(remote.get("SendTaxStatus"))==2;
            boolean deleted=Boolean.TRUE.equals(remote.get("IsDelete"));
            state.put("state",deleted?"CANCELLED":published&&taxApproved?"ISSUED":"PUBLISHED");
            state.put("transactionId",Objects.toString(remote.get("TransactionID"),""));
            state.put("taxCode",Objects.toString(remote.get("InvoiceCode"),""));
            state.put("taxStatus",integer(remote.get("SendTaxStatus")));
            state.put("message",published&&taxApproved&&!deleted?"MISA xác nhận hóa đơn đã được cấp mã cơ quan thuế."
                :"Chưa xác nhận cấp mã thành công. Kiểm tra trạng thái trên meInvoice.");
            save(actor,id,state,scope,"SYNC_MEINVOICE_STATUS");return null;
        });
        return invoices.detail(actor,id);
    }

    public Map<String,Object> view(Identity actor,UUID id) {
        var detail=invoices.detail(actor,id); // Reception may read an invoice within its branch.
        var state=(Map<String,Object>)request(detail).get("eInvoice");
        if (MeInvoiceSettings.MATBAO.equals(state.get("provider"))) {
            requireMatBaoPdf(id, state);
            String role = "ACCOUNTANT".equals(actor.role()) ? "accounting" : "reception";
            return Map.of("url", "/api/v1/" + role + "/tax-invoices/" + id + "/matbao/pdf");
        }
        if(!"ISSUED".equals(state.get("state"))) throw new AuthFailure(409,"form","Chưa có hóa đơn thuế thật được xác nhận phát hành.");
        settings.requireReady();
        requireSameProvider(state);
        if(settings.mock() || !"REAL".equals(state.get("mode")) || !settings.environment.equals(state.get("environment")))
            throw MeInvoicePayload.fail("Kiểm tra chế độ và môi trường của hóa đơn trước khi tải PDF.");
        try {return Map.of("url",client.view(state.get("transactionId").toString()));}
        catch(MeInvoiceClient.Failure failure){throw new AuthFailure(502,"form",failure.getMessage());}
    }

    public byte[] matBaoPdf(Identity actor, UUID id) {
        var invoice = (Map<String,Object>) request(invoices.detail(actor, id)).get("eInvoice");
        requireMatBaoPdf(id, invoice);
        try {
            return client.matBaoPdf(invoice.get("transactionId").toString(), invoice.get("lookupCode").toString());
        } catch (MeInvoiceClient.Failure failure) {
            throw new AuthFailure(502, "form", failure.getMessage());
        }
    }

    private void requireMatBaoPdf(UUID id, Map<String,Object> invoice) {
        settings.requireReady();
        requireSameProvider(invoice);
        settings.requireMatBaoTestBooking(id);
        if (!settings.matBao() || !"sandbox".equals(invoice.get("environment"))
                || !Set.of("PUBLISHED", "ISSUED").contains(Objects.toString(invoice.get("state"), ""))
                || Objects.toString(invoice.get("transactionId"), "").isBlank()
                || Objects.toString(invoice.get("lookupCode"), "").isBlank()) {
            throw new AuthFailure(409, "form", "Chưa có PDF hóa đơn thử từ Mắt Bão Sandbox.");
        }
    }

    private void requireSameProvider(Map<String,Object> invoice) {
        if (!settings.provider.equals(Objects.toString(invoice.get("provider"), MeInvoiceSettings.MISA))) {
            throw MeInvoicePayload.fail("Cấu hình nhà cung cấp khác với yêu cầu đã phát hành.");
        }
    }

    private void applyMatBaoResult(Map<String,Object> state, Map<String,Object> remote) {
        String number = Objects.toString(remote.get("InvNo"), "");
        String taxCode = Objects.toString(remote.get("InvoiceCode"), "");
        state.put("state", number.isBlank() || "0".equals(number) ? "UNKNOWN" : taxCode.isBlank() ? "PUBLISHED" : "ISSUED");
        state.put("transactionId", Objects.toString(remote.get("TransactionID"), ""));
        state.put("invoiceNumber", number);
        state.put("series", Objects.toString(remote.get("InvSeries"), ""));
        state.put("lookupCode", Objects.toString(remote.get("LookupCode"), ""));
        state.put("taxCode", taxCode);
        state.put("providerStatus", Objects.toString(remote.get("ProviderStatus"), ""));
        state.put("message", number.isBlank() || "0".equals(number)
            ? "Mắt Bão Sandbox chưa xác nhận số hóa đơn. Tra cứu nhà cung cấp trước khi xử lý tiếp."
            : "Mắt Bão Sandbox đã cấp số hóa đơn thử. Email được chuyển trong yêu cầu, chưa có xác nhận giao thư.");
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
        if (settings.matBao()) throw new AuthFailure(409, "form", "Email thử được chuyển cùng yêu cầu phát hành Mắt Bão.");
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
        settings.requireMatBaoTestBooking(id);
        var bill=(Map<String,Object>)detail.get("bill");
        if(bill==null) throw MeInvoicePayload.fail("Booking chưa có bill.");
        var payload = builder.build(id,request(detail),bill,(List<Map<String,Object>>)bill.get("lines"),input,settings);
        if (settings.matBao() && !settings.matBaoRecipient.equalsIgnoreCase(Objects.toString(payload.get("BuyerEmail"), ""))) {
            throw MeInvoicePayload.fail("Email trên yêu cầu phải khớp hộp thư thử đã cấu hình cho Mắt Bão.");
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
        repository.insertAudit(actor.id(),scope.get("branch_id"),action,id,mapper.writeValueAsString(audit));
    }
    private static int integer(Object value) {return value instanceof Number number?number.intValue():-1;}
    private static AuthFailure denied(){return new AuthFailure(403,"form","Chỉ kế toán được phát hành hóa đơn qua meInvoice.");}
}
