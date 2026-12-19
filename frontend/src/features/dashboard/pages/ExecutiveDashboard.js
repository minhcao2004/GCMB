import { useEffect, useState } from 'react';
import api from '../../../api/client';
import { PaginatedList, PaginatedTable } from '../../../shared/components/Pagination';
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import { normalizeSearch } from '../../../shared/utils/searchText';
import { readStale, staleKey, writeStale } from '../../../shared/utils/staleCache';
import { financeApi } from '../../finance/services/financeApi';
import CustomerSourcesChart from '../components/CustomerSourcesChart';
import PeriodControls, { initialPeriodValue, periodRange, vietnamToday } from '../components/DashboardPeriodControls';
import KpiComparison from '../components/KpiComparison';
import OperationalAlerts from '../components/OperationalAlerts';
import ExecutiveOperations from '../components/ExecutiveOperations';
import ExecutiveBusinessChart from '../components/ExecutiveBusinessChart';
import '../styles/executive-dashboard.css';

const counts = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 });
const decimals = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 });
// Tiền hiển thị làm tròn đến đồng; từ 1 triệu (theo trị tuyệt đối) chia 1.000.000 và hiện tối đa 1 số lẻ.
// Tỷ lệ % cũng hiện tối đa 1 số lẻ; đây là định dạng hiển thị, không tính lại giá trị gốc từ backend.
const money = (value) => value == null ? '—' : `${counts.format(value)} ₫`;
const compactMoney = (value) => Math.abs(value) >= 1_000_000 ? `${decimals.format(value / 1_000_000)} tr ₫` : money(value);
const percent = (value) => value == null ? '—' : `${decimals.format(value)}%`;
const formatCount = (value) => value == null ? '—' : counts.format(value);
const emptyRows = [];
const pendingStatuses = ['WAITING_HEAD_OFFICE', 'WAITING_APPROVAL', 'WAITING_MANAGER'];
const rankOptions = { revenue: 'Doanh thu', profit: 'Lợi nhuận', occupancy: 'Lấp đầy' };
const mixColors = ['#176b68', '#6a3ee8', '#cf8d25'];

function periodDescription(type, value) {
  if (type === 'DAY') return `ngày ${formatDateLabel(value)}`;
  if (type === 'YEAR') return `năm ${value}`;
  return `tháng ${value.slice(5)}/${value.slice(0, 4)}`;
}

function financialWarnings(overview, type, value, scope, branchId) {
  const totals = overview.totals || {};
  const changes = overview.changes || {};
  const period = periodDescription(type, value);
  const context = { ...periodRange(type, value), branchId, periodType: type, branch: scope };
  const warnings = [];
  const revenueChange = Number(changes.revenue);
  const profitChange = Number(changes.profit);
  // Cảnh báo tài chính: lợi nhuận < 0 là nghiêm trọng; nếu không lỗ nhưng giảm >= 20% thì cảnh báo giảm.
  // Doanh thu giảm >= 20% tạo thêm một cảnh báo độc lập; tỷ lệ lấy từ overviewChanges() ở backend.
  if (Number(totals.profit) < 0) warnings.push({ ...context, id: 'finance-profit-loss', kind: `Lợi nhuận âm · ${period}`, detail: `Lỗ ${money(Math.abs(Number(totals.profit)))} trong kỳ.`, level: 'critical' });
  else if (Number.isFinite(profitChange) && profitChange <= -20) warnings.push({ ...context, id: 'finance-profit-drop', kind: `Lợi nhuận giảm ${Math.abs(profitChange).toFixed(0)}% · ${period}`, detail: `Còn ${money(totals.profit)} trong kỳ.`, level: 'warning' });
  if (Number.isFinite(revenueChange) && revenueChange <= -20) warnings.push({ ...context, id: 'finance-revenue-drop', kind: `Doanh thu giảm ${Math.abs(revenueChange).toFixed(0)}% · ${period}`, detail: `Đạt ${money(totals.revenue)} trong kỳ.`, level: 'warning' });
  return warnings;
}

function overviewParams(type, value, branchId) {
  const range = periodRange(type, value);
  return { ...range, compare: `previous-${type.toLowerCase()}`, granularity: type === 'YEAR' ? 'month' : 'day', ...(branchId ? { branchIds: [branchId] } : {}) };
}

function coversCalendarMonth(from, to, month) {
  if (from !== `${month}-01` || !to?.startsWith(`${month}-`)) return false;
  const nextDay = new Date(`${to}T00:00:00Z`);
  nextDay.setUTCDate(nextDay.getUTCDate() + 1);
  return nextDay.getUTCDate() === 1;
}

