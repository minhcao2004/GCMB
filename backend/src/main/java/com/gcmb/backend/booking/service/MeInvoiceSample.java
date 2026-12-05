package com.gcmb.backend.booking.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.Locale;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.JsonNode;

/** Printable local sample rendered from the frozen, simulated invoice. */
final class MeInvoiceSample {
    private MeInvoiceSample() {}

    static String render(JsonNode document) {
        JsonNode invoice = document.path("payload");
        var numbers = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"));
        numbers.setMaximumFractionDigits(6);
        var rows = new StringBuilder();
        for (JsonNode item : invoice.path("InvoiceDetail")) {
            rows.append("""
                <tr><td>%s</td><th scope="row">%s</th><td>%s</td><td class="number">%s</td>
                    <td class="number">%s</td><td class="number">%s</td><td class="number">%s</td>
                    <td class="number">%s</td><td class="number">%s</td></tr>
                """.formatted(text(item, "LineNumber"), text(item, "ItemName"), text(item, "UnitName"),
                    number(item, "Quantity", numbers), number(item, "UnitPrice", numbers),
                    number(item, "DiscountAmountOC", numbers), number(item, "AmountWithoutVATOC", numbers),
                    text(item, "VATRateName"), number(item, "VATAmountOC", numbers)));
        }
        return """
            <!doctype html>
            <html lang="vi"><head>
              <meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
              <title>Hóa đơn GTGT mô phỏng · GCMB</title>
              <style>
                * { box-sizing: border-box; }
                body { margin: 0; color: #192330; background: #eef2f5; font: 15px/1.5 system-ui, sans-serif; }
                main { background: white; max-width: 980px; margin: 24px auto; padding: 30px; }
                .banner { border: 2px solid #9b2b1d; padding: 8px 12px; color: #9b2b1d; font-weight: 700; }
                h1 { margin: 14px 0 6px; font-size: clamp(24px, 4vw, 31px); }
                h2 { margin: 14px 0 4px; font-size: 16px; }
                p { margin: 4px 0; overflow-wrap: anywhere; }
                .parties { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; margin: 14px 0; }
                section { border-top: 1px solid #a8b2be; }
                .lines { overflow: auto; }
                table { border-collapse: collapse; width: 100%%; }
                caption { text-align: left; margin: 6px 0; font-weight: 700; }
                th, td { border-bottom: 1px solid #a8b2be; padding: 6px; text-align: left; }
                thead th { background: #edf4fa; }
                .number { text-align: right; white-space: nowrap; }
                dl { display: grid; grid-template-columns: 1fr auto; gap: 4px 12px; margin: 14px 0 8px auto; max-width: 400px; }
                dd { margin: 0; text-align: right; white-space: nowrap; }
                .total { font-weight: 700; border-top: 1px solid #35465a; padding-top: 4px; }
                @media (max-width: 620px) { main { margin: 0; padding: 16px; } .parties { grid-template-columns: 1fr; gap: 6px; } }
                @media print {
                  @page { size: A4; margin: 12mm; }
                  body { background: white; font-size: 10pt; }
                  main { margin: 0; padding: 0; max-width: none; }
                  .lines { overflow: visible; } thead { display: table-header-group; } tr, dl { break-inside: avoid; }
                }
              </style>
            </head><body><main>
              <div class="banner">MẪU MÔ PHỎNG GCMB · KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ</div>
              <h1>Hóa đơn giá trị gia tăng</h1>
              <p>Số mô phỏng <strong>%s</strong> · Ký hiệu %s · Ngày %s</p>
              <div class="parties">
                <section><h2>Người bán</h2><p>%s</p><p>Mã số thuế: %s</p><p>Địa chỉ: %s</p></section>
                <section><h2>Người mua</h2><p>%s</p><p>Người đặt dịch vụ: %s</p><p>Mã số thuế / định danh: %s</p>
                <p>Địa chỉ: %s</p><p>Email: %s</p></section>
              </div>
              <p>Phòng số: %s · Ngày đến: %s · Ngày đi: %s</p>
              <p>Hình thức thanh toán: %s</p>
              <div class="lines"><table>
                <caption>Hàng hóa và dịch vụ · Đơn vị tiền VND</caption>
                <thead><tr><th scope="col">STT</th><th scope="col">Diễn giải</th><th scope="col">ĐVT</th><th scope="col">SL</th>
                <th scope="col">Đơn giá chưa VAT</th><th scope="col">Chiết khấu</th><th scope="col">Tiền hàng</th>
                <th scope="col">Thuế suất</th><th scope="col">VAT</th></tr></thead><tbody>%s</tbody>
              </table></div>
              <dl><dt>Tiền hàng chưa VAT</dt><dd>%s ₫</dd><dt>Tiền VAT</dt><dd>%s ₫</dd>
              <dt class="total">Tổng thanh toán</dt><dd class="total">%s ₫</dd></dl>
              <p>Số tiền bằng chữ: %s</p>
            </main></body></html>
            """.formatted(text(document, "invoiceNumber"), text(invoice, "InvSeries"), text(invoice, "InvDate"),
                text(invoice, "SellerLegalName"), text(invoice, "SellerTaxCode"), text(invoice, "SellerAddress"),
                text(invoice, "BuyerLegalName"), text(invoice, "BuyerFullName"), text(invoice, "BuyerTaxCode"),
                text(invoice, "BuyerAddress"), text(invoice, "BuyerEmail"),
                text(invoice, "RoomNo"), text(invoice, "CheckIn"), text(invoice, "CheckOut"),
                text(invoice, "PaymentMethodName"), rows,
                number(invoice, "TotalAmountWithoutVATOC", numbers), number(invoice, "TotalVATAmountOC", numbers),
                number(invoice, "TotalAmountOC", numbers), text(invoice, "TotalAmountInWords"));
    }

    private static String text(JsonNode node, String key) {
        return HtmlUtils.htmlEscape(node.path(key).asText("—"), StandardCharsets.UTF_8.name());
    }

    private static String number(JsonNode node, String key, NumberFormat numbers) {
        var value = node.path(key);
        return value.isNumber() ? numbers.format(new BigDecimal(value.asText())) : "—";
    }
}
