import AttachmentInput from '../../../shared/components/AttachmentInput';
import { useEffect, useState } from 'react';
import { Modal } from '../../../shared/components/Overlays';
import { PaginatedTable } from '../../../shared/components/Pagination';
import MoneyInput from '../../../shared/components/MoneyInput';
import { apiErrors } from '../../auth/services/authApi';
import { financeApi as api, today, vnd } from '../../finance/services/financeApi';

export const payrollApiPath = '/accounting/payroll';
export const paymentStatus = { PAID: 'Đã thanh toán', FAILED: 'Không thành công', PENDING: 'Chờ xác nhận' };
export const monthText = (month) => month ? String(month).slice(0, 7).split('-').reverse().join('/') : '—';
export const dateText = (date) => date ? String(date).slice(0, 10).split('-').reverse().join('/') : '—';
export const payrollError = (error) => Object.values(apiErrors(error)).join(' ') || 'Không thể hoàn tất thao tác. Vui lòng thử lại.';
export const hasBankDetails = (entry) => [entry.bank_name_snapshot, entry.bank_account_snapshot, entry.bank_holder_snapshot]
  .every((value) => Boolean(value?.trim()));
const proofAccept = 'image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf';

function validateProof(input) {
  const file = input.files?.[0] || null;
  if (file && (file.size === 0 || file.size > 20000000 ||
      !/\.(jpe?g|png|webp|heic|heif|pdf)$/i.test(file.name))) {
    input.value = '';
    return { file: null, error: 'Chọn ảnh hoặc PDF có dung lượng lớn hơn 0 và tối đa 20 MB.' };
  }
  return { file, error: '' };
}

export function PayrollBankDetails({ entry }) {
  return hasBankDetails(entry) ? <div className="accountant-payroll-bank">
    <strong>{entry.bank_name_snapshot} · {entry.bank_account_snapshot}</strong>
    <span>{entry.bank_holder_snapshot}</span>
  </div> : <span className="accountant-payroll-warning">Thiếu tài khoản nhận</span>;
}

