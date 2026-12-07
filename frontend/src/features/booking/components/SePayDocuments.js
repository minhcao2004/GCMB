import { useEffect, useRef, useState } from 'react';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import { apiErrors } from '../../auth/services/authApi';

const documentTypes = ['pdf', 'xml'];

export default function SePayDocuments({ bookingId, accounting, sandbox, invoiceNumber, disabled }) {
  const [files, setFiles] = useState({});
  const [loading, setLoading] = useState(false);
  const [failed, setFailed] = useState([]);
  const [errors, setErrors] = useState([]);
  const urls = useRef({});
  const downloadRequest = useRef(null);
  const complete = files.pdf && files.xml;

  useEffect(() => () => {
    downloadRequest.current?.abort();
    Object.values(urls.current).forEach((url) => URL.revokeObjectURL(url));
  }, []);

  async function loadFiles() {
    const request = new AbortController();
    downloadRequest.current = request;
    setLoading(true);
    setFailed([]);
    setErrors([]);

    await Promise.all(documentTypes.filter((type) => !files[type]).map(async (type) => {
      try {
        const blob = await taxInvoiceApi.sePayDocument(bookingId, accounting, type, request.signal);
        if (request.signal.aborted) return;
        const url = URL.createObjectURL(blob);
        urls.current[type] = url;
        setFiles((current) => ({ ...current, [type]: url }));
      } catch (error) {
        if (!request.signal.aborted) {
          setFailed((current) => [...current, type]);
          setErrors((current) => [...new Set([...current, ...Object.values(apiErrors(error))])]);
        }
      }
    }));

    if (!request.signal.aborted) setLoading(false);
  }

  return (
    <section className="tax-documents" aria-label="Tệp hóa đơn gốc">
      <h4>Tệp hóa đơn</h4>
      <p className="staff-help">PDF và XML gốc từ SePay</p>
      <div className="staff-actions" aria-busy={loading}>
        <button type="button" disabled={disabled || loading || Boolean(complete)} onClick={loadFiles}>
          {loading ? 'Đang tải tệp hóa đơn…' : complete ? 'Đã lấy PDF và XML'
            : failed.length ? 'Thử tải lại tệp' : 'Lấy PDF và XML từ SePay'}
        </button>
        {files.pdf && <a href={files.pdf} target="_blank" rel="noopener noreferrer">Mở PDF hóa đơn{sandbox ? ' thử' : ''}</a>}
        {files.xml && <a href={files.xml} download={`hoa-don-sepay${invoiceNumber ? `-${invoiceNumber}` : ''}.xml`}>Tải XML hóa đơn</a>}
      </div>
      {loading && <p role="status" className="staff-help">Đang nhận tệp từ SePay. Quá trình này có thể mất vài chục giây.</p>}
      {failed.length > 0 && <p role="alert" className="staff-banner error">
        Chưa tải được {failed.map((type) => type.toUpperCase()).join(' và ')} từ SePay. Bạn có thể thử tải lại.
        {' '}{errors.join(' ')}
      </p>}
    </section>
  );
}
