/** Author: HuyDV. UC-98..101 / BR-95..98/208: cash-only daily closing and accountant reconciliation. */
package com.gcmb.backend.finance.service;

import static com.gcmb.backend.finance.service.FinanceAccess.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.service.RefundEvidenceStorageService;
import com.gcmb.backend.finance.repository.CashClosingRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class CashClosingService {

  private final CashClosingRepository cashClosingRepository;
  private final FinanceAccess financeAccess;
  private final ObjectMapper objectMapper;
  private final RefundEvidenceStorageService refundEvidenceStorageService;
  private final FinancialPeriodService financialPeriodService;

  public CashClosingService(
    CashClosingRepository cashClosingRepository,
    FinanceAccess financeAccess,
    ObjectMapper objectMapper,
    RefundEvidenceStorageService refundEvidenceStorageService,
    FinancialPeriodService financialPeriodService
  ) {
    this.cashClosingRepository = cashClosingRepository;
    this.financeAccess = financeAccess;
    this.objectMapper = objectMapper;
    this.refundEvidenceStorageService = refundEvidenceStorageService;
    this.financialPeriodService = financialPeriodService;
  }

  public record Submit(
    LocalDate date,
    BigDecimal actual,
    String explanation,
    String revision,
    Integer reportVersion
  ) {}

  public record Review(boolean resolved, String conclusion) {}

  public record Remittance(
    LocalDate date,
    BigDecimal amount,
    String reason,
    String reference,
    UUID requestId,
    Boolean fullSweep
  ) {
    public Remittance {
      fullSweep = Boolean.TRUE.equals(fullSweep);
    }

    public Remittance(LocalDate date, BigDecimal amount, String reason, String reference, UUID requestId) {
      this(date, amount, reason, reference, requestId, false);
    }
  }

  private static BigDecimal decimal(Object value) {
    return value == null ? BigDecimal.ZERO : new BigDecimal(value.toString());
  }

  private LocalDate businessDate(LocalDate value) {
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    if (value == null) return today;
    if (value.isAfter(today) || value.getYear() < 2000) throw bad(
      "Ngày chốt quỹ không hợp lệ hoặc ở tương lai."
    );
    return value;
  }

  private UUID drawer(UUID branchId) {
    var accounts = cashClosingRepository.findActiveDrawerAccounts(branchId);
    if (accounts.size() != 1) throw conflict(
      "Cần cấu hình đúng một két tiền mặt đang hoạt động cho cơ sở trước khi chốt quỹ."
    );
    return accounts.get(0);
  }

  private ZoneId zone(UUID branchId) {
    return ZoneId.of(cashClosingRepository.findBranchTimezone(branchId));
  }

  private void checkDate(UUID accountId, LocalDate businessDate) {
    if (cashClosingRepository.hasClosingAfter(accountId, businessDate)) throw conflict(
      "Không được chốt lùi trước ngày đã có báo cáo chốt quỹ mới hơn."
    );
  }

  private void requireOpenPeriod(LocalDate businessDate) {
    financialPeriodService.requireOpen(businessDate, "thay đổi báo cáo hoặc số dư két");
  }

  // Xem trước chốt quỹ tải số đầu ngày, thu chi tiền mặt và số dư kỳ vọng.
  // [Chốt quỹ cuối ngày] Xác định cơ sở và ngày cần chốt, rồi trả số dự kiến, báo cáo hiện có và cảnh báo bàn giao.
  public Map<String, Object> preview(Identity actor, LocalDate value) {
    UUID branchId = financeAccess.branch(actor, false);
    LocalDate businessDate = businessDate(value);
    var result = source(branchId, businessDate);
    java.sql.Date latestClosingDate = cashClosingRepository.findLatestClosingDate(result.get("accountId"));
    result.put(
      "closingBlocked",
      latestClosingDate != null && businessDate.isBefore(latestClosingDate.toLocalDate())
    );
    result.put("lastClosingDate", latestClosingDate == null ? null : latestClosingDate.toString());
    Instant now = Instant.now();
    result.put(
      "currentBalance",
      sourceAt(branchId, now.atZone(zone(branchId)).toLocalDate(), now).get("expected")
    );
    result.put("pendingHandovers", cashClosingRepository.countPendingShiftDiscrepancies(branchId));
    return result;
  }

  // [Chốt quỹ cuối ngày] Chốt mốc truy vấn ở đầu ngày kế tiếp theo múi giờ cơ sở để lấy đủ giao dịch của ngày đang xem.
  private Map<String, Object> source(UUID branchId, LocalDate businessDate) {
    return sourceAt(
      branchId,
      businessDate,
      businessDate.plusDays(1).atStartOfDay(zone(branchId)).toInstant()
    );
  }

  // [Chốt quỹ cuối ngày] Tính tiền đầu ngày và tổng thu chi tiền mặt trước mốc được truyền. Bàn giao ca dùng cùng phép tính với mốc riêng.
  Map<String, Object> sourceAt(UUID branchId, LocalDate businessDate, Instant cutoff) {
    UUID accountId = drawer(branchId);
    ZoneId zone = zone(branchId);
    // BR-95: cash receipts not yet posted to the ledger are included exactly once.
    // V44 receipt movements remain historical; no new report creates a handover.
    // [Chốt quỹ cuối ngày] Đọc giao dịch của két trước mốc tính. Khoản tiền mặt từ booking đã có bút toán được giữ một lần.
    var allMovements = cashClosingRepository.findCashMovementsBefore(
      accountId,
      branchId,
      Timestamp.from(cutoff)
    );
    BigDecimal opening = BigDecimal.ZERO,
      incoming = BigDecimal.ZERO,
      outgoing = BigDecimal.ZERO;
    var movements = new ArrayList<Map<String, Object>>();
    for (var movement : allMovements) {
      BigDecimal amount = decimal(movement.get("amount"));
      LocalDate movementDate = ((Timestamp) movement.get("time")).toInstant().atZone(zone).toLocalDate();
      // [Chốt quỹ cuối ngày] Tách giao dịch trước ngày vào số dư đầu ngày, còn giao dịch trong ngày được cộng vào thu hoặc chi.
      if (movementDate.isBefore(businessDate)) opening = opening.add(amount);
      else {
        movements.add(movement);
        if (amount.signum() > 0) incoming = incoming.add(amount);
        else outgoing = outgoing.subtract(amount);
      }
    }
    var result = new LinkedHashMap<String, Object>();
    result.put("accountId", accountId);
    result.put("date", businessDate.toString());
    result.put("opening", opening);
    result.put("cashIn", incoming);
    result.put("cashOut", outgoing);
    // [Chốt quỹ cuối ngày] Số tiền dự kiến cuối ngày bằng số đầu ngày cộng tiền thu và trừ tiền chi.
    result.put("expected", opening.add(incoming).subtract(outgoing));
    result.put("movements", movements);
    result.put(
      "remitted",
      movements
        .stream()
        .filter(movement -> "REMITTANCE".equals(movement.get("kind")))
        .map(movement -> decimal(movement.get("amount")).negate())
        .reduce(BigDecimal.ZERO, BigDecimal::add)
    );
    result.put(
      "cashExpense",
      movements
        .stream()
        .filter(
          movement ->
            decimal(movement.get("amount")).signum() < 0 &&
            !Set.of("REMITTANCE", "COUNT_VARIANCE").contains(String.valueOf(movement.get("kind")))
        )
        .map(movement -> decimal(movement.get("amount")).negate())
        .reduce(BigDecimal.ZERO, BigDecimal::add)
    );
    result.put(
      "countAdjustment",
      movements
        .stream()
        .filter(movement -> "COUNT_VARIANCE".equals(movement.get("kind")))
        .map(movement -> decimal(movement.get("amount")))
        .reduce(BigDecimal.ZERO, BigDecimal::add)
    );
    result.put(
      "drawerFunding",
      movements
        .stream()
        .filter(movement -> "DRAWER_FUNDING".equals(movement.get("kind")))
        .map(movement -> decimal(movement.get("amount")))
        .reduce(BigDecimal.ZERO, BigDecimal::add)
    );
    result.put(
      "cashReceipts",
      movements
        .stream()
        .filter(
          movement ->
            decimal(movement.get("amount")).signum() > 0 &&
            !Set.of("COUNT_VARIANCE", "DRAWER_FUNDING").contains(String.valueOf(movement.get("kind")))
        )
        .map(movement -> decimal(movement.get("amount")))
        .reduce(BigDecimal.ZERO, BigDecimal::add)
    );
    result.put("scope", "CASH_ONLY");
    // [Chốt quỹ cuối ngày] Tạo mã từ đúng danh sách giao dịch nguồn để so lại lúc quản lý gửi báo cáo.
    result.put("revision", UUID.nameUUIDFromBytes(objectMapper.writeValueAsBytes(allMovements)).toString());
    result.put("existing", cashClosingRepository.findClosingsOn(accountId, businessDate));
    return result;
  }

  public Map<String, Object> remittancePreview(Identity actor, LocalDate sourceDate) {
    UUID branchId = financeAccess.branch(actor, false);
    ZoneId zone = zone(branchId);
    Instant now = Instant.now();
    LocalDate today = now.atZone(zone).toLocalDate();
    LocalDate date = sourceDate == null ? today.minusDays(1) : sourceDate;
    requirePastSourceDate(date, today);
    var amounts = remittanceAmounts(drawer(branchId), branchId, date, zone, now);
    return Map.of(
      "date",
      date.toString(),
      "latestSourceDate",
      today.minusDays(1).toString(),
      "currentBalance",
      amounts.currentBalance(),
      "availableAmount",
      amounts.availableAmount(),
      "currentPeriodClosed",
      cashClosingRepository.isPeriodClosed(today.withDayOfMonth(1))
    );
  }

  private void requirePastSourceDate(LocalDate date, LocalDate today) {
    if (date == null || date.getYear() < 2000 || !date.isBefore(today)) throw bad(
      "Chọn ngày nguồn đã kết thúc. Chỉ có thể nộp từ ngày hôm qua trở về trước."
    );
  }

  private record RemittanceAmounts(BigDecimal currentBalance, BigDecimal availableAmount) {}

  private RemittanceAmounts remittanceAmounts(
    UUID accountId,
    UUID branchId,
    LocalDate sourceDate,
    ZoneId zone,
    Instant now
  ) {
    Instant endOfSourceDay = sourceDate.plusDays(1).atStartOfDay(zone).toInstant();
    BigDecimal balance = BigDecimal.ZERO,
      remaining = BigDecimal.ZERO;
    for (var movement : cashClosingRepository.findCashMovementsBefore(
      accountId,
      branchId,
      Timestamp.from(now)
    )) {
      BigDecimal amount = decimal(movement.get("amount"));
      balance = balance.add(amount);
      // Tiền ra dùng phần còn lại của ngày nguồn trước. Tiền vào sau ngày nguồn không được nộp theo ngày này.
      if (
        amount.signum() < 0 || ((Timestamp) movement.get("time")).toInstant().isBefore(endOfSourceDay)
      ) remaining = remaining.add(amount);
    }
    return new RemittanceAmounts(balance, remaining.min(balance).max(BigDecimal.ZERO));
  }

  @SuppressWarnings("unchecked")
  // [Chốt quỹ cuối ngày] Kiểm tra quyền ghi và kỳ mở, rồi đối chiếu tiền thực đếm với số dự kiến trước khi lưu.
  public Map<String, Object> submit(Identity actor, Submit input, MultipartFile evidence) {
    financeAccess.lock();
    UUID branchId = financeAccess.branch(actor, true);
    LocalDate businessDate = businessDate(input.date());
    requireOpenPeriod(businessDate);
    var preview = source(branchId, businessDate);
    // Đối chiếu phiên bản giao dịch nguồn để báo cáo chốt quỹ khớp với số liệu quản lý vừa xem.
    // [Chốt quỹ cuối ngày] Dừng nếu giao dịch nguồn khác phiên bản FE đã xem. Quản lý cần tải lại số dự kiến.
    if (!Objects.equals(input.revision(), preview.get("revision"))) throw conflict(
      "Giao dịch nguồn đã thay đổi. Vui lòng tải lại và kiểm tra trước khi gửi báo cáo."
    );
    var existing = (List<Map<String, Object>>) preview.get("existing");
    UUID closingId = existing.isEmpty() ? UUID.randomUUID() : (UUID) existing.get(0).get("id");
    int reportVersion = existing.isEmpty() ? 0 : ((Number) existing.get(0).get("report_version")).intValue();
    // [Chốt quỹ cuối ngày] Báo cáo đã gửi chỉ được bổ sung khi kế toán chuyển sang Cần giải trình.
    if (!existing.isEmpty() && !"NEEDS_EXPLANATION".equals(existing.get(0).get("status"))) throw conflict(
      "Ngày này đã gửi báo cáo. Chỉ được bổ sung khi kế toán yêu cầu."
    );
    if (!existing.isEmpty() && !Objects.equals(input.reportVersion(), reportVersion)) throw conflict(
      "Phiên bản báo cáo đã thay đổi. Vui lòng tải lại."
    );
    if (existing.isEmpty()) checkDate((UUID) preview.get("accountId"), businessDate);
    BigDecimal actualClosing = money(input.actual(), "Tiền mặt thực đếm", false);
    BigDecimal expectedClosing = decimal(preview.get("expected"));
    // [Chốt quỹ cuối ngày] Tính chênh lệch bằng thực đếm trừ dự kiến. Chênh lệch khác 0 cần có giải trình.
    BigDecimal variance = actualClosing.subtract(expectedClosing);
    String explanation = text(input.explanation(), "Giải trình chênh lệch", variance.signum() != 0);
    if (decimal(preview.get("opening")).signum() < 0 || expectedClosing.signum() < 0) throw conflict(
      "Số dư tiền mặt âm. Cần kiểm tra giao dịch nguồn trước khi chốt quỹ."
    );
    // [Chốt quỹ cuối ngày] Lần đầu tạo đầu báo cáo theo ngày và két. Lần bổ sung giữ ID báo cáo đang có.
    if (existing.isEmpty()) cashClosingRepository.insertClosing(
      closingId,
      branchId,
      preview.get("accountId"),
      businessDate,
      preview.get("opening"),
      preview.get("cashIn"),
      preview.get("cashOut"),
      expectedClosing,
      actualClosing,
      variance,
      explanation,
      actor.id(),
      objectMapper.writeValueAsString(preview)
    );
    int nextVersion = reportVersion + 1;
    var payload = new LinkedHashMap<String, Object>();
    payload.put("opening_amount", preview.get("opening"));
    payload.put("cash_in", preview.get("cashIn"));
    payload.put("cash_out", preview.get("cashOut"));
    payload.put("expected_closing", expectedClosing);
    payload.put("actual_closing", actualClosing);
    payload.put("variance", variance);
    payload.put("scope", "CASH_ONLY");
    payload.put("explanation", explanation);
    payload.put("source", preview);
    // [Chốt quỹ cuối ngày] Lưu phiên bản mới, cập nhật bản hiện hành thành đã gửi và giữ phiên bản cũ để đối chiếu.
    cashClosingRepository.insertReportRevision(
      closingId,
      nextVersion,
      objectMapper.writeValueAsString(payload),
      actor.id()
    );
    if (reportVersion == 0) cashClosingRepository.insertReport(closingId, nextVersion);
    else cashClosingRepository.updateReportRevision(closingId, nextVersion);
    if (evidence != null && !evidence.isEmpty()) storeEvidence(closingId, nextVersion, evidence);
    financeAccess.audit(
      actor,
      branchId,
      closingId,
      reportVersion == 0 ? "SUBMIT_DAILY_TILL_REPORT" : "RESUBMIT_DAILY_TILL_REPORT",
      null,
      payload
    );
    // [Chốt quỹ cuối ngày] Đọc lại chi tiết đã lưu để Controller trả báo cáo cho FE.
    return detail(actor, closingId);
  }

  private void storeEvidence(UUID closingId, int reportVersion, MultipartFile evidence) {
    var stored = refundEvidenceStorageService.store(evidence, "chot-quy");
    TransactionSynchronizationManager.registerSynchronization(
      new TransactionSynchronization() {
        @Override
        public void afterCompletion(int status) {
          if (status != STATUS_COMMITTED) refundEvidenceStorageService.deleteQuietly(stored.objectKey());
        }
      }
    );
    cashClosingRepository.insertRevisionEvidence(
      closingId,
      reportVersion,
      stored.originalName(),
      stored.mimeType(),
      stored.objectKey()
    );
  }

  @SuppressWarnings("unchecked")
  private void reportRow(Map<String, Object> closing, boolean history) {
    String businessDate = closing.get("business_date").toString();
    var reports = cashClosingRepository.findCurrentReport(closing.get("id"));
    closing.put("report_version", 0);
    if (!reports.isEmpty()) {
      var current = reports.get(0);
      var payload = objectMapper.readValue(current.get("payload").toString(), Map.class);
      closing.putAll(payload);
      // Normalize JSON numbers so review validation also works for small/zero amounts.
      for (String key : List.of(
        "opening_amount",
        "cash_in",
        "cash_out",
        "expected_closing",
        "actual_closing",
        "variance",
        "actual_bank",
        "bank_variance"
      ))
        if (closing.containsKey(key) && closing.get(key) != null) closing.put(key, decimal(closing.get(key)));
      closing.put("report_version", current.get("revision"));
      closing.put("status", current.get("state"));
      closing.put("submitted_at", current.get("submitted_at"));
      closing.put("submittedBy", current.get("username"));
    }
    closing.put("business_date", businessDate);
    if (history) closing.put(
      "versions",
      cashClosingRepository
        .findReportRevisions(closing.get("id"))
        .stream()
        .map(revision -> {
          revision.put("payload", objectMapper.readValue(revision.get("payload").toString(), Map.class));
          return revision;
        })
        .toList()
    );
  }

  // [Chốt quỹ cuối ngày] Quản lý cơ sở xem lịch sử của mình. Kế toán xem các báo cáo đã gửi theo khoảng ngày.
  public List<Map<String, Object>> list(
    Identity actor,
    LocalDate from,
    LocalDate to,
    UUID branchId,
    String status,
    boolean alerts
  ) {
    if ("BRANCH_MANAGER".equals(actor.role())) branchId = financeAccess.branch(actor, false);
    else financeAccess.accountant(actor);
    LocalDate until = to == null ? LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) : to;
    LocalDate start = from == null ? until.withDayOfMonth(1) : from;
    if (start.isAfter(until) || start.plusYears(2).isBefore(until)) throw bad(
      "Khoảng ngày không hợp lệ, tối đa hai năm."
    );
    var closings = cashClosingRepository.findClosings(branchId, start, until, status);
    closings.forEach(closing -> reportRow(closing, false));
    closings.forEach(closing -> {
      closing.remove("source_snapshot");
      closing.remove("source");
    });
    if (alerts) closings.removeIf(closing -> decimal(closing.get("variance")).signum() == 0);
    return closings;
  }

  // [Đối soát quỹ] Kiểm tra quyền kế toán và ngày xem trước khi lấy trạng thái theo cơ sở.
  @Transactional(readOnly = true)
  public List<Map<String, Object>> statuses(Identity actor, LocalDate date, UUID branchId) {
    financeAccess.accountant(actor);
    LocalDate selectedDate = date == null ? LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")) : date;
    if (selectedDate.isAfter(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")))) throw bad(
      "Không thể xem trạng thái báo cáo trong tương lai."
    );
    return cashClosingRepository.findBranchClosingStatuses(selectedDate, branchId);
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> notifications(Identity actor) {
    financeAccess.accountant(actor);
    return cashClosingRepository.findNotifications(actor.id());
  }

  @Transactional(readOnly = true)
  public long countUnreconciled(Identity actor, LocalDate from, LocalDate to, UUID branchId) {
    financeAccess.accountant(actor);
    if (from.isAfter(to) || from.plusYears(2).isBefore(to)) throw bad(
      "Khoảng ngày không hợp lệ, tối đa hai năm."
    );
    return cashClosingRepository.countUnreconciled(from, to, branchId);
  }

  // [Chốt quỹ cuối ngày] Đọc theo ID và kiểm tra quyền cơ sở, rồi ghép giao dịch nguồn, kết quả duyệt và chứng từ.
  public Map<String, Object> detail(Identity actor, UUID closingId) {
    var rows = cashClosingRepository.findClosing(closingId);
    if (rows.isEmpty()) throw bad("Không tìm thấy báo cáo chốt quỹ.");
    var closing = rows.get(0);
    if ("BRANCH_MANAGER".equals(actor.role())) {
      if (
        !Objects.equals(closing.get("branch_id"), financeAccess.branch(actor, false))
      ) throw new com.gcmb.backend.auth.exception.AuthFailure(
        403,
        "form",
        "Bạn không có quyền xem bản chốt quỹ này."
      );
    } else financeAccess.accountant(actor);
    closing.put("source", objectMapper.readValue(closing.remove("source_snapshot").toString(), Map.class));
    reportRow(closing, true);
    closing.put("reviews", cashClosingRepository.findReviews(closingId));
    closing.put("evidence", cashClosingRepository.findEvidenceNames(closingId));
    closing.put("legacyHandover", cashClosingRepository.findLegacyHandover(closingId));
    return closing;
  }

  // HuyDV: old report snapshots also contain bank data; only cash changes invalidate a cash closing.
  private String cashFingerprint(Map<?, ?> source) {
    var movements = new ArrayList<Object>();
    if (source.get("movements") instanceof List<?> rows) for (Object value : rows) {
      var movement = (Map<?, ?>) value;
      // PostgreSQL jsonb reorders object keys; compare cash fields in a fixed order.
      movements.add(
        Arrays.asList(
          movement.get("id"),
          movement.get("kind"),
          movement.get("time"),
          decimal(movement.get("amount")).stripTrailingZeros(),
          movement.get("description")
        )
      );
    }
    return objectMapper.writeValueAsString(
      List.of(
        decimal(source.get("opening")).stripTrailingZeros(),
        decimal(source.get("cashIn")).stripTrailingZeros(),
        decimal(source.get("cashOut")).stripTrailingZeros(),
        decimal(source.get("expected")).stripTrailingZeros(),
        movements
      )
    );
  }

  // [Đối soát quỹ] Chỉ xác nhận sau khi xử lý chênh lệch và kiểm tra giao dịch nguồn vẫn khớp với bản đã gửi.
  public Map<String, Object> reconcile(Identity actor, UUID closingId, Review input) {
    financeAccess.accountant(actor);
    financeAccess.lock();
    var current = detail(actor, closingId);
    if (!"SUBMITTED".equals(current.get("status"))) throw conflict(
      "Chỉ được đối soát báo cáo đang chờ kế toán."
    );
    LocalDate businessDate = LocalDate.parse((String) current.get("business_date"));
    requireOpenPeriod(businessDate);
    if (!input.resolved()) throw bad(
      "Chưa thể xác nhận đã đối soát vì chênh lệch chưa được giải quyết. Vui lòng kiểm tra và ghi nhận kết luận xử lý."
    );
    if (((Number) current.get("report_version")).intValue() > 0) {
      var snapshot = (Map<?, ?>) current.get("source");
      var latestSource = source((UUID) current.get("branch_id"), businessDate);
      if (!Objects.equals(cashFingerprint(snapshot), cashFingerprint(latestSource))) throw conflict(
        "Có giao dịch phát sinh sau khi gửi báo cáo. Vui lòng trả lại để QLCS cập nhật trước khi đối soát."
      );
    }
    String conclusion = text(input.conclusion(), "Kết luận đối soát", false);
    if (decimal(current.get("variance")).signum() != 0) text(
      (String) current.get("explanation"),
      "Giải trình chênh lệch",
      true
    );
    if (((Number) current.get("report_version")).intValue() > 0) cashClosingRepository.updateReportState(
      closingId,
      "RECONCILED"
    );
    cashClosingRepository.insertReconciliation(closingId, actor.id(), "RECONCILED", conclusion);
    cashClosingRepository.markClosingReconciled(closingId);
    financeAccess.audit(
      actor,
      (UUID) current.get("branch_id"),
      closingId,
      "RECONCILE_DAILY_TILL_REPORT",
      current,
      Map.of("conclusion", conclusion)
    );
    return detail(actor, closingId);
  }

  // [Đối soát quỹ] Trả báo cáo cho quản lý cơ sở bổ sung giải trình và gửi phiên bản mới trên cùng ID.
  public Map<String, Object> returnReport(Identity actor, UUID closingId, Review input) {
    financeAccess.accountant(actor);
    financeAccess.lock();
    var current = detail(actor, closingId);
    if (!"SUBMITTED".equals(current.get("status"))) throw conflict(
      "Chỉ được trả lại báo cáo đang chờ đối soát."
    );
    requireOpenPeriod(LocalDate.parse((String) current.get("business_date")));
    String note = text(input.conclusion(), "Nội dung cần bổ sung", false);
    if (((Number) current.get("report_version")).intValue() == 0) {
      var payload = new LinkedHashMap<String, Object>();
      for (String key : List.of(
        "opening_amount",
        "cash_in",
        "cash_out",
        "expected_closing",
        "actual_closing",
        "variance",
        "explanation",
        "source"
      ))
        payload.put(key, current.get(key));
      cashClosingRepository.insertLegacyFirstRevision(
        closingId,
        objectMapper.writeValueAsString(payload),
        current.get("submitted_by")
      );
      cashClosingRepository.insertReport(closingId, 1);
    }
    // [Chốt quỹ cuối ngày] Chuyển báo cáo sang Cần giải trình và lưu nhận xét để quản lý bổ sung trên cùng ID.
    cashClosingRepository.updateReportState(closingId, "NEEDS_EXPLANATION");
    cashClosingRepository.insertReconciliation(closingId, actor.id(), "NEEDS_EXPLANATION", note);
    financeAccess.audit(
      actor,
      (UUID) current.get("branch_id"),
      closingId,
      "RETURN_DAILY_TILL_REPORT",
      current,
      Map.of("note", note)
    );
    return detail(actor, closingId);
  }

  // BR-241: khoản nộp rời két được ghi là dòng tiền ra, giảm số dư két.
  // [Nộp tiền khỏi két] Kiểm tra kỳ tài chính và số tiền được phép nộp trước khi ghi.
  public Map<String, Object> remit(Identity actor, Remittance input) {
    financeAccess.lock();
    UUID branchId = financeAccess.branch(actor, true);
    ZoneId zone = zone(branchId);
    Instant now = Instant.now();
    LocalDate today = now.atZone(zone).toLocalDate();
    LocalDate sourceDate = input.date();
    if (input.requestId() == null) throw bad("Thiếu mã xác nhận khoản nộp tiền.");
    var duplicates = cashClosingRepository.findRemittanceByIdempotencyKey(input.requestId());
    if (!duplicates.isEmpty()) {
      var existing = duplicates.get(0);
      LocalDate savedSourceDate =
        existing.get("source_business_date") instanceof java.sql.Date savedDate
          ? savedDate.toLocalDate()
          : ((Timestamp) existing.get("occurred_at")).toInstant().atZone(zone).toLocalDate();
      if (
        !Objects.equals(existing.get("branch_id"), branchId) ||
        decimal(existing.get("amount")).compareTo(decimal(input.amount())) != 0 ||
        !Objects.equals(savedSourceDate, sourceDate) ||
        !Objects.equals(
          existing.get("reason"),
          text(input.reason(), "Nội dung nộp tiền / người nhận", true)
        ) ||
        !Objects.equals(existing.get("reference"), text(input.reference(), "Mã chứng từ", false))
      ) throw conflict("Mã xác nhận đã được dùng cho khoản nộp khác.");
      if (input.fullSweep() && !Boolean.TRUE.equals(existing.get("full_sweep"))) throw conflict(
        "Khoản nộp đã ghi nhận trước đó không phải lần nộp hết két."
      );
      return existing;
    }
    requirePastSourceDate(sourceDate, today);
    financialPeriodService.requireOpen(today, "ghi nhận khoản nộp tiền khỏi két");
    UUID accountId = drawer(branchId);
    BigDecimal amount = money(input.amount(), "Số tiền nộp khỏi két", true);
    var amounts = remittanceAmounts(accountId, branchId, sourceDate, zone, now);
    BigDecimal balance = amounts.currentBalance();
    if (input.fullSweep() && amount.compareTo(balance) != 0) throw conflict(
      "Số dư két đã thay đổi. Vui lòng tải lại trước khi xác nhận nộp hết tiền."
    );
    if (amount.compareTo(amounts.availableAmount()) > 0) throw conflict(
      "Số tiền nộp vượt số tiền còn lại từ ngày nguồn. Vui lòng tải lại số dư két."
    );
    String reason = text(input.reason(), "Nội dung nộp tiền / người nhận", true);
    String reference = text(input.reference(), "Mã chứng từ", false);
    if (reference.length() > 200) throw bad("Mã chứng từ tối đa 200 ký tự.");
    UUID remittanceId = UUID.randomUUID();
    Timestamp occurredAt = Timestamp.from(now);
    // [Nộp tiền khỏi két] Ghi khoản nộp theo thời điểm tiền rời két và lưu riêng ngày nguồn dùng để đối chiếu.
    cashClosingRepository.insertRemittance(
      remittanceId,
      accountId,
      branchId,
      sourceDate,
      occurredAt,
      amount,
      reason,
      reference,
      actor.id(),
      input.requestId(),
      balance,
      amount.compareTo(balance) == 0
    );
    financeAccess.audit(
      actor,
      branchId,
      remittanceId,
      "RECORD_DRAWER_REMITTANCE",
      null,
      Map.of(
        "amount",
        amount,
        "reason",
        reason,
        "sourceDate",
        sourceDate.toString(),
        "occurredAt",
        now.toString()
      )
    );
    return cashClosingRepository.getRemittance(remittanceId);
  }

  public Map<String, Object> evidence(Identity actor, UUID closingId, int reportVersion) {
    detail(actor, closingId);
    var rows =
      reportVersion == 0
        ? cashClosingRepository.findOriginalEvidence(closingId)
        : cashClosingRepository.findRevisionEvidence(closingId, reportVersion);
    if (rows.isEmpty()) throw bad("Không tìm thấy minh chứng.");
    var evidence = rows.get(0);
    try {
      evidence.put("bytes", refundEvidenceStorageService.read((String) evidence.get("object_key")));
    } catch (java.io.IOException exception) {
      throw conflict("Không thể đọc minh chứng. Vui lòng thử lại.");
    }
    return evidence;
  }
}
