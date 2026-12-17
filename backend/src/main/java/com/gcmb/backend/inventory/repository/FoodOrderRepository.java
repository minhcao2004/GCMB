package com.gcmb.backend.inventory.repository;

import com.gcmb.backend.inventory.dto.FoodOrderDtos.ActiveBooking;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.ComboGiftOption;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.OrderItem;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.OrderView;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.OrderRoom;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.ServingEmployee;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FoodOrderRepository {
    private static final String ACTIVE_SERVICE_ORDER = """
        o.status='ACCEPTED' AND EXISTS (
            SELECT 1 FROM gcmb.booking bk
            WHERE bk.id=o.booking_id AND bk.branch_id=o.branch_id AND bk.status='IN_HOUSE'
        )
        """;
    private final JdbcTemplate jdbcTemplate;

    public FoodOrderRepository(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    public ActiveRoom activeRoomByMrCode(String mrCode) {
        List<ActiveRoom> rows = jdbcTemplate.query("""
            SELECT r.id AS room_id,r.code AS room_code,r.name AS room_name,
                   b.id AS branch_id,b.name AS branch_name,
                   bk.id AS booking_id,bk.code AS booking_code,a.id AS allocation_id
            FROM gcmb.room r
            JOIN gcmb.branch b ON b.id=r.branch_id AND b.status='ACTIVE'
            JOIN gcmb.room_allocation a ON a.room_id=r.id AND a.state='OCCUPIED'
            JOIN gcmb.booking bk ON bk.id=a.booking_id AND bk.status='IN_HOUSE'
            WHERE r.mr_code=?
            ORDER BY a.created_at DESC
            LIMIT 2
            """, (resultSet, row) -> new ActiveRoom(resultSet.getObject("room_id", UUID.class), resultSet.getString("room_code"),
                resultSet.getString("room_name"), resultSet.getObject("branch_id", UUID.class), resultSet.getString("branch_name"),
                resultSet.getObject("booking_id", UUID.class), resultSet.getString("booking_code"),
                resultSet.getObject("allocation_id", UUID.class)), mrCode);
        if (rows.isEmpty()) return null;
        if (rows.size() > 1) throw new IllegalStateException("Phòng có nhiều lượt sử dụng đang hoạt động.");
        return rows.get(0);
    }

    public ActiveRoom lockActiveBooking(UUID bookingId, UUID branchId) {
        List<ActiveRoom> rows = jdbcTemplate.query("""
            SELECT r.id AS room_id,r.code AS room_code,r.name AS room_name,
                   b.id AS branch_id,b.name AS branch_name,
                   bk.id AS booking_id,bk.code AS booking_code,a.id AS allocation_id
            FROM gcmb.booking bk
            JOIN gcmb.branch b ON b.id=bk.branch_id
            JOIN gcmb.room_allocation a ON a.booking_id=bk.id AND a.state='OCCUPIED'
            JOIN gcmb.room r ON r.id=a.room_id
            WHERE bk.id=? AND bk.branch_id=? AND bk.status='IN_HOUSE' AND b.status='ACTIVE'
            ORDER BY a.created_at DESC
            LIMIT 2
            FOR UPDATE OF bk,a,r
            """, (resultSet, row) -> new ActiveRoom(resultSet.getObject("room_id", UUID.class), resultSet.getString("room_code"),
                resultSet.getString("room_name"), resultSet.getObject("branch_id", UUID.class), resultSet.getString("branch_name"),
                resultSet.getObject("booking_id", UUID.class), resultSet.getString("booking_code"),
                resultSet.getObject("allocation_id", UUID.class)), bookingId, branchId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public ActiveRoom lockGiftBooking(UUID bookingId, UUID branchId) {
        List<ActiveRoom> rows = jdbcTemplate.query("""
            SELECT r.id AS room_id,r.code AS room_code,r.name AS room_name,
                   b.id AS branch_id,b.name AS branch_name,
                   bk.id AS booking_id,bk.code AS booking_code,a.id AS allocation_id
            FROM gcmb.booking bk JOIN gcmb.branch b ON b.id=bk.branch_id AND b.status='ACTIVE'
            JOIN gcmb.room_allocation a ON a.booking_id=bk.id AND a.state IN ('RESERVED','OCCUPIED')
            JOIN gcmb.room r ON r.id=a.room_id
            WHERE bk.id=? AND bk.branch_id=? AND bk.status IN ('CONFIRMED','IN_HOUSE')
            ORDER BY a.created_at DESC LIMIT 2 FOR UPDATE OF bk,a,r
            """, (resultSet,row) -> new ActiveRoom(resultSet.getObject("room_id",UUID.class),resultSet.getString("room_code"),
                resultSet.getString("room_name"),resultSet.getObject("branch_id",UUID.class),resultSet.getString("branch_name"),
                resultSet.getObject("booking_id",UUID.class),resultSet.getString("booking_code"),resultSet.getObject("allocation_id",UUID.class)),bookingId,branchId);
        if (rows.size() > 1) throw new IllegalStateException("Booking có nhiều lịch phòng đang hoạt động.");
        return rows.isEmpty()?null:rows.get(0);
    }

    public List<ComboGiftOption> comboGiftMenu(UUID branchId) {
        return jdbcTemplate.query("""
            SELECT m.id,m.name,m.category,m.sale_price,
                   CASE WHEN m.kind='PACKAGED' THEN COALESCE(sb.quantity,0) END AS stock_quantity,
                   CASE WHEN m.kind='PACKAGED' THEN u.name END AS unit_name,
                   (m.kind='PACKAGED') AS stock_tracked
            FROM gcmb.menu_item m JOIN gcmb.branch b ON b.id=m.branch_id AND b.status='ACTIVE'
            LEFT JOIN gcmb.inventory_item i ON i.id=m.inventory_item_id AND i.branch_id=m.branch_id
            LEFT JOIN gcmb.unit u ON u.id=i.unit_id
            LEFT JOIN gcmb.stock_balance sb ON sb.inventory_item_id=i.id
            WHERE m.branch_id=? AND m.deleted_at IS NULL AND m.active=true AND (
                (m.kind='PACKAGED' AND i.active=true AND i.tracking_mode='AUTO_ON_SALE')
                OR (m.kind='PREPARED' AND m.inventory_item_id IS NULL)
            )
            ORDER BY lower(m.category),lower(m.name),m.code
            """,(resultSet, rowNumber) ->new ComboGiftOption(resultSet.getObject("id",UUID.class),resultSet.getString("name"),resultSet.getString("category"),
                resultSet.getBigDecimal("sale_price"),resultSet.getBigDecimal("stock_quantity"),resultSet.getString("unit_name"),
                resultSet.getBoolean("stock_tracked")),branchId);
    }

    public UUID insertGiftAllowance(UUID bookingId, UUID menuItemId, String name, BigDecimal quantity) {
        return jdbcTemplate.queryForObject("""
            INSERT INTO gcmb.booking_combo_item(booking_id,menu_item_id,item_name_snapshot,included_quantity)
            VALUES (?,?,?,?)
            ON CONFLICT (booking_id,menu_item_id) DO UPDATE
            SET included_quantity=booking_combo_item.included_quantity+EXCLUDED.included_quantity
            RETURNING id
            """,UUID.class,bookingId,menuItemId,name,quantity);
    }

    public RoomQrSession validSession(String mrCode, String tokenHash) {
        List<RoomQrSession> rows = jdbcTemplate.query("""
            SELECT s.id AS session_id,s.booking_id,s.allocation_id,b.branch_id,b.code AS booking_code,
                   r.id AS room_id,r.code AS room_code,r.name AS room_name,br.name AS branch_name,s.expires_at
            FROM gcmb.room_qr_session s
            JOIN gcmb.booking b ON b.id=s.booking_id AND b.status='IN_HOUSE'
            JOIN gcmb.room_allocation a ON a.id=s.allocation_id AND a.booking_id=b.id AND a.state='OCCUPIED'
            JOIN gcmb.room r ON r.id=a.room_id
            JOIN gcmb.branch br ON br.id=b.branch_id AND br.status='ACTIVE'
            WHERE r.mr_code=? AND s.token_hash=? AND s.revoked_at IS NULL AND s.expires_at>CURRENT_TIMESTAMP
            ORDER BY s.created_at DESC LIMIT 1
            """, (resultSet, row) -> new RoomQrSession(resultSet.getObject("session_id", UUID.class),
                resultSet.getObject("booking_id", UUID.class), resultSet.getObject("allocation_id", UUID.class),
                resultSet.getObject("branch_id", UUID.class), resultSet.getString("booking_code"),
                resultSet.getObject("room_id", UUID.class), resultSet.getString("room_code"), resultSet.getString("room_name"),
                resultSet.getString("branch_name"), instant(resultSet, "expires_at")), mrCode, tokenHash);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public UUID createSession(UUID bookingId, UUID allocationId, String tokenHash) {
        return jdbcTemplate.queryForObject("""
            INSERT INTO gcmb.room_qr_session(booking_id,allocation_id,token_hash,expires_at)
            VALUES (?,?,?,CURRENT_TIMESTAMP+interval '12 hours') RETURNING id
            """, UUID.class, bookingId, allocationId, tokenHash);
    }

    public List<ActiveBooking> activeBookings(UUID branchId) {
        return jdbcTemplate.query("""
            SELECT bk.id,bk.code,r.code AS room_code,r.name AS room_name,bk.contact_name,
                   bk.actual_checkin
            FROM gcmb.booking bk
            JOIN gcmb.room_allocation a ON a.booking_id=bk.id AND a.state='OCCUPIED'
            JOIN gcmb.room r ON r.id=a.room_id
            WHERE bk.branch_id=? AND bk.status='IN_HOUSE'
            ORDER BY bk.actual_checkin DESC,bk.code
            """, (resultSet, row) -> new ActiveBooking(resultSet.getObject("id", UUID.class), resultSet.getString("code"),
                resultSet.getString("room_code"), resultSet.getString("room_name"), resultSet.getString("contact_name"),
                instant(resultSet, "actual_checkin")), branchId);
    }

    public List<ServingEmployee> onShiftEmployees(UUID branchId) {
        return jdbcTemplate.query("""
            WITH eligible AS (SELECT e.id,e.full_name
            FROM gcmb.scheduled_shift s
            JOIN gcmb.shift_assignment sa ON sa.shift_id=s.id AND sa.status='CONFIRMED'
            JOIN gcmb.employee e ON e.id=sa.employee_id AND e.status='ACTIVE' AND e.user_id IS NOT NULL
            JOIN gcmb.user_account ua ON ua.id=e.user_id AND ua.status='ACTIVE'
            JOIN gcmb.role ro ON ro.id=ua.role_id AND ro.code='RECEPTIONIST'
            JOIN gcmb.employee_assignment ea ON ea.employee_id=e.id AND ea.branch_id=s.branch_id
                AND ea.is_branch_manager=false AND ea.valid_from<=CURRENT_TIMESTAMP
                AND (ea.valid_to IS NULL OR ea.valid_to>CURRENT_TIMESTAMP)
            WHERE s.branch_id=? AND s.status='OPEN'
                AND s.starts_at<=CURRENT_TIMESTAMP AND s.ends_at>CURRENT_TIMESTAMP
            GROUP BY e.id,e.full_name), workload AS (
                SELECT o.assigned_employee_id,count(*) AS active_order_count,
                    array_agg(DISTINCT r.code::text ORDER BY r.code::text) FILTER (WHERE r.code IS NOT NULL) AS room_codes
                FROM gcmb.fb_order o
                LEFT JOIN gcmb.room_allocation a ON a.booking_id=o.booking_id AND a.branch_id=o.branch_id AND a.state='OCCUPIED'
                LEFT JOIN gcmb.room r ON r.id=a.room_id AND r.branch_id=o.branch_id
                WHERE o.branch_id=? AND
            """ + ACTIVE_SERVICE_ORDER + """
                GROUP BY o.assigned_employee_id
            )
            SELECT e.id,e.full_name,COALESCE(w.active_order_count,0)::int AS active_order_count,
                COALESCE(w.room_codes,ARRAY[]::text[]) AS serving_room_codes
            FROM eligible e LEFT JOIN workload w ON w.assigned_employee_id=e.id
            ORDER BY COALESCE(w.active_order_count,0),lower(e.full_name),e.id
            """, (resultSet, row) -> {
                int count=resultSet.getInt("active_order_count");
                String[] roomCodes = (String[]) resultSet.getArray("serving_room_codes").getArray();
                return new ServingEmployee(resultSet.getObject("id", UUID.class),resultSet.getString("full_name"),
                    count == 0 ? "READY" : "BUSY", count, List.of(roomCodes));
            }, branchId,branchId);
    }

    public boolean eligibleOnShift(UUID employeeId, UUID branchId) {
        Boolean eligible = jdbcTemplate.queryForObject("""
            SELECT EXISTS(
                SELECT 1
                FROM gcmb.scheduled_shift s
                JOIN gcmb.shift_assignment sa ON sa.shift_id=s.id AND sa.status='CONFIRMED'
                JOIN gcmb.employee e ON e.id=sa.employee_id AND e.status='ACTIVE' AND e.user_id IS NOT NULL
                JOIN gcmb.user_account ua ON ua.id=e.user_id AND ua.status='ACTIVE'
                JOIN gcmb.role ro ON ro.id=ua.role_id AND ro.code='RECEPTIONIST'
                JOIN gcmb.employee_assignment ea ON ea.employee_id=e.id AND ea.branch_id=s.branch_id
                    AND ea.is_branch_manager=false AND ea.valid_from<=CURRENT_TIMESTAMP
                    AND (ea.valid_to IS NULL OR ea.valid_to>CURRENT_TIMESTAMP)
                WHERE e.id=? AND s.branch_id=? AND s.status='OPEN'
                    AND s.starts_at<=CURRENT_TIMESTAMP AND s.ends_at>CURRENT_TIMESTAMP
            )
            """, Boolean.class, employeeId, branchId);
        return Boolean.TRUE.equals(eligible);
    }

    public UUID servingUser(UUID employeeId) {
        List<UUID> rows = jdbcTemplate.query("SELECT user_id FROM gcmb.employee WHERE id=?", (resultSet, row) -> resultSet.getObject(1, UUID.class), employeeId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public UUID employeeForUser(UUID userId) {
        List<UUID> rows = jdbcTemplate.query("SELECT id FROM gcmb.employee WHERE user_id=?",
            (rs, row) -> rs.getObject(1, UUID.class), userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // GCMB-FLOW: ORDER-QR / ORDER-STAFF [DB] — fb_order giữ booking, allocation, kênh và idempotency_key.
    // PENDING hay ACCEPTED do service truyền vào; khóa gửi trùng giúp service tìm lại order thay vì ghi thêm.
    public UUID createOrder(UUID branchId, UUID bookingId, UUID allocationId, String channel,
                            UUID createdBy, UUID qrSessionId, String status, UUID acceptedBy,
                            UUID assignedEmployeeId, String idempotencyKey) {
        List<UUID> rows = jdbcTemplate.query("""
            INSERT INTO gcmb.fb_order(branch_id,booking_id,allocation_id,channel,created_by,qr_session_id,
                status,accepted_by,accepted_at,assigned_employee_id,idempotency_key)
            VALUES (?,?,?,?,?,?,?,?,CASE WHEN ?::uuid IS NULL THEN NULL ELSE CURRENT_TIMESTAMP END,?,?)
            ON CONFLICT (idempotency_key) DO NOTHING
            RETURNING id
            """, (resultSet, row) -> resultSet.getObject("id", UUID.class), branchId, bookingId, allocationId, channel,
            createdBy, qrSessionId, status, acceptedBy, acceptedBy, assignedEmployeeId, idempotencyKey);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public ExistingOrder existingByKey(String key) {
        List<ExistingOrder> rows = jdbcTemplate.query("""
            SELECT id,branch_id,booking_id,channel,qr_session_id
            FROM gcmb.fb_order WHERE idempotency_key=?
            """, (resultSet, row) -> new ExistingOrder(resultSet.getObject("id", UUID.class),
                resultSet.getObject("branch_id", UUID.class), resultSet.getObject("booking_id", UUID.class),
                resultSet.getString("channel"), resultSet.getObject("qr_session_id", UUID.class)), key);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // ORDER-QR / ORDER-STAFF [DB] — order_line chụp tên, lượng và giá món tại lúc ghi để dùng cho order/checkout.
    public UUID insertLine(UUID orderId, UUID branchId, UUID bookingId, UUID menuItemId, UUID comboItemId,
                           String name, BigDecimal quantity, BigDecimal unitPrice) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
            INSERT INTO gcmb.order_line(id,order_id,branch_id,booking_id,menu_item_id,booking_combo_item_id,
                name_snapshot,quantity,unit_price)
            VALUES (?,?,?,?,?,?,?,?,?)
            """, id, orderId, branchId, bookingId, menuItemId, comboItemId,
            name, quantity, unitPrice);
        return id;
    }

    public List<PendingLine> pendingLines(UUID orderId) {
        return jdbcTemplate.query("""
            SELECT id,menu_item_id,name_snapshot,quantity,unit_price
            FROM gcmb.order_line WHERE order_id=? ORDER BY created_at,id
            """, (resultSet, row) -> new PendingLine(resultSet.getObject("id", UUID.class),
                resultSet.getObject("menu_item_id", UUID.class), resultSet.getString("name_snapshot"),
                resultSet.getBigDecimal("quantity"), resultSet.getBigDecimal("unit_price")), orderId);
    }

    public ComboAllowance comboAllowance(UUID bookingId, UUID menuItemId, UUID excludingOrderId) {
        List<ComboAllowance> rows = jdbcTemplate.query("""
            SELECT c.id,c.included_quantity,
                COALESCE(SUM(CASE WHEN o.id IS NOT NULL AND o.id<>? AND o.status IN ('ACCEPTED','SERVED')
                    THEN l.quantity ELSE 0 END),0) AS used_quantity
            FROM gcmb.booking_combo_item c
            LEFT JOIN gcmb.order_line l ON l.booking_combo_item_id=c.id
            LEFT JOIN gcmb.fb_order o ON o.id=l.order_id
            WHERE c.booking_id=? AND c.menu_item_id=?
            GROUP BY c.id,c.included_quantity
            """, (resultSet, row) -> new ComboAllowance(resultSet.getObject("id", UUID.class),
                resultSet.getBigDecimal("included_quantity"), resultSet.getBigDecimal("used_quantity")),
            excludingOrderId, bookingId, menuItemId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public void updateLine(UUID lineId, UUID comboItemId, BigDecimal quantity, BigDecimal unitPrice) {
        jdbcTemplate.update("UPDATE gcmb.order_line SET booking_combo_item_id=?,quantity=?,unit_price=? WHERE id=?",
            comboItemId, quantity, unitPrice, lineId);
    }

    public void deleteLine(UUID lineId) { jdbcTemplate.update("DELETE FROM gcmb.order_line WHERE id=?", lineId); }

    public List<SellableItem> sellableItems(UUID branchId, List<UUID> itemIds) {
        if (itemIds.isEmpty()) return List.of();
        String placeholders = String.join(",", java.util.Collections.nCopies(itemIds.size(), "?"));
        return jdbcTemplate.query("""
            SELECT m.id,m.name,m.category,m.kind,m.inventory_item_id,m.sale_price,i.tracking_mode,u.name AS unit_name,
                   COALESCE(sb.quantity,0) AS stock_quantity
            FROM gcmb.menu_item m
            LEFT JOIN gcmb.inventory_item i ON i.id=m.inventory_item_id
            LEFT JOIN gcmb.unit u ON u.id=i.unit_id
            LEFT JOIN gcmb.stock_balance sb ON sb.inventory_item_id=m.inventory_item_id
            WHERE m.branch_id=? AND m.deleted_at IS NULL AND m.active=true
                AND m.id IN (""" + placeholders + ") ORDER BY m.id",
            (resultSet, row) -> new SellableItem(resultSet.getObject("id", UUID.class), resultSet.getString("name"),
                resultSet.getString("category"), resultSet.getString("kind"), resultSet.getObject("inventory_item_id", UUID.class),
                resultSet.getBigDecimal("sale_price"), resultSet.getString("tracking_mode"), resultSet.getString("unit_name"),
                resultSet.getBigDecimal("stock_quantity")), bind(branchId, itemIds));
    }

    public BigDecimal lockStock(UUID inventoryItemId) {
        List<BigDecimal> rows = jdbcTemplate.query("""
            SELECT quantity FROM gcmb.stock_balance WHERE inventory_item_id=? FOR UPDATE
            """, (resultSet, row) -> resultSet.getBigDecimal("quantity"), inventoryItemId);
        return rows.isEmpty() ? BigDecimal.ZERO : rows.get(0);
    }

    // GCMB-FLOW: ORDER-STOCK [DB] — ghi stock_movement SALE gắn order_line; trigger cập nhật số tồn/version.
    public void insertSale(UUID inventoryItemId, UUID orderLineId, BigDecimal before,
                           BigDecimal quantity, UUID actorId, String reason) {
        BigDecimal after = before.subtract(quantity);
        jdbcTemplate.update("""
            INSERT INTO gcmb.stock_movement(inventory_item_id,kind,quantity_delta,quantity_before,
                quantity_after,order_line_id,reason,actor_id,idempotency_key)
            VALUES (?,'SALE',?,?,?,?,?,?,?)
            """, inventoryItemId, quantity.negate(), before, after, orderLineId, reason, actorId,
            "SALE-" + orderLineId);
    }

    public List<SaleMovement> comboGiftSales(UUID branchId, UUID bookingId) {
        return jdbcTemplate.query("""
            SELECT sm.id,sm.inventory_item_id,-sm.quantity_delta AS quantity
            FROM gcmb.stock_movement sm
            JOIN gcmb.order_line l ON l.id=sm.order_line_id
            JOIN gcmb.fb_order o ON o.id=l.order_id AND o.booking_id=? AND o.branch_id=?
              AND o.idempotency_key LIKE 'COMBO-GIFT-'||?::text||'%'
            WHERE sm.kind='SALE' AND NOT EXISTS (
              SELECT 1 FROM gcmb.stock_movement reversal WHERE reversal.kind='RETURN' AND reversal.reverses_id=sm.id)
            ORDER BY sm.inventory_item_id,sm.id FOR UPDATE OF sm
            """,(resultSet, rowNumber) ->new SaleMovement(resultSet.getObject("id",UUID.class),resultSet.getObject("inventory_item_id",UUID.class),
                resultSet.getBigDecimal("quantity")),bookingId,branchId,bookingId);
    }

    public List<SaleMovement> unservedSales(UUID branchId, UUID bookingId) {
        return jdbcTemplate.query("""
            SELECT sm.id,sm.inventory_item_id,-sm.quantity_delta AS quantity
            FROM gcmb.stock_movement sm
            JOIN gcmb.order_line l ON l.id=sm.order_line_id
            JOIN gcmb.fb_order o ON o.id=l.order_id
            WHERE o.branch_id=? AND o.booking_id=? AND o.status IN ('PENDING','ACCEPTED')
              AND sm.kind='SALE' AND NOT EXISTS (
                SELECT 1 FROM gcmb.stock_movement reversal
                WHERE reversal.kind='RETURN' AND reversal.reverses_id=sm.id)
            ORDER BY sm.inventory_item_id,sm.id FOR UPDATE OF sm
            """, (rs, row) -> new SaleMovement(rs.getObject("id", UUID.class),
                rs.getObject("inventory_item_id", UUID.class), rs.getBigDecimal("quantity")),
            branchId, bookingId);
    }

    public int cancelUnservedOrders(UUID branchId, UUID bookingId) {
        return jdbcTemplate.update("""
            UPDATE gcmb.fb_order SET status='CANCELLED'
            WHERE branch_id=? AND booking_id=? AND status IN ('PENDING','ACCEPTED')
            """, branchId, bookingId);
    }

    public UUID comboGiftOrderId(UUID branchId, UUID bookingId) {
        List<UUID> ids = jdbcTemplate.query("""
            SELECT id FROM gcmb.fb_order
            WHERE branch_id=? AND booking_id=? AND idempotency_key='COMBO-GIFT-'||?::text
              AND status IN ('ACCEPTED','SERVED')
            """,(resultSet, rowNumber) ->resultSet.getObject("id",UUID.class),branchId,bookingId,bookingId);
        return ids.isEmpty()?null:ids.get(0);
    }

    public List<UUID> lockComboGiftOrderIds(UUID branchId, UUID bookingId) {
        return jdbcTemplate.query("""
            SELECT id FROM gcmb.fb_order
            WHERE branch_id=? AND booking_id=? AND idempotency_key LIKE 'COMBO-GIFT-'||?::text||'%'
              AND status IN ('ACCEPTED','SERVED')
            ORDER BY created_at,id FOR UPDATE
            """,(resultSet, rowNumber) ->resultSet.getObject("id",UUID.class),branchId,bookingId,bookingId);
    }

    public boolean hasStockSale(UUID orderId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
            SELECT EXISTS (
              SELECT 1 FROM gcmb.order_line l
              JOIN gcmb.stock_movement m ON m.order_line_id=l.id AND m.kind='SALE'
              WHERE l.order_id=?
            )
            """, Boolean.class, orderId));
    }

    public void insertReturn(UUID inventoryItemId, UUID saleMovementId, BigDecimal quantity, BigDecimal before,
                             UUID actorId, String reason) {
        jdbcTemplate.update("""
            INSERT INTO gcmb.stock_movement(inventory_item_id,kind,quantity_delta,quantity_before,quantity_after,
                reverses_id,reason,actor_id,idempotency_key)
            VALUES (?,'RETURN',?,?,?,?,?,?,?) ON CONFLICT(idempotency_key) DO NOTHING
            """,inventoryItemId,quantity,before,before.add(quantity),saleMovementId,reason,actorId,"RETURN-"+saleMovementId);
    }

    public void cancelComboGiftOrder(UUID branchId, UUID bookingId) {
        jdbcTemplate.update("""
            UPDATE gcmb.fb_order SET status='CANCELLED'
            WHERE branch_id=? AND booking_id=? AND idempotency_key LIKE 'COMBO-GIFT-'||?::text||'%'
              AND status IN ('ACCEPTED','SERVED')
            """,branchId,bookingId,bookingId);
    }

    public OrderLock lockOrder(UUID orderId, UUID branchId) {
        List<OrderLock> rows = jdbcTemplate.query("""
            SELECT o.id,o.branch_id,o.booking_id,o.allocation_id,o.channel,o.qr_session_id,o.status,
                   o.assigned_employee_id,e.user_id AS assigned_user_id
            FROM gcmb.fb_order o
            LEFT JOIN gcmb.employee e ON e.id=o.assigned_employee_id
            WHERE o.id=? AND o.branch_id=?
            FOR UPDATE OF o
            """, (resultSet, row) -> new OrderLock(resultSet.getObject("id", UUID.class),
                resultSet.getObject("branch_id", UUID.class), resultSet.getObject("booking_id", UUID.class),
                resultSet.getObject("allocation_id", UUID.class), resultSet.getString("channel"),
                resultSet.getObject("qr_session_id", UUID.class), resultSet.getString("status"),
                resultSet.getObject("assigned_employee_id", UUID.class), resultSet.getObject("assigned_user_id", UUID.class)),
            orderId, branchId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public int accept(UUID orderId, UUID branchId, UUID acceptedBy, UUID employeeId) {
        return jdbcTemplate.update("""
            UPDATE gcmb.fb_order SET status='ACCEPTED',accepted_by=?,accepted_at=CURRENT_TIMESTAMP,
                assigned_employee_id=?
            WHERE id=? AND branch_id=? AND status='PENDING'
            """, acceptedBy, employeeId, orderId, branchId);
    }

    public int reject(UUID orderId, UUID branchId) {
        return jdbcTemplate.update("""
            UPDATE gcmb.fb_order SET status='REJECTED'
            WHERE id=? AND branch_id=? AND status='PENDING'
            """, orderId, branchId);
    }

    public int serve(UUID orderId, UUID branchId) {
        return jdbcTemplate.update("""
            UPDATE gcmb.fb_order SET status='SERVED',served_at=CURRENT_TIMESTAMP
            WHERE id=? AND branch_id=? AND status='ACCEPTED'
            """, orderId, branchId);
    }

    public List<OrderRoom> orderRooms(UUID branchId) {
        return jdbcTemplate.query("""
            SELECT r.id,r.name FROM gcmb.room r
            WHERE r.branch_id=?
            ORDER BY lower(r.name),r.id
            """, (rs, row) -> new OrderRoom(rs.getObject("id", UUID.class), rs.getString("name")), branchId);
    }

    public List<OrderView> orders(UUID branchId, String status, LocalDate date, UUID roomId) {
        String predicate = "o.branch_id=?";
        List<Object> args = new ArrayList<>();
        args.add(branchId);
        if (roomId != null) {
            predicate += " AND r.id=?";
            args.add(roomId);
        }
        if (date != null) {
            ZoneId zone = ZoneId.of("Asia/Ho_Chi_Minh");
            String dateColumn = "SERVED".equals(status) ? "COALESCE(o.served_at,o.created_at)" : "o.created_at";
            predicate += " AND " + dateColumn + ">=? AND " + dateColumn + "<?";
            args.add(Timestamp.from(date.atStartOfDay(zone).toInstant()));
            args.add(Timestamp.from(date.plusDays(1).atStartOfDay(zone).toInstant()));
        }
        return loadOrders(predicate, args.toArray(), status, 200, true);
    }

    public List<OrderView> qrOrders(UUID sessionId) {
        return loadOrders("o.qr_session_id=?", new Object[]{sessionId}, null, 100, false);
    }

    public OrderView order(UUID orderId, UUID branchId) {
        List<OrderView> rows = loadOrders("o.id=? AND o.branch_id=?", new Object[]{orderId, branchId}, null, 1, false);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public OrderView qrOrder(UUID orderId, UUID sessionId) {
        List<OrderView> rows = loadOrders("o.id=? AND o.qr_session_id=?", new Object[]{orderId, sessionId}, null, 1, false);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private List<OrderView> loadOrders(String predicate, Object[] predicateArgs, String status, int limit, boolean prioritizeActive) {
        // BR-28, BR-29: thành tiền từng dòng bằng số lượng xác nhận nhân đơn giá; tổng order bằng tổng các dòng.
        String statusClause = status == null ? "" : " AND o.status=?";
        Object[] args = status == null ? predicateArgs : append(predicateArgs, status);
        args = append(args, limit);
        List<OrderHeader> headers = jdbcTemplate.query("""
            SELECT o.id,o.booking_id,b.code AS booking_code,r.code AS room_code,r.name AS room_name,
                   b.contact_name,o.channel,o.status,o.assigned_employee_id,e.full_name AS assigned_employee_name,
                   o.created_at,o.accepted_at,o.served_at
            FROM gcmb.fb_order o
            JOIN gcmb.booking b ON b.id=o.booking_id
            JOIN gcmb.room_allocation a ON a.id=o.allocation_id
            JOIN gcmb.room r ON r.id=a.room_id
            LEFT JOIN gcmb.employee e ON e.id=o.assigned_employee_id
            """ + " WHERE " + predicate + statusClause
                + (prioritizeActive ? " ORDER BY CASE o.status WHEN 'PENDING' THEN 0 WHEN 'ACCEPTED' THEN 1 ELSE 2 END," : " ORDER BY ")
                + ("SERVED".equals(status) ? "COALESCE(o.served_at,o.created_at)" : "o.created_at") + " DESC,o.id DESC LIMIT ?",
            (rs, row) -> new OrderHeader(rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
                rs.getString("booking_code"), rs.getString("room_code"), rs.getString("room_name"),
                rs.getString("contact_name"), rs.getString("channel"), rs.getString("status"),
                rs.getObject("assigned_employee_id", UUID.class), rs.getString("assigned_employee_name"),
                instant(rs, "created_at"), instant(rs, "accepted_at"), instant(rs, "served_at")), args);
        if (headers.isEmpty()) return List.of();

        List<UUID> ids = headers.stream().map(OrderHeader::id).toList();
        String linePlaceholders = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        Map<UUID, List<OrderItem>> linesByOrder = new HashMap<>();
        jdbcTemplate.query("""
            SELECT id,order_id,menu_item_id,name_snapshot,quantity,unit_price,booking_combo_item_id
            FROM gcmb.order_line WHERE order_id IN (""" + linePlaceholders + ") ORDER BY created_at,id",
            resultSet -> {
                UUID orderId = resultSet.getObject("order_id", UUID.class);
                BigDecimal quantity = resultSet.getBigDecimal("quantity");
                BigDecimal unitPrice = resultSet.getBigDecimal("unit_price");
                linesByOrder.computeIfAbsent(orderId, ignored -> new ArrayList<>()).add(
                    new OrderItem(resultSet.getObject("id", UUID.class), resultSet.getObject("menu_item_id", UUID.class),
                        resultSet.getString("name_snapshot"), quantity, unitPrice, unitPrice.multiply(quantity),
                        resultSet.getObject("booking_combo_item_id", UUID.class) != null));
            }, ids.toArray());

        List<OrderView> result = new ArrayList<>(headers.size());
        for (OrderHeader header : headers) {
            List<OrderItem> items = linesByOrder.getOrDefault(header.id(), List.of());
            BigDecimal total = items.stream().map(OrderItem::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            result.add(new OrderView(header.id(), "OD-" + header.id().toString().substring(0, 8).toUpperCase(),
                header.bookingId(), header.bookingCode(), header.roomCode(), header.roomName(), header.customerName(),
                header.channel(), header.status(), header.assignedEmployeeId(), header.assignedEmployeeName(),
                header.createdAt(), header.acceptedAt(), header.servedAt(), total, items));
        }
        return result;
    }

    private static Object[] bind(UUID branchId, List<UUID> ids) {
        Object[] result = new Object[ids.size() + 1];
        result[0] = branchId;
        for (int i = 0; i < ids.size(); i++) result[i + 1] = ids.get(i);
        return result;
    }

    private static Object[] append(Object[] values, Object extra) {
        Object[] result = java.util.Arrays.copyOf(values, values.length + 1);
        result[values.length] = extra;
        return result;
    }

    private static Instant instant(ResultSet resultSet, String column) throws SQLException {
        var value = resultSet.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    public record ActiveRoom(UUID roomId, String roomCode, String roomName, UUID branchId,
                             String branchName, UUID bookingId, String bookingCode, UUID allocationId) {}
    public record RoomQrSession(UUID id, UUID bookingId, UUID allocationId, UUID branchId,
                                String bookingCode, UUID roomId, String roomCode, String roomName,
                                String branchName, Instant expiresAt) {}
    public record ExistingOrder(UUID id, UUID branchId, UUID bookingId, String channel, UUID qrSessionId) {}
    public record PendingLine(UUID id, UUID menuItemId, String name, BigDecimal quantity, BigDecimal unitPrice) {}
    public record ComboAllowance(UUID id, BigDecimal includedQuantity, BigDecimal usedQuantity) {}
    public record SaleMovement(UUID id, UUID inventoryItemId, BigDecimal quantity) {}
    public record SellableItem(UUID id, String name, String category, String kind, UUID inventoryItemId,
                               BigDecimal salePrice, String trackingMode, String unitName, BigDecimal stockQuantity) {}
    public record OrderLock(UUID id, UUID branchId, UUID bookingId, UUID allocationId, String channel,
                            UUID qrSessionId, String status, UUID assignedEmployeeId, UUID assignedUserId) {}
    private record OrderHeader(UUID id, UUID bookingId, String bookingCode, String roomCode, String roomName,
                               String customerName, String channel, String status, UUID assignedEmployeeId,
                               String assignedEmployeeName, Instant createdAt, Instant acceptedAt, Instant servedAt) {}
}
