package com.gcmb.backend.booking.service;

import java.net.URI;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.gcmb.backend.auth.exception.AuthFailure;

@Component
public class MeInvoiceSettings {
    final boolean enabled;
    final String mode, environment, token, sellerTaxCode, sellerName, sellerAddress;
    final boolean pricingConfirmed;

    public MeInvoiceSettings(@Value("${MEINVOICE_ENABLED:false}") boolean enabled,
            @Value("${MEINVOICE_MODE:MOCK}") String mode,
            @Value("${MEINVOICE_ENVIRONMENT:sandbox}") String environment,
            @Value("${MEINVOICE_ACCESS_TOKEN:}") String token,
            @Value("${MEINVOICE_SELLER_TAX_CODE:}") String sellerTaxCode,
            @Value("${MEINVOICE_SELLER_NAME:}") String sellerName,
            @Value("${MEINVOICE_SELLER_ADDRESS:}") String sellerAddress,
            @Value("${MEINVOICE_PRICING_CONFIRMED:false}") boolean pricingConfirmed) {
        this.enabled=enabled; this.mode=mode.toUpperCase(java.util.Locale.ROOT);
        this.environment=environment; this.token=token;
        this.sellerTaxCode=sellerTaxCode; this.sellerName=sellerName;
        this.sellerAddress=sellerAddress; this.pricingConfirmed=pricingConfirmed;
    }

    boolean mock() { return "MOCK".equals(mode); }

    String problem() {
        if (!enabled) return "Tích hợp meInvoice chưa được bật.";
        if (!mock() && !"REAL".equals(mode)) return "Chế độ meInvoice không hợp lệ.";
        if (!mock() && !java.util.Set.of("sandbox","production").contains(environment)) return "Môi trường MISA không hợp lệ.";
        if (!mock() && (token.isBlank() || sellerTaxCode.isBlank() || sellerName.isBlank() || sellerAddress.isBlank()))
            return "Chưa cấu hình token API và thông tin pháp lý người bán trên meInvoice.";
        if (!mock() && !pricingConfirmed) return "Chưa xác nhận cơ chế giá chưa thuế và cộng VAT trước thanh toán.";
        return "";
    }

    void requireReady() {
        if (!problem().isEmpty()) throw new AuthFailure(409,"form",problem());
    }

    URI endpoint() {
        return URI.create("https://"+("production".equals(environment)?"api":"testapi")
            +".meinvoice.vn/api/integration/invoice");
    }

    Map<String,Object> description() {
        return Map.of("enabled",enabled,"mode",mode,"environment",environment,
            "ready",problem().isEmpty(),"reason",problem(),"signType",2,
            "priceBasis","EXCLUSIVE","pricingConfirmed",pricingConfirmed);
    }
}