function chartOperatingTotals(report, finance, periodType, operationsMonth, { from, to }) {
  // Backend versions without range totals only provide full calendar months.
  const previousMonth = new Date(`${operationsMonth}-01T00:00:00Z`);
  previousMonth.setUTCMonth(previousMonth.getUTCMonth() - 1);
  return {
    periodTotals: report.periodTotals ?? (
      periodType === 'MONTH' && coversCalendarMonth(from, to, operationsMonth) ? report.totals : null
    ),
    comparisonPeriodTotals: report.comparisonPeriodTotals ?? (
      periodType === 'MONTH' && coversCalendarMonth(
        finance.comparisonFrom, finance.comparisonTo, previousMonth.toISOString().slice(0, 7),
      ) ? report.previousTotals : null
    ),
  };
}

function sortBranches(rows, metric, direction = -1) {
  // direction = -1 xếp giảm dần, = 1 xếp tăng dần; giá trị thiếu xuống cuối, bằng nhau xếp theo tên.
  return [...rows].sort((left, right) => {
    if (left[metric] == null || right[metric] == null) {
      return Number(left[metric] == null) - Number(right[metric] == null);
    }
    return direction * (left[metric] - right[metric]) || left.name.localeCompare(right.name, 'vi');
  });
}

function PanelHeading({ title, description, children }) {
  return <header className="executive-panel-heading"><div><h2>{title}</h2>{description && <p>{description}</p>}</div>{children}</header>;
}

function Metric({ label, value, exactValue, footnote, comparison, negative = false }) {
  return <article className={`executive-metric${negative ? ' is-negative' : ''}`}>
    <h2>{label}</h2>
    <strong title={exactValue}>{value}</strong>
    {comparison && <KpiComparison {...comparison} />}
    {footnote && <p>{footnote}</p>}
  </article>;
}

function PrioritiesPanel({ warnings, emptyMessage, onAlertNavigate }) {
  // Số cảnh báo hiển thị = độ dài danh sách tài chính + vận hành; critical được xếp trước warning.
  const ordered = [...warnings].sort((left, right) => Number(right.level === 'critical') - Number(left.level === 'critical'));
  return <article className="executive-panel">
    <PanelHeading title="Ưu tiên điều hành" description="Cảnh báo tài chính và vận hành">
      <span className="executive-count">{warnings.length} cảnh báo</span>
    </PanelHeading>
    {ordered.length ? <PaginatedList as="ul" pageSize={3} className="executive-priority-list" paginationLabel="Phân trang ưu tiên">
      {ordered.map((alert) => <li className={alert.level === 'critical' ? 'is-critical' : ''} key={alert.id}>
        <strong>{alert.kind}</strong><small>{alert.branch}</small><p>{alert.detail}</p>
        <button type="button" className="executive-link" onClick={() => onAlertNavigate?.(alert)}>Xem chi tiết <span aria-hidden="true">→</span></button>
      </li>)}
    </PaginatedList> : <p className="executive-empty">{emptyMessage}</p>}
  </article>;
}

function TopBranches({ rows, metric, onMetricChange, onSelect, branchId, scopeLabel, emptyMessage }) {
  // Top 5 = 5 cơ sở có chỉ tiêu cao nhất trong phạm vi, bỏ giá trị thiếu.
  // Chiều dài thanh (%) = |chỉ tiêu cơ sở| / MAX(1, các trị tuyệt đối của chỉ tiêu trong Top 5) * 100.
  const top = sortBranches(rows.filter((row) => row[metric] != null), metric).slice(0, 5);
  const max = Math.max(1, ...top.map((row) => Math.abs(row[metric])));
  const format = metric === 'occupancy' ? percent : money;
  return <article className="executive-panel">
    <PanelHeading title={`Top 5 cơ sở theo ${rankOptions[metric].toLocaleLowerCase('vi-VN')}`} description={scopeLabel}>
      <select className="executive-field" aria-label="Chỉ số xếp hạng" value={metric} onChange={(event) => onMetricChange(event.target.value)}>
        {Object.entries(rankOptions).map(([key, label]) => <option value={key} key={key}>{label}</option>)}
      </select>
    </PanelHeading>
    {top.length ? <ol className="executive-bar-list">{top.map((row) => <li key={row.id}>
      <button type="button" className="executive-link" onClick={() => onSelect(row.id)} disabled={branchId === row.id}>{row.name}</button>
      <span className="executive-track" aria-hidden="true"><i className={row[metric] < 0 ? 'is-negative' : ''} style={{ width: `${Math.abs(row[metric]) / max * 100}%` }} /></span>
      <strong>{format(row[metric])}</strong>
    </li>)}</ol> : <p className="executive-empty">{emptyMessage}</p>}
  </article>;
}

