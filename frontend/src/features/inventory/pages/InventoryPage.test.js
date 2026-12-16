import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import userEvent from '@testing-library/user-event';
import inventoryApi from '../services/inventoryApi';
import menuItemApi from '../services/menuItemApi';
import InventoryPage from './InventoryPage';

jest.mock('../services/inventoryApi', () => ({
  items: jest.fn(),
  item: jest.fn(),
  metadata: jest.fn(),
  adjust: jest.fn(),
  createItem: jest.fn(),
  receive: jest.fn(),
  item: jest.fn(),
  adjust: jest.fn(),
}));
jest.mock('../services/menuItemApi', () => ({ list: jest.fn() }));

const { scrollTo } = HTMLElement.prototype;
const { showModal, close } = HTMLDialogElement.prototype;
const { createObjectURL, revokeObjectURL } = URL;

beforeEach(() => {
  HTMLElement.prototype.scrollTo = jest.fn();
  HTMLDialogElement.prototype.showModal = function () { this.open = true; };
  HTMLDialogElement.prototype.close = function () {
    this.open = false;
    this.dispatchEvent(new Event('close'));
  };
  URL.createObjectURL = jest.fn(() => 'blob:receipt');
  URL.revokeObjectURL = jest.fn();
  inventoryApi.metadata.mockResolvedValue({ units: [], categories: [] });
});

afterEach(() => {
  cleanup();
  HTMLElement.prototype.scrollTo = scrollTo;
  HTMLDialogElement.prototype.showModal = showModal;
  HTMLDialogElement.prototype.close = close;
  URL.createObjectURL = createObjectURL;
  URL.revokeObjectURL = revokeObjectURL;
  jest.restoreAllMocks();
});

async function openReceipt(onReceiptConfirmed = jest.fn()) {
  render(<InventoryPage user={{ branchName: 'Cơ sở 1' }} onReceiptConfirmed={onReceiptConfirmed} />);
  const open = screen.getByRole('button', { name: 'Ghi nhận nhập hàng' });
  await waitFor(() => expect(open).toBeEnabled());
  fireEvent.click(open);
}

test('explains why a whitespace-only adjustment reason cannot be submitted', async () => {
  const item = { id: 'item-1', sku: 'SKU-01', name: 'Nước', unitName: 'Chai', active: true, quantity: 12, stockVersion: 7 };
  inventoryApi.items.mockResolvedValue([item]);
  inventoryApi.item.mockResolvedValue(item);
  inventoryApi.adjust.mockResolvedValue({});
  render(<InventoryPage user={{ branchName: 'Cơ sở 1' }} />);
  const open = screen.getByRole('button', { name: 'Kiểm kê & điều chỉnh' });
  await waitFor(() => expect(open).toBeEnabled());
  fireEvent.click(open);
  await screen.findByDisplayValue('12');

  const reason = screen.getByLabelText('Lý do *');
  const confirm = screen.getByRole('button', { name: 'Xác nhận điều chỉnh' });
  fireEvent.change(screen.getByLabelText('Tồn thực tế *'), { target: { value: '13' } });
  fireEvent.change(reason, { target: { value: '   ' } });
  expect(confirm).toBeDisabled();
  expect(reason).toHaveAccessibleDescription('Vui lòng nhập lý do điều chỉnh tồn kho.');
  fireEvent.submit(reason.form);
  expect(inventoryApi.adjust).not.toHaveBeenCalled();

  fireEvent.change(reason, { target: { value: 'Kiểm đếm lại' } });
  expect(reason).not.toHaveAttribute('aria-describedby');
  expect(confirm).toBeEnabled();
  fireEvent.submit(reason.form);
  await screen.findByText('Đã điều chỉnh tồn Nước.');
  expect(inventoryApi.adjust).toHaveBeenCalledWith(expect.objectContaining({
    inventoryItemId: 'item-1', expectedStockVersion: 7, expectedQuantity: 12, actualQuantity: 13, reason: 'Kiểm đếm lại',
  }), null);
});

