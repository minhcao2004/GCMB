package com.gcmb.backend.dashboard.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.dashboard.repository.MonthlyPerformanceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.any;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.web.server.ResponseStatusException;

class MonthlyPerformanceServiceTest {
  private static final UUID BRANCH = new UUID(0, 8);
  private static final UUID SECOND_BRANCH = new UUID(0, 9);
  private static final LocalDate MONTH = LocalDate.of(2026, 11, 1);
  private final MonthlyPerformanceRepository repository = mock(MonthlyPerformanceRepository.class);
  private final MonthlyPerformanceService service = new MonthlyPerformanceService(repository);
  private final Identity executive = new Identity(new UUID(0, 10), "director", "HEAD_OFFICE_MANAGER", "", null, null);
  private final Identity accountant = new Identity(new UUID(0, 11), "accountant", "ACCOUNTANT", "", null, null);

  @ParameterizedTest
  @CsvSource({
    "previous-day, 2024-03-01, 2024-03-01, 2024-02-29, 2024-02-29",
    "previous-month, 2024-01-01, 2024-01-15, 2023-12-01, 2023-12-15",
    "previous-month, 2024-03-01, 2024-03-31, 2024-02-01, 2024-02-29",
    "previous-month, 2024-02-01, 2024-02-29, 2024-01-01, 2024-01-31",
    "previous-month, 2024-03-30, 2024-03-31, 2024-02-29, 2024-02-29",
    "previous-year, 2024-01-01, 2024-02-29, 2023-01-01, 2023-02-28",
    "previous-year, 2024-01-01, 2024-12-31, 2023-01-01, 2023-12-31",
    "prev, 2024-03-01, 2024-03-31, 2024-01-30, 2024-02-29",
    "yoy, 2024-01-01, 2024-02-29, 2023-01-01, 2023-02-28"
  })
  void comparesWithTheRequestedPeriodForTheSameBranch(String mode, String from, String to,
                                                      String previousFrom, String previousTo) {
    var repository = mock(MonthlyPerformanceRepository.class);
    var service = new MonthlyPerformanceService(repository);
    var manager = new Identity(UUID.randomUUID(), "manager", "HEAD_OFFICE_MANAGER", "", null, null);
    var branches = List.of(UUID.randomUUID());
    when(repository.findAllBranchIds()).thenReturn(branches);

    var result = service.overview(manager, LocalDate.parse(from), LocalDate.parse(to), branches, mode, "day");

    assertEquals(previousFrom, result.get("comparisonFrom"));
    assertEquals(previousTo, result.get("comparisonTo"));
    verify(repository).overviewBranchRows(LocalDate.parse(from), LocalDate.parse(to), branches);
    verify(repository).overviewBranchRows(LocalDate.parse(previousFrom), LocalDate.parse(previousTo), branches);
  }

