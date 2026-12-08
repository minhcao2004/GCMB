package com.gcmb.backend.finance.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.FinanceRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.web.server.ResponseStatusException;

class FinanceLifecycleContractTest {
    private static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ACTOR=UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194");
    private static final UUID REQUEST=UUID.fromString("b0b4735c-9fe1-3b2d-be71-526a956a72fc");
    private static final UUID CATEGORY=UUID.fromString("844dea47-84f3-3388-9102-770412c8c5fa");
    private static final UUID KEY=UUID.fromString("070fdac9-c6e2-374e-b6c8-f3b1c4299e77");
    private static final LocalDate DAY=LocalDate.of(2026,11,27);
    private static final BigDecimal AMOUNT=new BigDecimal("100000");
    private final FinanceRepository repo=mock(FinanceRepository.class);
    private final FinancialPeriodService periods=mock(FinancialPeriodService.class);
    private final OperatingPolicyService policy=mock(OperatingPolicyService.class);
    private final FinanceService service=new FinanceService(repo,null,periods,policy);
    private Identity actor(String role){return new Identity(ACTOR,role.equals("ACCOUNTANT")?"ketoan":role.equals("HEAD_OFFICE_MANAGER")?"qlcc":"qlcs.hoabang",role,"/",BRANCH,"Hoa Bằng");}
    private Map<String,Object> request(String status){return new HashMap<>(Map.<String,Object>of("id",REQUEST,"code","EXP-HB-1127-01","branch_id",BRANCH,"status",status,
        "kind","PAYMENT","origin","ACCOUNTANT","amount",AMOUNT,"expense_on",DAY,"invoice_required",false));}

    static Stream<Arguments> missingProof(){return Stream.of(Arguments.of("FIN-019",19),Arguments.of("FIN-032",32),Arguments.of("FIN-024",24),Arguments.of("FIN-033",33));}
    @ParameterizedTest(name="{0}") @MethodSource("missingProof")
    void rejectsPaymentWithoutProof(String id,int scenario){var accountant=actor("ACCOUNTANT");
        when(repo.findRequest(REQUEST)).thenReturn(Optional.of(request(scenario==19?"WAITING_ACCOUNTANT":"APPROVED_TO_PAY")),Optional.of(request("APPROVED_TO_PAY")));
        when(repo.approveWaitingAccountantRequest(REQUEST,ACTOR)).thenReturn(1);when(repo.branchExists(BRANCH)).thenReturn(true);
        var failure=assertThrows(ResponseStatusException.class,()->{switch(scenario){
            case 19->service.approveAndPay(accountant,REQUEST,"Đồng ý chi sửa thiết bị","PC-HB-20261127-01",null,"CASH","","",null,null);
            case 32->service.pay(accountant,REQUEST,"PC-HB-20261127-01",null,"CASH","","",null,null);
            case 24->service.createDirectExpense(accountant,KEY,BRANCH,CATEGORY,AMOUNT,DAY,"Thay dây HDMI phòng K01","Trung tâm kỹ thuật Hoa Bằng","","","CASH","PC-HB-20261127-01",null,null,null,null);
            default->service.recordRecurringExpensePayment(accountant,KEY,BRANCH,CATEGORY,DAY,DAY.withDayOfMonth(1),AMOUNT,BigDecimal.ONE,"Công ty Viễn thông Hà Nội","0123456789","Vietcombank","Điều chỉnh theo hóa đơn dịch vụ",null,null);}});
        assertEquals(400,failure.getStatusCode().value());assertEquals("Vui lòng đính kèm chứng từ hoặc minh chứng cho khoản đề nghị thanh toán.",failure.getReason());
        verify(repo,never()).lockAccountantFund();
        assertTrue(mockingDetails(repo).getInvocations().stream().noneMatch(i->Set.of("insertExpensePayment","markRequestPaid","insertFinancialTransaction").contains(i.getMethod().getName())));
    }

