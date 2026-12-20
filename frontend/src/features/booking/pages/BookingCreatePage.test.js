import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { bookingApi } from '../services/bookingApi';
import BookingCreatePage from './BookingCreatePage';

jest.mock('../services/bookingApi', () => ({ bookingApi: { availability: jest.fn() } }));

const user = { id: 'receptionist-test' };
const draftKey = `gcmb.reception.booking-create.v1:${user.id}`;
const options = {
  roomTypes: [
    { id: 'small', name: 'Phòng nhỏ', capacity: 4 },
    { id: 'large', name: 'Phòng lớn', capacity: 8 },
  ],
};

function renderDraft(overrides) {
  bookingApi.availability.mockImplementation(({ roomTypeId }) => Promise.resolve({
    rooms: roomTypeId === 'small' ? [{ id: 'small-room', capacity: 4 }]
      : [{ id: 'capacity-four', capacity: 4 }, { id: 'capacity-six', capacity: 6 }],
    quote: { expectedAmount: 200000 },
  }));
  window.sessionStorage.setItem(draftKey, JSON.stringify({ form: {
    roomTypeId: 'small', channel: 'ZALO', pricingMode: 'HOURLY',
    contactName: 'Khách mẫu', contactPhone: '0901234567', ...overrides,
  } }));
  const onCreate = jest.fn().mockResolvedValue({ ok: true });
  render(<BookingCreatePage user={user} options={options} onBack={jest.fn()} onCreate={onCreate} />);
  return { onCreate };
}

afterEach(() => {
  window.sessionStorage.removeItem(draftKey);
  bookingApi.availability.mockReset();
});

test('requires a valid actual guest count and shows the selected room type capacity separately', async () => {
  const { onCreate } = renderDraft();
  const capacity = screen.getByLabelText('Sức chứa hạng phòng');
  const guests = screen.getByRole('spinbutton', { name: /Số lượng khách/ });
  const submit = screen.getByRole('button', { name: 'Tạo booking' });

  expect(capacity.tagName).toBe('OUTPUT');
  expect(capacity).toHaveTextContent('Tối đa 4 người');
  expect(guests).toBeRequired();
  expect(guests).toHaveValue(null);
  expect(submit).toBeDisabled();
  await screen.findByText(/Còn 1 phòng trống hạng Phòng nhỏ/);
  expect(bookingApi.availability.mock.lastCall[0]).not.toHaveProperty('guestCount');

  for (const value of ['0', '2.5']) {
    fireEvent.change(guests, { target: { value } });
    expect(guests).toHaveAccessibleDescription('Nhập số lượng khách là số nguyên lớn hơn 0.');
    expect(submit).toBeDisabled();
  }
  fireEvent.change(guests, { target: { value: '7' } });
  expect(guests).toHaveAccessibleDescription('Hạng phòng chỉ chứa tối đa 4 người.');
  expect(submit).toBeDisabled();
  expect(bookingApi.availability.mock.lastCall[0]).not.toHaveProperty('guestCount');

  fireEvent.change(screen.getByLabelText('Hạng phòng *'), { target: { value: 'large' } });
  expect(capacity).toHaveTextContent('Tối đa 8 người');
  await screen.findByText(/Còn 0 phòng hạng Phòng lớn phù hợp/);
  expect(bookingApi.availability).toHaveBeenLastCalledWith(expect.objectContaining({ roomTypeId: 'large', guestCount: 7 }));
  expect(submit).toBeDisabled();
  expect(onCreate).not.toHaveBeenCalled();

  fireEvent.change(guests, { target: { value: '6' } });
  await screen.findByText(/Còn 1 phòng hạng Phòng lớn phù hợp/);
  expect(bookingApi.availability).toHaveBeenLastCalledWith(expect.objectContaining({ roomTypeId: 'large', guestCount: 6 }));
  expect(screen.getByText('6 người', { selector: 'dd' })).toBeInTheDocument();
  expect(submit).toBeEnabled();
  fireEvent.click(submit);

  await waitFor(() => expect(onCreate).toHaveBeenCalledWith(expect.objectContaining({ roomTypeId: 'large', guestCount: 6 })));
});

