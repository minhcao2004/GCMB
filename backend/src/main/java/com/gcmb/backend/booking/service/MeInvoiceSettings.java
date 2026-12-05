package com.gcmb.backend.booking.service;

import java.net.URI;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.gcmb.backend.auth.exception.AuthFailure;

@Component
public class MeInvoiceSettings {
    static final String MISA = "MISA_MEINVOICE";
    static final String MATBAO = "MATBAO_SANDBOX";
    final boolean enabled;
    final String mode, environment, token, sellerTaxCode, sellerName, sellerAddress, templateSeries;
    final boolean pricingConfirmed;
    final String provider, matBaoTaxCode, matBaoUsername, matBaoPassword, matBaoRecipient, matBaoBookingId;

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
            @Value("${MEINVOICE_PROVIDER:MATBAO_SANDBOX}") String provider,
            @Value("${MATBAO_SANDBOX_TAX_CODE:}") String matBaoTaxCode,
            @Value("${MATBAO_SANDBOX_USERNAME:}") String matBaoUsername,
            @Value("${MATBAO_SANDBOX_PASSWORD:}") String matBaoPassword,
            @Value("${MATBAO_SANDBOX_RECIPIENT:}") String matBaoRecipient,
            @Value("${MATBAO_SANDBOX_BOOKING_ID:}") String matBaoBookingId) {
        this.enabled=enabled; this.mode=mode.toUpperCase(java.util.Locale.ROOT);
        this.environment=environment; this.token=token;
        this.sellerTaxCode=sellerTaxCode; this.sellerName=sellerName;
        this.sellerAddress=sellerAddress; this.pricingConfirmed=pricingConfirmed;
        this.templateSeries=templateSeries.trim();
        this.provider = provider;
        this.matBaoTaxCode = matBaoTaxCode;
        this.matBaoUsername = matBaoUsername;
        this.matBaoPassword = matBaoPassword;
        this.matBaoRecipient = matBaoRecipient.trim();
        this.matBaoBookingId = matBaoBookingId.trim();
    }

    MeInvoiceSettings(boolean enabled, String mode, String environment, String token, String sellerTaxCode,
            String sellerName, String sellerAddress, boolean pricingConfirmed, String templateSeries) {
        this(enabled, mode, environment, token, sellerTaxCode, sellerName, sellerAddress, pricingConfirmed,
            templateSeries, MISA, "", "", "", "", "");
    }

    boolean mock() { return "MOCK".equals(mode); }
    boolean matBao() { return MATBAO.equals(provider); }

    void requireMatBaoTestBooking(UUID bookingId) {
        if (matBao() && !matBaoBookingId.isBlank() && !bookingId.toString().equalsIgnoreCase(matBaoBookingId)) {
            throw new AuthFailure(409, "form", "Chỉ booking thử đã cấu hình được gửi tới Mắt Bão Sandbox.");
        }
    }

    String problem() {
        if (!enabled) return "Tích hợp meInvoice chưa được bật.";
        if (!MISA.equals(provider) && !matBao()) return "Nhà cung cấp hóa đơn không hợp lệ.";
        if (matBao()) {
            if (!"REAL".equals(mode) || !"sandbox".equals(environment))
                return "Mắt Bão demo yêu cầu chế độ REAL và môi trường sandbox.";
            if (matBaoTaxCode.isBlank() || matBaoUsername.isBlank() || matBaoPassword.isBlank())
                return "Chưa cấu hình tài khoản API thử của Mắt Bão.";
            if (matBaoRecipient.length() > 50 || !matBaoRecipient.matches("[^\\s@,;]+@[^\\s@,;]+\\.[^\\s@,;]+")
                || (!matBaoBookingId.isBlank() && !matBaoBookingId.matches("(?i)[a-f0-9]{8}(?:-[a-f0-9]{4}){3}-[a-f0-9]{12}")))
                return "Cần cấu hình hộp thư thử hợp lệ cho Mắt Bão.";
        }
        if (!mock() && !"REAL".equals(mode)) return "Chế độ meInvoice không hợp lệ.";
        if (!mock() && !java.util.Set.of("sandbox","production").contains(environment)) return "Môi trường MISA không hợp lệ.";
        if (!mock() && !matBao() && (token.isBlank() || sellerTaxCode.isBlank() || sellerName.isBlank() || sellerAddress.isBlank()))
            return "Chưa cấu hình token API và thông tin pháp lý người bán trên meInvoice.";
        if (!mock() && !pricingConfirmed) return "Chưa xác nhận cách tính giá và VAT được lưu khi thanh toán.";
        if (!mock() && !templateSeries.isEmpty() && !templateSeries.matches("[A-Za-z0-9-]{1,30}"))
            return "Ký hiệu mẫu hóa đơn MISA không hợp lệ.";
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
