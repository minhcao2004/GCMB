package com.gcmb.backend.booking.controller;

import com.gcmb.backend.audit.service.MutationAudit;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.booking.dto.BookingDtos;
import com.gcmb.backend.booking.dto.DepositDtos;
import com.gcmb.backend.booking.service.DepositManagementService;
import com.gcmb.backend.booking.service.BookingService;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reception")
public class BookingController {
    private final BookingService bookingService;
    private final DepositManagementService depositManagementService;
    private final com.gcmb.backend.booking.service.CheckoutService checkoutService;

    // Service chịu trách nhiệm quy tắc nghiệp vụ và phạm vi chi nhánh.
    private final MutationAudit mutationAudit;
    public BookingController(BookingService bookingService, DepositManagementService depositManagementService, MutationAudit mutationAudit,
            com.gcmb.backend.booking.service.CheckoutService checkoutService) {
        this.bookingService = bookingService;
        this.depositManagementService = depositManagementService;
        this.mutationAudit = mutationAudit;
        this.checkoutService = checkoutService;
    }
    @GetMapping("/deposits")
    // GET: danh sách tiền cọc, tổng hợp và bộ lọc trong phạm vi chi nhánh lễ tân.
    public DepositDtos.DepositPage deposits(@AuthenticationPrincipal Identity identity,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String method,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return depositManagementService.list(identity, dateFrom, dateTo, status, method, search, page, size);
    }

    @GetMapping("/deposits/eligible-refund-bookings")
    // GET: các booking đã hủy còn cọc và chưa có yêu cầu hoàn đang xử lý.
    public List<DepositDtos.RefundableBooking> eligibleRefundBookings(@AuthenticationPrincipal Identity identity) {
        return depositManagementService.eligibleRefundBookings(identity);
    }

    @GetMapping("/deposits/{bookingId}")
    // GET: chi tiết và lịch sử tiền cọc của một booking trong chi nhánh hiện tại.
    public DepositDtos.DepositDetail depositDetail(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId) {
        return depositManagementService.detail(identity, bookingId);
    }

