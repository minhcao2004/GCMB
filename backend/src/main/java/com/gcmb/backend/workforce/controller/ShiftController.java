/**
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: UC-83–86, API lịch ca đúng vai trò và cơ sở trong phiên.
 */
package com.gcmb.backend.workforce.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.workforce.dto.ShiftDtos.*;
import com.gcmb.backend.workforce.service.ShiftService;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
public class ShiftController {

    private final ShiftService shiftService;

    public ShiftController(ShiftService shiftService) {
        this.shiftService = shiftService;
    }

    @GetMapping({ "/api/v1/branch-management/shifts", "/api/v1/reception/shifts" })
    public Map<String, Object> weekly(
        @AuthenticationPrincipal Identity actor,
        @RequestParam(required = false) LocalDate week
    ) {
        // [Xem lịch ca] GET theo tuần, trả dữ liệu lịch của cơ sở.
        return shiftService.weekly(actor, week);
    }

    @PutMapping("/api/v1/branch-management/shifts/availability")
    public Map<String, Object> publish(
        @AuthenticationPrincipal Identity actor,
        @RequestBody Availability input
    ) {
        // [Mở ca đăng ký] PUT các thay đổi do quản lý gửi, trả lịch sau khi lưu.
        return shiftService.publish(actor, input);
    }

    // API Đăng ký ca nhận danh tính lễ tân từ phiên. Kết quả Service trả về là lịch tuần để FE vẽ lại.
    @PostMapping("/api/v1/reception/shifts/{id}/register")
    public Map<String, Object> register(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id
    ) {
        // [Đăng ký ca] Nhận ID ca và người đăng nhập để tự xếp ca nếu hợp lệ.
        return shiftService.register(actor, id);
    }

    public record EmptyAssignment(UUID employeeId) {}

    @PostMapping("/api/v1/branch-management/shifts/{id}/assign")
    public Map<String, Object> assignEmpty(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody EmptyAssignment input
    ) {
        // [Cập nhật lịch ca] Nhận ID ca và người cần thêm.
        return shiftService.assignEmpty(actor, id, input.employeeId());
    }

    @PostMapping("/api/v1/branch-management/shifts/assignments/{id}/replacement")
    public Map<String, Object> replace(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody Replacement input
    ) {
        // [Cập nhật lịch ca] Nhận ID phân công cũ để xác định đúng người cần thay.
        return shiftService.replace(actor, id, input);
    }
}
