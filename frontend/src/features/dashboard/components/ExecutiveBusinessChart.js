import { useId } from 'react';
import { Bar, BarChart, CartesianGrid, LabelList, Rectangle, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { formatDateLabel } from '../../../shared/utils/dateLabel';

const numbers = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 0 });
const compact = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 });
const decimals = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });
const money = (value) => value == null ? '—' : `${numbers.format(value)} ₫`;
const percent = (value) => value == null ? '—' : `${decimals.format(value)}%`;
const points = (value) => `${decimals.format(value)} điểm %`;
const dateRange = (from, to) => !from || !to ? '—'
  : from === to ? formatDateLabel(from) : `${formatDateLabel(from)} – ${formatDateLabel(to)}`;

function shortMoney(value) {
  const amount = Math.abs(value);
  if (amount >= 1_000_000_000) return `${compact.format(value / 1_000_000_000)} tỷ`;
  if (amount >= 1_000_000) return `${compact.format(value / 1_000_000)} tr`;
  if (amount >= 1_000) return `${compact.format(value / 1_000)} nghìn`;
  return money(value);
}

function MetricChange({ row, format }) {
  if (row.current == null || row.previous == null) return <span>—</span>;
  const difference = Number(row.current) - Number(row.previous);
  if (difference === 0) return <span>Không đổi</span>;

  const increased = difference > 0;
  const improved = row.lowerIsBetter ? !increased : increased;
  return <span className={improved ? 'is-favorable' : 'is-unfavorable'}>
    <span aria-hidden="true">{increased ? '↑' : '↓'}</span>
    <span className="executive-change-direction">{increased ? 'Tăng' : 'Giảm'}</span> {format(Math.abs(difference))}
  </span>;
}

// Recharts bỏ cột cao 0 trước khi tạo LabelList nếu không truyền shape.
const barShape = <Rectangle />;

function MetricValueLabel({ x, y, width, height, value, format, index, pairs, previous = false }) {
  if (value == null) return null;
  const row = pairs?.[index];
  const other = previous ? row?.current : row?.previous;
  // Nhãn âm nằm ở mốc 0. Khi hai nhãn sát nhau, nâng nhãn cao hơn lên một dòng.
  let labelY = Number(y) + Math.min(0, Number(height)) - 8;
  if (other != null) {
    const difference = Math.max(0, value) - Math.max(0, other);
    const pixelGap = value > 0 ? difference * Math.abs(height / value) : 0;
    if ((difference === 0 && previous) || (difference > 0 && pixelGap < 16)) labelY -= 16;
  }
  return <text x={Number(x) + Number(width) / 2} y={labelY} textAnchor="middle"
    className={`executive-business-value${value < 0 ? ' is-negative' : ''}`}>{format(value)}</text>;
}

function MetricTooltip({ active, payload, format, currentPeriod, previousPeriod }) {
  if (!active || !payload?.length) return null;
  return <div className="executive-tooltip">
    <strong>{payload[0].payload.label}</strong>
    {payload.map((entry) => <div key={entry.dataKey}>
      <span>{entry.dataKey === 'current' ? 'Kỳ đang chọn' : 'Kỳ trước'}<br />
        {entry.dataKey === 'current' ? currentPeriod : previousPeriod}</span>
      <b className={entry.value < 0 ? 'is-negative' : undefined}>{format(entry.value)}</b>
    </div>)}
  </div>;
}

function MetricColumns({ group, currentPeriod, previousPeriod }) {
  // Neo tooltip của hai biểu đồ hẹp vào mép trong thẻ, kể cả khi chúng nằm cạnh nhau.
  const isFinance = group.key === 'finance';
  return <div className={`executive-business-group executive-business-group--${group.key}`}>
    <div className="executive-business-headings">
      {group.rows.map((row) => <div key={row.label}>
        <h3>{row.label}</h3>
        <div className="executive-business-change">
          <MetricChange row={row} format={group.changeFormat} />
        </div>
      </div>)}
    </div>
    <div className="executive-business-plot" role="group" aria-label={group.title}>
      <ResponsiveContainer width="100%" height="100%" minWidth={0}>
        <BarChart data={group.rows} margin={{ top: 40, right: 12, left: 0, bottom: 8 }} barGap={6} barCategoryGap="14%" accessibilityLayer>
          <CartesianGrid vertical={false} stroke="var(--ed-line)" strokeDasharray="3 5" />
          <XAxis dataKey="label" hide />
          <YAxis tickFormatter={group.shortFormat} allowDecimals={!isFinance}
            domain={([min, max]) => [Math.min(0, min), Math.max(max, min < 0 ? 0 : 1)]}
            tickLine={false} axisLine={false} width={56} tick={{ fill: 'var(--ed-copy)', fontSize: 12 }} />
          <ReferenceLine y={0} stroke="var(--ed-copy)" />
          <Tooltip filterNull={false} cursor={{ fill: 'var(--ed-canvas)' }}
            position={isFinance ? undefined : { x: 0 }}
            wrapperStyle={isFinance ? undefined : { width: '100%', display: 'flex', justifyContent: group.key === 'occupancy' ? 'flex-end' : 'flex-start' }}
            content={<MetricTooltip format={group.format} currentPeriod={currentPeriod} previousPeriod={previousPeriod} />} />
          <Bar dataKey="current" name="Kỳ đang chọn" shape={barShape} fill="var(--ed-primary)" maxBarSize={42} isAnimationActive={false}>
            <LabelList dataKey="current" content={<MetricValueLabel format={group.shortFormat} pairs={group.rows} />} />
          </Bar>
          <Bar dataKey="previous" name="Kỳ trước" shape={barShape} fill="var(--ed-comparison-soft)" stroke="var(--ed-comparison)"
            strokeWidth={1.5} strokeDasharray="4 2" maxBarSize={42} isAnimationActive={false}>
            <LabelList dataKey="previous" content={<MetricValueLabel format={group.shortFormat} pairs={group.rows} previous />} />
          </Bar>
        </BarChart>
      </ResponsiveContainer>
    </div>
  </div>;
}

