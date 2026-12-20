/** Author: HuyDV. UC-91..97: tính, duyệt, xuất lương, ứng và ghi nhận trả lương thực tế. */
package com.gcmb.backend.workforce.service;

import static com.gcmb.backend.finance.service.FinanceAccess.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.finance.repository.OperatingPolicyRepository.AttendanceReward;
import com.gcmb.backend.finance.service.FinanceAccess;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import com.gcmb.backend.finance.service.OperatingPolicyService;
import com.gcmb.backend.inventory.service.EquipmentAssetFileStorageService;
import com.gcmb.backend.inventory.service.EquipmentAssetFileStorageService.StoredFile;
import com.gcmb.backend.workforce.repository.PayrollRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.io.IOException;
import java.math.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class PayrollService {

  @Autowired
  private EquipmentAssetFileStorageService evidenceStorage;

  private final PayrollRepository payrollRepository;
  private final FinanceAccess financeAccess;
  private final ObjectMapper objectMapper;
  private final FinancialPeriodService financialPeriodService;
  private final OperatingPolicyService operatingPolicyService;
  private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  public record BranchSettlement(UUID employeeId, BigDecimal bonus, BigDecimal penalty,
                                 String reason, BigDecimal reviewedTotal, String reviewedRevision) {}

  public List<Map<String, Object>> branchEmployees(Identity actor) {
    UUID branch = financeAccess.branch(actor, false);
    return payrollRepository.findPayableBranchEmployees(branch);
  }

  @Transactional(readOnly = true)
  public Map<String, BigDecimal> branchHourlyRate(Identity actor, UUID employeeId, LocalDate effectiveFrom) {
    UUID branch = financeAccess.branch(actor, false);
    var rates = payrollRepository.findBranchHourlyRate(branch, employeeId, effectiveFrom);
    return rates.isEmpty() ? Map.of() : Map.of("amount", rates.get(0));
  }

  // Cập nhật đơn giá lương theo giờ từ ngày hiệu lực. Chặn thay đổi nếu ảnh hưởng bảng lương đã gửi.
  public void branchHourly(Identity actor, Hourly input) {
    financeAccess.lock();
    UUID branch = financeAccess.branch(actor, true);
    if (input == null || input.employeeId() == null || input.effectiveFrom() == null) {
      throw bad("Vui lòng chọn nhân viên của cơ sở và ngày hiệu lực.");
    }
    boolean currentEmployee = branchEmployees(actor).stream()
        .anyMatch(e -> e.get("id").equals(input.employeeId()));
    if (!currentEmployee && !missingHistoricalRate(branch, input.employeeId(), input.effectiveFrom())) {
      throw bad("Chỉ bổ sung đơn giá công cũ cho nhân viên có công đi làm còn thiếu đơn giá tại cơ sở trong tháng đã kết thúc.");
    }
    BigDecimal rate = money(input.amount(), "Đơn giá giờ", true);
    // BR-67: không sửa ngược đơn giá đã dùng trong phần lương QLCS đã gửi.
    if (payrollRepository.rateAffectsSubmittedPayroll(branch, input.employeeId(), input.effectiveFrom())) {
      throw conflict("Đơn giá này ảnh hưởng tháng lương đã gửi. Vui lòng chọn ngày hiệu lực sau tháng đã chốt.");
    }
    // [Thiết lập đơn giá giờ] Lưu mức giá theo nhân viên, cơ sở và ngày hiệu lực để khi tính lương chọn đúng giá theo ngày làm.
    payrollRepository.upsertBranchHourlyRate(branch, input.employeeId(), input.effectiveFrom(), rate);
    financeAccess.audit(actor, branch, input.employeeId(), "SET_BRANCH_HOURLY_PAY", null, input);
  }

  // HuyDV | UC-91/95, BR-67: nghỉ/chuyển cơ sở không làm mất quyền quyết toán công cũ.
  private boolean missingHistoricalRate(UUID branch, UUID employee, LocalDate effective) {
    LocalDate month = effective.withDayOfMonth(1);
    if (!month.isBefore(LocalDate.now(ZONE).withDayOfMonth(1))) return false;
    return payrollRepository.hasWorkedShiftWithoutRate(branch, employee, effective, month.plusMonths(1));
  }

  // HuyDV | UC-92, BR-67: công cũ vẫn được quyết toán khi nhân viên nghỉ/chuyển cơ sở.
  public List<Map<String, Object>> settlementEmployees(Identity actor, String value) {
    UUID branch = financeAccess.branch(actor, false);
    LocalDate monthStart = month(value);
    return payrollRepository.findSettlementEmployees(branch, monthStart);
  }

  // HuyDV | UC-92: lịch sử theo cơ sở, bao gồm bảng lương đã gửi trước V42.
  public List<Map<String, Object>> branchHistory(Identity actor, String value) {
    UUID branch = financeAccess.branch(actor, false);
    LocalDate monthStart = month(value);
    return payrollRepository.findBranchHistory(branch, monthStart);
  }

  public record BankDetails(UUID employeeId, String month, String bankName, String bankAccount, String bankHolder) {}

  // HuyDV | UC-89/91/95, BR-63/64/67/77: xem công và tiền cùng màn hình; chỉ lương đã gửi dùng snapshot.
  @Transactional(readOnly = true)
  // [Tính lương tháng] Tổng hợp lương từng người theo công của cơ sở. Phần đã gửi đọc từ số liệu đã lưu.
  public List<Map<String, Object>> branchSummary(Identity actor, String value) {
    UUID branch = financeAccess.branch(actor, false);
    LocalDate monthStart = month(value);
    var rewardPolicy = operatingPolicyService.attendanceRewardForMonth(monthStart);
    var history = branchHistory(actor, value);
    var result = new ArrayList<Map<String, Object>>();
    for (var employee : settlementEmployees(actor, value)) {
      UUID id = (UUID) employee.get("id");
      var item = new LinkedHashMap<String, Object>();
      item.put("employeeId", id);
      var saved = history.stream().filter(h -> id.equals(h.get("employee_id"))).findFirst().orElse(null);
      item.put("submitted", saved != null);
      item.put("ready", saved != null && Boolean.TRUE.equals(saved.get("ready")));
      item.put("paid", saved != null && Boolean.TRUE.equals(saved.get("paid")));
      item.put("bonus", saved == null ? BigDecimal.ZERO : saved.get("bonus"));
      try {
        if (saved != null) {
          item.put("penalty", saved.get("penalty"));
          item.put("reason", Objects.toString(saved.get("reason"), ""));
          // [Tính lương tháng] Đọc ảnh chụp số liệu đã chốt, giữ mức lương đã xác nhận khi chính sách sau đó thay đổi.
          var calculations = payrollRepository.findSubmittedCalculation(branch, id, monthStart);
          var calculation = calculations.isEmpty() ? Map.<String, Object>of() : calculations.get(0);
          item.put("wage", saved.get("wage"));
          item.put("reward", Objects.requireNonNullElse(calculation.get("reward"), BigDecimal.ZERO));
          item.put("advance", Objects.requireNonNullElse(calculation.get("advance"), BigDecimal.ZERO));
          boolean multiple = Boolean.TRUE.equals(calculation.get("multiple"));
          item.put("multipleBranches", multiple);
          item.put("finalNet", saved.get("final_net"));
          item.put("net", Boolean.TRUE.equals(saved.get("ready")) && !multiple ? saved.get("final_net")
              : Objects.requireNonNullElse(calculation.get("net"), saved.get("branch_amount")));
        } else {
          var rows = work(id, monthStart, false).stream().filter(r -> branch.equals(r.get("branch_id"))).toList();
          BigDecimal penalty = rows.stream()
              .map(row -> (BigDecimal) row.get("late_penalty"))
              .filter(Objects::nonNull)
              .reduce(BigDecimal.ZERO, BigDecimal::add);
          item.put("penalty", penalty);
          item.put("reason", penalty.signum() > 0 ? "Phạt đi muộn theo chấm công" : "");
          var earnings = branchEarnings(id, rows, false);
          boolean multiple = payrollRepository.workedAtMultipleBranches(id, monthStart);
          BigDecimal wage = (BigDecimal) earnings.get("wage");
          BigDecimal reward = multiple ? BigDecimal.ZERO : rewardPolicy.earnedFor((long) earnings.get("minutes"));
          var period = period(monthStart, false);
          BigDecimal advance = multiple || period == null ? BigDecimal.ZERO : advances(id, (UUID) period.get("id"));
          item.put("wage", wage);
          item.put("reward", reward);
          item.put("advance", advance);
          item.put("multipleBranches", multiple);
          item.put("net", wage.add(reward).subtract(penalty).subtract(advance));
        }
      } catch (AuthFailure failure) {
        // Một nhân viên thiếu đơn giá không được làm mất bảng công của cả cơ sở.
        item.put("calculationError", failure.getMessage());
      }
      result.add(item);
    }
    return result;
  }

  // HuyDV | UC-97: nguồn tài khoản nhận lương là thông tin cá nhân; chặn API QLCS cũ.
  public void branchBank(Identity actor, BankDetails input) {
    financeAccess.branch(actor, true);
    throw new AuthFailure(403, "form", "Nhân viên tự cập nhật tài khoản nhận lương trong Thông tin tài khoản.");
  }

  private void requireSettlementEmployee(Identity actor, String month, UUID employee) {
    if (employee == null || settlementEmployees(actor, month).stream()
        .noneMatch(e -> employee.equals(e.get("id")))) {
      throw bad("Vui lòng chọn nhân viên có công tại cơ sở trong tháng này.");
    }
  }

  // HuyDV | UC-91/96, BR-67/226/227: dùng chung đơn giá QLCS theo ngày làm việc.
  // [Tính lương tháng] Cộng số phút và tiền công từng ca, dùng đơn giá theo cơ sở và ngày làm.
  private Map<String, Object> branchEarnings(UUID employee, List<Map<String, Object>> rows,
                                            boolean accrued) {
    BigDecimal wageMinutes = BigDecimal.ZERO;
    long minutes = 0;
    Map<LocalDate, BigDecimal> nightPremiums = new HashMap<>();
    for (var row : rows) {
      if ("ABSENT".equals(row.get("status"))) continue;
      Instant start = ((Timestamp) row.get("starts_at")).toInstant();
      Instant end = ((Timestamp) row.get("ends_at")).toInstant();
      // Chỉ ca đã hoàn thành mới đủ điều kiện ứng, dù QLCS đã tích đi làm từ đầu ca.
      if (accrued && end.isAfter(Instant.now())) continue;
      if (!"WORKED".equals(row.get("status")) || !end.isAfter(start)) {
        throw conflict("Bản ghi công chưa hợp lệ. Vui lòng kiểm tra trước khi tính lương.");
      }
      LocalDate day = ((java.sql.Date) row.get("work_date")).toLocalDate();
      // [Tính lương tháng] Tìm đơn giá có hiệu lực tại ngày làm việc. Thiếu đơn giá thì dừng tính cho nhân viên này.
      var rate = payrollRepository.findBranchHourlyRate(row.get("branch_id"), employee, day);
      if (rate.isEmpty()) throw conflict(
          "Chưa thể tính lương vì thiếu đơn giá giờ áp dụng cho ngày làm việc " + day
          + ". Vui lòng bổ sung cấu hình phù hợp."); // MSG107, áp dụng luồng đơn giá QLCS.
      ZoneId zone = ZoneId.of((String) row.get("timezone"));
      boolean night = start.atZone(zone).toLocalTime().equals(LocalTime.MIDNIGHT)
          && end.atZone(zone).toLocalTime().equals(LocalTime.of(7, 0));
      long duration = Duration.between(start, end).toMinutes();
      // BR-67: chọn phụ cấp theo ngày làm việc và lưu mức đã dùng trong snapshot chốt lương.
      // [Tính lương tháng] Áp phụ cấp theo chính sách có hiệu lực trong ngày cho ca từ 00:00 đến 07:00.
      BigDecimal premium = night ? nightPremiums.computeIfAbsent(day,
          date -> operatingPolicyService.amountAt(OperatingPolicyService.NIGHT_SHIFT_PREMIUM, date)) : BigDecimal.ZERO;
      BigDecimal hourly = rate.get(0).add(premium);
      // BR-67: lưu cả đơn giá/ngày và phụ cấp đã áp dụng trong snapshot chốt lương.
      row.put("applied_hourly_rate", rate.get(0));
      row.put("night_hourly_premium", premium);
      row.put("paid_minutes", duration);
      // [Tính lương tháng] Nhân đơn giá gồm phụ cấp với số phút từng ca, cộng các ca rồi làm tròn khi đổi sang tiền công.
      wageMinutes = wageMinutes.add(hourly.multiply(BigDecimal.valueOf(duration)));
      minutes += duration;
    }
    return Map.of("wage", PayrollCalculator.rounded(wageMinutes), "minutes", minutes);
  }

  // BR-66: quản lý cơ sở lập và xác nhận phần lương của nhân viên tại cơ sở mình.
  // [Xác nhận bảng lương tháng] Xem trước và gửi dùng cùng phép tính. Nhánh gửi khóa dữ liệu và kiểm tra kỳ tài chính.
  public Map<String, Object> branchSettlement(Identity actor, String value, BranchSettlement input, boolean send) {
    if (send) financeAccess.lock();
    UUID branch = financeAccess.branch(actor, send);
    LocalDate monthStart = month(value);
    if (send) financialPeriodService.requireOpen(monthStart, "chốt dữ liệu payroll tại cơ sở");
    if (monthStart.isAfter(LocalDate.now(ZONE).withDayOfMonth(1))) throw bad("Không thể chốt lương cho tháng tương lai.");
    requireSettlementEmployee(actor, value, input.employeeId());
    // HuyDV / BR-64 / MSG87: cho chốt lương sớm khi công nhân viên đã khóa cả tháng, kể cả ở cơ sở khác.
    // [Tính lương tháng] Đọc công cả tháng ở mọi cơ sở liên quan và bắt buộc công đã chốt trước khi tính phần cơ sở gửi.
    var allRows = work(input.employeeId(), monthStart, true);
    var rows = allRows.stream().filter(r -> branch.equals(r.get("branch_id"))).toList();
    var earnings = branchEarnings(input.employeeId(), rows, false);
    BigDecimal wage = (BigDecimal) earnings.get("wage");
    long minutes = (long) earnings.get("minutes");
    var branches = allRows.stream().map(r -> (UUID) r.get("branch_id")).distinct().toList();
    // [Điều chỉnh bảng lương tháng] Kiểm tra thưởng và phạt. Khi một khoản khác 0, yêu cầu lý do để lưu cùng phần lương cơ sở.
    BigDecimal bonus = money(input.bonus(), "Thưởng thêm", false);
    BigDecimal penalty = money(input.penalty(), "Phạt", false);
    String reason = text(input.reason(), "Lý do điều chỉnh", bonus.signum() > 0 || penalty.signum() > 0);
    var period = period(monthStart, send);
    boolean singleBranch = branches.size() == 1;
    var rewardPolicy = operatingPolicyService.attendanceRewardForMonth(monthStart);
    BigDecimal reward = singleBranch ? rewardPolicy.earnedFor(minutes) : BigDecimal.ZERO;
    BigDecimal advance = !singleBranch || period == null ? BigDecimal.ZERO
        : advances(input.employeeId(), (UUID) period.get("id"));
    // [Tính lương tháng] Tính tiền công cộng thưởng, trừ phạt và khoản đã ứng. Người làm ở nhiều cơ sở được tính thưởng theo giờ và trừ ứng khi tổng hợp.
    BigDecimal net = wage.add(reward).add(bonus).subtract(penalty).subtract(advance);
    if (net.signum() < 0) throw bad("Tiền phạt và tạm ứng vượt tổng lương.");
    var result = new LinkedHashMap<String, Object>();
    result.putAll(Map.of("minutes", minutes, "wage", wage, "reward", reward,
        "bonus", bonus, "penalty", penalty, "advance", advance, "net", net));
    result.put("rewardThresholdHours", rewardPolicy.thresholdHours());
    result.put("multipleBranches", !singleBranch);
    result.put("attendanceNotes", rows.stream()
        .filter(row -> row.get("exception_note") instanceof String note && !note.isBlank())
        .map(row -> Map.of("date", row.get("work_date").toString(),
            "status", row.get("status"), "note", row.get("exception_note"))).toList());
    String revision = UUID.nameUUIDFromBytes(objectMapper.writeValueAsBytes(List.of(rows, result))).toString();
    result.put("revision", revision);
    // [Tính lương tháng] Xem trước trả tổng tiền và mã phiên bản cho FE ngay tại đây, trước đoạn ghi phần lương.
    if (!send) return result;
    // [Xác nhận bảng lương tháng] Đối chiếu số tiền và phiên bản FE vừa gửi. Nếu dữ liệu đã đổi sau lần xem trước, yêu cầu xem lại.
    if (input.reviewedTotal() == null || net.compareTo(input.reviewedTotal()) != 0
        || !revision.equals(input.reviewedRevision())) {
      throw conflict("Số liệu đã thay đổi. Vui lòng xem trước lại trước khi chốt lương.");
    }
    if (!"DRAFT".equals(period.get("status"))) throw conflict("Bảng lương tháng đã khóa.");
    // [Điều chỉnh bảng lương tháng] Phần thưởng/phạt của cơ sở còn có thể gửi lại trong khi chờ cơ sở khác. Khi lương tháng đã tổng hợp, chặn gửi lại.
    if (payrollRepository.hasSubmittedPayrollEntry(period.get("id"), input.employeeId())) {
      throw conflict("Bảng lương tháng đã được tổng hợp và gửi kế toán, không thể chốt lại.");
    }
    // UC-95: chỉ được sửa phần đã gửi khi còn chờ cơ sở khác; luôn giữ audit trước/sau.
    var before = payrollRepository.findBranchSubmission(period.get("id"), input.employeeId(), branch);
    // [Xác nhận bảng lương tháng] Lưu phần cơ sở cùng thưởng, phạt, lý do và ảnh chụp công dùng để tính.
    payrollRepository.upsertBranchSubmission(period.get("id"), input.employeeId(), branch, minutes, wage, bonus, penalty, reason,
        objectMapper.writeValueAsString(Map.of("attendance", rows, "calculation", result)), actor.id());
    var parts = payrollRepository.findSubmissions(period.get("id"), input.employeeId());
    boolean complete = branches.stream().allMatch(branchId -> parts.stream().anyMatch(part -> branchId.equals(part.get("branch_id"))));
    // [Xác nhận bảng lương tháng] Chỉ tổng hợp bảng lương tháng cho kế toán khi đã có phần gửi từ tất cả cơ sở liên quan.
    if (complete) finalizeBranchPayroll(period, input.employeeId(), branch, parts, rewardPolicy);
    increment(period);
    financeAccess.audit(actor, branch, input.employeeId(), "SUBMIT_BRANCH_PAYROLL", before, result);
    result.put("message", complete ? "Đã chốt lương và gửi kế toán."
        : "Đã lưu phần lương cơ sở. Chờ các cơ sở còn lại chốt để tổng hợp lương tháng.");
    return result;
  }

  // HuyDV | BR-75/76/77: một bảng lương tháng, thưởng mốc giờ và tạm ứng chỉ tính một lần.
  // [Xác nhận bảng lương tháng] Gộp tiền công và điều chỉnh từ các cơ sở thành một khoản lương tháng cho nhân viên.
  private void finalizeBranchPayroll(Map<String, Object> period, UUID employee, UUID branch,
                                    List<Map<String, Object>> parts, AttendanceReward rewardPolicy) {
    BigDecimal gross = BigDecimal.ZERO;
    BigDecimal penalty = BigDecimal.ZERO;
    long minutes = 0;
    for (var part : parts) {
      gross = gross.add((BigDecimal) part.get("wage")).add((BigDecimal) part.get("bonus"));
      penalty = penalty.add((BigDecimal) part.get("penalty"));
      minutes += ((Number) part.get("minutes")).longValue();
    }
    BigDecimal reward = rewardPolicy.earnedFor(minutes);
    gross = gross.add(reward);
    // [Ghi nhận trả tiền ứng lương] Cộng tiền phạt và toàn bộ khoản ứng đã chi vào khấu trừ của lần tổng hợp tháng.
    BigDecimal deduction = penalty.add(advances(employee, (UUID) period.get("id")));
    BigDecimal net = gross.subtract(deduction);
    if (net.signum() < 0) throw conflict("Tổng tiền phạt và tạm ứng vượt lương tháng. Cần điều chỉnh phần phạt trước khi chốt.");
    // [Xác nhận bảng lương tháng] Ghi số thực nhận cuối cùng và lưu ảnh chụp thông tin ngân hàng để kế toán chi trả.
    UUID entry = payrollRepository.upsertSubmittedEntry(period.get("id"), employee, gross, deduction, net, branch);
    payrollRepository.deleteComponents(entry);
    payrollRepository.deleteAdvanceApplications(entry);
    for (var part : parts) {
      UUID source = (UUID) part.get("branch_id");
      var snapshot = objectMapper.readTree((String) part.get("source_snapshot"));
      component(entry, source, "BASE", (BigDecimal) part.get("wage"), "Lương theo ca", snapshot);
      if (((BigDecimal) part.get("bonus")).signum() > 0)
        component(entry, source, "ADDITION", (BigDecimal) part.get("bonus"), (String) part.get("reason"), snapshot);
      if (((BigDecimal) part.get("penalty")).signum() > 0)
        component(entry, source, "DEDUCTION", (BigDecimal) part.get("penalty"), (String) part.get("reason"), snapshot);
    }
    if (reward.signum() > 0) component(entry, branch, "ADDITION", reward,
        "Thưởng trên " + rewardPolicy.thresholdHours() + " giờ (toàn tháng)",
        Map.of("minutes", minutes, "thresholdHours", rewardPolicy.thresholdHours()));
    payrollRepository.applyPaidAdvances(entry, employee, period.get("id"));
  }

  public PayrollService(PayrollRepository payrollRepository, FinanceAccess financeAccess, ObjectMapper objectMapper,
                         FinancialPeriodService financialPeriodService, OperatingPolicyService operatingPolicyService) {
    this.payrollRepository = payrollRepository;
    this.financeAccess = financeAccess;
    this.objectMapper = objectMapper;
    this.financialPeriodService = financialPeriodService;
    this.operatingPolicyService = operatingPolicyService;
  }

  public record Setting(
    LocalDate effectiveFrom,
    BigDecimal normal,
    BigDecimal rest,
    BigDecimal holiday,
    BigDecimal night
  ) {}

  public record Hourly(
    UUID employeeId,
    LocalDate effectiveFrom,
    BigDecimal amount,
    String reason
  ) {}

  public record CalendarDay(LocalDate date, String kind, String description) {}

  public record Calendar(int year, List<CalendarDay> days, boolean verified) {}

  public record Calculate(
    List<UUID> employees,
    long version,
    boolean confirmed,
    String previewRevision
  ) {}

  public Map<String, Object> preview(Identity actor, String value, Calculate input) {
    throw legacyPayrollDenied(actor);
  }

  public record Adjustment(
    UUID employeeId,
    BigDecimal bonus,
    BigDecimal deduction,
    String reason,
    long version
  ) {}

  public record Confirm(long version, boolean reviewed) {}

  public record Pay(
    UUID employeeId,
    UUID accountId,
    BigDecimal amount,
    String result,
    String reference,
    String requestId,
    UUID branchId
  ) {
    public Pay(UUID employeeId, UUID accountId, BigDecimal amount, String result, String reference, String requestId) {
      this(employeeId, accountId, amount, result, reference, requestId, null);
    }
  }

  public record Payments(long version, List<Pay> payments) {}

  public record BatchSelection(long version, UUID branchId, List<UUID> employeeIds) {}

  public record PaymentBatch(UUID requestId, BatchSelection selection, LocalDate paymentDate,
                             String bankName, String reference) {}

  private record PayrollOutflow(UUID accountId, Object periodId) {}

  // BR-65: mọi bảng lương dùng kỳ tháng YYYY-MM.
  private LocalDate month(String value) {
    try {
      var yearMonth = YearMonth.parse(value);
      if (yearMonth.getYear() < 2000 || yearMonth.getYear() > 9998) throw new DateTimeException("year");
      return yearMonth.atDay(1);
    } catch (DateTimeException e) {
      throw bad("Tháng phải có định dạng YYYY-MM.");
    }
  }

  private Map<String, Object> period(LocalDate month, boolean create) {
    if (create) {
      financialPeriodService.requireOpen(month, "tạo hoặc cập nhật bảng lương");
      payrollRepository.ensurePayrollPeriod(month);
    }
    var rows = payrollRepository.findPayrollPeriod(month);
    return rows.isEmpty() ? null : rows.get(0);
  }

  private Map<String, Object> draft(LocalDate month, long version) {
    var payrollPeriod = period(month, true);
    if (!"DRAFT".equals(payrollPeriod.get("status"))) throw conflict(
      "Bảng lương đã xác nhận nên không thể sửa trực tiếp."
    );
    if (((Number) payrollPeriod.get("version")).longValue() != version) throw conflict(
      "Bảng lương đã thay đổi. Vui lòng tải lại và kiểm tra."
    );
    return payrollPeriod;
  }

  public Map<String, Object> options(Identity actor) {
    financeAccess.accountant(actor);
    return Map.of(
      "employees", payrollRepository.findEmployeeOptions(),
      "branches", payrollRepository.findBranchOptions(),
      "funds", payrollRepository.findCentralFunds(),
      "settings", payrollRepository.findPayrollSettings(),
      "rates", payrollRepository.findEmployeePayRates(),
      "calendar", payrollRepository.findPayrollCalendar(),
      "calendarYears", payrollRepository.findVerifiedCalendarYears()
    );
  }

  public void setting(Identity actor, Setting input) {
    throw legacyPayrollDenied(actor);
  }

  public void hourly(Identity actor, Hourly input) {
    throw legacyPayrollDenied(actor);
  }

  public void calendar(Identity actor, Calendar input) {
    throw legacyPayrollDenied(actor);
  }

  // [Xem bảng lương tháng] Đọc bảng lương theo tháng cho kế toán. Nếu chưa có kỳ lương, trả bảng rỗng để FE hiển thị.
  public Map<String, Object> view(Identity actor, String value) {
    financeAccess.accountant(actor);
    LocalDate monthStart = month(value);
    var payrollPeriod = period(monthStart, false);
    if (payrollPeriod == null) return Map.of(
      "month",
      value,
      "status",
      "DRAFT",
      "version",
      0,
      "rows",
      List.of(),
      "totalDue",
      0,
      "advances",
      List.of()
    );
    // [Xem bảng lương tháng] Nạp từng nhân viên cùng cấu phần lương và các lần ghi nhận thanh toán để FE mở chi tiết.
    var rows = payrollRepository.findPeriodEntries(payrollPeriod.get("id"));
    for (var row : rows) {
      row.put("components", payrollRepository.findEntryComponents(row.get("id")));
      row.put("payments", payrollRepository.findEntryPayments(row.get("id")));
    }
    payrollPeriod.put("pendingBranches", payrollRepository.findPendingBranchSubmissions(payrollPeriod.get("id")));
    payrollPeriod.put("rows", rows);
    payrollPeriod.put(
      "totalDue",
      rows
        .stream()
        .filter(r -> !Boolean.TRUE.equals(r.get("paid")))
        .map(r -> (BigDecimal) r.get("net_amount"))
        .reduce(BigDecimal.ZERO, BigDecimal::add)
    );
    // [Xem bảng lương tháng] Gắn khoản ứng đã ghi nhận vào phản hồi để bảng lương hiển thị riêng.
    payrollPeriod.put("advances", payrollRepository.findPeriodAdvances(payrollPeriod.get("id")));
    return payrollPeriod;
  }

  // [Tính lương tháng] Đọc công của nhân viên theo tháng. Khi tính để chốt, xác minh các bản công liên quan đã khóa.
  private List<Map<String, Object>> work(UUID employee, LocalDate monthStart, boolean closed) {
    var rows = payrollRepository.findMonthAttendance(employee, monthStart);
    if (closed) {
      boolean missing = payrollRepository.hasUnclosedAttendance(employee, monthStart);
      if (
        rows.isEmpty() ||
        missing ||
        rows.stream().anyMatch(r -> !"CLOSED".equals(r.get("period_status")))
      ) throw conflict(
        "Chưa thể tính lương tháng " + YearMonth.from(monthStart) + " vì bảng công chưa được chốt."
      ); // MSG87 / BR-64.
    }
    return rows;
  }

  public Map<String, Object> calculate(Identity actor, String value, Calculate input) {
    throw legacyPayrollDenied(actor);
  }

  private void component(
    UUID id,
    UUID branch,
    String kind,
    BigDecimal amount,
    String reason,
    Object snapshot
  ) {
    payrollRepository.insertComponent(id, branch, kind, amount, objectMapper.writeValueAsString(snapshot), reason);
  }

  private BigDecimal advances(UUID employee, UUID period) {
    return payrollRepository.sumPaidAdvances(employee, period);
  }

  private void increment(Map<String, Object> payrollPeriod) {
    payrollRepository.incrementPeriodVersion(payrollPeriod.get("id"));
  }

  public Map<String, Object> adjust(Identity actor, String value, Adjustment input) {
    throw legacyPayrollDenied(actor);
  }

  public Map<String, Object> confirm(Identity actor, String value, Confirm input) {
    throw legacyPayrollDenied(actor);
  }

  // HuyDV | UC-91/94/95 theo phân công đã chốt: kế toán chỉ tiếp nhận và ghi nhận chi trả.
  private com.gcmb.backend.auth.exception.AuthFailure legacyPayrollDenied(Identity actor) {
    financeAccess.accountant(actor);
    return new com.gcmb.backend.auth.exception.AuthFailure(403, "form",
        "QLCS đặt đơn giá và chốt lương tại cơ sở. Kế toán chỉ tiếp nhận bảng lương đã gửi, xuất và ghi nhận thanh toán.");
  }

  public Map<String, Object> advanceDetails(Identity actor, String value, UUID employee) {
    var details = new HashMap<>(available(actor, value, employee));
    var recipient = payrollRepository.findAdvanceRecipient(employee);
    if (recipient.isEmpty()) throw conflict("Phân công nhân viên đã thay đổi. Vui lòng tải lại bảng lương.");
    details.put("recipient", recipient);
    return details;
  }

  // Số tiền có thể ứng lương dựa trên tiền công đã tích lũy và khoản đã ứng trong kỳ.
  // [Ghi nhận trả tiền ứng lương] Tính lương đã tích lũy từ các ca đã hoàn thành, cộng khoản đủ điều kiện và trừ ứng đã trả.
  public Map<String, Object> available(Identity actor, String value, UUID employee) {
    financeAccess.accountant(actor);
    LocalDate monthStart = month(value);
    var payrollPeriod = period(monthStart, false);
    var accrued = branchEarnings(employee, work(employee, monthStart, false), true);
    var rewardPolicy = operatingPolicyService.attendanceRewardForMonth(monthStart);
    BigDecimal earned = ((BigDecimal) accrued.get("wage")).add(rewardPolicy.earnedFor((long) accrued.get("minutes")));
    if (payrollPeriod != null) {
      BigDecimal adjustment = payrollRepository.sumApprovedAdjustments(payrollPeriod.get("id"), employee);
      earned = earned.add(adjustment);
    }
    BigDecimal paid = payrollPeriod == null ? BigDecimal.ZERO : advances(employee, (UUID) payrollPeriod.get("id"));
    return Map.of(
      "earned",
      earned,
      "paidAdvances",
      paid,
      "available",
      earned.subtract(paid).max(BigDecimal.ZERO)
    );
  }

  // [Ghi nhận trả tiền ứng lương] Kiểm tra kỳ mở, yêu cầu ứng chưa ghi trùng và nhân viên chưa nhận lương cuối kỳ.
  public Map<String, Object> advance(Identity actor, String value, Pay input) {
    financeAccess.accountant(actor);
    financeAccess.lock();
    LocalDate monthStart = month(value);
    financialPeriodService.requireOpen(monthStart, "ghi nhận ứng lương cho kỳ này");
    var payrollPeriod = period(monthStart, true);
    validatePay(input);
    if (payrollRepository.advanceRequestExists(input.requestId())) throw conflict(
      "Yêu cầu ứng lương này đã được ghi nhận. Vui lòng tải lại lịch sử."
    );
    // BR-74: bảng lương đã gửi vẫn được ứng cho đến khi lương cuối kỳ được trả.
    if (payrollRepository.finalSalaryPaid(payrollPeriod.get("id"), input.employeeId()))
      throw conflict("Nhân viên đã nhận lương cuối kỳ, không thể ứng thêm.");
    BigDecimal amount = money(input.amount(), "Số tiền ứng", true);
    BigDecimal available = (BigDecimal) available(actor, value, input.employeeId()).get(
      "available"
    );
    // [Ghi nhận trả tiền ứng lương] Chặn khoản ứng lớn hơn số tiền còn có thể ứng tính lại trên backend.
    if (amount.compareTo(available) > 0) throw bad(
      "Số tiền tạm ứng vượt mức lương đã tích lũy còn có thể ứng. Nhân viên hiện có thể ứng tối đa " +
        available +
        " đ."
    ); // MSG90.
    // [Ghi nhận trả tiền ứng lương] Nếu chưa chi thành công thì trả thông báo tại đây trước đoạn ghi khoản ứng và trừ quỹ.
    if (!"PAID".equals(input.result())) return Map.of(
      "message",
      "Khoản ứng chưa thành công, chưa ghi giảm quỹ."
    );
    var assignments = payrollRepository.findCurrentBranch(input.employeeId());
    if (assignments.isEmpty()) throw bad("Nhân viên chưa có cơ sở phân công.");
    if (input.branchId() != null && !input.branchId().equals(assignments.get(0)))
      throw conflict("Nhân viên đã đổi cơ sở. Vui lòng tải lại bảng lương.");
    var entries = payrollRepository.findEntryNetAmount(payrollPeriod.get("id"), input.employeeId());
    var entry = entries.isEmpty() ? null : entries.get(0);
    if (entry != null && ((BigDecimal) entry.get("net_amount")).compareTo(amount) < 0)
      throw conflict("Khoản ứng vượt số tiền còn phải trả của bảng lương.");

    UUID id = UUID.randomUUID();
    // [Ghi nhận trả tiền ứng lương] Lưu khoản ứng đã trả thành bản ghi riêng, rồi ghi dòng chi từ quỹ kế toán.
    payrollRepository.insertPaidAdvance(id, input.employeeId(), payrollPeriod.get("id"), assignments.get(0), amount, actor.id(),
        input.reference(), input.requestId());
    post(actor, input.accountId(), id, true, amount, assignments.get(0));
    // BR-75/76: chỉ khấu trừ khoản ứng đã chi vào số còn phải trả.
    if (entry != null) {
      // [Ghi nhận trả tiền ứng lương] Nếu đã có dòng lương đã tổng hợp, trừ khoản ứng vào số còn phải trả.
      payrollRepository.deductAdvanceFromEntry(entry.get("id"), id, amount);
    }
    increment(payrollPeriod);
    financeAccess.audit(actor, assignments.get(0), id, "PAY_SALARY_ADVANCE", null, input);
    return view(actor, value);
  }

  private void validatePay(Pay payment) {
    validatePay(payment, false);
  }

  private void validatePay(Pay payment, boolean hasEvidence) {
    if (
      payment == null ||
      payment.employeeId() == null ||
      payment.requestId() == null ||
      !payment.requestId().matches("[A-Za-z0-9-]{10,100}") ||
      payment.result() == null ||
      !Set.of("PAID", "FAILED", "PENDING").contains(payment.result())
    ) throw bad("Thông tin kết quả thanh toán không hợp lệ.");
    if (text(payment.reference(), "Mã tham chiếu", "PAID".equals(payment.result()) && !hasEvidence).length() > 200) throw bad(
      "Mã tham chiếu chỉ được chứa tối đa 200 ký tự."
    );
  }

  // HuyDV: file mới chỉ tồn tại khi toàn bộ lượt ghi nhận lương commit thành công.
  private void savePaymentEvidence(UUID paymentId, MultipartFile proof) {
    if (proof == null) return;
    var stored = storePaymentEvidence(proof);
    payrollRepository.insertPaymentEvidence(paymentId, stored.objectKey(), stored.originalName(), stored.mimeType(),
      stored.byteSize(), stored.sha256());
  }

  private StoredFile storePaymentEvidence(MultipartFile proof) {
    var stored = evidenceStorage.store(proof, "luong");
    try {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override public void afterCompletion(int status) {
          if (status != STATUS_COMMITTED) evidenceStorage.deleteQuietly(stored.objectKey());
        }
      });
    } catch (RuntimeException failure) {
      evidenceStorage.deleteQuietly(stored.objectKey());
      throw failure;
    }
    return stored;
  }

  // Xem chứng từ trả lương theo khoản thanh toán đã ghi nhận.
  public Map<String, Object> paymentEvidence(Identity actor, UUID paymentId) {
    financeAccess.accountant(actor);
    return readEvidence(payrollRepository.findPaymentEvidence(paymentId));
  }

  public Map<String, Object> batchEvidence(Identity actor, UUID batchId) {
    financeAccess.accountant(actor);
    return readEvidence(payrollRepository.findBatchEvidence(batchId));
  }

  private Map<String, Object> readEvidence(List<Map<String, Object>> rows) {
    if (rows.isEmpty()) throw new AuthFailure(404, "form", "Không tìm thấy bằng chứng trả lương.");
    var file = rows.get(0);
    try { file.put("bytes", evidenceStorage.read((String) file.get("object_key"))); }
    catch (java.io.IOException failure) { throw new AuthFailure(404, "form", "Không đọc được bằng chứng trả lương."); }
    return file;
  }

  public Map<String, Object> pay(Identity actor, String value, Payments input) {
    return pay(actor, value, input, Map.of());
  }

  // BR-66: chỉ kế toán ghi nhận thanh toán lương sau khi phần lương đã được xác nhận.
  // [Ghi nhận kết quả trả lương cuối tháng] Ghi nhận trả từng người. Kiểm tra quyền kế toán và phiên bản bảng lương trước khi lưu.
  public Map<String, Object> pay(Identity actor, String value, Payments input, Map<String, MultipartFile> proofs) {
    financeAccess.accountant(actor);
    financeAccess.lock();
    var payrollPeriod = period(month(value), false);
    if (payrollPeriod == null) throw conflict("Chưa có bảng lương.");
    if (input.version() != ((Number) payrollPeriod.get("version")).longValue()) throw conflict(
      "Bảng lương đã thay đổi. Vui lòng tải lại."
    );
    if (
      input.payments() == null || input.payments().isEmpty() || input.payments().size() > 500
    ) throw bad("Vui lòng chọn nhân viên để ghi nhận thanh toán.");
    var outcomes = new ArrayList<Map<String, Object>>();
    for (var payment : input.payments()) {
      validatePay(payment, payment != null && proofs.containsKey("proof_" + payment.employeeId()));
      var entries = payrollRepository.findEntry(payrollPeriod.get("id"), payment.employeeId());
      if (entries.isEmpty()) throw bad("Nhân viên không thuộc bảng lương đã xác nhận.");
      var entry = entries.get(0);
      if (!"CONFIRMED".equals(payrollPeriod.get("status")) && entry.get("submitted_branch_id") == null) {
        throw conflict("Bảng lương nhân viên chưa được chốt.");
      }
      // [Ghi nhận kết quả trả lương cuối tháng] Nhận ra yêu cầu đã ghi từ mã gửi. Các dòng đã trả cũng được bỏ qua để tránh trả lần hai.
      if (payrollRepository.salaryPaymentRequestExists(payment.requestId())) {
        outcomes.add(
          Map.of(
            "employeeId",
            payment.employeeId(),
            "message",
            "Yêu cầu thanh toán này đã được ghi nhận. Vui lòng xem lịch sử kết quả."
          )
        );
        continue;
      }
      if (payrollRepository.entryAlreadyPaid(entry.get("id"))) {
        String name = payrollRepository.findEmployeeName(payment.employeeId());
        outcomes.add(
          Map.of(
            "employeeId",
            payment.employeeId(),
            "message",
            "Lương tháng " +
              value +
              " của " +
              name +
              " đã được thanh toán. Không thể ghi nhận thanh toán cuối kỳ lần thứ hai."
          )
        );
        continue;
      }
      BigDecimal amount = (BigDecimal) entry.get("net_amount");
      if (amount.signum() == 0) {
        outcomes.add(
          Map.of("employeeId", payment.employeeId(), "message", "Không còn tiền lương phải trả.")
        );
        continue;
      }
      // BR-80: lần chi chưa xác nhận hoặc thất bại giữ FAILED, nhân viên chưa được đánh dấu đã trả.
      // [Ghi nhận kết quả trả lương cuối tháng] Lưu kết quả từng người. Chỉ khoản thành công mới ghi dòng tiền ra khỏi quỹ.
      String status = "PAID".equals(payment.result()) ? "PAID" : "FAILED";
      UUID id = UUID.randomUUID();
      payrollRepository.insertSalaryPayment(id, entry.get("id"), amount, status,
          "PAID".equals(status) ? Timestamp.from(Instant.now()) : null, payment.reference(),
          "PAID".equals(status) ? null : "Kết quả: " + payment.result(), actor.id(), payment.requestId());
      if ("PAID".equals(status)) post(actor, payment.accountId(), id, false, amount, null);
      savePaymentEvidence(id, proofs.get("proof_" + payment.employeeId()));
      financeAccess.audit(actor, null, id, "RECORD_SALARY_PAYMENT", null, payment);
      String name = payrollRepository.findEmployeeName(payment.employeeId());
      outcomes.add(
        Map.of(
          "employeeId",
          payment.employeeId(),
          "status",
          status,
          "message",
          "PAID".equals(status)
            ? "Đã ghi nhận thanh toán thành công."
            : "Khoản trả lương cho " +
                name +
                " chưa được xác nhận thành công. Nhân viên chưa được ghi nhận là đã nhận lương; vui lòng kiểm tra kết quả thanh toán."
        )
      ); // MSG92.
    }
    increment(payrollPeriod);
    var result = view(actor, value);
    // [Ghi nhận kết quả trả lương cuối tháng] Trả trạng thái riêng từng người cùng bảng lương đã tải lại để FE hiển thị kết quả.
    result.put("outcomes", outcomes);
    return result;
  }

  @Transactional(readOnly = true)
  // Lịch sử trả lương lọc các lần ghi nhận theo tháng và cơ sở.
  public List<Map<String, Object>> paymentHistory(Identity actor, String value, UUID branchId) {
    financeAccess.accountant(actor);
    LocalDate monthStart = month(value);
    return payrollRepository.findSalaryPaymentHistory(
      Timestamp.from(monthStart.atStartOfDay(ZONE).toInstant()),
      Timestamp.from(monthStart.plusMonths(1).atStartOfDay(ZONE).toInstant()), branchId);
  }

  // [Xuất bảng lương tháng] Kiểm tra phiên bản và người đủ điều kiện trong lô trước khi lấy thông tin xuất Excel.
  public List<Map<String, Object>> exportBatchRecipients(Identity actor, String value, BatchSelection selection) {
    financeAccess.accountant(actor);
    financeAccess.lock();
    return batchEntries(period(month(value), false), selection, batchEmployeeIds(selection));
  }

  // Thanh toán lương theo lô ghi nhận lô chuyển khoản đã thực hiện và tạo bút toán chi cho từng nhân viên.
  public Map<String, Object> payBatch(Identity actor, String value, PaymentBatch command) {
    financeAccess.accountant(actor);
    return recordBatch(actor, value, command, null);
  }

  // [Ghi nhận kết quả trả lương cuối tháng] Kiểm tra tệp chứng từ chung, rồi chuyển sang recordBatch để ghi lô.
  public Map<String, Object> payBatchWithEvidence(Identity actor, String value, PaymentBatch command, MultipartFile proof) {
    financeAccess.accountant(actor);
    if (proof == null || proof.isEmpty() || proof.getSize() > 20_000_000L) {
      throw bad("Vui lòng tải chứng từ lô có dung lượng lớn hơn 0 và tối đa 20 MB.");
    }
    return recordBatch(actor, value, command, proof);
  }

  // [Ghi nhận kết quả trả lương cuối tháng] Xác minh ngày thanh toán và đối chiếu lại lô trước khi ghi chung trong một giao dịch.
  private Map<String, Object> recordBatch(Identity actor, String value, PaymentBatch command, MultipartFile proof) {
    if (command == null || command.requestId() == null || command.paymentDate() == null
        || command.paymentDate().isBefore(LocalDate.of(2000, 1, 1))
        || command.paymentDate().isAfter(LocalDate.now(ZONE))) {
      throw bad("Vui lòng nhập ngày chuyển khoản hợp lệ, không sau ngày hôm nay.");
    }
    String bankName = proof == null ? batchText(command.bankName(), "Ngân hàng chuyển") : null;
    String reference = proof == null ? batchText(command.reference(), "Mã giao dịch lô") : null;
    BatchSelection selection = command.selection();
    Set<UUID> employeeIds = batchEmployeeIds(selection);

    financeAccess.lock();
    var payrollPeriod = period(month(value), false);
    if (payrollPeriod == null) throw conflict("Chưa có bảng lương.");
    Object periodId = payrollPeriod.get("id");
    UUID batchId = command.requestId();
    // Gửi lại cùng mã lô trả kết quả cũ khi thông tin khớp, tránh ghi thêm bút toán chi lương.
    // [Ghi nhận kết quả trả lương cuối tháng] Mã yêu cầu đã tồn tại thì so nội dung với lô đã ghi. Nếu khớp, trả lại ID lô cũ.
    var recorded = payrollRepository.findPaymentBatch(batchId);
    if (!recorded.isEmpty()) {
      var existing = recorded.get(0);
      if (!periodId.equals(existing.get("payroll_period_id")) || !selection.branchId().equals(existing.get("branch_id"))
          || !command.paymentDate().toString().equals(existing.get("payment_date").toString())
          || !Objects.equals(bankName, existing.get("bank_name")) || !Objects.equals(reference, existing.get("external_reference"))
          || !actor.id().equals(existing.get("created_by"))
          || !employeeIds.equals(new HashSet<>(payrollRepository.findBatchEmployees(batchId)))
          || (proof != null && !sameBatchEvidence(batchId, proof))) {
        throw conflict("Mã yêu cầu đã được dùng cho lô khác. Vui lòng kiểm tra lịch sử thanh toán.");
      }
      return Map.of("batchId", batchId, "count", employeeIds.size());
    }

    var entries = batchEntries(payrollPeriod, selection, employeeIds);
    // BR-81: tổng cần trả của đợt bằng tổng lương cuối cùng của nhân viên được chọn.
    BigDecimal total = entries.stream().map(entry -> (BigDecimal) entry.get("net_amount"))
      .reduce(BigDecimal.ZERO, BigDecimal::add);
    LocalDate paymentDate = command.paymentDate();
    // [Ghi nhận kết quả trả lương cuối tháng] Kiểm tra quỹ đủ tiền cho cả lô và kỳ tài chính mở tại ngày chi trước khi ghi.
    var outflow = prepareOutflow(null, total, paymentDate);
    // [Ghi nhận kết quả trả lương cuối tháng] Lưu đầu lô theo ID yêu cầu, cơ sở, kỳ lương và ngày chuyển thực tế.
    payrollRepository.insertPaymentBatch(batchId, periodId, selection.branchId(), paymentDate, bankName, reference, actor.id());
    var audit = new LinkedHashMap<String, Object>(Map.of("payrollMonth", value, "paymentDate", paymentDate,
      "employeeIds", selection.employeeIds(), "total", total));
    if (proof != null) {
      var stored = storePaymentEvidence(proof);
      // [Ghi nhận kết quả trả lương cuối tháng] Gắn một chứng từ chung cho lô. Các khoản trả từng người tra lại bằng ID lô.
      payrollRepository.insertBatchEvidence(batchId, stored.objectKey(), stored.originalName(), stored.mimeType(),
        stored.byteSize(), stored.sha256());
      audit.put("evidenceName", stored.originalName());
    } else {
      audit.put("bankName", bankName);
      audit.put("reference", reference);
    }
    Timestamp paidAt = Timestamp.from(paymentDate.atStartOfDay(ZONE).toInstant());
    for (var entry : entries) {
      UUID paymentId = UUID.randomUUID();
      BigDecimal amount = (BigDecimal) entry.get("net_amount");
      // [Ghi nhận kết quả trả lương cuối tháng] Lưu mỗi người là đã trả rồi ghi khoản tiền tương ứng ra khỏi quỹ.
      payrollRepository.insertSalaryPayment(paymentId, entry.get("id"), amount, "PAID", paidAt,
        reference, null, actor.id(), batchId + "-" + entry.get("employee_id"), batchId);
      payrollRepository.insertPayrollOutflow(UUID.randomUUID(), outflow.periodId(), paymentDate,
        false, paymentId, actor.id(), outflow.accountId(), selection.branchId(), amount);
    }
    financeAccess.audit(actor, selection.branchId(), batchId, "RECORD_SALARY_PAYMENT_BATCH", null, audit);
    increment(payrollPeriod);
    // [Ghi nhận kết quả trả lương cuối tháng] Trả ID lô và số người đã ghi nhận sau khi lưu hết các khoản thanh toán.
    return Map.of("batchId", batchId, "count", entries.size());
  }

  private boolean sameBatchEvidence(UUID batchId, MultipartFile proof) {
    var evidence = payrollRepository.findBatchEvidence(batchId);
    if (evidence.isEmpty() || ((Number) evidence.get(0).get("byte_size")).longValue() != proof.getSize()) return false;
    try {
      var digest = MessageDigest.getInstance("SHA-256").digest(proof.getBytes());
      return HexFormat.of().formatHex(digest).equals(evidence.get(0).get("sha256"));
    } catch (IOException failure) {
      throw bad("Không đọc được chứng từ lô. Vui lòng chọn lại tệp.");
    } catch (NoSuchAlgorithmException failure) {
      throw new IllegalStateException("SHA-256 unavailable", failure);
    }
  }

  private static String batchText(String value, String label) {
    String result = text(value, label, true);
    if (result.length() > 200) throw bad(label + " chỉ được chứa tối đa 200 ký tự.");
    return result;
  }

  private static Set<UUID> batchEmployeeIds(BatchSelection selection) {
    if (selection == null || selection.branchId() == null || selection.employeeIds() == null
        || selection.employeeIds().isEmpty() || selection.employeeIds().size() > 500) {
      throw bad("Vui lòng chọn cơ sở và từ 1 đến 500 nhân viên để lập lô.");
    }
    var employeeIds = new HashSet<>(selection.employeeIds());
    if (employeeIds.contains(null) || employeeIds.size() != selection.employeeIds().size()) {
      throw bad("Danh sách lô có nhân viên không hợp lệ hoặc bị trùng.");
    }
    return employeeIds;
  }

  // [Ghi nhận kết quả trả lương cuối tháng] Kiểm tra phiên bản, phạm vi cơ sở, trạng thái đã chốt, số còn phải trả và tài khoản của từng người.
  private List<Map<String, Object>> batchEntries(Map<String, Object> payrollPeriod, BatchSelection selection,
      Set<UUID> employeeIds) {
    if (payrollPeriod == null) throw conflict("Chưa có bảng lương.");
    if (selection.version() != ((Number) payrollPeriod.get("version")).longValue()) {
      throw conflict("Bảng lương đã thay đổi. Vui lòng tải lại và đối chiếu danh sách.");
    }
    var entries = payrollRepository.findBatchEntries(payrollPeriod.get("id"), selection.branchId(), selection.employeeIds());
    if (entries.size() != employeeIds.size()) throw bad("Có nhân viên không thuộc bảng lương của cơ sở đã chọn.");
    for (var entry : entries) {
      if (!"CONFIRMED".equals(payrollPeriod.get("status")) && entry.get("submitted_branch_id") == null) {
        throw conflict("Bảng lương chưa được chốt cho " + entry.get("name") + ".");
      }
      if (Boolean.TRUE.equals(entry.get("paid")) || ((BigDecimal) entry.get("net_amount")).signum() <= 0) {
        throw conflict("Không còn khoản lương cần trả cho " + entry.get("name") + ". Vui lòng tải lại.");
      }
      if (List.of("bank_name_snapshot", "bank_account_snapshot", "bank_holder_snapshot").stream()
          .anyMatch(key -> !(entry.get(key) instanceof String field) || field.isBlank())) {
        throw bad("Thiếu thông tin tài khoản nhận lương của " + entry.get("name") + ".");
      }
    }
    return entries;
  }

  private void post(
    Identity actor,
    UUID account,
    UUID id,
    boolean advance,
    BigDecimal amount,
    UUID branch
  ) {
    LocalDate today = LocalDate.now(ZONE);
    var outflow = prepareOutflow(account, amount, today);
    payrollRepository.insertPayrollOutflow(UUID.randomUUID(), outflow.periodId(), today, advance,
      id, actor.id(), outflow.accountId(), branch, amount); // BR-83: paid movements only.
  }

  // [Ghi nhận kết quả trả lương cuối tháng] Kiểm tra quỹ kế toán đang hoạt động, đủ số dư và kỳ tài chính của ngày chi còn mở. Dùng chung cho trả lương và ứng lương.
  private PayrollOutflow prepareOutflow(UUID account, BigDecimal amount, LocalDate bookingDate) {
    var accounts = payrollRepository.lockActiveCentralFund(account);
    if (accounts.isEmpty()) throw bad("Chưa có quỹ kế toán đang hoạt động để ghi nhận chi tiền.");
    UUID accountId = (UUID) accounts.get(0).get("id");
    BigDecimal balance = payrollRepository.accountantFundBalance();
    if (balance.compareTo(amount) < 0) throw conflict(
      "Quỹ " +
        accounts.get(0).get("name") +
        " hiện còn " +
        balance +
        " đ, không đủ cho khoản " +
        amount +
        " đ. Vui lòng kiểm tra lại nguồn tiền hoặc số tiền."
    ); // MSG93.
    financialPeriodService.requireOpen(bookingDate, "ghi nhận chi trả lương");
    var period = payrollRepository.shareFinancialPeriod(bookingDate.withDayOfMonth(1));
    if (!"OPEN".equals(period.get("status"))) throw conflict("Kỳ tài chính của ngày thanh toán đã đóng.");
    return new PayrollOutflow(accountId, period.get("id"));
  }

  public List<Map<String, Object>> export(Identity actor, String value) {
    return export(actor, value, null);
  }

  // [Xuất bảng lương tháng] Lấy bảng lương theo tháng, lọc cơ sở nếu có và chỉ xuất các phần đã được xác nhận.
  public List<Map<String, Object>> export(Identity actor, String value, UUID branch) {
    var result = view(actor, value);
    @SuppressWarnings("unchecked")
    var rows = (List<Map<String, Object>>) result.get("rows");
    if (branch != null) rows = rows.stream().filter(row -> {
      if (branch.equals(row.get("submitted_branch_id"))) return true;
      var components = (List<?>) row.get("components");
      return components.stream().anyMatch(c -> branch.equals(((Map<?, ?>) c).get("branch_id")));
    }).toList();
    if ("CONFIRMED".equals(result.get("status"))) return rows;
    var submitted = rows.stream().filter(row -> row.get("submitted_branch_id") != null).toList();
    if (submitted.isEmpty()) throw conflict(
        "Bảng lương chưa được QLCS chốt và gửi. Vui lòng kiểm tra trước khi xuất để thanh toán."); // MSG89 theo actor đã thống nhất.
    return submitted;
  }
}
