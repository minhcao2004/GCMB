import AttachmentInput from '../../../shared/components/AttachmentInput';
import { useState } from 'react';
import { Button, FormField, Input, Select, Textarea } from '../../../shared/components/Controls';
import MoneyInput from '../../../shared/components/MoneyInput';
import { incidentToday } from './IncidentDateInput';

const documentTypes = 'image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf';

export default function IncidentRepairForm({ incident, editing, busy, error, onSave, onClose }) {
  const [actualCost, setActualCost] = useState(() => String(incident.actualCost ?? ''));
  const condition = incident.assetCondition === 'BROKEN' ? 'REPAIRING' : incident.assetCondition;

  function submit(event) {
    event.preventDefault();
    const fields = new FormData(event.currentTarget);
    const invoice = fields.get('invoice');
    const transferProof = fields.get('transferProof');
    onSave({
      vendorName: fields.get('vendorName').trim(),
      completedOn: fields.get('completedOn'),
      actualCost: String(actualCost),
      assetCondition: fields.get('assetCondition'),
      outcome: fields.get('outcome').trim(),
    }, invoice?.name ? invoice : null, transferProof?.name ? transferProof : null);
  }

  return <form onSubmit={submit}>
    <div className="ei-assessment-fields">
      <FormField label="Đơn vị sửa chữa" required>
        <Input name="vendorName" maxLength={200} disabled={busy} defaultValue={(editing ? incident.vendorName : incident.serviceProvider) || ''} />
      </FormField>
      <FormField label="Ngày hoàn tất" required>
        <Input name="completedOn" type="date" max={incidentToday()} disabled={busy} defaultValue={incident.completedOn || ''} />
      </FormField>
      <FormField label="Chi phí thực tế (₫)" required>
        <MoneyInput className="gcmb-ui-control" value={actualCost} onValueChange={setActualCost} disabled={busy} />
      </FormField>
      <FormField label="Tình trạng thiết bị" required>
        <Select name="assetCondition" disabled={busy} defaultValue={['IN_USE','REPAIRING'].includes(condition) ? condition : ''}>
          <option value="">Chọn tình trạng</option>
          <option value="IN_USE">Sẵn sàng sử dụng</option>
          <option value="REPAIRING">Cần sửa tiếp</option>
        </Select>
      </FormField>
      <FormField className="ei-assessment-note" label="Kết quả sửa chữa" required>
        <Textarea name="outcome" rows={3} disabled={busy} defaultValue={incident.outcome || ''} />
      </FormField>
      <FormField label="Hóa đơn sửa chữa" hint={editing && incident.hasInvoice ? 'Để trống để giữ hóa đơn hiện tại.' : 'Ảnh hoặc PDF, tối đa 20 MB.'} required={!editing || !incident.hasInvoice}>
        <AttachmentInput name="invoice" accept={documentTypes} disabled={busy} />
      </FormField>
      <FormField label="Chứng từ chuyển khoản" hint={editing && incident.hasTransferProof ? 'Để trống để giữ chứng từ hiện tại.' : 'Ảnh hoặc PDF, tối đa 20 MB.'} required={!editing || !incident.hasTransferProof}>
        <AttachmentInput name="transferProof" accept={documentTypes} disabled={busy} />
      </FormField>
    </div>
    {error && <p className="ei-error" role="alert">{error}</p>}
    <div className="ei-assessment-actions">
      <Button variant="secondary" disabled={busy} onClick={onClose}>Hủy</Button>
      <Button type="submit" loading={busy}>{busy ? 'Đang lưu…' : editing ? 'Lưu thay đổi' : 'Lưu kết quả'}</Button>
    </div>
  </form>;
}
