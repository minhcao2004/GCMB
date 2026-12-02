package com.gcmb.backend.inventory.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.security.AuthCrypto;
import com.gcmb.backend.inventory.dto.FoodOrderDtos.*;
import com.gcmb.backend.inventory.repository.FoodOrderRepository;
import com.gcmb.backend.inventory.repository.FoodOrderRepository.*;
import com.gcmb.backend.inventory.repository.MenuItemRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.core.env.Environment;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class FoodOrderServiceAvailabilityTest {
    final UUID branch=UUID.randomUUID(), booking=UUID.randomUUID(), allocation=UUID.randomUUID();
    final UUID employee=UUID.randomUUID(), order=UUID.randomUUID(), item=UUID.randomUUID();
    final Identity actor=new Identity(UUID.randomUUID(),"test","RECEPTIONIST","/le-tan",branch,"Cơ sở");
    final FoodOrderRepository repository=mock(FoodOrderRepository.class);
    final FoodOrderService service=new FoodOrderService(repository,mock(MenuItemRepository.class),mock(AuthCrypto.class),mock(Environment.class));
    final ActiveRoom room=new ActiveRoom(UUID.randomUUID(),"R1","Phòng",branch,"Cơ sở",booking,"BK",allocation);

    @BeforeEach void setup() {
        when(repository.lockActiveBooking(booking,branch)).thenReturn(room);
        when(repository.lockServingEmployee(employee)).thenReturn(true);
        when(repository.eligibleOnShift(employee,branch)).thenReturn(true);
        when(repository.lockOrder(order,branch)).thenReturn(locked("PENDING"));
        when(repository.order(order,branch)).thenReturn(view());
    }
    StaffOrderRequest staffRequest() {return new StaffOrderRequest(booking,employee,
        List.of(new StaffItemRequest(item,1,null)),"availability-test");}
    OrderLock locked(String status) {return new OrderLock(order,branch,booking,allocation,"ROOM_QR",UUID.randomUUID(),status,employee,actor.id());}
    OrderView view() {return new OrderView(order,"OD",booking,"BK","R1","Phòng","Khách","STAFF","ACCEPTED",
        employee,"Nhân viên",Instant.now(),Instant.now(),null,BigDecimal.TEN,List.of());}

    @Test void busyEmployeeCannotReceiveStaffOrderOrDeductInventory() {
        when(repository.activeServiceOrderCount(employee,branch)).thenReturn(1);
        var error=assertThrows(ResponseStatusException.class,()->service.addItems(actor,staffRequest()));
        assertEquals(409,error.getStatusCode().value());
        verify(repository,never()).createOrder(any(),any(),any(),any(),any(),any(),any(),any(),any(),any());
        verify(repository,never()).sellableItems(any(),anyList());
    }
    @Test void busyEmployeeCannotBeAssignedToGuestQrRequest() {
        when(repository.activeServiceOrderCount(employee,branch)).thenReturn(2);
        var error=assertThrows(ResponseStatusException.class,()->service.confirmRequest(actor,order,
            new ConfirmRequest(employee,List.of(new ItemRequest(item,1)))));
        assertEquals(409,error.getStatusCode().value());
        verify(repository,never()).accept(any(),any(),any(),any());
    }
    @Test void readinessDoesNotOverrideCurrentShiftEligibility() {
        when(repository.eligibleOnShift(employee,branch)).thenReturn(false);
        var error=assertThrows(ResponseStatusException.class,()->service.addItems(actor,staffRequest()));
        assertEquals(400,error.getStatusCode().value());
        verify(repository,never()).createOrder(any(),any(),any(),any(),any(),any(),any(),any(),any(),any());
    }
    @Test void readyEmployeeCanReceiveAnOrderAfterTheEmployeeLock() {
        when(repository.pendingLines(order)).thenReturn(List.of(new PendingLine(UUID.randomUUID(),item,"Món thử",BigDecimal.ONE,BigDecimal.TEN)));
        when(repository.sellableItems(eq(branch),anyList())).thenReturn(List.of(new SellableItem(item,"Món thử","Đồ ăn",
            "PREPARED",null,BigDecimal.TEN,null,null,BigDecimal.ZERO)));
        when(repository.createOrder(eq(branch),eq(booking),eq(allocation),eq("STAFF"),eq(actor.id()),isNull(),
            eq("ACCEPTED"),eq(actor.id()),eq(employee),anyString())).thenReturn(order);
        assertEquals(order,service.addItems(actor,staffRequest()).id());
        var sequence=inOrder(repository);
        sequence.verify(repository).lockServingEmployee(employee);
        sequence.verify(repository).activeServiceOrderCount(employee,branch);
        sequence.verify(repository).createOrder(eq(branch),eq(booking),eq(allocation),eq("STAFF"),eq(actor.id()),isNull(),
            eq("ACCEPTED"),eq(actor.id()),eq(employee),anyString());
    }
    @Test void retryingAStaffOrderReturnsThePreviousOrderEvenIfEmployeeIsNowBusy() {
        when(repository.existingByKey("availability-test")).thenReturn(new ExistingOrder(order,branch,booking,"STAFF",null));
        assertEquals(order,service.addItems(actor,staffRequest()).id());
        verify(repository,never()).lockServingEmployee(any());
        verify(repository,never()).createOrder(any(),any(),any(),any(),any(),any(),any(),any(),any(),any());
    }
    @Test void repeatingConfirmedQrRequestDoesNotAssignOrDeductAgain() {
        when(repository.lockOrder(order,branch)).thenReturn(locked("ACCEPTED"));
        assertEquals(order,service.confirmRequest(actor,order,new ConfirmRequest(employee,List.of(new ItemRequest(item,1)))).id());
        verify(repository,never()).lockServingEmployee(any());
        verify(repository,never()).accept(any(),any(),any(),any());
    }
}
