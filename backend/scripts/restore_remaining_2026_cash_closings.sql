-- Load cash rows from the authenticated local-workflow-thin archive into
-- archived_cash(table_name text, row_data jsonb) in this transaction first.
SET LOCAL lock_timeout = '15s';

DO $check$
BEGIN
  PERFORM id FROM gcmb.financial_period
  WHERE month>=DATE '2026-03-01' AND month<DATE '2026-12-01'
  ORDER BY month FOR UPDATE;
  IF (SELECT count(*) FROM gcmb.financial_period WHERE month BETWEEN '2026-03-01' AND '2026-11-01')<>9
     OR (SELECT count(*) FROM gcmb.financial_period WHERE month IN ('2026-10-01','2026-11-01') AND status='OPEN')<>2 THEN
    RAISE EXCEPTION 'Expected nine periods, with October and November open';
  END IF;
END
$check$;

CREATE TEMP TABLE expected_dates ON COMMIT DROP AS
SELECT DISTINCT e.account_id,t.booking_date AS business_date
FROM gcmb.financial_entry e JOIN gcmb.financial_transaction t ON t.id=e.transaction_id
JOIN gcmb.financial_account a ON a.id=e.account_id AND a.kind='CASH_DRAWER'
WHERE t.booking_date>=DATE '2026-03-01' AND t.booking_date<DATE '2026-12-01'
  AND NOT EXISTS (SELECT 1 FROM gcmb.daily_cash_closing c WHERE c.account_id=e.account_id AND c.business_date=t.booking_date);
CREATE UNIQUE INDEX ON expected_dates(account_id,business_date);
CREATE TEMP TABLE restore_candidates ON COMMIT DROP AS
SELECT c.*
FROM archived_cash a CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.daily_cash_closing,a.row_data) c
JOIN gcmb.financial_account k ON k.id=c.account_id AND k.branch_id=c.branch_id AND k.kind='CASH_DRAWER'
JOIN expected_dates d ON d.account_id=c.account_id AND d.business_date=c.business_date
WHERE a.table_name='daily_cash_closing' AND c.status='RECONCILED';
CREATE TEMP TABLE cash_scope ON COMMIT DROP AS
SELECT DISTINCT c.id AS account_id,c.branch_id,b.timezone,DATE '2026-12-01'::timestamp AT TIME ZONE b.timezone cutoff
FROM gcmb.financial_account c JOIN gcmb.branch b ON b.id=c.branch_id
JOIN (SELECT DISTINCT account_id FROM expected_dates) d ON d.account_id=c.id
WHERE c.kind='CASH_DRAWER';
CREATE TEMP TABLE cash_movements ON COMMIT DROP AS
SELECT a.account_id,e.id::text id,t.occurred_at AS time,e.amount_signed amount,
       CASE WHEN p.purpose='DEPOSIT' THEN 'DEPOSIT' WHEN p.purpose='BILL' THEN 'CHECKOUT' ELSE t.kind END kind,t.reason description
FROM cash_scope a JOIN gcmb.financial_entry e ON e.account_id=a.account_id
JOIN gcmb.financial_transaction t ON t.id=e.transaction_id AND t.occurred_at<a.cutoff
LEFT JOIN gcmb.payment p ON p.id=t.payment_id
UNION ALL
SELECT a.account_id,p.id::text,p.received_at,p.amount,
       CASE WHEN p.purpose='DEPOSIT' THEN 'DEPOSIT' ELSE 'CHECKOUT' END,'Thu tiền mặt '||b.code
FROM cash_scope a JOIN gcmb.payment p ON p.branch_id=a.branch_id AND p.method='CASH' AND p.received_at<a.cutoff
JOIN gcmb.booking b ON b.id=p.booking_id
WHERE NOT EXISTS (SELECT 1 FROM gcmb.financial_transaction t JOIN gcmb.financial_entry e ON e.transaction_id=t.id WHERE t.payment_id=p.id)
UNION ALL
SELECT a.account_id,m.id,m.time,m.amount,m.kind,m.description
FROM cash_scope a JOIN gcmb.cash_handover_movement m ON m.account_id=a.account_id AND m.time<a.cutoff
UNION ALL
SELECT a.account_id,m.id,m.time,m.amount,m.kind,m.description
FROM cash_scope a JOIN gcmb.daily_till_movement m ON m.account_id=a.account_id AND m.time<a.cutoff
UNION ALL
SELECT a.account_id,m.id,m.time,m.amount,m.kind,m.description
FROM cash_scope a JOIN gcmb.drawer_funding_movement m ON m.account_id=a.account_id AND m.time<a.cutoff;

