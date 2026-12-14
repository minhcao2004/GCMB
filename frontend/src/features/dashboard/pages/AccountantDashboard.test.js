import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import api from '../../../api/client';
import { clearStale } from '../../../shared/utils/staleCache';
import { authApi } from '../../auth/services/authApi';
import AccountantDashboard from './AccountantDashboard';
import AccountantFinancePage from './AccountantFinancePage';

const mockNavigate = jest.fn();
const mockUseSearchParams = jest.fn();
jest.mock('react-router-dom', () => ({ useNavigate: () => mockNavigate, useSearchParams: () => mockUseSearchParams(), Link: ({ to, children }) => <a href={to}>{children}</a> }));
jest.mock('../../../api/client', () => ({ get: jest.fn(), post: jest.fn() }));
jest.mock('../../auth/services/authApi', () => ({ authApi: { me: jest.fn(), logout: jest.fn() } }));
jest.mock('../../booking/pages/BookingManagementPage', () => ({
  AppShell: ({ children, onLogout }) => <>{onLogout && <button onClick={onLogout}>Đăng xuất</button>}{children}</>,
}));

const cashFlow = {
  current: { income: 1200, expense: 400, net: 800 }, previous: { income: 1000, expense: 500, net: 500 },
  comparisonFrom: '2026-10-01', comparisonTo: '2026-10-26',
  branches: [{ id: 'a', name: 'Cơ sở A' }],
  rows: [{ id: 'expense-1', cashDate: '2026-11-26', kind: 'SALARY', amount: -400 }],
};

const reports = (path) => ({ data: path.endsWith('/cash-flow') ? cashFlow
  : path.endsWith('/unreconciled-count') ? { count: 2 } : { items: [] } });

beforeEach(() => {
  clearStale();
  jest.clearAllMocks();
  authApi.me.mockResolvedValue({ id: 'accountant-a', role: 'ACCOUNTANT' });
  api.get.mockImplementation(async (path) => reports(path));
});

test('compares all three cash figures and reloads the selected calendar scope', async () => {
  render(<AccountantDashboard/>);
  const metrics = within(screen.getByRole('region', { name: 'Chỉ số tài chính' }));
  await metrics.findByText('+20%');
  expect(metrics.getByText('−20%')).toBeInTheDocument();
  expect(metrics.getByText('+60%')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Cơ cấu khoản chi' })).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Thu theo phương thức' })).not.toBeInTheDocument();
  expect(screen.getByText('Lương và ứng lương')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Loại kỳ tổng quan tài chính'), { target: { value: 'DAY' } });
  fireEvent.change(screen.getByLabelText('Ngày tổng quan tài chính'), { target: { value: '2026-11-26' } });
  fireEvent.change(screen.getByLabelText('Cơ sở'), { target: { value: 'a' } });
  await waitFor(() => expect(api.get).toHaveBeenCalledWith('/accounting/reports/cash-flow', {
    params: { from: '2026-11-26', to: '2026-11-26', branchId: 'a', compare: 'previous-day' },
  }));
});

test('keeps the previous cash figures visible when a background refresh fails', async () => {
  const firstVisit = render(<AccountantDashboard/>);
  await screen.findByText('+20%');
  firstVisit.unmount();

  let failRefresh;
  api.get.mockImplementation((path) => path.endsWith('/cash-flow')
    ? new Promise((_resolve, reject) => { failRefresh = reject; }) : Promise.resolve(reports(path)));

  render(<AccountantDashboard/>);
  await screen.findByText('+20%');
  expect(failRefresh).toBeDefined();
  failRefresh(new Error('Network error'));

  expect(await screen.findByRole('alert')).toHaveTextContent('Một số số liệu đang hiển thị từ lần tải trước');
  expect(screen.getByText('+20%')).toBeInTheDocument();
});

test('scopes refund work and the reconciliation link to the chosen report dates and branch', async () => {
  const dates = ['2026-11-12', '2026-11-14', '2026-11-16', '2026-11-18', '2026-11-20', '2026-11-22'];
  const rows = dates.map((cashDate, index) => ({
    id: `transaction-${index}`, cashDate, occurredAt: cashDate + 'T07:00:00Z', branchId: 'a', branchName: 'Cơ sở A',
    kind: index < 4 ? 'PAYMENT' : 'UNKNOWN', amount: index < 4 ? 200 : -250, method: index < 2 ? 'CASH' : null,
    sourceSystem: ['SYNTHETIC_DEMO', 'OPERATIONAL', 'IMPORTED', null][index % 4],
  }));
  api.get.mockImplementation(async (path) => ({ data: path.endsWith('/cash-flow')
    ? { ...cashFlow, current: { income: 800, expense: 900, net: -100 }, rows }
    : path.endsWith('/unreconciled-count') ? { count: 3 } : { items: [
      { status: 'REQUESTED', branchId: 'a', requestedAt: '2026-11-16', amount: 500 },
      { status: 'PROCESSING', branchName: 'Cơ sở A', requestedAt: '2026-11-17', refundAmount: 200 },
      { status: 'APPROVED', branchId: 'b', requestedAt: '2026-11-17', amount: 999 },
      { status: 'REJECTED', branchId: 'a', requestedAt: '2026-11-18', amount: 100 },
    ] } }));
  render(<AccountantDashboard />);
  fireEvent.change(screen.getByLabelText('Loại kỳ tổng quan tài chính'), { target: { value: 'YEAR' } });
  fireEvent.change(screen.getByLabelText('Năm tổng quan tài chính'), { target: { value: '2026' } });
  const branch = screen.getByLabelText('Cơ sở');
  await within(branch).findByRole('option', { name: 'Cơ sở A' });
  fireEvent.change(branch, { target: { value: 'a' } });
  fireEvent.change(screen.getByLabelText('Từ ngày'), { target: { value: '2026-11-10' } });
  fireEvent.change(screen.getByLabelText('Đến ngày'), { target: { value: '2026-11-25' } });
  await waitFor(() => expect(api.get).toHaveBeenCalledWith('/accounting/reports/cash-flow', {
    params: { from: '2026-11-10', to: '2026-11-25', branchId: 'a', compare: 'previous-year' },
  }));
  expect(await screen.findByText('2 yêu cầu')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: /Đối soát chốt quỹ/ })).toHaveAttribute('href',
    '/ke-toan/chot-quy?from=2026-11-10&to=2026-11-25&status=UNRECONCILED&branchId=a');
  expect(await screen.findByRole('img', { name: /Biểu đồ tiền thực thu/ })).toHaveTextContent('11/2026');
  expect(screen.getByText('Chi khác')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: /Phân trang giao dịch gần đây: trang sau/ }));
  expect(screen.getByText('Dữ liệu mô phỏng')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Ngày giao dịch'), { target: { value: '2026-11-19' } });
  expect(screen.getByText('Không có giao dịch trong ngày và kỳ đã chọn.')).toBeInTheDocument();
});

