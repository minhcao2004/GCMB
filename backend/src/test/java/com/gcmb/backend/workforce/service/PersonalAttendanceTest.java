package com.gcmb.backend.workforce.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.workforce.repository.*;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class PersonalAttendanceTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID EMPLOYEE=UUID.fromString("e86e7b56-0714-0479-0a0e-90298ce6096d");
    private static final UUID USER=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private final AttendanceRepository attendance=mock(AttendanceRepository.class);
    private final ShiftRepository shifts=mock(ShiftRepository.class);
    private final ShiftService scope=mock(ShiftService.class);
    private final AttendanceService service=new AttendanceService(attendance,shifts,scope);

    static java.util.stream.Stream<Arguments> personalCases() {
        return java.util.stream.Stream.of(
            Arguments.of("SHM-051","2026-11",false,false,false),
            Arguments.of("SHM-052","2026-10",true,false,false),
            Arguments.of("SHM-053",null,true,false,false),
            Arguments.of("SHM-054","2026-11",false,false,true),
            Arguments.of("SHM-056","2026-11",false,true,false),
            Arguments.of("SHM-060","2026-11",false,false,false));
    }

    @ParameterizedTest(name="{0} | công cá nhân đúng hồ sơ và chỉ đọc")
    @MethodSource("personalCases")
    void returnsLinkedEmployeeAttendance(String id,String value,boolean empty,boolean suspended,boolean transferred) {
        UUID current=transferred?OTHER:BRANCH;
        var actor=new Identity(USER,"builanhan","RECEPTIONIST","/le-tan",current,transferred?"Âu Cơ":"Hoa Bằng");
        var branch=Map.<String,Object>of("name",transferred?"Âu Cơ":"Hoa Bằng","timezone","Asia/Ho_Chi_Minh","status",suspended?"SUSPENDED":"ACTIVE");
        when(scope.scope(actor,false,false)).thenReturn(branch);
        when(shifts.linkedEmployee(USER)).thenReturn(EMPLOYEE);
        YearMonth month=value==null?YearMonth.now(ZoneId.of("Asia/Ho_Chi_Minh")):YearMonth.parse(value);
        var rows=new ArrayList<Map<String,Object>>();
        if(!empty) {
            var start=Timestamp.from(LocalDate.of(2026,11,26).atTime(7,0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());
            var end=Timestamp.from(LocalDate.of(2026,11,26).atTime(12,0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant());
            var row=new HashMap<String,Object>();
            row.put("employeeId",EMPLOYEE);row.put("branchId",BRANCH);row.put("attendanceId",UUID.fromString("71f5fbc7-6cb5-349f-8824-6130a414f805"));
            row.put("status","WORKED");row.put("startsAt",start);row.put("endsAt",end);
            row.put("actualIn",start);row.put("actualOut",end);row.put("workedMinutes",300);row.put("breakMinutes",0);
            rows.add(row);
        }
        when(attendance.personalRows(EMPLOYEE,month.atDay(1),month.plusMonths(1).atDay(1))).thenReturn(rows);

        var actual=service.personal(actor,value);

        assertEquals(month.toString(),actual.get("month"));
        assertEquals(true,actual.get("readOnly"));
        assertEquals(empty?0L:300L,actual.get("workedMinutes"));
        assertEquals(empty?0:1,actual.get("assignmentCount"));
        assertEquals(0L,actual.get("missing"));
        assertSame(rows,actual.get("rows"));
        verify(attendance).personalRows(EMPLOYEE,month.atDay(1),month.plusMonths(1).atDay(1));
        verifyNoMoreInteractions(attendance);
        if(!empty) {
            assertEquals(EMPLOYEE,rows.get(0).get("employeeId"));
            assertEquals(BRANCH,rows.get(0).get("branchId"));
        }
    }

    @org.junit.jupiter.api.Test @org.junit.jupiter.api.DisplayName("SHM-055 | quản lý không xem công cá nhân lễ tân")
    void rejectsOtherRole() {
        var actor=new Identity(USER,"qlcs.hoabang","BRANCH_MANAGER","/",BRANCH,"Hoa Bằng");
        var failure=assertThrows(AuthFailure.class,()->service.personal(actor,"2026-11"));
        assertEquals(403,failure.status());
        assertEquals("Bạn không có quyền xem đối với công cá nhân.",failure.getMessage());
        verifyNoInteractions(attendance,shifts,scope);
    }
}

