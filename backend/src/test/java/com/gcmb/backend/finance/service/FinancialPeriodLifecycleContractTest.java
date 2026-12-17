package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.audit.service.MutationAudit;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.FinancialPeriodRepository;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class FinancialPeriodLifecycleContractTest {
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID PERIOD=UUID.fromString("4f7286e6-e275-47ab-aac0-448e3b4c539c");
    private static final UUID TRANSACTION=UUID.fromString("eb84a59a-0670-3c44-a94e-32e51e3d875b");
    private static final LocalDate MONTH=LocalDate.of(2026,11,1);
    private final FinancialPeriodRepository repo=mock(FinancialPeriodRepository.class);
    private final MutationAudit audit=mock(MutationAudit.class);
    private final FinancialPeriodService service=new FinancialPeriodService(repo,audit,new ObjectMapper());
    private final Identity actor=new Identity(ACTOR,"ketoan","ACCOUNTANT","/",null,null);

    @Test @DisplayName("FIN-038 | Khóa kỳ đã kết thúc sau khi mọi điều kiện hoàn tất")
    void closesCompletedFinancialPeriodWithAudit(){when(repo.lockPeriodIdForUpdate(MONTH)).thenReturn(PERIOD);when(repo.lockPeriodStatusById(PERIOD)).thenReturn("OPEN");
        when(repo.closePeriod(PERIOD,ACTOR,"Đã kiểm tra đối soát và hoàn tất công việc kỳ")).thenReturn(1);
        when(audit.recordWithMetadata(eq("CLOSE_FINANCIAL_PERIOD"),eq("FINANCIAL_PERIOD"),eq(PERIOD),any(),any(),isNull())).thenAnswer(i->i.<Supplier<UUID>>getArgument(3).get());
        when(repo.getPeriodView(PERIOD)).thenReturn(Map.of("id",PERIOD,"status","CLOSED"));
        var result=service.close(actor,MONTH,true,"Đã kiểm tra đối soát và hoàn tất công việc kỳ");assertEquals("CLOSED",result.get("status"));
        verify(repo).closePeriod(PERIOD,ACTOR,"Đã kiểm tra đối soát và hoàn tất công việc kỳ");
        verify(audit).recordWithMetadata(eq("CLOSE_FINANCIAL_PERIOD"),eq("FINANCIAL_PERIOD"),eq(PERIOD),any(),any(),isNull());}

    @Test @DisplayName("FIN-040 | Điều kiện khóa kỳ trả rõ công việc tồn đọng, chỉ đọc")
    void listsPeriodCloseBlockersWithoutWriting(){when(repo.countUnreconciledClosings(MONTH,MONTH.plusMonths(1))).thenReturn(2L);when(repo.countPendingExpenseRequests(MONTH,MONTH.plusMonths(1))).thenReturn(1L);
        var result=service.readiness(actor,MONTH);assertEquals(false,result.get("canClose"));assertEquals("2026-11",result.get("month"));
        var checks=(List<Map<String,Object>>)result.get("checks");assertEquals(2L,checks.stream().filter(c->c.get("key").equals("cashReconciliation")).findFirst().orElseThrow().get("pendingCount"));
        assertEquals(1L,checks.stream().filter(c->c.get("key").equals("expenses")).findFirst().orElseThrow().get("pendingCount"));
        assertTrue(mockingDetails(repo).getInvocations().stream().allMatch(i->i.getMethod().getName().startsWith("find")||i.getMethod().getName().startsWith("count")));verifyNoInteractions(audit);}

    @Test @DisplayName("FIN-042 | Lưu kết luận giao dịch chưa khớp trong audit")
    void resolvesUnmatchedBankTransactionWithoutChangingOriginalAmount(){String note="Đã xác minh khoản chuyển nhầm và ghi nhận biên bản xử lý";
        var original=Map.<String,Object>of("id",TRANSACTION,"match_status","UNMATCHED","resolution_status","UNRESOLVED","amount",100000);
        when(repo.lockSePayTransaction(TRANSACTION)).thenReturn(List.of(original));
        when(audit.record(eq("RESOLVE_SEPAY_EXCEPTION"),eq("BANK_TRANSACTION"),eq(TRANSACTION),any(),any())).thenAnswer(i->i.<Supplier<UUID>>getArgument(3).get());
        when(repo.getSePayTransactionView(TRANSACTION)).thenReturn(Map.of("id",TRANSACTION,"resolution_status","RESOLVED","amount",100000));
        var result=service.resolveSePayException(actor,TRANSACTION,note);assertEquals("RESOLVED",result.get("resolution_status"));assertEquals(100000,result.get("amount"));
        verify(repo).resolveSePayTransaction(TRANSACTION,ACTOR,note);verify(repo).lockSePayTransaction(TRANSACTION);verify(repo).getSePayTransactionView(TRANSACTION);verifyNoMoreInteractions(repo);}
}
