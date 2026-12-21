import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import MeInvoicePanel from './MeInvoicePanel';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

jest.mock('../services/taxInvoiceApi', () => ({ taxInvoiceApi: {
  meInvoiceConfig: jest.fn(), meInvoiceTemplates: jest.fn(), meInvoicePreview: jest.fn(),
  meInvoiceIssue: jest.fn(), meInvoiceSync: jest.fn(), sePayDocument: jest.fn(),
  sePayResend: jest.fn(),
} }));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: () => ({ form: 'Lỗi thử' }) }));

const detail = { bookingId: 'booking', customer: 'Người đặt thử', request: { version: 1, status: 'REQUESTED', eInvoice: {},
  buyerName: 'Đơn vị thử', taxCode: '0100000000', buyerAddress: 'Hà Nội', contactEmail: 'buyer@example.invalid' },
  bill: { status: 'SETTLED', vatSnapshot: { nonInvoiceAmount: 0, lines: [{ sourceKey: 'ROOM:charge', base: 100000, vat: 8000, rate: 8, invoiceEligible: true }] },
    lines: [{ id: 'line', taxKey: 'ROOM:charge', description: 'Tiền phòng', amount: 100000 }] } };
const preview = { previewHash: 'hash', notice: 'MÔ PHỎNG KHÔNG CÓ GIÁ TRỊ HÓA ĐƠN THUẾ', payload: {
  BuyerLegalName: detail.request.buyerName, BuyerTaxCode: detail.request.taxCode,
  BuyerAddress: detail.request.buyerAddress, BuyerEmail: detail.request.contactEmail,
  TotalAmountWithoutVATOC: 100000, TotalVATAmountOC: 8000,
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
  expect(screen.getByRole('checkbox')).toBeChecked();
  for (const value of [detail.request.buyerName, detail.request.taxCode, detail.request.buyerAddress, detail.request.contactEmail]) {
    expect(screen.getByText(value)).toBeInTheDocument();
  }
  expect(screen.getByRole('row', { name: /Tiền phòng/ })).toBeInTheDocument();
  expect(taxInvoiceApi.meInvoicePreview).toHaveBeenCalledWith('booking', expect.objectContaining({
    version: 1, series: 'C26TAT', useSandboxBuyer: true,
  }), expect.any(AbortSignal));
  expect(taxInvoiceApi.meInvoiceIssue).not.toHaveBeenCalled();
  fireEvent.click(issue);
  await waitFor(() => expect(updated).toHaveBeenCalledWith(detail));
  expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking', expect.objectContaining({
    confirmed: true, previewHash: 'hash', series: 'C26TAT', useSandboxBuyer: true,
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

describe('issued SePay documents', () => {
  const createObjectURL = URL.createObjectURL;
  const revokeObjectURL = URL.revokeObjectURL;
  const invoice = { provider: 'SEPAY_EINVOICE', environment: 'sandbox', state: 'ISSUED', invoiceNumber: '123',
    transactionId: 'tracking', emailStatus: 'sent', recipientEmail: 'buyer@example.invalid' };
  const issued = { ...detail, request: { ...detail.request, eInvoice: invoice } };

  beforeEach(() => {
    URL.createObjectURL = jest.fn().mockReturnValueOnce('blob:invoice-pdf').mockReturnValueOnce('blob:invoice-xml');
    URL.revokeObjectURL = jest.fn();
    taxInvoiceApi.sePayDocument.mockResolvedValueOnce(new Blob(['%PDF'], { type: 'application/pdf' }));
  });

  afterEach(() => {
    URL.createObjectURL = createObjectURL;
    URL.revokeObjectURL = revokeObjectURL;
  });

  test('accounting automatically loads only the PDF and can send a sandbox email', async () => {
    taxInvoiceApi.meInvoiceConfig.mockResolvedValue({ provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox',
      ready: true, sePayResendReady: true, sePaySmtpReady: true });
    const updated = jest.fn();
    taxInvoiceApi.sePayResend.mockResolvedValueOnce(issued);
    const { unmount } = render(<MeInvoicePanel detail={issued} accounting onUpdated={updated} />);
    expect(await screen.findByRole('link', { name: 'Mở PDF hóa đơn' })).toHaveAttribute('href', 'blob:invoice-pdf');
    expect(taxInvoiceApi.sePayDocument).toHaveBeenCalledTimes(1);
    expect(taxInvoiceApi.sePayDocument).toHaveBeenCalledWith('booking', true, 'pdf', expect.any(AbortSignal));
    expect(screen.queryByRole('link', { name: 'Tải XML hóa đơn' })).not.toBeInTheDocument();
    expect(screen.getByText(/Lịch sử email Sandbox.*SePay ghi nhận đã gửi/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Cập nhật trạng thái email' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Gửi email hóa đơn' }));
    await waitFor(() => expect(updated).toHaveBeenCalledWith(issued));
    expect(taxInvoiceApi.sePayResend).toHaveBeenCalledWith('booking', { version: 1, reason: 'SANDBOX_DEMO', confirmed: true });
    unmount();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:invoice-pdf');
  });

  test('reception can retry a failed XML download while keeping the original PDF', async () => {
    taxInvoiceApi.sePayDocument.mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce(new Blob(['<Invoice/>'], { type: 'application/xml' }));
    const { unmount } = render(<MeInvoicePanel detail={issued} accounting={false} onUpdated={jest.fn()} />);
    expect(taxInvoiceApi.sePayDocument).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Lấy PDF và XML từ SePay' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Chưa tải được XML từ SePay');
    expect(screen.getByRole('link', { name: 'Mở PDF hóa đơn' })).toHaveAttribute('href', 'blob:invoice-pdf');
    fireEvent.click(screen.getByRole('button', { name: 'Thử tải lại tệp' }));
    expect(await screen.findByRole('link', { name: 'Tải XML hóa đơn' })).toHaveAttribute('download', 'hoa-don-sepay-123.xml');
    expect(taxInvoiceApi.sePayDocument.mock.calls.map(([, accounting, type]) => [accounting, type]))
      .toEqual([[false, 'pdf'], [false, 'xml'], [false, 'xml']]);
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    unmount();
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:invoice-pdf');
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:invoice-xml');
  });
});

