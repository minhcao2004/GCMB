/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Các ca kiểm tra dữ liệu thực đơn đã đối chiếu Report 5.1.
 */
package com.gcmb.backend.inventory.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.MenuItemDtos.MenuItemCommand;
import com.gcmb.backend.inventory.dto.MenuItemDtos.MenuItemStatusCommand;
import com.gcmb.backend.inventory.dto.MenuItemDtos.MenuItemView;
import com.gcmb.backend.inventory.repository.MenuItemRepository;
import java.math.BigDecimal;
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

class MenuItemReportTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ITEM = UUID.fromString("38f8adbd-83fb-3d9b-8b1e-b2d0c263adcb");
    private static final UUID WATER = UUID.fromString("f6aa9d9c-6abf-3da1-8cd0-cc6f0a030001");
    private static final UUID ACTOR = UUID.fromString("00000000-0000-4000-8000-000000000002");

    static Stream<Arguments> menuScenarios() {
        return Stream.of(
            Arguments.of("FSM-003", "create", "Trà đào cam sả", "PREPARED", new BigDecimal("0"), false, false, false, false, 200, null),
            Arguments.of("FSM-004", "create", "   ", "PREPARED", new BigDecimal("25000"), false, false, false, false, 400, "Vui lòng bổ sung tên món."),
            Arguments.of("FSM-005", "create", "Trà đào cam sả", "PREPARED", null, false, false, false, false, 400, "Vui lòng bổ sung giá bán."),
            Arguments.of("FSM-006", "create", "Trà đào cam sả", "PREPARED", new BigDecimal("-1"), false, false, false, false, 400, "Giá bán phải lớn hơn hoặc bằng 0."),
            Arguments.of("FSM-007", "create", "Nước suối đóng chai 500 ml", "PACKAGED", new BigDecimal("25000"), false, false, false, false, 400, "Vui lòng bổ sung mặt hàng kho."),
            Arguments.of("FSM-008", "create", "Nước suối đóng chai 500 ml", "PACKAGED", new BigDecimal("25000"), true, false, false, false, 400, "Mặt hàng kho không tồn tại, đã ngừng dùng hoặc ngoài cơ sở được phân quyền."),
            Arguments.of("FSM-009", "create", "Trà đào cam sả", "PREPARED", new BigDecimal("25000"), false, false, false, true, 403, "Bạn không có quyền tạo món đối với thực đơn."),
            Arguments.of("FSM-010", "create", "Trà đào cam sả", "PREPARED", new BigDecimal("25000"), false, true, false, false, 403, "Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("FSM-018", "update", "Nước suối đóng chai 500 ml", "PACKAGED", new BigDecimal("25000"), true, false, true, false, 404, "Không tìm thấy món trong cơ sở được phân quyền."),
            Arguments.of("FSM-019", "update", "   ", "PACKAGED", new BigDecimal("25000"), true, false, false, false, 400, "Vui lòng bổ sung tên món."),
            Arguments.of("FSM-020", "update", "Nước suối đóng chai 500 ml", "PACKAGED", new BigDecimal("-1"), true, false, false, false, 400, "Giá bán phải lớn hơn hoặc bằng 0."),
            Arguments.of("FSM-023", "status", "Trà đào cam sả", "PREPARED", new BigDecimal("25000"), false, false, false, false, 400, "Vui lòng chọn trạng thái bán hợp lệ."),
            Arguments.of("FSM-024", "status", "Trà đào cam sả", "PREPARED", new BigDecimal("25000"), false, false, true, false, 404, "Không tìm thấy món trong cơ sở được phân quyền."),
            Arguments.of("FSM-026", "delete", "Trà đào cam sả", "PREPARED", new BigDecimal("25000"), false, false, true, false, 404, "Không tìm thấy món trong cơ sở được phân quyền."),
            Arguments.of("FSM-027", "delete", "Trà đào cam sả", "PREPARED", new BigDecimal("25000"), false, true, false, false, 403, "Cơ sở Hoa Bằng đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.")
        );
    }

    @ParameterizedTest(name = "{0} | {1}")
    @MethodSource("menuScenarios")
    void validatesMenuOperation(String caseId, String operation, String name, String kind, BigDecimal price,
            boolean linkedStock, boolean suspended, boolean missing, boolean wrongRole,
            int expectedStatus, String expectedMessage) {
        var repository = mock(MenuItemRepository.class);
        var actor = new Identity(ACTOR, wrongRole ? "builanhan" : "qlcs.hoabang",
                wrongRole ? "RECEPTIONIST" : "BRANCH_MANAGER", "/", BRANCH, "Hoa Bằng");
        var service = new MenuItemService(repository, null);
        var command = new MenuItemCommand(name, "Đồ uống", kind, linkedStock ? WATER : null,
                price, true, "Đồ uống phục vụ tại phòng chiếu", false);
        var existing = view(new MenuItemCommand("Nước suối đóng chai 500 ml", "Đồ uống", "PACKAGED",
                WATER, BigDecimal.valueOf(15000), true, "Chai 500 ml", false));

        if (!wrongRole && !"FSM-023".equals(caseId)) {
            when(repository.activeBranch(BRANCH)).thenReturn(!suspended);
        }
        if (suspended) when(repository.branchName(BRANCH)).thenReturn("Hoa Bằng");
        if ("update".equals(operation)) {
            when(repository.get(BRANCH, ITEM)).thenReturn(missing ? null : existing);
        }
        if (Set.of("FSM-003", "FSM-005", "FSM-006", "FSM-007", "FSM-008", "FSM-020").contains(caseId)) {
            when(repository.categories(BRANCH)).thenReturn(List.of("Đồ uống"));
        }
        if (expectedStatus == 200) when(repository.create(BRANCH, command, null)).thenReturn(view(command));

        if (expectedStatus == 200) {
            var result = service.create(actor, command, null);
            assertThat(result.salePrice()).isEqualByComparingTo(BigDecimal.ZERO);
            assertThat(result.name()).isEqualTo(name);
            verify(repository).create(BRANCH, command, null);
            return;
        }

        var failure = assertThrows(ResponseStatusException.class, () -> {
            switch (operation) {
                case "create" -> service.create(actor, command, null);
                case "update" -> service.update(actor, ITEM, command, null);
                case "status" -> service.changeStatus(actor, ITEM,
                        new MenuItemStatusCommand("FSM-023".equals(caseId) ? null : false));
                case "delete" -> service.delete(actor, ITEM);
                default -> throw new IllegalArgumentException(operation);
            }
        });
        assertThat(failure.getStatusCode().value()).isEqualTo(expectedStatus);
        assertThat(failure.getReason()).isEqualTo(expectedMessage);
        Set<String> forbidden = switch (operation) {
            case "status" -> Set.of("create", "update", "softDelete");
            case "delete" -> missing ? Set.of("create", "update", "changeStatus")
                    : Set.of("create", "update", "changeStatus", "softDelete");
            default -> Set.of("create", "update", "changeStatus", "softDelete");
        };
        assertThat(mockingDetails(repository).getInvocations())
                .noneMatch(call -> forbidden.contains(call.getMethod().getName()));
    }

    private static MenuItemView view(MenuItemCommand command) {
        return new MenuItemView(ITEM, "MON-HB-001", command.name(), command.category(), command.kind(),
                command.inventoryItemId(), null, null, null, null, null, command.salePrice(),
                command.active(), null, command.description(), null, null, null);
    }
}

