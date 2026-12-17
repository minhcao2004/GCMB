import { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';
import apiClient, { apiAssetUrl } from '../../../api/client';
import { AttachmentImage, isImageAttachment } from '../../../shared/components/AttachmentInput';
import '../styles/finance.css';

function kindLabel(kind) {
  if (kind === 'INVOICE') return 'Hóa đơn';
  if (kind === 'PAYMENT_PROOF') return 'Chứng từ thanh toán';
  if (kind === 'TRANSFER_PROOF') return 'Chứng từ chuyển khoản';
  return 'Chứng từ';
}

export default function FinanceAttachments({ rows = [], compact = false }) {
  const attachments = Array.isArray(rows) ? rows : [];
  const [preview, setPreview] = useState(null);
  const [opening, setOpening] = useState(false);
  const [error, setError] = useState('');
  useEffect(() => {
    if (!preview) return undefined;
    const closeOnEscape = (event) => { if (event.key === 'Escape') setPreview(null); };
    window.addEventListener('keydown', closeOnEscape);
    return () => {
      window.removeEventListener('keydown', closeOnEscape);
      URL.revokeObjectURL(preview.url);
    };
  }, [preview]);

  if (!attachments.length) return <small>Chưa có chứng từ đính kèm</small>;

  async function openAttachment(item, path, label) {
    setOpening(true);
    setError('');
    try {
      const { data } = await apiClient.get(path, { responseType: 'blob' });
      setPreview({
        url: URL.createObjectURL(data),
        name: item.original_name ?? item.name,
        mimeType: data.type || item.mime_type || item.mimeType,
        label,
      });
    } catch {
      setError('Không tải được chứng từ. Vui lòng thử lại.');
    } finally {
      setOpening(false);
    }
  }

  return <>
    <div className={compact ? 'finance-files finance-files-compact' : 'finance-files'}>
      {attachments.map((item) => {
        const path = '/finance/attachments/' + item.id;
        const label = kindLabel(item.kind);
        const image = isImageAttachment(item.mime_type ?? item.mimeType, item.original_name ?? item.name);
        return <span key={item.id}>
          {image
            ? <button type="button" className={compact ? 'finance-thumb finance-thumb-compact' : 'finance-thumb'}
                aria-label={'Xem ảnh ' + label.toLowerCase()} onClick={() => openAttachment(item, path, label)} disabled={opening}>
                <AttachmentImage src={apiAssetUrl(path)} alt="" loading="lazy" fallback="Xem ảnh" />
              </button>
            : <button type="button" className="finance-attachment-link"
                onClick={() => openAttachment(item, path, label)} disabled={opening}>
                {opening ? 'Đang mở…' : 'Xem ' + label.toLowerCase()}
              </button>}
        </span>;
      })}
    </div>
    {error && <small className="finance-preview-error" role="alert">{error}</small>}
    {preview && createPortal(<div className="finance-preview-backdrop" role="presentation"
      onMouseDown={(event) => { if (event.target === event.currentTarget) setPreview(null); }}>
      <section className="finance-preview-dialog" role="dialog" aria-modal="true" aria-label={'Xem ' + preview.label.toLowerCase()}>
        <header><strong>{preview.label}</strong><button type="button" autoFocus onClick={() => setPreview(null)} aria-label="Đóng">×</button></header>
        {isImageAttachment(preview.mimeType, preview.name)
          ? <AttachmentImage className="finance-preview-image" src={preview.url} alt={preview.label} />
          : preview.mimeType === 'application/pdf' || /\.pdf$/i.test(preview.name || '')
            ? <iframe title={preview.label} src={preview.url} />
            : <p>Định dạng tệp này chưa hỗ trợ xem trước.</p>}
        <footer><a href={preview.url} download={preview.name || 'chung-tu'}>Tải tệp</a><button type="button" onClick={() => setPreview(null)}>Đóng</button></footer>
      </section>
    </div>, document.body)}
  </>;
}
