package com.gcmb.backend.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.dashboard.repository.BusinessAssistantRepository;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import com.gcmb.backend.workforce.repository.StaffRepository;
import com.gcmb.backend.workforce.service.StaffService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class BusinessAssistantReportingTest {
    private static final UUID BRANCH = UUID.randomUUID();
    private static final Identity EXECUTIVE = new Identity(UUID.randomUUID(), "executive", "HEAD_OFFICE_MANAGER", "/qlcc", null, null);
    private static final LocalDate NOVEMBER = LocalDate.of(2026, 11, 1);
    private static final List<Map<String, Object>> BRANCHES = List.of(Map.of("id", BRANCH, "name", "Hoa Bằng",
        "status", "ACTIVE", "months", "2026-09,2026-10,2026-11"));
    private final BusinessAssistantRepository repository = mock(BusinessAssistantRepository.class);
    private final MonthlyPerformanceService finance = mock(MonthlyPerformanceService.class);
    private final StaffService staff = mock(StaffService.class);
    private final BusinessAssistantContext context = new BusinessAssistantContext(repository, finance, staff);

    @BeforeEach
    void allowExecutive() { when(repository.isActiveHeadOfficeManager(EXECUTIVE.id())).thenReturn(true); }

    @Test
    void restrictsReportingToActiveExecutives() {
        var receptionist = new Identity(UUID.randomUUID(), "reception", "RECEPTIONIST", "/le-tan", BRANCH, "Hoa Bằng");
        assertThat(assertThrows(AuthFailure.class, () -> context.authorize(null)).status()).isEqualTo(403);
        assertThat(assertThrows(AuthFailure.class, () -> context.catalog(receptionist)).status()).isEqualTo(403);
        when(repository.isActiveHeadOfficeManager(EXECUTIVE.id())).thenReturn(false);
        assertThat(assertThrows(AuthFailure.class, () -> context.dailyReport(EXECUTIVE, "2026-11-01", null, BRANCH)).status()).isEqualTo(403);
        verifyNoInteractions(finance, staff);
    }

    @ParameterizedTest
    @CsvSource({"bad,2026-11-30,định dạng", "2026-11-30,2026-11-01,ngày bắt đầu", "2026-10-01,2026-11-02,tối đa 31", "1999-12-31,2000-01-01,năm 2000", "9998-01-01,9998-01-02,đến hôm nay"})
    void rejectsInvalidDailyRangesBeforeQueryingFinance(String from, String to, String reason) {
        assertThat(assertThrows(AuthFailure.class, () -> context.dailyReport(EXECUTIVE, from, to, null)))
            .hasMessageContaining(reason);
        verifyNoInteractions(finance);
    }

    @Test
    void mergesDailyRevenueWithOperatingFiguresAndFillsMissingDates() {
        var end = NOVEMBER.plusDays(1);
        when(repository.branchExists(BRANCH)).thenReturn(true);
        when(finance.overview(EXECUTIVE, NOVEMBER, end, List.of(BRANCH), "prev", "day")).thenReturn(Map.of(
            "series", List.of(Map.of("revenue", 1200, "expenses", 700, "profit", 500)),
            "totals", Map.of("revenue", 1200, "profit", 500, "privateReference", "exclude"),
            "branches", List.of(Map.of("name", "Hoa Bằng", "profit", 500, "privateReference", "exclude")),
            "categories", List.of(Map.of("categoryName", "Điện nước", "current", 700)),
            "comparisonFrom", "2026-10-30", "comparisonTo", "2026-10-31", "comparisonTotals", Map.of("revenue", 900),
            "hasData", false));
        when(finance.dailyRevenue(NOVEMBER, end.plusDays(1), BRANCH)).thenReturn(List.of(
            Map.of("date", NOVEMBER, "billCount", 2, "roomRevenue", 900, "fnbRevenue", 300)));

        var report = context.dailyReport(EXECUTIVE, NOVEMBER.toString(), end.toString(), BRANCH);
        var days = (List<?>)report.get("dailyHistory");
        assertThat(days).hasSize(2);
        assertThat(days.get(0).toString()).contains("profit=500", "roomRevenue=900", "billCount=2");
        assertThat(days.get(1).toString()).contains("revenue=0", "billCount=0");
        assertThat(report).containsEntry("hasData", true).containsEntry("comparisonStartDate", "2026-10-30");
        assertThat(report.get("totals").toString()).contains("billCount=2", "fnbRevenue=300").doesNotContain("privateReference");
        assertThat(report.get("branchPerformance").toString()).contains("Hoa Bằng").doesNotContain("privateReference");
        assertThat(report.get("expenseGroups").toString()).contains("Điện nước", "amount=700");
    }

    @Test
    void aggregatesRecordedMonthsAndOnlyIncludesRequestedBranchDetail() {
        when(repository.activityMonthsByBranch(any())).thenReturn(BRANCHES);
        var row = Map.<String, Object>of("id", BRANCH, "name", "Hoa Bằng", "revenue", 1500,
            "expenses", 1000, "profit", 500, "billCount", 2, "bookingCount", 4, "occupancyRate", 70, "periodStatus", "CLOSED");
        when(finance.assistantReport(eq(EXECUTIVE), any(), any())).thenReturn(Map.of("totals", row, "results", List.of(row), "periodStatus", "CLOSED"));

        var summarized = context.reports(EXECUTIVE, "2026-10", "2026-11", null, false);
        assertThat((List<?>)summarized.get("monthlyHistory")).hasSize(2);
        assertThat(summarized.get("monthlyHistory").toString()).doesNotContain("branchPerformance");
        assertThat(summarized.get("branchSummary").toString()).contains("revenue=3000", "bookingCount=8");
        var scoped = context.reports(EXECUTIVE, "2026-11", "2026-11", BRANCH, false);
        assertThat(scoped.get("monthlyHistory").toString()).contains("branchPerformance", "occupancyRate=70");
        verify(finance).assistantReport(EXECUTIVE, NOVEMBER, BRANCH);
        assertThat(context.reports(EXECUTIVE, "2026-07", "2026-08", null, true)).containsEntry("hasData", false);
    }

    @ParameterizedTest
    @CsvSource({"ROOM_COMBO,combo", "FNB_ITEM,food", "BOOKING_CHANNEL,channel"})
    void dispatchesPopularityQueriesForEachMetric(String kind, String metric) {
        var until = NOVEMBER.plusMonths(1);
        when(repository.branchExists(BRANCH)).thenReturn(true);
        var result = List.<Map<String, Object>>of(Map.of("name", "Hạng đầu", "count", 4));
        var coverage = Map.<String, Object>of("sample", metric);
        switch (kind) {
            case "ROOM_COMBO" -> {
                when(repository.popularityComboCoverage(NOVEMBER, until, BRANCH)).thenReturn(coverage);
                when(repository.popularityComboRanking(NOVEMBER, until, BRANCH, 5)).thenReturn(result);
            }
            case "FNB_ITEM" -> {
                when(repository.popularityFnbItemCoverage(NOVEMBER, until, BRANCH)).thenReturn(coverage);
                when(repository.popularityFnbItemRanking(NOVEMBER, until, BRANCH, 5)).thenReturn(result);
            }
            default -> {
                when(repository.popularityChannelCoverage(NOVEMBER, until, BRANCH)).thenReturn(coverage);
                when(repository.popularityChannelRanking(NOVEMBER, until, BRANCH, 5)).thenReturn(result);
            }
        }
        assertThat(context.popularity(EXECUTIVE, kind, "2026-11", "2026-11", BRANCH, 5))
            .containsEntry("ranking", result).containsEntry("coverage", coverage).containsEntry("hasData", true);
    }

    @Test
    void restrictsCurrentMonthFoodRankingToElapsedDays() {
        var today = LocalDate.now(FinancialPeriodService.ZONE);
        var from = YearMonth.from(today).atDay(1);
        when(repository.popularityFnbItemCoverage(from, today.plusDays(1), null)).thenReturn(Map.of());
        when(repository.popularityFnbItemRanking(from, today.plusDays(1), null, 20)).thenReturn(List.of());
        assertThat(context.popularity(EXECUTIVE, "FNB_ITEM", null, null, null, 20))
            .containsEntry("hasData", false).containsEntry("asOfDate", today.toString());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 21})
    void rejectsOutOfRangePopularityLimit(int limit) {
        assertThat(assertThrows(AuthFailure.class, () -> context.popularity(EXECUTIVE, "FNB_ITEM", null, null, null, limit)))
            .hasMessageContaining("1 đến 20");
    }

    @Test
    void snapshot_branchReport_usesOperationalSourcesAndOnlyApprovedFinancialFields() {
        var report = Map.<String, Object>of(
            "results", List.of(Map.of("name", "Hoa Bằng", "revenue", 1200, "bankAccount", "exclude-me")),
            "periodStatus", "CLOSED", "totals", Map.of("revenue", 1200),
            "previousTotals", Map.of("revenue", 1000), "expenseGroups", List.of());
        var rooms = List.<Map<String, Object>>of(Map.of("roomType", "Cinema", "rooms", 4));
        when(finance.report(EXECUTIVE, NOVEMBER, BRANCH)).thenReturn(report);
        when(repository.roomInventory(BRANCH)).thenReturn(rooms);
        when(repository.roomUsage(NOVEMBER, NOVEMBER.plusMonths(1), BRANCH))
            .thenReturn(List.of(Map.of("occupied_hours", 17)));
        when(repository.roomBilledRevenue(NOVEMBER, NOVEMBER.plusMonths(1), BRANCH))
            .thenReturn(List.of(Map.of("room_line_amount", 1200)));

        var snapshot = context.snapshot(EXECUTIVE, "2026-11", BRANCH);

        assertThat(snapshot).containsEntry("periodStatus", "CLOSED").containsEntry("roomInventory", rooms)
            .containsEntry("branchPerformance", List.of(Map.of("name", "Hoa Bằng", "revenue", 1200)))
            .containsEntry("roomUsage", List.of(Map.of("occupied_hours", 17)))
            .containsEntry("roomBilledRevenue", List.of(Map.of("room_line_amount", 1200)));
        assertThat(snapshot.toString()).doesNotContain("exclude-me");
        assertThat((List<?>)snapshot.get("sources")).hasSize(4);
        verify(repository).openIncidentSummary(BRANCH);
    }

    @ParameterizedTest
    @ValueSource(strings = {"bad", "1999-12", "9998-01"})
    void snapshot_invalidMonth_stopsBeforeAccessingFinancialData(String month) {
        assertThat(assertThrows(AuthFailure.class, () -> context.snapshot(EXECUTIVE, month, BRANCH)).status())
            .isEqualTo(400);
        verifyNoInteractions(finance);
    }

    @Test
    void staffTenureAnswer_tiedCandidates_reportsTruncationAndMissingPrimaryBranch() {
        var today = LocalDate.now(FinancialPeriodService.ZONE);
        var oldest = LocalDate.of(2015, 6, 14);
        var employees = List.of(
            new StaffRepository.SeniorEmployee("Nhân viên A", "Hoa Bằng", oldest, 3),
            new StaffRepository.SeniorEmployee("Nhân viên B", null, oldest, 3));
        when(staff.longestServingEmployees(EXECUTIVE, BRANCH, today))
            .thenReturn(new StaffService.TenureResult("Hoa Bằng", employees));

        assertThat(context.staffTenureAnswer(EXECUTIVE, BRANCH))
            .contains("Ngày vào làm: 14/06/2015", "Nhân viên A · Hoa Bằng",
                "Nhân viên B · Chưa có cơ sở chính", "Hiển thị 2 trên 3 nhân viên");
    }

    @Test
    void staffTenureAnswer_emptyBranch_explainsAbsenceOfActiveEmployees() {
        when(staff.longestServingEmployees(eq(EXECUTIVE), eq(BRANCH), any()))
            .thenReturn(new StaffService.TenureResult("Hoa Bằng", List.of()));
        assertThat(context.staffTenureAnswer(EXECUTIVE, BRANCH))
            .isEqualTo("Chưa có hồ sơ nhân viên đang làm việc tại Hoa Bằng.");
    }

    @Test
    void staffTools_currentDateAndExplicitEnd_keepSelectedBranchScope() {
        var today = LocalDate.now(FinancialPeriodService.ZONE);
        when(staff.headcount(EXECUTIVE, BRANCH)).thenReturn(Map.of("count", 2));
        when(staff.workforceActivity(EXECUTIVE, BRANCH, today, today)).thenReturn(Map.of("workedHours", 6));
        assertThat(context.staffHeadcount(EXECUTIVE, BRANCH)).containsEntry("count", 2);
        assertThat(context.workforceActivity(EXECUTIVE, BRANCH, " ", null)).containsEntry("workedHours", 6);
        context.workforceActivity(EXECUTIVE, BRANCH, "2024-02-01", "2024-02-29");
        verify(staff).workforceActivity(EXECUTIVE, BRANCH, LocalDate.of(2024, 2, 1), LocalDate.of(2024, 2, 29));
    }

    @ParameterizedTest
    @CsvSource({"bad,2024-02-01", "1999-01-01,2000-01-01", "2024-02-02,2024-02-01",
        "2024-01-01,2024-02-01", "9999-01-01,9999-01-01"})
    void workforceActivity_invalidDayRange_stopsBeforeQueryingStaff(String from, String to) {
        assertThat(assertThrows(AuthFailure.class, () -> context.workforceActivity(EXECUTIVE, BRANCH, from, to)).status())
            .isEqualTo(400);
        verifyNoInteractions(staff);
    }

    @Test
    void reports_noRecordedMonths_defaultsToCurrentMonthWithoutQueryingFinancialData() {
        var branchWithoutHistory = Map.<String, Object>of("id", BRANCH, "name", "Hoa Bằng", "status", "ACTIVE");
        when(repository.activityMonthsByBranch(any())).thenReturn(List.of(branchWithoutHistory));
        var result = context.reports(EXECUTIVE, null, "", BRANCH, false);
        assertThat(result).containsEntry("hasData", false).containsEntry("monthlyHistory", List.of());
        assertThat(context.catalog(EXECUTIVE).get(0)).containsEntry("availableMonths", List.of());
        verifyNoInteractions(finance);
    }

    @ParameterizedTest
    @CsvSource({"bad,2026-11", "1999-01,2026-11", "2026-11,2026-10", "2026-11,9998-01"})
    void reports_invalidRange_doesNotQueryFinancialData(String from, String to) {
        when(repository.activityMonthsByBranch(any())).thenReturn(BRANCHES);
        assertThat(assertThrows(AuthFailure.class, () -> context.reports(EXECUTIVE, from, to, BRANCH, false)).status())
            .isEqualTo(400);
        verifyNoInteractions(finance);
    }

    @Test
    void reportTools_unknownBranch_returnsValidationErrorBeforeFetchingData() {
        assertThat(assertThrows(AuthFailure.class, () -> context.reports(EXECUTIVE, "2026-11", "2026-11", BRANCH, true)))
            .hasMessageContaining("Không tìm thấy cơ sở");
        assertThat(assertThrows(AuthFailure.class, () -> context.dailyReport(EXECUTIVE, "2026-11-01", null, BRANCH)))
            .hasMessageContaining("Không tìm thấy cơ sở");
        assertThat(assertThrows(AuthFailure.class, () -> context.popularity(EXECUTIVE, "BOOKING_CHANNEL", "2026-11", "2026-11", BRANCH, 1)))
            .hasMessageContaining("Không tìm thấy cơ sở");
        verifyNoInteractions(finance);
    }

    @Test
    void popularity_currentMonthChannels_useFullPeriodEvenWhenTheMonthIsIncomplete() {
        var month = YearMonth.now(FinancialPeriodService.ZONE);
        var end = month.plusMonths(1).atDay(1);
        when(repository.popularityChannelCoverage(month.atDay(1), end, null)).thenReturn(Map.of());
        when(repository.popularityChannelRanking(month.atDay(1), end, null, 1)).thenReturn(List.of());
        assertThat(context.popularity(EXECUTIVE, "BOOKING_CHANNEL", "", month.toString(), null, 1))
            .containsEntry("asOfDate", LocalDate.now(FinancialPeriodService.ZONE).toString());
        verify(repository).popularityChannelRanking(month.atDay(1), end, null, 1);
    }
}
