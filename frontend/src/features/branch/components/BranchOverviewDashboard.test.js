import { fireEvent, render, screen, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import api from '../../../api/client';
import BranchOverviewDashboard from './BranchOverviewDashboard';

jest.mock('../../../api/client', () => ({ get: jest.fn() }));
jest.mock('../../dashboard/components/CustomerSourcesChart', () => () => null);
jest.mock('recharts', () => ({}));

const user = { branchId: 'branch-1', branchName: 'Cơ sở A' };

test('shows five overview cards and keeps attendance in the shift panel', async () => {
  api.get.mockResolvedValueOnce({ data: {
    operations: { occupiedRooms: 2, roomCount: 6, staffPresent: 3, staffTotal: 4 },
  } });
  render(<BranchOverviewDashboard user={{ ...user, branchId: 'branch-2' }} />);

  const cards = within(await screen.findByRole('group', { name: 'Các chỉ số vận hành chính' }));
  expect(cards.getByText('2 / 6')).toBeInTheDocument();
  expect(cards.getAllByRole('article')).toHaveLength(5);
  expect(cards.queryByText('Nhân viên đi làm hôm nay')).not.toBeInTheDocument();
  expect(screen.getByText('Ca làm hôm nay & ngày mai')).toBeInTheDocument();
});

test('compares the three financial KPIs using the overview period', async () => {
  api.get.mockImplementation((path, { params }) => Promise.resolve({ data: {
    result: { id: user.branchId },
    scopePeriod: params.scopePeriod,
    scopeFrom: params.scopeFrom,
    scopeTo: params.scopeTo,
    hourlyOccupancy: [{ weekday: 1, hour: 0, occupied_room_hours: 3 }, { weekday: 7, hour: 23, occupied_room_hours: 2 }],
    reportSummary: { revenue: 1200, billCount: 5, fnbRevenue: 300 },
    reportComparison: { from: '2024-01-01', to: '2024-01-01', summary: { revenue: 1000, billCount: 10, fnbRevenue: 0 } },
  } }));
  render(<BranchOverviewDashboard user={user} />);

  const kpis = within(await screen.findByRole('group', { name: 'Các chỉ số vận hành chính' }));
  const heatmap = within(screen.getByRole('region', { name: 'Lượt sử dụng phòng theo khung giờ' }));
  expect(heatmap.getAllByText(/^\d{2}:00$/)).toHaveLength(24);
  expect(heatmap.getByTitle('T2 00:00 · 3 lượt phòng')).toHaveClass('heat-4');
  expect(heatmap.getByTitle('CN 23:00 · 2 lượt phòng')).toHaveClass('heat-3');
  const revenue = within(kpis.getByRole('article', { name: 'Doanh thu' }));
  const transactions = within(kpis.getByRole('article', { name: 'Tổng giao dịch' }));
  const fnb = within(kpis.getByRole('article', { name: 'Doanh thu F&B' }));
  expect(revenue.getByText('+20%')).toBeInTheDocument();
  expect(transactions.getByText('−50%')).toBeInTheDocument();
  expect(fnb.getByText('Chưa có giá trị gốc để tính tỷ lệ so với tháng trước (01/01/2024)')).toBeInTheDocument();

  const scope = within(screen.getByRole('region', { name: 'Phạm vi báo cáo tổng quan' }));
  fireEvent.change(scope.getByLabelText('Xem theo'), { target: { value: 'DAY' } });
  expect(await revenue.findByText('ngày trước', { exact: true })).toBeInTheDocument();
  const day = scope.getByLabelText('Ngày').value;
  expect(api.get).toHaveBeenLastCalledWith('/branch-management/dashboard', {
    params: expect.objectContaining({ scopePeriod: 'DAY', scopeFrom: day, scopeTo: day, revenuePeriod: 'MONTH' }),
    headers: { 'X-GCMB-Branch-Id': user.branchId },
  });

  fireEvent.change(scope.getByLabelText('Xem theo'), { target: { value: 'YEAR' } });
  expect(await revenue.findByText('năm trước', { exact: true })).toBeInTheDocument();
  fireEvent.change(scope.getByLabelText('Xem theo'), { target: { value: 'RANGE' } });
  expect(await revenue.findByText('kỳ trước', { exact: true })).toBeInTheDocument();
});
