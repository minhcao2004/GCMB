/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra đổi và khôi phục mật khẩu theo Report 5.1.
 */
package com.gcmb.backend.auth.service;

import com.gcmb.backend.auth.repository.AuthRepository;
import com.gcmb.backend.auth.repository.model.Account;
import com.gcmb.backend.auth.repository.model.Reset;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.ArgumentCaptor;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportAuthPasswordTest {
    private static final UUID USER = UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867");
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID RESET = UUID.fromString("47570000-0000-4000-8000-000000000006");
    private static final String CHALLENGE = "R".repeat(43);
    private static final String EMAIL = "builanhan@genzcinema.vn";
    private static final AuthCrypto CRYPTO = new AuthCrypto();
    private static final String RECEPTIONIST_HASH = CRYPTO.encode("ten123456@");
    private static final String MANUAL_HASH = CRYPTO.encode("Manual@1234");
    private static final String CODE_HASH = CRYPTO.encode(EMAIL + ":123456");

    static Stream<Arguments> passwordInputs() {
        return Stream.of(
            Arguments.of("PAM-021", false, null, null, null, "ten123456@", "NewManual@1234", "NewManual@1234", null),
            Arguments.of("PAM-022", false, null, null, null, null, "NewManual@1234", "NewManual@1234", "Vui lòng bổ sung mật khẩu hiện tại."),
            Arguments.of("PAM-023", false, null, null, null, "Sai@1234", "NewManual@1234", "NewManual@1234", "Mật khẩu hiện tại không đúng. Vui lòng nhập lại."),
            Arguments.of("PAM-024", false, null, null, null, "ten123456@", "NewManual@1234", "Different@1234", "Mật khẩu xác nhận không khớp với mật khẩu mới."),
            Arguments.of("PAM-025", false, null, null, null, "Manual@1234", "Manual@1234", "Manual@1234", "Mật khẩu mới phải khác mật khẩu hiện tại."),
            Arguments.of("PAM-026", false, null, null, null, "ten123456@", "Aa1@bbbb", "Aa1@bbbb", null),
            Arguments.of("PAM-027", false, null, null, null, "ten123456@", "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", null),
            Arguments.of("PAM-028", false, null, null, null, "ten123456@", "Aa1@bbb", "Aa1@bbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-029", false, null, null, null, "ten123456@", "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-030", false, null, null, null, "ten123456@", "aa1@bbbb", "aa1@bbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-031", false, null, null, null, "ten123456@", "AA1@BBBB", "AA1@BBBB", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-032", false, null, null, null, "ten123456@", "Aa@@bbbb", "Aa@@bbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-033", false, null, null, null, "ten123456@", "Aa11bbbb", "Aa11bbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-034", false, null, null, null, "ten123456@", "Aa1@ bb8", "Aa1@ bb8", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-035", false, null, null, null, "ten123456@", "NewManual@1234", "NewManual@1234", "Vui lòng đăng nhập lại"),
            
            Arguments.of("PAM-037", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "NewManual@1234", "NewManual@1234", null),
            Arguments.of("PAM-038", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", null, null, "NewManual@1234", "NewManual@1234", "Vui lòng bổ sung Mã xác minh."),
            Arguments.of("PAM-039", true, "builanhan@genzcinema.vn", "QQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQQ", "123456", null, "NewManual@1234", "NewManual@1234", "Mã xác minh không đúng. Vui lòng kiểm tra mã được gửi đến email của bạn."),
            Arguments.of("PAM-040", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "NewManual@1234", "NewManual@1234", "Mã xác minh đã hết hiệu lực. Vui lòng yêu cầu mã mới để tiếp tục."),
            Arguments.of("PAM-041", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "NewManual@1234", "NewManual@1234", "Mã xác minh đã hết hiệu lực. Vui lòng yêu cầu mã mới để tiếp tục."),
            Arguments.of("PAM-042", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "NewManual@1234", "NewManual@1234", "Mã xác minh đã hết hiệu lực. Vui lòng yêu cầu mã mới để tiếp tục."),
            Arguments.of("PAM-043", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "654321", null, "NewManual@1234", "NewManual@1234", "Mã xác minh không đúng. Vui lòng kiểm tra mã được gửi đến email của bạn."),
            Arguments.of("PAM-044", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Moi@1234", "NewManual@1234", "Mật khẩu xác nhận không khớp với mật khẩu mới."),
            Arguments.of("PAM-045", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Aa1@bbbb", "Aa1@bbbb", null),
            Arguments.of("PAM-046", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", null),
            Arguments.of("PAM-047", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Aa1@bbb", "Aa1@bbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-048", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Aa1@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-049", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "aa1@bbbb", "aa1@bbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-050", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "AA1@BBBB", "AA1@BBBB", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-051", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Aa@@bbbb", "Aa@@bbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-052", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Aa11bbbb", "Aa11bbbb", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("PAM-053", true, "builanhan@genzcinema.vn", "RRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRRR", "123456", null, "Aa1@", "Aa1@", "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng.")
        );
    }

    @ParameterizedTest(name = "{0} | reset={1}")
    @MethodSource("passwordInputs")
    void changesOrResetsPasswordWithReportInputs(String id, boolean reset, String email, String challenge,
            String code, String current, String password, String confirmation, String expectedError) {
        AuthRepository repository = mock(AuthRepository.class);
        RecoveryMailer mailer = mock(RecoveryMailer.class);
        AuthService service = new AuthService(repository, CRYPTO, mailer);
        String oldHash = id.equals("PAM-025") ? MANUAL_HASH : RECEPTIONIST_HASH;
        Account account = new Account(USER, "builanhan", EMAIL, oldHash, "ACTIVE",
            "RECEPTIONIST", BRANCH, "Hoa Bằng");
        Identity actor = new Identity(id.equals("PAM-035")
                ? UUID.fromString("ad863e9b-e9fc-db3e-74fe-f2a50d19d804") : USER,
            "builanhan", "RECEPTIONIST", "/le-tan", BRANCH, "Hoa Bằng");
        if (reset) {
            when(repository.findByEmail(EMAIL)).thenReturn(account);
            if (!id.equals("PAM-039")) {
                var resetState = new java.util.concurrent.atomic.AtomicReference<>(new Reset(RESET, CODE_HASH,
                    id.equals("PAM-040") ? Instant.parse("2026-11-27T00:00:00Z") : null,
                    id.equals("PAM-041") ? Instant.parse("2026-11-27T00:00:00Z") : null));
                when(repository.findReset(USER, AuthCrypto.hash(CHALLENGE))).thenAnswer(call -> resetState.get());
                doAnswer(call -> {
                    resetState.set(new Reset(RESET, CODE_HASH, call.getArgument(1), null));
                    return null;
                }).when(repository).consumeReset(eq(RESET), any(Instant.class));
                when(repository.resetExpired(RESET)).thenReturn(id.equals("PAM-042"));
            }
        } else {
            when(repository.findByUsername("builanhan")).thenReturn(account);
        }
        Runnable action = reset
            ? () -> service.reset(email, challenge, code, password, confirmation)
            : () -> service.changePassword(actor, current, password, confirmation);
        if (expectedError != null) {
            AuthFailure failure = assertThrows(AuthFailure.class, action::run, id);
            assertEquals(expectedError, failure.getMessage(), id);
            verify(repository, never()).changePassword(any(), any(), any());
            verify(repository, never()).consumeReset(any(), any());
            return;
        }
        action.run();
        ArgumentCaptor<String> newHash = ArgumentCaptor.forClass(String.class);
        verify(repository).changePassword(eq(USER), newHash.capture(), any(Instant.class));
        assertTrue(CRYPTO.matches(password, newHash.getValue()), id);
        assertFalse(CRYPTO.matches("WrongPassword123!", newHash.getValue()), id);
        assertEquals("RECEPTIONIST", account.role());
        assertEquals(BRANCH, account.branchId());
        if (reset) {
            verify(repository).consumeReset(eq(RESET), any(Instant.class));
            verify(repository).revokeTokens(eq(USER), any(Instant.class));
            AuthFailure reused = assertThrows(AuthFailure.class, action::run);
            assertEquals("Mã xác minh đã hết hiệu lực. Vui lòng yêu cầu mã mới để tiếp tục.", reused.getMessage());
            verify(repository, times(1)).changePassword(eq(USER), anyString(), any(Instant.class));
        } else {
            verify(repository).revokePendingResets(eq(USER), any(Instant.class));
        }
    }
}
