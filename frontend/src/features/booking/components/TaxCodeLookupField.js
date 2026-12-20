import { useEffect, useId, useRef, useState } from 'react';
import { apiErrors } from '../../auth/services/authApi';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

export function businessTaxCode(value) {
  // Bỏ khoảng trắng hai đầu trước khi xét MST.
  const code = value.trim();
  // Chỉ mã doanh nghiệp 10 số hoặc chi nhánh 13 số mới dùng để tra cứu.
  if (!/^[0-9]{10}(?:-?[0-9]{3})?$/.test(code)) return '';
  // Với mã liền 13 chữ số, chèn dấu gạch trước ba số cuối của chi nhánh.
  return code.length === 13 ? `${code.slice(0, 10)}-${code.slice(10)}` : code;
}

export default function TaxCodeLookupField({ bookingId, value, disabled, onChange, onFound }) {
  // Dùng một ID duy nhất để nối nhãn, ô nhập và mô tả cho trình đọc màn hình.
  const id = useId();
  // Giữ bộ điều khiển của lượt tra cứu đang chạy qua các lần render.
  const activeRequest = useRef(null);
  // Lưu mã vừa tra, trạng thái và thông báo phản hồi.
  const [lookup, setLookup] = useState(null);
  // Chuẩn hóa giá trị người dùng nhập để quyết định có bật nút hay không.
  const code = businessTaxCode(value);
  // Chỉ hiển thị kết quả ứng với mã đang có trong ô.
  const current = lookup?.code === code ? lookup : null;
  // Trong lúc chờ, khóa nút và đổi nhãn để người dùng biết yêu cầu đang chạy.
  const loading = current?.status === 'loading';

  // Hủy lượt tra cứu khi rời component hoặc đổi booking.
  useEffect(() => () => { activeRequest.current?.abort(); }, [bookingId]);

  // Rời ô dùng force mặc định. Bấm nút truyền true để có thể tra lại cùng mã.
  async function find(force = false) {
    // Dừng nếu mã chưa hợp lệ, ô bị khóa, đang có lượt chạy hoặc đã tra mã này khi rời ô.
    if (!code || disabled || activeRequest.current || (current && !force)) return;
    // Tạo tín hiệu hủy riêng cho lượt mới.
    const controller = new AbortController();
    // Giữ tham chiếu ngay để sự kiện rời ô và bấm nút không tạo hai lượt đồng thời.
    activeRequest.current = controller;
    // Hiện trạng thái đang tra cho đúng mã.
    setLookup({ code, status: 'loading', message: 'Đang tra cứu mã số thuế…' });
    try {
      // Gửi MST qua backend GCMB và gắn tín hiệu hủy vào request.
      const business = await taxInvoiceApi.lookupTaxCode(bookingId, code, controller.signal);
      // Bỏ qua kết quả nếu người dùng đã đổi mã hoặc rời màn hình.
      if (controller.signal.aborted) return;
      // So khớp chính xác mã đã chuẩn hóa, kể cả ba chữ số chi nhánh.
      if (businessTaxCode(business?.taxCode ?? '') !== code) {
        // Báo sai mã ngay tại ô tra cứu.
        setLookup({ code, status: 'error', message: 'Kết quả tra cứu không khớp mã số thuế đã nhập. Hãy thử lại hoặc nhập thông tin thủ công.' });
        // Dừng trước khi gọi callback điền dữ liệu.
        return;
      }
      // Gọi applyTaxLookup ở trang cha để điền tên và địa chỉ.
      onFound({ ...business, taxCode: code });
      // Nhắc lễ tân kiểm tra lại thông tin vừa điền.
      setLookup({ code, status: 'found', message: 'Đã tìm thấy đơn vị. Hãy kiểm tra tên và địa chỉ trước khi gửi.' });
    } catch (error) {
      // Bỏ qua lỗi do chủ động hủy lượt tra cứu.
      if (controller.signal.aborted) return;
      // Lấy thông báo theo trường từ lỗi HTTP hoặc lỗi kết nối.
      const errors = apiErrors(error);
      // Ưu tiên lỗi của trường taxCode, cho phép lễ tân tiếp tục nhập tay.
      setLookup({ code, status: 'error', message: errors.taxCode || 'Chưa thể tra cứu mã số thuế. Bạn có thể nhập thông tin thủ công.' });
    } finally {
      // Chỉ giải phóng tham chiếu nếu đây vẫn là lượt đã bắt đầu ở trên.
      if (activeRequest.current === controller) activeRequest.current = null;
    }
  }

  function change(value) {
    // So sánh mã đã chuẩn hóa để phát hiện khi người dùng thực sự đổi mã.
    if (businessTaxCode(value) !== code) {
      // Hủy yêu cầu lấy thông tin của mã cũ.
      activeRequest.current?.abort();
      // Giải phóng lượt cũ để mã mới có thể được tra.
      activeRequest.current = null;
      // Xóa thông báo và kết quả của mã trước đó.
      setLookup(null);
    }
    // Chuyển giá trị đang gõ lên form cha qua change('taxCode', value).
    onChange(value);
  }

  return (
    <div className="staff-field tax-code-lookup full">
      {/* Nhãn nối với ô nhập bằng id do useId tạo ra. */}
      <label htmlFor={id}>Mã số thuế hoặc số định danh cá nhân *</label>
      <div className="tax-lookup-controls">
        {/* Ô bắt buộc có tối đa 14 ký tự để chứa cả dấu gạch ở mã chi nhánh. */}
        <input id={id} value={value} maxLength={14} type="text" required
          // Form chấp nhận cả định danh cá nhân 12 số để lễ tân nhập thủ công.
          pattern="(?:[0-9]{10}(?:-?[0-9]{3})?|[0-9]{12})"
          // Mô tả định dạng cho người sử dụng.
          title="Mã số thuế 10 hoặc 13 chữ số, hoặc số định danh cá nhân 12 chữ số"
          // Nối ô nhập với lời hướng dẫn và thông báo kết quả.
          aria-describedby={`${id}-hint ${id}-status`}
          // Rời trường sẽ tra cứu tự động. Thay đổi nội dung sẽ cập nhật form cha.
          onBlur={() => find()} onChange={(event) => change(event.target.value)} />
        {/* Bấm nút tra lại với force=true. Nút chỉ bật khi có MST doanh nghiệp hoặc chi nhánh hợp lệ. */}
        <button type="button" disabled={!code || loading || disabled} onClick={() => find(true)}>
          {loading ? 'Đang tra cứu…' : current?.status === 'error' ? 'Thử lại' : 'Tra cứu mã số thuế'}
        </button>
      </div>
      {/* Lời hướng dẫn hiển thị ngay dưới ô mã. */}
      <p id={`${id}-hint`} className="staff-help">Tra cứu tên và địa chỉ theo mã doanh nghiệp hoặc chi nhánh.</p>
      {/* Vùng trạng thái hiển thị lỗi hoặc kết quả của lượt tra hiện tại. */}
      <div id={`${id}-status`} className={current?.status === 'error' ? 'staff-banner error' : 'staff-help'}
        role="status" aria-atomic="true">{current?.message}</div>
    </div>
  );
}
