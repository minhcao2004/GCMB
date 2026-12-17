/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: HuyDV
 * Created: 14/10/2026
 * Description: API checkout và thanh toán; lấy CSRF trước thao tác ghi.
 */
import api from '../../../api/client';

async function post(path, data) {
  const { data: csrf } = await api.get('/auth/csrf');
  return (
    await api.post(`/reception${path}`, data, {
      headers: { [csrf.headerName]: csrf.token },
    })
  ).data;
}

// GCMB-FLOW: BOOKING-CHECKOUT [HTTP] — mỗi phương thức dưới đây nối tới CheckoutController cùng tên.
// GET lấy báo giá/chi tiết; POST có CSRF thực hiện các bước lập bill, kế hoạch thu và hoàn tất.
export const checkoutApi = {
  list: async () => (await api.get('/reception/bills')).data,
  // CheckoutController dùng GET để xem báo giá và POST cùng đường dẫn để lập bill sau khi lễ tân xác nhận.
  // [Trả phòng] GET theo ID booking để lấy báo giá hoặc tìm bill đã lập.
  preview: async (id) => (await api.get(`/reception/bookings/${id}/checkout`)).data,
  vatQuote: (id, data) => post(`/bookings/${id}/checkout/vat-quote`, data),
  // [Trả phòng] POST theo ID booking khi lễ tân xác nhận lập bill.
  issue: (id, data) => post(`/bookings/${id}/checkout`, data),
  // [Trả phòng] GET theo ID bill để lấy chi tiết thanh toán.
  bill: async (id) => (await api.get(`/reception/bills/${id}`)).data,
  // [Trả phòng] POST phương thức thanh toán và số tiền theo ID bill.
  plan: (id, data) => post(`/bills/${id}/payment-plan`, data),
  // [Trả phòng] POST xác nhận thu đủ và hoàn tất trả phòng.
  complete: (id) => post(`/bills/${id}/complete`, {}),
  renew: (id) => post(`/bills/${id}/renew-qr`, {}),
  changeMethod: (id) => post(`/bills/${id}/change-payment-method`, {}),
};
