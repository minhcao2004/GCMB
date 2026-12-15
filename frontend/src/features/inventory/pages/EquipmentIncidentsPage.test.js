import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { equipmentIncidentApi } from '../services/equipmentIncidentApi';
import { incidentToday } from '../components/IncidentDateInput';
import EquipmentIncidentsPage from './EquipmentIncidentsPage';

jest.mock('../../../api/client', () => ({}));
jest.mock('../services/equipmentIncidentApi', () => ({
  equipmentIncidentApi: { list: jest.fn(), assets: jest.fn(), create: jest.fn(), history: jest.fn(), review: jest.fn(), assess: jest.fn(), repair: jest.fn(), document: jest.fn() },
}));

const dayOffset = (days) => new Date(Date.now() + days * 86400000).toISOString().slice(0, 10);
const dueOn = () => dayOffset(4);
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

test('reception selects the incident severity before submitting without planning fields', async () => {
  equipmentIncidentApi.create.mockClear();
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
  const severity = screen.getByLabelText('Mức độ nghiêm trọng *');
  expect(severity).toHaveDisplayValue('Chọn mức độ');
  expect(severity).toBeRequired();
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));
  expect(severity).toHaveAccessibleDescription('Vui lòng chọn mức độ nghiêm trọng.');
  expect(severity).toBeInvalid();
  expect(equipmentIncidentApi.create).not.toHaveBeenCalled();

  fireEvent.change(severity, { target: { value: 'HIGH' } });
  expect(screen.queryByText('Vui lòng chọn mức độ nghiêm trọng.')).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));

  await waitFor(() => expect(equipmentIncidentApi.create).toHaveBeenCalledWith({
    assetId: 'asset-1', description: 'Máy chiếu mất tín hiệu', roomUnusable: false,
    severity: 'HIGH', priority: 'NORMAL',
  }, undefined, 'RECEPTIONIST'));
});

async function openIncident(status, details = {}) {
  equipmentIncidentApi.list.mockResolvedValue([{
    id: 'incident-1', assetCode: 'EQ-01', assetName: 'Máy chiếu', status,
    description: 'Mất tín hiệu', createdAt: '2026-11-28T18:30:00Z', expectedCompletionOn: dueOn(),
    ...details,
  }]);
  render(<EquipmentIncidentsPage user={{ role: 'BRANCH_MANAGER', branchId: 'branch-1' }} />);
  fireEvent.click(await screen.findByRole('button', { name: 'Máy chiếu' }));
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
  expect(dueDate).toHaveAttribute('type', 'date');
  expect(dueDate).toHaveAttribute('min', incidentToday());
  expect(dueDate).toHaveValue(dueOn());
  expect(detail.getAllByText('29/11/2026 · 01:30').length).toBeGreaterThan(0);

  fireEvent.change(detail.getByLabelText(/Phương án xử lý/), { target: { value: 'REPLACE' } });
  await detail.findByRole('option', { name: 'EQ-02 · Máy chiếu dự phòng' });
  fireEvent.change(detail.getByLabelText(/Thiết bị thay thế/), { target: { value: 'spare' } });
  fireEvent.change(detail.getByLabelText('Đơn vị sửa chữa/thay thế'), { target: { value: 'Điện máy A' } });
  fireEvent.change(dueDate, { target: { value: dayOffset(-3) } });
  expect(dueDate).toBeInvalid();
  fireEvent.change(dueDate, { target: { value: dayOffset(7) } });
  fireEvent.input(detail.getByLabelText(/Chi phí dự kiến/), { target: { value: '1250000' } });
  fireEvent.change(detail.getByLabelText(/Đánh giá và ghi chú/), { target: { value: 'Kiểm tra dây tín hiệu' } });
  fireEvent.click(detail.getByRole('button', { name: 'Lưu đánh giá' }));

  expect(await detail.findByText('Đã lưu đánh giá và kế hoạch xử lý.')).toBeInTheDocument();
  expect(equipmentIncidentApi.assess).toHaveBeenCalledWith('incident-1', {
    plan: 'REPLACE', note: 'Kiểm tra dây tín hiệu', replacementAssetId: 'spare',
    planningDetails: { serviceProvider: 'Điện máy A', expectedCompletionOn: dayOffset(7), estimatedCost: '1250000' },
  });
  expect(detail.getByText('EQ-02 · Máy chiếu dự phòng')).toBeInTheDocument();
  const completed = detail.getByLabelText(/Ngày hoàn tất/);
  expect(completed).toHaveAttribute('max', incidentToday());
  fireEvent.change(completed, { target: { value: dayOffset(3) } });
  expect(completed).toBeInvalid();
  expect(detail.queryByRole('button', { name: 'Bắt đầu xử lý' })).not.toBeInTheDocument();
  expect(detail.queryByRole('button', { name: 'Đóng sự cố' })).not.toBeInTheDocument();
});