    static Stream<Arguments> summaries(){return Stream.of(Arguments.of("FIN-021","BRANCH_MANAGER"),Arguments.of("FIN-029","HEAD_OFFICE_MANAGER"),Arguments.of("FIN-037","ACCOUNTANT"));}
    @ParameterizedTest(name="{0}") @MethodSource("summaries")
    void readsRoleScopedFinanceSummary(String id,String role){when(repo.accountantFundBalance()).thenReturn(new BigDecimal("10000000"));
        var result=switch(role){case "BRANCH_MANAGER"->service.branchSummary(actor(role));case "HEAD_OFFICE_MANAGER"->service.headOfficeSummary(actor(role));default->service.summary(actor(role));};
        assertTrue(result.containsKey("categories"));assertTrue(result.containsKey("requests"));
        verify(repo).findRequests(role.equals("BRANCH_MANAGER")?BRANCH:null);verify(repo).findCategories(role.equals("BRANCH_MANAGER"));
        if(role.equals("ACCOUNTANT"))assertEquals(new BigDecimal("10000000"),result.get("balance"));
        assertTrue(mockingDetails(repo).getInvocations().stream().allMatch(i->i.getMethod().getName().startsWith("find")||i.getMethod().getName().equals("accountantFundBalance")));}

    @ParameterizedTest(name="FIN-031 | {0}") @ValueSource(strings={"BRANCH_MANAGER","ACCOUNTANT","HEAD_OFFICE_MANAGER"})
    void readsRequestsInRoleScope(String role){var expected=new HashMap<>(request("WAITING_ACCOUNTANT"));when(repo.findRequests(role.equals("BRANCH_MANAGER")?BRANCH:null)).thenReturn(List.of(expected));
        var result=service.listRequests(actor(role));assertEquals(1,result.size());assertEquals(REQUEST,result.get(0).get("id"));assertEquals(List.of(),result.get(0).get("history"));
        verify(repo).findRequests(role.equals("BRANCH_MANAGER")?BRANCH:null);
        assertTrue(mockingDetails(repo).getInvocations().stream().allMatch(i->i.getMethod().getName().startsWith("find")));}

    @Test @DisplayName("FIN-025 | Quản lý chuỗi lập khoản chuyển quỹ chờ xác nhận")
    void createsInternalFundTransfer(){when(repo.getFundTransfer(any())).thenAnswer(i->Map.of("id",i.getArgument(0),"amount",AMOUNT,"status","PENDING"));
        var result=service.createFundTransfer(actor("HEAD_OFFICE_MANAGER"),AMOUNT,DAY,"CAPQUY-20261127-01");
        verify(repo).insertFundTransfer(eq((UUID)result.get("id")),startsWith("FUND-"),eq(AMOUNT),eq(DAY),eq("CAPQUY-20261127-01"),eq(ACTOR));
        verify(periods).requireOpen(DAY,"tạo giao dịch cấp quỹ");assertEquals(AMOUNT,result.get("amount"));verify(repo,never()).lockAccountantFund();}

    @Test @DisplayName("FIN-023 | Kế toán xác nhận khoản cấp quỹ đang chờ")
    void confirmsPendingInternalFundTransfer(){when(repo.findFundTransferSentOn(KEY)).thenReturn(List.of(Map.of("sent_on",DAY)));
        when(repo.confirmFundTransfer(KEY,ACTOR)).thenReturn(1);when(repo.getFundTransfer(KEY)).thenReturn(Map.of("id",KEY,"status","CONFIRMED","amount",AMOUNT));
        var result=service.confirmFundTransfer(actor("ACCOUNTANT"),KEY);assertEquals("CONFIRMED",result.get("status"));
        var order=inOrder(repo);order.verify(repo).lockAccountantFund();order.verify(repo).confirmFundTransfer(KEY,ACTOR);verify(periods).requireOpen(DAY,"xác nhận giao dịch cấp quỹ");}

