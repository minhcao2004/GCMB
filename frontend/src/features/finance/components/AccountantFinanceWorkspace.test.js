import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import CashClosingRegister from './CashClosingRegister';
import DrawerFundingPanel from './DrawerFundingPanel';
import ShiftCashHandoverPanel from './ShiftCashHandoverPanel';
import DirectExpenseDialog from './DirectExpenseDialog';
import RecurringExpensesTab from './RecurringExpensesTab';
import { financeApi } from '../services/financeApi';

const mockLocation = jest.fn();
jest.mock('react-router-dom', () => ({
  useLocation: () => mockLocation(),
  Link: ({ to, children }) => <a href={to}>{children}</a>,
}));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: (error) => error.response?.data?.errors || {} }));
jest.mock('../services/financeApi', () => ({
  today: () => '2026-11-27',
  vnd: (value) => `${value}đ`,
  financeApi: { get: jest.fn(), post: jest.fn(), download: jest.fn(), listRecurringExpenses: jest.fn() },
}));

const branches = [{ id: 'a', name: 'Cơ sở A' }, { id: 'b', name: 'Cơ sở B' }];
beforeEach(() => {
  jest.clearAllMocks();
  mockLocation.mockReturnValue({ search: '?date=2026-11-26', hash: '' });
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
  Object.defineProperty(window, 'crypto', { configurable: true, value: { randomUUID: () => 'request-fixture' } });
});

test('renders day status and reconciliation amounts in one table and opens the saved report', async () => {
  const onOpen = jest.fn();
  financeApi.get.mockImplementation((path) => Promise.resolve(path.endsWith('/statuses') ? [
    { branchId: 'a', branchName: 'Cơ sở A', businessDate: '2026-11-25T17:00:00Z', closingId: 'closing-a',
      status: 'RECONCILED', actualClosing: 510000, expectedClosing: 500000, variance: 10000 },
    { branchId: 'b', branchName: 'Cơ sở B', businessDate: '2026-11-26', status: 'NOT_SUBMITTED' },
  ] : []));
  render(<CashClosingRegister onOpen={onOpen} refresh={0}/>);
  const table = await screen.findByRole('table');
  expect(screen.getAllByRole('table')).toHaveLength(1);
  expect(within(table).getByRole('columnheader', { name: 'Ngày' })).toBeInTheDocument();
  expect(screen.getByLabelText('Ngày')).toHaveValue('2026-11-26');
  expect(within(table).getByText('Đã đối soát')).toBeInTheDocument();
  expect(within(table).getAllByText('26/11/2026')).toHaveLength(2);
  expect(within(table).getByText('510000đ')).toBeInTheDocument();
  expect(within(table).getByText('Chưa gửi')).toBeInTheDocument();
  fireEvent.click(within(table).getByRole('button', { name: 'Mở báo cáo' }));
  expect(onOpen).toHaveBeenCalledWith('closing-a');
});

test('opens notifications from a deep link and scopes outstanding reconciliation by date and branch', async () => {
  mockLocation.mockReturnValue({
    search: '?from=2026-11-20&to=2026-11-26&branchId=a&status=UNRECONCILED',
    hash: '#cash-closing-notifications-title',
  });
  const notices = [{ id: 'n1', branchName: 'Cơ sở A', closingId: 'closing-a', businessDate: '2026-11-26',
    reportVersion: 2, sentAt: '2026-11-26T08:00:00Z' }];
  const results = [
    { id: 'closing-a', branch_id: 'a', branchName: 'Cơ sở A', business_date: '2026-11-26',
      status: 'NEEDS_EXPLANATION', actual_closing: 490000, expected_closing: 500000, variance: -10000, explanation: 'Thiếu tiền lẻ' },
    { id: 'closing-b', branch_id: 'b', branchName: 'Cơ sở B', business_date: '2026-11-22', status: 'SUBMITTED' },
    { id: 'closed', branch_id: 'a', branchName: 'Cơ sở A', business_date: '2026-11-23', status: 'RECONCILED' },
  ];
  financeApi.get.mockImplementation((path) => Promise.resolve(path.endsWith('/notifications') ? notices : results));
  const onOpen = jest.fn();
  const { rerender } = render(<CashClosingRegister onOpen={onOpen} refresh={0} busy />);
  const result = within(await screen.findByRole('region', { name: 'Danh sách đối soát quỹ' }));
  expect(result.getAllByRole('row')).toHaveLength(2);
  expect(result.getByText('Cần bổ sung')).toBeInTheDocument();
  expect(result.getByRole('button', { name: 'Mở báo cáo' })).toBeDisabled();
  expect(await screen.findByRole('link', { name: /Lần gửi 2/ })).toHaveAttribute('href',
    '/ke-toan/chot-quy?reportId=closing-a&date=2026-11-26');
  fireEvent.change(screen.getByLabelText('Tìm báo cáo'), { target: { value: 'thieu tien le' } });
  expect(result.getAllByRole('row')).toHaveLength(2);
  fireEvent.change(screen.getByLabelText('Tìm báo cáo'), { target: { value: 'khác' } });
  expect(result.getByText('Không có báo cáo phù hợp.')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Đến ngày'), { target: { value: '2026-11-19' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Từ ngày phải bằng hoặc trước');
  expect(financeApi.get).not.toHaveBeenCalledWith('/accounting/cash-closing', { from: '2026-11-20', to: '2026-11-19' });
  mockLocation.mockReturnValue({ search: '?date=2026-11-22', hash: '' });
  rerender(<CashClosingRegister onOpen={onOpen} refresh={0} />);
  await waitFor(() => expect(financeApi.get).toHaveBeenCalledWith('/accounting/cash-closing/statuses', { date: '2026-11-22' }));
});

