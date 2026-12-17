import { useRef, useState } from 'react';
import { apiErrors } from '../../auth/services/authApi';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

export default function SePayResendForm({ bookingId, request, invoice, ready, smtpReady, readOnly, onUpdated }) {
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const sending = useRef(false);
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
    if (!canConfirm || sending.current || readOnly || !ready) return;
    sending.current = true;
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
      sending.current = false;
      setBusy(false);
    }
  }

  return (
    <section className="tax-resend-card" aria-labelledby="sepay-email-heading">
      <h4 id="sepay-email-heading">{sandbox ? 'Gửi hóa đơn cho khách' : 'Gửi lại email từ GCMB'}</h4>
      <div className="tax-recipient-preview">
        <span>Địa chỉ nhận</span><strong>{recipient || 'Chưa có email'}</strong>
      </div>
      <p className="staff-help">Email đính kèm tệp PDF và có đường dẫn tra cứu hóa đơn.</p>
      {!ready && <p className="staff-help">{smtpReady
        ? 'Cần kết nối SePay để xác minh hóa đơn và tải tệp trước khi gửi.' : 'Chưa cấu hình máy chủ thư của GCMB.'}</p>}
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
            <button className="staff-primary" type="submit" disabled={!canConfirm}>
              {busy ? 'Đang gửi email…' : sandbox ? 'Gửi email hóa đơn' : 'Gửi lại hóa đơn'}
            </button>
          </div>
        </fieldset>
      </form>
    </section>
  );
}
