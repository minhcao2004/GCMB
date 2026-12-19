/**
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: UC-87..90, công thực tế, chốt công tháng và xem công cá nhân đúng phạm vi.
 */
package com.gcmb.backend.workforce.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.service.AuthValidation;
import com.gcmb.backend.finance.service.FinanceAccess;
import com.gcmb.backend.workforce.dto.AttendanceDtos.*;
import com.gcmb.backend.workforce.repository.AttendanceRepository;
import com.gcmb.backend.workforce.repository.ShiftRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AttendanceService {

    private final AttendanceRepository attendanceRepository;
    private final ShiftRepository shiftRepository;
    private final ShiftService shiftService;

    public AttendanceService(
        AttendanceRepository attendanceRepository,
        ShiftRepository shiftRepository,
        ShiftService shiftService
    ) {
        this.attendanceRepository = attendanceRepository;
        this.shiftRepository = shiftRepository;
        this.shiftService = shiftService;
    }

    @Transactional(readOnly = true)
    // [Xem chấm công] Lấy các phân ca và bản ghi công trong ngày của cơ sở.
    public Map<String, Object> daily(Identity actor, LocalDate date) {
        var branch = shiftService.scope(actor, false, true); // BR-59, BR-61 / MSG24: quản lý cơ sở.
        ZoneId zone = ZoneId.of((String) branch.get("timezone"));
        LocalDate day = date == null ? LocalDate.now(zone) : date;
        validateDate(day);
        var result = base(branch);
        result.put("date", day.toString());
        result.put("today", LocalDate.now(zone).toString());
        result.put(
            "period",
            periodView(attendanceRepository.period(actor.branchId(), day.withDayOfMonth(1), false))
        );
        result.put("rows", decorate(attendanceRepository.rows(actor.branchId(), day, day.plusDays(1))));
        result.put("issues", attendanceRepository.issues(actor.branchId(), day, day.plusDays(1)));
        result.put("templates", shiftRepository.templates());
        return result;
    }

    @Transactional(readOnly = true)
    // [Xem chấm công] Tổng hợp theo tháng để đối chiếu số phút và tình trạng chốt công.
    public Map<String, Object> monthly(Identity actor, String month) {
        var branch = shiftService.scope(actor, false, true);
        return summary(actor.branchId(), branch, month(month, branch));
    }

    // UC-90 / BR-60/61/177: chỉ đọc công của hồ sơ gắn với phiên; giữ lịch sử khi điều chuyển.
    @Transactional(readOnly = true)
    public Map<String, Object> personal(Identity actor, String value) {
        if (actor == null || !"RECEPTIONIST".equals(actor.role())) throw new AuthFailure(
            403,
            "form",
            "Bạn không có quyền xem đối với công cá nhân."
        ); // MSG24
        var branch = shiftService.scope(actor, false, false);
        UUID employee = shiftRepository.linkedEmployee(actor.id());
        if (employee == null) throw new AuthFailure(
            403,
            "form",
            "Bạn không có quyền xem đối với công cá nhân."
        );
        YearMonth month = month(value, branch);
        // [Xem công cá nhân] Đọc theo ID nhân viên, giữ các ca cũ kể cả sau khi chuyển cơ sở.
        var rows = decorate(attendanceRepository.personalRows(employee, month.atDay(1), month.plusMonths(1).atDay(1)));
        var result = base(branch);
        result.put("month", month.toString());
        result.put("rows", rows);
        result.put(
            "workedMinutes",
            rows.stream()
                .filter(row -> Boolean.TRUE.equals(row.get("valid")))
                .mapToLong(row -> number(row, "workedMinutes"))
                .sum()
        );
        result.put(
            "missing",
            rows.stream().filter(row -> row.get("attendanceId") == null).count()
        );
        result.put("assignmentCount", rows.size());
        result.put("readOnly", true);
        return result;
    }

    // [Ghi chấm công] Kiểm tra phân ca, thời điểm ghi, phiên bản và kỳ công trước khi lưu.
    public Map<String, Object> record(Identity actor, UUID assignment, RecordCommand input) {
        var branch = shiftService.scope(actor, true, true); // BR-177 / MSG43, khóa chung với lịch ca.
        var row = attendanceRepository.row(actor.branchId(), assignment);
        if (row == null) throw new AuthFailure(
            404,
            "form",
            "Không tìm thấy phân ca tại cơ sở đang quản lý."
        );
        LocalDate date = LocalDate.parse((String) row.get("workDate"));
        if ("CLOSED".equals(row.get("periodStatus"))) throw new AuthFailure(
            409, "form", closedAttendanceMessage(date)
        );
        // HuyDV / UC-87: cho tích đủ công ca từ giờ bắt đầu, kể cả ca đang diễn ra.
        Instant now = Instant.now();
        Instant scheduledStart = time(row, "startsAt");
        Instant scheduledEnd = time(row, "endsAt");
        if (scheduledStart.isAfter(now)) {
            throw bad("form", "Chưa đến giờ bắt đầu ca, chưa thể chấm công.");
        }
        var period = attendanceRepository.ensurePeriod(actor.branchId(), date.withDayOfMonth(1));
        requireOpen(period, date);
        if (
            input == null ||
            !Set.of("WORKED", "ABSENT").contains(Objects.toString(input.status(), ""))
        ) {
            throw bad("status", "Vui lòng bổ sung tình trạng chấm công."); // BR-111/204 / MSG02.
        }
        if (
            input.version() == null || input.version().longValue() != number(row, "version")
        ) throw stale();
        ZoneId zone = ZoneId.of((String) branch.get("timezone"));
        Instant in = null;
        Instant out = null;
        int minutes = 0;
        // BR-194, BR-204: vắng mặt giữ 0 phút; đi làm ghi đủ giờ của ca.
        if ("WORKED".equals(input.status())) {
            in = scheduledStart;
            out = scheduledEnd;
            if (!out.isAfter(in)) {
                throw bad("actualOut", "Giờ ra thực tế phải sau Giờ vào thực tế."); // MSG07.
            }
            long duration = Duration.between(in, out).toMinutes();
            if (duration > Integer.MAX_VALUE) throw bad(
                "actualOut",
                "Khoảng thời gian chấm công quá lớn."
            );
            minutes = (int) duration;
        }
        if (date.isAfter(LocalDate.now(zone))) throw bad(
            "form",
            "Chưa thể chấm công cho ngày làm việc trong tương lai."
        );
        String note = input.note() == null ? "" : input.note().trim();
        if (input.latePenalty() != null) {
            if (!"WORKED".equals(input.status())) {
                throw bad("latePenalty", "Không thể ghi đi muộn cho nhân viên vắng mặt.");
            }
            FinanceAccess.money(input.latePenalty(), "Tiền phạt đi muộn", false);
        }
        if (note.length() > 2000) throw bad("note", "Ghi chú chỉ được chứa tối đa 2000 ký tự."); // MSG03
        var selected =
            input.resolvedIssueIds() == null
                ? Set.<UUID>of()
                : new HashSet<>(input.resolvedIssueIds());
        var openIssues = attendanceRepository
            .issues(actor.branchId(), date, date.plusDays(1))
            .stream()
            .filter(i -> assignment.equals(i.get("assignmentId")) && "OPEN".equals(i.get("status")))
            .map(i -> (UUID) i.get("id"))
            .collect(java.util.stream.Collectors.toSet());
        if (!openIssues.containsAll(selected)) throw stale();
        String resolution = selected.isEmpty()
            ? ""
            : AuthValidation.required(
                  input.resolution(),
                  "resolution",
                  "kết quả xử lý phản ánh",
                  2000,
                  true
              );
        // [Ghi chấm công] Ghi theo assignmentId. Đi làm lấy số phút theo ca, vắng mặt giữ 0 phút.
        UUID id = attendanceRepository.save(
            assignment,
            (UUID) period.get("id"),
            input.status(),
            in,
            out,
            minutes,
            note,
            input.latePenalty(),
            actor.id()
        );
        for (UUID issue : selected) {
            if (!attendanceRepository.resolve(issue, id, actor.id(), resolution)) throw stale();
        }
        attendanceRepository.changed((UUID) period.get("id"));
        var after = new LinkedHashMap<String, Object>();
        after.put("assignmentId", assignment);
        after.put("status", input.status());
        after.put("actualIn", in == null ? null : in.toString());
        after.put("actualOut", out == null ? null : out.toString());
        after.put("workedMinutes", minutes);
        after.put("note", note);
        after.put("latePenalty", input.latePenalty());
        after.put("resolvedIssueIds", selected);
        after.put("resolution", resolution);
        attendanceRepository.audit(actor.id(), actor.branchId(), id, "RECORD_DAILY_ATTENDANCE", row, after);
        // [Ghi chấm công] Tải bảng công mới của ngày để controller trả cho FE sau khi lưu.
        return daily(actor, date);
    }

    // HuyDV / UC-89, BR-62/63/64: full-month closing for an explicit employee selection.
    @SuppressWarnings("unchecked")
    // [Chốt công tháng] Kiểm tra phiên bản và điều kiện chốt trước khi khóa số liệu công.
    public Map<String, Object> close(Identity actor, String value, CloseCommand input) {
        var branch = shiftService.scope(actor, true, true);
        YearMonth month = month(value, branch);
        var existing = attendanceRepository.period(actor.branchId(), month.atDay(1), true);
        requireOpen(existing, month.atDay(1));
        var current = summary(actor.branchId(), branch, month);
        if (input == null || !input.confirmedCorrect()) throw bad(
            "confirmedCorrect", "Vui lòng xác nhận đã kiểm tra công của các nhân viên được chọn."
        );
        if (!Objects.equals(current.get("revision"), input.revision())) throw stale();
        var employees = (Collection<Map<String, Object>>) current.get("employees");
        List<UUID> selected = input.employeeIds();
        if (selected == null && Boolean.TRUE.equals(current.get("monthEnded"))) {
            selected = employees.stream()
                .filter(e -> !Boolean.TRUE.equals(e.get("closed")))
                .map(e -> (UUID) e.get("employeeId"))
                .toList();
        }
        if (selected == null) throw bad(
            "employeeIds", "Vui lòng chọn ít nhất một nhân viên để chốt công."
        );
        if (selected.isEmpty() && !Boolean.TRUE.equals(current.get("canClosePeriod"))) {
            throw new AuthFailure(409, "form", (String) current.get("periodCloseBlockReason"));
        }
        // Chốt công theo danh sách nhân viên đã chọn. Điều kiện đóng cả kỳ được kiểm tra riêng từ tổng hợp tháng.
        var ids = new LinkedHashSet<>(selected);
        if (ids.size() != selected.size() || ids.contains(null)) throw bad(
            "employeeIds", "Danh sách nhân viên không hợp lệ."
        );
        for (UUID id : ids) {
            var employee = employees.stream()
                .filter(e -> id.equals(e.get("employeeId")))
                .findFirst()
                .orElseThrow(() -> bad("employeeIds", "Nhân viên không có công trong tháng tại cơ sở này."));
            if (!Boolean.TRUE.equals(employee.get("canClose"))) throw new AuthFailure(
                409, "form", employee.get("fullName") + ": " + employee.get("closeBlockReason")
            );
        }
        var period = attendanceRepository.ensurePeriod(actor.branchId(), month.atDay(1));
        var rows = (List<Map<String, Object>>) current.get("rows");
        LocalDate today = LocalDate.now(ZoneId.of((String) branch.get("timezone")));
        for (UUID employee : ids) {
            // BR-235: khi chốt công sớm, hủy ca tương lai chưa có chấm công của nhân viên.
            for (var row : rows) {
                if (employee.equals(row.get("employeeId")) &&
                    LocalDate.parse(row.get("workDate").toString()).isAfter(today) &&
                    row.get("attendanceId") == null) {
                    shiftRepository.cancel((UUID) row.get("assignmentId"), "Hủy do nhân viên đã chốt công sớm trong tháng.");
                    shiftRepository.audit(actor.id(), actor.branchId(), (UUID) row.get("shiftId"),
                        "CANCEL_SHIFT_AFTER_ATTENDANCE_CLOSING", Map.of(
                            "assignmentId", row.get("assignmentId"), "employeeId", employee));
                }
            }
            // [Chốt công tháng] Lưu ảnh chụp dữ liệu công của từng người để dùng khi tính lương.
            attendanceRepository.closeEmployee((UUID) period.get("id"), employee, actor.id(),
                rows.stream().filter(r -> employee.equals(r.get("employeeId")) &&
                    (!LocalDate.parse(r.get("workDate").toString()).isAfter(today) || r.get("attendanceId") != null)).toList());
        }
        attendanceRepository.changed((UUID) period.get("id"));
        if (Boolean.TRUE.equals(current.get("monthEnded")) && number(current, "missing") == 0
            && number(current, "invalid") == 0 && number(current, "openIssues") == 0 && employees.stream().allMatch(e ->
            Boolean.TRUE.equals(e.get("closed")) || ids.contains(e.get("employeeId")))) {
            // [Chốt công tháng] Chỉ khóa kỳ chung khi dữ liệu cả cơ sở đủ điều kiện.
            attendanceRepository.close((UUID) period.get("id"), actor.id());
        }
        attendanceRepository.audit(actor.id(), actor.branchId(), (UUID) period.get("id"),
            ids.isEmpty() ? "CLOSE_MONTHLY_ATTENDANCE" : "CLOSE_EMPLOYEE_MONTHLY_ATTENDANCE", existing,
            Map.of("month", month.toString(), "employeeIds", ids, "confirmedCorrect", true));
        return summary(actor.branchId(), branch, month);
    }

    private Map<String, Object> summary(
        UUID branchId,
        Map<String, Object> branch,
        YearMonth month
    ) {
        var period = attendanceRepository.period(branchId, month.atDay(1), false);
        var raw = attendanceRepository.rows(branchId, month.atDay(1), month.plusMonths(1).atDay(1));
        var rows = decorate(raw);
        var issues = attendanceRepository.issues(branchId, month.atDay(1), month.plusMonths(1).atDay(1));
        LocalDate today = LocalDate.now(ZoneId.of((String) branch.get("timezone")));
        long missing = rows
            .stream()
            .filter(r -> r.get("attendanceId") == null &&
                !LocalDate.parse(r.get("workDate").toString()).isAfter(today))
            .count();
        long invalid = rows
            .stream()
            .filter(r -> r.get("attendanceId") != null && !Boolean.TRUE.equals(r.get("valid")))
            .count();
        long unresolved = issues
            .stream()
            .filter(i -> "OPEN".equals(i.get("status")))
            .count();
        long minutes = rows
            .stream()
            .filter(r -> Boolean.TRUE.equals(r.get("valid")))
            .mapToLong(r -> number(r, "workedMinutes"))
            .sum();
        var employees = new LinkedHashMap<UUID, Map<String, Object>>();
        for (var row : rows) {
            UUID id = (UUID) row.get("employeeId");
            var employee = employees.computeIfAbsent(id, key -> {
                var item = new LinkedHashMap<String, Object>();
                item.put("employeeId", id);
                item.put("code", row.get("code"));
                item.put("fullName", row.get("fullName"));
                for (String field : List.of(
                    "shiftCount",
                    "workedMinutes",
                    "absences",
                    "missing",
                    "invalid",
                    "openIssues",
                    "exceptions"
                ))
                    item.put(field, 0L);
                return item;
            });
            increment(employee, "shiftCount", 1);
            increment(employee, "openIssues", number(row, "openIssues"));
            if (row.get("attendanceId") == null) {
                if (!LocalDate.parse(row.get("workDate").toString()).isAfter(today)) increment(employee, "missing", 1);
            }
            else if (!Boolean.TRUE.equals(row.get("valid"))) increment(employee, "invalid", 1);
            else {
                increment(employee, "workedMinutes", number(row, "workedMinutes"));
                if ("ABSENT".equals(row.get("status"))) increment(employee, "absences", 1);
                if (!((List<?>) row.get("exceptions")).isEmpty()) increment(
                    employee,
                    "exceptions",
                    1
                );
            }
        }
        var closures = attendanceRepository.employeeClosures(branchId, month.atDay(1));
        Instant now = Instant.now();
        for (var employee : employees.values()) {
            var closure = closures.stream()
                .filter(c -> employee.get("employeeId").equals(c.get("employeeId")))
                .findFirst().orElse(null);
            boolean closed = (period != null && "CLOSED".equals(period.get("status"))) || closure != null;
            var due = rows.stream().filter(r -> employee.get("employeeId").equals(r.get("employeeId")) &&
                !LocalDate.parse(r.get("workDate").toString()).isAfter(today)).toList();
            long unfinished = due.stream()
                .filter(r -> time(r, "endsAt").isAfter(now))
                .count();
            String reason = "";
            if (closed) reason = "Công tháng đã được chốt.";
            else if (unfinished > 0) {
                reason = "Nhân viên cần làm hết các ca được phân công trong hôm nay trước khi chốt công.";
            } else if (due.isEmpty()) reason = "Chưa có ca đã hoàn thành để chốt công.";
            else if (due.stream().anyMatch(r -> r.get("attendanceId") == null)) reason = "Còn ca chưa chấm công.";
            else if (number(employee, "invalid") > 0) reason = "Còn bản ghi công chưa đúng.";
            else if (number(employee, "openIssues") > 0) reason = "Còn phản ánh chưa xử lý.";
            else if (!"ACTIVE".equals(branch.get("status"))) reason = "Cơ sở đang tạm ngừng.";
            employee.put("closed", closed);
            employee.put("canClose", reason.isEmpty());
            employee.put("closeBlockReason", reason);
            employee.put("unfinished", unfinished);
            if (closure != null) {
                employee.put("closedBy", closure.get("closedBy"));
                employee.put("closedAt", closure.get("closedAt"));
            }
        }
        var result = base(branch);
        result.put("month", month.toString());
        result.put("period", periodView(period));
        result.put("employees", employees.values());
        result.put("rows", rows);
        result.put("issues", issues);
        result.put("workedMinutes", minutes);
        result.put("assignmentCount", rows.size());
        result.put("missing", missing);
        result.put("invalid", invalid);
        result.put("openIssues", unresolved);
        boolean ended =
            month
                .plusMonths(1)
                .atDay(1)
                .atStartOfDay(ZoneId.of((String) branch.get("timezone")))
                .toInstant()
                .isBefore(Instant.now()) &&
            rows.stream().noneMatch(r -> time(r, "endsAt").isAfter(Instant.now()));
        result.put("monthEnded", ended);
        var pendingEmployees = employees.values().stream()
            .filter(employee -> !Boolean.TRUE.equals(employee.get("closed")))
            .map(employee -> {
                String reason = (String) employee.get("closeBlockReason");
                return employee.get("code") + " · " + employee.get("fullName")
                    + " (" + (reason.isEmpty() ? "Chưa chốt công tháng." : reason) + ")";
            }).toList();
        String periodCloseBlockReason = "";
        if (period != null && "CLOSED".equals(period.get("status"))) {
            periodCloseBlockReason = "Kỳ công tháng đã được chốt.";
        } else if (!ended) {
            periodCloseBlockReason = "Chỉ chốt kỳ công cơ sở sau khi tháng và tất cả ca trong tháng đã kết thúc.";
        } else if (!"ACTIVE".equals(branch.get("status"))) {
            periodCloseBlockReason = "Cơ sở đang tạm ngừng.";
        } else if (!pendingEmployees.isEmpty()) {
            periodCloseBlockReason = "Chưa thể chốt kỳ công tháng " + label(month)
                + ". Cần xử lý " + String.join(", ", pendingEmployees);
        } else if (missing > 0 || invalid > 0 || unresolved > 0) {
            periodCloseBlockReason = "Còn " + missing + " ca chưa chấm công, " + invalid
                + " bản ghi công chưa đúng và " + unresolved + " phản ánh chưa xử lý.";
        }
        result.put("canClosePeriod", periodCloseBlockReason.isEmpty());
        result.put("periodCloseBlockReason", periodCloseBlockReason);
        result.put("canClose",employees.values().stream().anyMatch(e->Boolean.TRUE.equals(e.get("canClose"))));
        result.put("closedCount",employees.values().stream().filter(e->Boolean.TRUE.equals(e.get("closed"))).count());
        result.put("revision",digest(raw.toString()+issues+Objects.toString(period,"")+closures));
        return result;
    }

    private List<Map<String, Object>> decorate(List<Map<String, Object>> rows) {
        for (var row : rows) {
            boolean valid = valid(row);
            row.put("valid", valid);
            var exceptions = new ArrayList<String>();
            if (valid && "WORKED".equals(row.get("status"))) {
                long late = Duration.between(
                    time(row, "startsAt"),
                    time(row, "actualIn")
                ).toMinutes();
                long early = Duration.between(
                    time(row, "actualOut"),
                    time(row, "endsAt")
                ).toMinutes();
                long overtime = Duration.between(
                    time(row, "endsAt"),
                    time(row, "actualOut")
                ).toMinutes();
                if (late > 0) exceptions.add("Đi muộn " + late + " phút");
                else if (row.get("latePenalty") != null) exceptions.add("Đi muộn");
                if (early > 0) exceptions.add("Về sớm " + early + " phút");
                if (overtime > 0) exceptions.add("Làm thêm " + overtime + " phút");
            }
            row.put("exceptions", exceptions);
        }
        return rows;
    }

    private boolean valid(Map<String, Object> row) {
        if (row.get("attendanceId") == null) return false;
        if ("ABSENT".equals(row.get("status"))) {
            return (
                row.get("actualIn") == null &&
                row.get("actualOut") == null &&
                number(row, "workedMinutes") == 0
            );
        }
        if (
            !"WORKED".equals(row.get("status")) ||
            row.get("actualIn") == null ||
            row.get("actualOut") == null
        ) return false;
        long seconds = Duration.between(time(row, "actualIn"), time(row, "actualOut")).getSeconds();
        Instant now = Instant.now();
        boolean markedScheduledShift =
            !time(row, "startsAt").isAfter(now) &&
            time(row, "actualIn").equals(time(row, "startsAt")) &&
            time(row, "actualOut").equals(time(row, "endsAt"));
        return (
            seconds > 0 &&
            seconds % 60 == 0 &&
            number(row, "breakMinutes") == 0 &&
            seconds / 60 == number(row, "workedMinutes") &&
            (!time(row, "actualOut").isAfter(now) || markedScheduledShift)
        );
    }

    private Map<String, Object> base(Map<String, Object> branch) {
        var result = new LinkedHashMap<String, Object>();
        result.put("branchName", branch.get("name"));
        result.put("timezone", branch.get("timezone"));
        result.put("readOnly", !"ACTIVE".equals(branch.get("status")));
        return result;
    }

    private Map<String, Object> periodView(Map<String, Object> period) {
        return period == null ? Map.of("status", "OPEN", "version", 0) : period;
    }

    private YearMonth month(String value, Map<String, Object> branch) {
        try {
            var month =
                value == null
                    ? YearMonth.now(ZoneId.of((String) branch.get("timezone")))
                    : YearMonth.parse(value);
            validateDate(month.atDay(1));
            return month;
        } catch (DateTimeException e) {
            throw bad("month", "Tháng phải có định dạng YYYY-MM.");
        }
    }

    private void validateDate(LocalDate date) {
        if (date.getYear() < 1 || date.getYear() > 9998) throw bad("date", "Ngày không hợp lệ.");
    }

    private static String closedAttendanceMessage(LocalDate date) {
        return "Công tháng " + label(YearMonth.from(date)) + " đã được chốt nên không thể sửa trực tiếp bản ghi chấm công này.";
    }

    private void requireOpen(Map<String, Object> period, LocalDate date) {
        if (period != null && !"OPEN".equals(period.get("status"))) {
            throw new AuthFailure(
                409,
                "form",
                closedAttendanceMessage(date)
            ); // BR-63 / MSG86.
        }
    }

    private static void increment(Map<String, Object> row, String key, long value) {
        row.put(key, number(row, key) + value);
    }

    private static long number(Map<String, Object> row, String key) {
        return ((Number) row.get(key)).longValue();
    }

    private static Instant time(Map<String, Object> row, String key) {
        return ((Timestamp) row.get(key)).toInstant();
    }

    private static String label(YearMonth month) {
        return "%02d/%04d".formatted(month.getMonthValue(), month.getYear());
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))
            );
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static AuthFailure bad(String field, String message) {
        return new AuthFailure(400, field, message);
    }

    private static AuthFailure stale() {
        return new AuthFailure(
            409,
            "form",
            "Bảng công đã thay đổi. Vui lòng tải lại và kiểm tra trước khi xác nhận."
        );
    }
}
