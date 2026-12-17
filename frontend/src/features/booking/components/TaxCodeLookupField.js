import { useEffect, useId, useRef, useState } from 'react';
import { apiErrors } from '../../auth/services/authApi';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

export function businessTaxCode(value) {
  const code = value.trim();
  if (!/^[0-9]{10}(?:-?[0-9]{3})?$/.test(code)) return '';
  return code.length === 13 ? `${code.slice(0, 10)}-${code.slice(10)}` : code;
}

export default function TaxCodeLookupField({ bookingId, value, disabled, onChange, onFound }) {
  const id = useId();
  const activeRequest = useRef(null);
  const [lookup, setLookup] = useState(null);
  const code = businessTaxCode(value);
  const current = lookup?.code === code ? lookup : null;
  const loading = current?.status === 'loading';

  useEffect(() => () => { activeRequest.current?.abort(); }, [bookingId]);

  async function find(force = false) {
    if (!code || disabled || activeRequest.current || (current && !force)) return;
    const controller = new AbortController();
    activeRequest.current = controller;
    setLookup({ code, status: 'loading', message: 'Đang tra cứu mã số thuế…' });
    try {
      const business = await taxInvoiceApi.lookupTaxCode(bookingId, code, controller.signal);
      if (controller.signal.aborted) return;
      if (businessTaxCode(business?.taxCode ?? '') !== code) {
        setLookup({ code, status: 'error', message: 'Kết quả tra cứu không khớp mã số thuế đã nhập. Hãy thử lại hoặc nhập thông tin thủ công.' });
        return;
      }
      onFound({ ...business, taxCode: code });
      setLookup({ code, status: 'found', message: 'Đã tìm thấy đơn vị. Hãy kiểm tra tên và địa chỉ trước khi gửi.' });
    } catch (error) {
      if (controller.signal.aborted) return;
      const errors = apiErrors(error);
      setLookup({ code, status: 'error', message: errors.taxCode || 'Chưa thể tra cứu mã số thuế. Bạn có thể nhập thông tin thủ công.' });
    } finally {
      if (activeRequest.current === controller) activeRequest.current = null;
    }
  }

  function change(value) {
    if (businessTaxCode(value) !== code) {
      activeRequest.current?.abort();
      activeRequest.current = null;
      setLookup(null);
    }
    onChange(value);
  }

  return (
    <div className="staff-field tax-code-lookup full">
      <label htmlFor={id}>Mã số thuế hoặc số định danh cá nhân *</label>
      <div className="tax-lookup-controls">
        <input id={id} value={value} maxLength={14} type="text" required
          pattern="(?:[0-9]{10}(?:-?[0-9]{3})?|[0-9]{12})"
          title="Mã số thuế 10 hoặc 13 chữ số, hoặc số định danh cá nhân 12 chữ số"
          aria-describedby={`${id}-hint ${id}-status`}
          onBlur={() => find()} onChange={(event) => change(event.target.value)} />
        <button type="button" disabled={!code || loading || disabled} onClick={() => find(true)}>
          {loading ? 'Đang tra cứu…' : current?.status === 'error' ? 'Thử lại' : 'Tra cứu mã số thuế'}
        </button>
      </div>
      <p id={`${id}-hint`} className="staff-help">Tra cứu tên và địa chỉ theo mã doanh nghiệp hoặc chi nhánh.</p>
      <div id={`${id}-status`} className={current?.status === 'error' ? 'staff-banner error' : 'staff-help'}
        role="status" aria-atomic="true">{current?.message}</div>
    </div>
  );
}
