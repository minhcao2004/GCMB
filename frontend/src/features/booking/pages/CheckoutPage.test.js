import '@testing-library/jest-dom';
import { fireEvent, render, screen, within, waitFor } from '@testing-library/react';
import { authApi } from '../../auth/services/authApi';
import { checkoutApi } from '../services/checkoutApi';
import CheckoutPage from './CheckoutPage';

const mockNavigate = jest.fn();
const mockParams = jest.fn();
jest.mock('react-router-dom', () => ({
  useNavigate: () => mockNavigate,
  useParams: () => mockParams(),
}));
jest.mock('../../auth/services/authApi', () => ({ authApi: { me: jest.fn() } }));
jest.mock('../services/checkoutApi', () => ({ checkoutApi: { bill: jest.fn(), preview: jest.fn(), complete: jest.fn(), vatQuote: jest.fn(), issue: jest.fn() } }));
jest.mock('./BookingManagementPage', () => ({ AppShell: ({ children }) => children }));

const bill = {
  id: 'bill-1',
  number: 'HD-DEMO',
  status: 'SETTLED',
  customer: 'Khách minh họa',
  receiptEmployeeName: 'Nguyễn Văn A',
  receiptEmployeeCode: 'NV-012',
  room: '402 · Hongkong',
  branchName: 'GenZ Cinema Nhật Chiêu',
  branchPhone: '0838408881',
  branchTimezone: 'Asia/Ho_Chi_Minh',
  checkin: '2026-11-26T17:33:00Z',
  checkoutAt: '2026-11-26T23:50:00Z',
  grossAmount: 323000,
  discountAmount: 2500,
  amount: 320500,
  roundingAdjustment: 500,
  depositApplied: 20000,
  paid: 301000,
  remaining: 0,
  lines: [{ category: 'ROOM', description: 'Combo Premium Queen', quantity: 1, unitPrice: 323000, amount: 323000 }],
  payments: [{ method: 'CASH', amount: 100000 }, { method: 'BANK_TRANSFER', amount: 201000 }],
};

beforeEach(() => {
  jest.clearAllMocks();
  authApi.me.mockResolvedValue({ role: 'RECEPTIONIST', branchName: 'Tên cơ sở trong phiên' });
  mockParams.mockReturnValue({ billId: 'bill-1' });
});

test('requires F&B classification and server VAT quote before collecting payment', async () => {
  mockParams.mockReturnValue({ bookingId: 'booking-vat' });
  checkoutApi.preview.mockResolvedValue({ amount: 120000, depositBalance: 20000, vatRequired: true,
    vatPolicy: { priceBasis: 'INCLUSIVE', roomPriceBasis: 'INCLUSIVE' },
    checkoutAt: '2026-12-02T05:00:00Z', quoteToken: 'token', overtimeAmount: 0,
    lines: [{ category: 'ROOM', taxKey: 'ROOM:room', description: 'Tiền phòng', quantity: 1, amount: 100000 },
      { category: 'FNB', taxKey: 'FNB:food', description: 'Đồ uống', quantity: 1, amount: 20000 }] });
  checkoutApi.vatQuote.mockResolvedValue({ vatAmount: 0, amount: 120000, payableAmount: 100000 });
  checkoutApi.issue.mockResolvedValue({ id: 'vat-bill' });
  render(<CheckoutPage />);
  fireEvent.click(await screen.findByRole('checkbox', { name: 'Đã kiểm tra phòng và xác nhận các khoản phí' }));
  expect(screen.getByRole('button', { name: 'Tiếp tục thanh toán' })).toBeDisabled();
  expect(checkoutApi.vatQuote).not.toHaveBeenCalled();
  expect(screen.getByText('CÒN PHẢI THANH TOÁN').parentElement).toHaveTextContent('100.000đ');
  const foodOrders = within(screen.getByRole('heading', { name: '2 Order F&B' }).parentElement);
  expect(foodOrders.getByText('Đồ uống')).toBeInTheDocument();
  expect(foodOrders.queryByRole('combobox')).not.toBeInTheDocument();
  const vatSection = within(screen.getByRole('region', { name: 'Phân loại VAT cho F&B trước thanh toán' }));
  fireEvent.change(vatSection.getByRole('combobox', { name: 'Phân loại thuế: Đồ uống' }), { target: { value: 'FNB_EXCLUDED' } });
  await waitFor(() => expect(screen.getByRole('button', { name: 'Tiếp tục thanh toán' })).toBeEnabled());
  expect(screen.getByText('VAT (đã bao gồm trong giá dịch vụ)').parentElement).toHaveTextContent('0đ');
  fireEvent.click(screen.getByRole('button', { name: 'Tiếp tục thanh toán' }));
  await waitFor(() => expect(checkoutApi.issue).toHaveBeenCalledWith('booking-vat', expect.objectContaining({
    payableAmount: 100000, vatProfiles: { 'FNB:food': 'FNB_EXCLUDED' },
  })));
});

