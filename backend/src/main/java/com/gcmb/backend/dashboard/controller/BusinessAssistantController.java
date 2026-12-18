package com.gcmb.backend.dashboard.controller;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.dashboard.service.BusinessAssistantService;
import java.util.*;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/head-office/business-assistant")
public class BusinessAssistantController {
  private final BusinessAssistantService service;
  public BusinessAssistantController(BusinessAssistantService service) { this.service = service; }

  // [AI-01] GET /context -> overview() -> Context.snapshot(): lấy dữ liệu nền và cờ configured, chưa gọi Gemini.
  @GetMapping("/context")
  public ResponseEntity<Map<String, Object>> context(@AuthenticationPrincipal Identity actor,
      @RequestParam String month, @RequestParam(required = false) UUID branchId) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.overview(actor, month, branchId));
  }

  // [AI-03] Request đã qua Security/CSRF; actor lấy từ phiên đăng nhập, không nhận danh tính từ JSON câu hỏi.
  @PostMapping("/chat")
  // [AI-04] Chuyển Question sang Service.chat() để kiểm tra đầu vào, lấy dữ liệu và điều phối Gemini.
  public ResponseEntity<Map<String, Object>> chat(@AuthenticationPrincipal Identity actor,
      @RequestBody BusinessAssistantService.Question input) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.chat(actor, input));
  }
}
