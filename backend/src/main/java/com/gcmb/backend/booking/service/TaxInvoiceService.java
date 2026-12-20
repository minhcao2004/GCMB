/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: Lễ tân gửi yêu cầu; kế toán cập nhật tiến độ hóa đơn theo UC-127/BR-125 đã thống nhất lại.
 */
package com.gcmb.backend.booking.service;

import com.gcmb.backend.auth.dto.Identity;
import com.gcmb.backend.auth.exception.AuthFailure;
import com.gcmb.backend.auth.service.AuthValidation;
import com.gcmb.backend.booking.repository.TaxInvoiceRepository;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class TaxInvoiceService {

    private final TaxInvoiceRepository taxInvoiceRepository;
    private final ObjectMapper objectMapper;

    public TaxInvoiceService(TaxInvoiceRepository taxInvoiceRepository, ObjectMapper objectMapper) {
        this.taxInvoiceRepository = taxInvoiceRepository;
        this.objectMapper = objectMapper;
    }

    // Hợp đồng dữ liệu của API tạo mới. Trạng thái ban đầu do cơ sở dữ liệu cấp.
    public record Request(
        // Tên người mua hoặc tên đơn vị xuất hóa đơn.
        String buyerName,
        // MST doanh nghiệp, mã chi nhánh hoặc số định danh cá nhân.
        String taxCode,
        // Địa chỉ ghi trên yêu cầu hóa đơn.
        String buyerAddress,
        // Địa chỉ email nhận hóa đơn do lễ tân nhập.
        String contactEmail,
        // Yêu cầu bổ sung của khách, có thể để trống.
        String note
    ) {}

    public record Progress(String status, String deliveryResult, Long version) {}
    public record BuyerUpdate(String buyerName, String taxCode, String buyerAddress, String contactEmail, Long version) {}
    record BuyerDetails(String name, String taxCode, String address, String email) {}
    static final Pattern BUSINESS_TAX_CODE = Pattern.compile("[0-9]{10}(?:-?[0-9]{3})?");

    private static final Set<String> STATUSES = Set.of(
        "REQUESTED",
        "PREPARING",
        "ISSUED",
        "DELIVERED",
        "DELIVERY_FAILED"
    );
    private static final Set<String> DELIVERED_RESULTS = Set.of(
        "DELIVERED",
        "EMAIL",
        "DIRECT",
        "MESSAGE"
    );
    private static final Set<String> FAILED_RESULTS = Set.of(
        "INVALID_CONTACT",
        "UNREACHABLE",
        "SEND_FAILED"
    );

    private void authorize(Identity actor, boolean receptionOnly) {
        if (
            actor == null ||
            !(receptionOnly
                ? "RECEPTIONIST".equals(actor.role())
                : Set.of("RECEPTIONIST", "ACCOUNTANT").contains(actor.role()))
        ) throw denied();
        if (!taxInvoiceRepository.isActiveAccountInScope(actor.id(), actor.role(), actor.branchId())) throw denied();
    }

    private Map<String, Object> booking(Identity actor, UUID bookingId, boolean writing) {
        authorize(actor, false);
        var rows = taxInvoiceRepository.findBookingWithBranch(bookingId, writing);
        if (rows.isEmpty()) throw new AuthFailure(404, "form", "Không tìm thấy booking.");
        var bookingRow = rows.get(0);
        if (
            "RECEPTIONIST".equals(actor.role()) &&
            !Objects.equals(actor.branchId(), bookingRow.get("branch_id"))
        ) throw denied();
        // BR-177 / MSG43: cơ sở tạm ngừng vẫn xem được yêu cầu và lịch sử.
        if (writing && !"ACTIVE".equals(bookingRow.get("status"))) throw new AuthFailure(
            403,
            "form",
            "Cơ sở " +
                bookingRow.get("name") +
                " đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi."
        );
        return bookingRow;
    }

    @Transactional(readOnly = true)
    // Danh sách yêu cầu hóa đơn thuế giới hạn kết quả theo vai trò và cơ sở.
    public List<Map<String, Object>> list(Identity actor) {
        authorize(actor, false);
        var rows=taxInvoiceRepository.findRequestsInScope(actor.role(), actor.branchId());
        rows.forEach(this::invoiceState);
        return rows;
    }

    @Transactional(readOnly = true)
    // Dựng cùng một cấu trúc chi tiết khi mở form và sau khi POST thành công.
    public Map<String, Object> detail(Identity actor, UUID bookingId) {
        var bookingRow = booking(actor, bookingId, false);
        var requests = taxInvoiceRepository.findRequest(bookingId);
        requests.forEach(this::invoiceState);
        var result = new LinkedHashMap<String, Object>();
        result.put("bookingId", bookingId);
        result.put("bookingCode", bookingRow.get("code"));
        // Tên khách từ booking là giá trị gợi ý ban đầu cho buyerName.
        result.put("customer", bookingRow.get("contact_name"));
        // UC-127: the booking already uniquely identifies its checkout bill.
        var bills = taxInvoiceRepository.findBillsForBooking(bookingId);
        result.put("bill", null);
        if (!bills.isEmpty()) {
            var bill = bills.get(0);
            Object taxJson = bill.remove("vatSnapshotJson");
            Map<?, ?> snapshot = taxJson == null ? null : objectMapper.readValue(taxJson.toString(), Map.class);
            var lines = taxInvoiceRepository.findBillLines(bill.get("id"));
            bill.put("vatSnapshot", snapshot);
            bill.put("lines", lines);
            if (snapshot != null) {
                var receipt = CheckoutService.paymentReceipt(lines, snapshot, MeInvoicePayload.money(bill.get("amount")));
                if (receipt != null) bill.put("paymentReceipt", receipt);
            }
            result.put("bill", bill);
        }
        // Cho frontend biết nên dựng form tạo mới hay hiển thị yêu cầu đã lưu.
        result.put("request", requests.isEmpty() ? null : requests.get(0));
        result.put("history", taxInvoiceRepository.findHistory(bookingId));
        return result;
    }

    public Map<String, Object> create(Identity actor, UUID bookingId, Request input) {
        // Chỉ tài khoản lễ tân đang hoạt động và đúng phạm vi được tạo yêu cầu.
        authorize(actor, true); // Lễ tân tiếp nhận yêu cầu của khách và gửi kế toán.
        // Kiểm tra cơ sở và lấy khóa trên booking cho giao dịch ghi hiện tại.
        var bookingRow = booking(actor, bookingId, true);
        // Nút yêu cầu hóa đơn thuế trên CheckoutPage chỉ dùng được sau khi bill đã tất toán. API kiểm tra lại tại đây.
        // Kiểm tra lại bill trong database, kể cả khi người dùng gửi POST trực tiếp.
        if (!taxInvoiceRepository.hasSettledBill(bookingId)) throw new AuthFailure(
            409,
            "form",
            "Chỉ gửi được yêu cầu hóa đơn thuế sau khi thanh toán hoàn tất."
        );
        // Báo dữ liệu thiếu khi service nhận đầu vào rỗng.
        if (input == null) throw new AuthFailure(
            400,
            "form",
            "Vui lòng bổ sung thông tin yêu cầu hóa đơn."
        );
        // BR-111/113; MSG02/03/05. Request snapshot is retained for external handling.
        // Chuẩn hóa bốn trường bắt buộc và kiểm tra định dạng trước khi ghi.
        BuyerDetails buyer = validateBuyer(input.buyerName(), input.taxCode(), input.buyerAddress(), input.contactEmail());
        // Trả 409 nếu booking đã có yêu cầu, kể cả khi một lượt gửi trước vừa tạo xong.
        if (taxInvoiceRepository.requestExists(bookingId)) throw new AuthFailure(
            409,
            "form",
            "Booking đã có yêu cầu hóa đơn. Vui lòng xem yêu cầu hiện có."
        );
        // Chỉ ghi sau khi điều kiện booking và dữ liệu người mua đều hợp lệ.
        taxInvoiceRepository.insertRequest(
            // Gắn yêu cầu với đúng booking đang mở trên form.
            bookingId,
            // Dùng các giá trị đã kiểm tra thay cho dữ liệu nhập thô.
            buyer.name(), buyer.taxCode(), buyer.address(), buyer.email(),
            // Ghi chú trống được lưu thành chuỗi rỗng, ghi chú có nội dung được kiểm tra tối đa 2.000 ký tự.
            optional(input.note(), "note", "Ghi chú", 2000),
            // Lưu tài khoản lễ tân đã thực hiện thao tác.
            actor.id()
        );
        // Ghi sự kiện tạo yêu cầu để hiển thị trong lịch sử.
        audit(actor, bookingId, bookingRow, "CREATE_TAX_INVOICE_REQUEST");
        // Đọc lại dữ liệu vừa lưu cho React đồng bộ detail và form trong cùng phản hồi.
        return detail(actor, bookingId); // Yêu cầu mới đồng thời xuất hiện trong hộp thông báo của kế toán.
    }

    @Transactional(readOnly = true)
    public void requireTaxLookupAccess(Identity actor, UUID bookingId) {
        // Chỉ lễ tân có quyền ghi mới được dùng chức năng tra cứu.
        if (actor == null || !"RECEPTIONIST".equals(actor.role()) || actor.readOnly()) throw denied();
        // booking kiểm tra phạm vi cơ sở của lễ tân. Cơ sở phải đang hoạt động để tra.
        if (!"ACTIVE".equals(booking(actor, bookingId, false).get("status"))) throw denied();
        // Chỉ cho phép tra mã khi có bill tất toán và booking chưa có yêu cầu.
        if (!taxInvoiceRepository.hasSettledBill(bookingId) || taxInvoiceRepository.requestExists(bookingId)) {
            // Báo xung đột nghiệp vụ ngay tại trường taxCode.
            throw new AuthFailure(409, "taxCode", "Tra cứu mã số thuế khi tạo yêu cầu mới cho booking đã tất toán.");
        }
    }

    public Map<String, Object> updateBuyer(Identity actor, UUID bookingId, BuyerUpdate input) {
        var bookingRow = invoiceScope(actor, bookingId, true);
        var rows = taxInvoiceRepository.lockRequestProgress(bookingId);
        if (rows.isEmpty()) throw new AuthFailure(404, "form", "Booking chưa có yêu cầu hóa đơn thuế.");
        var request = rows.get(0);
        if (input == null || !Objects.equals(input.version(), ((Number) request.get("version")).longValue())) {
            throw new AuthFailure(409, "form", "Yêu cầu đã thay đổi. Vui lòng tải lại và kiểm tra trước khi lưu.");
        }
        String provider = request.get("einvoice") == null ? "" : objectMapper.readTree(request.get("einvoice").toString()).path("state").asText("");
        boolean simulated = request.get("einvoice") != null
            && "MOCK".equals(objectMapper.readTree(request.get("einvoice").toString()).path("mode").asText())
            && "SIMULATED".equals(provider);
        if (!Set.of("REQUESTED", "PREPARING").contains(request.get("status"))
                || (!Set.of("", "REJECTED").contains(provider) && !simulated)) {
            throw new AuthFailure(409, "form", "Chỉ sửa thông tin người mua trước khi phát hành hóa đơn.");
        }
        BuyerDetails buyer = validateBuyer(input.buyerName(), input.taxCode(), input.buyerAddress(), input.contactEmail());
        taxInvoiceRepository.updateBuyer(bookingId, buyer.name(), buyer.taxCode(), buyer.address(), buyer.email(), actor.id());
        audit(actor, bookingId, bookingRow, "UPDATE_TAX_INVOICE_BUYER");
        return detail(actor, bookingId);
    }

    static BuyerDetails validateBuyer(String name, String taxCode, String address, String email) {
        // Kiểm tra và lấy tên người mua, tối đa 200 ký tự.
        String buyerName = AuthValidation.required(name, "buyerName", "tên người mua / đơn vị", 200, true);
        // Kiểm tra mã bắt buộc, dành tối đa 14 ký tự cho cả dấu gạch chi nhánh.
        String code = AuthValidation.required(taxCode, "taxCode", "mã số thuế hoặc số định danh cá nhân", 14, true);
        // Chấp nhận MST doanh nghiệp hoặc chi nhánh, hoặc định danh cá nhân 12 chữ số.
        if (!BUSINESS_TAX_CODE.matcher(code).matches() && !code.matches("[0-9]{12}")) {
            // Trả lỗi 400 gắn với trường taxCode để frontend hiển thị.
            throw new AuthFailure(400, "taxCode", "Nhập mã số thuế 10 hoặc 13 chữ số, hoặc số định danh cá nhân 12 chữ số.");
        }
        // Chuẩn hóa mã chi nhánh liền 13 số sang dạng 10 số, dấu gạch và 3 số cuối.
        code = normalizeTaxCode(code);
        // Kiểm tra địa chỉ bắt buộc và giới hạn 2.000 ký tự.
        String buyerAddress = AuthValidation.required(address, "buyerAddress", "địa chỉ người mua", 2000, true);
        // Kiểm tra email bắt buộc và giới hạn 254 ký tự.
        String receiverEmail = AuthValidation.required(email, "contactEmail", "email nhận hóa đơn", 254, true);
        try {
            // Kiểm tra cú pháp email rồi gom các giá trị hợp lệ vào BuyerDetails.
            return new BuyerDetails(buyerName, code, buyerAddress, AuthValidation.email(receiverEmail));
        } catch (AuthFailure invalidEmail) {
            // Gắn lỗi email với contactEmail tương ứng trong form lễ tân.
            throw new AuthFailure(400, "contactEmail", invalidEmail.getMessage());
        }
    }


    // Tiến độ giao hóa đơn là dữ liệu của yêu cầu. Lịch sử xử lý gắn với booking và kế toán thực hiện.

    static String normalizeTaxCode(String code) {
        return code.length() == 13 ? code.substring(0, 10) + "-" + code.substring(10) : code;
    }


    public Map<String, Object> progress(Identity actor, UUID bookingId, Progress input) {
        // UC-127 / BR-125: theo phân công mới của người dùng, chỉ kế toán được cập nhật tiến độ.
        authorize(actor, false);
        if (!"ACCOUNTANT".equals(actor.role())) throw denied(); // MSG24, áp dụng cả khi gọi trực tiếp service.
        var bookingRow = booking(actor, bookingId, true);
        var rows = taxInvoiceRepository.lockRequestProgress(bookingId);
        if (rows.isEmpty()) throw new AuthFailure(
            404,
            "form",
            "Booking chưa có yêu cầu hóa đơn thuế."
        );
        var current = rows.get(0);
        if (current.get("einvoice")!=null) {
            var provider=objectMapper.readTree(current.get("einvoice").toString());
            if (!"ISSUED".equals(provider.path("state").asText())
                || !"production".equals(provider.path("environment").asText())) throw new AuthFailure(409,"form",
                "Yêu cầu đang dùng meInvoice; chỉ cập nhật giao khách khi hóa đơn thật đã được xác nhận phát hành.");
        }
        if (
            input == null ||
            input.version() == null ||
            input.version().longValue() != ((Number) current.get("version")).longValue()
        ) throw new AuthFailure(
            409,
            "form",
            "Yêu cầu đã thay đổi. Vui lòng tải lại và kiểm tra trước khi xác nhận."
        );
        if (input.status() == null || !STATUSES.contains(input.status())) throw new AuthFailure(
            400,
            "status",
            "Vui lòng bổ sung trạng thái xử lý hợp lệ."
        );
        String deliveryResult = optional(
            input.deliveryResult(),
            "deliveryResult",
            "Kết quả giao hóa đơn",
            2000
        );
        if (Set.of("DELIVERED", "DELIVERY_FAILED").contains(input.status())) deliveryResult =
            AuthValidation.required(deliveryResult, "deliveryResult", "kết quả giao hóa đơn", 2000, true);
        // UC-127 theo yêu cầu đã chốt: dùng lựa chọn kết quả cố định, không nhập ghi chú xử lý.
        boolean allowed = "DELIVERED".equals(input.status())
            ? DELIVERED_RESULTS.contains(deliveryResult)
            : "DELIVERY_FAILED".equals(input.status())
              ? FAILED_RESULTS.contains(deliveryResult)
              : deliveryResult.isEmpty();
        // Giữ nguyên văn kết quả cũ khi trạng thái/kết quả không đổi, không biến dữ liệu lịch sử thành lỗi.
        boolean unchanged =
            Objects.equals(input.status(), current.get("status")) &&
            Objects.equals(deliveryResult, current.get("delivery_result"));
        if (!allowed && !unchanged) throw new AuthFailure(
            400,
            "deliveryResult",
            "Vui lòng chọn kết quả giao hóa đơn phù hợp với trạng thái xử lý."
        );
        taxInvoiceRepository.updateProgress(bookingId, input.status(), deliveryResult, actor.id());
        audit(actor, bookingId, bookingRow, "UPDATE_TAX_INVOICE_REQUEST");
        return detail(actor, bookingId);
    }

    @Transactional(readOnly = true)
    // Thông báo hóa đơn thuế đếm yêu cầu chưa đọc của kế toán.
    public Map<String, Object> unread(Identity actor) {
        authorize(actor, false);
        if (!"ACCOUNTANT".equals(actor.role())) throw denied();
        return Map.of("count", taxInvoiceRepository.countUnread(actor.id()));
    }

    // Đánh dấu đã đọc yêu cầu hóa đơn thuế cho tài khoản kế toán hiện tại.
    public void read(Identity actor, UUID bookingId) {
        authorize(actor, false);
        if (!"ACCOUNTANT".equals(actor.role())) throw denied();
        if (!taxInvoiceRepository.requestExists(bookingId)) throw new AuthFailure(404, "form", "Không tìm thấy yêu cầu hóa đơn.");
        taxInvoiceRepository.markRead(bookingId, actor.id());
    }

    private void audit(Identity actor, UUID bookingId, Map<String, Object> bookingRow, String action) {
        var after = taxInvoiceRepository.getRequest(bookingId);
        taxInvoiceRepository.insertAudit(
            actor.id(),
            bookingRow.get("branch_id"),
            action,
            bookingId,
            objectMapper.writeValueAsString(after)
        );
    }

    Map<String,Object> invoiceScope(Identity actor,UUID bookingId,boolean writing) {
        if(actor==null || !"ACCOUNTANT".equals(actor.role())) throw denied();
        return booking(actor,bookingId,writing);
    }

    void requireInvoiceReadAccess(Identity actor, UUID bookingId) {
        booking(actor, bookingId, false);
    }

    private void invoiceState(Map<String,Object> row) {
        Object json=row.remove("eInvoiceJson");
        row.put("eInvoice",json==null?Map.of():objectMapper.readValue(json.toString(),Map.class));
    }

    private static String optional(String value, String field, String label, int max) {
        return value == null || value.isBlank()
            ? ""
            : AuthValidation.required(value, field, label, max, true);
    }

    private static AuthFailure denied() {
        return new AuthFailure(
            403,
            "form",
            "Bạn không có quyền thực hiện thao tác đối với yêu cầu hóa đơn thuế."
        );
    } // MSG24
}
