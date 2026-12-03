-- Run in a transaction after loading the February finance rows from the November 27 archive
-- into the session's temporary archived_cash(table_name text, row_data jsonb) table.
-- This repair is specific to the dataset with exactly 433 missing account/day closings.
SET LOCAL lock_timeout = '15s';

DO $verify$
BEGIN
    PERFORM 1 FROM gcmb.financial_period WHERE month=DATE '2026-02-01' AND status='OPEN' FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'The February 2026 financial period must be open'; END IF;
END
$verify$;

CREATE TEMP TABLE restore_candidates ON COMMIT DROP AS
SELECT c.*
FROM archived_cash a CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.daily_cash_closing,a.row_data) c
JOIN gcmb.financial_account k ON k.id=c.account_id AND k.branch_id=c.branch_id AND k.kind='CASH_DRAWER' AND k.active
WHERE a.table_name='daily_cash_closing' AND c.status='RECONCILED'
  AND c.business_date >= DATE '2026-02-01' AND c.business_date < DATE '2026-03-01'
  AND EXISTS (SELECT 1 FROM gcmb.financial_entry e JOIN gcmb.financial_transaction t ON t.id=e.transaction_id
    WHERE e.account_id=c.account_id AND t.booking_date=c.business_date)
  AND NOT EXISTS (SELECT 1 FROM gcmb.daily_cash_closing d WHERE d.account_id=c.account_id AND d.business_date=c.business_date);
CREATE TEMP TABLE cash_scope ON COMMIT DROP AS
SELECT DISTINCT c.account_id,c.branch_id,b.timezone,DATE '2026-03-01'::timestamp AT TIME ZONE b.timezone cutoff
FROM restore_candidates c JOIN gcmb.branch b ON b.id=c.branch_id;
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
CREATE INDEX ON cash_movements(account_id,time);
CREATE TEMP TABLE comparable_cash_closings ON COMMIT DROP AS
SELECT c.id,c.business_date,c.branch_id,s.timezone,c.actual_closing,c.opening_amount,c.cash_in,c.cash_out,c.expected_closing,
       latest.opening,latest.cash_in AS current_in,latest.cash_out AS current_out, latest.movements,
       c.source_snapshot->'movements' AS previous_movements,
       c.opening_amount=latest.opening AND c.cash_in=latest.cash_in AND c.cash_out=latest.cash_out AS totals_match
FROM restore_candidates c JOIN cash_scope s ON s.account_id=c.account_id
CROSS JOIN LATERAL (
 SELECT COALESCE(sum(m.amount) FILTER (WHERE (m.time AT TIME ZONE s.timezone)::date<c.business_date),0) AS opening,
   COALESCE(sum(m.amount) FILTER (WHERE m.amount>0 AND (m.time AT TIME ZONE s.timezone)::date=c.business_date),0) AS cash_in,
   COALESCE(-sum(m.amount) FILTER (WHERE m.amount<0 AND (m.time AT TIME ZONE s.timezone)::date=c.business_date),0) AS cash_out,
   COALESCE(jsonb_agg(jsonb_build_object('id',m.id,'time',to_char(m.time AT TIME ZONE 'UTC','YYYY-MM-DD"T"HH24:MI:SS.MS"Z"'),
                   'amount',m.amount,'kind',m.kind,'description',m.description) ORDER BY m.time,m.id)
      FILTER (WHERE (m.time AT TIME ZONE s.timezone)::date=c.business_date),'[]') AS movements
 FROM cash_movements m WHERE m.account_id=c.account_id AND m.time < (c.business_date+1)::timestamp AT TIME ZONE s.timezone
) latest;

DO $verify$
BEGIN
    IF (SELECT count(*) FROM restore_candidates)<>433 OR
       (SELECT count(*) FROM comparable_cash_closings WHERE totals_match)<>433 THEN
        RAISE EXCEPTION 'Expected 433 archived reports matching the current ledger. Nothing was restored.';
    END IF;
END
$verify$;

-- Two archived sample rows are restored for a second manual review, on different drawers.
CREATE TEMP TABLE review_again ON COMMIT DROP AS
SELECT c.id,
       c.source_snapshot || jsonb_build_object('movements',v.movements) AS source
