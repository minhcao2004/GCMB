package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static java.math.BigDecimal.ZERO;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.CheckoutDtos.*;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.*;
import com.gcmb.backend.booking.repository.BookingRepository.*;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import com.gcmb.backend.inventory.service.FoodOrderService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

class CheckoutReportTest {
    static final UUID USER=id(1), BRANCH=id(10), BOOKING=id(20), BILL=id(30), ALLOCATION=id(40), ROOM=id(50), DEPOSIT=id(60), ACCOUNT=id(70), REQUEST=id(80);
    static final Identity ACTOR=new Identity(USER,"builanhan","RECEPTIONIST","/letan",BRANCH,"Hoa Bằng");
    static final BigDecimal AMOUNT=bd("300000");
    static final String NOTE="Đã kiểm tra ghế ngồi, màn chiếu, điều hòa và vệ sinh phòng; thiết bị hoạt động bình thường. ";
    static final String REASON="Vệ sinh bổ sung do khách làm đổ nước lên ghế và thảm phòng chiếu. ";
    static final String REF="GZ0123456789ABCDEF0123";

    @ParameterizedTest(name="RSM-{0} | lập bill và thanh toán")
    @ValueSource(ints={45,46,49,50,51,52,53,54,55,56,57,58,59,60,61,62,63,64,65,66,67,68,69,70,71,72,73,74,75,76,77,78,79,80,83,84,85,86,87,88})
    void preservesCheckoutAmountsCommandsAndIdempotency(int n) {
        var f=new Fixture();
        if(n==80) {
            var manager=new Identity(USER,"qlcs.hoabang","BRANCH_MANAGER","/",BRANCH,"Hoa Bằng");
            var error=assertThrows(BookingFailure.class,()->f.service.preview(manager,BOOKING));
            assertThat(error.status()).isEqualTo(403);verifyNoInteractions(f.checkout,f.bookings,f.food);return;
        }
        if(n==45||n==46){var q=f.service.preview(ACTOR,BOOKING);assertThat(q.get("amount")).isEqualTo(AMOUNT);assertThat(q.get("payableAmount")).isEqualTo(AMOUNT);verify(f.checkout,never()).insertBill(any(),any(),any(),any(),any(),any(),any(),any(),any(),any(),any());return;}
        if(n<=62){issue(f,n);return;}
        if(n<=72){plan(f,n);return;}
        if(n<=76){webhook(f,n);return;}
        if(n==85){var bill=f.service.bill(ACTOR,BILL);assertThat(bill.get("remaining")).isEqualTo(AMOUNT);assertThat(bill.get("status")).isEqualTo("ISSUED");verify(f.checkout).findBill(BILL,BRANCH);noPayment(f);return;}
        if(n==87){var rows=List.<Map<String,Object>>of(f.saved);when(f.checkout.findRecentBills(BRANCH)).thenReturn(rows);assertThat(f.service.list(ACTOR)).isSameAs(rows);verify(f.checkout).findRecentBills(BRANCH);noPayment(f);return;}
        if(n==86){when(f.checkout.cancelOpenBillRequests(BILL)).thenReturn(1);f.service.changeMethod(ACTOR,BILL);verify(f.checkout).cancelOpenBillRequests(BILL);verify(f.checkout).resetPlannedCash(BILL);verify(f.checkout).insertBookingAudit(eq(USER),eq(BRANCH),eq("CHANGE_BILL_PAYMENT_METHOD"),eq(BOOKING),anyString());noPayment(f);return;}
        if(n==88){when(f.checkout.renewExpiredBillRequest(BILL)).thenReturn(1);f.service.renew(ACTOR,BILL);verify(f.checkout).renewExpiredBillRequest(BILL);verify(f.checkout).insertBookingAudit(eq(USER),eq(BRANCH),eq("RENEW_BILL_QR"),eq(BOOKING),anyString());noPayment(f);return;}
        complete(f,n);
    }

