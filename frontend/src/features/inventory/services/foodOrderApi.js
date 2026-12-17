import api from '../../../api/client';

async function mutate(method, path, body, headers = {}) {
  const { data: csrf } = await api.get('/auth/csrf');
  const { data } = await api.request({
    method,
    url: path,
    data: body,
    headers: { ...headers, [csrf.headerName]: csrf.token },
  });
  return data;
}

const mrPath = (mrCode, resource) => `/public/mr/${encodeURIComponent(mrCode)}/${resource}`;
const sessionHeader = (token) => ({ 'X-GCMB-QR-SESSION': token });

// API QR đi qua PublicRoomOrderController với phiên của khách. API nghiệp vụ lễ tân đi qua ReceptionOrderController.
// GCMB-FLOW: ORDER-QR / ORDER-STAFF [HTTP] — /public/mr dùng phiên QR; /reception/orders dùng phiên nhân viên.
// Khách gửi submitRoomOrder -> PENDING; lễ tân confirmRoomOrder -> ACCEPTED. addStaffOrder tạo ACCEPTED trực tiếp.
export const foodOrderApi = {
  openRoomSession: (mrCode) => mutate('post', mrPath(mrCode, 'session'), {}),
  roomMenu: async (mrCode, token) => (await api.get(mrPath(mrCode, 'menu'), { headers: sessionHeader(token) })).data,
  roomOrders: async (mrCode, token) => (await api.get(mrPath(mrCode, 'orders'), { headers: sessionHeader(token) })).data,
  // ORDER-QR [FE 3] — GuestRoomOrderPage.submit -> POST /public/mr/{mrCode}/orders -> PublicRoomOrderController.submit.
  submitRoomOrder: (mrCode, token, body) => mutate('post', mrPath(mrCode, 'orders'), body, sessionHeader(token)),
  staffOrders: async (status = 'ALL', date = '', roomId = '') => (await api.get('/reception/orders', { params: { status, ...(date && { date }), ...(roomId && { roomId }) } })).data,
  orderRooms: async () => (await api.get('/reception/orders/rooms')).data,
  activeBookings: async () => (await api.get('/reception/orders/active-bookings')).data,
  servingEmployees: async () => (await api.get('/reception/orders/serving-employees')).data,
  staffMenu: async () => (await api.get('/reception/orders/menu')).data,
  comboGiftMenu: async () => (await api.get('/reception/orders/combo-gift-menu')).data,
  // ORDER-STAFF [FE 2] — ReceptionOrdersPage.addOrder -> POST /reception/orders -> ReceptionOrderController.addItems.
  addStaffOrder: (body) => mutate('post', '/reception/orders', body),
  // ORDER-QR [xác nhận] — POST /reception/orders/{id}/confirm; body chứa lượng chấp nhận và nhân viên phục vụ.
  confirmRoomOrder: (orderId, body) => mutate('post', `/reception/orders/${orderId}/confirm`, body),
  rejectRoomOrder: (orderId) => mutate('post', `/reception/orders/${orderId}/reject`, {}),
  markServed: (orderId) => mutate('put', `/reception/orders/${orderId}/service-status`, { status: 'SERVED' }),
};