function RevenueMix({ state }) {
  // Chỉ lấy nhóm thu > 0; tổng cơ cấu = tổng tiền các nhóm đó.
  // Tỷ trọng (%) và chiều rộng thanh = tiền nhóm / tổng cơ cấu * 100, không chia cho KPI doanh thu vận hành.
  const rows = (state?.rows || emptyRows).filter((row) => Number(row.value) > 0);
  const total = rows.reduce((sum, row) => sum + Number(row.value), 0);
  return <article className="executive-panel">
    <PanelHeading title="Cơ cấu doanh thu" description="Thanh toán hóa đơn theo phương thức và cọc tịch thu" />
    {total ? <>
      <div className="executive-mix-bar" aria-hidden="true">{rows.map((row, index) => <span key={row.label}
        style={{ width: `${row.value / total * 100}%`, background: mixColors[index % mixColors.length] }} />)}</div>
      <ul className="executive-mix-list">{rows.map((row, index) => <li key={row.label}>
        <span><i style={{ '--series-color': mixColors[index % mixColors.length] }} aria-hidden="true" />{row.label}</span>
        <strong>{money(row.value)}</strong><span>{percent(row.value / total * 100)}</span>
      </li>)}</ul>
    </> : <p className="executive-empty" role={state?.error ? 'alert' : undefined}>
      {!state ? 'Đang tải cơ cấu doanh thu…' : state.error ? 'Không tải được cơ cấu doanh thu.' : 'Chưa có nguồn thu trong kỳ.'}
    </p>}
  </article>;
}

function BranchTable({ rows, loading, operationsLabel, onSelect, selectedBranch }) {
  const [search, setSearch] = useState('');
  const [sortBy, setSortBy] = useState('revenue');
  const query = normalizeSearch(search);
  const filtered = rows.filter((row) => normalizeSearch(`${row.name} ${row.code}`).includes(query));
  // Bảng tái sử dụng số liệu backend; riêng cách xếp lấp đầy tăng dần, các chỉ tiêu tiền giảm dần.
  const ranked = sortBranches(filtered, sortBy, sortBy === 'occupancy' ? 1 : -1);
  const emptyMessage = loading ? 'Đang tải báo cáo…' : query ? 'Không tìm thấy cơ sở phù hợp.' : 'Chưa có dữ liệu cơ sở.';
  return <article className="executive-panel">
    <PanelHeading title={selectedBranch ? 'Kết quả kinh doanh cơ sở' : 'So sánh hiệu quả các cơ sở'}
      description={`Đơn vị tiền tệ: ₫ · Lượt đặt và lấp đầy theo ${operationsLabel}`}>
      <div className="executive-table-filters">
        <input className="executive-field" aria-label="Tìm cơ sở" placeholder="Tìm tên hoặc mã cơ sở" type="search" value={search} onChange={(event) => setSearch(event.target.value)} />
        <select className="executive-field" aria-label="Sắp xếp cơ sở" value={sortBy} onChange={(event) => setSortBy(event.target.value)}>
          <option value="revenue">Doanh thu cao nhất</option>
          <option value="profit">Lợi nhuận cao nhất</option>
          <option value="margin">Biên lợi nhuận cao nhất</option>
          <option value="occupancy">Lấp đầy thấp nhất</option>
        </select>
      </div>
    </PanelHeading>
    <div className="executive-table-scroll" role="region" aria-label="Bảng kết quả kinh doanh" tabIndex={0}>
      <PaginatedTable pageSize={5} resetKey={`${search}:${sortBy}`} paginationLabel="Phân trang cơ sở" className="executive-ranking-table">
        <thead><tr><th scope="col">Cơ sở</th><th scope="col">Doanh thu</th><th scope="col">Chi phí</th><th scope="col">Lợi nhuận</th>
          <th scope="col">Biên LN</th><th scope="col">Lấp đầy</th><th scope="col">Lượt đặt không hủy</th><th scope="col">Trạng thái</th></tr></thead>
        <tbody>{ranked.length ? ranked.map((row) => <tr key={row.id}>
          <th scope="row"><button type="button" className="executive-link executive-branch-name" disabled={selectedBranch === row.id}
            onClick={() => onSelect(row.id)}>{row.name}<small>{row.code}</small></button></th>
          <td>{money(row.revenue)}</td><td>{money(row.cost)}</td><td className={row.profit < 0 ? 'is-negative' : ''}>{money(row.profit)}</td>
          <td>{percent(row.margin)}</td><td>{percent(row.occupancy)}</td><td>{formatCount(row.bookings)}</td>
          <td><span className={`executive-status${row.status === 'ACTIVE' ? '' : ' is-paused'}`}>{row.status === 'ACTIVE' ? 'Hoạt động' : 'Tạm ngừng'}</span></td>
        </tr>) : <tr><td className="executive-empty-cell" colSpan={8}>{emptyMessage}</td></tr>}</tbody>
      </PaginatedTable>
    </div>
  </article>;
}