test('prints the settled bill with its own branch and recorded payment amounts', async () => {
  checkoutApi.bill.mockResolvedValue(bill);
  const print = jest.spyOn(window, 'print').mockImplementation(() => {});
  try {
    render(<CheckoutPage />);
    const button = await screen.findByRole('button', { name: 'In phiếu thanh toán' });
    const receipt = within(screen.getByRole('article', { name: 'Phiếu tính tiền' }));

    expect(receipt.getByText(bill.branchName)).toBeInTheDocument();
    expect(receipt.queryByText('Tên cơ sở trong phiên')).toBeNull();
    expect(receipt.getByText(`Hotline ${bill.branchPhone}`)).toBeInTheDocument();
    expect(receipt.getByText(bill.receiptEmployeeName).parentElement)
      .toHaveTextContent('Nhân viên Nguyễn Văn A · Mã NV NV-012');
    expect(receipt.getByText('Giờ vào 00:33')).toBeInTheDocument();
    expect(receipt.getByText('Giờ ra 06:50')).toBeInTheDocument();
    expect(receipt.getByRole('columnheader', { name: 'Đơn giá' })).toBeInTheDocument();
    expect(receipt.getByText('F&B').parentElement).toHaveTextContent('0đ');
    expect(receipt.getByText('Phụ phí').parentElement).toHaveTextContent('0đ');
    expect(receipt.queryByText('VAT', { exact: true })).not.toBeInTheDocument();
    expect(receipt.queryByText('Điều chỉnh làm tròn')).not.toBeInTheDocument();
    expect(receipt.getByText('Tổng cộng').parentElement).toHaveTextContent('321.000đ');
    expect(receipt.getByText('Tiền cọc đã áp dụng').parentElement).toHaveTextContent('20.000đ');
    expect(receipt.getByText('Tiền mặt').parentElement).toHaveTextContent('100.000đ');
    expect(receipt.getByText('Chuyển khoản').parentElement).toHaveTextContent('201.000đ');
    fireEvent.click(button);
    expect(print).toHaveBeenCalledTimes(1);
  } finally {
    print.mockRestore();
  }
});

test('prints VAT-inclusive food and surcharge subtotals with no VAT added on the receipt', async () => {
  const food = { category: 'FNB', description: 'Đồ uống', quantity: 1, unitPrice: 20000, amount: 20000 };
  const room = { category: 'ROOM', description: 'Tiền phòng', quantity: 1, unitPrice: 108000, amount: 108000 };
  const surcharge = { category: 'SURCHARGE', description: 'Phụ thu thiết bị', quantity: 1, unitPrice: 10000, amount: 10000 };
  checkoutApi.bill.mockResolvedValue({ ...bill, amount: 126720, grossAmount: 138000, discountAmount: 13800,
    vatAmount: 2520, vatSnapshot: { roomPriceBasis: 'INCLUSIVE', totalVatAmount: 9720 }, roundingAdjustment: 0,
    lines: [room, food, surcharge], paymentReceipt: { grossAmount: 140800, discountAmount: 14080, vatAddedAmount: 0,
      lines: [room, { ...food, unitPrice: 22000, amount: 22000 }, { ...surcharge, unitPrice: 10800, amount: 10800 }] } });
  render(<CheckoutPage />);

  const receipt = within(await screen.findByRole('article', { name: 'Phiếu tính tiền' }));
  expect(receipt.getByRole('row', { name: /Tiền phòng/ })).toHaveTextContent('108.000');
  expect(receipt.getByRole('row', { name: /Đồ uống/ })).toHaveTextContent('22.000');
  expect(receipt.getByText('F&B').parentElement).toHaveTextContent('22.000đ');
  expect(receipt.getByText('Phụ phí').parentElement).toHaveTextContent('10.800đ');
  expect(receipt.getByText('Tổng tiền hàng').parentElement).toHaveTextContent('140.800đ');
  expect(receipt.getByText('Giảm giá').parentElement).toHaveTextContent('−14.080đ');
  expect(receipt.queryByText('VAT', { exact: true })).not.toBeInTheDocument();
  expect(receipt.getByText('(VAT đã bao gồm trong giá dịch vụ)')).toBeInTheDocument();
  expect(receipt.getByText('Tổng cộng').parentElement).toHaveTextContent('126.720đ');
});

