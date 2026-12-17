-- Keep net_amount as revenue before VAT; add VAT only to the amount collected.
DO $$ DECLARE kind "char"; projection text;
BEGIN
    SELECT relkind INTO kind FROM pg_class WHERE oid='gcmb.bill'::regclass;
    IF kind='r' THEN
        ALTER TABLE gcmb.bill ADD COLUMN vat_amount numeric(18,0), ADD COLUMN vat_snapshot jsonb;
        ALTER TABLE gcmb.bill ADD CONSTRAINT bill_vat_snapshot_check CHECK (
            (vat_amount IS NULL AND vat_snapshot IS NULL) OR
            (vat_amount IS NOT NULL AND vat_snapshot IS NOT NULL AND vat_amount>=0 AND jsonb_typeof(vat_snapshot)='object'
             AND vat_snapshot ?& ARRAY['vatAmount','preTaxAmount','totalAmount','priceBasis','method','gross','discount','lines']
             AND vat_snapshot->>'priceBasis'='EXCLUSIVE' AND vat_snapshot->>'method'='DEDUCTION'
             AND jsonb_typeof(vat_snapshot->'vatAmount')='number'
             AND jsonb_typeof(vat_snapshot->'preTaxAmount')='number'
             AND jsonb_typeof(vat_snapshot->'totalAmount')='number'
             AND jsonb_typeof(vat_snapshot->'gross')='number'
             AND jsonb_typeof(vat_snapshot->'discount')='number'
             AND jsonb_typeof(vat_snapshot->'lines')='array'
             AND (vat_snapshot->>'gross')::numeric=gross_amount
             AND (vat_snapshot->>'discount')::numeric=discount_amount
             AND (vat_snapshot->>'vatAmount')::numeric=vat_amount
             AND (vat_snapshot->>'totalAmount')::numeric=net_amount+vat_amount
             AND (vat_snapshot->>'preTaxAmount')::numeric=net_amount));
    ELSIF kind='v' THEN
        SELECT string_agg(format('%I AS %I','t4_'||attname,attname),', ' ORDER BY attnum)
        INTO projection FROM pg_attribute WHERE attrelid='gcmb.bill'::regclass AND attnum>0 AND NOT attisdropped;
        ALTER TABLE gcmb.booking_records ADD COLUMN t4_vat_amount numeric(18,0), ADD COLUMN t4_vat_snapshot jsonb;
        ALTER TABLE gcmb.booking_records ADD CONSTRAINT bill_vat_snapshot_check CHECK (
            (t4_vat_amount IS NULL AND t4_vat_snapshot IS NULL) OR
            (t4_id IS NOT NULL AND t4_vat_amount IS NOT NULL AND t4_vat_snapshot IS NOT NULL AND t4_vat_amount>=0 AND jsonb_typeof(t4_vat_snapshot)='object'
             AND t4_vat_snapshot ?& ARRAY['vatAmount','preTaxAmount','totalAmount','priceBasis','method','gross','discount','lines']
             AND t4_vat_snapshot->>'priceBasis'='EXCLUSIVE' AND t4_vat_snapshot->>'method'='DEDUCTION'
             AND jsonb_typeof(t4_vat_snapshot->'vatAmount')='number'
             AND jsonb_typeof(t4_vat_snapshot->'preTaxAmount')='number'
             AND jsonb_typeof(t4_vat_snapshot->'totalAmount')='number'
             AND jsonb_typeof(t4_vat_snapshot->'gross')='number'
             AND jsonb_typeof(t4_vat_snapshot->'discount')='number'
             AND jsonb_typeof(t4_vat_snapshot->'lines')='array'
             AND (t4_vat_snapshot->>'gross')::numeric=t4_gross_amount
             AND (t4_vat_snapshot->>'discount')::numeric=t4_discount_amount
             AND (t4_vat_snapshot->>'vatAmount')::numeric=t4_vat_amount
             AND (t4_vat_snapshot->>'totalAmount')::numeric=t4_net_amount+t4_vat_amount
             AND (t4_vat_snapshot->>'preTaxAmount')::numeric=t4_net_amount));
        EXECUTE 'CREATE OR REPLACE VIEW gcmb.bill AS SELECT '||projection
            ||',t4_vat_amount AS vat_amount,t4_vat_snapshot AS vat_snapshot FROM gcmb.booking_records WHERE t4_id IS NOT NULL WITH LOCAL CHECK OPTION';
    ELSE RAISE EXCEPTION 'Unsupported bill relation kind'; END IF;
END $$;

CREATE OR REPLACE VIEW gcmb.v_bill_balance AS
SELECT b.id,b.booking_id,b.net_amount,
    COALESCE((SELECT sum(e.amount) FROM gcmb.deposit_entry e WHERE e.bill_id=b.id AND e.kind='APPLY'),0) AS deposit_applied,
    COALESCE((SELECT sum(p.amount) FROM gcmb.payment p WHERE p.bill_id=b.id AND p.purpose='BILL' AND NOT EXISTS (SELECT 1 FROM gcmb.checkout_cash_reclassification c WHERE c.payment_id=p.id)),0) AS payments,
    b.net_amount+COALESCE(b.vat_amount,0)+b.checkout_rounding_adjustment+COALESCE((SELECT sum(x.amount_signed) FROM gcmb.business_adjustment x WHERE x.bill_id=b.id),0)
    -COALESCE((SELECT sum(e.amount) FROM gcmb.deposit_entry e WHERE e.bill_id=b.id AND e.kind='APPLY'),0)
    -COALESCE((SELECT sum(p.amount) FROM gcmb.payment p WHERE p.bill_id=b.id AND p.purpose='BILL' AND NOT EXISTS (SELECT 1 FROM gcmb.checkout_cash_reclassification c WHERE c.payment_id=p.id)),0) AS remaining_due
FROM gcmb.bill b;

CREATE FUNCTION gcmb.lock_bill_vat_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (to_jsonb(OLD)->TG_ARGV[0]) IS DISTINCT FROM (to_jsonb(NEW)->TG_ARGV[0])
       OR (to_jsonb(OLD)->TG_ARGV[1]) IS DISTINCT FROM (to_jsonb(NEW)->TG_ARGV[1]) THEN
        RAISE EXCEPTION 'VAT snapshot is fixed when the bill is issued';
    END IF;
    RETURN NEW;
END $$;
DO $$ BEGIN
    IF (SELECT relkind FROM pg_class WHERE oid='gcmb.bill'::regclass)='r' THEN
        CREATE TRIGGER bill_vat_snapshot_immutable BEFORE UPDATE ON gcmb.bill
            FOR EACH ROW EXECUTE FUNCTION gcmb.lock_bill_vat_snapshot('vat_amount','vat_snapshot');
    ELSE
        CREATE TRIGGER bill_vat_snapshot_immutable BEFORE UPDATE ON gcmb.booking_records
            FOR EACH ROW WHEN(OLD.t4_id IS NOT NULL)
            EXECUTE FUNCTION gcmb.lock_bill_vat_snapshot('t4_vat_amount','t4_vat_snapshot');
    END IF;
END $$;
