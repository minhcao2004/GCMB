import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import api from '../../../api/client';
import { financeApi } from '../../finance/services/financeApi';
import ExecutiveDashboard from './ExecutiveDashboard';
import ExecutiveBusinessChart from '../components/ExecutiveBusinessChart';

jest.mock('../../../api/client', () => ({ get: jest.fn() }));
jest.mock('../../finance/services/financeApi', () => ({
  financeApi: { financialOverview: jest.fn(), exportFinancialOverview: jest.fn() },
}));
jest.mock('../components/CustomerSourcesChart', () => () => null);
jest.mock('../components/OperationalAlerts', () => () => null);
jest.mock('../../../shared/utils/staleCache', () => ({
  staleKey: (...args) => JSON.stringify(args), readStale: jest.fn(), writeStale: jest.fn(),
}));
jest.mock('recharts', () => {
  const React = require('react');
  const ChartData = React.createContext([]);
  return {
    ResponsiveContainer: ({ children }) => children,
    BarChart: ({ data, children }) => <ChartData.Provider value={data}>{children}</ChartData.Provider>,
    Bar: function MockBar({ dataKey }) {
      return React.useContext(ChartData).map((row, index) => row[dataKey] == null ? null
        : <span key={index} data-testid="executive-business-bar" data-series={dataKey} data-value={row[dataKey]} />);
    },
    CartesianGrid: () => null, LabelList: () => null, ReferenceLine: () => null,
    XAxis: () => null, YAxis: () => null, Tooltip: () => null,
  };
});

