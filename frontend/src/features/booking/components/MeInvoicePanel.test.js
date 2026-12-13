import { act, render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { StrictMode, useState } from 'react';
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
  taxInvoiceApi.sePayDocument.mockImplementation(async (_id, _accounting, type) =>
    new Blob([`invoice ${type}`], { type: `application/${type}` }));
  URL.createObjectURL = jest.fn((blob) => `blob:invoice-${blob.type.split('/')[1]}`);
  URL.revokeObjectURL = jest.fn();
});

afterEach(() => {
  URL.createObjectURL = browserCreateUrl;
  URL.revokeObjectURL = browserRevokeUrl;
});

test('retries an unavailable SePay connection once without publishing or sending', async () => {
  const config = { mode: 'REAL', environment: 'sandbox', provider: 'SEPAY_EINVOICE', ready: true };
  let finishRetry;
  taxInvoiceApi.meInvoiceConfig
    .mockResolvedValueOnce({ ...config, ready: false, reason: 'SePay Sandbox chưa phản hồi.' })
    .mockImplementationOnce(() => new Promise((resolve) => { finishRetry = resolve; }));
  render(<StrictMode><MeInvoicePanel detail={detail} accounting onUpdated={jest.fn()} /></StrictMode>);
  expect(await screen.findByRole('alert')).toHaveTextContent('SePay Sandbox chưa phản hồi.');
  expect(screen.queryByText('Dữ liệu từ bill đã tất toán')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: /Phát hành|Xem trước hóa đơn/ })).not.toBeInTheDocument();
  expect(taxInvoiceApi.meInvoiceConfig).toHaveBeenCalledTimes(1);
  expect(taxInvoiceApi.meInvoiceTemplates).not.toHaveBeenCalled();

  const retry = screen.getByRole('button', { name: 'Thử lại kết nối SePay' });
  fireEvent.click(retry);
  expect(retry).toBeDisabled();
  expect(screen.getByRole('status')).toHaveTextContent('Đang kiểm tra kết nối');
  fireEvent.click(retry);
  await waitFor(() => expect(taxInvoiceApi.meInvoiceConfig).toHaveBeenCalledTimes(2));
  finishRetry(config);

  expect(await screen.findByText('C26TAT')).toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Thử lại kết nối SePay' })).not.toBeInTheDocument();
  expect(taxInvoiceApi.meInvoiceTemplates).toHaveBeenCalledTimes(1);
  expect(taxInvoiceApi.meInvoiceIssue).not.toHaveBeenCalled();
  expect(taxInvoiceApi.meInvoiceSync).not.toHaveBeenCalled();
  expect(taxInvoiceApi.sePayResend).not.toHaveBeenCalled();
});

test('keeps the local demo and duplicate settled bill sections off the screen', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    provider: 'SEPAY_EINVOICE', environment: 'sandbox', mode: 'REAL', ready: true, localDemoAvailable: true,
  });
  render(<MeInvoicePanel detail={detail} accounting onUpdated={jest.fn()} />);
  const table = within(await screen.findByRole('region', { name: 'Các dòng hóa đơn' }));
  expect(table.getByRole('row', { name: /Tiền phòng/ })).toHaveTextContent('8.000 đ');
  expect(screen.queryByText('Tải hóa đơn demo nội bộ')).not.toBeInTheDocument();
  expect(screen.queryByText('Dữ liệu từ bill đã tất toán')).not.toBeInTheDocument();
});

