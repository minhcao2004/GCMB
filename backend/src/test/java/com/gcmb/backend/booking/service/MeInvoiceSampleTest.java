package com.gcmb.backend.booking.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class MeInvoiceSampleTest {
    @Test
    void rendersTheFrozenTaxBreakdownWithAVisibleSimulationLabelAndEscapedText() {
        var invoice = new ObjectMapper().readTree("""
            {"invoiceNumber":"MOCK-test","payload":{"InvSeries":"MOCK-2026","InvDate":"2026-12-03",
              "BuyerLegalName":"Người mua <script>alert(1)</script>","BuyerFullName":"Người đặt thử",
              "BuyerTaxCode":"0100000000","BuyerAddress":"Hà Nội","BuyerEmail":"buyer@example.invalid",
              "InvoiceDetail":[{"LineNumber":1,"ItemName":"Combo & giờ phòng","Quantity":1,"UnitPrice":100000,
                "DiscountAmountOC":0,"AmountWithoutVATOC":100000,"VATRateName":"8%","VATAmountOC":8000}],
              "TotalAmountWithoutVATOC":100000,"TotalVATAmountOC":8000,"TotalAmountOC":108000}}
            """);

        String html = MeInvoiceSample.render(invoice);

        assertTrue(html.contains("KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ"));
        assertTrue(html.contains("MOCK-test"));
        assertTrue(html.contains("0100000000"));
        assertTrue(html.contains("Người đặt thử"));
        assertTrue(html.contains("Combo &amp; giờ phòng"));
        assertTrue(html.contains("100.000 ₫"));
        assertTrue(html.contains("8.000 ₫"));
        assertTrue(html.contains("108.000 ₫"));
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(html.contains("<script>"));
    }
}
