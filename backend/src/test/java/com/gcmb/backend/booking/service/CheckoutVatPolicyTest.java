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
    Map<String,Object> line(String key,String category,int amount) {
        return Map.of("taxKey", key, "category", category, "description", key, "amount", BigDecimal.valueOf(amount),
            "quantity", BigDecimal.ONE, "unitPrice", BigDecimal.valueOf(amount));
    }
    @Test void roomAndEligibleFoodAreEightButExcludedFoodIsTen() {
        var tax=policy.calculate(List.of(line("r","ROOM",100000),line("f","FNB",50000),line("s","FNB",20000)),
            BigDecimal.ZERO,Map.of("f","FNB_STANDARD","s","FNB_EXCLUDED"),date);
        assertEquals(new BigDecimal("6000"),tax.get("vatAmount"));
        assertEquals(new BigDecimal("7407"),tax.get("embeddedVatAmount"));
        assertEquals(new BigDecimal("13407"),tax.get("totalVatAmount"));
        assertEquals(new BigDecimal("176000"),tax.get("totalAmount"));
    }
    @Test void missingClassificationNeverDefaultsFromProductName() {
        assertThrows(AuthFailure.class,()->policy.calculate(List.of(line("f","FNB",100000)),BigDecimal.ZERO,Map.of(),date));
        assertThrows(AuthFailure.class,()->policy.calculate(List.of(line("s","SURCHARGE",100000)),BigDecimal.ZERO,Map.of(),date));
    }
    @Test void discountAllocationStaysExactAndDoesNotDependOnDatabaseIds() {
        var lines=List.of(line("r","ROOM",100000),line("f","FNB",100000));
        var tax=policy.calculate(lines,new BigDecimal("10001"),Map.of("f","FNB_EXCLUDED"),date);
        var reverse=policy.calculate(List.of(lines.get(1),lines.get(0)),new BigDecimal("10001"),Map.of("f","FNB_EXCLUDED"),date);
        assertEquals(new BigDecimal("9500"),tax.get("vatAmount"));
        assertEquals(new BigDecimal("16537"),tax.get("totalVatAmount"));
        assertEquals(tax.get("totalAmount"),reverse.get("totalAmount"));
        var details=(List<Map<String,Object>>)tax.get("lines");
        assertEquals(new BigDecimal("10001"),details.stream().map(x->(BigDecimal)x.get("discount")).reduce(BigDecimal.ZERO,BigDecimal::add));
    }
    @Test void compensationIsCollectedWithoutVatAndOutsideTheInvoice() {
        var tax=policy.calculate(List.of(line("r","ROOM",100000),line("s","SURCHARGE",20000)),BigDecimal.ZERO,
            Map.of("s","FEE_COMPENSATION"),date);
        assertEquals(BigDecimal.ZERO,tax.get("vatAmount"));
        assertEquals(new BigDecimal("7407"),tax.get("totalVatAmount"));
        assertEquals(new BigDecimal("20000"),tax.get("nonInvoiceAmount"));
        assertEquals(new BigDecimal("120000"),tax.get("totalAmount"));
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

    @Test void extractsRoomVatWithoutIncreasingGrossEvenWhenDongRoundingIsAsymmetric() {
        var tax = policy.calculate(List.of(line("r", "ROOM", 7)), BigDecimal.ZERO, Map.of(), date);
        var room = ((List<Map<String,Object>>) tax.get("lines")).get(0);

        assertEquals("INCLUSIVE", room.get("priceBasis"));
        assertEquals(new BigDecimal("6"), room.get("base"));
        assertEquals(BigDecimal.ONE, room.get("vat"));
        assertEquals(BigDecimal.ZERO, tax.get("vatAmount"));
        assertEquals(new BigDecimal("7"), tax.get("totalAmount"));
    }

    @Test void paymentReceiptPutsVatInLinePricesAndAppliesTheGrossDiscountOnce() {
        var lines = List.of(line("r", "ROOM", 108000), line("f", "FNB", 20000));
        var snapshot = policy.calculate(lines, new BigDecimal("12800"), Map.of("f", "FNB_EXCLUDED"), date);
        var receipt = CheckoutService.paymentReceipt(lines, snapshot, new BigDecimal("117000"));
        var receiptLines = (List<Map<String,Object>>) receipt.get("lines");

        assertEquals(new BigDecimal("108000"), receiptLines.get(0).get("amount"));
        assertEquals(new BigDecimal("22000"), receiptLines.get(1).get("amount"));
        assertEquals(new BigDecimal("130000"), receipt.get("grossAmount"));
        assertEquals(new BigDecimal("13000"), receipt.get("discountAmount"));
        assertEquals(BigDecimal.ZERO, receipt.get("vatAddedAmount"));
        assertEquals(new BigDecimal("1800"), snapshot.get("vatAmount"));
        assertEquals(new BigDecimal("9000"), snapshot.get("totalVatAmount"));
    }

    @Test void paymentReceiptKeepsTheCollectionTotalFromAnOlderExclusiveSnapshot() {
        var lines = List.of(line("r", "ROOM", 100000));
        var oldSnapshot = Map.of("priceBasis", "EXCLUSIVE", "lines", List.of(Map.of("sourceKey", "r", "rate", 8,
            "amount", 100000, "total", 97200)));
        var receipt = CheckoutService.paymentReceipt(lines, oldSnapshot, new BigDecimal("97200"));

        assertEquals(new BigDecimal("108000"), receipt.get("grossAmount"));
        assertEquals(new BigDecimal("10800"), receipt.get("discountAmount"));
        assertEquals(BigDecimal.ZERO, receipt.get("vatAddedAmount"));
        assertNull(CheckoutService.paymentReceipt(lines, oldSnapshot, new BigDecimal("90000")));
    }
}
