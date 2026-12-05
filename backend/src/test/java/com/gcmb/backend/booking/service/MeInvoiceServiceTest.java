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
    final PlatformTransactionManager manager=mock(PlatformTransactionManager.class);
    final AtomicLong version=new AtomicLong(1);
    final AtomicReference<String> state=new AtomicReference<>();
    MeInvoiceService service;

    @BeforeEach void setup() {
        when(manager.getTransaction(any())).thenAnswer(call->new SimpleTransactionStatus());
        var settings=new MeInvoiceSettings(true,"MOCK","sandbox","","","","",false,"");
        service=new MeInvoiceService(invoices,repository,settings,new MeInvoicePayload(),client,sampleMailer,mapper,manager);
        when(invoices.invoiceScope(eq(actor),eq(id),anyBoolean())).thenReturn(Map.of("branch_id",branch));
        when(repository.lockRequestProgress(id)).thenAnswer(call->{
            var row=new HashMap<String,Object>();row.put("version",version.get());row.put("status","REQUESTED");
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

    @Test void matBaoSandboxRetainsProviderNumberWithoutMarkingTheRequestDelivered() {
        state.set(mapper.writeValueAsString(Map.of("mode", "MOCK", "state", "SIMULATED", "invoiceNumber", "MOCK-old")));
        var settings = new MeInvoiceSettings(true, "REAL", "sandbox", "", "", "", "", true, "C26TAT",
            MeInvoiceSettings.MATBAO, "demo-tax", "demo-user", "demo-password", "buyer@example.invalid", id.toString());
        service = new MeInvoiceService(invoices,repository,settings,new MeInvoicePayload(),client,sampleMailer,mapper,manager);
        when(client.publish(anyMap())).thenReturn(Map.of("TransactionID", "provider-id", "InvNo", "12612",
            "InvSeries", "C26TAT", "LookupCode", "provider-reference"));
        var preview = new MeInvoicePayload.Command(1L, "C26TAT", LocalDate.of(2026, 12, 2), Map.of(), false, null);
        String hash = service.preview(actor, id, preview).get("previewHash").toString();
        var issue = new MeInvoicePayload.Command(1L, "C26TAT", preview.invoiceDate(), Map.of(), true, hash);

        service.issue(actor, id, issue);
        service.issue(actor, id, issue);

        var stored = mapper.readTree(state.get());
        assertEquals("PUBLISHED", stored.path("state").asText());
        assertEquals("12612", stored.path("invoiceNumber").asText());
        assertEquals(MeInvoiceSettings.MATBAO, stored.path("provider").asText());
        assertEquals("MOCK-old", stored.path("previousSimulation").path("invoiceNumber").asText());
        assertFalse(stored.has("delivery"));
        assertEquals("/api/v1/accounting/tax-invoices/" + id + "/matbao/pdf", service.view(actor, id).get("url"));
        assertThrows(AuthFailure.class, () -> service.sendEmail(actor, id, emailCommand(version.get(), "buyer@example.invalid", true)));
        verify(client).publish(anyMap());
        verify(repository, times(2)).updateEInvoice(eq(id), anyString(), eq(false), eq(actor.id()));
        verify(repository, never()).updateEInvoiceDelivery(any(), anyString(), anyBoolean(), any());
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
        return new MeInvoiceService(invoices, repository, settings, new MeInvoicePayload(), client, sampleMailer, mapper, manager);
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
