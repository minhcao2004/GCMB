/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Kiểm chứng truy vấn audit và snapshot trên PostgreSQL kiểm thử riêng.
 */
package com.gcmb.backend.audit.repository;

import com.gcmb.backend.audit.service.AuditService;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
@EnabledIfSystemProperty(named = "gcmb.audit.test.url",
    matches = "jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/gcmb_ut_audit")
class AuditRepositoryPostgresTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR = UUID.fromString("378fd8e4-d86b-11ef-9cd2-0242ac120002");
    private static final UUID EVENT = UUID.fromString("16079df4-2b0f-33bd-a3a3-8e99cb65eef3");
    private static final UUID ENTITY = UUID.fromString("10000000-0000-0000-0000-000000000004");
    private static final LocalDate DAY = LocalDate.of(2026, 11, 27);
    private Connection connection;
    private JdbcTemplate jdbc;
    private AuditService service;

    @BeforeEach
    void prepareIsolatedTables() throws Exception {
        connection = DriverManager.getConnection(System.getProperty("gcmb.audit.test.url"),
            System.getProperty("gcmb.audit.test.user", "ut_runner"), "");
        connection.setAutoCommit(false);
        jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
        jdbc.execute("CREATE SCHEMA gcmb");
        jdbc.execute("CREATE TABLE gcmb.role(id uuid PRIMARY KEY, code text)");
        jdbc.execute("CREATE TABLE gcmb.user_account(id uuid PRIMARY KEY, username text, role_id uuid)");
        jdbc.execute("CREATE TABLE gcmb.employee(id uuid PRIMARY KEY, user_id uuid, full_name text, code text)");
        jdbc.execute("CREATE TABLE gcmb.branch(id uuid PRIMARY KEY, name text)");
        jdbc.execute("CREATE TABLE gcmb.booking(id uuid PRIMARY KEY, contact_name text)");
        jdbc.execute("""
            CREATE TABLE gcmb.audit_event(id uuid PRIMARY KEY, created_at timestamptz,
                actor_id uuid, branch_id uuid, action text, entity_type text, entity_id uuid,
                reason text, before_data jsonb, after_data jsonb)
            """);
        try (var migration = getClass().getResourceAsStream("/db/migration/V81__incident_room_block_and_search.sql")) {
            assertNotNull(migration);
            String sql = new String(migration.readAllBytes(), StandardCharsets.UTF_8);
            jdbc.execute(sql.substring(0, sql.indexOf("ALTER TABLE")));
        }
        jdbc.update("INSERT INTO gcmb.branch VALUES (?,?)", BRANCH, "Hoa Bằng");
        jdbc.update("INSERT INTO gcmb.user_account VALUES (?, ?, null)", ACTOR, "qlcc");
        jdbc.update("INSERT INTO gcmb.employee VALUES (?, ?, ?, ?)", ACTOR, ACTOR, "Phạm Hoàng Long", "NV-QLCC");
        service = new AuditService(new AuditRepository(jdbc));
    }

    @AfterEach
    void rollbackTables() throws Exception {
        if (connection != null) {
            try {
                connection.rollback();
            } finally {
                connection.close();
            }
        }
    }

    private void event(String action, String type, String before, String after, UUID actor, UUID branch) {
        jdbc.update("""
            INSERT INTO gcmb.audit_event VALUES (?, '2026-11-27T12:00:00Z', ?, ?, ?, ?, ?,
                'Cập nhật thông tin phục vụ khách', CAST(? AS jsonb), CAST(? AS jsonb))
            """, EVENT, actor, branch, action, type, ENTITY, before, after);
    }

    static Stream<Arguments> projections() {
        return Stream.of(
            Arguments.of("ALM-001", "UPDATE_ROOM", "ROOM", "{\"name\":\"Phòng Queen Hoa Bằng\"}", "Phạm Hoàng Long", "qlcc", "Phòng Queen Hoa Bằng", "Hoa Bằng"),
            Arguments.of("ALM-002", "UPDATE_ROOM", "ROOM", "{\"name\":\"Phòng Queen Hoa Bằng\"}", "Hệ thống", null, "Phòng Queen Hoa Bằng", "Hoa Bằng"),
            Arguments.of("ALM-003", "UPDATE_ROOM", "ROOM", "{\"name\":\"Phòng Queen Hoa Bằng\"}", "Phạm Hoàng Long", "qlcc", "Phòng Queen Hoa Bằng", "Hoa Bằng"),
            Arguments.of("ALM-004", "UPDATE_ROOM", "ROOM", "{\"name\":\"Phòng Queen Hoa Bằng\"}", "qlcc", "qlcc", "Phòng Queen Hoa Bằng", "Hoa Bằng"),
            Arguments.of("ALM-005", "UPDATE_ROOM", "ROOM", "{\"name\":\"Phòng Queen Hoa Bằng\"}", "Phạm Hoàng Long", "qlcc", "Phòng Queen Hoa Bằng", "Toàn chuỗi"),
            Arguments.of("ALM-006", "UPDATE_BOOKING", "BOOKING", "{\"contact_name\":\"Nguyễn Minh An\"}", "Phạm Hoàng Long", "qlcc", "Nguyễn Minh An", "Hoa Bằng"),
            Arguments.of("ALM-007", "UPDATE_USER_ACCOUNT", "USER_ACCOUNT", "{\"fullName\":\"Bùi Lan Hân\",\"password\":\"secret\",\"token\":\"private\"}", "Phạm Hoàng Long", "qlcc", "Bùi Lan Hân", "Hoa Bằng"),
            Arguments.of("ALM-008", "UPDATE_ROOM", "ROOM", "{}", "Phạm Hoàng Long", "qlcc", "Không có thông tin tên đối tượng", "Hoa Bằng")
        );
    }

    @ParameterizedTest(name = "{0} | actual SQL projection")
    @MethodSource("projections")
    void projectsAuditMetadata(String id, String action, String type, String after, String name,
            String username, String entityName, String branchName) {
        if (id.equals("ALM-004")) jdbc.update("DELETE FROM gcmb.employee");
        UUID actor = id.equals("ALM-002") ? null : ACTOR;
        UUID branch = id.equals("ALM-005") ? null : BRANCH;
        String before = id.equals("ALM-006") ? "{\"contact_name\":\"Nguyễn Minh\"}" : "{}";
        event(action, type, before, after, actor, branch);

        var page = service.list("", action, branch, DAY, DAY, 0, 10);

        assertEquals(1, page.total());
        assertEquals(0, page.page());
        assertEquals(10, page.size());
        assertEquals(1, page.items().size());
        var item = page.items().get(0);
        assertAll(
            () -> assertEquals(EVENT, item.id()),
            () -> assertEquals(java.time.Instant.parse("2026-11-27T12:00:00Z"), item.createdAt()),
            () -> assertEquals(name, item.actorName()),
            () -> assertEquals(username, item.actorUsername()),
            () -> assertEquals(action, item.action()),
            () -> assertEquals(type, item.entityType()),
            () -> assertEquals(ENTITY, item.entityId()),
            () -> assertEquals(entityName, item.entityName()),
            () -> assertEquals(branchName, item.branchName()),
            () -> assertEquals("Cập nhật thông tin phục vụ khách", item.reason())
        );
        if (id.equals("ALM-007")) {
            assertEquals(Map.of("fullName", "Bùi Lan Hân"), service.detail(EVENT).afterValues());
        }
    }

    @Test
    @DisplayName("ALM-009 | trims and folds the actor search")
    void findsActorIgnoringCaseAndOuterWhitespace() {
        event("UPDATE_ROOM", "ROOM", "{}", "{\"name\":\"Phòng Queen\"}", ACTOR, BRANCH);
        var page = service.list("  PHẠM HOÀNG LONG  ", "UPDATE_ROOM", BRANCH, DAY, DAY, 0, 10);
        assertEquals(1, page.total());
        assertEquals("Phạm Hoàng Long", page.items().get(0).actorName());
    }

    @Test
    @DisplayName("ALM-010 | search without matches returns an empty page")
    void returnsEmptyPageWithoutMatches() {
        event("UPDATE_ROOM", "ROOM", "{}", "{\"name\":\"Phòng Queen\"}", ACTOR, BRANCH);
        var page = service.list("Cập nhật phòng chiếu C07 Cầu Giấy", "UPDATE_ROOM", BRANCH, DAY, DAY, 0, 10);
        assertEquals(0, page.total());
        assertTrue(page.items().isEmpty());
        assertEquals(0, page.page());
        assertEquals(10, page.size());
    }

    @Test
    @DisplayName("ALM-012 | detail identifies exactly the selected event")
    void returnsSelectedDetail() {
        event("UPDATE_ROOM", "ROOM", "{\"name\":\"Queen\"}", "{\"name\":\"Queen Hoa Bằng\"}", ACTOR, BRANCH);
        var detail = service.detail(EVENT);
        assertEquals(EVENT, detail.event().id());
        assertEquals(ENTITY, detail.event().entityId());
        assertEquals("Queen Hoa Bằng", detail.event().entityName());
        assertEquals(Map.of("name", "Queen"), detail.beforeValues());
        assertEquals(Map.of("name", "Queen Hoa Bằng"), detail.afterValues());
    }

    @Test
    @DisplayName("ALM-015 | read-only listing preserves all stored data")
    void listingPreservesDatabaseState() {
        event("UPDATE_ROOM", "ROOM", "{}", "{\"name\":\"Phòng Queen\"}", ACTOR, BRANCH);
        var before = jdbc.queryForList("SELECT * FROM gcmb.audit_event");
        var users = jdbc.queryForList("SELECT * FROM gcmb.user_account");
        var branches = jdbc.queryForList("SELECT * FROM gcmb.branch");
        var page = service.list("", "UPDATE_ROOM", BRANCH, DAY, DAY, 0, 10);
        assertEquals(1, page.total());
        assertEquals(before, jdbc.queryForList("SELECT * FROM gcmb.audit_event"));
        assertEquals(users, jdbc.queryForList("SELECT * FROM gcmb.user_account"));
        assertEquals(branches, jdbc.queryForList("SELECT * FROM gcmb.branch"));
    }
}
