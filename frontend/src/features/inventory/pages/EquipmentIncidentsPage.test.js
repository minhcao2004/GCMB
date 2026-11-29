import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { equipmentIncidentApi } from '../services/equipmentIncidentApi';
import EquipmentIncidentsPage from './EquipmentIncidentsPage';

jest.mock('../../../api/client', () => ({}));
jest.mock('../services/equipmentIncidentApi', () => ({
  equipmentIncidentApi: { list: jest.fn(), assets: jest.fn(), create: jest.fn(), history: jest.fn(), review: jest.fn(), assess: jest.fn() },
}));

const { showModal } = HTMLDialogElement.prototype;
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
});
afterEach(() => {
  HTMLDialogElement.prototype.showModal = showModal;
  jest.restoreAllMocks();
});

async function openReport(role) {
  equipmentIncidentApi.list.mockResolvedValue([]);
  equipmentIncidentApi.assets.mockResolvedValue([{ id: 'asset-1', code: 'EQ-01', name: 'Máy chiếu' }]);
  render(<EquipmentIncidentsPage user={{ role, branchName: 'Hoa Bằng', branchId: 'branch-1' }} />);
  fireEvent.click(screen.getByRole('button', { name: /Báo sự cố/ }));
  const asset = screen.getByLabelText(/Thiết bị \*/);
  await waitFor(() => expect(asset).toBeEnabled());
  return asset;
}

