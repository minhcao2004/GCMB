/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: TrongNV
 * Created: 28/10
 * Description: Quy tắc phân quyền và vòng đời sự cố, sửa chữa, điều chuyển UC70–UC76.
 */
package com.gcmb.backend.inventory.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.*;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

@Service
public class EquipmentIncidentService {
    private static final ZoneId TRANSFER_TIME_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final BigDecimal MAX_ESTIMATED_COST = new BigDecimal("999999999999999999");
    private final EquipmentIncidentRepository equipmentIncidentRepository;
    private final EquipmentAssetFileStorageService equipmentAssetFileStorageService;
    // UC-70–UC-76: Dùng chung dịch vụ phạm vi dữ liệu cho các luồng bảo trì và điều chuyển.
    public EquipmentIncidentService(EquipmentIncidentRepository equipmentIncidentRepository, EquipmentAssetFileStorageService equipmentAssetFileStorageService) { this.equipmentIncidentRepository = equipmentIncidentRepository; this.equipmentAssetFileStorageService=equipmentAssetFileStorageService; }

    // BR-41/BR-177: Nhân viên chỉ thao tác trên cơ sở được gán; HQ chỉ xem/báo cáo khi chỉ định cơ sở.
    private UUID branch(Identity actor, UUID requested) {
        return branch(actor, requested, "xem", "sự cố thiết bị");
    }

