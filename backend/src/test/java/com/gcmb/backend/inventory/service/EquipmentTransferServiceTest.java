package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.TransferCommand;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.TransferReceiptCommand;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class EquipmentTransferServiceTest {
    private static final UUID SOURCE = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID DESTINATION = UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID ASSET_ID = UUID.fromString("10d27c9e-fedb-aefa-d9f0-3d402df0ece7");
    private static final String REASON = "Điều phối thiết bị theo nhu cầu cơ sở";
    private final UUID source = SOURCE;
    private final UUID destination = DESTINATION;
    private final UUID assetId = ASSET_ID;
    private final UUID transferId = UUID.randomUUID();
    private final EquipmentIncidentRepository repository = mock(EquipmentIncidentRepository.class);
    private final EquipmentIncidentService service = new EquipmentIncidentService(repository, null);

    @Test
    @DisplayName("ETM-001 | Chuyển máy chiếu Hoa Bằng sang Âu Cơ theo ngày đã chọn")
    void createsTransferWithSelectedDate() {
        Identity headOffice = actor("HEAD_OFFICE_MANAGER", null);
        LocalDate selectedDate = LocalDate.of(2026, 12, 10);
        TransferCommand command = new TransferCommand(assetId, destination,
            "Bổ sung máy chiếu dự phòng cho phòng 3 cơ sở Âu Cơ", selectedDate);
        when(repository.assetBranch(assetId)).thenReturn(source);
        when(repository.createTransfer(assetId, source, destination, headOffice.id(), command.reason(), selectedDate))
            .thenReturn(transferId);

        assertEquals(transferId, service.transfer(headOffice, command));
        verify(repository).createTransfer(assetId, source, destination, headOffice.id(), command.reason(), selectedDate);
    }

    @ParameterizedTest(name = "{0} | Vai trò {1} không được tạo phiếu điều chuyển")
    @CsvSource({"ETM-002,BRANCH_MANAGER", "ETM-003,RECEPTIONIST"})
    void rejectsRolesWithoutTransferPermission(String id, String role) {
        var command = new TransferCommand(assetId, destination, REASON, null);

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.transfer(actor(role, source), command));

        assertEquals(HttpStatus.FORBIDDEN, failure.getStatusCode());
        assertEquals("Bạn không có quyền tạo yêu cầu điều chuyển đối với thiết bị.", failure.getReason());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest(name = "{0} | Dữ liệu bắt buộc của phiếu điều chuyển")
    @MethodSource("incompleteTransfers")
    void rejectsIncompleteTransfer(String id, TransferCommand command, String expected) {
        var failure = assertThrows(ResponseStatusException.class,
            () -> service.transfer(actor("HEAD_OFFICE_MANAGER", null), command));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(expected, failure.getReason());
        verifyNoInteractions(repository);
    }

    private static Stream<Arguments> incompleteTransfers() {
        return Stream.of(
            Arguments.of("ETM-004", new TransferCommand(null, DESTINATION, REASON, null), "Vui lòng bổ sung thiết bị."),
            Arguments.of("ETM-005", new TransferCommand(ASSET_ID, null, REASON, null), "Vui lòng bổ sung cơ sở nhận."),
            Arguments.of("ETM-006", new TransferCommand(ASSET_ID, DESTINATION, null, null), "Vui lòng bổ sung lý do điều chuyển."),
            Arguments.of("ETM-007", new TransferCommand(ASSET_ID, DESTINATION, "   ", null), "Vui lòng bổ sung lý do điều chuyển."));
    }

    @Test
    @DisplayName("ETM-008 | Từ chối điều chuyển vào chính cơ sở hiện tại")
    void transferRejectsSameBranch() {
        when(repository.assetBranch(assetId)).thenReturn(source);
        var command = new TransferCommand(assetId, source, "Điều phối máy chiếu dự phòng", LocalDate.of(2026, 12, 10));

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.transfer(actor("HEAD_OFFICE_MANAGER", null), command));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals("Cơ sở nhận phải khác cơ sở hiện tại của thiết bị", failure.getReason());
        verify(repository, never()).createTransfer(any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsReceiptWithoutRoomOrLocation() {
        Identity manager = actor("BRANCH_MANAGER", destination);
        when(repository.transferBranch(transferId, false)).thenReturn(destination);
        var error = assertThrows(ResponseStatusException.class, () -> service.receive(manager, transferId, null));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Vui lòng chọn phòng nhận hoặc nhập vị trí nhận thiết bị.", error.getReason());
        verify(repository, never()).receive(any(), any(), any(), any(), any());
    }

    @Test
    void receivesAtExplicitRoomForExistingClients() {
        Identity manager = actor("BRANCH_MANAGER", destination);
        UUID room = UUID.randomUUID();
        when(repository.transferBranch(transferId, false)).thenReturn(destination);
        when(repository.receive(transferId, destination, manager.id(), room, null)).thenReturn(1);

        service.receive(manager, transferId, new TransferReceiptCommand(room, null));

        verify(repository).receive(transferId, destination, manager.id(), room, null);
    }

    @Test
    void destinationCannotReceiveBeforeSourceHandover() {
        Identity manager = actor("BRANCH_MANAGER", destination);
        when(repository.transferBranch(transferId, false)).thenReturn(destination);
        when(repository.awaitingHandover(transferId, destination)).thenReturn(true);

        var error = assertThrows(ResponseStatusException.class, () -> service.receive(manager, transferId, null));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        assertEquals("Chưa thể xác nhận nhận thiết bị vì cơ sở gửi chưa xác nhận bàn giao.", error.getReason());
    }

    @Test
    void sourceManagerCannotReceiveAtDestination() {
        Identity manager = actor("BRANCH_MANAGER", source);
        when(repository.transferBranch(transferId, false)).thenReturn(destination);

        var error = assertThrows(ResponseStatusException.class, () -> service.receive(manager, transferId, null));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
        verify(repository, never()).receive(any(), any(), any(), any(), any());
    }

    private Identity actor(String role, UUID branch) {
        String username = switch (role) {
            case "HEAD_OFFICE_MANAGER" -> "qlcc";
            case "RECEPTIONIST" -> "builanhan";
            default -> "qlcs.hoabang";
        };
        UUID userId = UUID.fromString(switch (role) {
            case "HEAD_OFFICE_MANAGER" -> "b8636a47-d185-472e-9cac-39410756fc01";
            case "RECEPTIONIST" -> "00000000-0000-4000-8000-000000000004";
            default -> "6abda81c-8a57-4171-a828-a137ee6a3713";
        });
        return new Identity(userId, username, role, "/", branch,
            branch == null ? null : SOURCE.equals(branch) ? "Hoa Bằng" : "Âu Cơ");
    }
}
