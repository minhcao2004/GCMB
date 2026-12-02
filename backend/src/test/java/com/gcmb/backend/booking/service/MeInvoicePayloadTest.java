package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MeInvoicePayloadTest {
    final MeInvoiceSettings settings=new MeInvoiceSettings(true,"MOCK","sandbox","","","","",false);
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
        return builder.build(booking,Map.of("buyerName","Khách thử","taxCode","","buyerAddress","","contactEmail",""),
            bill,lines,command(rates),settings);
    }
    @Test void previewJsonDoesNotRequireIssuanceConfirmation() {
        var command=new tools.jackson.databind.ObjectMapper().readValue("""
            {"version":1,"series":"MOCK-2026","invoiceDate":"2026-12-02"}
            """,MeInvoicePayload.Command.class);
        assertNull(command.confirmed());
        assertEquals(LocalDate.of(2026,12,2),command.invoiceDate());
    }
    @Test void usesVatAddedBeforePaymentWithoutSubtractingDepositOrAddingSettlementRounding() {
        var lines=List.of(line("ROOM:a","ROOM",100000));
        var result=build(bill(lines,0,Map.of()),lines,Map.of());
        assertEquals(new BigDecimal("100000"),result.get("TotalAmountWithoutVATOC"));
        assertEquals(new BigDecimal("8000"),result.get("TotalVATAmountOC"));
        assertEquals(new BigDecimal("108000"),result.get("TotalAmountOC"));
        assertEquals(false,result.get("IsSendEmail"));
    }
    @Test void keepsMixedRatesAndTheDiscountFrozenAtCheckout() {
        var lines=List.of(line("ROOM:a","ROOM",100000),line("FNB:b","FNB",100000));
        var result=build(bill(lines,10001,Map.of("FNB:b","FNB_EXCLUDED")),lines,Map.of());
        assertEquals(new BigDecimal("189999"),result.get("TotalAmountWithoutVATOC"));
        assertEquals(new BigDecimal("17100"),result.get("TotalVATAmountOC"));
        assertEquals(new BigDecimal("207099"),result.get("TotalAmountOC"));
        assertEquals(2,((List<?>)result.get("TaxRateInfo")).size());
    }
    @Test void excludesCashCompensationButKeepsCollectionReconciled() {
        var lines=List.of(line("ROOM:a","ROOM",100000),line("SURCHARGE:b","SURCHARGE",20000));
        var value=bill(lines,0,Map.of("SURCHARGE:b","FEE_COMPENSATION"));
        var result=build(value,lines,Map.of());
        assertEquals(new BigDecimal("128000"),value.get("amount"));
        assertEquals(new BigDecimal("108000"),result.get("TotalAmountOC"));
        assertEquals(1,((List<?>)result.get("InvoiceDetail")).size());
    }
    @Test void oldBillsAndChangingRatesAfterPaymentAreRejected() {
        var lines=List.of(line("ROOM:a","ROOM",100000));
        assertThrows(AuthFailure.class,()->build(Map.of("status","SETTLED"),lines,Map.of()));
        assertThrows(AuthFailure.class,()->build(bill(lines,0,Map.of()),lines,Map.of("ROOM:a","10%")));
    }
    @Test void rejectsUnsettledOrChangedBillLines() {
        var lines=List.of(line("ROOM:a","ROOM",100000));
        var open=new HashMap<>(bill(lines,0,Map.of()));open.put("status","ISSUED");
        assertThrows(AuthFailure.class,()->build(open,lines,Map.of()));
        assertThrows(AuthFailure.class,()->build(bill(lines,0,Map.of()),
            List.of(line("ROOM:a","ROOM",99999)),Map.of()));
    }
    @Test void realModeRequiresConfirmedPricingAndProviderCredentials() {
        var incomplete=new MeInvoiceSettings(true,"REAL","production","","","","",false);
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
