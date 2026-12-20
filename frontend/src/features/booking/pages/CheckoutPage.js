import { PaginatedTable } from '../../../shared/components/Pagination';
/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: HuyDV
 * Created: 14/10/2026
 * Description: Kiểm tra phòng, chốt bill và thanh toán tiền mặt/SePay/kết hợp.
 * Updated: 15/10/2026 - Hiển thị cọc đã áp dụng và phần tiền còn phải thu.
 */
import CheckoutReceipt, { Info, Lines, Summary } from '../components/CheckoutReceipt';
import CheckoutPrintReceipt from '../components/CheckoutPrintReceipt';
import CheckoutSurchargeVatSelection, { SurchargeVatSelect } from '../components/CheckoutVatSelection';
import MoneyInput from '../../../shared/components/MoneyInput';
import { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { AppShell } from './BookingManagementPage';
import { apiErrors, authApi } from '../../auth/services/authApi';
import { checkoutApi as api } from '../services/checkoutApi';
import { formatVnd } from '../data/bookingData';
import '../styles/checkout.css';
const usedTime = (data) => {
  const minutes = Math.max(
    0,
    Math.floor((new Date(data.checkoutAt).getTime() - new Date(data.checkin).getTime()) / 60000)
  );
  return Number.isFinite(minutes)
    ? Math.floor(minutes / 60) + ' giờ ' + (minutes % 60) + ' phút'
    : '—';
};
const dateTime = (value) =>
  value
    ? new Date(value).toLocaleString('vi-VN', {
        timeZone: 'Asia/Ho_Chi_Minh',
      })
    : '—';
const errorText = (error) => {
  const errors = apiErrors(error);
  return errors.form || Object.values(errors)[0] || 'Không thể xử lý yêu cầu.';
};
const roundToNearestThousand = (amount) => {
  const value = window.BigInt(amount);
  const remainder = value % 1000n;
  return Number(value - remainder + (remainder >= 500n ? 1000n : 0n));
};
const discountInputError = 'Nhập mức giảm từ 0% đến 100%, tối đa hai chữ số thập phân.';
function discountBasisPoints(input) {
  const value = input.trim();
  if (!value) return 0;
  const match = /^(\d{1,3})(?:[.,](\d{0,2}))?$/.exec(value);
  if (!match) return null;
  const points = Number(match[1]) * 100 + Number((match[2] || '').padEnd(2, '0'));
  return points <= 10000 ? points : null;
}
// GCMB-FLOW: BOOKING-CHECKOUT [FE] — lần theo checkoutApi: preview -> issue -> plan -> complete.
// preview xem báo giá, issue lập bill, plan chọn cách thu; complete xác nhận đủ tiền và kết thúc booking.
// BookingId và billId thuộc hai đối tượng khác nhau; dùng đúng ID theo từng phương thức API.
export default function CheckoutPage() {
  // [Trả phòng] Đọc ID từ router. URL của booking tải báo giá hoặc bill sẵn có, còn URL của bill tải chi tiết.
  const { bookingId, billId } = useParams();
  const navigate = useNavigate();
  const [user, setUser] = useState(null);
  const [data, setData] = useState(null);
  const [rows, setRows] = useState([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [inspected, setInspected] = useState(false);
  const [overtimeConfirmed, setOvertimeConfirmed] = useState(false);
  const [unservedConfirmed, setUnservedConfirmed] = useState(false);
  const [inspectionNote, setInspectionNote] = useState('');
  const [fees, setFees] = useState([]);
  const [discountInput, setDiscountInput] = useState('');
  const [surchargeVatProfiles, setSurchargeVatProfiles] = useState({});
  const [vatQuote, setVatQuote] = useState(null);
  const [vatBusy, setVatBusy] = useState(false);
  const [vatError, setVatError] = useState('');
  const [method, setMethod] = useState('CASH');
  const [cashTendered, setCashTendered] = useState('');
  useEffect(() => {
    let active = true;
    setData(null);
    setError('');
    setInspected(false);
    setOvertimeConfirmed(false);
    setUnservedConfirmed(false);
    setFees([]);
    setDiscountInput('');
    setInspectionNote('');
    authApi
      .me()
      .then(async (identity) => {
        if (!active) return;
        if (identity.role !== 'RECEPTIONIST') {
          navigate(identity.destination || '/dang-nhap', {
            replace: true,
          });
          return;
        }
        setUser(identity);
        // [Trả phòng] Chọn yêu cầu theo ID có trong URL, rồi chờ JSON từ backend.
        const result = bookingId
          // [Trả phòng] Mở từ màn phòng thì gửi ID booking để kiểm tra có bill hay chưa.
          ? await api.preview(bookingId)
          : billId
            // [Trả phòng] Mở URL của bill thì gửi ID bill để đọc số phải thu và các khoản đã thanh toán.
            ? await api.bill(billId)
            : await api.list();
        if (!active) return;
        if (!bookingId && !billId) setRows(result);
        // [Trả phòng] Nếu kết quả là bill đã lưu, dùng ID bill trong phản hồi để mở trang thu tiền.
        else if (bookingId && result.id)
          navigate(`/le-tan/bills/${result.id}`, {
            replace: true,
          });
        // [Trả phòng] Đưa báo giá hoặc chi tiết bill vừa nhận vào state để React cập nhật form.
        else setData(result);
      })
      .catch((e) => {
        if (!active) return;
        if (e.response?.status === 401)
          navigate('/dang-nhap', {
            replace: true,
          });
        else setError(errorText(e));
      });
    return () => {
      active = false;
    };
  }, [bookingId, billId, navigate]);

  useEffect(() => {
    if (!bookingId || !data?.vatRequired) return undefined;
    setVatQuote(null); setVatError(''); setVatBusy(false);
    if (discountBasisPoints(discountInput) == null) return undefined;
    if (fees.some((fee) => !fee.reason.trim() || Number(fee.amount) <= 0 || !fee.taxProfile)) {
      setVatError('Hoàn tất số tiền, lý do và phân loại thuế cho phụ thu.'); return undefined;
    }
    if (data.lines.some((line) => line.category === 'SURCHARGE' && !line.vatProfile && !surchargeVatProfiles[line.taxKey])) {
      setVatError('Chọn phân loại thuế cho từng dòng phụ thu.'); return undefined;
    }
    let active = true; setVatBusy(true);
    const timer = setTimeout(() => api.vatQuote(bookingId, {
      quotedAt: data.checkoutAt, quoteToken: data.quoteToken,
      discountPercent: discountBasisPoints(discountInput) / 100,
      vatProfiles: surchargeVatProfiles,
      surcharges: fees.map((fee) => ({ reason: fee.reason, amount: Number(fee.amount), taxProfile: fee.taxProfile })),
    }).then((result) => { if (active) setVatQuote(result); })
      .catch((failure) => { if (active) setVatError(errorText(failure)); })
      .finally(() => { if (active) setVatBusy(false); }), 300);
    return () => { active = false; clearTimeout(timer); };
  }, [bookingId, data, discountInput, fees, surchargeVatProfiles]);

  // Chỉ đọc trạng thái server, không tự xác nhận thanh toán dựa trên giao diện.
  useEffect(() => {
    if (!billId || !data?.request?.id || data.status === 'SETTLED') return undefined;
    let active = true;
    const timer = window.setInterval(() => {
      api
        .bill(billId)
        .then((result) => {
          if (active) setData(result);
        })
        .catch((e) => {
          if (active) setError(errorText(e));
        });
    }, 4000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, [billId, data?.request?.id, data?.status]);
  // BOOKING-CHECKOUT [thao tác]: các nút truyền hàm API vào run; hàm quản lý trạng thái chờ và hiển thị lỗi/kết quả.
  async function run(action) {
    if (busy) return;
    setBusy(true);
    setError('');
    try {
      await action();
    } catch (e) {
      setError(errorText(e));
    } finally {
      setBusy(false);
    }
  }
  // [Trả phòng] Chạy khi form báo giá được gửi. Kiểm tra phụ phí rồi mới gọi API lập bill.
  function issue(event) {
    event.preventDefault();
    if (discountError) return;
    for (const fee of fees) {
      if (!fee.reason.trim()) {
        setError('Vui lòng bổ sung lý do phụ phí.');
        return;
      }
      if (fee.reason.length > 180) {
        setError('Lý do phụ phí chỉ được chứa tối đa 180 ký tự.');
        return;
      }
      if (Number(fee.amount) <= 0) {
        setError('Phụ phí phải lớn hơn 0 đ.');
        return;
      }
      if (!Number.isSafeInteger(Number(fee.amount))) {
        setError('Phụ phí phải là số tiền nguyên đồng, không có phần thập phân.');
        return;
      }
    }
    run(async () => {
      let result;
      try {
        // [Trả phòng] Gửi kết quả kiểm tra phòng, mốc tính tiền và mã báo giá để backend kiểm tra trước khi lập bill.
        result = await api.issue(bookingId, {
          inspected,
          inspectionNote,
          overtimeConfirmed,
          overtimeAmount: data.overtimeAmount,
          unservedConfirmed,
          // Gửi lại mốc thời gian và mã báo giá đã hiển thị để server kiểm tra lúc lập bill.
          quotedAt: data.checkoutAt,
          quoteToken: data.quoteToken,
          payableAmount: paymentDue,
          vatProfiles: surchargeVatProfiles,
          ...(discountPoints > 0 ? { discountPercent: discountPoints / 100 } : {}),
          surcharges: fees.map((fee) => ({
            reason: fee.reason,
            amount: Number(fee.amount),
            taxProfile: fee.taxProfile,
          })),
        });
      } catch (failure) {
        if (failure.response?.status === 409) {
          setOvertimeConfirmed(false);
          setUnservedConfirmed(false);
          try {
            setData(await api.preview(bookingId));
          } catch {
            /* Giữ lỗi lập bill để lễ tân biết cần xử lý. */
          }
        }
        throw failure;
      }
      // [Trả phòng] Dùng ID do API trả về để mở bill vừa lập.
      navigate(`/le-tan/bills/${result.id}`);
    });
  }
  // [Trả phòng] Chạy khi form thanh toán được gửi. Chuẩn bị các khoản thu trước khi gọi API.
  function pay(event) {
    event.preventDefault();
    if (method !== 'BANK_TRANSFER' && !Number.isInteger(Number(cashTendered))) {
      setError('Tiền khách đưa phải là số tiền nguyên đồng, không có phần thập phân.');
      return;
    }
    if (
      method !== 'BANK_TRANSFER' &&
      (!Number.isSafeInteger(Number(cashTendered)) ||
        Number(cashTendered) < 0 ||
        (method === 'CASH' && Number(cashTendered) < paymentDue))
    ) {
      setError(
        method === 'CASH' && Number.isSafeInteger(Number(cashTendered)) &&
        Number(cashTendered) >= 0 && Number(cashTendered) < paymentDue
          ? `Tiền khách đưa chưa đủ. Cần thu ít nhất ${formatVnd(paymentDue).replace(/đ$/, ' đ')}.`
          : 'Nhập số tiền mặt hợp lệ; nếu trả toàn bộ bằng tiền mặt thì tiền khách đưa phải đủ số cần thu.'
      );
      return;
    }
    run(async () => {
      const paymentMethod =
        method === 'MIXED'
          ? cashDue === 0
            ? 'BANK_TRANSFER'
            : bankDue === 0
              ? 'CASH'
              : 'MIXED'
          : method;
      // [Trả phòng] Gửi phương thức thu tiền và phần tiền mặt dự kiến theo ID bill.
      const result = await api.plan(billId, {
        method: paymentMethod,
        cashAmount: paymentMethod === 'MIXED' ? cashDue : null,
        cashTendered: paymentMethod === 'BANK_TRANSFER' ? null : Number(cashTendered),
      });
      setData(result);
      // [Trả phòng] Khi backend xác nhận đủ điều kiện, gọi API hoàn tất và vẽ lại theo bill đã tất toán.
      if (result.readyToComplete) setData(await api.complete(billId));
    });
  }
  async function logout() {
    await run(async () => {
      await authApi.logout();
      navigate('/dang-nhap', {
        replace: true,
      });
    });
  }
  function changePaymentMethod() {
    run(async () => {
      // Hủy yêu cầu trên server trước khi mở lại lựa chọn, không chỉ ẩn QR ở giao diện.
      setData(await api.changeMethod(billId));
      setMethod('CASH');
      setCashTendered('');
    });
  }
  const planned = Boolean(data?.request || Number(data?.plannedCash) > 0 || data?.payments?.length);
  const settled = data?.status === 'SETTLED';
  const extra = fees.reduce((sum, fee) => sum + Number(fee.amount || 0), 0);
  const grossAmount = Number(bookingId ? data?.amount || 0 : data?.grossAmount ?? data?.amount ?? 0) + (bookingId ? extra : 0);
  const discountPoints = discountBasisPoints(discountInput);
  const discountError = discountPoints == null ? discountInputError
    : discountPoints > 0 && !Number.isSafeInteger(grossAmount) ? 'Tổng tiền không hợp lệ để áp dụng giảm giá.' : '';
  const discountAmount = bookingId && discountPoints > 0 && !discountError
    ? Number((window.BigInt(grossAmount) * window.BigInt(discountPoints) + 5000n) / 10000n) : 0;
  const discountedAmount = grossAmount - discountAmount;
  const vatAmount = Number(bookingId ? vatQuote?.vatAmount || 0 : data?.vatAmount || 0);
  const amount = bookingId ? Number(vatQuote?.amount ?? (discountedAmount + vatAmount)) : Number(data?.amount || 0);
  const vatIncluded = data?.vatPolicy?.priceBasis === 'INCLUSIVE';
  const depositBalance = Number(data?.depositBalance ?? 0);
  const depositAmount = bookingId ? Math.min(Math.max(0, depositBalance), amount) : Number(data?.depositApplied ?? 0);
  const refundAmount = bookingId ? Math.max(0, depositBalance - depositAmount) : Number(data?.depositRefundAmount ?? 0);
  const rawPreviewDue = Math.max(0, amount - depositAmount);
  const paymentDue = Number(data?.remaining ?? vatQuote?.payableAmount ?? roundToNearestThousand(rawPreviewDue));
  const roundingAdjustment = bookingId
    ? paymentDue - rawPreviewDue
    : Number(data?.roundingAdjustment || 0);
  const cashDue =
    method === 'BANK_TRANSFER'
      ? 0
      : method === 'MIXED'
        ? Math.min(Number(cashTendered || 0), paymentDue)
        : paymentDue;
  const bankDue = method === 'CASH' ? 0 : Math.max(0, paymentDue - cashDue);
  //Hiện tiền thừa ngay khi nhập
  const change = Math.max(0, Number(cashTendered || 0) - cashDue);
  if (!user)
    return (
      <div className="checkout-page">
        <p role={error ? 'alert' : 'status'}>{error || 'Đang kiểm tra tài khoản…'}</p>
      </div>
    );
  return (
    <AppShell
      user={user}
      branchName={user.branchName}
      busy={busy}
      onLogout={logout}
      breadcrumb={bookingId ? 'Checkout' : 'Thanh toán'}
      activeTab="payments"
      hideSearch
    >
      <section className="checkout-page">
        <header className="co-heading">
          <div>
            <h1>{bookingId ? `Checkout · ${data?.room || ''}` : 'Thanh toán'}</h1>
            <p>
              {data
                ? `${data.number || data.bookingCode} · ${data.customer}`
                : 'Tra cứu bill của cơ sở'}
            </p>
          </div>
          <button onClick={() => navigate('/le-tan/phong')}>‹ Về phòng</button>
        </header>
        {error && (
          <div className="co-error" role="alert">
            {error}
          </div>
        )}
        {!bookingId && !billId ? (
          <div className="co-card co-list" role="region" aria-label="Danh sách bill của cơ sở" tabIndex={0}>
            <h2>Bill của cơ sở</h2>
            <PaginatedTable pageSize={10}>
              <thead>
                <tr>
                  <th>Hóa đơn</th>
                  <th>Khách</th>
                  <th>Tổng tiền</th>
                  <th>Trạng thái</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.id}>
                    <td>{row.number}</td>
                    <td>{row.customer}</td>
                    <td>{formatVnd(row.amount)}</td>
                    <td>{row.status === 'SETTLED' ? 'Đã thanh toán' : 'Chờ thanh toán'}</td>
                    <td>
                      <button onClick={() => navigate(`/le-tan/bills/${row.id}`)}>Chi tiết</button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </PaginatedTable>
            {!rows.length && <p>Chưa có bill.</p>}
          </div>
        ) : !data ? (
          <p>Đang tải dữ liệu…</p>
        ) : bookingId ? (
          <form onSubmit={issue} className="co-grid">
            <div>
              <section className="co-card">
                <h2>1 Tiền phòng</h2>
                <div className="co-time-grid">
                  <Info label="Check-in" value={dateTime(data.checkin)} />
                  <Info label="Giờ trả dự kiến" value={dateTime(data.plannedEnd)} />
                  <Info label="Chốt sử dụng" value={dateTime(data.checkoutAt)} />
                  <Info label="Đã sử dụng" value={usedTime(data)} />
                </div>
                <Lines lines={data.lines.filter((line) => line.category === 'ROOM')} />
                {data.overtime?.length > 0 && (
                  <div className="co-warning">
                    <strong>Tiền quá giờ cần xác nhận</strong>
                    {data.overtime.map((line, index) => (
                      <p key={index}>
                        {dateTime(line.from)} → {dateTime(line.to)}: {line.seconds} giây ×{' '}
                        {formatVnd(line.hourlyPrice)}/giờ ={' '}
                        <strong>{formatVnd(line.amount)}</strong>
                      </p>
                    ))}
                    <p>
                      Miễn phí 15 phút đầu sau giờ trả. Sau đó tính thời gian thực dùng theo từng
                      khung giá, làm tròn tiền lên đồng. Khoản này đã được cộng vào tổng hóa đơn.
                    </p>
                    <label className="co-inspection">
                      <input
                        type="checkbox"
                        required
                        checked={overtimeConfirmed}
                        onChange={(e) => setOvertimeConfirmed(e.target.checked)}
                      />
                      Xác nhận tiền quá giờ {formatVnd(data.overtimeAmount)}
                    </label>
                  </div>
                )}
                <button
                  type="button"
                  disabled={busy}
                  onClick={() =>
                    run(async () => {
                      setOvertimeConfirmed(false);
                      setUnservedConfirmed(false);
                      setData(await api.preview(bookingId));
                    })
                  }
                >
                  Cập nhật tiền phòng
                </button>
              </section>
              <section className="co-card">
                <h2>2 Order F&B</h2>
                <Lines lines={data.lines.filter((line) => line.category === 'FNB')} />
                {data.pendingOrders?.length > 0 && (
                  <div className={`co-unserved${unservedConfirmed ? ' is-confirmed' : ''}`}>
                    <div className="co-unserved-heading">
                      <div>
                        <span className="co-unserved-kicker">{unservedConfirmed ? 'ĐÃ XÁC NHẬN' : 'CẦN XÁC NHẬN'}</span>
                        <h3>Order chưa phục vụ</h3>
                      </div>
                      <span className="co-unserved-count">{data.unservedItemCount} món</span>
                    </div>
                    <p>Bạn vẫn có thể tiếp tục trả phòng. Khi lập bill, các order này sẽ chuyển sang <strong>Đã hủy</strong>.</p>
                    <button
                      type="button"
                      className="co-unserved-link"
                      disabled={busy}
                      onClick={() => navigate(`/le-tan/don-mon?bookingId=${data.bookingId}`)}
                    >
                      Xem chi tiết order <span aria-hidden="true">→</span>
                    </button>
                    <label className="co-unserved-confirm">
                      <input
                        type="checkbox"
                        checked={unservedConfirmed}
                        disabled={busy}
                        onChange={(event) => setUnservedConfirmed(event.target.checked)}
                      />
                      <span>Tôi xác nhận hủy các order chưa phục vụ khi lập bill</span>
                    </label>
                  </div>
                )}
              </section>
              <section className="co-card">
                <div className="co-section-title">
                  <h2>3 Phụ phí</h2>
                  <button
                    type="button"
                    disabled={fees.length >= 20}
                    onClick={() =>
                      setFees([
                        ...fees,
                        {
                          reason: '',
                          amount: '',
                        },
                      ])
                    }
                  >
                    + Thêm phụ phí
                  </button>
                </div>
                {!fees.length && <p>Chưa có phụ phí phát sinh.</p>}
                {fees.map((fee, index) => (
                  <div className="co-fee" key={index}>
                    <input
                      aria-label={`Lý do phụ phí ${index + 1}`}
                      required
                      maxLength="180"
                      placeholder="Lý do phụ phí"
                      value={fee.reason}
                      onChange={(e) =>
                        setFees(
                          fees.map((feeItem, i) =>
                            i === index
                              ? {
                                  ...feeItem,
                                  reason: e.target.value,
                                }
                              : feeItem
                          )
                        )
                      }
                    />
                    {/* BR-160: phụ phí nhập theo số nguyên VND. */}
                    <MoneyInput
                      aria-label={`Số tiền phụ phí ${index + 1}`}
                      required
                      placeholder="Số tiền"
                      value={fee.amount}
                      onValueChange={(amount) =>
                        setFees(
                          fees.map((feeItem, i) =>
                            i === index
                              ? {
                                  ...feeItem,
                                  amount,
                                }
                              : feeItem
                          )
                        )
                      }
                    />
                    <button
                      type="button"
                      aria-label="Xóa phụ phí"
                      onClick={() => setFees(fees.filter((_, i) => i !== index))}
                    >
                      ×
                    </button>
                    {data.vatRequired && <SurchargeVatSelect label={`Phân loại phụ thu ${index + 1}`}
                      value={fee.taxProfile} disabled={busy || user.readOnly}
                      onChange={(taxProfile) => setFees(fees.map((item, i) => i === index ? { ...item, taxProfile } : item))} />}
                  </div>
                ))}
                <CheckoutSurchargeVatSelection data={data} selected={surchargeVatProfiles}
                  onChange={setSurchargeVatProfiles} disabled={busy || user.readOnly} />
                <small>Chỉ thêm phụ phí khi có lý do.</small>
              </section>
              <section className="co-card co-discount-field">
                <label htmlFor="co-discount-percent">Giảm giá (%)</label>
                <input
                  id="co-discount-percent"
                  name="discountPercent"
                  inputMode="decimal"
                  placeholder="0"
                  value={discountInput}
                  disabled={user.readOnly || busy}
                  aria-invalid={Boolean(discountError)}
                  aria-describedby="co-discount-help"
                  onChange={(event) => setDiscountInput(event.target.value)}
                />
                <small id="co-discount-help" role={discountError ? 'alert' : undefined}>
                  {discountError || 'Nhập tỷ lệ giảm giá đã được duyệt.'}
                </small>
              </section>
              <section className="co-card">
                <h2>4 Tình trạng phòng</h2>
                <label className="co-inspection">
                  <input
                    type="checkbox"
                    required
                    checked={inspected}
                    onChange={(e) => setInspected(e.target.checked)}
                  />
                  Đã kiểm tra phòng và xác nhận các khoản phí
                </label>
                <textarea
                  aria-label="Kết quả kiểm tra phòng"
                  maxLength="2000"
                  placeholder="Kết quả kiểm tra / ghi chú"
                  value={inspectionNote}
                  onChange={(e) => setInspectionNote(e.target.value)}
                />
                {data.hasPendingRefund && (
                  <div className="co-warning">
                    Cọc đang có yêu cầu hoàn xử lý. Cần giải quyết yêu cầu trước khi lập bill.
                  </div>
                )}
                {depositBalance < 0 && (
                  <div className="co-warning">
                    Số dư cọc không hợp lệ. Cần kiểm tra cọc trước khi thanh toán.
                  </div>
                )}
              </section>
            </div>
            <aside className="co-card co-summary">
              <h2>Tóm tắt thanh toán</h2>
              <Summary
                lines={data.lines}
                extra={extra}
                grossAmount={grossAmount}
                discountAmount={discountAmount}
                amount={amount}
                preTaxAmount={discountedAmount}
                vatAmount={vatAmount}
                hasVat={Boolean(data.vatRequired)}
                roomVatIncluded={data.vatPolicy?.roomPriceBasis === 'INCLUSIVE'}
                pendingVat={Boolean(data.vatRequired && !vatIncluded && !vatQuote)}
                ordinaryReceipt={vatIncluded}
                depositAmount={depositAmount}
                paymentDue={paymentDue}
                preview
              />
              {refundAmount > 0 && (
                <p className="co-warning" role="status">Cọc dư {formatVnd(refundAmount)} sẽ được gửi Kế toán hoàn khi hoàn tất bill.</p>
              )}
              {roundingAdjustment !== 0 && (
                <dl className="co-totals">
                  <Info
                    label="Điều chỉnh làm tròn thanh toán"
                    value={`${roundingAdjustment > 0 ? '+' : '−'}${formatVnd(Math.abs(roundingAdjustment))}`}
                  />
                </dl>
              )}

              {vatBusy && <p role="status">Đang kiểm tra VAT…</p>}
              {vatError && <p className="co-warning" role="alert">{vatError}</p>}
              <button
                className="co-primary"
                disabled={
                  user.readOnly ||
                  busy ||
                  Boolean(discountError) ||
                  (data.vatRequired && (!vatQuote || vatBusy || Boolean(vatError))) ||
                  !inspected ||
                  (data.overtime?.length > 0 && !overtimeConfirmed) ||
                  data.hasPendingRefund ||
                  depositBalance < 0 ||
                  (!!data.pendingOrders?.length && !unservedConfirmed)
                }
              >
                {busy
                  ? 'Đang chốt bill…'
                  : data.overtime?.length > 0
                    ? 'Xác nhận tiền quá giờ & lập bill'
                    : 'Tiếp tục thanh toán'}
              </button>
            </aside>
          </form>
        ) : (
          <>
            <div className="co-amount-banner">
              <small>{settled ? 'ĐÃ THANH TOÁN' : 'SỐ TIỀN CẦN THANH TOÁN'}</small>
              <strong>{formatVnd(settled ? amount : data.remaining)}</strong>
            </div>
            <div className="co-grid">
              <section className="co-card">
                <h2>{settled ? 'Thanh toán hoàn tất' : 'Phương thức'}</h2>
                {settled ? (
                  <>
                    <div className="co-success">
                      Đã hoàn tất hóa đơn và ghi nhận trả phòng.
                    </div>
                    {refundAmount > 0 && (
                      <p className="co-warning" role="status">
                        {data.depositRefundStatus === 'PAID' ? 'Đã hoàn cọc'
                          : data.depositRefundStatus === 'FAILED' ? 'Hoàn cọc thất bại'
                          : data.depositRefundStatus === 'REJECTED' ? 'Yêu cầu hoàn cọc bị từ chối'
                          : 'Chờ hoàn cọc'} · {formatVnd(refundAmount)}
                      </p>
                    )}
                    <div className="co-settled-actions">
                      <button type="button" onClick={() => window.print()}>In phiếu thanh toán</button>
                      {data.bookingId && (
                        <button type="button" onClick={() => navigate(`/le-tan/hoa-don-thue?booking=${data.bookingId}`)}>
                          Yêu cầu hóa đơn thuế
                        </button>
                        // Án nút yêu cầu hóa đơn thuế gọi hàm navigate chuyển sang trang hóa đơn thuế kèm dữ liệu lấy từ bookingID (chuyển sang TaxInvoicePage.js)
                      )}
                    </div>
                    <p>Yêu cầu xuất hóa đơn thuế được chuyển đến kế toán để kiểm tra và xử lý.</p>
                    <CheckoutPrintReceipt data={data} fallbackBranchName={user.branchName} />
                  </>
                ) : paymentDue === 0 && !planned ? (
                  <>
                    <div className="co-success">
                      Số tiền còn phải thu là 0 đ. Bạn có thể hoàn tất hóa đơn.
                    </div>
                    {refundAmount > 0 && (
                      <p className="co-warning" role="status">Cọc dư {formatVnd(refundAmount)} sẽ được gửi Kế toán hoàn khi hoàn tất bill.</p>
                    )}
                    <button
                      className="co-primary"
                      disabled={busy}
                      onClick={() => run(async () => setData(await api.complete(billId)))}
                    >
                      Hoàn tất bill
                    </button>
                  </>
                ) : !planned ? (
                  <form onSubmit={pay}>
                    <div className="co-methods">
                      {[
                        ['CASH', 'Tiền mặt'],
                        ['BANK_TRANSFER', 'SePay'],
                        ['MIXED', 'Kết hợp'],
                      ].map(([value, label]) => (
                        <button
                          key={value}
                          type="button"
                          className={method === value ? 'selected' : ''}
                          onClick={() => setMethod(value)}
                        >
                          {label}
                        </button>
                      ))}
                    </div>
                    {method === 'CASH' && (
                      <p className="co-note">
                        Tiền mặt cần thu: <strong>{formatVnd(paymentDue)}</strong> (đã trừ cọc và
                        khoản đã thanh toán).
                      </p>
                    )}
                    {method !== 'BANK_TRANSFER' && (
                      <>
                        <label className="co-field">
                          Tiền mặt khách đưa
                          {/* BR-160: tiền mặt khách đưa là số nguyên VND. */}
                          <MoneyInput
                            required
                            value={cashTendered}
                            aria-describedby="co-cash-tendered-help"
                            onValueChange={setCashTendered}
                          />
                          <small id="co-cash-tendered-help">
                            {method === 'MIXED'
                              ? 'Hệ thống tự trừ tiền mặt khỏi số còn phải thanh toán. Phần thiếu sẽ thanh toán bằng QR; đưa dư thì trả lại tiền thừa.'
                              : 'Nhập tiền khách đưa để tính tiền thừa. Tiền khách đưa phải đủ số cần thu.'}
                          </small>
                        </label>
                        <div className="co-quick">
                          {[paymentDue, 250000, 300000, 500000]
                            .filter(
                              (value, index, all) =>
                                value > 0 && value >= paymentDue && all.indexOf(value) === index
                            )
                            .map((value) => (
                              <button
                                key={value}
                                type="button"
                                onClick={() => setCashTendered(String(value))}
                              >
                                {value === paymentDue
                                  ? `Đưa đủ ${formatVnd(value)}`
                                  : formatVnd(value)}
                              </button>
                            ))}
                        </div>
                        <div className="co-success">
                          <small>TIỀN THỪA TRẢ KHÁCH</small>
                          <strong>{formatVnd(change)}</strong>
                        </div>
                      </>
                    )}
                    {method !== 'CASH' && (
                      <p className="co-note">
                        {bankDue > 0 ? (
                          <>
                            Cần chuyển khoản: <strong>{formatVnd(bankDue)}</strong> qua QR SePay.
                            Khoản chuyển được ghi nhận sau khi hệ thống xác nhận nhận tiền.
                          </>
                        ) : (
                          'Tiền mặt đã đủ thanh toán, không cần tạo QR.'
                        )}
                      </p>
                    )}
                    {!data.sepayReady && bankDue > 0 && (
                      <div className="co-warning">
                        Chưa cấu hình SePay. Bạn có thể dùng tiền mặt hoặc cấu hình ngân hàng trước.
                      </div>
                    )}
                    <button
                      className="co-primary"
                      disabled={busy || (!data.sepayReady && bankDue > 0)}
                    >
                      {busy
                        ? 'Đang xử lý…'
                        : bankDue === 0
                          ? 'Hoàn tất thanh toán tiền mặt'
                          : 'Tạo mã QR SePay'}
                    </button>
                  </form>
                ) : (
                  <>
                    <div className="co-methods">
                      {[
                        ['CASH', 'Tiền mặt'],
                        ['BANK_TRANSFER', 'SePay'],
                        ['MIXED', 'Kết hợp'],
                      ].map(([value, label]) => (
                        <button
                          key={value}
                          type="button"
                          disabled
                          className={
                            value ===
                            (data.request
                              ? Number(data.plannedCash) > 0 ||
                                data.payments?.some((payment) => payment.method === 'CASH')
                                ? 'MIXED'
                                : 'BANK_TRANSFER'
                              : 'CASH')
                              ? 'selected'
                              : ''
                          }
                        >
                          {label}
                        </button>
                      ))}
                    </div>
                    {!data.payments?.length &&
                      (Number(data.plannedCash) > 0 ||
                        ['PENDING', 'EXPIRED'].includes(data.request?.status)) && (
                        <>
                          <button type="button" disabled={busy} onClick={changePaymentMethod}>
                            Đổi phương thức
                          </button>
                          <p className="co-note">
                            Đổi phương thức sẽ xóa số tiền nhập tạm và hủy QR hiện tại. Không tiếp
                            tục chuyển khoản bằng mã cũ.
                          </p>
                        </>
                      )}
                    {Number(data.plannedCash) > 0 && (
                      <div className="co-note">
                        Tiền mặt dự kiến: {formatVnd(data.plannedCash)} · chưa ghi nhận khoản thu.
                        <p>
                          Khách đưa: {formatVnd(data.plannedCashTendered)} · tiền thừa dự kiến:{' '}
                          {formatVnd(Number(data.plannedCashTendered) - Number(data.plannedCash))}.
                        </p>
                      </div>
                    )}
                    {data.payments?.map((payment, index) => (
                      <div className="co-success" key={index}>
                        Đã nhận {formatVnd(payment.amount)} ·{' '}
                        {payment.method === 'CASH' ? 'Tiền mặt' : 'SePay'}
                        {payment.method === 'CASH' && (
                          <p>Tiền thừa: {formatVnd(payment.cashChange)}</p>
                        )}
                      </div>
                    ))}
                    {data.request && (
                      <>
                        <div className="co-transfer">
                          {data.request.expired && data.request.status !== 'SETTLED' ? (
                            <div className="co-warning">
                              Yêu cầu thanh toán này đã hết hạn hiển thị. Vui lòng kiểm tra trạng
                              thái thanh toán trước khi tạo yêu cầu mới.
                            </div>
                          ) : (
                            <img
                              src={data.request.qrUrl}
                              alt="QR chuyển khoản thanh toán bill"
                              referrerPolicy="no-referrer"
                            />
                          )}
                          <dl>
                            <Info label="Ngân hàng" value={data.request.bank} />
                            <Info label="Tài khoản nhận" value={data.request.account} />
                            <Info label="Chủ tài khoản" value={data.request.holder} />
                            <Info label="Số tiền" value={formatVnd(data.request.amount)} />
                            <Info label="Nội dung chuyển khoản" value={data.request.reference} />
                          </dl>
                        </div>
                        <div
                          className={
                            data.request.status === 'SETTLED' ? 'co-success' : 'co-warning'
                          }
                        >
                          {data.request.status === 'SETTLED'
                            ? `Đã nhận ${formatVnd(data.request.amount).replace(/đ$/, ' đ')} tiền thanh toán bill cho booking ${data.bookingCode}.`
                            : data.request.expired
                              ? 'QR đã hết hạn. Chưa xác nhận thu tiền; cần kiểm tra giao dịch trước khi tiếp tục.'
                              : `Đang chờ xác nhận chuyển khoản ${formatVnd(data.request.amount).replace(/đ$/, '')} đ ` +
                                `cho booking ${data.bookingCode}.`}
                        </div>
                      </>
                    )}
                    {data.request?.expired && data.request.status === 'PENDING' && (
                      <button
                        disabled={busy}
                        onClick={() => run(async () => setData(await api.renew(billId)))}
                      >
                        Gia hạn mã QR (30 phút)
                      </button>
                    )}
                    <button
                      className="co-primary"
                      disabled={busy || !data.readyToComplete}
                      onClick={() => run(async () => setData(await api.complete(billId)))}
                    >
                      Hoàn tất thanh toán
                    </button>
                  </>
                )}
              </section>
              <div className="co-card co-summary">
                <CheckoutReceipt data={data} className="co-receipt-body" hideZeroAddedVat />
                {roundingAdjustment !== 0 && (
                  <dl className="co-totals">
                    <Info
                      label="Điều chỉnh làm tròn thanh toán"
                      value={`${roundingAdjustment > 0 ? '+' : '−'}${formatVnd(Math.abs(roundingAdjustment))}`}
                    />
                  </dl>
                )}
              </div>
            </div>
          </>
        )}
      </section>
    </AppShell>
  );
}
