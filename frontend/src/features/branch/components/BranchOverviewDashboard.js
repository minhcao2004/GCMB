// Trang Tổng quan cơ sở dùng chung cách định dạng ngày, phân trang và so sánh KPI với các màn báo cáo.
// Recharts vẽ xu hướng doanh thu. Vòng trạng thái phòng và lưới giờ cao điểm dùng branch-dashboard.css.
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import { PaginatedTable, PaginatedList } from '../../../shared/components/Pagination';
import { useEffect, useState } from 'react';
import {
  Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts';
import api from '../../../api/client';
import CustomerSourcesChart from '../../dashboard/components/CustomerSourcesChart';
import KpiComparison, { percentChange } from '../../dashboard/components/KpiComparison';
import { vietnamToday } from '../../dashboard/components/DashboardPeriodControls';
import { readStale, staleKey, writeStale } from '../../../shared/utils/staleCache';
import './branch-dashboard.css';

// Hàm định dạng tiền giữ số 0 ₫ và dùng dấu gạch khi nhận null hoặc undefined.
const money = (value) => value == null ? '—' : `${new Intl.NumberFormat('vi-VN').format(value)} ₫`;
// Trục tung có ít chỗ nên rút gọn theo độ lớn của số tiền. Chỉ làm tròn nhãn, giữ nguyên số để cộng.
const compactMoney = (value) => {
  const amount = Number(value) || 0;
  if (Math.abs(amount) >= 1_000_000) return `${new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 }).format(amount / 1_000_000)} tr`;
  if (Math.abs(amount) >= 1_000) return `${new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 }).format(amount / 1_000)} k`;
  return new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 }).format(amount);
};
// Thứ tự này khớp với ISODOW trong truy vấn giờ cao điểm (1 là thứ Hai, 7 là Chủ nhật).
// Tháng trên giao diện bắt đầu từ 1, còn chỉ số mảng bắt đầu từ 0.
const days = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];
const months = ['Tháng 1', 'Tháng 2', 'Tháng 3', 'Tháng 4', 'Tháng 5', 'Tháng 6', 'Tháng 7', 'Tháng 8', 'Tháng 9', 'Tháng 10', 'Tháng 11', 'Tháng 12'];
// Mã ca lấy từ mẫu ca của cơ sở. Nếu gặp mã mới, phần hiển thị bên dưới sẽ giữ nguyên mã.
const shiftNames = { NIGHT: 'Ca đêm', MORNING: 'Ca sáng', AFTERNOON: 'Ca chiều', EVENING: 'Ca tối' };
// localDate chỉ lấy phần YYYY-MM-DD ở đầu chuỗi để làm khóa tra cứu, không chuyển múi giờ.
// Riêng giờ bắt đầu và kết thúc ca là thời điểm cụ thể nên cần đổi sang giờ Việt Nam.
const localDate = (value) => String(value || '').slice(0, 10);
const localTime = (value) => { const date = new Date(value); return Number.isNaN(date.getTime()) ? '—' : new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).format(date); };
// month nhận số từ 1 đến 12. Trong Date, ngày 0 của tháng kế tiếp chính là ngày cuối tháng đang xét,
// bao gồm cả 29/02 nếu là năm nhuận.
const monthStart = (year, month) => `${year}-${String(month).padStart(2, '0')}-01`;
const monthEnd = (year, month) => `${year}-${String(month).padStart(2, '0')}-${String(new Date(Number(year), Number(month), 0).getDate()).padStart(2, '0')}`;
// Cộng và trừ ngày theo UTC để múi giờ của máy không làm lệch ngày khi chuyển lại sang chuỗi ISO.
const addDays = (value, count) => { const date = new Date(`${value}T12:00:00Z`); date.setUTCDate(date.getUTCDate() + count); return date.toISOString().slice(0, 10); };
const dateLabel = (value) => formatDateLabel(value, '');
// Độ chênh hai mốc lúc 0 giờ UTC chưa tính ngày đầu. Chênh 365 tương ứng 366 ngày trên báo cáo.
const daysBetween = (from, to) => Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / 86400000);
// Giữ nguyên ngày bắt đầu vừa nhập. Nếu khoảng bị đảo hoặc quá dài, dịch ngày kết thúc về giới hạn hợp lệ.
const adjustRangeStart = (value, setStart, currentEnd, setEnd) => {
  setStart(value);
  if (currentEnd < value) setEnd(value);
  else if (daysBetween(value, currentEnd) > 365) setEnd(addDays(value, 365));
};
// Khi sửa ngày kết thúc, làm ngược lại để người dùng không phải nhập lại mốc vừa chọn.
const adjustRangeEnd = (value, currentStart, setStart, setEnd) => {
  setEnd(value);
  if (value < currentStart) setStart(value);
  else if (daysBetween(currentStart, value) > 365) setStart(addDays(value, -365));
};

/**
 * Quy đổi bộ lọc thành hai ngày tính cả hai đầu. Bộ lọc DAY được xử lý riêng khi tạo reportRange.
 * Kỳ đang diễn ra chỉ hiển thị đến hôm nay. RANGE giữ hai mốc người dùng đã chọn.
 */
function selectedRange(period, month, year, from, to, today) {
  if (period === 'YEAR') return { from: `${year}-01-01`, to: year === today.slice(0, 4) ? today : `${year}-12-31` };
  if (period === 'RANGE') return { from, to };
  // Chuỗi ISO có đủ hai chữ số cho tháng và ngày nên có thể so sánh trực tiếp theo thứ tự thời gian.
  // Với tháng chưa bắt đầu, giữ trọn tháng để ngày cuối không đứng trước ngày đầu.
  const selectedMonth = Number(month);
  const start = monthStart(year, selectedMonth);
  const end = monthEnd(year, selectedMonth);
  return { from: start, to: start <= today ? (end < today ? end : today) : end };
}

