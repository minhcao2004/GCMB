/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 12/10/2026
 * Description: Kiểm tra và thực hiện đổi vai trò, phạm vi cơ sở hoặc thu hồi truy cập.
 */
package com.gcmb.backend.accounts.service;

import com.gcmb.backend.accounts.dto.AccountAccessDtos.*;
import com.gcmb.backend.accounts.dto.AccountDtos.AccountView;
import com.gcmb.backend.accounts.repository.AccountAccessRepository;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.service.AuthValidation;
import com.gcmb.backend.auth.dto.Identity;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountAccessService {

    private final AccountRepository accountRepository;
    private final AccountAccessRepository accountAccessRepository;
    private final BranchAdministrationService branchAdministrationService;

    public AccountAccessService(
        AccountRepository accountRepository,
        AccountAccessRepository accountAccessRepository,
        BranchAdministrationService branchAdministrationService
    ) {
        this.accountRepository = accountRepository;
        this.accountAccessRepository = accountAccessRepository;
        this.branchAdministrationService = branchAdministrationService;
    }

    private AccountView editable(UUID id, UUID actor, String action) {
        if (id.equals(actor)) {
            throw new AuthFailure(
                400,
                "form",
                "Không thể thay đổi quyền hoặc thu hồi chính tài khoản đang đăng nhập"
            );
        }
        if (!accountAccessRepository.lockManagement(actor)) {
            throw new AuthFailure(403, "form", "Bạn không có quyền " + action + " đối với tài khoản.");
        }
        if (!accountAccessRepository.lockAccount(id)) {
            throw new AuthFailure(404, "form", "Tài khoản không tồn tại");
        }
        AccountView account = accountRepository.find(id);
        if ("REVOKED".equals(account.status())) {
            throw new AuthFailure(409, "form", "Tài khoản đã bị thu hồi truy cập");
        }
        return account;
    }

    @Transactional
    // Phân quyền tài khoản lưu vai trò và phạm vi cơ sở mới, rồi thu hồi phiên đang dùng quyền cũ.
    // Đổi vai trò cập nhật cùng phạm vi truy cập để quyền và các cơ sở phụ trách khớp với nhau.
    // [Gán vai trò tài khoản] Kiểm tra tài khoản đích, cập nhật vai trò và đồng bộ phân công theo phạm vi mới.
    public AccountView setRole(UUID id, SetRole input, UUID actor) {
        // Đổi vai trò quản lý và phạm vi cơ sở đi qua cùng luồng phân công với màn Quản lý cơ sở.
        AccountView before = editable(id, actor, "phân quyền");
        UUID roleId = input.role() == null ? null : accountRepository.roleId(input.role());
        if (roleId == null) {
            throw new AuthFailure(400, "role", "Vui lòng chọn vai trò hợp lệ");
        }
        if ("HEAD_OFFICE_MANAGER".equals(input.role()) && !accountRepository.headOfficeAvailable(input.role(), id)) throw new AuthFailure(
            409, "role", "Hệ thống đã có tài khoản Quản lý cấp cao. Không thể phân thêm vai trò này."
        );
        boolean chain = List.of("HEAD_OFFICE_MANAGER", "ACCOUNTANT").contains(input.role());
        if (input.branchIds() != null && !"BRANCH_MANAGER".equals(input.role())) {
            throw new AuthFailure(400, "branchIds", "Chỉ quản lý cơ sở được phân công nhiều cơ sở");
        }
        List<UUID> managed = input.branchIds();
        if (
            managed != null &&
            (managed.isEmpty() ||
                managed.stream().anyMatch(Objects::isNull) ||
                managed.stream().distinct().count() != managed.size())
        ) {
            throw new AuthFailure(400, "branchIds", "Chọn ít nhất một cơ sở, không chọn trùng");
        }
        UUID primaryBranch = managed == null ? input.branchId() : managed.get(0);
        if (chain && input.branchId() != null) {
            throw new AuthFailure(400, "branchId", "Vai trò này có phạm vi toàn chuỗi");
        }
        if (!chain && primaryBranch == null) throw new AuthFailure(400, "branchId", "Vui lòng bổ sung Cơ sở.");
        if (!chain && !accountRepository.activeBranch(primaryBranch)) throw new AuthFailure(
            400, "branchId", "Cơ sở " + accountRepository.branchName(primaryBranch) +
                " hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công."
        );
        if (managed != null) for (UUID branch : managed) {
            if (!accountRepository.activeBranch(branch)) throw new AuthFailure(
                400,
                "branchIds",
                "Cơ sở " + accountRepository.branchName(branch) +
                    " hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công."
            );
        }
        if (
            !"BRANCH_MANAGER".equals(input.role()) &&
            before.role().equals(input.role()) &&
            Objects.equals(before.branchId(), input.branchId())
        ) {
            return before;
        }
        accountAccessRepository.setRole(id, roleId, primaryBranch);
        if (managed == null) branchAdministrationService.syncAccountManager(id, actor);
        else branchAdministrationService.replaceAccountManagers(id, managed, actor);
        // Buộc đăng nhập lại để phiên cũ không tiếp tục sử dụng phạm vi quyền trước đó.
        accountAccessRepository.revokeTokens(id);
        AccountView after = accountRepository.find(id);
        accountAccessRepository.audit(actor, "SET_ACCOUNT_ROLE", before, after, null);
        return after;
    }

    @Transactional
    public AccountView deactivate(UUID id, Deactivate input, UUID actor) {
        String reason = AuthValidation.required(
            input.reason(),
            "reason",
            "lý do thu hồi",
            1000,
            true
        );
        AccountView before = editable(id, actor, "đổi trạng thái");
        accountAccessRepository.deactivate(id);
        branchAdministrationService.syncAccountManager(id, actor);
        accountAccessRepository.revokeTokens(id);
        AccountView after = accountRepository.find(id);
        accountAccessRepository.audit(actor, "DEACTIVATE_USER_ACCOUNT", before, after, reason);
        return after;
    }

    // UC-07, BR-131, BR-177, BR-183: đổi trạng thái trong đúng phạm vi, giữ hồ sơ và audit.
    @Transactional
    // Ngừng hoặc kích hoạt tài khoản theo quyền của người thao tác để giữ hồ sơ và lịch sử truy cập.
    // [Đổi trạng thái tài khoản] Dùng cờ activate để chọn khóa hay mở tài khoản sau khi kiểm tra quyền thao tác.
    public AccountView changeStatus(UUID id, Deactivate input, Identity actor, boolean activate) {
        if (id.equals(actor.id())) throw new AuthFailure(
            400,
            "form",
            "Không thể thay đổi trạng thái chính tài khoản đang đăng nhập."
        );
        if ("HEAD_OFFICE_MANAGER".equals(actor.role())) {
            if (!accountAccessRepository.lockManagement(actor.id())) throw new AuthFailure(
                403,
                "form",
                "Bạn không có quyền đổi trạng thái đối với tài khoản."
            );
        } else if (
            !"BRANCH_MANAGER".equals(actor.role()) ||
            actor.branchId() == null ||
            !accountRepository.manages(actor.id(), actor.branchId(), true)
        ) {
            throw new AuthFailure(
                403,
                "form",
                "Bạn không có quyền đổi trạng thái đối với tài khoản."
            );
        }
        if (!accountAccessRepository.lockAccount(id)) throw new AuthFailure(404, "form", "Tài khoản không tồn tại.");
        AccountView before = accountRepository.find(id);
        if (
            "BRANCH_MANAGER".equals(actor.role()) &&
            (!"RECEPTIONIST".equals(before.role()) || !actor.branchId().equals(before.branchId()))
        ) throw new AuthFailure(
            403,
            "form",
            "Bạn không có quyền đổi trạng thái đối với tài khoản."
        );
        if (
            (activate && "ACTIVE".equals(before.status())) ||
            (!activate && "REVOKED".equals(before.status()))
        ) return before; // BR-164
        String reason = activate
            ? null
            : AuthValidation.required(
                  input == null ? null : input.reason(),
                  "reason",
                  "lý do vô hiệu hóa",
                  1000,
                  true
              );
        if (activate) {
            if ("HEAD_OFFICE_MANAGER".equals(before.role()) && !accountRepository.headOfficeAvailable(before.role(), id)) throw new AuthFailure(
                409, "form", "Hệ thống đã có tài khoản Quản lý cấp cao. Không thể kích hoạt thêm."
            );
            if (!accountRepository.canReactivate(id)) throw new AuthFailure(
                409,
                "form",
                "Chỉ có thể kích hoạt tài khoản của nhân viên đang hoạt động."
            );
            if (
                List.of("RECEPTIONIST", "BRANCH_MANAGER").contains(before.role()) &&
                !accountRepository.activeBranch(before.branchId())
            ) throw new AuthFailure(
                409,
                "branchId",
                "Cơ sở hiện không hoạt động. Vui lòng kiểm tra phân công trước khi kích hoạt."
            );
            accountAccessRepository.reactivate(id);
            if ("BRANCH_MANAGER".equals(before.role())) branchAdministrationService.syncAccountManager(id, actor.id());
        } else accountAccessRepository.deactivate(id);
        // Giữ phân công khi tạm vô hiệu hóa để có thể mở lại; auth luôn kiểm tra trạng thái tài khoản.
        accountAccessRepository.revokeTokens(id);
        AccountView after = accountRepository.find(id);
        accountAccessRepository.audit(
            actor.id(),
            activate ? "REACTIVATE_USER_ACCOUNT" : "DEACTIVATE_USER_ACCOUNT",
            before,
            after,
            reason
        );
        return after;
    }

    @Transactional(readOnly = true)
    // Xem quyền của vai trò lấy danh sách quyền áp dụng cho vai trò đã chọn.
    public List<PermissionView> permissions(String role) {
        if (accountRepository.roleId(role) == null) {
            throw new AuthFailure(400, "role", "Vai trò không hợp lệ");
        }
        return accountAccessRepository.permissions(role);
    }
}
