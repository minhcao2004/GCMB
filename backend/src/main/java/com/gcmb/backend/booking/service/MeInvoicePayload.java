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
        Map<String,String> vatRates,Boolean confirmed,String previewHash,Boolean useSandboxBuyer) {
        public Command(Long version, String series, LocalDate invoiceDate, Map<String,String> vatRates,
                Boolean confirmed, String previewHash) {
            this(version, series, invoiceDate, vatRates, confirmed, previewHash, null);
        }
    }

    Map<String,Object> build(UUID bookingId,Map<String,Object> request,Map<String,Object> bill,
            List<Map<String,Object>> lines,Command input,MeInvoiceSettings settings) {
        if(input==null||input.invoiceDate()==null||input.series()==null||!input.series().matches("[A-Za-z0-9-]{1,30}"))
            throw fail("Chọn ký hiệu và ngày hóa đơn hợp lệ.");
        if (!settings.mock() && !settings.templateSeries.isBlank() && !settings.templateSeries.equals(input.series()))
            throw fail("Chọn ký hiệu mẫu hóa đơn GTGT đã cấu hình cho nhà cung cấp.");
        if(!"SETTLED".equals(bill.get("status")))throw fail("Chỉ xuất hóa đơn sau khi thanh toán hoàn tất.");
        if(!(bill.get("vatSnapshot") instanceof Map))throw fail(
            "Bill lịch sử chưa chốt VAT trước thu tiền. Không cộng thuế hồi tố; cần kế toán xử lý riêng.");
        var snapshot=(Map<String,Object>)bill.get("vatSnapshot");
        if (!"EXCLUSIVE".equals(snapshot.get("priceBasis")) || !"DEDUCTION".equals(snapshot.get("method")))
            throw fail("Cơ sở tính VAT của bill không phù hợp.");
        if(input.vatRates()!=null&&!input.vatRates().isEmpty())throw fail(
            "Thuế suất đã chốt khi thu tiền, không được đổi ở bước phát hành.");
        if(money(snapshot.get("totalAmount")).compareTo(money(bill.get("amount")))!=0
                ||money(snapshot.get("gross")).compareTo(money(bill.get("grossAmount")))!=0
                ||money(snapshot.get("discount")).compareTo(money(bill.get("discountAmount")))!=0)
            throw fail("Snapshot VAT không khớp bill đã thu.");
        var buyer = TaxInvoiceService.validateBuyer(Objects.toString(request.get("buyerName"), null),
            Objects.toString(request.get("taxCode"), null), Objects.toString(request.get("buyerAddress"), null),
            Objects.toString(request.get("contactEmail"), null));
        var frozen=(List<Map<String,Object>>)snapshot.get("lines");
        if(frozen==null||frozen.size()>lines.size())throw fail("Dòng bill không khớp snapshot VAT.");
        var saved=new HashMap<String,Map<String,Object>>();
        for (var row : frozen) {
            if (saved.put(Objects.toString(row.get("sourceKey")), row) != null) throw fail("Trùng dòng snapshot VAT.");
        }
        var invoiceLines = withFoodTotal(lines, saved, frozen, snapshot);
        var details=new ArrayList<Map<String,Object>>();
        var taxGroups=new LinkedHashMap<String,BigDecimal[]>();
        BigDecimal sale=BigDecimal.ZERO,discount=BigDecimal.ZERO,base=BigDecimal.ZERO,vat=BigDecimal.ZERO;
        int position=0;
        for(var line:invoiceLines) {
            var row=saved.remove(Objects.toString(line.get("taxKey")));
            if(row==null||money(row.get("amount")).compareTo(money(line.get("amount")))!=0
                    ||decimal(row.get("quantity")).compareTo(decimal(line.get("quantity")))!=0)
                throw fail("Nội dung dòng bill khác snapshot VAT đã thu.");
            if(!Boolean.TRUE.equals(row.get("invoiceEligible")))continue;
            BigDecimal price=money(row.get("amount")),discountFromPrice=money(row.get("discount"));
            BigDecimal rowBase=money(row.get("base")),rowTax=money(row.get("vat"));
            int rate=((Number)row.get("rate")).intValue();
            BigDecimal amount = price, cut = discountFromPrice;
            if ("INCLUSIVE".equals(row.get("priceBasis"))) {
                BigDecimal payable = price.subtract(discountFromPrice);
                amount = money(row.get("invoiceAmount"));
                cut = money(row.get("invoiceDiscount"));
                if (amount.compareTo(CheckoutVatPolicy.netFromGross(price, rate)) != 0
                        || rowBase.compareTo(CheckoutVatPolicy.netFromGross(payable, rate)) != 0
                        || rowBase.add(rowTax).compareTo(payable) != 0) {
                    throw fail("Tiền hàng và thuế đã gồm trong giá không khớp snapshot VAT.");
                }
            } else if (rowBase.multiply(BigDecimal.valueOf(rate)).movePointLeft(2)
                    .setScale(0, RoundingMode.HALF_UP).compareTo(rowTax) != 0) {
                throw fail("Số tiền thuế trong snapshot không hợp lệ.");
            }
            if (cut.signum() < 0 || amount.subtract(cut).compareTo(rowBase) != 0) {
                throw fail("Tiền hàng và chiết khấu trên hóa đơn GTGT không khớp snapshot VAT.");
            }
            String rateName=rate+"%";BigDecimal quantity=decimal(line.get("quantity"));
            var item=new LinkedHashMap<String,Object>();
            item.put("ItemType",1);item.put("LineNumber",++position);item.put("SortOrder",position);
            item.put("ItemName",line.get("description"));item.put("Quantity",quantity);
            putIfPresent(item, "UnitName", line, "unitName");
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
        if (!saved.isEmpty()) throw fail("Dòng bill không khớp snapshot VAT.");
        if(details.isEmpty())throw fail("Khoản bồi thường bằng tiền dùng chứng từ thu, không xuất hóa đơn GTGT qua luồng này.");
        BigDecimal total=base.add(vat);
        if(total.add(money(snapshot.get("nonInvoiceAmount"))).compareTo(money(bill.get("amount")))!=0)
            throw fail("Tổng hóa đơn thuế và khoản thu riêng không khớp tổng bill.");
        if (snapshot.containsKey("totalVatAmount") && vat.compareTo(money(snapshot.get("totalVatAmount"))) != 0) {
            throw fail("Tổng tiền VAT không khớp snapshot đã thu.");
        }
        var payload=new LinkedHashMap<String,Object>();
        payload.put("RefID",bookingId.toString());payload.put("InvSeries",input.series());
        payload.put("InvoiceName","Hóa đơn giá trị gia tăng");payload.put("InvDate",input.invoiceDate().toString());
        payload.put("CurrencyCode","VND");payload.put("ExchangeRate",1);payload.put("PaymentMethodName","TM/CK");
        putIfPresent(payload, "RoomNo", bill, "roomCode");
        putIfPresent(payload, "CheckIn", bill, "checkInDate");
        putIfPresent(payload, "CheckOut", bill, "checkOutDate");
        payload.put("SellerTaxCode",settings.mock()?"MO_PHONG":settings.sellerTaxCode);
        payload.put("SellerLegalName",settings.mock()?"GCMB - MÔ PHỎNG":settings.sellerName);
        payload.put("SellerAddress",settings.mock()?"MÔ PHỎNG":settings.sellerAddress);
        String customer = Objects.toString(request.get("customer"), "");
        payload.put("BuyerFullName", customer.isBlank() ? buyer.name() : customer);
        payload.put("BuyerLegalName", buyer.name()); payload.put("BuyerTaxCode", buyer.taxCode());
        payload.put("BuyerAddress", buyer.address()); payload.put("BuyerEmail", buyer.email());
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

    private static List<Map<String,Object>> withFoodTotal(List<Map<String,Object>> lines,
            Map<String,Map<String,Object>> saved, List<Map<String,Object>> frozen, Map<String,Object> snapshot) {
        var invoiceLines = new ArrayList<Map<String,Object>>();
        BigDecimal foodAmount = BigDecimal.ZERO;
        for (var line : lines) {
            if ("FNB".equals(line.get("category")) && !saved.containsKey(Objects.toString(line.get("taxKey")))) {
                foodAmount = foodAmount.add(money(line.get("amount")));
            } else {
                invoiceLines.add(line);
            }
        }
        Object recordedFood = snapshot.get("fnb");
        if (invoiceLines.size() == lines.size()) {
            if (recordedFood != null) throw fail("Tổng tiền món F&B không khớp bill đã thu.");
            return lines;
        }

        var savedDiscount = frozen.stream().map(row -> money(row.get("discount")))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        var foodDiscount = money(snapshot.get("discount")).subtract(savedDiscount);
        if (foodDiscount.signum() < 0 || foodDiscount.compareTo(foodAmount) > 0) {
            throw fail("Tiền món F&B và chiết khấu không khớp bill đã thu.");
        }

        Map<String,Object> foodVat;
        if (recordedFood == null) {
            // Older bills kept the settled amount but omitted the F&B VAT breakdown.
            foodVat = CheckoutVatPolicy.foodVat(foodAmount, foodDiscount);
        } else if (recordedFood instanceof Map<?,?> row
                && money(row.get("amount")).compareTo(foodAmount) == 0
                && money(row.get("discount")).compareTo(foodDiscount) == 0) {
            foodVat = (Map<String,Object>) row;
        } else {
            throw fail("Dữ liệu VAT của tiền món F&B không khớp bill đã thu.");
        }

        String foodKey = "FNB";
        invoiceLines.add(Map.of("taxKey", foodKey, "description", "Tiền món F&B",
            "quantity", BigDecimal.ONE, "amount", foodAmount));
        saved.put(foodKey, foodVat);
        return invoiceLines;
    }

    private static void putIfPresent(Map<String,Object> payload, String field, Map<String,Object> source, String key) {
        String value = Objects.toString(source.get(key), "");
        if (!value.isBlank()) payload.put(field, value);
    }

    static BigDecimal decimal(Object value){return CheckoutVatPolicy.decimal(value);}
    static BigDecimal money(Object value){return CheckoutVatPolicy.money(value);}
    static AuthFailure fail(String message){return new AuthFailure(400,"form",message);}
}
