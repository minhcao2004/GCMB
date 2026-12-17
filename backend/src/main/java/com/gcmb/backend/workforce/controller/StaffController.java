/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 26/10/2026
 * Updated: 27/10/2026
 * Description: API quản lý hồ sơ nhân viên và phân công cơ sở (UC-77–82).
 */

package com.gcmb.backend.workforce.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.workforce.dto.StaffDtos.*;
import com.gcmb.backend.workforce.service.StaffService;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({ "/api/v1/head-office/staff", "/api/v1/branch-management/staff" })
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @GetMapping
    // [Xem hồ sơ nhân viên] Chuyển dữ liệu sang StaffService.list và trả kết quả cho FE.
    public Map<String, Object> list(
        @AuthenticationPrincipal Identity actor,
        @RequestParam(defaultValue = "") String q,
        @RequestParam(defaultValue = "") String position,
        @RequestParam(defaultValue = "") String status,
        @RequestParam(required = false) UUID branchId,
        @RequestParam(defaultValue = "false") boolean unassigned,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size
    ) {
        return staffService.list(actor, q, position, status, branchId, unassigned, page, size);
    }

    @GetMapping("/options")
    public Map<String, Object> options(@AuthenticationPrincipal Identity actor) {
        return staffService.options(actor);
    }

    @GetMapping("/{id}")
    // [Xem hồ sơ nhân viên] Chuyển dữ liệu sang StaffService.detail và trả kết quả cho FE.
    public Map<String, Object> detail(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id
    ) {
        return staffService.detail(actor, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    // [Tạo hồ sơ nhân viên] Chuyển dữ liệu sang StaffService.create và trả kết quả cho FE.
    public Map<String, Object> create(
        @AuthenticationPrincipal Identity actor,
        @RequestBody StaffCommand input
    ) {
        return staffService.create(actor, input);
    }

    @PutMapping("/{id}")
    // [Sửa hồ sơ nhân viên] Chuyển dữ liệu sang StaffService.update và trả kết quả cho FE.
    public Map<String, Object> update(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody StaffCommand input
    ) {
        return staffService.update(actor, id, input);
    }

    @PostMapping("/{id}/status")
    // [Đổi trạng thái hồ sơ nhân viên] Chuyển dữ liệu sang StaffService.status và trả kết quả cho FE.
    public Map<String, Object> status(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody StatusCommand input
    ) {
        return staffService.status(actor, id, input);
    }

    @PostMapping("/{id}/branch")
    // [Phân cơ sở và điều chuyển] Chuyển dữ liệu sang StaffService.assign và trả kết quả cho FE.
    public Map<String, Object> assign(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody AssignmentCommand input
    ) {
        return staffService.assign(actor, id, input, false);
    }

    @PostMapping("/{id}/transfers")
    // [Phân cơ sở và điều chuyển] Gọi StaffService.assign với cờ điều chuyển để xử lý hồ sơ đang thuộc cơ sở khác.
    public Map<String, Object> transfer(
        @AuthenticationPrincipal Identity actor,
        @PathVariable UUID id,
        @RequestBody AssignmentCommand input
    ) {
        return staffService.assign(actor, id, input, true);
    }
}
