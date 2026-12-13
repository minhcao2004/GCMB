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
    @Test void roomAndServiceSurchargeUseTheConfiguredRate() {
        var tax=policy.calculate(List.of(line("r","ROOM",108000),line("s","SURCHARGE",54000)),
            BigDecimal.ZERO,Map.of("s","FEE_SERVICE"),date);
        assertEquals(BigDecimal.ZERO,tax.get("vatAmount"));
        assertEquals(new BigDecimal("12000"),tax.get("embeddedVatAmount"));
        assertEquals(new BigDecimal("12000"),tax.get("totalVatAmount"));
        assertEquals(new BigDecimal("162000"),tax.get("totalAmount"));
    }
    @Test void checkoutStoresFoodVatAtTheRoomRateOnTheAggregateAfterDiscount() {
        var lines = List.of(line("r", "ROOM", 108000), line("f1", "FNB", 10000), line("f2", "FNB", 10000));
        var discount = new BigDecimal("12800");
        var total = new BigDecimal("115200");
        var snapshot = policy.calculate(lines, discount, null, date);
        var taxLines = (List<Map<String, Object>>) snapshot.get("lines");

        assertEquals(1, taxLines.size());
        assertEquals("ROOM", taxLines.get(0).get("category"));
        assertEquals(new BigDecimal("10800"), taxLines.get(0).get("discount"));
        assertEquals(new BigDecimal("7200"), taxLines.get(0).get("vat"));
        var food = (Map<?, ?>) snapshot.get("fnb");
        assertEquals(taxLines.get(0).get("rate"), food.get("rate"));
        assertEquals("8%", policy.configuration().get("fnbRate"));
        assertEquals(new BigDecimal("20000"), food.get("amount"));
        assertEquals(new BigDecimal("2000"), food.get("discount"));
        assertEquals(new BigDecimal("16667"), food.get("base"));
        assertEquals(new BigDecimal("1333"), food.get("vat"));
        assertEquals(new BigDecimal("18000"), food.get("total"));
        assertEquals(snapshot, policy.calculate(lines, discount, Map.of("f1", "FNB_EXCLUDED"), date));
        assertEquals(BigDecimal.ZERO, snapshot.get("nonInvoiceAmount"));
        assertEquals(BigDecimal.ZERO, snapshot.get("vatAmount"));
        assertEquals(new BigDecimal("8533"), snapshot.get("embeddedVatAmount"));
        assertEquals(new BigDecimal("8533"), snapshot.get("totalVatAmount"));
        assertEquals(total, snapshot.get("totalAmount"));

        var receipt = CheckoutService.paymentReceipt(lines, snapshot, total);
        assertNotNull(receipt);
        assertEquals(new BigDecimal("128000"), receipt.get("grossAmount"));
        assertEquals(discount, receipt.get("discountAmount"));
        var receiptLines = (List<Map<String, Object>>) receipt.get("lines");
        assertEquals(3, receiptLines.size());
        assertEquals(new BigDecimal("10000"), receiptLines.get(1).get("amount"));
        assertEquals(new BigDecimal("10000"), receiptLines.get(2).get("amount"));
    }

    @Test void stillRejectsMissingSurchargeClassification() {
        assertThrows(AuthFailure.class, () -> policy.calculate(List.of(line("s", "SURCHARGE", 100000)), BigDecimal.ZERO, Map.of(), date));
    }
    @Test void discountAllocationStaysExactAndDoesNotDependOnDatabaseIds() {
        var lines=List.of(line("r","ROOM",100000),line("s","SURCHARGE",100000));
        var tax=policy.calculate(lines,new BigDecimal("10001"),Map.of("s","FEE_SERVICE"),date);
        var reverse=policy.calculate(List.of(lines.get(1),lines.get(0)),new BigDecimal("10001"),Map.of("s","FEE_SERVICE"),date);
        assertEquals(BigDecimal.ZERO,tax.get("vatAmount"));
        assertEquals(new BigDecimal("14074"),tax.get("totalVatAmount"));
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

    @Test void paymentReceiptKeepsListedPricesAndAppliesTheGrossDiscountOnce() {
        var lines = List.of(line("r", "ROOM", 108000), line("s", "SURCHARGE", 20000));
        var snapshot = policy.calculate(lines, new BigDecimal("12800"), Map.of("s", "FEE_SERVICE"), date);
        var receipt = CheckoutService.paymentReceipt(lines, snapshot, new BigDecimal("115200"));
        var receiptLines = (List<Map<String,Object>>) receipt.get("lines");

        assertEquals(new BigDecimal("108000"), receiptLines.get(0).get("amount"));
        assertEquals(new BigDecimal("20000"), receiptLines.get(1).get("amount"));
        assertEquals(new BigDecimal("128000"), receipt.get("grossAmount"));
        assertEquals(new BigDecimal("12800"), receipt.get("discountAmount"));
        assertEquals(BigDecimal.ZERO, receipt.get("vatAddedAmount"));
        assertEquals(BigDecimal.ZERO, snapshot.get("vatAmount"));
        assertEquals(new BigDecimal("8533"), snapshot.get("totalVatAmount"));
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
