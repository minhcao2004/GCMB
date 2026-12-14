import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { bookingApi } from '../services/bookingApi';
import BookingEditDialog from './BookingEditDialog';

jest.mock('../services/bookingApi', () => ({
  bookingApi: { detail: jest.fn(), editOptions: jest.fn() },
}));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: (error) => ({ form: error.message }) }));

const booking = {
  status: 'CONFIRMED', code: 'BK-012', contactName: 'Khách A', contactPhone: '0912345678',
  plannedStart: '2099-06-10T15:30:00Z', plannedEnd: '2099-06-10T17:30:00Z',
  roomTypeId: 'music', expectedAmount: 170000, depositBalance: 50000,
};
const combo = { id: 'combo-90', name: 'Gói 90 phút', durationMinutes: 90, price: 150000 };
const choices = {
  roomTypes: [{ id: 'music', name: 'Music box', combos: [combo] }, { id: 'cinema', name: 'Cinema' }],
  rooms: [{ id: 'room-1' }], combos: [combo], quote: { expectedAmount: 190000 },
};

function open(options = {}) {
  const onUpdate = jest.fn().mockResolvedValue({});
  const onClose = jest.fn();
  render(<BookingEditDialog bookingId="booking-1" timezone="Asia/Ho_Chi_Minh" onClose={onClose}
    onUpdate={onUpdate} {...options} />);
  return { onUpdate, onClose };
}

beforeEach(() => {
  bookingApi.detail.mockResolvedValue({ booking, charges: [], note: 'Ghi chú cũ' });
  bookingApi.editOptions.mockResolvedValue(choices);
});

test('computes the checkout date across midnight at the branch, obtains a fresh quote and submits trimmed fields', async () => {
  const { onUpdate } = open();
  expect(await screen.findByLabelText('Ngày nhận phòng')).toHaveValue('2099-06-10');
  expect(screen.getByLabelText('Giờ nhận phòng')).toHaveValue('22:30');
  fireEvent.change(screen.getByLabelText('Thời lượng thuê (giờ)'), { target: { value: '2.5' } });
  expect(screen.getByLabelText('Ngày trả phòng')).toHaveValue('2099-06-11');
  expect(screen.getByLabelText('Giờ trả phòng')).toHaveValue('01:00');
  fireEvent.change(screen.getByLabelText(/Tên khách/), { target: { value: '  Khách B  ' } });
  fireEvent.change(screen.getByLabelText(/Ghi chú booking/), { target: { value: '  Hẹn trước  ' } });
  const save = screen.getByRole('button', { name: 'Lưu thay đổi' });
  await waitFor(() => expect(save).toBeEnabled());
  fireEvent.click(save);

  expect(bookingApi.editOptions).toHaveBeenLastCalledWith('booking-1', {
    plannedStart: '2099-06-10T15:30:00.000Z', plannedEnd: '2099-06-10T18:00:00.000Z',
    pricingMode: 'HOURLY', roomTypeId: 'music',
  });
  expect(onUpdate).toHaveBeenCalledWith('booking-1', {
    plannedStart: '2099-06-10T15:30:00.000Z', plannedEnd: '2099-06-10T18:00:00.000Z',
    pricingMode: 'HOURLY', roomTypeId: 'music', comboId: null, contactName: 'Khách B',
    contactPhone: '0912345678', note: 'Hẹn trước',
  });
});

test('recalculates combo duration and clears the combo when the selected room class has none', async () => {
  open();
  const save = await screen.findByRole('button', { name: 'Lưu thay đổi' });
  await waitFor(() => expect(save).toBeEnabled());
  fireEvent.click(screen.getByRole('button', { name: 'Combo' }));
  expect(screen.getByLabelText(/Combo sử dụng/)).toHaveValue('combo-90');
  expect(screen.getByLabelText('Giờ trả phòng')).toHaveValue('00:00');
  await waitFor(() => expect(bookingApi.editOptions).toHaveBeenLastCalledWith('booking-1', expect.objectContaining({
    plannedEnd: '2099-06-10T17:00:00.000Z', pricingMode: 'COMBO', comboId: 'combo-90',
  })));
  fireEvent.change(screen.getByRole('combobox', { name: /Hạng phòng/ }), { target: { value: 'cinema' } });
  expect(screen.queryByLabelText(/Combo sử dụng/)).not.toBeInTheDocument();
  expect(screen.getByLabelText('Thời lượng thuê (giờ)')).toBeInTheDocument();
});

test('keeps a confirmed booking open after an update conflict and prevents submitting invalid duration', async () => {
  const update = jest.fn().mockResolvedValue({ error: 'Phòng vừa được đặt.' });
  open({ onUpdate: update });
  const save = await screen.findByRole('button', { name: 'Lưu thay đổi' });
  const duration = screen.getByLabelText('Thời lượng thuê (giờ)');
  fireEvent.change(duration, { target: { value: '0.001' } });
  expect(save).toBeDisabled();
  expect(duration).toHaveAttribute('aria-invalid', 'true');
  fireEvent.change(duration, { target: { value: '2' } });
  await waitFor(() => expect(save).toBeEnabled());
  fireEvent.change(screen.getByLabelText(/Tên khách/), { target: { value: ' ' } });
  fireEvent.click(save);
  expect(screen.getByText('Vui lòng nhập tên khách.')).toBeInTheDocument();
  expect(update).not.toHaveBeenCalled();
  fireEvent.change(screen.getByLabelText(/Tên khách/), { target: { value: 'Khách A' } });
  fireEvent.click(save);
  expect(await screen.findByText('Phòng vừa được đặt.')).toBeInTheDocument();
  expect(screen.getByRole('dialog')).toBeInTheDocument();
  expect(save).toBeEnabled();
});

test('does not show editing controls when the booking is no longer confirmed', async () => {
  bookingApi.detail.mockResolvedValue({ booking: { ...booking, status: 'CANCELLED' } });
  const { onClose } = open();
  expect(await screen.findByRole('alert')).toHaveTextContent(/Chỉ có thể sửa booking đã xác nhận/);
  expect(screen.queryByRole('button', { name: 'Lưu thay đổi' })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Quay lại' }));
  expect(onClose).toHaveBeenCalledTimes(1);
});

test('reports a failed booking load without showing a form', async () => {
  bookingApi.detail.mockRejectedValue(new Error('Không thể tải booking lúc này.'));
  open();
  expect(await screen.findByRole('alert')).toHaveTextContent('Không thể tải booking lúc này.');
  expect(screen.queryByRole('button', { name: 'Lưu thay đổi' })).not.toBeInTheDocument();
});
