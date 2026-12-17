/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 13/10/2026
 * Description: Unit Test Case cho xem danh sách và tạo tài khoản theo UC-04, UC-05 và BR-111 đến BR-114.
 */

package com.gcmb.backend.accounts.service;

import com.gcmb.backend.accounts.dto.AccountDtos.AccountPage;
import com.gcmb.backend.accounts.dto.AccountDtos.AccountView;
import com.gcmb.backend.accounts.dto.AccountDtos.CreateAccount;
import com.gcmb.backend.accounts.dto.AccountDtos.EmployeeOption;
import com.gcmb.backend.accounts.dto.AccountDtos.Option;
import com.gcmb.backend.accounts.dto.AccountDtos.Options;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyBoolean;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {
    @Mock
    private AccountRepository repository;

    @Mock
    private AuthCrypto crypto;

    @Mock
    private BranchAdministrationService branches;

    private AccountService service;
    private UUID employeeId;
    private UUID branchId;
    private UUID roleId;
    private UUID actorId;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        service = new AccountService(repository, crypto, branches);
        employeeId = UUID.randomUUID();
        branchId = UUID.randomUUID();
        roleId = UUID.randomUUID();
        actorId = UUID.randomUUID();
        accountId = UUID.randomUUID();
    }

    @Test
    @DisplayName("UTC-ACC-001 list trims query and delegates all read-only filters")
    void listTrimsQueryAndDelegatesAllFilters() {
        AccountPage expected = new AccountPage(List.of(account("RECEPTIONIST", branchId)), 1, 2, 25);
        when(repository.list("staff", "RECEPTIONIST", branchId, "ACTIVE", 2, 25)).thenReturn(expected);

        AccountPage actual = service.list("  staff  ", "RECEPTIONIST", branchId, "ACTIVE", 2, 25);

        assertSame(expected, actual);
        verify(repository).list("staff", "RECEPTIONIST", branchId, "ACTIVE", 2, 25);
    }

    static Stream<Arguments> invalidListFilters() {
        return Stream.of(
                Arguments.of("negative page", "", -1, 10),
                Arguments.of("zero size", "", 0, 0),
                Arguments.of("size above maximum", "", 0, 101),
                Arguments.of("query above maximum", "q".repeat(201), 0, 10));
    }

    @ParameterizedTest(name = "UTC-ACC-002 rejects {0}")
    @MethodSource("invalidListFilters")
    void listRejectsInvalidFilterOrPagination(String caseName, String query, int page, int size) {
        AuthFailure failure = assertThrows(
                AuthFailure.class,
                () -> service.list(query, "", null, "", page, size));

        assertEquals(400, failure.status(), caseName);
        verifyNoInteractions(repository, crypto);
    }

    @Test
    @DisplayName("UTC-ACC-003 options returns repository projection unchanged")
    void optionsReturnsRepositoryProjectionUnchanged() {
        Options expected = new Options(
                List.of(new EmployeeOption(employeeId, "Nguyen Van A", "NV-001")),
                List.of(new Option("RECEPTIONIST", "Receptionist")),
                List.of(new Option(branchId.toString(), "Ho Tay")));
        when(repository.options()).thenReturn(expected);

        assertSame(expected, service.options());

        verify(repository).options();
        verifyNoInteractions(crypto);
    }

    @Test
    @DisplayName("UTC-ACC-004 create normalizes data, hashes password and persists branch account")
    void createNormalizesDataHashesPasswordAndPersistsBranchAccount() {
        CreateAccount input = new CreateAccount(
                employeeId, "  staff.rec  ", "Aa1!bcde", "  STAFF@Example.com  ",
                "RECEPTIONIST", branchId);
        AccountView expected = account("RECEPTIONIST", branchId);
        arrangeValidEmployeeAndRole("RECEPTIONIST", branchId);
        when(crypto.encode("Aa1!bcde")).thenReturn("encoded-password");
        when(repository.insert(
                input, "staff.rec", "staff@example.com", "encoded-password", roleId, actorId))
                .thenReturn(accountId);
        when(repository.find(accountId)).thenReturn(expected);

        AccountView actual = service.create(input, actorId);

        assertSame(expected, actual);
        verify(repository).insert(
                input, "staff.rec", "staff@example.com", "encoded-password", roleId, actorId);
    }

    @Test
    @DisplayName("UTC-ACC-005 create accepts chain role only without branch scope")
    void createAcceptsChainRoleOnlyWithoutBranchScope() {
        CreateAccount input = accountInput("ACCOUNTANT", null, "Aa1!bcde");
        AccountView expected = account("ACCOUNTANT", null);
        when(repository.lockAvailableEmployee(employeeId)).thenReturn(true);
        when(repository.roleId("ACCOUNTANT")).thenReturn(roleId);
        when(crypto.encode("Aa1!bcde")).thenReturn("encoded-password");
        when(repository.insert(
                input, "staff.rec", "staff@example.com", "encoded-password", roleId, actorId))
                .thenReturn(accountId);
        when(repository.find(accountId)).thenReturn(expected);

        assertSame(expected, service.create(input, actorId));

        verify(repository, never()).activeBranch(any());
    }

    static Stream<String> invalidUsernames() {
        return Stream.of(null, " ", "ab", "bad name", "bad/name", "x".repeat(101));
    }

    @ParameterizedTest(name = "UTC-ACC-006 rejects invalid username [{0}]")
    @MethodSource("invalidUsernames")
    void createRejectsInvalidUsernameBeforeUsingDependencies(String username) {
        CreateAccount input = new CreateAccount(
                employeeId, username, "Aa1!bcde", "staff@example.com", "RECEPTIONIST", branchId);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, crypto);
    }

    @Test
    @DisplayName("UTC-ACC-007 create rejects malformed email according to BR-113")
    void createRejectsMalformedEmailBeforeUsingDependencies() {
        CreateAccount input = new CreateAccount(
                employeeId, "staff.rec", "Aa1!bcde", "staff @example.com", "RECEPTIONIST", branchId);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, crypto);
    }

    static Stream<Arguments> passwordsViolatingBr114() {
        return Stream.of(
                Arguments.of("shorter than 8", "Aa1!bcd"),
                Arguments.of("longer than 64", "Aa1!" + "b".repeat(61)),
                Arguments.of("missing uppercase", "aa1!bcde"),
                Arguments.of("missing special character", "Aa1bcdef"),
                Arguments.of("contains whitespace", "Aa1! bcde"));
    }

    @ParameterizedTest(name = "UTC-ACC-008 rejects BR-114 violation: {0}")
    @MethodSource("passwordsViolatingBr114")
    void createRejectsPasswordThatViolatesBr114(String caseName, String password) {
        CreateAccount input = accountInput("RECEPTIONIST", branchId, password);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId), caseName);

        assertEquals(400, failure.status(), caseName);
        verify(repository, never()).insert(any(), anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("UTC-ACC-009 create rejects missing employee before repository lock")
    void createRejectsMissingEmployee() {
        CreateAccount input = new CreateAccount(
                null, "staff.rec", "Aa1!bcde", "staff@example.com", "RECEPTIONIST", branchId);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(400, failure.status());
        verifyNoInteractions(repository, crypto);
    }

    @Test
    @DisplayName("UTC-ACC-010 create rejects inactive or already-linked employee")
    void createRejectsUnavailableEmployee() {
        CreateAccount input = accountInput("RECEPTIONIST", branchId, "Aa1!bcde");
        when(repository.lockAvailableEmployee(employeeId)).thenReturn(false);

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(409, failure.status());
        verifyNoInteractions(crypto);
        verify(repository, never()).insert(any(), anyString(), anyString(), anyString(), any(), any());
    }

    static Stream<String> invalidRoles() {
        return Stream.of("<null>", "UNKNOWN");
    }

    @ParameterizedTest(name = "UTC-ACC-011 rejects role {0}")
    @MethodSource("invalidRoles")
    void createRejectsMissingOrUnknownRole(String roleCase) {
        String role = "<null>".equals(roleCase) ? null : roleCase;
        CreateAccount input = accountInput(role, branchId, "Aa1!bcde");
        when(repository.lockAvailableEmployee(employeeId)).thenReturn(true);
        if (role != null) {
            when(repository.roleId(role)).thenReturn(null);
        }

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(400, failure.status());
        verifyNoInteractions(crypto);
    }

    static Stream<Arguments> invalidRoleScopes() {
        return Stream.of(
                Arguments.of("chain role with branch", "ACCOUNTANT", UUID.randomUUID(), true),
                Arguments.of("branch role without branch", "RECEPTIONIST", null, true),
                Arguments.of("branch role with inactive branch", "RECEPTIONIST", UUID.randomUUID(), false));
    }

    @ParameterizedTest(name = "UTC-ACC-012 rejects {0}")
    @MethodSource("invalidRoleScopes")
    void createRejectsInvalidRoleScope(String caseName, String role, UUID scope, boolean active) {
        CreateAccount input = accountInput(role, scope, "Aa1!bcde");
        when(repository.lockAvailableEmployee(employeeId)).thenReturn(true);
        when(repository.roleId(role)).thenReturn(roleId);
        if (scope != null && "RECEPTIONIST".equals(role)) {
            when(repository.activeBranch(scope)).thenReturn(active);
        }

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(400, failure.status(), caseName);
        verifyNoInteractions(crypto);
    }

    static Stream<String> duplicateIdentityFields() {
        return Stream.of("username", "email");
    }

    @ParameterizedTest(name = "UTC-ACC-013 rejects duplicate {0} according to BR-112/BR-113")
    @MethodSource("duplicateIdentityFields")
    void createRejectsDuplicateUsernameOrEmail(String duplicateField) {
        CreateAccount input = accountInput("RECEPTIONIST", branchId, "Aa1!bcde");
        arrangeValidEmployeeAndRole("RECEPTIONIST", branchId);
        if ("username".equals(duplicateField)) {
            when(repository.exists("username", "staff.rec")).thenReturn(true);
        } else {
            when(repository.exists("username", "staff.rec")).thenReturn(false);
            when(repository.emailReserved("staff@example.com", employeeId, null)).thenReturn(true);
        }

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(409, failure.status());
        verifyNoInteractions(crypto);
        verify(repository, never()).insert(any(), anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    @DisplayName("UTC-ACC-014 create translates concurrent unique-key conflict to business conflict")
    void createTranslatesConcurrentDuplicateToConflict() {
        CreateAccount input = accountInput("RECEPTIONIST", branchId, "Aa1!bcde");
        arrangeValidEmployeeAndRole("RECEPTIONIST", branchId);
        when(crypto.encode("Aa1!bcde")).thenReturn("encoded-password");
        when(repository.insert(
                input, "staff.rec", "staff@example.com", "encoded-password", roleId, actorId))
                .thenThrow(new DuplicateKeyException("concurrent duplicate"));

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(409, failure.status());
        verify(repository, never()).find(any());
    }

    static Stream<Arguments> reportValidUsernames() {
        return Stream.of(
            Arguments.of("UAM-011", "NV-HB-011", "40569850-d500-369b-ab4e-323d34247d59", "han", "Han@123456",
                "builanhan.tc011@genzcinema.vn"),
            Arguments.of("UAM-012", "NV-HB-012", "3e66fa84-846f-3bcd-8459-fd7b0f2849b5", "builanhan.hoabang.letan.catoi.nam2026.taikhoan.kiemtra.gioihan.tendangnhap.hople.genzcinema.2026.01.", "Han@123456",
                "builanhan.tc012@genzcinema.vn"),
            Arguments.of("UAM-014", "NV-HB-014", "2fa4f44d-b93d-330e-8cb6-97710180a162", "builanhan_01.A-b", "Han@123456",
                "builanhan.tc014@genzcinema.vn")
        );
    }

    @ParameterizedTest(name = "{0} | tên đăng nhập hợp lệ")
    @MethodSource("reportValidUsernames")
    void createsAccountWithReportUsername(String testCaseId, String employeeCode, String employeeKey,
            String username, String password, String email) {
        actorId = UUID.fromString("47570000-0000-4000-8000-000000000001");
        employeeId = UUID.fromString(employeeKey);
        branchId = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
        CreateAccount input = new CreateAccount(employeeId, username, password, email, "RECEPTIONIST", branchId);
        AccountView expected = new AccountView(accountId, "Nguyễn Lan Hân", employeeCode, username, email,
            "RECEPTIONIST", branchId, "Hoa Bằng", "ACTIVE");
        arrangeValidEmployeeAndRole("RECEPTIONIST", branchId);
        when(crypto.encode(password)).thenReturn("encoded-test-password");
        when(repository.insert(input, username, email, "encoded-test-password", roleId, actorId))
            .thenReturn(accountId);
        when(repository.find(accountId)).thenReturn(expected);

        AccountView actual = service.create(input, actorId);

        assertEquals(expected, actual);
        verify(repository).lockAvailableEmployee(employeeId);
        verify(repository).activeBranch(branchId);
        verify(repository).insert(input, username, email, "encoded-test-password", roleId, actorId);
    }

    static Stream<Arguments> reportInvalidUsernames() {
        return Stream.of(
            Arguments.of("UAM-008", "411329ee-2253-3a90-8d40-526869951e5a", null, "Han@123456",
                "builanhan.tc008@genzcinema.vn", true),
            Arguments.of("UAM-009", "6690554f-b956-3931-9032-d967e75e6da9", "   ", "Han@123456",
                "builanhan.tc009@genzcinema.vn", true),
            Arguments.of("UAM-010", "c65add87-184b-36d3-9495-c2e824645b8f", "ab", "Han@123456",
                "builanhan.tc010@genzcinema.vn", false),
            Arguments.of("UAM-013", "88a74a52-167c-373f-8818-6b7a3ccbb6c9", "builanhan.hoabang.letan.catoi.nam2026.taikhoan.kiemtra.gioihan.tendangnhap.hople.genzcinema.2026.01.x", "Han@123456",
                "builanhan.tc013@genzcinema.vn", false),
            Arguments.of("UAM-015", "9555bf33-cccd-35cd-977a-196abd449b15", "bui lanhan", "Han@123456",
                "builanhan.tc015@genzcinema.vn", false),
            Arguments.of("UAM-016", "1ef10fec-fa32-3f63-83da-2a9a36c46b5b", "bùi.lanhan", "Han@123456",
                "builanhan.tc016@genzcinema.vn", false)
        );
    }

    @ParameterizedTest(name = "{0} | tên đăng nhập không hợp lệ")
    @MethodSource("reportInvalidUsernames")
    void rejectsAccountWithReportUsername(String testCaseId, String employeeKey, String username, String password,
            String email, boolean missing) {
        actorId = UUID.fromString("47570000-0000-4000-8000-000000000001");
        CreateAccount input = new CreateAccount(UUID.fromString(employeeKey), username, password, email,
            "RECEPTIONIST", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"));
        String message = missing ? "Vui lòng bổ sung tên đăng nhập."
            : "Tên đăng nhập phải có từ 3 đến 100 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu chấm (.), "
                + "dấu gạch dưới (_) hoặc dấu gạch nối (-).";

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, actorId));

        assertEquals(400, failure.status());
        assertEquals(message, failure.getMessage());
        verify(repository, never()).insert(any(), anyString(), anyString(), anyString(), any(), any());
    }

    private void arrangeValidEmployeeAndRole(String role, UUID scope) {
        when(repository.lockAvailableEmployee(employeeId)).thenReturn(true);
        when(repository.roleId(role)).thenReturn(roleId);
        if (!List.of("HEAD_OFFICE_MANAGER", "ACCOUNTANT").contains(role)) {
            when(repository.activeBranch(scope)).thenReturn(true);
        }
    }

    private CreateAccount accountInput(String role, UUID scope, String password) {
        return new CreateAccount(
                employeeId, "staff.rec", password, "staff@example.com", role, scope);
    }

    private AccountView account(String role, UUID scope) {
        return new AccountView(
                accountId,
                "Nguyen Van A",
                "NV-001",
                "staff.rec",
                "staff@example.com",
                role,
                scope,
                scope == null ? "Toan chuoi" : "Ho Tay",
                "ACTIVE");
    }
}
