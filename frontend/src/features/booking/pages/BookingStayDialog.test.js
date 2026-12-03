import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { bookingApi } from '../services/bookingApi';
import BookingStayDialog from './BookingStayDialog';

jest.mock('../../auth/services/authApi', () => ({ apiErrors: () => ({}) }));
jest.mock('../services/bookingApi', () => ({
  bookingApi: { stayOptions: jest.fn(), roomChangeQuote: jest.fn() },
}));
jest.mock('../services/checkoutApi', () => ({ checkoutApi: { preview: jest.fn() } }));

test('submits a room change without a specific reason', async () => {
  bookingApi.stayOptions.mockResolvedValue({
    availableRooms: [{ id: 'room-2', code: 'K02', name: 'King 02', operatingStatus: 'AVAILABLE' }],
  });
  bookingApi.roomChangeQuote.mockResolvedValue({ totalAmount: 200000 });
  const onSave = jest.fn().mockResolvedValue({ ok: true });
  render(<BookingStayDialog booking={{ id: 'booking-1', code: 'BK-01' }} onSave={onSave} onClose={jest.fn()} />);

  const cause = await screen.findByLabelText(/Nguyên nhân đổi phòng/);
  expect(cause).toBeRequired();
  expect(screen.getByLabelText('Lý do cụ thể')).not.toBeRequired();
  fireEvent.change(cause, { target: { value: 'CUSTOMER' } });
  const submit = screen.getByRole('button', { name: 'Xác nhận đổi phòng' });
  await waitFor(() => expect(submit).toBeEnabled());
  fireEvent.click(submit);

  await waitFor(() => expect(onSave).toHaveBeenCalledWith('change', {
    targetRoomId: 'room-2', cause: 'CUSTOMER', reason: null, idempotencyKey: expect.any(String),
  }));
});
