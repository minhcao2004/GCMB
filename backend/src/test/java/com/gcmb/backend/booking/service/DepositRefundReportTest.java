/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Hoàn cọc theo phạm vi, dữ liệu người nhận và trạng thái yêu cầu.
 */
package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.DepositDtos;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.BookingRow;
import com.gcmb.backend.booking.repository.BookingRepository.BranchScope;
import com.gcmb.backend.booking.repository.DepositRepository;
import com.gcmb.backend.booking.repository.DepositRepository.RefundRequestRow;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class DepositRefundReportTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID BOOKING = UUID.fromString("74efaa8e-5131-3c90-8717-99efe14fb27b");
    private static final UUID DEPOSIT = UUID.fromString("00000000-0000-4000-8000-000000000010");
    private static final UUID REQUEST = UUID.fromString("00000000-0000-4000-8000-000000000011");
    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000012");
    private static final BigDecimal AMOUNT = new BigDecimal("30000");

    static Stream<Arguments> refundScenarios() {
        return Stream.of(
            Arguments.of("DPM-023", 23, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 200, null),
            Arguments.of("DPM-024", 24, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 400, "Vui lòng bổ sung booking cần yêu cầu hoàn cọc."),
            Arguments.of("DPM-025", 25, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 403, "Bạn không có quyền gửi yêu cầu hoàn cọc đối với booking."),
            Arguments.of("DPM-026", 26, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 409, "Chỉ booking đã hủy mới được gửi yêu cầu hoàn cọc"),
            Arguments.of("DPM-027", 27, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 409, "Booking không còn số dư cọc đủ điều kiện hoàn"),
            Arguments.of("DPM-028", 28, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 409, "Booking không còn số dư cọc đủ điều kiện hoàn"),
            Arguments.of("DPM-029", 29, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 409, "Thao tác này đã được ghi nhận. Không tạo thêm bản ghi; vui lòng kiểm tra kết quả hiện có."),
            Arguments.of("DPM-030", 30, "   ", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 400, "Vui lòng bổ sung tên chủ tài khoản."),
            Arguments.of("DPM-031", 31, "NGUYEN MINH AN", "   ", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 400, "Vui lòng bổ sung ngân hàng."),
            Arguments.of("DPM-032", 32, "NGUYEN MINH AN", "Vietcombank", "   ", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 400, "Vui lòng bổ sung số tài khoản."),
            Arguments.of("DPM-033", 33, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "   ", "HOAN-HB-20261210-001", 400, "Vui lòng bổ sung lý do hoàn cọc."),
            Arguments.of("DPM-034", 34, "CONG TY TNHH DICH VU SU KIEN NGUYEN MINH AN HOA BANG CONG TY TNHH DICH VU SU KIEN NGUYEN MINH AN HOA BANG CONG TY TNHH DICH VU SU KIEN NGUYEN MINH AN HOA BANG CONG TY TNHH DICH VU SU KIEN NGUYEN MINHA", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 200, null),
            Arguments.of("DPM-035", 35, "CONG TY TNHH DICH VU SU KIEN NGUYEN MINH AN HOA BANG CONG TY TNHH DICH VU SU KIEN NGUYEN MINH AN HOA BANG CONG TY TNHH DICH VU SU KIEN NGUYEN MINH AN HOA BANG CONG TY TNHH DICH VU SU KIEN NGUYEN MINH A", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 400, "Tên chủ tài khoản chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("DPM-036", 36, "NGUYEN MINH AN", "NGAN HANG THUONG MAI CO PHAN NGOAI THUONG VIET NAM CHI NHANH HA NOI NGAN HANG THUONG MAI CO PHAN NGOAI THUONG VIET NAM CHI NHANH HA NOI NGAN HANG THUONG MAI CO PHAN NGOAI THUONG VIET NAM CHI NHANH HAA", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 200, null),
            Arguments.of("DPM-037", 37, "NGUYEN MINH AN", "NGAN HANG THUONG MAI CO PHAN NGOAI THUONG VIET NAM CHI NHANH HA NOI NGAN HANG THUONG MAI CO PHAN NGOAI THUONG VIET NAM CHI NHANH HA NOI NGAN HANG THUONG MAI CO PHAN NGOAI THUONG VIET NAM CHI NHANH HA A", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 400, "Ngân hàng chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("DPM-039", 39, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", null, 400, "Vui lòng tải lên minh chứng chuyển tiền hoặc nhập mã giao dịch trước khi xác nhận đã hoàn cọc."),
            Arguments.of("DPM-041", 41, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-COC-HOA-BANG-NGUYEN-MINH-AN-20261210-HOAN-COC-HOA-BANG-NGUYEN-MINH-AN-20261210-HOAN-COC-HOA-BANG-NGUYEN-MINH-AN-20261210-HOAN-COC-HOA-BANG-NGUYEN-MINH-AN-20261210-HOAN-COC-HOA-BANG-NGUYEN-MINH-ANA", 400, "Mã giao dịch hoàn chỉ được chứa tối đa 200 ký tự."),
            Arguments.of("DPM-042", 42, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 400, "Yêu cầu hoàn cọc không hợp lệ"),
            Arguments.of("DPM-043", 43, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 404, "Không tìm thấy yêu cầu hoàn cọc"),
            Arguments.of("DPM-044", 44, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 409, "Thao tác này đã được ghi nhận. Không tạo thêm bản ghi; vui lòng kiểm tra kết quả hiện có."),
            Arguments.of("DPM-045", 45, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 409, "Chỉ booking đã hủy mới được hoàn tiền cọc"),
            Arguments.of("DPM-046", 46, "NGUYEN MINH AN", "Vietcombank", "0000123456789", "Khách hủy trước giờ nhận phòng, đủ điều kiện hoàn", "HOAN-HB-20261210-001", 409, "Số tiền yêu cầu vượt quá số dư cọc còn được hoàn")
        );
    }

    @ParameterizedTest(name = "{0} | dữ liệu và trạng thái hoàn cọc")
    @MethodSource("refundScenarios")
    void executesRefundScenario(String caseId, int number, String beneficiary, String bank, String account,
            String reason, String reference, int expectedStatus, String expectedMessage) {
        var bookings = mock(BookingRepository.class);
        var deposits = mock(DepositRepository.class);
        var period = mock(FinancialPeriodService.class);
        var storage = mock(RefundEvidenceStorageService.class);
        var service = new DepositManagementService(bookings, deposits, storage, period);
        boolean requestOperation = number <= 37;
        var actor = new Identity(USER, requestOperation ? "builanhan" : "ketoan",
                requestOperation ? "RECEPTIONIST" : "ACCOUNTANT", "/", requestOperation ? BRANCH : null, "Hoa Bằng");
        if (requestOperation && number != 24) {
            when(bookings.branchScope(USER)).thenReturn(new BranchScope(BRANCH, "Hoa Bằng", ZoneId.of("Asia/Ho_Chi_Minh")));
            if (number == 25) when(bookings.bookingExists(BOOKING)).thenReturn(true);
            else {
                when(bookings.lockBookingId(BOOKING, BRANCH)).thenReturn(BOOKING);
                when(bookings.booking(BOOKING, BRANCH)).thenReturn(booking(number == 26 ? "CONFIRMED" : "CANCELLED"));
                if (number != 26) {
                    when(bookings.lockDeposit(BOOKING)).thenReturn(number == 27 ? null : DEPOSIT);
                    when(bookings.depositBalance(BOOKING)).thenReturn(number == 28 ? BigDecimal.ZERO : AMOUNT);
                    if (number != 27 && number != 28) {
                        when(deposits.item(BRANCH, BOOKING)).thenReturn(deposit(number == 29 ? AMOUNT : BigDecimal.ZERO));
                    }
                }
            }
        }
        if (expectedStatus == 200) {
            when(bookings.createDepositRefundRequest(BRANCH, BOOKING, DEPOSIT, AMOUNT,
                    reason, beneficiary, bank, account, USER, null)).thenReturn(REQUEST);
        }
        if (Set.of(44,45,46).contains(number)) {
            var row = new RefundRequestRow(REQUEST, BRANCH, BOOKING, DEPOSIT, AMOUNT,
                    "Khách hủy đủ điều kiện", number == 44 ? "PAID" : "REQUESTED", null);
            when(deposits.refundRequestForAccounting(REQUEST, false)).thenReturn(row);
            if (number != 44) {
                when(bookings.lockBookingIdForRefund(BOOKING, BRANCH)).thenReturn(BOOKING);
                when(bookings.booking(BOOKING, BRANCH)).thenReturn(booking(number == 45 ? "CONFIRMED" : "CANCELLED"));
                if (number == 46) {
                    when(bookings.lockDeposit(BOOKING)).thenReturn(DEPOSIT);
                    when(deposits.refundRequestForAccounting(REQUEST, true)).thenReturn(row);
                    when(bookings.depositBalance(BOOKING)).thenReturn(new BigDecimal("29999"));
                }
            }
        }
        var input = new DepositDtos.CreateRefundRequest(number == 24 ? null : BOOKING, beneficiary, bank, account, reason);

        if (expectedStatus == 200) {
            var result = service.createRefundRequest(actor, input);
            assertThat(result).isEqualTo(new DepositDtos.RefundRequestResult(REQUEST, BOOKING, AMOUNT, "REQUESTED"));
            verify(bookings).createDepositRefundRequest(BRANCH, BOOKING, DEPOSIT, AMOUNT,
                    reason, beneficiary, bank, account, USER, null);
            verify(bookings).event(BOOKING, USER, "BOOKING_DEPOSIT_REFUND_REQUESTED", reason,
                    Map.of("refundRequestId", REQUEST.toString(), "depositAmount", AMOUNT));
            assertThat(beneficiary.length()).isEqualTo(number == 34 ? 200 : "NGUYEN MINH AN".length());
            if (number == 36) assertThat(bank).hasSize(200);
            verifyNoInteractions(storage);
            return;
        }

        BookingFailure failure = assertThrows(BookingFailure.class, () -> {
            if (requestOperation) service.createRefundRequest(actor, input);
            else service.completeRefund(actor, number == 42 ? null : REQUEST, reference, null, null);
        });
        assertThat(failure.status()).isEqualTo(expectedStatus);
        assertThat(failure.getMessage()).isEqualTo(expectedMessage);
        Set<String> writes = Set.of("createDepositRefundRequest", "event", "receiveDeposit", "insertFinancialEntry");
        assertThat(mockingDetails(bookings).getInvocations()).noneMatch(call -> writes.contains(call.getMethod().getName()));
        assertThat(mockingDetails(deposits).getInvocations())
                .noneMatch(call -> Set.of("completeRefundRequest", "insertAttachment").contains(call.getMethod().getName()));
        verifyNoInteractions(storage);
    }

    private static BookingRow booking(String status) {
        Instant start = Instant.parse("2026-12-10T11:00:00Z");
        return new BookingRow(BOOKING, BRANCH, null, "BK-HB-1201", "Nguyễn Minh An", "0901234567", 2,
                "FACEBOOK", start, start.plusSeconds(7200), null, null, status, null, null, 40,
                USER, null, start.minusSeconds(86400));
    }

    private static DepositDtos.DepositItem deposit(BigDecimal pending) {
        Instant at = Instant.parse("2026-12-01T01:00:00Z");
        return new DepositDtos.DepositItem(BOOKING, "BK-HB-1201", "Nguyễn Minh An", "0901234567", null, null,
                at, AMOUNT, AMOUNT, AMOUNT, pending, BigDecimal.ZERO, BigDecimal.ZERO, "CASH",
                "HELD", pending.signum() > 0 ? "REQUESTED" : null, at, true);
    }
}

