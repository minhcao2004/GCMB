/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: UC-127/BR-125, API theo dõi yêu cầu hóa đơn ngoài GCMB.
 */
import api from '../../../api/client';
const base = (accounting) => `/${accounting ? 'accounting' : 'reception'}/tax-invoices`;
const documentTypes = { pdf: 'application/pdf', xml: 'application/xml' };
async function write(path, body, method = 'post', options = {}) {
  const { data: csrf } = await api.get('/auth/csrf', { signal: options.signal });
  return (await api[method](path, body, { ...options, headers: { [csrf.headerName]: csrf.token } })).data;
}
export const taxInvoiceApi = {
  list: async (accounting) => (await api.get(base(accounting))).data,
  detail: async (id, accounting) => (await api.get(`${base(accounting)}/${id}`)).data,
  lookupTaxCode: (id, taxCode, signal) => write(`${base(false)}/${id}/tax-code-lookup`, { taxCode }, 'post', { timeout: 30000, signal }),
  create: (id, body) => write(`${base(false)}/${id}`, body),
  updateBuyer: (id, body) => write(`${base(true)}/${id}/buyer`, body, 'put'),
  update: (id, body) => write(`${base(true)}/${id}`, body, 'put'),
  unread: async () => (await api.get(`${base(true)}/unread`)).data,
  read: (id) => write(`${base(true)}/${id}/read`, {}),
  meInvoiceConfig: async () => (await api.get(`${base(true)}/meinvoice/config`, { timeout: 50000 })).data,
  meInvoiceTemplates: async (id) => (await api.get(`${base(true)}/${id}/meinvoice/templates`, { timeout: 50000 })).data,
  meInvoicePreview: (id, body, signal) => write(`${base(true)}/${id}/meinvoice/preview`, body, 'post', { signal }),
  meInvoiceIssue: (id, body) => write(`${base(true)}/${id}/meinvoice/issue`, body, 'post', { timeout: 65000 }),
  meInvoiceSync: (id, signal) => write(`${base(true)}/${id}/meinvoice/sync`, {}, 'post', { timeout: 65000, signal }),
  sePayResend: (id, body) => write(`${base(true)}/${id}/sepay/resend`, body, 'post', { timeout: 190000 }),
  sePayDocument: async (id, accounting, type, signal) => {
    const mime = documentTypes[type];
    let data;
    try {
      ({ data } = await api.get(`${base(accounting)}/${id}/sepay/${type}`, {
        responseType: 'blob', timeout: 90000, signal,
        headers: { Accept: `${mime}, application/json` },
      }));
    } catch (error) {
      const body = error.response?.data;
      if (body instanceof Blob && body.type.split(';')[0] === 'application/json') {
        try { error.response.data = JSON.parse(await body.text()); } catch { /* Keep the original response if parsing fails. */ }
      }
      throw error;
    }
    if (!data.size || data.type.split(';')[0] !== mime) throw new Error('Unexpected SePay document response');
    return data;
  },
};
export const invoiceStatuses = {
  REQUESTED: 'Đã gửi kế toán',
  PREPARING: 'Đang chuẩn bị',
  ISSUED: 'Đã phát hành bên ngoài',
  DELIVERED: 'Đã giao khách',
  DELIVERY_FAILED: 'Giao chưa thành công',
};
export const accountantInvoiceStatuses = { ...invoiceStatuses, REQUESTED: 'Chờ tiếp nhận' };
export const deliveryResults = {
  DELIVERED: 'Đã giao thành công',
  EMAIL: 'Đã gửi qua email',
  DIRECT: 'Đã giao trực tiếp cho khách',
  MESSAGE: 'Đã gửi qua Zalo / kênh liên hệ của khách',
  INVALID_CONTACT: 'Thông tin liên hệ không đúng',
  UNREACHABLE: 'Chưa liên hệ được với khách',
  SEND_FAILED: 'Gửi hóa đơn không thành công',
};
export const deliveryStatus = (value) =>
  ['DELIVERED', 'EMAIL', 'DIRECT', 'MESSAGE'].includes(value)
    ? 'DELIVERED'
    : ['INVALID_CONTACT', 'UNREACHABLE', 'SEND_FAILED'].includes(value)
      ? 'DELIVERY_FAILED'
      : null;
// Bản ghi nhập tự do trước đây vẫn đọc được; lựa chọn mới được kiểm tra ở backend.
export const deliveryLabel = (value) =>
  deliveryResults[value] || value || 'Chưa ghi nhận kết quả giao';
