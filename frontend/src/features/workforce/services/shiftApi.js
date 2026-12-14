import { formatDateLabel } from '../../../shared/utils/dateLabel';
/**
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: API UC-83–86; ca cố định theo BR-53 và ngày công tại Việt Nam.
 */
import api from '../../../api/client';
const base = (scope) => (scope ? '/branch-management/shifts' : '/reception/shifts');
const headers = (scope) => (scope ? { 'X-GCMB-Branch-Id': scope } : {});
async function write(path, body, scope, method = 'post') {
  const { data: csrf } = await api.get('/auth/csrf');
  return (
    await api[method](path, body, { headers: { ...headers(scope), [csrf.headerName]: csrf.token } })
  ).data;
}
export const shiftApi = {
  // [Xem lịch ca] GET theo tuần. Phạm vi và vai trò quyết định URL nhận yêu cầu.
  weekly: async (week, scope) =>
    (await api.get(base(scope), { params: { week }, headers: headers(scope) })).data,
  // [Mở ca đăng ký] PUT trạng thái và sức chứa cho các ca được gửi.
  publish: (slots, scope) => write(`${base(scope)}/availability`, { slots }, scope, 'put'),
  // Đăng ký ca lấy người đăng ký từ phiên ở backend. FE chỉ gửi ID ca trong đường dẫn.
  // [Đăng ký ca] POST ID ca để đăng ký cho tài khoản trong phiên.
  register: (id) => write(`${base()}/${id}/register`, {}),
  // [Cập nhật lịch ca] POST ID ca và ID nhân viên khi phân công thêm.
  assign: (id, employeeId, scope) => write(`${base(scope)}/${id}/assign`, { employeeId }, scope),
  // [Cập nhật lịch ca] POST ID phân công cũ và dữ liệu người thay.
  replace: (id, body, scope) => write(`${base(scope)}/assignments/${id}/replacement`, body, scope),
};
export const addDays = (date, days) => {
  const value = new Date(`${date}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
};
export const monday = (date) => {
  const weekday = new Date(`${date}T00:00:00Z`).getUTCDay();
  return addDays(date, -(weekday || 7) + 1);
};
export const today = () => {
  const parts = Object.fromEntries(
    new Intl.DateTimeFormat('en-GB', {
      timeZone: 'Asia/Ho_Chi_Minh',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
    })
      .formatToParts(new Date())
      .map((part) => [part.type, part.value])
  );
  return `${parts.year}-${parts.month}-${parts.day}`;
};
export const dateLabel = formatDateLabel;
export const clock = (minutes) =>
  `${String(Math.floor(minutes / 60) % 24).padStart(2, '0')}:${String(minutes % 60).padStart(2, '0')}`;
export const shiftLabel = (template) =>
  `${clock(template.startMinute)}–${clock(template.endMinute)}`;
export const slotKey = (date, templateId) => `${date}/${templateId}`;
