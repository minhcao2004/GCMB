import { fireEvent, render, screen } from '@testing-library/react';
import '@testing-library/jest-dom';
import ServingEmployeeSelect, { ServingEmployeeAvailability } from './ServingEmployeeSelect';
import IncomingRoomOrderDialog from './IncomingRoomOrderDialog';

const ready = { id: 'ready', fullName: 'An', serviceStatus: 'READY', activeOrderCount: 0, servingRoomCodes: [] };
const busy = { id: 'busy', fullName: 'Bình', serviceStatus: 'BUSY', activeOrderCount: 3, servingRoomCodes: ['Q02', 'Q03'] };
const order = { id: 'order', code: 'OD', bookingCode: 'BK', roomCode: 'R1', roomName: 'Phòng 1',
  items: [{ id: 'line', menuItemId: 'item', name: 'Món thử', quantity: 1, unitPrice: 20000 }] };

test('shows the current rooms and lets reception select a busy employee', () => {
  const change = jest.fn();
  const { rerender } = render(<><ServingEmployeeAvailability employees={[ready, busy]} />
    <ServingEmployeeSelect employees={[ready, busy]} value="" onChange={change} /></>);
  expect(screen.getByRole('status')).toHaveTextContent('1 sẵn sàng · 1 đang phục vụ');
  expect(screen.getByText('Phòng Q02, Q03')).toBeInTheDocument();
  expect(screen.getByRole('option', { name: 'Bình — Đang phục vụ (3 order) · Phòng Q02, Q03' })).toBeEnabled();
  fireEvent.change(screen.getByRole('combobox'), { target: { value: 'busy' } });
  expect(change).toHaveBeenCalledWith('busy');
  rerender(<><ServingEmployeeAvailability employees={[ready, busy]} />
    <ServingEmployeeSelect employees={[ready, busy]} value="busy" onChange={change} /></>);
  expect(screen.getByText('Đang phục vụ tại phòng Q02, Q03')).toBeInTheDocument();
});
test('allows assignment when everyone in the shift is busy', () => {
  render(<ServingEmployeeSelect employees={[busy]} value="" onChange={jest.fn()} />);
  expect(screen.getByRole('combobox')).toBeEnabled();
});
test('guest order popup prefers a ready employee and keeps the selection when they become busy', () => {
  const confirm = jest.fn();
  const { rerender } = render(<IncomingRoomOrderDialog orders={[order]} employees={[busy,ready]} onConfirm={confirm} />);
  expect(screen.getByRole('combobox')).toHaveValue('ready');
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận order' }));
  expect(confirm).toHaveBeenCalledWith(order, 'ready', [{ menuItemId: 'item', quantity: 1 }]);
  rerender(<IncomingRoomOrderDialog orders={[order]} employees={[busy,{ ...ready, serviceStatus: 'BUSY', activeOrderCount: 1 }]} onConfirm={confirm} />);
  expect(screen.getByRole('combobox')).toHaveValue('ready');
  expect(screen.getByRole('button', { name: 'Xác nhận order' })).toBeEnabled();
});
test('guest order popup can confirm when only a busy employee is available', () => {
  const confirm = jest.fn();
  render(<IncomingRoomOrderDialog orders={[order]} employees={[busy]} onConfirm={confirm} />);
  expect(screen.getByRole('combobox')).toHaveValue('busy');
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận order' }));
  expect(confirm).toHaveBeenCalledWith(order, 'busy', [{ menuItemId: 'item', quantity: 1 }]);
});
test('an unavailable or failed status lookup cannot enable assignment', () => {
  render(<ServingEmployeeSelect employees={[ready]} value="ready" onChange={jest.fn()} error="Không tải được trạng thái" />);
  expect(screen.getByRole('combobox')).toBeDisabled();
  expect(screen.getByRole('alert')).toHaveTextContent('Không tải được trạng thái');
});
