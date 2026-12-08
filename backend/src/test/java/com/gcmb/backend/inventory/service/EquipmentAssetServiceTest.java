package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentAssetDtos.Command;
import com.gcmb.backend.inventory.dto.EquipmentAssetDtos.View;
import com.gcmb.backend.inventory.repository.EquipmentAssetRepository;
import com.gcmb.backend.inventory.repository.EquipmentAssetRepository.CodeSeries;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class EquipmentAssetServiceTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID CATEGORY = UUID.fromString("423c7364-ae76-c86e-adbd-4778f925c0d1");
    private static final UUID K01 = UUID.fromString("e023d960-3922-42c8-b1d9-6eeda5453340");
    private static final UUID ACTOR = UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713");
    private static final UUID ASSET = UUID.fromString("1d8364a0-6768-4469-a311-77c537055a50");
    private static final LocalDate PURCHASE_DATE = LocalDate.of(2026, 10, 28);
    private static final LocalDate WARRANTY_DATE = LocalDate.of(2027, 11, 27);
    private static final BigDecimal PRICE = new BigDecimal("15000000");
    private static final String NAME = " Máy chiếu laser ";
    private final EquipmentAssetRepository repository = mock(EquipmentAssetRepository.class);
    private final EquipmentAssetService service = new EquipmentAssetService(repository, null);

    @ParameterizedTest(name = "{0}")
    @MethodSource("validAssets")
    void createsEquipmentInSelectedBranch(CreateCase scenario) {
        var series = new CodeSeries("HN_HOA_BANG", null);
        String generatedCode = "ASSET-HN_HOA_BANG-0001";
        when(repository.categoryAvailable(BRANCH, CATEGORY, null)).thenReturn(true);
        when(repository.roomAvailable(BRANCH, scenario.room(), null)).thenReturn(true);
        when(repository.codeSeries(BRANCH)).thenReturn(series);
        when(repository.allocateCode(series, BigInteger.ONE)).thenReturn(generatedCode);
        when(repository.create(eq(BRANCH), any(Command.class), eq(generatedCode))).thenAnswer(invocation -> {
            Command data = invocation.getArgument(1);
            return new View(ASSET, invocation.getArgument(0), invocation.getArgument(2), data.name(), data.categoryId(),
                "AMTHANH", "Âm thanh", data.roomId(), data.roomId() == null ? null : "K01", null,
                data.locationNote(), data.serialNumber(), data.purchaseDate(), data.purchaseValue(),
                data.warrantyExpiry(), data.status(), true, false, null, null, null);
        });

        View actual = service.create(actor(scenario.role()), BRANCH,
            command("1", NAME, CATEGORY, scenario.room(), scenario.location(), " " + scenario.serial() + " "));

        assertEquals(ASSET, actual.id());
        assertEquals(BRANCH, actual.branchId());
        assertEquals(generatedCode, actual.code());
        assertEquals("Máy chiếu laser", actual.name());
        assertEquals(CATEGORY, actual.categoryId());
        assertEquals(scenario.room(), actual.roomId());
        assertEquals(scenario.location() == null ? null : scenario.location().trim(), actual.locationNote());
        assertEquals(scenario.serial(), actual.serialNumber());
        assertEquals(PURCHASE_DATE, actual.purchaseDate());
        assertEquals(PRICE, actual.purchaseValue());
        assertEquals(WARRANTY_DATE, actual.warrantyExpiry());
        assertEquals("IN_USE", actual.status());
        assertTrue(actual.active());
    }

    private static Stream<Named<CreateCase>> validAssets() {
        return Stream.of(
            Named.of("EQM-001 | Gán máy chiếu phòng K01", new CreateCase("BRANCH_MANAGER", K01, null, "PJ-HB-K01-2026-001")),
            Named.of("EQM-002 | Lưu vị trí kho khi không chọn phòng", new CreateCase("BRANCH_MANAGER", null, " Kho tầng 2 ", "PJ-HB-KHO-2026-002")),
            Named.of("EQM-003 | Quản lý cấp cao chọn Hoa Bằng", new CreateCase("HEAD_OFFICE_MANAGER", K01, null, "PJ-HB-K01-2026-003")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidAssets")
    void rejectsInvalidEquipment(String id, Command input, boolean categoryAvailable, boolean roomAvailable, String expected) {
        when(repository.categoryAvailable(BRANCH, input.categoryId(), null)).thenReturn(categoryAvailable);
        when(repository.roomAvailable(BRANCH, input.roomId(), null)).thenReturn(roomAvailable);
        when(repository.codeSeries(BRANCH)).thenReturn(new CodeSeries("HN_HOA_BANG", null));

        var failure = assertThrows(ResponseStatusException.class,
            () -> service.create(actor("BRANCH_MANAGER"), BRANCH, input));

        assertEquals(HttpStatus.BAD_REQUEST, failure.getStatusCode());
        assertEquals(expected, failure.getReason());
        verify(repository, never()).create(any(), any(), any());
    }

    private static Stream<Arguments> invalidAssets() {
        String serial = " PJ-HB-K01-2026-004 ";
        return Stream.of(
            Arguments.of("EQM-004", command("   ", NAME, CATEGORY, K01, null, serial), true, true,
                "Vui lòng bổ sung mã thiết bị."),
            Arguments.of("EQM-005", command("1", "   ", CATEGORY, K01, null, serial), true, true,
                "Vui lòng bổ sung tên thiết bị."),
            Arguments.of("EQM-006", command("1", NAME, null, K01, null, serial), true, true,
                "Vui lòng bổ sung nhóm thiết bị."),
            Arguments.of("EQM-007", command("1", NAME, CATEGORY, null, "   ", serial), true, true,
                "Vui lòng bổ sung vị trí thiết bị."),
            Arguments.of("EQM-008", command("1", NAME, UUID.fromString("b211a60d-53e6-3709-aaa3-d0e3fcdc3c49"),
                K01, null, serial), false, true, "Chọn nhóm đang hoạt động trong cơ sở"),
            Arguments.of("EQM-009", command("1", NAME, CATEGORY, UUID.fromString("e1f5aaff-f9a6-4e63-b4b9-eef73dc26490"),
                null, serial), true, false, "Phòng/vị trí phải thuộc cơ sở đang quản lý và còn sử dụng"));
    }

    private static Command command(String number, String name, UUID category, UUID room, String location, String serial) {
        return new Command(number, name, category, room, location, serial, PURCHASE_DATE, PRICE, WARRANTY_DATE, "IN_USE");
    }

    private static Identity actor(String role) {
        return new Identity(ACTOR, "HEAD_OFFICE_MANAGER".equals(role) ? "qlcc" : "qlcs.hoabang", role, "/", "BRANCH_MANAGER".equals(role) ? BRANCH : null, "Hoa Bằng");
    }

    private record CreateCase(String role, UUID room, String location, String serial) {}
}
