-- GCMB V83 with 39 application tables and 86 views.
-- Includes public.flyway_schema_history and its 81 applied migration records.
-- Import into a new PostgreSQL 18 database using psql.
\set ON_ERROR_STOP on
BEGIN;
--
-- PostgreSQL database dump
--

\restrict riRYlR25Z8VlO249HiNJ3PhUCs5lhkpkk8lQzetqgzVnMI49RxKqOiw1O3ZGOUT

-- Dumped from database version 18.6
-- Dumped by pg_dump version 18.6

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: gcmb; Type: SCHEMA; Schema: -; Owner: -
--

CREATE SCHEMA gcmb;


--
-- Name: btree_gist; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA public;


--
-- Name: EXTENSION btree_gist; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON EXTENSION btree_gist IS 'support for indexing common datatypes in GiST';


--
-- Name: employee_month_closed(uuid, uuid, date); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.employee_month_closed(branch uuid, employee uuid, day date) RETURNS boolean
    LANGUAGE sql STABLE
    AS $$
  SELECT EXISTS(SELECT 1 FROM gcmb.attendance_period p
    LEFT JOIN gcmb.employee_attendance_closing c ON c.period_id=p.id AND c.employee_id=employee
    WHERE p.branch_id=branch AND p.month=date_trunc('month',day)::date
      AND (p.status='CLOSED' OR c.employee_id IS NOT NULL));
$$;


--
-- Name: enforce_branch_manager_limit(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.enforce_branch_manager_limit() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE previous_user uuid; manager_count integer;
BEGIN
    PERFORM pg_advisory_xact_lock(1300261013);
    PERFORM id FROM gcmb.branch WHERE id=NEW.branch_id FOR UPDATE;
    IF TG_OP='UPDATE' THEN previous_user := OLD.user_id; END IF;
    SELECT count(*) INTO manager_count FROM gcmb.branch_manager_assignment
        WHERE branch_id=NEW.branch_id AND user_id IS DISTINCT FROM previous_user;
    IF manager_count >= 2 THEN
        RAISE EXCEPTION 'A branch may have at most two managers' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: guard_attendance_change(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_attendance_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE r record; s text;
BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF TG_OP<>'INSERT' THEN
    SELECT x.employee_id,t.branch_id,t.work_date INTO r FROM gcmb.shift_assignment x
      JOIN gcmb.scheduled_shift t ON t.id=x.shift_id WHERE x.id=OLD.assignment_id;
    SELECT status INTO s FROM gcmb.attendance_period WHERE id=OLD.period_id FOR SHARE;
    IF s IS DISTINCT FROM 'OPEN' OR gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Closed employee attendance cannot be edited'; END IF;
  END IF;
  IF TG_OP<>'DELETE' THEN
    SELECT x.employee_id,t.branch_id,t.work_date INTO r FROM gcmb.shift_assignment x
      JOIN gcmb.scheduled_shift t ON t.id=x.shift_id WHERE x.id=NEW.assignment_id;
    SELECT status INTO s FROM gcmb.attendance_period WHERE id=NEW.period_id FOR SHARE;
    IF s IS DISTINCT FROM 'OPEN' OR gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Employee attendance month is closed'; END IF;
    IF NOT EXISTS(SELECT 1 FROM gcmb.attendance_period p WHERE p.id=NEW.period_id AND p.branch_id=r.branch_id
      AND p.month=date_trunc('month',r.work_date)::date) THEN RAISE EXCEPTION 'Attendance period does not match shift'; END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END; $$;


--
-- Name: guard_attendance_issue_change(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_attendance_issue_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE r record;
BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF TG_OP<>'INSERT' THEN
    SELECT x.employee_id,s.branch_id,s.work_date INTO r FROM gcmb.attendance a
      JOIN gcmb.shift_assignment x ON x.id=a.assignment_id JOIN gcmb.scheduled_shift s ON s.id=x.shift_id
      WHERE a.id=OLD.attendance_id;
    IF gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Closed employee attendance issues cannot be edited'; END IF;
  END IF;
  IF TG_OP<>'DELETE' THEN
    SELECT x.employee_id,s.branch_id,s.work_date INTO r FROM gcmb.attendance a
      JOIN gcmb.shift_assignment x ON x.id=a.assignment_id JOIN gcmb.scheduled_shift s ON s.id=x.shift_id
      WHERE a.id=NEW.attendance_id;
    IF gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Employee attendance month is closed'; END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END; $$;


--
-- Name: guard_checkout_allocation(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_checkout_allocation() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    PERFORM id FROM gcmb.booking WHERE id=NEW.booking_id FOR UPDATE;
    IF EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=NEW.booking_id AND status IN ('ISSUED','SETTLED'))
       AND NOT (TG_OP='UPDATE' AND NEW.state='FINISHED' AND
           EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=NEW.booking_id AND status='SETTLED')) THEN
        RAISE EXCEPTION 'Booking đang checkout; không được đổi phòng hoặc gia hạn.' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: guard_checkout_charge(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_checkout_charge() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE target uuid;
BEGIN
    IF TG_OP='DELETE' THEN target=OLD.booking_id; ELSE target=NEW.booking_id; END IF;
    PERFORM id FROM gcmb.booking WHERE id=target FOR UPDATE;
    IF EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=target AND status IN ('ISSUED','SETTLED')) THEN
        RAISE EXCEPTION 'Bill đã chốt; không được thay đổi phí hoặc order.' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
$$;


--
-- Name: guard_closed_employee_assignment(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_closed_employee_assignment() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE s record;
BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF TG_OP<>'INSERT' THEN
    SELECT branch_id,work_date INTO s FROM gcmb.scheduled_shift WHERE id=OLD.shift_id;
    IF gcmb.employee_month_closed(s.branch_id,OLD.employee_id,s.work_date)
      THEN RAISE EXCEPTION 'Closed employee assignments cannot change'; END IF;
  END IF;
  IF TG_OP<>'DELETE' THEN
    SELECT branch_id,work_date INTO s FROM gcmb.scheduled_shift WHERE id=NEW.shift_id;
    IF gcmb.employee_month_closed(s.branch_id,NEW.employee_id,s.work_date)
      THEN RAISE EXCEPTION 'Employee cannot receive new shifts in a closed month'; END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END; $$;


--
-- Name: guard_employee_closed_shift(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_employee_closed_shift() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF EXISTS(SELECT 1 FROM gcmb.shift_assignment x WHERE x.shift_id=OLD.id
    AND gcmb.employee_month_closed(OLD.branch_id,x.employee_id,OLD.work_date)) THEN
    IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Shift has finalized attendance'; END IF;
    IF NEW.branch_id<>OLD.branch_id OR NEW.work_date<>OLD.work_date OR NEW.template_id<>OLD.template_id
      OR NEW.starts_at<>OLD.starts_at OR NEW.ends_at<>OLD.ends_at OR NEW.status='CANCELLED'
      THEN RAISE EXCEPTION 'Shift with finalized attendance is immutable'; END IF;
  END IF;
  IF TG_OP='DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END; $$;


--
-- Name: guard_financial_period_change(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_financial_period_change() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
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


--
-- Name: guard_till_report_state(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.guard_till_report_state() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP='DELETE' OR OLD.state='RECONCILED' THEN RAISE EXCEPTION 'Final till report is immutable'; END IF;
  IF NOT ((OLD.state='SUBMITTED' AND NEW.state IN ('NEEDS_EXPLANATION','RECONCILED') AND NEW.revision=OLD.revision)
    OR (OLD.state='NEEDS_EXPLANATION' AND NEW.state='SUBMITTED' AND NEW.revision=OLD.revision+1))
    OR NEW.closing_id<>OLD.closing_id THEN RAISE EXCEPTION 'Invalid till report transition'; END IF;
  RETURN NEW;
END; $$;


--
-- Name: lock_inactive_employee_account(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.lock_inactive_employee_account() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF NEW.status <> 'ACTIVE' AND NEW.user_id IS NOT NULL THEN
        UPDATE gcmb.user_account SET status='REVOKED' WHERE id=NEW.user_id;
        UPDATE gcmb.auth_token SET revoked_at=CURRENT_TIMESTAMP
            WHERE user_id=NEW.user_id AND revoked_at IS NULL;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: no_reopen_period(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.no_reopen_period() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Periods are retained'; END IF;
  IF OLD.status IN ('CLOSED','CONFIRMED') THEN RAISE EXCEPTION 'Final period is immutable'; END IF;
  RETURN NEW;
END; $$;


--
-- Name: post_stock_movement(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.post_stock_movement() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog'
    AS $$
DECLARE
  q numeric;
  src record;
BEGIN
  SELECT quantity INTO q
    FROM gcmb.stock_balance
    WHERE inventory_item_id = NEW.inventory_item_id
    FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Create stock_balance=0 before first movement';
  END IF;

  IF q <> NEW.quantity_before
      OR NEW.quantity_after <> q + NEW.quantity_delta
      OR NEW.quantity_after < 0 THEN
    RAISE EXCEPTION 'Stale or negative stock movement';
  END IF;

  IF NEW.kind = 'RECEIPT' THEN
    SELECT l.inventory_item_id, l.quantity, r.status INTO src
      FROM gcmb.stock_receipt_line l
      JOIN gcmb.stock_receipt r ON r.id = l.receipt_id
      WHERE l.id = NEW.receipt_line_id;

    IF NOT FOUND
        OR src.inventory_item_id <> NEW.inventory_item_id
        OR src.quantity <> NEW.quantity_delta
        OR src.status <> 'POSTED' THEN
      RAISE EXCEPTION 'Invalid stock receipt source';
    END IF;
  ELSIF NEW.kind = 'SALE' THEN
    SELECT m.inventory_item_id, l.quantity, o.status, i.tracking_mode INTO src
      FROM gcmb.order_line l
      JOIN gcmb.fb_order o ON o.id = l.order_id
      JOIN gcmb.menu_item m ON m.id = l.menu_item_id
      JOIN gcmb.inventory_item i ON i.id = m.inventory_item_id
      WHERE l.id = NEW.order_line_id;

    IF NOT FOUND
        OR src.inventory_item_id <> NEW.inventory_item_id
        OR -src.quantity <> NEW.quantity_delta
        OR src.status NOT IN ('ACCEPTED', 'SERVED')
        OR src.tracking_mode <> 'AUTO_ON_SALE' THEN
      RAISE EXCEPTION 'Invalid stock sale source';
    END IF;
  END IF;

  UPDATE gcmb.stock_balance
    SET quantity = NEW.quantity_after, version = version + 1
    WHERE inventory_item_id = NEW.inventory_item_id;

  RETURN NEW;
END;
$$;


--
-- Name: protect_cash_handover(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.protect_cash_handover() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Cash handovers are retained'; END IF;
  IF TG_OP='INSERT' THEN
    IF NEW.received_at IS NOT NULL OR NOT EXISTS (
      SELECT 1 FROM gcmb.daily_cash_closing c
      WHERE c.id=NEW.closing_id AND c.account_id=NEW.account_id AND c.status IN ('SUBMITTED','RECONCILED')
    ) THEN RAISE EXCEPTION 'Invalid cash handover'; END IF;
  ELSE
    IF OLD.received_at IS NOT NULL OR NEW.received_at IS NULL OR
      (to_jsonb(NEW)-'received_by'-'received_at') IS DISTINCT FROM
      (to_jsonb(OLD)-'received_by'-'received_at') THEN
      RAISE EXCEPTION 'Cash handover receipt is immutable';
    END IF;
  END IF;
  RETURN NEW;
END; $$;


--
-- Name: protect_drawer_funding(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.protect_drawer_funding() RETURNS trigger
    LANGUAGE plpgsql
    AS $_$
BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Drawer funding history is retained'; END IF;
  IF OLD.status<>'REQUESTED' THEN RAISE EXCEPTION 'Settled drawer funding is immutable'; END IF;
  IF NEW.status='REQUESTED' AND OLD.recipient_name IS NULL AND NEW.recipient_name IS NOT NULL
    AND length(trim(NEW.recipient_name))>0 AND length(trim(NEW.recipient_bank_name))>0
    AND NEW.recipient_bank_account ~ '^[A-Za-z0-9]{3,60}$' AND length(trim(NEW.recipient_bank_holder))>0
    AND (to_jsonb(NEW)-ARRAY['recipient_name','recipient_bank_name','recipient_bank_account','recipient_bank_holder'])
      IS NOT DISTINCT FROM
      (to_jsonb(OLD)-ARRAY['recipient_name','recipient_bank_name','recipient_bank_account','recipient_bank_holder']) THEN
    RETURN NEW;
  END IF;
  IF NEW.status NOT IN ('PAID','REJECTED') OR
    (to_jsonb(NEW)-ARRAY['status','processed_by','processed_at','payment_reference','resolution_note',
      'evidence_original_name','evidence_mime_type','evidence_object_key']) IS DISTINCT FROM
    (to_jsonb(OLD)-ARRAY['status','processed_by','processed_at','payment_reference','resolution_note',
      'evidence_original_name','evidence_mime_type','evidence_object_key']) THEN
    RAISE EXCEPTION 'Drawer funding may be settled only once';
  END IF;
  IF NEW.status='PAID' AND (NEW.recipient_name IS NULL OR NEW.recipient_bank_name IS NULL
    OR NEW.recipient_bank_account IS NULL OR NEW.recipient_bank_holder IS NULL
    OR (length(trim(NEW.payment_reference))=0 AND NEW.evidence_object_key IS NULL)) THEN
    RAISE EXCEPTION 'Drawer payment requires recipient and payment reference or evidence';
  END IF;
  RETURN NEW;
END; $_$;


--
-- Name: protect_payroll_period(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.protect_payroll_period() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Payroll periods are retained'; END IF;
  IF OLD.status='CONFIRMED' AND ((to_jsonb(NEW)-'version') IS DISTINCT FROM (to_jsonb(OLD)-'version') OR NEW.version<>OLD.version+1) THEN
    RAISE EXCEPTION 'Confirmed payroll approval is immutable';
  END IF;
  RETURN NEW;
END; $$;


--
-- Name: protect_shift_cash_handover(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.protect_shift_cash_handover() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Cash handover history is retained'; END IF;
  IF OLD.status<>'DISCREPANCY' OR NEW.status<>'RESOLVED' OR
    (to_jsonb(NEW)-ARRAY['status','resolved_by','resolved_at','resolution','variance']) IS DISTINCT FROM
    (to_jsonb(OLD)-ARRAY['status','resolved_by','resolved_at','resolution','variance']) THEN
    RAISE EXCEPTION 'Only the resolution of a discrepant handover may change';
  END IF;
  RETURN NEW;
END; $$;


--
-- Name: protect_submitted_cash_closing(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.protect_submitted_cash_closing() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Cash closings are retained'; END IF;
  IF OLD.status IN ('SUBMITTED','RECONCILED') AND
    (to_jsonb(NEW)-'status') IS DISTINCT FROM (to_jsonb(OLD)-'status') THEN
    RAISE EXCEPTION 'Submitted cash closing figures are immutable';
  END IF;
  IF OLD.status='RECONCILED' AND NEW.status<>OLD.status THEN
    RAISE EXCEPTION 'Reconciled cash closing is immutable';
  END IF;
  RETURN NEW;
END; $$;


--
-- Name: reject_history_mutation(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.reject_history_mutation() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', TG_TABLE_NAME;
END; $$;


--
-- Name: require_active_branch(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.require_active_branch() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE branch_status text;
BEGIN
    SELECT status INTO branch_status FROM gcmb.branch WHERE id=NEW.branch_id FOR SHARE;
    IF branch_status IS DISTINCT FROM 'ACTIVE' THEN
        RAISE EXCEPTION 'Cơ sở đã tạm ngừng hoặc đóng; không được phát sinh nghiệp vụ mới.'
            USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: require_open_financial_period(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.require_open_financial_period() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'gcmb', 'pg_catalog'
    AS $$
DECLARE p financial_period%ROWTYPE;
BEGIN
  SELECT * INTO p FROM financial_period WHERE id=NEW.period_id FOR SHARE;
  IF p.id IS NULL OR p.status <> 'OPEN' THEN RAISE EXCEPTION 'Financial period is closed or absent'; END IF;
  IF TG_TABLE_NAME='financial_transaction' THEN
    IF date_trunc('month',NEW.booking_date)::date <> p.month THEN RAISE EXCEPTION 'Posting date does not match financial period'; END IF;
  END IF;
  RETURN NEW;
END; $$;


--
-- Name: retain_employee_closing(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.retain_employee_closing() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN RAISE EXCEPTION 'Closed employee attendance history is immutable'; END; $$;


--
-- Name: retain_till_report_history(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.retain_till_report_history() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN RAISE EXCEPTION 'Till report history is immutable'; END; $$;


SET default_table_access_method = heap;

--
-- Name: inventory_records; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.inventory_records (
    t1_id uuid,
    t1_code character varying(60),
    t1_name character varying(200),
    t1_created_at timestamp with time zone,
    t2_id uuid,
    t2_branch_id uuid,
    t2_sku character varying(60),
    t2_name character varying(200),
    t2_unit_id uuid,
    t2_tracking_mode character varying(20),
    t2_active boolean,
    t2_created_at timestamp with time zone,
    t2_category character varying(100),
    t3_id uuid,
    t3_branch_id uuid,
    t3_code character varying(60),
    t3_name character varying(200),
    t3_category character varying(200),
    t3_kind character varying(20),
    t3_inventory_item_id uuid,
    t3_sale_price numeric(18,0),
    t3_active boolean,
    t3_created_at timestamp with time zone,
    t3_deleted_at timestamp with time zone,
    t3_deleted_by uuid,
    t3_description character varying(1000),
    t3_image_object_key character varying(100),
    t3_image_original_name character varying(200),
    t3_image_mime_type character varying(120),
    t4_id uuid,
    t4_booking_id uuid,
    t4_allocation_id uuid,
    t4_token_hash text,
    t4_expires_at timestamp with time zone,
    t4_revoked_at timestamp with time zone,
    t4_created_at timestamp with time zone,
    t5_id uuid,
    t5_branch_id uuid,
    t5_code character varying(60),
    t5_supplier_name character varying(200),
    t5_supplier_invoice character varying(200),
    t5_expense_id uuid,
    t5_received_at timestamp with time zone,
    t5_status character varying(20),
    t5_posted_by uuid,
    t5_posted_at timestamp with time zone,
    t5_created_at timestamp with time zone,
    t5_evidence_object_key character varying(255),
    t5_evidence_original_name character varying(200),
    t5_evidence_mime_type character varying(100),
    t5_receipt_name character varying(200),
    t6_id uuid,
    t6_receipt_id uuid,
    t6_branch_id uuid,
    t6_inventory_item_id uuid,
    t6_quantity numeric(18,3),
    t6_unit_cost numeric(18,0),
    t6_created_at timestamp with time zone,
    t6_expiry_date date,
    t7_id uuid,
    t7_branch_id uuid,
    t7_code character varying(60),
    t7_name character varying(200),
    t7_active boolean,
    t7_created_at timestamp with time zone,
    t7_description character varying(500),
    t8_branch_code character varying(60),
    t8_last_number numeric(53,0),
    t9_id uuid,
    t9_code character varying(120),
    t9_category_id uuid,
    t9_branch_id uuid,
    t9_room_id uuid,
    t9_location_note character varying(200),
    t9_name character varying(200),
    t9_serial_number character varying(200),
    t9_purchase_date date,
    t9_purchase_value numeric(18,0),
    t9_expense_id uuid,
    t9_status character varying(20),
    t9_created_at timestamp with time zone,
    t9_active boolean,
    t9_warranty_expiry date,
    t9_image_attachment_id uuid,
    t10_id uuid,
    t10_asset_id uuid,
    t10_branch_id uuid,
    t10_reported_by uuid,
    t10_description text,
    t10_evidence_id uuid,
    t10_room_unusable boolean,
    t10_handling_plan character varying(20),
    t10_assessed_by uuid,
    t10_assessed_at timestamp with time zone,
    t10_assessment_note text,
    t10_replacement_asset_id uuid,
    t10_status character varying(20),
    t10_created_at timestamp with time zone,
    t10_severity character varying(16),
    t10_priority character varying(16),
    t10_expected_completion_on date,
    t10_proposed_solution text,
    t10_closed_by uuid,
    t10_closed_at timestamp with time zone,
    t10_service_provider character varying(200),
    t10_replacement_details text,
    t10_estimated_cost numeric(18,0),
    t10_affected_room_id uuid,
    t11_id uuid,
    t11_incident_id uuid,
    t11_logged_by uuid,
    t11_status character varying(20),
    t11_note text,
    t11_expected_completion_on date,
    t11_created_at timestamp with time zone,
    t12_id uuid,
    t12_incident_id uuid,
    t12_vendor_name character varying(200),
    t12_planned_cost numeric(18,0),
    t12_actual_cost numeric(18,0),
    t12_started_at timestamp with time zone,
    t12_finished_at timestamp with time zone,
    t12_outcome text,
    t12_verified_by uuid,
    t12_verified_at timestamp with time zone,
    t12_expense_id uuid,
    t12_evidence_id uuid,
    t12_created_at timestamp with time zone,
    t12_invoice_attachment_id uuid,
    t12_transfer_attachment_id uuid,
    t12_asset_condition character varying(20),
    t13_id uuid,
    t13_asset_id uuid,
    t13_from_branch_id uuid,
    t13_to_branch_id uuid,
    t13_to_room_id uuid,
    t13_initiated_by uuid,
    t13_reason text,
    t13_handed_over_by uuid,
    t13_handed_over_at timestamp with time zone,
    t13_received_by uuid,
    t13_received_at timestamp with time zone,
    t13_status character varying(20),
    t13_created_at timestamp with time zone,
    t13_transfer_date date,
    CONSTRAINT asset_category_required_fields CHECK (((t7_id IS NULL) OR ((t7_code IS NOT NULL) AND (t7_name IS NOT NULL) AND (t7_active IS NOT NULL) AND (t7_created_at IS NOT NULL) AND (t7_description IS NOT NULL)))),
    CONSTRAINT asset_category_typed_fields CHECK (((t7_id IS NOT NULL) OR (num_nonnulls(t7_branch_id, t7_code, t7_name, t7_active, t7_created_at, t7_description) = 0))),
    CONSTRAINT asset_incident_handling_plan_check CHECK (((t10_id IS NULL) OR ((t10_handling_plan IS NULL) OR ((t10_handling_plan)::text = ANY (ARRAY[('REPAIR'::character varying)::text, ('REPLACE'::character varying)::text, ('NO_ACTION'::character varying)::text]))))),
    CONSTRAINT asset_incident_progress_required_fields CHECK (((t11_id IS NULL) OR ((t11_incident_id IS NOT NULL) AND (t11_logged_by IS NOT NULL) AND (t11_status IS NOT NULL) AND (t11_note IS NOT NULL) AND (t11_created_at IS NOT NULL)))),
    CONSTRAINT asset_incident_progress_typed_fields CHECK (((t11_id IS NOT NULL) OR (num_nonnulls(t11_incident_id, t11_logged_by, t11_status, t11_note, t11_expected_completion_on, t11_created_at) = 0))),
    CONSTRAINT asset_incident_required_fields CHECK (((t10_id IS NULL) OR ((t10_asset_id IS NOT NULL) AND (t10_branch_id IS NOT NULL) AND (t10_reported_by IS NOT NULL) AND (t10_description IS NOT NULL) AND (t10_room_unusable IS NOT NULL) AND (t10_status IS NOT NULL) AND (t10_created_at IS NOT NULL) AND (t10_severity IS NOT NULL) AND (t10_priority IS NOT NULL)))),
    CONSTRAINT asset_incident_typed_fields CHECK (((t10_id IS NOT NULL) OR (num_nonnulls(t10_asset_id, t10_branch_id, t10_reported_by, t10_description, t10_evidence_id, t10_room_unusable, t10_handling_plan, t10_assessed_by, t10_assessed_at, t10_assessment_note, t10_replacement_asset_id, t10_status, t10_created_at, t10_severity, t10_priority, t10_expected_completion_on, t10_proposed_solution, t10_closed_by, t10_closed_at, t10_service_provider, t10_replacement_details, t10_estimated_cost, t10_affected_room_id) = 0))),
    CONSTRAINT asset_purchase_value_check CHECK (((t9_id IS NULL) OR ((t9_purchase_value IS NULL) OR (t9_purchase_value >= (0)::numeric)))),
    CONSTRAINT asset_repair_actual_cost_check CHECK (((t12_id IS NULL) OR ((t12_actual_cost IS NULL) OR (t12_actual_cost >= (0)::numeric)))),
    CONSTRAINT asset_repair_asset_condition_check CHECK (((t12_id IS NULL) OR ((t12_asset_condition)::text = ANY (ARRAY[('IN_USE'::character varying)::text, ('REPAIRING'::character varying)::text])))),
    CONSTRAINT asset_repair_check CHECK (((t12_id IS NULL) OR ((t12_finished_at IS NULL) OR ((t12_started_at IS NOT NULL) AND (t12_finished_at >= t12_started_at))))),
    CONSTRAINT asset_repair_planned_cost_check CHECK (((t12_id IS NULL) OR ((t12_planned_cost IS NULL) OR (t12_planned_cost >= (0)::numeric)))),
    CONSTRAINT asset_repair_required_fields CHECK (((t12_id IS NULL) OR ((t12_incident_id IS NOT NULL) AND (t12_vendor_name IS NOT NULL) AND (t12_created_at IS NOT NULL)))),
    CONSTRAINT asset_repair_typed_fields CHECK (((t12_id IS NOT NULL) OR (num_nonnulls(t12_incident_id, t12_vendor_name, t12_planned_cost, t12_actual_cost, t12_started_at, t12_finished_at, t12_outcome, t12_verified_by, t12_verified_at, t12_expense_id, t12_evidence_id, t12_created_at, t12_invoice_attachment_id, t12_transfer_attachment_id, t12_asset_condition) = 0))),
    CONSTRAINT asset_required_fields CHECK (((t9_id IS NULL) OR ((t9_code IS NOT NULL) AND (t9_category_id IS NOT NULL) AND (t9_branch_id IS NOT NULL) AND (t9_name IS NOT NULL) AND (t9_status IS NOT NULL) AND (t9_created_at IS NOT NULL) AND (t9_active IS NOT NULL)))),
    CONSTRAINT asset_status_check CHECK (((t9_id IS NULL) OR ((t9_status)::text = ANY (ARRAY[('IN_USE'::character varying)::text, ('BROKEN'::character varying)::text, ('REPAIRING'::character varying)::text, ('IN_TRANSIT'::character varying)::text, ('RETIRED'::character varying)::text])))),
    CONSTRAINT asset_transfer_check CHECK (((t13_id IS NULL) OR (t13_from_branch_id <> t13_to_branch_id))),
    CONSTRAINT asset_transfer_check1 CHECK (((t13_id IS NULL) OR ((t13_received_at IS NULL) OR ((t13_handed_over_at IS NOT NULL) AND (t13_received_at >= t13_handed_over_at))))),
    CONSTRAINT asset_transfer_check2 CHECK (((t13_id IS NULL) OR (((t13_status)::text <> 'COMPLETED'::text) OR ((t13_received_at IS NOT NULL) AND (t13_received_by IS NOT NULL) AND (t13_handed_over_by IS NOT NULL))))),
    CONSTRAINT asset_transfer_required_fields CHECK (((t13_id IS NULL) OR ((t13_asset_id IS NOT NULL) AND (t13_from_branch_id IS NOT NULL) AND (t13_to_branch_id IS NOT NULL) AND (t13_initiated_by IS NOT NULL) AND (t13_reason IS NOT NULL) AND (t13_status IS NOT NULL) AND (t13_created_at IS NOT NULL)))),
    CONSTRAINT asset_transfer_status_check CHECK (((t13_id IS NULL) OR ((t13_status)::text = ANY (ARRAY[('REQUESTED'::character varying)::text, ('IN_TRANSIT'::character varying)::text, ('COMPLETED'::character varying)::text, ('CANCELLED'::character varying)::text])))),
    CONSTRAINT asset_transfer_typed_fields CHECK (((t13_id IS NOT NULL) OR (num_nonnulls(t13_asset_id, t13_from_branch_id, t13_to_branch_id, t13_to_room_id, t13_initiated_by, t13_reason, t13_handed_over_by, t13_handed_over_at, t13_received_by, t13_received_at, t13_status, t13_created_at, t13_transfer_date) = 0))),
    CONSTRAINT asset_typed_fields CHECK (((t9_id IS NOT NULL) OR (num_nonnulls(t9_code, t9_category_id, t9_branch_id, t9_room_id, t9_location_note, t9_name, t9_serial_number, t9_purchase_date, t9_purchase_value, t9_expense_id, t9_status, t9_created_at, t9_active, t9_warranty_expiry, t9_image_attachment_id) = 0))),
    CONSTRAINT ck_asset_incident_priority CHECK (((t10_id IS NULL) OR ((t10_priority)::text = ANY (ARRAY[('LOW'::character varying)::text, ('NORMAL'::character varying)::text, ('HIGH'::character varying)::text, ('URGENT'::character varying)::text])))),
    CONSTRAINT ck_asset_incident_severity CHECK (((t10_id IS NULL) OR ((t10_severity)::text = ANY (ARRAY[('LOW'::character varying)::text, ('MEDIUM'::character varying)::text, ('HIGH'::character varying)::text, ('CRITICAL'::character varying)::text])))),
    CONSTRAINT ck_asset_incident_status_v37 CHECK (((t10_id IS NULL) OR ((t10_status)::text = ANY (ARRAY[('REPORTED'::character varying)::text, ('WAITING_APPROVAL'::character varying)::text, ('REJECTED'::character varying)::text, ('ASSESSED'::character varying)::text, ('IN_PROGRESS'::character varying)::text, ('VERIFIED'::character varying)::text, ('CLOSED'::character varying)::text])))),
    CONSTRAINT ck_asset_warranty_expiry CHECK (((t9_id IS NULL) OR ((t9_warranty_expiry IS NULL) OR (t9_purchase_date IS NULL) OR (t9_warranty_expiry >= t9_purchase_date)))),
    CONSTRAINT ck_menu_item_deleted_actor CHECK (((t3_id IS NULL) OR ((t3_deleted_at IS NULL) = (t3_deleted_by IS NULL)))),
    CONSTRAINT ck_menu_item_deleted_inactive CHECK (((t3_id IS NULL) OR ((t3_deleted_at IS NULL) OR (t3_active = false)))),
    CONSTRAINT ck_menu_item_image_metadata CHECK (((t3_id IS NULL) OR (((t3_image_object_key IS NULL) AND (t3_image_original_name IS NULL) AND (t3_image_mime_type IS NULL)) OR ((t3_image_object_key IS NOT NULL) AND (t3_image_original_name IS NOT NULL) AND (t3_image_mime_type IS NOT NULL))))),
    CONSTRAINT equipment_asset_code_counter_last_number_check CHECK (((t8_branch_code IS NULL) OR (t8_last_number >= (0)::numeric))),
    CONSTRAINT equipment_asset_code_counter_required_fields CHECK (((t8_branch_code IS NULL) OR (t8_last_number IS NOT NULL))),
    CONSTRAINT equipment_asset_code_counter_typed_fields CHECK (((t8_branch_code IS NOT NULL) OR (num_nonnulls(t8_last_number) = 0))),
    CONSTRAINT inventory_item_required_fields CHECK (((t2_id IS NULL) OR ((t2_branch_id IS NOT NULL) AND (t2_sku IS NOT NULL) AND (t2_name IS NOT NULL) AND (t2_unit_id IS NOT NULL) AND (t2_tracking_mode IS NOT NULL) AND (t2_active IS NOT NULL) AND (t2_created_at IS NOT NULL) AND (t2_category IS NOT NULL)))),
    CONSTRAINT inventory_item_tracking_mode_check CHECK (((t2_id IS NULL) OR ((t2_tracking_mode)::text = ANY (ARRAY[('AUTO_ON_SALE'::character varying)::text, ('MANUAL'::character varying)::text])))),
    CONSTRAINT inventory_item_typed_fields CHECK (((t2_id IS NOT NULL) OR (num_nonnulls(t2_branch_id, t2_sku, t2_name, t2_unit_id, t2_tracking_mode, t2_active, t2_created_at, t2_category) = 0))),
    CONSTRAINT inventory_records_check CHECK ((num_nonnulls(t1_id, t2_id, t3_id, t4_id, t5_id, t6_id, t7_id, t8_branch_code, t9_id, t10_id, t11_id, t12_id, t13_id) = 1)),
    CONSTRAINT menu_item_check CHECK (((t3_id IS NULL) OR (((t3_kind)::text = 'PACKAGED'::text) = (t3_inventory_item_id IS NOT NULL)))),
    CONSTRAINT menu_item_kind_check CHECK (((t3_id IS NULL) OR ((t3_kind)::text = ANY (ARRAY[('PACKAGED'::character varying)::text, ('PREPARED'::character varying)::text, ('SERVICE'::character varying)::text])))),
    CONSTRAINT menu_item_required_fields CHECK (((t3_id IS NULL) OR ((t3_branch_id IS NOT NULL) AND (t3_code IS NOT NULL) AND (t3_name IS NOT NULL) AND (t3_category IS NOT NULL) AND (t3_kind IS NOT NULL) AND (t3_sale_price IS NOT NULL) AND (t3_active IS NOT NULL) AND (t3_created_at IS NOT NULL)))),
    CONSTRAINT menu_item_sale_price_check CHECK (((t3_id IS NULL) OR (t3_sale_price >= (0)::numeric))),
    CONSTRAINT menu_item_typed_fields CHECK (((t3_id IS NOT NULL) OR (num_nonnulls(t3_branch_id, t3_code, t3_name, t3_category, t3_kind, t3_inventory_item_id, t3_sale_price, t3_active, t3_created_at, t3_deleted_at, t3_deleted_by, t3_description, t3_image_object_key, t3_image_original_name, t3_image_mime_type) = 0))),
    CONSTRAINT room_qr_session_check CHECK (((t4_id IS NULL) OR (t4_expires_at > t4_created_at))),
    CONSTRAINT room_qr_session_required_fields CHECK (((t4_id IS NULL) OR ((t4_booking_id IS NOT NULL) AND (t4_allocation_id IS NOT NULL) AND (t4_token_hash IS NOT NULL) AND (t4_expires_at IS NOT NULL) AND (t4_created_at IS NOT NULL)))),
    CONSTRAINT room_qr_session_typed_fields CHECK (((t4_id IS NOT NULL) OR (num_nonnulls(t4_booking_id, t4_allocation_id, t4_token_hash, t4_expires_at, t4_revoked_at, t4_created_at) = 0))),
    CONSTRAINT stock_receipt_line_check CHECK (((t6_id IS NULL) OR ((t6_quantity > (0)::numeric) AND (t6_unit_cost >= (0)::numeric)))),
    CONSTRAINT stock_receipt_line_required_fields CHECK (((t6_id IS NULL) OR ((t6_receipt_id IS NOT NULL) AND (t6_branch_id IS NOT NULL) AND (t6_inventory_item_id IS NOT NULL) AND (t6_quantity IS NOT NULL) AND (t6_unit_cost IS NOT NULL) AND (t6_created_at IS NOT NULL)))),
    CONSTRAINT stock_receipt_line_typed_fields CHECK (((t6_id IS NOT NULL) OR (num_nonnulls(t6_receipt_id, t6_branch_id, t6_inventory_item_id, t6_quantity, t6_unit_cost, t6_created_at, t6_expiry_date) = 0))),
    CONSTRAINT stock_receipt_required_fields CHECK (((t5_id IS NULL) OR ((t5_branch_id IS NOT NULL) AND (t5_code IS NOT NULL) AND (t5_supplier_name IS NOT NULL) AND (t5_received_at IS NOT NULL) AND (t5_status IS NOT NULL) AND (t5_created_at IS NOT NULL) AND (t5_receipt_name IS NOT NULL)))),
    CONSTRAINT stock_receipt_status_check CHECK (((t5_id IS NULL) OR ((t5_status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('POSTED'::character varying)::text, ('CANCELLED'::character varying)::text])))),
    CONSTRAINT stock_receipt_typed_fields CHECK (((t5_id IS NOT NULL) OR (num_nonnulls(t5_branch_id, t5_code, t5_supplier_name, t5_supplier_invoice, t5_expense_id, t5_received_at, t5_status, t5_posted_by, t5_posted_at, t5_created_at, t5_evidence_object_key, t5_evidence_original_name, t5_evidence_mime_type, t5_receipt_name) = 0))),
    CONSTRAINT unit_required_fields CHECK (((t1_id IS NULL) OR ((t1_code IS NOT NULL) AND (t1_name IS NOT NULL) AND (t1_created_at IS NOT NULL)))),
    CONSTRAINT unit_typed_fields CHECK (((t1_id IS NOT NULL) OR (num_nonnulls(t1_code, t1_name, t1_created_at) = 0)))
);


--
-- Name: asset; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.asset AS
 SELECT t9_id AS id,
    t9_code AS code,
    t9_category_id AS category_id,
    t9_branch_id AS branch_id,
    t9_room_id AS room_id,
    t9_location_note AS location_note,
    t9_name AS name,
    t9_serial_number AS serial_number,
    t9_purchase_date AS purchase_date,
    t9_purchase_value AS purchase_value,
    t9_expense_id AS expense_id,
    t9_status AS status,
    t9_created_at AS created_at,
    t9_active AS active,
    t9_warranty_expiry AS warranty_expiry,
    t9_image_attachment_id AS image_attachment_id
   FROM gcmb.inventory_records
  WHERE (t9_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: asset_incident; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.asset_incident AS
 SELECT t10_id AS id,
    t10_asset_id AS asset_id,
    t10_branch_id AS branch_id,
    t10_reported_by AS reported_by,
    t10_description AS description,
    t10_evidence_id AS evidence_id,
    t10_room_unusable AS room_unusable,
    t10_handling_plan AS handling_plan,
    t10_assessed_by AS assessed_by,
    t10_assessed_at AS assessed_at,
    t10_assessment_note AS assessment_note,
    t10_replacement_asset_id AS replacement_asset_id,
    t10_status AS status,
    t10_created_at AS created_at,
    t10_severity AS severity,
    t10_priority AS priority,
    t10_expected_completion_on AS expected_completion_on,
    t10_proposed_solution AS proposed_solution,
    t10_closed_by AS closed_by,
    t10_closed_at AS closed_at,
    t10_service_provider AS service_provider,
    t10_replacement_details AS replacement_details,
    t10_estimated_cost AS estimated_cost,
    t10_affected_room_id AS affected_room_id
   FROM gcmb.inventory_records
  WHERE (t10_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: room_has_blocking_incident(uuid, uuid); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.room_has_blocking_incident(room uuid, branch uuid) RETURNS boolean
    LANGUAGE sql STABLE
    RETURN (EXISTS (SELECT 1 FROM (gcmb.asset_incident i JOIN gcmb.asset a ON ((a.id = i.asset_id))) WHERE ((i.affected_room_id = room_has_blocking_incident.room) AND (i.branch_id = room_has_blocking_incident.branch) AND i.room_unusable AND (((i.status)::text = ANY (ARRAY[('REPORTED'::character varying)::text, ('WAITING_APPROVAL'::character varying)::text, ('ASSESSED'::character varying)::text, ('IN_PROGRESS'::character varying)::text])) OR (((i.status)::text = ANY (ARRAY[('VERIFIED'::character varying)::text, ('CLOSED'::character varying)::text])) AND ((a.status)::text = ANY (ARRAY[('BROKEN'::character varying)::text, ('REPAIRING'::character varying)::text])))))));


--
-- Name: schema39_reject_history_mutation(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.schema39_reject_history_mutation() RETURNS trigger
    LANGUAGE plpgsql
    AS $$ BEGIN
        RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', TG_ARGV[0];
      END $$;


--
-- Name: search_fold(text); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.search_fold(value text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
    RETURN btrim(regexp_replace(translate(regexp_replace(NORMALIZE(lower(value), NFD), '[̀-ͯ]'::text, ''::text, 'g'::text), 'Đđ'::text, 'dd'::text), '[[:space:]]+'::text, ' '::text, 'g'::text));


--
-- Name: validate_customer_payment(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.validate_customer_payment() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  r gcmb.payment_request%ROWTYPE;
  b gcmb.bank_transaction%ROWTYPE;
BEGIN
  IF NEW.method = 'BANK_TRANSFER' THEN
    SELECT * INTO r FROM gcmb.payment_request WHERE id = NEW.request_id FOR UPDATE;
    SELECT * INTO b FROM gcmb.bank_transaction WHERE id = NEW.bank_transaction_id FOR UPDATE;
    IF r.id IS NULL OR b.id IS NULL OR r.status <> 'PENDING' OR b.match_status <> 'UNMATCHED'
       OR b.direction <> 'IN' OR b.account_id <> r.account_id OR b.amount <> r.expected_amount
       OR NEW.amount <> r.expected_amount OR NEW.purpose <> r.purpose
       OR NEW.booking_id <> r.booking_id OR NEW.branch_id <> r.branch_id
       OR NEW.bill_id IS DISTINCT FROM r.bill_id THEN
      RAISE EXCEPTION 'Invalid, duplicated or mismatched payment';
    END IF;
    UPDATE gcmb.payment_request SET status = 'SETTLED' WHERE id = r.id;
    UPDATE gcmb.bank_transaction SET match_status = 'MATCHED' WHERE id = b.id;
  END IF;
  RETURN NEW;
END;
$$;


--
-- Name: validate_deposit_entry(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.validate_deposit_entry() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
  d gcmb.deposit%ROWTYPE;
  bal numeric;
  p gcmb.payment%ROWTYPE;
  f gcmb.refund_request%ROWTYPE;
  bid uuid;
BEGIN
  SELECT * INTO d FROM gcmb.deposit WHERE id = NEW.deposit_id FOR UPDATE;
  IF d.id IS NULL THEN RAISE EXCEPTION 'Missing deposit account'; END IF;

  SELECT COALESCE(SUM(CASE WHEN kind = 'RECEIVE' THEN amount ELSE -amount END), 0)
    INTO bal FROM gcmb.deposit_entry WHERE deposit_id = d.id;

  IF NEW.kind = 'RECEIVE' THEN
    SELECT * INTO p FROM gcmb.payment WHERE id = NEW.payment_id;
    IF p.id IS NULL OR p.purpose <> 'DEPOSIT' OR p.booking_id <> d.booking_id OR p.amount <> NEW.amount THEN
      RAISE EXCEPTION 'Invalid deposit receipt source';
    END IF;
  ELSE
    IF NEW.amount > bal THEN RAISE EXCEPTION 'Deposit over-consumption'; END IF;
    IF NEW.kind = 'APPLY' THEN
      SELECT booking_id INTO bid FROM gcmb.bill WHERE id = NEW.bill_id;
      IF bid IS DISTINCT FROM d.booking_id THEN RAISE EXCEPTION 'Deposit and bill belong to different bookings'; END IF;
    ELSIF NEW.kind = 'REFUND' THEN
      SELECT * INTO f FROM gcmb.refund_request WHERE id = NEW.refund_id;
      IF f.id IS NULL OR f.deposit_id IS DISTINCT FROM d.id OR f.status <> 'PAID' OR f.amount <> NEW.amount THEN
        RAISE EXCEPTION 'Refund is not confirmed or has an invalid source';
      END IF;
    END IF;
  END IF;
  RETURN NEW;
END;
$$;


--
-- Name: validate_financial_entry(); Type: FUNCTION; Schema: gcmb; Owner: -
--

CREATE FUNCTION gcmb.validate_financial_entry() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'gcmb', 'pg_catalog'
    AS $$
DECLARE p financial_period%ROWTYPE; t financial_transaction%ROWTYPE; a financial_account%ROWTYPE;
BEGIN
  SELECT * INTO t FROM financial_transaction WHERE id=NEW.transaction_id;
  SELECT * INTO p FROM financial_period WHERE id=t.period_id FOR SHARE;
  SELECT * INTO a FROM financial_account WHERE id=NEW.account_id;
  IF p.id IS NULL OR p.status <> 'OPEN' THEN RAISE EXCEPTION 'Cannot add entries to a closed period'; END IF;
  IF a.branch_id IS NOT NULL AND NEW.branch_id IS DISTINCT FROM a.branch_id THEN
    RAISE EXCEPTION 'Entry attribution does not match account branch';
  END IF;
  IF t.kind='PAYMENT' AND NOT EXISTS (SELECT 1 FROM payment WHERE id=t.payment_id AND branch_id=NEW.branch_id) THEN
    RAISE EXCEPTION 'Customer collection must retain originating branch';
  END IF;
  RETURN NEW;
END; $$;


--
-- Name: administration_records; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.administration_records (
    t1_id uuid,
    t1_code character varying(60),
    t1_name character varying(200),
    t1_address text,
    t1_phone character varying(30),
    t1_timezone character varying(60),
    t1_status character varying(20),
    t1_opened_on date,
    t1_closed_on date,
    t1_created_at timestamp with time zone,
    t1_notes text,
    t1_status_reason text,
    t1_updated_at timestamp with time zone,
    t2_id uuid,
    t2_code character varying(60),
    t2_name character varying(200),
    t2_created_at timestamp with time zone,
    t3_id uuid,
    t3_code character varying(60),
    t3_name character varying(200),
    t3_created_at timestamp with time zone,
    t4_id uuid,
    t4_role_id uuid,
    t4_permission_id uuid,
    t4_scope character varying(20),
    t4_created_at timestamp with time zone,
    t5_bucket_key character varying(100),
    t5_window_start timestamp with time zone,
    t5_attempts integer,
    t6_id uuid,
    t6_object_key text,
    t6_original_name character varying(200),
    t6_mime_type character varying(100),
    t6_byte_size bigint,
    t6_sha256 character varying(64),
    t6_uploaded_by uuid,
    t6_created_at timestamp with time zone,
    t7_id uuid,
    t7_code character varying(60),
    t7_name character varying(200),
    t7_mode character varying(20),
    t7_capacity integer,
    t7_description text,
    t7_active boolean,
    t7_created_at timestamp with time zone,
    t8_id uuid,
    t8_room_type_id uuid,
    t8_branch_id uuid,
    t8_name character varying(200),
    t8_valid_from date,
    t8_valid_to date,
    t8_day_kind character varying(20),
    t8_specific_date date,
    t8_minute_from integer,
    t8_minute_to integer,
    t8_hourly_price numeric(18,0),
    t8_overtime_hourly_price numeric(18,0),
    t8_billing_step_minutes integer,
    t8_priority integer,
    t8_active boolean,
    t8_created_at timestamp with time zone,
    t8_code character varying(60),
    t8_version integer,
    t8_weekdays smallint[],
    t9_id uuid,
    t9_code character varying(60),
    t9_version integer,
    t9_room_type_id uuid,
    t9_name character varying(200),
    t9_duration_minutes integer,
    t9_price numeric(18,0),
    t9_deposit_required numeric(18,0),
    t9_overtime_hourly_price numeric(18,0),
    t9_valid_from timestamp with time zone,
    t9_valid_to timestamp with time zone,
    t9_active boolean,
    t9_created_at timestamp with time zone,
    t9_mode character varying(20),
    t9_branch_id uuid,
    t9_day_group character varying(20),
    t9_minute_from integer,
    t9_minute_to integer,
    t9_min_guests integer,
    t9_max_guests integer,
    t9_included_description text,
    t9_priority integer,
    t9_included_fnb_quantity integer,
    t9_included_food_quantity integer,
    t10_id uuid,
    t10_combo_id uuid,
    t10_menu_item_id uuid,
    t10_quantity numeric(18,3),
    t10_created_at timestamp with time zone,
    t10_menu_item_code character varying(60),
    t10_menu_item_name character varying(200),
    t10_menu_item_category character varying(200),
    t11_id uuid,
    t11_room_id uuid,
    t11_branch_id uuid,
    t11_previous_status character varying(25),
    t11_new_status character varying(25),
    t11_reason text,
    t11_expected_ready_at timestamp with time zone,
    t11_changed_by uuid,
    t11_changed_at timestamp with time zone,
    t12_id uuid,
    t12_policy_key character varying(40),
    t12_amount numeric(14,0),
    t12_effective_from date,
    t12_changed_by uuid,
    t12_changed_at timestamp with time zone,
    t12_reason character varying(500),
    t12_threshold_hours integer,
    t13_id uuid,
    t13_actor_id uuid,
    t13_branch_id uuid,
    t13_action character varying(60),
    t13_entity_type character varying(60),
    t13_entity_id uuid,
    t13_before_data jsonb,
    t13_after_data jsonb,
    t13_reason text,
    t13_request_id character varying(100),
    t13_created_at timestamp with time zone,
    t14_id uuid,
    t14_user_id uuid,
    t14_token_hash text,
    t14_kind character varying(20),
    t14_expires_at timestamp with time zone,
    t14_used_at timestamp with time zone,
    t14_revoked_at timestamp with time zone,
    t14_created_at timestamp with time zone,
    t14_code_hash text,
    t14_failed_attempts integer,
    t14_selected_branch_id uuid,
    CONSTRAINT administration_records_check CHECK ((num_nonnulls(t1_id, t2_id, t3_id, t4_id, t5_bucket_key, t6_id, t7_id, t8_id, t9_id, t10_id, t11_id, t12_id, t13_id, t14_id) = 1)),
    CONSTRAINT attachment_byte_size_check CHECK (((t6_id IS NULL) OR (t6_byte_size >= 0))),
    CONSTRAINT attachment_required_fields CHECK (((t6_id IS NULL) OR ((t6_object_key IS NOT NULL) AND (t6_original_name IS NOT NULL) AND (t6_mime_type IS NOT NULL) AND (t6_byte_size IS NOT NULL) AND (t6_sha256 IS NOT NULL) AND (t6_uploaded_by IS NOT NULL) AND (t6_created_at IS NOT NULL)))),
    CONSTRAINT attachment_typed_fields CHECK (((t6_id IS NOT NULL) OR (num_nonnulls(t6_object_key, t6_original_name, t6_mime_type, t6_byte_size, t6_sha256, t6_uploaded_by, t6_created_at) = 0))),
    CONSTRAINT audit_event_required_fields CHECK (((t13_id IS NULL) OR ((t13_action IS NOT NULL) AND (t13_entity_type IS NOT NULL) AND (t13_created_at IS NOT NULL)))),
    CONSTRAINT audit_event_typed_fields CHECK (((t13_id IS NOT NULL) OR (num_nonnulls(t13_actor_id, t13_branch_id, t13_action, t13_entity_type, t13_entity_id, t13_before_data, t13_after_data, t13_reason, t13_request_id, t13_created_at) = 0))),
    CONSTRAINT auth_rate_limit_attempts_check CHECK (((t5_bucket_key IS NULL) OR (t5_attempts > 0))),
    CONSTRAINT auth_rate_limit_required_fields CHECK (((t5_bucket_key IS NULL) OR ((t5_window_start IS NOT NULL) AND (t5_attempts IS NOT NULL)))),
    CONSTRAINT auth_rate_limit_typed_fields CHECK (((t5_bucket_key IS NOT NULL) OR (num_nonnulls(t5_window_start, t5_attempts) = 0))),
    CONSTRAINT auth_token_check CHECK (((t14_id IS NULL) OR (t14_expires_at > t14_created_at))),
    CONSTRAINT auth_token_failed_attempts_check CHECK (((t14_id IS NULL) OR (t14_failed_attempts >= 0))),
    CONSTRAINT auth_token_kind_check CHECK (((t14_id IS NULL) OR ((t14_kind)::text = ANY (ARRAY[('SESSION'::character varying)::text, ('PASSWORD_RESET'::character varying)::text])))),
    CONSTRAINT auth_token_required_fields CHECK (((t14_id IS NULL) OR ((t14_user_id IS NOT NULL) AND (t14_token_hash IS NOT NULL) AND (t14_kind IS NOT NULL) AND (t14_expires_at IS NOT NULL) AND (t14_created_at IS NOT NULL) AND (t14_failed_attempts IS NOT NULL)))),
    CONSTRAINT auth_token_typed_fields CHECK (((t14_id IS NOT NULL) OR (num_nonnulls(t14_user_id, t14_token_hash, t14_kind, t14_expires_at, t14_used_at, t14_revoked_at, t14_created_at, t14_code_hash, t14_failed_attempts, t14_selected_branch_id) = 0))),
    CONSTRAINT branch_check CHECK (((t1_id IS NULL) OR ((t1_closed_on IS NULL) OR (t1_opened_on IS NULL) OR (t1_closed_on >= t1_opened_on)))),
    CONSTRAINT branch_required_fields CHECK (((t1_id IS NULL) OR ((t1_code IS NOT NULL) AND (t1_name IS NOT NULL) AND (t1_address IS NOT NULL) AND (t1_timezone IS NOT NULL) AND (t1_status IS NOT NULL) AND (t1_created_at IS NOT NULL) AND (t1_notes IS NOT NULL) AND (t1_status_reason IS NOT NULL) AND (t1_updated_at IS NOT NULL)))),
    CONSTRAINT branch_status_check CHECK (((t1_id IS NULL) OR ((t1_status)::text = ANY (ARRAY[('ACTIVE'::character varying)::text, ('SUSPENDED'::character varying)::text, ('CLOSED'::character varying)::text])))),
    CONSTRAINT branch_typed_fields CHECK (((t1_id IS NOT NULL) OR (num_nonnulls(t1_code, t1_name, t1_address, t1_phone, t1_timezone, t1_status, t1_opened_on, t1_closed_on, t1_created_at, t1_notes, t1_status_reason, t1_updated_at) = 0))),
    CONSTRAINT ck_combo_included_fnb_quantity_nonnegative CHECK (((t9_id IS NULL) OR (t9_included_fnb_quantity >= 0))),
    CONSTRAINT ck_combo_included_food_quantity_range CHECK (((t9_id IS NULL) OR ((t9_included_food_quantity >= 0) AND (t9_included_food_quantity <= 20)))),
    CONSTRAINT combo_check CHECK (((t9_id IS NULL) OR ((t9_version > 0) AND (t9_duration_minutes > 0)))),
    CONSTRAINT combo_check1 CHECK (((t9_id IS NULL) OR ((t9_price >= (0)::numeric) AND (t9_deposit_required >= (0)::numeric) AND (t9_overtime_hourly_price >= (0)::numeric)))),
    CONSTRAINT combo_check2 CHECK (((t9_id IS NULL) OR ((t9_valid_to IS NULL) OR (t9_valid_to > t9_valid_from)))),
    CONSTRAINT combo_day_group_check CHECK (((t9_id IS NULL) OR ((t9_day_group)::text = ANY (ARRAY[('ALL'::character varying)::text, ('MON_THU'::character varying)::text, ('FRI_SUN'::character varying)::text, ('WEEKDAY'::character varying)::text, ('WEEKEND'::character varying)::text])))),
    CONSTRAINT combo_guest_range_check CHECK (((t9_id IS NULL) OR ((t9_min_guests > 0) AND ((t9_max_guests IS NULL) OR (t9_max_guests >= t9_min_guests))))),
    CONSTRAINT combo_item_quantity_check CHECK (((t10_id IS NULL) OR (t10_quantity > (0)::numeric))),
    CONSTRAINT combo_item_required_fields CHECK (((t10_id IS NULL) OR ((t10_combo_id IS NOT NULL) AND (t10_menu_item_id IS NOT NULL) AND (t10_quantity IS NOT NULL) AND (t10_created_at IS NOT NULL) AND (t10_menu_item_code IS NOT NULL) AND (t10_menu_item_name IS NOT NULL) AND (t10_menu_item_category IS NOT NULL)))),
    CONSTRAINT combo_item_typed_fields CHECK (((t10_id IS NOT NULL) OR (num_nonnulls(t10_combo_id, t10_menu_item_id, t10_quantity, t10_created_at, t10_menu_item_code, t10_menu_item_name, t10_menu_item_category) = 0))),
    CONSTRAINT combo_mode_check CHECK (((t9_id IS NULL) OR ((t9_mode)::text = ANY (ARRAY[('CINEMA'::character varying)::text, ('MUSIC_BOX'::character varying)::text])))),
    CONSTRAINT combo_required_fields CHECK (((t9_id IS NULL) OR ((t9_code IS NOT NULL) AND (t9_version IS NOT NULL) AND (t9_room_type_id IS NOT NULL) AND (t9_name IS NOT NULL) AND (t9_duration_minutes IS NOT NULL) AND (t9_price IS NOT NULL) AND (t9_deposit_required IS NOT NULL) AND (t9_overtime_hourly_price IS NOT NULL) AND (t9_valid_from IS NOT NULL) AND (t9_active IS NOT NULL) AND (t9_created_at IS NOT NULL) AND (t9_mode IS NOT NULL) AND (t9_day_group IS NOT NULL) AND (t9_minute_from IS NOT NULL) AND (t9_minute_to IS NOT NULL) AND (t9_min_guests IS NOT NULL) AND (t9_included_description IS NOT NULL) AND (t9_priority IS NOT NULL) AND (t9_included_fnb_quantity IS NOT NULL) AND (t9_included_food_quantity IS NOT NULL)))),
    CONSTRAINT combo_schedule_check CHECK (((t9_id IS NULL) OR ((t9_minute_from >= 0) AND (t9_minute_from <= 1439) AND ((t9_minute_to >= 1) AND (t9_minute_to <= 1440)) AND (t9_minute_from <> t9_minute_to)))),
    CONSTRAINT combo_typed_fields CHECK (((t9_id IS NOT NULL) OR (num_nonnulls(t9_code, t9_version, t9_room_type_id, t9_name, t9_duration_minutes, t9_price, t9_deposit_required, t9_overtime_hourly_price, t9_valid_from, t9_valid_to, t9_active, t9_created_at, t9_mode, t9_branch_id, t9_day_group, t9_minute_from, t9_minute_to, t9_min_guests, t9_max_guests, t9_included_description, t9_priority, t9_included_fnb_quantity, t9_included_food_quantity) = 0))),
    CONSTRAINT operating_policy_amount_check CHECK (((t12_id IS NULL) OR (t12_amount >= (0)::numeric))),
    CONSTRAINT operating_policy_policy_key_check CHECK (((t12_id IS NULL) OR ((t12_policy_key)::text = ANY (ARRAY[('NIGHT_SHIFT_PREMIUM'::character varying)::text, ('PAYMENT_APPROVAL_LIMIT'::character varying)::text, ('ATTENDANCE_REWARD'::character varying)::text])))),
    CONSTRAINT operating_policy_required_fields CHECK (((t12_id IS NULL) OR ((t12_policy_key IS NOT NULL) AND (t12_amount IS NOT NULL) AND (t12_effective_from IS NOT NULL) AND (t12_changed_at IS NOT NULL) AND (t12_reason IS NOT NULL)))),
    CONSTRAINT operating_policy_threshold_hours_check CHECK (((t12_id IS NULL) OR
CASE
    WHEN ((t12_policy_key)::text = 'ATTENDANCE_REWARD'::text) THEN ((t12_threshold_hours IS NOT NULL) AND ((t12_threshold_hours >= 1) AND (t12_threshold_hours <= 744)))
    ELSE (t12_threshold_hours IS NULL)
END)),
    CONSTRAINT operating_policy_typed_fields CHECK (((t12_id IS NOT NULL) OR (num_nonnulls(t12_policy_key, t12_amount, t12_effective_from, t12_changed_by, t12_changed_at, t12_reason, t12_threshold_hours) = 0))),
    CONSTRAINT permission_required_fields CHECK (((t3_id IS NULL) OR ((t3_code IS NOT NULL) AND (t3_name IS NOT NULL) AND (t3_created_at IS NOT NULL)))),
    CONSTRAINT permission_typed_fields CHECK (((t3_id IS NOT NULL) OR (num_nonnulls(t3_code, t3_name, t3_created_at) = 0))),
    CONSTRAINT price_rule_check CHECK (((t8_id IS NULL) OR ((t8_valid_to IS NULL) OR (t8_valid_to > t8_valid_from)))),
    CONSTRAINT price_rule_check1 CHECK (((t8_id IS NULL) OR ((t8_minute_from >= 0) AND (t8_minute_to <= 1440) AND (t8_minute_to > t8_minute_from)))),
    CONSTRAINT price_rule_check2 CHECK (((t8_id IS NULL) OR ((t8_hourly_price >= (0)::numeric) AND (t8_overtime_hourly_price >= (0)::numeric) AND (t8_billing_step_minutes > 0)))),
    CONSTRAINT price_rule_check3 CHECK (((t8_id IS NULL) OR (((t8_day_kind)::text = 'SPECIFIC'::text) = (t8_specific_date IS NOT NULL)))),
    CONSTRAINT price_rule_day_kind_check CHECK (((t8_id IS NULL) OR ((t8_day_kind)::text = ANY (ARRAY[('ALL'::character varying)::text, ('WEEKDAY'::character varying)::text, ('WEEKEND'::character varying)::text, ('HOLIDAY'::character varying)::text, ('SPECIFIC'::character varying)::text])))),
    CONSTRAINT price_rule_required_fields CHECK (((t8_id IS NULL) OR ((t8_room_type_id IS NOT NULL) AND (t8_name IS NOT NULL) AND (t8_valid_from IS NOT NULL) AND (t8_day_kind IS NOT NULL) AND (t8_minute_from IS NOT NULL) AND (t8_minute_to IS NOT NULL) AND (t8_hourly_price IS NOT NULL) AND (t8_overtime_hourly_price IS NOT NULL) AND (t8_billing_step_minutes IS NOT NULL) AND (t8_priority IS NOT NULL) AND (t8_active IS NOT NULL) AND (t8_created_at IS NOT NULL) AND (t8_code IS NOT NULL) AND (t8_version IS NOT NULL) AND (t8_weekdays IS NOT NULL)))),
    CONSTRAINT price_rule_typed_fields CHECK (((t8_id IS NOT NULL) OR (num_nonnulls(t8_room_type_id, t8_branch_id, t8_name, t8_valid_from, t8_valid_to, t8_day_kind, t8_specific_date, t8_minute_from, t8_minute_to, t8_hourly_price, t8_overtime_hourly_price, t8_billing_step_minutes, t8_priority, t8_active, t8_created_at, t8_code, t8_version, t8_weekdays) = 0))),
    CONSTRAINT price_rule_version_check CHECK (((t8_id IS NULL) OR (t8_version > 0))),
    CONSTRAINT price_rule_weekdays_check CHECK (((t8_id IS NULL) OR ((cardinality(t8_weekdays) >= 1) AND (cardinality(t8_weekdays) <= 7)))),
    CONSTRAINT role_code_check CHECK (((t2_id IS NULL) OR ((t2_code)::text = ANY (ARRAY[('HEAD_OFFICE_MANAGER'::character varying)::text, ('BRANCH_MANAGER'::character varying)::text, ('RECEPTIONIST'::character varying)::text, ('ACCOUNTANT'::character varying)::text])))),
    CONSTRAINT role_permission_required_fields CHECK (((t4_id IS NULL) OR ((t4_role_id IS NOT NULL) AND (t4_permission_id IS NOT NULL) AND (t4_scope IS NOT NULL) AND (t4_created_at IS NOT NULL)))),
    CONSTRAINT role_permission_scope_check CHECK (((t4_id IS NULL) OR ((t4_scope)::text = ANY (ARRAY[('CHAIN'::character varying)::text, ('BRANCH'::character varying)::text, ('SELF'::character varying)::text])))),
    CONSTRAINT role_permission_typed_fields CHECK (((t4_id IS NOT NULL) OR (num_nonnulls(t4_role_id, t4_permission_id, t4_scope, t4_created_at) = 0))),
    CONSTRAINT role_required_fields CHECK (((t2_id IS NULL) OR ((t2_code IS NOT NULL) AND (t2_name IS NOT NULL) AND (t2_created_at IS NOT NULL)))),
    CONSTRAINT role_typed_fields CHECK (((t2_id IS NOT NULL) OR (num_nonnulls(t2_code, t2_name, t2_created_at) = 0))),
    CONSTRAINT room_operating_status_history_new_status_check CHECK (((t11_id IS NULL) OR ((t11_new_status)::text = ANY (ARRAY[('AVAILABLE'::character varying)::text, ('CLEANING'::character varying)::text, ('UNDER_MAINTENANCE'::character varying)::text, ('INACTIVE'::character varying)::text])))),
    CONSTRAINT room_operating_status_history_previous_status_check CHECK (((t11_id IS NULL) OR ((t11_previous_status)::text = ANY (ARRAY[('AVAILABLE'::character varying)::text, ('CLEANING'::character varying)::text, ('UNDER_MAINTENANCE'::character varying)::text, ('INACTIVE'::character varying)::text])))),
    CONSTRAINT room_operating_status_history_required_fields CHECK (((t11_id IS NULL) OR ((t11_room_id IS NOT NULL) AND (t11_branch_id IS NOT NULL) AND (t11_previous_status IS NOT NULL) AND (t11_new_status IS NOT NULL) AND (t11_reason IS NOT NULL) AND (t11_changed_by IS NOT NULL) AND (t11_changed_at IS NOT NULL)))),
    CONSTRAINT room_operating_status_history_typed_fields CHECK (((t11_id IS NOT NULL) OR (num_nonnulls(t11_room_id, t11_branch_id, t11_previous_status, t11_new_status, t11_reason, t11_expected_ready_at, t11_changed_by, t11_changed_at) = 0))),
    CONSTRAINT room_type_capacity_check CHECK (((t7_id IS NULL) OR (t7_capacity > 0))),
    CONSTRAINT room_type_mode_check CHECK (((t7_id IS NULL) OR ((t7_mode)::text = ANY (ARRAY[('CINEMA'::character varying)::text, ('MUSIC_BOX'::character varying)::text])))),
    CONSTRAINT room_type_required_fields CHECK (((t7_id IS NULL) OR ((t7_code IS NOT NULL) AND (t7_name IS NOT NULL) AND (t7_mode IS NOT NULL) AND (t7_capacity IS NOT NULL) AND (t7_active IS NOT NULL) AND (t7_created_at IS NOT NULL)))),
    CONSTRAINT room_type_typed_fields CHECK (((t7_id IS NOT NULL) OR (num_nonnulls(t7_code, t7_name, t7_mode, t7_capacity, t7_description, t7_active, t7_created_at) = 0)))
);


--
-- Name: workforce_records; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.workforce_records (
    t1_id uuid,
    t1_code character varying(60),
    t1_start_minute integer,
    t1_end_minute integer,
    t1_created_at timestamp with time zone,
    t2_period_id uuid,
    t2_employee_id uuid,
    t2_closed_by uuid,
    t2_closed_at timestamp with time zone,
    t2_source_snapshot jsonb,
    t3_branch_id uuid,
    t3_employee_id uuid,
    t3_effective_from date,
    t3_hourly_rate numeric(15,0),
    t4_effective_from date,
    t4_normal_multiplier numeric(10,4),
    t4_rest_multiplier numeric(10,4),
    t4_holiday_multiplier numeric(10,4),
    t4_night_rate numeric(10,4),
    t4_changed_by uuid,
    t4_created_at timestamp with time zone,
    t5_year integer,
    t5_confirmed_by uuid,
    t5_confirmed_at timestamp with time zone,
    t6_work_date date,
    t6_day_kind character varying(10),
    t6_description character varying(500),
    t6_changed_by uuid,
    t7_period_id uuid,
    t7_employee_id uuid,
    t7_branch_id uuid,
    t7_minutes bigint,
    t7_wage numeric(18,0),
    t7_bonus numeric(18,0),
    t7_penalty numeric(18,0),
    t7_reason text,
    t7_source_snapshot jsonb,
    t7_submitted_by uuid,
    t7_submitted_at timestamp with time zone,
    t8_id uuid,
    t8_period_id uuid,
    t8_employee_id uuid,
    t8_gross_amount numeric(18,0),
    t8_deduction_amount numeric(18,0),
    t8_net_amount numeric(18,0),
    t8_bank_name_snapshot character varying(200),
    t8_bank_account_snapshot character varying(60),
    t8_bank_holder_snapshot character varying(200),
    t8_created_at timestamp with time zone,
    t8_submitted_branch_id uuid,
    t9_id uuid,
    t9_payroll_entry_id uuid,
    t9_branch_id uuid,
    t9_attendance_id uuid,
    t9_pay_rate_id uuid,
    t9_kind character varying(25),
    t9_minutes integer,
    t9_hourly_rate_snapshot numeric(18,0),
    t9_multiplier numeric(18,4),
    t9_amount numeric(18,0),
    t9_calculation_snapshot jsonb,
    t9_reason text,
    t9_created_at timestamp with time zone,
    t10_id uuid,
    t10_employee_id uuid,
    t10_period_id uuid,
    t10_branch_id uuid,
    t10_amount numeric(18,0),
    t10_status character varying(20),
    t10_paid_at timestamp with time zone,
    t10_processed_by uuid,
    t10_external_reference character varying(200),
    t10_idempotency_key character varying(100),
    t10_created_at timestamp with time zone,
    t11_id uuid,
    t11_advance_id uuid,
    t11_payroll_entry_id uuid,
    t11_amount numeric(18,0),
    t11_created_at timestamp with time zone,
    t12_id uuid,
    t12_payroll_entry_id uuid,
    t12_amount numeric(18,0),
    t12_status character varying(20),
    t12_paid_at timestamp with time zone,
    t12_external_reference character varying(200),
    t12_failure_reason text,
    t12_processed_by uuid,
    t12_idempotency_key character varying(100),
    t12_created_at timestamp with time zone,
    t12_batch_id uuid,
    t13_payment_id uuid,
    t13_object_key text,
    t13_original_name character varying(200),
    t13_mime_type character varying(100),
    t13_byte_size bigint,
    t13_sha256 character varying(64),
    t13_created_at timestamp with time zone,
    t14_id uuid,
    t14_payroll_period_id uuid,
    t14_branch_id uuid,
    t14_payment_date date,
    t14_bank_name character varying(200),
    t14_external_reference character varying(200),
    t14_created_by uuid,
    t14_created_at timestamp with time zone,
    t15_batch_id uuid,
    t15_object_key text,
    t15_original_name character varying(200),
    t15_mime_type character varying(100),
    t15_byte_size bigint,
    t15_sha256 character varying(64),
    t15_created_at timestamp with time zone,
    CONSTRAINT advance_application_amount_check CHECK (((t11_id IS NULL) OR (t11_amount > (0)::numeric))),
    CONSTRAINT advance_application_required_fields CHECK (((t11_id IS NULL) OR ((t11_advance_id IS NOT NULL) AND (t11_payroll_entry_id IS NOT NULL) AND (t11_amount IS NOT NULL) AND (t11_created_at IS NOT NULL)))),
    CONSTRAINT advance_application_typed_fields CHECK (((t11_id IS NOT NULL) OR (num_nonnulls(t11_advance_id, t11_payroll_entry_id, t11_amount, t11_created_at) = 0))),
    CONSTRAINT branch_employee_pay_rate_hourly_rate_check CHECK (((t3_branch_id IS NULL) OR (t3_hourly_rate > (0)::numeric))),
    CONSTRAINT branch_employee_pay_rate_required_fields CHECK (((t3_branch_id IS NULL) OR ((t3_employee_id IS NOT NULL) AND (t3_effective_from IS NOT NULL) AND (t3_hourly_rate IS NOT NULL)))),
    CONSTRAINT branch_employee_pay_rate_typed_fields CHECK (((t3_branch_id IS NOT NULL) OR (num_nonnulls(t3_employee_id, t3_effective_from, t3_hourly_rate) = 0))),
    CONSTRAINT branch_payroll_submission_bonus_check CHECK (((t7_period_id IS NULL) OR (t7_bonus >= (0)::numeric))),
    CONSTRAINT branch_payroll_submission_minutes_check CHECK (((t7_period_id IS NULL) OR (t7_minutes >= 0))),
    CONSTRAINT branch_payroll_submission_penalty_check CHECK (((t7_period_id IS NULL) OR (t7_penalty >= (0)::numeric))),
    CONSTRAINT branch_payroll_submission_required_fields CHECK (((t7_period_id IS NULL) OR ((t7_employee_id IS NOT NULL) AND (t7_branch_id IS NOT NULL) AND (t7_minutes IS NOT NULL) AND (t7_wage IS NOT NULL) AND (t7_bonus IS NOT NULL) AND (t7_penalty IS NOT NULL) AND (t7_reason IS NOT NULL) AND (t7_source_snapshot IS NOT NULL) AND (t7_submitted_by IS NOT NULL) AND (t7_submitted_at IS NOT NULL)))),
    CONSTRAINT branch_payroll_submission_typed_fields CHECK (((t7_period_id IS NOT NULL) OR (num_nonnulls(t7_employee_id, t7_branch_id, t7_minutes, t7_wage, t7_bonus, t7_penalty, t7_reason, t7_source_snapshot, t7_submitted_by, t7_submitted_at) = 0))),
    CONSTRAINT branch_payroll_submission_wage_check CHECK (((t7_period_id IS NULL) OR (t7_wage >= (0)::numeric))),
    CONSTRAINT employee_attendance_closing_required_fields CHECK (((t2_period_id IS NULL) OR ((t2_employee_id IS NOT NULL) AND (t2_closed_by IS NOT NULL) AND (t2_closed_at IS NOT NULL) AND (t2_source_snapshot IS NOT NULL)))),
    CONSTRAINT employee_attendance_closing_typed_fields CHECK (((t2_period_id IS NOT NULL) OR (num_nonnulls(t2_employee_id, t2_closed_by, t2_closed_at, t2_source_snapshot) = 0))),
    CONSTRAINT payroll_calendar_day_kind_check CHECK (((t6_work_date IS NULL) OR ((t6_day_kind)::text = ANY (ARRAY[('HOLIDAY'::character varying)::text, ('REST'::character varying)::text, ('NORMAL'::character varying)::text])))),
    CONSTRAINT payroll_calendar_required_fields CHECK (((t6_work_date IS NULL) OR ((t6_day_kind IS NOT NULL) AND (t6_description IS NOT NULL) AND (t6_changed_by IS NOT NULL)))),
    CONSTRAINT payroll_calendar_typed_fields CHECK (((t6_work_date IS NOT NULL) OR (num_nonnulls(t6_day_kind, t6_description, t6_changed_by) = 0))),
    CONSTRAINT payroll_calendar_year_required_fields CHECK (((t5_year IS NULL) OR ((t5_confirmed_by IS NOT NULL) AND (t5_confirmed_at IS NOT NULL)))),
    CONSTRAINT payroll_calendar_year_typed_fields CHECK (((t5_year IS NOT NULL) OR (num_nonnulls(t5_confirmed_by, t5_confirmed_at) = 0))),
    CONSTRAINT payroll_calendar_year_year_check CHECK (((t5_year IS NULL) OR ((t5_year >= 2000) AND (t5_year <= 9998)))),
    CONSTRAINT payroll_component_check CHECK (((t9_id IS NULL) OR ((t9_minutes >= 0) AND (t9_hourly_rate_snapshot >= (0)::numeric) AND (t9_multiplier >= (0)::numeric) AND (t9_amount >= (0)::numeric)))),
    CONSTRAINT payroll_component_kind_check CHECK (((t9_id IS NULL) OR ((t9_kind)::text = ANY (ARRAY[('BASE'::character varying)::text, ('OVERTIME'::character varying)::text, ('NIGHT'::character varying)::text, ('ADDITION'::character varying)::text, ('DEDUCTION'::character varying)::text])))),
    CONSTRAINT payroll_component_required_fields CHECK (((t9_id IS NULL) OR ((t9_payroll_entry_id IS NOT NULL) AND (t9_branch_id IS NOT NULL) AND (t9_kind IS NOT NULL) AND (t9_minutes IS NOT NULL) AND (t9_hourly_rate_snapshot IS NOT NULL) AND (t9_multiplier IS NOT NULL) AND (t9_amount IS NOT NULL) AND (t9_calculation_snapshot IS NOT NULL) AND (t9_reason IS NOT NULL) AND (t9_created_at IS NOT NULL)))),
    CONSTRAINT payroll_component_typed_fields CHECK (((t9_id IS NOT NULL) OR (num_nonnulls(t9_payroll_entry_id, t9_branch_id, t9_attendance_id, t9_pay_rate_id, t9_kind, t9_minutes, t9_hourly_rate_snapshot, t9_multiplier, t9_amount, t9_calculation_snapshot, t9_reason, t9_created_at) = 0))),
    CONSTRAINT payroll_entry_check CHECK (((t8_id IS NULL) OR ((t8_gross_amount >= (0)::numeric) AND (t8_deduction_amount >= (0)::numeric)))),
    CONSTRAINT payroll_entry_check1 CHECK (((t8_id IS NULL) OR ((t8_net_amount = (t8_gross_amount - t8_deduction_amount)) AND (t8_net_amount >= (0)::numeric)))),
    CONSTRAINT payroll_entry_required_fields CHECK (((t8_id IS NULL) OR ((t8_period_id IS NOT NULL) AND (t8_employee_id IS NOT NULL) AND (t8_gross_amount IS NOT NULL) AND (t8_deduction_amount IS NOT NULL) AND (t8_net_amount IS NOT NULL) AND (t8_created_at IS NOT NULL)))),
    CONSTRAINT payroll_entry_typed_fields CHECK (((t8_id IS NOT NULL) OR (num_nonnulls(t8_period_id, t8_employee_id, t8_gross_amount, t8_deduction_amount, t8_net_amount, t8_bank_name_snapshot, t8_bank_account_snapshot, t8_bank_holder_snapshot, t8_created_at, t8_submitted_branch_id) = 0))),
    CONSTRAINT payroll_setting_holiday_multiplier_check CHECK (((t4_effective_from IS NULL) OR (t4_holiday_multiplier >= (0)::numeric))),
    CONSTRAINT payroll_setting_night_rate_check CHECK (((t4_effective_from IS NULL) OR (t4_night_rate >= (0)::numeric))),
    CONSTRAINT payroll_setting_normal_multiplier_check CHECK (((t4_effective_from IS NULL) OR (t4_normal_multiplier >= (0)::numeric))),
    CONSTRAINT payroll_setting_required_fields CHECK (((t4_effective_from IS NULL) OR ((t4_normal_multiplier IS NOT NULL) AND (t4_rest_multiplier IS NOT NULL) AND (t4_holiday_multiplier IS NOT NULL) AND (t4_night_rate IS NOT NULL) AND (t4_changed_by IS NOT NULL) AND (t4_created_at IS NOT NULL)))),
    CONSTRAINT payroll_setting_rest_multiplier_check CHECK (((t4_effective_from IS NULL) OR (t4_rest_multiplier >= (0)::numeric))),
    CONSTRAINT payroll_setting_typed_fields CHECK (((t4_effective_from IS NOT NULL) OR (num_nonnulls(t4_normal_multiplier, t4_rest_multiplier, t4_holiday_multiplier, t4_night_rate, t4_changed_by, t4_created_at) = 0))),
    CONSTRAINT salary_advance_amount_check CHECK (((t10_id IS NULL) OR (t10_amount > (0)::numeric))),
    CONSTRAINT salary_advance_check CHECK (((t10_id IS NULL) OR (((t10_status)::text <> 'PAID'::text) OR (t10_paid_at IS NOT NULL)))),
    CONSTRAINT salary_advance_required_fields CHECK (((t10_id IS NULL) OR ((t10_employee_id IS NOT NULL) AND (t10_period_id IS NOT NULL) AND (t10_branch_id IS NOT NULL) AND (t10_amount IS NOT NULL) AND (t10_status IS NOT NULL) AND (t10_processed_by IS NOT NULL) AND (t10_idempotency_key IS NOT NULL) AND (t10_created_at IS NOT NULL)))),
    CONSTRAINT salary_advance_status_check CHECK (((t10_id IS NULL) OR ((t10_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('PAID'::character varying)::text, ('FAILED'::character varying)::text, ('CANCELLED'::character varying)::text])))),
    CONSTRAINT salary_advance_typed_fields CHECK (((t10_id IS NOT NULL) OR (num_nonnulls(t10_employee_id, t10_period_id, t10_branch_id, t10_amount, t10_status, t10_paid_at, t10_processed_by, t10_external_reference, t10_idempotency_key, t10_created_at) = 0))),
    CONSTRAINT salary_payment_amount_check CHECK (((t12_id IS NULL) OR (t12_amount > (0)::numeric))),
    CONSTRAINT salary_payment_batch_evidence_byte_size_check CHECK (((t15_batch_id IS NULL) OR ((t15_byte_size > 0) AND (t15_byte_size <= 20000000)))),
    CONSTRAINT salary_payment_batch_evidence_required_fields CHECK (((t15_batch_id IS NULL) OR ((t15_object_key IS NOT NULL) AND (t15_original_name IS NOT NULL) AND (t15_mime_type IS NOT NULL) AND (t15_byte_size IS NOT NULL) AND (t15_sha256 IS NOT NULL) AND (t15_created_at IS NOT NULL)))),
    CONSTRAINT salary_payment_batch_evidence_typed_fields CHECK (((t15_batch_id IS NOT NULL) OR (num_nonnulls(t15_object_key, t15_original_name, t15_mime_type, t15_byte_size, t15_sha256, t15_created_at) = 0))),
    CONSTRAINT salary_payment_batch_required_fields CHECK (((t14_id IS NULL) OR ((t14_payroll_period_id IS NOT NULL) AND (t14_branch_id IS NOT NULL) AND (t14_payment_date IS NOT NULL) AND (t14_created_by IS NOT NULL) AND (t14_created_at IS NOT NULL)))),
    CONSTRAINT salary_payment_batch_typed_fields CHECK (((t14_id IS NOT NULL) OR (num_nonnulls(t14_payroll_period_id, t14_branch_id, t14_payment_date, t14_bank_name, t14_external_reference, t14_created_by, t14_created_at) = 0))),
    CONSTRAINT salary_payment_check CHECK (((t12_id IS NULL) OR (((t12_status)::text <> 'PAID'::text) OR (t12_paid_at IS NOT NULL)))),
    CONSTRAINT salary_payment_evidence_byte_size_check CHECK (((t13_payment_id IS NULL) OR ((t13_byte_size > 0) AND (t13_byte_size <= 20000000)))),
    CONSTRAINT salary_payment_evidence_required_fields CHECK (((t13_payment_id IS NULL) OR ((t13_object_key IS NOT NULL) AND (t13_original_name IS NOT NULL) AND (t13_mime_type IS NOT NULL) AND (t13_byte_size IS NOT NULL) AND (t13_sha256 IS NOT NULL) AND (t13_created_at IS NOT NULL)))),
    CONSTRAINT salary_payment_evidence_typed_fields CHECK (((t13_payment_id IS NOT NULL) OR (num_nonnulls(t13_object_key, t13_original_name, t13_mime_type, t13_byte_size, t13_sha256, t13_created_at) = 0))),
    CONSTRAINT salary_payment_required_fields CHECK (((t12_id IS NULL) OR ((t12_payroll_entry_id IS NOT NULL) AND (t12_amount IS NOT NULL) AND (t12_status IS NOT NULL) AND (t12_processed_by IS NOT NULL) AND (t12_idempotency_key IS NOT NULL) AND (t12_created_at IS NOT NULL)))),
    CONSTRAINT salary_payment_status_check CHECK (((t12_id IS NULL) OR ((t12_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('PAID'::character varying)::text, ('FAILED'::character varying)::text])))),
    CONSTRAINT salary_payment_typed_fields CHECK (((t12_id IS NOT NULL) OR (num_nonnulls(t12_payroll_entry_id, t12_amount, t12_status, t12_paid_at, t12_external_reference, t12_failure_reason, t12_processed_by, t12_idempotency_key, t12_created_at, t12_batch_id) = 0))),
    CONSTRAINT shift_template_check CHECK (((t1_id IS NULL) OR (((t1_start_minute = 0) AND (t1_end_minute = 420)) OR ((t1_start_minute = 420) AND (t1_end_minute = 720)) OR ((t1_start_minute = 720) AND (t1_end_minute = 1080)) OR ((t1_start_minute = 1080) AND (t1_end_minute = 1440))))),
    CONSTRAINT shift_template_required_fields CHECK (((t1_id IS NULL) OR ((t1_code IS NOT NULL) AND (t1_start_minute IS NOT NULL) AND (t1_end_minute IS NOT NULL) AND (t1_created_at IS NOT NULL)))),
    CONSTRAINT shift_template_typed_fields CHECK (((t1_id IS NOT NULL) OR (num_nonnulls(t1_code, t1_start_minute, t1_end_minute, t1_created_at) = 0))),
    CONSTRAINT workforce_records_check CHECK ((num_nonnulls(t1_id, t2_period_id, t3_branch_id, t4_effective_from, t5_year, t6_work_date, t7_period_id, t8_id, t9_id, t10_id, t11_id, t12_id, t13_payment_id, t14_id, t15_batch_id) = 1))
);


--
-- Name: advance_application; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.advance_application AS
 SELECT t11_id AS id,
    t11_advance_id AS advance_id,
    t11_payroll_entry_id AS payroll_entry_id,
    t11_amount AS amount,
    t11_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t11_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: asset_category; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.asset_category AS
 SELECT t7_id AS id,
    t7_branch_id AS branch_id,
    t7_code AS code,
    t7_name AS name,
    t7_active AS active,
    t7_created_at AS created_at,
    t7_description AS description
   FROM gcmb.inventory_records
  WHERE (t7_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: asset_incident_progress; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.asset_incident_progress AS
 SELECT t11_id AS id,
    t11_incident_id AS incident_id,
    t11_logged_by AS logged_by,
    t11_status AS status,
    t11_note AS note,
    t11_expected_completion_on AS expected_completion_on,
    t11_created_at AS created_at
   FROM gcmb.inventory_records
  WHERE (t11_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: asset_repair; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.asset_repair AS
 SELECT t12_id AS id,
    t12_incident_id AS incident_id,
    t12_vendor_name AS vendor_name,
    t12_planned_cost AS planned_cost,
    t12_actual_cost AS actual_cost,
    t12_started_at AS started_at,
    t12_finished_at AS finished_at,
    t12_outcome AS outcome,
    t12_verified_by AS verified_by,
    t12_verified_at AS verified_at,
    t12_expense_id AS expense_id,
    t12_evidence_id AS evidence_id,
    t12_created_at AS created_at,
    t12_invoice_attachment_id AS invoice_attachment_id,
    t12_transfer_attachment_id AS transfer_attachment_id,
    t12_asset_condition AS asset_condition
   FROM gcmb.inventory_records
  WHERE (t12_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: asset_transfer; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.asset_transfer AS
 SELECT t13_id AS id,
    t13_asset_id AS asset_id,
    t13_from_branch_id AS from_branch_id,
    t13_to_branch_id AS to_branch_id,
    t13_to_room_id AS to_room_id,
    t13_initiated_by AS initiated_by,
    t13_reason AS reason,
    t13_handed_over_by AS handed_over_by,
    t13_handed_over_at AS handed_over_at,
    t13_received_by AS received_by,
    t13_received_at AS received_at,
    t13_status AS status,
    t13_created_at AS created_at,
    t13_transfer_date AS transfer_date
   FROM gcmb.inventory_records
  WHERE (t13_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: attachment; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.attachment AS
 SELECT t6_id AS id,
    t6_object_key AS object_key,
    t6_original_name AS original_name,
    t6_mime_type AS mime_type,
    t6_byte_size AS byte_size,
    t6_sha256 AS sha256,
    t6_uploaded_by AS uploaded_by,
    t6_created_at AS created_at
   FROM gcmb.administration_records
  WHERE (t6_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: attendance; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.attendance (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    assignment_id uuid NOT NULL,
    period_id uuid CONSTRAINT attendance_period_id_not_null1 NOT NULL,
    actual_in timestamp with time zone,
    actual_out timestamp with time zone,
    break_minutes integer NOT NULL,
    worked_minutes integer NOT NULL,
    exception_note text,
    recorded_by uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    status character varying(20) DEFAULT 'WORKED'::character varying NOT NULL,
    version bigint DEFAULT 1 NOT NULL,
    CONSTRAINT attendance_check CHECK (((break_minutes >= 0) AND (worked_minutes >= 0))),
    CONSTRAINT attendance_check1 CHECK (((actual_out IS NULL) OR ((actual_in IS NOT NULL) AND (actual_out >= actual_in)))),
    CONSTRAINT attendance_status_valid CHECK (((status)::text = ANY (ARRAY[('WORKED'::character varying)::text, ('ABSENT'::character varying)::text])))
);


--
-- Name: TABLE attendance; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.attendance IS 'Chấm công theo phân ca; giờ thực tế độc lập giờ kế hoạch.';


--
-- Name: COLUMN attendance.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN attendance.assignment_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.assignment_id IS 'Phân ca';


--
-- Name: COLUMN attendance.period_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.period_id IS 'Tháng/cơ sở ghi công';


--
-- Name: COLUMN attendance.actual_in; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.actual_in IS 'Vào làm';


--
-- Name: COLUMN attendance.actual_out; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.actual_out IS 'Ra làm';


--
-- Name: COLUMN attendance.break_minutes; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.break_minutes IS 'Nghỉ không trả công';


--
-- Name: COLUMN attendance.worked_minutes; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.worked_minutes IS 'Phút thực làm được QLCS xác nhận';


--
-- Name: COLUMN attendance.exception_note; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.exception_note IS 'Đi muộn, về sớm, tăng ca...';


--
-- Name: COLUMN attendance.recorded_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.recorded_by IS 'QLCS';


--
-- Name: COLUMN attendance.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance.created_at IS 'Thời điểm tạo';


--
-- Name: attendance_issue; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.attendance_issue (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    attendance_id uuid NOT NULL,
    reported_by uuid NOT NULL,
    description text NOT NULL,
    status character varying(20) NOT NULL,
    resolved_by uuid,
    resolved_at timestamp with time zone,
    resolution text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT attendance_issue_status_check CHECK (((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('RESOLVED'::character varying)::text, ('REJECTED'::character varying)::text])))
);


--
-- Name: TABLE attendance_issue; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.attendance_issue IS 'Phản ánh công và kết quả giải quyết, không sửa trực tiếp công bởi lễ tân.';


--
-- Name: COLUMN attendance_issue.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN attendance_issue.attendance_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.attendance_id IS 'Bản ghi công';


--
-- Name: COLUMN attendance_issue.reported_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.reported_by IS 'Nhân viên';


--
-- Name: COLUMN attendance_issue.description; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.description IS 'Vấn đề';


--
-- Name: COLUMN attendance_issue.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.status IS 'OPEN/RESOLVED/REJECTED';


--
-- Name: COLUMN attendance_issue.resolved_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.resolved_by IS 'QLCS';


--
-- Name: COLUMN attendance_issue.resolved_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.resolved_at IS 'Giờ xử lý';


--
-- Name: COLUMN attendance_issue.resolution; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.resolution IS 'Kết quả';


--
-- Name: COLUMN attendance_issue.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_issue.created_at IS 'Thời điểm tạo';


--
-- Name: attendance_period; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.attendance_period (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    month date NOT NULL,
    status character varying(20) NOT NULL,
    closed_by uuid,
    closed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT attendance_period_check CHECK ((((status)::text <> 'CLOSED'::text) OR ((closed_by IS NOT NULL) AND (closed_at IS NOT NULL)))),
    CONSTRAINT attendance_period_month_check CHECK ((month = (date_trunc('month'::text, (month)::timestamp with time zone))::date)),
    CONSTRAINT attendance_period_status_check CHECK (((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('CLOSED'::character varying)::text])))
);


--
-- Name: TABLE attendance_period; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.attendance_period IS 'Bảng công tháng theo cơ sở, chốt sau khi giải quyết sai lệch.';


--
-- Name: COLUMN attendance_period.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_period.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN attendance_period.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_period.branch_id IS 'Cơ sở';


--
-- Name: COLUMN attendance_period.month; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_period.month IS 'Ngày đầu tháng';


--
-- Name: COLUMN attendance_period.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_period.status IS 'OPEN/CLOSED';


--
-- Name: COLUMN attendance_period.closed_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_period.closed_by IS 'QLCS';


--
-- Name: COLUMN attendance_period.closed_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_period.closed_at IS 'Chốt';


--
-- Name: COLUMN attendance_period.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.attendance_period.created_at IS 'Thời điểm tạo';


--
-- Name: audit_event; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.audit_event AS
 SELECT t13_id AS id,
    t13_actor_id AS actor_id,
    t13_branch_id AS branch_id,
    t13_action AS action,
    t13_entity_type AS entity_type,
    t13_entity_id AS entity_id,
    t13_before_data AS before_data,
    t13_after_data AS after_data,
    t13_reason AS reason,
    t13_request_id AS request_id,
    t13_created_at AS created_at
   FROM gcmb.administration_records
  WHERE (t13_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: auth_rate_limit; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.auth_rate_limit AS
 SELECT t5_bucket_key AS bucket_key,
    t5_window_start AS window_start,
    t5_attempts AS attempts
   FROM gcmb.administration_records
  WHERE (t5_bucket_key IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: auth_token; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.auth_token AS
 SELECT t14_id AS id,
    t14_user_id AS user_id,
    t14_token_hash AS token_hash,
    t14_kind AS kind,
    t14_expires_at AS expires_at,
    t14_used_at AS used_at,
    t14_revoked_at AS revoked_at,
    t14_created_at AS created_at,
    t14_code_hash AS code_hash,
    t14_failed_attempts AS failed_attempts,
    t14_selected_branch_id AS selected_branch_id
   FROM gcmb.administration_records
  WHERE (t14_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: bank_transaction; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.bank_transaction (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    account_id uuid NOT NULL,
    provider character varying(30) NOT NULL,
    external_id character varying(120) NOT NULL,
    direction character varying(10) NOT NULL,
    amount numeric(18,0) NOT NULL,
    transfer_content text NOT NULL,
    occurred_at timestamp with time zone NOT NULL,
    match_status character varying(20) NOT NULL,
    raw_payload jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    exception_reason character varying(40),
    resolution_status character varying(20) DEFAULT 'UNRESOLVED'::character varying NOT NULL,
    resolved_at timestamp with time zone,
    resolved_by uuid,
    resolution_note character varying(1000),
    CONSTRAINT bank_transaction_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT bank_transaction_direction_check CHECK (((direction)::text = ANY (ARRAY[('IN'::character varying)::text, ('OUT'::character varying)::text]))),
    CONSTRAINT bank_transaction_match_status_check CHECK (((match_status)::text = ANY (ARRAY[('UNMATCHED'::character varying)::text, ('MATCHED'::character varying)::text, ('EXCEPTION'::character varying)::text]))),
    CONSTRAINT bank_transaction_resolution_status_check CHECK (((resolution_status)::text = ANY (ARRAY[('UNRESOLVED'::character varying)::text, ('RESOLVED'::character varying)::text]))),
    CONSTRAINT sepay_exception_resolution_complete CHECK (((((resolution_status)::text = 'UNRESOLVED'::text) AND (resolved_at IS NULL) AND (resolved_by IS NULL) AND (resolution_note IS NULL)) OR (((resolution_status)::text = 'RESOLVED'::text) AND (resolved_at IS NOT NULL) AND (resolved_by IS NOT NULL) AND (resolution_note IS NOT NULL) AND (length(TRIM(BOTH FROM resolution_note)) > 0))))
);


--
-- Name: TABLE bank_transaction; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.bank_transaction IS 'Giao dịch ngân hàng nhận qua SePay; lưu giao dịch lệch/chưa khớp để đối soát.';


--
-- Name: COLUMN bank_transaction.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN bank_transaction.account_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.account_id IS 'TK nhận/chi';


--
-- Name: COLUMN bank_transaction.provider; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.provider IS 'SEPAY';


--
-- Name: COLUMN bank_transaction.external_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.external_id IS 'ID giao dịch của provider';


--
-- Name: COLUMN bank_transaction.direction; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.direction IS 'IN/OUT';


--
-- Name: COLUMN bank_transaction.amount; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.amount IS 'Số tiền thực tế';


--
-- Name: COLUMN bank_transaction.transfer_content; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.transfer_content IS 'Nội dung CK';


--
-- Name: COLUMN bank_transaction.occurred_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.occurred_at IS 'Giờ ngân hàng';


--
-- Name: COLUMN bank_transaction.match_status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.match_status IS 'UNMATCHED/MATCHED/EXCEPTION';


--
-- Name: COLUMN bank_transaction.raw_payload; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.raw_payload IS 'Payload đã loại bỏ bí mật';


--
-- Name: COLUMN bank_transaction.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.created_at IS 'Thời điểm tạo';


--
-- Name: COLUMN bank_transaction.exception_reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.exception_reason IS 'Lý do giao dịch SePay được ghi nhận ở trạng thái ngoại lệ.';


--
-- Name: COLUMN bank_transaction.resolution_status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.resolution_status IS 'Trạng thái xử lý ngoại lệ: UNRESOLVED/RESOLVED.';


--
-- Name: COLUMN bank_transaction.resolved_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.resolved_at IS 'Thời điểm kế toán đánh dấu ngoại lệ đã xử lý.';


--
-- Name: COLUMN bank_transaction.resolved_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.resolved_by IS 'Kế toán đánh dấu ngoại lệ đã xử lý.';


--
-- Name: COLUMN bank_transaction.resolution_note; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.bank_transaction.resolution_note IS 'Ghi chú xử lý ngoại lệ SePay.';


--
-- Name: booking_records; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.booking_records (
    t1_id uuid,
    t1_booking_id uuid,
    t1_actor_id uuid,
    t1_event_type character varying(60),
    t1_reason text,
    t1_details jsonb,
    t1_created_at timestamp with time zone,
    t2_id uuid,
    t2_booking_id uuid,
    t2_allocation_id uuid,
    t2_price_rule_id uuid,
    t2_started_at timestamp with time zone,
    t2_billed_from timestamp with time zone,
    t2_original_allocation_end timestamp with time zone,
    t2_reserved_until timestamp with time zone,
    t2_hourly_price numeric(18,0),
    t2_status character varying(20),
    t2_stopped_at timestamp with time zone,
    t2_billed_minutes integer,
    t2_amount numeric(18,0),
    t2_started_by uuid,
    t2_stopped_by uuid,
    t3_id uuid,
    t3_booking_id uuid,
    t3_combo_item_id uuid,
    t3_menu_item_id uuid,
    t3_item_name_snapshot character varying(200),
    t3_included_quantity numeric(18,3),
    t3_created_at timestamp with time zone,
    t4_id uuid,
    t4_booking_id uuid,
    t4_branch_id uuid,
    t4_number character varying(60),
    t4_status character varying(20),
    t4_gross_amount numeric(18,0),
    t4_discount_amount numeric(18,0),
    t4_discount_reference character varying(200),
    t4_discount_reason text,
    t4_discount_by uuid,
    t4_net_amount numeric(18,0),
    t4_issued_at timestamp with time zone,
    t4_completed_at timestamp with time zone,
    t4_created_at timestamp with time zone,
    t4_checkout_at timestamp with time zone,
    t4_inspection_note text,
    t4_issued_by uuid,
    t4_planned_cash numeric(18,0),
    t4_planned_cash_tendered numeric(18,0),
    t4_checkout_rounding_adjustment numeric(18,0),
    t5_id uuid,
    t5_bill_id uuid,
    t5_booking_charge_id uuid,
    t5_order_line_id uuid,
    t5_description character varying(200),
    t5_quantity numeric(18,3),
    t5_unit_price numeric(18,0),
    t5_amount numeric(18,0),
    t5_created_at timestamp with time zone,
    t6_id uuid,
    t6_branch_id uuid,
    t6_booking_id uuid,
    t6_bill_id uuid,
    t6_account_id uuid,
    t6_purpose character varying(20),
    t6_reference_code character varying(80),
    t6_expected_amount numeric(18,0),
    t6_expires_at timestamp with time zone,
    t6_status character varying(20),
    t6_created_at timestamp with time zone,
    t7_id uuid,
    t7_branch_id uuid,
    t7_booking_id uuid,
    t7_deposit_id uuid,
    t7_overpayment_transaction_id uuid,
    t7_kind character varying(20),
    t7_amount numeric(18,0),
    t7_reason text,
    t7_beneficiary_name character varying(200),
    t7_bank_name character varying(200),
    t7_bank_account character varying(60),
    t7_requested_by uuid,
    t7_status character varying(20),
    t7_processed_by uuid,
    t7_paid_at timestamp with time zone,
    t7_external_reference character varying(200),
    t7_evidence_id uuid,
    t7_created_at timestamp with time zone,
    t7_checkout_bill_id uuid,
    t8_payment_id uuid,
    t8_reason text,
    t8_created_at timestamp with time zone,
    t9_booking_id uuid,
    t9_buyer_name character varying(200),
    t9_tax_code character varying(30),
    t9_buyer_address character varying(2000),
    t9_contact_email character varying(254),
    t9_status character varying(30),
    t9_note character varying(2000),
    t9_delivery_result character varying(2000),
    t9_version bigint,
    t9_created_by uuid,
    t9_updated_by uuid,
    t9_created_at timestamp with time zone,
    t9_updated_at timestamp with time zone,
    t10_booking_id uuid,
    t10_user_id uuid,
    t10_read_at timestamp with time zone,
    CONSTRAINT bill_check CHECK (((t4_id IS NULL) OR ((t4_gross_amount >= (0)::numeric) AND (t4_discount_amount >= (0)::numeric) AND (t4_discount_amount <= t4_gross_amount)))),
    CONSTRAINT bill_check1 CHECK (((t4_id IS NULL) OR (t4_net_amount = (t4_gross_amount - t4_discount_amount)))),
    CONSTRAINT bill_line_check CHECK (((t5_id IS NULL) OR ((t5_quantity > (0)::numeric) AND (t5_unit_price >= (0)::numeric) AND (t5_amount >= (0)::numeric)))),
    CONSTRAINT bill_line_check1 CHECK (((t5_id IS NULL) OR (num_nonnulls(t5_booking_charge_id, t5_order_line_id) = 1))),
    CONSTRAINT bill_line_required_fields CHECK (((t5_id IS NULL) OR ((t5_bill_id IS NOT NULL) AND (t5_description IS NOT NULL) AND (t5_quantity IS NOT NULL) AND (t5_unit_price IS NOT NULL) AND (t5_amount IS NOT NULL) AND (t5_created_at IS NOT NULL)))),
    CONSTRAINT bill_line_typed_fields CHECK (((t5_id IS NOT NULL) OR (num_nonnulls(t5_bill_id, t5_booking_charge_id, t5_order_line_id, t5_description, t5_quantity, t5_unit_price, t5_amount, t5_created_at) = 0))),
    CONSTRAINT bill_planned_cash_valid CHECK (((t4_id IS NULL) OR ((t4_planned_cash >= (0)::numeric) AND (t4_planned_cash_tendered >= t4_planned_cash) AND ((t4_planned_cash > (0)::numeric) OR (t4_planned_cash_tendered = (0)::numeric))))),
    CONSTRAINT bill_required_fields CHECK (((t4_id IS NULL) OR ((t4_booking_id IS NOT NULL) AND (t4_branch_id IS NOT NULL) AND (t4_number IS NOT NULL) AND (t4_status IS NOT NULL) AND (t4_gross_amount IS NOT NULL) AND (t4_discount_amount IS NOT NULL) AND (t4_net_amount IS NOT NULL) AND (t4_created_at IS NOT NULL) AND (t4_inspection_note IS NOT NULL) AND (t4_planned_cash IS NOT NULL) AND (t4_planned_cash_tendered IS NOT NULL) AND (t4_checkout_rounding_adjustment IS NOT NULL)))),
    CONSTRAINT bill_status_check CHECK (((t4_id IS NULL) OR ((t4_status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('ISSUED'::character varying)::text, ('SETTLED'::character varying)::text, ('VOID'::character varying)::text])))),
    CONSTRAINT bill_typed_fields CHECK (((t4_id IS NOT NULL) OR (num_nonnulls(t4_booking_id, t4_branch_id, t4_number, t4_status, t4_gross_amount, t4_discount_amount, t4_discount_reference, t4_discount_reason, t4_discount_by, t4_net_amount, t4_issued_at, t4_completed_at, t4_created_at, t4_checkout_at, t4_inspection_note, t4_issued_by, t4_planned_cash, t4_planned_cash_tendered, t4_checkout_rounding_adjustment) = 0))),
    CONSTRAINT booking_combo_item_included_quantity_check CHECK (((t3_id IS NULL) OR (t3_included_quantity > (0)::numeric))),
    CONSTRAINT booking_combo_item_required_fields CHECK (((t3_id IS NULL) OR ((t3_booking_id IS NOT NULL) AND (t3_menu_item_id IS NOT NULL) AND (t3_item_name_snapshot IS NOT NULL) AND (t3_included_quantity IS NOT NULL) AND (t3_created_at IS NOT NULL)))),
    CONSTRAINT booking_combo_item_typed_fields CHECK (((t3_id IS NOT NULL) OR (num_nonnulls(t3_booking_id, t3_combo_item_id, t3_menu_item_id, t3_item_name_snapshot, t3_included_quantity, t3_created_at) = 0))),
    CONSTRAINT booking_event_required_fields CHECK (((t1_id IS NULL) OR ((t1_booking_id IS NOT NULL) AND (t1_actor_id IS NOT NULL) AND (t1_event_type IS NOT NULL) AND (t1_details IS NOT NULL) AND (t1_created_at IS NOT NULL)))),
    CONSTRAINT booking_event_typed_fields CHECK (((t1_id IS NOT NULL) OR (num_nonnulls(t1_booking_id, t1_actor_id, t1_event_type, t1_reason, t1_details, t1_created_at) = 0))),
    CONSTRAINT booking_hourly_meter_check CHECK (((t2_id IS NULL) OR ((t2_reserved_until > t2_billed_from) AND (t2_hourly_price >= (0)::numeric)))),
    CONSTRAINT booking_hourly_meter_check1 CHECK (((t2_id IS NULL) OR ((((t2_status)::text = 'RUNNING'::text) AND (t2_stopped_at IS NULL) AND (t2_billed_minutes IS NULL) AND (t2_amount IS NULL) AND (t2_stopped_by IS NULL)) OR (((t2_status)::text = 'STOPPED'::text) AND (t2_stopped_at IS NOT NULL) AND (t2_billed_minutes IS NOT NULL) AND (t2_billed_minutes >= 0) AND (t2_amount IS NOT NULL) AND (t2_amount >= (0)::numeric) AND (t2_stopped_by IS NOT NULL))))),
    CONSTRAINT booking_hourly_meter_required_fields CHECK (((t2_id IS NULL) OR ((t2_booking_id IS NOT NULL) AND (t2_allocation_id IS NOT NULL) AND (t2_price_rule_id IS NOT NULL) AND (t2_started_at IS NOT NULL) AND (t2_billed_from IS NOT NULL) AND (t2_original_allocation_end IS NOT NULL) AND (t2_reserved_until IS NOT NULL) AND (t2_hourly_price IS NOT NULL) AND (t2_status IS NOT NULL) AND (t2_started_by IS NOT NULL)))),
    CONSTRAINT booking_hourly_meter_status_check CHECK (((t2_id IS NULL) OR ((t2_status)::text = ANY (ARRAY[('RUNNING'::character varying)::text, ('STOPPED'::character varying)::text])))),
    CONSTRAINT booking_hourly_meter_typed_fields CHECK (((t2_id IS NOT NULL) OR (num_nonnulls(t2_booking_id, t2_allocation_id, t2_price_rule_id, t2_started_at, t2_billed_from, t2_original_allocation_end, t2_reserved_until, t2_hourly_price, t2_status, t2_stopped_at, t2_billed_minutes, t2_amount, t2_started_by, t2_stopped_by) = 0))),
    CONSTRAINT booking_records_check CHECK ((num_nonnulls(t1_id, t2_id, t3_id, t4_id, t5_id, t6_id, t7_id, t8_payment_id, t9_booking_id, t10_booking_id) = 1)),
    CONSTRAINT checkout_cash_reclassification_required_fields CHECK (((t8_payment_id IS NULL) OR ((t8_reason IS NOT NULL) AND (t8_created_at IS NOT NULL)))),
    CONSTRAINT checkout_cash_reclassification_typed_fields CHECK (((t8_payment_id IS NOT NULL) OR (num_nonnulls(t8_reason, t8_created_at) = 0))),
    CONSTRAINT payment_request_check CHECK (((t6_id IS NULL) OR ((t6_expected_amount > (0)::numeric) AND (t6_expires_at > t6_created_at)))),
    CONSTRAINT payment_request_check1 CHECK (((t6_id IS NULL) OR ((((t6_purpose)::text = 'DEPOSIT'::text) AND (t6_bill_id IS NULL)) OR (((t6_purpose)::text = 'BILL'::text) AND (t6_bill_id IS NOT NULL))))),
    CONSTRAINT payment_request_required_fields CHECK (((t6_id IS NULL) OR ((t6_branch_id IS NOT NULL) AND (t6_booking_id IS NOT NULL) AND (t6_account_id IS NOT NULL) AND (t6_purpose IS NOT NULL) AND (t6_reference_code IS NOT NULL) AND (t6_expected_amount IS NOT NULL) AND (t6_expires_at IS NOT NULL) AND (t6_status IS NOT NULL) AND (t6_created_at IS NOT NULL)))),
    CONSTRAINT payment_request_status_check CHECK (((t6_id IS NULL) OR ((t6_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('SETTLED'::character varying)::text, ('EXPIRED'::character varying)::text, ('CANCELLED'::character varying)::text])))),
    CONSTRAINT payment_request_typed_fields CHECK (((t6_id IS NOT NULL) OR (num_nonnulls(t6_branch_id, t6_booking_id, t6_bill_id, t6_account_id, t6_purpose, t6_reference_code, t6_expected_amount, t6_expires_at, t6_status, t6_created_at) = 0))),
    CONSTRAINT refund_request_amount_check CHECK (((t7_id IS NULL) OR (t7_amount > (0)::numeric))),
    CONSTRAINT refund_request_check CHECK (((t7_id IS NULL) OR ((((t7_kind)::text = 'DEPOSIT'::text) AND (t7_deposit_id IS NOT NULL) AND (t7_overpayment_transaction_id IS NULL)) OR (((t7_kind)::text = 'OVERPAYMENT'::text) AND (t7_deposit_id IS NULL) AND (t7_overpayment_transaction_id IS NOT NULL))))),
    CONSTRAINT refund_request_check1 CHECK (((t7_id IS NULL) OR (((t7_status)::text <> 'PAID'::text) OR ((t7_paid_at IS NOT NULL) AND (t7_processed_by IS NOT NULL))))),
    CONSTRAINT refund_request_checkout_deposit_check CHECK (((t7_id IS NULL) OR ((t7_checkout_bill_id IS NULL) OR ((t7_kind)::text = 'DEPOSIT'::text)))),
    CONSTRAINT refund_request_required_fields CHECK (((t7_id IS NULL) OR ((t7_branch_id IS NOT NULL) AND (t7_booking_id IS NOT NULL) AND (t7_kind IS NOT NULL) AND (t7_amount IS NOT NULL) AND (t7_reason IS NOT NULL) AND (t7_beneficiary_name IS NOT NULL) AND (t7_bank_name IS NOT NULL) AND (t7_bank_account IS NOT NULL) AND (t7_requested_by IS NOT NULL) AND (t7_status IS NOT NULL) AND (t7_created_at IS NOT NULL)))),
    CONSTRAINT refund_request_status_check CHECK (((t7_id IS NULL) OR ((t7_status)::text = ANY (ARRAY[('REQUESTED'::character varying)::text, ('APPROVED'::character varying)::text, ('PROCESSING'::character varying)::text, ('PAID'::character varying)::text, ('REJECTED'::character varying)::text, ('FAILED'::character varying)::text])))),
    CONSTRAINT refund_request_typed_fields CHECK (((t7_id IS NOT NULL) OR (num_nonnulls(t7_branch_id, t7_booking_id, t7_deposit_id, t7_overpayment_transaction_id, t7_kind, t7_amount, t7_reason, t7_beneficiary_name, t7_bank_name, t7_bank_account, t7_requested_by, t7_status, t7_processed_by, t7_paid_at, t7_external_reference, t7_evidence_id, t7_created_at, t7_checkout_bill_id) = 0))),
    CONSTRAINT tax_invoice_read_required_fields CHECK (((t10_booking_id IS NULL) OR ((t10_user_id IS NOT NULL) AND (t10_read_at IS NOT NULL)))),
    CONSTRAINT tax_invoice_read_typed_fields CHECK (((t10_booking_id IS NOT NULL) OR (num_nonnulls(t10_user_id, t10_read_at) = 0))),
    CONSTRAINT tax_invoice_request_required_fields CHECK (((t9_booking_id IS NULL) OR ((t9_buyer_name IS NOT NULL) AND (t9_status IS NOT NULL) AND (t9_note IS NOT NULL) AND (t9_delivery_result IS NOT NULL) AND (t9_version IS NOT NULL) AND (t9_created_by IS NOT NULL) AND (t9_updated_by IS NOT NULL) AND (t9_created_at IS NOT NULL) AND (t9_updated_at IS NOT NULL)))),
    CONSTRAINT tax_invoice_request_status_check CHECK (((t9_booking_id IS NULL) OR ((t9_status)::text = ANY (ARRAY[('REQUESTED'::character varying)::text, ('PREPARING'::character varying)::text, ('ISSUED'::character varying)::text, ('DELIVERED'::character varying)::text, ('DELIVERY_FAILED'::character varying)::text])))),
    CONSTRAINT tax_invoice_request_typed_fields CHECK (((t9_booking_id IS NOT NULL) OR (num_nonnulls(t9_buyer_name, t9_tax_code, t9_buyer_address, t9_contact_email, t9_status, t9_note, t9_delivery_result, t9_version, t9_created_by, t9_updated_by, t9_created_at, t9_updated_at) = 0)))
);


--
-- Name: bill; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.bill AS
 SELECT t4_id AS id,
    t4_booking_id AS booking_id,
    t4_branch_id AS branch_id,
    t4_number AS number,
    t4_status AS status,
    t4_gross_amount AS gross_amount,
    t4_discount_amount AS discount_amount,
    t4_discount_reference AS discount_reference,
    t4_discount_reason AS discount_reason,
    t4_discount_by AS discount_by,
    t4_net_amount AS net_amount,
    t4_issued_at AS issued_at,
    t4_completed_at AS completed_at,
    t4_created_at AS created_at,
    t4_checkout_at AS checkout_at,
    t4_inspection_note AS inspection_note,
    t4_issued_by AS issued_by,
    t4_planned_cash AS planned_cash,
    t4_planned_cash_tendered AS planned_cash_tendered,
    t4_checkout_rounding_adjustment AS checkout_rounding_adjustment
   FROM gcmb.booking_records
  WHERE (t4_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: bill_line; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.bill_line AS
 SELECT t5_id AS id,
    t5_bill_id AS bill_id,
    t5_booking_charge_id AS booking_charge_id,
    t5_order_line_id AS order_line_id,
    t5_description AS description,
    t5_quantity AS quantity,
    t5_unit_price AS unit_price,
    t5_amount AS amount,
    t5_created_at AS created_at
   FROM gcmb.booking_records
  WHERE (t5_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: booking; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.booking (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    code character varying(60) NOT NULL,
    contact_name character varying(200) NOT NULL,
    contact_phone character varying(30),
    channel character varying(20) NOT NULL,
    planned_start timestamp with time zone NOT NULL,
    planned_end timestamp with time zone NOT NULL,
    actual_checkin timestamp with time zone,
    actual_checkout timestamp with time zone,
    status character varying(20) NOT NULL,
    cancelled_at timestamp with time zone,
    cancellation_reason text,
    refund_cutoff_minutes integer NOT NULL,
    created_by uuid NOT NULL,
    note text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    guest_count integer DEFAULT 1 NOT NULL,
    combo_included_drink_quantity integer DEFAULT 0 NOT NULL,
    combo_included_food_quantity integer DEFAULT 0 NOT NULL,
    room_type_id uuid,
    CONSTRAINT booking_check CHECK ((planned_end > planned_start)),
    CONSTRAINT booking_check1 CHECK (((actual_checkout IS NULL) OR ((actual_checkin IS NOT NULL) AND (actual_checkout >= actual_checkin)))),
    CONSTRAINT booking_guest_count_check CHECK ((guest_count > 0)),
    CONSTRAINT booking_refund_cutoff_minutes_check CHECK ((refund_cutoff_minutes >= 0)),
    CONSTRAINT booking_status_check CHECK (((status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('CONFIRMED'::character varying)::text, ('IN_HOUSE'::character varying)::text, ('COMPLETED'::character varying)::text, ('CANCELLED'::character varying)::text]))),
    CONSTRAINT ck_booking_combo_drink_quantity_range CHECK (((combo_included_drink_quantity >= 0) AND (combo_included_drink_quantity <= 20))),
    CONSTRAINT ck_booking_combo_food_quantity_range CHECK (((combo_included_food_quantity >= 0) AND (combo_included_food_quantity <= 20)))
);


--
-- Name: TABLE booking; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.booking IS 'Một lượt đặt/sử dụng tại một cơ sở; khách vãng lai cũng có booking.';


--
-- Name: COLUMN booking.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN booking.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.branch_id IS 'Cơ sở sở hữu, không đổi khi chuyển phòng';


--
-- Name: COLUMN booking.code; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.code IS 'Mã booking';


--
-- Name: COLUMN booking.contact_name; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.contact_name IS 'Tên khách snapshot';


--
-- Name: COLUMN booking.contact_phone; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.contact_phone IS 'SĐT, không unique';


--
-- Name: COLUMN booking.channel; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.channel IS 'Nguồn khách: FACEBOOK, TIKTOK, ZALO, INSTAGRAM, WALK_IN; PHONE và OTHER chỉ giữ cho dữ liệu cũ.';


--
-- Name: COLUMN booking.planned_start; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.planned_start IS 'Giờ dự kiến';


--
-- Name: COLUMN booking.planned_end; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.planned_end IS 'Giờ kết thúc dự kiến';


--
-- Name: COLUMN booking.actual_checkin; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.actual_checkin IS 'Check-in thực tế';


--
-- Name: COLUMN booking.actual_checkout; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.actual_checkout IS 'Checkout thực tế';


--
-- Name: COLUMN booking.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.status IS 'DRAFT/CONFIRMED/IN_HOUSE/COMPLETED/CANCELLED';


--
-- Name: COLUMN booking.cancelled_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.cancelled_at IS 'Giờ hủy';


--
-- Name: COLUMN booking.cancellation_reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.cancellation_reason IS 'Lý do';


--
-- Name: COLUMN booking.refund_cutoff_minutes; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.refund_cutoff_minutes IS 'Snapshot quy tắc, hiện tại 40 phút';


--
-- Name: COLUMN booking.created_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.created_by IS 'Lễ tân tạo';


--
-- Name: COLUMN booking.note; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.note IS 'Ghi chú';


--
-- Name: COLUMN booking.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.created_at IS 'Thời điểm tạo';


--
-- Name: COLUMN booking.guest_count; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking.guest_count IS 'Số khách trong booking; phải nằm trong sức chứa phòng được gán.';


--
-- Name: booking_charge; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.booking_charge (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    booking_id uuid NOT NULL,
    allocation_id uuid,
    price_rule_id uuid,
    combo_id uuid,
    kind character varying(20) NOT NULL,
    description character varying(200) NOT NULL,
    quantity numeric(18,3) NOT NULL,
    unit_price numeric(18,0) NOT NULL,
    amount numeric(18,0) NOT NULL,
    pricing_snapshot jsonb NOT NULL,
    status character varying(20) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT booking_charge_check CHECK (((quantity > (0)::numeric) AND (unit_price >= (0)::numeric) AND (amount >= (0)::numeric))),
    CONSTRAINT booking_charge_status_check CHECK (((status)::text = ANY (ARRAY[('ACTIVE'::character varying)::text, ('SUPERSEDED'::character varying)::text])))
);


--
-- Name: TABLE booking_charge; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.booking_charge IS 'Chi tiết báo giá/giá chốt theo từng đoạn giờ, combo, đổi phòng và gia hạn.';


--
-- Name: COLUMN booking_charge.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN booking_charge.booking_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.booking_id IS 'Booking';


--
-- Name: COLUMN booking_charge.allocation_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.allocation_id IS 'Chặng phòng nếu có';


--
-- Name: COLUMN booking_charge.price_rule_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.price_rule_id IS 'Nguồn giá giờ';


--
-- Name: COLUMN booking_charge.combo_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.combo_id IS 'Nguồn combo';


--
-- Name: COLUMN booking_charge.kind; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.kind IS 'ROOM/COMBO/OVERTIME/UPGRADE/SERVICE';


--
-- Name: COLUMN booking_charge.description; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.description IS 'Nội dung snapshot';


--
-- Name: COLUMN booking_charge.quantity; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.quantity IS 'Số đơn vị tính';


--
-- Name: COLUMN booking_charge.unit_price; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.unit_price IS 'Giá snapshot';


--
-- Name: COLUMN booking_charge.amount; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.amount IS 'Tiền sau làm tròn, lưu để tái hiện hóa đơn';


--
-- Name: COLUMN booking_charge.pricing_snapshot; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.pricing_snapshot IS 'Bước tính, khung giờ, miễn chênh lệch do lỗi cơ sở';


--
-- Name: COLUMN booking_charge.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.status IS 'ACTIVE/SUPERSEDED';


--
-- Name: COLUMN booking_charge.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.booking_charge.created_at IS 'Thời điểm tạo';


--
-- Name: booking_combo_item; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.booking_combo_item AS
 SELECT t3_id AS id,
    t3_booking_id AS booking_id,
    t3_combo_item_id AS combo_item_id,
    t3_menu_item_id AS menu_item_id,
    t3_item_name_snapshot AS item_name_snapshot,
    t3_included_quantity AS included_quantity,
    t3_created_at AS created_at
   FROM gcmb.booking_records
  WHERE (t3_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: booking_event; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.booking_event AS
 SELECT t1_id AS id,
    t1_booking_id AS booking_id,
    t1_actor_id AS actor_id,
    t1_event_type AS event_type,
    t1_reason AS reason,
    t1_details AS details,
    t1_created_at AS created_at
   FROM gcmb.booking_records
  WHERE (t1_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: booking_hourly_meter; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.booking_hourly_meter AS
 SELECT t2_id AS id,
    t2_booking_id AS booking_id,
    t2_allocation_id AS allocation_id,
    t2_price_rule_id AS price_rule_id,
    t2_started_at AS started_at,
    t2_billed_from AS billed_from,
    t2_original_allocation_end AS original_allocation_end,
    t2_reserved_until AS reserved_until,
    t2_hourly_price AS hourly_price,
    t2_status AS status,
    t2_stopped_at AS stopped_at,
    t2_billed_minutes AS billed_minutes,
    t2_amount AS amount,
    t2_started_by AS started_by,
    t2_stopped_by AS stopped_by
   FROM gcmb.booking_records
  WHERE (t2_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: branch; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.branch AS
 SELECT t1_id AS id,
    t1_code AS code,
    t1_name AS name,
    t1_address AS address,
    t1_phone AS phone,
    t1_timezone AS timezone,
    t1_status AS status,
    t1_opened_on AS opened_on,
    t1_closed_on AS closed_on,
    t1_created_at AS created_at,
    t1_notes AS notes,
    t1_status_reason AS status_reason,
    t1_updated_at AS updated_at
   FROM gcmb.administration_records
  WHERE (t1_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: branch_employee_pay_rate; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.branch_employee_pay_rate AS
 SELECT t3_branch_id AS branch_id,
    t3_employee_id AS employee_id,
    t3_effective_from AS effective_from,
    t3_hourly_rate AS hourly_rate
   FROM gcmb.workforce_records
  WHERE (t3_branch_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: branch_manager_assignment; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.branch_manager_assignment (
    branch_id uuid NOT NULL,
    user_id uuid NOT NULL,
    assigned_by uuid NOT NULL,
    assigned_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: branch_payroll_submission; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.branch_payroll_submission AS
 SELECT t7_period_id AS period_id,
    t7_employee_id AS employee_id,
    t7_branch_id AS branch_id,
    t7_minutes AS minutes,
    t7_wage AS wage,
    t7_bonus AS bonus,
    t7_penalty AS penalty,
    t7_reason AS reason,
    t7_source_snapshot AS source_snapshot,
    t7_submitted_by AS submitted_by,
    t7_submitted_at AS submitted_at
   FROM gcmb.workforce_records
  WHERE (t7_period_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: business_adjustment; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.business_adjustment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    period_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    bill_id uuid,
    expense_id uuid,
    amount_signed numeric(18,0) NOT NULL,
    reason text NOT NULL,
    created_by uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT business_adjustment_amount_signed_check CHECK ((amount_signed <> (0)::numeric)),
    CONSTRAINT business_adjustment_check CHECK ((num_nonnulls(bill_id, expense_id) = 1))
);


--
-- Name: TABLE business_adjustment; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.business_adjustment IS 'Điều chỉnh doanh thu/chi phí tách khỏi điều chỉnh dòng tiền.';


--
-- Name: COLUMN business_adjustment.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN business_adjustment.period_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.period_id IS 'Kỳ mở nhận điều chỉnh';


--
-- Name: COLUMN business_adjustment.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.branch_id IS 'Cơ sở';


--
-- Name: COLUMN business_adjustment.bill_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.bill_id IS 'Hóa đơn gốc';


--
-- Name: COLUMN business_adjustment.expense_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.expense_id IS 'Chi phí gốc';


--
-- Name: COLUMN business_adjustment.amount_signed; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.amount_signed IS 'Giá trị điều chỉnh có dấu';


--
-- Name: COLUMN business_adjustment.reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.reason IS 'Lý do';


--
-- Name: COLUMN business_adjustment.created_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.created_by IS 'Kế toán';


--
-- Name: COLUMN business_adjustment.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.business_adjustment.created_at IS 'Thời điểm tạo';


--
-- Name: finance_records; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.finance_records (
    t1_id uuid,
    t1_closing_id uuid,
    t1_reviewed_by uuid,
    t1_decision character varying(25),
    t1_note text,
    t1_created_at timestamp with time zone,
    t2_closing_id uuid,
    t2_original_name character varying(200),
    t2_mime_type character varying(100),
    t2_object_key character varying(200),
    t3_closing_id uuid,
    t3_revision integer,
    t3_payload jsonb,
    t3_submitted_by uuid,
    t3_submitted_at timestamp with time zone,
    t4_closing_id uuid,
    t4_revision integer,
    t4_original_name character varying(200),
    t4_mime_type character varying(100),
    t4_object_key character varying(200),
    t5_id uuid,
    t5_closing_id uuid,
    t5_report_version integer,
    t5_recipient_id uuid,
    t5_created_at timestamp with time zone,
    t6_id uuid,
    t6_account_id uuid,
    t6_branch_id uuid,
    t6_occurred_at timestamp with time zone,
    t6_amount numeric(18,0),
    t6_reason text,
    t6_reference character varying(200),
    t6_recorded_by uuid,
    t6_idempotency_key uuid,
    t6_created_at timestamp with time zone,
    t6_balance_before numeric(18,0),
    t6_full_sweep boolean,
    t6_source_business_date date,
    t7_id uuid,
    t7_code character varying(40),
    t7_amount numeric(14,2),
    t7_sent_on date,
    t7_transfer_reference character varying(200),
    t7_sent_by uuid,
    t7_sent_at timestamp with time zone,
    t7_received_by uuid,
    t7_received_at timestamp with time zone,
    t7_status character varying(24),
    t8_id uuid,
    t8_code character varying(40),
    t8_name character varying(120),
    t8_description character varying(500),
    t8_active boolean,
    t8_created_by uuid,
    t8_created_at timestamp with time zone,
    t8_updated_at timestamp with time zone,
    t8_cost_type character varying(5),
    t8_category_group character varying(20),
    t8_cost_nature character varying(10),
    t8_recognition_mode character varying(12),
    t8_default_allocation_months integer,
    t8_invoice_required boolean,
    t8_reimbursement_allowed boolean,
    t9_id uuid,
    t9_code character varying(40),
    t9_kind character varying(20),
    t9_branch_id uuid,
    t9_category_id uuid,
    t9_amount numeric(14,2),
    t9_expense_on date,
    t9_description character varying(1000),
    t9_beneficiary_name character varying(160),
    t9_bank_account character varying(80),
    t9_bank_name character varying(120),
    t9_requested_by uuid,
    t9_requested_at timestamp with time zone,
    t9_status character varying(32),
    t9_accountant_reviewed_by uuid,
    t9_accountant_reviewed_at timestamp with time zone,
    t9_head_office_reviewed_by uuid,
    t9_head_office_reviewed_at timestamp with time zone,
    t9_paid_by uuid,
    t9_paid_at timestamp with time zone,
    t9_paid_reference character varying(200),
    t9_category_type character varying(5),
    t9_recognition_mode character varying(12),
    t9_allocation_months integer,
    t9_allocation_start date,
    t9_origin character varying(24),
    t9_idempotency_key uuid,
    t9_payment_method character varying(8),
    t9_paid_payment_method character varying(8),
    t9_approval_threshold_amount numeric(14,0),
    t10_id uuid,
    t10_owner_type character varying(24),
    t10_owner_id uuid,
    t10_kind character varying(24),
    t10_object_key character varying(260),
    t10_original_name character varying(200),
    t10_mime_type character varying(100),
    t10_byte_size bigint,
    t10_sha256 character(64),
    t10_created_by uuid,
    t10_created_at timestamp with time zone,
    t11_id uuid,
    t11_request_id uuid,
    t11_actor_id uuid,
    t11_action character varying(32),
    t11_note character varying(1000),
    t11_created_at timestamp with time zone,
    t12_id uuid,
    t12_request_id uuid,
    t12_branch_id uuid,
    t12_category_id uuid,
    t12_period_month date,
    t12_seq integer,
    t12_amount bigint,
    t12_status character varying(12),
    t12_created_at timestamp with time zone,
    t13_id uuid,
    t13_branch_id uuid,
    t13_category_id uuid,
    t13_beneficiary_name character varying(160),
    t13_bank_account character varying(80),
    t13_bank_name character varying(120),
    t13_due_day smallint,
    t13_monthly_amount numeric,
    t13_expected_amount numeric,
    t13_expense_belongs_to character varying(16),
    t13_start_month date,
    t13_end_month date,
    t13_reminder_days smallint,
    t13_status character varying(12),
    t13_created_by uuid,
    t13_updated_by uuid,
    t13_created_at timestamp with time zone,
    t13_updated_at timestamp with time zone,
    t13_terminated_at timestamp with time zone,
    t14_id uuid,
    t14_recurring_id uuid,
    t14_period_month date,
    t14_due_date date,
    t14_branch_id uuid,
    t14_category_id uuid,
    t14_beneficiary_name character varying(160),
    t14_bank_account character varying(80),
    t14_bank_name character varying(120),
    t14_amount numeric,
    t14_default_amount numeric,
    t14_expected_amount numeric,
    t14_reminder_days smallint,
    t14_status character varying(12),
    t14_request_id uuid,
    t14_skip_reason character varying(1000),
    t14_created_at timestamp with time zone,
    t14_updated_at timestamp with time zone,
    t15_id uuid,
    t15_period_id uuid,
    t15_recipient_id uuid,
    t15_reminder_type character varying(16),
    t15_reminder_date date,
    t15_message character varying(500),
    t15_created_at timestamp with time zone,
    t16_request_id uuid,
    t16_receipt_id uuid,
    t16_amount numeric(14,2),
    t16_active boolean,
    t17_id uuid,
    t17_from_account_id uuid,
    t17_to_account_id uuid,
    t17_kind character varying(20),
    t17_amount numeric(18,0),
    t17_status character varying(20),
    t17_occurred_at timestamp with time zone,
    t17_external_reference character varying(200),
    t17_processed_by uuid,
    t17_idempotency_key character varying(100),
    t17_created_at timestamp with time zone,
    t18_id uuid,
    t18_branch_id uuid,
    t18_code character varying(60),
    t18_category_id uuid,
    t18_class_snapshot character varying(10),
    t18_kind character varying(20),
    t18_payment_source character varying(20),
    t18_personal_payer_id uuid,
    t18_requested_by uuid,
    t18_recipient_name character varying(200),
    t18_recipient_bank character varying(200),
    t18_recipient_account character varying(60),
    t18_reason text,
    t18_amount numeric(18,0),
    t18_approved_amount numeric(18,0),
    t18_recognized_on date,
    t18_approval_threshold_snapshot numeric(18,0),
    t18_status character varying(20),
    t18_created_at timestamp with time zone,
    t19_id uuid,
    t19_expense_id uuid,
    t19_description character varying(200),
    t19_quantity numeric(18,3),
    t19_unit_price numeric(18,0),
    t19_amount numeric(18,0),
    t19_created_at timestamp with time zone,
    t20_id uuid,
    t20_code character varying(60),
    t20_name character varying(200),
    t20_class character varying(10),
    t20_active boolean,
    t20_created_at timestamp with time zone,
    t21_id uuid,
    t21_expense_id uuid,
    t21_actor_id uuid,
    t21_role_snapshot character varying(60),
    t21_decision character varying(20),
    t21_approved_amount numeric(18,0),
    t21_note text,
    t21_created_at timestamp with time zone,
    t22_id uuid,
    t22_expense_id uuid,
    t22_attachment_id uuid,
    t22_kind character varying(60),
    t22_created_at timestamp with time zone,
    t23_id uuid,
    t23_expense_id uuid,
    t23_account_id uuid,
    t23_amount numeric(18,0),
    t23_status character varying(20),
    t23_external_reference character varying(200),
    t23_paid_at timestamp with time zone,
    t23_processed_by uuid,
    t23_idempotency_key character varying(100),
    t23_created_at timestamp with time zone,
    t24_id uuid,
    t24_kind character varying(25),
    t24_payroll_period_id uuid,
    t24_requested_by uuid,
    t24_filters jsonb,
    t24_status character varying(20),
    t24_attachment_id uuid,
    t24_completed_at timestamp with time zone,
    t24_created_at timestamp with time zone,
    t25_id uuid,
    t25_branch_id uuid,
    t25_source_system character varying(40),
    t25_source_file text,
    t25_source_sha256 character(64),
    t25_period_start date,
    t25_period_end date,
    t25_row_count integer,
    t25_imported_at timestamp with time zone,
    t26_id uuid,
    t26_batch_id uuid,
    t26_branch_id uuid,
    t26_record_type character varying(40),
    t26_source_sheet text,
    t26_source_row integer,
    t26_business_date date,
    t26_source_key text,
    t26_payload jsonb,
    t26_imported_at timestamp with time zone,
    CONSTRAINT cash_closing_evidence_required_fields CHECK (((t2_closing_id IS NULL) OR ((t2_original_name IS NOT NULL) AND (t2_mime_type IS NOT NULL) AND (t2_object_key IS NOT NULL)))),
    CONSTRAINT cash_closing_evidence_typed_fields CHECK (((t2_closing_id IS NOT NULL) OR (num_nonnulls(t2_original_name, t2_mime_type, t2_object_key) = 0))),
    CONSTRAINT cash_closing_notification_required_fields CHECK (((t5_id IS NULL) OR ((t5_closing_id IS NOT NULL) AND (t5_report_version IS NOT NULL) AND (t5_recipient_id IS NOT NULL) AND (t5_created_at IS NOT NULL)))),
    CONSTRAINT cash_closing_notification_typed_fields CHECK (((t5_id IS NOT NULL) OR (num_nonnulls(t5_closing_id, t5_report_version, t5_recipient_id, t5_created_at) = 0))),
    CONSTRAINT cash_closing_report_revision_required_fields CHECK (((t3_closing_id IS NULL) OR ((t3_revision IS NOT NULL) AND (t3_payload IS NOT NULL) AND (t3_submitted_by IS NOT NULL) AND (t3_submitted_at IS NOT NULL)))),
    CONSTRAINT cash_closing_report_revision_revision_check CHECK (((t3_closing_id IS NULL) OR (t3_revision > 0))),
    CONSTRAINT cash_closing_report_revision_typed_fields CHECK (((t3_closing_id IS NOT NULL) OR (num_nonnulls(t3_revision, t3_payload, t3_submitted_by, t3_submitted_at) = 0))),
    CONSTRAINT cash_closing_revision_evidence_required_fields CHECK (((t4_closing_id IS NULL) OR ((t4_revision IS NOT NULL) AND (t4_original_name IS NOT NULL) AND (t4_mime_type IS NOT NULL) AND (t4_object_key IS NOT NULL)))),
    CONSTRAINT cash_closing_revision_evidence_typed_fields CHECK (((t4_closing_id IS NOT NULL) OR (num_nonnulls(t4_revision, t4_original_name, t4_mime_type, t4_object_key) = 0))),
    CONSTRAINT cash_drawer_remittance_amount_check CHECK (((t6_id IS NULL) OR (t6_amount > (0)::numeric))),
    CONSTRAINT cash_drawer_remittance_check CHECK (((t6_id IS NULL) OR (t6_balance_before >= t6_amount))),
    CONSTRAINT cash_drawer_remittance_reason_check CHECK (((t6_id IS NULL) OR (length(TRIM(BOTH FROM t6_reason)) > 0))),
    CONSTRAINT cash_drawer_remittance_required_fields CHECK (((t6_id IS NULL) OR ((t6_account_id IS NOT NULL) AND (t6_branch_id IS NOT NULL) AND (t6_occurred_at IS NOT NULL) AND (t6_amount IS NOT NULL) AND (t6_reason IS NOT NULL) AND (t6_reference IS NOT NULL) AND (t6_recorded_by IS NOT NULL) AND (t6_idempotency_key IS NOT NULL) AND (t6_created_at IS NOT NULL) AND (t6_full_sweep IS NOT NULL)))),
    CONSTRAINT cash_drawer_remittance_typed_fields CHECK (((t6_id IS NOT NULL) OR (num_nonnulls(t6_account_id, t6_branch_id, t6_occurred_at, t6_amount, t6_reason, t6_reference, t6_recorded_by, t6_idempotency_key, t6_created_at, t6_balance_before, t6_full_sweep, t6_source_business_date) = 0))),
    CONSTRAINT cash_reconciliation_decision_check CHECK (((t1_id IS NULL) OR ((t1_decision)::text = ANY (ARRAY[('NEEDS_EXPLANATION'::character varying)::text, ('RECONCILED'::character varying)::text])))),
    CONSTRAINT cash_reconciliation_required_fields CHECK (((t1_id IS NULL) OR ((t1_closing_id IS NOT NULL) AND (t1_reviewed_by IS NOT NULL) AND (t1_decision IS NOT NULL) AND (t1_note IS NOT NULL) AND (t1_created_at IS NOT NULL)))),
    CONSTRAINT cash_reconciliation_typed_fields CHECK (((t1_id IS NOT NULL) OR (num_nonnulls(t1_closing_id, t1_reviewed_by, t1_decision, t1_note, t1_created_at) = 0))),
    CONSTRAINT expense_approval_approved_amount_check CHECK (((t21_id IS NULL) OR ((t21_approved_amount IS NULL) OR (t21_approved_amount > (0)::numeric)))),
    CONSTRAINT expense_approval_decision_check CHECK (((t21_id IS NULL) OR ((t21_decision)::text = ANY (ARRAY[('APPROVE'::character varying)::text, ('REJECT'::character varying)::text, ('RETURN'::character varying)::text])))),
    CONSTRAINT expense_approval_required_fields CHECK (((t21_id IS NULL) OR ((t21_expense_id IS NOT NULL) AND (t21_actor_id IS NOT NULL) AND (t21_role_snapshot IS NOT NULL) AND (t21_decision IS NOT NULL) AND (t21_created_at IS NOT NULL)))),
    CONSTRAINT expense_approval_typed_fields CHECK (((t21_id IS NOT NULL) OR (num_nonnulls(t21_expense_id, t21_actor_id, t21_role_snapshot, t21_decision, t21_approved_amount, t21_note, t21_created_at) = 0))),
    CONSTRAINT expense_category_class_check CHECK (((t20_id IS NULL) OR ((t20_class)::text = ANY (ARRAY[('OPEX'::character varying)::text, ('CAPEX'::character varying)::text])))),
    CONSTRAINT expense_category_required_fields CHECK (((t20_id IS NULL) OR ((t20_code IS NOT NULL) AND (t20_name IS NOT NULL) AND (t20_class IS NOT NULL) AND (t20_active IS NOT NULL) AND (t20_created_at IS NOT NULL)))),
    CONSTRAINT expense_category_typed_fields CHECK (((t20_id IS NOT NULL) OR (num_nonnulls(t20_code, t20_name, t20_class, t20_active, t20_created_at) = 0))),
    CONSTRAINT expense_check CHECK (((t18_id IS NULL) OR ((t18_amount > (0)::numeric) AND (t18_approval_threshold_snapshot >= (0)::numeric)))),
    CONSTRAINT expense_check1 CHECK (((t18_id IS NULL) OR ((t18_approved_amount IS NULL) OR ((t18_approved_amount > (0)::numeric) AND (t18_approved_amount <= t18_amount))))),
    CONSTRAINT expense_check2 CHECK (((t18_id IS NULL) OR ((((t18_kind)::text = 'REIMBURSEMENT'::text) AND ((t18_payment_source)::text = 'PERSONAL'::text) AND (t18_personal_payer_id IS NOT NULL)) OR (((t18_kind)::text = 'PAYMENT'::text) AND ((t18_payment_source)::text = ANY (ARRAY[('CENTRAL'::character varying)::text, ('BRANCH_FUND'::character varying)::text])) AND (t18_personal_payer_id IS NULL))))),
    CONSTRAINT expense_class_snapshot_check CHECK (((t18_id IS NULL) OR ((t18_class_snapshot)::text = ANY (ARRAY[('OPEX'::character varying)::text, ('CAPEX'::character varying)::text])))),
    CONSTRAINT expense_evidence_required_fields CHECK (((t22_id IS NULL) OR ((t22_expense_id IS NOT NULL) AND (t22_attachment_id IS NOT NULL) AND (t22_kind IS NOT NULL) AND (t22_created_at IS NOT NULL)))),
    CONSTRAINT expense_evidence_typed_fields CHECK (((t22_id IS NOT NULL) OR (num_nonnulls(t22_expense_id, t22_attachment_id, t22_kind, t22_created_at) = 0))),
    CONSTRAINT expense_line_check CHECK (((t19_id IS NULL) OR ((t19_quantity > (0)::numeric) AND (t19_unit_price >= (0)::numeric) AND (t19_amount = round((t19_quantity * t19_unit_price), 0))))),
    CONSTRAINT expense_line_required_fields CHECK (((t19_id IS NULL) OR ((t19_expense_id IS NOT NULL) AND (t19_description IS NOT NULL) AND (t19_quantity IS NOT NULL) AND (t19_unit_price IS NOT NULL) AND (t19_amount IS NOT NULL) AND (t19_created_at IS NOT NULL)))),
    CONSTRAINT expense_line_typed_fields CHECK (((t19_id IS NOT NULL) OR (num_nonnulls(t19_expense_id, t19_description, t19_quantity, t19_unit_price, t19_amount, t19_created_at) = 0))),
    CONSTRAINT expense_payment_amount_check CHECK (((t23_id IS NULL) OR (t23_amount > (0)::numeric))),
    CONSTRAINT expense_payment_check CHECK (((t23_id IS NULL) OR (((t23_status)::text <> 'PAID'::text) OR (t23_paid_at IS NOT NULL)))),
    CONSTRAINT expense_payment_required_fields CHECK (((t23_id IS NULL) OR ((t23_expense_id IS NOT NULL) AND (t23_account_id IS NOT NULL) AND (t23_amount IS NOT NULL) AND (t23_status IS NOT NULL) AND (t23_processed_by IS NOT NULL) AND (t23_idempotency_key IS NOT NULL) AND (t23_created_at IS NOT NULL)))),
    CONSTRAINT expense_payment_status_check CHECK (((t23_id IS NULL) OR ((t23_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('PAID'::character varying)::text, ('FAILED'::character varying)::text])))),
    CONSTRAINT expense_payment_typed_fields CHECK (((t23_id IS NOT NULL) OR (num_nonnulls(t23_expense_id, t23_account_id, t23_amount, t23_status, t23_external_reference, t23_paid_at, t23_processed_by, t23_idempotency_key, t23_created_at) = 0))),
    CONSTRAINT expense_required_fields CHECK (((t18_id IS NULL) OR ((t18_branch_id IS NOT NULL) AND (t18_code IS NOT NULL) AND (t18_category_id IS NOT NULL) AND (t18_class_snapshot IS NOT NULL) AND (t18_kind IS NOT NULL) AND (t18_payment_source IS NOT NULL) AND (t18_requested_by IS NOT NULL) AND (t18_recipient_name IS NOT NULL) AND (t18_reason IS NOT NULL) AND (t18_amount IS NOT NULL) AND (t18_recognized_on IS NOT NULL) AND (t18_approval_threshold_snapshot IS NOT NULL) AND (t18_status IS NOT NULL) AND (t18_created_at IS NOT NULL)))),
    CONSTRAINT expense_status_check CHECK (((t18_id IS NULL) OR ((t18_status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('SUBMITTED'::character varying)::text, ('APPROVED'::character varying)::text, ('REJECTED'::character varying)::text, ('PAID'::character varying)::text, ('CANCELLED'::character varying)::text])))),
    CONSTRAINT expense_typed_fields CHECK (((t18_id IS NOT NULL) OR (num_nonnulls(t18_branch_id, t18_code, t18_category_id, t18_class_snapshot, t18_kind, t18_payment_source, t18_personal_payer_id, t18_requested_by, t18_recipient_name, t18_recipient_bank, t18_recipient_account, t18_reason, t18_amount, t18_approved_amount, t18_recognized_on, t18_approval_threshold_snapshot, t18_status, t18_created_at) = 0))),
    CONSTRAINT export_job_check CHECK (((t24_id IS NULL) OR (((t24_kind)::text = 'PAYROLL'::text) = (t24_payroll_period_id IS NOT NULL)))),
    CONSTRAINT export_job_kind_check CHECK (((t24_id IS NULL) OR ((t24_kind)::text = ANY (ARRAY[('PAYROLL'::character varying)::text, ('TAX_SOURCE'::character varying)::text, ('EXPENSE_EVIDENCE'::character varying)::text])))),
    CONSTRAINT export_job_required_fields CHECK (((t24_id IS NULL) OR ((t24_kind IS NOT NULL) AND (t24_requested_by IS NOT NULL) AND (t24_filters IS NOT NULL) AND (t24_status IS NOT NULL) AND (t24_created_at IS NOT NULL)))),
    CONSTRAINT export_job_status_check CHECK (((t24_id IS NULL) OR ((t24_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('COMPLETED'::character varying)::text, ('FAILED'::character varying)::text])))),
    CONSTRAINT export_job_typed_fields CHECK (((t24_id IS NOT NULL) OR (num_nonnulls(t24_kind, t24_payroll_period_id, t24_requested_by, t24_filters, t24_status, t24_attachment_id, t24_completed_at, t24_created_at) = 0))),
    CONSTRAINT finance_attachment_byte_size_check CHECK (((t10_id IS NULL) OR (t10_byte_size > 0))),
    CONSTRAINT finance_attachment_kind_check CHECK (((t10_id IS NULL) OR ((t10_kind)::text = ANY (ARRAY[('TRANSFER_PROOF'::character varying)::text, ('INVOICE'::character varying)::text, ('PAYMENT_PROOF'::character varying)::text, ('ADJUSTMENT_EVIDENCE'::character varying)::text])))),
    CONSTRAINT finance_attachment_owner_type_check CHECK (((t10_id IS NULL) OR ((t10_owner_type)::text = ANY (ARRAY[('FUND_TRANSFER'::character varying)::text, ('EXPENSE_REQUEST'::character varying)::text, ('FINANCIAL_TRANSACTION'::character varying)::text])))),
    CONSTRAINT finance_attachment_required_fields CHECK (((t10_id IS NULL) OR ((t10_owner_type IS NOT NULL) AND (t10_owner_id IS NOT NULL) AND (t10_kind IS NOT NULL) AND (t10_object_key IS NOT NULL) AND (t10_original_name IS NOT NULL) AND (t10_mime_type IS NOT NULL) AND (t10_byte_size IS NOT NULL) AND (t10_sha256 IS NOT NULL) AND (t10_created_by IS NOT NULL) AND (t10_created_at IS NOT NULL)))),
    CONSTRAINT finance_attachment_typed_fields CHECK (((t10_id IS NOT NULL) OR (num_nonnulls(t10_owner_type, t10_owner_id, t10_kind, t10_object_key, t10_original_name, t10_mime_type, t10_byte_size, t10_sha256, t10_created_by, t10_created_at) = 0))),
    CONSTRAINT finance_expense_allocation_amount_check CHECK (((t12_id IS NULL) OR (t12_amount > 0))),
    CONSTRAINT finance_expense_allocation_period_month_check CHECK (((t12_id IS NULL) OR (t12_period_month = (date_trunc('month'::text, (t12_period_month)::timestamp with time zone))::date))),
    CONSTRAINT finance_expense_allocation_required_fields CHECK (((t12_id IS NULL) OR ((t12_request_id IS NOT NULL) AND (t12_branch_id IS NOT NULL) AND (t12_category_id IS NOT NULL) AND (t12_period_month IS NOT NULL) AND (t12_seq IS NOT NULL) AND (t12_amount IS NOT NULL) AND (t12_status IS NOT NULL) AND (t12_created_at IS NOT NULL)))),
    CONSTRAINT finance_expense_allocation_seq_check CHECK (((t12_id IS NULL) OR ((t12_seq >= 1) AND (t12_seq <= 60)))),
    CONSTRAINT finance_expense_allocation_status_check CHECK (((t12_id IS NULL) OR ((t12_status)::text = ANY (ARRAY[('SCHEDULED'::character varying)::text, ('CANCELLED'::character varying)::text])))),
    CONSTRAINT finance_expense_allocation_typed_fields CHECK (((t12_id IS NOT NULL) OR (num_nonnulls(t12_request_id, t12_branch_id, t12_category_id, t12_period_month, t12_seq, t12_amount, t12_status, t12_created_at) = 0))),
    CONSTRAINT finance_expense_category_allocation_months_check CHECK (((t8_id IS NULL) OR ((((t8_recognition_mode)::text = 'IMMEDIATE'::text) AND (t8_default_allocation_months IS NULL)) OR (((t8_recognition_mode)::text = 'ALLOCATED'::text) AND ((t8_default_allocation_months >= 2) AND (t8_default_allocation_months <= 60)))))),
    CONSTRAINT finance_expense_category_category_group_check CHECK (((t8_id IS NULL) OR ((t8_category_group)::text = ANY (ARRAY[('RENT'::character varying)::text, ('UTILITIES'::character varying)::text, ('INGREDIENTS'::character varying)::text, ('MAINTENANCE'::character varying)::text, ('MARKETING'::character varying)::text, ('EQUIPMENT'::character varying)::text, ('OTHER'::character varying)::text])))),
    CONSTRAINT finance_expense_category_cost_nature_check CHECK (((t8_id IS NULL) OR ((t8_cost_nature)::text = ANY (ARRAY[('FIXED'::character varying)::text, ('VARIABLE'::character varying)::text])))),
    CONSTRAINT finance_expense_category_cost_type_check CHECK (((t8_id IS NULL) OR ((t8_cost_type)::text = ANY (ARRAY[('OPEX'::character varying)::text, ('CAPEX'::character varying)::text])))),
    CONSTRAINT finance_expense_category_recognition_mode_check CHECK (((t8_id IS NULL) OR ((t8_recognition_mode)::text = ANY (ARRAY[('IMMEDIATE'::character varying)::text, ('ALLOCATED'::character varying)::text])))),
    CONSTRAINT finance_expense_category_required_fields CHECK (((t8_id IS NULL) OR ((t8_code IS NOT NULL) AND (t8_name IS NOT NULL) AND (t8_description IS NOT NULL) AND (t8_active IS NOT NULL) AND (t8_created_by IS NOT NULL) AND (t8_created_at IS NOT NULL) AND (t8_updated_at IS NOT NULL) AND (t8_cost_type IS NOT NULL) AND (t8_category_group IS NOT NULL) AND (t8_cost_nature IS NOT NULL) AND (t8_recognition_mode IS NOT NULL) AND (t8_invoice_required IS NOT NULL) AND (t8_reimbursement_allowed IS NOT NULL)))),
    CONSTRAINT finance_expense_category_typed_fields CHECK (((t8_id IS NOT NULL) OR (num_nonnulls(t8_code, t8_name, t8_description, t8_active, t8_created_by, t8_created_at, t8_updated_at, t8_cost_type, t8_category_group, t8_cost_nature, t8_recognition_mode, t8_default_allocation_months, t8_invoice_required, t8_reimbursement_allowed) = 0))),
    CONSTRAINT finance_expense_request_allocation_check CHECK (((t9_id IS NULL) OR ((((t9_recognition_mode)::text = 'IMMEDIATE'::text) AND (t9_allocation_months IS NULL) AND (t9_allocation_start IS NULL)) OR (((t9_recognition_mode)::text = 'ALLOCATED'::text) AND ((t9_allocation_months >= 2) AND (t9_allocation_months <= 60)) AND ((t9_allocation_start IS NULL) OR (EXTRACT(day FROM t9_allocation_start) = (1)::numeric)))))),
    CONSTRAINT finance_expense_request_allocation_integer_check CHECK (((t9_id IS NULL) OR (((t9_recognition_mode)::text <> 'ALLOCATED'::text) OR (t9_amount = trunc(t9_amount))))),
    CONSTRAINT finance_expense_request_allocation_paid_check CHECK (((t9_id IS NULL) OR (((t9_status)::text <> 'PAID'::text) OR ((t9_recognition_mode)::text <> 'ALLOCATED'::text) OR (t9_allocation_start IS NOT NULL)))),
    CONSTRAINT finance_expense_request_amount_check CHECK (((t9_id IS NULL) OR (t9_amount > (0)::numeric))),
    CONSTRAINT finance_expense_request_category_type_check CHECK (((t9_id IS NULL) OR ((t9_category_type)::text = ANY (ARRAY[('OPEX'::character varying)::text, ('CAPEX'::character varying)::text])))),
    CONSTRAINT finance_expense_request_check CHECK (((t9_id IS NULL) OR ((((t9_status)::text = 'PAID'::text) AND (t9_paid_by IS NOT NULL) AND (t9_paid_at IS NOT NULL)) OR (((t9_status)::text <> 'PAID'::text) AND (t9_paid_by IS NULL) AND (t9_paid_at IS NULL))))),
    CONSTRAINT finance_expense_request_kind_check CHECK (((t9_id IS NULL) OR ((t9_kind)::text = ANY (ARRAY[('PAYMENT'::character varying)::text, ('REIMBURSEMENT'::character varying)::text])))),
    CONSTRAINT finance_expense_request_origin_check CHECK (((t9_id IS NULL) OR ((t9_origin)::text = ANY (ARRAY[('BRANCH_MANAGER'::character varying)::text, ('ACCOUNTANT_DIRECT'::character varying)::text])))),
    CONSTRAINT finance_expense_request_recognition_mode_check CHECK (((t9_id IS NULL) OR ((t9_recognition_mode)::text = ANY (ARRAY[('IMMEDIATE'::character varying)::text, ('ALLOCATED'::character varying)::text])))),
    CONSTRAINT finance_expense_request_required_fields CHECK (((t9_id IS NULL) OR ((t9_code IS NOT NULL) AND (t9_kind IS NOT NULL) AND (t9_branch_id IS NOT NULL) AND (t9_category_id IS NOT NULL) AND (t9_amount IS NOT NULL) AND (t9_expense_on IS NOT NULL) AND (t9_description IS NOT NULL) AND (t9_beneficiary_name IS NOT NULL) AND (t9_bank_account IS NOT NULL) AND (t9_bank_name IS NOT NULL) AND (t9_requested_by IS NOT NULL) AND (t9_requested_at IS NOT NULL) AND (t9_status IS NOT NULL) AND (t9_category_type IS NOT NULL) AND (t9_recognition_mode IS NOT NULL) AND (t9_origin IS NOT NULL)))),
    CONSTRAINT finance_expense_request_status_check CHECK (((t9_id IS NULL) OR ((t9_status)::text = ANY (ARRAY[('WAITING_ACCOUNTANT'::character varying)::text, ('WAITING_HEAD_OFFICE'::character varying)::text, ('APPROVED_TO_PAY'::character varying)::text, ('REJECTED'::character varying)::text, ('PAID'::character varying)::text])))),
    CONSTRAINT finance_expense_request_typed_fields CHECK (((t9_id IS NOT NULL) OR (num_nonnulls(t9_code, t9_kind, t9_branch_id, t9_category_id, t9_amount, t9_expense_on, t9_description, t9_beneficiary_name, t9_bank_account, t9_bank_name, t9_requested_by, t9_requested_at, t9_status, t9_accountant_reviewed_by, t9_accountant_reviewed_at, t9_head_office_reviewed_by, t9_head_office_reviewed_at, t9_paid_by, t9_paid_at, t9_paid_reference, t9_category_type, t9_recognition_mode, t9_allocation_months, t9_allocation_start, t9_origin, t9_idempotency_key, t9_payment_method, t9_paid_payment_method, t9_approval_threshold_amount) = 0))),
    CONSTRAINT finance_fund_transfer_amount_check CHECK (((t7_id IS NULL) OR (t7_amount > (0)::numeric))),
    CONSTRAINT finance_fund_transfer_check CHECK (((t7_id IS NULL) OR ((((t7_status)::text = 'WAITING_CONFIRMATION'::text) AND (t7_received_by IS NULL) AND (t7_received_at IS NULL)) OR (((t7_status)::text = 'RECEIVED'::text) AND (t7_received_by IS NOT NULL) AND (t7_received_at IS NOT NULL))))),
    CONSTRAINT finance_fund_transfer_required_fields CHECK (((t7_id IS NULL) OR ((t7_code IS NOT NULL) AND (t7_amount IS NOT NULL) AND (t7_sent_on IS NOT NULL) AND (t7_sent_by IS NOT NULL) AND (t7_sent_at IS NOT NULL) AND (t7_status IS NOT NULL)))),
    CONSTRAINT finance_fund_transfer_status_check CHECK (((t7_id IS NULL) OR ((t7_status)::text = ANY (ARRAY[('WAITING_CONFIRMATION'::character varying)::text, ('RECEIVED'::character varying)::text])))),
    CONSTRAINT finance_fund_transfer_typed_fields CHECK (((t7_id IS NOT NULL) OR (num_nonnulls(t7_code, t7_amount, t7_sent_on, t7_transfer_reference, t7_sent_by, t7_sent_at, t7_received_by, t7_received_at, t7_status) = 0))),
    CONSTRAINT finance_records_check CHECK ((num_nonnulls(t1_id, t2_closing_id, t3_closing_id, t4_closing_id, t5_id, t6_id, t7_id, t8_id, t9_id, t10_id, t11_id, t12_id, t13_id, t14_id, t15_id, t16_request_id, t17_id, t18_id, t19_id, t20_id, t21_id, t22_id, t23_id, t24_id, t25_id, t26_id) = 1)),
    CONSTRAINT finance_recurring_expense_bank_account_check CHECK (((t13_id IS NULL) OR (length(btrim((t13_bank_account)::text)) > 0))),
    CONSTRAINT finance_recurring_expense_bank_name_check CHECK (((t13_id IS NULL) OR (length(btrim((t13_bank_name)::text)) > 0))),
    CONSTRAINT finance_recurring_expense_beneficiary_name_check CHECK (((t13_id IS NULL) OR (length(btrim((t13_beneficiary_name)::text)) > 0))),
    CONSTRAINT finance_recurring_expense_due_day_check CHECK (((t13_id IS NULL) OR ((t13_due_day >= 1) AND (t13_due_day <= 31)))),
    CONSTRAINT finance_recurring_expense_end_month_check CHECK (((t13_id IS NULL) OR ((t13_end_month IS NULL) OR (t13_end_month = (date_trunc('month'::text, (t13_end_month)::timestamp with time zone))::date)))),
    CONSTRAINT finance_recurring_expense_expected_amount_check CHECK (((t13_id IS NULL) OR ((t13_expected_amount IS NULL) OR ((t13_expected_amount > (0)::numeric) AND (t13_expected_amount = trunc(t13_expected_amount)))))),
    CONSTRAINT finance_recurring_expense_expense_belongs_to_check CHECK (((t13_id IS NULL) OR ((t13_expense_belongs_to)::text = ANY (ARRAY[('SAME_MONTH'::character varying)::text, ('PREVIOUS_MONTH'::character varying)::text])))),
    CONSTRAINT finance_recurring_expense_month_range_check CHECK (((t13_id IS NULL) OR ((t13_end_month IS NULL) OR (t13_end_month >= t13_start_month)))),
    CONSTRAINT finance_recurring_expense_monthly_amount_check CHECK (((t13_id IS NULL) OR ((t13_monthly_amount IS NULL) OR ((t13_monthly_amount > (0)::numeric) AND (t13_monthly_amount = trunc(t13_monthly_amount)))))),
    CONSTRAINT finance_recurring_expense_notice_reminder_type_check CHECK (((t15_id IS NULL) OR ((t15_reminder_type)::text = ANY (ARRAY[('BEFORE_DUE'::character varying)::text, ('DUE'::character varying)::text, ('OVERDUE'::character varying)::text])))),
    CONSTRAINT finance_recurring_expense_notice_required_fields CHECK (((t15_id IS NULL) OR ((t15_period_id IS NOT NULL) AND (t15_recipient_id IS NOT NULL) AND (t15_reminder_type IS NOT NULL) AND (t15_reminder_date IS NOT NULL) AND (t15_message IS NOT NULL) AND (t15_created_at IS NOT NULL)))),
    CONSTRAINT finance_recurring_expense_notice_typed_fields CHECK (((t15_id IS NOT NULL) OR (num_nonnulls(t15_period_id, t15_recipient_id, t15_reminder_type, t15_reminder_date, t15_message, t15_created_at) = 0))),
    CONSTRAINT finance_recurring_expense_period_amount_check CHECK (((t14_id IS NULL) OR ((t14_amount IS NULL) OR ((t14_amount > (0)::numeric) AND (t14_amount = trunc(t14_amount)))))),
    CONSTRAINT finance_recurring_expense_period_default_amount_check CHECK (((t14_id IS NULL) OR ((t14_default_amount IS NULL) OR ((t14_default_amount > (0)::numeric) AND (t14_default_amount = trunc(t14_default_amount)))))),
    CONSTRAINT finance_recurring_expense_period_expected_amount_check CHECK (((t14_id IS NULL) OR ((t14_expected_amount IS NULL) OR ((t14_expected_amount > (0)::numeric) AND (t14_expected_amount = trunc(t14_expected_amount)))))),
    CONSTRAINT finance_recurring_expense_period_period_month_check CHECK (((t14_id IS NULL) OR (t14_period_month = (date_trunc('month'::text, (t14_period_month)::timestamp with time zone))::date))),
    CONSTRAINT finance_recurring_expense_period_reminder_days_check CHECK (((t14_id IS NULL) OR ((t14_reminder_days >= 0) AND (t14_reminder_days <= 31)))),
    CONSTRAINT finance_recurring_expense_period_required_fields CHECK (((t14_id IS NULL) OR ((t14_recurring_id IS NOT NULL) AND (t14_period_month IS NOT NULL) AND (t14_due_date IS NOT NULL) AND (t14_branch_id IS NOT NULL) AND (t14_category_id IS NOT NULL) AND (t14_beneficiary_name IS NOT NULL) AND (t14_bank_account IS NOT NULL) AND (t14_bank_name IS NOT NULL) AND (t14_reminder_days IS NOT NULL) AND (t14_status IS NOT NULL) AND (t14_created_at IS NOT NULL) AND (t14_updated_at IS NOT NULL)))),
    CONSTRAINT finance_recurring_expense_period_state_check CHECK (((t14_id IS NULL) OR ((((t14_status)::text = 'PENDING'::text) AND (t14_request_id IS NULL) AND (t14_skip_reason IS NULL)) OR (((t14_status)::text = 'PAID'::text) AND (t14_request_id IS NOT NULL) AND (t14_amount IS NOT NULL) AND (t14_skip_reason IS NULL)) OR (((t14_status)::text = 'SKIPPED'::text) AND (t14_request_id IS NULL) AND (t14_skip_reason IS NOT NULL) AND (length(btrim((t14_skip_reason)::text)) > 0))))),
    CONSTRAINT finance_recurring_expense_period_status_check CHECK (((t14_id IS NULL) OR ((t14_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('PAID'::character varying)::text, ('SKIPPED'::character varying)::text])))),
    CONSTRAINT finance_recurring_expense_period_typed_fields CHECK (((t14_id IS NOT NULL) OR (num_nonnulls(t14_recurring_id, t14_period_month, t14_due_date, t14_branch_id, t14_category_id, t14_beneficiary_name, t14_bank_account, t14_bank_name, t14_amount, t14_default_amount, t14_expected_amount, t14_reminder_days, t14_status, t14_request_id, t14_skip_reason, t14_created_at, t14_updated_at) = 0))),
    CONSTRAINT finance_recurring_expense_reminder_days_check CHECK (((t13_id IS NULL) OR ((t13_reminder_days >= 0) AND (t13_reminder_days <= 31)))),
    CONSTRAINT finance_recurring_expense_required_fields CHECK (((t13_id IS NULL) OR ((t13_branch_id IS NOT NULL) AND (t13_category_id IS NOT NULL) AND (t13_beneficiary_name IS NOT NULL) AND (t13_bank_account IS NOT NULL) AND (t13_bank_name IS NOT NULL) AND (t13_due_day IS NOT NULL) AND (t13_expense_belongs_to IS NOT NULL) AND (t13_start_month IS NOT NULL) AND (t13_reminder_days IS NOT NULL) AND (t13_status IS NOT NULL) AND (t13_created_by IS NOT NULL) AND (t13_updated_by IS NOT NULL) AND (t13_created_at IS NOT NULL) AND (t13_updated_at IS NOT NULL)))),
    CONSTRAINT finance_recurring_expense_start_month_check CHECK (((t13_id IS NULL) OR (t13_start_month = (date_trunc('month'::text, (t13_start_month)::timestamp with time zone))::date))),
    CONSTRAINT finance_recurring_expense_status_check CHECK (((t13_id IS NULL) OR ((t13_status)::text = ANY (ARRAY[('ACTIVE'::character varying)::text, ('TERMINATED'::character varying)::text])))),
    CONSTRAINT finance_recurring_expense_termination_check CHECK (((t13_id IS NULL) OR ((((t13_status)::text = 'ACTIVE'::text) AND (t13_terminated_at IS NULL)) OR (((t13_status)::text = 'TERMINATED'::text) AND (t13_terminated_at IS NOT NULL))))),
    CONSTRAINT finance_recurring_expense_typed_fields CHECK (((t13_id IS NOT NULL) OR (num_nonnulls(t13_branch_id, t13_category_id, t13_beneficiary_name, t13_bank_account, t13_bank_name, t13_due_day, t13_monthly_amount, t13_expected_amount, t13_expense_belongs_to, t13_start_month, t13_end_month, t13_reminder_days, t13_status, t13_created_by, t13_updated_by, t13_created_at, t13_updated_at, t13_terminated_at) = 0))),
    CONSTRAINT finance_request_history_required_fields CHECK (((t11_id IS NULL) OR ((t11_request_id IS NOT NULL) AND (t11_actor_id IS NOT NULL) AND (t11_action IS NOT NULL) AND (t11_note IS NOT NULL) AND (t11_created_at IS NOT NULL)))),
    CONSTRAINT finance_request_history_typed_fields CHECK (((t11_id IS NOT NULL) OR (num_nonnulls(t11_request_id, t11_actor_id, t11_action, t11_note, t11_created_at) = 0))),
    CONSTRAINT finance_request_method_on_payment_check CHECK (((t9_id IS NULL) OR ((t9_paid_payment_method IS NULL) OR ((t9_status)::text = 'PAID'::text)))),
    CONSTRAINT finance_request_new_payment_method_check CHECK (((t9_id IS NULL) OR (((t9_status)::text <> 'PAID'::text) OR (t9_payment_method IS NULL) OR (t9_paid_payment_method IS NOT NULL)))),
    CONSTRAINT finance_request_paid_payment_method_check CHECK (((t9_id IS NULL) OR ((t9_paid_payment_method)::text = ANY (ARRAY[('CASH'::character varying)::text, ('BANK'::character varying)::text])))),
    CONSTRAINT finance_request_payment_method_check CHECK (((t9_id IS NULL) OR ((t9_payment_method)::text = ANY (ARRAY[('CASH'::character varying)::text, ('BANK'::character varying)::text])))),
    CONSTRAINT finance_request_stock_receipt_amount_check CHECK (((t16_request_id IS NULL) OR (t16_amount > (0)::numeric))),
    CONSTRAINT finance_request_stock_receipt_required_fields CHECK (((t16_request_id IS NULL) OR ((t16_receipt_id IS NOT NULL) AND (t16_amount IS NOT NULL) AND (t16_active IS NOT NULL)))),
    CONSTRAINT finance_request_stock_receipt_typed_fields CHECK (((t16_request_id IS NOT NULL) OR (num_nonnulls(t16_receipt_id, t16_amount, t16_active) = 0))),
    CONSTRAINT full_drawer_sweep_balance CHECK (((t6_id IS NULL) OR ((NOT t6_full_sweep) OR ((t6_balance_before IS NOT NULL) AND (t6_balance_before = t6_amount))))),
    CONSTRAINT fund_transfer_amount_check CHECK (((t17_id IS NULL) OR (t17_amount > (0)::numeric))),
    CONSTRAINT fund_transfer_check CHECK (((t17_id IS NULL) OR ((t17_from_account_id IS NULL) OR (t17_from_account_id <> t17_to_account_id)))),
    CONSTRAINT fund_transfer_check1 CHECK (((t17_id IS NULL) OR ((((t17_kind)::text = 'HEAD_OFFICE'::text) AND (t17_from_account_id IS NULL)) OR (((t17_kind)::text = ANY (ARRAY[('ALLOCATION'::character varying)::text, ('RETURN'::character varying)::text, ('REMITTANCE'::character varying)::text])) AND (t17_from_account_id IS NOT NULL))))),
    CONSTRAINT fund_transfer_required_fields CHECK (((t17_id IS NULL) OR ((t17_to_account_id IS NOT NULL) AND (t17_kind IS NOT NULL) AND (t17_amount IS NOT NULL) AND (t17_status IS NOT NULL) AND (t17_processed_by IS NOT NULL) AND (t17_idempotency_key IS NOT NULL) AND (t17_created_at IS NOT NULL)))),
    CONSTRAINT fund_transfer_status_check CHECK (((t17_id IS NULL) OR ((t17_status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('COMPLETED'::character varying)::text, ('FAILED'::character varying)::text])))),
    CONSTRAINT fund_transfer_typed_fields CHECK (((t17_id IS NOT NULL) OR (num_nonnulls(t17_from_account_id, t17_to_account_id, t17_kind, t17_amount, t17_status, t17_occurred_at, t17_external_reference, t17_processed_by, t17_idempotency_key, t17_created_at) = 0))),
    CONSTRAINT source_import_batch_check CHECK (((t25_id IS NULL) OR (t25_period_end >= t25_period_start))),
    CONSTRAINT source_import_batch_required_fields CHECK (((t25_id IS NULL) OR ((t25_branch_id IS NOT NULL) AND (t25_source_system IS NOT NULL) AND (t25_source_file IS NOT NULL) AND (t25_source_sha256 IS NOT NULL) AND (t25_period_start IS NOT NULL) AND (t25_period_end IS NOT NULL) AND (t25_row_count IS NOT NULL) AND (t25_imported_at IS NOT NULL)))),
    CONSTRAINT source_import_batch_row_count_check CHECK (((t25_id IS NULL) OR (t25_row_count >= 0))),
    CONSTRAINT source_import_batch_typed_fields CHECK (((t25_id IS NOT NULL) OR (num_nonnulls(t25_branch_id, t25_source_system, t25_source_file, t25_source_sha256, t25_period_start, t25_period_end, t25_row_count, t25_imported_at) = 0))),
    CONSTRAINT source_import_record_required_fields CHECK (((t26_id IS NULL) OR ((t26_batch_id IS NOT NULL) AND (t26_branch_id IS NOT NULL) AND (t26_record_type IS NOT NULL) AND (t26_source_sheet IS NOT NULL) AND (t26_source_row IS NOT NULL) AND (t26_business_date IS NOT NULL) AND (t26_payload IS NOT NULL) AND (t26_imported_at IS NOT NULL)))),
    CONSTRAINT source_import_record_source_row_check CHECK (((t26_id IS NULL) OR (t26_source_row > 0))),
    CONSTRAINT source_import_record_typed_fields CHECK (((t26_id IS NOT NULL) OR (num_nonnulls(t26_batch_id, t26_branch_id, t26_record_type, t26_source_sheet, t26_source_row, t26_business_date, t26_source_key, t26_payload, t26_imported_at) = 0)))
);


--
-- Name: cash_closing_evidence; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.cash_closing_evidence AS
 SELECT t2_closing_id AS closing_id,
    t2_original_name AS original_name,
    t2_mime_type AS mime_type,
    t2_object_key AS object_key
   FROM gcmb.finance_records
  WHERE (t2_closing_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: cash_closing_handover; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.cash_closing_handover (
    closing_id uuid NOT NULL,
    account_id uuid NOT NULL,
    requested_by uuid NOT NULL,
    requested_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    received_by uuid,
    received_at timestamp with time zone,
    CONSTRAINT cash_closing_handover_check CHECK (((received_by IS NULL) = (received_at IS NULL))),
    CONSTRAINT cash_closing_handover_check1 CHECK (((received_at IS NULL) OR (received_at >= requested_at)))
);


--
-- Name: cash_closing_notification; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.cash_closing_notification AS
 SELECT t5_id AS id,
    t5_closing_id AS closing_id,
    t5_report_version AS report_version,
    t5_recipient_id AS recipient_id,
    t5_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t5_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: cash_closing_report; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.cash_closing_report (
    closing_id uuid NOT NULL,
    revision integer NOT NULL,
    state character varying(25) NOT NULL,
    CONSTRAINT cash_closing_report_state_check CHECK (((state)::text = ANY (ARRAY[('SUBMITTED'::character varying)::text, ('NEEDS_EXPLANATION'::character varying)::text, ('RECONCILED'::character varying)::text])))
);


--
-- Name: cash_closing_report_revision; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.cash_closing_report_revision AS
 SELECT t3_closing_id AS closing_id,
    t3_revision AS revision,
    t3_payload AS payload,
    t3_submitted_by AS submitted_by,
    t3_submitted_at AS submitted_at
   FROM gcmb.finance_records
  WHERE (t3_closing_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: cash_closing_revision_evidence; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.cash_closing_revision_evidence AS
 SELECT t4_closing_id AS closing_id,
    t4_revision AS revision,
    t4_original_name AS original_name,
    t4_mime_type AS mime_type,
    t4_object_key AS object_key
   FROM gcmb.finance_records
  WHERE (t4_closing_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: cash_drawer_funding; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.cash_drawer_funding (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code character varying(60) NOT NULL,
    branch_id uuid NOT NULL,
    account_id uuid NOT NULL,
    amount numeric(18,0) NOT NULL,
    reason text NOT NULL,
    status character varying(20) DEFAULT 'REQUESTED'::character varying NOT NULL,
    requested_by uuid NOT NULL,
    requested_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    idempotency_key uuid NOT NULL,
    processed_by uuid,
    processed_at timestamp with time zone,
    payment_reference character varying(200) DEFAULT ''::character varying NOT NULL,
    resolution_note text DEFAULT ''::text NOT NULL,
    recipient_name character varying(200),
    recipient_bank_name character varying(200),
    recipient_bank_account character varying(60),
    recipient_bank_holder character varying(200),
    evidence_original_name character varying(255),
    evidence_mime_type character varying(100),
    evidence_object_key text,
    CONSTRAINT cash_drawer_funding_amount_check CHECK (((amount >= (500000)::numeric) AND (amount <= (1000000)::numeric))),
    CONSTRAINT cash_drawer_funding_check CHECK (((((status)::text = 'REQUESTED'::text) AND (processed_by IS NULL) AND (processed_at IS NULL)) OR (((status)::text <> 'REQUESTED'::text) AND (processed_by IS NOT NULL) AND (processed_at IS NOT NULL)))),
    CONSTRAINT cash_drawer_funding_check1 CHECK ((((status)::text <> 'REJECTED'::text) OR (length(TRIM(BOTH FROM resolution_note)) > 0))),
    CONSTRAINT cash_drawer_funding_reason_check CHECK ((length(TRIM(BOTH FROM reason)) > 0)),
    CONSTRAINT cash_drawer_funding_status_check CHECK (((status)::text = ANY (ARRAY[('REQUESTED'::character varying)::text, ('PAID'::character varying)::text, ('REJECTED'::character varying)::text]))),
    CONSTRAINT complete_drawer_payment_evidence CHECK ((((evidence_object_key IS NULL) AND (evidence_original_name IS NULL) AND (evidence_mime_type IS NULL)) OR ((evidence_object_key IS NOT NULL) AND (evidence_original_name IS NOT NULL) AND (evidence_mime_type IS NOT NULL)))),
    CONSTRAINT complete_drawer_recipient CHECK ((((recipient_name IS NULL) AND (recipient_bank_name IS NULL) AND (recipient_bank_account IS NULL) AND (recipient_bank_holder IS NULL)) OR ((recipient_name IS NOT NULL) AND (recipient_bank_name IS NOT NULL) AND (recipient_bank_account IS NOT NULL) AND (recipient_bank_holder IS NOT NULL) AND (length(TRIM(BOTH FROM recipient_name)) > 0) AND (length(TRIM(BOTH FROM recipient_bank_name)) > 0) AND ((recipient_bank_account)::text ~ '^[A-Za-z0-9]{3,60}$'::text) AND (length(TRIM(BOTH FROM recipient_bank_holder)) > 0))))
);


--
-- Name: cash_drawer_remittance; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.cash_drawer_remittance AS
 SELECT t6_id AS id,
    t6_account_id AS account_id,
    t6_branch_id AS branch_id,
    t6_occurred_at AS occurred_at,
    t6_amount AS amount,
    t6_reason AS reason,
    t6_reference AS reference,
    t6_recorded_by AS recorded_by,
    t6_idempotency_key AS idempotency_key,
    t6_created_at AS created_at,
    t6_balance_before AS balance_before,
    t6_full_sweep AS full_sweep,
    t6_source_business_date AS source_business_date
   FROM gcmb.finance_records
  WHERE (t6_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: daily_cash_closing; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.daily_cash_closing (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    account_id uuid NOT NULL,
    business_date date NOT NULL,
    opening_amount numeric(18,0) NOT NULL,
    cash_in numeric(18,0) NOT NULL,
    cash_out numeric(18,0) NOT NULL,
    expected_closing numeric(18,0) NOT NULL,
    actual_closing numeric(18,0) NOT NULL,
    variance numeric(18,0) NOT NULL,
    explanation text,
    status character varying(20) NOT NULL,
    submitted_by uuid NOT NULL,
    submitted_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    source_snapshot jsonb DEFAULT '[]'::jsonb NOT NULL,
    CONSTRAINT daily_cash_closing_check CHECK (((opening_amount >= (0)::numeric) AND (cash_in >= (0)::numeric) AND (cash_out >= (0)::numeric) AND (actual_closing >= (0)::numeric))),
    CONSTRAINT daily_cash_closing_check1 CHECK ((expected_closing = ((opening_amount + cash_in) - cash_out))),
    CONSTRAINT daily_cash_closing_check2 CHECK ((variance = (actual_closing - expected_closing))),
    CONSTRAINT daily_cash_closing_check3 CHECK ((((status)::text <> 'RECONCILED'::text) OR (variance = (0)::numeric) OR (length(TRIM(BOTH FROM explanation)) > 0))),
    CONSTRAINT daily_cash_closing_status_check CHECK (((status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('SUBMITTED'::character varying)::text, ('RECONCILED'::character varying)::text]))),
    CONSTRAINT explained_reconciled_variance CHECK ((((status)::text <> 'RECONCILED'::text) OR (variance = (0)::numeric) OR (COALESCE(length(TRIM(BOTH FROM explanation)), 0) > 0)))
);


--
-- Name: TABLE daily_cash_closing; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.daily_cash_closing IS 'Chốt từng két/quỹ tiền mặt theo ngày địa phương.';


--
-- Name: COLUMN daily_cash_closing.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN daily_cash_closing.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.branch_id IS 'Cơ sở';


--
-- Name: COLUMN daily_cash_closing.account_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.account_id IS 'CASH_DRAWER của cơ sở';


--
-- Name: COLUMN daily_cash_closing.business_date; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.business_date IS 'Ngày kinh doanh';


--
-- Name: COLUMN daily_cash_closing.opening_amount; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.opening_amount IS 'Đầu ngày';


--
-- Name: COLUMN daily_cash_closing.cash_in; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.cash_in IS 'Thu tiền mặt ghi sổ';


--
-- Name: COLUMN daily_cash_closing.cash_out; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.cash_out IS 'Chi tiền mặt ghi sổ';


--
-- Name: COLUMN daily_cash_closing.expected_closing; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.expected_closing IS 'Đầu + vào - ra';


--
-- Name: COLUMN daily_cash_closing.actual_closing; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.actual_closing IS 'Kiểm đếm';


--
-- Name: COLUMN daily_cash_closing.variance; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.variance IS 'Thực tế - dự kiến';


--
-- Name: COLUMN daily_cash_closing.explanation; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.explanation IS 'Giải trình';


--
-- Name: COLUMN daily_cash_closing.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.status IS 'DRAFT/SUBMITTED/RECONCILED';


--
-- Name: COLUMN daily_cash_closing.submitted_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.submitted_by IS 'QLCS';


--
-- Name: COLUMN daily_cash_closing.submitted_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.submitted_at IS 'Gửi chốt';


--
-- Name: COLUMN daily_cash_closing.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.daily_cash_closing.created_at IS 'Thời điểm tạo';


--
-- Name: cash_handover_movement; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.cash_handover_movement AS
 SELECT (((h.closing_id)::text || '-'::text) || m.kind) AS id,
    h.account_id,
    h.received_at AS "time",
    m.amount,
    m.kind,
    m.description
   FROM ((gcmb.cash_closing_handover h
     JOIN gcmb.daily_cash_closing c ON ((c.id = h.closing_id)))
     CROSS JOIN LATERAL ( VALUES ((- c.actual_closing),'REMITTANCE'::text,'Nộp toàn bộ tiền kiểm đếm cho QLCC'::text), (c.variance,'COUNT_VARIANCE'::text,'Chênh lệch kiểm đếm gốc (đối soát riêng)'::text)) m(amount, kind, description))
  WHERE ((h.received_at IS NOT NULL) AND (m.amount <> (0)::numeric));


--
-- Name: cash_reconciliation; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.cash_reconciliation AS
 SELECT t1_id AS id,
    t1_closing_id AS closing_id,
    t1_reviewed_by AS reviewed_by,
    t1_decision AS decision,
    t1_note AS note,
    t1_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t1_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: checkout_cash_reclassification; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.checkout_cash_reclassification AS
 SELECT t8_payment_id AS payment_id,
    t8_reason AS reason,
    t8_created_at AS created_at
   FROM gcmb.booking_records
  WHERE (t8_payment_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: combo; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.combo AS
 SELECT t9_id AS id,
    t9_code AS code,
    t9_version AS version,
    t9_room_type_id AS room_type_id,
    t9_name AS name,
    t9_duration_minutes AS duration_minutes,
    t9_price AS price,
    t9_deposit_required AS deposit_required,
    t9_overtime_hourly_price AS overtime_hourly_price,
    t9_valid_from AS valid_from,
    t9_valid_to AS valid_to,
    t9_active AS active,
    t9_created_at AS created_at,
    t9_mode AS mode,
    t9_branch_id AS branch_id,
    t9_day_group AS day_group,
    t9_minute_from AS minute_from,
    t9_minute_to AS minute_to,
    t9_min_guests AS min_guests,
    t9_max_guests AS max_guests,
    t9_included_description AS included_description,
    t9_priority AS priority,
    t9_included_fnb_quantity AS included_fnb_quantity,
    t9_included_food_quantity AS included_food_quantity
   FROM gcmb.administration_records
  WHERE (t9_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: combo_item; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.combo_item AS
 SELECT t10_id AS id,
    t10_combo_id AS combo_id,
    t10_menu_item_id AS menu_item_id,
    t10_quantity AS quantity,
    t10_created_at AS created_at,
    t10_menu_item_code AS menu_item_code,
    t10_menu_item_name AS menu_item_name,
    t10_menu_item_category AS menu_item_category
   FROM gcmb.administration_records
  WHERE (t10_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: daily_till_movement; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.daily_till_movement AS
 SELECT (r.id)::text AS id,
    r.account_id,
    r.occurred_at AS "time",
    (- r.amount) AS amount,
    'REMITTANCE'::text AS kind,
    r.reason AS description
   FROM gcmb.cash_drawer_remittance r
UNION ALL
 SELECT ((c.id)::text || '-COUNT'::text) AS id,
    c.account_id,
    ((((c.business_date + 1))::timestamp without time zone AT TIME ZONE b.timezone) - '00:00:00.000001'::interval) AS "time",
    ((v.payload ->> 'variance'::text))::numeric AS amount,
    'COUNT_VARIANCE'::text AS kind,
    'Chênh lệch kiểm đếm đã được kế toán đối soát'::text AS description
   FROM (((gcmb.cash_closing_report r
     JOIN gcmb.cash_closing_report_revision v ON (((v.closing_id = r.closing_id) AND (v.revision = r.revision))))
     JOIN gcmb.daily_cash_closing c ON ((c.id = r.closing_id)))
     JOIN gcmb.branch b ON ((b.id = c.branch_id)))
  WHERE (((r.state)::text = 'RECONCILED'::text) AND (((v.payload ->> 'variance'::text))::numeric <> (0)::numeric));


--
-- Name: deposit; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.deposit (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    booking_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL
);


--
-- Name: TABLE deposit; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.deposit IS 'Ví cọc của booking; số dư được tính từ các bút toán cọc.';


--
-- Name: COLUMN deposit.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN deposit.booking_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit.booking_id IS 'Một tài khoản cọc mỗi booking';


--
-- Name: COLUMN deposit.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit.created_at IS 'Thời điểm tạo';


--
-- Name: deposit_entry; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.deposit_entry (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    deposit_id uuid NOT NULL,
    kind character varying(20) NOT NULL,
    amount numeric(18,0) NOT NULL,
    payment_id uuid,
    bill_id uuid,
    refund_id uuid,
    actor_id uuid,
    reason text NOT NULL,
    idempotency_key character varying(100) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT deposit_entry_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT deposit_entry_check CHECK (((((kind)::text = 'RECEIVE'::text) AND (payment_id IS NOT NULL) AND (bill_id IS NULL) AND (refund_id IS NULL)) OR (((kind)::text = 'APPLY'::text) AND (payment_id IS NULL) AND (bill_id IS NOT NULL) AND (refund_id IS NULL)) OR (((kind)::text = 'REFUND'::text) AND (payment_id IS NULL) AND (bill_id IS NULL) AND (refund_id IS NOT NULL)) OR (((kind)::text = 'FORFEIT'::text) AND (payment_id IS NULL) AND (bill_id IS NULL) AND (refund_id IS NULL))))
);


--
-- Name: TABLE deposit_entry; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.deposit_entry IS 'Nhật ký cọc: thu, áp vào hóa đơn, hoàn, tịch thu; không sửa/xóa.';


--
-- Name: COLUMN deposit_entry.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN deposit_entry.deposit_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.deposit_id IS 'Ví cọc';


--
-- Name: COLUMN deposit_entry.kind; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.kind IS 'RECEIVE/APPLY/REFUND/FORFEIT';


--
-- Name: COLUMN deposit_entry.amount; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.amount IS 'Số tiền dương';


--
-- Name: COLUMN deposit_entry.payment_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.payment_id IS 'Thu cọc nguồn';


--
-- Name: COLUMN deposit_entry.bill_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.bill_id IS 'Hóa đơn dùng cọc';


--
-- Name: COLUMN deposit_entry.refund_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.refund_id IS 'Lần hoàn thành công';


--
-- Name: COLUMN deposit_entry.actor_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.actor_id IS 'Người thực hiện';


--
-- Name: COLUMN deposit_entry.reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.reason IS 'Lý do';


--
-- Name: COLUMN deposit_entry.idempotency_key; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.idempotency_key IS 'Chống dùng lặp';


--
-- Name: COLUMN deposit_entry.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.deposit_entry.created_at IS 'Thời điểm tạo';


--
-- Name: drawer_funding_movement; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.drawer_funding_movement AS
 SELECT (id)::text AS id,
    account_id,
    processed_at AS "time",
    amount,
    'DRAWER_FUNDING'::text AS kind,
    ('Cấp tiền két - '::text || (code)::text) AS description
   FROM gcmb.cash_drawer_funding
  WHERE ((status)::text = 'PAID'::text);


--
-- Name: employee; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.employee (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code character varying(60) NOT NULL,
    user_id uuid,
    full_name character varying(200) NOT NULL,
    identity_number character varying(30),
    phone character varying(30),
    address text,
    bank_name character varying(200),
    bank_account character varying(60),
    bank_holder character varying(200),
    hired_on date NOT NULL,
    resigned_on date,
    status character varying(20) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    "position" character varying(60) DEFAULT 'OTHER'::character varying NOT NULL,
    contact_email character varying(254),
    notes text DEFAULT ''::text NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT employee_check CHECK (((resigned_on IS NULL) OR (resigned_on >= hired_on))),
    CONSTRAINT employee_status_check CHECK (((status)::text = ANY (ARRAY[('ACTIVE'::character varying)::text, ('INACTIVE'::character varying)::text, ('RESIGNED'::character varying)::text])))
);


--
-- Name: TABLE employee; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.employee IS 'Hồ sơ nhân viên; có thể chưa có tài khoản.';


--
-- Name: COLUMN employee.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN employee.code; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.code IS 'Mã nhân viên';


--
-- Name: COLUMN employee.user_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.user_id IS 'Tối đa một tài khoản';


--
-- Name: COLUMN employee.full_name; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.full_name IS 'Họ tên';


--
-- Name: COLUMN employee.identity_number; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.identity_number IS 'Số giấy tờ, phân quyền truy cập';


--
-- Name: COLUMN employee.phone; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.phone IS 'Điện thoại';


--
-- Name: COLUMN employee.address; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.address IS 'Địa chỉ';


--
-- Name: COLUMN employee.bank_name; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.bank_name IS 'Ngân hàng nhận lương';


--
-- Name: COLUMN employee.bank_account; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.bank_account IS 'Tài khoản';


--
-- Name: COLUMN employee.bank_holder; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.bank_holder IS 'Chủ tài khoản';


--
-- Name: COLUMN employee.hired_on; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.hired_on IS 'Ngày vào';


--
-- Name: COLUMN employee.resigned_on; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.resigned_on IS 'Ngày nghỉ';


--
-- Name: COLUMN employee.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.status IS 'ACTIVE/INACTIVE/RESIGNED';


--
-- Name: COLUMN employee.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee.created_at IS 'Thời điểm tạo';


--
-- Name: employee_assignment; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.employee_assignment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    employee_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    valid_from timestamp with time zone NOT NULL,
    valid_to timestamp with time zone,
    is_branch_manager boolean NOT NULL,
    assigned_by uuid NOT NULL,
    reason text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT employee_assignment_check CHECK (((valid_to IS NULL) OR (valid_to > valid_from)))
);


--
-- Name: TABLE employee_assignment; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.employee_assignment IS 'Lịch sử home branch và nhiệm vụ quản lý; không ghi đè branch cũ.';


--
-- Name: COLUMN employee_assignment.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN employee_assignment.employee_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.employee_id IS 'Nhân viên';


--
-- Name: COLUMN employee_assignment.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.branch_id IS 'Home branch';


--
-- Name: COLUMN employee_assignment.valid_from; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.valid_from IS 'Bắt đầu';


--
-- Name: COLUMN employee_assignment.valid_to; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.valid_to IS 'Kết thúc không bao gồm';


--
-- Name: COLUMN employee_assignment.is_branch_manager; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.is_branch_manager IS 'Phân công QLCS';


--
-- Name: COLUMN employee_assignment.assigned_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.assigned_by IS 'QLCC';


--
-- Name: COLUMN employee_assignment.reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.reason IS 'Lý do phân công/chuyển';


--
-- Name: COLUMN employee_assignment.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_assignment.created_at IS 'Thời điểm tạo';


--
-- Name: employee_attendance_closing; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.employee_attendance_closing AS
 SELECT t2_period_id AS period_id,
    t2_employee_id AS employee_id,
    t2_closed_by AS closed_by,
    t2_closed_at AS closed_at,
    t2_source_snapshot AS source_snapshot
   FROM gcmb.workforce_records
  WHERE (t2_period_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: employee_pay_rate; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.employee_pay_rate (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    employee_id uuid NOT NULL,
    valid_from date NOT NULL,
    valid_to date,
    hourly_rate numeric(18,0) NOT NULL,
    changed_by uuid NOT NULL,
    reason text NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT employee_pay_rate_check CHECK (((valid_to IS NULL) OR (valid_to > valid_from))),
    CONSTRAINT employee_pay_rate_hourly_rate_check CHECK ((hourly_rate >= (0)::numeric))
);


--
-- Name: TABLE employee_pay_rate; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.employee_pay_rate IS 'Lịch sử đơn giá lương giờ có ngày hiệu lực.';


--
-- Name: COLUMN employee_pay_rate.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN employee_pay_rate.employee_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.employee_id IS 'Nhân viên';


--
-- Name: COLUMN employee_pay_rate.valid_from; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.valid_from IS 'Ngày bắt đầu';


--
-- Name: COLUMN employee_pay_rate.valid_to; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.valid_to IS 'Ngày kết thúc không bao gồm';


--
-- Name: COLUMN employee_pay_rate.hourly_rate; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.hourly_rate IS 'Lương giờ';


--
-- Name: COLUMN employee_pay_rate.changed_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.changed_by IS 'Người cấu hình được ủy quyền';


--
-- Name: COLUMN employee_pay_rate.reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.reason IS 'Lý do';


--
-- Name: COLUMN employee_pay_rate.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.employee_pay_rate.created_at IS 'Thời điểm tạo';


--
-- Name: equipment_asset_code_counter; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.equipment_asset_code_counter AS
 SELECT t8_branch_code AS branch_code,
    t8_last_number AS last_number
   FROM gcmb.inventory_records
  WHERE (t8_branch_code IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: expense; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.expense AS
 SELECT t18_id AS id,
    t18_branch_id AS branch_id,
    t18_code AS code,
    t18_category_id AS category_id,
    t18_class_snapshot AS class_snapshot,
    t18_kind AS kind,
    t18_payment_source AS payment_source,
    t18_personal_payer_id AS personal_payer_id,
    t18_requested_by AS requested_by,
    t18_recipient_name AS recipient_name,
    t18_recipient_bank AS recipient_bank,
    t18_recipient_account AS recipient_account,
    t18_reason AS reason,
    t18_amount AS amount,
    t18_approved_amount AS approved_amount,
    t18_recognized_on AS recognized_on,
    t18_approval_threshold_snapshot AS approval_threshold_snapshot,
    t18_status AS status,
    t18_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t18_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: expense_approval; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.expense_approval AS
 SELECT t21_id AS id,
    t21_expense_id AS expense_id,
    t21_actor_id AS actor_id,
    t21_role_snapshot AS role_snapshot,
    t21_decision AS decision,
    t21_approved_amount AS approved_amount,
    t21_note AS note,
    t21_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t21_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: expense_category; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.expense_category AS
 SELECT t20_id AS id,
    t20_code AS code,
    t20_name AS name,
    t20_class AS class,
    t20_active AS active,
    t20_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t20_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: expense_evidence; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.expense_evidence AS
 SELECT t22_id AS id,
    t22_expense_id AS expense_id,
    t22_attachment_id AS attachment_id,
    t22_kind AS kind,
    t22_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t22_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: expense_line; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.expense_line AS
 SELECT t19_id AS id,
    t19_expense_id AS expense_id,
    t19_description AS description,
    t19_quantity AS quantity,
    t19_unit_price AS unit_price,
    t19_amount AS amount,
    t19_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t19_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: expense_payment; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.expense_payment AS
 SELECT t23_id AS id,
    t23_expense_id AS expense_id,
    t23_account_id AS account_id,
    t23_amount AS amount,
    t23_status AS status,
    t23_external_reference AS external_reference,
    t23_paid_at AS paid_at,
    t23_processed_by AS processed_by,
    t23_idempotency_key AS idempotency_key,
    t23_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t23_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: export_job; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.export_job AS
 SELECT t24_id AS id,
    t24_kind AS kind,
    t24_payroll_period_id AS payroll_period_id,
    t24_requested_by AS requested_by,
    t24_filters AS filters,
    t24_status AS status,
    t24_attachment_id AS attachment_id,
    t24_completed_at AS completed_at,
    t24_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t24_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: fb_order; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.fb_order (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    allocation_id uuid NOT NULL,
    channel character varying(20) NOT NULL,
    created_by uuid,
    qr_session_id uuid,
    status character varying(20) NOT NULL,
    accepted_by uuid,
    accepted_at timestamp with time zone,
    served_at timestamp with time zone,
    idempotency_key character varying(100) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    assigned_employee_id uuid,
    CONSTRAINT fb_order_check CHECK (((((channel)::text = 'STAFF'::text) AND (created_by IS NOT NULL) AND (qr_session_id IS NULL)) OR (((channel)::text = 'ROOM_QR'::text) AND (qr_session_id IS NOT NULL) AND (created_by IS NULL)))),
    CONSTRAINT fb_order_status_check CHECK (((status)::text = ANY (ARRAY[('PENDING'::character varying)::text, ('ACCEPTED'::character varying)::text, ('SERVED'::character varying)::text, ('REJECTED'::character varying)::text, ('CANCELLED'::character varying)::text])))
);


--
-- Name: TABLE fb_order; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.fb_order IS 'Đơn F&B của booking đang hoạt động.';


--
-- Name: COLUMN fb_order.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN fb_order.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.branch_id IS 'Cơ sở';


--
-- Name: COLUMN fb_order.booking_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.booking_id IS 'Booking';


--
-- Name: COLUMN fb_order.allocation_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.allocation_id IS 'Phòng tại thời điểm gọi';


--
-- Name: COLUMN fb_order.channel; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.channel IS 'STAFF/ROOM_QR';


--
-- Name: COLUMN fb_order.created_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.created_by IS 'Nhân viên nếu tạo hộ';


--
-- Name: COLUMN fb_order.qr_session_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.qr_session_id IS 'Nguồn QR';


--
-- Name: COLUMN fb_order.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.status IS 'PENDING/ACCEPTED/SERVED/REJECTED/CANCELLED';


--
-- Name: COLUMN fb_order.accepted_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.accepted_by IS 'Lễ tân xác nhận';


--
-- Name: COLUMN fb_order.accepted_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.accepted_at IS 'Thời điểm chốt bán/trừ kho';


--
-- Name: COLUMN fb_order.served_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.served_at IS 'Phục vụ';


--
-- Name: COLUMN fb_order.idempotency_key; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.idempotency_key IS 'Chống gửi lặp';


--
-- Name: COLUMN fb_order.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.created_at IS 'Thời điểm tạo';


--
-- Name: COLUMN fb_order.assigned_employee_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.fb_order.assigned_employee_id IS 'Lễ tân đang trong ca được giao phục vụ đơn; khác với người xác nhận tại accepted_by.';


--
-- Name: finance_attachment; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_attachment AS
 SELECT t10_id AS id,
    t10_owner_type AS owner_type,
    t10_owner_id AS owner_id,
    t10_kind AS kind,
    t10_object_key AS object_key,
    t10_original_name AS original_name,
    t10_mime_type AS mime_type,
    t10_byte_size AS byte_size,
    t10_sha256 AS sha256,
    t10_created_by AS created_by,
    t10_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t10_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_expense_allocation; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_expense_allocation AS
 SELECT t12_id AS id,
    t12_request_id AS request_id,
    t12_branch_id AS branch_id,
    t12_category_id AS category_id,
    t12_period_month AS period_month,
    t12_seq AS seq,
    t12_amount AS amount,
    t12_status AS status,
    t12_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t12_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_expense_category; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_expense_category AS
 SELECT t8_id AS id,
    t8_code AS code,
    t8_name AS name,
    t8_description AS description,
    t8_active AS active,
    t8_created_by AS created_by,
    t8_created_at AS created_at,
    t8_updated_at AS updated_at,
    t8_cost_type AS cost_type,
    t8_category_group AS category_group,
    t8_cost_nature AS cost_nature,
    t8_recognition_mode AS recognition_mode,
    t8_default_allocation_months AS default_allocation_months,
    t8_invoice_required AS invoice_required,
    t8_reimbursement_allowed AS reimbursement_allowed
   FROM gcmb.finance_records
  WHERE (t8_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_expense_request; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_expense_request AS
 SELECT t9_id AS id,
    t9_code AS code,
    t9_kind AS kind,
    t9_branch_id AS branch_id,
    t9_category_id AS category_id,
    t9_amount AS amount,
    t9_expense_on AS expense_on,
    t9_description AS description,
    t9_beneficiary_name AS beneficiary_name,
    t9_bank_account AS bank_account,
    t9_bank_name AS bank_name,
    t9_requested_by AS requested_by,
    t9_requested_at AS requested_at,
    t9_status AS status,
    t9_accountant_reviewed_by AS accountant_reviewed_by,
    t9_accountant_reviewed_at AS accountant_reviewed_at,
    t9_head_office_reviewed_by AS head_office_reviewed_by,
    t9_head_office_reviewed_at AS head_office_reviewed_at,
    t9_paid_by AS paid_by,
    t9_paid_at AS paid_at,
    t9_paid_reference AS paid_reference,
    t9_category_type AS category_type,
    t9_recognition_mode AS recognition_mode,
    t9_allocation_months AS allocation_months,
    t9_allocation_start AS allocation_start,
    t9_origin AS origin,
    t9_idempotency_key AS idempotency_key,
    t9_payment_method AS payment_method,
    t9_paid_payment_method AS paid_payment_method,
    t9_approval_threshold_amount AS approval_threshold_amount
   FROM gcmb.finance_records
  WHERE (t9_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_fund_transfer; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_fund_transfer AS
 SELECT t7_id AS id,
    t7_code AS code,
    t7_amount AS amount,
    t7_sent_on AS sent_on,
    t7_transfer_reference AS transfer_reference,
    t7_sent_by AS sent_by,
    t7_sent_at AS sent_at,
    t7_received_by AS received_by,
    t7_received_at AS received_at,
    t7_status AS status
   FROM gcmb.finance_records
  WHERE (t7_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_recurring_expense; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_recurring_expense AS
 SELECT t13_id AS id,
    t13_branch_id AS branch_id,
    t13_category_id AS category_id,
    t13_beneficiary_name AS beneficiary_name,
    t13_bank_account AS bank_account,
    t13_bank_name AS bank_name,
    t13_due_day AS due_day,
    t13_monthly_amount AS monthly_amount,
    t13_expected_amount AS expected_amount,
    t13_expense_belongs_to AS expense_belongs_to,
    t13_start_month AS start_month,
    t13_end_month AS end_month,
    t13_reminder_days AS reminder_days,
    t13_status AS status,
    t13_created_by AS created_by,
    t13_updated_by AS updated_by,
    t13_created_at AS created_at,
    t13_updated_at AS updated_at,
    t13_terminated_at AS terminated_at
   FROM gcmb.finance_records
  WHERE (t13_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_recurring_expense_notice; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_recurring_expense_notice AS
 SELECT t15_id AS id,
    t15_period_id AS period_id,
    t15_recipient_id AS recipient_id,
    t15_reminder_type AS reminder_type,
    t15_reminder_date AS reminder_date,
    t15_message AS message,
    t15_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t15_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_recurring_expense_period; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_recurring_expense_period AS
 SELECT t14_id AS id,
    t14_recurring_id AS recurring_id,
    t14_period_month AS period_month,
    t14_due_date AS due_date,
    t14_branch_id AS branch_id,
    t14_category_id AS category_id,
    t14_beneficiary_name AS beneficiary_name,
    t14_bank_account AS bank_account,
    t14_bank_name AS bank_name,
    t14_amount AS amount,
    t14_default_amount AS default_amount,
    t14_expected_amount AS expected_amount,
    t14_reminder_days AS reminder_days,
    t14_status AS status,
    t14_request_id AS request_id,
    t14_skip_reason AS skip_reason,
    t14_created_at AS created_at,
    t14_updated_at AS updated_at
   FROM gcmb.finance_records
  WHERE (t14_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_request_history; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_request_history AS
 SELECT t11_id AS id,
    t11_request_id AS request_id,
    t11_actor_id AS actor_id,
    t11_action AS action,
    t11_note AS note,
    t11_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t11_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: finance_request_stock_receipt; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.finance_request_stock_receipt AS
 SELECT t16_request_id AS request_id,
    t16_receipt_id AS receipt_id,
    t16_amount AS amount,
    t16_active AS active
   FROM gcmb.finance_records
  WHERE (t16_request_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: financial_account; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.financial_account (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code character varying(60) NOT NULL,
    name character varying(200) NOT NULL,
    kind character varying(25) NOT NULL,
    branch_id uuid,
    bank_name character varying(200),
    bank_account_number character varying(60),
    account_holder character varying(200),
    active boolean NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT financial_account_check CHECK ((((kind)::text <> ALL (ARRAY[('BRANCH_FUND'::character varying)::text, ('CASH_DRAWER'::character varying)::text])) OR (branch_id IS NOT NULL))),
    CONSTRAINT financial_account_kind_check CHECK (((kind)::text = ANY (ARRAY[('CENTRAL_FUND'::character varying)::text, ('BRANCH_FUND'::character varying)::text, ('CASH_DRAWER'::character varying)::text, ('BANK'::character varying)::text])))
);


--
-- Name: TABLE financial_account; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.financial_account IS 'Quỹ tiền mặt hoặc tài khoản ngân hàng; một TK chung có thể nhận tiền nhiều cơ sở.';


--
-- Name: COLUMN financial_account.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN financial_account.code; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.code IS 'Mã quỹ/TK';


--
-- Name: COLUMN financial_account.name; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.name IS 'Tên';


--
-- Name: COLUMN financial_account.kind; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.kind IS 'CENTRAL_FUND/BRANCH_FUND/CASH_DRAWER/BANK';


--
-- Name: COLUMN financial_account.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.branch_id IS 'Null với quỹ chung/TK chung';


--
-- Name: COLUMN financial_account.bank_name; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.bank_name IS 'Ngân hàng';


--
-- Name: COLUMN financial_account.bank_account_number; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.bank_account_number IS 'Số TK';


--
-- Name: COLUMN financial_account.account_holder; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.account_holder IS 'Tên chủ';


--
-- Name: COLUMN financial_account.active; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.active IS 'Còn dùng';


--
-- Name: COLUMN financial_account.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_account.created_at IS 'Thời điểm tạo';


--
-- Name: financial_entry; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.financial_entry (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    transaction_id uuid NOT NULL,
    account_id uuid NOT NULL,
    branch_id uuid,
    amount_signed numeric(18,0) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT financial_entry_amount_signed_check CHECK ((amount_signed <> (0)::numeric))
);


--
-- Name: TABLE financial_entry; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.financial_entry IS 'Dòng tăng/giảm một quỹ; chuyển nội bộ ghi hai dòng trong một transaction.';


--
-- Name: COLUMN financial_entry.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_entry.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN financial_entry.transaction_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_entry.transaction_id IS 'Chứng từ';


--
-- Name: COLUMN financial_entry.account_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_entry.account_id IS 'Quỹ/TK';


--
-- Name: COLUMN financial_entry.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_entry.branch_id IS 'Cơ sở quy thuộc; bắt buộc cho thu khách dù TK chung';


--
-- Name: COLUMN financial_entry.amount_signed; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_entry.amount_signed IS 'Dương là vào, âm là ra';


--
-- Name: COLUMN financial_entry.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_entry.created_at IS 'Thời điểm tạo';


--
-- Name: financial_period; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.financial_period (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    month date NOT NULL,
    status character varying(20) NOT NULL,
    closed_by uuid,
    closed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    close_note character varying(1000) DEFAULT ''::character varying NOT NULL,
    CONSTRAINT financial_period_check CHECK ((((status)::text <> 'CLOSED'::text) OR ((closed_by IS NOT NULL) AND (closed_at IS NOT NULL)))),
    CONSTRAINT financial_period_month_check CHECK ((month = (date_trunc('month'::text, (month)::timestamp with time zone))::date)),
    CONSTRAINT financial_period_status_check CHECK (((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('CLOSED'::character varying)::text])))
);


--
-- Name: TABLE financial_period; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.financial_period IS 'Kỳ tài chính tháng toàn chuỗi. Kế toán có thể mở lại kỳ đã khóa.';


--
-- Name: COLUMN financial_period.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_period.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN financial_period.month; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_period.month IS 'Ngày đầu tháng';


--
-- Name: COLUMN financial_period.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_period.status IS 'OPEN/CLOSED';


--
-- Name: COLUMN financial_period.closed_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_period.closed_by IS 'Kế toán';


--
-- Name: COLUMN financial_period.closed_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_period.closed_at IS 'Ngày khóa';


--
-- Name: COLUMN financial_period.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_period.created_at IS 'Thời điểm tạo';


--
-- Name: COLUMN financial_period.close_note; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_period.close_note IS 'Ghi chú khi kế toán khóa kỳ.';


--
-- Name: financial_transaction; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.financial_transaction (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    period_id uuid NOT NULL,
    booking_date date NOT NULL,
    occurred_at timestamp with time zone NOT NULL,
    kind character varying(25) NOT NULL,
    payment_id uuid,
    refund_id uuid,
    expense_payment_id uuid,
    salary_payment_id uuid,
    salary_advance_id uuid,
    fund_transfer_id uuid,
    adjusts_transaction_id uuid,
    reason text NOT NULL,
    created_by uuid,
    idempotency_key character varying(100) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT financial_transaction_check CHECK (((((kind)::text = 'OPENING'::text) AND (num_nonnulls(payment_id, refund_id, expense_payment_id, salary_payment_id, salary_advance_id, fund_transfer_id, adjusts_transaction_id) = 0)) OR (((kind)::text <> 'OPENING'::text) AND (num_nonnulls(payment_id, refund_id, expense_payment_id, salary_payment_id, salary_advance_id, fund_transfer_id, adjusts_transaction_id) = 1)))),
    CONSTRAINT financial_transaction_check1 CHECK ((((payment_id IS NULL) OR ((kind)::text = 'PAYMENT'::text)) AND ((refund_id IS NULL) OR ((kind)::text = 'REFUND'::text)) AND ((expense_payment_id IS NULL) OR ((kind)::text = 'EXPENSE'::text)) AND ((salary_payment_id IS NULL) OR ((kind)::text = 'SALARY'::text)) AND ((salary_advance_id IS NULL) OR ((kind)::text = 'ADVANCE'::text)) AND ((fund_transfer_id IS NULL) OR ((kind)::text = 'TRANSFER'::text)) AND ((adjusts_transaction_id IS NULL) OR ((kind)::text = 'ADJUSTMENT'::text)))),
    CONSTRAINT financial_transaction_kind_check CHECK (((kind)::text = ANY (ARRAY[('PAYMENT'::character varying)::text, ('REFUND'::character varying)::text, ('EXPENSE'::character varying)::text, ('SALARY'::character varying)::text, ('ADVANCE'::character varying)::text, ('TRANSFER'::character varying)::text, ('OPENING'::character varying)::text, ('ADJUSTMENT'::character varying)::text])))
);


--
-- Name: TABLE financial_transaction; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.financial_transaction IS 'Chứng từ sổ tiền append-only với FK nguồn có kiểu; sửa bằng chứng từ riêng.';


--
-- Name: COLUMN financial_transaction.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN financial_transaction.period_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.period_id IS 'Kỳ hạch toán hiện hành';


--
-- Name: COLUMN financial_transaction.booking_date; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.booking_date IS 'Ngày ghi sổ';


--
-- Name: COLUMN financial_transaction.occurred_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.occurred_at IS 'Ngày thực tế';


--
-- Name: COLUMN financial_transaction.kind; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.kind IS 'PAYMENT/REFUND/EXPENSE/SALARY/ADVANCE/TRANSFER/OPENING/ADJUSTMENT';


--
-- Name: COLUMN financial_transaction.payment_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.payment_id IS 'Nguồn thu khách';


--
-- Name: COLUMN financial_transaction.refund_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.refund_id IS 'Nguồn hoàn khách';


--
-- Name: COLUMN financial_transaction.expense_payment_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.expense_payment_id IS 'Nguồn chi';


--
-- Name: COLUMN financial_transaction.salary_payment_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.salary_payment_id IS 'Nguồn trả lương';


--
-- Name: COLUMN financial_transaction.salary_advance_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.salary_advance_id IS 'Nguồn ứng';


--
-- Name: COLUMN financial_transaction.fund_transfer_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.fund_transfer_id IS 'Nguồn cấp/chuyển quỹ';


--
-- Name: COLUMN financial_transaction.adjusts_transaction_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.adjusts_transaction_id IS 'Chứng từ gốc được sửa';


--
-- Name: COLUMN financial_transaction.reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.reason IS 'Nội dung/lý do';


--
-- Name: COLUMN financial_transaction.created_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.created_by IS 'Người ghi hoặc hệ thống';


--
-- Name: COLUMN financial_transaction.idempotency_key; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.idempotency_key IS 'Một sự kiện chỉ ghi sổ một lần';


--
-- Name: COLUMN financial_transaction.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.financial_transaction.created_at IS 'Thời điểm tạo';


--
-- Name: fund_transfer; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.fund_transfer AS
 SELECT t17_id AS id,
    t17_from_account_id AS from_account_id,
    t17_to_account_id AS to_account_id,
    t17_kind AS kind,
    t17_amount AS amount,
    t17_status AS status,
    t17_occurred_at AS occurred_at,
    t17_external_reference AS external_reference,
    t17_processed_by AS processed_by,
    t17_idempotency_key AS idempotency_key,
    t17_created_at AS created_at
   FROM gcmb.finance_records
  WHERE (t17_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: inventory_item; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.inventory_item AS
 SELECT t2_id AS id,
    t2_branch_id AS branch_id,
    t2_sku AS sku,
    t2_name AS name,
    t2_unit_id AS unit_id,
    t2_tracking_mode AS tracking_mode,
    t2_active AS active,
    t2_created_at AS created_at,
    t2_category AS category
   FROM gcmb.inventory_records
  WHERE (t2_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: menu_item; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.menu_item AS
 SELECT t3_id AS id,
    t3_branch_id AS branch_id,
    t3_code AS code,
    t3_name AS name,
    t3_category AS category,
    t3_kind AS kind,
    t3_inventory_item_id AS inventory_item_id,
    t3_sale_price AS sale_price,
    t3_active AS active,
    t3_created_at AS created_at,
    t3_deleted_at AS deleted_at,
    t3_deleted_by AS deleted_by,
    t3_description AS description,
    t3_image_object_key AS image_object_key,
    t3_image_original_name AS image_original_name,
    t3_image_mime_type AS image_mime_type
   FROM gcmb.inventory_records
  WHERE (t3_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: operating_policy; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.operating_policy AS
 SELECT t12_id AS id,
    t12_policy_key AS policy_key,
    t12_amount AS amount,
    t12_effective_from AS effective_from,
    t12_changed_by AS changed_by,
    t12_changed_at AS changed_at,
    t12_reason AS reason,
    t12_threshold_hours AS threshold_hours
   FROM gcmb.administration_records
  WHERE (t12_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: order_line; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.order_line (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    order_id uuid NOT NULL,
    branch_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    menu_item_id uuid NOT NULL,
    booking_combo_item_id uuid,
    name_snapshot character varying(200) NOT NULL,
    quantity numeric(18,3) NOT NULL,
    unit_price numeric(18,0) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT order_line_check CHECK (((quantity > (0)::numeric) AND (unit_price >= (0)::numeric))),
    CONSTRAINT order_line_check1 CHECK (((booking_combo_item_id IS NULL) OR (unit_price = (0)::numeric)))
);


--
-- Name: TABLE order_line; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.order_line IS 'Dòng đơn; chia dòng trong combo và ngoài combo khi vượt quyền hưởng.';


--
-- Name: COLUMN order_line.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN order_line.order_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.order_id IS 'Đơn';


--
-- Name: COLUMN order_line.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.branch_id IS 'Cơ sở';


--
-- Name: COLUMN order_line.booking_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.booking_id IS 'Booking để kiểm tra quyền hưởng combo';


--
-- Name: COLUMN order_line.menu_item_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.menu_item_id IS 'Món';


--
-- Name: COLUMN order_line.booking_combo_item_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.booking_combo_item_id IS 'Null là món tính thêm';


--
-- Name: COLUMN order_line.name_snapshot; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.name_snapshot IS 'Tên lúc đặt';


--
-- Name: COLUMN order_line.quantity; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.quantity IS 'Số lượng';


--
-- Name: COLUMN order_line.unit_price; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.unit_price IS 'Giá snapshot; 0 với món đã nằm trong combo';


--
-- Name: COLUMN order_line.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.order_line.created_at IS 'Thời điểm tạo';


--
-- Name: payment; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.payment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    bill_id uuid,
    purpose character varying(20) NOT NULL,
    method character varying(20) NOT NULL,
    amount numeric(18,0) NOT NULL,
    cash_tendered numeric(18,0),
    cash_change numeric(18,0),
    request_id uuid,
    bank_transaction_id uuid,
    received_at timestamp with time zone NOT NULL,
    received_by uuid,
    idempotency_key character varying(100) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    receipt_reference character varying(120),
    CONSTRAINT payment_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT payment_check CHECK (((((purpose)::text = 'DEPOSIT'::text) AND (bill_id IS NULL)) OR (((purpose)::text = 'BILL'::text) AND (bill_id IS NOT NULL)))),
    CONSTRAINT payment_method_fields_check CHECK (((((method)::text = 'BANK_TRANSFER'::text) AND (request_id IS NOT NULL) AND (bank_transaction_id IS NOT NULL) AND (cash_tendered IS NULL) AND (cash_change IS NULL) AND (receipt_reference IS NULL)) OR (((method)::text = 'CASH'::text) AND (request_id IS NULL) AND (bank_transaction_id IS NULL) AND (cash_tendered IS NOT NULL) AND (cash_change IS NOT NULL) AND (cash_tendered >= amount) AND (cash_change = (cash_tendered - amount))) OR (((method)::text = ANY (ARRAY[('MANUAL_TRANSFER'::character varying)::text, ('CARD'::character varying)::text, ('QR'::character varying)::text])) AND (request_id IS NULL) AND (bank_transaction_id IS NULL) AND (cash_tendered IS NULL) AND (cash_change IS NULL) AND (received_by IS NOT NULL) AND ((receipt_reference IS NULL) OR (NULLIF(btrim((receipt_reference)::text), ''::text) IS NOT NULL))))),
    CONSTRAINT payment_purpose_method_check CHECK (((((purpose)::text = 'DEPOSIT'::text) AND ((method)::text = ANY (ARRAY[('BANK_TRANSFER'::character varying)::text, ('MANUAL_TRANSFER'::character varying)::text, ('CASH'::character varying)::text, ('CARD'::character varying)::text, ('QR'::character varying)::text]))) OR (((purpose)::text = 'BILL'::text) AND ((method)::text = ANY (ARRAY[('BANK_TRANSFER'::character varying)::text, ('CASH'::character varying)::text])))))
);


--
-- Name: TABLE payment; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.payment IS 'Khoản thu khách đã xác nhận; pending thuộc payment_request.';


--
-- Name: COLUMN payment.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN payment.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.branch_id IS 'Cơ sở hưởng dòng tiền';


--
-- Name: COLUMN payment.booking_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.booking_id IS 'Booking';


--
-- Name: COLUMN payment.bill_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.bill_id IS 'Null với thu cọc';


--
-- Name: COLUMN payment.purpose; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.purpose IS 'DEPOSIT/BILL';


--
-- Name: COLUMN payment.method; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.method IS 'CASH/BANK_TRANSFER';


--
-- Name: COLUMN payment.amount; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.amount IS 'Tiền được chấp nhận thanh toán';


--
-- Name: COLUMN payment.cash_tendered; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.cash_tendered IS 'Tiền khách đưa nếu tiền mặt';


--
-- Name: COLUMN payment.cash_change; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.cash_change IS 'Tiền thừa trả ngay';


--
-- Name: COLUMN payment.request_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.request_id IS 'Yêu cầu QR khớp';


--
-- Name: COLUMN payment.bank_transaction_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.bank_transaction_id IS 'Một giao dịch chỉ ghi nhận thu một lần';


--
-- Name: COLUMN payment.received_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.received_at IS 'Thời điểm thu';


--
-- Name: COLUMN payment.received_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.received_by IS 'Lễ tân, null nếu xác nhận hệ thống';


--
-- Name: COLUMN payment.idempotency_key; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.idempotency_key IS 'Chống thu lặp';


--
-- Name: COLUMN payment.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.created_at IS 'Thời điểm tạo';


--
-- Name: COLUMN payment.receipt_reference; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payment.receipt_reference IS 'Mã giao dịch/chứng từ do lễ tân nhập khi xác nhận khoản thu tại quầy.';


--
-- Name: payment_request; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.payment_request AS
 SELECT t6_id AS id,
    t6_branch_id AS branch_id,
    t6_booking_id AS booking_id,
    t6_bill_id AS bill_id,
    t6_account_id AS account_id,
    t6_purpose AS purpose,
    t6_reference_code AS reference_code,
    t6_expected_amount AS expected_amount,
    t6_expires_at AS expires_at,
    t6_status AS status,
    t6_created_at AS created_at
   FROM gcmb.booking_records
  WHERE (t6_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: payroll_calendar; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.payroll_calendar AS
 SELECT t6_work_date AS work_date,
    t6_day_kind AS day_kind,
    t6_description AS description,
    t6_changed_by AS changed_by
   FROM gcmb.workforce_records
  WHERE (t6_work_date IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: payroll_calendar_year; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.payroll_calendar_year AS
 SELECT t5_year AS year,
    t5_confirmed_by AS confirmed_by,
    t5_confirmed_at AS confirmed_at
   FROM gcmb.workforce_records
  WHERE (t5_year IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: payroll_component; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.payroll_component AS
 SELECT t9_id AS id,
    t9_payroll_entry_id AS payroll_entry_id,
    t9_branch_id AS branch_id,
    t9_attendance_id AS attendance_id,
    t9_pay_rate_id AS pay_rate_id,
    t9_kind AS kind,
    t9_minutes AS minutes,
    t9_hourly_rate_snapshot AS hourly_rate_snapshot,
    t9_multiplier AS multiplier,
    t9_amount AS amount,
    t9_calculation_snapshot AS calculation_snapshot,
    t9_reason AS reason,
    t9_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t9_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: payroll_entry; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.payroll_entry AS
 SELECT t8_id AS id,
    t8_period_id AS period_id,
    t8_employee_id AS employee_id,
    t8_gross_amount AS gross_amount,
    t8_deduction_amount AS deduction_amount,
    t8_net_amount AS net_amount,
    t8_bank_name_snapshot AS bank_name_snapshot,
    t8_bank_account_snapshot AS bank_account_snapshot,
    t8_bank_holder_snapshot AS bank_holder_snapshot,
    t8_created_at AS created_at,
    t8_submitted_branch_id AS submitted_branch_id
   FROM gcmb.workforce_records
  WHERE (t8_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: payroll_period; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.payroll_period (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    month date NOT NULL,
    status character varying(20) NOT NULL,
    confirmed_by uuid,
    confirmed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT payroll_period_check CHECK ((((status)::text <> 'CONFIRMED'::text) OR ((confirmed_by IS NOT NULL) AND (confirmed_at IS NOT NULL)))),
    CONSTRAINT payroll_period_month_check CHECK ((month = (date_trunc('month'::text, (month)::timestamp with time zone))::date)),
    CONSTRAINT payroll_period_status_check CHECK (((status)::text = ANY (ARRAY[('DRAFT'::character varying)::text, ('CONFIRMED'::character varying)::text])))
);


--
-- Name: TABLE payroll_period; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.payroll_period IS 'Kỳ lương toàn chuỗi theo tháng.';


--
-- Name: COLUMN payroll_period.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payroll_period.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN payroll_period.month; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payroll_period.month IS 'Ngày đầu tháng';


--
-- Name: COLUMN payroll_period.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payroll_period.status IS 'DRAFT/CONFIRMED';


--
-- Name: COLUMN payroll_period.confirmed_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payroll_period.confirmed_by IS 'Kế toán';


--
-- Name: COLUMN payroll_period.confirmed_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payroll_period.confirmed_at IS 'Xác nhận';


--
-- Name: COLUMN payroll_period.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.payroll_period.created_at IS 'Thời điểm tạo';


--
-- Name: payroll_setting; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.payroll_setting AS
 SELECT t4_effective_from AS effective_from,
    t4_normal_multiplier AS normal_multiplier,
    t4_rest_multiplier AS rest_multiplier,
    t4_holiday_multiplier AS holiday_multiplier,
    t4_night_rate AS night_rate,
    t4_changed_by AS changed_by,
    t4_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t4_effective_from IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: permission; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.permission AS
 SELECT t3_id AS id,
    t3_code AS code,
    t3_name AS name,
    t3_created_at AS created_at
   FROM gcmb.administration_records
  WHERE (t3_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: price_rule; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.price_rule AS
 SELECT t8_id AS id,
    t8_room_type_id AS room_type_id,
    t8_branch_id AS branch_id,
    t8_name AS name,
    t8_valid_from AS valid_from,
    t8_valid_to AS valid_to,
    t8_day_kind AS day_kind,
    t8_specific_date AS specific_date,
    t8_minute_from AS minute_from,
    t8_minute_to AS minute_to,
    t8_hourly_price AS hourly_price,
    t8_overtime_hourly_price AS overtime_hourly_price,
    t8_billing_step_minutes AS billing_step_minutes,
    t8_priority AS priority,
    t8_active AS active,
    t8_created_at AS created_at,
    t8_code AS code,
    t8_version AS version,
    t8_weekdays AS weekdays
   FROM gcmb.administration_records
  WHERE (t8_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: refund_request; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.refund_request AS
 SELECT t7_id AS id,
    t7_branch_id AS branch_id,
    t7_booking_id AS booking_id,
    t7_deposit_id AS deposit_id,
    t7_overpayment_transaction_id AS overpayment_transaction_id,
    t7_kind AS kind,
    t7_amount AS amount,
    t7_reason AS reason,
    t7_beneficiary_name AS beneficiary_name,
    t7_bank_name AS bank_name,
    t7_bank_account AS bank_account,
    t7_requested_by AS requested_by,
    t7_status AS status,
    t7_processed_by AS processed_by,
    t7_paid_at AS paid_at,
    t7_external_reference AS external_reference,
    t7_evidence_id AS evidence_id,
    t7_created_at AS created_at,
    t7_checkout_bill_id AS checkout_bill_id
   FROM gcmb.booking_records
  WHERE (t7_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: role; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.role AS
 SELECT t2_id AS id,
    t2_code AS code,
    t2_name AS name,
    t2_created_at AS created_at
   FROM gcmb.administration_records
  WHERE (t2_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: role_permission; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.role_permission AS
 SELECT t4_id AS id,
    t4_role_id AS role_id,
    t4_permission_id AS permission_id,
    t4_scope AS scope,
    t4_created_at AS created_at
   FROM gcmb.administration_records
  WHERE (t4_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: room; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.room (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    room_type_id uuid NOT NULL,
    code character varying(60) NOT NULL,
    name character varying(200) NOT NULL,
    capacity integer NOT NULL,
    operating_status character varying(25) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    floor_number integer DEFAULT 1 NOT NULL,
    description text DEFAULT ''::text NOT NULL,
    status_reason text DEFAULT ''::text NOT NULL,
    expected_ready_at timestamp with time zone,
    mr_code character varying(40) DEFAULT ('MR-'::text || upper(replace((gen_random_uuid())::text, '-'::text, ''::text))) NOT NULL,
    CONSTRAINT room_capacity_check CHECK ((capacity > 0)),
    CONSTRAINT room_floor_number_check CHECK (((floor_number >= '-5'::integer) AND (floor_number <= 100))),
    CONSTRAINT room_operating_status_check CHECK (((operating_status)::text = ANY (ARRAY[('AVAILABLE'::character varying)::text, ('CLEANING'::character varying)::text, ('UNDER_MAINTENANCE'::character varying)::text, ('INACTIVE'::character varying)::text]))),
    CONSTRAINT room_operating_status_without_cleaning_check CHECK (((operating_status)::text = ANY (ARRAY[('AVAILABLE'::character varying)::text, ('UNDER_MAINTENANCE'::character varying)::text, ('INACTIVE'::character varying)::text])))
);


--
-- Name: TABLE room; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.room IS 'Phòng vật lý; trạng thái vận hành độc lập lịch đặt.';


--
-- Name: COLUMN room.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN room.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.branch_id IS 'Cơ sở';


--
-- Name: COLUMN room.room_type_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.room_type_id IS 'Loại phòng';


--
-- Name: COLUMN room.code; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.code IS 'Mã trong cơ sở';


--
-- Name: COLUMN room.name; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.name IS 'Tên phòng';


--
-- Name: COLUMN room.capacity; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.capacity IS 'Sức chứa';


--
-- Name: COLUMN room.operating_status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.operating_status IS 'AVAILABLE/UNDER_MAINTENANCE/INACTIVE';


--
-- Name: COLUMN room.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.created_at IS 'Thời điểm tạo';


--
-- Name: COLUMN room.mr_code; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room.mr_code IS 'Mã MR ngẫu nhiên, ổn định theo phòng; dùng trong QR công khai và không chứa room UUID nội bộ.';


--
-- Name: room_allocation; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.room_allocation (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    booking_id uuid NOT NULL,
    room_id uuid NOT NULL,
    starts_at timestamp with time zone NOT NULL,
    ends_at timestamp with time zone NOT NULL,
    actual_start timestamp with time zone,
    actual_end timestamp with time zone,
    state character varying(20) NOT NULL,
    change_reason text,
    change_cause character varying(20),
    created_by uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT room_allocation_change_cause_check CHECK (((change_cause IS NULL) OR ((change_cause)::text = ANY (ARRAY[('CUSTOMER'::character varying)::text, ('BRANCH_FAULT'::character varying)::text])))),
    CONSTRAINT room_allocation_check CHECK ((ends_at > starts_at)),
    CONSTRAINT room_allocation_check1 CHECK (((actual_end IS NULL) OR ((actual_start IS NOT NULL) AND (actual_end >= actual_start)))),
    CONSTRAINT room_allocation_state_check CHECK (((state)::text = ANY (ARRAY[('RESERVED'::character varying)::text, ('OCCUPIED'::character varying)::text, ('FINISHED'::character varying)::text, ('RELEASED'::character varying)::text])))
);


--
-- Name: TABLE room_allocation; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.room_allocation IS 'Mỗi chặng giữ/sử dụng phòng của booking; bảo toàn lịch sử đổi phòng.';


--
-- Name: COLUMN room_allocation.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN room_allocation.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.branch_id IS 'Cùng cơ sở với booking và phòng';


--
-- Name: COLUMN room_allocation.booking_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.booking_id IS 'Booking';


--
-- Name: COLUMN room_allocation.room_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.room_id IS 'Phòng';


--
-- Name: COLUMN room_allocation.starts_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.starts_at IS 'Đầu khoảng giữ phòng';


--
-- Name: COLUMN room_allocation.ends_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.ends_at IS 'Cuối khoảng giữ phòng';


--
-- Name: COLUMN room_allocation.actual_start; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.actual_start IS 'Vào phòng thực tế';


--
-- Name: COLUMN room_allocation.actual_end; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.actual_end IS 'Rời phòng thực tế';


--
-- Name: COLUMN room_allocation.state; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.state IS 'RESERVED/OCCUPIED/FINISHED/RELEASED';


--
-- Name: COLUMN room_allocation.change_reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.change_reason IS 'Lý do chuyển/sửa';


--
-- Name: COLUMN room_allocation.change_cause; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.change_cause IS 'CUSTOMER/BRANCH_FAULT';


--
-- Name: COLUMN room_allocation.created_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.created_by IS 'Người thực hiện';


--
-- Name: COLUMN room_allocation.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.room_allocation.created_at IS 'Thời điểm tạo';


--
-- Name: room_operating_status_history; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.room_operating_status_history AS
 SELECT t11_id AS id,
    t11_room_id AS room_id,
    t11_branch_id AS branch_id,
    t11_previous_status AS previous_status,
    t11_new_status AS new_status,
    t11_reason AS reason,
    t11_expected_ready_at AS expected_ready_at,
    t11_changed_by AS changed_by,
    t11_changed_at AS changed_at
   FROM gcmb.administration_records
  WHERE (t11_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: room_qr_session; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.room_qr_session AS
 SELECT t4_id AS id,
    t4_booking_id AS booking_id,
    t4_allocation_id AS allocation_id,
    t4_token_hash AS token_hash,
    t4_expires_at AS expires_at,
    t4_revoked_at AS revoked_at,
    t4_created_at AS created_at
   FROM gcmb.inventory_records
  WHERE (t4_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: room_type; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.room_type AS
 SELECT t7_id AS id,
    t7_code AS code,
    t7_name AS name,
    t7_mode AS mode,
    t7_capacity AS capacity,
    t7_description AS description,
    t7_active AS active,
    t7_created_at AS created_at
   FROM gcmb.administration_records
  WHERE (t7_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: salary_advance; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.salary_advance AS
 SELECT t10_id AS id,
    t10_employee_id AS employee_id,
    t10_period_id AS period_id,
    t10_branch_id AS branch_id,
    t10_amount AS amount,
    t10_status AS status,
    t10_paid_at AS paid_at,
    t10_processed_by AS processed_by,
    t10_external_reference AS external_reference,
    t10_idempotency_key AS idempotency_key,
    t10_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t10_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: salary_payment; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.salary_payment AS
 SELECT t12_id AS id,
    t12_payroll_entry_id AS payroll_entry_id,
    t12_amount AS amount,
    t12_status AS status,
    t12_paid_at AS paid_at,
    t12_external_reference AS external_reference,
    t12_failure_reason AS failure_reason,
    t12_processed_by AS processed_by,
    t12_idempotency_key AS idempotency_key,
    t12_created_at AS created_at,
    t12_batch_id AS batch_id
   FROM gcmb.workforce_records
  WHERE (t12_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: salary_payment_batch; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.salary_payment_batch AS
 SELECT t14_id AS id,
    t14_payroll_period_id AS payroll_period_id,
    t14_branch_id AS branch_id,
    t14_payment_date AS payment_date,
    t14_bank_name AS bank_name,
    t14_external_reference AS external_reference,
    t14_created_by AS created_by,
    t14_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t14_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: salary_payment_batch_evidence; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.salary_payment_batch_evidence AS
 SELECT t15_batch_id AS batch_id,
    t15_object_key AS object_key,
    t15_original_name AS original_name,
    t15_mime_type AS mime_type,
    t15_byte_size AS byte_size,
    t15_sha256 AS sha256,
    t15_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t15_batch_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: salary_payment_evidence; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.salary_payment_evidence AS
 SELECT t13_payment_id AS payment_id,
    t13_object_key AS object_key,
    t13_original_name AS original_name,
    t13_mime_type AS mime_type,
    t13_byte_size AS byte_size,
    t13_sha256 AS sha256,
    t13_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t13_payment_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: scheduled_shift; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.scheduled_shift (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    template_id uuid NOT NULL,
    work_date date NOT NULL,
    starts_at timestamp with time zone NOT NULL,
    ends_at timestamp with time zone NOT NULL,
    capacity integer NOT NULL,
    status character varying(20) NOT NULL,
    created_by uuid NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT scheduled_shift_check CHECK (((ends_at > starts_at) AND (capacity > 0))),
    CONSTRAINT scheduled_shift_status_check CHECK (((status)::text = ANY (ARRAY[('OPEN'::character varying)::text, ('CLOSED'::character varying)::text, ('CANCELLED'::character varying)::text])))
);


--
-- Name: TABLE scheduled_shift; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.scheduled_shift IS 'Ca được mở theo ngày tại cơ sở; không chứa employee_id.';


--
-- Name: COLUMN scheduled_shift.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN scheduled_shift.branch_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.branch_id IS 'Cơ sở';


--
-- Name: COLUMN scheduled_shift.template_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.template_id IS 'Ca';


--
-- Name: COLUMN scheduled_shift.work_date; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.work_date IS 'Ngày công địa phương';


--
-- Name: COLUMN scheduled_shift.starts_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.starts_at IS 'Đầu ca thực tế đã quy đổi múi giờ';


--
-- Name: COLUMN scheduled_shift.ends_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.ends_at IS 'Cuối ca';


--
-- Name: COLUMN scheduled_shift.capacity; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.capacity IS 'Số người được đăng ký';


--
-- Name: COLUMN scheduled_shift.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.status IS 'OPEN/CLOSED/CANCELLED';


--
-- Name: COLUMN scheduled_shift.created_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.created_by IS 'QLCS';


--
-- Name: COLUMN scheduled_shift.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.scheduled_shift.created_at IS 'Thời điểm tạo';


--
-- Name: shift_assignment; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.shift_assignment (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    shift_id uuid NOT NULL,
    employee_id uuid NOT NULL,
    source character varying(20) NOT NULL,
    status character varying(20) NOT NULL,
    assigned_by uuid NOT NULL,
    cancelled_at timestamp with time zone,
    reason text,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT shift_assignment_source_check CHECK (((source)::text = ANY (ARRAY[('SELF'::character varying)::text, ('MANAGER'::character varying)::text]))),
    CONSTRAINT shift_assignment_status_check CHECK (((status)::text = ANY (ARRAY[('CONFIRMED'::character varying)::text, ('CANCELLED'::character varying)::text])))
);


--
-- Name: TABLE shift_assignment; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.shift_assignment IS 'Một bảng cho đăng ký tự động và phân ca bởi QLCS.';


--
-- Name: COLUMN shift_assignment.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN shift_assignment.shift_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.shift_id IS 'Ca';


--
-- Name: COLUMN shift_assignment.employee_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.employee_id IS 'Nhân viên';


--
-- Name: COLUMN shift_assignment.source; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.source IS 'SELF/MANAGER';


--
-- Name: COLUMN shift_assignment.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.status IS 'CONFIRMED/CANCELLED';


--
-- Name: COLUMN shift_assignment.assigned_by; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.assigned_by IS 'Người đăng ký/phân công';


--
-- Name: COLUMN shift_assignment.cancelled_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.cancelled_at IS 'Hủy phân công';


--
-- Name: COLUMN shift_assignment.reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.reason IS 'Lý do thay đổi';


--
-- Name: COLUMN shift_assignment.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.shift_assignment.created_at IS 'Thời điểm tạo';


--
-- Name: shift_cash_dispatch; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.shift_cash_dispatch (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    business_date date NOT NULL,
    shift_number smallint NOT NULL,
    expected_amount numeric(18,0) NOT NULL,
    actual_amount numeric(18,0) NOT NULL,
    variance numeric(18,0) GENERATED ALWAYS AS ((actual_amount - expected_amount)) STORED,
    source_revision uuid NOT NULL,
    source_snapshot jsonb NOT NULL,
    note text DEFAULT ''::text NOT NULL,
    status character varying(20) NOT NULL,
    handed_by uuid NOT NULL,
    handed_at timestamp with time zone DEFAULT clock_timestamp() NOT NULL,
    resolved_by uuid,
    resolved_at timestamp with time zone,
    resolution text DEFAULT ''::text NOT NULL,
    CONSTRAINT shift_cash_dispatch_actual_amount_check CHECK ((actual_amount >= (0)::numeric)),
    CONSTRAINT shift_cash_dispatch_check CHECK ((((actual_amount = expected_amount) AND ((status)::text = 'MATCHED'::text)) OR ((actual_amount <> expected_amount) AND ((status)::text = ANY (ARRAY[('DISCREPANCY'::character varying)::text, ('RESOLVED'::character varying)::text])) AND (length(TRIM(BOTH FROM note)) > 0)))),
    CONSTRAINT shift_cash_dispatch_check1 CHECK (((((status)::text = 'RESOLVED'::text) AND (resolved_by IS NOT NULL) AND (resolved_at IS NOT NULL) AND (length(TRIM(BOTH FROM resolution)) > 0)) OR (((status)::text <> 'RESOLVED'::text) AND (resolved_by IS NULL) AND (resolved_at IS NULL) AND (resolution = ''::text)))),
    CONSTRAINT shift_cash_dispatch_note_check CHECK ((length(note) <= 2000)),
    CONSTRAINT shift_cash_dispatch_resolution_check CHECK ((length(resolution) <= 2000)),
    CONSTRAINT shift_cash_dispatch_shift_number_check CHECK (((shift_number >= 1) AND (shift_number <= 4))),
    CONSTRAINT shift_cash_dispatch_status_check CHECK (((status)::text = ANY (ARRAY[('MATCHED'::character varying)::text, ('DISCREPANCY'::character varying)::text, ('RESOLVED'::character varying)::text])))
);


--
-- Name: shift_cash_handover; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.shift_cash_handover (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    branch_id uuid NOT NULL,
    business_date date NOT NULL,
    shift_number smallint NOT NULL,
    expected_amount numeric(18,0) NOT NULL,
    actual_amount numeric(18,0) NOT NULL,
    variance numeric(18,0) GENERATED ALWAYS AS ((actual_amount - expected_amount)) STORED,
    source_revision uuid NOT NULL,
    source_snapshot jsonb NOT NULL,
    note text DEFAULT ''::text NOT NULL,
    status character varying(20) NOT NULL,
    received_by uuid NOT NULL,
    received_at timestamp with time zone DEFAULT clock_timestamp() NOT NULL,
    resolved_by uuid,
    resolved_at timestamp with time zone,
    resolution text DEFAULT ''::text NOT NULL,
    CONSTRAINT shift_cash_handover_actual_amount_check CHECK ((actual_amount >= (0)::numeric)),
    CONSTRAINT shift_cash_handover_check CHECK ((((actual_amount = expected_amount) AND ((status)::text = 'MATCHED'::text)) OR ((actual_amount <> expected_amount) AND ((status)::text = ANY (ARRAY[('DISCREPANCY'::character varying)::text, ('RESOLVED'::character varying)::text])) AND (length(TRIM(BOTH FROM note)) > 0)))),
    CONSTRAINT shift_cash_handover_check1 CHECK (((((status)::text = 'RESOLVED'::text) AND (resolved_by IS NOT NULL) AND (resolved_at IS NOT NULL) AND (length(TRIM(BOTH FROM resolution)) > 0)) OR (((status)::text <> 'RESOLVED'::text) AND (resolved_by IS NULL) AND (resolved_at IS NULL) AND (resolution = ''::text)))),
    CONSTRAINT shift_cash_handover_note_check CHECK ((length(note) <= 2000)),
    CONSTRAINT shift_cash_handover_resolution_check CHECK ((length(resolution) <= 2000)),
    CONSTRAINT shift_cash_handover_shift_number_check CHECK (((shift_number >= 1) AND (shift_number <= 4))),
    CONSTRAINT shift_cash_handover_status_check CHECK (((status)::text = ANY (ARRAY[('MATCHED'::character varying)::text, ('DISCREPANCY'::character varying)::text, ('RESOLVED'::character varying)::text])))
);


--
-- Name: shift_template; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.shift_template AS
 SELECT t1_id AS id,
    t1_code AS code,
    t1_start_minute AS start_minute,
    t1_end_minute AS end_minute,
    t1_created_at AS created_at
   FROM gcmb.workforce_records
  WHERE (t1_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: source_import_batch; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.source_import_batch AS
 SELECT t25_id AS id,
    t25_branch_id AS branch_id,
    t25_source_system AS source_system,
    t25_source_file AS source_file,
    t25_source_sha256 AS source_sha256,
    t25_period_start AS period_start,
    t25_period_end AS period_end,
    t25_row_count AS row_count,
    t25_imported_at AS imported_at
   FROM gcmb.finance_records
  WHERE (t25_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: source_import_record; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.source_import_record AS
 SELECT t26_id AS id,
    t26_batch_id AS batch_id,
    t26_branch_id AS branch_id,
    t26_record_type AS record_type,
    t26_source_sheet AS source_sheet,
    t26_source_row AS source_row,
    t26_business_date AS business_date,
    t26_source_key AS source_key,
    t26_payload AS payload,
    t26_imported_at AS imported_at
   FROM gcmb.finance_records
  WHERE (t26_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: stock_balance; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.stock_balance (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    inventory_item_id uuid NOT NULL,
    quantity numeric(18,3) NOT NULL,
    minimum_quantity numeric(18,3) NOT NULL,
    version bigint NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT stock_balance_check CHECK (((quantity >= (0)::numeric) AND (minimum_quantity >= (0)::numeric) AND (version >= 0)))
);


--
-- Name: TABLE stock_balance; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.stock_balance IS 'Số dư tồn kho có khóa dòng; tổng hợp đối chiếu từ stock_movement.';


--
-- Name: COLUMN stock_balance.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_balance.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN stock_balance.inventory_item_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_balance.inventory_item_id IS 'Một số dư mỗi mặt hàng thuộc cơ sở';


--
-- Name: COLUMN stock_balance.quantity; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_balance.quantity IS 'Tồn hiện tại';


--
-- Name: COLUMN stock_balance.minimum_quantity; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_balance.minimum_quantity IS 'Ngưỡng thấp';


--
-- Name: COLUMN stock_balance.version; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_balance.version IS 'Optimistic lock';


--
-- Name: COLUMN stock_balance.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_balance.created_at IS 'Thời điểm tạo';


--
-- Name: stock_movement; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.stock_movement (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    inventory_item_id uuid NOT NULL,
    kind character varying(20) NOT NULL,
    quantity_delta numeric(18,3) NOT NULL,
    quantity_before numeric(18,3) NOT NULL,
    quantity_after numeric(18,3) NOT NULL,
    unit_cost numeric(18,0),
    receipt_line_id uuid,
    order_line_id uuid,
    reverses_id uuid,
    reason text NOT NULL,
    actor_id uuid NOT NULL,
    idempotency_key character varying(100) NOT NULL,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    evidence_object_key character varying(255),
    evidence_original_name character varying(200),
    evidence_mime_type character varying(100),
    occurred_at timestamp with time zone,
    CONSTRAINT stock_movement_check CHECK (((quantity_after = (quantity_before + quantity_delta)) AND (quantity_after >= (0)::numeric) AND (quantity_before >= (0)::numeric))),
    CONSTRAINT stock_movement_check1 CHECK ((((kind)::text <> 'RECEIPT'::text) OR ((receipt_line_id IS NOT NULL) AND (quantity_delta > (0)::numeric)))),
    CONSTRAINT stock_movement_check2 CHECK ((((kind)::text <> 'SALE'::text) OR ((order_line_id IS NOT NULL) AND (quantity_delta < (0)::numeric)))),
    CONSTRAINT stock_movement_kind_check CHECK (((kind)::text = ANY (ARRAY[('OPENING'::character varying)::text, ('RECEIPT'::character varying)::text, ('SALE'::character varying)::text, ('ADJUSTMENT'::character varying)::text, ('RETURN'::character varying)::text]))),
    CONSTRAINT stock_movement_quantity_delta_check CHECK ((quantity_delta <> (0)::numeric))
);


--
-- Name: TABLE stock_movement; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.stock_movement IS 'Sổ kho append-only: đầu kỳ, nhập, bán, điều chỉnh hoặc hoàn hàng thực tế.';


--
-- Name: COLUMN stock_movement.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN stock_movement.inventory_item_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.inventory_item_id IS 'Hàng tồn';


--
-- Name: COLUMN stock_movement.kind; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.kind IS 'OPENING/RECEIPT/SALE/ADJUSTMENT/RETURN';


--
-- Name: COLUMN stock_movement.quantity_delta; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.quantity_delta IS 'Biến động có dấu';


--
-- Name: COLUMN stock_movement.quantity_before; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.quantity_before IS 'Trước';


--
-- Name: COLUMN stock_movement.quantity_after; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.quantity_after IS 'Sau';


--
-- Name: COLUMN stock_movement.unit_cost; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.unit_cost IS 'Giá vốn nếu có';


--
-- Name: COLUMN stock_movement.receipt_line_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.receipt_line_id IS 'Dòng nhập nguồn';


--
-- Name: COLUMN stock_movement.order_line_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.order_line_id IS 'Dòng bán nguồn';


--
-- Name: COLUMN stock_movement.reverses_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.reverses_id IS 'Dòng bị đảo nếu có';


--
-- Name: COLUMN stock_movement.reason; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.reason IS 'Lý do';


--
-- Name: COLUMN stock_movement.actor_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.actor_id IS 'Người ghi';


--
-- Name: COLUMN stock_movement.idempotency_key; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.idempotency_key IS 'Chống ghi kho hai lần';


--
-- Name: COLUMN stock_movement.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.stock_movement.created_at IS 'Thời điểm tạo';


--
-- Name: stock_receipt; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.stock_receipt AS
 SELECT t5_id AS id,
    t5_branch_id AS branch_id,
    t5_code AS code,
    t5_supplier_name AS supplier_name,
    t5_supplier_invoice AS supplier_invoice,
    t5_expense_id AS expense_id,
    t5_received_at AS received_at,
    t5_status AS status,
    t5_posted_by AS posted_by,
    t5_posted_at AS posted_at,
    t5_created_at AS created_at,
    t5_evidence_object_key AS evidence_object_key,
    t5_evidence_original_name AS evidence_original_name,
    t5_evidence_mime_type AS evidence_mime_type,
    t5_receipt_name AS receipt_name
   FROM gcmb.inventory_records
  WHERE (t5_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: stock_receipt_line; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.stock_receipt_line AS
 SELECT t6_id AS id,
    t6_receipt_id AS receipt_id,
    t6_branch_id AS branch_id,
    t6_inventory_item_id AS inventory_item_id,
    t6_quantity AS quantity,
    t6_unit_cost AS unit_cost,
    t6_created_at AS created_at,
    t6_expiry_date AS expiry_date
   FROM gcmb.inventory_records
  WHERE (t6_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: tax_invoice_read; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.tax_invoice_read AS
 SELECT t10_booking_id AS booking_id,
    t10_user_id AS user_id,
    t10_read_at AS read_at
   FROM gcmb.booking_records
  WHERE (t10_booking_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: tax_invoice_request; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.tax_invoice_request AS
 SELECT t9_booking_id AS booking_id,
    t9_buyer_name AS buyer_name,
    t9_tax_code AS tax_code,
    t9_buyer_address AS buyer_address,
    t9_contact_email AS contact_email,
    t9_status AS status,
    t9_note AS note,
    t9_delivery_result AS delivery_result,
    t9_version AS version,
    t9_created_by AS created_by,
    t9_updated_by AS updated_by,
    t9_created_at AS created_at,
    t9_updated_at AS updated_at
   FROM gcmb.booking_records
  WHERE (t9_booking_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: unit; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.unit AS
 SELECT t1_id AS id,
    t1_code AS code,
    t1_name AS name,
    t1_created_at AS created_at
   FROM gcmb.inventory_records
  WHERE (t1_id IS NOT NULL)
  WITH LOCAL CHECK OPTION;


--
-- Name: user_account; Type: TABLE; Schema: gcmb; Owner: -
--

CREATE TABLE gcmb.user_account (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    username character varying(100) NOT NULL,
    email character varying(254) NOT NULL,
    password_hash text NOT NULL,
    role_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    failed_login_count integer NOT NULL,
    locked_until timestamp with time zone,
    last_login_at timestamp with time zone,
    password_changed_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP NOT NULL,
    branch_id uuid,
    CONSTRAINT user_account_failed_login_count_check CHECK ((failed_login_count >= 0)),
    CONSTRAINT user_account_status_check CHECK (((status)::text = ANY (ARRAY[('ACTIVE'::character varying)::text, ('LOCKED'::character varying)::text, ('REVOKED'::character varying)::text])))
);


--
-- Name: TABLE user_account; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON TABLE gcmb.user_account IS 'Tài khoản nhân sự nội bộ; một vai trò hiện hành theo SRS.';


--
-- Name: COLUMN user_account.id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.id IS 'Khóa chính kỹ thuật';


--
-- Name: COLUMN user_account.username; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.username IS 'Tên đăng nhập, unique không phân biệt hoa thường';


--
-- Name: COLUMN user_account.email; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.email IS 'Email khôi phục';


--
-- Name: COLUMN user_account.password_hash; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.password_hash IS 'Chỉ lưu mật khẩu đã băm';


--
-- Name: COLUMN user_account.role_id; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.role_id IS 'Vai trò hiện hành';


--
-- Name: COLUMN user_account.status; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.status IS 'ACTIVE/LOCKED/REVOKED';


--
-- Name: COLUMN user_account.failed_login_count; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.failed_login_count IS 'Số lần đăng nhập sai';


--
-- Name: COLUMN user_account.locked_until; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.locked_until IS 'Thời điểm hết khóa tạm';


--
-- Name: COLUMN user_account.last_login_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.last_login_at IS 'Lần đăng nhập cuối';


--
-- Name: COLUMN user_account.password_changed_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.password_changed_at IS 'Lần đổi mật khẩu cuối';


--
-- Name: COLUMN user_account.created_at; Type: COMMENT; Schema: gcmb; Owner: -
--

COMMENT ON COLUMN gcmb.user_account.created_at IS 'Thời điểm tạo';


--
-- Name: v_account_balance; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.v_account_balance AS
 SELECT a.id,
    a.code,
    a.branch_id,
    COALESCE(sum(e.amount_signed), (0)::numeric) AS balance
   FROM (gcmb.financial_account a
     LEFT JOIN ( SELECT financial_entry.account_id,
            financial_entry.amount_signed
           FROM gcmb.financial_entry
        UNION ALL
         SELECT cash_handover_movement.account_id,
            cash_handover_movement.amount
           FROM gcmb.cash_handover_movement
        UNION ALL
         SELECT daily_till_movement.account_id,
            daily_till_movement.amount
           FROM gcmb.daily_till_movement
        UNION ALL
         SELECT drawer_funding_movement.account_id,
            drawer_funding_movement.amount
           FROM gcmb.drawer_funding_movement
        UNION ALL
         SELECT a_1.id,
            p.amount
           FROM (gcmb.payment p
             JOIN gcmb.financial_account a_1 ON (((a_1.branch_id = p.branch_id) AND ((a_1.kind)::text = 'CASH_DRAWER'::text) AND a_1.active)))
          WHERE (((p.method)::text = 'CASH'::text) AND (NOT (EXISTS ( SELECT 1
                   FROM (gcmb.financial_transaction t
                     JOIN gcmb.financial_entry e_1 ON ((e_1.transaction_id = t.id)))
                  WHERE (t.payment_id = p.id)))))) e ON ((e.account_id = a.id)))
  GROUP BY a.id, a.code, a.branch_id;


--
-- Name: v_bill_balance; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.v_bill_balance AS
 SELECT id,
    booking_id,
    net_amount,
    COALESCE(( SELECT sum(e.amount) AS sum
           FROM gcmb.deposit_entry e
          WHERE ((e.bill_id = b.id) AND ((e.kind)::text = 'APPLY'::text))), (0)::numeric) AS deposit_applied,
    COALESCE(( SELECT sum(p.amount) AS sum
           FROM gcmb.payment p
          WHERE ((p.bill_id = b.id) AND ((p.purpose)::text = 'BILL'::text) AND (NOT (EXISTS ( SELECT 1
                   FROM gcmb.checkout_cash_reclassification c
                  WHERE (c.payment_id = p.id)))))), (0)::numeric) AS payments,
    ((((net_amount + checkout_rounding_adjustment) + COALESCE(( SELECT sum(x.amount_signed) AS sum
           FROM gcmb.business_adjustment x
          WHERE (x.bill_id = b.id)), (0)::numeric)) - COALESCE(( SELECT sum(e.amount) AS sum
           FROM gcmb.deposit_entry e
          WHERE ((e.bill_id = b.id) AND ((e.kind)::text = 'APPLY'::text))), (0)::numeric)) - COALESCE(( SELECT sum(p.amount) AS sum
           FROM gcmb.payment p
          WHERE ((p.bill_id = b.id) AND ((p.purpose)::text = 'BILL'::text) AND (NOT (EXISTS ( SELECT 1
                   FROM gcmb.checkout_cash_reclassification c
                  WHERE (c.payment_id = p.id)))))), (0)::numeric)) AS remaining_due
   FROM gcmb.bill b;


--
-- Name: v_cash_variance_alert; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.v_cash_variance_alert AS
 SELECT id,
    branch_id,
    business_date,
    variance,
    explanation,
    status
   FROM gcmb.daily_cash_closing
  WHERE ((variance <> (0)::numeric) AND ((status)::text <> 'RECONCILED'::text));


--
-- Name: v_deposit_balance; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.v_deposit_balance AS
 SELECT d.id,
    d.booking_id,
    COALESCE(sum(
        CASE
            WHEN ((e.kind)::text = 'RECEIVE'::text) THEN e.amount
            ELSE (- e.amount)
        END), (0)::numeric) AS balance
   FROM (gcmb.deposit d
     LEFT JOIN gcmb.deposit_entry e ON ((e.deposit_id = d.id)))
  GROUP BY d.id, d.booking_id;


--
-- Name: v_expense_recognition; Type: VIEW; Schema: gcmb; Owner: -
--

CREATE VIEW gcmb.v_expense_recognition AS
 SELECT r.id AS request_id,
    r.branch_id,
    r.category_id,
    r.category_type,
    r.recognition_mode,
    (date_trunc('month'::text, (r.expense_on)::timestamp with time zone))::date AS period_month,
    NULL::integer AS seq,
    (r.amount)::numeric AS amount
   FROM gcmb.finance_expense_request r
  WHERE (((r.status)::text = 'PAID'::text) AND ((r.recognition_mode)::text = 'IMMEDIATE'::text) AND (NOT (EXISTS ( SELECT 1
           FROM gcmb.finance_recurring_expense_period p
          WHERE ((p.request_id = r.id) AND ((p.status)::text = 'PAID'::text))))))
UNION ALL
 SELECT r.id AS request_id,
    p.branch_id,
    p.category_id,
    r.category_type,
    r.recognition_mode,
    p.period_month,
    NULL::integer AS seq,
    (r.amount)::numeric AS amount
   FROM (gcmb.finance_recurring_expense_period p
     JOIN gcmb.finance_expense_request r ON ((r.id = p.request_id)))
  WHERE (((p.status)::text = 'PAID'::text) AND ((r.status)::text = 'PAID'::text) AND ((r.recognition_mode)::text = 'IMMEDIATE'::text))
UNION ALL
 SELECT r.id AS request_id,
    a.branch_id,
    a.category_id,
    r.category_type,
    r.recognition_mode,
    a.period_month,
    a.seq,
    (a.amount)::numeric AS amount
   FROM (gcmb.finance_expense_allocation a
     JOIN gcmb.finance_expense_request r ON ((r.id = a.request_id)))
  WHERE (((r.status)::text = 'PAID'::text) AND ((r.recognition_mode)::text = 'ALLOCATED'::text) AND ((a.status)::text = 'SCHEDULED'::text));


--
-- Name: flyway_schema_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.flyway_schema_history (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


--
-- Name: advance_application id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.advance_application ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: advance_application created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.advance_application ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: asset id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: asset created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: asset active; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset ALTER COLUMN active SET DEFAULT true;


--
-- Name: asset_category id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_category ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: asset_category created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_category ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: asset_category description; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_category ALTER COLUMN description SET DEFAULT ''::character varying;


--
-- Name: asset_incident id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_incident ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: asset_incident created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_incident ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: asset_incident severity; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_incident ALTER COLUMN severity SET DEFAULT 'MEDIUM'::character varying;


--
-- Name: asset_incident priority; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_incident ALTER COLUMN priority SET DEFAULT 'NORMAL'::character varying;


--
-- Name: asset_incident_progress id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_incident_progress ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: asset_incident_progress created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_incident_progress ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: asset_repair id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_repair ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: asset_repair created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_repair ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: asset_transfer id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_transfer ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: asset_transfer created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.asset_transfer ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: attachment id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attachment ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: attachment created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attachment ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: audit_event id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.audit_event ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: audit_event created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.audit_event ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: auth_token id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.auth_token ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: auth_token created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.auth_token ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: auth_token failed_attempts; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.auth_token ALTER COLUMN failed_attempts SET DEFAULT 0;


--
-- Name: bill id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: bill created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: bill inspection_note; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill ALTER COLUMN inspection_note SET DEFAULT ''::text;


--
-- Name: bill planned_cash; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill ALTER COLUMN planned_cash SET DEFAULT 0;


--
-- Name: bill planned_cash_tendered; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill ALTER COLUMN planned_cash_tendered SET DEFAULT 0;


--
-- Name: bill checkout_rounding_adjustment; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill ALTER COLUMN checkout_rounding_adjustment SET DEFAULT 0;


--
-- Name: bill_line id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill_line ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: bill_line created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bill_line ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: booking_combo_item id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_combo_item ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: booking_combo_item created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_combo_item ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: booking_event id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_event ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: booking_event created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_event ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: booking_hourly_meter id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_hourly_meter ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: booking_hourly_meter status; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_hourly_meter ALTER COLUMN status SET DEFAULT 'RUNNING'::character varying;


--
-- Name: branch id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: branch created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: branch notes; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch ALTER COLUMN notes SET DEFAULT ''::text;


--
-- Name: branch status_reason; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch ALTER COLUMN status_reason SET DEFAULT ''::text;


--
-- Name: branch updated_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: branch_payroll_submission submitted_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch_payroll_submission ALTER COLUMN submitted_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: cash_closing_notification created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_notification ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: cash_closing_report_revision submitted_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_report_revision ALTER COLUMN submitted_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: cash_drawer_remittance id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_remittance ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: cash_drawer_remittance created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_remittance ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: cash_drawer_remittance full_sweep; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_remittance ALTER COLUMN full_sweep SET DEFAULT false;


--
-- Name: cash_reconciliation id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_reconciliation ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: cash_reconciliation created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_reconciliation ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: checkout_cash_reclassification reason; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.checkout_cash_reclassification ALTER COLUMN reason SET DEFAULT 'Tiền mặt checkout cũ được chuyển về phân bổ tạm bởi V13'::text;


--
-- Name: checkout_cash_reclassification created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.checkout_cash_reclassification ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: combo id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: combo created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: combo day_group; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN day_group SET DEFAULT 'ALL'::character varying;


--
-- Name: combo minute_from; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN minute_from SET DEFAULT 0;


--
-- Name: combo minute_to; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN minute_to SET DEFAULT 1440;


--
-- Name: combo min_guests; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN min_guests SET DEFAULT 1;


--
-- Name: combo included_description; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN included_description SET DEFAULT ''::text;


--
-- Name: combo priority; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN priority SET DEFAULT 100;


--
-- Name: combo included_fnb_quantity; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN included_fnb_quantity SET DEFAULT 0;


--
-- Name: combo included_food_quantity; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo ALTER COLUMN included_food_quantity SET DEFAULT 0;


--
-- Name: combo_item id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo_item ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: combo_item created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.combo_item ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: employee_attendance_closing closed_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_attendance_closing ALTER COLUMN closed_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: expense id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: expense created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: expense_approval id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_approval ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: expense_approval created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_approval ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: expense_category id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_category ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: expense_category created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_category ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: expense_evidence id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_evidence ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: expense_evidence created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_evidence ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: expense_line id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_line ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: expense_line created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_line ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: expense_payment id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_payment ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: expense_payment created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.expense_payment ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: export_job id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.export_job ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: export_job created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.export_job ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_attachment id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_attachment ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_attachment created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_attachment ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_expense_allocation id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_allocation ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_expense_allocation status; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_allocation ALTER COLUMN status SET DEFAULT 'SCHEDULED'::character varying;


--
-- Name: finance_expense_allocation created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_allocation ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_expense_category id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_expense_category description; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN description SET DEFAULT ''::character varying;


--
-- Name: finance_expense_category active; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN active SET DEFAULT true;


--
-- Name: finance_expense_category created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_expense_category updated_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_expense_category cost_type; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN cost_type SET DEFAULT 'OPEX'::character varying;


--
-- Name: finance_expense_category category_group; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN category_group SET DEFAULT 'OTHER'::character varying;


--
-- Name: finance_expense_category cost_nature; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN cost_nature SET DEFAULT 'VARIABLE'::character varying;


--
-- Name: finance_expense_category recognition_mode; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN recognition_mode SET DEFAULT 'IMMEDIATE'::character varying;


--
-- Name: finance_expense_category invoice_required; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN invoice_required SET DEFAULT false;


--
-- Name: finance_expense_category reimbursement_allowed; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_category ALTER COLUMN reimbursement_allowed SET DEFAULT true;


--
-- Name: finance_expense_request id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_request ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_expense_request requested_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_request ALTER COLUMN requested_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_expense_request category_type; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_request ALTER COLUMN category_type SET DEFAULT 'OPEX'::character varying;


--
-- Name: finance_expense_request recognition_mode; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_request ALTER COLUMN recognition_mode SET DEFAULT 'IMMEDIATE'::character varying;


--
-- Name: finance_expense_request origin; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_expense_request ALTER COLUMN origin SET DEFAULT 'BRANCH_MANAGER'::character varying;


--
-- Name: finance_fund_transfer id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_fund_transfer ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_fund_transfer sent_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_fund_transfer ALTER COLUMN sent_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_recurring_expense id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_recurring_expense reminder_days; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense ALTER COLUMN reminder_days SET DEFAULT 3;


--
-- Name: finance_recurring_expense status; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense ALTER COLUMN status SET DEFAULT 'ACTIVE'::character varying;


--
-- Name: finance_recurring_expense created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_recurring_expense updated_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_recurring_expense_notice id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense_notice ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_recurring_expense_notice created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense_notice ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_recurring_expense_period id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense_period ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_recurring_expense_period status; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense_period ALTER COLUMN status SET DEFAULT 'PENDING'::character varying;


--
-- Name: finance_recurring_expense_period created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense_period ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_recurring_expense_period updated_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_recurring_expense_period ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_request_history id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_request_history ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: finance_request_history note; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_request_history ALTER COLUMN note SET DEFAULT ''::character varying;


--
-- Name: finance_request_history created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_request_history ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: finance_request_stock_receipt active; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_request_stock_receipt ALTER COLUMN active SET DEFAULT true;


--
-- Name: fund_transfer id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fund_transfer ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: fund_transfer created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fund_transfer ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: inventory_item id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_item ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: inventory_item created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_item ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: inventory_item category; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_item ALTER COLUMN category SET DEFAULT 'Chưa phân nhóm'::character varying;


--
-- Name: menu_item id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.menu_item ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: menu_item created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.menu_item ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: operating_policy id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.operating_policy ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: operating_policy changed_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.operating_policy ALTER COLUMN changed_at SET DEFAULT clock_timestamp();


--
-- Name: payment_request id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment_request ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: payment_request created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment_request ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: payroll_calendar_year confirmed_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_calendar_year ALTER COLUMN confirmed_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: payroll_component id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_component ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: payroll_component created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_component ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: payroll_entry id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_entry ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: payroll_entry created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_entry ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: payroll_setting created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_setting ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: permission id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.permission ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: permission created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.permission ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: price_rule id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.price_rule ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: price_rule created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.price_rule ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: price_rule version; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.price_rule ALTER COLUMN version SET DEFAULT 1;


--
-- Name: price_rule weekdays; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.price_rule ALTER COLUMN weekdays SET DEFAULT ARRAY[(1)::smallint, (2)::smallint, (3)::smallint, (4)::smallint, (5)::smallint, (6)::smallint, (7)::smallint];


--
-- Name: refund_request id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.refund_request ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: refund_request created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.refund_request ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: role id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.role ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: role created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.role ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: role_permission id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.role_permission ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: role_permission created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.role_permission ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: room_operating_status_history id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_operating_status_history ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: room_operating_status_history reason; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_operating_status_history ALTER COLUMN reason SET DEFAULT ''::text;


--
-- Name: room_operating_status_history changed_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_operating_status_history ALTER COLUMN changed_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: room_qr_session id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_qr_session ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: room_qr_session created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_qr_session ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: room_type id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_type ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: room_type created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_type ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: salary_advance id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.salary_advance ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: salary_advance created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.salary_advance ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: salary_payment id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.salary_payment ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: salary_payment created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.salary_payment ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: salary_payment_batch created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.salary_payment_batch ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: salary_payment_batch_evidence created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.salary_payment_batch_evidence ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: salary_payment_evidence created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.salary_payment_evidence ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: shift_template id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_template ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: shift_template created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_template ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: source_import_batch id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.source_import_batch ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: source_import_batch imported_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.source_import_batch ALTER COLUMN imported_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: source_import_record id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.source_import_record ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: source_import_record imported_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.source_import_record ALTER COLUMN imported_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: stock_receipt id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_receipt ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: stock_receipt created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_receipt ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: stock_receipt receipt_name; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_receipt ALTER COLUMN receipt_name SET DEFAULT 'Phiếu nhập kho'::character varying;


--
-- Name: stock_receipt_line id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_receipt_line ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: stock_receipt_line created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_receipt_line ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: tax_invoice_read read_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.tax_invoice_read ALTER COLUMN read_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: tax_invoice_request status; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.tax_invoice_request ALTER COLUMN status SET DEFAULT 'REQUESTED'::character varying;


--
-- Name: tax_invoice_request note; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.tax_invoice_request ALTER COLUMN note SET DEFAULT ''::character varying;


--
-- Name: tax_invoice_request delivery_result; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.tax_invoice_request ALTER COLUMN delivery_result SET DEFAULT ''::character varying;


--
-- Name: tax_invoice_request version; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.tax_invoice_request ALTER COLUMN version SET DEFAULT 0;


--
-- Name: tax_invoice_request created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.tax_invoice_request ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: tax_invoice_request updated_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.tax_invoice_request ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: unit id; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.unit ALTER COLUMN id SET DEFAULT gen_random_uuid();


--
-- Name: unit created_at; Type: DEFAULT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.unit ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;


--
-- Name: attendance attendance_assignment_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance
    ADD CONSTRAINT attendance_assignment_id_key UNIQUE (assignment_id);


--
-- Name: attendance_issue attendance_issue_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_issue
    ADD CONSTRAINT attendance_issue_pkey PRIMARY KEY (id);


--
-- Name: attendance_period attendance_period_branch_id_month_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_period
    ADD CONSTRAINT attendance_period_branch_id_month_key UNIQUE (branch_id, month);


--
-- Name: attendance_period attendance_period_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_period
    ADD CONSTRAINT attendance_period_pkey PRIMARY KEY (id);


--
-- Name: attendance attendance_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance
    ADD CONSTRAINT attendance_pkey PRIMARY KEY (id);


--
-- Name: bank_transaction bank_transaction_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bank_transaction
    ADD CONSTRAINT bank_transaction_pkey PRIMARY KEY (id);


--
-- Name: bank_transaction bank_transaction_provider_account_id_external_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bank_transaction
    ADD CONSTRAINT bank_transaction_provider_account_id_external_id_key UNIQUE (provider, account_id, external_id);


--
-- Name: booking_charge booking_charge_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_charge
    ADD CONSTRAINT booking_charge_pkey PRIMARY KEY (id);


--
-- Name: booking booking_code_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking
    ADD CONSTRAINT booking_code_key UNIQUE (code);


--
-- Name: booking booking_id_branch_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking
    ADD CONSTRAINT booking_id_branch_id_key UNIQUE (id, branch_id);


--
-- Name: booking booking_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking
    ADD CONSTRAINT booking_pkey PRIMARY KEY (id);


--
-- Name: branch_manager_assignment branch_manager_assignment_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch_manager_assignment
    ADD CONSTRAINT branch_manager_assignment_pkey PRIMARY KEY (branch_id, user_id);


--
-- Name: business_adjustment business_adjustment_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.business_adjustment
    ADD CONSTRAINT business_adjustment_pkey PRIMARY KEY (id);


--
-- Name: cash_closing_handover cash_closing_handover_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_handover
    ADD CONSTRAINT cash_closing_handover_pkey PRIMARY KEY (closing_id);


--
-- Name: cash_closing_report cash_closing_report_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_report
    ADD CONSTRAINT cash_closing_report_pkey PRIMARY KEY (closing_id);


--
-- Name: cash_drawer_funding cash_drawer_funding_code_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_funding
    ADD CONSTRAINT cash_drawer_funding_code_key UNIQUE (code);


--
-- Name: cash_drawer_funding cash_drawer_funding_idempotency_key_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_funding
    ADD CONSTRAINT cash_drawer_funding_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: cash_drawer_funding cash_drawer_funding_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_funding
    ADD CONSTRAINT cash_drawer_funding_pkey PRIMARY KEY (id);


--
-- Name: daily_cash_closing daily_cash_closing_account_id_business_date_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.daily_cash_closing
    ADD CONSTRAINT daily_cash_closing_account_id_business_date_key UNIQUE (account_id, business_date);


--
-- Name: daily_cash_closing daily_cash_closing_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.daily_cash_closing
    ADD CONSTRAINT daily_cash_closing_pkey PRIMARY KEY (id);


--
-- Name: deposit deposit_booking_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit
    ADD CONSTRAINT deposit_booking_id_key UNIQUE (booking_id);


--
-- Name: deposit_entry deposit_entry_idempotency_key_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: deposit_entry deposit_entry_payment_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_payment_id_key UNIQUE (payment_id);


--
-- Name: deposit_entry deposit_entry_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_pkey PRIMARY KEY (id);


--
-- Name: deposit_entry deposit_entry_refund_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_refund_id_key UNIQUE (refund_id);


--
-- Name: deposit deposit_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit
    ADD CONSTRAINT deposit_pkey PRIMARY KEY (id);


--
-- Name: employee_assignment employee_assignment_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_assignment
    ADD CONSTRAINT employee_assignment_pkey PRIMARY KEY (id);


--
-- Name: employee employee_code_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee
    ADD CONSTRAINT employee_code_key UNIQUE (code);


--
-- Name: employee employee_identity_number_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee
    ADD CONSTRAINT employee_identity_number_key UNIQUE (identity_number);


--
-- Name: employee_pay_rate employee_pay_rate_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_pay_rate
    ADD CONSTRAINT employee_pay_rate_pkey PRIMARY KEY (id);


--
-- Name: employee employee_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee
    ADD CONSTRAINT employee_pkey PRIMARY KEY (id);


--
-- Name: employee employee_user_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee
    ADD CONSTRAINT employee_user_id_key UNIQUE (user_id);


--
-- Name: fb_order fb_order_id_booking_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_id_booking_id_key UNIQUE (id, booking_id);


--
-- Name: fb_order fb_order_id_branch_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_id_branch_id_key UNIQUE (id, branch_id);


--
-- Name: fb_order fb_order_idempotency_key_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: fb_order fb_order_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_pkey PRIMARY KEY (id);


--
-- Name: financial_account financial_account_code_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_account
    ADD CONSTRAINT financial_account_code_key UNIQUE (code);


--
-- Name: financial_account financial_account_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_account
    ADD CONSTRAINT financial_account_pkey PRIMARY KEY (id);


--
-- Name: financial_entry financial_entry_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_entry
    ADD CONSTRAINT financial_entry_pkey PRIMARY KEY (id);


--
-- Name: financial_entry financial_entry_transaction_id_account_id_branch_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_entry
    ADD CONSTRAINT financial_entry_transaction_id_account_id_branch_id_key UNIQUE (transaction_id, account_id, branch_id);


--
-- Name: financial_period financial_period_month_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_period
    ADD CONSTRAINT financial_period_month_key UNIQUE (month);


--
-- Name: financial_period financial_period_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_period
    ADD CONSTRAINT financial_period_pkey PRIMARY KEY (id);


--
-- Name: financial_transaction financial_transaction_expense_payment_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_expense_payment_id_key UNIQUE (expense_payment_id);


--
-- Name: financial_transaction financial_transaction_fund_transfer_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_fund_transfer_id_key UNIQUE (fund_transfer_id);


--
-- Name: financial_transaction financial_transaction_idempotency_key_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: financial_transaction financial_transaction_payment_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_payment_id_key UNIQUE (payment_id);


--
-- Name: financial_transaction financial_transaction_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_pkey PRIMARY KEY (id);


--
-- Name: financial_transaction financial_transaction_refund_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_refund_id_key UNIQUE (refund_id);


--
-- Name: financial_transaction financial_transaction_salary_advance_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_salary_advance_id_key UNIQUE (salary_advance_id);


--
-- Name: financial_transaction financial_transaction_salary_payment_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_salary_payment_id_key UNIQUE (salary_payment_id);


--
-- Name: room_allocation no_booking_parallel_rooms; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT no_booking_parallel_rooms EXCLUDE USING gist (booking_id WITH =, tstzrange(starts_at, ends_at, '[)'::text) WITH &&) WHERE (((state)::text = ANY (ARRAY[('RESERVED'::character varying)::text, ('OCCUPIED'::character varying)::text, ('FINISHED'::character varying)::text]))) DEFERRABLE;


--
-- Name: employee_assignment no_branch_manager_overlap; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_assignment
    ADD CONSTRAINT no_branch_manager_overlap EXCLUDE USING gist (branch_id WITH =, tstzrange(valid_from, valid_to, '[)'::text) WITH &&) WHERE (is_branch_manager);


--
-- Name: employee_assignment no_home_branch_overlap; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_assignment
    ADD CONSTRAINT no_home_branch_overlap EXCLUDE USING gist (employee_id WITH =, tstzrange(valid_from, valid_to, '[)'::text) WITH &&);


--
-- Name: employee_pay_rate no_pay_rate_overlap; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_pay_rate
    ADD CONSTRAINT no_pay_rate_overlap EXCLUDE USING gist (employee_id WITH =, daterange(valid_from, valid_to, '[)'::text) WITH &&);


--
-- Name: room_allocation no_room_overlap; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT no_room_overlap EXCLUDE USING gist (room_id WITH =, tstzrange(starts_at, ends_at, '[)'::text) WITH &&) WHERE (((state)::text = ANY (ARRAY[('RESERVED'::character varying)::text, ('OCCUPIED'::character varying)::text]))) DEFERRABLE;


--
-- Name: order_line order_line_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_pkey PRIMARY KEY (id);


--
-- Name: payment payment_bank_transaction_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_bank_transaction_id_key UNIQUE (bank_transaction_id);


--
-- Name: payment payment_id_booking_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_id_booking_id_key UNIQUE (id, booking_id);


--
-- Name: payment payment_idempotency_key_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: payment payment_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_pkey PRIMARY KEY (id);


--
-- Name: payment payment_request_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_request_id_key UNIQUE (request_id);


--
-- Name: payroll_period payroll_period_month_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_period
    ADD CONSTRAINT payroll_period_month_key UNIQUE (month);


--
-- Name: payroll_period payroll_period_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_period
    ADD CONSTRAINT payroll_period_pkey PRIMARY KEY (id);


--
-- Name: room_allocation room_allocation_id_booking_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_id_booking_id_key UNIQUE (id, booking_id);


--
-- Name: room_allocation room_allocation_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_pkey PRIMARY KEY (id);


--
-- Name: room room_branch_id_code_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room
    ADD CONSTRAINT room_branch_id_code_key UNIQUE (branch_id, code);


--
-- Name: room room_id_branch_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room
    ADD CONSTRAINT room_id_branch_id_key UNIQUE (id, branch_id);


--
-- Name: room room_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room
    ADD CONSTRAINT room_pkey PRIMARY KEY (id);


--
-- Name: scheduled_shift scheduled_shift_branch_id_template_id_work_date_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.scheduled_shift
    ADD CONSTRAINT scheduled_shift_branch_id_template_id_work_date_key UNIQUE (branch_id, template_id, work_date);


--
-- Name: scheduled_shift scheduled_shift_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.scheduled_shift
    ADD CONSTRAINT scheduled_shift_pkey PRIMARY KEY (id);


--
-- Name: shift_assignment shift_assignment_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_assignment
    ADD CONSTRAINT shift_assignment_pkey PRIMARY KEY (id);


--
-- Name: shift_cash_dispatch shift_cash_dispatch_branch_id_business_date_shift_number_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_dispatch
    ADD CONSTRAINT shift_cash_dispatch_branch_id_business_date_shift_number_key UNIQUE (branch_id, business_date, shift_number);


--
-- Name: shift_cash_dispatch shift_cash_dispatch_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_dispatch
    ADD CONSTRAINT shift_cash_dispatch_pkey PRIMARY KEY (id);


--
-- Name: shift_cash_handover shift_cash_handover_branch_id_business_date_shift_number_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_handover
    ADD CONSTRAINT shift_cash_handover_branch_id_business_date_shift_number_key UNIQUE (branch_id, business_date, shift_number);


--
-- Name: shift_cash_handover shift_cash_handover_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_handover
    ADD CONSTRAINT shift_cash_handover_pkey PRIMARY KEY (id);


--
-- Name: stock_balance stock_balance_inventory_item_id_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_balance
    ADD CONSTRAINT stock_balance_inventory_item_id_key UNIQUE (inventory_item_id);


--
-- Name: stock_balance stock_balance_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_balance
    ADD CONSTRAINT stock_balance_pkey PRIMARY KEY (id);


--
-- Name: stock_movement stock_movement_idempotency_key_key; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_movement
    ADD CONSTRAINT stock_movement_idempotency_key_key UNIQUE (idempotency_key);


--
-- Name: stock_movement stock_movement_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_movement
    ADD CONSTRAINT stock_movement_pkey PRIMARY KEY (id);


--
-- Name: user_account user_account_pkey; Type: CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.user_account
    ADD CONSTRAINT user_account_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history flyway_schema_history_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: advance_application_advance_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX advance_application_advance_id_key ON gcmb.workforce_records USING btree (t11_advance_id);


--
-- Name: advance_application_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX advance_application_pkey ON gcmb.workforce_records USING btree (t11_id);


--
-- Name: asset_category_branch_id_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_category_branch_id_code_key ON gcmb.inventory_records USING btree (t7_branch_id, t7_code);


--
-- Name: asset_category_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_category_pkey ON gcmb.inventory_records USING btree (t7_id);


--
-- Name: asset_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_code_key ON gcmb.inventory_records USING btree (t9_code);


--
-- Name: asset_incident_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_incident_pkey ON gcmb.inventory_records USING btree (t10_id);


--
-- Name: asset_incident_progress_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_incident_progress_pkey ON gcmb.inventory_records USING btree (t11_id);


--
-- Name: asset_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_pkey ON gcmb.inventory_records USING btree (t9_id);


--
-- Name: asset_repair_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_repair_pkey ON gcmb.inventory_records USING btree (t12_id);


--
-- Name: asset_transfer_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX asset_transfer_pkey ON gcmb.inventory_records USING btree (t13_id);


--
-- Name: attachment_object_key_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX attachment_object_key_key ON gcmb.administration_records USING btree (t6_object_key);


--
-- Name: attachment_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX attachment_pkey ON gcmb.administration_records USING btree (t6_id);


--
-- Name: audit_event_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX audit_event_pkey ON gcmb.administration_records USING btree (t13_id);


--
-- Name: auth_rate_limit_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX auth_rate_limit_pkey ON gcmb.administration_records USING btree (t5_bucket_key);


--
-- Name: auth_token_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX auth_token_pkey ON gcmb.administration_records USING btree (t14_id);


--
-- Name: auth_token_token_hash_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX auth_token_token_hash_key ON gcmb.administration_records USING btree (t14_token_hash);


--
-- Name: bill_booking_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_booking_id_key ON gcmb.booking_records USING btree (t4_booking_id);


--
-- Name: bill_id_booking_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_id_booking_id_key ON gcmb.booking_records USING btree (t4_id, t4_booking_id);


--
-- Name: bill_id_branch_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_id_branch_id_key ON gcmb.booking_records USING btree (t4_id, t4_branch_id);


--
-- Name: bill_line_booking_charge_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_line_booking_charge_id_key ON gcmb.booking_records USING btree (t5_booking_charge_id);


--
-- Name: bill_line_order_line_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_line_order_line_id_key ON gcmb.booking_records USING btree (t5_order_line_id);


--
-- Name: bill_line_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_line_pkey ON gcmb.booking_records USING btree (t5_id);


--
-- Name: bill_number_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_number_key ON gcmb.booking_records USING btree (t4_number);


--
-- Name: bill_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX bill_pkey ON gcmb.booking_records USING btree (t4_id);


--
-- Name: booking_combo_item_booking_id_menu_item_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX booking_combo_item_booking_id_menu_item_id_key ON gcmb.booking_records USING btree (t3_booking_id, t3_menu_item_id);


--
-- Name: booking_combo_item_id_booking_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX booking_combo_item_id_booking_id_key ON gcmb.booking_records USING btree (t3_id, t3_booking_id);


--
-- Name: booking_combo_item_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX booking_combo_item_pkey ON gcmb.booking_records USING btree (t3_id);


--
-- Name: booking_event_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX booking_event_pkey ON gcmb.booking_records USING btree (t1_id);


--
-- Name: booking_hourly_meter_booking_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX booking_hourly_meter_booking_id_key ON gcmb.booking_records USING btree (t2_booking_id);


--
-- Name: booking_hourly_meter_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX booking_hourly_meter_pkey ON gcmb.booking_records USING btree (t2_id);


--
-- Name: booking_unassigned_room_type_period_idx; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX booking_unassigned_room_type_period_idx ON gcmb.booking USING btree (branch_id, room_type_id, planned_start, planned_end) WHERE ((status)::text = 'CONFIRMED'::text);


--
-- Name: branch_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX branch_code_key ON gcmb.administration_records USING btree (t1_code);


--
-- Name: branch_employee_pay_rate_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX branch_employee_pay_rate_pkey ON gcmb.workforce_records USING btree (t3_branch_id, t3_employee_id, t3_effective_from);


--
-- Name: branch_payroll_submission_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX branch_payroll_submission_pkey ON gcmb.workforce_records USING btree (t7_period_id, t7_employee_id, t7_branch_id);


--
-- Name: branch_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX branch_pkey ON gcmb.administration_records USING btree (t1_id);


--
-- Name: cash_closing_evidence_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_closing_evidence_pkey ON gcmb.finance_records USING btree (t2_closing_id);


--
-- Name: cash_closing_notification_once; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_closing_notification_once ON gcmb.finance_records USING btree (t5_closing_id, t5_report_version, t5_recipient_id);


--
-- Name: cash_closing_notification_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_closing_notification_pkey ON gcmb.finance_records USING btree (t5_id);


--
-- Name: cash_closing_notification_recipient; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX cash_closing_notification_recipient ON gcmb.finance_records USING btree (t5_recipient_id, t5_created_at DESC) WHERE (t5_id IS NOT NULL);


--
-- Name: cash_closing_report_revision_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_closing_report_revision_pkey ON gcmb.finance_records USING btree (t3_closing_id, t3_revision);


--
-- Name: cash_closing_revision_evidence_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_closing_revision_evidence_pkey ON gcmb.finance_records USING btree (t4_closing_id, t4_revision);


--
-- Name: cash_drawer_remittance_by_day; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX cash_drawer_remittance_by_day ON gcmb.finance_records USING btree (t6_account_id, t6_occurred_at) WHERE (t6_id IS NOT NULL);


--
-- Name: cash_drawer_remittance_idempotency_key_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_drawer_remittance_idempotency_key_key ON gcmb.finance_records USING btree (t6_idempotency_key);


--
-- Name: cash_drawer_remittance_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_drawer_remittance_pkey ON gcmb.finance_records USING btree (t6_id);


--
-- Name: cash_reconciliation_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX cash_reconciliation_pkey ON gcmb.finance_records USING btree (t1_id);


--
-- Name: checkout_cash_reclassification_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX checkout_cash_reclassification_pkey ON gcmb.booking_records USING btree (t8_payment_id);


--
-- Name: combo_code_version_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX combo_code_version_key ON gcmb.administration_records USING btree (t9_code, t9_version);


--
-- Name: combo_item_combo_id_menu_item_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX combo_item_combo_id_menu_item_id_key ON gcmb.administration_records USING btree (t10_combo_id, t10_menu_item_id);


--
-- Name: combo_item_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX combo_item_pkey ON gcmb.administration_records USING btree (t10_id);


--
-- Name: combo_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX combo_pkey ON gcmb.administration_records USING btree (t9_id);


--
-- Name: employee_attendance_closing_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX employee_attendance_closing_pkey ON gcmb.workforce_records USING btree (t2_period_id, t2_employee_id);


--
-- Name: equipment_asset_code_counter_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX equipment_asset_code_counter_pkey ON gcmb.inventory_records USING btree (t8_branch_code);


--
-- Name: expense_approval_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_approval_pkey ON gcmb.finance_records USING btree (t21_id);


--
-- Name: expense_category_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_category_code_key ON gcmb.finance_records USING btree (t20_code);


--
-- Name: expense_category_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_category_pkey ON gcmb.finance_records USING btree (t20_id);


--
-- Name: expense_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_code_key ON gcmb.finance_records USING btree (t18_code);


--
-- Name: expense_evidence_expense_id_attachment_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_evidence_expense_id_attachment_id_key ON gcmb.finance_records USING btree (t22_expense_id, t22_attachment_id);


--
-- Name: expense_evidence_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_evidence_pkey ON gcmb.finance_records USING btree (t22_id);


--
-- Name: expense_line_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_line_pkey ON gcmb.finance_records USING btree (t19_id);


--
-- Name: expense_payment_idempotency_key_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_payment_idempotency_key_key ON gcmb.finance_records USING btree (t23_idempotency_key);


--
-- Name: expense_payment_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_payment_pkey ON gcmb.finance_records USING btree (t23_id);


--
-- Name: expense_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX expense_pkey ON gcmb.finance_records USING btree (t18_id);


--
-- Name: export_job_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX export_job_pkey ON gcmb.finance_records USING btree (t24_id);


--
-- Name: finance_attachment_object_key_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_attachment_object_key_key ON gcmb.finance_records USING btree (t10_object_key);


--
-- Name: finance_attachment_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_attachment_pkey ON gcmb.finance_records USING btree (t10_id);


--
-- Name: finance_attachment_transaction_history; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_attachment_transaction_history ON gcmb.finance_records USING btree (t10_owner_id, t10_created_at, t10_id) WHERE ((t10_id IS NOT NULL) AND ((t10_owner_type)::text = 'FINANCIAL_TRANSACTION'::text));


--
-- Name: finance_expense_allocation_branch_period; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_expense_allocation_branch_period ON gcmb.finance_records USING btree (t12_branch_id, t12_period_month, t12_status) WHERE (t12_id IS NOT NULL);


--
-- Name: finance_expense_allocation_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_allocation_pkey ON gcmb.finance_records USING btree (t12_id);


--
-- Name: finance_expense_allocation_request_id_period_month_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_allocation_request_id_period_month_key ON gcmb.finance_records USING btree (t12_request_id, t12_period_month);


--
-- Name: finance_expense_allocation_request_id_seq_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_allocation_request_id_seq_key ON gcmb.finance_records USING btree (t12_request_id, t12_seq);


--
-- Name: finance_expense_category_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_category_code_key ON gcmb.finance_records USING btree (t8_code);


--
-- Name: finance_expense_category_name_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_category_name_key ON gcmb.finance_records USING btree (t8_name);


--
-- Name: finance_expense_category_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_category_pkey ON gcmb.finance_records USING btree (t8_id);


--
-- Name: finance_expense_request_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_request_code_key ON gcmb.finance_records USING btree (t9_code);


--
-- Name: finance_expense_request_direct_idempotency; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_request_direct_idempotency ON gcmb.finance_records USING btree (t9_idempotency_key) WHERE (((t9_origin)::text = 'ACCOUNTANT_DIRECT'::text) AND (t9_idempotency_key IS NOT NULL));


--
-- Name: finance_expense_request_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_expense_request_pkey ON gcmb.finance_records USING btree (t9_id);


--
-- Name: finance_fund_transfer_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_fund_transfer_code_key ON gcmb.finance_records USING btree (t7_code);


--
-- Name: finance_fund_transfer_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_fund_transfer_pkey ON gcmb.finance_records USING btree (t7_id);


--
-- Name: finance_history_request; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_history_request ON gcmb.finance_records USING btree (t11_request_id, t11_created_at) WHERE (t11_id IS NOT NULL);


--
-- Name: finance_recurring_expense_active_identity; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_recurring_expense_active_identity ON gcmb.finance_records USING btree (t13_branch_id, t13_category_id, lower(btrim((t13_beneficiary_name)::text))) WHERE ((t13_id IS NOT NULL) AND ((t13_status)::text = 'ACTIVE'::text));


--
-- Name: finance_recurring_expense_branch_status; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_recurring_expense_branch_status ON gcmb.finance_records USING btree (t13_branch_id, t13_status, t13_category_id) WHERE (t13_id IS NOT NULL);


--
-- Name: finance_recurring_expense_notice_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_recurring_expense_notice_pkey ON gcmb.finance_records USING btree (t15_id);


--
-- Name: finance_recurring_expense_notice_recipient; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_recurring_expense_notice_recipient ON gcmb.finance_records USING btree (t15_recipient_id, t15_created_at DESC) WHERE (t15_id IS NOT NULL);


--
-- Name: finance_recurring_expense_notice_unique; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_recurring_expense_notice_unique ON gcmb.finance_records USING btree (t15_period_id, t15_recipient_id, t15_reminder_type, t15_reminder_date);


--
-- Name: finance_recurring_expense_period_branch_due; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_recurring_expense_period_branch_due ON gcmb.finance_records USING btree (t14_branch_id, t14_due_date, t14_status) WHERE (t14_id IS NOT NULL);


--
-- Name: finance_recurring_expense_period_month_status; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_recurring_expense_period_month_status ON gcmb.finance_records USING btree (t14_period_month, t14_status, t14_recurring_id) WHERE (t14_id IS NOT NULL);


--
-- Name: finance_recurring_expense_period_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_recurring_expense_period_pkey ON gcmb.finance_records USING btree (t14_id);


--
-- Name: finance_recurring_expense_period_request_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_recurring_expense_period_request_id_key ON gcmb.finance_records USING btree (t14_request_id);


--
-- Name: finance_recurring_expense_period_unique; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_recurring_expense_period_unique ON gcmb.finance_records USING btree (t14_recurring_id, t14_period_month);


--
-- Name: finance_recurring_expense_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_recurring_expense_pkey ON gcmb.finance_records USING btree (t13_id);


--
-- Name: finance_request_branch_history; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_request_branch_history ON gcmb.finance_records USING btree (t9_branch_id, t9_requested_at DESC) WHERE (t9_id IS NOT NULL);


--
-- Name: finance_request_category; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_request_category ON gcmb.finance_records USING btree (t9_category_id) WHERE (t9_id IS NOT NULL);


--
-- Name: finance_request_history_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_request_history_pkey ON gcmb.finance_records USING btree (t11_id);


--
-- Name: finance_request_status_queue; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX finance_request_status_queue ON gcmb.finance_records USING btree (t9_status, t9_requested_at) WHERE (t9_id IS NOT NULL);


--
-- Name: finance_request_stock_receipt_active; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_request_stock_receipt_active ON gcmb.finance_records USING btree (t16_receipt_id) WHERE t16_active;


--
-- Name: finance_request_stock_receipt_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX finance_request_stock_receipt_pkey ON gcmb.finance_records USING btree (t16_request_id, t16_receipt_id);


--
-- Name: fund_transfer_idempotency_key_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX fund_transfer_idempotency_key_key ON gcmb.finance_records USING btree (t17_idempotency_key);


--
-- Name: fund_transfer_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX fund_transfer_pkey ON gcmb.finance_records USING btree (t17_id);


--
-- Name: inventory_item_branch_id_sku_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX inventory_item_branch_id_sku_key ON gcmb.inventory_records USING btree (t2_branch_id, t2_sku);


--
-- Name: inventory_item_id_branch_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX inventory_item_id_branch_id_key ON gcmb.inventory_records USING btree (t2_id, t2_branch_id);


--
-- Name: inventory_item_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX inventory_item_pkey ON gcmb.inventory_records USING btree (t2_id);


--
-- Name: ix_advance_application_advance_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_advance_application_advance_id ON gcmb.workforce_records USING btree (t11_advance_id) WHERE (t11_id IS NOT NULL);


--
-- Name: ix_advance_application_payroll_entry_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_advance_application_payroll_entry_id ON gcmb.workforce_records USING btree (t11_payroll_entry_id) WHERE (t11_id IS NOT NULL);


--
-- Name: ix_asset_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_branch_id ON gcmb.inventory_records USING btree (t9_branch_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_asset_category_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_category_branch_id ON gcmb.inventory_records USING btree (t7_branch_id) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_asset_category_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_category_id ON gcmb.inventory_records USING btree (t9_category_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_asset_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_expense_id ON gcmb.inventory_records USING btree (t9_expense_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_asset_image_attachment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_image_attachment_id ON gcmb.inventory_records USING btree (t9_image_attachment_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_asset_incident_affected_room; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_affected_room ON gcmb.inventory_records USING btree (t10_affected_room_id) WHERE ((t10_id IS NOT NULL) AND (t10_affected_room_id IS NOT NULL));


--
-- Name: ix_asset_incident_assessed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_assessed_by ON gcmb.inventory_records USING btree (t10_assessed_by) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_asset_incident_asset_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_asset_id ON gcmb.inventory_records USING btree (t10_asset_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_asset_incident_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_branch_id ON gcmb.inventory_records USING btree (t10_branch_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_asset_incident_evidence_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_evidence_id ON gcmb.inventory_records USING btree (t10_evidence_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_asset_incident_progress_incident; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_progress_incident ON gcmb.inventory_records USING btree (t11_incident_id, t11_created_at) WHERE (t11_id IS NOT NULL);


--
-- Name: ix_asset_incident_replacement_asset_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_replacement_asset_id ON gcmb.inventory_records USING btree (t10_replacement_asset_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_asset_incident_reported_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_incident_reported_by ON gcmb.inventory_records USING btree (t10_reported_by) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_asset_repair_evidence_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_repair_evidence_id ON gcmb.inventory_records USING btree (t12_evidence_id) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_asset_repair_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_repair_expense_id ON gcmb.inventory_records USING btree (t12_expense_id) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_asset_repair_incident_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_repair_incident_id ON gcmb.inventory_records USING btree (t12_incident_id) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_asset_repair_invoice_attachment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_repair_invoice_attachment_id ON gcmb.inventory_records USING btree (t12_invoice_attachment_id) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_asset_repair_transfer_attachment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_repair_transfer_attachment_id ON gcmb.inventory_records USING btree (t12_transfer_attachment_id) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_asset_repair_verified_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_repair_verified_by ON gcmb.inventory_records USING btree (t12_verified_by) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_asset_room_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_room_id ON gcmb.inventory_records USING btree (t9_room_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_asset_transfer_asset_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_transfer_asset_id ON gcmb.inventory_records USING btree (t13_asset_id) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_asset_transfer_from_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_transfer_from_branch_id ON gcmb.inventory_records USING btree (t13_from_branch_id) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_asset_transfer_handed_over_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_transfer_handed_over_by ON gcmb.inventory_records USING btree (t13_handed_over_by) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_asset_transfer_initiated_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_transfer_initiated_by ON gcmb.inventory_records USING btree (t13_initiated_by) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_asset_transfer_received_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_transfer_received_by ON gcmb.inventory_records USING btree (t13_received_by) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_asset_transfer_to_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_transfer_to_branch_id ON gcmb.inventory_records USING btree (t13_to_branch_id) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_asset_transfer_to_room_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_asset_transfer_to_room_id ON gcmb.inventory_records USING btree (t13_to_room_id) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_attachment_uploaded_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attachment_uploaded_by ON gcmb.administration_records USING btree (t6_uploaded_by) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_attendance_assignment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_assignment_id ON gcmb.attendance USING btree (assignment_id);


--
-- Name: ix_attendance_issue_attendance_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_issue_attendance_id ON gcmb.attendance_issue USING btree (attendance_id);


--
-- Name: ix_attendance_issue_reported_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_issue_reported_by ON gcmb.attendance_issue USING btree (reported_by);


--
-- Name: ix_attendance_issue_resolved_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_issue_resolved_by ON gcmb.attendance_issue USING btree (resolved_by);


--
-- Name: ix_attendance_period_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_period_branch_id ON gcmb.attendance_period USING btree (branch_id);


--
-- Name: ix_attendance_period_closed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_period_closed_by ON gcmb.attendance_period USING btree (closed_by);


--
-- Name: ix_attendance_period_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_period_id ON gcmb.attendance USING btree (period_id);


--
-- Name: ix_attendance_recorded_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_attendance_recorded_by ON gcmb.attendance USING btree (recorded_by);


--
-- Name: ix_audit_event_actor_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_audit_event_actor_id ON gcmb.administration_records USING btree (t13_actor_id) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_audit_event_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_audit_event_branch_id ON gcmb.administration_records USING btree (t13_branch_id) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_audit_financial_period_changes; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_audit_financial_period_changes ON gcmb.administration_records USING btree (t13_entity_id, t13_created_at DESC) WHERE ((t13_id IS NOT NULL) AND (((t13_entity_type)::text = 'FINANCIAL_PERIOD'::text) AND ((t13_action)::text = ANY (ARRAY[('CLOSE_FINANCIAL_PERIOD'::character varying)::text, ('REOPEN_FINANCIAL_PERIOD'::character varying)::text]))));


--
-- Name: ix_audit_time; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_audit_time ON gcmb.administration_records USING btree (t13_branch_id, t13_created_at DESC) WHERE (t13_id IS NOT NULL);


--
-- Name: ix_auth_token_user_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_auth_token_user_id ON gcmb.administration_records USING btree (t14_user_id) WHERE (t14_id IS NOT NULL);


--
-- Name: ix_auth_token_user_kind; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_auth_token_user_kind ON gcmb.administration_records USING btree (t14_user_id, t14_kind, t14_created_at DESC) WHERE (t14_id IS NOT NULL);


--
-- Name: ix_bank_transaction_account_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bank_transaction_account_id ON gcmb.bank_transaction USING btree (account_id);


--
-- Name: ix_bank_unmatched; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bank_unmatched ON gcmb.bank_transaction USING btree (occurred_at) WHERE ((match_status)::text <> 'MATCHED'::text);


--
-- Name: ix_bill_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bill_booking_id ON gcmb.booking_records USING btree (t4_booking_id) WHERE (t4_id IS NOT NULL);


--
-- Name: ix_bill_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bill_branch_id ON gcmb.booking_records USING btree (t4_branch_id) WHERE (t4_id IS NOT NULL);


--
-- Name: ix_bill_discount_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bill_discount_by ON gcmb.booking_records USING btree (t4_discount_by) WHERE (t4_id IS NOT NULL);


--
-- Name: ix_bill_line_bill_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bill_line_bill_id ON gcmb.booking_records USING btree (t5_bill_id) WHERE (t5_id IS NOT NULL);


--
-- Name: ix_bill_line_booking_charge_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bill_line_booking_charge_id ON gcmb.booking_records USING btree (t5_booking_charge_id) WHERE (t5_id IS NOT NULL);


--
-- Name: ix_bill_line_order_line_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_bill_line_order_line_id ON gcmb.booking_records USING btree (t5_order_line_id) WHERE (t5_id IS NOT NULL);


--
-- Name: ix_booking_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_branch_id ON gcmb.booking USING btree (branch_id);


--
-- Name: ix_booking_branch_time; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_branch_time ON gcmb.booking USING btree (branch_id, planned_start, planned_end);


--
-- Name: ix_booking_charge_allocation_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_charge_allocation_id ON gcmb.booking_charge USING btree (allocation_id);


--
-- Name: ix_booking_charge_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_charge_booking_id ON gcmb.booking_charge USING btree (booking_id);


--
-- Name: ix_booking_charge_combo_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_charge_combo_id ON gcmb.booking_charge USING btree (combo_id);


--
-- Name: ix_booking_charge_price_rule_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_charge_price_rule_id ON gcmb.booking_charge USING btree (price_rule_id);


--
-- Name: ix_booking_combo_item_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_combo_item_booking_id ON gcmb.booking_records USING btree (t3_booking_id) WHERE (t3_id IS NOT NULL);


--
-- Name: ix_booking_combo_item_combo_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_combo_item_combo_item_id ON gcmb.booking_records USING btree (t3_combo_item_id) WHERE (t3_id IS NOT NULL);


--
-- Name: ix_booking_combo_item_menu_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_combo_item_menu_item_id ON gcmb.booking_records USING btree (t3_menu_item_id) WHERE (t3_id IS NOT NULL);


--
-- Name: ix_booking_created_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_created_by ON gcmb.booking USING btree (created_by);


--
-- Name: ix_booking_event_actor_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_event_actor_id ON gcmb.booking_records USING btree (t1_actor_id) WHERE (t1_id IS NOT NULL);


--
-- Name: ix_booking_event_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_booking_event_booking_id ON gcmb.booking_records USING btree (t1_booking_id) WHERE (t1_id IS NOT NULL);


--
-- Name: ix_branch_manager_assignment_user; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_branch_manager_assignment_user ON gcmb.branch_manager_assignment USING btree (user_id);


--
-- Name: ix_business_adjustment_bill_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_business_adjustment_bill_id ON gcmb.business_adjustment USING btree (bill_id);


--
-- Name: ix_business_adjustment_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_business_adjustment_branch_id ON gcmb.business_adjustment USING btree (branch_id);


--
-- Name: ix_business_adjustment_created_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_business_adjustment_created_by ON gcmb.business_adjustment USING btree (created_by);


--
-- Name: ix_business_adjustment_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_business_adjustment_expense_id ON gcmb.business_adjustment USING btree (expense_id);


--
-- Name: ix_business_adjustment_period_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_business_adjustment_period_id ON gcmb.business_adjustment USING btree (period_id);


--
-- Name: ix_cash_reconciliation_closing_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_cash_reconciliation_closing_id ON gcmb.finance_records USING btree (t1_closing_id) WHERE (t1_id IS NOT NULL);


--
-- Name: ix_cash_reconciliation_reviewed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_cash_reconciliation_reviewed_by ON gcmb.finance_records USING btree (t1_reviewed_by) WHERE (t1_id IS NOT NULL);


--
-- Name: ix_combo_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_combo_branch_id ON gcmb.administration_records USING btree (t9_branch_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_combo_item_combo_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_combo_item_combo_id ON gcmb.administration_records USING btree (t10_combo_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_combo_item_menu_identity; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_combo_item_menu_identity ON gcmb.administration_records USING btree (lower((t10_menu_item_name)::text), lower((t10_menu_item_category)::text)) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_combo_item_menu_item_code; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_combo_item_menu_item_code ON gcmb.administration_records USING btree (t10_menu_item_code) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_combo_item_menu_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_combo_item_menu_item_id ON gcmb.administration_records USING btree (t10_menu_item_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_combo_room_mode_active; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_combo_room_mode_active ON gcmb.administration_records USING btree (t9_mode, t9_active, t9_priority, t9_minute_from) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_combo_room_type_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_combo_room_type_id ON gcmb.administration_records USING btree (t9_room_type_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_daily_cash_closing_account_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_daily_cash_closing_account_id ON gcmb.daily_cash_closing USING btree (account_id);


--
-- Name: ix_daily_cash_closing_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_daily_cash_closing_branch_id ON gcmb.daily_cash_closing USING btree (branch_id);


--
-- Name: ix_daily_cash_closing_submitted_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_daily_cash_closing_submitted_by ON gcmb.daily_cash_closing USING btree (submitted_by);


--
-- Name: ix_deposit_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_deposit_booking_id ON gcmb.deposit USING btree (booking_id);


--
-- Name: ix_deposit_entry_actor_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_deposit_entry_actor_id ON gcmb.deposit_entry USING btree (actor_id);


--
-- Name: ix_deposit_entry_bill_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_deposit_entry_bill_id ON gcmb.deposit_entry USING btree (bill_id);


--
-- Name: ix_deposit_entry_deposit_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_deposit_entry_deposit_id ON gcmb.deposit_entry USING btree (deposit_id);


--
-- Name: ix_deposit_entry_payment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_deposit_entry_payment_id ON gcmb.deposit_entry USING btree (payment_id);


--
-- Name: ix_deposit_entry_refund_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_deposit_entry_refund_id ON gcmb.deposit_entry USING btree (refund_id);


--
-- Name: ix_employee_assignment_assigned_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_employee_assignment_assigned_by ON gcmb.employee_assignment USING btree (assigned_by);


--
-- Name: ix_employee_assignment_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_employee_assignment_branch_id ON gcmb.employee_assignment USING btree (branch_id);


--
-- Name: ix_employee_assignment_employee_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_employee_assignment_employee_id ON gcmb.employee_assignment USING btree (employee_id);


--
-- Name: ix_employee_pay_rate_changed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_employee_pay_rate_changed_by ON gcmb.employee_pay_rate USING btree (changed_by);


--
-- Name: ix_employee_pay_rate_employee_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_employee_pay_rate_employee_id ON gcmb.employee_pay_rate USING btree (employee_id);


--
-- Name: ix_employee_staff_search; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_employee_staff_search ON gcmb.employee USING btree (status, full_name, id);


--
-- Name: ix_employee_user_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_employee_user_id ON gcmb.employee USING btree (user_id);


--
-- Name: ix_expense_approval_actor_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_approval_actor_id ON gcmb.finance_records USING btree (t21_actor_id) WHERE (t21_id IS NOT NULL);


--
-- Name: ix_expense_approval_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_approval_expense_id ON gcmb.finance_records USING btree (t21_expense_id) WHERE (t21_id IS NOT NULL);


--
-- Name: ix_expense_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_branch_id ON gcmb.finance_records USING btree (t18_branch_id) WHERE (t18_id IS NOT NULL);


--
-- Name: ix_expense_category_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_category_id ON gcmb.finance_records USING btree (t18_category_id) WHERE (t18_id IS NOT NULL);


--
-- Name: ix_expense_evidence_attachment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_evidence_attachment_id ON gcmb.finance_records USING btree (t22_attachment_id) WHERE (t22_id IS NOT NULL);


--
-- Name: ix_expense_evidence_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_evidence_expense_id ON gcmb.finance_records USING btree (t22_expense_id) WHERE (t22_id IS NOT NULL);


--
-- Name: ix_expense_line_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_line_expense_id ON gcmb.finance_records USING btree (t19_expense_id) WHERE (t19_id IS NOT NULL);


--
-- Name: ix_expense_payment_account_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_payment_account_id ON gcmb.finance_records USING btree (t23_account_id) WHERE (t23_id IS NOT NULL);


--
-- Name: ix_expense_payment_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_payment_expense_id ON gcmb.finance_records USING btree (t23_expense_id) WHERE (t23_id IS NOT NULL);


--
-- Name: ix_expense_payment_processed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_payment_processed_by ON gcmb.finance_records USING btree (t23_processed_by) WHERE (t23_id IS NOT NULL);


--
-- Name: ix_expense_personal_payer_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_personal_payer_id ON gcmb.finance_records USING btree (t18_personal_payer_id) WHERE (t18_id IS NOT NULL);


--
-- Name: ix_expense_requested_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_expense_requested_by ON gcmb.finance_records USING btree (t18_requested_by) WHERE (t18_id IS NOT NULL);


--
-- Name: ix_export_job_attachment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_export_job_attachment_id ON gcmb.finance_records USING btree (t24_attachment_id) WHERE (t24_id IS NOT NULL);


--
-- Name: ix_export_job_payroll_period_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_export_job_payroll_period_id ON gcmb.finance_records USING btree (t24_payroll_period_id) WHERE (t24_id IS NOT NULL);


--
-- Name: ix_export_job_requested_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_export_job_requested_by ON gcmb.finance_records USING btree (t24_requested_by) WHERE (t24_id IS NOT NULL);


--
-- Name: ix_fb_order_accepted_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fb_order_accepted_by ON gcmb.fb_order USING btree (accepted_by);


--
-- Name: ix_fb_order_allocation_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fb_order_allocation_id ON gcmb.fb_order USING btree (allocation_id);


--
-- Name: ix_fb_order_assigned_employee_status; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fb_order_assigned_employee_status ON gcmb.fb_order USING btree (assigned_employee_id, status, created_at DESC);


--
-- Name: ix_fb_order_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fb_order_booking_id ON gcmb.fb_order USING btree (booking_id);


--
-- Name: ix_fb_order_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fb_order_branch_id ON gcmb.fb_order USING btree (branch_id);


--
-- Name: ix_fb_order_created_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fb_order_created_by ON gcmb.fb_order USING btree (created_by);


--
-- Name: ix_fb_order_qr_session_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fb_order_qr_session_id ON gcmb.fb_order USING btree (qr_session_id);


--
-- Name: ix_financial_account_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_account_branch_id ON gcmb.financial_account USING btree (branch_id);


--
-- Name: ix_financial_entry_account_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_entry_account_id ON gcmb.financial_entry USING btree (account_id);


--
-- Name: ix_financial_entry_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_entry_branch_id ON gcmb.financial_entry USING btree (branch_id);


--
-- Name: ix_financial_entry_transaction_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_entry_transaction_id ON gcmb.financial_entry USING btree (transaction_id);


--
-- Name: ix_financial_period_closed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_period_closed_by ON gcmb.financial_period USING btree (closed_by);


--
-- Name: ix_financial_posting; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_posting ON gcmb.financial_transaction USING btree (period_id, booking_date);


--
-- Name: ix_financial_transaction_adjusts_transaction_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_adjusts_transaction_id ON gcmb.financial_transaction USING btree (adjusts_transaction_id);


--
-- Name: ix_financial_transaction_created_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_created_by ON gcmb.financial_transaction USING btree (created_by);


--
-- Name: ix_financial_transaction_expense_payment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_expense_payment_id ON gcmb.financial_transaction USING btree (expense_payment_id);


--
-- Name: ix_financial_transaction_fund_transfer_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_fund_transfer_id ON gcmb.financial_transaction USING btree (fund_transfer_id);


--
-- Name: ix_financial_transaction_payment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_payment_id ON gcmb.financial_transaction USING btree (payment_id);


--
-- Name: ix_financial_transaction_period_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_period_id ON gcmb.financial_transaction USING btree (period_id);


--
-- Name: ix_financial_transaction_refund_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_refund_id ON gcmb.financial_transaction USING btree (refund_id);


--
-- Name: ix_financial_transaction_salary_advance_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_salary_advance_id ON gcmb.financial_transaction USING btree (salary_advance_id);


--
-- Name: ix_financial_transaction_salary_payment_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_financial_transaction_salary_payment_id ON gcmb.financial_transaction USING btree (salary_payment_id);


--
-- Name: ix_fund_transfer_from_account_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fund_transfer_from_account_id ON gcmb.finance_records USING btree (t17_from_account_id) WHERE (t17_id IS NOT NULL);


--
-- Name: ix_fund_transfer_processed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fund_transfer_processed_by ON gcmb.finance_records USING btree (t17_processed_by) WHERE (t17_id IS NOT NULL);


--
-- Name: ix_fund_transfer_to_account_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_fund_transfer_to_account_id ON gcmb.finance_records USING btree (t17_to_account_id) WHERE (t17_id IS NOT NULL);


--
-- Name: ix_inventory_item_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_inventory_item_branch_id ON gcmb.inventory_records USING btree (t2_branch_id) WHERE (t2_id IS NOT NULL);


--
-- Name: ix_inventory_item_unit_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_inventory_item_unit_id ON gcmb.inventory_records USING btree (t2_unit_id) WHERE (t2_id IS NOT NULL);


--
-- Name: ix_menu_item_branch_active_name; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_menu_item_branch_active_name ON gcmb.inventory_records USING btree (t3_branch_id, t3_active, lower((t3_name)::text)) WHERE ((t3_id IS NOT NULL) AND (t3_deleted_at IS NULL));


--
-- Name: ix_menu_item_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_menu_item_branch_id ON gcmb.inventory_records USING btree (t3_branch_id) WHERE (t3_id IS NOT NULL);


--
-- Name: ix_menu_item_inventory_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_menu_item_inventory_item_id ON gcmb.inventory_records USING btree (t3_inventory_item_id) WHERE (t3_id IS NOT NULL);


--
-- Name: ix_order_line_booking_combo_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_order_line_booking_combo_item_id ON gcmb.order_line USING btree (booking_combo_item_id);


--
-- Name: ix_order_line_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_order_line_booking_id ON gcmb.order_line USING btree (booking_id);


--
-- Name: ix_order_line_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_order_line_branch_id ON gcmb.order_line USING btree (branch_id);


--
-- Name: ix_order_line_menu_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_order_line_menu_item_id ON gcmb.order_line USING btree (menu_item_id);


--
-- Name: ix_order_line_order_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_order_line_order_id ON gcmb.order_line USING btree (order_id);


--
-- Name: ix_order_pending; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_order_pending ON gcmb.fb_order USING btree (branch_id, created_at) WHERE ((status)::text = 'PENDING'::text);


--
-- Name: ix_payment_bank_transaction_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_bank_transaction_id ON gcmb.payment USING btree (bank_transaction_id);


--
-- Name: ix_payment_bill_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_bill_id ON gcmb.payment USING btree (bill_id);


--
-- Name: ix_payment_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_booking_id ON gcmb.payment USING btree (booking_id);


--
-- Name: ix_payment_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_branch_id ON gcmb.payment USING btree (branch_id);


--
-- Name: ix_payment_received_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_received_by ON gcmb.payment USING btree (received_by);


--
-- Name: ix_payment_request_account_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_request_account_id ON gcmb.booking_records USING btree (t6_account_id) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_payment_request_bill_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_request_bill_id ON gcmb.booking_records USING btree (t6_bill_id) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_payment_request_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_request_booking_id ON gcmb.booking_records USING btree (t6_booking_id) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_payment_request_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_request_branch_id ON gcmb.booking_records USING btree (t6_branch_id) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_payment_request_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payment_request_id ON gcmb.payment USING btree (request_id);


--
-- Name: ix_payroll_component_attendance_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payroll_component_attendance_id ON gcmb.workforce_records USING btree (t9_attendance_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_payroll_component_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payroll_component_branch_id ON gcmb.workforce_records USING btree (t9_branch_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_payroll_component_pay_rate_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payroll_component_pay_rate_id ON gcmb.workforce_records USING btree (t9_pay_rate_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_payroll_component_payroll_entry_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payroll_component_payroll_entry_id ON gcmb.workforce_records USING btree (t9_payroll_entry_id) WHERE (t9_id IS NOT NULL);


--
-- Name: ix_payroll_entry_employee_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payroll_entry_employee_id ON gcmb.workforce_records USING btree (t8_employee_id) WHERE (t8_id IS NOT NULL);


--
-- Name: ix_payroll_entry_period_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payroll_entry_period_id ON gcmb.workforce_records USING btree (t8_period_id) WHERE (t8_id IS NOT NULL);


--
-- Name: ix_payroll_period_confirmed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_payroll_period_confirmed_by ON gcmb.payroll_period USING btree (confirmed_by);


--
-- Name: ix_price_rule_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_price_rule_branch_id ON gcmb.administration_records USING btree (t8_branch_id) WHERE (t8_id IS NOT NULL);


--
-- Name: ix_price_rule_catalog; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_price_rule_catalog ON gcmb.administration_records USING btree (t8_branch_id, t8_room_type_id, t8_active, t8_valid_from) WHERE (t8_id IS NOT NULL);


--
-- Name: ix_price_rule_room_type_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_price_rule_room_type_id ON gcmb.administration_records USING btree (t8_room_type_id) WHERE (t8_id IS NOT NULL);


--
-- Name: ix_refund_request_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_refund_request_booking_id ON gcmb.booking_records USING btree (t7_booking_id) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_refund_request_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_refund_request_branch_id ON gcmb.booking_records USING btree (t7_branch_id) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_refund_request_deposit_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_refund_request_deposit_id ON gcmb.booking_records USING btree (t7_deposit_id) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_refund_request_evidence_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_refund_request_evidence_id ON gcmb.booking_records USING btree (t7_evidence_id) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_refund_request_overpayment_transaction_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_refund_request_overpayment_transaction_id ON gcmb.booking_records USING btree (t7_overpayment_transaction_id) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_refund_request_processed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_refund_request_processed_by ON gcmb.booking_records USING btree (t7_processed_by) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_refund_request_requested_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_refund_request_requested_by ON gcmb.booking_records USING btree (t7_requested_by) WHERE (t7_id IS NOT NULL);


--
-- Name: ix_role_permission_permission_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_role_permission_permission_id ON gcmb.administration_records USING btree (t4_permission_id) WHERE (t4_id IS NOT NULL);


--
-- Name: ix_role_permission_role_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_role_permission_role_id ON gcmb.administration_records USING btree (t4_role_id) WHERE (t4_id IS NOT NULL);


--
-- Name: ix_room_allocation_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_allocation_booking_id ON gcmb.room_allocation USING btree (booking_id);


--
-- Name: ix_room_allocation_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_allocation_branch_id ON gcmb.room_allocation USING btree (branch_id);


--
-- Name: ix_room_allocation_created_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_allocation_created_by ON gcmb.room_allocation USING btree (created_by);


--
-- Name: ix_room_allocation_room_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_allocation_room_id ON gcmb.room_allocation USING btree (room_id);


--
-- Name: ix_room_branch_floor; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_branch_floor ON gcmb.room USING btree (branch_id, floor_number, code);


--
-- Name: ix_room_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_branch_id ON gcmb.room USING btree (branch_id);


--
-- Name: ix_room_qr_session_allocation_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_qr_session_allocation_id ON gcmb.inventory_records USING btree (t4_allocation_id) WHERE (t4_id IS NOT NULL);


--
-- Name: ix_room_qr_session_booking_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_qr_session_booking_id ON gcmb.inventory_records USING btree (t4_booking_id) WHERE (t4_id IS NOT NULL);


--
-- Name: ix_room_room_type_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_room_type_id ON gcmb.room USING btree (room_type_id);


--
-- Name: ix_room_status_history_room; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_room_status_history_room ON gcmb.administration_records USING btree (t11_room_id, t11_changed_at DESC) WHERE (t11_id IS NOT NULL);


--
-- Name: ix_salary_advance_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_advance_branch_id ON gcmb.workforce_records USING btree (t10_branch_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_salary_advance_employee_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_advance_employee_id ON gcmb.workforce_records USING btree (t10_employee_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_salary_advance_period_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_advance_period_id ON gcmb.workforce_records USING btree (t10_period_id) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_salary_advance_processed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_advance_processed_by ON gcmb.workforce_records USING btree (t10_processed_by) WHERE (t10_id IS NOT NULL);


--
-- Name: ix_salary_payment_batch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_payment_batch_id ON gcmb.workforce_records USING btree (t12_batch_id) WHERE ((t12_id IS NOT NULL) AND (t12_batch_id IS NOT NULL));


--
-- Name: ix_salary_payment_history_date; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_payment_history_date ON gcmb.workforce_records USING btree (COALESCE(t12_paid_at, t12_created_at)) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_salary_payment_payroll_entry_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_payment_payroll_entry_id ON gcmb.workforce_records USING btree (t12_payroll_entry_id) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_salary_payment_processed_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_salary_payment_processed_by ON gcmb.workforce_records USING btree (t12_processed_by) WHERE (t12_id IS NOT NULL);


--
-- Name: ix_scheduled_shift_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_scheduled_shift_branch_id ON gcmb.scheduled_shift USING btree (branch_id);


--
-- Name: ix_scheduled_shift_created_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_scheduled_shift_created_by ON gcmb.scheduled_shift USING btree (created_by);


--
-- Name: ix_scheduled_shift_template_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_scheduled_shift_template_id ON gcmb.scheduled_shift USING btree (template_id);


--
-- Name: ix_shift_assignment_assigned_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_shift_assignment_assigned_by ON gcmb.shift_assignment USING btree (assigned_by);


--
-- Name: ix_shift_assignment_employee_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_shift_assignment_employee_id ON gcmb.shift_assignment USING btree (employee_id);


--
-- Name: ix_shift_assignment_shift_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_shift_assignment_shift_id ON gcmb.shift_assignment USING btree (shift_id);


--
-- Name: ix_shift_branch_week; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_shift_branch_week ON gcmb.scheduled_shift USING btree (branch_id, work_date);


--
-- Name: ix_source_import_record_branch_date; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_source_import_record_branch_date ON gcmb.finance_records USING btree (t26_branch_id, t26_business_date, t26_record_type) WHERE (t26_id IS NOT NULL);


--
-- Name: ix_stock_balance_inventory_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_balance_inventory_item_id ON gcmb.stock_balance USING btree (inventory_item_id);


--
-- Name: ix_stock_movement_actor_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_movement_actor_id ON gcmb.stock_movement USING btree (actor_id);


--
-- Name: ix_stock_movement_inventory_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_movement_inventory_item_id ON gcmb.stock_movement USING btree (inventory_item_id);


--
-- Name: ix_stock_movement_order_line_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_movement_order_line_id ON gcmb.stock_movement USING btree (order_line_id);


--
-- Name: ix_stock_movement_receipt_line_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_movement_receipt_line_id ON gcmb.stock_movement USING btree (receipt_line_id);


--
-- Name: ix_stock_movement_reverses_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_movement_reverses_id ON gcmb.stock_movement USING btree (reverses_id);


--
-- Name: ix_stock_receipt_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_receipt_branch_id ON gcmb.inventory_records USING btree (t5_branch_id) WHERE (t5_id IS NOT NULL);


--
-- Name: ix_stock_receipt_expense_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_receipt_expense_id ON gcmb.inventory_records USING btree (t5_expense_id) WHERE (t5_id IS NOT NULL);


--
-- Name: ix_stock_receipt_line_branch_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_receipt_line_branch_id ON gcmb.inventory_records USING btree (t6_branch_id) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_stock_receipt_line_inventory_item_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_receipt_line_inventory_item_id ON gcmb.inventory_records USING btree (t6_inventory_item_id) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_stock_receipt_line_receipt_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_receipt_line_receipt_id ON gcmb.inventory_records USING btree (t6_receipt_id) WHERE (t6_id IS NOT NULL);


--
-- Name: ix_stock_receipt_posted_by; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_stock_receipt_posted_by ON gcmb.inventory_records USING btree (t5_posted_by) WHERE (t5_id IS NOT NULL);


--
-- Name: ix_tax_invoice_updated; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_tax_invoice_updated ON gcmb.booking_records USING btree (t9_updated_at DESC) WHERE (t9_booking_id IS NOT NULL);


--
-- Name: ix_user_account_role_id; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX ix_user_account_role_id ON gcmb.user_account USING btree (role_id);


--
-- Name: menu_item_branch_id_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX menu_item_branch_id_code_key ON gcmb.inventory_records USING btree (t3_branch_id, t3_code);


--
-- Name: menu_item_id_branch_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX menu_item_id_branch_id_key ON gcmb.inventory_records USING btree (t3_id, t3_branch_id);


--
-- Name: menu_item_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX menu_item_pkey ON gcmb.inventory_records USING btree (t3_id);


--
-- Name: one_pending_cash_handover; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX one_pending_cash_handover ON gcmb.cash_closing_handover USING btree (account_id) WHERE (received_at IS NULL);


--
-- Name: one_pending_drawer_funding; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX one_pending_drawer_funding ON gcmb.cash_drawer_funding USING btree (account_id) WHERE ((status)::text = 'REQUESTED'::text);


--
-- Name: operating_policy_effective; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX operating_policy_effective ON gcmb.administration_records USING btree (t12_policy_key, t12_effective_from DESC, t12_changed_at DESC) WHERE (t12_id IS NOT NULL);


--
-- Name: operating_policy_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX operating_policy_pkey ON gcmb.administration_records USING btree (t12_id);


--
-- Name: payment_request_id_booking_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payment_request_id_booking_id_key ON gcmb.booking_records USING btree (t6_id, t6_booking_id);


--
-- Name: payment_request_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payment_request_pkey ON gcmb.booking_records USING btree (t6_id);


--
-- Name: payment_request_reference_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payment_request_reference_code_key ON gcmb.booking_records USING btree (t6_reference_code);


--
-- Name: payroll_calendar_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payroll_calendar_pkey ON gcmb.workforce_records USING btree (t6_work_date);


--
-- Name: payroll_calendar_year_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payroll_calendar_year_pkey ON gcmb.workforce_records USING btree (t5_year);


--
-- Name: payroll_component_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payroll_component_pkey ON gcmb.workforce_records USING btree (t9_id);


--
-- Name: payroll_entry_period_id_employee_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payroll_entry_period_id_employee_id_key ON gcmb.workforce_records USING btree (t8_period_id, t8_employee_id);


--
-- Name: payroll_entry_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payroll_entry_pkey ON gcmb.workforce_records USING btree (t8_id);


--
-- Name: payroll_setting_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX payroll_setting_pkey ON gcmb.workforce_records USING btree (t4_effective_from);


--
-- Name: permission_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX permission_code_key ON gcmb.administration_records USING btree (t3_code);


--
-- Name: permission_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX permission_pkey ON gcmb.administration_records USING btree (t3_id);


--
-- Name: price_rule_code_version_unique; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX price_rule_code_version_unique ON gcmb.administration_records USING btree (t8_code, t8_version);


--
-- Name: price_rule_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX price_rule_pkey ON gcmb.administration_records USING btree (t8_id);


--
-- Name: refund_request_checkout_bill_unique; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX refund_request_checkout_bill_unique ON gcmb.booking_records USING btree (t7_checkout_bill_id);


--
-- Name: refund_request_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX refund_request_pkey ON gcmb.booking_records USING btree (t7_id);


--
-- Name: role_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX role_code_key ON gcmb.administration_records USING btree (t2_code);


--
-- Name: role_permission_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX role_permission_pkey ON gcmb.administration_records USING btree (t4_id);


--
-- Name: role_permission_role_id_permission_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX role_permission_role_id_permission_id_key ON gcmb.administration_records USING btree (t4_role_id, t4_permission_id);


--
-- Name: role_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX role_pkey ON gcmb.administration_records USING btree (t2_id);


--
-- Name: room_operating_status_history_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX room_operating_status_history_pkey ON gcmb.administration_records USING btree (t11_id);


--
-- Name: room_qr_session_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX room_qr_session_pkey ON gcmb.inventory_records USING btree (t4_id);


--
-- Name: room_qr_session_token_hash_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX room_qr_session_token_hash_key ON gcmb.inventory_records USING btree (t4_token_hash);


--
-- Name: room_type_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX room_type_code_key ON gcmb.administration_records USING btree (t7_code);


--
-- Name: room_type_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX room_type_pkey ON gcmb.administration_records USING btree (t7_id);


--
-- Name: salary_advance_idempotency_key_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX salary_advance_idempotency_key_key ON gcmb.workforce_records USING btree (t10_idempotency_key);


--
-- Name: salary_advance_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX salary_advance_pkey ON gcmb.workforce_records USING btree (t10_id);


--
-- Name: salary_payment_batch_evidence_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX salary_payment_batch_evidence_pkey ON gcmb.workforce_records USING btree (t15_batch_id);


--
-- Name: salary_payment_batch_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX salary_payment_batch_pkey ON gcmb.workforce_records USING btree (t14_id);


--
-- Name: salary_payment_evidence_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX salary_payment_evidence_pkey ON gcmb.workforce_records USING btree (t13_payment_id);


--
-- Name: salary_payment_idempotency_key_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX salary_payment_idempotency_key_key ON gcmb.workforce_records USING btree (t12_idempotency_key);


--
-- Name: salary_payment_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX salary_payment_pkey ON gcmb.workforce_records USING btree (t12_id);


--
-- Name: shift_cash_dispatch_pending; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX shift_cash_dispatch_pending ON gcmb.shift_cash_dispatch USING btree (branch_id, business_date) WHERE ((status)::text = 'DISCREPANCY'::text);


--
-- Name: shift_cash_handover_pending; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE INDEX shift_cash_handover_pending ON gcmb.shift_cash_handover USING btree (branch_id, business_date) WHERE ((status)::text = 'DISCREPANCY'::text);


--
-- Name: shift_template_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX shift_template_code_key ON gcmb.workforce_records USING btree (t1_code);


--
-- Name: shift_template_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX shift_template_pkey ON gcmb.workforce_records USING btree (t1_id);


--
-- Name: shift_template_start_minute_end_minute_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX shift_template_start_minute_end_minute_key ON gcmb.workforce_records USING btree (t1_start_minute, t1_end_minute);


--
-- Name: source_import_batch_branch_id_source_system_source_sha256_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX source_import_batch_branch_id_source_system_source_sha256_key ON gcmb.finance_records USING btree (t25_branch_id, t25_source_system, t25_source_sha256);


--
-- Name: source_import_batch_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX source_import_batch_pkey ON gcmb.finance_records USING btree (t25_id);


--
-- Name: source_import_record_batch_id_source_sheet_source_row_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX source_import_record_batch_id_source_sheet_source_row_key ON gcmb.finance_records USING btree (t26_batch_id, t26_source_sheet, t26_source_row);


--
-- Name: source_import_record_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX source_import_record_pkey ON gcmb.finance_records USING btree (t26_id);


--
-- Name: stock_receipt_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX stock_receipt_code_key ON gcmb.inventory_records USING btree (t5_code);


--
-- Name: stock_receipt_id_branch_id_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX stock_receipt_id_branch_id_key ON gcmb.inventory_records USING btree (t5_id, t5_branch_id);


--
-- Name: stock_receipt_line_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX stock_receipt_line_pkey ON gcmb.inventory_records USING btree (t6_id);


--
-- Name: stock_receipt_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX stock_receipt_pkey ON gcmb.inventory_records USING btree (t5_id);


--
-- Name: tax_invoice_read_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX tax_invoice_read_pkey ON gcmb.booking_records USING btree (t10_booking_id, t10_user_id);


--
-- Name: tax_invoice_request_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX tax_invoice_request_pkey ON gcmb.booking_records USING btree (t9_booking_id);


--
-- Name: unit_code_key; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX unit_code_key ON gcmb.inventory_records USING btree (t1_code);


--
-- Name: unit_pkey; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX unit_pkey ON gcmb.inventory_records USING btree (t1_id);


--
-- Name: uq_active_asset_transfer; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_active_asset_transfer ON gcmb.inventory_records USING btree (t13_asset_id) WHERE ((t13_status)::text = ANY (ARRAY[('REQUESTED'::character varying)::text, ('IN_TRANSIT'::character varying)::text]));


--
-- Name: uq_active_assignment; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_active_assignment ON gcmb.shift_assignment USING btree (shift_id, employee_id) WHERE ((status)::text = 'CONFIRMED'::text);


--
-- Name: uq_active_stay; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_active_stay ON gcmb.room_allocation USING btree (booking_id) WHERE ((state)::text = 'OCCUPIED'::text);


--
-- Name: uq_expense_paid; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_expense_paid ON gcmb.finance_records USING btree (t23_expense_id) WHERE ((t23_status)::text = 'PAID'::text);


--
-- Name: uq_expense_pending; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_expense_pending ON gcmb.finance_records USING btree (t23_expense_id) WHERE ((t23_status)::text = 'PENDING'::text);


--
-- Name: uq_room_mr_code; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_room_mr_code ON gcmb.room USING btree (mr_code);


--
-- Name: uq_salary_paid; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_salary_paid ON gcmb.workforce_records USING btree (t12_payroll_entry_id) WHERE ((t12_status)::text = 'PAID'::text);


--
-- Name: uq_salary_pending; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_salary_pending ON gcmb.workforce_records USING btree (t12_payroll_entry_id) WHERE ((t12_status)::text = 'PENDING'::text);


--
-- Name: uq_stock_receipt_post; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_stock_receipt_post ON gcmb.stock_movement USING btree (receipt_line_id) WHERE ((kind)::text = 'RECEIPT'::text);


--
-- Name: uq_stock_sale_post; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_stock_sale_post ON gcmb.stock_movement USING btree (order_line_id) WHERE ((kind)::text = 'SALE'::text);


--
-- Name: uq_user_email_ci; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_user_email_ci ON gcmb.user_account USING btree (lower((email)::text));


--
-- Name: uq_user_username_ci; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX uq_user_username_ci ON gcmb.user_account USING btree (lower((username)::text));


--
-- Name: ux_asset_category_global_code; Type: INDEX; Schema: gcmb; Owner: -
--

CREATE UNIQUE INDEX ux_asset_category_global_code ON gcmb.inventory_records USING btree (t7_code) WHERE (t7_branch_id IS NULL);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: attendance_issue attendance_issue_lock; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER attendance_issue_lock BEFORE INSERT OR DELETE OR UPDATE ON gcmb.attendance_issue FOR EACH ROW EXECUTE FUNCTION gcmb.guard_attendance_issue_change();


--
-- Name: attendance attendance_lock; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER attendance_lock BEFORE INSERT OR DELETE OR UPDATE ON gcmb.attendance FOR EACH ROW EXECUTE FUNCTION gcmb.guard_attendance_change();


--
-- Name: booking booking_active_branch; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER booking_active_branch BEFORE INSERT ON gcmb.booking FOR EACH ROW EXECUTE FUNCTION gcmb.require_active_branch();


--
-- Name: branch_manager_assignment branch_manager_limit; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER branch_manager_limit BEFORE INSERT OR UPDATE ON gcmb.branch_manager_assignment FOR EACH ROW EXECUTE FUNCTION gcmb.enforce_branch_manager_limit();


--
-- Name: business_adjustment business_adjustment_period_guard; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER business_adjustment_period_guard BEFORE INSERT ON gcmb.business_adjustment FOR EACH ROW EXECUTE FUNCTION gcmb.require_open_financial_period();


--
-- Name: daily_cash_closing cash_closing_history; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER cash_closing_history BEFORE DELETE OR UPDATE ON gcmb.daily_cash_closing FOR EACH ROW EXECUTE FUNCTION gcmb.protect_submitted_cash_closing();


--
-- Name: cash_closing_handover cash_handover_history; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER cash_handover_history BEFORE INSERT OR DELETE OR UPDATE ON gcmb.cash_closing_handover FOR EACH ROW EXECUTE FUNCTION gcmb.protect_cash_handover();


--
-- Name: room_allocation checkout_guard_allocation; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER checkout_guard_allocation BEFORE INSERT OR UPDATE ON gcmb.room_allocation FOR EACH ROW EXECUTE FUNCTION gcmb.guard_checkout_allocation();


--
-- Name: booking_charge checkout_guard_charge; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER checkout_guard_charge BEFORE INSERT OR DELETE OR UPDATE ON gcmb.booking_charge FOR EACH ROW EXECUTE FUNCTION gcmb.guard_checkout_charge();


--
-- Name: order_line checkout_guard_order; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER checkout_guard_order BEFORE INSERT OR DELETE OR UPDATE ON gcmb.order_line FOR EACH ROW EXECUTE FUNCTION gcmb.guard_checkout_charge();


--
-- Name: fb_order checkout_guard_order_header; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER checkout_guard_order_header BEFORE INSERT OR DELETE OR UPDATE ON gcmb.fb_order FOR EACH ROW EXECUTE FUNCTION gcmb.guard_checkout_charge();


--
-- Name: shift_assignment closed_employee_assignment; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER closed_employee_assignment BEFORE INSERT OR DELETE OR UPDATE ON gcmb.shift_assignment FOR EACH ROW EXECUTE FUNCTION gcmb.guard_closed_employee_assignment();


--
-- Name: employee employee_account_status; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER employee_account_status AFTER INSERT OR UPDATE OF status, user_id ON gcmb.employee FOR EACH ROW EXECUTE FUNCTION gcmb.lock_inactive_employee_account();


--
-- Name: scheduled_shift employee_closed_shift; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER employee_closed_shift BEFORE DELETE OR UPDATE ON gcmb.scheduled_shift FOR EACH ROW EXECUTE FUNCTION gcmb.guard_employee_closed_shift();


--
-- Name: financial_entry financial_entry_guard; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER financial_entry_guard BEFORE INSERT ON gcmb.financial_entry FOR EACH ROW EXECUTE FUNCTION gcmb.validate_financial_entry();


--
-- Name: financial_transaction financial_period_guard; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER financial_period_guard BEFORE INSERT ON gcmb.financial_transaction FOR EACH ROW EXECUTE FUNCTION gcmb.require_open_financial_period();


--
-- Name: deposit_entry guard_deposit; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER guard_deposit BEFORE INSERT ON gcmb.deposit_entry FOR EACH ROW EXECUTE FUNCTION gcmb.validate_deposit_entry();


--
-- Name: cash_closing_report guard_till_state; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER guard_till_state BEFORE DELETE OR UPDATE ON gcmb.cash_closing_report FOR EACH ROW EXECUTE FUNCTION gcmb.guard_till_report_state();


--
-- Name: administration_records immutable_audit; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_audit BEFORE DELETE OR UPDATE ON gcmb.administration_records FOR EACH ROW WHEN ((old.t13_id IS NOT NULL)) EXECUTE FUNCTION gcmb.schema39_reject_history_mutation('audit_event');


--
-- Name: booking_records immutable_booking_event; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_booking_event BEFORE DELETE OR UPDATE ON gcmb.booking_records FOR EACH ROW WHEN ((old.t1_id IS NOT NULL)) EXECUTE FUNCTION gcmb.schema39_reject_history_mutation('booking_event');


--
-- Name: business_adjustment immutable_business_adjustment; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_business_adjustment BEFORE DELETE OR UPDATE ON gcmb.business_adjustment FOR EACH ROW EXECUTE FUNCTION gcmb.reject_history_mutation();


--
-- Name: booking_records immutable_checkout_cash_reclassification; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_checkout_cash_reclassification BEFORE DELETE OR UPDATE ON gcmb.booking_records FOR EACH ROW WHEN ((old.t8_payment_id IS NOT NULL)) EXECUTE FUNCTION gcmb.schema39_reject_history_mutation('checkout_cash_reclassification');


--
-- Name: deposit_entry immutable_deposit_entry; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_deposit_entry BEFORE DELETE OR UPDATE ON gcmb.deposit_entry FOR EACH ROW EXECUTE FUNCTION gcmb.reject_history_mutation();


--
-- Name: finance_records immutable_expense_approval; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_expense_approval BEFORE DELETE OR UPDATE ON gcmb.finance_records FOR EACH ROW WHEN ((old.t21_id IS NOT NULL)) EXECUTE FUNCTION gcmb.schema39_reject_history_mutation('expense_approval');


--
-- Name: financial_entry immutable_financial_entry; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_financial_entry BEFORE DELETE OR UPDATE ON gcmb.financial_entry FOR EACH ROW EXECUTE FUNCTION gcmb.reject_history_mutation();


--
-- Name: financial_transaction immutable_financial_transaction; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_financial_transaction BEFORE DELETE OR UPDATE ON gcmb.financial_transaction FOR EACH ROW EXECUTE FUNCTION gcmb.reject_history_mutation();


--
-- Name: payment immutable_payment; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_payment BEFORE DELETE OR UPDATE ON gcmb.payment FOR EACH ROW EXECUTE FUNCTION gcmb.reject_history_mutation();


--
-- Name: stock_movement immutable_stock_movement; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER immutable_stock_movement BEFORE DELETE OR UPDATE ON gcmb.stock_movement FOR EACH ROW EXECUTE FUNCTION gcmb.reject_history_mutation();


--
-- Name: attendance_period lock_attendance_period; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER lock_attendance_period BEFORE DELETE OR UPDATE ON gcmb.attendance_period FOR EACH ROW EXECUTE FUNCTION gcmb.no_reopen_period();


--
-- Name: financial_period lock_financial_period; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER lock_financial_period BEFORE DELETE OR UPDATE ON gcmb.financial_period FOR EACH ROW EXECUTE FUNCTION gcmb.guard_financial_period_change();


--
-- Name: payroll_period lock_payroll_period; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER lock_payroll_period BEFORE DELETE OR UPDATE ON gcmb.payroll_period FOR EACH ROW EXECUTE FUNCTION gcmb.protect_payroll_period();


--
-- Name: finance_records retain_cash_remittance; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER retain_cash_remittance BEFORE DELETE OR UPDATE ON gcmb.finance_records FOR EACH ROW WHEN ((old.t6_id IS NOT NULL)) EXECUTE FUNCTION gcmb.retain_till_report_history();


--
-- Name: cash_drawer_funding retain_drawer_funding; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER retain_drawer_funding BEFORE DELETE OR UPDATE ON gcmb.cash_drawer_funding FOR EACH ROW EXECUTE FUNCTION gcmb.protect_drawer_funding();


--
-- Name: workforce_records retain_employee_closing; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER retain_employee_closing BEFORE DELETE OR UPDATE ON gcmb.workforce_records FOR EACH ROW WHEN ((old.t2_period_id IS NOT NULL)) EXECUTE FUNCTION gcmb.retain_employee_closing();


--
-- Name: shift_cash_dispatch retain_shift_cash_dispatch; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER retain_shift_cash_dispatch BEFORE DELETE OR UPDATE ON gcmb.shift_cash_dispatch FOR EACH ROW EXECUTE FUNCTION gcmb.protect_shift_cash_handover();


--
-- Name: shift_cash_handover retain_shift_cash_handover; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER retain_shift_cash_handover BEFORE DELETE OR UPDATE ON gcmb.shift_cash_handover FOR EACH ROW EXECUTE FUNCTION gcmb.protect_shift_cash_handover();


--
-- Name: finance_records retain_till_evidence; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER retain_till_evidence BEFORE DELETE OR UPDATE ON gcmb.finance_records FOR EACH ROW WHEN ((old.t4_closing_id IS NOT NULL)) EXECUTE FUNCTION gcmb.retain_till_report_history();


--
-- Name: finance_records retain_till_revision; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER retain_till_revision BEFORE DELETE OR UPDATE ON gcmb.finance_records FOR EACH ROW WHEN ((old.t3_closing_id IS NOT NULL)) EXECUTE FUNCTION gcmb.retain_till_report_history();


--
-- Name: room room_active_branch; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER room_active_branch BEFORE INSERT OR UPDATE ON gcmb.room FOR EACH ROW EXECUTE FUNCTION gcmb.require_active_branch();


--
-- Name: stock_movement stock_post; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER stock_post BEFORE INSERT ON gcmb.stock_movement FOR EACH ROW EXECUTE FUNCTION gcmb.post_stock_movement();


--
-- Name: payment validate_payment; Type: TRIGGER; Schema: gcmb; Owner: -
--

CREATE TRIGGER validate_payment BEFORE INSERT ON gcmb.payment FOR EACH ROW EXECUTE FUNCTION gcmb.validate_customer_payment();


--
-- Name: workforce_records advance_application_advance_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT advance_application_advance_id_fkey FOREIGN KEY (t11_advance_id) REFERENCES gcmb.workforce_records(t10_id) ON DELETE RESTRICT;


--
-- Name: workforce_records advance_application_payroll_entry_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT advance_application_payroll_entry_id_fkey FOREIGN KEY (t11_payroll_entry_id) REFERENCES gcmb.workforce_records(t8_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_branch_id_fkey FOREIGN KEY (t9_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_category_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_category_branch_id_fkey FOREIGN KEY (t7_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_category_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_category_id_fkey FOREIGN KEY (t9_category_id) REFERENCES gcmb.inventory_records(t7_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_expense_id_fkey FOREIGN KEY (t9_expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_incident_affected_room_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_affected_room_id_fkey FOREIGN KEY (t10_affected_room_id) REFERENCES gcmb.room(id) ON DELETE SET NULL;


--
-- Name: inventory_records asset_incident_assessed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_assessed_by_fkey FOREIGN KEY (t10_assessed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_incident_asset_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_asset_id_fkey FOREIGN KEY (t10_asset_id) REFERENCES gcmb.inventory_records(t9_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_incident_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_branch_id_fkey FOREIGN KEY (t10_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_incident_evidence_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_evidence_id_fkey FOREIGN KEY (t10_evidence_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_incident_progress_incident_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_progress_incident_id_fkey FOREIGN KEY (t11_incident_id) REFERENCES gcmb.inventory_records(t10_id);


--
-- Name: inventory_records asset_incident_replacement_asset_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_replacement_asset_id_fkey FOREIGN KEY (t10_replacement_asset_id) REFERENCES gcmb.inventory_records(t9_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_incident_reported_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_incident_reported_by_fkey FOREIGN KEY (t10_reported_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_repair_evidence_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_repair_evidence_id_fkey FOREIGN KEY (t12_evidence_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_repair_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_repair_expense_id_fkey FOREIGN KEY (t12_expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_repair_incident_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_repair_incident_id_fkey FOREIGN KEY (t12_incident_id) REFERENCES gcmb.inventory_records(t10_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_repair_invoice_attachment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_repair_invoice_attachment_id_fkey FOREIGN KEY (t12_invoice_attachment_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_repair_transfer_attachment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_repair_transfer_attachment_id_fkey FOREIGN KEY (t12_transfer_attachment_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_repair_verified_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_repair_verified_by_fkey FOREIGN KEY (t12_verified_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_room_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_room_id_branch_id_fkey FOREIGN KEY (t9_room_id, t9_branch_id) REFERENCES gcmb.room(id, branch_id);


--
-- Name: inventory_records asset_room_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_room_id_fkey FOREIGN KEY (t9_room_id) REFERENCES gcmb.room(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_asset_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_asset_id_fkey FOREIGN KEY (t13_asset_id) REFERENCES gcmb.inventory_records(t9_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_from_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_from_branch_id_fkey FOREIGN KEY (t13_from_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_handed_over_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_handed_over_by_fkey FOREIGN KEY (t13_handed_over_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_initiated_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_initiated_by_fkey FOREIGN KEY (t13_initiated_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_received_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_received_by_fkey FOREIGN KEY (t13_received_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_to_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_to_branch_id_fkey FOREIGN KEY (t13_to_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_to_room_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_to_room_id_fkey FOREIGN KEY (t13_to_room_id) REFERENCES gcmb.room(id) ON DELETE RESTRICT;


--
-- Name: inventory_records asset_transfer_to_room_id_to_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT asset_transfer_to_room_id_to_branch_id_fkey FOREIGN KEY (t13_to_room_id, t13_to_branch_id) REFERENCES gcmb.room(id, branch_id);


--
-- Name: administration_records attachment_uploaded_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT attachment_uploaded_by_fkey FOREIGN KEY (t6_uploaded_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: attendance attendance_assignment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance
    ADD CONSTRAINT attendance_assignment_id_fkey FOREIGN KEY (assignment_id) REFERENCES gcmb.shift_assignment(id) ON DELETE RESTRICT;


--
-- Name: attendance_issue attendance_issue_attendance_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_issue
    ADD CONSTRAINT attendance_issue_attendance_id_fkey FOREIGN KEY (attendance_id) REFERENCES gcmb.attendance(id) ON DELETE RESTRICT;


--
-- Name: attendance_issue attendance_issue_reported_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_issue
    ADD CONSTRAINT attendance_issue_reported_by_fkey FOREIGN KEY (reported_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: attendance_issue attendance_issue_resolved_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_issue
    ADD CONSTRAINT attendance_issue_resolved_by_fkey FOREIGN KEY (resolved_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: attendance_period attendance_period_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_period
    ADD CONSTRAINT attendance_period_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: attendance_period attendance_period_closed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance_period
    ADD CONSTRAINT attendance_period_closed_by_fkey FOREIGN KEY (closed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: attendance attendance_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance
    ADD CONSTRAINT attendance_period_id_fkey FOREIGN KEY (period_id) REFERENCES gcmb.attendance_period(id) ON DELETE RESTRICT;


--
-- Name: attendance attendance_recorded_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.attendance
    ADD CONSTRAINT attendance_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: administration_records audit_event_actor_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT audit_event_actor_id_fkey FOREIGN KEY (t13_actor_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: administration_records audit_event_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT audit_event_branch_id_fkey FOREIGN KEY (t13_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: administration_records auth_token_selected_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT auth_token_selected_branch_id_fkey FOREIGN KEY (t14_selected_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: administration_records auth_token_user_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT auth_token_user_id_fkey FOREIGN KEY (t14_user_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: bank_transaction bank_transaction_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bank_transaction
    ADD CONSTRAINT bank_transaction_account_id_fkey FOREIGN KEY (account_id) REFERENCES gcmb.financial_account(id) ON DELETE RESTRICT;


--
-- Name: bank_transaction bank_transaction_resolved_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.bank_transaction
    ADD CONSTRAINT bank_transaction_resolved_by_fkey FOREIGN KEY (resolved_by) REFERENCES gcmb.user_account(id);


--
-- Name: booking_records bill_booking_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_booking_id_branch_id_fkey FOREIGN KEY (t4_booking_id, t4_branch_id) REFERENCES gcmb.booking(id, branch_id);


--
-- Name: booking_records bill_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_booking_id_fkey FOREIGN KEY (t4_booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: booking_records bill_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_branch_id_fkey FOREIGN KEY (t4_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: booking_records bill_discount_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_discount_by_fkey FOREIGN KEY (t4_discount_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records bill_issued_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_issued_by_fkey FOREIGN KEY (t4_issued_by) REFERENCES gcmb.user_account(id);


--
-- Name: booking_records bill_line_bill_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_line_bill_id_fkey FOREIGN KEY (t5_bill_id) REFERENCES gcmb.booking_records(t4_id) ON DELETE RESTRICT;


--
-- Name: booking_records bill_line_booking_charge_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_line_booking_charge_id_fkey FOREIGN KEY (t5_booking_charge_id) REFERENCES gcmb.booking_charge(id) ON DELETE RESTRICT;


--
-- Name: booking_records bill_line_order_line_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT bill_line_order_line_id_fkey FOREIGN KEY (t5_order_line_id) REFERENCES gcmb.order_line(id) ON DELETE RESTRICT;


--
-- Name: booking booking_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking
    ADD CONSTRAINT booking_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: booking_charge booking_charge_allocation_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_charge
    ADD CONSTRAINT booking_charge_allocation_id_booking_id_fkey FOREIGN KEY (allocation_id, booking_id) REFERENCES gcmb.room_allocation(id, booking_id);


--
-- Name: booking_charge booking_charge_allocation_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_charge
    ADD CONSTRAINT booking_charge_allocation_id_fkey FOREIGN KEY (allocation_id) REFERENCES gcmb.room_allocation(id) ON DELETE RESTRICT;


--
-- Name: booking_charge booking_charge_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_charge
    ADD CONSTRAINT booking_charge_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: booking_charge booking_charge_combo_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_charge
    ADD CONSTRAINT booking_charge_combo_id_fkey FOREIGN KEY (combo_id) REFERENCES gcmb.administration_records(t9_id) ON DELETE RESTRICT;


--
-- Name: booking_charge booking_charge_price_rule_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_charge
    ADD CONSTRAINT booking_charge_price_rule_id_fkey FOREIGN KEY (price_rule_id) REFERENCES gcmb.administration_records(t8_id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_combo_item_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_combo_item_booking_id_fkey FOREIGN KEY (t3_booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_combo_item_combo_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_combo_item_combo_item_id_fkey FOREIGN KEY (t3_combo_item_id) REFERENCES gcmb.administration_records(t10_id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_combo_item_menu_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_combo_item_menu_item_id_fkey FOREIGN KEY (t3_menu_item_id) REFERENCES gcmb.inventory_records(t3_id) ON DELETE RESTRICT;


--
-- Name: booking booking_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking
    ADD CONSTRAINT booking_created_by_fkey FOREIGN KEY (created_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_event_actor_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_event_actor_id_fkey FOREIGN KEY (t1_actor_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_event_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_event_booking_id_fkey FOREIGN KEY (t1_booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_hourly_meter_allocation_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_hourly_meter_allocation_id_fkey FOREIGN KEY (t2_allocation_id) REFERENCES gcmb.room_allocation(id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_hourly_meter_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_hourly_meter_booking_id_fkey FOREIGN KEY (t2_booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_hourly_meter_price_rule_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_hourly_meter_price_rule_id_fkey FOREIGN KEY (t2_price_rule_id) REFERENCES gcmb.administration_records(t8_id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_hourly_meter_started_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_hourly_meter_started_by_fkey FOREIGN KEY (t2_started_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records booking_hourly_meter_stopped_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT booking_hourly_meter_stopped_by_fkey FOREIGN KEY (t2_stopped_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking booking_room_type_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking
    ADD CONSTRAINT booking_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES gcmb.administration_records(t7_id);


--
-- Name: workforce_records branch_employee_pay_rate_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT branch_employee_pay_rate_branch_id_fkey FOREIGN KEY (t3_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: workforce_records branch_employee_pay_rate_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT branch_employee_pay_rate_employee_id_fkey FOREIGN KEY (t3_employee_id) REFERENCES gcmb.employee(id);


--
-- Name: workforce_records branch_payroll_submission_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT branch_payroll_submission_branch_id_fkey FOREIGN KEY (t7_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: workforce_records branch_payroll_submission_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT branch_payroll_submission_employee_id_fkey FOREIGN KEY (t7_employee_id) REFERENCES gcmb.employee(id);


--
-- Name: workforce_records branch_payroll_submission_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT branch_payroll_submission_period_id_fkey FOREIGN KEY (t7_period_id) REFERENCES gcmb.payroll_period(id);


--
-- Name: workforce_records branch_payroll_submission_submitted_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT branch_payroll_submission_submitted_by_fkey FOREIGN KEY (t7_submitted_by) REFERENCES gcmb.user_account(id);


--
-- Name: business_adjustment business_adjustment_bill_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.business_adjustment
    ADD CONSTRAINT business_adjustment_bill_id_fkey FOREIGN KEY (bill_id) REFERENCES gcmb.booking_records(t4_id) ON DELETE RESTRICT;


--
-- Name: business_adjustment business_adjustment_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.business_adjustment
    ADD CONSTRAINT business_adjustment_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: business_adjustment business_adjustment_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.business_adjustment
    ADD CONSTRAINT business_adjustment_created_by_fkey FOREIGN KEY (created_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: business_adjustment business_adjustment_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.business_adjustment
    ADD CONSTRAINT business_adjustment_expense_id_fkey FOREIGN KEY (expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: business_adjustment business_adjustment_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.business_adjustment
    ADD CONSTRAINT business_adjustment_period_id_fkey FOREIGN KEY (period_id) REFERENCES gcmb.financial_period(id) ON DELETE RESTRICT;


--
-- Name: finance_records cash_closing_evidence_closing_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_closing_evidence_closing_id_fkey FOREIGN KEY (t2_closing_id) REFERENCES gcmb.daily_cash_closing(id);


--
-- Name: cash_closing_handover cash_closing_handover_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_handover
    ADD CONSTRAINT cash_closing_handover_account_id_fkey FOREIGN KEY (account_id) REFERENCES gcmb.financial_account(id);


--
-- Name: cash_closing_handover cash_closing_handover_closing_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_handover
    ADD CONSTRAINT cash_closing_handover_closing_id_fkey FOREIGN KEY (closing_id) REFERENCES gcmb.daily_cash_closing(id);


--
-- Name: cash_closing_handover cash_closing_handover_received_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_handover
    ADD CONSTRAINT cash_closing_handover_received_by_fkey FOREIGN KEY (received_by) REFERENCES gcmb.user_account(id);


--
-- Name: cash_closing_handover cash_closing_handover_requested_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_handover
    ADD CONSTRAINT cash_closing_handover_requested_by_fkey FOREIGN KEY (requested_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records cash_closing_notification_closing_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_closing_notification_closing_id_fkey FOREIGN KEY (t5_closing_id) REFERENCES gcmb.daily_cash_closing(id);


--
-- Name: finance_records cash_closing_notification_recipient_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_closing_notification_recipient_id_fkey FOREIGN KEY (t5_recipient_id) REFERENCES gcmb.user_account(id);


--
-- Name: cash_closing_report cash_closing_report_closing_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_report
    ADD CONSTRAINT cash_closing_report_closing_id_fkey FOREIGN KEY (closing_id) REFERENCES gcmb.daily_cash_closing(id);


--
-- Name: cash_closing_report cash_closing_report_closing_id_revision_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_closing_report
    ADD CONSTRAINT cash_closing_report_closing_id_revision_fkey FOREIGN KEY (closing_id, revision) REFERENCES gcmb.finance_records(t3_closing_id, t3_revision);


--
-- Name: finance_records cash_closing_report_revision_closing_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_closing_report_revision_closing_id_fkey FOREIGN KEY (t3_closing_id) REFERENCES gcmb.daily_cash_closing(id);


--
-- Name: finance_records cash_closing_report_revision_submitted_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_closing_report_revision_submitted_by_fkey FOREIGN KEY (t3_submitted_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records cash_closing_revision_evidence_closing_id_revision_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_closing_revision_evidence_closing_id_revision_fkey FOREIGN KEY (t4_closing_id, t4_revision) REFERENCES gcmb.finance_records(t3_closing_id, t3_revision);


--
-- Name: cash_drawer_funding cash_drawer_funding_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_funding
    ADD CONSTRAINT cash_drawer_funding_account_id_fkey FOREIGN KEY (account_id) REFERENCES gcmb.financial_account(id);


--
-- Name: cash_drawer_funding cash_drawer_funding_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_funding
    ADD CONSTRAINT cash_drawer_funding_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: cash_drawer_funding cash_drawer_funding_processed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_funding
    ADD CONSTRAINT cash_drawer_funding_processed_by_fkey FOREIGN KEY (processed_by) REFERENCES gcmb.user_account(id);


--
-- Name: cash_drawer_funding cash_drawer_funding_requested_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.cash_drawer_funding
    ADD CONSTRAINT cash_drawer_funding_requested_by_fkey FOREIGN KEY (requested_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records cash_drawer_remittance_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_drawer_remittance_account_id_fkey FOREIGN KEY (t6_account_id) REFERENCES gcmb.financial_account(id);


--
-- Name: finance_records cash_drawer_remittance_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_drawer_remittance_branch_id_fkey FOREIGN KEY (t6_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: finance_records cash_drawer_remittance_recorded_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_drawer_remittance_recorded_by_fkey FOREIGN KEY (t6_recorded_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records cash_reconciliation_closing_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_reconciliation_closing_id_fkey FOREIGN KEY (t1_closing_id) REFERENCES gcmb.daily_cash_closing(id) ON DELETE RESTRICT;


--
-- Name: finance_records cash_reconciliation_reviewed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT cash_reconciliation_reviewed_by_fkey FOREIGN KEY (t1_reviewed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records checkout_cash_reclassification_payment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT checkout_cash_reclassification_payment_id_fkey FOREIGN KEY (t8_payment_id) REFERENCES gcmb.payment(id);


--
-- Name: administration_records combo_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT combo_branch_id_fkey FOREIGN KEY (t9_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: administration_records combo_item_combo_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT combo_item_combo_id_fkey FOREIGN KEY (t10_combo_id) REFERENCES gcmb.administration_records(t9_id) ON DELETE RESTRICT;


--
-- Name: administration_records combo_item_menu_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT combo_item_menu_item_id_fkey FOREIGN KEY (t10_menu_item_id) REFERENCES gcmb.inventory_records(t3_id) ON DELETE RESTRICT;


--
-- Name: administration_records combo_room_type_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT combo_room_type_id_fkey FOREIGN KEY (t9_room_type_id) REFERENCES gcmb.administration_records(t7_id) ON DELETE RESTRICT;


--
-- Name: daily_cash_closing daily_cash_closing_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.daily_cash_closing
    ADD CONSTRAINT daily_cash_closing_account_id_fkey FOREIGN KEY (account_id) REFERENCES gcmb.financial_account(id) ON DELETE RESTRICT;


--
-- Name: daily_cash_closing daily_cash_closing_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.daily_cash_closing
    ADD CONSTRAINT daily_cash_closing_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: daily_cash_closing daily_cash_closing_submitted_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.daily_cash_closing
    ADD CONSTRAINT daily_cash_closing_submitted_by_fkey FOREIGN KEY (submitted_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: deposit deposit_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit
    ADD CONSTRAINT deposit_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: deposit_entry deposit_entry_actor_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: deposit_entry deposit_entry_bill_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_bill_id_fkey FOREIGN KEY (bill_id) REFERENCES gcmb.booking_records(t4_id) ON DELETE RESTRICT;


--
-- Name: deposit_entry deposit_entry_deposit_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_deposit_id_fkey FOREIGN KEY (deposit_id) REFERENCES gcmb.deposit(id) ON DELETE RESTRICT;


--
-- Name: deposit_entry deposit_entry_payment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_payment_id_fkey FOREIGN KEY (payment_id) REFERENCES gcmb.payment(id) ON DELETE RESTRICT;


--
-- Name: deposit_entry deposit_entry_refund_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.deposit_entry
    ADD CONSTRAINT deposit_entry_refund_id_fkey FOREIGN KEY (refund_id) REFERENCES gcmb.booking_records(t7_id) ON DELETE RESTRICT;


--
-- Name: employee_assignment employee_assignment_assigned_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_assignment
    ADD CONSTRAINT employee_assignment_assigned_by_fkey FOREIGN KEY (assigned_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: employee_assignment employee_assignment_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_assignment
    ADD CONSTRAINT employee_assignment_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: employee_assignment employee_assignment_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_assignment
    ADD CONSTRAINT employee_assignment_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES gcmb.employee(id) ON DELETE RESTRICT;


--
-- Name: workforce_records employee_attendance_closing_closed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT employee_attendance_closing_closed_by_fkey FOREIGN KEY (t2_closed_by) REFERENCES gcmb.user_account(id);


--
-- Name: workforce_records employee_attendance_closing_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT employee_attendance_closing_employee_id_fkey FOREIGN KEY (t2_employee_id) REFERENCES gcmb.employee(id);


--
-- Name: workforce_records employee_attendance_closing_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT employee_attendance_closing_period_id_fkey FOREIGN KEY (t2_period_id) REFERENCES gcmb.attendance_period(id);


--
-- Name: employee_pay_rate employee_pay_rate_changed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_pay_rate
    ADD CONSTRAINT employee_pay_rate_changed_by_fkey FOREIGN KEY (changed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: employee_pay_rate employee_pay_rate_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee_pay_rate
    ADD CONSTRAINT employee_pay_rate_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES gcmb.employee(id) ON DELETE RESTRICT;


--
-- Name: employee employee_user_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.employee
    ADD CONSTRAINT employee_user_id_fkey FOREIGN KEY (user_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_approval_actor_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_approval_actor_id_fkey FOREIGN KEY (t21_actor_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_approval_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_approval_expense_id_fkey FOREIGN KEY (t21_expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_branch_id_fkey FOREIGN KEY (t18_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_category_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_category_id_fkey FOREIGN KEY (t18_category_id) REFERENCES gcmb.finance_records(t20_id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_evidence_attachment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_evidence_attachment_id_fkey FOREIGN KEY (t22_attachment_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_evidence_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_evidence_expense_id_fkey FOREIGN KEY (t22_expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_line_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_line_expense_id_fkey FOREIGN KEY (t19_expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_payment_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_payment_account_id_fkey FOREIGN KEY (t23_account_id) REFERENCES gcmb.financial_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_payment_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_payment_expense_id_fkey FOREIGN KEY (t23_expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_payment_processed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_payment_processed_by_fkey FOREIGN KEY (t23_processed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_personal_payer_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_personal_payer_id_fkey FOREIGN KEY (t18_personal_payer_id) REFERENCES gcmb.employee(id) ON DELETE RESTRICT;


--
-- Name: finance_records expense_requested_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT expense_requested_by_fkey FOREIGN KEY (t18_requested_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records export_job_attachment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT export_job_attachment_id_fkey FOREIGN KEY (t24_attachment_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: finance_records export_job_payroll_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT export_job_payroll_period_id_fkey FOREIGN KEY (t24_payroll_period_id) REFERENCES gcmb.payroll_period(id) ON DELETE RESTRICT;


--
-- Name: finance_records export_job_requested_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT export_job_requested_by_fkey FOREIGN KEY (t24_requested_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: fb_order fb_order_accepted_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_accepted_by_fkey FOREIGN KEY (accepted_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: fb_order fb_order_allocation_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_allocation_id_booking_id_fkey FOREIGN KEY (allocation_id, booking_id) REFERENCES gcmb.room_allocation(id, booking_id);


--
-- Name: fb_order fb_order_allocation_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_allocation_id_fkey FOREIGN KEY (allocation_id) REFERENCES gcmb.room_allocation(id) ON DELETE RESTRICT;


--
-- Name: fb_order fb_order_booking_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_booking_id_branch_id_fkey FOREIGN KEY (booking_id, branch_id) REFERENCES gcmb.booking(id, branch_id);


--
-- Name: fb_order fb_order_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: fb_order fb_order_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: fb_order fb_order_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_created_by_fkey FOREIGN KEY (created_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: fb_order fb_order_qr_session_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fb_order_qr_session_id_fkey FOREIGN KEY (qr_session_id) REFERENCES gcmb.inventory_records(t4_id) ON DELETE RESTRICT;


--
-- Name: finance_records finance_attachment_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_attachment_created_by_fkey FOREIGN KEY (t10_created_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_expense_allocation_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_allocation_branch_id_fkey FOREIGN KEY (t12_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: finance_records finance_expense_allocation_category_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_allocation_category_id_fkey FOREIGN KEY (t12_category_id) REFERENCES gcmb.finance_records(t8_id);


--
-- Name: finance_records finance_expense_allocation_request_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_allocation_request_id_fkey FOREIGN KEY (t12_request_id) REFERENCES gcmb.finance_records(t9_id);


--
-- Name: finance_records finance_expense_category_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_category_created_by_fkey FOREIGN KEY (t8_created_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_expense_request_accountant_reviewed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_request_accountant_reviewed_by_fkey FOREIGN KEY (t9_accountant_reviewed_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_expense_request_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_request_branch_id_fkey FOREIGN KEY (t9_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: finance_records finance_expense_request_category_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_request_category_id_fkey FOREIGN KEY (t9_category_id) REFERENCES gcmb.finance_records(t8_id);


--
-- Name: finance_records finance_expense_request_head_office_reviewed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_request_head_office_reviewed_by_fkey FOREIGN KEY (t9_head_office_reviewed_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_expense_request_paid_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_request_paid_by_fkey FOREIGN KEY (t9_paid_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_expense_request_requested_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_expense_request_requested_by_fkey FOREIGN KEY (t9_requested_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_fund_transfer_received_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_fund_transfer_received_by_fkey FOREIGN KEY (t7_received_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_fund_transfer_sent_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_fund_transfer_sent_by_fkey FOREIGN KEY (t7_sent_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_recurring_expense_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_branch_id_fkey FOREIGN KEY (t13_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: finance_records finance_recurring_expense_category_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_category_id_fkey FOREIGN KEY (t13_category_id) REFERENCES gcmb.finance_records(t8_id);


--
-- Name: finance_records finance_recurring_expense_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_created_by_fkey FOREIGN KEY (t13_created_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_recurring_expense_notice_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_notice_period_id_fkey FOREIGN KEY (t15_period_id) REFERENCES gcmb.finance_records(t14_id);


--
-- Name: finance_records finance_recurring_expense_notice_recipient_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_notice_recipient_id_fkey FOREIGN KEY (t15_recipient_id) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_recurring_expense_period_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_period_branch_id_fkey FOREIGN KEY (t14_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: finance_records finance_recurring_expense_period_category_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_period_category_id_fkey FOREIGN KEY (t14_category_id) REFERENCES gcmb.finance_records(t8_id);


--
-- Name: finance_records finance_recurring_expense_period_recurring_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_period_recurring_id_fkey FOREIGN KEY (t14_recurring_id) REFERENCES gcmb.finance_records(t13_id);


--
-- Name: finance_records finance_recurring_expense_period_request_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_period_request_id_fkey FOREIGN KEY (t14_request_id) REFERENCES gcmb.finance_records(t9_id);


--
-- Name: finance_records finance_recurring_expense_updated_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_recurring_expense_updated_by_fkey FOREIGN KEY (t13_updated_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_request_history_actor_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_request_history_actor_id_fkey FOREIGN KEY (t11_actor_id) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records finance_request_history_request_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_request_history_request_id_fkey FOREIGN KEY (t11_request_id) REFERENCES gcmb.finance_records(t9_id);


--
-- Name: finance_records finance_request_stock_receipt_receipt_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_request_stock_receipt_receipt_id_fkey FOREIGN KEY (t16_receipt_id) REFERENCES gcmb.inventory_records(t5_id) ON DELETE RESTRICT;


--
-- Name: finance_records finance_request_stock_receipt_request_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT finance_request_stock_receipt_request_id_fkey FOREIGN KEY (t16_request_id) REFERENCES gcmb.finance_records(t9_id) ON DELETE RESTRICT;


--
-- Name: financial_account financial_account_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_account
    ADD CONSTRAINT financial_account_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: financial_entry financial_entry_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_entry
    ADD CONSTRAINT financial_entry_account_id_fkey FOREIGN KEY (account_id) REFERENCES gcmb.financial_account(id) ON DELETE RESTRICT;


--
-- Name: financial_entry financial_entry_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_entry
    ADD CONSTRAINT financial_entry_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: financial_entry financial_entry_transaction_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_entry
    ADD CONSTRAINT financial_entry_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES gcmb.financial_transaction(id) ON DELETE RESTRICT;


--
-- Name: financial_period financial_period_closed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_period
    ADD CONSTRAINT financial_period_closed_by_fkey FOREIGN KEY (closed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_adjusts_transaction_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_adjusts_transaction_id_fkey FOREIGN KEY (adjusts_transaction_id) REFERENCES gcmb.financial_transaction(id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_created_by_fkey FOREIGN KEY (created_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_expense_payment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_expense_payment_id_fkey FOREIGN KEY (expense_payment_id) REFERENCES gcmb.finance_records(t23_id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_fund_transfer_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_fund_transfer_id_fkey FOREIGN KEY (fund_transfer_id) REFERENCES gcmb.finance_records(t17_id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_payment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_payment_id_fkey FOREIGN KEY (payment_id) REFERENCES gcmb.payment(id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_period_id_fkey FOREIGN KEY (period_id) REFERENCES gcmb.financial_period(id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_refund_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_refund_id_fkey FOREIGN KEY (refund_id) REFERENCES gcmb.booking_records(t7_id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_salary_advance_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_salary_advance_id_fkey FOREIGN KEY (salary_advance_id) REFERENCES gcmb.workforce_records(t10_id) ON DELETE RESTRICT;


--
-- Name: financial_transaction financial_transaction_salary_payment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.financial_transaction
    ADD CONSTRAINT financial_transaction_salary_payment_id_fkey FOREIGN KEY (salary_payment_id) REFERENCES gcmb.workforce_records(t12_id) ON DELETE RESTRICT;


--
-- Name: inventory_records fk_asset_image_attachment; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT fk_asset_image_attachment FOREIGN KEY (t9_image_attachment_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: branch_manager_assignment fk_branch_manager_assignment_assigner; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch_manager_assignment
    ADD CONSTRAINT fk_branch_manager_assignment_assigner FOREIGN KEY (assigned_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: branch_manager_assignment fk_branch_manager_assignment_branch; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch_manager_assignment
    ADD CONSTRAINT fk_branch_manager_assignment_branch FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: branch_manager_assignment fk_branch_manager_assignment_user; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.branch_manager_assignment
    ADD CONSTRAINT fk_branch_manager_assignment_user FOREIGN KEY (user_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: fb_order fk_fb_order_assigned_employee; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.fb_order
    ADD CONSTRAINT fk_fb_order_assigned_employee FOREIGN KEY (assigned_employee_id) REFERENCES gcmb.employee(id) ON DELETE RESTRICT;


--
-- Name: inventory_records fk_menu_item_deleted_by; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT fk_menu_item_deleted_by FOREIGN KEY (t3_deleted_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records fund_transfer_from_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT fund_transfer_from_account_id_fkey FOREIGN KEY (t17_from_account_id) REFERENCES gcmb.financial_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records fund_transfer_processed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT fund_transfer_processed_by_fkey FOREIGN KEY (t17_processed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: finance_records fund_transfer_to_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT fund_transfer_to_account_id_fkey FOREIGN KEY (t17_to_account_id) REFERENCES gcmb.financial_account(id) ON DELETE RESTRICT;


--
-- Name: inventory_records inventory_item_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT inventory_item_branch_id_fkey FOREIGN KEY (t2_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records inventory_item_unit_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT inventory_item_unit_id_fkey FOREIGN KEY (t2_unit_id) REFERENCES gcmb.inventory_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records menu_item_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT menu_item_branch_id_fkey FOREIGN KEY (t3_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records menu_item_inventory_item_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT menu_item_inventory_item_id_branch_id_fkey FOREIGN KEY (t3_inventory_item_id, t3_branch_id) REFERENCES gcmb.inventory_records(t2_id, t2_branch_id);


--
-- Name: inventory_records menu_item_inventory_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT menu_item_inventory_item_id_fkey FOREIGN KEY (t3_inventory_item_id) REFERENCES gcmb.inventory_records(t2_id) ON DELETE RESTRICT;


--
-- Name: administration_records operating_policy_changed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT operating_policy_changed_by_fkey FOREIGN KEY (t12_changed_by) REFERENCES gcmb.user_account(id);


--
-- Name: order_line order_line_booking_combo_item_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_booking_combo_item_id_booking_id_fkey FOREIGN KEY (booking_combo_item_id, booking_id) REFERENCES gcmb.booking_records(t3_id, t3_booking_id);


--
-- Name: order_line order_line_booking_combo_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_booking_combo_item_id_fkey FOREIGN KEY (booking_combo_item_id) REFERENCES gcmb.booking_records(t3_id) ON DELETE RESTRICT;


--
-- Name: order_line order_line_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: order_line order_line_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: order_line order_line_menu_item_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_menu_item_id_branch_id_fkey FOREIGN KEY (menu_item_id, branch_id) REFERENCES gcmb.inventory_records(t3_id, t3_branch_id);


--
-- Name: order_line order_line_menu_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_menu_item_id_fkey FOREIGN KEY (menu_item_id) REFERENCES gcmb.inventory_records(t3_id) ON DELETE RESTRICT;


--
-- Name: order_line order_line_order_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_order_id_booking_id_fkey FOREIGN KEY (order_id, booking_id) REFERENCES gcmb.fb_order(id, booking_id);


--
-- Name: order_line order_line_order_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_order_id_branch_id_fkey FOREIGN KEY (order_id, branch_id) REFERENCES gcmb.fb_order(id, branch_id);


--
-- Name: order_line order_line_order_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.order_line
    ADD CONSTRAINT order_line_order_id_fkey FOREIGN KEY (order_id) REFERENCES gcmb.fb_order(id) ON DELETE RESTRICT;


--
-- Name: payment payment_bank_transaction_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_bank_transaction_id_fkey FOREIGN KEY (bank_transaction_id) REFERENCES gcmb.bank_transaction(id) ON DELETE RESTRICT;


--
-- Name: payment payment_bill_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_bill_id_booking_id_fkey FOREIGN KEY (bill_id, booking_id) REFERENCES gcmb.booking_records(t4_id, t4_booking_id);


--
-- Name: payment payment_bill_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_bill_id_fkey FOREIGN KEY (bill_id) REFERENCES gcmb.booking_records(t4_id) ON DELETE RESTRICT;


--
-- Name: payment payment_booking_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_booking_id_branch_id_fkey FOREIGN KEY (booking_id, branch_id) REFERENCES gcmb.booking(id, branch_id);


--
-- Name: payment payment_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: payment payment_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: payment payment_received_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_received_by_fkey FOREIGN KEY (received_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records payment_request_account_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT payment_request_account_id_fkey FOREIGN KEY (t6_account_id) REFERENCES gcmb.financial_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records payment_request_bill_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT payment_request_bill_id_booking_id_fkey FOREIGN KEY (t6_bill_id, t6_booking_id) REFERENCES gcmb.booking_records(t4_id, t4_booking_id);


--
-- Name: booking_records payment_request_bill_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT payment_request_bill_id_fkey FOREIGN KEY (t6_bill_id) REFERENCES gcmb.booking_records(t4_id) ON DELETE RESTRICT;


--
-- Name: booking_records payment_request_booking_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT payment_request_booking_id_branch_id_fkey FOREIGN KEY (t6_booking_id, t6_branch_id) REFERENCES gcmb.booking(id, branch_id);


--
-- Name: booking_records payment_request_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT payment_request_booking_id_fkey FOREIGN KEY (t6_booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: booking_records payment_request_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT payment_request_branch_id_fkey FOREIGN KEY (t6_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: payment payment_request_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_request_id_booking_id_fkey FOREIGN KEY (request_id, booking_id) REFERENCES gcmb.booking_records(t6_id, t6_booking_id);


--
-- Name: payment payment_request_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payment
    ADD CONSTRAINT payment_request_id_fkey FOREIGN KEY (request_id) REFERENCES gcmb.booking_records(t6_id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_calendar_changed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_calendar_changed_by_fkey FOREIGN KEY (t6_changed_by) REFERENCES gcmb.user_account(id);


--
-- Name: workforce_records payroll_calendar_year_confirmed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_calendar_year_confirmed_by_fkey FOREIGN KEY (t5_confirmed_by) REFERENCES gcmb.user_account(id);


--
-- Name: workforce_records payroll_component_attendance_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_component_attendance_id_fkey FOREIGN KEY (t9_attendance_id) REFERENCES gcmb.attendance(id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_component_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_component_branch_id_fkey FOREIGN KEY (t9_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_component_pay_rate_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_component_pay_rate_id_fkey FOREIGN KEY (t9_pay_rate_id) REFERENCES gcmb.employee_pay_rate(id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_component_payroll_entry_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_component_payroll_entry_id_fkey FOREIGN KEY (t9_payroll_entry_id) REFERENCES gcmb.workforce_records(t8_id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_entry_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_entry_employee_id_fkey FOREIGN KEY (t8_employee_id) REFERENCES gcmb.employee(id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_entry_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_entry_period_id_fkey FOREIGN KEY (t8_period_id) REFERENCES gcmb.payroll_period(id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_entry_submitted_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_entry_submitted_branch_id_fkey FOREIGN KEY (t8_submitted_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: payroll_period payroll_period_confirmed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.payroll_period
    ADD CONSTRAINT payroll_period_confirmed_by_fkey FOREIGN KEY (confirmed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: workforce_records payroll_setting_changed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT payroll_setting_changed_by_fkey FOREIGN KEY (t4_changed_by) REFERENCES gcmb.user_account(id);


--
-- Name: administration_records price_rule_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT price_rule_branch_id_fkey FOREIGN KEY (t8_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: administration_records price_rule_room_type_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT price_rule_room_type_id_fkey FOREIGN KEY (t8_room_type_id) REFERENCES gcmb.administration_records(t7_id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_booking_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_booking_id_branch_id_fkey FOREIGN KEY (t7_booking_id, t7_branch_id) REFERENCES gcmb.booking(id, branch_id);


--
-- Name: booking_records refund_request_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_booking_id_fkey FOREIGN KEY (t7_booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_branch_id_fkey FOREIGN KEY (t7_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_checkout_bill_fk; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_checkout_bill_fk FOREIGN KEY (t7_checkout_bill_id, t7_booking_id) REFERENCES gcmb.booking_records(t4_id, t4_booking_id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_deposit_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_deposit_id_fkey FOREIGN KEY (t7_deposit_id) REFERENCES gcmb.deposit(id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_evidence_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_evidence_id_fkey FOREIGN KEY (t7_evidence_id) REFERENCES gcmb.administration_records(t6_id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_overpayment_transaction_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_overpayment_transaction_id_fkey FOREIGN KEY (t7_overpayment_transaction_id) REFERENCES gcmb.bank_transaction(id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_processed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_processed_by_fkey FOREIGN KEY (t7_processed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records refund_request_requested_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT refund_request_requested_by_fkey FOREIGN KEY (t7_requested_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: administration_records role_permission_permission_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT role_permission_permission_id_fkey FOREIGN KEY (t4_permission_id) REFERENCES gcmb.administration_records(t3_id) ON DELETE RESTRICT;


--
-- Name: administration_records role_permission_role_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT role_permission_role_id_fkey FOREIGN KEY (t4_role_id) REFERENCES gcmb.administration_records(t2_id) ON DELETE RESTRICT;


--
-- Name: room_allocation room_allocation_booking_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_booking_id_branch_id_fkey FOREIGN KEY (booking_id, branch_id) REFERENCES gcmb.booking(id, branch_id);


--
-- Name: room_allocation room_allocation_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: room_allocation room_allocation_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: room_allocation room_allocation_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_created_by_fkey FOREIGN KEY (created_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: room_allocation room_allocation_room_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_room_id_branch_id_fkey FOREIGN KEY (room_id, branch_id) REFERENCES gcmb.room(id, branch_id);


--
-- Name: room_allocation room_allocation_room_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room_allocation
    ADD CONSTRAINT room_allocation_room_id_fkey FOREIGN KEY (room_id) REFERENCES gcmb.room(id) ON DELETE RESTRICT;


--
-- Name: room room_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room
    ADD CONSTRAINT room_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: administration_records room_operating_status_history_changed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT room_operating_status_history_changed_by_fkey FOREIGN KEY (t11_changed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: administration_records room_operating_status_history_room_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.administration_records
    ADD CONSTRAINT room_operating_status_history_room_id_branch_id_fkey FOREIGN KEY (t11_room_id, t11_branch_id) REFERENCES gcmb.room(id, branch_id) ON DELETE RESTRICT;


--
-- Name: inventory_records room_qr_session_allocation_id_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT room_qr_session_allocation_id_booking_id_fkey FOREIGN KEY (t4_allocation_id, t4_booking_id) REFERENCES gcmb.room_allocation(id, booking_id);


--
-- Name: inventory_records room_qr_session_allocation_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT room_qr_session_allocation_id_fkey FOREIGN KEY (t4_allocation_id) REFERENCES gcmb.room_allocation(id) ON DELETE RESTRICT;


--
-- Name: inventory_records room_qr_session_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT room_qr_session_booking_id_fkey FOREIGN KEY (t4_booking_id) REFERENCES gcmb.booking(id) ON DELETE RESTRICT;


--
-- Name: room room_room_type_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.room
    ADD CONSTRAINT room_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES gcmb.administration_records(t7_id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_advance_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_advance_branch_id_fkey FOREIGN KEY (t10_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_advance_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_advance_employee_id_fkey FOREIGN KEY (t10_employee_id) REFERENCES gcmb.employee(id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_advance_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_advance_period_id_fkey FOREIGN KEY (t10_period_id) REFERENCES gcmb.payroll_period(id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_advance_processed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_advance_processed_by_fkey FOREIGN KEY (t10_processed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_payment_batch_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_batch_branch_id_fkey FOREIGN KEY (t14_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: workforce_records salary_payment_batch_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_batch_created_by_fkey FOREIGN KEY (t14_created_by) REFERENCES gcmb.user_account(id);


--
-- Name: workforce_records salary_payment_batch_evidence_batch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_batch_evidence_batch_id_fkey FOREIGN KEY (t15_batch_id) REFERENCES gcmb.workforce_records(t14_id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_payment_batch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_batch_id_fkey FOREIGN KEY (t12_batch_id) REFERENCES gcmb.workforce_records(t14_id);


--
-- Name: workforce_records salary_payment_batch_payroll_period_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_batch_payroll_period_id_fkey FOREIGN KEY (t14_payroll_period_id) REFERENCES gcmb.payroll_period(id);


--
-- Name: workforce_records salary_payment_evidence_payment_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_evidence_payment_id_fkey FOREIGN KEY (t13_payment_id) REFERENCES gcmb.workforce_records(t12_id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_payment_payroll_entry_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_payroll_entry_id_fkey FOREIGN KEY (t12_payroll_entry_id) REFERENCES gcmb.workforce_records(t8_id) ON DELETE RESTRICT;


--
-- Name: workforce_records salary_payment_processed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.workforce_records
    ADD CONSTRAINT salary_payment_processed_by_fkey FOREIGN KEY (t12_processed_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: scheduled_shift scheduled_shift_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.scheduled_shift
    ADD CONSTRAINT scheduled_shift_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: scheduled_shift scheduled_shift_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.scheduled_shift
    ADD CONSTRAINT scheduled_shift_created_by_fkey FOREIGN KEY (created_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: scheduled_shift scheduled_shift_template_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.scheduled_shift
    ADD CONSTRAINT scheduled_shift_template_id_fkey FOREIGN KEY (template_id) REFERENCES gcmb.workforce_records(t1_id) ON DELETE RESTRICT;


--
-- Name: shift_assignment shift_assignment_assigned_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_assignment
    ADD CONSTRAINT shift_assignment_assigned_by_fkey FOREIGN KEY (assigned_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: shift_assignment shift_assignment_employee_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_assignment
    ADD CONSTRAINT shift_assignment_employee_id_fkey FOREIGN KEY (employee_id) REFERENCES gcmb.employee(id) ON DELETE RESTRICT;


--
-- Name: shift_assignment shift_assignment_shift_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_assignment
    ADD CONSTRAINT shift_assignment_shift_id_fkey FOREIGN KEY (shift_id) REFERENCES gcmb.scheduled_shift(id) ON DELETE RESTRICT;


--
-- Name: shift_cash_dispatch shift_cash_dispatch_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_dispatch
    ADD CONSTRAINT shift_cash_dispatch_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: shift_cash_dispatch shift_cash_dispatch_handed_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_dispatch
    ADD CONSTRAINT shift_cash_dispatch_handed_by_fkey FOREIGN KEY (handed_by) REFERENCES gcmb.user_account(id);


--
-- Name: shift_cash_dispatch shift_cash_dispatch_resolved_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_dispatch
    ADD CONSTRAINT shift_cash_dispatch_resolved_by_fkey FOREIGN KEY (resolved_by) REFERENCES gcmb.user_account(id);


--
-- Name: shift_cash_handover shift_cash_handover_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_handover
    ADD CONSTRAINT shift_cash_handover_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: shift_cash_handover shift_cash_handover_received_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_handover
    ADD CONSTRAINT shift_cash_handover_received_by_fkey FOREIGN KEY (received_by) REFERENCES gcmb.user_account(id);


--
-- Name: shift_cash_handover shift_cash_handover_resolved_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.shift_cash_handover
    ADD CONSTRAINT shift_cash_handover_resolved_by_fkey FOREIGN KEY (resolved_by) REFERENCES gcmb.user_account(id);


--
-- Name: finance_records source_import_batch_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT source_import_batch_branch_id_fkey FOREIGN KEY (t25_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: finance_records source_import_record_batch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT source_import_record_batch_id_fkey FOREIGN KEY (t26_batch_id) REFERENCES gcmb.finance_records(t25_id);


--
-- Name: finance_records source_import_record_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.finance_records
    ADD CONSTRAINT source_import_record_branch_id_fkey FOREIGN KEY (t26_branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: stock_balance stock_balance_inventory_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_balance
    ADD CONSTRAINT stock_balance_inventory_item_id_fkey FOREIGN KEY (inventory_item_id) REFERENCES gcmb.inventory_records(t2_id) ON DELETE RESTRICT;


--
-- Name: stock_movement stock_movement_actor_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_movement
    ADD CONSTRAINT stock_movement_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: stock_movement stock_movement_inventory_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_movement
    ADD CONSTRAINT stock_movement_inventory_item_id_fkey FOREIGN KEY (inventory_item_id) REFERENCES gcmb.inventory_records(t2_id) ON DELETE RESTRICT;


--
-- Name: stock_movement stock_movement_order_line_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_movement
    ADD CONSTRAINT stock_movement_order_line_id_fkey FOREIGN KEY (order_line_id) REFERENCES gcmb.order_line(id) ON DELETE RESTRICT;


--
-- Name: stock_movement stock_movement_receipt_line_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_movement
    ADD CONSTRAINT stock_movement_receipt_line_id_fkey FOREIGN KEY (receipt_line_id) REFERENCES gcmb.inventory_records(t6_id) ON DELETE RESTRICT;


--
-- Name: stock_movement stock_movement_reverses_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.stock_movement
    ADD CONSTRAINT stock_movement_reverses_id_fkey FOREIGN KEY (reverses_id) REFERENCES gcmb.stock_movement(id) ON DELETE RESTRICT;


--
-- Name: inventory_records stock_receipt_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_branch_id_fkey FOREIGN KEY (t5_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records stock_receipt_expense_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_expense_id_fkey FOREIGN KEY (t5_expense_id) REFERENCES gcmb.finance_records(t18_id) ON DELETE RESTRICT;


--
-- Name: inventory_records stock_receipt_line_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_line_branch_id_fkey FOREIGN KEY (t6_branch_id) REFERENCES gcmb.administration_records(t1_id) ON DELETE RESTRICT;


--
-- Name: inventory_records stock_receipt_line_inventory_item_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_line_inventory_item_id_branch_id_fkey FOREIGN KEY (t6_inventory_item_id, t6_branch_id) REFERENCES gcmb.inventory_records(t2_id, t2_branch_id);


--
-- Name: inventory_records stock_receipt_line_inventory_item_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_line_inventory_item_id_fkey FOREIGN KEY (t6_inventory_item_id) REFERENCES gcmb.inventory_records(t2_id) ON DELETE RESTRICT;


--
-- Name: inventory_records stock_receipt_line_receipt_id_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_line_receipt_id_branch_id_fkey FOREIGN KEY (t6_receipt_id, t6_branch_id) REFERENCES gcmb.inventory_records(t5_id, t5_branch_id);


--
-- Name: inventory_records stock_receipt_line_receipt_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_line_receipt_id_fkey FOREIGN KEY (t6_receipt_id) REFERENCES gcmb.inventory_records(t5_id) ON DELETE RESTRICT;


--
-- Name: inventory_records stock_receipt_posted_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.inventory_records
    ADD CONSTRAINT stock_receipt_posted_by_fkey FOREIGN KEY (t5_posted_by) REFERENCES gcmb.user_account(id) ON DELETE RESTRICT;


--
-- Name: booking_records tax_invoice_read_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT tax_invoice_read_booking_id_fkey FOREIGN KEY (t10_booking_id) REFERENCES gcmb.booking_records(t9_booking_id);


--
-- Name: booking_records tax_invoice_read_user_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT tax_invoice_read_user_id_fkey FOREIGN KEY (t10_user_id) REFERENCES gcmb.user_account(id);


--
-- Name: booking_records tax_invoice_request_booking_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT tax_invoice_request_booking_id_fkey FOREIGN KEY (t9_booking_id) REFERENCES gcmb.booking(id);


--
-- Name: booking_records tax_invoice_request_created_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT tax_invoice_request_created_by_fkey FOREIGN KEY (t9_created_by) REFERENCES gcmb.user_account(id);


--
-- Name: booking_records tax_invoice_request_updated_by_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.booking_records
    ADD CONSTRAINT tax_invoice_request_updated_by_fkey FOREIGN KEY (t9_updated_by) REFERENCES gcmb.user_account(id);


--
-- Name: user_account user_account_branch_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.user_account
    ADD CONSTRAINT user_account_branch_id_fkey FOREIGN KEY (branch_id) REFERENCES gcmb.administration_records(t1_id);


--
-- Name: user_account user_account_role_id_fkey; Type: FK CONSTRAINT; Schema: gcmb; Owner: -
--

ALTER TABLE ONLY gcmb.user_account
    ADD CONSTRAINT user_account_role_id_fkey FOREIGN KEY (role_id) REFERENCES gcmb.administration_records(t2_id) ON DELETE RESTRICT;


--
-- PostgreSQL database dump complete
--

\unrestrict riRYlR25Z8VlO249HiNJ3PhUCs5lhkpkk8lQzetqgzVnMI49RxKqOiw1O3ZGOUT


--
-- PostgreSQL database dump
--

\restrict sM0D4QNGBtGGSPMD7fPAbE61HXk3SKgAYr23HNXbjzz2ZbhMSDwnWVotoLIhAOw

-- Dumped from database version 18.6
-- Dumped by pg_dump version 18.6

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Data for Name: flyway_schema_history; Type: TABLE DATA; Schema: public; Owner: -
--

COPY public.flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	1	initial schema	SQL	V1__initial_schema.sql	-213438555	gcmb_lab	2026-12-01 21:09:30.900242	1214	t
2	2	authentication	SQL	V2__authentication.sql	-1509439980	gcmb_lab	2026-12-01 21:09:32.228452	19	t
3	3	room price catalog	SQL	V3__room_price_catalog.sql	1759023455	gcmb_lab	2026-12-01 21:09:32.260358	21	t
4	4	versioned price rules	SQL	V4__versioned_price_rules.sql	2097460310	gcmb_lab	2026-12-01 21:09:32.289048	10	t
5	5	branch room management	SQL	V5__branch_room_management.sql	-262747397	gcmb_lab	2026-12-01 21:09:32.304525	17	t
6	6	account branch	SQL	V6__account_branch.sql	-170526702	gcmb_lab	2026-12-01 21:09:32.326477	2	t
7	7	booking guest count	SQL	V7__booking_guest_count.sql	-1144507679	gcmb_lab	2026-12-01 21:09:32.332369	2	t
8	8	reception deposit receipts	SQL	V8__reception_deposit_receipts.sql	-1023703378	gcmb_lab	2026-12-01 21:09:32.337792	4	t
9	9	schema qualified booking deposit triggers	SQL	V9__schema_qualified_booking_deposit_triggers.sql	-1892612968	gcmb_lab	2026-12-01 21:09:32.344976	2	t
10	10	booking hourly meter	SQL	V10__booking_hourly_meter.sql	-631648446	gcmb_lab	2026-12-01 21:09:32.350587	7	t
11	11	branch administration	SQL	V11__branch_administration.sql	-1319662077	gcmb_lab	2026-12-01 21:09:32.360889	2	t
12	12	checkout payment	SQL	V12__checkout_payment.sql	410552773	gcmb_lab	2026-12-01 21:09:32.366254	2	t
13	13	checkout cash draft	SQL	V13__checkout_cash_draft.sql	612912652	gcmb_lab	2026-12-01 21:09:32.371997	14	t
14	14	seed genz branches and accounts	SQL	V14__seed_genz_branches_and_accounts.sql	-249956911	gcmb_lab	2026-12-01 21:09:32.390407	50	t
15	15	set genz seed account passwords	SQL	V15__set_genz_seed_account_passwords.sql	944445954	gcmb_lab	2026-12-01 21:09:32.460052	2	t
16	16	retire room cleaning status	SQL	V16__retire_room_cleaning_status.sql	-459843835	gcmb_lab	2026-12-01 21:09:32.466877	2	t
17	17	release finished room allocations	SQL	V17__release_finished_room_allocations.sql	1803505670	gcmb_lab	2026-12-01 21:09:32.472257	3	t
18	18	allow three branch managers	SQL	V18__allow_three_branch_managers.sql	-549290049	gcmb_lab	2026-12-01 21:09:32.479475	4	t
19	19	managers with multiple branches	SQL	V19__managers_with_multiple_branches.sql	1470669707	gcmb_lab	2026-12-01 21:09:32.487485	5	t
20	20	limit two branch managers	SQL	V20__limit_two_branch_managers.sql	1501192618	gcmb_lab	2026-12-01 21:09:32.500429	6	t
21	21	menu item soft delete	SQL	V21__menu_item_soft_delete.sql	1459440146	gcmb_lab	2026-12-01 21:09:32.510459	5	t
22	22	menu item details and images	SQL	V22__menu_item_details_and_images.sql	-995905792	gcmb_lab	2026-12-01 21:09:32.522025	2	t
23	23	assign food orders to receptionists	SQL	V23__assign_food_orders_to_receptionists.sql	-1210895379	gcmb_lab	2026-12-01 21:09:32.527784	18	t
24	24	inventory management	SQL	V24__inventory_management.sql	1230281398	gcmb_lab	2026-12-01 21:09:32.553546	5	t
25	25	qualify stock movement trigger	SQL	V25__qualify_stock_movement_trigger.sql	-791404301	gcmb_lab	2026-12-01 21:09:32.563885	1	t
26	26	staff records	SQL	V26__staff_records.sql	-1515447727	gcmb_lab	2026-12-01 21:09:32.569839	5	t
27	27	tax invoice requests	SQL	V27__tax_invoice_requests.sql	-1100149776	gcmb_lab	2026-12-01 21:09:32.579635	10	t
28	28	shift schedule versions	SQL	V28__shift_schedule_versions.sql	-190664273	gcmb_lab	2026-12-01 21:09:32.593952	3	t
29	29	attendance record state	SQL	V29__attendance_record_state.sql	1427169007	gcmb_lab	2026-12-01 21:09:32.604161	4	t
30	30	asset category description	SQL	V30__asset_category_description.sql	-1698177128	gcmb_lab	2026-12-01 21:09:32.613066	3	t
31	31	equipment asset management	SQL	V31__equipment_asset_management.sql	1360635652	gcmb_lab	2026-12-01 21:09:32.618935	5	t
32	32	shared combo fnb sku	SQL	V32__shared_combo_fnb_sku.sql	-518340809	gcmb_lab	2026-12-01 21:09:32.628384	4	t
33	33	shared combo fnb identity	SQL	V33__shared_combo_fnb_identity.sql	1923902276	gcmb_lab	2026-12-01 21:09:32.639658	5	t
34	34	combo included fnb quantity	SQL	V34__combo_included_fnb_quantity.sql	1712058100	gcmb_lab	2026-12-01 21:09:32.648579	1	t
35	35	combo food gift and booking snapshot	SQL	V35__combo_food_gift_and_booking_snapshot.sql	22207210	gcmb_lab	2026-12-01 21:09:32.653361	3	t
36	36	equipment catalog and incident workflow	SQL	V36__equipment_catalog_and_incident_workflow.sql	622925342	gcmb_lab	2026-12-01 21:09:32.659149	12	t
37	37	incident approval workflow	SQL	V37__incident_approval_workflow.sql	1798804647	gcmb_lab	2026-12-01 21:09:32.675648	1	t
38	38	incident service provider and replacement details	SQL	V38__incident_service_provider_and_replacement_details.sql	709498388	gcmb_lab	2026-12-01 21:09:32.67966	1	t
39	39	incident repair invoice and transfer proof	SQL	V39__incident_repair_invoice_and_transfer_proof.sql	-549942008	gcmb_lab	2026-12-01 21:09:32.683283	4	t
40	40	finance fund and expense workflows	SQL	V40__finance_fund_and_expense_workflows.sql	456945827	gcmb_lab	2026-12-01 21:09:32.690612	40	t
41	41	payroll and cash closing	SQL	V41__payroll_and_cash_closing.sql	-97488013	gcmb_lab	2026-12-01 21:09:32.735651	20	t
42	42	branch payroll submission	SQL	V42__branch_payroll_submission.sql	1364011196	gcmb_lab	2026-12-01 21:09:32.762111	4	t
43	43	branch payroll parts	SQL	V43__branch_payroll_parts.sql	-300041297	gcmb_lab	2026-12-01 21:09:32.769755	7	t
44	44	financial transaction adjustment evidence	SQL	V44__financial_transaction_adjustment_evidence.sql	1977261332	gcmb_lab	2026-12-01 21:09:32.780155	4	t
45	45	financial period close note	SQL	V45__financial_period_close_note.sql	922101233	gcmb_lab	2026-12-01 21:09:32.787568	2	t
46	46	sepay period closed exception reason	SQL	V46__sepay_period_closed_exception_reason.sql	31997954	gcmb_lab	2026-12-01 21:09:32.793952	1	t
47	47	sepay exception resolution	SQL	V47__sepay_exception_resolution.sql	-321844245	gcmb_lab	2026-12-01 21:09:32.79791	2	t
48	48	expense category type and usage	SQL	V48__expense_category_type_and_usage.sql	1462964368	gcmb_lab	2026-12-01 21:09:32.802662	3	t
49	49	cash closing handover	SQL	V49__cash_closing_handover.sql	-394034126	gcmb_lab	2026-12-01 21:09:32.808559	8	t
50	50	daily till report	SQL	V50__daily_till_report.sql	249374911	gcmb_lab	2026-12-01 21:09:32.819995	25	t
51	51	drawer sweep and funding	SQL	V51__drawer_sweep_and_funding.sql	-635590383	gcmb_lab	2026-12-01 21:09:32.850437	15	t
52	52	employee attendance closing	SQL	V52__employee_attendance_closing.sql	1290345227	gcmb_lab	2026-12-01 21:09:32.871683	14	t
53	53	drawer funding recipient and evidence	SQL	V53__drawer_funding_recipient_and_evidence.sql	-1244978731	gcmb_lab	2026-12-01 21:09:32.899953	4	t
54	54	shift cash handover	SQL	V54__shift_cash_handover.sql	-144954991	gcmb_lab	2026-12-01 21:09:32.907602	12	t
55	55	checkout payment rounding	SQL	V55__checkout_payment_rounding.sql	-1460848650	gcmb_lab	2026-12-01 21:09:32.923005	2	t
56	56	shift cash dispatch	SQL	V56__shift_cash_dispatch.sql	1623851233	gcmb_lab	2026-12-01 21:09:32.928755	12	t
57	57	expense categories and allocations	SQL	V57__expense_categories_and_allocations.sql	859602547	gcmb_lab	2026-12-01 21:09:32.944624	14	t
58	58	recurring expenses	SQL	V58__recurring_expenses.sql	944508252	gcmb_lab	2026-12-01 21:09:32.963396	32	t
59	59	salary payment evidence	SQL	V59__salary_payment_evidence.sql	1294966352	gcmb_lab	2026-12-01 21:09:33.001034	6	t
60	60	booking room type before checkin	SQL	V60__booking_room_type_before_checkin.sql	1264832346	gcmb_lab	2026-12-01 21:09:33.010851	5	t
61	61	remove no show and expand booking sources	SQL	V61__remove_no_show_and_expand_booking_sources.sql	-315710632	gcmb_lab	2026-12-01 21:09:33.020417	2	t
62	62	inventory receipt expiry and categories	SQL	V62__inventory_receipt_expiry_and_categories.sql	1955995790	gcmb_lab	2026-12-01 21:09:33.027318	2	t
63	63	link stock receipts to expense requests	SQL	V63__link_stock_receipts_to_expense_requests.sql	777833790	gcmb_lab	2026-12-01 21:09:33.033413	7	t
64	64	expense payment methods	SQL	V64__expense_payment_methods.sql	-1448963983	gcmb_lab	2026-12-01 21:09:33.045616	2	t
65	65	source import reporting tables	SQL	V65__source_import_reporting_tables.sql	-1813682222	gcmb_lab	2026-12-01 21:09:33.051458	15	t
66	66	equipment asset code counters	SQL	V66__equipment_asset_code_counters.sql	-1240487493	gcmb_lab	2026-12-01 21:09:33.07065	6	t
67	67	cash closing notifications	SQL	V67__cash_closing_notifications.sql	943901939	gcmb_lab	2026-12-01 21:09:33.083231	6	t
68	68	checkout deposit refunds	SQL	V68__checkout_deposit_refunds.sql	-373126470	gcmb_lab	2026-12-01 21:09:33.092687	4	t
69	69	salary payment batches	SQL	V69__salary_payment_batches.sql	1475596078	gcmb_lab	2026-12-01 21:09:33.100676	7	t
70	72	release precheckin room assignments	SQL	V72__release_precheckin_room_assignments.sql	213448681	gcmb_lab	2026-12-01 21:09:33.115161	2	t
71	73	cancel unserved orders on closed bills	SQL	V73__cancel_unserved_orders_on_closed_bills.sql	-1117152212	gcmb_lab	2026-12-01 21:09:33.120279	5	t
72	74	operating policies	SQL	V74__operating_policies.sql	1315554118	gcmb_lab	2026-12-01 21:09:33.129351	7	t
73	75	configurable attendance reward	SQL	V75__configurable_attendance_reward.sql	-748706580	gcmb_lab	2026-12-01 21:09:33.140216	1	t
74	76	equipment transfer date	SQL	V76__equipment_transfer_date.sql	413052224	gcmb_lab	2026-12-01 21:09:33.145129	2	t
75	77	route pending reimbursements to head office	SQL	V77__route_pending_reimbursements_to_head_office.sql	-421188717	gcmb_lab	2026-12-01 21:09:33.149779	1	t
76	78	stock receipt names	SQL	V78__stock_receipt_names.sql	-491811286	gcmb_lab	2026-12-01 21:09:33.1542	3	t
77	79	allow financial period reopen	SQL	V79__allow_financial_period_reopen.sql	1560786366	gcmb_lab	2026-12-01 21:09:33.159333	4	t
78	80	drawer remittance source date	SQL	V80__drawer_remittance_source_date.sql	-59881725	gcmb_lab	2026-12-01 21:09:33.167764	1	t
79	81	incident room block and search	SQL	V81__incident_room_block_and_search.sql	-223552002	gcmb_lab	2026-12-01 21:09:33.171816	7	t
80	82	salary payment batch evidence	SQL	V82__salary_payment_batch_evidence.sql	-531579482	gcmb_lab	2026-12-01 21:09:33.182207	6	t
81	83	incident repair result condition	SQL	V83__incident_repair_result_condition.sql	785089350	gcmb_lab	2026-12-01 21:09:33.191709	1	t
\.


--
-- PostgreSQL database dump complete
--

\unrestrict sM0D4QNGBtGGSPMD7fPAbE61HXk3SKgAYr23HNXbjzz2ZbhMSDwnWVotoLIhAOw


COMMIT;
