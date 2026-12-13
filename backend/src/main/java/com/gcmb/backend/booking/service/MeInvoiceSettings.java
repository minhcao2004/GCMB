package com.gcmb.backend.booking.service;

import java.net.URI;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.gcmb.backend.auth.exception.AuthFailure;

@Component
public class MeInvoiceSettings {
    static final String MISA = "MISA_MEINVOICE";
    static final String SEPAY = "SEPAY_EINVOICE";
    final boolean enabled;
    final String mode, environment, token, sellerTaxCode, sellerName, sellerAddress, templateSeries;
    final boolean pricingConfirmed;
    final String provider;
    final String sePayClientId, sePayClientSecret, sePayAccountId;

    @Autowired
    public MeInvoiceSettings(@Value("${MEINVOICE_ENABLED:false}") boolean enabled,
            @Value("${MEINVOICE_MODE:REAL}") String mode,
            @Value("${MEINVOICE_ENVIRONMENT:sandbox}") String environment,
            @Value("${MEINVOICE_ACCESS_TOKEN:}") String token,
            @Value("${MEINVOICE_SELLER_TAX_CODE:}") String sellerTaxCode,
            @Value("${MEINVOICE_SELLER_NAME:}") String sellerName,
            @Value("${MEINVOICE_SELLER_ADDRESS:}") String sellerAddress,
            @Value("${MEINVOICE_PRICING_CONFIRMED:false}") boolean pricingConfirmed,
            @Value("${MEINVOICE_TEMPLATE_SERIES:}") String templateSeries,
            @Value("${MEINVOICE_PROVIDER:SEPAY_EINVOICE}") String provider,
            @Value("${SEPAY_EINVOICE_CLIENT_ID:}") String sePayClientId,
            @Value("${SEPAY_EINVOICE_CLIENT_SECRET:}") String sePayClientSecret,
            @Value("${SEPAY_EINVOICE_PROVIDER_ACCOUNT_ID:}") String sePayAccountId) {
        this.enabled=enabled; this.mode=mode.toUpperCase(java.util.Locale.ROOT);
        this.environment=environment; this.token=token;
        this.sellerTaxCode=sellerTaxCode; this.sellerName=sellerName;
        this.sellerAddress=sellerAddress; this.pricingConfirmed=pricingConfirmed;
        this.templateSeries=templateSeries.trim();
        this.provider = provider;
        this.sePayClientId = sePayClientId.trim();
        this.sePayClientSecret = sePayClientSecret;
        this.sePayAccountId = sePayAccountId.trim();
    }

    MeInvoiceSettings(boolean enabled, String mode, String environment, String token, String sellerTaxCode,
            String sellerName, String sellerAddress, boolean pricingConfirmed, String templateSeries) {
        this(enabled, mode, environment, token, sellerTaxCode, sellerName, sellerAddress, pricingConfirmed,
            templateSeries, MISA, "", "", "");
    }

    boolean mock() { return "MOCK".equals(mode); }
    boolean sePay() { return SEPAY.equals(provider); }
    boolean sandbox() { return "sandbox".equals(environment); }
    boolean localDemoAvailable() { return enabled && sePay() && sandbox(); }

    String problem() {
        if (!enabled) return "Tích hợp meInvoice chưa được bật.";
        if (!MISA.equals(provider) && !sePay()) return "Nhà cung cấp hóa đơn không hợp lệ.";
        if (sePay()) {
            if (!"REAL".equals(mode) || !java.util.Set.of("sandbox", "production").contains(environment))
                return "SePay eInvoice yêu cầu chế độ REAL và môi trường sandbox hoặc production.";
            if (sePayClientId.isBlank() || sePayClientSecret.isBlank()
                    || !sePayAccountId.matches("(?i)[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}"))
                return "Chưa cấu hình thông tin xác thực và tài khoản nhà cung cấp SePay eInvoice.";
        }
        if (!mock() && !"REAL".equals(mode)) return "Chế độ meInvoice không hợp lệ.";
        if (!mock() && !java.util.Set.of("sandbox","production").contains(environment)) return "Môi trường MISA không hợp lệ.";
        if (!mock() && !sePay() && (token.isBlank() || sellerTaxCode.isBlank() || sellerName.isBlank() || sellerAddress.isBlank()))
            return "Chưa cấu hình token API và thông tin pháp lý người bán trên meInvoice.";
        if (!mock() && !pricingConfirmed) return "Chưa xác nhận cách tính giá và VAT được lưu khi thanh toán.";
        if (!mock() && !templateSeries.isEmpty() && !templateSeries.matches("[A-Za-z0-9-]{1,30}"))
            return "Ký hiệu mẫu hóa đơn không hợp lệ.";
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
            "priceBasis","INCLUSIVE","pricingConfirmed",pricingConfirmed,"provider",provider);
    }
}