test.each([
  ['sandbox', 'Phát hành thử qua SePay'],
  ['production', 'Phát hành qua SePay'],
])('previews and issues F&B with the room VAT rate in %s', async (environment, issueLabel) => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment, provider: 'SEPAY_EINVOICE', ready: true,
  });
  const food = { category: 'FNB', taxKey: 'FNB:order-line', description: 'Bắp rang', amount: 54000 };
  const bill = { ...detail.bill, lines: [...detail.bill.lines, food] };
  const invoicePayload = {
    ...preview.payload, TotalAmountWithoutVATOC: 150000, TotalVATAmountOC: 12000, TotalAmountOC: 162000,
    InvoiceDetail: [...preview.payload.InvoiceDetail, {
      LineNumber: 2, ItemName: 'Tiền món F&B', AmountWithoutVATOC: 50000, VATRateName: '8%', VATAmountOC: 4000,
    }],
  };
  const issued = { ...detail, bill, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', environment, state: 'ISSUED',
    transactionId: 'sepay-tracking', invoiceNumber: '123', payload: invoicePayload,
  } } };
  taxInvoiceApi.meInvoicePreview.mockResolvedValue({ ...preview, payload: invoicePayload });
  taxInvoiceApi.meInvoiceIssue.mockResolvedValue(issued);
  const updated = jest.fn();
  const { rerender } = render(<MeInvoicePanel detail={{ ...detail, bill }} accounting onUpdated={updated} />);

  const issueButton = await screen.findByRole('button', { name: issueLabel });
  const foodRow = within(screen.getByText('Tiền món F&B').closest('tr'));
  expect(foodRow.getByRole('cell', { name: '8%' })).toBeInTheDocument();
  expect(foodRow.getByRole('cell', { name: '50.000 đ' })).toBeInTheDocument();
  expect(foodRow.getByRole('cell', { name: '4.000 đ' })).toBeInTheDocument();
  expect(screen.getByText('162.000 đ')).toBeInTheDocument();
  fireEvent.click(issueButton);
  await waitFor(() => expect(updated).toHaveBeenCalledWith(issued));

  rerender(<MeInvoicePanel detail={issued} accounting onUpdated={updated} />);
  expect(await screen.findByRole('link', { name: 'Mở PDF hóa đơn' })).toBeInTheDocument();
  expect(screen.getByText('150.000 đ')).toBeInTheDocument();
  expect(screen.getByText('12.000 đ')).toBeInTheDocument();
  expect(screen.getByText('162.000 đ')).toBeInTheDocument();
  expect(screen.queryByText('108.000 đ')).not.toBeInTheDocument();
});

test('keeps original document and email actions available to accounting during Sandbox account lookup faults', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment: 'sandbox', provider: 'SEPAY_EINVOICE', ready: false,
    reason: 'SePay eInvoice trả HTTP 500.', sePayResendReady: true,
  });
  const bill = { ...detail.bill, vatSnapshot: {
    ...detail.bill.vatSnapshot, fnb: { invoiceEligible: true, base: 50000, vat: 4000 },
  } };
  const recovered = { ...detail, bill, request: { ...detail.request, eInvoice: {
    refId: detail.bookingId, provider: 'SEPAY_EINVOICE', mode: 'REAL', state: 'ISSUED',
    environment: 'sandbox', invoiceNumber: '123',
  } } };
  render(<MeInvoicePanel detail={recovered} accounting onUpdated={jest.fn()} />);
  expect(await screen.findByRole('link', { name: 'Mở PDF hóa đơn' })).toBeInTheDocument();
  expect(screen.getByText('162.000 đ')).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Gửi email hóa đơn' })).toBeEnabled();
  expect(screen.queryByRole('button', { name: 'Xem trước hóa đơn' })).not.toBeInTheDocument();
  expect(taxInvoiceApi.meInvoiceIssue).not.toHaveBeenCalled();
});

test('clears the load error after retrying a rejected SePay template request', async () => {
  taxInvoiceApi.meInvoiceTemplates.mockRejectedValueOnce(new Error('template lookup failed'));
  render(<MeInvoicePanel detail={detail} accounting onUpdated={jest.fn()} />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Lỗi thử');
  fireEvent.click(screen.getByRole('button', { name: 'Thử lại kết nối SePay' }));
  expect(await screen.findByText('C26TAT')).toBeInTheDocument();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  expect(taxInvoiceApi.meInvoiceConfig).toHaveBeenCalledTimes(2);
  expect(taxInvoiceApi.meInvoiceTemplates).toHaveBeenCalledTimes(2);
});

test('loads the default VAT preview and publishes only when accounting presses the issue button', async () => {
  const updated = jest.fn();
  render(<MeInvoicePanel detail={detail} accounting onUpdated={updated} />);
  const invoicePreview = within(screen.getByRole('region', { name: 'Xem trước hóa đơn' }));
  expect(invoicePreview.getByText('Hóa đơn giá trị gia tăng')).toBeInTheDocument();
  expect(await invoicePreview.findByText('Khách thử')).toBeInTheDocument();
  expect(taxInvoiceApi.meInvoiceIssue).not.toHaveBeenCalled();
  expect(screen.queryByRole('button', { name: 'Xem trước hóa đơn' })).not.toBeInTheDocument();
  const issue = invoicePreview.getByRole('button', { name: 'Phát hành thử qua SePay' });
  fireEvent.click(issue);
  await waitFor(() => expect(updated).toHaveBeenCalledWith(detail));
  expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking', expect.objectContaining({
    confirmed: true, previewHash: 'hash', series: 'C26TAT',
  }));
});

