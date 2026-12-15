package com.gcmb.backend.auth.service;

import com.gcmb.backend.auth.dto.Recovery;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.CustomizableThreadCreator;

@Service
public class PasswordRecoveryRequests {
    private static final Logger log = LoggerFactory.getLogger(PasswordRecoveryRequests.class);

    private final AuthService authService;
    private final AuthCrypto authCrypto;
    // Process resend requests in order so a later request can invalidate the previous code.
    private final ThreadPoolExecutor deliveries = new ThreadPoolExecutor(
        1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64),
        new CustomizableThreadCreator("password-recovery-")::createThread
    );

    public PasswordRecoveryRequests(AuthService authService, AuthCrypto authCrypto) {
        this.authService = authService;
        this.authCrypto = authCrypto;
    }

    public Recovery requestCode(String address) {
        String email = AuthValidation.email(address);
        String challenge = authCrypto.token();
        // Account lookup and SMTP must both stay outside the public response path.
        try {
            deliveries.execute(() -> deliverCode(email, challenge));
        } catch (RejectedExecutionException busy) {
            throw new AuthFailure(503, "form", "Dịch vụ gửi mã đang bận. Vui lòng thử lại sau.");
        }
        return new Recovery(challenge, email);
    }

    private void deliverCode(String email, String challenge) {
        try {
            authService.sendCode(email, challenge);
        } catch (RuntimeException failure) {
            log.warn("Không xử lý được yêu cầu gửi mã khôi phục ({})", failure.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void stop() {
        deliveries.shutdownNow();
    }
}