const alpha = { id: 'a', code: 'HB', name: 'Hoa Bằng' };
const beta = { id: 'b', code: 'TX', name: 'Thanh Xuân' };
const branchOptions = [alpha, beta];
const operations = {
  totals: { occupancyRate: 62.5, bookingCount: 12 },
  periodTotals: { occupancyRate: 57.5, bookingCount: 11 },
  comparisonPeriodTotals: { occupancyRate: 49, bookingCount: 8 },
  results: [{ ...alpha, occupancyRate: 72, bookingCount: 9 }, { ...beta, bookingCount: 3 }],
  hourlyOccupancy: [{ weekday: 1, hour: 8, occupied_room_hours: 2 }, { weekday: 1, hour: 9, occupied_room_hours: 3 }],
  roomTypePerformance: [{ name: 'Phòng Queen', count: 9, revenue: 1200000 }],
};
const overview = {
  from: '2026-12-01', to: '2026-12-17',
  branchOptions,
  branches: [{ ...alpha, revenue: 1200000, expenses: 1400000, profit: -200000, margin: -16 },
    { ...beta, revenue: 1200000, expenses: 600000, profit: 600000, margin: 50 }],
  totals: { revenue: 2400000, expenses: 2900000, profit: -500000, margin: -20 },
  comparisonTotals: { revenue: 3000000, expenses: 2500000, profit: 500000, margin: 16.7 },
  changes: { revenue: -23, profit: -50, expenses: 5 },
  comparisonFrom: '2026-11-01', comparisonTo: '2026-11-17',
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
  expect(within(document.querySelector('.executive-kpis')).getByText('62,5%')).toBeInTheDocument();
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
  const chart = within(screen.getByRole('heading', { name: 'So sánh hiệu quả kinh doanh' }).closest('article'));
  const compare = chart.getByRole('button', { name: 'So với kỳ trước' });
  expect(compare).toHaveAttribute('aria-pressed', 'false');
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(6);
  expect(chart.queryByText('Kỳ trước', { exact: true })).not.toBeInTheDocument();
  fireEvent.click(compare);
  expect(compare).toHaveAttribute('aria-pressed', 'true');
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(12);
  expect(chart.getByText('Kỳ trước', { exact: true })).toBeInTheDocument();
  fireEvent.click(chart.getByText('Xem số liệu chi tiết'));
  const table = within(chart.getByRole('table'));
  expect(table.getAllByRole('row')).toHaveLength(7);
  const occupancy = within(table.getByRole('row', { name: /Tỷ lệ lấp đầy/ }));
  expect(occupancy.getByText('57,5%')).toBeInTheDocument();
  expect(occupancy.getByText('49%')).toBeInTheDocument();
  const bookings = within(table.getByRole('row', { name: /Lượt đặt không hủy/ }));
  expect(bookings.getByText('11 lượt')).toBeInTheDocument();
  expect(bookings.getByText('8 lượt')).toBeInTheDocument();
  const profit = within(table.getByRole('row', { name: /Lợi nhuận vận hành/ }));
  expect(profit.getByText('-500.000 ₫')).toBeInTheDocument();
  expect(profit.getByText('500.000 ₫')).toBeInTheDocument();
  const margin = within(table.getByRole('row', { name: /Biên lợi nhuận/ }));
  expect(margin.getByText('-20%')).toBeInTheDocument();
  expect(margin.getByText('16,7%')).toBeInTheDocument();
  expect(margin.getAllByRole('cell')[2]).toHaveTextContent('Giảm 36,7 điểm %');
  expect(bookings.getAllByRole('cell')[2]).toHaveTextContent('Tăng 3 lượt');
  expect(profit.getAllByRole('cell')[2]).toHaveTextContent('Giảm 1.000.000 ₫');
  fireEvent.click(compare);
  expect(compare).toHaveAttribute('aria-pressed', 'false');
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(6);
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
  expect(api.get).toHaveBeenCalledWith('/head-office/dashboard', {
    params: expect.objectContaining({ period: 'YEAR', from: expect.stringMatching(/^\d{4}-01-01$/),
      to: expect.stringMatching(/^\d{4}-\d{2}-\d{2}$/), branchId: 'a' }),
  });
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


test('keeps zero metrics visible and distinguishes missing occupancy from an actual zero', () => {
  const zeroTotals = { revenue: 0, expenses: 0, profit: 0, margin: 0 };
  const report = { ...overview, totals: zeroTotals, comparisonTotals: zeroTotals,
    periodTotals: { occupancyRate: null, bookingCount: 0 },
    comparisonPeriodTotals: { occupancyRate: 0, bookingCount: 0 } };
  const { rerender } = render(<ExecutiveBusinessChart overview={report} emptyMessage="Chưa có báo cáo" />);
  const chart = within(screen.getByRole('heading', { name: 'So sánh hiệu quả kinh doanh' }).closest('article'));
  expect(chart.queryByText('Chưa có báo cáo')).not.toBeInTheDocument();
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(5);
  expect(chart.getAllByTestId('executive-business-bar').every((bar) => bar.dataset.value === '0')).toBe(true);
  fireEvent.click(chart.getByText('Xem số liệu chi tiết'));
  let table = within(chart.getByRole('table'));
  expect(within(table.getByRole('row', { name: /Tỷ lệ lấp đầy/ })).getByRole('cell')).toHaveTextContent('—');
  expect(within(table.getByRole('row', { name: /Doanh thu vận hành/ })).getByRole('cell')).toHaveTextContent('0 ₫');
  expect(within(table.getByRole('row', { name: /Lượt đặt không hủy/ })).getByRole('cell')).toHaveTextContent('0 lượt');
  fireEvent.click(chart.getByRole('button', { name: 'So với kỳ trước' }));
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(11);
  let occupancy = within(table.getByRole('row', { name: /Tỷ lệ lấp đầy/ })).getAllByRole('cell');
  expect(occupancy[0]).toHaveTextContent('—');
  expect(occupancy[1]).toHaveTextContent('0%');
  expect(occupancy[2]).toHaveTextContent('—');
  rerender(<ExecutiveBusinessChart overview={{ ...report, periodTotals: { occupancyRate: 0, bookingCount: 0 } }} />);
  table = within(chart.getByRole('table'));
  occupancy = within(table.getByRole('row', { name: /Tỷ lệ lấp đầy/ })).getAllByRole('cell');
  expect(occupancy[0]).toHaveTextContent('0%');
  expect(occupancy[2]).toHaveTextContent('Không đổi');
  expect(occupancy[1]).toHaveTextContent('0%');
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(12);
});

test('uses legacy monthly totals only when the selected date range matches the whole month', async () => {
  const legacyOperations = {
    ...operations, periodTotals: undefined, comparisonPeriodTotals: undefined,
    previousTotals: { occupancyRate: 51, bookingCount: 8 },
  };
  api.get.mockImplementation((url) => Promise.resolve({
    data: url === '/head-office/dashboard' ? legacyOperations : [],
  }));
  financeApi.financialOverview.mockResolvedValue({
    ...overview, from: '2026-11-01', to: '2026-11-30',
    comparisonFrom: '2026-10-01', comparisonTo: '2026-10-31',
  });
  render(<ExecutiveDashboard />);
  fireEvent.change(screen.getByLabelText('Tháng tổng quan'), { target: { value: '2026-11' } });
  const chart = within(screen.getByRole('article', { name: 'So sánh hiệu quả kinh doanh' }));
  const compare = chart.getByRole('button', { name: 'So với kỳ trước' });
  await waitFor(() => expect(compare).toBeEnabled());
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(6);
  fireEvent.click(compare);
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(12);
  fireEvent.click(chart.getByText('Xem số liệu chi tiết'));
  const bookings = within(chart.getByRole('row', { name: /Lượt đặt không hủy/ }));
  expect(bookings.getByText('12 lượt')).toBeInTheDocument();
  expect(bookings.getByText('8 lượt')).toBeInTheDocument();

  fireEvent.change(screen.getByLabelText('Loại kỳ tổng quan'), { target: { value: 'YEAR' } });
  expect(await chart.findByRole('status')).toHaveTextContent('Chưa có số liệu lượt đặt và tỷ lệ lấp đầy');
  expect(chart.getAllByTestId('executive-business-bar')).toHaveLength(8);
});
