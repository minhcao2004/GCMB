package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.springframework.web.server.ResponseStatusException;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.CashClosingRepository;
import com.gcmb.backend.finance.repository.FinanceRepository;
import com.gcmb.backend.inventory.service.EquipmentAssetFileStorageService;
import com.gcmb.backend.inventory.service.EquipmentAssetFileStorageService.StoredFile;
import tools.jackson.databind.json.JsonMapper;

class FinanceServiceRequestTest {
    private final FinanceRepository repository = mock(FinanceRepository.class);
    private final FinancialPeriodService periods = mock(FinancialPeriodService.class);
    private final OperatingPolicyService policies = mock(OperatingPolicyService.class);
    private final EquipmentAssetFileStorageService storage = mock(EquipmentAssetFileStorageService.class);
    private final FinanceService service = new FinanceService(repository, storage, periods, policies);
    private final byte[] proofBytes = {1};
    private final MockMultipartFile proof = new MockMultipartFile("proof", "payment.pdf", "application/pdf", proofBytes);
    private final StoredFile storedProof = new StoredFile(UUID.randomUUID(), "payment.pdf", "payment.pdf",
        "application/pdf", proof.getSize(), "digest", proofBytes);
    private final UUID branchId = UUID.randomUUID();
    private final UUID categoryId = UUID.randomUUID();
    private final Identity manager = new Identity(UUID.randomUUID(), "manager", "BRANCH_MANAGER", "", branchId, "");
    private final Identity accountant = new Identity(UUID.randomUUID(), "accountant", "ACCOUNTANT", "", null, null);
    private final Identity headOffice = new Identity(UUID.randomUUID(), "head-office", "HEAD_OFFICE_MANAGER", "", null, null);
    private final LocalDate expenseDate = LocalDate.of(2026, 11, 14);

    @BeforeEach
    void activeCategory() {
        when(repository.lockCategoryForUse(categoryId)).thenReturn(List.of(Map.of(
            "active", true, "cost_type", "OPEX", "recognition_mode", "IMMEDIATE", "reimbursement_allowed", true)));
    }

    @Test
    void fillsBankDetailsForTheRequestOwnerAndPreservesStoredFields() {
        UUID id = UUID.randomUUID();
        Map<String, Object> request = new HashMap<>(Map.of(
            "branch_id", branchId, "requested_by", manager.id(), "origin", "BRANCH_MANAGER",
            "kind", "PAYMENT", "beneficiary_name", "Nhà cung cấp", "bank_account", "000123",
            "expense_on", expenseDate));
        when(repository.findRequest(id)).thenReturn(Optional.of(request));
        when(repository.fillRequestRecipient(id, branchId, manager.id(), "Nhà cung cấp", "000123", "MB"))
            .thenReturn(1, 0);

        assertEquals(request, service.fillRequestRecipient(manager, id, "999999", " MB "));
        verify(periods).requireOpen(expenseDate, "bổ sung thông tin nhận tiền");
        verify(repository).insertHistory(id, manager.id(), "RECIPIENT_UPDATED", "Đã bổ sung thông tin nhận tiền.");
        assertEquals(409, assertThrows(ResponseStatusException.class, () ->
            service.fillRequestRecipient(manager, id, "999999", "MB")).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class, () ->
            service.fillRequestRecipient(manager, id, "999999", " ")).getStatusCode().value());

