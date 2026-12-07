import { useState } from 'react';
import { apiErrors } from '../../auth/services/authApi';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

export default function SePayResendForm({ bookingId, request, invoice, ready, readOnly, onUpdated }) {
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const latest = invoice.sePayResend;
  const sandbox = invoice.environment === 'sandbox';
  const recipient = invoice.recipientEmail || request.contactEmail;
  const sePayFailed = invoice.emailStatus === 'permanent_failed' && !invoice.emailLookupFailed
    && (!latest || latest.status === 'FAILED');
  const canConfirm = reason === 'CUSTOMER_REQUEST' || (reason === 'SEPAY_FAILED' && sePayFailed);

  async function submit(event) {
    event.preventDefault();
    if (!canConfirm) return;
    setBusy(true);
    setError('');
    try {
      const updated = await taxInvoiceApi.sePayResend(bookingId, { version: request.version, reason, confirmed: true });
      onUpdated(updated);
      setReason('');
    } catch (failure) {
      setError(Object.values(apiErrors(failure)).join(' '));
    } finally {
      setBusy(false);
    }
  }

  return (
    <details className="tax-resend-card">
      <summary>Gửi lại email từ GCMB</summary>
      <p>Địa chỉ nhận · <strong>{recipient}</strong></p>
      <p>GCMB gửi kèm PDF/XML gốc và đường dẫn hóa đơn do SePay cung cấp.</p>
      {sandbox && <p className="staff-banner warning">
        Hóa đơn này thuộc Sandbox. Gửi lại email từ GCMB hiện áp dụng cho hóa đơn Production.
        SePay Sandbox mô phỏng lịch sử gửi email.
      </p>}
      {!sandbox && !ready && <p className="staff-help">Chưa cấu hình máy chủ thư của GCMB.</p>}
      {latest?.message && <p role="status" className="staff-help">{latest.message}</p>}
      {error && <p role="alert" className="staff-banner error">{error}</p>}
      <form onSubmit={submit} aria-busy={busy}>
        <fieldset className="staff-form-grid" disabled={sandbox || busy || readOnly || !ready}>
          <label className="staff-field">
            <span>Lý do gửi lại</span>
            <select required value={reason} onChange={(event) => setReason(event.target.value)}>
              <option value="">Chọn lý do</option>
              {sePayFailed && <option value="SEPAY_FAILED">SePay đã hết lượt gửi</option>}
              <option value="CUSTOMER_REQUEST">Khách yêu cầu nhận lại</option>
            </select>
          </label>
          <div className="staff-actions full">
            <button type="submit" disabled={!canConfirm}>{busy ? 'Đang gửi lại…' : 'Xác nhận gửi lại hóa đơn'}</button>
          </div>
        </fieldset>
      </form>
    </details>
  );
}
