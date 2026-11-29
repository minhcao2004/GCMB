import { PaginatedTable, PaginatedList } from '../../../shared/components/Pagination';
import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { createPortal } from 'react-dom';
import apiClient from '../../../api/client';
import MoneyInput from '../../../shared/components/MoneyInput';
import { ToastStack } from '../../../shared/components/Feedback';
import { apiErrors, authApi } from '../../auth/services/authApi';
import { financeApi } from '../services/financeApi';
import '../styles/finance.css';
import DrawerFundingPanel from '../components/DrawerFundingPanel';
import ExpenseCategoriesTab from '../components/ExpenseCategoriesTab';
import ExpenseAllocationFields from '../components/ExpenseAllocationFields';
import DirectExpenseDialog from '../components/DirectExpenseDialog';
import RecurringExpensesTab from '../components/RecurringExpensesTab';
import { calculateExpenseAllocation } from '../utils/expenseAllocation';

const statusName = { WAITING_CONFIRMATION:'Chờ kế toán xác nhận', RECEIVED:'Đã nhận', WAITING_ACCOUNTANT:'Chờ kế toán duyệt', WAITING_HEAD_OFFICE:'Chờ quản lý cấp cao duyệt', APPROVED_TO_PAY:'Đã duyệt · chờ thanh toán', REJECTED:'Từ chối', PAID:'Đã thanh toán', RECIPIENT_UPDATED:'Đã bổ sung thông tin nhận tiền' };
const requestStatusOptions = ['WAITING_ACCOUNTANT','WAITING_HEAD_OFFICE','APPROVED_TO_PAY'];
const headOfficeRequestStatusOptions = ['WAITING_HEAD_OFFICE','WAITING_ACCOUNTANT','APPROVED_TO_PAY','REJECTED','PAID'];
const reimbursementApprovalLimit = 3_000_000;
const historyName = { SUBMITTED:'Đã gửi đề nghị', APPROVED:'Đã duyệt', REJECTED:'Đã từ chối', PAID:'Đã thanh toán' };
const money = (value) => `${Number(value || 0).toLocaleString('vi-VN')} ₫`;
const expenseGroupName = { RENT: 'Thuê mặt bằng', UTILITIES: 'Điện nước', INGREDIENTS: 'Nguyên liệu F&B', MAINTENANCE: 'Sửa chữa bảo trì', MARKETING: 'Marketing', EQUIPMENT: 'Thiết bị', OTHER: 'Khác' };
const paymentMethodName = { CASH: 'Tiền mặt', BANK: 'Tiền tài khoản' };
const today = () => new Date().toLocaleDateString('en-CA');
const localDate = (value) => {
  if (!value) return '—';
  if (Array.isArray(value) && value.length >= 3) {
    const [year,month,day]=value;
    return new Date(Number(year),Number(month)-1,Number(day)).toLocaleDateString('vi-VN');
  }
  if ((typeof value==='number'||/^\d{10,13}$/.test(String(value)))&&Number.isFinite(Number(value)))
    return new Date(Number(value)).toLocaleDateString('vi-VN');
  const dateOnly = String(value).match(/^\d{4}-\d{2}-\d{2}/)?.[0];
  if (dateOnly) { const [year,month,day]=dateOnly.split('-'); return `${day}/${month}/${year}`; }
  const parsed = new Date(value);
  return Number.isNaN(parsed.getTime()) ? '—' : parsed.toLocaleDateString('vi-VN');
};
const localDateTime = (value) => {
  if (!value) return '—';
  if (Array.isArray(value) && value.length >= 3) {
    const [year,month,day,hour=0,minute=0,second=0]=value;
    return new Date(Number(year),Number(month)-1,Number(day),Number(hour),Number(minute),Number(second)).toLocaleString('vi-VN');
  }
  const normalized=(typeof value==='number'||/^\d{10,13}$/.test(String(value)))?Number(value):(String(value).includes('T')?value:String(value).replace(' ','T'));
  const parsed = new Date(normalized);
  return Number.isNaN(parsed.getTime()) ? String(value) : parsed.toLocaleString('vi-VN');
};
const message = (error) => { const errors=apiErrors(error); return errors.form || Object.values(errors)[0] || 'Không thể hoàn tất thao tác. Vui lòng thử lại.'; };
const fileAccept = 'image/jpeg,.jpg,.jpeg,image/png,.png,image/webp,.webp,image/heic,.heic,image/heif,.heif,application/pdf,.pdf';
const monthValue = (value) => {
  if (Array.isArray(value) && value.length >= 2) return `${value[0]}-${String(value[1]).padStart(2,'0')}`;
  return String(value || '').match(/^\d{4}-\d{2}/)?.[0] || '';
};
const monthLabel = (value) => {
  const month = monthValue(value);
  return month ? `${month.slice(5,7)}/${month.slice(0,4)}` : '—';
};
const dateRangeError = (from, to) => from && to && from > to
  ? 'Ngày bắt đầu lọc phải bằng hoặc trước ngày kết thúc lọc.' : '';
function matchesExpenseDate(value, from, to) {
  if (!from && !to) return true;
  const date = Array.isArray(value) && value.length >= 3
    ? `${monthValue(value)}-${String(value[2]).padStart(2,'0')}`
    : String(value ?? '').match(/^\d{4}-\d{2}-\d{2}/)?.[0];
  return Boolean(date && (!from || date >= from) && (!to || date <= to));
}

function Attachments({ rows=[], compact=false }) {
  const [preview,setPreview]=useState(null);
  const [opening,setOpening]=useState(false);
  const [previewError,setPreviewError]=useState('');
  useEffect(()=>{if(!preview)return undefined;return()=>URL.revokeObjectURL(preview.url);},[preview]);
  if (!rows.length) return <small>Chưa có chứng từ đính kèm</small>;
  async function openAttachment(item) {
    setOpening(true);setPreviewError('');
    try { const response=await apiClient.get(`/finance/attachments/${item.id}`,{responseType:'blob'});setPreview({url:URL.createObjectURL(response.data),name:item.original_name,mimeType:response.data.type||item.mime_type}); }
    catch { setPreviewError('Không tải được chứng từ. Vui lòng làm mới trang và thử lại.'); }
    finally { setOpening(false); }
  }
const kindLabel=(item)=>item.kind==='INVOICE'?'Hóa đơn':item.kind==='PAYMENT_PROOF'?'Chứng từ thanh toán':'Chứng từ/báo giá';
  return <>
    <div className={`finance-files${compact?' finance-files-compact':''}`}>{rows.map((item)=><span key={item.id}>
      {item.mime_type?.startsWith('image/')&&<button type="button" className={`finance-thumb${compact?' finance-thumb-compact':''}`} aria-label={`Xem ảnh ${item.original_name}`} onClick={()=>openAttachment(item)} disabled={opening}><img src={apiClient.getUri({url:`/finance/attachments/${item.id}`})} alt={item.original_name}/></button>}
      <button type="button" className="finance-attachment-link" onClick={()=>openAttachment(item)} disabled={opening}>{opening?'Đang tải…':`${kindLabel(item)} · ${item.original_name}`}</button>
    </span>)}</div>
    {previewError&&<small className="finance-preview-error" role="alert">{previewError}</small>}
    {preview&&createPortal(<div className="finance-preview-backdrop" role="presentation" onMouseDown={(event)=>event.target===event.currentTarget&&setPreview(null)}>
      <section className="finance-preview-dialog" role="dialog" aria-modal="true" aria-label={`Xem chứng từ ${preview.name}`}>
        <header><strong>{preview.name}</strong><button type="button" onClick={()=>setPreview(null)} aria-label="Đóng ảnh">×</button></header>
        {preview.mimeType?.startsWith('image/')?<img className="finance-preview-image" src={preview.url} alt={preview.name}/>:preview.mimeType==='application/pdf'?<iframe title={preview.name} src={preview.url}/>:<p>Định dạng tệp này chưa hỗ trợ xem trước.</p>}
        <footer><a href={preview.url} download={preview.name}>Tải tệp</a><button type="button" onClick={()=>setPreview(null)}>Đóng</button></footer>
      </section>
    </div>,document.body)}
  </>;
}

const hasRecipient = (row) => [row.beneficiary_name, row.bank_name, row.bank_account]
  .every((value) => Boolean(value?.trim()));

