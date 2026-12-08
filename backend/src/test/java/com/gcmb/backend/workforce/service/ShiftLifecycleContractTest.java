package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.workforce.dto.ShiftDtos.*;
import com.gcmb.backend.workforce.repository.ShiftRepository;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class ShiftLifecycleContractTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID EMPLOYEE=UUID.fromString("e86e7b56-0714-0479-0a0e-90298ce6096d");
    private static final UUID REPLACEMENT=UUID.fromString("dc4f798b-387b-30d8-bda5-23b8606bd04a");
    private static final UUID SHIFT=UUID.fromString("4b8ffede-cb09-5cf6-84fb-c783a4e35506");
    private static final UUID ASSIGNMENT=UUID.fromString("cd050ad1-4f2a-3ed0-800b-43825db0dd3d");
    private static final ZoneId ZONE=ZoneId.of("Asia/Ho_Chi_Minh");
    private final ShiftRepository repo=mock(ShiftRepository.class);
    private final AccountRepository accounts=mock(AccountRepository.class);
    private final ShiftService service=new ShiftService(repo,accounts);
    private static LocalDate current(){return LocalDate.now(ZONE).with(DayOfWeek.MONDAY);}
    private static UUID template(int n){return UUID.nameUUIDFromBytes(("shift-template-"+n).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    private static List<Map<String,Object>> templates(){var result=new ArrayList<Map<String,Object>>();int[] minutes={0,420,720,1080,1440};for(int i=0;i<4;i++)result.add(Map.of("id",template(i),"startMinute",minutes[i],"endMinute",minutes[i+1]));return result;}
    private Identity actor(String role,boolean suspended){
        when(repo.actor(ACTOR,role,BRANCH)).thenReturn(true);when(accounts.manages(ACTOR,BRANCH,false)).thenReturn(true);
        var branch=Map.<String,Object>of("name","GenZ Cinema Hoa Bằng","status",suspended?"SUSPENDED":"ACTIVE","timezone",ZONE.toString());
        when(repo.branch(BRANCH,true)).thenReturn(branch);when(repo.branch(BRANCH,false)).thenReturn(branch);
        when(repo.linkedEmployee(ACTOR)).thenReturn(EMPLOYEE);when(repo.templates()).thenReturn(templates());
        return new Identity(ACTOR,role.equals("RECEPTIONIST")?"builanhan":role.equals("HEAD_OFFICE_MANAGER")?"qlcc":"qlcs.hoabang",role,"/",BRANCH,"Hoa Bằng");
    }
    private Map<String,Object> shift(LocalDate date){return new HashMap<>(Map.<String,Object>of("id",SHIFT,"work_date",java.sql.Date.valueOf(date),
        "starts_at",Timestamp.from(date.atTime(7,0).atZone(ZONE).toInstant()),"ends_at",Timestamp.from(date.atTime(12,0).atZone(ZONE).toInstant()),
        "status","OPEN","capacity",3,"version",0L));}
    private void validShift(LocalDate date){when(repo.shift(SHIFT,BRANCH)).thenReturn(shift(date));
        when(repo.belongs(eq(EMPLOYEE),eq(BRANCH),any(),any())).thenReturn(true);when(repo.withinDailyLimit(EMPLOYEE,SHIFT)).thenReturn(true);
        when(repo.assign(eq(SHIFT),any(),eq(ACTOR),any(),nullable(String.class))).thenReturn(ASSIGNMENT);}

    @Test @DisplayName("SHM-001 | Tự đăng ký ca tuần tới, nguồn SELF")
    void registersAvailableShift(){var actor=actor("RECEPTIONIST",false);validShift(current().plusWeeks(1));
        service.register(actor,SHIFT);verify(repo).assign(SHIFT,EMPLOYEE,ACTOR,"SELF",null);
        verify(repo).audit(eq(ACTOR),eq(BRANCH),eq(SHIFT),eq("REGISTER_FOR_SHIFT"),argThat(m->EMPLOYEE.equals(m.get("employeeId"))&&ASSIGNMENT.equals(m.get("assignmentId"))));}

    static Stream<Arguments> registrationErrors(){return Stream.of(
        Arguments.of("SHM-002",2),Arguments.of("SHM-003",3),Arguments.of("SHM-004",4),Arguments.of("SHM-005",5),Arguments.of("SHM-006",6),Arguments.of("SHM-007",7));}
    @ParameterizedTest(name="{0}") @MethodSource("registrationErrors")
    void rejectsIneligibleRegistration(String id,int scenario){var actor=actor(scenario==6?"HEAD_OFFICE_MANAGER":"RECEPTIONIST",scenario==7);
        LocalDate date=current().plusWeeks(scenario==4?2:1);validShift(date);
        if(scenario==2){var row=shift(date);row.put("status","CLOSED");when(repo.shift(SHIFT,BRANCH)).thenReturn(row);}
        if(scenario==3)when(repo.registered(SHIFT)).thenReturn(3L);
        if(scenario==5)when(repo.shift(SHIFT,BRANCH)).thenReturn(null);
        var failure=assertThrows(AuthFailure.class,()->service.register(actor,SHIFT));
        String expected=switch(scenario){case 2,5->"Chỉ có thể đăng ký ca đang mở tại cơ sở được phân công. Vui lòng chọn ca phù hợp.";
            case 3->"Ca 07:00 ngày "+date+" đã đủ người đăng ký. Vui lòng chọn ca khác.";
            case 4->"Chỉ đăng ký ca tuần tới trước 22:00 Chủ nhật.";
            case 6->"Bạn không có quyền thực hiện thao tác đối với lịch ca tại cơ sở này.";
            default->"Cơ sở GenZ Cinema Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.";};
        assertEquals(expected,failure.getMessage());verify(repo,never()).assign(any(),any(),any(),any(),any());}

    static Stream<Arguments> weeks(){return Stream.of(Arguments.of("SHM-008","RECEPTIONIST",0,false),
        Arguments.of("SHM-009","RECEPTIONIST",-1,false),Arguments.of("SHM-009","RECEPTIONIST",0,false),Arguments.of("SHM-009","RECEPTIONIST",1,false),
        Arguments.of("SHM-010","BRANCH_MANAGER",0,false),Arguments.of("SHM-011","BRANCH_MANAGER",-1,false),
        Arguments.of("SHM-012","RECEPTIONIST",0,false),Arguments.of("SHM-013","BRANCH_MANAGER",0,true));}
    @ParameterizedTest(name="{0} [{index}]") @MethodSource("weeks")
    void readsWeekWithoutMutatingSchedule(String id,String role,int offset,boolean suspended){var actor=actor(role,suspended);var monday=current().plusWeeks(offset);
        when(repo.slot(any(),any(),any())).thenReturn(Map.of("id",SHIFT,"version",0L,"capacity",3,"status","OPEN"));
        UUID employee=role.equals("RECEPTIONIST")?EMPLOYEE:null;
        var assignments=id.equals("SHM-011")?List.<Map<String,Object>>of():List.of(Map.<String,Object>of("id",ASSIGNMENT,"employeeId",EMPLOYEE,"status","CONFIRMED"));
        when(repo.assignments(BRANCH,monday,employee)).thenReturn(assignments);
        var result=service.weekly(actor,monday);
        assertEquals(monday.toString(),result.get("week"));assertEquals("GenZ Cinema Hoa Bằng",result.get("branchName"));
        assertEquals(templates(),result.get("templates"));assertEquals(assignments,result.get("assignments"));assertEquals(suspended,result.get("readOnly"));
        if(employee!=null){assertEquals(List.of(),result.get("employees"));assertEquals(List.of(),result.get("history"));verify(repo,never()).history(any(),any());verify(repo,never()).employees(any());}
        verify(repo).assignments(BRANCH,monday,employee);
        verify(repo,never()).publish(any(),any(),any(),any(),any(),anyInt(),any(),any(),any());
        verify(repo,never()).assign(any(),any(),any(),any(),any());}

    static Stream<Arguments> publications(){return Stream.of(Arguments.of("SHM-014",1,3),Arguments.of("SHM-015",4,3),Arguments.of("SHM-016",1,1));}
    @ParameterizedTest(name="{0}") @MethodSource("publications")
    void publishesSelectedFixedSlots(String id,int count,int capacity){var actor=actor("BRANCH_MANAGER",false);LocalDate day=current().plusWeeks(1);
        when(repo.slot(any(),any(),any())).thenReturn(null);
        var slots=new ArrayList<Slot>();for(int i=0;i<count;i++)slots.add(new Slot(day,template(count==1?1:i),capacity,true,null));
        if(id.equals("SHM-016")) {
            var failure=assertThrows(AuthFailure.class,()->service.publish(actor,new Availability(slots)));
            assertEquals(400,failure.status());
            assertEquals("Mỗi ca làm việc có sức chứa 3 nhân viên.",failure.getMessage());
            verify(repo,never()).publish(any(),any(),any(),any(),any(),anyInt(),any(),any(),any());
            verify(repo,never()).audit(any(),any(),any(),anyString(),any());
            return;
        }
        when(repo.publish(any(),any(),any(),any(),any(),anyInt(),any(),any(),any())).thenReturn(SHIFT);
        assertDoesNotThrow(()->service.publish(actor,new Availability(slots)));
        for(var slot:slots){var t=templates().stream().filter(m->m.get("id").equals(slot.templateId())).findFirst().orElseThrow();
            verify(repo).publish(BRANCH,slot.templateId(),day,day.atStartOfDay(ZONE).plusMinutes((int)t.get("startMinute")).toInstant(),
                day.atStartOfDay(ZONE).plusMinutes((int)t.get("endMinute")).toInstant(),capacity,"OPEN",ACTOR,null);}
        verify(repo,times(count)).audit(eq(ACTOR),eq(BRANCH),eq(SHIFT),anyString(),any());}

    @Test @DisplayName("SHM-020 | Một yêu cầu không được trộn hai tuần và không lưu một phần")
    void rejectsMixedWeeks(){var actor=actor("BRANCH_MANAGER",false);LocalDate day=current().plusWeeks(1);
        when(repo.slot(any(),any(),any())).thenReturn(null);
        var input=new Availability(List.of(new Slot(day,template(1),3,true,null),new Slot(day.plusWeeks(1),template(1),3,true,null)));
        when(repo.publish(any(),any(),any(),any(),any(),anyInt(),any(),any(),any())).thenReturn(SHIFT);
        var failure=assertThrows(AuthFailure.class,()->service.publish(actor,input));
        assertEquals("Các ca trong một lần lưu phải thuộc cùng một tuần.",failure.getMessage());
        // Persistence rollback belongs to the transactional repository integration check.
        verify(repo,never()).publish(eq(BRANCH),any(),eq(day.plusWeeks(1)),any(),any(),anyInt(),any(),any(),any());}

    @Test @DisplayName("SHM-024 | Quản lý bổ sung lễ tân vào ca còn chỗ")
    void assignsEmployeeIntoAvailableSlot(){var actor=actor("BRANCH_MANAGER",false);validShift(current().plusWeeks(1));
        service.assignEmpty(actor,SHIFT,EMPLOYEE);verify(repo).assign(SHIFT,EMPLOYEE,ACTOR,"MANAGER","Bổ sung nhân viên cho ca còn chỗ");
        verify(repo).audit(eq(ACTOR),eq(BRANCH),eq(SHIFT),eq("ASSIGN_EMPTY_SHIFT"),any());verify(repo,never()).cancel(any(),any());}

    static Stream<Arguments> replacements(){return Stream.of(Arguments.of("SHM-025",25),Arguments.of("SHM-026",26),Arguments.of("SHM-027",27),Arguments.of("SHM-028",28),Arguments.of("SHM-029",29),Arguments.of("SHM-030",30));}
    @ParameterizedTest(name="{0}") @MethodSource("replacements")
    void replacesOnlyEligibleEmployee(String id,int scenario){var actor=actor("BRANCH_MANAGER",false);LocalDate day=scenario==28?LocalDate.now(ZONE).minusDays(1):current().plusWeeks(1);validShift(day);
        when(repo.assignment(ASSIGNMENT,BRANCH)).thenReturn(Map.of("status","CONFIRMED","shift_id",SHIFT,"employee_id",EMPLOYEE));
        when(repo.belongs(eq(REPLACEMENT),eq(BRANCH),any(),any())).thenReturn(scenario!=30);when(repo.withinDailyLimit(REPLACEMENT,SHIFT)).thenReturn(true);
        if(scenario==29)when(repo.attended(ASSIGNMENT)).thenReturn(true);
        String reason="Điều phối nhân sự theo lịch cơ sở";var input=new Replacement(scenario==26?null:scenario==27?EMPLOYEE:REPLACEMENT,reason,0L);
        if(scenario==25){service.replace(actor,ASSIGNMENT,input);var order=inOrder(repo);order.verify(repo).cancel(ASSIGNMENT,reason);order.verify(repo).assign(SHIFT,REPLACEMENT,ACTOR,"MANAGER",reason);
            verify(repo).audit(eq(ACTOR),eq(BRANCH),eq(SHIFT),anyString(),any());}
        else {var failure=assertThrows(AuthFailure.class,()->service.replace(actor,ASSIGNMENT,input));String expected=switch(scenario){case 26->"Vui lòng bổ sung nhân viên làm thay.";case 27->"Nhân viên làm thay phải khác người hiện tại.";case 28->"Ca đã kết thúc, không thể thay nhân viên.";case 29->"Ca thuộc kỳ công đã chốt hoặc đã có chấm công. Không thể thay đổi lịch này.";default->"Vui lòng chọn lễ tân đang hoạt động và được phân công tại cơ sở của ca.";};
            assertEquals(expected,failure.getMessage());verify(repo,never()).cancel(any(),any());verify(repo,never()).assign(any(),any(),any(),any(),any());}}
}
