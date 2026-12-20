const decimals = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });

export const formatDecimal = (value) => decimals.format(value);
// Giá trị đã ở đơn vị phần trăm, ví dụ 0.97 hiển thị là 0,97%.
export const formatPercent = (value) => value == null ? '—' : `${formatDecimal(value)}%`;

// Chèn khoảng trắng vào số điện thoại để dễ đọc trên giao diện.
export const formatPhone = (phone) => phone.replace(/(\d{4})(\d{3})(\d{3})/, '$1 $2 $3');
export function phoneFormatError(value) {
  const phone = value?.trim();
  if (!phone) return '';
  if (phone.length > 30) return 'Số điện thoại chỉ được chứa tối đa 30 ký tự.';
  return /^\+?[0-9]+$/.test(phone) ? '' : 'Số điện thoại chỉ được chứa chữ số và có thể có một dấu + ở đầu.';
}
// Đổi loại chi nhánh thành nhãn hiển thị trên trang giới thiệu.
export const branchTypeName = (type) => type === 'both' ? 'CINEMA & MUSIC' : type === 'music' ? 'MUSIC / GENZ BOX' : 'CINEMA';