CREATE TEMP TABLE cash_day_totals ON COMMIT DROP AS
SELECT m.account_id,(m.time AT TIME ZONE s.timezone)::date AS business_date,
       COALESCE(sum(m.amount) FILTER (WHERE m.amount>0),0) AS cash_in,
       COALESCE(-sum(m.amount) FILTER (WHERE m.amount<0),0) AS cash_out,
       jsonb_agg(jsonb_build_object('id',m.id,'time',to_char(m.time AT TIME ZONE 'UTC','YYYY-MM-DD"T"HH24:MI:SS.MS"Z"'),
             'amount',m.amount,'kind',m.kind,'description',m.description) ORDER BY m.time,m.id) AS movements
FROM cash_movements m JOIN cash_scope s ON s.account_id=m.account_id GROUP BY 1,2;
CREATE UNIQUE INDEX ON cash_day_totals(account_id,business_date);
CREATE TEMP TABLE expected_cash_by_day ON COMMIT DROP AS
WITH day_keys AS (
    SELECT account_id,business_date FROM cash_day_totals
    UNION SELECT account_id,business_date FROM expected_dates
)
SELECT k.account_id,k.business_date,
       COALESCE(sum(COALESCE(t.cash_in-t.cash_out,0)) OVER (
         PARTITION BY k.account_id ORDER BY k.business_date ROWS BETWEEN UNBOUNDED PRECEDING AND 1 PRECEDING
       ),0) AS opening,
       COALESCE(t.cash_in,0) AS cash_in,COALESCE(t.cash_out,0) AS cash_out,COALESCE(t.movements,'[]') AS movements
FROM day_keys k LEFT JOIN cash_day_totals t USING(account_id,business_date);
CREATE UNIQUE INDEX ON expected_cash_by_day(account_id,business_date);
CREATE TEMP TABLE compared_closings ON COMMIT DROP AS
SELECT c.*, v.movements,
       c.opening_amount=v.opening AND c.cash_in=v.cash_in AND c.cash_out=v.cash_out AS totals_match,
       c.cash_in=v.cash_in AND c.cash_out=v.cash_out AS day_totals_match
FROM restore_candidates c JOIN expected_cash_by_day v USING(account_id,business_date);

DO $check$
BEGIN
  IF EXISTS (
    SELECT 1
    FROM (VALUES ('2026-03',483),('2026-04',464),('2026-05',488),('2026-06',472),('2026-07',488),
                 ('2026-08',487),('2026-09',458),('2026-10',486),('2026-11',275)) expected(period_key,quantity)
    LEFT JOIN (SELECT to_char(business_date,'YYYY-MM') AS period_key,count(*) AS quantity FROM compared_closings
               WHERE totals_match GROUP BY 1) matched USING(period_key)
    WHERE expected.quantity IS DISTINCT FROM matched.quantity
  ) OR EXISTS (SELECT 1 FROM compared_closings WHERE NOT totals_match) THEN
    RAISE EXCEPTION 'Archive and ledger no longer match the identified reports';
  END IF;
END
$check$;

CREATE TEMP TABLE october_review ON COMMIT DROP AS
SELECT id,source_snapshot || jsonb_build_object('movements',movements) AS source
FROM (
  SELECT DISTINCT ON (account_id) id,account_id,business_date,source_snapshot,movements
  FROM compared_closings WHERE business_date>=DATE '2026-10-01' AND business_date<DATE '2026-11-01'
  ORDER BY account_id,business_date DESC,id
) per_drawer
ORDER BY business_date DESC,id LIMIT 2;

UPDATE restore_candidates c
SET status='SUBMITTED',source_snapshot=o.source
FROM october_review o WHERE o.id=c.id;

INSERT INTO gcmb.daily_cash_closing SELECT * FROM restore_candidates;

