package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class MeInvoicePayloadTest {
    final MeInvoiceSettings settings=new MeInvoiceSettings(true,"MOCK","sandbox","","","","",false,"");
    final MeInvoicePayload builder=new MeInvoicePayload();
    final UUID booking=UUID.randomUUID();
    final CheckoutVatPolicy policy=new CheckoutVatPolicy(true);
    static Map<String,Object> line(String key,String category,int amount) {
        return Map.of("id",key,"taxKey",key,"category",category,"description","Dịch vụ "+key,
            "quantity",1,"unitPrice",amount,"amount",amount);
    }
    Map<String,Object> bill(List<Map<String,Object>> lines,int discount,Map<String,String> profiles) {
        var tax=policy.calculate(lines,BigDecimal.valueOf(discount),profiles,LocalDate.of(2026,12,2));
        return Map.of("status","SETTLED","grossAmount",tax.get("gross"),"discountAmount",discount,
            "amount",tax.get("totalAmount"),"vatSnapshot",tax,"depositApplied",50000,"roundingAdjustment",400);
    }
    MeInvoicePayload.Command command(Map<String,String> rates) {
        return new MeInvoicePayload.Command(1L,"MOCK-2026",LocalDate.of(2026,12,2),rates,false,null);
    }
    Map<String,Object> build(Map<String,Object> bill,List<Map<String,Object>> lines,Map<String,String> rates) {
        return build(bill, lines, rates, settings);
    }
    Map<String,Object> build(Map<String,Object> bill,List<Map<String,Object>> lines,Map<String,String> rates,
            MeInvoiceSettings invoiceSettings) {
        return builder.build(booking,Map.of("buyerName","Đơn vị thử","customer","Người đặt thử","taxCode","0100000000",
                "buyerAddress","Địa chỉ thử","contactEmail","buyer@example.invalid"),
            bill,lines,command(rates),invoiceSettings);
    }
    MeInvoiceSettings sePay(String environment) {
        return new MeInvoiceSettings(true, "REAL", environment, "", "", "", "", true, "",
            MeInvoiceSettings.SEPAY, "fixture-client", "fixture-secret", UUID.randomUUID().toString());
    }
    @Test void previewJsonDoesNotRequireIssuanceConfirmation() {
        var command=new tools.jackson.databind.ObjectMapper().readValue("""
            {"version":1,"series":"MOCK-2026","invoiceDate":"2026-12-02"}
            """,MeInvoicePayload.Command.class);
        assertNull(command.confirmed());
        assertEquals(LocalDate.of(2026,12,2),command.invoiceDate());
    }
    @Test void extractsVatFromTheRoomPriceWithoutSubtractingDepositOrAddingSettlementRounding() {
        var lines=List.of(line("ROOM:a","ROOM",100000));
        var result=build(bill(lines,0,Map.of()),lines,Map.of());
        assertEquals(new BigDecimal("92593"),result.get("TotalAmountWithoutVATOC"));
        assertEquals(new BigDecimal("7407"),result.get("TotalVATAmountOC"));
        assertEquals(new BigDecimal("100000"),result.get("TotalAmountOC"));
        assertEquals("Người đặt thử", result.get("BuyerFullName"));
        assertEquals("Đơn vị thử", result.get("BuyerLegalName"));
        assertEquals("0100000000", result.get("BuyerTaxCode"));
        assertEquals(false,result.get("IsSendEmail"));
    }
    @Test void keepsMixedRatesAndTheDiscountOnHistoricalSnapshots() {
        var lines=List.of(line("ROOM:a","ROOM",100000),line("FNB:b","FNB",100000));
        var historicalBill = new HashMap<>(bill(lines, 10001, Map.of()));
        var snapshot = new HashMap<>((Map<String, Object>) historicalBill.get("vatSnapshot"));
        snapshot.remove("fnb");
        var savedLines = new ArrayList<>((List<Map<String, Object>>) snapshot.get("lines"));
        savedLines.add(Map.ofEntries(
            Map.entry("sourceKey", "FNB:b"), Map.entry("amount", 100000), Map.entry("quantity", 1),
            Map.entry("invoiceEligible", true), Map.entry("discount", 5001), Map.entry("invoiceAmount", 90909),
            Map.entry("invoiceDiscount", 4546), Map.entry("base", 86363), Map.entry("vat", 8636),
            Map.entry("rate", 10), Map.entry("priceBasis", "INCLUSIVE"), Map.entry("total", 94999)
        ));
        snapshot.put("lines", savedLines);
        snapshot.put("totalVatAmount", 15673);
        historicalBill.put("vatSnapshot", snapshot);

        var result = build(historicalBill, lines, Map.of());
        assertEquals(new BigDecimal("174326"),result.get("TotalAmountWithoutVATOC"));
        assertEquals(new BigDecimal("15673"),result.get("TotalVATAmountOC"));
        assertEquals(new BigDecimal("189999"),result.get("TotalAmountOC"));
        assertEquals(2,((List<?>)result.get("TaxRateInfo")).size());
    }
    @Test void excludesCashCompensationButKeepsCollectionReconciled() {
        var lines=List.of(line("ROOM:a","ROOM",100000),line("SURCHARGE:b","SURCHARGE",20000));
        var value=bill(lines,0,Map.of("SURCHARGE:b","FEE_COMPENSATION"));
        var result=build(value,lines,Map.of());
        assertEquals(new BigDecimal("120000"),value.get("amount"));
        assertEquals(new BigDecimal("100000"),result.get("TotalAmountOC"));
        assertEquals(1,((List<?>)result.get("InvoiceDetail")).size());
    }
    @ParameterizedTest
    @ValueSource(strings = {"sandbox", "production"})
    void includesTheDiscountedFoodTotalAtEightPercent(String environment) {
        var lines = List.of(line("ROOM:a", "ROOM", 108000), line("FNB:b", "FNB", 27000),
            line("FNB:c", "FNB", 27000), line("SURCHARGE:d", "SURCHARGE", 18000));
        var settledBill = bill(lines, 18000, Map.of("SURCHARGE:d", "FEE_COMPENSATION"));

        var result = build(settledBill, lines, Map.of(), sePay(environment));

        var invoiceLines = (List<Map<String,Object>>) result.get("InvoiceDetail");
        assertEquals(2, invoiceLines.size());
        var food = invoiceLines.get(1);
        assertEquals("Tiền món F&B", food.get("ItemName"));
        assertEquals("8%", food.get("VATRateName"));
        assertEquals(new BigDecimal("5000"), food.get("DiscountAmountOC"));
        assertEquals(new BigDecimal("48600"), food.get("AmountAfterTax"));
        assertEquals(new BigDecimal("3600"), food.get("VATAmountOC"));
        assertEquals(new BigDecimal("10800"), result.get("TotalVATAmountOC"));
        assertEquals(new BigDecimal("145800"), result.get("TotalAmountOC"));
        assertEquals(new BigDecimal("162000"), settledBill.get("amount"));
        assertEquals(2, ((List<?>) ((Map<?, ?>) settledBill.get("vatSnapshot")).get("lines")).size());
    }

    @Test void invoicesOlderUnissuedBillsUsingTheSettledFoodAmount() {
        var lines = List.of(line("ROOM:a", "ROOM", 108000), line("FNB:b", "FNB", 45000));
        var settledBill = new HashMap<>(bill(lines, 0, Map.of()));
        var snapshot = new HashMap<>((Map<String, Object>) settledBill.get("vatSnapshot"));
        snapshot.remove("fnb");
        snapshot.remove("embeddedVatAmount");
        snapshot.remove("totalVatAmount");
        settledBill.put("vatSnapshot", snapshot);

        var result = build(settledBill, lines, Map.of(), sePay("production"));

        var food = ((List<Map<String,Object>>) result.get("InvoiceDetail")).get(1);
        assertEquals("8%", food.get("VATRateName"));
        assertEquals(new BigDecimal("41667"), food.get("AmountWithoutVATOC"));
        assertEquals(new BigDecimal("3333"), food.get("VATAmountOC"));
        assertEquals(new BigDecimal("153000"), result.get("TotalAmountOC"));
        assertFalse(snapshot.containsKey("fnb"));
    }
    @Test void oldBillsAndChangingRatesAfterPaymentAreRejected() {
        var lines=List.of(line("ROOM:a","ROOM",100000));
        assertThrows(AuthFailure.class,()->build(Map.of("status","SETTLED"),lines,Map.of()));
        assertThrows(AuthFailure.class,()->build(bill(lines,0,Map.of()),lines,Map.of("ROOM:a","10%")));
    }

    @Test void keepsTheAmountAlreadyCollectedOnAnOlderExclusiveSnapshot() {
        var lines=List.of(line("ROOM:a","ROOM",100000));
        var row=Map.of("sourceKey","ROOM:a","amount",100000,"quantity",1,"invoiceEligible",true,
            "discount",0,"base",100000,"vat",8000,"rate",8);
        var snapshot=Map.of("priceBasis","EXCLUSIVE","method","DEDUCTION","gross",100000,"discount",0,
            "totalAmount",108000,"nonInvoiceAmount",0,"lines",List.of(row));
        var previous=Map.of("status","SETTLED","grossAmount",100000,"discountAmount",0,"amount",108000,"vatSnapshot",snapshot);

        assertEquals(new BigDecimal("108000"), build(previous,lines,Map.of()).get("TotalAmountOC"));
    }

    @Test void aBuyerMustHaveAnAddressATaxIdentifierAndAnEmail() {
        assertThrows(AuthFailure.class, () -> TaxInvoiceService.validateBuyer("Tên",null,"Địa chỉ","buyer@example.invalid"));
        assertThrows(AuthFailure.class, () -> TaxInvoiceService.validateBuyer("Tên","0100000000","","buyer@example.invalid"));
        assertThrows(AuthFailure.class, () -> TaxInvoiceService.validateBuyer("Tên","0100000000","Địa chỉ","sai"));
        var branch = TaxInvoiceService.validateBuyer("Tên","0100000000001","Địa chỉ","Buyer@example.invalid");
        assertEquals("0100000000-001", branch.taxCode());
        assertEquals("buyer@example.invalid", branch.email());
        assertEquals("012345678901", TaxInvoiceService.validateBuyer("Tên","012345678901","Địa chỉ","buyer@example.invalid").taxCode());
    }
    @Test void rejectsUnsettledOrChangedBillLines() {
        var lines=List.of(line("ROOM:a","ROOM",100000));
        var open=new HashMap<>(bill(lines,0,Map.of()));open.put("status","ISSUED");
        assertThrows(AuthFailure.class,()->build(open,lines,Map.of()));
        assertThrows(AuthFailure.class,()->build(bill(lines,0,Map.of()),
            List.of(line("ROOM:a","ROOM",99999)),Map.of()));
    }
    @Test void realModeRequiresConfirmedPricingAndProviderCredentials() {
        var incomplete=new MeInvoiceSettings(true,"REAL","production","","","","",false,"");
        assertThrows(AuthFailure.class,incomplete::requireReady);
        assertFalse(incomplete.description().containsKey("token"));
    }
    @Test void formatsIntegerDongAmountInWords() {
        assertEquals("Một trăm lẻ tám nghìn đồng chẵn.",InvoiceAmountWords.vnd(new BigDecimal("108000")));
        assertEquals("Một nghìn không trăm lẻ năm đồng chẵn.",InvoiceAmountWords.vnd(new BigDecimal("1005")));
        assertEquals("Hai mươi mốt đồng chẵn.",InvoiceAmountWords.vnd(new BigDecimal("21")));
        assertEquals("Không đồng chẵn.",InvoiceAmountWords.vnd(BigDecimal.ZERO));
    }
}
