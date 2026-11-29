import { useEffect, useId, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { Button, FormField, Textarea } from '../../../shared/components/Controls';
import { Modal } from '../../../shared/components/Overlays';
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import IncidentDateInput, { incidentDateIso } from './IncidentDateInput';
import './incident-action-dialog.css';

export default function IncidentActionDialog({ action, incident, statusLabel, busy, error, onClose, onSave }) {
  const formId = useId();
  const noteRef = useRef(null);
  const [noteError, setNoteError] = useState('');
  const closing = action === 'close';
  const title = closing ? 'Đóng sự cố' : 'Bắt đầu xử lý';
  const submitLabel = closing ? 'Xác nhận đóng' : 'Bắt đầu xử lý';
  const noteRequired = closing ? 'Vui lòng nhập ghi chú đóng sự cố.' : 'Vui lòng nhập ghi chú bắt đầu xử lý.';

  useEffect(() => {
    const note = noteRef.current;
    if (!action || !note) return;
    note.focus({ preventScroll: true });
    note.scrollIntoView({ block: 'nearest' });
  }, [action]);

  function dismiss() {
    setNoteError('');
    onClose();
  }

  function showNoteError() {
    setNoteError(noteRequired);
    noteRef.current?.focus();
  }

  function submit(event) {
    event.preventDefault();
    if (busy) return;

    const fields = new FormData(event.currentTarget);
    const note = fields.get('note').trim();
    if (!note) {
      showNoteError();
      return;
    }
    onSave(note, incidentDateIso(fields.get('expectedCompletionOn')));
  }

  return createPortal(
    <Modal
      open={Boolean(action && incident)}
      title={title}
      className="ei-action-dialog"
      closeLabel="Đóng hộp thoại"
      closeDisabled={busy}
      onClose={dismiss}
      footer={(
        <>
          <Button variant="secondary" disabled={busy} onClick={dismiss}>Hủy</Button>
          <Button type="submit" form={formId} variant={closing ? 'danger' : 'primary'} loading={busy}>
            {busy ? closing ? 'Đang đóng…' : 'Đang lưu…' : submitLabel}
          </Button>
        </>
      )}
    >
      {action && incident && (
        <form id={formId} className="ei-action-form" onSubmit={submit}>
          <div className="ei-action-context">
            <div>
              <span>Mã sự cố {incident.id.slice(0, 8).toUpperCase()}</span>
              <strong>{incident.assetName}</strong>
            </div>
            <span className={`ei-status ${incident.status.toLowerCase()}`}>{statusLabel}</span>
          </div>
          {closing && (
            <p className="ei-action-confirmation">
              Sự cố sẽ chuyển sang <strong>Đã đóng</strong>. Ghi chú được lưu trong lịch sử xử lý.
            </p>
          )}
          <FormField label={closing ? 'Ghi chú đóng sự cố' : 'Ghi chú bắt đầu xử lý'} error={noteError} required>
            <Textarea
              ref={noteRef}
              name="note"
              rows={4}
              disabled={busy}
              placeholder={closing ? 'Tóm tắt kết quả hoặc lý do đóng sự cố…' : 'Mô tả công việc sẽ thực hiện…'}
              onChange={() => setNoteError('')}
              onInvalid={(event) => {
                event.preventDefault();
                showNoteError();
              }}
            />
          </FormField>
          {!closing && (
            <FormField label="Ngày dự kiến hoàn tất" hint="Có thể để trống nếu chưa xác định được lịch.">
              <IncidentDateInput name="expectedCompletionOn" defaultValue={formatDateLabel(incident.expectedCompletionOn, '')} disabled={busy} />
            </FormField>
          )}
          {error && <p className="ei-error ei-action-error" role="alert">{error}</p>}
        </form>
      )}
    </Modal>,
    document.body,
  );
}
