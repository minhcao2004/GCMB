package com.gcmb.backend.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.MenuItemDtos.*;
import com.gcmb.backend.inventory.repository.MenuItemRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class MenuCatalogReportTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ITEM = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09002");
    private static final UUID WATER = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09003");
    private static final Identity MANAGER = new Identity(UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09004"),
            "qlcs.hoabang", "BRANCH_MANAGER", "/qlcs", BRANCH, "Hoa Bằng");
    @Mock MenuItemRepository repository;

    @ParameterizedTest(name = "FSM-{0} | menu catalog service contract")
    @ValueSource(ints = {11,12,13,14,15,16,17,21,22,25,72,73})
    void preservesCatalogScopeAndMutationContract(int scenario) {
        var service = new MenuItemService(repository, null);
        if (scenario == 11 || scenario == 15) {
            var rows = List.of(view("Coca Cola 330 ml", 20000, true), view("Trà đào cam sả", 25000, false));
            when(repository.list(BRANCH)).thenReturn(rows);
            assertThat(service.list(MANAGER)).isSameAs(rows);
            assertThat(rows).extracting(MenuItemView::active).containsExactly(true, false);
            verify(repository).list(BRANCH);
        } else if (scenario >= 12 && scenario <= 14) {
            String search = scenario == 12 ? null : scenario == 13 ? "Coca" : "Trà sen hạt chia chưa mở bán";
            String category = scenario == 12 ? null : "Đồ uống";
            List<PublicMenuItemView> rows = scenario == 14 ? List.of() : List.of(new PublicMenuItemView(
                    ITEM, "Coca Cola 330 ml", "Đồ uống", "PACKAGED", BigDecimal.valueOf(20000), true,
                    "IN_STOCK", "Lon 330 ml, dùng lạnh", null));
            when(repository.publicList(BRANCH, search, category)).thenReturn(rows);
            assertThat(service.publicList(BRANCH, search, category)).isSameAs(rows);
            verify(repository).publicList(BRANCH, search, category);
        } else if (scenario == 16 || scenario == 17) {
            when(repository.activeBranch(BRANCH)).thenReturn(true);
            when(repository.get(BRANCH, ITEM)).thenReturn(view("Coca Cola 330 ml", 20000, true));
            when(repository.categories(BRANCH)).thenReturn(List.of("Đồ uống"));
            var command = new MenuItemCommand("Coca Cola lon 330 ml", "Đồ uống", "PACKAGED", WATER,
                    BigDecimal.valueOf(25000), true, "Lon 330 ml, dùng lạnh", false);
            var updated = view(command.name(), 25000, true);
            when(repository.update(BRANCH, ITEM, command, null, false)).thenReturn(updated);
            assertThat(service.update(MANAGER, ITEM, command, null)).isSameAs(updated);
            assertThat(updated.inventoryItemId()).isEqualTo(WATER);
            assertThat(updated.salePrice()).isEqualByComparingTo("25000");
            verify(repository).activeBranch(BRANCH);
            verify(repository).lockCatalog(BRANCH);
            verify(repository).get(BRANCH, ITEM);
            verify(repository).categories(BRANCH);
            verify(repository).activeInventory(BRANCH, WATER);
            verify(repository).hasDuplicate(BRANCH, ITEM, command.name(), "Coca Cola 330 ml", null);
            verify(repository).image(BRANCH, ITEM, false);
            verify(repository).update(BRANCH, ITEM, command, null, false);
        } else if (scenario == 21 || scenario == 22) {
            boolean active = scenario == 22;
            when(repository.activeBranch(BRANCH)).thenReturn(true);
            var updated = view("Coca Cola 330 ml", 20000, active);
            when(repository.changeStatus(BRANCH, ITEM, active)).thenReturn(updated);
            assertThat(service.changeStatus(MANAGER, ITEM, new MenuItemStatusCommand(active))).isSameAs(updated);
            assertThat(updated.active()).isEqualTo(active);
            verify(repository).activeBranch(BRANCH);
            verify(repository).changeStatus(BRANCH, ITEM, active);
        } else if (scenario == 25) {
            when(repository.activeBranch(BRANCH)).thenReturn(true);
            when(repository.softDelete(BRANCH, ITEM, MANAGER.id())).thenReturn(true);
            service.delete(MANAGER, ITEM);
            verify(repository).activeBranch(BRANCH);
            verify(repository).softDelete(BRANCH, ITEM, MANAGER.id());
        } else if (scenario == 72) {
            var categories = List.of("Đồ uống", "Đồ ăn");
            when(repository.categories(BRANCH)).thenReturn(categories);
            assertThat(service.categories(MANAGER)).containsExactly("Đồ uống", "Đồ ăn");
            verify(repository).categories(BRANCH);
        } else {
            var options = List.of(new InventoryOption(WATER, "COCA-330ML", "Coca Cola 330 ml", "Đồ uống", "Chai", true));
            when(repository.inventoryOptions(BRANCH)).thenReturn(options);
            assertThat(service.inventoryOptions(MANAGER)).isSameAs(options);
            verify(repository).inventoryOptions(BRANCH);
        }
        verifyNoMoreInteractions(repository);
    }

    private MenuItemView view(String name, long price, boolean active) {
        return new MenuItemView(ITEM, "MON-HB-001", name, "Đồ uống", "PACKAGED", WATER,
                "COCA-330ML", "Coca Cola 330 ml", BigDecimal.valueOf(100), BigDecimal.TEN, "Chai",
                BigDecimal.valueOf(price), active, "IN_STOCK", "Lon 330 ml, dùng lạnh", null, null, null);
    }
}