function RequestTable({ rows, role, busy, onReview, onPay, paymentForms, setPaymentForms, requestFiles, setRequestFiles,
    onUploadRequestFile, onFillRecipient, actorId, historyLabel, compact=false, pageSize=5, resetKey }) {
  const [expandedAllocation, setExpandedAllocation] = useState(null);
  const tableLabel = historyLabel || (compact ? 'Đề nghị chờ xử lý của kế toán' : 'Đề nghị thanh toán và hoàn ứng');
  return <div className={`finance-table-wrap${historyLabel || compact ? ' finance-history-table' : ''}${compact ? ' finance-accountant-request-table' : ''}`} role="region" aria-label={tableLabel} tabIndex={0}><PaginatedTable pageSize={pageSize} resetKey={resetKey} paginationLabel={`Phân trang ${tableLabel.toLocaleLowerCase('vi')}`}><thead><tr><th scope="col">{compact?'Cơ sở':'Mã · Cơ sở'}</th><th scope="col">Ngày · Hạng mục</th><th scope="col">{compact?'Nội dung':'Nội dung · Lịch sử'}</th><th scope="col">Số tiền</th><th scope="col">Người nhận · Cách chi</th><th scope="col">Trạng thái</th><th scope="col">Chứng từ / thao tác</th></tr></thead><tbody>
    {rows.map((row)=>{
      const form = paymentForms[row.id] || {};
      const proofRequired = row.origin !== 'BRANCH_MANAGER';
      const recipientMissing = !proofRequired && !hasRecipient(row);
      const months = form.allocationMonths ?? row.allocation_months ?? '';
      const startMonth = form.allocationStart ?? monthValue(row.expense_on);
      const allocated = row.recognition_mode === 'ALLOCATED';
      const selectedPaymentMethod = form.paymentMethod ?? '';
      const allocationValid = !allocated || !calculateExpenseAllocation(row.amount, months, startMonth).error;
      const historyEvents = compact ? [] : row.history?.map((event)=><small className="finance-history" key={event.id}>{historyName[event.action]||event.action} · {event.actor_name} · {localDateTime(event.created_at)}{event.note?` · ${event.note}`:''}</small>) || [];
      const missingDocumentKinds = role==='BRANCH_MANAGER' && !['PAID','REJECTED'].includes(row.status)
        ? ['INVOICE', ...(row.kind==='PAYMENT' ? ['TRANSFER_PROOF'] : [])].filter((kind)=>!row.attachments?.some((item)=>item.kind===kind))
        : [];
      return <tr key={row.id}>
      <td data-label={compact?'Cơ sở':'Mã · Cơ sở'}>{compact?<strong>{row.branch_name}</strong>:<><strong>{row.code}</strong><small>{row.branch_name} · {row.kind==='REIMBURSEMENT'?'Hoàn ứng':'Thanh toán'}{row.origin==='ACCOUNTANT_DIRECT'?' · Chi trực tiếp':''}</small></>}</td>
      <td data-label="Ngày · Hạng mục">{localDate(row.expense_on)}<small>{row.category_name}</small>{allocated&&<small><button type="button" className="finance-allocation-toggle" aria-expanded={expandedAllocation===row.id} onClick={()=>setExpandedAllocation(expandedAllocation===row.id?null:row.id)}>Phân bổ {row.allocation_months} tháng</button></small>}
        {allocated&&expandedAllocation===row.id&&<div className="finance-allocation-detail"><PaginatedTable pageSize={10}><thead><tr><th>Tháng</th><th>Số tiền</th></tr></thead><tbody>{(row.allocations||[]).map((line)=><tr key={line.id}><td>{monthLabel(line.period_month)}</td><td>{money(line.amount)}</td></tr>)}</tbody></PaginatedTable></div>}
      </td>
      <td data-label={compact?'Nội dung':'Nội dung · Lịch sử'}>{row.description || (row.kind === 'REIMBURSEMENT' ? 'Hoàn ứng tiền đã chi' : '—')}{!compact&&<><small>Gửi bởi {row.requested_by_name}</small>{row.stockReceipts?.map((receipt)=><small key={receipt.code}>{receipt.receipt_name ? `${receipt.receipt_name} · ${receipt.code}` : `Phiếu nhập ${receipt.code}`} · {receipt.supplier_name} · {money(receipt.amount)}</small>)}{historyLabel && historyEvents.length ? <details className="finance-history-details"><summary>Lịch sử xử lý ({historyEvents.length} bước)</summary>{historyEvents}</details> : historyEvents}</>}</td>
      <td data-label="Số tiền"><strong>{money(row.amount)}</strong></td>
      <td data-label="Người nhận · Cách chi">
        {row.beneficiary_name}
        <small>{row.status === 'PAID' ? `Đã chi: ${paymentMethodName[row.paid_payment_method] || 'Chưa khai báo'}` : 'Chưa thanh toán'}</small>
        {row.status === 'PAID' && row.paid_payment_method === 'BANK' && <small>{row.bank_name} · {row.bank_account}</small>}
        {row.status !== 'PAID' && (row.bank_name || row.bank_account) &&
          <small>{[row.bank_name, row.bank_account].filter(Boolean).join(' · ')}</small>}
      </td>
      <td data-label="Trạng thái"><span className={`finance-status ${row.status.toLowerCase()}`}>{statusName[row.status]}</span>{row.paid_at&&<small>{localDateTime(row.paid_at)}</small>}</td>
      <td data-label="Chứng từ / thao tác">{historyLabel && row.attachments?.length ? <details className="finance-history-details"><summary>Chứng từ ({row.attachments.length})</summary><Attachments rows={row.attachments}/></details> : <Attachments rows={row.attachments}/>}
        {role === 'BRANCH_MANAGER' && row.requested_by === actorId && recipientMissing
          && !['PAID','REJECTED'].includes(row.status) && <details className="finance-history-details">
            <summary>Bổ sung thông tin nhận tiền</summary>
            <form className="finance-pay-form" onSubmit={(event) => onFillRecipient(event,row.id)}>
              {row.kind === 'REIMBURSEMENT' ? <small>Dùng thông tin ngân hàng trong hồ sơ của bạn.</small> : <>
                <small>Người nhận tiền · {row.beneficiary_name}</small>
                {!row.bank_name?.trim() && <label>Ngân hàng người nhận<input name="bankName" required maxLength="120"/></label>}
                {!row.bank_account?.trim() && <label>Số tài khoản người nhận<input name="bankAccount" required maxLength="80"/></label>}
              </>}
              <button disabled={busy}>Lưu thông tin nhận tiền</button>
            </form>
          </details>}
        {missingDocumentKinds.length > 0 && <details className="finance-history-details finance-missing-docs">
          <summary>Bổ sung chứng từ</summary>
          {missingDocumentKinds.map((kind)=><form key={kind} className="finance-pay-form" onSubmit={(event)=>onUploadRequestFile(event,row.id,kind)}>
            <small>Thiếu {kind==='INVOICE'?'hóa đơn':'chứng từ/báo giá'}</small>
            <input required type="file" accept={fileAccept} aria-label={`Bổ sung ${kind==='INVOICE'?'hóa đơn':'chứng từ/báo giá'}`} onChange={(event)=>setRequestFiles({...requestFiles,[`${row.id}:${kind}`]:event.target.files?.[0]||null})}/>
            <button disabled={busy}>Lưu chứng từ</button>
          </form>)}
        </details>}
        {role==='HEAD_OFFICE_MANAGER'&&row.status==='WAITING_HEAD_OFFICE'&&<div className="finance-actions"><button disabled={busy} onClick={()=>onReview(row,true)}>Duyệt</button><button disabled={busy} onClick={()=>onReview(row,false)}>Từ chối</button></div>}
        {role==='ACCOUNTANT'&&row.status==='WAITING_ACCOUNTANT'&&<div className="finance-actions"><button disabled={busy} onClick={()=>onReview(row,true)}>Duyệt</button><button disabled={busy} onClick={()=>onReview(row,false)}>Từ chối</button></div>}
        {role==='ACCOUNTANT'&&row.status==='APPROVED_TO_PAY'&&<form className="finance-pay-form" onSubmit={(event)=>onPay(event,row.id)}>
          <label>Trả bằng phương thức *<select required value={selectedPaymentMethod} onChange={(event)=>setPaymentForms({...paymentForms,[row.id]:{...form,paymentMethod:event.target.value}})}><option value="">Chọn cách trả</option><option value="CASH">Tiền mặt</option><option value="BANK">Tiền tài khoản</option></select></label>
          {selectedPaymentMethod === 'BANK' && <><input required aria-label="Số tài khoản người nhận" placeholder="Số tài khoản người nhận" maxLength="80" readOnly={!proofRequired || Boolean(row.bank_account?.trim())} value={form.bankAccount ?? row.bank_account ?? ''} onChange={(event)=>setPaymentForms({...paymentForms,[row.id]:{...form,bankAccount:event.target.value}})}/><input required aria-label="Ngân hàng người nhận" placeholder="Ngân hàng người nhận" maxLength="120" readOnly={!proofRequired || Boolean(row.bank_name?.trim())} value={form.bankName ?? row.bank_name ?? ''} onChange={(event)=>setPaymentForms({...paymentForms,[row.id]:{...form,bankName:event.target.value}})}/></>}
          {selectedPaymentMethod === 'BANK' && recipientMissing &&
            <small role="status">Quản lý đã gửi cần bổ sung thông tin nhận tiền.</small>}
          <input placeholder={selectedPaymentMethod === 'CASH' ? 'Mã phiếu chi (nếu có)' : 'Mã giao dịch (nếu có)'} value={paymentForms[row.id]?.reference||''} onChange={(event)=>setPaymentForms({...paymentForms,[row.id]:{...paymentForms[row.id],reference:event.target.value}})}/>
          {allocated&&<ExpenseAllocationFields amount={row.amount} months={months} startMonth={startMonth}
            onMonthsChange={(value)=>setPaymentForms({...paymentForms,[row.id]:{...paymentForms[row.id],allocationMonths:value}})}
            onStartMonthChange={(value)=>setPaymentForms({...paymentForms,[row.id]:{...paymentForms[row.id],allocationStart:value}})} disabled={busy}/>}
          <input aria-label={`${selectedPaymentMethod === 'CASH' ? 'Chứng từ chi tiền mặt' : 'Chứng từ chuyển khoản đã thanh toán'}${proofRequired ? '' : ' (không bắt buộc)'}`} required={proofRequired} type="file" accept={fileAccept} onChange={(event)=>setPaymentForms({...paymentForms,[row.id]:{...paymentForms[row.id],proof:event.target.files?.[0]||null}})}/>
          <small>{proofRequired ? 'Chứng từ thanh toán thực tế' : 'Chứng từ thanh toán (không bắt buộc)'}, tối đa 20 MB.</small><button disabled={busy||!allocationValid||(selectedPaymentMethod === 'BANK' && recipientMissing)}>Ghi nhận đã thanh toán</button>
        </form>}
      </td>
    </tr>})}
    {!rows.length&&<tr><td colSpan="7" className="finance-empty">{compact?'Không có đề nghị phù hợp bộ lọc.':'Chưa có đề nghị chi nào.'}</td></tr>}
  </tbody></PaginatedTable></div>;
}

