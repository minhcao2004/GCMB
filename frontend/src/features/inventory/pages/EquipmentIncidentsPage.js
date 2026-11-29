import { PaginatedTable, PaginatedList } from '../../../shared/components/Pagination';
/**
 * Copyright (c) 2026 SEP490-G12.
 * Author: TrongNV
 * Created: 28/10
 * Description: Màn hình báo cáo, theo dõi, đánh giá và ghi kết quả sửa chữa thiết bị UC70–UC73.
 */
import {useCallback,useEffect,useRef,useState} from 'react';
import { ToastStack } from '../../../shared/components/Feedback';
import MoneyInput from '../../../shared/components/MoneyInput';
import apiClient from '../../../api/client';
import IncidentActionDialog from '../components/IncidentActionDialog';
import {equipmentIncidentApi} from '../services/equipmentIncidentApi';
import './equipment-incidents.css';
import './equipment-harmony.css';
const blank={assetId:'',description:'',roomUnusable:false,severity:'MEDIUM',priority:'NORMAL',expectedCompletionOn:'',handlingPlan:'REPAIR',serviceProvider:'',replacementDetails:'',estimatedCost:'',proposedSolution:''};
const severityLabels={LOW:'Thấp',MEDIUM:'Trung bình',HIGH:'Cao',CRITICAL:'Nghiêm trọng'};
const priorityLabels={LOW:'Thấp',NORMAL:'Bình thường',HIGH:'Cao',URGENT:'Khẩn cấp'};
const labels={REPORTED:'Chờ duyệt',WAITING_APPROVAL:'Chờ duyệt',REJECTED:'Bị từ chối',ASSESSED:'Đã duyệt',IN_PROGRESS:'Đang xử lý',VERIFIED:'Hoàn tất chờ đóng',CLOSED:'Đã đóng'};
// BR-111: Hiển thị lỗi kiểm tra nghiệp vụ trả về từ máy chủ.
const errorText=e=>e.response?.data?.detail||e.response?.data?.message||e.response?.data?.errors?.form||'Không thể hoàn tất thao tác.';
// UC-70–UC-73: Giao diện báo cáo, tra cứu, đánh giá và nghiệm thu sự cố theo cơ sở.
export default function EquipmentIncidentsPage({user,headOffice=false,initialIncidentId='',initialBranchId=''}){
 const [rows,setRows]=useState([]),[assets,setAssets]=useState([]),[search,setSearch]=useState(''),[status,setStatus]=useState(''),[date,setDate]=useState('');
 const [mode,setMode]=useState(''),[selected,setSelected]=useState(null),[form,setForm]=useState(blank),[busy,setBusy]=useState(false),[assetsLoading,setAssetsLoading]=useState(false),[error,setError]=useState('');
 const [branches,setBranches]=useState([]),[branchId,setBranchId]=useState(headOffice?(initialBranchId||''):user?.branchId||''),[history,setHistory]=useState([]),[repairDocs,setRepairDocs]=useState({}),[repairDocsLoading,setRepairDocsLoading]=useState(false);
 const [incidentAction, setIncidentAction] = useState(null);
 const [actionError, setActionError] = useState('');
 const [notice, setNotice] = useState('');
 const searchRef = useRef(null);
 const role=headOffice?'HEAD_OFFICE_MANAGER':user?.role;
 const isBranchManager = role === 'BRANCH_MANAGER';
 const canCloseIncident = isBranchManager && (selected?.status === 'VERIFIED'
   || (selected?.status === 'ASSESSED' && ['NO_ACTION', 'REPLACE'].includes(selected.handlingPlan)));
 const filteredRows = date ? rows.filter((row) => row.createdAt?.startsWith(date)) : rows;
 useEffect(()=>{if(headOffice)apiClient.get('/head-office/branches').then(response=>setBranches(response.data||[])).catch(e=>setError(errorText(e)))},[headOffice]);
 // UC-72: Tải kết quả tìm kiếm/lọc theo cơ sở và trạng thái được chọn.
 const load=useCallback(async()=>{try{const params={search,status};if(headOffice&&branchId)params.branchId=branchId;setRows(await equipmentIncidentApi.list(params,role))}catch(e){setError(errorText(e))}},[search,status,headOffice,branchId,role]);
 useEffect(()=>{load()},[load]);
 useEffect(() => {
   if (notice) searchRef.current?.focus({ preventScroll: true });
 }, [notice]);
 useEffect(()=>{if(headOffice&&initialBranchId)setBranchId(initialBranchId)},[headOffice,initialBranchId]);
 useEffect(()=>{if(initialIncidentId){const incident=rows.find(row=>String(row.id)===String(initialIncidentId));if(incident)setSelected(incident)}},[initialIncidentId,rows]);
 useEffect(()=>{if(selected?.id)equipmentIncidentApi.history(selected.id,role).then(setHistory).catch(()=>setHistory([]));else setHistory([])},[selected?.id,role]);
 useEffect(()=>{let active=true;const urls=[];setRepairDocs({});if(!selected?.id||!selected?.outcome){setRepairDocsLoading(false);return()=>{active=false}}setRepairDocsLoading(true);Promise.all(['invoice','transfer-proof'].map(async kind=>{try{const response=await equipmentIncidentApi.document(selected.id,kind,role);if(!active)return;const url=URL.createObjectURL(response.data);urls.push(url);setRepairDocs(current=>({...current,[kind]:{url,mimeType:response.data.type,name:kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}}))}catch{if(active)setRepairDocs(current=>({...current,[kind]:{error:true,name:kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}}))}})).finally(()=>{if(active)setRepairDocsLoading(false)});return()=>{active=false;urls.forEach(URL.revokeObjectURL)}},[selected?.id,selected?.outcome,role]);
 // UC-70/BR-41: Chỉ cho chọn tài sản đang hoạt động thuộc cơ sở phiên hiện tại.
 const openCreate=()=>{setMode('create');setSelected(null);setForm({...blank});setAssets([]);setAssetsLoading(true);setError('');equipmentIncidentApi.assets(role).then(setAssets).catch(e=>setError(errorText(e))).finally(()=>setAssetsLoading(false))};
 // BR-110: Nạp tài sản trong cơ sở trước khi chọn thiết bị thay thế đã đăng ký.
 const openAssessment=async()=>{setForm({plan:'',note:'',replacementAssetId:''});setError('');try{setAssets(await equipmentIncidentApi.assets('BRANCH_MANAGER'));setMode('assess')}catch(e){setError(errorText(e))}};
 // UC-70/BR-115/BR-116: Gửi báo cáo và chứng cứ tùy chọn để máy chủ xác minh loại file/dung lượng.
 const submit=async e=>{e.preventDefault();setBusy(true);setError('');try{const {evidence,...command}=form;command.estimatedCost=command.estimatedCost===''?null:Number(command.estimatedCost);await equipmentIncidentApi.create(command,evidence,role);setMode('');await load()}catch(x){setError(errorText(x))}finally{setBusy(false)}};
 // UC-71/UC-73: Lưu đánh giá hoặc kết quả sửa chữa theo quyền quản lý cơ sở.
 const submitAction=async e=>{e.preventDefault();setBusy(true);setError('');try{if(mode==='assess')await equipmentIncidentApi.assess(selected.id,form);else {const {invoice,transferProof,...command}=form;await equipmentIncidentApi.repair(selected.id,command,invoice,transferProof)}setMode('');setSelected(null);await load()}catch(x){setError(errorText(x))}finally{setBusy(false)}};

 const quickAction=async(type)=>{const note=window.prompt(type==='suggest'?'Đề xuất phương án xử lý:':type==='approve'?'Ghi chú duyệt:':'Lý do từ chối:');if(!note?.trim())return;try{if(type==='suggest')await equipmentIncidentApi.suggest(selected.id,note);else await equipmentIncidentApi.review(selected.id,type==='approve',note);setSelected(null);await load()}catch(e){setError(errorText(e))}};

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
     setNotice(closing ? 'Đã đóng sự cố.' : 'Đã lưu tiến trình xử lý.');
     void load();
   } catch (requestError) {
     setActionError(errorText(requestError));
   } finally {
     setBusy(false);
   }
 }


 const quickAction=async(type)=>{const note=window.prompt(type==='suggest'?'Đề xuất phương án xử lý:':type==='approve'?'Ghi chú duyệt:':type==='reject'?'Lý do từ chối:':'Ghi nhận tiến trình:');if(!note?.trim())return;const expected=type==='progress'?window.prompt('Ngày dự kiến hoàn tất (YYYY-MM-DD):',selected.expectedCompletionOn||''):selected.expectedCompletionOn;try{if(type==='approve'||type==='reject')await equipmentIncidentApi.review(selected.id,type==='approve',note);else if(type==='suggest')await equipmentIncidentApi.suggest(selected.id,note);else await equipmentIncidentApi.progress(selected.id,{status:'IN_PROGRESS',note,expectedCompletionOn:expected||null});setSelected(null);await load()}catch(e){setError(errorText(e))}};

 const closeIncident = async () => {
   if (busy || !canCloseIncident) return;
   setBusy(true);
   setError('');
   try {
     await equipmentIncidentApi.close(selected.id, 'Đã đóng sự cố.');
     setSelected(null);
     await load();
   } catch (e) {
     setError(errorText(e));
   } finally {
     setBusy(false);
   }
 };

 const branchName=headOffice?(branchId?(branches.find(branch=>(branch.id||branch.branchId)===branchId)?.name||branches.find(branch=>(branch.id||branch.branchId)===branchId)?.branchName||'Cơ sở đã chọn'):'Tất cả cơ sở'):user?.branchName||'Cơ sở được phân quyền';
 return <div className="equipment-incidents"><div className="ei-heading"><div><h1>Sự cố thiết bị</h1></div>{!headOffice&&<button type="button" className="ei-primary" onClick={openCreate}>＋ Báo sự cố</button>}</div>
 <section className="ei-filters"><label>Tìm kiếm<input ref={searchRef} placeholder="Tìm mã, thiết bị hoặc nội dung..." value={search} onChange={e=>setSearch(e.target.value)}/></label><label>Trạng thái<select value={status} onChange={e=>setStatus(e.target.value)}><option value="">Tất cả trạng thái</option>{Object.entries(labels).map(([k,v])=><option value={k} key={k}>{v}</option>)}</select></label>{headOffice&&<label>Cơ sở<select value={branchId} onChange={e=>setBranchId(e.target.value)}><option value="">Tất cả cơ sở</option>{branches.map(branch=><option key={branch.id||branch.branchId} value={branch.id||branch.branchId}>{branch.name||branch.branchName}</option>)}</select></label>}<label>Ngày báo cáo<input type="date" value={date} onChange={e=>setDate(e.target.value)}/></label><small>Phạm vi: {branchName} · {filteredRows.length} bản ghi</small></section>
 {error&&!mode&&<p className="ei-error" role="alert">{error}</p>}
 <div className="ei-table-wrap"><PaginatedTable pageSize={5}><thead><tr><th>Mã / thiết bị</th>{headOffice&&<th>Cơ sở</th>}<th>Vị trí</th><th>Severity / Priority</th><th>Chi phí</th><th>Đơn vị sửa chữa/thay thế</th><th>Thời gian</th><th>Trạng thái</th></tr></thead><tbody>{rows.filter(x=>!date||x.createdAt?.startsWith(date)).map(x=><tr key={x.id} onClick={()=>setSelected(x)}><td><strong>{x.id?.slice(0,8).toUpperCase()}</strong><small>{x.assetCode} · {x.assetName}</small></td>{headOffice&&<td>{x.branchName}</td>}<td>{x.roomCode||x.location||'—'}</td><td>{x.severity} / {x.priority}<small>{x.handlingPlan==='REPLACE'?'Thay thế':'Sửa chữa'} · Hạn: {x.expectedCompletionOn||'—'}</small></td><td>{x.actualCost!=null?`${Number(x.actualCost).toLocaleString('vi-VN')} ₫`:x.estimatedCost!=null?`Dự kiến ${Number(x.estimatedCost).toLocaleString('vi-VN')} ₫`:'Chưa có'}</td><td>{x.vendorName||x.serviceProvider||'Chưa phân công'}</td><td>{x.createdAt?new Date(x.createdAt).toLocaleString('vi-VN',{dateStyle:'short',timeStyle:'short'}):'—'}</td><td><span className={`ei-status ${x.status?.toLowerCase()}`}>{labels[x.status]||x.status}</span><small>{x.outcome||x.assessmentNote||"Chưa cập nhật tiến trình"}</small></td></tr>)}{!rows.length&&<tr><td colSpan={headOffice?8:7} className="ei-empty">Chưa có sự cố phù hợp.</td></tr>}</tbody></PaginatedTable></div><p className="ei-footnote">Lịch sử sự cố được lưu cùng thiết bị · {headOffice?'Đang xem sự cố của mọi cơ sở':'Chỉ thao tác trong cơ sở được phân quyền'}</p>
 {mode&&<div className="ei-overlay" onMouseDown={e=>e.target===e.currentTarget&&setMode('')}><aside className="ei-drawer"><header><div><h2>{mode==='create'?'Báo sự cố thiết bị':mode==='assess'?'Đánh giá & kế hoạch xử lý':'Ghi kết quả sửa chữa'}</h2><p>{branchName}</p></div><button onClick={()=>setMode('')} aria-label="Đóng">×</button></header><form onSubmit={mode==='create'?submit:submitAction}><div className="ei-fields">{mode==='create'?<><label>Thiết bị *<select required disabled={assetsLoading||!assets.length} value={form.assetId} onChange={e=>setForm({...form,assetId:e.target.value})}><option value="">Chọn thiết bị</option>{assets.map(a=><option key={a.id} value={a.id}>{a.code} · {a.name}</option>)}</select></label>{assetsLoading&&<small>Đang tải thiết bị của cơ sở…</small>}{!assetsLoading&&!assets.length&&<p className="ei-error" role="alert">Cơ sở chưa có thiết bị đang hoạt động để báo sự cố. Vui lòng nhờ quản lý cơ sở kiểm tra danh sách thiết bị.</p>}<label className="wide">Mô tả sự cố *<textarea required rows="4" value={form.description} onChange={e=>setForm({...form,description:e.target.value})}/></label><label>Mức độ nghiêm trọng *<select value={form.severity} onChange={e=>setForm({...form,severity:e.target.value})}><option value="LOW">Thấp</option><option value="MEDIUM">Trung bình</option><option value="HIGH">Cao</option><option value="CRITICAL">Nghiêm trọng</option></select></label><label>Mức độ khẩn cấp *<select value={form.priority} onChange={e=>setForm({...form,priority:e.target.value})}><option value="LOW">Thấp</option><option value="NORMAL">Bình thường</option><option value="HIGH">Cao</option><option value="URGENT">Khẩn cấp</option></select></label><label>Phương án xử lý *<select required value={form.handlingPlan} onChange={e=>setForm({...form,handlingPlan:e.target.value})}><option value="REPAIR">Sửa chữa</option><option value="REPLACE">Thay thế</option></select></label><label>Ngày dự kiến hoàn thành *<input type="date" required value={form.expectedCompletionOn||""} onChange={e=>setForm({...form,expectedCompletionOn:e.target.value})}/></label><label className="wide">Đề xuất phương án sửa<textarea rows="3" value={form.proposedSolution} onChange={e=>setForm({...form,proposedSolution:e.target.value})}/></label><label>Chi phí dự kiến<MoneyInput  min="0"  value={form.estimatedCost||""} onValueChange={value =>setForm({...form,estimatedCost:value})}/></label><label>Đơn vị sửa chữa/thay thế *<input required maxLength="200" value={form.serviceProvider||""} onChange={e=>setForm({...form,serviceProvider:e.target.value})}/></label>{form.handlingPlan==="REPLACE"&&<label className="wide">Thiết bị/hạng mục dự kiến thay thế *<textarea required rows="3" value={form.replacementDetails||""} onChange={e=>setForm({...form,replacementDetails:e.target.value})}/></label>}<label>Ảnh/chứng cứ<input type="file" accept="image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf" onChange={e=>setForm({...form,evidence:e.target.files?.[0]||null})}/><small>Tối đa 20 MB · tối đa 5 ảnh mỗi báo cáo</small></label><label className="ei-check"><input type="checkbox" checked={form.roomUnusable} onChange={e=>setForm({...form,roomUnusable:e.target.checked})}/> Sự cố khiến phòng không thể phục vụ</label></>:mode==='assess'?<><label>Phương án *<select required value={form.plan||''} onChange={e=>setForm({...form,plan:e.target.value})}><option value="">Chọn phương án</option><option value="REPAIR">Sửa chữa</option><option value="REPLACE">Thay thế</option><option value="NO_ACTION">Không cần xử lý</option></select></label>{form.plan==='REPLACE'&&<label>Thiết bị thay thế *<select required value={form.replacementAssetId||''} onChange={e=>setForm({...form,replacementAssetId:e.target.value})}><option value="">Chọn thiết bị đã đăng ký</option>{assets.map(a=><option key={a.id} value={a.id}>{a.code} · {a.name}</option>)}</select></label>}<label className="wide">Đánh giá &amp; ghi chú *<textarea required rows="4" value={form.note||''} onChange={e=>setForm({...form,note:e.target.value})}/></label></>:<><label>Đơn vị sửa chữa *<input required value={form.vendorName||''} onChange={e=>setForm({...form,vendorName:e.target.value})}/></label><label>Ngày hoàn tất *<input type="date" required value={form.completedOn||''} onChange={e=>setForm({...form,completedOn:e.target.value})}/></label><label>Chi phí thực tế *<MoneyInput  min="0"  required value={form.actualCost??''} onValueChange={value =>setForm({...form,actualCost:value})}/></label><label>Tình trạng thiết bị *<select required value={form.assetCondition||''} onChange={e=>setForm({...form,assetCondition:e.target.value})}><option value="">Chọn tình trạng</option><option value="IN_USE">Sẵn sàng sử dụng</option><option value="BROKEN">Chưa khắc phục</option><option value="REPAIRING">Cần sửa tiếp</option></select></label><label className="wide">Kết quả sửa chữa *<textarea required rows="4" value={form.outcome||''} onChange={e=>setForm({...form,outcome:e.target.value})}/></label><label>Hóa đơn sửa chữa *<input type="file" required accept="image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf" onChange={e=>setForm({...form,invoice:e.target.files?.[0]||null})}/><small>Ảnh hoặc PDF, tối đa 20 MB</small></label><label>Chứng từ chuyển khoản *<input type="file" required accept="image/jpeg,image/png,image/webp,image/heic,image/heif,application/pdf,.jpg,.jpeg,.png,.webp,.heic,.heif,.pdf" onChange={e=>setForm({...form,transferProof:e.target.files?.[0]||null})}/><small>Ảnh hoặc PDF, tối đa 20 MB</small></label></>}</div>{error&&<p className="ei-error" role="alert">{error}</p>}<footer><button type="button" onClick={()=>setMode('')}>Quay lại</button><button className="ei-primary" disabled={busy||(mode==='create'&&(assetsLoading||!assets.length))}>{busy?'Đang lưu…':mode==='create'?'Gửi báo cáo':mode==='assess'?'Lưu đánh giá':'Lưu kết quả'}</button></footer></form></aside></div>}


 {selected&&!mode&&<div className="ei-overlay" onMouseDown={e=>e.target===e.currentTarget&&setSelected(null)}><aside className="ei-drawer ei-details"><header><div><h2>Chi tiết sự cố</h2><p>{isBranchManager ? selected.assetName : `${selected.assetCode} · ${selected.assetName}`}</p></div><button onClick={()=>setSelected(null)} aria-label="Đóng">×</button></header><div className="ei-detail-body"><span className={`ei-status ${selected.status?.toLowerCase()}`}>{labels[selected.status]||selected.status}</span><p><b>Vị trí</b><br/>{selected.roomCode||selected.location||'—'}</p><p><b>Mô tả</b><br/>{selected.description}</p><p><b>Mức độ / Ưu tiên</b><br/>{severityLabels[selected.severity]||'—'} / {priorityLabels[selected.priority]||'—'}</p><p><b>Phương án đề xuất</b><br/>{selected.handlingPlan==='REPLACE'?'Thay thế':'Sửa chữa'} · Dự kiến {selected.expectedCompletionOn||'—'}</p><p><b>Đơn vị sửa chữa/thay thế</b><br/>{selected.vendorName||selected.serviceProvider||'Chưa phân công'}</p>{selected.replacementDetails&&<p><b>Thông tin thiết bị thay thế</b><br/>{selected.replacementDetails}</p>}<p><b>Đánh giá</b><br/>{selected.assessmentNote||'Chưa đánh giá'}</p>{selected.outcome&&<><p><b>Kết quả sửa chữa</b><br/>{selected.outcome}</p><section className="ei-repair-documents"><b>Chứng từ sửa chữa</b><div className="ei-doc-grid">{['invoice','transfer-proof'].map(kind=>{const doc=repairDocs[kind];return <div className="ei-doc-preview" key={kind}><strong>{kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}</strong>{doc?.url?(doc.mimeType?.startsWith('image/')?<a href={doc.url} target="_blank" rel="noreferrer"><img src={doc.url} alt={doc.name}/></a>:doc.mimeType==='application/pdf'?<iframe title={doc.name} src={doc.url}/>:<a href={doc.url} target="_blank" rel="noreferrer">Mở chứng từ</a>):<small>{repairDocsLoading?'Đang tải chứng từ…':doc?.error?'Không tải được chứng từ':'Chưa có chứng từ'}</small>}{doc?.url&&<a href={doc.url} download>{doc.name} · Mở/tải</a>}</div>})}</div></section></>}{selected.actualCost!=null&&<p><b>Chi phí thực tế</b><br/>{Number(selected.actualCost).toLocaleString('vi-VN')} ₫</p>}{selected.estimatedCost!=null&&<p><b>Chi phí dự kiến</b><br/>{Number(selected.estimatedCost).toLocaleString('vi-VN')} ₫</p>}<section><b>Tiến trình</b>{<PaginatedList pageSize={5}>{history.map(historyItem=><p key={historyItem.id}><small>{new Date(historyItem.createdAt).toLocaleString('vi-VN')} · {historyItem.status} · {historyItem.loggedBy?.slice(0,8)}</small><br/>{historyItem.note}{historyItem.expectedCompletionOn&&<><br/>Dự kiến hoàn tất: {historyItem.expectedCompletionOn}</>}</p>)}</PaginatedList>}{selected.proposedSolution&&<p><b>Đề xuất</b><br/>{selected.proposedSolution}</p>}<p><b>Người báo</b><br/>{selected.reportedBy?.slice(0,8)||'—'}</p>{selected.closedBy&&<p><b>Người đóng</b><br/>{selected.closedBy.slice(0,8)} · {selected.closedAt?new Date(selected.closedAt).toLocaleString('vi-VN'):''}</p>}</section></div>
   <footer>
    {user?.role === 'RECEPTIONIST' && selected.status !== 'CLOSED' && (
      <button onClick={() => quickAction('suggest')}>Đề xuất thêm</button>
    )}
    {isBranchManager && ['WAITING_APPROVAL', 'REPORTED'].includes(selected.status) && (
      <>
        <button className="ei-primary" onClick={() => quickAction('approve')}>Duyệt báo cáo</button>
        <button onClick={() => quickAction('reject')}>Từ chối</button>
      </>
    )}
    {isBranchManager && selected.status === 'IN_PROGRESS' && (
      <button onClick={openAssessment}>Đánh giá &amp; kế hoạch xử lý</button>
    )}
    {isBranchManager && ['IN_PROGRESS', 'ASSESSED'].includes(selected.status) && (
      <button onClick={() => openIncidentAction('progress')}>
        {selected.status === 'ASSESSED' ? 'Bắt đầu xử lý' : 'Ghi tiến trình'}
      </button>
    )}
    {isBranchManager && (selected.status === 'VERIFIED'
      || (selected.status === 'ASSESSED' && ['NO_ACTION', 'REPLACE'].includes(selected.handlingPlan))) && (
      <button className="ei-primary" onClick={() => openIncidentAction('close')}>Đóng sự cố</button>
    )}
    {isBranchManager && selected.status === 'IN_PROGRESS' && (
      <button className="ei-primary" onClick={() => {
        setForm({ vendorName: '', outcome: '', actualCost: '', completedOn: '', assetCondition: '' });
        setMode('repair');
      }}>Cập nhật kết quả / chi phí</button>
    )}
    <button onClick={() => setSelected(null)}>Đóng</button>
   </footer>
 </aside></div>}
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
 <ToastStack notice={notice} onCloseNotice={() => setNotice('')} />

 {selected&&!mode&&<div className="ei-overlay" onMouseDown={e=>e.target===e.currentTarget&&setSelected(null)}><aside className="ei-drawer ei-details"><header><div><h2>Chi tiết sự cố</h2><p>{isBranchManager ? selected.assetName : `${selected.assetCode} · ${selected.assetName}`}</p></div><button onClick={()=>setSelected(null)} aria-label="Đóng">×</button></header><div className="ei-detail-body"><span className={`ei-status ${selected.status?.toLowerCase()}`}>{labels[selected.status]||selected.status}</span><p><b>Vị trí</b><br/>{selected.roomCode||selected.location||'—'}</p><p><b>Mô tả</b><br/>{selected.description}</p><p><b>Mức độ / Ưu tiên</b><br/>{severityLabels[selected.severity]||'—'} / {priorityLabels[selected.priority]||'—'}</p><p><b>Phương án đề xuất</b><br/>{selected.handlingPlan==='REPLACE'?'Thay thế':'Sửa chữa'} · Dự kiến {selected.expectedCompletionOn||'—'}</p><p><b>Đơn vị sửa chữa/thay thế</b><br/>{selected.vendorName||selected.serviceProvider||'Chưa phân công'}</p>{selected.replacementDetails&&<p><b>Thông tin thiết bị thay thế</b><br/>{selected.replacementDetails}</p>}<p><b>Đánh giá</b><br/>{selected.assessmentNote||'Chưa đánh giá'}</p>{selected.outcome&&<><p><b>Kết quả sửa chữa</b><br/>{selected.outcome}</p><section className="ei-repair-documents"><b>Chứng từ sửa chữa</b><div className="ei-doc-grid">{['invoice','transfer-proof'].map(kind=>{const doc=repairDocs[kind];return <div className="ei-doc-preview" key={kind}><strong>{kind==='invoice'?'Hóa đơn sửa chữa':'Chứng từ chuyển khoản'}</strong>{doc?.url?(doc.mimeType?.startsWith('image/')?<a href={doc.url} target="_blank" rel="noreferrer"><img src={doc.url} alt={doc.name}/></a>:doc.mimeType==='application/pdf'?<iframe title={doc.name} src={doc.url}/>:<a href={doc.url} target="_blank" rel="noreferrer">Mở chứng từ</a>):<small>{repairDocsLoading?'Đang tải chứng từ…':doc?.error?'Không tải được chứng từ':'Chưa có chứng từ'}</small>}{doc?.url&&<a href={doc.url} download>{doc.name} · Mở/tải</a>}</div>})}</div></section></>}{selected.actualCost!=null&&<p><b>Chi phí thực tế</b><br/>{Number(selected.actualCost).toLocaleString('vi-VN')} ₫</p>}{selected.estimatedCost!=null&&<p><b>Chi phí dự kiến</b><br/>{Number(selected.estimatedCost).toLocaleString('vi-VN')} ₫</p>}<section><b>Tiến trình</b>{<PaginatedList pageSize={5}>{history.map(historyItem=><p key={historyItem.id}><small>{new Date(historyItem.createdAt).toLocaleString('vi-VN')} · {historyItem.status} · {historyItem.loggedBy?.slice(0,8)}</small><br/>{historyItem.note}{historyItem.expectedCompletionOn&&<><br/>Dự kiến hoàn tất: {historyItem.expectedCompletionOn}</>}</p>)}</PaginatedList>}{selected.proposedSolution&&<p><b>Đề xuất</b><br/>{selected.proposedSolution}</p>}<p><b>Người báo</b><br/>{selected.reporterName || '—'}</p>{selected.closedBy&&<p><b>Người đóng</b><br/>{selected.closedBy.slice(0,8)} · {selected.closedAt?new Date(selected.closedAt).toLocaleString('vi-VN'):''}</p>}</section></div><footer>{user?.role==='RECEPTIONIST'&&selected.status!=='CLOSED'&&<button onClick={()=>quickAction('suggest')}>Đề xuất thêm</button>}{user?.role==='BRANCH_MANAGER'&&['WAITING_APPROVAL','REPORTED'].includes(selected.status)&&<><button className="ei-primary" onClick={()=>quickAction('approve')}>Duyệt báo cáo</button><button onClick={()=>quickAction('reject')}>Từ chối</button></>}{user?.role==='BRANCH_MANAGER'&&selected.status==='IN_PROGRESS'&&<button onClick={openAssessment}>Đánh giá & kế hoạch xử lý</button>}{user?.role==='BRANCH_MANAGER'&&['IN_PROGRESS','ASSESSED'].includes(selected.status)&&<button onClick={()=>quickAction('progress')}>{selected.status==='ASSESSED'?'Bắt đầu xử lý':'Ghi tiến trình'}</button>}{canCloseIncident&&<button type="button" className="ei-primary" onClick={closeIncident} disabled={busy}>{busy?'Đang đóng…':'Đóng sự cố'}</button>}{user?.role==='BRANCH_MANAGER'&&selected.status==='IN_PROGRESS'&&<button className="ei-primary" onClick={()=>{setForm({vendorName:'',outcome:'',actualCost:'',completedOn:'',assetCondition:''});setMode('repair')}}>Cập nhật kết quả / chi phí</button>}<button onClick={()=>setSelected(null)}>Đóng</button></footer></aside></div>}


 </div>
}
