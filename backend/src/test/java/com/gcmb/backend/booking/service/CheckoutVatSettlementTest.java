package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CheckoutVatSettlementTest {
    private final CheckoutVatPolicy policy = new CheckoutVatPolicy(true);
    private static final LocalDate DATE = LocalDate.of(2026, 11, 1);

    @Test
    void extractsIncludedVatAndKeepsCompensationOutsideInvoice() {
        var items = List.of(line("ROOM", "", "room", 108000), line("FNB", "", "food", 10800),
            line("FNB", "FNB_EXCLUDED", "drink", 11000), line("SURCHARGE", "FEE_SERVICE", "overtime", 1080),
            line("SURCHARGE", "FEE_COMPENSATION", "damage", 5000));
        var snapshot = policy.calculate(items, BigDecimal.ZERO, Map.of("food", "FNB_STANDARD"), DATE);
        assertThat(snapshot).containsEntry("totalAmount", new BigDecimal("135880"))
            .containsEntry("totalVatAmount", new BigDecimal("9880")).containsEntry("vatAmount", BigDecimal.ZERO)
            .containsEntry("nonInvoiceAmount", new BigDecimal("5000"));
        assertThat(snapshot.get("lines").toString()).contains("invoiceEligible=false", "OUTSIDE_VAT", "rate=10", "rate=8");
        assertThat(items.get(0)).doesNotContainKey("discount");
    }

    @Test
    @SuppressWarnings("unchecked")
    void distributesTheRoundingRemainderOnceAndKeepsTheSettledTotalStable() {
        var room = line("ROOM", "", "room", 101);
        var fnb = line("FNB", "FNB_STANDARD", "fnb", 100);
        var first = policy.calculate(List.of(room, fnb), BigDecimal.ONE, null, DATE);
        var second = policy.calculate(List.of(fnb, room), BigDecimal.ONE, null, DATE);
        assertThat(first).isEqualTo(second).containsEntry("totalAmount", new BigDecimal("200"));
        var lines = (List<Map<String, Object>>) first.get("lines");
        assertThat(lines).filteredOn(item -> "room".equals(item.get("sourceKey"))).singleElement()
            .satisfies(item -> assertThat(item).containsEntry("discount", BigDecimal.ONE).containsEntry("total", new BigDecimal("100")));
    }

    @Test
    void allowsAZeroChargeAndRejectsInvalidDiscounts() {
        var room = List.of(line("ROOM", "", "room", 0));
        assertThat(policy.calculate(room, BigDecimal.ZERO, null, DATE)).containsEntry("totalAmount", BigDecimal.ZERO);
        for (var discount : List.of(BigDecimal.ONE, BigDecimal.ONE.negate())) {
            assertThat(assertThrows(AuthFailure.class, () -> policy.calculate(room, discount, null, DATE)))
                .hasMessageContaining("chiết khấu không hợp lệ");
        }
    }

    @ParameterizedTest
    @CsvSource({"FNB,ROOM_ENTERTAINMENT,100,1,Phân loại VAT", "SURCHARGE,FNB_STANDARD,100,1,Phân loại VAT",
        "ROOM,'',-1,1,Dòng thanh toán", "ROOM,'',1,0,Dòng thanh toán"})
    void rejectsWrongTaxProfilesAndInvalidInputs(String category, String profile, int amount, int quantity, String message) {
        var row = new LinkedHashMap<>(line(category, profile, "charge", amount));
        row.put("quantity", quantity);
        assertThat(assertThrows(AuthFailure.class, () -> policy.calculate(List.of(row), BigDecimal.ZERO, Map.of(), DATE)))
            .hasMessageContaining(message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2025-12-31", "2027-01-01"})
    void refusesUnreviewedVatPeriods(String date) {
        assertThat(assertThrows(AuthFailure.class, () -> policy.calculate(List.of(), BigDecimal.ZERO, null, LocalDate.parse(date))))
            .hasMessageContaining("chính sách VAT");
    }

    @Test
    void derivesStableTaxKeysFromStoredChargeAndOrderReferences() {
        var id = UUID.randomUUID();
        assertThat(CheckoutVatPolicy.key(Map.of("taxKey", "explicit", "sourceKey", "old"), 4)).isEqualTo("explicit");
        assertThat(CheckoutVatPolicy.key(Map.of("sourceKey", "old"), 4)).isEqualTo("old");
        assertThat(CheckoutVatPolicy.key(Map.of("category", "FNB", "orderId", id), 4)).isEqualTo("FNB:" + id);
        assertThat(CheckoutVatPolicy.key(Map.of("category", "SURCHARGE", "chargeId", id), 4)).isEqualTo("SURCHARGE:" + id);
        assertThat(CheckoutVatPolicy.key(Map.of("category", "ROOM"), 4)).isEqualTo("ROOM:4");
        assertThat(CheckoutVatPolicy.vatOn(new BigDecimal("1005"), 10)).isEqualByComparingTo("101");
    }

    private static Map<String, Object> line(String category, String profile, String key, int amount) {
        return Map.of("category", category, "vatProfile", profile, "taxKey", key, "amount", amount, "quantity", 1, "unitPrice", amount);
    }
}
