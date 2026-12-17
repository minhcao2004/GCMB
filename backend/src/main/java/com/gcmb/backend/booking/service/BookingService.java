package com.gcmb.backend.booking.service;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos;
import com.gcmb.backend.booking.dto.CheckoutDtos;
import com.gcmb.backend.booking.exception.BookingFailure;
import com.gcmb.backend.booking.repository.BookingRepository;
import com.gcmb.backend.booking.repository.BookingRepository.AllocationRow;
import com.gcmb.backend.booking.repository.BookingRepository.BookingRow;
import com.gcmb.backend.booking.repository.BookingRepository.BranchScope;
import com.gcmb.backend.booking.repository.BookingRepository.ChargeRow;
import com.gcmb.backend.booking.repository.BookingRepository.ComboRow;
import com.gcmb.backend.booking.repository.BookingRepository.RoomRow;
import com.gcmb.backend.booking.repository.BookingRepository.RoomHold;
import com.gcmb.backend.booking.repository.BookingRepository.RoomTypeRow;
import com.gcmb.backend.booking.repository.BookingRepository.MeterRow;
import com.gcmb.backend.booking.repository.BookingRepository.PricingRule;
import com.gcmb.backend.inventory.service.FoodOrderService;
import com.gcmb.backend.finance.service.FinancialPeriodService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {
    private static final int REFUND_CUTOFF_MINUTES = 40;
    private static final Set<String> CHANNELS = Set.of("WALK_IN", "FACEBOOK", "TIKTOK", "ZALO", "INSTAGRAM");
    private static final Set<String> STATUSES = Set.of("DRAFT", "CONFIRMED", "IN_HOUSE", "COMPLETED", "CANCELLED");

    private final BookingRepository bookingRepository;
    private final BookingPricingService bookingPricingService;
    private final ObjectMapper objectMapper;
    private final FoodOrderService foodOrderService;
    private final FinancialPeriodService financialPeriodService;

    // Kết hợp truy vấn, tính giá và snapshot JSON trong các giao dịch booking.
    public BookingService(BookingRepository bookingRepository, BookingPricingService bookingPricingService, ObjectMapper objectMapper,
                          FoodOrderService foodOrderService, FinancialPeriodService financialPeriodService) {
        this.bookingRepository = bookingRepository; this.bookingPricingService = bookingPricingService; this.objectMapper = objectMapper; this.foodOrderService = foodOrderService;
        this.financialPeriodService = financialPeriodService;
    }

    @Transactional(readOnly = true)
    // Nạp loại phòng và combo đang hoạt động trong phạm vi chi nhánh của lễ tân.
    public BookingDtos.BookingOptions options(Identity identity) {
        BranchScope branch = branch(identity);
        List<BookingDtos.RoomTypeOption> roomTypes = bookingRepository.roomTypes().stream().map(type ->
            new BookingDtos.RoomTypeOption(type.id(), type.code(), type.name(), type.mode(), type.capacity(),
                bookingRepository.combos(type.id(), branch.id()).stream().map(BookingService::comboOption).toList())).toList();
        return new BookingDtos.BookingOptions(branch.id(), branch.name(), branch.timezone().getId(), roomTypes);
    }

    @Transactional(readOnly = true)
    public List<BookingDtos.RoomSummary> rooms(Identity identity) {
        return bookingRepository.rooms(branch(identity).id()).stream()
            .map(room -> new BookingDtos.RoomSummary(room.id(), room.code(), room.name(), room.capacity(),
                room.roomTypeId(), room.roomTypeName(), room.operatingStatus())).toList();
    }

    @Transactional(readOnly = true)
    // BR-01, BR-02, BR-04: kiểm tra phạm vi chi nhánh, khoảng đặt hợp lệ và chỉ trả phòng không trùng lịch.
    public BookingDtos.Availability availability(Identity identity, UUID roomTypeId, Instant start, Instant end,
            String pricingMode, UUID comboId, Integer requestedGuests) {
        BranchScope branch = branch(identity);
        validatePeriod(start, end);
        if (!start.isAfter(Instant.now()))
            throw new BookingFailure(400, "plannedStart", "Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.");
        RoomTypeRow roomType = bookingRepository.roomType(roomTypeId);
        if (roomType == null)
            throw new BookingFailure(409, "roomTypeId", "Không có phòng hoặc mức giá phù hợp với lựa chọn hiện tại. Vui lòng thay đổi thời gian, hạng phòng hoặc hình thức thuê.");
        int guestCount = validateGuestCount(roomType, requestedGuests);
        if (pricingMode == null || pricingMode.isBlank() || "HOURLY".equalsIgnoreCase(pricingMode.trim()))
            validateHourlyRental(start, end);
        BookingDtos.PriceQuote quote = bookingPricingService.quote(roomType.id(), branch.id(), branch.timezone(), start, end, pricingMode, comboId);
        int heldByCategory = bookingRepository.unassignedBookings(branch.id(), roomType.id(), start, end, null);
        List<BookingDtos.AvailableRoom> rooms = bookingRepository.availableRooms(branch.id(), roomType.id(), start, end).stream()
            .filter(room -> room.capacity() >= guestCount)
            .skip(heldByCategory)
            .map(room -> new BookingDtos.AvailableRoom(room.id(), room.code(), room.name(), room.capacity(), room.operatingStatus())).toList();
        return new BookingDtos.Availability(branch.id(), roomType.id(), start, end, rooms, quote);
    }

    @Transactional(readOnly = true)
    // BR-03, BR-04, BR-07, BR-128: hiện phòng phù hợp cả khi booking từng giải phóng phòng cũ.
    public BookingDtos.BookingEditOptions editOptions(Identity identity, UUID bookingId, Instant start, Instant end,
                                                      String pricingMode, UUID comboId, UUID requestedRoomTypeId) {
        BranchScope branch = branch(identity);
        validatePeriod(start, end);
        BookingRow booking = bookingRepository.booking(bookingId, branch.id());
        if (booking == null) throw notFound();
        if (!"CONFIRMED".equals(booking.status()) || !booking.plannedStart().isAfter(Instant.now()))
            throw new BookingFailure(409, "form", "Chỉ có thể sửa booking đã xác nhận và chưa đến giờ sử dụng");
        if (!start.isAfter(Instant.now()))
            throw new BookingFailure(400, "plannedStart", "Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.");
        AllocationRow current = bookingRepository.currentAllocation(bookingId);
        UUID roomTypeId = requestedRoomTypeId == null ? booking.roomTypeId() : requestedRoomTypeId;
        RoomTypeRow roomType = bookingRepository.roomType(roomTypeId);
        if (roomType == null) throw new BookingFailure(400, "roomTypeId", "Vui lòng chọn hạng phòng đang hoạt động.");
        List<BookingDtos.RoomTypeOption> roomTypes = bookingRepository.roomTypes().stream().map(type ->
            new BookingDtos.RoomTypeOption(type.id(), type.code(), type.name(), type.mode(), type.capacity(),
                bookingRepository.combos(type.id(), branch.id()).stream().map(BookingService::comboOption).toList())).toList();
        if (current == null) {
            BookingDtos.PriceQuote quote = editQuote(branch, booking, null, roomTypeId, start, end, pricingMode, comboId);
            List<BookingDtos.ComboOption> combos = bookingRepository.combos(roomTypeId, branch.id()).stream()
                .map(BookingService::comboOption).toList();
            List<BookingDtos.AvailableRoom> rooms = bookingRepository.availableRoomsForEdit(branch.id(), start, end, bookingId).stream()
                .filter(room -> room.roomTypeId().equals(roomTypeId) && room.capacity() >= booking.guestCount())
                .map(room -> new BookingDtos.AvailableRoom(room.id(), room.code(), room.name(), room.capacity(), room.operatingStatus()))
                .toList();
            int heldByOtherBookings = bookingRepository.unassignedBookings(branch.id(), roomTypeId, start, end, bookingId);
            return new BookingDtos.BookingEditOptions(roomTypes, rooms.size() > heldByOtherBookings ? rooms : List.of(), combos, quote);
        }
        BookingDtos.PriceQuote quote = editQuote(branch, booking, current, roomTypeId, start, end, pricingMode, comboId);
        List<BookingDtos.AvailableRoom> rooms = bookingRepository.availableRoomsForEdit(branch.id(), start, end, bookingId).stream()
            .filter(room -> room.capacity() >= booking.guestCount() && room.roomTypeId().equals(roomTypeId))
            .map(room -> new BookingDtos.AvailableRoom(room.id(), room.code(), room.name(), room.capacity(), room.operatingStatus())).toList();
        List<BookingDtos.ComboOption> combos = bookingRepository.combos(roomTypeId, branch.id()).stream()
            .map(BookingService::comboOption).toList();
        return new BookingDtos.BookingEditOptions(roomTypes, rooms, combos, quote);
    }

    @Transactional(readOnly = true)
    // Lọc và phân trang booking theo trạng thái, ngày địa phương và tiền cọc của chi nhánh.
    public BookingDtos.BookingPage list(Identity identity, String requestedStatus, LocalDate dateFrom, LocalDate dateTo,
            String search, Boolean hasDeposit, int page, int size) {
        requireReceptionist(identity, "truy cập");
        BranchScope branch = branch(identity);
        String status = normalizeStatus(requestedStatus);
        if (dateFrom != null && dateTo != null && dateTo.isBefore(dateFrom))
            throw new BookingFailure(400, "dateTo", "Ngày kết thúc phải bằng hoặc sau ngày bắt đầu");
        if (page < 0) throw new BookingFailure(400, "page", "Số trang không hợp lệ");
        if (size < 1 || size > 100) throw new BookingFailure(400, "size", "Số dòng mỗi trang phải từ 1 đến 100");
        String normalizedSearch = search == null ? null : search.trim();
        if (normalizedSearch != null && normalizedSearch.length() > 100)
            throw new BookingFailure(400, "search", "Từ khóa tìm kiếm không được vượt quá 100 ký tự");
        long total = bookingRepository.countBookings(branch.id(), status, dateFrom, dateTo, branch.timezone(), normalizedSearch, hasDeposit);
        List<BookingDtos.BookingSummary> rows = bookingRepository.findBookings(branch.id(), status, dateFrom, dateTo,
            branch.timezone(), normalizedSearch, hasDeposit, page, size);
        int pages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new BookingDtos.BookingPage(rows, page, size, total, pages);
    }

    @Transactional(readOnly = true)
    // Chỉ trả chi tiết booking thuộc chi nhánh mà tài khoản được phân công.
    public BookingDtos.BookingDetail detail(Identity identity, UUID bookingId) {
        BranchScope branch = branch(identity);
        BookingRow booking = bookingRepository.booking(bookingId, branch.id());
        if (booking == null) {
            if (bookingRepository.bookingExists(bookingId))
                throw new BookingFailure(403, "form", "Bạn không có quyền truy cập đối với booking.");
            throw notFound();
        }
        return detail(branch.id(), booking);
    }

    @Transactional(readOnly = true)
    // BR-01, BR-03, BR-04, BR-05, BR-155: hiện cả lựa chọn thay phòng đã giữ cho toàn bộ khung giờ sau khi dời check-in.
    public List<BookingDtos.AvailableRoom> checkInRooms(Identity identity, UUID bookingId) {
        BranchScope branch = branch(identity);
        BookingRow booking = bookingRepository.booking(bookingId, branch.id());
        if (booking == null) throw notFound();
        if (!"CONFIRMED".equals(booking.status())) return List.of();
        Instant now = Instant.now();
        if (!booking.plannedEnd().isAfter(now)) return List.of();
        Instant start = now;
        Instant end = now.plus(Duration.between(booking.plannedStart(), booking.plannedEnd()));
        return bookingRepository.availableRoomsForEdit(branch.id(), start, end, bookingId, true).stream()
            .filter(room -> room.roomTypeId().equals(booking.roomTypeId()) && room.capacity() >= booking.guestCount())
            .map(room -> new BookingDtos.AvailableRoom(room.id(), room.code(), room.name(), room.capacity(), room.operatingStatus())).toList();
    }

    @Transactional(readOnly = true)
    // Tập hợp phòng đổi được và combo gia hạn cho booking đang sử dụng.
    public BookingDtos.StayOptions stayOptions(Identity identity, UUID bookingId) {
        BranchScope branch = branch(identity);
        BookingRow booking = bookingRepository.booking(bookingId, branch.id());
        if (booking == null) throw notFound();
        if (!"IN_HOUSE".equals(booking.status()))
            throw new BookingFailure(409, "form", "Chỉ booking đang sử dụng phòng mới có thể đổi phòng hoặc gia hạn");
        AllocationRow allocation = bookingRepository.currentAllocation(bookingId);
        if (allocation == null || !"OCCUPIED".equals(allocation.state()))
            throw new BookingFailure(409, "roomId", "Không tìm thấy chặng phòng đang được sử dụng");
        Instant now = Instant.now();
        List<BookingDtos.AvailableRoom> available = !booking.plannedEnd().isAfter(now) ? List.of() : bookingRepository.availableRoomsForEdit(branch.id(), now, booking.plannedEnd(), bookingId)
            .stream().filter(room -> !room.id().equals(allocation.roomId()) && room.capacity() >= booking.guestCount())
            .map(room -> new BookingDtos.AvailableRoom(room.id(), room.code(), room.name(), room.capacity(), room.operatingStatus())).toList();
        List<BookingDtos.ComboOption> combos = bookingRepository.combos(allocation.roomTypeId(), branch.id()).stream()
            .filter(combo -> BookingPricingService.comboAvailableAt(combo, booking.plannedEnd(), branch.timezone()))
            .map(BookingService::comboOption).toList();
        String currentComboName = bookingRepository.activeChargesForAllocation(allocation.id()).stream()
            .filter(charge -> charge.comboId() != null || "COMBO".equals(charge.kind())
                || "COMBO".equals(readSnapshot(charge.snapshot()).get("pricingMode")))
            .map(charge -> charge.description())
            .distinct()
            .collect(java.util.stream.Collectors.joining(" · "));
        long currentDurationMinutes = Math.max(0, Duration.between(allocation.startsAt(), allocation.endsAt()).toMinutes());
        return new BookingDtos.StayOptions(allocation.roomId(), allocation.roomCode(), allocation.roomTypeId(), allocation.roomTypeName(),
            booking.plannedEnd(), booking.plannedEnd(), currentComboName.isBlank() ? null : currentComboName,
            currentDurationMinutes, available, combos);
    }

    @Transactional(readOnly = true)
    // BR-01, BR-07, BR-08: báo giá đổi phòng chỉ sau khi kiểm tra phòng thay thế cho toàn bộ thời gian còn lại.
    public BookingDtos.RoomChangeQuote roomChangeQuote(Identity identity, UUID bookingId, UUID targetRoomId, String cause) {
        BranchScope branch = branch(identity);
        BookingRow booking = requireInHouseBooking(bookingId, branch.id());
        rejectRunningMeter(bookingId);
        AllocationRow current = bookingRepository.currentAllocation(bookingId);
        validateActiveAllocation(current);
        Instant now = Instant.now();
        String normalizedCause = normalizeChangeCause(cause);
        RoomRow target = bookingRepository.availableRoom(targetRoomId, branch.id());
        validateTargetRoom(target, booking);
        if (target.id().equals(current.roomId()))
            throw new BookingFailure(400, "targetRoomId", "Vui lòng chọn phòng khác với phòng " + current.roomCode() + " đang sử dụng.");
        if (!now.isBefore(booking.plannedEnd()) || !now.isAfter(current.startsAt()))
            throw new BookingFailure(409, "form", "Chỉ đổi phòng trong thời gian booking đang được sử dụng");
        if (bookingRepository.hasRoomOverlap(target.id(), now, booking.plannedEnd(), bookingId)) throw roomConflict(target.code());
        RoomChangePlan plan = roomChangePlan(branch, booking, current, target, now, normalizedCause);
        BigDecimal previous = bookingRepository.activeChargeTotal(bookingId);
        BigDecimal updated = previous.subtract(plan.originalAmount()).add(plan.usedAmount()).add(plan.nextAmount());
        return new BookingDtos.RoomChangeQuote(previous, updated, updated.subtract(previous), plan.usedAmount(), plan.nextAmount());
    }

    @Transactional
    // BR-01, BR-07, BR-08, BR-10, BR-156, BR-164, BR-166: đổi phòng, kiểm tra phòng mới và chống ghi lặp xác nhận.
    public BookingDtos.RoomChangeResult changeRoom(Identity identity, UUID bookingId, BookingDtos.RoomChangeRequest request) {
        if (request == null) throw new BookingFailure(400, "form", "Dữ liệu đổi phòng không hợp lệ");
        BranchScope branch = branch(identity);
        UUID actorId = identity.id();
        lockBooking(bookingId, branch.id(), "đổi phòng");
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()
            && bookingRepository.hasEventIdempotencyKey(bookingId, "BOOKING_ROOM_CHANGED", request.idempotencyKey()))
            throw new BookingFailure(409, "form", "Thao tác này đã được ghi nhận. Không tạo thêm bản ghi; vui lòng kiểm tra kết quả hiện có.");
        BookingRow booking = requireInHouseBooking(bookingId, branch.id());
        rejectRunningMeter(bookingId);
        AllocationRow current = bookingRepository.currentAllocationForUpdate(bookingId);
        validateActiveAllocation(current);
        Instant now = Instant.now();
        String cause = normalizeChangeCause(request.cause());
        String reason = nullable(request.reason(), "reason", 1000);
        RoomRow target = lockUsableRoom(request.targetRoomId(), branch);
        validateTargetRoom(target, booking);
        if (target.id().equals(current.roomId()))
            throw new BookingFailure(400, "targetRoomId", "Vui lòng chọn phòng khác với phòng " + current.roomCode() + " đang sử dụng.");
        if (!now.isBefore(booking.plannedEnd()) || !now.isAfter(current.startsAt()))
            throw new BookingFailure(409, "form", "Chỉ đổi phòng trong thời gian booking đang được sử dụng");
        if (bookingRepository.hasRoomOverlap(target.id(), now, booking.plannedEnd(), bookingId)) throw roomConflict(target.code());

        RoomChangePlan plan = roomChangePlan(branch, booking, current, target, now, cause);
        BigDecimal previous = bookingRepository.activeChargeTotal(bookingId);
        bookingRepository.cancelPendingDepositPaymentRequests(bookingId);
        if (bookingRepository.finishOccupiedAllocation(current.id(), now, cause, reason) != 1)
            throw new BookingFailure(409, "form", "Chưa thể xác nhận kết quả đổi phòng. Vui lòng kiểm tra lại trạng thái của booking trước khi thực hiện lại.");
        UUID nextAllocation = bookingRepository.insertChangedAllocation(branch.id(), bookingId, target.id(), now,
            booking.plannedEnd(), actorId, cause, reason);
        if (bookingRepository.occupyAllocation(nextAllocation, now) != 1)
            throw new BookingFailure(409, "form", "Chưa thể xác nhận kết quả đổi phòng. Vui lòng kiểm tra lại trạng thái của booking trước khi thực hiện lại.");
        for (UUID chargeId : plan.chargeIds()) {
            if (bookingRepository.supersedeCharge(chargeId) != 1)
                throw new BookingFailure(409, "form", "Chưa thể xác nhận kết quả đổi phòng. Vui lòng kiểm tra lại trạng thái của booking trước khi thực hiện lại.");
        }
        plan.usedCharges().forEach(line -> bookingRepository.insertCharge(bookingId, current.id(), line));
        plan.nextCharges().forEach(line -> bookingRepository.insertCharge(bookingId, nextAllocation, line));
        BigDecimal updated = previous.subtract(plan.originalAmount()).add(plan.usedAmount()).add(plan.nextAmount());
        bookingRepository.event(bookingId, actorId, "BOOKING_ROOM_CHANGED", reason, detailsMap(
            "previousRoomId", current.roomId(), "previousRoomCode", current.roomCode(),
            "roomId", target.id(), "roomCode", target.code(), "changeCause", cause,
            "idempotencyKey", request.idempotencyKey(),
            "changedAt", now, "plannedEnd", booking.plannedEnd(), "previousAmount", previous,
            "updatedAmount", updated, "adjustmentAmount", updated.subtract(previous),
            "usedSegmentAmount", plan.usedAmount(), "nextSegmentAmount", plan.nextAmount()));
        BookingDtos.BookingDetail updatedBooking = detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
        return new BookingDtos.RoomChangeResult(updatedBooking, previous, updated, updated.subtract(previous));
    }

    @Transactional(readOnly = true)
    // Báo giá gia hạn từ giờ trả hiện tại mà chưa giữ thêm phòng.
    public BookingDtos.ExtensionQuote extensionQuote(Identity identity, UUID bookingId, BookingDtos.ExtendStayRequest request) {
        if (request == null) throw new BookingFailure(400, "pricingMode", "Vui lòng bổ sung hình thức gia hạn.");
        BranchScope branch = branch(identity);
        BookingRow booking = requireInHouseBooking(bookingId, branch.id());
        rejectRunningMeter(bookingId);
        AllocationRow current = bookingRepository.currentAllocation(bookingId);
        validateActiveAllocation(current);
        BookingDtos.ExtensionQuote extension = extensionQuote(branch, booking, current, request);
        requireRoomHoldsAfterExtension(branch, current, extension);
        return extension;
    }

    @Transactional
    // BR-01, BR-11, BR-156, BR-164: chỉ gia hạn booking đang ở trong phòng, không chồng lấn và chống ghi lặp.
    public BookingDtos.ExtensionResult extendStay(Identity identity, UUID bookingId, BookingDtos.ExtendStayRequest request) {
        if (request == null) throw new BookingFailure(400, "pricingMode", "Vui lòng bổ sung hình thức gia hạn.");
        BranchScope branch = branch(identity);
        UUID actorId = identity.id();
        lockBooking(bookingId, branch.id(), "gia hạn");
        if (request.idempotencyKey() != null && !request.idempotencyKey().isBlank()
            && bookingRepository.hasEventIdempotencyKey(bookingId, "BOOKING_EXTENDED", request.idempotencyKey()))
            throw new BookingFailure(409, "form", "Thao tác này đã được ghi nhận. Không tạo thêm bản ghi; vui lòng kiểm tra kết quả hiện có.");
        BookingRow booking = requireInHouseBooking(bookingId, branch.id());
        rejectRunningMeter(bookingId);
        AllocationRow current = bookingRepository.currentAllocationForUpdate(bookingId);
        validateActiveAllocation(current);
        // Serialize with booking creation and edits that reserve rooms of this type.
        bookingRepository.lockRoomType(current.roomTypeId());
        BookingDtos.ExtensionQuote extension = extensionQuote(branch, booking, current, request);
        List<BookingDtos.ComboGiftItem> drinks = request.drinkItems() == null ? List.of() : request.drinkItems();
        List<BookingDtos.ComboGiftItem> food = request.foodItems() == null ? List.of() : request.foodItems();
        int drinkQuantity = 0;
        int foodQuantity = 0;
        if ("COMBO".equals(extension.quote().pricingMode())) {
            ComboRow combo = bookingRepository.combo(request.comboId(), branch.id());
            if (combo == null) throw new BookingFailure(409, "comboId", "Combo đã chọn không áp dụng cho hạng phòng hoặc giờ bắt đầu đã chọn. Vui lòng chọn combo phù hợp.");
            drinkQuantity = combo.includedFnbQuantity();
            foodQuantity = combo.includedFoodQuantity();
        }
        validateGiftChoices(drinks, drinkQuantity, "đồ uống");
        validateGiftChoices(food, foodQuantity, "đồ ăn");
        if (bookingRepository.hasRoomOverlap(current.roomId(), extension.startsAt(), extension.endsAt(), bookingId)) {
            // MSG17/MSG64: báo giờ kết thúc tối đa khi còn khoảng trống; dùng MSG64 khi không còn khoảng trống.
            Instant nextStart = bookingRepository.nextRoomBookingStart(current.roomId(), booking.plannedEnd(), bookingId);
            if (nextStart != null && nextStart.isAfter(booking.plannedEnd())) {
                String latestEnd = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                    .withZone(branch.timezone()).format(nextStart);
                throw new BookingFailure(409, "hours",
                    "Không thể gia hạn đến thời gian đã chọn vì trùng với booking tiếp theo. " +
                        "Có thể gia hạn tối đa đến " + latestEnd + ".");
            }
            throw new BookingFailure(409, "hours", "Không thể gia hạn vì không còn thời gian trống trước booking tiếp theo của phòng " + current.roomCode() + ".");
        }
        requireRoomHoldsAfterExtension(branch, current, extension);
        if (bookingRepository.updateInHouseBookingEnd(bookingId, booking.plannedEnd(), extension.endsAt()) != 1
            || bookingRepository.updateOccupiedAllocationEnd(current.id(), current.endsAt(), extension.endsAt()) != 1)
            throw new BookingFailure(409, "form", "Chưa thể xác nhận kết quả gia hạn. Vui lòng kiểm tra lại trạng thái của booking trước khi thực hiện lại.");

        bookingRepository.cancelPendingDepositPaymentRequests(bookingId);
        for (BookingDtos.ChargeLine charge : extension.quote().charges()) {
            Map<String, Object> snapshot = new LinkedHashMap<>(charge.pricingSnapshot());
            snapshot.put("useCase", "UC40");
            snapshot.put("extensionStartsAt", extension.startsAt().toString());
            snapshot.put("extensionEndsAt", extension.endsAt().toString());
            String kind = "COMBO".equals(extension.quote().pricingMode()) ? "COMBO" : "OVERTIME";
            bookingRepository.insertCharge(bookingId, current.id(), new BookingDtos.ChargeLine(kind, charge.description(),
                charge.quantity(), charge.unitPrice(), charge.amount(), charge.priceRuleId(), charge.comboId(), snapshot));
        }
        if (!drinks.isEmpty() || !food.isEmpty()) {
            String retryKey = request.idempotencyKey();
            if (retryKey == null || retryKey.isBlank()) retryKey = UUID.randomUUID().toString();
            String giftOrderKey = "COMBO-GIFT-" + bookingId + "-"
                + UUID.nameUUIDFromBytes((bookingId + ":" + retryKey).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            foodOrderService.createComboGiftOrder(identity, bookingId, current.id(), drinks, food, giftOrderKey);
        }
        bookingRepository.event(bookingId, actorId, "BOOKING_EXTENDED", null, detailsMap(
            "roomId", current.roomId(), "pricingMode", extension.quote().pricingMode(),
            "idempotencyKey", request.idempotencyKey(),
            "comboId", request.comboId(), "hours", request.hours(), "startsAt", extension.startsAt(),
            "endsAt", extension.endsAt(), "addedAmount", extension.quote().expectedAmount()));
        return new BookingDtos.ExtensionResult(detail(branch.id(), bookingRepository.booking(bookingId, branch.id())),
            extension.startsAt(), extension.endsAt(), extension.quote());
    }

    @Transactional
    // BR-169/170: đồng hồ giờ lẻ áp dụng sau thời gian miễn phí 5 phút theo chính sách overtime.
    // Giữ phòng đến booking kế tiếp hoặc tối đa 24 giờ.
    public BookingDtos.BookingDetail startHourlyMeter(Identity identity, UUID bookingId) {
        BranchScope branch = branch(identity);
        lockBooking(bookingId, branch.id(), "bật đồng hồ giờ lẻ");
        BookingRow booking = requireInHouseBooking(bookingId, branch.id());
        if (bookingRepository.meter(bookingId) != null)
            return detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
        Instant now = Instant.now();
        if (now.isBefore(booking.plannedEnd()))
            throw new BookingFailure(409, "form", "Chỉ có thể bật đồng hồ giờ lẻ sau khi hết thời lượng đã đặt");
        AllocationRow allocation = bookingRepository.currentAllocationForUpdate(bookingId);
        validateActiveAllocation(allocation);
        bookingRepository.lockRoomType(allocation.roomTypeId());
        // BR-169/170: lưu mốc trả phòng gốc; quá hạn trên 5 phút thì tính toàn bộ giây quá hạn.
        Instant billedFrom = booking.plannedEnd();
        Instant reservedUntil = now.plus(Duration.ofHours(24));
        Instant nextBooking = bookingRepository.nextRoomBookingStart(allocation.roomId(), allocation.endsAt(), bookingId);
        if (nextBooking != null && nextBooking.isBefore(reservedUntil)) reservedUntil = nextBooking;
        if (reservedUntil.isAfter(allocation.endsAt())) {
            Instant holdConflict = roomHoldExtensionLimit(branch, allocation, allocation.endsAt(), reservedUntil);
            if (holdConflict != null) reservedUntil = holdConflict;
        }
        if (!reservedUntil.isAfter(now))
            throw new BookingFailure(409, "hours", "Không thể gia hạn vì không còn thời gian trống trước booking tiếp theo của phòng " + allocation.roomCode() + ".");
        if (bookingRepository.hasRoomOverlap(allocation.roomId(), allocation.endsAt(), reservedUntil, bookingId)) {
            Instant nextStartAt = bookingRepository.nextRoomBookingStart(allocation.roomId(), allocation.endsAt(), bookingId);
            if (nextStartAt != null) {
                String latestEnd = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
                    .withZone(branch.timezone()).format(nextStartAt);
                throw new BookingFailure(409, "hours", "Không thể gia hạn đến thời gian đã chọn vì trùng với booking tiếp theo. Có thể gia hạn tối đa đến " + latestEnd + ".");
            }
            throw new BookingFailure(409, "hours", "Không thể gia hạn vì không còn thời gian trống trước booking tiếp theo của phòng " + allocation.roomCode() + ".");
        }
        PricingRule rule = bookingPricingService.meteredRate(allocation.roomTypeId(), branch.id(), branch.timezone(), billedFrom);
        if (bookingRepository.updateOccupiedAllocationEnd(allocation.id(), allocation.endsAt(), reservedUntil) != 1)
            throw new BookingFailure(409, "form", "Lịch phòng vừa thay đổi; vui lòng tải lại");
        bookingRepository.startMeter(bookingId, allocation.id(), rule.id(), now, billedFrom, allocation.endsAt(),
            reservedUntil, rule.hourlyPrice(), identity.id());
        bookingRepository.event(bookingId, identity.id(), "HOURLY_METER_STARTED", null, detailsMap(
            "startedAt", now, "billedFrom", billedFrom, "reservedUntil", reservedUntil,
            "hourlyPrice", rule.hourlyPrice(), "roomId", allocation.roomId()));
        return detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
    }

    private void requireRoomHoldsAfterExtension(BranchScope branch, AllocationRow room, BookingDtos.ExtensionQuote extension) {
        Instant limit = roomHoldExtensionLimit(branch, room, extension.startsAt(), extension.endsAt());
        if (limit != null) {
            throw new BookingFailure(409, "hours",
                "Không thể gia hạn đến thời gian đã chọn vì booking đã xác nhận tiếp theo sẽ không còn phòng phù hợp cùng hạng.");
        }
    }

    private Instant roomHoldExtensionLimit(BranchScope branch, AllocationRow room, Instant start, Instant end) {
        List<RoomHold> holds = bookingRepository.roomHoldsAffectedByExtension(branch.id(), room.roomTypeId(), start, end);
        if (holds.isEmpty() || canPlaceRoomHolds(holds, room.roomId(), start, end, 0, new HashMap<>())
            || !canPlaceRoomHolds(holds, room.roomId(), start, start, 0, new HashMap<>())) return null;

        // Only a held booking's start can take the extended room out of another set of options.
        return holds.stream().filter(hold -> hold.endsAt().isAfter(start) && hold.startsAt().isBefore(end))
            .filter(hold -> hold.rooms().contains(room.roomId()))
            .map(hold -> hold.startsAt().isBefore(start) ? start : hold.startsAt()).distinct().sorted()
            .filter(boundary -> !canPlaceRoomHolds(holds, room.roomId(), start, boundary.plusNanos(1), 0, new HashMap<>()))
            .findFirst().orElse(start);
    }

    // Try complete placements in start-time order, without changing real room allocations.
    private boolean canPlaceRoomHolds(List<RoomHold> holds, UUID extendedRoom, Instant start, Instant end,
                                      int index, Map<UUID, Instant> occupiedUntil) {
        if (index == holds.size()) return true;
        RoomHold hold = holds.get(index);
        boolean overlapsExtension = start.isBefore(end) && hold.startsAt().isBefore(end) && hold.endsAt().isAfter(start);
        for (UUID roomId : hold.rooms()) {
            if (overlapsExtension && roomId.equals(extendedRoom)) continue;
            Instant previous = occupiedUntil.get(roomId);
            if (previous != null && previous.isAfter(hold.startsAt())) continue;
            occupiedUntil.put(roomId, hold.endsAt());
            if (canPlaceRoomHolds(holds, extendedRoom, start, end, index + 1, occupiedUntil)) return true;
            if (previous == null) occupiedUntil.remove(roomId);
            else occupiedUntil.put(roomId, previous);
        }
        return false;
    }

    // BR-169/170/218: miễn phí tổng thời gian quá hạn tối đa 5 phút; sau đó tính giây thực tế và tách khung giá.
    // [Trả phòng] Lấy mốc dự kiến trả phòng và mốc kết thúc để tính các đoạn quá giờ.
    public List<CheckoutDtos.Overtime> checkoutOvertime(Identity actor, UUID bookingId, Instant at) {
        BranchScope scope = branch(actor);
        BookingRow booking = requireInHouseBooking(bookingId, scope.id());
        AllocationRow allocation = bookingRepository.currentAllocation(bookingId);
        validateActiveAllocation(allocation);
        MeterRow meter = bookingRepository.meter(bookingId);
        // [Trả phòng] Dùng giờ dừng đã lưu nếu đồng hồ đã dừng, còn lại dùng mốc checkout do bên gọi truyền.
        Instant end = meter != null && "STOPPED".equals(meter.status()) ? meter.stoppedAt() : at;
        // BR-13: phiên giờ lẻ đã chốt bằng quy tắc mới giữ nguyên snapshot giá.
        var saved = bookingRepository.charges(bookingId).stream().filter(c -> "ACTIVE".equals(c.status()) && "OVERTIME".equals(c.kind())).toList();
        if (meter != null && "STOPPED".equals(meter.status()) && !saved.isEmpty()
                && saved.stream().allMatch(c -> "ACTUAL_SECONDS_BR170".equals(readSnapshot(c.snapshot()).get("billing")))) {
            return saved.stream().map(c -> {
                var snapshot = readSnapshot(c.snapshot());
                Instant from = snapshotInstant(snapshot, booking.plannedEnd(), "from");
                Instant to = snapshotInstant(snapshot, end, "to");
                return new CheckoutDtos.Overtime(from, to, Duration.between(from,to).getSeconds(), c.unitPrice(), c.amount(), c.priceRuleId());
            }).toList();
        }
        // [Trả phòng] Chuyển khoảng quá giờ sang BookingPricingService, rồi đổi kết quả thành từng dòng Overtime để trả CheckoutService.
        return bookingPricingService.overstay(allocation.roomTypeId(), scope.id(), scope.timezone(), booking.plannedEnd(), end).stream()
            .map(c -> {
                Instant from = snapshotInstant(c.pricingSnapshot(), booking.plannedEnd(), "from");
                Instant to = snapshotInstant(c.pricingSnapshot(), end, "to");
                return new CheckoutDtos.Overtime(from, to, Duration.between(from,to).getSeconds(), c.unitPrice(), c.amount(), c.priceRuleId());
            }).toList();
    }

    // BR-13/215/216/218: chỉ tính lại dòng thuê giờ theo thời gian thực tế và ĐƠN GIÁ SNAPSHOT.
    // Combo và phụ phí giữ nguyên; giới hạn từng chặng tránh thu trùng phần đã đổi phòng.
    public Map<UUID, BookingDtos.ChargeLine> checkoutHourlyCharges(Identity actor, UUID bookingId, Instant at) {
        BranchScope scope = branch(actor);
        BookingRow booking = requireInHouseBooking(bookingId, scope.id());
        List<ChargeRow> charges = bookingRepository.charges(bookingId);
        var allocations = bookingRepository.allocations(bookingId);
        Map<UUID, BookingDtos.ChargeLine> result = new LinkedHashMap<>();
        for (var charge : charges) {
            var snapshot = readSnapshot(charge.snapshot());
            if (!"ACTIVE".equals(charge.status()) || !"ROOM".equals(charge.kind())
                    || charge.comboId() != null || !"HOURLY".equals(snapshot.get("pricingMode"))) continue;
            var allocation = allocations.stream().filter(x -> x.id().equals(charge.allocationId())).findFirst()
                .orElseThrow(() -> new BookingFailure(409,"form","Không tìm thấy chặng phòng cho khoản phí theo giờ."));
            Instant from = snapshotInstant(snapshot, allocation.startsAt(), "extensionStartsAt", "from");
            Instant to = snapshotInstant(snapshot, allocation.endsAt(), "extensionEndsAt", "to");
            if (!snapshot.containsKey("extensionStartsAt") && !snapshot.containsKey("chargeSegment")) {
                Instant savedStart = charges.stream().filter(c -> charge.allocationId().equals(c.allocationId()) && "ACTIVE".equals(c.status()))
                    .map(c -> readSnapshot(c.snapshot())).filter(x -> !x.containsKey("extensionStartsAt"))
                    .map(x -> snapshotInstant(x,null,"from")).filter(x -> x != null).min(Instant::compareTo).orElse(allocation.startsAt());
                Duration shift = Duration.between(savedStart, allocation.startsAt());
                from = from.plus(shift); to = to.plus(shift);
            }
            from = later(from, allocation.startsAt());
            // BR-215: khách đến muộn chỉ trả tiền cho thời gian sau check-in thực tế.
            if (booking.actualCheckin() != null) from = later(from, booking.actualCheckin());
            to = earlier(earlier(earlier(to, allocation.endsAt()), booking.plannedEnd()), at);
            long seconds = Math.max(0, Duration.between(from,to).getSeconds());
            Map<String,Object> updated = new LinkedHashMap<>(snapshot);
            updated.put("from",from.toString()); updated.put("to",to.toString());
            updated.put("billedSeconds",seconds); updated.put("billing","ACTUAL_SECONDS_BR215");
            result.put(charge.id(), new BookingDtos.ChargeLine(charge.kind(), charge.description(),
                BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(3600),3,RoundingMode.UP),
                charge.unitPrice(), BookingPricingService.actualAmount(charge.unitPrice(),seconds), charge.priceRuleId(),null,updated));
        }
        return result;
    }

    // BR-164/170/215: chỉ gọi trong giao dịch lập bill đã khóa booking; bản gốc giữ SUPERSEDED.
    // [Trả phòng] Khi lập bill, lưu các khoản theo giờ vào database và chốt khoản quá giờ.
    public void settleCheckoutCharges(Identity actor, UUID bookingId, Instant at, List<CheckoutDtos.Overtime> overtime) {
        var savedCharges = bookingRepository.charges(bookingId);
        for (var entry : checkoutHourlyCharges(actor,bookingId,at).entrySet()) {
            var source = savedCharges.stream().filter(c -> c.id().equals(entry.getKey())).findFirst().orElseThrow();
            bookingRepository.supersedeCharge(source.id());
            if (entry.getValue().quantity().signum() > 0) bookingRepository.insertCharge(bookingId,source.allocationId(),entry.getValue());
        }
        recordOvertime(actor,bookingId,at,overtime);
    }

    private void recordOvertime(Identity actor, UUID bookingId, Instant at, List<CheckoutDtos.Overtime> lines) {
        var allocation = bookingRepository.currentAllocationForUpdate(bookingId);
        validateActiveAllocation(allocation);
        for (var c : bookingRepository.charges(bookingId)) {
            if ("ACTIVE".equals(c.status()) && "OVERTIME".equals(c.kind())) bookingRepository.supersedeCharge(c.id());
        }
        for (var line : lines) bookingRepository.insertCharge(bookingId,allocation.id(),new BookingDtos.ChargeLine("OVERTIME",
            "Quá giờ · " + line.seconds() + " giây", BigDecimal.valueOf(line.seconds()).divide(BigDecimal.valueOf(3600),3,RoundingMode.UP),
            line.hourlyPrice(),line.amount(),line.priceRuleId(),null,
            detailsMap("from",line.from().toString(),"to",line.to().toString(),"billedSeconds",line.seconds(),"billing","ACTUAL_SECONDS_BR170")));
        var meter = bookingRepository.meter(bookingId);
        BigDecimal total = lines.stream().map(CheckoutDtos.Overtime::amount).reduce(BigDecimal.ZERO,BigDecimal::add);
        if (meter != null && "RUNNING".equals(meter.status())) bookingRepository.stopMeter(meter.id(),at,
            Math.toIntExact(lines.stream().mapToLong(CheckoutDtos.Overtime::seconds).sum()/60),total,actor.id());
        bookingRepository.event(bookingId,actor.id(),"CHECKOUT_OVERTIME_CONFIRMED",null,detailsMap("checkoutAt",at,"amount",total,"segments",lines));
    }

    @Transactional
    // BR-169/170/164: dừng đồng hồ dùng cùng phép tính với checkout, gửi lại không ghi trùng.
    public BookingDtos.BookingDetail stopHourlyMeter(Identity identity, UUID bookingId) {
        BranchScope scope = branch(identity);
        lockBooking(bookingId,scope.id(),"checkout");
        BookingRow booking = requireInHouseBooking(bookingId,scope.id());
        MeterRow meter = bookingRepository.meter(bookingId);
        if (meter == null) throw new BookingFailure(409,"form","Booking không có phiên tính giờ lẻ để dừng.");
        if ("STOPPED".equals(meter.status())) return detail(scope.id(),booking);
        Instant at = Instant.now();
        recordOvertime(identity,bookingId,at,checkoutOvertime(identity,bookingId,at));
        return detail(scope.id(),booking);
    }

    @Transactional
    // BR-01, BR-02, BR-127, BR-234: tạo booking chỉ khi hạng phòng còn đủ phòng phù hợp trong cả khoảng đặt.
    // GCMB-FLOW: BOOKING-CREATE [BE 2] — kiểm tra quyền/cơ sở, lịch, sức chứa, khả dụng và tính lại giá.
    // Các lệnh ghi dùng chung transaction: booking, tài khoản cọc, khoản thu nếu có, dòng phí và lịch sử.
    public BookingDtos.BookingDetail create(Identity identity, BookingDtos.CreateBookingRequest request) {
        requireReceptionist(identity, "truy cập");
        if (request == null) throw new BookingFailure(400, "form", "Dữ liệu booking không hợp lệ");
        BranchScope branch = branch(identity);
        bookingRepository.requireActiveBranch(branch.id()); // BR-177: tránh tạo booking khi cơ sở đồng thời tạm ngừng.
        UUID actorId = identity.id();
        validatePeriod(request.plannedStart(), request.plannedEnd());
        String channel = normalizeChannel(request.channel());
        Instant now = Instant.now();
        if ("WALK_IN".equals(channel)) {
            if (request.plannedStart().isBefore(now.minusSeconds(30)))
                throw new BookingFailure(400, "plannedStart", "Thời gian nhận phòng vãng lai không được ở quá khứ");
        } else if (!request.plannedStart().isAfter(now)) {
            throw new BookingFailure(400, "plannedStart", "Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.");
        }

        if (request.roomId() != null)
            throw new BookingFailure(400, "roomId", "Phòng cụ thể chỉ được chọn khi check-in.");
        RoomTypeRow roomType = bookingRepository.lockRoomType(request.roomTypeId());
        if (roomType == null) throw new BookingFailure(409, "roomTypeId", "Hạng phòng không còn hoạt động. Vui lòng chọn lại hạng phòng.");
        int guestCount = validateGuestCount(roomType, request.guestCount());
        // shortcut: sức chứa khác nhau trong cùng hạng có thể làm kiểm tra tồn phòng thận trọng; dùng ghép phòng theo sức chứa khi cần tối ưu nhận booking.
        long suitableRooms = bookingRepository.availableRooms(branch.id(), roomType.id(), request.plannedStart(), request.plannedEnd()).stream()
            .filter(candidate -> candidate.capacity() >= guestCount).count();
        int held = bookingRepository.unassignedBookings(branch.id(), roomType.id(), request.plannedStart(), request.plannedEnd(), null);
        if (suitableRooms <= held) throw new BookingFailure(409, "roomTypeId", "Không còn phòng phù hợp thuộc hạng đã chọn trong khung giờ này. Vui lòng đổi thời gian hoặc hạng phòng.");
        if (request.pricingMode() == null || "HOURLY".equalsIgnoreCase(request.pricingMode().trim()))
            validateHourlyRental(request.plannedStart(), request.plannedEnd());
        BookingDtos.PriceQuote quote = bookingPricingService.quote(roomType.id(), branch.id(), branch.timezone(),
            request.plannedStart(), request.plannedEnd(), request.pricingMode(), request.comboId());
        ComboRow selectedCombo = "COMBO".equals(quote.pricingMode()) ? bookingRepository.combo(request.comboId(),branch.id()) : null;
        String contactName = required(request.contactName(), "contactName", "Tên khách", 200);
        String contactPhone = contactPhone(request.contactPhone());
        String note = nullable(request.note(), "note", 2000);
        BigDecimal depositAmount = request.depositAmount() == null ? BigDecimal.ZERO : request.depositAmount();
        BigDecimal normalizedDepositAmount = depositAmount.stripTrailingZeros();
        if (depositAmount.signum() < 0 || normalizedDepositAmount.scale() > 0
                || normalizedDepositAmount.precision() - normalizedDepositAmount.scale() > 18)
            throw new BookingFailure(400, "depositAmount", "Số tiền cọc phải là số nguyên không âm, tối đa 18 chữ số");
        if (depositAmount.signum() > 0 && depositAmount.compareTo(BookingPricingService.depositFor(quote.expectedAmount())) != 0)
            throw new BookingFailure(400, "depositAmount", "Tiền cọc phải bằng 30% giá booking đã báo, làm tròn lên bội số 1.000đ");
        String paymentMethod = null;
        String paymentReference = null;
        if (depositAmount.signum() > 0) {
            paymentMethod = request.paymentMethod() == null ? "" : request.paymentMethod().trim().toUpperCase(Locale.ROOT);
            if (!Set.of("BANK_TRANSFER", "CASH", "CARD", "QR").contains(paymentMethod))
                throw new BookingFailure(400, "paymentMethod", "Vui lòng chọn phương thức thu cọc hợp lệ");
            paymentReference = nullable(request.paymentReference(), "paymentReference", 120);
            if (!"CASH".equals(paymentMethod) && !"BANK_TRANSFER".equals(paymentMethod) && paymentReference == null)
                throw new BookingFailure(400, "paymentReference", "Nhập mã giao dịch / ghi chú khi thu cọc bằng phương thức này");
            if (!"BANK_TRANSFER".equals(paymentMethod)) financialPeriodService.requireOpen(
                java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")), "ghi nhận tiền cọc khi tạo booking");
        }
        String code = "BK-" + java.time.LocalDate.now(branch.timezone()).toString().replace("-", "") + "-" +
            UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        // BOOKING-CREATE [lưu]: insertBooking tạo CONFIRMED theo hạng phòng; createDepositAccount tạo sổ cọc kể cả chưa thu tiền.
        UUID bookingId = bookingRepository.insertBooking(branch.id(), roomType.id(), code, contactName, contactPhone, guestCount, channel,
            request.plannedStart(), request.plannedEnd(), REFUND_CUTOFF_MINUTES, actorId, note);
        bookingRepository.setComboGiftQuantities(bookingId, selectedCombo == null ? 0 : selectedCombo.includedFnbQuantity(),
            selectedCombo == null ? 0 : selectedCombo.includedFoodQuantity());
        bookingRepository.createDepositAccount(bookingId);
        // Chỉ ghi sổ khi thực sự có tiền đã thu; yêu cầu cọc của combo không tự tạo khoản thu.
        // BOOKING-CREATE [thu cọc]: chỉ ghi ngay khi cọc > 0 và phương thức khác BANK_TRANSFER.
        // receiveDeposit lưu payment + deposit_entry; đọc lại số dư để phát hiện dữ liệu lệch, lỗi sẽ rollback.
        // actorId là ID tài khoản đang thao tác. Nhánh BANK_TRANSFER được controller xác nhận riêng.
        if (depositAmount.signum() > 0 && !"BANK_TRANSFER".equals(paymentMethod)) {
            bookingRepository.receiveDeposit(branch.id(), bookingId, actorId, depositAmount,
                paymentMethod, paymentReference);
            if (bookingRepository.depositBalance(bookingId).compareTo(depositAmount) != 0)
                throw new IllegalStateException("Received booking deposit does not match its ledger balance");
        }
        // BOOKING-CREATE [giá]: lưu từng dòng báo giá và snapshot; null là allocationId vì chưa gán chặng phòng.
        // Sau đó event BOOKING_CREATED giữ dữ liệu lúc tạo; detail(...) ghép dữ liệu đã lưu để trả controller.
        for (BookingDtos.ChargeLine charge : quote.charges()) bookingRepository.insertCharge(bookingId, null, charge);
        bookingRepository.event(bookingId, actorId, "BOOKING_CREATED", null, detailsMap(
            "branchId", branch.id(), "roomTypeId", roomType.id(), "roomId", null, "startsAt", request.plannedStart(),
            "endsAt", request.plannedEnd(), "pricingMode", quote.pricingMode(),
            "expectedAmount", quote.expectedAmount(), "depositRequired", quote.depositRequired(), "guestCount", guestCount,
            "depositReceived", "BANK_TRANSFER".equals(paymentMethod) ? BigDecimal.ZERO : depositAmount,
            "depositRequested", depositAmount, "depositMethod", paymentMethod));
        return detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
    }

    @Transactional(readOnly = true)
    // Đọc số món quà đã được chụp theo combo tại lúc tạo/sửa booking.
    public BookingDtos.ComboGiftRequirements comboGiftRequirements(Identity identity, UUID bookingId) {
        BranchScope branch = branch(identity);
        var requirements = bookingRepository.comboGiftRequirements(bookingId, branch.id());
        if (requirements == null) throw notFound();
        return new BookingDtos.ComboGiftRequirements(requirements.drinkQuantity(), requirements.foodQuantity());
    }

    @Transactional
    // BR-01, BR-02, BR-03, BR-05, BR-128, BR-155: tạo booking và nhận phòng trong cùng giao dịch.
    public BookingDtos.BookingDetail openWalkIn(Identity identity, BookingDtos.WalkInRequest request) {
        if (request == null || request.durationMinutes() == null || request.durationMinutes() <= 0)
            throw new BookingFailure(400, "form", "Vui lòng chọn thời lượng sử dụng hợp lệ.");
        RoomRow room = request.roomId() == null ? null : lockUsableRoom(request.roomId(), branch(identity));
        if (room == null) throw new BookingFailure(409, "roomId", "Phòng không tồn tại tại chi nhánh hoặc hiện không hoạt động");
        Instant start = Instant.now();
        var createRequest = new BookingDtos.CreateBookingRequest(null, room.roomTypeId(), start,
            start.plus(Duration.ofMinutes(request.durationMinutes())), request.pricingMode(), request.comboId(),
            request.contactName(), request.contactPhone(), "WALK_IN", request.note(), request.guestCount(),
            BigDecimal.ZERO, null, null);
        var created = create(identity, createRequest);
        // Quà combo được chọn và ghi nhận trong cùng giao dịch nhận khách tại quầy.
        return checkIn(identity, created.booking().id(),
            new BookingDtos.CheckInRequest(room.id(), request.drinkItems(), request.foodItems()));
    }

    @Transactional
    // BR-01, BR-03, BR-05, BR-07, BR-128, BR-155: chọn lại phòng đã giữ ngay trước check-in và kiểm tra toàn bộ thời lượng.
    // GCMB-FLOW: BOOKING-CHECKIN [BE 2] — khóa booking trong cơ sở, kiểm tra trạng thái và phòng sẵn sàng.
    // Lần gọi lại khi đã IN_HOUSE trả chi tiết hiện có để không lặp các bước nhận phòng/quà phía sau.
    public BookingDtos.BookingDetail checkIn(Identity identity, UUID bookingId, BookingDtos.CheckInRequest request) {
        BranchScope branch = branch(identity);
        UUID actorId = identity.id();
        lockBooking(bookingId, branch.id(), "check-in");
        BookingRow booking = bookingRepository.booking(bookingId, branch.id());
        // BR-164: xác nhận lại check-in đã thành công trả về trạng thái hiện có, không ghi thêm sự kiện.
        if ("IN_HOUSE".equals(booking.status())) return detail(branch.id(), booking);
        // BR-155, MSG59: booking đã hủy dùng đúng thông báo check-in.
        if ("CANCELLED".equals(booking.status()))
            throw new BookingFailure(409, "form", "Booking đã bị hủy nên không thể nhận phòng. Vui lòng kiểm tra lại booking của khách.");
        if (!"CONFIRMED".equals(booking.status()))
            throw new BookingFailure(409, "form", "Chỉ có thể check-in booking đang chờ nhận phòng");
//tính giờ sử dụng thực tế
        Instant now = Instant.now();
        if (!booking.plannedEnd().isAfter(now))
            throw new BookingFailure(409, "form", "Đã quá khung giờ booking; không thể check-in");
        // BR-03, BR-07: giữ nguyên thời lượng khi check-in lệch giờ hẹn và kiểm tra lại lịch phòng đã dời.
        // BOOKING-CHECKIN [thời gian]: giờ thực tế do server lấy; giờ trả = now + thời lượng đã đặt.
        // Ví dụ đặt 18:00-20:00, nhận 18:20 thì kiểm tra phòng đến 20:20; phải còn trước hạn check-in hợp lệ.
        Instant effectiveStart = now;
        Instant effectiveEnd = now.plus(Duration.between(booking.plannedStart(), booking.plannedEnd()));
        AllocationRow allocation = bookingRepository.currentAllocationForUpdate(bookingId);
        UUID previousAllocationId = allocation == null ? null : allocation.id();
        UUID previousRoomId = allocation == null ? null : allocation.roomId();
        UUID requestedRoomId = request == null ? null : request.roomId();
        if (allocation == null && requestedRoomId == null)
            throw new BookingFailure(400, "roomId", "Vui lòng chọn phòng cụ thể trước khi check-in.");
        if (allocation != null && !"RESERVED".equals(allocation.state()))
            throw new BookingFailure(409, "form", "Chưa thể xác nhận kết quả nhận phòng. Vui lòng kiểm tra lại trạng thái của booking trước khi thực hiện lại.");
        if (requestedRoomId != null && !requestedRoomId.equals(previousRoomId)) {
            RoomRow selectedRoom = lockUsableRoom(requestedRoomId, branch);
            if (selectedRoom == null || !selectedRoom.roomTypeId().equals(booking.roomTypeId()))
                throw new BookingFailure(409, "roomId", "Phòng không thuộc hạng đã đặt hoặc không còn hoạt động. Vui lòng chọn phòng khác.");
            if (selectedRoom.capacity() < booking.guestCount())
                throw new BookingFailure(400, "roomId", "Phòng " + selectedRoom.code() + " chỉ phù hợp tối đa " + selectedRoom.capacity() + " khách. Vui lòng giảm số khách hoặc chọn phòng có sức chứa lớn hơn.");
            // BR-03, BR-05, BR-155; MSG60: phòng còn khách dù đã quá giờ checkout không được gán khi check-in.
            if (!bookingRepository.availableRoomsForEdit(branch.id(), effectiveStart, effectiveEnd, bookingId, true).stream()
                    .anyMatch(candidate -> candidate.id().equals(selectedRoom.id())))
                throw new BookingFailure(409, "roomId", "Phòng " + selectedRoom.code() + " chưa sẵn sàng để nhận khách. Vui lòng kiểm tra phòng hoặc sắp xếp phòng khác.");
            if (allocation != null) bookingRepository.releaseAllocation(allocation.id(), "Đổi phòng khi check-in");
            insertAllocation(branch, bookingId, selectedRoom.id(), selectedRoom.code(), effectiveStart, effectiveEnd, actorId);
            allocation = bookingRepository.currentAllocationForUpdate(bookingId);
            if (previousAllocationId != null) bookingRepository.moveActiveCharges(previousAllocationId, allocation.id());
            bookingRepository.attachUnassignedCharges(bookingId, allocation.id());
        }
        if (allocation == null || !"RESERVED".equals(allocation.state()))
            throw new BookingFailure(409, "form", "Chưa thể xác nhận kết quả nhận phòng. Vui lòng kiểm tra lại trạng thái của booking trước khi thực hiện lại.");
        // BR-05, MSG56: phòng bảo trì phải được chọn lại trước khi nhận khách.
        if ("UNDER_MAINTENANCE".equals(allocation.operatingStatus()))
            throw new BookingFailure(409, "roomId", "Phòng " + allocation.roomCode() + " đang bảo trì và chưa thể sử dụng. Vui lòng chọn phòng khác.");
        // BR-155, MSG60: phòng chưa sẵn sàng không được nhận khách.
        if (!"AVAILABLE".equals(allocation.operatingStatus()))
            throw new BookingFailure(409, "roomId", "Phòng " + allocation.roomCode() + " chưa sẵn sàng để nhận khách. Vui lòng kiểm tra phòng hoặc sắp xếp phòng khác.");

        if (bookingRepository.hasRoomOverlap(allocation.roomId(), effectiveStart, effectiveEnd, bookingId))
            throw roomConflict(allocation.roomCode());

        var giftRequirements = bookingRepository.comboGiftRequirements(bookingId, branch.id());
        List<BookingDtos.ComboGiftItem> drinks = request == null || request.drinkItems() == null ? List.of() : request.drinkItems();
        List<BookingDtos.ComboGiftItem> food = request == null || request.foodItems() == null ? List.of() : request.foodItems();
        validateGiftChoices(drinks, giftRequirements.drinkQuantity(), "đồ uống");
        validateGiftChoices(food, giftRequirements.foodQuantity(), "đồ ăn");
        foodOrderService.createComboGiftOrder(identity, bookingId, allocation.id(), drinks, food);

        // Giữ plannedStart làm giờ hẹn gốc; dời chặng phòng và plannedEnd theo giờ nhận phòng thực tế.
        boolean earlyCheckIn = now.isBefore(booking.plannedStart());

        // BOOKING-CHECKIN [lưu]: booking -> IN_HOUSE; allocation -> OCCUPIED, lưu giờ sử dụng thực tế.
        // Kiểm tra số dòng cập nhật, ghi BOOKING_CHECKED_IN rồi trả BookingDetail để FE tải lại màn hình.
        int bookingUpdated = bookingRepository.checkInBooking(bookingId, now, effectiveEnd);
        int allocationUpdated = !now.equals(booking.plannedStart())
            ? shiftAndOccupyAllocation(allocation.id(), now, effectiveStart, effectiveEnd, allocation.roomCode())
            : bookingRepository.occupyAllocation(allocation.id(), now);
        if (bookingUpdated != 1 || allocationUpdated != 1)
            throw new BookingFailure(409, "form", "Chưa thể xác nhận kết quả nhận phòng. Vui lòng kiểm tra lại trạng thái của booking trước khi thực hiện lại.");
        BigDecimal deposit = bookingRepository.depositBalance(bookingId);
        bookingRepository.event(bookingId, actorId, "BOOKING_CHECKED_IN", null, detailsMap(
            "actualCheckin", now, "roomId", allocation.roomId(), "previousRoomId", previousRoomId, "depositBalance", deposit,
            "earlyCheckIn", earlyCheckIn, "plannedStartBeforeCheckIn", booking.plannedStart(),
            "plannedEndBeforeCheckIn", booking.plannedEnd(), "plannedStartAfterCheckIn", effectiveStart,
            "plannedEndAfterCheckIn", effectiveEnd));
        return detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
    }

    // Báo giá sửa lịch từ giá combo/đơn giá đã chốt; chỉ chọn combo khác mới lấy giá cấu hình mới.
    private BookingDtos.PriceQuote editQuote(BranchScope branch, BookingRow booking, AllocationRow current, UUID requestedRoomTypeId,
                                             Instant start, Instant end, String requestedMode, UUID selectedComboId) {
        validateEditDuration(start, end);
        UUID roomTypeId = requestedRoomTypeId;
        List<ChargeRow> charges = current == null
            ? bookingRepository.charges(booking.id()).stream().filter(charge -> "ACTIVE".equals(charge.status())).toList()
            : bookingRepository.activeChargesForAllocation(current.id());
        if (charges.isEmpty()) throw new BookingFailure(409, "form", "Không tìm thấy giá đã chốt của booking");
        ChargeRow packageCharge = charges.stream()
            .filter(charge -> charge.comboId() != null || "COMBO".equals(charge.kind())).findFirst().orElse(null);
        String mode = requestedMode == null || requestedMode.isBlank()
            ? packageCharge == null ? "HOURLY" : "COMBO" : requestedMode.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("HOURLY", "COMBO").contains(mode))
            throw new BookingFailure(400, "pricingMode", "Chọn tính giờ hoặc combo");
        if (!roomTypeId.equals(booking.roomTypeId())) {
            if ("HOURLY".equals(mode)) validateHourlyRental(start, end);
            return bookingPricingService.quote(roomTypeId, branch.id(), branch.timezone(), start, end, mode,
                "COMBO".equals(mode) ? selectedComboId : null);
        }
        if ("HOURLY".equals(mode)) {
            if (selectedComboId != null) throw new BookingFailure(400, "comboId", "Booking tính giờ không có combo để sửa");
            validateHourlyRental(start, end);
            if (packageCharge != null) {
                return bookingPricingService.quote(roomTypeId, branch.id(), branch.timezone(), start, end, "HOURLY", null);
            }
            long originalMinutes = Duration.between(booking.plannedStart(), booking.plannedEnd()).toMinutes();
            long requestedMinutes = Duration.between(start, end).toMinutes();
            List<BookingDtos.ChargeLine> revised = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (ChargeRow charge : charges) {
                Map<String, Object> snapshot = new LinkedHashMap<>(readSnapshot(charge.snapshot()));
                int baseMinutes = snapshotInteger(snapshot, "confirmedDurationMinutes", (int) originalMinutes);
                BigDecimal baseAmount = snapshotDecimal(snapshot, "confirmedAmount", charge.amount());
                if (baseMinutes <= 0) throw new BookingFailure(409, "form", "Thời lượng giá gốc không hợp lệ");
                BigDecimal amount = proportional(baseAmount, requestedMinutes, baseMinutes);
                snapshot.put("confirmedDurationMinutes", baseMinutes);
                snapshot.put("confirmedAmount", baseAmount);
                snapshot.put("from", start.toString());
                snapshot.put("to", end.toString());
                revised.add(new BookingDtos.ChargeLine(charge.kind(), charge.description(),
                    charge.quantity(), charge.unitPrice(), amount, charge.priceRuleId(), null, snapshot));
                total = total.add(amount);
            }
            return new BookingDtos.PriceQuote("HOURLY", total, BigDecimal.ZERO, revised);
        }
        UUID comboId = selectedComboId == null && packageCharge != null ? packageCharge.comboId() : selectedComboId;
        if (comboId == null) throw new BookingFailure(409, "comboId", "Booking combo thiếu mã gói đã chốt");
        Map<String, Object> snapshot;
        BigDecimal packagePrice;
        BigDecimal overtimeRate;
        int packageMinutes;
        String name;
        if (packageCharge != null && comboId.equals(packageCharge.comboId())) {
            snapshot = new LinkedHashMap<>(readSnapshot(packageCharge.snapshot()));
            packageMinutes = snapshotInteger(snapshot, "durationMinutes", 0);
            packagePrice = packageCharge.unitPrice();
            overtimeRate = snapshotDecimal(snapshot, "overtimeHourlyPrice", null);
            name = packageCharge.description();
            if (packageMinutes <= 0 || packagePrice == null || overtimeRate == null)
                throw new BookingFailure(409, "comboId", "Giá combo đã chốt thiếu dữ liệu để tính lại");
        } else {
            ComboRow combo = bookingRepository.combo(comboId, branch.id());
            if (combo == null || !roomTypeId.equals(combo.roomTypeId()))
                throw new BookingFailure(400, "comboId", "Combo " + (combo == null ? "đã chọn" : combo.name()) + " không áp dụng cho hạng phòng hoặc giờ bắt đầu đã chọn. Vui lòng chọn combo phù hợp.");
            packageMinutes = combo.durationMinutes();
            BookingDtos.PriceQuote base = bookingPricingService.quote(roomTypeId, branch.id(), branch.timezone(),
                start, start.plusSeconds(packageMinutes * 60L), "COMBO", comboId);
            snapshot = new LinkedHashMap<>(base.charges().get(0).pricingSnapshot());
            packagePrice = base.expectedAmount();
            overtimeRate = combo.overtimeHourlyPrice();
            name = combo.name();
        }
        snapshot.put("from", start.toString());
        snapshot.put("to", end.toString());
        snapshot.put("durationMinutes", packageMinutes);
        snapshot.put("overtimeHourlyPrice", overtimeRate);
        List<BookingDtos.ChargeLine> revised = new ArrayList<>();
        revised.add(new BookingDtos.ChargeLine("COMBO", name, BigDecimal.ONE, packagePrice,
            packagePrice, null, comboId, snapshot));
        long extraMinutes = Math.max(0, Duration.between(start, end).toMinutes() - packageMinutes);
        BigDecimal total = packagePrice;
        if (extraMinutes > 0) {
            BigDecimal quantity = BigDecimal.valueOf(extraMinutes).divide(BigDecimal.valueOf(60), 3, RoundingMode.HALF_UP);
            BigDecimal amount = overtimeRate.multiply(BigDecimal.valueOf(extraMinutes))
                .divide(BigDecimal.valueOf(60), 0, RoundingMode.HALF_UP);
            Map<String, Object> overtimeSnapshot = new LinkedHashMap<>();
            overtimeSnapshot.put("pricingMode", "COMBO_OVERTIME");
            overtimeSnapshot.put("from", start.plusSeconds(packageMinutes * 60L).toString());
            overtimeSnapshot.put("to", end.toString());
            overtimeSnapshot.put("overtimeHourlyPrice", overtimeRate);
            overtimeSnapshot.put("comboId", comboId.toString());
            revised.add(new BookingDtos.ChargeLine("OVERTIME", "Phụ phí vượt giờ · " + name,
                quantity, overtimeRate, amount, null, null, overtimeSnapshot));
            total = total.add(amount);
        }
        return new BookingDtos.PriceQuote("COMBO", total, BigDecimal.ZERO, revised);
    }

    @Transactional
    // BR-01, BR-02, BR-03, BR-04, BR-05, BR-07, BR-127, BR-128, BR-153, BR-154, BR-234: chỉ sửa booking chưa nhận khách và kiểm tra lại tồn phòng.
    public BookingDtos.BookingDetail update(Identity identity, UUID bookingId, BookingDtos.UpdateBookingRequest request) {
        requireReceptionist(identity, "sửa booking");
        if (request == null) throw new BookingFailure(400, "form", "Dữ liệu cập nhật không hợp lệ");
        BranchScope branch = branch(identity);
        UUID actorId = identity.id();
        lockBooking(bookingId, branch.id(), "sửa booking");
        BookingRow booking = bookingRepository.booking(bookingId, branch.id());
        if (!"CONFIRMED".equals(booking.status()))
            throw new BookingFailure(409, "form", "Không thể sửa thông tin đặt phòng vì booking đã bị hủy hoặc khách đã nhận phòng.");
        Instant now = Instant.now();
        if (!booking.plannedStart().isAfter(now))
            throw new BookingFailure(409, "plannedStart", "Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.");
        AllocationRow current = bookingRepository.currentAllocationForUpdate(bookingId);
        if (current == null) {
            Instant start = request.plannedStart() == null ? booking.plannedStart() : request.plannedStart();
            Instant end = request.plannedEnd() == null ? booking.plannedEnd() : request.plannedEnd();
            validatePeriod(start, end);
            if (!start.isAfter(now)) throw new BookingFailure(400, "plannedStart", "Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.");
            UUID roomTypeId = request.roomTypeId() == null ? booking.roomTypeId() : request.roomTypeId();
            if (bookingRepository.lockRoomType(roomTypeId) == null)
                throw new BookingFailure(409, "roomTypeId", "Hạng phòng không còn hoạt động. Vui lòng chọn lại hạng phòng.");
            BookingDtos.PriceQuote quote = editQuote(branch, booking, null, roomTypeId, start, end,
                request.pricingMode(), request.comboId());
            long suitableRooms = bookingRepository.availableRooms(branch.id(), roomTypeId, start, end).stream()
                .filter(room -> room.capacity() >= booking.guestCount()).count();
            int held = bookingRepository.unassignedBookings(branch.id(), roomTypeId, start, end, bookingId);
            if (suitableRooms <= held) throw new BookingFailure(409, "roomTypeId", "Không còn phòng phù hợp thuộc hạng đã chọn trong khung giờ này. Vui lòng đổi thời gian.");
            // BR-03, BR-04, BR-05, BR-128: phòng mới gán phải đúng hạng, đủ sức chứa và không trùng lịch.
            RoomRow selectedRoom = null;
            if (request.roomId() != null) {
                selectedRoom = lockUsableRoom(request.roomId(), branch);
                if (selectedRoom == null || !selectedRoom.roomTypeId().equals(booking.roomTypeId()))
                    throw new BookingFailure(409, "roomId", "Phòng không thuộc hạng đã đặt hoặc không còn hoạt động. Vui lòng chọn phòng khác.");
                if (selectedRoom.capacity() < booking.guestCount())
                    throw new BookingFailure(400, "roomId", "Phòng " + selectedRoom.code() + " chỉ phù hợp tối đa " + selectedRoom.capacity() + " khách. Vui lòng giảm số khách hoặc chọn phòng có sức chứa lớn hơn.");
                if (bookingRepository.hasRoomOverlap(selectedRoom.id(), start, end, bookingId, false)) throw roomConflict(selectedRoom.code());
            }
            String contactName = request.contactName() == null ? booking.contactName() : required(request.contactName(), "contactName", "Tên khách", 200);
            String contactPhone = request.contactPhone() == null ? booking.contactPhone() : contactPhone(request.contactPhone());
            String note = request.note() == null ? booking.note() : nullable(request.note(), "note", 2000);
            bookingRepository.cancelPendingDepositPaymentRequests(bookingId);
            BigDecimal previousAmount = bookingRepository.activeChargeTotal(bookingId);
            bookingRepository.updateBooking(bookingId, roomTypeId, contactName, contactPhone, start, end, note);
            bookingRepository.charges(bookingId).stream().filter(charge -> "ACTIVE".equals(charge.status()))
                .forEach(charge -> bookingRepository.supersedeCharge(charge.id()));
            UUID allocationId = selectedRoom == null ? null
                : insertAllocation(branch, bookingId, selectedRoom.id(), selectedRoom.code(), start, end, actorId);
            quote.charges().forEach(charge -> bookingRepository.insertCharge(bookingId, allocationId, charge));
            UUID selectedComboId = quote.charges().stream().map(BookingDtos.ChargeLine::comboId)
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
            ComboRow selectedCombo = selectedComboId == null ? null : bookingRepository.combo(selectedComboId, branch.id());
            bookingRepository.setComboGiftQuantities(bookingId, selectedCombo == null ? 0 : selectedCombo.includedFnbQuantity(),
                selectedCombo == null ? 0 : selectedCombo.includedFoodQuantity());
            bookingRepository.event(bookingId, actorId, "BOOKING_UPDATED", null, detailsMap(
                "previousRoomTypeId", booking.roomTypeId(), "roomTypeId", roomTypeId, "roomId", request.roomId(), "previousStart", booking.plannedStart(), "startsAt", start,
                "previousEnd", booking.plannedEnd(), "endsAt", end, "previousAmount", previousAmount,
                "updatedAmount", quote.expectedAmount(), "comboId", request.comboId()));
            return detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
        }

        UUID roomTypeId = request.roomTypeId() == null ? booking.roomTypeId() : request.roomTypeId();
        if (bookingRepository.lockRoomType(roomTypeId) == null)
            throw new BookingFailure(409, "roomTypeId", "Hạng phòng không còn hoạt động. Vui lòng chọn lại hạng phòng.");
        boolean roomTypeChanged = !roomTypeId.equals(booking.roomTypeId());
        UUID roomId = request.roomId() == null ? current.roomId() : request.roomId();
        Instant start = request.plannedStart() == null ? booking.plannedStart() : request.plannedStart();
        Instant end = request.plannedEnd() == null ? booking.plannedEnd() : request.plannedEnd();
        validatePeriod(start, end);
        if (!start.isAfter(now)) throw new BookingFailure(400, "plannedStart", "Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.");
        boolean allocationChanged = roomTypeChanged || !roomId.equals(current.roomId()) || !start.equals(current.startsAt()) || !end.equals(current.endsAt());
        BookingDtos.PriceQuote quote = editQuote(branch, booking, current, roomTypeId, start, end, request.pricingMode(), request.comboId());
        List<ChargeRow> previousCharges = bookingRepository.activeChargesForAllocation(current.id());
        boolean chargesChanged = allocationChanged
            || ("COMBO".equals(quote.pricingMode()) != previousCharges.stream().anyMatch(charge -> charge.comboId() != null))
            || (request.comboId() != null
            && previousCharges.stream().noneMatch(charge -> request.comboId().equals(charge.comboId())));

        RoomRow targetRoom = null;
        // Giải phóng chặng cũ trong giao dịch để không tự tính nó là xung đột của lịch mới.
        if (allocationChanged) {
            targetRoom = roomTypeChanged ? null : lockUsableRoom(roomId, branch);
            if (roomTypeChanged) {
                long suitableRooms = bookingRepository.availableRoomsForEdit(branch.id(), start, end, bookingId).stream()
                    .filter(room -> room.roomTypeId().equals(roomTypeId))
                    .filter(room -> room.capacity() >= booking.guestCount()).count();
                int held = bookingRepository.unassignedBookings(branch.id(), roomTypeId, start, end, bookingId);
                if (suitableRooms <= held) throw new BookingFailure(409, "roomTypeId", "Không còn phòng phù hợp thuộc hạng đã chọn trong khung giờ này. Vui lòng đổi thời gian.");
            }
            if (targetRoom != null && booking.guestCount() > targetRoom.capacity())
                throw new BookingFailure(400, "roomId", "Phòng " + targetRoom.code() + " chỉ phù hợp tối đa " + targetRoom.capacity() + " khách. Vui lòng giảm số khách hoặc chọn phòng có sức chứa lớn hơn.");
            if (targetRoom != null && "COMBO".equals(quote.pricingMode()) && !targetRoom.roomTypeId().equals(roomTypeId)) {
                ComboRow combo = request.comboId() == null ? null : bookingRepository.combo(request.comboId(), branch.id());
                String comboName = combo == null ? "đã chọn" : combo.name();
                throw new BookingFailure(400, "roomId", "Combo " + comboName + " không áp dụng cho hạng phòng hoặc giờ bắt đầu đã chọn. Vui lòng chọn combo phù hợp.");
            }
            bookingRepository.releaseAllocation(current.id(), "Thay đổi lịch đặt");
            if (targetRoom != null && bookingRepository.hasRoomOverlap(roomId, start, end, bookingId, false)) throw roomConflict(targetRoom.code());
        }
        String contactName = request.contactName() == null ? booking.contactName() : required(request.contactName(), "contactName", "Tên khách", 200);
        String contactPhone = request.contactPhone() == null ? booking.contactPhone() : contactPhone(request.contactPhone());
        String note = request.note() == null ? booking.note() : nullable(request.note(), "note", 2000);
        if (chargesChanged) bookingRepository.cancelPendingDepositPaymentRequests(bookingId);
        bookingRepository.updateBooking(bookingId, roomTypeId, contactName, contactPhone, start, end, note);
        UUID allocationId = allocationChanged
            ? targetRoom == null ? null : insertAllocation(branch, bookingId, targetRoom.id(), targetRoom.code(), start, end, actorId)
            : current.id();
        BigDecimal previousAmount = bookingRepository.activeChargeTotal(bookingId);
        if (chargesChanged) {
            previousCharges.forEach(charge -> bookingRepository.supersedeCharge(charge.id()));
            quote.charges().forEach(charge -> bookingRepository.insertCharge(bookingId, allocationId, charge));
            UUID selectedComboId = quote.charges().stream().map(BookingDtos.ChargeLine::comboId)
                .filter(java.util.Objects::nonNull).findFirst().orElse(null);
            ComboRow selectedCombo = selectedComboId == null ? null : bookingRepository.combo(selectedComboId, branch.id());
            bookingRepository.setComboGiftQuantities(bookingId, selectedCombo == null ? 0 : selectedCombo.includedFnbQuantity(),
                selectedCombo == null ? 0 : selectedCombo.includedFoodQuantity());
        }
        bookingRepository.event(bookingId, actorId, "BOOKING_UPDATED", null, detailsMap(
            "previousRoomTypeId", booking.roomTypeId(), "roomTypeId", roomTypeId, "previousRoomId", current.roomId(), "roomId", targetRoom == null ? null : targetRoom.id(),
            "previousStart", booking.plannedStart(), "startsAt", start,
            "previousEnd", booking.plannedEnd(), "endsAt", end,
            "previousAmount", previousAmount, "updatedAmount", bookingRepository.activeChargeTotal(bookingId),
            "comboId", request.comboId()));
        return detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
    }

    @Transactional
    // BR-01, BR-12, BR-14, BR-15, BR-16, BR-183, BR-186, BR-187: hủy booking, giải phóng phòng nếu đã gán và xử lý cọc.
    // GCMB-FLOW: BOOKING-CANCEL [BE] — khóa booking, kiểm tra trạng thái và điều kiện hoàn/giữ cọc.
    // Nếu đủ điều kiện hoàn thì tạo yêu cầu chờ kế toán; ghi lịch sử và giải phóng phòng đã giữ trong transaction.
    public BookingDtos.CancellationResult cancel(Identity identity, UUID bookingId, BookingDtos.CancelBookingRequest request) {
        requireReceptionist(identity, "truy cập");
        BranchScope branch = branch(identity);
        UUID actorId = identity.id();
        lockBooking(bookingId, branch.id(), "hủy booking");
        BookingRow booking = bookingRepository.booking(bookingId, branch.id());
        if ("IN_HOUSE".equals(booking.status()) || "COMPLETED".equals(booking.status()))
            throw new BookingFailure(409, "form", "Không thể hủy booking này vì khách đã nhận phòng hoặc lượt sử dụng đã kết thúc.");
        if (!"CONFIRMED".equals(booking.status()) && !"DRAFT".equals(booking.status()))
            throw new BookingFailure(409, "form", "Booking hiện tại không thể hủy");
        Instant now = Instant.now();
        AllocationRow allocation = bookingRepository.currentAllocationForUpdate(bookingId);
        if (allocation != null && !"RESERVED".equals(allocation.state()))
            throw new BookingFailure(409, "form", "Booking không còn lịch giữ phòng để hủy");
        if (request == null) throw new BookingFailure(400, "form", "Vui lòng nhập thông tin hủy booking");
        foodOrderService.returnComboGiftStock(identity,bookingId);
        String reason = required(request.reason(), "reason", "Lý do hủy", 1000);
        UUID depositId = bookingRepository.lockDeposit(bookingId);
        BigDecimal deposit = bookingRepository.depositBalance(bookingId);
        long secondsUntilStart = Duration.between(now, booking.plannedStart()).getSeconds();
        // BR-14, BR-15, BR-16: khách không đến hoặc hủy muộn đều không được hoàn cọc.
        boolean eligible = !"Khách không đến".equals(reason) && secondsUntilStart >= booking.refundCutoffMinutes() * 60L;
        String outcome = deposit.signum() == 0 ? "NO_DEPOSIT" : eligible ? "REFUND_ELIGIBLE" : "NON_REFUNDABLE";
        UUID refundRequestId = null;
        // Đủ điều kiện hoàn chỉ tạo yêu cầu chờ xử lý, chưa coi là tiền đã trả cho khách.
        if (deposit.signum() > 0 && eligible) {
            if (depositId == null) throw new BookingFailure(409, "form", "Không tìm thấy tài khoản tiền cọc để tạo yêu cầu hoàn");
            String beneficiaryName = required(request.beneficiaryName(), "beneficiaryName", "Chủ tài khoản", 200);
            String bankAccount = required(request.bankAccount(), "bankAccount", "Số tài khoản", 60);
            String bankName = required(request.bankName(), "bankName", "Ngân hàng", 200);
            refundRequestId = bookingRepository.createDepositRefundRequest(branch.id(), bookingId, depositId, deposit,
                reason, beneficiaryName, bankName, bankAccount, actorId, null);
        }
        // Trong mốc không hoàn, số dư cọc được đưa vào bút toán giữ cọc.
        if (deposit.signum() > 0 && !eligible) {
            financialPeriodService.requireOpen(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")), "tịch thu tiền cọc khi hủy booking");
            bookingRepository.forfeitDeposit(bookingId, actorId, "Hủy booking trong thời hạn không hoàn cọc", "FORFEIT-CANCEL-" + bookingId);
        }
        if (allocation != null) bookingRepository.releaseAllocation(allocation.id(), "Booking đã hủy");
        bookingRepository.cancelBooking(bookingId, now, reason);
        bookingRepository.event(bookingId, actorId, "BOOKING_CANCELLED", reason, detailsMap(
            "cancelledAt", now, "depositOutcome", outcome, "depositAmount", deposit,
            "refundCutoffMinutes", booking.refundCutoffMinutes(), "releasedRoomId", allocation == null ? null : allocation.roomId(),
            "refundRequestId", refundRequestId));
        BookingDtos.BookingDetail detail = detail(branch.id(), bookingRepository.booking(bookingId, branch.id()));
        return new BookingDtos.CancellationResult(detail, outcome, deposit, now, refundRequestId);
    }

    // Bắt buộc booking thuộc chi nhánh và đang ở trạng thái sử dụng phòng.
    private BookingRow requireInHouseBooking(UUID bookingId, UUID branchId) {
        BookingRow booking = bookingRepository.booking(bookingId, branchId);
        if (booking == null) throw notFound();
        if (!"IN_HOUSE".equals(booking.status()))
            throw new BookingFailure(409, "form", "Chỉ có thể đổi phòng hoặc gia hạn khi khách đã nhận phòng và chưa trả phòng.");
        return booking;
    }

    // Chặn đổi phòng hoặc mua thêm thời gian khi đồng hồ giờ lẻ đã bắt đầu.
    private void rejectRunningMeter(UUID bookingId) {
        MeterRow meter = bookingRepository.meter(bookingId);
        if (meter != null)
            throw new BookingFailure(409, "form", "Đã có phiên tính giờ lẻ; không thể đổi phòng hoặc mua combo sau khi bắt đầu tính giờ");
    }

    // Bắt buộc tồn tại chặng phòng đang được sử dụng.
    private static void validateActiveAllocation(AllocationRow allocation) {
        if (allocation == null || !"OCCUPIED".equals(allocation.state()))
            throw new BookingFailure(409, "roomId", "Không tìm thấy chặng phòng đang được sử dụng");
    }

    // BR-05, MSG55: phân biệt phòng bảo trì để trả lý do nghiệp vụ chính xác.
    private RoomRow lockUsableRoom(UUID roomId, BranchScope branch) {
        RoomRow room = bookingRepository.lockAvailableRoom(roomId, branch.id());
        if (room != null) return room;
        RoomRow unavailable = bookingRepository.lockRoomForValidation(roomId, branch.id());
        if (unavailable != null && "UNDER_MAINTENANCE".equals(unavailable.operatingStatus()))
            throw new BookingFailure(409, "roomId", "Phòng " + unavailable.code() + " đang bảo trì và chưa thể sử dụng. Vui lòng chọn phòng khác.");
        return null;
    }

    // Kiểm tra phòng đích còn hoạt động và đủ sức chứa khách.
    private static void validateTargetRoom(RoomRow room, BookingRow booking) {
        if (room == null) throw new BookingFailure(409, "targetRoomId", "Phòng không tồn tại tại chi nhánh hoặc hiện không hoạt động");
        if (booking.guestCount() > room.capacity())
            throw new BookingFailure(400, "targetRoomId", "Phòng " + room.code() + " chỉ phù hợp tối đa " + room.capacity() + " khách. Vui lòng giảm số khách hoặc chọn phòng có sức chứa lớn hơn.");
    }

    // Chỉ nhận nguyên nhân đổi phòng được hỗ trợ để áp dụng đúng chính sách giá.
    private static String normalizeChangeCause(String cause) {
        if (cause == null || cause.isBlank()) throw new BookingFailure(400, "cause", "Vui lòng bổ sung lý do đổi phòng.");
        String value = cause.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("CUSTOMER", "BRANCH_FAULT").contains(value))
            throw new BookingFailure(400, "cause", "Lý do đổi phòng không hợp lệ");
        return value;
    }

    // Tính mốc kết thúc và báo giá cho combo hoặc 1–12 giờ gia hạn.
    private BookingDtos.ExtensionQuote extensionQuote(BranchScope branch, BookingRow booking, AllocationRow current,
                                                       BookingDtos.ExtendStayRequest request) {
        validateActiveAllocation(current);
        // BR-229: combo mua thêm bắt đầu tại mốc kết thúc hiện tại; checkout chỉ tính quá giờ sau mốc kết thúc mới.
        Instant startsAt = booking.plannedEnd();
        String mode = request.pricingMode() == null ? "" : request.pricingMode().trim().toUpperCase(Locale.ROOT);
        if (mode.isEmpty()) throw new BookingFailure(400, "pricingMode", "Vui lòng bổ sung hình thức gia hạn.");
        Instant endsAt;
        if ("COMBO".equals(mode)) {
            if (request.comboId() == null) throw new BookingFailure(400, "comboId", "Vui lòng chọn combo gia hạn");
            ComboRow combo = bookingRepository.combo(request.comboId(), branch.id());
            if (combo == null || !current.roomTypeId().equals(combo.roomTypeId()))
                throw new BookingFailure(400, "comboId", "Combo " + (combo == null ? "đã chọn" : combo.name()) + " không áp dụng cho hạng phòng hoặc giờ bắt đầu đã chọn. Vui lòng chọn combo phù hợp.");
            if (!BookingPricingService.comboAvailableAt(combo, startsAt, branch.timezone()))
                throw new BookingFailure(400, "comboId", "Combo " + combo.name() + " không áp dụng cho hạng phòng hoặc giờ bắt đầu đã chọn. Vui lòng chọn combo phù hợp.");
            endsAt = startsAt.plusSeconds(combo.durationMinutes() * 60L);
        } else if ("HOURLY".equals(mode)) {
            if (request.comboId() != null) throw new BookingFailure(400, "comboId", "Không chọn combo khi gia hạn theo giờ");
            Integer hours = request.hours();
            if (hours == null || hours < 1 || hours > 12)
                throw new BookingFailure(400, "hours", "Số giờ gia hạn phải từ 1 đến 12 giờ");
            endsAt = startsAt.plus(Duration.ofHours(hours));
        } else {
            throw new BookingFailure(400, "pricingMode", "Chọn gia hạn theo combo hoặc theo giờ");
        }
        if (!endsAt.isAfter(Instant.now()))
            throw new BookingFailure(400, "hours", "Thời lượng gia hạn phải đủ để bao phủ đến thời điểm hiện tại");
        BookingDtos.PriceQuote quote = bookingPricingService.quote(current.roomTypeId(), branch.id(), branch.timezone(), startsAt, endsAt,
            mode, request.comboId());
        return new BookingDtos.ExtensionQuote(startsAt, endsAt, quote);
    }

    // Tách phí theo từng chặng; sự cố cơ sở giữ giá cũ, yêu cầu khách dùng giá phòng mới.
    private RoomChangePlan roomChangePlan(BranchScope branch, BookingRow booking, AllocationRow current,
                                           RoomRow target, Instant changedAt, String cause) {
        List<ChargeRow> charges = bookingRepository.activeChargesForAllocation(current.id());
        if (charges.isEmpty()) throw new BookingFailure(409, "form", "Không tìm thấy khoản phí đang gắn với chặng phòng hiện tại");
        List<BookingDtos.ChargeLine> usedLines = new ArrayList<>();
        List<BookingDtos.ChargeLine> nextLines = new ArrayList<>();
        BigDecimal originalAmount = BigDecimal.ZERO;
        BigDecimal usedAmount = BigDecimal.ZERO;
        BigDecimal nextAmount = BigDecimal.ZERO;
        List<UUID> chargeIds = new ArrayList<>();
        // Snapshot phí gốc có thể ghi trước lần check-in sớm; dịch nó theo chặng phòng thực tế.
        Instant savedBaseStart = charges.stream()
            .filter(charge -> !readSnapshot(charge.snapshot()).containsKey("extensionStartsAt"))
            .map(charge -> readSnapshot(charge.snapshot()))
            .map(snapshot -> snapshotInstant(snapshot, null, "from", "startsAt"))
            .filter(value -> value != null).min(Instant::compareTo).orElse(null);
        Duration timelineShift = savedBaseStart == null ? Duration.ZERO : Duration.between(savedBaseStart, current.startsAt());

        for (ChargeRow charge : charges) {
            originalAmount = originalAmount.add(charge.amount());
            chargeIds.add(charge.id());
            Map<String, Object> sourceSnapshot = readSnapshot(charge.snapshot());
            Instant lineStart = snapshotInstant(sourceSnapshot, current.startsAt(), "extensionStartsAt", "from", "startsAt");
            Instant lineEnd = snapshotInstant(sourceSnapshot, current.endsAt(), "extensionEndsAt", "to", "endsAt");
            boolean hasSavedWindow = sourceSnapshot.containsKey("extensionStartsAt") || sourceSnapshot.containsKey("from")
                || sourceSnapshot.containsKey("startsAt") || sourceSnapshot.containsKey("extensionEndsAt")
                || sourceSnapshot.containsKey("to") || sourceSnapshot.containsKey("endsAt");
            if (hasSavedWindow && !sourceSnapshot.containsKey("extensionStartsAt")) {
                lineStart = lineStart.plus(timelineShift);
                lineEnd = lineEnd.plus(timelineShift);
            }
            boolean packageCharge = charge.comboId() != null || "COMBO".equals(sourceSnapshot.get("pricingMode"));
            if (packageCharge && !hasSavedWindow) {
                int savedDuration = snapshotInteger(sourceSnapshot, "durationMinutes", 0);
                if (savedDuration > 0) lineEnd = lineStart.plusSeconds(savedDuration * 60L);
            }
            Instant usedEnd = earlier(lineEnd, changedAt);
            long fullSeconds = Math.max(1, Duration.between(lineStart, lineEnd).getSeconds());
            long usedSeconds = Math.max(0, Duration.between(lineStart, usedEnd).getSeconds());
            BigDecimal usedSegmentAmount = usedEnd.isAfter(lineStart)
                ? proportional(charge.amount(), usedSeconds, fullSeconds) : BigDecimal.ZERO;
            if (usedEnd.isAfter(lineStart)) {
                Map<String, Object> snapshot = splitSnapshot(sourceSnapshot, lineStart, usedEnd, cause, "USED", charge.id());
                usedLines.add(new BookingDtos.ChargeLine(charge.kind(), charge.description(),
                    splitQuantity(charge.quantity(), usedSeconds, fullSeconds), charge.unitPrice(), usedSegmentAmount,
                    charge.priceRuleId(), charge.comboId(), snapshot));
                usedAmount = usedAmount.add(usedSegmentAmount);
            }

            Instant nextStart = later(lineStart, changedAt);
            if (!lineEnd.isAfter(nextStart)) continue;
            long nextSeconds = Duration.between(nextStart, lineEnd).getSeconds();
            // Lấy phần dư theo đúng số đã dùng để hai chặng cộng lại bằng chính xác phí gốc.
            BigDecimal sourceRemaining = charge.amount().subtract(usedSegmentAmount);
            // Lỗi cơ sở: giữ giá phần chưa dùng, dù phòng thay thế thuộc hạng khác.
            // BR-09: lỗi phía cơ sở giữ nguyên phí phần thời gian còn lại, không thu chênh lệch phòng.
            if ("BRANCH_FAULT".equals(cause)) {
                Map<String, Object> snapshot = splitSnapshot(sourceSnapshot, nextStart, lineEnd, cause, "NEXT", charge.id());
                nextLines.add(new BookingDtos.ChargeLine(charge.kind(), charge.description(),
                    splitQuantity(charge.quantity(), nextSeconds, fullSeconds), charge.unitPrice(), sourceRemaining,
                    charge.priceRuleId(), charge.comboId(), snapshot));
                nextAmount = nextAmount.add(sourceRemaining);
                continue;
            }

            // Khách yêu cầu: dùng combo tương đương ở phòng mới, nếu thiếu thì báo giá theo giờ.
            ComboRow sourceCombo = charge.comboId() == null ? null : bookingRepository.combo(charge.comboId(), branch.id());
            String sourceComboName = sourceCombo == null ? snapshotString(sourceSnapshot, "name") : sourceCombo.name();
            int sourceDuration = sourceCombo == null
                ? snapshotInteger(sourceSnapshot, "durationMinutes", 0) : sourceCombo.durationMinutes();
            ComboRow equivalent = packageCharge
                ? equivalentCombo(sourceComboName, sourceDuration, target.roomTypeId(), branch.id()) : null;
            if (equivalent != null) {
                int packageMinutes = snapshotInteger(sourceSnapshot, "packageDurationMinutes",
                    sourceDuration);
                BigDecimal amount = proportional(equivalent.price(), nextSeconds, Math.max(1, packageMinutes * 60L));
                BigDecimal reduction = sourceRemaining.subtract(amount);
                if (reduction.signum() > 0) {
                    // BR-217: làm tròn khoản giảm lên nghìn đồng, không để phí chặng mới âm.
                    amount = sourceRemaining.subtract(reduction.setScale(-3, RoundingMode.CEILING)).max(BigDecimal.ZERO);
                }
                Map<String, Object> snapshot = splitSnapshot(sourceSnapshot, nextStart, lineEnd, cause, "NEXT", charge.id());
                snapshot.put("pricingMode", "COMBO");
                snapshot.put("name", equivalent.name());
                snapshot.put("code", equivalent.code());
                snapshot.put("version", equivalent.version());
                snapshot.put("durationMinutes", equivalent.durationMinutes());
                snapshot.put("packageDurationMinutes", packageMinutes);
                if (charge.comboId() != null) snapshot.put("sourceComboId", charge.comboId().toString());
                nextLines.add(new BookingDtos.ChargeLine("COMBO", equivalent.name(),
                    BigDecimal.valueOf(nextSeconds).divide(BigDecimal.valueOf(3600), 3, RoundingMode.HALF_UP),
                    equivalent.price(), amount, null, equivalent.id(), snapshot));
                nextAmount = nextAmount.add(amount);
            } else {
                BookingDtos.PriceQuote hourly = bookingPricingService.quote(target.roomTypeId(), branch.id(), branch.timezone(),
                    nextStart, lineEnd, "HOURLY", null);
                for (BookingDtos.ChargeLine line : hourly.charges()) {
                    Map<String, Object> snapshot = new LinkedHashMap<>(line.pricingSnapshot());
                    snapshot.put("changeCause", cause);
                    snapshot.put("sourceChargeId", charge.id().toString());
                    snapshot.put("chargeSegment", "NEXT");
                    nextLines.add(new BookingDtos.ChargeLine(line.kind(), line.description(), line.quantity(),
                        line.unitPrice(), line.amount(), line.priceRuleId(), line.comboId(), snapshot));
                    nextAmount = nextAmount.add(line.amount());
                }
            }
        }
        return new RoomChangePlan(List.copyOf(chargeIds), List.copyOf(usedLines), List.copyOf(nextLines),
            originalAmount, usedAmount, nextAmount);
    }

    // Tìm combo tương ứng ở hạng phòng mới với cùng tên gói và thời lượng.
    private ComboRow equivalentCombo(String sourceComboName, int sourceDurationMinutes, UUID targetRoomTypeId,
                                     UUID branchId) {
        if (sourceComboName == null || sourceComboName.isBlank() || sourceDurationMinutes <= 0) return null;
        String sourceName = normalizeComboName(sourceComboName);
        return bookingRepository.combos(targetRoomTypeId, branchId).stream()
            .filter(combo -> combo.durationMinutes() == sourceDurationMinutes)
            .filter(combo -> normalizeComboName(combo.name()).equals(sourceName))
            .findFirst().orElse(null);
    }

    // Bỏ tên hạng phòng và dấu phân cách để đối chiếu combo giữa các hạng.
    private static String normalizeComboName(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT).replaceAll("queen|king|room|phòng", "")
            .replaceAll("[^a-z0-9]", "");
    }

    // Đọc bản chụp giá cũ; dữ liệu không đọc được được xem như không có trường bổ sung.
    private Map<String, Object> readSnapshot(String source) {
        try { return source == null ? new LinkedHashMap<>() : objectMapper.readValue(source, new TypeReference<>() {}); }
        catch (Exception ignored) { return new LinkedHashMap<>(); }
    }

    // Lấy mốc thời gian từ các khóa snapshot cũ và mới theo thứ tự ưu tiên.
    private static Instant snapshotInstant(Map<String, Object> snapshot, Instant fallback, String... keys) {
        for (String key : keys) {
            Object value = snapshot.get(key);
            if (value instanceof String text) {
                try { return Instant.parse(text); } catch (Exception ignored) { /* thử khóa tương thích kế tiếp */ }
            }
        }
        return fallback;
    }

    // Đọc số nguyên từ snapshot, dùng giá trị dự phòng khi thiếu hoặc sai định dạng.
    private static int snapshotInteger(Map<String, Object> snapshot, String key, int fallback) {
        Object value = snapshot.get(key);
        if (value instanceof Number number) return number.intValue();
        if (value instanceof String text) {
            try { return Integer.parseInt(text); } catch (NumberFormatException ignored) { /* dùng giá trị dự phòng */ }
        }
        return fallback;
    }

    private static BigDecimal snapshotDecimal(Map<String, Object> snapshot, String key, BigDecimal fallback) {
        Object value = snapshot.get(key);
        if (value == null) return fallback;
        try { return new BigDecimal(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    // Đọc một trường snapshot dưới dạng chuỗi nếu có.
    private static String snapshotString(Map<String, Object> snapshot, String key) {
        Object value = snapshot.get(key);
        return value == null ? null : String.valueOf(value);
    }

    // Phân bổ tiền theo số giây và làm tròn đến đơn vị đồng.
    private static BigDecimal proportional(BigDecimal amount, long partSeconds, long fullSeconds) {
        if (partSeconds <= 0) return BigDecimal.ZERO;
        return amount.multiply(BigDecimal.valueOf(partSeconds))
            .divide(BigDecimal.valueOf(Math.max(1, fullSeconds)), 0, RoundingMode.HALF_UP);
    }

    // Phân bổ số lượng theo thời gian, giữ mức tối thiểu để dòng phí hợp lệ.
    private static BigDecimal splitQuantity(BigDecimal quantity, long partSeconds, long fullSeconds) {
        BigDecimal result = quantity.multiply(BigDecimal.valueOf(partSeconds))
            .divide(BigDecimal.valueOf(Math.max(1, fullSeconds)), 3, RoundingMode.HALF_UP);
        return result.signum() > 0 ? result : new BigDecimal("0.001");
    }

    // Lưu nguồn gốc và khoảng thời gian của dòng phí sau khi tách.
    private static Map<String, Object> splitSnapshot(Map<String, Object> original, Instant start, Instant end,
                                                       String cause, String segment, UUID sourceChargeId) {
        Map<String, Object> snapshot = new LinkedHashMap<>(original);
        snapshot.put("from", start.toString());
        snapshot.put("to", end.toString());
        snapshot.put("changeCause", cause);
        snapshot.put("chargeSegment", segment);
        snapshot.put("sourceChargeId", sourceChargeId.toString());
        if ("COMBO".equals(snapshot.get("pricingMode"))) {
            snapshot.putIfAbsent("packageDurationMinutes", snapshotInteger(snapshot, "durationMinutes", 0));
        }
        return snapshot;
    }

    // Chọn mốc sớm hơn khi cắt khoảng tính phí.
    private static Instant earlier(Instant left, Instant right) { return left.isBefore(right) ? left : right; }
    // Chọn mốc muộn hơn khi cắt khoảng tính phí.
    private static Instant later(Instant left, Instant right) { return left.isAfter(right) ? left : right; }

    private record RoomChangePlan(List<UUID> chargeIds, List<BookingDtos.ChargeLine> usedCharges,
                                  List<BookingDtos.ChargeLine> nextCharges, BigDecimal originalAmount,
                                  BigDecimal usedAmount, BigDecimal nextAmount) {}

    // Ghép booking, lịch phòng, phí, cọc và đồng hồ thành phản hồi chi tiết.
    private BookingDtos.BookingDetail detail(UUID branchId, BookingRow booking) {
        if (booking == null) throw notFound();
        List<AllocationRow> allocations = bookingRepository.allocations(booking.id());
        AllocationRow latest = allocations.isEmpty() ? null : allocations.get(allocations.size() - 1);
        if ("CONFIRMED".equals(booking.status()) || "IN_HOUSE".equals(booking.status()))
            latest = allocations.stream().filter(row -> "RESERVED".equals(row.state()) || "OCCUPIED".equals(row.state()))
                .reduce((first, second) -> second).orElse(null);
        BigDecimal depositBalance = bookingRepository.depositBalance(booking.id());
        BigDecimal depositReceivedAmount = bookingRepository.depositReceivedAmount(booking.id());
        BookingDtos.BookingSummary summary = new BookingDtos.BookingSummary(booking.id(), booking.code(), booking.contactName(),
            booking.contactPhone(), booking.channel(), booking.plannedStart(), booking.plannedEnd(), booking.actualCheckin(), booking.status(),
            latest == null ? null : latest.roomId(), booking.roomTypeId(), latest == null ? null : latest.roomCode(), latest == null ? null : latest.roomName(),
            latest == null ? bookingRepository.roomTypeName(booking.roomTypeId()) : latest.roomTypeName(),
            bookingRepository.activeChargeTotal(booking.id()), depositBalance, depositReceivedAmount, booking.guestCount(),
            latest == null ? null : latest.operatingStatus());
        List<BookingDtos.AllocationView> allocationViews = allocations.stream().map(a -> new BookingDtos.AllocationView(
            a.id(), a.roomId(), a.roomCode(), a.roomName(), a.startsAt(), a.endsAt(), a.state(), a.changeReason(), a.createdAt())).toList();
        List<BookingDtos.ChargeView> chargeViews = bookingRepository.charges(booking.id()).stream().map(this::chargeView).toList();
        MeterRow meter = bookingRepository.meter(booking.id());
        return new BookingDtos.BookingDetail(summary, branchId, booking.note(), booking.createdAt(), allocationViews,
            chargeViews, new BookingDtos.DepositView(depositBalance, depositReceivedAmount,
                bookingRepository.depositForfeitedAmount(booking.id()), bookingRepository.depositCancellationOutcome(booking.id()), booking.refundCutoffMinutes(),
                bookingRepository.depositPaymentMethod(booking.id())),
            meter == null ? null : new BookingDtos.MeterView(meter.status(), meter.startedAt(), meter.billedFrom(),
                meter.reservedUntil(), meter.stoppedAt(), meter.billedMinutes(), meter.hourlyPrice(), meter.amount()));
    }

    // Chuyển dòng phí sang DTO cùng snapshot dùng để giải thích cách tính.
    private BookingDtos.ChargeView chargeView(ChargeRow charge) {
        Map<String, Object> snapshot = Map.of();
        try {
            if (charge.snapshot() != null) snapshot = objectMapper.readValue(charge.snapshot(), new TypeReference<>() {});
        } catch (Exception ignored) {
            // Bản JSON gốc vẫn ở database; cột JSONB thông thường đã bảo đảm cú pháp hợp lệ.
        }
        return new BookingDtos.ChargeView(charge.id(), charge.kind(), charge.description(), charge.quantity(),
            charge.unitPrice(), charge.amount(), charge.status(), charge.priceRuleId(), charge.comboId(), snapshot, charge.createdAt());
    }

    // BOOKING-CREATE [quyền]: kiểm tra object Identity có vai trò RECEPTIONIST và có branchId; chưa truy vấn DB.
    private static void requireReceptionist(Identity identity, String action) {
        if (identity == null || !"RECEPTIONIST".equals(identity.role()) || identity.branchId() == null)
            throw new BookingFailure(403, "form", "Bạn không có quyền " + action + " đối với booking.");
    }

    // Lấy phạm vi chi nhánh từ tài khoản, từ chối tài khoản chưa được phân công.
    // BOOKING-CREATE / BOOKING-CHECKIN [phạm vi]: truy vấn cơ sở thực tế cùng tên/múi giờ từ tài khoản.
    // Khác kiểm tra vai trò: bước này xác định dữ liệu cơ sở nào được dùng; lệnh ghi còn kiểm tra ACTIVE.
    private BranchScope branch(Identity identity) {
        BranchScope scope = bookingRepository.branchScope(identity.id());
        if (scope == null) throw new BookingFailure(403, "form", "Bạn không có quyền truy cập đối với booking.");
        return scope;
    }

    // Khóa booking theo chi nhánh trước các thay đổi cần chống thao tác đồng thời.
    private void lockBooking(UUID bookingId, UUID branchId, String actionName) {
        if (bookingRepository.lockBookingId(bookingId, branchId) == null) {
            if (bookingRepository.bookingExists(bookingId))
                throw new BookingFailure(403, "form", "Bạn không có quyền " + actionName + " đối với booking.");
            throw notFound();
        }
    }

    // Đổi lỗi ràng buộc trùng lịch từ database thành lỗi phòng bận dễ hiểu.
    private UUID insertAllocation(BranchScope branch, UUID bookingId, UUID roomId, String roomCode,
                                  Instant start, Instant end, UUID actorId) {
        try { return bookingRepository.insertAllocation(branch.id(), bookingId, roomId, start, end, actorId); }
        catch (DataIntegrityViolationException e) {
            String detail = e.getMostSpecificCause() == null ? "" : e.getMostSpecificCause().getMessage();
            if (detail != null && (detail.contains("no_room_overlap") || detail.contains("no_booking_parallel_rooms")))
                throw roomConflict(roomCode);
            throw e;
        }
    }

    // Dịch và kích hoạt chặng phòng, chuẩn hóa lỗi trùng lịch.
    private int shiftAndOccupyAllocation(UUID allocationId, Instant now, Instant startsAt, Instant endsAt, String roomCode) {
        try { return bookingRepository.shiftAndOccupyAllocation(allocationId, now, startsAt, endsAt); }
        catch (DataIntegrityViolationException e) {
            String detail = e.getMostSpecificCause() == null ? "" : e.getMostSpecificCause().getMessage();
            if (detail != null && (detail.contains("no_room_overlap") || detail.contains("no_booking_parallel_rooms")))
                throw roomConflict(roomCode);
            throw e;
        }
    }

    // Chuyển combo trong database sang lựa chọn trả cho giao diện.
    private static BookingDtos.ComboOption comboOption(ComboRow combo) {
        return new BookingDtos.ComboOption(combo.id(), combo.code(), combo.version(), combo.name(), combo.durationMinutes(),
            combo.price(), combo.depositRequired(), combo.validFrom(), combo.validTo(), combo.includedFnbQuantity(),
            combo.includedFoodQuantity());
    }

    private static void validateGiftChoices(List<BookingDtos.ComboGiftItem> choices, int expected, String label) {
        long quantity = 0;
        for (BookingDtos.ComboGiftItem choice : choices) {
            if (choice == null || choice.menuItemId() == null || choice.quantity() < 1)
                throw new BookingFailure(400,"comboGiftItems","Mỗi lựa chọn " + label + " phải có mặt hàng và số lượng nguyên dương.");
            quantity += choice.quantity();
        }
        if (quantity != expected)
            throw new BookingFailure(400,"comboGiftItems","Vui lòng chọn đúng " + expected + " " + label + " tặng kèm combo.");
    }

    // Chuẩn hóa và kiểm tra kênh tiếp nhận booking.
    // BR-233: chỉ lưu một trong năm nguồn khách của Report 3.
    private static String normalizeChannel(String channel) {
        if (channel == null || channel.isBlank()) throw new BookingFailure(400, "channel", "Vui lòng chọn nguồn khách.");
        String value = channel.trim().toUpperCase(Locale.ROOT);
        if (!CHANNELS.contains(value)) throw new BookingFailure(400, "channel", "Nguồn khách không hợp lệ.");
        return value;
    }

    // Chuẩn hóa bộ lọc trạng thái và hỗ trợ tên trạng thái từ client cũ.
    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) return null;
        String value = status.trim().toUpperCase(Locale.ROOT);
        if ("PENDING".equals(value)) value = "CONFIRMED";
        if ("CHECKED_IN".equals(value)) value = "IN_HOUSE";
        if (!STATUSES.contains(value)) throw new BookingFailure(400, "status", "Trạng thái booking không hợp lệ");
        return value;
    }

    // BR-111: kiểm tra trường bắt buộc; dùng MSG-02 và MSG-03 cho lỗi đầu vào.
    private static String required(String value, String field, String label, int max) {
        if (value == null || value.trim().isEmpty()) throw new BookingFailure(400, field, "Vui lòng bổ sung " + label.toLowerCase(Locale.ROOT) + ".");
        String trimmed = value.trim();
        if (trimmed.length() > max) throw new BookingFailure(400, field, label + " chỉ được chứa tối đa " + max + " ký tự.");
        return trimmed;
    }

    private static String contactPhone(String value) {
        String phone = required(value, "contactPhone", "Số điện thoại", 30);
        // BR-119, MSG04: cho phép chữ số và tối đa một dấu + ở đầu.
        if (!phone.matches("\\+?[0-9]+"))
            throw new BookingFailure(400, "contactPhone", "Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu.");
        return phone;
    }

    // Dùng chính sách mặc định: chuỗi rỗng được xem như không có giá trị.
    private static String nullable(String value, String field, int max) { return nullable(value, field, max, false); }
    // Chuẩn hóa trường tùy chọn, cho phép giữ chuỗi rỗng khi người dùng muốn xóa ghi chú.
    private static String nullable(String value, String field, int max, boolean allowEmpty) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return allowEmpty ? "" : null;
        if (trimmed.length() > max) {
            String label = switch (field) {
                case "note" -> "Ghi chú";
                case "paymentReference" -> "Mã giao dịch / ghi chú";
                case "reason" -> "Lý do đổi phòng";
                default -> field;
            };
            throw new BookingFailure(400, field, label + " chỉ được chứa tối đa " + max + " ký tự.");
        }
        return trimmed;
    }

    private static int validateGuestCount(RoomTypeRow roomType, Integer requestedGuests) {
        int guestCount = requestedGuests == null ? 1 : requestedGuests;
        if (guestCount < 1)
            throw new BookingFailure(400, "guestCount", "Số lượng khách phải là số nguyên lớn hơn 0.");
        if (guestCount > roomType.capacity())
            throw new BookingFailure(400, "guestCount", "Hạng phòng " + roomType.name() + " chỉ phù hợp tối đa "
                + roomType.capacity() + " khách. Vui lòng giảm số khách hoặc chọn hạng phòng khác.");
        return guestCount;
    }

    // BR-02: booking phải kết thúc sau thời điểm bắt đầu.
    private static void validatePeriod(Instant start, Instant end) {
        if (start == null) throw new BookingFailure(400, "plannedStart", "Vui lòng bổ sung thời gian bắt đầu.");
        if (end == null) throw new BookingFailure(400, "plannedEnd", "Vui lòng bổ sung thời gian kết thúc.");
        if (!end.isAfter(start)) throw new BookingFailure(400, "plannedEnd", "Thời gian kết thúc phải sau thời gian bắt đầu.");
    }

    private static void validateHourlyRental(Instant start, Instant end) {
        Duration duration = Duration.between(start, end);
        // BR-151: cho thuê dưới một giờ và giữ giới hạn tối đa 24 giờ.
        if (duration.isZero() || duration.isNegative() || duration.compareTo(Duration.ofHours(24)) > 0)
            throw new BookingFailure(400, "plannedEnd", "Thời lượng phải lớn hơn 0 và không vượt quá 24 giờ.");
    }

    private static void validateEditDuration(Instant start, Instant end) {
        long seconds = Duration.between(start, end).getSeconds();
        if (seconds < 60 || seconds > 24 * 3600 || seconds % 60 != 0)
            throw new BookingFailure(400, "plannedEnd", "Thời lượng sửa booking phải từ 1 phút đến 24 giờ và chính xác đến phút");
    }

    // BR-03, BR-04: chặn booking trùng phòng và dùng MSG-15 khi có mã phòng.
    private static BookingFailure roomConflict(String roomCode) {
        String message = roomCode == null || roomCode.isBlank()
            ? "Phòng đã có booking trùng với thời gian sử dụng đã chọn. Vui lòng chọn phòng hoặc thời gian khác."
            : "Phòng " + roomCode + " đã có booking trùng với thời gian sử dụng đã chọn. Vui lòng chọn phòng hoặc thời gian khác.";
        return new BookingFailure(409, "roomId", message);
    }

    private static BookingFailure roomConflict() { return roomConflict(null); }

    // Ẩn booking ngoài phạm vi chi nhánh dưới phản hồi không tìm thấy.
    private static BookingFailure notFound() { return new BookingFailure(404, "form", "Không tìm thấy booking trong phạm vi chi nhánh của bạn"); }

    // Tạo dữ liệu chi tiết cho sự kiện lịch sử theo cặp khóa và giá trị.
    private static Map<String, Object> detailsMap(Object... pairs) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) values.put((String) pairs[i], pairs[i + 1]);
        return values;
    }
}
