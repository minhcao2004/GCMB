import { useEffect, useId, useState } from 'react';
import api from '../../../api/client';
import { branchAdministrationApi } from '../../branch/services/branchAdministrationApi';
import DashboardPeriodControls, { initialPeriodValue } from './DashboardPeriodControls';
import '../styles/customer-sources-chart.css';

// Mỗi mã kênh trùng với giá trị channel trong SQL. Dùng danh sách cố định để vẫn vẽ đủ bốn kênh khi thiếu số liệu.
const platforms = [
  ['FACEBOOK', 'Facebook', 'var(--gcmb-color-info)'],
  ['ZALO', 'Zalo', 'var(--gcmb-color-success)'],
  ['TIKTOK', 'TikTok', 'var(--gcmb-color-ink)'],
  ['INSTAGRAM', 'Instagram', 'var(--gcmb-color-primary)'],
];
const formatCount = new Intl.NumberFormat('vi-VN');

// Tổng quan cơ sở truyền branchId từ phiên quản lý. Khi dùng ở cấp cao, biểu đồ có thêm ô chọn cơ sở.
export default function CustomerSourcesChart({ branchId, headOffice = false, className = '' }) {
  // Liên kết vùng biểu đồ với đúng tiêu đề, kể cả khi một trang có nhiều biểu đồ.
  const titleId = useId();
  // Bắt đầu ở tháng hiện tại. Kỳ nguồn khách thay đổi độc lập với KPI và xu hướng doanh thu của trang cha.
  const [period, setPeriod] = useState('MONTH');
  const [date, setDate] = useState(() => initialPeriodValue('MONTH'));
  const [selectedBranch, setSelectedBranch] = useState('');
  const [branches, setBranches] = useState([]);
  const [branchError, setBranchError] = useState(false);
  const [result, setResult] = useState(null);
  // Chỉ cấp cao được chọn toàn chuỗi bằng giá trị rỗng. Quản lý cơ sở phải có mã cơ sở trước khi gọi API.
  const scopedBranch = headOffice ? selectedBranch : branchId;
  // Gắn nhãn từng phản hồi bằng vai trò, cơ sở và kỳ để phân biệt dữ liệu cũ khi đổi lựa chọn.
  const queryKey = `${headOffice}-${scopedBranch}-${period}-${date}`;
  const canQuery = Boolean(date && (headOffice || scopedBranch));

  // Danh sách cơ sở phục vụ bộ lọc của cấp cao. Quản lý cơ sở đã chọn ở thanh trên cùng nên bỏ qua bước này.
  useEffect(() => {
    if (!headOffice) return undefined;
    let active = true;
    branchAdministrationApi.list().then((options) => {
      if (active) setBranches(options.map(({ branchId: id, branchName: name }) => ({ id, name })));
    }).catch(() => { if (active) setBranchError(true); });
    return () => { active = false; };
  }, [headOffice]);

  // Tạo một bộ điều khiển hủy cho từng lần tải. Khi thay kỳ hoặc rời trang, hủy yêu cầu đang chờ
  // và bỏ qua cả kết quả lẫn lỗi của lần tải đó.
  useEffect(() => {
    if (!canQuery) return undefined;
    const controller = new AbortController();
    const path = headOffice ? 'head-office' : 'branch-management';
    // Nguồn dữ liệu dashboard cho biểu đồ Nguồn khách: API riêng theo vai trò, kỳ xem và cơ sở.
    api.get(`/${path}/dashboard/customer-sources`, {
      // Cấp cao lọc bằng tham số branchId. Với quản lý cơ sở, SessionFilter xác minh mã trong header.
      params: { period, date, ...(headOffice && scopedBranch ? { branchId: scopedBranch } : {}) },
      headers: !headOffice ? { 'X-GCMB-Branch-Id': scopedBranch } : undefined,
      signal: controller.signal,
    }).then(({ data }) => {
      if (!controller.signal.aborted) setResult({ key: queryKey, sources: data.sources });
    }).catch(() => {
      if (!controller.signal.aborted) setResult({ key: queryKey, error: true });
    });
    return () => controller.abort();
  }, [canQuery, date, headOffice, period, queryKey, scopedBranch]);

  // Chỉ đọc kết quả ứng với lựa chọn đang hiển thị. Nếu chưa khớp, vùng bên dưới báo đang tải.
  const report = result?.key === queryKey ? result : null;
  // Tra số lượt theo mã kênh, bổ sung 0 cho kênh thiếu rồi xếp từ nhiều xuống ít.
  const counts = new Map(report?.sources?.map(({ channel, count }) => [channel, count]));
  // Mỗi nền tảng lấy số booking backend trả, thiếu thì 0; xếp giảm dần theo lượt.
  // Tổng = Facebook + Zalo + TikTok + Instagram, không gồm các kênh booking khác.
  // Chiều dài thanh (%) = lượt nền tảng / MAX(1, lượt nền tảng cao nhất) * 100, không phải tỷ trọng tổng.
  const rows = platforms.map(([channel, label, color]) => ({ label, color, count: counts.get(channel) ?? 0 }))
    .sort((left, right) => right.count - left.count);
  // Tổng là số lượt đặt qua bốn kênh. Thanh dài nhất đại diện cho kênh nhiều lượt nhất,
  // nên độ dài các thanh là tỷ lệ so với kênh đó. Dùng mẫu số 1 nếu tất cả đều bằng 0.
  const total = rows.reduce((sum, row) => sum + row.count, 0);
  const largestCount = rows[0].count || 1;
  const loading = canQuery && !report;

  return <section className={`customer-sources-chart ${className}`} aria-labelledby={titleId}>
    <header className="customer-sources-chart__heading">
      <h2 id={titleId}>Nguồn khách</h2>
      <p>Lượt đặt không hủy theo ngày nhận phòng dự kiến.</p>
    </header>
    {/* DashboardPeriodControls cập nhật cả kiểu kỳ và giá trị ngày tương ứng khi đổi cách xem. */}
    <div className="customer-sources-chart__filters">
      <DashboardPeriodControls id="nguồn khách" type={period} value={date} onTypeChange={setPeriod} onValueChange={setDate}
        className="customer-sources-chart__period" fieldClassName="customer-sources-chart__field" />
      {headOffice && <label className="customer-sources-chart__field"><span>Cơ sở</span>
        <select aria-label="Cơ sở nguồn khách" value={selectedBranch} onChange={(event) => setSelectedBranch(event.target.value)}>
          <option value="">Toàn chuỗi</option>
          {branches.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </select>
      </label>}
      {branchError && <p className="customer-sources-chart__message" role="alert">Không tải được danh sách cơ sở.</p>}
    </div>
    {/* Tách riêng trường hợp thiếu điều kiện, đang tải và lỗi để tránh hiểu nhầm thành 0 lượt đặt. */}
    <div className="customer-sources-chart__result" aria-busy={loading}>
      {!canQuery ? <p className="customer-sources-chart__message">{date ? 'Chưa xác định cơ sở.' : 'Chọn kỳ để xem nguồn khách.'}</p>
        : loading ? <p className="customer-sources-chart__message" role="status">Đang tải nguồn khách…</p>
          : report.error ? <p className="customer-sources-chart__message" role="alert">Không tải được dữ liệu nguồn khách.</p>
            : <>
              <p className="customer-sources-chart__total" role="status">Tổng <strong>{formatCount.format(total)}</strong> lượt đặt từ 4 nền tảng</p>
              <ul className="customer-sources-chart__bars" aria-label="Lượt đặt theo nền tảng">
                {/* Số lượt được ghi cạnh mỗi thanh để người xem có thể đọc chính xác mà không cần so chiều dài. */}
                {rows.map(({ label, count, color }) => <li key={label}>
                  <span>{label}</span>
                  <span className="customer-sources-chart__track" aria-hidden="true">
                    <span style={{ width: `${count / largestCount * 100}%`, backgroundColor: color }} />
                  </span>
                  <strong>{formatCount.format(count)}</strong>
                </li>)}
              </ul>
            </>}
    </div>
  </section>;
}
