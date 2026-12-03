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
import com.gcmb.backend.inventory.dto.InventoryDtos.InventoryItemCommand;
import com.gcmb.backend.inventory.dto.InventoryDtos.InventoryItemView;
import com.gcmb.backend.inventory.dto.InventoryDtos.InventoryItemWithMenuCommand;
import com.gcmb.backend.inventory.dto.InventoryDtos.ReceiptLineCommand;
import com.gcmb.backend.inventory.dto.InventoryDtos.StockReceiptCommand;
import com.gcmb.backend.inventory.dto.InventoryDtos.UnitOption;
import com.gcmb.backend.inventory.repository.InventoryRepository;
import com.gcmb.backend.inventory.repository.InventoryRepository.LockedItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class InventoryServiceTest {
    private static final Instant RECEIVED_AT = Instant.parse("2026-11-29T01:00:00Z");
    private final UUID branchId = UUID.randomUUID();
    private final UUID itemId = UUID.randomUUID();
    private final UUID unitId = UUID.randomUUID();
    private final Identity actor = new Identity(UUID.randomUUID(), "manager", "BRANCH_MANAGER", "/", branchId, "Cơ sở");
    private final InventoryRepository repository = mock(InventoryRepository.class);
    private final RefundEvidenceStorageService storage = mock(RefundEvidenceStorageService.class);
    private final InventoryService service = new InventoryService(repository, storage, null, null);

    @BeforeEach
    void activeBranch() {
        when(repository.activeBranch(branchId)).thenReturn(true);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Đồ ăn", "Đồ uống"})
    void rejectsMissingInitialExpiryForNewFoodAndDrink(String category) {
        givenItemOptions();
        var item = itemCommand(category, null);

        var direct = assertThrows(ResponseStatusException.class, () -> service.create(actor, item));
        var withMenu = assertThrows(ResponseStatusException.class,
            () -> service.createWithMenu(actor, new InventoryItemWithMenuCommand(item, BigDecimal.TEN)));

        assertEquals(HttpStatus.BAD_REQUEST, direct.getStatusCode());
        assertEquals("Vui lòng nhập hạn sử dụng lô đầu cho đồ ăn hoặc đồ uống.", direct.getReason());
        assertEquals(direct.getReason(), withMenu.getReason());
        verify(repository, never()).create(any(), any(), any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Đồ uống", "Vật tư"})
    void createsFoodWithExpiryOrSuppliesWithoutExpiry(String category) {
        givenItemOptions();
        givenItem(category);
        when(repository.create(branchId, "MH-01", "Hàng mẫu", category, unitId, "MANUAL", BigDecimal.ONE))
            .thenReturn(itemId);
        LocalDate expiry = "Vật tư".equals(category) ? null : LocalDate.of(2026, 12, 31);

        assertEquals(itemId, service.create(actor, itemCommand(category, expiry)).id());
    }

    @ParameterizedTest
    @ValueSource(strings = {"Đồ ăn", "  ĐỒ UỐNG ", "Vật tư tiêu hao"})
    void storesMissingExpiryInEveryCategory(String category) {
        givenItem(category);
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

    private void givenItemOptions() {
        when(repository.nextInventorySku(branchId)).thenReturn("MH-01");
        when(repository.categories(branchId)).thenReturn(List.of("Đồ ăn", "Đồ uống", "Vật tư"));
        when(repository.units()).thenReturn(List.of(new UnitOption(unitId, "GOI", "Gói")));
    }

    private InventoryItemCommand itemCommand(String category, LocalDate initialExpiryDate) {
        return new InventoryItemCommand(null, "Hàng mẫu", category, unitId, "MANUAL", BigDecimal.ONE, true,
            initialExpiryDate);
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
