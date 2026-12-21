import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import apiClient from '../../../api/client';
import { equipmentIncidentApi } from '../services/equipmentIncidentApi';
import { incidentToday } from '../components/IncidentDateInput';
import EquipmentIncidentsPage from './EquipmentIncidentsPage';

jest.mock('../../../api/client', () => ({ get: jest.fn() }));
jest.mock('../services/equipmentIncidentApi', () => ({
  equipmentIncidentApi: { list: jest.fn(), assets: jest.fn(), create: jest.fn(), history: jest.fn(), review: jest.fn(), assess: jest.fn(), repair: jest.fn(), document: jest.fn(), updateRepair: jest.fn(), suggest: jest.fn() },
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

async function openReport(role, assets = [{ id: 'asset-1', code: 'EQ-01', name: 'Máy chiếu' }]) {
  equipmentIncidentApi.list.mockResolvedValue([]);
  equipmentIncidentApi.assets.mockResolvedValue(assets);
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

  fireEvent.change(asset, { target: { value: 'may chieu' } });
  fireEvent.keyDown(asset, { key: 'Enter' });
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
  fireEvent.change(asset, { target: { value: 'Máy chiếu khác' } });
  expect(asset).toHaveValue('Máy chiếu khác');
  expect(asset.validationMessage).toBe('Vui lòng chọn thiết bị trong danh sách.');
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));
  expect(equipmentIncidentApi.create).not.toHaveBeenCalled();
  // jsdom 16 không phát sự kiện invalid khi nhấn nút gửi như trình duyệt.
  fireEvent.invalid(asset);
  expect(asset).toHaveAccessibleDescription('Vui lòng chọn thiết bị trong danh sách.');
  expect(asset).toHaveAttribute('aria-invalid', 'true');
  fireEvent.change(asset, { target: { value: 'EQ-01' } });
  fireEvent.keyDown(asset, { key: 'Enter' });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));

  await waitFor(() => expect(equipmentIncidentApi.create).toHaveBeenCalledWith({
    assetId: 'asset-1', description: 'Máy chiếu mất tín hiệu', roomUnusable: false,
    severity: 'HIGH', priority: 'NORMAL',
  }, undefined, 'RECEPTIONIST'));
});

test.each(['BRANCH_MANAGER', 'RECEPTIONIST'])('%s searches assets and clears incompatible selections when the location changes', async role => {
  const input = await openReport(role, [
    { id: 'a', name: 'Điều hòa Daikin', code: 'TS-01', roomCode: 'K01', location: 'King 01' },
    { id: 'b', name: 'Điều hòa Daikin', code: 'TS-02', roomCode: 'K02', location: 'King 02' },
    { id: 'c', name: 'Loa', code: 'TS-03', location: 'Sảnh chính' },
    { id: 'd', name: 'Loa', code: 'TS-04' },
  ]);
  const room = screen.getByLabelText('Phòng / Khu vực');
  const setRoom = name => fireEvent.change(room, { target: { value: within(room).getByRole('option', { name }).value } });
  const search = value => fireEvent.change(input, { target: { value } });
  const options = () => within(screen.getByRole('listbox')).queryAllByRole('option');

  search('K01  dieu HOA');
  expect(options()).toHaveLength(1);
  expect(options()[0]).toHaveTextContent('TS-01');
  expect(input.validity.valid).toBe(false);
  fireEvent.click(options()[0]);
  expect(input).toBeValid();
  setRoom(/K01/);
  expect(input).toHaveValue('Điều hòa Daikin');
  setRoom(/K02/);
  expect(input).toHaveValue('');
  expect(input.validity.valid).toBe(false);
  fireEvent.click(input);
  expect(options()).toHaveLength(1);
  expect(options()[0]).toHaveTextContent('TS-02');
  fireEvent.keyDown(input, { key: 'ArrowDown' });
  fireEvent.keyDown(input, { key: 'Enter' });
  setRoom(/Tất cả/);
  expect(input).toHaveAccessibleDescription(/TS-02/);
  fireEvent.click(input);
  fireEvent.keyDown(input, { key: 'Escape' });
  fireEvent.click(input);
  input.setSelectionRange(4, 4);
  fireEvent(input, new InputEvent('beforeinput', { bubbles: true, inputType: 'insertText', data: 'k' }));
  expect(input.selectionStart).toBe(0);
  expect(input.selectionEnd).toBe(input.value.length);
  search('k01');
  input.setSelectionRange(1, 1);
  fireEvent(input, new InputEvent('beforeinput', { bubbles: true, inputType: 'insertText', data: '0' }));
  expect(input.selectionStart).toBe(1);
  expect(input.selectionEnd).toBe(1);
  search('không tồn tại');
  expect(input.validity.valid).toBe(false);
  expect(screen.getByRole('status')).toHaveTextContent('Không tìm thấy thiết bị');
  fireEvent.keyDown(input, { key: 'Escape' });
  expect(screen.queryByRole('listbox')).not.toBeInTheDocument();
  search('sanh chinh');
  expect(options()[0]).toHaveTextContent('TS-03');
  setRoom('Chưa gán phòng');
  search('ts-04');
  fireEvent.click(options()[0]);
  fireEvent.click(screen.getByRole('button', { name: 'Xóa lựa chọn thiết bị' }));
  expect(input).toHaveValue('');
  expect(input.validity.valid).toBe(false);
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
  fireEvent.click(asset);
  fireEvent.click(screen.getByRole('option', { name: /EQ-01/ }));
  fireEvent.change(screen.getByLabelText(/Mô tả sự cố/), { target: { value: 'Máy chiếu mất tín hiệu' } });
  fireEvent.change(screen.getByLabelText('Mức độ nghiêm trọng *'), { target: { value: 'MEDIUM' } });
  fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cáo' }));

  await waitFor(() => expect(equipmentIncidentApi.create).toHaveBeenCalledWith(expect.objectContaining({
    assetId: 'asset-1', expectedCompletionOn: dueOn(), serviceProvider: 'Đơn vị sửa chữa A', handlingPlan: 'REPAIR', severity: 'MEDIUM',
  }), undefined, 'BRANCH_MANAGER'));
});