INSERT INTO gcmb.cash_closing_report_revision(closing_id,revision,payload,submitted_by,submitted_at)
SELECT v.closing_id,v.revision,
       CASE WHEN o.id IS NULL THEN v.payload ELSE v.payload || jsonb_build_object('source',o.source) END,
       v.submitted_by,v.submitted_at
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_closing_report_revision,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
LEFT JOIN october_review o ON o.id=c.id
WHERE a.table_name='cash_closing_report_revision';

INSERT INTO gcmb.cash_closing_report(closing_id,revision,state)
SELECT v.closing_id,v.revision,CASE WHEN o.id IS NULL THEN v.state ELSE 'SUBMITTED' END
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_closing_report,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
LEFT JOIN october_review o ON o.id=c.id
WHERE a.table_name='cash_closing_report';

INSERT INTO gcmb.cash_reconciliation
SELECT v.*
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_reconciliation,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
WHERE a.table_name='cash_reconciliation'
  AND NOT EXISTS (SELECT 1 FROM october_review o WHERE o.id=c.id);

INSERT INTO gcmb.cash_closing_revision_evidence
SELECT v.*
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_closing_revision_evidence,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
WHERE a.table_name='cash_closing_revision_evidence';

DO $check$
BEGIN
  IF (SELECT count(*) FROM restore_candidates c JOIN gcmb.cash_closing_report r ON r.closing_id=c.id AND r.state=c.status)<>4101
     OR (SELECT count(*) FROM restore_candidates c JOIN gcmb.cash_reconciliation r ON r.closing_id=c.id AND r.decision='RECONCILED')<>4099 THEN
    RAISE EXCEPTION 'Restored reports or review history are incomplete';
  END IF;
END
$check$;

INSERT INTO gcmb.audit_event (action,entity_type,entity_id,after_data,reason)
SELECT 'RESTORE_CASH_CLOSING_ARCHIVE','FINANCIAL_PERIOD',p.id,
       jsonb_build_object('restoredReconciled',count(*) FILTER (WHERE c.status='RECONCILED'),
                          'submittedForReview',count(*) FILTER (WHERE c.status='SUBMITTED')),
       'Khôi phục phiếu theo bản lưu ngày 27/11/2026 và đối chiếu với sổ tiền mặt.'
FROM restore_candidates c JOIN gcmb.financial_period p ON p.month=date_trunc('month',c.business_date)::date
GROUP BY p.id;

-- November 20 reports are the original deterministic fixtures. Keep the original
-- revisions, including those illustrating a variance, in the report history.
CREATE TEMP TABLE november_reviews ON COMMIT DROP AS
SELECT c.id,c.account_id,c.branch_id,c.variance,c.submitted_by,r.state AS prior_state,
       (SELECT cr.reviewed_by
        FROM gcmb.daily_cash_closing previous
        JOIN gcmb.cash_reconciliation cr ON cr.closing_id=previous.id AND cr.decision='RECONCILED'
        WHERE previous.account_id=c.account_id AND previous.business_date<c.business_date
        ORDER BY previous.business_date DESC,cr.id LIMIT 1) AS reviewer
FROM gcmb.daily_cash_closing c
JOIN gcmb.branch b ON b.id=c.branch_id
JOIN gcmb.cash_closing_report r ON r.closing_id=c.id AND r.revision=1
JOIN expected_cash_by_day v USING(account_id,business_date)
WHERE c.business_date=DATE '2026-11-20' AND c.status='SUBMITTED' AND c.id=
      md5('gcmb-operating-20261121:closing:'||b.code||':'||c.business_date::text)::uuid
  AND (c.opening_amount,c.cash_in,c.cash_out)=(v.opening,v.cash_in,v.cash_out)
  AND ((c.variance=0 AND r.state='SUBMITTED') OR (c.variance=10000 AND r.state='NEEDS_EXPLANATION'))
  AND NOT EXISTS (SELECT 1 FROM gcmb.cash_reconciliation m WHERE m.closing_id=c.id
                  AND m.created_at>='2026-11-22T00:00:00+07');

