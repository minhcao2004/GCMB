/* global BigInt */
import { PaginatedTable } from '../../../shared/components/Pagination';
/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: TrongNV
 * Created: 28/10
 * Description: Màn hình báo cáo, theo dõi, đánh giá và ghi kết quả sửa chữa thiết bị UC70–UC73.
 */
import {useCallback,useEffect,useRef,useState} from 'react';
import { ToastStack } from '../../../shared/components/Feedback';
import { Button } from '../../../shared/components/Controls';
import { Drawer } from '../../../shared/components/Overlays';
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import MoneyInput from '../../../shared/components/MoneyInput';
import apiClient from '../../../api/client';
import IncidentActionDialog from '../components/IncidentActionDialog';
import IncidentAssessmentForm from '../components/IncidentAssessmentForm';
import IncidentDateInput, { incidentDateIso } from '../components/IncidentDateInput';
import {equipmentIncidentApi} from '../services/equipmentIncidentApi';
import './equipment-incidents.css';
import './equipment-harmony.css';
const blank={assetId:'',description:'',roomUnusable:false,severity:'MEDIUM',priority:'NORMAL'};
const severityLabels={LOW:'Thấp',MEDIUM:'Trung bình',HIGH:'Cao',CRITICAL:'Nghiêm trọng'};
const priorityLabels={LOW:'Thấp',NORMAL:'Bình thường',HIGH:'Cao',URGENT:'Khẩn cấp'};
const labels={REPORTED:'Chờ duyệt',WAITING_APPROVAL:'Chờ duyệt',REJECTED:'Bị từ chối',ASSESSED:'Đã duyệt',IN_PROGRESS:'Đang xử lý',VERIFIED:'Hoàn tất chờ đóng',CLOSED:'Đã đóng'};
const planLabels = { REPAIR: 'Sửa chữa', REPLACE: 'Thay thế', NO_ACTION: 'Không cần xử lý' };
const pendingStatuses = ['WAITING_APPROVAL', 'REPORTED'];
const clockLabel = new Intl.DateTimeFormat('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
const plannedCost = (incident) => incident.planningDetails?.estimatedCost ?? incident.estimatedCost;
const incidentMoney = (value) => `${(typeof value === 'string' && /^\d+$/.test(value) ? BigInt(value) : Number(value)).toLocaleString('vi-VN')} ₫`;

function incidentDateTime(value) {
  const date = formatDateLabel(value);
  return date !== '—' && value.includes('T') ? `${date} · ${clockLabel.format(new Date(value))}` : date;
}
// BR-111: Hiển thị lỗi kiểm tra nghiệp vụ trả về từ máy chủ.
const errorText=e=>e.response?.data?.detail||e.response?.data?.message||e.response?.data?.errors?.form||'Không thể hoàn tất thao tác.';
// UC-70–UC-73: Giao diện báo cáo, tra cứu, đánh giá và nghiệm thu sự cố theo cơ sở.
export default function EquipmentIncidentsPage({user,headOffice=false,initialIncidentId='',initialBranchId=''}){
 const [rows,setRows]=useState([]),[assets,setAssets]=useState([]),[search,setSearch]=useState(''),[status,setStatus]=useState(''),[date,setDate]=useState('');
 const [mode,setMode]=useState(''),[selected,setSelected]=useState(null),[form,setForm]=useState(blank),[busy,setBusy]=useState(false),[assetsLoading,setAssetsLoading]=useState(false),[error,setError]=useState('');
 const [branches,setBranches]=useState([]),[branchId,setBranchId]=useState(headOffice?(initialBranchId||''):user?.branchId||''),[repairDocs,setRepairDocs]=useState({}),[repairDocsLoading,setRepairDocsLoading]=useState(false);
 const [incidentAction, setIncidentAction] = useState(null);
 const [actionError, setActionError] = useState('');
 const [notice, setNotice] = useState('');
 const [assessmentNotice, setAssessmentNotice] = useState('');
 const searchRef = useRef(null);
 const role=headOffice?'HEAD_OFFICE_MANAGER':user?.role;
 const isBranchManager = role === 'BRANCH_MANAGER';
 const isReceptionist = role === 'RECEPTIONIST';
 const canReview = isBranchManager && pendingStatuses.includes(selected?.status);
 const canAssess = isBranchManager && ['IN_PROGRESS', 'ASSESSED'].includes(selected?.status);
 const canStartRepair = isBranchManager && selected?.status === 'ASSESSED' && ['REPAIR', 'REPLACE'].includes(selected.handlingPlan);
 const canRecordRepair = isBranchManager && selected?.status === 'IN_PROGRESS' && ['REPAIR', 'REPLACE'].includes(selected.handlingPlan);
 const canCloseIncident = isBranchManager && (selected?.status === 'VERIFIED'
   || (selected?.status === 'ASSESSED' && ['NO_ACTION', 'REPLACE'].includes(selected.handlingPlan)));
 const filteredRows = incidentDateIso(date) ? rows.filter((row) => formatDateLabel(row.createdAt) === date) : rows;
 useEffect(()=>{if(headOffice)apiClient.get('/head-office/branches').then(response=>setBranches(response.data||[])).catch(e=>setError(errorText(e)))},[headOffice]);
 // UC-72: Tải kết quả tìm kiếm/lọc theo cơ sở và trạng thái được chọn.
 const load=useCallback(async()=>{try{const params={search,status};if(headOffice&&branchId)params.branchId=branchId;setRows(await equipmentIncidentApi.list(params,role))}catch(e){setError(errorText(e))}},[search,status,headOffice,branchId,role]);
 useEffect(()=>{load()},[load]);
 useEffect(() => {
   if (notice) searchRef.current?.focus({ preventScroll: true });
 }, [notice]);
 useEffect(()=>{if(headOffice&&initialBranchId)setBranchId(initialBranchId)},[headOffice,initialBranchId]);
 useEffect(()=>{if(initialIncidentId){const incident=rows.find(row=>String(row.id)===String(initialIncidentId));if(incident)setSelected(incident)}},[initialIncidentId,rows]);
 useEffect(()=>{let active=true;const urls=[];setRepairDocs({});if(!selected?.id||!selected?.outcome){setRepairDocsLoading(false);return()=>{active=false}}setRepairDocsLoading(true);Promise.all(['invoice','transfer-proof'].map(async kind=>{try{const response=await equipmentIncidentApi.document(selected.id,kind,role);if(!active)return;const url=URL.createObjectURL(response.data);urls.push(url);setRepairDocs(current=>({...current,[kind]:{url,mimeType:response.data.type,name:kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}}))}catch{if(active)setRepairDocs(current=>({...current,[kind]:{error:true,name:kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}}))}})).finally(()=>{if(active)setRepairDocsLoading(false)});return()=>{active=false;urls.forEach(URL.revokeObjectURL)}},[selected?.id,selected?.outcome,role]);
 // UC-70/BR-41: Chỉ cho chọn tài sản đang hoạt động thuộc cơ sở phiên hiện tại.
 const openCreate = () => {
   setMode('create');
   setSelected(null);
   setForm(isReceptionist ? { ...blank } : {
     ...blank, handlingPlan: 'REPAIR', replacementDetails: '', proposedSolution: '',
     expectedCompletionOn: '', serviceProvider: '', estimatedCost: '',
   });
   setAssets([]);
   setAssetsLoading(true);
   setError('');
   equipmentIncidentApi.assets(role).then(setAssets).catch(e => setError(errorText(e))).finally(() => setAssetsLoading(false));
 };
 // UC-70/BR-115/BR-116: Gửi báo cáo và chứng cứ tùy chọn để máy chủ xác minh loại file/dung lượng.
 const submit = async (event) => {
   event.preventDefault();
   setBusy(true);
   setError('');
   try {
     const { evidence, ...command } = form;
     if (!isReceptionist) {
       command.expectedCompletionOn = incidentDateIso(command.expectedCompletionOn);
       command.estimatedCost = command.estimatedCost === '' ? null : Number(command.estimatedCost);
     }
     await equipmentIncidentApi.create(command, evidence, role);
     setMode('');
     await load();
   } catch (requestError) {
     setError(errorText(requestError));
   } finally {
     setBusy(false);
   }
 };
 async function submitRepair(event) {
   event.preventDefault();
   setBusy(true);
   setError('');
   try {
     const { invoice, transferProof, completedOn, ...command } = form;
     await equipmentIncidentApi.repair(selected.id, { ...command, completedOn: incidentDateIso(completedOn) }, invoice, transferProof);
     setMode('');
     setSelected(null);
     await load();
   } catch (requestError) {
     setError(errorText(requestError));
   } finally {
     setBusy(false);
   }
 }

 async function saveAssessment(command, replacement) {
   if (busy) return;
   setBusy(true);
   setError('');
   setAssessmentNotice('');
   try {
     await equipmentIncidentApi.assess(selected.id, command);
     setSelected({
       ...selected, ...command.planningDetails, planningDetails: command.planningDetails,
       handlingPlan: command.plan, assessmentNote: command.note, status: 'ASSESSED',
       replacementAssetId: command.replacementAssetId,
       replacementAssetCode: replacement?.code, replacementAssetName: replacement?.name,
     });
     setAssessmentNotice('Đã lưu đánh giá và kế hoạch xử lý.');
     void load();
   } catch (requestError) {
     setError(errorText(requestError));
   } finally {
     setBusy(false);
   }
 }

 async function reviewReport(approved) {
   if (busy) return;
   const note = approved ? undefined : window.prompt('Lý do từ chối:')?.trim();
   if (!approved && !note) return;
   setBusy(true);
   setError('');
   setNotice('');
   try {
     await equipmentIncidentApi.review(selected.id, approved, note);
     setSelected(null);
     setNotice(approved ? 'Duyệt thành công.' : 'Đã từ chối báo cáo.');
     void load();
   } catch (requestError) {
     setError(errorText(requestError));
   } finally {
     setBusy(false);
   }
 }

 async function suggestPlan() {
   const note = window.prompt('Đề xuất phương án xử lý:')?.trim();
   if (!note) return;
   try {
     await equipmentIncidentApi.suggest(selected.id, note);
     setSelected(null);
     await load();
   } catch (requestError) {
     setError(errorText(requestError));
   }
 }

 function openDetails(incident) {
   setError('');
   setAssessmentNotice('');
   setSelected(incident);
 }

 function openIncidentAction(action) {
   setActionError('');
   setNotice('');
   setIncidentAction(action);
 }

 async function saveIncidentAction(note, expectedCompletionOn) {
   setBusy(true);
   setActionError('');
   const closing = incidentAction === 'close';
   try {
     if (closing) {
       await equipmentIncidentApi.close(selected.id, note);
     } else {
       await equipmentIncidentApi.progress(selected.id, { status: 'IN_PROGRESS', note, expectedCompletionOn });
     }
     setIncidentAction(null);
     setSelected(null);
     setError('');
     setNotice(closing ? 'Đã đóng sự cố.' : 'Đã bắt đầu xử lý sự cố.');
     void load();
   } catch (requestError) {
     setActionError(errorText(requestError));
   } finally {
     setBusy(false);
   }
 }
 const branchName=headOffice?(branchId?(branches.find(branch=>(branch.id||branch.branchId)===branchId)?.name||branches.find(branch=>(branch.id||branch.branchId)===branchId)?.branchName||'Cơ sở đã chọn'):'Tất cả cơ sở'):user?.branchName||'Cơ sở được phân quyền';
 return <div className="equipment-incidents"><div className="ei-heading"><div><h1>Sự cố thiết bị</h1></div>{!headOffice&&<button type="button" className="ei-primary" onClick={openCreate}>＋ Báo sự cố</button>}</div>
 <section className="ei-filters"><label>Tìm kiếm<input ref={searchRef} placeholder="Tìm mã, thiết bị hoặc nội dung..." value={search} onChange={e=>setSearch(e.target.value)}/></label><label>Trạng thái<select value={status} onChange={e=>setStatus(e.target.value)}><option value="">Tất cả trạng thái</option>{Object.entries(labels).map(([k,v])=><option value={k} key={k}>{v}</option>)}</select></label>{headOffice&&<label>Cơ sở<select value={branchId} onChange={e=>setBranchId(e.target.value)}><option value="">Tất cả cơ sở</option>{branches.map(branch=><option key={branch.id||branch.branchId} value={branch.id||branch.branchId}>{branch.name||branch.branchName}</option>)}</select></label>}<label>Ngày báo cáo<IncidentDateInput value={date} onDateChange={setDate} /></label><small>Phạm vi: {branchName} · {filteredRows.length} bản ghi</small></section>
 {error&&!mode&&<p className="ei-error" role="alert">{error}</p>}
 <div className="ei-table-wrap">
   <PaginatedTable pageSize={5}>
     <thead><tr><th>Mã / thiết bị</th>{headOffice && <th>Cơ sở</th>}<th>Vị trí</th><th>Mức độ / Ưu tiên</th><th>Chi phí</th><th>Đơn vị sửa chữa/thay thế</th><th>Thời gian</th><th>Trạng thái</th></tr></thead>
     <tbody>
       {filteredRows.map((incident) => <tr key={incident.id} onClick={() => openDetails(incident)}>
         <td><button type="button" className="ei-details-link"><strong>{incident.id?.slice(0, 8).toUpperCase()}</strong><small>{incident.assetCode} · {incident.assetName}</small></button></td>
         {headOffice && <td>{incident.branchName}</td>}
         <td>{incident.roomCode || incident.location || '—'}</td>
         <td>{severityLabels[incident.severity] || '—'} / {priorityLabels[incident.priority] || '—'}
           <small>{planLabels[incident.handlingPlan] || 'Chưa có phương án'}{incident.expectedCompletionOn && <> · Hạn {formatDateLabel(incident.expectedCompletionOn)}</>}</small>
         </td>
         <td>{incident.actualCost != null ? incidentMoney(incident.actualCost) : plannedCost(incident) != null ? 'Dự kiến ' + incidentMoney(plannedCost(incident)) : 'Chưa có'}</td>
         <td>{incident.vendorName || incident.serviceProvider || 'Chưa phân công'}</td>
         <td>{incidentDateTime(incident.createdAt)}</td>
         <td><span className={'ei-status ' + incident.status?.toLowerCase()}>{labels[incident.status] || incident.status}</span>
           <small>{incident.outcome || incident.latestProgressNote || incident.assessmentNote || 'Chưa cập nhật tiến trình'}</small>
         </td>
       </tr>)}
       {!filteredRows.length && <tr><td colSpan={headOffice ? 8 : 7} className="ei-empty">Chưa có sự cố phù hợp.</td></tr>}
     </tbody>
   </PaginatedTable>
 </div>
 <p className="ei-footnote">Lịch sử sự cố được lưu cùng thiết bị · {headOffice ? 'Đang xem sự cố của mọi cơ sở' : 'Chỉ thao tác trong cơ sở được phân quyền'}</p>
 {mode&&<div className="ei-overlay" onMouseDown={e=>e.target===e.currentTarget&&setMode('')}><aside className="ei-drawer"><header><div><h2>{mode==='create'?'Báo sự cố thiết bị':'Ghi kết quả sửa chữa'}</h2><p>{branchName}</p></div><button onClick={()=>setMode('')} aria-label="Đóng">×</button></header><form onSubmit={mode==='create'?submit:submitRepair}><div className="ei-fields">{mode === 'create' ? <>
   <label>Thiết bị *
     <select required disabled={assetsLoading || !assets.length} value={form.assetId} onChange={e => setForm({ ...form, assetId: e.target.value })}>
       <option value="">Chọn thiết bị</option>
       {assets.map(asset => <option key={asset.id} value={asset.id}>{asset.code} · {asset.name}</option>)}
     </select>
   </label>
   {assetsLoading && <small>Đang tải thiết bị của cơ sở…</small>}
   {!assetsLoading && !assets.length && <p className="ei-error" role="alert">Cơ sở chưa có thiết bị đang hoạt động để báo sự cố. Vui lòng nhờ quản lý cơ sở kiểm tra danh sách thiết bị.</p>}
   <label className="wide">Mô tả sự cố *
     <textarea required rows="4" value={form.description} onChange={e => setForm({ ...form, description: e.target.value })} />
   </label>
   <label>Mức độ nghiêm trọng *
     <select value={form.severity} onChange={e => setForm({ ...form, severity: e.target.value })}>
       {Object.entries(severityLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
     </select>
   </label>
   <label>Mức độ khẩn cấp *
     <select value={form.priority} onChange={e => setForm({ ...form, priority: e.target.value })}>
       {Object.entries(priorityLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
     </select>
   </label>
   {!isReceptionist && <>
     <label>Phương án xử lý *
       <select required value={form.handlingPlan} onChange={e => setForm({ ...form, handlingPlan: e.target.value })}>
         <option value="REPAIR">Sửa chữa</option>
         <option value="REPLACE">Thay thế</option>
       </select>
     </label>
     <label>Ngày dự kiến hoàn thành *
       <IncidentDateInput required value={form.expectedCompletionOn} onDateChange={expectedCompletionOn => setForm({ ...form, expectedCompletionOn })} />
     </label>
     <label className="wide">Đề xuất phương án sửa
       <textarea rows="3" value={form.proposedSolution} onChange={e => setForm({ ...form, proposedSolution: e.target.value })} />
     </label>
     <label>Chi phí dự kiến
       <MoneyInput min="0" value={form.estimatedCost || ''} onValueChange={value => setForm({ ...form, estimatedCost: value })} />
     </label>
     <label>Đơn vị sửa chữa/thay thế *
       <input required maxLength="200" value={form.serviceProvider || ''} onChange={e => setForm({ ...form, serviceProvider: e.target.value })} />
     </label>
   </>}
   {!isReceptionist && form.handlingPlan === 'REPLACE' && <label className="wide">Thiết bị/hạng mục dự kiến thay thế *
     <textarea required rows="3" value={form.replacementDetails || ''} onChange={e => setForm({ ...form, replacementDetails: e.target.value })} />
   </label>}
   <label>
     <span>{isReceptionist ? 'Ảnh sự cố' : 'Ảnh/chứng cứ'}</span>
     <input type="file" accept="image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf"
       aria-describedby="ei-report-evidence-hint" onChange={e => setForm({ ...form, evidence: e.target.files?.[0] || null })} />
     <small id="ei-report-evidence-hint">Tối đa 20 MB{!isReceptionist && ' · tối đa 5 ảnh mỗi báo cáo'}</small>
   </label>
   <label className="ei-check">
     <input type="checkbox" checked={form.roomUnusable} onChange={e => setForm({ ...form, roomUnusable: e.target.checked })} />
     Sự cố khiến phòng không thể phục vụ
   </label>
 </>:<><label>Đơn vị sửa chữa *<input required value={form.vendorName||''} onChange={e=>setForm({...form,vendorName:e.target.value})}/></label><label>Ngày hoàn tất *<IncidentDateInput required value={form.completedOn} onDateChange={completedOn => setForm({ ...form, completedOn })} /></label><label>Chi phí thực tế *<MoneyInput  min="0"  required value={form.actualCost??''} onValueChange={value =>setForm({...form,actualCost:value})}/></label><label>Tình trạng thiết bị *<select required value={form.assetCondition||''} onChange={e=>setForm({...form,assetCondition:e.target.value})}><option value="">Chọn tình trạng</option><option value="IN_USE">Sẵn sàng sử dụng</option><option value="BROKEN">Chưa khắc phục</option><option value="REPAIRING">Cần sửa tiếp</option></select></label><label className="wide">Kết quả sửa chữa *<textarea required rows="4" value={form.outcome||''} onChange={e=>setForm({...form,outcome:e.target.value})}/></label><label>Hóa đơn sửa chữa *<input type="file" required accept="image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf" onChange={e=>setForm({...form,invoice:e.target.files?.[0]||null})}/><small>Ảnh hoặc PDF, tối đa 20 MB</small></label><label>Chứng từ chuyển khoản *<input type="file" required accept="image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf" onChange={e=>setForm({...form,transferProof:e.target.files?.[0]||null})}/><small>Ảnh hoặc PDF, tối đa 20 MB</small></label></>}</div>{error&&<p className="ei-error" role="alert">{error}</p>}<footer><button type="button" onClick={()=>setMode('')}>Quay lại</button><button className="ei-primary" disabled={busy||(mode==='create'&&(assetsLoading||!assets.length))}>{busy?'Đang lưu…':mode==='create'?'Gửi báo cáo':'Lưu kết quả'}</button></footer></form></aside></div>}


 {selected && !mode && <Drawer
   open
   title="Chi tiết sự cố"
   className="ei-incident-drawer"
   closeDisabled={busy}
   onClose={() => setSelected(null)}
   footer={<>
     {isReceptionist && selected.status !== 'CLOSED' && <Button variant="secondary" disabled={busy} onClick={suggestPlan}>Đề xuất thêm</Button>}
     {canReview && <>
       <Button loading={busy} onClick={() => reviewReport(true)}>{busy ? 'Đang lưu…' : 'Duyệt báo cáo'}</Button>
       <Button variant="secondary" disabled={busy} onClick={() => reviewReport(false)}>Từ chối</Button>
     </>}
     {canStartRepair && <Button disabled={busy} onClick={() => openIncidentAction('start')}>Bắt đầu xử lý</Button>}
     {canCloseIncident && <Button disabled={busy} onClick={() => openIncidentAction('close')}>Đóng sự cố</Button>}
     {canRecordRepair && <Button variant="secondary" disabled={busy} onClick={() => {
       setError('');
       setForm({ vendorName: selected.serviceProvider || '', outcome: '', actualCost: '', completedOn: '', assetCondition: '' });
       setMode('repair');
     }}>Cập nhật kết quả / chi phí</Button>}
     <Button variant="secondary" disabled={busy} onClick={() => setSelected(null)}>Đóng</Button>
   </>}
 >
   <div className="ei-incident-detail">
     <section className="ei-detail-section" aria-labelledby="ei-report-title">
       <header className="ei-detail-identity">
         <div>
           <small>{selected.assetCode} · {selected.id.slice(0, 8).toUpperCase()}</small>
           <h3 id="ei-report-title">{selected.assetName}</h3>
         </div>
         <span className={'ei-status ' + selected.status?.toLowerCase()}>{labels[selected.status] || selected.status}</span>
       </header>
       <dl className="ei-detail-grid">
         <div><dt>Vị trí</dt><dd>{selected.roomCode || selected.location || '—'}</dd></div>
         <div><dt>Mức độ / Ưu tiên</dt><dd>{severityLabels[selected.severity] || '—'} / {priorityLabels[selected.priority] || '—'}</dd></div>
         <div><dt>Ngày báo cáo</dt><dd>{incidentDateTime(selected.createdAt)}</dd></div>
         <div><dt>Người báo</dt><dd>{selected.reporterName || '—'}</dd></div>
         <div className="ei-detail-wide"><dt>Mô tả</dt><dd className="ei-detail-text">{selected.description}</dd></div>
       </dl>
     </section>
     {!canAssess && error && <p className="ei-error" role="alert">{error}</p>}
     <section className={`ei-detail-section${canAssess ? ' ei-assessment' : ''}`} aria-labelledby="ei-plan-title">
       <header className="ei-section-heading"><h3 id="ei-plan-title">Đánh giá và kế hoạch xử lý</h3></header>
       {assessmentNotice && <p className="ei-assessment-success" role="status">{assessmentNotice}</p>}
       {canAssess ? <IncidentAssessmentForm key={selected.id} incident={selected} busy={busy} error={error} onSave={saveAssessment} /> : <dl className="ei-detail-grid">
         <div><dt>Phương án xử lý</dt><dd>{planLabels[selected.handlingPlan] || 'Chưa có phương án'}</dd></div>
         <div><dt>Ngày dự kiến hoàn thành</dt><dd>{formatDateLabel(selected.expectedCompletionOn)}</dd></div>
         <div><dt>Đơn vị sửa chữa/thay thế</dt><dd>{selected.serviceProvider || 'Chưa phân công'}</dd></div>
         <div><dt>Chi phí dự kiến</dt><dd>{plannedCost(selected) == null ? '—' : incidentMoney(plannedCost(selected))}</dd></div>
         <div className="ei-detail-wide"><dt>Đánh giá</dt><dd className="ei-detail-text">{selected.assessmentNote || 'Chưa đánh giá'}</dd></div>
       </dl>}
       {((!canAssess && selected.replacementAssetName) || selected.replacementDetails || selected.proposedSolution || selected.closedBy) && <dl className="ei-detail-grid ei-plan-context">
         {((!canAssess && selected.replacementAssetName) || selected.replacementDetails) && <div className="ei-detail-wide">
           <dt>Thông tin thiết bị thay thế</dt>
           {!canAssess && selected.replacementAssetName && <dd>{selected.replacementAssetCode} · {selected.replacementAssetName}</dd>}
           {selected.replacementDetails && <dd className="ei-detail-text">{selected.replacementDetails}</dd>}
         </div>}
         {selected.proposedSolution && <div className="ei-detail-wide"><dt>Đề xuất</dt><dd className="ei-detail-text">{selected.proposedSolution}</dd></div>}
         {selected.closedBy && <div className="ei-detail-wide"><dt>Người đóng</dt><dd>{selected.closedBy.slice(0, 8)}{selected.closedAt && ' · ' + incidentDateTime(selected.closedAt)}</dd></div>}
       </dl>}
     </section>
     {(selected.outcome || selected.actualCost != null) && <section className="ei-detail-section" aria-labelledby="ei-repair-title">
       <header className="ei-section-heading"><h3 id="ei-repair-title">Kết quả sửa chữa</h3></header>
       <dl className="ei-detail-grid">
         <div><dt>Ngày hoàn tất</dt><dd>{formatDateLabel(selected.completedOn)}</dd></div>
         <div><dt>Chi phí thực tế</dt><dd>{selected.actualCost == null ? '—' : incidentMoney(selected.actualCost)}</dd></div>
         {selected.vendorName && <div><dt>Đơn vị sửa chữa</dt><dd>{selected.vendorName}</dd></div>}
         {selected.outcome && <div className="ei-detail-wide"><dt>Kết quả</dt><dd className="ei-detail-text">{selected.outcome}</dd></div>}
       </dl>
       {selected.outcome && <div className="ei-repair-documents">
         <h4>Chứng từ sửa chữa</h4>
         <div className="ei-doc-grid">{['invoice', 'transfer-proof'].map((kind) => {
           const doc = repairDocs[kind];
           return <div className="ei-doc-preview" key={kind}>
             <strong>{kind === 'invoice' ? 'Hóa đơn sửa chữa' : 'Chứng từ chuyển khoản'}</strong>
             {doc?.url ? <>
               {doc.mimeType?.startsWith('image/') && <a href={doc.url} target="_blank" rel="noreferrer"><img src={doc.url} alt={doc.name} /></a>}
               {doc.mimeType === 'application/pdf' && <iframe title={doc.name} src={doc.url} />}
               <a href={doc.url} download>{doc.name} · Mở/tải</a>
             </> : <small>{repairDocsLoading ? 'Đang tải chứng từ…' : doc?.error ? 'Không tải được chứng từ' : 'Chưa có chứng từ'}</small>}
           </div>;
         })}</div>
       </div>}
     </section>}
   </div>
 </Drawer>}
 {isBranchManager && (
   <IncidentActionDialog
     action={incidentAction}
     incident={selected}
     statusLabel={labels[selected?.status] || selected?.status}
     busy={busy}
     error={actionError}
     onClose={() => setIncidentAction(null)}
     onSave={saveIncidentAction}
   />
 )}
 <ToastStack notice={notice} error={!selected && !mode ? error : ''} onCloseError={() => setError('')} onCloseNotice={() => setNotice('')} />

 </div>
}
