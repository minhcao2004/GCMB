import { useEffect, useState } from 'react';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import { apiErrors } from '../../auth/services/authApi';
import SePayDocuments from './SePayDocuments';
import SePayResendForm from './SePayResendForm';
import sePayDemoPdf from '../assets/mau-hoa-don-gtgt-sepay-demo.pdf';

const money = (value) => `${new Intl.NumberFormat('vi-VN').format(Number(value || 0))} đ`;
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date());
const labels = {
  SENDING: 'Đang gửi yêu cầu', UNKNOWN: 'Chưa xác định kết quả',
  REJECTED: 'Yêu cầu chưa thành công', PUBLISHED: 'Đã có số hóa đơn, chờ kết quả cấp mã',
  ISSUED: 'Đã xác nhận cấp mã', CANCELLED: 'Đã hủy',
};
const emailLabels = {
  not_found: 'Chưa có lượt gửi', pending: 'Chờ gửi', sending: 'Đang gửi',
  sent: 'SePay ghi nhận đã gửi', failed: 'Gửi thất bại', retrying: 'Đang thử gửi lại',
  permanent_failed: 'Gửi thất bại, đã hết lượt thử lại',
};
const textError = (error) => Object.values(apiErrors(error)).join(' ');
const sePayReady = (config) => config?.provider === 'SEPAY_EINVOICE' && config.ready && config.mode === 'REAL';

