package com.gcmb.backend.booking.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos.AvailableRoom;
import com.gcmb.backend.booking.dto.BookingDtos.ExtendStayRequest;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.AllocationRow;
import com.gcmb.backend.booking.repository.BookingRepository.BookingRow;
import com.gcmb.backend.booking.repository.BookingRepository.BranchScope;
import com.gcmb.backend.booking.repository.BookingRepository.RoomRow;
import com.gcmb.backend.booking.repository.BookingRepository.RoomHold;
import com.gcmb.backend.booking.repository.BookingRepository.RoomTypeRow;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BookingServiceAvailabilityTest {
    private final UUID branchId = UUID.randomUUID();
    private final UUID roomTypeId = UUID.randomUUID();
    private final Identity receptionist = new Identity(UUID.randomUUID(), "le-tan", "RECEPTIONIST", "/le-tan", branchId, "Hoa Bằng");
    private final Instant start = Instant.now().plus(1, ChronoUnit.DAYS);
    private final Instant end = start.plus(2, ChronoUnit.HOURS);
    private final BookingRepository repository = mock(BookingRepository.class);
    private final BookingService service = new BookingService(repository, mock(BookingPricingService.class), null, null, null);

    @BeforeEach
    void setUp() {
        when(repository.branchScope(receptionist.id())).thenReturn(new BranchScope(branchId, "Hoa Bằng", ZoneId.of("Asia/Ho_Chi_Minh")));
        when(repository.roomType(roomTypeId)).thenReturn(new RoomTypeRow(roomTypeId, "KING", "King", "HOURLY", 6));
    }

    @Test
    void countsHeldReservationsAfterFilteringByIndividualRoomCapacity() {
        when(repository.availableRooms(branchId, roomTypeId, start, end))
            .thenReturn(List.of(room("K01", 2), room("K02", 6), room("K03", 6)));
        when(repository.unassignedBookings(branchId, roomTypeId, start, end, null)).thenReturn(1);

        assertEquals(List.of("K03"), availableRoomCodes(6));
        assertEquals(List.of("K02", "K03"), availableRoomCodes(null));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 7})
    void rejectsAGroupOutsideTheChosenRoomTypeCapacity(int guestCount) {
        var error = assertThrows(BookingFailure.class, () -> availableRoomCodes(guestCount));

        assertEquals(400, error.status());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void extensionPreservesRoomOptionsForOverlappingConfirmedHolds(boolean spareRoom) {
        UUID booking = UUID.randomUUID();
        UUID currentRoom = UUID.randomUUID();
        UUID otherRoom = UUID.randomUUID();
        UUID thirdRoom = UUID.randomUUID();
        Instant extensionEnd = end.plus(1, ChronoUnit.HOURS);
        Instant nextStart = end.plus(30, ChronoUnit.MINUTES);
        Instant nextEnd = extensionEnd.plus(2, ChronoUnit.HOURS);
        when(repository.booking(booking, branchId)).thenReturn(new BookingRow(booking, branchId, roomTypeId,
            "BK-01", "Khách thử", "", 2, "WALK_IN", start, end, start, null, "IN_HOUSE",
            null, null, 40, receptionist.id(), null, start));
        when(repository.currentAllocation(booking)).thenReturn(new AllocationRow(UUID.randomUUID(), booking,
            currentRoom, roomTypeId, "K01", "K01", "King", "AVAILABLE", start, end, "OCCUPIED", null, start));
        when(repository.roomHoldsAffectedByExtension(branchId, roomTypeId, end, extensionEnd)).thenReturn(List.of(
            new RoomHold(nextStart, nextEnd, spareRoom ? List.of(currentRoom, otherRoom, thirdRoom) : List.of(currentRoom, otherRoom)),
            new RoomHold(extensionEnd, nextEnd, List.of(otherRoom))));

        var request = new ExtendStayRequest("HOURLY", null, 1);
        if (spareRoom) {
            assertEquals(extensionEnd, service.extensionQuote(receptionist, booking, request).endsAt());
        } else {
            assertEquals(409, assertThrows(BookingFailure.class,
                () -> service.extensionQuote(receptionist, booking, request)).status());
        }
    }

    private RoomRow room(String code, int capacity) {
        return new RoomRow(UUID.randomUUID(), code, code, capacity, "AVAILABLE", roomTypeId, "King");
    }

    private List<String> availableRoomCodes(Integer guestCount) {
        return service.availability(receptionist, roomTypeId, start, end, "HOURLY", null, guestCount)
            .rooms().stream().map(AvailableRoom::code).toList();
    }
}
