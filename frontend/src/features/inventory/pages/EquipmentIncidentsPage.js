import AttachmentInput from '../../../shared/components/AttachmentInput';
/* global BigInt */
import { PaginatedTable } from '../../../shared/components/Pagination';
/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: TrongNV
 * Created: 28/10
 * Description: Màn hình báo cáo, theo dõi, đánh giá và ghi kết quả sửa chữa thiết bị UC70–UC73.
 */
import {useCallback,useEffect,useId,useRef,useState} from 'react';
import { ToastStack } from '../../../shared/components/Feedback';
import { Button } from '../../../shared/components/Controls';
import { Drawer } from '../../../shared/components/Overlays';
import { formatDateLabel } from '../../../shared/utils/dateLabel';
import MoneyInput from '../../../shared/components/MoneyInput';
import apiClient from '../../../api/client';
import IncidentAssetPicker from '../components/IncidentAssetPicker';
import IncidentAssessmentForm from '../components/IncidentAssessmentForm';
import IncidentRepairForm from '../components/IncidentRepairForm';
import IncidentDateInput, { incidentDateIso, incidentToday } from '../components/IncidentDateInput';
import {equipmentIncidentApi} from '../services/equipmentIncidentApi';
import './equipment-incidents.css';
import './equipment-harmony.css';
const blank={assetId:'',description:'',roomUnusable:false,severity:'',priority:'NORMAL'};
const severityLabels={LOW:'Thấp',MEDIUM:'Trung bình',HIGH:'Cao',CRITICAL:'Nghiêm trọng'};
const priorityLabels={LOW:'Thấp',NORMAL:'Bình thường',HIGH:'Cao',URGENT:'Khẩn cấp'};
const labels={REPORTED:'Chờ duyệt',WAITING_APPROVAL:'Chờ duyệt',REJECTED:'Bị từ chối',ASSESSED:'Đã duyệt',IN_PROGRESS:'Đang xử lý',VERIFIED:'Đã lưu kết quả',CLOSED:'Đã hoàn tất'};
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
 const [notice, setNotice] = useState('');
 const [assessmentNotice, setAssessmentNotice] = useState('');
 const [editingAssessment, setEditingAssessment] = useState(false);
 const [repairOpen, setRepairOpen] = useState(false);
 const [severityMissing, setSeverityMissing] = useState(false);
 const severityErrorId = useId();
 const listRequest = useRef(0);
 const searchRef = useRef(null);
 const role=headOffice?'HEAD_OFFICE_MANAGER':user?.role;
 const isBranchManager = role === 'BRANCH_MANAGER';
 const isReceptionist = role === 'RECEPTIONIST';
 const canReview = isBranchManager && pendingStatuses.includes(selected?.status);
 const canAssess = isBranchManager && ['IN_PROGRESS', 'ASSESSED'].includes(selected?.status);
 const hasAssessment = Boolean(selected?.assessmentNote && selected?.handlingPlan);
 const showAssessmentForm = canAssess && (!hasAssessment || editingAssessment);
 const canRecordRepair = canAssess && hasAssessment && ['REPAIR', 'REPLACE'].includes(selected.handlingPlan);
 const hasSavedRepair = Boolean(selected?.repairVersion || selected?.outcome || selected?.actualCost != null);
 const canEditRepair = isBranchManager && Boolean(selected?.repairVersion) && ['VERIFIED', 'CLOSED'].includes(selected.status);
 const filteredRows = incidentDateIso(date) ? rows.filter((row) => formatDateLabel(row.createdAt) === date) : rows;
 useEffect(()=>{if(headOffice)apiClient.get('/head-office/branches').then(response=>setBranches(response.data||[])).catch(e=>setError(errorText(e)))},[headOffice]);
 // UC-72: Tải kết quả tìm kiếm/lọc theo cơ sở và trạng thái được chọn.
 const load = useCallback(async () => {
   const request = ++listRequest.current;
   try {
     const params = { search, status, ...(headOffice && branchId ? { branchId } : {}) };
     const incidents = await equipmentIncidentApi.list(params, role);
     if (request === listRequest.current) setRows(incidents);
   } catch (e) {
     if (request === listRequest.current) setError(errorText(e));
   }
 }, [search, status, headOffice, branchId, role]);
 useEffect(()=>{load()},[load]);
 useEffect(() => {
   if (notice && !selected) searchRef.current?.focus({ preventScroll: true });
 }, [notice, selected]);
 useEffect(()=>{if(headOffice&&initialBranchId)setBranchId(initialBranchId)},[headOffice,initialBranchId]);
 useEffect(()=>{if(initialIncidentId){const incident=rows.find(row=>String(row.id)===String(initialIncidentId));if(incident)setSelected(incident)}},[initialIncidentId,rows]);
 useEffect(()=>{let active=true;const urls=[];setRepairDocs({});if(!selected?.id||!hasSavedRepair){setRepairDocsLoading(false);return()=>{active=false}}setRepairDocsLoading(true);Promise.all(['invoice','transfer-proof'].map(async kind=>{try{const response=await equipmentIncidentApi.document(selected.id,kind,role);if(!active)return;const url=URL.createObjectURL(response.data);urls.push(url);setRepairDocs(current=>({...current,[kind]:{url,mimeType:response.data.type,name:kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}}))}catch{if(active)setRepairDocs(current=>({...current,[kind]:{error:true,name:kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}}))}})).finally(()=>{if(active)setRepairDocsLoading(false)});return()=>{active=false;urls.forEach(url=>URL.revokeObjectURL(url))}},[selected?.id,selected?.repairVersion,hasSavedRepair,role]);
 // UC-70/BR-41: Chỉ cho chọn tài sản đang hoạt động thuộc cơ sở phiên hiện tại.
 const openCreate = () => {
   setMode('create');
   setSelected(null);
   setSeverityMissing(false);
   setForm(isReceptionist ? { ...blank } : {
     ...blank, handlingPlan: 'REPAIR', replacementDetails: '', proposedSolution: '',
     expectedCompletionOn: '', serviceProvider: '', estimatedCost: '',
   });
   setAssets([]);
   setAssetsLoading(true);
   setError('');
 };
 useEffect(() => {
   if (mode !== 'create') return;
   let active = true;
   equipmentIncidentApi.assets(role)
     .then(items => { if (active) setAssets(items || []); })
     .catch(e => { if (active) setError(errorText(e)); })
     .finally(() => { if (active) setAssetsLoading(false); });
   return () => { active = false; };
 }, [mode, role]);
 // UC-70/BR-115/BR-116: Gửi báo cáo và chứng cứ tùy chọn để máy chủ xác minh loại file/dung lượng.
 const submit = async (event) => {
   event.preventDefault();
   if (busy || assetsLoading || !assets.some(asset => asset.id === form.assetId)) return;
   if (!form.severity) {
     setSeverityMissing(true);
     return;
   }
   setBusy(true);
   setError('');
   try {
     const { evidence, ...command } = form;
     if (!isReceptionist) {
       command.expectedCompletionOn = incidentDateIso(command.expectedCompletionOn);
       if (command.expectedCompletionOn && command.expectedCompletionOn < incidentToday()) {
         setError('Ngày dự kiến hoàn thành phải từ hôm nay trở đi.');
         return;
       }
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
 async function submitRepair(command, invoice, transferProof) {
   if (busy) return;
   setBusy(true);
   setError('');
   try {
     // Dùng phiên bản hiện tại khi sửa kết quả nghiệm thu để API phát hiện cập nhật từ người khác.
     const { data } = canEditRepair
       ? await equipmentIncidentApi.updateRepair(selected.id, selected.repairVersion, command, invoice, transferProof)
       : await equipmentIncidentApi.repair(selected.id, command, invoice, transferProof);
     setRepairOpen(false);
     setSelected({ ...selected, ...command, ...data, status: canEditRepair ? selected.status : 'VERIFIED' });
     setNotice(canEditRepair ? 'Đã cập nhật kết quả sửa chữa.' : 'Lưu kết quả thành công.');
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
       handlingPlan: command.plan, assessmentNote: command.note, status: command.plan === 'NO_ACTION' ? 'CLOSED' : 'ASSESSED',
       replacementAssetId: command.replacementAssetId,
       replacementAssetCode: replacement?.code, replacementAssetName: replacement?.name,
     });
     setAssessmentNotice(command.plan === 'NO_ACTION' ? 'Lưu kết quả thành công.' : 'Đã lưu đánh giá và kế hoạch xử lý.');
     setEditingAssessment(false);
     setRepairOpen(['REPAIR', 'REPLACE'].includes(command.plan));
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
   setNotice('');
   setAssessmentNotice('');
   setEditingAssessment(false);
   setRepairOpen(false);
   setSelected(incident);
 }

 const branchName=headOffice?(branchId?(branches.find(branch=>(branch.id||branch.branchId)===branchId)?.name||branches.find(branch=>(branch.id||branch.branchId)===branchId)?.branchName||'Cơ sở đã chọn'):'Tất cả cơ sở'):user?.branchName||'Cơ sở được phân quyền';
 return <div className="equipment-incidents"><div className="ei-heading"><div><h1>Sự cố thiết bị</h1></div>{!headOffice&&<button type="button" className="ei-primary" onClick={openCreate}>＋ Báo sự cố</button>}</div>
 <section className="ei-filters"><label>Tìm kiếm<input ref={searchRef} placeholder="Tìm mã, thiết bị hoặc nội dung..." value={search} onChange={e=>setSearch(e.target.value)}/></label><label>Trạng thái<select value={status} onChange={e=>setStatus(e.target.value)}><option value="">Tất cả trạng thái</option>{Object.entries(labels).map(([k,v])=><option value={k} key={k}>{v}</option>)}</select></label>{headOffice&&<label>Cơ sở<select value={branchId} onChange={e=>setBranchId(e.target.value)}><option value="">Tất cả cơ sở</option>{branches.map(branch=><option key={branch.id||branch.branchId} value={branch.id||branch.branchId}>{branch.name||branch.branchName}</option>)}</select></label>}<label>Ngày báo cáo<IncidentDateInput value={date} onDateChange={setDate} /></label><small>Phạm vi: {branchName} · {filteredRows.length} bản ghi</small></section>
 {error&&!mode&&<p className="ei-error" role="alert">{error}</p>}
 <div className="ei-table-wrap">
   <PaginatedTable pageSize={15} keepPageOnUpdate resetKey={JSON.stringify([search, status, date, branchId])} paginationLabel="Phân trang sự cố">
     <thead><tr><th>Thiết bị</th>{headOffice && <th>Cơ sở</th>}<th>Vị trí</th><th>Mức độ / Ưu tiên</th><th>Chi phí</th><th>Đơn vị sửa chữa/thay thế</th><th>Thời gian</th><th>Trạng thái</th></tr></thead>
     <tbody>
       {filteredRows.map((incident) => <tr key={incident.id} onClick={() => openDetails(incident)}>
         <td><button type="button" className="ei-details-link" onClick={(event) => { event.stopPropagation(); openDetails(incident); }}>{incident.assetName}</button></td>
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
 {mode === 'create' && <div className="ei-overlay" onMouseDown={e=>e.target===e.currentTarget&&setMode('')}><aside className="ei-drawer"><header><div><h2>Báo sự cố thiết bị</h2><p>{branchName}</p></div><button onClick={()=>setMode('')} aria-label="Đóng">×</button></header><form onSubmit={submit}><div className="ei-fields">
   <IncidentAssetPicker assets={assets} loading={assetsLoading} value={form.assetId}
     onChange={assetId => setForm(current => ({ ...current, assetId }))} />
   {!assetsLoading && !assets.length && !error && <p className="wide ei-error" role="alert">Cơ sở chưa có thiết bị đang hoạt động để báo sự cố. Vui lòng nhờ quản lý cơ sở kiểm tra danh sách thiết bị.</p>}
   <label className="wide">Mô tả sự cố *
     <textarea required rows="4" value={form.description} onChange={e => setForm({ ...form, description: e.target.value })} />
   </label>
   <div>
     <label>Mức độ nghiêm trọng *
       <select required value={form.severity} aria-invalid={severityMissing || undefined}
         aria-describedby={severityMissing ? severityErrorId : undefined}
         onInvalid={() => setSeverityMissing(true)}
         onChange={event => {
           setForm({ ...form, severity: event.target.value });
           setSeverityMissing(false);
         }}>
         <option value="" disabled>Chọn mức độ</option>
         {Object.entries(severityLabels).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
       </select>
     </label>
     {severityMissing && <p id={severityErrorId} className="ei-error" role="alert">Vui lòng chọn mức độ nghiêm trọng.</p>}
   </div>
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
     <AttachmentInput file={form.evidence ?? null} accept="image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf"
       aria-describedby="ei-report-evidence-hint" onChange={e => setForm({ ...form, evidence: e.target.files?.[0] || null })} />
     <small id="ei-report-evidence-hint">Tối đa 20 MB{!isReceptionist && ' · tối đa 5 ảnh mỗi báo cáo'}</small>
   </label>
   <label className="ei-check">
     <input type="checkbox" checked={form.roomUnusable} onChange={e => setForm({ ...form, roomUnusable: e.target.checked })} />
     Sự cố khiến phòng không thể phục vụ
   </label>
</div>{error&&<p className="ei-error" role="alert">{error}</p>}<footer><button type="button" onClick={()=>setMode('')}>Quay lại</button>
<button className="ei-primary" disabled={busy||assetsLoading||!assets.length}>{busy?'Đang lưu…':'Gửi báo cáo'}</button></footer></form></aside></div>}


 {selected && !mode && <Drawer
   open
   title="Chi tiết sự cố"
   className="ei-incident-drawer"
   closeDisabled={busy}
   onClose={() => { setSelected(null); setNotice(''); }}
   footer={<>
     {isReceptionist && !['CLOSED', 'VERIFIED', 'REJECTED'].includes(selected.status) && <Button variant="secondary" disabled={busy} onClick={suggestPlan}>Đề xuất thêm</Button>}
     {canReview && <>
       <Button loading={busy} onClick={() => reviewReport(true)}>{busy ? 'Đang lưu…' : 'Duyệt báo cáo'}</Button>
       <Button variant="secondary" disabled={busy} onClick={() => reviewReport(false)}>Từ chối</Button>
     </>}
     <Button variant="secondary" disabled={busy} onClick={() => { setSelected(null); setNotice(''); }}>Đóng</Button>
   </>}
 >
   <div className="ei-incident-detail">
     {notice && <p className="ei-assessment-success" role="status">{notice}</p>}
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
         {selected.roomUnusable && <div><dt>Ảnh hưởng</dt><dd>Phòng không thể phục vụ</dd></div>}
         <div className="ei-detail-wide"><dt>Mô tả</dt><dd className="ei-detail-text">{selected.description}</dd></div>
       </dl>
     </section>
     {!showAssessmentForm && !repairOpen && error && <p className="ei-error" role="alert">{error}</p>}
     <section className={`ei-detail-section${canAssess ? ' ei-assessment' : ''}`} aria-labelledby="ei-plan-title">
       <header className="ei-section-heading">
         <h3 id="ei-plan-title">Đánh giá và kế hoạch xử lý</h3>
         {canAssess && hasAssessment && !showAssessmentForm && <Button variant="secondary" size="sm" disabled={busy} onClick={() => { setError(''); setEditingAssessment(true); setRepairOpen(false); }}>Sửa đánh giá</Button>}
       </header>
       {assessmentNotice && <p className="ei-assessment-success" role="status">{assessmentNotice}</p>}
       {showAssessmentForm ? <IncidentAssessmentForm key={selected.id} incident={selected} busy={busy} error={error} onSave={saveAssessment} /> : <dl className="ei-detail-grid">
         <div><dt>Phương án xử lý</dt><dd>{planLabels[selected.handlingPlan] || 'Chưa có phương án'}</dd></div>
         <div><dt>Ngày dự kiến hoàn thành</dt><dd>{formatDateLabel(selected.expectedCompletionOn)}</dd></div>
         <div><dt>Đơn vị sửa chữa/thay thế</dt><dd>{selected.serviceProvider || 'Chưa phân công'}</dd></div>
         <div><dt>Chi phí dự kiến</dt><dd>{plannedCost(selected) == null ? '—' : incidentMoney(plannedCost(selected))}</dd></div>
         <div className="ei-detail-wide"><dt>Đánh giá</dt><dd className="ei-detail-text">{selected.assessmentNote || 'Chưa đánh giá'}</dd></div>
       </dl>}
       {((!showAssessmentForm && selected.replacementAssetName) || selected.replacementDetails || selected.proposedSolution) && <dl className="ei-detail-grid ei-plan-context">
         {((!showAssessmentForm && selected.replacementAssetName) || selected.replacementDetails) && <div className="ei-detail-wide">
           <dt>Thông tin thiết bị thay thế</dt>
           {!showAssessmentForm && selected.replacementAssetName && <dd>{selected.replacementAssetCode} · {selected.replacementAssetName}</dd>}
           {selected.replacementDetails && <dd className="ei-detail-text">{selected.replacementDetails}</dd>}
         </div>}
         {selected.proposedSolution && <div className="ei-detail-wide"><dt>Đề xuất</dt><dd className="ei-detail-text">{selected.proposedSolution}</dd></div>}
       </dl>}
     </section>
     {(hasSavedRepair || (canRecordRepair && !showAssessmentForm)) && <section className="ei-detail-section" aria-labelledby="ei-repair-title">
       <header className="ei-section-heading">
         <h3 id="ei-repair-title">Kết quả sửa chữa</h3>
         {canEditRepair && !repairOpen && <Button variant="secondary" size="sm" disabled={busy} onClick={() => {
           setError(''); setNotice(''); setRepairOpen(true);
         }}>Sửa kết quả</Button>}
       </header>
       {repairOpen ? <IncidentRepairForm key={selected.id} incident={selected} editing={canEditRepair} busy={busy} error={error}
         onSave={submitRepair} onClose={() => { setError(''); setRepairOpen(false); }} />
         : hasSavedRepair ? <>
       <dl className="ei-detail-grid">
         <div><dt>Ngày hoàn tất</dt><dd>{formatDateLabel(selected.completedOn)}</dd></div>
         <div><dt>Chi phí thực tế</dt><dd>{selected.actualCost == null ? '—' : incidentMoney(selected.actualCost)}</dd></div>
         {selected.vendorName && <div><dt>Đơn vị sửa chữa</dt><dd>{selected.vendorName}</dd></div>}
         {['IN_USE', 'REPAIRING', 'BROKEN'].includes(selected.assetCondition) && <div><dt>Tình trạng thiết bị</dt>
           <dd>{selected.assetCondition === 'IN_USE' ? 'Sẵn sàng sử dụng' : 'Cần sửa tiếp'}</dd></div>}
         {selected.outcome && <div className="ei-detail-wide"><dt>Kết quả</dt><dd className="ei-detail-text">{selected.outcome}</dd></div>}
       </dl>
       <div className="ei-repair-documents">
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
       </div>
       </> : <Button disabled={busy} onClick={() => { setError(''); setRepairOpen(true); }}>Cập nhật kết quả sửa chữa</Button>}
     </section>}
   </div>
 </Drawer>}
 <ToastStack notice={selected ? '' : notice} error={!selected && !mode ? error : ''} onCloseError={() => setError('')} onCloseNotice={() => setNotice('')} />

 </div>
}
