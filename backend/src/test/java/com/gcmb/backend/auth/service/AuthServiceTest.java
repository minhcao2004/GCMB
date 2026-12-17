/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 13/10/2026
 * Description: Kiểm thử đơn vị nghiệp vụ đăng nhập, khôi phục mật khẩu, xác thực phiên và đăng xuất.
 */

package com.gcmb.backend.auth.service;

import com.gcmb.backend.auth.controller.AuthController;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.dto.LoginResult;
import com.gcmb.backend.auth.repository.model.Account;
import com.gcmb.backend.auth.repository.model.Reset;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.repository.AuthRepository;
import com.gcmb.backend.auth.security.AuthCrypto;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    private static final UUID USER_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");
    private static final UUID RESET_ID = UUID.fromString("20000000-0000-0000-0000-000000000002");
    private static final String USERNAME = "staff";
    private static final String EMAIL = "staff@example.com";
    private static final String PASSWORD = "  Original password 123  ";
    private static final String RECEPTIONIST_DEMO_PASSWORD = "ten123456@";
    private static final String MANAGEMENT_DEMO_PASSWORD = "123";
    private static final String NEW_PASSWORD = "ReplacementPassword123!";
    private static final String PASSWORD_HASH = "{pbkdf2-gcmb}stored-password";
    private static final String NEW_PASSWORD_HASH = "{pbkdf2-gcmb}new-password";
    private static final String CODE_HASH = "{pbkdf2-gcmb}stored-code";
    private static final String CODE = "038291";
    private static final String DUMMY_TOKEN = "D".repeat(43);
    private static final String DUMMY_HASH = "{pbkdf2-gcmb}dummy";
    private static final String SESSION_TOKEN = "S".repeat(43);
    private static final String CHALLENGE = "C".repeat(43);

    @Mock AuthRepository repository;
    @Mock AuthCrypto crypto;
    @Mock RecoveryMailer mailer;
    private AuthService service;

    @BeforeEach
    void setUp() {
        when(crypto.token()).thenReturn(DUMMY_TOKEN);
        when(crypto.encode(DUMMY_TOKEN)).thenReturn(DUMMY_HASH);
        service = new AuthService(repository, crypto, mailer);
        clearInvocations(repository, crypto, mailer);
    }

    private static Account account(String status, String role) {
        return new Account(USER_ID, USERNAME, EMAIL, PASSWORD_HASH, status, role, null, null);
    }

    private static Reset reset(Instant usedAt, Instant revokedAt) {
        return new Reset(RESET_ID, CODE_HASH, usedAt, revokedAt);
    }

    private void arrangeSuccessfulRecovery() {
        when(repository.findByEmail(EMAIL)).thenReturn(account("ACTIVE", "RECEPTIONIST"));
        when(crypto.code()).thenReturn(CODE);
        when(crypto.encode(EMAIL + ":" + CODE)).thenReturn(CODE_HASH);
    }

    private void arrangeReset(Reset reset) {
        when(repository.findByEmail(EMAIL)).thenReturn(account("ACTIVE", "RECEPTIONIST"));
        when(repository.findReset(USER_ID, AuthCrypto.hash(CHALLENGE))).thenReturn(reset);
    }

    static Stream<Arguments> receptionistLogins() {
        return Stream.of(
            Arguments.of("PAM-001", "builanhan", false, -1L),
            Arguments.of("PAM-005", "  builanhan  ", false, -1L),
            Arguments.of("PAM-006", "builanhan", true, 2147483647L),
            Arguments.of("PAM-017", "builanhan", false, -1L)
        );
    }

    @ParameterizedTest(name = "{0} | username=''{1}'' | remember={2}")
    @MethodSource("receptionistLogins")
    void loginReturnsIdentityAndCreatesHashedSession(String testCaseId, String username, boolean remember,
            long expectedSeconds) {
        UUID branchId = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
        String receptionist = "builanhan";
        String passwordHash = useProductionPasswordCheck(RECEPTIONIST_DEMO_PASSWORD);
        when(repository.findByUsername(receptionist)).thenReturn(new Account(USER_ID, receptionist,
            "builanhan@example.invalid", passwordHash, "ACTIVE", "RECEPTIONIST", branchId, "Hoa Bằng"));
        when(crypto.token()).thenReturn(SESSION_TOKEN);

        LoginResult result = service.login(username, RECEPTIONIST_DEMO_PASSWORD, remember);

        assertEquals(USER_ID, result.user().id());
        assertEquals(receptionist, result.user().username());
        assertEquals("RECEPTIONIST", result.user().role());
        assertEquals("/le-tan", result.user().destination());
        assertEquals(SESSION_TOKEN, result.token());
        assertEquals(branchId, result.user().branchId());
        assertEquals(expectedSeconds, result.seconds());
        verify(repository).findByUsername(receptionist);
        verify(repository).recordLogin(eq(USER_ID), any(Instant.class));
        verify(repository).createSession(USER_ID, AuthCrypto.hash(SESSION_TOKEN));
    }

    static Stream<Arguments> reportLoginRoles() {
        return Stream.of(
            Arguments.of("PAM-002", "qlcs.hoabang", "BRANCH_MANAGER", "/quan-ly-chi-nhanh", MANAGEMENT_DEMO_PASSWORD),
            Arguments.of("PAM-003", "qlcc", "HEAD_OFFICE_MANAGER", "/quan-ly-he-thong", MANAGEMENT_DEMO_PASSWORD),
            Arguments.of("PAM-004", "ketoan", "ACCOUNTANT", "/ke-toan", MANAGEMENT_DEMO_PASSWORD),
            Arguments.of("PAM-015", "builanhan.hoabang.letan.catoi.nam2026.taikhoan.kiemtra.gioihan.tendangnhap.hople.genzcinema.2026.01.", "RECEPTIONIST", "/le-tan", RECEPTIONIST_DEMO_PASSWORD)
        );
    }

    @ParameterizedTest(name = "{0} | vai trò {2} | remember=false")
    @MethodSource("reportLoginRoles")
    void loginReturnsTheRoleSpecificDestination(String testCaseId, String username, String role, String path,
            String password) {
        UUID branchId = switch (role) {
            case "BRANCH_MANAGER", "RECEPTIONIST" -> UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
            default -> null;
        };
        String passwordHash = useProductionPasswordCheck(password);
        when(repository.findByUsername(username)).thenReturn(new Account(USER_ID, username, EMAIL,
            passwordHash, "ACTIVE", role, branchId, null));
        when(crypto.token()).thenReturn(SESSION_TOKEN);

        LoginResult result = service.login(username, password, false);

        assertEquals(USER_ID, result.user().id());
        assertEquals(username, result.user().username());
        assertEquals(role, result.user().role());
        assertEquals(path, result.user().destination());
        verify(repository).createSession(USER_ID, AuthCrypto.hash(SESSION_TOKEN));
    }

    private String useProductionPasswordCheck(String fixturePassword) {
        AuthCrypto passwordVerifier = new AuthCrypto();
        String hash = passwordVerifier.encode(fixturePassword);
        when(crypto.matches(anyString(), eq(hash)))
            .thenAnswer(call -> passwordVerifier.matches(call.getArgument(0), hash));
        return hash;
    }

    static Stream<Arguments> reportRequiredLoginFields() {
        return Stream.of(
            Arguments.of("PAM-007", null, MANAGEMENT_DEMO_PASSWORD, "username", "Vui lòng bổ sung tên đăng nhập."),
            Arguments.of("PAM-008", "   ", MANAGEMENT_DEMO_PASSWORD, "username", "Vui lòng bổ sung tên đăng nhập."),
            Arguments.of("PAM-009", "builanhan", null, "password", "Vui lòng bổ sung mật khẩu.")
        );
    }

    @ParameterizedTest(name = "{0} | thiếu {3}")
    @MethodSource("reportRequiredLoginFields")
    void loginRejectsMissingRequiredField(String testCaseId, String username, String password, String field,
            String message) {
        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(username, password, false));

        assertEquals(400, failure.status());
        assertEquals(message, failure.getMessage());
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("PAM-010 | tên đăng nhập không tồn tại")
    void loginRejectsUserAbsentFromRepository() {
        String username = "ut_missing_username";
        when(repository.findByUsername(username)).thenReturn(null);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(username, MANAGEMENT_DEMO_PASSWORD, false));

        assertEquals(401, failure.status());
        assertEquals("Tên đăng nhập hoặc mật khẩu không đúng. Vui lòng kiểm tra và thử lại.", failure.getMessage());
        verify(repository).findByUsername(username);
        verify(repository, never()).createSession(any(), any());
    }

    @Test
    @DisplayName("PAM-011 | mật khẩu sai")
    void loginRejectsInvalidCredentialForExistingAccount() {
        String username = "builanhan";
        String wrongPassword = "Incorrect@1234";
        when(repository.findByUsername(username)).thenReturn(new Account(USER_ID, username, EMAIL,
            PASSWORD_HASH, "ACTIVE", "RECEPTIONIST", null, null));
        when(crypto.matches(wrongPassword, PASSWORD_HASH)).thenReturn(false);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(username, wrongPassword, false));

        assertEquals(401, failure.status());
        assertEquals("Tên đăng nhập hoặc mật khẩu không đúng. Vui lòng kiểm tra và thử lại.", failure.getMessage());
        verify(repository, never()).createSession(any(), any());
    }

    static Stream<Arguments> reportInactiveAccounts() {
        return Stream.of(Arguments.of("PAM-012", "REVOKED"), Arguments.of("PAM-013", "LOCKED"));
    }

    @ParameterizedTest(name = "{0} | trạng thái tài khoản {1}")
    @MethodSource("reportInactiveAccounts")
    void loginRejectsInactiveReceptionistAccounts(String testCaseId, String status) {
        String username = "builanhan";
        UUID branchId = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
        when(repository.findByUsername(username)).thenReturn(new Account(USER_ID, username, EMAIL,
            PASSWORD_HASH, status, "RECEPTIONIST", branchId, "Hoa Bằng"));

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(username, RECEPTIONIST_DEMO_PASSWORD, false));

        assertEquals(403, failure.status());
        assertEquals("Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ Quản lý cấp cao để được hỗ trợ.",
            failure.getMessage());
        verify(repository, never()).createSession(any(), any());
    }

    @Test
    @DisplayName("PAM-014 | quản lý chưa được phân công cơ sở")
    void loginRejectsBranchManagerWithoutEffectiveAssignment() {
        String username = "qlcs.hoabang";
        when(repository.findByUsername(username)).thenReturn(new Account(USER_ID, username, EMAIL,
            PASSWORD_HASH, "ACTIVE", "BRANCH_MANAGER", null, null));

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(username, MANAGEMENT_DEMO_PASSWORD, false));

        assertEquals(403, failure.status());
        verify(repository, never()).createSession(any(), any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n", "\u00a0", "\uFEFF"})
    void loginRejectsMissingUsername(String username) {
        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(username, PASSWORD, false));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, mailer);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t\n", "\u00a0", "\uFEFF"})
    void loginRejectsMissingPassword(String password) {
        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(USERNAME, password, false));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, mailer);
    }

    @Test
    void loginUsesDummyHashAndGenericErrorForUnknownUsername() {
        when(repository.findByUsername(USERNAME)).thenReturn(null);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(USERNAME, PASSWORD, false));

        assertEquals(401, failure.status());
        assertEquals("Tên đăng nhập hoặc mật khẩu không đúng. Vui lòng kiểm tra và thử lại.", failure.getMessage());
        verify(crypto).matches(PASSWORD, DUMMY_HASH);
        verify(repository, never()).recordLogin(any(), any());
        verify(repository, never()).createSession(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"LOCKED", "REVOKED", "INACTIVE"})
    void loginRejectsAccountThatIsNotActive(String status) {
        when(repository.findByUsername(USERNAME)).thenReturn(account(status, "RECEPTIONIST"));

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(USERNAME, PASSWORD, false));

        assertEquals(403, failure.status());
        verify(crypto, never()).matches(PASSWORD, PASSWORD_HASH);
        verify(repository, never()).recordLogin(any(), any());
        verify(repository, never()).createSession(any(), any());
    }

    @Test
    void loginRejectsWrongPasswordWithoutWritingSession() {
        when(repository.findByUsername(USERNAME)).thenReturn(account("ACTIVE", "RECEPTIONIST"));
        when(crypto.matches(PASSWORD, PASSWORD_HASH)).thenReturn(false);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(USERNAME, PASSWORD, false));

        assertEquals(401, failure.status());
        verify(repository, never()).recordLogin(any(), any());
        verify(repository, never()).createSession(any(), any());
    }

    @Test
    void loginRejectsUnsupportedRoleBeforeWritingSession() {
        when(repository.findByUsername(USERNAME)).thenReturn(account("ACTIVE", "UNKNOWN_ROLE"));
        when(crypto.matches(PASSWORD, PASSWORD_HASH)).thenReturn(true);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.login(USERNAME, PASSWORD, false));

        assertEquals(403, failure.status());
        verify(repository, never()).recordLogin(any(), any());
        verify(repository, never()).createSession(any(), any());
    }

    @Test
    void requestCodeNormalizesEmailRevokesOldResetAndSendsRawCode() throws Exception {
        arrangeSuccessfulRecovery();
        when(crypto.token()).thenReturn(CHALLENGE);
        CountDownLatch responsesReceived = new CountDownLatch(1);
        doAnswer(call -> {
            assertTrue(responsesReceived.await(5, TimeUnit.SECONDS), "HTTP response must not wait for SMTP");
            return null;
        }).when(mailer).send(EMAIL, CODE);
        PasswordRecoveryRequests requests = new PasswordRecoveryRequests(service, crypto);
        try {
            var mvc = MockMvcBuilders.standaloneSetup(new AuthController(service, requests, null)).build();
            mvc.perform(post("/api/v1/auth/forgot-password")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"  STAFF@EXAMPLE.COM  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL))
                .andExpect(jsonPath("$.challenge").value(CHALLENGE));

            mvc.perform(post("/api/v1/auth/forgot-password")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"unknown@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("unknown@example.com"))
                .andExpect(jsonPath("$.challenge").value(CHALLENGE));
            responsesReceived.countDown();
            verify(repository, timeout(3000)).findByEmail("unknown@example.com");
        } finally {
            responsesReceived.countDown();
            requests.stop();
        }

        InOrder order = inOrder(repository, mailer);
        order.verify(repository).findByEmail(EMAIL);
        order.verify(repository).revokePendingResets(eq(USER_ID), any(Instant.class));
        order.verify(repository).createReset(eq(USER_ID), eq(AuthCrypto.hash(CHALLENGE)), eq(CODE_HASH), any(Instant.class));
        order.verify(mailer).send(EMAIL, CODE);
        order.verify(repository).findByEmail("unknown@example.com");
        verifyNoMoreInteractions(mailer);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "not-an-email", ".user@example.com", "a..b@example.com"})
    void requestCodeRejectsInvalidEmail(String email) {
        PasswordRecoveryRequests requests = new PasswordRecoveryRequests(service, crypto);
        try {
            AuthFailure failure = assertThrows(AuthFailure.class, () -> requests.requestCode(email));
            assertEquals(400, failure.status());
        } finally {
            requests.stop();
        }
        verifyNoInteractions(repository, mailer);
    }

    @Test
    void sendCodeSkipsUnknownEmailWithoutSendingMail() {
        when(repository.findByEmail(EMAIL)).thenReturn(null);

        service.sendCode(EMAIL, CHALLENGE);

        verify(repository, never()).createReset(any(), any(), any(), any());
        verifyNoInteractions(mailer);
    }

    @ParameterizedTest
    @ValueSource(strings = {"LOCKED", "REVOKED", "INACTIVE"})
    void sendCodeSkipsAccountThatIsNotActive(String status) {
        when(repository.findByEmail(EMAIL)).thenReturn(account(status, "RECEPTIONIST"));

        service.sendCode(EMAIL, CHALLENGE);

        verify(repository, never()).createReset(any(), any(), any(), any());
        verifyNoInteractions(mailer);
    }

    @Test
    void sendCodePropagatesMailFailure() {
        arrangeSuccessfulRecovery();
        doThrow(new RecoveryMailer.MailUnavailable()).when(mailer).send(EMAIL, CODE);

        assertThrows(RecoveryMailer.MailUnavailable.class, () -> service.sendCode(EMAIL, CHALLENGE));

        verify(repository).revokePendingResets(eq(USER_ID), any(Instant.class));
        verify(repository).createReset(eq(USER_ID), eq(AuthCrypto.hash(CHALLENGE)), eq(CODE_HASH), any(Instant.class));
    }

    @Test
    void resetChangesPasswordConsumesResetAndRevokesTokens() {
        arrangeReset(reset(null, null));
        when(crypto.matches(EMAIL + ":" + CODE, CODE_HASH)).thenReturn(true);
        when(crypto.encode(NEW_PASSWORD)).thenReturn(NEW_PASSWORD_HASH);

        service.reset("  STAFF@EXAMPLE.COM  ", CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD);

        ArgumentCaptor<Instant> passwordTime = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> consumedTime = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> revokedTime = ArgumentCaptor.forClass(Instant.class);
        verify(repository).changePassword(eq(USER_ID), eq(NEW_PASSWORD_HASH), passwordTime.capture());
        verify(repository).consumeReset(eq(RESET_ID), consumedTime.capture());
        verify(repository).revokeTokens(eq(USER_ID), revokedTime.capture());
        assertEquals(passwordTime.getValue(), consumedTime.getValue());
        assertEquals(passwordTime.getValue(), revokedTime.getValue());
        verify(crypto).encode(NEW_PASSWORD);
        InOrder order = inOrder(repository);
        order.verify(repository).changePassword(eq(USER_ID), eq(NEW_PASSWORD_HASH), any(Instant.class));
        order.verify(repository).consumeReset(eq(RESET_ID), any(Instant.class));
        order.verify(repository).revokeTokens(eq(USER_ID), any(Instant.class));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "not-an-email", "a..b@example.com"})
    void resetRejectsInvalidEmail(String email) {
        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(email, CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, mailer);
    }

    static Stream<Arguments> invalidPasswordPairs() {
        return Stream.of(
            Arguments.of(null, NEW_PASSWORD),
            Arguments.of("", NEW_PASSWORD),
            Arguments.of("   ", "   "),
            Arguments.of(NEW_PASSWORD, null),
            Arguments.of(NEW_PASSWORD, ""),
            Arguments.of(NEW_PASSWORD, "DifferentPassword123!")
        );
    }

    @ParameterizedTest
    @MethodSource("invalidPasswordPairs")
    void resetRejectsMissingOrMismatchedPassword(String password, String confirmation) {
        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, CODE, password, confirmation));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, mailer);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "12345", "1234567", "１２３４５６", "12345a", " 12345"})
    void resetRejectsInvalidCode(String code) {
        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, code, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, mailer);
    }

    static Stream<String> invalidTokens() {
        return Stream.of(null, "", "short", "A" + "!".repeat(42), "A".repeat(42), "A".repeat(44));
    }

    @ParameterizedTest
    @MethodSource("invalidTokens")
    void resetRejectsInvalidChallenge(String challenge) {
        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, challenge, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, mailer);
    }

    @Test
    void resetHidesWhetherEmailExists() {
        when(repository.findByEmail(EMAIL)).thenReturn(null);

        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        assertEquals("Mã xác minh không đúng. Vui lòng kiểm tra mã được gửi đến email của bạn.", failure.getMessage());
        verify(repository, never()).changePassword(any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"LOCKED", "REVOKED", "INACTIVE"})
    void resetRejectsAccountThatIsNotActive(String status) {
        when(repository.findByEmail(EMAIL)).thenReturn(account(status, "RECEPTIONIST"));

        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(403, failure.status());
        verify(repository, never()).findReset(any(), any());
        verify(repository, never()).changePassword(any(), any(), any());
    }

    @Test
    void resetRejectsUnknownChallenge() {
        arrangeReset(null);

        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        assertEquals("Mã xác minh không đúng. Vui lòng kiểm tra mã được gửi đến email của bạn.", failure.getMessage());
        verify(repository, never()).changePassword(any(), any(), any());
    }

    @Test
    void resetRejectsAlreadyUsedCode() {
        arrangeReset(reset(Instant.parse("2026-10-13T00:00:00Z"), null));

        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        assertEquals("Mã xác minh đã hết hiệu lực. Vui lòng yêu cầu mã mới để tiếp tục.", failure.getMessage());
        verify(crypto, never()).matches(any(), any());
        verify(repository, never()).changePassword(any(), any(), any());
    }

    @Test
    void resetRejectsRevokedCode() {
        arrangeReset(reset(null, Instant.parse("2026-10-13T00:00:00Z")));

        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        assertTrue(failure.getMessage().contains("hết hiệu lực"));
        verify(crypto, never()).matches(any(), any());
        verify(repository, never()).changePassword(any(), any(), any());
    }

    @Test
    void resetRejectsWrongCodeWithoutChangingState() {
        arrangeReset(reset(null, null));
        when(crypto.matches(EMAIL + ":" + CODE, CODE_HASH)).thenReturn(false);

        AuthFailure failure = assertThrows(AuthFailure.class,
            () -> service.reset(EMAIL, CHALLENGE, CODE, NEW_PASSWORD, NEW_PASSWORD));

        assertEquals(400, failure.status());
        assertEquals("Mã xác minh không đúng. Vui lòng kiểm tra mã được gửi đến email của bạn.", failure.getMessage());
        verify(repository, never()).changePassword(any(), any(), any());
        verify(repository, never()).consumeReset(any(), any());
        verify(repository, never()).revokeTokens(any(), any());
    }

    @ParameterizedTest
    @MethodSource("invalidTokens")
    void authenticateRejectsMalformedTokenWithoutRepositoryCall(String token) {
        assertNull(service.authenticate(token));

        verifyNoInteractions(repository, mailer);
    }

    @Test
    void authenticateReturnsIdentityFromHashedToken() {
        Identity identity = new Identity(USER_ID, USERNAME, "RECEPTIONIST", "/le-tan", null, null);
        when(repository.findSession(AuthCrypto.hash(SESSION_TOKEN))).thenReturn(identity);

        assertSame(identity, service.authenticate(SESSION_TOKEN));
        verify(repository).findSession(AuthCrypto.hash(SESSION_TOKEN));
    }

    @Test
    void authenticateReturnsNullWhenSessionDoesNotExist() {
        when(repository.findSession(AuthCrypto.hash(SESSION_TOKEN))).thenReturn(null);

        assertNull(service.authenticate(SESSION_TOKEN));
    }

    @Test
    void logoutIgnoresNullToken() {
        assertDoesNotThrow(() -> service.logout(null));

        verifyNoInteractions(repository, mailer);
    }

    static Stream<String> nonNullLogoutTokens() {
        return Stream.of("S" + "x".repeat(42), "malformed");
    }

    @ParameterizedTest
    @MethodSource("nonNullLogoutTokens")
    void logoutRevokesHashOfEveryNonNullToken(String token) {
        service.logout(token);

        verify(repository).revokeSession(AuthCrypto.hash(token));
    }
}
