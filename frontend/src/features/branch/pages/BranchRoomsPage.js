import { matchesSearch } from '../../../shared/utils/searchText';
import { Pagination } from '../../../shared/components/Pagination';
/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: TrongNV
 * Created: 13/10/2026
 * Description: Màn hình xem, thêm, sửa, xóa phòng và cập nhật trạng thái.
 */

import { useCallback, useEffect, useMemo, useState } from 'react';
import { ToastStack } from '../../../shared/components/Feedback';
import { branchRoomApi } from '../services/branchRoomApi';
import QrCodeSvg from '../../inventory/components/QrCodeSvg';
import './branch-rooms.css';

const statusLabels={AVAILABLE:'Trống',UNDER_MAINTENANCE:'Bảo trì',INACTIVE:'Ngừng hoạt động'};
const statusClasses={AVAILABLE:'available',UNDER_MAINTENANCE:'maintenance',INACTIVE:'inactive'};
const bookingLabels={READY:'Trống',IN_USE:'Đang sử dụng',BOOKED:'Đã đặt'};
const blank={code:'',name:'',floorNumber:1,roomTypeId:'',capacity:2,description:''};
const displayError=(e)=>e.response?.data?.message||e.response?.data?.detail||e.message||'Không thể hoàn tất thao tác.';
const formatReady=(value)=>value?new Date(value).toLocaleString('vi-VN',{dateStyle:'short',timeStyle:'short'}):'Chưa có';

