package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VietQrTaxLookupClientTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void acceptsOnlyCompleteVietQrResultsForTheExactBusinessOrBranchCode() throws Exception {
        var lookupRequests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v2/business/", exchange -> {
            assertEquals("GET", exchange.getRequestMethod());
            assertNull(exchange.getRequestHeaders().getFirst("Authorization"));
            lookupRequests.incrementAndGet();
            String code = exchange.getRequestURI().getPath().substring("/v2/business/".length());
            switch (code) {
                case "0316794479" -> reply(exchange, 200, business("0316794479", "Công ty thử", "Hà Nội"));
                case "0316794479-001" -> reply(exchange, 200, business("0316794479001", "Chi nhánh thử", "Đà Nẵng"));
                case "0316794479-002" -> reply(exchange, 200, business("0316794479", "Công ty mẹ", "Hà Nội"));
                case "0000000001" -> reply(exchange, 200, business("0000000001", "Thiếu địa chỉ", ""));
                case "0000000002" -> reply(exchange, 200, "{\"code\":\"51\"}");
                case "0000000003" -> reply(exchange, 200, "{\"code\":\"52\"}");
                case "0000000004" -> reply(exchange, 429, "{}");
                default -> reply(exchange, 404, "{}");
            }
        });
        server.start();
        try {
            var origin = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            var client = new VietQrTaxLookupClient(mapper, HttpClient.newHttpClient(), origin);
            assertEquals(400, assertThrows(AuthFailure.class, () -> client.findBusiness("012345678901")).status());
            assertEquals(0, lookupRequests.get());
            assertEquals(new VietQrTaxLookupClient.Business("0316794479", "Công ty thử", "Hà Nội"), client.findBusiness("0316794479"));
            assertEquals(new VietQrTaxLookupClient.Business("0316794479-001", "Chi nhánh thử", "Đà Nẵng"),
                client.findBusiness("0316794479001"));
            assertEquals(502, assertThrows(AuthFailure.class, () -> client.findBusiness("0316794479-002")).status());
            assertEquals(502, assertThrows(AuthFailure.class, () -> client.findBusiness("0000000001")).status());
            assertEquals(400, assertThrows(AuthFailure.class, () -> client.findBusiness("0000000002")).status());
            assertEquals(404, assertThrows(AuthFailure.class, () -> client.findBusiness("0000000003")).status());
            assertEquals(503, assertThrows(AuthFailure.class, () -> client.findBusiness("0000000004")).status());
            assertEquals(7, lookupRequests.get());
        } finally {
            server.stop(0);
        }
    }

    private String business(String code, String name, String address) {
        return mapper.writeValueAsString(Map.of("code", "00", "data", Map.of("id", code, "name", name, "address", address)));
    }

    @Test void requiresReceptionInTheBookingBranchAndANewRequestForASettledBill() {
        TaxInvoiceRepository repository = mock();
        var service = new TaxInvoiceService(repository, mapper);
        var bookingId = UUID.randomUUID();
        var branch = UUID.randomUUID();
        var actor = new Identity(UUID.randomUUID(), "reception", "RECEPTIONIST", "/", branch, "Cơ sở thử");
        var accountant = new Identity(UUID.randomUUID(), "accounting", "ACCOUNTANT", "/", branch, "Cơ sở thử");
        assertEquals(403, assertThrows(AuthFailure.class, () -> service.requireTaxLookupAccess(accountant, bookingId)).status());
        var readOnly = new Identity(actor.id(), actor.username(), actor.role(), actor.destination(), branch, actor.branchName(), true);
        assertEquals(403, assertThrows(AuthFailure.class, () -> service.requireTaxLookupAccess(readOnly, bookingId)).status());
        when(repository.isActiveAccountInScope(actor.id(), actor.role(), branch)).thenReturn(true);
        when(repository.findBookingWithBranch(bookingId, false))
            .thenReturn(List.of(Map.of("branch_id", UUID.randomUUID(), "status", "ACTIVE")));
        assertEquals(403, assertThrows(AuthFailure.class, () -> service.requireTaxLookupAccess(actor, bookingId)).status());
        when(repository.findBookingWithBranch(bookingId, false))
            .thenReturn(List.of(Map.of("branch_id", branch, "status", "ACTIVE")));
        assertEquals(409, assertThrows(AuthFailure.class, () -> service.requireTaxLookupAccess(actor, bookingId)).status());
        when(repository.hasSettledBill(bookingId)).thenReturn(true);
        assertDoesNotThrow(() -> service.requireTaxLookupAccess(actor, bookingId));
        when(repository.requestExists(bookingId)).thenReturn(true);
        assertEquals(409, assertThrows(AuthFailure.class, () -> service.requireTaxLookupAccess(actor, bookingId)).status());
    }

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
