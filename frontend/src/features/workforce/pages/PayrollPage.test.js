import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import PayrollPage from './PayrollPage';
import { financeApi } from '../../finance/services/financeApi';

jest.mock('react-router-dom', () => ({ useSearchParams: () => [new URLSearchParams('month=2026-11')] }));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: () => ({ form: 'Lỗi tải dữ liệu' }) }));
jest.mock('../../finance/services/financeApi', () => ({
  financeApi: { get: jest.fn(), post: jest.fn(), download: jest.fn(), downloadPost: jest.fn() },
  vnd: (value) => `${value}đ`,
  today: () => '2026-12-05',
}));

const rows = Array.from({ length: 20 }, (_, index) => ({
  id: `entry-${index + 1}`, employee_id: `employee-${index + 1}`, code: `NV${index + 1}`, name: `Nhân viên ${index + 1}`,
  submitted_branch_id: 'branch-1', submitted_branch_name: 'Cơ sở A',
  gross_amount: 490000, deduction_amount: 0, advances: 0, net_amount: 490000, paid: false,
  bank_name_snapshot: 'MB', bank_account_snapshot: '00123456', bank_holder_snapshot: 'NHAN VIEN',
}));

beforeEach(() => {
  jest.clearAllMocks();
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
  Object.defineProperty(window, 'crypto', { configurable: true, value: { randomUUID: () => 'payroll-request-001' } });
  financeApi.get.mockImplementation((path) => {
    if (path.endsWith('/options')) return Promise.resolve({ employees: [], branches: [{ id: 'branch-1', name: 'Cơ sở A' }] });
    if (path.endsWith('/payment-history')) return Promise.resolve([]);
    return Promise.resolve({ status: 'CONFIRMED', version: 1, advances: [], rows });
  });
  financeApi.post.mockResolvedValue({});
  financeApi.downloadPost.mockResolvedValue(undefined);
});

test('shows the salary metrics before filters and applies search to those figures', async () => {
  render(<PayrollPage />);
  const summary = screen.getByText('Còn phải trả').parentElement;
  await within(summary).findByText('9800000đ');
  const month = screen.getByLabelText('Tháng lương');
  expect(summary.compareDocumentPosition(month) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  expect(screen.queryByLabelText('Ngân hàng nhận')).not.toBeInTheDocument();

  fireEvent.change(screen.getByLabelText('Tìm nhân viên'), { target: { value: 'Không khớp' } });
  expect(within(summary).getByText('0đ')).toBeInTheDocument();
});

test('selects all twenty employees across pages, exports the same recipients and records a bank batch once', async () => {
  render(<PayrollPage />);
  await screen.findByRole('option', { name: 'Cơ sở A' });
  fireEvent.change(screen.getByLabelText('Cơ sở'), { target: { value: 'branch-1' } });

  const register = within(screen.getByRole('region', { name: 'Bảng lương chi tiết' }));
  expect(register.getAllByRole('checkbox')).toHaveLength(10);
  fireEvent.click(screen.getByRole('button', { name: 'Chọn tất cả 20 nhân viên' }));
  fireEvent.click(screen.getByRole('button', { name: /Phân trang lương nhân viên: trang sau/ }));
  expect(register.getByRole('checkbox', { name: 'Chọn Nhân viên 20' })).toBeChecked();
  expect(screen.getByText('Đã chọn 20 nhân viên · 9800000đ')).toBeInTheDocument();
  fireEvent.click(register.getByRole('checkbox', { name: 'Chọn Nhân viên 20' }));
  expect(screen.getByText('Đã chọn 19 nhân viên · 9310000đ')).toBeInTheDocument();
  fireEvent.click(register.getByRole('checkbox', { name: 'Chọn Nhân viên 20' }));

  const selection = { version: 1, branchId: 'branch-1', employeeIds: rows.map((row) => row.employee_id) };
  fireEvent.click(screen.getByRole('button', { name: 'Lập lô chuyển khoản' }));
  const dialog = within(screen.getByRole('dialog', { name: 'Lô chuyển khoản lương' }));
  fireEvent.click(dialog.getByRole('button', { name: 'Tải Excel người nhận' }));
  await waitFor(() => expect(financeApi.downloadPost).toHaveBeenCalledWith(
    '/accounting/payroll/2026-11/payment-batches/export', selection, 'Danh-sach-chuyen-luong-2026-11.xlsx'));
  await dialog.findByRole('button', { name: 'Tải Excel người nhận' });

  expect(dialog.queryByLabelText('Ngân hàng chuyển')).not.toBeInTheDocument();
  expect(dialog.queryByLabelText('Mã giao dịch lô')).not.toBeInTheDocument();
  const proof = new File(['%PDF-1.7'], 'bang-ke.pdf', { type: 'application/pdf' });
  fireEvent.change(dialog.getByLabelText('Chứng từ chuyển khoản'), { target: { files: [proof] } });
  expect(dialog.getByRole('button', { name: 'Ghi nhận 20 nhân viên' })).toBeDisabled();
  fireEvent.click(dialog.getByRole('checkbox', { name: /Tôi đã đối chiếu/ }));
  fireEvent.click(dialog.getByRole('button', { name: 'Ghi nhận 20 nhân viên' }));

  await waitFor(() => expect(financeApi.post).toHaveBeenCalledWith(
    '/accounting/payroll/2026-11/payment-batches', expect.any(FormData)));
  const [, body] = financeApi.post.mock.calls[0];
  expect(body.get('proof')).toBe(proof);
  const command = await new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => resolve(JSON.parse(reader.result));
    reader.readAsText(body.get('command'));
  });
  expect(command).toEqual({ requestId: 'payroll-request-001', selection, paymentDate: '2026-12-05' });
  await screen.findByRole('heading', { name: 'Lịch sử thanh toán lương' });
  expect(screen.getByLabelText('Tháng thanh toán')).toHaveValue('2026-12');
  expect(financeApi.get).toHaveBeenCalledWith('/accounting/payroll/payment-history', { month: '2026-12', branchId: 'branch-1' });
  expect(financeApi.post).toHaveBeenCalledTimes(1);
});

