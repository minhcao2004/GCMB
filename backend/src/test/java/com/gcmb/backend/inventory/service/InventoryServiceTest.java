package com.gcmb.backend.inventory.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.service.RefundEvidenceStorageService;
import com.gcmb.backend.booking.service.RefundEvidenceStorageService.StoredEvidence;
import com.gcmb.backend.inventory.dto.InventoryDtos.InventoryItemView;
import com.gcmb.backend.inventory.dto.InventoryDtos.InventoryItemCommand;
import com.gcmb.backend.inventory.dto.InventoryDtos.UnitOption;
import com.gcmb.backend.inventory.dto.InventoryDtos.ReceiptLineCommand;
import com.gcmb.backend.inventory.dto.InventoryDtos.StockReceiptCommand;
import com.gcmb.backend.inventory.repository.InventoryRepository;
import com.gcmb.backend.inventory.repository.InventoryRepository.LockedItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class InventoryServiceTest {
    private static final Instant RECEIVED_AT = Instant.parse("2026-11-29T01:00:00Z");
    private final UUID branchId = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private final UUID itemId = UUID.fromString("d8283bc2-3633-3970-9227-ce68422ac99d");
    private final UUID unitId = UUID.fromString("531ae1c8-3703-36af-a00c-480718d01234");
    private final Identity actor = new Identity(UUID.fromString("00000000-0000-4000-8000-000000000003"),
        "qlcs.hoabang", "BRANCH_MANAGER", "/", branchId, "Hoa Bằng");
    private final InventoryRepository repository = mock(InventoryRepository.class);
    private final RefundEvidenceStorageService storage = mock(RefundEvidenceStorageService.class);
    private final InventoryService service = new InventoryService(repository, storage, null, null);

    @BeforeEach
    void activeBranch() {
        when(repository.activeBranch(branchId)).thenReturn(true);
    }

    @ParameterizedTest(name = "INM-003 | tên mặt hàng [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void createRejectsMissingOrBlankItemName(String name) {
        when(repository.nextInventorySku(branchId)).thenReturn("HH-000118");
        var command = new InventoryItemCommand(null, name, "OTHER", unitId,
                "AUTO_ON_SALE", BigDecimal.valueOf(3), true, null);

        var error = assertThrows(ResponseStatusException.class, () -> service.create(actor, command));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Vui lòng bổ sung tên mặt hàng.", error.getReason());
        verify(repository, never()).create(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("INM-004 | đơn vị tính THUNG-24-CHAI không tồn tại")
    void createRejectsUnknownUnitOfMeasure() {
        UUID unknownUnit = UUID.fromString("4da21ec6-2a3a-409c-aa3d-a684b41d0001");
        when(repository.nextInventorySku(branchId)).thenReturn("HH-000118");
        when(repository.categories(branchId)).thenReturn(List.of("OTHER"));
        when(repository.units()).thenReturn(List.of(new UnitOption(unitId, "CAI", "Cái")));
        var command = new InventoryItemCommand(null, "Nước suối 500 ml", "OTHER", unknownUnit,
                "AUTO_ON_SALE", BigDecimal.valueOf(3), true, null);

        var error = assertThrows(ResponseStatusException.class, () -> service.create(actor, command));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Vui lòng chọn đơn vị tính hợp lệ.", error.getReason());
        verify(repository, never()).create(any(), any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Đồ ăn", "  ĐỒ UỐNG "})
    void rejectsMissingExpiryForFoodAndDrink(String category) {
        givenItem(category);

        var error = assertThrows(ResponseStatusException.class, () -> service.receive(actor, command(null), null));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Vui lòng bổ sung hạn sử dụng cho mặt hàng Hàng mẫu.", error.getReason());
    }

    @Test
    void storesMissingExpiryForConsumables() {
        givenItem("Vật tư tiêu hao");
        var file = new MockMultipartFile("evidence", "receipt.pdf", "application/pdf", new byte[] {1});
        var stored = new StoredEvidence(UUID.randomUUID(), "receipt.pdf", "receipt.pdf", "application/pdf", 1, "digest");
        UUID receiptId = UUID.randomUUID();
        when(storage.store(file, "kho-hang")).thenReturn(stored);
        when(repository.nextReceiptCode()).thenReturn("NK-0001");
        when(repository.insertReceipt(branchId, "NK-0001", "Nhập vật tư", "Nhà cung cấp", null, RECEIVED_AT,
            stored.objectKey(), stored.originalName(), stored.mimeType())).thenReturn(receiptId);
        when(repository.insertReceiptLine(eq(receiptId), eq(branchId), any())).thenReturn(UUID.randomUUID());
        when(repository.lockItem(branchId, itemId)).thenReturn(new LockedItem(itemId, unitId, true, BigDecimal.ZERO, 0));

        var result = service.receive(actor, command(null), file);

        assertEquals(1, result.itemCount());
        assertEquals("Nhập vật tư", result.receiptName());
        verify(repository).insertReceiptLine(receiptId, branchId, command(null).items().get(0));
    }

    @Test
    void rejectsExpiryBeforeReceiptDateForOptionalCategory() {
        givenItem("Nguyên liệu");

        var error = assertThrows(ResponseStatusException.class,
            () -> service.receive(actor, command(LocalDate.of(2026, 11, 28)), null));

        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
        assertEquals("Hạn sử dụng không được trước ngày nhận hàng.", error.getReason());
    }

    private void givenItem(String category) {
        when(repository.get(branchId, itemId)).thenReturn(new InventoryItemView(itemId, "MH-01", "Hàng mẫu", category,
            unitId, "Gói", "MANUAL", BigDecimal.ZERO, BigDecimal.ZERO, 0, true, false, "OUT_OF_STOCK"));
    }

    private StockReceiptCommand command(LocalDate expiryDate) {
        return new StockReceiptCommand(RECEIVED_AT, "Nhập vật tư", "Nhà cung cấp", null,
            List.of(new ReceiptLineCommand(itemId, BigDecimal.ONE, BigDecimal.ONE, expiryDate)));
    }
}
