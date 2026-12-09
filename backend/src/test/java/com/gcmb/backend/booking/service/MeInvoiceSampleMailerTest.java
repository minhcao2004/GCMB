package com.gcmb.backend.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.security.AuthSettings;
import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.net.ConnectException;
import java.net.URI;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class MeInvoiceSampleMailerTest {
    private final JsonNode sample = new ObjectMapper().valueToTree(Map.of("mode", "MOCK", "state", "SIMULATED",
        "invoiceNumber", "MOCK-2026", "payload", Map.of("BuyerLegalName", "Công ty <mẫu>",
            "InvoiceDetail", List.of(Map.of("LineNumber", 1, "ItemName", "Tiền phòng")),
            "TotalAmountWithoutVATOC", 100000, "TotalVATAmountOC", 8000, "TotalAmountOC", 108000)));
    private final JavaMailSender sender = mock(JavaMailSender.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<JavaMailSender> senders = mock(ObjectProvider.class);
    private final AuthSettings settings = new AuthSettings(false, "http://localhost:3000", "sender@example.invalid");
    private final MeInvoiceSampleMailer mailer = new MeInvoiceSampleMailer(senders, settings, true);

    @BeforeEach
    void configureMimeCreation() {
        when(senders.getIfAvailable()).thenReturn(sender);
        when(sender.createMimeMessage()).thenAnswer(call -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void sendsUtf8SampleAttachmentWithClearLabelsAndNoLocalLink() throws Exception {
        assertTrue(mailer.ready());
        mailer.send("Người nhận thử", "buyer@example.invalid", sample);

        var captured = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captured.capture());
        var message = captured.getValue();
        message.saveChanges();
        assertEquals("[MẪU MÔ PHỎNG GCMB] Hóa đơn GTGT", message.getSubject());
        var address = (InternetAddress) message.getRecipients(Message.RecipientType.TO)[0];
        assertEquals("Người nhận thử", address.getPersonal());
        assertEquals("buyer@example.invalid", address.getAddress());
        var parts = (Multipart) message.getContent();
        String text = parts.getBodyPart(0).getContent().toString();
        assertTrue(text.contains("KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ"));
        assertFalse(text.contains("localhost"));
        var attachment = parts.getBodyPart(1);
        assertEquals("hoa-don-mau-gcmb.html", attachment.getFileName());
        assertTrue(attachment.getContentType().toLowerCase(java.util.Locale.ROOT).contains("utf-8"));
        try (var stream = attachment.getInputStream()) {
            String html = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(html.contains("MẪU MÔ PHỎNG GCMB"));
            assertTrue(html.contains("Công ty &lt;mẫu&gt;"));
            assertTrue(html.contains("Tiền phòng"));
            assertFalse(html.contains("localhost"));
        }
    }

    @Test
    void disabledOrUnconfiguredSenderCannotSend() {
        var disabled = new MeInvoiceSampleMailer(senders, settings, false);
        var noFrom = new MeInvoiceSampleMailer(senders, new AuthSettings(false, "", ""), true);

        assertFalse(disabled.enabled());
        assertFalse(disabled.ready());
        assertFalse(noFrom.ready());
        assertFalse(assertThrows(MeInvoiceSampleMailer.MailFailure.class,
            () -> disabled.send("Khách", "buyer@example.invalid", sample)).uncertain());
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void sendsSePayLookupLinkAndBothOriginalFilesWithNeutralCustomerCopy() throws Exception {
        byte[] pdf = "%PDF-original".getBytes(StandardCharsets.UTF_8);
        byte[] xml = "<HDon>goc</HDon>".getBytes(StandardCharsets.UTF_8);
        var link = URI.create("https://invoice.example.invalid/lookup?code=fixture&format=pdf");
        new SePayInvoiceMailer(senders, settings).send("buyer@example.invalid", "359410", link, pdf, xml);
        var captured = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captured.capture());
        var message = captured.getValue();
        message.saveChanges();
        assertEquals("buyer@example.invalid", message.getRecipients(Message.RecipientType.TO)[0].toString());
        assertEquals("[GCMB] Hóa đơn điện tử 359410", message.getSubject());
        var parts = (Multipart) message.getContent();
        assertEquals(3, parts.getCount());
        var body = (Multipart) parts.getBodyPart(0).getContent();
        String plain = body.getBodyPart(0).getContent().toString();
        String html = body.getBodyPart(1).getContent().toString();
        assertTrue(plain.contains("Tra cứu hóa đơn\n" + link));
        assertTrue(html.contains("<a href=\"https://invoice.example.invalid/lookup?code=fixture&amp;format=pdf\">Tra cứu hóa đơn</a>"));
        for (String copy : List.of(plain, html)) {
            assertTrue(copy.contains("PDF và XML gốc đính kèm"));
            for (String label : List.of("demo", "sandbox", "minh họa")) {
                assertFalse(copy.toLowerCase(Locale.ROOT).contains(label));
            }
        }
        assertEquals("hoa-don-359410.pdf", parts.getBodyPart(1).getFileName());
        assertEquals("hoa-don-359410.xml", parts.getBodyPart(2).getFileName());
        try (var first = parts.getBodyPart(1).getInputStream(); var second = parts.getBodyPart(2).getInputStream()) {
            assertArrayEquals(pdf, first.readAllBytes());
            assertArrayEquals(xml, second.readAllBytes());
        }
    }

    @Test
    void refusesInjectedHeadersMultipleRecipientsAndUnfrozenDocuments() {
        assertFalse(assertThrows(MeInvoiceSampleMailer.MailFailure.class,
            () -> mailer.send("Khách\r\nBcc: X", "buyer@example.invalid", sample)).uncertain());
        assertFalse(assertThrows(MeInvoiceSampleMailer.MailFailure.class,
            () -> mailer.send("Khách", "buyer@example.invalid;other@example.invalid", sample)).uncertain());
        assertFalse(assertThrows(MeInvoiceSampleMailer.MailFailure.class,
            () -> mailer.send("Khách", "buyer@example.invalid", new ObjectMapper().createObjectNode())).uncertain());
        verify(sender, never()).send(any(MimeMessage.class));
    }

    static Stream<Arguments> transportFailures() {
        return Stream.of(Arguments.of(new MailAuthenticationException("private mail settings"), false),
            Arguments.of(new MailSendException("private mail settings", new ConnectException()), false),
            Arguments.of(new MailSendException("private mail settings", new SocketTimeoutException()), true));
    }

    @ParameterizedTest
    @MethodSource("transportFailures")
    void distinguishesDefiniteFailureFromUnknownHandoffWithoutExposingSmtpErrors(RuntimeException failure, boolean uncertain) {
        doThrow(failure).when(sender).send(any(MimeMessage.class));

        var result = assertThrows(MeInvoiceSampleMailer.MailFailure.class,
            () -> mailer.send("Khách", "buyer@example.invalid", sample));

        assertEquals(uncertain, result.uncertain());
        assertFalse(result.getMessage().contains("private mail settings"));
        assertEquals(null, result.getCause());
    }
}
