package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.*;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class EquipmentTransferBoundaryTest {
    private static final UUID SOURCE=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID DESTINATION=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private final EquipmentIncidentRepository repository=mock(EquipmentIncidentRepository.class);
    private final EquipmentIncidentService service=new EquipmentIncidentService(repository,null);
    private static Identity actor(String role,UUID branch) {
        return new Identity(UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713"),
            role.equals("HEAD_OFFICE_MANAGER")?"qlcc":branch.equals(SOURCE)?"qlcs.hoabang":"buitienanh",role,"/",branch,"Hoa Bằng");
    }

    static Stream<Arguments> refusedTransfers() {
        return Stream.of(
            Arguments.of("ETM-009",UUID.fromString("c2d68dfd-925c-32ed-b529-0ed682ec06fd"),false),
            Arguments.of("ETM-010",UUID.fromString("2ec5cf74-1b33-c015-2206-ec8dcc55e972"),true));
    }

    @ParameterizedTest(name="{0} | thiết bị thiếu hoặc đã có phiếu")
    @MethodSource("refusedTransfers")
    void rejectsUnavailableOrDuplicateTransfer(String id,UUID asset,boolean duplicate) {
        if(duplicate) {
            when(repository.assetBranch(asset)).thenReturn(SOURCE);
            when(repository.createTransfer(eq(asset),eq(SOURCE),eq(DESTINATION),any(),anyString(),any()))
                .thenThrow(new DataIntegrityViolationException("existing transfer"));
        }
        var failure=assertThrows(ResponseStatusException.class,()->service.transfer(actor("HEAD_OFFICE_MANAGER",null),
            new TransferCommand(asset,DESTINATION,"Điều phối thiết bị theo nhu cầu cơ sở",LocalDate.of(2026,12,10))));
        assertEquals(duplicate?HttpStatus.CONFLICT:HttpStatus.BAD_REQUEST,failure.getStatusCode());
        assertEquals(duplicate?"Thiết bị không thể điều chuyển hoặc đang có yêu cầu điều chuyển khác":"Cơ sở nhận phải khác cơ sở hiện tại của thiết bị",failure.getReason());
        if(!duplicate)verify(repository,never()).createTransfer(any(),any(),any(),any(),any(),any());
    }

    static Stream<Arguments> forbiddenHandover() {
        return Stream.of(
            Arguments.of("ETM-012","fc3770b3-793c-3b93-9db8-2456bf3413a5","BRANCH_MANAGER",DESTINATION),
            Arguments.of("ETM-013","1c9d1320-cbd7-3763-86c5-aef17d621ae3","HEAD_OFFICE_MANAGER",null));
    }

    @ParameterizedTest(name="{0} | chỉ quản lý cơ sở nguồn bàn giao")
    @MethodSource("forbiddenHandover")
    void rejectsUnauthorizedHandover(String id,String value,String role,UUID branch) {
        UUID transfer=UUID.fromString(value);
        when(repository.transferBranch(transfer,true)).thenReturn(SOURCE);
        var failure=assertThrows(ResponseStatusException.class,()->service.handover(actor(role,branch),transfer));
        assertEquals(HttpStatus.FORBIDDEN,failure.getStatusCode());
        assertEquals("Bạn không có quyền xác nhận bàn giao đối với phiếu điều chuyển.",failure.getReason());
        verify(repository,never()).handover(any(),any(),any());
    }

    @org.junit.jupiter.api.Test @org.junit.jupiter.api.DisplayName("ETM-014 | từ chối bàn giao lần hai")
    void rejectsRepeatedHandover() {
        UUID transfer=UUID.fromString("6305a06a-8f4b-354d-81cd-95b482d5e66c");
        when(repository.transferBranch(transfer,true)).thenReturn(SOURCE);
        var failure=assertThrows(ResponseStatusException.class,()->service.handover(actor("BRANCH_MANAGER",SOURCE),transfer));
        assertEquals(HttpStatus.CONFLICT,failure.getStatusCode());
        assertEquals("Chưa thể xác nhận kết quả bàn giao. Vui lòng kiểm tra lại trạng thái của phiếu điều chuyển trước khi thực hiện lại.",failure.getReason());
        verify(repository).handover(eq(transfer),eq(SOURCE),any());
    }

    static Stream<Arguments> forbiddenReceipt() {
        return Stream.of(
            Arguments.of("ETM-017","7540ada2-3a3f-39d5-91d6-7dee46306da7","BRANCH_MANAGER",SOURCE),
            Arguments.of("ETM-018","2e23a2aa-a3f5-329c-a78b-1dda9a8f2d51","HEAD_OFFICE_MANAGER",null));
    }

    @ParameterizedTest(name="{0} | chỉ quản lý cơ sở nhận tiếp nhận")
    @MethodSource("forbiddenReceipt")
    void rejectsUnauthorizedReceipt(String id,String value,String role,UUID branch) {
        UUID transfer=UUID.fromString(value);
        when(repository.transferBranch(transfer,false)).thenReturn(DESTINATION);
        var failure=assertThrows(ResponseStatusException.class,()->service.receive(actor(role,branch),transfer,
            new TransferReceiptCommand(UUID.fromString("e1f5aaff-f9a6-4e63-b4b9-eef73dc26490"),"Đã nhận máy chiếu và kiểm tra vị trí")));
        assertEquals(HttpStatus.FORBIDDEN,failure.getStatusCode());
        assertEquals("Bạn không có quyền xác nhận tiếp nhận đối với phiếu điều chuyển.",failure.getReason());
        verify(repository,never()).receive(any(),any(),any(),any(),any());
    }

    static Stream<Arguments> refusedReceipt() {
        return Stream.of(
            Arguments.of("ETM-016","92679d4f-6e89-3095-b09d-2f572a7533b4","e1f5aaff-f9a6-4e63-b4b9-eef73dc26490",true),
            Arguments.of("ETM-020","5e163709-6218-36a5-b6ec-2a578748f8f0","e023d960-3922-42c8-b1d9-6eeda5453340",false),
            Arguments.of("ETM-021","a6c03c68-b948-36bd-bfcb-eedcc6da5104","e1f5aaff-f9a6-4e63-b4b9-eef73dc26490",false));
    }

    @ParameterizedTest(name="{0} | chưa bàn giao hoặc trạng thái nhận không hợp lệ")
    @MethodSource("refusedReceipt")
    void rejectsUnavailableReceipt(String id,String value,String roomValue,boolean awaiting) {
        UUID transfer=UUID.fromString(value), room=UUID.fromString(roomValue);
        when(repository.transferBranch(transfer,false)).thenReturn(DESTINATION);
        when(repository.awaitingHandover(transfer,DESTINATION)).thenReturn(awaiting);
        var failure=assertThrows(ResponseStatusException.class,()->service.receive(actor("BRANCH_MANAGER",DESTINATION),
            transfer,new TransferReceiptCommand(room,"Đã nhận máy chiếu và kiểm tra vị trí")));
        assertEquals(HttpStatus.CONFLICT,failure.getStatusCode());
        assertEquals(awaiting?"Chưa thể xác nhận nhận thiết bị vì cơ sở gửi chưa xác nhận bàn giao.":"Chưa thể xác nhận nhận thiết bị. Vui lòng kiểm tra trạng thái phiếu và phòng nhận.",failure.getReason());
        verify(repository).receive(eq(transfer),eq(DESTINATION),any(),eq(room),eq("Đã nhận máy chiếu và kiểm tra vị trí"));
    }
}