export function PayrollBatchDialog({ month, branch, rows, version, onClose, onRecorded }) {
  const [requestId] = useState(() => window.crypto.randomUUID());
  const [paymentDate, setPaymentDate] = useState(today);
  const [proof, setProof] = useState(null);
  const [reviewed, setReviewed] = useState(false);
  const [action, setAction] = useState('');
  const [error, setError] = useState('');
  const total = rows.reduce((sum, row) => sum + Number(row.net_amount), 0);
  // [Ghi nhận kết quả trả lương cuối tháng] Dùng cùng cơ sở, phiên bản lương và danh sách ID cho xuất danh sách nhận tiền và ghi nhận lô.
  const selection = { version, branchId: branch.id, employeeIds: rows.map((row) => row.employee_id) };
  const path = `${payrollApiPath}/${month}/payment-batches`;

  // [Xuất bảng lương tháng] Xuất riêng danh sách người được chọn trong lô, kèm tài khoản nhận, số tiền và nội dung chuyển khoản.
  async function exportRecipients() {
    setAction('export');
    setError('');
    try {
      await api.downloadPost(`${path}/export`, selection, `Danh-sach-chuyen-luong-${month}.xlsx`);
    } catch (failure) {
      let detail = failure;
      if (failure.response?.data instanceof Blob) {
        try {
          detail = { ...failure, response: { ...failure.response, data: JSON.parse(await failure.response.data.text()) } };
        } catch { /* Use the standard error message. */ }
      }
      setError(payrollError(detail));
    } finally {
      setAction('');
    }
  }

  // [Ghi nhận kết quả trả lương cuối tháng] Chạy khi kế toán xác nhận đã chuyển khoản cho cả lô và có chứng từ.
  async function record(event) {
    event.preventDefault();
    if (action || !reviewed || !proof || !paymentDate) return;
    setAction('save');
    setError('');
    try {
      const form = new FormData();
      form.append('command', new Blob([JSON.stringify({ requestId, selection, paymentDate })], { type: 'application/json' }));
      form.append('proof', proof);
      // [Ghi nhận kết quả trả lương cuối tháng] Gửi multipart gồm ngày thanh toán, mã yêu cầu, lựa chọn người nhận và tệp chứng từ.
      await api.post(path, form);
      // [Ghi nhận kết quả trả lương cuối tháng] Sau khi API thành công, báo trang cha chuyển sang lịch sử và tải lại dữ liệu.
      onRecorded({ paymentDate, count: rows.length, amount: total });
    } catch (failure) {
      setError(payrollError(failure));
    } finally {
      setAction('');
    }
  }

  return <Modal open title="Lô chuyển khoản lương" className="accountant-payroll-modal"
    onClose={() => { if (!action) onClose(); }}
    footer={<>
      <button type="button" onClick={onClose} disabled={Boolean(action)}>Hủy</button>
      <button type="submit" form="payroll-batch-form" className="finance-primary"
        disabled={Boolean(action) || !reviewed || !proof || !paymentDate}>
        {action === 'save' ? 'Đang ghi nhận…' : `Ghi nhận ${rows.length} nhân viên`}
      </button>
    </>}>
    <div className="accountant-payroll-dialog-summary">
      <div><strong>{branch.name}</strong><span>Tháng lương {monthText(month)} · {rows.length} nhân viên</span></div>
      <strong className="accountant-payroll-money">{vnd(total)}</strong>
    </div>
    <div className="accountant-payroll-export-line">
      <p>Tải danh sách để lập lệnh tại ngân hàng. Đối chiếu theo mẫu của ngân hàng chuyển.</p>
      <button type="button" disabled={Boolean(action)} onClick={exportRecipients}>
        {action === 'export' ? 'Đang xuất…' : 'Tải Excel người nhận'}
      </button>
    </div>
    <div className="finance-table-wrap accountant-payroll-scroll">
      <PaginatedTable pageSize={5} paginationLabel="Phân trang người nhận trong lô">
        <thead><tr><th scope="col">Nhân viên</th><th scope="col">Tài khoản nhận</th><th scope="col" className="accountant-payroll-number">Số tiền</th></tr></thead>
        <tbody>{rows.map((row) => <tr key={row.id}>
          <td><strong>{row.name}</strong><small>{row.code}</small></td>
          <td><PayrollBankDetails entry={row}/></td><td className="accountant-payroll-number">{vnd(row.net_amount)}</td>
        </tr>)}</tbody>
      </PaginatedTable>
    </div>
    <form id="payroll-batch-form" className="accountant-payroll-dialog-form" onSubmit={record}>
      <fieldset disabled={Boolean(action)}>
        <legend>Thông tin lô đã chuyển</legend>
        <label>Ngày thanh toán<input type="date" required min="2000-01-01" max={today()} value={paymentDate}
          onChange={(event) => { setPaymentDate(event.target.value); setReviewed(false); }}/></label>
        <label><span id="payroll-batch-proof-label">Chứng từ chuyển khoản</span>
          <AttachmentInput file={proof} required accept={proofAccept} aria-labelledby="payroll-batch-proof-label"
          aria-describedby="payroll-batch-proof-hint"
          onChange={(event) => {
            const result = validateProof(event.currentTarget);
            setProof(result.file);
            setError(result.error);
            setReviewed(false);
          }}/>
          <small id="payroll-batch-proof-hint">Ảnh hoặc PDF, tối đa 20 MB.</small>
        </label>
      </fieldset>
      <label className="accountant-payroll-check"><input type="checkbox" required checked={reviewed}
        disabled={Boolean(action)} onChange={(event) => setReviewed(event.target.checked)}/>
        <span>Tôi đã đối chiếu và xác nhận ngân hàng chuyển thành công cho toàn bộ người nhận trong lô.</span>
      </label>
      {error && <p className="finance-error" role="alert">{error}</p>}
    </form>
  </Modal>;
}

