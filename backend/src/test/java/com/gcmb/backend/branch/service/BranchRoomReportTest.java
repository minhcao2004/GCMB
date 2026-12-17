/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm thử các thao tác phòng theo mã TC trong Report 5.1.
 */
package com.gcmb.backend.branch.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.branch.dto.RoomCommand;
import com.gcmb.backend.branch.dto.RoomStatusCommand;
import com.gcmb.backend.branch.dto.RoomView;
import com.gcmb.backend.branch.repository.BranchRoomRepository;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BranchRoomReportTest {
    @ParameterizedTest(name = "RM-029 | trạng thái {0}")
    @org.junit.jupiter.params.provider.ValueSource(strings = {"AVAILABLE", "UNDER_MAINTENANCE", "INACTIVE"})
    void preservesStatusCommandAndActor(String status) {
        var repository = mock(BranchRoomRepository.class);
        var command = new RoomStatusCommand(status, "Điều chỉnh lịch vận hành phòng chiếu", null);
        var updated = new RoomView(ROOM, "Q01", "Phòng chiếu Q01", 1, ROOM_TYPE, "RT-QN", "Queen", "PRIVATE", 4,
                "Phòng riêng có ghế đôi", status, command.reason(), null, "VACANT", "MR-HB-Q01");
        when(repository.changeStatus(BRANCH, ROOM, MANAGER.id(), command)).thenReturn(updated);
        var result = new BranchRoomService(repository).status(MANAGER, ROOM, command);
        assertThat(result).isSameAs(updated);
        assertThat(result.operatingStatus()).isEqualTo(status);
        assertThat(result.statusReason()).isEqualTo(command.reason());
        verify(repository).requireActive(BRANCH);
        verify(repository).changeStatus(BRANCH, ROOM, MANAGER.id(), command);
        verifyNoMoreInteractions(repository);
    }
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ROOM_TYPE = UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
    private static final UUID ROOM = UUID.fromString("cec0740f-5b44-4d13-9c7b-2de627b23b5f");
    private static final UUID ABSENT = UUID.fromString("1c5f24cc-c116-3ea7-b15b-dcd94c8c157b");
    private static final Identity MANAGER = new Identity(UUID.fromString("00000000-0000-4000-8000-000000000001"),
            "qlcs.hoabang", "BRANCH_MANAGER", "/", BRANCH, "GenZ Cinema Hoa Bằng");
    private static final Identity NO_BRANCH = new Identity(MANAGER.id(), MANAGER.username(),
            MANAGER.role(), "/", null, null);
    private static final OffsetDateTime READY_AT = OffsetDateTime.parse("2026-12-10T12:00:00+07:00");

    static Stream<Arguments> roomScenarios() {
        return Stream.of(
            Arguments.of("RM-002", 1, "create", MANAGER, null, null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Thông tin phòng."),
            Arguments.of("RM-003", 1, "create", null, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 403, "Bạn không có quyền tạo đối với phòng."),
            Arguments.of("RM-003", 2, "create", NO_BRANCH, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 403, "Bạn không có quyền tạo đối với phòng."),
            Arguments.of("RM-004", 1, "create", MANAGER, new RoomCommand(null, "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Mã phòng."),
            Arguments.of("RM-004", 2, "create", MANAGER, new RoomCommand("", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Mã phòng."),
            Arguments.of("RM-004", 3, "create", MANAGER, new RoomCommand("   ", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Mã phòng."),
            Arguments.of("RM-005", 1, "create", MANAGER, new RoomCommand("CINEMA-04", null, 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Tên phòng."),
            Arguments.of("RM-005", 2, "create", MANAGER, new RoomCommand("CINEMA-04", "", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Tên phòng."),
            Arguments.of("RM-005", 3, "create", MANAGER, new RoomCommand("CINEMA-04", "   ", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Tên phòng."),
            Arguments.of("RM-008", 1, "create", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, null, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Sức chứa."),
            Arguments.of("RM-008", 2, "create", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, -1, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Sức chứa phải là số nguyên lớn hơn 0."),
            Arguments.of("RM-008", 3, "create", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 0, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Sức chứa phải là số nguyên lớn hơn 0."),
            Arguments.of("RM-008", 4, "create", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 1, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 200, null),
            Arguments.of("RM-009", 1, "create", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thống âm thanh Dolby Atmos. Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thốngA", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 200, null),
            Arguments.of("RM-009", 2, "create", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thống âm thanh Dolby Atmos. Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thống A", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Tên phòng chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("RM-010", 1, "create", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, true, false, false, false, 403, "Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("RM-011", 1, "create", MANAGER, new RoomCommand("CINEMA-03", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, true, false, false, 409, "Mã phòng “CINEMA-03” đã tồn tại trong cơ sở GenZ Cinema Hoa Bằng. Vui lòng nhập mã khác."),
            Arguments.of("RM-012", 1, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 200, null),
            Arguments.of("RM-013", 1, "update", MANAGER, null, null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Thông tin phòng."),
            Arguments.of("RM-014", 1, "update", MANAGER, new RoomCommand(null, "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Mã phòng."),
            Arguments.of("RM-014", 2, "update", MANAGER, new RoomCommand("Q01", null, 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Tên phòng."),
            Arguments.of("RM-014", 3, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Hoa Bằng 04", 1, null, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Loại phòng."),
            Arguments.of("RM-014", 4, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Hoa Bằng 04", null, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Tầng."),
            Arguments.of("RM-015", 1, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 0, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Sức chứa phải là số nguyên lớn hơn 0."),
            Arguments.of("RM-015", 2, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 1, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 200, null),
            Arguments.of("RM-016", 1, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thống âm thanh Dolby Atmos. Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thốngA", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 200, null),
            Arguments.of("RM-016", 2, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thống âm thanh Dolby Atmos. Phòng chiếu Premium Hoa Bằng dành cho nhóm bạn và gia đình, trang bị ghế đôi và hệ thống A", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 400, "Tên phòng chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("RM-017", 1, "update", MANAGER, new RoomCommand("CINEMA-04", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ABSENT, false, false, false, false, 404, "Không tìm thấy phòng"),
            Arguments.of("RM-018", 1, "update", NO_BRANCH, new RoomCommand("Q01", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, false, false, false, 403, "Bạn không có quyền cập nhật đối với phòng."),
            Arguments.of("RM-019", 1, "update", MANAGER, new RoomCommand("Q01", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, true, false, false, false, 403, "Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("RM-020", 1, "update", MANAGER, new RoomCommand("CINEMA-03", "Phòng chiếu Hoa Bằng 04", 1, ROOM_TYPE, 4, "Phòng riêng có ghế đôi và âm thanh Dolby Atmos"), null, ROOM, false, true, false, false, 409, "Mã phòng “CINEMA-03” đã tồn tại trong cơ sở GenZ Cinema Hoa Bằng. Vui lòng nhập mã khác."),
            Arguments.of("RM-021", 1, "delete", MANAGER, null, null, ROOM, false, false, false, false, 200, null),
            Arguments.of("RM-022", 1, "delete", MANAGER, null, null, ROOM, false, false, true, false, 409, "Không thể thực hiện cách xóa này vì sẽ làm mất hoặc thay đổi dữ liệu liên quan. Lịch sử nghiệp vụ và các bản ghi liên quan phải được giữ nguyên."),
            Arguments.of("RM-023", 1, "delete", NO_BRANCH, null, null, ROOM, false, false, false, false, 403, "Bạn không có quyền xóa đối với phòng."),
            Arguments.of("RM-024", 1, "delete", MANAGER, null, null, ROOM, true, false, false, false, 403, "Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("RM-025", 1, "list", MANAGER, null, null, ROOM, false, false, false, false, 200, null),
            Arguments.of("RM-026", 1, "list", MANAGER, null, null, ROOM, false, false, false, true, 200, null),
            Arguments.of("RM-027", 1, "list", null, null, null, ROOM, false, false, false, false, 403, "Bạn không có quyền xem đối với phòng."),
            Arguments.of("RM-027", 2, "list", NO_BRANCH, null, null, ROOM, false, false, false, false, 403, "Bạn không có quyền xem đối với phòng."),
            Arguments.of("RM-028", 1, "types", NO_BRANCH, null, null, ROOM, false, false, false, false, 403, "Bạn không có quyền xem đối với danh mục loại phòng."),
            Arguments.of("RM-030", 1, "status", MANAGER, null, null, ROOM, false, false, false, false, 400, "Vui lòng bổ sung Trạng thái phòng."),
            Arguments.of("RM-031", 1, "status", MANAGER, null, new RoomStatusCommand(null, "Kiểm tra phòng trước ca phục vụ buổi tối", READY_AT), ROOM, false, false, false, false, 400, "Vui lòng bổ sung Trạng thái phòng."),
            Arguments.of("RM-031", 2, "status", MANAGER, null, new RoomStatusCommand("", "Kiểm tra phòng trước ca phục vụ buổi tối", READY_AT), ROOM, false, false, false, false, 400, "Vui lòng bổ sung Trạng thái phòng."),
            Arguments.of("RM-032", 1, "status", MANAGER, null, new RoomStatusCommand("AVAILABLE", null, READY_AT), ROOM, false, false, false, false, 400, "Vui lòng bổ sung Lý do thay đổi."),
            Arguments.of("RM-032", 2, "status", MANAGER, null, new RoomStatusCommand("AVAILABLE", "", READY_AT), ROOM, false, false, false, false, 400, "Vui lòng bổ sung Lý do thay đổi."),
            Arguments.of("RM-032", 3, "status", MANAGER, null, new RoomStatusCommand("AVAILABLE", "   ", READY_AT), ROOM, false, false, false, false, 400, "Vui lòng bổ sung Lý do thay đổi."),
            Arguments.of("RM-033", 1, "status", NO_BRANCH, null, new RoomStatusCommand("AVAILABLE", "Kiểm tra phòng trước ca phục vụ buổi tối", READY_AT), ROOM, false, false, false, false, 403, "Bạn không có quyền thay đổi trạng thái đối với phòng."),
            Arguments.of("RM-034", 1, "status", MANAGER, null, new RoomStatusCommand("AVAILABLE", "Kiểm tra phòng trước ca phục vụ buổi tối", READY_AT), ABSENT, false, false, false, false, 404, "Không tìm thấy phòng trong cơ sở được phân quyền"),
            Arguments.of("RM-035", 1, "status", MANAGER, null, new RoomStatusCommand("AVAILABLE", "Kiểm tra phòng trước ca phục vụ buổi tối", READY_AT), ROOM, true, false, false, false, 403, "Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("RM-036", 1, "types", MANAGER, null, null, ROOM, false, false, false, false, 200, null)
        );
    }

    @ParameterizedTest(name = "{0} | biến thể {1} | {2}")
    @MethodSource("roomScenarios")
    void executesRoomScenario(String caseId, int variant, String operation, Identity actor,
            RoomCommand command, RoomStatusCommand statusCommand, UUID target, boolean suspended,
            boolean duplicate, boolean used, boolean empty, int expectedStatus, String expectedMessage) {
        BranchRoomRepository repository = mock(BranchRoomRepository.class);
        BranchRoomService service = new BranchRoomService(repository);
        if (command != null && command.roomTypeId() != null) {
            when(repository.lockActiveRoomType(command.roomTypeId())).thenReturn(true);
        }
        if (suspended) {
            doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."))
                    .when(repository).requireActive(BRANCH);
        }
        if (duplicate) when(repository.codeExists(BRANCH, command.code(), "create".equals(operation) ? null : target))
                .thenReturn(true);
        if ("delete".equals(operation) && actor == MANAGER && !suspended) {
            when(repository.delete(BRANCH, target)).thenReturn(!used);
        }
        if (expectedStatus == 200 && command != null) {
            RoomView room = room(command);
            if ("create".equals(operation)) when(repository.create(BRANCH, command)).thenReturn(room);
            if ("update".equals(operation)) when(repository.update(BRANCH, target, command)).thenReturn(room);
        }
        if (expectedStatus == 200 && "list".equals(operation)) {
            when(repository.list(BRANCH)).thenReturn(empty ? List.of() : List.of(room(
                    new RoomCommand("Q01", "Phòng Queen Hoa Bằng", 1, ROOM_TYPE, 4, "Phòng ghế đôi")),
                    room(new RoomCommand("Q02", "Phòng Queen Hoa Bằng 02", 1, ROOM_TYPE, 4, "Phòng ghế đôi"))));
        }
        if (expectedStatus == 200 && "types".equals(operation)) {
            when(repository.types()).thenReturn(List.of(room(
                    new RoomCommand("RT-QN", "Hạng Queen", 1, ROOM_TYPE, 4, "Phòng ghế đôi"))));
        }

        if (expectedStatus != 200) {
            ResponseStatusException error = assertThrows(ResponseStatusException.class,
                    () -> call(service, operation, actor, target, command, statusCommand));
            assertThat(error.getStatusCode().value()).isEqualTo(expectedStatus);
            assertThat(error.getReason()).isEqualTo(expectedMessage);
            Set<String> writes = Set.of("create", "update", "delete", "changeStatus");
            if (used) writes = Set.of("create", "update", "changeStatus");
            if (target.equals(ABSENT)) {
                writes = "update".equals(operation) ? Set.of("create", "delete", "changeStatus")
                        : Set.of("create", "update", "delete");
            }
            final Set<String> forbidden = writes;
            assertThat(mockingDetails(repository).getInvocations())
                    .noneMatch(invocation -> forbidden.contains(invocation.getMethod().getName()));
            return;
        }

        Object returned = call(service, operation, actor, target, command, statusCommand);
        switch (operation) {
            case "create" -> {
                assertThat(returned).isEqualTo(room(command));
                verify(repository).lockActiveRoomType(command.roomTypeId());
                verify(repository).create(BRANCH, command);
                verify(repository).requireActive(BRANCH);
            }
            case "update" -> {
                assertThat(returned).isEqualTo(room(command));
                verify(repository).lockActiveRoomType(command.roomTypeId());
                verify(repository).update(BRANCH, target, command);
                verify(repository).requireActive(BRANCH);
            }
            case "delete" -> {
                verify(repository).delete(BRANCH, target);
                verify(repository).requireActive(BRANCH);
            }
            case "list" -> {
                assertThat((List<?>) returned).hasSize(empty ? 0 : 2);
                verify(repository).list(BRANCH);
                verifyNoMoreInteractions(repository);
            }
            case "types" -> {
                assertThat((List<?>) returned).hasSize(1);
                verify(repository).types();
                verifyNoMoreInteractions(repository);
            }
            default -> throw new IllegalArgumentException(operation);
        }
    }

    private static Object call(BranchRoomService service, String operation, Identity actor, UUID target,
            RoomCommand command, RoomStatusCommand statusCommand) {
        return switch (operation) {
            case "create" -> service.create(actor, command);
            case "update" -> service.update(actor, target, command);
            case "list" -> service.list(actor);
            case "types" -> service.types(actor);
            case "status" -> service.status(actor, target, statusCommand);
            case "delete" -> { service.delete(actor, target); yield null; }
            default -> throw new IllegalArgumentException(operation);
        };
    }

    private static RoomView room(RoomCommand command) {
        return new RoomView(ROOM, command.code(), command.name(), command.floorNumber(), command.roomTypeId(),
                "RT-QN", "Hạng Queen", "CINEMA", command.capacity(), command.description(), "AVAILABLE",
                null, null, null, null);
    }
}
