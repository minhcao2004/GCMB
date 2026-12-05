-- Optional meInvoice state stays with the invoice request; schema39 keeps39 tables.
DO $$
DECLARE kind "char"; projection text;
BEGIN
    SELECT relkind INTO kind FROM pg_class WHERE oid='gcmb.tax_invoice_request'::regclass;
    IF kind='r' THEN
        ALTER TABLE gcmb.tax_invoice_request ADD COLUMN einvoice jsonb;
        ALTER TABLE gcmb.tax_invoice_request ADD CONSTRAINT tax_invoice_einvoice_object
            CHECK (einvoice IS NULL OR jsonb_typeof(einvoice)='object');
    ELSIF kind='v' THEN
        SELECT string_agg(format('%I AS %I', 't9_'||a.attname, a.attname), ', ' ORDER BY a.attnum)
        INTO projection FROM pg_attribute a WHERE a.attrelid='gcmb.tax_invoice_request'::regclass
            AND a.attnum>0 AND NOT a.attisdropped;
        ALTER TABLE gcmb.booking_records ADD COLUMN t9_einvoice jsonb;
        ALTER TABLE gcmb.booking_records ADD CONSTRAINT tax_invoice_einvoice_object
            CHECK (t9_einvoice IS NULL OR
                (t9_booking_id IS NOT NULL AND jsonb_typeof(t9_einvoice)='object'));
        -- Preserve column order/defaults and automatic writes through a simple view.
        EXECUTE 'CREATE OR REPLACE VIEW gcmb.tax_invoice_request AS SELECT '
            || projection || ', t9_einvoice AS einvoice'
            || ' FROM gcmb.booking_records WHERE t9_booking_id IS NOT NULL WITH LOCAL CHECK OPTION';
    ELSE
        RAISE EXCEPTION 'Unsupported tax_invoice_request relation kind: %', kind;
    END IF;
END $$;