    @Test @DisplayName("FIN-026 | Lập đề nghị chi trong hạn mức, chưa chi tiền")
    void submitsBranchPaymentRequest(){var category=Map.<String,Object>of("active",true,"cost_type","OPEX","recognition_mode","IMMEDIATE");
        when(repo.lockCategoryForUse(CATEGORY)).thenReturn(List.of(category));when(policy.paymentLimitForNewRequest()).thenReturn(new BigDecimal("3000000"));
        when(repo.findRequest(any())).thenAnswer(i->Optional.of(new HashMap<>(Map.<String,Object>of("id",i.<UUID>getArgument(0),"status","WAITING_ACCOUNTANT"))));
        var result=service.createRequest(actor("BRANCH_MANAGER"),"PAYMENT",CATEGORY,AMOUNT,DAY,"Thay dây HDMI phòng K01","Trung tâm kỹ thuật Hoa Bằng","","",List.of());
        verify(repo).insertBranchRequest(eq((UUID)result.get("id")),startsWith("EXP-"),eq("PAYMENT"),eq(BRANCH),eq(CATEGORY),eq("OPEX"),eq("IMMEDIATE"),isNull(),eq(AMOUNT),eq(DAY),eq("Thay dây HDMI phòng K01"),eq("Trung tâm kỹ thuật Hoa Bằng"),eq(""),eq(""),eq(ACTOR),eq("WAITING_ACCOUNTANT"),eq(new BigDecimal("3000000")));
        verify(repo).insertHistory((UUID)result.get("id"),ACTOR,"SUBMITTED","Gửi kế toán duyệt");verify(repo,never()).lockAccountantFund();}

    @Test @DisplayName("FIN-027 | Danh mục đã được tham chiếu không được xóa")
    void protectsReferencedCategory(){when(repo.lockCategory(CATEGORY)).thenReturn(true);when(repo.categoryIsReferenced(CATEGORY)).thenReturn(true);
        var failure=assertThrows(ResponseStatusException.class,()->service.deleteCategory(actor("ACCOUNTANT"),CATEGORY));assertEquals(409,failure.getStatusCode().value());
        assertEquals("Không thể thực hiện cách xóa này vì sẽ làm mất hoặc thay đổi dữ liệu liên quan. Lịch sử nghiệp vụ và các bản ghi liên quan phải được giữ nguyên.",failure.getReason());verify(repo,never()).deleteCategory(any());}

    @Test @DisplayName("FIN-034 | Duyệt đề nghị trong hàng kế toán, không chi tiền")
    void approvesRequestWithoutPaying(){when(repo.findRequest(REQUEST)).thenReturn(Optional.of(request("WAITING_ACCOUNTANT")),Optional.of(request("APPROVED_TO_PAY")));
        when(repo.reviewAsAccountant(REQUEST,"APPROVED_TO_PAY",ACTOR)).thenReturn(1);
        var result=service.review(actor("ACCOUNTANT"),REQUEST,true,"Đồng ý chi sửa thiết bị");assertEquals("APPROVED_TO_PAY",result.get("status"));
        verify(repo).reviewAsAccountant(REQUEST,"APPROVED_TO_PAY",ACTOR);verify(repo).insertHistory(REQUEST,ACTOR,"APPROVED","Đồng ý chi sửa thiết bị");verify(repo,never()).lockAccountantFund();}

    @Test @DisplayName("FIN-035 | Sửa danh mục chi ghi nhận ngay")
    void updatesImmediateExpenseCategory(){when(repo.updateCategory(CATEGORY,"Chi phí vận hành khác","Khoản chi lẻ tại cơ sở","OTHER","OPEX","VARIABLE","IMMEDIATE",null,false,true)).thenReturn(1);
        when(repo.getCategory(CATEGORY)).thenReturn(Map.of("id",CATEGORY,"name","Chi phí vận hành khác","recognition_mode","IMMEDIATE"));
        var result=service.saveCategory(actor("ACCOUNTANT"),CATEGORY,"Chi phí vận hành khác","Khoản chi lẻ tại cơ sở","OTHER","OPEX","VARIABLE","IMMEDIATE",null,false,true);
        assertEquals("Chi phí vận hành khác",result.get("name"));verify(repo).updateCategory(CATEGORY,"Chi phí vận hành khác","Khoản chi lẻ tại cơ sở","OTHER","OPEX","VARIABLE","IMMEDIATE",null,false,true);}

    @Test @DisplayName("FIN-036 | Ngừng danh mục, giữ tham chiếu lịch sử")
    void deactivatesCategoryWithoutDeleting(){when(repo.setCategoryActive(CATEGORY,false)).thenReturn(1);when(repo.getCategory(CATEGORY)).thenReturn(Map.of("id",CATEGORY,"active",false));
        assertEquals(false,service.setCategoryActive(actor("ACCOUNTANT"),CATEGORY,false).get("active"));verify(repo).setCategoryActive(CATEGORY,false);verify(repo,never()).deleteCategory(any());}
}
