/** Author: HuyDV. UC-91..97: endpoint kế toán; không gọi chuyển tiền ngân hàng. */
package com.gcmb.backend.workforce.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.workforce.service.PayrollExport;
import com.gcmb.backend.workforce.service.PayrollService;
import com.gcmb.backend.workforce.service.PayrollService.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1")
public class PayrollController {

  private final PayrollService payrollService;

  @GetMapping("/branch-management/payroll/employees")
  public List<Map<String, Object>> branchEmployees(@AuthenticationPrincipal Identity actor) {
    return payrollService.branchEmployees(actor);
  }

  @GetMapping("/branch-management/payroll/hourly-rates")
  public Map<String, BigDecimal> branchHourlyRate(
      @AuthenticationPrincipal Identity actor,
      @RequestParam UUID employeeId,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate effectiveFrom) {
    return payrollService.branchHourlyRate(actor, employeeId, effectiveFrom);
  }

  @PostMapping("/branch-management/payroll/hourly-rates")
  // [Thiết lập đơn giá giờ] Nhận đơn giá từ người quản lý cơ sở rồi chuyển sang PayrollService.
  public void branchHourly(@AuthenticationPrincipal Identity actor, @RequestBody Hourly input) {
    payrollService.branchHourly(actor, input);
  }

  @GetMapping("/branch-management/payroll/{month}/employees")
  public List<Map<String, Object>> settlementEmployees(@AuthenticationPrincipal Identity actor,
      @PathVariable String month) {
    return payrollService.settlementEmployees(actor, month);
  }

  @GetMapping("/branch-management/payroll/{month}/history")
  public List<Map<String, Object>> branchHistory(@AuthenticationPrincipal Identity actor,
      @PathVariable String month) {
    return payrollService.branchHistory(actor, month);
  }

  @GetMapping("/branch-management/payroll/{month}/summary")
  public List<Map<String, Object>> branchSummary(@AuthenticationPrincipal Identity actor,
      @PathVariable String month) {
    // [Tính lương tháng] Lấy tháng và danh tính quản lý để trả tổng hợp lương của đúng cơ sở.
    return payrollService.branchSummary(actor, month);
  }

  @PostMapping("/branch-management/payroll/bank-details")
  public void branchBank(@AuthenticationPrincipal Identity actor, @RequestBody BankDetails input) {
    payrollService.branchBank(actor, input);
  }

  @PostMapping("/branch-management/payroll/{month}/{action:preview|submit}")
  public Map<String, Object> branchSettlement(@AuthenticationPrincipal Identity actor,
      @PathVariable String month, @PathVariable String action, @RequestBody BranchSettlement input) {
    // [Xác nhận bảng lương tháng] Cùng một hàm xử lý xem trước và gửi. Chỉ đường dẫn submit bật chế độ ghi dữ liệu.
    return payrollService.branchSettlement(actor, month, input, "submit".equals(action));
  }

  public PayrollController(PayrollService payrollService) {
    this.payrollService = payrollService;
  }

  @PostMapping("/accounting/payroll/{month}/preview")
  public Map<String, Object> preview(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @RequestBody Calculate input
  ) {
    return payrollService.preview(actor, month, input);
  }

  @GetMapping("/accounting/payroll/options")
  public Map<String, Object> options(@AuthenticationPrincipal Identity actor) {
    // [Xem bảng lương tháng] Trả danh sách cơ sở và nhân viên để FE lọc bảng và chọn người ghi nhận ứng.
    return payrollService.options(actor);
  }

  @PostMapping("/accounting/payroll/settings")
  public void setting(@AuthenticationPrincipal Identity actor, @RequestBody Setting input) {
    payrollService.setting(actor, input);
  }

  @PostMapping("/accounting/payroll/hourly-rates")
  public void hourly(@AuthenticationPrincipal Identity actor, @RequestBody Hourly input) {
    payrollService.hourly(actor, input);
  }

  @PostMapping("/accounting/payroll/calendar")
  public void calendar(
    @AuthenticationPrincipal Identity actor,
    @RequestBody PayrollService.Calendar input
  ) {
    payrollService.calendar(actor, input);
  }

  @GetMapping("/accounting/payroll/{month}")
  public Map<String, Object> view(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month
  ) {
    // [Xem bảng lương tháng] Gửi tháng sang Service rồi trả danh sách lương, chi tiết và kết quả trả về dưới dạng JSON.
    return payrollService.view(actor, month);
  }

  @PostMapping("/accounting/payroll/{month}/calculate")
  public Map<String, Object> calculate(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @RequestBody Calculate input
  ) {
    return payrollService.calculate(actor, month, input);
  }

  @PostMapping("/accounting/payroll/{month}/adjust")
  public Map<String, Object> adjust(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @RequestBody Adjustment input
  ) {
    return payrollService.adjust(actor, month, input);
  }

  @PostMapping("/accounting/payroll/{month}/confirm")
  public Map<String, Object> confirm(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @RequestBody Confirm input
  ) {
    return payrollService.confirm(actor, month, input);
  }

  @GetMapping("/accounting/payroll/{month}/available/{employee}")
  public Map<String, Object> available(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @PathVariable UUID employee
  ) {
    // [Ghi nhận trả tiền ứng lương] Dùng tháng và ID nhân viên trên URL để trả hạn mức tạm ứng.
    return payrollService.advanceDetails(actor, month, employee);
  }

