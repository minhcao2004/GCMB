package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.AssessmentCommand;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.AssessmentPlanningDetails;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.IncidentCommand;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.RepairCommand;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.ReviewCommand;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class EquipmentIncidentServiceTest {
    private static final UUID HOA_BANG = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID AU_CO = UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID PROJECTOR_K01 = UUID.fromString("10d27c9e-fedb-aefa-d9f0-3d402df0ece7");
    private static final UUID INCIDENT_ID = UUID.fromString("6da06319-e691-3f11-a09a-cfc41cfee6bd");
    private final UUID branchId = UUID.randomUUID();
    private final UUID assetId = UUID.randomUUID();
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final EquipmentIncidentService service = new EquipmentIncidentService(new EquipmentIncidentRepository(jdbc), null);

    @Test
    @DisplayName("EMM-001 | Báo máy chiếu nhấp nháy, phòng vẫn sử dụng được")
    void createRepairReportWithUsableRoom() {
        var repository = mock(EquipmentIncidentRepository.class);
        var incidentService = new EquipmentIncidentService(repository, null);
        var manager = new Identity(INCIDENT_ID, "qlcs.hoabang", "BRANCH_MANAGER", "/", HOA_BANG, "Hoa Bằng");
        var command = new IncidentCommand(PROJECTOR_K01, "Hình chiếu nhấp nháy sau 15 phút hoạt động", false,
            "MEDIUM", "NORMAL", today().plusDays(1), "REPAIR", "Trung tâm kỹ thuật Hoa Bằng", null,
            new BigDecimal("100000"), "Kiểm tra dây nguồn và cổng HDMI");
        when(repository.createIncident(HOA_BANG, manager.id(), manager.role(), command)).thenReturn(INCIDENT_ID);

        assertEquals(INCIDENT_ID, incidentService.create(manager, HOA_BANG, command, null));

        verify(repository).createIncident(HOA_BANG, manager.id(), manager.role(), command);
        verify(repository).updateAssetForPlan(HOA_BANG, INCIDENT_ID, "REPAIR");
        verify(repository, never()).markRoomMaintenance(eq(HOA_BANG), eq(manager.id()), eq(INCIDENT_ID), anyString());
    }

    @Test
    @DisplayName("EMM-005 | Lễ tân Hoa Bằng không thể báo sự cố tại Âu Cơ")
    void rejectsReportOutsideAssignedBranch() {
        var receptionist = new Identity(INCIDENT_ID, "builanhan", "RECEPTIONIST", "/", HOA_BANG, "Hoa Bằng");
        var command = reportInput(PROJECTOR_K01, "Máy chiếu bị chập chờn UT", LocalDate.of(2026, 11, 28));

        var failure = assertThrows(ResponseStatusException.class, () -> service.create(receptionist, AU_CO, command, null));

        assertEquals(HttpStatus.FORBIDDEN, failure.getStatusCode());
        assertEquals("Bạn không có quyền báo cáo đối với sự cố thiết bị.", failure.getReason());
        verifyNoInteractions(jdbc);
    }

    @ParameterizedTest(name = "{0} | Thiếu {1}")
    @CsvSource({
        "EMM-006,thông tin báo cáo sự cố,Vui lòng bổ sung thông tin báo cáo sự cố.",
        "EMM-007,thiết bị,Vui lòng bổ sung thiết bị.",
        "EMM-008,mô tả sự cố,Vui lòng bổ sung mô tả sự cố.",
        "EMM-009,ngày dự kiến hoàn thành,Vui lòng bổ sung ngày dự kiến hoàn thành."
    })
    void rejectsReportWithMissingFields(String id, String field, String expected) {
        var manager = new Identity(INCIDENT_ID, "qlcs.hoabang", "BRANCH_MANAGER", "/", HOA_BANG, "Hoa Bằng");
        var command = switch (id) {
            case "EMM-006" -> null;
            case "EMM-007" -> reportInput(null, "Máy chiếu bị chập chờn UT", LocalDate.of(2026, 11, 28));
            case "EMM-008" -> reportInput(PROJECTOR_K01, "   ", LocalDate.of(2026, 11, 28));
            case "EMM-009" -> reportInput(PROJECTOR_K01, "Máy chiếu bị chập chờn UT", null);
            default -> throw new IllegalArgumentException(field);
        };

        var failure = assertThrows(ResponseStatusException.class, () -> service.create(manager, HOA_BANG, command, null));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(expected, failure.getReason());
        verifyNoInteractions(jdbc);
    }

    private IncidentCommand reportInput(UUID asset, String description, LocalDate expectedDate) {
        return new IncidentCommand(asset, description, false, "MEDIUM", "NORMAL", expectedDate, "REPAIR",
            "Đơn vị sửa chữa UT", null, new BigDecimal("100000"), "Kiểm tra dây nguồn UT");
    }

    @Test
    void receptionStoresReportAndProgressWithoutPlanningFields() {
        Identity actor = actor("RECEPTIONIST");
        UUID incidentId = UUID.randomUUID();
        when(jdbc.queryForObject(anyString(), eq(UUID.class), eq(actor.id()), eq("Máy chiếu mất tín hiệu"),
            eq(false), eq("WAITING_APPROVAL"), eq("MEDIUM"), eq("NORMAL"), isNull(), isNull(),
            isNull(), isNull(), isNull(), isNull(), eq(false), eq(assetId), eq(branchId))).thenReturn(incidentId);

        assertEquals(incidentId, service.create(actor, null, command(null), null));
        verify(jdbc).update(anyString(), eq(incidentId), eq(actor.id()), eq("WAITING_APPROVAL"),
            eq("Máy chiếu mất tín hiệu"), isNull());
    }

    @Test
    void managerReportStillRequiresExpectedDateAndProvider() {
        Identity actor = actor("BRANCH_MANAGER");

        var missingDate = assertThrows(ResponseStatusException.class, () -> service.create(actor, null, command(null), null));
        var managerCommand = new IncidentCommand(assetId, "Máy chiếu mất tín hiệu", false, "MEDIUM", "NORMAL",
            today().plusDays(4), "REPAIR", null, null, null, null);
        var missingProvider = assertThrows(ResponseStatusException.class, () -> service.create(actor, null, managerCommand, null));

        assertEquals(HttpStatus.BAD_REQUEST, missingDate.getStatusCode());
        assertEquals("Vui lòng bổ sung ngày dự kiến hoàn thành.", missingDate.getReason());
        assertEquals(HttpStatus.BAD_REQUEST, missingProvider.getStatusCode());
        assertEquals("Vui lòng bổ sung đơn vị sửa chữa/thay thế.", missingProvider.getReason());
    }

    @Test
    void approvalWithoutNoteLogsTheDecisionAndLeavesUnplannedEquipmentForAssessment() {
        Identity actor = actor("BRANCH_MANAGER");
        UUID incidentId = UUID.randomUUID();
        when(jdbc.update(anyString(), eq("IN_PROGRESS"), eq(actor.id()), isNull(), eq(incidentId), eq(branchId)))
            .thenReturn(1);

        service.review(actor, null, incidentId, new ReviewCommand(true, null));

        verify(jdbc).update(anyString(), eq(actor.id()), eq("Đã duyệt báo cáo sự cố."), eq(incidentId));
        verify(jdbc, never()).update(anyString(), eq("BROKEN"), eq(incidentId), eq(branchId));
        verify(jdbc, never()).update(anyString(), eq("REPAIRING"), eq(incidentId), eq(branchId));
    }

    @Test
    void rejectionRequiresAReason() {
        var error = assertThrows(ResponseStatusException.class,
            () -> service.review(actor("BRANCH_MANAGER"), null, UUID.randomUUID(), new ReviewCommand(false, "  ")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Vui lòng bổ sung lý do từ chối.", error.getReason());
    }

    @Test
    void assessmentStoresPlanFieldsWithAnExactCost() {
        Identity actor = actor("BRANCH_MANAGER");
        UUID incidentId = UUID.randomUUID();
        LocalDate due = today().plusDays(5);
        BigDecimal cost = new BigDecimal("999999999999999999");
        var mapper = new ObjectMapper();
        var assessment = mapper.readValue("""
            {"plan":"REPAIR","note":"Kiểm tra thiết bị","planningDetails":{
                "serviceProvider":"  Điện máy A  ","expectedCompletionOn":"%s","estimatedCost":"999999999999999999"
            }}
            """.formatted(due), AssessmentCommand.class);
        when(jdbc.update(anyString(), eq("REPAIR"), eq("Kiểm tra thiết bị"), isNull(), eq(actor.id()),
            eq(true), eq("Điện máy A"), eq(true), eq(due), eq(true), eq(cost),
            eq(incidentId), eq(branchId), eq("REPAIR"), isNull(), eq(actor.id()))).thenReturn(1);

        service.assess(actor, null, incidentId, assessment);

        verify(jdbc).update(anyString(), eq("REPAIRING"), eq(incidentId), eq(branchId));
        assertEquals("999999999999999999", mapper.readTree(mapper.writeValueAsString(assessment.planningDetails()))
            .get("estimatedCost").stringValue());
    }

    @Test
    void assessmentRejectsFractionalEstimatedCost() {
        var assessment = new AssessmentCommand("REPAIR", "Kiểm tra thiết bị", null,
            new AssessmentPlanningDetails(null, null, new BigDecimal("12500.50")));

        var error = assertThrows(ResponseStatusException.class,
            () -> service.assess(actor("BRANCH_MANAGER"), null, UUID.randomUUID(), assessment));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }

    @Test
    void rejectsPastPlansAndFutureRepairDates() {
        var assessment = new AssessmentCommand("REPAIR", "Kiểm tra thiết bị", null,
            new AssessmentPlanningDetails(null, today().minusDays(1), null));
        Identity manager = actor("BRANCH_MANAGER");
        UUID incident = UUID.randomUUID();
        var planError = assertThrows(ResponseStatusException.class,
            () -> service.assess(manager, null, incident, assessment));
        assertEquals("Ngày dự kiến hoàn thành phải từ hôm nay trở đi.", planError.getReason());

        var repair = new RepairCommand("Điện máy A", "Đã thay dây", BigDecimal.ZERO, today().plusDays(1), "IN_USE");
        var repairError = assertThrows(ResponseStatusException.class,
            () -> service.repair(manager, null, incident, repair, null, null));
        assertEquals("Ngày hoàn tất sửa chữa không được sau hôm nay.", repairError.getReason());
    }

    private LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    }

    private Identity actor(String role) {
        return new Identity(UUID.randomUUID(), "staff", role, "/", branchId, "Hoa Bằng");
    }

    private IncidentCommand command(LocalDate expectedCompletionOn) {
        return new IncidentCommand(assetId, "Máy chiếu mất tín hiệu", false, "MEDIUM", "NORMAL",
            expectedCompletionOn, null, null, null, null, null);
    }
}
