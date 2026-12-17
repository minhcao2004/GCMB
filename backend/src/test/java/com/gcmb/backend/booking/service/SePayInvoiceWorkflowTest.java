package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

class SePayInvoiceWorkflowTest {
    private static final UUID BOOKING = UUID.randomUUID();
    private static final UUID BRANCH = UUID.randomUUID();
    private static final Identity ACCOUNTANT = new Identity(UUID.randomUUID(), "accountant", "ACCOUNTANT", "/ke-toan", null, null);
    private static final String ACCOUNT = "9b3333a3-660b-4f0a-89ab-6980ac6c69db";
    private static final String EMAIL = "buyer@example.invalid";
    private static final String SERIES = "C26TAT";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final TaxInvoiceService invoices = mock(TaxInvoiceService.class);
    private final TaxInvoiceRepository repository = mock(TaxInvoiceRepository.class);
    private final MeInvoiceClient client = mock(MeInvoiceClient.class);
    private final MeInvoiceSampleMailer sampleMailer = mock(MeInvoiceSampleMailer.class);
    private final SePayInvoiceMailer mailer = mock(SePayInvoiceMailer.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final AtomicReference<String> stored = new AtomicReference<>();
    private final MeInvoiceSettings sandbox = settings(true, "REAL", "sandbox", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true);

    @BeforeEach
    void simulatedRepository() {
        when(transactions.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        when(invoices.invoiceScope(eq(ACCOUNTANT), eq(BOOKING), anyBoolean())).thenReturn(Map.of("branch_id", BRANCH));
        when(invoices.detail(ACCOUNTANT, BOOKING)).thenAnswer(call -> Map.of("request", buyer(), "bill", bill()));
        when(repository.lockRequestProgress(BOOKING)).thenAnswer(call -> {
            var request = new LinkedHashMap<String, Object>();
            request.put("version", 1); request.put("status", "REQUESTED"); request.put("einvoice", stored.get());
            request.put("contact_email", "sandbox-recipient@example.invalid");
            return List.of(request);
        });
        doAnswer(call -> { stored.set(call.getArgument(1)); return null; })
            .when(repository).updateEInvoice(eq(BOOKING), anyString(), anyBoolean(), eq(ACCOUNTANT.id()));
        doAnswer(call -> { stored.set(call.getArgument(1)); return null; })
            .when(repository).updateEInvoiceDelivery(eq(BOOKING), anyString(), anyBoolean(), eq(ACCOUNTANT.id()));
        when(repository.isActiveAccountInScope(ACCOUNTANT.id(), "ACCOUNTANT", null)).thenReturn(true);
    }

    @Test
    void localDemo_sandboxBill_keepsSettledAmountsAndReplacesBuyerAndServiceNames() {
        String html = workflow(sandbox).localDemo(ACCOUNTANT, BOOKING);

        assertThat(html).contains("KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ", "GCMB-DEMO-", "Hàng hóa hoặc dịch vụ demo 1",
                "108.000", "8.000", "GCMB · Đơn vị mô phỏng")
            .doesNotContain(EMAIL, "Tiền phòng", "Q01", "0100000000");
        verifyNoInteractions(client, sampleMailer, mailer);
        verify(repository, never()).updateEInvoice(any(), anyString(), anyBoolean(), any());
    }

    @Test
    void localDemo_productionOrMissingBill_rejectsGeneration() {
        var production = settings(true, "REAL", "production", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true);
        assertThat(assertThrows(AuthFailure.class, () -> workflow(production).localDemo(ACCOUNTANT, BOOKING)).status())
            .isEqualTo(409);
        when(invoices.detail(ACCOUNTANT, BOOKING)).thenReturn(Map.of("request", buyer()));
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).localDemo(ACCOUNTANT, BOOKING)))
            .hasMessageContaining("chưa có bill");
        verifyNoInteractions(client);
    }

    @Test
    void simulatedDocument_savedSnapshot_checksReadAccessAndUsesOriginalDocument() {
        when(repository.findSimulatedDocument(BOOKING)).thenReturn(JSON.writeValueAsString(simulation()));

        assertThat(workflow(sandbox).simulatedDocument(ACCOUNTANT, BOOKING))
            .contains("MẪU MÔ PHỎNG", "DEMO-012", "Khách mẫu");
        verify(invoices).requireInvoiceReadAccess(ACCOUNTANT, BOOKING);
        verifyNoInteractions(client);
    }

    @Test
    void simulatedDocument_missingSnapshot_returnsConflict() {
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).simulatedDocument(ACCOUNTANT, BOOKING)).status())
            .isEqualTo(409);
    }

    @ParameterizedTest
    @CsvSource({"smtp, SMTP_ACCEPTED", "rejected, FAILED", "uncertain, UNKNOWN"})
    void sendSampleEmail_savedMockInvoice_recordsDeliveryOutcome(String result, String expected) {
        when(sampleMailer.enabled()).thenReturn(true);
        when(sampleMailer.ready()).thenReturn(true);
        stored.set(JSON.writeValueAsString(simulation()));
        if (!"smtp".equals(result)) {
            doThrow(new MeInvoiceSampleMailer.MailFailure("uncertain".equals(result)))
                .when(sampleMailer).send(eq("Buyer"), eq(EMAIL), any());
        }

        var command = new MeInvoiceService.EmailCommand(1L, " Buyer ", EMAIL.toUpperCase(java.util.Locale.ROOT), true);
        workflow(legacy("MOCK", "sandbox")).sendSampleEmail(ACCOUNTANT, BOOKING, command);

        var invoice = JSON.readTree(stored.get());
        assertThat(invoice.path("state").asText()).isEqualTo("SIMULATED");
        var delivery = invoice.path("sampleDelivery");
        assertThat(delivery.path("status").asText()).isEqualTo(expected);
        assertThat(delivery.path("recipientEmail").asText()).isEqualTo(EMAIL);
        assertThat(delivery.has("acceptedAt")).isEqualTo("smtp".equals(result));
        var audit = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(repository).insertAudit(eq(ACCOUNTANT.id()), eq(BRANCH), eq("RESULT_SAMPLE_EMAIL"), eq(BOOKING), audit.capture());
        assertThat(audit.getValue()).doesNotContain(EMAIL, "Buyer");
        verifyNoInteractions(client, mailer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"SENDING", "QUEUED", "UNKNOWN", "SMTP_ACCEPTED"})
    void sendSampleEmail_duplicateRecipient_doesNotSendAgainOrAllowRecipientChange(String status) {
        when(sampleMailer.enabled()).thenReturn(true);
        when(sampleMailer.ready()).thenReturn(true);
        var invoice = simulation();
        invoice.put("sampleDelivery", Map.of("status", status, "recipientEmail", EMAIL));
        stored.set(JSON.writeValueAsString(invoice));
        var service = workflow(legacy("MOCK", "local"));

        service.sendSampleEmail(ACCOUNTANT, BOOKING, new MeInvoiceService.EmailCommand(0L, "Buyer", EMAIL, true));
        var anotherRecipient = new MeInvoiceService.EmailCommand(1L, "Buyer", "different@example.invalid", true);
        assertThat(assertThrows(AuthFailure.class, () -> service.sendSampleEmail(ACCOUNTANT, BOOKING, anotherRecipient)))
            .hasMessageContaining("địa chỉ khác");
        verify(sampleMailer, never()).send(anyString(), anyString(), any());
        verify(repository, never()).updateEInvoiceDelivery(any(), anyString(), anyBoolean(), any());
    }

    @Test
    void sendSampleEmail_confirmationReadinessAndSnapshot_areRequired() {
        var service = workflow(legacy("MOCK", "local"));
        var confirmed = new MeInvoiceService.EmailCommand(1L, "Buyer", EMAIL, true);
        assertThat(assertThrows(AuthFailure.class, () -> service.sendSampleEmail(ACCOUNTANT, BOOKING, confirmed)).status())
            .isEqualTo(409);
        when(sampleMailer.enabled()).thenReturn(true);
        assertThat(assertThrows(AuthFailure.class, () -> service.sendSampleEmail(ACCOUNTANT, BOOKING, confirmed)).status())
            .isEqualTo(503);
        when(sampleMailer.ready()).thenReturn(true);
        assertThat(assertThrows(AuthFailure.class, () -> service.sendSampleEmail(ACCOUNTANT, BOOKING, null)))
            .hasMessageContaining("xác nhận");
        assertThat(assertThrows(AuthFailure.class, () -> service.sendSampleEmail(ACCOUNTANT, BOOKING, confirmed)))
            .hasMessageContaining("Tạo bản hóa đơn mô phỏng");
        verify(sampleMailer, never()).send(anyString(), anyString(), any());
    }

    @Test
    void issue_localMock_savesSimulatedInvoiceAndDeliveryWithoutProviderEmail() {
        var service = workflow(legacy("MOCK", "local"));
        var preview = service.preview(ACCOUNTANT, BOOKING, command(1L, false, null, false));
        when(client.publish(anyMap())).thenReturn(Map.of("TransactionID", "mock-1", "InvNo", "DEMO-012"));

        service.issue(ACCOUNTANT, BOOKING, command(1L, true, preview.get("previewHash").toString(), false));
        assertThat(JSON.readTree(stored.get()).path("state").asText()).isEqualTo("SIMULATED");
        service.sendEmail(ACCOUNTANT, BOOKING, new MeInvoiceService.EmailCommand(1L, "Buyer", EMAIL, true));

        var invoice = JSON.readTree(stored.get());
        assertThat(invoice.path("delivery").path("status").asText()).isEqualTo("SIMULATED");
        assertThat(invoice.path("delivery").path("environment").asText()).isEqualTo("local");
        verify(client, never()).sendEmail(anyString(), anyString(), anyString());
        verifyNoInteractions(sampleMailer, mailer);
    }

    @ParameterizedTest
    @CsvSource({"3, SENT", "1, QUEUED", "4, QUEUED", "5, FAILED"})
    void sendEmail_issuedLegacyInvoice_translatesProviderDeliveryState(int providerStatus, String expected) {
        stored.set(JSON.writeValueAsString(legacyIssued("production")));
        when(client.sendEmail("misa-1", "Buyer", EMAIL)).thenReturn(providerStatus);

        workflow(legacy("REAL", "production")).sendEmail(ACCOUNTANT, BOOKING,
            new MeInvoiceService.EmailCommand(1L, "Buyer", EMAIL, true));

        var delivery = JSON.readTree(stored.get()).path("delivery");
        assertThat(delivery.path("status").asText()).isEqualTo(expected);
        assertThat(delivery.path("providerStatus").asInt()).isEqualTo(providerStatus);
        assertThat(delivery.has("sentAt")).isEqualTo("SENT".equals(expected));
        verify(repository).updateEInvoiceDelivery(eq(BOOKING), contains("\"status\":\"" + expected + "\""),
            eq("SENT".equals(expected)), eq(ACCOUNTANT.id()));
    }

    @ParameterizedTest
    @CsvSource({"true, UNKNOWN", "false, FAILED"})
    void sendEmail_legacyProviderFailure_distinguishesUncertainDelivery(boolean uncertain, String expected) {
        stored.set(JSON.writeValueAsString(legacyIssued("sandbox")));
        when(client.sendEmail("misa-1", "Buyer", EMAIL)).thenThrow(new MeInvoiceClient.Failure(uncertain, "offline"));

        workflow(legacy("REAL", "sandbox")).sendEmail(ACCOUNTANT, BOOKING,
            new MeInvoiceService.EmailCommand(1L, "Buyer", EMAIL, true));

        assertThat(JSON.readTree(stored.get()).path("delivery").path("status").asText()).isEqualTo(expected);
        verify(repository, never()).updateEInvoiceDelivery(eq(BOOKING), anyString(), eq(true), eq(ACCOUNTANT.id()));
    }

    @ParameterizedTest
    @CsvSource({"QUEUED, true, SENT", "SENDING, false, UNKNOWN", "QUEUED, false, QUEUED"})
    void synchronizeEmail_pendingLegacyDelivery_onlyPersistsConfirmedOrUnknownResult(String state, boolean sent, String expected) {
        var invoice = legacyIssued("sandbox");
        invoice.put("delivery", Map.of("operationId", "delivery-1", "status", state,
            "requestedAt", "2024-02-01T00:00:00Z", "environment", "sandbox"));
        stored.set(JSON.writeValueAsString(invoice));
        when(client.emailSent("misa-1")).thenReturn(sent);

        workflow(legacy("REAL", "sandbox")).synchronizeEmail(ACCOUNTANT, BOOKING);

        assertThat(JSON.readTree(stored.get()).path("delivery").path("status").asText()).isEqualTo(expected);
        verify(repository, never()).updateEInvoiceDelivery(eq(BOOKING), anyString(), eq(true), eq(ACCOUNTANT.id()));
    }

    @Test
    void synchronizeEmail_recentLegacyRequest_waitsBeforeContactingProvider() {
        var invoice = legacyIssued("sandbox");
        invoice.put("delivery", Map.of("status", "SENDING", "requestedAt", "2099-02-01T00:00:00Z"));
        stored.set(JSON.writeValueAsString(invoice));

        var failure = assertThrows(AuthFailure.class,
            () -> workflow(legacy("REAL", "sandbox")).synchronizeEmail(ACCOUNTANT, BOOKING));
        assertThat(failure.status()).isEqualTo(409);
        verifyNoInteractions(client);
    }

    @Test
    void templatePreview_legacySandbox_requiresFreshPreviewBeforeRequestingHostedLink() {
        var service = workflow(legacy("REAL", "sandbox"));
        var preview = service.preview(ACCOUNTANT, BOOKING, command(1L, false, null, false));
        when(client.templatePreview(anyMap())).thenReturn("https://sandbox.example.invalid/template");

        assertThat(assertThrows(AuthFailure.class, () -> service.templatePreview(ACCOUNTANT, BOOKING,
            command(1L, false, "stale", false))).status()).isEqualTo(409);
        verifyNoInteractions(client);
        assertThat(service.templatePreview(ACCOUNTANT, BOOKING,
            command(1L, false, preview.get("previewHash").toString(), false)))
            .containsEntry("url", "https://sandbox.example.invalid/template").containsEntry("expiresInSeconds", 30);
        verify(repository, never()).updateEInvoice(any(), anyString(), anyBoolean(), any());
    }

    private static LinkedHashMap<String, Object> simulation() {
        return new LinkedHashMap<>(Map.of("provider", MeInvoiceSettings.MISA, "mode", "MOCK", "state", "SIMULATED",
            "invoiceNumber", "DEMO-012", "payload", Map.of("BuyerLegalName", "Khách mẫu")));
    }

    private static LinkedHashMap<String, Object> legacyIssued(String environment) {
        return new LinkedHashMap<>(Map.of("provider", MeInvoiceSettings.MISA, "mode", "REAL", "state", "ISSUED",
            "transactionId", "misa-1", "environment", environment));
    }

    private static MeInvoiceSettings legacy(String mode, String environment) {
        return settings(true, mode, environment, MeInvoiceSettings.MISA, "", SERIES, true);
    }

    @Test
    void configuration_unavailableSandboxMetadata_keepsPreviouslyIssuedResendAvailableWhenSmtpIsReady() {
        when(mailer.ready()).thenReturn(true);
        doThrow(new SePayEInvoiceClient.AccountDetailsUnavailable("No account details")).when(client).requireSePayAccount();
        assertThat(workflow(sandbox).configuration(ACCOUNTANT)).containsEntry("ready", false)
            .containsEntry("reason", "No account details").containsEntry("sePayResendReady", true);
        var production = settings(true, "REAL", "production", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true);
        assertThat(workflow(production).configuration(ACCOUNTANT)).containsEntry("ready", false)
            .containsEntry("sePayResendReady", false);
    }

    @Test
    void configuration_legacyProvider_orInactiveAccount_isNeverReadyToIssue() {
        when(sampleMailer.enabled()).thenReturn(true);
        var service = workflow(legacy("MOCK", "local"));
        assertThat(service.configuration(ACCOUNTANT)).containsEntry("ready", false)
            .containsEntry("sampleEmailEnabled", true).containsEntry("sampleEmailReady", false)
            .containsEntry("sePaySmtpReady", false);
        assertThat(assertThrows(AuthFailure.class, service::requireInvoiceConfiguration).status()).isEqualTo(409);
        when(repository.isActiveAccountInScope(ACCOUNTANT.id(), "ACCOUNTANT", null)).thenReturn(false);
        assertThat(assertThrows(AuthFailure.class, () -> service.configuration(ACCOUNTANT)).status()).isEqualTo(403);
        verifyNoInteractions(client, mailer);
    }

    @Test
    void templates_blankSeries_acceptsAvailableTemplatesAndMapsProviderErrors() {
        var unrestricted = settings(true, "REAL", "sandbox", MeInvoiceSettings.SEPAY, ACCOUNT, "", true);
        var templates = List.<Map<String, Object>>of(Map.of("InvSeries", SERIES));
        when(client.templates()).thenReturn(templates)
            .thenThrow(new SePayEInvoiceClient.UnsupportedIssuer("Unsupported provider"))
            .thenThrow(new MeInvoiceClient.Failure(false, "Offline"));
        var service = workflow(unrestricted);

        assertThat(service.templates(ACCOUNTANT, BOOKING)).isEqualTo(templates);
        assertThat(assertThrows(AuthFailure.class, () -> service.templates(ACCOUNTANT, BOOKING)).status()).isEqualTo(409);
        assertThat(assertThrows(AuthFailure.class, () -> service.templates(ACCOUNTANT, BOOKING)).status()).isEqualTo(502);
    }

    @Test
    void templates_configuredSeriesAbsent_reportsConflict() {
        when(client.templates()).thenReturn(List.of(Map.of("InvSeries", "C26OTHER")));
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).templates(ACCOUNTANT, BOOKING)))
            .hasMessageContaining("chưa có trong tài khoản");
    }

    @ParameterizedTest
    @CsvSource({"provider, Cấu hình nhà cung cấp", "providerAccountId, Tài khoản SePay",
        "mode, Chế độ hiện tại", "environment, Môi trường hiện tại", "payload, Thiếu dữ liệu đã chốt"})
    void synchronize_changedProviderContext_refusesUnscopedLookup(String field, String reason) {
        var state = new LinkedHashMap<>(sentInvoice("track-1"));
        state.put(field, "incompatible");
        stored.set(JSON.writeValueAsString(state));
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).synchronize(ACCOUNTANT, BOOKING)))
            .hasMessageContaining(reason);
        verifyNoInteractions(client);
        verify(repository, never()).updateEInvoice(any(), anyString(), anyBoolean(), any());
    }

    @Test
    void synchronize_inFlightPublish_waitsBeforeContactingProvider() {
        var state = new LinkedHashMap<>(sentInvoice("track-1"));
        state.put("state", "SENDING");
        state.put("updatedAt", Instant.now().toString());
        stored.set(JSON.writeValueAsString(state));
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).synchronize(ACCOUNTANT, BOOKING)).status())
            .isEqualTo(409);
        verifyNoInteractions(client);
    }

    @Test
    void synchronize_concurrentEdit_discardsTheOlderProviderResponse() {
        stored.set(JSON.writeValueAsString(sentInvoice("track-1")));
        when(client.sePayStatus("track-1")).thenAnswer(call -> {
            when(repository.lockRequestProgress(BOOKING)).thenReturn(List.of(Map.of("version", 2, "einvoice", stored.get())));
            return JSON.readTree("{\"status\":\"pending\"}");
        });
        workflow(sandbox).synchronize(ACCOUNTANT, BOOKING);
        verify(repository, never()).updateEInvoice(any(), anyString(), anyBoolean(), any());
    }

    @Test
    void view_receptionInvoiceWithBookingReference_returnsRoleScopedLinksWithoutDownloading() {
        var actor = new Identity(UUID.randomUUID(), "reception", "RECEPTIONIST", "", BRANCH, "Cơ sở A");
        var invoice = issuedState("sandbox");
        invoice.remove("transactionId");
        when(invoices.detail(actor, BOOKING)).thenReturn(Map.of("request", Map.of("eInvoice", invoice)));
        doThrow(new SePayEInvoiceClient.AccountDetailsUnavailable("temporary")).when(client).requireSePayAccount();

        assertThat(workflow(sandbox).view(actor, BOOKING))
            .containsEntry("url", "/api/v1/reception/tax-invoices/" + BOOKING + "/sepay/pdf")
            .containsEntry("xmlUrl", "/api/v1/reception/tax-invoices/" + BOOKING + "/sepay/xml");
        verify(client, never()).sePayFile(anyString(), anyString(), anyString());
    }

    @ParameterizedTest
    @CsvSource({"ISSUED, production, track-1", "UNKNOWN, sandbox, track-1", "ISSUED, sandbox, ''"})
    void discovery_invoiceNotReadyForCurrentEnvironment_deniesDownloadBeforeProviderCall(
            String status, String env, String tracking) {
        var invoice = issuedState(env);
        invoice.put("state", status);
        invoice.put("transactionId", tracking);
        invoice.remove("refId");
        when(invoices.detail(ACCOUNTANT, BOOKING)).thenReturn(Map.of("request", Map.of("eInvoice", invoice)));
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).sePayFile(ACCOUNTANT, BOOKING, "pdf")).status())
            .isEqualTo(409);
        verifyNoInteractions(client);
    }

    @Test
    void sePayFile_sandboxInvoiceNumberMismatch_refusesProviderFile() {
        when(invoices.detail(ACCOUNTANT, BOOKING)).thenReturn(Map.of("request", Map.of("eInvoice", issuedState("sandbox"))));
        var remote = new LinkedHashMap<>(remoteInvoice("108000"));
        remote.put("invoice_number", "321");
        when(client.sePayInvoice(BOOKING.toString())).thenReturn(JSON.valueToTree(remote));
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).sePayFile(ACCOUNTANT, BOOKING, "pdf")).status())
            .isEqualTo(502);
        verify(client, never()).sePayFile(anyString(), anyString(), anyString());
    }

    @ParameterizedTest
    @CsvSource({"true, UNKNOWN", "false, FAILED"})
    void resendSePay_smtpFailure_keepsDeliverySeparateFromIssuedInvoice(boolean uncertain, String expected) {
        stored.set(JSON.writeValueAsString(issuedState("sandbox")));
        when(mailer.ready()).thenReturn(true);
        var remote = new LinkedHashMap<>(remoteInvoice("108000"));
        remote.put("pdf_url", "https://invoice.example.invalid/123.pdf");
        when(client.sePayInvoice(BOOKING.toString())).thenReturn(JSON.valueToTree(remote));
        doThrow(new SePayInvoiceMailer.MailFailure(uncertain)).when(mailer)
            .send(eq("sandbox-recipient@example.invalid"), eq("123"), any(), any());

        workflow(sandbox).resendSePay(ACCOUNTANT, BOOKING,
            new MeInvoiceService.SePayResendCommand(1L, MeInvoiceService.SePayResendReason.SANDBOX_DEMO, true));

        var state = JSON.readTree(stored.get());
        assertThat(state.path("state").asText()).isEqualTo("ISSUED");
        assertThat(state.path("sePayResend").path("status").asText()).isEqualTo(expected);
        assertThat(state.path("sePayResend").has("acceptedAt")).isFalse();
    }

    static Stream<Arguments> invalidConfigurations() {
        return Stream.of(
            Arguments.of(false, "REAL", "sandbox", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true, "chưa được bật"),
            Arguments.of(true, "REAL", "sandbox", "UNKNOWN", ACCOUNT, SERIES, true, "không hợp lệ"),
            Arguments.of(true, "MOCK", "sandbox", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true, "yêu cầu chế độ REAL"),
            Arguments.of(true, "REAL", "invalid", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true, "sandbox hoặc production"),
            Arguments.of(true, "REAL", "sandbox", MeInvoiceSettings.SEPAY, "account", SERIES, true, "xác thực"),
            Arguments.of(true, "REAL", "sandbox", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, false, "VAT"),
            Arguments.of(true, "REAL", "sandbox", MeInvoiceSettings.SEPAY, ACCOUNT, "sai ký hiệu", true, "Ký hiệu"),
            Arguments.of(true, "BAD", "sandbox", MeInvoiceSettings.MISA, ACCOUNT, SERIES, true, "Chế độ"),
            Arguments.of(true, "REAL", "bad", MeInvoiceSettings.MISA, ACCOUNT, SERIES, true, "Môi trường MISA"));
    }

    @ParameterizedTest
    @MethodSource("invalidConfigurations")
    void diagnosesInvalidConfigurationBeforeExternalCalls(boolean enabled, String mode, String environment, String provider,
            String account, String series, boolean confirmedPricing, String reason) {
        var configuration = settings(enabled, mode, environment, provider, account, series, confirmedPricing);
        assertThat(configuration.description()).containsEntry("ready", false);
        assertThat(assertThrows(AuthFailure.class, configuration::requireReady)).hasMessageContaining(reason);
        verifyNoInteractions(client);
    }

    @Test
    void exposesSandboxReadinessAndFiltersProviderTemplatesToConfiguredSeries() {
        when(mailer.ready()).thenReturn(true);
        when(client.templates()).thenReturn(List.of(Map.of("InvSeries", "OTHER"), Map.of("InvSeries", SERIES)));
        var workflow = workflow(sandbox);
        assertThat(workflow.configuration(ACCOUNTANT)).containsEntry("ready", true).containsEntry("localDemoAvailable", true)
            .containsEntry("sePayResendReady", true);
        assertThat(workflow.templates(ACCOUNTANT, BOOKING)).containsExactly(Map.of("InvSeries", SERIES));
        verify(client).requireSePayAccount();
        assertThat(assertThrows(AuthFailure.class, () -> workflow.configuration(null)).status()).isEqualTo(403);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void sandboxPreviewKeepsRecipientEmailAndFreezesVat(boolean useEnteredBuyer) {
        var result = workflow(sandbox).preview(ACCOUNTANT, BOOKING, command(1L, false, null, useEnteredBuyer));
        var payload = JSON.valueToTree(result.get("payload"));
        assertThat(payload.path("BuyerEmail").asText()).isEqualTo(EMAIL);
        assertThat(payload.path("BuyerLegalName").asText()).isEqualTo(useEnteredBuyer ? "Đơn vị thử" : "Khách kiểm thử");
        assertThat(payload.path("ProviderAccountId").asText()).isEqualTo(ACCOUNT);
        assertThat(payload.path("TotalVATAmountOC").decimalValue()).isEqualByComparingTo("8000");
        assertThat(payload.path("TotalAmountOC").decimalValue()).isEqualByComparingTo("108000");
        assertThat(payload.path("InvoiceDetail").path(0).path("ItemName").asText()).isEqualTo("Tiền phòng");
        assertThat(result.get("previewHash").toString()).matches("[0-9a-f]{64}");
        verifyNoInteractions(client);
    }

    @Test
    void rejectsStaleVersionStalePreviewAndUnconfirmedRequests() {
        var service = workflow(sandbox);
        assertThat(assertThrows(AuthFailure.class, () -> service.preview(ACCOUNTANT, BOOKING, command(3L, false, null, false))))
            .hasMessageContaining("Yêu cầu đã thay đổi");
        assertThat(assertThrows(AuthFailure.class, () -> service.issue(ACCOUNTANT, BOOKING, command(1L, true, "stale", false))))
            .hasMessageContaining("Xem trước lại");
        assertThat(assertThrows(AuthFailure.class, () -> service.issue(ACCOUNTANT, BOOKING, command(1L, false, null, false))))
            .hasMessageContaining("xác nhận");
        verifyNoInteractions(client);
    }

    @Test
    void persistsTheProviderTrackingIdAndDoesNotLeakThePayloadIntoAudit() {
        var workflow = workflow(sandbox);
        when(client.publishSePay(anyMap())).thenReturn("tracking-123");
        String hash = workflow.preview(ACCOUNTANT, BOOKING, command(1L, false, null, false)).get("previewHash").toString();
        workflow.issue(ACCOUNTANT, BOOKING, command(1L, true, hash, false));
        var state = JSON.readTree(stored.get());
        assertThat(state.path("state").asText()).isEqualTo("UNKNOWN");
        assertThat(state.path("transactionId").asText()).isEqualTo("tracking-123");
        assertThat(state.path("recipientEmail").asText()).isEqualTo(EMAIL);
        verify(repository).insertAudit(eq(ACCOUNTANT.id()), eq(BRANCH), eq("REQUEST_MEINVOICE_ISSUE"), eq(BOOKING),
            argThat(raw -> !raw.contains(EMAIL) && !JSON.readTree(raw).has("payload")));
        verify(repository).insertAudit(eq(ACCOUNTANT.id()), eq(BRANCH), eq("RESULT_MEINVOICE_ISSUE"), eq(BOOKING), anyString());
        assertThat(assertThrows(AuthFailure.class, () -> workflow.issue(ACCOUNTANT, BOOKING, command(1L, true, hash, false))))
            .hasMessageContaining("không phát hành lại");
        verify(client, times(1)).publishSePay(anyMap());
    }

    @ParameterizedTest
    @CsvSource({"true,UNKNOWN", "false,REJECTED"})
    void recordsDefinitiveAndUncertainProviderFailuresSeparately(boolean uncertain, String expected) {
        var workflow = workflow(sandbox);
        when(client.publishSePay(anyMap())).thenThrow(new MeInvoiceClient.Failure(uncertain, "Provider failure"));
        String hash = workflow.preview(ACCOUNTANT, BOOKING, command(1L, false, null, false)).get("previewHash").toString();
        workflow.issue(ACCOUNTANT, BOOKING, command(1L, true, hash, false));
        var state = JSON.readTree(stored.get());
        assertThat(state.path("state").asText()).isEqualTo(expected);
        assertThat(state.path("message").asText()).isEqualTo("Provider failure");
    }

    @ParameterizedTest
    @CsvSource({"ISSUED,SEPAY_EINVOICE,true", "PUBLISHED,SEPAY_EINVOICE,true", "ISSUED,MISA_MEINVOICE,false", "SENDING,SEPAY_EINVOICE,false"})
    void willNotDuplicateAnExistingInvoice(String state, String provider, boolean idempotent) {
        stored.set(JSON.writeValueAsString(Map.of("state", state, "provider", provider, "mode", "REAL")));
        var workflow = workflow(sandbox);
        if (idempotent) assertThat(workflow.issue(ACCOUNTANT, BOOKING, command(1L, true, null, false))).containsKey("request");
        else assertThat(assertThrows(AuthFailure.class, () -> workflow.issue(ACCOUNTANT, BOOKING, command(1L, true, null, false))).status()).isEqualTo(409);
        verifyNoInteractions(client);
    }

    @ParameterizedTest
    @CsvSource({"pending,108000,UNKNOWN,đang xử lý", "failed,108000,UNKNOWN,báo lỗi xử lý",
        "success,108010,UNKNOWN,không khớp", "success,unavailable,UNKNOWN,không khớp",
        "success,108000,ISSUED,đã phát hành"})
    void reconcilesProviderStateOnlyWhenAnIssuedInvoiceMatchesTheSettledAmounts(String providerStatus,
            String amount, String expectedState, String message) {
        stored.set(JSON.writeValueAsString(sentInvoice("track-1")));
        when(client.sePayStatus("track-1")).thenReturn(JSON.valueToTree(Map.of("reference_code", BOOKING.toString(),
            "status", providerStatus, "invoice", remoteInvoice(amount))));
        when(client.sePayEmailStatus(BOOKING.toString(), EMAIL)).thenReturn(Map.of("status", "sent", "sentAt", "2026-12-01"));
        workflow(sandbox).synchronize(ACCOUNTANT, BOOKING);
        var reconciled = JSON.readTree(stored.get());
        assertThat(reconciled.path("state").asText()).isEqualTo(expectedState);
        assertThat(reconciled.path("message").asText()).contains(message);
        if (expectedState.equals("ISSUED")) {
            assertThat(reconciled.path("invoiceNumber").asText()).isEqualTo("123");
            assertThat(reconciled.path("emailStatus").asText()).isEqualTo("sent");
        } else {
            verify(client, never()).sePayEmailStatus(anyString(), anyString());
        }
    }

    @Test
    void recoversByBookingReferenceAndPreservesIssuanceWhenEmailStatusIsUnavailable() {
        stored.set(JSON.writeValueAsString(sentInvoice(BOOKING.toString())));
        when(client.sePayStatus(BOOKING.toString()))
            .thenThrow(new SePayEInvoiceClient.InvoiceLookupNotFound("Không tìm thấy mã theo dõi."));
        when(client.sePayInvoice(BOOKING.toString())).thenReturn(JSON.valueToTree(remoteInvoice("108000")));
        when(client.sePayEmailStatus(BOOKING.toString(), EMAIL)).thenThrow(new MeInvoiceClient.Failure(false));
        workflow(sandbox).synchronize(ACCOUNTANT, BOOKING);
        var result = JSON.readTree(stored.get());
        assertThat(result.path("state").asText()).isEqualTo("ISSUED");
        assertThat(result.path("emailLookupFailed").asBoolean()).isTrue();
        assertThat(result.has("transactionId")).isFalse();
        verify(client).sePayStatus(BOOKING.toString());
        verify(client).sePayInvoice(BOOKING.toString());
    }

    @Test
    void refusesAResultForADifferentBookingReference() {
        stored.set(JSON.writeValueAsString(sentInvoice("track-1")));
        when(client.sePayStatus("track-1")).thenReturn(JSON.valueToTree(Map.of("reference_code", UUID.randomUUID().toString(), "status", "success")));
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).synchronize(ACCOUNTANT, BOOKING)).status()).isEqualTo(502);
        assertThat(JSON.readTree(stored.get()).path("state").asText()).isEqualTo("UNKNOWN");
    }

    @ParameterizedTest
    @CsvSource({"UNSETTLED,chỉ xuất hóa đơn", "MISSING_SNAPSHOT,chưa chốt VAT", "METHOD,không phù hợp",
        "TOTAL,không khớp bill", "MISSING_LINE,Nội dung dòng bill khác", "LINE_AMOUNT,Nội dung dòng bill khác",
        "QUANTITY,Nội dung dòng bill khác", "INCLUSIVE_TAX,thuế đã gồm", "EXCLUSIVE_TAX,tiền thuế trong snapshot",
        "INVOICE_DISCOUNT,chiết khấu", "COMPENSATION,chứng từ thu", "NON_INVOICE_AMOUNT,khoản thu riêng",
        "VAT_TOTAL,Tổng tiền VAT"})
    @SuppressWarnings("unchecked")
    void rejectsInvalidFrozenVatSnapshots(String scenario, String reason) {
        var fixture = new LinkedHashMap<>(bill());
        var snapshot = new LinkedHashMap<>((Map<String, Object>) fixture.get("vatSnapshot"));
        var frozen = new LinkedHashMap<>(((List<Map<String, Object>>) snapshot.get("lines")).get(0));
        fixture.put("vatSnapshot", snapshot);
        snapshot.put("lines", List.of(frozen));
        switch (scenario) {
            case "UNSETTLED" -> fixture.put("status", "ISSUED");
            case "MISSING_SNAPSHOT" -> fixture.remove("vatSnapshot");
            case "METHOD" -> snapshot.put("method", "OTHER");
            case "TOTAL" -> snapshot.put("totalAmount", 108001);
            case "MISSING_LINE" -> snapshot.put("lines", List.of());
            case "LINE_AMOUNT" -> frozen.put("amount", 100000);
            case "QUANTITY" -> frozen.put("quantity", 2);
            case "INCLUSIVE_TAX" -> frozen.put("vat", 9000);
            case "EXCLUSIVE_TAX" -> { frozen.put("priceBasis", "EXCLUSIVE"); frozen.put("vat", 9000); }
            case "INVOICE_DISCOUNT" -> frozen.put("invoiceDiscount", 999);
            case "COMPENSATION" -> frozen.put("invoiceEligible", false);
            case "NON_INVOICE_AMOUNT" -> snapshot.put("nonInvoiceAmount", 1000);
            case "VAT_TOTAL" -> snapshot.put("totalVatAmount", 9000);
            default -> throw new IllegalArgumentException(scenario);
        }
        var rows = (List<Map<String, Object>>) fixture.get("lines");
        assertThat(assertThrows(AuthFailure.class, () -> new MeInvoicePayload().build(BOOKING, buyer(), fixture,
            rows, command(1L, false, null, false), sandbox)).getMessage()).containsIgnoringCase(reason);
    }

    @ParameterizedTest
    @CsvSource({"0,Không đồng chẵn.", "105,Một trăm lẻ năm đồng chẵn.", "115,Một trăm mười lăm đồng chẵn.",
        "125,Một trăm hai mươi lăm đồng chẵn.", "21,Hai mươi mốt đồng chẵn.",
        "1000000001,Một tỷ không trăm lẻ một đồng chẵn."})
    void spellsSettledAmountsAccordingToVietnameseInvoiceConvention(String amount, String words) {
        assertThat(InvoiceAmountWords.vnd(new BigDecimal(amount))).isEqualTo(words);
    }

    @Test
    void rejectsNegativeAndOutOfRangeInvoiceAmounts() {
        assertThrows(AuthFailure.class, () -> InvoiceAmountWords.vnd(new BigDecimal("-1")));
        assertThrows(AuthFailure.class, () -> InvoiceAmountWords.vnd(new BigDecimal("1000000000000000000")));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void servesTheIssuedDocumentAfterCheckingProviderMetadata(boolean metadataAvailable) {
        var issued = new LinkedHashMap<>(sentInvoice("track-1"));
        issued.put("state", "ISSUED");
        issued.put("invoiceNumber", "123");
        var request = new LinkedHashMap<>(buyer());
        request.put("eInvoice", issued);
        when(invoices.detail(ACCOUNTANT, BOOKING)).thenReturn(Map.of("request", request));
        String partnerLink = "https://document.example.invalid/demo.pdf";
        if (metadataAvailable) {
            var invoice = new LinkedHashMap<>(remoteInvoice("108000"));
            invoice.put("pdf_url", partnerLink);
            when(client.sePayInvoice(BOOKING.toString())).thenReturn(JSON.valueToTree(invoice));
        } else {
            when(client.sePayInvoice(BOOKING.toString())).thenThrow(new MeInvoiceClient.Failure(false));
        }
        byte[] document = {1, 2, 3};
        when(client.sePayFile("track-1", "pdf", metadataAvailable ? partnerLink : "")).thenReturn(document);
        var workflow = workflow(sandbox);
        assertThat(workflow.view(ACCOUNTANT, BOOKING).get("url").toString()).endsWith("/sepay/pdf");
        assertThat(workflow.sePayFile(ACCOUNTANT, BOOKING, "pdf")).isEqualTo(document);
    }

    @ParameterizedTest
    @CsvSource({"sandbox,SANDBOX_DEMO,sandbox-recipient@example.invalid", "production,CUSTOMER_REQUEST,buyer@example.invalid",
        "production,SEPAY_FAILED,buyer@example.invalid"})
    void resendsVerifiedPdfToTheRecipientPermittedForTheEnvironment(String environment,
            MeInvoiceService.SePayResendReason reason, String recipient) {
        var issued = issuedState(environment);
        stored.set(JSON.writeValueAsString(issued));
        when(mailer.ready()).thenReturn(true);
        when(client.sePayEmailStatus(BOOKING.toString(), EMAIL)).thenReturn(Map.of("status", "permanent_failed"));
        String pdfLink = "https://documents.example.invalid/invoice.pdf";
        String xmlLink = "https://documents.example.invalid/invoice.xml";
        var remote = new LinkedHashMap<>(remoteInvoice("108000"));
        remote.put("pdf_url", pdfLink);
        remote.put("xml_url", xmlLink);
        when(client.sePayInvoice(BOOKING.toString())).thenReturn(JSON.valueToTree(remote));
        byte[] pdf = {1, 2};
        boolean isSandbox = environment.equals("sandbox");
        when(client.sePayFile("track-1", "pdf", isSandbox ? pdfLink : "")).thenReturn(pdf);

        workflow(settings(true, "REAL", environment, MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true))
            .resendSePay(ACCOUNTANT, BOOKING, new MeInvoiceService.SePayResendCommand(1L, reason, true));

        verify(mailer).send(recipient, "123", URI.create(pdfLink), pdf);
        verify(client, never()).sePayFile(anyString(), eq("xml"), anyString());
        var delivery = JSON.readTree(stored.get()).path("sePayResend");
        assertThat(delivery.path("status").asText()).isEqualTo("SMTP_ACCEPTED");
        assertThat(delivery.path("recipientEmail").asText()).isEqualTo(recipient);
        verify(repository).insertAudit(eq(ACCOUNTANT.id()), eq(BRANCH), eq("RESULT_SEPAY_RESEND"), eq(BOOKING),
            argThat(raw -> !raw.contains(recipient)));
    }

    @ParameterizedTest
    @CsvSource({"provider-status,SePay chưa báo", "wrong-email,chưa khớp", "wrong-url,đường dẫn HTTPS"})
    void recordsResendFailureWithoutSendingWhenTheProviderCannotVerifyTheInvoice(String problem, String message) {
        stored.set(JSON.writeValueAsString(issuedState("production")));
        when(mailer.ready()).thenReturn(true);
        when(client.sePayEmailStatus(BOOKING.toString(), EMAIL)).thenReturn(Map.of("status", problem.equals("provider-status") ? "sent" : "permanent_failed"));
        var remote = new LinkedHashMap<>(remoteInvoice("108000"));
        remote.put("pdf_url", problem.equals("wrong-url") ? "" : "https://document.example.invalid/invoice.pdf");
        if (problem.equals("wrong-email")) remote.put("buyer", Map.of("email", "someone-else@example.invalid"));
        when(client.sePayInvoice(BOOKING.toString())).thenReturn(JSON.valueToTree(remote));
        workflow(settings(true, "REAL", "production", MeInvoiceSettings.SEPAY, ACCOUNT, SERIES, true))
            .resendSePay(ACCOUNTANT, BOOKING, new MeInvoiceService.SePayResendCommand(1L, MeInvoiceService.SePayResendReason.SEPAY_FAILED, true));

        var delivery = JSON.readTree(stored.get()).path("sePayResend");
        assertThat(delivery.path("status").asText()).isEqualTo("FAILED");
        assertThat(delivery.path("message").asText()).contains(message);
        verify(mailer, never()).send(anyString(), anyString(), any(), any());
    }

    @Test
    void preventsADuplicateEmailWhileThePreviousSendIsInProgress() {
        var invoice = issuedState("sandbox");
        invoice.put("sePayResend", Map.of("status", "SENDING", "requestedAt", Instant.now().toString()));
        stored.set(JSON.writeValueAsString(invoice));
        when(mailer.ready()).thenReturn(true);
        var input = new MeInvoiceService.SePayResendCommand(1L, MeInvoiceService.SePayResendReason.SANDBOX_DEMO, true);
        assertThat(assertThrows(AuthFailure.class, () -> workflow(sandbox).resendSePay(ACCOUNTANT, BOOKING, input)))
            .hasMessageContaining("đang xử lý lượt gửi email");
        verifyNoInteractions(client);
    }

    private static Map<String, Object> issuedState(String environment) {
        var issued = new LinkedHashMap<>(sentInvoice("track-1"));
        issued.put("state", "ISSUED");
        issued.put("invoiceNumber", "123");
        issued.put("environment", environment);
        return issued;
    }

    private static Map<String, Object> sentInvoice(String tracking) {
        return Map.of("state", "UNKNOWN", "transactionId", tracking, "provider", MeInvoiceSettings.SEPAY,
            "providerAccountId", ACCOUNT, "mode", "REAL", "environment", "sandbox", "refId", BOOKING.toString(),
            "payload", Map.of("InvSeries", SERIES, "BuyerEmail", EMAIL, "TotalAmountWithoutVATOC", 100000,
                "TotalVATAmountOC", 8000, "TotalAmountOC", 108000));
    }

    private static Map<String, Object> remoteInvoice(String amount) {
        return Map.of("reference_code", BOOKING.toString(), "invoice_number", "123", "status", "issued",
            "total_before_tax", "100000", "tax_amount", "8000", "total_amount", amount, "buyer", Map.of("email", EMAIL));
    }

    private MeInvoiceService workflow(MeInvoiceSettings configuration) {
        return new MeInvoiceService(invoices, repository, configuration, new MeInvoicePayload(), client,
            sampleMailer, mailer, JSON, transactions);
    }

    private static MeInvoiceSettings settings(boolean enabled, String mode, String environment, String provider,
            String account, String series, boolean confirmedPricing) {
        return new MeInvoiceSettings(enabled, mode, environment, "unused-test-token", "0100000000", "GCMB thử", "Hà Nội",
            confirmedPricing, series, provider, "fake-client", "fake-secret", account);
    }

    private static MeInvoicePayload.Command command(Long version, boolean confirmed, String hash, boolean useBuyer) {
        return new MeInvoicePayload.Command(version, SERIES, LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")), null, confirmed, hash, useBuyer);
    }

    private static Map<String, Object> buyer() {
        return Map.of("version", 1, "buyerName", "Đơn vị thử", "taxCode", "0100000000", "buyerAddress", "Hà Nội", "contactEmail", EMAIL);
    }

    private static Map<String, Object> bill() {
        var line = Map.<String, Object>of("taxKey", "ROOM:1", "description", "Tiền phòng", "quantity", 1,
            "amount", new BigDecimal("108000"), "unitName", "Giờ");
        var frozen = Map.<String, Object>ofEntries(Map.entry("sourceKey", "ROOM:1"), Map.entry("quantity", 1),
            Map.entry("amount", 108000), Map.entry("discount", 0), Map.entry("base", 100000), Map.entry("vat", 8000),
            Map.entry("rate", 8), Map.entry("priceBasis", "INCLUSIVE"), Map.entry("invoiceAmount", 100000),
            Map.entry("invoiceDiscount", 0), Map.entry("invoiceEligible", true));
        var snapshot = Map.<String, Object>of("priceBasis", "EXCLUSIVE", "method", "DEDUCTION", "totalAmount", 108000,
            "gross", 108000, "discount", 0, "nonInvoiceAmount", 0, "totalVatAmount", 8000, "lines", List.of(frozen));
        return Map.of("status", "SETTLED", "amount", 108000, "grossAmount", 108000, "discountAmount", 0,
            "roomCode", "Q01", "vatSnapshot", snapshot, "lines", List.of(line));
    }
}
