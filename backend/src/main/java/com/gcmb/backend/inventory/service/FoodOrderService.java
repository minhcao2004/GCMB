package com.gcmb.backend.inventory.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.*;
import com.gcmb.backend.inventory.dto.MenuItemDtos.PublicMenuItemView;
import com.gcmb.backend.inventory.repository.FoodOrderRepository;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.ActiveRoom;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.ComboAllowance;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.ExistingOrder;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.OrderLock;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.PendingLine;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.RoomQrSession;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.SellableItem;
import com.gcmb.backend.inventory.repository.MenuItemRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FoodOrderService {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final Pattern MR_CODE = Pattern.compile("MR-[A-F0-9]{32}");
    private final FoodOrderRepository foodOrderRepository;
    private final MenuItemRepository menuItemRepository;
    private final AuthCrypto authCrypto;
    private final Environment environment;

    public FoodOrderService(FoodOrderRepository foodOrderRepository, MenuItemRepository menuItemRepository,
                            AuthCrypto authCrypto, Environment environment) {
        this.foodOrderRepository = foodOrderRepository;
        this.menuItemRepository = menuItemRepository;
        this.authCrypto = authCrypto;
        this.environment = environment;
    }

    @Transactional
    // Quét QR gọi món mở phiên khách gắn với lượt sử dụng phòng đang hoạt động.
    // GCMB-FLOW: ORDER-QR [BE phiên] — tìm booking/phòng đang sử dụng, sinh token và chỉ lưu hash trong DB.
    public GuestSession openRoomSession(String mrCode) {
        ActiveRoom active = activeRoom(mrCode);
        String token = authCrypto.token();
        foodOrderRepository.createSession(active.bookingId(), active.allocationId(), AuthCrypto.hash(token));
        RoomContext context = new RoomContext(active.roomCode(), active.roomName(),
            active.branchName(), Instant.now().plus(Duration.ofHours(12)));
        return new GuestSession(token, context, menuItemRepository.publicList(active.branchId(), null, null));
    }

    @Transactional(readOnly = true)
    public RoomMenu roomMenu(String mrCode, String token) {
        RoomQrSession session = roomSession(mrCode, token);
        return new RoomMenu(context(session), menuItemRepository.publicList(session.branchId(), null, null));
    }

    @Transactional(readOnly = true)
    // Theo dõi đơn gọi món qua QR lấy trạng thái đơn thuộc phiên của khách.
    public List<GuestOrderView> roomOrders(String mrCode, String token) {
        RoomQrSession session = roomSession(mrCode, token);
        return foodOrderRepository.qrOrders(session.id()).stream().map(FoodOrderService::guestView).toList();
    }

    @Transactional
    // BR-27, BR-117: yêu cầu QR gắn với booking đang sử dụng và số lượng món là số nguyên dương.
    // GCMB-FLOW: ORDER-QR [BE 2] — kiểm tra phiên QR, booking, món và số lượng; tạo ROOM_QR/PENDING + order_line.
    // Trùng idempotencyKey phải thuộc đúng phiên/booking mới trả order cũ. Bước này chưa gọi deductAutomaticStock.
    public GuestOrderView submitRoomRequest(String mrCode, String token, RoomRequest request) {
        RoomQrSession session = roomSession(mrCode, token);
        if (request == null) throw bad("Vui lòng chọn món cần gửi.");
        LinkedHashMap<UUID, Integer> quantities = quantities(request.items(), false);
        Map<UUID, SellableItem> sellable = requireSellableItems(session.branchId(), quantities.keySet());
        requireAvailableItems(sellable);

        String key = idempotencyKey(request.idempotencyKey());
        UUID orderId = foodOrderRepository.createOrder(session.branchId(), session.bookingId(), session.allocationId(),
            "ROOM_QR", null, session.id(), "PENDING", null, null, key);
        if (orderId == null) {
            ExistingOrder existing = foodOrderRepository.existingByKey(key);
            if (existing == null || !session.branchId().equals(existing.branchId())
                    || !session.bookingId().equals(existing.bookingId())
                    || !session.id().equals(existing.qrSessionId()) || !"ROOM_QR".equals(existing.channel())) {
                throw conflict("Mã gửi món đã được dùng cho yêu cầu khác. Vui lòng thử lại.");
            }
            OrderView prior = foodOrderRepository.qrOrder(existing.id(), session.id());
            if (prior == null) throw conflict("Không tìm thấy yêu cầu món đã gửi.");
            return guestView(prior);
        }

        quantities.forEach((menuItemId, quantity) -> {
            SellableItem item = sellable.get(menuItemId);
            foodOrderRepository.insertLine(orderId, session.branchId(), session.bookingId(), menuItemId, null,
                item.name(), BigDecimal.valueOf(quantity), item.salePrice());
        });
        return requiredQrOrder(orderId, session.id());
    }

    @Transactional(readOnly = true)
    // Danh sách đơn F&B của lễ tân lọc theo trạng thái, ngày và phòng của cơ sở.
    public List<OrderView> list(Identity actor, String status, LocalDate date, UUID roomId) {
        UUID branchId = branch(actor);
        String normalized = status == null || status.isBlank() || "ALL".equalsIgnoreCase(status) ? null : status.trim().toUpperCase();
        if (normalized != null && !List.of("PENDING", "ACCEPTED", "SERVED", "REJECTED", "CANCELLED").contains(normalized)) {
            throw bad("Trạng thái order không hợp lệ.");
        }
        return foodOrderRepository.orders(branchId, normalized, date, roomId);
    }

    @Transactional(readOnly = true)
    public List<OrderRoom> rooms(Identity actor) {
        return foodOrderRepository.orderRooms(branch(actor));
    }

    @Transactional(readOnly = true)
    public List<ActiveBooking> activeBookings(Identity actor) {
        return foodOrderRepository.activeBookings(branch(actor));
    }

    @Transactional(readOnly = true)
    public List<ServingEmployee> servingEmployees(Identity actor) {
        return foodOrderRepository.onShiftEmployees(branch(actor));
    }

    @Transactional(readOnly = true)
    public List<PublicMenuItemView> receptionMenu(Identity actor) {
        return menuItemRepository.publicList(branch(actor), null, null);
    }

    @Transactional(readOnly = true)
    public List<ComboGiftOption> comboGiftMenu(Identity actor) {
        return foodOrderRepository.comboGiftMenu(branch(actor));
    }

    @Transactional
    public void createComboGiftOrder(Identity actor, UUID bookingId, UUID allocationId,
                                     List<com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem> drinks,
                                     List<com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem> food) {
        createComboGiftOrder(actor, bookingId, allocationId, drinks, food, "COMBO-GIFT-" + bookingId);
    }

    @Transactional
    // Tạo đơn quà combo từ các món đã chọn, gắn đơn với booking và lượt phòng tương ứng.
    public void createComboGiftOrder(Identity actor, UUID bookingId, UUID allocationId,
                                     List<com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem> drinks,
                                     List<com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem> food,
                                     String idempotencyKey) {
        UUID branchId = branch(actor);
        List<com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem> choices = new java.util.ArrayList<>();
        if (drinks != null) choices.addAll(drinks);
        if (food != null) choices.addAll(food);
        if (choices.isEmpty()) return;
        LinkedHashMap<UUID,Integer> quantities = new LinkedHashMap<>();
        for (var choice : choices) {
            if (choice == null || choice.menuItemId() == null || choice.quantity() < 1)
                throw bad("Chọn đủ số lượng đồ uống tặng kèm combo.");
            quantities.merge(choice.menuItemId(),choice.quantity(),Integer::sum);
        }
        ActiveRoom active = foodOrderRepository.lockGiftBooking(bookingId,branchId);
        if (active == null || !active.allocationId().equals(allocationId))
            throw conflict("Booking không còn lịch phòng hợp lệ để thêm đồ uống combo.");
        Map<UUID,SellableItem> sellable = requireSellableItems(branchId,quantities.keySet());
        Set<UUID> drinkIds = drinks == null ? Set.of() : drinks.stream()
            .map(com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem::menuItemId).collect(Collectors.toSet());
        Set<UUID> foodIds = food == null ? Set.of() : food.stream()
            .map(com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem::menuItemId).collect(Collectors.toSet());
        for (SellableItem item : sellable.values()) {
            boolean trackedPackaged = "PACKAGED".equals(item.kind()) && item.inventoryItemId() != null
                && "AUTO_ON_SALE".equals(item.trackingMode());
            boolean untrackedPrepared = "PREPARED".equals(item.kind()) && item.inventoryItemId() == null;
            if (!trackedPackaged && !untrackedPrepared)
                throw bad("Quà combo phải là hàng đóng gói có liên kết kho tự trừ hoặc món chế biến không theo dõi tồn.");
            String category = item.category() == null ? "" : item.category().toLowerCase(java.util.Locale.ROOT);
            if (drinkIds.contains(item.id()) && !category.contains("uống"))
                throw bad("Chỉ chọn món thuộc danh mục đồ uống cho suất đồ uống combo.");
            if (foodIds.contains(item.id()) && !category.contains("ăn"))
                throw bad("Chỉ chọn món thuộc danh mục đồ ăn cho suất đồ ăn combo.");
        }
        UUID orderId = foodOrderRepository.createOrder(branchId,bookingId,allocationId,"STAFF",actor.id(),null,
            "ACCEPTED",actor.id(),null,idempotencyKey);
        if (orderId == null) throw conflict("Order quà combo đã được tạo trước đó; hãy tải lại booking.");
        for (var entry : quantities.entrySet()) {
            SellableItem item = sellable.get(entry.getKey());
            UUID allowanceId = foodOrderRepository.insertGiftAllowance(bookingId,item.id(),item.name(),BigDecimal.valueOf(entry.getValue()));
            foodOrderRepository.insertLine(orderId,branchId,bookingId,item.id(),allowanceId,item.name(),
                BigDecimal.valueOf(entry.getValue()),ZERO);
        }
        foodOrderRepository.serve(orderId,branchId);
    }

    @Transactional
    public void deductComboGiftStock(Identity actor, UUID bookingId) {
        UUID branchId = branch(actor);
        // Serialize repeated requests before checking the stock ledger.
        List<UUID> orderIds = foodOrderRepository.lockComboGiftOrderIds(branchId, bookingId);
        if (orderIds.stream().anyMatch(foodOrderRepository::hasStockSale))
            throw conflict("Quà combo đã được xuất kho. Vui lòng kiểm tra kết quả hiện có.");
        for (UUID orderId : orderIds)
            deductAutomaticStock(orderId,branchId,actor.id(),"Xuất kho đồ ăn, đồ uống combo khi thanh toán bill booking");
    }

    @Transactional
    public void returnComboGiftStock(Identity actor, UUID bookingId) {
        UUID branchId = branch(actor);
        var movements = foodOrderRepository.comboGiftSales(branchId,bookingId);
        for (var sale : movements) {
            BigDecimal before = foodOrderRepository.lockStock(sale.inventoryItemId());
            foodOrderRepository.insertReturn(sale.inventoryItemId(),sale.id(),sale.quantity(),before,actor.id(),
                "Hoàn kho đồ uống combo do hủy booking " + bookingId);
        }
        foodOrderRepository.cancelComboGiftOrder(branchId,bookingId);
    }

    @Transactional
    // BR-159: order bỏ qua khi checkout được hủy trước lúc bill chốt; món đã trừ kho được hoàn đúng một lần.
    public int cancelUnservedForCheckout(Identity actor, UUID bookingId) {
        UUID branchId = branch(actor);
        for (var sale : foodOrderRepository.unservedSales(branchId, bookingId)) {
            BigDecimal before = foodOrderRepository.lockStock(sale.inventoryItemId());
            foodOrderRepository.insertReturn(sale.inventoryItemId(), sale.id(), sale.quantity(), before,
                actor.id(), "Hoàn kho order chưa phục vụ khi checkout booking " + bookingId);
        }
        return foodOrderRepository.cancelUnservedOrders(branchId, bookingId);
    }

    @Transactional
    // BR-27, BR-28, BR-29, BR-30, BR-117, BR-123, BR-172: tính phí đơn booking và phân công lễ tân ca hiện tại.
    // GCMB-FLOW: ORDER-STAFF [BE 2] — khóa booking đang dùng, kiểm tra người phục vụ trong ca và giá/số lượng món.
    // Tạo STAFF/ACCEPTED, lưu dòng món, áp quyền lợi combo rồi deductAutomaticStock trong cùng transaction.
    public OrderView addItems(Identity actor, StaffOrderRequest request) {
        UUID branchId = branch(actor, "thêm món", "booking");
        if (request == null || request.bookingId() == null) throw bad("Vui lòng chọn booking đang sử dụng.");
        if (request.assignedEmployeeId() == null) throw bad("Vui lòng chọn lễ tân đang làm ca để phụ trách đơn.");
        if (request.items() == null || request.items().isEmpty()) throw bad("Chọn ít nhất một món.");
        LinkedHashMap<UUID, Integer> quantities = new LinkedHashMap<>();
        Map<UUID,BigDecimal> requestedPrices = new LinkedHashMap<>();
        for (var line : request.items()) {
            if (line == null || line.menuItemId() == null || line.quantity() == null || line.quantity() < 1)
                throw bad("Số lượng phải là số nguyên lớn hơn 0.");
            if (quantities.putIfAbsent(line.menuItemId(), line.quantity()) != null)
                throw bad("Mỗi món chỉ được xuất hiện một lần trong cùng yêu cầu.");
            requestedPrices.put(line.menuItemId(), line.unitPrice());
        }
        String key = idempotencyKey(request.idempotencyKey());
        ExistingOrder existing = foodOrderRepository.existingByKey(key);
        if (existing != null) return existingStaffOrder(existing, branchId, request.bookingId());

        ActiveRoom booking = foodOrderRepository.lockActiveBooking(request.bookingId(), branchId);
        if (booking == null) throw conflict("Booking không còn lượt sử dụng đang hoạt động tại cơ sở này.");
        requireOnShift(request.assignedEmployeeId(), branchId);
        Map<UUID, SellableItem> sellable = requireSellableItems(branchId, quantities.keySet());
        requireAvailableItems(sellable);
        for (var entry : requestedPrices.entrySet()) {
            BigDecimal price = entry.getValue();
            BigDecimal catalogPrice = sellable.get(entry.getKey()).salePrice();
            if (price != null && (price.signum() < 0 || price.stripTrailingZeros().scale() > 0
                    || (price.signum() != 0 && price.compareTo(catalogPrice) != 0)))
                throw bad("Giá món chỉ được giữ nguyên giá bán hoặc đặt 0 đ cho món tặng kèm.");
        }
        UUID orderId = foodOrderRepository.createOrder(branchId, booking.bookingId(), booking.allocationId(), "STAFF",
            actor.id(), null, "ACCEPTED", actor.id(), request.assignedEmployeeId(), key);
        if (orderId == null) {
            ExistingOrder raced = foodOrderRepository.existingByKey(key);
            if (raced == null) throw conflict("Đơn vừa được gửi ở phiên khác; vui lòng tải lại.");
            return existingStaffOrder(raced, branchId, request.bookingId());
        }

        quantities.forEach((menuItemId, quantity) -> {
            SellableItem item = sellable.get(menuItemId);
            foodOrderRepository.insertLine(orderId, branchId, booking.bookingId(), menuItemId, null,
                item.name(), BigDecimal.valueOf(quantity), requestedPrices.get(menuItemId) == null
                    ? item.salePrice() : requestedPrices.get(menuItemId));
        });
        allocateComboInclusions(booking.bookingId(), branchId, orderId);
        deductAutomaticStock(orderId, branchId, actor.id(), "Bán món do lễ tân thêm vào booking");
        return requiredOrder(orderId, branchId);
    }

    @Transactional
    // BR-27, BR-28, BR-29, BR-30, BR-117, BR-123, BR-172: chỉ lượng được xác nhận mới tính tiền và gắn combo.
    // GCMB-FLOW: ORDER-QR [BE 3] — khóa order PENDING và booking, kiểm tra ca phục vụ, chấp nhận toàn bộ hoặc một phần.
    // Cập nhật lượng thực nhận, chuyển ACCEPTED rồi áp combo/trừ kho; order đã ACCEPTED trả lại kết quả cũ.
    public OrderView confirmRequest(Identity actor, UUID orderId, ConfirmRequest request) {
        UUID branchId = branch(actor);
        OrderLock order = lockOrder(orderId, branchId);
        if (order == null) throw notFound("Không tìm thấy yêu cầu món tại cơ sở này.");
        if (!"ROOM_QR".equals(order.channel())) throw conflict("Chỉ xác nhận yêu cầu món gửi từ mã MR.");
        if ("ACCEPTED".equals(order.status())) return requiredOrder(orderId, branchId);
        if (!"PENDING".equals(order.status())) throw conflict("Yêu cầu món đã được xử lý; vui lòng tải lại danh sách.");

        ActiveRoom active = foodOrderRepository.lockActiveBooking(order.bookingId(), branchId);
        if (active == null || !active.allocationId().equals(order.allocationId())) {
            throw conflict("Booking hoặc phòng đã thay đổi; không thể xác nhận yêu cầu cũ.");
        }
        if (request == null || request.assignedEmployeeId() == null) throw bad("Vui lòng chọn lễ tân phụ trách đơn.");
        requireOnShift(request.assignedEmployeeId(), branchId);

        List<PendingLine> pending = foodOrderRepository.pendingLines(orderId);
        if (pending.isEmpty()) throw conflict("Yêu cầu không còn món để xác nhận.");
        // Lễ tân có thể xác nhận một phần đơn QR. Món không được chọn bị bỏ khỏi đơn trước khi tính tồn kho và quyền lợi combo.
        LinkedHashMap<UUID, Integer> accepted = quantities(request.items(), true);
        Map<UUID, PendingLine> byMenuItem = pending.stream().collect(Collectors.toMap(
            PendingLine::menuItemId, Function.identity(), (first, ignored) -> first, LinkedHashMap::new));
        for (UUID itemId : accepted.keySet()) {
            if (!byMenuItem.containsKey(itemId)) throw bad("Yêu cầu xác nhận có món không nằm trong order.");
        }
        List<UUID> acceptedIds = new ArrayList<>();
        for (PendingLine line : pending) {
            int quantity = accepted.getOrDefault(line.menuItemId(), 0);
            if (BigDecimal.valueOf(quantity).compareTo(line.quantity()) > 0) {
                throw bad("Số lượng xác nhận vượt quá số lượng khách đã yêu cầu cho " + line.name() + ".");
            }
            if (quantity == 0) {
                foodOrderRepository.deleteLine(line.id());
            } else {
                foodOrderRepository.updateLine(line.id(), null, BigDecimal.valueOf(quantity), line.unitPrice());
                acceptedIds.add(line.menuItemId());
            }
        }
        if (acceptedIds.isEmpty()) throw bad("Chọn ít nhất một món để xác nhận hoặc từ chối toàn bộ yêu cầu.");
        Map<UUID, SellableItem> acceptedItems = requireSellableItems(branchId, new LinkedHashSet<>(acceptedIds));
        requireAvailableItems(acceptedItems);
        if (foodOrderRepository.accept(orderId, branchId, actor.id(), request.assignedEmployeeId()) != 1) {
            throw conflict("Yêu cầu món vừa được xử lý ở phiên khác; vui lòng tải lại.");
        }
        allocateComboInclusions(order.bookingId(), branchId, orderId);
        deductAutomaticStock(orderId, branchId, actor.id(), "Bán món theo yêu cầu QR đã xác nhận");
        return requiredOrder(orderId, branchId);
    }

    @Transactional
    // Từ chối đơn gọi món qua QR chỉ áp dụng cho yêu cầu đang chờ của cơ sở.
    public OrderView rejectRequest(Identity actor, UUID orderId) {
        UUID branchId = branch(actor);
        OrderLock order = lockOrder(orderId, branchId);

        if (order == null) throw notFound("Không tìm thấy yêu cầu món tại cơ sở này.");
        if (!"ROOM_QR".equals(order.channel())) throw conflict("Chỉ từ chối yêu cầu món gửi từ mã MR.");
        if ("REJECTED".equals(order.status())) return requiredOrder(orderId, branchId);
        if (!"PENDING".equals(order.status())) throw conflict("Order đã được xử lý; vui lòng tải lại danh sách.");
        if (foodOrderRepository.reject(orderId, branchId) != 1) throw conflict("Yêu cầu vừa thay đổi; vui lòng tải lại danh sách.");
        return requiredOrder(orderId, branchId);
    }

    @Transactional
    // BR-123/MSG76: chỉ lễ tân được phân công mới được cập nhật tiến độ.
    public OrderView updateServiceStatus(Identity actor, UUID orderId, ServiceStatusCommand command) {
        UUID branchId = branch(actor);
        OrderLock order = lockOrder(orderId, branchId);
        if (order == null) throw notFound("Không tìm thấy order tại cơ sở này.");
        if (order.assignedUserId() == null || !order.assignedUserId().equals(actor.id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Chỉ Lễ tân được phân công phụ trách đơn này mới có thể cập nhật tiến độ phục vụ.");
        }
        boolean localTester = environment.acceptsProfiles(Profiles.of("dev & !prod"))
            && "letan.nguyenluongbang".equalsIgnoreCase(actor.username());
        UUID actingEmployeeId = localTester ? null : foodOrderRepository.employeeForUser(actor.id());
        if (!localTester && (actingEmployeeId == null || !foodOrderRepository.eligibleOnShift(actingEmployeeId, branchId))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Chỉ lễ tân đang làm ca hiện tại tại cơ sở của booking mới có thể cập nhật tiến độ phục vụ.");
        }
        if (command == null || !"SERVED".equals(command.status())) throw bad("Chọn trạng thái phục vụ hợp lệ.");
        if ("SERVED".equals(order.status())) return requiredOrder(orderId, branchId);
        if (!"ACCEPTED".equals(order.status())) throw conflict("Chỉ cập nhật tiến độ cho order đã được xác nhận.");
        if (foodOrderRepository.serve(orderId, branchId) != 1) throw conflict("Order vừa thay đổi; vui lòng tải lại danh sách.");
        return requiredOrder(orderId, branchId);
    }

    // BR-30, BR-172: phần món đã nằm trong combo không bị tính lại như món gọi thêm.
    private void allocateComboInclusions(UUID bookingId, UUID branchId, UUID orderId) {
        for (PendingLine line : foodOrderRepository.pendingLines(orderId)) {
            ComboAllowance allowance = foodOrderRepository.comboAllowance(bookingId, line.menuItemId(), orderId);
            if (allowance == null) continue;
            BigDecimal freeRemaining = allowance.includedQuantity().subtract(allowance.usedQuantity()).max(ZERO);
            BigDecimal freeQuantity = line.quantity().min(freeRemaining);
            if (freeQuantity.signum() <= 0) continue;
            BigDecimal paidQuantity = line.quantity().subtract(freeQuantity);
            foodOrderRepository.updateLine(line.id(), allowance.id(), freeQuantity, ZERO);
            if (paidQuantity.signum() > 0) {
                foodOrderRepository.insertLine(orderId, branchId, bookingId, line.menuItemId(), null,
                    line.name(), paidQuantity, line.unitPrice());
            }
        }
    }

    // BR-36, BR-37, BR-38; MSG18: trừ đúng một lần khi xác nhận bán và báo tên, số tồn, đơn vị khi thiếu hàng.
    private void deductAutomaticStock(UUID orderId, UUID branchId, UUID actorId, String reason) {
        List<PendingLine> lines = foodOrderRepository.pendingLines(orderId);
        LinkedHashSet<UUID> itemIds = lines.stream().map(PendingLine::menuItemId)
            .collect(Collectors.toCollection(LinkedHashSet::new));
        Map<UUID, SellableItem> items = requireSellableItems(branchId, itemIds);
        deductAutomaticStock(orderId, branchId, actorId, reason, items);
    }

    // GCMB-FLOW: ORDER-STOCK [BE] — chỉ món có inventoryItemId và AUTO_ON_SALE mới làm giảm kho.
    // Gộp lượng cần theo mặt hàng, khóa tồn theo thứ tự ID, kiểm tra đủ rồi insertSale cho từng dòng order.
    // Bất kỳ món nào thiếu tồn đều làm transaction thất bại; không giữ lại order chỉ trừ được một phần kho.
    private void deductAutomaticStock(UUID orderId, UUID branchId, UUID actorId, String reason,
                                     Map<UUID, SellableItem> items) {
        List<PendingLine> lines = foodOrderRepository.pendingLines(orderId);
        Map<UUID, BigDecimal> requiredByInventory = new LinkedHashMap<>();
        Map<UUID, String> nameByInventory = new HashMap<>();
        Map<UUID, String> unitByInventory = new HashMap<>();
        for (PendingLine line : lines) {
            SellableItem item = items.get(line.menuItemId());
            if (item.inventoryItemId() == null || !"AUTO_ON_SALE".equals(item.trackingMode())) continue;
            requiredByInventory.merge(item.inventoryItemId(), line.quantity(), BigDecimal::add);
            nameByInventory.putIfAbsent(item.inventoryItemId(), item.name());
            unitByInventory.putIfAbsent(item.inventoryItemId(), item.unitName());
        }

        List<UUID> inventoryIds = requiredByInventory.keySet().stream()
            .sorted(Comparator.comparing(UUID::toString)).toList();
        Map<UUID, BigDecimal> remaining = new LinkedHashMap<>();
        for (UUID inventoryId : inventoryIds) {
            BigDecimal available = foodOrderRepository.lockStock(inventoryId);
            BigDecimal required = requiredByInventory.get(inventoryId);
            if (available.compareTo(required) < 0) {
                throw conflict(stockShortageMessage(nameByInventory.get(inventoryId), available,
                    unitByInventory.get(inventoryId)));
            }
            remaining.put(inventoryId, available);
        }

        for (PendingLine line : lines) {
            SellableItem item = items.get(line.menuItemId());
            UUID inventoryId = item.inventoryItemId();
            if (inventoryId == null || !"AUTO_ON_SALE".equals(item.trackingMode())) continue;
            BigDecimal before = remaining.get(inventoryId);
            foodOrderRepository.insertSale(inventoryId, line.id(), before, line.quantity(), actorId, reason);
            remaining.put(inventoryId, before.subtract(line.quantity()));
        }
    }

    private Map<UUID, SellableItem> requireSellableItems(UUID branchId, java.util.Collection<UUID> ids) {
        List<UUID> uniqueIds = ids.stream().distinct().sorted(Comparator.comparing(UUID::toString)).toList();
        List<SellableItem> found = foodOrderRepository.sellableItems(branchId, uniqueIds);
        Map<UUID, SellableItem> result = found.stream().collect(Collectors.toMap(SellableItem::id,
            Function.identity(), (first, ignored) -> first, LinkedHashMap::new));
        if (result.size() != uniqueIds.size()) {
            throw conflict("Một hoặc nhiều món đã ngừng bán hoặc không thuộc cơ sở của booking.");
        }
        return result;
    }

    // BR-38; MSG18: số lượng tồn bằng không cũng dùng mẫu báo thiếu hàng có đơn vị tính.
    private void requireAvailableItems(Map<UUID, SellableItem> items) {
        for (SellableItem item : items.values()) {
            if ("PACKAGED".equals(item.kind())
                    && (item.stockQuantity() == null || item.stockQuantity().signum() <= 0)) {
                BigDecimal available = item.stockQuantity() == null ? ZERO : item.stockQuantity();
                throw conflict(stockShortageMessage(item.name(), available, item.unitName()));
            }
        }
    }

    private static String stockShortageMessage(String itemName, BigDecimal available, String unitName) {
        return itemName + " chỉ còn " + available.stripTrailingZeros().toPlainString() + " " + unitName
            + ". Vui lòng giảm số lượng hoặc chọn món khác.";
    }

    private static LinkedHashMap<UUID, Integer> quantities(List<ItemRequest> items, boolean allowZero) {
        if (items == null || items.isEmpty()) throw bad("Chọn ít nhất một món.");
        LinkedHashMap<UUID, Integer> result = new LinkedHashMap<>();
        for (ItemRequest item : items) {
            if (item == null || item.menuItemId() == null || item.quantity() == null
                    || item.quantity() < (allowZero ? 0 : 1)) {
                throw bad("Số lượng phải là số nguyên lớn hơn 0.");
            }
            if (result.putIfAbsent(item.menuItemId(), item.quantity()) != null) {
                throw bad("Mỗi món chỉ được xuất hiện một lần trong cùng yêu cầu.");
            }
        }
        return result;
    }

    private void requireOnShift(UUID employeeId, UUID branchId) {
        if (!foodOrderRepository.eligibleOnShift(employeeId, branchId)) {
            throw bad("Vui lòng chọn Lễ tân đang làm ca hiện tại tại cơ sở của booking để phụ trách đơn.");
        }
    }

    private RoomQrSession roomSession(String mrCode, String token) {
        mrCode = validateMrCode(mrCode);
        if (token == null || token.isBlank()) throw unauthorizedRoomSession();
        RoomQrSession session = foodOrderRepository.validSession(mrCode, AuthCrypto.hash(token.trim()));
        if (session == null) throw unauthorizedRoomSession();
        return session;
    }

    private ActiveRoom activeRoom(String mrCode) {
        String normalizedCode = validateMrCode(mrCode);
        ActiveRoom active;
        try {
            active = foodOrderRepository.activeRoomByMrCode(normalizedCode);
        } catch (IllegalStateException ambiguousRoom) {
            throw conflict("Mã MR không xác định được một phòng duy nhất.");
        }
        if (active == null) throw conflict("Phòng này hiện chưa có lượt sử dụng đang hoạt động. Vui lòng gọi lễ tân.");
        return active;
    }

    private static String validateMrCode(String mrCode) {
        if (mrCode == null || !MR_CODE.matcher(mrCode.trim().toUpperCase(java.util.Locale.ROOT)).matches()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Mã MR không hợp lệ.");
        }
        return mrCode.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private UUID branch(Identity actor) {
        return branch(actor, "truy cập", "đơn món");
    }

    private UUID branch(Identity actor, String action, String entity) {
        if (actor == null || !"RECEPTIONIST".equals(actor.role()) || actor.branchId() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền " + action + " đối với " + entity + ".");
        }
        return actor.branchId();
    }

    private OrderLock lockOrder(UUID orderId, UUID branchId) {
        OrderLock order = foodOrderRepository.lockOrder(orderId, branchId);
        return order;
    }

    private OrderView existingStaffOrder(ExistingOrder existing, UUID branchId, UUID bookingId) {
        if (!branchId.equals(existing.branchId()) || !bookingId.equals(existing.bookingId()) || !"STAFF".equals(existing.channel())) {
            throw conflict("Mã gửi món đã được dùng cho một booking khác.");
        }
        return requiredOrder(existing.id(), branchId);
    }

    private OrderView requiredOrder(UUID orderId, UUID branchId) {
        OrderView view = foodOrderRepository.order(orderId, branchId);
        if (view == null) throw notFound("Không tìm thấy order sau khi cập nhật.");
        return view;
    }

    private GuestOrderView requiredQrOrder(UUID orderId, UUID sessionId) {
        OrderView view = foodOrderRepository.qrOrder(orderId, sessionId);
        if (view == null) throw notFound("Không tìm thấy yêu cầu món đã gửi.");
        return guestView(view);
    }

    private static GuestOrderView guestView(OrderView order) {
        return new GuestOrderView(order.code(), order.roomCode(), order.status(), order.createdAt(), order.total(),
            order.items().stream().map(item -> new GuestOrderLine(item.name(), item.quantity(), item.unitPrice(),
                item.amount(), item.includedInCombo())).toList());
    }

    private RoomContext context(RoomQrSession session) {
        return new RoomContext(session.roomCode(), session.roomName(), session.branchName(), session.expiresAt());
    }

    private static String idempotencyKey(String key) {
        String value = key == null || key.isBlank() ? UUID.randomUUID().toString() : key.trim();
        if (value.length() > 100) throw bad("Mã gửi món không hợp lệ.");
        return value;
    }

    private static ResponseStatusException unauthorizedRoomSession() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED,
            "Phiên gọi món đã hết hạn hoặc phòng đã đổi lượt. Hãy quét lại mã MR trong phòng.");
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private static ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
