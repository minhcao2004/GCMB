package com.gcmb.backend.inventory.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.EquipmentIncidentDtos.*;
import com.gcmb.backend.inventory.repository.EquipmentIncidentRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

class EquipmentIncidentLifecycleTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID OTHER=UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final UUID ASSET=UUID.fromString("10d27c9e-fedb-aefa-d9f0-3d402df0ece7");
    private final EquipmentIncidentRepository repository=mock(EquipmentIncidentRepository.class);
    private final EquipmentIncidentService service=new EquipmentIncidentService(repository,null);

    @Test
    void repair_completedWithBothDocuments_reopensTheRoomAndKeepsCommittedFiles() throws Exception {
        var storage = mock(EquipmentAssetFileStorageService.class);
        var workflow = new EquipmentIncidentService(repository, storage);
        var manager = actor("BRANCH_MANAGER");
        var command = repairCommand("IN_USE");
        var invoice = new MockMultipartFile("invoice", "invoice.pdf", "application/pdf", new byte[]{1});
        var transfer = new MockMultipartFile("transferProof", "transfer.pdf", "application/pdf", new byte[]{2});
        var first = stored(invoice, "invoice-object");
        var second = stored(transfer, "transfer-object");
        when(storage.store(invoice, "su-co-thiet-bi")).thenReturn(first);
        when(storage.store(transfer, "su-co-thiet-bi")).thenReturn(second);
        when(repository.lockIncidentForRepair(BRANCH, ASSET)).thenReturn("IN_PROGRESS");
        when(repository.repair(BRANCH, ASSET, manager.id(), command, first.id(), second.id())).thenReturn(1);
        when(repository.updateAssetCondition(BRANCH, ASSET, "IN_USE")).thenReturn(1);
        var version = OffsetDateTime.parse("2026-11-27T10:30:00+07:00");
        when(repository.latestRepair(ASSET)).thenReturn(new EquipmentIncidentRepository.SavedRepair(
            OTHER, first.id(), second.id(), version));
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertEquals(new RepairOutcomeState(version, true, true),
                workflow.repair(manager, BRANCH, ASSET, command, invoice, transfer));
            for (var callback : TransactionSynchronizationManager.getSynchronizations()) {
                callback.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(repository).saveEvidence(first, manager.id());
        verify(repository).saveEvidence(second, manager.id());
        verify(repository).reopenRoomAfterRepair(BRANCH, manager.id(), ASSET);
        verify(repository).logProgress(manager.id(), ASSET, "VERIFIED", command.outcome(), command.completedOn());
        verify(storage, never()).deleteQuietly(anyString());
    }

    @Test
    void repair_concurrentStateChange_removesTheNewFilesWhenTheTransactionRollsBack() throws Exception {
        var storage = mock(EquipmentAssetFileStorageService.class);
        var workflow = new EquipmentIncidentService(repository, storage);
        var manager = actor("BRANCH_MANAGER");
        var command = repairCommand("IN_USE");
        var invoice = new MockMultipartFile("invoice", "invoice.pdf", "application/pdf", new byte[]{1});
        var transfer = new MockMultipartFile("transferProof", "transfer.pdf", "application/pdf", new byte[]{2});
        when(storage.store(invoice, "su-co-thiet-bi")).thenReturn(stored(invoice, "invoice-object"));
        when(storage.store(transfer, "su-co-thiet-bi")).thenReturn(stored(transfer, "transfer-object"));
        when(repository.lockIncidentForRepair(BRANCH, ASSET)).thenReturn("ASSESSED");
        TransactionSynchronizationManager.initSynchronization();
        try {
            assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> workflow.repair(manager, BRANCH, ASSET, command, invoice, transfer)).getStatusCode().value());
            for (var callback : TransactionSynchronizationManager.getSynchronizations()) {
                callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(storage).deleteQuietly("invoice-object");
        verify(storage).deleteQuietly("transfer-object");
        verify(repository, never()).updateAssetCondition(any(), any(), any());
        verify(repository, never()).logProgress(any(), any(), any(), any(), any());
    }

    @Test
    void updateRepair_keepsExistingProofAtTheSameVersionAndReturnsRoomToMaintenance() {
        var manager = actor("BRANCH_MANAGER");
        var version = OffsetDateTime.parse("2026-11-27T10:30:00+07:00");
        var updatedVersion = version.plusMinutes(5);
        var invoice = UUID.randomUUID();
        var transfer = UUID.randomUUID();
        var command = repairCommand("REPAIRING");
        when(repository.lockIncidentForRepair(BRANCH, ASSET)).thenReturn("CLOSED");
        when(repository.latestRepair(ASSET)).thenReturn(
            new EquipmentIncidentRepository.SavedRepair(OTHER, invoice, transfer, version),
            new EquipmentIncidentRepository.SavedRepair(OTHER, invoice, transfer, updatedVersion));
        when(repository.updateRepair(OTHER, manager.id(), command, invoice, transfer)).thenReturn(1);
        when(repository.updateAssetCondition(BRANCH, ASSET, "REPAIRING")).thenReturn(1);

        assertEquals(new RepairOutcomeState(updatedVersion, true, true),
            service.updateRepair(manager, ASSET, command, null, null, version.withOffsetSameInstant(ZoneOffset.UTC)));
        verify(repository).updateRepair(OTHER, manager.id(), command, invoice, transfer);
        verify(repository).markRoomMaintenance(BRANCH, manager.id(), ASSET, "Thiết bị cần sửa tiếp");
        verify(repository).logProgress(manager.id(), ASSET, "CLOSED",
            "Cập nhật kết quả: " + command.outcome(), command.completedOn());
    }

    @Test
    void updateRepair_missingOrStaleVersion_doesNotWrite() {
        var manager = actor("BRANCH_MANAGER");
        var version = OffsetDateTime.parse("2026-11-27T10:30:00+07:00");
        when(repository.lockIncidentForRepair(BRANCH, ASSET)).thenReturn("VERIFIED");
        when(repository.latestRepair(ASSET)).thenReturn(new EquipmentIncidentRepository.SavedRepair(OTHER, null, null, version));
        assertEquals(400, assertThrows(ResponseStatusException.class,
            () -> service.updateRepair(manager, ASSET, repairCommand("IN_USE"), null, null, null)).getStatusCode().value());
        assertEquals(409, assertThrows(ResponseStatusException.class,
            () -> service.updateRepair(manager, ASSET, repairCommand("IN_USE"), null, null, version.minusSeconds(1)))
            .getStatusCode().value());
        verify(repository, never()).updateRepair(any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @CsvSource({"invoice,invoice", "transfer-proof,transfer"})
    void repairAttachment_supportedKinds_usesScopedMetadataAndReturnsOriginalBytes(String kind, String storedKind) throws Exception {
        var storage = mock(EquipmentAssetFileStorageService.class);
        var workflow = new EquipmentIncidentService(repository, storage);
        var manager = actor("BRANCH_MANAGER");
        var file = new EquipmentIncidentRepository.AttachmentView("proof.pdf", "application/pdf", "object-key");
        byte[] expected = {34, 17};
        when(repository.repairAttachment(BRANCH, ASSET, storedKind)).thenReturn(file);
        when(storage.read("object-key")).thenReturn(expected);

        assertArrayEquals(expected, workflow.repairAttachment(manager, ASSET, kind).bytes());
        when(storage.read("object-key")).thenThrow(new java.io.IOException("missing"));
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> workflow.repairAttachment(manager, ASSET, kind))
            .getStatusCode().value());
    }

    @Test
    void repairAttachment_unknownKindOrMissingMetadata_returnsNotFound() {
        var manager = actor("BRANCH_MANAGER");
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.repairAttachment(manager, ASSET, "other"))
            .getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> service.repairAttachment(manager, ASSET, "invoice"))
            .getStatusCode().value());
    }

    private static RepairCommand repairCommand(String condition) {
        return new RepairCommand("Trung tâm kỹ thuật", "Đã thay dây nguồn", new BigDecimal("180000"),
            LocalDate.of(2026, 11, 27), condition);
    }

    private static EquipmentAssetFileStorageService.StoredFile stored(MockMultipartFile file, String key) throws java.io.IOException {
        return new EquipmentAssetFileStorageService.StoredFile(UUID.randomUUID(), key, file.getOriginalFilename(),
            file.getContentType(), file.getSize(), "test-hash", file.getBytes());
    }
    private static Identity actor(String role) {
        return new Identity(UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713"),
            role.equals("HEAD_OFFICE_MANAGER")?"qlcc":role.equals("RECEPTIONIST")?"builanhan":"qlcs.hoabang",
            role,"/",role.equals("HEAD_OFFICE_MANAGER")?null:BRANCH,"Hoa Bằng");
    }
    private static IncidentCommand report(UUID asset,String plan) {
        return new IncidentCommand(asset,"Hình chiếu nhấp nháy sau 15 phút hoạt động",false,"MEDIUM","NORMAL",
            LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(1),plan,"Trung tâm kỹ thuật Hoa Bằng",null,
            new BigDecimal("100000"),"Kiểm tra dây nguồn và cổng HDMI");
    }
    @Test @DisplayName("EMM-010 | thiếu phương án xử lý")
    void requiresHandlingPlan() {
        var error=assertThrows(ResponseStatusException.class,()->service.create(actor("BRANCH_MANAGER"),BRANCH,report(ASSET,null),null));
        assertEquals("Vui lòng bổ sung phương án xử lý.",error.getReason());
        verifyNoInteractions(repository);
    }
    @Test @DisplayName("EMM-011 | thiết bị đã ngừng sử dụng hoặc sai cơ sở")
    void rejectsUnavailableAsset() {
        UUID missing=UUID.fromString("1721d9ee-7f82-335b-86bb-7c4ba3dddad7");
        var error=assertThrows(ResponseStatusException.class,()->service.create(actor("BRANCH_MANAGER"),BRANCH,report(missing,"REPAIR"),null));
        assertEquals("Thiết bị không thuộc cơ sở hoặc đã ngừng sử dụng",error.getReason());
        verify(repository,never()).updateAssetForPlan(any(),any(),any());
        verify(repository,never()).markRoomMaintenance(any(),any(),any(),any());
    }
    static Stream<Arguments> incompleteRepairs(){
        return Stream.of(Arguments.of("EMM-012","7e0595a1-7513-30df-b300-39e2be34aadb",null,"Vui lòng bổ sung thông tin kết quả sửa chữa."),
Arguments.of("EMM-013","bc679be3-be7e-30d2-8aef-f1cb3ff2f9c5",new RepairCommand("Trung tâm kỹ thuật Hoa Bằng","   ",new BigDecimal("100000"),LocalDate.parse("2026-11-27"),"IN_USE"),"Vui lòng bổ sung kết quả sửa chữa."),
Arguments.of("EMM-014","79e448b1-220e-3328-8c5a-f026b311eabf",new RepairCommand("Trung tâm kỹ thuật Hoa Bằng","Đã thay dây nguồn và kiểm tra vận hành",null,LocalDate.parse("2026-11-27"),"IN_USE"),"Vui lòng bổ sung chi phí sửa chữa thực tế."),
Arguments.of("EMM-015","6e071d3a-b3ec-30e4-9cfa-3c217e49f8e3",new RepairCommand("Trung tâm kỹ thuật Hoa Bằng","Đã thay dây nguồn và kiểm tra vận hành",new BigDecimal("-1"),LocalDate.parse("2026-11-27"),"IN_USE"),"Chi phí thực tế phải là số nguyên không âm và tối đa 18 chữ số."),
Arguments.of("EMM-016","5ac7a58f-dc5a-3217-a345-5438aaeb8d1e",new RepairCommand("Trung tâm kỹ thuật Hoa Bằng","Đã thay dây nguồn và kiểm tra vận hành",new BigDecimal("100000"),null,"IN_USE"),"Vui lòng bổ sung ngày hoàn tất sửa chữa."),
Arguments.of("EMM-017","ba15c62b-efdc-3a52-a6b5-b4c719d8c5a7",new RepairCommand("Trung tâm kỹ thuật Hoa Bằng","Đã thay dây nguồn và kiểm tra vận hành",new BigDecimal("100000"),LocalDate.parse("2026-11-27"),"IN_USE"),"Vui lòng bổ sung hóa đơn sửa chữa."));
    }
    @ParameterizedTest(name="{0} | kiểm tra dữ liệu nghiệm thu")
    @MethodSource("incompleteRepairs")
    void rejectsIncompleteRepair(String id,String value,RepairCommand command,String expected) {
        UUID incident=UUID.fromString(value);
        if(id.equals("EMM-017"))when(repository.lockIncidentForRepair(BRANCH,incident)).thenReturn("ASSESSED");
        var error=assertThrows(ResponseStatusException.class,()->service.repair(actor("BRANCH_MANAGER"),BRANCH,incident,command,null,null));
        assertEquals(expected,error.getReason());
        verify(repository,never()).repair(any(),any(),any(),any(),any(),any());
        verify(repository,never()).updateAssetCondition(any(),any(),any());
        verify(repository,never()).logProgress(any(),any(),any(),any(),any());
    }

    static Stream<Arguments> invalidAssessments(){
        String note="Kiểm tra bộ nguồn và lên phương án xử lý";
        return Stream.of(
            Arguments.of("EMM-029","18510a95-e44f-3c1f-9a54-ffdd046e6784",null,"Vui lòng bổ sung thông tin đánh giá sự cố."),
            Arguments.of("EMM-030","6f9d303b-11e3-36a5-8357-74f878eae58d",new AssessmentCommand("INVALID",note,null,null),"Vui lòng bổ sung phương án đánh giá hợp lệ."),
            Arguments.of("EMM-031","c1e33472-3c05-34b8-9e25-f9c1a42beb8b",new AssessmentCommand("REPAIR","   ",null,null),"Vui lòng bổ sung ghi chú đánh giá."),
            Arguments.of("EMM-032","8e5298cc-4b78-3984-b23f-d9c16474477c",new AssessmentCommand("REPLACE",note,null,null),"Vui lòng bổ sung thiết bị thay thế đã đăng ký."));
    }
    @ParameterizedTest(name="{0} | kiểm tra đánh giá")
    @MethodSource("invalidAssessments")
    void rejectsIncompleteAssessment(String id,String value,AssessmentCommand command,String expected) {
        var error=assertThrows(ResponseStatusException.class,()->service.assess(actor("BRANCH_MANAGER"),BRANCH,UUID.fromString(value),command));
        assertEquals(expected,error.getReason());
        verifyNoInteractions(repository);
    }

    @Test @DisplayName("EMM-033 | lễ tân không đánh giá sự cố")
    void rejectsReceptionistAssessment() {
        var error=assertThrows(ResponseStatusException.class,()->service.assess(actor("RECEPTIONIST"),BRANCH,
            UUID.fromString("0c9a63db-5255-3327-8ffd-72ee9eb8bc56"),
            new AssessmentCommand("REPAIR","Kiểm tra bộ nguồn và lên phương án xử lý",null,null)));
        assertEquals(HttpStatus.FORBIDDEN,error.getStatusCode());
        assertEquals("Bạn không có quyền đánh giá đối với sự cố thiết bị.",error.getReason());
        verifyNoInteractions(repository);
    }
    @Test @DisplayName("EMM-035 | sự cố không ở trạng thái có thể đánh giá")
    void rejectsStaleAssessment() {
        var error=assertThrows(ResponseStatusException.class,()->service.assess(actor("BRANCH_MANAGER"),BRANCH,
            UUID.fromString("086f5cc9-38b5-3835-924a-76bf2de85f18"),
            new AssessmentCommand("REPAIR","Kiểm tra bộ nguồn và lên phương án xử lý",null,null)));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        assertEquals("Sự cố không còn ở trạng thái có thể đánh giá hoặc thiết bị thay thế không hợp lệ",error.getReason());
        verify(repository,never()).updateAssetForPlan(any(),any(),any());
        verify(repository,never()).markRoomMaintenance(any(),any(),any(),any());
    }
    @Test @DisplayName("EMM-024 | không xem sự cố cơ sở khác")
    void rejectsCrossBranchListing() {
        var error=assertThrows(ResponseStatusException.class,()->service.incidents(actor("RECEPTIONIST"),OTHER,"",null));
        assertEquals(HttpStatus.FORBIDDEN,error.getStatusCode());
        assertEquals("Bạn không có quyền xem đối với sự cố thiết bị.",error.getReason());
        verifyNoInteractions(repository);
    }
    @Test @DisplayName("EMM-039 | chưa nghiệm thu không được đóng")
    void refusesClosureBeforeRepairVerification() {
        UUID incident=UUID.fromString("29705450-d389-326a-bf5b-7fa223ee7bd1");
        String note="Chưa được nghiệm thu sửa chữa";
        var error=assertThrows(ResponseStatusException.class,()->service.close(actor("BRANCH_MANAGER"),BRANCH,incident,note));
        assertEquals(HttpStatus.CONFLICT,error.getStatusCode());
        assertEquals("Thiết bị chưa được xác nhận sửa chữa đạt yêu cầu. Chưa thể đưa thiết bị trở lại sử dụng bình thường hoặc đóng sự cố.",error.getReason());
        verify(repository).close(eq(BRANCH),any(),eq(incident),eq(note));
        verifyNoMoreInteractions(repository);
    }
    static Stream<Arguments> assetsRoles(){
        return Stream.of(Arguments.of("EMM-003","RECEPTIONIST"),Arguments.of("EMM-004","HEAD_OFFICE_MANAGER"),
            Arguments.of("EMM-038","BRANCH_MANAGER"));
    }
    @ParameterizedTest(name="{0} | danh sách thiết bị thuộc phạm vi")
    @MethodSource("assetsRoles")
    void listsReportableAssets(String id,String role) {
        var assets=List.of(new AssetOption(ASSET,"TS-9-K01-AMTHANH","Máy chiếu laser","K01",null));
        when(repository.assets(BRANCH)).thenReturn(assets);
        assertSame(assets,service.assets(actor(role),BRANCH));
        verify(repository).assets(BRANCH);
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("EMM-023 | bộ lọc không có kết quả")
    void returnsEmptySearchResult() {
        when(repository.incidents(eq(BRANCH),anyString(),anyString())).thenReturn(List.of());
        assertEquals(List.of(),service.incidents(actor("BRANCH_MANAGER"),BRANCH,"Không có sự cố máy chiếu", null));
        verify(repository).incidents(BRANCH,"Không có sự cố máy chiếu","");
        verifyNoMoreInteractions(repository);
    }
    static Stream<Arguments> progressCases(){
        return Stream.of(Arguments.of("EMM-025","ed25561b-aa8d-3299-9821-7966e8ec547e"));
    }
    @ParameterizedTest(name="{0} | chỉ đọc tiến độ đã ghi")
    @MethodSource("progressCases")
    void readsRecordedProgress(String id,String value) {
        UUID incident=UUID.fromString(value);
        var log=new ProgressView(UUID.fromString("3c63d6ad-ed35-4d6a-811a-a5d2b0f67cf9"),actor("RECEPTIONIST").id(),
            "IN_PROGRESS","Đề xuất: Kiểm tra dây nguồn và cổng HDMI",LocalDate.of(2026,11,27),OffsetDateTime.parse("2026-11-27T09:00:00+07:00"));
        var stored=new java.util.concurrent.atomic.AtomicReference<List<ProgressView>>(List.of());
        when(repository.suggest(eq(BRANCH),any(),eq(incident),eq("Kiểm tra dây nguồn và cổng HDMI"))).thenAnswer(call -> {
            stored.set(List.of(log));
            return true;
        });
        service.suggest(actor("RECEPTIONIST"),BRANCH,incident,"Kiểm tra dây nguồn và cổng HDMI");
        verify(repository).suggest(eq(BRANCH),any(),eq(incident),eq("Kiểm tra dây nguồn và cổng HDMI"));
        clearInvocations(repository);
        when(repository.progress(BRANCH,incident)).thenAnswer(call -> stored.get());
        assertEquals(List.of(log),service.progress(actor("BRANCH_MANAGER"),BRANCH,incident));
        verify(repository).progress(BRANCH,incident);
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("EMM-043 | lễ tân gửi đề xuất")
    void recordsReceptionistSuggestion() {
        UUID incident=UUID.fromString("9fb99103-da3e-36f8-a548-cb71cc1ef9d3");
        var actor=actor("RECEPTIONIST");String solution="Kiểm tra dây nguồn và cổng HDMI";
        when(repository.suggest(BRANCH,actor.id(),incident,solution)).thenReturn(true);
        service.suggest(actor,BRANCH,incident,solution);
        verify(repository).suggest(BRANCH,actor.id(),incident,solution);
        verify(repository,never()).close(any(),any(),any(),any());
    }
}