-- Verify every movement on the additional seeded day using the original booking ID
-- recipe and ledger idempotency key. Manual receipts, remittances and funding fail the check.
DO $check$
BEGIN
  IF (SELECT count(*) FROM november_reviews WHERE reviewer IS NOT NULL)<>18 OR EXISTS (
    SELECT 1
    FROM cash_movements m JOIN cash_scope s ON s.account_id=m.account_id JOIN gcmb.branch br ON br.id=s.branch_id
    WHERE (m.time AT TIME ZONE s.timezone)::date=DATE '2026-11-21'
      AND NOT EXISTS (
        SELECT 1 FROM gcmb.financial_entry e
        JOIN gcmb.financial_transaction t ON t.id=e.transaction_id
        JOIN gcmb.payment p ON p.id=t.payment_id AND p.method='CASH'
        JOIN gcmb.booking b ON b.id=p.booking_id AND b.branch_id=br.id
        WHERE e.id::text=m.id AND t.idempotency_key='ledger:'||p.id::text AND p.idempotency_key='payment:'||p.id::text
          AND (EXISTS (
            SELECT 1 FROM gcmb.room_allocation al JOIN gcmb.room rm ON rm.id=al.room_id
            CROSS JOIN generate_series(1,6) slot
            WHERE al.booking_id=b.id AND b.id=md5('gcmb-operating-20261121:booking:'||br.code||':'||
                (b.planned_start AT TIME ZONE br.timezone)::date::text||':'||rm.code||':'||slot)::uuid
          ) OR EXISTS (
            SELECT 1 FROM generate_series(1,4) seq
            WHERE b.id=md5('gcmb-operating-20261121:booking:'||br.code||':2026-11-21:'||seq)::uuid
          ))
      )
  ) THEN RAISE EXCEPTION 'November fixture proof failed'; END IF;
END
$check$;

INSERT INTO gcmb.cash_closing_report_revision(closing_id,revision,payload,submitted_by)
SELECT n.id,2,v.payload || jsonb_build_object('actual_closing',c.expected_closing,'variance',0,
       'explanation','Đóng tình huống chênh lệch minh họa. Phiên bản 1 giữ nội dung mô phỏng gốc.'),n.submitted_by
FROM november_reviews n
JOIN gcmb.daily_cash_closing c ON c.id=n.id
JOIN gcmb.cash_closing_report_revision v ON v.closing_id=n.id AND v.revision=1
WHERE n.prior_state='NEEDS_EXPLANATION';
UPDATE gcmb.cash_closing_report r SET revision=2,state='SUBMITTED'
FROM november_reviews n WHERE r.closing_id=n.id AND n.prior_state='NEEDS_EXPLANATION';
UPDATE gcmb.cash_closing_report r SET state='RECONCILED' FROM november_reviews n WHERE r.closing_id=n.id;
UPDATE gcmb.daily_cash_closing c SET status='RECONCILED' FROM november_reviews n WHERE c.id=n.id;
INSERT INTO gcmb.cash_reconciliation(closing_id,reviewed_by,decision,note)
SELECT id,reviewer,'RECONCILED',CASE WHEN variance=0
  THEN 'Đóng tình huống đối soát mô phỏng ngày 20/11. Số liệu khớp sổ nguồn.'
  ELSE 'Đóng tình huống chênh lệch mô phỏng 10.000 đ. Giữ số tiền và ghi chú gốc.' END
FROM november_reviews;

CREATE TEMP TABLE november_seed_closings ON COMMIT DROP AS
SELECT md5('gcmb-operating-20261121:closing:'||b.code||':2026-11-21')::uuid AS id,
       n.account_id,n.branch_id,n.submitted_by,n.reviewer,v.business_date,v.opening,v.cash_in,v.cash_out,
       v.opening+v.cash_in-v.cash_out AS expected,
       jsonb_build_object('accountId',n.account_id,'branchId',n.branch_id,'date',v.business_date,
         'opening',v.opening,'cashIn',v.cash_in,'cashOut',v.cash_out,'expected',v.opening+v.cash_in-v.cash_out,
         'movements',v.movements,'scope','CASH_ONLY','sourceType','SYNTHETIC_DEMO') AS source
FROM november_reviews n
JOIN gcmb.branch b ON b.id=n.branch_id
JOIN expected_cash_by_day v ON v.account_id=n.account_id AND v.business_date=DATE '2026-11-21'
JOIN expected_dates d ON d.account_id=v.account_id AND d.business_date=v.business_date;

DO $check$
BEGIN
  IF (SELECT count(*) FROM november_seed_closings)<>18 THEN
    RAISE EXCEPTION 'Expected 18 missing simulated cash closings for November 21';
  END IF;
END
$check$;

