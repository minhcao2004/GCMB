import '@testing-library/jest-dom';
import { fireEvent, render, screen, within } from '@testing-library/react';
import api from '../../../api/client';
import OperatingPolicyPage from './OperatingPolicyPage';

jest.mock('../../../api/client', () => ({ get: jest.fn(), put: jest.fn() }));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: (failure) => ({ form: failure.message }) }));

const year = new Date().getFullYear();
const old = `${year - 1}-01-01`;
const next = `${year + 1}-02-01`;
const attendance = { id: 'current-1', policyKey: 'ATTENDANCE_REWARD', amount: 500000, thresholdHours: 180,
  effectiveFrom: old, changedAt: `${old}T00:00:00Z`, reason: 'Mức ban đầu' };
const scheduled = { ...attendance, id: 'latest-2', effectiveFrom: next, amount: 700000, reason: 'Đã lên lịch', changedBy: 'QLCC' };
const immediate = { ...attendance, id: 'approval-1', policyKey: 'PAYMENT_APPROVAL_LIMIT', amount: 3000000 };

beforeEach(() => {
  jest.resetAllMocks();
  api.get.mockImplementation(async (path) => path === '/auth/csrf'
    ? { data: { headerName: 'X-Test', token: 'csrf' } } : { data: [scheduled, attendance, immediate] });
});

test('uses the policy currently in effect and sends the latest version when scheduling a reward', async () => {
  api.put.mockResolvedValue({ data: [scheduled, attendance, immediate] });
  render(<OperatingPolicyPage />);
  const policy = within(await screen.findByRole('region', { name: 'Thưởng theo giờ công' }));
  expect(policy.getByText('Khi vượt 180 giờ công/tháng')).toBeInTheDocument();
  fireEvent.input(policy.getByLabelText(/Tiền thưởng/), { target: { value: '620000' } });
  fireEvent.change(policy.getByLabelText(/Ngưỡng giờ công/), { target: { value: '175' } });
  fireEvent.change(policy.getByLabelText('Có hiệu lực từ ngày'), { target: { value: next } });
  fireEvent.change(policy.getByLabelText('Lý do thay đổi'), { target: { value: '  Theo kế hoạch  ' } });
  fireEvent.click(policy.getByRole('button', { name: 'Lưu mức mới' }));
  expect(await policy.findByRole('status')).toHaveTextContent('Đã lưu mức mới');
  expect(api.put).toHaveBeenCalledWith('/head-office/operating-policies/ATTENDANCE_REWARD', {
    amount: '620000', thresholdHours: 175, effectiveFrom: next, reason: 'Theo kế hoạch', expectedLatestId: 'latest-2',
  }, { headers: { 'X-Test': 'csrf' } });
});

test('rejects a reward date outside the first of the month and shows a backend conflict on a valid retry', async () => {
  api.put.mockRejectedValue(new Error('Chính sách đã thay đổi'));
  render(<OperatingPolicyPage />);
  const policy = within(await screen.findByRole('region', { name: 'Thưởng theo giờ công' }));
  fireEvent.change(policy.getByLabelText('Có hiệu lực từ ngày'), { target: { value: `${year + 1}-02-05` } });
  fireEvent.change(policy.getByLabelText('Lý do thay đổi'), { target: { value: 'Điều chỉnh' } });
  fireEvent.click(policy.getByRole('button', { name: 'Lưu mức mới' }));
  expect(policy.getByRole('alert')).toHaveTextContent('chọn ngày đầu tháng');
  expect(api.put).not.toHaveBeenCalled();
  fireEvent.change(policy.getByLabelText('Có hiệu lực từ ngày'), { target: { value: next } });
  fireEvent.click(policy.getByRole('button', { name: 'Lưu mức mới' }));
  expect(await policy.findByText('Chính sách đã thay đổi')).toHaveFocus();
});

test('shows a load error without presenting stale policy forms', async () => {
  api.get.mockRejectedValue(new Error('Không tải được chính sách'));
  render(<OperatingPolicyPage />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được chính sách');
  expect(screen.queryByRole('button', { name: 'Lưu mức mới' })).not.toBeInTheDocument();
});