test('uses a valid guest count restored from the booking draft', async () => {
  const { onCreate } = renderDraft({ guestCount: '3' });
  expect(screen.getByRole('spinbutton', { name: /Số lượng khách/ })).toHaveValue(3);
  expect(screen.getByLabelText('Sức chứa hạng phòng')).toHaveTextContent('Tối đa 4 người');
  await screen.findByText(/Còn 1 phòng hạng Phòng nhỏ phù hợp/);
  expect(bookingApi.availability).toHaveBeenLastCalledWith(expect.objectContaining({ guestCount: 3 }));
  fireEvent.click(screen.getByRole('button', { name: 'Tạo booking' }));
  await waitFor(() => expect(onCreate).toHaveBeenCalledWith(expect.objectContaining({ guestCount: 3 })));
});

test('copies and submits the same transfer content and keeps the cash note separate', async () => {
  const { onCreate } = renderDraft({
    guestCount: '3', contactName: 'Đặng Tuấn Thành', date: '2099-12-20', depositEnabled: true,
  });
  await screen.findByText(/Còn 1 phòng hạng Phòng nhỏ phù hợp/);
  const content = screen.getByLabelText(/Nội dung chuyển khoản/);
  expect(content).toHaveAttribute('readonly');
  expect(content.value).toMatch(/^DANGTUANTHANH991220\d{3}$/);
  const original = content.value;
  const method = screen.getByLabelText(/Phương thức/);
  fireEvent.change(method, { target: { value: 'CASH' } });
  fireEvent.change(screen.getByPlaceholderText('Ghi chú khoản cọc'), { target: { value: 'Tiền mặt' } });
  fireEvent.change(method, { target: { value: 'BANK_TRANSFER' } });
  expect(screen.getByLabelText(/Nội dung chuyển khoản/)).toHaveValue(original);
  const clipboard = Object.getOwnPropertyDescriptor(navigator, 'clipboard');
  const writeText = jest.fn().mockRejectedValueOnce(new Error('Denied')).mockResolvedValue(undefined);
  Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText } });
  try {
    fireEvent.click(screen.getByRole('button', { name: 'Sao chép' }));
    await screen.findByText(/Không thể tự sao chép/);
    fireEvent.click(screen.getByRole('button', { name: 'Sao chép' }));
    await screen.findByText('Đã sao chép nội dung chuyển khoản.');
    expect(writeText).toHaveBeenCalledWith(original);
    expect(onCreate).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Tạo booking' }));
    await waitFor(() => expect(onCreate).toHaveBeenCalledWith(expect.objectContaining({
      paymentMethod: 'BANK_TRANSFER', paymentReference: original,
    })));
  } finally {
    if (clipboard) Object.defineProperty(navigator, 'clipboard', clipboard);
    else delete navigator.clipboard;
  }
});

test('only replaces a conflicting suffix when the receptionist requests it', async () => {
  const { onCreate } = renderDraft({ guestCount: '3', depositEnabled: true, date: '2099-01-02', transferSuffix: '007' });
  onCreate.mockResolvedValueOnce({ transferConflict: 'Nội dung chuyển khoản đã được sử dụng.' });
  await screen.findByText(/Còn 1 phòng hạng Phòng nhỏ phù hợp/);
  const submit = screen.getByRole('button', { name: 'Tạo booking' });
  fireEvent.click(submit);
  const regenerate = await screen.findByRole('button', { name: 'Tạo nội dung mới' });
  expect(screen.getByLabelText(/Nội dung chuyển khoản/)).toHaveValue('KHACHMAU990102007');
  expect(submit).toBeDisabled();
  fireEvent.click(regenerate);
  expect(screen.getByLabelText(/Nội dung chuyển khoản/).value).toMatch(/^KHACHMAU990102(?!007)\d{3}$/);
  expect(submit).toBeEnabled();
});
