/**
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: UC-83–86, công bố ca tuần, tự đăng ký và quản lý thay người trong cùng ca.
 */
package com.gcmb.backend.workforce.service;

import com.gcmb.backend.accounts.repository.AccountRepository;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.service.AuthValidation;
import com.gcmb.backend.workforce.dto.ShiftDtos.*;
import com.gcmb.backend.workforce.repository.ShiftRepository;
import java.sql.Timestamp;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ShiftService {

    private final ShiftRepository shiftRepository;
    private final AccountRepository accountRepository;

    public ShiftService(ShiftRepository shiftRepository, AccountRepository accountRepository) {
        this.shiftRepository = shiftRepository;
        this.accountRepository = accountRepository;
    }

    Map<String, Object> scope(Identity actor, boolean write, boolean manager) {
        if (
            actor == null ||
            actor.branchId() == null ||
            !Set.of("BRANCH_MANAGER", "RECEPTIONIST").contains(actor.role()) ||
            (manager && !"BRANCH_MANAGER".equals(actor.role()))
        ) throw denied();
        if (write) shiftRepository.serialize(); // cùng thứ tự khóa với thay cơ sở / ngừng nhân viên.
        if (!shiftRepository.actor(actor.id(), actor.role(), actor.branchId())) throw denied();
        if (
            "BRANCH_MANAGER".equals(actor.role()) &&
            !accountRepository.manages(actor.id(), actor.branchId(), false)
        ) throw denied();
        var branch = shiftRepository.branch(actor.branchId(), write);
        if (branch == null) throw denied();
        // BR-177 / MSG43: vẫn cho xem, chặn mọi thay đổi tại cơ sở tạm ngừng.
        if (write && !"ACTIVE".equals(branch.get("status"))) throw new AuthFailure(
            403,
            "form",
            "Cơ sở " +
                branch.get("name") +
                " đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."
        );
        return branch;
    }

    private LocalDate currentWeek(Map<String, Object> branch) {
        return LocalDate.now(ZoneId.of((String) branch.get("timezone"))).with(
            TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
        );
    }

    private LocalDate week(LocalDate date, Map<String, Object> branch) {
        if (date == null) return currentWeek(branch);
        if (
            date.getYear() < 1 || date.getYear() > 9998 || date.getDayOfWeek() != DayOfWeek.MONDAY
        ) throw bad("week", "Vui lòng chọn tuần bắt đầu từ thứ Hai.");
        return date;
    }

    // [Xem lịch ca] Tải lịch theo tuần. Khi xem tuần kế tiếp, tạo các ca còn thiếu nếu cơ sở đủ điều kiện.
    public Map<String, Object> weekly(Identity actor, LocalDate date) {
        var branch = scope(actor, false, false);
        LocalDate target = week(date, branch);
        if ("ACTIVE".equals(branch.get("status")) && target.equals(currentWeek(branch).plusWeeks(1))) {
            branch = scope(actor, true, false);
            ensureNextWeek(actor, target, branch);
        }
        return weekly(actor, target, branch);
    }

    // [Mở ca đăng ký] Tạo các ca chưa có, dùng sức chứa mặc định. Các ca đã tạo giữ thiết lập đã lưu.
    private void ensureNextWeek(Identity actor, LocalDate week, Map<String, Object> branch) {
        ZoneId zone = ZoneId.of((String) branch.get("timezone"));
        for (var template : shiftRepository.templates()) {
            UUID templateId = (UUID) template.get("id");
            int start = ((Number) template.get("startMinute")).intValue();
            int end = ((Number) template.get("endMinute")).intValue();
            for (int offset = 0; offset < 7; offset++) {
                LocalDate day = week.plusDays(offset);
                if (shiftRepository.slot(actor.branchId(), templateId, day) != null || shiftRepository.closedPeriod(actor.branchId(), day)) continue;
                ZonedDateTime midnight = day.atStartOfDay(zone);
                shiftRepository.publish(actor.branchId(), templateId, day, midnight.plusMinutes(start).toInstant(),
                    midnight.plusMinutes(end).toInstant(), 3, "OPEN", actor.id(), null);
            }
        }
    }

    private static boolean isEditableWeek(LocalDate week, LocalDate current) {
        return week.equals(current) || week.equals(current.plusWeeks(1));
    }

    private boolean registrationOpen(LocalDate week, Map<String, Object> branch) {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of((String) branch.get("timezone")));
        LocalDate monday = now.toLocalDate().with(DayOfWeek.MONDAY);
        return week.equals(monday.plusWeeks(1)) &&
            now.isBefore(monday.plusDays(6).atTime(22, 0).atZone(now.getZone()));
    }

    private Map<String, Object> weekly(Identity actor, LocalDate week, Map<String, Object> branch) {
        boolean manager = "BRANCH_MANAGER".equals(actor.role());
        LocalDate current = currentWeek(branch);
        UUID employee = manager ? null : shiftRepository.linkedEmployee(actor.id());
        if (!manager && employee == null) throw denied();
        // BR-60: lễ tân chỉ nhận phân công của mình; các ô đăng ký chỉ lộ số chỗ, không lộ tên đồng nghiệp.
        var result = new LinkedHashMap<String, Object>();
        result.put("week", week.toString());
        result.put("currentWeek", current.toString());
        result.put("nextWeek", current.plusWeeks(1).toString());
        result.put("registrationOpen", registrationOpen(week, branch));
        result.put("branchName", branch.get("name"));
        var templates = shiftRepository.templates();
        var shifts = shiftRepository.shifts(actor.branchId(), week);
        result.put("templates", templates);
        result.put("shifts", shifts);
        // UC-85 mở rộng theo yêu cầu: quản lý chỉnh tuần hiện tại và tuần tới; dùng giờ server.
        var editable = new LinkedHashMap<String, String>();
        if (
            manager &&
            "ACTIVE".equals(branch.get("status")) &&
            isEditableWeek(week, current)
        ) {
            var closed = shiftRepository.closedMonths(actor.branchId(), week);
            var zone = ZoneId.of((String) branch.get("timezone"));
            Instant now = Instant.now();
            for (int day = 0; day < 7; day++) {
                LocalDate date = week.plusDays(day);
                for (var template : templates) {
                    Instant end = date
                        .atStartOfDay(zone)
                        .plusMinutes(((Number) template.get("endMinute")).intValue())
                        .toInstant();
                    boolean attended = shifts
                        .stream()
                        .anyMatch(
                            s ->
                                date.toString().equals(s.get("date")) &&
                                template.get("id").equals(s.get("templateId")) &&
                                Boolean.TRUE.equals(s.get("hasAttendance"))
                        );
                    if (end.isAfter(now) && !closed.contains(date.withDayOfMonth(1)) && !attended) {
                        editable.put(date + "/" + template.get("id"), end.toString());
                    }
                }
            }
        }
        if (!manager) shifts.forEach(shift -> shift.remove("hasAttendance")); // BR-60: chỉ quản lý cần trạng thái khóa công của cả ca.
        result.put("editableSlots", List.copyOf(editable.keySet()));
        result.put("editableSlotEndsAt", editable);
        result.put("assignments", shiftRepository.assignments(actor.branchId(), week, employee));
        if(manager) result.put("employeeClosings",shiftRepository.employeeClosings(actor.branchId(),week));
        result.put("history", manager ? shiftRepository.history(actor.branchId(), week) : List.of());
        result.put("employees", manager ? shiftRepository.employees(actor.branchId()) : List.of());
        result.put("readOnly", !"ACTIVE".equals(branch.get("status")));
        return result;
    }

    // [Mở ca đăng ký] Kiểm tra quyền, phiên bản, trạng thái và sức chứa từng ca trước khi lưu.
    public Map<String, Object> publish(Identity actor, Availability input) {
        var branch = scope(actor, true, true);
        LocalDate current = currentWeek(branch);
        if (
            input == null ||
            input.slots() == null ||
            input.slots().isEmpty() ||
            input.slots().size() > 28
        ) throw bad("slots", "Vui lòng bổ sung các ca cần công bố.");
        var first = input.slots().get(0);
        if (first == null || first.date() == null) throw bad(
            "slots",
            "Vui lòng bổ sung ngày và ca làm việc hợp lệ."
        );
        LocalDate targetWeek = first.date().with(DayOfWeek.MONDAY);
        if (!isEditableWeek(targetWeek, current)) {
            throw bad("slots", "Chỉ chỉnh ca trong tuần hiện tại hoặc tuần tới.");
        }
        Map<UUID, Map<String, Object>> templates = new HashMap<>();
        for (var t : shiftRepository.templates()) templates.put((UUID) t.get("id"), t);
        var seen = new HashSet<String>();
        for (var slot : input.slots()) {
            // UC-85 / BR-53: mỗi ca phải thuộc đúng tuần cần lưu và một trong bốn khung giờ cố định.
            if (
                slot == null ||
                slot.date() == null ||
                slot.templateId() == null ||
                !templates.containsKey(slot.templateId())
            ) throw bad("slots", "Vui lòng bổ sung ngày và ca làm việc hợp lệ.");
            if (
                slot.date().isBefore(targetWeek) || !slot.date().isBefore(targetWeek.plusWeeks(1))
            ) throw bad("slots", "Các ca trong một lần lưu phải thuộc cùng một tuần.");
            if (!seen.add(slot.date() + "/" + slot.templateId())) throw bad(
                "slots",
                "Một ngày/ca không được xuất hiện hai lần."
            );
            // Mở hoặc đóng đăng ký tìm ca theo cơ sở, ngày và khung giờ. Kết quả này quyết định tạo mới hay cập nhật.
            var old = shiftRepository.slot(actor.branchId(), slot.templateId(), slot.date());
            if (old == null && !slot.open()) continue;
            if (slot.capacity() == null || slot.capacity() <= 0) throw bad("capacity", "Số chỗ phải là số nguyên lớn hơn 0.");
            if (
                old == null
                    ? slot.version() != null
                    : slot.version() == null ||
                          slot.version().longValue() != ((Number) old.get("version")).longValue()
            ) throw stale();
            long registered = old == null ? 0 : shiftRepository.registered((UUID) old.get("id"));
            // BR-192 / MSG85: kiểm tra lại dưới khóa, không giảm dưới số người đã có.
            if (slot.capacity() < registered) throw new AuthFailure(
                409,
                "capacity",
                "Ca này đã có " +
                    registered +
                    " người đăng ký. Số chỗ không được nhỏ hơn " +
                    registered +
                    "."
            );
            if (shiftRepository.closedPeriod(actor.branchId(), slot.date())) throw locked();
            var t = templates.get(slot.templateId());
            int start = ((Number) t.get("startMinute")).intValue(),
                end = ((Number) t.get("endMinute")).intValue();
            if (
                !Set.of("0/420", "420/720", "720/1080", "1080/1440").contains(start + "/" + end)
            ) throw bad("slots", "Ca làm việc không đúng bốn khung giờ cố định.");
            var zone = ZoneId.of((String) branch.get("timezone"));
            Instant from = slot.date().atStartOfDay(zone).plusMinutes(start).toInstant(),
                to = slot.date().atStartOfDay(zone).plusMinutes(end).toInstant();
            if (!to.isAfter(Instant.now())) throw bad(
                "slots",
                "Ca đã kết thúc, không thể mở hoặc chỉnh ca."
            );
            if (old != null && shiftRepository.hasAttendance((UUID) old.get("id"))) throw locked();
            String status = slot.open() ? "OPEN" : "CLOSED";
            if (
                old != null &&
                slot.capacity().intValue() == ((Number) old.get("capacity")).intValue() &&
                status.equals(old.get("status"))
            ) continue;
            // [Mở ca đăng ký] Lưu ca rồi giữ ID trả về để ghi lịch sử.
            UUID id = shiftRepository.publish(
                actor.branchId(),
                slot.templateId(),
                slot.date(),
                from,
                to,
                slot.capacity(),
                status,
                actor.id(),
                old
            );
            shiftRepository.audit(
                actor.id(),
                actor.branchId(),
                id,
                "SET_WEEKLY_SHIFT_AVAILABILITY",
                Map.of(
                    "date",
                    slot.date().toString(),
                    "capacity",
                    slot.capacity(),
                    "status",
                    status,
                    "previousCapacity",
                    old == null ? 0 : old.get("capacity"),
                    "previousStatus",
                    old == null ? "UNPUBLISHED" : old.get("status")
                )
            );
        }
        return weekly(actor, targetWeek, branch);
    }

    // [Đăng ký ca] Kiểm tra đúng tuần, thời hạn, cơ sở và sức chứa trước khi thêm phân công.
    public Map<String, Object> register(Identity actor, UUID shift) {
        if (actor == null || !"RECEPTIONIST".equals(actor.role())) throw denied();
        var branch = scope(actor, true, false);
        var row = shiftRepository.shift(shift, actor.branchId());
        // UC-83, BR-54, BR-57 (Business Rules.docx), BR-55 / MSG84.
        if (row == null || !"OPEN".equals(row.get("status"))) throw registration();
        LocalDate date = ((java.sql.Date) row.get("work_date")).toLocalDate();
        if (!registrationOpen(date.with(DayOfWeek.MONDAY), branch)) {
            throw bad("form", "Chỉ đăng ký ca tuần tới trước 22:00 Chủ nhật.");
        }
        // Đăng ký ca lấy hồ sơ nhân viên từ tài khoản trong phiên để xác định đúng người được phân công.
        UUID employee = shiftRepository.linkedEmployee(actor.id());
        Instant start = time(row, "starts_at"),
            end = time(row, "ends_at");
        if (
            employee == null ||
            !shiftRepository.belongs(employee, actor.branchId(), start, end) ||
            !start.isAfter(Instant.now())
        ) throw registration();
        if (shiftRepository.already(employee, shift)) return weekly(
            actor,
            date.with(DayOfWeek.MONDAY),
            branch
        );
        if (shiftRepository.closedPeriod(actor.branchId(), date)) throw locked();
        if (shiftRepository.employeeClosed(actor.branchId(),employee,date)) throw locked();
        long registered = shiftRepository.registered(shift);
        // BR-56 / MSG19: khóa ca trước khi kiểm tra chỗ; đăng ký đủ điều kiện tự xác nhận, không duyệt tay.
        if (registered >= ((Number) row.get("capacity")).longValue()) throw new AuthFailure(
            409,
            "form",
            "Ca " +
                label(start, branch) +
                " ngày " +
                date +
                " đã đủ người đăng ký. Vui lòng chọn ca khác."
        );
        if (shiftRepository.overlap(employee, shift, start, end)) throw bad(
            "form",
            "Nhân viên đã có ca trùng thời gian."
        );
        requireDailyLimit(employee, shift);
        // [Đăng ký ca] Tạo phân công đã xác nhận, dùng ID phân công cho nhật ký và chấm công.
        UUID assignment = shiftRepository.assign(shift, employee, actor.id(), "SELF", null);
        shiftRepository.audit(
            actor.id(),
            actor.branchId(),
            shift,
            "REGISTER_FOR_SHIFT",
            Map.of("assignmentId", assignment, "employeeId", employee)
        );
        // Đọc lại lịch tuần để FE nhận số chỗ và phân công mới trong response đăng ký.
        return weekly(actor, date.with(DayOfWeek.MONDAY), branch);
    }

    // [Cập nhật lịch ca] Phân công thêm người vào ca còn chỗ sau khi kiểm tra trùng lịch.
    public Map<String, Object> assignEmpty(Identity actor, UUID shift, UUID employee) {
        var branch = scope(actor, true, true);
        var row = shiftRepository.shift(shift, actor.branchId());
        if (row == null || "CANCELLED".equals(row.get("status"))) throw stale();
        LocalDate date = ((java.sql.Date) row.get("work_date")).toLocalDate();
        Instant start = time(row, "starts_at");
        Instant end = time(row, "ends_at");
        Instant now = Instant.now();
        if (!end.isAfter(now) || shiftRepository.closedPeriod(actor.branchId(), date)) {
            throw locked();
        }
        // [Cập nhật lịch ca] So số người đã xác nhận với sức chứa lưu trên ca để biết còn chỗ hay không.
        if (shiftRepository.registered(shift) >= ((Number)row.get("capacity")).longValue())
            throw bad("form","Ca đã đủ người. Không thể phân công thêm.");
        if (employee == null || !shiftRepository.belongs(employee, actor.branchId(), start.isAfter(now) ? start : now, end)) {
            throw bad("employeeId", "Vui lòng chọn lễ tân đang hoạt động tại cơ sở của ca.");
        }
        if (shiftRepository.employeeClosed(actor.branchId(),employee,date)) throw locked();
        if (shiftRepository.already(employee,shift)) throw bad("employeeId","Nhân viên đã được phân công trong ca này.");
        if (shiftRepository.overlap(employee, shift, start, end)) {
            throw bad("employeeId", "Nhân viên đã có ca trùng thời gian.");
        }
        requireDailyLimit(employee, shift);
        UUID assignment = shiftRepository.assign(shift, employee, actor.id(), "MANAGER", "Bổ sung nhân viên cho ca còn chỗ");
        shiftRepository.audit(actor.id(), actor.branchId(), shift, "ASSIGN_EMPTY_SHIFT",
            Map.of("assignmentId", assignment, "employeeId", employee));
        return weekly(actor, date.with(DayOfWeek.MONDAY), branch);
    }

    // [Cập nhật lịch ca] Đọc phân công cũ và xác minh người thay, phiên bản ca và tình trạng chấm công.
    public Map<String, Object> replace(Identity actor, UUID assignment, Replacement input) {
        var branch = scope(actor, true, true);
        if (input == null || input.employeeId() == null) throw bad(
            "employeeId",
            "Vui lòng bổ sung nhân viên làm thay."
        );
        String reason = AuthValidation.required(
            input.reason(),
            "reason",
            "lý do thay người",
            1000,
            true
        );
        var before = shiftRepository.assignment(assignment, actor.branchId());
        if (before == null || !"CONFIRMED".equals(before.get("status"))) throw stale();
        UUID shift = (UUID) before.get("shift_id");
        var row = shiftRepository.shift(shift, actor.branchId());
        if (
            input.version() == null ||
            input.version().longValue() != ((Number) row.get("version")).longValue()
        ) throw stale();
        // BR-249 (UC-86): người làm thay phải khác người được thay.
        if (input.employeeId().equals(before.get("employee_id"))) throw bad(
            "employeeId",
            "Nhân viên làm thay phải khác người hiện tại."
        );
        LocalDate date = ((java.sql.Date) row.get("work_date")).toLocalDate();
        Instant start = time(row, "starts_at"),
            end = time(row, "ends_at"),
            now = Instant.now();
        // BR-255 (UC-86): không thay nhân viên sau khi ca đã kết thúc.
        if (!end.isAfter(now)) throw bad("form", "Ca đã kết thúc, không thể thay nhân viên.");
        // BR-256 (UC-86): chặn thay ca đã có chấm công của người ban đầu.
        if (shiftRepository.closedPeriod(actor.branchId(), date) || shiftRepository.attended(assignment)) throw locked();
        if ("CANCELLED".equals(row.get("status"))) throw bad("form", "Ca đã bị hủy.");
        // BR-250 (UC-86): người làm thay phải là lễ tân đang làm việc tại cơ sở.
        if (
            !shiftRepository.belongs(
                input.employeeId(),
                actor.branchId(),
                start.isAfter(now) ? start : now,
                end
            )
        ) throw bad(
            "employeeId",
            "Vui lòng chọn lễ tân đang hoạt động và được phân công tại cơ sở của ca."
        );
        if (shiftRepository.employeeClosed(actor.branchId(),input.employeeId(),date)) throw locked();
        if (shiftRepository.overlap(input.employeeId(), shift, start, end)) throw bad(
            "employeeId",
            "Nhân viên làm thay đã có ca trùng thời gian."
        );
        if (shiftRepository.registered(shift) > ((Number) row.get("capacity")).longValue()) throw bad(
            "form",
            "Số người trong ca đang vượt sức chứa. Vui lòng kiểm tra lại."
        );
        requireDailyLimit(input.employeeId(), shift);
        // [Cập nhật lịch ca] Giữ lịch sử bằng cách hủy phân công cũ rồi thêm người mới vào cùng một ca.
        shiftRepository.cancel(assignment, reason);
        UUID replacement = shiftRepository.assign(shift, input.employeeId(), actor.id(), "MANAGER", reason);
        shiftRepository.audit(
            actor.id(),
            actor.branchId(),
            shift,
            "REPLACE_SHIFT_EMPLOYEE",
            Map.of(
                "previousAssignmentId",
                assignment,
                "previousEmployeeId",
                before.get("employee_id"),
                "assignmentId",
                replacement,
                "employeeId",
                input.employeeId(),
                "reason",
                reason
            )
        );
        return weekly(actor, date.with(DayOfWeek.MONDAY), branch);
    }

    private void requireDailyLimit(UUID employee, UUID shift) {
        if (!shiftRepository.withinDailyLimit(employee, shift)) {
            throw bad("employeeId",
                "Mỗi ngày tối đa 3 ca. Nếu có ca 00:00–07:00 thì chỉ được làm tối đa 2 ca trong ngày.");
        }
    }

    private static Instant time(Map<String, Object> row, String key) {
        return ((Timestamp) row.get(key)).toInstant();
    }

    private static String label(Instant start, Map<String, Object> branch) {
        return start
            .atZone(ZoneId.of((String) branch.get("timezone")))
            .toLocalTime()
            .toString();
    }

    private static AuthFailure bad(String field, String message) {
        return new AuthFailure(400, field, message);
    }

    private static AuthFailure denied() {
        return new AuthFailure(
            403,
            "form",
            "Bạn không có quyền thực hiện thao tác đối với lịch ca tại cơ sở này."
        );
    } // MSG24

    private static AuthFailure stale() {
        return new AuthFailure(
            409,
            "form",
            "Lịch ca đã thay đổi. Vui lòng tải lại và kiểm tra thông tin trước khi xác nhận."
        );
    }

    private static AuthFailure registration() {
        return new AuthFailure(
            403,
            "form",
            "Chỉ có thể đăng ký ca đang mở tại cơ sở được phân công. Vui lòng chọn ca phù hợp."
        );
    } // MSG84

    private static AuthFailure locked() {
        return new AuthFailure(
            409,
            "form",
            "Ca thuộc kỳ công đã chốt hoặc đã có chấm công. Không thể thay đổi lịch này."
        );
    } // BR-63 + mockup: không sửa lịch làm sai liên kết chấm công.
}
