import { useId, useState } from 'react';
import { Bar, BarChart, CartesianGrid, LabelList, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { formatDateLabel } from '../../../shared/utils/dateLabel';

const numbers = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 });
const decimals = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 });
const money = (value) => value == null ? '—' : `${numbers.format(value)} ₫`;
const percent = (value) => value == null ? '—' : `${decimals.format(value)}%`;
const count = (value) => value == null ? '—' : `${numbers.format(value)} lượt`;
const shortMoney = (value) => value == null ? '—' : Math.abs(value) >= 1_000_000
  ? `${decimals.format(value / 1_000_000)} tr` : numbers.format(value);
const dateRange = (from, to) => !from || !to ? '—'
  : from === to ? formatDateLabel(from) : `${formatDateLabel(from)} – ${formatDateLabel(to)}`;

function MetricTick({ x, y, payload }) {
  return <text x={x} y={y + 12} textAnchor="middle" className="executive-business-tick">
    {payload.value.split('|').map((line, index) => <tspan x={x} dy={index ? 17 : 0} key={line}>{line}</tspan>)}
  </text>;
}

function MetricValueLabel({ x, y, width, height, value, format, index, comparisonRows }) {
  if (value == null) return null;
  // Hai cột âm cùng xuất phát từ mốc 0. Đặt nhãn kỳ trước cao hơn một dòng.
  const pairedLoss = value < 0 && comparisonRows?.[index]?.current < 0;
  const labelY = Number(y) + Math.min(0, Number(height)) - (pairedLoss ? 24 : 8);
  return <text x={Number(x) + Number(width) / 2} y={labelY} textAnchor="middle"
    className="executive-business-value">{format(value)}</text>;
}

function MetricTooltip({ active, payload, format, currentPeriod, previousPeriod }) {
  if (!active || !payload?.length) return null;
  return <div className="executive-tooltip">
    <strong>{payload[0].payload.label}</strong>
    {payload.map((entry) => <div key={entry.dataKey}>
      <span>{entry.dataKey === 'current' ? 'Kỳ đang chọn' : 'Kỳ trước'}<br />
        {entry.dataKey === 'current' ? currentPeriod : previousPeriod}</span>
      <b>{format(entry.value)}</b>
    </div>)}
  </div>;
}

function MetricColumns({ group, showComparison, currentPeriod, previousPeriod }) {
  return <div className={`executive-business-group executive-business-group--${group.key}`}>
    <h3>{group.title}</h3>
    <div className="executive-business-plot" role="group" aria-label={group.title}>
      <ResponsiveContainer width="100%" height="100%" minWidth={0}>
        <BarChart data={group.rows} margin={{ top: 38, right: 12, left: 0, bottom: 0 }} barGap={6} barCategoryGap="24%" accessibilityLayer>
          <CartesianGrid vertical={false} stroke="var(--ed-line)" strokeDasharray="3 5" />
          <XAxis dataKey="axisLabel" tick={<MetricTick />} interval={0} height={56} tickLine={false} axisLine={false} />
          <YAxis tickFormatter={group.axisFormat} allowDecimals={group.key !== 'bookings'}
            domain={[(minimum) => Math.min(0, minimum), (maximum) => Math.max(group.minimumMax, maximum)]}
            tickLine={false} axisLine={false} width={46} tick={{ fill: 'var(--ed-copy)', fontSize: 12 }} />
          <ReferenceLine y={0} stroke="var(--ed-copy)" />
          <Tooltip cursor={{ fill: 'var(--ed-canvas)' }} content={<MetricTooltip format={group.format} currentPeriod={currentPeriod} previousPeriod={previousPeriod} />} />
          <Bar dataKey="current" name="Kỳ đang chọn" fill="var(--ed-primary)" maxBarSize={42} isAnimationActive={false}>
            <LabelList dataKey="current" content={<MetricValueLabel format={group.shortFormat} />} />
          </Bar>
          {showComparison && <Bar dataKey="previous" name="Kỳ trước" fill="var(--ed-comparison-soft)" stroke="var(--ed-comparison)"
            strokeWidth={1.5} strokeDasharray="4 2" maxBarSize={42} isAnimationActive={false}>
            <LabelList dataKey="previous" content={<MetricValueLabel format={group.shortFormat} comparisonRows={group.rows} />} />
          </Bar>}
        </BarChart>
      </ResponsiveContainer>
    </div>
  </div>;
}

