/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 10/10/2026
 * Description: Chứa thông tin công khai trả về khi yêu cầu mã khôi phục.
 */

package com.gcmb.backend.auth.dto;

// Challenge gắn với email dùng cho bước xác nhận đặt lại mật khẩu.
public record Recovery(String challenge, String email, String message) {}
