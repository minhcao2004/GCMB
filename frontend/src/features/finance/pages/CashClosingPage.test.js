import { act, fireEvent, render, screen, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { financeApi } from '../services/financeApi';
import CashClosingPage from './CashClosingPage';

let mockSearch;
jest.mock('react-router-dom', () => ({ useLocation: () => ({ search: mockSearch }) }));
jest.mock('../../../api/client', () => ({}));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: (error) => ({ form: error.message }) }));
jest.mock('../services/financeApi', () => ({
  ...jest.requireActual('../services/financeApi'),
  financeApi: { get: jest.fn(), post: jest.fn(), download: jest.fn() },
}));
jest.mock('../components/DrawerFundingPanel', () => () => null);
jest.mock('../components/ShiftCashHandoverPanel', () => () => null);
jest.mock('../components/CashClosingRegister', () => () => null);

const branchUser = { branchId: 'branch-a' };
const branchPath = '/branch-management/cash-closing';
const accountingPath = '/accounting/cash-closing';
const source = {
  opening: 100000, expected: 180000, cashReceipts: 80000, drawerFunding: 0,
  revision: 'snapshot-1', movements: [],
};
const report = {
  id: 'report-1', business_date: '2026-11-12', status: 'SUBMITTED',
  branchName: 'Cơ sở A', submittedBy: 'Quản lý A', report_version: 2,
  actual_closing: 170000, variance: -10000, source, evidence: [], reviews: [],
};
const originalCrypto = Object.getOwnPropertyDescriptor(window, 'crypto');

beforeAll(() => {
  Object.defineProperty(window, 'crypto', {
    configurable: true,
    value: { randomUUID: () => '00000000-0000-4000-8000-000000000001' },
  });
});

afterAll(() => {
  if (originalCrypto) Object.defineProperty(window, 'crypto', originalCrypto);
  else delete window.crypto;
});

beforeEach(() => {
  mockSearch = '';
  financeApi.post.mockResolvedValue({});
});

function readJson(blob) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(JSON.parse(reader.result));
    reader.onerror = () => reject(reader.error);
    reader.readAsText(blob);
  });
}

