package com.gcmb.backend.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.booking.dto.BookingDtos.ComboGiftItem;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.*;
import com.gcmb.backend.inventory.repository.FoodOrderRepository;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.*;
import com.gcmb.backend.inventory.repository.MenuItemRepository;
import java.math.BigDecimal;
import java.time.Instant;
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
class FoodOrderPositiveReportTest {
    private static final UUID BRANCH=id(10), BOOKING=id(20), ALLOCATION=id(21), ROOM=id(50), ORDER=id(30),
            SESSION=id(31), ITEM=id(40), INVENTORY=id(41), LINE=id(42), PAID_LINE=id(43), ALLOWANCE=id(44), EMPLOYEE=id(60), USER=id(1);
    private static final String MR="MR-45500000000040008000000000000050", TOKEN="phien-khach-q01-20261210", KEY="HB-1201-MON-01";
    private static final Instant AT=Instant.parse("2026-12-10T02:00:00Z");
    private static final Identity ACTOR=new Identity(USER,"builanhan","RECEPTIONIST","/letan",BRANCH,"Hoa Bằng");
    @Mock FoodOrderRepository repository;
    @Mock MenuItemRepository menu;
    @Mock AuthCrypto crypto;

    @ParameterizedTest(name="FSM-{0} | order business effects")
    @ValueSource(ints={28,29,30,31,32,40,48,49,54,55,63,64,68,74})
    void createsOrdersWithExactComboAndStockCommands(int scenario) {
        var service=new FoodOrderService(repository,menu,crypto,new MockEnvironment());
        if(scenario==40) pendingQr(service);
        else if(scenario==63||scenario==64) gift(service,scenario==64);
        else if(scenario==68) returnGift(service);
        else paidOrder(service,scenario);
        verifyNoInteractions(menu,crypto);
    }

