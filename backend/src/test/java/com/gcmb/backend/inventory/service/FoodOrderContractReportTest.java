package com.gcmb.backend.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.*;
import com.gcmb.backend.inventory.dto.MenuItemDtos.PublicMenuItemView;
import com.gcmb.backend.inventory.repository.FoodOrderRepository;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.*;
import com.gcmb.backend.inventory.repository.MenuItemRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class FoodOrderContractReportTest {
    private static final UUID BRANCH = id(10), BOOKING = id(20), ALLOCATION = id(21), ROOM = id(50),
            ORDER = id(30), SESSION = id(31), ITEM = id(40), INVENTORY = id(41), LINE = id(42), EMPLOYEE = id(60), USER = id(1);
    private static final String MR = "MR-45500000000040008000000000000050", TOKEN = "phien-khach-q01-20261210", KEY = "HB-1201-MON-01";
    private static final Instant AT = Instant.parse("2026-12-10T02:00:00Z");
    private static final Identity ACTOR = new Identity(USER, "builanhan", "RECEPTIONIST", "/letan", BRANCH, "Hoa Bằng");
    @Mock FoodOrderRepository repository;
    @Mock MenuItemRepository menu;
    @Mock AuthCrypto crypto;

    @ParameterizedTest(name = "FSM-{0} | order contract")
    @ValueSource(ints = {33,34,35,36,37,38,39,41,42,43,44,45,46,47,50,51,52,53,56,57,58,59,60,61,62,65,66,67,69,70,71})
    void preservesOrderGuardsAndSideEffects(int scenario) {
        var service = new FoodOrderService(repository, menu, crypto, new MockEnvironment());
        if (scenario <= 39) staffGuard(service, scenario);
        else if (scenario <= 44) qrGuard(service, scenario);
        else if (scenario <= 47) listOrders(service, scenario);
        else if (scenario <= 56) confirmationGuard(service, scenario);
        else if (scenario <= 60) serviceProgress(service, scenario);
        else if (scenario == 61) {
            var rows = List.of(new ActiveBooking(BOOKING,"BK-HB-1201","Q01","Phòng chiếu Q01","Nguyễn Minh An",AT));
            when(repository.activeBookings(BRANCH)).thenReturn(rows);
            assertThat(service.activeBookings(ACTOR)).isSameAs(rows);
            verify(repository).activeBookings(BRANCH);
            verifyNoMoreInteractions(repository,menu,crypto);
        } else if (scenario == 62) {
            var rows = List.of(new ComboGiftOption(ITEM,"Coca Cola 330 ml","Đồ uống",bd("20000"),BigDecimal.TEN,"Chai",true));
            when(repository.comboGiftMenu(BRANCH)).thenReturn(rows);
            assertThat(service.comboGiftMenu(ACTOR)).isSameAs(rows);
            verify(repository).comboGiftMenu(BRANCH);
            verifyNoMoreInteractions(repository,menu,crypto);
        } else if (scenario == 65) {
            when(repository.lockComboGiftOrderIds(BRANCH,BOOKING)).thenReturn(List.of(ORDER));
            when(repository.hasStockSale(ORDER)).thenReturn(true);
            error(409,"Quà combo đã được xuất kho. Vui lòng kiểm tra kết quả hiện có.",()->service.deductComboGiftStock(ACTOR,BOOKING));
            verify(repository).lockComboGiftOrderIds(BRANCH,BOOKING);
            verify(repository).hasStockSale(ORDER);
            verifyNoMoreInteractions(repository,menu,crypto);
        } else if (scenario == 66) {
            when(repository.activeRoomByMrCode(MR)).thenReturn(active());
            when(crypto.token()).thenReturn(TOKEN);
            var items = menuRows();
            when(menu.publicList(BRANCH,null,null)).thenReturn(items);
            var before = Instant.now();
            var result = service.openRoomSession(MR);
            var after = Instant.now();
            assertThat(result.sessionToken()).isEqualTo(TOKEN);
            assertThat(result.room().roomCode()).isEqualTo("Q01");
            assertThat(result.room().branchName()).isEqualTo("Hoa Bằng");
            assertThat(result.room().sessionExpiresAt()).isBetween(before.plusSeconds(43200),after.plusSeconds(43200));
            assertThat(result.items()).isSameAs(items);
            verify(repository).activeRoomByMrCode(MR);
            verify(crypto).token();
            verify(repository).createSession(BOOKING,ALLOCATION,AuthCrypto.hash(TOKEN));
            verify(menu).publicList(BRANCH,null,null);
            verifyNoMoreInteractions(repository,menu,crypto);
        } else if (scenario == 67) {
            when(repository.lockOrder(ORDER,BRANCH)).thenReturn(lock("ROOM_QR","PENDING",USER));
            when(repository.reject(ORDER,BRANCH)).thenReturn(1);
            var updated = order("REJECTED","ROOM_QR");
            when(repository.order(ORDER,BRANCH)).thenReturn(updated);
            assertThat(service.rejectRequest(ACTOR,ORDER)).isSameAs(updated);
            verify(repository).lockOrder(ORDER,BRANCH);
            verify(repository).reject(ORDER,BRANCH);
            verify(repository).order(ORDER,BRANCH);
            verifyNoMoreInteractions(repository,menu,crypto);
        } else if (scenario == 69 || scenario == 70) {
            var session = session();
            when(repository.validSession(MR,AuthCrypto.hash(TOKEN))).thenReturn(session);
            if (scenario == 69) {
                var items = menuRows();
                when(menu.publicList(BRANCH,null,null)).thenReturn(items);
                var result = service.roomMenu(MR,TOKEN);
                assertThat(result.room()).isEqualTo(new RoomContext("Q01","Phòng chiếu Q01","Hoa Bằng",session.expiresAt()));
                assertThat(result.items()).isSameAs(items);
                verify(menu).publicList(BRANCH,null,null);
            } else {
                when(repository.qrOrders(SESSION)).thenReturn(List.of());
                assertThat(service.roomOrders(MR,TOKEN)).isEmpty();
                verify(repository).qrOrders(SESSION);
            }
            verify(repository).validSession(MR,AuthCrypto.hash(TOKEN));
            verifyNoMoreInteractions(repository,menu,crypto);
        } else {
            var rows=List.of(new ServingEmployee(EMPLOYEE,"Bùi Lan Hân","READY",0));
            when(repository.onShiftEmployees(BRANCH)).thenReturn(rows);
            assertThat(service.servingEmployees(ACTOR)).isSameAs(rows);
            verify(repository).onShiftEmployees(BRANCH);
            verifyNoMoreInteractions(repository,menu,crypto);
        }
    }

    private void staffGuard(FoodOrderService service,int scenario) {
        var request = new StaffOrderRequest(BOOKING,EMPLOYEE,List.of(new StaffItemRequest(ITEM,scenario==33?0:2,null)),KEY);
        if (scenario==39) {
            var manager=new Identity(USER,"qlcs.hoabang","BRANCH_MANAGER","/qlcs",BRANCH,"Hoa Bằng");
            error(403,"Bạn không có quyền thêm món đối với booking.",()->service.addItems(manager,request));
        } else if (scenario==33) {
            error(400,"Số lượng phải là số nguyên lớn hơn 0.",()->service.addItems(ACTOR,request));
        } else if (scenario==37 || scenario==38) {
            when(repository.existingByKey(KEY)).thenReturn(new ExistingOrder(ORDER,BRANCH,scenario==38?id(22):BOOKING,"STAFF",null));
            if (scenario==38) error(409,"Mã gửi món đã được dùng cho một booking khác.",()->service.addItems(ACTOR,request));
            else {
                var prior=order("ACCEPTED","STAFF");
                when(repository.order(ORDER,BRANCH)).thenReturn(prior);
                assertThat(service.addItems(ACTOR,request)).isSameAs(prior);
                verify(repository).order(ORDER,BRANCH);
            }
            verify(repository).existingByKey(KEY);
            verifyNoMoreInteractions(repository,menu,crypto);
        } else {
            if (scenario!=36) {
                when(repository.lockActiveBooking(BOOKING,BRANCH)).thenReturn(active());
                when(repository.lockServingEmployee(EMPLOYEE)).thenReturn(true);
                when(repository.eligibleOnShift(EMPLOYEE,BRANCH)).thenReturn(scenario!=35);
            }
            if (scenario==36) error(409,"Booking không còn lượt sử dụng đang hoạt động tại cơ sở này.",()->service.addItems(ACTOR,request));
            else if (scenario==35) error(400,"Vui lòng chọn Lễ tân đang làm ca hiện tại tại cơ sở của booking để phụ trách đơn.",()->service.addItems(ACTOR,request));
            else {
                when(repository.sellableItems(BRANCH,List.of(ITEM))).thenReturn(List.of());
                error(409,"Một hoặc nhiều món đã ngừng bán hoặc không thuộc cơ sở của booking.",()->service.addItems(ACTOR,request));
            }
        }
        noFinancialWrites();
    }

    private void qrGuard(FoodOrderService service,int scenario) {
        String token=scenario==43?"phien-khach-q01-da-het-han":TOKEN;
        if (scenario!=43) when(repository.validSession(MR,AuthCrypto.hash(token))).thenReturn(session());
        var request = new RoomRequest(List.of(new ItemRequest(ITEM,scenario==41?0:2)),"Q01-GOI-MON-01");
        if (scenario==41) error(400,"Số lượng phải là số nguyên lớn hơn 0.",()->service.submitRoomRequest(MR,token,request));
        else if (scenario==43) error(401,"Phiên gọi món đã hết hạn hoặc phòng đã đổi lượt. Hãy quét lại mã MR trong phòng.",()->service.submitRoomRequest(MR,token,request));
        else {
            when(repository.sellableItems(BRANCH,List.of(ITEM))).thenReturn(List.of(sellable(scenario==42?"0":"100")));
            if (scenario==42) error(409,"Coca Cola 330 ml chỉ còn 0 Chai. Vui lòng giảm số lượng hoặc chọn món khác.",()->service.submitRoomRequest(MR,token,request));
            else {
                when(repository.existingByKey("Q01-GOI-MON-01")).thenReturn(new ExistingOrder(ORDER,BRANCH,BOOKING,"ROOM_QR",SESSION));
                when(repository.qrOrder(ORDER,SESSION)).thenReturn(order("PENDING","ROOM_QR"));
                var result=service.submitRoomRequest(MR,token,request);
                assertThat(result.status()).isEqualTo("PENDING");
                assertThat(result.code()).isEqualTo("OD-HB-001");
                assertThat(result.items()).singleElement().satisfies(line->{
                    assertThat(line.name()).isEqualTo("Coca Cola 330 ml");
                    assertThat(line.quantity()).isEqualByComparingTo("2");
                });
                verify(repository).createOrder(BRANCH,BOOKING,ALLOCATION,"ROOM_QR",null,SESSION,"PENDING",null,null,"Q01-GOI-MON-01");
            }
        }
        var writes=mockingDetails(repository).getInvocations().stream().map(i->i.getMethod().getName()).toList();
        assertThat(writes).doesNotContain("insertLine","insertSale","accept","serve","updateLine");
        if(scenario!=44) assertThat(writes).doesNotContain("createOrder");
    }

    private void listOrders(FoodOrderService service,int scenario) {
        String status=scenario==45?" accepted ":scenario==46?"ALL":"ACCEPTED";
        LocalDate date=scenario==45?LocalDate.of(2026,12,10):null;
        UUID room=scenario==46?null:ROOM;
        var rows=scenario==46?List.<OrderView>of():List.of(order("ACCEPTED","STAFF"));
        when(repository.orders(BRANCH,scenario==46?null:"ACCEPTED",date,room)).thenReturn(rows);
        assertThat(service.list(ACTOR,status,date,room)).isSameAs(rows);
        verify(repository).orders(BRANCH,scenario==46?null:"ACCEPTED",date,room);
        verifyNoMoreInteractions(repository,menu,crypto);
    }

    private void confirmationGuard(FoodOrderService service,int scenario) {
        when(repository.lockOrder(ORDER,BRANCH)).thenReturn(lock(scenario==52?"STAFF":"ROOM_QR",scenario==56?"ACCEPTED":"PENDING",USER));
        var request=new ConfirmRequest(EMPLOYEE,List.of(new ItemRequest(ITEM,scenario==50?4:scenario==51?0:3)));
        if(scenario==52) error(409,"Chỉ xác nhận yêu cầu món gửi từ mã MR.",()->service.confirmRequest(ACTOR,ORDER,request));
        else if(scenario==56) {
            var prior=order("ACCEPTED","ROOM_QR");
            when(repository.order(ORDER,BRANCH)).thenReturn(prior);
            assertThat(service.confirmRequest(ACTOR,ORDER,request)).isSameAs(prior);
            verify(repository).order(ORDER,BRANCH);
            verify(repository).lockOrder(ORDER,BRANCH);
            verifyNoMoreInteractions(repository,menu,crypto);
        } else {
            when(repository.lockActiveBooking(BOOKING,BRANCH)).thenReturn(active());
            when(repository.lockServingEmployee(EMPLOYEE)).thenReturn(true);
            when(repository.eligibleOnShift(EMPLOYEE,BRANCH)).thenReturn(scenario!=53);
            if(scenario==53) error(400,"Vui lòng chọn Lễ tân đang làm ca hiện tại tại cơ sở của booking để phụ trách đơn.",()->service.confirmRequest(ACTOR,ORDER,request));
            else {
                when(repository.pendingLines(ORDER)).thenReturn(List.of(new PendingLine(LINE,ITEM,"Coca Cola 330 ml",bd("3"),bd("20000"))));
                error(400,scenario==50?"Số lượng xác nhận vượt quá số lượng khách đã yêu cầu cho Coca Cola 330 ml.":"Chọn ít nhất một món để xác nhận hoặc từ chối toàn bộ yêu cầu.",()->service.confirmRequest(ACTOR,ORDER,request));
            }
        }
        noFinancialWrites();
    }

    private void serviceProgress(FoodOrderService service,int scenario) {
        // The repository joins assigned_employee_id to that employee's user_id.
        // An order assigned to another user must therefore reference another employee too.
        var locked=scenario==58
            ? new OrderLock(ORDER,BRANCH,BOOKING,ALLOCATION,"STAFF",null,"ACCEPTED",id(22),id(2))
            : lock("STAFF",scenario==59?"SERVED":"ACCEPTED",USER);
        when(repository.lockOrder(ORDER,BRANCH)).thenReturn(locked);
        when(repository.employeeForUser(USER)).thenReturn(EMPLOYEE);
        when(repository.eligibleOnShift(EMPLOYEE,BRANCH)).thenReturn(true);
        if(scenario==58) {
            // Report 5.1 requires refusal even when the unassigned receptionist is on shift.
            var failure=assertThrows(ResponseStatusException.class,()->service.updateServiceStatus(ACTOR,ORDER,new ServiceStatusCommand("SERVED")));
            org.junit.jupiter.api.Assertions.assertAll("FSM-058 | unassigned receptionist must not serve the order",
                ()->assertThat(failure.getStatusCode().value()).isEqualTo(403),
                ()->assertThat(failure.getReason()).contains("lễ tân phụ trách"),
                ()->verify(repository,never()).serve(any(),any()),
                ()->noFinancialWrites());
            return;
        }
        var result=order("SERVED","STAFF");
        if(scenario!=59) when(repository.serve(ORDER,BRANCH)).thenReturn(1);
        when(repository.order(ORDER,BRANCH)).thenReturn(result);
        {
            assertThat(service.updateServiceStatus(ACTOR,ORDER,new ServiceStatusCommand("SERVED"))).isSameAs(result);
            verify(repository).lockOrder(ORDER,BRANCH);
            verify(repository).employeeForUser(USER);
            verify(repository).eligibleOnShift(EMPLOYEE,BRANCH);
            verify(repository).order(ORDER,BRANCH);
            if(scenario!=59) verify(repository).serve(ORDER,BRANCH);
            verifyNoMoreInteractions(repository,menu,crypto);
        }
    }

    private void noFinancialWrites() {
        assertThat(mockingDetails(repository).getInvocations().stream().map(i->i.getMethod().getName()).toList())
                .doesNotContain("createOrder","insertLine","insertSale","insertGiftAllowance","accept","serve","reject");
    }
    private static void error(int status,String reason,Runnable action) {
        var error=assertThrows(ResponseStatusException.class,action::run);
        assertThat(error.getStatusCode().value()).isEqualTo(status);
        assertThat(error.getReason()).isEqualTo(reason);
    }
    private ActiveRoom active() { return new ActiveRoom(ROOM,"Q01","Phòng chiếu Q01",BRANCH,"Hoa Bằng",BOOKING,"BK-HB-1201",ALLOCATION); }
    private RoomQrSession session() { return new RoomQrSession(SESSION,BOOKING,ALLOCATION,BRANCH,"BK-HB-1201",ROOM,"Q01","Phòng chiếu Q01","Hoa Bằng",AT.plusSeconds(43200)); }
    private OrderLock lock(String channel,String status,UUID assignedUser) { return new OrderLock(ORDER,BRANCH,BOOKING,ALLOCATION,channel,"ROOM_QR".equals(channel)?SESSION:null,status,EMPLOYEE,assignedUser); }
    private SellableItem sellable(String stock) { return new SellableItem(ITEM,"Coca Cola 330 ml","Đồ uống","PACKAGED",INVENTORY,bd("20000"),"AUTO_ON_SALE","Chai",bd(stock)); }
    private List<PublicMenuItemView> menuRows() { return List.of(new PublicMenuItemView(ITEM,"Coca Cola 330 ml","Đồ uống","PACKAGED",bd("20000"),true,"IN_STOCK","Lon 330 ml",null)); }
    private OrderView order(String status,String channel) {
        return new OrderView(ORDER,"OD-HB-001",BOOKING,"BK-HB-1201","Q01","Phòng chiếu Q01","Nguyễn Minh An",channel,status,EMPLOYEE,"Bùi Lan Hân",AT,AT,"SERVED".equals(status)?AT:null,bd("40000"),
                List.of(new OrderItem(LINE,ITEM,"Coca Cola 330 ml",bd("2"),bd("20000"),bd("40000"),false)));
    }
    private static UUID id(int suffix) { return UUID.fromString(String.format("45500000-0000-4000-8000-%012d",suffix)); }
    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
