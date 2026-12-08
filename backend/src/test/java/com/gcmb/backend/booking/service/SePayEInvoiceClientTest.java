package com.gcmb.backend.booking.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class SePayEInvoiceClientTest {
    private static final String ACCOUNT = "00000000-0000-0000-0000-000000000001";
    private static final String EMAIL = "tester@example.invalid";
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void publishesUsingTheSandboxContractAndMatchesTheExactEmailLog() throws IOException {
        var submitted = new AtomicReference<JsonNode>();
        var tokenHeader = new AtomicReference<String>();
        var invoiceHeader = new AtomicReference<String>();
        var issuer = new AtomicReference<>("matbao");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/token", exchange -> {
            tokenHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            reply(exchange, 200, """
                {"success":true,"data":{"access_token":"fake-token","expires_in":86400}}
                """);
        });
        server.createContext("/v1/provider-accounts/" + ACCOUNT, exchange -> reply(exchange, 200, """
            {"success":true,"data":{"id":"%s","provider":"%s","active":true,"templates":[
              {"template_code":"2","invoice_series":"C26TSE"},
              {"template_code":"1","invoice_series":"C26TSE","invoice_label":"GTGT"}]}}
            """.formatted(ACCOUNT, issuer.get())));
        server.createContext("/v1/invoices/create", exchange -> {
            invoiceHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            submitted.set(mapper.readTree(exchange.getRequestBody()));
            reply(exchange, 200, """
                {"success":true,"data":{"tracking_code":"tracking-01"}}
                """);
        });
        server.createContext("/v1/email-logs", exchange -> reply(exchange, 200, """
            {"data":{"items":[
              {"reference_code":"ref-01-extra","to_email":"tester@example.invalid","status":"failed","created_at":"2026-12-07 16:00:00"},
              {"reference_code":"ref-01","to_email":"other@example.invalid","status":"failed","created_at":"2026-12-07 15:00:00"},
              {"reference_code":"ref-01","to_email":"tester@example.invalid","status":"sent","created_at":"2026-12-07 14:00:00","sent_at":"2026-12-07 14:00:01"}]}}
            """));
        server.createContext("/v1/invoices/tracking-01/download", exchange -> reply(exchange, 200, """
            {"success":true,"data":{"file_type":"pdf","content":"JVBERi0="}}
            """));
        server.start();
        try {
            var base = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            var client = new SePayEInvoiceClient(settings("sandbox"), mapper, HttpClient.newHttpClient(), base);
            assertEquals(List.of(Map.of("InvSeries", "C26TSE", "TemplateName", "GTGT", "IssuingProvider", "matbao")), client.templates());
            assertEquals("tracking-01", client.publish(invoice("012345678901")));
            assertEquals("Basic Y2xpZW50OnNlY3JldA==", tokenHeader.get());
            assertEquals("Bearer fake-token", invoiceHeader.get());
            var body = submitted.get();
            assertFalse(body.path("is_draft").asBoolean());
            assertEquals("ref-01", body.path("reference_code").asText());
            assertEquals(108030, body.path("total_amount").asInt());
            assertEquals(8000, body.path("items").get(0).path("tax_amount").asInt());
            assertEquals(10000, body.path("items").get(0).path("discount_amount").asInt());
            assertEquals("GCMB-1", body.path("items").get(0).path("item_code").asText());
            assertEquals("Tiền phòng", body.path("items").get(0).path("item_name").asText());
            var fractionalRoom = body.path("items").get(1);
            assertEquals("GCMB-2", fractionalRoom.path("item_code").asText());
            assertEquals(1, fractionalRoom.path("quantity").asInt());
            assertEquals("Lượt", fractionalRoom.path("unit").asText());
            assertEquals(28, fractionalRoom.path("unit_price").asInt());
            assertEquals(2, fractionalRoom.path("tax_amount").asInt());
            assertEquals("buyer@example.invalid", body.path("buyer").path("email").asText());
            var anotherInvoice = new java.util.HashMap<>(invoice("012345678901"));
            anotherInvoice.put("BuyerEmail", "another-buyer@example.invalid");
            assertEquals("another-buyer@example.invalid", mapper.valueToTree(client.createBody(anotherInvoice))
                .path("buyer").path("email").asText());
            assertEquals("Người mua", body.path("buyer").path("name").asText());
            assertEquals("Địa chỉ khách", body.path("buyer").path("address").asText());
            assertEquals("012345678901", body.path("buyer").path("national_id").asText());
            assertEquals(Map.of("status", "sent", "sentAt", "2026-12-07 14:00:01"), client.emailStatus("ref-01", EMAIL));
            assertArrayEquals("%PDF-".getBytes(StandardCharsets.US_ASCII), client.download("tracking-01", "pdf"));
            submitted.set(null);
            var production = new SePayEInvoiceClient(settings("production"), mapper, HttpClient.newHttpClient(), base);
            assertThrows(SePayEInvoiceClient.UnsupportedIssuer.class, production::templates);
            assertThrows(SePayEInvoiceClient.UnsupportedIssuer.class, () -> production.publish(invoice("012345678901")));
            assertNull(submitted.get(), "Sandbox authorization must not allow a production create request");
            issuer.set("partner-issuer");
            assertFalse(client.templates().isEmpty());
            issuer.set("");
            assertThrows(SePayEInvoiceClient.UnsupportedIssuer.class, client::templates);
            assertThrows(SePayEInvoiceClient.UnsupportedIssuer.class, () -> client.publish(invoice("012345678901")));
            assertNull(submitted.get(), "An unsupported account must be blocked before POST /invoices/create");
        } finally {
            server.stop(0);
        }
    }

    @Test void productionUsesTheRequestedEmailAndDistinguishesPersonalIdentifierFromTaxCode() {
        var client = new SePayEInvoiceClient(settings("production"), mapper, HttpClient.newHttpClient(), URI.create("http://localhost"));
        var person = mapper.valueToTree(client.createBody(invoice("012345678901"))).path("buyer");
        assertEquals("buyer@example.invalid", person.path("email").asText());
        assertEquals("Người mua", person.path("name").asText());
        assertEquals("012345678901", person.path("national_id").asText());
        assertFalse(person.has("tax_code"));
        var company = mapper.valueToTree(client.createBody(invoice("0123456789"))).path("buyer");
        assertEquals("0123456789", company.path("tax_code").asText());
        assertEquals("Người mua", company.path("legal_name").asText());
        assertEquals("Người mua", company.path("name").asText());
    }

    private MeInvoiceSettings settings(String environment) {
        return new MeInvoiceSettings(true, "REAL", environment, "", "", "", "", true, "", MeInvoiceSettings.SEPAY,
            "client", "secret", ACCOUNT);
    }

    private Map<String,Object> invoice(String code) {
        var line = Map.of("LineNumber", 1, "ItemName", "Tiền phòng", "UnitName", "Giờ", "Quantity", 1,
            "UnitPrice", 110000, "AmountOC", 110000, "DiscountAmountOC", 10000, "VATRateName", "8%", "VATAmountOC", 8000);
        var fractionalRoom = Map.of("LineNumber", 2, "ItemName", "Tiền sử dụng lẻ", "UnitName", "Giờ", "Quantity", new BigDecimal("0.001"),
            "UnitPrice", 28000, "AmountOC", 28, "DiscountAmountOC", 0, "VATRateName", "8%", "VATAmountOC", 2);
        return Map.of("RefID", "ref-01", "InvSeries", "C26TSE", "InvDate", "2026-12-07", "BuyerEmail", "buyer@example.invalid",
            "BuyerAddress", "Địa chỉ khách", "BuyerFullName", "Người đặt dịch vụ", "BuyerLegalName", "Người mua", "BuyerTaxCode", code,
            "TotalAmountOC", 108030, "InvoiceDetail", List.of(line, fractionalRoom));
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var response = exchange.getResponseBody()) { response.write(bytes); }
    }
}
