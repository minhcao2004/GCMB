package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.booking.dto.DepositDtos.*;
import com.gcmb.backend.booking.dto.CheckoutDtos.Webhook;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.*;
import com.gcmb.backend.booking.repository.BookingRepository.*;
import com.gcmb.backend.booking.repository.DepositRepository.RefundRequestRow;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import com.gcmb.backend.inventory.service.FoodOrderService;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.*;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

class DepositCollectionReportTest {
    static final UUID BRANCH=id(10), BOOKING=id(20), USER=id(1), ACCOUNT=id(30), REQUEST=id(40), DEPOSIT=id(50);
    static final BigDecimal AMOUNT=bd("30000");
    static final ZoneId ZONE=ZoneId.of("Asia/Ho_Chi_Minh");
    static final Instant AT=Instant.parse("2026-12-10T11:05:00Z");
    static final String REFERENCE="GZ0123456789ABCDEF0123", MANUAL="HOA-BANG-COC-20261210-001";
    static final Identity ACTOR=new Identity(USER,"builanhan","RECEPTIONIST","/letan",BRANCH,"Hoa Bằng");

    @org.junit.jupiter.api.Test
    void rejectsDuplicateTransferContentBeforeRecordingPayment() {
        var bookings = mock(BookingRepository.class);
        var checkout = mock(CheckoutRepository.class);
        var service = checkoutService(checkout, bookings, mock(FinancialPeriodService.class));
        when(bookings.branchScope(USER)).thenReturn(new BranchScope(BRANCH, "Hoa Bằng", ZONE));
        when(checkout.lockBookingInBranch(BOOKING, BRANCH)).thenReturn(true);
        when(bookings.booking(BOOKING, BRANCH)).thenReturn(booking("CONFIRMED"));
        when(bookings.depositReceivedAmount(BOOKING)).thenReturn(BigDecimal.ZERO);
        when(bookings.activeChargeTotal(BOOKING)).thenReturn(bd("100000"));
        when(bookings.manualDepositReferenceExistsForUpdate("NGUYENTUANTHANH261220583")).thenReturn(true);

        var failure = assertThrows(BookingFailure.class, () ->
            service.confirmDeposit(ACTOR, BOOKING, "NGUYENTUANTHANH261220583", AMOUNT));
        assertThat(failure.status()).isEqualTo(409);
        verify(bookings, never()).receiveDeposit(any(), any(), any(), any(), any(), any());
        verify(checkout, never()).insertFinancialEntry(any(), any(), any(), any());
    }

