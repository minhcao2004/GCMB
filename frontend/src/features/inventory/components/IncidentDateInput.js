import { Input } from '../../../shared/components/Controls';
import { formatDateLabel } from '../../../shared/utils/dateLabel';

export function incidentToday() {
  return incidentDateIso(formatDateLabel(new Date().toISOString()));
}

export function incidentDateIso(value) {
  const parts = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(value || '');
  if (!parts || parts[3] === '0000') return null;
  const [, day, month, year] = parts;
  const iso = `${year}-${month}-${day}`;
  return formatDateLabel(iso, '') ? iso : null;
}

export default function IncidentDateInput({ onDateChange, ...props }) {
  return <Input {...props} type="text" inputMode="numeric" placeholder="dd/mm/yyyy" onChange={(event) => {
    const input = event.currentTarget;
    const digits = input.value.replace(/\D/g, '').slice(0, 8);
    const display = [digits.slice(0, 2), digits.slice(2, 4), digits.slice(4)].filter(Boolean).join('/');
    input.value = display;
    input.setCustomValidity(display && !incidentDateIso(display) ? 'Vui lòng nhập ngày hợp lệ theo định dạng ngày/tháng/năm.' : '');
    onDateChange?.(display);
  }} />;
}
