import { useId, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { normalizeSearch } from '../../../shared/utils/searchText';

const selectionMessage = 'Vui lòng chọn thiết bị trong danh sách.';

function prepareAssets(assets) {
  const places = new Map();
  const options = assets.map(asset => {
    const room = asset.roomCode?.trim();
    const location = asset.location?.trim();
    const place = room ? `room:${room}` : `area:${normalizeSearch(location)}`;
    const label = room && location && !normalizeSearch(location).includes(normalizeSearch(room))
      ? `${room} · ${location}`
      : location || room || 'Chưa gán phòng';
    places.set(place, label);
    return {
      ...asset, place, label,
      search: normalizeSearch([asset.name, asset.code, room, label].join(' ')),
    };
  });
  const sortedPlaces = [...places].sort(([a], [b]) =>
    Number(b.startsWith('room:')) - Number(a.startsWith('room:')) || a.localeCompare(b, 'vi', { numeric: true })
  );
  return { options, places: sortedPlaces };
}

export default function IncidentAssetPicker({ assets, loading, value, onChange }) {
  const id = useId();
  const input = useRef(null);
  const popup = useRef(null);
  const activeOption = useRef(null);
  const [place, setPlace] = useState('');
  const [query, setQuery] = useState('');
  const [open, setOpen] = useState(false);
  const [index, setIndex] = useState(-1);
  const [invalid, setInvalid] = useState(false);
  const { options, places } = useMemo(() => prepareAssets(assets), [assets]);
  const selected = options.find(asset => asset.id === value);
  const disabled = loading || !options.length;
  const results = useMemo(() => {
    const terms = normalizeSearch(query).split(' ');
    return options.filter(asset => (!place || asset.place === place) &&
      terms.every(term => asset.search.includes(term)));
  }, [options, place, query]);

  // UC-70: Chỉ chấp nhận thiết bị đã chọn, kể cả khi từ khóa trùng tên thiết bị.
  useLayoutEffect(() => {
    const field = input.current;
    field.setCustomValidity(selected ? '' : selectionMessage);
    if (!selected) return;

    // Khi tìm lại, thay toàn bộ tên cũ dù con trỏ đang ở giữa tên thiết bị.
    const replaceName = () => field.select();
    field.addEventListener('beforeinput', replaceName);
    return () => field.removeEventListener('beforeinput', replaceName);
  }, [selected]);

  useLayoutEffect(() => {
    if (open) popup.current?.scrollIntoView?.({ block: 'nearest' });
  }, [open]);

  useLayoutEffect(() => {
    if (open) activeOption.current?.scrollIntoView?.({ block: 'nearest' });
  }, [open, index, results]);

  function changePlace(event) {
    const next = event.target.value;
    setPlace(next);
    setQuery('');
    setInvalid(false);
    setOpen(false);
    if (selected && next && selected.place !== next) onChange('');
  }

  function search(text) {
    if (selected) onChange('');
    setQuery(text);
    setIndex(text.trim() ? 0 : -1);
    setInvalid(false);
    setOpen(true);
  }

  function choose(asset) {
    onChange(asset.id);
    setQuery('');
    setInvalid(false);
    setOpen(false);
  }

  function handleKeyDown(event) {
    if (event.nativeEvent.isComposing) return;
    if (event.key === 'Escape' && open) {
      event.preventDefault();
      event.stopPropagation();
      setOpen(false);
    } else if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      const last = results.length - 1;
      const current = open ? index : results.indexOf(selected);
      setOpen(true);
      if (event.key === 'ArrowDown') setIndex(Math.min(current + 1, last));
      else setIndex(current < 0 ? last : Math.max(current - 1, 0));
    } else if (event.key === 'Enter' && (open || !selected)) {
      event.preventDefault();
      if (open && results[index]) choose(results[index]);
      else setOpen(true);
    }
  }

  return <div className="wide ei-asset-picker">
    <div className="ei-asset-controls">
      <label>Phòng / Khu vực
        <select disabled={disabled} value={place} onChange={changePlace}>
          <option value="">Tất cả phòng / khu vực</option>
          {places.map(([key, label]) => <option key={key} value={key}>{label}</option>)}
        </select>
      </label>
      <div className="ei-asset-field">
        <label htmlFor={id}>Thiết bị *</label>
        <div className="ei-asset-input">
          <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <circle cx="10.5" cy="10.5" r="6.5"/><path d="m16 16 5 5"/>
          </svg>
          <input ref={input} id={id} type="text" role="combobox" required disabled={disabled}
            autoComplete="off" spellCheck={false} placeholder={loading ? 'Đang tải thiết bị…' : 'Tìm theo tên, mã hoặc phòng'}
            value={selected?.name ?? query} aria-autocomplete="list" aria-expanded={open}
            aria-controls={open ? `${id}-list` : undefined}
            aria-activedescendant={open && results[index] ? `${id}-option-${index}` : undefined}
            aria-invalid={invalid || undefined} aria-describedby={invalid || selected ? `${id}-info` : undefined}
            onInvalid={() => setInvalid(true)}
            onChange={event => search(event.target.value)}
            onClick={event => {
              if (selected) event.target.select();
              if (!open) setIndex(query.trim() ? 0 : results.indexOf(selected));
              setOpen(!open || Boolean(selected || query));
            }}
            onFocus={event => { if (selected) event.target.select(); }}
            onBlur={() => setOpen(false)} onKeyDown={handleKeyDown} />
          {selected || query ? (
            <button type="button" aria-label={selected ? 'Xóa lựa chọn thiết bị' : 'Xóa từ khóa tìm thiết bị'}
              onMouseDown={event => event.preventDefault()}
              onClick={() => { search(''); input.current.focus(); }}>×</button>
          ) : (
            <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
              <path d="m6 9 6 6 6-6"/>
            </svg>
          )}
        </div>
      </div>
      {open && <div ref={popup} className="ei-asset-results" onMouseDown={event => event.preventDefault()}>
        <div id={`${id}-list`} role="listbox" aria-label="Danh sách thiết bị">
          {results.map((asset, i) => (
            <div key={asset.id} id={`${id}-option-${i}`} role="option" aria-selected={asset.id === value}
              ref={i === index ? activeOption : null} className={i === index ? 'is-active' : ''}
              onClick={() => choose(asset)}>
              <span>{asset.name}</span>
              <small>{asset.code}</small>
              <strong>{asset.label}</strong>
            </div>
          ))}
        </div>
        {!results.length && <p role="status">Không tìm thấy thiết bị. Hãy thử từ khóa hoặc khu vực khác.</p>}
      </div>}
    </div>
    {selected && <small id={`${id}-info`} className="ei-asset-info">{selected.label} · {selected.code}</small>}
    {invalid && <p id={`${id}-info`} className="ei-error" role="alert">{selectionMessage}</p>}
  </div>;
}