test('prints nonzero VAT on a bill with the previous tax snapshot format', async () => {
  checkoutApi.bill.mockResolvedValue({ ...bill, preTaxAmount: 296500,
    vatAmount: '24000', vatSnapshot: { totalVatAmount: 24000 } });
  render(<CheckoutPage />);

  const receipt = within(await screen.findByRole('article', { name: 'Phiếu tính tiền' }));
  expect(receipt.getByText('Tiền trước VAT sau giảm giá').parentElement).toHaveTextContent('296.500đ');
  expect(receipt.getByText('VAT', { exact: true }).parentElement).toHaveTextContent('24.000đ');
  expect(receipt.getByText('Tổng cộng').parentElement).toHaveTextContent('321.000đ');
});

test('shows the payment form and amount due without a zero added VAT row', async () => {
  checkoutApi.bill.mockResolvedValue({
    ...bill, status: 'ISSUED', payments: [], remaining: 301000, paid: 0,
    vatSnapshot: { roomPriceBasis: 'INCLUSIVE' },
    paymentReceipt: { grossAmount: bill.grossAmount, discountAmount: bill.discountAmount, lines: bill.lines, vatAddedAmount: 0 },
  });
  render(<CheckoutPage />);

  expect(await screen.findByRole('heading', { name: 'Phương thức thanh toán' })).toBeInTheDocument();
  const summary = within(screen.getByRole('complementary'));
  expect(summary.queryByText('VAT cộng thêm')).not.toBeInTheDocument();
  expect(summary.getByText('CÒN PHẢI THANH TOÁN').parentElement).toHaveTextContent('301.000đ');
  expect(screen.queryByRole('button', { name: 'In hóa đơn' })).toBeNull();
  expect(screen.queryByRole('article', { name: 'Phiếu tính tiền' })).toBeNull();
});

test('allows issuing a bill when the deposit exceeds it', async () => {
  mockParams.mockReturnValue({ bookingId: 'booking-1' });
  checkoutApi.preview.mockResolvedValue({ amount: 100000, depositBalance: 120000, lines: bill.lines });
  render(<CheckoutPage />);

  fireEvent.click(await screen.findByRole('checkbox', { name: 'Đã kiểm tra phòng và xác nhận các khoản phí' }));
  expect(screen.getByRole('button', { name: 'Tiếp tục thanh toán' })).toBeEnabled();
  expect(screen.getByText(/Cọc dư 20\.000đ sẽ được gửi Kế toán/)).toBeInTheDocument();
});

test('completes a fully covered bill and shows the pending refund', async () => {
  const coveredBill = { ...bill, amount: 100000, depositApplied: 100000, depositRefundAmount: 20000,
    remaining: 0, paid: 0, payments: [], roundingAdjustment: 0 };
  checkoutApi.bill.mockResolvedValue({ ...coveredBill, status: 'ISSUED' });
  checkoutApi.complete.mockResolvedValue({ ...coveredBill, depositRefundStatus: 'REQUESTED' });
  render(<CheckoutPage />);

  fireEvent.click(await screen.findByRole('button', { name: 'Hoàn tất bill' }));
  expect(await screen.findByText('Chờ hoàn cọc · 20.000đ')).toBeInTheDocument();
  expect(checkoutApi.complete).toHaveBeenCalledWith('bill-1');
});
