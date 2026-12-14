/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 12/10/2026
 * Description: Kiểm tra dữ liệu cá nhân và xác nhận mật khẩu khi đổi email khôi phục.
 */
package com.gcmb.backend.accounts.service;

import com.gcmb.backend.accounts.dto.AccountProfileDtos.*;
import com.gcmb.backend.accounts.repository.AccountProfileRepository;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.auth.service.AuthValidation;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountProfileService {

    private final AccountProfileRepository accountProfileRepository;
    private final AuthCrypto authCrypto;

    public AccountProfileService(AccountProfileRepository accountProfileRepository, AuthCrypto authCrypto) {
        this.accountProfileRepository = accountProfileRepository;
        this.authCrypto = authCrypto;
    }

    @Transactional(readOnly = true)
    // Thông tin tài khoản tải hồ sơ của người đang đăng nhập và kiểm tra tài khoản còn hoạt động.
    public Profile view(UUID actor) {
        try {
            Profile profile = accountProfileRepository.find(actor);
            if (!"ACTIVE".equals(profile.account().status())) {
                throw new AuthFailure(403, "form", "Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ Quản lý cấp cao để được hỗ trợ.");
            }
            return profile;
        } catch (EmptyResultDataAccessException exception) {
            throw new AuthFailure(404, "form", "Tài khoản không tồn tại");
        }
    }

    // BR-111/113/119/134; dữ liệu cá nhân không đổi phạm vi truy cập.
    @Transactional
    // [Cập nhật thông tin tài khoản] Khóa tài khoản đang sửa và xác minh dữ liệu theo hồ sơ hiện tại.
    public Profile update(UUID actor, UpdateProfile input) {
        String email = AuthValidation.email(input.email());
        boolean bankProvided = input.bankName() != null || input.bankAccount() != null || input.bankHolder() != null;
        if (bankProvided) accountProfileRepository.lockPayroll();
        String hash = accountProfileRepository.lockActiveAccount(actor);
        if (hash == null) {
            throw new AuthFailure(403, "form", "Tài khoản không còn hoạt động");
        }
        Profile before = accountProfileRepository.find(actor);
        String bankName = before.bankName();
        String bankAccount = before.bankAccount();
        String bankHolder = before.bankHolder();
        if (bankProvided) {
            if (!before.linkedEmployee()) throw new AuthFailure(
                409, "form", "Tài khoản chưa liên kết hồ sơ nhân viên để lưu thông tin nhận lương."
            );
            bankName = Objects.toString(input.bankName(), "").strip();
            bankAccount = Objects.toString(input.bankAccount(), "").replace(" ", "").strip();
            bankHolder = Objects.toString(input.bankHolder(), "").strip();
            if (!bankName.isEmpty() || !bankAccount.isEmpty() || !bankHolder.isEmpty()) {
                bankName = AuthValidation.required(bankName, "bankName", "ngân hàng", 200, true);
                bankHolder = AuthValidation.required(bankHolder, "bankHolder", "tên chủ tài khoản", 200, true);
                if (!bankAccount.matches("[A-Za-z0-9]{3,60}")) throw new AuthFailure(
                    400, "bankAccount", "Số tài khoản gồm 3–60 chữ hoặc số."
                );
            } else {
                bankName = null;
                bankAccount = null;
                bankHolder = null;
            }
        }
        boolean bankChanged = !Objects.equals(bankName, before.bankName())
            || !Objects.equals(bankAccount, before.bankAccount())
            || !Objects.equals(bankHolder, before.bankHolder());
        String fullName = null;
        String phone = null;
        if (before.linkedEmployee()) {
            fullName = AuthValidation.required(input.fullName(), "fullName", "họ tên", 200, true);
            // BR-119; MSG04.
            phone = AuthValidation.phone(input.phone());
            if (phone != null && accountProfileRepository.phoneTaken(actor, phone)) throw new AuthFailure(
                409,
                "phone",
                "Số điện thoại này đã được sử dụng cho hồ sơ nhân viên khác. Vui lòng nhập số khác."
            );
        } else if (
            (input.fullName() != null && !input.fullName().isBlank()) ||
            (input.phone() != null && !input.phone().isBlank())
        ) {
            throw new AuthFailure(409, "form", "Tài khoản chưa liên kết hồ sơ nhân viên");
        }
        boolean emailChanged = !email.equals(before.account().email());
        if (emailChanged) {
            String password = AuthValidation.required(
                input.currentPassword(),
                "currentPassword",
                "mật khẩu hiện tại",
                128,
                false
            );
            if (!authCrypto.matches(password, hash)) {
                throw new AuthFailure(
                    400,
                    "currentPassword",
                    "Mật khẩu hiện tại không đúng. Vui lòng nhập lại."
                );
            }
            if (accountProfileRepository.emailTaken(actor, email)) {
                throw new AuthFailure(
                    409,
                    "email",
                    "Email này đã được sử dụng cho tài khoản khác. Vui lòng nhập email khác."
                );
            }
        }
        if (
            !emailChanged && !bankChanged &&
            Objects.equals(fullName, before.fullName()) &&
            Objects.equals(phone, before.phone())
        ) {
            return before;
        }
        try {
            // [Cập nhật thông tin tài khoản] Ghi thông tin liên hệ. Dòng bên dưới ghi thông tin ngân hàng nếu có thay đổi.
            accountProfileRepository.update(actor, fullName, phone, email, emailChanged);
            if (bankChanged) accountProfileRepository.updateBank(actor, bankName, bankAccount, bankHolder);
        } catch (DuplicateKeyException exception) {
            throw new AuthFailure(409, "email", "Email này đã được sử dụng cho tài khoản khác. Vui lòng nhập email khác.");
        }
        // [Cập nhật thông tin tài khoản] Đọc lại hồ sơ đã lưu để ghi nhật ký và trả cho FE.
        Profile after = accountProfileRepository.find(actor);
        accountProfileRepository.audit(before, after);
        return after;
    }
}
