import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import ReceptionOrdersPage from './ReceptionOrdersPage';
import { authApi } from '../../auth/services/authApi';
import { foodOrderApi } from '../services/foodOrderApi';

jest.mock('../../booking/pages/BookingManagementPage', () => ({ AppShell: ({ children }) => children }));
jest.mock('../../auth/services/authApi', () => ({ authApi: { me: jest.fn() }, apiErrors: () => ({ form: 'Không thể tải' }) }));
jest.mock('../services/foodOrderApi', () => ({ foodOrderApi: { staffOrders: jest.fn(), orderRooms: jest.fn(), activeBookings: jest.fn(),
  servingEmployees: jest.fn(), staffMenu: jest.fn(), confirmRoomOrder: jest.fn(), rejectRoomOrder: jest.fn(),
  addStaffOrder: jest.fn(), markServed: jest.fn() } }));

const mockNavigate = jest.fn();
let mockQuery;
jest.mock('react-router-dom', () => ({ useNavigate: () => mockNavigate, useSearchParams: () => [new URLSearchParams(mockQuery)] }));
const item = { id: 'line', menuItemId: 'item', name: 'Món thử', quantity: 1, unitPrice: 20000, amount: 20000 };
const pending = { id: 'pending', status: 'PENDING', roomName: 'Phòng 1', createdAt: '2026-12-02T10:00:00Z', total: 20000, items: [item] };
const accepted = { ...pending, id: 'accepted', status: 'ACCEPTED', roomName: 'Phòng 2', assignedEmployeeId: 'b', assignedEmployeeName: 'Bình' };
let phase;
beforeEach(() => {
  jest.clearAllMocks();phase = 'initial';
  mockQuery = '';
  authApi.me.mockResolvedValue({ role: 'RECEPTIONIST', branchName: 'Cơ sở thử' });
  foodOrderApi.orderRooms.mockResolvedValue([]);foodOrderApi.activeBookings.mockResolvedValue([]);foodOrderApi.staffMenu.mockResolvedValue([]);
  foodOrderApi.servingEmployees.mockImplementation(async () => [
    { id: 'a', fullName: 'An', serviceStatus: 'READY', activeOrderCount: 0, servingRoomCodes: [] },
    { id: 'b', fullName: 'Bình', serviceStatus: phase === 'served' ? 'READY' : 'BUSY',
      activeOrderCount: phase === 'served' ? 0 : phase === 'assigned' ? 2 : 1,
      servingRoomCodes: phase === 'served' ? [] : phase === 'assigned' ? ['R1', 'R2'] : ['R2'] },
  ]);
  foodOrderApi.staffOrders.mockImplementation(async (filter) => {
    const rows = [{ ...pending, status: phase === 'assigned' ? 'ACCEPTED' : 'PENDING' },
      { ...accepted, status: phase === 'served' ? 'SERVED' : 'ACCEPTED' }];
    return filter === 'PENDING' ? rows.filter((row) => row.status === 'PENDING') : rows;
  });
  foodOrderApi.confirmRoomOrder.mockImplementation(async () => { phase = 'assigned'; });
  foodOrderApi.markServed.mockImplementation(async () => { phase = 'served'; });
});

test('assigns a busy employee and refreshes their workload immediately after confirming', async () => {
  render(<ReceptionOrdersPage />);
  await screen.findByText('1 sẵn sàng · 1 đang phục vụ');
  expect(screen.getByRole('button', { name: 'Xác nhận' })).toBeDisabled();
  expect(screen.getByRole('option', { name: 'Bình — Đang phục vụ (1 order) · Phòng R2' })).toBeEnabled();
  fireEvent.change(screen.getByRole('combobox', { name: /Phân công/ }), { target: { value: 'b' } });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận' }));
  expect(await screen.findByText('Đang phục vụ (2 order)')).toBeInTheDocument();
  expect(screen.getByText('Phòng R1, R2')).toBeInTheDocument();
  expect(foodOrderApi.confirmRoomOrder).toHaveBeenCalledWith('pending', expect.objectContaining({ assignedEmployeeId: 'b' }));
});

