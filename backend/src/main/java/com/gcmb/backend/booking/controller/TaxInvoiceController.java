/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: UC-127, lễ tân gửi yêu cầu; kế toán nhận và cập nhật tiến độ hóa đơn.
 */
package com.gcmb.backend.booking.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.service.TaxInvoiceService;
import com.gcmb.backend.booking.service.MeInvoiceService;
import com.gcmb.backend.booking.service.MeInvoicePayload;
import com.gcmb.backend.booking.service.VietQrTaxLookupClient;
import java.util.*;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class TaxInvoiceController {

    private final TaxInvoiceService taxInvoiceService;
    private final MeInvoiceService meInvoiceService;
    private final VietQrTaxLookupClient taxLookup;

    public TaxInvoiceController(TaxInvoiceService taxInvoiceService, MeInvoiceService meInvoiceService, VietQrTaxLookupClient taxLookup) {
        this.taxInvoiceService = taxInvoiceService;
        this.meInvoiceService = meInvoiceService;
        this.taxLookup = taxLookup;
    }

    @GetMapping({ "/api/v1/reception/tax-invoices", "/api/v1/accounting/tax-invoices" })
    public List<Map<String, Object>> list(@AuthenticationPrincipal Identity actor) {
        return taxInvoiceService.list(actor);
    }

    // Nhận GET chi tiết theo UUID booking để trang có dữ liệu ban đầu.
    @GetMapping({ "/api/v1/reception/tax-invoices/{id}", "/api/v1/accounting/tax-invoices/{id}" })
    public Map<String, Object> detail(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id
    ) {
        // Chuyển cho service kiểm tra phạm vi truy cập và dựng phản hồi gồm bill, request và history.
        return taxInvoiceService.detail(actor, id);
    }

    // Lễ tân xác nhận gửi kế toán bằng POST tới booking đang mở trên form.
    @PostMapping("/api/v1/reception/tax-invoices/{id}")
    public Map<String, Object> create(
        // Spring lấy người thực hiện từ phiên đăng nhập.
        @AuthenticationPrincipal Identity actor,
        // Đọc UUID booking từ đường dẫn dù giao diện hiển thị mã BK cho người dùng.
        @PathVariable UUID id,
        // Ánh xạ JSON thành DTO chứa buyerName, taxCode, buyerAddress, contactEmail và note.
        @RequestBody TaxInvoiceService.Request input
    ) {
        // Spring đưa chi tiết vừa tạo do service trả về vào HTTP response cho React.
        return taxInvoiceService.create(actor, id, input);
    }

    // Body tra cứu chỉ cần mã số thuế do người dùng nhập.
    public record TaxCodeLookup(String taxCode) {}

    // Nhận POST tra cứu từ TaxCodeLookupField của lễ tân.
    @PostMapping("/api/v1/reception/tax-invoices/{id}/tax-code-lookup")
    public VietQrTaxLookupClient.Business lookupTaxCode(@AuthenticationPrincipal Identity actor,
            @PathVariable UUID id, @RequestBody TaxCodeLookup input) {
        // Kiểm tra quyền lễ tân, cơ sở và điều kiện tạo yêu cầu cho booking.
        taxInvoiceService.requireTaxLookupAccess(actor, id);
        // Gọi VietQR qua client rồi trả taxCode, buyerName và buyerAddress dưới dạng JSON.
        return taxLookup.findBusiness(input.taxCode());
    }

    @PutMapping("/api/v1/accounting/tax-invoices/{id}")
    public Map<String, Object> progress(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody TaxInvoiceService.Progress input
    ) {
        return taxInvoiceService.progress(actor, id, input);
    }

    @PutMapping("/api/v1/accounting/tax-invoices/{id}/buyer")
    public Map<String, Object> updateBuyer(@AuthenticationPrincipal Identity actor, @PathVariable UUID id,
            @RequestBody TaxInvoiceService.BuyerUpdate input) {
        return taxInvoiceService.updateBuyer(actor, id, input);
    }

    @GetMapping("/api/v1/accounting/tax-invoices/unread")
    public Map<String, Object> unread(@AuthenticationPrincipal Identity actor) {
        return taxInvoiceService.unread(actor);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/read")
    public void read(@AuthenticationPrincipal Identity actor, @PathVariable UUID id) {
        taxInvoiceService.read(actor, id);
    }

    @GetMapping("/api/v1/accounting/tax-invoices/meinvoice/config")
    public Map<String,Object> configuration(@AuthenticationPrincipal Identity actor) {return meInvoiceService.configuration(actor);}

    @GetMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/local-demo")
    public ResponseEntity<Map<String,String>> localDemo(@AuthenticationPrincipal Identity actor, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .body(Map.of("html", meInvoiceService.localDemo(actor, id)));
    }

    @RequestMapping(path = {
        "/api/v1/accounting/tax-invoices/{id}/meinvoice/send-email",
        "/api/v1/accounting/tax-invoices/{id}/meinvoice/sample-email",
        "/api/v1/accounting/tax-invoices/{id}/meinvoice/sync-email",
        "/api/v1/accounting/tax-invoices/{id}/meinvoice/template-preview",
        "/api/v1/accounting/tax-invoices/{id}/meinvoice/sample",
        "/api/v1/reception/tax-invoices/{id}/meinvoice/sample"
    })
    public void retiredDemo() {
        throw new AuthFailure(410, "form", "Chức năng mẫu cũ đã gỡ. Hãy dùng luồng SePay eInvoice.");
    }

    @GetMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/templates")
    public List<Map<String,Object>> templates(@AuthenticationPrincipal Identity actor,@PathVariable UUID id) {
        meInvoiceService.requireInvoiceConfiguration();
        return meInvoiceService.templates(actor,id);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/preview")
    public Map<String,Object> preview(@AuthenticationPrincipal Identity actor,@PathVariable UUID id,@RequestBody MeInvoicePayload.Command input) {
        meInvoiceService.requireInvoiceConfiguration();
        return meInvoiceService.preview(actor,id,input);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/issue")
    public Map<String,Object> issue(@AuthenticationPrincipal Identity actor,@PathVariable UUID id,@RequestBody MeInvoicePayload.Command input) {
        meInvoiceService.requireInvoiceConfiguration();
        return meInvoiceService.issue(actor,id,input);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/sync")
    public Map<String,Object> synchronize(@AuthenticationPrincipal Identity actor,@PathVariable UUID id) {return meInvoiceService.synchronize(actor,id);}

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/sepay/resend")
    public Map<String,Object> resendSePay(@AuthenticationPrincipal Identity actor, @PathVariable UUID id,
            @RequestBody MeInvoiceService.SePayResendCommand input) {
        return meInvoiceService.resendSePay(actor, id, input);
    }

    @PostMapping({"/api/v1/accounting/tax-invoices/{id}/meinvoice/view","/api/v1/reception/tax-invoices/{id}/meinvoice/view"})
    public Map<String,Object> view(@AuthenticationPrincipal Identity actor,@PathVariable UUID id) {return meInvoiceService.view(actor,id);}

    @GetMapping({"/api/v1/accounting/tax-invoices/{id}/sepay/{type:pdf|xml}",
        "/api/v1/reception/tax-invoices/{id}/sepay/{type:pdf|xml}"})
    public ResponseEntity<byte[]> sePayFile(@AuthenticationPrincipal Identity actor, @PathVariable UUID id,
            @PathVariable String type) {
        boolean pdf = "pdf".equals(type);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.APPLICATION_XML)
            .header("Content-Disposition", (pdf ? "inline" : "attachment") + "; filename=hoa-don-sepay." + type)
            .body(meInvoiceService.sePayFile(actor, id, type));
    }

}
