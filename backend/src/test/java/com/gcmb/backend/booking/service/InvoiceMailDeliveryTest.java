package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.security.AuthSettings;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.URI;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import java.util.stream.Stream;
import javax.net.ssl.SSLHandshakeException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.ObjectMapper;

class InvoiceMailDeliveryTest {
    private static final String RECIPIENT = "buyer@example.org";
    private static final URI PORTAL = URI.create("https://invoice.example.org/lookup?ref=17&lang=vi");
    private static final byte[] PDF = "%PDF-1.7 test".getBytes(StandardCharsets.UTF_8);
    private static final byte[] XML = "<invoice>17</invoice>".getBytes(StandardCharsets.UTF_8);
    private static final AuthSettings AUTH = new AuthSettings(false, "", "accounts@example.org");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String SIMULATION = """
        {"mode":"MOCK","state":"SIMULATED","invoiceNumber":"DEMO-17","payload":{
          "InvSeries":"C26TEST","BuyerLegalName":"Công ty <A>","TotalAmountOC":120000,
          "InvoiceDetail":[{"LineNumber":1,"ItemName":"Phòng & dịch vụ","Quantity":2,"VATRateName":"8%"}]}}
        """;

    @SuppressWarnings("unchecked")
    private final ObjectProvider<JavaMailSender> senders = mock(ObjectProvider.class);
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final MeInvoiceSampleMailer sample = new MeInvoiceSampleMailer(senders, AUTH, true);
    private final SePayInvoiceMailer sePay = new SePayInvoiceMailer(senders, AUTH);

    @Test
    void sendSample_simulatedInvoice_attachesLabeledHtmlWithoutChangingRecipient() throws Exception {
        var message = prepareSender();

        sample.send("  Nguyễn An  ", " BUYER@example.org ", JSON.readTree(SIMULATION));

        verify(sender).send(eq(message));
        message.saveChanges();
        var recipient = (InternetAddress) message.getAllRecipients()[0];
        assertThat(recipient.getAddress()).isEqualTo(RECIPIENT);
        assertThat(recipient.getPersonal()).isEqualTo("Nguyễn An");
        assertThat(message.getSubject()).contains("MẪU MÔ PHỎNG");
        var parts = (Multipart) message.getContent();
        var attachment = parts.getBodyPart(1);
        assertThat(attachment.getFileName()).isEqualTo("hoa-don-mau-gcmb.html");
        try (var content = attachment.getInputStream()) {
            assertThat(new String(content.readAllBytes(), StandardCharsets.UTF_8))
                .contains("KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ", "DEMO-17", "Công ty &lt;A&gt;", "Phòng &amp; dịch vụ", "120.000");
        }
    }

