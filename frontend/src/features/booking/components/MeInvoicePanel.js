import { useEffect, useState } from 'react';
import { apiAssetUrl } from '../../../api/client';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import { apiErrors } from '../../auth/services/authApi';

const money = (value) => `${new Intl.NumberFormat('vi-VN').format(Number(value || 0))} đ`;
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date());
const labels = {
  SENDING: 'Đang gửi yêu cầu', UNKNOWN: 'Chưa xác định kết quả',
  REJECTED: 'Yêu cầu chưa thành công', PUBLISHED: 'Đã có số hóa đơn, chờ kết quả cấp mã',
  ISSUED: 'Đã xác nhận cấp mã', CANCELLED: 'Đã hủy',
};
const textError = (error) => Object.values(apiErrors(error)).join(' ');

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
  const request = detail.request;
  const state = request?.eInvoice || {};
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

  const matBaoInvoice = state.provider === 'MATBAO_SANDBOX';
  const legacySimulation = state.mode === 'MOCK' && state.state === 'SIMULATED';
  const activeState = legacySimulation ? '' : state.state;
  const inFlight = ['SENDING', 'UNKNOWN', 'PUBLISHED'].includes(activeState);
  const legacyIssued = !state.state && ['ISSUED', 'DELIVERED'].includes(request?.status);
  const buyerComplete = [request?.buyerName, request?.taxCode, request?.buyerAddress, request?.contactEmail]
    .every((value) => typeof value === 'string' && value.trim());
  const providerReady = config?.ready && config.provider === 'MATBAO_SANDBOX' && config.mode === 'REAL';
  const mayPrepare = accounting && providerReady && vatSnapshot && buyerComplete && !inFlight && !legacyIssued
    && !['ISSUED', 'CANCELLED'].includes(activeState);
  const invoiceTotals = (vatSnapshot?.lines || []).reduce((totals, line) => line.invoiceEligible ? {
    base: totals.base + Number(line.base), vat: totals.vat + Number(line.vat),
  } : totals, { base: 0, vat: 0 });
  const invalidate = () => { setPreview(null); setConfirmed(false); };
  const command = () => ({ version: request.version, series, invoiceDate: date });

  async function run(operation) {
    setBusy(true); setError('');
    try { await operation(); } catch (failure) { setError(textError(failure)); }
    finally { setBusy(false); }
  }

  if (!request) return null;
  return (
    <section className="staff-card meinvoice-panel" aria-label="Mắt Bão Sandbox">
      <h3>Mắt Bão Sandbox</h3>
      <p className="staff-banner warning">Môi trường thử nghiệm. Hóa đơn Sandbox dùng để kiểm thử.</p>
      {accounting && !config && !error && <p role="status">Đang kiểm tra kết nối Mắt Bão…</p>}
      {config && !providerReady && <p role="alert" className="staff-banner">
        {config.reason || 'Cần bật kết nối Mắt Bão Sandbox trên backend.'}
      </p>}
      {legacySimulation && <p className="staff-banner">Yêu cầu đang chờ phát hành qua Mắt Bão.</p>}
      {legacyIssued && <p>Yêu cầu đã được ghi nhận phát hành bên ngoài.</p>}
      {!vatSnapshot && <p className="staff-banner warning">Bill lịch sử chưa lưu chi tiết VAT. Kế toán cần đối chiếu số tiền đã thu.</p>}
      {Number(vatSnapshot?.nonInvoiceAmount) > 0 && <p className="staff-banner">
        Khoản bồi thường {money(vatSnapshot.nonInvoiceAmount)} được lập chứng từ thu riêng.
      </p>}
      {error && <p role="alert" className="staff-banner error">{error}</p>}
      {matBaoInvoice && activeState && <div aria-live="polite">
        <p><strong>{state.providerStatus || labels[activeState] || activeState}</strong></p>
        {state.invoiceNumber && <p>Số hóa đơn {state.invoiceNumber} · Ký hiệu {state.series}</p>}
        {state.taxCode && <p>Mã cơ quan thuế {state.taxCode}</p>}
        {state.message && <p>{state.message}</p>}
        <dl className="staff-summary">
          <dt>Tiền hàng chưa VAT</dt><dd>{money(invoiceTotals.base)}</dd>
          <dt>Tiền VAT</dt><dd>{money(invoiceTotals.vat)}</dd>
          <dt>Tổng hóa đơn</dt><dd>{money(invoiceTotals.base + invoiceTotals.vat)}</dd>
        </dl>
      </div>}
      {accounting && matBaoInvoice && inFlight && <button type="button" disabled={busy || readOnly}
        onClick={() => run(async () => onUpdated(await taxInvoiceApi.meInvoiceSync(id)))}>
        {busy ? 'Đang tra cứu…' : 'Tra cứu trạng thái Mắt Bão'}
      </button>}
      {matBaoInvoice && ['PUBLISHED', 'ISSUED'].includes(activeState) && state.transactionId && <div className="staff-actions">
        <button type="button" disabled={busy} onClick={() => run(async () => {
          const result = await taxInvoiceApi.meInvoiceView(id, accounting);
          setPdf(apiAssetUrl(result.url));
        })}>Lấy PDF từ Mắt Bão</button>
        {pdf && <a href={pdf} target="_blank" rel="noopener noreferrer">Mở PDF hóa đơn thử</a>}
      </div>}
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
        <div className="meinvoice-preview" aria-label={"Xem trước hóa đơn Mắt Bão"}>
          <p className="staff-banner" role="status">{preview.notice}</p>
          <dl className="staff-summary">
            <dt>Người đặt dịch vụ</dt><dd>{preview.payload.BuyerFullName}</dd>
            <dt>Người mua / đơn vị</dt><dd>{preview.payload.BuyerLegalName}</dd>
            <dt>Mã số thuế</dt><dd>{preview.payload.BuyerTaxCode || '—'}</dd>
            <dt>Địa chỉ</dt><dd>{preview.payload.BuyerAddress}</dd>
            <dt>Email nhận hóa đơn</dt>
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
            Tôi đã kiểm tra hóa đơn và xác nhận gửi yêu cầu phát hành cùng email người nhận đến Mắt Bão.
          </label>
          <button type="button" className="staff-primary" disabled={!confirmed || busy || readOnly}
            onClick={() => run(async () => {
              const result = await taxInvoiceApi.meInvoiceIssue(id, { ...command(), confirmed: true, previewHash: preview.previewHash });
              onUpdated(result); invalidate();
            })}>{busy ? 'Đang xử lý…' : 'Phát hành qua Mắt Bão Sandbox'}</button>
        </div>
      )}
    </section>
  );
}
