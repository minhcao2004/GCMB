import { fireEvent, render, screen, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { financeApi } from '../services/financeApi';
import FinancePage from './FinancePage';

const mockNavigate = jest.fn();
jest.mock('react-router-dom', () => ({
  useLocation: () => ({ pathname: '/ke-toan/chi-phi', search: '?section=plus&tab=requests' }),
  useNavigate: () => mockNavigate,
}));
jest.mock('../../../api/client', () => ({}));
jest.mock('../services/financeApi', () => ({
  ...jest.requireActual('../services/financeApi'),
  financeApi: { load: jest.fn(), createRequest: jest.fn(), listRecurringExpenses: jest.fn() },
}));

test('shows available funds before recurring payment without changing the submit rules', async () => {
  financeApi.load.mockResolvedValue({
    balance: 999999,
    branches: [{ id: 'branch-a', name: 'Cơ sở A' }],
    categories: [{ id: 'rent', name: 'Tiền thuê', active: true, invoice_required: false }],
  });
  financeApi.listRecurringExpenses.mockResolvedValue({ periods: [{
    id: 'period-a', period_month: '2026-12-01', due_date: '2026-12-15', branch_id: 'branch-a', branch_name: 'Cơ sở A',
    category_id: 'rent', category_name: 'Tiền thuê', status: 'PENDING', suggested_amount: 1000000, invoice_required: false,
  }] });

  render(<FinancePage user={{ role: 'ACCOUNTANT' }} />);
  fireEvent.click(screen.getByRole('button', { name: 'Chi định kỳ' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Chi kỳ này' }));
  const dialog = within(screen.getByRole('dialog', { name: /Chi định kỳ · kỳ/ }));
  expect(dialog.getByText(/Số dư quỹ khả dụng/)).toHaveTextContent('999.999đ');
  fireEvent.change(dialog.getByLabelText(/Chứng từ chuyển khoản/), {
    target: { files: [new File(['proof'], 'chung-tu.pdf', { type: 'application/pdf' })] },
  });
  expect(dialog.getByRole('button', { name: 'Thanh toán kỳ này' })).toBeEnabled();
});

test('filters pending expenses by their expense date, branch and status', async () => {
  const rows = [
    ['Chi tháng trước', '2026-10-31', 'branch-a', 'WAITING_ACCOUNTANT'],
    ['Chi đầu tháng', '2026-11-01', 'branch-a', 'WAITING_ACCOUNTANT'],
    ['Chi cơ sở khác', '2026-11-01', 'branch-b', 'WAITING_ACCOUNTANT'],
    ['Chi chờ cấp cao', '2026-11-01', 'branch-a', 'WAITING_HEAD_OFFICE'],
    ['Chi đã xong', '2026-11-01', 'branch-a', 'PAID'],
    ['Chi cuối tháng', '2026-11-30', 'branch-a', 'WAITING_ACCOUNTANT'],
  ];
  financeApi.load.mockResolvedValue({
    branches: [{ id: 'branch-a', name: 'Cơ sở A' }, { id: 'branch-b', name: 'Cơ sở B' }],
    requests: rows.map(([description, expense_on, branch_id, status]) => ({
      id: description, description, expense_on, branch_id, status, amount: 60000,
    })),
  });
  render(<FinancePage user={{ role: 'ACCOUNTANT' }} />);
  const table = within(screen.getByRole('region', { name: 'Đề nghị chờ xử lý của kế toán' }));
  await table.findByText('Chi tháng trước');

  fireEvent.change(screen.getByLabelText('Từ ngày'), { target: { value: '2026-11-01' } });
  fireEvent.change(screen.getByLabelText('Đến ngày'), { target: { value: '2026-11-01' } });
  fireEvent.change(screen.getByLabelText('Cơ sở'), { target: { value: 'branch-a' } });
  fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'WAITING_ACCOUNTANT' } });

  expect(table.getAllByRole('row')).toHaveLength(2);
  expect(table.getByText('Chi đầu tháng')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Đến ngày'), { target: { value: '2026-10-31' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Ngày bắt đầu lọc phải bằng hoặc trước ngày kết thúc lọc.');
  expect(table.queryByText('Chi đầu tháng')).not.toBeInTheDocument();
});

test('sends the recipient bank on a payment request without an expense date', async () => {
  financeApi.load.mockResolvedValue({
    categories: [{ id: 'repairs', name: 'Sửa điều hòa', category_group: 'MAINTENANCE' }],
  });
  financeApi.createRequest.mockResolvedValue({ id: 'request-1', status: 'WAITING_ACCOUNTANT' });
  render(<FinancePage user={{ role: 'BRANCH_MANAGER' }} />);

  await screen.findByRole('option', { name: /Sửa điều hòa/ });
  expect(screen.queryByLabelText(/Ngày.*chi/)).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText(/Hạng mục chi phí/), { target: { value: 'repairs' } });
  fireEvent.input(screen.getByLabelText(/Số tiền/), { target: { value: '850000' } });
  fireEvent.change(screen.getByLabelText(/Người nhận tiền/), { target: { value: 'Nhà cung cấp' } });
  fireEvent.change(screen.getByLabelText(/Ngân hàng người nhận/), { target: { value: '  Vietcombank  ' } });
  fireEvent.change(screen.getByLabelText(/Số tài khoản người nhận/), { target: { value: '0010123' } });
  fireEvent.change(screen.getByLabelText(/Nội dung/), { target: { value: 'Sửa điều hòa phòng K02' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi đề nghị thanh toán' }));

  await screen.findByText('Đã gửi đề nghị sang kế toán.');
  expect(financeApi.createRequest).toHaveBeenLastCalledWith({
    kind: 'PAYMENT',
    categoryId: 'repairs',
    amount: '850000',
    description: 'Sửa điều hòa phòng K02',
    beneficiaryName: 'Nhà cung cấp',
    bankAccount: '0010123',
    bankName: 'Vietcombank',
  });
});

test('shows the head-office route when selected reimbursement receipts exceed three million', async () => {
  financeApi.load.mockResolvedValue({
    stockReceipts: [{ id: 'receipt-1', code: 'NK-01', amount: 3_000_001 }],
    reimbursementRecipient: { beneficiaryName: 'NGUYEN VAN A', bankName: 'MB', bankAccount: '00012345' },
  });
  render(<FinancePage user={{ role: 'BRANCH_MANAGER' }} />);

  fireEvent.click(screen.getByRole('button', { name: 'Hoàn ứng tiền đã chi' }));
  expect(screen.queryByLabelText(/Ngày đã chi/)).not.toBeInTheDocument();
  expect(screen.queryByLabelText(/Người nhận tiền/)).not.toBeInTheDocument();
  expect(screen.queryByLabelText(/Ngân hàng người nhận/)).not.toBeInTheDocument();
  expect(screen.getByLabelText(/Nội dung\/hạng mục mua/)).not.toBeRequired();
  expect(screen.queryByText(/sẽ được gửi Quản lý cấp cao/)).not.toBeInTheDocument();
  fireEvent.click(await screen.findByRole('checkbox', { name: /NK-01/ }));
  expect(screen.getByText(/sẽ được gửi Quản lý cấp cao/)).toBeInTheDocument();
  expect(screen.getByLabelText(/Số tiền/)).toHaveValue('3.000.001');
  expect(screen.getByText('NGUYEN VAN A')).toBeInTheDocument();
});
