CREATE FUNCTION gcmb.search_fold(value text) RETURNS text
LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
RETURN btrim(regexp_replace(
    translate(regexp_replace(normalize(lower(value), NFD), U&'[\0300-\036f]', '', 'g'), 'Đđ', 'dd'),
    '[[:space:]]+', ' ', 'g'
));

ALTER TABLE gcmb.asset_incident
    ADD COLUMN affected_room_id uuid REFERENCES gcmb.room(id) ON DELETE SET NULL;

UPDATE gcmb.asset_incident i SET affected_room_id=a.room_id
FROM gcmb.asset a JOIN gcmb.room r ON r.id=a.room_id AND r.branch_id=a.branch_id
WHERE i.asset_id=a.id AND i.branch_id=a.branch_id AND i.room_unusable;

CREATE INDEX ix_asset_incident_affected_room ON gcmb.asset_incident(affected_room_id)
WHERE affected_room_id IS NOT NULL;

CREATE FUNCTION gcmb.room_has_blocking_incident(room uuid, branch uuid) RETURNS boolean
LANGUAGE sql STABLE
RETURN EXISTS (
    SELECT 1 FROM gcmb.asset_incident i
    JOIN gcmb.asset a ON a.id=i.asset_id
    WHERE i.affected_room_id=room AND i.branch_id=branch AND i.room_unusable
      AND (i.status IN ('REPORTED','WAITING_APPROVAL','ASSESSED','IN_PROGRESS')
           OR (i.status IN ('VERIFIED','CLOSED') AND a.status IN ('BROKEN','REPAIRING')))
);

-- Reconcile existing open reports before the new booking rules take effect.
WITH affected AS (
    SELECT DISTINCT ON (r.id) r.id, r.branch_id, i.reported_by
    FROM gcmb.asset_incident i
    JOIN gcmb.room r ON r.id=i.affected_room_id AND r.branch_id=i.branch_id
    WHERE i.room_unusable AND i.status IN ('REPORTED','WAITING_APPROVAL','ASSESSED','IN_PROGRESS')
      AND r.operating_status='AVAILABLE'
    ORDER BY r.id,i.created_at DESC,i.id
), blocked AS (
    UPDATE gcmb.room r
    SET operating_status='UNDER_MAINTENANCE',status_reason='Sự cố thiết bị: Phòng không thể phục vụ',expected_ready_at=NULL
    FROM affected a WHERE r.id=a.id AND r.operating_status='AVAILABLE'
    RETURNING r.id,r.branch_id,r.status_reason,a.reported_by
)
INSERT INTO gcmb.room_operating_status_history(room_id,branch_id,previous_status,new_status,reason,changed_by)
SELECT id,branch_id,'AVAILABLE','UNDER_MAINTENANCE',status_reason,reported_by FROM blocked;
