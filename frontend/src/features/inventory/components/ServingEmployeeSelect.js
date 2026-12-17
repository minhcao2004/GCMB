import './serving-employees.css';

const isReadyEmployee = (employee) => employee.serviceStatus === 'READY';
const isBusyEmployee = (employee) => employee.serviceStatus === 'BUSY';
const isAssignableEmployee = (employee) => isReadyEmployee(employee) || isBusyEmployee(employee);
export const canAssignEmployee = (employees, id) => employees.some((employee) => employee.id === id && isAssignableEmployee(employee));
export const preferredServingEmployee = (employees) => employees.find(isReadyEmployee) ?? employees.find(isBusyEmployee);
export const employeeServiceLabel = (employee) => isReadyEmployee(employee) ? 'Sẵn sàng'
  : isBusyEmployee(employee) ? `Đang phục vụ (${employee.activeOrderCount} order)` : 'Chưa xác định';
const servingRooms = (employee) => employee?.servingRoomCodes?.join(', ') || '';

export default function ServingEmployeeSelect({ employees, value, onChange, disabled, error, label = 'Nhân viên phụ trách', className = '' }) {
  const hasAssignableEmployee = employees.some(isAssignableEmployee);
  const selectedRooms = servingRooms(employees.find((employee) => employee.id === value));
  return <label className={`serving-employee-select ${className}`}>
    <span>{label}</span>
    <select required value={value || ''} onChange={(event) => onChange(event.target.value)} disabled={disabled || Boolean(error) || !hasAssignableEmployee}>
      <option value="">Chọn nhân viên trong ca</option>
      {employees.map((employee) => {
        const rooms = servingRooms(employee);
        return <option key={employee.id} value={employee.id} disabled={!isAssignableEmployee(employee)}>
          {employee.fullName} — {employeeServiceLabel(employee)}{rooms && ` · Phòng ${rooms}`}
        </option>;
      })}
    </select>
    {!error && selectedRooms && <small>Đang phục vụ tại phòng {selectedRooms}</small>}
    {error && <small role="alert">{error}</small>}
    {!error && !hasAssignableEmployee && <small>{employees.length === 0 ? 'Chưa có nhân viên đủ điều kiện trong ca hiện tại.'
      : 'Chưa xác định được trạng thái nhân viên. Vui lòng tải lại trước khi phân công.'}</small>}
    {!error && value && !canAssignEmployee(employees, value) && hasAssignableEmployee && <small className="serving-employee-warning">Nhân viên đã chọn không còn trong danh sách phân công. Vui lòng chọn người khác.</small>}
  </label>;
}

export function ServingEmployeeAvailability({ employees, error }) {
  const ready = employees.filter(isReadyEmployee).length;
  return <section className="serving-team" aria-label="Trạng thái nhân viên phục vụ">
    <div className="serving-team-heading"><h2>Nhân viên phục vụ trong ca</h2>
      {!error && <p role="status" aria-atomic="true">{ready} sẵn sàng · {employees.filter(isBusyEmployee).length} đang phục vụ</p>}</div>
    {error ? <p role="alert">{error}</p> : employees.length === 0 ? <p>Chưa có nhân viên đủ điều kiện trong ca hiện tại tại cơ sở này.</p>
      : <ul>{employees.map((employee) => {
        const rooms = servingRooms(employee);
        return <li key={employee.id}>
          <strong>{employee.fullName}</strong>
          <span className={`serving-employee-status ${isReadyEmployee(employee) ? 'is-ready' : 'is-busy'}`}>{employeeServiceLabel(employee)}</span>
          {rooms && <small className="serving-employee-rooms">Phòng {rooms}</small>}
        </li>;
      })}</ul>}
    <p className="serving-team-help">Nhân viên trong ca có thể nhận thêm order khi đang phục vụ.</p>
  </section>;
}
