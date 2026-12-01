/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 10/10/2026
 * Description: Đọc cookie phiên đăng nhập và thiết lập thông tin xác thực trong Spring Security.
 */

package com.gcmb.backend.auth.security;

import com.gcmb.backend.auth.dto.Identity;

import com.gcmb.backend.auth.service.AuthService;
import com.gcmb.backend.auth.exception.AuthFailure;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class SessionFilter extends OncePerRequestFilter {

    private final AuthService authService;

    // Dùng service để xác thực token trên từng request được bảo vệ.
    public SessionFilter(AuthService authService) {
        this.authService = authService;
    }

    // Lấy token phiên từ cookie mà không đưa token vào URL hoặc log.
    public static String token(HttpServletRequest request) {
        if (request.getCookies() != null) for (var cookie : request.getCookies())
            if ("GCMB_SESSION".equals(cookie.getName())) return cookie.getValue();
        return null;
    }

    // Nạp danh tính và quyền vào SecurityContext trước khi request tới controller.
    @Override
    protected void doFilterInternal(
        HttpServletRequest request,
        HttpServletResponse response,
        FilterChain chain
    ) throws ServletException, IOException {
        try {
            Identity identity = authService.authenticate(token(request));
            // Xác thực phạm vi cơ sở theo từng request để các tab quản lý có thể làm việc ở các cơ sở khác nhau.
            String branch = request.getHeader("X-GCMB-Branch-Id");
            if (
                identity != null &&
                "BRANCH_MANAGER".equals(identity.role()) &&
                branch != null &&
                request.getServletPath().startsWith("/api/v1/branch-management/")
            ) {
                identity = authService.forBranch(identity, branch);
            }
            // BR-177; MSG43: cho đọc và đổi cơ sở/đăng xuất, chặn mọi ghi nghiệp vụ tại cơ sở tạm ngừng.
            boolean writing = !List.of("GET", "HEAD", "OPTIONS").contains(request.getMethod());
            if (
                identity != null &&
                identity.readOnly() &&
                writing &&
                !request.getServletPath().startsWith("/api/v1/auth/") &&
                !request.getServletPath().equals("/api/v1/account/profile")
            ) {
                response.setStatus(403);
                response.setContentType("application/json;charset=UTF-8");
                response
                    .getWriter()
                    .write(
                        "{\"message\":\"Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.\"}"
                    );
                return;
            }
            if (identity != null) SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                    identity,
                    null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + identity.role()))
                )
            );
        } catch (AuthFailure e) {
            response.setStatus(e.status());
            response.setContentType("application/json;charset=UTF-8");
            response
                .getWriter()
                .write(
                    "{\"message\":\"Cơ sở đang chọn không hợp lệ hoặc bạn không còn quyền quản lý. Vui lòng chọn lại cơ sở.\"}"
                );
            return;
        } catch (Exception e) {
            response.setStatus(503);
            response.setContentType("application/json;charset=UTF-8");
            response
                .getWriter()
                .write("{\"message\":\"Không thể kiểm tra phiên đăng nhập. Vui lòng thử lại\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
