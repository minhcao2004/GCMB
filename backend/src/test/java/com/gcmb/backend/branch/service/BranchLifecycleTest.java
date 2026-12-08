/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm tra trạng thái và phân công cơ sở theo Report 5.1.
 */
package com.gcmb.backend.branch.service;

import com.gcmb.backend.branch.dto.BranchDtos.StatusCommand;
import com.gcmb.backend.branch.repository.BranchRepository;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BranchLifecycleTest {
    static Stream<Arguments> states() {
        return Stream.of(
            Arguments.of("BRM-047", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, null, "Chọn Tạm ngừng hoặc Đã đóng."),
            Arguments.of("BRM-047", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand(null, "Bảo trì hệ thống điện và điều hòa"), "Chọn Tạm ngừng hoặc Đã đóng."),
            Arguments.of("BRM-047", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("ACTIVE", "Bảo trì hệ thống điện và điều hòa"), "Chọn Tạm ngừng hoặc Đã đóng."),
            Arguments.of("BRM-047", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("INVALID", "Bảo trì hệ thống điện và điều hòa"), "Chọn Tạm ngừng hoặc Đã đóng."),
            Arguments.of("BRM-048", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("SUSPENDED", null), "Vui lòng bổ sung lý do thay đổi trạng thái."),
            Arguments.of("BRM-048", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("SUSPENDED", ""), "Vui lòng bổ sung lý do thay đổi trạng thái."),
            Arguments.of("BRM-048", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("SUSPENDED", "   "), "Vui lòng bổ sung lý do thay đổi trạng thái."),
            Arguments.of("BRM-048", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("SUSPENDED", "Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hòa tại Hoa Bằng. Bảo trì hệ thống điện và điều hò."), "Lý do thay đổi trạng thái chỉ được chứa tối đa 2000 ký tự."),
            Arguments.of("BRM-049", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("SUSPENDED", "Bảo trì hệ thống điện và điều hòa"), null),
            Arguments.of("BRM-051", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), false, new StatusCommand("SUSPENDED", "Bảo trì hệ thống điện và điều hòa"), "Chưa thể ngừng hoạt động cơ sở GenZ Cinema Hoa Bằng vì còn booking chờ nhận phòng, khách đang sử dụng phòng hoặc bill chưa thanh toán. Vui lòng xử lý các mục còn tồn tại."),
            Arguments.of("BRM-052", UUID.fromString("7ca72456-47ba-3308-a00a-62d43daf5d83"), false, new StatusCommand("SUSPENDED", "Tạm ngừng để bảo trì."), null),
            Arguments.of("BRM-053", UUID.fromString("c272eb7b-02f0-3fff-bc6e-d460a04ec609"), false, new StatusCommand("CLOSED", "Tạm ngừng để bảo trì."), null),
            Arguments.of("BRM-054", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), true, null, null),
            Arguments.of("BRM-055", UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), true, null, null),
            Arguments.of("BRM-056", UUID.fromString("f9ebedfe-ff9f-3a20-ada9-7b7182924797"), false, new StatusCommand("SUSPENDED", "Bảo trì hệ thống điện và điều hòa"), "Không tìm thấy cơ sở."),
            Arguments.of("BRM-056", UUID.fromString("f9ebedfe-ff9f-3a20-ada9-7b7182924797"), true, null, "Không tìm thấy cơ sở.")
        );
    }

    @ParameterizedTest(name="{0} | reopen={2}")
    @MethodSource("states")
    void changesBranchState(String id, UUID branch, boolean reopen, StatusCommand command, String error) {
        BranchRepository repository = mock(BranchRepository.class);
        BranchAdministrationService service = new BranchAdministrationService(repository);
        Map<String,Object> row = new HashMap<>();
        row.put("branchId",branch);
        row.put("branchName","GenZ Cinema Hoa Bằng");
        row.put("status",Set.of("BRM-049","BRM-054").contains(id) ? "SUSPENDED" : "ACTIVE");
        row.put("statusReason","Bảo trì hệ thống điện");
        when(repository.lockById(branch)).thenReturn(!id.equals("BRM-056"));
        when(repository.findById(branch)).thenReturn(List.of(row));
        when(repository.findOpenWork(branch)).thenReturn(id.equals("BRM-051")
            ? List.of(Map.of("bookingStatus","CONFIRMED")) : List.of());
        doAnswer(call -> {
            row.put("status",call.getArgument(1));
            row.put("statusReason",call.getArgument(2));
            return null;
        }).when(repository).updateStatus(eq(branch),anyString(),anyString());
        doAnswer(call -> {row.put("status","ACTIVE"); row.put("statusReason",""); return null;})
            .when(repository).reactivate(branch);
        if(error!=null) {
            ResponseStatusException failure=assertThrows(ResponseStatusException.class,
                () -> {if(reopen)service.reactivate(branch);else service.deactivate(branch,command);});
            assertEquals(error,failure.getReason(),id);
            verify(repository,never()).updateStatus(any(),anyString(),anyString());
            verify(repository,never()).reactivate(any());
            return;
        }
        String initial=(String)row.get("status");
        Map<String,Object> result=reopen?service.reactivate(branch):service.deactivate(branch,command);
        assertSame(row,result);
        assertEquals(reopen?"ACTIVE":command.status(),result.get("status"),id);
        if(id.equals("BRM-049")||id.equals("BRM-055")) {
            assertEquals(initial,result.get("status"));
            verify(repository,never()).updateStatus(any(),anyString(),anyString());
            verify(repository,never()).reactivate(any());
        } else if(reopen) {
            assertEquals("",row.get("statusReason"));
            verify(repository).reactivate(branch);
        } else {
            assertEquals(command.reason().trim(),row.get("statusReason"));
            verify(repository).updateStatus(branch,command.status(),command.reason().trim());
        }
    }

    static Stream<Arguments> managers() {
        return Stream.of(
            Arguments.of("BRM-042", (UUID)null, "ACTIVE", false, false, "Vui lòng bổ sung tài khoản quản lý cơ sở."),
            Arguments.of("BRM-043", UUID.fromString("8f1377e7-bb7e-277c-53c8-831714edc867"), "ACTIVE", false, false, "Tài khoản được chọn không đủ điều kiện làm Quản lý cơ sở. Vui lòng chọn tài khoản Quản lý cơ sở khả dụng."),
            Arguments.of("BRM-044", UUID.fromString("1c5dfa2c-ad1e-19a7-68b1-e4d2800d6a53"), "SUSPENDED", true, false, "Cơ sở GenZ Cinema Hoa Bằng hiện không hoạt động. Vui lòng chọn cơ sở đang hoạt động để phân công."),
            Arguments.of("BRM-045", UUID.fromString("47570000-0000-4000-8000-000000000003"), "ACTIVE", true, true, (String)null),
            Arguments.of("BRM-046", UUID.fromString("1c5dfa2c-ad1e-19a7-68b1-e4d2800d6a53"), "ACTIVE", true, false, (String)null)
        );
    }

    @ParameterizedTest(name="{0} | phân công quản lý")
    @MethodSource("managers")
    void assignsManager(String id, UUID user, String status, boolean eligible, boolean alreadyAssigned, String error) {
        UUID branch = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
        UUID actorId = UUID.fromString("47570000-0000-4000-8000-000000000005");
        var actor = new com.gcmb.backend.auth.dto.Identity(actorId,"qlcc","HEAD_OFFICE_MANAGER","/quan-ly-he-thong",null,null);
        BranchRepository repository=mock(BranchRepository.class);
        BranchAdministrationService service=new BranchAdministrationService(repository);
        Map<String,Object> row=Map.of("branchId",branch,"branchName","GenZ Cinema Hoa Bằng","status",status);
        when(repository.findById(branch)).thenReturn(List.of(row));
        when(repository.lockById(branch)).thenReturn(true);
        when(repository.lockActiveManagerAccount(user)).thenReturn(eligible);
        when(repository.findManagedBranchIds(user)).thenReturn(alreadyAssigned?List.of(branch):List.of());
        when(repository.countManagers(branch)).thenReturn(1);
        if(error!=null) {
            ResponseStatusException failure=assertThrows(ResponseStatusException.class,()->service.assign(branch,user,actor));
            assertEquals(error,failure.getReason(),id);
            verify(repository,never()).insertManagerAssignment(any(),any(),any());
            verify(repository,never()).auditAssignManager(any(),any(),any(),any());
            return;
        }
        assertSame(row,service.assign(branch,user,actor));
        if(alreadyAssigned) {
            verify(repository,never()).insertManagerAssignment(any(),any(),any());
            verify(repository,never()).auditAssignManager(any(),any(),any(),any());
            verify(repository,never()).deleteManagerAssignment(any(),any());
        } else {
            verify(repository).insertManagerAssignment(branch,user,actorId);
            verify(repository).setDefaultBranchIfMissing(user,branch);
            verify(repository).auditAssignManager(actorId,user,"HEAD_OFFICE_MANAGER",branch);
            verify(repository,never()).deleteManagerAssignment(any(),any());
        }
    }

}
