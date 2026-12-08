/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra phiên và cơ sở đang làm việc từ Report 5.1.
 */
package com.gcmb.backend.auth.service;
import com.gcmb.backend.auth.repository.AuthRepository;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.auth.exception.AuthFailure;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReportAuthSessionTest {
    private static final UUID USER=UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867");
    private static final UUID MANAGER=UUID.fromString("47570000-0000-4000-8000-000000000003");
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final String TOKEN="S".repeat(43);
    private AuthRepository repository;
    private AuthService service;
    private Identity manager;
    @BeforeEach void setup() {
        repository=mock(AuthRepository.class);
        AuthCrypto crypto=mock(AuthCrypto.class);
        service=new AuthService(repository,crypto,mock(RecoveryMailer.class));
        manager=new Identity(MANAGER,"qlcs.hoabang","BRANCH_MANAGER","/quan-ly-chi-nhanh",BRANCH,"Hoa Bằng");
    }

    @Test @DisplayName("PAM-016 | rejects a username longer than 100")
    void rejectsOverlongUsername() {
        String username="builanhan.hoabang.builanhan.hoabang.builanhan.hoabang.builanhan.hoabang.builanhan.hoabang.builanhan.x";
        AuthFailure failure=assertThrows(AuthFailure.class,()->service.login(username,"123",false));
        assertEquals("tên đăng nhập chỉ được chứa tối đa 100 ký tự.",failure.getMessage());
        verifyNoInteractions(repository);
    }

    @Test @DisplayName("PAM-076 | authenticates the hashed session")
    void authenticatesSession() {
        Identity actor=new Identity(USER,"builanhan","RECEPTIONIST","/le-tan",BRANCH,"Hoa Bằng");
        when(repository.findSession(AuthCrypto.hash(TOKEN))).thenReturn(actor);
        assertEquals(actor,service.authenticate(TOKEN));
        verify(repository).findSession(AuthCrypto.hash(TOKEN));
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("PAM-077 | scopes manager identity to assigned branch")
    void scopesAssignedBranch() {
        when(repository.managedBranchName(MANAGER,BRANCH)).thenReturn("Hoa Bằng");
        when(repository.managedBranches(MANAGER)).thenReturn(List.of(Map.of("id",BRANCH,"status","ACTIVE")));
        Identity result=service.forBranch(manager,BRANCH.toString());
        assertEquals(MANAGER,result.id());
        assertEquals("BRANCH_MANAGER",result.role());
        assertEquals(BRANCH,result.branchId());
        assertEquals("Hoa Bằng",result.branchName());
        assertFalse(result.readOnly());
        verify(repository).managedBranchName(MANAGER,BRANCH);
        verify(repository).managedBranches(MANAGER);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("PAM-078 | revokes session and makes it unusable")
    void logsOut() {
        var active=new java.util.concurrent.atomic.AtomicBoolean(true);
        Identity actor=new Identity(USER,"builanhan","RECEPTIONIST","/le-tan",BRANCH,"Hoa Bằng");
        when(repository.findSession(AuthCrypto.hash(TOKEN))).thenAnswer(call->active.get()?actor:null);
        doAnswer(call->{active.set(false);return null;}).when(repository).revokeSession(AuthCrypto.hash(TOKEN));
        assertEquals(actor,service.authenticate(TOKEN));
        service.logout(TOKEN);
        assertNull(service.authenticate(TOKEN));
        verify(repository).revokeSession(AuthCrypto.hash(TOKEN));
    }

    @Test @DisplayName("PAM-079 | lists only current manager assignments")
    void listsManagedBranches() {
        List<Map<String,Object>> assignments=List.of(Map.of("id",BRANCH,"name","Hoa Bằng","status","ACTIVE"));
        when(repository.managedBranches(MANAGER)).thenReturn(assignments);
        assertEquals(assignments,service.managedBranches(manager));
        verify(repository).managedBranches(MANAGER);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("PAM-080 | switches the session branch without changing assignments")
    void switchesBranch() {
        when(repository.selectBranch(MANAGER,AuthCrypto.hash(TOKEN),BRANCH)).thenReturn(true);
        when(repository.findSession(AuthCrypto.hash(TOKEN))).thenReturn(manager);
        assertEquals(manager,service.switchBranch(manager,TOKEN,BRANCH));
        verify(repository).selectBranch(MANAGER,AuthCrypto.hash(TOKEN),BRANCH);
        verify(repository).findSession(AuthCrypto.hash(TOKEN));
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("UAM-101 | rejects a revoked account with the correct password")
    void rejectsRevokedAccountLogin() {
        var crypto=new AuthCrypto();
        String stored=crypto.encode("ten123456@");
        assertTrue(crypto.matches("ten123456@",stored));
        var account=new com.gcmb.backend.auth.repository.model.Account(USER,"builanhan","builanhan@genzcinema.vn",stored,"REVOKED","RECEPTIONIST",BRANCH,"Hoa Bằng");
        when(repository.findByUsername("builanhan")).thenReturn(account);
        var failure=assertThrows(AuthFailure.class,()->service.login("builanhan","ten123456@",false));
        assertEquals(403,failure.status());
        assertEquals("Tài khoản đã bị vô hiệu hóa. Vui lòng liên hệ Quản lý cấp cao để được hỗ trợ.",failure.getMessage());
        verify(repository).findByUsername("builanhan");verifyNoMoreInteractions(repository);
    }
}