test('reception can submit an incident without planning fields', async () => {
  equipmentIncidentApi.create.mockResolvedValue('incident-1');
  const asset = await openReport('RECEPTIONIST');
  expect(screen.queryByLabelText(/Ngày dự kiến hoàn thành/)).not.toBeInTheDocument();
  expect(screen.queryByLabelText(/Chi phí dự kiến/)).not.toBeInTheDocument();
  expect(screen.queryByLabelText(/Đơn vị sửa chữa\/thay thế/)).not.toBeInTheDocument();
  expect(screen.queryByLabelText(/Phương án xử lý/)).not.toBeInTheDocument();
  expect(screen.queryByLabelText(/Đề xuất phương án sửa/)).not.toBeInTheDocument();
  expect(screen.getByLabelText(/Ảnh sự cố/)).not.toBeRequired();

  fireEvent.change(asset, { target: { value: 'asset-1' } });
  fireEvent.change(screen.getByLabelText(/Mô tả sự cố/), { target: { value: 'Máy chiếu mất tín hiệu' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));

  await waitFor(() => expect(equipmentIncidentApi.create).toHaveBeenCalledWith({
    assetId: 'asset-1', description: 'Máy chiếu mất tín hiệu', roomUnusable: false,
    severity: 'MEDIUM', priority: 'NORMAL',
  }, undefined, 'RECEPTIONIST'));
});

async function openIncident(status, details = {}) {
  equipmentIncidentApi.list.mockResolvedValue([{
    id: 'incident-1', assetCode: 'EQ-01', assetName: 'Máy chiếu', status,
    description: 'Mất tín hiệu', createdAt: '2026-11-28T18:30:00Z', expectedCompletionOn: '2026-12-02',
    ...details,
  }]);
  render(<EquipmentIncidentsPage user={{ role: 'BRANCH_MANAGER', branchId: 'branch-1' }} />);
  fireEvent.click(await screen.findByRole('button', { name: /EQ-01 · Máy chiếu/ }));
  return screen.findByRole('dialog', { name: 'Chi tiết sự cố' });
}

test('approves in one click and displays a success notification', async () => {
  equipmentIncidentApi.review.mockResolvedValue({});
  const prompt = jest.spyOn(window, 'prompt');
  const detail = await openIncident('WAITING_APPROVAL');

  fireEvent.click(within(detail).getByRole('button', { name: 'Duyệt báo cáo' }));

  expect(await screen.findByText('Duyệt thành công.')).toBeInTheDocument();
  expect(equipmentIncidentApi.review).toHaveBeenCalledWith('incident-1', true, undefined);
  expect(prompt).not.toHaveBeenCalled();
  expect(screen.queryByRole('dialog', { name: 'Chi tiết sự cố' })).not.toBeInTheDocument();
});

test('saves the merged plan fields and assessment together from the incident detail', async () => {
  equipmentIncidentApi.assess.mockResolvedValue({});
  equipmentIncidentApi.assets.mockResolvedValue([{ id: 'spare', code: 'EQ-02', name: 'Máy chiếu dự phòng' }]);
  const detail = within(await openIncident('IN_PROGRESS'));
  expect(detail.getByRole('heading', { name: 'Đánh giá và kế hoạch xử lý' })).toBeInTheDocument();
  expect(detail.queryByRole('heading', { name: 'Thông tin xử lý' })).not.toBeInTheDocument();
  expect(detail.queryByRole('heading', { name: 'Tiến trình' })).not.toBeInTheDocument();
  expect(equipmentIncidentApi.history).not.toHaveBeenCalled();
  const dueDate = detail.getByLabelText('Ngày dự kiến hoàn thành');
  expect(dueDate).toHaveValue('02/12/2026');
  expect(detail.getAllByText('29/11/2026 · 01:30').length).toBeGreaterThan(0);

  fireEvent.change(detail.getByLabelText(/Phương án xử lý/), { target: { value: 'REPLACE' } });
  await detail.findByRole('option', { name: 'EQ-02 · Máy chiếu dự phòng' });
  fireEvent.change(detail.getByLabelText(/Thiết bị thay thế/), { target: { value: 'spare' } });
  fireEvent.change(detail.getByLabelText('Đơn vị sửa chữa/thay thế'), { target: { value: 'Điện máy A' } });
  fireEvent.change(dueDate, { target: { value: '05/12/2026' } });
  fireEvent.input(detail.getByLabelText(/Chi phí dự kiến/), { target: { value: '1250000' } });
  fireEvent.change(detail.getByLabelText(/Đánh giá và ghi chú/), { target: { value: 'Kiểm tra dây tín hiệu' } });
  fireEvent.click(detail.getByRole('button', { name: 'Lưu đánh giá' }));

  expect(await detail.findByText('Đã lưu đánh giá và kế hoạch xử lý.')).toBeInTheDocument();
  expect(equipmentIncidentApi.assess).toHaveBeenCalledWith('incident-1', {
    plan: 'REPLACE', note: 'Kiểm tra dây tín hiệu', replacementAssetId: 'spare',
    planningDetails: { serviceProvider: 'Điện máy A', expectedCompletionOn: '2026-12-05', estimatedCost: '1250000' },
  });
  expect(detail.getByLabelText(/Thiết bị thay thế/)).toHaveValue('spare');
  expect(detail.getByRole('button', { name: 'Bắt đầu xử lý' })).toBeInTheDocument();
});

test('prefills an assessed plan and allows a saved field to be cleared', async () => {
  equipmentIncidentApi.assess.mockResolvedValue({});
  const detail = within(await openIncident('ASSESSED', {
    handlingPlan: 'REPAIR', serviceProvider: 'Điện máy A', assessmentNote: 'Đã kiểm tra nguồn',
    planningDetails: { estimatedCost: '999999999999999999' },
  }));
  const provider = detail.getByLabelText('Đơn vị sửa chữa/thay thế');
  expect(provider).toHaveValue('Điện máy A');
  expect(detail.getByLabelText(/Đánh giá và ghi chú/)).toHaveValue('Đã kiểm tra nguồn');
  expect(detail.getByLabelText(/Chi phí dự kiến/)).toHaveValue('999.999.999.999.999.999');

  fireEvent.change(provider, { target: { value: '' } });
  fireEvent.click(detail.getByRole('button', { name: 'Lưu đánh giá' }));

  await waitFor(() => expect(equipmentIncidentApi.assess).toHaveBeenCalledWith('incident-1', expect.objectContaining({
    planningDetails: { serviceProvider: null, expectedCompletionOn: '2026-12-02', estimatedCost: '999999999999999999' },
  })));
});

test('manager date entry uses day/month/year and sends an ISO date', async () => {
  equipmentIncidentApi.create.mockResolvedValue('incident-1');
  const asset = await openReport('BRANCH_MANAGER');

  const dueDate = screen.getByLabelText(/Ngày dự kiến hoàn thành/);
  expect(dueDate).toBeRequired();
  expect(dueDate).toHaveAttribute('placeholder', 'dd/mm/yyyy');
  fireEvent.change(dueDate, { target: { value: '31/02/2027' } });
  expect(dueDate).toBeInvalid();
  fireEvent.change(dueDate, { target: { value: '02122026' } });
  expect(dueDate).toHaveValue('02/12/2026');
  expect(dueDate).toBeValid();

  expect(screen.getByLabelText(/Chi phí dự kiến/)).toBeInTheDocument();
  const provider = screen.getByLabelText(/Đơn vị sửa chữa\/thay thế/);
  expect(provider).toBeRequired();
  fireEvent.change(provider, { target: { value: 'Đơn vị sửa chữa A' } });
  fireEvent.change(asset, { target: { value: 'asset-1' } });
  fireEvent.change(screen.getByLabelText(/Mô tả sự cố/), { target: { value: 'Máy chiếu mất tín hiệu' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));

  await waitFor(() => expect(equipmentIncidentApi.create).toHaveBeenCalledWith(expect.objectContaining({
    expectedCompletionOn: '2026-12-02', serviceProvider: 'Đơn vị sửa chữa A', handlingPlan: 'REPAIR',
  }), undefined, 'BRANCH_MANAGER'));
});
