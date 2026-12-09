import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import MeInvoicePanel from './MeInvoicePanel';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

jest.mock('../services/taxInvoiceApi', () => ({ taxInvoiceApi: {
  meInvoiceConfig: jest.fn(), meInvoiceTemplates: jest.fn(), meInvoicePreview: jest.fn(),
  meInvoiceIssue: jest.fn(), meInvoiceSync: jest.fn(), sePayDocument: jest.fn(), sePayResend: jest.fn(),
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
const browserCreateUrl = URL.createObjectURL;
const browserRevokeUrl = URL.revokeObjectURL;

beforeEach(() => {
  jest.clearAllMocks();
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment: 'sandbox', provider: 'SEPAY_EINVOICE', ready: true,
  });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([{ InvSeries: 'C26TAT', TemplateName: 'GTGT' }]);
  taxInvoiceApi.meInvoicePreview.mockResolvedValue(preview);
  taxInvoiceApi.meInvoiceIssue.mockResolvedValue(detail);
  URL.createObjectURL = jest.fn((blob) => `blob:invoice-${blob.type.split('/')[1]}`);
  URL.revokeObjectURL = jest.fn();
});

afterEach(() => {
  URL.createObjectURL = browserCreateUrl;
  URL.revokeObjectURL = browserRevokeUrl;
});

test('requires a reviewed preview and confirmation before calling the provider', async () => {
  const updated = jest.fn();
  render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  await screen.findByRole('option', { name: /C26TAT/ });
  fireEvent.click(screen.getByRole('button', { name: 'Xem trước hóa đơn' }));
  const issue = await screen.findByRole('button', { name: 'Phát hành qua SePay eInvoice Sandbox' });
  expect(issue).toBeDisabled();
  fireEvent.click(screen.getByRole('checkbox', { name: /Tôi đã kiểm tra hóa đơn/ }));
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

test('a historical provider record displays stored invoice metadata without issuing or synchronizing', async () => {
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'LEGACY', mode: 'REAL', state: 'PUBLISHED',
    transactionId: 'provider-id', invoiceNumber: '12612', series: 'C26TAT', providerStatus: 'Không đủ đk cấp mã/tiếp nhận',
  } } };
  render(<MeInvoicePanel detail={issued} accounting onUpdated={jest.fn()} />);
  await waitFor(() => expect(screen.queryByRole('status')).not.toBeInTheDocument());
  expect(screen.getByRole('heading', { name: 'SePay eInvoice' })).toBeInTheDocument();
  expect(screen.getByText('Hồ sơ hóa đơn cũ')).toBeInTheDocument();
  expect(screen.getByText('Số hóa đơn 12612 · Ký hiệu C26TAT')).toBeInTheDocument();
  expect(taxInvoiceApi.meInvoiceTemplates).not.toHaveBeenCalled();
  expect(screen.queryByRole('button', { name: /Tra cứu trạng thái|Lấy PDF|Gửi email|Xem trước hóa đơn/ })).toBeNull();
});

test('SePay sandbox issues a reviewed request and shows simulated email and both document actions', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment: 'sandbox', provider: 'SEPAY_EINVOICE', ready: true,
  });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([{ InvSeries: 'C26TSE', TemplateName: 'GTGT', IssuingProvider: 'test-issuer' }]);
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox', state: 'ISSUED',
    transactionId: 'sepay-tracking', invoiceNumber: '123', emailStatus: 'sent', recipientEmail: 'sandbox@example.invalid',
    message: 'SePay Sandbox đã phát hành hóa đơn thử.',
  } } };
  taxInvoiceApi.meInvoiceIssue.mockResolvedValue(issued);
  taxInvoiceApi.meInvoiceSync.mockResolvedValue(issued);
  taxInvoiceApi.sePayDocument.mockImplementation(async (_id, _accounting, type) =>
    new Blob([`invoice ${type}`], { type: `application/${type}` }));
  const updated = jest.fn();
  const { rerender, unmount } = render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  await screen.findByRole('option', { name: /C26TSE/ });
  expect(screen.getByText(/Nhà phát hành trên SePay · test-issuer/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('checkbox', { name: /Dùng thông tin người mua giả/ }));
  fireEvent.click(screen.getByRole('button', { name: 'Xem trước hóa đơn' }));
  fireEvent.click(await screen.findByRole('checkbox', { name: /Tôi đã kiểm tra hóa đơn/ }));
  fireEvent.click(screen.getByRole('button', { name: 'Phát hành qua SePay eInvoice Sandbox' }));
  await waitFor(() => expect(updated).toHaveBeenCalledWith(issued));
  expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking', expect.objectContaining({
    confirmed: true, previewHash: 'hash', series: 'C26TSE', useSandboxBuyer: true,
  }));

  rerender(<MeInvoicePanel detail={issued} accounting onUpdated={updated} />);
  expect(screen.getByText('Đã Phát Hành').closest('p')).toHaveClass('is-issued');
  expect(screen.getByText(/Email nhận hóa đơn · sandbox@example.invalid/)).toBeInTheDocument();
  expect(screen.getByText(/Lịch sử email Sandbox · SePay ghi nhận đã gửi/)).toBeInTheDocument();
  expect(screen.queryByText(/^Phát hành thử$|Sandbox dùng hóa đơn thử|SePay Sandbox đã phát hành hóa đơn thử/)).not.toBeInTheDocument();
  expect(screen.queryByRole('link', { name: /Xem mẫu PDF demo SePay|Tải mẫu PDF/ })).not.toBeInTheDocument();
  expect(screen.getByText('Gửi email hóa đơn')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Xác nhận gửi email hóa đơn', hidden: true })).toBeDisabled();
  fireEvent.click(screen.getByRole('button', { name: 'Tra cứu trạng thái email' }));
  await waitFor(() => expect(taxInvoiceApi.meInvoiceSync).toHaveBeenCalledWith('booking'));
  await waitFor(() => expect(screen.getByRole('button', { name: 'Lấy PDF và XML từ SePay' })).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Lấy PDF và XML từ SePay' }));
  expect(screen.getByRole('status')).toHaveTextContent('Đang nhận tệp từ SePay');
  expect(screen.queryByRole('link', { name: 'Tải XML hóa đơn' })).not.toBeInTheDocument();
  const xmlLink = await screen.findByRole('link', { name: 'Tải XML hóa đơn' });
  expect(xmlLink).toHaveAttribute('href', 'blob:invoice-xml');
  expect(xmlLink).toHaveAttribute('download', 'hoa-don-sepay-123.xml');
  expect(screen.getByRole('link', { name: 'Mở PDF hóa đơn' })).toHaveAttribute('href', 'blob:invoice-pdf');
  expect(taxInvoiceApi.sePayDocument).toHaveBeenCalledWith('booking', true, 'pdf', expect.any(AbortSignal));
  expect(taxInvoiceApi.sePayDocument).toHaveBeenCalledWith('booking', true, 'xml', expect.any(AbortSignal));
  unmount();
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:invoice-pdf');
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:invoice-xml');
});