export default function MeInvoicePanel({ detail, accounting, readOnly, onUpdated }) {
  const [config, setConfig] = useState(null);
  const [templates, setTemplates] = useState([]);
  const [series, setSeries] = useState('');
  const [date] = useState(today);
  const [sandboxBuyerBooking, setSandboxBuyerBooking] = useState(null);
  const [preview, setPreview] = useState(null);
  const [confirmed, setConfirmed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const request = detail.request;
  const state = request?.eInvoice || {};
  const id = detail.bookingId;
  const vatSnapshot = detail.bill?.vatSnapshot;
  const frozenLines = new Map((vatSnapshot?.lines || []).map((line) => [line.sourceKey, line]));
  const legacySimulation = state.mode === 'MOCK' && state.state === 'SIMULATED';
  const activeState = legacySimulation ? '' : state.state;
  const sePayInvoice = state.provider === 'SEPAY_EINVOICE';
  const historicalInvoice = !sePayInvoice && Boolean(activeState);
  const inFlight = ['SENDING', 'UNKNOWN', 'PUBLISHED'].includes(activeState);
  const legacyIssued = !state.state && ['ISSUED', 'DELIVERED'].includes(request?.status);
  const mayChooseTemplate = !historicalInvoice && !inFlight && !legacyIssued && !['ISSUED', 'CANCELLED'].includes(activeState);

  useEffect(() => {
    let active = true;
    if (accounting) taxInvoiceApi.meInvoiceConfig().then(async (value) => {
      if (!active) return;
      setConfig(value);
      if (sePayReady(value) && mayChooseTemplate) {
        const values = await taxInvoiceApi.meInvoiceTemplates(id);
        if (active) {
          setTemplates(values);
          setSeries(values.length === 1 ? values[0].InvSeries : '');
        }
      }
    }).catch((failure) => { if (active) setError(textError(failure)); });
    return () => { active = false; };
  }, [accounting, id, mayChooseTemplate]);

  const invoiceEnvironment = state.environment;
  const preparingSePaySandbox = config?.provider === 'SEPAY_EINVOICE' && config.environment === 'sandbox';
  const sandbox = sePayInvoice && activeState ? invoiceEnvironment === 'sandbox' : !historicalInvoice && preparingSePaySandbox;
  const providerReady = sePayReady(config);
  const matchesConfig = !accounting || (providerReady && config.environment === invoiceEnvironment);
  const issuingProvider = templates.find((template) => template.InvSeries === series)?.IssuingProvider;
  const buyerComplete = [request?.buyerName, request?.taxCode, request?.buyerAddress, request?.contactEmail]
    .every((value) => typeof value === 'string' && value.trim());
  const mayPrepare = accounting && providerReady && templates.length > 0 && vatSnapshot && buyerComplete && mayChooseTemplate
    && !(sePayInvoice && state.transactionId);
  const canSync = sePayInvoice && matchesConfig && (inFlight || activeState === 'ISSUED');
  const canDownload = sePayInvoice && matchesConfig && state.transactionId && activeState === 'ISSUED';
  const canShowResend = accounting && canDownload;
  const issuedRecipient = state.recipientEmail || state.payload?.BuyerEmail || request?.contactEmail;
  const statusLabel = activeState === 'ISSUED' ? (sandbox ? 'Đã phát hành thử' : 'Đã phát hành')
    : state.providerStatus === 'Pending' ? 'SePay đang xử lý' : labels[activeState] || activeState;
  const invoiceTotals = (vatSnapshot?.lines || []).reduce((totals, line) => line.invoiceEligible ? {
    base: totals.base + Number(line.base), vat: totals.vat + Number(line.vat),
  } : totals, { base: 0, vat: 0 });
  const invalidate = () => { setPreview(null); setConfirmed(false); };
  const command = () => ({ version: request.version, series, invoiceDate: date,
    ...(preparingSePaySandbox && { useSandboxBuyer: sandboxBuyerBooking === id }),
  });

  async function run(operation) {
    setBusy(true); setError('');
    try { await operation(); } catch (failure) { setError(textError(failure)); }
    finally { setBusy(false); }
  }

  if (!request) return null;
  return (
    <section className="staff-card meinvoice-panel" aria-label="SePay eInvoice">
      <div className="tax-card-heading">
        <h3>SePay eInvoice</h3>
        {(sandbox || config?.environment === 'production') && <span className={`tax-environment${sandbox ? ' is-sandbox' : ''}`}>
          {sandbox ? 'Phát hành thử' : 'Production'}
        </span>}
      </div>
      <p className="staff-help tax-demo-links">
        <a href={sePayDemoPdf} target="_blank" rel="noopener noreferrer">Xem mẫu PDF demo SePay</a>{' '}
        <a href={sePayDemoPdf} download="mau-hoa-don-gtgt-sepay-demo.pdf">Tải mẫu PDF</a>
      </p>
      {sandbox && <p className="staff-banner warning">
        Sandbox dùng hóa đơn thử. Lịch sử gửi email trên SePay Sandbox là dữ liệu mô phỏng.
      </p>}
      {accounting && !config && !error && <p role="status">Đang kiểm tra kết nối hóa đơn điện tử…</p>}
      {config && !providerReady && <p role="alert" className="staff-banner">
        {config.reason || 'Cần bật kết nối SePay eInvoice trên backend.'}
      </p>}
      {legacySimulation && <p className="staff-banner">Yêu cầu đang chờ phát hành qua SePay eInvoice.</p>}
      {legacyIssued && <p>Yêu cầu đã được ghi nhận phát hành bên ngoài.</p>}
      {historicalInvoice && <div>
        <p><strong>Hồ sơ hóa đơn cũ</strong></p>
        {state.invoiceNumber && <p>Số hóa đơn {state.invoiceNumber} · Ký hiệu {state.series}</p>}
        <p>{labels[activeState] || activeState}</p>
        {state.taxCode && <p>Mã cơ quan thuế {state.taxCode}</p>}
      </div>}
      {providerReady && activeState && sePayInvoice && !matchesConfig && <p className="staff-banner">
        Hóa đơn này thuộc môi trường SePay eInvoice {invoiceEnvironment}.
      </p>}
      {!vatSnapshot && <p className="staff-banner warning">Bill lịch sử chưa lưu chi tiết VAT. Kế toán cần đối chiếu số tiền đã thu.</p>}
      {Number(vatSnapshot?.nonInvoiceAmount) > 0 && <p className="staff-banner">
        Khoản bồi thường {money(vatSnapshot.nonInvoiceAmount)} được lập chứng từ thu riêng.
      </p>}
      {error && <p role="alert" className="staff-banner error">{error}</p>}
      {sePayInvoice && activeState && <div className="tax-provider-result" aria-live="polite">
        <p className={`tax-provider-status${activeState === 'ISSUED' ? ' is-issued' : ''}`}><strong>{statusLabel}</strong></p>
        {state.invoiceNumber && <p>Số hóa đơn {state.invoiceNumber} · Ký hiệu {state.series}</p>}
        {state.taxCode && <p>Mã cơ quan thuế {state.taxCode}</p>}
        {state.message && <p>{state.message}</p>}
        {activeState === 'ISSUED' && <p className="tax-recipient-text">
          Email nhận hóa đơn · {issuedRecipient}
        </p>}
        {activeState === 'ISSUED' && issuedRecipient !== request.contactEmail && <p className="staff-help">
          Đây là địa chỉ đã chuyển sang SePay khi phát hành. Email hiện tại của yêu cầu nằm trong thông tin người mua.
        </p>}
        {activeState === 'ISSUED' && <p className="staff-help tax-email-history">
          {sandbox ? 'Lịch sử email Sandbox' : 'Lịch sử email SePay'} · {emailLabels[state.emailStatus] || 'Chưa tra cứu'}
          {state.emailSentAt && ` · ${state.emailSentAt}`}
        </p>}
        {state.emailLookupFailed && <p role="status">Chưa lấy được lịch sử email từ SePay. Có thể tra cứu lại.</p>}
        <dl className="tax-invoice-totals">
          <div><dt>Tiền hàng chưa VAT</dt><dd>{money(invoiceTotals.base)}</dd></div>
          <div><dt>Tiền VAT</dt><dd>{money(invoiceTotals.vat)}</dd></div>
          <div className="tax-total"><dt>Tổng hóa đơn</dt><dd>{money(invoiceTotals.base + invoiceTotals.vat)}</dd></div>
        </dl>
      </div>}
      {accounting && canSync && <button className="tax-sync-button" type="button" disabled={busy || readOnly}
        onClick={() => run(async () => onUpdated(await taxInvoiceApi.meInvoiceSync(id)))}>
        {busy ? 'Đang tra cứu…' : activeState === 'ISSUED' ? 'Tra cứu trạng thái email' : 'Tra cứu trạng thái SePay eInvoice'}
      </button>}
      {canDownload && <SePayDocuments key={`${id}:${state.transactionId}:${accounting}`}
        bookingId={id} accounting={accounting} sandbox={sandbox} invoiceNumber={state.invoiceNumber} disabled={busy} />}
      {canShowResend && <SePayResendForm key={`${id}:${state.transactionId}`} bookingId={id}
        request={request} invoice={state} ready={config?.sePayResendReady} readOnly={readOnly || busy} onUpdated={onUpdated} />}
      {mayPrepare && (
        <form onSubmit={(event) => {
          event.preventDefault();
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
              <input type="date" value={date} readOnly />
            </label>
            {issuingProvider && <p className="staff-help full">
              Nhà phát hành trên SePay · {issuingProvider}
            </p>}
            <div className="tax-recipient-preview full">
              <span>Email nhận hóa đơn</span><strong>{request.contactEmail}</strong>
            </div>
            {preparingSePaySandbox && <label className="meinvoice-confirm full">
              <input type="checkbox" checked={sandboxBuyerBooking === id}
                onChange={(e) => { setSandboxBuyerBooking(e.target.checked ? id : null); invalidate(); }} />
              Dùng thông tin người mua giả đã lưu trên yêu cầu. Chỉ chọn khi tên, địa chỉ và CCCD hoặc mã số thuế đều là dữ liệu thử.
            </label>}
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
        <div className="meinvoice-preview" aria-label="Xem trước hóa đơn SePay eInvoice">
          <p className="staff-banner" role="status">{preview.notice}</p>
          <dl className="staff-summary">
            <dt>Người đặt dịch vụ</dt><dd>{preview.payload.BuyerFullName}</dd>
            <dt>Người mua / đơn vị</dt><dd>{preview.payload.BuyerLegalName}</dd>
            <dt>Mã số thuế hoặc CCCD</dt><dd>{preview.payload.BuyerTaxCode || '—'}</dd>
            <dt>Địa chỉ</dt><dd>{preview.payload.BuyerAddress}</dd>
            <dt>Email nhận trên SePay{preparingSePaySandbox ? ' Sandbox' : ''}</dt>
            <dd>{preview.payload.BuyerEmail || request.contactEmail}</dd>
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
          <label className="meinvoice-confirm"><input type="checkbox" checked={confirmed} disabled={busy || readOnly}
            onChange={(e) => setConfirmed(e.target.checked)} />
            Tôi đã kiểm tra hóa đơn và xác nhận gửi yêu cầu phát hành cùng email người nhận đến SePay eInvoice.
          </label>
          <button type="button" className="staff-primary" disabled={!confirmed || busy || readOnly}
            onClick={() => run(async () => {
              const result = await taxInvoiceApi.meInvoiceIssue(id, { ...command(), confirmed: true, previewHash: preview.previewHash });
              onUpdated(result); invalidate();
            })}>{busy ? 'Đang xử lý…' : `Phát hành qua SePay eInvoice${preparingSePaySandbox ? ' Sandbox' : ''}`}</button>
        </div>
      )}
    </section>
  );
}
