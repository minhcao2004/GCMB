/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 10/10/2026
 * Description: Gọi API xác thực với mã CSRF và chuyển lỗi API thành thông báo cho form.
 */

import api from '../../../api/client';
import { clearStale } from '../../../shared/utils/staleCache';

// Không đưa bí mật vào URL, bộ nhớ trình duyệt hoặc log; token phiên ở cookie HttpOnly.
// Lấy token CSRF trước mỗi thao tác xác thực làm thay đổi dữ liệu.
async function post(path, body) {
  const { data: csrf } = await api.get('/auth/csrf');
  const { data } = await api.post(`/auth/${path}`, body, {
    headers: { [csrf.headerName]: csrf.token },
  });
  return data;
}
// Các lời gọi xác thực dùng cookie HttpOnly thay vì lưu token trong JavaScript.
export const authApi = {
  // Trả danh tính từ cookie phiên hiện tại.
  me: async () => (await api.get('/auth/me')).data,
  managedBranches: async () => (await api.get('/auth/branches')).data,
  switchBranch: (branchId) => { clearStale(); return post('branch', { branchId }); },
  // Các thao tác ghi đều lấy CSRF mới qua post.
  // [Đăng nhập] Gửi yêu cầu đăng nhập và đọc phản hồi để chọn trang đích.
  login: (body) => { clearStale(); return post('login', body); },
  // [Đặt lại mật khẩu] Gửi email để nhận thông tin xác minh.
  sendCode: (email) => post('forgot-password', { email }),
  // [Đặt lại mật khẩu] Gửi mã xác minh và mật khẩu mới trong yêu cầu kế tiếp.
  reset: (body) => post('reset-password', body),
  // [Đổi mật khẩu] Gửi yêu cầu đổi mật khẩu trong phiên đang đăng nhập.
  changePassword: (body) => post('change-password', body),
  logout: async () => {
    clearStale();
    try {
      return await post('logout', {});
    } catch (error) {
      // A revoked session is already signed out; let the caller return to login.
      if (error.response?.status !== 401) throw error;
    }
  },
};
// Đổi lỗi HTTP hoặc lỗi mạng thành thông báo trường biểu mẫu.
export function apiErrors(error) {
  if (!error.response)
    return { form: 'Không thể kết nối đến GCMB. Vui lòng kiểm tra kết nối mạng và thử lại.' };
  return (
    error.response.data?.errors || {
      form:
        error.response.data?.message ||
        'Chưa thể xác nhận kết quả thao tác. Vui lòng kiểm tra lại trạng thái của dữ liệu liên quan trước khi thực hiện lại.',
    }
  );
}
