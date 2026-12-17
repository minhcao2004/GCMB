import { fireEvent, render, screen, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { financeApi } from '../services/financeApi';
import FinancePage from './FinancePage';

const mockNavigate = jest.fn();
let mockFinanceSearch;
jest.mock('react-router-dom', () => ({
  useLocation: () => ({ pathname: '/ke-toan/chi-phi', search: mockFinanceSearch }),
  useNavigate: () => mockNavigate,
}));
jest.mock('../../../api/client', () => ({}));
jest.mock('../services/financeApi', () => ({
  ...jest.requireActual('../services/financeApi'),
  financeApi: {
    load: jest.fn(),
    createRequest: jest.fn(),
    listRecurringExpenses: jest.fn(),
    review: jest.fn(),
    approveAndPay: jest.fn(),
    pay: jest.fn(),
    sendFund: jest.fn(),
    uploadFundProof: jest.fn(),
    confirmFund: jest.fn(),
    fillRequestRecipient: jest.fn(),
    uploadRequestAttachment: jest.fn(),
  },
}));

beforeEach(() => {
  jest.clearAllMocks();
  mockFinanceSearch = '?section=plus&tab=requests';
});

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

test('creates a request once, reports each failed upload and retains the saved reference for retry', async () => {
  const category = { id: 'repairs', name: 'Sửa loa', category_group: 'MAINTENANCE',
    recognition_mode: 'ALLOCATED', default_allocation_months: 4, invoice_required: true };
  const request = { id: 'new-req', status: 'WAITING_HEAD_OFFICE', kind: 'PAYMENT', origin: 'BRANCH_MANAGER',
    requested_by: 'manager', description: 'Thay dây loa', amount: 3500000 };
  financeApi.load.mockResolvedValueOnce({ categories: [category] }).mockResolvedValue({ categories: [category], requests: [request] });
  financeApi.createRequest.mockRejectedValueOnce({ response: { status: 409, data: { message: 'Số liệu vừa thay đổi' } } })
    .mockResolvedValueOnce(request);
  financeApi.uploadRequestAttachment.mockRejectedValueOnce(new Error('invoice offline'))
    .mockRejectedValueOnce(new Error('proof offline')).mockResolvedValueOnce({});
  render(<FinancePage user={{ id: 'manager', role: 'BRANCH_MANAGER' }} />);
  await screen.findByRole('option', { name: /Sửa loa/ });
  fireEvent.change(screen.getByLabelText(/Hạng mục chi phí/), { target: { value: category.id } });
  expect(screen.getByText(/Dự kiến phân bổ 4 tháng/)).toBeInTheDocument();
  fireEvent.input(screen.getByLabelText(/Số tiền/), { target: { value: '3500000' } });
  fireEvent.change(screen.getByLabelText(/Người nhận tiền/), { target: { value: 'Nhà cung cấp' } });
  fireEvent.change(screen.getByLabelText(/Ngân hàng người nhận/), { target: { value: 'MB' } });
  fireEvent.change(screen.getByLabelText(/Số tài khoản người nhận/), { target: { value: '0010123' } });
  fireEvent.change(screen.getByLabelText(/Nội dung/), { target: { value: request.description } });
  const invoice = new File(['invoice'], 'invoice.pdf', { type: 'application/pdf' });
  const proof = new File(['quote'], 'quote.pdf', { type: 'application/pdf' });
  fireEvent.change(screen.getByLabelText(/Hóa đơn\/ảnh chứng minh/), { target: { files: [invoice] } });
  fireEvent.change(screen.getByLabelText(/Chứng từ\/báo giá/), { target: { files: [proof] } });
  const submit = screen.getByRole('button', { name: 'Gửi đề nghị thanh toán' });
  fireEvent.click(submit);
  await screen.findByRole('alert');
  expect(financeApi.uploadRequestAttachment).not.toHaveBeenCalled();
  fireEvent.click(submit);
  expect(await screen.findByText(/Đã gửi đề nghị sang quản lý cấp cao.*Có tệp chưa tải lên/)).toBeInTheDocument();
  const row = within((await screen.findByText(request.description)).closest('tr'));
  fireEvent.click(row.getByText('Bổ sung chứng từ'));
  const invoiceInput = row.getByLabelText('Bổ sung hóa đơn');
  fireEvent.change(invoiceInput, { target: { files: [invoice] } });
  fireEvent.click(within(invoiceInput.closest('form')).getByRole('button', { name: 'Lưu chứng từ' }));
  expect(await screen.findByText('Đã lưu chứng từ trên hệ thống.')).toBeInTheDocument();
  expect(financeApi.uploadRequestAttachment.mock.calls).toEqual([
    ['new-req', 'INVOICE', invoice], ['new-req', 'TRANSFER_PROOF', proof], ['new-req', 'INVOICE', invoice],
  ]);
  expect(financeApi.createRequest).toHaveBeenCalledTimes(2);
});

test('submits receipt-backed reimbursement with the selected order totals instead of recipient input', async () => {
  financeApi.load.mockResolvedValue({
    categories: [{ id: 'ingredients', name: 'Nguyên liệu', category_group: 'INGREDIENTS', reimbursement_allowed: true }],
    stockReceipts: [{ id: 'one', code: 'NK-01', amount: 1700000 }, { id: 'two', code: 'NK-02', amount: 1600000 }],
    reimbursementRecipient: { beneficiaryName: 'Nguyễn Hà', bankName: 'VCB', bankAccount: '0123' },
  });
  financeApi.createRequest.mockResolvedValue({ id: 'refund', status: 'WAITING_HEAD_OFFICE' });
  render(<FinancePage user={{ role: 'BRANCH_MANAGER', username: 'manager' }} />);
  fireEvent.click(screen.getByRole('button', { name: 'Hoàn ứng tiền đã chi' }));
  await screen.findByRole('option', { name: /Nguyên liệu/ });
  fireEvent.change(screen.getByLabelText(/Hạng mục chi phí/), { target: { value: 'ingredients' } });
  for (const label of [/NK-01/, /NK-02/, /NK-02/, /NK-02/]) {
    fireEvent.click(screen.getByRole('checkbox', { name: label }));
  }
  expect(screen.getByLabelText(/Số tiền/)).toHaveValue('3.300.000');
  fireEvent.click(screen.getByRole('button', { name: 'Gửi đề nghị hoàn ứng' }));
  expect(await screen.findByText(/Đã gửi đề nghị sang quản lý cấp cao/)).toBeInTheDocument();
  expect(financeApi.createRequest).toHaveBeenCalledWith({
    kind: 'REIMBURSEMENT', categoryId: 'ingredients', amount: 3300000, description: '', receiptIds: ['one', 'two'],
  });
});

describe('accountant review and payment', () => {
  const request = {
    id: 'request-1', branch_id: 'branch-a', branch_name: 'Cơ sở A',
    kind: 'PAYMENT', origin: 'BRANCH_MANAGER', status: 'WAITING_ACCOUNTANT',
    expense_on: '2026-11-01', amount: 600000, description: 'Chi sửa điều hòa',
    beneficiary_name: 'Nhà cung cấp',
  };

  function loadRequest(overrides = {}) {
    financeApi.load.mockResolvedValue({ requests: [{ ...request, ...overrides }] });
    return render(<FinancePage user={{ role: 'ACCOUNTANT' }} />);
  }

  test('requires a rejection reason, then records it and reloads', async () => {
    financeApi.review.mockResolvedValue({});
    loadRequest();
    fireEvent.click(await screen.findByRole('button', { name: 'Từ chối' }));
    const dialog = within(screen.getByRole('dialog', { name: /Xác nhận từ chối/ }));
    const reason = dialog.getByLabelText(/Lý do từ chối/);
    const submit = dialog.getByRole('button', { name: 'Xác nhận từ chối' });
    fireEvent.change(reason, { target: { value: '  ' } });
    fireEvent.click(submit);
    expect(await screen.findByText('Vui lòng nhập lý do từ chối.')).toBeInTheDocument();
    expect(financeApi.review).not.toHaveBeenCalled();
    fireEvent.change(reason, { target: { value: 'Thiếu báo giá' } });
    fireEvent.click(submit);
    expect(await screen.findByText('Đã từ chối đề nghị.')).toBeInTheDocument();
    expect(financeApi.review).toHaveBeenCalledWith('ACCOUNTANT', 'request-1', false, 'Thiếu báo giá');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(financeApi.load).toHaveBeenCalledTimes(2);
  });

  test('requires recipient details for bank payment and allows cash with evidence', async () => {
    financeApi.approveAndPay.mockResolvedValue({});
    const { container } = loadRequest();
    fireEvent.click(await screen.findByRole('button', { name: 'Duyệt' }));
    const dialog = within(screen.getByRole('dialog', { name: /Xác nhận duyệt/ }));
    const confirm = dialog.getByRole('button', { name: 'Xác nhận duyệt và chi trả' });
    const method = dialog.getByLabelText(/Trả bằng phương thức/);
    const proof = new File(['payment'], 'receipt.pdf', { type: 'application/pdf' });

    expect(confirm).toBeDisabled();
    fireEvent.change(method, { target: { value: 'BANK' } });
    expect(dialog.getByRole('status')).toHaveTextContent(/cần bổ sung thông tin nhận tiền/);
    expect(dialog.getByLabelText(/Số tài khoản người nhận/)).toHaveAttribute('readonly');
    fireEvent.change(container.querySelector('input[type="file"][name="proof"]'), { target: { files: [proof] } });
    expect(confirm).toBeDisabled();
    fireEvent.change(method, { target: { value: 'CASH' } });
    expect(dialog.queryByRole('status')).not.toBeInTheDocument();
    fireEvent.change(dialog.getByLabelText(/Mã phiếu chi/), { target: { value: 'PC-20' } });
    fireEvent.change(dialog.getByLabelText(/Ghi chú duyệt/), { target: { value: 'Chi tại quầy' } });
    fireEvent.click(confirm);
    expect(await screen.findByText(/Đã duyệt và ghi nhận thanh toán/)).toBeInTheDocument();
    expect(financeApi.approveAndPay).toHaveBeenCalledWith(
      'request-1', 'Chi tại quầy', 'PC-20', proof, 'CASH', '', '', null, null
    );
  });

  test('pays a previously approved expense with its saved bank and allocation details', async () => {
    financeApi.pay.mockResolvedValue({});
    loadRequest({
      status: 'APPROVED_TO_PAY', bank_account: '001102', bank_name: 'MB',
      recognition_mode: 'ALLOCATED', allocation_months: 3,
      allocations: [{ id: 'allocation-1', period_month: '2026-11-01', amount: 200000 }],
    });
    const table = within(screen.getByRole('region', { name: 'Đề nghị chờ xử lý của kế toán' }));
    const allocation = await table.findByRole('button', { name: 'Phân bổ 3 tháng' });
    fireEvent.click(allocation);
    expect(allocation).toHaveAttribute('aria-expanded', 'true');
    expect(table.getByText(/^200\.000\s*₫$/)).toBeInTheDocument();
    fireEvent.click(allocation);
    fireEvent.change(table.getByLabelText(/Trả bằng phương thức/), { target: { value: 'BANK' } });
    expect(table.getByLabelText('Số tài khoản người nhận')).toHaveValue('001102');
    expect(table.getByLabelText('Ngân hàng người nhận')).toHaveValue('MB');
    const proof = new File(['transfer'], 'transfer.pdf', { type: 'application/pdf' });
    const submit = table.getByRole('button', { name: 'Ghi nhận đã thanh toán' });
    expect(submit).toBeDisabled();
    fireEvent.change(table.getByLabelText('Chứng từ chuyển khoản đã thanh toán'), { target: { files: [proof] } });
    fireEvent.change(table.getByPlaceholderText('Mã giao dịch (nếu có)'), { target: { value: 'TX-01' } });
    fireEvent.click(submit);
    expect(await screen.findByText('Đã ghi nhận thanh toán và trừ quỹ.')).toBeInTheDocument();
    expect(financeApi.pay).toHaveBeenCalledWith(
      'request-1', 'TX-01', proof, 'BANK', '001102', 'MB', 3, '2026-11-01'
    );
  });
});

describe('finance transfer and supporting documents', () => {
  const transfer = {
    id: 'fund-1', code: 'F-001', sent_on: '2026-11-03', amount: 2000000,
    sent_by_name: 'Quản lý A', transfer_reference: 'TRF-001', status: 'WAITING_CONFIRMATION',
  };
  const invoice = new File(['receipt'], 'invoice.pdf', { type: 'application/pdf' });

  test('saves a head-office transfer even if its proof upload fails, then uploads proof from history', async () => {
    financeApi.load.mockResolvedValueOnce({}).mockResolvedValue({ fundTransfers: [transfer] });
    financeApi.sendFund.mockResolvedValue({ id: 'fund-1' });
    financeApi.uploadFundProof.mockRejectedValueOnce(new Error('offline')).mockResolvedValue({});
    render(<FinancePage user={{ role: 'HEAD_OFFICE_MANAGER' }} />);
    fireEvent.click(await screen.findByRole('button', { name: 'Cấp Quỹ kế toán' }));
    const dialog = within(screen.getByRole('dialog', { name: 'Cấp Quỹ kế toán' }));
    fireEvent.input(dialog.getByLabelText(/Số tiền chuyển/), { target: { value: '2000000' } });
    fireEvent.change(dialog.getByLabelText(/Ngày gửi/), { target: { value: '2026-11-03' } });
    fireEvent.change(dialog.getByLabelText('Mã giao dịch ngân hàng'), { target: { value: 'TRF-001' } });
    fireEvent.change(dialog.getByLabelText(/Chứng từ chuyển khoản/), { target: { files: [invoice] } });
    fireEvent.click(dialog.getByRole('button', { name: 'Gửi yêu cầu cho kế toán' }));
    expect(await screen.findByText(/Yêu cầu đã gửi, nhưng chứng từ chưa tải lên được/)).toBeInTheDocument();
    expect(financeApi.sendFund).toHaveBeenCalledWith({ amount: '2000000', sentOn: '2026-11-03', reference: 'TRF-001' });
    expect(screen.queryByRole('dialog', { name: 'Cấp Quỹ kế toán' })).not.toBeInTheDocument();

    const table = within(screen.getByRole('table', { name: 'Danh sách yêu cầu chuyển tiền' }));
    fireEvent.change(table.getByLabelText('Chọn chứng từ chuyển tiền'), { target: { files: [invoice] } });
    fireEvent.click(table.getByRole('button', { name: 'Tải chứng từ' }));
    expect(await screen.findByText('Đã lưu chứng từ trên hệ thống.')).toBeInTheDocument();
    expect(financeApi.uploadFundProof).toHaveBeenNthCalledWith(2, 'fund-1', invoice);
    expect(financeApi.sendFund).toHaveBeenCalledTimes(1);
  });

  test('records receipt only after the accountant confirms the identified transfer', async () => {
    mockFinanceSearch = '?section=payments';
    financeApi.load.mockResolvedValue({ fundTransfers: [transfer] });
    financeApi.confirmFund.mockResolvedValue({});
    const showModal = HTMLDialogElement.prototype.showModal;
    const close = HTMLDialogElement.prototype.close;
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    try {
      render(<FinancePage user={{ role: 'ACCOUNTANT' }} />);
      const received = await screen.findByRole('button', { name: 'Đã nhận' });
      fireEvent.click(received);
      const dialog = screen.getByRole('dialog', { name: 'Xác nhận đã nhận tiền?' });
      expect(dialog).toHaveTextContent('F-001');
      dialog.returnValue = 'cancel';
      fireEvent(dialog, new Event('close'));
      expect(financeApi.confirmFund).not.toHaveBeenCalled();
      fireEvent.click(received);
      dialog.returnValue = 'confirm';
      fireEvent(dialog, new Event('close'));
      expect(await screen.findByText(/Đã xác nhận nhận tiền/)).toBeInTheDocument();
      expect(financeApi.confirmFund).toHaveBeenCalledWith('fund-1');
    } finally {
      HTMLDialogElement.prototype.showModal = showModal;
      HTMLDialogElement.prototype.close = close;
    }
  });

  test('lets a branch manager complete only the missing recipient information and attach the missing invoice', async () => {
    financeApi.load.mockResolvedValue({ requests: [{
      id: 'request-1', code: 'EXP-01', status: 'WAITING_ACCOUNTANT', kind: 'PAYMENT', origin: 'BRANCH_MANAGER',
      branch_name: 'Cơ sở A', description: 'Chi bảo trì', requested_by: 'manager',
      bank_account: '0010', beneficiary_name: 'Nhà cung cấp', amount: 850000,
    }] });
    financeApi.fillRequestRecipient.mockResolvedValue({});
    financeApi.uploadRequestAttachment.mockResolvedValue({});
    render(<FinancePage user={{ id: 'manager', role: 'BRANCH_MANAGER' }} />);
    const row = within((await screen.findByText('Chi bảo trì')).closest('tr'));
    fireEvent.click(row.getByText('Bổ sung thông tin nhận tiền'));
    expect(row.queryByLabelText('Số tài khoản người nhận')).not.toBeInTheDocument();
    fireEvent.change(row.getByLabelText('Ngân hàng người nhận'), { target: { value: 'MB' } });
    fireEvent.click(row.getByRole('button', { name: 'Lưu thông tin nhận tiền' }));
    expect(await screen.findByText('Đã bổ sung thông tin nhận tiền.')).toBeInTheDocument();
    expect(financeApi.fillRequestRecipient).toHaveBeenCalledWith('request-1', { bankName: 'MB', bankAccount: null });

    fireEvent.click(row.getByText('Bổ sung chứng từ'));
    const documentInput = row.getByLabelText('Bổ sung hóa đơn');
    const invoiceForm = within(documentInput.closest('form'));
    fireEvent.change(documentInput, { target: { files: [invoice] } });
    fireEvent.click(invoiceForm.getByRole('button', { name: 'Lưu chứng từ' }));
    expect(await screen.findByText('Đã lưu chứng từ trên hệ thống.')).toBeInTheDocument();
    expect(financeApi.uploadRequestAttachment).toHaveBeenCalledWith('request-1', 'INVOICE', invoice);
  });
});
