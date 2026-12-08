/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra thông tin hồ sơ tài khoản theo Report 5.1.
 */
package com.gcmb.backend.accounts.service;

import com.gcmb.backend.accounts.dto.AccountDtos.AccountView;
import com.gcmb.backend.accounts.dto.AccountProfileDtos.*;
import com.gcmb.backend.accounts.repository.AccountProfileRepository;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.security.AuthCrypto;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportAccountProfileTest {
    private static final UUID USER=UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867");
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final AuthCrypto CRYPTO=new AuthCrypto();
    private static final String HASH=CRYPTO.encode("ten123456@");
    static Stream<Arguments> profileUpdates() {
        return Stream.of(
            Arguments.of("PAM-054",new UpdateProfile("Lễ tân Hoa Bằng", "0877155379", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),null),
            Arguments.of("PAM-055",new UpdateProfile("Bùi Lan Hân", "0977001372", "  NEW.EMAIL@EXAMPLE.COM  ", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),null),
            Arguments.of("PAM-056",new UpdateProfile("Bùi Lan Hân", "0905650210", "builanhan@genzcinema.vn", "ten123456@", null, null, null),null),
            Arguments.of("PAM-057",new UpdateProfile(null, "0934221706", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Vui lòng bổ sung họ tên."),
            Arguments.of("PAM-058",new UpdateProfile("Bùi Lan Hân đăng ký thông tin nhận lương tại cơ sở Hoa Bằng và xác nhận họ tên dùng trong hồ sơ nhân viên Bùi Lan Hân đăng ký thông tin nhận lương tại cơ sở Hoa Bằng và xác nhận họ tên dùng trong hồ n", "0937939177", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),null),
            Arguments.of("PAM-059",new UpdateProfile("Bùi Lan Hân đăng ký thông tin nhận lương tại cơ sở Hoa Bằng và xác nhận họ tên dùng trong hồ sơ nhân viên Bùi Lan Hân đăng ký thông tin nhận lương tại cơ sở Hoa Bằng và xác nhận họ tên dùng trong hồ sn", "0933765327", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"họ tên chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("PAM-060",new UpdateProfile("Bùi Lan Hân", "1234567", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),null),
            Arguments.of("PAM-061",new UpdateProfile("Bùi Lan Hân", "+84987654321", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),null),
            Arguments.of("PAM-062",new UpdateProfile("Bùi Lan Hân", "", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),null),
            Arguments.of("PAM-063",new UpdateProfile("Bùi Lan Hân", "123 456 789", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu."),
            Arguments.of("PAM-064",new UpdateProfile("Bùi Lan Hân", "123-456-789", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu."),
            Arguments.of("PAM-065",new UpdateProfile("Bùi Lan Hân", "(123)456789", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu."),
            Arguments.of("PAM-066",new UpdateProfile("Bùi Lan Hân", "12+3456789", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu."),
            Arguments.of("PAM-067",new UpdateProfile("Bùi Lan Hân", "++1234567", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu."),
            Arguments.of("PAM-068",new UpdateProfile("Bùi Lan Hân", "12345A789", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu."),
            Arguments.of("PAM-069",new UpdateProfile("Bùi Lan Hân", "0976202090", "abc", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Nhập địa chỉ email theo dạng ten@tenmien.com."),
            Arguments.of("PAM-070",new UpdateProfile("Bùi Lan Hân", "0981612913", "lanhan.hoabang.070@example.com", null, "Techcombank", "0000123456789", "Bùi Lan Hân"),"Vui lòng bổ sung mật khẩu hiện tại."),
            Arguments.of("PAM-071",new UpdateProfile("Bùi Lan Hân", "0947050118", "lanhan.hoabang.071@example.com", "Wrong@1234", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Mật khẩu hiện tại không đúng. Vui lòng nhập lại."),
            Arguments.of("PAM-072",new UpdateProfile("Bùi Lan Hân", "0957965782", "dangmanhtai@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Email này đã được sử dụng cho tài khoản khác. Vui lòng nhập email khác."),
            Arguments.of("PAM-073",new UpdateProfile(null, null, "lanhan.hoabang.073@example.com", "ten123456@", null, null, null),null),
            Arguments.of("PAM-074",new UpdateProfile("Bùi Lan Hân", "0994754871", "builanhan@genzcinema.vn", "ten123456@", null, null, null),"Tài khoản chưa liên kết hồ sơ nhân viên"),
            Arguments.of("PAM-075",new UpdateProfile("Bùi Lan Hân", "0939338800", "builanhan@genzcinema.vn", "ten123456@", "Techcombank", "0000123456789", "Bùi Lan Hân"),"Tài khoản không còn hoạt động")
        );
    }

    @ParameterizedTest(name="{0} | cập nhật hồ sơ")
    @MethodSource("profileUpdates")
    void updatesProfileUsingReportInputs(String id, UpdateProfile input, String message) {
        AccountProfileRepository repository=mock(AccountProfileRepository.class);
        AccountProfileService service=new AccountProfileService(repository,CRYPTO);
        AccountView account=new AccountView(USER,"Bùi Lan Hân","NV09007","builanhan","builanhan@genzcinema.vn",
            "RECEPTIONIST",BRANCH,"Hoa Bằng","ACTIVE");
        boolean linked=!Set.of("PAM-073","PAM-074").contains(id);
        Profile before=new Profile(account,linked?"Bùi Lan Hân":null,linked?"0905650210":null,linked);
        var current=new java.util.concurrent.atomic.AtomicReference<>(before);
        when(repository.find(USER)).thenAnswer(call -> current.get());
        when(repository.lockActiveAccount(USER)).thenReturn(id.equals("PAM-075")?null:HASH);
        when(repository.emailTaken(USER,"dangmanhtai@genzcinema.vn")).thenReturn(id.equals("PAM-072"));
        doAnswer(call -> {
            String fullName=call.getArgument(1),phone=call.getArgument(2),email=call.getArgument(3);
            AccountView nextAccount=new AccountView(USER,fullName,"NV09007","builanhan",email,"RECEPTIONIST",BRANCH,"Hoa Bằng","ACTIVE");
            current.set(new Profile(nextAccount,fullName,phone,linked,before.bankName(),before.bankAccount(),before.bankHolder()));
            return null;
        }).when(repository).update(eq(USER),any(),any(),anyString(),anyBoolean());
        doAnswer(call -> {
            Profile saved=current.get();
            current.set(new Profile(saved.account(),saved.fullName(),saved.phone(),linked,
                call.getArgument(1),call.getArgument(2),call.getArgument(3)));
            return null;
        }).when(repository).updateBank(eq(USER),any(),any(),any());
        if(message!=null) {
            AuthFailure failure=assertThrows(AuthFailure.class,()->service.update(USER,input),id);
            assertEquals(message,failure.getMessage(),id);
            verify(repository,never()).update(any(),any(),any(),any(),anyBoolean());
            verify(repository,never()).updateBank(any(),any(),any(),any());
            verify(repository,never()).audit(any(),any());
            return;
        }
        Profile actual=service.update(USER,input);
        if(id.equals("PAM-056")) {
            assertSame(before,actual);
            verify(repository,never()).update(any(),any(),any(),any(),anyBoolean());
            verify(repository,never()).audit(any(),any());
            return;
        }
        String fullName=linked?input.fullName().trim():null;
        String phone=input.phone()==null||input.phone().isBlank()?null:input.phone().trim();
        String email=input.email().trim().toLowerCase(Locale.ROOT);
        assertEquals(fullName,actual.fullName(),id);
        assertEquals(phone,actual.phone(),id);
        assertEquals(email,actual.account().email(),id);
        assertEquals("RECEPTIONIST",actual.account().role());
        assertEquals(BRANCH,actual.account().branchId());
        verify(repository).update(USER,fullName,phone,email,!email.equals(account.email()));
        verify(repository).audit(before,actual);
        if(input.bankName()!=null) {
            assertEquals(input.bankName().trim(),actual.bankName(),id);
            assertEquals(input.bankAccount().replace(" ","").trim(),actual.bankAccount(),id);
            assertEquals(input.bankHolder().trim(),actual.bankHolder(),id);
        }
    }

    @ParameterizedTest(name="{0} | xem hồ sơ")
    @ValueSource(strings={"PAM-018","PAM-019","PAM-020"})
    void viewsOnlyCurrentActiveAccount(String id) {
        AccountProfileRepository repository=mock(AccountProfileRepository.class);
        AccountProfileService service=new AccountProfileService(repository,CRYPTO);
        UUID actor=id.equals("PAM-019")?UUID.fromString("ad863e9b-e9fc-db3e-74fe-f2a50d19d804"):USER;
        AccountView account=new AccountView(USER,"Bùi Lan Hân","NV09007","builanhan","builanhan@genzcinema.vn",
            "RECEPTIONIST",BRANCH,"Hoa Bằng",id.equals("PAM-020")?"REVOKED":"ACTIVE");
        Profile profile=new Profile(account,"Bùi Lan Hân","0905650210",true);
        if(id.equals("PAM-019")) {
            when(repository.find(actor)).thenThrow(new org.springframework.dao.EmptyResultDataAccessException(1));
            AuthFailure failure=assertThrows(AuthFailure.class,()->service.view(actor));
            assertEquals(404,failure.status());
        } else {
            when(repository.find(actor)).thenReturn(profile);
            if(id.equals("PAM-020")) {
                AuthFailure failure=assertThrows(AuthFailure.class,()->service.view(actor));
                assertEquals("Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ Quản lý cấp cao để được hỗ trợ.",failure.getMessage());
            } else {
                Profile result=service.view(actor);
                assertEquals(USER,result.account().id());
                assertEquals("builanhan",result.account().username());
                assertEquals(BRANCH,result.account().branchId());
                assertEquals(profile,result);
            }
        }
        verify(repository).find(actor);
        verifyNoMoreInteractions(repository);
    }

}
