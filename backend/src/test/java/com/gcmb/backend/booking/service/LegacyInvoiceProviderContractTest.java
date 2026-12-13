package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class LegacyInvoiceProviderContractTest {
    private static final String REFERENCE = "ref-123456789";
    private static final String TRANSACTION = "document-123";
    private static final String SERIES = "C26TAT";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final HttpClient http = mock(HttpClient.class);
    private final MeInvoiceClient real = client("REAL");

    @Test
    void mockModeReturnsALocalTemplateAndInvoiceWithoutCallingMisa() {
        var mockMode = client("MOCK");
        assertThat(mockMode.templates()).singleElement().satisfies(item -> assertThat(item).containsEntry("InvSeries", "MOCK-2026"));
        assertThat(mockMode.publish(payload())).containsEntry("TransactionID", "MOCK-" + REFERENCE).containsEntry("mock", true);
        verifyNoInteractions(http);
    }

    @Test
    void decodesProviderTemplatesAndSelectsTheInvoiceWithTheRequestedReference() throws Exception {
        stub(response(200, Map.of("Success", true, "DATA", JSON.writeValueAsString(List.of(Map.of("InvSeries", SERIES))))),
            response(200, Map.of("success", true, "PublishInvoiceResult", JSON.writeValueAsString(List.of(
                Map.of("RefID", "other"), Map.of("RefID", REFERENCE, "InvNo", "00123", "TransactionID", TRANSACTION))))));
        assertThat(real.templates()).containsExactly(Map.of("InvSeries", SERIES));
        assertThat(real.publish(payload())).containsEntry("TransactionID", TRANSACTION).containsEntry("InvNo", "00123");
        var calls = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(calls.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(calls.getAllValues()).extracting(HttpRequest::method).containsExactly("GET", "POST");
    }

    @ParameterizedTest
    @ValueSource(strings = {"unmatched", "missing-number", "missing-id", "provider-error", "duplicates"})
    void refusesToAcceptAnAmbiguousOrUnusablePublicationResult(String variant) throws Exception {
        var rows = switch (variant) {
            case "unmatched" -> List.of(Map.of("RefID", "other"));
            case "missing-number" -> List.of(Map.of("RefID", REFERENCE, "TransactionID", TRANSACTION));
            case "missing-id" -> List.of(Map.of("RefID", REFERENCE, "InvNo", "123"));
            case "provider-error" -> List.of(Map.of("RefID", REFERENCE, "ErrorCode", "PROVIDER_FAILED"));
            default -> List.of(Map.of("RefID", REFERENCE), Map.of("RefID", REFERENCE));
        };
        stub(response(200, Map.of("success", true, "publishInvoiceResult", rows)));
        assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> real.publish(payload())).uncertain).isTrue();
    }

    @Test
    void checksTheIndividualEmailResultEvenIfTheEnclosingBatchReportsFailure() throws Exception {
        stub(response(200, Map.of("success", false, "data", List.of(Map.of("TransactionID", TRANSACTION,
                "SendEmailStatus", 2, "ErrorCode", "BATCH_WARNING")))),
            response(200, Map.of("success", true, "data", List.of(Map.of("transactionId", TRANSACTION, "isSentEmail", true)))));
        assertThat(real.sendEmail(TRANSACTION, "Người nhận", "buyer@example.invalid")).isEqualTo(2);
        assertThat(real.emailSent(TRANSACTION)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 5, 1})
    void rejectsAnUnconfirmedOrInvalidEmailResult(int status) throws Exception {
        stub(response(200, Map.of("data", List.of(Map.of("TransactionID", TRANSACTION, "SendEmailStatus", status, "ErrorCode", "FAILED")))));
        assertThat(assertThrows(MeInvoiceClient.Failure.class,
            () -> real.sendEmail(TRANSACTION, "Người nhận", "buyer@example.invalid")).uncertain).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"https://app.meinvoice.vn/invoice,true", "https://meinvoice.vn:443/view,true",
        "http://app.meinvoice.vn/invoice,false", "https://example.invalid/view,false", "https://app.meinvoice.vn:444/view,false", "bad space,false"})
    void acceptsOnlyProviderHttpsInvoiceLinks(String url, boolean allowed) throws Exception {
        stub(response(200, Map.of("success", true, "data", url)));
        if (allowed) assertThat(real.templatePreview(payload())).isEqualTo(url);
        else assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> real.view(TRANSACTION)).uncertain).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"400,false", "408,true", "500,true"})
    void distinguishesProviderRefusalFromUncertainExternalFailure(int status, boolean uncertain) throws Exception {
        stub(response(status, Map.of()));
        assertThat(assertThrows(MeInvoiceClient.Failure.class, real::templates).uncertain).isEqualTo(uncertain);
    }

    private MeInvoiceClient client(String mode) {
        var settings = new MeInvoiceSettings(true, mode, "sandbox", "fake-token", "0100000000", "GCMB thử", "Hà Nội", true, "");
        return new MeInvoiceClient(settings, JSON, http, URI.create("https://provider.example.invalid/invoice"));
    }

    private static Map<String, Object> payload() {
        return Map.of("RefID", REFERENCE, "InvSeries", SERIES, "InvoiceDetail", List.of(Map.of("ItemName", "Tiền phòng")));
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<String> response(int status, Map<String, Object> body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(JSON.writeValueAsString(body));
        return response;
    }

    @SafeVarargs
    @SuppressWarnings("unchecked")
    private final void stub(HttpResponse<String> first, HttpResponse<String>... remainder) throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(first, remainder);
    }
}
