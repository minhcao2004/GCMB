package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.FinanceRepository;
import com.gcmb.backend.finance.repository.RecurringExpenseRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class RecurringExpenseLifecycleContractTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID TEMPLATE=UUID.fromString("64cc6b2c-6bd9-37a4-8587-e133d8a3465c");
    private static final UUID CATEGORY=UUID.fromString("9f95b1d6-bcbe-3115-92c1-bc48ad366f15");
    private static final UUID PERIOD=UUID.fromString("d8ae42b8-bb7e-3796-9bed-8af0766682f8");
    private final RecurringExpenseRepository repo=mock(RecurringExpenseRepository.class);
    private final FinanceRepository financeRepo=mock(FinanceRepository.class);
    private final FinanceAccess access=mock(FinanceAccess.class);
    private final FinanceService finance=new FinanceService(financeRepo,null,null,null);
    private final RecurringExpenseService service=new RecurringExpenseService(repo,access,finance);
    private final Identity actor=new Identity(ACTOR,"ketoan","ACCOUNTANT","/",null,null);
    private static final BigDecimal AMOUNT=new BigDecimal("1000000");
    private Map<String,Object> template(){var r=new HashMap<String,Object>();r.put("id",TEMPLATE);r.put("branch_id",BRANCH);r.put("category_id",CATEGORY);
        r.put("beneficiary_name","Công ty Viễn thông Hà Nội");r.put("bank_account","0123456789");r.put("bank_name","Vietcombank");
        r.put("due_day",15);r.put("reminder_days",3);r.put("expense_belongs_to","SAME_MONTH");r.put("start_month",LocalDate.of(2026,11,1));
        r.put("monthly_amount",AMOUNT);r.put("status","ACTIVE");return r;}

    @Test @DisplayName("FIN-046 | Đọc cấu hình và kỳ chi trong đúng tháng/cơ sở")
    void readsMonthlyRecurringExpenses(){var configuration=template();var pending=new HashMap<String,Object>(Map.of("id",PERIOD,"status","PENDING","amount",AMOUNT));
        when(repo.findTemplates(BRANCH)).thenReturn(List.of(configuration));when(repo.findPeriods(BRANCH,LocalDate.of(2026,11,1),LocalDate.of(2026,12,1),"ALL")).thenReturn(List.of(pending));
        var result=service.list(actor,BRANCH,"2026-11","ALL");assertEquals("2026-11",result.get("dueMonth"));assertEquals(List.of(pending),result.get("periods"));
        assertEquals(List.of(configuration),result.get("recurringExpenses"));assertTrue(configuration.containsKey("next_due_date"));
        verify(repo).findPeriods(BRANCH,LocalDate.of(2026,11,1),LocalDate.of(2026,12,1),"ALL");
        assertTrue(mockingDetails(repo).getInvocations().stream().allMatch(i->i.getMethod().getName().startsWith("find")||i.getMethod().getName().equals("countPeriodsToRemind")));verifyNoInteractions(financeRepo);}

    @Test @DisplayName("FIN-047 | Kỳ chi chưa có chứng từ không được thanh toán")
    void rejectsRecurringPeriodPaymentWithoutProof(){var pending=new HashMap<>(Map.<String,Object>of("id",PERIOD,"status","PENDING","branch_id",BRANCH,"category_id",CATEGORY,
        "due_date",LocalDate.of(2026,11,27),"period_month",LocalDate.of(2026,11,1),"default_amount",AMOUNT,
        "beneficiary_name","Công ty Viễn thông Hà Nội","bank_account","0123456789","bank_name","Vietcombank"));
        when(repo.lockPeriodForPayment(PERIOD)).thenReturn(Optional.of(pending));when(repo.lockActiveBranch(BRANCH)).thenReturn(true);
        var failure=assertThrows(ResponseStatusException.class,()->service.payPeriod(actor,PERIOD,AMOUNT,"Thanh toán dịch vụ internet tháng 11",null,null));
        assertEquals(400,failure.getStatusCode().value());assertEquals("Vui lòng đính kèm chứng từ hoặc minh chứng cho khoản đề nghị thanh toán.",failure.getReason());
        verify(repo,never()).markPeriodPaid(any(),any(),any());verifyNoInteractions(financeRepo);}

    @Test @DisplayName("FIN-048 | Sinh kỳ bằng insert-if-absent và thông báo kế toán, không chi trả")
    void generatesDuePeriodsAndNoticesThroughIdempotentCommands(){var configuration=template();LocalDate today=LocalDate.now(FinancialPeriodService.ZONE);
        when(repo.findActiveTemplates()).thenReturn(List.of(configuration));when(repo.findActiveAccountantIds()).thenReturn(List.of(ACTOR));
        var pending=Map.<String,Object>of("id",PERIOD,"due_date",today,"amount",AMOUNT,"category_name","Internet","branch_name","Hoa Bằng","reminder_days",3);
        when(repo.findPendingPeriodsToRemind(today)).thenReturn(List.of(pending));service.processDaily();
        YearMonth month=YearMonth.from(today);verify(repo).insertPeriodIfAbsent(configuration,month.atDay(1),month.atDay(15));
        verify(repo).insertNoticeIfAbsent(eq(PERIOD),eq(ACTOR),eq("DUE"),eq(today),contains("đến hạn ngày "+today));
        verify(repo,never()).markPeriodPaid(any(),any(),any());verifyNoInteractions(financeRepo);}

    @Test @DisplayName("FIN-050 | Sửa cấu hình và snapshot kỳ PENDING, giữ kỳ đã trả")
    void updatesTemplateAndOnlyPendingSnapshots(){when(repo.lockActiveBranch(BRANCH)).thenReturn(true);when(repo.lockActiveCategory(CATEGORY)).thenReturn(true);
        when(repo.lockTemplateStatus(TEMPLATE)).thenReturn(Optional.of("ACTIVE"));var pending=Map.<String,Object>of("id",PERIOD,"period_month",LocalDate.of(2026,11,1));
        when(repo.lockPendingPeriods(TEMPLATE)).thenReturn(List.of(pending));when(repo.lockActiveTemplate(TEMPLATE)).thenReturn(Optional.of(template()));
        when(repo.findTemplate(TEMPLATE)).thenReturn(template());var command=new RecurringExpenseService.Command(BRANCH,CATEGORY,"Công ty Viễn thông Hà Nội","0123456789","Vietcombank",15,AMOUNT,AMOUNT,"SAME_MONTH",LocalDate.of(2026,11,1),null,3);
        var result=service.save(actor,TEMPLATE,command);assertEquals(TEMPLATE,result.get("id"));
        verify(repo).updateActiveTemplate(TEMPLATE,BRANCH,CATEGORY,"Công ty Viễn thông Hà Nội","0123456789","Vietcombank",15,AMOUNT,AMOUNT,"SAME_MONTH",LocalDate.of(2026,11,1),null,3,ACTOR);
        verify(repo).updatePendingPeriodSnapshot(PERIOD,LocalDate.of(2026,11,15),BRANCH,CATEGORY,"Công ty Viễn thông Hà Nội","0123456789","Vietcombank",AMOUNT,AMOUNT,3);
        verify(repo,never()).markPeriodPaid(any(),any(),any());}

    @Test @DisplayName("FIN-051 | Bỏ qua một kỳ còn chờ, giữ các kỳ sau")
    void skipsPendingPeriodWithoutPaying(){String reason="Nhà cung cấp miễn phí tháng 11 theo hợp đồng";when(repo.lockPeriodStatus(PERIOD)).thenReturn(Optional.of("PENDING"));
        when(repo.findPeriod(PERIOD)).thenReturn(new HashMap<>(Map.of("id",PERIOD,"status","SKIPPED","skip_reason",reason)));
        var result=service.skipPeriod(actor,PERIOD,reason);assertEquals("SKIPPED",result.get("status"));verify(repo).skipPendingPeriod(PERIOD,reason);
        verify(repo,never()).markPeriodPaid(any(),any(),any());verify(repo,never()).terminateTemplate(any(),any());verifyNoInteractions(financeRepo);}

    @Test @DisplayName("FIN-052 | Chấm dứt mẫu định kỳ, không xóa kỳ lịch sử")
    void terminatesTemplateWithoutDeletingHistory(){when(repo.terminateTemplate(TEMPLATE,ACTOR)).thenReturn(1);when(repo.findTemplate(TEMPLATE)).thenReturn(Map.of("id",TEMPLATE,"status","TERMINATED"));
        assertEquals("TERMINATED",service.terminate(actor,TEMPLATE).get("status"));verify(repo).terminateTemplate(TEMPLATE,ACTOR);verify(repo).findTemplate(TEMPLATE);verifyNoMoreInteractions(repo);verifyNoInteractions(financeRepo);}
}
