-- VAT-exclusive checkout for the gcmb_store39 ERD, without adding tables.
DO $$ DECLARE projection text;
BEGIN
    IF to_regclass('gcmb_store.booking') IS NULL OR
       (SELECT relkind FROM pg_class WHERE oid='gcmb.bill'::regclass)<>'v' THEN
        RAISE EXCEPTION 'Expected gcmb_store39 layout';
    END IF;
    SELECT string_agg(format('%I AS %I','bill__'||attname,attname),', ' ORDER BY attnum)
      INTO projection FROM pg_attribute WHERE attrelid='gcmb.bill'::regclass AND attnum>0 AND NOT attisdropped;
    ALTER TABLE gcmb_store.booking ADD COLUMN bill__vat_amount numeric(18,0), ADD COLUMN bill__vat_snapshot jsonb;
    ALTER TABLE gcmb_store.booking ADD CONSTRAINT bill_vat_snapshot_check CHECK (
        (bill__vat_amount IS NULL AND bill__vat_snapshot IS NULL) OR
        (kind='bill' AND bill__vat_amount IS NOT NULL AND bill__vat_snapshot IS NOT NULL AND bill__vat_amount>=0
         AND jsonb_typeof(bill__vat_snapshot)='object'
         AND bill__vat_snapshot ?& ARRAY['vatAmount','preTaxAmount','totalAmount','priceBasis','method','gross','discount','lines']
         AND bill__vat_snapshot->>'priceBasis'='EXCLUSIVE' AND bill__vat_snapshot->>'method'='DEDUCTION'
         AND jsonb_typeof(bill__vat_snapshot->'vatAmount')='number'
         AND jsonb_typeof(bill__vat_snapshot->'preTaxAmount')='number'
         AND jsonb_typeof(bill__vat_snapshot->'totalAmount')='number'
         AND jsonb_typeof(bill__vat_snapshot->'gross')='number'
         AND jsonb_typeof(bill__vat_snapshot->'discount')='number'
         AND jsonb_typeof(bill__vat_snapshot->'lines')='array'
         AND (bill__vat_snapshot->>'gross')::numeric=bill__gross_amount
         AND (bill__vat_snapshot->>'discount')::numeric=bill__discount_amount
         AND (bill__vat_snapshot->>'vatAmount')::numeric=bill__vat_amount
         AND (bill__vat_snapshot->>'totalAmount')::numeric=bill__net_amount+bill__vat_amount
         AND (bill__vat_snapshot->>'preTaxAmount')::numeric=bill__net_amount));
    EXECUTE 'CREATE OR REPLACE VIEW gcmb.bill AS SELECT '||projection
        ||',bill__vat_amount AS vat_amount,bill__vat_snapshot AS vat_snapshot FROM gcmb_store.booking WHERE kind=''bill'' WITH LOCAL CHECK OPTION';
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
CREATE TRIGGER bill_vat_snapshot_immutable BEFORE UPDATE ON gcmb_store.booking
    FOR EACH ROW WHEN (OLD.kind='bill')
    EXECUTE FUNCTION gcmb.lock_bill_vat_snapshot('bill__vat_amount','bill__vat_snapshot');
