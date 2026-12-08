package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.workforce.dto.StaffDtos.*;
import com.gcmb.backend.workforce.repository.StaffRepository;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class StaffMutationContractTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID EMPLOYEE=UUID.fromString("e86e7b56-0714-0479-0a0e-90298ce6096d");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID USER=UUID.fromString("bec6af87-b9d8-4db8-8244-a4891038c318");
    private final StaffRepository staff=mock(StaffRepository.class);
    private final AccountRepository accounts=mock(AccountRepository.class);
    private final StaffService service=new StaffService(staff,accounts,null);

    static Stream<Arguments> updates() { return Stream.of(Arguments.of("SFM-017","BRANCH_MANAGER"),Arguments.of("SFM-018","HEAD_OFFICE_MANAGER")); }

    @ParameterizedTest(name="{0}") @MethodSource("updates")
    void updatesProfileAndAuditsWithoutChangingAssignment(String id,String role) {
        var actor=actor(role); var before=record("ACTIVE",BRANCH,false);
        var after=new HashMap<>(before); after.put("fullName","Bùi Lan Hân");
        after.put("address","86 phố Hoa Bằng, Hà Nội");after.put("notes","Đã xác minh thông tin liên hệ");
        when(staff.find(EMPLOYEE)).thenReturn(before,after);
        var command=new StaffCommand("NV09007","Bùi Lan Hân","0905650210","RECEPTIONIST",
            "builanhan@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Đã xác minh thông tin liên hệ",
            LocalDate.of(2026,11,1),null,0L);
        var result=service.update(actor,EMPLOYEE,command);
        verify(staff).update(EMPLOYEE,command);
        verify(staff).audit(ACTOR,EMPLOYEE,"UPDATE_STAFF",before,after,null);
        verify(staff,never()).assignment(any(),any(),any(),any());
        assertEquals("Bùi Lan Hân",result.get("fullName"));
        assertEquals("86 phố Hoa Bằng, Hà Nội",result.get("address"));
        assertEquals(List.of(),result.get("history"));
    }

    static Stream<Arguments> statuses() { return Stream.of(
        Arguments.of("SFM-026","BRANCH_MANAGER",false,(LocalDate)null),
        Arguments.of("SFM-027","BRANCH_MANAGER",false,LocalDate.of(2026,11,1)),
        Arguments.of("SFM-028","BRANCH_MANAGER",true,(LocalDate)null),
        Arguments.of("SFM-030","HEAD_OFFICE_MANAGER",false,(LocalDate)null)); }

    @ParameterizedTest(name="{0}") @MethodSource("statuses")
    void sendsStatusChangeAndAuditWithoutRestoringAccess(String id,String role,boolean active,LocalDate resigned) {
        var actor=actor(role);var before=record(active?"INACTIVE":"ACTIVE",BRANCH,true);
        var after=new HashMap<>(before);after.put("status",active?"ACTIVE":"INACTIVE");
        after.put("resignedOn",resigned==null?null:resigned.toString());
        when(staff.find(EMPLOYEE)).thenReturn(before,after);
        String reason=active?"Nhân viên quay lại làm việc":"Nhân viên nghỉ việc";
        var result=service.status(actor,EMPLOYEE,new StatusCommand(active,reason,resigned,0L));
        verify(staff).status(EMPLOYEE,active?"ACTIVE":"INACTIVE",resigned);
        verify(staff).audit(ACTOR,EMPLOYEE,active?"REACTIVATE_STAFF":"DEACTIVATE_STAFF",before,after,reason);
        verify(staff,never()).moveReceptionAccess(any(),any());
        verify(staff,never()).assignment(any(),any(),any(),any());
        assertTrue(mockingDetails(accounts).getInvocations().stream().allMatch(i->i.getMethod().getName().equals("manages")),
            "Status change must not issue direct account mutations");
        assertEquals(after.get("status"),result.get("status"));assertEquals(after.get("resignedOn"),result.get("resignedOn"));
        assertEquals(List.of(),result.get("history"));
    }

    static Stream<Arguments> assignments() { return Stream.of(
        Arguments.of("SFM-033",false,false),Arguments.of("SFM-037",true,true),Arguments.of("SFM-038",true,false)); }

    @ParameterizedTest(name="{0}") @MethodSource("assignments")
    void assignsBranchAndMovesOnlyLinkedReceptionistAccess(String id,boolean transfer,boolean linked) {
        var actor=actor("HEAD_OFFICE_MANAGER");var before=record("ACTIVE",transfer?BRANCH:null,linked);
        UUID target=transfer?OTHER:BRANCH; var after=new HashMap<>(before);after.put("branchId",target);
        when(staff.find(EMPLOYEE)).thenReturn(before,after);when(staff.activeBranch(target)).thenReturn(true);
        String reason=transfer?"Điều chuyển theo kế hoạch nhân sự":"Phân công lễ tân mới";
        var result=service.assign(actor,EMPLOYEE,new AssignmentCommand(target,reason,0L),transfer);
        verify(staff).assignment(EMPLOYEE,target,ACTOR,reason);
        verify(staff).audit(ACTOR,EMPLOYEE,transfer?"TRANSFER_EMPLOYEE":"SET_EMPLOYEE_BRANCH",before,after,reason);
        if(linked)verify(staff).moveReceptionAccess(USER,target);else verify(staff,never()).moveReceptionAccess(any(),any());
        assertEquals(target,result.get("branchId"));assertEquals(List.of(),result.get("history"));
    }

    private Identity actor(String role) {
        when(staff.actorActive(ACTOR,role)).thenReturn(true);
        when(accounts.manages(ACTOR,BRANCH,false)).thenReturn(true);when(accounts.manages(ACTOR,BRANCH,true)).thenReturn(true);
        return new Identity(ACTOR,role.equals("HEAD_OFFICE_MANAGER")?"qlcc":"qlcs.hoabang",role,"/",BRANCH,"Hoa Bằng");
    }
    private HashMap<String,Object> record(String status,UUID branch,boolean linked) {
        var row=new HashMap<String,Object>();row.put("id",EMPLOYEE);row.put("branchId",branch);
        row.put("status",status);row.put("position","RECEPTIONIST");row.put("version",0L);row.put("hiredOn","2026-11-01");
        if(linked){row.put("userId",USER);row.put("accountRole","RECEPTIONIST");}
        when(staff.lock(EMPLOYEE)).thenReturn(true);return row;
    }
}