  @ParameterizedTest
  @CsvSource({"day,01/11", "week,Tuần 01/11", "month,11/2026"})
  @SuppressWarnings("unchecked")
  void calculatesOperatingProfitAndAlignsCategoryAndPeriodComparisons(String bucket, String label) {
    var repository = mock(MonthlyPerformanceRepository.class);
    var service = new MonthlyPerformanceService(repository);
    var actor = new Identity(UUID.randomUUID(), "manager", "HEAD_OFFICE_MANAGER", "", null, null);
    var branch = UUID.randomUUID();
    var early = UUID.randomUUID();
    var from = LocalDate.of(2026, 11, 1);
    var to = from.plusDays(1);
    var priorFrom = from.minusDays(2);
    var priorTo = from.minusDays(1);
    var scope = List.of(branch, early);
    when(repository.findAllBranchIds()).thenReturn(scope);
    var current = new LinkedHashMap<String, Object>(Map.of("id", branch, "billRevenue", 1000, "forfeitedDeposits", 200,
        "operatingExpense", 400, "salary", 300, "investment", 900));
    var noRevenue = new LinkedHashMap<String, Object>(Map.of("id", early, "salary", 100));
    var previous = new LinkedHashMap<String, Object>(Map.of("id", branch, "billRevenue", 800, "operatingExpense", 600));
    when(repository.overviewBranchRows(from, to, scope)).thenReturn(List.of(current, noRevenue));
    when(repository.overviewBranchRows(priorFrom, priorTo, scope)).thenReturn(List.of(previous));
    when(repository.overviewCategories(from, to, scope)).thenReturn(List.of(Map.of("categoryKey", "POWER", "amount", 400)));
    when(repository.overviewCategories(priorFrom, priorTo, scope)).thenReturn(List.of(Map.of("categoryKey", "POWER", "amount", 300),
        Map.of("categoryKey", "RENT", "amount", 600)));
    when(repository.overviewSeries(from, to, scope, bucket)).thenReturn(List.of(
        new LinkedHashMap<>(Map.of("bucket", java.sql.Date.valueOf(from), "billRevenue", 1000, "forfeitedDeposits", 200, "expenses", 800))));
    when(repository.overviewSeries(priorFrom, priorTo, scope, bucket)).thenReturn(List.of(
        new LinkedHashMap<>(Map.of("bucket", priorFrom, "billRevenue", 800, "expenses", 600)),
        new LinkedHashMap<>(Map.of("bucket", priorTo.toString(), "billRevenue", 0, "expenses", 0))));
    when(repository.overviewCategorySeries(from, to, scope, bucket)).thenReturn(List.of(Map.of("bucket", from, "categoryKey", "POWER", "amount", 400)));
    when(repository.overviewCategorySeries(priorFrom, priorTo, scope, bucket)).thenReturn(List.of(Map.of("bucket", priorFrom, "categoryKey", "POWER", "amount", 300)));

    var result = service.overview(actor, from, to, List.of(branch, early, branch), "prev", bucket);
    assertThat(result).containsEntry("hasData", true).containsEntry("granularity", bucket);
    assertThat((Map<String, Object>) result.get("totals")).containsEntry("profit", new BigDecimal("400"))
        .containsEntry("investment", new BigDecimal("900")).containsEntry("revenue", new BigDecimal("1200"));
    var series = (List<Map<String, Object>>) result.get("series");
    assertThat(series).hasSize(2);
    assertThat(series.get(0)).containsEntry("label", label).containsEntry("profit", new BigDecimal("400"))
        .containsEntry("comparisonProfit", new BigDecimal("200")).containsEntry("expensesByCategory", Map.of("POWER", new BigDecimal("400")));
    assertThat(series.get(1)).containsEntry("profit", BigDecimal.ZERO);
    assertThat((List<Map<String, Object>>)result.get("categories")).anySatisfy(category ->
        assertThat(category).containsEntry("categoryKey", "RENT").containsEntry("current", BigDecimal.ZERO).containsEntry("comparison", new BigDecimal("600")));
  }

  @Test
  void rejectsInvalidScopeAndReportFiltersBeforeQueryingRows() {
    var repository = mock(MonthlyPerformanceRepository.class);
    var service = new MonthlyPerformanceService(repository);
    var actor = new Identity(UUID.randomUUID(), "manager", "HEAD_OFFICE_MANAGER", "", null, null);
    var from = LocalDate.of(2026, 11, 1);
    assertThat(assertThrows(ResponseStatusException.class, () -> service.overview(null, from, from, null, null, null))
        .getStatusCode().value()).isEqualTo(403);
    assertThat(assertThrows(ResponseStatusException.class, () -> service.overview(actor, null, from, null, null, null))
        .getReason()).contains("Khoảng ngày");
    assertThat(assertThrows(ResponseStatusException.class, () -> service.overview(actor, from.minusYears(2), from, null, null, null))
        .getReason()).contains("366 ngày");
    assertThat(assertThrows(ResponseStatusException.class, () -> service.overview(actor, from, LocalDate.now().plusMonths(1), null, "prev", "day"))
        .getReason()).contains("tương lai");
    assertThat(assertThrows(ResponseStatusException.class, () -> service.overview(actor, from, from, null, null, "year"))
        .getReason()).contains("gom nhóm");
    assertThat(assertThrows(ResponseStatusException.class, () -> service.overview(actor, from, from, null, "unknown", null))
        .getReason()).contains("Kỳ so sánh");
    assertThat(assertThrows(ResponseStatusException.class, () -> service.validateReportBranchIds(List.of(UUID.randomUUID())))
        .getReason()).contains("không tồn tại");
    assertThat(assertThrows(ResponseStatusException.class, () -> service.validateReportBranchIds(
        java.util.stream.Stream.generate(UUID::randomUUID).limit(51).toList())).getReason()).contains("50 cơ sở");
  }

