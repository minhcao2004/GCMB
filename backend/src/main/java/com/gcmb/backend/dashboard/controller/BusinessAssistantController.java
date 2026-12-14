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

  // Khi mở trợ lý, frontend lấy số liệu nền và cờ configured để quyết định bật nút gửi.
  @GetMapping("/context")
  public ResponseEntity<Map<String, Object>> context(@AuthenticationPrincipal Identity actor,
      @RequestParam String month, @RequestParam(required = false) UUID branchId) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.overview(actor, month, branchId));
  }

  // POST của frontend đi vào đây. Spring lấy actor từ phiên và chuyển JSON câu hỏi thành record Question.
  @PostMapping("/chat")
  // [Hỏi trợ lý AI] Nhận câu hỏi cùng danh tính trong phiên rồi chuyển sang BusinessAssistantService.
  public ResponseEntity<Map<String, Object>> chat(@AuthenticationPrincipal Identity actor,
      @RequestBody BusinessAssistantService.Question input) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.chat(actor, input));
  }
}
