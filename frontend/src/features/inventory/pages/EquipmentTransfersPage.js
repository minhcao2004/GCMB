import { normalizeSearch } from '../../../shared/utils/searchText';
import { PaginatedTable } from '../../../shared/components/Pagination';
/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: TrongNV
 * Created: 28/10
 * Description: Danh sách và xác nhận luân chuyển tài sản giữa các cơ sở UC74–UC76.
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import apiClient from '../../../api/client';
import { ToastStack } from '../../../shared/components/Feedback';
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import IncidentDateInput, { incidentDateIso } from '../components/IncidentDateInput';
import { equipmentAssetApi } from '../services/equipmentAssetApi';
import { equipmentIncidentApi } from '../services/equipmentIncidentApi';
import './equipment-incidents.css';
import './equipment-harmony.css';

const states = { REQUESTED: 'Chờ bàn giao', IN_TRANSIT: 'Đang vận chuyển', COMPLETED: 'Đã tiếp nhận', CANCELLED: 'Đã hủy' };
const err = (error) => error.response?.data?.detail || error.response?.data?.message || 'Không thể hoàn tất thao tác.';
const filterLabels = { ALL: 'Tất cả ngày', DAY: 'Theo ngày', MONTH: 'Theo tháng', YEAR: 'Theo năm' };
const dayLabel = (item) => formatDateLabel(item.transferDate || item.createdAt);
const transferCode = (item) => `DC-${item.id.slice(0, 8).toUpperCase()}`;

function datePrefix(period, value) {
  if (period === 'DAY') return incidentDateIso(value);
  if (period === 'MONTH') {
    const [month, year] = value.split('/');
    return incidentDateIso(`01/${month}/${year}`)?.slice(0, 7);
  }
  if (period === 'YEAR' && /^\d{4}$/.test(value) && value !== '0000') return value;
  return null;
}

