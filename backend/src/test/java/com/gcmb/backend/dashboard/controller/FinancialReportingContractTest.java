package com.gcmb.backend.dashboard.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.dashboard.repository.FinancialReportRepository;
import com.gcmb.backend.dashboard.service.AccountantCashFlowService;
import com.gcmb.backend.dashboard.service.AccountingWorkbookService;
import com.gcmb.backend.dashboard.service.FinancialTransactionAdjustmentService;
import com.gcmb.backend.dashboard.service.MonthlyPerformanceService;
import com.gcmb.backend.finance.service.FinanceAccess;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class FinancialReportingContractTest {
    private static final Identity ACCOUNTANT = actor("ACCOUNTANT");
    private static final Identity EXECUTIVE = actor("HEAD_OFFICE_MANAGER");
    private static final UUID BRANCH = UUID.randomUUID();
    private static final UUID CATEGORY = UUID.randomUUID();
    private static final LocalDate FROM = LocalDate.of(2026, 11, 1);
    private static final LocalDate THROUGH = FROM.plusMonths(1).minusDays(1);
    private final FinancialReportRepository reports = mock(FinancialReportRepository.class);
    private final FinancialTransactionAdjustmentService adjustments = mock(FinancialTransactionAdjustmentService.class);
    private final FinancialPeriodService periods = mock(FinancialPeriodService.class);
    private final MonthlyPerformanceService performance = mock(MonthlyPerformanceService.class);
    private final AccountingWorkbookService workbook = mock(AccountingWorkbookService.class);
    private final FinanceAccess access = mock(FinanceAccess.class);
    private final AccountantCashFlowService cashFlow = mock(AccountantCashFlowService.class);
    private final FinancialController controller = new FinancialController(reports, adjustments, periods,
        performance, workbook, access, cashFlow);

    @Test
    void allSourcesIncludesOperationalBillsAndSummarizesOnlyInvoiceReceipts() {
        var imported = Map.<String, Object>of("businessDate", "2026-11-03", "branchName", "Hoa Bằng",
            "recordType", "KIOT_INVOICE", "paidAmount", new BigDecimal("1200"));
        var expense = Map.<String, Object>of("businessDate", "2026-11-02", "branchName", "Hoa Bằng",
            "recordType", "EXPENSE", "paidAmount", new BigDecimal("600"));
        var operational = Map.<String, Object>of("businessDate", "2026-11-05", "branchName", "Hoa Bằng",
            "recordType", "KIOT_INVOICE", "paidAmount", new BigDecimal("900"));
        when(reports.sourceImportRows(FROM, THROUGH, BRANCH, "ALL")).thenAnswer(call -> new ArrayList<>(List.of(imported, expense)));
        when(reports.operationalBillRows(FROM, THROUGH, BRANCH)).thenReturn(List.of(operational));
        var detail = controller.sourceImportReport(EXECUTIVE, FROM.toString(), THROUGH.toString(), BRANCH, null, false);
        assertThat(detail).containsEntry("source", "ALL").containsEntry("rows", List.of(operational, imported, expense));
        var total = controller.sourceImportReport(EXECUTIVE, FROM.toString(), THROUGH.toString(), BRANCH, "all", true);
        assertThat(total).containsEntry("receipts", new BigDecimal("2100")).containsEntry("recordCount", 3);
        verify(access, times(2)).role(EXECUTIVE, "HEAD_OFFICE_MANAGER");
    }

    @ParameterizedTest
    @CsvSource({"source_files,SOURCE_FILES", "synthetic_demo,SYNTHETIC_DEMO"})
    void aSpecificImportSourceExcludesOperationalBills(String input, String normalized) {
        when(reports.sourceImportRows(FROM, THROUGH, null, normalized)).thenReturn(List.of());
        assertThat(controller.sourceImportReport(ACCOUNTANT, FROM.toString(), THROUGH.toString(), null, input, true))
            .containsEntry("recordCount", 0).containsEntry("receipts", BigDecimal.ZERO);
        verify(reports, never()).operationalBillRows(any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({"2026-11-30,2026-11-01,ALL,Ngày bắt đầu", "2026-11-01,2999-01-01,ALL,tương lai",
        "2026-01-01,2026-11-01,ALL,tối đa là 62", "2026-11-01,2026-11-30,UNKNOWN,không hợp lệ", "bad,2026-11-30,ALL,Ngày báo cáo"})
    void rejectsBadImportFiltersBeforeQuerying(String from, String to, String source, String reason) {
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.sourceImportReport(ACCOUNTANT, from, to, null, source, false)).getReason()).contains(reason);
        verifyNoInteractions(reports);
    }

    @Test
    void usesInclusiveDateFiltersAndValidatesRequiredExpenseOptions() {
        when(performance.validateReportBranchIds(null)).thenReturn(List.of());
        var response = controller.expenseBreakdown(EXECUTIVE, "2026-11", null, null, null, BRANCH, CATEGORY, " cash ", "  Máy lạnh  ");
        assertThat(response).containsEntry("basis", "CASH").containsEntry("from", FROM.toString())
            .containsEntry("to", THROUGH.toString());
        verify(performance).validateReportBranchIds(List.of(BRANCH));
        verify(reports).expenseBreakdownRows("CASH", FROM, THROUGH.plusDays(1), List.of(), BRANCH, "", CATEGORY, "Máy lạnh");
    }

    @ParameterizedTest
    @CsvSource(value = {"null|null|null|ALLOCATION|Cần chọn tháng", "2100-01|null|null|CASH|tháng chưa diễn ra",
        "null|2026-11-01|null|CASH|Cần chọn đủ ngày", "null|2026-11-30|2026-11-01|CASH|Ngày bắt đầu",
        "null|2026-11-30|2999-01-01|CASH|tương lai", "null|2020-11-01|2026-11-30|CASH|366 ngày",
        "2026-11|null|null|other|không hợp lệ"}, delimiter = '|', nullValues = "null")
    void rejectsInvalidExpenseDateRangesAndBasis(String month, String from, String to, String basis, String reason) {
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.expenseBreakdown(EXECUTIVE, month, from, to, null, null, null, basis, null)).getReason()).contains(reason);
        verifyNoInteractions(reports);
    }

    @Test
    void onlyAttachesEvidenceToMatchingExpenseRequests() {
        UUID expenseId = UUID.randomUUID();
        var request = new LinkedHashMap<String, Object>(Map.of("sourceType", "EXPENSE_REQUEST", "expenseId", expenseId));
        var salary = new LinkedHashMap<String, Object>(Map.of("sourceType", "SALARY", "expenseId", UUID.randomUUID()));
        var proof = Map.<String, Object>of("ownerId", expenseId, "name", "receipt.pdf");
        when(reports.expenseDetailRows("ALLOCATION", FROM, THROUGH.plusDays(1), BRANCH, CATEGORY, "OPEX", ""))
            .thenReturn(List.of(request, salary));
        when(reports.findRequestAttachments(Set.of(expenseId))).thenReturn(List.of(proof));

        var response = controller.expenseBreakdownDetails(ACCOUNTANT, null, FROM.toString(), THROUGH.toString(), BRANCH, CATEGORY, "OPEX", null, null);
        assertThat(response).containsEntry("rows", List.of(request, salary));
        assertThat(request).containsEntry("attachments", List.of(proof));
        assertThat(salary).containsEntry("attachments", List.of());
    }

    @Test
    void taxExportPreservesSignedAmountsAndEscapesSpreadsheetFormulas() {
        when(reports.taxExportRows(FROM, "OUTFLOW")).thenReturn(List.of(Map.of("id", UUID.randomUUID(),
            "reason", "=1+1", "branch_code", "CN-01", "account_code", "@cash", "amount_signed", -1250)));
        var response = controller.export(ACCOUNTANT, "2026-11", "OUTFLOW");
        var csv = new String(response.getBody(), StandardCharsets.UTF_8);
        assertThat(csv).startsWith("\uFEFFtransaction_id").contains("\"'=1+1\"", "\"'@cash\"", "\"-1250\"");
        assertThat(response.getHeaders().getFirst("Content-Disposition")).contains("gcmb-accounting-2026-11.csv");
        assertThat(assertThrows(ResponseStatusException.class, () -> controller.export(EXECUTIVE, "2026-11", "ALL")).getStatusCode().value()).isEqualTo(403);
        assertThat(assertThrows(ResponseStatusException.class, () -> controller.export(ACCOUNTANT, "2026-11", "OTHER")).getReason()).contains("Phạm vi");
    }

    @Test
    void passesDateComparisonAndBranchSelectionAndAuditsExport() {
        var options = List.of(BRANCH);
        var data = Map.<String, Object>of("branches", List.of(), "totals", Map.of("revenue", 800),
            "comparisonTotals", Map.of("revenue", 900), "from", FROM, "to", THROUGH,
            "comparisonFrom", "2026-10-01", "comparisonTo", "2026-10-31");
        when(performance.overview(EXECUTIVE, FROM, THROUGH, options, "previous-month", "day")).thenReturn(data);
        assertThat(controller.financialOverview(EXECUTIVE, FROM.toString(), THROUGH.toString(), options, "previous-month", "day")).isSameAs(data);
        var response = controller.exportFinancialOverview(EXECUTIVE, FROM.toString(), THROUGH.toString(), options, "previous-month", "day", "CSV");
        assertThat(response.getHeaders().getFirst("Content-Disposition")).endsWith(".csv");
        verify(reports).insertOverviewExportAudit(eq(EXECUTIVE.id()), contains("\"format\":\"csv\""));
        assertThat(assertThrows(ResponseStatusException.class, () -> controller.exportFinancialOverview(
            EXECUTIVE, FROM.toString(), THROUGH.toString(), options, "previous-month", "day", "PDF")).getReason()).contains("csv hoặc xlsx");
    }

    @Test
    void dashboardDetails_explicitDates_usesInclusiveEndForBothReports() {
        var start = LocalDate.of(2024, 2, 28);
        var end = LocalDate.of(2024, 3, 1);
        var methods = List.<Map<String, Object>>of(Map.of("method", "CASH", "amount", 600));
        var exceptions = List.<Map<String, Object>>of(Map.of("code", "DUPLICATE"));
        when(reports.paymentMethodTotals(start, end, BRANCH)).thenReturn(methods);
        when(reports.sePayExceptions(Timestamp.from(start.atStartOfDay(FinancialPeriodService.ZONE).toInstant()),
            Timestamp.from(end.atStartOfDay(FinancialPeriodService.ZONE).toInstant()), BRANCH)).thenReturn(exceptions);

        assertThat(controller.dashboardDetails(ACCOUNTANT, "", BRANCH, "2024-02-28", "2024-02-29"))
            .containsEntry("paymentMethods", methods).containsEntry("sepayExceptions", exceptions);
    }

    @Test
    void dashboardDetails_noDates_usesTheRequestedMonth() {
        controller.dashboardDetails(ACCOUNTANT, "2026-11", null, "", null);
        verify(reports).paymentMethodTotals(FROM, FROM.plusMonths(1), null);
        verify(reports).sePayExceptions(Timestamp.from(FROM.atStartOfDay(FinancialPeriodService.ZONE).toInstant()),
            Timestamp.from(FROM.plusMonths(1).atStartOfDay(FinancialPeriodService.ZONE).toInstant()), null);
    }

    @ParameterizedTest
    @CsvSource({"2024-02-29,2024-02-28", "2023-02-29,2023-02-29", "2024-02-01,invalid"})
    void dashboardDetails_invalidDates_doesNotQueryAnyReports(String from, String to) {
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.dashboardDetails(ACCOUNTANT, "2024-02", BRANCH, from, to)).getStatusCode().value())
            .isEqualTo(400);
        verifyNoInteractions(reports);
    }

    @Test
    void dashboardAndMonthlyReports_enforceDistinctRolePermissions() {
        var receptionist = actor("RECEPTIONIST");
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.dashboardDetails(EXECUTIVE, "2026-11", BRANCH, null, null)).getStatusCode().value()).isEqualTo(403);
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.monthlyReport(receptionist, "2026-11", BRANCH)).getStatusCode().value()).isEqualTo(403);
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.financialOverview(null, "2026-11-01", "2026-11-02", null, "", "")).getStatusCode().value())
            .isEqualTo(403);
        var report = Map.<String, Object>of("branch", BRANCH);
        when(performance.report(EXECUTIVE, FROM, BRANCH)).thenReturn(report);
        assertThat(controller.monthlyReport(EXECUTIVE, "2026-11", BRANCH)).isSameAs(report);
        verifyNoInteractions(reports);
    }

    @ParameterizedTest
    @CsvSource({"PAYMENT, '  Booking  ', Booking", "'   ', '   ', ''"})
    void transactions_validFilters_trimsSearchBeforeQuerying(String kind, String search, String expectedSearch) {
        var rows = List.<Map<String, Object>>of(Map.of("id", UUID.randomUUID()));
        when(reports.transactionRows(FROM, BRANCH, kind.trim(), expectedSearch)).thenReturn(rows);
        assertThat(controller.transactions(ACCOUNTANT, "2026-11", BRANCH, kind, search)).isSameAs(rows);
    }

    @Test
    void transactions_invalidKindDateOrSearchLength_neverQueriesLedger() {
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.transactions(ACCOUNTANT, "2026-11", BRANCH, "OTHER", "")).getReason())
            .contains("Loại giao dịch");
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.transactions(ACCOUNTANT, "2026-11", BRANCH, "", "x".repeat(101))).getReason())
            .contains("100 ký tự");
        assertThat(assertThrows(ResponseStatusException.class,
            () -> controller.transactions(ACCOUNTANT, "2026-13", BRANCH, "", "")).getReason())
            .contains("Tháng báo cáo");
        verifyNoInteractions(reports);
    }

    @Test
    void periodCommands_missingBody_forwardsUnconfirmedDefaults() {
        controller.closePeriod(ACCOUNTANT, "2026-11", null);
        controller.reopenPeriod(ACCOUNTANT, "2026-11", null);
        verify(periods).close(ACCOUNTANT, FROM, false, "");
        verify(periods).reopen(ACCOUNTANT, FROM, false, null);
    }

    @Test
    void periodCommands_confirmedBody_keepsTheNoteAndReason() {
        controller.closePeriod(ACCOUNTANT, "2026-11", new FinancialController.ClosePeriodCommand(true, "Đã đối soát"));
        controller.reopenPeriod(EXECUTIVE, "2026-11", new FinancialController.ReopenPeriodCommand(true, "Cập nhật chứng từ"));
        verify(periods).close(ACCOUNTANT, FROM, true, "Đã đối soát");
        verify(periods).reopen(EXECUTIVE, FROM, true, "Cập nhật chứng từ");
    }

    @Test
    void periodReadinessAndSePayResolution_keepActorAndReference() {
        var id = UUID.randomUUID();
        controller.periodReadiness(ACCOUNTANT, "2026-11");
        controller.periods(ACCOUNTANT);
        controller.periodHistory(ACCOUNTANT);
        controller.resolveSePayException(ACCOUNTANT, id, null);
        controller.resolveSePayException(ACCOUNTANT, id, new FinancialController.ResolveSePayExceptionCommand("Đã đối chiếu"));
        verify(periods).readiness(ACCOUNTANT, FROM);
        verify(periods).history(ACCOUNTANT);
        verify(periods).resolveSePayException(ACCOUNTANT, id, null);
        verify(periods).resolveSePayException(ACCOUNTANT, id, "Đã đối chiếu");
    }

    @Test
    void adjust_amountAndEvidence_remainAttachedToTheOriginalLedgerEntry() {
        var id = UUID.randomUUID();
        var proof = new MockMultipartFile("evidence", "receipt.pdf", "application/pdf", new byte[] {1});
        var amount = new BigDecimal("-1500");
        var result = Map.<String, Object>of("adjustmentId", UUID.randomUUID());
        when(adjustments.adjust(ACCOUNTANT, id, amount, "Điều chỉnh", proof)).thenReturn(result);

        assertThat(controller.adjust(ACCOUNTANT, id, new FinancialController.AdjustmentCommand(amount, "Điều chỉnh"), proof))
            .isSameAs(result);
        controller.adjust(ACCOUNTANT, id, null, null);
        verify(adjustments).adjust(ACCOUNTANT, id, null, null, null);
    }

    @Test
    void monthlyWorkbook_selectedBranches_passesSameSelectionToPreviewAndExport() {
        String selection = BRANCH + "," + CATEGORY;
        var view = Map.<String, Object>of("month", "2026-11");
        byte[] bytes = {20, 21};
        when(workbook.preview(ACCOUNTANT, FROM, selection)).thenReturn(view);
        when(workbook.export(ACCOUNTANT, FROM, selection)).thenReturn(bytes);

        assertThat(controller.previewMonthlyWorkbook(ACCOUNTANT, "2026-11", selection)).isSameAs(view);
        var export = controller.exportMonthlyWorkbook(ACCOUNTANT, "2026-11", selection);
        assertThat(export.getBody()).containsExactly(bytes);
        assertThat(export.getHeaders().getFirst("Content-Disposition")).endsWith("gcmb-bao-cao-thu-chi-2026-11.xlsx");
        assertThat(export.getHeaders().getContentType().getSubtype()).contains("spreadsheetml");
    }

    @ParameterizedTest
    @CsvSource({"xlsx, spreadsheetml", "CSV, csv"})
    void exportMonthlyPerformance_requestedFormat_matchesDownloadMetadata(String format, String subtype) {
        byte[] bytes = {10, 23};
        when(performance.export(EXECUTIVE, FROM, BRANCH, format)).thenReturn(bytes);
        var response = controller.exportMonthlyPerformance(EXECUTIVE, "2026-11", BRANCH, format);
        assertThat(response.getBody()).containsExactly(bytes);
        assertThat(response.getHeaders().getContentType().getSubtype()).contains(subtype);
        assertThat(response.getHeaders().getFirst("Content-Disposition"))
            .endsWith("gcmb-monthly-performance-2026-11." + format.toLowerCase(java.util.Locale.ROOT));
    }

    private static Identity actor(String role) { return new Identity(UUID.randomUUID(), role, role, "/", null, null); }
}
