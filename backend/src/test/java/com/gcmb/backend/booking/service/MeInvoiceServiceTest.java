package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class MeInvoiceServiceTest {
    final UUID id=UUID.randomUUID(), branch=UUID.randomUUID();
    final Identity actor=new Identity(UUID.randomUUID(),"test","ACCOUNTANT","/ke-toan",null,null);
    final ObjectMapper mapper=new ObjectMapper();
    final TaxInvoiceService invoices=mock(TaxInvoiceService.class);
    final TaxInvoiceRepository repository=mock(TaxInvoiceRepository.class);
    final MeInvoiceClient client=mock(MeInvoiceClient.class);
    final MeInvoiceSampleMailer sampleMailer=mock(MeInvoiceSampleMailer.class);
    final SePayInvoiceMailer sePayMailer=mock(SePayInvoiceMailer.class);
    final PlatformTransactionManager manager=mock(PlatformTransactionManager.class);
    final AtomicLong version=new AtomicLong(1);
    final AtomicReference<String> state=new AtomicReference<>();
    MeInvoiceService service;

    @BeforeEach void setup() {
        when(manager.getTransaction(any())).thenAnswer(call->new SimpleTransactionStatus());
        var settings=new MeInvoiceSettings(true,"MOCK","sandbox","","","","",false,"");
        service=new MeInvoiceService(invoices,repository,settings,new MeInvoicePayload(),client,sampleMailer,sePayMailer,mapper,manager);
        when(invoices.invoiceScope(eq(actor),eq(id),anyBoolean())).thenReturn(Map.of("branch_id",branch));
        when(repository.lockRequestProgress(id)).thenAnswer(call->{
            var row=new HashMap<String,Object>();row.put("version",version.get());row.put("status","REQUESTED");
            row.put("contact_email","buyer@example.invalid");
            row.put("einvoice",state.get());return List.of(row);
        });
        when(invoices.detail(actor,id)).thenAnswer(call->{
            var request=new HashMap<String,Object>();request.put("version",version.get());
            request.put("buyerName","Khách thử");request.put("taxCode","0123456789");
            request.put("buyerAddress","Địa chỉ kiểm thử");request.put("contactEmail","buyer@example.invalid");
            request.put("eInvoice",state.get()==null?Map.of():mapper.readValue(state.get(),Map.class));
            var lines=List.of(MeInvoicePayloadTest.line("ROOM:a","ROOM",100000));
            var snapshot=new CheckoutVatPolicy(true).calculate(lines,java.math.BigDecimal.ZERO,Map.of(),LocalDate.of(2026,12,2));
            return Map.of("request",request,"bill",Map.of("status","SETTLED","grossAmount",100000,
                "discountAmount",0,"amount",snapshot.get("totalAmount"),"vatSnapshot",snapshot,"lines",lines));
        });
        doAnswer(call->{state.set(call.getArgument(1));version.incrementAndGet();return null;})
            .when(repository).updateEInvoice(eq(id),anyString(),anyBoolean(),eq(actor.id()));
        doAnswer(call->{state.set(call.getArgument(1));version.incrementAndGet();return null;})
            .when(repository).updateEInvoiceDelivery(eq(id),anyString(),anyBoolean(),eq(actor.id()));
        when(client.publish(anyMap())).thenReturn(Map.of("TransactionID","MOCK-ref","InvNo","MOCK-number","InvSeries","MOCK-2026"));
    }
    MeInvoicePayload.Command command(String hash,boolean confirmed) {
        return new MeInvoicePayload.Command(1L,"MOCK-2026",LocalDate.of(2026,12,2),Map.of(),confirmed,hash);
    }
    String previewHash() {return service.preview(actor,id,command(null,false)).get("previewHash").toString();}
    @Test void duplicateConfirmedSubmissionDoesNotPublishAgain() {
        String hash=previewHash();var input=command(hash,true);
        service.issue(actor,id,input);service.issue(actor,id,input);
        verify(client,times(1)).publish(anyMap());
        verify(repository,times(2)).updateEInvoice(eq(id),anyString(),eq(false),eq(actor.id()));
        assertEquals("SIMULATED",mapper.readTree(state.get()).path("state").asText());
    }

    @Test void historicalProviderRecordsCannotBeReissuedOrSynchronizedThroughSePay() {
        configureSePayResend("sandbox");
        String archived = mapper.writeValueAsString(Map.of("provider", "LEGACY", "mode", "REAL",
            "state", "PUBLISHED", "invoiceNumber", "12612"));
        state.set(archived);
        assertThrows(AuthFailure.class, () -> service.issue(actor, id, command("hash", true)));
        assertThrows(AuthFailure.class, () -> service.synchronize(actor, id));
        assertThrows(AuthFailure.class, () -> service.view(actor, id));
        assertThrows(AuthFailure.class, () -> service.sePayFile(actor, id, "pdf"));
        assertEquals(archived, state.get());
        verifyNoInteractions(client);
    }

    @Test void unsupportedSePayAccountCannotSynchronizeOrFetchDocuments() {
        configureSePayResend("sandbox");
        doThrow(new SePayEInvoiceClient.UnsupportedIssuer("Nhà phát hành chưa được hỗ trợ."))
            .when(client).requireSePayAccount();
        assertEquals(409, assertThrows(AuthFailure.class, () -> service.synchronize(actor, id)).status());
        assertEquals(409, assertThrows(AuthFailure.class, () -> service.sePayFile(actor, id, "pdf")).status());
        verify(client, never()).sePayEmailStatus(anyString(), anyString());
        verify(client, never()).sePayFile(anyString(), anyString(), anyString());
    }

    @Test void configurationReportsAnUnsupportedLinkedIssuerBeforeShowingIssuanceControls() {
        configureSePayResend("sandbox");
        when(repository.isActiveAccountInScope(actor.id(), actor.role(), actor.branchId())).thenReturn(true);
        doThrow(new SePayEInvoiceClient.UnsupportedIssuer("Nhà phát hành liên kết cần được xác nhận."))
            .when(client).requireSePayAccount();
        var config = service.configuration(actor);
        assertEquals(false, config.get("ready"));
        assertEquals("Nhà phát hành liên kết cần được xác nhận.", config.get("reason"));
        assertEquals(false, config.get("sePayResendReady"));
        assertEquals(true, config.get("localDemoAvailable"));
    }

    @Test void localDemoUsesSettledAmountsAndDoesNotWriteOrContactProviders() {
        configureSePayResend("sandbox");
        String html = service.localDemo(actor, id);

        assertTrue(html.contains("KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ"));
        assertTrue(html.contains("GCMB-DEMO-"));
        assertTrue(html.contains("<dd class=\"total\">100.000 ₫</dd>"));
        assertTrue(html.contains("gcmb-demo@example.invalid"));
        assertFalse(html.contains("buyer@example.invalid"));
        assertFalse(html.contains("0123456789"));
        verify(invoices).invoiceScope(actor, id, false);
        verifyNoInteractions(client, repository, sampleMailer, sePayMailer);
    }

    @Test void localDemoIsUnavailableInProduction() {
        configureSePayResend("production");
        assertEquals(409, assertThrows(AuthFailure.class, () -> service.localDemo(actor, id)).status());
        verify(invoices, never()).detail(actor, id);
    }

    @Test void sePayTracksOnePublicationAndStoresSandboxEmailWithoutMarkingDelivery() {
        var settings = new MeInvoiceSettings(true, "REAL", "sandbox", "", "", "", "", true, "",
            MeInvoiceSettings.SEPAY, "client", "secret", UUID.randomUUID().toString());
        service = new MeInvoiceService(invoices, repository, settings, new MeInvoicePayload(), client, sampleMailer, sePayMailer, mapper, manager);
        when(client.publishSePay(anyMap())).thenReturn("tracking-01");
        var today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var preview = new MeInvoicePayload.Command(1L, "C26TSE", today, Map.of(), false, null);
        var prepared = service.preview(actor, id, preview);
        var payload = (Map<?,?>) prepared.get("payload");
        assertEquals("buyer@example.invalid", payload.get("BuyerEmail"));
        assertEquals("Khách kiểm thử", payload.get("BuyerLegalName"));
        assertEquals("", payload.get("BuyerTaxCode"));
        var issue = new MeInvoicePayload.Command(1L, "C26TSE", today, Map.of(), true, prepared.get("previewHash").toString());

        service.issue(actor, id, issue);
        assertThrows(AuthFailure.class, () -> service.issue(actor, id, issue));
        verify(client, times(1)).publishSePay(anyMap());
        assertEquals("tracking-01", mapper.readTree(state.get()).path("transactionId").asText());

        var wrongTotal = Map.of("status", "issued", "invoice_number", "123", "reference_code", id.toString(),
            "total_before_tax", payload.get("TotalAmountWithoutVATOC"), "tax_amount", payload.get("TotalVATAmountOC"), "total_amount", 1);
        var issued = new HashMap<>(wrongTotal);
        issued.put("total_amount", payload.get("TotalAmountOC"));
        when(client.sePayStatus("tracking-01"))
            .thenThrow(new MeInvoiceClient.Failure(false, "SePay eInvoice trả lỗi HTTP 500."))
            .thenReturn(
            mapper.valueToTree(Map.of("status", "Success", "invoice", wrongTotal)),
            mapper.valueToTree(Map.of("status", "Success", "invoice", issued)));
        when(client.sePayEmailStatus(id.toString(), "buyer@example.invalid")).thenReturn(Map.of("status", "sent"));

        assertEquals(502, assertThrows(AuthFailure.class, () -> service.synchronize(actor, id)).status());
        service.synchronize(actor, id);
        assertEquals("UNKNOWN", mapper.readTree(state.get()).path("state").asText());
        verify(client, never()).sePayEmailStatus(anyString(), anyString());

        service.synchronize(actor, id);
        var stored = mapper.readTree(state.get());
        assertEquals("ISSUED", stored.path("state").asText());
        assertEquals("123", stored.path("invoiceNumber").asText());
        assertEquals("sent", stored.path("emailStatus").asText());
        assertEquals("buyer@example.invalid", stored.path("recipientEmail").asText());
        assertEquals("/api/v1/accounting/tax-invoices/" + id + "/sepay/xml", service.view(actor, id).get("xmlUrl"));
        verify(repository, never()).updateEInvoice(eq(id), anyString(), eq(true), eq(actor.id()));
        verify(repository, never()).updateEInvoiceDelivery(any(), anyString(), anyBoolean(), any());
    }

    @Test void keepsPollingWhenTheAcceptedTrackingCodeMatchesTheReferenceAndTheInvoiceIsNotYetVisible() {
        configureSePayResend("sandbox");
        state.set(null);
        String reference = id.toString();
        when(client.publishSePay(anyMap())).thenReturn(reference);
        var today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var prepared = service.preview(actor, id, new MeInvoicePayload.Command(1L, "C26TSE", today, Map.of(), false, null));
        var payload = (Map<?,?>) prepared.get("payload");
        var issue = new MeInvoicePayload.Command(1L, "C26TSE", today, Map.of(), true, prepared.get("previewHash").toString());
        service.issue(actor, id, issue);
        String pending = state.get();
        long pendingVersion = version.get();

        var issued = Map.of("status", "issued", "invoice_number", "123", "reference_code", reference,
            "total_before_tax", payload.get("TotalAmountWithoutVATOC"), "tax_amount", payload.get("TotalVATAmountOC"),
            "total_amount", payload.get("TotalAmountOC"));
        when(client.sePayStatus(reference))
            .thenThrow(new SePayEInvoiceClient.InvoiceLookupNotFound("Trạng thái chưa tìm thấy (HTTP 404)."))
            .thenReturn(mapper.valueToTree(Map.of("reference_code", reference, "status", "Success", "invoice", issued)));
        when(client.sePayInvoice(reference))
            .thenThrow(new SePayEInvoiceClient.InvoiceLookupNotFound("Hóa đơn chưa tìm thấy (HTTP 404)."));
        when(client.sePayEmailStatus(reference, "buyer@example.invalid")).thenReturn(Map.of("status", "sent"));

        service.synchronize(actor, id);
        assertEquals(pending, state.get());
        assertEquals(pendingVersion, version.get());
        assertEquals("Pending", mapper.readTree(state.get()).path("providerStatus").asText());

        service.synchronize(actor, id);
        assertEquals("ISSUED", mapper.readTree(state.get()).path("state").asText());
        assertEquals("123", mapper.readTree(state.get()).path("invoiceNumber").asText());
        verify(client, times(2)).sePayStatus(reference);
        verify(client).sePayInvoice(reference);
        verify(client).publishSePay(anyMap());
    }

    @Test void sandboxOptInUsesSavedTestBuyerAndRequiresASeparateConfirmationHash() {
        var settings = new MeInvoiceSettings(true, "REAL", "sandbox", "", "", "", "", true, "",
            MeInvoiceSettings.SEPAY, "client", "secret", UUID.randomUUID().toString());
        service = new MeInvoiceService(invoices, repository, settings, new MeInvoicePayload(), client, sampleMailer, sePayMailer, mapper, manager);
        var today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var masked = service.preview(actor, id, new MeInvoicePayload.Command(1L, "C26TSE", today, null, false, null));
        var optedIn = service.preview(actor, id, new MeInvoicePayload.Command(1L, "C26TSE", today, null, false, null, true));
        var payload = (Map<?,?>) optedIn.get("payload");
        assertEquals("Khách thử", payload.get("BuyerLegalName"));
        assertEquals("0123456789", payload.get("BuyerTaxCode"));
        assertEquals("Địa chỉ kiểm thử", payload.get("BuyerAddress"));
        assertEquals("buyer@example.invalid", payload.get("BuyerEmail"));
        assertThrows(AuthFailure.class, () -> service.issue(actor, id,
            new MeInvoicePayload.Command(1L, "C26TSE", today, null, true, masked.get("previewHash").toString(), true)));
        verify(client, never()).publishSePay(anyMap());
    }

    @Test void recoversIssuedInvoiceAndOriginalFilesByReferenceWhenCreateResponseWasLost() {
        configureSePayResend("sandbox");
        state.set(null);
        when(client.publishSePay(anyMap())).thenThrow(new MeInvoiceClient.Failure(true));
        var today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var prepared = service.preview(actor, id, new MeInvoicePayload.Command(1L, "C26TSE", today, Map.of(), false, null));
        var payload = (Map<?,?>) prepared.get("payload");
        var issue = new MeInvoicePayload.Command(1L, "C26TSE", today, Map.of(), true, prepared.get("previewHash").toString());
        service.issue(actor, id, issue);
        assertEquals("UNKNOWN", mapper.readTree(state.get()).path("state").asText());
        assertThrows(AuthFailure.class, () -> service.issue(actor, id, issue));

        var link = java.net.URI.create("https://invoice.example.invalid/lookup");
        var remote = new HashMap<>(Map.of("status", "issued", "invoice_number", "123", "reference_code", id.toString(),
            "total_before_tax", payload.get("TotalAmountWithoutVATOC"), "tax_amount", payload.get("TotalVATAmountOC"),
            "total_amount", payload.get("TotalAmountOC"), "buyer", Map.of("email", "other@example.invalid"),
            "pdf_url", link.toString()));
        when(client.sePayInvoice(id.toString()))
            .thenThrow(new SePayEInvoiceClient.InvoiceLookupNotFound("Hóa đơn chưa tìm thấy (HTTP 404)."))
            .thenAnswer(call -> mapper.valueToTree(remote));
        String pending = state.get();
        service.synchronize(actor, id);
        assertEquals(pending, state.get());
        assertThrows(AuthFailure.class, () -> service.synchronize(actor, id));
        remote.put("buyer", Map.of("email", "buyer@example.invalid"));
        remote.put("total_amount", 1);
        service.synchronize(actor, id);
        assertEquals("UNKNOWN", mapper.readTree(state.get()).path("state").asText());
        verifyNoInteractions(sePayMailer);

        remote.put("total_amount", payload.get("TotalAmountOC"));
        when(client.sePayEmailStatus(id.toString(), "buyer@example.invalid")).thenReturn(Map.of("status", "sent"));
        service.synchronize(actor, id);
        var stored = mapper.readTree(state.get());
        assertEquals("ISSUED", stored.path("state").asText());
        assertEquals("123", stored.path("invoiceNumber").asText());
        assertEquals("sent", stored.path("emailStatus").asText());
        assertEquals(id.toString(), stored.path("refId").asText());
        assertFalse(stored.has("transactionId"));
        verify(client, never()).sePayStatus(anyString());
        verify(client, times(1)).publishSePay(anyMap());

        byte[] pdf = {1, 2};
        when(client.sePayFile(id.toString(), "pdf", link.toString())).thenReturn(pdf);
        assertArrayEquals(pdf, service.sePayFile(actor, id, "pdf"));
        service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(version.get(),
            MeInvoiceService.SePayResendReason.SANDBOX_DEMO, true));
        verify(client, never()).sePayFile(anyString(), eq("xml"), anyString());
        verify(sePayMailer).send("buyer@example.invalid", "123", link, pdf);
    }

    @Test void resendsTheOriginalPdfToTheIssuedAddressOnlyAfterFinalProviderFailure() {
        configureSePayResend("production");
        byte[] pdf = {1, 2};
        String recipient = "issued-buyer@example.invalid";
        var link = java.net.URI.create("https://invoice.example.invalid/lookup?code=test");
        when(client.sePayEmailStatus(id.toString(), recipient)).thenReturn(Map.of("status", "permanent_failed"));
        when(client.sePayInvoice(id.toString())).thenReturn(mapper.valueToTree(Map.of("reference_code", id.toString(),
            "invoice_number", "359410", "status", "issued", "buyer", Map.of("email", recipient), "pdf_url", link.toString())));
        when(client.sePayFile("tracking-01", "pdf", "")).thenReturn(pdf);
        var command = new MeInvoiceService.SePayResendCommand(1L, MeInvoiceService.SePayResendReason.SEPAY_FAILED, true);

        service.resendSePay(actor, id, command);
        assertThrows(AuthFailure.class, () -> service.resendSePay(actor, id, command));
        assertThrows(AuthFailure.class, () -> service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(
            version.get(), MeInvoiceService.SePayResendReason.SEPAY_FAILED, true)));
        verify(client, never()).sePayFile(anyString(), eq("xml"), anyString());
        verify(sePayMailer, times(1)).send(recipient, "359410", link, pdf);
        assertEquals("SMTP_ACCEPTED", mapper.readTree(state.get()).path("sePayResend").path("status").asText());
        verify(repository, never()).updateEInvoiceDelivery(eq(id), anyString(), eq(true), eq(actor.id()));
    }

    @Test void waitingForAnotherSePayAttemptDoesNotSendAndCustomerRequestCanUseFallback() {
        configureSePayResend("production");
        String recipient = "issued-buyer@example.invalid";
        when(client.sePayEmailStatus(id.toString(), recipient)).thenReturn(Map.of("status", "retrying"));
        service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(1L,
            MeInvoiceService.SePayResendReason.SEPAY_FAILED, true));
        verify(client, never()).sePayInvoice(anyString());
        verify(sePayMailer, never()).send(anyString(), anyString(), any(), any());

        var link = java.net.URI.create("https://invoice.example.invalid/lookup?code=customer");
        when(client.sePayInvoice(id.toString())).thenReturn(mapper.valueToTree(Map.of("reference_code", id.toString(),
            "invoice_number", "359410", "status", "issued", "buyer", Map.of("email", recipient), "pdf_url", link.toString())));
        byte[] pdf = {1, 2};
        when(client.sePayFile("tracking-01", "pdf", "")).thenReturn(pdf);
        service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(version.get(),
            MeInvoiceService.SePayResendReason.CUSTOMER_REQUEST, true));
        verify(client, times(1)).sePayEmailStatus(id.toString(), recipient);
        verify(client, never()).sePayFile(anyString(), eq("xml"), anyString());
        verify(sePayMailer).send(recipient, "359410", link, pdf);
    }

    @Test void sandboxSendsTheOriginalPdfToRequestEmailAndRetainsSeparateXmlDownload() {
        configureSePayResend("sandbox");
        assertThrows(AuthFailure.class, () -> service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(1L,
            MeInvoiceService.SePayResendReason.CUSTOMER_REQUEST, true)));
        verifyNoInteractions(client, sePayMailer);

        var link = java.net.URI.create("https://invoice.example.invalid/demo?code=customer");
        var remote = new HashMap<>(Map.<String,Object>of("reference_code", id.toString(), "invoice_number", "359410",
            "status", "issued", "buyer", Map.of("email", "other@example.invalid"), "pdf_url", link.toString()));
        when(client.sePayInvoice(id.toString())).thenAnswer(call -> mapper.valueToTree(remote));
        var reason = MeInvoiceService.SePayResendReason.SANDBOX_DEMO;
        assertThrows(AuthFailure.class, () -> service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(1L, reason, false)));
        service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(1L, reason, true));
        verify(client, never()).sePayFile(anyString(), anyString(), anyString());
        verify(sePayMailer, never()).send(anyString(), anyString(), any(), any());

        remote.put("invoice_number", "359411");
        assertEquals(502, assertThrows(AuthFailure.class, () -> service.sePayFile(actor, id, "xml")).status());
        verify(client, never()).sePayFile(anyString(), anyString(), anyString());

        remote.put("invoice_number", "359410");
        remote.put("buyer", Map.of("email", "issued-buyer@example.invalid"));
        String xmlLink = "https://beta-portalv2.mifi.vn/DownloadXml.aspx?key=test";
        remote.put("xml_url", xmlLink);
        byte[] pdf = {1, 2}, xml = {3, 4};
        when(client.sePayFile("tracking-01", "pdf", link.toString())).thenReturn(pdf);
        when(client.sePayFile("tracking-01", "xml", xmlLink)).thenReturn(xml);
        doThrow(new SePayEInvoiceClient.AccountDetailsUnavailable("SePay không trả chi tiết tài khoản Sandbox."))
            .when(client).requireSePayAccount();
        assertArrayEquals(xml, service.sePayFile(actor, id, "xml"));
        service.resendSePay(actor, id, new MeInvoiceService.SePayResendCommand(version.get(), reason, true));
        verify(client, never()).sePayEmailStatus(anyString(), anyString());
        verify(client, times(1)).sePayFile(anyString(), eq("xml"), anyString());
        verify(sePayMailer).send("buyer@example.invalid", "359410", link, pdf);
        var delivery = mapper.readTree(state.get()).path("sePayResend");
        assertEquals("SMTP_ACCEPTED", delivery.path("status").asText());
        assertEquals("Máy chủ thư GCMB đã tiếp nhận email hóa đơn. Vui lòng kiểm tra hộp thư người nhận.", delivery.path("message").asText());
        verify(repository, never()).updateEInvoiceDelivery(eq(id), anyString(), eq(true), eq(actor.id()));
    }

    private void configureSePayResend(String environment) {
        String account = UUID.randomUUID().toString();
        var settings = new MeInvoiceSettings(true, "REAL", environment, "", "", "", "", true, "", MeInvoiceSettings.SEPAY,
            "client", "secret", account);
        service = new MeInvoiceService(invoices, repository, settings, new MeInvoicePayload(), client, sampleMailer, sePayMailer, mapper, manager);
        state.set(mapper.writeValueAsString(Map.of("provider", MeInvoiceSettings.SEPAY, "providerAccountId", account,
            "mode", "REAL", "environment", environment, "state", "ISSUED", "invoiceNumber", "359410",
            "transactionId", "tracking-01", "payload", Map.of("BuyerEmail", "issued-buyer@example.invalid"))));
        when(sePayMailer.ready()).thenReturn(true);
    }
    @Test void ambiguousOutcomeBlocksAnotherIssueAttempt() {
        when(client.publish(anyMap())).thenThrow(new MeInvoiceClient.Failure(true));
        String hash=previewHash();service.issue(actor,id,command(hash,true));
        assertEquals("UNKNOWN",mapper.readTree(state.get()).path("state").asText());
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command(hash,true)));
        verify(client,times(1)).publish(anyMap());
    }
    @Test void confirmationAndMatchingPreviewAreRequiredBeforeClaiming() {
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command("wrong",false)));
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command("wrong",true)));
        verifyNoInteractions(client);
        verify(repository,never()).updateEInvoice(any(),anyString(),anyBoolean(),any());
    }
    @Test void staleVersionDoesNotPublish() {
        String hash=previewHash();version.set(5);
        assertThrows(AuthFailure.class,()->service.issue(actor,id,command(hash,true)));
        verifyNoInteractions(client);
    }

    @Test void sandboxTemplatePreviewChecksCurrentHashAndCallsMisaAfterDatabaseValidation() {
        var sandbox = realService("sandbox");
        String hash = sandbox.preview(actor, id, command(null, false)).get("previewHash").toString();
        String url = "https://test.download.meinvoice.vn/tra-cuu/downloadhandler.ashx?type=pdf&ext=test";
        when(client.templatePreview(anyMap())).thenAnswer(call -> {
            verify(manager, times(2)).commit(any());
            Map<String,Object> invoice = call.getArgument(0);
            assertEquals(id.toString(), invoice.get("RefID"));
            return url;
        });

        assertEquals(Map.of("url", url, "expiresInSeconds", 30), sandbox.templatePreview(actor, id, command(hash, false)));

        verify(client).templatePreview(anyMap());
        verify(repository, never()).updateEInvoice(any(), anyString(), anyBoolean(), any());
    }

    @Test void skipsMisaTemplateCallWithStaleDataOrNonSandboxConfiguration() {
        var sandbox = realService("sandbox");
        String hash = sandbox.preview(actor, id, command(null, false)).get("previewHash").toString();

        assertEquals(409, assertThrows(AuthFailure.class,
            () -> sandbox.templatePreview(actor, id, command("wrong", false))).status());
        assertEquals(409, assertThrows(AuthFailure.class,
            () -> realService("production").templatePreview(actor, id, command(hash, false))).status());
        assertEquals(409, assertThrows(AuthFailure.class,
            () -> service.templatePreview(actor, id, command(hash, false))).status());
        version.set(2);
        assertEquals(409, assertThrows(AuthFailure.class,
            () -> sandbox.templatePreview(actor, id, command(hash, false))).status());
        verifyNoInteractions(client);
    }

    @Test void providerResultIsSavedUsingTheAuthorizedClaimEvenIfScopeChangesMidFlight() {
        String hash=previewHash();
        when(client.publish(anyMap())).thenAnswer(call->{
            when(invoices.invoiceScope(actor,id,true)).thenThrow(new AuthFailure(403,"form","Branch suspended"));
            return Map.of("TransactionID","MOCK-ref","InvNo","MOCK-number","InvSeries","MOCK-2026");
        });
        service.issue(actor,id,command(hash,true));
        assertEquals("SIMULATED",mapper.readTree(state.get()).path("state").asText());
    }

    @Test void simulatedEmailUsesNoProviderAndIsIdempotentForTheSameRecipient() {
        seedInvoice("MOCK", "sandbox", "SIMULATED");
        var command = emailCommand(1L, "Buyer@example.invalid", true);

        service.sendEmail(actor, id, command);
        service.sendEmail(actor, id, command);

        assertEquals("SIMULATED", emailState());
        assertEquals("local", mapper.readTree(state.get()).path("delivery").path("environment").asText());
        assertEquals("buyer@example.invalid", mapper.readTree(state.get()).path("delivery").path("recipientEmail").asText());
        verifyNoInteractions(client);
        verify(repository).updateEInvoiceDelivery(eq(id), anyString(), eq(false), eq(actor.id()));
        verify(repository).insertAudit(eq(actor.id()), eq(branch), eq("SIMULATE_MEINVOICE_EMAIL"), eq(id),
            argThat(json -> !json.contains("buyer@example.invalid") && !json.contains("recipientName")));
    }

    @Test void emailRequiresAConfirmedSingleRecipientAndTheCorrectInvoiceEnvironment() {
        seedInvoice("REAL", "production", "ISSUED");
        var sandbox = realService("sandbox");

        assertEquals(400, assertThrows(AuthFailure.class,
            () -> sandbox.sendEmail(actor, id, emailCommand(1L, "buyer@example.invalid", false))).status());
        assertEquals(400, assertThrows(AuthFailure.class,
            () -> sandbox.sendEmail(actor, id, emailCommand(1L, "buyer@example.invalid;other@example.invalid", true))).status());
        assertEquals(409, assertThrows(AuthFailure.class,
            () -> sandbox.sendEmail(actor, id, emailCommand(1L, "buyer@example.invalid", true))).status());

        verifyNoInteractions(client);
        verify(repository, never()).updateEInvoiceDelivery(any(), anyString(), anyBoolean(), any());
    }

    @Test void queuedSandboxEmailIsOnlySentAfterPositiveProviderStatus() {
        seedInvoice("REAL", "sandbox", "ISSUED");
        var sandbox = realService("sandbox");
        var command = emailCommand(1L, "buyer@example.invalid", true);
        when(client.sendEmail("lookup", "Khách thử", "buyer@example.invalid")).thenReturn(4);
        when(client.emailSent("lookup")).thenReturn(false, true);

        sandbox.sendEmail(actor, id, command);
        assertEquals("QUEUED", emailState());
        sandbox.sendEmail(actor, id, command);
        assertEquals(409, assertThrows(AuthFailure.class,
            () -> sandbox.sendEmail(actor, id, emailCommand(version.get(), "other@example.invalid", true))).status());
        sandbox.synchronizeEmail(actor, id);
        assertEquals("QUEUED", emailState());
        sandbox.synchronizeEmail(actor, id);
        assertEquals("SENT", emailState());

        verify(client).sendEmail("lookup", "Khách thử", "buyer@example.invalid");
        verify(repository, times(3)).updateEInvoiceDelivery(eq(id), anyString(), eq(false), eq(actor.id()));
    }

    @Test void uncertainProviderFailureDoesNotSendAgainBeforeReconciliation() {
        seedInvoice("REAL", "sandbox", "ISSUED");
        var sandbox = realService("sandbox");
        var command = emailCommand(1L, "buyer@example.invalid", true);
        when(client.sendEmail("lookup", "Khách thử", "buyer@example.invalid")).thenThrow(new MeInvoiceClient.Failure(true));

        sandbox.sendEmail(actor, id, command);
        assertEquals("UNKNOWN", emailState());
        sandbox.sendEmail(actor, id, command);
        assertEquals("UNKNOWN", emailState());

        verify(client).sendEmail("lookup", "Khách thử", "buyer@example.invalid");
    }

    @Test void confirmedProductionEmailClosesBusinessDeliveryAndRetainsItsClaimWhenScopeChanges() {
        seedInvoice("REAL", "production", "ISSUED");
        var production = realService("production");
        when(client.sendEmail("lookup", "Khách thử", "buyer@example.invalid")).thenAnswer(call -> {
            when(invoices.invoiceScope(actor,id,true)).thenThrow(new AuthFailure(403,"form","Branch suspended"));
            return 3;
        });

        production.sendEmail(actor, id, emailCommand(1L, "buyer@example.invalid", true));

        assertEquals("SENT", emailState());
        verify(repository).updateEInvoiceDelivery(eq(id), anyString(), eq(true), eq(actor.id()));
    }

    @Test void realSampleEmailCanFollowAnOlderSimulationAndIsNotARealInvoiceDelivery() {
        when(sampleMailer.enabled()).thenReturn(true);
        when(sampleMailer.ready()).thenReturn(true);
        state.set(mapper.writeValueAsString(Map.of("mode", "MOCK", "state", "SIMULATED", "payload", Map.of(),
            "delivery", Map.of("status", "SIMULATED", "recipientEmail", "buyer@example.invalid"))));
        var input = emailCommand(1L, "buyer@example.invalid", true);
        doAnswer(call -> {
            assertEquals("SENDING", mapper.readTree(state.get()).path("sampleDelivery").path("status").asText());
            return null;
        }).when(sampleMailer).send(eq("Khách thử"), eq("buyer@example.invalid"), any());

        service.sendSampleEmail(actor, id, input);
        service.sendSampleEmail(actor, id, input);

        var stored = mapper.readTree(state.get());
        assertEquals("SMTP_ACCEPTED", stored.path("sampleDelivery").path("status").asText());
        assertEquals("SIMULATED", stored.path("delivery").path("status").asText());
        verify(sampleMailer).send(eq("Khách thử"), eq("buyer@example.invalid"), any());
        verify(repository, times(2)).updateEInvoiceDelivery(eq(id), anyString(), eq(false), eq(actor.id()));
        verify(repository).insertAudit(eq(actor.id()), eq(branch), eq("RESULT_SAMPLE_EMAIL"), eq(id),
            argThat(json -> !json.contains("buyer@example.invalid") && !json.contains("recipientName")));
        verifyNoInteractions(client);
    }

    @Test void sampleEmailDoesNotSendAnUnissuedInvoiceOrAnUnconfirmedRequest() {
        when(sampleMailer.enabled()).thenReturn(true);
        when(sampleMailer.ready()).thenReturn(true);
        seedInvoice("MOCK", "sandbox", "SENDING");

        assertEquals(400, assertThrows(AuthFailure.class, () ->
            service.sendSampleEmail(actor, id, emailCommand(1L, "buyer@example.invalid", false))).status());
        assertEquals(409, assertThrows(AuthFailure.class, () ->
            service.sendSampleEmail(actor, id, emailCommand(1L, "buyer@example.invalid", true))).status());
        verify(sampleMailer, never()).send(anyString(), anyString(), any());
        verify(repository, never()).updateEInvoiceDelivery(any(), anyString(), anyBoolean(), any());
    }

    @Test void uncertainSampleEmailOutcomeDoesNotRetryTheSameInvoice() {
        when(sampleMailer.enabled()).thenReturn(true);
        when(sampleMailer.ready()).thenReturn(true);
        state.set(mapper.writeValueAsString(Map.of("mode", "MOCK", "state", "SIMULATED", "payload", Map.of())));
        doThrow(new MeInvoiceSampleMailer.MailFailure(true)).when(sampleMailer).send(anyString(), anyString(), any());
        var input = emailCommand(1L, "buyer@example.invalid", true);

        service.sendSampleEmail(actor, id, input);
        service.sendSampleEmail(actor, id, input);

        assertEquals("UNKNOWN", mapper.readTree(state.get()).path("sampleDelivery").path("status").asText());
        verify(sampleMailer).send(eq("Khách thử"), eq("buyer@example.invalid"), any());
    }

    private MeInvoiceService realService(String environment) {
        var settings = new MeInvoiceSettings(true, "REAL", environment, "test-token", "tax", "seller", "address", true, "");
        return new MeInvoiceService(invoices, repository, settings, new MeInvoicePayload(), client, sampleMailer, sePayMailer, mapper, manager);
    }

    private void seedInvoice(String mode, String environment, String status) {
        state.set(mapper.writeValueAsString(Map.of("mode", mode, "environment", environment,
            "state", status, "transactionId", "lookup")));
    }

    private String emailState() {
        return mapper.readTree(state.get()).path("delivery").path("status").asText();
    }

    private MeInvoiceService.EmailCommand emailCommand(Long version, String email, boolean confirmed) {
        return new MeInvoiceService.EmailCommand(version, "Khách thử", email, confirmed);
    }
}