export default function ExecutiveBusinessChart({ overview, emptyMessage }) {
  const [showComparison, setShowComparison] = useState(false);
  const id = useId();
  const current = overview?.totals || {};
  const previous = overview?.comparisonTotals || {};
  const operations = overview?.periodTotals || {};
  const priorOperations = overview?.comparisonPeriodTotals || {};
  const missingOperatingData = operations.bookingCount == null || (showComparison && priorOperations.bookingCount == null);
  const currentPeriod = dateRange(overview?.from, overview?.to);
  const previousPeriod = dateRange(overview?.comparisonFrom, overview?.comparisonTo);
  const metric = (label, axisLabel, currentValue, previousValue) => ({ label, axisLabel, current: currentValue, previous: previousValue });
  // Each unit has its own axis; only values with the same unit share a scale.
  const groups = [
    { key: 'finance', title: 'Tài chính · triệu ₫', format: money, shortFormat: shortMoney,
      axisFormat: (value) => decimals.format(value / 1_000_000), minimumMax: 1,
      rows: [metric('Doanh thu vận hành', 'Doanh thu|vận hành', current.revenue, previous.revenue),
        metric('Chi phí vận hành', 'Chi phí|vận hành', current.expenses, previous.expenses),
        metric('Lợi nhuận vận hành', 'Lợi nhuận|vận hành', current.profit, previous.profit)] },
    { key: 'rates', title: 'Tỷ lệ · %', format: percent, shortFormat: percent,
      axisFormat: (value) => decimals.format(value), minimumMax: 100,
      rows: [metric('Biên lợi nhuận', 'Biên|lợi nhuận', current.margin, previous.margin),
        metric('Tỷ lệ lấp đầy', 'Tỷ lệ|lấp đầy', operations.occupancyRate, priorOperations.occupancyRate)] },
    { key: 'bookings', title: 'Lượt đặt', format: count, shortFormat: (value) => value == null ? '—' : numbers.format(value),
      axisFormat: (value) => numbers.format(value), minimumMax: 1,
      rows: [metric('Lượt đặt không hủy', 'Lượt đặt|không hủy', operations.bookingCount, priorOperations.bookingCount)] },
  ];
  return <article className="executive-panel executive-panel--business" aria-labelledby={`${id}-title`}>
    <header className="executive-panel-heading">
      <h2 id={`${id}-title`}>Xu hướng kinh doanh</h2>
      <button type="button" className={`executive-button executive-business-toggle${showComparison ? ' is-selected' : ''}`}
        aria-pressed={showComparison} aria-controls={`${id}-chart`} disabled={!overview}
        onClick={() => setShowComparison((visible) => !visible)}>
        <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" strokeWidth="1.8" aria-hidden="true">
          <path d="M4 7h15m-4-4 4 4-4 4M20 17H5m4-4-4 4 4 4" />
        </svg>So với kỳ trước
      </button>
    </header>
    {overview ? <>
      <div className="executive-business-legend">
        <span><i aria-hidden="true" />Kỳ đang chọn · {currentPeriod}</span>
        {showComparison && <span><i className="is-previous" aria-hidden="true" />Kỳ trước · {previousPeriod}</span>}
      </div>
      {missingOperatingData && <p className="executive-business-notice" role="status">
        Chưa có số liệu lượt đặt và tỷ lệ lấp đầy cho một hoặc nhiều kỳ đang xem.
      </p>}
      <p className="executive-business-note" id={`${id}-note`}>Mỗi nhóm dùng thang đo riêng theo đơn vị; đối chiếu chiều cao cột trong cùng nhóm.</p>
      <div className="executive-business-groups" id={`${id}-chart`} aria-describedby={`${id}-note`}>
        {groups.map((group) => <MetricColumns key={group.key} group={group} showComparison={showComparison}
          currentPeriod={currentPeriod} previousPeriod={previousPeriod} />)}
      </div>
      <details className="executive-business-details">
        <summary>Xem số liệu chi tiết</summary>
        <div className="executive-table-scroll" role="region" aria-label="Số liệu xu hướng kinh doanh" tabIndex={0}>
          <table className="executive-ranking-table executive-business-table">
            <caption>6 chỉ số kinh doanh · {currentPeriod}{showComparison ? ` · So với ${previousPeriod}` : ''}</caption>
            <thead><tr><th scope="col">Chỉ số</th><th scope="col">Kỳ đang chọn</th>{showComparison && <th scope="col">Kỳ trước</th>}</tr></thead>
            <tbody>{groups.flatMap((group) => group.rows.map((row) => <tr key={row.label}>
              <th scope="row">{row.label}</th><td>{group.format(row.current)}</td>{showComparison && <td>{group.format(row.previous)}</td>}
            </tr>))}</tbody>
          </table>
        </div>
      </details>
    </> : <p className="executive-empty">{emptyMessage}</p>}
  </article>;
}