test('sends cash counted and the source revision after explaining the variance and confirming', async () => {
  financeApi.get.mockImplementation(async (path) => path.endsWith('/preview')
    ? { ...source, existing: [] } : [report]);
  render(<CashClosingPage user={branchUser} />);
  const date = screen.getByLabelText('Ngày').value;
  fireEvent.input(await screen.findByLabelText(/Tiền mặt thực đếm cuối ngày/), { target: { value: '170000' } });
  expect(screen.getByRole('alert')).toHaveTextContent(/chênh lệch 10\.000/);
  const explanation = screen.getByLabelText(/^Giải trình/);
  expect(explanation).toBeRequired();
  fireEvent.change(explanation, { target: { value: 'Kiểm tra thiếu 10.000 đồng' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi kế toán đối soát' }));
  expect(financeApi.post).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận · Gửi kế toán đối soát' }));

  expect(await screen.findByText(/Đã gửi báo cáo cho kế toán đối soát/)).toBeInTheDocument();
  const [path, form, branch] = financeApi.post.mock.calls[0];
  expect([path, branch]).toEqual([branchPath, 'branch-a']);
  expect(await readJson(form.get('command'))).toEqual({
    date, actual: 170000, explanation: 'Kiểm tra thiếu 10.000 đồng', revision: 'snapshot-1',
  });
  expect(await screen.findByText('Cơ sở A')).toBeInTheDocument();
  expect(financeApi.get).toHaveBeenLastCalledWith(branchPath, { from: date, to: date, status: '' }, 'branch-a');
});

test('enforces the available amount and asks for confirmation before recording remittance', async () => {
  financeApi.get.mockImplementation(async (path) => path.endsWith('/remittances/preview')
    ? { availableAmount: 120000, currentBalance: 180000 } : { ...source, existing: [] });
  render(<CashClosingPage user={branchUser} />);
  fireEvent.click(screen.getByRole('button', { name: 'Nộp tiền khỏi két' }));
  const amount = await screen.findByLabelText(/Số tiền đã nộp/);
  const date = screen.getByLabelText('Ngày nguồn tiền').value;
  fireEvent.input(amount, { target: { value: '120001' } });
  expect(screen.getByRole('alert')).toHaveTextContent(/vượt mức có thể nộp/);
  expect(screen.getByRole('button', { name: 'Ghi nhận đã nộp tiền' })).toBeDisabled();
  fireEvent.click(screen.getByRole('button', { name: 'Điền số tiền tối đa' }));
  fireEvent.change(screen.getByLabelText(/Nội dung \/ nơi hoặc người nhận/), { target: { value: 'Bàn giao kế toán' } });
  fireEvent.change(screen.getByLabelText(/^Mã chứng từ/), { target: { value: 'PT-12' } });
  fireEvent.click(screen.getByRole('button', { name: 'Ghi nhận đã nộp tiền' }));
  fireEvent.click(screen.getByRole('button', { name: 'Quay lại' }));
  expect(financeApi.post).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Ghi nhận đã nộp tiền' }));
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận · Ghi nhận đã nộp tiền' }));

  expect(await screen.findByText(/Đã ghi khoản nộp tiền khỏi két/)).toBeInTheDocument();
  expect(financeApi.post).toHaveBeenCalledWith(branchPath + '/remittances', {
    date, amount: 120000, reason: 'Bàn giao kế toán', reference: 'PT-12', requestId: expect.any(String),
  }, 'branch-a');
});

test('waits for the closing preview when returning from the remittance tab', async () => {
  let closingRequests = 0;
  let resolveClosing;
  financeApi.get.mockImplementation((path) => {
    if (path.endsWith('/remittances/preview')) {
      return Promise.resolve({ availableAmount: 120000, currentBalance: 180000 });
    }
    if (path.endsWith('/preview')) {
      closingRequests += 1;
      return closingRequests === 1
        ? Promise.resolve({ ...source, existing: [] })
        : new Promise((resolve) => { resolveClosing = resolve; });
    }
    return Promise.resolve([]);
  });
  render(<CashClosingPage user={branchUser} />);
  await screen.findByLabelText(/Tiền mặt thực đếm cuối ngày/);
  fireEvent.click(screen.getByRole('button', { name: 'Nộp tiền khỏi két' }));
  await screen.findByRole('heading', { name: 'Ghi nhận khoản tiền đã nộp khỏi két' });

  fireEvent.click(screen.getByRole('button', { name: 'Báo cáo cuối ngày' }));
  expect(screen.getByRole('status')).toHaveTextContent('Đang tải');
  expect(screen.queryByLabelText(/Tiền mặt thực đếm cuối ngày/)).not.toBeInTheDocument();
  await act(async () => {
    resolveClosing({ ...source, existing: [], movements: [{
      id: 'movement-after-return', description: 'Thu tiền sau khi tải lại',
      time: '2026-11-12T10:00:00+07:00', amount: 80000,
    }] });
  });
  expect(await screen.findByText('Thu tiền sau khi tải lại')).toBeInTheDocument();
  expect(screen.getByLabelText(/Tiền mặt thực đếm cuối ngày/)).toBeInTheDocument();
});

test.each([undefined, null])('renders an empty movement list safely when the preview has movements=%s', async (movements) => {
  financeApi.get.mockResolvedValue({ ...source, movements, existing: [] });
  render(<CashClosingPage user={branchUser} />);
  expect(await screen.findByLabelText(/Tiền mặt thực đếm cuối ngày/)).toBeInTheDocument();
  expect(screen.getByText('Không có giao dịch tiền mặt trong ngày.')).toBeInTheDocument();
});

test.each([undefined, null])('opens a closing detail without optional evidence and reviews (%s)', async (missingList) => {
  mockSearch = '?reportId=report-1';
  financeApi.get.mockResolvedValue({ ...report, evidence: missingList, reviews: missingList });
  render(<CashClosingPage user={{ role: 'ACCOUNTANT' }} accounting />);
  const dialog = await screen.findByRole('dialog', { name: /Cơ sở A/ });
  expect(within(dialog).getByText('Giao dịch nguồn lúc gửi')).toBeInTheDocument();
  expect(within(dialog).getByRole('button', { name: 'Hoàn tất đối soát' })).toBeDisabled();
});

test.each([
  ['Yêu cầu bổ sung', 'return', false, /Đã yêu cầu quản lý cơ sở bổ sung/],
  ['Hoàn tất đối soát', 'reconcile', true, /Đã hoàn tất đối soát/],
])('records the accounting decision for a report opened by its link (%s)', async (action, endpoint, resolved, notice) => {
  mockSearch = '?reportId=report-1';
  financeApi.get.mockResolvedValue(report);
  render(<CashClosingPage user={{ role: 'ACCOUNTANT' }} accounting />);
  const dialog = within(await screen.findByRole('dialog', { name: /Cơ sở A/ }));
  const complete = dialog.getByRole('button', { name: 'Hoàn tất đối soát' });
  expect(complete).toBeDisabled();
  fireEvent.change(dialog.getByLabelText(/Kết luận \/ nội dung/), { target: { value: 'Kiểm tra minh chứng' } });
  if (resolved) fireEvent.click(dialog.getByRole('checkbox'));
  fireEvent.click(dialog.getByRole('button', { name: action }));

  expect(await screen.findByText(notice)).toBeInTheDocument();
  expect(financeApi.post).toHaveBeenCalledWith(accountingPath + '/report-1/' + endpoint, {
    resolved, conclusion: 'Kiểm tra minh chứng',
  });
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
});