// Tạo nhãn đọc được cho tiêu đề và biểu đồ. Các tham số API vẫn dùng chuỗi ISO.
function rangeLabel(period, selectedMonth, selectedYear, from, to) {
  if (period === 'DAY') return `Ngày ${dateLabel(from)}`;
  if (period === 'YEAR') return `Năm ${selectedYear}`;
  if (period === 'RANGE') return `${dateLabel(from)} – ${dateLabel(to)}`;
  return `Tháng ${Number(selectedMonth)}/${selectedYear}`;
}

// Khung chung cho các khối báo cáo. trailing đặt bộ đếm bên cạnh tiêu đề, children chứa nội dung riêng.
function Panel({ title, note, children, className = '', trailing }) {
  return <section className={`bm-panel ${className}`}><header className="bm-panel-head"><div><h2>{title}</h2>{note && <p>{note}</p>}</div>{trailing}</header>{children}</section>;
}

// Đổi mã sự cố sang nhãn tiếng Việt. Giữ mã lạ để người xem vẫn nhận ra trạng thái backend gửi về.
const incidentStatus = (status) => ({
  REPORTED: 'Mới báo', WAITING_APPROVAL: 'Chờ duyệt', IN_PROGRESS: 'Đang xử lý',
  ASSESSED: 'Đã đánh giá', VERIFIED: 'Đã xác minh', CLOSED: 'Đã đóng', REJECTED: 'Từ chối',
}[status] || status || 'Chưa cập nhật');
// Chọn lớp màu cho biểu tượng và nhãn sự cố theo trạng thái xử lý. Màu mặc định là trung tính.
const incidentTone = (status) => ({
  REPORTED: 'warning', WAITING_APPROVAL: 'warning', IN_PROGRESS: 'info',
  ASSESSED: 'info', REJECTED: 'danger',
}[status] || 'neutral');
// Truy vấn ca làm đã trả nhãn tiếng Việt. Ca đang làm và đã chấm công cùng màu, ca vắng được đánh dấu riêng.
const attendanceTone = (status) => status === 'ĐANG LÀM' || status === 'ĐÃ CHẤM CÔNG'
  ? 'success' : status === 'VẮNG' ? 'danger' : 'warning';

// Recharts gửi điểm đang được trỏ tới trong payload. fullLabel cho biết đủ ngày hoặc tháng và năm,
// kể cả khi trục ngang chỉ đủ chỗ ghi ngày trong tháng.
function RevenueTooltip({ active, payload }) {
  if (!active || !payload?.length) return null;
  const point = payload[0].payload;
  return <div className="bm-chart-tooltip"><span>{point.fullLabel}</span><strong>{money(point.value)}</strong></div>;
}

// Chuỗi đã điền số 0 vẫn có thể có nhiều điểm khi API trả mảng rỗng.
// hasRevenue kiểm tra có dòng thực từ API để quyết định hiển thị biểu đồ hay thông báo trống.
function RevenueChart({ series, chartKey, hasRevenue }) {
  if (!series.length || !hasRevenue) return <p className="bm-chart-empty">Chưa có doanh thu trong kỳ.</p>;
  return <div className="bm-revenue-chart" role="img" aria-label="Biểu đồ doanh thu theo kỳ">
    {/* Khung lấy kích thước của phần tử cha. Khi chartKey thay đổi, React tạo lại biểu đồ cho khoảng mới. */}
    <ResponsiveContainer width="100%" height="100%">
      <AreaChart key={chartKey} data={series} margin={{ top: 12, right: 14, left: 4, bottom: 3 }}>
        {/* Khai báo dải màu cho vùng dưới đường doanh thu. Area tham chiếu đến dải màu qua bmRevenueFill. */}
        <defs><linearGradient id="bmRevenueFill" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#168b83" stopOpacity={0.23} /><stop offset="95%" stopColor="#168b83" stopOpacity={0.015} /></linearGradient></defs>
        <CartesianGrid vertical={false} stroke="#e8eef2" strokeDasharray="3 5" />
        {/* Trục X đọc nhãn ngắn của điểm, trục Y rút gọn tiền. Tooltip hiển thị số tiền đầy đủ. */}
        <XAxis dataKey="label" tickLine={false} axisLine={false} minTickGap={20} tick={{ fill: '#758596', fontSize: 10 }} />
        <YAxis tickFormatter={compactMoney} tickLine={false} axisLine={false} width={48} tick={{ fill: '#758596', fontSize: 10 }} />
        <Tooltip content={<RevenueTooltip />} cursor={{ stroke: '#9bb9b5', strokeDasharray: '4 4' }} />
        <Area type="monotone" dataKey="value" name="Doanh thu" stroke="#147b75" strokeWidth={2.6} fill="url(#bmRevenueFill)" activeDot={{ r: 5, strokeWidth: 2, fill: '#fff' }} dot={false} isAnimationActive={false} />
      </AreaChart>
    </ResponsiveContainer>
  </div>;
}

