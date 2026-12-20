import { matchesSearch, normalizeSearch } from '../../../shared/utils/searchText';
import { useEffect, useMemo, useRef, useState } from 'react';
import { apiErrors } from '../../auth/services/authApi';
import { bookingApi } from '../services/bookingApi';
import { clearBookingDraft, readBookingDraft, saveBookingDraft } from '../services/bookingDraft';
import TimeInput from '../components/TimeInput';
import { formatDate, formatMoneyInput, formatVnd, isValidTimeInput } from '../data/bookingData';
import { phoneFormatError } from '../../../shared/utils/formatters';

// Định dạng ngày nhập của biểu mẫu theo giờ máy người dùng.
function localDate(value = new Date()) {
  return `${value.getFullYear()}-${String(value.getMonth() + 1).padStart(2, '0')}-${String(value.getDate()).padStart(2, '0')}`;
}

// Chuyển ngày và giờ nhập trên máy thành mốc ISO gửi backend.
function dateTimeIso(date, time) {
  return new Date(`${date}T${time}:00`).toISOString();
}

// Bọc nhãn và trường nhập thống nhất trong biểu mẫu.
function Field({ label, children, className = '' }) {
  return <label className={`booking-form-field ${className}`}><span>{label}</span>{children}</label>;
}

function randomSuffix(previous) {
  const number = Math.floor(Math.random() * 1000);
  return String(number === Number(previous) ? (number + 1) % 1000 : number).padStart(3, '0');
}

function transferContent({ contactName, date, transferSuffix }) {
  // receipt_reference có 120 ký tự, dành 9 ký tự cuối cho YYMMDD và hậu tố.
  const name = normalizeSearch(contactName).toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 111);
  if (!name || !/^\d{4}-\d{2}-\d{2}$/.test(date)) return '';
  return name + date.slice(2).replaceAll('-', '') + transferSuffix;
}

function TransferField({ content, enabled, error, onRegenerate }) {
  const input = useRef(null);
  const [feedback, setFeedback] = useState(null);
  useEffect(() => {
    if (!feedback) return undefined;
    const timer = setTimeout(() => setFeedback(null), 3500);
    return () => clearTimeout(timer);
  }, [feedback]);

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(content);
      setFeedback({ message: 'Đã sao chép nội dung chuyển khoản.' });
    } catch {
      input.current?.select();
      setFeedback({ message: 'Không thể tự sao chép. Hãy sao chép phần đã chọn.' });
    }
  };

  return <div className={`booking-form-field booking-transfer-field${error ? ' is-invalid' : ''}`}>
    <span>
      <label htmlFor="booking-transfer-content">Nội dung chuyển khoản{enabled ? ' *' : ''}</label>
      {error
        ? <button type="button" onClick={onRegenerate}>Tạo nội dung mới</button>
        : <button type="button" onClick={copy} disabled={!content}>Sao chép</button>}
    </span>
    <input ref={input} id="booking-transfer-content" value={content} readOnly disabled={!enabled}
      placeholder="Nhập họ tên và chọn ngày booking" aria-invalid={Boolean(error)}
      aria-describedby="booking-transfer-status" />
    <small id="booking-transfer-status" role="status" className={error ? 'booking-field-error' : 'booking-field-hint'}>
      {error || feedback?.message}
    </small>
  </div>;
}

