package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.exception.AuthFailure;
import java.math.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** VAT deduction method for entertainment without karaoke. Room prices include VAT.
 * Policy reviewed for2026 under Decree174/2025 and the supplied business facts.
 * Food/drink classification is explicit; product names are never tax evidence.
 */
@Component
public class CheckoutVatPolicy {
    public final boolean enabled;
    public CheckoutVatPolicy(@Value("${CHECKOUT_VAT_ENABLED:false}") boolean enabled) {this.enabled=enabled;}
    public Map<String,Object> configuration() {
        return Map.of("enabled",enabled,"priceBasis","EXCLUSIVE","roomPriceBasis","INCLUSIVE","method","DEDUCTION",
            "validFrom","2026-01-01","validTo","2026-12-31","roomRate","8%",
            "reference","174/2025/NĐ-CP;48/2024/QH15;BTC156795");
    }
    public Map<String,Object> calculate(List<Map<String,Object>> source,BigDecimal discount,Map<String,String> profiles,LocalDate date) {
        if(date.isBefore(LocalDate.of(2026,1,1))||date.isAfter(LocalDate.of(2026,12,31)))
            throw fail("Cần đối chiếu và cập nhật chính sách VAT cho thời điểm này trước khi thu tiền.");
        var rows=new ArrayList<Map<String,Object>>();
        for(int i=0;i<source.size();i++) {
            var item=new LinkedHashMap<String,Object>(source.get(i));
            String key=key(item,i),category=Objects.toString(item.get("category"),"");
            String profile="ROOM".equals(category)?"ROOM_ENTERTAINMENT":Objects.toString(item.get("vatProfile"),"");
            if(profile.isBlank()&&profiles!=null) profile=profiles.getOrDefault(key,"");
            int rate;boolean invoice=true;
            if("ROOM".equals(category)&&"ROOM_ENTERTAINMENT".equals(profile)) rate=8;
            else if("FNB".equals(category)&&"FNB_STANDARD".equals(profile)) rate=8;
            else if("FNB".equals(category)&&"FNB_EXCLUDED".equals(profile)) rate=10;
            else if("SURCHARGE".equals(category)&&"FEE_SERVICE".equals(profile)) rate=8;
            else if("SURCHARGE".equals(category)&&"FEE_COMPENSATION".equals(profile)){rate=0;invoice=false;}
            else throw fail("Phân loại VAT cho từng dòng F&B/phụ thu trước khi thanh toán; không suy đoán từ tên mặt hàng.");
            if(money(item.get("amount")).signum()<0 || decimal(item.get("quantity")).signum()<=0)
                throw fail("Dòng thanh toán không hợp lệ để tính VAT.");
            item.put("sourceKey",key);item.put("profile",profile);item.put("rate",rate);item.put("invoiceEligible",invoice);
            rows.add(item);
        }
        BigDecimal gross=rows.stream().map(x->money(x.get("amount"))).reduce(BigDecimal.ZERO,BigDecimal::add);
        if(gross.signum()<0 || discount.signum()<0 || discount.compareTo(gross)>0) throw fail("Số tiền trước thuế/chiết khấu không hợp lệ.");
        // Stable economic ordering, independent of IDs created when checkout fees
        // and overtime become persisted charge rows.
        rows.sort(Comparator.comparing(x->x.get("category")+"|"+x.get("profile")+"|"+money(x.get("amount")).toPlainString()
            +"|"+decimal(x.get("quantity")).stripTrailingZeros().toPlainString()+"|"+decimal(x.get("unitPrice")).stripTrailingZeros().toPlainString()));
        var fractions=new ArrayList<BigDecimal>();BigDecimal assigned=BigDecimal.ZERO;
        for(var item:rows) {
            BigDecimal exact=gross.signum()==0?BigDecimal.ZERO:discount.multiply(money(item.get("amount"))).divide(gross,20,RoundingMode.HALF_UP);
            BigDecimal whole=exact.setScale(0,RoundingMode.DOWN);item.put("discount",whole);
            fractions.add(exact.subtract(whole));assigned=assigned.add(whole);
        }
        var order=new ArrayList<Integer>();for(int i=0;i<rows.size();i++)order.add(i);
        order.sort(Comparator.<Integer,BigDecimal>comparing(fractions::get).reversed().thenComparingInt(i->i));
        int remaining=discount.subtract(assigned).intValueExact();
        for(int i=0;i<remaining;i++){var item=rows.get(order.get(i));item.put("discount",money(item.get("discount")).add(BigDecimal.ONE));}
        BigDecimal addedVat = BigDecimal.ZERO;
        BigDecimal embeddedVat = BigDecimal.ZERO;
        BigDecimal nonInvoice = BigDecimal.ZERO;
        for (var item : rows) {
            BigDecimal listedAmount = money(item.get("amount"));
            BigDecimal discountedAmount = listedAmount.subtract(money(item.get("discount")));
            int rate = ((Number) item.get("rate")).intValue();
            boolean vatIncluded = "ROOM".equals(item.get("category"));
            BigDecimal invoiceAmount = vatIncluded ? netFromGross(listedAmount, rate) : listedAmount;
            BigDecimal base = vatIncluded ? netFromGross(discountedAmount, rate) : discountedAmount;
            BigDecimal tax = vatIncluded ? discountedAmount.subtract(base) : vatOn(base, rate);
            BigDecimal lineAddedVat = vatIncluded ? BigDecimal.ZERO : tax;
            item.put("priceBasis", vatIncluded ? "INCLUSIVE" : "EXCLUSIVE");
            item.put("invoiceAmount", invoiceAmount);
            item.put("invoiceDiscount", invoiceAmount.subtract(base));
            item.put("base", base);
            item.put("vat", tax);
            item.put("total", discountedAmount.add(lineAddedVat));
            item.put("vatAddedAmount", lineAddedVat);
            addedVat = addedVat.add(lineAddedVat);
            if (vatIncluded) embeddedVat = embeddedVat.add(tax);
            if (!Boolean.TRUE.equals(item.get("invoiceEligible"))) nonInvoice = nonInvoice.add(base);
        }
        var snapshot=new LinkedHashMap<String,Object>();
        snapshot.put("priceBasis","EXCLUSIVE");snapshot.put("method","DEDUCTION");snapshot.put("taxDate",date.toString());
        snapshot.put("reference","174/2025/NĐ-CP;BTC156795");snapshot.put("gross",gross);snapshot.put("discount",discount);
        // Keep the V85/V86 bill identities for the amount to collect. Fiscal price bases live on individual lines.
        snapshot.put("preTaxAmount", gross.subtract(discount));
        snapshot.put("vatAmount", addedVat);
        snapshot.put("roomPriceBasis", "INCLUSIVE");
        snapshot.put("embeddedVatAmount", embeddedVat);
        snapshot.put("totalVatAmount", embeddedVat.add(addedVat));
        snapshot.put("totalAmount", gross.subtract(discount).add(addedVat));
        snapshot.put("nonInvoiceAmount", nonInvoice);
        snapshot.put("lines", rows);
        return snapshot;
    }

    static BigDecimal netFromGross(BigDecimal gross, int rate) {
        return gross.movePointRight(2).divide(BigDecimal.valueOf(100L + rate), 0, RoundingMode.HALF_UP);
    }

    static BigDecimal vatOn(BigDecimal net, int rate) {
        return net.multiply(BigDecimal.valueOf(rate)).movePointLeft(2).setScale(0, RoundingMode.HALF_UP);
    }
    public static String key(Map<String,Object> line,int index) {
        if(line.get("taxKey")!=null)return line.get("taxKey").toString();
        if(line.get("sourceKey")!=null)return line.get("sourceKey").toString();
        Object origin=line.get("orderId")!=null?line.get("orderId"):line.get("chargeId");
        return line.get("category")+":"+(origin==null?index:origin);
    }
    static BigDecimal decimal(Object value){return value==null?BigDecimal.ZERO:new BigDecimal(value.toString());}
    static BigDecimal money(Object value){return decimal(value).setScale(0,RoundingMode.UNNECESSARY);}
    static AuthFailure fail(String message){return new AuthFailure(400,"form",message);}
}
