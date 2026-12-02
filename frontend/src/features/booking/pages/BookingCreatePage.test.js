import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { bookingApi } from '../services/bookingApi';
import BookingCreatePage from './BookingCreatePage';

jest.mock('../services/bookingApi', () => ({ bookingApi: { availability: jest.fn() } }));

test('shows the selected room type capacity without submitting a guest count from an old draft', async () => {
  const user = { id: 'receptionist-test' };
  const draftKey = `gcmb.reception.booking-create.v1:${user.id}`;
  const options = {
    roomTypes: [
      { id: 'small', name: 'Phòng nhỏ', capacity: 4 },
      { id: 'large', name: 'Phòng lớn', capacity: 8 },
    ],
  };
  bookingApi.availability.mockResolvedValue({ rooms: [{ id: 'available-room', capacity: 6 }], quote: { expectedAmount: 200000 } });
  window.sessionStorage.setItem(draftKey, JSON.stringify({ form: {
    roomTypeId: 'small', guestCount: '20', channel: 'ZALO', pricingMode: 'HOURLY',
    contactName: 'Khách mẫu', contactPhone: '0901234567',
  } }));
  const onCreate = jest.fn().mockResolvedValue({ ok: true });

  try {
    render(<BookingCreatePage user={user} options={options} onBack={jest.fn()} onCreate={onCreate} />);

    const capacity = screen.getByLabelText('Sức chứa hạng phòng');
    expect(capacity.tagName).toBe('OUTPUT');
    expect(capacity).toHaveTextContent('Tối đa 4 người');
    expect(screen.queryByLabelText(/Số lượng khách/)).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Hạng phòng *'), { target: { value: 'large' } });
    expect(capacity).toHaveTextContent('Tối đa 8 người');
    const submit = screen.getByRole('button', { name: 'Tạo booking' });
    await waitFor(() => expect(submit).toBeEnabled());
    fireEvent.click(submit);

    await waitFor(() => expect(onCreate).toHaveBeenCalledTimes(1));
    expect(onCreate.mock.calls[0][0]).toEqual(expect.objectContaining({ roomTypeId: 'large' }));
    expect(onCreate.mock.calls[0][0]).not.toHaveProperty('guestCount');
  } finally {
    window.sessionStorage.removeItem(draftKey);
  }
});
