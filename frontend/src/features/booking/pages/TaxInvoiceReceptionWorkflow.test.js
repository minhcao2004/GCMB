import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { authApi } from '../../auth/services/authApi';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import TaxInvoicePage from './TaxInvoicePage';

const mockNavigate = jest.fn();
let mockBooking;
jest.mock('react-router-dom', () => ({
  useNavigate: () => mockNavigate,
  useSearchParams: () => [new URLSearchParams(mockBooking ? { booking: mockBooking } : {})],
}));
jest.mock('../../auth/services/authApi', () => ({
  authApi: { me: jest.fn(), logout: jest.fn() },
  apiErrors: (error) => error.fields || { form: error.message },
}));
jest.mock('../services/taxInvoiceApi', () => ({
  ...jest.requireActual('../services/taxInvoiceApi'),
  taxInvoiceApi: { detail: jest.fn(), list: jest.fn(), lookupTaxCode: jest.fn(), create: jest.fn(),
    updateBuyer: jest.fn(), update: jest.fn(), read: jest.fn(), meInvoiceConfig: jest.fn(), meInvoiceTemplates: jest.fn() },
}));
jest.mock('../../../api/client', () => ({}));
jest.mock('./BookingManagementPage', () => ({ AppShell: ({ children, onLogout }) => (
  <><button type="button" onClick={onLogout}>Đăng xuất</button>{children}</>
) }));
jest.mock('../components/CheckoutReceipt', () => ({ __esModule: true, default: () => <div>Phiếu thanh toán</div> }));

const booking = { bookingId: 'booking-1', bookingCode: 'BK-101', customer: 'Khách đặt phòng', branchName: 'Hoa Bằng',
  bill: { id: 'bill-1', number: 'HD-101', status: 'SETTLED' }, request: null };
const buyer = { buyerName: 'Công ty Kiểm thử', taxCode: '0100000000', buyerAddress: 'Hà Nội',
  contactEmail: 'buyer@example.invalid', note: 'Gửi trước 18 giờ', status: 'REQUESTED', version: 2 };

beforeEach(() => {
  jest.resetAllMocks();
  mockBooking = booking.bookingId;
  authApi.me.mockResolvedValue({ role: 'RECEPTIONIST', branchName: 'Hoa Bằng' });
  taxInvoiceApi.detail.mockResolvedValue(booking);
  taxInvoiceApi.list.mockResolvedValue([]);
  taxInvoiceApi.read.mockResolvedValue(undefined);
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({ provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'production', ready: true });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([]);
});

test('looks up a business code, clears autofilled fields when the code changes and confirms submission', async () => {
  taxInvoiceApi.lookupTaxCode.mockResolvedValue({ taxCode: '0100000000-001', buyerName: 'Công ty cũ', buyerAddress: 'Địa chỉ cũ' });
  taxInvoiceApi.create.mockResolvedValue({ ...booking, request: buyer });
  render(<TaxInvoicePage />);

  const code = await screen.findByLabelText(/Mã số thuế hoặc số định danh/);
  fireEvent.change(code, { target: { value: '0100000000001' } });
  fireEvent.blur(code);
  expect(await screen.findByDisplayValue('Công ty cũ')).toBeInTheDocument();
  expect(taxInvoiceApi.lookupTaxCode).toHaveBeenCalledWith(booking.bookingId, '0100000000-001', expect.any(AbortSignal));
  fireEvent.change(code, { target: { value: buyer.taxCode } });
  expect(screen.getByLabelText(/Người mua \/ đơn vị/)).toHaveValue(booking.customer);
  expect(screen.getByLabelText(/Địa chỉ người mua/)).toHaveValue('');
  fireEvent.change(screen.getByLabelText(/Người mua \/ đơn vị/), { target: { value: buyer.buyerName } });
  fireEvent.change(screen.getByLabelText(/Địa chỉ người mua/), { target: { value: buyer.buyerAddress } });
  fireEvent.change(screen.getByLabelText(/Email nhận hóa đơn/), { target: { value: buyer.contactEmail } });
  fireEvent.change(screen.getByLabelText(/Yêu cầu bổ sung của khách/), { target: { value: buyer.note } });
  fireEvent.click(screen.getByRole('button', { name: 'Kiểm tra thông tin' }));
  expect(screen.getByText(/Xác nhận tạo yêu cầu hóa đơn cho BK-101/)).toBeInTheDocument();
  expect(taxInvoiceApi.create).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Quay lại', exact: true }));
  fireEvent.click(screen.getByRole('button', { name: 'Kiểm tra thông tin' }));
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận gửi kế toán' }));

  expect(await screen.findByText(/Yêu cầu đã gửi kế toán/)).toBeInTheDocument();
  expect(taxInvoiceApi.create).toHaveBeenCalledWith(booking.bookingId, expect.objectContaining({
    buyerName: buyer.buyerName, buyerAddress: buyer.buyerAddress, contactEmail: buyer.contactEmail, taxCode: buyer.taxCode, note: buyer.note,
  }));
  fireEvent.click(screen.getByRole('button', { name: 'Quay lại thanh toán' }));
  expect(mockNavigate).toHaveBeenLastCalledWith('/le-tan/bills/bill-1');
});