// Thu thông tin khách, hạng phòng, giá và xác nhận thu cọc trước khi tạo booking.
// GCMB-FLOW: BOOKING-CREATE [FE 1] — form con nhận onCreate={createBooking} từ BookingManagementPage.
// State form giữ dữ liệu đang nhập; cập nhật state làm React hiển thị lại form và tóm tắt, chưa ghi database.
export default function BookingCreatePage({ user, options, optionsLoading, optionsError, onBack, onCreate }) {
  const now = new Date();
  now.setMinutes(Math.ceil((now.getMinutes() + 30) / 15) * 15, 0, 0);
  const initialDate = localDate(now);
  const initialTime = `${String(now.getHours()).padStart(2, '0')}:${String(now.getMinutes()).padStart(2, '0')}`;
  const savedDraft = useRef(readBookingDraft(user));
  const [form, setForm] = useState(() => ({
    contactName: '', contactPhone: '', date: initialDate, time: initialTime,
    roomTypeId: '', pricingMode: 'COMBO', comboId: '',
    durationHours: '2', note: '', depositEnabled: false,
    paymentMethod: 'BANK_TRANSFER',
    ...savedDraft.current?.form,
    transferSuffix: savedDraft.current?.form?.transferSuffix ?? randomSuffix(),
    cashNote: savedDraft.current?.form?.cashNote ?? (savedDraft.current?.form?.paymentMethod === 'CASH' ? savedDraft.current.form.transaction || '' : ''),
    guestCount: String(savedDraft.current?.form?.guestCount ?? ''),
    channel: ['FACEBOOK', 'TIKTOK', 'ZALO', 'INSTAGRAM', 'WALK_IN'].includes(savedDraft.current?.form?.channel) ? savedDraft.current.form.channel : '',
  }));
  const [availability, setAvailability] = useState(null);
  const [availabilityError, setAvailabilityError] = useState('');
  const [loadingAvailability, setLoadingAvailability] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState('');
  const [transferConflict, setTransferConflict] = useState(null);
  const [touched, setTouched] = useState({});
  const [comboSearch, setComboSearch] = useState('');
  const comboDialogRef = useRef(null);

  useEffect(() => { saveBookingDraft(user, form, false); }, [user, form]);

  const cancelDraft = () => {
    clearBookingDraft(user);
    onBack();
  };

  const roomTypes = useMemo(() => options?.roomTypes || [], [options?.roomTypes]);
  const selectedType = roomTypes.find((item) => item.id === form.roomTypeId) || roomTypes[0] || null;
  const roomCapacityLabel = selectedType ? `Tối đa ${selectedType.capacity} người` : '—';
  const guestCount = Number(form.guestCount);
  const guestCountError = !/^\d+$/.test(form.guestCount) || !Number.isSafeInteger(guestCount) || guestCount < 1
    ? 'Nhập số lượng khách là số nguyên lớn hơn 0.'
    : selectedType && guestCount > selectedType.capacity
      ? `Hạng phòng chỉ chứa tối đa ${selectedType.capacity} người.`
      : '';
  const availabilityGuestCount = guestCountError ? null : guestCount;
  const combos = selectedType?.combos || [];
  const selectedCombo = combos.find((item) => item.id === form.comboId) || combos[0] || null;
  const visibleCombos = combos.filter((combo) => matchesSearch(combo.name, comboSearch));
  // Thời lượng đặt trước tăng theo bước 30 phút, bắt đầu từ nửa giờ.
  const parsedHourlyDuration = Number(form.durationHours);
  const hourlyDurationValid = Number.isFinite(parsedHourlyDuration)
    && parsedHourlyDuration >= 0.5 && parsedHourlyDuration <= 24
    && Number.isInteger(parsedHourlyDuration * 2);
  const durationMinutes = form.pricingMode === 'COMBO' ? Number(selectedCombo?.durationMinutes || 120) : hourlyDurationValid ? Number(form.durationHours) * 60 : null;
  const plannedStart = useMemo(() => {
    if (!form.date || !isValidTimeInput(form.time)) return null;
    const date = new Date(`${form.date}T${form.time}:00`);
    return Number.isNaN(date.getTime()) ? null : date;
  }, [form.date, form.time]);
  const plannedEnd = useMemo(() => {
    if (!plannedStart || !durationMinutes) return null;
    return new Date(plannedStart.getTime() + durationMinutes * 60000);
  }, [plannedStart, durationMinutes]);
  const availableRooms = useMemo(() => availability?.rooms || [], [availability?.rooms]);
  const availableRoomCount = availabilityGuestCount === null ? availableRooms.length
    : availableRooms.filter((room) => room.capacity >= availabilityGuestCount).length;
  const quote = availability?.quote;
  const estimatedAmount = Number(quote?.expectedAmount || selectedCombo?.price || 0);
  const depositAmount = form.depositEnabled ? Number(quote?.depositRequired ?? Math.ceil(estimatedAmount * 0.3 / 1000) * 1000) : 0;
  const paymentMethod = String(form.paymentMethod || '').trim().toUpperCase();
  const cashPayment = paymentMethod === 'CASH';
  const validSchedule = Boolean(plannedStart && plannedEnd && plannedStart > new Date() && plannedEnd > plannedStart);
  const pricingSelectionValid = form.pricingMode === 'COMBO' ? Boolean(selectedCombo) : hourlyDurationValid;
  const depositAmountValid = Number.isFinite(depositAmount) && depositAmount > 0;
  const contactPhoneError = !form.contactPhone.trim() ? 'Nhập số điện thoại.' : phoneFormatError(form.contactPhone);

  const transferEnabled = form.depositEnabled && !cashPayment;
  const content = transferEnabled ? transferContent(form) : '';
  const transferError = transferConflict?.content === content ? transferConflict.message : '';
  const regenerate = () => {
    setForm({ ...form, transferSuffix: randomSuffix(form.transferSuffix) });
    setTransferConflict(null);
    setFormError('');
  };
  const bookingBlockers = [];
  if (!['FACEBOOK', 'TIKTOK', 'ZALO', 'INSTAGRAM', 'WALK_IN'].includes(form.channel)) bookingBlockers.push('Chọn nguồn khách.');
  if (!form.contactName.trim()) bookingBlockers.push('Nhập họ tên khách.');
  if (contactPhoneError) bookingBlockers.push(contactPhoneError);
  if (guestCountError) bookingBlockers.push(guestCountError);
  if (!selectedType) bookingBlockers.push('Chọn hạng phòng.');
  if (!validSchedule) bookingBlockers.push(plannedStart && plannedStart <= new Date()
    ? 'Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.'
    : 'Nhập ngày hợp lệ và giờ theo định dạng HH:mm, từ 00:00 đến 23:59.');
  if (!pricingSelectionValid) bookingBlockers.push(form.pricingMode === 'COMBO' ? 'Chọn một combo dịch vụ.' : 'Nhập thời lượng thuê từ 0,5 đến 24 giờ, theo bước 0,5 giờ.');
  if (!loadingAvailability && availableRoomCount === 0) {
    if (availabilityError) bookingBlockers.push('Không xác nhận được phòng trống; hãy đổi lịch hoặc hạng phòng để thử lại.');
    else if (availabilityGuestCount === null) bookingBlockers.push('Đổi thời gian hoặc hạng phòng để tìm phòng trống.');
    else bookingBlockers.push('Không có phòng trống đủ chỗ cho số khách đã nhập. Hãy đổi thời gian hoặc hạng phòng.');
  }
  if (form.depositEnabled && !depositAmountValid) bookingBlockers.push('Chưa tính được cọc 30%; hãy kiểm tra lại báo giá booking.');
  if (transferEnabled && !content) bookingBlockers.push('Nhập họ tên khách bằng chữ Latin và chọn ngày booking để tạo nội dung chuyển khoản.');
  if (transferError) bookingBlockers.push(transferError);
  const bookingReady = !optionsLoading && !loadingAvailability && !availabilityError && bookingBlockers.length === 0;
  const showContactNameError = Boolean(touched.contactName && !form.contactName.trim());
  const showContactPhoneError = Boolean((touched.contactPhone || form.contactPhone) && contactPhoneError);
  const showGuestCountError = Boolean((touched.guestCount || form.guestCount) && guestCountError);
  const showScheduleError = Boolean((touched.date || touched.time) && !validSchedule);
  const showRoomTypeError = Boolean(touched.roomTypeId && !selectedType);
  const showComboError = Boolean(form.pricingMode === 'COMBO' && !selectedCombo && (touched.pricingMode || touched.comboId));
  const showDurationError = Boolean(form.pricingMode === 'HOURLY' && !hourlyDurationValid && touched.durationHours);
  const showDepositAmountError = Boolean(form.depositEnabled && !depositAmountValid && (touched.depositEnabled || touched.depositAmount));
  const scheduleErrorMessage = plannedStart && plannedStart <= new Date()
    ? 'Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.'
    : 'Nhập ngày hợp lệ và giờ theo định dạng HH:mm, từ 00:00 đến 23:59.';

  useEffect(() => {
    if (!form.roomTypeId && roomTypes[0]) setForm((current) => ({ ...current, roomTypeId: roomTypes[0].id }));
  }, [form.roomTypeId, roomTypes]);

  useEffect(() => {
    if (!selectedType) return;
    if (!selectedType.combos?.some((item) => item.id === form.comboId)) {
      setForm((current) => ({ ...current, comboId: selectedType.combos?.[0]?.id || '' }));
    }
  }, [selectedType, form.comboId]);

  useEffect(() => {
    if (!selectedType || !plannedStart || !plannedEnd || plannedStart <= new Date() || plannedEnd <= plannedStart) {
      setAvailability(null);
      setLoadingAvailability(false);
      setAvailabilityError(plannedStart && plannedStart <= new Date()
        ? 'Thời gian bắt đầu của booking đặt trước không được ở quá khứ. Vui lòng chọn lại thời gian.'
        : '');
      return undefined;
    }
    let active = true;
    const params = {
      roomTypeId: selectedType.id,
      plannedStart: plannedStart.toISOString(),
      plannedEnd: plannedEnd.toISOString(),
      pricingMode: form.pricingMode,
      ...(form.pricingMode === 'COMBO' && selectedCombo ? { comboId: selectedCombo.id } : {}),
      ...(availabilityGuestCount === null ? {} : { guestCount: availabilityGuestCount }),
    };
    setLoadingAvailability(true);
    setAvailability(null);
    setAvailabilityError('');
    // BR-04: backend kiểm tra toàn bộ khoảng đặt, kể cả lịch sau giờ trả của khách hiện tại.
    bookingApi.availability(params).then((result) => {
      if (!active) return;
      setAvailability(result);
    }).catch((error) => {
      if (active) {
        setAvailability(null);
        const errors = apiErrors(error);
        setAvailabilityError(errors.form || Object.values(errors)[0]);
      }
    }).finally(() => { if (active) setLoadingAvailability(false); });
    return () => { active = false; };
  }, [selectedType, selectedCombo, plannedStart, plannedEnd, form.pricingMode, availabilityGuestCount]);

  // Đánh dấu trường đã được người dùng kiểm tra để chỉ hiện lỗi sau tương tác.
  const markTouched = (field) => setTouched((current) => current[field] ? current : { ...current, [field]: true });

  // Cập nhật thông tin booking; tiền cọc luôn lấy từ báo giá backend.
  // BOOKING-CREATE: input gọi onChange={change}; name xác định trường cần sửa, value/checked là giá trị mới.
  const change = (event) => {
    const { name, value, checked, type } = event.target;
    if (name === 'depositEnabled') markTouched(name);
    setForm((current) => ({ ...current, [name]: type === 'checkbox' ? checked : value }));
    setFormError('');
  };

  // Kiểm tra lựa chọn và gửi dữ liệu chuẩn hóa cho callback tạo booking.
  // GCMB-FLOW: BOOKING-CREATE [FE 2] — nút type=submit gọi hàm này qua form onSubmit={submit}.
  // preventDefault chặn gửi form mặc định; sau kiểm tra, onCreate(payload) gọi createBooking(payload) ở cha.
  // Payload gửi hạng phòng và thời gian, chưa gán phòng cụ thể; giờ được đổi sang ISO trước khi gửi.
  const submit = async (event) => {
    event.preventDefault();
    setFormError('');
    if (!bookingReady) return setFormError(bookingBlockers[0] || 'Đang kiểm tra phòng trống. Vui lòng đợi hoàn tất.');

    setSubmitting(true);
    try {
      // BR-02, BR-127: backend kiểm tra lại hạng phòng, giá và khung giờ trong giao dịch tạo booking.
      const result = await onCreate({
        roomTypeId: selectedType.id,
        plannedStart: dateTimeIso(form.date, form.time),
        plannedEnd: plannedEnd.toISOString(),
        pricingMode: form.pricingMode,
        comboId: form.pricingMode === 'COMBO' ? selectedCombo?.id : null,
        contactName: form.contactName.trim(),
        contactPhone: form.contactPhone.trim(),
        guestCount,
        channel: form.channel,
        note: null,
        depositAmount: form.depositEnabled ? depositAmount : 0,
        paymentMethod: form.depositEnabled && depositAmount > 0 ? paymentMethod : null,
        paymentReference: form.depositEnabled ? (cashPayment ? form.cashNote.trim() || null : content) : null,
      });
      if (result?.ok) clearBookingDraft(user);
      if (result?.transferConflict) setTransferConflict({ content, message: result.transferConflict });
      if (result?.error) setFormError(result.error);
    } catch (error) {
      const errors = apiErrors(error);
      setFormError(errors.form || Object.values(errors)[0] || 'Không kiểm tra được trạng thái phòng. Vui lòng thử lại.');
    } finally { setSubmitting(false); }
  };


  return <div className="booking-create-page">
    <div className="booking-page-heading">
      <div><h1>Tạo booking</h1></div>
      <button type="button" className="booking-button booking-button-secondary" onClick={onBack}>← Quay lại</button>
    </div>
    {(optionsError || formError) && <div className="booking-inline-error" role="alert">{formError || optionsError}</div>}
    {optionsLoading ? <div className="booking-empty-state">Đang tải hạng phòng và gói dịch vụ…</div> : <form className="booking-create-layout" onSubmit={submit}>
      <section className="booking-create-card">
        <header className="booking-card-heading"><h2>Thông tin khách &amp; lịch đặt</h2></header>

        <Field label="Nguồn khách *" className={`booking-source-field${touched.channel && !form.channel ? ' is-invalid' : ''}`}>
          <select name="channel" value={form.channel} onChange={change} onBlur={() => markTouched('channel')} required aria-invalid={Boolean(touched.channel && !form.channel)}>
            <option value="">Chọn nguồn khách</option>
            <option value="FACEBOOK">FB</option>
            <option value="TIKTOK">TikTok</option>
            <option value="ZALO">Zalo</option>
            <option value="INSTAGRAM">IG</option>
            <option value="WALK_IN">Khách ngoài</option>
          </select>
          {touched.channel && !form.channel && <small className="booking-field-error" aria-live="polite">Chọn nguồn khách.</small>}
        </Field>

        <div className="booking-form-grid booking-customer-grid booking-create-customer-grid">
          <Field label="Họ tên khách *" className={showContactNameError ? 'is-invalid' : ''}>
            <input name="contactName" value={form.contactName} onChange={change} onBlur={() => markTouched('contactName')} autoComplete="name" placeholder="Nhập họ tên khách" required aria-invalid={showContactNameError} aria-describedby={showContactNameError ? 'booking-contact-name-error' : undefined} />
            {showContactNameError && <small id="booking-contact-name-error" className="booking-field-error" aria-live="polite">Nhập họ tên khách.</small>}
          </Field>
          <Field label="Số điện thoại *" className={showContactPhoneError ? 'is-invalid' : ''}>
            <input type="tel" name="contactPhone" maxLength="30" value={form.contactPhone} onChange={change} onBlur={() => markTouched('contactPhone')} inputMode="tel" autoComplete="tel" placeholder="Nhập số điện thoại" required aria-invalid={showContactPhoneError} aria-describedby={showContactPhoneError ? 'booking-contact-phone-error' : undefined} />
            {showContactPhoneError && <small id="booking-contact-phone-error" className="booking-field-error" aria-live="polite">{contactPhoneError}</small>}
          </Field>
          <Field label="Số lượng khách *" className={showGuestCountError ? 'is-invalid' : ''}>
            <input type="number" name="guestCount" min="1" max={selectedType?.capacity} step="1" inputMode="numeric" value={form.guestCount} onChange={change} onBlur={() => markTouched('guestCount')} required aria-invalid={showGuestCountError} aria-describedby={showGuestCountError ? 'booking-guest-count-error' : undefined} />
            {showGuestCountError && <small id="booking-guest-count-error" className="booking-field-error" aria-live="polite">{guestCountError}</small>}
          </Field>
        </div>
        <div className="booking-form-grid booking-schedule-grid">
          <Field label="Ngày nhận phòng *" className={showScheduleError ? 'is-invalid' : ''}>
            <input type="date" name="date" value={form.date} onChange={change} onBlur={() => markTouched('date')} required aria-invalid={showScheduleError} aria-describedby={showScheduleError ? 'booking-schedule-error' : undefined} />
          </Field>
          <Field label="Giờ nhận phòng *" className={showScheduleError ? 'is-invalid' : ''}>
            <TimeInput name="time" value={form.time} onChange={change} onBlur={() => markTouched('time')} required aria-invalid={showScheduleError} aria-describedby={showScheduleError ? 'booking-time-help booking-schedule-error' : 'booking-time-help'} />
            <small id="booking-time-help" className="booking-field-hint">Nhập theo định dạng 24 giờ, ví dụ 14:30.</small>
          </Field>
          <Field label="Hạng phòng *" className={showRoomTypeError ? 'is-invalid' : ''}>
             <select id="booking-room-type" name="roomTypeId" value={selectedType?.id || ''} onChange={(event) => { markTouched('roomTypeId'); setFormError(''); setForm((current) => ({ ...current, roomTypeId: event.target.value })); }} required aria-invalid={showRoomTypeError} aria-describedby={showRoomTypeError ? 'booking-room-type-error' : undefined}>
              <option value="" disabled>Chọn hạng phòng</option>{roomTypes.map((type) => <option key={type.id} value={type.id}>{type.name}</option>)}
            </select>
            {showRoomTypeError && <small id="booking-room-type-error" className="booking-field-error" aria-live="polite">Chọn hạng phòng.</small>}
          </Field>
          <Field label="Sức chứa hạng phòng">
            <output className="booking-capacity-value" htmlFor="booking-room-type">{roomCapacityLabel}</output>
          </Field>
        </div>
        {showScheduleError && <small id="booking-schedule-error" className="booking-field-error booking-schedule-error" aria-live="polite">{scheduleErrorMessage}</small>}

        <div className={`booking-availability-banner${availabilityError ? ' is-error' : ''}`} role="status">
           {loadingAvailability ? 'Đang kiểm tra phòng trống…' : availabilityError || (guestCountError
             ? `Còn ${availableRoomCount} phòng trống hạng ${selectedType?.name || ''} lúc ${form.time}, ${formatDate(form.date)}.`
             : `Còn ${availableRoomCount} phòng hạng ${selectedType?.name || ''} phù hợp lúc ${form.time}, ${formatDate(form.date)}. Chọn phòng cụ thể khi check-in.`)}
        </div>

        <div className="booking-form-divider" />
        <h3 className="booking-section-heading">Gói dịch vụ</h3>
        <div className="booking-pricing-options">
          <div className="booking-pricing-mode" role="group" aria-label="Hình thức tính giá">
            <button type="button" className={form.pricingMode === 'HOURLY' ? 'is-selected' : ''} onClick={() => { markTouched('pricingMode'); setFormError(''); setForm((current) => ({ ...current, pricingMode: 'HOURLY' })); }}>Tính giờ</button>
            <button type="button" className={form.pricingMode === 'COMBO' ? 'is-selected' : ''} onClick={() => { markTouched('pricingMode'); setFormError(''); setForm((current) => ({ ...current, pricingMode: 'COMBO' })); }}>Combo</button>
          </div>
          {form.pricingMode === 'COMBO' ? <div className="booking-package-picker">
            <span className="booking-package-label">Combo sử dụng</span>
            <button type="button" className={`booking-package-trigger${showComboError ? ' is-invalid' : ''}`} onClick={() => { setComboSearch(''); comboDialogRef.current?.showModal(); }}>
              <span>{selectedCombo?.name || 'Chọn combo'}</span><strong>{selectedCombo ? formatVnd(selectedCombo.price) : 'Xem danh sách'}</strong>
            </button>
            <dialog ref={comboDialogRef} className="booking-package-dialog" aria-labelledby="booking-package-dialog-title" onClose={() => setComboSearch('')}>
              <header><h2 id="booking-package-dialog-title">Chọn combo</h2><button type="button" aria-label="Đóng danh sách combo" onClick={() => comboDialogRef.current?.close()}>×</button></header>
              <search aria-label="Tìm combo"><label className="booking-package-search">Tìm combo
                <input autoFocus type="search" name="comboSearch" value={comboSearch} onChange={(event) => setComboSearch(event.target.value)} onKeyDown={(event) => { if (event.key === 'Enter') event.preventDefault(); }} placeholder="Nhập tên combo…" aria-controls="booking-package-list" />
              </label></search>
              <div className="booking-package-grid" id="booking-package-list" role="group" aria-label="Danh sách combo">
                {visibleCombos.map((combo) => <button key={combo.id} type="button" aria-pressed={form.comboId === combo.id} className={`booking-package-choice${form.comboId === combo.id ? ' is-selected' : ''}`} onClick={() => { markTouched('comboId'); setFormError(''); setForm((current) => ({ ...current, comboId: combo.id })); comboDialogRef.current?.close(); }}>
                  <span><strong>{combo.name}</strong><b>{formatVnd(combo.price)}</b></span>{(combo.includedFnbQuantity > 0 || combo.includedFoodQuantity > 0) && <small>Tặng {combo.includedFnbQuantity || 0} đồ uống · {combo.includedFoodQuantity || 0} đồ ăn (chọn lúc check-in)</small>}
                </button>)}
                {!combos.length && <div className="booking-room-empty">Hạng phòng này chưa có combo đang áp dụng.</div>}
                {combos.length > 0 && !visibleCombos.length && <div className="booking-room-empty">Không tìm thấy kết quả phù hợp. Hãy thử thay đổi từ khóa hoặc bộ lọc.</div>}
              </div>
            </dialog>
          </div> : <Field label="Thời lượng thuê (giờ)" className={showDurationError ? 'is-invalid' : ''}>
            <input type="number" name="durationHours" min="0.5" max="24" step="0.5" inputMode="decimal" required value={form.durationHours} onChange={change} onBlur={() => markTouched('durationHours')} aria-invalid={showDurationError} aria-describedby="booking-duration-help" />
            <small id="booking-duration-help" className={showDurationError ? 'booking-field-error' : 'booking-field-hint'} aria-live={showDurationError ? 'polite' : undefined}>
              {showDurationError ? 'Nhập thời lượng từ 0,5 đến 24 giờ, theo bước 0,5 giờ.' : 'Ví dụ: nhập 0,5 giờ để đặt 30 phút.'}
            </small>
          </Field>}
          {showComboError && <small className="booking-field-error booking-combo-error" role="status">Hãy chọn một combo đang áp dụng cho hạng phòng này.</small>}
        </div>

        <div className="booking-form-divider" />
        <div className="booking-section-title-row booking-deposit-heading"><h3>Tiền cọc</h3><label className="booking-toggle"><span>Có thu cọc</span><input type="checkbox" name="depositEnabled" checked={form.depositEnabled} onChange={change} /><i /></label></div>
        <div className="booking-form-grid booking-deposit-grid">
          <Field label="Số tiền cọc (30%)" className={showDepositAmountError ? 'is-invalid' : ''}>
            <div className="booking-money-input"><input name="depositAmount" inputMode="numeric" value={formatMoneyInput(String(depositAmount))} readOnly onBlur={() => markTouched('depositAmount')} disabled={!form.depositEnabled} placeholder="0" aria-label="Số tiền cọc" aria-invalid={showDepositAmountError} aria-describedby={showDepositAmountError ? 'booking-deposit-error' : undefined} /><span>đ</span></div>
            {showDepositAmountError && <small id="booking-deposit-error" className="booking-field-error" aria-live="polite">Chưa tính được cọc 30%; hãy kiểm tra lại báo giá booking.</small>}
          </Field>
          <Field label="Phương thức"><select name="paymentMethod" value={form.paymentMethod} onChange={change} disabled={!form.depositEnabled}><option value="BANK_TRANSFER">Chuyển khoản</option><option value="CASH">Tiền mặt</option></select></Field>
          {cashPayment ? <Field label="Ghi chú">
            <input name="cashNote" value={form.cashNote} onChange={change} disabled={!form.depositEnabled} maxLength={120} placeholder="Ghi chú khoản cọc" />
          </Field> : <TransferField key={content} content={content} enabled={transferEnabled} error={transferError} onRegenerate={regenerate} />}
        </div>
        <p className="booking-feature-note">Cọc tự tính bằng 30% giá booking. {transferEnabled && 'Gửi nội dung chuyển khoản cho khách. '}Kiểm tra đã nhận đủ tiền cọc trước khi bấm Tạo booking.</p>
      </section>

      <aside className="booking-summary-card">
        <h2>Tóm tắt booking</h2><p>Kiểm tra trước khi giữ phòng</p>
        <div className={`booking-readiness${bookingReady ? ' is-ready' : ''}`}>
          <div className="booking-readiness-status" role="status" aria-live="polite">
            {bookingReady ? 'Đã đủ thông tin để tạo booking' : bookingBlockers.length ? `Chưa thể tạo booking · Còn ${bookingBlockers.length} mục` : 'Đang kiểm tra phòng trống…'}
          </div>
          <p className="booking-readiness-description">
            {bookingReady ? 'Bạn có thể tạo booking.' : loadingAvailability ? 'Nút tạo sẽ khả dụng sau khi xác nhận được phòng trống.' : availabilityError ? 'Điều chỉnh ngày giờ hoặc hạng phòng để kiểm tra lại.' : 'Hoàn thành các mục dưới đây để mở nút tạo booking.'}
          </p>
          {bookingBlockers.length > 0 && <ul className="booking-readiness-list">{bookingBlockers.map((blocker) => <li key={blocker}>{blocker}</li>)}</ul>}
        </div>
        <div className="booking-summary-separator" />
        <dl className="booking-summary-list">
          <div><dt>Nguồn khách</dt><dd>{({ FACEBOOK: 'FB', TIKTOK: 'TikTok', ZALO: 'Zalo', INSTAGRAM: 'IG', WALK_IN: 'Khách ngoài' })[form.channel] || 'Chưa chọn'}</dd></div>
          <div><dt>Ngày giờ</dt><dd>{form.time} · {formatDate(form.date)}</dd></div>
          <div><dt>Khách</dt><dd>{form.contactName || '—'}</dd></div>
          <div><dt>Số lượng khách</dt><dd>{guestCountError ? '—' : `${guestCount} người`}</dd></div>
          <div><dt>Sức chứa</dt><dd>{roomCapacityLabel}</dd></div>
           <div><dt>Phòng</dt><dd>Chọn khi check-in</dd></div>
          <div><dt>Hạng phòng</dt><dd>{selectedType?.name || '—'}</dd></div>
          <div><dt>Gói</dt><dd>{form.pricingMode === 'COMBO' ? selectedCombo?.name || 'Chưa chọn combo' : `Tính giờ · ${form.durationHours} giờ`}</dd></div>
        </dl>
        <div className="booking-summary-separator" />
        <div className="booking-summary-money"><span>Giá dự kiến</span><strong>{formatVnd(estimatedAmount)}</strong></div>
        <div className="booking-summary-money booking-deposit-money"><span>Tiền cọc đã nhận</span><strong>{form.depositEnabled ? `−${formatVnd(depositAmount)}` : formatVnd(0)}</strong></div>
        <div className="booking-summary-total"><strong>Còn lại sau khi thu cọc</strong><b>{formatVnd(Math.max(estimatedAmount - depositAmount, 0))}</b></div>
        <button className="booking-button booking-button-primary booking-submit-button" type="submit" disabled={submitting || !bookingReady}>{submitting ? 'Đang tạo booking…' : 'Tạo booking'}</button>
        <button className="booking-summary-cancel" type="button" onClick={cancelDraft}>Hủy</button>
      </aside>
    </form>}
  </div>;
}