function AdvanceRecipient({ recipient }) {
  return <dl className="accountant-payroll-recipient">
    {[['Ngân hàng', recipient?.bank_name], ['Số tài khoản', recipient?.bank_account], ['Chủ tài khoản', recipient?.bank_holder]]
      .map(([label, value]) => <div key={label}>
        <dt>{label}</dt>
        <dd>{value?.trim() || <span className="accountant-payroll-warning">Chưa cập nhật</span>}</dd>
      </div>)}
  </dl>;
}

export function PayrollResultDialog({ entry, employees = [], branches = [], initialBranchId = '', month, version, onClose, onRecorded }) {
  const isAdvance = !entry;
  const [branchId, setBranchId] = useState(initialBranchId);
  const candidates = branchId ? employees.filter((employee) => employee.branch_id === branchId) : employees;
  const [payment, setPayment] = useState(() => ({
    employeeId: entry?.employee_id || '', amount: '', result: 'PENDING', reference: '', requestId: window.crypto.randomUUID(),
  }));
  const [available, setAvailable] = useState(null);
  const [proof, setProof] = useState(null);
  const [reviewed, setReviewed] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const employeeBranch = candidates.find((employee) => employee.id === payment.employeeId)?.branch_id;

  function selectEmployee(employeeId) {
    setAvailable(null);
    setError('');
    setPayment({ employeeId, amount: '', result: 'PENDING', reference: '', requestId: window.crypto.randomUUID() });
  }

  useEffect(() => {
    if (!isAdvance || !payment.employeeId) return undefined;
    let active = true;
    // [Ghi nhận trả tiền ứng lương] Lấy số lương còn có thể ứng của nhân viên đang chọn và hiển thị giới hạn nhập.
    api.get(`${payrollApiPath}/${month}/available/${payment.employeeId}`)
      .then((result) => {
        if (!active) return;
        if (employeeBranch && result.recipient?.branch_id !== employeeBranch) {
          setError('Nhân viên đã đổi cơ sở. Vui lòng tải lại bảng lương.');
          return;
        }
        setAvailable(result);
      })
      .catch((failure) => { if (active) setError(payrollError(failure)); });
    return () => { active = false; };
  }, [isAdvance, month, payment.employeeId, employeeBranch]);

  function update(field, value) {
    setPayment((current) => ({ ...current, [field]: value }));
    setReviewed(false);
  }

  // Thanh toán lương từng nhân viên gửi kết quả và chứng từ qua payments. Ghi nhận ứng lương gửi qua advance.
  async function submit(event) {
    event.preventDefault();
    if (busy || (isAdvance ? !available : !reviewed)) return;
    setBusy(true);
    setError('');
    try {
      const { amount, ...result } = payment;
      // [Ghi nhận trả tiền ứng lương] Ở nhánh ứng lương, gửi số tiền đã ứng cùng kết quả và mã yêu cầu. Nhánh trả cuối tháng dùng phiên bản bảng lương.
      let body = isAdvance ? { ...result, branchId: employeeBranch, amount: Number(amount) } : { version, payments: [result] };
      // [Ghi nhận kết quả trả lương cuối tháng] Gắn chứng từ với ID nhân viên để Service biết tệp thuộc khoản chi nào.
      if (proof) {
        const form = new FormData();
        form.append('command', new Blob([JSON.stringify(body)], { type: 'application/json' }));
        form.append(`proof_${result.employeeId}`, proof);
        body = form;
      }
      // [Ghi nhận kết quả trả lương cuối tháng] Chọn API ghi nhận ứng hoặc trả lương theo loại hộp thoại, rồi đọc thông báo trả về.
      const response = await api.post(`${payrollApiPath}/${month}/${isAdvance ? 'advance' : 'payments'}`, body);
      onRecorded(response?.outcomes?.[0]?.message || response?.message || (isAdvance ? 'Đã ghi nhận ứng lương.' : 'Đã ghi nhận kết quả trả lương.'));
    } catch (failure) {
      setError(payrollError(failure));
    } finally {
      setBusy(false);
    }
  }

  return <Modal open title={isAdvance ? 'Ghi nhận ứng lương' : 'Ghi nhận kết quả từng người'} className="accountant-payroll-modal"
    onClose={() => { if (!busy) onClose(); }}
    footer={<>
      <button type="button" disabled={busy} onClick={onClose}>Hủy</button>
      <button type="submit" form="payroll-result-form" className="finance-primary"
        disabled={busy || (isAdvance ? !available : !reviewed)}>{busy ? 'Đang ghi nhận…' : 'Ghi nhận kết quả'}</button>
    </>}>
    {!isAdvance && <div className="accountant-payroll-dialog-summary">
      <div><strong>{entry.name}</strong><PayrollBankDetails entry={entry}/></div><strong>{vnd(entry.net_amount)}</strong>
    </div>}
    <form id="payroll-result-form" className="accountant-payroll-dialog-form" onSubmit={submit}>
      {isAdvance && <fieldset disabled={busy} className="accountant-payroll-advance">
        <label>Cơ sở<select value={branchId} onChange={(event) => {
          setBranchId(event.target.value);
          selectEmployee('');
        }}>
          <option value="">Tất cả cơ sở</option>
          {branches.map((branch) => <option key={branch.id} value={branch.id}>{branch.name}</option>)}
        </select></label>
        <label>Nhân viên<select required value={payment.employeeId} disabled={!candidates.length}
          onChange={(event) => selectEmployee(event.target.value)}>
          <option value="">{candidates.length ? 'Chọn nhân viên' : 'Cơ sở chưa có nhân viên'}</option>
          {candidates.map((employee) => <option key={employee.id} value={employee.id}>{employee.code} · {employee.name}</option>)}
        </select></label>
        {payment.employeeId && !error && !available && <span role="status">Đang tải thông tin nhận lương…</span>}
        {available && <AdvanceRecipient recipient={available.recipient}/>}
      </fieldset>}
      <fieldset disabled={busy}>
        {isAdvance && <label>Số tiền ứng<MoneyInput required value={payment.amount} onValueChange={(value) => update('amount', value)}/></label>}
        <label>Kết quả thực tế<select value={payment.result} onChange={(event) => update('result', event.target.value)}>
          <option value="PENDING">Chờ xác nhận</option><option value="PAID">Đã trả thành công</option><option value="FAILED">Không thành công</option>
        </select></label>
        <label>Mã chứng từ / tham chiếu<input required={payment.result === 'PAID' && !proof}
          maxLength={200} value={payment.reference} onChange={(event) => update('reference', event.target.value)}/></label>
        {!isAdvance && <label>Chứng từ (tùy chọn)<AttachmentInput file={proof} accept={proofAccept} onChange={(event) => {
          const result = validateProof(event.currentTarget);
          setProof(result.file);
          setError(result.error);
          setReviewed(false);
        }}/></label>}
      </fieldset>
      {isAdvance && available && <p className="finance-info">
        Lương tích lũy {vnd(available.earned)} · Đã ứng {vnd(available.paidAdvances)} · Còn có thể ứng <strong>{vnd(available.available)}</strong>
      </p>}
      {!isAdvance && <label className="accountant-payroll-check">
        <input type="checkbox" required checked={reviewed} disabled={busy} onChange={(event) => setReviewed(event.target.checked)}/>
        <span>Tôi xác nhận kết quả đúng với giao dịch thực tế.</span>
      </label>}
      {error && <p className="finance-error" role="alert">{error}</p>}
    </form>
  </Modal>;
}
