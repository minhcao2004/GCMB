package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.security.AuthSettings;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
public class SePayInvoiceMailer {
    private final ObjectProvider<JavaMailSender> senders;
    private final AuthSettings authSettings;

    public SePayInvoiceMailer(ObjectProvider<JavaMailSender> senders, AuthSettings authSettings) {
        this.senders = senders;
        this.authSettings = authSettings;
    }

    boolean ready() {
        return availableSender() != null;
    }

    void send(String recipient, String invoiceNumber, URI documentLink, byte[] pdf, byte[] xml) {
        var sender = availableSender();
        if (sender == null) throw new MailFailure(false);
        MimeMessage message;
        try {
            message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED, StandardCharsets.UTF_8.name());
            helper.setValidateAddresses(true);
            helper.setFrom(authSettings.mailFrom());
            helper.setTo(recipient);
            String greeting = "Kính gửi Quý khách,";
            String introduction = "GCMB gửi đến Quý khách hóa đơn điện tử số " + invoiceNumber + ".";
            String files = "Quý khách có thể xem tệp PDF và XML gốc đính kèm hoặc mở liên kết tra cứu bên dưới.";
            String linkText = "Tra cứu hóa đơn";
            String url = documentLink.toASCIIString();
            helper.setSubject("[GCMB] Hóa đơn điện tử " + invoiceNumber);
            helper.setText(
                greeting + "\n\n" + introduction + " " + files + "\n\n" + linkText + "\n" + url + "\n\nTrân trọng,\nGCMB",
                "<p>" + greeting + "</p><p>" + HtmlUtils.htmlEscape(introduction) + " " + files
                    + "</p><p><a href=\"" + HtmlUtils.htmlEscape(url) + "\">" + linkText + "</a></p><p>Trân trọng,<br>GCMB</p>");
            String filename = "hoa-don-" + invoiceNumber;
            helper.addAttachment(filename + ".pdf", new ByteArrayResource(pdf), "application/pdf");
            helper.addAttachment(filename + ".xml", new ByteArrayResource(xml), "application/xml");
        } catch (MessagingException | RuntimeException failure) {
            throw new MailFailure(false);
        }
        try {
            sender.send(message);
        } catch (RuntimeException failure) {
            throw new MailFailure(!MeInvoiceSampleMailer.definitelyBeforeHandoff(failure));
        }
    }

    private JavaMailSender availableSender() {
        String from = authSettings.mailFrom();
        return from == null || from.isBlank() ? null : senders.getIfAvailable();
    }

    static final class MailFailure extends RuntimeException {
        final boolean uncertain;

        MailFailure(boolean uncertain) {
            this.uncertain = uncertain;
        }
    }
}
