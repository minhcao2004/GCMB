import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import MeInvoicePanel from './MeInvoicePanel';
import { taxInvoiceApi } from '../services/taxInvoiceApi';

jest.mock('../services/taxInvoiceApi', () => ({ taxInvoiceApi: {
  meInvoiceConfig: jest.fn(), meInvoiceTemplates: jest.fn(), meInvoicePreview: jest.fn(),
  meInvoiceIssue: jest.fn(), meInvoiceSync: jest.fn(), meInvoiceView: jest.fn(),
} }));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: () => ({ form: 'Lỗi thử' }) }));

const detail = { bookingId: 'booking', request: { version: 1, status: 'REQUESTED', eInvoice: {} },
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
  expect(screen.getByText(/Không gửi MISA hoặc email/)).toBeInTheDocument();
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
  fireEvent.change(screen.getByLabelText('Ngày hóa đơn *'), { target: { value: '2026-12-03' } });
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
});