    @ParameterizedTest(name="DPM-{0} | xác nhận thu cọc")
    @ValueSource(ints={3,4,5,6,7,8,9,10,11,12,13})
    void confirmsDepositWithScopeAndAmountGuards(int n) {
        var bookings=mock(BookingRepository.class); var checkout=mock(CheckoutRepository.class);
        var period=mock(FinancialPeriodService.class);
        var service=checkoutService(checkout,bookings,period);
        UUID actorBranch=n==13?id(11):BRANCH;
        var actor=n==12?new Identity(USER,"ketoan","ACCOUNTANT","/",null,null):n==13?new Identity(USER,"dangmanhtai","RECEPTIONIST","/letan",actorBranch,"Âu Cơ"):ACTOR;
        if(n!=12) when(bookings.branchScope(USER)).thenReturn(new BranchScope(actorBranch,n==13?"Âu Cơ":"Hoa Bằng",ZONE));
        if(n==13) when(bookings.bookingExists(BOOKING)).thenReturn(true);
        else if(n!=12) when(checkout.lockBookingInBranch(BOOKING,BRANCH)).thenReturn(true);
        if(n==11) doThrow(new AuthFailure(409,"branchId","Cơ sở đang tạm ngừng hoạt động.")).when(bookings).requireActiveBranch(BRANCH);
        if(n<=10) {
            when(bookings.booking(BOOKING,BRANCH)).thenReturn(booking(n==5?"IN_HOUSE":"CONFIRMED"));
            when(bookings.depositReceivedAmount(BOOKING)).thenReturn(n==4?AMOUNT:BigDecimal.ZERO);
            if(n==3||n==4||n>=8) when(bookings.activeChargeTotal(BOOKING)).thenReturn(n==10?BigDecimal.ZERO:bd("100000"));
        }
        if(n==3) {
            when(bookings.depositReceivedAmount(BOOKING)).thenReturn(BigDecimal.ZERO,AMOUNT,AMOUNT,AMOUNT);
            when(checkout.ensureAndLockFinancialPeriod(any())).thenReturn(Map.of("status","OPEN","id",id(70)));
            when(checkout.ensureExternalDepositAccount(anyString(),eq(BRANCH))).thenReturn(ACCOUNT);
            when(checkout.findLatestDepositPaymentId(BOOKING)).thenReturn(id(71));
        }
        String reference=n==6?null:n==7?"   ":MANUAL;
        BigDecimal reviewed=n==8?null:n==9?bd("29999"):n==10?BigDecimal.ZERO:AMOUNT;
        if(n==3||n==4) {
            var result=service.confirmDeposit(actor,BOOKING,reference,reviewed);
            assertThat(result.get("status")).isEqualTo("SETTLED");
            if(n==3) {
                service.confirmDeposit(actor,BOOKING,reference,reviewed);
                verify(bookings).receiveDeposit(BRANCH,BOOKING,USER,AMOUNT,"MANUAL_TRANSFER",MANUAL);
                verify(checkout).insertFinancialEntry(any(),eq(ACCOUNT),eq(BRANCH),eq(AMOUNT));
                verify(checkout).ensureExternalDepositAccount("EXTERNAL-DEPOSIT-"+BRANCH,BRANCH);
            } else {
                verify(bookings,never()).receiveDeposit(any(),any(),any(),any(),any(),any());
                verify(checkout,never()).insertFinancialEntry(any(),any(),any(),any());
            }
        } else {
            RuntimeException failure=assertThrows(RuntimeException.class,()->service.confirmDeposit(actor,BOOKING,reference,reviewed));
            int status=n==11?((AuthFailure)failure).status():((BookingFailure)failure).status();
            assertThat(status).isEqualTo(n==6||n==7?400:n==12||n==13?403:409);
            if(n==6||n==7) assertThat(failure.getMessage()).isEqualTo("Nội dung chuyển khoản không được để trống và tối đa 120 ký tự.");
            if(n==8||n==9||n==10) assertThat(failure.getMessage()).isEqualTo("Số tiền cọc đã thay đổi. Vui lòng tải lại trước khi xác nhận.");
            verify(bookings,never()).receiveDeposit(any(),any(),any(),any(),any(),any());
            verify(checkout,never()).insertFinancialEntry(any(),any(),any(),any());
        }
    }

    @ParameterizedTest(name="DPM-{0} | thông báo ngân hàng")
    @ValueSource(ints={14,15,16,17,18,20,21})
    void reconcilesDepositWebhookWithoutDuplicateReceipt(int n) {
        var bookings=mock(BookingRepository.class);var checkout=mock(CheckoutRepository.class);
        var period=mock(FinancialPeriodService.class);var service=checkoutService(checkout,bookings,period);
        BigDecimal amount=n==15?BigDecimal.ZERO:n==18?bd("29999"):AMOUNT;
        String reference=n==17?"GZFFFFFFFFFFFFFFFFFFFF":REFERENCE;
        var payload=new Webhook(20261210001L,n==16?"Vietcombank":"MB","2026-12-10 18:05:00","0000123456789",reference,reference,"in",amount,"MB-HB-20261210-001");
        if(n==15||n==16) {
            var failure=assertThrows(BookingFailure.class,()->service.webhook("Apikey gcmb-junit-local-only",payload));
            assertThat(failure.status()).isEqualTo(400);
            assertThat(failure.getMessage()).isEqualTo(n==15?"Số tiền giao dịch phải lớn hơn 0 đ.":"Giao dịch không thuộc tài khoản ngân hàng đã cấu hình.");
            verifyNoInteractions(checkout,bookings,period);return;
        }
        when(checkout.ensureSePayAccount(anyString(),eq("MB"),eq("0000123456789"),eq("NGUYEN MINH AN"))).thenReturn(ACCOUNT);
        var request=new HashMap<String,Object>();
        request.put("id",REQUEST);request.put("booking_id",BOOKING);request.put("branch_id",BRANCH);request.put("purpose","DEPOSIT");
        request.put("status",n==20?"SETTLED":"PENDING");request.put("account_id",ACCOUNT);request.put("expected_amount",AMOUNT);
        request.put("created_at",Timestamp.from(AT.minusSeconds(300)));request.put("expires_at",Timestamp.from(AT.plusSeconds(1500)));
        when(checkout.findPaymentRequestsByReference(reference)).thenReturn(n==17?List.of():List.of(request));
        if(n!=17) when(checkout.lockBookingInBranch(BOOKING,BRANCH)).thenReturn(true);
        when(checkout.bankTransactionExists(ACCOUNT,"20261210001")).thenReturn(n==21);
        if(n!=21) {
            when(checkout.insertUnmatchedBankTransaction(any(),eq(ACCOUNT),eq("20261210001"),eq("IN"),eq(amount),eq(reference),eq(Timestamp.from(AT)),anyString())).thenReturn(1);
            if(n!=17)when(checkout.lockPaymentRequest(REQUEST)).thenReturn(request);
        }
        service.webhook("Apikey gcmb-junit-local-only",payload);
        if(n==14) {
            verify(checkout).markBankTransactionException(any(),eq("DEPOSIT_MANUAL_CONFIRMATION_REQUIRED"));
            verify(checkout,never()).insertBankTransferPayment(any(),any(),any(),any(),any(),any(),any(),any(),any(),any());
            verify(bookings,never()).createDepositAccount(any());
        } else {
            verify(checkout,never()).insertBankTransferPayment(any(),any(),any(),any(),any(),any(),any(),any(),any(),any());
            verify(bookings,never()).createDepositAccount(any());
            if(n==21) verify(checkout,never()).insertUnmatchedBankTransaction(any(),any(),any(),any(),any(),any(),any(),any());
            else verify(checkout).markBankTransactionException(any(),eq(n==17?"REFERENCE_NOT_FOUND":n==18?"AMOUNT_MISMATCH":n==20?"REQUEST_NOT_PENDING":"DEPOSIT_MANUAL_CONFIRMATION_REQUIRED"));
        }
    }

