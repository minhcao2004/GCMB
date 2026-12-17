package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.CashClosingRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import tools.jackson.databind.ObjectMapper;

class CashClosingReportContractTest {
    static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"), ACCOUNT=UUID.fromString("ead76327-f39f-4454-b5be-48a507368dd7"), REPORT=UUID.fromString("a8067523-3715-4cb4-9926-da86ecfc0040");
    static final LocalDate DAY=LocalDate.of(2026,11,27);
    static final BigDecimal TEN=new BigDecimal("10000000");
    final CashClosingRepository repo=mock(CashClosingRepository.class);
    final FinanceAccess access=mock(FinanceAccess.class);
    final FinancialPeriodService periods=mock(FinancialPeriodService.class);
    final ObjectMapper mapper=new ObjectMapper();
    final CashClosingService service=new CashClosingService(repo,access,mapper,null,periods);
    final Identity manager=new Identity(UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713"),"qlcs.hoabang","BRANCH_MANAGER","/",BRANCH,"Hoa Bằng");
    final Identity accountant=new Identity(UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194"),"ketoan","ACCOUNTANT","/",null,null);

    Map<String,Object> row(String status,BigDecimal variance){var r=new HashMap<String,Object>();r.put("id",REPORT);r.put("branch_id",BRANCH);r.put("business_date",DAY);r.put("source_snapshot","{}");r.put("status",status);r.put("expected_closing",TEN);r.put("actual_closing",TEN.add(variance));r.put("variance",variance);r.put("explanation","Đã kiểm đếm lại và ghi nhận thiếu 1 đồng");return r;}
    void detailRows(String status,BigDecimal variance){when(repo.findClosing(REPORT)).thenAnswer(i->List.of(row(status,variance)));}
    void source(){when(access.branch(manager,false)).thenReturn(BRANCH);when(access.branch(manager,true)).thenReturn(BRANCH);when(repo.findActiveDrawerAccounts(BRANCH)).thenReturn(List.of(ACCOUNT));when(repo.findBranchTimezone(BRANCH)).thenReturn("Asia/Ho_Chi_Minh");when(repo.findCashMovementsBefore(eq(ACCOUNT),eq(BRANCH),any())).thenReturn(List.of(Map.of("id",REPORT,"kind","RECEIPT","time",Timestamp.from(DAY.atTime(12,0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()),"amount",TEN,"description","Thu tiền phòng ngày 27/11")));}

    @Test @DisplayName("FIN-001 | Chi tiết giữ nguyên nguồn và lịch sử báo cáo")
    void readsClosingDetail(){detailRows("SUBMITTED",BigDecimal.ZERO);when(access.branch(manager,false)).thenReturn(BRANCH);var r=service.detail(manager,REPORT);assertEquals(TEN,r.get("actual_closing"));assertEquals("SUBMITTED",r.get("status"));assertEquals(Map.of(),r.get("source"));assertEquals(List.of(),r.get("versions"));verify(repo,never()).markClosingReconciled(any());verifyNoInteractions(periods);}

    @Test @DisplayName("FIN-002 | Chỉ trả cảnh báo chênh lệch trong bộ lọc")
    void filtersVarianceAlerts(){when(repo.findClosings(BRANCH,DAY,DAY,"SUBMITTED")).thenReturn(new ArrayList<>(List.of(row("SUBMITTED",new BigDecimal("-1")),row("SUBMITTED",BigDecimal.ZERO))));var r=service.list(accountant,DAY,DAY,BRANCH,"SUBMITTED",true);assertEquals(1,r.size());assertEquals(new BigDecimal("-1"),r.get(0).get("variance"));assertFalse(r.get(0).containsKey("source_snapshot"));verify(access).accountant(accountant);verify(repo,never()).insertReconciliation(any(),any(),any(),any());}

    @Test @DisplayName("FIN-003 | Đọc thông báo của đúng kế toán")
    void readsAccountantNotifications(){var rows=List.of(Map.<String,Object>of("closing_id",REPORT,"variance",new BigDecimal("-1")));when(repo.findNotifications(accountant.id())).thenReturn(rows);assertEquals(rows,service.notifications(accountant));verify(repo).findNotifications(accountant.id());verifyNoMoreInteractions(repo);}

    @Test @DisplayName("FIN-004 | Xem trước tính đúng tiền mặt từ giao dịch nguồn")
    void previewsCashSource(){source();var r=service.preview(manager,DAY);assertEquals(BigDecimal.ZERO,r.get("opening"));assertEquals(TEN,r.get("cashIn"));assertEquals(BigDecimal.ZERO,r.get("cashOut"));assertEquals(TEN,r.get("expected"));verify(repo,never()).insertReport(any(),anyInt());verifyNoInteractions(periods);}

    @Test @DisplayName("FIN-005 | Đối soát giữ nguyên số đếm và lưu kết luận")
    void reconcilesSubmittedReport(){detailRows("SUBMITTED",new BigDecimal("-1"));var r=service.reconcile(accountant,REPORT,new CashClosingService.Review(true,"Đã kiểm đếm lại và xác nhận thiếu 1 đồng theo biên bản"));assertEquals(new BigDecimal("9999999"),r.get("actual_closing"));verify(repo).insertReconciliation(REPORT,accountant.id(),"RECONCILED","Đã kiểm đếm lại và xác nhận thiếu 1 đồng theo biên bản");verify(repo).markClosingReconciled(REPORT);verify(periods).requireOpen(DAY,"thay đổi báo cáo hoặc số dư két");}

    @Test @DisplayName("FIN-006 | Nộp hết két từ đúng ngày nguồn")
    void remitsFullDrawer(){source();UUID key=UUID.fromString("6c8fdd5e-34b7-44e2-aadc-6ccddf16a10e");when(repo.getRemittance(any())).thenAnswer(i->Map.of("amount",TEN,"reference","NOP-HB-20261127-01"));var r=service.remit(manager,new CashClosingService.Remittance(DAY,TEN,"Nộp doanh thu ngày 27/11 cho kế toán","NOP-HB-20261127-01",key,true));assertEquals(TEN,r.get("amount"));verify(repo).insertRemittance(any(),eq(ACCOUNT),eq(BRANCH),eq(DAY),any(),eq(TEN),eq("Nộp doanh thu ngày 27/11 cho kế toán"),eq("NOP-HB-20261127-01"),eq(manager.id()),eq(key),eq(TEN),eq(true));}

    @Test @DisplayName("FIN-007 | Trả báo cáo để bổ sung giải trình")
    void returnsReportForExplanation(){detailRows("SUBMITTED",new BigDecimal("-1"));var r=service.returnReport(accountant,REPORT,new CashClosingService.Review(false,"Bổ sung biên bản kiểm đếm xác minh thiếu 1 đồng"));assertEquals(new BigDecimal("-1"),r.get("variance"));verify(repo).updateReportState(REPORT,"NEEDS_EXPLANATION");verify(repo).insertReconciliation(REPORT,accountant.id(),"NEEDS_EXPLANATION","Bổ sung biên bản kiểm đếm xác minh thiếu 1 đồng");verify(repo,never()).markClosingReconciled(any());}

    @Test @DisplayName("FIN-008 | Trạng thái đúng ngày và cơ sở")
    void readsStatuses(){var rows=List.of(Map.<String,Object>of("branch_id",BRANCH,"status","SUBMITTED"));when(repo.findBranchClosingStatuses(DAY,BRANCH)).thenReturn(rows);assertEquals(rows,service.statuses(accountant,DAY,BRANCH));verify(repo).findBranchClosingStatuses(DAY,BRANCH);verifyNoMoreInteractions(repo);}

    @Test @DisplayName("FIN-009 | Gửi bản chốt đầu tiên với phiên bản nguồn đã xem")
    void submitsFirstClosing(){source();String revision=(String)service.preview(manager,DAY).get("revision");when(repo.findClosing(any())).thenAnswer(i->List.of(row("SUBMITTED",BigDecimal.ZERO)));var r=service.submit(manager,new CashClosingService.Submit(DAY,TEN,"Đã kiểm đếm đủ tiền cuối ngày",revision,null),null);assertEquals(TEN,r.get("actual_closing"));verify(repo).insertClosing(any(),eq(BRANCH),eq(ACCOUNT),eq(DAY),eq(BigDecimal.ZERO),eq(TEN),eq(BigDecimal.ZERO),eq(TEN),eq(TEN),eq(BigDecimal.ZERO),eq("Đã kiểm đếm đủ tiền cuối ngày"),eq(manager.id()),anyString());verify(repo).insertReport(any(),eq(1));verify(repo).insertReportRevision(any(),eq(1),anyString(),eq(manager.id()));}
}
