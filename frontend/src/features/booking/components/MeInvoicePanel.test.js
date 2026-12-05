import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import MeInvoicePanel from './MeInvoicePanel';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

jest.mock('../services/taxInvoiceApi', () => ({ taxInvoiceApi: {
  meInvoiceConfig: jest.fn(), meInvoiceTemplates: jest.fn(), meInvoicePreview: jest.fn(),
  meInvoiceIssue: jest.fn(), meInvoiceSync: jest.fn(), meInvoiceView: jest.fn(),
} }));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: () => ({ form: 'Lỗi thử' }) }));

const detail = { bookingId: 'booking', customer: 'Người đặt thử', request: { version: 1, status: 'REQUESTED', eInvoice: {},
  buyerName: 'Đơn vị thử', taxCode: '0100000000', buyerAddress: 'Hà Nội', contactEmail: 'buyer@example.invalid' },
  bill: { status: 'SETTLED', vatSnapshot: { nonInvoiceAmount: 0, lines: [{ sourceKey: 'ROOM:charge', base: 100000, vat: 8000, rate: 8, invoiceEligible: true }] },
    lines: [{ id: 'line', taxKey: 'ROOM:charge', description: 'Tiền phòng', amount: 100000 }] } };
const preview = { previewHash: 'hash', notice: 'MÔ PHỎNG KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ', payload: {
  BuyerLegalName: 'Khách thử', TotalAmountWithoutVATOC: 100000, TotalVATAmountOC: 8000,
  TotalAmountOC: 108000, InvoiceDetail: [{ LineNumber: 1, ItemName: 'Tiền phòng', AmountWithoutVATOC: 100000, VATRateName: '8%', VATAmountOC: 8000 }],
} };

beforeEach(() => {
  jest.clearAllMocks();
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment: 'sandbox', provider: 'MATBAO_SANDBOX', ready: true,
  });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([{ InvSeries: 'C26TAT', TemplateName: 'GTGT' }]);
  taxInvoiceApi.meInvoicePreview.mockResolvedValue(preview);
  taxInvoiceApi.meInvoiceIssue.mockResolvedValue(detail);
});

test('requires a reviewed preview and confirmation before calling the provider', async () => {
  const updated = jest.fn();
  render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  await screen.findByRole('option', { name: /C26TAT/ });
  fireEvent.click(screen.getByRole('button', { name: 'Xem trước hóa đơn' }));
  const issue = await screen.findByRole('button', { name: 'Phát hành qua Mắt Bão Sandbox' });
  expect(issue).toBeDisabled();
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.click(issue);
  await waitFor(() => expect(updated).toHaveBeenCalledWith(detail));
  expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking', expect.objectContaining({
    confirmed: true, previewHash: 'hash', series: 'C26TAT',
  }));
});

test('old local simulation can proceed through the supplier without displaying its sample actions', async () => {
  const legacy = { ...detail, request: { ...detail.request, eInvoice: {
    mode: 'MOCK', state: 'SIMULATED', invoiceNumber: 'MOCK-old',
    delivery: { status: 'SIMULATED' },
  } } };
  render(<MeInvoicePanel detail={legacy} accounting onUpdated={jest.fn()} />);
  await screen.findByRole('option', { name: /C26TAT/ });
  expect(screen.getByRole('button', { name: 'Xem trước hóa đơn' })).toBeInTheDocument();
  expect(screen.queryByText(/MOCK-old|MISA|Xem hóa đơn mẫu/)).toBeNull();
});

test('a pending provider result exposes reconciliation and its PDF', async () => {
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'MATBAO_SANDBOX', mode: 'REAL', state: 'PUBLISHED',
    transactionId: 'provider-id', invoiceNumber: '12612', providerStatus: 'Không đủ đk cấp mã/tiếp nhận',
  } } };
  render(<MeInvoicePanel detail={issued} accounting onUpdated={jest.fn()} />);
  await waitFor(() => expect(taxInvoiceApi.meInvoiceTemplates).toHaveBeenCalled());
  expect(screen.getByRole('button', { name: 'Tra cứu trạng thái Mắt Bão' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Lấy PDF từ Mắt Bão' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Gửi email|Xem trước hóa đơn/ })).toBeNull();
});

test('reception reads provider state without fetching accounting configuration', () => {
  render(<MeInvoicePanel detail={detail} accounting={false} onUpdated={jest.fn()} />);
  expect(taxInvoiceApi.meInvoiceConfig).not.toHaveBeenCalled();
  expect(screen.queryByRole('button', { name: 'Xem trước hóa đơn' })).toBeNull();
});
