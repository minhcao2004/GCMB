package com.gcmb.backend.workforce.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.workforce.dto.ShiftDtos.*;
import com.gcmb.backend.workforce.repository.*;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class ShiftValidationTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID TEMPLATE=UUID.fromString("1523a692-503a-41ba-823c-ab0b8a0afcc8");
    private static final UUID SHIFT=UUID.fromString("be774186-401d-4c74-91c3-fd1dfd380773");
    private final ShiftRepository shifts=mock(ShiftRepository.class);
    private final AccountRepository accounts=mock(AccountRepository.class);
    private final ShiftService service=new ShiftService(shifts,accounts);
    private static LocalDate nextMonday(){
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(1);
    }
    private Identity actor(String role,boolean suspended) {
        when(shifts.actor(ACTOR,role,BRANCH)).thenReturn(true);
        when(accounts.manages(ACTOR,BRANCH,false)).thenReturn(true);
        when(shifts.branch(BRANCH,true)).thenReturn(Map.of("name","GenZ Cinema Hoa Bằng","timezone","Asia/Ho_Chi_Minh","status",suspended?"SUSPENDED":"ACTIVE"));
        return new Identity(ACTOR,role.equals("BRANCH_MANAGER")?"qlcs.hoabang":"builanhan",role,"/",BRANCH,"Hoa Bằng");
    }
    static Stream<Arguments> invalidPublications(){
        return Stream.of(
            Arguments.of("SHM-017",new Availability(List.of()),"Vui lòng bổ sung các ca cần công bố."),
            Arguments.of("SHM-018",new Availability(List.of(new Slot(nextMonday(),null,3,true,0L))),"Vui lòng bổ sung ngày và ca làm việc hợp lệ."),
            Arguments.of("SHM-019",new Availability(List.of(new Slot(nextMonday(),TEMPLATE,0,true,0L))),"Số chỗ phải là số nguyên lớn hơn 0."),
            Arguments.of("SHM-021",new Availability(List.of(new Slot(nextMonday(),TEMPLATE,1,true,0L))),"Ca này đã có 2 người đăng ký. Số chỗ không được nhỏ hơn 2."),
            Arguments.of("SHM-022",new Availability(List.of(new Slot(nextMonday(),TEMPLATE,3,true,0L))),"Ca thuộc kỳ công đã chốt hoặc đã có chấm công. Không thể thay đổi lịch này."));
    }
    @ParameterizedTest(name="{0} | kiểm tra lịch trước khi ghi")
    @MethodSource("invalidPublications")
    void rejectsInvalidPublication(String id,Availability input,String expected){
        var manager=actor("BRANCH_MANAGER",false);
        when(shifts.templates()).thenReturn(List.of(Map.of("id",TEMPLATE,"startMinute",420,"endMinute",720)));
        when(shifts.slot(BRANCH,TEMPLATE,nextMonday())).thenReturn(Map.of("id",SHIFT,"version",0L,"capacity",3));
        when(shifts.registered(SHIFT)).thenReturn(id.equals("SHM-021")?2L:0L);
        when(shifts.closedPeriod(BRANCH,nextMonday())).thenReturn(id.equals("SHM-022"));
        var error=assertThrows(AuthFailure.class,()->service.publish(manager,input));
        assertEquals(expected,error.getMessage());
        verify(shifts,never()).publish(any(),any(),any(),any(),any(),anyInt(),any(),any(),any());
    }

    static Stream<Arguments> publicationRoles(){
        return Stream.of(Arguments.of("SHM-023","RECEPTIONIST",false),
            Arguments.of("SHM-023","BRANCH_MANAGER",true));
    }
    @ParameterizedTest(name="{0} | quyền công bố {1} suspended={2}")
    @MethodSource("publicationRoles")
    void rejectsUnauthorizedPublication(String id,String role,boolean suspended){
        var actor=actor(role,suspended);
        var error=assertThrows(AuthFailure.class,()->service.publish(actor,new Availability(List.of(new Slot(nextMonday(),TEMPLATE,3,true,0L)))));
        assertEquals(403,error.status());
        assertEquals(suspended?"Cơ sở GenZ Cinema Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.":"Bạn không có quyền thực hiện thao tác đối với lịch ca tại cơ sở này.",error.getMessage());
        verify(shifts,never()).publish(any(),any(),any(),any(),any(),anyInt(),any(),any(),any());
    }

    static Stream<Arguments> deniedAttendanceActions(){
        return Stream.of(Arguments.of("SHM-039","record"),Arguments.of("SHM-044","daily"),Arguments.of("SHM-050","close"));
    }
    @ParameterizedTest(name="{0} | lễ tân không quản trị công")
    @MethodSource("deniedAttendanceActions")
    void rejectsReceptionistAttendanceMutation(String id,String operation){
        var attendance=mock(AttendanceRepository.class);
        var attendanceService=new AttendanceService(attendance,shifts,service);
        var receptionist=actor("RECEPTIONIST",false);
        var error=assertThrows(AuthFailure.class,()->{
            switch(operation){
                case "record" -> attendanceService.record(receptionist,UUID.fromString("f51f084e-da6b-33b2-88f3-b79367632ea8"),null);
                case "daily" -> attendanceService.daily(receptionist,LocalDate.of(2026,11,26));
                case "close" -> attendanceService.close(receptionist,"2026-11",null);
                default -> throw new AssertionError(operation);
            }
        });
        assertEquals(403,error.status());
        assertEquals("Bạn không có quyền thực hiện thao tác đối với lịch ca tại cơ sở này.",error.getMessage());
        verifyNoInteractions(attendance);
    }

    @Test @DisplayName("SHM-031 | lễ tân không được thay người")
    void rejectsReceptionistReplacement(){
        var receptionist=actor("RECEPTIONIST",false);
        var error=assertThrows(AuthFailure.class,()->service.replace(receptionist,
            UUID.fromString("ffa032dc-e169-33a3-ab0d-5f3d35e465c0"),
            new Replacement(UUID.fromString("2431f14a-6dd3-31b5-b0ca-708beb6455e2"),"Điều phối lễ tân làm thay trong ca",0L)));
        assertEquals(403,error.status());
        assertEquals("Bạn không có quyền thực hiện thao tác đối với lịch ca tại cơ sở này.",error.getMessage());
    }
}

