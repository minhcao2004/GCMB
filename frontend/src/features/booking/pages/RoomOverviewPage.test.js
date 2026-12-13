import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { ToastStack } from '../../../shared/components/Feedback';
import { authApi } from '../../auth/services/authApi';
import { foodOrderApi } from '../../inventory/services/foodOrderApi';
import { bookingApi } from '../services/bookingApi';
import { checkoutApi } from '../services/checkoutApi';
import RoomOverviewPage from './RoomOverviewPage';
import WalkInDialog from './WalkInDialog';

const mockNavigate = jest.fn();
jest.mock('react-router-dom', () => ({
  Link: ({ to, ...props }) => <a href={to} {...props} />,
  useNavigate: () => mockNavigate,
  useLocation: () => ({ state: null }),
  useParams: () => ({}),
}));
jest.mock('../../auth/services/authApi', () => ({
  authApi: { me: jest.fn(), logout: jest.fn() },
  apiErrors: () => ({ form: 'Không thể tải dữ liệu.' }),
}));
jest.mock('../services/bookingApi', () => ({
  bookingApi: { options: jest.fn(), rooms: jest.fn(), listAll: jest.fn(), availability: jest.fn(), detail: jest.fn(), openWalkIn: jest.fn(),
    stayOptions: jest.fn(), roomChangeQuote: jest.fn(), changeRoom: jest.fn(), extensionQuote: jest.fn(), extendStay: jest.fn() },
}));
jest.mock('../services/checkoutApi', () => ({ checkoutApi: { preview: jest.fn() } }));
jest.mock('../../inventory/services/foodOrderApi', () => ({
  foodOrderApi: {
    staffOrders: jest.fn(),
    servingEmployees: jest.fn(),
    staffMenu: jest.fn(),
    addStaffOrder: jest.fn(),
    confirmRoomOrder: jest.fn(),
    rejectRoomOrder: jest.fn(),
  },
}));

beforeEach(() => {
  foodOrderApi.staffOrders.mockResolvedValue([]);
  foodOrderApi.servingEmployees.mockResolvedValue([]);
});

test('dismisses shared notifications after seven seconds and waits while the close control is focused', () => {
  jest.useFakeTimers();
  try {
    const onClose = jest.fn();
    const first = render(<ToastStack notice="Đã lưu." onCloseNotice={onClose} />);
    act(() => jest.advanceTimersByTime(6999));
    expect(onClose).not.toHaveBeenCalled();
    act(() => jest.advanceTimersByTime(1));
    expect(onClose).toHaveBeenCalledTimes(1);
    first.unmount();

    onClose.mockClear();
    render(<ToastStack notice="Đã lưu." onCloseNotice={onClose} />);
    const closeButton = screen.getByRole('button', { name: 'Đóng thông báo' });
    closeButton.focus();
    act(() => jest.advanceTimersByTime(7000));
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.focusOut(closeButton, { relatedTarget: document.body });
    expect(onClose).toHaveBeenCalledTimes(1);
  } finally {
    jest.useRealTimers();
  }
});

test.each([
  [{ walkInBeforeSubmit: true }, /Chưa gửi yêu cầu mở phòng/, false],
  [{ response: { status: 503 } }, /Máy chủ báo lỗi \(503\)/, true],
  [{}, /Mất kết nối khi gửi yêu cầu/, true],
])('distinguishes walk-in request failures and preserves the uncertain warning', async (failure, message, disabled) => {
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  bookingApi.availability.mockResolvedValue({ rooms: [{ id: 'room-1' }], quote: { expectedAmount: 192000 } });
  bookingApi.openWalkIn.mockRejectedValue(failure);
  render(<WalkInDialog room={{ id: 'room-1', roomTypeId: 'type-1', code: 'Q02', name: 'Queen 02', capacity: 4 }}
    options={{ roomTypes: [{ id: 'type-1', combos: [] }] }} onClose={jest.fn()} onOpened={jest.fn()} />);
  const submit = await screen.findByRole('button', { name: 'Check-in & mở phòng' });
  await screen.findByText(/192\.000/);
  fireEvent.change(screen.getByLabelText(/Họ tên khách/), { target: { value: 'Khách' } });
  fireEvent.change(screen.getByLabelText(/Số điện thoại/), { target: { value: '0900000000' } });
  fireEvent.click(submit);
  expect(await screen.findByRole('alert')).toHaveTextContent(message);
  expect(submit.disabled).toBe(disabled);
  if (disabled) {
    fireEvent.change(screen.getByLabelText(/Họ tên khách/), { target: { value: 'Khách mới' } });
  }
  expect(screen.getByRole('alert')).toHaveTextContent(message);
});

