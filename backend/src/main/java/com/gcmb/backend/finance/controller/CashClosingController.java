/** Author: HuyDV. UC-98..101: API chốt quỹ, xem minh chứng và đối soát. */
package com.gcmb.backend.finance.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.service.CashClosingService;
import com.gcmb.backend.finance.service.CashClosingService.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class CashClosingController {

  private final CashClosingService cashClosingService;

  public CashClosingController(CashClosingService cashClosingService) {
    this.cashClosingService = cashClosingService;
  }

  @GetMapping("/api/v1/branch-management/cash-closing/preview")
  public Map<String, Object> preview(
    @AuthenticationPrincipal Identity actor,
    @RequestParam(required = false) LocalDate date
  ) {
    // [Chốt quỹ cuối ngày] Nhận ngày trên FE và dùng danh tính quản lý để lấy số liệu xem trước của đúng cơ sở.
    return cashClosingService.preview(actor, date);
  }

  @PostMapping(
    value = "/api/v1/branch-management/cash-closing",
    consumes = MediaType.MULTIPART_FORM_DATA_VALUE
  )
  public Map<String, Object> submit(
    @AuthenticationPrincipal Identity actor,
    @RequestPart Submit command,
    @RequestPart(required = false) MultipartFile evidence
  ) {
    // [Chốt quỹ cuối ngày] Nhận JSON của báo cáo và tệp minh chứng từ form, rồi trả chi tiết đã lưu.
    return cashClosingService.submit(actor, command, evidence);
  }

  @GetMapping({ "/api/v1/branch-management/cash-closing", "/api/v1/accounting/cash-closing" })
  public List<Map<String, Object>> list(
    @AuthenticationPrincipal Identity actor,
    @RequestParam(required = false) LocalDate from,
    @RequestParam(required = false) LocalDate to,
    @RequestParam(required = false) UUID branchId,
    @RequestParam(required = false) String status,
    @RequestParam(defaultValue = "false") boolean alerts
  ) {
    // [Chốt quỹ cuối ngày] Trả lịch sử theo khoảng ngày và trạng thái. Service xác định phạm vi cơ sở theo tài khoản.
    return cashClosingService.list(actor, from, to, branchId, status, alerts);
  }

  // [Đối soát quỹ] Trả trạng thái báo cáo của các cơ sở theo ngày kinh doanh, kể cả cơ sở chưa gửi.
  @GetMapping("/api/v1/accounting/cash-closing/statuses")
  public List<Map<String, Object>> statuses(
    @AuthenticationPrincipal Identity actor,
    @RequestParam(required = false) LocalDate date,
    @RequestParam(required = false) UUID branchId
  ) {
    return cashClosingService.statuses(actor, date, branchId);
  }

  // [Đối soát quỹ] Trả thông báo gửi báo cáo cho tài khoản kế toán đang đăng nhập.
  @GetMapping("/api/v1/accounting/cash-closing/notifications")
  public List<Map<String, Object>> notifications(@AuthenticationPrincipal Identity actor) {
    return cashClosingService.notifications(actor);
  }
//xử lý phần Đối soát chốt quỹ
  @GetMapping("/api/v1/accounting/cash-closing/unreconciled-count")
  public Map<String, Long> unreconciledCount(
    @AuthenticationPrincipal Identity actor,
    @RequestParam LocalDate from,
    @RequestParam LocalDate to,
    @RequestParam(required = false) UUID branchId
  ) {
    return Map.of("count", cashClosingService.countUnreconciled(actor, from, to, branchId));
  }

  @GetMapping({ "/api/v1/branch-management/cash-closing/{id}", "/api/v1/accounting/cash-closing/{id}" })
  public Map<String, Object> detail(@AuthenticationPrincipal Identity actor, @PathVariable UUID id) {
    // [Chốt quỹ cuối ngày] Nhận ID và trả bản báo cáo kèm giải trình, chứng từ và thông tin đối soát.
    return cashClosingService.detail(actor, id);
  }

  @GetMapping("/api/v1/branch-management/cash-closing/remittances/preview")
  public Map<String, Object> remittancePreview(
    @AuthenticationPrincipal Identity actor,
    @RequestParam(required = false) LocalDate date
  ) {
    // [Nộp tiền khỏi két] Trả số có thể nộp theo ngày nguồn mà quản lý chọn.
    return cashClosingService.remittancePreview(actor, date);
  }

  @PostMapping("/api/v1/branch-management/cash-closing/remittances")
  public Map<String, Object> remit(@AuthenticationPrincipal Identity actor, @RequestBody Remittance body) {
    // [Nộp tiền khỏi két] Gửi lệnh nộp sang Service để kiểm tra và ghi dòng tiền ra.
    return cashClosingService.remit(actor, body);
  }

  // [Đối soát quỹ] Gửi yêu cầu bổ sung giải trình cho báo cáo chốt quỹ theo ID.
  @PostMapping("/api/v1/accounting/cash-closing/{id}/return")
  public Map<String, Object> returnReport(
    @AuthenticationPrincipal Identity actor,
    @PathVariable UUID id,
    @RequestBody Review body
  ) {
    // [Chốt quỹ cuối ngày] Chuyển yêu cầu bổ sung của kế toán sang Service để quản lý có thể gửi lại báo cáo.
    return cashClosingService.returnReport(actor, id, body);
  }

  @PostMapping("/api/v1/accounting/cash-closing/{id}/reconcile")
  public Map<String, Object> reconcile(
    @AuthenticationPrincipal Identity actor,
    @PathVariable UUID id,
    @RequestBody Review body
  ) {
    return cashClosingService.reconcile(actor, id, body);
  }

  @GetMapping({
    "/api/v1/branch-management/cash-closing/{id}/evidence",
    "/api/v1/accounting/cash-closing/{id}/evidence",
  })
  public ResponseEntity<byte[]> evidence(
    @AuthenticationPrincipal Identity actor,
    @PathVariable UUID id,
    @RequestParam(defaultValue = "0") int revision
  ) {
    var value = cashClosingService.evidence(actor, id, revision);
    return ResponseEntity.ok()
      .cacheControl(CacheControl.noStore())
      .contentType(MediaType.parseMediaType((String) value.get("mime_type")))
      .header("X-Content-Type-Options", "nosniff")
      .header(
        "Content-Disposition",
        ContentDisposition.attachment()
          .filename((String) value.get("original_name"), java.nio.charset.StandardCharsets.UTF_8)
          .build()
          .toString()
      )
      .body((byte[]) value.get("bytes"));
  }
}
