import { formatDateLabel } from '../../../shared/utils/dateLabel';
import { periodNames } from './DashboardPeriodControls';
import '../styles/kpi-comparison.css';

// Giữ tối đa một chữ số thập phân khi hiển thị. Dấu và mũi tên lấy từ giá trị trước khi làm tròn.
const percentage = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 });
const formatDate = formatDateLabel;
const icons = {
  up: 'M12 19V5m-5 5 5-5 5 5',
  down: 'M12 5v14m-5-5 5 5 5-5',
  flat: 'M6 12h12',
};

// Mức thay đổi tính theo phần trăm của trị tuyệt đối kỳ trước. Thiếu một trong hai số hoặc mẫu số bằng 0
// thì trả null để phân biệt với trường hợp hai kỳ bằng nhau (0%).
export function percentChange(current, previous) {
  if (current == null || previous == null || Number(previous) === 0) return null;
  return ((Number(current) - Number(previous)) / Math.abs(Number(previous))) * 100;
}// current là doanh thu hiện tại, previous là tháng trước.

// Tổng quan cơ sở dùng thành phần này cho doanh thu, số hóa đơn và F&B. RANGE dùng nhãn chung “kỳ trước”.
export default function KpiComparison({ change, periodType, from, to, lowerIsBetter = false }) {
  // Ở Tổng quan cấp cao, change được backend tính sẵn = (hiện tại - kỳ trước) / |kỳ trước| * 100.
  // Chỉ đổi cách hiển thị: tối đa 1 số lẻ, 0 < |change| < 0,05 hiện <0,1%; thiếu tỷ lệ hiện dấu —.
  // Chi phí dùng lowerIsBetter=true: giảm là tích cực; doanh thu/lợi nhuận tăng là tích cực.
  const period = `${periodNames[periodType]?.toLowerCase() || 'kỳ'} trước`;
  // Mặc định hiển thị dấu gạch và giải thích thiếu giá trị gốc. Chỉ tính hướng thay đổi khi tỷ lệ hữu hạn.
  const hasChange = Number.isFinite(change);
  let direction = 'flat';
  let tone = 'neutral';
  let value = '—';
  let detail = 'Chưa có giá trị gốc để tính tỷ lệ';
  if (hasChange) {
    // Mũi tên diễn tả tăng hay giảm. lowerIsBetter cho phép đổi ý nghĩa màu với chỉ số mà giảm là tốt.
    direction = change > 0 ? 'up' : change < 0 ? 'down' : 'flat';
    if (direction !== 'flat') tone = (change > 0) !== lowerIsBetter ? 'positive' : 'negative';
    // Giữ dấu của biến động rất nhỏ. Dưới 0,05% thì hiển thị <0,1% để tránh làm tròn thành 0%.
    const magnitude = Math.abs(change);
    value = `${change > 0 ? '+' : change < 0 ? '−' : ''}${magnitude > 0 && magnitude < 0.05 ? '<0,1' : percentage.format(magnitude)}%`;
    detail = direction === 'flat' ? 'Không đổi' : `${direction === 'up' ? 'Tăng' : 'Giảm'} ${value.slice(1)}`;
  }
  // Ghi đúng khoảng so sánh do máy chủ trả về. Nếu hai mốc trùng nhau, chỉ đọc ngày đó một lần.
  const dates = from && to ? ` (${formatDate(from)}${to === from ? '' : ` – ${formatDate(to)}`})` : '';
  const description = `${detail} so với ${period}${dates}`;
  return <div className="kpi-comparison" title={description}>
    {/* Trình đọc màn hình đọc câu mô tả đầy đủ, bỏ qua phần mũi tên, số và nhãn đã được diễn giải. */}
    <span className="kpi-comparison__accessible">{description}</span>
    <span className={`kpi-comparison__badge kpi-comparison__badge--${tone}`} aria-hidden="true">
      {hasChange && <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"><path d={icons[direction]} /></svg>}
      {value}
    </span>
    <span className="kpi-comparison__period" aria-hidden="true">{period}</span>
  </div>;
}
