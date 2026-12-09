/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra dữ liệu kho và đảm bảo các ca từ chối không ghi biến động.
 */
package com.gcmb.backend.inventory.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.InventoryDtos.*;
import com.gcmb.backend.inventory.repository.InventoryRepository;
import com.gcmb.backend.inventory.repository.InventoryRepository.LockedItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class InventoryReportTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ITEM = UUID.fromString("d8283bc2-3633-3970-9227-ce68422ac99d");
    private static final UUID UNIT = UUID.fromString("531ae1c8-3703-36af-a00c-480718d01234");
    private static final UUID ABSENT = UUID.fromString("c22c0e9f-836b-33b7-b90f-e48c56a806f3");
    private static final Identity MANAGER = new Identity(UUID.fromString("00000000-0000-4000-8000-000000000003"),
            "qlcs.hoabang", "BRANCH_MANAGER", "/", BRANCH, "Hoa Bằng");
    private static final Identity RECEPTIONIST = new Identity(MANAGER.id(), "builanhan",
            "RECEPTIONIST", "/", BRANCH, "Hoa Bằng");
    private static final Instant NOW = Instant.parse("2026-12-10T02:00:00Z");

    static Stream<Arguments> stockScenarios() {
        return Stream.of(
            Arguments.of("INM-002", 1, "create", MANAGER, null, ITEM, false, false, false, false, false, 400, "Vui lòng bổ sung thông tin mặt hàng."),
            Arguments.of("INM-009", 1, "item", MANAGER, null, ABSENT, false, false, false, false, false, 404, "Không tìm thấy mặt hàng kho tại cơ sở này."),
            Arguments.of("INM-012", 1, "update", MANAGER, new InventoryItemCommand("NUOC-SUOI-500ML", "Nước suối 500ml", "OTHER", UNIT, "AUTO_ON_SALE", new BigDecimal("3"), true, null), ABSENT, false, false, false, false, false, 404, "Không tìm thấy mặt hàng kho tại cơ sở này."),
            Arguments.of("INM-013", 1, "update", MANAGER, new InventoryItemCommand("NUOC-SUOI-500ML", "   ", "OTHER", UNIT, "AUTO_ON_SALE", new BigDecimal("3"), true, null), ITEM, false, false, false, false, false, 400, "Vui lòng bổ sung tên mặt hàng."),
            Arguments.of("INM-015", 1, "update", MANAGER, new InventoryItemCommand("NUOC-SUOI-500ML", "Nước suối 500ml", "OTHER", UNIT, "AUTO_ON_SALE", new BigDecimal("3"), true, null), ITEM, true, false, false, false, false, 403, "Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("INM-016", 1, "update", RECEPTIONIST, new InventoryItemCommand("NUOC-SUOI-500ML", "Nước suối 500ml", "OTHER", UNIT, "AUTO_ON_SALE", new BigDecimal("3"), true, null), ITEM, false, false, false, false, false, 403, "Bạn không có quyền cập nhật đối với mặt hàng kho."),
            Arguments.of("INM-019", 1, "delete", MANAGER, null, ABSENT, false, false, false, false, false, 404, "Không tìm thấy mặt hàng kho tại cơ sở này."),
            Arguments.of("INM-020", 1, "delete", MANAGER, null, ITEM, false, false, false, true, false, 409, "Mặt hàng đang được gắn với món F&B đang bán. Hãy ngừng bán hoặc bỏ liên kết trước khi xóa."),
            Arguments.of("INM-021", 1, "delete", MANAGER, null, ITEM, true, false, false, false, false, 403, "Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("INM-022", 1, "delete", RECEPTIONIST, null, ITEM, false, false, false, false, false, 403, "Bạn không có quyền xóa đối với mặt hàng kho."),
            Arguments.of("INM-024", 1, "receive", MANAGER, null, ITEM, false, false, false, false, false, 400, "Vui lòng bổ sung thông tin phiếu nhập."),
            Arguments.of("INM-025", 1, "receive", MANAGER, new StockReceiptCommand(null, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(ITEM, new BigDecimal("2.5"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, false, false, false, false, false, 400, "Vui lòng nhập ngày nhận hàng."),
            Arguments.of("INM-025", 2, "receive", MANAGER, new StockReceiptCommand(NOW, null, "   ", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(ITEM, new BigDecimal("2.5"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, false, false, false, false, false, 400, "Vui lòng bổ sung nhà cung cấp."),
            Arguments.of("INM-025", 3, "receive", MANAGER, new StockReceiptCommand(NOW, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of()), ITEM, false, false, false, false, false, 400, "Thêm ít nhất một mặt hàng vào phiếu nhập."),
            Arguments.of("INM-026", 1, "receive", MANAGER, new StockReceiptCommand(NOW, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(null, new BigDecimal("2.5"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, false, false, false, false, false, 400, "Vui lòng chọn mặt hàng cho từng dòng nhập."),
            Arguments.of("INM-027", 1, "receive", MANAGER, new StockReceiptCommand(NOW, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(ITEM, new BigDecimal("2.5"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, false, false, true, false, false, 409, "Một mặt hàng đã ngừng dùng hoặc không thuộc cơ sở này. Hãy tải lại danh sách."),
            Arguments.of("INM-028", 1, "receive", MANAGER, new StockReceiptCommand(NOW, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(ITEM, new BigDecimal("0"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, false, false, false, false, false, 400, "Số lượng nhận phải lớn hơn 0 và tối đa 3 chữ số thập phân."),
            Arguments.of("INM-028", 2, "receive", MANAGER, new StockReceiptCommand(NOW, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(ITEM, new BigDecimal("-1"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, false, false, false, false, false, 400, "Số lượng nhận phải lớn hơn 0 và tối đa 3 chữ số thập phân."),
            Arguments.of("INM-029", 1, "receive", MANAGER, new StockReceiptCommand(NOW, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(ITEM, new BigDecimal("2.5"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, true, false, false, false, false, 403, "Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("INM-030", 1, "receive", RECEPTIONIST, new StockReceiptCommand(NOW, null, "Nhà phân phối Hoa Bằng", "HB-NHAP-20261210", List.of(new ReceiptLineCommand(ITEM, new BigDecimal("2.5"), new BigDecimal("1000"), LocalDate.of(2027,12,10)))), ITEM, false, false, false, false, false, 403, "Bạn không có quyền tạo đối với phiếu nhập kho."),
            Arguments.of("INM-033", 1, "adjust", MANAGER, new StockAdjustmentCommand(null, NOW, 2L, new BigDecimal("10"), new BigDecimal("12"), "Kiểm kê tăng"), ITEM, false, false, false, false, false, 400, "Vui lòng chọn mặt hàng cần kiểm kê."),
            Arguments.of("INM-033", 2, "adjust", MANAGER, new StockAdjustmentCommand(ITEM, null, 2L, new BigDecimal("10"), new BigDecimal("12"), "Kiểm kê tăng"), ITEM, false, false, false, false, false, 400, "Vui lòng nhập thời điểm kiểm kê."),
            Arguments.of("INM-034", 1, "adjust", MANAGER, new StockAdjustmentCommand(ITEM, NOW, 2L, new BigDecimal("10"), new BigDecimal("-0.001"), "Kiểm kê tăng"), ITEM, false, false, false, false, false, 400, "Tồn thực tế phải lớn hơn hoặc bằng 0 và tối đa 3 chữ số thập phân."),
            Arguments.of("INM-035", 1, "adjust", MANAGER, new StockAdjustmentCommand(ITEM, NOW, 2L, new BigDecimal("10"), new BigDecimal("12"), "   "), ITEM, false, false, false, false, false, 400, "Vui lòng bổ sung lý do điều chỉnh."),
            Arguments.of("INM-036", 1, "adjust", MANAGER, new StockAdjustmentCommand(ABSENT, NOW, 2L, new BigDecimal("10"), new BigDecimal("12"), "Kiểm kê tăng"), ABSENT, false, false, false, false, false, 404, "Không tìm thấy mặt hàng kho tại cơ sở này."),
            Arguments.of("INM-036", 2, "adjust", MANAGER, new StockAdjustmentCommand(ITEM, NOW, 2L, new BigDecimal("10"), new BigDecimal("12"), "Kiểm kê tăng"), ITEM, false, true, false, false, false, 409, "Mặt hàng đã ngừng sử dụng nên không thể điều chỉnh tồn."),
            Arguments.of("INM-037", 1, "adjust", MANAGER, new StockAdjustmentCommand(ITEM, NOW, 2L, new BigDecimal("10"), new BigDecimal("12"), "Kiểm kê tăng"), ITEM, false, false, false, false, true, 409, "Tồn kho đã thay đổi từ 10 thành 11 Cái. Vui lòng kiểm tra lại trước khi xác nhận điều chỉnh."),
            Arguments.of("INM-038", 1, "adjust", MANAGER, new StockAdjustmentCommand(ITEM, NOW, 2L, new BigDecimal("10"), new BigDecimal("12"), "Kiểm kê tăng"), ITEM, true, false, false, false, false, 403, "Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.")
        );
    }

    @ParameterizedTest(name = "{0} | biến thể {1} | {2}")
    @MethodSource("stockScenarios")
    void rejectsInvalidStockOperation(String caseId, int variant, String operation, Identity actor,
            Object command, UUID target, boolean suspended, boolean inactive, boolean invalidReceiptItem,
            boolean linkedMenu, boolean stale, int expectedStatus, String expectedMessage) {
        var repository = mock(InventoryRepository.class);
        var service = new InventoryService(repository, null, null, null);
        if (actor == MANAGER && !"item".equals(operation)) {
            when(repository.activeBranch(BRANCH)).thenReturn(!suspended);
        }
        if (suspended) when(repository.branchName(BRANCH)).thenReturn("Hoa Bằng");
        if (Set.of("INM-013", "INM-020", "INM-037").contains(caseId) || inactive) {
            when(repository.lockItem(BRANCH, ITEM)).thenReturn(new LockedItem(ITEM, UNIT, !inactive,
                    new BigDecimal(stale ? "11" : "10"), stale ? 3L : 2L));
        }
        if (linkedMenu) when(repository.hasActiveMenuLink(ITEM)).thenReturn(true);
        if ("INM-028".equals(caseId) || stale) {
            when(repository.get(BRANCH, ITEM)).thenReturn(new InventoryItemView(ITEM, "NUOC-SUOI-500ML",
                    "Nước suối 500ml", "OTHER", UNIT, "Cái", "AUTO_ON_SALE",
                    new BigDecimal(stale ? "11" : "100"), new BigDecimal("3"), stale ? 3L : 2L,
                    true, true, "IN_STOCK"));
        }

        var failure = assertThrows(ResponseStatusException.class, () -> {
            switch (operation) {
                case "create" -> service.create(actor, (InventoryItemCommand) command);
                case "item" -> service.item(actor, target);
                case "update" -> service.update(actor, target, (InventoryItemCommand) command);
                case "delete" -> service.delete(actor, target);
                case "receive" -> service.receive(actor, (StockReceiptCommand) command, null);
                case "adjust" -> service.adjust(actor, (StockAdjustmentCommand) command, null);
                default -> throw new IllegalArgumentException(operation);
            }
        });
        assertThat(failure.getStatusCode().value()).isEqualTo(expectedStatus);
        assertThat(failure.getReason()).isEqualTo(expectedMessage);
        Set<String> writes = Set.of("create", "update", "archive", "insertReceipt", "insertReceiptLine",
                "postReceipt", "insertReceiptMovement", "insertAdjustment");
        assertThat(mockingDetails(repository).getInvocations())
                .noneMatch(call -> writes.contains(call.getMethod().getName()));
    }
}