    private void paidOrder(FoodOrderService service,int scenario) {
        boolean confirm=List.of(48,49,54,55).contains(scenario);
        boolean combo=List.of(29,30,55).contains(scenario);
        boolean prepared=scenario==74;
        boolean shortage=scenario==32||scenario==54;
        int quantity=List.of(28,29,49,74).contains(scenario)?2:3;
        String name=prepared?"Trà đào cam sả":"Coca Cola 330 ml";
        var price=bd(prepared?"25000":"20000");
        var item=new SellableItem(ITEM,name,"Đồ uống",prepared?"PREPARED":"PACKAGED",prepared?null:INVENTORY,
                price,prepared?null:"AUTO_ON_SALE","Chai",bd(shortage?"2":"10"));
        when(repository.lockActiveBooking(BOOKING,BRANCH)).thenReturn(active());
        when(repository.lockServingEmployee(EMPLOYEE)).thenReturn(true);
        when(repository.eligibleOnShift(EMPLOYEE,BRANCH)).thenReturn(true);
        when(repository.activeServiceOrderCount(EMPLOYEE,BRANCH)).thenReturn(0);
        when(repository.sellableItems(BRANCH,List.of(ITEM))).thenReturn(List.of(item));
        var accepted=new PendingLine(LINE,ITEM,name,BigDecimal.valueOf(quantity),price);
        List<PendingLine> finalLines=combo?quantity==2?List.of(new PendingLine(LINE,ITEM,name,bd("2"),BigDecimal.ZERO))
                :List.of(new PendingLine(LINE,ITEM,name,bd("2"),BigDecimal.ZERO),new PendingLine(PAID_LINE,ITEM,name,BigDecimal.ONE,price)):List.of(accepted);
        if(confirm) {
            when(repository.lockOrder(ORDER,BRANCH)).thenReturn(new OrderLock(ORDER,BRANCH,BOOKING,ALLOCATION,"ROOM_QR",SESSION,"PENDING",null,null));
            var requested=new PendingLine(LINE,ITEM,name,bd("3"),price);
            when(repository.pendingLines(ORDER)).thenReturn(List.of(requested),List.of(accepted),finalLines,finalLines);
            when(repository.accept(ORDER,BRANCH,USER,EMPLOYEE)).thenReturn(1);
        } else {
            when(repository.createOrder(BRANCH,BOOKING,ALLOCATION,"STAFF",USER,null,"ACCEPTED",USER,EMPLOYEE,KEY)).thenReturn(ORDER);
            when(repository.pendingLines(ORDER)).thenReturn(List.of(accepted),finalLines,finalLines);
        }
        if(combo) when(repository.comboAllowance(BOOKING,ITEM,ORDER)).thenReturn(new ComboAllowance(ALLOWANCE,bd("2"),BigDecimal.ZERO));
        if(!prepared) when(repository.lockStock(INVENTORY)).thenReturn(bd(shortage?"2":"10"));
        var request=new StaffOrderRequest(BOOKING,EMPLOYEE,List.of(new StaffItemRequest(ITEM,quantity,null)),KEY);
        var confirmation=new ConfirmRequest(EMPLOYEE,List.of(new ItemRequest(ITEM,quantity)));
        if(shortage) {
            var failure=assertThrows(ResponseStatusException.class,()->{
                if(confirm)service.confirmRequest(ACTOR,ORDER,confirmation);else service.addItems(ACTOR,request);
            });
            assertThat(failure.getStatusCode().value()).isEqualTo(409);
            assertThat(failure.getReason()).isEqualTo("Coca Cola 330 ml chỉ còn 2 Chai. Vui lòng giảm số lượng hoặc chọn món khác.");
            assertThat(mockingDetails(repository).getInvocations().stream().map(i->i.getMethod().getName()).toList()).doesNotContain("insertSale");
        } else {
            int paidQuantity=combo?Math.max(0,quantity-2):quantity;
            var expected=order(confirm?"ROOM_QR":"STAFF",name,finalLines,price.multiply(BigDecimal.valueOf(paidQuantity)));
            when(repository.order(ORDER,BRANCH)).thenReturn(expected);
            var actual=confirm?service.confirmRequest(ACTOR,ORDER,confirmation):service.addItems(ACTOR,request);
            assertThat(actual).isSameAs(expected);
            assertThat(actual.status()).isEqualTo("ACCEPTED");
            assertThat(actual.total()).isEqualByComparingTo(price.multiply(BigDecimal.valueOf(paidQuantity)));
            verify(repository).order(ORDER,BRANCH);
            if(prepared) verify(repository,never()).lockStock(any());
            else {
                String reason=confirm?"Bán món theo yêu cầu QR đã xác nhận":"Bán món do lễ tân thêm vào booking";
                if(combo) {
                    verify(repository).insertSale(INVENTORY,LINE,bd("10"),bd("2"),USER,reason);
                    if(quantity>2) verify(repository).insertSale(INVENTORY,PAID_LINE,bd("8"),BigDecimal.ONE,USER,reason);
                } else verify(repository).insertSale(INVENTORY,LINE,bd("10"),BigDecimal.valueOf(quantity),USER,reason);
            }
        }
        verify(repository).lockActiveBooking(BOOKING,BRANCH);
        verify(repository).lockServingEmployee(EMPLOYEE);
        verify(repository).eligibleOnShift(EMPLOYEE,BRANCH);
        verify(repository).activeServiceOrderCount(EMPLOYEE,BRANCH);
        verify(repository,times(2)).sellableItems(BRANCH,List.of(ITEM));
        verify(repository,times(confirm?4:3)).pendingLines(ORDER);
        verify(repository).comboAllowance(BOOKING,ITEM,ORDER);
        if(confirm) {
            verify(repository).lockOrder(ORDER,BRANCH);
            verify(repository).updateLine(LINE,null,BigDecimal.valueOf(quantity),price);
            verify(repository).accept(ORDER,BRANCH,USER,EMPLOYEE);
        } else {
            verify(repository).existingByKey(KEY);
            verify(repository).createOrder(BRANCH,BOOKING,ALLOCATION,"STAFF",USER,null,"ACCEPTED",USER,EMPLOYEE,KEY);
            verify(repository).insertLine(ORDER,BRANCH,BOOKING,ITEM,null,name,BigDecimal.valueOf(quantity),price);
        }
        if(combo) {
            verify(repository).updateLine(LINE,ALLOWANCE,bd("2"),BigDecimal.ZERO);
            if(quantity>2) verify(repository).insertLine(ORDER,BRANCH,BOOKING,ITEM,null,name,BigDecimal.ONE,price);
        }
        if(!prepared) verify(repository).lockStock(INVENTORY);
        verifyNoMoreInteractions(repository);
    }

