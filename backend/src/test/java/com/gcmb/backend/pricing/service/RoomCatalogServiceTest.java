/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm thử đơn vị hạng phòng theo các mã TC trong Report 5.1.
 */
package com.gcmb.backend.pricing.service;

import com.gcmb.backend.pricing.dto.RoomTypeCommand;
import com.gcmb.backend.pricing.dto.RoomTypeView;
import com.gcmb.backend.pricing.repository.RoomCatalogRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoomCatalogServiceTest {
    private static final UUID QUEEN_ID = UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
    private static final String PREMIUM_CODE = "RT-CINEMA-HB-PREMIUM";
    private static final String PREMIUM_NAME = "Phòng chiếu Premium Hoa Bằng";
    private static final String PREMIUM_DESCRIPTION = "Phòng chiếu có âm thanh Dolby Atmos";
    private static final String ROOM_CODE_MESSAGE = "Mã hạng phòng phải có từ 2 đến 60 ký tự và chỉ được "
        + "dùng chữ cái không dấu, chữ số, dấu gạch dưới (_) hoặc dấu gạch nối (-).";
    private static final String CAPACITY_MESSAGE = "Sức chứa phải là số nguyên lớn hơn 0.";
    private static final String NAME_LENGTH_MESSAGE = "Tên hạng phòng chỉ được chứa tối đa 200 ký tự.";
    private static final String MAX_NAME = "Hạng phòng chiếu Premium Hoa Bằng có màn hình rộng và ghế đôi — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hiện hàn";
    private static final String OVERLONG_NAME = "Hạng phòng chiếu Premium Hoa Bằng có màn hình rộng và ghế đôi — thông tin áp dụng theo danh mục dịch vụ GCMB tại Hoa Bằng, lịch vận hành của cơ sở và số lượng khách được phục vụ theo quy định hiện hành";

    @Mock RoomCatalogRepository repository;

    @ParameterizedTest(name = "RTM-004 | mã {0}")
    @ValueSource(strings = {"HB", "RT-CINEMA-HOA-BANG-PHONG-PREMIUM-AM-THANH-DOLBY-ATMOS-SO-003"})
    void acceptsRoomTypeCodesAtBothLengthBounds(String code) {
        var service = new RoomCatalogService(repository);
        when(repository.findRoomType(any(UUID.class))).thenAnswer(invocation -> List.of(
            new RoomTypeView(invocation.getArgument(0), code, PREMIUM_NAME, "CINEMA", 4, PREMIUM_DESCRIPTION, true)));

        RoomTypeView roomType = service.createRoomType(premium(code, "CINEMA", 4));

        var id = ArgumentCaptor.forClass(UUID.class);
        verify(repository).roomTypeCodeExists(code);
        verify(repository).insertRoomType(id.capture(), eq(code), eq(PREMIUM_NAME), eq("CINEMA"), eq(4),
            eq(PREMIUM_DESCRIPTION));
        verify(repository).findRoomType(id.getValue());
        assertEquals(new RoomTypeView(id.getValue(), code, PREMIUM_NAME, "CINEMA", 4, PREMIUM_DESCRIPTION, true),
            roomType);
    }

    @Test
    @DisplayName("RTM-005 | từ chối mã hạng phòng 61 ký tự")
    void rejectsRoomTypeCodeAboveMax() {
        var service = new RoomCatalogService(repository);
        String code = "RT-CINEMA-HOA-BANG-PHONG-PREMIUM-AM-THANH-DOLBY-ATMOS-SO-0003";

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.createRoomType(premium(code, "CINEMA", 4)));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(ROOM_CODE_MESSAGE, failure.getReason());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest(name = "RTM-091 | sức chứa={0}")
    @NullSource
    @ValueSource(ints = 0)
    void rejectsMissingOrZeroCreateCapacity(Integer capacity) {
        var service = new RoomCatalogService(repository);

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.createRoomType(premium(PREMIUM_CODE, "CINEMA", capacity)));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(CAPACITY_MESSAGE, failure.getReason());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest(name = "RTM-092 | loại dịch vụ={0}")
    @NullSource
    @ValueSource(strings = "KARAOKE")
    void rejectsMissingOrUnsupportedServiceType(String serviceType) {
        var service = new RoomCatalogService(repository);

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.createRoomType(premium(PREMIUM_CODE, serviceType, 8)));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals("Loại dịch vụ không hợp lệ.", failure.getReason());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest(name = "RTM-093 | sức chứa={0}")
    @NullSource
    @ValueSource(ints = 0)
    void rejectsMissingOrZeroUpdateCapacity(Integer capacity) {
        var service = new RoomCatalogService(repository);
        var command = new RoomTypeCommand("RT-QN", "Phòng chiếu Queen Hoa Bằng", "CINEMA", capacity,
            "Phòng chiếu ghế đôi");

        var failure = assertThrows(ResponseStatusException.class, () -> service.updateRoomType(QUEEN_ID, command));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(CAPACITY_MESSAGE, failure.getReason());
        verifyNoInteractions(repository);
    }

    @ParameterizedTest(name = "RTM-002 | mã={0}")
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsMissingRoomTypeCode(String code) {
        assertInvalidCreate(premium(code, "CINEMA", 4), "Vui lòng bổ sung Mã hạng phòng.");
    }

    @Test
    @DisplayName("RTM-003 | từ chối mã hạng phòng 1 ký tự")
    void rejectsRoomTypeCodeBelowMinimum() {
        assertInvalidCreate(premium("A", "CINEMA", 4), ROOM_CODE_MESSAGE);
    }

    @ParameterizedTest(name = "RTM-006 | mã={0}")
    @ValueSource(strings = {"RT 01", "RT.01", "RT@01", "HẠNG_01"})
    void rejectsRoomTypeCodesWithDisallowedCharacters(String code) {
        assertInvalidCreate(premium(code, "CINEMA", 4), ROOM_CODE_MESSAGE);
    }

    @ParameterizedTest(name = "RTM-007 | tên={0}")
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsMissingRoomTypeName(String name) {
        assertInvalidCreate(new RoomTypeCommand("RT-CINEMA-HB-PREMIUM", name, "CINEMA", 4, PREMIUM_DESCRIPTION),
            "Vui lòng bổ sung Tên hạng phòng.");
    }

    @Test
    @DisplayName("RTM-008 | lưu đủ tên 200 ký tự")
    void createsRoomTypeWithMaximumNameLength() {
        assertCreatedRoomType(new RoomTypeCommand("RT-CINEMA-HB-PREMIUM", MAX_NAME, "CINEMA", 4,
            PREMIUM_DESCRIPTION), "RT-CINEMA-HB-PREMIUM", MAX_NAME, 4, PREMIUM_DESCRIPTION);
    }

    @Test
    @DisplayName("RTM-009 | từ chối tên 201 ký tự")
    void rejectsCreateNameAboveMax() {
        assertInvalidCreate(new RoomTypeCommand("RT-CINEMA-HB-PREMIUM", OVERLONG_NAME, "CINEMA", 4,
            PREMIUM_DESCRIPTION), NAME_LENGTH_MESSAGE);
    }

    @Test
    @DisplayName("RTM-010 | tạo hạng phòng sức chứa một khách")
    void createsRoomTypeWithMinimumCapacity() {
        assertCreatedRoomType(premium("RT-CINEMA-HB-SOLO", "CINEMA", 1), "RT-CINEMA-HB-SOLO",
            PREMIUM_NAME, 1, PREMIUM_DESCRIPTION);
    }

    @ParameterizedTest(name = "RTM-012 | tên={0}")
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsUpdateWithMissingRoomTypeName(String name) {
        var service = new RoomCatalogService(repository);
        var command = new RoomTypeCommand("RT-QN", name, "CINEMA", 4, PREMIUM_DESCRIPTION);

        var failure = assertThrows(ResponseStatusException.class, () -> service.updateRoomType(QUEEN_ID, command));

        assertEquals("Vui lòng bổ sung Tên hạng phòng.", failure.getReason());
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("RTM-013 | cập nhật tên 200 ký tự")
    void updatesRoomTypeWithMaximumNameLength() {
        assertUpdatedRoomType(new RoomTypeCommand("RT-QN", MAX_NAME, "CINEMA", 4, PREMIUM_DESCRIPTION), "RT-QN",
            MAX_NAME, 4, PREMIUM_DESCRIPTION);
    }

    @Test
    @DisplayName("RTM-014 | từ chối cập nhật tên 201 ký tự")
    void rejectsUpdateNameAboveMax() {
        var service = new RoomCatalogService(repository);
        var command = new RoomTypeCommand("RT-QN", OVERLONG_NAME, "CINEMA", 4, PREMIUM_DESCRIPTION);

        var failure = assertThrows(ResponseStatusException.class, () -> service.updateRoomType(QUEEN_ID, command));

        assertEquals(NAME_LENGTH_MESSAGE, failure.getReason());
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("RTM-015 | cập nhật sức chứa một khách")
    void updatesRoomTypeWithMinimumCapacity() {
        assertUpdatedRoomType(premium("RT-QN", "CINEMA", 1), "RT-QN", PREMIUM_NAME, 1, PREMIUM_DESCRIPTION);
    }

    @Test
    @DisplayName("RTM-016 | chuẩn hóa dữ liệu hạng phòng khi tạo")
    void createsRoomTypeWithNormalizedValues() {
        assertCreatedRoomType(new RoomTypeCommand("  rt-cinema-hb-premium  ", "  Phòng chiếu Premium Hoa Bằng  ", "CINEMA", 4, "  Phòng chiếu có âm thanh Dolby Atmos  "),
            "RT-CINEMA-HB-PREMIUM", "Phòng chiếu Premium Hoa Bằng", 4, "Phòng chiếu có âm thanh Dolby Atmos");
    }

    @Test
    @DisplayName("RTM-017 | từ chối mã hạng phòng đã tồn tại")
    void rejectsDuplicateRoomTypeCode() {
        var service = new RoomCatalogService(repository);
        when(repository.roomTypeCodeExists("RT-QN")).thenReturn(true);

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.createRoomType(premium("RT-QN", "CINEMA", 4)));

        assertEquals(HttpStatus.CONFLICT, failure.getStatusCode());
        assertEquals("Mã hạng phòng “RT-QN” đã tồn tại trong hệ thống. Vui lòng nhập mã khác.", failure.getReason());
        verify(repository).roomTypeCodeExists("RT-QN");
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("RTM-019 | chuẩn hóa dữ liệu hạng phòng khi cập nhật")
    void updatesRoomTypeWithNormalizedValues() {
        assertUpdatedRoomType(new RoomTypeCommand("  rt-qn  ", "  Phòng chiếu Queen nâng cấp Hoa Bằng  ", "CINEMA", 6, "  Phòng chiếu ghế đôi và âm thanh nâng cấp  "),
            "RT-QN", "Phòng chiếu Queen nâng cấp Hoa Bằng", 6, "Phòng chiếu ghế đôi và âm thanh nâng cấp");
    }

    @Test
    @DisplayName("RTM-020 | không cho đổi mã hạng phòng")
    void rejectsRoomTypeCodeChange() {
        var service = new RoomCatalogService(repository);
        when(repository.findRoomType(QUEEN_ID)).thenReturn(List.of(queen("RT-QN", true)));

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.updateRoomType(QUEEN_ID, premium("RT-QN-NEW", "CINEMA", 4)));

        assertEquals("Không được thay đổi mã hạng phòng khi chỉnh sửa.", failure.getReason());
        verify(repository).findRoomType(QUEEN_ID);
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("RTM-021 | từ chối cập nhật hạng phòng không tồn tại")
    void rejectsUpdateOfUnknownRoomType() {
        var service = new RoomCatalogService(repository);
        UUID missingId = UUID.fromString("d01f4ed4-17f4-363a-b245-212f5d356200");
        when(repository.findRoomType(missingId)).thenReturn(List.of());

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.updateRoomType(missingId, premium("RT-QN", "CINEMA", 4)));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
        assertEquals("Không tìm thấy hạng phòng.", failure.getReason());
        verify(repository).findRoomType(missingId);
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("RTM-022 | ngừng sử dụng hạng RT-QN")
    void deactivatesQueenRoomType() {
        var service = new RoomCatalogService(repository);
        RoomTypeView inactive = queen("RT-QN", false);
        when(repository.deactivateRoomType(QUEEN_ID)).thenReturn(1);
        when(repository.findRoomType(QUEEN_ID)).thenReturn(List.of(inactive));

        RoomTypeView actual = service.deactivateRoomType(QUEEN_ID);

        assertEquals(inactive, actual);
        verify(repository).deactivateRoomType(QUEEN_ID);
        verify(repository).findRoomType(QUEEN_ID);
    }

    @Test
    @DisplayName("RTM-023 | từ chối ngừng sử dụng hạng phòng không tồn tại")
    void rejectsDeactivationOfUnknownRoomType() {
        var service = new RoomCatalogService(repository);
        UUID missingId = UUID.fromString("49c99a3f-6c41-3476-9fce-8ccebe222a49");
        when(repository.deactivateRoomType(missingId)).thenReturn(0);

        var failure = assertThrows(ResponseStatusException.class, () -> service.deactivateRoomType(missingId));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
        assertEquals("Không tìm thấy hạng phòng.", failure.getReason());
        verify(repository).deactivateRoomType(missingId);
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("RTM-025 | từ chối xóa hạng phòng không tồn tại")
    void rejectsDeletionOfUnknownRoomType() {
        var service = new RoomCatalogService(repository);
        UUID missingId = UUID.fromString("47541b55-162d-3f32-ba5c-6259657612e3");
        when(repository.lockRoomType(missingId)).thenReturn(false);

        var failure = assertThrows(ResponseStatusException.class, () -> service.deleteRoomType(missingId));

        assertEquals(HttpStatus.NOT_FOUND, failure.getStatusCode());
        assertEquals("Không tìm thấy hạng phòng.", failure.getReason());
        verify(repository).lockRoomType(missingId);
        verifyNoMoreInteractions(repository);
    }

    private void assertInvalidCreate(RoomTypeCommand command, String reason) {
        var service = new RoomCatalogService(repository);

        var failure = assertThrows(ResponseStatusException.class, () -> service.createRoomType(command));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(reason, failure.getReason());
        verifyNoInteractions(repository);
    }

    private void assertCreatedRoomType(RoomTypeCommand command, String code, String name, int capacity,
            String description) {
        var service = new RoomCatalogService(repository);
        when(repository.findRoomType(any(UUID.class))).thenAnswer(invocation -> List.of(
            new RoomTypeView(invocation.getArgument(0), code, name, "CINEMA", capacity, description, true)));

        RoomTypeView actual = service.createRoomType(command);

        var id = ArgumentCaptor.forClass(UUID.class);
        verify(repository).insertRoomType(id.capture(), eq(code), eq(name), eq("CINEMA"), eq(capacity), eq(description));
        assertEquals(new RoomTypeView(id.getValue(), code, name, "CINEMA", capacity, description, true), actual);
    }

    private void assertUpdatedRoomType(RoomTypeCommand command, String code, String name, int capacity,
            String description) {
        var service = new RoomCatalogService(repository);
        var expected = new RoomTypeView(QUEEN_ID, code, name, "CINEMA", capacity, description, true);
        when(repository.findRoomType(QUEEN_ID)).thenReturn(List.of(queen(code, true)), List.of(expected));
        when(repository.updateRoomType(QUEEN_ID, name, "CINEMA", capacity, description)).thenReturn(1);

        RoomTypeView actual = service.updateRoomType(QUEEN_ID, command);

        verify(repository).updateRoomType(QUEEN_ID, name, "CINEMA", capacity, description);
        assertEquals(expected, actual);
    }

    private static RoomTypeView queen(String code, boolean active) {
        return new RoomTypeView(QUEEN_ID, code, "Phòng chiếu Queen Hoa Bằng", "CINEMA", 4, "Phòng chiếu ghế đôi",
            active);
    }

    private static RoomTypeCommand premium(String code, String serviceType, Integer capacity) {
        return new RoomTypeCommand(code, PREMIUM_NAME, serviceType, capacity, PREMIUM_DESCRIPTION);
    }
}