export default function ExecutiveBusinessChart({ overview, emptyMessage }) {
  const id = useId();
  // BR-102–BR-105: dùng trực tiếp doanh thu, chi phí, lợi nhuận và biên của từng kỳ từ báo cáo tài chính.
  const current = overview?.totals || {};
  const previous = overview?.comparisonTotals || {};
  const operations = overview?.periodTotals || {};
  const priorOperations = overview?.comparisonPeriodTotals || {};
  const missingOccupancy = operations.occupancyRate == null || priorOperations.occupancyRate == null;
  const currentPeriod = dateRange(overview?.from, overview?.to);
  const previousPeriod = dateRange(overview?.comparisonFrom, overview?.comparisonTo);
  const groups = [
    {
      key: 'finance', title: 'Tài chính', format: money, changeFormat: shortMoney,
      shortFormat: (value) => shortMoney(value).replace(' nghìn', 'k'),
      rows: [
        { label: 'Doanh thu vận hành', current: current.revenue, previous: previous.revenue },
        { label: 'Chi phí vận hành', current: current.expenses, previous: previous.expenses, lowerIsBetter: true },
        { label: 'Lợi nhuận vận hành', current: current.profit, previous: previous.profit },
      ],
    },
    {
      key: 'margin', title: 'Biên lợi nhuận', format: percent, shortFormat: percent, changeFormat: points,
      rows: [{ label: 'Biên lợi nhuận', current: current.margin, previous: previous.margin }],
    },
    {
      key: 'occupancy', title: 'Tỷ lệ lấp đầy', format: percent, shortFormat: percent, changeFormat: points,
      rows: [{ label: 'Tỷ lệ lấp đầy', current: operations.occupancyRate, previous: priorOperations.occupancyRate }],
    },
  ];
  return <article className="executive-panel executive-panel--business" aria-labelledby={`${id}-title`}>
    <header className="executive-panel-heading">
      <h2 id={`${id}-title`}>So sánh hiệu quả kinh doanh</h2>
      {overview && <div className="executive-business-legend">
        <span><i aria-hidden="true" />Kỳ đang chọn · {currentPeriod}</span>
        <span><i className="is-previous" aria-hidden="true" />Kỳ trước · {previousPeriod}</span>
      </div>}
    </header>
    {overview ? <>
      {missingOccupancy && <p className="executive-business-notice" role="status">
        Chưa có số liệu tỷ lệ lấp đầy cho một hoặc cả hai kỳ.
      </p>}
      <p className="executive-business-note" id={`${id}-note`}>Ba chỉ số tài chính dùng chung thang đo. Mỗi chỉ số còn lại có thang đo riêng.</p>
      <div className="executive-business-groups" aria-describedby={`${id}-note`}>
        {groups.map((group) => <MetricColumns key={group.key} group={group}
          currentPeriod={currentPeriod} previousPeriod={previousPeriod} />)}
      </div>
      <details className="executive-business-details">
        <summary>Xem số liệu chi tiết</summary>
        <div className="executive-table-scroll" role="region" aria-label="Số liệu so sánh hiệu quả kinh doanh" tabIndex={0}>
          <table className="executive-ranking-table executive-business-table">
            <caption>5 chỉ số kinh doanh · {currentPeriod} · So với {previousPeriod}</caption>
            <thead><tr>
              <th scope="col">Chỉ số</th>
              <th scope="col">Kỳ đang chọn</th>
              <th scope="col">Kỳ trước</th>
              <th scope="col">Chênh lệch</th>
            </tr></thead>
            <tbody>{groups.flatMap((group) => group.rows.map((row) => <tr key={row.label}>
              <th scope="row">{row.label}</th>
              <td className={row.current < 0 ? 'is-negative' : undefined}>{group.format(row.current)}</td>
              <td className={row.previous < 0 ? 'is-negative' : undefined}>{group.format(row.previous)}</td>
              <td><MetricChange row={row} format={group.key === 'finance' ? money : group.changeFormat} /></td>
            </tr>))}</tbody>
          </table>
        </div>
      </details>
    </> : <p className="executive-empty">{emptyMessage}</p>}
  </article>;
}
