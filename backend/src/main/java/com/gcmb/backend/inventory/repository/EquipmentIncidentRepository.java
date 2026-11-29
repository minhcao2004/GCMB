/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: TrongNV
 * Created: 28/10
 * Description: Truy vấn sự cố sửa chữa và điều chuyển tài sản UC70–UC76.
 */
package com.gcmb.backend.inventory.repository;

import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import com.gcmb.backend.inventory.service.EquipmentAssetFileStorageService.StoredFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class EquipmentIncidentRepository {
    private final JdbcTemplate jdbcTemplate;
    // UC-72/UC-74: Dùng JDBC hiện có để trả dữ liệu theo phạm vi cơ sở.
    public EquipmentIncidentRepository(JdbcTemplate jdbcTemplate) { this.jdbcTemplate = jdbcTemplate; }

    // UC-74: Tìm cơ sở hiện tại để tạo yêu cầu điều chuyển mà chưa cập nhật tài sản.
    public UUID assetBranch(UUID assetId) { return jdbcTemplate.query("SELECT branch_id FROM gcmb.asset WHERE id=?",resultSet->resultSet.next()?resultSet.getObject(1,UUID.class):null,assetId); }

    // UC-70: Cung cấp tài sản còn hoạt động để Lễ tân hoặc Quản lý cơ sở báo cáo.
    public List<AssetOption> assets(UUID branch) {
        return jdbcTemplate.query("SELECT a.id,a.code,a.name,r.code room_code,COALESCE(r.name,a.location_note) location FROM gcmb.asset a LEFT JOIN gcmb.room r ON r.id=a.room_id WHERE a.branch_id=? AND a.active AND a.status NOT IN ('IN_TRANSIT','RETIRED') ORDER BY a.code",
            (resultSet, rowNumber) ->new AssetOption(resultSet.getObject("id",UUID.class),resultSet.getString("code"),resultSet.getString("name"),resultSet.getString("room_code"),resultSet.getString("location")),branch);
    }

    // BR-115/BR-116: Ghi metadata chứng từ đã được xác minh bởi dịch vụ lưu trữ.
    public void saveEvidence(StoredFile file, UUID actor) {
        jdbcTemplate.update("INSERT INTO gcmb.attachment(id,object_key,original_name,mime_type,byte_size,sha256,uploaded_by) VALUES(?,?,?,?,?,?,?)",file.id(),file.objectKey(),file.originalName(),file.mimeType(),file.byteSize(),file.sha256(),actor);
    }

    // UC-70: Liên kết chứng cứ với báo cáo thuộc đúng cơ sở.
    public boolean setIncidentEvidence(UUID branch, UUID id, UUID attachment) { return jdbcTemplate.update("UPDATE gcmb.asset_incident SET evidence_id=? WHERE id=? AND branch_id=?",attachment,id,branch)>0; }

    // UC-71: Liên kết chứng từ sửa chữa với kết quả mới nhất của sự cố.
    public boolean setRepairEvidence(UUID branch, UUID id, UUID invoice, UUID transferProof) { return jdbcTemplate.update("UPDATE gcmb.asset_repair p SET invoice_attachment_id=?,transfer_attachment_id=? FROM gcmb.asset_incident i WHERE p.incident_id=i.id AND i.id=? AND i.branch_id=? AND p.created_at=(SELECT max(x.created_at) FROM gcmb.asset_repair x WHERE x.incident_id=i.id)",invoice,transferProof,id,branch)>0; }

    public AttachmentView repairAttachment(UUID branch, UUID id, String kind) {
        String column = "invoice".equals(kind) ? "invoice_attachment_id" : "transfer_attachment_id";
        return jdbcTemplate.query("SELECT a.original_name,a.mime_type,a.object_key FROM gcmb.asset_repair p JOIN gcmb.asset_incident i ON i.id=p.incident_id JOIN gcmb.attachment a ON a.id=p."+column+" WHERE i.id=? AND (?::uuid IS NULL OR i.branch_id=?) ORDER BY p.created_at DESC LIMIT 1",resultSet->resultSet.next()?new AttachmentView(resultSet.getString(1),resultSet.getString(2),resultSet.getString(3)):null,id,branch,branch);
    }
    public record AttachmentView(String originalName,String mimeType,String objectKey) {}

    // UC-72: Hiển thị sự cố cùng tài sản, cơ sở, vị trí và lần sửa mới nhất.
    public List<IncidentView> incidents(UUID branch, String search, String status) {
        return jdbcTemplate.query("""
            SELECT i.id,i.asset_id,a.code asset_code,a.name asset_name,i.branch_id,b.name branch_name,
              a.room_id,r.code room_code,COALESCE(r.name,a.location_note,'—') location,
              i.description,i.room_unusable,i.status,i.handling_plan,i.assessment_note,
              i.severity,i.priority,i.expected_completion_on,i.proposed_solution,i.reported_by,
              COALESCE(NULLIF(btrim(e.full_name),''),u.username) reporter_name,i.closed_by,i.closed_at,
              COALESCE(p.vendor_name,i.service_provider) vendor_name,p.actual_cost,p.finished_at::date completed_on,p.outcome,i.created_at,
              i.service_provider,i.replacement_details,i.estimated_cost,l.note latest_progress_note,
              replacement.id replacement_asset_id,replacement.code replacement_asset_code,replacement.name replacement_asset_name
            FROM gcmb.asset_incident i JOIN gcmb.asset a ON a.id=i.asset_id
            JOIN gcmb.branch b ON b.id=i.branch_id LEFT JOIN gcmb.room r ON r.id=a.room_id
            LEFT JOIN gcmb.user_account u ON u.id=i.reported_by
            LEFT JOIN gcmb.employee e ON e.user_id=u.id
            LEFT JOIN gcmb.asset replacement ON replacement.id=i.replacement_asset_id AND replacement.branch_id=i.branch_id
            LEFT JOIN LATERAL (SELECT vendor_name,actual_cost,finished_at,outcome FROM gcmb.asset_repair x
              WHERE x.incident_id=i.id ORDER BY x.created_at DESC LIMIT 1) p ON true
            LEFT JOIN LATERAL (SELECT note FROM gcmb.asset_incident_progress x
              WHERE x.incident_id=i.id ORDER BY x.created_at DESC LIMIT 1) l ON true
            WHERE (?::uuid IS NULL OR i.branch_id=?) AND (?='' OR i.status=?) AND
              (?='' OR lower(concat_ws(' ',a.code,a.name,i.description,i.assessment_note)) LIKE lower('%'||?||'%'))
            ORDER BY i.created_at DESC,i.id DESC
            """, (rs, rowNumber) -> new IncidentView(
                rs.getObject("id", UUID.class), rs.getObject("asset_id", UUID.class),
                rs.getString("asset_code"), rs.getString("asset_name"), rs.getObject("branch_id", UUID.class),
                rs.getString("branch_name"), rs.getObject("room_id", UUID.class), rs.getString("room_code"),
                rs.getString("location"), rs.getString("description"), rs.getBoolean("room_unusable"),
                rs.getString("status"), rs.getString("handling_plan"), rs.getString("assessment_note"),
                rs.getString("vendor_name"), rs.getBigDecimal("actual_cost"),
                rs.getObject("completed_on", java.time.LocalDate.class), rs.getString("outcome"),
                rs.getObject("created_at", java.time.OffsetDateTime.class), rs.getString("severity"),
                rs.getString("priority"), rs.getObject("expected_completion_on", java.time.LocalDate.class),
                rs.getString("proposed_solution"), rs.getObject("reported_by", UUID.class), rs.getString("reporter_name"),
                rs.getObject("closed_by", UUID.class), rs.getObject("closed_at", java.time.OffsetDateTime.class),
                rs.getString("service_provider"), rs.getString("replacement_details"), rs.getBigDecimal("estimated_cost"),
                rs.getObject("replacement_asset_id", UUID.class), rs.getString("replacement_asset_code"),
                rs.getString("replacement_asset_name"), rs.getString("latest_progress_note")),
            branch, branch, status, status, search, search);
    }

    // UC-70: Lưu báo cáo cùng người báo và trạng thái ban đầu theo vai trò.
    public UUID createIncident(UUID branch, UUID actor, String role, IncidentCommand command) {
        String initialStatus="RECEPTIONIST".equals(role)?"WAITING_APPROVAL":"IN_PROGRESS";
        String provider = command.serviceProvider();
        UUID id = jdbcTemplate.queryForObject("""
            INSERT INTO gcmb.asset_incident(asset_id,branch_id,reported_by,description,room_unusable,status,severity,priority,
                expected_completion_on,handling_plan,service_provider,replacement_details,estimated_cost,proposed_solution)
            SELECT a.id,a.branch_id,?,?,?,?,?,?,?,?,?,?,?,? FROM gcmb.asset a
            WHERE a.id=? AND a.branch_id=? AND a.active RETURNING id
            """, UUID.class, actor, command.description().trim(), command.roomUnusable(), initialStatus,
            command.severity(), command.priority(), command.expectedCompletionOn(), command.handlingPlan(),
            provider == null || provider.isBlank() ? null : provider.trim(), command.replacementDetails(),
            command.estimatedCost(), command.proposedSolution(), command.assetId(), branch);
        jdbcTemplate.update("INSERT INTO gcmb.asset_incident_progress(incident_id,logged_by,status,note,expected_completion_on) VALUES(?,?,?,?,?)",id,actor,initialStatus,command.description().trim(),command.expectedCompletionOn());
        return id;
    }

    public boolean review(UUID branch, UUID actor, UUID id, ReviewCommand command) {
        String next = command.approved() ? "IN_PROGRESS" : "REJECTED";
        String note = command.note() == null || command.note().isBlank() ? null : command.note().trim();
        int updated = jdbcTemplate.update("""
            UPDATE gcmb.asset_incident SET status=?,assessed_by=?,assessed_at=CURRENT_TIMESTAMP,
                assessment_note=COALESCE(?,assessment_note)
            WHERE id=? AND branch_id=? AND status IN ('WAITING_APPROVAL','REPORTED')
            """, next, actor, note, id, branch);
        if (updated > 0) jdbcTemplate.update("""
            INSERT INTO gcmb.asset_incident_progress(incident_id,logged_by,status,note,expected_completion_on)
            SELECT id,?,status,?,expected_completion_on FROM gcmb.asset_incident WHERE id=?
            """, actor, note == null ? "Đã duyệt báo cáo sự cố." : note, id);
        return updated>0;
    }
    public String incidentPlan(UUID branch, UUID id) { return jdbcTemplate.query("SELECT handling_plan FROM gcmb.asset_incident WHERE id=? AND branch_id=?",resultSet->resultSet.next()?resultSet.getString(1):null,id,branch); }

    public boolean suggest(UUID branch, UUID actor, UUID id, String solution) {
        int updated=jdbcTemplate.update("UPDATE gcmb.asset_incident SET proposed_solution=? WHERE id=? AND branch_id=? AND status<>'CLOSED'", solution.trim(), id, branch);
        if(updated>0) jdbcTemplate.update("INSERT INTO gcmb.asset_incident_progress(incident_id,logged_by,status,note,expected_completion_on) SELECT id,?,status,?,expected_completion_on FROM gcmb.asset_incident WHERE id=?",actor,"Đề xuất: "+solution.trim(),id);
        return updated>0;
    }
    public void logProgress(UUID actor, UUID id, String status, String note, java.time.LocalDate expectedOn) { jdbcTemplate.update("INSERT INTO gcmb.asset_incident_progress(incident_id,logged_by,status,note,expected_completion_on) VALUES(?,?,?,?,?)",id,actor,status,note,expectedOn); }
    public boolean progress(UUID branch, UUID actor, UUID id, ProgressCommand command) {
        int updated=jdbcTemplate.update("UPDATE gcmb.asset_incident SET status=?,expected_completion_on=? WHERE id=? AND branch_id=? AND status IN ('IN_PROGRESS','ASSESSED')",command.status(),command.expectedCompletionOn(),id,branch);
        if(updated>0) jdbcTemplate.update("INSERT INTO gcmb.asset_incident_progress(incident_id,logged_by,status,note,expected_completion_on) VALUES(?,?,?,?,?)",id,actor,command.status(),command.note().trim(),command.expectedCompletionOn());
        return updated>0;
    }
    public List<ProgressView> progress(UUID branch, UUID id) { return jdbcTemplate.query("SELECT p.id,p.logged_by,p.status,p.note,p.expected_completion_on,p.created_at FROM gcmb.asset_incident_progress p JOIN gcmb.asset_incident i ON i.id=p.incident_id WHERE i.id=? AND (?::uuid IS NULL OR i.branch_id=?) ORDER BY p.created_at",(resultSet, rowNumber) ->new ProgressView(resultSet.getObject("id",UUID.class),resultSet.getObject("logged_by",UUID.class),resultSet.getString("status"),resultSet.getString("note"),resultSet.getObject("expected_completion_on",java.time.LocalDate.class),resultSet.getObject("created_at",java.time.OffsetDateTime.class)),id,branch,branch); }
    public boolean close(UUID branch, UUID actor, UUID id, String note) {
        int updated=jdbcTemplate.update("UPDATE gcmb.asset_incident SET status='CLOSED',closed_by=?,closed_at=CURRENT_TIMESTAMP WHERE id=? AND branch_id=? AND (status='VERIFIED' OR (status='ASSESSED' AND handling_plan IN ('NO_ACTION','REPLACE')))",actor,id,branch);
        if(updated>0) jdbcTemplate.update("INSERT INTO gcmb.asset_incident_progress(incident_id,logged_by,status,note) VALUES(?,?,'CLOSED',?)",id,actor,note.trim());
        return updated>0;
    }

    // UC-73: Lưu đánh giá, thông tin kế hoạch và nhật ký trong cùng câu lệnh.
    public int assess(UUID branch, UUID actor, UUID id, AssessmentCommand command) {
        AssessmentPlanningDetails details = command.planningDetails();
        boolean updateDetails = details != null;
        String provider = updateDetails && details.serviceProvider() != null ? details.serviceProvider().strip() : "";
        UUID replacementId = "REPLACE".equals(command.plan()) ? command.replacementAssetId() : null;
        return jdbcTemplate.update("""
            WITH assessed AS (
                UPDATE gcmb.asset_incident i
                SET handling_plan=?, assessment_note=?, replacement_asset_id=?, assessed_by=?,
                    assessed_at=CURRENT_TIMESTAMP, status='ASSESSED',
                    service_provider=CASE WHEN ? THEN ? ELSE i.service_provider END,
                    expected_completion_on=CASE WHEN ? THEN ? ELSE i.expected_completion_on END,
                    estimated_cost=CASE WHEN ? THEN ? ELSE i.estimated_cost END
                WHERE i.id=? AND i.branch_id=? AND i.status IN ('IN_PROGRESS','ASSESSED')
                  AND (? <> 'REPLACE' OR EXISTS (
                      SELECT 1 FROM gcmb.asset a WHERE a.id=? AND a.branch_id=i.branch_id AND a.active
                  ))
                RETURNING i.id,i.status,i.assessment_note,i.expected_completion_on
            )
            INSERT INTO gcmb.asset_incident_progress(incident_id,logged_by,status,note,expected_completion_on)
            SELECT id,?,status,assessment_note,expected_completion_on FROM assessed
            """, command.plan(), command.note().strip(), replacementId, actor,
            updateDetails, provider.isEmpty() ? null : provider,
            updateDetails, updateDetails ? details.expectedCompletionOn() : null,
            updateDetails, updateDetails ? details.estimatedCost() : null,
            id, branch, command.plan(), replacementId, actor);
    }

    // BR-43: Khi báo cáo ảnh hưởng khả dụng phòng, chuyển phòng sang bảo trì và lưu lịch sử trạng thái.
    public void markRoomMaintenance(UUID branch, UUID actor, UUID incidentId, String reason) {
        List<RoomStatus> rooms=jdbcTemplate.query("SELECT r.id,r.operating_status FROM gcmb.asset_incident i JOIN gcmb.asset a ON a.id=i.asset_id JOIN gcmb.room r ON r.id=a.room_id AND r.branch_id=i.branch_id WHERE i.id=? AND i.branch_id=? AND i.room_unusable AND r.operating_status<>'UNDER_MAINTENANCE'",(resultSet, rowNumber) ->new RoomStatus(resultSet.getObject("id",UUID.class),resultSet.getString("operating_status")),incidentId,branch);
        for(RoomStatus room:rooms) {
            String reasonText="Sự cố thiết bị: "+reason;
            jdbcTemplate.update("UPDATE gcmb.room SET operating_status='UNDER_MAINTENANCE',status_reason=?,expected_ready_at=NULL WHERE id=? AND branch_id=?",reasonText,room.id(),branch);
            jdbcTemplate.update("INSERT INTO gcmb.room_operating_status_history(room_id,branch_id,previous_status,new_status,reason,expected_ready_at,changed_by) VALUES(?,?,?,'UNDER_MAINTENANCE',?,NULL,?)",room.id(),branch,room.status(),reasonText,actor);
        }
    }

    private record RoomStatus(UUID id,String status) {}

    // UC-71/BR-45: Chỉ cho lưu nghiệm thu từ luồng sửa chữa đã được đánh giá.
    public int repair(UUID branch, UUID id, UUID actor, RepairCommand command) {
        return jdbcTemplate.update("WITH target AS (SELECT i.id,COALESCE((SELECT MIN(p.created_at) FROM gcmb.asset_incident_progress p WHERE p.incident_id=i.id AND p.status='IN_PROGRESS'),i.created_at) started_at FROM gcmb.asset_incident i WHERE i.id=? AND i.branch_id=? AND i.status='IN_PROGRESS' AND i.handling_plan IN ('REPAIR','REPLACE') FOR UPDATE), ins AS (INSERT INTO gcmb.asset_repair(incident_id,vendor_name,actual_cost,started_at,finished_at,outcome,verified_by,verified_at) SELECT id,?,?,started_at,?::date::timestamptz,?, ?,CURRENT_TIMESTAMP FROM target RETURNING incident_id) UPDATE gcmb.asset_incident i SET status='VERIFIED' FROM ins WHERE i.id=ins.incident_id",id,branch,command.vendorName().trim(),command.actualCost(),command.completedOn(),command.outcome().trim(),actor);
    }

    // UC-71: Cập nhật tình trạng tài sản sau khi ghi nhận kết quả đã nghiệm thu.
    public int updateAssetCondition(UUID branch, UUID incidentId, String condition) {
        return jdbcTemplate.update("UPDATE gcmb.asset a SET status=? FROM gcmb.asset_incident i WHERE i.id=? AND i.branch_id=? AND i.asset_id=a.id",condition,incidentId,branch);
    }

    // BR-44: Đồng bộ tình trạng tài sản với phương án sửa hoặc thay thế đã đánh giá.
    public void updateAssetForPlan(UUID branch, UUID id, String plan) {
        String status="REPAIR".equals(plan)?"REPAIRING":"BROKEN";
        if(!"NO_ACTION".equals(plan)) jdbcTemplate.update("UPDATE gcmb.asset a SET status=? FROM gcmb.asset_incident i WHERE i.id=? AND i.branch_id=? AND i.asset_id=a.id",status,id,branch);
    }

    // UC-74: Tạo yêu cầu nhưng giữ nguyên cơ sở của tài sản đến khi bên nhận xác nhận.
    public UUID createTransfer(UUID asset, UUID from, UUID to, UUID actor, String reason, LocalDate transferDate) {
        return jdbcTemplate.queryForObject("""
            INSERT INTO gcmb.asset_transfer(asset_id,from_branch_id,to_branch_id,initiated_by,reason,transfer_date,status)
            SELECT a.id,a.branch_id,?,?,?,?,'REQUESTED' FROM gcmb.asset a
            WHERE a.id=? AND a.branch_id=? AND a.active AND a.status<>'IN_TRANSIT'
            RETURNING id
            """, UUID.class, to, actor, reason.trim(), transferDate, asset, from);
    }

    // UC-75: Chỉ nguồn chuyển xác nhận bàn giao, sau đó thiết bị ở trạng thái IN_TRANSIT.
    public int handover(UUID id, UUID branch, UUID actor) {
        return jdbcTemplate.update("WITH x AS (UPDATE gcmb.asset_transfer SET status='IN_TRANSIT',handed_over_by=?,handed_over_at=CURRENT_TIMESTAMP WHERE id=? AND from_branch_id=? AND status='REQUESTED' RETURNING asset_id) UPDATE gcmb.asset a SET status='IN_TRANSIT' FROM x WHERE a.id=x.asset_id",actor,id,branch);
    }

    public boolean awaitingHandover(UUID id, UUID destination) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
            "SELECT EXISTS(SELECT 1 FROM gcmb.asset_transfer WHERE id=? AND to_branch_id=? AND status='REQUESTED')",
            Boolean.class, id, destination));
    }

    public UUID transferBranch(UUID id, boolean source) {
        String column = source ? "from_branch_id" : "to_branch_id";
        return jdbcTemplate.query("SELECT " + column + " FROM gcmb.asset_transfer WHERE id=?",
            resultSet -> resultSet.next() ? resultSet.getObject(1, UUID.class) : null, id);
    }

    // UC-76: Chuyển cơ sở, gỡ vị trí cũ và gán phòng nhận nếu có sau hai xác nhận.
    public int receive(UUID id, UUID branch, UUID actor, UUID room) {
        return jdbcTemplate.update("""
            WITH received AS (
                UPDATE gcmb.asset_transfer t
                SET status='COMPLETED',received_by=?,received_at=CURRENT_TIMESTAMP,to_room_id=?
                WHERE t.id=? AND t.to_branch_id=? AND t.status='IN_TRANSIT'
                  AND (CAST(? AS uuid) IS NULL OR EXISTS (
                      SELECT 1 FROM gcmb.room r WHERE r.id=? AND r.branch_id=t.to_branch_id AND r.operating_status<>'INACTIVE'
                  ))
                RETURNING t.asset_id,t.to_branch_id,t.to_room_id
            )
            UPDATE gcmb.asset a
            SET branch_id=received.to_branch_id,room_id=received.to_room_id,location_note=NULL,status='IN_USE'
            FROM received WHERE a.id=received.asset_id
            """, actor, room, id, branch, room, room);
    }

    // UC-74–UC-76: Liệt kê theo cơ sở liên quan hoặc toàn chuỗi khi cấp cao không chọn cơ sở.
    public List<TransferView> transfers(UUID branch) {
        return jdbcTemplate.query("""
            SELECT t.id,t.asset_id,a.code AS asset_code,a.name AS asset_name,
                   t.from_branch_id,f.name AS from_name,t.to_branch_id,d.name AS to_name,
                   t.to_room_id,r.code AS to_room_code,t.reason,t.status,t.created_at,
                   COALESCE(t.transfer_date,(t.created_at AT TIME ZONE 'Asia/Ho_Chi_Minh')::date) AS transfer_date
            FROM gcmb.asset_transfer t
            JOIN gcmb.asset a ON a.id=t.asset_id
            JOIN gcmb.branch f ON f.id=t.from_branch_id JOIN gcmb.branch d ON d.id=t.to_branch_id
            LEFT JOIN gcmb.room r ON r.id=t.to_room_id
            WHERE (?::uuid IS NULL OR t.from_branch_id=? OR t.to_branch_id=?)
            ORDER BY t.created_at DESC,t.id DESC
            """, (row, rowNumber) -> new TransferView(row.getObject("id", UUID.class), row.getObject("asset_id", UUID.class),
                row.getString("asset_code"), row.getString("asset_name"), row.getObject("from_branch_id", UUID.class),
                row.getString("from_name"), row.getObject("to_branch_id", UUID.class), row.getString("to_name"),
                row.getObject("to_room_id", UUID.class), row.getString("to_room_code"), row.getString("reason"),
                row.getString("status"), row.getObject("created_at", OffsetDateTime.class), row.getObject("transfer_date", LocalDate.class)),
            branch, branch, branch);
    }
}
