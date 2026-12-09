/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: CaoNM
 * Created: 01/12/2026
 * Description: Các ca booking bị từ chối trước khi ghi dữ liệu.
 */
package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.ObjectMapper;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class BookingValidationReportTest {
    private static final UUID BRANCH = UUID.fromString("1385e7ae-97e4-47a8-a84c-fc4f22f1bb4e");
    private static final UUID ROOM_TYPE = UUID.fromString("55e8cdc6-ed6b-407b-873b-c49841aa4730");
    private static final UUID ROOM = UUID.fromString("cec0740f-5b44-4d13-9c7b-2de627b23b5f");
    private static final UUID BOOKING = UUID.fromString("74efaa8e-5131-3c90-8717-99efe14fb27b");
    private static final UUID USER = UUID.fromString("00000000-0000-4000-8000-000000000004");
    private static final UUID OTHER = UUID.fromString("8f8d0321-f9e8-4b9b-a739-43c479926a8b");
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    static Stream<Arguments> rejectedBookings() {
        return Stream.of(
            Arguments.of("BKM-004", "availability", "missingStart", 400, "Vui lòng bổ sung thời gian bắt đầu."),
            Arguments.of("BKM-005", "availability", "equalEnd", 400, "Thời gian kết thúc phải sau thời gian bắt đầu."),
            Arguments.of("BKM-006", "availability", "past", 400, "Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian."),
            Arguments.of("BKM-007", "availability", "missingType", 409, "Không có phòng hoặc mức giá phù hợp với lựa chọn hiện tại. Vui lòng thay đổi thời gian, hạng phòng hoặc hình thức thuê."),
            Arguments.of("BKM-010", "create", "equalEnd", 400, "Thời gian kết thúc phải sau thời gian bắt đầu."),
            Arguments.of("BKM-014", "create", "missingName", 400, "Vui lòng bổ sung tên khách."),
            Arguments.of("BKM-018", "create", "badPhone", 400, "Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu."),
            Arguments.of("BKM-020", "create", "zeroGuests", 400, "Số lượng khách phải là số nguyên lớn hơn 0."),
            Arguments.of("BKM-025", "create", "badDeposit", 400, "Tiền cọc phải bằng 30% giá booking đã báo, làm tròn lên bội số 1.000đ"),
            Arguments.of("BKM-027", "create", "wrongRole", 403, "Bạn không có quyền truy cập đối với booking."),
            Arguments.of("BKM-028", "create", "suspended", 403, "Cơ sở đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."),
            Arguments.of("BKM-035", "detail", "otherBranch", 403, "Bạn không có quyền truy cập đối với booking."),
            Arguments.of("BKM-036", "list", "wrongRole", 403, "Bạn không có quyền truy cập đối với booking.")
        );
    }

    @ParameterizedTest(name = "{0} | {2}")
    @MethodSource("rejectedBookings")
    void rejectsBookingWithoutSaving(String caseId, String operation, String scenario, int status, String message) {
        var repository = mock(BookingRepository.class);
        var pricing = new BookingPricingService(repository);
        var service = new BookingService(repository, pricing, new ObjectMapper(), null, null);
        boolean wrongRole = "wrongRole".equals(scenario);
        boolean outside = "otherBranch".equals(scenario);
        var actor = new Identity(USER, wrongRole ? "qlcs.hoabang" : outside ? "dangmanhtai" : "builanhan",
                wrongRole ? "BRANCH_MANAGER" : "RECEPTIONIST", "/", outside ? OTHER : BRANCH, "Hoa Bằng");
        if (!wrongRole) {
            when(repository.branchScope(USER)).thenReturn(new BranchScope(outside ? OTHER : BRANCH, "Hoa Bằng", ZONE));
        }
        LocalDate day = LocalDate.now(ZONE).plusDays("past".equals(scenario) ? -1 : 1);
        Instant begin = day.atTime(18, 0).atZone(ZONE).toInstant();
        Instant end = day.atTime(20, 0).atZone(ZONE).toInstant();
        if ("missingStart".equals(scenario)) begin = null;
        if ("equalEnd".equals(scenario)) end = begin;
        UUID requestedType = "missingType".equals(scenario) ? OTHER : ROOM_TYPE;
        final Instant start = begin;
        final Instant finish = end;
        if ("suspended".equals(scenario)) {
            doThrow(new BookingFailure(403, "form", message)).when(repository).requireActiveBranch(BRANCH);
        }
        if (Set.of("missingName", "badPhone", "badDeposit", "zeroGuests").contains(scenario)) {
            when(repository.lockRoomType(ROOM_TYPE)).thenReturn(new RoomTypeRow(ROOM_TYPE,
                    "RT-QN", "Phòng Queen", "CINEMA", 4));
        }
        if (Set.of("missingName", "badPhone", "badDeposit").contains(scenario)) {
            when(repository.availableRooms(BRANCH, ROOM_TYPE, start, finish))
                    .thenReturn(List.of(new RoomRow(ROOM, "Q01", "Phòng Queen 01", 4, "AVAILABLE", ROOM_TYPE, "Phòng Queen")));
            when(repository.pricingRules(ROOM_TYPE, BRANCH, day, day)).thenReturn(List.of(new PricingRule(
                    ROOM, "Giá giờ Hoa Bằng", BRANCH, day, null, "ALL", null, 0, 1440,
                    new BigDecimal("96000"), new BigDecimal("96000"), 1, 0, List.of(1,2,3,4,5,6,7))));
        }
        if (outside) when(repository.bookingExists(BOOKING)).thenReturn(true);
        var request = new BookingDtos.CreateBookingRequest(null, requestedType, start, finish, "HOURLY", null,
                "missingName".equals(scenario) ? null : "Nguyễn Minh An",
                "badPhone".equals(scenario) ? "09A1234567" : "0901234567", "FACEBOOK",
                "Đặt phòng chiếu phim cùng nhóm bạn", "zeroGuests".equals(scenario) ? 0 : 2,
                new BigDecimal("badDeposit".equals(scenario) ? "57000" : "0"), "CASH", null);

        var error = assertThrows(BookingFailure.class, () -> {
            switch (operation) {
                case "availability" -> service.availability(actor, requestedType, start, finish, "HOURLY", null, null);
                case "create" -> service.create(actor, request);
                case "detail" -> service.detail(actor, BOOKING);
                case "list" -> service.list(actor, "ALL", null, null, null, null, 0, 10);
                default -> throw new IllegalArgumentException(operation);
            }
        });
        assertThat(error.status()).isEqualTo(status);
        assertThat(error.getMessage()).isEqualTo(message);
        Set<String> writes = Set.of("insertBooking", "insertAllocation", "insertCharge", "createDepositAccount",
                "receiveDeposit", "event", "updateBooking", "setComboGiftQuantities");
        assertThat(mockingDetails(repository).getInvocations())
                .noneMatch(call -> writes.contains(call.getMethod().getName()));
    }
}