test('marks receipt evidence as required and keeps the selected file until removed', async () => {
  inventoryApi.items.mockResolvedValue([{ id: 'item-1', sku: 'SKU-01', name: 'Nước', active: true }]);
  await openReceipt();

  expect(screen.queryByLabelText('Tham chiếu mua hàng')).not.toBeInTheDocument();
  const input = screen.getByLabelText('Chứng từ *');
  expect(input).toBeRequired();
  expect(input).toBeInvalid();

  const evidence = new File(['receipt'], 'phieu-nhap.pdf', { type: 'application/pdf' });
  userEvent.upload(input, evidence);
  expect(screen.getByLabelText('Chứng từ *')).toBe(input);
  expect(input.files[0]).toBe(evidence);
  expect(screen.getByText(evidence.name)).toBeInTheDocument();

  const setFileInputValue = jest.spyOn(input, 'value', 'set');
  fireEvent.click(screen.getByRole('button', { name: 'Gỡ' }));
  expect(setFileInputValue).toHaveBeenCalledWith('');
  expect(screen.queryByText(evidence.name)).not.toBeInTheDocument();
});

test('shows optional expiry for food and drink and clears it when switching to materials', async () => {
  inventoryApi.items.mockResolvedValue([
    { id: 'drink', sku: 'NUOC', name: 'Nước', category: 'Đồ uống', unitName: 'Chai', active: true },
    { id: 'food', sku: 'BANH', name: 'Bánh', category: 'Đồ ăn', unitName: 'Hộp', active: true },
    { id: 'supply', sku: 'GIAY', name: 'Giấy', category: 'Vật tư tiêu hao', unitName: 'Gói', active: true },
  ]);
  inventoryApi.receive.mockResolvedValue({ code: 'NK-0001' });
  menuItemApi.list.mockResolvedValue([]);
  await openReceipt();

  fireEvent.click(screen.getByRole('button', { name: 'Chọn mặt hàng' }));
  fireEvent.click(screen.getByRole('button', { name: /NUOC · Nước/ }));
  expect(screen.getByLabelText('Hạn sử dụng (không bắt buộc)')).not.toBeRequired();

  fireEvent.click(screen.getByRole('button', { name: 'NUOC · Nước' }));
  fireEvent.click(screen.getByRole('button', { name: /BANH · Bánh/ }));
  const expiry = screen.getByLabelText('Hạn sử dụng (không bắt buộc)');
  expect(expiry).not.toBeRequired();
  fireEvent.change(expiry, { target: { value: '2099-01-01' } });

  fireEvent.click(screen.getByRole('button', { name: 'BANH · Bánh' }));
  fireEvent.click(screen.getByRole('button', { name: /GIAY · Giấy/ }));
  expect(screen.queryByLabelText(/Hạn sử dụng/)).not.toBeInTheDocument();

  fireEvent.change(screen.getByLabelText('Tên phiếu nhập *'), { target: { value: 'Nhập giấy' } });
  fireEvent.change(screen.getByLabelText('Nhà cung cấp *'), { target: { value: 'Nhà phân phối' } });
  fireEvent.change(screen.getByLabelText('Đơn vị nhận *'), { target: { value: 'BASE' } });
  fireEvent.change(screen.getByLabelText('Số lượng nhận *'), { target: { value: '2' } });
  fireEvent.input(screen.getByLabelText('Đơn giá / Gói *'), { target: { value: '1000' } });
  const evidence = new File(['receipt'], 'phieu-nhap.pdf', { type: 'application/pdf' });
  userEvent.upload(screen.getByLabelText('Chứng từ *'), evidence);
  fireEvent.submit(screen.getByLabelText('Tên phiếu nhập *').form);

  await screen.findByText('Đã tạo phiếu nhập.');
  expect(inventoryApi.receive).toHaveBeenCalledWith(expect.objectContaining({
    receiptName: 'Nhập giấy',
    items: [{ inventoryItemId: 'supply', quantity: '2', unitCost: '1000', expiryDate: null }],
  }), evidence);
});

