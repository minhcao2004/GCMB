package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.service.FinanceAccess;
import com.gcmb.backend.workforce.repository.PayrollRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PayrollReadOnlyTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID EMPLOYEE = UUID.fromString("49b033c5-1ff8-3918-8826-4f58ecd3f8c8");
    private static final LocalDate MONTH = LocalDate.of(2026, 11, 1);
    private final PayrollRepository repository = mock(PayrollRepository.class);
    private final FinanceAccess access = mock(FinanceAccess.class);
    private final PayrollService service = new PayrollService(repository, access, null, null, null);
    private final Identity manager = actor("BRANCH_MANAGER", "qlcs.hoabang");
    private final Identity accountant = actor("ACCOUNTANT", "ketoan");

    @Test @DisplayName("PAY-003 | Danh sách lập lương dùng đúng cơ sở quản lý")
    void readsPayableEmployeesInManagerBranch() {
        var employees = List.of(Map.<String,Object>of("id", EMPLOYEE, "code", "NV09007", "full_name", "Bùi Lan Hân"));
        when(access.branch(manager, false)).thenReturn(BRANCH);
        when(repository.findPayableBranchEmployees(BRANCH)).thenReturn(employees);
        assertEquals(employees, service.branchEmployees(manager));
        verify(repository).findPayableBranchEmployees(BRANCH);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("PAY-013 | Danh sách quyết toán dùng đúng tháng và cơ sở")
    void readsSettlementEmployeesInMonthAndBranch() {
        var employees = List.of(Map.<String,Object>of("id", EMPLOYEE, "code", "NV09007"));
        when(access.branch(manager, false)).thenReturn(BRANCH);
        when(repository.findSettlementEmployees(BRANCH, MONTH)).thenReturn(employees);
        assertEquals(employees, service.settlementEmployees(manager, "2026-11"));
        verify(repository).findSettlementEmployees(BRANCH, MONTH);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("PAY-004 | Lịch sử lương đã gửi 660 phút, 440.000 đồng chỉ được đọc")
    void readsSubmittedBranchHistory() {
        var history = List.of(Map.<String,Object>of("employee_id", EMPLOYEE, "branch_id", BRANCH,
            "minutes", 660L, "hourly_rate", new BigDecimal("40000"), "wage", new BigDecimal("440000")));
        when(access.branch(manager, false)).thenReturn(BRANCH);
        when(repository.findBranchHistory(BRANCH, MONTH)).thenReturn(history);
        var result = service.branchHistory(manager, "2026-11");
        assertEquals(history, result);
        assertEquals(660L, result.get(0).get("minutes"));
        assertEquals(new BigDecimal("440000"), result.get(0).get("wage"));
        verify(repository).findBranchHistory(BRANCH, MONTH);
        verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("PAY-010 | Kế toán tải đủ bảy nhóm lựa chọn lương, không ghi dữ liệu")
    void readsAccountantOptions() {
        when(repository.findEmployeeOptions()).thenReturn(List.of(Map.of("id", EMPLOYEE, "code", "NV09007")));
        when(repository.findBranchOptions()).thenReturn(List.of(Map.of("id", BRANCH, "code", "HN_HOA_BANG")));
        var result = service.options(accountant);
        assertEquals(Set.of("employees", "branches", "funds", "settings", "rates", "calendar", "calendarYears"), result.keySet());
        assertEquals(List.of(Map.of("id", EMPLOYEE, "code", "NV09007")), result.get("employees"));
        verify(access).accountant(accountant);
        verify(repository).findEmployeeOptions(); verify(repository).findBranchOptions();
        verify(repository).findCentralFunds(); verify(repository).findPayrollSettings();
        verify(repository).findEmployeePayRates(); verify(repository).findPayrollCalendar();
        verify(repository).findVerifiedCalendarYears(); verifyNoMoreInteractions(repository);
    }

    @Test @DisplayName("PAY-014 | Kế toán xem lương tháng đã gửi và số tiền chưa trả 440.000 đồng")
    void readsSubmittedPayrollWithoutCreatingPayment() {
        UUID periodId = UUID.fromString("53993b47-99a0-4166-ae78-dee21667ab23");
        UUID entryId = UUID.fromString("e9fb1200-9257-4247-97a3-9ad1fc4efc15");
        var period = new HashMap<String,Object>(Map.of("id", periodId, "month", MONTH, "status", "SUBMITTED", "version", 0L));
        var entry = new HashMap<String,Object>(Map.of("id", entryId, "employee_id", EMPLOYEE,
            "branch_id", BRANCH, "minutes", 660L, "hourly_rate", new BigDecimal("40000"),
            "net_amount", new BigDecimal("440000"), "paid", false));
        when(repository.findPayrollPeriod(MONTH)).thenReturn(List.of(period));
        when(repository.findPeriodEntries(periodId)).thenReturn(List.of(entry));
        var result = service.view(accountant, "2026-11");
        assertEquals(new BigDecimal("440000"), result.get("totalDue"));
        assertEquals(List.of(entry), result.get("rows"));
        assertEquals(List.of(), entry.get("payments"));
        verify(access).accountant(accountant);
        verify(repository).findPayrollPeriod(MONTH); verify(repository).findPeriodEntries(periodId);
        verify(repository).findEntryComponents(entryId); verify(repository).findEntryPayments(entryId);
        verify(repository).findPendingBranchSubmissions(periodId); verify(repository).findPeriodAdvances(periodId);
        verifyNoMoreInteractions(repository);
    }

    private static Identity actor(String role, String username) {
        return new Identity(UUID.nameUUIDFromBytes(username.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
            username, role, "/", role.equals("BRANCH_MANAGER")?BRANCH:null, role.equals("BRANCH_MANAGER")?"Hoa Bằng":null);
    }
}