function BranchFilter({ branches, value, onChange, id='finance-branch-filter' }) {
  return <label className="finance-branch-filter" htmlFor={id}>Cơ sở
    <select id={id} value={value} onChange={(event)=>onChange(event.target.value)}>
      <option value="ALL">Tất cả cơ sở ({branches.length})</option>
      {branches.map((branch)=><option value={branch.id} key={branch.id}>{branch.name}</option>)}
    </select>
  </label>;
}

function FundTransferTable({ rows, busy, fundFiles, setFundFiles, onUpload, onConfirm }) {
  return <div className="finance-fund-grid-outer" aria-label="Danh sách yêu cầu chuyển tiền" role="table">
    <div className="finance-fund-grid-inner">
        <div className="finance-fund-fixed-head" role="row"><span role="columnheader">Người gửi</span><span role="columnheader">Ngày gửi</span><span role="columnheader">Số tiền</span><span role="columnheader">Mã giao dịch · Chứng từ</span><span role="columnheader">Trạng thái</span></div>
      <PaginatedList as="div" pageSize={5} className="finance-fund-grid-scroll" role="rowgroup">{rows.map((item)=><div className="finance-fund-grid-row" role="row" key={item.id}>
        <div className="finance-fund-grid-cell finance-fund-sender" role="cell" title={item.sent_by_name||'Quản lý cấp cao'}><strong>{item.sent_by_name||'Quản lý cấp cao'}</strong></div>
        <div className="finance-fund-grid-cell" role="cell" title={localDate(item.sent_on)}><strong>{localDate(item.sent_on)}</strong></div>
        <div className="finance-fund-grid-cell finance-fund-grid-amount" role="cell"><strong>{money(item.amount)}</strong></div>
        <div className="finance-fund-grid-cell finance-fund-bill" role="cell"><span className="finance-fund-reference" title={item.transfer_reference||'—'}>{item.transfer_reference||'—'}</span>{item.has_proof&&<Attachments compact rows={[{id:item.attachment_id,kind:'TRANSFER_PROOF',original_name:item.attachment_name,mime_type:item.attachment_mime}]} />}{!item.has_proof&&item.status==='WAITING_CONFIRMATION'&&onUpload&&<form className="finance-fund-upload" onSubmit={(event)=>onUpload(event,item.id)}><input aria-label="Chọn chứng từ chuyển tiền" type="file" required accept={fileAccept} onChange={(event)=>setFundFiles({...fundFiles,[item.id]:{proof:event.target.files?.[0]||null}})}/><button disabled={busy}>{busy?'Lưu…':'Tải chứng từ'}</button></form>}{!item.has_proof&&item.status!=='WAITING_CONFIRMATION'&&<small>Chưa có chứng từ</small>}</div>
        <div className="finance-fund-grid-cell finance-fund-grid-status" role="cell"><span className={`finance-status ${item.status.toLowerCase()}`}>{statusName[item.status]}</span>{item.status==='WAITING_CONFIRMATION'&&onConfirm&&<button disabled={busy} onClick={()=>onConfirm(item)}>Đã nhận</button>}</div>
      </div>)}{!rows.length&&<div className="finance-empty">Chưa có yêu cầu chuyển tiền.</div>}</PaginatedList>
    </div>
  </div>;
}

