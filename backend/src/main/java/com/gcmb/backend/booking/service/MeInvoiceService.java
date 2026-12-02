package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

/** Persist the issuance claim before network I/O; payments are never modified here. */
@Service
public class MeInvoiceService {
    private final TaxInvoiceService invoices;
    private final TaxInvoiceRepository repository;
    private final MeInvoiceSettings settings;
    private final MeInvoicePayload builder;
    private final MeInvoiceClient client;
    private final ObjectMapper mapper;
    private final TransactionTemplate transaction;

    public MeInvoiceService(TaxInvoiceService invoices,TaxInvoiceRepository repository,
            MeInvoiceSettings settings,MeInvoicePayload builder,MeInvoiceClient client,
            ObjectMapper mapper,PlatformTransactionManager manager) {
        this.invoices=invoices;this.repository=repository;this.settings=settings;
        this.builder=builder;this.client=client;this.mapper=mapper;
        this.transaction=new TransactionTemplate(manager);
    }

    public Map<String,Object> configuration(Identity actor) {
        if(actor==null || !"ACCOUNTANT".equals(actor.role())
            || !repository.isActiveAccountInScope(actor.id(),actor.role(),actor.branchId())) throw denied();
        return settings.description();
    }

    public List<Map<String,Object>> templates(Identity actor,UUID id) {
        transaction.execute(status->{invoices.invoiceScope(actor,id,false);return null;});
        settings.requireReady();
        try {return client.templates();} catch(MeInvoiceClient.Failure error){throw new AuthFailure(502,"form",error.getMessage());}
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
                    :"Kiểm tra thông tin và thuế suất trước khi xác nhận phát hành.");
        });
    }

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
            next.put("provider","MISA_MEINVOICE");next.put("mode",settings.mode);next.put("environment",settings.environment);next.put("state","SENDING");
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
            if(!Objects.equals(settings.mode,state.get("mode"))) throw MeInvoicePayload.fail("Chế độ hiện tại khác chế độ đã gửi hóa đơn.");
            if(!settings.mock() && !Objects.equals(settings.environment,state.get("environment")))
                throw MeInvoicePayload.fail("Môi trường hiện tại khác môi trường đã gửi hóa đơn.");
            if("SENDING".equals(state.get("state")) && Instant.parse(state.get("updatedAt").toString()).plusSeconds(90).isAfter(Instant.now()))
                throw new AuthFailure(409,"form","Đang chờ kết quả phát hành. Vui lòng tra cứu lại sau.");
            state.put("requestVersion",row.get("version"));return state;
        });
        if(settings.mock()) return invoices.detail(actor,id);
        Map<String,Object> remote;
        try {remote=client.status(id.toString());}
        catch(MeInvoiceClient.Failure failure){throw new AuthFailure(502,"form",failure.getMessage());}
        transaction.execute(status->{
            var scope=invoices.invoiceScope(actor,id,true);
            var row=repository.lockRequestProgress(id).get(0);
            if(!Objects.equals(((Number)row.get("version")).longValue(),((Number)snapshot.get("requestVersion")).longValue())) return null;
            var state=state(row.get("einvoice"));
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
        if(!"ISSUED".equals(state.get("state"))) throw new AuthFailure(409,"form","Chưa có hóa đơn thuế thật được xác nhận phát hành.");
        settings.requireReady();
        if(settings.mock() || !"REAL".equals(state.get("mode")) || !settings.environment.equals(state.get("environment")))
            throw MeInvoicePayload.fail("Kiểm tra chế độ và môi trường của hóa đơn trước khi tải PDF.");
        try {return Map.of("url",client.view(state.get("transactionId").toString()));}
        catch(MeInvoiceClient.Failure failure){throw new AuthFailure(502,"form",failure.getMessage());}
    }

    private Map<String,Object> payload(UUID id,Map<String,Object> detail,MeInvoicePayload.Command input) {
        var bill=(Map<String,Object>)detail.get("bill");
        if(bill==null) throw MeInvoicePayload.fail("Booking chưa có bill.");
        return builder.build(id,request(detail),bill,(List<Map<String,Object>>)bill.get("lines"),input,settings);
    }
    private Map<String,Object> request(Map<String,Object> detail) {
        if(!(detail.get("request") instanceof Map)) throw MeInvoicePayload.fail("Cần yêu cầu hóa đơn từ lễ tân trước.");
        return (Map<String,Object>)detail.get("request");
    }
    private void checkVersion(Map<String,Object> row,MeInvoicePayload.Command input) {
        if(input==null || input.version()==null || input.version().longValue()!=((Number)row.get("version")).longValue())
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
        repository.insertAudit(actor.id(),scope.get("branch_id"),action,id,mapper.writeValueAsString(audit));
    }
    private static int integer(Object value) {return value instanceof Number number?number.intValue():-1;}
    private static AuthFailure denied(){return new AuthFailure(403,"form","Chỉ kế toán được phát hành hóa đơn qua meInvoice.");}
}
