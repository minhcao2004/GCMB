package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.*;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.server.ResponseStatusException;

class EquipmentIncidentContractTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID ASSET=UUID.fromString("10d27c9e-fedb-aefa-d9f0-3d402df0ece7");
    private static final UUID INCIDENT=UUID.fromString("2415459f-9bbf-3536-9064-35127f302e23");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID REPLACEMENT=UUID.fromString("eab3e07a-bcf9-342c-a2bd-896862bdc082");
    private final EquipmentIncidentRepository repository=mock(EquipmentIncidentRepository.class);
    private final EquipmentIncidentService service=new EquipmentIncidentService(repository,null);

    static Stream<Arguments> lists() { return Stream.of(
        Arguments.of("EMM-018","BRANCH_MANAGER","",null,"","REPORTED"),
        Arguments.of("EMM-019","RECEPTIONIST","",null,"","REPORTED"),
        Arguments.of("EMM-020","HEAD_OFFICE_MANAGER","",null,"","REPORTED"),
        Arguments.of("EMM-021","BRANCH_MANAGER"," máy chiếu ","IN_PROGRESS","máy chiếu","IN_PROGRESS"),
        Arguments.of("EMM-022","BRANCH_MANAGER",null,null,"","REPORTED"),
        Arguments.of("EMM-022","BRANCH_MANAGER","   ",null,"","REPORTED")); }

    @ParameterizedTest(name="{0} [{index}]") @MethodSource("lists")
    void readsScopedIncidentProjection(String id,String role,String search,String status,String normalized,String state) {
        var incident=incident(state); var expected=List.of(incident);
        when(repository.incidents(BRANCH,normalized,status==null?"":status)).thenReturn(expected);
        var result=service.incidents(actor(role),BRANCH,search,status);
        assertEquals(expected,result); assertEquals("TS-9-K01-AMTHANH",result.get(0).assetCode());
        assertEquals("K01",result.get(0).roomCode());assertEquals(state,result.get(0).status());
        assertEquals("MEDIUM",result.get(0).severity());assertEquals("NORMAL",result.get(0).priority());
        verify(repository).incidents(BRANCH,normalized,status==null?"":status);verifyNoMoreInteractions(repository);
    }

    static Stream<Arguments> assessments() { return Stream.of(Arguments.of("EMM-026","REPAIR"),Arguments.of("EMM-027","REPLACE")); }
    @ParameterizedTest(name="{0}") @MethodSource("assessments")
    void assessesAndUpdatesAssetAndRoom(String id,String plan) {
        String note="Kiểm tra bộ nguồn và lập phương án xử lý";
        var command=new AssessmentCommand(plan,note,plan.equals("REPLACE")?REPLACEMENT:null,null);
        when(repository.assess(BRANCH,ACTOR,INCIDENT,command)).thenReturn(1);
        service.assess(actor("BRANCH_MANAGER"),BRANCH,INCIDENT,command);
        verify(repository).assess(BRANCH,ACTOR,INCIDENT,command);
        verify(repository).updateAssetForPlan(BRANCH,INCIDENT,plan);
        verify(repository).markRoomMaintenance(BRANCH,ACTOR,INCIDENT,note);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("EMM-028 | NO_ACTION tự hoàn tất báo cáo theo tài liệu triển khai hiện tại")
    void noActionCompletesIncident() {
        String note="Đã kiểm tra, thiết bị hoạt động bình thường";
        var command=new AssessmentCommand("NO_ACTION",note,null,null);
        when(repository.assess(BRANCH,ACTOR,INCIDENT,command)).thenReturn(1);
        service.assess(actor("BRANCH_MANAGER"),BRANCH,INCIDENT,command);
        verify(repository).assess(BRANCH,ACTOR,INCIDENT,command);
        verify(repository).close(BRANCH,ACTOR,INCIDENT,note);
        verify(repository,never()).updateAssetForPlan(any(),any(),any());
        verify(repository,never()).markRoomMaintenance(any(),any(),any(),any());
    }

    static Stream<Arguments> reviews() {return Stream.of(Arguments.of("EMM-036",true),Arguments.of("EMM-037",false));}
    @ParameterizedTest(name="{0}") @MethodSource("reviews")
    void recordsReviewAndAppliesOnlyApprovedPlan(String id,boolean approved) {
        var command=new ReviewCommand(approved,approved?"Đồng ý sửa chữa theo phương án đã đánh giá":"Cần kiểm tra lại nguyên nhân trước khi duyệt");
        when(repository.review(BRANCH,ACTOR,INCIDENT,command)).thenReturn(true);
        when(repository.incidentPlan(BRANCH,INCIDENT)).thenReturn("REPAIR");
        service.review(actor("BRANCH_MANAGER"),BRANCH,INCIDENT,command);
        verify(repository).review(BRANCH,ACTOR,INCIDENT,command);
        if(approved){verify(repository).incidentPlan(BRANCH,INCIDENT);verify(repository).updateAssetForPlan(BRANCH,INCIDENT,"REPAIR");}
        else {verify(repository,never()).incidentPlan(any(),any());verify(repository,never()).updateAssetForPlan(any(),any(),any());}
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("EMM-044 | Danh sách điều chuyển chỉ đọc trong phạm vi cơ sở")
    void readsBranchTransferHistory() {
        var transfer=new TransferView(INCIDENT,ASSET,"TS-9-K01-AMTHANH","Bộ âm thanh",BRANCH,"Hoa Bằng",OTHER,"Âu Cơ",null,null,
            "Điều phối thiết bị dự phòng","HANDED_OVER",OffsetDateTime.parse("2026-11-27T09:00:00+07:00"),LocalDate.of(2026,11,27));
        when(repository.transfers(BRANCH)).thenReturn(List.of(transfer));
        assertEquals(List.of(transfer),service.transfers(actor("BRANCH_MANAGER"),BRANCH));
        verify(repository).transfers(BRANCH);verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("EMM-045 | Quản lý cơ sở xác nhận đóng sự cố NO_ACTION")
    void closesAssessedNoActionIncident() {
        String note="Đã kiểm tra và xác nhận không cần xử lý";
        when(repository.close(BRANCH,ACTOR,INCIDENT,note)).thenReturn(true);
        service.close(actor("BRANCH_MANAGER"),BRANCH,INCIDENT,note);
        verify(repository).close(BRANCH,ACTOR,INCIDENT,note);verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("EMM-002 | Quản lý chuỗi không được tạo báo cáo sự cố theo tài liệu hiện tại")
    void rejectsHeadOfficeIncidentReport() {
        var command=new IncidentCommand(ASSET,"Máy chiếu mất tín hiệu HDMI khi phát phim",false,"MEDIUM","NORMAL",
            LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1),"REPAIR","Trung tâm kỹ thuật Hoa Bằng",null,
            new BigDecimal("100000"),"Kiểm tra dây nguồn và cổng HDMI");
        when(repository.createIncident(BRANCH,ACTOR,"HEAD_OFFICE_MANAGER",command)).thenReturn(INCIDENT);
        var failure=assertThrows(ResponseStatusException.class,()->service.create(actor("HEAD_OFFICE_MANAGER"),BRANCH,command,null));
        assertEquals(403,failure.getStatusCode().value());assertEquals("Bạn không có quyền báo cáo đối với sự cố thiết bị.",failure.getReason());
        verifyNoInteractions(repository);
    }

    @Test @DisplayName("EMM-034 | Quản lý chuỗi không được đánh giá sự cố theo tài liệu hiện tại")
    void rejectsHeadOfficeAssessment() {
        var command=new AssessmentCommand("REPAIR","Kiểm tra bộ nguồn và lập phương án xử lý",null,null);
        when(repository.assess(BRANCH,ACTOR,INCIDENT,command)).thenReturn(1);
        var failure=assertThrows(ResponseStatusException.class,()->service.assess(actor("HEAD_OFFICE_MANAGER"),BRANCH,INCIDENT,command));
        assertEquals(403,failure.getStatusCode().value());assertEquals("Bạn không có quyền đánh giá đối với sự cố thiết bị.",failure.getReason());verifyNoInteractions(repository);
    }

    @Test @DisplayName("EMM-046 | Quản lý chuỗi không được đóng sự cố theo tài liệu hiện tại")
    void rejectsHeadOfficeClosure() {
        String note="Đã kiểm tra và xác nhận không cần xử lý";
        when(repository.close(BRANCH,ACTOR,INCIDENT,note)).thenReturn(true);
        var failure=assertThrows(ResponseStatusException.class,()->service.close(actor("HEAD_OFFICE_MANAGER"),BRANCH,INCIDENT,note));
        assertEquals(403,failure.getStatusCode().value());assertEquals("Bạn không có quyền đóng đối với sự cố thiết bị.",failure.getReason());verifyNoInteractions(repository);
    }

    private Identity actor(String role) { return new Identity(ACTOR,role.equals("HEAD_OFFICE_MANAGER")?"qlcc":role.equals("RECEPTIONIST")?"builanhan":"qlcs.hoabang",role,"/",BRANCH,"Hoa Bằng"); }
    private IncidentView incident(String state) {
        return new IncidentView(INCIDENT,ASSET,"TS-9-K01-AMTHANH","Máy chiếu",BRANCH,"Hoa Bằng",null,"K01","Tầng 1",
            "Máy chiếu mất tín hiệu HDMI khi phát phim",false,state,null,null,null,null,null,null,
            OffsetDateTime.parse("2026-11-27T09:00:00+07:00"),"MEDIUM","NORMAL",LocalDate.of(2026,12,2),
            "Kiểm tra dây nguồn và cổng HDMI",ACTOR,"Bùi Lan Hân",null,null,null,null,null,null,null,null,null,null,null,false,false);
    }
}
