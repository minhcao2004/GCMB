import './serving-employees.css';

export const isReadyEmployee = (employee) => employee?.serviceStatus === 'READY' && employee.activeOrderCount === 0;
export const canAssignEmployee = (employees, id) => employees.some((employee) => employee.id === id && isReadyEmployee(employee));
export const employeeServiceLabel = (employee) => isReadyEmployee(employee) ? 'Sẵn sàng'
  : employee.serviceStatus === 'BUSY' ? `Đang phục vụ (${employee.activeOrderCount} order)` : 'Chưa xác định';

export default function ServingEmployeeSelect({ employees, value, onChange, disabled, error, label = 'Nhân viên phụ trách', className = '' }) {
  const readyCount = employees.filter(isReadyEmployee).length;
  const unknown = employees.some((employee) => !['READY', 'BUSY'].includes(employee.serviceStatus));
  return <label className={`serving-employee-select ${className}`}>
    <span>{label}</span>
    <select required value={value || ''} onChange={(event) => onChange(event.target.value)} disabled={disabled || Boolean(error) || readyCount === 0}>
      <option value="">Chọn nhân viên sẵn sàng</option>
      {employees.map((employee) => <option key={employee.id} value={employee.id} disabled={!isReadyEmployee(employee)}>
        {employee.fullName} — {employeeServiceLabel(employee)}
      </option>)}
    </select>
    <small role={error ? 'alert' : undefined}>{error || (employees.length === 0 ? 'Chưa có nhân viên đủ điều kiện trong ca hiện tại.'
      : readyCount === 0 ? unknown ? 'Chưa xác định được trạng thái nhân viên. Vui lòng tải lại trước khi phân công.' : 'Tất cả nhân viên trong ca đang phục vụ. Có thể để order chờ và phân công sau.'
        : `${readyCount} nhân viên sẵn sàng trong ca. Trạng thái tự cập nhật khi nhận và hoàn tất order.`)}</small>
    {value && !canAssignEmployee(employees, value) && readyCount > 0 && <small className="serving-employee-warning">Nhân viên đã chọn không còn sẵn sàng. Vui lòng chọn người khác.</small>}
  </label>;
}

export function ServingEmployeeAvailability({ employees, error }) {
  const ready = employees.filter(isReadyEmployee).length;
  return <section className="serving-team" aria-label="Trạng thái nhân viên phục vụ">
    <div className="serving-team-heading"><h2>Nhân viên phục vụ trong ca</h2>
      {!error && <p role="status" aria-atomic="true">{ready} sẵn sàng · {employees.filter((employee) => employee.serviceStatus === 'BUSY').length} đang phục vụ</p>}</div>
    {error ? <p role="alert">{error}</p> : employees.length === 0 ? <p>Chưa có nhân viên đủ điều kiện trong ca hiện tại tại cơ sở này.</p>
      : <ul>{employees.map((employee) => <li key={employee.id}>
        <strong>{employee.fullName}</strong>
        <span className={`serving-employee-status ${isReadyEmployee(employee) ? 'is-ready' : 'is-busy'}`}>{employeeServiceLabel(employee)}</span>
      </li>)}</ul>}
    <p className="serving-team-help">Chỉ phân công cho nhân viên sẵn sàng. Sau khi đánh dấu order đã phục vụ, nhân viên tự trở lại sẵn sàng nếu không còn order đang xử lý.</p>
  </section>;
}