test('updates an existing repair using its version while retaining stored evidence', async () => {
  const createObjectURL = URL.createObjectURL;
  const revokeObjectURL = URL.revokeObjectURL;
  URL.createObjectURL = jest.fn(({ type }) => type === 'image/png' ? 'blob:invoice' : 'blob:transfer');
  URL.revokeObjectURL = jest.fn();
  try {
    equipmentIncidentApi.document.mockImplementation((id, kind) => Promise.resolve({
      data: new Blob(['fixture'], { type: kind === 'invoice' ? 'image/png' : 'application/pdf' }),
    }));
    equipmentIncidentApi.updateRepair
      .mockRejectedValueOnce({ response: { data: { detail: 'Phiên bản đã thay đổi' } } })
      .mockResolvedValueOnce({ data: { repairVersion: 8 } });
    const detail = within(await openIncident('VERIFIED', {
      repairVersion: 7, handlingPlan: 'REPAIR', actualCost: '100000', vendorName: 'Xưởng A',
      completedOn: incidentToday(), assetCondition: 'BROKEN', outcome: 'Chờ linh kiện',
      hasInvoice: true, hasTransferProof: true, roomUnusable: true,
    }));
    expect(await detail.findByRole('img', { name: 'Hóa đơn sửa chữa' })).toHaveAttribute('src', 'blob:invoice');
    expect(await detail.findByTitle('Chứng từ chuyển khoản')).toHaveAttribute('src', 'blob:transfer');
    expect(detail.getByText('Phòng không thể phục vụ')).toBeInTheDocument();
    fireEvent.click(detail.getByRole('button', { name: 'Sửa kết quả' }));
    expect(detail.getByLabelText(/Tình trạng thiết bị/)).toHaveValue('REPAIRING');
    expect(detail.getByText('Để trống để giữ hóa đơn hiện tại.')).toBeInTheDocument();
    fireEvent.change(detail.getByLabelText(/Kết quả sửa chữa/, { selector: 'textarea' }), { target: { value: ' Đã thử máy ' } });
    fireEvent.click(detail.getByRole('button', { name: 'Lưu thay đổi' }));
    expect(await detail.findAllByText('Phiên bản đã thay đổi')).not.toHaveLength(0);
    fireEvent.click(detail.getByRole('button', { name: 'Lưu thay đổi' }));
    expect(await detail.findByText('Đã cập nhật kết quả sửa chữa.')).toBeInTheDocument();
    expect(equipmentIncidentApi.updateRepair).toHaveBeenLastCalledWith('incident-1', 7, {
      vendorName: 'Xưởng A', completedOn: incidentToday(), actualCost: '100000',
      assetCondition: 'REPAIRING', outcome: 'Đã thử máy',
    }, null, null);
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:invoice');
    await detail.findByTitle('Chứng từ chuyển khoản');
    fireEvent.click(detail.getAllByRole('button', { name: 'Đóng' }).at(-1));
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:transfer');
  } finally {
    cleanup();
    URL.createObjectURL = createObjectURL;
    URL.revokeObjectURL = revokeObjectURL;
  }
});

