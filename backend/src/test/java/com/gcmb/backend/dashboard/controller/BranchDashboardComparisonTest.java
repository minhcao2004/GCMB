package com.gcmb.backend.dashboard.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.dashboard.repository.DashboardRepository;
import com.gcmb.backend.dashboard.service.MonthlyPerformanceService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BranchDashboardComparisonTest {
    private static final UUID BRANCH = new UUID(0, 1);
    private static final Identity MANAGER = new Identity(new UUID(0, 2), "manager", "BRANCH_MANAGER", "", BRANCH, "Cơ sở A");
    private static final Identity HEAD = new Identity(new UUID(0, 3), "director", "HEAD_OFFICE_MANAGER", "", null, null);
    private final DashboardRepository dashboard = mock(DashboardRepository.class);
    private final MonthlyPerformanceService performance = mock(MonthlyPerformanceService.class);
    private final DashboardController controller = new DashboardController(dashboard, performance);

    @ParameterizedTest
    @CsvSource({
        "DAY, 2024-03-01, 2024-03-01, 2024-02-29, 2024-02-29",
        "MONTH, 2024-03-01, 2024-03-31, 2024-02-01, 2024-02-29",
        "MONTH, 2024-03-01, 2024-03-10, 2024-02-01, 2024-02-10",
        "YEAR, 2024-01-01, 2024-12-31, 2023-01-01, 2023-12-31",
        "YEAR, 2024-01-01, 2024-02-29, 2023-01-01, 2023-02-28",
        "RANGE, 2024-03-01, 2024-03-03, 2024-02-27, 2024-02-29"
    })
    void returnsComparableTotalsForTheAssignedBranch(String period, String from, String to,
                                                      String previousFrom, String previousTo) {
        var dashboard = mock(DashboardRepository.class);
        var performance = mock(MonthlyPerformanceService.class);
        var controller = new DashboardController(dashboard, performance);
        var branchId = UUID.randomUUID();
        var actor = new Identity(UUID.randomUUID(), "manager", "BRANCH_MANAGER", "", branchId, "Cơ sở A");
        var previousStart = LocalDate.parse(previousFrom);
        var previousEndExclusive = LocalDate.parse(previousTo).plusDays(1);
        when(dashboard.isBranchManagerOf(actor.id(), branchId)).thenReturn(true);
        when(dashboard.findBranchTimezone(branchId)).thenReturn("Asia/Ho_Chi_Minh");
        when(performance.report(actor, LocalDate.of(2024, 6, 1), branchId))
            .thenReturn(Map.of("results", List.of(Map.of("id", branchId))));
        when(performance.dailyRevenue(previousStart, previousEndExclusive, branchId)).thenReturn(List.of(
            Map.of("revenue", 1000, "billCount", 10, "fnbRevenue", 500)));

        var result = controller.branch(actor, "2024-06", period, from, to, null, null, null, null);

        assertEquals(Map.of("from", previousFrom, "to", previousTo, "summary",
            Map.of("revenue", BigDecimal.valueOf(1000), "billCount", 10L, "fnbRevenue", BigDecimal.valueOf(500))),
            result.get("reportComparison"));
        verify(performance).dailyRevenue(previousStart, previousEndExclusive, branchId);
    }

    @Test
    void chain_selectedBranch_scopesOperationalMetricsAndKeepsFinancialTotals() {
        var start = LocalDate.parse("2024-02-01");
        var end = LocalDate.parse("2024-03-01");
        var branch = List.<Map<String, Object>>of(Map.of("id", BRANCH));
        var daily = List.<Map<String, Object>>of(Map.of("revenue", 1200));
        var totals = Map.of("revenue", 1200);
        when(performance.report(HEAD, start, BRANCH)).thenReturn(Map.of(
            "results", branch, "totals", totals, "previousTotals", Map.of(),
            "changes", Map.of(), "revenueGroups", List.of(), "expenseGroups", List.of()));
        when(dashboard.findActiveBranchOptions()).thenReturn(branch);
        when(performance.dailyRevenue(start, BRANCH)).thenReturn(daily);
        when(dashboard.hourlyOccupancy(start, end, BRANCH)).thenReturn(List.of(Map.of("hour", 9)));
        when(dashboard.operationalWarnings(BRANCH)).thenReturn(List.of(Map.of("kind", "LOW_STOCK")));

        var result = controller.chain(HEAD, "2024-02", BRANCH);

        assertEquals(branch, result.get("occupancyByBranch"));
        assertEquals(totals, result.get("totals"));
        assertEquals(daily, result.get("dailyRevenue"));
        assertEquals(List.of(Map.of("hour", 9)), result.get("hourlyOccupancy"));
        assertEquals(List.of(Map.of("kind", "LOW_STOCK")), result.get("warnings"));
        verify(dashboard).revenueMix(start, end, BRANCH);
        verify(dashboard).roomTypePerformance(start, end, BRANCH);
    }

    @ParameterizedTest
    @CsvSource({
        "day, 2024-02-29, 2024-02-29, 2024-03-01",
        "month, 2024-02, 2024-02-01, 2024-03-01",
        "year, 2024, 2024-01-01, 2025-01-01"
    })
    void customerSources_validPeriod_usesExclusiveEndAndActorScope(String period, String date, String from, String to) {
        var start = LocalDate.parse(from);
        var end = LocalDate.parse(to);
        var sources = List.<Map<String, Object>>of(Map.of("channel", "WALK_IN", "count", 5));
        when(dashboard.isBranchManagerOf(MANAGER.id(), BRANCH)).thenReturn(true);
        when(dashboard.customerSourceCounts(start, end, BRANCH)).thenReturn(sources);

        assertEquals(Map.of("sources", sources), controller.branchCustomerSources(MANAGER, period, date));
        assertEquals(Map.of("sources", sources), controller.chainCustomerSources(HEAD, period, date, BRANCH));
    }

    @ParameterizedTest
    @CsvSource({"week, 2024-02-29", "day, 2023-02-29", "year, 0000", "year, +10000"})
    void customerSources_invalidCalendarInput_rejectsBeforeQuerying(String period, String date) {
        assertStatus(400, () -> controller.chainCustomerSources(HEAD, period, date, null));
        verifyNoInteractions(dashboard);
    }

    @Test
    void dashboard_wrongRoleOrAssignment_returnsForbidden() {
        assertStatus(403, () -> controller.chain(null, "2024-02", null));
        assertStatus(403, () -> controller.chain(MANAGER, "2024-02", BRANCH));
        assertStatus(403, () -> controller.branchCustomerSources(MANAGER, "DAY", "2024-02-29"));
        var managerWithoutBranch = new Identity(MANAGER.id(), "manager", "BRANCH_MANAGER", "", null, null);
        assertStatus(403, () -> controller.branchCustomerSources(managerWithoutBranch, "DAY", "2024-02-29"));
        verifyNoInteractions(performance);
    }

    @ParameterizedTest
    @MethodSource("revenueRanges")
    void branch_validRevenuePeriod_keepsIndependentReportScope(
        String period, String date, String customFrom, String customTo, String expectedDate, String from, String to) {
        allowBranch();
        var reportMonth = LocalDate.parse("2024-06-01");
        when(performance.report(MANAGER, reportMonth, BRANCH)).thenReturn(Map.of("results", List.of(Map.of("id", BRANCH))));
        when(performance.dailyRevenue(LocalDate.parse(from), LocalDate.parse(to), BRANCH))
            .thenReturn(List.of(Map.of("revenue", new BigDecimal("100.40"), "billCount", 2),
                Map.of("revenue", "20.60", "fnbRevenue", 7)));

        var result = controller.branch(MANAGER, "2024-06", null, null, null, period, date, customFrom, customTo);

        assertEquals("2024-06-01", result.get("scopeFrom"));
        assertEquals("2024-06-30", result.get("scopeTo"));
        assertEquals(expectedDate, result.get("revenueDate"));
        assertEquals(Map.of("revenue", new BigDecimal("121.00"), "fnbRevenue", new BigDecimal("7"),
            "billCount", 2L), result.get("revenueSummary"));
        verify(dashboard).topItems(reportMonth, reportMonth.plusMonths(1), BRANCH);
    }

    static Stream<Arguments> revenueRanges() {
        return Stream.of(
            Arguments.of(" day ", null, null, null, "2024-06-01", "2024-06-01", "2024-06-02"),
            Arguments.of("year", "", null, null, "2024", "2024-01-01", "2025-01-01"),
            Arguments.of("month", " 2024-02 ", null, null, "2024-02", "2024-02-01", "2024-03-01"),
            Arguments.of("range", null, "2024-02-28", "2024-02-29", "2024-02-28/2024-02-29", "2024-02-28", "2024-03-01"));
    }

    @ParameterizedTest
    @MethodSource("badFilters")
    void branch_invalidFilter_rejectsWithoutRunningReport(
        String month, String scope, String scopeFrom, String scopeTo,
        String period, String date, String from, String to) {
        allowBranch();
        assertStatus(400, () -> controller.branch(MANAGER, month, scope, scopeFrom, scopeTo, period, date, from, to));
        verifyNoInteractions(performance);
    }

    static Stream<Arguments> badFilters() {
        return Stream.of(
            Arguments.of("2024-6", null, null, null, null, null, null, null),
            Arguments.of("2024-06", "RANGE", "2024-02-01", null, null, null, null, null),
            Arguments.of("2024-06", "RANGE", "2024-02-02", "2024-02-01", null, null, null, null),
            Arguments.of("2024-06", "RANGE", "2023-01-01", "2024-02-01", null, null, null, null),
            Arguments.of("2024-06", "RANGE", "2024-02-01", "2999-02-02", null, null, null, null),
            Arguments.of("2024-06", "DAY", "2024-02-01", "2024-02-02", null, null, null, null),
            Arguments.of("2024-06", "UNKNOWN", null, null, null, null, null, null),
            Arguments.of("2024-06", "DAY", "2024-02-31", "2024-02-31", null, null, null, null),
            Arguments.of("2024-06", null, null, null, "WEEK", null, null, null),
            Arguments.of("2024-06", null, null, null, "DAY", "2999-03-01", null, null),
            Arguments.of("2024-06", null, null, null, "RANGE", null, "", "2024-01-01"),
            Arguments.of("2024-06", null, null, null, "RANGE", null, "2024-01-01", " "),
            Arguments.of("2024-06", null, null, null, "RANGE", null, "2024-02-02", "2024-02-01"),
            Arguments.of("2024-06", null, null, null, "RANGE", null, "2023-01-01", "2024-02-01"));
    }

    @Test
    void branch_unavailableBranchReport_returnsNotFound() {
        allowBranch();
        when(performance.report(MANAGER, LocalDate.of(2024, 6, 1), BRANCH)).thenReturn(Map.of("results", List.of()));
        assertStatus(404, () -> controller.branch(MANAGER, "2024-06", null, null, null, null, null, null, null));
    }

    @Test
    void chainRevenueMix_leapDay_usesInclusiveEndDate() {
        var from = LocalDate.parse("2024-02-28");
        var end = LocalDate.parse("2024-03-01");
        var categories = List.<Map<String, Object>>of(Map.of("type", "ROOM", "amount", 50));
        when(dashboard.revenueMix(from, end, BRANCH)).thenReturn(categories);

        assertEquals(Map.of("from", "2024-02-28", "to", "2024-02-29", "revenueMix", categories),
            controller.chainRevenueMix(HEAD, "2024-02-28", "2024-02-29", BRANCH));
    }

    @ParameterizedTest
    @CsvSource({"2024-03-01, 2024-02-29", "2999-03-01, 2999-03-01", "2023-01-01, 2024-02-29", "bad, 2024-02-29"})
    void chainRevenueMix_invalidDates_rejectsBeforeQuerying(String from, String to) {
        assertStatus(400, () -> controller.chainRevenueMix(HEAD, from, to, null));
        verifyNoInteractions(dashboard);
    }

    private void allowBranch() {
        when(dashboard.isBranchManagerOf(MANAGER.id(), BRANCH)).thenReturn(true);
        when(dashboard.findBranchTimezone(BRANCH)).thenReturn("Asia/Ho_Chi_Minh");
    }

    private static void assertStatus(int expected, org.junit.jupiter.api.function.Executable action) {
        assertEquals(expected, assertThrows(ResponseStatusException.class, action).getStatusCode().value());
    }
}
