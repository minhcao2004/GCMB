
/** Author: HuyDV. UC-91..101: CSRF và phạm vi cơ sở cho API lương/chốt quỹ. */
import api from '../../../api/client';
import apiClient from '../../../api/client';
function saveDownload(blob, name) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = name;
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

const legacyFinanceApi = {
  async get(path, params, branch) {
    return (await api.get(path, { params, headers: branch ? { 'X-GCMB-Branch-Id': branch } : {} }))
      .data;
  },
  async post(path, body, branch) {
    const { data: csrf } = await api.get('/auth/csrf');
    return (
      await api.post(path, body, {
        headers: {
          [csrf.headerName]: csrf.token,
          // [Chốt quỹ cuối ngày] Để trình duyệt tự tạo tiêu đề multipart phù hợp với phần JSON và tệp minh chứng gửi kèm.
          ...(body instanceof FormData ? { 'Content-Type': null } : {}),
          ...(branch ? { 'X-GCMB-Branch-Id': branch } : {}),
        },
      })
    ).data;
  },
  // [Xuất bảng lương tháng] Đọc phản hồi tải tệp dưới dạng blob và lưu Excel với tên do màn hình truyền.
  async download(path, name, branch) {
    const response = await api.get(path, {
      responseType: 'blob',
      headers: branch ? { 'X-GCMB-Branch-Id': branch } : {},
    });
    saveDownload(response.data, name);
  },
  // [Xuất bảng lương tháng] Gửi danh sách người nhận bằng POST có CSRF rồi tải phản hồi XLSX về máy.
  async downloadPost(path, body, name) {
    const { data: csrf } = await api.get('/auth/csrf');
    const { data } = await api.post(path, body, {
      headers: { [csrf.headerName]: csrf.token },
      responseType: 'blob',
    });
    saveDownload(data, name);
  },
};
export const vnd = (value) => `${Number(value || 0).toLocaleString('vi-VN')}đ`;
export const today = () =>
  new Intl.DateTimeFormat('en-CA', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(new Date());
export const emptyMessage = 'Không tìm thấy kết quả phù hợp. Hãy thử thay đổi từ khóa hoặc bộ lọc.'; // MSG01.

const route = {
  HEAD_OFFICE_MANAGER: '/head-office/finance',
  ACCOUNTANT: '/accounting/finance',
  BRANCH_MANAGER: '/branch-management/finance',
};
const form = (values) => {
  const data = new FormData();
  Object.entries(values).forEach(([key, value]) => { if (value !== null && value !== undefined && value !== '') data.append(key, value); });
  return data;
};
async function mutate(method, url, body, multipart=false) {
  const { data: csrf } = await apiClient.get('/auth/csrf');
  const headers = { [csrf.headerName]: csrf.token };
  if (multipart) headers['Content-Type'] = undefined;
  return apiClient.request({ method, url, data: body, headers }).then(({ data }) => data);
}
export const financeApi = {
  ...legacyFinanceApi,
  // [Xem quỹ kế toán] GET màn tài chính theo vai trò hiện tại để làm mới số dư và danh sách.
  load: (role) => apiClient.get(route[role]).then(({ data }) => data),
  sendFund: (values) => mutate('post','/head-office/finance/fund-transfers',values),
  uploadFundProof: (id, proof) => mutate('post',`/head-office/finance/fund-transfers/${id}/proof`,form({proof}),true),
  financialOverview: (params) => apiClient.get('/accounting/reports/financial-overview', {
    params, paramsSerializer: { indexes: null },
  }).then(({ data }) => data),
  exportFinancialOverview: (params) => apiClient.get('/accounting/reports/financial-overview/export', {
    params, paramsSerializer: { indexes: null }, responseType: 'blob',
  }).then(({ data }) => data),
  // [Xác nhận tiền vào quỹ] POST xác nhận đã nhận khoản chuyển theo ID.
  confirmFund: (id) => mutate('post',`/accounting/finance/fund-transfers/${id}/confirm`),
  createCategory: (value) => mutate('post','/accounting/finance/categories',value),
  updateCategory: (id, value) => mutate('put',`/accounting/finance/categories/${id}`,value),
  setCategoryActive: (id, active) => mutate('put',`/accounting/finance/categories/${id}/status`,{active}),
  deleteCategory: (id) => mutate('delete',`/accounting/finance/categories/${id}`),
  createDirectExpense: (command, proof, invoice) => mutate('post','/accounting/finance/requests/direct',form({
    command: new Blob([JSON.stringify(command)], { type: 'application/json' }), proof, invoice,
  }),true),
  listRecurringExpenses: (params) => apiClient.get('/accounting/finance/recurring-expenses', { params }).then(({ data }) => data),
  createRecurringExpense: (command) => mutate('post','/accounting/finance/recurring-expenses',command),
  updateRecurringExpense: (id, command) => mutate('put',`/accounting/finance/recurring-expenses/${id}`,command),
  terminateRecurringExpense: (id) => mutate('post',`/accounting/finance/recurring-expenses/${id}/terminate`),
  skipRecurringPeriod: (id, reason) => mutate('post',`/accounting/finance/recurring-expenses/periods/${id}/skip`,{reason}),
  payRecurringPeriod: (id, command, proof, invoice) => mutate('post',`/accounting/finance/recurring-expenses/periods/${id}/pay`,form({
    command: new Blob([JSON.stringify(command)], { type: 'application/json' }), proof, invoice,
  }),true),
  recurringReminderCount: () => apiClient.get('/accounting/finance/recurring-expenses/reminder-count').then(({ data }) => data.count),
  // GCMB-FLOW: REIMBURSEMENT [FE 2] — POST /branch-management/finance/requests -> FinanceController.createRequest.
  createRequest: (values) => mutate('post','/branch-management/finance/requests',values),
  fillRequestRecipient: (id, values) => mutate('put',`/branch-management/finance/requests/${id}/recipient`,values),
  // REIMBURSEMENT [chứng từ] — request đã có ID mới tải tệp; lỗi upload không có nghĩa đề nghị chưa được tạo.
  uploadRequestAttachment: (id, kind, file) => mutate('post',`/branch-management/finance/requests/${id}/attachments?kind=${kind}`,form({file}),true),
  review: (role, id, approve, note='') => mutate('post',`${route[role]}/requests/${id}/review`,{ approve, note }),
  // REIMBURSEMENT [duyệt và chi] — multipart gồm minh chứng thanh toán -> FinanceService.approveAndPay.
  approveAndPay: (id, note, reference, proof, paymentMethod, bankAccount, bankName, allocationMonths, allocationStart) => mutate('post',`/accounting/finance/requests/${id}/approve-and-pay`,form({
    note, reference, proof, paymentMethod, bankAccount, bankName, allocationMonths, allocationStart,
  }),true),
  // REIMBURSEMENT [chi] — multipart -> /accounting/finance/requests/{id}/pay -> FinanceService.pay.
  pay: (id, reference, proof, paymentMethod, bankAccount, bankName, allocationMonths, allocationStart) => mutate('post',`/accounting/finance/requests/${id}/pay`,form({
    reference, proof, paymentMethod, bankAccount, bankName, allocationMonths, allocationStart,
  }),true),
};