FROM restore_candidates c
JOIN comparable_cash_closings v ON v.id=c.id
JOIN (
    SELECT id FROM (
        SELECT DISTINCT ON (account_id) id,account_id,business_date
        FROM restore_candidates ORDER BY account_id,business_date DESC,id
    ) per_drawer ORDER BY business_date DESC,id LIMIT 2
) selected ON selected.id=c.id;

UPDATE restore_candidates c
SET status='SUBMITTED',source_snapshot=r.source
FROM review_again r
WHERE r.id=c.id;

INSERT INTO gcmb.daily_cash_closing SELECT * FROM restore_candidates;

INSERT INTO gcmb.cash_closing_report_revision(closing_id,revision,payload,submitted_by,submitted_at)
SELECT v.closing_id,v.revision,
       CASE WHEN r.id IS NULL THEN v.payload ELSE v.payload || jsonb_build_object('source',r.source) END,
       v.submitted_by,v.submitted_at
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_closing_report_revision,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
LEFT JOIN review_again r ON r.id=c.id
WHERE a.table_name='cash_closing_report_revision';

INSERT INTO gcmb.cash_closing_report(closing_id,revision,state)
SELECT v.closing_id,v.revision,CASE WHEN r.id IS NULL THEN v.state ELSE 'SUBMITTED' END
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_closing_report,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
LEFT JOIN review_again r ON r.id=c.id
WHERE a.table_name='cash_closing_report';

INSERT INTO gcmb.cash_reconciliation
SELECT v.*
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_reconciliation,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
WHERE a.table_name='cash_reconciliation'
  AND NOT EXISTS (SELECT 1 FROM review_again r WHERE r.id=c.id);

INSERT INTO gcmb.cash_closing_revision_evidence
SELECT v.*
FROM archived_cash a
CROSS JOIN LATERAL jsonb_populate_record(NULL::gcmb.cash_closing_revision_evidence,a.row_data) v
JOIN restore_candidates c ON c.id=v.closing_id
WHERE a.table_name='cash_closing_revision_evidence';

DO $verify$
BEGIN
    IF (SELECT count(*) FROM restore_candidates c JOIN gcmb.cash_closing_report r ON r.closing_id=c.id AND r.state=c.status)<>433
       OR (SELECT count(*) FROM restore_candidates c JOIN gcmb.cash_reconciliation r ON r.closing_id=c.id AND r.decision='RECONCILED')<>431 THEN
        RAISE EXCEPTION 'Restored reports or review history are incomplete';
    END IF;
    IF (SELECT count(*) FROM gcmb.daily_cash_closing WHERE business_date>=DATE '2026-02-01' AND business_date<DATE '2026-03-01' AND status<>'RECONCILED')<>2
       OR EXISTS (
          SELECT 1 FROM gcmb.financial_entry e JOIN gcmb.financial_transaction t ON t.id=e.transaction_id
          JOIN gcmb.financial_account a ON a.id=e.account_id AND a.kind='CASH_DRAWER'
          WHERE t.booking_date>=DATE '2026-02-01' AND t.booking_date<DATE '2026-03-01'
          AND NOT EXISTS (SELECT 1 FROM gcmb.daily_cash_closing c WHERE c.account_id=e.account_id AND c.business_date=t.booking_date)
       ) THEN RAISE EXCEPTION 'February must have two submitted reports and no missing account/day closings'; END IF;
END
$verify$;

INSERT INTO gcmb.audit_event(action,entity_type,entity_id,after_data,reason)
SELECT 'RESTORE_CASH_CLOSING_ARCHIVE','FINANCIAL_PERIOD',p.id,
       jsonb_build_object('restoredReconciled',431,'submittedForReview',2,
           'reviewIds',(SELECT jsonb_agg(id ORDER BY id) FROM review_again)),
       'Khôi phục phiếu tháng 02/2026 từ bản lưu thu gọn 27/11/2026 sau khi đối chiếu số tiền với sổ nguồn.'
FROM gcmb.financial_period p WHERE p.month=DATE '2026-02-01';

SELECT 'Phiếu chờ đối soát',c.business_date,b.name
FROM restore_candidates c JOIN gcmb.branch b ON b.id=c.branch_id
WHERE c.status='SUBMITTED'
ORDER BY c.business_date,b.name;


