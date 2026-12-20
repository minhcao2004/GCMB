package com.gcmb.backend.booking.repository;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
// Truy vấn yêu cầu hóa đơn thuế, bill liên quan và lịch sử xử lý (UC-127/BR-125).
public class TaxInvoiceRepository {

    private static final String REQUEST_VIEW = """
        SELECT t.booking_id AS "bookingId",b.code AS "bookingCode",b.contact_name AS customer,
          b.branch_id AS "branchId",br.name AS "branchName",t.buyer_name AS "buyerName",
          t.tax_code AS "taxCode",t.buyer_address AS "buyerAddress",t.contact_email AS "contactEmail",
          t.status,t.note,t.delivery_result AS "deliveryResult",t.version,
          t.created_at AS "createdAt",t.updated_at AS "updatedAt",
          (t.einvoice - 'payload')::text AS "eInvoiceJson"
        FROM gcmb.tax_invoice_request t JOIN gcmb.booking b ON b.id=t.booking_id
        JOIN gcmb.branch br ON br.id=b.branch_id
        """;

    private final JdbcTemplate jdbcTemplate;

    public TaxInvoiceRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isActiveAccountInScope(UUID userId, String roleCode, UUID branchId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM gcmb.user_account u JOIN gcmb.role r ON r.id=u.role_id WHERE u.id=? AND u.status='ACTIVE' AND r.code=? AND (r.code='ACCOUNTANT' OR u.branch_id=?))",
            Boolean.class, userId, roleCode, branchId));
    }

    public List<Map<String, Object>> findBookingWithBranch(UUID bookingId, boolean lockForWrite) {
        return jdbcTemplate.queryForList(
            "SELECT b.id,b.code,b.branch_id,b.contact_name,br.name,br.status FROM gcmb.booking b JOIN gcmb.branch br ON br.id=b.branch_id WHERE b.id=?" +
                // Khi tạo yêu cầu, khóa booking và giữ khóa chia sẻ trên cơ sở trong giao dịch.
                (lockForWrite ? " FOR UPDATE OF b FOR SHARE OF br" : ""),
            bookingId);
    }

    public List<Map<String, Object>> findRequestsInScope(String roleCode, UUID branchId) {
        return jdbcTemplate.queryForList(
            // Tham số roleCode và branchId giới hạn danh sách theo người đang xem.
            REQUEST_VIEW + " WHERE (?='ACCOUNTANT' OR b.branch_id=?) ORDER BY t.updated_at DESC,t.booking_id",
            roleCode, branchId);
    }

    public List<Map<String, Object>> findRequest(UUID bookingId) {
        return jdbcTemplate.queryForList(REQUEST_VIEW + " WHERE t.booking_id=?", bookingId);
    }

    public Map<String, Object> getRequest(UUID bookingId) {
        return jdbcTemplate.queryForMap(REQUEST_VIEW + " WHERE t.booking_id=?", bookingId);
    }

    public String findSimulatedDocument(UUID bookingId) {
        return jdbcTemplate.queryForList("""
            SELECT einvoice::text FROM gcmb.tax_invoice_request WHERE booking_id=?
                AND einvoice->>'mode'='MOCK' AND einvoice->>'state'='SIMULATED'
                AND jsonb_typeof(einvoice->'payload')='object'
            """, String.class, bookingId).stream().findFirst().orElse(null);
    }

    public List<Map<String, Object>> findBillsForBooking(UUID bookingId) {
        return jdbcTemplate.queryForList("""
            SELECT b.id,b.number,b.status,b.net_amount+COALESCE(b.vat_amount,0) AS amount,b.checkout_at AS "checkoutAt",
                b.net_amount AS "preTaxAmount",COALESCE(b.vat_amount,0) AS "vatAmount",b.vat_snapshot::text AS "vatSnapshotJson",
                b.gross_amount AS "grossAmount",b.discount_amount AS "discountAmount",
                b.checkout_rounding_adjustment AS "roundingAdjustment",
                k.contact_name AS customer,k.actual_checkin AS checkin,
                COALESCE(last_room.code||' · '||last_room.name,'—') AS room,last_room.code AS "roomCode",
                to_char(k.actual_checkin AT TIME ZONE br.timezone,'YYYY-MM-DD') AS "checkInDate",
                to_char(b.checkout_at AT TIME ZONE br.timezone,'YYYY-MM-DD') AS "checkOutDate",
                COALESCE((SELECT sum(e.amount) FROM gcmb.deposit_entry e WHERE e.bill_id=b.id AND e.kind='APPLY'),0) AS "depositApplied",
                COALESCE((SELECT sum(p.amount) FROM gcmb.payment p WHERE p.bill_id=b.id
                    AND NOT EXISTS (SELECT 1 FROM gcmb.checkout_cash_reclassification c WHERE c.payment_id=p.id)),0) AS paid
            FROM gcmb.bill b JOIN gcmb.booking k ON k.id=b.booking_id JOIN gcmb.branch br ON br.id=b.branch_id
            LEFT JOIN LATERAL (
                SELECT r.code,r.name FROM gcmb.room_allocation a JOIN gcmb.room r ON r.id=a.room_id
                WHERE a.booking_id=k.id ORDER BY a.created_at DESC,a.id DESC LIMIT 1
            ) last_room ON true
            WHERE b.booking_id=?
            """, bookingId);
    }

    public List<Map<String, Object>> findBillLines(Object billId) {
        return jdbcTemplate.queryForList("""
            SELECT l.id,l.description,l.quantity,l.unit_price AS "unitPrice",l.amount,
                (CASE WHEN l.order_line_id IS NOT NULL THEN 'FNB' WHEN c.kind='SURCHARGE' THEN 'SURCHARGE' ELSE 'ROOM' END)
                ||':'||COALESCE(l.order_line_id,l.booking_charge_id)::text AS "taxKey",
                CASE WHEN l.order_line_id IS NOT NULL THEN 'FNB'
                    WHEN c.kind='SURCHARGE' THEN 'SURCHARGE' ELSE 'ROOM' END AS category,
                CASE WHEN l.order_line_id IS NOT NULL THEN COALESCE(u.name,'Phần')
                    WHEN c.kind='COMBO' THEN 'Gói'
                    WHEN c.kind IN ('ROOM','OVERTIME','UPGRADE') THEN 'Giờ'
                    ELSE 'Lần' END AS "unitName"
            FROM gcmb.bill_line l LEFT JOIN gcmb.booking_charge c ON c.id=l.booking_charge_id
            LEFT JOIN gcmb.order_line ol ON ol.id=l.order_line_id
            LEFT JOIN gcmb.menu_item m ON m.id=ol.menu_item_id
            LEFT JOIN gcmb.inventory_item i ON i.id=m.inventory_item_id
            LEFT JOIN gcmb.unit u ON u.id=i.unit_id
            WHERE l.bill_id=? ORDER BY l.created_at,l.id
            """, billId);
    }

    public List<Map<String, Object>> findHistory(UUID bookingId) {
        return jdbcTemplate.queryForList(
            "SELECT action,after_data::text AS data,created_at AS \"createdAt\" FROM gcmb.audit_event WHERE entity_type='TAX_INVOICE_REQUEST' AND entity_id=? ORDER BY created_at,id",
            bookingId);
    }

    public boolean requestExists(UUID bookingId) {
        return !jdbcTemplate.queryForList(
            // Tìm yêu cầu theo booking để service phát hiện gửi trùng.
            "SELECT booking_id FROM gcmb.tax_invoice_request WHERE booking_id=?", bookingId).isEmpty();
    }

    public boolean hasSettledBill(UUID bookingId) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
            // Kiểm tra điều kiện SETTLED trực tiếp trên hóa đơn thanh toán của booking.
            "SELECT EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=? AND status='SETTLED')",
            Boolean.class, bookingId));
    }

    public void insertRequest(UUID bookingId, String buyerName, String taxCode, String buyerAddress,
                              String contactEmail, String note, UUID actorId) {
        // Thực hiện lệnh INSERT bằng tham số JDBC theo đúng thứ tự cột.
        jdbcTemplate.update(
            // Ghi yêu cầu vào view gcmb.tax_invoice_request. Database mặc định status là REQUESTED và version là 0.
            "INSERT INTO gcmb.tax_invoice_request(booking_id,buyer_name,tax_code,buyer_address,contact_email,note,created_by,updated_by) VALUES (?,?,?,?,?,?,?,?)",
            // Gán tài khoản lễ tân cho cả created_by và updated_by ở lần tạo mới.
            bookingId, buyerName, taxCode, buyerAddress, contactEmail, note, actorId, actorId);
    }

    public void updateBuyer(UUID bookingId, String name, String taxCode, String address, String email, UUID actorId) {
        jdbcTemplate.update("""
            UPDATE gcmb.tax_invoice_request SET buyer_name=?,tax_code=?,buyer_address=?,contact_email=?,
                version=version+1,updated_by=?,updated_at=CURRENT_TIMESTAMP WHERE booking_id=?
            """, name, taxCode, address, email, actorId, bookingId);
    }

    public List<Map<String, Object>> lockRequestProgress(UUID bookingId) {
        return jdbcTemplate.queryForList(
            "SELECT version,status,delivery_result,contact_email,einvoice::text FROM gcmb.tax_invoice_request WHERE booking_id=? FOR UPDATE",
            bookingId);
    }

    public void updateProgress(UUID bookingId, String status, String deliveryResult, UUID actorId) {
        jdbcTemplate.update(
            "UPDATE gcmb.tax_invoice_request SET status=?,delivery_result=?,version=version+1,updated_by=?,updated_at=CURRENT_TIMESTAMP WHERE booking_id=?",
            status, deliveryResult, actorId, bookingId);
    }

    public void updateEInvoice(UUID bookingId,String state,boolean issued,UUID actorId) {
        jdbcTemplate.update("""
            UPDATE gcmb.tax_invoice_request SET einvoice=CAST(? AS jsonb),
                status=CASE WHEN NOT ? THEN 'PREPARING'
                    WHEN status IN ('DELIVERED','DELIVERY_FAILED') THEN status ELSE 'ISSUED' END,
                version=version+1,updated_by=?,updated_at=CURRENT_TIMESTAMP WHERE booking_id=?
            """,state,issued,actorId,bookingId);
    }

    public void updateEInvoiceDelivery(UUID bookingId, String state, boolean delivered, UUID actorId) {
        jdbcTemplate.update("""
            UPDATE gcmb.tax_invoice_request SET einvoice=CAST(? AS jsonb),
                status=CASE WHEN ? THEN 'DELIVERED' ELSE status END,
                delivery_result=CASE WHEN ? THEN 'EMAIL' ELSE delivery_result END,
                version=version+1,updated_by=?,updated_at=CURRENT_TIMESTAMP WHERE booking_id=?
            """, state, delivered, delivered, actorId, bookingId);
    }

    public Long countUnread(UUID userId) {
        return jdbcTemplate.queryForObject(
            // Mỗi tài khoản kế toán thấy yêu cầu mới trong bộ đếm đến khi có bản ghi đã đọc tương ứng.
            "SELECT count(*) FROM gcmb.tax_invoice_request t WHERE NOT EXISTS(SELECT 1 FROM gcmb.tax_invoice_read r WHERE r.booking_id=t.booking_id AND r.user_id=?)",
            Long.class, userId);
    }

    public void markRead(UUID bookingId, UUID userId) {
        jdbcTemplate.update(
            "INSERT INTO gcmb.tax_invoice_read(booking_id,user_id) VALUES (?,?) ON CONFLICT DO NOTHING",
            bookingId, userId);
    }

    public void insertAudit(UUID actorId, Object branchId, String action, UUID bookingId, String afterJson) {
        jdbcTemplate.update(
            // Ghi lịch sử theo booking, loại thực thể, người thao tác và dữ liệu sau khi tạo.
            "INSERT INTO gcmb.audit_event(actor_id,branch_id,action,entity_type,entity_id,after_data) VALUES (?,?,?,'TAX_INVOICE_REQUEST',?,CAST(? AS jsonb))",
            actorId, branchId, action, bookingId, afterJson);
    }
}