test('retries when both reconciliation reports and notifications are unavailable', async () => {
  financeApi.get.mockRejectedValueOnce(new Error('statuses unavailable'))
    .mockRejectedValueOnce(new Error('notifications unavailable')).mockResolvedValue([]);
  render(<CashClosingRegister onOpen={jest.fn()} refresh={0} />);
  await waitFor(() => expect(financeApi.get).toHaveBeenCalledTimes(2));
  expect((await screen.findAllByText('Không tải được dữ liệu đối soát.')).length).toBe(2);
  fireEvent.click(screen.getByRole('button', { name: 'Tải lại' }));
  expect(await screen.findByText('Không có báo cáo phù hợp.')).toBeInTheDocument();
  expect(screen.getByText('Chưa có thông báo gửi báo cáo.')).toBeInTheDocument();
});

test.each([undefined, null, {}])('keeps reconciliation usable when the notification list is missing (%s)', async (notifications) => {
  financeApi.get.mockImplementation((path) => Promise.resolve(path.endsWith('/notifications') ? notifications : []));
  render(<CashClosingRegister onOpen={jest.fn()} refresh={0} />);
  expect(await screen.findByText('Không có báo cáo phù hợp.')).toBeInTheDocument();
  expect(await screen.findByText('Chưa có thông báo gửi báo cáo.')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Tải lại' })).toBeEnabled();
});

test.each([undefined, null, {}])('keeps drawer funding usable when the branch list is missing (%s)', async (branchList) => {
  financeApi.get.mockResolvedValue({ fundBalance: 2000000, branches: branchList, requests: [] });
  render(<DrawerFundingPanel user={{ role: 'ACCOUNTANT' }} />);
  expect(await screen.findByRole('option', { name: 'Tất cả cơ sở' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Tải lại yêu cầu' })).toBeEnabled();
  expect(screen.queryByRole('button', { name: 'Thanh toán cấp két' })).not.toBeInTheDocument();
});

test.each([undefined, null, {}])('handles missing cash handover collections (%s)', async (missingList) => {
  financeApi.get.mockResolvedValue({ pending: missingList, shifts: missingList });
  render(<ShiftCashHandoverPanel user={{ branchId: 'a' }} manager />);
  await waitFor(() => expect(screen.queryByText('Đang tải bàn giao ca…')).not.toBeInTheDocument());
  expect(screen.getByRole('button', { name: 'Tải lại' })).toBeEnabled();
  expect(screen.queryByRole('button', { name: 'Xử lý chênh lệch' })).not.toBeInTheDocument();
  expect(financeApi.post).not.toHaveBeenCalled();
});

test('filters recurring templates by creation day in Vietnam and by branch', async () => {
  const items = [
    { id: 'one', branch_id: 'a', branch_name: 'Cơ sở A', beneficiary_name: 'Người nhận A', created_at: '2026-11-25T17:01:00Z' },
    { id: 'two', branch_id: 'a', branch_name: 'Cơ sở A', beneficiary_name: 'Người nhận B', created_at: '2026-11-25T16:59:00Z' },
    { id: 'three', branch_id: 'b', branch_name: 'Cơ sở B', beneficiary_name: 'Người nhận C', created_at: '2026-11-26T01:00:00Z' },
  ];
  financeApi.listRecurringExpenses.mockImplementation(({ branchId }) => Promise.resolve({
    recurringExpenses: items.filter((item) => !branchId || item.branch_id === branchId), periods: [],
  }));
  render(<RecurringExpensesTab branches={branches} categories={[]} revision={0}/>);
  fireEvent.click(screen.getByRole('button', { name: 'Mẫu chi định kỳ' }));
  await screen.findByText('Người nhận A');
  fireEvent.change(screen.getByLabelText('Ngày tạo từ'), { target: { value: '2026-11-26' } });
  fireEvent.change(screen.getByLabelText('Ngày tạo đến'), { target: { value: '2026-11-26' } });
  expect(screen.queryByText('Người nhận B')).not.toBeInTheDocument();
  expect(screen.getByText('Người nhận C')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Cơ sở'), { target: { value: 'a' } });
  await screen.findByText('Người nhận A');
  expect(screen.queryByText('Người nhận C')).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Ngày tạo đến'), { target: { value: '2026-11-25' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Ngày tạo từ phải bằng hoặc trước');
});

test('drawer funding shows a payment-only form and submits the existing payment command', async () => {
  financeApi.get.mockResolvedValue({ fundBalance: 2000000, branches, requests: [
    { id: 'funding-a', branchName: 'Cơ sở A', status: 'REQUESTED', amount: 500000,
      recipient_name: 'Người nhận A', recipient_bank_name: 'MB', recipient_bank_account: '123',
      recipient_bank_holder: 'NGUOI NHAN A' },
  ] });
  financeApi.post.mockResolvedValue({});
  render(<DrawerFundingPanel user={{ role: 'ACCOUNTANT' }}/>);
  fireEvent.click(await screen.findByRole('button', { name: 'Thanh toán cấp két' }));
  const drawer = within(screen.getByRole('dialog', { name: 'Ghi nhận thanh toán cấp két' }));
  expect(drawer.queryByRole('button', { name: 'Từ chối yêu cầu' })).not.toBeInTheDocument();
  fireEvent.change(drawer.getByLabelText('Mã giao dịch'), { target: { value: 'REF-123' } });
  fireEvent.click(drawer.getByRole('checkbox', { name: /Tôi xác nhận/ }));
  fireEvent.click(drawer.getByRole('button', { name: 'Xác nhận đã thanh toán' }));
  await waitFor(() => expect(financeApi.post).toHaveBeenCalledWith('/accounting/cash-closing/funding/funding-a/pay', {
    confirmed: true, reference: 'REF-123', note: '',
  }));
});

const recipient = {
  recipient_name: 'Người nhận A', recipient_bank_name: 'MB', recipient_bank_account: '00123', recipient_bank_holder: 'NGUOI NHAN A',
};

test('validates the branch funding amount and keeps the same request key when retrying', async () => {
  const details = { drawerBalance: 0, accountId: 'drawer-1', requesterId: 'manager', recipient, requests: [] };
  financeApi.get.mockResolvedValueOnce(details).mockResolvedValue({
    ...details, requests: [{ id: 'new', branchName: 'Cơ sở A', status: 'REQUESTED', amount: 900000, account_id: 'drawer-1', ...recipient }],
  });
  financeApi.post.mockRejectedValueOnce({ response: { data: { errors: { form: 'Không kết nối được' } } } }).mockResolvedValueOnce({});
  const onChange = jest.fn();
  render(<DrawerFundingPanel user={{ role: 'BRANCH_MANAGER', branchId: 'a' }} onChange={onChange} />);
  const amount = await screen.findByLabelText(/Số tiền đề nghị cấp két/);
  const send = screen.getByRole('button', { name: 'Gửi yêu cầu cấp két' });
  fireEvent.input(amount, { target: { value: '499999' } });
  expect(send).toBeDisabled();
  fireEvent.input(amount, { target: { value: '1000001' } });
  expect(send).toBeDisabled();
  fireEvent.input(amount, { target: { value: '900000' } });
  fireEvent.change(screen.getByLabelText(/Nội dung yêu cầu/), { target: { value: '  ' } });
  expect(send).toBeDisabled();
  fireEvent.change(screen.getByLabelText(/Nội dung yêu cầu/), { target: { value: 'Đầu ca chưa có tiền lẻ' } });
  fireEvent.click(send);
  expect(await screen.findByText('Không kết nối được')).toBeInTheDocument();
  fireEvent.click(send);
  expect(await screen.findByText(/Đã có yêu cầu chờ kế toán thanh toán/)).toBeInTheDocument();
  expect(onChange).toHaveBeenCalledTimes(1);
  expect(financeApi.post.mock.calls).toEqual(Array(2).fill([
    '/branch-management/cash-closing/funding', { amount: 900000, reason: 'Đầu ca chưa có tiền lẻ', requestId: 'request-fixture' }, 'a',
  ]));
});

test('loads the missing recipient and pays with a verified attachment instead of a reference', async () => {
  financeApi.get.mockResolvedValue({ branches, fundBalance: 2000000, requests: [
    { id: 'legacy', branchName: 'Cơ sở A', status: 'REQUESTED', amount: 500000 },
    { id: 'settled', branchName: 'Cơ sở B', status: 'PAID', amount: 500000, ...recipient,
      payment_reference: 'A-12', hasEvidence: true, evidence_original_name: 'cash-proof.pdf' },
  ] });
  financeApi.post.mockResolvedValueOnce(recipient).mockResolvedValueOnce({});
  financeApi.download.mockResolvedValueOnce(undefined);
  render(<DrawerFundingPanel user={{ role: 'ACCOUNTANT' }} />);
  fireEvent.change(await screen.findByLabelText('Trạng thái'), { target: { value: 'PAID' } });
  fireEvent.click(screen.getByRole('button', { name: 'Tải minh chứng' }));
  await waitFor(() => expect(financeApi.download).toHaveBeenCalledWith(
    '/accounting/cash-closing/funding/settled/evidence', 'cash-proof.pdf', undefined));
  fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'REQUESTED' } });
  fireEvent.click(screen.getByRole('button', { name: 'Thanh toán cấp két' }));
  await screen.findByText('00123');
  expect(financeApi.post).toHaveBeenCalledWith('/accounting/cash-closing/funding/legacy/recipient', {});
  await waitFor(() => expect(screen.getByRole('button', { name: 'Tải lại yêu cầu' })).toBeEnabled());
  const drawer = within(screen.getByRole('dialog', { name: 'Ghi nhận thanh toán cấp két' }));
  const input = drawer.getByLabelText(/Minh chứng \(ảnh hoặc PDF\)/);
  fireEvent.change(input, { target: { files: [new File([], 'empty.pdf', { type: 'application/pdf' })] } });
  expect(await drawer.findByRole('alert')).toHaveTextContent('Minh chứng phải lớn hơn 0 byte');
  const proof = new File(['proof'], 'valid.pdf', { type: 'application/pdf' });
  fireEvent.change(input, { target: { files: [proof] } });
  fireEvent.change(drawer.getByLabelText('Ghi chú (tùy chọn)'), { target: { value: '  Đã đối soát  ' } });
  fireEvent.click(drawer.getByRole('checkbox', { name: /Tôi xác nhận/ }));
  fireEvent.click(drawer.getByRole('button', { name: 'Xác nhận đã thanh toán' }));
  expect(await screen.findByText(/Đã ghi nhận thanh toán cấp két cho quản lý cơ sở/)).toBeInTheDocument();
  const [endpoint, body] = financeApi.post.mock.calls[1];
  expect(endpoint).toBe('/accounting/cash-closing/funding/legacy/pay');
  expect(body.get('proof')).toBe(proof);
  const command = await new Promise((resolve) => {
    const reader = new FileReader();
    reader.onload = () => resolve(JSON.parse(reader.result));
    reader.readAsText(body.get('command'));
  });
  expect(command).toEqual({ confirmed: true, note: 'Đã đối soát', reference: '' });
});

test.each([true, false])('recurring payment requires an invoice only when the category flag is %s', async (invoiceRequired) => {
  const onSubmit = jest.fn().mockResolvedValue(true);
  const onClose = jest.fn();
  render(<DirectExpenseDialog branches={branches} categories={[{ id: 'rent', name: 'Tiền thuê', active: true }]}
    recurringPeriod={{ branch_id: 'a', category_id: 'rent', period_month: '2026-11-01', suggested_amount: 1000000, invoice_required: invoiceRequired }}
    onSubmit={onSubmit} onClose={onClose} />);

  const proof = new File(['proof'], 'chung-tu.pdf', { type: 'application/pdf' });
  fireEvent.change(screen.getByLabelText(/Chứng từ chuyển khoản/), { target: { files: [proof] } });
  const submit = screen.getByRole('button', { name: 'Thanh toán kỳ này' });
  let invoice = null;
  if (invoiceRequired) {
    expect(submit).toBeDisabled();
    const input = screen.getByLabelText(/Hóa đơn/);
    expect(input).toBeRequired();
    invoice = new File(['invoice'], 'hoa-don.pdf', { type: 'application/pdf' });
    fireEvent.change(input, { target: { files: [invoice] } });
  } else {
    expect(screen.queryByLabelText(/Hóa đơn/)).not.toBeInTheDocument();
  }

  expect(submit).toBeEnabled();
  fireEvent.click(submit);
  await waitFor(() => expect(onSubmit).toHaveBeenCalledWith({ amount: '1000000', reason: '' }, proof, invoice));
  expect(onClose).toHaveBeenCalled();
});
