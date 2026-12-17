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
    // [Đặt lại mật khẩu] Xử lý theo thứ tự yêu cầu để lần gửi sau vô hiệu mã của lần trước.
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
        // [Đặt lại mật khẩu] Tra cứu tài khoản và gửi email ở tác vụ nền để phản hồi không tiết lộ email đã đăng ký.
        try {
            deliveries.execute(() -> deliverCode(email, challenge));
        } catch (RejectedExecutionException busy) {
            throw new AuthFailure(503, "form", "Dịch vụ gửi mã đang bận. Vui lòng thử lại sau.");
        }
        return new Recovery(challenge, email);
    }

    private void deliverCode(String email, String challenge) {
        try {
            // [Đặt lại mật khẩu] Gọi AuthService.sendCode để cấp thông tin xác minh cho bước tiếp theo.
            authService.sendCode(email, challenge);
        } catch (RuntimeException failure) {
            // [Đặt lại mật khẩu] Ghi nhận lỗi gửi mã vì API đã phản hồi khi tiếp nhận yêu cầu.
            log.warn("Không xử lý được yêu cầu gửi mã khôi phục ({})", failure.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void stop() {
        deliveries.shutdownNow();
    }
}
