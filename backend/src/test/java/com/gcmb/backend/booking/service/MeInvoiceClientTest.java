package com.gcmb.backend.booking.service;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;

class MeInvoiceClientTest {
    HttpServer server;
    final ObjectMapper mapper=new ObjectMapper();
    final AtomicInteger calls=new AtomicInteger();
    final String ref=UUID.randomUUID().toString();
    String body; int status=200;
    MeInvoiceClient client;
    @BeforeEach void setup() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/invoice",exchange->{
            calls.incrementAndGet();
            assertEquals("Bearer fake-token",exchange.getRequestHeaders().getFirst("Authorization"));
            if(exchange.getRequestURI().getPath().equals("/invoice")) {
                var request=mapper.readTree(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                assertEquals(2,request.path("SignType").asInt());
                assertEquals(ref,request.path("InvoiceData").get(0).path("RefID").asText());
            }
            byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);exchange.close();
        });server.start();
        var settings=new MeInvoiceSettings(true,"REAL","sandbox","fake-token","tax","seller","address",true);
        client=new MeInvoiceClient(settings,mapper,HttpClient.newHttpClient(),URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/invoice"));
    }
    @AfterEach void cleanup(){server.stop(0);}
    @Test void parsesStringEncodedResultAndPublishesExactlyOnce() {
        var result=Map.of("RefID",ref,"TransactionID","lookup","InvNo","0001","InvSeries","series","ErrorCode","");
        body=mapper.writeValueAsString(Map.of("success",true,"publishInvoiceResult",mapper.writeValueAsString(List.of(result))));
        assertEquals("0001",client.publish(Map.of("RefID",ref)).get("InvNo"));
        assertEquals(1,calls.get());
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
}
