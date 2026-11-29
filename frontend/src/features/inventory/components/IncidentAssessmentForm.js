import { useEffect, useState } from 'react';
import { Button, FormField, Input, Select, Textarea } from '../../../shared/components/Controls';
import MoneyInput from '../../../shared/components/MoneyInput';
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import IncidentDateInput, { incidentDateIso } from './IncidentDateInput';
import { equipmentIncidentApi } from '../services/equipmentIncidentApi';

export default function IncidentAssessmentForm({ incident, busy, error, onSave }) {
  const [plan, setPlan] = useState(incident.handlingPlan || '');
  const [replacementAssetId, setReplacementAssetId] = useState(incident.replacementAssetId || '');
  const [estimatedCost, setEstimatedCost] = useState(incident.planningDetails?.estimatedCost ?? incident.estimatedCost ?? '');
  const [assets, setAssets] = useState(null);
  const [assetsError, setAssetsError] = useState(false);
  const [assetAttempt, setAssetAttempt] = useState(0);

  useEffect(() => {
    if (plan !== 'REPLACE') return undefined;
    let active = true;
    setAssets(null);
    setAssetsError(false);
    equipmentIncidentApi.assets('BRANCH_MANAGER').then((options) => {
      if (active) setAssets(options);
    }).catch(() => { if (active) setAssetsError(true); });
    return () => { active = false; };
  }, [plan, assetAttempt]);

  const replacement = plan === 'REPLACE' ? assets?.find((asset) => asset.id === replacementAssetId) : null;

  function submit(event) {
    event.preventDefault();
    const fields = event.currentTarget.elements;
    const note = fields.note;
    if (!note.value.trim()) {
      note.setCustomValidity('Vui lòng nhập nội dung đánh giá.');
      note.reportValidity();
      return;
    }
    onSave({
      plan,
      note: note.value.trim(),
      replacementAssetId: replacement?.id || null,
      planningDetails: {
        serviceProvider: fields.serviceProvider.value.trim() || null,
        expectedCompletionOn: incidentDateIso(fields.expectedCompletionOn.value),
        estimatedCost: estimatedCost === '' ? null : String(estimatedCost),
      },
    }, replacement);
  }

  return <form onSubmit={submit}>
      <div className="ei-assessment-fields">
        <FormField label="Phương án xử lý" required>
          <Select value={plan} disabled={busy} onChange={(event) => {
            setPlan(event.target.value);
            setReplacementAssetId('');
          }}>
            <option value="">Chọn phương án</option>
            <option value="REPAIR">Sửa chữa</option>
            <option value="REPLACE">Thay thế</option>
            <option value="NO_ACTION">Không cần xử lý</option>
          </Select>
        </FormField>
        <FormField label="Đơn vị sửa chữa/thay thế">
          <Input name="serviceProvider" maxLength={200} disabled={busy} defaultValue={incident.serviceProvider || ''} />
        </FormField>
        <FormField label="Ngày dự kiến hoàn thành">
          <IncidentDateInput name="expectedCompletionOn" disabled={busy} defaultValue={formatDateLabel(incident.expectedCompletionOn, '')} />
        </FormField>
        <FormField label="Chi phí dự kiến (₫)">
          <MoneyInput className="gcmb-ui-control" value={estimatedCost} onValueChange={setEstimatedCost} disabled={busy} />
        </FormField>
        {plan === 'REPLACE' && <div className="ei-assessment-replacement">
          <FormField label="Thiết bị thay thế" required>
            <Select value={replacementAssetId} disabled={busy || !assets?.length} onChange={(event) => setReplacementAssetId(event.target.value)}>
              <option value="">{assets ? assets.length ? 'Chọn thiết bị đã đăng ký' : 'Cơ sở chưa có thiết bị để chọn' : assetsError ? 'Chưa tải được thiết bị' : 'Đang tải thiết bị…'}</option>
              {assets?.map((asset) => <option key={asset.id} value={asset.id}>{asset.code} · {asset.name}</option>)}
            </Select>
          </FormField>
          {assetsError && <Button variant="secondary" size="sm" onClick={() => setAssetAttempt((attempt) => attempt + 1)}>Tải lại thiết bị</Button>}
        </div>}
        <FormField className="ei-assessment-note" label="Đánh giá và ghi chú" required>
          <Textarea name="note" rows={3} disabled={busy} defaultValue={incident.assessmentNote || ''}
            onChange={(event) => event.currentTarget.setCustomValidity('')} />
        </FormField>
      </div>
      {error && <p className="ei-error" role="alert">{error}</p>}
      <div className="ei-assessment-actions">
        <Button type="submit" loading={busy} disabled={plan === 'REPLACE' && !replacement}>{busy ? 'Đang lưu…' : 'Lưu đánh giá'}</Button>
      </div>
  </form>;
}