test('renders the room page while data is loading and when no room is returned', async () => {
  authApi.me.mockResolvedValue({ username: 'reception', role: 'RECEPTIONIST' });
  bookingApi.options.mockResolvedValue({ branchName: 'Cơ sở Hải Phòng', timezone: 'Asia/Ho_Chi_Minh', roomTypes: [] });
  bookingApi.listAll.mockResolvedValue([]);
  bookingApi.rooms.mockResolvedValue([]);

  render(<RoomOverviewPage />);

  expect(screen.getByText('Đang kiểm tra phiên đăng nhập…')).toBeInTheDocument();
  expect(await screen.findByRole('heading', { name: 'Phòng', level: 1 })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'GenZ · Về Booking' })).toHaveAttribute('href', '/le-tan/bookings');
  expect(screen.queryByRole('button', { name: 'Tổng quan' })).not.toBeInTheDocument();
  expect(screen.queryByText('reception')).not.toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Thông tin tài khoản' })).toBeEnabled();
  expect(screen.getByRole('button', { name: 'Đăng xuất' })).toBeEnabled();
  expect(await screen.findByText(/Không có phòng phù hợp với bộ lọc này/)).toBeInTheDocument();
});

test('keeps an in-house room occupied after its planned end', async () => {
  const booking = {
    id: 'booking-1', code: 'BK-01', status: 'IN_HOUSE', roomId: 'room-1',
    roomCode: 'DEMO-MB-01', roomName: 'Music Box', roomTypeName: 'Music Box demo',
    plannedStart: '2026-10-12T20:30:00+07:00',
    actualCheckin: '2026-10-12T20:39:00+07:00',
    plannedEnd: '2026-10-12T22:30:00+07:00',
  };
  authApi.me.mockResolvedValue({ username: 'reception', role: 'RECEPTIONIST' });
  bookingApi.options.mockResolvedValue({ branchName: 'Cơ sở Hải Phòng', timezone: 'Asia/Ho_Chi_Minh', roomTypes: [{ id: 'type-1', name: 'Music Box demo', capacity: 4 }] });
  bookingApi.listAll.mockImplementation((params) => Promise.resolve(params.status === 'IN_HOUSE' ? [booking] : []));
  bookingApi.availability.mockResolvedValue({ rooms: [{ id: 'room-1', code: 'DEMO-MB-01', name: 'Music Box', capacity: 4 }] });
  bookingApi.rooms.mockResolvedValue([{ id: 'room-1', code: 'DEMO-MB-01', name: 'Music Box', capacity: 4, roomTypeName: 'Music Box demo', operatingStatus: 'AVAILABLE' }]);
  bookingApi.detail.mockResolvedValue({ booking, charges: [{ status: 'ACTIVE', kind: 'COMBO', description: 'Gói 2 giờ Music Box' }], meter: null });
  checkoutApi.preview.mockResolvedValue({ amount: 5701740, depositBalance: 60000, payableAmount: 5642000 });

  render(<RoomOverviewPage />);

  const room = await screen.findByRole('button', { name: /DEMO-MB-01 Music Box/ });
  expect(room).toHaveTextContent('Đang sử dụng');
  expect(screen.getByRole('button', { name: /Đang sử dụng 1/ })).toBeInTheDocument();
  expect(await screen.findByText('01:51:00')).toBeInTheDocument();
  expect(await screen.findByText('Gói 2 giờ Music Box')).toBeInTheDocument();
  expect(screen.queryByText('BK-01')).not.toBeInTheDocument();
  expect(screen.getByText('Đã dừng tại giờ trả dự kiến')).toBeInTheDocument();
  expect(await screen.findByText('5.642.000đ')).toBeInTheDocument();
  expect(checkoutApi.preview).toHaveBeenCalledWith('booking-1');
});

