package com.gcmb.backend.booking.service;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class MeInvoiceClientTest {
    HttpServer server;
    final ObjectMapper mapper=new ObjectMapper();
    final AtomicInteger calls=new AtomicInteger();
    final String ref=UUID.randomUUID().toString();
    String body; int status=200;
    volatile JsonNode invoiceWire;
    MeInvoiceClient client;
    @BeforeEach void setup() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/invoice",exchange->{
            calls.incrementAndGet();
            assertEquals("Bearer fake-token",exchange.getRequestHeaders().getFirst("Authorization"));
            if(exchange.getRequestURI().getPath().equals("/invoice")) {
                var request=mapper.readTree(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                assertEquals(2,request.path("SignType").asInt());
                invoiceWire = request.path("InvoiceData").get(0);
                assertEquals(ref,invoiceWire.path("RefID").asText());
            }
            if (exchange.getRequestURI().getPath().equals("/invoice/unpublishview")) {
                assertEquals("POST", exchange.getRequestMethod());
                invoiceWire = mapper.readTree(exchange.getRequestBody().readAllBytes());
            }
            if (exchange.getRequestURI().getPath().equals("/invoice/sendemail")) {
                assertEquals("POST", exchange.getRequestMethod());
                var message = mapper.readTree(exchange.getRequestBody().readAllBytes());
                assertTrue(message.path("IsInvoiceCode").asBoolean());
                assertFalse(message.path("IsInvoiceCalculatingMachine").asBoolean(true));
                var recipient = message.path("SendEmailDatas").get(0);
                assertEquals("lookup", recipient.path("TransactionID").asText());
                assertEquals("Khách thử", recipient.path("ReceiverName").asText());
                assertEquals("buyer@example.invalid", recipient.path("ReceiverEmail").asText());
            }
            if (exchange.getRequestURI().getPath().equals("/invoice/status")) {
                assertTrue(exchange.getRequestURI().getQuery().contains("inputType=1"));
                assertEquals("lookup", mapper.readTree(exchange.getRequestBody().readAllBytes()).get(0).asText());
            }
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });server.start();
        var settings=new MeInvoiceSettings(true,"REAL","sandbox","fake-token","tax","seller","address",true,"");
        client=new MeInvoiceClient(settings,mapper,HttpClient.newHttpClient(),URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/invoice"));
    }
    @AfterEach void cleanup(){server.stop(0);}
    @Test void parsesStringEncodedResultAndPublishesExactlyOnce() {
        var result=Map.of("RefID",ref,"TransactionID","lookup","InvNo","0001","InvSeries","series","ErrorCode","");
        body=mapper.writeValueAsString(Map.of("success",true,"publishInvoiceResult",mapper.writeValueAsString(List.of(result))));
        var payload = Map.<String,Object>of("RefID", ref, "InvoiceDetail", List.of(Map.of("ItemName", "Tiền phòng")));
        assertEquals("0001",client.publish(payload).get("InvNo"));
        assertEquals(1,calls.get());
        assertEquals("Tiền phòng", invoiceWire.path("OriginalInvoiceDetail").get(0).path("ItemName").asText());
        assertFalse(invoiceWire.has("InvoiceDetail"));
        assertTrue(payload.containsKey("InvoiceDetail"));
    }
    @Test void outerSuccessDoesNotHideAnIndividualInvoiceFailure() {
        body=mapper.writeValueAsString(Map.of("success",true,"publishInvoiceResult",List.of(Map.of("RefID",ref,"ErrorCode","InvalidTaxCode"))));
        assertTrue(assertThrows(MeInvoiceClient.Failure.class,()->client.publish(Map.of("RefID",ref))).uncertain);
        assertEquals(1,calls.get());
    }
    @Test void ambiguousServerFailureIsNeverAutomaticallyRetried() {
        status=503;body="not available";
        assertTrue(assertThrows(MeInvoiceClient.Failure.class,()->client.publish(Map.of("RefID",ref))).uncertain);
        assertEquals(1,calls.get());
    }
    @Test void refusesResultForAnotherInvoice() {
        body=mapper.writeValueAsString(Map.of("success",true,"publishInvoiceResult",List.of(Map.of("RefID",UUID.randomUUID().toString(),"TransactionID","another","InvNo","1"))));
        assertThrows(MeInvoiceClient.Failure.class,()->client.publish(Map.of("RefID",ref)));
    }
    @Test void refusesUnexpectedPdfHost() {
        body=mapper.writeValueAsString(Map.of("success",true,"data","https://example.invalid/secret"));
        assertThrows(MeInvoiceClient.Failure.class,()->client.view("lookup"));
    }

    @Test void templatePreviewPostsBareInvoiceDataWithOriginalLinesAndReturnsTheMisaLink() {
        String officialUrl = "https://test.download.meinvoice.vn/tra-cuu/downloadhandler.ashx?type=pdf&ext=test";
        body = mapper.writeValueAsString(Map.of("success", true, "data", officialUrl));
        var payload = Map.<String,Object>of("RefID", ref, "InvSeries", "1C26TAA", "RoomNo", "402",
            "CheckIn", "2026-12-03", "CheckOut", "2026-12-04",
            "InvoiceDetail", List.of(Map.of("ItemName", "Tiền phòng", "UnitName", "Giờ")));

        assertEquals(officialUrl, client.templatePreview(payload));
        assertEquals(ref, invoiceWire.path("RefID").asText());
        assertEquals("1C26TAA", invoiceWire.path("InvSeries").asText());
        assertEquals("402", invoiceWire.path("RoomNo").asText());
        assertEquals("2026-12-03", invoiceWire.path("CheckIn").asText());
        assertEquals("2026-12-04", invoiceWire.path("CheckOut").asText());
        assertEquals("Tiền phòng", invoiceWire.path("OriginalInvoiceDetail").get(0).path("ItemName").asText());
        assertEquals("Giờ", invoiceWire.path("OriginalInvoiceDetail").get(0).path("UnitName").asText());
        assertFalse(invoiceWire.has("InvoiceDetail"));
        assertFalse(invoiceWire.has("InvoiceData"));
        assertTrue(payload.containsKey("InvoiceDetail"));
    }

    @Test void templatePreviewRejectsAnInvoiceUrlOnAnUntrustedHost() {
        body = mapper.writeValueAsString(Map.of("success", true, "data", "https://test.download.meinvoice.vn.example.invalid/invoice"));

        assertThrows(MeInvoiceClient.Failure.class, () -> client.templatePreview(Map.of("RefID", ref)));
    }

    @Test void emailUsesMatchingPerInvoiceStatusEvenWhenOuterEnvelopeReportsFalse() {
        body = mapper.writeValueAsString(Map.of("success", false, "data",
            mapper.writeValueAsString(List.of(Map.of("TransactionID", "lookup", "SendEmailStatus", 3, "ErrorCode", "")))));

        assertEquals(3, client.sendEmail("lookup", "Khách thử", "buyer@example.invalid"));
        assertEquals(1, calls.get());
    }

    @Test void anEmailStatusForAnotherInvoiceDoesNotConfirmDelivery() {
        body = mapper.writeValueAsString(Map.of("success", true, "data",
            List.of(Map.of("TransactionID", "other-invoice", "SendEmailStatus", 3))));

        assertTrue(assertThrows(MeInvoiceClient.Failure.class,
            () -> client.sendEmail("lookup", "Khách thử", "buyer@example.invalid")).uncertain);
        assertEquals(1, calls.get());
    }

    @Test void reconcilesEmailOnlyFromAnExplicitStatusForTheMatchingInvoice() {
        body = mapper.writeValueAsString(Map.of("success", true, "data",
            List.of(Map.of("TransactionID", "lookup", "IsSentEmail", true))));

        assertTrue(client.emailSent("lookup"));
        body = mapper.writeValueAsString(Map.of("success", true, "data",
            List.of(Map.of("TransactionID", "lookup", "IsSentEmail", false))));
        assertFalse(client.emailSent("lookup"));
    }
}