INSERT INTO gcmb.daily_cash_closing(id,branch_id,account_id,business_date,opening_amount,cash_in,cash_out,
       expected_closing,actual_closing,variance,explanation,status,submitted_by,submitted_at,source_snapshot)
SELECT id,branch_id,account_id,business_date,opening,cash_in,cash_out,expected,expected,0,
       'Phiếu mô phỏng dựng từ sổ tiền ngày 21/11, sau khi xác minh mọi giao dịch nguồn thuộc bộ dữ liệu mô phỏng.',
       'RECONCILED',submitted_by,CURRENT_TIMESTAMP,source FROM november_seed_closings;
INSERT INTO gcmb.cash_closing_report_revision(closing_id,revision,payload,submitted_by,submitted_at)
SELECT id,1,jsonb_build_object('opening_amount',opening,'cash_in',cash_in,'cash_out',cash_out,
       'expected_closing',expected,'actual_closing',expected,'variance',0,'scope','CASH_ONLY',
       'explanation','Phiếu mô phỏng dựng từ sổ tiền ngày 21/11.','source',source),submitted_by,CURRENT_TIMESTAMP
FROM november_seed_closings;
INSERT INTO gcmb.cash_closing_report(closing_id,revision,state)
SELECT id,1,'RECONCILED' FROM november_seed_closings;
INSERT INTO gcmb.cash_reconciliation(closing_id,reviewed_by,decision,note)
SELECT id,reviewer,'RECONCILED','Hoàn tất dữ liệu đối soát mô phỏng ngày 21/11. Không tạo giao dịch tiền.'
FROM november_seed_closings;

INSERT INTO gcmb.audit_event(action,entity_type,entity_id,after_data,reason)
SELECT 'COMPLETE_SIMULATED_CASH_CLOSINGS','FINANCIAL_PERIOD',p.id,
       jsonb_build_object('reviewedNov20',18,'seededNov21',18),
       'Hoàn tất riêng phiếu mô phỏng ngày 20–21/11 đã khớp sổ nguồn.'
FROM gcmb.financial_period p WHERE p.month=DATE '2026-11-01';

-- Retire untouched pending fixtures by their generator IDs. No payments, refunds,
-- payroll approvals, or cash movements are created.
CREATE TEMP TABLE november_seed_expenses ON COMMIT DROP AS
SELECT r.id,r.branch_id,r.status,r.requested_by
FROM gcmb.finance_expense_request r
JOIN gcmb.branch b ON b.id=r.branch_id
JOIN gcmb.finance_expense_category c ON c.id=r.category_id
WHERE r.expense_on=DATE '2026-11-21' AND r.requested_at='2026-11-21T08:00:00+07'
  AND r.id=md5('gcmb-operating-20261121:pending-expense:'||b.code||':'||c.code)::uuid
  AND r.status=CASE c.code WHEN 'CP-VATTU' THEN 'WAITING_ACCOUNTANT'
                           WHEN 'CP-TRUYENTHONG' THEN 'WAITING_HEAD_OFFICE'
                           WHEN 'CP-THUE' THEN 'APPROVED_TO_PAY' END
  AND r.paid_at IS NULL
  AND NOT EXISTS (SELECT 1 FROM gcmb.finance_request_history h WHERE h.request_id=r.id AND h.created_at>='2026-11-22T00:00:00+07');
UPDATE gcmb.finance_expense_request r SET status='REJECTED' FROM november_seed_expenses n WHERE r.id=n.id;
INSERT INTO gcmb.finance_request_history(request_id,actor_id,action,note)
SELECT id,requested_by,'REJECTED','Đóng đề nghị mô phỏng cuối tháng 11 trong đợt chuẩn hóa dữ liệu.'
FROM november_seed_expenses;
INSERT INTO gcmb.audit_event(branch_id,action,entity_type,entity_id,before_data,after_data,reason)
SELECT branch_id,'RETIRE_SIMULATED_EXPENSE','FINANCE_EXPENSE_REQUEST',id,jsonb_build_object('status',status),
       jsonb_build_object('status','REJECTED'),'Bộ dữ liệu mô phỏng 21/11/2026.'
FROM november_seed_expenses;

