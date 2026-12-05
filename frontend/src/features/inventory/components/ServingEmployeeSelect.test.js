import { fireEvent, render, screen } from '@testing-library/react';
import '@testing-library/jest-dom';
import ServingEmployeeSelect, { ServingEmployeeAvailability } from './ServingEmployeeSelect';
import IncomingRoomOrderDialog from './IncomingRoomOrderDialog';

const ready = { id: 'ready', fullName: 'An', serviceStatus: 'READY', activeOrderCount: 0 };
const busy = { id: 'busy', fullName: 'Bình', serviceStatus: 'BUSY', activeOrderCount: 1 };
const order = { id: 'order', code: 'OD', bookingCode: 'BK', roomCode: 'R1', roomName: 'Phòng 1',
  items: [{ id: 'line', menuItemId: 'item', name: 'Món thử', quantity: 1, unitPrice: 20000 }] };

test('shows text statuses and disables busy employees in assignment options', () => {
  const change = jest.fn();
  render(<><ServingEmployeeAvailability employees={[ready, busy]} />
    <ServingEmployeeSelect employees={[ready, busy]} value="" onChange={change} /></>);
  expect(screen.getByRole('status')).toHaveTextContent('1 sẵn sàng · 1 đang phục vụ');
  expect(screen.getByRole('option', { name: 'Bình — Đang phục vụ (1 order)' })).toBeDisabled();
  fireEvent.change(screen.getByRole('combobox'), { target: { value: 'ready' } });
  expect(change).toHaveBeenCalledWith('ready');
});
test('blocks assignment while everyone is busy then updates when someone becomes ready', () => {
  const { rerender } = render(<ServingEmployeeSelect employees={[busy]} value="" onChange={jest.fn()} />);
  expect(screen.getByRole('combobox')).toBeDisabled();
  expect(screen.getByText(/Tất cả nhân viên trong ca đang phục vụ/)).toBeInTheDocument();
  rerender(<ServingEmployeeSelect employees={[{ ...busy, serviceStatus: 'READY', activeOrderCount: 0 }]} value="" onChange={jest.fn()} />);
  expect(screen.getByRole('combobox')).toBeEnabled();
});
test('guest order popup selects a ready employee even when busy employee appears first', () => {
  const confirm = jest.fn();
  const { rerender } = render(<IncomingRoomOrderDialog orders={[order]} employees={[busy,ready]} onConfirm={confirm} />);
  expect(screen.getByRole('combobox')).toHaveValue('ready');
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận order' }));
  expect(confirm).toHaveBeenCalledWith(order, 'ready', [{ menuItemId: 'item', quantity: 1 }]);
  rerender(<IncomingRoomOrderDialog orders={[order]} employees={[busy,{ ...ready, serviceStatus: 'BUSY', activeOrderCount: 1 }]} onConfirm={confirm} />);
  expect(screen.getByRole('button', { name: 'Xác nhận order' })).toBeDisabled();
});
test('an unavailable or failed status lookup cannot enable assignment', () => {
  render(<ServingEmployeeSelect employees={[ready]} value="ready" onChange={jest.fn()} error="Không tải được trạng thái" />);
  expect(screen.getByRole('combobox')).toBeDisabled();
  expect(screen.getByRole('alert')).toHaveTextContent('Không tải được trạng thái');
});