    @Test
    void sendSePay_originalDocuments_attachesBothFilesAndEscapesLookupLink() throws Exception {
        var message = prepareSender();

        sePay.send(RECIPIENT, "17", PORTAL, PDF, XML);

        verify(sender).send(eq(message));
        message.saveChanges();
        assertThat(message.getAllRecipients()).extracting(Object::toString).containsExactly(RECIPIENT);
        assertThat(message.getSubject()).isEqualTo("[GCMB] Hóa đơn điện tử 17");
        var parts = (Multipart) message.getContent();
        var alternatives = (Multipart) parts.getBodyPart(0).getContent();
        assertThat(alternatives.getBodyPart(0).getContent().toString()).contains(PORTAL.toASCIIString());
        assertThat(alternatives.getBodyPart(1).getContent().toString()).contains("ref=17&amp;lang=vi");
        assertAttachment(parts, 1, "hoa-don-17.pdf", PDF);
        assertAttachment(parts, 2, "hoa-don-17.xml", XML);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{}", "{\"mode\":\"SEPAY\",\"state\":\"SIMULATED\"}",
        "{\"mode\":\"MOCK\",\"state\":\"ISSUED\",\"payload\":{}}",
        "{\"mode\":\"MOCK\",\"state\":\"SIMULATED\",\"payload\":[]}"})
    void sendSample_invalidInvoice_failsWithoutCreatingMail(String content) {
        when(senders.getIfAvailable()).thenReturn(sender);

        assertThatThrownBy(() -> sample.send("Buyer", RECIPIENT, JSON.readTree(content)))
            .isInstanceOfSatisfying(MeInvoiceSampleMailer.MailFailure.class, failure -> assertThat(failure.uncertain()).isFalse());
        verifyNoInteractions(sender);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Name\nInjected", " ", "\t"})
    void sendSample_invalidRecipientName_failsBeforeCreatingMail(String name) {
        when(senders.getIfAvailable()).thenReturn(sender);

        assertThatThrownBy(() -> sample.send(name, RECIPIENT, JSON.readTree(SIMULATION)))
            .isInstanceOfSatisfying(MeInvoiceSampleMailer.MailFailure.class, failure -> assertThat(failure.uncertain()).isFalse());
        verifyNoInteractions(sender);
    }

    @Test
    void readiness_missingSenderOrAddress_disablesDelivery() {
        var disabled = new MeInvoiceSampleMailer(senders, AUTH, false);
        var missingAddress = new MeInvoiceSampleMailer(senders, new AuthSettings(false, "", " "), true);
        var missingAddressSePay = new SePayInvoiceMailer(senders, new AuthSettings(false, "", null));

        assertThat(disabled.enabled()).isFalse();
        assertThat(disabled.ready()).isFalse();
        assertThat(missingAddress.enabled()).isTrue();
        assertThat(missingAddress.ready()).isFalse();
        assertThat(missingAddressSePay.ready()).isFalse();
        assertThat(sePay.ready()).isFalse();
        assertThatThrownBy(() -> sePay.send(RECIPIENT, "17", PORTAL, PDF, XML))
            .isInstanceOfSatisfying(SePayInvoiceMailer.MailFailure.class, failure -> assertThat(failure.uncertain).isFalse());
        verifyNoInteractions(sender);
    }

    @Test
    void sendSePay_invalidRecipient_failsBeforeTransport() {
        prepareSender();
        assertThatThrownBy(() -> sePay.send("invalid-recipient", "17", PORTAL, PDF, XML))
            .isInstanceOfSatisfying(SePayInvoiceMailer.MailFailure.class, failure -> assertThat(failure.uncertain).isFalse());
        verify(sender).createMimeMessage();
        org.mockito.Mockito.verifyNoMoreInteractions(sender);
    }

    @ParameterizedTest
    @MethodSource("transportFailures")
    void send_transportFailure_classifiesWhetherHandoffMayHaveHappened(RuntimeException failure, boolean uncertain) {
        var message = prepareSender();
        doThrow(failure).when(sender).send(eq(message));
        assertThat(sample.ready()).isTrue();
        assertThat(sePay.ready()).isTrue();

        assertThatThrownBy(() -> sample.send("Buyer", RECIPIENT, JSON.readTree(SIMULATION)))
            .isInstanceOfSatisfying(MeInvoiceSampleMailer.MailFailure.class, error -> assertThat(error.uncertain()).isEqualTo(uncertain));
        assertThatThrownBy(() -> sePay.send(RECIPIENT, "17", PORTAL, PDF, XML))
            .isInstanceOfSatisfying(SePayInvoiceMailer.MailFailure.class, error -> assertThat(error.uncertain).isEqualTo(uncertain));
    }

    static Stream<Arguments> transportFailures() {
        return Stream.of(
            Arguments.of(new MailAuthenticationException("auth"), false),
            Arguments.of(new MailPreparationException("prepare"), false),
            Arguments.of(new MailParseException("parse"), false),
            Arguments.of(new RuntimeException(new ConnectException("offline")), false),
            Arguments.of(new RuntimeException(new UnknownHostException("dns")), false),
            Arguments.of(new RuntimeException(new NoRouteToHostException("routing")), false),
            Arguments.of(new RuntimeException(new SSLHandshakeException("tls")), false),
            Arguments.of(new IllegalStateException("connection lost after sending data"), true));
    }

    private MimeMessage prepareSender() {
        var message = new MimeMessage(Session.getInstance(new Properties()));
        when(senders.getIfAvailable()).thenReturn(sender);
        when(sender.createMimeMessage()).thenReturn(message);
        return message;
    }

    private static void assertAttachment(Multipart parts, int position, String filename, byte[] expected) throws Exception {
        var attachment = parts.getBodyPart(position);
        assertThat(attachment.getFileName()).isEqualTo(filename);
        try (var content = attachment.getInputStream()) {
            assertThat(content.readAllBytes()).isEqualTo(expected);
        }
    }
}