function FinanceWorkspace({ user, onPolicies }) {
  const role=user?.role;
  const location=useLocation();
  const navigate=useNavigate();
  const initialParams=new URLSearchParams(location.search);
  const initialTab=initialParams.get('section');
  const accountantSection=initialTab||'plus';
  const requestedTab=initialParams.get('tab');
  const [accountTab,setAccountTab]=useState(accountantSection==='payments'?'incoming':accountantSection==='inventory'?'categories':['requests','recurring','drawer','history','categories'].includes(requestedTab)?requestedTab:'requests');
  const [headOfficeTab,setHeadOfficeTab]=useState(role==='HEAD_OFFICE_MANAGER'&&requestedTab==='expense_requests'?'expense_requests':'fund');
  const [fundDialogOpen,setFundDialogOpen]=useState(false);
  const [fundReceiptConfirmation,setFundReceiptConfirmation]=useState(null);
  const [directDialogOpen,setDirectDialogOpen]=useState(false);
  const [recurringPayPeriod,setRecurringPayPeriod]=useState(null);
  const [recurringRevision,setRecurringRevision]=useState(0);
  const fundDialogRef=useRef(null); const fundDialogFirstFieldRef=useRef(null); const fundDialogTriggerRef=useRef(null); const fundReceiptDialogRef=useRef(null);
  const [selectedBranch,setSelectedBranch]=useState('ALL');
  const [selectedRequestStatus,setSelectedRequestStatus]=useState('ALL');
  const [requestFrom,setRequestFrom]=useState('');
  const [requestTo,setRequestTo]=useState('');
  const [headOfficeRequestFrom,setHeadOfficeRequestFrom]=useState('');
  const [headOfficeRequestTo,setHeadOfficeRequestTo]=useState('');
  const [historyStatus,setHistoryStatus]=useState('ALL');
  const [historyFrom,setHistoryFrom]=useState(''); const [historyTo,setHistoryTo]=useState('');
  const [fundStatus,setFundStatus]=useState('ALL');
  const [headOfficeFundFrom,setHeadOfficeFundFrom]=useState('');
  const [headOfficeFundTo,setHeadOfficeFundTo]=useState('');
  const [fundFrom,setFundFrom]=useState(''); const [fundTo,setFundTo]=useState('');
  const [data,setData]=useState(null); const [loading,setLoading]=useState(true); const [busy,setBusy]=useState(false);
  const [error,setError]=useState(''); const [notice,setNotice]=useState('');
  const [reviewDialog,setReviewDialog]=useState(null);
  const busyRef=useRef(false); busyRef.current=busy;
  const [requestKind,setRequestKind]=useState('PAYMENT');
  const [request,setRequest]=useState({categoryId:'',amount:'',description:'',beneficiaryName:'',bankAccount:'',bankName:'',invoice:null,transferProof:null});
  const [selectedReceiptIds,setSelectedReceiptIds]=useState([]);
  const [requestFiles,setRequestFiles]=useState({}); const [fund,setFund]=useState({amount:'50000000',sentOn:today(),reference:'',proof:null});
  const [fundFiles,setFundFiles]=useState({}); const [paymentForms,setPaymentForms]=useState({});
  const reload=useCallback(async()=>{setLoading(true);setError('');try{const next=await financeApi.load(role);setData(next);setSelectedReceiptIds((current)=>current.filter((id)=>next.stockReceipts?.some((receipt)=>receipt.id===id)));}catch(e){setError(message(e));}finally{setLoading(false);}},[role]);
  useEffect(()=>{reload();},[reload]);
  useEffect(()=>{
    const params=new URLSearchParams(location.search);
    if(role==='HEAD_OFFICE_MANAGER'){
      setHeadOfficeTab(params.get('tab')==='expense_requests'?'expense_requests':'fund');
      return;
    }
    const section=params.get('section')||'plus';
    if(section==='inventory') {
      params.set('section','plus'); params.set('tab','categories');
      navigate(`${location.pathname}?${params.toString()}`,{replace:true});
      setAccountTab('categories');
      return;
    }
    const requestedTab=params.get('tab');
    setAccountTab(section==='payments'?'incoming':['requests','recurring','drawer','history','categories'].includes(requestedTab)?requestedTab:'requests');
  },[location.pathname,location.search,navigate,role]);
  useEffect(()=>{
    const requestedTab=new URLSearchParams(location.search).get('tab');
    if(['fund','expense_requests'].includes(requestedTab)) setHeadOfficeTab(requestedTab);
  },[location.search]);
  useEffect(()=>{
    if(!fundDialogOpen)return;
    const trigger = fundDialogTriggerRef.current;
    fundDialogFirstFieldRef.current?.focus();
    const onKeyDown=(event)=>{
      if(event.key==='Escape'&&!busyRef.current){setFundDialogOpen(false);return;}
      if(event.key!=='Tab'||!fundDialogRef.current)return;
      const controls=[...fundDialogRef.current.querySelectorAll('button:not([disabled]),input:not([disabled]),select:not([disabled]),textarea:not([disabled]),a[href]')];
      if(!controls.length)return;
      const first=controls[0],last=controls[controls.length-1];
      if(event.shiftKey&&document.activeElement===first){event.preventDefault();last.focus();}
      else if(!event.shiftKey&&document.activeElement===last){event.preventDefault();first.focus();}
    };
    document.addEventListener('keydown',onKeyDown);
    return()=>{document.removeEventListener('keydown',onKeyDown);trigger?.focus();};
  },[fundDialogOpen]);
  useEffect(()=>{
    const dialog=fundReceiptDialogRef.current;
    if(!fundReceiptConfirmation||!dialog)return undefined;
    dialog.showModal();
    return()=>{if(dialog.open)dialog.close();};
  },[fundReceiptConfirmation]);

  function changeExpenseTab(tab){
    setAccountTab(tab);
    const params=new URLSearchParams(location.search);params.set('section','plus');
    params.set('tab',tab);
    navigate(`${location.pathname}?${params.toString()}`,{replace:true});
  }
  async function act(fn,success){setBusy(true);setError('');setNotice('');try{await fn();setNotice(success);await reload();return true;}catch(e){setError(message(e));return false;}finally{setBusy(false);}}
  async function saveCategory(value){const {id,...payload}=value;return act(()=>id?financeApi.updateCategory(id,payload):financeApi.createCategory(payload),id?'Đã cập nhật hạng mục.':'Đã tạo hạng mục.');}
  async function setCategoryActive(id,active){return act(()=>financeApi.setCategoryActive(id,active),active?'Đã kích hoạt lại hạng mục.':'Đã ngừng sử dụng hạng mục.');}
  async function deleteCategory(id){return act(()=>financeApi.deleteCategory(id),'Đã xóa hạng mục.');}
  async function saveRecurringExpense(id,command){const saved=await act(()=>id?financeApi.updateRecurringExpense(id,command):financeApi.createRecurringExpense(command),id?'Đã cập nhật khoản chi định kỳ.':'Đã tạo khoản chi định kỳ.');if(saved)setRecurringRevision((value)=>value+1);return saved;}
  async function terminateRecurringExpense(id){const saved=await act(()=>financeApi.terminateRecurringExpense(id),'Đã chấm dứt khoản chi định kỳ; lịch sử các kỳ được giữ lại.');if(saved)setRecurringRevision((value)=>value+1);return saved;}
  async function skipRecurringPeriod(id,reason){const saved=await act(()=>financeApi.skipRecurringPeriod(id,reason),'Đã bỏ qua kỳ chi và lưu lý do.');if(saved)setRecurringRevision((value)=>value+1);return saved;}
async function createFund(event){event.preventDefault();const formElement=event.currentTarget;setBusy(true);setError('');setNotice('');try{const created=await financeApi.sendFund({amount:fund.amount,sentOn:fund.sentOn,reference:fund.reference});let proofError='';if(fund.proof){try{await financeApi.uploadFundProof(created.id,fund.proof);}catch(e){proofError=message(e);}}formElement.reset();setFund({amount:'50000000',sentOn:today(),reference:'',proof:null});setFundDialogOpen(false);await reload();if(proofError){setError(`Yêu cầu đã gửi, nhưng chứng từ chưa tải lên được. Có thể thử tải lại trong danh sách cấp quỹ. ${proofError}`);}else{setNotice('Đã gửi yêu cầu cấp quỹ cho kế toán xác nhận. Số dư tăng sau khi kế toán xác nhận đã nhận tiền.');}}catch(e){setError(message(e));}finally{setBusy(false);}}
async function uploadFundProof(event,id){event.preventDefault();const proof=fundFiles[id]?.proof;if(!proof){setError('Chọn chứng từ chuyển khoản trước khi tải lên.');return;}await act(()=>financeApi.uploadFundProof(id,proof),'Đã lưu chứng từ trên hệ thống.');setFundFiles({...fundFiles,[id]:{proof:null}});}
  function requestFundReceiptConfirmation(item){setError('');setNotice('');setFundReceiptConfirmation(item);}
  async function closeFundReceiptConfirmation(event){const item=fundReceiptConfirmation;setFundReceiptConfirmation(null);if(event.currentTarget.returnValue!=='confirm'||!item)return;/* BR-82/83: chỉ ghi nhận quỹ nội bộ và cập nhật số dư sau khi Kế toán xác nhận đã nhận tiền. */await act(()=>financeApi.confirmFund(item.id),'Đã xác nhận nhận tiền; số dư quỹ đã cập nhật.');}
  // Tạo đề nghị thanh toán hoặc hoàn ứng trước, rồi tải chứng từ lên theo mã đề nghị vừa nhận.
  async function createRequest(event) {
    event.preventDefault();
    const formElement = event.currentTarget;
    const metadata = {
      kind: requestKind,
      categoryId: request.categoryId,
      amount: requestAmount,
      description: request.description,
      ...(isReimbursement ? { receiptIds: selectedReceiptIds } : {
        beneficiaryName: request.beneficiaryName.trim(),
        bankAccount: request.bankAccount.trim(),
        bankName: request.bankName.trim(),
      }),
    };
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const created = await financeApi.createRequest(metadata);
      const uploadErrors = [];
      if (request.invoice) {
        try {
          await financeApi.uploadRequestAttachment(created.id, 'INVOICE', request.invoice);
        } catch (e) {
          uploadErrors.push(`Hóa đơn: ${message(e)}`);
        }
      }
      if (!isReimbursement && request.transferProof) {
        try {
          await financeApi.uploadRequestAttachment(created.id, 'TRANSFER_PROOF', request.transferProof);
        } catch (e) {
          uploadErrors.push(`Chứng từ: ${message(e)}`);
        }
      }
      setRequest({ ...request, amount: '', description: '', beneficiaryName: '', bankAccount: '',
        bankName: '', invoice: null, transferProof: null });
      setSelectedReceiptIds([]);
      formElement.reset();
      await reload();
      const destination = created.status === 'WAITING_HEAD_OFFICE' ? 'quản lý cấp cao' : 'kế toán';
      setNotice(`Đã gửi đề nghị sang ${destination}.` + (uploadErrors.length ? ' Có tệp chưa tải lên. Bạn có thể bổ sung trong danh sách bên dưới.' : ''));
      if (uploadErrors.length) setError(uploadErrors.join(' · '));
    } catch (e) {
      if (e.response?.status === 409) await reload();
      setError(message(e));
    } finally {
      setBusy(false);
    }
  }
  async function uploadRequestDoc(event,id,kind){event.preventDefault();const key=`${id}:${kind}`;const file=requestFiles[key];if(!file){setError('Chọn tệp chứng từ trước khi tải lên.');return;}await act(()=>financeApi.uploadRequestAttachment(id,kind,file),'Đã lưu chứng từ trên hệ thống.');setRequestFiles({...requestFiles,[key]:null});}
  async function fillRequestRecipient(event, id) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    await act(() => financeApi.fillRequestRecipient(id, {
      bankAccount: values.get('bankAccount'),
      bankName: values.get('bankName'),
    }), 'Đã bổ sung thông tin nhận tiền.');
  }

  function chooseRequestKind(kind) {
    setRequestKind(kind);
    if (kind === 'PAYMENT') {
      setSelectedReceiptIds([]);
    } else {
      setRequest({
        ...request,
        categoryId: selectedRequestCategory?.reimbursement_allowed ? request.categoryId : '',
        transferProof: null,
      });
    }
  }
  // Phê duyệt hoặc từ chối đề nghị chi mở xác nhận cho hồ sơ được chọn.
  function review(row,approve){setReviewDialog({id:row.id,approve,note:'',row,payment:{paymentMethod:'',reference:'',proof:null,bankAccount:row.bank_account||'',bankName:row.bank_name||'',allocationMonths:row.allocation_months??'',allocationStart:monthValue(row.expense_on)}});}
  // Nút duyệt của Kế toán dùng API duyệt kèm thanh toán. Quyết định của Quản lý cấp cao gọi API xét duyệt.
  async function confirmReview(event){event.preventDefault();if(!reviewDialog)return;if(!reviewDialog.approve&&!reviewDialog.note.trim()){setError('Vui lòng nhập lý do từ chối.');return;}setBusy(true);setError('');setNotice('');try{if(reviewDialog.approve&&role==='ACCOUNTANT'){const form=reviewDialog.payment;const row=reviewDialog.row;const allocated=row.recognition_mode==='ALLOCATED';const months=allocated?form.allocationMonths:null;const startMonth=allocated?form.allocationStart:null;if(allocated){const preview=calculateExpenseAllocation(row.amount,months,startMonth);if(preview.error){setError(preview.error);return;}}await financeApi.approveAndPay(reviewDialog.id,reviewDialog.note,form.reference||'',form.proof,form.paymentMethod,form.bankAccount,form.bankName,months,startMonth?`${startMonth}-01`:null);setNotice('Đã duyệt và ghi nhận thanh toán, quỹ đã được cập nhật.');}else{await financeApi.review(role,reviewDialog.id,reviewDialog.approve,reviewDialog.note);setNotice(reviewDialog.approve?'Đã duyệt đề nghị.':'Đã từ chối đề nghị.');}setReviewDialog(null);await reload();}catch(e){setError(message(e));}finally{setBusy(false);}}
  // Thanh toán đề nghị chi đã duyệt gửi phương thức thanh toán, chứng từ và kỳ phân bổ nếu áp dụng.
  async function pay(event,id){event.preventDefault();const form=paymentForms[id]||{};const row=requests.find((item)=>item.id===id);const paymentMethod=form.paymentMethod;if(!paymentMethod){setError('Vui lòng chọn tiền mặt hoặc tiền tài khoản.');return false;}const proof=form.proof;if(row?.origin!=='BRANCH_MANAGER'&&!proof){setError('Vui lòng tải lên chứng từ thanh toán thực tế.');return false;}const allocated=row?.recognition_mode==='ALLOCATED';const months=allocated?(form.allocationMonths??row.allocation_months):null;const startMonth=allocated?(form.allocationStart??monthValue(row.expense_on)):null;if(allocated){const preview=calculateExpenseAllocation(row.amount,months,startMonth);if(preview.error){setError(preview.error);return false;}}return act(()=>financeApi.pay(id,form.reference||'',proof,paymentMethod,form.bankAccount??row?.bank_account??'',form.bankName??row?.bank_name??'',months,startMonth?`${startMonth}-01`:null),'Đã ghi nhận thanh toán và trừ quỹ.');}
  // Ghi nhận chi trực tiếp gửi khoản chi do kế toán lập. Khi mở từ kỳ chi định kỳ, gửi thanh toán cho kỳ đó.
  async function createDirectExpense(command,proof,invoice){
    if(recurringPayPeriod){const saved=await act(()=>financeApi.payRecurringPeriod(recurringPayPeriod.id,command,proof),'Đã thanh toán kỳ chi định kỳ, trừ quỹ và lưu lịch sử.');if(saved)setRecurringRevision((value)=>value+1);return saved;}
    return act(()=>financeApi.createDirectExpense(command,proof,invoice),'Đã ghi nhận chi trực tiếp, trừ quỹ và lưu lịch sử.');
  }

  const categories=data?.categories||[];const requests=data?.requests||[];const transfers=data?.fundTransfers||[];const branches=data?.branches||[];
  const stockReceipts=data?.stockReceipts||[];
  const selectedReceiptTotal=stockReceipts.filter((receipt)=>selectedReceiptIds.includes(receipt.id)).reduce((sum,receipt)=>sum+Number(receipt.amount),0);
  const branchRequests=selectedBranch==='ALL'?requests:requests.filter((item)=>String(item.branch_id)===String(selectedBranch));
  const requestDateError=dateRangeError(requestFrom,requestTo);
  const accountantRequests=branchRequests.filter((item)=>!['PAID','REJECTED'].includes(item.status))
    .filter((item)=>selectedRequestStatus==='ALL'||item.status===selectedRequestStatus)
    .filter((item)=>!requestDateError&&matchesExpenseDate(item.expense_on,requestFrom,requestTo))
    .sort((left,right)=>Number(right.status==='WAITING_ACCOUNTANT')-Number(left.status==='WAITING_ACCOUNTANT'));
  const headOfficeRequests=branchRequests
    .filter((item)=>selectedRequestStatus==='ALL'||item.status===selectedRequestStatus)
    .filter((item)=>!headOfficeRequestFrom||String(item.expense_on).slice(0,10)>=headOfficeRequestFrom)
    .filter((item)=>!headOfficeRequestTo||String(item.expense_on).slice(0,10)<=headOfficeRequestTo)
    .sort((left,right)=>Number(right.status==='WAITING_HEAD_OFFICE')-Number(left.status==='WAITING_HEAD_OFFICE'));
  // BR-163: Không hiển thị kết quả cho khoảng ngày lọc bị đảo ngược.
  const historyDateError=dateRangeError(historyFrom,historyTo);
  const historyRequests=branchRequests.filter((item)=>['PAID','REJECTED'].includes(item.status))
    .filter((item)=>historyStatus==='ALL'||item.status===historyStatus)
    .filter((item)=>!historyDateError&&matchesExpenseDate(item.expense_on,historyFrom,historyTo));
  // BR-163: Không hiển thị kết quả cho khoảng ngày lọc bị đảo ngược.
  const fundDateError=fundFrom&&fundTo&&fundFrom>fundTo?'Ngày bắt đầu lọc phải bằng hoặc trước ngày kết thúc lọc.':'';
  const visibleFundTransfers=transfers.filter((item)=>fundStatus==='ALL'||item.status===fundStatus)
    .filter((item)=>!fundDateError&&(!fundFrom||String(item.sent_on).slice(0,10)>=fundFrom)&&(!fundTo||String(item.sent_on).slice(0,10)<=fundTo));
  const receivedTotal=transfers.filter((item)=>item.status==='RECEIVED').reduce((sum,item)=>sum+Number(item.amount||0),0);
  const waitingTotal=transfers.filter((item)=>item.status==='WAITING_CONFIRMATION').reduce((sum,item)=>sum+Number(item.amount||0),0);
  const openRequests=requests.filter((item)=>!['PAID','REJECTED'].includes(item.status));
  const closedRequests=requests.filter((item)=>['PAID','REJECTED'].includes(item.status));
  const selectedRequestCategory=categories.find((item)=>String(item.id)===String(request.categoryId));
  const isReimbursement = requestKind === 'REIMBURSEMENT';
  const usingStockReceipts = isReimbursement && selectedReceiptIds.length > 0;
  const requestAmount = usingStockReceipts ? selectedReceiptTotal : request.amount;
  const recipient = data?.reimbursementRecipient;
  const reimbursementNeedsApproval = isReimbursement && Number(requestAmount) > reimbursementApprovalLimit;
  const accountantExpenseTabs=[['requests','Đề nghị thanh toán và hoàn ứng'],['recurring','Chi định kỳ'],['drawer','Cấp tiền két'],['history','Lịch sử thanh toán và hoàn ứng'],['categories','Hạng mục chi phí']];
  const headOfficeTabs=[['fund','Cấp quỹ'],['expense_requests','Đề nghị thanh toán và hoàn ứng']];

  return <main className={`finance-page${role==='HEAD_OFFICE_MANAGER'?' finance-page-head-office':''}${role==='BRANCH_MANAGER'?' finance-page-branch-expenses':''}`}>
    <header className="finance-heading"><div><h1>{role==='HEAD_OFFICE_MANAGER'?'Quỹ & duyệt chi toàn chuỗi':role==='ACCOUNTANT'?accountantSection==='payments'?'Xác nhận tiếp nhận quỹ':'Chi và hoàn ứng':'Chi phí cơ sở'}</h1></div><div className="finance-heading-actions">{role==='ACCOUNTANT'&&accountantSection==='plus'&&<button type="button" className="finance-primary-action" onClick={()=>{setRecurringPayPeriod(null);setDirectDialogOpen(true);}}>＋ Ghi nhận chi trực tiếp</button>}<button type="button" onClick={()=>{reload();setRecurringRevision((value)=>value+1);}} disabled={loading}>Làm mới</button></div></header>
    <ToastStack error={error} notice={notice} onCloseError={()=>setError('')} onCloseNotice={()=>setNotice('')}/>

    {role==='ACCOUNTANT'&&accountantSection==='payments'&&<>
      <section className="finance-balance"><div><span>Quỹ chi của kế toán (toàn chuỗi)</span><strong>{loading?'Đang tải…':money(data?.balance)}</strong></div></section>
      {accountTab==='incoming'&&<section className="finance-panel finance-workspace-panel"><div className="finance-section-heading"><div><h2>Lịch sử tiền vào</h2></div><div className="finance-mini-total"><span>Đang hiển thị</span><strong>{visibleFundTransfers.length} yêu cầu</strong></div><div className="finance-mini-total"><span>Đã xác nhận</span><strong>{money(receivedTotal)}</strong></div><div className="finance-mini-total pending"><span>Chờ xác nhận</span><strong>{money(waitingTotal)}</strong></div></div>
        <search className="finance-request-filters" aria-label="Lọc lịch sử tiền vào"><label className="finance-branch-filter" htmlFor="finance-fund-status-filter">Trạng thái<select id="finance-fund-status-filter" value={fundStatus} onChange={(event)=>setFundStatus(event.target.value)}><option value="ALL">Tất cả trạng thái</option><option value="WAITING_CONFIRMATION">Chờ kế toán xác nhận</option><option value="RECEIVED">Đã nhận</option></select></label><label className="finance-branch-filter" htmlFor="finance-fund-from-filter">Từ ngày<input id="finance-fund-from-filter" type="date" value={fundFrom} onChange={(event)=>setFundFrom(event.target.value)}/></label><label className="finance-branch-filter" htmlFor="finance-fund-to-filter">Đến ngày<input id="finance-fund-to-filter" type="date" value={fundTo} onChange={(event)=>setFundTo(event.target.value)}/></label></search>{fundDateError&&<p className="finance-error" role="alert">{fundDateError}</p>}
        <FundTransferTable rows={visibleFundTransfers} busy={busy} onConfirm={requestFundReceiptConfirmation}/>
      </section>}
    </>}
    {role==='ACCOUNTANT'&&accountantSection==='plus'&&<>
      <nav className="finance-tabs" aria-label="Chi và hoàn ứng">{accountantExpenseTabs.map(([key,label])=><button type="button" key={key} className={accountTab===key?'active':''} aria-pressed={accountTab===key} onClick={()=>changeExpenseTab(key)}>{label}</button>)}</nav>
      {accountTab==='requests'&&<section className="finance-panel finance-workspace-panel finance-accountant-request-panel"><div className="finance-section-heading"><div><h2>Đề nghị chờ xử lý</h2></div><div className="finance-mini-total pending"><span>Đang hiển thị</span><strong>{accountantRequests.length} đề nghị</strong></div></div>
        <search className="finance-request-filters finance-expense-request-filters" aria-label="Lọc đề nghị chờ xử lý">
          <BranchFilter id="finance-request-branch-filter" branches={branches} value={selectedBranch} onChange={setSelectedBranch}/>
          <label className="finance-branch-filter">Trạng thái<select value={selectedRequestStatus} onChange={(event)=>setSelectedRequestStatus(event.target.value)}><option value="ALL">Tất cả trạng thái</option>{requestStatusOptions.map((status)=><option value={status} key={status}>{statusName[status]}</option>)}</select></label>
          <label className="finance-branch-filter">Từ ngày<input type="date" value={requestFrom} onChange={(event)=>setRequestFrom(event.target.value)}/></label>
          <label className="finance-branch-filter">Đến ngày<input type="date" value={requestTo} onChange={(event)=>setRequestTo(event.target.value)}/></label>
        </search>
        {requestDateError&&<p className="finance-error" role="alert">{requestDateError}</p>}
        <RequestTable compact rows={accountantRequests} resetKey={JSON.stringify([selectedBranch,selectedRequestStatus,requestFrom,requestTo])}
          role={role} busy={busy} onReview={review} onPay={pay} paymentForms={paymentForms} setPaymentForms={setPaymentForms}
          requestFiles={requestFiles} setRequestFiles={setRequestFiles} onUploadRequestFile={uploadRequestDoc}/>
      </section>}
      {accountTab==='recurring'&&<RecurringExpensesTab branches={branches} categories={categories} busy={busy} revision={recurringRevision} actionError={error} onSave={saveRecurringExpense} onTerminate={terminateRecurringExpense} onSkip={skipRecurringPeriod} onPay={(period)=>{setRecurringPayPeriod(period);setDirectDialogOpen(true);}}/>}
      {accountTab==='drawer'&&<DrawerFundingPanel user={user} onChange={reload}/>}
      {accountTab==='history'&&<section className="finance-panel finance-workspace-panel finance-history-panel"><div className="finance-section-heading"><div><h2>Lịch sử thanh toán và hoàn ứng</h2></div><div className="finance-mini-total"><span>Đang hiển thị</span><strong>{historyRequests.length} đề nghị</strong></div></div><search className="finance-request-filters" aria-label="Lọc lịch sử thanh toán và hoàn ứng"><BranchFilter id="finance-history-branch-filter" branches={branches} value={selectedBranch} onChange={setSelectedBranch}/><label className="finance-branch-filter" htmlFor="finance-history-status-filter">Trạng thái<select id="finance-history-status-filter" value={historyStatus} onChange={(event)=>setHistoryStatus(event.target.value)}><option value="ALL">Tất cả trạng thái</option><option value="PAID">Đã thanh toán</option><option value="REJECTED">Từ chối</option></select></label><label className="finance-branch-filter" htmlFor="finance-history-from-filter">Từ ngày<input id="finance-history-from-filter" type="date" value={historyFrom} onChange={(event)=>setHistoryFrom(event.target.value)}/></label><label className="finance-branch-filter" htmlFor="finance-history-to-filter">Đến ngày<input id="finance-history-to-filter" type="date" value={historyTo} onChange={(event)=>setHistoryTo(event.target.value)}/></label></search>{historyDateError&&<p className="finance-error" role="alert">{historyDateError}</p>}
        <RequestTable rows={historyRequests} role={role} busy={busy} onReview={review} onPay={pay} paymentForms={paymentForms} setPaymentForms={setPaymentForms} requestFiles={requestFiles} setRequestFiles={setRequestFiles} onUploadRequestFile={uploadRequestDoc} historyLabel="Lịch sử thanh toán và hoàn ứng"/>
      </section>}
      {accountTab==='categories'&&<ExpenseCategoriesTab categories={categories} busy={busy} error={error} onSave={saveCategory} onSetActive={setCategoryActive} onDelete={deleteCategory}/>}
    </>}

    {directDialogOpen&&role==='ACCOUNTANT'&&accountantSection==='plus'&&<DirectExpenseDialog key={recurringPayPeriod?.id||'direct'} branches={branches} categories={categories} busy={busy} recurringPeriod={recurringPayPeriod} onClose={()=>{setDirectDialogOpen(false);setRecurringPayPeriod(null);}} onSubmit={createDirectExpense}/>}

    {role==='HEAD_OFFICE_MANAGER'&&<>
      <nav className="finance-tabs" aria-label="Cấp quỹ và phê duyệt chi">{headOfficeTabs.map(([key,label])=><button type="button" key={key} className={headOfficeTab===key?'active':''} aria-pressed={headOfficeTab===key} onClick={()=>{setHeadOfficeTab(key);const params=new URLSearchParams(location.search);if(key==='expense_requests')params.set('tab',key);else params.delete('tab');navigate({pathname:location.pathname,search:params.toString()?`?${params}`:''});}}>{label}</button>)}</nav>
      {headOfficeTab==='fund'&&<section className="finance-panel finance-fund-panel finance-approval-workspace">
        <div className="finance-section-heading"><div><span className="finance-section-eyebrow">QUẢN TRỊ TÀI CHÍNH · TOÀN CHUỖI</span><h2>Cấp quỹ</h2><p>Theo dõi yêu cầu chuyển tiền và xác nhận tiếp nhận từ kế toán.</p></div><button ref={fundDialogTriggerRef} type="button" className="finance-primary-action" onClick={()=>{setError('');setNotice('');setFund({amount:'50000000',sentOn:today(),reference:'',proof:null});setFundDialogOpen(true);}}><span aria-hidden="true">＋ </span>Cấp Quỹ kế toán</button></div>
        <div className="finance-fund-summary"><article><span>Tổng số yêu cầu</span><strong>{transfers.length}</strong></article><article className="pending"><span>Chờ kế toán xác nhận</span><strong>{money(waitingTotal)}</strong></article><article className="received"><span>Đã xác nhận vào quỹ</span><strong>{money(receivedTotal)}</strong></article></div>
        <div className="finance-section-heading finance-list-heading"><div><h3>Yêu cầu chuyển tiền</h3><p>{transfers.length} yêu cầu</p></div></div>
        <search className="finance-request-filters" aria-label="Lọc yêu cầu cấp quỹ"><div className="finance-filter-intro"><strong>Lịch sử chuyển quỹ</strong><span>Lọc theo ngày gửi để tìm nhanh giao dịch.</span></div><label className="finance-branch-filter">Từ ngày<input type="date" value={headOfficeFundFrom} onChange={(event)=>setHeadOfficeFundFrom(event.target.value)}/></label><label className="finance-branch-filter">Đến ngày<input type="date" value={headOfficeFundTo} onChange={(event)=>setHeadOfficeFundTo(event.target.value)}/></label><button className="finance-filter-reset" type="button" onClick={()=>{setHeadOfficeFundFrom('');setHeadOfficeFundTo('');}}>Xóa ngày lọc</button></search>
        <FundTransferTable rows={transfers.filter((item)=>!headOfficeFundFrom||String(item.sent_on).slice(0,10)>=headOfficeFundFrom).filter((item)=>!headOfficeFundTo||String(item.sent_on).slice(0,10)<=headOfficeFundTo)} busy={busy} fundFiles={fundFiles} setFundFiles={setFundFiles} onUpload={uploadFundProof}/>
      </section>}
      {headOfficeTab==='expense_requests'&&<section className="finance-panel finance-accountant-request-panel finance-approval-workspace"><div className="finance-section-heading"><div><span className="finance-section-eyebrow">QUẢN TRỊ TÀI CHÍNH · TOÀN CHUỖI</span><h2>Đề nghị thanh toán và hoàn ứng</h2><p>Rà soát đề nghị theo cơ sở, trạng thái và thời gian. Khoản vượt ngưỡng hiện hành cần quản lý cấp cao duyệt.</p>{onPolicies&&<button type="button" className="finance-filter-reset" onClick={onPolicies}>Xem chính sách ngưỡng duyệt</button>}</div><div className="finance-mini-total pending"><span>Kết quả phù hợp</span><strong>{headOfficeRequests.length} đề nghị</strong></div></div><search className="finance-request-filters" aria-label="Lọc đề nghị thanh toán và hoàn ứng"><BranchFilter id="finance-head-office-request-branch-filter" branches={branches} value={selectedBranch} onChange={setSelectedBranch}/><label className="finance-branch-filter" htmlFor="finance-head-office-request-status-filter">Trạng thái<select id="finance-head-office-request-status-filter" value={selectedRequestStatus} onChange={(event)=>setSelectedRequestStatus(event.target.value)}><option value="ALL">Tất cả trạng thái</option>{headOfficeRequestStatusOptions.map((status)=><option key={status} value={status}>{statusName[status]}</option>)}</select></label><label className="finance-branch-filter">Từ ngày<input type="date" value={headOfficeRequestFrom} onChange={(event)=>setHeadOfficeRequestFrom(event.target.value)}/></label><label className="finance-branch-filter">Đến ngày<input type="date" value={headOfficeRequestTo} onChange={(event)=>setHeadOfficeRequestTo(event.target.value)}/></label><button className="finance-filter-reset" type="button" onClick={()=>{setSelectedBranch('');setSelectedRequestStatus('ALL');setHeadOfficeRequestFrom('');setHeadOfficeRequestTo('');}}>Xóa bộ lọc</button></search><RequestTable rows={headOfficeRequests} role={role} busy={busy} onReview={review} onPay={pay} paymentForms={paymentForms} setPaymentForms={setPaymentForms} requestFiles={requestFiles} setRequestFiles={setRequestFiles} onUploadRequestFile={uploadRequestDoc} compact pageSize={9999}/></section>}
    </>}

    {fundDialogOpen&&<div className="finance-confirm-backdrop" role="presentation" onMouseDown={(event)=>{if(event.target===event.currentTarget&&!busy)setFundDialogOpen(false);}}>
      <section ref={fundDialogRef} className="finance-confirm-dialog finance-fund-dialog" role="dialog" aria-modal="true" aria-labelledby="finance-fund-title" aria-describedby="finance-fund-description">
        <div className="finance-fund-dialog-heading"><div><span className="finance-dialog-eyebrow">QUỸ DÙNG CHUNG TOÀN CHUỖI</span><h2 id="finance-fund-title">Cấp Quỹ kế toán</h2></div><button type="button" aria-label="Đóng cửa sổ tạo yêu cầu" disabled={busy} onClick={()=>setFundDialogOpen(false)}>×</button></div>
        <p id="finance-fund-description">Gửi thông tin khoản đã chuyển cho kế toán đối chiếu và xác nhận nhận tiền.</p>
        <form className="finance-form finance-fund-form" onSubmit={createFund}>
          <label>Số tiền chuyển *<MoneyInput ref={fundDialogFirstFieldRef} required min="1" value={fund.amount} onValueChange={(amount)=>setFund({...fund,amount})}/><small>Nhập số tiền bằng đồng Việt Nam.</small></label>
          <label>Ngày gửi *<input required type="date" value={fund.sentOn} onChange={(event)=>setFund({...fund,sentOn:event.target.value})}/></label>
          <label>Mã giao dịch ngân hàng<input maxLength="200" value={fund.reference} onChange={(event)=>setFund({...fund,reference:event.target.value})}/></label>
          <label>Chứng từ chuyển khoản<input type="file" accept={fileAccept} onChange={(event)=>setFund({...fund,proof:event.target.files?.[0]||null})}/><small>{fund.proof?fund.proof.name:'Ảnh hoặc PDF · tối đa 20 MB · lưu nội bộ'}</small></label>
          <div className="finance-fund-dialog-note">Số dư kế toán chỉ tăng sau khi kế toán xác nhận đã nhận khoản tiền.</div>
          <div className="finance-confirm-actions"><button type="button" disabled={busy} onClick={()=>setFundDialogOpen(false)}>Hủy</button><button type="submit" className="confirm-approve" disabled={busy}>{busy?'Đang gửi…':'Gửi yêu cầu cho kế toán'}</button></div>
        </form>
      </section>
    </div>}
    <dialog ref={fundReceiptDialogRef} className="finance-confirm-dialog finance-fund-receipt-dialog" closedby="any" aria-labelledby="finance-fund-receipt-title" onClose={closeFundReceiptConfirmation}>
      <span className="finance-dialog-eyebrow">XÁC NHẬN TIẾP NHẬN QUỸ</span><h1 id="finance-fund-receipt-title">Xác nhận đã nhận tiền?</h1>
      <p>{fundReceiptConfirmation&&<>Bạn xác nhận đã nhận <strong>{money(fundReceiptConfirmation.amount)}</strong> từ {fundReceiptConfirmation.sent_by_name||'Quản lý cấp cao'} cho yêu cầu {fundReceiptConfirmation.code}.</>}</p>
      <form method="dialog"><div className="finance-confirm-actions"><button value="cancel" autoFocus>Hủy</button><button value="confirm" className="confirm-approve">Xác nhận đã nhận</button></div></form>
    </dialog>

    {role==='BRANCH_MANAGER'&&<>
      {!user.readOnly&&<section className="finance-panel finance-workspace-panel finance-request-panel" aria-labelledby="finance-branch-request-title">
        <div className="finance-branch-section-heading">
          <h2 id="finance-branch-request-title">Tạo đề nghị chi</h2>
          <div className="finance-switch" role="group" aria-label="Loại đề nghị">
            <button type="button" className={!isReimbursement?'active':''} aria-pressed={!isReimbursement} disabled={busy} onClick={()=>chooseRequestKind('PAYMENT')}>Đề nghị thanh toán</button>
            <button type="button" className={isReimbursement?'active':''} aria-pressed={isReimbursement} disabled={busy} onClick={()=>chooseRequestKind('REIMBURSEMENT')}>Hoàn ứng tiền đã chi</button>
          </div>
        </div>
        <form className="finance-form finance-branch-request-form" onSubmit={createRequest}>
          {isReimbursement&&<fieldset className="finance-receipt-picker wide">
            <legend>Phiếu nhập kho đã tự chi</legend>
            <p>Chọn phiếu bạn đã thanh toán bằng tiền cá nhân để cộng vào đề nghị. Người ứng tiền: {user.username}.</p>
            {loading?<p className="finance-receipt-empty">Đang tải phiếu nhập kho…</p>:stockReceipts.length?<PaginatedList as="div" pageSize={10} className="finance-receipt-options">{stockReceipts.map((receipt)=><label className="finance-receipt-option" key={receipt.id}>
              <input type="checkbox" checked={selectedReceiptIds.includes(receipt.id)} disabled={busy} onChange={(event)=>setSelectedReceiptIds((current)=>event.target.checked?[...current,receipt.id]:current.filter((id)=>id!==receipt.id))}/>
              <span>
                <strong>{receipt.receipt_name || receipt.code}</strong>
                <small>{receipt.receipt_name && `${receipt.code} · `}{receipt.supplier_name} · {localDateTime(receipt.received_at)}</small>
              </span>
              <b>{money(receipt.amount)}</b>
            </label>)}</PaginatedList>:<p className="finance-receipt-empty">Chưa có phiếu nhập kho nào có thể chọn.</p>}
            <div className="finance-receipt-total" aria-live="polite"><span>Đã chọn {selectedReceiptIds.length} phiếu</span><strong>{money(selectedReceiptTotal)}</strong></div>
          </fieldset>}
          <div className="finance-branch-request-fields">
            <label>Hạng mục chi phí *
              <select required value={request.categoryId} onChange={(event)=>setRequest({...request,categoryId:event.target.value})}>
                <option value="">Chọn hạng mục</option>
                {categories.filter((item)=>!isReimbursement||item.reimbursement_allowed).sort((left,right)=>Object.keys(expenseGroupName).indexOf(left.category_group)-Object.keys(expenseGroupName).indexOf(right.category_group)||left.name.localeCompare(right.name,'vi')).map((item)=><option value={item.id} key={item.id}>{expenseGroupName[item.category_group]||'Khác'} · {item.name}</option>)}
              </select>
            </label>
            <label>Số tiền (₫) *
              <MoneyInput required min="1" readOnly={usingStockReceipts} value={requestAmount} onValueChange={(amount)=>setRequest({...request,amount})}/>
            </label>
            {selectedRequestCategory?.recognition_mode==='ALLOCATED'&&<p className="finance-category-hint wide">Dự kiến phân bổ {selectedRequestCategory.default_allocation_months} tháng. Kế toán xác nhận khi thanh toán.</p>}
            {isReimbursement ? <p className="finance-category-hint wide">
              {recipient?.beneficiaryName && recipient.bankName && recipient.bankAccount
                ? <>Tài khoản nhận hoàn ứng từ hồ sơ của bạn · <strong>{recipient.beneficiaryName}</strong> · {recipient.bankName} · {recipient.bankAccount}</>
                : 'Cập nhật tên chủ tài khoản, ngân hàng và số tài khoản trong Thông tin tài khoản để gửi hoàn ứng.'}
            </p> : <>
              <label>Người nhận tiền *
                <input required maxLength="160" value={request.beneficiaryName} onChange={(event)=>setRequest({...request,beneficiaryName:event.target.value})}/>
              </label>
              <label>Ngân hàng người nhận *
                <input required maxLength="120" value={request.bankName} onChange={(event)=>setRequest({...request,bankName:event.target.value})}/>
              </label>
              <label>Số tài khoản người nhận *
                <input required maxLength="80" value={request.bankAccount} onChange={(event)=>setRequest({...request,bankAccount:event.target.value})}/>
              </label>
            </>}
            <label className="wide">Nội dung/hạng mục mua{isReimbursement ? ' (không bắt buộc)' : ' *'}
              <textarea required={!isReimbursement} maxLength="1000" rows="2" value={request.description} onChange={(event)=>setRequest({...request,description:event.target.value})}/>
            </label>
          </div>
          <div className="finance-branch-request-documents" role="group" aria-labelledby="finance-branch-documents-title">
            <div className="finance-branch-documents-heading">
              <h3 id="finance-branch-documents-title">Tệp đính kèm</h3>
              <small>Tối đa 20 MB mỗi tệp</small>
            </div>
            <label>Hóa đơn/ảnh chứng minh{selectedRequestCategory?.invoice_required ? ' *' : ''}
              <input required={Boolean(selectedRequestCategory?.invoice_required)} type="file" accept={fileAccept} onChange={(event)=>setRequest({...request,invoice:event.target.files?.[0]||null})}/>
            </label>
            {!isReimbursement&&<label>Chứng từ/báo giá
              <input type="file" accept={fileAccept} onChange={(event)=>setRequest({...request,transferProof:event.target.files?.[0]||null})}/>
            </label>}
          </div>
          <div className="finance-branch-request-submit wide">
            <div className="finance-branch-request-route" aria-live="polite">
              {reimbursementNeedsApproval && <p>Khoản hoàn ứng trên {money(reimbursementApprovalLimit)} sẽ được gửi Quản lý cấp cao duyệt trước khi kế toán thanh toán.</p>}
            </div>
            <button type="submit" className="finance-primary-action" disabled={busy||loading}>Gửi {isReimbursement?'đề nghị hoàn ứng':'đề nghị thanh toán'}</button>
          </div>
        </form>
      </section>}
      <section className="finance-panel finance-workspace-panel finance-history-panel" aria-labelledby="finance-branch-history-title">
        <div className="finance-branch-section-heading">
          <h2 id="finance-branch-history-title">Lịch sử đề nghị và khoản chi</h2>
          <div className="finance-branch-history-counts">
            <span><strong>{openRequests.length}</strong> đang xử lý</span>
            <span><strong>{closedRequests.length}</strong> đã đóng</span>
          </div>
        </div>
        <RequestTable rows={requests} role={role} busy={busy} onReview={review} onPay={pay} paymentForms={paymentForms} setPaymentForms={setPaymentForms} requestFiles={requestFiles} setRequestFiles={setRequestFiles} onUploadRequestFile={uploadRequestDoc} onFillRecipient={fillRequestRecipient} actorId={user.id} historyLabel="Lịch sử đề nghị và khoản chi"/>
      </section>
    </>}
    {reviewDialog&&<div className="finance-confirm-backdrop" role="presentation" onMouseDown={(event)=>{if(event.target===event.currentTarget&&!busy)setReviewDialog(null);}}>
      <section className={`finance-confirm-dialog${reviewDialog.approve&&role==='ACCOUNTANT'?' finance-approve-payment-dialog':''}`} role="dialog" aria-modal="true" aria-labelledby="finance-confirm-title">
        {!(reviewDialog.approve&&role==='ACCOUNTANT')&&<div className="finance-confirm-icon" aria-hidden="true">{reviewDialog.approve?'✓':'!'}</div>}
        <h2 id="finance-confirm-title">{reviewDialog.approve?'Xác nhận duyệt đề nghị?':'Xác nhận từ chối đề nghị?'}</h2>
        <p>{!reviewDialog.approve ? 'Đề nghị sẽ bị từ chối và lưu vào lịch sử xử lý.' : role==='ACCOUNTANT' ? 'Duyệt và ghi nhận chi trả trong cùng một lần xác nhận.' : 'Sau khi duyệt, đề nghị sẽ chuyển sang kế toán để thanh toán.'}</p>
        <form className={reviewDialog.approve&&role==='ACCOUNTANT'?'finance-review-payment-form':''} onSubmit={confirmReview}>
          <label>{reviewDialog.approve?'Ghi chú duyệt (không bắt buộc)':'Lý do từ chối *'}<textarea rows={reviewDialog.approve&&role==='ACCOUNTANT'?2:3} required={!reviewDialog.approve} maxLength="1000" value={reviewDialog.note} onChange={(event)=>setReviewDialog({...reviewDialog,note:event.target.value})}/></label>
          {reviewDialog.approve&&role==='ACCOUNTANT'&&<fieldset className="finance-review-payment-fields"><legend>Thông tin chi trả</legend><label>Người nhận tiền<input readOnly value={reviewDialog.row.beneficiary_name || ''}/></label><label className="finance-review-payment-method">Trả bằng phương thức *<select required name="paymentMethod" value={reviewDialog.payment.paymentMethod} onChange={(event)=>setReviewDialog({...reviewDialog,payment:{...reviewDialog.payment,paymentMethod:event.target.value}})}><option value="">Chọn cách trả</option><option value="CASH">Tiền mặt</option><option value="BANK">Tiền tài khoản</option></select></label>{reviewDialog.payment.paymentMethod==='BANK'&&<><label>Số tài khoản người nhận *<input required name="bankAccount" maxLength="80" readOnly={reviewDialog.row.origin === 'BRANCH_MANAGER' || Boolean(reviewDialog.row.bank_account?.trim())} value={reviewDialog.payment.bankAccount} onChange={(event)=>setReviewDialog({...reviewDialog,payment:{...reviewDialog.payment,bankAccount:event.target.value}})}/></label><label>Ngân hàng người nhận *<input required name="bankName" maxLength="120" readOnly={reviewDialog.row.origin === 'BRANCH_MANAGER' || Boolean(reviewDialog.row.bank_name?.trim())} value={reviewDialog.payment.bankName} onChange={(event)=>setReviewDialog({...reviewDialog,payment:{...reviewDialog.payment,bankName:event.target.value}})}/></label></>}{reviewDialog.payment.paymentMethod === 'BANK' && reviewDialog.row.origin === 'BRANCH_MANAGER' && !hasRecipient(reviewDialog.row) && <p className="finance-error" role="status">Quản lý đã gửi cần bổ sung thông tin nhận tiền.</p>}<label className="finance-review-payment-reference">{reviewDialog.payment.paymentMethod==='CASH'?'Mã phiếu chi (nếu có)':'Mã giao dịch (nếu có)'}<input name="reference" maxLength="200" value={reviewDialog.payment.reference} onChange={(event)=>setReviewDialog({...reviewDialog,payment:{...reviewDialog.payment,reference:event.target.value}})}/></label>{reviewDialog.row.recognition_mode==='ALLOCATED'&&<ExpenseAllocationFields amount={reviewDialog.row.amount} months={reviewDialog.payment.allocationMonths} startMonth={reviewDialog.payment.allocationStart} onMonthsChange={(value)=>setReviewDialog({...reviewDialog,payment:{...reviewDialog.payment,allocationMonths:value}})} onStartMonthChange={(value)=>setReviewDialog({...reviewDialog,payment:{...reviewDialog.payment,allocationStart:value}})} disabled={busy}/>}<label className="finance-review-payment-proof">
            Chứng từ thanh toán (không bắt buộc)
            <input name="proof" type="file" accept={fileAccept} onChange={(event)=>setReviewDialog({...reviewDialog,payment:{...reviewDialog.payment,proof:event.target.files?.[0]||null}})}/>
            <small>{reviewDialog.payment.proof?reviewDialog.payment.proof.name:'Ảnh hoặc PDF · tối đa 20 MB'}</small>
          </label></fieldset>}
          <div className="finance-confirm-actions"><button type="button" disabled={busy} onClick={()=>setReviewDialog(null)}>Hủy</button><button type="submit" className={reviewDialog.approve?'confirm-approve':'confirm-reject'} disabled={busy || (reviewDialog.approve && role === 'ACCOUNTANT' && reviewDialog.payment.paymentMethod === 'BANK'
            && reviewDialog.row.origin === 'BRANCH_MANAGER' && !hasRecipient(reviewDialog.row))}>{busy?'Đang lưu…':reviewDialog.approve&&role==='ACCOUNTANT'?'Xác nhận duyệt và chi trả':reviewDialog.approve?'Xác nhận duyệt':'Xác nhận từ chối'}</button></div>
        </form>
      </section>
    </div>}
  </main>;
}

export default function FinancePage({ user: initialUser, onPolicies }) {
  const [user,setUser]=useState(initialUser||null);const [error,setError]=useState('');const navigate=useNavigate();
  useEffect(()=>{if(initialUser)return;let alive=true;authApi.me().then((identity)=>{if(!alive)return;if(identity.role!=='ACCOUNTANT'){navigate(identity.destination,{replace:true});return;}setUser(identity);}).catch((e)=>{if(alive)setError(message(e));});return()=>{alive=false;};},[initialUser,navigate]);
  if(error)return <p className="finance-error" role="alert">{error}</p>;
  if(!user)return <p className="finance-empty">Đang kiểm tra phiên đăng nhập…</p>;
  return <FinanceWorkspace user={user} onPolicies={onPolicies}/>;

}
