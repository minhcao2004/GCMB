package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos.AvailableRoom;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.AllocationRow;
import com.gcmb.backend.booking.repository.BookingRepository.BookingRow;
import com.gcmb.backend.booking.repository.BookingRepository.BranchScope;
import com.gcmb.backend.booking.repository.BookingRepository.PricingRule;
import com.gcmb.backend.booking.repository.BookingRepository.RoomRow;
import com.gcmb.backend.booking.repository.BookingRepository.RoomTypeRow;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class BookingServiceReadOnlyTest {

    private static final ZoneId HANOI = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final UUID BRANCH = UUID.fromString("ad55017f-1ea5-48fc-9e3e-33636400b101");
    private static final UUID ROOM_TYPE = UUID.fromString("ad55017f-1ea5-48fc-9e3e-33636400b102");
    private static final UUID ROOM = UUID.fromString("ad55017f-1ea5-48fc-9e3e-33636400b103");
    private static final UUID BOOKING = UUID.fromString("ad55017f-1ea5-48fc-9e3e-33636400b104");
    private static final UUID RULE = UUID.fromString("ad55017f-1ea5-48fc-9e3e-33636400b105");
    private static final Identity RECEPTIONIST = new Identity(
            UUID.fromString("ad55017f-1ea5-48fc-9e3e-33636400b106"),
            "builanhan", "RECEPTIONIST", "/le-tan", BRANCH, "Hoa Bằng");
    private static final BigDecimal HOURLY_RATE = BigDecimal.valueOf(96_000);

    @Mock
    private BookingRepository repository;

    @ParameterizedTest(name = "{0} | Q01 còn trống: {1}")
    @CsvSource({"BKM-002, true", "BKM-003, false"})
    void availabilityReturnsQuoteWhetherOrNotRoomsRemain(String caseId, boolean roomAvailable) {
        var nextDay = LocalDate.now(HANOI).plusDays(1);
        var start = nextDay.atTime(18, 0).atZone(HANOI).toInstant();
        var end = nextDay.atTime(20, 0).atZone(HANOI).toInstant();
        var room = new RoomRow(ROOM, "Q01", "Phòng chiếu 01", 4, "AVAILABLE", ROOM_TYPE, "Phòng chiếu riêng");
        givenBranch();
        givenHourlyRate(nextDay);
        when(repository.roomType(ROOM_TYPE)).thenReturn(
                new RoomTypeRow(ROOM_TYPE, "RT-QN", "Phòng chiếu riêng", "CINEMA", 4));
        when(repository.availableRooms(BRANCH, ROOM_TYPE, start, end))
                .thenReturn(roomAvailable ? List.of(room) : List.of());

        var result = service().availability(RECEPTIONIST, ROOM_TYPE, start, end, "HOURLY", null, null);

        assertThat(result.rooms()).as("%s available rooms", caseId).extracting(AvailableRoom::code)
                .containsExactlyElementsOf(roomAvailable ? List.of("Q01") : List.of());
        assertThat(result.quote().expectedAmount()).isEqualByComparingTo("192000");
        assertThat(result.quote().depositRequired()).isEqualByComparingTo("58000");
        verify(repository).branchScope(RECEPTIONIST.id());
        verify(repository).roomType(ROOM_TYPE);
        verify(repository).pricingRules(ROOM_TYPE, BRANCH, nextDay, nextDay);
        verify(repository).unassignedBookings(BRANCH, ROOM_TYPE, start, end, null);
        verify(repository).availableRooms(BRANCH, ROOM_TYPE, start, end);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest(name = "{0} | quá giờ {1} giây")
    @CsvSource({"RSM-047, 300, 0", "RSM-048, 301, 8027"})
    void quotesGracePeriodBoundaryWithoutSavingCharges(String caseId, long seconds, BigDecimal expectedCharge) {
        var date = LocalDate.of(2026, 12, 1);
        var finish = date.atTime(21, 0).atZone(HANOI).toInstant();
        var begin = finish.minusSeconds(7200);
        var at = finish.plusSeconds(seconds);
        var allocation = new AllocationRow(UUID.fromString("ad55017f-1ea5-48fc-9e3e-33636400b107"),
                BOOKING, ROOM, ROOM_TYPE, "Q01", "Phòng chiếu 01", "Phòng chiếu riêng", "AVAILABLE",
                begin, finish, "OCCUPIED", null, begin);
        givenBranch();
        when(repository.booking(BOOKING, BRANCH)).thenReturn(new BookingRow(
                BOOKING, BRANCH, ROOM_TYPE, "BK-HB-1201", "Nguyễn Minh An", "0901234567", 2,
                "FACEBOOK", begin, finish, begin, null, "IN_HOUSE", null, null, 40,
                RECEPTIONIST.id(), null, begin.minusSeconds(3600)));
        when(repository.currentAllocation(BOOKING)).thenReturn(allocation);
        if (expectedCharge.signum() > 0) givenHourlyRate(date);

        var result = service().checkoutOvertime(RECEPTIONIST, BOOKING, at);

        if (expectedCharge.signum() == 0) {
            assertThat(result).as("%s grace period", caseId).isEmpty();
        } else {
            assertThat(result).as("%s charge lines", caseId).singleElement().satisfies(charge -> {
                assertThat(charge.from()).isEqualTo(finish);
                assertThat(charge.to()).isEqualTo(at);
                assertThat(charge.seconds()).isEqualTo(seconds);
                assertThat(charge.hourlyPrice()).isEqualByComparingTo(HOURLY_RATE);
                assertThat(charge.amount()).isEqualByComparingTo(expectedCharge);
            });
        }
        verify(repository, never()).insertCharge(any(), any(), any());
    }

    private void givenBranch() {
        when(repository.branchScope(RECEPTIONIST.id())).thenReturn(new BranchScope(BRANCH, "Hoa Bằng", HANOI));
    }

    private void givenHourlyRate(LocalDate date) {
        when(repository.pricingRules(ROOM_TYPE, BRANCH, date, date)).thenReturn(List.of(new PricingRule(
                RULE, "Giá giờ phòng chiếu Hoa Bằng", BRANCH, date, null, "ALL", null, 0, 1440,
                HOURLY_RATE, HOURLY_RATE, 1, 0, List.of(1, 2, 3, 4, 5, 6, 7))));
    }

    private BookingService service() {
        return new BookingService(repository, new BookingPricingService(repository), new ObjectMapper(), null, null);
    }
}