test.each(['Đồ ăn', 'Đồ uống'])('requires initial expiry for a new %s item and carries it to its first receipt', async (categoryName) => {
  inventoryApi.items.mockResolvedValue([]);
  inventoryApi.metadata.mockResolvedValue({
    units: [{ id: 'bottle', name: 'Chai' }], categories: [categoryName, 'Vật tư tiêu hao'],
  });
  inventoryApi.createItem.mockClear();
  inventoryApi.createItem.mockResolvedValue({ id: 'water', sku: 'NUOC', name: 'Nước', category: categoryName, unitName: 'Chai', active: true });
  render(<InventoryPage user={{ branchName: 'Cơ sở 1' }} />);
  await screen.findByText('Chưa có mặt hàng kho');
  fireEvent.click(screen.getByRole('button', { name: 'Thêm mặt hàng' }));
  fireEvent.change(screen.getByLabelText('Tên mặt hàng *'), { target: { value: 'Nước' } });

  const category = screen.getByLabelText('Nhóm hàng *');
  expect(screen.getByLabelText(/Hạn sử dụng lô đầu/)).toBeRequired();
  fireEvent.click(screen.getByRole('button', { name: 'Tạo và mở phiếu nhập' }));
  expect(screen.getByText(/Vui lòng nhập hạn sử dụng lô đầu/)).toBeInTheDocument();
  expect(inventoryApi.createItem).not.toHaveBeenCalled();
  fireEvent.change(category, { target: { value: 'Vật tư tiêu hao' } });
  expect(screen.queryByLabelText(/Hạn sử dụng/)).not.toBeInTheDocument();
  fireEvent.change(category, { target: { value: categoryName } });
  fireEvent.change(screen.getByLabelText(/Hạn sử dụng lô đầu/), { target: { value: '2099-01-01' } });
  fireEvent.click(screen.getByRole('button', { name: 'Tạo và mở phiếu nhập' }));

  const receiptExpiry = await screen.findByLabelText('Hạn sử dụng *');
  expect(receiptExpiry).toHaveValue('2099-01-01');
  expect(receiptExpiry).toBeRequired();
  expect(screen.getByRole('button', { name: 'NUOC · Nước' })).toBeInTheDocument();
  expect(inventoryApi.createItem).toHaveBeenCalledWith(expect.objectContaining({ initialExpiryDate: '2099-01-01' }));
});

test('requires expiry before creating a food item inside an unfinished receipt', async () => {
  inventoryApi.items.mockResolvedValue([{ id: 'existing', sku: 'SKU-01', name: 'Giấy', active: true }]);
  inventoryApi.metadata.mockResolvedValue({
    units: [{ id: 'box', name: 'Hộp' }], categories: ['Đồ ăn'],
  });
  inventoryApi.createItem.mockClear();
  inventoryApi.createItem.mockResolvedValue({ id: 'cake', sku: 'BANH', name: 'Bánh', category: 'Đồ ăn', unitName: 'Hộp', active: true });
  await openReceipt();
  fireEvent.click(screen.getByRole('button', { name: '+ Tạo mặt hàng mới' }));
  fireEvent.change(screen.getByLabelText('Tên mặt hàng *'), { target: { value: 'Bánh' } });

  const expiry = screen.getByLabelText('Hạn sử dụng lô đầu *');
  expect(expiry).toHaveAttribute('aria-required', 'true');
  fireEvent.click(screen.getByRole('button', { name: 'Tạo và chọn mặt hàng' }));
  expect(expiry).toHaveFocus();
  expect(screen.getByText(/Vui lòng nhập hạn sử dụng lô đầu/)).toBeInTheDocument();
  expect(inventoryApi.createItem).not.toHaveBeenCalled();

  fireEvent.change(expiry, { target: { value: '2099-01-01' } });
  fireEvent.click(screen.getByRole('button', { name: 'Tạo và chọn mặt hàng' }));
  expect(await screen.findByLabelText('Hạn sử dụng *')).toHaveValue('2099-01-01');
  expect(inventoryApi.createItem).toHaveBeenCalledWith(expect.objectContaining({ initialExpiryDate: '2099-01-01' }));
});

