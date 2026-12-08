package com.gcmb.backend.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentCategoryDtos.Command;
import com.gcmb.backend.inventory.dto.EquipmentCategoryDtos.View;
import com.gcmb.backend.inventory.repository.EquipmentCategoryRepository;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class EquipmentCategoryServiceTest {

    private static final Identity MANAGER = new Identity(
            UUID.fromString("b8636a47-d185-472e-9cac-39410756fc01"),
            "qlcc", "HEAD_OFFICE_MANAGER", "/qlcc", null, null);
    private static final Command LIGHTING = new Command(
            "EQ-LIGHT-STAGE", "Thiết bị ánh sáng sân khấu", "Đèn sân khấu và bộ điều khiển ánh sáng");

    @Mock
    private EquipmentCategoryRepository repository;

    private static final UUID HANOI = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID SAIGON = UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID CATEGORY = UUID.fromString("423c7364-ae76-c86e-adbd-4778f925c0d1");
    private static final Identity BRANCH_MANAGER = new Identity(MANAGER.id(), "qlcs.hoabang",
            "BRANCH_MANAGER", "/", HANOI, "Hoa Bằng");
    private static final Identity RECEPTIONIST = new Identity(MANAGER.id(), "builanhan",
            "RECEPTIONIST", "/", HANOI, "Hoa Bằng");

    static Stream<Arguments> rejectedCategoryOperations() {
        return Stream.of(
            Arguments.of("ECM-002", "create", MANAGER, null, null, null, 400, "Vui lòng bổ sung thông tin nhóm thiết bị."),
            Arguments.of("ECM-005", "create", BRANCH_MANAGER, null, LIGHTING, null, 403, "Bạn không có quyền tạo đối với nhóm thiết bị."),
            Arguments.of("ECM-010", "list", BRANCH_MANAGER, SAIGON, LIGHTING, null, 403, "Bạn không có quyền xem đối với nhóm thiết bị."),
            Arguments.of("ECM-011", "list", RECEPTIONIST, null, LIGHTING, null, 403, "Bạn không có quyền xem đối với nhóm thiết bị."),
            Arguments.of("ECM-013", "update", MANAGER, null, new Command("   ", "Thiết bị âm thanh sân khấu", "Loa và micro không dây"), null, 400, "Vui lòng bổ sung mã nhóm thiết bị."),
            Arguments.of("ECM-014", "update", MANAGER, null, new Command("EQ-AUDIO-STAGE", "   ", "Loa và micro không dây"), null, 400, "Vui lòng bổ sung tên nhóm thiết bị."),
            Arguments.of("ECM-015", "update", BRANCH_MANAGER, null, LIGHTING, null, 403, "Bạn không có quyền cập nhật đối với nhóm thiết bị."),
            Arguments.of("ECM-019", "status", MANAGER, null, LIGHTING, null, 400, "Vui lòng bổ sung trạng thái nhóm thiết bị."),
            Arguments.of("ECM-020", "status", RECEPTIONIST, null, LIGHTING, false, 403, "Bạn không có quyền đổi trạng thái đối với nhóm thiết bị."),
            Arguments.of("ECM-022", "delete", BRANCH_MANAGER, null, LIGHTING, null, 403, "Bạn không có quyền xóa đối với nhóm thiết bị."),
            Arguments.of("ECM-024", "delete", RECEPTIONIST, null, LIGHTING, null, 403, "Bạn không có quyền xóa đối với nhóm thiết bị.")
        );
    }

    @ParameterizedTest(name = "{0} | từ chối thao tác {1}")
    @MethodSource("rejectedCategoryOperations")
    void rejectsCategoryOperationBeforeRepository(String caseId, String operation, Identity actor, UUID branch,
            Command command, Boolean active, int status, String expectedMessage) {
        var service = new EquipmentCategoryService(repository);
        var failure = assertThrows(ResponseStatusException.class, () -> {
            switch (operation) {
                case "create" -> service.create(actor, branch, command);
                case "list" -> service.list(actor, branch, "", null);
                case "update" -> service.update(actor, branch, CATEGORY, command);
                case "status" -> service.setActive(actor, branch, CATEGORY, active);
                case "delete" -> service.delete(actor, branch, CATEGORY);
                default -> throw new IllegalArgumentException(operation);
            }
        });
        assertThat(failure.getStatusCode().value()).isEqualTo(status);
        assertThat(failure.getReason()).isEqualTo(expectedMessage);
        verifyNoInteractions(repository);
    }

    @Test
    @DisplayName("ECM-001 | chuẩn hóa nhóm thiết bị ánh sáng sân khấu")
    void createTrimsBusinessFields() {
        var input = new Command(" " + LIGHTING.code() + " ", " " + LIGHTING.name() + " ",
                " " + LIGHTING.description() + " ");
        var persisted = new View(UUID.fromString("b8636a47-d185-472e-9cac-39410756fc02"), null,
                LIGHTING.code(), LIGHTING.name(), LIGHTING.description(), true, 0,
                OffsetDateTime.parse("2026-12-01T16:00:00+07:00"));
        when(repository.create(null, LIGHTING)).thenReturn(persisted);

        var result = new EquipmentCategoryService(repository).create(MANAGER, null, input);

        verify(repository).create(null, LIGHTING);
        assertThat(result).isEqualTo(persisted);
    }

    @ParameterizedTest(name = "ECM-003 | mã [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void createRejectsMissingOrBlankCode(String code) {
        assertRejected(new Command(code, LIGHTING.name(), " " + LIGHTING.description() + " "),
                "Vui lòng bổ sung mã nhóm thiết bị.");
    }

    @ParameterizedTest(name = "ECM-004 | tên [{0}]")
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void createRejectsMissingOrBlankName(String name) {
        assertRejected(new Command(LIGHTING.code(), name, " " + LIGHTING.description() + " "),
                "Vui lòng bổ sung tên nhóm thiết bị.");
    }

    private void assertRejected(Command command, String message) {
        var error = assertThrows(ResponseStatusException.class,
                () -> new EquipmentCategoryService(repository).create(MANAGER, null, command));
        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(error.getReason()).isEqualTo(message);
        verifyNoInteractions(repository);
    }

    static Stream<Arguments> categoryReadsAndMutations() {
        return Stream.of(6,7,8,9,12,16,17,18,21,23)
                .map(number -> Arguments.of(String.format("ECM-%03d", number), number));
    }

    @ParameterizedTest(name = "{0} | danh mục và thao tác toàn chuỗi")
    @MethodSource("categoryReadsAndMutations")
    void executesCategoryReadOrMutation(String caseId, int number) {
        var service = new EquipmentCategoryService(repository);
        var command = new Command("EQ-AUDIO-STAGE", "Thiết bị âm thanh sân khấu", "Loa và micro không dây");
        boolean active = number != 8 && number != 16 && number != 18;
        var expected = new View(CATEGORY, null, command.code(), command.name(), command.description(), active,
                number == 21 ? 0 : 2, OffsetDateTime.parse("2026-12-01T16:00:00+07:00"));
        if (number <= 9) {
            String rawSearch = number == 8 ? " AUDIO-STAGE " : number == 9 ? "Nhóm màn hình cong phòng chiếu chưa mở" : "";
            String normalized = rawSearch.trim();
            Boolean filter = number == 8 ? false : null;
            var resultRows = number == 9 ? java.util.List.<View>of() : java.util.List.of(expected);
            when(repository.list(null, normalized, filter)).thenReturn(resultRows);
            var actual = service.list(number == 7 ? BRANCH_MANAGER : MANAGER, number == 7 ? HANOI : null,
                    rawSearch, filter);
            assertThat(actual).isSameAs(resultRows);
            verify(repository).list(null, normalized, filter);
        } else if (number == 12) {
            when(repository.update(null, CATEGORY, command)).thenReturn(expected);
            var actual = service.update(MANAGER, null, CATEGORY,
                    new Command(command.code(), " " + command.name() + " ", " " + command.description() + " "));
            assertThat(actual).isEqualTo(expected);
            verify(repository).update(null, CATEGORY, command);
        } else if (number <= 18) {
            when(repository.setActive(null, CATEGORY, active)).thenReturn(expected);
            var actual = service.setActive(MANAGER, null, CATEGORY, active);
            assertThat(actual.active()).isEqualTo(active);
            assertThat(actual.assetCount()).isEqualTo(2);
            verify(repository).setActive(null, CATEGORY, active);
        } else {
            when(repository.deleteUnused(null, CATEGORY)).thenReturn(number == 21);
            if (number == 23) {
                var failure = assertThrows(ResponseStatusException.class, () -> service.delete(MANAGER, null, CATEGORY));
                assertThat(failure.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                assertThat(failure.getReason()).isEqualTo("Không thể thực hiện cách xóa này vì sẽ làm mất hoặc thay đổi dữ liệu liên quan. Lịch sử nghiệp vụ và các bản ghi liên quan phải được giữ nguyên.");
            } else service.delete(MANAGER, null, CATEGORY);
            verify(repository).deleteUnused(null, CATEGORY);
        }
        org.mockito.Mockito.verifyNoMoreInteractions(repository);
    }
}