test('marking an order served refreshes employee readiness without reloading the page', async () => {
  render(<ReceptionOrdersPage />);
  fireEvent.click(await screen.findByRole('button', { name: 'Đánh dấu đã phục vụ' }));
  await waitFor(() => expect(screen.getByText('2 sẵn sàng · 0 đang phục vụ')).toBeInTheDocument());
  expect(foodOrderApi.markServed).toHaveBeenCalledWith('accepted');
});

describe('staff orders and history', () => {
  const originalOpen = HTMLDialogElement.prototype.showModal;
  const originalClose = HTMLDialogElement.prototype.close;

  beforeEach(() => {
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
  });

  afterEach(() => {
    HTMLDialogElement.prototype.showModal = originalOpen;
    HTMLDialogElement.prototype.close = originalClose;
  });

  async function openOrder() {
    fireEvent.click(await screen.findByRole('button', { name: '+ Ghi nhận order' }));
    return within(await screen.findByRole('dialog', { name: /Ghi nhận order/ }));
  }

  test('keeps selected items across filters and preserves a zero price for a complimentary item', async () => {
    mockQuery = '?bookingId=booking-2';
    foodOrderApi.activeBookings.mockResolvedValue([
      { id: 'booking-1', roomName: 'Phòng 1', customerName: 'Khách 1' },
      { id: 'booking-2', roomName: 'Phòng 2', customerName: 'Khách 2' },
    ]);
    foodOrderApi.staffMenu.mockResolvedValue([
      { id: 'tea', name: 'Trà đào', category: 'Đồ uống', available: true, salePrice: 20000 },
      { id: 'rice', name: 'Cơm rang', category: 'Đồ ăn', available: true, salePrice: 45000 },
      { id: 'out', name: 'Hết món', category: 'Đồ ăn', available: false, salePrice: 40000 },
    ]);
    foodOrderApi.addStaffOrder.mockResolvedValue({});

    render(<ReceptionOrdersPage />);
    const order = await openOrder();
    const submit = order.getByRole('button', { name: 'Ghi nhận order' });
    expect(submit).toBeDisabled();
    expect(order.getByLabelText('Booking đang sử dụng')).toHaveValue('booking-2');
    expect(order.getByLabelText('Nhân viên phụ trách')).toHaveValue('a');
    expect(order.queryByText('Hết món')).not.toBeInTheDocument();
    fireEvent.click(order.getByRole('button', { name: 'Tăng Trà đào' }));
    fireEvent.click(order.getByRole('button', { name: 'Tăng Trà đào' }));
    fireEvent.click(order.getByRole('button', { name: 'Giảm Trà đào' }));
    fireEvent.input(order.getByLabelText('Giá Trà đào'), { target: { value: '0' } });
    fireEvent.change(order.getByLabelText('Danh mục'), { target: { value: 'Đồ ăn' } });
    expect(order.queryByText('Trà đào')).not.toBeInTheDocument();
    fireEvent.change(order.getByPlaceholderText('Nhập tên món…'), { target: { value: 'thieu' } });
    expect(order.getByText(/Không tìm thấy kết quả phù hợp/)).toBeInTheDocument();
    fireEvent.click(order.getByRole('button', { name: 'Đặt lại bộ lọc' }));
    fireEvent.click(order.getByRole('button', { name: 'Tăng Cơm rang' }));
    fireEvent.click(submit);

    expect(await screen.findByText(/Đã thêm món vào booking/)).toBeInTheDocument();
    expect(foodOrderApi.addStaffOrder).toHaveBeenCalledWith({
      bookingId: 'booking-2', assignedEmployeeId: 'a', idempotencyKey: expect.any(String),
      items: [{ menuItemId: 'tea', quantity: 1, unitPrice: 0 }, { menuItemId: 'rice', quantity: 1, unitPrice: 45000 }],
    });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  test('reports a recorded order separately from a failed queue refresh', async () => {
    foodOrderApi.activeBookings.mockResolvedValue([{ id: 'booking-1', roomName: 'Phòng 1' }]);
    foodOrderApi.staffMenu.mockResolvedValue([{ id: 'tea', name: 'Trà', available: true, salePrice: 20000 }]);
    foodOrderApi.addStaffOrder.mockImplementation(async () => {
      foodOrderApi.staffOrders.mockRejectedValueOnce(new Error('offline'));
    });
    render(<ReceptionOrdersPage />);
    const order = await openOrder();
    fireEvent.click(order.getByRole('button', { name: 'Tăng Trà' }));
    fireEvent.click(order.getByRole('button', { name: 'Ghi nhận order' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(/Order đã được ghi nhận nhưng chưa tải lại danh sách/);
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(foodOrderApi.addStaffOrder).toHaveBeenCalledTimes(1);
  });

  test('filters served orders by service date and room then clears the date', async () => {
    foodOrderApi.orderRooms.mockResolvedValue([{ id: 'room-2', name: 'Phòng 2' }]);
    foodOrderApi.staffOrders.mockImplementation(async (status) => status === 'SERVED' ? [] : [pending]);
    render(<ReceptionOrdersPage />);
    await screen.findByRole('heading', { name: 'Phòng 1' });
    fireEvent.change(screen.getByLabelText('Hiển thị'), { target: { value: 'SERVED' } });
    expect(await screen.findByText('Chưa có order phục vụ trong ngày này')).toBeInTheDocument();
    const date = screen.getByLabelText('Ngày phục vụ');
    expect(date.value).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    fireEvent.change(date, { target: { value: '2026-12-02' } });
    fireEvent.change(await screen.findByLabelText('Phòng', { selector: 'select' }), { target: { value: 'room-2' } });
    await waitFor(() => expect(foodOrderApi.staffOrders).toHaveBeenCalledWith('SERVED', '2026-12-02', 'room-2'));
    fireEvent.click(await screen.findByRole('button', { name: 'Xóa ngày' }));
    await waitFor(() => expect(foodOrderApi.staffOrders).toHaveBeenCalledWith('SERVED', '', 'room-2'));
  });

  test.each([[404, /Bộ lọc phòng chưa sẵn sàng/], [503, /Không tải được danh sách phòng/]])(
    'keeps orders usable and disables the room selector when its endpoint returns %s', async (status, message) => {
      foodOrderApi.orderRooms.mockRejectedValue({ response: { status } });
      render(<ReceptionOrdersPage />);
      expect(await screen.findByText(message)).toBeInTheDocument();
      expect(screen.getByLabelText('Phòng', { selector: 'select' })).toBeDisabled();
      expect(screen.getByRole('button', { name: 'Từ chối' })).toBeEnabled();
      fireEvent.click(screen.getByRole('button', { name: 'Từ chối' }));
      expect(await screen.findByText('Đã từ chối yêu cầu món.')).toBeInTheDocument();
      expect(foodOrderApi.rejectRoomOrder).toHaveBeenCalledWith('pending');
    },
  );

  test('alerts once for a new pending order after polling', async () => {
    jest.useFakeTimers();
    try {
      const newOrder = { ...pending, id: 'new-order', roomName: 'Phòng 3' };
      let arrived = false;
      foodOrderApi.staffOrders.mockImplementation(async () => arrived ? [pending, newOrder] : [pending]);
      render(<ReceptionOrdersPage />);
      await act(async () => {});
      expect(screen.queryByText(/Khách vừa gửi/)).not.toBeInTheDocument();
      arrived = true;
      await act(async () => { jest.advanceTimersByTime(5000); });
      expect(screen.getByText('Khách vừa gửi 1 yêu cầu món mới.')).toBeInTheDocument();
      expect(screen.getByRole('alert')).toHaveTextContent('Phòng Phòng 3');
      await act(async () => { jest.advanceTimersByTime(5000); });
      expect(screen.getAllByText(/Khách vừa gửi/)).toHaveLength(1);
    } finally {
      jest.useRealTimers();
    }
  });
});
