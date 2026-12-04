import { useEffect, useState } from 'react';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import { apiErrors } from '../../auth/services/authApi';

const money = (value) => `${new Intl.NumberFormat('vi-VN').format(Number(value || 0))} đ`;
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date());
const labels = {
  SENDING: 'Đang chờ kết quả', UNKNOWN: 'Chưa xác định kết quả', REJECTED: 'MISA từ chối',
  PUBLISHED: 'Chờ xác nhận cấp mã', ISSUED: 'Đã xác nhận cấp mã',
  SIMULATED: 'Đã tạo bản mô phỏng', CANCELLED: 'Đã hủy trên MISA',
};
const textError = (error) => Object.values(apiErrors(error)).join(' ');
const deliveryLabels = {
  SIMULATED: 'Đã mô phỏng gửi email', SENDING: 'Đang gửi yêu cầu tới MISA',
  QUEUED: 'MISA đang xử lý yêu cầu gửi', SENT: 'MISA xác nhận đã gửi email',
  FAILED: 'Gửi email thất bại', UNKNOWN: 'Chưa xác định kết quả gửi email',
};
const pendingDelivery = ['SENDING', 'QUEUED', 'UNKNOWN'];
const sampleDeliveryLabels = {
  SENDING: 'Đang gửi email hóa đơn mẫu', SMTP_ACCEPTED: 'Máy chủ thư đã nhận email mẫu',
  FAILED: 'Gửi email mẫu thất bại', UNKNOWN: 'Chưa xác định kết quả gửi email mẫu',
};

function InvoiceDeliveryForm({ request, delivery, customer, busy, readOnly, mock, sandbox, sample, onSend }) {
  const [recipientName, setRecipientName] = useState(delivery?.recipientName || customer || request.buyerName || '');
  const [recipientEmail, setRecipientEmail] = useState(delivery?.recipientEmail || request.contactEmail || '');
  const [checked, setChecked] = useState(false);
  const title = sample ? 'Gửi email hóa đơn mẫu' : 'Gửi hóa đơn GTGT';
  const confirmation = sample ? 'Xác nhận gửi bản hóa đơn mô phỏng đến email đã nhập.' : mock
    ? 'Xác nhận mô phỏng gửi đến địa chỉ trên.' : sandbox ? 'Xác nhận gửi email thử từ MISA Sandbox đến địa chỉ trên.'
      : 'Xác nhận gửi hóa đơn GTGT đến địa chỉ trên.';
  const action = sample ? title : mock ? 'Mô phỏng gửi email' : sandbox ? 'Gửi email thử qua MISA' : 'Gửi hóa đơn qua email';

  return <form className="meinvoice-preview" aria-label={title} onSubmit={(event) => {
    event.preventDefault();
    if (checked && recipientName.trim()) onSend({ version: request.version, recipientName: recipientName.trim(),
      recipientEmail: recipientEmail.trim(), confirmed: true });
  }}>
    <h4>{title}</h4>
    <fieldset disabled={busy || readOnly} className="staff-form-grid">
      <label className="staff-field"><span>Tên người nhận *</span>
        <input required maxLength={200} value={recipientName} onChange={(event) => {
          setRecipientName(event.target.value); setChecked(false);
        }} />
      </label>
      <label className="staff-field"><span>Email người nhận *</span>
        <input type="email" required maxLength={254} value={recipientEmail} onChange={(event) => {
          setRecipientEmail(event.target.value); setChecked(false);
        }} />
      </label>
      <label className="meinvoice-confirm full"><input type="checkbox" checked={checked}
        onChange={(event) => setChecked(event.target.checked)} />
        {confirmation}
      </label>
      <div className="staff-actions full"><button className="staff-primary" type="submit" disabled={!checked || !recipientName.trim()}>
        {busy ? 'Đang xử lý…' : action}
      </button></div>
    </fieldset>
  </form>;
}