test('requires review of refreshed inventory before retrying a stale adjustment', async () => {
  const item = {
    id: 'item-1', sku: 'NUOC-01', name: 'Nước', category: 'Đồ uống', active: true,
    unitName: 'Chai', quantity: 10, stockVersion: 3, stockStatus: 'IN_STOCK',
  };
  inventoryApi.items.mockResolvedValue([item]);
  inventoryApi.item.mockResolvedValueOnce(item).mockResolvedValueOnce({ ...item, quantity: 12, stockVersion: 4 });
  inventoryApi.adjust.mockRejectedValueOnce({ response: { status: 409, data: { message: 'Tồn kho đã thay đổi' } } })
    .mockResolvedValueOnce({});
  render(<InventoryPage user={{ branchName: 'Cơ sở 1' }} />);
  const action = screen.getByRole('button', { name: 'Kiểm kê & điều chỉnh' });
  await waitFor(() => expect(action).toBeEnabled());
  fireEvent.click(action);
  const actual = screen.getByLabelText(/Tồn thực tế/);
  const reason = screen.getByLabelText('Lý do *');
  const submit = screen.getByRole('button', { name: 'Xác nhận điều chỉnh' });
  expect(submit).toBeDisabled();
  await waitFor(() => expect(screen.getByLabelText('Tồn hệ thống')).toHaveValue('10'));
  fireEvent.change(reason, { target: { value: 'Kiểm đếm cuối ca' } });
  fireEvent.change(actual, { target: { value: '-1' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Tồn thực tế phải lớn hơn hoặc bằng 0.');
  fireEvent.change(actual, { target: { value: '10' } });
  expect(submit).toBeDisabled();
  fireEvent.change(actual, { target: { value: '8' } });
  fireEvent.click(submit);
  expect(await screen.findByText(/Tồn kho đã thay đổi từ 10 thành 12/)).toBeInTheDocument();
  expect(submit).toBeDisabled();
  expect(actual).toHaveValue(8);
  fireEvent.click(screen.getByRole('button', { name: 'Đã kiểm tra tồn mới' }));
  expect(submit).toBeEnabled();
  fireEvent.click(submit);

  expect(await screen.findByText('Đã điều chỉnh tồn Nước.')).toBeInTheDocument();
  expect(inventoryApi.adjust).toHaveBeenNthCalledWith(1, expect.objectContaining({
    inventoryItemId: 'item-1', expectedStockVersion: 3, expectedQuantity: 10, actualQuantity: 8, reason: 'Kiểm đếm cuối ca',
  }), null);
  expect(inventoryApi.adjust).toHaveBeenNthCalledWith(2, expect.objectContaining({
    expectedStockVersion: 4, expectedQuantity: 12, actualQuantity: 8,
  }), null);
});

test('reports each incomplete receipt field before sending any stock movement', async () => {
  inventoryApi.items.mockResolvedValue([{ id: 'food', sku: 'BANH', name: 'Bánh', category: 'Đồ ăn', unitName: 'Hộp', active: true }]);
  inventoryApi.metadata.mockResolvedValue({ units: [], categories: ['Đồ ăn'] });
  await openReceipt();
  const name = screen.getByLabelText('Tên phiếu nhập *');
  const submit = () => fireEvent.submit(name.form);
  submit();
  expect(screen.getByText('Vui lòng bổ sung tên phiếu nhập.')).toBeInTheDocument();
  fireEvent.change(name, { target: { value: 'Nhập bánh' } });
  submit();
  expect(screen.getByText('Vui lòng bổ sung nhà cung cấp.')).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Nhà cung cấp *'), { target: { value: 'Nhà giao' } });
  submit();
  expect(screen.getByText('Dòng 1: Vui lòng chọn mặt hàng.')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Chọn mặt hàng' }));
  const picker = within(screen.getByRole('dialog', { name: 'Chọn mặt hàng kho' }));
  fireEvent.change(picker.getByRole('searchbox'), { target: { value: 'khong co' } });
  expect(picker.queryByRole('button', { name: /BANH · Bánh/ })).not.toBeInTheDocument();
  fireEvent.change(picker.getByRole('searchbox'), { target: { value: 'banh' } });
  fireEvent.click(picker.getByRole('button', { name: /BANH · Bánh/ }));
  submit();
  expect(screen.getByText(/Dòng 1: Số lượng nhận phải lớn hơn 0/)).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Số lượng nhận *'), { target: { value: '2' } });
  submit();
  expect(screen.getByText(/Dòng 1: Đơn giá/)).toBeInTheDocument();
  fireEvent.input(screen.getByLabelText('Đơn giá / Hộp *'), { target: { value: '9000' } });
  fireEvent.change(screen.getByLabelText('Hạn sử dụng (không bắt buộc)'), { target: { value: '2000-01-01' } });
  submit();
  expect(screen.getByText(/Dòng 1: Hạn sử dụng không được trước ngày nhận hàng/)).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Hạn sử dụng (không bắt buộc)'), { target: { value: '' } });
  submit();
  expect(screen.getByText('Vui lòng bổ sung chứng từ nhập hàng.')).toBeInTheDocument();
  expect(inventoryApi.receive).not.toHaveBeenCalled();
});
