package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.*;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

class EquipmentTransferLifecycleContractTest {
    private static final UUID SOURCE=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"),DESTINATION=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b"),
        ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194"),TRANSFER=UUID.fromString("284ace7e-ab49-4321-89c8-c5d3c8c21865"),ROOM=UUID.fromString("74df8d4c-5168-4960-9f01-559d4399d74f");
    private final EquipmentIncidentRepository repo=mock(EquipmentIncidentRepository.class);
    private final EquipmentIncidentService service=new EquipmentIncidentService(repo,null);
    private Identity actor(UUID branch){return new Identity(ACTOR,branch.equals(SOURCE)?"qlcs.hoabang":"qlcs.auco","BRANCH_MANAGER","/",branch,branch.equals(SOURCE)?"Hoa Bằng":"Âu Cơ");}
    @Test @DisplayName("ETM-011 | Cơ sở nguồn xác nhận bàn giao một lần")
    void handsOverFromSourceBranch(){when(repo.transferBranch(TRANSFER,true)).thenReturn(SOURCE);when(repo.handover(TRANSFER,SOURCE,ACTOR)).thenReturn(1);
        service.handover(actor(SOURCE),TRANSFER);verify(repo).transferBranch(TRANSFER,true);verify(repo).handover(TRANSFER,SOURCE,ACTOR);verifyNoMoreInteractions(repo);}
    @Test @DisplayName("ETM-015 | Tiếp nhận vào phòng thuộc cơ sở đích")
    void receivesIntoSelectedDestinationRoom() {
        String note = "Đã nhận và kiểm tra thiết bị";
        when(repo.transferBranch(TRANSFER, false)).thenReturn(DESTINATION);
        when(repo.receive(TRANSFER, DESTINATION, ACTOR, ROOM, note)).thenReturn(1);
        service.receive(actor(DESTINATION), TRANSFER, new TransferReceiptCommand(ROOM, note));
        verify(repo).transferBranch(TRANSFER, false);
        verify(repo).receive(TRANSFER, DESTINATION, ACTOR, ROOM, note);
        verifyNoMoreInteractions(repo);
    }

    @Test @DisplayName("ETM-019 | Tiếp nhận theo vị trí nhập tay khi không chọn phòng")
    void receivesWithoutRoom() {
        String location = "Kho thiết bị";
        when(repo.transferBranch(TRANSFER, false)).thenReturn(DESTINATION);
        when(repo.receive(TRANSFER, DESTINATION, ACTOR, null, location)).thenReturn(1);
        service.receive(actor(DESTINATION), TRANSFER, new TransferReceiptCommand(null, " " + location + " "));
        verify(repo).transferBranch(TRANSFER, false);
        verify(repo).receive(TRANSFER, DESTINATION, ACTOR, null, location);
        verifyNoMoreInteractions(repo);
    }
    @Test @DisplayName("EMM-041 | API hiện tại chỉ đọc lịch sử xử lý")
    void readsProgressAfterRetiredUpdateAction(){var item=new ProgressView(TRANSFER,ACTOR,"IN_PROGRESS","Đã bắt đầu kiểm tra dây nguồn",LocalDate.of(2026,11,28),OffsetDateTime.parse("2026-11-27T09:00:00+07:00"));
        when(repo.progress(SOURCE,TRANSFER)).thenReturn(List.of(item));assertEquals(List.of(item),service.progress(actor(SOURCE),SOURCE,TRANSFER));verify(repo).progress(SOURCE,TRANSFER);verifyNoMoreInteractions(repo);}
}
