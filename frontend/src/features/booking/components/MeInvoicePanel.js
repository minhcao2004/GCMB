import { useEffect, useRef, useState } from 'react';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import { apiErrors } from '../../auth/services/authApi';
import SePayDocuments from './SePayDocuments';
import SePayResendForm from './SePayResendForm';

const money = (value) => `${new Intl.NumberFormat('vi-VN').format(Number(value || 0))} đ`;
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date());
const labels = {
  SENDING: 'Đang gửi yêu cầu', UNKNOWN: 'Chưa xác định kết quả',
  REJECTED: 'Yêu cầu chưa thành công', PUBLISHED: 'Đã có số hóa đơn, chờ kết quả cấp mã',
  ISSUED: 'Đã phát hành', CANCELLED: 'Đã hủy',
};
const emailLabels = {
  not_found: 'Chưa có lượt gửi', pending: 'Chờ gửi', sending: 'Đang gửi',
  sent: 'SePay ghi nhận đã gửi', failed: 'Gửi thất bại', retrying: 'Đang thử gửi lại',
  permanent_failed: 'Gửi thất bại, đã hết lượt thử lại',
};
const textError = (error) => Object.values(apiErrors(error)).join(' ');
const sePayReady = (config) => config?.provider === 'SEPAY_EINVOICE' && config.ready && config.mode === 'REAL';
const isPending = (state) => ['SENDING', 'UNKNOWN', 'PUBLISHED'].includes(state);
const syncDelays = [0, 3000, 6000];

function InvoiceTotals({ base, vat, total }) {
  return <dl className="tax-invoice-totals">
    <div><dt>Tiền hàng chưa VAT</dt><dd>{money(base)}</dd></div>
    <div><dt>Tiền VAT</dt><dd>{money(vat)}</dd></div>
    <div className="tax-total"><dt>Tổng hóa đơn</dt><dd>{money(total)}</dd></div>
  </dl>;
}

function savedInvoiceTotals(payload, snapshot) {
  if (payload?.TotalAmountWithoutVATOC != null && payload.TotalVATAmountOC != null && payload.TotalAmountOC != null) {
    return { base: payload.TotalAmountWithoutVATOC, vat: payload.TotalVATAmountOC, total: payload.TotalAmountOC };
  }
  if (!snapshot) return null;
  const lines = (snapshot.lines || []).concat(snapshot.fnb || []);
  const { base, vat } = lines.reduce((totals, line) => line.invoiceEligible ? {
    base: totals.base + Number(line.base), vat: totals.vat + Number(line.vat),
  } : totals, { base: 0, vat: 0 });
  return { base, vat, total: base + vat };
}