export default function ExecutiveDashboard({ user, onNavigate, onAlertNavigate }) {
  const [periodType, setPeriodType] = useState('MONTH');
  const [periodValue, setPeriodValue] = useState(() => initialPeriodValue('MONTH'));
  const [branchId, setBranchId] = useState('');
  const [branchOptions, setBranchOptions] = useState([]);
  const [rankMetric, setRankMetric] = useState('revenue');
  const [reportState, setReportState] = useState(null);
  const [mixState, setMixState] = useState(null);
  const [exporting, setExporting] = useState(false);
  const [exportError, setExportError] = useState('');
  const queryKey = staleKey('executive-business-columns-v2', periodType, periodValue, branchId);
  const overview = reportState?.key === queryKey ? reportState.data : null;
  const loading = reportState?.key !== queryKey;
  const mix = mixState?.key === queryKey ? mixState : null;
  const selectedBranch = branchOptions.find((branch) => String(branch.id) === branchId);
  const scopeLabel = selectedBranch?.name || overview?.scopeLabel || 'Toàn chuỗi';
  const { from, to } = periodRange(periodType, periodValue);
  const today = vietnamToday();
  // Lượt đặt/lấp đầy/phân tích phòng luôn dùng cả tháng vận hành: ngày/tháng lấy tháng chứa from;
  // xem năm nay lấy tháng hiện tại, xem năm cũ lấy tháng 12, không cộng toàn năm cho các chỉ tiêu này.
  const operationsMonth = periodType === 'YEAR'
    ? `${periodValue}-${periodValue === today.slice(0, 4) ? today.slice(5, 7) : '12'}`
    : from.slice(0, 7);
  const operationsLabel = periodDescription('MONTH', operationsMonth);

  useEffect(() => {
    let active = true;
    const params = overviewParams(periodType, periodValue, branchId);
    const scope = branchId ? { branchId } : {};
    const apply = ([reportResult, financeResult, overviewResult]) => {
      if (reportResult.status === 'rejected' || overviewResult.status === 'rejected') {
        const reason = overviewResult.status === 'rejected' ? overviewResult.reason : reportResult.reason;
        setReportState({ key: queryKey, error: reason?.response?.data?.detail || 'Không tải được báo cáo chuỗi.' });
        return;
      }
      const report = reportResult.value.data;
      const finance = overviewResult.value;
      const monthlyRows = new Map((report.results || emptyRows).map((row) => [String(row.id), row]));
      const options = finance.branchOptions || report.branches || emptyRows;
      if (!branchId) setBranchOptions(options);
      const scopeLabel = options.find((row) => String(row.id) === branchId)?.name || monthlyRows.get(branchId)?.name || 'Toàn chuỗi';
      // Ghép theo ID cơ sở: doanh thu/chi phí/lợi nhuận/biên lấy từ báo cáo tài chính theo kỳ đã chọn;
      // occupancy/bookings lấy từ báo cáo tháng vận hành, không lấy trung bình hoặc tính lại tại giao diện.
      const rows = (finance.branches || emptyRows).map((row) => ({
        ...row, id: String(row.id), cost: row.expenses,
        occupancy: monthlyRows.get(String(row.id))?.occupancyRate,
        bookings: monthlyRows.get(String(row.id))?.bookingCount,
      }));
      // Số đề nghị chờ duyệt = số bản ghi API hiện tại thỏa trạng thái chờ và cơ sở đang chọn.
      // Không giới hạn theo ngày/tháng/năm báo cáo; số tiền mỗi dòng dùng nguyên amount của đề nghị.
      const approvals = financeResult.status === 'fulfilled' ? (financeResult.value.data || emptyRows)
        .filter((row) => pendingStatuses.includes(row.status) && (!branchId || String(row.branch_id) === branchId)) : emptyRows;
      const warnings = [...financialWarnings(finance, periodType, periodValue, scopeLabel, branchId), ...(report.warnings || emptyRows)];
      setReportState({ key: queryKey, data: {
        ...finance, scopeLabel, rows, warnings, approvals,
        approvalsAvailable: financeResult.status === 'fulfilled',
        occupancy: report.totals?.occupancyRate, bookings: report.totals?.bookingCount,
        ...chartOperatingTotals(report, finance, periodType, operationsMonth, params),
        hourlyOccupancy: report.hourlyOccupancy, roomTypePerformance: report.roomTypePerformance,
      } });
    };
    const cached = readStale(queryKey);
    if (cached) apply(cached);
    // Biểu đồ nhận số liệu vận hành đúng kỳ; các bảng vận hành vẫn dùng tháng đang xem.
    Promise.allSettled([
      api.get('/head-office/dashboard', { params: { month: operationsMonth, period: periodType, from: params.from, to: params.to, ...scope } }),
      api.get('/head-office/finance/requests/pending'),
      financeApi.financialOverview(params),
    ]).then((results) => {
      if (!active) return;
      if (results.every((result) => result.status === 'fulfilled')) writeStale(queryKey, results);
      apply(results);
    });
    return () => { active = false; };
  }, [periodType, periodValue, operationsMonth, branchId, queryKey]);

  useEffect(() => {
    const controller = new AbortController();
    const cacheKey = staleKey('executive-revenue-mix', queryKey);
    const cached = readStale(cacheKey);
    if (cached) setMixState({ key: queryKey, rows: cached });
    api.get('/head-office/dashboard/revenue-mix', {
      params: { from, to, ...(branchId ? { branchId } : {}) }, signal: controller.signal,
    }).then(({ data }) => {
      const rows = data.revenueMix || emptyRows;
      if (!controller.signal.aborted) {
        writeStale(cacheKey, rows);
        setMixState({ key: queryKey, rows });
      }
    }).catch(() => {
      if (!controller.signal.aborted && !cached) setMixState({ key: queryKey, error: true });
    });
    return () => controller.abort();
  }, [from, to, branchId, queryKey]);

  function drillDown(id) {
    setBranchId(id);
    const title = document.getElementById('executive-title');
    title?.focus({ preventScroll: true });
    title?.scrollIntoView({ block: 'start' });
  }

  async function exportCsv() {
    setExportError('');
    setExporting(true);
    try {
      const blob = await financeApi.exportFinancialOverview({ ...overviewParams(periodType, periodValue, branchId), format: 'csv' });
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = `gcmb-financial-overview-${from}-${to}.csv`;
      link.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch {
      setExportError('Không xuất được báo cáo CSV. Vui lòng thử lại.');
    } finally {
      setExporting(false);
    }
  }

  const totals = overview?.totals || {};
  const comparison = { periodType, from: overview?.comparisonFrom, to: overview?.comparisonTo };
  const rows = overview?.rows || emptyRows;
  const warnings = overview?.warnings || emptyRows;
  const approvals = overview?.approvals || emptyRows;
  const noReportMessage = loading ? 'Đang tải báo cáo…' : 'Chưa có dữ liệu báo cáo.';

  return <section className="manager-content executive-dashboard" aria-labelledby="executive-title">
    <header className="executive-heading">
      <div><h1 id="executive-title" tabIndex={-1}>{branchId ? scopeLabel : 'Tổng quan toàn chuỗi'}</h1>
        <p>Hiệu suất kinh doanh, công suất phòng và các việc cần xử lý.</p></div>
    </header>
    <div className="executive-panel executive-filters">
      <label className="executive-compact-filter executive-scope">
        <span>Phạm vi báo cáo</span>
        <select value={branchId} onChange={(event) => setBranchId(event.target.value)}>
          <option value="">Toàn chuỗi</option>
          {branchOptions.map((branch) => <option key={branch.id} value={branch.id}>{branch.name}</option>)}
        </select>
      </label>
      <PeriodControls id="tổng quan" type={periodType} value={periodValue} onTypeChange={setPeriodType} onValueChange={setPeriodValue} />
      <div className="executive-filter-actions">
        <button type="button" className="executive-button is-primary" disabled={loading || !overview || exporting} onClick={exportCsv}>
          <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M12 3v12m-4-4 4 4 4-4M4 16v4h16v-4" /></svg>
          {exporting ? 'Đang xuất CSV…' : 'Xuất CSV'}
        </button>
      </div>
      {overview?.comparisonFrom && <p className="executive-comparison-period">So với {formatDateLabel(overview.comparisonFrom)}
        {overview.comparisonFrom !== overview.comparisonTo && ` – ${formatDateLabel(overview.comparisonTo)}`}</p>}
    </div>
    <OperationalAlerts key={user?.id} accountId={user?.id} warnings={warnings} onAlertNavigate={onAlertNavigate} />
    {loading && <p role="status">Đang tải báo cáo…</p>}
    {(reportState?.key === queryKey && reportState.error) && <p role="alert">{reportState.error}</p>}
    {exportError && <p role="alert">{exportError}</p>}

    <div className="executive-kpis" aria-label="Chỉ số chính">
      <Metric label="Doanh thu vận hành" value={compactMoney(totals.revenue)} exactValue={money(totals.revenue)} comparison={overview && { ...comparison, change: overview.changes?.revenue }} />
      <Metric label="Chi phí vận hành" value={compactMoney(totals.expenses)} exactValue={money(totals.expenses)} comparison={overview && { ...comparison, change: overview.changes?.expenses, lowerIsBetter: true }} />
      <Metric label="Lợi nhuận vận hành" value={compactMoney(totals.profit)} exactValue={money(totals.profit)} negative={totals.profit < 0} comparison={overview && { ...comparison, change: overview.changes?.profit }} />
      <Metric label="Biên lợi nhuận" value={percent(totals.margin)} negative={totals.margin < 0} footnote="Lợi nhuận / doanh thu" />
      <Metric label="Tỷ lệ lấp đầy" value={percent(overview?.occupancy)} footnote={operationsLabel} />
      <Metric label="Lượt đặt không hủy" value={formatCount(overview?.bookings)} footnote={operationsLabel} />
    </div>

    <div className="executive-panel-grid">
      <ExecutiveBusinessChart overview={overview} emptyMessage={noReportMessage} />
      <PrioritiesPanel warnings={warnings} emptyMessage={overview ? 'Không có cảnh báo cần xử lý.' : noReportMessage} onAlertNavigate={onAlertNavigate} />
      <TopBranches rows={rows} metric={rankMetric} onMetricChange={setRankMetric} onSelect={drillDown} branchId={branchId}
        scopeLabel={rankMetric === 'occupancy' ? `${scopeLabel} · ${operationsLabel}` : scopeLabel}
        emptyMessage={overview ? 'Chưa có dữ liệu cho chỉ số này.' : noReportMessage} />
      <RevenueMix state={mix} />
    </div>

    <BranchTable key={branchId} rows={rows} loading={loading} operationsLabel={operationsLabel} onSelect={drillDown} selectedBranch={branchId} />

    <ExecutiveOperations hourly={overview?.hourlyOccupancy} roomTypes={overview?.roomTypePerformance}
      operationsLabel={operationsLabel} emptyMessage={overview ? 'Không có số liệu phân tích phòng trong báo cáo.' : noReportMessage} />

    <div className="executive-panel-grid">
      <CustomerSourcesChart headOffice className="executive-panel" />
      <article className="executive-panel">
        <PanelHeading title="Đề nghị chi chờ duyệt" description={scopeLabel}><span className="executive-count">{approvals.length} chờ duyệt</span></PanelHeading>
        {approvals.length ? <PaginatedList as="ul" pageSize={5} className="executive-approval-list" paginationLabel="Phân trang đề nghị chi">
          {approvals.map((item) => <li className="executive-approval-row" key={item.id}>
            <div><strong>{item.description || item.category_name || 'Đề nghị chi'}</strong><small>{item.branch_name || '—'}</small></div>
            <b>{money(item.amount)}</b>
            <button type="button" className="executive-link" onClick={onNavigate} aria-label={`Mở phê duyệt đề nghị ${item.id}`}>Xem đề nghị <span aria-hidden="true">→</span></button>
          </li>)}
        </PaginatedList> : <p className="executive-empty">{!overview ? noReportMessage : overview.approvalsAvailable ? 'Không có đề nghị chi chờ duyệt.' : 'Không tải được danh sách đề nghị chi.'}</p>}
      </article>
    </div>
  </section>;
}