test('keeps editable buyer details and permits retry after a mismatched lookup', async () => {
  taxInvoiceApi.lookupTaxCode.mockResolvedValueOnce({ taxCode: '0000000001' }).mockRejectedValueOnce({ fields: { taxCode: 'Nhà cung cấp đang bận' } });
  render(<TaxInvoicePage />);
  const code = await screen.findByLabelText(/Mã số thuế hoặc số định danh/);
  fireEvent.change(code, { target: { value: '012345678901' } });
  expect(screen.getByRole('button', { name: 'Tra cứu mã số thuế' })).toBeDisabled();
  fireEvent.change(code, { target: { value: buyer.taxCode } });
  fireEvent.click(screen.getByRole('button', { name: 'Tra cứu mã số thuế' }));
  expect(await screen.findByText(/Kết quả tra cứu không khớp/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
  expect(await screen.findByText('Nhà cung cấp đang bận')).toBeInTheDocument();
  expect(screen.getByLabelText(/Người mua \/ đơn vị/)).toHaveValue(booking.customer);
});

test('filters requests by accent-insensitive branch search and opens the selected booking', async () => {
  mockBooking = undefined;
  taxInvoiceApi.list.mockResolvedValue([{ ...booking, deliveryResult: 'EMAIL' },
    { bookingId: 'second', bookingCode: 'BK-102', customer: 'Khách khác', branchName: 'Thanh Xuân', eInvoice: { state: 'SIMULATED' } }]);
  render(<TaxInvoicePage />);
  expect(await screen.findByText('Chờ phát hành hóa đơn')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Tìm yêu cầu'), { target: { value: 'hoa bang' } });
  expect(screen.getByText('Đã gửi qua email')).toBeInTheDocument();
  expect(screen.queryByText('BK-102')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Chi tiết' }));
  expect(mockNavigate).toHaveBeenCalledWith('/le-tan/hoa-don-thue?booking=booking-1');
  fireEvent.change(screen.getByLabelText('Tìm yêu cầu'), { target: { value: 'khác biệt' } });
  expect(screen.getByText(/Không tìm thấy kết quả phù hợp/)).toBeInTheDocument();
});

test('opening a request marks it read and allows accounting to edit the buyer before issuance', async () => {
  authApi.me.mockResolvedValue({ role: 'ACCOUNTANT' });
  taxInvoiceApi.detail.mockResolvedValue({ ...booking, request: buyer, history: [
    { action: 'CREATE_TAX_INVOICE_REQUEST', createdAt: '2026-12-01T02:00:00Z', data: JSON.stringify(buyer) },
    { action: 'RESULT_SEPAY_RESEND', createdAt: '2026-12-01T03:00:00Z', data: JSON.stringify({ status: 'SMTP_ACCEPTED' }) },
  ] });
  taxInvoiceApi.updateBuyer.mockResolvedValue({ ...booking, request: { ...buyer, buyerName: 'Đơn vị mới', version: 3 } });
  render(<TaxInvoicePage accounting />);
  fireEvent.click(await screen.findByRole('button', { name: 'Sửa thông tin' }));
  expect(taxInvoiceApi.read).toHaveBeenCalledWith(booking.bookingId);
  fireEvent.change(screen.getByLabelText(/Người mua \/ đơn vị/), { target: { value: 'Đơn vị mới' } });
  fireEvent.click(screen.getByRole('button', { name: 'Kiểm tra thông tin' }));
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận cập nhật' }));
  expect(await screen.findByText('Đơn vị mới')).toBeInTheDocument();
  expect(taxInvoiceApi.updateBuyer).toHaveBeenCalledWith(booking.bookingId, expect.objectContaining({ version: 2, buyerName: 'Đơn vị mới' }));
  expect(screen.queryByLabelText('Trạng thái xử lý')).not.toBeInTheDocument();
  expect(taxInvoiceApi.update).not.toHaveBeenCalled();
  expect(taxInvoiceApi.read).toHaveBeenCalledTimes(1);
});

test('an issued sandbox invoice cannot be recorded as delivered to the customer', async () => {
  authApi.me.mockResolvedValue({ role: 'ACCOUNTANT' });
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({ provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox', ready: true });
  taxInvoiceApi.detail.mockResolvedValue({ ...booking, request: { ...buyer, status: 'ISSUED',
    eInvoice: { provider: 'SEPAY_EINVOICE', state: 'ISSUED', environment: 'sandbox' } } });
  render(<TaxInvoicePage accounting />);
  expect(await screen.findByText(/Lịch sử email Sandbox/)).toBeInTheDocument();
  expect(screen.queryByText('Ghi nhận giao khách')).not.toBeInTheDocument();
  expect(screen.queryByLabelText('Trạng thái xử lý')).not.toBeInTheDocument();
});

test('accounting confirms direct delivery after SePay issues a production invoice', async () => {
  authApi.me.mockResolvedValue({ role: 'ACCOUNTANT' });
  const request = { ...buyer, version: 3, status: 'ISSUED',
    eInvoice: { provider: 'SEPAY_EINVOICE', state: 'ISSUED', environment: 'production' } };
  taxInvoiceApi.detail.mockResolvedValue({ ...booking, request });
  taxInvoiceApi.update.mockResolvedValue({ ...booking, request: { ...request, version: 4, deliveryResult: 'DIRECT', status: 'DELIVERED' } });
  render(<TaxInvoicePage accounting />);
  fireEvent.click(await screen.findByText('Ghi nhận giao khách'));
  expect(screen.queryByRole('button', { name: 'Sửa thông tin' })).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Trạng thái xử lý'), { target: { value: 'RESULT:DIRECT' } });
  fireEvent.click(screen.getByRole('button', { name: 'Kiểm tra thông tin' }));
  expect(taxInvoiceApi.update).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận cập nhật' }));
  await waitFor(() => expect(taxInvoiceApi.update).toHaveBeenCalledWith(booking.bookingId,
    { version: 3, deliveryResult: 'DIRECT', status: 'DELIVERED' }));
  expect(await screen.findByText('Đã cập nhật yêu cầu hóa đơn thuế.')).toBeInTheDocument();
});

test('withholds issuance before settlement and redirects accounts outside the requested role', async () => {
  taxInvoiceApi.detail.mockResolvedValue({ ...booking, bill: null });
  const { unmount } = render(<TaxInvoicePage />);
  expect(await screen.findByText(/Có thể gửi yêu cầu hóa đơn thuế sau khi thanh toán/)).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Kiểm tra thông tin' })).not.toBeInTheDocument();
  unmount();
  authApi.me.mockResolvedValue({ role: 'BRANCH_MANAGER', destination: '/qlcs' });
  render(<TaxInvoicePage />);
  await waitFor(() => expect(mockNavigate).toHaveBeenCalledWith('/qlcs', { replace: true }));
});
