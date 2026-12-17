package com.gcmb.backend.inventory.controller;

import com.gcmb.backend.audit.service.MutationAudit;
import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.ActiveBooking;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.ConfirmRequest;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.ComboGiftOption;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.OrderView;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.OrderRoom;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.ServiceStatusCommand;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.ServingEmployee;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.StaffOrderRequest;
import com.gcmb.backend.inventory.dto.MenuItemDtos.PublicMenuItemView;
import com.gcmb.backend.inventory.service.FoodOrderService;
import java.util.List;
import java.util.UUID;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reception/orders")
public class ReceptionOrderController {
    private final FoodOrderService foodOrderService;
    private final MutationAudit mutationAudit;

    public ReceptionOrderController(FoodOrderService foodOrderService, MutationAudit mutationAudit) {
        this.foodOrderService = foodOrderService;
        this.mutationAudit = mutationAudit;
    }

    @GetMapping
    public List<OrderView> list(@AuthenticationPrincipal Identity actor,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) UUID roomId) {
        return foodOrderService.list(actor, status, date, roomId);
    }

    @GetMapping("/rooms")
    public List<OrderRoom> rooms(@AuthenticationPrincipal Identity actor) {
        return foodOrderService.rooms(actor);
    }

    @GetMapping("/active-bookings")
    public List<ActiveBooking> activeBookings(@AuthenticationPrincipal Identity actor) {
        return foodOrderService.activeBookings(actor);
    }

    @GetMapping("/serving-employees")
    public List<ServingEmployee> servingEmployees(@AuthenticationPrincipal Identity actor) {
        return foodOrderService.servingEmployees(actor);
    }

    @GetMapping("/menu")
    public List<PublicMenuItemView> menu(@AuthenticationPrincipal Identity actor) {
        return foodOrderService.receptionMenu(actor);
    }

    @GetMapping("/combo-gift-menu")
    public List<ComboGiftOption> comboGiftMenu(@AuthenticationPrincipal Identity actor) {
        return foodOrderService.comboGiftMenu(actor);
    }

    @PostMapping
    // GCMB-FLOW: ORDER-STAFF [BE 1] — Identity từ phiên lễ tân, body StaffOrderRequest -> FoodOrderService.addItems.
    public OrderView addItems(@AuthenticationPrincipal Identity actor, @RequestBody StaffOrderRequest request) {
        return mutationAudit.record("ADD_FB_ORDER_ITEMS", "FB_ORDER", null,
            () -> foodOrderService.addItems(actor, request), OrderView::id);
    }

    @PostMapping("/{orderId}/confirm")
    // GCMB-FLOW: ORDER-QR [BE xác nhận] — lễ tân duyệt yêu cầu khách bằng FoodOrderService.confirmRequest, kèm audit.
    public OrderView confirm(@AuthenticationPrincipal Identity actor, @PathVariable UUID orderId,
            @RequestBody ConfirmRequest request) {
        return mutationAudit.record("CONFIRM_FB_ORDER", "FB_ORDER", orderId,
            () -> foodOrderService.confirmRequest(actor, orderId, request), null);
    }

    @PostMapping("/{orderId}/reject")
    public OrderView reject(@AuthenticationPrincipal Identity actor, @PathVariable UUID orderId) {
        return mutationAudit.record("REJECT_FB_ORDER", "FB_ORDER", orderId,
            () -> foodOrderService.rejectRequest(actor, orderId), null);
    }

    @PutMapping("/{orderId}/service-status")
    public OrderView serviceStatus(@AuthenticationPrincipal Identity actor, @PathVariable UUID orderId,
            @RequestBody ServiceStatusCommand command) {
        return mutationAudit.record("UPDATE_FB_ORDER_SERVICE_STATUS", "FB_ORDER", orderId,
            () -> foodOrderService.updateServiceStatus(actor, orderId, command), null);
    }
}
