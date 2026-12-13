import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import MeInvoicePanel from './MeInvoicePanel';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

jest.mock('../services/taxInvoiceApi', () => ({ taxInvoiceApi: {
  meInvoiceConfig: jest.fn(), meInvoiceTemplates: jest.fn(), meInvoicePreview: jest.fn(),
  meInvoiceIssue: jest.fn(), meInvoiceSync: jest.fn(), sePayDocument: jest.fn(),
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
    mode: 'REAL', environment: 'sandbox', provider: 'SEPAY_EINVOICE', ready: true,
  });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([{ InvSeries: 'C26TAT', TemplateName: 'GTGT' }]);
  taxInvoiceApi.meInvoicePreview.mockResolvedValue(preview);
  taxInvoiceApi.meInvoiceIssue.mockResolvedValue(detail);
});

test('loads a preview and issues only after accounting clicks the SePay action', async () => {
  const updated = jest.fn();
  render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  expect(screen.queryByRole('button', { name: 'Phát hành thử qua SePay' })).not.toBeInTheDocument();
  const issue = await screen.findByRole('button', { name: 'Phát hành thử qua SePay' });
  expect(screen.getByRole('row', { name: /Tiền phòng/ })).toBeInTheDocument();
  expect(taxInvoiceApi.meInvoicePreview).toHaveBeenCalledWith('booking', expect.objectContaining({
    version: 1, series: 'C26TAT', useSandboxBuyer: false,
  }), expect.any(AbortSignal));
  expect(taxInvoiceApi.meInvoiceIssue).not.toHaveBeenCalled();
  fireEvent.click(issue);
  await waitFor(() => expect(updated).toHaveBeenCalledWith(detail));
  expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking', expect.objectContaining({
    confirmed: true, previewHash: 'hash', series: 'C26TAT', useSandboxBuyer: false,
  }));
});

test('old local simulation can proceed through the supplier without displaying its sample actions', async () => {
  const legacy = { ...detail, request: { ...detail.request, eInvoice: {
    mode: 'MOCK', state: 'SIMULATED', invoiceNumber: 'MOCK-old',
    delivery: { status: 'SIMULATED' },
  } } };
  render(<MeInvoicePanel detail={legacy} accounting onUpdated={jest.fn()} />);
  expect(await screen.findByRole('button', { name: 'Phát hành thử qua SePay' })).toBeEnabled();
  expect(screen.queryByText(/MOCK-old|MISA|Xem hóa đơn mẫu/)).toBeNull();
});

test('a pending SePay invoice can be reconciled before its documents become available', async () => {
  const pending = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox', state: 'PUBLISHED',
    transactionId: 'provider-id', invoiceNumber: '12612', providerStatus: 'Pending',
  } } };
  const updated = jest.fn();
  taxInvoiceApi.meInvoiceSync.mockResolvedValue(pending);
  render(<MeInvoicePanel detail={pending} accounting onUpdated={updated} />);
  expect(screen.getByText('SePay đang xử lý')).toBeInTheDocument();
  const sync = await screen.findByRole('button', { name: 'Tra cứu kết quả phát hành' });
  expect(screen.queryByRole('region', { name: 'Tệp hóa đơn gốc' })).not.toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Xem trước hóa đơn' })).not.toBeInTheDocument();
  fireEvent.click(sync);
  await waitFor(() => expect(updated).toHaveBeenCalledWith(pending));
  expect(taxInvoiceApi.meInvoiceSync).toHaveBeenCalledWith('booking', expect.any(AbortSignal));
  expect(taxInvoiceApi.sePayDocument).not.toHaveBeenCalled();
});

test('reception reads provider state without fetching accounting configuration', () => {
  render(<MeInvoicePanel detail={detail} accounting={false} onUpdated={jest.fn()} />);
  expect(taxInvoiceApi.meInvoiceConfig).not.toHaveBeenCalled();
  expect(screen.queryByRole('heading', { name: 'Xem trước hóa đơn' })).not.toBeInTheDocument();
});
