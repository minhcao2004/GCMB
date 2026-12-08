/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Nhận phòng và giữ thời lượng đã đặt theo Report 5.1.
 */
package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.*;
import com.gcmb.backend.inventory.service.FoodOrderService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CheckInReportTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ROOM_TYPE = UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
    private static final UUID ROOM = UUID.fromString("cec0740f-5b44-4d13-9c7b-2de627b23b5f");
    private static final UUID BOOKING = UUID.fromString("74efaa8e-5131-3c90-8717-99efe14fb27b");
    private static final UUID ALLOCATION = UUID.fromString("00000000-0000-4000-8000-000000000020");
    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000021");
    private static final UUID OTHER = UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");

    static Stream<Arguments> checkIns() {
        return java.util.stream.IntStream.rangeClosed(1, 10)
                .mapToObj(number -> Arguments.of(String.format("RSM-%03d", number), number));
    }

    @ParameterizedTest(name = "{0} | xác nhận nhận phòng")
    @MethodSource("checkIns")
    void checksInWithExpectedStateAndDuration(String caseId, int number) {
        var repository = mock(BookingRepository.class);
        var food = mock(FoodOrderService.class);
        var service = new BookingService(repository, new BookingPricingService(repository), new ObjectMapper(), food, null);
        var actor = new Identity(USER, number == 10 ? "dangmanhtai" : "builanhan", "RECEPTIONIST", "/",
                number == 10 ? OTHER : BRANCH, "Hoa Bằng");
        UUID scope = number == 10 ? OTHER : BRANCH;
        when(repository.branchScope(USER)).thenReturn(new BranchScope(scope, "Hoa Bằng", ZoneId.of("Asia/Ho_Chi_Minh")));
        Instant beforeCall = Instant.now();
        Instant plannedStart = beforeCall.plusSeconds(number == 3 ? -3600 : number == 7 ? -10800 : 3600);
        Instant plannedEnd = plannedStart.plusSeconds(7200);
        String state = number == 5 ? "CANCELLED" : number == 9 ? "IN_HOUSE" : "CONFIRMED";
        String operating = number == 6 ? "UNDER_MAINTENANCE" : "AVAILABLE";
        var originalBooking = booking(state, plannedStart, plannedEnd, number == 9 ? plannedStart : null);
        var initialAllocation = new AllocationRow(ALLOCATION, BOOKING, ROOM, ROOM_TYPE, "Q01",
                "Phòng Queen Hoa Bằng", "Hạng Queen", operating, plannedStart, plannedEnd,
                number == 9 ? "OCCUPIED" : "RESERVED", null, beforeCall.minusSeconds(86400));
        if (number == 10) {
            when(repository.bookingExists(BOOKING)).thenReturn(true);
        } else {
            when(repository.lockBookingId(BOOKING, BRANCH)).thenReturn(BOOKING);
            when(repository.booking(BOOKING, BRANCH)).thenReturn(originalBooking);
        }
        if (number != 5 && number != 7 && number != 9 && number != 10) {
            when(repository.currentAllocationForUpdate(BOOKING)).thenReturn(initialAllocation);
        }
        if (number == 8) {
            when(repository.hasRoomOverlap(eq(ROOM), any(Instant.class), any(Instant.class), eq(BOOKING))).thenReturn(true);
        }
        boolean success = number <= 4 || number == 9;
        if (success) {
            BigDecimal deposit = number == 4 ? new BigDecimal("57600") : BigDecimal.ZERO;
            when(repository.depositBalance(BOOKING)).thenReturn(deposit);
            when(repository.depositReceivedAmount(BOOKING)).thenReturn(deposit);
            when(repository.charges(BOOKING)).thenReturn(List.of());
            when(repository.activeChargeTotal(BOOKING)).thenReturn(new BigDecimal("192000"));
            if (number == 9) when(repository.allocations(BOOKING)).thenReturn(List.of(initialAllocation));
            else {
                when(repository.comboGiftRequirements(BOOKING, BRANCH)).thenReturn(new BookingRepository.ComboGiftRequirements(0,0));
                when(repository.checkInBooking(eq(BOOKING), any(Instant.class), any(Instant.class))).thenAnswer(call -> {
                    Instant checkIn = call.getArgument(1);
                    Instant end = call.getArgument(2);
                    when(repository.booking(BOOKING, BRANCH)).thenReturn(booking("IN_HOUSE", plannedStart, end, checkIn));
                    return 1;
                });
                when(repository.shiftAndOccupyAllocation(eq(ALLOCATION), any(Instant.class), any(Instant.class), any(Instant.class)))
                        .thenAnswer(call -> {
                            Instant begin = call.getArgument(2);
                            Instant end = call.getArgument(3);
                            when(repository.allocations(BOOKING)).thenReturn(List.of(new AllocationRow(ALLOCATION,
                                    BOOKING, ROOM, ROOM_TYPE, "Q01", "Phòng Queen Hoa Bằng", "Hạng Queen", "AVAILABLE",
                                    begin, end, "OCCUPIED", null, beforeCall)));
                            return 1;
                        });
            }
            var result = service.checkIn(actor, BOOKING, new BookingDtos.CheckInRequest(ROOM, List.of(), List.of()));
            assertThat(result.booking().status()).isEqualTo("IN_HOUSE");
            assertThat(result.allocations()).singleElement().satisfies(allocation -> assertThat(allocation.state()).isEqualTo("OCCUPIED"));
            assertThat(result.deposit().balance()).isEqualByComparingTo(deposit);
            if (number == 9) {
                Set<String> mutations = Set.of("checkInBooking", "shiftAndOccupyAllocation", "occupyAllocation", "event", "insertAllocation");
                assertThat(mockingDetails(repository).getInvocations()).noneMatch(call -> mutations.contains(call.getMethod().getName()));
                verifyNoInteractions(food);
            } else {
                var actualStart = ArgumentCaptor.forClass(Instant.class);
                var actualEnd = ArgumentCaptor.forClass(Instant.class);
                verify(repository).checkInBooking(eq(BOOKING), actualStart.capture(), actualEnd.capture());
                assertThat(actualStart.getValue()).isBetween(beforeCall, Instant.now());
                assertThat(java.time.Duration.between(actualStart.getValue(), actualEnd.getValue()).getSeconds()).isEqualTo(7200);
                verify(repository).shiftAndOccupyAllocation(ALLOCATION, actualStart.getValue(), actualStart.getValue(), actualEnd.getValue());
                verify(repository).event(eq(BOOKING), eq(USER), eq("BOOKING_CHECKED_IN"), isNull(), anyMap());
            }
            Set<String> moneyWrites = Set.of("receiveDeposit", "insertCharge", "insertPayment", "createDepositAccount");
            assertThat(mockingDetails(repository).getInvocations()).noneMatch(call -> moneyWrites.contains(call.getMethod().getName()));
            return;
        }

        var failure = assertThrows(BookingFailure.class,
                () -> service.checkIn(actor, BOOKING, new BookingDtos.CheckInRequest(ROOM, List.of(), List.of())));
        String expected = switch (number) {
            case 5 -> "Booking đã bị hủy nên không thể nhận phòng. Vui lòng kiểm tra lại booking của khách.";
            case 6 -> "Phòng Q01 đang bảo trì và chưa thể sử dụng. Vui lòng chọn phòng khác.";
            case 7 -> "Đã quá khung giờ booking; không thể check-in";
            case 8 -> "Phòng Q01 đã có booking trùng với thời gian sử dụng đã chọn. Vui lòng chọn phòng hoặc thời gian khác.";
            case 10 -> "Bạn không có quyền check-in đối với booking.";
            default -> throw new IllegalArgumentException(caseId);
        };
        assertThat(failure.status()).isEqualTo(number == 10 ? 403 : 409);
        assertThat(failure.getMessage()).isEqualTo(expected);
        Set<String> writes = Set.of("checkInBooking", "shiftAndOccupyAllocation", "occupyAllocation", "event", "insertAllocation");
        assertThat(mockingDetails(repository).getInvocations()).noneMatch(call -> writes.contains(call.getMethod().getName()));
        verifyNoInteractions(food);
    }

    private static BookingRow booking(String status, Instant start, Instant end, Instant checkedIn) {
        return new BookingRow(BOOKING, BRANCH, ROOM_TYPE, "BK-HB-1201", "Nguyễn Minh An", "0901234567",
                2, "FACEBOOK", start, end, checkedIn, null, status, null, null, 40,
                USER, null, start.minusSeconds(86400));
    }
}

