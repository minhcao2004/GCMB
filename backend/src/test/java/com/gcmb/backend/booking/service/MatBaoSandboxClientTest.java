package com.gcmb.backend.booking.service;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MatBaoSandboxClientTest {
    private static final String APPROVED = "demo@example.invalid";
    private static final String REF = "386ecdbc-2468-413e-99f7-c023db433d5b";
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = mock(HttpClient.class);
    private MatBaoSandboxClient client;

    @BeforeEach
    void setUp() {
        when(http.followRedirects()).thenReturn(HttpClient.Redirect.NEVER);
        client = new MatBaoSandboxClient("fixture-tax", "fixture-user", "fixture-password", mapper, http, APPROVED);
    }

    @Test
    void publishesOneSanitizedInvoiceOnTheDemoHostAndParsesNestedResult() throws Exception {
        when(http.send(any(HttpRequest.class), org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
            .thenAnswer(invocation -> {
                HttpRequest request = invocation.getArgument(0);
                assertEquals("https", request.uri().getScheme());
                assertEquals("demo-api-hddt.matbao.in", request.uri().getHost());
                assertEquals(11443, request.uri().getPort());
                assertEquals("POST", request.method());
                if ("/api/auth/login".equals(request.uri().getPath())) {
                    return response(Map.of("success", true, "errorCode", 200,
                        "data", Map.of("accessToken", "fixture-token")));
                }

                assertEquals("/api/invoice/create-invoice", request.uri().getPath());
                assertEquals("Bearer fixture-token", request.headers().firstValue("Authorization").orElseThrow());
                JsonNode wire = mapper.readTree(readBody(request));
                assertTrue(wire.isArray());
                assertEquals(1, wire.size());
                JsonNode invoice = wire.get(0);
                assertEquals(APPROVED, invoice.path("NMua_DCTDTu").asText());
                assertEquals("Khách thử GCMB", invoice.path("NMua_Ten").asText());
                assertEquals("", invoice.path("NMua_MST").asText());
                assertFalse(wire.toString().contains("PRIVATE_FIXTURE"));
                assertFalse(wire.toString().contains(REF));
                String reference = invoice.path("MTChieu").asText();
                assertTrue(reference.matches("GZ[0-9A-F]{18}"));
                assertEquals(reference, invoice.path("MaTraCuu").asText());
                assertEquals(1, invoice.path("KTraMTChieuTrung").asInt());
                assertEquals(150000, invoice.path("TgThTien").asInt());
                assertEquals(12000, invoice.path("TgTThue").asInt());
                assertEquals(162000, invoice.path("TgTTTBSo").asInt());
                assertEquals(162000, invoice.path("DSHHDVu").get(0).path("TgTien").asInt());
                return response(Map.of("success", true, "errorCode", 200, "data", List.of(
                    Map.of("success", true, "errorCode", 200, "data", Map.of("khmshDon", "1",
                        "khhDon", "C26TAT", "shDon", 42, "mtChieu", reference,
                        "maTraCuu", reference, "maSoHDon", "fixture-transaction")))));
            });

        Map<String, Object> result = client.publish(invoice(APPROVED));
        assertEquals("fixture-transaction", result.get("TransactionID"));
        assertEquals("42", result.get("InvNo"));
        assertEquals("C26TAT", result.get("InvSeries"));
        verify(http, times(2)).send(any(HttpRequest.class), any());
    }

    @Test
    void rejectsARecipientMismatchBeforeAnyNetworkCall() throws Exception {
        MeInvoiceClient.Failure failure = assertThrows(MeInvoiceClient.Failure.class,
            () -> client.publish(invoice("other@example.invalid")));

        assertFalse(failure.uncertain);
        verify(http, never()).send(any(HttpRequest.class), any());
    }

    private static Map<String, Object> invoice(String recipient) {
        return Map.ofEntries(Map.entry("RefID", REF), Map.entry("InvDate", "2026-12-05"),
            Map.entry("InvSeries", "C26TAT"), Map.entry("BuyerEmail", recipient),
            Map.entry("BuyerFullName", "PRIVATE_FIXTURE_NAME"), Map.entry("BuyerAddress", "PRIVATE_FIXTURE_ADDRESS"),
            Map.entry("BuyerTaxCode", "PRIVATE_FIXTURE_TAX"), Map.entry("RoomNo", "PRIVATE_FIXTURE_ROOM"),
            Map.entry("TotalAmountWithoutVATOC", 150000), Map.entry("TotalVATAmountOC", 12000),
            Map.entry("TotalAmountOC", 162000), Map.entry("InvoiceDetail", List.of(Map.of(
                "ItemName", "PRIVATE_FIXTURE_ITEM", "AmountWithoutVATOC", 150000, "VATAmountOC", 12000,
                "VATRateName", "8%"))));
    }

    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(Map<String, Object> data) {
        HttpResponse<String> response = mock(HttpResponse.class);
        String body = mapper.writeValueAsString(data);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(body);
        return response;
    }

    private static byte[] readBody(HttpRequest request) throws Exception {
        var contents = new ByteArrayOutputStream();
        var completed = new CompletableFuture<byte[]>();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            @Override public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }
            @Override public void onNext(ByteBuffer buffer) {
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                contents.writeBytes(bytes);
            }
            @Override public void onError(Throwable failure) {
                completed.completeExceptionally(failure);
            }
            @Override public void onComplete() {
                completed.complete(contents.toByteArray());
            }
        });
        return completed.get(5, TimeUnit.SECONDS);
    }
}
