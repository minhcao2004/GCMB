/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: UC-127, lễ tân gửi yêu cầu; kế toán nhận và cập nhật tiến độ hóa đơn.
 */
package com.gcmb.backend.booking.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.service.TaxInvoiceService;
import com.gcmb.backend.booking.service.MeInvoiceService;
import com.gcmb.backend.booking.service.MeInvoicePayload;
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

    public TaxInvoiceController(TaxInvoiceService taxInvoiceService,MeInvoiceService meInvoiceService) {
        this.taxInvoiceService = taxInvoiceService;
        this.meInvoiceService = meInvoiceService;
    }

    @GetMapping({ "/api/v1/reception/tax-invoices", "/api/v1/accounting/tax-invoices" })
    public List<Map<String, Object>> list(@AuthenticationPrincipal Identity actor) {
        return taxInvoiceService.list(actor);
    }

    @GetMapping({ "/api/v1/reception/tax-invoices/{id}", "/api/v1/accounting/tax-invoices/{id}" })
    public Map<String, Object> detail(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id
    ) {
        return taxInvoiceService.detail(actor, id);
    }

    @PostMapping("/api/v1/reception/tax-invoices/{id}")
    public Map<String, Object> create(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody TaxInvoiceService.Request input
    ) {
        return taxInvoiceService.create(actor, id, input);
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

    @GetMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/templates")
    public List<Map<String,Object>> templates(@AuthenticationPrincipal Identity actor,@PathVariable UUID id) {
        return meInvoiceService.templates(actor,id);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/preview")
    public Map<String,Object> preview(@AuthenticationPrincipal Identity actor,@PathVariable UUID id,@RequestBody MeInvoicePayload.Command input) {
        return meInvoiceService.preview(actor,id,input);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/template-preview")
    public Map<String,Object> templatePreview(@AuthenticationPrincipal Identity actor, @PathVariable UUID id,
            @RequestBody MeInvoicePayload.Command input) {
        return meInvoiceService.templatePreview(actor, id, input);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/issue")
    public Map<String,Object> issue(@AuthenticationPrincipal Identity actor,@PathVariable UUID id,@RequestBody MeInvoicePayload.Command input) {
        return meInvoiceService.issue(actor,id,input);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/sync")
    public Map<String,Object> synchronize(@AuthenticationPrincipal Identity actor,@PathVariable UUID id) {return meInvoiceService.synchronize(actor,id);}

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/send-email")
    public Map<String,Object> sendEmail(@AuthenticationPrincipal Identity actor, @PathVariable UUID id,
            @RequestBody MeInvoiceService.EmailCommand input) {
        return meInvoiceService.sendEmail(actor, id, input);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/sync-email")
    public Map<String,Object> synchronizeEmail(@AuthenticationPrincipal Identity actor, @PathVariable UUID id) {
        return meInvoiceService.synchronizeEmail(actor, id);
    }

    @PostMapping("/api/v1/accounting/tax-invoices/{id}/meinvoice/sample-email")
    public Map<String,Object> sendSampleEmail(@AuthenticationPrincipal Identity actor, @PathVariable UUID id,
            @RequestBody MeInvoiceService.EmailCommand input) {
        return meInvoiceService.sendSampleEmail(actor, id, input);
    }

    @PostMapping({"/api/v1/accounting/tax-invoices/{id}/meinvoice/view","/api/v1/reception/tax-invoices/{id}/meinvoice/view"})
    public Map<String,Object> view(@AuthenticationPrincipal Identity actor,@PathVariable UUID id) {return meInvoiceService.view(actor,id);}

    @GetMapping({"/api/v1/accounting/tax-invoices/{id}/meinvoice/sample", "/api/v1/reception/tax-invoices/{id}/meinvoice/sample"})
    public ResponseEntity<String> simulatedDocument(@AuthenticationPrincipal Identity actor, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.parseMediaType("text/html;charset=UTF-8"))
            .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'")
            .body(meInvoiceService.simulatedDocument(actor, id));
    }
}