test('groups batch history while keeping legacy results visible in the payment month', async () => {
  const batch = {
    batch_id: 'batch-1', payment_date: '2026-12-04', payroll_month: '2026-11', branch_name: 'Cơ sở A',
    external_reference: 'LOT-01', bank_name: 'MB', status: 'PAID', recorded_by: 'ketoan',
  };
  financeApi.get.mockImplementation((path) => path.endsWith('/payment-history') ? Promise.resolve([
    { ...batch, id: 'p1', employee_name: 'Nhân viên 1', amount: 490000 },
    { ...batch, id: 'p2', employee_name: 'Nhân viên 2', amount: 490000 },
    { ...batch, id: 'p3', batch_id: null, external_reference: 'LEGACY', status: 'FAILED', amount: 80000 },
    { ...batch, id: 'p4', batch_id: 'batch-2', external_reference: null, bank_name: null,
      batch_evidence_name: 'bang-ke.pdf', employee_name: 'Nhân viên 4', amount: 200000 },
  ]) : Promise.resolve({ rows: [], branches: [] }));

  render(<PayrollPage />);
  fireEvent.click(screen.getByRole('button', { name: 'Lịch sử thanh toán' }));
  const history = within(screen.getByRole('region', { name: 'Lịch sử thanh toán lương' }));
  await history.findByText('LOT-01');
  expect(history.getByText('LEGACY')).toBeInTheDocument();
  expect(history.getByText('MB · 2 người')).toBeInTheDocument();
  expect(history.getAllByRole('row')).toHaveLength(4);
  fireEvent.click(within(history.getByText('LOT-01').closest('tr')).getByRole('button', { name: 'Chi tiết' }));
  const detail = within(screen.getByRole('dialog', { name: 'Chi tiết lô chuyển khoản' }));
  expect(detail.getByText('Nhân viên 2')).toBeInTheDocument();
  fireEvent.click(detail.getByRole('button', { name: 'Đóng' }));
  fireEvent.click(within(history.getByText('bang-ke.pdf').closest('tr')).getByRole('button', { name: 'Chi tiết' }));
  fireEvent.click(screen.getByRole('button', { name: 'Tải chứng từ lô' }));
  expect(financeApi.download).toHaveBeenCalledWith('/accounting/payroll/payment-batches/batch-2/evidence', 'bang-ke.pdf');
});

