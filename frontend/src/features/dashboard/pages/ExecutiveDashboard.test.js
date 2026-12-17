import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import api from '../../../api/client';
import { financeApi } from '../../finance/services/financeApi';
import ExecutiveDashboard from './ExecutiveDashboard';

jest.mock('../../../api/client', () => ({ get: jest.fn() }));
jest.mock('../../finance/services/financeApi', () => ({
  financeApi: { financialOverview: jest.fn(), exportFinancialOverview: jest.fn() },
}));
jest.mock('../components/CustomerSourcesChart', () => () => null);
jest.mock('../components/OperationalAlerts', () => () => null);
jest.mock('../../../shared/utils/staleCache', () => ({
  staleKey: (...args) => JSON.stringify(args), readStale: jest.fn(), writeStale: jest.fn(),
}));
jest.mock('recharts', () => ({
  ResponsiveContainer: ({ children }) => children,
  LineChart: ({ children }) => children,
  CartesianGrid: () => null, Line: () => null, XAxis: () => null, YAxis: () => null,
  Tooltip: ({ content }) => require('react').cloneElement(content, {
    active: true, label: '01/12', payload: [{ dataKey: 'revenue', name: 'Doanh thu', value: 1000 }],
  }),
}));

const alpha = { id: 'a', code: 'HB', name: 'Hoa Bằng' };
const beta = { id: 'b', code: 'TX', name: 'Thanh Xuân' };
const branchOptions = [alpha, beta];
const operations = {
  totals: { occupancyRate: 62.5, bookingCount: 12 },
  results: [{ ...alpha, occupancyRate: 72, bookingCount: 9 }, { ...beta, bookingCount: 3 }],
  hourlyOccupancy: [{ weekday: 1, hour: 8, occupied_room_hours: 2 }, { weekday: 1, hour: 9, occupied_room_hours: 3 }],
  roomTypePerformance: [{ name: 'Phòng Queen', count: 9, revenue: 1200000 }],
};
const overview = {
  branchOptions,
  branches: [{ ...alpha, revenue: 1200000, expenses: 1400000, profit: -200000, margin: -16 },
    { ...beta, revenue: 1200000, expenses: 600000, profit: 600000, margin: 50 }],
  totals: { revenue: 2400000, expenses: 2900000, profit: -500000, margin: -20 },
  changes: { revenue: -23, profit: -50, expenses: 5 },
  comparisonFrom: '2026-11-01', comparisonTo: '2026-11-30',
  series: [{ label: '01/12', revenue: 1000, expenses: 1500, profit: -500 }],
};

beforeAll(() => { HTMLElement.prototype.scrollIntoView = jest.fn(); });
beforeEach(() => {
  jest.resetAllMocks();
  HTMLElement.prototype.scrollIntoView = jest.fn();
  financeApi.financialOverview.mockResolvedValue(overview);
  api.get.mockImplementation((path) => {
    if (path === '/head-office/dashboard') return Promise.resolve({ data: operations });
    if (path === '/head-office/finance/requests/pending') return Promise.resolve({ data: [
      { id: 'open', branch_id: 'a', branch_name: 'Hoa Bằng', description: 'Sửa thiết bị', amount: 1000, status: 'WAITING_HEAD_OFFICE' },
      { id: 'paid', branch_id: 'b', description: 'Đã thanh toán', status: 'PAID' },
    ] });
    return Promise.resolve({ data: { revenueMix: [{ label: 'Tiền mặt', value: 1000 }, { label: 'Chuyển khoản', value: 3000 }, { label: 'Cọc', value: 0 }] } });
  });
});

