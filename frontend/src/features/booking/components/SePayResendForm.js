import { useState } from 'react';
import { apiErrors } from '../../auth/services/authApi';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

export default function SePayResendForm({ bookingId, request, invoice, ready, readOnly, onUpdated }) {
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const latest = invoice.sePayResend;
  const deliveryMessage = latest?.status === 'SMTP_ACCEPTED'
    ? 'Máy chủ thư GCMB đã tiếp nhận email hóa đơn. Vui lòng kiểm tra hộp thư người nhận.' : latest?.message;
  const sandbox = invoice.environment === 'sandbox';
  const recipient = sandbox ? request.contactEmail : invoice.recipientEmail || request.contactEmail;
  const sePayFailed = invoice.emailStatus === 'permanent_failed' && !invoice.emailLookupFailed
    && (!latest || latest.status === 'FAILED');
  const canConfirm = Boolean(recipient) && (sandbox || reason === 'CUSTOMER_REQUEST' || (reason === 'SEPAY_FAILED' && sePayFailed));

  async function submit(event) {
    event.preventDefault();
    if (!canConfirm || busy || readOnly || !ready) return;
    setBusy(true);
    setError('');
    try {
      const updated = await taxInvoiceApi.sePayResend(bookingId, {
        version: request.version, reason: sandbox ? 'SANDBOX_DEMO' : reason, confirmed: true,
      });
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
      <summary>{sandbox ? 'Gửi email hóa đơn' : 'Gửi lại email từ GCMB'}</summary>
      <p>Địa chỉ nhận · <strong>{recipient || 'Chưa có email'}</strong></p>
      <p>Email kèm PDF/XML gốc và đường dẫn tra cứu hóa đơn.</p>
      {!ready && <p className="staff-help">Chưa cấu hình máy chủ thư của GCMB.</p>}
      {deliveryMessage && <p role="status" className="staff-help">{deliveryMessage}</p>}
      {error && <p role="alert" className="staff-banner error">{error}</p>}
      <form onSubmit={submit} aria-busy={busy}>
        <fieldset className="staff-form-grid" disabled={busy || readOnly || !ready}>
          {!sandbox && <label className="staff-field">
            <span>Lý do gửi lại</span>
            <select required value={reason} onChange={(event) => setReason(event.target.value)}>
              <option value="">Chọn lý do</option>
              {sePayFailed && <option value="SEPAY_FAILED">SePay đã hết lượt gửi</option>}
              <option value="CUSTOMER_REQUEST">Khách yêu cầu nhận lại</option>
            </select>
          </label>}
          <div className="staff-actions full">
            <button type="submit" disabled={!canConfirm}>
              {busy ? 'Đang gửi email…' : sandbox ? 'Xác nhận gửi email hóa đơn' : 'Xác nhận gửi lại hóa đơn'}
            </button>
          </div>
        </fieldset>
      </form>
    </details>
  );
}