  @Test
  @SuppressWarnings("unchecked")
  void report_currentAndPreviousMonths_matchesBranchesAndWeightsOccupancyByAvailableHours() {
    var previous = branchRow(BRANCH, "Cơ sở A", 80, -10, 2, 5, "OPEN");
    var first = branchRow(BRANCH, "Cơ sở A", 100, 30, 5, 10, "CLOSED");
    var second = branchRow(SECOND_BRANCH, "Cơ sở B", 0, -10, 0, 30, "OPEN");
    when(repository.monthlyRows(MONTH.minusMonths(1), null)).thenReturn(List.of(previous));
    when(repository.monthlyRows(MONTH, null)).thenReturn(List.of(first, second));
    when(repository.expenseGroups(MONTH, null)).thenReturn(List.of(Map.of("name", "Điện", "amount", 70)));

    var report = service.report(executive, MONTH, null);

    assertThat(report).containsEntry("month", "2026-11").containsEntry("periodStatus", "CLOSED");
    assertThat((Map<String, Object>)report.get("totals")).containsEntry("revenue", new BigDecimal("100"))
        .containsEntry("lossBranches", 1L).containsEntry("margin", new BigDecimal("20.00"))
        .containsEntry("occupancyRate", new BigDecimal("12.50"));
    assertThat((Map<String, Object>)report.get("changes")).containsEntry("revenue", new BigDecimal("25.00"))
        .containsEntry("profit", new BigDecimal("300.00")).containsEntry("fnbRevenue", null);
    assertThat(first).containsEntry("previousRevenue", new BigDecimal("80"));
    assertThat(second).containsEntry("previousRevenue", BigDecimal.ZERO).containsEntry("previousBookingCount", 0L);
    assertThat(report.get("expenseGroups")).isEqualTo(List.of(Map.of("name", "Điện", "amount", 70)));
  }

  @Test
  @SuppressWarnings("unchecked")
  void report_emptyMonth_usesZeroFinancialTotalsAndUnknownRatios() {
    var totals = (Map<String, Object>) service.report(executive, MONTH, null).get("totals");
    assertThat(totals).containsEntry("revenue", BigDecimal.ZERO).containsEntry("billCount", 0L)
        .containsEntry("branchCount", 0).containsEntry("margin", null).containsEntry("occupancyRate", null);
  }

  @Test
  void report_branchManager_mustUseAnActiveAssignedBranch() {
    var manager = new Identity(new UUID(0, 12), "manager", "BRANCH_MANAGER", "", BRANCH, "Cơ sở A");
    assertReportStatus(403, () -> service.report(manager, MONTH, null));
    assertReportStatus(403, () -> service.report(manager, MONTH, SECOND_BRANCH));
    assertReportStatus(403, () -> service.report(manager, MONTH, BRANCH));
    when(repository.isBranchManagerOf(manager.id(), BRANCH)).thenReturn(true);
    assertReportStatus(400, () -> service.report(manager, MONTH, BRANCH));
    verify(repository, never()).monthlyRows(any(), any());

    when(repository.activeBranchExists(BRANCH)).thenReturn(true);
    assertThat(service.report(manager, MONTH, BRANCH)).containsEntry("periodStatus", "OPEN");
    verify(repository).monthlyRows(MONTH, BRANCH);
  }

