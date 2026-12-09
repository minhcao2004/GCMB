import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import ReceptionOrdersPage from './ReceptionOrdersPage';
import { authApi } from '../../auth/services/authApi';
import { foodOrderApi } from '../services/foodOrderApi';

jest.mock('../../booking/pages/BookingManagementPage', () => ({ AppShell: ({ children }) => children }));
jest.mock('../../auth/services/authApi', () => ({ authApi: { me: jest.fn() }, apiErrors: () => ({ form: 'Không thể tải' }) }));
jest.mock('../services/foodOrderApi', () => ({ foodOrderApi: { staffOrders: jest.fn(), orderRooms: jest.fn(), activeBookings: jest.fn(),
  servingEmployees: jest.fn(), staffMenu: jest.fn(), confirmRoomOrder: jest.fn(), markServed: jest.fn() } }));

const mockNavigate = jest.fn();
jest.mock('react-router-dom', () => ({ useNavigate: () => mockNavigate, useSearchParams: () => [new URLSearchParams()] }));
const item = { id: 'line', menuItemId: 'item', name: 'Món thử', quantity: 1, unitPrice: 20000, amount: 20000 };
const pending = { id: 'pending', status: 'PENDING', roomName: 'Phòng 1', createdAt: '2026-12-02T10:00:00Z', total: 20000, items: [item] };
const accepted = { ...pending, id: 'accepted', status: 'ACCEPTED', roomName: 'Phòng 2', assignedEmployeeId: 'b', assignedEmployeeName: 'Bình' };
let phase;
beforeEach(() => {
  jest.clearAllMocks();phase = 'initial';
  authApi.me.mockResolvedValue({ role: 'RECEPTIONIST', branchName: 'Cơ sở thử' });
  foodOrderApi.orderRooms.mockResolvedValue([]);foodOrderApi.activeBookings.mockResolvedValue([]);foodOrderApi.staffMenu.mockResolvedValue([]);
  foodOrderApi.servingEmployees.mockImplementation(async () => [
    { id: 'a', fullName: 'An', serviceStatus: 'READY', activeOrderCount: 0 },
    { id: 'b', fullName: 'Bình', serviceStatus: phase === 'served' ? 'READY' : 'BUSY',
      activeOrderCount: { initial: 1, assigned: 2, served: 0 }[phase] },
  ]);
  foodOrderApi.staffOrders.mockImplementation(async (filter) => {
    const rows = [{ ...pending, status: phase === 'assigned' ? 'ACCEPTED' : 'PENDING' },
      { ...accepted, status: phase === 'served' ? 'SERVED' : 'ACCEPTED' }];
    return filter === 'PENDING' ? rows.filter((row) => row.status === 'PENDING') : rows;
  });
  foodOrderApi.confirmRoomOrder.mockImplementation(async () => { phase = 'assigned'; });
  foodOrderApi.markServed.mockImplementation(async () => { phase = 'served'; });
});

test('assigns another order to a busy employee and refreshes their workload after confirming', async () => {
  render(<ReceptionOrdersPage />);
  await screen.findByText('1 sẵn sàng · 1 đang phục vụ');
  expect(screen.getByRole('button', { name: 'Xác nhận' })).toBeDisabled();
  expect(screen.getByRole('option', { name: 'Bình — Đang phục vụ (1 order)' })).toBeEnabled();
  fireEvent.change(screen.getByRole('combobox', { name: /Phân công/ }), { target: { value: 'b' } });
  fireEvent.click(screen.getByRole('button', { name: 'Xác nhận' }));
  await screen.findByText('Đang phục vụ (2 order)');
  expect(foodOrderApi.confirmRoomOrder).toHaveBeenCalledWith('pending', expect.objectContaining({ assignedEmployeeId: 'b' }));
});

test('marking an order served refreshes employee readiness without reloading the page', async () => {
  render(<ReceptionOrdersPage />);
  fireEvent.click(await screen.findByRole('button', { name: 'Đánh dấu đã phục vụ' }));
  await waitFor(() => expect(screen.getByText('2 sẵn sàng · 0 đang phục vụ')).toBeInTheDocument());
  expect(foodOrderApi.markServed).toHaveBeenCalledWith('accepted');
});
