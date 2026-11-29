ALTER TABLE gcmb.operating_policy
    DROP CONSTRAINT operating_policy_policy_key_check,
    ADD COLUMN threshold_hours INTEGER,
    ADD CONSTRAINT operating_policy_policy_key_check
        CHECK (policy_key IN ('NIGHT_SHIFT_PREMIUM', 'PAYMENT_APPROVAL_LIMIT', 'ATTENDANCE_REWARD')),
    ADD CONSTRAINT operating_policy_threshold_hours_check CHECK (
        CASE WHEN policy_key = 'ATTENDANCE_REWARD'
            THEN threshold_hours IS NOT NULL AND threshold_hours BETWEEN 1 AND 744
            ELSE threshold_hours IS NULL
        END
    );

INSERT INTO gcmb.operating_policy (policy_key, amount, threshold_hours, effective_from, reason)
VALUES ('ATTENDANCE_REWARD', 100000, 100, DATE '1900-01-01', 'Mức mặc định trước khi cấu hình.');
