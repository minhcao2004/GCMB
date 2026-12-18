package com.gcmb.backend.workforce.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.finance.repository.OperatingPolicyRepository.AttendanceReward;
import com.gcmb.backend.finance.service.*;
import com.gcmb.backend.workforce.repository.PayrollRepository;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

class PayrollLifecycleReportContractTest {
    static final UUID BRANCH=UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e"),EMPLOYEE=UUID.fromString("49b033c5-1ff8-3918-8826-4f58ecd3f8c8"),FUND=UUID.fromString("ead76327-f39f-4454-b5be-48a507368dd7"),PERIOD=UUID.fromString("53993b47-99a0-4166-ae78-dee21667ab23"),ENTRY=UUID.fromString("e9fb1200-9257-4247-97a3-9ad1fc4efc15");
    static final LocalDate MONTH=LocalDate.of(2026,11,1),DAY=LocalDate.of(2026,11,26);
    static final BigDecimal ZERO=BigDecimal.ZERO,RATE=new BigDecimal("40000"),WAGE=new BigDecimal("440000"),ADVANCE=new BigDecimal("100000");
    final PayrollRepository repo=mock(PayrollRepository.class);
    final FinanceAccess access=mock(FinanceAccess.class);
    final FinancialPeriodService periods=mock(FinancialPeriodService.class);
    final OperatingPolicyService policy=mock(OperatingPolicyService.class);
    final PayrollService service=new PayrollService(repo,access,new ObjectMapper(),periods,policy);
    final Identity manager=new Identity(UUID.fromString("6abda81c-8a57-4171-a828-a137ee6a3713"),"qlcs.hoabang","BRANCH_MANAGER","/",BRANCH,"Hoa Bằng");
    final Identity accountant=new Identity(UUID.fromString("f44a39a5-de46-4b8b-ab12-c77a65d6c194"),"ketoan","ACCOUNTANT","/",null,null);
    Map<String,Object> payroll(String status,long version){return new HashMap<>(Map.of("id",PERIOD,"status",status,"version",version));}
    Map<String,Object> entry(BigDecimal net){return new HashMap<>(Map.of("id",ENTRY,"employee_id",EMPLOYEE,"net_amount",net,"submitted_branch_id",BRANCH,"name","Bùi Lan Hân","bank_name_snapshot","Vietcombank","bank_account_snapshot","0123456789","bank_holder_snapshot","BUI LAN HAN"));}
    Map<String,Object> work(LocalDate day,int from,int to,String periodStatus){return new HashMap<>(Map.of("status","WORKED","branch_id",BRANCH,"work_date",java.sql.Date.valueOf(day),"timezone","Asia/Ho_Chi_Minh","starts_at",Timestamp.from(day.atTime(from,0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()),"ends_at",Timestamp.from(day.atTime(to,0).atZone(ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()),"period_status",periodStatus));}
    void earnings(boolean elevenHours,String periodStatus){var rows=new ArrayList<Map<String,Object>>();rows.add(work(DAY,7,12,periodStatus));if(elevenHours)rows.add(work(DAY.plusDays(1),12,18,periodStatus));when(repo.findMonthAttendance(EMPLOYEE,MONTH)).thenReturn(rows);when(repo.findBranchHourlyRate(eq(BRANCH),eq(EMPLOYEE),any())).thenReturn(List.of(RATE));when(policy.attendanceRewardForMonth(MONTH)).thenReturn(new AttendanceReward(ZERO,160));when(repo.sumPaidAdvances(EMPLOYEE,PERIOD)).thenReturn(ZERO);when(repo.sumApprovedAdjustments(PERIOD,EMPLOYEE)).thenReturn(ZERO);}
    void fund(){when(repo.lockActiveCentralFund(FUND)).thenReturn(List.of(Map.of("id",FUND,"name","Quỹ kế toán")));when(repo.accountantFundBalance()).thenReturn(new BigDecimal("10000000"));when(repo.shareFinancialPeriod(any())).thenReturn(Map.of("id",PERIOD,"status","OPEN"));}
    void branch(){when(access.branch(eq(manager),anyBoolean())).thenReturn(BRANCH);when(repo.findSettlementEmployees(BRANCH,MONTH)).thenReturn(List.of(Map.of("id",EMPLOYEE,"code","NV09007","full_name","Bùi Lan Hân")));}

    @ParameterizedTest(name="PAY-{0}") @ValueSource(ints={1,16})
    void recordsAdvanceBeforeFinalSalary(int scenario){earnings(scenario==16,"OPEN");fund();when(repo.findPayrollPeriod(MONTH)).thenReturn(List.of(payroll(scenario==16?"CONFIRMED":"DRAFT",1)));when(repo.findCurrentBranch(EMPLOYEE)).thenReturn(List.of(BRANCH));if(scenario==16)when(repo.findEntryNetAmount(PERIOD,EMPLOYEE)).thenReturn(List.of(Map.of("id",ENTRY,"net_amount",WAGE)));String suffix=scenario==1?"01":"02";var input=new PayrollService.Pay(EMPLOYEE,FUND,ADVANCE,"PAID","UNG-NV09007-202611-"+suffix,"ung-nv09007-202611-"+suffix);service.advance(accountant,"2026-11",input);verify(repo).insertPaidAdvance(any(),eq(EMPLOYEE),eq(PERIOD),eq(BRANCH),eq(ADVANCE),eq(accountant.id()),eq(input.reference()),eq(input.requestId()));verify(repo).insertPayrollOutflow(any(),eq(PERIOD),any(),eq(true),any(),eq(accountant.id()),eq(FUND),eq(BRANCH),eq(ADVANCE));if(scenario==16)verify(repo).deductAdvanceFromEntry(eq(ENTRY),any(),eq(ADVANCE));else verify(repo,never()).deductAdvanceFromEntry(any(),any(),any());verify(repo,never()).insertSalaryPayment(any(),any(),any(),any(),any(),any(),any(),any(),any());}

    @Test @DisplayName("PAY-005 | Đơn giá mới lưu đúng cơ sở và ngày hiệu lực")
    void configuresEffectiveHourlyRate(){when(access.branch(eq(manager),anyBoolean())).thenReturn(BRANCH);when(repo.findPayableBranchEmployees(BRANCH)).thenReturn(List.of(Map.of("id",EMPLOYEE)));var input=new PayrollService.Hourly(EMPLOYEE,LocalDate.of(2026,11,28),new BigDecimal("100000"),"Điều chỉnh đơn giá lễ tân sau thử việc");service.branchHourly(manager,input);verify(repo).upsertBranchHourlyRate(BRANCH,EMPLOYEE,input.effectiveFrom(),input.amount());verify(access).audit(manager,BRANCH,EMPLOYEE,"SET_BRANCH_HOURLY_PAY",null,input);verify(repo).rateAffectsSubmittedPayroll(BRANCH,EMPLOYEE,input.effectiveFrom());}

    @Test @DisplayName("PAY-006 | Chốt 660 phút công thành 440.000đ và lưu nguồn")
    void submitsClosedAttendancePayroll(){branch();earnings(true,"CLOSED");when(repo.findPayrollPeriod(MONTH)).thenReturn(List.of(payroll("DRAFT",1)));var part=new HashMap<String,Object>(Map.of("branch_id",BRANCH,"minutes",660L,"wage",WAGE,"bonus",ZERO,"penalty",ZERO,"source_snapshot","{}"));when(repo.findSubmissions(PERIOD,EMPLOYEE)).thenReturn(List.of(part));when(repo.upsertSubmittedEntry(PERIOD,EMPLOYEE,WAGE,ZERO,WAGE,BRANCH)).thenReturn(ENTRY);var preview=service.branchSettlement(manager,"2026-11",new PayrollService.BranchSettlement(EMPLOYEE,ZERO,ZERO,"Đối chiếu đủ công tháng 11",null,null),false);assertEquals(660L,preview.get("minutes"));assertEquals(WAGE,preview.get("net"));var result=service.branchSettlement(manager,"2026-11",new PayrollService.BranchSettlement(EMPLOYEE,ZERO,ZERO,"Đối chiếu đủ công tháng 11",WAGE,(String)preview.get("revision")),true);assertEquals("Đã chốt lương và gửi kế toán.",result.get("message"));verify(repo).upsertBranchSubmission(eq(PERIOD),eq(EMPLOYEE),eq(BRANCH),eq(660L),eq(WAGE),eq(ZERO),eq(ZERO),eq("Đối chiếu đủ công tháng 11"),anyString(),eq(manager.id()));verify(repo).upsertSubmittedEntry(PERIOD,EMPLOYEE,WAGE,ZERO,WAGE,BRANCH);verify(repo).applyPaidAdvances(ENTRY,EMPLOYEE,PERIOD);verify(repo,never()).insertPayrollOutflow(any(),any(),any(),anyBoolean(),any(),any(),any(),any(),any());}

    @Test
    void latePenaltiesDefaultToBranchTotalAndCanBeOverridden() {
        branch();
        earnings(true, "CLOSED");
        var first = work(DAY, 7, 12, "CLOSED");
        var second = work(DAY.plusDays(1), 12, 18, "CLOSED");
        first.put("late_penalty", new BigDecimal("20000"));
        second.put("late_penalty", new BigDecimal("30000"));
        when(repo.findMonthAttendance(EMPLOYEE, MONTH)).thenReturn(List.of(first, second));

        var summary = service.branchSummary(manager, "2026-11").get(0);
        assertEquals(new BigDecimal("50000"), summary.get("penalty"));
        assertEquals(new BigDecimal("390000"), summary.get("net"));
        for (var amount : List.of(new BigDecimal("50000"), new BigDecimal("10000"), ZERO)) {
            var request = new PayrollService.BranchSettlement(
                EMPLOYEE, ZERO, amount, (String) summary.get("reason"), null, null);
            var preview = service.branchSettlement(manager, "2026-11", request, false);
            assertEquals(WAGE.subtract(amount), preview.get("net"));
        }
    }

    @Test @DisplayName("PAY-007 | Công mở chỉ được xem, chưa sẵn sàng chốt")
    void readsUnsubmittedBranchSummary(){branch();earnings(false,"OPEN");var r=service.branchSummary(manager,"2026-11");assertEquals(1,r.size());assertEquals(new BigDecimal("200000"),r.get(0).get("wage"));assertEquals(new BigDecimal("200000"),r.get(0).get("net"));for(String key:List.of("submitted","ready","paid"))assertEquals(false,r.get(0).get(key));verify(repo,never()).upsertSubmittedEntry(any(),any(),any(),any(),any(),any());}

    @ParameterizedTest(name="PAY-{0}") @ValueSource(ints={8,9})
    void exportsOnlySubmittedPayroll(int scenario){when(repo.findPayrollPeriod(MONTH)).thenReturn(List.of(payroll("DRAFT",1)));var own=entry(WAGE);UUID other=UUID.randomUUID();var otherEntry=entry(WAGE);otherEntry.put("id",UUID.randomUUID());otherEntry.put("submitted_branch_id",other);var draft=entry(WAGE);draft.put("id",UUID.randomUUID());draft.remove("submitted_branch_id");when(repo.findPeriodEntries(PERIOD)).thenReturn(List.of(own,scenario==8?draft:otherEntry));var r=scenario==8?service.export(accountant,"2026-11"):service.export(accountant,"2026-11",BRANCH);assertEquals(List.of(own),r);assertEquals("0123456789",r.get(0).get("bank_account_snapshot"));assertEquals(WAGE,r.get(0).get("net_amount"));verify(repo,never()).insertSalaryPayment(any(),any(),any(),any(),any(),any(),any(),any(),any());verify(repo,never()).insertPayrollOutflow(any(),any(),any(),anyBoolean(),any(),any(),any(),any(),any());}

    @ParameterizedTest(name="PAY-{0}") @ValueSource(ints={11,12})
    void paysExactlyTheSubmittedNet(int scenario){fund();long version=scenario==11?6:5;BigDecimal net=scenario==11?new BigDecimal("340000"):WAGE;when(repo.findPayrollPeriod(MONTH)).thenReturn(List.of(payroll("DRAFT",version)));when(repo.findEntry(PERIOD,EMPLOYEE)).thenReturn(List.of(entry(net)));when(repo.findEmployeeName(EMPLOYEE)).thenReturn("Bùi Lan Hân");String suffix=scenario==11?"01":"02";var input=new PayrollService.Pay(EMPLOYEE,FUND,net,"PAID","LUONG-NV09007-202611-"+suffix,"luong-nv09007-202611-"+suffix);var r=service.pay(accountant,"2026-11",new PayrollService.Payments(version,List.of(input)));verify(repo).insertSalaryPayment(any(),eq(ENTRY),eq(net),eq("PAID"),any(),eq(input.reference()),isNull(),eq(accountant.id()),eq(input.requestId()));verify(repo).insertPayrollOutflow(any(),eq(PERIOD),any(),eq(false),any(),eq(accountant.id()),eq(FUND),isNull(),eq(net));verify(repo,never()).deductAdvanceFromEntry(any(),any(),any());assertEquals("PAID",((Map<?,?>)((List<?>)r.get("outcomes")).get(0)).get("status"));}

    @Test @DisplayName("PAY-015 | Lương đã trả không phát sinh chi lần hai")
    void preventsSecondFinalSalaryPayment(){when(repo.findPayrollPeriod(MONTH)).thenReturn(List.of(payroll("DRAFT",7)));when(repo.findEntry(PERIOD,EMPLOYEE)).thenReturn(List.of(entry(new BigDecimal("340000"))));when(repo.entryAlreadyPaid(ENTRY)).thenReturn(true);when(repo.findEmployeeName(EMPLOYEE)).thenReturn("Bùi Lan Hân");var input=new PayrollService.Pay(EMPLOYEE,FUND,new BigDecimal("340000"),"PAID","LUONG-NV09007-202611-03","luong-nv09007-202611-03");var r=service.pay(accountant,"2026-11",new PayrollService.Payments(7,List.of(input)));assertEquals("Lương tháng 2026-11 của Bùi Lan Hân đã được thanh toán. Không thể ghi nhận thanh toán cuối kỳ lần thứ hai.",((Map<?,?>)((List<?>)r.get("outcomes")).get(0)).get("message"));verify(repo,never()).insertSalaryPayment(any(),any(),any(),any(),any(),any(),any(),any(),any());verify(repo,never()).insertPayrollOutflow(any(),any(),any(),anyBoolean(),any(),any(),any(),any(),any());}
}