    private UUID branch(Identity actor, UUID requested, String action, String entity) {
        if (actor == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Vui lòng đăng nhập lại");
        if (Set.of("BRANCH_MANAGER","RECEPTIONIST").contains(actor.role())) {
            if(actor.branchId()==null || (requested!=null && !actor.branchId().equals(requested))) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Bạn không có quyền " + action + " đối với " + entity + ".");
            return actor.branchId();
        }
        if("HEAD_OFFICE_MANAGER".equals(actor.role())) return requested;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Bạn không có quyền " + action + " đối với " + entity + ".");
    }

    // UC-72: Trả tiến độ sự cố theo branch, tìm theo mã/tên thiết bị hoặc mô tả.
    public List<IncidentView> incidents(Identity actor, UUID branch, String search, String status) { return equipmentIncidentRepository.incidents(branch(actor,branch),search==null?"":search.trim(),status==null?"":status); }
    // UC-70: Danh sách thiết bị báo cáo trong phạm vi được cấp.
    public List<AssetOption> assets(Identity actor, UUID requested) { return equipmentIncidentRepository.assets(branch(actor,requested)); }
    // UC-70/BR-111: Tạo báo cáo đủ mô tả, trong đúng chi nhánh và gắn với tài sản đang hoạt động.
    @Transactional public UUID create(Identity actor, UUID requested, IncidentCommand command, MultipartFile evidence) {
        UUID branch=branch(actor,requested,"báo cáo","sự cố thiết bị");
        boolean managerReport = "BRANCH_MANAGER".equals(actor.role());
        if(command==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung thông tin báo cáo sự cố.");
        if(command.assetId()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung thiết bị.");
        if(command.description()==null || command.description().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung mô tả sự cố.");
        if(command.severity()==null || !Set.of("LOW","MEDIUM","HIGH","CRITICAL").contains(command.severity())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung mức độ nghiêm trọng hợp lệ.");
        if(command.priority()==null || !Set.of("LOW","NORMAL","HIGH","URGENT").contains(command.priority())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung mức độ ưu tiên hợp lệ.");
        if (managerReport && command.expectedCompletionOn() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung ngày dự kiến hoàn thành.");
        validateExpectedDate(command.expectedCompletionOn());
        if (managerReport && command.handlingPlan() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung phương án xử lý.");
        if (command.handlingPlan() != null && !Set.of("REPAIR","REPLACE").contains(command.handlingPlan())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung phương án xử lý hợp lệ.");
        String serviceProvider = command.serviceProvider();
        if (managerReport && (serviceProvider == null || serviceProvider.isBlank())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung đơn vị sửa chữa/thay thế.");
        if (serviceProvider != null && serviceProvider.trim().length() > 200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Đơn vị sửa chữa/thay thế chỉ được chứa tối đa 200 ký tự.");
        if(command.estimatedCost()!=null && command.estimatedCost().signum()<0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Chi phí dự kiến phải lớn hơn hoặc bằng 0.");
        if("REPLACE".equals(command.handlingPlan()) && (command.replacementDetails()==null || command.replacementDetails().isBlank())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung mô tả thiết bị thay thế.");
        if(!Set.of("RECEPTIONIST","BRANCH_MANAGER").contains(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Bạn không có quyền báo cáo đối với sự cố thiết bị.");
        try {
            UUID id=equipmentIncidentRepository.createIncident(branch,actor.id(),actor.role(),command);
            if(id==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Thiết bị không thuộc cơ sở hoặc đã ngừng sử dụng");
            if(command.roomUnusable()) equipmentIncidentRepository.markRoomMaintenance(branch,actor.id(),id,"Phòng không thể phục vụ");
            if(managerReport) equipmentIncidentRepository.updateAssetForPlan(branch,id,command.handlingPlan());
            if(evidence!=null&&!evidence.isEmpty()) {
                var file=equipmentAssetFileStorageService.store(evidence, "su-co-thiet-bi");
                try {
                    equipmentIncidentRepository.saveEvidence(file,actor.id());
                    if(!equipmentIncidentRepository.setIncidentEvidence(branch,id,file.id())) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy báo cáo sự cố");
                } catch(RuntimeException e) {
                    equipmentAssetFileStorageService.deleteQuietly(file.objectKey());
                    throw e;
                }
            }
            return id;
        }
        catch(org.springframework.dao.EmptyResultDataAccessException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Thiết bị không thuộc cơ sở hoặc đã ngừng sử dụng");}
    }
    public List<ProgressView> progress(Identity actor, UUID requested, UUID id) { return equipmentIncidentRepository.progress(branch(actor,requested),id); }
    // Xem chứng từ sửa chữa lấy hóa đơn hoặc chứng từ chuyển khoản trong phạm vi được quyền xem.
    public com.gcmb.backend.inventory.dto.EquipmentAssetDtos.ImageContent repairAttachment(Identity actor, UUID id, String kind) {
        if (!Set.of("invoice","transfer-proof").contains(kind)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy chứng từ");
        var metadata=equipmentIncidentRepository.repairAttachment(branch(actor,null),id,"invoice".equals(kind)?"invoice":"transfer");
        if(metadata==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Chưa có chứng từ này");
        try { return new com.gcmb.backend.inventory.dto.EquipmentAssetDtos.ImageContent(metadata.originalName(),metadata.mimeType(),equipmentAssetFileStorageService.read(metadata.objectKey())); }
        catch(java.io.IOException e) { throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy file chứng từ"); }
    }
    // Duyệt báo cáo sự cố chuyển sự cố đang chờ sang IN_PROGRESS. Từ chối chuyển sang REJECTED.
    @Transactional public void review(Identity actor, UUID requested, UUID id, ReviewCommand command) {
        UUID branchId=branch(actor,requested,"duyệt","sự cố thiết bị"); manager(actor,"duyệt");
        if (command == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng bổ sung quyết định duyệt báo cáo.");
        if (!command.approved() && (command.note() == null || command.note().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng bổ sung lý do từ chối.");
        }
        if(!equipmentIncidentRepository.review(branchId,actor.id(),id,command)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Sự cố không còn chờ duyệt hoặc không thuộc cơ sở này");
        if (command.approved()) {
            String plan = equipmentIncidentRepository.incidentPlan(branchId, id);
            if ("REPAIR".equals(plan) || "REPLACE".equals(plan)) equipmentIncidentRepository.updateAssetForPlan(branchId, id, plan);
        }
    }
    // Đề xuất thêm phương án sự cố lưu nội dung do lễ tân gửi vào tiến trình xử lý.
    @Transactional public void suggest(Identity actor, UUID requested, UUID id, String solution) {
        UUID branchId=branch(actor,requested);
        if(!"RECEPTIONIST".equals(actor.role()) || solution==null || solution.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nhân viên cần nhập phương án đề xuất");
        if(!equipmentIncidentRepository.suggest(branchId,actor.id(),id,solution)) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy sự cố đang mở");
    }
    // Đóng sự cố thiết bị sau nghiệm thu hoặc theo phương án không cần xử lý hay thay thế đã đánh giá.
    @Transactional public void close(Identity actor, UUID requested, UUID id, String note) {
        UUID branchId=branch(actor,requested,"đóng","sự cố thiết bị"); manager(actor,"đóng");
        if(note==null || note.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Nhập ghi chú đóng sự cố");
        if(!equipmentIncidentRepository.close(branchId,actor.id(),id,note)) throw new ResponseStatusException(HttpStatus.CONFLICT,"Thiết bị chưa được xác nhận sửa chữa đạt yêu cầu. Chưa thể đưa thiết bị trở lại sử dụng bình thường hoặc đóng sự cố.");
    }
    // UC-73/BR-42/BR-44: Chỉ quản lý cơ sở được ghi kế hoạch sửa chữa hoặc thay thế.
    @Transactional public void assess(Identity actor, UUID requested, UUID id, AssessmentCommand command) {
        UUID branchId=branch(actor,requested,"đánh giá","sự cố thiết bị"); manager(actor,"đánh giá");
        if(command==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung thông tin đánh giá sự cố.");
        if(command.plan()==null || !Set.of("REPAIR","REPLACE","NO_ACTION").contains(command.plan())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung phương án đánh giá hợp lệ.");
        if(command.note()==null || command.note().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung ghi chú đánh giá.");
        if("REPLACE".equals(command.plan()) && command.replacementAssetId()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung thiết bị thay thế đã đăng ký.");
        AssessmentPlanningDetails details = command.planningDetails();
        if (details != null) {
            validateExpectedDate(details.expectedCompletionOn());
            if (details.serviceProvider() != null && details.serviceProvider().strip().length() > 200) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Đơn vị sửa chữa/thay thế chỉ được chứa tối đa 200 ký tự.");
            }
            var estimatedCost = details.estimatedCost();
            if (estimatedCost != null && (estimatedCost.signum() < 0 || estimatedCost.stripTrailingZeros().scale() > 0
                    || estimatedCost.compareTo(MAX_ESTIMATED_COST) > 0)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chi phí dự kiến phải là số nguyên không âm và tối đa 18 chữ số.");
            }
        }
        if(equipmentIncidentRepository.assess(branchId,actor.id(),id,command)==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Sự cố không còn ở trạng thái có thể đánh giá hoặc thiết bị thay thế không hợp lệ");
        if ("NO_ACTION".equals(command.plan())) {
            equipmentIncidentRepository.close(branchId,actor.id(),id,command.note());
            return;
        }
        equipmentIncidentRepository.updateAssetForPlan(branchId,id,command.plan());
        equipmentIncidentRepository.markRoomMaintenance(branchId,actor.id(),id,command.note().trim());
    }

    private void validateExpectedDate(LocalDate date) {
        if (date != null && date.isBefore(LocalDate.now(TRANSFER_TIME_ZONE))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ngày dự kiến hoàn thành phải từ hôm nay trở đi.");
        }
    }
    // UC-71/BR-45/BR-46/BR-205: Chỉ xác nhận sửa chữa khi đủ kết quả, chi phí, ngày hoàn tất và tình trạng.
    @Transactional public RepairOutcomeState repair(Identity actor, UUID requested, UUID id, RepairCommand command, MultipartFile invoice, MultipartFile transferProof) {
        return saveRepair(actor,requested,id,command,invoice,transferProof,null);
    }

    @Transactional public RepairOutcomeState updateRepair(Identity actor, UUID id, RepairCommand command, MultipartFile invoice,
            MultipartFile transferProof, OffsetDateTime version) {
        if (version==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Thiếu phiên bản kết quả sửa chữa.");
        return saveRepair(actor,null,id,command,invoice,transferProof,version);
    }

    private RepairOutcomeState saveRepair(Identity actor, UUID requested, UUID id, RepairCommand command, MultipartFile invoice,
            MultipartFile transferProof, OffsetDateTime version) {
        UUID branchId=branch(actor,requested,"ghi nhận kết quả sửa chữa","sự cố thiết bị"); manager(actor,"ghi nhận kết quả sửa chữa");
        if(command==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung thông tin kết quả sửa chữa.");
        if(command.vendorName()==null || command.vendorName().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung đơn vị sửa chữa.");
        if(command.vendorName().strip().length()>200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Đơn vị sửa chữa chỉ được chứa tối đa 200 ký tự.");
        if(command.outcome()==null || command.outcome().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung kết quả sửa chữa.");
        if(command.actualCost()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung chi phí sửa chữa thực tế.");
        if(command.actualCost().signum()<0 || command.actualCost().stripTrailingZeros().scale()>0
                || command.actualCost().compareTo(MAX_ESTIMATED_COST)>0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Chi phí thực tế phải là số nguyên không âm và tối đa 18 chữ số.");
        if(command.completedOn()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung ngày hoàn tất sửa chữa.");
        if(command.completedOn().isAfter(LocalDate.now(TRANSFER_TIME_ZONE))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Ngày hoàn tất sửa chữa không được sau hôm nay.");
        if(command.assetCondition()==null || !Set.of("IN_USE","REPAIRING").contains(command.assetCondition())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Chọn Sẵn sàng sử dụng hoặc Cần sửa tiếp.");

        // Lần nghiệm thu đầu và lần sửa kết quả dùng chung kiểm tra nghiệp vụ. Khi sửa, gửi phiên bản kết quả để phát hiện thay đổi đồng thời.
        boolean editing=version!=null;
        String status=equipmentIncidentRepository.lockIncidentForRepair(branchId,id);
        if(status==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy sự cố trong cơ sở.");
        var previous=editing ? equipmentIncidentRepository.latestRepair(id) : null;
        if (editing && (!Set.of("VERIFIED","CLOSED").contains(status) || previous==null)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Sự cố chưa có kết quả sửa chữa để cập nhật.");
        }
        if (editing && !version.isEqual(previous.version())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Kết quả đã thay đổi. Vui lòng tải lại chi tiết sự cố.");
        }
        if (!editing && !Set.of("ASSESSED","IN_PROGRESS").contains(status)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Sự cố không ở trạng thái ghi nhận kết quả lần đầu.");
        }

        UUID savedInvoice=previous==null ? null : previous.invoiceId();
        UUID savedTransfer=previous==null ? null : previous.transferId();
        if ((invoice==null || invoice.isEmpty()) && savedInvoice==null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung hóa đơn sửa chữa.");
        if ((transferProof==null || transferProof.isEmpty()) && savedTransfer==null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung chứng từ chuyển khoản.");
        UUID invoiceId=saveRepairDocument(invoice,savedInvoice,actor.id());
        UUID transferId=saveRepairDocument(transferProof,savedTransfer,actor.id());

        if (editing) {
            if (equipmentIncidentRepository.updateRepair(previous.id(),actor.id(),command,invoiceId,transferId)==0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"Ngày hoàn tất sửa chữa phải từ ngày bắt đầu xử lý đến hôm nay.");
        } else if (equipmentIncidentRepository.repair(branchId,id,actor.id(),command,invoiceId,transferId)==0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Cần đánh giá phương án sửa chữa hoặc thay thế trước khi lưu kết quả.");
        }
        if (equipmentIncidentRepository.updateAssetCondition(branchId,id,command.assetCondition())>0) {
            if ("IN_USE".equals(command.assetCondition())) equipmentIncidentRepository.reopenRoomAfterRepair(branchId,actor.id(),id);
            else equipmentIncidentRepository.markRoomMaintenance(branchId,actor.id(),id,"Thiết bị cần sửa tiếp");
        }
        equipmentIncidentRepository.logProgress(actor.id(),id,editing ? status : "VERIFIED",
            (editing ? "Cập nhật kết quả: " : "") + command.outcome().strip(),command.completedOn());
        var saved=equipmentIncidentRepository.latestRepair(id);
        return new RepairOutcomeState(saved.version(),saved.invoiceId()!=null,saved.transferId()!=null);
    }

    private UUID saveRepairDocument(MultipartFile file, UUID previous, UUID actor) {
        if (file==null || file.isEmpty()) return previous;
        var stored=equipmentAssetFileStorageService.store(file,"su-co-thiet-bi");
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if(status!=STATUS_COMMITTED) equipmentAssetFileStorageService.deleteQuietly(stored.objectKey());
                }
            });
        equipmentIncidentRepository.saveEvidence(stored,actor);
        return stored.id();
    }
    // BR-42: Trạng thái sửa chữa/đánh giá chỉ do Branch Manager điều chỉnh.
    private void manager(Identity actor, String action) { if(actor==null || !"BRANCH_MANAGER".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Bạn không có quyền " + action + " đối với sự cố thiết bị."); }
    // UC-74/BR-48: Chỉ quản lý cấp cao có thể mở yêu cầu điều chuyển.
    @Transactional public UUID transfer(Identity actor, TransferCommand command) {
        if(actor==null || !"HEAD_OFFICE_MANAGER".equals(actor.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Bạn không có quyền tạo yêu cầu điều chuyển đối với thiết bị.");
        if(command==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung thông tin điều chuyển thiết bị.");
        if(command.assetId()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung thiết bị.");
        if(command.toBranchId()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung cơ sở nhận.");
        if(command.reason()==null || command.reason().isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Vui lòng bổ sung lý do điều chuyển.");
        UUID sourceBranch = equipmentIncidentRepository.assetBranch(command.assetId());
        if (sourceBranch == null || sourceBranch.equals(command.toBranchId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cơ sở nhận phải khác cơ sở hiện tại của thiết bị");
        }
        LocalDate transferDate = command.transferDate() != null ? command.transferDate() : LocalDate.now(TRANSFER_TIME_ZONE);
        try {
            UUID id = equipmentIncidentRepository.createTransfer(command.assetId(), sourceBranch, command.toBranchId(),
                actor.id(), command.reason(), transferDate);
            if (id == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Thiết bị không thể điều chuyển");
            return id;
        } catch (org.springframework.dao.DataAccessException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Thiết bị không thể điều chuyển hoặc đang có yêu cầu điều chuyển khác");
        }
    }
    // UC-75: Handover chỉ được xác nhận bởi quản lý cơ sở nguồn.
    public void handover(Identity actor, UUID id) {
        UUID branchId=transferScope(actor,id,true,"xác nhận bàn giao");
        if(equipmentIncidentRepository.handover(id,branchId,actor.id())==0) throw new ResponseStatusException(HttpStatus.CONFLICT,"Chưa thể xác nhận kết quả bàn giao. Vui lòng kiểm tra lại trạng thái của phiếu điều chuyển trước khi thực hiện lại.");
    }
    // UC-76/BR-49/BR-50: Cơ sở đích xác nhận nhận sau bàn giao, có thể để trống phòng nhận.
    public void receive(Identity actor, UUID id, TransferReceiptCommand command) {
        UUID branchId = transferScope(actor, id, false, "xác nhận tiếp nhận");
        UUID roomId = command == null ? null : command.toRoomId();
        String locationNote = command == null || command.note() == null ? "" : command.note().strip();
        if (roomId == null && locationNote.isEmpty()) {
            if (equipmentIncidentRepository.awaitingHandover(id, branchId))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Chưa thể xác nhận nhận thiết bị vì cơ sở gửi chưa xác nhận bàn giao.");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vui lòng chọn phòng nhận hoặc nhập vị trí nhận thiết bị.");
        }
        if (locationNote.length() > 200)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vị trí nhận thiết bị chỉ được chứa tối đa 200 ký tự.");
        if (equipmentIncidentRepository.receive(id, branchId, actor.id(), roomId, locationNote.isEmpty() ? null : locationNote) == 0) {
            // BR-49 / MSG82: cơ sở nguồn phải bàn giao trước khi cơ sở đích xác nhận nhận.
            if (equipmentIncidentRepository.awaitingHandover(id, branchId)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Chưa thể xác nhận nhận thiết bị vì cơ sở gửi chưa xác nhận bàn giao.");
            }
            String message = roomId == null ? "Chưa thể xác nhận nhận thiết bị. Vui lòng kiểm tra trạng thái phiếu điều chuyển."
                : "Chưa thể xác nhận nhận thiết bị. Vui lòng kiểm tra trạng thái phiếu và phòng nhận.";
            throw new ResponseStatusException(HttpStatus.CONFLICT, message);
        }
    }
    // BR-200: quản lý cơ sở chỉ xác nhận bàn giao hoặc nhận thiết bị của cơ sở được gán.
    private UUID transferScope(Identity actor, UUID id, boolean source, String action) {
        String message="Bạn không có quyền " + action + " đối với phiếu điều chuyển.";
        if(actor==null || !"BRANCH_MANAGER".equals(actor.role()) || actor.branchId()==null)
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,message);
        UUID owner=equipmentIncidentRepository.transferBranch(id,source);
        if(owner!=null && !owner.equals(actor.branchId())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,message);
        return actor.branchId();
    }
    // UC-74–UC-76: HQ chọn cơ sở xem; quản lý cơ sở xem lịch sử và tác vụ liên quan.
    public List<TransferView> transfers(Identity actor, UUID requested) { return equipmentIncidentRepository.transfers(branch(actor,requested,"xem","phiếu điều chuyển")); }
}
