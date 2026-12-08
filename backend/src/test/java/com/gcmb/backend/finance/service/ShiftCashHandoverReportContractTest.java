package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.ShiftCashHandoverRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import tools.jackson.databind.ObjectMapper;

class ShiftCashHandoverReportContractTest {
    static final UUID BRANCH=CashClosingReportContractTest.BRANCH,RECORD=CashClosingReportContractTest.REPORT;
    static final LocalDate DAY=CashClosingReportContractTest.DAY;
    static final BigDecimal TEN=CashClosingReportContractTest.TEN;
    final ShiftCashHandoverRepository repo=mock(ShiftCashHandoverRepository.class);
    final FinanceAccess access=mock(FinanceAccess.class);
    final CashClosingService closing=mock(CashClosingService.class);
    final ShiftCashHandoverService service=new ShiftCashHandoverService(repo,access,closing,new ObjectMapper());
    final Identity receptionist=new Identity(UUID.fromString("00000000-0000-4000-8000-000000000004"),"builanhan","RECEPTIONIST","/",BRANCH,"Hoa Bằng");
    final Identity manager=new Identity(UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713"),"qlcs.hoabang","BRANCH_MANAGER","/",BRANCH,"Hoa Bằng");
    final String revision="7658b042-f875-32c1-a882-037aa3a09681";
    void reception(){when(repo.isActiveUserOfBranch(receptionist.id(),BRANCH)).thenReturn(true);when(repo.findBranchStatus(BRANCH,true)).thenReturn("ACTIVE");when(repo.findBranchTimezone(BRANCH)).thenReturn("Asia/Ho_Chi_Minh");when(repo.isConfirmedReceptionistOfShift(eq(receptionist.id()),eq(BRANCH),eq(DAY),any(),any())).thenReturn(true);}
    Map<String,Object> source(){return Map.of("expected",TEN,"opening",BigDecimal.ZERO,"cashIn",TEN,"cashOut",BigDecimal.ZERO,"revision",revision);}

    @Test @DisplayName("FIN-053 | Ca giao lưu số đếm khớp, không tạo thu chi")
    void dispatchesCountedCash(){reception();when(closing.sourceAt(eq(BRANCH),eq(DAY),any())).thenReturn(source());when(repo.getRecord(eq(ShiftCashHandoverRepository.DISPATCH_TABLE),any())).thenReturn(Map.of("status","MATCHED","actual_amount",TEN));var r=service.dispatch(receptionist,new ShiftCashHandoverService.Receive(DAY,1,TEN,"Đã kiểm đếm đủ tiền bàn giao ca sáng",true,revision));assertEquals("MATCHED",r.get("status"));verify(repo).insertRecord(eq(true),any(),eq(BRANCH),eq(DAY),eq(1),eq(TEN),eq(TEN),eq(revision),anyString(),eq("Đã kiểm đếm đủ tiền bàn giao ca sáng"),eq("MATCHED"),eq(receptionist.id()));verify(closing).sourceAt(eq(BRANCH),eq(DAY),any());verifyNoMoreInteractions(closing);}

    @Test @DisplayName("FIN-054 | Tổng quan đủ bốn ca và quản lý chỉ xem")
    void readsFourShiftOverview(){when(access.branch(manager,false)).thenReturn(BRANCH);when(repo.findBranchTimezone(BRANCH)).thenReturn("Asia/Ho_Chi_Minh");when(closing.sourceAt(eq(BRANCH),eq(DAY),any())).thenReturn(source());var r=service.overview(manager,DAY);var shifts=(List<?>)r.get("shifts");assertEquals(4,shifts.size());assertEquals(List.of("00:00–07:00","07:00–12:00","12:00–18:00","18:00–00:00"),shifts.stream().map(v->((Map<?,?>)v).get("hours")).toList());for(var v:shifts){assertEquals(false,((Map<?,?>)v).get("canDispatch"));assertEquals(false,((Map<?,?>)v).get("canReceive"));assertEquals(TEN,((Map<?,?>)v).get("expected"));}verify(repo,never()).insertRecord(anyBoolean(),any(),any(),any(),anyInt(),any(),any(),any(),any(),any(),any(),any());}

    @Test @DisplayName("FIN-055 | Ca tiếp theo nhận đúng số tiền đã giao")
    void receivesDispatchedCash(){reception();var dispatch=Map.<String,Object>of("id",RECORD,"actual_amount",TEN,"handed_at",Timestamp.from(DAY.atTime(7,0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()));when(repo.findDispatches(BRANCH,DAY,1)).thenReturn(List.of(dispatch));when(repo.remittedSinceDispatch(eq(BRANCH),any(),any())).thenReturn(BigDecimal.ZERO);when(repo.getRecord(eq(ShiftCashHandoverRepository.HANDOVER_TABLE),any())).thenReturn(Map.of("status","MATCHED","actual_amount",TEN));var r=service.receive(receptionist,new ShiftCashHandoverService.Receive(DAY,1,TEN,"Đã nhận đủ tiền bàn giao từ ca trước",true,RECORD.toString()));assertEquals(TEN,r.get("actual_amount"));verify(repo).insertRecord(eq(false),any(),eq(BRANCH),eq(DAY),eq(1),eq(TEN),eq(TEN),eq(RECORD.toString()),anyString(),eq("Đã nhận đủ tiền bàn giao từ ca trước"),eq("MATCHED"),eq(receptionist.id()));verifyNoInteractions(closing);}

    @Test @DisplayName("FIN-056 | Giải quyết chênh lệch giữ số kiểm đếm gốc")
    void resolvesDiscrepancy(){when(access.branch(manager,true)).thenReturn(BRANCH);String note="Đã kiểm đếm lại, xác nhận thiếu 1 đồng và lập biên bản xử lý";when(repo.resolveDiscrepancy(ShiftCashHandoverRepository.DISPATCH_TABLE,RECORD,BRANCH,note,manager.id())).thenReturn(1);var stored=Map.<String,Object>of("status","RESOLVED","expected_amount",TEN,"actual_amount",new BigDecimal("9999999"));when(repo.getRecord(ShiftCashHandoverRepository.DISPATCH_TABLE,RECORD)).thenReturn(stored);assertEquals(stored,service.resolve(manager,RECORD,new ShiftCashHandoverService.Resolution(note)));verify(repo).resolveDiscrepancy(ShiftCashHandoverRepository.DISPATCH_TABLE,RECORD,BRANCH,note,manager.id());verify(repo,never()).insertRecord(anyBoolean(),any(),any(),any(),anyInt(),any(),any(),any(),any(),any(),any(),any());verifyNoInteractions(closing);}
}
