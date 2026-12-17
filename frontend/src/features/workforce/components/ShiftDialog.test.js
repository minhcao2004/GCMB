import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { shiftApi } from '../services/shiftApi';
import ShiftDialog from './ShiftDialog';
import AttendancePage from '../pages/AttendancePage';
import { attendanceApi } from '../services/attendanceApi';

jest.mock('../../../api/client', () => ({}));
jest.mock('../services/attendanceApi', () => ({
  ...jest.requireActual('../services/attendanceApi'),
  attendanceApi: { daily: jest.fn() },
}));
jest.mock('../../auth/services/authApi', () => ({ apiErrors: (error) => error.errors }));
jest.mock('../services/shiftApi', () => ({
  ...jest.requireActual('../services/shiftApi'),
  shiftApi: {
    publish: jest.fn(), weekly: jest.fn(), replace: jest.fn(), assign: jest.fn(), register: jest.fn(),
  },
}));

const week = '2026-12-14';
const slot = { date: week, templateId: 'am', capacity: 3, status: 'OPEN', registered: 2, version: 7 };
const shift = { ...slot, id: 'shift-1', endsAt: '2026-12-14T12:00:00Z' };
const assignment = { id: 'assignment-1', shiftId: shift.id, employeeId: 'first', fullName: 'Người cũ', code: 'NV1' };
const data = {
  week, branchName: 'Cơ sở A', templates: [{ id: 'am', startMinute: 480, endMinute: 720 }],
  shifts: [shift], assignments: [assignment], history: [],
  employees: [
    { id: 'first', fullName: 'Người cũ', code: 'NV1' },
    { id: 'second', fullName: 'Người thay', code: 'NV2' },
    { id: 'closed', fullName: 'Người đã chốt', code: 'NV3' },
  ],
  employeeClosings: [{ employeeId: 'closed', month: '2026-12-01' }],
  editableSlots: [week + '/am', '2026-12-15/am'],
};
const scope = { branchId: 'branch-a' };
const originalShowModal = HTMLDialogElement.prototype.showModal;
const originalClose = HTMLDialogElement.prototype.close;

beforeEach(() => {
  jest.useFakeTimers();
  jest.setSystemTime(new Date('2026-12-14T10:00:00Z'));
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
});

afterEach(() => {
  jest.useRealTimers();
  HTMLDialogElement.prototype.showModal = originalShowModal;
  HTMLDialogElement.prototype.close = originalClose;
});

function show(type, overrides = {}) {
  const callbacks = { onSaved: jest.fn(), onClose: jest.fn(), onReload: jest.fn() };
  render(<ShiftDialog dialog={{ type, data, shift, assignment, ...overrides }} manager scope={scope} {...callbacks} />);
  return callbacks;
}

test.each([undefined, null, {}])('renders daily attendance when shift filter options are missing (%s)', async (templates) => {
  attendanceApi.daily.mockResolvedValue({ period: { status: 'OPEN' }, rows: [], templates, timezone: 'Asia/Ho_Chi_Minh' });
  render(<AttendancePage branchScope="branch-a" view="daily" />);
  await waitFor(() => expect(screen.queryByText('Đang tải bảng công…')).not.toBeInTheDocument());
  expect(screen.getByRole('combobox', { name: 'Lọc ca chấm công' }).options).toHaveLength(1);
  expect(screen.getByRole('button', { name: 'Ghi nhận chấm công' })).toBeDisabled();
});

