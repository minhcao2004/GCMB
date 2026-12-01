-- The original guard is still used for attendance and payroll periods.
CREATE FUNCTION gcmb.guard_financial_period_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Periods are retained';
    END IF;
    IF OLD.status = 'CLOSED' AND (
        NEW.status <> 'OPEN' OR NEW.closed_by IS NOT NULL OR NEW.closed_at IS NOT NULL
        OR NEW.close_note <> '' OR NEW.id IS DISTINCT FROM OLD.id
        OR NEW.month IS DISTINCT FROM OLD.month OR NEW.created_at IS DISTINCT FROM OLD.created_at
    ) THEN
        RAISE EXCEPTION 'A closed financial period can only be reopened';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER lock_financial_period ON gcmb.financial_period;
CREATE TRIGGER lock_financial_period BEFORE UPDATE OR DELETE ON gcmb.financial_period
FOR EACH ROW EXECUTE FUNCTION gcmb.guard_financial_period_change();

COMMENT ON TABLE gcmb.financial_period IS 'Kỳ tài chính tháng toàn chuỗi. Kế toán có thể mở lại kỳ đã khóa.';

CREATE INDEX ix_audit_financial_period_changes ON gcmb.audit_event (entity_id, created_at DESC)
WHERE entity_type = 'FINANCIAL_PERIOD' AND action IN ('CLOSE_FINANCIAL_PERIOD', 'REOPEN_FINANCIAL_PERIOD');

-- Older closures without an audit event still need to appear after a reopen.
INSERT INTO gcmb.audit_event (actor_id, action, entity_type, entity_id, after_data, created_at)
SELECT p.closed_by, 'CLOSE_FINANCIAL_PERIOD', 'FINANCIAL_PERIOD', p.id, to_jsonb(p), p.closed_at
FROM gcmb.financial_period p
WHERE p.status = 'CLOSED' AND NOT EXISTS (
    SELECT 1 FROM gcmb.audit_event a
    WHERE a.entity_type = 'FINANCIAL_PERIOD' AND a.entity_id = p.id AND a.action = 'CLOSE_FINANCIAL_PERIOD'
);
