import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import ExpenseCategoriesTab from './ExpenseCategoriesTab';

const categories = [
  { id: 'water', code: 'WATER', name: 'Tiền nước', category_group: 'UTILITIES', active: true, request_count: 1 },
  { id: 'oven', code: 'OVEN', name: 'Lò nướng', category_group: 'EQUIPMENT', active: false,
    recognition_mode: 'ALLOCATED', default_allocation_months: 12, invoice_required: true, reimbursement_allowed: false },
];

let showModal;
beforeEach(() => {
  showModal = HTMLDialogElement.prototype.showModal;
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
});
afterEach(() => {
  HTMLDialogElement.prototype.showModal = showModal;
  jest.restoreAllMocks();
});

test('finds inactive categories by Vietnamese text and confirms status changes', () => {
  const onSetActive = jest.fn();
  const confirm = jest.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValue(true);
  render(<ExpenseCategoriesTab categories={categories} onSetActive={onSetActive} />);
  expect(screen.getByText('1 hạng mục đang dùng')).toBeInTheDocument();
  expect(screen.queryByText('Lò nướng')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Ngừng dùng' }));
  expect(onSetActive).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Ngừng dùng' }));
  expect(onSetActive).toHaveBeenCalledWith('water', false);
  fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'ALL' } });
  fireEvent.change(screen.getByLabelText('Nhóm chi phí'), { target: { value: 'EQUIPMENT' } });
  fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'thiet bi' } });
  expect(screen.getByText('Phân bổ 12 tháng')).toBeInTheDocument();
  expect(screen.queryByText('Tiền nước')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Bật lại' }));
  expect(confirm).toHaveBeenLastCalledWith('Bật lại hạng mục “Lò nướng”?');
  expect(onSetActive).toHaveBeenLastCalledWith('oven', true);
  fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'không có' } });
  expect(screen.getByText('Không có hạng mục phù hợp.')).toBeInTheDocument();
});

test('preserves allocation settings after save failure and submits normalized values on retry', async () => {
  const onSave = jest.fn().mockResolvedValueOnce(false).mockResolvedValueOnce(true);
  render(<ExpenseCategoriesTab categories={categories} error="Tên hạng mục đã tồn tại" onSave={onSave} />);
  fireEvent.click(screen.getByRole('button', { name: 'Thêm hạng mục' }));
  const dialog = within(screen.getByRole('dialog', { name: 'Thêm hạng mục chi phí' }));
  const save = dialog.getByRole('button', { name: 'Tạo hạng mục' });
  expect(save).toBeDisabled();
  fireEvent.change(dialog.getByLabelText('Tên hạng mục'), { target: { value: '  Phí sửa loa  ' } });
  fireEvent.change(dialog.getByLabelText('Cách ghi nhận'), { target: { value: 'ALLOCATED' } });
  fireEvent.change(dialog.getByLabelText('Số tháng mặc định'), { target: { value: '6' } });
  fireEvent.change(dialog.getByLabelText('Mô tả (tùy chọn)'), { target: { value: 'Thay linh kiện' } });
  fireEvent.click(dialog.getByLabelText('Bắt buộc có hóa đơn'));
  fireEvent.click(dialog.getByLabelText('Cho phép hoàn ứng'));
  fireEvent.click(save);
  expect(await dialog.findByRole('alert')).toHaveTextContent('Tên hạng mục đã tồn tại');
  expect(onSave).toHaveBeenCalledWith(expect.objectContaining({
    name: 'Phí sửa loa', defaultAllocationMonths: 6, description: 'Thay linh kiện',
    invoiceRequired: true, reimbursementAllowed: false,
  }));
  fireEvent.change(dialog.getByLabelText('Cách ghi nhận'), { target: { value: 'IMMEDIATE' } });
  fireEvent.click(save);
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(onSave).toHaveBeenLastCalledWith(expect.objectContaining({ defaultAllocationMonths: null }));
});

test('allows deletion only for unused categories and retains the drawer on failure', async () => {
  const onDelete = jest.fn().mockResolvedValueOnce(false).mockResolvedValueOnce(true);
  jest.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValue(true);
  render(<ExpenseCategoriesTab categories={categories} onDelete={onDelete} />);
  fireEvent.click(screen.getByRole('button', { name: 'Sửa Tiền nước' }));
  expect(screen.queryByRole('button', { name: 'Xóa hạng mục' })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Hủy' }));
  fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'INACTIVE' } });
  fireEvent.click(screen.getByRole('button', { name: 'Sửa Lò nướng' }));
  expect(screen.getByLabelText('Số tháng mặc định')).toHaveValue(12);
  const remove = screen.getByRole('button', { name: 'Xóa hạng mục' });
  fireEvent.click(remove);
  expect(onDelete).not.toHaveBeenCalled();
  fireEvent.click(remove);
  expect(await screen.findByRole('alert')).toHaveTextContent('Không thể lưu hạng mục');
  fireEvent.click(remove);
  await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  expect(onDelete).toHaveBeenLastCalledWith('oven');
});
