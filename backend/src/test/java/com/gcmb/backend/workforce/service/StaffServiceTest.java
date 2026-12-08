package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.workforce.dto.StaffDtos.StaffCommand;
import com.gcmb.backend.workforce.repository.StaffRepository;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;

class StaffServiceTest {
    private static final UUID HOA_BANG = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR_ID = UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private final StaffRepository staff = mock(StaffRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final StaffService service = new StaffService(staff, accounts, null);

    @ParameterizedTest(name = "{0} | Tạo hồ sơ {2}")
    @CsvSource({
        "SFM-001,HEAD_OFFICE_MANAGER,NV-HO-271,Nguyễn An Khánh,0903128271,OTHER,nguyen.ankhanh@example.invalid",
        "SFM-002,BRANCH_MANAGER,NV-HB-272,Trần Minh Phương,0903128272,RECEPTIONIST,tran.minhphuong@example.invalid"
    })
    void createsStaffInAuthorizedScope(String id, String role, String code, String name, String phone,
                                       String position, String email) {
        boolean branchManager = "BRANCH_MANAGER".equals(role);
        var actor = new Identity(ACTOR_ID, branchManager ? "qlcs.hoabang" : "qlcc", role, "/",
            branchManager ? HOA_BANG : null, "Hoa Bằng");
        LocalDate hiredOn = LocalDate.of(2026, 10, 1);
        var input = new StaffCommand(code, name, phone, position, email, null, "Phường Yên Hòa, Hà Nội",
            "Hồ sơ tiếp nhận nhân sự tháng 10", hiredOn, null, 0L);
        when(staff.actorActive(ACTOR_ID, role)).thenReturn(true);
        if (branchManager) {
            when(accounts.manages(ACTOR_ID, HOA_BANG, false)).thenReturn(true);
            when(accounts.manages(ACTOR_ID, HOA_BANG, true)).thenReturn(true);
        }
        when(staff.find(any())).thenAnswer(invocation -> Map.of("id", invocation.getArgument(0), "code", code,
            "fullName", name, "phone", phone, "position", position, "contactEmail", email, "hiredOn", hiredOn,
            "status", "ACTIVE"));

        Map<String, Object> result = service.create(actor, input);

        var staffId = (UUID) result.get("id");
        assertNotNull(staffId, id);
        var captured = ArgumentCaptor.forClass(StaffCommand.class);
        verify(staff).create(eq(staffId), captured.capture());
        assertEquals(input, captured.getValue());
        assertEquals("ACTIVE", result.get("status"));
        assertEquals(code, result.get("code"));
        assertEquals(name, result.get("fullName"));
        assertEquals(phone, result.get("phone"));
        assertEquals(position, result.get("position"));
        assertEquals(email, result.get("contactEmail"));
        assertEquals(hiredOn, result.get("hiredOn"));
        if (branchManager) {
            verify(staff).assignment(staffId, HOA_BANG, ACTOR_ID, "Phân công khi tạo hồ sơ tại cơ sở.");
        } else {
            assertNull(result.get("branchId"));
            verify(staff, never()).assignment(any(), any(), any(), any());
        }
    }
}
