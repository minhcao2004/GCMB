package com.gcmb.backend.workforce.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.workforce.repository.StaffRepository;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class StaffReadOnlyTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID USER=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID EMPLOYEE=UUID.fromString("e86e7b56-0714-0479-0a0e-90298ce6096d");
    private final StaffRepository staff=mock(StaffRepository.class);
    private final AccountRepository accounts=mock(AccountRepository.class);
    private final StaffService service=new StaffService(staff,accounts,null);
    private Identity actor(String role){
        when(staff.actorActive(USER,role)).thenReturn(true);
        when(accounts.manages(USER,BRANCH,false)).thenReturn(true);
        return new Identity(USER,role.equals("HEAD_OFFICE_MANAGER")?"qlcc":"qlcs.hoabang",role,"/",BRANCH,"Hoa Bằng");
    }
    static Stream<Arguments> listings(){
        return Stream.of(
            Arguments.of("SFM-009","HEAD_OFFICE_MANAGER","","","",null,false,false),
            Arguments.of("SFM-010","BRANCH_MANAGER","","","",BRANCH,false,false),
            Arguments.of("SFM-011","BRANCH_MANAGER","Bùi Lan Hân","","",BRANCH,false,false),
            Arguments.of("SFM-011","BRANCH_MANAGER","NV09007","","",BRANCH,false,false),
            Arguments.of("SFM-011","BRANCH_MANAGER","0905650210","","",BRANCH,false,false),
            Arguments.of("SFM-012","HEAD_OFFICE_MANAGER","","RECEPTIONIST","ACTIVE",BRANCH,false,false),
            Arguments.of("SFM-012","HEAD_OFFICE_MANAGER","","BRANCH_MANAGER","ACTIVE",OTHER,false,false),
            Arguments.of("SFM-012","HEAD_OFFICE_MANAGER","","RECEPTIONIST","ACTIVE",null,true,false),
            Arguments.of("SFM-013","BRANCH_MANAGER","Nhân viên chưa có trong danh mục","","",BRANCH,false,true),
            Arguments.of("SFM-015","BRANCH_MANAGER","","","",BRANCH,false,false));
    }
    @ParameterizedTest(name="{0} | tra cứu nhân sự đúng phạm vi")
    @MethodSource("listings")
    void listsStaffWithFilters(String id,String role,String q,String position,String status,UUID branch,boolean unassigned,boolean empty){
        var actor=actor(role);
        UUID scope=role.equals("HEAD_OFFICE_MANAGER")?branch:BRANCH;
        var rows=new ArrayList<Map<String,Object>>();
        if(!empty) {
            var person=new HashMap<String,Object>();
            person.put("id",EMPLOYEE);person.put("code","NV09007");person.put("fullName","Bùi Lan Hân");
            person.put("phone","0905650210");person.put("position",position.isBlank()?"RECEPTIONIST":position);
            person.put("status","ACTIVE");person.put("branchId",scope);
            rows.add(person);
            if(id.equals("SFM-009"))rows.add(Map.of("code","NV-HCM-1201","branchId",OTHER,"fullName","Nguyễn Minh Anh"));
        }
        var response=Map.<String,Object>of("items",rows,"total",rows.size());
        when(staff.list(q,position,status,scope,unassigned,0,100)).thenReturn(response);
        assertEquals(response,service.list(actor,q,position,status,branch,unassigned,0,100));
        verify(staff).list(q,position,status,scope,unassigned,0,100);
        verify(staff,never()).create(any(),any());verify(staff,never()).update(any(),any());
        verify(staff,never()).status(any(),any(),any());verify(staff,never()).assignment(any(),any(),any(),any());
    }
    @ParameterizedTest(name="{0} | chi tiết và lịch sử nhân viên")
    @ValueSource(strings={"SFM-014","SFM-043"})
    void readsStaffAndAssignmentHistory(String id){
        var actor=actor("BRANCH_MANAGER");
        var row=Map.<String,Object>of("id",EMPLOYEE,"branchId",BRANCH,"code","NV09007","fullName","Bùi Lan Hân");
        var history=List.<Map<String,Object>>of(Map.of("branchId",BRANCH,"reason","Phân công lễ tân"));
        when(staff.find(EMPLOYEE)).thenReturn(row);when(staff.history(EMPLOYEE)).thenReturn(history);
        var actual=service.detail(actor,EMPLOYEE);
        assertEquals(history,actual.get("history"));
        for(var entry:row.entrySet())assertEquals(entry.getValue(),actual.get(entry.getKey()));
        verify(staff,never()).update(any(),any());verify(staff,never()).assignment(any(),any(),any(),any());
    }
    @org.junit.jupiter.api.Test @org.junit.jupiter.api.DisplayName("SFM-016 | không xem hồ sơ cơ sở khác")
    void rejectsDetailOutsideBranch(){
        var actor=actor("BRANCH_MANAGER");UUID target=UUID.fromString("a8f87935-588e-417d-9186-af8cf68cbf04");
        when(staff.find(target)).thenReturn(Map.of("id",target,"branchId",OTHER));
        var error=assertThrows(AuthFailure.class,()->service.detail(actor,target));
        assertEquals(403,error.status());assertEquals("Bạn không có quyền thực hiện thao tác đối với hồ sơ nhân viên này.",error.getMessage());
        verify(staff,never()).history(any());
    }
    @org.junit.jupiter.api.Test @org.junit.jupiter.api.DisplayName("SFM-044 | lựa chọn cơ sở trong phạm vi")
    void returnsStaffOptions(){
        var actor=actor("BRANCH_MANAGER");var branches=List.<Map<String,Object>>of(Map.of("id",BRANCH,"name","Hoa Bằng"));
        when(staff.branches(BRANCH)).thenReturn(branches);
        assertEquals(Map.of("branches",branches),service.options(actor));
        verify(staff).branches(BRANCH);verify(staff,never()).create(any(),any());
    }
}

