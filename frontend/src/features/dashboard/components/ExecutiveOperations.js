const days = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];
const blockHours = 3;
const hours = Array.from({ length: 24 / blockHours }, (_, index) => index * blockHours);
const count = new Intl.NumberFormat('vi-VN');
const money = (value) => `${count.format(value)} ₫`;
const hourLabel = (hour) => String(hour).padStart(2, '0');

function OccupancyHeatmap({ hourly, operationsLabel, emptyMessage }) {
  const slots = new Map();
  for (const row of hourly || []) {
    // Gom cả ngày thành 8 khung 3 giờ, bắt đầu từ 00:00.
    // Giá trị ô = tổng occupied_room_hours của cùng thứ và khung, cộng qua mọi tuần trong tháng.
    const start = Math.floor(row.hour / blockHours) * blockHours;
    const key = `${row.weekday}-${start}`;
    slots.set(key, (slots.get(key) || 0) + Number(row.occupied_room_hours));
  }
  const max = Math.max(1, ...slots.values());
  return <article className="executive-panel">
    <header className="executive-panel-heading"><div><h2>Công suất phòng theo khung giờ</h2>
      <p>Lượt phòng có khách trong từng giờ, cộng theo thứ · {operationsLabel}</p></div></header>
    {slots.size ? <>
      <div className="executive-heat-scroll" role="region" aria-label="Lượt sử dụng phòng theo khung giờ" tabIndex={0}>
        <table className="executive-heat">
          <thead><tr><th scope="col">Giờ</th>{days.map((day) => <th scope="col" key={day}>{day}</th>)}</tr></thead>
          <tbody>{hours.map((hour) => <tr key={hour}><th scope="row">{hourLabel(hour)}–{hourLabel(hour + blockHours)}h</th>
            {days.map((day, dayIndex) => {
              const value = slots.get(`${dayIndex + 1}-${hour}`) || 0;
              // Mức màu = ceil(giá trị ô / MAX(1, giá trị ô lớn nhất) * 4), nhận mức 0..4.
              const intensity = Math.ceil(value / max * 4);
              return <td key={day} data-level={intensity}>{count.format(value)}</td>;
            })}
          </tr>)}</tbody>
        </table>
      </div>
      <div className="executive-heat-legend"><span>Ít</span>{[0, 1, 2, 3, 4].map((level) => <i key={level} data-level={level} aria-hidden="true" />)}<span>Nhiều</span></div>
    </> : <p className="executive-empty">{hourly ? 'Chưa ghi nhận lượt sử dụng phòng.' : emptyMessage}</p>}
  </article>;
}

function RoomPerformance({ roomTypes, operationsLabel, emptyMessage }) {
  // Tiền/lượt lấy từ roomTypePerformanceQuery(); chiều dài thanh (%) = MAX(0, tiền loại phòng)
  // / MAX(1, doanh thu cao nhất của các loại phòng) * 100, không phải tỷ trọng trên tổng tiền phòng.
  const max = Math.max(1, ...(roomTypes || []).map((row) => Number(row.revenue)));
  return <article className="executive-panel">
    <header className="executive-panel-heading"><div><h2>Hiệu quả theo loại phòng</h2>
      <p>Tiền phòng trên hóa đơn đã thanh toán · {operationsLabel}</p></div></header>
    {roomTypes?.length ? <ul className="executive-bar-list executive-room-list" aria-label="Doanh thu theo loại phòng" tabIndex={0}>
      {roomTypes.map((row) => <li key={row.name}><span>{row.name}<small>{count.format(row.count)} lượt phòng</small></span>
        <span className="executive-track" aria-hidden="true"><i style={{ width: `${Math.max(0, row.revenue) / max * 100}%` }} /></span>
        <strong>{money(row.revenue)}</strong>
      </li>)}
    </ul> : <p className="executive-empty">{roomTypes ? 'Chưa có dữ liệu loại phòng trong tháng.' : emptyMessage}</p>}
  </article>;
}

export default function ExecutiveOperations({ hourly, roomTypes, operationsLabel, emptyMessage }) {
  return <div className="executive-panel-grid">
    <OccupancyHeatmap hourly={hourly} operationsLabel={operationsLabel} emptyMessage={emptyMessage} />
    <RoomPerformance roomTypes={roomTypes} operationsLabel={operationsLabel} emptyMessage={emptyMessage} />
  </div>;
}