    private void pendingQr(FoodOrderService service) {
        var session=new RoomQrSession(SESSION,BOOKING,ALLOCATION,BRANCH,"BK-HB-1201",ROOM,"Q01","Phòng chiếu Q01","Hoa Bằng",AT.plusSeconds(43200));
        when(repository.validSession(MR,AuthCrypto.hash(TOKEN))).thenReturn(session);
        when(repository.sellableItems(BRANCH,List.of(ITEM))).thenReturn(List.of(sellable()));
        when(repository.createOrder(BRANCH,BOOKING,ALLOCATION,"ROOM_QR",null,SESSION,"PENDING",null,null,"Q01-GOI-MON-01")).thenReturn(ORDER);
        var row=new OrderView(ORDER,"OD-HB-001",BOOKING,"BK-HB-1201","Q01","Phòng chiếu Q01","Nguyễn Minh An","ROOM_QR","PENDING",null,null,AT,null,null,bd("40000"),
                List.of(new OrderItem(LINE,ITEM,"Coca Cola 330 ml",bd("2"),bd("20000"),bd("40000"),false)));
        when(repository.qrOrder(ORDER,SESSION)).thenReturn(row);
        var result=service.submitRoomRequest(MR,TOKEN,new RoomRequest(List.of(new ItemRequest(ITEM,2)),"Q01-GOI-MON-01"));
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.total()).isEqualByComparingTo("40000");
        assertThat(result.items()).containsExactly(new GuestOrderLine("Coca Cola 330 ml",bd("2"),bd("20000"),bd("40000"),false));
        verify(repository).validSession(MR,AuthCrypto.hash(TOKEN));
        verify(repository).sellableItems(BRANCH,List.of(ITEM));
        verify(repository).createOrder(BRANCH,BOOKING,ALLOCATION,"ROOM_QR",null,SESSION,"PENDING",null,null,"Q01-GOI-MON-01");
        verify(repository).insertLine(ORDER,BRANCH,BOOKING,ITEM,null,"Coca Cola 330 ml",bd("2"),bd("20000"));
        verify(repository).qrOrder(ORDER,SESSION);
        verifyNoMoreInteractions(repository);
    }

    private void gift(FoodOrderService service,boolean duplicate) {
        when(repository.lockGiftBooking(BOOKING,BRANCH)).thenReturn(active());
        when(repository.sellableItems(BRANCH,List.of(ITEM))).thenReturn(List.of(sellable()));
        String key="COMBO-GIFT-"+BOOKING;
        if(duplicate) {
            var failure=assertThrows(ResponseStatusException.class,()->service.createComboGiftOrder(ACTOR,BOOKING,ALLOCATION,List.of(new ComboGiftItem(ITEM,2)),List.of()));
            assertThat(failure.getStatusCode().value()).isEqualTo(409);
            assertThat(failure.getReason()).isEqualTo("Order quà combo đã được tạo trước đó; hãy tải lại booking.");
        } else {
            when(repository.createOrder(BRANCH,BOOKING,ALLOCATION,"STAFF",USER,null,"ACCEPTED",USER,null,key)).thenReturn(ORDER);
            when(repository.insertGiftAllowance(BOOKING,ITEM,"Coca Cola 330 ml",bd("2"))).thenReturn(ALLOWANCE);
            service.createComboGiftOrder(ACTOR,BOOKING,ALLOCATION,List.of(new ComboGiftItem(ITEM,2)),List.of());
            verify(repository).insertGiftAllowance(BOOKING,ITEM,"Coca Cola 330 ml",bd("2"));
            verify(repository).insertLine(ORDER,BRANCH,BOOKING,ITEM,ALLOWANCE,"Coca Cola 330 ml",bd("2"),BigDecimal.ZERO);
            verify(repository).serve(ORDER,BRANCH);
        }
        verify(repository).lockGiftBooking(BOOKING,BRANCH);
        verify(repository).sellableItems(BRANCH,List.of(ITEM));
        verify(repository).createOrder(BRANCH,BOOKING,ALLOCATION,"STAFF",USER,null,"ACCEPTED",USER,null,key);
        verifyNoMoreInteractions(repository);
    }

    private void returnGift(FoodOrderService service) {
        UUID sale=id(70);
        when(repository.comboGiftSales(BRANCH,BOOKING)).thenReturn(List.of(new SaleMovement(sale,INVENTORY,bd("2"))),List.of());
        when(repository.lockStock(INVENTORY)).thenReturn(bd("98"));
        service.returnComboGiftStock(ACTOR,BOOKING);
        service.returnComboGiftStock(ACTOR,BOOKING);
        verify(repository,times(2)).comboGiftSales(BRANCH,BOOKING);
        verify(repository).lockStock(INVENTORY);
        verify(repository).insertReturn(INVENTORY,sale,bd("2"),bd("98"),USER,"Hoàn kho đồ uống combo do hủy booking "+BOOKING);
        verify(repository,times(2)).cancelComboGiftOrder(BRANCH,BOOKING);
        verifyNoMoreInteractions(repository);
    }

    private OrderView order(String channel,String name,List<PendingLine> lines,BigDecimal total) {
        var items=lines.stream().map(l->new OrderItem(l.id(),ITEM,name,l.quantity(),l.unitPrice(),l.quantity().multiply(l.unitPrice()),l.unitPrice().signum()==0)).toList();
        return new OrderView(ORDER,"OD-HB-001",BOOKING,"BK-HB-1201","Q01","Phòng chiếu Q01","Nguyễn Minh An",channel,"ACCEPTED",EMPLOYEE,"Bùi Lan Hân",AT,AT,null,total,items);
    }
    private ActiveRoom active() { return new ActiveRoom(ROOM,"Q01","Phòng chiếu Q01",BRANCH,"Hoa Bằng",BOOKING,"BK-HB-1201",ALLOCATION); }
    private SellableItem sellable() { return new SellableItem(ITEM,"Coca Cola 330 ml","Đồ uống","PACKAGED",INVENTORY,bd("20000"),"AUTO_ON_SALE","Chai",BigDecimal.TEN); }
    private static UUID id(int suffix) { return UUID.fromString(String.format("45500000-0000-4000-8000-%012d",suffix)); }
    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