test('offers a production resend after permanent failure and surfaces a rejected send', async () => {
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', environment: 'production', state: 'ISSUED', invoiceNumber: '123', transactionId: 'tracking',
    emailStatus: 'permanent_failed', recipientEmail: 'original@example.invalid', sePayResend: { status: 'FAILED', message: 'Chưa gửi được' },
  } } };
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({ provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'production',
    ready: true, sePayResendReady: true, sePaySmtpReady: true });
  taxInvoiceApi.sePayDocument.mockResolvedValue(new Promise(() => {}));
  taxInvoiceApi.sePayResend.mockRejectedValueOnce(new Error('mail unavailable'));
  render(<MeInvoicePanel detail={issued} accounting onUpdated={jest.fn()} />);
  expect(await screen.findByText('Chưa gửi được')).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Cập nhật trạng thái email' })).not.toBeInTheDocument();
  expect(screen.getByText('original@example.invalid')).toBeInTheDocument();
  const button = screen.getByRole('button', { name: 'Gửi lại hóa đơn' });
  expect(button).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Lý do gửi lại'), { target: { value: 'SEPAY_FAILED' } });
  fireEvent.click(button);
  expect(await screen.findByRole('alert')).toHaveTextContent('Lỗi thử');
  expect(taxInvoiceApi.sePayResend).toHaveBeenCalledWith('booking', { version: 1, reason: 'SEPAY_FAILED', confirmed: true });
});

test('recovers configuration, template and preview errors before attempting production issuance', async () => {
  const ready = { mode: 'REAL', environment: 'production', provider: 'SEPAY_EINVOICE', ready: true };
  taxInvoiceApi.meInvoiceConfig.mockRejectedValueOnce(new Error('config offline')).mockResolvedValue(ready);
  taxInvoiceApi.meInvoiceTemplates.mockRejectedValueOnce(new Error('templates offline'))
    .mockResolvedValueOnce([]).mockResolvedValue([{ InvSeries: 'C26TAT', TemplateName: 'GTGT' }]);
  taxInvoiceApi.meInvoicePreview.mockRejectedValueOnce(new Error('preview offline')).mockResolvedValue(preview);
  taxInvoiceApi.meInvoiceIssue.mockRejectedValueOnce(new Error('issue offline'));
  const updated = jest.fn();
  render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Lỗi thử');
  const reconnect = () => fireEvent.click(screen.getByRole('button', { name: 'Thử lại kết nối SePay' }));
  reconnect();
  expect(await screen.findByRole('alert')).toHaveTextContent('Lỗi thử');
  reconnect();
  expect(await screen.findByRole('alert')).toHaveTextContent('Tài khoản SePay chưa có mẫu');
  reconnect();
  fireEvent.click(await screen.findByRole('button', { name: 'Tải lại bản xem trước' }));
  fireEvent.click(await screen.findByRole('button', { name: 'Phát hành qua SePay' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Lỗi thử');
  expect(taxInvoiceApi.meInvoicePreview).toHaveBeenCalledTimes(2);
  expect(updated).not.toHaveBeenCalled();
});

test('reconciles the first pending response after issuing and stops when processing fails', async () => {
  const pending = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox',
    state: 'PUBLISHED', transactionId: 'sepay-01',
  } } };
  const failed = { ...pending, request: { ...pending.request, eInvoice: {
    ...pending.request.eInvoice, providerStatus: 'Failed',
  } } };
  taxInvoiceApi.meInvoiceIssue.mockResolvedValueOnce(pending);
  taxInvoiceApi.meInvoiceSync.mockResolvedValueOnce(failed);
  const updated = jest.fn();
  render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  fireEvent.click(await screen.findByRole('button', { name: 'Phát hành thử qua SePay' }));
  await waitFor(() => expect(updated).toHaveBeenNthCalledWith(2, failed));
  expect(updated).toHaveBeenNthCalledWith(1, pending);
  expect(taxInvoiceApi.meInvoiceSync).toHaveBeenCalledTimes(1);
});

test('shows historical invoice identity and VAT warnings without suggesting a new invoice', async () => {
  const previous = { ...detail,
    bill: { ...detail.bill, vatSnapshot: null },
    request: { ...detail.request, eInvoice: {
      provider: 'MEINVOICE', mode: 'REAL', state: 'ISSUED', invoiceNumber: '000001', series: 'C25TAA', taxCode: 'CQT-61',
    } },
  };
  render(<MeInvoicePanel detail={previous} accounting={false} onUpdated={jest.fn()} />);
  expect(screen.getByText('Hồ sơ hóa đơn cũ')).toBeInTheDocument();
  expect(screen.getByText('Số hóa đơn 000001 · Ký hiệu C25TAA')).toBeInTheDocument();
  expect(screen.getByText('Mã cơ quan thuế CQT-61')).toBeInTheDocument();
  expect(screen.getByText(/Bill lịch sử chưa lưu chi tiết VAT/)).toBeInTheDocument();
  expect(taxInvoiceApi.meInvoiceTemplates).not.toHaveBeenCalled();
});
