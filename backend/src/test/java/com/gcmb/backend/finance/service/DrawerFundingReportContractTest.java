package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.DrawerFundingRepository;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class DrawerFundingReportContractTest {
    static final UUID BRANCH=CashClosingReportContractTest.BRANCH,ACCOUNT=CashClosingReportContractTest.ACCOUNT,FUNDING=CashClosingReportContractTest.REPORT;
    static final BigDecimal AMOUNT=new BigDecimal("500000");
    final DrawerFundingRepository repo=mock(DrawerFundingRepository.class);
    final FinanceAccess access=mock(FinanceAccess.class);
    final CashClosingService closing=mock(CashClosingService.class);
    final DrawerFundingService service=new DrawerFundingService(repo,access,closing,null);
    final Identity manager=new Identity(UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713"),"qlcs.hoabang","BRANCH_MANAGER","/",BRANCH,"Hoa Bằng");
    final Identity accountant=new Identity(UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194"),"ketoan","ACCOUNTANT","/",null,null);
    Map<String,Object> funding(){return new HashMap<>(Map.of("id",FUNDING,"branch_id",BRANCH,"account_id",ACCOUNT,"requested_by",manager.id(),"status","REQUESTED","amount",AMOUNT,"recipient_name","Phạm Hoàng Long"));}
    Map<String,Object> recipient(){return Map.of("recipient_name","Phạm Hoàng Long","recipient_bank_name","Vietcombank","recipient_bank_account","0123456789","recipient_bank_holder","PHAM HOANG LONG");}

    @Test @DisplayName("FIN-010 | Người nhận lấy từ đúng hồ sơ người gửi")
    void completesRecipientFromRequester(){var current=funding();current.remove("recipient_name");when(repo.lockFunding(FUNDING)).thenReturn(List.of(current));when(repo.findRecipientOfUser(manager.id())).thenReturn(recipient());when(repo.getFunding(FUNDING)).thenReturn(funding());service.completeRecipient(accountant,FUNDING);verify(repo).updateRecipient(FUNDING,"Phạm Hoàng Long","Vietcombank","0123456789","PHAM HOANG LONG");verify(repo,never()).markPaid(any(),any(),any(),any(),any(),any(),any());}

    @Test @DisplayName("FIN-011 | Tổng quan cấp két giữ nguyên quỹ")
    void readsFundingOverview(){when(repo.accountantFundBalance()).thenReturn(new BigDecimal("10000000"));var requests=List.of(funding());requests.get(0).put("evidence_object_key","cap-ket/receipt.pdf");when(repo.findRequests(BRANCH)).thenReturn(requests);var r=service.overview(accountant,BRANCH);assertEquals(new BigDecimal("10000000"),r.get("fundBalance"));assertEquals(requests,r.get("requests"));assertTrue((Boolean)requests.get(0).get("hasEvidence"));assertFalse(requests.get(0).containsKey("evidence_object_key"));verify(repo,never()).insertRequest(any(),any(),any(),any(),any(),any(),any(),any(),any(),any(),any(),any());}

    @ParameterizedTest(name="FIN-{0}") @ValueSource(ints={12,13})
    void paysPendingFundingWithReference(int number){when(repo.lockFunding(FUNDING)).thenReturn(List.of(funding()));when(repo.lockDrawerAccount(ACCOUNT)).thenReturn(Map.of("active",true,"kind","CASH_DRAWER","status","ACTIVE","branch_id",BRANCH,"timezone","Asia/Ho_Chi_Minh"));when(repo.accountantFundBalance()).thenReturn(new BigDecimal("10000000"));when(repo.getFunding(FUNDING)).thenReturn(new HashMap<>(Map.of("id",FUNDING,"status","PAID","amount",AMOUNT)));String reference=number==12?"CAPKET-HB-20261127-01":"CAPKET-HB-20261127-02";String note=number==12?"Đã chuyển 500.000đ bổ sung két":"Đã cấp tiền két theo yêu cầu";var input=new DrawerFundingService.Payment(true,reference,note);var result=number==12?service.pay(accountant,FUNDING,input):service.pay(accountant,FUNDING,input,null);assertEquals("PAID",result.get("status"));verify(repo).markPaid(FUNDING,accountant.id(),reference,note,null,null,null);verify(access).lock();}

    @Test @DisplayName("FIN-014 | Từ chối cấp két không gọi thanh toán")
    void rejectsPendingFunding(){when(repo.lockFunding(FUNDING)).thenReturn(List.of(funding()));when(repo.getFunding(FUNDING)).thenReturn(new HashMap<>(Map.of("status","REJECTED")));var r=service.reject(accountant,FUNDING,new DrawerFundingService.Payment(false,"","Cơ sở cần kiểm tra lại nhu cầu cấp két"));assertEquals("REJECTED",r.get("status"));verify(repo).markRejected(FUNDING,accountant.id(),"Cơ sở cần kiểm tra lại nhu cầu cấp két");verify(repo,never()).markPaid(any(),any(),any(),any(),any(),any(),any());}

    @Test @DisplayName("FIN-015 | Két 0đ chấp nhận ngưỡng yêu cầu 500.000đ")
    void requestsMinimumFundingForEmptyDrawer(){when(access.branch(manager,true)).thenReturn(BRANCH);when(closing.preview(manager,null)).thenReturn(Map.of("accountId",ACCOUNT,"currentBalance",BigDecimal.ZERO));when(repo.findRecipientOfUser(manager.id())).thenReturn(recipient());when(repo.getFunding(any())).thenReturn(funding());UUID key=UUID.fromString("b2d2809a-c490-4448-9192-9dca4dc36b94");var r=service.request(manager,new DrawerFundingService.Request(AMOUNT,"Bổ sung tiền lẻ phục vụ trả khách",key));assertEquals("REQUESTED",r.get("status"));verify(repo).insertRequest(any(),startsWith("KET-"),eq(BRANCH),eq(ACCOUNT),eq(AMOUNT),eq("Bổ sung tiền lẻ phục vụ trả khách"),eq(manager.id()),eq(key),eq("Phạm Hoàng Long"),eq("Vietcombank"),eq("0123456789"),eq("PHAM HOANG LONG"));verify(repo,never()).markPaid(any(),any(),any(),any(),any(),any(),any());}
}
