import api from '../../../api/client';
import { foodOrderApi } from '../../inventory/services/foodOrderApi';

// Lấy CSRF mới trước mỗi yêu cầu ghi và gửi cookie phiên kèm theo.
// GCMB-FLOW: BOOKING-CREATE / BOOKING-CHECKIN [HTTP] — lấy CSRF rồi gửi lệnh ghi bằng Axios.
// baseURL ở api/client.js mặc định là /api/v1; return response.data trả JSON BookingDetail về hàm gọi.
async function mutate(method, path, body, markPreflightFailure = false) {
  let csrf;
  try { ({ data: csrf } = await api.get('/auth/csrf')); }
  catch (error) {
    if (markPreflightFailure) error.walkInBeforeSubmit = true;
    throw error;
  }
  const response = await api.request({
    method,
    url: path,
    data: body,
    headers: { [csrf.headerName]: csrf.token },
  });
  return response.data;
}

// Lấy đủ các trang khi cần đối chiếu mọi phòng đang được sử dụng.
async function listAll(params = {}) {
  const pageSize = 100;
  const first = (await api.get('/reception/bookings', { params: { ...params, page: 0, size: pageSize } })).data;
  if (first.totalPages <= 1) return first.items || [];
  const pages = await Promise.all(Array.from({ length: first.totalPages - 1 }, (_, index) =>
    api.get('/reception/bookings', { params: { ...params, page: index + 1, size: pageSize } })));
  return [...(first.items || []), ...pages.flatMap((response) => response.data.items || [])];
}

// Tập hợp lời gọi API booking; quyết định nghiệp vụ và giá vẫn nằm ở backend.
export const bookingApi = {
  // Dữ liệu đầu vào và danh sách booking của chi nhánh hiện tại.
  options: async () => (await api.get('/reception/booking-options')).data,
  rooms: async () => (await api.get('/reception/rooms')).data,
  list: async (params) => (await api.get('/reception/bookings', { params })).data,
  listAll,
  detail: async (id) => (await api.get(`/reception/bookings/${id}`)).data,
  checkInRooms: async (id) => (await api.get(`/reception/bookings/${id}/check-in-rooms`)).data,
  comboGiftRequirements: async (id) => (await api.get(`/reception/bookings/${id}/combo-gift-requirements`)).data,
  comboGiftMenu: foodOrderApi.comboGiftMenu,
  // Thao tác trong thời gian khách đang ở phòng.
  stayOptions: async (id) => (await api.get(`/reception/bookings/${id}/stay-options`)).data,
  roomChangeQuote: async (id, params) => (await api.get(`/reception/bookings/${id}/room-change-quote`, { params })).data,
  extensionQuote: (id, body) => mutate('post', `/reception/bookings/${id}/extension-quote`, body),
  // Báo giá, hạng phòng và số phòng phù hợp cho lúc sửa booking.
  availability: async (params) => (await api.get('/reception/availability', { params })).data,
  editOptions: async (id, params) => (await api.get(`/reception/bookings/${id}/edit-options`, { params })).data,
  // Mọi lệnh ghi đều đi qua mutate để gắn token CSRF mới.
  // GCMB-FLOW: BOOKING-CREATE [FE 4] — createBooking -> create(body) -> POST -> BookingController.create.
  create: (body) => mutate('post', '/reception/bookings', body),
  openWalkIn: (body) => mutate('post', '/reception/bookings/walk-in', body, true),
  planDeposit: (id) => mutate('post', `/reception/bookings/${id}/deposit-payment`, {}),
  depositPayment: async (id) => (await api.get(`/reception/bookings/${id}/deposit-payment`)).data,
  update: (id, body) => mutate('patch', `/reception/bookings/${id}`, body),
  // GCMB-FLOW: BOOKING-CHECKIN [FE 4] — confirmCheckIn -> checkIn(id, body) -> BookingController.checkIn.
  checkIn: (id, body = {}) => mutate('post', `/reception/bookings/${id}/check-in`, body),
  changeRoom: (id, body) => mutate('post', `/reception/bookings/${id}/change-room`, body),
  extendStay: (id, body) => mutate('post', `/reception/bookings/${id}/extend`, body),
  startHourlyMeter: (id) => mutate('post', `/reception/bookings/${id}/hourly-meter/start`, {}),
  stopHourlyMeter: (id) => mutate('post', `/reception/bookings/${id}/hourly-meter/stop`, {}),
  cancel: (id, body) => mutate('post', `/reception/bookings/${id}/cancel`, body),
};
