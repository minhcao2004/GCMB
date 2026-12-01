/**
 * Author: HuyDV
 * Created: 27/10/2026
 * Description: Điều hướng UC-83..89 trong mục Ca làm & chấm công của quản lý cơ sở.
 */
import { useState } from 'react';
import ShiftSchedulePage from './ShiftSchedulePage';
import AttendancePage from './AttendancePage';
import BranchPayrollPage from './BranchPayrollPage';
import '../styles/attendance.css';

export default function WorkforcePage(props) {
  const [tab, setTab] = useState('schedule');
  const [dailyTarget, setDailyTarget] = useState(null);
  const employee = tab === 'daily' && dailyTarget?.branch === props.branchScope
    ? dailyTarget?.employee : null;

  return (
    <div className="workforce-page">
      <nav className="workforce-tabs" aria-label="Ca làm và chấm công">
        {[
          ['schedule', 'Lịch ca tuần'],
          ['daily', 'Chấm công ngày / ca'],
          ['month', 'Bảng công và lương tháng'],
          ['payroll', 'Đơn giá giờ'],
        ].map(([key, label]) => (
          <button
            key={key}
            type="button"
            aria-current={tab === key ? 'page' : undefined}
            onClick={() => {
              if (key === 'daily' && tab !== 'daily') {
                setDailyTarget((current) => current && { ...current, employee: null });
              }
              setTab(key);
            }}
          >
            {label}
          </button>
        ))}
      </nav>
      {tab === 'schedule' ? (
        <ShiftSchedulePage {...props} />
      ) : tab === 'payroll' ? (
        <BranchPayrollPage {...props} key={props.branchScope} />
      ) : (
        <AttendancePage
          {...props}
          key={tab}
          view={tab}
          initialDate={dailyTarget?.date}
          dailyEmployee={employee}
          onClearDailyEmployee={() => setDailyTarget((current) => current && { ...current, employee: null })}
          onDaily={(date, person) => {
            setDailyTarget({ date, employee: person, branch: props.branchScope });
            setTab('daily');
          }}
        />
      )}
    </div>
  );
}
