package com.gcmb.backend.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.service.RefundEvidenceStorageService;
import com.gcmb.backend.booking.service.RefundEvidenceStorageService.StoredEvidence;
import com.gcmb.backend.inventory.dto.InventoryDtos.*;
import com.gcmb.backend.inventory.repository.InventoryRepository;
import com.gcmb.backend.inventory.repository.InventoryRepository.LockedItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class InventoryPositiveReportTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID SAIGON = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4f");
    private static final UUID ITEM = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09003");
    private static final UUID SUGAR = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09005");
    private static final UUID CUPS = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09006");
    private static final UUID UNIT = UUID.fromString("25365a20-3591-4354-894b-0e71c6299f15");
    private static final UUID BOX = UUID.fromString("531ae1c8-3703-36af-a00c-480718d0123d");
    private static final UUID MOVE = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09007");
    private static final Instant AT = Instant.parse("2026-12-10T02:00:00Z");
    private static final Identity MANAGER = new Identity(UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09004"),
            "qlcs.hoabang", "BRANCH_MANAGER", "/qlcs", BRANCH, "Hoa Bằng");
    @Mock InventoryRepository repository;
    @Mock RefundEvidenceStorageService storage;

    @ParameterizedTest(name = "INM-{0} | inventory service contract")
    @ValueSource(ints = {1,5,6,7,8,10,11,14,17,18,23,31,32,39})
    void preservesInventoryCommandsAndReadScope(int scenario) {
        var service = new InventoryService(repository, storage, null, null);
        if (scenario == 5 || scenario == 6) {
            UUID scope = scenario == 6 ? SAIGON : BRANCH;
            var actor = scenario == 6 ? new Identity(MANAGER.id(), "buitienanh", "BRANCH_MANAGER", "/qlcs", scope, "Âu Cơ") : MANAGER;
            var rows = List.of(item(ITEM, UNIT, "NUOC-SUOI-500ML", "Nước suối 500 ml", "Đồ uống", "Chai", "100", 1));
            when(repository.list(scope)).thenReturn(rows);
            assertThat(service.list(actor)).isSameAs(rows);
            verify(repository).list(scope);
        } else if (scenario == 8) {
            var row = item(ITEM, UNIT, "NUOC-SUOI-500ML", "Nước suối 500 ml", "Đồ uống", "Chai", "100", 1);
            when(repository.get(BRANCH, ITEM)).thenReturn(row);
            assertThat(service.item(MANAGER, ITEM)).isSameAs(row);
            assertThat(row.quantity()).isEqualByComparingTo("100");
            assertThat(row.stockVersion()).isEqualTo(1);
            verify(repository).get(BRANCH, ITEM);
        } else if (scenario == 7) {
            var units = List.of(new UnitOption(UNIT, "CHAI", "Chai"), new UnitOption(BOX, "THUNG", "Thùng"));
            var categories = List.of("Đồ uống", "Vật tư");
            when(repository.units()).thenReturn(units);
            when(repository.categories(BRANCH)).thenReturn(categories);
            assertThat(service.metadata(MANAGER)).isEqualTo(new InventoryMetadata(units, categories));
            verify(repository).units();
            verify(repository).categories(BRANCH);
        } else if (scenario == 10 || scenario == 39) {
            boolean receipt = scenario == 10;
            UUID id = receipt ? SUGAR : ITEM;
            var from = Instant.parse("2026-12-09T00:00:00Z");
            var to = Instant.parse("2026-12-11T00:00:00Z");
            var kind = receipt ? "RECEIPT" : "OPENING";
            var search = receipt ? "Nhập hàng" : "Tồn đầu";
            when(repository.get(BRANCH, id)).thenReturn(item(id, UNIT, receipt ? "DUONG-TRANG" : "NUOC-SUOI-500ML",
                    receipt ? "Đường trắng" : "Nước suối 500 ml", receipt ? "Nguyên liệu" : "Đồ uống", receipt ? "Kg" : "Chai", "100", 1));
            var rows = List.of(movement(kind, receipt ? "2.5" : "100", receipt ? "102.5" : "100", search));
            when(repository.history(BRANCH, id, from, to, kind, search)).thenReturn(rows);
            assertThat(service.history(MANAGER, id, from, to, receipt ? "receipt" : kind, receipt ? " Nhập hàng " : search)).isSameAs(rows);
            verify(repository).get(BRANCH, id);
            verify(repository).history(BRANCH, id, from, to, kind, search);
        } else {
            when(repository.activeBranch(BRANCH)).thenReturn(true);
            if (scenario == 1 || scenario == 11 || scenario == 14) {
                UUID unit = scenario == 14 ? BOX : UNIT;
                String tracking = scenario == 14 ? "MANUAL" : "AUTO_ON_SALE";
                String sku = scenario == 1 ? "MH-0001" : "NUOC-SUOI-500ML";
                String minimum = scenario == 1 ? "2" : "3";
                when(repository.units()).thenReturn(List.of(new UnitOption(unit, scenario == 14 ? "THUNG" : "CHAI", scenario == 14 ? "Thùng" : "Chai")));
                when(repository.categories(BRANCH)).thenReturn(List.of("Đồ uống"));
                LocalDate initialExpiryDate = scenario == 1 ? LocalDate.of(2027, 12, 10) : null;
                var command = new InventoryItemCommand(scenario == 1 ? null : sku, "Nước suối 500 ml", "Đồ uống",
                        unit, tracking, bd(minimum), true, initialExpiryDate);
                var updated = new InventoryItemView(ITEM, sku, command.name(), command.category(), unit,
                        scenario == 14 ? "Thùng" : "Chai", tracking, bd(scenario == 11 ? "100" : "0"), bd(minimum),
                        scenario == 11 ? 1 : 0, true, scenario == 11, scenario == 11 ? "IN_STOCK" : "OUT_OF_STOCK");
                when(repository.get(BRANCH, ITEM)).thenReturn(updated);
                if (scenario == 1) {
                    when(repository.nextInventorySku(BRANCH)).thenReturn(sku);
                    when(repository.create(BRANCH, sku, command.name(), command.category(), unit, tracking, bd(minimum))).thenReturn(ITEM);
                    assertThat(service.create(MANAGER, command)).isSameAs(updated);
                    assertThat(updated.quantity()).isZero();
                    verify(repository).nextInventorySku(BRANCH);
                    verify(repository).create(BRANCH, sku, command.name(), command.category(), unit, tracking, bd(minimum));
                } else {
                    when(repository.lockItem(BRANCH, ITEM)).thenReturn(new LockedItem(ITEM, UNIT, true, updated.quantity(), updated.stockVersion()));
                    assertThat(service.update(MANAGER, ITEM, command)).isSameAs(updated);
                    verify(repository).lockItem(BRANCH, ITEM);
                    if (scenario == 14) verify(repository).hasMovements(ITEM);
                    verify(repository).update(BRANCH, ITEM, sku, command.name(), command.category(), unit, tracking, bd(minimum), true);
                }
                verify(repository).units();
                verify(repository).categories(BRANCH);
                verify(repository).get(BRANCH, ITEM);
            } else if (scenario == 17 || scenario == 18) {
                when(repository.lockItem(BRANCH, ITEM)).thenReturn(new LockedItem(ITEM, UNIT, scenario == 17, bd("100"), 1));
                service.delete(MANAGER, ITEM);
                verify(repository).lockItem(BRANCH, ITEM);
                if (scenario == 17) {
                    verify(repository).hasActiveMenuLink(ITEM);
                    verify(repository).archive(BRANCH, ITEM);
                }
            } else if (scenario == 31 || scenario == 32) {
                var actual = bd(scenario == 31 ? "12" : "7.5");
                var delta = actual.subtract(BigDecimal.TEN);
                var reason = scenario == 31 ? "Kiểm kê bổ sung hàng nhập chưa ghi nhận" : "Hao hụt đường trong quá trình pha chế";
                when(repository.lockItem(BRANCH, SUGAR)).thenReturn(new LockedItem(SUGAR, UNIT, true, BigDecimal.TEN, 2));
                when(repository.insertAdjustment(SUGAR, delta, BigDecimal.TEN, AT, MANAGER.id(), reason, null, null, null)).thenReturn(MOVE);
                var result = movement("ADJUSTMENT", delta.toPlainString(), actual.toPlainString(), reason);
                when(repository.movement(BRANCH, SUGAR, MOVE)).thenReturn(result);
                assertThat(service.adjust(MANAGER, new StockAdjustmentCommand(SUGAR, AT, 2L, BigDecimal.TEN, actual, reason), null)).isSameAs(result);
                assertThat(result.quantityDelta()).isEqualByComparingTo(delta);
                verify(repository).lockItem(BRANCH, SUGAR);
                verify(repository).insertAdjustment(SUGAR, delta, BigDecimal.TEN, AT, MANAGER.id(), reason, null, null, null);
                verify(repository).movement(BRANCH, SUGAR, MOVE);
            } else {
                receiveTwoItems(service);
            }
            verify(repository).activeBranch(BRANCH);
        }
        verifyNoMoreInteractions(repository, storage);
    }

    private void receiveTwoItems(InventoryService service) {
        UUID receipt = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09008");
        UUID line1 = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09009");
        UUID line2 = UUID.fromString("707a7452-aaef-4fda-b41b-9e7d5bf09010");
        var file = new MockMultipartFile("evidence", "phieu-giao-hang-HB-20261210.pdf", "application/pdf", "%PDF-1.4\nPhiếu giao hàng".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var stored = new StoredEvidence(receipt, "kho-hang/phieu-giao-hang-HB-20261210.pdf", file.getOriginalFilename(), file.getContentType(), file.getSize(), "fixture-sha256");
        var first = new ReceiptLineCommand(SUGAR, bd("2.5"), bd("1000").stripTrailingZeros(), LocalDate.of(2027,12,10));
        var second = new ReceiptLineCommand(CUPS, bd("3"), bd("2000").stripTrailingZeros(), null);
        var command = new StockReceiptCommand(AT, "Nhập vật tư phục vụ tháng 12", "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(first,second));
        when(repository.get(BRANCH, SUGAR)).thenReturn(item(SUGAR, UNIT, "DUONG-TRANG", "Đường trắng", "Nguyên liệu", "Kg", "100", 1));
        when(repository.get(BRANCH, CUPS)).thenReturn(item(CUPS, BOX, "COC-GIAY-350ML", "Cốc giấy 350 ml", "Vật tư", "Gói", "0", 0));
        when(storage.store(file, "kho-hang")).thenReturn(stored);
        when(repository.nextReceiptCode()).thenReturn("NK-0001");
        when(repository.insertReceipt(BRANCH, "NK-0001", command.receiptName(), command.supplierName(), command.supplierInvoice(), AT,
                stored.objectKey(), stored.originalName(), stored.mimeType())).thenReturn(receipt);
        when(repository.insertReceiptLine(receipt, BRANCH, first)).thenReturn(line1);
        when(repository.insertReceiptLine(receipt, BRANCH, second)).thenReturn(line2);
        when(repository.lockItem(BRANCH, SUGAR)).thenReturn(new LockedItem(SUGAR, UNIT, true, bd("100"), 1));
        when(repository.lockItem(BRANCH, CUPS)).thenReturn(new LockedItem(CUPS, BOX, true, BigDecimal.ZERO, 0));
        var result = service.receive(MANAGER, command, file);
        assertThat(result.code()).isEqualTo("NK-0001");
        assertThat(result.receiptName()).isEqualTo(command.receiptName());
        assertThat(result.receivedAt()).isEqualTo(AT);
        assertThat(result.itemCount()).isEqualTo(2);
        assertThat(result.totalQuantity()).isEqualByComparingTo("5.5");
        assertThat(result.totalValue()).isEqualByComparingTo("8500");
        assertThat(result.items()).extracting(ReceiptLineResult::quantityAfter).containsExactly(bd("102.5"), bd("3"));
        assertThat(result.items().get(0).amount()).isEqualByComparingTo("2500");
        assertThat(result.items().get(1).amount()).isEqualByComparingTo("6000");
        verify(repository,times(2)).get(BRANCH,SUGAR);
        verify(repository,times(2)).get(BRANCH,CUPS);
        verify(storage).store(file,"kho-hang");
        verify(repository).nextReceiptCode();
        verify(repository).insertReceipt(BRANCH,"NK-0001",command.receiptName(),command.supplierName(),command.supplierInvoice(),AT,stored.objectKey(),stored.originalName(),stored.mimeType());
        verify(repository).insertReceiptLine(receipt,BRANCH,first);
        verify(repository).insertReceiptLine(receipt,BRANCH,second);
        verify(repository).lockItem(BRANCH,SUGAR);
        verify(repository).lockItem(BRANCH,CUPS);
        verify(repository).postReceipt(receipt,MANAGER.id());
        verify(repository).insertReceiptMovement(SUGAR,line1,first.quantity(),bd("100"),first.unitCost(),MANAGER.id(),"Nhập hàng theo phiếu NK-0001");
        verify(repository).insertReceiptMovement(CUPS,line2,second.quantity(),BigDecimal.ZERO,second.unitCost(),MANAGER.id(),"Nhập hàng theo phiếu NK-0001");
    }

    private InventoryItemView item(UUID id, UUID unit, String sku, String name, String category, String unitName, String quantity, long version) {
        return new InventoryItemView(id,sku,name,category,unit,unitName,"AUTO_ON_SALE",bd(quantity),bd("2"),version,true,version>0,"IN_STOCK");
    }
    private StockMovementView movement(String kind,String delta,String after,String reason) {
        return new StockMovementView(MOVE,AT,kind,bd(delta),bd(after),null,kind,MANAGER.username(),reason,null,null,null,null);
    }
    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
