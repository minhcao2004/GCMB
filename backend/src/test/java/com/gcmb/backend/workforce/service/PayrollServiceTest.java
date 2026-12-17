package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.OperatingPolicyRepository.AttendanceReward;
import com.gcmb.backend.finance.service.FinanceAccess;
import com.gcmb.backend.finance.service.OperatingPolicyService;
import com.gcmb.backend.workforce.repository.PayrollRepository;
import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PayrollServiceTest {
    @Test
    @DisplayName("PAY-002 | Lễ tân Hoa Bằng có thể ứng 200.000 VND sau 5 giờ công")
    void availableReturnsEarnedAmountWithoutAdvance() {
        var payroll = mock(PayrollRepository.class);
        var access = mock(FinanceAccess.class);
        var policy = mock(OperatingPolicyService.class);
        var service = new PayrollService(payroll, access, null, null, policy);
        var accountant = new Identity(UUID.fromString("c77cd71e-d74a-44f6-8f4d-9f33d13a9e76"),
            "ketoan", "ACCOUNTANT", "/ke-toan", null, null);
        // NV-HB-LT-021 là định danh nghiệp vụ trong Report 5.1.
        var employee = UUID.fromString("49b033c5-1ff8-3918-8826-4f58ecd3f8c8");
        var branch = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
        var monthStart = LocalDate.of(2026, 11, 1);
        var workDate = LocalDate.of(2026, 11, 26);
        var zone = ZoneId.of("Asia/Ho_Chi_Minh");
        var rate = new BigDecimal("40000");
        var work = new HashMap<>(Map.<String, Object>of("status", "WORKED", "branch_id", branch,
            "work_date", Date.valueOf(workDate), "timezone", zone.toString(),
            "starts_at", Timestamp.from(workDate.atTime(7, 0).atZone(zone).toInstant()),
            "ends_at", Timestamp.from(workDate.atTime(12, 0).atZone(zone).toInstant())));
        when(payroll.findMonthAttendance(employee, monthStart)).thenReturn(List.of(work));
        when(payroll.findBranchHourlyRate(branch, employee, workDate)).thenReturn(List.of(rate));
        when(policy.attendanceRewardForMonth(monthStart)).thenReturn(new AttendanceReward(BigDecimal.ZERO, 160));

        Map<String, Object> result = service.available(accountant, "2026-11", employee);

        assertEquals(0, new BigDecimal("200000").compareTo((BigDecimal) result.get("earned")));
        assertEquals(0, BigDecimal.ZERO.compareTo((BigDecimal) result.get("paidAdvances")));
        assertEquals(0, new BigDecimal("200000").compareTo((BigDecimal) result.get("available")));
        verify(access).accountant(accountant);
        verify(payroll).findPayrollPeriod(monthStart);
        verify(payroll).findMonthAttendance(employee, monthStart);
        verify(payroll).findBranchHourlyRate(branch, employee, workDate);
        verifyNoMoreInteractions(payroll);
    }
}
