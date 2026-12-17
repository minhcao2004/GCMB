export const periodNames = { DAY: 'Ngày', MONTH: 'Tháng', YEAR: 'Năm' };
// Ngày mặc định cho Tổng quan cơ sở và Nguồn khách phải cùng dựa trên giờ Việt Nam.
const dateFormatter = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh', year: 'numeric', month: '2-digit', day: '2-digit',
});

// Tách các phần theo tên rồi ghép thành YYYY-MM-DD để thứ tự ngày tháng không phụ thuộc trình duyệt.
export function vietnamToday() {
  const parts = Object.fromEntries(dateFormatter.formatToParts(new Date()).map(({ type, value }) => [type, value]));
  return `${parts.year}-${parts.month}-${parts.day}`;
}

// Chọn phần ngày, tháng hoặc năm tương ứng với định dạng date mà API nguồn khách nhận.
export function initialPeriodValue(type) {
  const today = vietnamToday();
  return type === 'DAY' ? today : type === 'YEAR' ? today.slice(0, 4) : today.slice(0, 7);
}

// Dùng cho màn hình cần cặp ngày đầu và cuối kỳ. Nguồn khách gửi thẳng type và value dưới dạng period và date.
export function periodRange(type, value) {
  // Kỳ tài chính tính cả hai đầu: ngày = chính ngày đó; năm = 01/01..31/12 (năm nay dừng ở hôm nay).
  // Tháng = ngày 01..cuối tháng, chặn ngày cuối ở hôm nay; cuối tháng tính bằng UTC để tránh lệch múi giờ máy.
  // Biểu đồ Nguồn khách gửi period/date riêng và để backend tự xác định cả kỳ, không gọi hàm này.
  const today = vietnamToday();
  if (type === 'DAY') return { from: value, to: value };
  if (type === 'YEAR') return { from: `${value}-01-01`, to: value === today.slice(0, 4) ? today : `${value}-12-31` };
  const end = new Date(`${value}-01T00:00:00Z`);
  end.setUTCMonth(end.getUTCMonth() + 1, 0);
  const lastDay = end.toISOString().slice(0, 10);
  return { from: `${value}-01`, to: lastDay > today ? today : lastDay };
}

// Bộ lọc dùng chung cho ngày, tháng, năm. Trang cha giữ giá trị và truyền lớp CSS phù hợp cho từng biểu đồ.
export default function DashboardPeriodControls({
  id, type, value, onTypeChange, onValueChange,
  className = 'executive-period-controls', fieldClassName = 'executive-compact-filter',
}) {
  const today = vietnamToday();
  // Đổi loại kỳ thì đặt lại giá trị về kỳ hiện tại để tránh gửi chuỗi năm vào ô tháng hoặc ngược lại.
  const setType = (nextType) => { onTypeChange(nextType); onValueChange(initialPeriodValue(nextType)); };
  return <div className={className}>
    <label className={fieldClassName}><span>Xem theo</span>
      <select aria-label={`Loại kỳ ${id}`} value={type} onChange={(event) => setType(event.target.value)}>
        {Object.entries(periodNames).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
      </select>
    </label>
    {/* Danh sách năm gồm năm nay và sáu năm trước. Ô ngày và tháng chỉ chuyển giá trị hợp lệ về trang cha. */}
    <label className={fieldClassName}><span>{periodNames[type]}</span>
      {type === 'YEAR' ? <select aria-label={`Năm ${id}`} value={value} onChange={(event) => onValueChange(event.target.value)}>
        {Array.from({ length: 7 }, (_, index) => Number(today.slice(0, 4)) - index).map((year) => <option key={year} value={String(year)}>{year}</option>)}
      </select> : <input aria-label={`${periodNames[type]} ${id}`} type={type === 'DAY' ? 'date' : 'month'}
        max={type === 'DAY' ? today : today.slice(0, 7)} value={value} onChange={(event) => {
          if (event.target.value && event.target.validity.valid) onValueChange(event.target.value);
        }} />}
    </label>
  </div>;
}
