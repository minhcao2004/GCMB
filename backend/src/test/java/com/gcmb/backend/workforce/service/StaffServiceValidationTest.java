package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.workforce.dto.StaffDtos.*;
import com.gcmb.backend.workforce.repository.StaffRepository;
import java.time.LocalDate;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class StaffServiceValidationTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID EMPLOYEE=UUID.fromString("e86e7b56-0714-0479-0a0e-90298ce6096d");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private final StaffRepository staff=mock(StaffRepository.class);
    private final AccountRepository accounts=mock(AccountRepository.class);
    private final StaffService service=new StaffService(staff,accounts,null);

    private Identity actor(String role,boolean suspended) {
        when(staff.actorActive(ACTOR,role)).thenReturn(true);
        when(accounts.manages(ACTOR,BRANCH,false)).thenReturn(true);
        when(accounts.manages(ACTOR,BRANCH,true)).thenReturn(!suspended);
        return new Identity(ACTOR,role.equals("HEAD_OFFICE_MANAGER")?"qlcc":role.equals("RECEPTIONIST")?"builanhan":"qlcs.hoabang",role,"/",BRANCH,"Hoa Bằng");
    }

    private void existing(UUID id,UUID branch) {
        var row=new HashMap<String,Object>();
        row.put("id",id);row.put("branchId",branch);row.put("status","ACTIVE");row.put("position","RECEPTIONIST");
        row.put("version",0L);row.put("hiredOn","2026-11-01");
        when(staff.lock(id)).thenReturn(true);
        when(staff.find(id)).thenReturn(row);
    }

    static Stream<Arguments> invalidProfiles() {
        return Stream.of(
            Arguments.of("SFM-003",false,new StaffCommand("   ","Trần Minh Phương","0971776073","RECEPTIONIST","minh.phuong@example.invalid",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Vui lòng bổ sung mã nhân viên.",false),
            Arguments.of("SFM-003",false,new StaffCommand("NV-HB-1201","   ","0971776073","RECEPTIONIST","minh.phuong@example.invalid",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Vui lòng bổ sung họ tên.",false),
            Arguments.of("SFM-003",false,new StaffCommand("NV-HB-1201","Trần Minh Phương","0971776073","   ","minh.phuong@example.invalid",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Vui lòng bổ sung vị trí.",false),
            Arguments.of("SFM-003",false,new StaffCommand("NV-HB-1201","Trần Minh Phương","0971776073","RECEPTIONIST","minh.phuong@example.invalid",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",null,null,0L),"Vui lòng bổ sung ngày vào làm.",false),
            Arguments.of("SFM-004",false,new StaffCommand("NV-HB-1201","Trần Minh Phương","09A1234567","RECEPTIONIST","minh.phuong@example.invalid",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu.",false),
            Arguments.of("SFM-005",false,new StaffCommand("NV-HB-1201","Trần Minh Phương","0993711098","RECEPTIONIST","caonm@",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Nhập địa chỉ email theo dạng ten@tenmien.com.",false),
            Arguments.of("SFM-006",false,new StaffCommand("NV-HB-1201","Trần Minh Phương","0960801688","RECEPTIONIST","dangmanhtai@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Email này đã được sử dụng cho hồ sơ nhân viên hoặc tài khoản khác. Vui lòng nhập email khác.",true),
            Arguments.of("SFM-019",true,new StaffCommand("   ","Trần Minh Phương","0905650210","RECEPTIONIST","builanhan@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Vui lòng bổ sung mã nhân viên.",false),
            Arguments.of("SFM-019",true,new StaffCommand("NV09007","   ","0905650210","RECEPTIONIST","builanhan@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Vui lòng bổ sung họ tên.",false),
            Arguments.of("SFM-019",true,new StaffCommand("NV09007","Trần Minh Phương","0905650210","   ","builanhan@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Vui lòng bổ sung vị trí.",false),
            Arguments.of("SFM-019",true,new StaffCommand("NV09007","Trần Minh Phương","0905650210","RECEPTIONIST","builanhan@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",null,null,0L),"Vui lòng bổ sung ngày vào làm.",false),
            Arguments.of("SFM-020",true,new StaffCommand("NV09007","Trần Minh Phương","09A1234567","RECEPTIONIST","builanhan@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu.",false),
            Arguments.of("SFM-021",true,new StaffCommand("NV09007","Trần Minh Phương","0905650210","RECEPTIONIST","builanhan@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2026-11-01"),LocalDate.parse("2026-09-30"),0L),"Ngày nghỉ việc phải bằng hoặc sau ngày vào làm.",false),
            Arguments.of("SFM-022",true,new StaffCommand("NV09007","Trần Minh Phương","0905650210","RECEPTIONIST","dangmanhtai@genzcinema.vn",null,"86 phố Hoa Bằng, Hà Nội","Hồ sơ nhân sự cơ sở Hoa Bằng",LocalDate.parse("2000-01-01"),null,0L),"Email này đã được sử dụng cho hồ sơ nhân viên hoặc tài khoản khác. Vui lòng nhập email khác.",true));
    }

    @ParameterizedTest(name="{0} | validates the supplied employee profile")
    @MethodSource("invalidProfiles")
    void rejectsInvalidProfile(String id,boolean updating,StaffCommand command,String expected,boolean emailReserved) {
        var actor=actor(updating?"BRANCH_MANAGER":"HEAD_OFFICE_MANAGER",false);
        if(updating)existing(EMPLOYEE,BRANCH);
        if(emailReserved)when(accounts.emailReserved(command.contactEmail(),updating?EMPLOYEE:null,null)).thenReturn(true);
        var error=assertThrows(AuthFailure.class,()->{
            if(updating)service.update(actor,EMPLOYEE,command);
            else service.create(actor,command);
        });
        assertEquals(expected,error.getMessage());
        verify(staff,never()).create(any(),any());
        verify(staff,never()).update(any(),any());
        verify(staff,never()).audit(any(),any(),any(),any(),any(),any());
    }

    static Stream<Arguments> suspendedOperations() {
        return Stream.of(Arguments.of("SFM-007","create"),Arguments.of("SFM-025","update"),Arguments.of("SFM-032","status"));
    }

    @ParameterizedTest(name="{0} | suspended branch is read-only")
    @MethodSource("suspendedOperations")
    void rejectsSuspendedBranchMutation(String id,String operation) {
        var actor=actor("BRANCH_MANAGER",true);
        var error=assertThrows(AuthFailure.class,()->{
            switch(operation){
                case "create" -> service.create(actor,null);
                case "update" -> service.update(actor,EMPLOYEE,null);
                case "status" -> service.status(actor,EMPLOYEE,new StatusCommand(false,"Cập nhật tình trạng làm việc",null,0L));
                default -> throw new AssertionError(operation);
            }
        });
        assertEquals(403,error.status());
        assertEquals("Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.",error.getMessage());
        verify(staff,never()).create(any(),any()); verify(staff,never()).update(any(),any());
        verify(staff,never()).status(any(),any(),any()); verify(staff,never()).audit(any(),any(),any(),any(),any(),any());
    }

    static Stream<Arguments> deniedOperations() {
        return Stream.of(Arguments.of("SFM-008","create"),Arguments.of("SFM-024","update"),
            Arguments.of("SFM-031","status"),Arguments.of("SFM-034","assign"),Arguments.of("SFM-042","transfer"));
    }

    @ParameterizedTest(name="{0} | rejects an unauthorized staff operation")
    @MethodSource("deniedOperations")
    void rejectsUnauthorizedOperation(String id,String operation) {
        boolean noPermission=operation.equals("create");
        var actor=actor(noPermission?"RECEPTIONIST":"BRANCH_MANAGER",false);
        UUID target=UUID.fromString("a8f87935-588e-417d-9186-af8cf68cbf04");
        if(operation.equals("update")||operation.equals("status"))existing(target,OTHER);
        var error=assertThrows(AuthFailure.class,()->{
            switch(operation){
                case "create" -> service.create(actor,null);
                case "update" -> service.update(actor,target,null);
                case "status" -> service.status(actor,target,new StatusCommand(false,"Cập nhật tình trạng làm việc",null,0L));
                case "assign","transfer" -> service.assign(actor,EMPLOYEE,new AssignmentCommand(OTHER,"Phân công nhân sự phục vụ cuối tuần",0L),operation.equals("transfer"));
                default -> throw new AssertionError(operation);
            }
        });
        assertEquals(403,error.status());
        assertEquals("Bạn không có quyền thực hiện thao tác đối với hồ sơ nhân viên này.",error.getMessage());
        verify(staff,never()).create(any(),any());verify(staff,never()).update(any(),any());
        verify(staff,never()).assignment(any(),any(),any(),any());verify(staff,never()).status(any(),any(),any());
    }

    @org.junit.jupiter.api.Test @org.junit.jupiter.api.DisplayName("SFM-023 | missing employee cannot be updated")
    void rejectsMissingEmployee() {
        var actor=actor("BRANCH_MANAGER",false);
        UUID missing=UUID.fromString("e8618918-3dd8-3492-86af-1172e6e6aa8a");
        var error=assertThrows(AuthFailure.class,()->service.update(actor,missing,null));
        assertEquals(404,error.status());
        assertEquals("Không tìm thấy hồ sơ nhân viên.",error.getMessage());
        verify(staff,never()).update(any(),any());
    }

    @org.junit.jupiter.api.Test @org.junit.jupiter.api.DisplayName("SFM-029 | resignation precedes employment")
    void rejectsResignationBeforeEmployment() {
        var actor=actor("BRANCH_MANAGER",false);
        existing(EMPLOYEE,BRANCH);
        var error=assertThrows(AuthFailure.class,()->service.status(actor,EMPLOYEE,
            new StatusCommand(false,"Cập nhật tình trạng làm việc",LocalDate.of(2026,9,30),0L)));
        assertEquals("Ngày nghỉ việc phải bằng hoặc sau ngày vào làm.",error.getMessage());
        verify(staff,never()).status(any(),any(),any());
    }

    static Stream<Arguments> invalidAssignments() {
        return Stream.of(
            Arguments.of("SFM-035","cbe332d2-7e26-31cc-a62d-8f005a940357",null,null,false,"Vui lòng bổ sung cơ sở làm việc."),
            Arguments.of("SFM-036","8781460a-8930-39c1-bc5d-187a023f4cce",null,BRANCH,false,"Cơ sở Hoa Bằng hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công."),
            Arguments.of("SFM-039","19ab1b7d-4bff-360c-a143-1b98ed8c4c65",null,OTHER,true,"Nhân viên chưa có cơ sở. Vui lòng gán cơ sở trước."),
            Arguments.of("SFM-040",EMPLOYEE.toString(),BRANCH,BRANCH,true,"Cơ sở mới phải khác cơ sở hiện tại."),
            Arguments.of("SFM-041",EMPLOYEE.toString(),BRANCH,OTHER,true,"Cơ sở Âu Cơ hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công."));
    }

    @ParameterizedTest(name="{0} | validates employee assignment")
    @MethodSource("invalidAssignments")
    void rejectsInvalidAssignment(String id,String employeeValue,UUID previous,UUID next,boolean transfer,String expected) {
        var actor=actor("HEAD_OFFICE_MANAGER",false);
        UUID employee=UUID.fromString(employeeValue);
        existing(employee,previous);
        if(next!=null)when(staff.branchName(next)).thenReturn(next.equals(BRANCH)?"Hoa Bằng":"Âu Cơ");
        var error=assertThrows(AuthFailure.class,()->service.assign(actor,employee,
            new AssignmentCommand(next,"Phân công nhân sự phục vụ cuối tuần",0L),transfer));
        assertEquals(expected,error.getMessage());
        verify(staff,never()).assignment(any(),any(),any(),any());
        verify(staff,never()).moveReceptionAccess(any(),any());
    }
}

