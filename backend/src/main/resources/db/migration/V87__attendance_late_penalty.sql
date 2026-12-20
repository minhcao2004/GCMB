-- NULL means on time. Zero records a late arrival without a deduction.
DO $$
DECLARE projection text;
BEGIN
    IF (SELECT relkind FROM pg_class WHERE oid = 'gcmb.attendance'::regclass) = 'r' THEN
        ALTER TABLE gcmb.attendance ADD COLUMN late_penalty numeric(15,0)
            CHECK (late_penalty IS NULL OR (status = 'WORKED' AND late_penalty >= 0));
    ELSE
        SELECT string_agg(format('%I AS %I', 'attendance__' || attname, attname), ', ' ORDER BY attnum)
        INTO projection FROM pg_attribute
        WHERE attrelid = 'gcmb.attendance'::regclass AND attnum > 0 AND NOT attisdropped;

        ALTER TABLE gcmb_store.shift_record ADD COLUMN attendance__late_penalty numeric(15,0)
            CHECK (attendance__late_penalty IS NULL OR
                (kind = 'attendance' AND attendance__status = 'WORKED' AND attendance__late_penalty >= 0));
        EXECUTE 'CREATE OR REPLACE VIEW gcmb.attendance AS SELECT ' || projection
            || ', attendance__late_penalty AS late_penalty FROM gcmb_store.shift_record WHERE kind = ''attendance''';
    END IF;
END $$;