test('only allows the preview for the current template to be published', async () => {
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([
    { InvSeries: 'C26TAT', TemplateName: 'GTGT' }, { InvSeries: 'C26TSE', TemplateName: 'GTGT' },
  ]);
  let resolveOld;
  taxInvoiceApi.meInvoicePreview.mockImplementationOnce(() => new Promise((resolve) => { resolveOld = resolve; }));
  taxInvoiceApi.meInvoicePreview.mockResolvedValueOnce({
    ...preview, previewHash: 'new-hash', payload: { ...preview.payload, BuyerLegalName: 'Khách của mẫu mới' },
  });
  render(<MeInvoicePanel detail={detail} accounting onUpdated={jest.fn()} />);
  const template = await screen.findByRole('combobox', { name: 'Ký hiệu hóa đơn GTGT' });
  expect(template).toHaveValue('C26TAT');
  await waitFor(() => expect(taxInvoiceApi.meInvoicePreview).toHaveBeenCalledTimes(1));
  expect(screen.queryByRole('button', { name: 'Phát hành thử qua SePay' })).not.toBeInTheDocument();
  fireEvent.change(template, { target: { value: 'C26TSE' } });
  expect(await screen.findByText('Khách của mẫu mới')).toBeInTheDocument();
  await act(async () => { resolveOld(preview); });
  expect(screen.queryByText('Khách thử')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Phát hành thử qua SePay' }));
  await waitFor(() => expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking',
    expect.objectContaining({ series: 'C26TSE', previewHash: 'new-hash' })));
});