test('scopes payment selection and export to the current branch and month', async () => {
  const branch = { id: 'hk & 1', name: 'Hoa Bằng' };
  financeApi.get.mockImplementation((path) => Promise.resolve(path.endsWith('/options')
    ? { employees: [], branches: [branch] }
    : {
      status: 'DRAFT', version: 3, rows: [
        { ...rows[0], submitted_branch_id: 'elsewhere', components: [{ branch_id: branch.id }] },
        { ...rows[1], submitted_branch_id: branch.id, bank_account_snapshot: '' },
        { ...rows[2], submitted_branch_id: branch.id, paid: true },
        { ...rows[3], submitted_branch_id: branch.id, net_amount: 0 },
        { ...rows[4], submitted_branch_id: null },
      ],
    }));
  financeApi.download.mockRejectedValueOnce(new Error('temporary export failure')).mockResolvedValueOnce(undefined);
  render(<PayrollPage />);
  await screen.findByRole('option', { name: branch.name });
  fireEvent.change(screen.getByLabelText('Cơ sở'), { target: { value: branch.id } });
  expect(screen.queryByText('Nhân viên 5')).not.toBeInTheDocument();
  expect(screen.getByText('1 nhân viên thiếu tài khoản nhận')).toBeInTheDocument();
  expect(screen.getByRole('checkbox', { name: 'Chọn Nhân viên 2' })).toBeDisabled();
  expect(screen.getByRole('checkbox', { name: 'Chọn Nhân viên 3' })).toBeDisabled();
  expect(screen.getByText('Không còn phải trả')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Chọn tất cả 1 nhân viên' }));
  fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'paid' } });
  expect(screen.getByText('Đã chọn 1 nhân viên · 490000đ')).toBeInTheDocument();
  expect(screen.queryByText('Nhân viên 1')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Xóa lựa chọn' }));
  expect(screen.getByRole('button', { name: 'Lập lô chuyển khoản' })).toBeDisabled();
  const exportButton = screen.getByRole('button', { name: 'Xuất bảng lương' });
  fireEvent.click(exportButton);
  expect(await screen.findByRole('alert')).toHaveTextContent('Không thể xuất bảng lương');
  fireEvent.click(exportButton);
  await waitFor(() => expect(exportButton).toBeEnabled());
  expect(financeApi.download).toHaveBeenLastCalledWith(
    '/accounting/payroll/2026-11/export?branchId=hk%20%26%201', 'Bang-luong-2026-11.xlsx');
  fireEvent.change(screen.getByLabelText('Tháng lương'), { target: { value: '2026-10' } });
  await waitFor(() => expect(financeApi.get).toHaveBeenCalledWith('/accounting/payroll/2026-10'));
  await screen.findByText('Nhân viên 3');
});

