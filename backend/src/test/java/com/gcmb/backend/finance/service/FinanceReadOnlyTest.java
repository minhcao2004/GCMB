package com.gcmb.backend.finance.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import tools.jackson.databind.ObjectMapper;

class FinanceReadOnlyTest {
    private static final UUID ACTOR=UUID.fromString("a981e9ce-9269-4c31-9d26-5f7751ce1fc6");
    private final FinanceRepository repository=mock(FinanceRepository.class);
    private final FinanceService service=new FinanceService(repository,null,null,null);
    private static Identity accountant(){
        return new Identity(ACTOR,"ketoan","ACCOUNTANT","/ke-toan",null,null);
    }
    @Test @DisplayName("FIN-017 | kế toán xem cả danh mục đã ngừng")
    void accountantReadsAllCategories() {
        var rows=List.<Map<String,Object>>of(Map.of("name","Bảo trì máy chiếu","active",true),
            Map.of("name","Thuê thiết bị","active",false));
        when(repository.findCategories(false)).thenReturn(rows);
        assertEquals(rows,service.accountantCategories(accountant()));
        verify(repository).findCategories(false);
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("FIN-022 | lọc danh mục hoạt động")
    void readsActiveCategories() {
        var rows=List.<Map<String,Object>>of(Map.of("name","Bảo trì máy chiếu","active",true));
        when(repository.findCategories(true)).thenReturn(rows);
        assertEquals(rows,service.categories(true));
        verify(repository).findCategories(true);
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("FIN-018 | đề nghị ghi nhận ngay chưa có phân bổ")
    void immediateExpenseHasNoAllocation() {
        UUID request=UUID.fromString("3b2faf1a-e41f-386b-90e2-a89e7765c97a");
        when(repository.findAllocations(request)).thenReturn(List.of());
        assertEquals(List.of(),service.allocations(request));
        verify(repository).findAllocations(request);
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("FIN-020 | không có metadata thì không gọi kho file")
    void readsEmptyAttachmentMetadata() {
        UUID request=UUID.fromString("f7332b1f-a419-3cce-9674-456ca0e67822");
        when(repository.findRequestAttachments(request)).thenReturn(List.of());
        assertEquals(List.of(),service.attachments(request));
        verify(repository).findRequestAttachments(request);
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("FIN-028 | xem giao dịch chuyển quỹ")
    void readsFundTransferHistory() {
        var rows=List.<Map<String,Object>>of(Map.of("code","FUND-HB-1126","amount",new BigDecimal("500000")));
        when(repository.findFundTransfers()).thenReturn(rows);
        assertEquals(rows,service.fundTransfers());
        verify(repository).findFundTransfers();
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("FIN-030 | chỉ đọc lịch sử đề nghị")
    void readsRequestHistory() {
        UUID request=UUID.fromString("ceca2a96-48a5-3c97-8f35-6a9255b9fefb");
        var rows=List.<Map<String,Object>>of(Map.of("request_id",request,"action","SUBMITTED",
            "note","Gửi kế toán duyệt UT","actor_id",ACTOR));
        when(repository.findHistory(request)).thenReturn(rows);
        assertEquals(rows,service.history(request));
        verify(repository).findHistory(request);
        verifyNoMoreInteractions(repository);
    }
    @Test @DisplayName("FIN-039 | xem trạng thái các kỳ tài chính")
    void readsPeriodActivity() {
        var periods=mock(FinancialPeriodRepository.class);
        var periodService=new FinancialPeriodService(periods,null,new ObjectMapper());
        var rows=List.<Map<String,Object>>of(Map.of("month","2026-10","status","CLOSED"),
            Map.of("month","2026-11","status","OPEN"));
        when(periods.findPeriodsWithActivity()).thenReturn(rows);
        assertEquals(rows,periodService.list(accountant()));
        verify(periods).findPeriodsWithActivity();
        verifyNoMoreInteractions(periods);
    }
    @Test @DisplayName("FIN-041 | chỉ cho ghi vào kỳ mở")
    void requiresOpenAccountingPeriod() {
        var periods=mock(FinancialPeriodRepository.class);
        var periodService=new FinancialPeriodService(periods,null,new ObjectMapper());
        var month=LocalDate.of(2026,11,1);
        when(periods.lockPeriodStatusForShare(month)).thenReturn("OPEN");
        assertDoesNotThrow(()->periodService.requireOpen(LocalDate.of(2026,11,27),"ghi nhận chi phí bảo trì"));
        var order=inOrder(periods);
        order.verify(periods).ensurePeriod(month);
        order.verify(periods).lockPeriodStatusForShare(month);
        verifyNoMoreInteractions(periods);
    }
    @Test @DisplayName("FIN-049 | số kỳ đến ngày nhắc")
    void countsDuePeriodReminders() {
        var periods=mock(RecurringExpenseRepository.class);
        var access=mock(FinanceAccess.class);
        var recurring=new RecurringExpenseService(periods,access,service);
        when(periods.countPeriodsToRemind(any(LocalDate.class))).thenReturn(3);
        LocalDate earliest=LocalDate.now(FinancialPeriodService.ZONE);
        assertEquals(3,recurring.reminderCount(accountant()));
        var captured=org.mockito.ArgumentCaptor.forClass(LocalDate.class);
        verify(periods).countPeriodsToRemind(captured.capture());
        LocalDate latest=LocalDate.now(FinancialPeriodService.ZONE);
        assertFalse(captured.getValue().isBefore(earliest));
        assertFalse(captured.getValue().isAfter(latest));
        verify(access).accountant(accountant());
        verifyNoMoreInteractions(periods);
    }
}