test('prefills an assessed plan and allows a saved field to be cleared', async () => {
  equipmentIncidentApi.assess.mockResolvedValue({});
  const detail = within(await openIncident('ASSESSED', {
    handlingPlan: 'REPAIR', serviceProvider: 'Điện máy A', assessmentNote: 'Đã kiểm tra nguồn',
    planningDetails: { estimatedCost: '999999999999999999' },
  }));
  fireEvent.click(detail.getByRole('button', { name: 'Sửa đánh giá' }));
  const provider = detail.getByLabelText('Đơn vị sửa chữa/thay thế');
  expect(provider).toHaveValue('Điện máy A');
  expect(detail.getByLabelText(/Đánh giá và ghi chú/)).toHaveValue('Đã kiểm tra nguồn');
  expect(detail.getByLabelText(/Chi phí dự kiến/)).toHaveValue('999.999.999.999.999.999');

  fireEvent.change(provider, { target: { value: '' } });
  fireEvent.click(detail.getByRole('button', { name: 'Lưu đánh giá' }));

  await waitFor(() => expect(equipmentIncidentApi.assess).toHaveBeenCalledWith('incident-1', expect.objectContaining({
    planningDetails: { serviceProvider: null, expectedCompletionOn: dueOn(), estimatedCost: '999999999999999999' },
  })));
});

test('saves a repair result directly and confirms it in the incident detail', async () => {
  equipmentIncidentApi.repair.mockResolvedValue({});
  equipmentIncidentApi.document.mockRejectedValue(new Error('Fixture has no stored document'));
  const detail = within(await openIncident('ASSESSED', {
    handlingPlan: 'REPAIR', serviceProvider: 'Điện máy A', assessmentNote: 'Đã kiểm tra nguồn',
  }));
  fireEvent.click(detail.getByRole('button', { name: 'Cập nhật kết quả sửa chữa' }));
  expect(detail.queryByRole('button', { name: 'Bắt đầu xử lý' })).not.toBeInTheDocument();
  fireEvent.change(detail.getByLabelText(/Ngày hoàn tất/), { target: { value: incidentToday() } });
  fireEvent.input(detail.getByLabelText(/Chi phí thực tế/), { target: { value: '200000' } });
  fireEvent.change(detail.getByLabelText(/Tình trạng thiết bị/), { target: { value: 'IN_USE' } });
  const resultField = detail.getByLabelText(/Kết quả sửa chữa/, { selector: 'textarea' });
  fireEvent.change(resultField, { target: { value: 'Đã sửa nguồn' } });
  const proof = new File(['%PDF-1.7'], 'chung-tu.pdf', { type: 'application/pdf' });
  fireEvent.change(detail.getByLabelText(/Hóa đơn sửa chữa/), { target: { files: [proof] } });
  fireEvent.change(detail.getByLabelText(/Chứng từ chuyển khoản/), { target: { files: [proof] } });
  fireEvent.click(detail.getByRole('button', { name: 'Lưu kết quả' }));

  expect(await detail.findByText('Lưu kết quả thành công.')).toBeInTheDocument();
  expect(detail.getByText('Đã sửa nguồn')).toBeInTheDocument();
  expect(detail.queryByRole('button', { name: 'Đóng sự cố' })).not.toBeInTheDocument();
});

test('manager date entry uses day/month/year and sends an ISO date', async () => {
  equipmentIncidentApi.create.mockResolvedValue('incident-1');
  const asset = await openReport('BRANCH_MANAGER');

  const dueDate = screen.getByLabelText(/Ngày dự kiến hoàn thành/);
  expect(dueDate).toBeRequired();
  expect(dueDate).toHaveAttribute('placeholder', 'dd/mm/yyyy');
  fireEvent.change(dueDate, { target: { value: '31/02/2027' } });
  expect(dueDate).toBeInvalid();
  const displayDue = dueOn().split('-').reverse().join('/');
  fireEvent.change(dueDate, { target: { value: displayDue.replace(/\//g, '') } });
  expect(dueDate).toHaveValue(displayDue);
  expect(dueDate).toBeValid();

  expect(screen.getByLabelText(/Chi phí dự kiến/)).toBeInTheDocument();
  const provider = screen.getByLabelText(/Đơn vị sửa chữa\/thay thế/);
  expect(provider).toBeRequired();
  fireEvent.change(provider, { target: { value: 'Đơn vị sửa chữa A' } });
  fireEvent.change(asset, { target: { value: 'asset-1' } });
  fireEvent.change(screen.getByLabelText(/Mô tả sự cố/), { target: { value: 'Máy chiếu mất tín hiệu' } });
  fireEvent.change(screen.getByLabelText('Mức độ nghiêm trọng *'), { target: { value: 'MEDIUM' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));

  await waitFor(() => expect(equipmentIncidentApi.create).toHaveBeenCalledWith(expect.objectContaining({
    expectedCompletionOn: dueOn(), serviceProvider: 'Đơn vị sửa chữa A', handlingPlan: 'REPAIR', severity: 'MEDIUM',
  }), undefined, 'BRANCH_MANAGER'));
});
