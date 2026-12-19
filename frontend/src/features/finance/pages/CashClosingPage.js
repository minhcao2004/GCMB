import AttachmentInput, { AttachmentAction } from '../../../shared/components/AttachmentInput';
import { matchesSearch } from '../../../shared/utils/searchText';
import { PaginatedTable, PaginatedList } from '../../../shared/components/Pagination';
/** Author: HuyDV. UC-98..101 / BR-95..98/208: chốt tiền mặt trong ngày, kế toán đối soát. */
import { useEffect, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { ToastStack } from '../../../shared/components/Feedback';
import { apiErrors } from '../../auth/services/authApi';
import { financeApi as api, vnd, today, emptyMessage } from '../services/financeApi';
import ShiftCashHandoverPanel from '../components/ShiftCashHandoverPanel';
import MoneyInput from '../../../shared/components/MoneyInput';
import DrawerFundingPanel from '../components/DrawerFundingPanel';
import CashClosingRegister from '../components/CashClosingRegister';
import { dateLabel as displayDate, dateKey, dateTimeLabel } from '../utils/financeDates';
import '../styles/accountant-finance-workspace.css';
import '../styles/finance.css';

const labels = {
  SUBMITTED: 'Chờ kế toán đối soát',
  NEEDS_EXPLANATION: 'Cần bổ sung',
  RECONCILED: 'Đã đối soát',
};
const message = (e) => Object.values(apiErrors(e)).join(' ');
const yesterday = () => dateKey(new Date(Date.now() - 86_400_000));

export default function CashClosingPage({ user, accounting = false, readOnly = false }) {
  const location = useLocation();
  const initialQuery = new URLSearchParams(location.search);
  // [Chốt quỹ cuối ngày] Quản lý cơ sở dùng đường dẫn branch-management để lập báo cáo. Kế toán dùng accounting để đối soát.
  const base = accounting ? '/accounting/cash-closing' : '/branch-management/cash-closing';
  const branch = accounting ? undefined : user.branchId;
  const [tab, setTab] = useState(accounting ? 'history' : 'create');
  const [date, setDate] = useState(today());
  const [remittanceDate, setRemittanceDate] = useState(yesterday);
  const [from, setFrom] = useState(initialQuery.get('from') || today().slice(0, 7) + '-01');
  const [to, setTo] = useState(initialQuery.get('to') || today());
  const [status, setStatus] = useState(initialQuery.get('status') || '');
  const [search, setSearch] = useState('');
  const [loadedPreview, setLoadedPreview] = useState(null);
  // Tab mới được render trước khi effect xóa dữ liệu của tab cũ.
  const preview = loadedPreview?.tab === tab ? loadedPreview.data : null;
  const [saved, setSaved] = useState(null);
  const [rows, setRows] = useState([]);
  const [detail, setDetail] = useState(null);
  const [actual, setActual] = useState('');
  const [explanation, setExplanation] = useState('');
  const [evidence, setEvidence] = useState(null);
  const [conclusion, setConclusion] = useState('');
  const [resolved, setResolved] = useState(false);
  const [amount, setAmount] = useState('');
  const [reason, setReason] = useState('');
  const [reference, setReference] = useState('');
  const [requestId, setRequestId] = useState(() => crypto.randomUUID());
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [refresh, setRefresh] = useState(0);
  const [confirm, setConfirm] = useState(false);

  useEffect(() => {
    if (accounting) return undefined;
    let active = true;
    setLoading(true);
    setError('');
    setDetail(null);
    setSaved(null);
    setLoadedPreview(null);
    setConfirm(false);
    if (tab === 'handover') {
      setLoading(false);
      return () => {
        active = false;
      };
    }
    const load = async () => {
      try {
        if (tab === 'remit') {
          // [Nộp tiền khỏi két] Tải số có thể nộp theo ngày nguồn để giới hạn số tiền ở biểu mẫu.
          const data = await api.get(
            base + '/remittances/preview',
            { date: remittanceDate },
            branch,
          );
          if (active) setLoadedPreview({ tab, data });
        } else if (tab === 'create') {
          // [Chốt quỹ cuối ngày] Gửi ngày nghiệp vụ của cơ sở để tải tiền đầu ngày, thu, chi và số tiền dự kiến còn trong két.
          const data = await api.get(base + '/preview', { date }, branch);
          if (!active) return;
          setLoadedPreview({ tab, data });
          if (data.existing.length) {
            // [Chốt quỹ cuối ngày] Nếu ngày đó đã có báo cáo, lấy chi tiết theo ID để hiện số thực đếm và thông tin đã lưu.
            const report = await api.get(base + '/' + data.existing[0].id, {}, branch);
            if (!active) return;
            setSaved(report);
            // [Chốt quỹ cuối ngày] Nạp số thực đếm và giải trình cũ vào form khi kế toán yêu cầu bổ sung.
            if (report.status === 'NEEDS_EXPLANATION') {
              setActual(String(report.actual_closing));
              setExplanation(report.explanation || '');
            }
          }
        } else {
          // [Chốt quỹ cuối ngày] Tải danh sách báo cáo theo khoảng ngày và trạng thái. Backend kiểm tra cơ sở người dùng được xem.
          const result = await api.get(base, { from, to, status }, branch);
          if (active) setRows(result);
        }
      } catch (e) {
        if (active) setError(message(e));
      } finally {
        if (active) setLoading(false);
      }
    };
    load();
    return () => {
      active = false;
    };
  }, [accounting, base, branch, tab, date, remittanceDate, from, to, status, refresh]);

  // Giữ cửa sổ Chi tiết từ nhánh hiện tại cùng luồng chốt/cấp két mới.
  useEffect(() => {
    if (!detail) return undefined;
    const dismiss = (event) => {
      if (event.key === 'Escape' && !busy) setDetail(null);
    };
    window.addEventListener('keydown', dismiss);
    return () => window.removeEventListener('keydown', dismiss);
  }, [detail, busy]);

  const open = async (id) => {
    setBusy(true);
    setError('');
    setConclusion('');
    setResolved(false);
    // [Chốt quỹ cuối ngày] Mở chi tiết theo ID báo cáo trong lịch sử để xem giao dịch nguồn, giải trình và minh chứng.
    try {
      setDetail(await api.get(base + '/' + id, {}, branch));
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  };
  useEffect(() => {
    if (!accounting) return;
    // [Đối soát quỹ] Mở chi tiết theo reportId khi kế toán đi từ thông báo gửi báo cáo.
    const id = new URLSearchParams(location.search).get('reportId');
    if (!id) return;
    let active = true;
    setDetail(null);
    setConclusion('');
    setResolved(false);
    api
      .get(base + '/' + id)
      .then((report) => {
        if (active) setDetail(report);
      })
      .catch((e) => {
        if (active) setError(message(e));
      });
    return () => {
      active = false;
    };
  }, [accounting, base, location.search]);
  // [Chốt quỹ cuối ngày] Quay từ chi tiết sang form của đúng ngày cần bổ sung để tải lại số liệu và phiên bản mới.
  const edit = (report) => {
    setEvidence(null);
    setConfirm(false);
    setDate(dateKey(report.business_date));
    setTab('create');
    setRefresh((previousRefresh) => previousRefresh + 1);
  };
  const changeDate = (value) => {
    setDate(value);
    setActual('');
    setExplanation('');
    setEvidence(null);
    setConfirm(false);
  };
  const changeRemittanceDate = (value) => {
    setRemittanceDate(value || yesterday());
    setAmount('');
    setConfirm(false);
    setRequestId(crypto.randomUUID());
  };
  const availableAmount = Number(preview?.availableAmount || 0);
  const remittanceBlocked = preview?.currentPeriodClosed || availableAmount <= 0;
  const exceedsAvailable = Number(amount) > availableAmount;
  // [Chốt quỹ cuối ngày] Xử lý nút xác nhận. Tab chốt quỹ gửi báo cáo tiền thực đếm, còn tab nộp tiền sử dụng API riêng.
  const submit = async (event) => {
    event.preventDefault();
    if (
      tab === 'remit' &&
      (remittanceBlocked || remittanceDate >= today() || Number(amount) <= 0 || exceedsAvailable)
    )
      return;
    if (!confirm) {
      setConfirm(true);
      return;
    }
    setBusy(true);
    setError('');
    setNotice('');
    try {
      if (tab === 'remit') {
        // [Nộp tiền khỏi két] Gửi ngày nguồn, số tiền thực nộp và mã yêu cầu rồi tải lại dữ liệu két.
        await api.post(
          base + '/remittances',
          { date: remittanceDate, amount: Number(amount), reason, reference, requestId },
          branch,
        );
        setNotice('Đã ghi khoản nộp tiền khỏi két và trừ vào số dư hiện tại.');
        setAmount('');
        setReason('');
        setReference('');
        setRequestId(crypto.randomUUID());
      } else {
        const body = new FormData();
        body.append(
          'command',
          new Blob(
            [
              JSON.stringify({
                date,
                actual: Number(actual),
                explanation,
                // [Chốt quỹ cuối ngày] Gửi cả mã phiên bản giao dịch nguồn và phiên bản báo cáo để phát hiện thay đổi trong lúc mở form.
                revision: preview.revision,
                reportVersion: saved?.report_version,
              }),
            ],
            { type: 'application/json' },
          ),
        );
        if (evidence) body.append('evidence', evidence);
        // [Chốt quỹ cuối ngày] Gửi ngày, tiền thực đếm, giải trình và tệp minh chứng nếu có đến API chốt quỹ của cơ sở.
        await api.post(base, body, branch);
        setNotice('Đã gửi báo cáo cho kế toán đối soát. Gửi chốt không tự trừ tiền khỏi két.');
        setActual('');
        setExplanation('');
        setEvidence(null);
        setFrom(date);
        setTo(date);
        setStatus('');
        // [Chốt quỹ cuối ngày] Khi gửi thành công, mở lịch sử và tải lại danh sách theo ngày của báo cáo.
        setTab('history');
      }
      setConfirm(false);
      setRefresh((previousRefresh) => previousRefresh + 1);
    } catch (e) {
      setError(message(e));
      setConfirm(false);
    } finally {
      setBusy(false);
    }
  };
  // [Đối soát quỹ] Kế toán gửi kết luận qua /reconcile hoặc yêu cầu quản lý cơ sở bổ sung qua /return.
  const review = async (returned) => {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      // [Chốt quỹ cuối ngày] Kế toán dùng nút yêu cầu bổ sung để mở lại form cho quản lý, hoặc xác nhận đã đối soát.
      await api.post(base + '/' + detail.id + (returned ? '/return' : '/reconcile'), {
        resolved,
        conclusion,
      });
      setDetail(null);
      setNotice(
        returned
          ? 'Đã yêu cầu quản lý cơ sở bổ sung báo cáo.'
          : 'Đã hoàn tất đối soát. Không phát sinh thao tác nhận hoặc nộp tiền.',
      );
      setRefresh((previousRefresh) => previousRefresh + 1);
    } catch (e) {
      setError(message(e));
    } finally {
      setBusy(false);
    }
  };
  const cashVariance = preview && actual !== '' ? Number(actual) - Number(preview.expected) : null;
  const needsExplanation = cashVariance !== null && cashVariance !== 0;
  const shown = rows.filter((row) =>
    matchesSearch(`${row.branchName} ${row.business_date} ${row.explanation || ''}`, search),
  );
  const canCorrect = saved?.status === 'NEEDS_EXPLANATION';

  return (
    <section
      className={`finance-page cash-closing-page${accounting ? ' cash-closing-accountant' : ''}`}
    >
      <h1>{accounting ? 'Đối soát quỹ' : 'Chốt quỹ cuối ngày'}</h1>
      {accounting ? (
        <CashClosingRegister refresh={refresh} busy={busy} onOpen={open} />
      ) : (
        <nav className="finance-tabs" aria-label="Báo cáo thu ngân">
          <button
            aria-current={tab === 'create' ? 'page' : undefined}
            onClick={() => setTab('create')}
          >
            Báo cáo cuối ngày
          </button>
          <button
            aria-current={tab === 'history' ? 'page' : undefined}
            onClick={() => setTab('history')}
          >
            Lịch sử báo cáo
          </button>
          <button
            aria-current={tab === 'remit' ? 'page' : undefined}
            onClick={() => setTab('remit')}
          >
            Nộp tiền khỏi két
          </button>
          <button
            aria-current={tab === 'handover' ? 'page' : undefined}
            onClick={() => setTab('handover')}
          >
            Bàn giao ca
          </button>
        </nav>
      )}
      {tab === 'handover' ? (
        <ShiftCashHandoverPanel user={user} manager readOnly={readOnly} />
      ) : (
        <>
          {!accounting && preview?.pendingHandovers > 0 && (
            <p className="finance-warning" role="status">
              Có {preview.pendingHandovers} bàn giao ca chênh lệch cần xử lý.{' '}
              <button type="button" onClick={() => setTab('handover')}>
                Xem bàn giao ca
              </button>
            </p>
          )}
          <ToastStack
            error={error}
            notice={notice}
            onCloseError={() => setError('')}
            onCloseNotice={() => setNotice('')}
          />
          {!accounting && (
            <div className="finance-toolbar">
              {tab === 'remit' ? (
                <label>
                  Ngày nguồn tiền
                  <input
                    type="date"
                    value={remittanceDate}
                    min="2000-01-01"
                    max={preview?.latestSourceDate || yesterday()}
                    disabled={busy}
                    onChange={(e) => changeRemittanceDate(e.target.value)}
                  />
                </label>
              ) : tab === 'create' ? (
                <label>
                  Ngày
                  <input
                    type="date"
                    value={date}
                    max={today()}
                    onChange={(e) => changeDate(e.target.value)}
                  />
                </label>
              ) : (
                <>
                  <label>
                    Tìm kiếm
                    <input
                      value={search}
                      placeholder="Cơ sở, ngày, giải trình…"
                      onChange={(e) => setSearch(e.target.value)}
                    />
                  </label>
                  <label>
                    Từ ngày
                    <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} />
                  </label>
                  <label>
                    Đến ngày
                    <input type="date" value={to} onChange={(e) => setTo(e.target.value)} />
                  </label>
                  <label>
                    Trạng thái
                    <select value={status} onChange={(e) => setStatus(e.target.value)}>
                      <option value="">Tất cả</option>
                      {Object.entries(labels).map(([key, value]) => (
                        <option key={key} value={key}>
                          {value}
                        </option>
                      ))}
                    </select>
                  </label>
                </>
              )}
              <button
                disabled={loading || busy}
                onClick={() => setRefresh((previousRefresh) => previousRefresh + 1)}
              >
                Tải lại
              </button>
            </div>
          )}
          {!accounting && loading ? (
            <p role="status">Đang tải…</p>
          ) : preview && (tab === 'create' || tab === 'remit') ? (
            <>
              {tab === 'remit' ? (
                <section
                  className="cash-drawer-workspace"
                  aria-label="Nộp tiền và cấp lại tiền két"
                >
                  <form className="finance-card" onSubmit={submit}>
                    <h2>Ghi nhận khoản tiền đã nộp khỏi két</h2>
                    <p>Chọn ngày đã kết thúc. Khoản nộp được ghi vào ngày tiền thực sự rời két.</p>
                    <Line label="Số dư két hiện tại" value={preview.currentBalance} />
                    <Line
                      label={`Còn có thể nộp từ ngày ${displayDate(remittanceDate)}`}
                      value={preview.availableAmount}
                    />
                    {preview.currentPeriodClosed ? (
                      <p className="finance-warning">
                        Kỳ tài chính của ngày ghi nhận khoản nộp đã khóa.
                      </p>
                    ) : (
                      availableAmount <= 0 && (
                        <p className="finance-info">Không còn tiền có thể nộp từ ngày đã chọn.</p>
                      )
                    )}
                    <fieldset disabled={busy || readOnly || remittanceBlocked}>
                      <button
                        type="button"
                        onClick={() => {
                          setAmount(String(preview.availableAmount));
                          setConfirm(false);
                        }}
                      >
                        Điền số tiền tối đa
                      </button>
                      <label>
                        Số tiền đã nộp *
                        <MoneyInput
                          required
                          min="1"
                          value={amount}
                          onValueChange={(value) => {
                            setAmount(value);
                            setConfirm(false);
                          }}
                        />
                      </label>
                      {exceedsAvailable && (
                        <p className="finance-warning" role="alert">
                          Số tiền vượt mức có thể nộp từ ngày đã chọn.
                        </p>
                      )}
                      <label>
                        Nội dung / nơi hoặc người nhận *
                        <textarea
                          required
                          maxLength={2000}
                          value={reason}
                          onChange={(e) => {
                            setReason(e.target.value);
                            setConfirm(false);
                          }}
                        />
                      </label>
                      <label>
                        Mã chứng từ (không bắt buộc)
                        <input
                          maxLength={200}
                          value={reference}
                          onChange={(e) => {
                            setReference(e.target.value);
                            setConfirm(false);
                          }}
                        />
                      </label>
                      {confirm && (
                        <p className="finance-warning">
                          Xác nhận đã nộp {vnd(amount)}? Khoản này sẽ giảm số dư két và được giữ
                          trong lịch sử.
                        </p>
                      )}
                      <ConfirmButtons
                        confirm={confirm}
                        busy={busy}
                        disabled={exceedsAvailable}
                        cancel={() => setConfirm(false)}
                        label="Ghi nhận đã nộp tiền"
                      />
                    </fieldset>
                  </form>
                  <DrawerFundingPanel
                    user={user}
                    refreshKey={refresh}
                    onChange={() => setRefresh((previousRefresh) => previousRefresh + 1)}
                  />
                </section>
              ) : (
                <div className="finance-columns">
                  <article className="finance-card">
                    <h2>Số liệu hệ thống · {displayDate(date)}</h2>
                    <ReportSummary source={preview} />
                    <details>
                      <summary>Giao dịch tiền mặt trong ngày</summary>
                      <MovementTable rows={preview.movements} />
                    </details>
                  </article>
                  <form className="finance-card" onSubmit={submit}>
                    <h2>{canCorrect ? 'Bổ sung báo cáo' : 'Đối chiếu thực tế'}</h2>
                    {saved && !canCorrect ? (
                      <>
                        <p className="finance-info">
                          {labels[saved.status]} · Tiền mặt thực đếm: {vnd(saved.actual_closing)}
                        </p>
                        <button
                          type="button"
                          onClick={() => {
                            setTab('history');
                            setFrom(date);
                            setTo(date);
                            setStatus('');
                          }}
                        >
                          Xem báo cáo đã gửi
                        </button>
                      </>
                    ) : preview.closingBlocked && !canCorrect ? (
                      <p className="finance-warning">
                        Ngày này chỉ được xem. Không được chốt lùi trước ngày{' '}
                        {displayDate(preview.lastClosingDate)}.
                      </p>
                    ) : (
                      <fieldset disabled={busy || readOnly}>
                        {canCorrect && (
                          <div className="finance-warning">
                            {saved.reviews
                              .filter((reviewItem) => reviewItem.decision === 'NEEDS_EXPLANATION')
                              .slice(-1)
                              .map((reviewItem) => (
                                <p key={reviewItem.id}>Kế toán yêu cầu: {reviewItem.note}</p>
                              ))}
                            <p>
                              Lưu thành phiên bản mới; giữ nguyên báo cáo và minh chứng đã gửi trước
                              đó.
                            </p>
                          </div>
                        )}
                        <label>
                          Tiền mặt thực đếm cuối ngày *
                          <MoneyInput
                            required
                            value={actual}
                            onValueChange={(value) => {
                              setActual(value);
                              setConfirm(false);
                            }}
                          />
                        </label>
                        {cashVariance !== null && (
                          <Difference label="Chênh lệch tiền mặt" value={cashVariance} />
                        )}
                        {needsExplanation && (
                          <p className="finance-warning" role="alert">
                            Tiền kiểm đếm chênh lệch{' '}
                            {Math.abs(cashVariance).toLocaleString('vi-VN')} đ so với số tiền dự
                            kiến. Vui lòng kiểm tra lại và nhập lý do chênh lệch trước khi xác nhận
                            chốt quỹ.
                          </p>
                        )}
                        <label>
                          Giải trình {needsExplanation ? '*' : '(không bắt buộc)'}
                          <textarea
                            required={needsExplanation}
                            maxLength={2000}
                            value={explanation}
                            onChange={(e) => {
                              setExplanation(e.target.value);
                              setConfirm(false);
                            }}
                          />
                        </label>
                        <label>
                          Minh chứng (không bắt buộc)
                          <AttachmentInput
                            file={evidence}
                            key={date + '-' + refresh}
                            accept=".jpg,.jpeg,.png,.webp,.heic,.heif,.pdf"
                            onChange={(e) => {
                              setEvidence(e.target.files[0] || null);
                              setConfirm(false);
                            }}
                          />
                          <small>Tối đa 20 MB. Ảnh hoặc PDF.</small>
                        </label>
                        {confirm && (
                          <p className="finance-info">
                            Xác nhận gửi tiền mặt thực đếm {vnd(actual)} cho kế toán đối soát?
                          </p>
                        )}
                        <ConfirmButtons
                          confirm={confirm}
                          busy={busy}
                          cancel={() => setConfirm(false)}
                          label="Gửi kế toán đối soát"
                        />
                      </fieldset>
                    )}
                  </form>
                </div>
              )}
            </>
          ) : (
            <div>
              {!accounting && tab === 'history' && (
                <article className="finance-card finance-table-wrap">
                  <PaginatedTable pageSize={5}>
                    <thead>
                      <tr>
                        <th>Ngày / cơ sở</th>
                        <th>Thực đếm</th>
                        <th>Chênh lệch tiền mặt</th>
                        <th>Trạng thái</th>
                        <th />
                      </tr>
                    </thead>
                    <tbody>
                      {shown.map((row) => (
                        <tr key={row.id}>
                          <td>
                            {displayDate(row.business_date)}
                            <small>{row.branchName}</small>
                          </td>
                          <td>{vnd(row.actual_closing)}</td>
                          <td>{vnd(row.variance)}</td>
                          <td>{labels[row.status]}</td>
                          <td>
                            <button disabled={busy} onClick={() => open(row.id)}>
                              Chi tiết
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </PaginatedTable>
                  {!shown.length && <p>{emptyMessage}</p>}
                </article>
              )}
              {detail && (
                <div className="cash-closing-dialog-backdrop">
                  <article
                    className="finance-card cash-closing-dialog"
                    role="dialog"
                    aria-modal="true"
                    aria-labelledby="cash-closing-dialog-title"
                  >
                    <div className="finance-actions">
                      <h2 id="cash-closing-dialog-title">
                        {displayDate(detail.business_date)} · {detail.branchName}
                      </h2>
                      <button
                        type="button"
                        autoFocus
                        disabled={busy}
                        onClick={() => setDetail(null)}
                      >
                        Đóng
                      </button>
                    </div>
                    {error && (
                      <p className="finance-error" role="alert">
                        {error}
                      </p>
                    )}
                    <p>
                      {labels[detail.status]} · Người gửi: {detail.submittedBy} · Phiên bản{' '}
                      {detail.report_version || 'cũ'}
                    </p>
                    <ReportSummary source={detail.source} />
                    <Line label="Tiền mặt thực đếm" value={detail.actual_closing} />
                    <Difference label="Chênh lệch tiền mặt" value={detail.variance} />
                    <p>Giải trình: {detail.explanation || 'Không có.'}</p>
                    {detail.evidence.map((evidenceFile) => (
                      <AttachmentAction
                        label={'Tải minh chứng phiên bản ' + (evidenceFile.revision || 'cũ')}
                        filename={evidenceFile.name}
                        path={
                          !branch
                            ? base + '/' + detail.id + '/evidence?revision=' + evidenceFile.revision
                            : undefined
                        }
                        key={evidenceFile.revision}
                        onClick={async () => {
                          try {
                            await api.download(
                              base +
                                '/' +
                                detail.id +
                                '/evidence?revision=' +
                                evidenceFile.revision,
                              evidenceFile.name,
                              branch,
                            );
                          } catch (e) {
                            setError(message(e));
                          }
                        }}
                      />
                    ))}
                    <details>
                      <summary>Giao dịch nguồn lúc gửi</summary>
                      <MovementTable rows={detail.source.movements || []} />
                    </details>
                    {detail.versions?.length > 1 && (
                      <details>
                        <summary>Lịch sử các phiên bản báo cáo</summary>
                        {
                          <PaginatedList pageSize={5}>
                            {detail.versions.map((version) => (
                              <div key={version.revision} className="finance-info">
                                <strong>
                                  Phiên bản {version.revision} · {version.username} ·{' '}
                                  {dateTimeLabel(version.submitted_at)}
                                </strong>
                                <p>
                                  Thực đếm {vnd(version.payload.actual_closing)} · Chênh lệch{' '}
                                  {vnd(version.payload.variance)}
                                </p>
                                <p>{version.payload.explanation || 'Không có giải trình.'}</p>
                              </div>
                            ))}
                          </PaginatedList>
                        }
                      </details>
                    )}
                    {
                      <PaginatedList pageSize={5}>
                        {detail.reviews.map((reviewItem) => (
                          <div className="finance-info" key={reviewItem.id}>
                            <strong>
                              {reviewItem.decision === 'RECONCILED'
                                ? 'Kết luận đối soát'
                                : 'Yêu cầu bổ sung'}{' '}
                              · {reviewItem.username}
                            </strong>
                            <p>{reviewItem.note}</p>
                          </div>
                        ))}
                      </PaginatedList>
                    }
                    {!accounting && detail.status === 'NEEDS_EXPLANATION' && !readOnly && (
                      <button className="finance-primary" onClick={() => edit(detail)}>
                        Bổ sung báo cáo
                      </button>
                    )}
                    {accounting && detail.status === 'SUBMITTED' && (
                      <form
                        onSubmit={(e) => {
                          e.preventDefault();
                          review(false);
                        }}
                      >
                        <label>
                          Kết luận / nội dung cần bổ sung (không bắt buộc)
                          <textarea
                            maxLength={2000}
                            value={conclusion}
                            onChange={(e) => setConclusion(e.target.value)}
                          />
                        </label>
                        <label className="finance-check">
                          <input
                            type="checkbox"
                            checked={resolved}
                            onChange={(e) => setResolved(e.target.checked)}
                          />
                          Tôi đã kiểm tra số liệu, minh chứng và giải quyết chênh lệch.
                        </label>
                        <div className="finance-actions">
                          <button type="button" disabled={busy} onClick={() => review(true)}>
                            Yêu cầu bổ sung
                          </button>
                          <button className="finance-primary" disabled={busy || !resolved}>
                            Hoàn tất đối soát
                          </button>
                        </div>
                      </form>
                    )}
                  </article>
                </div>
              )}
            </div>
          )}
        </>
      )}
    </section>
  );
}

function ConfirmButtons({ confirm, busy, disabled, cancel, label }) {
  return (
    <div className="finance-actions">
      {confirm && (
        <button type="button" onClick={cancel}>
          Quay lại
        </button>
      )}
      <button className="finance-primary" disabled={busy || disabled}>
        {busy ? 'Đang gửi…' : confirm ? 'Xác nhận · ' + label : label}
      </button>
    </div>
  );
}
function Line({ label, value }) {
  return (
    <div className="finance-line">
      <span>{label}</span>
      <strong>{vnd(value)}</strong>
    </div>
  );
}
function Difference({ label, value }) {
  return (
    <p className={Number(value) === 0 ? 'finance-success' : 'finance-warning'}>
      {label}: <strong>{vnd(value)}</strong>
    </p>
  );
}
function ReportSummary({ source }) {
  return (
    <>
      <h3>Tiền mặt</h3>
      <Line label="Tồn đầu ngày" value={source.opening} />
      <Line label="Thu tiền mặt trong ngày" value={source.cashReceipts ?? source.cashIn} />
      {Number(source.drawerFunding) > 0 && (
        <Line label="Tiền được kế toán cấp vào két" value={source.drawerFunding} />
      )}
      <Line label="Tiền đã nộp khỏi két trong ngày" value={source.remitted ?? 0} />
      {Number(source.countAdjustment) !== 0 && source.countAdjustment != null && (
        <Line
          label="Điều chỉnh kiểm đếm đã đối soát (không phải khoản thu/chi mới)"
          value={source.countAdjustment}
        />
      )}
      <Line label="Tiền mặt dự kiến cuối ngày" value={source.expected} />
    </>
  );
}
function MovementTable({ rows }) {
  return (
    <div className="finance-table-wrap cash-closing-movements">
      <PaginatedTable pageSize={5}>
        <thead>
          <tr>
            <th>Giao dịch</th>
            <th>Số tiền</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((r) => (
            <tr key={r.id}>
              <td>
                {r.description?.replace(/\s+BK-[A-Z0-9-]+$/i, '')}
                <small>{new Date(r.time).toLocaleString('vi-VN')}</small>
              </td>
              <td>{vnd(r.amount)}</td>
            </tr>
          ))}
        </tbody>
      </PaginatedTable>
      {!rows.length && <p>Không có giao dịch tiền mặt trong ngày.</p>}
    </div>
  );
}