describe('ordering service from an occupied room', () => {
  const booking = {
    id: 'booking-1', code: 'BK-01', status: 'IN_HOUSE', roomId: 'room-1',
    roomCode: 'Q02', roomName: 'Queen 02',
    plannedStart: '2026-10-12T20:30:00+07:00', plannedEnd: '2026-10-12T22:30:00+07:00',
  };
  const order = {
    id: 'order-1', code: 'QR-01', bookingId: booking.id, channel: 'ROOM_QR',
    roomCode: booking.roomCode, bookingCode: booking.code, roomName: booking.roomName,
    items: [{ id: 'line-1', menuItemId: 'tea', name: 'Trà đào', quantity: 2, unitPrice: 25000 }],
  };
  let showModal;
  let close;

  beforeEach(() => {
    jest.clearAllMocks();
    authApi.me.mockResolvedValue({ role: 'RECEPTIONIST' });
    bookingApi.options.mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh', roomTypes: [] });
    bookingApi.listAll.mockImplementation(({ status }) => Promise.resolve(status === 'IN_HOUSE' ? [booking] : []));
    bookingApi.rooms.mockResolvedValue([{
      id: booking.roomId, code: booking.roomCode, name: booking.roomName, operatingStatus: 'AVAILABLE',
    }]);
    bookingApi.detail.mockResolvedValue({ booking, charges: [] });
    checkoutApi.preview.mockResolvedValue({ payableAmount: 50000 });
    foodOrderApi.servingEmployees.mockResolvedValue([
      { id: 'busy', fullName: 'Nhân viên A', serviceStatus: 'BUSY', activeOrderCount: 1 },
      { id: 'ready', fullName: 'Nhân viên B', serviceStatus: 'READY' },
    ]);
    foodOrderApi.staffMenu.mockResolvedValue([
      { id: 'tea', name: 'Trà đào', salePrice: 25000, category: 'Đồ uống', available: true },
      { id: 'chips', name: 'Khoai chiên', salePrice: 35000, category: 'Đồ ăn', available: true },
      { id: 'sold-out', name: 'Nước cam', salePrice: 20000, category: 'Đồ uống', available: false },
    ]);
    showModal = HTMLDialogElement.prototype.showModal;
    close = HTMLDialogElement.prototype.close;
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
  });

  afterEach(() => {
    HTMLDialogElement.prototype.showModal = showModal;
    HTMLDialogElement.prototype.close = close;
  });

  async function findOrderButton() {
    const button = await screen.findByRole('button', { name: '+ Order dịch vụ' });
    await waitFor(() => expect(button).toBeEnabled());
    return button;
  }

  test('retains selected items through menu filters and retries with the same request key', async () => {
    foodOrderApi.addStaffOrder.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({});
    render(<RoomOverviewPage />);
    fireEvent.click(await findOrderButton());
    const dialog = within(await screen.findByRole('dialog', { name: /Order dịch vụ/ }));
    const submit = await dialog.findByRole('button', { name: 'Ghi nhận order' });
    expect(submit).toBeDisabled();
    expect(dialog.getByLabelText('Nhân viên phụ trách')).toHaveValue('ready');
    expect(dialog.queryByText('Nước cam')).not.toBeInTheDocument();

    fireEvent.click(dialog.getByRole('button', { name: 'Tăng Trà đào' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Tăng Trà đào' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Giảm Trà đào' }));
    fireEvent.change(dialog.getByLabelText('Danh mục'), { target: { value: 'Đồ ăn' } });
    expect(dialog.queryByText('Trà đào')).not.toBeInTheDocument();
    expect(dialog.getByText('25.000đ')).toBeInTheDocument();
    fireEvent.change(dialog.getByPlaceholderText('Nhập tên món…'), { target: { value: 'khong ton tai' } });
    expect(dialog.getByText(/Không tìm thấy kết quả phù hợp/)).toBeInTheDocument();
    fireEvent.click(dialog.getByRole('button', { name: 'Đặt lại bộ lọc' }));
    fireEvent.click(dialog.getByRole('button', { name: 'Tăng Khoai chiên' }));

    fireEvent.click(submit);
    expect((await dialog.findByRole('alert')).textContent).toBeTruthy();
    await waitFor(() => expect(submit).toBeEnabled());
    fireEvent.click(submit);
    expect(await screen.findByText(/Đã ghi nhận yêu cầu món/)).toBeInTheDocument();
    const payload = {
      bookingId: booking.id, assignedEmployeeId: 'ready', idempotencyKey: expect.any(String),
      items: [{ menuItemId: 'tea', quantity: 1 }, { menuItemId: 'chips', quantity: 1 }],
    };
    expect(foodOrderApi.addStaffOrder).toHaveBeenCalledTimes(2);
    expect(foodOrderApi.addStaffOrder).toHaveBeenNthCalledWith(1, payload);
    expect(foodOrderApi.addStaffOrder.mock.calls[1][0]).toEqual(foodOrderApi.addStaffOrder.mock.calls[0][0]);
  });

  test('blocks a new order when checking pending requests fails', async () => {
    render(<RoomOverviewPage />);
    const button = await findOrderButton();
    foodOrderApi.staffOrders.mockRejectedValueOnce(new Error('offline'));
    fireEvent.click(button);
    expect(await screen.findByText(/Chưa kiểm tra được order đang chờ/)).toBeInTheDocument();
    expect(foodOrderApi.staffMenu).not.toHaveBeenCalled();
    expect(button).toBeEnabled();
  });

  test.each(['confirm', 'reject'])('handles a pending QR order before starting a new one (%s)', async (action) => {
    foodOrderApi.confirmRoomOrder.mockResolvedValue({});
    foodOrderApi.rejectRoomOrder.mockResolvedValue({});
    render(<RoomOverviewPage />);
    const button = await findOrderButton();
    foodOrderApi.staffOrders.mockResolvedValueOnce([
      { ...order, id: 'other-room', roomCode: 'Q03' }, { ...order, channel: 'STAFF' }, order,
    ]);
    fireEvent.click(button);
    const dialog = within(await screen.findByRole('dialog', { name: 'Khách gửi yêu cầu món' }));
    expect(dialog.getByText(/Phòng Q02 có 1 order QR đang chờ/)).toBeInTheDocument();
    expect(foodOrderApi.staffMenu).not.toHaveBeenCalled();

    if (action === 'confirm') {
      const quantity = dialog.getByLabelText('Số lượng xác nhận Trà đào');
      fireEvent.change(quantity, { target: { value: '3' } });
      expect(quantity).toHaveValue(2);
      fireEvent.change(quantity, { target: { value: '-1' } });
      expect(dialog.getByRole('button', { name: 'Xác nhận order' })).toBeDisabled();
      fireEvent.change(quantity, { target: { value: '1' } });
      fireEvent.click(dialog.getByRole('button', { name: 'Xác nhận order' }));
      expect(await screen.findByText(/Đã xác nhận order, ghi nhận phí/)).toBeInTheDocument();
      expect(foodOrderApi.confirmRoomOrder).toHaveBeenCalledWith('order-1', {
        assignedEmployeeId: 'ready', items: [{ menuItemId: 'tea', quantity: 1 }],
      });
    } else {
      fireEvent.keyDown(dialog.getByRole('button', { name: 'Để sau' }), { key: 'Escape' });
      expect(screen.queryByRole('dialog', { name: 'Khách gửi yêu cầu món' })).not.toBeInTheDocument();
      fireEvent.click(screen.getByRole('button', { name: 'Xử lý tại đây' }));
      fireEvent.click(screen.getByRole('button', { name: 'Từ chối' }));
      expect(await screen.findByText('Đã từ chối yêu cầu món.')).toBeInTheDocument();
      expect(foodOrderApi.rejectRoomOrder).toHaveBeenCalledWith('order-1');
    }
  });
});

