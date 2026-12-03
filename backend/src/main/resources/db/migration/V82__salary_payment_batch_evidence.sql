ALTER TABLE gcmb.salary_payment_batch
    ALTER COLUMN bank_name DROP NOT NULL,
    ALTER COLUMN external_reference DROP NOT NULL;

CREATE TABLE gcmb.salary_payment_batch_evidence (
    batch_id uuid PRIMARY KEY REFERENCES gcmb.salary_payment_batch(id) ON DELETE RESTRICT,
    object_key text NOT NULL,
    original_name varchar(200) NOT NULL,
    mime_type varchar(100) NOT NULL,
    byte_size bigint NOT NULL CHECK (byte_size > 0 AND byte_size <= 20000000),
    sha256 varchar(64) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP
);