test('recovers history after a failed load and shows individual evidence errors', async () => {
  const payment = {
    id: 'receipt-1', payment_date: '2026-12-04', payroll_month: '2026-11',
    employee_code: 'NV12', employee_name: 'Nguyễn Hà', evidence_name: 'bien-nhan.pdf',
    status: 'FAILED', amount: 160000, failure_reason: 'Tài khoản đã đóng', recorded_by: 'ketoan',
  };
  financeApi.get.mockImplementation((path, params) => {
    if (path.endsWith('/options')) return Promise.resolve({ branches: [{ id: 'a', name: 'Cơ sở A' }] });
    if (!path.endsWith('/payment-history')) return Promise.resolve({ rows: [] });
    if (params.branchId) return Promise.resolve([]);
    return params.month === '2026-11' ? Promise.resolve([payment]) : Promise.reject(new Error('offline'));
  });
  financeApi.download.mockRejectedValueOnce(new Error('offline'));
  render(<PayrollPage />);
  await screen.findByRole('option', { name: 'Cơ sở A' });
  fireEvent.click(screen.getByRole('button', { name: 'Lịch sử thanh toán' }));
  const history = within(screen.getByRole('region', { name: 'Lịch sử thanh toán lương' }));
  expect(await history.findByRole('alert')).toHaveTextContent('Lỗi tải dữ liệu');
  fireEvent.change(history.getByLabelText('Tháng thanh toán'), { target: { value: '2026-11' } });
  await history.findByText('Nguyễn Hà');
  fireEvent.change(history.getByRole('searchbox'), { target: { value: 'nguyen ha' } });
  fireEvent.click(history.getByRole('button', { name: 'Chi tiết' }));
  const detail = within(screen.getByRole('dialog', { name: 'Chi tiết thanh toán lương' }));
  expect(detail.getByText('Tài khoản đã đóng')).toBeInTheDocument();
  fireEvent.click(detail.getByRole('button', { name: 'Tải chứng từ' }));
  expect(await detail.findByRole('alert')).toHaveTextContent('Không tải được chứng từ trả lương');
  expect(financeApi.download).toHaveBeenLastCalledWith('/accounting/payroll/payments/receipt-1/evidence', 'bien-nhan.pdf');
  fireEvent.click(detail.getByRole('button', { name: 'Đóng' }));
  fireEvent.change(history.getByRole('searchbox'), { target: { value: 'khác' } });
  expect(history.getByText('Không tìm thấy giao dịch phù hợp.')).toBeInTheDocument();
  fireEvent.change(history.getByLabelText('Cơ sở'), { target: { value: 'a' } });
  expect(await history.findByText('Chưa có thanh toán lương trong phạm vi này.')).toBeInTheDocument();
});

test('shows pending branch work, advances and itemized pay without duplicating settled payments', async () => {
  financeApi.get.mockImplementation((path) => Promise.resolve(path.endsWith('/options')
    ? { employees: [], branches: [{ id: 'branch-1', name: 'Cơ sở A' }] }
    : {
      status: 'CONFIRMED', version: 1,
      pendingBranches: [{ code: 'NV2', name: 'Nhân viên 2', branch_id: 'branch-1', branch_name: 'Cơ sở A' }],
      advances: [{ id: 'advance', code: 'NV1', name: 'Nhân viên 1', amount: 150000, status: 'PAID', branch_id: 'branch-1' }],
      rows: [{
        ...rows[0], paid: true, advances: 150000,
        components: [
          { kind: 'BASE', amount: 600000, branch_name: 'Cơ sở A' },
          { kind: 'ADDITION', reason: 'Sửa hệ thống cuối ca', amount: 40000 },
        ],
        payments: [{ id: 'payroll-proof', status: 'PAID', amount: 490000, evidence_name: 'da-chi.pdf',
          payment_date: '2026-12-03', external_reference: 'GD0002' }],
      }],
    }));
  financeApi.download.mockRejectedValueOnce(new Error('temporary evidence failure')).mockResolvedValueOnce();
  render(<PayrollPage />);
  const pending = await screen.findByText('Chờ cơ sở chốt đủ (1)');
  fireEvent.click(pending);
  expect(screen.getByText('NV2 · Nhân viên 2 — Cơ sở A đã gửi')).toBeInTheDocument();
  fireEvent.click(screen.getByText('Lịch sử ứng lương (1)'));
  expect(screen.getByText('150000đ')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Chi tiết' }));
  const detail = within(screen.getByRole('dialog', { name: 'Chi tiết lương' }));
  expect(detail.getByText('Tiền công theo ca')).toBeInTheDocument();
  expect(detail.getByText('Sửa hệ thống cuối ca')).toBeInTheDocument();
  expect(detail.getByText('GD0002')).toBeInTheDocument();
  expect(detail.queryByRole('button', { name: 'Ghi nhận kết quả từng người' })).not.toBeInTheDocument();
  const proof = detail.getByRole('button', { name: 'Tải chứng từ' });
  fireEvent.click(proof);
  expect(await detail.findByRole('alert')).toHaveTextContent('Không tải được chứng từ trả lương');
  fireEvent.click(proof);
  await waitFor(() => expect(detail.queryByRole('alert')).not.toBeInTheDocument());
  expect(financeApi.download).toHaveBeenLastCalledWith('/accounting/payroll/payments/payroll-proof/evidence', 'da-chi.pdf');
});
