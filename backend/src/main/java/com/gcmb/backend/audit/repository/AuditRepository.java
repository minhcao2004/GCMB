/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 12/10/2026
 * Description: Truy vấn nhật ký theo ngày, người thực hiện, đối tượng, hành động và cơ sở.
 */
package com.gcmb.backend.audit.repository;

import com.gcmb.backend.audit.dto.AuditDtos.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import com.gcmb.backend.audit.service.AuditSnapshots;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AuditRepository {

    private final JdbcTemplate jdbcTemplate;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String FROM = """
            FROM gcmb.audit_event a
            LEFT JOIN gcmb.user_account actor ON actor.id=a.actor_id
            LEFT JOIN gcmb.employee employee ON employee.user_id=actor.id
            LEFT JOIN gcmb.branch b ON b.id=a.branch_id
            LEFT JOIN gcmb.user_account target ON target.id=a.entity_id AND a.entity_type='USER_ACCOUNT'
            LEFT JOIN gcmb.employee target_employee ON target_employee.user_id=target.id
            LEFT JOIN gcmb.booking booking ON booking.id=a.entity_id AND a.entity_type='BOOKING'
            LEFT JOIN gcmb.employee payroll_employee ON payroll_employee.id=a.entity_id AND a.entity_type='FINANCE'
                AND a.action IN ('SET_BRANCH_HOURLY_PAY','SUBMIT_BRANCH_PAYROLL')
            """;
    private static final String SELECT = """
            SELECT a.id,a.created_at,a.action,a.entity_type,a.entity_id,a.reason,
                COALESCE(employee.full_name,actor.username,'Hệ thống') AS actor_name,
                actor.username AS actor_username,
                COALESCE(NULLIF(a.after_data->>'contact_name',''),NULLIF(a.before_data->>'contact_name',''),
                    NULLIF(booking.contact_name,''),NULLIF(a.after_data->>'fullName',''),NULLIF(a.before_data->>'fullName',''),
                    NULLIF(a.after_data->>'name',''),NULLIF(a.before_data->>'name',''),target_employee.full_name,
                    a.after_data->>'username',a.before_data->>'username',target.username,
                    CASE WHEN payroll_employee.id IS NOT NULL THEN concat_ws(' · ',payroll_employee.code,payroll_employee.full_name) END,
                    NULLIF(a.after_data->>'code',''),NULLIF(a.before_data->>'code',''),
                    CASE WHEN a.action IN ('CLOSE_EMPLOYEE_MONTHLY_ATTENDANCE','CLOSE_MONTHLY_ATTENDANCE')
                        AND a.after_data->>'month' ~ '^[0-9]{4}-[0-9]{2}$'
                        THEN 'Bảng công tháng ' || substring(a.after_data->>'month',6,2) || '/' || substring(a.after_data->>'month',1,4) END,
                    CASE WHEN a.action IN ('SHIFT_CASH_DISPATCHED','SHIFT_CASH_RECEIVED','SHIFT_CASH_RESOLVED')
                        AND a.after_data->>'shift_number' IS NOT NULL
                        THEN 'Bàn giao tiền mặt Ca ' || (a.after_data->>'shift_number')
                            || COALESCE(' · ' || (a.after_data->>'business_date'),'') END,
                    CASE a.entity_type WHEN 'FINANCE' THEN 'Hồ sơ tài chính'
                        WHEN 'ATTENDANCE' THEN 'Bản ghi chấm công' WHEN 'SCHEDULED_SHIFT' THEN 'Ca làm việc'
                        WHEN 'REPORT' THEN 'Báo cáo' ELSE 'Không có thông tin tên đối tượng' END) AS entity_name,
                COALESCE(b.name,'Toàn chuỗi') AS branch_name
            """;

    public AuditRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    private static AuditEntry entry(ResultSet resultSet, int row) throws SQLException {
        return new AuditEntry(
            resultSet.getObject("id", UUID.class),
            resultSet.getTimestamp("created_at").toInstant(),
            resultSet.getString("actor_name"),
            resultSet.getString("actor_username"),
            resultSet.getString("action"),
            resultSet.getString("entity_type"),
            resultSet.getObject("entity_id", UUID.class),
            resultSet.getString("entity_name"),
            resultSet.getString("branch_name"),
            resultSet.getString("reason")
        );
    }

    // [Xem nhật ký hoạt động] Đọc lịch sử theo bộ lọc, thứ tự và phân trang.
    public AuditPage list(
        String q,
        String action,
        UUID branchId,
        LocalDate from,
        LocalDate to,
        int page,
        int size
    ) {
        StringBuilder where = new StringBuilder(
            """
                WHERE strpos(gcmb.search_fold(concat_ws(' ',employee.full_name,actor.username,
                    target.username,target_employee.full_name,booking.contact_name,payroll_employee.code,payroll_employee.full_name,CAST(a.entity_id AS text),
                    a.after_data->>'fullName',a.before_data->>'fullName',a.after_data->>'contact_name',a.before_data->>'contact_name',
                    a.after_data->>'username',a.after_data->>'code',a.after_data->>'name',a.before_data->>'code',a.before_data->>'name')),gcmb.search_fold(?))>0
                """
        );
        List<Object> args = new ArrayList<>();
        args.add(q);
        if (!action.isEmpty()) {
            where.append(" AND a.action=?");
            args.add(action);
        }
        if (branchId != null) {
            where.append(" AND a.branch_id=?");
            args.add(branchId);
        }
        // Khoảng ngày theo giờ Việt Nam, gồm toàn bộ ngày kết thúc.
        if (from != null) {
            where.append(" AND a.created_at>=?");
            args.add(Timestamp.from(from.atStartOfDay(ZONE).toInstant()));
        }
        if (to != null) {
            where.append(" AND a.created_at<?");
            args.add(Timestamp.from(to.plusDays(1).atStartOfDay(ZONE).toInstant()));
        }
        long total = jdbcTemplate.queryForObject(
            "SELECT count(*) " + FROM + where,
            Long.class,
            args.toArray()
        );
        args.add(size);
        args.add((long) page * size);
        List<AuditEntry> items = jdbcTemplate.query(
            SELECT + FROM + where + " ORDER BY a.created_at DESC,a.id DESC LIMIT ? OFFSET ?",
            AuditRepository::entry,
            args.toArray()
        );
        return new AuditPage(items, total, page, size);
    }

    public List<String> actions() {
        return jdbcTemplate.queryForList(
            "SELECT DISTINCT action FROM gcmb.audit_event ORDER BY action",
            String.class
        );
    }

    public AuditDetail detail(UUID id) {
        // The additional snapshots pass through an allowlist before being returned.
        String snapshots = """
                ,a.before_data::text AS before_values,a.after_data::text AS after_values,
                COALESCE(a.after_data->>'actorRole',(SELECT r.code FROM gcmb.role r WHERE r.id=actor.role_id)) AS actor_role,
                a.before_data->>'username' AS before_username,
                a.before_data->>'role' AS before_role,
                a.before_data->>'branchName' AS before_branch,
                a.before_data->>'status' AS before_status,
                a.after_data->>'username' AS after_username,
                a.after_data->>'role' AS after_role,
                a.after_data->>'branchName' AS after_branch,
                a.after_data->>'status' AS after_status,
                a.before_data->>'fullName' AS before_name,
                a.before_data->>'email' AS before_email,
                a.before_data->>'phone' AS before_phone,
                a.after_data->>'fullName' AS after_name,
                a.after_data->>'email' AS after_email,
                a.after_data->>'phone' AS after_phone
                """;
        List<AuditDetail> result = jdbcTemplate.query(
            SELECT + snapshots + FROM + " WHERE a.id=?",
            (resultSet, row) ->
                new AuditDetail(
                    entry(resultSet, row),
                    new Snapshot(
                        resultSet.getString("before_username"),
                        resultSet.getString("before_role"),
                        resultSet.getString("before_branch"),
                        resultSet.getString("before_status"),
                        resultSet.getString("before_name"),
                        resultSet.getString("before_email"),
                        resultSet.getString("before_phone")
                    ),
                    new Snapshot(
                        resultSet.getString("after_username"),
                        resultSet.getString("after_role"),
                        resultSet.getString("after_branch"),
                        resultSet.getString("after_status"),
                        resultSet.getString("after_name"),
                        resultSet.getString("after_email"),
                        resultSet.getString("after_phone")
                    ),
                    AuditSnapshots.read(resultSet.getString("before_values")),
                    AuditSnapshots.read(resultSet.getString("after_values")),
                    resultSet.getString("actor_role")
                ),
            id
        );
        return result.isEmpty() ? null : result.get(0);
    }
}