test('combines finance, operations and pending requests on the executive dashboard', async () => {
  const navigate = jest.fn();
  const openAlert = jest.fn();
  render(<ExecutiveDashboard user={{ id: 'executive' }} onNavigate={navigate} onAlertNavigate={openAlert} />);

  expect(await screen.findByText(/Lợi nhuận âm/)).toBeInTheDocument();
  expect(screen.getByText(/Doanh thu giảm 23%/)).toBeInTheDocument();
  expect(screen.getByText('62,5%')).toBeInTheDocument();
  expect(screen.getByText('Phòng Queen')).toBeInTheDocument();
  const heatmap = within(screen.getByRole('region', { name: 'Lượt sử dụng phòng theo khung giờ' }));
  expect(heatmap.getByRole('cell', { name: '5' })).toHaveAttribute('data-level', '4');
  expect(await screen.findByText('75%')).toBeInTheDocument();
  expect(screen.queryByText('Cọc', { exact: true })).not.toBeInTheDocument();
  expect(screen.queryByText('Đã thanh toán')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Mở phê duyệt đề nghị open' }));
  expect(navigate).toHaveBeenCalledTimes(1);
  fireEvent.click(screen.getAllByRole('button', { name: /Xem chi tiết/ })[0]);
  expect(openAlert).toHaveBeenCalledWith(expect.objectContaining({ id: 'finance-profit-loss', level: 'critical' }));
  fireEvent.click(screen.getByRole('checkbox', { name: 'So sánh kỳ trước' }));
  expect(within(screen.getByRole('list', { name: 'Chú giải biểu đồ' })).getByText('Lợi nhuận kỳ trước')).toBeInTheDocument();
});

test('searches and ranks branches, then requests a branch-scoped period and CSV', async () => {
  financeApi.exportFinancialOverview.mockRejectedValueOnce(new Error('offline'));
  render(<ExecutiveDashboard />);
  await screen.findByText(/Lợi nhuận âm/);
  fireEvent.change(screen.getByRole('searchbox', { name: 'Tìm cơ sở' }), { target: { value: 'hoa bang' } });
  expect(screen.getByRole('row', { name: /Hoa Bằng/ })).toBeInTheDocument();
  expect(screen.queryByRole('row', { name: /Thanh Xuân/ })).not.toBeInTheDocument();
  fireEvent.change(screen.getByRole('searchbox', { name: 'Tìm cơ sở' }), { target: { value: 'không tồn tại' } });
  expect(screen.getByText('Không tìm thấy cơ sở phù hợp.')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Chỉ số xếp hạng'), { target: { value: 'occupancy' } });
  fireEvent.click(screen.getByRole('button', { name: 'Hoa Bằng' }));
  expect(await screen.findByRole('heading', { name: 'Hoa Bằng' })).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Loại kỳ tổng quan'), { target: { value: 'YEAR' } });
  await waitFor(() => expect(financeApi.financialOverview).toHaveBeenLastCalledWith(expect.objectContaining({
    compare: 'previous-year', granularity: 'month', branchIds: ['a'],
  })));
  await waitFor(() => expect(screen.getByRole('button', { name: 'Xuất CSV' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Xuất CSV' }));
  expect(await screen.findByText(/Không xuất được báo cáo CSV/)).toBeInTheDocument();
  expect(financeApi.exportFinancialOverview).toHaveBeenCalledWith(expect.objectContaining({ format: 'csv', branchIds: ['a'] }));
});

test('handles missing operational data and unavailable approvals independently', async () => {
  financeApi.financialOverview.mockResolvedValue({ totals: { profit: 900 }, changes: { profit: -22 } });
  api.get.mockImplementation((path) => path === '/head-office/dashboard'
    ? Promise.resolve({ data: { hourlyOccupancy: [], roomTypePerformance: [] } }) : Promise.reject(new Error('offline')));
  render(<ExecutiveDashboard />);
  expect(await screen.findByText(/Lợi nhuận giảm 22%/)).toBeInTheDocument();
  expect(screen.getByText('Không tải được danh sách đề nghị chi.')).toBeInTheDocument();
  expect(screen.getByText('Chưa có dữ liệu loại phòng trong tháng.')).toBeInTheDocument();
  expect(await screen.findByText('Không tải được cơ cấu doanh thu.')).toBeInTheDocument();
});

test('shows the financial report error and disables export', async () => {
  financeApi.financialOverview.mockRejectedValue({ response: { data: { detail: 'Báo cáo không khả dụng' } } });
  render(<ExecutiveDashboard />);
  expect(await screen.findByText('Báo cáo không khả dụng')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Xuất CSV' })).toBeDisabled();
});