export default function MeInvoicePanel({ detail, accounting, readOnly, onUpdated, deliveryForm }) {
  const [config, setConfig] = useState(null);
  const [templateLookup, setTemplateLookup] = useState(null);
  const [selectedSeries, setSelectedSeries] = useState('');
  const [sandboxBuyer, setSandboxBuyer] = useState(false);
  const [preview, setPreview] = useState(null);
  const [previewAttempt, setPreviewAttempt] = useState(0);
  const [action, setAction] = useState('');
  const [error, setError] = useState('');
  const [connection, setConnection] = useState({ attempt: 0, loading: true, error: '' });
  const { attempt, loading: connectionLoading, error: connectionError } = connection;
  const activeOperation = useRef(null);
  const request = detail.request;
  const version = request?.version;
  const state = request?.eInvoice || {};
  const id = detail.bookingId;
  const date = today();
  const vatSnapshot = detail.bill?.vatSnapshot;
  const legacySimulation = state.mode === 'MOCK' && state.state === 'SIMULATED';
  const activeState = legacySimulation ? '' : state.state;
  const sePayInvoice = state.provider === 'SEPAY_EINVOICE';
  const historicalInvoice = !sePayInvoice && Boolean(activeState);
  const inFlight = isPending(activeState);
  const issued = activeState === 'ISSUED';
  const legacyIssued = !state.state && ['ISSUED', 'DELIVERED'].includes(request?.status);
  const mayChooseTemplate = !historicalInvoice && !inFlight && !legacyIssued && !issued
    && activeState !== 'CANCELLED' && !(sePayInvoice && state.transactionId);
  const preparingSandbox = config?.environment === 'sandbox' && config?.provider === 'SEPAY_EINVOICE';
  const mayPrepare = accounting && mayChooseTemplate && detail.bill?.status === 'SETTLED' && Boolean(vatSnapshot);

  useEffect(() => {
    if (!accounting) return undefined;
    let active = true;
    Promise.resolve().then(async () => {
      if (!active) return;
      const value = await taxInvoiceApi.meInvoiceConfig();
      if (!active) return;
      setConfig(value);
      setConnection({ attempt, loading: false, error: '' });
    }).catch((failure) => {
      if (active) setConnection({ attempt, loading: false, error: textError(failure) });
    });
    return () => { active = false; };
  }, [accounting, attempt, id]);

  useEffect(() => () => { activeOperation.current?.abort(); }, [id]);

  const invoiceEnvironment = state.environment;
  const sandbox = sePayInvoice && activeState ? invoiceEnvironment === 'sandbox' : !historicalInvoice && preparingSandbox;
  const providerReady = sePayReady(config);
  const lookupKey = mayPrepare && providerReady && !connectionLoading && !connectionError ? `${id}:${attempt}` : '';
  const currentLookup = lookupKey && templateLookup?.key === lookupKey ? templateLookup : null;
  const templates = currentLookup?.values || [];

  useEffect(() => {
    if (!lookupKey) return undefined;
    let active = true;
    Promise.resolve().then(async () => {
      if (!active) return;
      const values = await taxInvoiceApi.meInvoiceTemplates(id);
      if (active) setTemplateLookup({ key: lookupKey, values });
    }).catch((failure) => {
      if (active) setTemplateLookup({ key: lookupKey, error: textError(failure) });
    });
    return () => { active = false; };
  }, [lookupKey, id]);

  const matchesConfig = !accounting || (config?.provider === 'SEPAY_EINVOICE' && config.enabled !== false
    && config.environment === invoiceEnvironment);
  const template = templates.find((value) => value.InvSeries === selectedSeries) || templates[0];
  const series = template?.InvSeries;
  const buyerComplete = [request?.buyerName, request?.taxCode, request?.buyerAddress, request?.contactEmail]
    .every((value) => typeof value === 'string' && value.trim());
  const missingTemplates = currentLookup?.values?.length === 0;
  const canPreview = Boolean(series) && buyerComplete;
  const useSandboxBuyer = preparingSandbox ? sandboxBuyer : undefined;
  const previewKey = canPreview ? JSON.stringify([id, version, series, date, useSandboxBuyer, previewAttempt]) : '';
  const canSync = accounting && sePayInvoice && matchesConfig && (inFlight || issued);
  const documentKey = state.transactionId || (state.refId === id ? state.refId : '');
  const canDownload = sePayInvoice && matchesConfig && documentKey && issued;
  const issuedRecipient = state.recipientEmail || state.payload?.BuyerEmail || request?.contactEmail;
  const statusLabel = state.providerStatus === 'Pending' && !issued ? 'SePay đang xử lý' : labels[activeState] || activeState;
  const invoiceTotals = savedInvoiceTotals(state.payload, vatSnapshot);
  const currentPreview = previewKey && preview?.key === previewKey ? preview : null;
  const payload = currentPreview?.result?.payload;
  const loadingPreview = Boolean(lookupKey && !currentLookup) || (canPreview && !currentPreview);
  const busy = Boolean(action);

  useEffect(() => {
    if (!previewKey) return undefined;
    const controller = new AbortController();
    Promise.resolve().then(async () => {
      if (controller.signal.aborted) return;
      const result = await taxInvoiceApi.meInvoicePreview(id, { version, series, invoiceDate: date, useSandboxBuyer }, controller.signal);
      if (!controller.signal.aborted) setPreview({ key: previewKey, result });
    }).catch((failure) => {
      if (!controller.signal.aborted) setPreview({ key: previewKey, error: textError(failure) });
    });
    return () => controller.abort();
  }, [previewKey, id, version, series, date, useSandboxBuyer]);

  async function run(nextAction, operation) {
    if (activeOperation.current || readOnly) return;
    const controller = new AbortController();
    activeOperation.current = controller;
    setAction(nextAction);
    setError('');
    try {
      await operation(controller.signal);
    } catch (failure) {
      if (!controller.signal.aborted) setError(textError(failure));
    } finally {
      if (activeOperation.current === controller) {
        activeOperation.current = null;
        if (!controller.signal.aborted) setAction('');
      }
    }
  }

  async function issue(signal) {
    let result = await taxInvoiceApi.meInvoiceIssue(id, {
      version, series, invoiceDate: date, useSandboxBuyer, confirmed: true, previewHash: currentPreview.result.previewHash,
    });
    if (signal.aborted) return;
    onUpdated(result);
    for (const delay of syncDelays) {
      const invoice = result.request?.eInvoice;
      if (!isPending(invoice?.state) || invoice?.providerStatus?.toLowerCase() === 'failed') break;
      if (delay) await new Promise((resolve) => setTimeout(resolve, delay));
      if (signal.aborted) return;
      result = await taxInvoiceApi.meInvoiceSync(id, signal);
      if (signal.aborted) return;
      onUpdated(result);
    }
  }

  function sync() {
    return run('sync', async (signal) => {
      const result = await taxInvoiceApi.meInvoiceSync(id, signal);
      if (!signal.aborted) onUpdated(result);
    });
  }

  if (!request) return null;
  return (
    <section className="staff-card meinvoice-panel" aria-label="SePay eInvoice">
      <div className="tax-card-heading">
        <h3>SePay eInvoice</h3>
        {(sandbox || config?.environment === 'production') && <span className="tax-environment">{sandbox ? 'Sandbox' : 'Production'}</span>}
      </div>
      {mayPrepare && <section className="meinvoice-preview" aria-labelledby="sepay-preview-heading">
        <header className="tax-preview-heading">
          <h4 id="sepay-preview-heading">Xem trước hóa đơn</h4>
          <p>Hóa đơn giá trị gia tăng</p>
        </header>
        {loadingPreview && <p role="status" className="staff-help">Đang tải bản xem trước…</p>}
        {currentPreview?.error && <>
          <p role="alert" className="staff-banner error">{currentPreview.error}</p>
          <button type="button" className="tax-sync-button" onClick={() => setPreviewAttempt((value) => value + 1)}>
            Tải lại bản xem trước
          </button>
        </>}
        {!buyerComplete && <p className="staff-banner warning">Bổ sung thông tin người mua để xem trước hóa đơn.</p>}
        {payload && <>
          <dl className="tax-preview-fields">
            <div><dt>Người mua / đơn vị</dt><dd>{payload.BuyerLegalName}</dd></div>
            <div><dt>Mã số thuế hoặc CCCD</dt><dd>{payload.BuyerTaxCode || '—'}</dd></div>
            <div><dt>Email nhận hóa đơn</dt><dd>{payload.BuyerEmail || request.contactEmail}</dd></div>
            <div><dt>Địa chỉ</dt><dd>{payload.BuyerAddress}</dd></div>
          </dl>
          <div className="staff-table-wrap tax-preview-lines" tabIndex={0} role="region" aria-label="Các dòng hóa đơn">
            <table><thead><tr><th scope="col">Hàng hóa / dịch vụ</th><th scope="col">Tiền chưa VAT</th><th scope="col">Thuế suất</th><th scope="col">Tiền VAT</th></tr></thead>
              <tbody>{payload.InvoiceDetail.map((line) => <tr key={line.LineNumber}>
                <td>{line.ItemName}</td><td>{money(line.AmountWithoutVATOC)}</td><td>{line.VATRateName}</td><td>{money(line.VATAmountOC)}</td>
              </tr>)}</tbody></table>
          </div>
          <InvoiceTotals base={payload.TotalAmountWithoutVATOC} vat={payload.TotalVATAmountOC} total={payload.TotalAmountOC} />
        </>}
        {canPreview && <fieldset disabled={busy || readOnly} className="tax-issue-settings">
          {templates.length > 1 ? <label className="staff-field"><span>Ký hiệu hóa đơn GTGT</span>
            <select value={series} onChange={(event) => setSelectedSeries(event.target.value)}>
              {templates.map((item) => <option key={item.InvSeries} value={item.InvSeries}>{item.InvSeries} · {item.TemplateName}</option>)}
            </select>
          </label> : <div><span>Ký hiệu hóa đơn</span><strong>{series}</strong></div>}
          <div><span>Ngày lập</span><strong>{date.split('-').reverse().join('/')}</strong></div>
          {preparingSandbox && <label className="meinvoice-confirm">
            <input type="checkbox" checked={sandboxBuyer} onChange={(event) => setSandboxBuyer(event.target.checked)} />
            <span>Dùng thông tin người mua giả đã lưu trên yêu cầu. Chỉ chọn khi thông tin người mua là dữ liệu thử.</span>
          </label>}
        </fieldset>}
        {payload && <div className="tax-issue-action">
          {preparingSandbox && <p className="staff-help">SePay Sandbox mô phỏng gửi email khi phát hành thử.</p>}
          <button type="button" className="staff-primary" disabled={busy || readOnly} onClick={() => run('issue', issue)}>
            {action === 'issue' ? 'Đang gửi yêu cầu…' : preparingSandbox ? 'Phát hành thử qua SePay' : 'Phát hành qua SePay'}
          </button>
        </div>}
      </section>}
      {accounting && connectionLoading && <p role="status" className="staff-help">Đang kiểm tra kết nối hóa đơn điện tử…</p>}
      {accounting && (connectionError || currentLookup?.error || (config && !providerReady) || missingTemplates) && <>
        {!connectionLoading && <p role="alert" className="staff-banner error">
          {connectionError || currentLookup?.error || config?.reason || (missingTemplates
            ? 'Tài khoản SePay chưa có mẫu hóa đơn GTGT khả dụng.' : 'Cần bật kết nối SePay eInvoice trên backend.')}
        </p>}
        <button className="tax-sync-button" type="button" disabled={connectionLoading || busy}
          onClick={() => setConnection((current) => current.loading ? current : {
            attempt: current.attempt + 1, loading: true, error: '',
          })}>
          Thử lại kết nối SePay
        </button>
      </>}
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
        <p className={`tax-provider-status${issued ? ' is-issued' : ''}`}><strong>{statusLabel}</strong></p>
        {state.invoiceNumber && <p>Số hóa đơn {state.invoiceNumber} · Ký hiệu {state.series}</p>}
        {state.taxCode && <p>Mã cơ quan thuế {state.taxCode}</p>}
        {inFlight && action === 'issue' ? <p>Đang lấy kết quả phát hành từ SePay…</p>
          : !issued && state.message && <p>{state.message}</p>}
      </div>}
      {canDownload && <SePayDocuments key={`${id}:${documentKey}:${accounting}`}
        bookingId={id} accounting={accounting} invoiceNumber={state.invoiceNumber} />}
      {accounting && canDownload && <SePayResendForm key={`${id}:${documentKey}`} bookingId={id}
        request={request} invoice={state} ready={config?.sePayResendReady} smtpReady={config?.sePaySmtpReady}
        readOnly={readOnly || busy} onUpdated={onUpdated} />}
      {issued && sePayInvoice && <div className="tax-email-history">
        <p className="staff-help">Email đã chuyển sang SePay · {issuedRecipient}</p>
        <p className="staff-help">
          {sandbox ? 'Lịch sử email Sandbox' : 'Lịch sử email SePay'} · {emailLabels[state.emailStatus] || 'Chưa cập nhật'}
          {state.emailSentAt && ` · ${state.emailSentAt}`}
        </p>
        {state.emailLookupFailed && <p role="status" className="staff-help">Chưa lấy được lịch sử email từ SePay.</p>}
        {canSync && <button type="button" disabled={busy || readOnly} onClick={sync}>
          {action === 'sync' ? 'Đang cập nhật…' : 'Cập nhật trạng thái email'}
        </button>}
      </div>}
      {accounting && issued && sePayInvoice && invoiceEnvironment === 'production' && deliveryForm && (
        <details className="tax-delivery-details">
          <summary>Ghi nhận giao khách</summary>
          {deliveryForm}
        </details>
      )}
      {canSync && inFlight && action !== 'issue' && <button className="tax-sync-button" type="button" disabled={busy || readOnly} onClick={sync}>
        {action === 'sync' ? 'Đang tra cứu…' : 'Tra cứu kết quả phát hành'}
      </button>}
      {invoiceTotals && sePayInvoice && activeState && !mayPrepare && <InvoiceTotals {...invoiceTotals} />}
    </section>
  );
}
