package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentAssetDtos.*;
import com.gcmb.backend.inventory.repository.EquipmentAssetRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class EquipmentAssetLifecycleTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER = UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID ASSET = UUID.fromString("10d27c9e-fedb-aefa-d9f0-3d402df0ece7");
    private static final UUID CATEGORY = UUID.fromString("423c7364-ae76-c86e-adbd-4778f925c0d1");
    private static final UUID ROOM = UUID.fromString("e023d960-3922-42c8-b1d9-6eeda5453340");
    private static final String CODE = "TS-9-K01-AMTHANH";
    private final EquipmentAssetRepository repository = mock(EquipmentAssetRepository.class);
    private final EquipmentAssetService service = new EquipmentAssetService(repository, null);

    private static Identity actor(String role) {
        return new Identity(UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713"),
            role.equals("HEAD_OFFICE_MANAGER") ? "qlcc" : "qlcs.hoabang", role, "/", BRANCH, "Hoa Bằng");
    }

    private static Command command(String name, UUID category, UUID room, String status) {
        return new Command(CODE, name, category, room, null, " PJ-HB-K01-2026-001 ",
            LocalDate.of(2026,10,28), new BigDecimal("15000000"), LocalDate.of(2027,11,27), status);
    }

    private static View view(String status, boolean active) {
        return new View(ASSET, BRANCH, CODE, "Máy chiếu laser", CATEGORY, "AMTHANH", "Âm thanh", ROOM,
            "K01", "Phòng K01", null, "PJ-HB-K01-2026-001", LocalDate.of(2026,10,28),
            new BigDecimal("15000000"), LocalDate.of(2027,11,27), status, active, false,
            null, null, null);
    }

    static Stream<Arguments> deniedOperations() {
        return Stream.of(
            Arguments.of("EQM-010", "tạo"), Arguments.of("EQM-015", "xem"),
            Arguments.of("EQM-024", "cập nhật"), Arguments.of("EQM-029", "đổi trạng thái"),
            Arguments.of("EQM-033", "xóa"));
    }

    @ParameterizedTest(name="{0} | từ chối sai cơ sở")
    @MethodSource("deniedOperations")
    void rejectsCrossBranchAccess(String id, String action) {
        var manager = actor("BRANCH_MANAGER");
        var failure = assertThrows(ResponseStatusException.class, () -> {
            switch (action) {
                case "tạo" -> service.create(manager, OTHER, new Command("1", " Máy chiếu laser ", CATEGORY, ROOM,
                    null, " PJ-HB-K01-2026-001 ", LocalDate.of(2026,10,28), new BigDecimal("15000000"),
                    LocalDate.of(2027,11,27), "IN_USE"));
                case "xem" -> service.list(manager, OTHER, "", null, "", null);
                case "cập nhật" -> service.update(manager, OTHER, ASSET, command(" Máy chiếu laser ",CATEGORY,ROOM,"IN_USE"));
                case "đổi trạng thái" -> service.setActive(manager, OTHER, ASSET, false);
                case "xóa" -> service.delete(manager, OTHER, ASSET);
                default -> throw new AssertionError(action);
            }
        });
        assertEquals(HttpStatus.FORBIDDEN, failure.getStatusCode());
        assertEquals("Bạn không có quyền " + action + " đối với thiết bị.", failure.getReason());
        verifyNoInteractions(repository);
    }

    static Stream<Arguments> listings() {
        return Stream.of(
            Arguments.of("EQM-011","BRANCH_MANAGER","",null,"",null,false),
            Arguments.of("EQM-012","HEAD_OFFICE_MANAGER","",null,"",null,false),
            Arguments.of("EQM-013","BRANCH_MANAGER"," Máy chiếu ",ROOM,"BROKEN",false,false),
            Arguments.of("EQM-014","BRANCH_MANAGER","Máy chiếu dự phòng chưa nhập",null,"",null,true));
    }

    @ParameterizedTest(name="{0} | chuyển đúng bộ lọc và phạm vi")
    @MethodSource("listings")
    void listsScopedEquipment(String id,String role,String search,UUID room,String status,Boolean active,boolean empty) {
        var rows = empty ? List.<View>of() : List.of(view(status.isBlank() ? "IN_USE" : status, active == null || active));
        when(repository.list(BRANCH,search.trim(),room,status,active)).thenReturn(rows);
        var actual=service.list(actor(role),BRANCH,search,room,status,active);
        assertSame(rows,actual);
        verify(repository).list(BRANCH,search.trim(),room,status,active);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest(name="{0} | chuẩn hóa khi cập nhật")
    @MethodSource("updateActors")
    void updatesInSelectedBranch(String id,String role) {
        View before=view("IN_USE",true);
        when(repository.get(BRANCH,ASSET)).thenReturn(before);
        when(repository.categoryAvailable(BRANCH,CATEGORY,ASSET)).thenReturn(true);
        when(repository.roomAvailable(BRANCH,ROOM,ASSET)).thenReturn(true);
        when(repository.update(eq(BRANCH),eq(ASSET),any())).thenReturn(before);
        var actual=service.update(actor(role),BRANCH,ASSET,command(" Máy chiếu laser ",CATEGORY,ROOM,"IN_USE"));
        assertEquals(BRANCH,actual.branchId());
        var captor=org.mockito.ArgumentCaptor.forClass(Command.class);
        verify(repository).update(eq(BRANCH),eq(ASSET),captor.capture());
        assertEquals(command("Máy chiếu laser",CATEGORY,ROOM,"IN_USE").serialNumber().trim(),captor.getValue().serialNumber());
        assertEquals("Máy chiếu laser",captor.getValue().name());
        assertEquals(CODE,captor.getValue().code());
        assertEquals(CATEGORY,captor.getValue().categoryId());
        assertEquals(ROOM,captor.getValue().roomId());
    }

    static Stream<Arguments> updateActors() {
        return Stream.of(Arguments.of("EQM-016","BRANCH_MANAGER"),Arguments.of("EQM-017","HEAD_OFFICE_MANAGER"));
    }

    static Stream<Arguments> invalidUpdates() {
        return Stream.of(
            Arguments.of("EQM-018",null,"IN_USE",true,true,"Vui lòng bổ sung thông tin thiết bị."),
            Arguments.of("EQM-019",command("   ",CATEGORY,ROOM,"IN_USE"),"IN_USE",true,true,"Vui lòng bổ sung tên thiết bị."),
            Arguments.of("EQM-020",command(" Máy chiếu laser ",UUID.fromString("c0c95de7-14ba-3098-bc94-ced9b0aa2fb9"),ROOM,"IN_USE"),"IN_USE",false,true,"Chọn nhóm đang hoạt động trong cơ sở"),
            Arguments.of("EQM-021",command(" Máy chiếu laser ",CATEGORY,UUID.fromString("e1f5aaff-f9a6-4e63-b4b9-eef73dc26490"),"IN_USE"),"IN_USE",true,false,"Phòng/vị trí phải thuộc cơ sở đang quản lý và còn sử dụng"),
            Arguments.of("EQM-022",command(" Máy chiếu laser ",CATEGORY,ROOM,"IN_USE"),"IN_TRANSIT",true,true,"Thiết bị đang chuyển cơ sở; chỉ UC75–UC76 được cập nhật sau xác nhận bàn giao"),
            Arguments.of("EQM-023",command(" Máy chiếu laser ",CATEGORY,ROOM,"IN_TRANSIT"),"IN_USE",true,true,"Chỉ quy trình điều chuyển UC74–UC76 được chuyển thiết bị sang trạng thái đang chuyển"));
    }

    @ParameterizedTest(name="{0} | dữ liệu cập nhật không hợp lệ")
    @MethodSource("invalidUpdates")
    void rejectsInvalidUpdates(String id,Command input,String beforeStatus,boolean category,boolean room,String expected) {
        when(repository.get(BRANCH,ASSET)).thenReturn(view(beforeStatus,true));
        if(input!=null) {
            when(repository.categoryAvailable(BRANCH,input.categoryId(),ASSET)).thenReturn(category);
            when(repository.roomAvailable(BRANCH,input.roomId(),ASSET)).thenReturn(room);
        }
        var failure=assertThrows(ResponseStatusException.class,()->service.update(actor("BRANCH_MANAGER"),BRANCH,ASSET,input));
        assertEquals(expected,failure.getReason());
        verify(repository,never()).update(any(),any(),any());
    }

    @ParameterizedTest(name="{0} | đổi hoạt động tách khỏi tình trạng")
    @MethodSource("activeStates")
    void togglesUsage(String id,boolean active) {
        View before=view("IN_USE",!active), after=view("IN_USE",active);
        when(repository.get(BRANCH,ASSET)).thenReturn(before);
        when(repository.setActive(BRANCH,ASSET,active)).thenReturn(after);
        View actual=service.setActive(actor("BRANCH_MANAGER"),BRANCH,ASSET,active);
        assertEquals(active,actual.active());
        assertEquals(before.status(),actual.status());
        assertEquals(before.id(),actual.id());
        verify(repository).setActive(BRANCH,ASSET,active);
    }

    static Stream<Arguments> activeStates() {
        return Stream.of(Arguments.of("EQM-025",false),Arguments.of("EQM-026",true));
    }

    @Test @DisplayName("EQM-027 | thiếu trạng thái sử dụng")
    void requiresUsageState() {
        var failure=assertThrows(ResponseStatusException.class,()->service.setActive(actor("BRANCH_MANAGER"),BRANCH,ASSET,null));
        assertEquals("Vui lòng bổ sung trạng thái sử dụng thiết bị.",failure.getReason());
        verifyNoInteractions(repository);
    }

    @Test @DisplayName("EQM-028 | đang điều chuyển không đổi hoạt động")
    void blocksUsageDuringTransfer() {
        when(repository.get(BRANCH,ASSET)).thenReturn(view("IN_TRANSIT",true));
        var failure=assertThrows(ResponseStatusException.class,()->service.setActive(actor("BRANCH_MANAGER"),BRANCH,ASSET,false));
        assertEquals("Không đổi trạng thái sử dụng khi thiết bị đang điều chuyển",failure.getReason());
        verify(repository,never()).setActive(any(),any(),anyBoolean());
    }

    static Stream<Arguments> deletions() {
        return Stream.of(
            Arguments.of("EQM-030","BRANCH_MANAGER",UUID.fromString("c646bd8d-018d-3178-8abe-c32bc104da42")),
            Arguments.of("EQM-031","HEAD_OFFICE_MANAGER",UUID.fromString("f6bde2da-44c9-3bcf-a0b6-4915aa27ce10")));
    }

    @ParameterizedTest(name="{0} | xóa đúng tài sản trong cơ sở")
    @MethodSource("deletions")
    void deletesUnreferencedAsset(String id,String role,UUID asset) {
        when(repository.deleteUnused(BRANCH,asset)).thenReturn(true);
        service.delete(actor(role),BRANCH,asset);
        verify(repository).deleteUnused(BRANCH,asset);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("EQM-032 | bảo toàn thiết bị có tham chiếu")
    void protectsReferencedAsset() {
        when(repository.deleteUnused(BRANCH,ASSET)).thenReturn(false);
        var failure=assertThrows(ResponseStatusException.class,()->service.delete(actor("BRANCH_MANAGER"),BRANCH,ASSET));
        assertEquals(HttpStatus.CONFLICT,failure.getStatusCode());
        assertEquals("Không thể thực hiện cách xóa này vì sẽ làm mất hoặc thay đổi dữ liệu liên quan. Lịch sử nghiệp vụ và các bản ghi liên quan phải được giữ nguyên.",failure.getReason());
        verify(repository).deleteUnused(BRANCH,ASSET);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("EQM-034 | lựa chọn cho tài sản trong cơ sở")
    void returnsEquipmentOptions() {
        var options=new Options(List.of(new CategoryOption(CATEGORY,"AMTHANH","Âm thanh",true)),
            List.of(new RoomOption(ROOM,"K01","Phòng K01","AVAILABLE")),"ASSET-HN_HOA_BANG-","ASSET-HN_HOA_BANG-0002");
        when(repository.get(BRANCH,ASSET)).thenReturn(view("IN_USE",true));
        when(repository.options(BRANCH,ASSET)).thenReturn(options);
        assertSame(options,service.options(actor("BRANCH_MANAGER"),BRANCH,ASSET));
        verify(repository).get(BRANCH,ASSET);
        verify(repository).options(BRANCH,ASSET);
        verifyNoMoreInteractions(repository);
    }
}

