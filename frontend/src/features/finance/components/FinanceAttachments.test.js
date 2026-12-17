import { act, fireEvent, render, screen, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import apiClient from '../../../api/client';
import FinanceAttachments from './FinanceAttachments';

jest.mock('../../../api/client', () => ({
  __esModule: true, default: { get: jest.fn() }, apiAssetUrl: (path) => '/api/v1' + path,
}));

const originalCreate = URL.createObjectURL;
const originalRevoke = URL.revokeObjectURL;

beforeEach(() => {
  URL.createObjectURL = jest.fn(() => 'blob:finance-preview');
  URL.revokeObjectURL = jest.fn();
});

afterEach(() => {
  URL.createObjectURL = originalCreate;
  URL.revokeObjectURL = originalRevoke;
});

test.each([undefined, null, {}])('handles an absent or invalid attachment list (%s)', (rows) => {
  render(<FinanceAttachments rows={rows} />);
  expect(screen.getByText('Chưa có chứng từ đính kèm')).toBeInTheDocument();
  expect(apiClient.get).not.toHaveBeenCalled();
});

test('opens a PDF receipt through the authenticated endpoint and releases it when closed', async () => {
  const file = new Blob(['receipt'], { type: 'application/pdf' });
  apiClient.get.mockResolvedValue({ data: file });
  render(<FinanceAttachments rows={[{ id: 'one', kind: 'PAYMENT_PROOF', original_name: 'receipt.pdf' }]} />);

  fireEvent.click(screen.getByRole('button', { name: 'Xem chứng từ thanh toán' }));
  const dialog = within(await screen.findByRole('dialog', { name: 'Xem chứng từ thanh toán' }));
  expect(apiClient.get).toHaveBeenCalledWith('/finance/attachments/one', { responseType: 'blob' });
  expect(URL.createObjectURL).toHaveBeenCalledWith(file);
  expect(dialog.getByTitle('Chứng từ thanh toán')).toHaveAttribute('src', 'blob:finance-preview');
  expect(dialog.getByRole('link', { name: 'Tải tệp' })).toHaveAttribute('download', 'receipt.pdf');
  fireEvent.keyDown(window, { key: 'Escape' });

  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:finance-preview');
});

test('shows the authenticated image preview using metadata when the response has no MIME type', async () => {
  apiClient.get.mockResolvedValue({ data: new Blob(['image']) });
  render(<FinanceAttachments compact rows={[{ id: 'two', kind: 'INVOICE', name: 'invoice.jpg', mimeType: 'image/jpeg' }]} />);

  fireEvent.click(screen.getByRole('button', { name: 'Xem ảnh hóa đơn' }));
  const preview = await screen.findByRole('dialog', { name: 'Xem hóa đơn' });
  expect(within(preview).getByRole('img', { name: 'Hóa đơn' })).toHaveAttribute('src', 'blob:finance-preview');
  fireEvent.mouseDown(preview);
  expect(preview).toBeInTheDocument();
  fireEvent.mouseDown(preview.parentElement);
  expect(preview).not.toBeInTheDocument();
  expect(URL.revokeObjectURL).toHaveBeenCalledTimes(1);
});

test('recovers from an attachment download failure and offers download for an unsupported preview format', async () => {
  let rejectRequest;
  apiClient.get.mockImplementationOnce(() => new Promise((resolve, reject) => { rejectRequest = reject; }))
    .mockResolvedValueOnce({ data: new Blob(['archive'], { type: 'application/zip' }) });
  render(<FinanceAttachments rows={[
    { id: 'three', kind: 'TRANSFER_PROOF', mime_type: 'application/zip' }, { id: 'four', kind: 'OTHER' },
  ]} />);
  fireEvent.click(screen.getByRole('button', { name: 'Xem chứng từ chuyển khoản' }));
  expect(screen.getAllByRole('button', { name: 'Đang mở…' })).toHaveLength(2);
  expect(screen.getAllByRole('button', { name: 'Đang mở…' }).every((button) => button.disabled)).toBe(true);
  await act(async () => { rejectRequest(new Error('offline')); });
  expect(screen.getByRole('alert')).toHaveTextContent('Không tải được chứng từ.');

  fireEvent.click(screen.getByRole('button', { name: 'Xem chứng từ chuyển khoản' }));
  const dialog = within(await screen.findByRole('dialog'));
  expect(dialog.getByText('Định dạng tệp này chưa hỗ trợ xem trước.')).toBeInTheDocument();
  expect(dialog.getByRole('link', { name: 'Tải tệp' })).toHaveAttribute('download', 'chung-tu');
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  fireEvent.click(dialog.getAllByRole('button', { name: 'Đóng' })[0]);
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
});