    @ParameterizedTest(name="DPM-{0} | xem và hoàn cọc")
    @ValueSource(ints={22,38,40,47,48,49})
    void readsDepositScopeAndCompletesRefund(int n) {
        var bookings=mock(BookingRepository.class);var deposits=mock(DepositRepository.class);
        var storage=mock(RefundEvidenceStorageService.class);var period=mock(FinancialPeriodService.class);
        var service=new DepositManagementService(bookings,deposits,storage,period);
        var accountant=new Identity(USER,"ketoan","ACCOUNTANT","/",null,null);
        if(n==38||n==40) {
            String reference=n==40?("HOAN-COC-HOA-BANG-NGUYEN-MINH-AN-20261210-".repeat(6)).substring(0,200):"HOAN-HB-20261210-001";
            var row=new RefundRequestRow(REQUEST,BRANCH,BOOKING,DEPOSIT,AMOUNT,"Khách hủy đủ điều kiện","REQUESTED",null);
            when(deposits.refundRequestForAccounting(REQUEST,false)).thenReturn(row);
            when(deposits.refundRequestForAccounting(REQUEST,true)).thenReturn(row);
            when(bookings.lockBookingIdForRefund(BOOKING,BRANCH)).thenReturn(BOOKING);
            when(bookings.booking(BOOKING,BRANCH)).thenReturn(booking("CANCELLED"));
            when(bookings.lockDeposit(BOOKING)).thenReturn(DEPOSIT);when(bookings.depositBalance(BOOKING)).thenReturn(AMOUNT);
            when(deposits.completeRefundRequest(BRANCH,row,USER,reference,null,null)).thenReturn(true);
            assertThat(service.completeRefund(accountant,REQUEST,reference,null,null)).isEqualTo(new RefundCompletionResult(REQUEST,BOOKING,AMOUNT,"PAID"));
            verify(deposits).completeRefundRequest(BRANCH,row,USER,reference,null,null);
            verifyNoInteractions(storage);return;
        }
        if(n==22) {
            List<RefundRequestItem> rows=List.of(
                new RefundRequestItem(REQUEST,BOOKING,"BK-HB-1201",BRANCH,"Hoa Bằng","Nguyễn Minh An","0901234567",AMOUNT,"Khách hủy","NGUYEN MINH AN","Vietcombank","0000123456789","REQUESTED",AT,null,null,false,null),
                new RefundRequestItem(id(41),id(21),"BK-NLB-1202",id(12),"Nguyễn Lương Bằng","Trần Thu Hà","0912345678",bd("60000"),"Khách hủy trước giờ nhận phòng","TRAN THU HA","MB","0000987654321","REQUESTED",AT.plusSeconds(60),null,null,false,null));
            when(deposits.refundRequestsForAccounting()).thenReturn(rows);
            assertThat(service.refundRequests(accountant)).isEqualTo(new RefundRequestQueue("Tất cả cơ sở",rows));
            assertThat(rows).extracting(RefundRequestItem::branchId).containsExactly(BRANCH,id(12));
            verify(deposits).refundRequestsForAccounting();verifyNoMoreInteractions(deposits);verifyNoInteractions(bookings,period,storage);return;
        }
        when(bookings.branchScope(USER)).thenReturn(new BranchScope(BRANCH,"Hoa Bằng",ZONE));
        if(n==47) {
            var item=deposit();var history=List.of(new DepositEvent(AT,"RECEIVE","Nhận cọc","CASH 30000"));
            when(deposits.item(BRANCH,BOOKING)).thenReturn(item);when(deposits.history(BRANCH,BOOKING)).thenReturn(history);
            when(deposits.refundEvidenceForBooking(BRANCH,BOOKING)).thenReturn(List.of());
            assertThat(service.detail(ACTOR,BOOKING)).isEqualTo(new DepositDetail(item,history,List.of()));
            verify(deposits).item(BRANCH,BOOKING);verify(deposits).history(BRANCH,BOOKING);verify(deposits).refundEvidenceForBooking(BRANCH,BOOKING);
        } else if(n==48) {
            var rows=List.of(new RefundableBooking(BOOKING,"BK-HB-1201","Nguyễn Minh An","0901234567",AT,AMOUNT));
            when(deposits.eligibleRefundBookings(BRANCH)).thenReturn(rows);
            assertThat(service.eligibleRefundBookings(ACTOR)).isSameAs(rows);verify(deposits).eligibleRefundBookings(BRANCH);
        } else {
            var date=LocalDate.of(2026,12,10);var summary=new DepositSummary(AMOUNT,1,BigDecimal.ZERO,0,BigDecimal.ZERO,0,BigDecimal.ZERO,0);
            when(deposits.count(BRANCH,date,date,ZONE,"HELD","CASH","Nguyễn Minh An")).thenReturn(1L);
            when(deposits.summary(BRANCH,date,date,ZONE)).thenReturn(summary);
            when(deposits.list(BRANCH,date,date,ZONE,"HELD","CASH","Nguyễn Minh An",0,10)).thenReturn(List.of(deposit()));
            assertThat(service.list(ACTOR,date,date,"HELD","CASH","Nguyễn Minh An",0,10)).isEqualTo(new DepositPage("Hoa Bằng",summary,List.of(deposit()),0,10,1,1));
            verify(deposits).count(BRANCH,date,date,ZONE,"HELD","CASH","Nguyễn Minh An");verify(deposits).summary(BRANCH,date,date,ZONE);verify(deposits).list(BRANCH,date,date,ZONE,"HELD","CASH","Nguyễn Minh An",0,10);
        }
        verifyNoMoreInteractions(deposits);verifyNoInteractions(storage,period);
    }
    static CheckoutService checkoutService(CheckoutRepository checkout,BookingRepository bookings,FinancialPeriodService period) {
        return new CheckoutService(checkout,bookings,mock(BookingService.class),new SePaySettings("MB","0000123456789","NGUYEN MINH AN","gcmb-junit-local-only"),new ObjectMapper(),mock(FoodOrderService.class),period);
    }
    static BookingRow booking(String status) { return new BookingRow(BOOKING,BRANCH,null,"BK-HB-1201","Nguyễn Minh An","0901234567",2,"FACEBOOK",AT,AT.plusSeconds(7200),null,null,status,null,null,40,USER,null,AT.minusSeconds(86400)); }
    static DepositItem deposit() { return new DepositItem(BOOKING,"BK-HB-1201","Nguyễn Minh An","0901234567",null,null,AT,AMOUNT,AMOUNT,AMOUNT,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,"CASH","HELD",null,AT,true); }
    static UUID id(int n) { return UUID.fromString(String.format("45600000-0000-4000-8000-%012d",n)); }
    static BigDecimal bd(String v) { return new BigDecimal(v); }
}