// Cả hai bộ lọc nhận giá trị và hàm cập nhật từ cha. idPrefix phân biệt các cặp label và ô nhập
// khi hai bộ lọc xuất hiện đồng thời, ví dụ bm-scope-year và bm-chart-year.
function PeriodControls({ idPrefix, period, onPeriodChange, day, onDayChange, month, onMonthChange, year, onYearChange, from, to, onFromChange, onToChange, years, today }) {
  return <div className="bm-period-controls">
    <label htmlFor={`${idPrefix}-period`}>Xem theo<select id={`${idPrefix}-period`} value={period} onChange={(event) => onPeriodChange(event.target.value)}>
      {/* Chỉ bộ lọc tổng quan truyền onDayChange nên biểu đồ doanh thu không có lựa chọn Ngày. */}
      {onDayChange && <option value="DAY">Ngày</option>}
      <option value="MONTH">Tháng</option><option value="YEAR">Năm</option><option value="RANGE">Khoảng ngày</option>
    </select></label>
    {/* Chỉ nhận ngày có giá trị và thỏa giới hạn max của ô nhập. */}
    {period === 'DAY' && <label htmlFor={`${idPrefix}-day`}>Ngày<input id={`${idPrefix}-day`} type="date" required value={day} max={today}
      onChange={(event) => { if (event.target.value && event.target.validity.valid) onDayChange(event.target.value); }} /></label>}
    {/* Chế độ tháng cần cả tháng và năm. Đệm 0 để ghép đúng định dạng YYYY-MM gửi lên máy chủ. */}
    {period === 'MONTH' && <>
      <label htmlFor={`${idPrefix}-month`}>Tháng<select id={`${idPrefix}-month`} value={month} onChange={(event) => onMonthChange(event.target.value)}>{months.map((name, index) => <option key={name} value={String(index + 1).padStart(2, '0')}>{name}</option>)}</select></label>
      <label htmlFor={`${idPrefix}-year`}>Năm<select id={`${idPrefix}-year`} value={year} onChange={(event) => onYearChange(event.target.value)}>{years.map((option) => <option key={option} value={option}>{option}</option>)}</select></label>
    </>}
    {period === 'YEAR' && <label htmlFor={`${idPrefix}-year`}>Năm<select id={`${idPrefix}-year`} value={year} onChange={(event) => onYearChange(event.target.value)}>{years.map((option) => <option key={option} value={option}>{option}</option>)}</select></label>}
    {/* Giới hạn của ô nhập hỗ trợ chọn ngày. Các hàm onFromChange và onToChange đồng bộ mốc còn lại. */}
    {period === 'RANGE' && <>
      <label htmlFor={`${idPrefix}-from`}>Từ ngày<input id={`${idPrefix}-from`} type="date" value={from} max={today} onChange={(event) => { if (event.target.value) onFromChange(event.target.value); }} /></label>
      <label htmlFor={`${idPrefix}-to`}>Đến ngày<input id={`${idPrefix}-to`} type="date" value={to} min={from} max={today} onChange={(event) => { if (event.target.value) onToChange(event.target.value); }} /></label>
    </>}
  </div>;
}

// Mỗi dòng là một mảng ô theo thứ tự headings. labels cung cấp nhãn cho từng ô qua data-label.
// Bảng chia 10 dòng mỗi trang. Khi không có lượt sử dụng, thông báo trải hết các cột.
function DataTable({ headings, rows, labels }) {
  return <div className="bm-table-wrap"><PaginatedTable pageSize={10} className="bm-table"><thead><tr>{headings.map((heading) => <th scope="col" key={heading}>{heading}</th>)}</tr></thead><tbody>{rows.length ? rows.map((row, rowIndex) => <tr key={rowIndex}>{row.map((cell, index) => <td key={index} data-label={labels[index]}>{cell}</td>)}</tr>) : <tr><td colSpan={headings.length}>Chưa có dữ liệu cho kỳ báo cáo này.</td></tr>}</tbody></PaginatedTable></div>;
}

/**
 * Tổng quan của một cơ sở. DashboardController.branch trả số liệu theo kỳ và hiện trạng vận hành.
 * CustomerSourcesChart tự tải lượt đặt cho cùng cơ sở bằng một API và một bộ lọc riêng.
 */
