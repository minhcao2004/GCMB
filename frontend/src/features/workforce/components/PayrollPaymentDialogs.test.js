import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { financeApi } from '../../finance/services/financeApi';
import { PayrollBatchDialog, PayrollResultDialog } from './PayrollPaymentDialogs';

jest.mock('../../auth/services/authApi', () => ({
  apiErrors: (error) => error.response?.data?.errors || { form: error.message },
}));
jest.mock('../../finance/services/financeApi', () => ({
  financeApi: { get: jest.fn(), post: jest.fn(), downloadPost: jest.fn() },
  vnd: (value) => `${value}đ`, today: () => '2026-12-05',
}));

const originalCrypto = Object.getOwnPropertyDescriptor(window, 'crypto');
const originalOpen = HTMLDialogElement.prototype.showModal;
const originalClose = HTMLDialogElement.prototype.close;
const requestId = 'f2bbe441-b310-4c96-aed2-36ca501de041';
const entry = {
  id: 'record-1', employee_id: 'employee-1', name: 'Nhân viên A', code: 'NV1',
  net_amount: 4200000, bank_name_snapshot: 'MB', bank_account_snapshot: '0012345', bank_holder_snapshot: 'NHAN VIEN A',
};
const employees = [{ id: 'employee-1', name: 'Nhân viên A', code: 'NV1' }];

beforeEach(() => {
  Object.defineProperty(window, 'crypto', { configurable: true, value: { randomUUID: () => requestId } });
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
});

afterEach(() => {
  if (originalCrypto) Object.defineProperty(window, 'crypto', originalCrypto);
  else delete window.crypto;
  HTMLDialogElement.prototype.showModal = originalOpen;
  HTMLDialogElement.prototype.close = originalClose;
});

function resultDialog(props = {}) {
  const onRecorded = jest.fn();
  render(<PayrollResultDialog employees={employees} month="2026-11" version={7} onClose={jest.fn()}
    onRecorded={onRecorded} {...props} />);
  return onRecorded;
}

function readCommand(form) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(JSON.parse(reader.result));
    reader.onerror = () => reject(reader.error);
    reader.readAsText(form.get('command'));
  });
}

test('loads the employee advance limit and submits a numeric amount for the selected employee', async () => {
  financeApi.get.mockResolvedValue({ earned: 800000, paidAdvances: 100000, available: 700000 });
  financeApi.post.mockResolvedValue({ message: 'Ứng lương đã lưu.' });
  const saved = resultDialog();
  const button = screen.getByRole('button', { name: 'Ghi nhận kết quả' });
  expect(button).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Nhân viên'), { target: { value: 'employee-1' } });
  expect(await screen.findByText('700000đ')).toBeInTheDocument();
  expect(financeApi.get).toHaveBeenCalledWith('/accounting/payroll/2026-11/available/employee-1');
  fireEvent.input(screen.getByLabelText('Số tiền ứng'), { target: { value: '200000' } });
  fireEvent.change(screen.getByLabelText('Kết quả thực tế'), { target: { value: 'PAID' } });
  const reference = screen.getByLabelText('Mã chứng từ / tham chiếu');
  expect(reference).toBeRequired();
  fireEvent.change(reference, { target: { value: 'UL-001' } });
  fireEvent.click(button);

  await waitFor(() => expect(saved).toHaveBeenCalledWith('Ứng lương đã lưu.'));
  expect(financeApi.post).toHaveBeenCalledWith('/accounting/payroll/2026-11/advance', {
    employeeId: 'employee-1', amount: 200000, result: 'PAID', reference: 'UL-001', requestId,
  });
});

test('shows a failed advance balance lookup and keeps submission disabled', async () => {
  financeApi.get.mockRejectedValue(new Error('Không tải được số dư ứng.'));
  resultDialog();
  fireEvent.change(screen.getByLabelText('Nhân viên'), { target: { value: 'employee-1' } });
  expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được số dư ứng.');
  expect(screen.getByRole('button', { name: 'Ghi nhận kết quả' })).toBeDisabled();
  expect(financeApi.post).not.toHaveBeenCalled();
});

test('rejects invalid proof, requires confirmation again after changes and records the individual payment', async () => {
  financeApi.post.mockResolvedValue({ outcomes: [{ message: 'Đã lưu NV1.' }] });
  const saved = resultDialog({ entry });
  expect(screen.getByText('MB · 0012345')).toBeInTheDocument();
  const proof = screen.getByLabelText(/Chứng từ \(tùy chọn\)/);
  fireEvent.change(proof, { target: { files: [new File([], 'empty.pdf')] } });
  expect(screen.getByRole('alert')).toHaveTextContent(/lớn hơn 0/);
  fireEvent.change(proof, { target: { files: [new File(['evidence'], 'invoice.exe')] } });
  expect(screen.getByRole('alert')).toHaveTextContent(/Chọn ảnh hoặc PDF/);
  const pdf = new File(['evidence'], 'bank.pdf', { type: 'application/pdf' });
  fireEvent.change(proof, { target: { files: [pdf] } });
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  const checkbox = screen.getByRole('checkbox');
  fireEvent.click(checkbox);
  fireEvent.change(screen.getByLabelText('Kết quả thực tế'), { target: { value: 'PAID' } });
  expect(checkbox).not.toBeChecked();
  expect(screen.getByLabelText('Mã chứng từ / tham chiếu')).not.toBeRequired();
  const save = screen.getByRole('button', { name: 'Ghi nhận kết quả' });
  expect(save).toBeDisabled();
  fireEvent.click(checkbox);
  fireEvent.click(save);

  await waitFor(() => expect(saved).toHaveBeenCalledWith('Đã lưu NV1.'));
  const [path, form] = financeApi.post.mock.calls[0];
  expect(path).toBe('/accounting/payroll/2026-11/payments');
  expect(form.get('proof_employee-1')).toBe(pdf);
  expect(await readCommand(form)).toEqual({
    version: 7, payments: [{ employeeId: 'employee-1', result: 'PAID', reference: '', requestId }],
  });
});

test('shows the error decoded from an Excel export response and keeps the batch open for retry', async () => {
  const errorBody = new Blob(['error'], { type: 'application/json' });
  errorBody.text = async () => '{"errors":{"form":"Bảng lương vừa thay đổi."}}';
  financeApi.downloadPost.mockRejectedValueOnce({ response: { data: errorBody } }).mockResolvedValueOnce(undefined);
  render(<PayrollBatchDialog month="2026-11" branch={{ id: 'branch-a', name: 'Cơ sở A' }}
    rows={[entry]} version={7} onClose={jest.fn()} onRecorded={jest.fn()} />);
  const download = screen.getByRole('button', { name: 'Tải Excel người nhận' });
  fireEvent.click(download);
  expect(await screen.findByRole('alert')).toHaveTextContent('Bảng lương vừa thay đổi.');
  expect(download).toBeEnabled();
  fireEvent.click(download);
  await waitFor(() => expect(download).toBeEnabled());
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(financeApi.downloadPost).toHaveBeenLastCalledWith(
    '/accounting/payroll/2026-11/payment-batches/export',
    { version: 7, branchId: 'branch-a', employeeIds: ['employee-1'] }, 'Danh-sach-chuyen-luong-2026-11.xlsx',
  );
});