test('old local simulation can proceed through the supplier without displaying its sample actions', async () => {
  const legacy = { ...detail, request: { ...detail.request, eInvoice: {
    mode: 'MOCK', state: 'SIMULATED', invoiceNumber: 'MOCK-old',
    delivery: { status: 'SIMULATED' },
  } } };
  render(<MeInvoicePanel detail={legacy} accounting onUpdated={jest.fn()} />);
  expect(await screen.findByRole('button', { name: 'Phát hành thử qua SePay' })).toBeInTheDocument();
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

test('keeps checking a pending invoice and loads only the PDF after it is issued', async () => {
  taxInvoiceApi.meInvoiceConfig.mockResolvedValue({
    mode: 'REAL', environment: 'sandbox', provider: 'SEPAY_EINVOICE', ready: true, sePayResendReady: true,
  });
  taxInvoiceApi.meInvoiceTemplates.mockResolvedValue([{ InvSeries: 'C26TSE', TemplateName: 'GTGT', IssuingProvider: 'test-issuer' }]);
  const issued = { ...detail, request: { ...detail.request, eInvoice: {
    provider: 'SEPAY_EINVOICE', mode: 'REAL', environment: 'sandbox', state: 'ISSUED',
    transactionId: 'sepay-tracking', invoiceNumber: '123', series: 'C26TSE', emailStatus: 'sent', recipientEmail: 'sandbox@example.invalid',
    message: 'SePay Sandbox đã phát hành hóa đơn thử.',
  } } };
  const submitted = { ...issued, request: { ...issued.request, eInvoice: {
    ...issued.request.eInvoice, state: 'UNKNOWN', providerStatus: 'Pending', invoiceNumber: undefined,
  } } };
  taxInvoiceApi.meInvoiceIssue.mockResolvedValue(submitted);
  taxInvoiceApi.meInvoiceSync.mockResolvedValueOnce(submitted).mockResolvedValueOnce(issued);
  function Invoice() {
    const [current, setCurrent] = useState(detail);
    return <MeInvoicePanel detail={current} accounting onUpdated={setCurrent} />;
  }
  const { unmount } = render(<Invoice />);
  await screen.findByRole('button', { name: 'Phát hành thử qua SePay' });
  fireEvent.click(screen.getByRole('checkbox', { name: /Dùng thông tin người mua giả/ }));
  const issueButton = await screen.findByRole('button', { name: 'Phát hành thử qua SePay' });
  jest.useFakeTimers();
  try {
    fireEvent.click(issueButton);
    await waitFor(() => expect(taxInvoiceApi.meInvoiceSync).toHaveBeenCalledTimes(1));
    expect(screen.getByText('SePay đang xử lý')).toBeInTheDocument();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    await act(async () => { jest.advanceTimersByTime(3000); });
    expect(await screen.findByText('Đã phát hành')).toHaveTextContent('Đã phát hành');
    expect(taxInvoiceApi.meInvoiceSync).toHaveBeenCalledTimes(2);
  } finally {
    jest.useRealTimers();
  }
  expect(taxInvoiceApi.meInvoiceIssue).toHaveBeenCalledWith('booking', expect.objectContaining({
    confirmed: true, previewHash: 'hash', series: 'C26TSE', useSandboxBuyer: true,
  }));
  expect(screen.getByText('Đã phát hành').closest('p')).toHaveClass('is-issued');
  expect(screen.getByText(/Email đã chuyển sang SePay · sandbox@example.invalid/)).toBeInTheDocument();
  expect(screen.getByText(/Lịch sử email Sandbox · SePay ghi nhận đã gửi/)).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Gửi email hóa đơn' })).toBeEnabled();
  expect(taxInvoiceApi.meInvoiceSync).toHaveBeenCalledWith('booking', expect.any(AbortSignal));
  expect(taxInvoiceApi.sePayResend).not.toHaveBeenCalled();
  expect(await screen.findByRole('link', { name: 'Mở PDF hóa đơn' })).toHaveAttribute('href', 'blob:invoice-pdf');
  expect(screen.queryByRole('link', { name: 'Tải XML hóa đơn' })).not.toBeInTheDocument();
  expect(taxInvoiceApi.sePayDocument).toHaveBeenCalledTimes(1);
  expect(taxInvoiceApi.sePayDocument).toHaveBeenCalledWith('booking', true, 'pdf', expect.any(AbortSignal));
  unmount();
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:invoice-pdf');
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
  render(<MeInvoicePanel detail={issued} accounting onUpdated={updated}
    deliveryForm={<form aria-label="Kết quả giao hóa đơn" />} />);
  await screen.findByRole('heading', { name: 'Gửi hóa đơn cho khách' });
  expect(screen.queryByText('Ghi nhận giao khách')).not.toBeInTheDocument();
  expect(screen.getByText(detail.request.contactEmail)).toBeInTheDocument();
  expect(within(screen.getByRole('region', { name: 'Gửi hóa đơn cho khách' })).getByRole('status'))
    .toHaveTextContent('Máy chủ thư GCMB đã tiếp nhận email hóa đơn.');
  expect(screen.queryByText(/hóa đơn demo/)).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Gửi email hóa đơn' }));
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
  render(<MeInvoicePanel detail={issued} accounting onUpdated={updated}
    deliveryForm={<form aria-label="Kết quả giao hóa đơn" />} />);
  await screen.findByRole('heading', { name: 'Gửi lại email từ GCMB' });
  expect(screen.getByText('Email đã chuyển sang SePay · issued@example.invalid')).toBeInTheDocument();
  const deliveryDetails = screen.getByText('Ghi nhận giao khách').closest('details');
  expect(deliveryDetails).not.toHaveAttribute('open');
  expect(deliveryDetails.previousElementSibling).toHaveTextContent('Lịch sử email SePay');
  expect(deliveryDetails.querySelector('form')).toHaveAttribute('aria-label', 'Kết quả giao hóa đơn');
  expect(screen.getByRole('button', { name: 'Gửi lại hóa đơn' })).toBeDisabled();
  fireEvent.change(screen.getByLabelText('Lý do gửi lại'), { target: { value: 'SEPAY_FAILED' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi lại hóa đơn' }));
  await waitFor(() => expect(updated).toHaveBeenCalledWith(issued));
  expect(taxInvoiceApi.sePayResend).toHaveBeenCalledWith('booking', { version: 1, reason: 'SEPAY_FAILED', confirmed: true });
});
