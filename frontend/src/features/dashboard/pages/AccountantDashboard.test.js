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
jest.mock('../../auth/services/authApi', () => ({ authApi: { me: jest.fn() } }));
jest.mock('../../booking/pages/BookingManagementPage', () => ({ AppShell: ({ children }) => children }));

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

test.each([
  ['HEAD_OFFICE_MANAGER', true, ['Thu chi', 'Doanh thu', 'Chi phí', 'So sánh cơ sở']],
  ['ACCOUNTANT', false, ['Thu chi', 'Doanh thu', 'Chi phí', 'Phương thức thanh toán', 'So sánh cơ sở']],
])('shows the report views available to %s', async (role, reportsOnly, expectedViews) => {
  authApi.me.mockResolvedValue({ id: 'report-user', role });
  mockUseSearchParams.mockReturnValue([new URLSearchParams('month=2024-11'), jest.fn()]);
  api.get.mockImplementation(async (path) => ({
    data: ['/accounting/transactions', '/accounting/financial-periods'].includes(path) ? [] : {},
  }));

  render(<AccountantFinancePage reportsOnly={reportsOnly} />);
  const views = within(await screen.findByRole('navigation', { name: 'Loại báo cáo' }));
  expect(views.getAllByRole('button').map((button) => button.textContent)).toEqual(expectedViews);
  expect(views.getByRole('button', { name: 'Thu chi', pressed: true })).toBeInTheDocument();
  fireEvent.click(views.getByRole('button', { name: 'So sánh cơ sở' }));
  expect(screen.getByRole('heading', { name: 'So sánh các cơ sở' })).toBeInTheDocument();
  if (!reportsOnly) {
    fireEvent.click(views.getByRole('button', { name: 'Phương thức thanh toán' }));
    expect(screen.getByRole('heading', { name: 'Khoản thu theo phương thức thanh toán' })).toBeInTheDocument();
  }
  await waitFor(() => expect(screen.queryByText('Đang tải báo cáo…')).not.toBeInTheDocument());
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