    static void issue(Fixture f,int n) {
        if(n==62){when(f.checkout.findBillIdsByBooking(BOOKING)).thenReturn(List.of(Map.of("id",BILL)));assertThat(f.service.issue(ACTOR,BOOKING,null).get("id")).isEqualTo(BILL);verify(f.checkout,never()).insertBill(any(),any(),any(),any(),any(),any(),any(),any(),any(),any(),any());return;}
        if(n==60){when(f.bookings.depositBalance(BOOKING)).thenReturn(bd("150000"));}
        if(n==59)when(f.checkout.findPendingOrders(BOOKING)).thenReturn(List.of(Map.of("itemCount",2)));
        var quote=f.service.preview(ACTOR,BOOKING);
        String note=n==50?boundary(NOTE,2000):n==51?boundary(NOTE,2001):"Đã kiểm tra phòng, thiết bị và vệ sinh đạt yêu cầu";
        String reason=n==52?"   ":n==53?boundary(REASON,180):n==54?boundary(REASON,181):"Phụ phí vệ sinh";
        String amount=switch(n){case 55->"1";case 56->"0";case 57->"-1";case 58->"1.5";case 61->"70000";default->"10000";};
        List<Surcharge> extras=n>=52&&n<=58||n==61?List.of(new Surcharge(reason,bd(amount))):List.of();
        BigDecimal payable=bd(n==53?"310000":n==60?"150000":n==61?"370000":"300000");
        var input=new Issue(n!=49,note,extras,true,ZERO,n!=59,(Instant)quote.get("checkoutAt"),(String)quote.get("quoteToken"),payable,ZERO);
        Map<Integer,String> errors=Map.of(49,"Vui lòng xác nhận đã kiểm tra phòng trước khi lập bill thanh toán.",51,"Ghi chú kiểm tra phòng chỉ được chứa tối đa 2000 ký tự.",52,"Vui lòng bổ sung lý do phụ phí.",54,"Lý do phụ phí chỉ được chứa tối đa 180 ký tự.",56,"Phụ phí phải lớn hơn 0 đ.",57,"Phụ phí phải lớn hơn 0 đ.",58,"Phụ phí phải là số tiền nguyên đồng, không có phần thập phân.");
        if(errors.containsKey(n)) {
            var rejected=input;var e=assertThrows(BookingFailure.class,()->f.service.issue(ACTOR,BOOKING,rejected));assertThat(e.status()).isEqualTo(400);assertThat(e.getMessage()).isEqualTo(errors.get(n));verify(f.checkout,never()).insertBill(any(),any(),any(),any(),any(),any(),any(),any(),any(),any(),any());verify(f.checkout,never()).insertSurcharge(any(),any(),any());return;
        }
        if(n==59){var rejected=input;var e=assertThrows(BookingFailure.class,()->f.service.issue(ACTOR,BOOKING,rejected));assertThat(e.status()).isEqualTo(409);assertThat(e.getMessage()).contains("Booking còn 2 món chưa phục vụ");input=new Issue(true,note,extras,true,ZERO,true,input.quotedAt(),input.quoteToken(),payable,ZERO);}
        var actual=f.service.issue(ACTOR,BOOKING,input);
        BigDecimal net=n==55?bd("300001"):n==53?bd("310000"):n==61?bd("370000"):AMOUNT;
        assertThat(actual.get("amount")).isEqualTo(net);assertThat(actual.get("remaining")).isEqualTo(payable);
        verify(f.checkout).insertBill(any(),eq(BOOKING),eq(BRANCH),anyString(),eq(net),eq(ZERO),eq(net),eq(payable.subtract(net).add(n==60?bd("150000"):ZERO)),eq(Timestamp.from(input.quotedAt())),eq(note.trim()),eq(USER));
        verify(f.checkout).insertBillLine(any(),eq(id(90)),isNull(),eq("Combo phòng Queen 2 giờ"),eq(BigDecimal.ONE),eq(AMOUNT),eq(AMOUNT));
        if(!extras.isEmpty())verify(f.checkout).insertSurcharge(BOOKING,reason.trim(),bd(amount));
        if(n==60)verify(f.checkout).insertDepositApplication(eq(DEPOSIT),eq(bd("150000")),any(),eq(USER),anyString());
        else verify(f.checkout,never()).insertDepositApplication(any(),any(),any(),any(),any());
        if(n==59)verify(f.food).cancelUnservedForCheckout(ACTOR,BOOKING);
    }
    static void plan(Fixture f,int n) {
        String method=n==63||n==64?"BANK_TRANSFER":n>=69&&n<=71?"MIXED":"CASH";
        BigDecimal cash=n==69?bd("100000"):n==71?AMOUNT:ZERO;
        BigDecimal tender=bd(n==66?"400000":n==67?"299999":n==68?"300000.5":n==69?"100000":"300000");
        if(n==72)f.saved.put("plannedCash",AMOUNT);
        var input=new PaymentPlan(method,cash,tender);
        if(n==67||n==68||n==70||n==71){var e=assertThrows(BookingFailure.class,()->f.service.plan(ACTOR,BILL,input));assertThat(e.status()).isEqualTo(400);assertThat(e.getMessage()).isEqualTo(n==67?"Tiền khách đưa chưa đủ. Cần thu ít nhất 300000 đ.":n==68?"Tiền khách đưa phải là số tiền nguyên đồng, không có phần thập phân.":"Phần thanh toán bằng tiền mặt phải lớn hơn 0 đ và nhỏ hơn 300000 đ. Nếu trả toàn bộ bằng tiền mặt, hãy chọn thanh toán tiền mặt.");verify(f.checkout,never()).updatePlannedCash(any(),any(),any());return;}
        f.service.plan(ACTOR,BILL,input);
        if(n==72){verify(f.checkout,never()).updatePlannedCash(any(),any(),any());noPayment(f);return;}
        BigDecimal expectedCash=method.equals("CASH")?AMOUNT:cash;
        verify(f.checkout).updatePlannedCash(BILL,expectedCash,expectedCash.signum()>0?tender:ZERO);
        if(!method.equals("CASH")) {
            var ref=org.mockito.ArgumentCaptor.forClass(String.class);
            verify(f.checkout).insertBillPaymentRequest(eq(BRANCH),eq(BOOKING),eq(BILL),eq(ACCOUNT),ref.capture(),eq(AMOUNT.subtract(expectedCash)));
            assertThat(ref.getValue()).matches("GZ[A-F0-9]{20}");
        } else verify(f.checkout,never()).insertBillPaymentRequest(any(),any(),any(),any(),any(),any());
        noPayment(f);
    }
    static void webhook(Fixture f,int n) {
        Instant at=Instant.parse(n==75?"2026-12-10T11:31:00Z":"2026-12-10T11:05:00Z");
        var request=new HashMap<String,Object>(Map.of("id",REQUEST,"booking_id",BOOKING,"branch_id",BRANCH,"bill_id",BILL,"purpose","BILL","status","PENDING","account_id",ACCOUNT,"expected_amount",AMOUNT,"created_at",Timestamp.from(Instant.parse("2026-12-10T11:00:00Z")),"expires_at",Timestamp.from(Instant.parse("2026-12-10T11:30:00Z"))));
        when(f.checkout.findPaymentRequestsByReference(REF)).thenReturn(List.of(request));when(f.checkout.lockPaymentRequest(REQUEST)).thenReturn(request);
        when(f.checkout.insertUnmatchedBankTransaction(any(),eq(ACCOUNT),eq("20261210002"),eq("IN"),any(),eq(REF),eq(Timestamp.from(at)),anyString())).thenReturn(1);
        var amount=n==74?bd("299999"):AMOUNT;
        f.service.webhook("Apikey gcmb-junit-local-only",new Webhook(20261210002L,"MB",n==75?"2026-12-10 18:31:00":"2026-12-10 18:05:00","0000123456789",REF,REF,"in",amount,"MB-HB-20261210-002"));
        if(n==74||n==75){verify(f.checkout).markBankTransactionException(any(),eq(n==74?"AMOUNT_MISMATCH":"PAYMENT_EXPIRED"));noPayment(f);}
        else {verify(f.checkout).insertBankTransferPayment(any(),eq(BRANCH),eq(BOOKING),eq(BILL),eq("BILL"),eq(AMOUNT),eq(REQUEST),any(),eq(Timestamp.from(at)),eq("SEPAY-20261210002"));verify(f.checkout).insertBookingAudit(isNull(),eq(BRANCH),eq("CONFIRM_SEPAY_PAYMENT"),eq(BOOKING),anyString());}
        verify(f.checkout,never()).settleBill(any());verify(f.checkout,never()).completeBooking(any(),any());
    }
    static void complete(Fixture f,int n) {
        if(n==77){var e=assertThrows(BookingFailure.class,()->f.service.complete(ACTOR,BILL));assertThat(e.status()).isEqualTo(409);assertThat(e.getMessage()).contains("Bill chưa được thanh toán đủ");noPayment(f);verifyNoInteractions(f.food);return;}
        if(n==79||n==84)f.saved.put("status","SETTLED");else {f.saved.put("plannedCash",AMOUNT);f.saved.put("plannedCashTendered",AMOUNT);}
        var result=f.service.complete(ACTOR,BILL);assertThat(result.get("status")).isEqualTo("SETTLED");
        if(n==79||n==84){noPayment(f);verifyNoInteractions(f.food);verify(f.checkout,never()).settleBill(any());return;}
        verify(f.food).deductComboGiftStock(ACTOR,BOOKING);verify(f.checkout).insertCashPayment(BRANCH,BOOKING,BILL,AMOUNT,AMOUNT,ZERO,USER,"CHECKOUT-CASH-"+BILL+"-FINAL");
        verify(f.checkout).settleBill(BILL);verify(f.checkout).finishAllocation(ALLOCATION,(Timestamp)f.saved.get("checkoutAt"));verify(f.checkout).completeBooking(BOOKING,(Timestamp)f.saved.get("checkoutAt"));verify(f.checkout).releaseRoomAfterCheckout(ROOM,BRANCH,"AVAILABLE",USER);verify(f.bookings).event(BOOKING,USER,"BOOKING_CHECKED_OUT",null,Map.of("billId",BILL.toString()));
    }
    static void noPayment(Fixture f){verify(f.checkout,never()).insertCashPayment(any(),any(),any(),any(),any(),any(),any(),any());verify(f.checkout,never()).insertBankTransferPayment(any(),any(),any(),any(),any(),any(),any(),any(),any(),any());}
    static class Fixture {
        final BookingRepository bookings=mock(BookingRepository.class);final CheckoutRepository checkout=mock(CheckoutRepository.class);final BookingService booking=mock(BookingService.class);final FoodOrderService food=mock(FoodOrderService.class);final FinancialPeriodService period=mock(FinancialPeriodService.class);
        final CheckoutService service=new CheckoutService(checkout,bookings,booking,new SePaySettings("MB","0000123456789","NGUYEN MINH AN","gcmb-junit-local-only"),new ObjectMapper(),food,period);
        final List<Map<String,Object>> lines=new ArrayList<>();final Map<String,Object> saved=new LinkedHashMap<>();
        Fixture(){Instant now=Instant.now();when(bookings.branchScope(USER)).thenReturn(new BranchScope(BRANCH,"Hoa Bằng",ZoneId.of("Asia/Ho_Chi_Minh")));when(bookings.booking(BOOKING,BRANCH)).thenReturn(new BookingRow(BOOKING,BRANCH,null,"BK-HB-1201","Nguyễn Minh An","0901234567",2,"FACEBOOK",now.minusSeconds(3600),now.plusSeconds(3600),now.minusSeconds(3600),null,"IN_HOUSE",null,null,40,USER,null,now.minusSeconds(86400)));
            when(checkout.lockBookingInBranch(BOOKING,BRANCH)).thenReturn(true);when(bookings.lockDeposit(BOOKING)).thenReturn(DEPOSIT);when(bookings.depositBalance(BOOKING)).thenReturn(ZERO);
            when(bookings.currentAllocationForUpdate(BOOKING)).thenReturn(new AllocationRow(ALLOCATION,BOOKING,ROOM,id(51),"Q01","Phòng Queen Hoa Bằng","Queen","AVAILABLE",now.minusSeconds(3600),now.plusSeconds(3600),"OCCUPIED",null,now.minusSeconds(86400)));
            lines.add(line("Combo phòng Queen 2 giờ",AMOUNT,id(90)));when(checkout.findChargeAndServedOrderLines(BOOKING)).thenReturn(lines);
            saved.put("id",BILL);saved.put("bookingId",BOOKING);saved.put("customer","Nguyễn Minh An");saved.put("status","ISSUED");saved.put("amount",AMOUNT);saved.put("paid",ZERO);saved.put("plannedCash",ZERO);saved.put("plannedCashTendered",ZERO);saved.put("depositApplied",ZERO);saved.put("depositRefundAmount",ZERO);saved.put("roundingAdjustment",ZERO);saved.put("checkoutAt",Timestamp.from(now));
            when(checkout.findBill(any(),eq(BRANCH))).thenAnswer(i->List.of(new LinkedHashMap<>(saved)));
            when(checkout.ensureSePayAccount(anyString(),eq("MB"),eq("0000123456789"),eq("NGUYEN MINH AN"))).thenReturn(ACCOUNT);
            doAnswer(i->{lines.add(line(i.getArgument(1),i.getArgument(2),id(91)));return null;}).when(checkout).insertSurcharge(eq(BOOKING),anyString(),any());
            doAnswer(i->{saved.put("id",i.getArgument(0));saved.put("amount",i.getArgument(6));saved.put("roundingAdjustment",i.getArgument(7));saved.put("checkoutAt",i.getArgument(8));return null;}).when(checkout).insertBill(any(),any(),any(),any(),any(),any(),any(),any(),any(),any(),any());
            doAnswer(i->{saved.put("depositApplied",i.getArgument(1));return null;}).when(checkout).insertDepositApplication(any(),any(),any(),any(),any());
            doAnswer(i->{saved.put("status","SETTLED");return null;}).when(checkout).settleBill(any());
        }
    }
    static Map<String,Object> line(String description,BigDecimal amount,UUID charge){return Map.of("description",description,"category","ROOM","quantity",BigDecimal.ONE,"unitPrice",amount,"amount",amount,"chargeId",charge);}
    static UUID id(int n){return UUID.fromString(String.format("45700000-0000-4000-8000-%012d",n));}
    static BigDecimal bd(String v){return new BigDecimal(v);}
    static String boundary(String base,int length){return base.repeat(length/base.length()+1).substring(0,length);}
}
