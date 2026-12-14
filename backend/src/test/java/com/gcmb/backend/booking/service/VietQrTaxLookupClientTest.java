package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

class VietQrTaxLookupClientTest {
    private final HttpClient http = mock(HttpClient.class);
    private final VietQrTaxLookupClient client = new VietQrTaxLookupClient(
        new ObjectMapper(), http, URI.create("https://vietqr.example"));

    @Test
    void findBusiness_branchTaxCode_normalizesLookupAndTrimsCompanyDetails() throws Exception {
        respond(200, """
            {"code":"00","data":{"id":" 0312345678-001 ","name":"  Công ty A  ","address":"  Hải Phòng  "}}
            """);

        assertThat(client.findBusiness(" 0312345678001 "))
            .isEqualTo(new VietQrTaxLookupClient.Business("0312345678-001", "Công ty A", "Hải Phòng"));
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(request.getValue().uri()).isEqualTo(URI.create("https://vietqr.example/v2/business/0312345678-001"));
        assertThat(request.getValue().method()).isEqualTo("GET");
        assertThat(request.getValue().headers().firstValue("Accept")).contains("application/json");
        assertThat(request.getValue().timeout()).contains(Duration.ofSeconds(6));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "031234567", "0312345678-ABC", "0312345678/001", "03123456789012"})
    void findBusiness_invalidTaxCode_rejectsBeforeCallingProvider(String code) {
        assertFailure(code, 400);
        verifyNoInteractions(http);
    }

    @ParameterizedTest
    @MethodSource("providerErrors")
    void findBusiness_providerError_preservesMeaningfulStatus(int status, String body, int expected) throws Exception {
        respond(status, body);
        assertFailure("0312345678", expected);
    }

    static Stream<Arguments> providerErrors() {
        return Stream.of(
            Arguments.of(400, "", 400), Arguments.of(404, "", 404), Arguments.of(429, "", 503),
            Arguments.of(500, "", 502), Arguments.of(302, "", 502),
            Arguments.of(200, "{\"code\":\"51\"}", 400), Arguments.of(200, "{\"code\":\"52\"}", 404),
            Arguments.of(200, "{\"code\":\"99\"}", 502), Arguments.of(200, "not JSON", 502),
            Arguments.of(200, "[]", 502), Arguments.of(200, "null", 502));
    }

    @ParameterizedTest
    @MethodSource("invalidBusinessRecords")
    void findBusiness_incompleteOrMismatchedRecord_requiresManualEntry(String id, String name, String address)
        throws Exception {
        respond(200, """
            {"code":"00","data":{"id":"%s","name":"%s","address":"%s"}}
            """.formatted(id, name, address));
        assertFailure("0312345678-001", 502);
    }

    static Stream<Arguments> invalidBusinessRecords() {
        return Stream.of(
            Arguments.of("0312345678", "Parent", "Hải Phòng"),
            Arguments.of("0312345678001", " ", "Hải Phòng"),
            Arguments.of("0312345678001", "Branch", " "),
            Arguments.of("0312345678001", "N".repeat(201), "Hải Phòng"),
            Arguments.of("0312345678001", "Branch", "A".repeat(2001)));
    }

    @Test
    void findBusiness_providerTimeout_returnsGatewayTimeout() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenThrow(new HttpTimeoutException("elapsed"));
        assertFailure("0312345678", 504);
    }

    @Test
    void findBusiness_connectionFailure_returnsBadGateway() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new IOException("offline"));
        assertFailure("0312345678", 502);
    }

    @Test
    void findBusiness_interruptedRequest_preservesInterruptStatus() throws Exception {
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenThrow(new InterruptedException());
        try {
            assertFailure("0312345678", 502);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    private void assertFailure(String code, int status) {
        assertThatThrownBy(() -> client.findBusiness(code)).isInstanceOfSatisfying(AuthFailure.class, failure -> {
            assertThat(failure.status()).isEqualTo(status);
            assertThat(failure.getMessage()).isNotBlank();
        });
    }

    @SuppressWarnings("unchecked")
    private void respond(int status, String body) throws Exception {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
    }
}
