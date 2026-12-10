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

class CassoTaxLookupClientTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void fetchesBusinessDetailsWithABackendTokenAndPreservesBranchCodes() throws Exception {
        var tokenRequests = new AtomicInteger();
        var lookupRequests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/oauth/token", exchange -> {
            var body = mapper.readTree(exchange.getRequestBody());
            assertEquals("POST", exchange.getRequestMethod());
            assertEquals("test-app", body.path("app_id").asText());
            assertEquals("test-secret", body.path("app_secret").asText());
            reply(exchange, 200, "{\"access_token\":\"test-token\",\"expires_in\":900}");
            tokenRequests.incrementAndGet();
        });
        server.createContext("/idkit/v1/business/", exchange -> {
            assertEquals("Bearer test-token", exchange.getRequestHeaders().getFirst("Authorization"));
            String code = exchange.getRequestURI().getPath().substring("/idkit/v1/business/".length());
            int attempt = lookupRequests.incrementAndGet();
            if (attempt == 1) {
                assertEquals("0316794479", code);
                reply(exchange, 200, """
                    {"business":{"taxCode":"0316794479","name":"Công ty thử","address":"Hà Nội"}}
                    """);
            } else if (attempt == 2) {
                assertEquals("0316794479-001", code);
                reply(exchange, 200, """
                    {"business":{"taxCode":"0316794479001","name":"Chi nhánh thử","address":"Đà Nẵng"}}
                    """);
            } else if (attempt == 3) {
                reply(exchange, 404, "{}");
            } else {
                reply(exchange, 200, """
                    {"business":{"taxCode":"0316794479","name":"Công ty khác","address":"Hà Nội"}}
                    """);
            }
        });
        server.start();
        try {
            var origin = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
            var client = new CassoTaxLookupClient(mapper, "test-app", "test-secret", HttpClient.newHttpClient(), origin);
            assertEquals(400, assertThrows(AuthFailure.class, () -> client.findBusiness("012345678901")).status());
            assertEquals(0, tokenRequests.get());
            assertEquals(new CassoTaxLookupClient.Business("0316794479", "Công ty thử", "Hà Nội"), client.findBusiness("0316794479"));
            assertEquals(new CassoTaxLookupClient.Business("0316794479-001", "Chi nhánh thử", "Đà Nẵng"),
                client.findBusiness("0316794479001"));
            assertEquals(404, assertThrows(AuthFailure.class, () -> client.findBusiness("0000000000")).status());
            assertEquals(502, assertThrows(AuthFailure.class, () -> client.findBusiness("0000000000")).status());
            assertEquals(1, tokenRequests.get());
            assertEquals(4, lookupRequests.get());
        } finally {
            server.stop(0);
        }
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
