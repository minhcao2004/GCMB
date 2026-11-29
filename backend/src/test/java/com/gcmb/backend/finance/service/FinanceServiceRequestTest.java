package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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
import org.springframework.web.server.ResponseStatusException;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.FinanceRepository;

class FinanceServiceRequestTest {
    private final FinanceRepository repository = mock(FinanceRepository.class);
    private final FinancialPeriodService periods = mock(FinancialPeriodService.class);
    private final OperatingPolicyService policies = mock(OperatingPolicyService.class);
    private final FinanceService service = new FinanceService(repository, null, periods, policies);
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
    void paymentWithoutExpenseDateUsesVietnamDateAndPersistsBank() {
        BigDecimal policyLimit = new BigDecimal("5000000");
        BigDecimal amount = new BigDecimal("3500000");
        LocalDate today = LocalDate.now(FinancialPeriodService.ZONE);
        when(policies.paymentLimitForNewRequest()).thenReturn(policyLimit);
        when(repository.findRequest(any())).thenReturn(Optional.of(new HashMap<>()));

        service.createRequest(manager, "PAYMENT", categoryId, amount, null, "Sửa điều hòa",
            "Nhà cung cấp", " Vietcombank ", null);

        verify(periods).requireOpen(eq(today), anyString());
        verify(repository).insertBranchRequest(any(), anyString(), eq("PAYMENT"), eq(branchId), eq(categoryId),
            eq("OPEX"), eq("IMMEDIATE"), isNull(), eq(amount), eq(today), eq("Sửa điều hòa"),
            eq("Nhà cung cấp"), eq("Vietcombank"), eq(manager.id()), eq("WAITING_ACCOUNTANT"), eq(policyLimit));
    }

    @ParameterizedTest
    @CsvSource({"3000000,WAITING_ACCOUNTANT", "3000001,WAITING_HEAD_OFFICE"})
    void reimbursementUsesStrictThresholdRegardlessOfPaymentPolicy(String amountText, String status) {
        BigDecimal amount = new BigDecimal(amountText);
        when(repository.findRequest(any())).thenReturn(Optional.of(new HashMap<>()));

        service.createRequest(manager, "REIMBURSEMENT", categoryId, amount, expenseDate, "Sửa điều hòa",
            "Quản lý cơ sở", null, null);

        verify(repository).insertBranchRequest(any(), anyString(), eq("REIMBURSEMENT"), eq(branchId), eq(categoryId),
            eq("OPEX"), eq("IMMEDIATE"), isNull(), eq(amount), eq(expenseDate), eq("Sửa điều hòa"),
            eq("Quản lý cơ sở"), eq(""), eq(manager.id()), eq(status), eq(new BigDecimal("3000000")));
        verifyNoInteractions(policies);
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
        when(repository.markRequestPaid(requestId, accountant.id(), "", "CASH", "", "", null, null)).thenAnswer(call -> {
            request.put("status", "PAID");
            return 1;
        });

        assertEquals("APPROVED_TO_PAY", service.review(headOffice, requestId, true, "").get("status"));
        assertEquals("PAID", service.pay(accountant, requestId, "", null, "CASH", null, null, null, null).get("status"));
    }

    private Map<String,Object> highReimbursement(String status) {
        return new HashMap<>(Map.of("kind", "REIMBURSEMENT", "origin", "BRANCH_MANAGER",
            "amount", new BigDecimal("3000001"), "status", status, "expense_on", expenseDate));
    }
}