test('requires a reason when declining and displays the server error for a rejected action', async () => {
  const prompt = jest.spyOn(window, 'prompt').mockReturnValueOnce('  ').mockReturnValue(' Thiếu ảnh ');
  equipmentIncidentApi.review
    .mockRejectedValueOnce({ response: { data: { message: 'Báo cáo đã được xử lý' } } })
    .mockResolvedValueOnce({});
  const detail = within(await openIncident('WAITING_APPROVAL'));
  const reject = detail.getByRole('button', { name: 'Từ chối' });
  const before = equipmentIncidentApi.review.mock.calls.length;
  fireEvent.click(reject);
  expect(equipmentIncidentApi.review).toHaveBeenCalledTimes(before);
  fireEvent.click(reject);
  expect(await detail.findByText('Báo cáo đã được xử lý')).toBeInTheDocument();
  fireEvent.click(reject);
  expect(await screen.findByText('Đã từ chối báo cáo.')).toBeInTheDocument();
  expect(equipmentIncidentApi.review).toHaveBeenLastCalledWith('incident-1', false, 'Thiếu ảnh');
  expect(prompt).toHaveBeenCalledTimes(3);
});

test('reception can retry a failed repair suggestion while the incident is open', async () => {
  equipmentIncidentApi.list.mockResolvedValue([{
    id: 'incident-2', assetName: 'Quạt', status: 'ASSESSED', createdAt: '2026-11-28',
  }]);
  jest.spyOn(window, 'prompt').mockReturnValueOnce(null).mockReturnValue(' Thay dây nguồn ');
  equipmentIncidentApi.suggest.mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({});
  render(<EquipmentIncidentsPage user={{ role: 'RECEPTIONIST' }} />);
  fireEvent.click(await screen.findByRole('button', { name: 'Quạt' }));
  const suggest = screen.getByRole('button', { name: 'Đề xuất thêm' });
  fireEvent.click(suggest);
  expect(equipmentIncidentApi.suggest).not.toHaveBeenCalled();
  fireEvent.click(suggest);
  const detail = within(screen.getByRole('dialog', { name: 'Chi tiết sự cố' }));
  expect(await detail.findByText('Không thể hoàn tất thao tác.')).toBeInTheDocument();
  fireEvent.click(suggest);
  await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Chi tiết sự cố' })).not.toBeInTheDocument());
  expect(equipmentIncidentApi.suggest).toHaveBeenLastCalledWith('incident-2', 'Thay dây nguồn');
});

test('loads head-office incidents for a chosen branch and combines server search with a report date', async () => {
  apiClient.get.mockResolvedValue({ data: [
    { branchId: 'branch-1', branchName: 'Hoa Bằng' }, { id: 'branch-2', name: 'Hồ Tây' },
  ] });
  equipmentIncidentApi.list.mockImplementation((_filters) => Promise.resolve([
    { id: 'i-1', branchName: 'Hoa Bằng', assetName: 'Loa K01', status: 'CLOSED', actualCost: 80000,
      roomCode: 'K01', severity: 'HIGH', priority: 'URGENT', createdAt: '2026-11-27T18:45:00Z' },
    { id: 'i-2', branchName: 'Hồ Tây', assetName: 'Đèn K02', status: 'WAITING_APPROVAL', estimatedCost: '20000',
      location: 'Quầy', severity: 'LOW', priority: 'NORMAL', createdAt: '2026-11-28T18:00:00Z' },
  ]));
  equipmentIncidentApi.document.mockRejectedValue(new Error('fixture has no stored document'));
  render(<EquipmentIncidentsPage headOffice initialBranchId="branch-1" initialIncidentId="i-1"
    user={{ role: 'HEAD_OFFICE_MANAGER' }} />);
  const detail = within(await screen.findByRole('dialog', { name: 'Chi tiết sự cố' }));
  expect(detail.getByText('K01')).toBeInTheDocument();
  fireEvent.click(detail.getAllByRole('button', { name: 'Đóng' }).at(-1));
  expect(screen.queryByRole('button', { name: /Báo sự cố/ })).not.toBeInTheDocument();
  expect(screen.getByText(/Phạm vi: Hoa Bằng/)).toBeInTheDocument();
  expect(screen.getByRole('columnheader', { name: 'Cơ sở' })).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('Cơ sở'), { target: { value: 'branch-2' } });
  fireEvent.change(screen.getByLabelText('Trạng thái'), { target: { value: 'CLOSED' } });
  fireEvent.change(screen.getByLabelText('Tìm kiếm'), { target: { value: 'loa' } });
  await waitFor(() => expect(equipmentIncidentApi.list).toHaveBeenLastCalledWith(
    { branchId: 'branch-2', status: 'CLOSED', search: 'loa' }, 'HEAD_OFFICE_MANAGER'));
  fireEvent.change(screen.getByLabelText('Ngày báo cáo'), { target: { value: '28/11/2026' } });
  expect(screen.getByRole('button', { name: 'Loa K01' })).toBeInTheDocument();
  expect(screen.queryByRole('button', { name: 'Đèn K02' })).not.toBeInTheDocument();
  expect(screen.getByText(/Phạm vi: Hồ Tây · 1 bản ghi/)).toBeInTheDocument();
});
