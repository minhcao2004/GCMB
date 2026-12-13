/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 12/10/2026
 * Description: Kiểm tra dữ liệu tạo tài khoản, hồ sơ nhân viên, vai trò, cơ sở và thông tin trùng; băm mật khẩu và lưu trong giao dịch.
 */

package com.gcmb.backend.accounts.service;

import com.gcmb.backend.accounts.dto.AccountDtos.*;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.auth.service.AuthValidation;
import com.gcmb.backend.auth.dto.Identity;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final AuthCrypto authCrypto;
    private final BranchAdministrationService branchAdministrationService;

    public AccountService(
        AccountRepository accountRepository,
        AuthCrypto authCrypto,
        BranchAdministrationService branchAdministrationService
    ) {
        this.accountRepository = accountRepository;
        this.authCrypto = authCrypto;
        this.branchAdministrationService = branchAdministrationService;
    }

    @Transactional(readOnly = true)
    public AccountPage list(String q, String role, UUID branch, String status, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || q.length() > 200) {
            throw new AuthFailure(400, "form", "Bộ lọc hoặc phân trang không hợp lệ");
        }
        return accountRepository.list(q.trim(), role, branch, status, page, size);
    }

    @Transactional(readOnly = true)
    public Options options() {
        return accountRepository.options();
    }

    public UUID managerScope(Identity actor, boolean writing) {
        if (
            actor == null ||
            !"BRANCH_MANAGER".equals(actor.role()) ||
            actor.branchId() == null ||
            !accountRepository.manages(actor.id(), actor.branchId(), writing)
        ) throw new AuthFailure(
            403,
            "form",
            "Bạn không có quyền " + (writing ? "tạo" : "xem") + " đối với tài khoản."
        ); // MSG24
        return actor.branchId();
    }

    @Transactional(readOnly = true)
    // Danh sách tài khoản áp dụng bộ lọc và giới hạn kết quả theo phạm vi của người quản lý.
    public AccountPage list(
        String q,
        String role,
        UUID branch,
        String status,
        int page,
        int size,
        Identity actor
    ) {
        if (actor != null && "HEAD_OFFICE_MANAGER".equals(actor.role())) return list(
            q,
            role,
            branch,
            status,
            page,
            size
        );
        UUID scope = managerScope(actor, false);
        if (branch != null && !scope.equals(branch)) throw new AuthFailure(
            403,
            "form",
            "Bạn không có quyền xem đối với tài khoản."
        );
        if (!role.isEmpty() && !"RECEPTIONIST".equals(role)) return new AccountPage(
            List.of(),
            0,
            page,
            size
        );
        return list(q, "RECEPTIONIST", scope, status, page, size);
    }

    @Transactional(readOnly = true)
    public Options options(Identity actor) {
        return "HEAD_OFFICE_MANAGER".equals(actor.role())
            ? options()
            : accountRepository.branchOptions(managerScope(actor, false));
    }

    @Transactional
    // Tạo tài khoản kiểm tra vai trò và cơ sở mà người thao tác được phép cấp.
    // Tạo tài khoản kiểm tra quyền theo cơ sở. Quản lý cơ sở chỉ cấp tài khoản lễ tân trong phạm vi của mình.
    public AccountView create(CreateAccount input, Identity actor) {
        if (actor == null) throw new AuthFailure(403, "form", "Bạn không có quyền tạo đối với tài khoản.");
        if (!"HEAD_OFFICE_MANAGER".equals(actor.role())) {
            UUID scope = managerScope(actor, true);
            if (
                input == null ||
                !"RECEPTIONIST".equals(input.role()) ||
                !scope.equals(input.branchId()) ||
                !accountRepository.employeeInBranch(input.employeeId(), scope)
            ) throw new AuthFailure(
                403,
                "form",
                "Bạn không có quyền tạo đối với tài khoản."
            );
        }
        return create(input, actor.id());
    }

    // BR-111/112/113/114/129/132/133/134/164; MSG34–40.
    @Transactional
    public AccountView create(CreateAccount input, UUID actor) {
        if (input == null) throw new AuthFailure(400, "form", "Vui lòng bổ sung thông tin tài khoản.");
        String username = AuthValidation.required(
            input.username(),
            "username",
            "tên đăng nhập",
            Integer.MAX_VALUE,
            true
        );
        if (!username.matches("[A-Za-z0-9._-]{3,100}")) {
            throw new AuthFailure(
                400,
                "username",
                "Tên đăng nhập phải có từ 3 đến 100 ký tự và chỉ được dùng chữ cái không dấu, chữ số, dấu chấm (.), dấu gạch dưới (_) hoặc dấu gạch nối (-)."
            );
        }
        String email = AuthValidation.email(input.email());
        // BR-114; dùng cùng chính sách với đổi và đặt lại mật khẩu.
        AuthValidation.passwordStrength(input.password());
        if (input.employeeId() == null) {
            throw new AuthFailure(400, "employeeId", "Vui lòng bổ sung hồ sơ nhân viên.");
        }
        if ("HEAD_OFFICE_MANAGER".equals(input.role()) && !accountRepository.headOfficeAvailable(input.role(), null)) throw new AuthFailure(
            409, "role", "Hệ thống đã có tài khoản Quản lý cấp cao. Không thể tạo thêm."
        );
        if (!accountRepository.lockAvailableEmployee(input.employeeId())) {
            throw new AuthFailure(
                409,
                "employeeId",
                "Chỉ có thể tạo tài khoản cho nhân viên đang hoạt động và chưa có tài khoản. Vui lòng chọn nhân viên khác."
            );
        }
        String requestedRole = AuthValidation.required(input.role(), "role", "Vai trò", 100, false);
        UUID role = accountRepository.roleId(requestedRole);
        if (role == null) {
            throw new AuthFailure(400, "role", "Vui lòng chọn vai trò hợp lệ");
        }
        boolean chain = List.of("HEAD_OFFICE_MANAGER", "ACCOUNTANT").contains(input.role());
        if (chain && input.branchId() != null) {
            throw new AuthFailure(400, "branchId", "Vai trò này có phạm vi toàn chuỗi");
        }
        if (!chain && input.branchId() == null) throw new AuthFailure(400, "branchId", "Vui lòng bổ sung Cơ sở.");
        if (!chain && !accountRepository.activeBranch(input.branchId())) throw new AuthFailure(
            400, "branchId", "Cơ sở " + accountRepository.branchName(input.branchId()) +
                " hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công."
        );
        for (String field : List.of("username", "email")) {
            if (
                field.equals("email")
                    ? accountRepository.emailReserved(email, input.employeeId(), null)
                    : accountRepository.exists(field, username)
            ) {
                throw new AuthFailure(
                    409,
                    field,
                    field.equals("username")
                        ? "Tên đăng nhập này đã được sử dụng. Vui lòng chọn tên khác."
                        : "Email này đã được sử dụng cho tài khoản khác. Vui lòng nhập email khác."
                );
            }
        }
        try {
            UUID id = accountRepository.insert(
                input,
                username,
                email,
                authCrypto.encode(input.password()),
                role,
                actor
            );
            if ("BRANCH_MANAGER".equals(input.role())) branchAdministrationService.syncAccountManager(id, actor);
            return accountRepository.find(id);
        } catch (DuplicateKeyException ex) {
            throw new AuthFailure(
                409,
                "form",
                "Tên đăng nhập hoặc email vừa được sử dụng. Vui lòng kiểm tra lại"
            );
        }
    }

}
