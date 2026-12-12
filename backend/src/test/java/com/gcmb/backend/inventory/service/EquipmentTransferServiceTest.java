package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.TransferCommand;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.TransferReceiptCommand;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class EquipmentTransferServiceTest {
    private final UUID source = UUID.randomUUID();
    private final UUID destination = UUID.randomUUID();
    private final UUID assetId = UUID.randomUUID();
    private final UUID transferId = UUID.randomUUID();
    private final EquipmentIncidentRepository repository = mock(EquipmentIncidentRepository.class);
    private final EquipmentIncidentService service = new EquipmentIncidentService(repository, null);

    @Test
    void createsTransferWithSelectedDate() {
        Identity headOffice = actor("HEAD_OFFICE_MANAGER", null);
        LocalDate selectedDate = LocalDate.of(2026, 12, 15);
        TransferCommand command = new TransferCommand(assetId, destination, "Điều phối thiết bị", selectedDate);
        when(repository.assetBranch(assetId)).thenReturn(source);
        when(repository.createTransfer(assetId, source, destination, headOffice.id(), command.reason(), selectedDate))
            .thenReturn(transferId);

        assertEquals(transferId, service.transfer(headOffice, command));
    }

    @Test
    void receivesAtNamedDestinationWithoutRoom() {
        Identity manager = actor("BRANCH_MANAGER", destination);
        when(repository.transferBranch(transferId, false)).thenReturn(destination);
        when(repository.receive(transferId, destination, manager.id(), null, "Kho kỹ thuật")).thenReturn(1);

        service.receive(manager, transferId, new TransferReceiptCommand(null, " Kho kỹ thuật "));

        verify(repository).receive(transferId, destination, manager.id(), null, "Kho kỹ thuật");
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

    @Test
    void rejectsReceiptWithoutDestinationLocation() {
        Identity manager = actor("BRANCH_MANAGER", destination);
        when(repository.transferBranch(transferId, false)).thenReturn(destination);

        var error = assertThrows(ResponseStatusException.class,
            () -> service.receive(manager, transferId, new TransferReceiptCommand(null, " ")));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        verify(repository, never()).receive(any(), any(), any(), any(), any());
    }

    private Identity actor(String role, UUID branch) {
        return new Identity(UUID.randomUUID(), "staff", role, "/", branch, "Cơ sở thử nghiệm");
    }
}
