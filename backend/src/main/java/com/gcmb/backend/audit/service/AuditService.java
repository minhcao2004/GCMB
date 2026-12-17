/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 12/10/2026
 * Description: Kiểm tra bộ lọc và cung cấp nhật ký hệ thống chỉ đọc.
 */
package com.gcmb.backend.audit.service;

import com.gcmb.backend.audit.dto.AuditDtos.*;
import com.gcmb.backend.audit.repository.AuditRepository;
import com.gcmb.backend.auth.exception.AuthFailure;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuditService {

    private final AuditRepository auditRepository;

    public AuditService(AuditRepository auditRepository) {
        this.auditRepository = auditRepository;
    }

    // Nhật ký thao tác lọc sự kiện theo điều kiện tra cứu và phân trang kết quả.
    // [Xem nhật ký hoạt động] Chuẩn hóa bộ lọc ngày và phân trang trước khi đọc nhật ký.
    public AuditPage list(
        String q,
        String action,
        UUID branchId,
        LocalDate from,
        LocalDate to,
        int page,
        int size
    ) {
        if (page < 0 || size < 1 || size > 100 || q.length() > 200 || action.length() > 60) {
            throw new AuthFailure(400, "form", "Bộ lọc hoặc phân trang không hợp lệ");
        }
        // BR-163; MSG106.
        if (from != null && to != null && from.isAfter(to)) {
            throw new AuthFailure(
                400,
                "form",
                "Ngày bắt đầu lọc phải bằng hoặc trước ngày kết thúc lọc."
            );
        }
        if (to != null && to.getYear() > 9999) {
            throw new AuthFailure(400, "form", "Ngày kết thúc không hợp lệ");
        }
        return auditRepository.list(q.trim(), action, branchId, from, to, page, size);
    }

    public List<String> actions() {
        return auditRepository.actions();
    }

    // Chi tiết nhật ký tải một sự kiện để xem thông tin và dữ liệu ghi nhận của thao tác.
    // [Xem nhật ký hoạt động] Đọc chi tiết theo ID để FE hiển thị thay đổi của bản ghi đã chọn.
    public AuditDetail detail(UUID id) {
        AuditDetail detail = auditRepository.detail(id);
        if (detail == null) {
            throw new AuthFailure(404, "form", "Không tìm thấy nhật ký");
        }
        return detail;
    }
}
