import '@testing-library/jest-dom';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { authApi } from '../../auth/services/authApi';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import TaxInvoicePage from './TaxInvoicePage';

jest.mock('./BookingManagementPage', () => ({ AppShell: ({ children }) => children }));
jest.mock('react-router-dom', () => {
  const navigate = jest.fn();
  return { useNavigate: () => navigate, useSearchParams: () => [new URLSearchParams('booking=fixture')] };
});
jest.mock('../../auth/services/authApi', () => ({
  authApi: { me: jest.fn() },
  apiErrors: (error) => error.response?.data?.errors || {},
}));
jest.mock('../services/taxInvoiceApi', () => ({
  ...jest.requireActual('../services/taxInvoiceApi'),
  taxInvoiceApi: { detail: jest.fn(), lookupTaxCode: jest.fn(), create: jest.fn() },
}));

const detail = {
  bookingId: 'fixture', bookingCode: 'BK-FIXTURE', customer: 'Người đặt phòng',
  bill: { status: 'SETTLED', lines: [], number: 'HD-FIXTURE' }, request: null, history: [],
};
const result = { taxCode: '0316794479-001', buyerName: 'Chi nhánh thử', buyerAddress: 'Đà Nẵng' };

beforeEach(() => {
  jest.resetAllMocks();
  authApi.me.mockResolvedValue({ role: 'RECEPTIONIST', readOnly: false });
  taxInvoiceApi.detail.mockResolvedValue(detail);
});

function page() {
  render(<TaxInvoicePage />);
  return screen.findByLabelText(/Mã số thuế hoặc số định danh cá nhân/);
}

test('looks up a complete branch tax code and fills the buyer name and address only', async () => {
  taxInvoiceApi.lookupTaxCode.mockResolvedValue(result);
  const tax = await page();
  fireEvent.change(tax, { target: { value: '0316794479001' } });
  expect(taxInvoiceApi.lookupTaxCode).not.toHaveBeenCalled();
  fireEvent.blur(tax);
  await screen.findByText(/Đã tìm thấy đơn vị/);
  expect(taxInvoiceApi.lookupTaxCode).toHaveBeenCalledWith('fixture', '0316794479-001', expect.any(AbortSignal));
  expect(tax).toHaveValue('0316794479-001');
  expect(screen.getByLabelText(/Người mua \/ đơn vị/)).toHaveValue('Chi nhánh thử');
  expect(screen.getByLabelText(/Địa chỉ người mua/)).toHaveValue('Đà Nẵng');
  expect(screen.getByLabelText(/Email nhận hóa đơn/)).toHaveValue('');
  expect(taxInvoiceApi.create).not.toHaveBeenCalled();

  fireEvent.change(tax, { target: { value: '012345678901' } });
  fireEvent.blur(tax);
  expect(taxInvoiceApi.lookupTaxCode).toHaveBeenCalledTimes(1);
  expect(screen.getByLabelText(/Người mua \/ đơn vị/)).toHaveValue('Người đặt phòng');
  expect(screen.getByLabelText(/Địa chỉ người mua/)).toHaveValue('');
});

test('ignores stale lookup results and allows manual entry after an API error', async () => {
  let finish;
  taxInvoiceApi.lookupTaxCode.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  taxInvoiceApi.lookupTaxCode.mockRejectedValueOnce({ response: { data: { errors: { taxCode: 'Không tìm thấy đơn vị.' } } } });
  const tax = await page();
  fireEvent.change(tax, { target: { value: result.taxCode } });
  fireEvent.click(screen.getByRole('button', { name: 'Tra cứu mã số thuế' }));
  fireEvent.change(tax, { target: { value: '0000000000' } });
  fireEvent.blur(tax);
  expect(await screen.findByText('Không tìm thấy đơn vị.')).toBeInTheDocument();
  await act(async () => { finish(result); });
  expect(screen.getByLabelText(/Người mua \/ đơn vị/)).toHaveValue('Người đặt phòng');
  expect(screen.getByLabelText(/Địa chỉ người mua/)).toBeEnabled();
  expect(taxInvoiceApi.lookupTaxCode.mock.calls[0][2].aborted).toBe(true);
});

test('rejects a lookup response for a different company or branch', async () => {
  taxInvoiceApi.lookupTaxCode.mockResolvedValue({ ...result, taxCode: '0316794479' });
  const tax = await page();
  fireEvent.change(tax, { target: { value: result.taxCode } });
  fireEvent.blur(tax);

  expect(await screen.findByText(/Kết quả tra cứu không khớp mã số thuế đã nhập/)).toBeInTheDocument();
  expect(screen.queryByText(/Đã tìm thấy đơn vị/)).not.toBeInTheDocument();
  expect(screen.getByLabelText(/Người mua \/ đơn vị/)).toHaveValue('Người đặt phòng');
  expect(screen.getByLabelText(/Địa chỉ người mua/)).toHaveValue('');
});

test('retains edits made while the tax lookup is in progress', async () => {
  let finish;
  taxInvoiceApi.lookupTaxCode.mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }));
  const tax = await page();
  fireEvent.change(tax, { target: { value: result.taxCode } });
  fireEvent.blur(tax);
  fireEvent.change(screen.getByLabelText(/Người mua \/ đơn vị/), { target: { value: 'Tên khách xác nhận' } });
  await act(async () => { finish(result); });
  await waitFor(() => expect(screen.getByLabelText(/Địa chỉ người mua/)).toHaveValue('Đà Nẵng'));
  expect(screen.getByLabelText(/Người mua \/ đơn vị/)).toHaveValue('Tên khách xác nhận');
});
