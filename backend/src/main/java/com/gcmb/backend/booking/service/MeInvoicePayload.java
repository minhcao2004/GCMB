package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Component;

/** Translate the immutable VAT snapshot captured before customer payment. */
@Component
public class MeInvoicePayload {
    public record Command(Long version,String series,LocalDate invoiceDate,
        Map<String,String> vatRates,Boolean confirmed,String previewHash) {}

    Map<String,Object> build(UUID bookingId,Map<String,Object> request,Map<String,Object> bill,
            List<Map<String,Object>> lines,Command input,MeInvoiceSettings settings) {
        if(input==null||input.invoiceDate()==null||input.series()==null||!input.series().matches("[A-Za-z0-9-]{1,30}"))
            throw fail("Chọn ký hiệu và ngày hóa đơn hợp lệ.");
        if(!"SETTLED".equals(bill.get("status")))throw fail("Chỉ xuất hóa đơn sau khi thanh toán hoàn tất.");
        if(!(bill.get("vatSnapshot") instanceof Map))throw fail(
            "Bill lịch sử chưa chốt VAT trước thu tiền. Không cộng thuế hồi tố; cần kế toán xử lý riêng.");
        var snapshot=(Map<String,Object>)bill.get("vatSnapshot");
        if(!"EXCLUSIVE".equals(snapshot.get("priceBasis"))||!"DEDUCTION".equals(snapshot.get("method")))
            throw fail("Cơ sở tính VAT của bill không phù hợp.");
        if(input.vatRates()!=null&&!input.vatRates().isEmpty())throw fail(
            "Thuế suất đã chốt khi thu tiền, không được đổi ở bước phát hành.");
        if(money(snapshot.get("totalAmount")).compareTo(money(bill.get("amount")))!=0
                ||money(snapshot.get("gross")).compareTo(money(bill.get("grossAmount")))!=0
                ||money(snapshot.get("discount")).compareTo(money(bill.get("discountAmount")))!=0)
            throw fail("Snapshot VAT không khớp bill đã thu.");
        if(!settings.mock()&&!Objects.toString(request.get("taxCode"),"").isBlank()
                &&Objects.toString(request.get("buyerAddress"),"").isBlank())
            throw fail("Người mua có mã số thuế cần địa chỉ hợp lệ trước khi phát hành.");
        var frozen=(List<Map<String,Object>>)snapshot.get("lines");
        if(frozen==null||frozen.size()!=lines.size())throw fail("Dòng bill không khớp snapshot VAT.");
        var saved=new HashMap<String,Map<String,Object>>();
        for(var row:frozen)if(saved.put(Objects.toString(row.get("sourceKey")),row)!=null)throw fail("Trùng dòng snapshot VAT.");
        var details=new ArrayList<Map<String,Object>>();
        var taxGroups=new LinkedHashMap<String,BigDecimal[]>();
        BigDecimal sale=BigDecimal.ZERO,discount=BigDecimal.ZERO,base=BigDecimal.ZERO,vat=BigDecimal.ZERO;
        int position=0;
        for(var line:lines) {
            var row=saved.get(Objects.toString(line.get("taxKey")));
            if(row==null||money(row.get("amount")).compareTo(money(line.get("amount")))!=0
                    ||decimal(row.get("quantity")).compareTo(decimal(line.get("quantity")))!=0)
                throw fail("Nội dung dòng bill khác snapshot VAT đã thu.");
            if(!Boolean.TRUE.equals(row.get("invoiceEligible")))continue;
            BigDecimal amount=money(row.get("amount")),cut=money(row.get("discount"));
            BigDecimal rowBase=money(row.get("base")),rowTax=money(row.get("vat"));
            int rate=((Number)row.get("rate")).intValue();
            if(amount.subtract(cut).compareTo(rowBase)!=0||rowBase.multiply(BigDecimal.valueOf(rate))
                    .movePointLeft(2).setScale(0,RoundingMode.HALF_UP).compareTo(rowTax)!=0)
                throw fail("Số tiền thuế trong snapshot không hợp lệ.");
            String rateName=rate+"%";BigDecimal quantity=decimal(line.get("quantity"));
            var item=new LinkedHashMap<String,Object>();
            item.put("ItemType",1);item.put("LineNumber",++position);item.put("SortOrder",position);
            item.put("ItemName",line.get("description"));item.put("Quantity",quantity);
            item.put("UnitPrice",amount.divide(quantity,6,RoundingMode.HALF_UP));
            item.put("AmountOC",amount);item.put("Amount",amount);
            item.put("DiscountAmountOC",cut);item.put("DiscountAmount",cut);
            item.put("AmountWithoutVATOC",rowBase);item.put("VATRateName",rateName);
            item.put("VATAmountOC",rowTax);item.put("VATAmount",rowTax);
            item.put("AmountAfterTax",rowBase.add(rowTax));details.add(item);
            var group=taxGroups.computeIfAbsent(rateName,key->new BigDecimal[]{BigDecimal.ZERO,BigDecimal.ZERO});
            group[0]=group[0].add(rowBase);group[1]=group[1].add(rowTax);
            sale=sale.add(amount);discount=discount.add(cut);base=base.add(rowBase);vat=vat.add(rowTax);
        }
        if(details.isEmpty())throw fail("Khoản bồi thường bằng tiền dùng chứng từ thu, không xuất hóa đơn GTGT qua luồng này.");
        BigDecimal total=base.add(vat);
        if(total.add(money(snapshot.get("nonInvoiceAmount"))).compareTo(money(bill.get("amount")))!=0)
            throw fail("Tổng hóa đơn thuế và khoản thu riêng không khớp tổng bill.");
        var payload=new LinkedHashMap<String,Object>();
        payload.put("RefID",bookingId.toString());payload.put("InvSeries",input.series());
        payload.put("InvoiceName","Hóa đơn giá trị gia tăng");payload.put("InvDate",input.invoiceDate().toString());
        payload.put("CurrencyCode","VND");payload.put("ExchangeRate",1);payload.put("PaymentMethodName","TM/CK");
        payload.put("SellerTaxCode",settings.mock()?"MO_PHONG":settings.sellerTaxCode);
        payload.put("SellerLegalName",settings.mock()?"GCMB - MÔ PHỎNG":settings.sellerName);
        payload.put("SellerAddress",settings.mock()?"MÔ PHỎNG":settings.sellerAddress);
        payload.put("BuyerLegalName",request.get("buyerName"));payload.put("BuyerTaxCode",request.get("taxCode"));
        payload.put("BuyerAddress",request.get("buyerAddress"));payload.put("BuyerEmail",request.get("contactEmail"));
        payload.put("IsSendEmail",false);payload.put("DiscountRate",0);
        payload.put("TotalSaleAmountOC",sale);payload.put("TotalSaleAmount",sale);
        payload.put("TotalDiscountAmountOC",discount);payload.put("TotalDiscountAmount",discount);
        payload.put("TotalAmountWithoutVATOC",base);payload.put("TotalAmountWithoutVAT",base);
        payload.put("TotalVATAmountOC",vat);payload.put("TotalVATAmount",vat);
        payload.put("TotalAmountOC",total);payload.put("TotalAmount",total);
        payload.put("TotalAmountInWords",InvoiceAmountWords.vnd(total));
        payload.put("InvoiceDetail",details);
        payload.put("TaxRateInfo",taxGroups.entrySet().stream().map(e->Map.of("VATRateName",e.getKey(),
            "AmountWithoutVATOC",e.getValue()[0],"VATAmountOC",e.getValue()[1])).toList());
        payload.put("OptionUserDefined",Map.of("MainCurrency","VND","AmountDecimalDigits","0",
            "AmountOCDecimalDigits","0","UnitPriceDecimalDigits","6","UnitPriceOCDecimalDigits","6",
            "QuantityDecimalDigits","6","CoefficientDecimalDigits","4","ExchangRateDecimalDigits","0"));
        return payload;
    }
    static BigDecimal decimal(Object value){return CheckoutVatPolicy.decimal(value);}
    static BigDecimal money(Object value){return CheckoutVatPolicy.money(value);}
    static AuthFailure fail(String message){return new AuthFailure(400,"form",message);}
}