    @GetMapping("/deposits/refund-requests/{requestId}/evidence")
    // GET: lễ tân xem chứng từ của khoản hoàn đã thanh toán trong chi nhánh hiện tại.
    public ResponseEntity<byte[]> depositRefundEvidence(@AuthenticationPrincipal Identity identity,
            @PathVariable UUID requestId) {
        DepositDtos.RefundEvidenceContent evidence = depositManagementService.refundEvidence(identity, requestId);
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(evidence.mimeType()))
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                .filename(evidence.originalName(), StandardCharsets.UTF_8).build().toString())
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
            .header("X-Content-Type-Options", "nosniff")
            .body(evidence.bytes());
    }

    @PostMapping("/deposits/refund-requests")
    // POST: tạo yêu cầu chờ kế toán xử lý; lễ tân không ghi nhận đã hoàn tiền.
    public DepositDtos.RefundRequestResult createDepositRefundRequest(@AuthenticationPrincipal Identity identity,
            @RequestBody DepositDtos.CreateRefundRequest request) {
        return mutationAudit.record("REQUEST_DEPOSIT_REFUND", "BOOKING", request == null ? null : request.bookingId(),
            () -> depositManagementService.createRefundRequest(identity, request), null);
    }

    @GetMapping("/booking-options")
    // GET: trả lựa chọn hạng phòng và combo cho BookingController.create()lễ tân.
    public BookingDtos.BookingOptions options(@AuthenticationPrincipal Identity identity) {
        return bookingService.options(identity);
    }

    @GetMapping("/rooms")
    public List<BookingDtos.RoomSummary> rooms(@AuthenticationPrincipal Identity identity) {
        return bookingService.rooms(identity);
    }

    @GetMapping("/availability")
    // GET: báo phòng trống và giá cho khoảng thời gian yêu cầu.
    public BookingDtos.Availability availability(@AuthenticationPrincipal Identity identity,
            @RequestParam UUID roomTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime plannedStart,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime plannedEnd,
            @RequestParam(defaultValue = "HOURLY") String pricingMode,
            @RequestParam(required = false) UUID comboId,
            @RequestParam(required = false) Integer guestCount) {
        return bookingService.availability(identity, roomTypeId, plannedStart.toInstant(), plannedEnd.toInstant(), pricingMode, comboId, guestCount);
    }

    @GetMapping("/bookings")
    // GET: trả danh sách booking có lọc và phân trang.
    public BookingDtos.BookingPage list(@AuthenticationPrincipal Identity identity,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dateTo,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean hasDeposit,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return bookingService.list(identity, status, dateFrom, dateTo, search, hasDeposit, page, size);
    }

    @GetMapping("/bookings/{bookingId}")
    // GET: trả lịch phòng, phí và cọc của một booking.
    public BookingDtos.BookingDetail detail(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId) {
        return bookingService.detail(identity, bookingId);
    }

    @GetMapping("/bookings/{bookingId}/check-in-rooms")
    public List<BookingDtos.AvailableRoom> checkInRooms(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId) {
        return bookingService.checkInRooms(identity, bookingId);
    }

    @GetMapping("/bookings/{bookingId}/edit-options")
    // GET: trả phòng có thể chọn khi sửa booking.
    public BookingDtos.BookingEditOptions editOptions(@AuthenticationPrincipal Identity identity,
            @PathVariable UUID bookingId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime plannedStart,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime plannedEnd,
            @RequestParam(required = false) String pricingMode,
            @RequestParam(required = false) UUID comboId,
            @RequestParam(required = false) UUID roomTypeId) {
        return bookingService.editOptions(identity, bookingId, plannedStart.toInstant(), plannedEnd.toInstant(), pricingMode, comboId, roomTypeId);
    }

    @GetMapping("/bookings/{bookingId}/stay-options")
    // GET: trả dữ kiện đổi phòng và gia hạn cho booking đang sử dụng.
    public BookingDtos.StayOptions stayOptions(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId) {
        return bookingService.stayOptions(identity, bookingId);
    }

    @GetMapping("/bookings/{bookingId}/room-change-quote")
    // GET: báo khoản điều chỉnh dự kiến khi đổi phòng.
    public BookingDtos.RoomChangeQuote roomChangeQuote(@AuthenticationPrincipal Identity identity,
            @PathVariable UUID bookingId, @RequestParam UUID targetRoomId, @RequestParam String cause) {
        return bookingService.roomChangeQuote(identity, bookingId, targetRoomId, cause);
    }

    @PostMapping("/bookings/{bookingId}/change-room")
    // POST: ghi đổi phòng và trả booking đã cập nhật.
    public BookingDtos.RoomChangeResult changeRoom(@AuthenticationPrincipal Identity identity,
            @PathVariable UUID bookingId, @RequestBody BookingDtos.RoomChangeRequest request) {
        return mutationAudit.record("BOOKING_ROOM_CHANGED","BOOKING",bookingId,()->bookingService.changeRoom(identity, bookingId, request),null);
    }

    @PostMapping("/bookings/{bookingId}/extension-quote")
    // POST: báo giá gia hạn mà chưa lưu thay đổi.
    public BookingDtos.ExtensionQuote extensionQuote(@AuthenticationPrincipal Identity identity,
            @PathVariable UUID bookingId, @RequestBody BookingDtos.ExtendStayRequest request) {
        return bookingService.extensionQuote(identity, bookingId, request);
    }

    @PostMapping("/bookings/{bookingId}/extend")
    // POST: xác nhận gia hạn và khoản phí mới.
    public BookingDtos.ExtensionResult extendStay(@AuthenticationPrincipal Identity identity,
            @PathVariable UUID bookingId, @RequestBody BookingDtos.ExtendStayRequest request) {
        return mutationAudit.record("BOOKING_EXTENDED","BOOKING",bookingId,()->bookingService.extendStay(identity, bookingId, request),null);
    }

    @PostMapping("/bookings/{bookingId}/hourly-meter/start")
    // POST: bắt đầu phiên tính giờ lẻ trên máy chủ.
    public BookingDtos.BookingDetail startHourlyMeter(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId) {
        return mutationAudit.record("HOURLY_METER_STARTED","BOOKING",bookingId,()->bookingService.startHourlyMeter(identity, bookingId),null);
    }

    @PostMapping("/bookings/{bookingId}/hourly-meter/stop")
    // POST: chốt phiên giờ lẻ theo thời gian thực dùng.
    public BookingDtos.BookingDetail stopHourlyMeter(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId) {
        return mutationAudit.record("HOURLY_METER_STOPPED","BOOKING",bookingId,()->bookingService.stopHourlyMeter(identity, bookingId),null);
    }

    // GCMB-FLOW: BOOKING-CHECKIN [BE 1] — bookingId lấy từ URL, phòng và quà lấy từ CheckInRequest.
    // Gọi BookingService.checkIn và ghi audit; Spring chuyển BookingDetail kết quả thành JSON cho FE.
    @PostMapping("/bookings/{bookingId}/check-in")
    // POST: ghi nhận khách vào phòng.
    public BookingDtos.BookingDetail checkIn(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId,
            @RequestBody(required = false) BookingDtos.CheckInRequest request) {
        return mutationAudit.record("BOOKING_CHECKED_IN","BOOKING",bookingId,()->bookingService.checkIn(identity, bookingId, request),null);
    }

    @GetMapping("/bookings/{bookingId}/combo-gift-requirements")
    public BookingDtos.ComboGiftRequirements comboGiftRequirements(@AuthenticationPrincipal Identity identity,
            @PathVariable UUID bookingId) {
        return bookingService.comboGiftRequirements(identity, bookingId);
    }

    @PostMapping("/bookings/walk-in")
    public BookingDtos.BookingDetail openWalkIn(@AuthenticationPrincipal Identity identity,
            @RequestBody BookingDtos.WalkInRequest request) {
        return mutationAudit.record("WALK_IN_CHECKED_IN", "BOOKING", null,
            () -> bookingService.openWalkIn(identity, request), result -> result.booking().id());
    }

    // GCMB-FLOW: BOOKING-CREATE [BE 1] — JSON FE thành CreateBookingRequest; Identity lấy từ phiên đăng nhập.
    // Service trả BookingDetail; nhánh cọc chuyển khoản xác nhận thêm rồi đọc lại chi tiết trước khi trả JSON.
    // mutationAudit ghi thay đổi trong giao dịch; service return chưa đồng nghĩa toàn bộ request đã hoàn tất.
    @PostMapping("/bookings")
    @org.springframework.transaction.annotation.Transactional
    // POST: tạo booking và các khoản thu đã xác nhận.
    public BookingDtos.BookingDetail create(@AuthenticationPrincipal Identity identity,
            @RequestBody BookingDtos.CreateBookingRequest request) {
        return mutationAudit.record("BOOKING_CREATED","BOOKING",null,()-> {
            var created = bookingService.create(identity, request);
            if (request.depositAmount() != null && request.depositAmount().signum() > 0 &&
                    "BANK_TRANSFER".equalsIgnoreCase(request.paymentMethod())) {
                checkoutService.confirmDeposit(identity, created.booking().id(),
                    request.paymentReference(), request.depositAmount());
                return bookingService.detail(identity, created.booking().id());
            }
            return created;
        }, result->result.booking().id());
    }

    @PatchMapping("/bookings/{bookingId}")
    // PATCH: sửa booking chưa bắt đầu.
    public BookingDtos.BookingDetail update(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId,
            @RequestBody BookingDtos.UpdateBookingRequest request) {
        return mutationAudit.record("BOOKING_UPDATED","BOOKING",bookingId,()->bookingService.update(identity, bookingId, request),null);
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    // POST: hủy booking và xử lý số dư cọc.
    public BookingDtos.CancellationResult cancel(@AuthenticationPrincipal Identity identity, @PathVariable UUID bookingId,
            @RequestBody(required = false) BookingDtos.CancelBookingRequest request) {
        return mutationAudit.record("BOOKING_CANCELLED","BOOKING",bookingId,()->bookingService.cancel(identity, bookingId, request),null);
    }

}
