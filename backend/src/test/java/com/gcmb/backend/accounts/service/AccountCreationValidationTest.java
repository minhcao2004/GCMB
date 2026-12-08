/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra dữ liệu tạo tài khoản từ Report 5.1.
 */
package com.gcmb.backend.accounts.service;

import com.gcmb.backend.accounts.dto.AccountDtos.CreateAccount;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountCreationValidationTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR = UUID.fromString("47570000-0000-4000-8000-000000000005");

    static Stream<Arguments> reportAccountInputs() {
        return Stream.of(
            Arguments.of("UAM-019", new CreateAccount(UUID.fromString("4be3fdeb-d26b-3340-9b2f-59d41d4caccd"), "lanhan.hoabang.19", "Manual@1234", null, "RECEPTIONIST", BRANCH), "Vui lòng bổ sung email."),
            Arguments.of("UAM-020", new CreateAccount(UUID.fromString("0d8f9bea-1d7e-3d72-b336-61c19dcad0fc"), "lanhan.hoabang.20", "Manual@1234", "   ", "RECEPTIONIST", BRANCH), "Vui lòng bổ sung email."),
            Arguments.of("UAM-021", new CreateAccount(UUID.fromString("3064e8ff-d137-32b4-8fd7-d62749b34b2b"), "lanhan.hoabang.21", "Manual@1234", "tester.example.invalid", "RECEPTIONIST", BRANCH), "Nhập địa chỉ email theo dạng ten@tenmien.com."),
            Arguments.of("UAM-022", new CreateAccount(UUID.fromString("9e92dc93-e3dd-3190-a5ba-69a5310228df"), "lanhan.hoabang.22", "Manual@1234", "a..b@example.invalid", "RECEPTIONIST", BRANCH), "Nhập địa chỉ email theo dạng ten@tenmien.com."),
            Arguments.of("UAM-024", new CreateAccount(UUID.fromString("592d1891-0cfc-3e0a-8a0c-0bfc42e5f43d"), "lanhan.hoabang.24", "Manual@1234", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa@example.invalid", "RECEPTIONIST", BRANCH), "Nhập địa chỉ email theo dạng ten@tenmien.com."),
            Arguments.of("UAM-026", new CreateAccount(UUID.fromString("fa5ebc0b-bbec-3f36-8641-c149950a982e"), "lanhan.hoabang.26", "Manual@1234", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa@bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.ccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc.dddddddddddddddddddddddddddddddddddddddddddddddddddddddddddddd", "RECEPTIONIST", BRANCH), "email chỉ được chứa tối đa 254 ký tự."),
            Arguments.of("UAM-029", new CreateAccount(UUID.fromString("4c503e96-022f-3545-bc4e-fa312e304f25"), "lanhan.hoabang.29", null, "lanhan.hoabang.29@example.com", "RECEPTIONIST", BRANCH), "Vui lòng bổ sung mật khẩu mới."),
            Arguments.of("UAM-030", new CreateAccount(UUID.fromString("d37e6971-2e0d-3ac3-80f4-3dad10bd41e4"), "lanhan.hoabang.30", "   ", "lanhan.hoabang.30@example.com", "RECEPTIONIST", BRANCH), "Vui lòng bổ sung mật khẩu mới."),
            Arguments.of("UAM-031", new CreateAccount(UUID.fromString("c85fd7cf-2fde-3306-a37c-48737f3f8129"), "lanhan.hoabang.31", "Aa1!abc", "lanhan.hoabang.31@example.com", "RECEPTIONIST", BRANCH), "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("UAM-034", new CreateAccount(UUID.fromString("48259a80-d954-3156-b4f9-ee4fe9e8e52d"), "lanhan.hoabang.34", "Aa1!aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "lanhan.hoabang.34@example.com", "RECEPTIONIST", BRANCH), "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("UAM-035", new CreateAccount(UUID.fromString("fdd8d1d6-8d9c-3fa5-9053-fd7173e5a51a"), "lanhan.hoabang.35", "abcdef1!", "lanhan.hoabang.35@example.com", "RECEPTIONIST", BRANCH), "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("UAM-036", new CreateAccount(UUID.fromString("69b71131-84ab-30ce-bbb9-c6035e723e6d"), "lanhan.hoabang.36", "ABCDEF1!", "lanhan.hoabang.36@example.com", "RECEPTIONIST", BRANCH), "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("UAM-037", new CreateAccount(UUID.fromString("dbf089d5-e6c9-3a09-84d6-56ae68e64b1c"), "lanhan.hoabang.37", "Abcdefg!", "lanhan.hoabang.37@example.com", "RECEPTIONIST", BRANCH), "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("UAM-038", new CreateAccount(UUID.fromString("b5f513e1-3797-3415-a369-11b0eeac1266"), "lanhan.hoabang.38", "Abcdef12", "lanhan.hoabang.38@example.com", "RECEPTIONIST", BRANCH), "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("UAM-039", new CreateAccount(UUID.fromString("68b52cd6-fb85-399c-936c-52918ade8098"), "lanhan.hoabang.39", "Abc 123!", "lanhan.hoabang.39@example.com", "RECEPTIONIST", BRANCH), "Mật khẩu phải có từ 8 đến 64 ký tự, gồm ít nhất một chữ hoa, một chữ thường, một chữ số và một ký tự đặc biệt; không được chứa khoảng trắng."),
            Arguments.of("UAM-040", new CreateAccount(null, "lanhan.hoabang.40", "Manual@1234", "lanhan.hoabang.40@example.com", "RECEPTIONIST", BRANCH), "Vui lòng bổ sung hồ sơ nhân viên."),
            Arguments.of("UAM-041", new CreateAccount(UUID.fromString("d6ba2a00-c54f-3922-be2a-0ebefc8a0a6f"), "lanhan.hoabang.41", "Manual@1234", "lanhan.hoabang.41@example.com", "RECEPTIONIST", BRANCH), "Chỉ có thể tạo tài khoản cho nhân viên đang hoạt động và chưa có tài khoản. Vui lòng chọn nhân viên khác."),
            Arguments.of("UAM-042", new CreateAccount(UUID.fromString("e86e7b56-0714-0479-0a0e-90298ce6096d"), "lanhan.hoabang.42", "Manual@1234", "lanhan.hoabang.42@example.com", "RECEPTIONIST", BRANCH), "Chỉ có thể tạo tài khoản cho nhân viên đang hoạt động và chưa có tài khoản. Vui lòng chọn nhân viên khác."),
            Arguments.of("UAM-043", new CreateAccount(UUID.fromString("0bf43333-1b40-3cc7-bc87-4e13470bb5dc"), "lanhan.hoabang.43", "Manual@1234", "lanhan.hoabang.43@example.com", null, BRANCH), "Vui lòng bổ sung Vai trò."),
            Arguments.of("UAM-044", new CreateAccount(UUID.fromString("837c0bb3-9cdf-3f9a-9797-ce94be271661"), "lanhan.hoabang.44", "Manual@1234", "lanhan.hoabang.44@example.com", "UNKNOWN_ROLE", BRANCH), "Vui lòng chọn vai trò hợp lệ"),
            Arguments.of("UAM-045", new CreateAccount(UUID.fromString("e0ad4b09-4512-39f3-87f6-c72179c1ac19"), "lanhan.hoabang.45", "Manual@1234", "lanhan.hoabang.45@example.com", "RECEPTIONIST", null), "Vui lòng bổ sung Cơ sở."),
            Arguments.of("UAM-046", new CreateAccount(UUID.fromString("469fbeda-9960-3f92-8ef3-318046777d0f"), "lanhan.hoabang.46", "Manual@1234", "lanhan.hoabang.46@example.com", "RECEPTIONIST", BRANCH), "Cơ sở GenZ Cinema Hoa Bằng hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công.")
        );
    }

    @ParameterizedTest(name="{0} | dữ liệu tài khoản không hợp lệ")
    @MethodSource("reportAccountInputs")
    void rejectsInvalidAccountInput(String id, CreateAccount input, String message) {
        AccountRepository repository = mock(AccountRepository.class);
        AuthCrypto crypto = mock(AuthCrypto.class);
        BranchAdministrationService branches = mock(BranchAdministrationService.class);
        AccountService service = new AccountService(repository, crypto, branches);
        when(repository.lockAvailableEmployee(input.employeeId()))
            .thenReturn(!Set.of("UAM-041", "UAM-042").contains(id));
        when(repository.roleId(input.role())).thenReturn(id.equals("UAM-044") ? null : ACTOR);
        when(repository.activeBranch(BRANCH)).thenReturn(!id.equals("UAM-046"));
        when(repository.branchName(BRANCH)).thenReturn("GenZ Cinema Hoa Bằng");

        AuthFailure failure = assertThrows(AuthFailure.class, () -> service.create(input, ACTOR), id);

        assertEquals(message, failure.getMessage(), id);
        verify(repository, never()).insert(any(), anyString(), anyString(), anyString(), any(), any());
        verifyNoInteractions(crypto, branches);
    }
}