        request.put("requested_by", UUID.randomUUID());
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
            service.fillRequestRecipient(manager, id, null, "MB")).getStatusCode().value());
        request.put("requested_by", manager.id());
        request.put("origin", "ACCOUNTANT");
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
            service.fillRequestRecipient(manager, id, null, "MB")).getStatusCode().value());
        request.put("branch_id", UUID.randomUUID());
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
            service.fillRequestRecipient(manager, id, null, "MB")).getStatusCode().value());
    }

    @Test
    void reimbursementRecipientComesFromTheManagersProfile() {
        UUID id = UUID.randomUUID();
        when(repository.findRequest(id)).thenReturn(Optional.of(new HashMap<>(Map.of(
            "branch_id", branchId, "requested_by", manager.id(), "origin", "BRANCH_MANAGER",
            "kind", "REIMBURSEMENT", "beneficiary_name", "Tên cũ", "bank_account", "0001", "bank_name", "Cũ",
            "expense_on", expenseDate))));
        when(repository.findReimbursementRecipient(manager.id())).thenReturn(
            Map.of("beneficiary_name", "Chủ tài khoản", "bank_account", "001122", "bank_name", "VCB"));
        when(repository.fillRequestRecipient(id, branchId, manager.id(), "Chủ tài khoản", "001122", "VCB")).thenReturn(1);

        service.fillRequestRecipient(manager, id, "999999", "Ngân hàng khác");

        verify(repository).fillRequestRecipient(id, branchId, manager.id(), "Chủ tài khoản", "001122", "VCB");
    }

    @Test
    void onlyPendingFundTransferOwnerCanAttachProofOnce() {
        UUID id = UUID.randomUUID();
        var transfer = new HashMap<String, Object>(Map.of(
            "id", id, "sent_on", expenseDate, "sent_by", headOffice.id(), "status", "WAITING_CONFIRMATION"));
        when(repository.findFundTransferOwnership(id)).thenReturn(Optional.of(transfer));
        when(repository.findFundTransfers()).thenReturn(List.of(Map.of("id", UUID.randomUUID()), transfer));
        when(storage.store(proof, "thu-chi")).thenReturn(storedProof);
        when(repository.fundTransferHasProof(id)).thenReturn(false, true);

        assertEquals(transfer, service.addFundTransferProof(headOffice, id, proof));
        verify(periods).requireOpen(expenseDate, "bổ sung chứng từ giao dịch cấp quỹ");
        verify(repository).insertAttachment(storedProof.id(), "FUND_TRANSFER", id, "TRANSFER_PROOF",
            storedProof.objectKey(), storedProof.originalName(), storedProof.mimeType(), storedProof.byteSize(),
            storedProof.sha256(), headOffice.id());
        assertEquals(409, assertThrows(ResponseStatusException.class, () ->
            service.addFundTransferProof(headOffice, id, proof)).getStatusCode().value());
        transfer.put("status", "CONFIRMED");
        assertEquals(409, assertThrows(ResponseStatusException.class, () ->
            service.addFundTransferProof(headOffice, id, proof)).getStatusCode().value());
        transfer.put("sent_by", UUID.randomUUID());
        assertEquals(403, assertThrows(ResponseStatusException.class, () ->
            service.addFundTransferProof(headOffice, id, proof)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class, () ->
            service.addFundTransferProof(headOffice, UUID.randomUUID(), proof)).getStatusCode().value());
    }

    @ParameterizedTest
    @CsvSource({
        "OTHER,PAYMENT,WAITING_ACCOUNTANT,false,false,400",
        "INVOICE,PAYMENT,WAITING_ACCOUNTANT,true,false,403",
        "INVOICE,PAYMENT,PAID,false,false,409",
        "INVOICE,PAYMENT,REJECTED,false,false,409",
        "TRANSFER_PROOF,REIMBURSEMENT,WAITING_ACCOUNTANT,false,false,400",
        "INVOICE,PAYMENT,WAITING_ACCOUNTANT,false,true,409",
    })
    void invalidAttachmentNeverReachesStorage(String attachment, String kind, String state,
            boolean otherBranch, boolean duplicate, int status) {
        UUID id = UUID.randomUUID();
        when(repository.findRequest(id)).thenReturn(Optional.of(new HashMap<>(Map.of(
            "branch_id", otherBranch ? UUID.randomUUID() : branchId, "kind", kind, "status", state,
            "expense_on", expenseDate))));
        when(repository.findRequestAttachments(id))
            .thenReturn(duplicate ? List.of(Map.of("kind", "INVOICE")) : List.of());

        assertEquals(status, assertThrows(ResponseStatusException.class, () ->
            service.addRequestAttachment(manager, id, attachment, proof)).getStatusCode().value());
        verifyNoInteractions(storage);
    }

    @Test
    void attachesInvoiceToPendingOwnedExpenseAndChecksItsPeriod() {
        UUID id = UUID.randomUUID();
        Map<String, Object> request = new HashMap<>(Map.of("branch_id", branchId, "kind", "REIMBURSEMENT",
            "status", "WAITING_ACCOUNTANT", "expense_on", expenseDate));
        when(repository.findRequest(id)).thenReturn(Optional.of(request));
        when(storage.store(proof, "thu-chi")).thenReturn(storedProof);

        assertEquals(request, service.addRequestAttachment(manager, id, "INVOICE", proof));
        verify(periods).requireOpen(expenseDate, "bổ sung chứng từ đề nghị chi");
        verify(repository).insertAttachment(storedProof.id(), "EXPENSE_REQUEST", id, "INVOICE",
            storedProof.objectKey(), storedProof.originalName(), storedProof.mimeType(), storedProof.byteSize(),
            storedProof.sha256(), manager.id());
        verify(repository, never()).markRequestPaid(eq(id), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void accountantReconcilesAnOpenHistoricalCashClosing() {
        UUID closingId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();
        LocalDate date = LocalDate.of(2026, 2, 12);
        var cash = mock(CashClosingRepository.class);
        when(cash.findClosing(closingId)).thenAnswer(call -> List.of(new HashMap<>(Map.of(
            "id", closingId, "business_date", java.sql.Date.valueOf(date), "branch_id", branchId, "source_snapshot", "{}"))));
        when(cash.findCurrentReport(closingId)).thenReturn(List.of(Map.of("revision", 1, "state", "SUBMITTED", "payload", """
            {"variance":0,"source":{"opening":0,"cashIn":120000,"cashOut":0,"expected":120000,
             "movements":[{"id":"cash-1","kind":"CHECKOUT","time":"2026-02-12T10:00:00.000Z","amount":120000,"description":"Tiền mặt"}]}}
            """)));
        when(cash.findActiveDrawerAccounts(branchId)).thenReturn(List.of(accountId));
        when(cash.findBranchTimezone(branchId)).thenReturn("Asia/Ho_Chi_Minh");
        when(cash.findCashMovementsBefore(eq(accountId), eq(branchId), any())).thenReturn(List.of(Map.of(
            "id", "cash-1", "kind", "CHECKOUT", "time", Timestamp.from(Instant.parse("2026-02-12T10:00:00Z")),
            "amount", new BigDecimal("120000.00"), "description", "Tiền mặt")));
        var closing = new CashClosingService(cash, mock(FinanceAccess.class), JsonMapper.builder().build(), null, periods);

        closing.reconcile(accountant, closingId, new CashClosingService.Review(true, "Đã đối chiếu"));

        verify(periods).requireOpen(date, "thay đổi báo cáo hoặc số dư két");
        verify(cash).markClosingReconciled(closingId);
    }

    @Test
    void paymentWithoutExpenseDateUsesVietnamDateAndPersistsBank() {
        BigDecimal policyLimit = new BigDecimal("5000000");
        BigDecimal amount = new BigDecimal("3500000");
        LocalDate today = LocalDate.now(FinancialPeriodService.ZONE);
        when(policies.paymentLimitForNewRequest()).thenReturn(policyLimit);
        when(repository.findRequest(any())).thenReturn(Optional.of(new HashMap<>()));

        service.createRequest(manager, "PAYMENT", categoryId, amount, null, "Sửa điều hòa",
            "Nhà cung cấp", " 00102030 ", " Vietcombank ", null);

        verify(periods).requireOpen(eq(today), anyString());
        verify(repository).insertBranchRequest(any(), anyString(), eq("PAYMENT"), eq(branchId), eq(categoryId),
            eq("OPEX"), eq("IMMEDIATE"), isNull(), eq(amount), eq(today), eq("Sửa điều hòa"),
            eq("Nhà cung cấp"), eq("00102030"), eq("Vietcombank"), eq(manager.id()), eq("WAITING_ACCOUNTANT"), eq(policyLimit));
    }

    @ParameterizedTest
    @CsvSource({"3000000,WAITING_ACCOUNTANT", "3000001,WAITING_HEAD_OFFICE"})
    void reimbursementUsesStrictThresholdRegardlessOfPaymentPolicy(String amountText, String status) {
        BigDecimal amount = new BigDecimal(amountText);
        when(repository.findRequest(any())).thenReturn(Optional.of(new HashMap<>()));
        when(repository.findReimbursementRecipient(manager.id())).thenReturn(Map.of(
            "beneficiary_name", "CHU TAI KHOAN", "bank_account", "0001234", "bank_name", "MB"));

        service.createRequest(manager, "REIMBURSEMENT", categoryId, amount, null, null,
            "Người khác", "99999", "Ngân hàng khác", null);

        verify(repository).insertBranchRequest(any(), anyString(), eq("REIMBURSEMENT"), eq(branchId), eq(categoryId),
            eq("OPEX"), eq("IMMEDIATE"), isNull(), eq(amount), eq(LocalDate.now(FinancialPeriodService.ZONE)), eq(""),
            eq("CHU TAI KHOAN"), eq("0001234"), eq("MB"), eq(manager.id()), eq(status), eq(new BigDecimal("3000000")));
        verifyNoInteractions(policies);
    }

    @Test
    void paysBankTransferUsingRecipientSnapshotEvenWhenTheCallerSuppliesDifferentDetails() {
        UUID requestId = UUID.randomUUID();
        Map<String,Object> request = highReimbursement("APPROVED_TO_PAY");
        request.put("head_office_reviewed_by", headOffice.id());
        request.put("beneficiary_name", "CHU TAI KHOAN");
        request.put("bank_account", "0001234");
        request.put("bank_name", "MB");
        when(repository.findRequest(requestId)).thenReturn(Optional.of(request));
        when(repository.accountantFundBalance()).thenReturn(new BigDecimal("4000000"));
        when(storage.store(proof, "thu-chi")).thenReturn(storedProof);
        when(repository.markRequestPaid(requestId, accountant.id(), "", "BANK", "0001234", "MB", null, null)).thenAnswer(call -> {
            request.put("status", "PAID");
            return 1;
        });

        assertEquals("PAID", service.pay(accountant, requestId, "", proof, "BANK", "99999", "Ngân hàng khác", null, null).get("status"));
        verify(repository).markRequestPaid(requestId, accountant.id(), "", "BANK", "0001234", "MB", null, null);
        verify(repository).insertAttachment(storedProof.id(), "EXPENSE_REQUEST", requestId, "PAYMENT_PROOF",
            storedProof.objectKey(), storedProof.originalName(), storedProof.mimeType(), storedProof.byteSize(),
            storedProof.sha256(), accountant.id());
    }

    @Test
    void accountantCannotPayUnapprovedHighReimbursementThroughEitherPath() {
        UUID requestId = UUID.randomUUID();
        Map<String,Object> request = highReimbursement("WAITING_ACCOUNTANT");
        when(repository.findRequest(requestId)).thenReturn(Optional.of(request));

        ResponseStatusException combined = assertThrows(ResponseStatusException.class, () ->
            service.approveAndPay(accountant, requestId, "", "", null, "CASH", null, null, null, null));
        assertEquals(409, combined.getStatusCode().value());
        assertEquals("Khoản hoàn ứng trên 3.000.000 đ cần quản lý cấp cao duyệt trước khi thanh toán.", combined.getReason());

        request.put("status", "APPROVED_TO_PAY");
        ResponseStatusException payment = assertThrows(ResponseStatusException.class, () ->
            service.pay(accountant, requestId, "", null, "CASH", null, null, null, null));
        assertEquals(combined.getReason(), payment.getReason());
    }

    @Test
    void accountantCanPayAfterHeadOfficeApproves() {
        UUID requestId = UUID.randomUUID();
        Map<String,Object> request = highReimbursement("WAITING_HEAD_OFFICE");
        when(repository.findRequest(requestId)).thenReturn(Optional.of(request));
        when(repository.reviewAsHeadOffice(requestId, "APPROVED_TO_PAY", headOffice.id())).thenAnswer(call -> {
            request.put("status", "APPROVED_TO_PAY");
            request.put("head_office_reviewed_by", headOffice.id());
            return 1;
        });
        when(repository.accountantFundBalance()).thenReturn(new BigDecimal("4000000"));
        when(storage.store(proof, "thu-chi")).thenReturn(storedProof);
        when(repository.markRequestPaid(requestId, accountant.id(), "", "CASH", "", "", null, null)).thenAnswer(call -> {
            request.put("status", "PAID");
            return 1;
        });

        assertEquals("APPROVED_TO_PAY", service.review(headOffice, requestId, true, "").get("status"));
        var failure = assertThrows(ResponseStatusException.class,
            () -> service.pay(accountant, requestId, "", null, "CASH", null, null, null, null));
        assertEquals(400, failure.getStatusCode().value());
        verify(repository, never()).markRequestPaid(requestId, accountant.id(), "", "CASH", "", "", null, null);
        assertEquals("PAID", service.pay(accountant, requestId, "", proof, "CASH", null, null, null, null).get("status"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void recurringExpenseWithRequiredInvoiceIsRejectedBeforeAnyWrites(boolean emptyFile) {
        when(repository.lockCategoryForUse(categoryId)).thenReturn(List.of(Map.of("active", true, "invoice_required", true)));
        MockMultipartFile invoice = emptyFile ? new MockMultipartFile("invoice", new byte[0]) : null;

        var failure = assertThrows(ResponseStatusException.class, () -> payRecurring(paymentProof(), invoice));

        assertEquals(400, failure.getStatusCode().value());
        assertEquals("Hạng mục này bắt buộc có hóa đơn. Vui lòng tải hóa đơn trước khi thanh toán.", failure.getReason());
        verify(repository).lockCategoryForUse(categoryId);
        verifyNoMoreInteractions(repository);
        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void recurringExpenseCanBePaidWhenItsCategoryInvoiceRuleIsMet(boolean invoiceRequired) {
        Map<String,Object> request = recurringRequest(invoiceRequired, new BigDecimal("1000000"));
        when(repository.markRequestPaid(any(), eq(accountant.id()), eq(""), eq("BANK"), eq("0001234"), eq("MB"), isNull(), isNull()))
            .thenAnswer(call -> {
                request.put("status", "PAID");
                return 1;
            });
        MockMultipartFile invoice = invoiceRequired ? attachment("invoice", "hoa-don.pdf") : null;

        assertEquals("PAID", payRecurring(paymentProof(), invoice).get("status"));
        verify(storage, times(invoiceRequired ? 2 : 1)).store(any(), eq("thu-chi"));
    }

    @Test
    void recurringExpenseDeletesUploadedInvoiceWhenPaymentRollsBack() {
        recurringRequest(true, new BigDecimal("999999"));
        MockMultipartFile invoice = attachment("invoice", "hoa-don.pdf");
        TransactionSynchronizationManager.initSynchronization();
        try {
            var failure = assertThrows(ResponseStatusException.class, () -> payRecurring(paymentProof(), invoice));
            assertEquals(409, failure.getStatusCode().value());
            TransactionSynchronizationUtils.triggerAfterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            verify(storage).deleteQuietly("hoa-don.pdf");
            verify(repository, never()).markRequestPaid(any(), any(), any(), any(), any(), any(), any(), any());
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private Map<String,Object> recurringRequest(boolean invoiceRequired, BigDecimal balance) {
        when(repository.lockCategoryForUse(categoryId)).thenReturn(List.of(Map.of(
            "active", true, "invoice_required", invoiceRequired, "cost_type", "OPEX", "name", "Tiền thuê")));
        Map<String,Object> request = new HashMap<>(Map.of(
            "status", "APPROVED_TO_PAY", "expense_on", expenseDate, "amount", new BigDecimal("1000000"),
            "invoice_required", invoiceRequired, "origin", "ACCOUNTANT", "bank_account", "0001234", "bank_name", "MB"));
        when(repository.findRequest(any())).thenReturn(Optional.of(request));
        when(repository.findRequestAttachments(any())).thenReturn(invoiceRequired ? List.of(Map.of("kind", "INVOICE")) : List.of());
        when(repository.accountantFundBalance()).thenReturn(balance);
        return request;
    }

    private Map<String,Object> payRecurring(MockMultipartFile proof, MockMultipartFile invoice) {
        var amount = new BigDecimal("1000000");
        return service.recordRecurringExpensePayment(accountant, UUID.randomUUID(), branchId, categoryId,
            expenseDate, expenseDate.withDayOfMonth(1), amount, amount, "Nhà cung cấp", "0001234", "MB", "", proof, invoice);
    }

    private MockMultipartFile paymentProof() {
        return attachment("proof", "chung-tu.pdf");
    }

    private MockMultipartFile attachment(String field, String filename) {
        byte[] bytes = "%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var file = new MockMultipartFile(field, filename, "application/pdf", bytes);
        when(storage.store(file, "thu-chi")).thenReturn(
            new StoredFile(UUID.randomUUID(), filename, file.getOriginalFilename(), file.getContentType(), bytes.length, "checksum", bytes));
        return file;
    }

    private Map<String,Object> highReimbursement(String status) {
        return new HashMap<>(Map.of("kind", "REIMBURSEMENT", "origin", "BRANCH_MANAGER",
            "amount", new BigDecimal("3000001"), "status", status, "expense_on", expenseDate));
    }
}