test('keeps the signup count as a lower bound and only publishes editable changed slots', async () => {
  const result = { shifts: [] };
  shiftApi.publish.mockResolvedValue(result);
  const { onSaved } = show('publish');
  const save = screen.getByRole('button', { name: 'Lưu' });
  fireEvent.click(save);
  expect(screen.getByRole('alert')).toHaveTextContent('Chưa có thay đổi để công bố.');
  fireEvent.change(screen.getByLabelText('Số chỗ 2026-12-14 ca 1'), { target: { value: '1' } });
  fireEvent.click(save);
  expect(screen.getByRole('alert')).toHaveTextContent('Số chỗ không được nhỏ hơn 2.');
  expect(shiftApi.publish).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Chọn các ca còn chỉnh được' }));
  fireEvent.change(screen.getByLabelText('Số người mặc định'), { target: { value: '4' } });
  fireEvent.click(screen.getByRole('button', { name: 'Áp dụng cho ca đã chọn' }));
  expect(screen.getByLabelText('Số chỗ 2026-12-16 ca 1')).toBeDisabled();
  await act(async () => { fireEvent.click(save); });
  expect(shiftApi.publish).toHaveBeenCalledWith([
    { date: week, templateId: 'am', open: true, capacity: 4, version: 7 },
    { date: '2026-12-15', templateId: 'am', open: true, capacity: 4, version: null },
  ], scope);
  expect(onSaved).toHaveBeenCalledWith(result, 'Đã cập nhật lịch mở ca trong tuần.');
});

test('expires a modified slot while the dialog is open', () => {
  show('publish', { data: { ...data, editableSlots: [week + '/am'] } });
  const capacity = screen.getByLabelText('Số chỗ 2026-12-14 ca 1');
  fireEvent.change(capacity, { target: { value: '4' } });
  act(() => jest.advanceTimersByTime(2 * 60 * 60 * 1000));
  expect(capacity).toBeDisabled();
  expect(screen.getByRole('status')).toHaveTextContent(/Thay đổi ở ca đã khóa/);
  fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
  expect(screen.getByRole('alert')).toHaveTextContent(/Các ca bạn đã chỉnh hiện đã khóa/);
  expect(shiftApi.publish).not.toHaveBeenCalled();
});

test('replaces an assignee with an eligible employee and the current schedule version', async () => {
  shiftApi.replace.mockResolvedValue({ ok: true });
  const { onSaved } = show('replace');
  const substitute = screen.getByRole('combobox', { name: /Nhân viên làm thay/ });
  expect(screen.queryByRole('option', { name: /Người cũ|Người đã chốt/ })).not.toBeInTheDocument();
  fireEvent.change(substitute, { target: { value: 'second' } });
  const reason = screen.getByLabelText(/Lý do thay người/);
  fireEvent.change(reason, { target: { value: '  ' } });
  fireEvent.click(screen.getByRole('button', { name: 'Lưu' }));
  expect(screen.getByRole('alert')).toHaveTextContent('Vui lòng bổ sung lý do thay người.');
  fireEvent.change(reason, { target: { value: 'Đổi ca theo yêu cầu' } });
  await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Lưu' })); });
  expect(shiftApi.replace).toHaveBeenCalledWith('assignment-1', {
    employeeId: 'second', reason: 'Đổi ca theo yêu cầu', version: 7,
  }, scope);
  expect(onSaved).toHaveBeenCalledWith({ ok: true }, 'Đã cập nhật nhân viên làm thay ca.');
});

test('offers a schedule reload after a stale registration response', async () => {
  shiftApi.register.mockRejectedValue({
    response: { status: 409 }, errors: { form: 'Lịch ca đã thay đổi.' },
  });
  const { onSaved, onReload } = show('register');
  const confirm = screen.getByRole('button', { name: 'Xác nhận đăng ký' });
  await act(async () => { fireEvent.click(confirm); });
  expect(shiftApi.register).toHaveBeenCalledWith('shift-1');
  expect(onSaved).not.toHaveBeenCalled();
  expect(confirm).toBeDisabled();
  expect(screen.getByRole('alert')).toHaveTextContent('Lịch ca đã thay đổi.');
  fireEvent.click(screen.getByRole('button', { name: 'Tải lại lịch để kiểm tra' }));
  expect(onReload).toHaveBeenCalledTimes(1);
});
