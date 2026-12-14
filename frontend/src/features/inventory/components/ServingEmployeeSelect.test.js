import { fireEvent, render, screen } from '@testing-library/react';
import '@testing-library/jest-dom';
import ServingEmployeeSelect, { ServingEmployeeAvailability } from './ServingEmployeeSelect';
import IncomingRoomOrderDialog from './IncomingRoomOrderDialog';

const ready = { id: 'ready', fullName: 'An', serviceStatus: 'READY', activeOrderCount: 0 };
const busy = { id: 'busy', fullName: 'Bình', serviceStatus: 'BUSY', activeOrderCount: 1, servingRoomCodes: ['R2'] };
const order = { id: 'order', code: 'OD', bookingCode: 'BK', roomCode: 'R1', roomName: 'Phòng 1',
  items: [{ id: 'line', menuItemId: 'item', name: 'Món thử', quantity: 1, unitPrice: 20000 }] };

test('shows status and rooms while allowing assignment to busy employees', () => {
  const change = jest.fn();
  render(<><ServingEmployeeAvailability employees={[ready, busy]} />
    <ServingEmployeeSelect employees={[ready, busy]} value="" onChange={change} /></>);
  expect(screen.getByRole('status')).toHaveTextContent('1 sẵn sàng · 1 đang phục vụ');
  expect(screen.getByRole('option', { name: 'Bình — Đang phục vụ (1 order) · Phòng R2' })).toBeEnabled();
  fireEvent.change(screen.getByRole('combobox'), { target: { value: 'busy' } });
  expect(change).toHaveBeenCalledWith('busy');
});
test('blocks assignment when no employee is eligible and enables it when a busy employee is available', () => {
  const { rerender } = render(<ServingEmployeeSelect employees={[]} value="" onChange={jest.fn()} />);
  expect(screen.getByRole('combobox')).toBeDisabled();
  expect(screen.getByText(/Chưa có nhân viên đủ điều kiện trong ca hiện tại/)).toBeInTheDocument();
  rerender(<ServingEmployeeSelect employees={[busy]} value="busy" onChange={jest.fn()} />);
  expect(screen.getByRole('combobox')).toBeEnabled();
  expect(screen.getByText('Đang phục vụ tại phòng R2')).toBeInTheDocument();
});
test('guest order popup selects a ready employee even when busy employee appears first', () => {
  const confirm = jest.fn();
  const { rerender } = render(<IncomingRoomOrderDialog orders={[order]} employees={[busy,ready]} onConfirm={confirm} />);
  expect(screen.getByRole('combobox')).toHaveValue('ready');
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận order' }));
  expect(confirm).toHaveBeenCalledWith(order, 'ready', [{ menuItemId: 'item', quantity: 1 }]);
  rerender(<IncomingRoomOrderDialog orders={[order]} employees={[busy,{ ...ready, serviceStatus: 'BUSY', activeOrderCount: 1 }]} onConfirm={confirm} />);
  expect(screen.getByRole('button', { name: 'Xác nhận order' })).toBeEnabled();
  fireEvent.change(screen.getByRole('combobox'), { target: { value: 'busy' } });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận order' }));
  expect(confirm).toHaveBeenLastCalledWith(order, 'busy', [{ menuItemId: 'item', quantity: 1 }]);
});
test('an unavailable or failed status lookup cannot enable assignment', () => {
  render(<ServingEmployeeSelect employees={[ready]} value="ready" onChange={jest.fn()} error="Không tải được trạng thái" />);
  expect(screen.getByRole('combobox')).toBeDisabled();
  expect(screen.getByRole('alert')).toHaveTextContent('Không tải được trạng thái');
});
