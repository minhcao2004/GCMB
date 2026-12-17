package com.gcmb.backend.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.dashboard.repository.AccountingWorkbookRepository;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class AccountingWorkbookScopeTest {
    private static final Identity ACCOUNTANT = new Identity(UUID.randomUUID(), "accountant", "ACCOUNTANT", "/ke-toan", null, null);
    private static final YearMonth MONTH = YearMonth.of(2026, 11);
    private static final LocalDate DAY = MONTH.atDay(1);
    private static final UUID BRANCH = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();
    private static final List<UUID> SELECTED = List.of(BRANCH);
    private final AccountingWorkbookRepository repository = mock(AccountingWorkbookRepository.class);
    private final MonthlyPerformanceService performance = mock(MonthlyPerformanceService.class);
    private final AccountingWorkbookService service = new AccountingWorkbookService(repository, performance);

    @Test
    void previewsSelectedBranchesWithoutTreatingRefundsOrCapitalPurchasesAsOperatingExpense() {
        when(repository.findBranches(SELECTED)).thenReturn(List.of(branch()));
        when(repository.billDaily(MONTH, SELECTED)).thenReturn(List.of(onDay(Map.of("amount", "1500"))));
        when(repository.depositDaily(MONTH, SELECTED)).thenReturn(List.of(onDay(Map.of("apply_amount", 90, "forfeit_amount", 200, "refund_amount", 100))));
        when(repository.billPaymentDaily(MONTH, SELECTED)).thenReturn(List.of(onDay(Map.of("bank_amount", 1100, "cash_amount", 400))));
        when(repository.legacyExpenseDaily(MONTH, SELECTED)).thenReturn(List.of(onDay(Map.of("cash_amount", 300, "bank_amount", 500, "opex_cash", 100, "opex_bank", 200))));
        when(repository.financeExpenseDaily(MONTH, SELECTED)).thenReturn(List.of(onDay(Map.of("bank_amount", 500, "opex_bank", 250))));
        when(repository.salaryDaily(MONTH, SELECTED)).thenReturn(List.of(onDay(Map.of("amount", 50))));
        when(repository.depositRefundDaily(MONTH, SELECTED)).thenReturn(List.of(onDay(Map.of("amount", 250))));
        when(repository.countUnresolvedSePayExceptions(MONTH, SELECTED)).thenReturn(2L);
        when(performance.report(ACCOUNTANT, DAY, null)).thenReturn(report());

        var preview = service.preview(ACCOUNTANT, DAY, BRANCH + ", " + BRANCH);
        assertThat(preview).containsEntry("branchCount", 1).containsEntry("billRevenue", new BigDecimal("1500"))
            .containsEntry("forfeitedDeposits", new BigDecimal("200")).containsEntry("totalExpense", new BigDecimal("600"))
            .containsEntry("profit", new BigDecimal("1100")).containsEntry("periodStatus", "OPEN")
            .containsEntry("unresolvedSePayExceptions", 2L).containsEntry("hasData", true);
        assertThat(preview.get("warnings").toString()).contains("Kỳ chưa khóa", "2 giao dịch SePay");
    }

    @Test
    void handlesAnEmptyClosedScopeAndRejectsInvalidRequestsBeforeLoadingData() {
        when(repository.findPeriodStatus(DAY)).thenReturn(List.of("CLOSED"));
        when(performance.report(ACCOUNTANT, DAY, null)).thenReturn(report());
        var preview = service.preview(ACCOUNTANT, DAY, "  ");
        assertThat(preview).containsEntry("hasData", false).containsEntry("branchCount", 0).containsEntry("warnings", List.of());
        assertThat(assertThrows(ResponseStatusException.class, () -> service.preview(null, DAY, null)).getStatusCode().value()).isEqualTo(403);
        assertThat(assertThrows(ResponseStatusException.class, () -> service.preview(ACCOUNTANT, LocalDate.now().plusYears(1), null)).getReason()).contains("tương lai");
        assertThat(assertThrows(ResponseStatusException.class, () -> service.preview(ACCOUNTANT, DAY, "not-a-uuid")).getReason()).contains("không hợp lệ");
        assertThat(assertThrows(ResponseStatusException.class, () -> service.preview(ACCOUNTANT, DAY, OTHER.toString())).getReason()).contains("không tồn tại");
    }

    @Test
    void exportsOnlyTheSelectedBranchAndAuditsTheScope() throws Exception {
        when(repository.findBranches(SELECTED)).thenReturn(List.of(branch()));
        when(performance.report(ACCOUNTANT, DAY, null)).thenReturn(report());
        when(performance.totals(anyList())).thenReturn(new LinkedHashMap<>(Map.of("revenue", 1700, "profit", 1100)));
        when(performance.accountingEntries(MONTH, SELECTED)).thenReturn(List.of(Map.of("amount_signed", 1700)));
        try (var wb = new XSSFWorkbook(new ByteArrayInputStream(service.export(ACCOUNTANT, DAY, BRANCH.toString())))) {
            var summary = wb.getSheet("Tổng hợp");
            assertThat(summary.getRow(4).getCell(0).getStringCellValue()).isEqualTo("Hoa Bằng");
            assertThat(summary.getRow(5).getCell(0).getStringCellValue()).isEqualTo("Tổng phạm vi đã chọn");
            assertThat(wb.getSheet("Chi tiết kế toán").getRow(4).getCell(14).getNumericCellValue()).isEqualTo(1700);
        }
        verify(repository).insertExportAudit(eq(ACCOUNTANT.id()), argThat(raw -> raw.contains(MONTH.toString())
            && raw.contains(BRANCH.toString()) && !raw.contains(OTHER.toString())));
    }

    private static Map<String, Object> onDay(Map<String, Object> values) {
        var row = new LinkedHashMap<>(values);
        row.put("branch_id", BRANCH);
        row.put("day", java.sql.Date.valueOf(DAY));
        return row;
    }

    private static Map<String, Object> branch() {
        return Map.of("id", BRANCH, "code", "HB", "name", "Hoa Bằng", "timezone", "Asia/Ho_Chi_Minh");
    }

    private static Map<String, Object> report() {
        return Map.of("periodStatus", "OPEN", "results", List.of(
            Map.of("id", BRANCH, "name", "Hoa Bằng", "revenue", 1700, "profit", new BigDecimal("1100")),
            Map.of("id", OTHER, "name", "Thanh Xuân", "revenue", 500, "profit", new BigDecimal("200"))));
    }
}
