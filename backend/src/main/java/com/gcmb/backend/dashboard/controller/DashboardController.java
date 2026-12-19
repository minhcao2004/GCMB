package com.gcmb.backend.dashboard.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.dashboard.repository.DashboardRepository;
import com.gcmb.backend.dashboard.service.MonthlyPerformanceService;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class DashboardController {
    private final DashboardRepository dashboardRepository;
    private final MonthlyPerformanceService monthlyPerformanceService;

    public DashboardController(DashboardRepository dashboardRepository, MonthlyPerformanceService monthlyPerformanceService) {
        this.dashboardRepository = dashboardRepository;
        this.monthlyPerformanceService = monthlyPerformanceService;
    }

    public Map<String, Object> chain(Identity actor, String month, UUID branchId) {
        return chain(actor, month, branchId, null, null, null);
    }

    // Nguồn dữ liệu dashboard cấp cao cho công suất phòng, booking và cảnh báo vận hành. KPI tài chính đi qua FinancialController.financialOverview().
    @GetMapping("/api/v1/head-office/dashboard")
    @Transactional(readOnly = true)
    @SuppressWarnings("unchecked")
    public Map<String, Object> chain(@AuthenticationPrincipal Identity actor, @RequestParam String month,
                                     @RequestParam(required = false) UUID branchId,
                                     @RequestParam(required = false) String period,
                                     @RequestParam(required = false) String from,
                                     @RequestParam(required = false) String to) {
        requireRole(actor, "HEAD_OFFICE_MANAGER");
        LocalDate start = month(month);
        ReportRange selectedReport = null;
        if (period != null || from != null || to != null) {
            LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
            selectedReport = reportRange(period, from, to, start, today);
            if (selectedReport.to().isAfter(today))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không thể xem báo cáo đến ngày trong tương lai.");
        }
        List<Map<String, Object>> options = dashboardRepository.findActiveBranchOptions();
        Map<String, Object> report = monthlyPerformanceService.report(actor,start,branchId);
        List<Map<String,Object>> rows = (List<Map<String,Object>>) report.get("results");
        Map<String, Object> result = new LinkedHashMap<>(Map.ofEntries(Map.entry("month",month),Map.entry("branches",options),Map.entry("results",rows),
            Map.entry("totals",report.get("totals")),Map.entry("previousTotals",report.get("previousTotals")),
            Map.entry("changes",report.get("changes")),Map.entry("revenueGroups",report.get("revenueGroups")),
            Map.entry("expenseGroups",report.get("expenseGroups")),Map.entry("dailyRevenue",dailyRevenue(start,branchId)),
            Map.entry("revenueMix",revenueMix(start,branchId)),Map.entry("occupancyByBranch",rows),
            Map.entry("hourlyOccupancy",dashboardRepository.hourlyOccupancy(start,start.plusMonths(1),branchId)),
            Map.entry("roomTypePerformance",dashboardRepository.roomTypePerformance(start,start.plusMonths(1),branchId)),
            Map.entry("warnings",dashboardRepository.operationalWarnings(branchId))));
        // Giữ các thẻ vận hành theo tháng; biểu đồ dùng đúng kỳ ngày/tháng/năm đang chọn.
        if (selectedReport != null) {
            ReportRange previousReport = selectedReport.previous();
            result.put("periodTotals", dashboardRepository.operatingSummary(selectedReport.from(), selectedReport.toExclusive(), branchId));
            result.put("comparisonPeriodTotals", dashboardRepository.operatingSummary(previousReport.from(), previousReport.toExclusive(), branchId));
        }
        return result;
    }

    /**
     * Cấp dữ liệu cho BranchOverviewDashboard trong một giao dịch chỉ đọc.
     * Tham số month xác định tháng dùng để lấy dòng result. Nhóm scope xác định kỳ của ba thẻ tài chính,
     * hạng phòng và giờ cao điểm. Nhóm revenue xác định kỳ của biểu đồ Xu hướng doanh thu.
     * Nguồn khách có API riêng để đổi kỳ độc lập với các phần trên.
     */
    // Tổng quan Quản lý cơ sở trả các thẻ KPI và biểu đồ từ hai bộ lọc độc lập.
    @GetMapping("/api/v1/branch-management/dashboard")
    @Transactional(readOnly = true)
    public Map<String, Object> branch(@AuthenticationPrincipal Identity actor, @RequestParam String month,
                                      @RequestParam(required = false) String scopePeriod,
                                      @RequestParam(required = false) String scopeFrom,
                                      @RequestParam(required = false) String scopeTo,
                                      @RequestParam(required = false) String revenuePeriod,
                                      @RequestParam(required = false) String revenueDate,
                                      @RequestParam(required = false) String revenueFrom,
                                      @RequestParam(required = false) String revenueTo) {
        // SessionFilter đã xác thực phiên và xử lý X-GCMB-Branch-Id nếu có. Chỉ lấy mã cơ sở từ Identity
        // để các truy vấn bên dưới cùng dùng phạm vi của quản lý đang đăng nhập.
        requireRole(actor, "BRANCH_MANAGER");
        // Phạm vi được kiểm tra lại tại máy chủ, kể cả khi không có header chọn cơ sở.
        requireAssignedBranch(actor);
        // Chuẩn hóa month về ngày đầu tháng. Lấy ngày hiện tại theo múi giờ đã lưu của cơ sở để kiểm tra
        // các khoảng ngày và chọn đúng lịch ca khi máy chủ đặt ở múi giờ khác.
        LocalDate start = month(month);
        String timezone = dashboardRepository.findBranchTimezone(actor.branchId());
        LocalDate today = LocalDate.now(java.time.ZoneId.of(timezone));
        // Kiểm tra cả hai bộ lọc trước khi chạy các truy vấn tổng hợp. ReportRange lưu ngày cuối có tính vào kỳ,
        // còn RevenueRange lưu mốc đầu tiên nằm ngoài kỳ để dùng trực tiếp với điều kiện SQL.
        ReportRange selectedReport = reportRange(scopePeriod, scopeFrom, scopeTo, start, today);
        RevenueRange selectedRevenue = revenueRange(revenuePeriod, revenueDate, revenueFrom, revenueTo, start, today);
        // report trả danh sách theo cơ sở. Truyền đúng một branchId nên chỉ cần dòng đầu cho result.
        // Dòng này cung cấp id để React đối chiếu phạm vi và các giá trị tháng dự phòng cho KPI.
        Map<String,Object> report = monthlyPerformanceService.report(actor,start,actor.branchId());
        List<Map<String,Object>> rows = (List<Map<String,Object>>) report.get("results");
        // Không có dòng cơ sở là lỗi 404. Một cơ sở có dòng báo cáo với doanh thu bằng 0 vẫn xem được.
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cơ sở.");
        // Trạng thái phòng và các chỉ số vận hành lấy theo hiện trạng.
        // Nhóm operations gồm số phòng theo trạng thái, số sự cố, tồn thấp và nhân sự hôm nay.
        // Các truy vấn này chỉ nhận mã cơ sở nên đổi kỳ báo cáo không làm thay đổi ngày đếm nhân viên.
        Map<String, Object> operational = dashboardRepository.branchOperations(actor.branchId());
        // Biểu đồ Xu hướng doanh thu dùng bộ lọc revenue*. dailyRevenue là các điểm, revenueSummary là tổng biểu đồ.
        // selectedRevenue.to() đã là ngày loại trừ. Ví dụ chọn tháng 02/2024 thì đọc từ 01/02 đến trước 01/03.
        List<Map<String,Object>> dailyRevenue = monthlyPerformanceService.dailyRevenue(selectedRevenue.from(), selectedRevenue.to(), actor.branchId());
        Map<String,Object> revenueSummary = revenueSummary(dailyRevenue);
        // Thẻ Doanh thu, Doanh thu F&B và Tổng giao dịch lấy từ reportSummary theo bộ lọc scope*.
        // Chuyển ngày cuối người dùng chọn sang mốc loại trừ đúng một lần. Không trả lại cả chuỗi ngày của kỳ này.
        List<Map<String,Object>> reportDailyRevenue = monthlyPerformanceService.dailyRevenue(selectedReport.from(), selectedReport.toExclusive(), actor.branchId());
        Map<String,Object> reportSummary = revenueSummary(reportDailyRevenue);
        // Kỳ đối chiếu dùng cùng nguồn dữ liệu để giao diện tính tỷ lệ tăng giảm.
        var previousReport = selectedReport.previous();
        // Gửi hai ngày theo cách hiển thị trên giao diện. Chỉ khi truy vấn mới cộng một ngày vào ngày cuối.
        // React dùng từng giá trị trong summary làm mẫu số khi tính phần trăm thay đổi.
        Map<String,Object> reportComparison = Map.of(
            "from", previousReport.from().toString(),
            "to", previousReport.to().toString(),
            "summary", revenueSummary(monthlyPerformanceService.dailyRevenue(
                previousReport.from(), previousReport.toExclusive(), actor.branchId())));
        // Trả cả kỳ đã chuẩn hóa để giao diện biết dữ liệu có còn khớp với bộ lọc đang chọn sau khi tải xong hay không.
        return Map.ofEntries(
            Map.entry("month", month),
            Map.entry("scopePeriod", selectedReport.period()),
            Map.entry("scopeFrom", selectedReport.from().toString()),
            Map.entry("scopeTo", selectedReport.to().toString()),
            Map.entry("result", rows.get(0)),
            Map.entry("operations", operational),
            // revenueSummary đi cùng dailyRevenue của biểu đồ. reportSummary và reportComparison là cặp số liệu của các thẻ.
            Map.entry("revenuePeriod", selectedRevenue.period()),
            Map.entry("revenueDate", selectedRevenue.date()),
            Map.entry("revenueSummary", revenueSummary),
            Map.entry("reportSummary", reportSummary),
            Map.entry("reportComparison", reportComparison),
            Map.entry("dailyRevenue", dailyRevenue),
            // Bốn truy vấn từ revenueMix đến topItems dùng kỳ tổng quan. Trang cơ sở hiển thị hourlyOccupancy và roomTypePerformance.
            // API cũng trả cơ cấu thu và các món bán nhiều trong kỳ.
            Map.entry("revenueMix", dashboardRepository.revenueMix(selectedReport.from(), selectedReport.toExclusive(), actor.branchId())),
            Map.entry("hourlyOccupancy", dashboardRepository.hourlyOccupancy(selectedReport.from(), selectedReport.toExclusive(), actor.branchId())),
            Map.entry("roomTypePerformance", dashboardRepository.roomTypePerformance(selectedReport.from(), selectedReport.toExclusive(), actor.branchId())),
            Map.entry("topItems", dashboardRepository.topItems(selectedReport.from(), selectedReport.toExclusive(), actor.branchId())),
            // Ba danh sách cuối lấy tình hình hiện tại. todayShifts dùng ngày địa phương đã xác định ở đầu yêu cầu.
            Map.entry("lowStockItems", dashboardRepository.lowStock(actor.branchId())),
            Map.entry("openIncidents", dashboardRepository.openIncidents(actor.branchId())),
            Map.entry("todayShifts", dashboardRepository.todayShifts(actor.branchId(), today)));
    }

    @GetMapping("/api/v1/head-office/dashboard/customer-sources")
    @Transactional(readOnly = true)
    public Map<String, Object> chainCustomerSources(@AuthenticationPrincipal Identity actor,
            @RequestParam String period, @RequestParam String date, @RequestParam(required = false) UUID branchId) {
        requireRole(actor, "HEAD_OFFICE_MANAGER");
        return customerSources(period, date, branchId);
    }

    /**
     * Biểu đồ Nguồn khách gửi period và date qua yêu cầu riêng. Mã cơ sở lấy từ danh tính đã xác thực,
     * kể cả khi người dùng quản lý nhiều cơ sở hoặc mở các cơ sở khác nhau trên nhiều tab.
     */
    @GetMapping("/api/v1/branch-management/dashboard/customer-sources")
    @Transactional(readOnly = true)
    public Map<String, Object> branchCustomerSources(@AuthenticationPrincipal Identity actor,
            @RequestParam String period, @RequestParam String date) {
        // Lặp lại cả hai bước kiểm tra vì có thể gọi trực tiếp API này mà chưa tải trang tổng quan.
        requireRole(actor, "BRANCH_MANAGER");
        requireAssignedBranch(actor);
        return customerSources(period, date, actor.branchId());
    }

    // Nguồn dữ liệu dashboard cho Nguồn khách của cả hai màn quản lý dùng chung truy vấn đếm booking theo kênh.
    private Map<String, Object> customerSources(String period, String date, UUID branchId) {
        CustomerSourceRange range = customerSourceRange(period, date);
        // Repository đếm lượt đặt theo kênh. Biểu đồ tự tính tổng và sắp xếp các kênh theo số lượt.
        List<Map<String, Object>> sources = dashboardRepository.customerSourceCounts(range.from(), range.toExclusive(), branchId);
        return Map.of("sources", sources);
    }

    // Đổi chuỗi ngày, tháng hoặc năm thành khoảng đóng ở đầu, mở ở cuối. Mỗi nhánh lấy mốc đầu kỳ kế tiếp
    // để bao gồm trọn ngày cuối, kể cả tháng 2 năm nhuận.
    private static CustomerSourceRange customerSourceRange(String period, String date) {
        try {
            // Chuẩn hóa tên kỳ rồi dùng bộ phân tích ngày tương ứng với YYYY-MM-DD, YYYY-MM hoặc YYYY.
            CustomerSourceRange range = switch (period.trim().toUpperCase(Locale.ROOT)) {
                case "DAY" -> {
                    LocalDate day = LocalDate.parse(date);
                    yield new CustomerSourceRange(day, day.plusDays(1));
                }
                case "MONTH" -> {
                    YearMonth month = YearMonth.parse(date);
                    yield new CustomerSourceRange(month.atDay(1), month.plusMonths(1).atDay(1));
                }
                case "YEAR" -> {
                    Year year = Year.parse(date);
                    yield new CustomerSourceRange(year.atDay(1), year.plusYears(1).atDay(1));
                }
                default -> throw new DateTimeException("Unsupported customer source period");
            };
            // Giới hạn năm bắt đầu từ 1 đến 9999. Sai định dạng, ngày không tồn tại hoặc kỳ không hỗ trợ đều trả HTTP 400.
            if (range.from().getYear() < 1 || range.from().getYear() > 9999)
                throw new DateTimeException("Unsupported customer source year");
            return range;
        } catch (DateTimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày hoặc kỳ thống kê nguồn khách không hợp lệ.");
        }
    }

    private record CustomerSourceRange(LocalDate from, LocalDate toExclusive) {}

    private List<Map<String, Object>> dailyRevenue(LocalDate start, UUID branchId) {
        return monthlyPerformanceService.dailyRevenue(start,branchId);
    }

    /**
     * Xác định phạm vi truy vấn riêng cho Xu hướng doanh thu. DAY, MONTH và YEAR đọc revenueDate.
     * RANGE dùng revenueFrom và revenueTo. Trường to của kết quả luôn là ngày đầu tiên bị loại khỏi phép tính.
     */
    private RevenueRange revenueRange(String period, String date, String fromValue, String toValue, LocalDate defaultMonth, LocalDate today) {
        String selectedPeriod = period == null ? "MONTH" : period.trim().toUpperCase(Locale.ROOT);
        // Khi thiếu revenueDate, lấy ngày đầu tháng cho DAY, năm cho YEAR và chuỗi năm-tháng cho MONTH.
        String selectedDate = date == null || date.isBlank()
            ? ("DAY".equals(selectedPeriod) ? defaultMonth.toString() : "YEAR".equals(selectedPeriod) ? String.valueOf(defaultMonth.getYear()) : YearMonth.from(defaultMonth).toString())
            : date.trim();
        try {
            LocalDate from;
            LocalDate to;
            // API hỗ trợ cả DAY. Giao diện cơ sở hiện cho chọn tháng, năm và khoảng ngày trên biểu đồ.
            // Với tháng và năm, truy vấn trọn kỳ lịch. Giao diện giới hạn trục thời gian của kỳ đang diễn ra đến hôm nay.
            switch (selectedPeriod) {
                case "DAY" -> { from = LocalDate.parse(selectedDate); to = from.plusDays(1); }
                case "MONTH" -> { YearMonth month = YearMonth.parse(selectedDate); from = month.atDay(1); to = month.plusMonths(1).atDay(1); }
                case "YEAR" -> { int year = java.time.Year.parse(selectedDate).getValue(); from = LocalDate.of(year, 1, 1); to = from.plusYears(1); }
                case "RANGE" -> {
                    // Khoảng tùy chọn bắt buộc đủ hai mốc. Không dùng ngày mặc định để thay một đầu bị thiếu.
                    if (fromValue == null || fromValue.isBlank() || toValue == null || toValue.isBlank())
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn đầy đủ ngày bắt đầu và ngày kết thúc.");
                    from = LocalDate.parse(fromValue.trim());
                    LocalDate inclusiveEnd = LocalDate.parse(toValue.trim());
                    // Hiệu hai mốc chưa tính ngày bắt đầu. Cho phép chênh tối đa 365 ngày, tức 366 ngày tính cả hai đầu.
                    if (from.isAfter(inclusiveEnd) || inclusiveEnd.isAfter(today)
                            || java.time.temporal.ChronoUnit.DAYS.between(from, inclusiveEnd) >= 366)
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng ngày của biểu đồ không hợp lệ hoặc vượt quá 366 ngày.");
                    // Giữ ngày người dùng nhập trong nhãn revenueDate, còn truy vấn dùng ngày kế tiếp làm cận trên.
                    to = inclusiveEnd.plusDays(1);
                    selectedDate = from + "/" + inclusiveEnd;
                }
                default -> throw new DateTimeParseException("invalid period", selectedPeriod, 0);
            }
            // Kiểm tra ngày bắt đầu của biểu đồ cho các kiểu kỳ ngoài MONTH. Tháng của báo cáo chính
            // được kiểm tra riêng tại MonthlyPerformanceService.report.
            if (from.isAfter(today) && !"MONTH".equals(selectedPeriod))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không thể xem doanh thu ở thời điểm trong tương lai.");
            return new RevenueRange(selectedPeriod, selectedDate, from, to);
        } catch (java.time.DateTimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày hoặc phạm vi doanh thu không hợp lệ.");
        }
    }

    /**
     * Tạo kỳ tổng quan với hai đầu đều được tính. Nếu truyền ngày cụ thể thì dùng chính cặp ngày đó.
     * Loại kỳ còn quyết định cách tìm kỳ trước ở ReportRange.previous().
     */
    private ReportRange reportRange(String period, String fromValue, String toValue, LocalDate defaultMonth, LocalDate today) {
        String selectedPeriod = period == null ? "MONTH" : period.trim().toUpperCase(Locale.ROOT);
        boolean hasFrom = fromValue != null && !fromValue.isBlank();
        boolean hasTo = toValue != null && !toValue.isBlank();
        // Chấp nhận đủ hai mốc hoặc bỏ cả hai. Chỉ gửi một mốc sẽ khiến kỳ đối chiếu không rõ ràng.
        if (hasFrom != hasTo)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn đầy đủ ngày bắt đầu và ngày kết thúc.");
        try {
            LocalDate from = hasFrom ? LocalDate.parse(fromValue.trim()) : defaultMonth;
            LocalDate to;
            if (hasTo) {
                to = LocalDate.parse(toValue.trim());
            // Khi thiếu cả hai mốc, DAY lấy ngày đầu tháng. Các kiểu khác mặc định lấy tháng đã gửi,
            // dừng ở hôm nay nếu tháng đó đang diễn ra.
            } else if ("DAY".equals(selectedPeriod)) {
                to = from;
            } else {
                LocalDate monthEnd = defaultMonth.plusMonths(1).minusDays(1);
                to = !defaultMonth.isAfter(today) && monthEnd.isAfter(today) ? today : monthEnd;
            }
            // Kiểm tra loại kỳ, thứ tự và độ dài. DAY và RANGE phải kết thúc chậm nhất hôm nay.
            // Riêng DAY yêu cầu hai mốc trùng nhau để đối chiếu đúng một ngày trước đó.
            if (!List.of("DAY", "MONTH", "YEAR", "RANGE").contains(selectedPeriod)
                    || from.isAfter(to)
                    || java.time.temporal.ChronoUnit.DAYS.between(from, to) >= 366
                    || (List.of("DAY", "RANGE").contains(selectedPeriod) && to.isAfter(today))
                    || ("DAY".equals(selectedPeriod) && !from.equals(to)))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phạm vi báo cáo không hợp lệ hoặc vượt quá 366 ngày.");
            return new ReportRange(selectedPeriod, from, to);
        } catch (java.time.DateTimeException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày hoặc phạm vi báo cáo không hợp lệ.");
        }
    }

    // Dùng chung phép cộng cho biểu đồ, kỳ tổng quan và kỳ trước. Mảng rỗng cho ba số 0.
    // Tiền F&B đã nằm trong doanh thu hóa đơn nên chỉ theo dõi riêng, không cộng thêm vào revenue.
    private Map<String,Object> revenueSummary(List<Map<String,Object>> rows) {
        java.math.BigDecimal revenue = java.math.BigDecimal.ZERO;
        java.math.BigDecimal fnbRevenue = java.math.BigDecimal.ZERO;
        long billCount = 0;
        // Mỗi dòng chứa tổng của một ngày. Cộng billCount thay vì đếm số dòng vì một ngày có thể có nhiều hóa đơn.
        for (Map<String,Object> row : rows) {
            revenue = revenue.add(decimal(row.get("revenue")));
            fnbRevenue = fnbRevenue.add(decimal(row.get("fnbRevenue")));
            billCount += ((Number) row.getOrDefault("billCount", 0L)).longValue();
        }
        return Map.of("revenue", revenue, "fnbRevenue", fnbRevenue, "billCount", billCount);
    }

    // Chuẩn hóa giá trị JDBC hoặc chuỗi số về BigDecimal để cộng tiền mà không đi qua số thực dấu phẩy động.
    private static java.math.BigDecimal decimal(Object value) {
        if (value == null) return java.math.BigDecimal.ZERO;
        return value instanceof java.math.BigDecimal amount ? amount : new java.math.BigDecimal(value.toString());
    }

    // Hai kiểu khoảng cùng có trường to nhưng khác quy ước. RevenueRange dùng trực tiếp với SQL.
    private record RevenueRange(String period, String date, LocalDate from, LocalDate to) {}
    private record ReportRange(String period, LocalDate from, LocalDate to) {
        // ReportRange giữ ngày cuối để hiển thị và tính kỳ trước. Dùng toExclusive() khi chuyển sang điều kiện ngày < mốc cuối.
        LocalDate toExclusive() { return to.plusDays(1); }

        // Ngày, tháng và năm lùi theo lịch. Khoảng tùy chọn dùng prev để lấy đúng số ngày ngay trước ngày bắt đầu.
        ReportRange previous() {
            String comparison = switch (period) {
                case "DAY" -> "previous-day";
                case "MONTH" -> "previous-month";
                case "YEAR" -> "previous-year";
                default -> "prev";
            };
            var range = MonthlyPerformanceService.comparisonRange(from, to, comparison);
            return new ReportRange(period, range.from(), range.to());
        }
    }

    private List<Map<String, Object>> revenueMix(LocalDate start, UUID branchId) {
        return dashboardRepository.revenueMix(start, start.plusMonths(1), branchId);
    }

    @GetMapping("/api/v1/head-office/dashboard/revenue-mix")
    @Transactional(readOnly = true)
    public Map<String,Object> chainRevenueMix(@AuthenticationPrincipal Identity actor,
            @RequestParam String from, @RequestParam String to, @RequestParam(required = false) UUID branchId) {
        requireRole(actor, "HEAD_OFFICE_MANAGER");
        try {
            LocalDate start = LocalDate.parse(from), end = LocalDate.parse(to);
            if (start.isAfter(end) || end.isAfter(LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")))
                    || java.time.temporal.ChronoUnit.DAYS.between(start, end) >= 366)
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng ngày báo cáo không hợp lệ.");
            return Map.of("from", start.toString(), "to", end.toString(), "revenueMix", dashboardRepository.revenueMix(start, end.plusDays(1), branchId));
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày báo cáo không hợp lệ.");
        }
    }

    // Kiểm tra đúng vai trò của từng đường dẫn trước khi đọc báo cáo của cơ sở hoặc toàn chuỗi.
    private static void requireRole(Identity actor, String role) {
        if (actor == null || !role.equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền xem đối với dashboard.");
    }

    // Không cho phép mã cơ sở rỗng vì một số truy vấn dùng null để tổng hợp toàn chuỗi.
    // Kiểm tra lại phân công hiện tại để từ chối cả trường hợp quyền đã bị thu hồi sau khi đăng nhập.
    private void requireAssignedBranch(Identity actor) {
        if (actor.branchId() == null || !dashboardRepository.isBranchManagerOf(actor.id(), actor.branchId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền xem đối với cơ sở này.");
        }
    }

    // Yêu cầu đủ bốn chữ số năm và hai chữ số tháng. YearMonth kiểm tra tiếp tháng có thuộc 01–12 hay không.
    private static LocalDate month(String value) {
        try { if (!value.matches("\\d{4}-\\d{2}")) throw new DateTimeParseException("invalid", value, 0); return YearMonth.parse(value).atDay(1); }
        catch (DateTimeParseException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Tháng báo cáo không hợp lệ."); }
    }

}
