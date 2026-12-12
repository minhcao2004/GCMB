import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import apiClient from '../../../api/client';
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import { equipmentAssetApi } from '../services/equipmentAssetApi';
import { equipmentIncidentApi } from '../services/equipmentIncidentApi';
import EquipmentTransfersPage from './EquipmentTransfersPage';

jest.mock('../../../api/client', () => ({ get: jest.fn() }));
jest.mock('../services/equipmentAssetApi', () => ({
  equipmentAssetApi: { list: jest.fn(), options: jest.fn() },
}));
jest.mock('../services/equipmentIncidentApi', () => ({
  equipmentIncidentApi: { transfers: jest.fn(), createTransfer: jest.fn(), handover: jest.fn(), receive: jest.fn() },
}));

const branchUser = { role: 'BRANCH_MANAGER', branchId: 'home', branchName: 'Cơ sở Hoàng Mai' };
const headOfficeUser = { role: 'HEAD_OFFICE_MANAGER' };
const branches = [
  { id: 'source', name: 'Cơ sở Đống Đa' },
  { id: 'home', name: 'Cơ sở Hoàng Mai' },
  { id: 'destination', name: 'Cơ sở Long Biên' },
];
const waiting = {
  id: 'waiting-01', assetCode: 'EQ-001', assetName: 'Máy bơm', reason: 'Bổ sung thiết bị', status: 'REQUESTED',
  fromBranchId: 'source', fromBranchName: 'Cơ sở Đống Đa', toBranchId: 'home', toBranchName: branchUser.branchName,
  createdAt: '2026-11-30T20:20:00Z',
};
const incoming = {
  id: 'incoming-01', assetCode: 'EQ-002', assetName: 'Màn hình LED', reason: 'Thay thiết bị', status: 'IN_TRANSIT',
  fromBranchId: 'other', fromBranchName: 'Cơ sở Thanh Xuân', toBranchId: 'home', toBranchName: branchUser.branchName,
  transferDate: '2026-12-02', createdAt: '2026-11-29T05:30:00Z',
};
const outgoing = {
  id: 'outgoing-01', assetCode: 'EQ-003', assetName: 'Máy chiếu', reason: 'Điều phối kho', status: 'REQUESTED',
  fromBranchId: 'home', fromBranchName: branchUser.branchName, toBranchId: 'destination', toBranchName: 'Cơ sở Long Biên',
  transferDate: '2025-12-02', createdAt: '2025-12-02T05:30:00Z',
};
const rows = [waiting, incoming, outgoing];

beforeEach(() => {
  apiClient.get.mockResolvedValue({ data: branches });
  equipmentAssetApi.list.mockResolvedValue([{ id: 'asset-1', code: 'EQ-001', name: 'Máy bơm' }]);
  equipmentAssetApi.options.mockResolvedValue({ rooms: [] });
  equipmentIncidentApi.transfers.mockResolvedValue(rows);
  equipmentIncidentApi.createTransfer.mockResolvedValue('new-transfer');
  equipmentIncidentApi.receive.mockResolvedValue({});
});

test.each([['head office', headOfficeUser, true], ['branch manager', branchUser, false]])('filters transfer dates and Vietnamese search terms for %s', async (_role, user, headOffice) => {
  render(<EquipmentTransfersPage user={user} headOffice={headOffice} />);
  const table = within(screen.getByRole('table'));
  expect(await table.findByText('01/12/2026')).toBeInTheDocument();
  expect(table.getByText('02/12/2026')).toBeInTheDocument();
  expect(table.getByText('02/12/2025')).toBeInTheDocument();

  const search = screen.getByRole('searchbox', { name: /Tìm kiếm/ });
  const period = screen.getByLabelText('Lọc theo ngày');
  fireEvent.change(search, { target: { value: 'man hinh' } });
  expect(table.getByText(/EQ-002 · Màn hình LED/)).toBeInTheDocument();
  expect(table.queryByText(/EQ-001 · Máy bơm/)).not.toBeInTheDocument();

  fireEvent.change(period, { target: { value: 'DAY' } });
  fireEvent.change(screen.getByLabelText('Ngày'), { target: { value: '01/12/2026' } });
  expect(table.queryByText(/EQ-002 · Màn hình LED/)).not.toBeInTheDocument();
  fireEvent.change(search, { target: { value: '' } });
  expect(table.getByText(/EQ-001 · Máy bơm/)).toBeInTheDocument();
  expect(table.queryByText(/EQ-002 · Màn hình LED/)).not.toBeInTheDocument();

  fireEvent.change(period, { target: { value: 'MONTH' } });
  fireEvent.change(screen.getByLabelText('Tháng'), { target: { value: '12/2026' } });
  expect(table.getByText(/EQ-001 · Máy bơm/)).toBeInTheDocument();
  expect(table.getByText(/EQ-002 · Màn hình LED/)).toBeInTheDocument();
  expect(table.queryByText(/EQ-003 · Máy chiếu/)).not.toBeInTheDocument();

  fireEvent.change(period, { target: { value: 'YEAR' } });
  fireEvent.change(screen.getByLabelText('Năm'), { target: { value: '2025' } });
  expect(table.getByText(/EQ-003 · Máy chiếu/)).toBeInTheDocument();
  expect(table.queryByText(/EQ-001 · Máy bơm/)).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Xóa bộ lọc' }));
  expect(table.getByText(/EQ-001 · Máy bơm/)).toBeInTheDocument();
});