  @Test
  void report_invalidActorAndFutureMonth_rejectedBeforeReportQuery() {
    var receptionist = new Identity(new UUID(0, 13), "reception", "RECEPTIONIST", "", BRANCH, "Cơ sở A");
    assertReportStatus(403, () -> service.report(null, MONTH, null));
    assertReportStatus(403, () -> service.report(receptionist, MONTH, null));
    assertReportStatus(400, () -> service.report(executive, LocalDate.of(9998, 1, 1), null));
    verify(repository, never()).monthlyRows(any(), any());
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"2026-11-02", "1999-12-01", "9998-02-01"})
  void assistantReport_invalidHistoricalMonth_isRejectedWithoutReadingRows(String date) {
    LocalDate month = date == null ? null : LocalDate.parse(date);
    assertReportStatus(400, () -> service.assistantReport(executive, month, null));
    verify(repository, never()).monthlyRows(any(), any());
  }

  @Test
  void assistantReport_inactiveExistingBranch_canReadItsHistoryButAccountantCannotUseAssistant() {
    assertReportStatus(403, () -> service.assistantReport(null, MONTH, BRANCH));
    assertReportStatus(403, () -> service.assistantReport(accountant, MONTH, BRANCH));
    assertReportStatus(400, () -> service.assistantReport(executive, MONTH, BRANCH));
    when(repository.branchExists(BRANCH)).thenReturn(true);
    var snapshot = branchRow(BRANCH, "Cơ sở A", 160, 10, 3, 10, "CLOSED");
    when(repository.monthlyRows(MONTH, BRANCH)).thenReturn(List.of(snapshot));
    assertThat(service.assistantReport(executive, MONTH, BRANCH))
        .containsEntry("periodStatus", "CLOSED").containsEntry("results", List.of(snapshot));
    verify(repository, never()).activeBranchExists(BRANCH);
  }

  @Test
  void export_chainCsv_includesTheChainTotalAndAnAuditRecord() {
    when(repository.monthlyRows(MONTH, null)).thenReturn(List.of(branchRow(BRANCH, "Cơ sở A", 100, 20, 5, 10, "CLOSED")));
    var bytes = service.export(executive, MONTH, null, "csv");
    assertThat(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).contains("Cơ sở A", "Toàn chuỗi");
    verify(repository).insertReportAudit(executive.id(), null, "EXPORT_MONTHLY_PERFORMANCE",
        "{\"month\":\"2026-11\",\"format\":\"csv\"}");
  }

  @Test
  void export_accountantWorkbook_includesScopedAccountingEntries() throws Exception {
    when(repository.activeBranchExists(BRANCH)).thenReturn(true);
    when(repository.monthlyRows(MONTH, BRANCH)).thenReturn(List.of(branchRow(BRANCH, "Cơ sở A", 100, 20, 5, 10, "CLOSED")));
    var period = java.time.YearMonth.from(MONTH);
    when(repository.accountingEntries(period, List.of(BRANCH))).thenReturn(List.of());

    byte[] bytes = service.export(accountant, MONTH, BRANCH, "xlsx");
    try (var book = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(bytes))) {
      assertThat(book.getNumberOfSheets()).isGreaterThan(1);
    }
    verify(repository).accountingEntries(period, List.of(BRANCH));
  }

  @Test
  void export_executiveWorkbook_doesNotReadAccountingEntries() throws Exception {
    when(repository.activeBranchExists(BRANCH)).thenReturn(true);
    var bytes = service.export(executive, MONTH, BRANCH, "xlsx");
    try (var book = org.apache.poi.ss.usermodel.WorkbookFactory.create(new java.io.ByteArrayInputStream(bytes))) {
      assertThat(book.getNumberOfSheets()).isPositive();
    }
    verify(repository, never()).accountingEntries(any(), any());
    assertReportStatus(400, () -> service.export(executive, MONTH, BRANCH, "PDF"));
    assertReportStatus(403, () -> service.export(null, MONTH, BRANCH, "xlsx"));
  }

  private static Map<String, Object> branchRow(UUID id, String name, long revenue, long profit, long occupied,
                                               long capacity, String status) {
    var row = new LinkedHashMap<String, Object>();
    for (var key : List.of("revenue", "billRevenue", "roomRevenue", "fnbRevenue", "overtimeRevenue", "otherRevenue",
        "expenses", "operatingExpense", "salary", "investment", "profit", "netCashFlow", "forfeitedDeposits")) {
      row.put(key, BigDecimal.ZERO);
    }
    for (var key : List.of("billCount", "bookingCount", "completedBookings", "cancelledNoShowBookings", "expenseCount")) {
      row.put(key, 0L);
    }
    row.put("id", id);
    row.put("name", name);
    row.put("periodStatus", status);
    row.put("revenue", BigDecimal.valueOf(revenue));
    row.put("profit", BigDecimal.valueOf(profit));
    row.put("occupiedRoomHours", BigDecimal.valueOf(occupied));
    row.put("sellableRoomHours", BigDecimal.valueOf(capacity));
    return row;
  }

  private static void assertReportStatus(int expected, org.junit.jupiter.api.function.Executable action) {
    assertEquals(expected, assertThrows(ResponseStatusException.class, action).getStatusCode().value());
  }
}