describe('room board and reception actions', () => {
  const property = [
    { id: 'A', code: 'C101', name: 'Cinema 1', roomTypeName: 'Cinema', operatingStatus: 'AVAILABLE', capacity: 4 },
    { id: 'B', code: 'M201', name: 'Nhạc 2', roomTypeName: 'Music box', operatingStatus: 'UNDER_MAINTENANCE' },
    { id: 'C', code: 'M202', name: 'Nhạc 3', roomTypeName: 'Music box', operatingStatus: 'INACTIVE' },
  ];
  const reservation = {
    id: 'reserve-1', code: 'BK-RESERVE', contactName: 'Nguyễn An', status: 'CONFIRMED',
    roomId: 'A', roomCode: 'C101', roomName: 'Cinema 1', roomTypeName: 'Cinema',
    plannedStart: '2026-12-13T10:00:00+07:00', plannedEnd: '2026-12-13T12:00:00+07:00',
  };
  let showModal;
  let close;

  beforeEach(() => {
    jest.clearAllMocks();
    jest.useFakeTimers();
    jest.setSystemTime(new Date('2026-12-13T10:30:00+07:00'));
    showModal = HTMLDialogElement.prototype.showModal;
    close = HTMLDialogElement.prototype.close;
    HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
    authApi.me.mockResolvedValue({ username: 'reception', role: 'RECEPTIONIST' });
    bookingApi.options.mockResolvedValue({ timezone: 'Asia/Ho_Chi_Minh', roomTypes: [] });
    bookingApi.listAll.mockResolvedValue([]);
    bookingApi.rooms.mockResolvedValue(property);
    bookingApi.detail.mockResolvedValue({ booking: reservation, charges: [] });
  });

  afterEach(() => {
    HTMLDialogElement.prototype.showModal = showModal;
    HTMLDialogElement.prototype.close = close;
    jest.useRealTimers();
  });

  async function openBoard() {
    render(<RoomOverviewPage />);
    await act(async () => {});
    return within(screen.getByRole('region', { name: 'Sơ đồ phòng' }));
  }

  test('filters registered room tiers and accented room names while keeping room counts correct', async () => {
    const board = await openBoard();
    expect(board.getByText('Hiển thị 3/3 phòng')).toBeInTheDocument();
    fireEvent.change(board.getByLabelText('Hạng phòng'), { target: { value: 'Music box' } });
    expect(board.queryByRole('button', { name: /C101 Cinema 1/ })).not.toBeInTheDocument();
    expect(board.getByText('Hiển thị 2/3 phòng')).toBeInTheDocument();
    fireEvent.change(board.getByLabelText('Tìm phòng'), { target: { value: 'nhac 2' } });
    expect(board.getByRole('button', { name: /M201 Nhạc 2/ })).toHaveTextContent(/bảo trì/i);
    expect(board.queryByRole('button', { name: /M202 Nhạc 3/ })).not.toBeInTheDocument();
    expect(board.getByText('Hiển thị 1/3 phòng')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Thu gọn chi tiết phòng' }));
    expect(screen.getByRole('button', { name: 'Mở chi tiết phòng' })).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(screen.getByRole('button', { name: 'Mở chi tiết phòng' }));
    expect(screen.getByRole('button', { name: 'Thu gọn chi tiết phòng' })).toHaveAttribute('aria-expanded', 'true');
  });

  test('opens the selected reservation and all daily reservations with the correct navigation state', async () => {
    const later = { ...reservation, id: 'later', code: 'BK-LATER', contactName: 'Khách sau',
      plannedStart: '2026-12-13T18:00:00+07:00', plannedEnd: '2026-12-13T20:00:00+07:00' };
    bookingApi.listAll.mockImplementation(async (params) => params.status ? [] : [reservation, later]);
    await openBoard();
    fireEvent.change(screen.getByLabelText('Ngày xem phòng'), { target: { value: '2026-12-13' } });
    await act(async () => {});
    fireEvent.click(screen.getByRole('button', { name: 'Xem booking phòng này' }));
    expect(mockNavigate).toHaveBeenLastCalledWith('/le-tan/bookings', { state: { bookingDate: '2026-12-13', bookingId: 'reserve-1' } });
    expect(screen.getByRole('button', { name: 'Nhận phòng' })).toBeEnabled();
    fireEvent.click(screen.getByRole('button', { name: 'Nhận phòng' }));
    expect(mockNavigate).toHaveBeenLastCalledWith('/le-tan/bookings/reserve-1/check-in', { state: { bookingDate: '2026-12-13' } });
    fireEvent.click(screen.getByRole('button', { name: 'Xem lịch phòng' }));
    const dialog = within(screen.getByRole('dialog', { name: 'Lịch phòng C101' }));
    const laterRow = within(dialog.getByText(/BK-LATER/).closest('li'));
    fireEvent.click(laterRow.getByRole('button', { name: 'Xem booking' }));
    expect(mockNavigate).toHaveBeenLastCalledWith('/le-tan/bookings', { state: { bookingDate: '2026-12-13', bookingId: 'later' } });
    fireEvent.click(dialog.getByRole('button', { name: 'Đóng lịch phòng' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  test('prevents walk-in checkout actions when viewing a different day', async () => {
    const board = await openBoard();
    fireEvent.change(board.getByLabelText('Ngày xem phòng'), { target: { value: '2026-12-12' } });
    await act(async () => {});
    expect(bookingApi.listAll).toHaveBeenCalledWith({ dateFrom: '2026-12-12', dateTo: '2026-12-12' });
    expect(screen.getByRole('button', { name: 'Mở phòng' })).toBeDisabled();
    expect(screen.getByText('Chọn ngày hôm nay để nhận khách tại quầy.')).toBeInTheDocument();
  });

  test('allows retrying a failed room request and preserves an empty result', async () => {
    bookingApi.rooms.mockRejectedValueOnce(new Error('offline')).mockResolvedValue([]);
    await openBoard();
    expect(screen.getByRole('alert')).toHaveTextContent('Không thể tải dữ liệu.');
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' }));
    await act(async () => {});
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByText(/Không có phòng phù hợp/)).toBeInTheDocument();
  });

  test('retains a room change request after an error and reloads once it succeeds', async () => {
    const inHouse = { ...reservation, status: 'IN_HOUSE', actualCheckin: reservation.plannedStart };
    bookingApi.listAll.mockImplementation(async ({ status }) => status === 'IN_HOUSE' ? [inHouse] : []);
    bookingApi.detail.mockResolvedValue({ booking: inHouse, charges: [] });
    bookingApi.stayOptions.mockResolvedValue({
      availableRooms: [{ id: 'D', code: 'C104', name: 'Cinema 4', operatingStatus: 'AVAILABLE' }], extensionCombos: [],
    });
    bookingApi.roomChangeQuote.mockResolvedValue({
      usedSegmentAmount: 100000, nextSegmentAmount: 200000, adjustmentAmount: 20000, projectedAmount: 300000,
    });
    bookingApi.changeRoom.mockRejectedValueOnce(new Error('updated by another desk'))
      .mockResolvedValueOnce({ booking: { booking: { roomId: 'D' } }, adjustmentAmount: 20000 });
    await openBoard();
    fireEvent.click(screen.getByRole('button', { name: 'Đổi phòng' }));
    await act(async () => {});
    const change = within(screen.getByRole('dialog', { name: 'Đổi phòng hoặc gia hạn' }));
    fireEvent.change(change.getByLabelText(/Nguyên nhân đổi phòng/), { target: { value: 'CUSTOMER' } });
    fireEvent.change(change.getByLabelText('Lý do cụ thể'), { target: { value: 'Khách cần phòng rộng' } });
    await act(async () => {});
    const confirm = change.getByRole('button', { name: 'Xác nhận đổi phòng' });
    fireEvent.click(confirm);
    await act(async () => {});
    expect(change.getByRole('alert')).toHaveTextContent('Không thể tải dữ liệu.');
    fireEvent.click(confirm);
    await act(async () => {});
    const request = { targetRoomId: 'D', cause: 'CUSTOMER', reason: 'Khách cần phòng rộng', idempotencyKey: expect.any(String) };
    expect(bookingApi.changeRoom).toHaveBeenNthCalledWith(1, inHouse.id, request);
    expect(bookingApi.changeRoom.mock.calls[0]).toEqual(bookingApi.changeRoom.mock.calls[1]);
    expect(screen.queryByRole('dialog', { name: 'Đổi phòng hoặc gia hạn' })).not.toBeInTheDocument();
    expect(screen.getByText(/Đã đổi phòng. Điều chỉnh/)).toBeInTheDocument();
    expect(bookingApi.rooms).toHaveBeenCalledTimes(2);
  });

  test('loads an extension quote from room actions and submits the current duration', async () => {
    const inHouse = { ...reservation, status: 'IN_HOUSE', actualCheckin: reservation.plannedStart };
    bookingApi.listAll.mockImplementation(async ({ status }) => status === 'IN_HOUSE' ? [inHouse] : []);
    bookingApi.detail.mockResolvedValue({ booking: inHouse, charges: [] });
    bookingApi.stayOptions.mockResolvedValue({ extensionCombos: [], plannedEnd: inHouse.plannedEnd });
    const quote = { endsAt: '2026-12-13T13:00:00+07:00', quote: { expectedAmount: 80000 } };
    bookingApi.extensionQuote.mockResolvedValue(quote);
    bookingApi.extendStay.mockResolvedValue(quote);
    await openBoard();
    fireEvent.click(screen.getByRole('button', { name: '+ Thêm giờ/combo' }));
    await act(async () => {});
    const extension = within(screen.getByRole('dialog', { name: 'Đổi phòng hoặc gia hạn' }));
    const confirm = extension.getByRole('button', { name: 'Xác nhận gia hạn' });
    expect(confirm).toBeEnabled();
    fireEvent.click(confirm);
    await act(async () => {});
    expect(bookingApi.extendStay).toHaveBeenCalledWith(inHouse.id, expect.objectContaining({
      pricingMode: 'HOURLY', idempotencyKey: expect.any(String),
    }));
    expect(screen.getByText(/Đã gia hạn. Phụ thu/)).toBeInTheDocument();
  });
});
