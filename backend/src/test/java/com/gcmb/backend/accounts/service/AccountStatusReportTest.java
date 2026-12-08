/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra phạm vi và chuyển trạng thái tài khoản theo Report 5.1.
 */
package com.gcmb.backend.accounts.service;
import com.gcmb.backend.accounts.dto.AccountDtos.AccountView;
import com.gcmb.backend.accounts.dto.AccountAccessDtos.Deactivate;
import com.gcmb.backend.accounts.repository.*;
import com.gcmb.backend.branch.service.BranchAdministrationService;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccountStatusReportTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER_BRANCH=UUID.fromString("5c20b962-510d-4b13-b548-a007764f9ce1");
    private static final UUID MANAGER=UUID.fromString("47570000-0000-4000-8000-000000000003");
    private static final UUID HEAD=UUID.fromString("47570000-0000-4000-8000-000000000005");
    static Stream<Arguments> states() {
        return Stream.of(
            Arguments.of("UAM-086",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",false,null),
            Arguments.of("UAM-087",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",false,null),
            Arguments.of("UAM-088",UUID.fromString("ad863e9b-e9fc-db3e-74fe-f2a50d19d804"),"Nghỉ việc",false,"Bạn không có quyền đổi trạng thái đối với tài khoản."),
            Arguments.of("UAM-089",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",false,"Bạn không có quyền đổi trạng thái đối với tài khoản."),
            Arguments.of("UAM-090",UUID.fromString("47570000-0000-4000-8000-000000000005"),"Nghỉ việc",false,"Không thể thay đổi trạng thái chính tài khoản đang đăng nhập."),
            Arguments.of("UAM-091",UUID.fromString("a2539d5f-0a0b-361d-9525-d9f1510125a4"),"Nghỉ việc",false,"Tài khoản không tồn tại."),
            Arguments.of("UAM-092",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",false,null),
            Arguments.of("UAM-093",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),null,false,"Vui lòng bổ sung lý do vô hiệu hóa."),
            Arguments.of("UAM-094",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"   ",false,"Vui lòng bổ sung lý do vô hiệu hóa."),
            Arguments.of("UAM-095",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"A",false,null),
            Arguments.of("UAM-096",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân vi.",false,null),
            Arguments.of("UAM-097",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viên nghỉ việc và bàn giao công việc. Thu hồi tài khoản sau khi nhân viê.",false,"lý do vô hiệu hóa chỉ được chứa tối đa 1000 ký tự."),
            
            Arguments.of("UAM-099",UUID.fromString("47570000-0000-4000-8000-000000000003"),"Nghỉ việc",false,null),
            
            Arguments.of("UAM-102",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",true,null),
            Arguments.of("UAM-103",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",true,null),
            Arguments.of("UAM-104",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",true,"Chỉ có thể kích hoạt tài khoản của nhân viên đang hoạt động."),
            Arguments.of("UAM-105",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",true,"Cơ sở hiện không hoạt động. Vui lòng kiểm tra phân công trước khi kích hoạt."),
            Arguments.of("UAM-106",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Nghỉ việc",true,null),
            Arguments.of("UAM-107",UUID.fromString("47570000-0000-4000-8000-000000000003"),"Nghỉ việc",true,null),
            Arguments.of("UAM-108",UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"),"Thu hồi truy cập sau khi kết thúc hợp đồng làm việc",false,null)
        );
    }

    @ParameterizedTest(name="{0} | activate={3}")
    @MethodSource("states")
    void changesStatusAccordingToScope(String id, UUID target, String reason, boolean activate, String error) {
        AccountRepository accounts=mock(AccountRepository.class);
        AccountAccessRepository access=mock(AccountAccessRepository.class);
        BranchAdministrationService branches=mock(BranchAdministrationService.class);
        AccountAccessService service=new AccountAccessService(accounts,access,branches);
        String actorRole=Set.of("UAM-087","UAM-088","UAM-103").contains(id)?"BRANCH_MANAGER":id.equals("UAM-089")?"RECEPTIONIST":"HEAD_OFFICE_MANAGER";
        UUID actorId=actorRole.equals("BRANCH_MANAGER")?MANAGER:HEAD;
        String actorUsername=actorRole.equals("BRANCH_MANAGER")?"qlcs.hoabang":actorRole.equals("RECEPTIONIST")?"builanhan":"qlcc";
        Identity actor=new Identity(actorId,actorUsername,actorRole,"/",actorRole.equals("BRANCH_MANAGER")?BRANCH:null,"Hoa Bằng");
        String beforeStatus=Set.of("UAM-092","UAM-102","UAM-104","UAM-105","UAM-107").contains(id)?"REVOKED":id.equals("UAM-103")?"LOCKED":"ACTIVE";
        String targetRole=Set.of("UAM-099","UAM-107").contains(id)?"BRANCH_MANAGER":"RECEPTIONIST";
        UUID targetBranch=id.equals("UAM-088")?OTHER_BRANCH:BRANCH;
        AccountView before=new AccountView(target,"Bùi Lan Hân","NV09007","target","builanhan@genzcinema.vn",targetRole,targetBranch,"Hoa Bằng",beforeStatus);
        var current=new java.util.concurrent.atomic.AtomicReference<>(before);
        when(access.lockManagement(actorId)).thenReturn(true);
        when(access.lockAccount(target)).thenReturn(!id.equals("UAM-091"));
        when(accounts.find(target)).thenAnswer(call->current.get());
        when(accounts.manages(actorId,BRANCH,true)).thenReturn(true);
        when(accounts.canReactivate(target)).thenReturn(!id.equals("UAM-104"));
        when(accounts.activeBranch(targetBranch)).thenReturn(!id.equals("UAM-105"));
        doAnswer(call->{ current.set(withStatus(before,"REVOKED"));return null; }).when(access).deactivate(target);
        doAnswer(call->{ current.set(withStatus(before,"ACTIVE"));return null; }).when(access).reactivate(target);
        Runnable operation= id.equals("UAM-108")
            ? ()->service.deactivate(target,new Deactivate(reason),actorId)
            : ()->service.changeStatus(target,new Deactivate(reason),actor,activate);
        if(error!=null) {
            AuthFailure failure=assertThrows(AuthFailure.class,operation::run,id);
            assertEquals(error,failure.getMessage(),id);
            verify(access,never()).deactivate(any());
            verify(access,never()).reactivate(any());
            verify(access,never()).revokeTokens(any());
            verify(access,never()).audit(any(),any(),any(),any(),any());
            return;
        }
        operation.run();
        String desired=activate?"ACTIVE":"REVOKED";
        assertEquals(desired,current.get().status(),id);
        if(Set.of("UAM-092","UAM-106").contains(id)) {
            verify(access,never()).deactivate(any());
            verify(access,never()).reactivate(any());
            verify(access,never()).revokeTokens(any());
            verify(access,never()).audit(any(),any(),any(),any(),any());
            return;
        }
        if(activate)verify(access).reactivate(target);else verify(access).deactivate(target);
        verify(access).revokeTokens(target);
        verify(access).audit(actorId,activate?"REACTIVATE_USER_ACCOUNT":"DEACTIVATE_USER_ACCOUNT",before,current.get(),activate?null:reason.trim());
        assertEquals(before.role(),current.get().role());
        assertEquals(before.branchId(),current.get().branchId());
        if(id.equals("UAM-107")||id.equals("UAM-108"))verify(branches).syncAccountManager(target,actorId);
        else verifyNoInteractions(branches);
    }

    private static AccountView withStatus(AccountView account,String status) {
        return new AccountView(account.id(),account.employeeName(),account.employeeCode(),account.username(),account.email(),
            account.role(),account.branchId(),account.branchName(),status,account.managedBranchIds());
    }
}