test('shows independent reconciliation and refund errors and retries logout', async () => {
  api.get.mockImplementation(async (path) => {
    if (path.endsWith('/cash-flow')) return reports(path);
    throw new Error('Unavailable');
  });
  authApi.logout.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({});
  render(<AccountantDashboard />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được số phiếu chốt quỹ');
  expect(screen.getByText('Chưa tải được yêu cầu')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Tải lại' }));
  await waitFor(() => expect(api.get.mock.calls.filter(([path]) => path.endsWith('/cash-flow'))).toHaveLength(2));
  fireEvent.click(screen.getByRole('button', { name: 'Đăng xuất' }));
  await waitFor(() => expect(authApi.logout).toHaveBeenCalledTimes(1));
  fireEvent.click(screen.getByRole('button', { name: 'Đăng xuất' }));
  await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith('/dang-nhap', { replace: true }));
});

test.each([
  [{ role: 'RECEPTIONIST', destination: '/le-tan' }, '/le-tan'],
  [null, '/dang-nhap'],
])('redirects users who cannot load an accounting identity', async (identity, destination) => {
  if (identity) authApi.me.mockResolvedValueOnce(identity);
  else authApi.me.mockRejectedValueOnce(new Error('session expired'));
  render(<AccountantDashboard />);
  await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith(destination, { replace: true }));
  expect(api.get).not.toHaveBeenCalled();
});

test('reopens a locked month from the period list and opens transactions for that month', async () => {
  const oldMonth = '2024-08';
  const selectedMonth = '2024-11';
  const initialParams = new URLSearchParams(`tab=periods&month=${selectedMonth}`);
  const setParams = jest.fn((params) => mockUseSearchParams.mockReturnValue([params, setParams]));
  mockUseSearchParams.mockReturnValue([initialParams, setParams]);
  const { showModal, close } = HTMLDialogElement.prototype;
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () { this.open = false; };
  let status = 'CLOSED';
  api.get.mockImplementation(async (path) => ({ data: path === '/accounting/financial-periods'
    ? [{ id: 'old', month: `${oldMonth}-01`, status }]
    : path.endsWith('/readiness') ? { status: path.includes(oldMonth) ? status : 'OPEN', checks: [] }
      : path === '/auth/csrf' ? { headerName: 'X-Test-CSRF', token: 'token' }
        : path === '/accounting/reports/monthly' ? { results: [] } : [] }));
  api.post.mockImplementation(async () => { status = 'OPEN'; });

  try {
    render(<AccountantFinancePage />);
    const periods = await screen.findByRole('table', { name: 'Danh sách kỳ tài chính' });
    fireEvent.click(within(periods).getByRole('button', { name: 'Mở lại kỳ' }));
    expect(screen.getByRole('dialog')).toHaveTextContent('08/2024');
    fireEvent.change(screen.getByLabelText(/Lý do mở lại kỳ/), { target: { value: 'Điều chỉnh khoản ghi thiếu' } });
    fireEvent.submit(screen.getByRole('dialog').querySelector('form'));
    expect(await screen.findByText('Đã mở lại kỳ 08/2024.')).toBeInTheDocument();
    expect(api.post).toHaveBeenCalledWith(`/accounting/financial-periods/${oldMonth}/reopen`,
      { confirmed: true, reason: 'Điều chỉnh khoản ghi thiếu' }, { headers: { 'X-Test-CSRF': 'token' } });

    fireEvent.click(await screen.findByRole('button', { name: 'Xem giao dịch kỳ này' }));
    await waitFor(() => expect(api.get).toHaveBeenCalledWith('/accounting/transactions', expect.objectContaining({ params: expect.objectContaining({ month: oldMonth }) })));
  } finally {
    HTMLDialogElement.prototype.showModal = showModal;
    HTMLDialogElement.prototype.close = close;
  }
});