WITH retired AS (
  UPDATE gcmb.refund_request r SET status='REJECTED'
  WHERE r.created_at>='2026-11-01T00:00:00+07' AND r.created_at<'2026-11-22T00:00:00+07'
    AND r.id=md5('gcmb-operating-20261121:refund:'||r.booking_id::text)::uuid
    AND r.status='REQUESTED' AND r.paid_at IS NULL AND r.processed_by IS NULL AND r.external_reference ~ '^VCB[0-9]+$'
    AND NOT EXISTS (SELECT 1 FROM gcmb.deposit_entry d WHERE d.refund_id=r.id)
    AND NOT EXISTS (SELECT 1 FROM gcmb.financial_transaction t WHERE t.refund_id=r.id)
  RETURNING r.id,r.branch_id
)
INSERT INTO gcmb.audit_event(branch_id,action,entity_type,entity_id,before_data,after_data,reason)
SELECT branch_id,'RETIRE_SIMULATED_REFUND','REFUND_REQUEST',id,'{"status":"REQUESTED"}','{"status":"REJECTED"}',
       'Đóng yêu cầu hoàn cọc mô phỏng, không ghi giao dịch hoàn tiền.' FROM retired;

WITH retired AS (
  UPDATE gcmb.bank_transaction t
  SET resolution_status='RESOLVED',resolved_at=CURRENT_TIMESTAMP,
      resolved_by=(SELECT reviewer FROM november_reviews ORDER BY id LIMIT 1),
      resolution_note='Ngoại lệ mô phỏng chưa khớp mã, đóng tình huống trong đợt chuẩn hóa dữ liệu.'
  WHERE t.provider='SEPAY' AND t.external_id ~ '^MB261121[0-9]{8}$'
    AND t.match_status='EXCEPTION' AND t.exception_reason='REFERENCE_NOT_FOUND'
    AND t.resolution_status='UNRESOLVED' AND t.occurred_at='2026-11-21T09:15:00+07'
    AND t.amount=150000 AND t.direction='IN'
    AND NOT EXISTS (SELECT 1 FROM gcmb.payment p WHERE p.bank_transaction_id=t.id)
  RETURNING t.id
)
INSERT INTO gcmb.audit_event(action,entity_type,entity_id,before_data,after_data,reason)
SELECT 'RETIRE_SIMULATED_BANK_EXCEPTION','BANK_TRANSACTION',id,'{"resolution_status":"UNRESOLVED"}',
       '{"resolution_status":"RESOLVED"}','Ngoại lệ chuyển khoản mô phỏng 21/11/2026.' FROM retired;

DO $check$
BEGIN
  IF EXISTS (SELECT 1 FROM november_reviews n JOIN gcmb.daily_till_movement m ON m.id=n.id::text||'-COUNT') THEN
    RAISE EXCEPTION 'A simulated count variance would change a drawer balance';
  END IF;
  IF (SELECT count(*) FROM expected_dates d WHERE NOT EXISTS (
        SELECT 1 FROM gcmb.daily_cash_closing c WHERE c.account_id=d.account_id AND c.business_date=d.business_date
      ))<>2 OR EXISTS (
        SELECT 1 FROM expected_dates d WHERE d.business_date NOT IN ('2026-11-25','2026-11-29') AND NOT EXISTS (
          SELECT 1 FROM gcmb.daily_cash_closing c WHERE c.account_id=d.account_id AND c.business_date=d.business_date)
      ) OR (SELECT count(*) FROM gcmb.daily_cash_closing WHERE business_date>=DATE '2026-10-01'
            AND business_date<DATE '2026-11-01' AND status<>'RECONCILED')<>2 THEN
    RAISE EXCEPTION 'Unexpected remaining cash closing work';
  END IF;
END
$check$;

SELECT 'Tháng 10 · chờ đối soát',c.business_date,b.name
FROM october_review o JOIN gcmb.daily_cash_closing c ON c.id=o.id JOIN gcmb.branch b ON b.id=c.branch_id
ORDER BY c.business_date,b.name;
SELECT 'Tháng 11 · chưa có phiếu',d.business_date,b.name
FROM expected_dates d JOIN cash_scope s ON s.account_id=d.account_id JOIN gcmb.branch b ON b.id=s.branch_id
WHERE NOT EXISTS (SELECT 1 FROM gcmb.daily_cash_closing c WHERE c.account_id=d.account_id AND c.business_date=d.business_date)
ORDER BY d.business_date,b.name;