  @PostMapping("/accounting/payroll/{month}/advance")
  public Map<String, Object> advance(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @RequestBody Pay input
  ) {
    // [Ghi nhận trả tiền ứng lương] Chuyển thông tin khoản ứng sang Service để kiểm tra hạn mức và ghi nhận thực chi.
    return payrollService.advance(actor, month, input);
  }

  @PostMapping(value="/accounting/payroll/{month}/payments", consumes=MediaType.APPLICATION_JSON_VALUE)
  public Map<String, Object> pay(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @RequestBody Payments input
  ) {
    // [Ghi nhận kết quả trả lương cuối tháng] Nhận kết quả trả theo từng người ở dạng JSON.
    return payrollService.pay(actor, month, input);
  }

  @PostMapping(value="/accounting/payroll/{month}/payments", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, Object> payWithEvidence(@AuthenticationPrincipal Identity actor,
      @PathVariable String month, @RequestPart Payments command, MultipartHttpServletRequest request) {
    // [Ghi nhận kết quả trả lương cuối tháng] Tách dữ liệu kết quả và danh sách tệp minh chứng, rồi chuyển cả hai sang Service.
    return payrollService.pay(actor, month, command, request.getFileMap());
  }

  @GetMapping("/accounting/payroll/payment-history")
  public ResponseEntity<List<Map<String, Object>>> paymentHistory(@AuthenticationPrincipal Identity actor,
      @RequestParam String month, @RequestParam(required = false) UUID branchId) {
    // [Ghi nhận kết quả trả lương cuối tháng] Trả lịch sử theo tháng thanh toán, có thể lọc cơ sở. FE dùng lại sau khi ghi nhận chi.
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(payrollService.paymentHistory(actor, month, branchId));
  }

  @PostMapping(value="/accounting/payroll/{month}/payment-batches", consumes=MediaType.APPLICATION_JSON_VALUE)
  public Map<String, Object> payBatch(@AuthenticationPrincipal Identity actor,
      @PathVariable String month, @RequestBody PaymentBatch command) {
    // [Ghi nhận kết quả trả lương cuối tháng] Giữ đường nhận dữ liệu JSON cho lô có ngân hàng và mã giao dịch.
    return payrollService.payBatch(actor, month, command);
  }

  @PostMapping(value="/accounting/payroll/{month}/payment-batches", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String, Object> payBatchWithEvidence(@AuthenticationPrincipal Identity actor,
      @PathVariable String month, @RequestPart PaymentBatch command, @RequestPart MultipartFile proof) {
    // [Ghi nhận kết quả trả lương cuối tháng] Nhận thông tin lô và một tệp chứng từ chung của lô đã chuyển khoản.
    return payrollService.payBatchWithEvidence(actor, month, command, proof);
  }

  @PostMapping("/accounting/payroll/{month}/payment-batches/export")
  public ResponseEntity<byte[]> exportBatch(@AuthenticationPrincipal Identity actor,
      @PathVariable String month, @RequestBody BatchSelection selection) {
    // [Xuất bảng lương tháng] Lấy đúng danh sách được chọn sau khi kiểm tra điều kiện và tạo tệp Excel người nhận.
    byte[] workbook = PayrollExport.batchXlsx(month, payrollService.exportBatchRecipients(actor, month, selection));
    return payrollWorkbook(workbook, "salary-transfer-" + month + ".xlsx");
  }

  @GetMapping("/accounting/payroll/payments/{id}/evidence")
  public ResponseEntity<byte[]> paymentEvidence(@AuthenticationPrincipal Identity actor, @PathVariable UUID id) {
    return evidenceResponse(payrollService.paymentEvidence(actor, id));
  }

  @GetMapping("/accounting/payroll/payment-batches/{id}/evidence")
  public ResponseEntity<byte[]> batchEvidence(@AuthenticationPrincipal Identity actor, @PathVariable UUID id) {
    return evidenceResponse(payrollService.batchEvidence(actor, id));
  }

  private ResponseEntity<byte[]> evidenceResponse(Map<String, Object> file) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore())
      .header("X-Content-Type-Options", "nosniff")
      .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
        .filename((String) file.get("original_name"), StandardCharsets.UTF_8).build().toString())
      .contentType(MediaType.parseMediaType((String) file.get("mime_type")))
      .body((byte[]) file.get("bytes"));
  }

  @GetMapping("/accounting/payroll/{month}/export")
  public ResponseEntity<byte[]> export(
    @AuthenticationPrincipal Identity actor,
    @PathVariable String month,
    @RequestParam(required = false) UUID branchId
  ) {
    // [Xuất bảng lương tháng] Đọc dữ liệu theo tháng và cơ sở, tạo bộ byte XLSX rồi trả về trình duyệt.
    return payrollWorkbook(PayrollExport.xlsx(payrollService.export(actor, month, branchId)), "payroll-" + month + ".xlsx");
  }

  // [Xuất bảng lương tháng] Đặt kiểu tệp và tên tải xuống cho phản hồi Excel.
  private ResponseEntity<byte[]> payrollWorkbook(byte[] workbook, String filename) {
    return ResponseEntity.ok()
      .cacheControl(CacheControl.noStore())
      .header("Content-Disposition", "attachment; filename=" + filename)
      .contentType(
        MediaType.parseMediaType(
          "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
      )
      .body(workbook);
  }
}