export default function BranchRoomsPage({user,search:sharedSearch,onSearchChange}){
 const roomApi=useMemo(()=>branchRoomApi.forBranch(user.branchId),[user.branchId]);
 const [rooms,setRooms]=useState([]),[types,setTypes]=useState([]),[selected,setSelected]=useState(null),[localSearch,setLocalSearch]=useState(''),[floor,setFloor]=useState('all'),[type,setType]=useState('all'),[page,setPage]=useState(1),[calendarMode,setCalendarMode]=useState(false),[listMode,setListMode]=useState(false);
 const search=sharedSearch??localSearch;
 const setSearch=onSearchChange??setLocalSearch;
 const [drawer,setDrawer]=useState(false),[editing,setEditing]=useState(null),[form,setForm]=useState(blank),[statusOpen,setStatusOpen]=useState(false),[statusForm,setStatusForm]=useState({status:'AVAILABLE',reason:'',expectedReadyAt:''});
 const [busy,setBusy]=useState(false),[toast,setToast]=useState(null),[error,setError]=useState('');
 // Dùng mã MR đã lưu của từng phòng, độc lập với mã phòng hiển thị tại mỗi cơ sở.
 const publicSiteOrigin=process.env.REACT_APP_PUBLIC_SITE_ORIGIN||window.location.origin;
 const selectedRoomUrl=selected?.mrCode?new URL(`/mr/${encodeURIComponent(selected.mrCode)}`,publicSiteOrigin).href:'';
 const reload=useCallback(async()=>{const [r,t]=await Promise.all([roomApi.rooms(),roomApi.types()]);setRooms(r);setTypes(t);setSelected(cur=>cur?r.find(x=>x.id===cur.id)||null:r.find(x=>x.code==='P.402')||r[0]||null)},[roomApi]);
 useEffect(()=>{reload().catch(e=>setError(displayError(e)))},[reload]);
 const floors=useMemo(()=>[...new Set(rooms.map(room=>room.floorNumber))].sort((left,right)=>left-right),[rooms]);
 const visible=rooms.filter(room=>(floor==='all'||String(room.floorNumber)===floor)&&(type==='all'||room.roomTypeId===type)&&matchesSearch(`${room.code} ${room.name}`, search));
 const pageCount=Math.max(1,Math.ceil(visible.length/10));
 const currentPage=Math.min(page,pageCount);
 const pageRooms=visible.slice((currentPage-1)*10,currentPage*10);
 const pageFloors=floors.filter(floorItem=>floor==='all'||String(floorItem)===floor);
 const pageGroups=pageFloors.map(pageFloor=>({floor:pageFloor,rooms:pageRooms.filter(pageRoom=>pageRoom.floorNumber===pageFloor)})).filter(group=>group.rooms.length);
 const counts=rooms.reduce((acc,room)=>{acc[room.operatingStatus]=(acc[room.operatingStatus]||0)+1;acc[room.bookingStatus]=(acc[room.bookingStatus]||0)+1;return acc;},{});
 const openCreate=()=>{setEditing(null);setForm({...blank,roomTypeId:types[0]?.roomTypeId||''});setDrawer(true)};
 const openEdit=()=>{if(!selected)return;setEditing(selected);setForm({code:selected.code,name:selected.name,floorNumber:selected.floorNumber,roomTypeId:selected.roomTypeId,capacity:selected.capacity,description:selected.description||''});setDrawer(true)};
 // Thêm hoặc sửa phòng gửi dữ liệu theo chế độ của biểu mẫu.
 const save=async(e)=>{e.preventDefault();setBusy(true);setError('');try{const body={...form,floorNumber:Number(form.floorNumber),capacity:Number(form.capacity)};const saved=editing?await roomApi.update(editing.id,body):await roomApi.create(body);await reload();setSelected(saved);setDrawer(false);setToast(editing?'Cập nhật phòng thành công':'Thêm phòng thành công')}catch(e){setError(displayError(e))}finally{setBusy(false)}};
 // Xóa phòng gọi API cho phòng đã xác nhận và cập nhật lại danh sách.
 const remove=async()=>{if(!selected||!window.confirm(`Xóa phòng ${selected.code} · ${selected.name}?`))return;setBusy(true);try{await roomApi.remove(selected.id);setSelected(null);await reload();setToast('Xóa phòng thành công')}catch(e){setError(displayError(e))}finally{setBusy(false)}};
 const openStatus=()=>{setStatusForm({status:selected.operatingStatus,reason:'',expectedReadyAt:selected.expectedReadyAt?new Date(selected.expectedReadyAt).toISOString().slice(0,16):''});setStatusOpen(true)};
 // Đổi trạng thái phòng gửi trạng thái, lý do và thời điểm dự kiến sẵn sàng.
 const saveStatus=async(e)=>{e.preventDefault();setBusy(true);try{const updated=await roomApi.updateStatus(selected.id,{...statusForm,expectedReadyAt:statusForm.expectedReadyAt?new Date(statusForm.expectedReadyAt).toISOString():null});setSelected(updated);await reload();setStatusOpen(false);setToast('Cập nhật trạng thái phòng thành công')}catch(e){setError(displayError(e))}finally{setBusy(false)}};
 const selectedRoomQr=selected&&(selectedRoomUrl?
  <section className="br-mr-print-area" aria-label={'Mã QR phòng '+selected.code}>
   <div>
    <h3>{selected.code} · {selected.name}</h3>
    <p>{user.branchName}<br/>Quét mã để khám phá dịch vụ và gọi món tại phòng.</p>
    <code>{selected.mrCode}</code>
   </div>
   <QrCodeSvg value={selectedRoomUrl} title={'Mã QR phòng '+selected.code} className="br-mr-qr-code"/>
   <div className="br-mr-print-actions">
    <a href={selectedRoomUrl} target="_blank" rel="noopener noreferrer">Mở trang của phòng</a>
    <button type="button" onClick={()=>window.print()}>In mã QR</button>
    <small>Gọi món khả dụng khi phòng đã check-in.</small>
   </div>
  </section>:
  <p className="br-mr-unavailable" role="status">Phòng chưa có mã QR. Vui lòng tải lại danh sách hoặc liên hệ quản trị viên.</p>);
 return <div className="branch-rooms">
  <div className="br-breadcrumb">Quản lý cơ sở <span>/</span> Phòng</div>
  <header className="br-heading"><div><h1>Phòng &amp; trạng thái</h1></div><button className="br-primary" disabled={user.readOnly} onClick={openCreate}>＋ Thêm phòng</button></header>
      <ToastStack error={error} notice={toast} onCloseError={()=>setError('')} onCloseNotice={()=>setToast('')} />
  <section className="br-filters"><label className="br-search"><span aria-hidden="true">⌕</span><input value={search} onChange={e=>{setSearch(e.target.value);setPage(1)}} placeholder="Nhập mã hoặc tên phòng..."/></label><label>Tầng<select value={floor} onChange={e=>{setFloor(e.target.value);setPage(1)}}><option value="all">Tất cả tầng</option>{floors.map(floorItem=><option key={floorItem} value={floorItem}>Tầng {floorItem}</option>)}</select></label><label>Loại phòng<select value={type} onChange={e=>{setType(e.target.value);setPage(1)}}><option value="all">Tất cả loại phòng</option>{types.map(typeItem=><option key={typeItem.roomTypeId} value={typeItem.roomTypeId}>{typeItem.roomTypeName}</option>)}</select></label><label>Ngày / giờ đang xem<input type="text" readOnly value={calendarMode?'07/10/2026 · 15:30':'06/10/2026 · 14:20'} aria-label="Ngày giờ đang xem"/></label><div className="br-date-actions"><button className={!calendarMode?'current':''} onClick={()=>setCalendarMode(false)}>Hiện tại</button><button className={calendarMode?'current':''} onClick={()=>setCalendarMode(previousCalendarMode=>!previousCalendarMode)}>Xem lịch</button></div>
   <div className="br-counts"><span className="all">Tất cả {rooms.length}</span><span className="available">Trống {rooms.filter(room=>room.operatingStatus==='AVAILABLE'&&room.bookingStatus==='READY').length}</span><span className="in-use">Sử dụng {counts.IN_USE||0}</span><span className="booked">Đã đặt {counts.BOOKED||0}</span><span className="maintenance">Bảo trì {counts.UNDER_MAINTENANCE||0}</span></div><div className="br-view-toggle"><button className={!listMode?'active':''} onClick={()=>setListMode(false)} aria-label="Hiển thị dạng lưới">▦</button><button className={listMode?'active':''} onClick={()=>setListMode(true)} aria-label="Hiển thị dạng danh sách">▤</button></div><small>“Đã đặt” là booking hôm nay · Xem lịch theo ngày/giờ khác để tra cứu lịch sử sử dụng dự kiến.</small></section>
  <div className="br-main"><section className="br-list"><div className="br-list-title"><div><h2>Danh sách phòng</h2><span>{pageRooms.length} / {visible.length} phòng</span></div></div>
   {visible.length===0?<div className="br-empty">Chưa có phòng phù hợp. Thử đổi bộ lọc hoặc thêm phòng mới.</div>:pageGroups.map(({floor:f,rooms:group})=><div className="br-floor" key={f}><h3>Tầng {f}</h3><div className={`br-grid ${listMode?'list-mode':''}`}>{group.map(row=>{const isOperational=row.operatingStatus==='AVAILABLE';const serviceLabel=bookingLabels[row.bookingStatus]||'Trống';const serviceClass=row.bookingStatus==='IN_USE'?'in-use':row.bookingStatus==='BOOKED'?'booked':'available';return <button key={row.id} onClick={()=>setSelected(row)} className={`br-card ${selected?.id===row.id?'selected':''}`}><strong>{row.code} · {row.name}</strong><span>{row.roomTypeName} · {row.capacity} người</span><em className={isOperational?serviceClass:statusClasses[row.operatingStatus]}>{isOperational?serviceLabel:statusLabels[row.operatingStatus]}</em><small>{isOperational?(row.bookingStatus==='READY'?'Sẵn sàng phục vụ':`Booking ${serviceLabel.toLowerCase()}`):(row.statusReason||`Dự kiến sẵn sàng: ${formatReady(row.expectedReadyAt)}`)}</small></button>})}</div></div>)}
   <Pagination page={currentPage-1} pageSize={10} total={visible.length} onPageChange={(value)=>setPage(value+1)} label="Phân trang phòng" />
  </section>
  <aside className="br-detail"><div className="br-detail-head"><h2>Chi tiết phòng</h2>{selected&&<button onClick={()=>setSelected(null)} aria-label="Đóng">×</button>}
  </div>{selected?<><div className={`br-detail-banner ${statusClasses[selected.operatingStatus]}`}>
    <h2>{selected.code} · {selected.name}</h2><span>{selected.roomTypeName} · Tầng {selected.floorNumber} · {selected.capacity} người</span><em className={selected.operatingStatus==='AVAILABLE'?(selected.bookingStatus==='IN_USE'?'in-use':selected.bookingStatus==='BOOKED'?'booked':'available'):statusClasses[selected.operatingStatus]}>{selected.operatingStatus==='AVAILABLE'?(bookingLabels[selected.bookingStatus]||'Trống'):statusLabels[selected.operatingStatus]}</em></div>
    <dl><dt>Cơ sở</dt><dd>{user.branchName||'Cơ sở được phân quyền'}</dd><dt>Vận hành</dt><dd>{statusLabels[selected.operatingStatus]}</dd>
    <dt>Lý do</dt><dd>{selected.statusReason||'—'}</dd>
    <dt>Sự cố liên quan</dt><dd>{selected.operatingStatus==='UNDER_MAINTENANCE'?(selected.statusReason||'Đang xử lý'):'—'}</dd>
    </dl>{selectedRoomQr}{selected.operatingStatus==='UNDER_MAINTENANCE'&&<div className="br-maintenance-note"><strong>Phòng chưa sẵn sàng nhận khách.</strong><span>Kiểm tra thiết bị trước khi mở lại phục vụ.</span></div>}
  <button className="br-primary br-wide" disabled={user.readOnly} onClick={openStatus}>Đổi trạng thái vận hành</button><div className="br-actions"><button disabled={user.readOnly} onClick={openEdit}>Sửa thông tin</button>
  <button className="br-danger" disabled={user.readOnly} onClick={remove}>Xóa phòng</button></div></>:<div className="br-empty">Chọn một phòng để xem chi tiết.</div>}</aside></div>
  {drawer&&<div className="br-overlay" onMouseDown={e=>e.target===e.currentTarget&&setDrawer(false)}><form className="br-drawer" onSubmit={save}><header><div><h2>{editing?'Sửa thông tin phòng':'Thêm phòng'}</h2><p>Cơ sở {user.branchName||'được phân quyền'}</p></div><button type="button" onClick={()=>setDrawer(false)}>×</button></header><div className="br-form-grid"><label>Mã phòng *<input required maxLength="60" value={form.code} onChange={e=>setForm({...form,code:e.target.value})} placeholder="Ví dụ: P.404"/></label><label>Tên phòng *<input required maxLength="200" value={form.name} onChange={e=>setForm({...form,name:e.target.value})} placeholder="Nhập tên phòng"/></label><label>Tầng / vị trí *<input required type="number" min="-5" max="100" value={form.floorNumber} onChange={e=>setForm({...form,floorNumber:e.target.value})}/></label><label>Loại phòng *<select required value={form.roomTypeId} onChange={e=>setForm({...form,roomTypeId:e.target.value})}><option value="">Chọn loại phòng</option>{types.map(typeItem=><option key={typeItem.roomTypeId} value={typeItem.roomTypeId}>{typeItem.roomTypeName} · {typeItem.mode==='MUSIC_BOX'?'Music Box':'Cinema'}</option>)}</select></label><label>Sức chứa *<input required type="number" min="1" max="1000" value={form.capacity} onChange={e=>setForm({...form,capacity:e.target.value})}/></label><label>Cơ sở<input disabled value={user.branchName||'Cơ sở được phân quyền'}/></label><label className="full">Mô tả<textarea rows="3" value={form.description} onChange={e=>setForm({...form,description:e.target.value})} placeholder="Mô tả tiện ích phòng"/></label></div><div className="br-info">Loại phòng chọn từ danh mục hệ thống. Giá phòng và combo do Quản lý cấp cao cấu hình.</div><footer><button type="button" onClick={()=>setDrawer(false)}>Quay lại</button><button className="br-primary" disabled={busy}>{busy?'Đang lưu…':'Lưu phòng'}</button></footer></form></div>}
  {statusOpen&&selected&&<div className="br-overlay" onMouseDown={e=>e.target===e.currentTarget&&setStatusOpen(false)}><form className="br-modal" onSubmit={saveStatus}><header><div><h2>Đổi trạng thái vận hành</h2><p>Cơ sở {user.branchName||'được phân quyền'}</p></div><button type="button" onClick={()=>setStatusOpen(false)}>×</button></header><div className="br-form-grid"><label>Phòng<input disabled value={`${selected.code} · ${selected.name}`}/></label><label>Trạng thái hiện tại<input disabled value={statusLabels[selected.operatingStatus]}/></label><label>Trạng thái đích *<select required value={statusForm.status} onChange={e=>setStatusForm({...statusForm,status:e.target.value})}>{Object.entries(statusLabels).map(([v,l])=><option key={v} value={v}>{l}</option>)}</select></label><label>Dự kiến sẵn sàng<input type="datetime-local" value={statusForm.expectedReadyAt} onChange={e=>setStatusForm({...statusForm,expectedReadyAt:e.target.value})}/></label><label className="full">Lý do *<textarea required rows="3" value={statusForm.reason} onChange={e=>setStatusForm({...statusForm,reason:e.target.value})} placeholder="Nhập lý do thay đổi trạng thái"/></label></div><div className="br-warning">Kiểm tra các booking bị ảnh hưởng trước khi đổi. Không tự hủy booking hoặc checkout khách.</div><footer><button type="button" onClick={()=>setStatusOpen(false)}>Quay lại</button><button className="br-primary" disabled={busy}>{busy?'Đang lưu…':'Xác nhận'}</button></footer></form></div>}
 </div>
}