export default function MeInvoicePanel({ detail, accounting, readOnly, onUpdated }) {
  const [config, setConfig] = useState(null);
  const [templates, setTemplates] = useState([]);
  const [series, setSeries] = useState('');
  const [date, setDate] = useState(today);
  const [preview, setPreview] = useState(null);
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [pdf, setPdf] = useState('');
  const [templatePdf, setTemplatePdf] = useState(null);
  const request = detail.request;
  const state = request?.eInvoice || {};
  const delivery = state.delivery || {};
  const sampleDelivery = state.sampleDelivery || {};
  const id = detail.bookingId;
  const vatSnapshot = detail.bill?.vatSnapshot;
  const frozenLines = new Map((vatSnapshot?.lines || []).map((line) => [line.sourceKey, line]));

  useEffect(() => {
    let active = true;
    if (accounting) taxInvoiceApi.meInvoiceConfig().then(async (value) => {
      if (!active) return;
      setConfig(value);
      if (value.ready) {
        const values = await taxInvoiceApi.meInvoiceTemplates(id);
        if (active) {
          setTemplates(values);
          setSeries(values.length === 1 ? values[0].InvSeries : '');
        }
      }
    }).catch((failure) => { if (active) setError(textError(failure)); });
    return () => { active = false; };
  }, [accounting, id]);

  const mock = config?.mode === 'MOCK';
  const sandbox = config?.mode === 'REAL' && config.environment === 'sandbox';
  const inFlight = ['SENDING', 'UNKNOWN', 'PUBLISHED'].includes(state.state);
  const legacyIssued = !state.state && ['ISSUED', 'DELIVERED'].includes(request?.status);
  const buyerComplete = [request?.buyerName, request?.taxCode, request?.buyerAddress, request?.contactEmail]
    .every((value) => typeof value === 'string' && value.trim());
  const mayPrepare = accounting && config?.ready && vatSnapshot && buyerComplete && !inFlight && !legacyIssued
    && !['ISSUED', 'CANCELLED'].includes(state.state) && (state.state !== 'SIMULATED' || !mock);
  const maySend = accounting && config?.ready && ![...pendingDelivery, 'SENT', 'SIMULATED'].includes(delivery.status)
    && (mock ? state.state === 'SIMULATED' && state.mode === 'MOCK' && !config.sampleEmailEnabled
      : state.state === 'ISSUED' && state.mode === 'REAL' && state.environment === config.environment);
  const maySendSample = accounting && config?.sampleEmailReady && state.state === 'SIMULATED' && state.mode === 'MOCK'
    && ![...pendingDelivery, 'SMTP_ACCEPTED'].includes(sampleDelivery.status);
  const invoiceTotals = (vatSnapshot?.lines || []).reduce((totals, line) => line.invoiceEligible ? {
    base: totals.base + Number(line.base), vat: totals.vat + Number(line.vat),
  } : totals, { base: 0, vat: 0 });
  const invalidate = () => { setPreview(null); setConfirmed(false); setTemplatePdf(null); };
  const command = () => ({ version: request.version, series, invoiceDate: date });

  async function run(operation) {
    setBusy(true); setError('');
    try { await operation(); } catch (failure) { setError(textError(failure)); }
    finally { setBusy(false); }
  }

  if (!request) return null;
  return (
    <section className="staff-card meinvoice-panel" aria-label="MISA meInvoice">
      <h3>MISA meInvoice</h3>
      {(mock || state.mode === 'MOCK') && (
        <p className="staff-banner warning" role="status">
          {config?.sampleEmailReady || sampleDelivery.status
            ? 'HÓA ĐƠN MẪU GCMB. Email đính kèm bản mô phỏng có nhãn không có giá trị hóa đơn thuế.'
            : 'MÔ PHỎNG LOCAL. Việc phát hành và gửi email chỉ được ghi nhận trong ứng dụng.'}
        </p>
      )}
      {accounting && config?.ready && config.sampleEmailEnabled && !config.sampleEmailReady && (
        <p className="staff-banner warning">Cần cấu hình máy chủ SMTP và địa chỉ gửi để gửi email hóa đơn mẫu.</p>
      )}
      {(config?.mode === 'REAL' && config.environment === 'sandbox') || (state.mode === 'REAL' && state.environment === 'sandbox') ? (
        <p className="staff-banner warning">Môi trường kiểm thử MISA, không phải hóa đơn vận hành.</p>
      ) : null}
      {accounting && !config && !error && <p role="status">Đang kiểm tra kết nối meInvoice…</p>}
      {config && !config.ready && <p className="staff-banner">{config.reason}</p>}
      {accounting && !buyerComplete && !legacyIssued && !state.state && <p className="staff-banner warning">
        Bổ sung tên, mã số thuế hoặc số định danh, địa chỉ và email người mua trước khi xem trước hóa đơn.
      </p>}
      {legacyIssued && <p>Yêu cầu đã được ghi nhận phát hành bên ngoài; không phát hành thêm qua MISA.</p>}
      {!vatSnapshot && <p className="staff-banner warning">Bill lịch sử chưa chốt VAT trước thu tiền. Giữ nguyên số tiền đã thu; kế toán cần xử lý riêng trước khi xuất hóa đơn.</p>}
      {Number(vatSnapshot?.nonInvoiceAmount) > 0 && <p className="staff-banner">Khoản bồi thường bằng tiền {money(vatSnapshot.nonInvoiceAmount)} dùng chứng từ thu riêng, được loại khỏi hóa đơn GTGT.</p>}
      {error && <p role="alert" className="staff-banner error">{error}</p>}
      {state.state && (
        <div aria-live="polite">
          <p><strong>{labels[state.state] || state.state}</strong></p>
          {state.invoiceNumber && <p>Số hóa đơn: {state.invoiceNumber} · Ký hiệu: {state.series}</p>}
          {state.taxCode && <p>Mã cơ quan thuế: {state.taxCode}</p>}
          {state.message && <p>{state.message}</p>}
          {vatSnapshot && ['ISSUED', 'SIMULATED'].includes(state.state) && <dl className="staff-summary">
            <dt>Tiền hàng chưa VAT</dt><dd>{money(invoiceTotals.base)}</dd>
            <dt>Tiền VAT</dt><dd>{money(invoiceTotals.vat)}</dd>
            <dt>Tổng hóa đơn GTGT</dt><dd>{money(invoiceTotals.base + invoiceTotals.vat)}</dd>
          </dl>}
        </div>
      )}
      {accounting && inFlight && (
        <button type="button" disabled={busy || readOnly}
          onClick={() => run(async () => onUpdated(await taxInvoiceApi.meInvoiceSync(id)))}>
          {busy ? 'Đang tra cứu…' : 'Tra cứu trạng thái MISA'}
        </button>
      )}
      {state.state === 'ISSUED' && (
        <div className="staff-actions">
          <button type="button" disabled={busy} onClick={() => run(async () => {
            const result = await taxInvoiceApi.meInvoiceView(id, accounting); setPdf(result.url);
          })}>Lấy liên kết PDF từ MISA</button>
          {pdf && <a href={pdf} target="_blank" rel="noopener noreferrer">Mở PDF hóa đơn (liên kết tạm thời)</a>}
        </div>
      )}
      {state.state === 'SIMULATED' && state.mode === 'MOCK' && (
        <div className="staff-actions">
          <a href={taxInvoiceApi.meInvoiceSampleUrl(id, accounting)} target="_blank" rel="noopener noreferrer">
            Xem hóa đơn mẫu GCMB
          </a>
        </div>
      )}
      {delivery.status && !(delivery.status === 'SIMULATED' && sampleDelivery.status) && <div className="staff-banner" role="status">
        <strong>{deliveryLabels[delivery.status] || delivery.status}</strong>
        {delivery.recipientEmail && <p>{delivery.recipientName} · {delivery.recipientEmail}</p>}
        {delivery.message && <p>{delivery.message}</p>}
      </div>}
      {accounting && delivery.mode === 'REAL' && pendingDelivery.includes(delivery.status) && <button type="button"
        disabled={busy || readOnly} onClick={() => run(async () => onUpdated(await taxInvoiceApi.meInvoiceSyncEmail(id)))}>
        Tra cứu trạng thái gửi email
      </button>}
      {maySend && <InvoiceDeliveryForm key={delivery.updatedAt || 'unsent'} request={request} delivery={delivery} customer={detail.customer}
        busy={busy} readOnly={readOnly} mock={mock} sandbox={sandbox}
        onSend={(body) => run(async () => onUpdated(await taxInvoiceApi.meInvoiceSendEmail(id, body)))} />}
      {sampleDelivery.status && <div className="staff-banner" role="status">
        <strong>{sampleDeliveryLabels[sampleDelivery.status] || sampleDelivery.status}</strong>
        {sampleDelivery.recipientEmail && <p>{sampleDelivery.recipientName} · {sampleDelivery.recipientEmail}</p>}
        {sampleDelivery.message && <p>{sampleDelivery.message}</p>}
      </div>}
      {maySendSample && <InvoiceDeliveryForm key={sampleDelivery.updatedAt || 'sample-unsent'} request={request}
        delivery={sampleDelivery} customer={detail.customer} busy={busy} readOnly={readOnly} sample
        onSend={(body) => run(async () => onUpdated(await taxInvoiceApi.meInvoiceSendSampleEmail(id, body)))} />}
      {mayPrepare && (
        <form onSubmit={(event) => {
          event.preventDefault();
          setTemplatePdf(null);
          run(async () => { const result = await taxInvoiceApi.meInvoicePreview(id, command());
            setPreview({ ...result, requestVersion: request.version }); setConfirmed(false); });
        }}>
          <fieldset disabled={busy || readOnly} className="staff-form-grid">
            <label className="staff-field"><span>Mẫu hóa đơn GTGT *</span>
              <select required value={series} onChange={(e) => { setSeries(e.target.value); invalidate(); }}>
                <option value="">Chọn ký hiệu</option>
                {templates.map((item) => <option key={item.InvSeries} value={item.InvSeries}>
                  {item.InvSeries} · {item.TemplateName}
                </option>)}
              </select>
            </label>
            <label className="staff-field"><span>Ngày hóa đơn *</span>
              <input required type="date" value={date} onChange={(e) => { setDate(e.target.value); invalidate(); }} />
            </label>
            <p className="staff-help full">Tiền hàng và VAT lấy từ số tiền đã chốt khi thanh toán. VAT của tiền phòng được tách từ giá đã gồm thuế.</p>
            <div className="staff-table-wrap full">
              <table><thead><tr><th>Hàng hóa / dịch vụ</th><th>Tiền hàng trước thuế</th><th>Thuế suất đã chốt</th><th>Tiền VAT</th></tr></thead>
                <tbody>{(detail.bill?.lines || []).map((line) => (
                  <tr key={line.id}><td>{line.description}</td><td>{money(frozenLines.get(line.taxKey)?.base)}</td><td>
                    {frozenLines.get(line.taxKey)?.invoiceEligible === false ? 'Chứng từ thu riêng' : `${frozenLines.get(line.taxKey)?.rate ?? '—'}%`}
                  </td><td>{money(frozenLines.get(line.taxKey)?.vat)}</td></tr>
                ))}</tbody>
              </table>
            </div>
            <div className="staff-actions full"><button type="submit">{busy ? 'Đang xử lý…' : 'Xem trước hóa đơn'}</button></div>
          </fieldset>
        </form>
      )}
      {preview?.requestVersion === request.version && preview && mayPrepare && (
        <div className="meinvoice-preview" aria-label="Xem trước hóa đơn meInvoice">
          <p className="staff-banner" role="status">{preview.notice}</p>
          <dl className="staff-summary">
            <dt>Người đặt dịch vụ</dt><dd>{preview.payload.BuyerFullName}</dd>
            <dt>Người mua / đơn vị</dt><dd>{preview.payload.BuyerLegalName}</dd>
            <dt>Mã số thuế</dt><dd>{preview.payload.BuyerTaxCode || '—'}</dd>
            <dt>Địa chỉ</dt><dd>{preview.payload.BuyerAddress}</dd>
            <dt>Email nhận hóa đơn</dt><dd>{preview.payload.BuyerEmail}</dd>
            {preview.payload.RoomNo && <><dt>Phòng số</dt><dd>{preview.payload.RoomNo}</dd></>}
            {preview.payload.CheckIn && <><dt>Ngày đến</dt><dd>{preview.payload.CheckIn}</dd></>}
            {preview.payload.CheckOut && <><dt>Ngày đi</dt><dd>{preview.payload.CheckOut}</dd></>}
            <dt>Tiền hàng chưa VAT sau chiết khấu</dt><dd>{money(preview.payload.TotalAmountWithoutVATOC)}</dd>
            <dt>Tiền VAT</dt><dd>{money(preview.payload.TotalVATAmountOC)}</dd>
            <dt>Tổng hóa đơn</dt><dd>{money(preview.payload.TotalAmountOC)}</dd>
          </dl>
          <div className="staff-table-wrap"><table><thead><tr><th>Dòng hóa đơn</th><th>Tiền trước thuế</th><th>Thuế suất</th><th>Tiền VAT</th></tr></thead>
            <tbody>{preview.payload.InvoiceDetail.map((line) => <tr key={line.LineNumber}>
              <td>{line.ItemName}</td><td>{money(line.AmountWithoutVATOC)}</td><td>{line.VATRateName}</td><td>{money(line.VATAmountOC)}</td>
            </tr>)}</tbody></table></div>
          {sandbox && <div className="staff-actions">
            <button type="button" disabled={busy || readOnly} onClick={() => {
              setTemplatePdf(null);
              run(async () => setTemplatePdf(await taxInvoiceApi.meInvoiceTemplatePreview(id, {
                ...command(), previewHash: preview.previewHash,
              })));
            }}>{templatePdf ? 'Lấy lại PDF mẫu từ MISA Sandbox' : 'Lấy PDF mẫu từ MISA Sandbox'}</button>
            {templatePdf && <a href={templatePdf.url} target="_blank" rel="noopener noreferrer">
              Mở PDF mẫu MISA Sandbox (hiệu lực {templatePdf.expiresInSeconds} giây)
            </a>}
          </div>}
          <label className="meinvoice-confirm"><input type="checkbox" checked={confirmed} disabled={busy || readOnly}
            onChange={(e) => setConfirmed(e.target.checked)} />
            {mock ? 'Tôi đã kiểm tra và xác nhận tạo bản mô phỏng.' : 'Tôi đã kiểm tra người mua, ngày, số tiền và thuế suất; xác nhận gửi phát hành qua MISA.'}
          </label>
          <button type="button" className="staff-primary" disabled={!confirmed || busy || readOnly}
            onClick={() => run(async () => {
              const result = await taxInvoiceApi.meInvoiceIssue(id, { ...command(), confirmed: true, previewHash: preview.previewHash });
              onUpdated(result); invalidate();
            })}>{busy ? 'Đang xử lý…' : mock ? 'Tạo bản mô phỏng' : 'Xác nhận phát hành qua MISA'}</button>
        </div>
      )}
    </section>
  );
}
