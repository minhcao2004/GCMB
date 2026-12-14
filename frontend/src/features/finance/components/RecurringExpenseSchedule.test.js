import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import RecurringExpensesTab from './RecurringExpensesTab';
import { financeApi } from '../services/financeApi';

jest.mock('../../../api/client', () => ({}));
jest.mock('../services/financeApi', () => ({
  ...jest.requireActual('../services/financeApi'),
  today: () => '2026-12-15',
  financeApi: { listRecurringExpenses: jest.fn() },
}));

const branches = [{ id: 'a', name: 'Hoa Bằng', status: 'ACTIVE' }, { id: 'b', name: 'Cơ sở cũ', status: 'INACTIVE' }];
const categories = [{ id: 'power', code: 'DIEN', name: 'Điện', active: true }, { id: 'old', code: 'OLD', name: 'Hạng mục cũ', active: false }];
const period = { id: 'period', status: 'PENDING', branch_name: 'Hoa Bằng', category_name: 'Điện', category_code: 'DIEN',
  due_date: '2026-12-01', period_month: '2026-11-01', beneficiary_name: 'Điện lực', bank_name: 'MB', bank_account: '0123', suggested_amount: 100000 };
const template = { id: 'template', status: 'ACTIVE', branch_id: 'a', branch_name: 'Hoa Bằng', category_id: 'power',
  category_code: 'DIEN', category_name: 'Điện', beneficiary_name: 'Điện lực', bank_account: '0123', bank_name: 'MB',
  due_day: 15, created_at: '2026-12-02', start_month: '2026-11-01', end_month: '2027-01-01', next_due_date: '2026-12-15',
  expected_amount: 100000, expense_belongs_to: 'PREVIOUS_MONTH', reminder_days: 4 };

const originalShowModal = HTMLDialogElement.prototype.showModal;
const originalClose = HTMLDialogElement.prototype.close;
beforeAll(() => {
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
});
afterAll(() => {
  HTMLDialogElement.prototype.showModal = originalShowModal;
  HTMLDialogElement.prototype.close = originalClose;
});

function setup(overrides = {}) {
  const callbacks = { onPay: jest.fn(), onSkip: jest.fn(), onSave: jest.fn(), onTerminate: jest.fn(), ...overrides };
  render(<RecurringExpensesTab branches={branches} categories={categories} {...callbacks} />);
  return callbacks;
}

beforeEach(() => {
  jest.clearAllMocks();
  financeApi.listRecurringExpenses.mockReset().mockResolvedValue({ reminderCount: 2,
    recurringExpenses: [template, { ...template, id: 'ended', beneficiary_name: 'Nhà cung cấp cũ', status: 'ENDED', end_month: null }],
    periods: [period, { ...period, id: 'paid', status: 'PAID', amount: 95000, request_code: 'EXP-01' },
      { ...period, id: 'future', due_date: '2026-12-19', status: 'PENDING', suggested_amount: null },
      { ...period, id: 'skipped', status: 'SKIPPED', skip_reason: 'Miễn phí tháng này' }],
  });
});

test('renders actual and estimated payments, scopes filters and passes the selected period to payment', async () => {
  const { onPay } = setup();
  const overdue = await screen.findByRole('row', { name: /Quá hạn/ });
  expect(within(overdue).getByText('Dự kiến')).toBeInTheDocument();
  expect(screen.getByText('EXP-01')).toBeInTheDocument();
  expect(screen.getByText('Miễn phí tháng này')).toBeInTheDocument();
  expect(screen.getByText('Chưa chốt')).toBeInTheDocument();
  fireEvent.click(within(overdue).getByRole('button', { name: 'Chi kỳ này' }));
  expect(onPay).toHaveBeenCalledWith(period);
  fireEvent.change(screen.getByLabelText('Cơ sở'), { target: { value: 'a' } });
  fireEvent.change(screen.getByLabelText('Tháng đến hạn'), { target: { value: '2026-11' } });
  fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'PAID' } });
  await waitFor(() => expect(financeApi.listRecurringExpenses).toHaveBeenLastCalledWith({ branchId: 'a', dueMonth: '2026-11', status: 'PAID' }));
});

