package com.gcmb.backend.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.MenuItemDtos.MenuItemCommand;
import com.gcmb.backend.inventory.dto.MenuItemDtos.MenuItemView;
import com.gcmb.backend.inventory.repository.MenuItemRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MenuItemServiceTest {

    private static final UUID BRANCH = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09001");
    private static final UUID DRINK = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09002");
    private static final UUID WATER = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09003");
    private static final Identity MANAGER = new Identity(
            UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09004"),
            "qlcs.hoabang", "BRANCH_MANAGER", "/qlcs", BRANCH, "Hoa Bằng");
    private static final String DRINKS = "Đồ uống";

    @Mock
    private MenuItemRepository repository;

    @BeforeEach
    void givenActiveBranchAndDrinkCategory() {
        when(repository.activeBranch(BRANCH)).thenReturn(true);
        when(repository.categories(BRANCH)).thenReturn(List.of(DRINKS));
    }

    @Test
    @DisplayName("FSM-001 | tạo Trà đào cam sả không liên kết kho")
    void createPreparedDrinkWithoutStockLink() {
        var command = new MenuItemCommand("Trà đào cam sả", DRINKS, "PREPARED", null,
                BigDecimal.valueOf(25_000), true, "Trà đào pha tại quầy, dùng lạnh", false);
        var persisted = view(command, null, null, null, null);
        when(repository.create(BRANCH, command, null)).thenReturn(persisted);

        var result = new MenuItemService(repository, null).create(MANAGER, command, null);

        assertThat(result).isEqualTo(persisted);
        assertThat(result.inventoryItemId()).isNull();
        verify(repository).activeBranch(BRANCH);
        verify(repository).lockCatalog(BRANCH);
        verify(repository).categories(BRANCH);
        verify(repository).hasDuplicate(BRANCH, null, command.name(), null, null);
        verify(repository).matchesInventory(BRANCH, command.name());
        verify(repository).create(BRANCH, command, null);
        verifyNoMoreInteractions(repository);
    }

    @Test
    @DisplayName("FSM-002 | tạo nước suối đóng chai gắn mặt hàng 500 ml")
    void createPackagedDrinkWithMatchingStockLink() {
        var command = new MenuItemCommand("Nước suối đóng chai 500 ml", DRINKS, "PACKAGED", WATER,
                BigDecimal.valueOf(15_000), true, "Chai 500 ml, dùng lạnh", false);
        when(repository.activeInventory(BRANCH, WATER)).thenReturn(true);
        var persisted = view(command, "NUOC-SUOI-500ML", "Nước suối 500 ml", BigDecimal.valueOf(100), "Chai");
        when(repository.create(BRANCH, command, null)).thenReturn(persisted);

        var result = new MenuItemService(repository, null).create(MANAGER, command, null);

        assertThat(result).isEqualTo(persisted);
        assertThat(result.inventoryItemId()).isEqualTo(WATER);
        verify(repository).activeInventory(BRANCH, WATER);
        verify(repository).create(BRANCH, command, null);
    }

    private MenuItemView view(MenuItemCommand command, String stockCode, String stockName, BigDecimal stock, String unit) {
        return new MenuItemView(DRINK, "MON-HB-001", command.name(), command.category(), command.kind(),
                command.inventoryItemId(), stockCode, stockName, stock, null, unit, command.salePrice(),
                command.active(), stock == null ? null : "IN_STOCK", command.description(), null, null, null);
    }
}
