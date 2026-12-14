import { useCallback, useEffect, useRef, useState } from 'react';
import { taxInvoiceApi } from '../services/taxInvoiceApi';
import { apiErrors } from '../../auth/services/authApi';

const accountingDocumentTypes = ['pdf'];
const receptionDocumentTypes = ['pdf', 'xml'];

export default function SePayDocuments({ bookingId, accounting, invoiceNumber }) {
  const [files, setFiles] = useState({});
  const [loading, setLoading] = useState(false);
  const [failed, setFailed] = useState([]);
  const [errors, setErrors] = useState([]);
  const urls = useRef({});
  const downloadRequest = useRef(null);
  const documentTypes = accounting ? accountingDocumentTypes : receptionDocumentTypes;
  const complete = documentTypes.every((type) => files[type]);

  const loadFiles = useCallback(async () => {
    if (downloadRequest.current) return;
    const request = new AbortController();
    downloadRequest.current = request;
    setLoading(true);
    setFailed([]);
    setErrors([]);

    await Promise.all(documentTypes.filter((type) => !urls.current[type]).map(async (type) => {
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

    if (!request.signal.aborted) {
      downloadRequest.current = null;
      setLoading(false);
    }
  }, [accounting, bookingId, documentTypes]);

  useEffect(() => {
    let active = true;
    if (accounting) Promise.resolve().then(() => { if (active) loadFiles(); });
    return () => {
      active = false;
      downloadRequest.current?.abort();
      downloadRequest.current = null;
      Object.values(urls.current).forEach((url) => URL.revokeObjectURL(url));
      urls.current = {};
    };
  }, [accounting, loadFiles]);

  return (
    <section className="tax-documents" aria-label="Tệp hóa đơn gốc">
      <h4>Tệp hóa đơn</h4>
      <div className="staff-actions" aria-busy={loading}>
        {!complete && !loading && (!accounting || failed.length > 0) && <button type="button" onClick={loadFiles}>
          {failed.length ? 'Thử tải lại tệp' : 'Lấy PDF và XML từ SePay'}
        </button>}
        {files.pdf && <a href={files.pdf} target="_blank" rel="noopener noreferrer">Mở PDF hóa đơn</a>}
        {!accounting && files.xml && <a href={files.xml} download={`hoa-don-sepay${invoiceNumber ? `-${invoiceNumber}` : ''}.xml`}>Tải XML hóa đơn</a>}
      </div>
      {loading && <p role="status" className="staff-help">Đang lấy {accounting ? 'PDF' : 'PDF và XML'} gốc từ SePay…</p>}
      {failed.length > 0 && <p role="alert" className="staff-banner error">
        Chưa tải được {failed.map((type) => type.toUpperCase()).join(' và ')} từ SePay.
        {' '}{errors.join(' ')}
      </p>}
    </section>
  );
}
