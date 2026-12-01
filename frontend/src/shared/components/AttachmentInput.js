import { forwardRef, useEffect, useImperativeHandle, useRef, useState } from 'react';
import { apiAssetUrl } from '../../api/client';
import '../styles/attachment-input.css';

export function isImageAttachment(mimeType, filename) {
  const mime = mimeType?.toLowerCase().split(';')[0].trim();
  if (mime && mime !== 'application/octet-stream') return mime.startsWith('image/');
  return /\.(?:jpe?g|png|webp|heic|heif|gif|avif|bmp)$/i.test(filename || '');
}

export function AttachmentImage({ src, alt, className, loading, fallback = 'Không xem trước được ảnh' }) {
  const [failedSrc, setFailedSrc] = useState(null);
  return src && failedSrc !== src
    ? <img src={src} alt={alt} className={className} loading={loading} onError={() => setFailedSrc(src)} />
    : <span className="gcmb-attachment-fallback">{fallback}</span>;
}

export function AttachmentAction({ path, filename, mimeType, label, className, ...props }) {
  const image = path && isImageAttachment(mimeType, filename);
  return <button {...props} type="button" aria-label={label}
    className={[className, image && 'gcmb-attachment-action--image'].filter(Boolean).join(' ')}>
    {image ? <AttachmentImage src={apiAssetUrl(path)} alt="" loading="lazy" fallback={label} /> : label}
  </button>;
}

const AttachmentInput = forwardRef(function AttachmentInput(
  { file, showPreview = true, onChange, className, title, ...props },
  ref
) {
  const input = useRef(null);
  useImperativeHandle(ref, () => input.current);
  const [selectedFile, setSelectedFile] = useState(null);
  const [preview, setPreview] = useState(null);
  const selected = file === undefined ? selectedFile : file;
  const image = isImageAttachment(selected?.type, selected?.name);

  useEffect(() => {
    if (file === null && input.current?.value) input.current.value = '';
  }, [file]);

  useEffect(() => {
    if (!showPreview || !image || !selected || !URL.createObjectURL) return undefined;
    const url = URL.createObjectURL(selected);
    setPreview({ selected, url });
    return () => URL.revokeObjectURL(url);
  }, [selected, image, showPreview]);

  const pickerLabel = selected ? 'Đổi tệp' : 'Chọn tệp';
  return <span className="gcmb-attachment-input">
    <span className="gcmb-attachment-input__picker">
      <span aria-hidden="true">{pickerLabel}</span>
      <input {...props} ref={input} type="file" className={className} title={title || pickerLabel}
        onChange={(event) => {
          if (file === undefined) setSelectedFile(event.target.files?.[0] || null);
          onChange?.(event);
        }} />
    </span>
    {showPreview && selected && (image
      ? <AttachmentImage src={preview?.selected === selected ? preview.url : null}
          className="gcmb-attachment-input__preview" alt="Ảnh đã chọn" fallback="Đã chọn ảnh" />
      : <span className="gcmb-attachment-fallback">{/\.pdf$/i.test(selected.name) || selected.type === 'application/pdf'
          ? 'Đã chọn tệp PDF' : 'Đã chọn tệp'}</span>)}
  </span>;
});

export default AttachmentInput;
