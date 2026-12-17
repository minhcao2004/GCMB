package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class SePayProviderContractTest {
    private static final String ACCOUNT = "922bfb39-6f21-4260-a00e-f76412581463";
    private static final String TRACKING = "track-1";
    private static final String EMAIL = "buyer@example.invalid";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final byte[] PDF = "%PDF-1.7 demo".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] XML = "<Invoice><Number>123</Number></Invoice>".getBytes(StandardCharsets.UTF_8);
    private final HttpClient http = mock(HttpClient.class);
    private final SePayEInvoiceClient client = client("sandbox");

    @Test
    void refreshesExpiredTokenAndReusesItForTheNextRead() throws Exception {
        stub(token("first"), response(401, "{}"), token("second"), data(Map.of("status", "Pending")), data(Map.of("status", "Issued")));
        assertThat(client.status(TRACKING).path("status").asText()).isEqualTo("Pending");
        assertThat(client.invoice(TRACKING).path("status").asText()).isEqualTo("Issued");
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(5)).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(request.getAllValues()).extracting(call -> call.uri().getPath()).containsExactly(
            "/v1/token", "/v1/invoices/create/check/track-1", "/v1/token", "/v1/invoices/create/check/track-1", "/v1/invoices/track-1");
        assertThat(request.getValue().headers().firstValue("Authorization")).contains("Bearer second");
    }

    @Test
    void returnsOnlyActiveVatTemplatesAndPublishesUsingTheSelectedSeries() throws Exception {
        stub(token("first"), data(account("mifi", true)), data(Map.of("tracking_code", TRACKING)));
        assertThat(client.publish(invoice("0100000000", "1.5"))).isEqualTo(TRACKING);
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(3)).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(request.getValue().method()).isEqualTo("POST");
        assertThat(request.getValue().uri().getPath()).isEqualTo("/v1/invoices/create");
    }

    @ParameterizedTest
    @CsvSource({"0100000000,1.5,1.5,Giờ,100000", "012345678901,1.125,1,Lượt,150000", "'',1,1,Giờ,100000"})
    void mapsBuyerIdentityAndConvertsUnsupportedQuantityPrecision(String code, String quantity,
            String expectedQuantity, String expectedUnit, int expectedUnitPrice) {
        var body = JSON.valueToTree(client.createBody(invoice(code, quantity)));
        var buyer = body.path("buyer");
        assertThat(buyer.path("email").asText()).isEqualTo(EMAIL);
        if (code.length() == 12) assertThat(buyer.path("national_id").asText()).isEqualTo(code);
        else if (code.isEmpty()) assertThat(buyer.path("type").asText()).isEqualTo("personal");
        else assertThat(buyer.path("tax_code").asText()).isEqualTo(code);
        var item = body.path("items").path(0);
        assertThat(item.path("quantity").decimalValue()).isEqualByComparingTo(expectedQuantity);
        assertThat(item.path("unit").asText()).isEqualTo(expectedUnit);
        assertThat(item.path("unit_price").intValue()).isEqualTo(expectedUnitPrice);
        assertThat(item.path("tax_rate").intValue()).isEqualTo(8);
    }

    @ParameterizedTest
    @CsvSource({"production,matbao,true,chỉ được dùng", "sandbox,'',true,chưa trả thông tin", "sandbox,mifi,false,chưa hoạt động"})
    void refusesUnsupportedIssuersAndInactiveAccounts(String environment, String issuer, boolean active, String reason) throws Exception {
        stub(token("first"), data(account(issuer, active)));
        assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> client(environment).templates())).hasMessageContaining(reason);
    }

    @ParameterizedTest
    @CsvSource({"409,true", "500,true", "408,true", "422,false"})
    void distinguishesDefinitiveAndUncertainPublicationErrors(int status, boolean uncertain) throws Exception {
        stub(token("first"), data(account("mifi", true)), response(status, "{\"error\":{\"code\":\"INVOICE_ERROR\"}}"));
        var failure = assertThrows(MeInvoiceClient.Failure.class, () -> client.publish(invoice("", "1")));
        assertThat(failure.uncertain).isEqualTo(uncertain);
        assertThat(failure).hasMessageContaining("HTTP " + status).hasMessageContaining("INVOICE_ERROR");
    }

    @Test
    void matchesLatestEmailDeliveryToBothReferenceAndRecipient() throws Exception {
        var old = Map.of("reference_code", TRACKING, "to_email", EMAIL, "created_at", "2026-11-01", "status", "failed");
        var matching = Map.of("reference_code", TRACKING, "to_email", "BUYER@example.invalid", "created_at", "2026-11-03", "status", "sent", "sent_at", "2026-11-03");
        var unrelated = Map.of("reference_code", TRACKING, "to_email", "other@example.invalid", "created_at", "2026-11-05", "status", "failed");
        stub(token("first"), data(Map.of("items", List.of(old, matching, unrelated))), data(Map.of("items", List.of(unrelated))));
        assertThat(client.emailStatus(TRACKING, EMAIL)).containsEntry("status", "sent").containsEntry("sentAt", "2026-11-03");
        assertThat(client.emailStatus(TRACKING, EMAIL)).containsEntry("status", "not_found");
    }

    @Test
    void downloadsValidatedPdfAndXmlThroughTheAuthenticatedApi() throws Exception {
        stub(token("first"), document("pdf", PDF), document("xml", XML));
        assertThat(client.download(TRACKING, "pdf", null)).isEqualTo(PDF);
        assertThat(client.download(TRACKING, "xml", "https://invalid.example.invalid/invoice.xml")).isEqualTo(XML);
    }

    @ParameterizedTest
    @CsvSource({"xml,html", "xml,broken", "pdf,html", "pdf,empty"})
    void rejectsUnexpectedDocumentContent(String type, String contents) throws Exception {
        byte[] file = switch (contents) {
            case "html" -> "<html>error</html>".getBytes(StandardCharsets.UTF_8);
            case "broken" -> "<Invoice>".getBytes(StandardCharsets.UTF_8);
            default -> new byte[0];
        };
        stub(token("first"), document(type, file));
        assertThrows(MeInvoiceClient.Failure.class, () -> client.download(TRACKING, type, null));
    }

    @Test
    @SuppressWarnings("unchecked")
    void acceptsSandboxPartnerRedirectToTheSameAllowedDocumentEndpointWithoutAnApiToken() throws Exception {
        var redirect = binaryResponse(302, new byte[0], Map.of("Location", List.of("/DownloadPDFCA.aspx?id=second")));
        var document = binaryResponse(200, PDF, Map.of());
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenReturn(redirect, document);
        assertThat(client.download(TRACKING, "pdf", "https://beta-portalv2.mifi.vn/DownloadPDFCA.aspx?id=first")).isEqualTo(PDF);
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(2)).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(request.getValue().uri().getQuery()).isEqualTo("id=second");
        assertThat(request.getValue().headers().firstValue("Authorization")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 404, 429})
    void surfacesTokenHttpErrorsAsNonPublicationFailures(int status) throws Exception {
        stub(response(status, "{}"));
        assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> client.status(TRACKING)).uncertain).isFalse();
    }

    @Test
    void validatesTrackingFormatAndProviderResponse() throws Exception {
        assertThrows(MeInvoiceClient.Failure.class, () -> client.status("invalid reference"));
        verifyNoInteractions(http);
        stub(token("first"), response(200, "{\"success\":false,\"data\":{}}"));
        assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> client.invoice(TRACKING))).hasMessageContaining("không hợp lệ");
    }

    @Test
    @SuppressWarnings("unchecked")
    void reportsNetworkTimeoutWithoutLeakingProviderCredentials() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new HttpTimeoutException("internal details"));
        assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> client.invoice(TRACKING)))
            .hasMessageContaining("Quá thời gian chờ").hasMessageNotContaining("internal details");
    }

    @Test
    void detectsAnUnavailableSeriesBeforePostingToTheProvider() throws Exception {
        var invoice = new HashMap<>(invoice("", "1"));
        invoice.put("InvSeries", "C26MISSING");
        stub(token("first"), data(account("mifi", true)));

        assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> client.publish(invoice)))
            .hasMessageContaining("không còn khả dụng");
        verify(http, times(2)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    void aSuccessfulHttpResponseWithoutValidTrackingRequiresReconciliation() throws Exception {
        stub(token("first"), data(account("mifi", true)), data(Map.of("tracking_code", "not valid")));

        var error = assertThrows(MeInvoiceClient.Failure.class, () -> client.publish(invoice("", "1")));
        assertThat(error.uncertain).isTrue();
        assertThat(error).hasMessageContaining("Tra cứu trước");
    }

    @Test
    void rejectsMissingTokenAndUnexpectedAccountId() throws Exception {
        stub(token(" "), token("valid"), data(Map.of("id", "another-account", "active", true, "provider", "mifi")));

        assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> client.invoice(TRACKING))).hasMessageContaining("thiếu mã xác thực");
        assertThat(assertThrows(MeInvoiceClient.Failure.class, client::templates)).hasMessageContaining("chưa hoạt động");
    }

    @Test
    void ignoresUnrelatedAndOlderEmailLogRowsAndDetectsAnInvalidLogEnvelope() throws Exception {
        var current = Map.of("reference_code", TRACKING, "to_email", EMAIL, "created_at", "2026-12-03", "status", "sent");
        var older = Map.of("reference_code", TRACKING, "to_email", EMAIL, "created_at", "2026-12-01", "status", "failed");
        var other = Map.of("reference_code", "another", "to_email", EMAIL, "created_at", "2026-12-04", "status", "failed");
        stub(token("token"), data(Map.of("items", List.of(current, older, other))), data(Map.of("items", Map.of())));

        assertThat(client.emailStatus(TRACKING, EMAIL)).containsEntry("status", "sent");
        assertThrows(MeInvoiceClient.Failure.class, () -> client.emailStatus(TRACKING, EMAIL));
    }

    @ParameterizedTest
    @ValueSource(strings = {"[broken", "{\"data\":[]}", "{\"success\":true}", "{\"success\":false,\"error\":{\"code\":\"E_BAD_DATA\"}}"})
    void invalidProviderEnvelopesAreReportedAsReadFailures(String body) throws Exception {
        stub(token("token"), response(200, body));
        var error = assertThrows(MeInvoiceClient.Failure.class, () -> client.status(TRACKING));
        assertThat(error.uncertain).isFalse();
        assertThat(error).hasMessageContaining("phản hồi không hợp lệ");
    }

    @ParameterizedTest
    @CsvSource({"pdf,xml,cGRm", "xml,xml,invalid-base64!"})
    void rejectsDownloadWhenTypeDoesNotMatchOrBase64IsInvalid(String requested, String returned, String content) throws Exception {
        stub(token("token"), data(Map.of("file_type", returned, "content", content)));
        assertThrows(MeInvoiceClient.Failure.class, () -> client.download(TRACKING, requested, null));
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToAuthenticatedDownloadWhenSandboxFileIsUnavailable() throws Exception {
        var unavailable = binaryResponse(503, new byte[0], Map.of());
        var session = token("token");
        var xml = document("xml", XML);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenReturn(unavailable, session, xml);
        assertThat(client.download(TRACKING, "xml", "https://beta-portalv2.mifi.vn/DownloadXml.aspx?id=one")).isEqualTo(XML);
        var requests = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http, times(3)).send(requests.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(requests.getAllValues().get(0).headers().firstValue("Accept")).contains("application/xml, text/xml");
        assertThat(requests.getValue().headers().firstValue("Authorization")).contains("Bearer token");
    }

    @Test
    @SuppressWarnings("unchecked")
    void preservesInterruptedStatusForBothApiAndPartnerDownloads() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenThrow(new InterruptedException("mock interrupt"));
        try {
            assertThat(assertThrows(MeInvoiceClient.Failure.class, () -> client.status(TRACKING)))
                .hasMessageContaining("bị gián đoạn");
            assertThat(Thread.interrupted()).isTrue();
            assertThat(assertThrows(MeInvoiceClient.Failure.class, () ->
                client.download(TRACKING, "pdf", "https://demo.matbao.in/api/ViewInvTemplate.aspx?fixture=invoice")))
                .hasMessageContaining("bị gián đoạn");
            assertThat(Thread.interrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void aProviderConnectionFailureDuringPublicationIsUncertain() throws Exception {
        var session = token("token");
        var provider = data(account("mifi", true));
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenReturn(session, provider).thenThrow(new IOException("mock connection closed"));
        var error = assertThrows(MeInvoiceClient.Failure.class, () -> client.publish(invoice("", "1")));
        assertThat(error.uncertain).isTrue();
        assertThat(error).hasMessageContaining("Không kết nối được");
    }

    private SePayEInvoiceClient client(String environment) {
        var configuration = new MeInvoiceSettings(true, "REAL", environment, "", "", "", "", true, "",
            MeInvoiceSettings.SEPAY, "test-client", "test-secret", ACCOUNT);
        return new SePayEInvoiceClient(configuration, JSON, http, URI.create("https://provider.example.invalid"));
    }

    private static Map<String, Object> invoice(String code, String quantity) {
        return Map.of("InvSeries", "C26TAT", "InvDate", "2026-11-30", "RefID", TRACKING, "BuyerEmail", EMAIL,
            "BuyerAddress", "Hà Nội", "BuyerTaxCode", code, "BuyerLegalName", "Khách thử", "TotalAmountOC", 162000,
            "InvoiceDetail", List.of(Map.of("Quantity", new BigDecimal(quantity), "LineNumber", 1, "ItemName", "Tiền phòng",
                "UnitName", "Giờ", "UnitPrice", 100000, "AmountOC", 150000, "DiscountAmountOC", 0, "VATRateName", "8%", "VATAmountOC", 12000)));
    }

    private static Map<String, Object> account(String provider, boolean active) {
        return Map.of("id", ACCOUNT, "active", active, "provider", provider,
            "templates", List.of(Map.of("invoice_series", "C26TAT", "template_code", "1"),
                Map.of("invoice_series", "OTHER", "template_code", "2"), Map.of("invoice_series", "", "template_code", "1")));
    }

    private static HttpResponse<String> token(String value) { return data(Map.of("access_token", value, "expires_in", 300)); }

    private static HttpResponse<String> document(String kind, byte[] contents) {
        return data(Map.of("file_type", kind, "content", Base64.getEncoder().encodeToString(contents)));
    }

    private static HttpResponse<String> data(Map<String, Object> value) {
        return response(200, JSON.writeValueAsString(Map.of("data", value)));
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of(), (name, value) -> true));
        return response;
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<byte[]> binaryResponse(int status, byte[] body, Map<String, List<String>> headers) {
        HttpResponse<byte[]> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(response.headers()).thenReturn(HttpHeaders.of(headers, (name, value) -> true));
        return response;
    }

    @SafeVarargs
    @SuppressWarnings("unchecked")
    private final void stub(HttpResponse<String> first, HttpResponse<String>... next) throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(first, next);
    }
}
