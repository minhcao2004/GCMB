package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CheckoutVatPolicyTest {
    final CheckoutVatPolicy policy=new CheckoutVatPolicy(true);
    final LocalDate date=LocalDate.of(2026,12,2);
    Map<String,Object> line(String key,String category,int amount) {return MeInvoicePayloadTest.line(key,category,amount);}
    @Test void roomAndEligibleFoodAreEightButExcludedFoodIsTen() {
        var tax=policy.calculate(List.of(line("r","ROOM",100000),line("f","FNB",50000),line("s","FNB",20000)),
            BigDecimal.ZERO,Map.of("f","FNB_STANDARD","s","FNB_EXCLUDED"),date);
        assertEquals(new BigDecimal("14000"),tax.get("vatAmount"));
        assertEquals(new BigDecimal("184000"),tax.get("totalAmount"));
    }
    @Test void missingClassificationNeverDefaultsFromProductName() {
        assertThrows(AuthFailure.class,()->policy.calculate(List.of(line("f","FNB",100000)),BigDecimal.ZERO,Map.of(),date));
        assertThrows(AuthFailure.class,()->policy.calculate(List.of(line("s","SURCHARGE",100000)),BigDecimal.ZERO,Map.of(),date));
    }
    @Test void discountAllocationStaysExactAndDoesNotDependOnDatabaseIds() {
        var lines=List.of(line("r","ROOM",100000),line("f","FNB",100000));
        var tax=policy.calculate(lines,new BigDecimal("10001"),Map.of("f","FNB_EXCLUDED"),date);
        var reverse=policy.calculate(List.of(lines.get(1),lines.get(0)),new BigDecimal("10001"),Map.of("f","FNB_EXCLUDED"),date);
        assertEquals(new BigDecimal("17100"),tax.get("vatAmount"));
        assertEquals(tax.get("totalAmount"),reverse.get("totalAmount"));
        var details=(List<Map<String,Object>>)tax.get("lines");
        assertEquals(new BigDecimal("10001"),details.stream().map(x->(BigDecimal)x.get("discount")).reduce(BigDecimal.ZERO,BigDecimal::add));
    }
    @Test void compensationIsCollectedWithoutVatAndOutsideTheInvoice() {
        var tax=policy.calculate(List.of(line("r","ROOM",100000),line("s","SURCHARGE",20000)),BigDecimal.ZERO,
            Map.of("s","FEE_COMPENSATION"),date);
        assertEquals(new BigDecimal("8000"),tax.get("vatAmount"));
        assertEquals(new BigDecimal("20000"),tax.get("nonInvoiceAmount"));
        assertEquals(new BigDecimal("128000"),tax.get("totalAmount"));
    }
    @Test void expiredPolicyAndInvalidAmountsAreBlockedBeforeCollection() {
        var lines=List.of(line("r","ROOM",100000));
        assertThrows(AuthFailure.class,()->policy.calculate(lines,BigDecimal.ZERO,Map.of(),LocalDate.of(2027,1,1)));
        assertThrows(AuthFailure.class,()->policy.calculate(lines,new BigDecimal("100001"),Map.of(),date));
        assertThrows(AuthFailure.class,()->policy.calculate(List.of(line("r","ROOM",-1)),BigDecimal.ZERO,Map.of(),date));
    }
    @Test void fullDiscountProducesZeroVatAndZeroCollection() {
        var tax=policy.calculate(List.of(line("r","ROOM",100000)),new BigDecimal("100000"),Map.of(),date);
        assertEquals(BigDecimal.ZERO,tax.get("vatAmount"));
        assertEquals(BigDecimal.ZERO,tax.get("totalAmount"));
    }
    @Test void freeRoomBillKeepsZeroVatWithoutDividingByZero() {
        var tax=policy.calculate(List.of(line("r","ROOM",0)),BigDecimal.ZERO,Map.of(),date);
        assertEquals(BigDecimal.ZERO,tax.get("vatAmount"));
        assertEquals(BigDecimal.ZERO,tax.get("totalAmount"));
    }
}
