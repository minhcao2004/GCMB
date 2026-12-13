import { matchesSearch } from '../../../shared/utils/searchText';
import { PaginatedTable, PaginatedList } from '../../../shared/components/Pagination';
/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: UC-127/BR-125 đã thống nhất lại: lễ tân gửi yêu cầu, kế toán cập nhật tiến độ xử lý bên ngoài.
 */
import CheckoutReceipt from '../components/CheckoutReceipt';
import MeInvoicePanel from '../components/MeInvoicePanel';
import TaxCodeLookupField, { businessTaxCode } from '../components/TaxCodeLookupField';
import { ToastStack } from '../../../shared/components/Feedback';
import { useEffect, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { authApi, apiErrors } from '../../auth/services/authApi';
import { AppShell } from './BookingManagementPage';
import {
  taxInvoiceApi,
  invoiceStatuses,
  accountantInvoiceStatuses,
  deliveryResults,
  deliveryStatus,
  deliveryLabel,
} from '../services/taxInvoiceApi';
import '../../workforce/styles/staff.css';
import '../styles/tax-invoice.css';
const errorText = (error) => Object.values(apiErrors(error)).join(' ');
const providerActions = {
  REQUEST_MEINVOICE_ISSUE: 'Gửi yêu cầu nhà cung cấp',
  RESULT_MEINVOICE_ISSUE: 'Nhận kết quả nhà cung cấp',
  SYNC_MEINVOICE_STATUS: 'Tra cứu trạng thái nhà cung cấp',
  UPDATE_TAX_INVOICE_BUYER: 'Cập nhật thông tin người mua',
  SIMULATE_MEINVOICE_EMAIL: 'Mô phỏng gửi email hóa đơn',
  REQUEST_MEINVOICE_EMAIL: 'Gửi yêu cầu email hóa đơn',
  RESULT_MEINVOICE_EMAIL: 'Nhận kết quả gửi email',
  SYNC_MEINVOICE_EMAIL: 'Tra cứu trạng thái email',
  REQUEST_SAMPLE_EMAIL: 'Gửi email hóa đơn mẫu',
  RESULT_SAMPLE_EMAIL: 'Kết quả gửi email hóa đơn mẫu',
  REQUEST_SEPAY_RESEND: 'Yêu cầu gửi email hóa đơn',
  RESULT_SEPAY_RESEND: 'Kết quả gửi email hóa đơn',
};
const providerHistoryLabel = ({ action, data }) => {
  const entry = JSON.parse(data);
  let message = entry.message;
  if (entry.provider === 'SEPAY_EINVOICE' && entry.state === 'ISSUED') {
    message = 'Đã Phát Hành';
  } else if (action === 'RESULT_SEPAY_RESEND' && entry.status === 'SMTP_ACCEPTED') {
    message = 'Máy chủ thư GCMB đã tiếp nhận email hóa đơn.';
  }
  return message ? `${providerActions[action]} · ${message}` : providerActions[action];
};
const empty = {
  buyerName: '',
  taxCode: '',
  buyerAddress: '',
  contactEmail: '',
  note: '',
  deliveryResult: '',
  status: 'REQUESTED',
};
export default function TaxInvoicePage({ accounting = false }) {
  const navigate = useNavigate();
  const statuses = accounting ? accountantInvoiceStatuses : invoiceStatuses;
  const [params] = useSearchParams();
  const bookingId = params.get('booking');
  const [user, setUser] = useState(null);
  const [rows, setRows] = useState([]);
  const [detail, setDetail] = useState(null);
  const [form, setForm] = useState(empty);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [review, setReview] = useState(false);
  const [editingBuyer, setEditingBuyer] = useState(false);
  const [revision, setRevision] = useState(0);
  const [search, setSearch] = useState('');
  // Bản nháp chỉ giữ trong bộ nhớ của màn hình, theo từng booking; không lưu dữ liệu khách vào storage.
  const drafts = useRef(new Map());
  const [resume, setResume] = useState(null);
  useEffect(() => {
    let active = true;
    authApi
      .me()
      .then((identity) => {
        if (!active) return;
        if (identity.role !== (accounting ? 'ACCOUNTANT' : 'RECEPTIONIST'))
          navigate(identity.destination, { replace: true });
        else setUser(identity);
      })
      .catch((e) => {
        if (active) setError(errorText(e));
      });
    return () => {
      active = false;
    };
  }, [accounting, navigate]);
  useEffect(() => {
    if (!user) return;
    let active = true;
    setLoading(true);
    setError('');
    setDetail(null);
    setReview(false);
    setEditingBuyer(false);
    (bookingId ? taxInvoiceApi.detail(bookingId, accounting) : taxInvoiceApi.list(accounting))
      .then((data) => {
        if (!active) return;
        if (bookingId) {
          const draft = drafts.current.get(bookingId);
          const version = data.request?.version ?? null;
          const canRestore = draft && draft.version === version;
          setDetail(data);
          setForm(
            canRestore
              ? draft.form
              : {
                  ...empty,
                  buyerName: data.customer || '',
                  ...(data.request || {}),
                  ...(accounting && data.request?.version === 0 ? { note: '' } : {}),
                }
          );
          setResume({ id: bookingId, code: data.bookingCode });
          if (draft && !canRestore) {
            drafts.current.delete(bookingId);
            setNotice(
              'Yêu cầu đã được cập nhật. Đã tải thông tin mới nhất; vui lòng kiểm tra trước khi nhập lại.'
            );
          }
        } else setRows(data);
      })
      .catch((e) => {
        if (active) setError(errorText(e));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [user, bookingId, accounting, revision]);
  const open = (id) => {
    setNotice('');
    navigate(`${accounting ? '/ke-toan' : '/le-tan'}/hoa-don-thue${id ? `?booking=${id}` : ''}`);
  };
  const saveDraft = (next, lookupFill) => {
    setReview(false);
    drafts.current.set(bookingId, { form: next, lookupFill, version: detail?.request?.version ?? null });
    setForm(next);
  };
  const change = (key, value) => {
    const next = { ...form, [key]: value };
    let lookupFill = drafts.current.get(bookingId)?.lookupFill;
    if (key === 'taxCode' && lookupFill && businessTaxCode(value) !== businessTaxCode(form.taxCode)) {
      if (form.buyerName === lookupFill.buyerName) next.buyerName = detail?.customer || '';
      if (form.buyerAddress === lookupFill.buyerAddress) next.buyerAddress = '';
      lookupFill = undefined;
    }
    if (key === 'handling') {
      const result = value.startsWith('RESULT:') ? value.slice(7) : '';
      next.status = deliveryStatus(result) || form.status;
      next.deliveryResult = result;
      delete next.handling;
    }
    saveDraft(next, lookupFill);
  };
  const applyTaxLookup = ({ taxCode, buyerName, buyerAddress }) => {
    const latest = drafts.current.get(bookingId)?.form || form;
    if (businessTaxCode(latest.taxCode) !== taxCode) return;
    const next = { ...latest, taxCode };
    const lookupFill = {};
    for (const [key, value] of Object.entries({ buyerName, buyerAddress })) {
      if (latest[key] === form[key]) {
        next[key] = value;
        lookupFill[key] = value;
      }
    }
    saveDraft(next, lookupFill);
  };
  // Yêu cầu hóa đơn thuế gửi thông tin xuất hóa đơn. Khi kế toán cập nhật, hàm gửi tiến độ xử lý thay cho tạo yêu cầu.
  async function submit(e) {
    e.preventDefault();
    if (busy || user.readOnly) return;
    if (accounting ? !detail?.request : detail?.request || detail?.bill?.status !== 'SETTLED') return;
    if (!review) {
      setReview(true);
      return;
    } // MSG14: xem tiến độ/kết quả trước khi xác nhận.
    setBusy(true);
    setError('');
    try {
      let result;
      // Yêu cầu hóa đơn dùng ID booking. Kế toán gửi kèm version khi sửa người mua hoặc cập nhật tiến độ.
      if (editingBuyer) {
        const { buyerName, taxCode, buyerAddress, contactEmail } = form;
        result = await taxInvoiceApi.updateBuyer(bookingId, { buyerName, taxCode, buyerAddress, contactEmail, version: detail.request.version });
      } else if (detail.request) {
        result = await taxInvoiceApi.update(bookingId, {
            status: form.status,
            deliveryResult: form.deliveryResult,
            version: detail.request.version,
        });
      } else result = await taxInvoiceApi.create(bookingId, form);
      drafts.current.delete(bookingId);
      setDetail(result);
      setForm({ ...empty, ...result.request });
      setReview(false);
      setEditingBuyer(false);
      setNotice(
        editingBuyer ? 'Đã cập nhật thông tin người mua.' : detail.request
          ? 'Đã cập nhật yêu cầu hóa đơn thuế.'
          : 'Đã tạo yêu cầu hóa đơn thuế.'
      ); // MSG10/11
    } catch (e) {
      setError(errorText(e));
      setReview(false);
    } finally {
      setBusy(false);
    }
  }
  // Đánh dấu đã đọc yêu cầu hóa đơn thuế khi kế toán xử lý thông báo.
  async function markRead() {
    setBusy(true);
    setError('');
    try {
      await taxInvoiceApi.read(bookingId);
      setNotice('Đã đánh dấu thông báo là đã đọc.');
      window.dispatchEvent(new Event('tax-invoice-read'));
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  }
  if (!user) return <p role={error ? 'alert' : 'status'}>{error || 'Đang kiểm tra tài khoản…'}</p>;
  const handlingLabel = (request) => {
    if (request.deliveryResult) return deliveryLabel(request.deliveryResult);
    if (request.eInvoice?.state === 'SIMULATED') return 'Chờ phát hành hóa đơn';
    if (request.eInvoice?.provider === 'SEPAY_EINVOICE' && request.eInvoice?.state === 'ISSUED'
      && request.eInvoice.environment === 'sandbox') return 'Đã Phát Hành';
    return 'Chưa giao thành công';
  };
  const handlingValue = form.deliveryResult ? `RESULT:${form.deliveryResult}` : '';
  const buyerEditable = accounting && !user.readOnly && ['REQUESTED', 'PREPARING'].includes(detail?.request?.status)
    && (['', 'REJECTED'].includes(detail?.request?.eInvoice?.state || '')
      || (detail?.request?.eInvoice?.mode === 'MOCK' && detail?.request?.eInvoice?.state === 'SIMULATED'));
  const showBuyerFields = !detail?.request || editingBuyer;
  const visibleRows = rows.filter((row) =>
    matchesSearch(`${row.bookingCode} ${row.customer} ${row.branchName}`, search)
  );
  const originalRequest = detail?.history?.find((historyItem) => historyItem.action === 'CREATE_TAX_INVOICE_REQUEST');
  const customerNote = originalRequest
    ? JSON.parse(originalRequest.data).note
    : detail?.request?.version === 0
      ? detail.request.note
      : '';
  const field = (key, label, max, required = false, multiline = false, placeholder = '') => (
    <label className="staff-field full">
      <span>
        {label}
        {required ? ' *' : ''}
      </span>
      {multiline ? (
        <textarea
          value={form[key]}
          maxLength={max}
          required={required}
          placeholder={placeholder}
          onChange={(e) => change(key, e.target.value)}
        />
      ) : (
        <input
          value={form[key]}
          type={key === 'contactEmail' ? 'email' : 'text'}
          maxLength={max}
          required={required}
          pattern={key === 'taxCode' ? '(?:[0-9]{10}(?:-?[0-9]{3})?|[0-9]{12})' : undefined}
          title={key === 'taxCode' ? 'Mã số thuế 10 hoặc 13 chữ số, hoặc số định danh cá nhân 12 chữ số' : undefined}
          autoComplete={key === 'contactEmail' ? 'email' : undefined}
          onChange={(e) => change(key, e.target.value)}
        />
      )}
    </label>
  );
  return (
    <AppShell
      user={user}
      branchName={user.branchName}
      audience={accounting ? 'accountant' : 'receptionist'}
      activeTab="tax"
      breadcrumb="Yêu cầu hóa đơn thuế"
      hideSearch
      busy={busy}
      onLogout={async () => {
        await authApi.logout();
        navigate('/dang-nhap');
      }}
    >
      <section className="staff-page tax-invoice-page">
        <header className="staff-heading">
          <div>
            <h1>Yêu cầu hóa đơn thuế</h1>
          </div>
          <button
            onClick={() => (bookingId ? open(null) : setRevision((previousRevision) => previousRevision + 1))}
            disabled={busy}
          >
            {bookingId ? 'Danh sách yêu cầu' : 'Tải lại'}
          </button>
        </header>
        {!bookingId && resume && (
          <div className="tax-invoice-resume">
            <button type="button" onClick={() => open(resume.id)}>
              ← Quay lại {resume.code}
            </button>
            <span>
              {drafts.current.has(resume.id)
                ? 'Nội dung đang nhập được giữ khi chuyển sang danh sách.'
                : 'Mở lại yêu cầu vừa xem.'}
            </span>
          </div>
        )}
        {error && (
          <div role="alert" className="staff-banner error">
            {error}
            <button onClick={() => setRevision((previousRevision) => previousRevision + 1)} disabled={busy}>
              Tải lại dữ liệu
            </button>
          </div>
        )}
      <ToastStack notice={notice} onCloseNotice={() => setNotice('')} />
        {loading ? (
          <p role="status">Đang tải…</p>
        ) : !bookingId ? (
          <section className="staff-card">
            <input
              aria-label="Tìm yêu cầu"
              placeholder="Mã đặt phòng / khách hàng / cơ sở"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
            <div className="staff-table-wrap">
              <PaginatedTable pageSize={5}>
                <thead>
                  <tr>
                    <th>Đặt phòng / khách hàng</th>
                    <th>Cơ sở</th>
                    <th>Tiến độ</th>
                    <th>Thao tác</th>
                  </tr>
                </thead>
                <tbody>
                  {visibleRows.map((visibleRow) => (
                    <tr key={visibleRow.bookingId}>
                      <td>
                        {visibleRow.bookingCode}
                        <small>{visibleRow.customer}</small>
                      </td>
                      <td>{visibleRow.branchName}</td>
                      <td>{handlingLabel(visibleRow)}</td>
                      <td>
                        <button onClick={() => open(visibleRow.bookingId)}>Chi tiết</button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </PaginatedTable>
            </div>
            {!visibleRows.length && (
              <p>Không tìm thấy kết quả phù hợp. Hãy thử thay đổi từ khóa hoặc bộ lọc.</p>
            )}
          </section>
        ) : (
          detail && (
            <section className="tax-detail">
              <header className="tax-detail-header">
                <div>
                  <p className="tax-detail-caption">Chi tiết yêu cầu</p>
                  <h2>{detail.bookingCode}</h2>
                  <p>{detail.customer}{detail.branchName && ` · ${detail.branchName}`}</p>
                </div>
                {detail.request && <span className="tax-status-pill">{handlingLabel(detail.request)}</span>}
              </header>
              <div className={`tax-detail-layout${!detail.request || editingBuyer ? ' is-single-column' : ''}`}>
                <div className="tax-detail-information">
                  {detail.request && (
                    <section className="staff-card tax-buyer-card" aria-labelledby="tax-buyer-heading">
                      <div className="tax-card-heading">
                        <h3 id="tax-buyer-heading">Thông tin người mua</h3>
                        {buyerEditable && !editingBuyer && <button type="button" disabled={busy} onClick={() => {
                          setForm({ ...empty, ...detail.request }); setReview(false); setEditingBuyer(true);
                        }}>Sửa thông tin</button>}
                      </div>
                      <dl className="tax-buyer-fields">
                        <div>
                          <dt>Người đặt dịch vụ</dt>
                          <dd>{detail.customer || '—'}</dd>
                        </div>
                        <div>
                          <dt>Người mua / đơn vị</dt>
                          <dd>{detail.request.buyerName}</dd>
                        </div>
                        <div>
                          <dt>Mã số thuế / CCCD</dt>
                          <dd>{detail.request.taxCode || '—'}</dd>
                        </div>
                        <div>
                          <dt>Địa chỉ</dt>
                          <dd>{detail.request.buyerAddress || '—'}</dd>
                        </div>
                        <div className="tax-field-wide">
                          <dt>Email nhận hóa đơn</dt>
                          <dd>{detail.request.contactEmail ? <a href={`mailto:${detail.request.contactEmail}`}>{detail.request.contactEmail}</a> : '—'}</dd>
                        </div>
                        <div className="tax-field-wide">
                          <dt>Yêu cầu bổ sung của khách</dt>
                          <dd>{customerNote || 'Không có'}</dd>
                        </div>
                      </dl>
                    </section>
                  )}
                  <details className="staff-card tax-payment-card">
                    <summary>
                      Hóa đơn thanh toán{detail.bill ? ` · ${detail.bill.number}` : ''}
                    </summary>
                    {detail.bill ? (
                      <>
                        <CheckoutReceipt data={detail.bill} />
                        {!accounting && (
                          <button type="button" onClick={() => navigate(`/le-tan/bills/${detail.bill.id}`)}>
                            Mở hóa đơn thanh toán
                          </button>
                        )}
                      </>
                    ) : (
                      <p>{detail.bill === null
                        ? 'Đặt phòng chưa có hóa đơn thanh toán.'
                        : 'Máy chủ chưa trả thông tin hóa đơn. Vui lòng tải lại sau khi cập nhật backend.'}</p>
                    )}
                  </details>
                  {!accounting && detail.request && (
                    <div className="staff-banner" role="status">
                      Yêu cầu đã gửi kế toán. Kế toán cập nhật tiến độ và kết quả giao hóa đơn; lễ tân
                      xem thông tin tại đây để trả lời khách.{' '}
                      <button
                        type="button"
                        className="staff-link"
                        onClick={() => navigate(detail.bill?.status === 'SETTLED'
                          ? `/le-tan/bills/${detail.bill.id}`
                          : `/le-tan/bookings/${bookingId}/checkout`)}
                      >
                        Quay lại thanh toán
                      </button>
                    </div>
                  )}
                  {accounting && !detail.request && <p>Đặt phòng chưa có yêu cầu hóa đơn từ lễ tân.</p>}
                  {!accounting && !detail.request && detail.bill?.status !== 'SETTLED' && (
                    <p>Có thể gửi yêu cầu hóa đơn thuế sau khi thanh toán hoàn tất.</p>
                  )}
                  {(editingBuyer || (accounting && detail.request && (!detail.request.eInvoice?.state
                    || (detail.request.eInvoice.state === 'ISSUED' && detail.request.eInvoice.environment === 'production')))
                    || (!accounting && !detail.request && detail.bill?.status === 'SETTLED')) && (
                    <form className="staff-card tax-processing-card" onSubmit={submit}>
                      <h3>{showBuyerFields ? 'Thông tin yêu cầu' : 'Cập nhật kết quả giao khách'}</h3>
                      <fieldset
                        disabled={busy || user.readOnly}
                        className="staff-form-grid"
                        style={{ border: 0, padding: 0 }}
                      >
                        {showBuyerFields ? (
                          <>
                            {detail.customer && <p className="staff-help full">Người đặt dịch vụ: {detail.customer}</p>}
                            {!accounting && <TaxCodeLookupField key={bookingId} bookingId={bookingId} value={form.taxCode}
                              disabled={busy || user.readOnly} onChange={(value) => change('taxCode', value)} onFound={applyTaxLookup} />}
                            {field('buyerName', 'Người mua / đơn vị', 200, true)}
                            {accounting && field('taxCode', 'Mã số thuế hoặc số định danh cá nhân', 14, true)}
                            {field('buyerAddress', 'Địa chỉ người mua', 2000, true)}
                            {field('contactEmail', 'Email nhận hóa đơn', 254, true)}
                          </>
                        ) : (
                          <label className="staff-field full">
                            <span>Trạng thái xử lý</span>
                            <select
                              required
                              value={handlingValue}
                              onChange={(e) => change('handling', e.target.value)}
                            >
                              <option value="" disabled>
                                Chọn trạng thái xử lý
                              </option>
                              <optgroup label="Đã giao thành công">
                                {['EMAIL', 'DIRECT', 'MESSAGE'].map((value) => (
                                  <option key={value} value={`RESULT:${value}`}>
                                    {deliveryResults[value]}
                                  </option>
                                ))}
                              </optgroup>
                              <optgroup label="Chưa giao thành công">
                                {['INVALID_CONTACT', 'UNREACHABLE', 'SEND_FAILED'].map((value) => (
                                  <option key={value} value={`RESULT:${value}`}>
                                    {deliveryResults[value]}
                                  </option>
                                ))}
                              </optgroup>
                              {form.deliveryResult &&
                                ![
                                  'EMAIL',
                                  'DIRECT',
                                  'MESSAGE',
                                  'INVALID_CONTACT',
                                  'UNREACHABLE',
                                  'SEND_FAILED',
                                ].includes(form.deliveryResult) && (
                                  <option value={handlingValue}>
                                    Đã lưu trước đây: {deliveryLabel(form.deliveryResult)}
                                  </option>
                                )}
                            </select>
                          </label>
                        )}
                        {!detail.request &&
                          field(
                            'note',
                            'Yêu cầu bổ sung của khách (không bắt buộc)',
                            2000,
                            false,
                            true,
                            'Ví dụ: Khách muốn nhận hóa đơn qua email vào ngày mai.'
                          )}
                        {review && (
                          <div className="staff-banner full" role="status">
                            <strong>
                              Xác nhận {detail.request ? 'cập nhật' : 'tạo'} yêu cầu hóa đơn cho{' '}
                              {detail.bookingCode}?
                            </strong>
                            <p>
                              {showBuyerFields ? `${form.buyerName} · ${form.taxCode} · ${form.contactEmail}` : handlingLabel(form)}
                            </p>
                            <p>
                              {editingBuyer ? 'Lưu thông tin người mua trước khi kế toán phát hành.' : detail.request
                                ? 'Lưu tiến độ và kết quả xử lý bên ngoài. Tiền đặt phòng và khoản thanh toán vẫn giữ nguyên.'
                                : 'Ghi nhận yêu cầu và gửi thông báo trong hệ thống cho kế toán.'}
                            </p>
                          </div>
                        )}
                        <div className="staff-actions full">
                          {review && (
                            <button type="button" onClick={() => setReview(false)}>
                              Quay lại
                            </button>
                          )}
                          <button className="staff-primary" type="submit">
                            {busy
                              ? 'Đang lưu…'
                              : review
                                ? accounting
                                  ? 'Xác nhận cập nhật'
                                  : 'Xác nhận gửi kế toán'
                                : 'Kiểm tra thông tin'}
                          </button>
                          {editingBuyer && <button type="button" onClick={() => {
                            setForm({ ...empty, ...detail.request }); setEditingBuyer(false); setReview(false);
                          }}>Hủy sửa</button>}
                          {!accounting && (
                            <button
                              type="button"
                              onClick={() => navigate(`/le-tan/bookings/${bookingId}/checkout`)}
                            >
                              Về checkout
                            </button>
                          )}
                        </div>
                      </fieldset>
                    </form>
                  )}
                  {!!detail.history?.length && (
                    <section className="staff-card tax-history-card" aria-labelledby="tax-history-heading">
                      <h3 id="tax-history-heading">Lịch sử xử lý</h3>
                      {<PaginatedList pageSize={5}>{detail.history.map((historyItem, i) => (
                        <div className="tax-history-item" key={i}>
                          <time dateTime={historyItem.createdAt}>{new Date(historyItem.createdAt).toLocaleString('vi-VN')}</time>
                          <p>
                          {providerActions[historyItem.action] ? providerHistoryLabel(historyItem)
                            : <>{historyItem.action === 'CREATE_TAX_INVOICE_REQUEST'
                            ? 'Ghi nhận yêu cầu'
                            : 'Cập nhật tiến độ'}{' '}
                          · {statuses[JSON.parse(historyItem.data).status]} ·{' '}
                          {JSON.parse(historyItem.data).deliveryResult
                            ? deliveryLabel(JSON.parse(historyItem.data).deliveryResult)
                            : historyItem.action === 'CREATE_TAX_INVOICE_REQUEST'
                              ? JSON.parse(historyItem.data).note
                              : ''}</>}
                          </p>
                        </div>
                      ))}</PaginatedList>}
                    </section>
                  )}
                  {accounting && detail.request && (
                    <div className="staff-actions tax-invoice-read-actions">
                      <button type="button" disabled={busy} onClick={markRead}>
                        Đánh dấu đã đọc
                      </button>
                    </div>
                  )}
                </div>
                {detail.request && !editingBuyer && <aside className="tax-detail-issuance" aria-label="Phát hành và gửi hóa đơn">
                <MeInvoicePanel key={detail.bookingId} detail={detail} accounting={accounting}
                  readOnly={user.readOnly} onUpdated={(result) => { setDetail(result); setForm({ ...empty, ...result.request }); setReview(false); }} />
              </aside>}
              </div>
            </section>
          )
        )}
      </section>
    </AppShell>
  );
}