test('reception can retry a failed XML while retaining the downloaded PDF', async () => {
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox', state: 'ISSUED',
    transactionId: 'sepay-tracking', invoiceNumber: '123',
  } } };
  taxInvoiceApi.sePayDocument
    .mockResolvedValueOnce(new Blob(['pdf'], { type: 'application/pdf' }))
    .mockRejectedValueOnce(new Error('timeout'))
    .mockResolvedValueOnce(new Blob(['xml'], { type: 'application/xml' }));
  render(<MeInvoicePanel detail={issued} accounting={false} onUpdated={jest.fn()} />);
  fireEvent.click(screen.getByRole('button', { name: 'Lấy PDF và XML từ SePay' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Chưa tải được XML từ SePay');
  const pdf = screen.getByRole('link', { name: 'Mở PDF hóa đơn' });
  fireEvent.click(screen.getByRole('button', { name: 'Thử tải lại tệp' }));
  expect(await screen.findByRole('link', { name: 'Tải XML hóa đơn' })).toHaveAttribute('href', 'blob:invoice-xml');
  expect(screen.getByRole('link', { name: 'Mở PDF hóa đơn' })).toBe(pdf);
  expect(taxInvoiceApi.sePayDocument).toHaveBeenCalledTimes(3);
  expect(taxInvoiceApi.sePayDocument).toHaveBeenLastCalledWith('booking', false, 'xml', expect.any(AbortSignal));
});

test('reception reads provider state without fetching accounting configuration', () => {
  render(<MeInvoicePanel detail={detail} accounting={false} onUpdated={jest.fn()} />);
  expect(taxInvoiceApi.meInvoiceConfig).not.toHaveBeenCalled();
  expect(screen.queryByRole('button', { name: 'Xem trước hóa đơn' })).toBeNull();
});

test('accounting can send a Sandbox invoice to the email on the request', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment: 'sandbox', provider: 'SEPAY_EINVOICE', ready: true, sePayResendReady: true,
  });
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox', state: 'ISSUED',
    transactionId: 'sepay-tracking', invoiceNumber: '123', emailStatus: 'sent', recipientEmail: 'old-test-address@example.invalid',
    sePayResend: { status: 'SMTP_ACCEPTED', message: 'Máy chủ thư GCMB đã nhận email hóa đơn demo. Kiểm tra hộp thư người nhận.' },
  } } };
  taxInvoiceApi.sePayResend.mockResolvedValue(issued);
  const updated = jest.fn();
  render(<MeInvoicePanel detail={issued} accounting onUpdated={updated} />);
  const section = await screen.findByText('Gửi email hóa đơn');
  fireEvent.click(section);
  expect(screen.getByText(detail.request.contactEmail)).toBeInTheDocument();
  expect(screen.getByRole('status')).toHaveTextContent('Máy chủ thư GCMB đã tiếp nhận email hóa đơn.');
  expect(screen.queryByText(/hóa đơn demo/)).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận gửi email hóa đơn' }));
  await waitFor(() => expect(updated).toHaveBeenCalledWith(issued));
  expect(taxInvoiceApi.sePayResend).toHaveBeenCalledWith('booking', { version: 1, reason: 'SANDBOX_DEMO', confirmed: true });
});

test('accounting can request a Production resend to the issued address', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment: 'production', provider: 'SEPAY_EINVOICE', ready: true, sePayResendReady: true,
  });
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'production', state: 'ISSUED',
    transactionId: 'sepay-tracking', invoiceNumber: '123', emailStatus: 'permanent_failed', recipientEmail: 'issued@example.invalid',
  } } };
  taxInvoiceApi.sePayResend.mockResolvedValue(issued);
  const updated = jest.fn();
  render(<MeInvoicePanel detail={issued} accounting onUpdated={updated} />);
  const section = await screen.findByText('Gửi lại email từ GCMB');
  fireEvent.click(section);
  expect(screen.getByText('Email nhận hóa đơn · issued@example.invalid')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Xác nhận gửi lại hóa đơn' })).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Lý do gửi lại'), { target: { value: 'SEPAY_FAILED' } });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận gửi lại hóa đơn' }));
  await waitFor(() => expect(updated).toHaveBeenCalledWith(issued));
  expect(taxInvoiceApi.sePayResend).toHaveBeenCalledWith('booking', { version: 1, reason: 'SEPAY_FAILED', confirmed: true });
});
