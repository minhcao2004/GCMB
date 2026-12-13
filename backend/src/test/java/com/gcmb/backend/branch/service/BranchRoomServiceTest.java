package com.gcmb.backend.branch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.branch.dto.RoomCommand;
import com.gcmb.backend.branch.dto.RoomView;
import com.gcmb.backend.branch.repository.BranchRoomRepository;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class BranchRoomServiceTest {

    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ROOM_TYPE = UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
    private static final UUID ROOM = UUID.fromString("54145515-70c3-4cda-ae02-70be7062a103");
    private static final Identity MANAGER = new Identity(
            UUID.fromString("00000000-0000-4000-8000-000000000001"),
            "qlcs.hoabang", "BRANCH_MANAGER", "/qlcs", BRANCH, "Hoa Bằng");
    private static final String DESCRIPTION = "Phòng chiếu riêng cho nhóm nhỏ";

    @Mock
    private BranchRoomRepository repository;

    @Test
    @DisplayName("RM-001 | tạo phòng CINEMA-03 tại Hoa Bằng")
    void createRoomUsesManagerBranchAndValidatedCommand() {
        var command = new RoomCommand("CINEMA-03", "Phòng chiếu Hoa Bằng 03", 1, ROOM_TYPE, 4, DESCRIPTION);
        var persisted = new RoomView(ROOM, command.code(), command.name(), 1, ROOM_TYPE, "RT-QN",
                "Phòng chiếu riêng", "CINEMA", 4, DESCRIPTION, "AVAILABLE", null, null, null, null);
        when(repository.lockActiveRoomType(ROOM_TYPE)).thenReturn(true);
        when(repository.create(BRANCH, command)).thenReturn(persisted);

        var result = new BranchRoomService(repository).create(MANAGER, command);

        verify(repository).requireActive(BRANCH);
        verify(repository).lockActiveRoomType(ROOM_TYPE);
        verify(repository).codeExists(BRANCH, "CINEMA-03", null);
        verify(repository).create(BRANCH, command);
        assertThat(result).isEqualTo(persisted);
    }

    @ParameterizedTest(name = "{0} | thiếu {2}")
    @CsvSource({"RM-006, 04, Loại phòng", "RM-007, 05, Tầng"})
    void createRoomRejectsMissingRequiredField(String caseId, String roomNumber, String field) {
        Integer floor = "RM-007".equals(caseId) ? null : 1;
        UUID roomType = "RM-006".equals(caseId) ? null : ROOM_TYPE;
        var command = new RoomCommand("CINEMA-" + roomNumber, "Phòng chiếu Hoa Bằng " + roomNumber,
                floor, roomType, 4, DESCRIPTION);

        var error = assertThrows(ResponseStatusException.class,
                () -> new BranchRoomService(repository).create(MANAGER, command));

        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(error.getReason()).isEqualTo("Vui lòng bổ sung " + field + ".");
        verifyNoInteractions(repository);
    }
}