export default function EquipmentTransfersPage({ user, headOffice = false }) {
  const [rows, setRows] = useState([]);
  const [branches, setBranches] = useState([]);
  const [source, setSource] = useState('');
  const [target, setTarget] = useState('');
  const [assetId, setAssetId] = useState('');
  const [assets, setAssets] = useState([]);
  const [reason, setReason] = useState('');
  const [transferDate, setTransferDate] = useState(() => formatDateLabel(new Date().toISOString()));
  const [query, setQuery] = useState('');
  const [period, setPeriod] = useState('ALL');
  const [periodValue, setPeriodValue] = useState('');
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [receipt, setReceipt] = useState(null);
  const [receiptRooms, setReceiptRooms] = useState([]);
  const latestLoad = useRef(0);
  const branchId = headOffice ? undefined : user?.branchId;
  const receiptId = receipt?.branchId === branchId ? receipt?.id : null;

  useEffect(() => {
    if (!receiptId) return undefined;
    let active = true;
    equipmentAssetApi.options(false, branchId).then((options) => {
      if (active) setReceiptRooms(options.rooms || []);
    }).catch((cause) => { if (active) setError(err(cause)); });
    return () => { active = false; };
  }, [branchId, receiptId]);

  const reload = useCallback(async () => {
    const loadId = ++latestLoad.current;
    try {
      const transfers = await equipmentIncidentApi.transfers(headOffice, branchId);
      if (loadId === latestLoad.current) setRows(transfers || []);
    } catch (cause) {
      if (loadId === latestLoad.current) setError(err(cause));
    }
  }, [headOffice, branchId]);

  useEffect(() => {
    if (!headOffice) return undefined;
    apiClient.get('/head-office/branches')
      .then((response) => {
        const items = response.data || [];
        setBranches(items);
        setSource((current) => current || items[0]?.id || items[0]?.branchId || '');
      })
      .catch((cause) => setError(err(cause)));
    return undefined;
  }, [headOffice]);

  useEffect(() => {
    reload();
    if (headOffice) return () => { latestLoad.current += 1; };

    // UC-76: nhận thay đổi bàn giao của cơ sở nguồn khi trang đang mở.
    const timer = window.setInterval(reload, 15000);
    window.addEventListener('focus', reload);
    return () => {
      latestLoad.current += 1;
      window.clearInterval(timer);
      window.removeEventListener('focus', reload);
    };
  }, [headOffice, reload]);

  useEffect(() => {
    if (!headOffice || !source) return undefined;
    let active = true;
    equipmentAssetApi.list(true, source, { active: true }).then((sourceAssets) => {
      if (active) setAssets(sourceAssets);
    }).catch((cause) => { if (active) setError(err(cause)); });
    return () => { active = false; };
  }, [headOffice, source]);

  // Tạo phiếu với ngày điều chuyển do quản lý chọn.
  const create = async (event) => {
    event.preventDefault();
    const transferDateIso = incidentDateIso(transferDate);
    if (busy || !transferDateIso) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await equipmentIncidentApi.createTransfer({ assetId, toBranchId: target, reason, transferDate: transferDateIso });
      setReason('');
      setNotice('Đã tạo yêu cầu điều chuyển.');
      await reload();
    } catch (cause) {
      setError(err(cause));
    } finally {
      setBusy(false);
    }
  };

  const action = async (operation, successMessage) => {
    if (busy) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await operation();
      setNotice(successMessage);
      await reload();
    } catch (cause) {
      setError(err(cause));
    } finally {
      setBusy(false);
    }
  };

  const dateFilter = datePrefix(period, periodValue);
  const keyword = normalizeSearch(query).trim();
  const filteredRows = useMemo(() => rows.filter((item) => {
    if (dateFilter && !incidentDateIso(dayLabel(item))?.startsWith(dateFilter)) return false;
    return !keyword || normalizeSearch([
      transferCode(item), item.id, item.assetCode, item.assetName, item.fromBranchName, item.toBranchName, item.reason,
    ].join(' ')).includes(keyword);
  }), [rows, dateFilter, keyword]);
  const invalidPeriod = periodValue.length === { DAY: 10, MONTH: 7, YEAR: 4 }[period] && !dateFilter;
  const isIncoming = (item) => !headOffice && item.toBranchId === branchId;
  const pendingHandover = filteredRows.filter((item) => item.status === 'REQUESTED').length;
  const inTransit = filteredRows.filter((item) => item.status === 'IN_TRANSIT').length;
  const completed = filteredRows.filter((item) => item.status === 'COMPLETED').length;

  return <main className="equipment-incidents ei-transfer-page">
    <div className="ei-heading">
      <div>
        <span className="ei-transfer-eyebrow">QUẢN LÝ TÀI SẢN</span>
        <h1>Điều chuyển thiết bị</h1>
        <p>Theo dõi bàn giao và tiếp nhận tài sản giữa các cơ sở.</p>
      </div>
      {!headOffice && <button className="ei-transfer-refresh" type="button" onClick={reload} disabled={busy}>
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="M20 7v5h-5M4 17v-5h5"/><path d="M5.6 9A7 7 0 0 1 18 6l2 6M4 12l2 6a7 7 0 0 0 12.4-3"/></svg>
        Làm mới trạng thái
      </button>}
    </div>

    <section className="ei-transfer-summary" aria-label="Tổng hợp trạng thái phiếu điều chuyển">
      <article><span className="ei-summary-mark is-requested" aria-hidden="true"/><div><small>Chờ bàn giao</small><strong>{pendingHandover}</strong></div></article>
      <article><span className="ei-summary-mark is-transit" aria-hidden="true"/><div><small>Đang vận chuyển</small><strong>{inTransit}</strong></div></article>
      <article><span className="ei-summary-mark is-completed" aria-hidden="true"/><div><small>Đã tiếp nhận</small><strong>{completed}</strong></div></article>
    </section>

    {headOffice && <form className="ei-transfer-form" onSubmit={create}>
      <div className="ei-transfer-form-heading"><div><h2>Tạo yêu cầu điều chuyển</h2><p>Chọn tài sản, cơ sở nhận và ngày điều chuyển.</p></div></div>
      <div className="ei-transfer-create-fields">
        <label>Cơ sở nguồn<select required value={source} disabled={busy} onChange={(event) => { setSource(event.target.value); setAssets([]); setAssetId(''); setTarget(''); }}>
          {branches.map((branch) => <option key={branch.id || branch.branchId} value={branch.id || branch.branchId}>{branch.name || branch.branchName}</option>)}
        </select></label>
        <label>Thiết bị<select required value={assetId} disabled={busy} onChange={(event) => setAssetId(event.target.value)}>
          <option value="">Chọn tài sản</option>{assets.map((asset) => <option key={asset.id} value={asset.id}>{asset.code} · {asset.name}</option>)}
        </select></label>
        <label>Cơ sở nhận<select required value={target} disabled={busy} onChange={(event) => setTarget(event.target.value)}>
          <option value="">Chọn cơ sở đích</option>{branches.filter((branch) => (branch.id || branch.branchId) !== source).map((branch) => <option key={branch.id || branch.branchId} value={branch.id || branch.branchId}>{branch.name || branch.branchName}</option>)}
        </select></label>
        <label>Ngày điều chuyển<IncidentDateInput required value={transferDate} disabled={busy} onDateChange={setTransferDate} /></label>
        <label className="ei-transfer-reason">Lý do<input required value={reason} disabled={busy} onChange={(event) => setReason(event.target.value)} /></label>
        <button className="ei-primary" disabled={busy || !assetId || !target}>{busy ? 'Đang tạo…' : 'Tạo yêu cầu'}</button>
      </div>
    </form>}

    {error && <p className="ei-error" role="alert">{error}</p>}
    <ToastStack notice={notice} onCloseNotice={() => setNotice('')} />
    <section className="ei-transfer-records" aria-labelledby="ei-transfer-list-title">
      <div className="ei-transfer-records-heading">
        <h2 id="ei-transfer-list-title">Phiếu điều chuyển</h2>
        <p aria-live="polite">{filteredRows.length} / {rows.length} phiếu</p>
      </div>
      <div className={`ei-transfer-filters${period !== 'ALL' ? ' has-period' : ''}`} role="search" aria-label="Tìm phiếu điều chuyển">
        <label className="ei-transfer-search">Tìm kiếm
          <input type="search" placeholder="Mã phiếu, thiết bị, cơ sở hoặc lý do" value={query} onChange={(event) => setQuery(event.target.value)} />
        </label>
        <label>Lọc theo ngày
          <select value={period} onChange={(event) => { setPeriod(event.target.value); setPeriodValue(''); }}>
            {Object.entries(filterLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </label>
        {period === 'DAY' && <label>Ngày
          <IncidentDateInput value={periodValue} onDateChange={setPeriodValue} aria-invalid={invalidPeriod || undefined} />
        </label>}
        {period === 'MONTH' && <label>Tháng
          <input type="text" inputMode="numeric" placeholder="mm/yyyy" value={periodValue} aria-invalid={invalidPeriod || undefined} onChange={(event) => {
            const digits = event.target.value.replace(/\D/g, '').slice(0, 6);
            setPeriodValue(digits.length > 2 ? `${digits.slice(0, 2)}/${digits.slice(2)}` : digits);
          }} />
        </label>}
        {period === 'YEAR' && <label>Năm
          <input type="text" inputMode="numeric" placeholder="yyyy" value={periodValue} aria-invalid={invalidPeriod || undefined}
            onChange={(event) => setPeriodValue(event.target.value.replace(/\D/g, '').slice(0, 4))} />
        </label>}
        <button type="button" className="ei-transfer-clear" disabled={!query && period === 'ALL'} onClick={() => {
          setQuery('');
          setPeriod('ALL');
          setPeriodValue('');
        }}>Xóa bộ lọc</button>
        {invalidPeriod && <p className="ei-transfer-filter-error" role="status">Vui lòng nhập {period === 'DAY' ? 'ngày' : period === 'MONTH' ? 'tháng' : 'năm'} hợp lệ.</p>}
      </div>
      <div className="ei-table-wrap"><PaginatedTable pageSize={!headOffice && user?.role === 'BRANCH_MANAGER' ? 10 : 5}
        resetKey={`${keyword}|${period}|${periodValue}`} paginationLabel="Phân trang phiếu điều chuyển">
      <thead><tr><th>Phiếu / thiết bị</th><th>{headOffice ? 'Nguồn → đích' : 'Cơ sở liên quan'}</th><th>Ngày điều chuyển</th><th>Lý do</th><th>Trạng thái</th>{!headOffice && <th>Thao tác</th>}</tr></thead>
      <tbody>
        {filteredRows.map((item) => <tr key={item.id}>
          <td><strong>{item.assetCode} · {item.assetName}</strong><small>{transferCode(item)}</small></td>
          <td>{headOffice ? `${item.fromBranchName} → ${item.toBranchName}` : isIncoming(item) ? `Từ ${item.fromBranchName}` : `Đến ${item.toBranchName}`}</td>
          <td className="ei-transfer-date">{dayLabel(item)}</td>
          <td>{item.reason}</td>
          <td><span className={`ei-status ${item.status?.toLowerCase()}`}>{states[item.status] || item.status}</span></td>
          {!headOffice && <td className="ei-transfer-actions">
            {item.status === 'REQUESTED' && item.fromBranchId === branchId && <button type="button" disabled={busy}
              onClick={() => action(() => equipmentIncidentApi.handover(item.id), 'Đã xác nhận bàn giao thiết bị.')}>Xác nhận bàn giao</button>}
            {isIncoming(item) && item.status === 'REQUESTED' && <div className="ei-receipt-action">
              <button type="button" disabled>Xác nhận tiếp nhận</button>
              <small>Chờ cơ sở nguồn xác nhận bàn giao.</small>
            </div>}
            {isIncoming(item) && item.status === 'IN_TRANSIT' && (receiptId !== item.id ?
              <button type="button" disabled={busy} onClick={() => {
                setError('');
                setReceiptRooms([]);
                setReceipt({ id: item.id, branchId, toRoomId: '', note: '' });
              }}>Xác nhận tiếp nhận</button> :
              <form className="ei-receipt-action" onSubmit={(event) => {
                event.preventDefault();
                if (!receipt.toRoomId && !receipt.note.trim()) return;
                action(async () => {
                  await equipmentIncidentApi.receive(item.id, { toRoomId: receipt.toRoomId || null, note: receipt.note.trim() });
                  setReceipt(null);
                }, 'Đã xác nhận tiếp nhận thiết bị.');
              }}>
                <label>Phòng nhận<select value={receipt.toRoomId} disabled={busy}
                  onChange={(event) => setReceipt({ ...receipt, toRoomId: event.target.value })}>
                  <option value="">Chọn phòng</option>
                  {receiptRooms.map((room) => <option key={room.id} value={room.id}>{room.code} · {room.name}</option>)}
                </select></label>
                <label>Vị trí khác<input value={receipt.note} maxLength={200} disabled={busy}
                  placeholder="Ví dụ: Kho kỹ thuật" onChange={(event) => setReceipt({ ...receipt, note: event.target.value })} /></label>
                <div className="ei-receipt-buttons">
                  <button type="button" disabled={busy} onClick={() => setReceipt(null)}>Hủy</button>
                  <button type="submit" disabled={busy || (!receipt.toRoomId && !receipt.note.trim())}>Lưu tiếp nhận</button>
                </div>
              </form>)}
          </td>}
        </tr>)}
        {!filteredRows.length && <tr><td colSpan={headOffice ? 5 : 6} className="ei-empty">
          {keyword || dateFilter ? 'Không có phiếu khớp với bộ lọc. Hãy thử đổi từ khóa hoặc ngày.' : 'Chưa có phiếu điều chuyển.'}
        </td></tr>}
      </tbody>
      </PaginatedTable></div>
    </section>
    <p className="ei-footnote">Cơ sở gửi xác nhận bàn giao. Thiết bị chuyển sang cơ sở nhận sau khi quản lý xác nhận tiếp nhận.</p>
  </main>;
}