test('requires a reason to skip a period and keeps the form open until a retry succeeds', async () => {
  const onSkip = jest.fn().mockResolvedValueOnce(false).mockResolvedValueOnce(true);
  setup({ onSkip });
  fireEvent.click(within(await screen.findByRole('row', { name: /Quá hạn/ })).getByRole('button', { name: 'Bỏ qua' }));
  const dialog = within(screen.getByRole('dialog', { name: 'Bỏ qua kỳ chi' }));
  const submit = dialog.getByRole('button', { name: 'Xác nhận bỏ qua' });
  expect(submit).toBeDisabled();
  fireEvent.change(dialog.getByLabelText('Lý do bỏ qua'), { target: { value: '  Miễn kỳ này  ' } });
  fireEvent.click(submit);
  expect(await dialog.findByRole('alert')).toHaveTextContent('Không thể bỏ qua kỳ chi.');
  fireEvent.click(submit);
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(onSkip).toHaveBeenLastCalledWith('period', 'Miễn kỳ này');
});

test('creates a draft with the selected schedule and converts numeric and month fields for the API', async () => {
  const onSave = jest.fn().mockResolvedValueOnce(false).mockResolvedValueOnce(true);
  setup({ onSave });
  await screen.findByText('EXP-01');
  fireEvent.click(screen.getByRole('button', { name: 'Thêm mẫu chi' }));
  const dialog = within(screen.getByRole('dialog', { name: 'Thêm mẫu chi định kỳ' }));
  expect(dialog.queryByRole('option', { name: 'Cơ sở cũ' })).not.toBeInTheDocument();
  expect(dialog.queryByRole('option', { name: /Hạng mục cũ/ })).not.toBeInTheDocument();
  const fields = { 'Cơ sở': 'a', 'Hạng mục': 'power', 'Người nhận': '  Điện lực  ', 'Số tài khoản': '0123',
    'Ngân hàng': 'MB', 'Tháng bắt đầu': '2026-12', 'Tháng kết thúc (tùy chọn)': '2027-06',
    'Ngày đến hạn trong tháng': '22', 'Nhắc trước (ngày)': '5', 'Tháng ghi nhận': 'PREVIOUS_MONTH' };
  for (const [name, value] of Object.entries(fields)) fireEvent.change(dialog.getByLabelText(name), { target: { value } });
  fireEvent.input(dialog.getByLabelText('Số tiền dự kiến'), { target: { value: '123000' } });
  fireEvent.click(dialog.getByRole('button', { name: 'Tạo mẫu chi' }));
  expect(await dialog.findByRole('alert')).toHaveTextContent('Không thể lưu mẫu chi định kỳ.');
  fireEvent.click(dialog.getByRole('button', { name: 'Tạo mẫu chi' }));
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(onSave).toHaveBeenLastCalledWith(null, expect.objectContaining({ branchId: 'a', categoryId: 'power',
    beneficiaryName: 'Điện lực', dueDay: 22, reminderDays: 5, monthlyAmount: null, expectedAmount: 123000,
    startMonth: '2026-12-01', endMonth: '2027-06-01', expenseBelongsTo: 'PREVIOUS_MONTH' }));
});

test('filters template dates, opens saved values for editing and confirms termination', async () => {
  const { onTerminate } = setup();
  const confirm = jest.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true);
  try {
    fireEvent.click(screen.getByRole('button', { name: 'Mẫu chi định kỳ' }));
    expect(await screen.findByText('Nhà cung cấp cũ')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Ngày tạo từ'), { target: { value: '2026-12-10' } });
    fireEvent.change(screen.getByLabelText('Ngày tạo đến'), { target: { value: '2026-12-01' } });
    expect(screen.getByRole('alert')).toHaveTextContent('Ngày tạo từ phải bằng hoặc trước Ngày tạo đến.');
    fireEvent.change(screen.getByLabelText('Ngày tạo từ'), { target: { value: '2026-12-01' } });
    expect(screen.getByText('Không có mẫu chi định kỳ phù hợp.')).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Ngày tạo đến'), { target: { value: '2026-12-12' } });
    fireEvent.click(screen.getByRole('button', { name: 'Sửa mẫu' }));
    const editor = within(screen.getByRole('dialog', { name: 'Sửa mẫu chi định kỳ' }));
    expect(editor.getByLabelText('Người nhận')).toHaveValue('Điện lực');
    expect(editor.getByLabelText('Tháng kết thúc (tùy chọn)')).toHaveValue('2027-01');
    fireEvent.click(editor.getByRole('button', { name: 'Hủy' }));
    const terminate = screen.getByRole('button', { name: 'Chấm dứt' });
    fireEvent.click(terminate);
    expect(onTerminate).not.toHaveBeenCalled();
    fireEvent.click(terminate);
    expect(onTerminate).toHaveBeenCalledWith('template');
  } finally { confirm.mockRestore(); }
});
