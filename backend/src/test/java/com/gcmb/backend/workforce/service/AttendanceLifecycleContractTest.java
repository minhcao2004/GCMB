package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.workforce.dto.AttendanceDtos.*;
import com.gcmb.backend.workforce.repository.AttendanceRepository;
import com.gcmb.backend.workforce.repository.ShiftRepository;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

class AttendanceLifecycleContractTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID EMPLOYEE=UUID.fromString("e86e7b56-0714-0479-0a0e-90298ce6096d");
    private static final UUID ASSIGNMENT=UUID.fromString("9da36a20-989f-3a2b-99e7-ac7528b70967");
    private static final UUID PERIOD=UUID.fromString("4f7286e6-e275-47ab-aac0-448e3b4c539c");
    private static final UUID ATTENDANCE=UUID.fromString("31098528-5380-4f92-8bf4-7c57f17c6cbe");
    private static final UUID SHIFT=UUID.fromString("4b8ffede-cb09-5cf6-84fb-c783a4e35506");
    private static final ZoneId ZONE=ZoneId.of("Asia/Ho_Chi_Minh");
    private static final LocalDate DAY=LocalDate.of(2026,11,26);
    private final AttendanceRepository repo=mock(AttendanceRepository.class);
    private final ShiftRepository shifts=mock(ShiftRepository.class);
    private final ShiftService scope=mock(ShiftService.class);
    private final AttendanceService service=new AttendanceService(repo,shifts,scope);
    private final Identity actor=new Identity(ACTOR,"qlcs.hoabang","BRANCH_MANAGER","/",BRANCH,"Hoa Bằng");
    private Map<String,Object> branch(boolean suspended){return Map.of("name","GenZ Cinema Hoa Bằng","timezone",ZONE.toString(),"status",suspended?"SUSPENDED":"ACTIVE");}
    private void allowed(boolean suspended){when(scope.scope(actor,false,true)).thenReturn(branch(suspended));when(scope.scope(actor,true,true)).thenReturn(branch(suspended));}
    private Map<String,Object> period(String status){return new HashMap<>(Map.of("id",PERIOD,"status",status,"version",0L));}
    private Map<String,Object> row(LocalDate date,int start,int end,boolean marked){var r=new HashMap<String,Object>();
        r.put("assignmentId",ASSIGNMENT);r.put("shiftId",SHIFT);r.put("employeeId",EMPLOYEE);r.put("code","NV09007");r.put("fullName","Bùi Lan Hân");
        r.put("workDate",date.toString());r.put("startsAt",Timestamp.from(date.atStartOfDay(ZONE).plusMinutes(start).toInstant()));
        r.put("endsAt",Timestamp.from(date.atStartOfDay(ZONE).plusMinutes(end).toInstant()));r.put("periodStatus","OPEN");r.put("version",0L);
        r.put("attendanceId",marked?ATTENDANCE:null);r.put("status",marked?"WORKED":null);r.put("workedMinutes",marked?end-start:0);
        r.put("breakMinutes",0);r.put("openIssues",0);r.put("actualIn",marked?r.get("startsAt"):null);r.put("actualOut",marked?r.get("endsAt"):null);return r;}

    static Stream<Arguments> records(){return Stream.of(Arguments.of("SHM-032",32),Arguments.of("SHM-033",33),Arguments.of("SHM-034",34),Arguments.of("SHM-035",35),Arguments.of("SHM-036",36),Arguments.of("SHM-037",37),Arguments.of("SHM-038",38));}
    @ParameterizedTest(name="{0}") @MethodSource("records")
    void recordsOnlyValidAttendance(String id,int scenario){allowed(false);LocalDate date=scenario==36?LocalDate.now(ZONE).plusDays(1):DAY;
        int start=scenario==33?1080:420,end=scenario==33?1440:720;var record=row(date,start,end,false);
        if(scenario==37)record.put("periodStatus","CLOSED");when(repo.row(BRANCH,ASSIGNMENT)).thenReturn(scenario==38?null:record);
        when(repo.ensurePeriod(BRANCH,date.withDayOfMonth(1))).thenReturn(period("OPEN"));when(repo.save(any(),any(),any(),nullable(Instant.class),nullable(Instant.class),anyInt(),any(),any(),any())).thenReturn(ATTENDANCE);
        String status=scenario==35?null:scenario==34?"ABSENT":"WORKED",note=scenario==34?"Nghỉ ốm có thông báo":"Đã làm đủ thời gian ca";
        var command=new RecordCommand(status,null,null,note,null,0L,List.of(),"");
        if(scenario<=34){service.record(actor,ASSIGNMENT,command);Instant in=scenario==34?null:((Timestamp)record.get("startsAt")).toInstant(),out=scenario==34?null:((Timestamp)record.get("endsAt")).toInstant();
            verify(repo).save(ASSIGNMENT,PERIOD,status,in,out,scenario==34?0:end-start,note,null,ACTOR);verify(repo).changed(PERIOD);
            verify(repo).audit(eq(ACTOR),eq(BRANCH),eq(ATTENDANCE),eq("RECORD_DAILY_ATTENDANCE"),eq(record),argThat(value->value instanceof Map<?,?> m&&Objects.equals(m.get("workedMinutes"),scenario==34?0:end-start)&&status.equals(m.get("status"))));}
        else {var failure=assertThrows(AuthFailure.class,()->service.record(actor,ASSIGNMENT,command));assertEquals(switch(scenario){case 35->"Vui lòng bổ sung tình trạng chấm công.";case 36->"Chưa đến giờ bắt đầu ca, chưa thể chấm công.";case 37->"Công tháng 11/2026 đã được chốt nên không thể sửa trực tiếp bản ghi chấm công này.";default->"Không tìm thấy phân ca tại cơ sở đang quản lý.";},failure.getMessage());
            verify(repo,never()).save(any(),any(),any(),nullable(Instant.class),nullable(Instant.class),anyInt(),any(),any(),any());}}

    static Stream<Arguments> reads(){return Stream.of(Arguments.of("SHM-040",40),Arguments.of("SHM-041",41),Arguments.of("SHM-042",42),Arguments.of("SHM-043",43));}
    @ParameterizedTest(name="{0}") @MethodSource("reads")
    void readsDailyAndMonthlyAttendanceWithoutWrites(String id,int scenario){allowed(scenario==43);boolean monthly=scenario==41||scenario==59;LocalDate date=scenario==42?LocalDate.of(2026,11,17):DAY;
        var data=new ArrayList<Map<String,Object>>();if(scenario!=42){data.add(row(DAY,420,720,true));if(monthly){var missing=row(DAY.plusDays(1),720,1080,false);missing.put("assignmentId",UUID.fromString("4e9f09b4-626b-3e6a-be02-2a96aea0a21d"));data.add(missing);}}
        when(repo.rows(BRANCH,monthly?DAY.withDayOfMonth(1):date,monthly?DAY.withDayOfMonth(1).plusMonths(1):date.plusDays(1))).thenReturn(data);
        var result=monthly?service.monthly(actor,"2026-11"):service.daily(actor,date);
        assertEquals(data,result.get("rows"));assertEquals(scenario==43,result.get("readOnly"));
        if(monthly){assertEquals(300L,result.get("workedMinutes"));assertEquals(1L,result.get("missing"));assertEquals(2,result.get("assignmentCount"));}
        else if(scenario!=42){assertEquals(300,((List<Map<String,Object>>)result.get("rows")).get(0).get("workedMinutes"));}
        verify(repo,never()).ensurePeriod(any(),any());verify(repo,never()).changed(any());verify(repo,never()).close(any(),any());verify(repo,never()).closeEmployee(any(),any(),any(),any());}

    static Stream<Arguments> closings(){return Stream.of(Arguments.of("SHM-045",45),Arguments.of("SHM-046",46),Arguments.of("SHM-047",47),Arguments.of("SHM-048",48),Arguments.of("SHM-049",49),Arguments.of("SHM-057",57));}
    @ParameterizedTest(name="{0}") @MethodSource("closings")
    void closesOnlyCompleteAndConfirmedEmployeeAttendance(String id,int scenario){allowed(false);YearMonth month=scenario==45?YearMonth.of(2026,10):scenario==57?YearMonth.now(ZONE):YearMonth.of(2026,11);
        LocalDate date=scenario==57?LocalDate.now(ZONE).minusDays(LocalDate.now(ZONE).getDayOfMonth()==1?0:1):month.atDay(26);var completed=row(date,420,scenario==57?1080:720,scenario!=46);
        if(scenario==47)completed.put("workedMinutes",0);var rows=new ArrayList<Map<String,Object>>();rows.add(completed);
        UUID futureAssignment=UUID.fromString("b524f1cf-8148-468b-a435-523402f90352");if(scenario==57){var future=row(LocalDate.now(ZONE).plusDays(1),420,720,false);future.put("assignmentId",futureAssignment);rows.add(future);}
        var period=period(scenario==49?"CLOSED":"OPEN");when(repo.period(BRANCH,month.atDay(1),false)).thenReturn(period);when(repo.period(BRANCH,month.atDay(1),true)).thenReturn(period);
        when(repo.ensurePeriod(BRANCH,month.atDay(1))).thenReturn(period);when(repo.rows(BRANCH,month.atDay(1),month.plusMonths(1).atDay(1))).thenReturn(rows);
        String revision=(String)service.monthly(actor,month.toString()).get("revision");var command=new CloseCommand(revision,scenario!=48,List.of(EMPLOYEE));
        if(scenario==45||scenario==57){service.close(actor,month.toString(),command);verify(repo).closeEmployee(eq(PERIOD),eq(EMPLOYEE),eq(ACTOR),argThat(value->value instanceof List<?> snapshot&&snapshot.size()==1&&snapshot.get(0) instanceof Map<?,?> entry&&entry.get("workedMinutes").equals(scenario==57?660:300)));
            verify(repo).changed(PERIOD);verify(repo).audit(eq(ACTOR),eq(BRANCH),eq(PERIOD),eq("CLOSE_EMPLOYEE_MONTHLY_ATTENDANCE"),eq(period),any());
            if(scenario==45)verify(repo).close(PERIOD,ACTOR);else{verify(repo,never()).close(any(),any());verify(shifts).cancel(futureAssignment,"Hủy do nhân viên đã chốt công sớm trong tháng.");}}
        else {var failure=assertThrows(AuthFailure.class,()->service.close(actor,month.toString(),command));assertEquals(switch(scenario){case 46->"Bùi Lan Hân: Còn ca chưa chấm công.";case 47->"Bùi Lan Hân: Còn bản ghi công chưa đúng.";case 48->"Vui lòng xác nhận đã kiểm tra công của các nhân viên được chọn.";default->"Công tháng 11/2026 đã được chốt nên không thể sửa trực tiếp bản ghi chấm công này.";},failure.getMessage());
            verify(repo,never()).closeEmployee(any(),any(),any(),any());verify(repo,never()).close(any(),any());}}
}
