-- Preserve the39-table ERD: invoice metadata stays in the existing booking store.
DO $$ DECLARE projection text;
BEGIN
    IF to_regclass('gcmb_store.booking') IS NULL OR
       (SELECT relkind FROM pg_class WHERE oid='gcmb.tax_invoice_request'::regclass)<>'v' THEN
        RAISE EXCEPTION 'Expected gcmb_store39 layout';
    END IF;
    SELECT string_agg(format('%I AS %I','tax_invoice_request__'||attname,attname),', ' ORDER BY attnum)
      INTO projection FROM pg_attribute WHERE attrelid='gcmb.tax_invoice_request'::regclass AND attnum>0 AND NOT attisdropped;
    ALTER TABLE gcmb_store.booking ADD COLUMN tax_invoice_request__einvoice jsonb;
    ALTER TABLE gcmb_store.booking ADD CONSTRAINT tax_invoice_einvoice_object CHECK (
        tax_invoice_request__einvoice IS NULL OR
        (kind='tax_invoice_request' AND jsonb_typeof(tax_invoice_request__einvoice)='object'));
    EXECUTE 'CREATE OR REPLACE VIEW gcmb.tax_invoice_request AS SELECT '||projection
        ||',tax_invoice_request__einvoice AS einvoice FROM gcmb_store.booking WHERE kind=''tax_invoice_request'' WITH LOCAL CHECK OPTION';
END $$;
