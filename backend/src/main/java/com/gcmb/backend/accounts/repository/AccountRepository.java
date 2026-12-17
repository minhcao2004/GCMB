/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 12/10/2026
 * Description: Truy vấn tài khoản và dữ liệu lựa chọn; lưu tài khoản, liên kết hồ sơ nhân viên và ghi nhật ký thao tác bằng JDBC.
 */

package com.gcmb.backend.accounts.repository;

import com.gcmb.backend.accounts.dto.AccountDtos.*;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

    private final JdbcTemplate jdbcTemplate;

    public AccountRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // HuyDV / UC-04/06: chỉ một tài khoản QLCC chưa thu hồi; không giới hạn kế toán.
    public boolean headOfficeAvailable(String role, UUID except) {
        if (!"HEAD_OFFICE_MANAGER".equals(role)) return true;
        jdbcTemplate.execute("SELECT pg_advisory_xact_lock(1300261013)");
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
            SELECT NOT EXISTS(SELECT 1 FROM gcmb.user_account u JOIN gcmb.role r ON r.id=u.role_id
              WHERE r.code='HEAD_OFFICE_MANAGER' AND u.status<>'REVOKED'
                AND (CAST(? AS uuid) IS NULL OR u.id<>?))
            """, Boolean.class, except, except));
    }

    private static final String JOINS = """
        FROM gcmb.user_account u JOIN gcmb.role r ON r.id=u.role_id
        LEFT JOIN gcmb.employee e ON e.user_id=u.id
        LEFT JOIN gcmb.employee_assignment a ON a.employee_id=e.id AND a.valid_from<=CURRENT_TIMESTAMP
          AND (a.valid_to IS NULL OR a.valid_to>CURRENT_TIMESTAMP)
        LEFT JOIN gcmb.branch b ON b.id=COALESCE(u.branch_id,a.branch_id)
        """;
    private static final String BRANCH =
        "CASE WHEN r.code IN ('HEAD_OFFICE_MANAGER','ACCOUNTANT') THEN NULL ELSE b.id END";
    private static final String SELECT =
        "SELECT u.id, COALESCE(e.full_name,u.username) AS employee_name, e.code AS employee_code, " +
        "u.username,u.email,r.code AS role," +
        BRANCH +
        " AS branch_id, CASE WHEN r.code IN ('HEAD_OFFICE_MANAGER','ACCOUNTANT') THEN 'Toàn chuỗi' ELSE " +
        "COALESCE(CASE WHEN r.code='BRANCH_MANAGER' THEN " +
        "(SELECT string_agg(mb.name, ', ' ORDER BY mb.name,mb.id) FROM gcmb.branch_manager_assignment ma " +
        "JOIN gcmb.branch mb ON mb.id=ma.branch_id WHERE ma.user_id=u.id) ELSE b.name END,'Chưa phân công') END AS branch_name,u.status, " +
        "ARRAY(SELECT ma.branch_id FROM gcmb.branch_manager_assignment ma WHERE ma.user_id=u.id ORDER BY ma.branch_id) AS managed_branch_ids " +
        JOINS;

    private static AccountView row(java.sql.ResultSet resultSet, int rowNumber) throws java.sql.SQLException {
        return new AccountView(
            resultSet.getObject("id", UUID.class),
            resultSet.getString("employee_name"),
            resultSet.getString("employee_code"),
            resultSet.getString("username"),
            resultSet.getString("email"),
            resultSet.getString("role"),
            resultSet.getObject("branch_id", UUID.class),
            resultSet.getString("branch_name"),
            resultSet.getString("status"),
            java.util.Arrays.asList((UUID[]) resultSet.getArray("managed_branch_ids").getArray())
        );
    }

    // [Xem tài khoản] Truy vấn tài khoản theo bộ lọc và phạm vi cơ sở.
    public AccountPage list(String q, String role, UUID branch, String status, int page, int size) {
        String where =
            " WHERE (strpos(gcmb.search_fold(u.username || ' ' || u.email || ' ' || " +
            "COALESCE(e.full_name,'')),gcmb.search_fold(?))>0) AND (?='' OR r.code=?) AND (?='' OR u.status=?)";
        var args = new java.util.ArrayList<Object>(List.of(q, role, role, status, status));
        if (branch != null) {
            where +=
                " AND (CASE WHEN r.code='BRANCH_MANAGER' THEN EXISTS(SELECT 1 FROM gcmb.branch_manager_assignment ma WHERE ma.user_id=u.id AND ma.branch_id=?) ELSE " +
                BRANCH +
                "=? END)";
            args.add(branch);
            args.add(branch);
        }
        long total = Objects.requireNonNull(
            jdbcTemplate.queryForObject("SELECT count(*) " + JOINS + where, Long.class, args.toArray()),
            "Account count query returned null"
        );
        args.add(size);
        args.add((long) page * size);
        return new AccountPage(
            jdbcTemplate.query(
                SELECT + where + " ORDER BY u.created_at DESC,u.id LIMIT ? OFFSET ?",
                AccountRepository::row,
                args.toArray()
            ),
            total,
            page,
            size
        );
    }

    public AccountView find(UUID id) {
        return jdbcTemplate.queryForObject(SELECT + " WHERE u.id=?", AccountRepository::row, id);
    }

    public Options options() {
        return new Options(
            jdbcTemplate.query(
                EMPLOYEE_OPTIONS +
                    " WHERE e.status='ACTIVE' AND e.user_id IS NULL ORDER BY e.full_name,e.id",
                AccountRepository::employeeOption
            ),
            jdbcTemplate.query("SELECT code,name FROM gcmb.role ORDER BY name", (resultSet, rowNumber) ->
                new Option(resultSet.getString(1), resultSet.getString(2))
            ),
            jdbcTemplate.query(
                "SELECT id,name FROM gcmb.branch WHERE status='ACTIVE' ORDER BY name",
                (resultSet, rowNumber) -> new Option(resultSet.getString(1), resultSet.getString(2))
            )
        );
    }

    // UC-04/05/07, BR-132, BR-177: xác minh cơ sở từ phân công server, không tin bộ lọc client.
    public boolean manages(UUID actor, UUID branch, boolean writing) {
        if (writing) jdbcTemplate.execute("SELECT pg_advisory_xact_lock(1300261013)");
        return !jdbcTemplate
            .queryForList(
                """
            SELECT u.id FROM gcmb.user_account u
            JOIN gcmb.role r ON r.id=u.role_id AND r.code='BRANCH_MANAGER'
            JOIN gcmb.branch_manager_assignment ma ON ma.user_id=u.id
            JOIN gcmb.branch b ON b.id=ma.branch_id
            WHERE u.id=? AND u.status='ACTIVE' AND b.id=?
              AND (b.status='ACTIVE' OR (?=false AND b.status='SUSPENDED'))
            """ + (writing ? " FOR SHARE OF u,b,ma" : ""),
                UUID.class,
                actor,
                branch,
                writing
            )
            .isEmpty();
    }

    public boolean employeeInBranch(UUID employee, UUID branch) {
        return Boolean.TRUE.equals(
            jdbcTemplate.queryForObject(
                """
            SELECT EXISTS(SELECT 1 FROM gcmb.employee_assignment a WHERE a.employee_id=? AND a.branch_id=?
                AND a.valid_from<=CURRENT_TIMESTAMP AND (a.valid_to IS NULL OR a.valid_to>CURRENT_TIMESTAMP))
            """,
                Boolean.class,
                employee,
                branch
            )
        );
    }

    public Options branchOptions(UUID branch) {
        return new Options(
            jdbcTemplate.query(
                EMPLOYEE_OPTIONS +
                    " WHERE e.status='ACTIVE' AND e.user_id IS NULL AND e.position='RECEPTIONIST' AND b.id=? ORDER BY e.full_name,e.id",
                AccountRepository::employeeOption,
                branch
            ),
            List.of(new Option("RECEPTIONIST", "Lễ tân")),
            jdbcTemplate.query(
                "SELECT id,name FROM gcmb.branch WHERE id=?",
                (resultSet, rowNumber) -> new Option(resultSet.getString(1), resultSet.getString(2)),
                branch
            )
        );
    }

    // BR-131, UC-07: không mở lại tài khoản của nhân viên đã ngừng hoạt động.
    public boolean canReactivate(UUID id) {
        return Boolean.TRUE.equals(
            jdbcTemplate.queryForObject(
                """
            SELECT EXISTS(SELECT 1 FROM gcmb.employee WHERE user_id=? AND status='ACTIVE')
            """,
                Boolean.class,
                id
            )
        );
    }

    public boolean lockAvailableEmployee(UUID id) {
        jdbcTemplate.execute("SELECT pg_advisory_xact_lock(1300261013)");
        return !jdbcTemplate
            .query(
                "SELECT id FROM gcmb.employee WHERE id=? AND status='ACTIVE' AND user_id IS NULL FOR UPDATE",
                (resultSet, rowNumber) -> resultSet.getObject("id", UUID.class),
                id
            )
            .isEmpty();
    }

    // Gợi ý từ hồ sơ cho form UC-04; service kiểm tra email, vai trò và cơ sở do quản lý xác nhận.
    private static final String EMPLOYEE_OPTIONS = """
        SELECT e.id,e.full_name,e.code,e.position,e.contact_email,b.id AS branch_id,b.name AS branch_name
        FROM gcmb.employee e LEFT JOIN LATERAL (
          SELECT branch_id FROM gcmb.employee_assignment WHERE employee_id=e.id
            AND valid_from<=clock_timestamp() AND (valid_to IS NULL OR valid_to>clock_timestamp())
          ORDER BY valid_from DESC LIMIT 1
        ) a ON true LEFT JOIN gcmb.branch b ON b.id=a.branch_id
        """;

    private static EmployeeOption employeeOption(java.sql.ResultSet resultSet, int rowNumber)
        throws java.sql.SQLException {
        return new EmployeeOption(
            resultSet.getObject("id", UUID.class),
            resultSet.getString("full_name"),
            resultSet.getString("code"),
            resultSet.getString("position"),
            resultSet.getString("contact_email"),
            resultSet.getObject("branch_id", UUID.class),
            resultSet.getString("branch_name")
        );
    }

    public EmployeeOption employeeProfile(UUID id) {
        return jdbcTemplate.queryForObject(
            EMPLOYEE_OPTIONS + " WHERE e.id=?",
            AccountRepository::employeeOption,
            id
        );
    }

    public UUID roleId(String code) {
        var ids = jdbcTemplate.query(
            "SELECT id FROM gcmb.role WHERE code=?",
            (resultSet, rowNumber) -> resultSet.getObject("id", UUID.class),
            code
        );
        return ids.isEmpty() ? null : ids.get(0);
    }

    public boolean activeBranch(UUID branch) {
        return !jdbcTemplate
            .query(
                "SELECT id FROM gcmb.branch WHERE id=? AND status='ACTIVE' FOR SHARE",
                (resultSet, rowNumber) -> resultSet.getObject("id", UUID.class),
                branch
            )
            .isEmpty();
    }

    public String branchName(UUID branch) {
        var names = jdbcTemplate.queryForList("SELECT name FROM gcmb.branch WHERE id=?", String.class, branch);
        return names.isEmpty() ? "đã chọn" : names.get(0);
    }

    public boolean exists(String column, String value) {
        if (!List.of("username", "email").contains(column)) {
            throw new IllegalArgumentException();
        }
        return (
            Objects.requireNonNull(
                jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM gcmb.user_account WHERE lower(" + column + ")=lower(?)",
                    Integer.class,
                    value
                ),
                "Account existence count query returned null"
            ) > 0
        );
    }

    // UC-77/79, mở rộng BR-134 theo yêu cầu: email được giữ cho cả hồ sơ và tài khoản liên kết.
    public boolean emailReserved(String email, UUID employee, UUID user) {
        return Boolean.TRUE.equals(
            jdbcTemplate.queryForObject(
                """
            SELECT EXISTS(SELECT 1 FROM gcmb.employee e
              WHERE lower(btrim(e.contact_email))=lower(?) AND e.id IS DISTINCT FROM CAST(? AS uuid)
                AND (e.user_id IS NULL OR e.user_id IS DISTINCT FROM CAST(? AS uuid)))
            OR EXISTS(SELECT 1 FROM gcmb.user_account u
              WHERE lower(btrim(u.email))=lower(?) AND u.id IS DISTINCT FROM CAST(? AS uuid)
                AND NOT EXISTS(SELECT 1 FROM gcmb.employee own WHERE own.id=? AND own.user_id=u.id))
            """,
                Boolean.class,
                email,
                employee,
                user,
                email,
                user,
                employee
            )
        );
    }

    // SĐT nhân viên nằm tại employee, không so với SĐT khách booking hoặc SĐT cơ sở.
    public boolean staffPhoneTaken(String phone, UUID employee, UUID user) {
        return Boolean.TRUE.equals(
            jdbcTemplate.queryForObject(
                """
            SELECT EXISTS(SELECT 1 FROM gcmb.employee e WHERE btrim(e.phone)=?
              AND e.id IS DISTINCT FROM CAST(? AS uuid)
              AND (e.user_id IS NULL OR e.user_id IS DISTINCT FROM CAST(? AS uuid)))
            """,
                Boolean.class,
                phone,
                employee,
                user
            )
        );
    }

    // [Tạo tài khoản] Lưu tài khoản và trả ID để Service đọc hồ sơ vừa tạo.
    public UUID insert(
        CreateAccount request,
        String username,
        String email,
        String hash,
        UUID role,
        UUID actor
    ) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update(
            "INSERT INTO gcmb.user_account(id,username,email,password_hash,role_id,branch_id,status,failed_login_count) VALUES (?,?,?,?,?,?,'ACTIVE',0)",
            id,
            username,
            email,
            hash,
            role,
            request.branchId()
        );
        jdbcTemplate.update("UPDATE gcmb.employee SET user_id=? WHERE id=?", id, request.employeeId());
        jdbcTemplate.update(
            """
                INSERT INTO gcmb.audit_event(actor_id,branch_id,action,entity_type,entity_id,after_data)
                SELECT ?,u.branch_id,'CREATE_USER_ACCOUNT','USER_ACCOUNT',u.id,
                    jsonb_build_object('username',u.username,'email',u.email,'role',r.code,'status',u.status,
                        'actorRole',(SELECT ar.code FROM gcmb.user_account au JOIN gcmb.role ar ON ar.id=au.role_id WHERE au.id=?))
                FROM gcmb.user_account u JOIN gcmb.role r ON r.id=u.role_id WHERE u.id=?
                """,
            actor,
            actor,
            id
        );
        return id;
    }
}
