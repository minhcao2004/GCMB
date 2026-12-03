package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.security.AuthSettings;
import com.gcmb.backend.auth.service.AuthValidation;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.IdentityHashMap;
import javax.net.ssl.SSLHandshakeException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class MeInvoiceSampleMailer {
    private static final String UTF_8 = StandardCharsets.UTF_8.name();
    private final ObjectProvider<JavaMailSender> senders;
    private final AuthSettings authSettings;
    private final boolean enabled;

    public MeInvoiceSampleMailer(ObjectProvider<JavaMailSender> senders, AuthSettings authSettings,
                                 @Value("${MEINVOICE_SAMPLE_EMAIL_ENABLED:false}") boolean enabled) {
        this.senders = senders;
        this.authSettings = authSettings;
        this.enabled = enabled;
    }

    public boolean enabled() {
        return enabled;
    }

    public boolean ready() {
        return availableSender() != null;
    }

    public void send(String recipientName, String recipientEmail, JsonNode frozenSimulation) {
        MimeMessage message;
        JavaMailSender sender;
        try {
            sender = availableSender();
            if (sender == null || frozenSimulation == null || !"MOCK".equals(frozenSimulation.path("mode").asText())
                || !"SIMULATED".equals(frozenSimulation.path("state").asText()) || !frozenSimulation.path("payload").isObject()) {
                throw new MailFailure(false);
            }
            String name = headerName(AuthValidation.required(recipientName, "recipientName", "tên người nhận", 200, true));
            String email = AuthValidation.email(recipientEmail);
            message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED, UTF_8);
            helper.setValidateAddresses(true);
            helper.setFrom(headerName(authSettings.mailFrom()));
            helper.setTo(new InternetAddress(email, name, UTF_8));
            helper.setSubject("[MẪU MÔ PHỎNG GCMB] Hóa đơn GTGT");
            helper.setText("Chào " + name + ",\n\n"
                + "GCMB gửi bạn hóa đơn mẫu trong tệp đính kèm.\n"
                + "MÔ PHỎNG · KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ.\n\n"
                + "Bạn có thể mở tệp HTML bằng trình duyệt để xem chi tiết.");
            byte[] sample = MeInvoiceSample.render(frozenSimulation).getBytes(StandardCharsets.UTF_8);
            helper.addAttachment("hoa-don-mau-gcmb.html", new ByteArrayResource(sample), "text/html; charset=UTF-8");
        } catch (MessagingException | UnsupportedEncodingException | RuntimeException failure) {
            throw new MailFailure(false);
        }
        try {
            sender.send(message);
        } catch (RuntimeException failure) {
            throw new MailFailure(!definitelyBeforeHandoff(failure));
        }
    }

    private JavaMailSender availableSender() {
        String from = authSettings.mailFrom();
        if (!enabled || from == null || from.isBlank()) return null;
        return senders.getIfAvailable();
    }

    private static String headerName(String name) {
        if (name.codePoints().anyMatch(Character::isISOControl)) throw new MailFailure(false);
        return name;
    }

    private static boolean definitelyBeforeHandoff(Throwable failure) {
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable,Boolean>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof MailAuthenticationException || cause instanceof MailPreparationException
                || cause instanceof MailParseException || cause instanceof ConnectException
                || cause instanceof UnknownHostException || cause instanceof NoRouteToHostException
                || cause instanceof SSLHandshakeException) return true;
        }
        return false;
    }

    public static final class MailFailure extends RuntimeException {
        private final boolean uncertain;

        public MailFailure(boolean uncertain) {
            super(uncertain ? "Chưa xác định máy chủ email đã nhận bản mẫu." : "Chưa gửi được email bản mẫu.");
            this.uncertain = uncertain;
        }

        public boolean uncertain() {
            return uncertain;
        }
    }
}
