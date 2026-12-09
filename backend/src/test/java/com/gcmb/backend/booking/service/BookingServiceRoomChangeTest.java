package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos.ChargeLine;
import com.gcmb.backend.booking.dto.BookingDtos.RoomChangeRequest;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.AllocationRow;
import com.gcmb.backend.booking.repository.BookingRepository.BookingRow;
import com.gcmb.backend.booking.repository.BookingRepository.BranchScope;
import com.gcmb.backend.booking.repository.BookingRepository.ChargeRow;
import com.gcmb.backend.booking.repository.BookingRepository.ComboRow;
import com.gcmb.backend.booking.repository.BookingRepository.RoomRow;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import com.gcmb.backend.inventory.service.FoodOrderService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookingServiceRoomChangeTest {
    @ParameterizedTest
    @CsvSource({
        "220000, 212020, 216000",
        "240000, 200020, 220000",
        "220000, 228020, 224010",
        "1000, 998, 500"
    })
    void roundsOnlyComboReductionsInBothQuoteAndSavedCharge(long original, long replacement, long expected) {
        BookingRepository repository = mock(BookingRepository.class);
        BookingService service = new BookingService(repository, mock(BookingPricingService.class), new ObjectMapper(),
            mock(FoodOrderService.class), mock(FinancialPeriodService.class));
        UUID branchId = UUID.randomUUID();
        UUID bookingId = UUID.randomUUID();
        UUID currentAllocationId = UUID.randomUUID();
        UUID nextAllocationId = UUID.randomUUID();
        UUID currentRoomTypeId = UUID.randomUUID();
        UUID nextRoomTypeId = UUID.randomUUID();
        Identity actor = new Identity(UUID.randomUUID(), "le-tan", "RECEPTIONIST", "/le-tan", branchId, "Cơ sở");
        Instant start = Instant.parse("2026-12-09T03:00:00Z");
        Instant changeTime = start.plusSeconds(1800);
        Instant end = start.plusSeconds(3600);
        BookingRow booking = new BookingRow(bookingId, branchId, currentRoomTypeId, "BK", "Khách", null, 2,
            "WALK_IN", start, end, start, null, "IN_HOUSE", null, null, 40, actor.id(), null, start);
        AllocationRow current = new AllocationRow(currentAllocationId, bookingId, UUID.randomUUID(), currentRoomTypeId,
            "P01", "Phòng 1", "Queen", "AVAILABLE", start, end, "OCCUPIED", null, start);
        RoomRow target = new RoomRow(UUID.randomUUID(), "P02", "Phòng 2", 4, "AVAILABLE", nextRoomTypeId, "King");
        ComboRow sourceCombo = combo(currentRoomTypeId, original, start);
        ComboRow targetCombo = combo(nextRoomTypeId, replacement, start);
        BigDecimal originalAmount = BigDecimal.valueOf(original);
        BigDecimal expectedTotal = BigDecimal.valueOf(expected);
        BigDecimal usedAmount = BigDecimal.valueOf(original / 2);
        BigDecimal expectedNext = expectedTotal.subtract(usedAmount);
        ChargeRow charge = new ChargeRow(UUID.randomUUID(), currentAllocationId, "COMBO", sourceCombo.name(),
            BigDecimal.ONE, originalAmount, originalAmount, "ACTIVE", null, sourceCombo.id(), null, start);

        when(repository.branchScope(actor.id())).thenReturn(new BranchScope(branchId, "Cơ sở", ZoneId.of("Asia/Ho_Chi_Minh")));
        when(repository.booking(bookingId, branchId)).thenReturn(booking);
        when(repository.currentAllocation(bookingId)).thenReturn(current);
        when(repository.currentAllocationForUpdate(bookingId)).thenReturn(current);
        when(repository.availableRoom(target.id(), branchId)).thenReturn(target);
        when(repository.lockAvailableRoom(target.id(), branchId)).thenReturn(target);
        when(repository.activeChargesForAllocation(currentAllocationId)).thenReturn(List.of(charge));
        when(repository.combo(sourceCombo.id(), branchId)).thenReturn(sourceCombo);
        when(repository.combos(nextRoomTypeId, branchId)).thenReturn(List.of(targetCombo));
        when(repository.activeChargeTotal(bookingId)).thenReturn(originalAmount, originalAmount, expectedTotal);
        when(repository.lockBookingId(bookingId, branchId)).thenReturn(bookingId);
        when(repository.finishOccupiedAllocation(currentAllocationId, changeTime, "CUSTOMER", null)).thenReturn(1);
        when(repository.insertChangedAllocation(branchId, bookingId, target.id(), changeTime, end, actor.id(), "CUSTOMER", null))
            .thenReturn(nextAllocationId);
        when(repository.occupyAllocation(nextAllocationId, changeTime)).thenReturn(1);
        when(repository.supersedeCharge(charge.id())).thenReturn(1);

        try (var clock = mockStatic(Instant.class, CALLS_REAL_METHODS)) {
            clock.when(Instant::now).thenReturn(changeTime);
            var quote = service.roomChangeQuote(actor, bookingId, target.id(), "CUSTOMER");
            var result = service.changeRoom(actor, bookingId, new RoomChangeRequest(target.id(), "CUSTOMER", null));
            assertEquals(expectedTotal, quote.projectedAmount());
            assertEquals(usedAmount, quote.usedSegmentAmount());
            assertEquals(expectedNext, quote.nextSegmentAmount());
            assertEquals(expectedTotal.subtract(originalAmount), quote.adjustmentAmount());
            assertEquals(quote.projectedAmount(), result.updatedAmount());
            assertEquals(quote.adjustmentAmount(), result.adjustmentAmount());
        }

        ArgumentCaptor<ChargeLine> usedCharge = ArgumentCaptor.forClass(ChargeLine.class);
        ArgumentCaptor<ChargeLine> nextCharge = ArgumentCaptor.forClass(ChargeLine.class);
        verify(repository).insertCharge(eq(bookingId), eq(currentAllocationId), usedCharge.capture());
        verify(repository).insertCharge(eq(bookingId), eq(nextAllocationId), nextCharge.capture());
        assertEquals(usedAmount, usedCharge.getValue().amount());
        assertEquals(expectedNext, nextCharge.getValue().amount());
    }

    private static ComboRow combo(UUID roomTypeId, long price, Instant start) {
        return new ComboRow(UUID.randomUUID(), "COMBO", 1, roomTypeId, "Combo 60 phút", 60,
            BigDecimal.valueOf(price), BigDecimal.ZERO, BigDecimal.ZERO, start, null, 0, 0, 0, 1440);
    }
}
