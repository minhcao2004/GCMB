import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import MeInvoicePanel from './MeInvoicePanel';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

jest.mock('../services/taxInvoiceApi', () => ({ taxInvoiceApi: {
  meInvoiceConfig: jest.fn(), meInvoiceTemplates: jest.fn(), meInvoicePreview: jest.fn(),
  meInvoiceIssue: jest.fn(), meInvoiceSync: jest.fn(), meInvoiceView: jest.fn(),
  meInvoiceSendEmail: jest.fn(), meInvoiceSyncEmail: jest.fn(),
  meInvoiceSendSampleEmail: jest.fn(),
  meInvoiceSampleUrl: jest.fn(), meInvoiceTemplatePreview: jest.fn(),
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
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({ mode: 'MOCK', ready: true });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([{ InvSeries: 'MOCK-2026', TemplateName: 'Mô phỏng' }]);
  taxInvoiceApi.meInvoicePreview.mockResolvedValue(preview);
  taxInvoiceApi.meInvoiceIssue.mockResolvedValue(detail);
  taxInvoiceApi.meInvoiceSampleUrl.mockReturnValue('/api/v1/reception/tax-invoices/booking/meinvoice/sample');
});

async function prepare() {
  await screen.findByRole('option', { name: /MOCK-2026/ });
  fireEvent.click(screen.getByRole('button', { name: 'Xem trước hóa đơn' }));
  return screen.findByRole('button', { name: 'Tạo bản mô phỏng' });
}
test('requires preview and explicit confirmation before simulated issuance', async () => {
  const updated = jest.fn();
  render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  const issue = await prepare();
  expect(issue).toBeDisabled();
  expect(screen.getByText(/Việc phát hành và gửi email chỉ được ghi nhận/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.click(issue);
  await waitFor(() => expect(updated).toHaveBeenCalledWith(detail));
  expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking', expect.objectContaining({ confirmed: true, previewHash: 'hash' }));
  expect(taxInvoiceApi.meInvoiceIssue.mock.calls[0][1]).not.toHaveProperty('vatRates');
});
test('changing invoice date invalidates the reviewed preview', async () => {
  render(<MeInvoicePanel detail={detail} accounting onUpdated={jest.fn()} />);
  await prepare();
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.change(screen.getByLabelText('Ngày hóa đơn *'), { target: { value: '2099-01-01' } });
  expect(screen.queryByRole('button', { name: 'Tạo bản mô phỏng' })).toBeNull();
  expect(taxInvoiceApi.meInvoiceIssue).not.toHaveBeenCalled();
});
test('historical bill cannot be taxed retroactively through this integration', async () => {
  render(<MeInvoicePanel detail={{ ...detail, bill: { ...detail.bill, vatSnapshot: null } }} accounting onUpdated={jest.fn()} />);
  await screen.findByText(/Bill lịch sử chưa chốt VAT/);
  expect(screen.queryByRole('button', { name: 'Xem trước hóa đơn' })).toBeNull();
});
test('unknown provider outcome offers reconciliation instead of issuing again', async () => {
  render(<MeInvoicePanel detail={{ ...detail, request: { ...detail.request, eInvoice: { state: 'UNKNOWN', mode: 'REAL' } } }} accounting onUpdated={jest.fn()} />);
  await screen.findByText('Chưa xác định kết quả');
  expect(screen.getByRole('button', { name: 'Tra cứu trạng thái MISA' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Xem trước hóa đơn' })).toBeNull();
});
test('reception cannot load provider credentials or issue invoices', () => {
  render(<MeInvoicePanel detail={{ ...detail, request: { ...detail.request, eInvoice: { state: 'SIMULATED', mode: 'MOCK' } } }} accounting={false} onUpdated={jest.fn()} />);
  expect(taxInvoiceApi.meInvoiceConfig).not.toHaveBeenCalled();
  expect(screen.queryByRole('button', { name: 'Tạo bản mô phỏng' })).toBeNull();
  expect(screen.getByText('Đã tạo bản mô phỏng')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Xem hóa đơn mẫu GCMB' })).toHaveAttribute('href',
    '/api/v1/reception/tax-invoices/booking/meinvoice/sample');
});

test('loads a fresh PDF link from MISA Sandbox using the reviewed preview hash', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({ mode: 'REAL', environment: 'sandbox', ready: true });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([{ InvSeries: '1C26TAA', TemplateName: 'Mẫu sandbox' }]);
  taxInvoiceApi.meInvoiceTemplatePreview.mockResolvedValue({ url: 'https://test.download.meinvoice.vn/preview', expiresInSeconds: 30 });
  render(<MeInvoicePanel detail={detail} accounting onUpdated={jest.fn()} />);
  await screen.findByRole('option', { name: /1C26TAA/ });
  fireEvent.click(screen.getByRole('button', { name: 'Xem trước hóa đơn' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Lấy PDF mẫu từ MISA Sandbox' }));

  const link = await screen.findByRole('link', { name: 'Mở PDF mẫu MISA Sandbox (hiệu lực 30 giây)' });
  expect(link).toHaveAttribute('href', 'https://test.download.meinvoice.vn/preview');
  expect(taxInvoiceApi.meInvoiceTemplatePreview).toHaveBeenCalledWith('booking', expect.objectContaining({
    version: 1, series: '1C26TAA', previewHash: 'hash',
  }));
  expect(taxInvoiceApi.meInvoiceIssue).not.toHaveBeenCalled();
});

test('prefills the recipient and requires renewed confirmation after changing email', async () => {
  const invoice = { ...detail, request: { ...detail.request, eInvoice: { state: 'SIMULATED', mode: 'MOCK' } } };
  const sent = { ...invoice, request: { ...invoice.request, eInvoice: { ...invoice.request.eInvoice, delivery: { status: 'SIMULATED' } } } };
  taxInvoiceApi.meInvoiceSendEmail.mockResolvedValue(sent);
  const updated = jest.fn();
  render(<MeInvoicePanel detail={invoice} accounting onUpdated={updated} />);

  const send = await screen.findByRole('button', { name: 'Mô phỏng gửi email' });
  const email = screen.getByLabelText('Email người nhận *');
  const confirmation = screen.getByRole('checkbox');
  expect(screen.getByLabelText('Tên người nhận *')).toHaveValue('Người đặt thử');
  expect(email).toHaveValue('buyer@example.invalid');
  expect(send).toBeDisabled();
  fireEvent.click(confirmation);
  fireEvent.change(email, { target: { value: 'test@example.invalid' } });
  expect(send).toBeDisabled();
  fireEvent.click(confirmation);
  fireEvent.click(send);

  await waitFor(() => expect(updated).toHaveBeenCalledWith(sent));
  expect(taxInvoiceApi.meInvoiceSendEmail).toHaveBeenCalledWith('booking', {
    version: 1, recipientName: 'Người đặt thử', recipientEmail: 'test@example.invalid', confirmed: true,
  });
});

test('offers actual SMTP sample sending after the old email simulation', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({ mode: 'MOCK', ready: true, sampleEmailEnabled: true, sampleEmailReady: true });
  const invoice = { ...detail, request: { ...detail.request, version: 3, eInvoice: {
    state: 'SIMULATED', mode: 'MOCK', delivery: { status: 'SIMULATED', recipientEmail: 'buyer@example.invalid' },
  } } };
  const updated = { ...invoice, request: { ...invoice.request, version: 5, eInvoice: {
    ...invoice.request.eInvoice, sampleDelivery: { status: 'SMTP_ACCEPTED', recipientEmail: 'buyer@example.invalid' },
  } } };
  taxInvoiceApi.meInvoiceSendSampleEmail.mockResolvedValue(updated);
  const onUpdated = jest.fn();
  const { rerender } = render(<MeInvoicePanel detail={invoice} accounting onUpdated={onUpdated} />);

  const send = await screen.findByRole('button', { name: 'Gửi email hóa đơn mẫu' });
  expect(send).toBeDisabled();
  expect(screen.getByLabelText('Email người nhận *')).toHaveValue('buyer@example.invalid');
  fireEvent.click(screen.getByRole('checkbox'));
  fireEvent.click(send);
  await waitFor(() => expect(onUpdated).toHaveBeenCalledWith(updated));
  expect(taxInvoiceApi.meInvoiceSendSampleEmail).toHaveBeenCalledWith('booking', {
    version: 3, recipientName: 'Người đặt thử', recipientEmail: 'buyer@example.invalid', confirmed: true,
  });
  expect(taxInvoiceApi.meInvoiceSendEmail).not.toHaveBeenCalled();

  rerender(<MeInvoicePanel detail={updated} accounting onUpdated={onUpdated} />);
  expect(screen.getByText('Máy chủ thư đã nhận email mẫu')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Gửi email hóa đơn mẫu' })).not.toBeInTheDocument();
});
