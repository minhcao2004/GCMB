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
  // UUID sau ?booking= xác định hồ sơ cần mở từ checkout.
  const bookingId = params.get('booking');
  const [user, setUser] = useState(null);
  const [rows, setRows] = useState([]);
  const [detail, setDetail] = useState(null);
  // Các ô nhập đọc và cập nhật cùng một đối tượng form.
  const [form, setForm] = useState(empty);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  // review chuyển từ bước nhập sang bước xác nhận khi lễ tân bấm nút lần đầu.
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
    // Có UUID thì lấy chi tiết booking để mở form, còn ở trang danh sách thì tải các yêu cầu.
    (bookingId ? taxInvoiceApi.detail(bookingId, accounting) : taxInvoiceApi.list(accounting))
      .then((data) => {
        if (!active) return;
        if (bookingId) {
          // Tìm nội dung lễ tân đã nhập cho chính booking này.
          const draft = drafts.current.get(bookingId);
          const version = data.request?.version ?? null;
          // Chỉ khôi phục bản nháp khi phiên bản yêu cầu vẫn khớp với dữ liệu vừa tải.
          const canRestore = draft && draft.version === version;
          // Giữ booking, bill, yêu cầu hiện tại và lịch sử để dựng màn hình.
          setDetail(data);
          setForm(
            canRestore
              ? draft.form
              : {
                  ...empty,
                  // Gợi ý tên người đặt dịch vụ cho ô người mua khi tạo yêu cầu mới.
                  buyerName: data.customer || '',
                  // Ưu tiên thông tin người mua đã lưu nếu đã có yêu cầu.
                  ...(data.request || {}),
                  ...(accounting && data.request?.version === 0 ? { note: '' } : {}),
                }
          );
          setResume({ id: bookingId, code: data.bookingCode });
          if (accounting && data.request) {
            taxInvoiceApi.read(bookingId)
              .then(() => window.dispatchEvent(new Event('tax-invoice-read')))
              .catch((e) => {
                if (active) setError(errorText(e));
              });
          }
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
    // Sau mỗi lần sửa, lễ tân cần xem lại dữ liệu trước khi xác nhận.
    setReview(false);
    // Giữ bản nháp, các giá trị VietQR đã điền và phiên bản theo booking trong bộ nhớ của trang.
    drafts.current.set(bookingId, { form: next, lookupFill, version: detail?.request?.version ?? null });
    // Cập nhật state để các ô nhập hiển thị giá trị mới.
    setForm(next);
  };
  const change = (key, value) => {
    // Sao chép form và chỉ thay trường đang sửa, ví dụ contactEmail.
    const next = { ...form, [key]: value };
    // Lấy dấu vết của các trường đã tự điền trong lượt tra cứu gần nhất.
    let lookupFill = drafts.current.get(bookingId)?.lookupFill;
    // Khi đổi sang MST khác, kiểm tra tên và địa chỉ còn thuộc kết quả cũ hay không.
    if (key === 'taxCode' && lookupFill && businessTaxCode(value) !== businessTaxCode(form.taxCode)) {
      // Nếu tên cũ vẫn nguyên, khôi phục tên người đặt dịch vụ gợi ý ban đầu.
      if (form.buyerName === lookupFill.buyerName) next.buyerName = detail?.customer || '';
      // Nếu địa chỉ vẫn là giá trị tự điền cũ, xóa để lễ tân nhập cho mã mới.
      if (form.buyerAddress === lookupFill.buyerAddress) next.buyerAddress = '';
      // Bỏ liên kết giữa bản nháp và kết quả tra cứu cũ.
      lookupFill = undefined;
    }
    if (key === 'handling') {
      const result = value.startsWith('RESULT:') ? value.slice(7) : '';
      next.status = deliveryStatus(result) || form.status;
      next.deliveryResult = result;
      delete next.handling;
    }
    // Lưu bản nháp sau khi xử lý thay đổi của trường.
    saveDraft(next, lookupFill);
  };
  // Callback onFound nhận kết quả gồm MST, tên và địa chỉ từ ô tra cứu.
  const applyTaxLookup = ({ taxCode, buyerName, buyerAddress }) => {
    // Đọc form mới nhất, kể cả các thay đổi xảy ra trong khi chờ phản hồi.
    const latest = drafts.current.get(bookingId)?.form || form;
    // Bỏ qua phản hồi của mã mà lễ tân đã thay bằng một mã khác.
    if (businessTaxCode(latest.taxCode) !== taxCode) return;
    // Giữ các trường đang nhập và dùng MST đã chuẩn hóa.
    const next = { ...latest, taxCode };
    // Ghi lại những trường thực sự được điền từ lượt tra cứu này.
    const lookupFill = {};
    // Chỉ xét tên và địa chỉ. Email và ghi chú do lễ tân nhập.
    for (const [key, value] of Object.entries({ buyerName, buyerAddress })) {
      // So với giá trị lúc bắt đầu tra cứu để giữ phần người dùng vừa sửa.
      if (latest[key] === form[key]) {
        // Điền giá trị VietQR vào trường vẫn còn nguyên.
        next[key] = value;
        // Ghi nhớ giá trị vừa điền để xử lý nếu lễ tân đổi MST.
        lookupFill[key] = value;
      }
    }
    // Hiển thị kết quả trong form và lưu bản nháp theo booking.
    saveDraft(next, lookupFill);
  };
  // Yêu cầu hóa đơn thuế gửi thông tin xuất hóa đơn. Khi kế toán cập nhật, hàm gửi tiến độ xử lý thay cho tạo yêu cầu.
  async function submit(e) {
    // Giữ người dùng ở trang hiện tại khi form phát sinh sự kiện submit.
    e.preventDefault();
    // Dừng khi đang lưu hoặc tài khoản chỉ có quyền xem.
    if (busy || user.readOnly) return;
    // Lễ tân chỉ tạo mới trên bill SETTLED. Kế toán cần có yêu cầu sẵn để cập nhật.
    if (accounting ? !detail?.request : detail?.request || detail?.bill?.status !== 'SETTLED') return;
    // Lần bấm Kiểm tra thông tin đi vào nhánh này sau khi trình duyệt kiểm tra các ô.
    if (!review) {
      // Hiện nội dung xem lại và đổi nhãn nút thành Xác nhận gửi kế toán cho lễ tân.
      setReview(true);
      // Dừng tại đây để lễ tân đọc và xác nhận trước khi lưu.
      return;
    } // MSG14: xem tiến độ/kết quả trước khi xác nh
    // Lần xác nhận khóa các ô và chuyển nhãn nút sang Đang lưu.
    setBusy(true);
    // Xóa lỗi của lần gửi trước.
    setError('');
    try {
      // Nhận dữ liệu chi tiết mà backend trả về sau thao tác đang thực hiện.
      let result;
      // Yêu cầu hóa đơn dùng ID booking. Kế toán gửi kèm version khi sửa người mua hoặc cập nhật tiến độ.
      // Kế toán sửa người mua đi vào nhánh riêng này.
      if (editingBuyer) {
        const { buyerName, taxCode, buyerAddress, contactEmail } = form;
        result = await taxInvoiceApi.updateBuyer(bookingId, { buyerName, taxCode, buyerAddress, contactEmail, version: detail.request.version });
      } else if (detail.request) { // Kế toán cập nhật kết quả của yêu cầu đã có đi vào nhánh này.
        result = await taxInvoiceApi.update(bookingId, {
            status: form.status,
            deliveryResult: form.deliveryResult,
            version: detail.request.version,
        });
      } else result = await taxInvoiceApi.create(bookingId, form); // Nhánh tạo mới của lễ tân gửi POST với UUID booking và toàn bộ form.
      // Sau khi API thành công, bỏ bản nháp của booking vừa lưu.
      drafts.current.delete(bookingId);
      // Dùng chi tiết mới từ backend để trang chuyển sang hiển thị yêu cầu đã gửi.
      setDetail(result);
      // Đồng bộ các ô với dữ liệu người mua mà backend đã kiểm tra và lưu.
      setForm({ ...empty, ...result.request });
      // Đóng phần xác nhận.
      setReview(false);
      // Đưa trạng thái chỉnh sửa người mua về mặc định.
      setEditingBuyer(false);
      // Chọn thông báo theo thao tác vừa thực hiện.
      setNotice(
        editingBuyer ? 'Đã cập nhật thông tin người mua.' : detail.request
          ? 'Đã cập nhật yêu cầu hóa đơn thuế.'
          : 'Đã tạo yêu cầu hóa đơn thuế.'
      ); // MSG10/11
    } catch (e) {
      // Hiện lỗi backend hoặc lỗi kết nối và giữ các giá trị đang nhập.
      setError(errorText(e));
      // Quay về bước kiểm tra để người dùng có thể sửa trước khi thử lại.
      setReview(false);
    } finally {
      // Kết thúc trạng thái đang lưu cho cả nhánh thành công và nhánh lỗi.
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
  const canRecordDelivery = accounting && detail?.request?.eInvoice?.provider === 'SEPAY_EINVOICE'
    && detail.request.eInvoice.state === 'ISSUED' && detail.request.eInvoice.environment === 'production';
  const visibleRows = rows.filter((row) =>
    matchesSearch(`${row.bookingCode} ${row.customer} ${row.branchName}`, search)
  );
  const originalRequest = detail?.history?.find((historyItem) => historyItem.action === 'CREATE_TAX_INVOICE_REQUEST');
  const customerNote = originalRequest
    ? JSON.parse(originalRequest.data).note
    : detail?.request?.version === 0
      ? detail.request.note
      : '';
  // Dựng một trường từ khóa dữ liệu, nhãn, độ dài, tính bắt buộc và kiểu một hoặc nhiều dòng.
  const field = (key, label, max, required = false, multiline = false, placeholder = '') => (
    <label className="staff-field full">
      <span>
        {label}
        {required ? ' *' : ''}
      </span>
      {multiline ? (
        <textarea
          // Vùng nhập nhiều dòng đọc ghi chú từ form.note.
          value={form[key]}
          // Áp dụng giới hạn độ dài của trường nhiều dòng.
          maxLength={max}
          // Bật kiểm tra bắt buộc nếu chỗ gọi field yêu cầu.
          required={required}
          // Hiện gợi ý khi vùng ghi chú đang trống.
          placeholder={placeholder}
          // Gửi giá trị vùng nhiều dòng về state của form.
          onChange={(e) => change(key, e.target.value)}
        />
      ) : (
        <input
          // Ô một dòng hiển thị giá trị ứng với khóa được truyền vào.
          value={form[key]}
          // Trình duyệt kiểm tra cú pháp email cho contactEmail.
          type={key === 'contactEmail' ? 'email' : 'text'}
          // Chặn nhập quá số ký tự quy định cho trường.
          maxLength={max}
          // Trình duyệt kiểm tra trường bắt buộc trước khi phát sự kiện submit.
          required={required}
          pattern={key === 'taxCode' ? '(?:[0-9]{10}(?:-?[0-9]{3})?|[0-9]{12})' : undefined}
          title={key === 'taxCode' ? 'Mã số thuế 10 hoặc 13 chữ số, hoặc số định danh cá nhân 12 chữ số' : undefined}
          autoComplete={key === 'contactEmail' ? 'email' : undefined}
          // Mỗi lần gõ đều cập nhật đúng trường trong bản nháp.
          onChange={(e) => change(key, e.target.value)}
        />
      )}
    </label>
  );
  // Dựng thẻ Thông tin yêu cầu trên màn hình chi tiết.
  const renderRequestForm = () => (
    // Cùng một form gọi submit khi kiểm tra và khi xác nhận gửi.
    <form className={showBuyerFields ? 'staff-card tax-processing-card' : 'tax-processing-card'} onSubmit={submit}>
      {showBuyerFields && <h3>Thông tin yêu cầu</h3>}
      <fieldset
        // Khóa toàn bộ trường và nút trong fieldset lúc lưu hoặc khi tài khoản chỉ được xem.
        disabled={busy || user.readOnly}
        className="staff-form-grid"
        style={{ border: 0, padding: 0 }}
      >
        {showBuyerFields ? (
          <>
            {/* Tên người đặt lấy từ booking, tách biệt với tên người mua có thể sửa. */}
            {detail.customer && <p className="staff-help full">Người đặt dịch vụ: {detail.customer}</p>}
            {/* Ô MST của lễ tân tự quản lý việc tra cứu, hủy lượt cũ và hiển thị kết quả. */}
            {!accounting && <TaxCodeLookupField key={bookingId} bookingId={bookingId} value={form.taxCode}
              disabled={busy || user.readOnly} onChange={(value) => change('taxCode', value)} onFound={applyTaxLookup} />}
            {/* Tên người mua bắt buộc, tối đa 200 ký tự. */}
            {field('buyerName', 'Người mua / đơn vị', 200, true)}
            {accounting && field('taxCode', 'Mã số thuế hoặc số định danh cá nhân', 14, true)}
            {/* Địa chỉ người mua bắt buộc, tối đa 2.000 ký tự. */}
            {field('buyerAddress', 'Địa chỉ người mua', 2000, true)}
            {/* Email nhận hóa đơn bắt buộc, tối đa 254 ký tự. */}
            {field('contactEmail', 'Email nhận hóa đơn', 254, true)}
          </>       ) : (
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
        {/* Yêu cầu mới có thêm ô note tùy chọn, tối đa 2.000 ký tự, hiển thị bằng textarea. */}
        {!detail.request &&
          field(
            'note',
            'Yêu cầu bổ sung của khách (không bắt buộc)',
            2000,
            false,
            true,
            'Ví dụ: Khách muốn nhận hóa đơn qua email vào ngày mai.'
          )}
        {/* Khi review bật, hiện mã booking cùng tên, mã số và email để lễ tân đối chiếu. */}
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
          {/* Quay lại tắt review và giữ dữ liệu đang nhập. */}
          {review && (
            <button type="button" onClick={() => setReview(false)}>
              Quay lại
            </button>
          )}
          {/* Một nút submit đổi nhãn theo bước và vai trò. Cả hai lần bấm đều gọi submit(e). */}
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
          {/* Nút Về checkout điều hướng về thanh toán của chính booking. */}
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
              {/* Phần đầu trang hiển thị mã BK và tên người đặt từ dữ liệu chi tiết. */}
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
                  {/* Mở mục Hóa đơn thanh toán để xem bill và các dòng đã chốt. */}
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
                        : 'Máy chủ chưa trả  tin hóa đơn. Vui lòng tải lại sau khi cập nhật backend.'}</p>
                    )}
                  </details>
                  {/* Sau khi tạo thành công, lễ tân thấy thông báo đã chuyển yêu cầu cho kế toán. */}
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
                  {/* Với lễ tân, form xuất hiện khi bill đã tất toán và booking chưa có yêu cầu. */}
                  {(editingBuyer || (!accounting && !detail.request && detail.bill?.status === 'SETTLED'))
                    && renderRequestForm()}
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
                </div>
                {detail.request && !editingBuyer && <aside className="tax-detail-issuance" aria-label="Phát hành và gửi hóa đơn">
                <MeInvoicePanel key={detail.bookingId} detail={detail} accounting={accounting}
                  deliveryForm={canRecordDelivery ? renderRequestForm() : null}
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