test('head office sends the selected transfer date in ISO format', async () => {
  render(<EquipmentTransfersPage user={headOfficeUser} headOffice />);
  const transferDate = screen.getByLabelText(/Ngày điều chuyển/);
  expect(transferDate).toHaveValue(formatDateLabel(new Date().toISOString()));

  await screen.findByRole('option', { name: 'EQ-001 · Máy bơm' });
  const origin = screen.getByLabelText(/Cơ sở nguồn/);
  expect(origin).toHaveValue('source');
  fireEvent.change(screen.getByLabelText(/^Thiết bị/), { target: { value: 'asset-1' } });
  fireEvent.change(screen.getByLabelText(/Cơ sở nhận/), { target: { value: 'home' } });
  fireEvent.change(transferDate, { target: { value: '04/12/2026' } });
  fireEvent.change(screen.getByLabelText(/Lý do/), { target: { value: 'Bổ sung cho cơ sở nhận' } });
  fireEvent.click(screen.getByRole('button', { name: 'Tạo yêu cầu' }));

  await waitFor(() => expect(equipmentIncidentApi.createTransfer).toHaveBeenCalledWith({
    assetId: 'asset-1', toBranchId: 'home', reason: 'Bổ sung cho cơ sở nhận', transferDate: '2026-12-04',
  }));
  expect(equipmentIncidentApi.transfers.mock.calls.every(([headOffice, branchId]) => headOffice && !branchId)).toBe(true);
});

test('branch manager confirms the receiving room after handover', async () => {
  equipmentAssetApi.options.mockResolvedValue({ rooms: [{ id: 'room-2', code: 'K02', name: 'Phòng K02' }] });
  equipmentIncidentApi.transfers.mockResolvedValueOnce(rows)
    .mockResolvedValue([waiting, { ...incoming, status: 'COMPLETED' }, outgoing]);
  render(<EquipmentTransfersPage user={branchUser} />);

  const pendingRow = within(await screen.findByRole('row', { name: /EQ-001 · Máy bơm/ }));
  const readyRow = within(screen.getByRole('row', { name: /EQ-002 · Màn hình LED/ }));
  const outboundRow = within(screen.getByRole('row', { name: /EQ-003 · Máy chiếu/ }));
  expect(pendingRow.getByRole('button', { name: 'Xác nhận tiếp nhận' })).toBeDisabled();
  expect(readyRow.getByRole('cell', { name: /Từ\s+Cơ sở Thanh Xuân/ })).toBeInTheDocument();
  expect(readyRow.queryByRole('cell', { name: /Cơ sở Hoàng Mai/ })).not.toBeInTheDocument();
  expect(outboundRow.getByRole('cell', { name: /Đến\s+Cơ sở Long Biên/ })).toBeInTheDocument();
  expect(readyRow.queryByRole('combobox')).not.toBeInTheDocument();
  expect(equipmentAssetApi.options).not.toHaveBeenCalled();

  const receive = readyRow.getByRole('button', { name: 'Xác nhận tiếp nhận' });
  expect(receive).toBeEnabled();
  fireEvent.click(receive);
  const room = await readyRow.findByRole('combobox', { name: 'Phòng nhận' });
  expect(readyRow.getByRole('button', { name: 'Lưu tiếp nhận' })).toBeDisabled();
  await readyRow.findByRole('option', { name: 'K02 · Phòng K02' });
  fireEvent.change(room, { target: { value: 'room-2' } });
  fireEvent.click(readyRow.getByRole('button', { name: 'Lưu tiếp nhận' }));

  await readyRow.findByText('Đã tiếp nhận');
  expect(equipmentIncidentApi.receive).toHaveBeenCalledWith(incoming.id, { toRoomId: 'room-2', note: '' });
});