export default function BranchOverviewDashboard({ user }) {
  // Lấy ngày theo giờ Việt Nam để chọn đúng tháng mặc định ngay cả khi trình duyệt dùng múi giờ khác.
  const today = vietnamToday();
  const initialMonth = today.slice(0, 7);
  // Nhóm scope điều khiển ba KPI tài chính, hiệu suất hạng phòng và khung giờ cao điểm.
  // Lưu riêng giá trị cho từng chế độ để chuyển qua lại mà vẫn giữ ngày hoặc khoảng đã nhập.
  const [scopePeriod, setScopePeriod] = useState('MONTH');
  const [scopeDay, setScopeDay] = useState(today);
  const [scopeMonth, setScopeMonth] = useState(initialMonth.slice(5, 7));
  const [scopeYear, setScopeYear] = useState(initialMonth.slice(0, 4));
  const [scopeFrom, setScopeFrom] = useState(`${initialMonth}-01`);
  const [scopeTo, setScopeTo] = useState(today);
  // Nhóm chart chỉ điều khiển Xu hướng doanh thu. Đổi kỳ tổng quan vẫn giữ nguyên lựa chọn của biểu đồ.
  const [chartPeriod, setChartPeriod] = useState('MONTH');
  const [chartMonth, setChartMonth] = useState(initialMonth.slice(5, 7));
  const [chartYear, setChartYear] = useState(initialMonth.slice(0, 4));
  const [chartFrom, setChartFrom] = useState(`${initialMonth}-01`);
  const [chartTo, setChartTo] = useState(today);
  // data giữ phản hồi gần nhất. Tách trạng thái tải và lỗi để vẫn có thể hiện nội dung khi cập nhật.
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  // Danh sách năm giảm dần từ năm hiện tại về 2020 và luôn có ít nhất một lựa chọn.
  const currentYear = today.slice(0, 4);
  const availableYears = Array.from({ length: Math.max(1, Number(currentYear) - 2019) }, (_, index) => String(Number(currentYear) - index));
  // Khi xem theo ngày, gửi cùng một mốc cho hai đầu của kỳ. Các kiểu khác dùng chung hàm tính khoảng.
  const reportRange = scopePeriod === 'DAY' ? { from: scopeDay, to: scopeDay }
    : selectedRange(scopePeriod, scopeMonth, scopeYear, scopeFrom, scopeTo, today);
  const chartRange = selectedRange(chartPeriod, chartMonth, chartYear, chartFrom, chartTo, today);
  const reportRangeLabel = rangeLabel(scopePeriod, scopeMonth, scopeYear, reportRange.from, reportRange.to);
  const chartRangeLabel = rangeLabel(chartPeriod, chartMonth, chartYear, chartRange.from, chartRange.to);
  // Biểu đồ theo tháng hoặc năm dùng revenueDate. Với RANGE, gửi cặp revenueFrom và revenueTo thay thế.
  const revenueDate = chartPeriod === 'MONTH' ? `${chartYear}-${chartMonth}` : chartPeriod === 'YEAR' ? chartYear : undefined;
  // Khi cơ sở hoặc một trong hai kỳ đổi, tải lại dữ liệu chung. Mỗi lần chạy có cờ active riêng
  // để phản hồi chậm của lần trước không ghi đè giao diện sau khi người dùng đổi bộ lọc.
  useEffect(() => {
    let active = true;
    setError('');
    // Backend dùng month để lấy báo cáo tháng trong result. Nếu kỳ trải qua nhiều tháng, gửi tháng bắt đầu.
    const month = reportRange.from.slice(0, 7);
    const params = {
      month,
      // API nhận hai kỳ riêng cho chỉ số tổng quan và biểu đồ doanh thu.
      scopePeriod,
      scopeFrom: reportRange.from,
      scopeTo: reportRange.to,
      revenuePeriod: chartPeriod,
      revenueDate,
      ...(chartPeriod === 'RANGE' ? { revenueFrom: chartRange.from, revenueTo: chartRange.to } : {}),
    };
    // Hiện ngay số liệu lần trước (nếu có) trong lúc tải bản mới ở nền.
    // Khóa gồm mã cơ sở và toàn bộ tham số. Bản lưu chỉ tồn tại trong bộ nhớ của tab và vẫn được tải mới.
    const cacheKey = staleKey('branch-v2', user.branchId, params);
    const cached = readStale(cacheKey);
    if (cached) { setData(cached); setLoading(false); } else setLoading(true);
    // Nguồn dữ liệu dashboard cơ sở: DashboardController.branch() trả KPI, doanh thu và số liệu vận hành của cơ sở đang chọn.
    // SessionFilter kiểm tra X-GCMB-Branch-Id theo phân công của quản lý trước khi chuyển Identity tới controller.
    api.get('/branch-management/dashboard', { params, headers: { 'X-GCMB-Branch-Id': user.branchId } })
      // Ghi kết quả vào đúng khóa của lần gọi, nhưng chỉ cập nhật state nếu bộ lọc đó vẫn còn hiệu lực.
      .then(({ data: result }) => { writeStale(cacheKey, result); if (active) setData(result); })
      // Ưu tiên nội dung lỗi từ máy chủ. finally kết thúc trạng thái tải cho cả trường hợp thành công và thất bại.
      .catch((cause) => { if (active) setError(cause.response?.data?.detail || cause.response?.data?.message || 'Không tải được dữ liệu cơ sở.'); })
      .finally(() => { if (active) setLoading(false); });
    // React chạy hàm dọn dẹp trước lần gọi kế tiếp hoặc khi rời trang. Yêu cầu HTTP cũ vẫn có thể hoàn tất.
    return () => { active = false; };
  }, [user.branchId, scopePeriod, reportRange.from, reportRange.to, chartPeriod, chartRange.from, chartRange.to, revenueDate]);
  // result là dòng báo cáo tháng của cơ sở. operations chứa số phòng, số mặt hàng tồn thấp và nhân sự hôm nay.
  const result = data?.result || {};
  const ops = data?.operations || {};
  // Đưa số lượng về kiểu số trước khi cộng trừ, tránh nối chuỗi khi API trả giá trị dạng văn bản.
  const occupied = Number(ops.occupiedRooms) || 0;
  const maintenance = Number(ops.maintenanceRooms) || 0;
  const totalRooms = Number(ops.roomCount) || 0;
  const booked = Number(ops.bookedRooms) || 0;
  // Biểu đồ Xu hướng doanh thu lấy dailyRevenue từ bộ lọc riêng của biểu đồ.
  const revenueRows = data?.dailyRevenue || [];
  // Mỗi ngày có tối đa một dòng tổng. Dùng Map để tra từng mốc khi dựng trục thời gian liên tục.
  const revenueByDate = new Map(revenueRows.map((row) => [localDate(row.date), Number(row.revenue) || 0]));
  // Gom theo tháng khi xem cả năm hoặc khi hai mốc của RANGE cách nhau hơn 62 ngày.
  const showMonthlyBuckets = chartPeriod === 'YEAR' || (chartPeriod === 'RANGE' && daysBetween(chartRange.from, chartRange.to) > 62);
  const chartSeries = (() => {
    if (showMonthlyBuckets) {
      // Cộng các ngày theo khóa YYYY-MM để không gộp cùng tháng của hai năm khác nhau.
      const totals = new Map();
      revenueByDate.forEach((value, date) => {
        const month = date.slice(0, 7);
        totals.set(month, (totals.get(month) || 0) + value);
      });
      // Duyệt đủ các tháng từ đầu đến cuối kỳ, kể cả tháng không phát sinh. Nhãn ngắn dùng trên trục X,
      // nhãn đủ tháng và năm dùng trong tooltip. Sau tháng 12, tiếp tục từ tháng 1 năm sau.
      const monthsInRange = [];
      let year = Number(chartRange.from.slice(0, 4));
      let month = Number(chartRange.from.slice(5, 7));
      const lastKey = chartRange.to.slice(0, 7);
      while (`${year}-${String(month).padStart(2, '0')}` <= lastKey) {
        const key = `${year}-${String(month).padStart(2, '0')}`;
        monthsInRange.push({ label: `${key.slice(5, 7)}/${key.slice(2, 4)}`, fullLabel: `${months[Number(key.slice(5, 7)) - 1]} ${key.slice(0, 4)}`, value: totals.get(key) || 0 });
        month += 1;
        if (month > 12) { year += 1; month = 1; }
      }
      return monthsInRange;
    }
    // Với kỳ ngắn, tạo một điểm mỗi ngày và điền 0 nếu thiếu dòng. Thêm tháng vào nhãn khi kỳ đi qua ranh giới tháng.
    const resultRows = [];
    for (let cursor = chartRange.from; cursor <= chartRange.to; cursor = addDays(cursor, 1)) {
      const sameMonth = chartRange.from.slice(0, 7) === chartRange.to.slice(0, 7);
      resultRows.push({ label: sameMonth ? cursor.slice(8, 10) : `${cursor.slice(8, 10)}/${cursor.slice(5, 7)}`, fullLabel: dateLabel(cursor), value: revenueByDate.get(cursor) || 0 });
    }
    return resultRows;
  })();
  // Trừ phòng đang dùng, bảo trì và đã đặt khỏi tổng số phòng. Math.max giữ cho số phòng trống không âm.
  const rooms = { occupied, maintenance, booked, vacant: Math.max(0, totalRooms - occupied - maintenance - booked) };
  // Xếp ô theo bốn cột của bảng hiệu suất. Chỉ làm tròn số phút trung bình ở bước trình bày.
  const roomTypes = (data?.roomTypePerformance || []).map((row) => [row.name, row.count, money(row.revenue), `${Math.round(Number(row.minutes) || 0)} phút`]);
  // Hai danh sách là các dòng chi tiết có giới hạn từ API. Số mặt hàng tồn thấp trên thẻ lấy từ operations.
  const inventory = data?.lowStockItems || [];
  const incidents = data?.openIncidents || [];
  // todayShifts chỉ gồm hôm nay và ngày mai. Gắn nhãn theo ngày làm việc vì ca đêm có thể kết thúc hôm sau.
  const shifts = (data?.todayShifts || []).map((row) => {
    const date = localDate(row.date);
    return { ...row, date, dateLabel: date.split('-').reverse().join('/'), dayLabel: date === today ? 'Hôm nay' : 'Ngày mai', shiftLabel: shiftNames[row.shift] || row.shift };
  });
  // Thẻ Doanh thu, Doanh thu F&B và Tổng giao dịch lấy reportSummary theo bộ lọc Tổng quan.
  const reportSummary = data?.reportSummary || {};
  // Trong lúc tải, data có thể thuộc kỳ cũ. Chỉ hiện KPI tài chính và kỳ so sánh khi mã cơ sở,
  // loại kỳ và cả hai mốc trong phản hồi khớp bộ lọc hiện tại.
  const reportMatchesScope = result.id === user.branchId && data?.scopePeriod === scopePeriod
    && data.scopeFrom === reportRange.from && data.scopeTo === reportRange.to;
  const reportComparison = reportMatchesScope ? data.reportComparison : null;
  // Tổng trên biểu đồ lấy từ revenueSummary. Ba thẻ ưu tiên reportSummary và chỉ dùng số liệu tháng trong result
  // khi trường tương ứng bị thiếu. Toán tử ?? giữ nguyên số 0 hợp lệ.
  const chartSummary = data?.revenueSummary || {};
  const fnbRevenue = Number(reportSummary.fnbRevenue ?? result.fnbRevenue) || 0;
  const selectedRevenue = Number(reportSummary.revenue ?? result.revenue) || 0;
  const selectedTransactions = Number(reportSummary.billCount ?? result.billCount) || 0;
  // Ghép thứ ISO với giờ bắt đầu thành khóa, ví dụ 1-8 là thứ Hai từ 08:00 đến trước 09:00.
  const hourly = new Map((data?.hourlyOccupancy || []).map((row) => [`${row.weekday}-${row.hour}`, Number(row.occupied_room_hours) || 0]));
  const peakMax = Math.max(0, ...hourly.values());
  // Ô trống dùng mức 0 nên không chia cho 0 khi cả kỳ vắng khách. Các ô còn lại chia thành bốn mức
  // so với ô đông nhất trong chính kỳ này, làm tròn lên để lượt ít nhất vẫn có màu.
  const heatLevel = (weekday, hour) => {
    const value = hourly.get(`${weekday}-${hour}`) || 0;
    return value === 0 ? 0 : Math.min(4, Math.max(1, Math.ceil(value / peakMax * 4)));
  };
  // Gom các giá trị đã xử lý theo nhóm hiển thị để phần JSX bên dưới dùng chung một nguồn số liệu.
  const dataView = {
    kpis: { revenue: selectedRevenue, transactions: selectedTransactions, occupied, roomTotal: totalRooms, fnbRevenue },
    rooms,
    revenue: chartSeries,
    peakHours: hourly, roomTypes, shifts,
  };
  // Lần tải đầu chỉ hiện tiêu đề và trạng thái. Khi đã có phản hồi, giữ bố cục đầy đủ trong các lần tải sau.
  if (!data) return <main className="bm-dashboard" aria-live="polite"><h1>Tổng quan cơ sở</h1>{loading && <p>Đang tải dữ liệu…</p>}{error && <p role="alert">{error}</p>}</main>;
  const { kpis } = dataView;
  // Tâm biểu đồ tròn ghi tỷ lệ phòng đang sử dụng. Mỗi lát dùng tỷ trọng của một trạng thái trong tổng số phòng.
  const total = rooms.vacant + rooms.booked + rooms.occupied + rooms.maintenance;
  const occupiedShare = total ? rooms.occupied / total * 100 : 0;
  // Tránh chia cho 0 khi chưa có phòng. Các mốc màu cộng dồn theo thứ tự trống, đã đặt, đang dùng, bảo trì.
  const slices = [rooms.vacant, rooms.booked, rooms.occupied, rooms.maintenance].map((count) => count / Math.max(1, total) * 100);
  const gradient = `conic-gradient(#16855b 0 ${slices[0]}%, #2586a0 ${slices[0]}% ${slices[0] + slices[1]}%, #a91669 ${slices[0] + slices[1]}% ${slices[0] + slices[1] + slices[2]}%, #bf6744 ${slices[0] + slices[1] + slices[2]}% 100%)`;
  const shiftRows = dataView.shifts;
  return <main className="bm-dashboard" aria-labelledby="bm-title">
    {/* Tên lấy từ phiên quản lý, kỳ lấy từ bộ lọc tổng quan. Thông báo cập nhật hoặc lỗi nằm ngay dưới tiêu đề. */}
    <div className="bm-heading"><div><span className="bm-eyebrow">QUẢN TRỊ VẬN HÀNH</span><h1 id="bm-title">Tổng quan cơ sở</h1><p>{user.branchName || 'Cơ sở đang quản lý'} · {reportRangeLabel}</p></div></div>
    {error && <p role="alert">{error}</p>}{loading && <p role="status">Đang cập nhật…</p>}
    {/* Bộ lọc ở đầu trang chỉ cập nhật nhóm scope. Hai đầu khoảng ngày cùng tuân theo giới hạn 366 ngày. */}
    <section className="bm-report-filter" aria-label="Phạm vi báo cáo tổng quan">
      <div className="bm-filter-summary"><span>PHẠM VI BÁO CÁO</span><strong>{reportRangeLabel}</strong></div>
      <PeriodControls idPrefix="bm-scope" period={scopePeriod} onPeriodChange={setScopePeriod}
        day={scopeDay} onDayChange={setScopeDay}
        month={scopeMonth} onMonthChange={setScopeMonth} year={scopeYear} onYearChange={setScopeYear}
        from={scopeFrom} to={scopeTo} onFromChange={(value) => adjustRangeStart(value, setScopeFrom, scopeTo, setScopeTo)}
        onToChange={(value) => adjustRangeEnd(value, scopeFrom, setScopeFrom, setScopeTo)} years={availableYears} today={today} />
    </section>
    {/* Mỗi thẻ khai báo kiểu màu, nhãn, giá trị, ghi chú và khóa so sánh nếu có.
        Ba thẻ vận hành lấy số liệu hiện tại, không có khóa so sánh theo kỳ. */}
    <div className="bm-kpis" role="group" aria-label="Các chỉ số vận hành chính">{[
      ['revenue', 'Doanh thu', reportMatchesScope ? money(kpis.revenue) : '—', reportRangeLabel, 'revenue'],
      ['transactions', 'Tổng giao dịch', reportMatchesScope ? new Intl.NumberFormat('vi-VN').format(kpis.transactions) : '—', 'Hóa đơn đã hoàn tất', 'billCount'],
      ['rooms', 'Phòng đang sử dụng', `${kpis.occupied} / ${kpis.roomTotal}`, 'Trạng thái phòng hiện tại'],
      ['fnb', 'Doanh thu F&B', reportMatchesScope ? money(kpis.fnbRevenue) : '—', reportRangeLabel, 'fnbRevenue'],
      ['inventory', 'Mặt hàng tồn thấp', new Intl.NumberFormat('vi-VN').format(ops.lowStockItems ?? 0), 'Dưới định mức tối thiểu'],
      ['staff', 'Nhân viên đi làm hôm nay', `${ops.staffPresent ?? '—'} / ${ops.staffTotal ?? '—'}`, 'Đã vào ca / được phân ca'],
    ].map(([tone, label, value, note, summaryKey]) => <article className={`bm-kpi is-${tone}`} aria-label={label} key={label}>
      {/* Chọn biểu tượng theo tone. Trình đọc màn hình dùng tên chỉ số ở phần chữ bên cạnh. */}
      <span className="bm-kpi-icon" aria-hidden="true"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">{tone === 'revenue' ? <><path d="M4 19V5m0 14h16"/><path d="m7 15 4-4 3 2 5-6"/></> : tone === 'transactions' ? <><path d="M7 3h8l4 4v14H7z"/><path d="M15 3v5h5M10 13h6m-6 4h6"/></> : tone === 'rooms' ? <><path d="M3 20V8l9-5 9 5v12"/><path d="M7 20v-6h10v6M8 9h.01M12 9h.01M16 9h.01"/></> : tone === 'fnb' ? <><path d="M4 3v7a3 3 0 0 0 6 0V3M7 3v18m8-18v18m0-18c3 2 4 5 4 9h-4"/></> : tone === 'inventory' ? <><path d="m3 7 9-4 9 4-9 4-9-4Z"/><path d="M3 7v10l9 4 9-4V7m-9 4v10"/></> : <><circle cx="9" cy="8" r="4"/><path d="M2 21v-2a7 7 0 0 1 14 0v2m3-13a4 4 0 0 1 0 8m3 5v-2a7 7 0 0 0-3-5.7"/></>}</svg></span>
      <div className="bm-kpi-copy">
        <span>{label}</span><strong>{value}</strong><small>{note}</small>
        {/* Dùng cùng một khóa cho hai kỳ. Thẻ Tổng giao dịch so sánh billCount hiện tại với billCount kỳ trước. */}
        {summaryKey && reportComparison && <KpiComparison periodType={scopePeriod}
          from={reportComparison.from} to={reportComparison.to}
          change={percentChange(reportSummary[summaryKey], reportComparison.summary?.[summaryKey])} />}
      </div>
    </article>)}</div>

    <div className="bm-grid bm-grid-lead">
      {/* Truyền dải màu qua biến CSS --bm-donut. Chú giải ghi số phòng từng trạng thái bên cạnh tỷ lệ ở giữa. */}
      <Panel title="Trạng thái phòng" note={`${total} phòng trong cơ sở`} className="bm-room-panel">
        <div className="bm-room-content"><div className="bm-donut" style={{ '--bm-donut': gradient }} role="img" aria-label={`Đang sử dụng ${rooms.occupied} trên ${total} phòng`}><div><strong>{Math.round(occupiedShare)}%</strong><span>đang dùng</span></div></div>
          <ul className="bm-legend">{[['Trống', rooms.vacant, 'vacant'], ['Đã đặt', rooms.booked, 'booked'], ['Đang sử dụng', rooms.occupied, 'occupied'], ['Bảo trì', rooms.maintenance, 'maintenance']].map(([name, count, tone]) => <li key={name}><i className={`is-${tone}`} /><span>{name}</span><strong>{count == null ? '—' : count}</strong></li>)}</ul></div>
      </Panel>
      {/* Bộ lọc bm-chart cập nhật nhóm chart. Kỳ hiển thị trên khối này có thể khác kỳ ở đầu trang. */}
      <Panel title="Xu hướng doanh thu" note={`Doanh thu vận hành · ${chartRangeLabel}`} className="bm-revenue-panel">
        <div className="bm-revenue-controls">
          <PeriodControls idPrefix="bm-chart" period={chartPeriod} onPeriodChange={setChartPeriod}
            month={chartMonth} onMonthChange={setChartMonth} year={chartYear} onYearChange={setChartYear}
            from={chartFrom} to={chartTo} onFromChange={(value) => adjustRangeStart(value, setChartFrom, chartTo, setChartTo)}
            onToChange={(value) => adjustRangeEnd(value, chartFrom, setChartFrom, setChartTo)} years={availableYears} today={today} />
        </div>
        {/* Dùng tổng từ API để giữ giá trị gốc khi trục biểu đồ rút gọn tiền hoặc gom ngày thành tháng. */}
        <div className="bm-revenue-total"><span>Tổng doanh thu</span><strong>{money(chartSummary.revenue || 0)}</strong><small>{chartRangeLabel}</small></div>
        <RevenueChart series={dataView.revenue} chartKey={`${chartPeriod}-${chartRange.from}-${chartRange.to}`} hasRevenue={revenueRows.length > 0} />
      </Panel>
      {/* Nguồn khách nhận mã cơ sở, tự quản lý ngày thống kê và trạng thái tải. */}
      <CustomerSourcesChart branchId={user.branchId} className="bm-panel bm-sources-panel" />
      <Panel title="Khung giờ cao điểm" note="Số lượt phòng được sử dụng theo thứ và giờ trong kỳ" className="bm-heat-panel">
        <div className="bm-heatmap" role="region" aria-label="Lượt sử dụng phòng theo khung giờ" tabIndex={0}>
          <span className="bm-heat-empty" />
          {days.map((day) => <span className="bm-heat-day" key={day}>{day}</span>)}
          {Array.from({ length: 24 }, (_, hour) => {
            const label = `${String(hour).padStart(2, '0')}:00`;
            return <div className="bm-heat-row" key={hour}>
              <span>{label}</span>
              {days.map((day, dayIndex) => {
                const value = hourly.get(`${dayIndex + 1}-${hour}`) || 0;
                const description = `${day} ${label} · ${value} lượt phòng`;
                return <i key={day} className={`heat-${heatLevel(dayIndex + 1, hour)}`}
                  role="img" aria-label={description} title={description} />;
              })}
            </div>;
          })}
        </div>
        <div className="bm-heat-foot"><span>Ít</span>{[0,1,2,3,4].map((level) => <i key={level} className={`heat-${level}`} />)}<span>Nhiều</span></div>
      </Panel>
    </div>
    <div className="bm-grid bm-grid-tables">
      {/* Hiệu suất tính trên lượt phòng kết thúc trong kỳ tổng quan. Các danh sách bên dưới phản ánh vận hành hiện tại. */}
      <Panel title="Hiệu suất theo hạng phòng" note="Số liệu các lượt sử dụng kết thúc trong kỳ"><DataTable headings={['Hạng phòng', 'Số lượt', 'Doanh thu', 'Thời gian dùng TB']} labels={['Hạng phòng', 'Số lượt', 'Doanh thu', 'Thời gian dùng TB']} rows={dataView.roomTypes} /></Panel>
      {/* API trả tối đa 20 mặt hàng, ưu tiên tỷ lệ tồn so với định mức thấp nhất. Mỗi trang hiện 5 mặt hàng. */}
      <Panel title="Tồn kho cần chú ý" note="Mặt hàng đang dưới định mức tối thiểu" className="bm-inventory-panel" trailing={<span className="bm-panel-count">{inventory.length} mặt hàng</span>}>
        {inventory.length ? <PaginatedList as="ul" pageSize={5} className="bm-attention-list">{inventory.map((item) => {
          // Chiều dài thanh là phần trăm tồn còn lại so với định mức. Giới hạn trong 0–100 cho cả CSS và aria-valuenow.
          const quantity = Number(item.quantity) || 0;
          const minimum = Number(item.minimum) || 0;
          const level = minimum ? Math.max(0, Math.min(100, quantity / minimum * 100)) : 0;
          return <li key={item.id || item.name}>
            <span className="bm-attention-icon" aria-hidden="true"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M12 3 2.8 19h18.4L12 3Z"/><path d="M12 9v4m0 3h.01"/></svg></span>
            <div className="bm-attention-content"><strong>{item.name}</strong><span>Còn {quantity} {item.unit} · Định mức {minimum} {item.unit}</span><div className="bm-stock-track" role="meter" aria-label={`Tồn kho ${item.name}`} aria-valuemin="0" aria-valuemax="100" aria-valuenow={level}><i style={{ width: `${level}%` }} /></div></div>
            <span className="bm-attention-badge">Cần nhập</span>
          </li>;
        })}</PaginatedList> : <p className="bm-panel-empty">Không có mặt hàng nào dưới định mức.</p>}
      </Panel>
      {/* Đếm các sự cố trong danh sách trả về (tối đa 30). Mã và vị trí giúp xác định thiết bị cần xử lý. */}
      <Panel title="Sự cố thiết bị" note="Các sự cố đang cần theo dõi" className="bm-incidents-panel" trailing={<span className={`bm-panel-count${incidents.length ? ' is-attention' : ''}`}>{incidents.length} đang mở</span>}>
        {incidents.length ? <PaginatedList as="ul" pageSize={5} className="bm-incident-list">{incidents.map((incident) => <li key={incident.id}>
          <span className={`bm-incident-mark is-${incidentTone(incident.status)}`} aria-hidden="true"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round"><path d="M12 8v4m0 4h.01M10.3 3.9 2.7 17a2 2 0 0 0 1.7 3h15.2a2 2 0 0 0 1.7-3l-7.6-13.1a2 2 0 0 0-3.4 0Z"/></svg></span>
          <div className="bm-incident-copy"><strong>{incident.assetCode || incident.id} · {incident.assetName}</strong><span>{incident.location || 'Chưa có vị trí'} · {localDate(incident.createdAt).split('-').reverse().join('/')}</span></div>
          <span className={`bm-incident-status is-${incidentTone(incident.status)}`}>{incidentStatus(incident.status)}</span>
        </li>)}</PaginatedList> : <p className="bm-panel-empty is-success">Không có sự cố nào đang mở.</p>}
      </Panel>
      {/* Mỗi dòng là một phân công đã xác nhận. Một nhân viên có nhiều ca có thể xuất hiện nhiều lần,
          trong khi thẻ nhân sự phía trên đếm từng người một lần trong hôm nay. */}
      <Panel title="Ca làm hôm nay & ngày mai" note="Lịch ca đã xác nhận và tình trạng chấm công" className="bm-shifts-panel" trailing={<span className="bm-panel-count">{shiftRows.length} ca</span>}>
        {shiftRows.length ? <PaginatedList as="ul" pageSize={5} className="bm-shift-list">{shiftRows.map((shift, index) => <li key={`${shift.date}-${shift.shift}-${shift.employee}-${index}`}>
          {/* Hiện ngày làm việc và hai giờ của ca cạnh tên nhân viên. Nhãn chấm công do backend xác định. */}
          <div className="bm-shift-time"><span>{shift.dayLabel}</span><strong>{localTime(shift.startsAt)}<i aria-hidden="true">→</i>{localTime(shift.endsAt)}</strong><small>{shift.dateLabel}</small></div>
          <div className="bm-shift-person"><strong>{shift.employee}</strong><span>{shiftNames[shift.shift] || shift.shiftLabel}</span></div>
          <span className={`bm-attendance-status is-${attendanceTone(shift.attendance)}`}>{shift.attendance}</span>
        </li>)}</PaginatedList> : <p className="bm-panel-empty">Chưa có ca làm được xác nhận trong hai ngày tới.</p>}
      </Panel>
    </div>
    <p className="bm-disclaimer">Biểu đồ và bảng hiển thị dữ liệu từ API; các mục chưa được API cung cấp được để trống rõ ràng.</p>
  </main>;
}
