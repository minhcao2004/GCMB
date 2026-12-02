-- Generated: consolidate 112 gcmb tables into 39 physical tables in gcmb_store.
-- Every original table name remains available as an auto-updatable view in schema gcmb with
-- identical columns, defaults, indexes (on the physical table), constraints and trigger rules,
-- so application SQL and business history are unchanged. Data is copied row by row; nothing is discarded.
SET LOCAL search_path = public;

-- 1. Physical tables (39)
CREATE SCHEMA gcmb_store;
CREATE TABLE "gcmb_store"."branch" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_branch" CHECK (kind IN ('branch')),
    "branch__id" uuid,
    "branch__code" character varying(60),
    "branch__name" character varying(200),
    "branch__address" text,
    "branch__phone" character varying(30),
    "branch__timezone" character varying(60),
    "branch__status" character varying(20),
    "branch__opened_on" date,
    "branch__closed_on" date,
    "branch__created_at" timestamp with time zone,
    "branch__notes" text,
    "branch__status_reason" text,
    "branch__updated_at" timestamp with time zone,
    CONSTRAINT "lab_required_branch" CHECK (NOT (kind = 'branch') OR ("branch__id" IS NOT NULL AND "branch__code" IS NOT NULL AND "branch__name" IS NOT NULL AND "branch__address" IS NOT NULL AND "branch__timezone" IS NOT NULL AND "branch__status" IS NOT NULL AND "branch__created_at" IS NOT NULL AND "branch__notes" IS NOT NULL AND "branch__status_reason" IS NOT NULL AND "branch__updated_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_branch" CHECK ((kind = 'branch') OR ("branch__id" IS NULL AND "branch__code" IS NULL AND "branch__name" IS NULL AND "branch__address" IS NULL AND "branch__phone" IS NULL AND "branch__timezone" IS NULL AND "branch__status" IS NULL AND "branch__opened_on" IS NULL AND "branch__closed_on" IS NULL AND "branch__created_at" IS NULL AND "branch__notes" IS NULL AND "branch__status_reason" IS NULL AND "branch__updated_at" IS NULL))
);
CREATE TABLE "gcmb_store"."access_catalog" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_access_catalog" CHECK (kind IN ('role', 'permission')),
    "role__id" uuid,
    "role__code" character varying(60),
    "role__name" character varying(200),
    "role__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_role" CHECK (NOT (kind = 'role') OR ("role__id" IS NOT NULL AND "role__code" IS NOT NULL AND "role__name" IS NOT NULL AND "role__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_role" CHECK ((kind = 'role') OR ("role__id" IS NULL AND "role__code" IS NULL AND "role__name" IS NULL AND "role__created_at" IS NULL)),
    "permission__id" uuid,
    "permission__code" character varying(60),
    "permission__name" character varying(200),
    "permission__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_permission" CHECK (NOT (kind = 'permission') OR ("permission__id" IS NOT NULL AND "permission__code" IS NOT NULL AND "permission__name" IS NOT NULL AND "permission__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_permission" CHECK ((kind = 'permission') OR ("permission__id" IS NULL AND "permission__code" IS NULL AND "permission__name" IS NULL AND "permission__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."assignment" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_assignment" CHECK (kind IN ('role_permission', 'branch_manager_assignment', 'employee_assignment')),
    "role_permission__id" uuid,
    "role_permission__role_id" uuid,
    "role_permission__permission_id" uuid,
    "role_permission__scope" character varying(20),
    "role_permission__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_role_permission" CHECK (NOT (kind = 'role_permission') OR ("role_permission__id" IS NOT NULL AND "role_permission__role_id" IS NOT NULL AND "role_permission__permission_id" IS NOT NULL AND "role_permission__scope" IS NOT NULL AND "role_permission__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_role_permission" CHECK ((kind = 'role_permission') OR ("role_permission__id" IS NULL AND "role_permission__role_id" IS NULL AND "role_permission__permission_id" IS NULL AND "role_permission__scope" IS NULL AND "role_permission__created_at" IS NULL)),
    "branch_manager_assignment__branch_id" uuid,
    "branch_manager_assignment__user_id" uuid,
    "branch_manager_assignment__assigned_by" uuid,
    "branch_manager_assignment__assigned_at" timestamp with time zone,
    CONSTRAINT "lab_required_branch_manager_assignment" CHECK (NOT (kind = 'branch_manager_assignment') OR ("branch_manager_assignment__branch_id" IS NOT NULL AND "branch_manager_assignment__user_id" IS NOT NULL AND "branch_manager_assignment__assigned_by" IS NOT NULL AND "branch_manager_assignment__assigned_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_branch_manager_assignment" CHECK ((kind = 'branch_manager_assignment') OR ("branch_manager_assignment__branch_id" IS NULL AND "branch_manager_assignment__user_id" IS NULL AND "branch_manager_assignment__assigned_by" IS NULL AND "branch_manager_assignment__assigned_at" IS NULL)),
    "employee_assignment__id" uuid,
    "employee_assignment__employee_id" uuid,
    "employee_assignment__branch_id" uuid,
    "employee_assignment__valid_from" timestamp with time zone,
    "employee_assignment__valid_to" timestamp with time zone,
    "employee_assignment__is_branch_manager" boolean,
    "employee_assignment__assigned_by" uuid,
    "employee_assignment__reason" text,
    "employee_assignment__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_employee_assignment" CHECK (NOT (kind = 'employee_assignment') OR ("employee_assignment__id" IS NOT NULL AND "employee_assignment__employee_id" IS NOT NULL AND "employee_assignment__branch_id" IS NOT NULL AND "employee_assignment__valid_from" IS NOT NULL AND "employee_assignment__is_branch_manager" IS NOT NULL AND "employee_assignment__assigned_by" IS NOT NULL AND "employee_assignment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_employee_assignment" CHECK ((kind = 'employee_assignment') OR ("employee_assignment__id" IS NULL AND "employee_assignment__employee_id" IS NULL AND "employee_assignment__branch_id" IS NULL AND "employee_assignment__valid_from" IS NULL AND "employee_assignment__valid_to" IS NULL AND "employee_assignment__is_branch_manager" IS NULL AND "employee_assignment__assigned_by" IS NULL AND "employee_assignment__reason" IS NULL AND "employee_assignment__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."user_account" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_user_account" CHECK (kind IN ('user_account')),
    "user_account__id" uuid,
    "user_account__username" character varying(100),
    "user_account__email" character varying(254),
    "user_account__password_hash" text,
    "user_account__role_id" uuid,
    "user_account__status" character varying(20),
    "user_account__failed_login_count" integer,
    "user_account__locked_until" timestamp with time zone,
    "user_account__last_login_at" timestamp with time zone,
    "user_account__password_changed_at" timestamp with time zone,
    "user_account__created_at" timestamp with time zone,
    "user_account__branch_id" uuid,
    CONSTRAINT "lab_required_user_account" CHECK (NOT (kind = 'user_account') OR ("user_account__id" IS NOT NULL AND "user_account__username" IS NOT NULL AND "user_account__email" IS NOT NULL AND "user_account__password_hash" IS NOT NULL AND "user_account__role_id" IS NOT NULL AND "user_account__status" IS NOT NULL AND "user_account__failed_login_count" IS NOT NULL AND "user_account__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_user_account" CHECK ((kind = 'user_account') OR ("user_account__id" IS NULL AND "user_account__username" IS NULL AND "user_account__email" IS NULL AND "user_account__password_hash" IS NULL AND "user_account__role_id" IS NULL AND "user_account__status" IS NULL AND "user_account__failed_login_count" IS NULL AND "user_account__locked_until" IS NULL AND "user_account__last_login_at" IS NULL AND "user_account__password_changed_at" IS NULL AND "user_account__created_at" IS NULL AND "user_account__branch_id" IS NULL))
);
CREATE TABLE "gcmb_store"."employee" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_employee" CHECK (kind IN ('employee')),
    "employee__id" uuid,
    "employee__code" character varying(60),
    "employee__user_id" uuid,
    "employee__full_name" character varying(200),
    "employee__identity_number" character varying(30),
    "employee__phone" character varying(30),
    "employee__address" text,
    "employee__bank_name" character varying(200),
    "employee__bank_account" character varying(60),
    "employee__bank_holder" character varying(200),
    "employee__hired_on" date,
    "employee__resigned_on" date,
    "employee__status" character varying(20),
    "employee__created_at" timestamp with time zone,
    "employee__position" character varying(60),
    "employee__contact_email" character varying(254),
    "employee__notes" text,
    "employee__version" bigint,
    CONSTRAINT "lab_required_employee" CHECK (NOT (kind = 'employee') OR ("employee__id" IS NOT NULL AND "employee__code" IS NOT NULL AND "employee__full_name" IS NOT NULL AND "employee__hired_on" IS NOT NULL AND "employee__status" IS NOT NULL AND "employee__created_at" IS NOT NULL AND "employee__position" IS NOT NULL AND "employee__notes" IS NOT NULL AND "employee__version" IS NOT NULL)),
    CONSTRAINT "lab_excluded_employee" CHECK ((kind = 'employee') OR ("employee__id" IS NULL AND "employee__code" IS NULL AND "employee__user_id" IS NULL AND "employee__full_name" IS NULL AND "employee__identity_number" IS NULL AND "employee__phone" IS NULL AND "employee__address" IS NULL AND "employee__bank_name" IS NULL AND "employee__bank_account" IS NULL AND "employee__bank_holder" IS NULL AND "employee__hired_on" IS NULL AND "employee__resigned_on" IS NULL AND "employee__status" IS NULL AND "employee__created_at" IS NULL AND "employee__position" IS NULL AND "employee__contact_email" IS NULL AND "employee__notes" IS NULL AND "employee__version" IS NULL))
);
CREATE TABLE "gcmb_store"."security_record" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_security_record" CHECK (kind IN ('auth_token', 'auth_rate_limit', 'room_qr_session')),
    "auth_token__id" uuid,
    "auth_token__user_id" uuid,
    "auth_token__token_hash" text,
    "auth_token__kind" character varying(20),
    "auth_token__expires_at" timestamp with time zone,
    "auth_token__used_at" timestamp with time zone,
    "auth_token__revoked_at" timestamp with time zone,
    "auth_token__created_at" timestamp with time zone,
    "auth_token__code_hash" text,
    "auth_token__failed_attempts" integer,
    "auth_token__selected_branch_id" uuid,
    CONSTRAINT "lab_required_auth_token" CHECK (NOT (kind = 'auth_token') OR ("auth_token__id" IS NOT NULL AND "auth_token__user_id" IS NOT NULL AND "auth_token__token_hash" IS NOT NULL AND "auth_token__kind" IS NOT NULL AND "auth_token__expires_at" IS NOT NULL AND "auth_token__created_at" IS NOT NULL AND "auth_token__failed_attempts" IS NOT NULL)),
    CONSTRAINT "lab_excluded_auth_token" CHECK ((kind = 'auth_token') OR ("auth_token__id" IS NULL AND "auth_token__user_id" IS NULL AND "auth_token__token_hash" IS NULL AND "auth_token__kind" IS NULL AND "auth_token__expires_at" IS NULL AND "auth_token__used_at" IS NULL AND "auth_token__revoked_at" IS NULL AND "auth_token__created_at" IS NULL AND "auth_token__code_hash" IS NULL AND "auth_token__failed_attempts" IS NULL AND "auth_token__selected_branch_id" IS NULL)),
    "auth_rate_limit__bucket_key" character varying(100),
    "auth_rate_limit__window_start" timestamp with time zone,
    "auth_rate_limit__attempts" integer,
    CONSTRAINT "lab_required_auth_rate_limit" CHECK (NOT (kind = 'auth_rate_limit') OR ("auth_rate_limit__bucket_key" IS NOT NULL AND "auth_rate_limit__window_start" IS NOT NULL AND "auth_rate_limit__attempts" IS NOT NULL)),
    CONSTRAINT "lab_excluded_auth_rate_limit" CHECK ((kind = 'auth_rate_limit') OR ("auth_rate_limit__bucket_key" IS NULL AND "auth_rate_limit__window_start" IS NULL AND "auth_rate_limit__attempts" IS NULL)),
    "room_qr_session__id" uuid,
    "room_qr_session__booking_id" uuid,
    "room_qr_session__allocation_id" uuid,
    "room_qr_session__token_hash" text,
    "room_qr_session__expires_at" timestamp with time zone,
    "room_qr_session__revoked_at" timestamp with time zone,
    "room_qr_session__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_room_qr_session" CHECK (NOT (kind = 'room_qr_session') OR ("room_qr_session__id" IS NOT NULL AND "room_qr_session__booking_id" IS NOT NULL AND "room_qr_session__allocation_id" IS NOT NULL AND "room_qr_session__token_hash" IS NOT NULL AND "room_qr_session__expires_at" IS NOT NULL AND "room_qr_session__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_room_qr_session" CHECK ((kind = 'room_qr_session') OR ("room_qr_session__id" IS NULL AND "room_qr_session__booking_id" IS NULL AND "room_qr_session__allocation_id" IS NULL AND "room_qr_session__token_hash" IS NULL AND "room_qr_session__expires_at" IS NULL AND "room_qr_session__revoked_at" IS NULL AND "room_qr_session__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."activity_history" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_activity_history" CHECK (kind IN ('audit_event', 'room_operating_status_history', 'booking_event', 'finance_request_history', 'asset_incident_progress')),
    "audit_event__id" uuid,
    "audit_event__actor_id" uuid,
    "audit_event__branch_id" uuid,
    "audit_event__action" character varying(60),
    "audit_event__entity_type" character varying(60),
    "audit_event__entity_id" uuid,
    "audit_event__before_data" jsonb,
    "audit_event__after_data" jsonb,
    "audit_event__reason" text,
    "audit_event__request_id" character varying(100),
    "audit_event__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_audit_event" CHECK (NOT (kind = 'audit_event') OR ("audit_event__id" IS NOT NULL AND "audit_event__action" IS NOT NULL AND "audit_event__entity_type" IS NOT NULL AND "audit_event__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_audit_event" CHECK ((kind = 'audit_event') OR ("audit_event__id" IS NULL AND "audit_event__actor_id" IS NULL AND "audit_event__branch_id" IS NULL AND "audit_event__action" IS NULL AND "audit_event__entity_type" IS NULL AND "audit_event__entity_id" IS NULL AND "audit_event__before_data" IS NULL AND "audit_event__after_data" IS NULL AND "audit_event__reason" IS NULL AND "audit_event__request_id" IS NULL AND "audit_event__created_at" IS NULL)),
    "room_operating_status_history__id" uuid,
    "room_operating_status_history__room_id" uuid,
    "room_operating_status_history__branch_id" uuid,
    "room_operating_status_history__previous_status" character varying(25),
    "room_operating_status_history__new_status" character varying(25),
    "room_operating_status_history__reason" text,
    "room_operating_status_history__expected_ready_at" timestamp with time zone,
    "room_operating_status_history__changed_by" uuid,
    "room_operating_status_history__changed_at" timestamp with time zone,
    CONSTRAINT "lab_required_room_operating_status_history" CHECK (NOT (kind = 'room_operating_status_history') OR ("room_operating_status_history__id" IS NOT NULL AND "room_operating_status_history__room_id" IS NOT NULL AND "room_operating_status_history__branch_id" IS NOT NULL AND "room_operating_status_history__previous_status" IS NOT NULL AND "room_operating_status_history__new_status" IS NOT NULL AND "room_operating_status_history__reason" IS NOT NULL AND "room_operating_status_history__changed_by" IS NOT NULL AND "room_operating_status_history__changed_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_room_operating_status_history" CHECK ((kind = 'room_operating_status_history') OR ("room_operating_status_history__id" IS NULL AND "room_operating_status_history__room_id" IS NULL AND "room_operating_status_history__branch_id" IS NULL AND "room_operating_status_history__previous_status" IS NULL AND "room_operating_status_history__new_status" IS NULL AND "room_operating_status_history__reason" IS NULL AND "room_operating_status_history__expected_ready_at" IS NULL AND "room_operating_status_history__changed_by" IS NULL AND "room_operating_status_history__changed_at" IS NULL)),
    "booking_event__id" uuid,
    "booking_event__booking_id" uuid,
    "booking_event__actor_id" uuid,
    "booking_event__event_type" character varying(60),
    "booking_event__reason" text,
    "booking_event__details" jsonb,
    "booking_event__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_booking_event" CHECK (NOT (kind = 'booking_event') OR ("booking_event__id" IS NOT NULL AND "booking_event__booking_id" IS NOT NULL AND "booking_event__actor_id" IS NOT NULL AND "booking_event__event_type" IS NOT NULL AND "booking_event__details" IS NOT NULL AND "booking_event__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_booking_event" CHECK ((kind = 'booking_event') OR ("booking_event__id" IS NULL AND "booking_event__booking_id" IS NULL AND "booking_event__actor_id" IS NULL AND "booking_event__event_type" IS NULL AND "booking_event__reason" IS NULL AND "booking_event__details" IS NULL AND "booking_event__created_at" IS NULL)),
    "finance_request_history__id" uuid,
    "finance_request_history__request_id" uuid,
    "finance_request_history__actor_id" uuid,
    "finance_request_history__action" character varying(32),
    "finance_request_history__note" character varying(1000),
    "finance_request_history__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_finance_request_history" CHECK (NOT (kind = 'finance_request_history') OR ("finance_request_history__id" IS NOT NULL AND "finance_request_history__request_id" IS NOT NULL AND "finance_request_history__actor_id" IS NOT NULL AND "finance_request_history__action" IS NOT NULL AND "finance_request_history__note" IS NOT NULL AND "finance_request_history__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_request_history" CHECK ((kind = 'finance_request_history') OR ("finance_request_history__id" IS NULL AND "finance_request_history__request_id" IS NULL AND "finance_request_history__actor_id" IS NULL AND "finance_request_history__action" IS NULL AND "finance_request_history__note" IS NULL AND "finance_request_history__created_at" IS NULL)),
    "asset_incident_progress__id" uuid,
    "asset_incident_progress__incident_id" uuid,
    "asset_incident_progress__logged_by" uuid,
    "asset_incident_progress__status" character varying(20),
    "asset_incident_progress__note" text,
    "asset_incident_progress__expected_completion_on" date,
    "asset_incident_progress__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_asset_incident_progress" CHECK (NOT (kind = 'asset_incident_progress') OR ("asset_incident_progress__id" IS NOT NULL AND "asset_incident_progress__incident_id" IS NOT NULL AND "asset_incident_progress__logged_by" IS NOT NULL AND "asset_incident_progress__status" IS NOT NULL AND "asset_incident_progress__note" IS NOT NULL AND "asset_incident_progress__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_asset_incident_progress" CHECK ((kind = 'asset_incident_progress') OR ("asset_incident_progress__id" IS NULL AND "asset_incident_progress__incident_id" IS NULL AND "asset_incident_progress__logged_by" IS NULL AND "asset_incident_progress__status" IS NULL AND "asset_incident_progress__note" IS NULL AND "asset_incident_progress__expected_completion_on" IS NULL AND "asset_incident_progress__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."file_record" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_file_record" CHECK (kind IN ('attachment', 'finance_attachment', 'expense_evidence')),
    "attachment__id" uuid,
    "attachment__object_key" text,
    "attachment__original_name" character varying(200),
    "attachment__mime_type" character varying(100),
    "attachment__byte_size" bigint,
    "attachment__sha256" character varying(64),
    "attachment__uploaded_by" uuid,
    "attachment__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_attachment" CHECK (NOT (kind = 'attachment') OR ("attachment__id" IS NOT NULL AND "attachment__object_key" IS NOT NULL AND "attachment__original_name" IS NOT NULL AND "attachment__mime_type" IS NOT NULL AND "attachment__byte_size" IS NOT NULL AND "attachment__sha256" IS NOT NULL AND "attachment__uploaded_by" IS NOT NULL AND "attachment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_attachment" CHECK ((kind = 'attachment') OR ("attachment__id" IS NULL AND "attachment__object_key" IS NULL AND "attachment__original_name" IS NULL AND "attachment__mime_type" IS NULL AND "attachment__byte_size" IS NULL AND "attachment__sha256" IS NULL AND "attachment__uploaded_by" IS NULL AND "attachment__created_at" IS NULL)),
    "finance_attachment__id" uuid,
    "finance_attachment__owner_type" character varying(24),
    "finance_attachment__owner_id" uuid,
    "finance_attachment__kind" character varying(24),
    "finance_attachment__object_key" character varying(260),
    "finance_attachment__original_name" character varying(200),
    "finance_attachment__mime_type" character varying(100),
    "finance_attachment__byte_size" bigint,
    "finance_attachment__sha256" character(64),
    "finance_attachment__created_by" uuid,
    "finance_attachment__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_finance_attachment" CHECK (NOT (kind = 'finance_attachment') OR ("finance_attachment__id" IS NOT NULL AND "finance_attachment__owner_type" IS NOT NULL AND "finance_attachment__owner_id" IS NOT NULL AND "finance_attachment__kind" IS NOT NULL AND "finance_attachment__object_key" IS NOT NULL AND "finance_attachment__original_name" IS NOT NULL AND "finance_attachment__mime_type" IS NOT NULL AND "finance_attachment__byte_size" IS NOT NULL AND "finance_attachment__sha256" IS NOT NULL AND "finance_attachment__created_by" IS NOT NULL AND "finance_attachment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_attachment" CHECK ((kind = 'finance_attachment') OR ("finance_attachment__id" IS NULL AND "finance_attachment__owner_type" IS NULL AND "finance_attachment__owner_id" IS NULL AND "finance_attachment__kind" IS NULL AND "finance_attachment__object_key" IS NULL AND "finance_attachment__original_name" IS NULL AND "finance_attachment__mime_type" IS NULL AND "finance_attachment__byte_size" IS NULL AND "finance_attachment__sha256" IS NULL AND "finance_attachment__created_by" IS NULL AND "finance_attachment__created_at" IS NULL)),
    "expense_evidence__id" uuid,
    "expense_evidence__expense_id" uuid,
    "expense_evidence__attachment_id" uuid,
    "expense_evidence__kind" character varying(60),
    "expense_evidence__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_expense_evidence" CHECK (NOT (kind = 'expense_evidence') OR ("expense_evidence__id" IS NOT NULL AND "expense_evidence__expense_id" IS NOT NULL AND "expense_evidence__attachment_id" IS NOT NULL AND "expense_evidence__kind" IS NOT NULL AND "expense_evidence__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_expense_evidence" CHECK ((kind = 'expense_evidence') OR ("expense_evidence__id" IS NULL AND "expense_evidence__expense_id" IS NULL AND "expense_evidence__attachment_id" IS NULL AND "expense_evidence__kind" IS NULL AND "expense_evidence__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."catalog_entry" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_catalog_entry" CHECK (kind IN ('room_type', 'unit', 'asset_category', 'expense_category', 'finance_expense_category')),
    "room_type__id" uuid,
    "room_type__code" character varying(60),
    "room_type__name" character varying(200),
    "room_type__mode" character varying(20),
    "room_type__capacity" integer,
    "room_type__description" text,
    "room_type__active" boolean,
    "room_type__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_room_type" CHECK (NOT (kind = 'room_type') OR ("room_type__id" IS NOT NULL AND "room_type__code" IS NOT NULL AND "room_type__name" IS NOT NULL AND "room_type__mode" IS NOT NULL AND "room_type__capacity" IS NOT NULL AND "room_type__active" IS NOT NULL AND "room_type__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_room_type" CHECK ((kind = 'room_type') OR ("room_type__id" IS NULL AND "room_type__code" IS NULL AND "room_type__name" IS NULL AND "room_type__mode" IS NULL AND "room_type__capacity" IS NULL AND "room_type__description" IS NULL AND "room_type__active" IS NULL AND "room_type__created_at" IS NULL)),
    "unit__id" uuid,
    "unit__code" character varying(60),
    "unit__name" character varying(200),
    "unit__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_unit" CHECK (NOT (kind = 'unit') OR ("unit__id" IS NOT NULL AND "unit__code" IS NOT NULL AND "unit__name" IS NOT NULL AND "unit__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_unit" CHECK ((kind = 'unit') OR ("unit__id" IS NULL AND "unit__code" IS NULL AND "unit__name" IS NULL AND "unit__created_at" IS NULL)),
    "asset_category__id" uuid,
    "asset_category__branch_id" uuid,
    "asset_category__code" character varying(60),
    "asset_category__name" character varying(200),
    "asset_category__active" boolean,
    "asset_category__created_at" timestamp with time zone,
    "asset_category__description" character varying(500),
    CONSTRAINT "lab_required_asset_category" CHECK (NOT (kind = 'asset_category') OR ("asset_category__id" IS NOT NULL AND "asset_category__code" IS NOT NULL AND "asset_category__name" IS NOT NULL AND "asset_category__active" IS NOT NULL AND "asset_category__created_at" IS NOT NULL AND "asset_category__description" IS NOT NULL)),
    CONSTRAINT "lab_excluded_asset_category" CHECK ((kind = 'asset_category') OR ("asset_category__id" IS NULL AND "asset_category__branch_id" IS NULL AND "asset_category__code" IS NULL AND "asset_category__name" IS NULL AND "asset_category__active" IS NULL AND "asset_category__created_at" IS NULL AND "asset_category__description" IS NULL)),
    "expense_category__id" uuid,
    "expense_category__code" character varying(60),
    "expense_category__name" character varying(200),
    "expense_category__class" character varying(10),
    "expense_category__active" boolean,
    "expense_category__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_expense_category" CHECK (NOT (kind = 'expense_category') OR ("expense_category__id" IS NOT NULL AND "expense_category__code" IS NOT NULL AND "expense_category__name" IS NOT NULL AND "expense_category__class" IS NOT NULL AND "expense_category__active" IS NOT NULL AND "expense_category__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_expense_category" CHECK ((kind = 'expense_category') OR ("expense_category__id" IS NULL AND "expense_category__code" IS NULL AND "expense_category__name" IS NULL AND "expense_category__class" IS NULL AND "expense_category__active" IS NULL AND "expense_category__created_at" IS NULL)),
    "finance_expense_category__id" uuid,
    "finance_expense_category__code" character varying(40),
    "finance_expense_category__name" character varying(120),
    "finance_expense_category__description" character varying(500),
    "finance_expense_category__active" boolean,
    "finance_expense_category__created_by" uuid,
    "finance_expense_category__created_at" timestamp with time zone,
    "finance_expense_category__updated_at" timestamp with time zone,
    "finance_expense_category__cost_type" character varying(5),
    "finance_expense_category__category_group" character varying(20),
    "finance_expense_category__cost_nature" character varying(10),
    "finance_expense_category__recognition_mode" character varying(12),
    "finance_expense_category__default_allocation_months" integer,
    "finance_expense_category__invoice_required" boolean,
    "finance_expense_category__reimbursement_allowed" boolean,
    CONSTRAINT "lab_required_finance_expense_category" CHECK (NOT (kind = 'finance_expense_category') OR ("finance_expense_category__id" IS NOT NULL AND "finance_expense_category__code" IS NOT NULL AND "finance_expense_category__name" IS NOT NULL AND "finance_expense_category__description" IS NOT NULL AND "finance_expense_category__active" IS NOT NULL AND "finance_expense_category__created_by" IS NOT NULL AND "finance_expense_category__created_at" IS NOT NULL AND "finance_expense_category__updated_at" IS NOT NULL AND "finance_expense_category__cost_type" IS NOT NULL AND "finance_expense_category__category_group" IS NOT NULL AND "finance_expense_category__cost_nature" IS NOT NULL AND "finance_expense_category__recognition_mode" IS NOT NULL AND "finance_expense_category__invoice_required" IS NOT NULL AND "finance_expense_category__reimbursement_allowed" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_expense_category" CHECK ((kind = 'finance_expense_category') OR ("finance_expense_category__id" IS NULL AND "finance_expense_category__code" IS NULL AND "finance_expense_category__name" IS NULL AND "finance_expense_category__description" IS NULL AND "finance_expense_category__active" IS NULL AND "finance_expense_category__created_by" IS NULL AND "finance_expense_category__created_at" IS NULL AND "finance_expense_category__updated_at" IS NULL AND "finance_expense_category__cost_type" IS NULL AND "finance_expense_category__category_group" IS NULL AND "finance_expense_category__cost_nature" IS NULL AND "finance_expense_category__recognition_mode" IS NULL AND "finance_expense_category__default_allocation_months" IS NULL AND "finance_expense_category__invoice_required" IS NULL AND "finance_expense_category__reimbursement_allowed" IS NULL))
);
CREATE TABLE "gcmb_store"."room" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_room" CHECK (kind IN ('room')),
    "room__id" uuid,
    "room__branch_id" uuid,
    "room__room_type_id" uuid,
    "room__code" character varying(60),
    "room__name" character varying(200),
    "room__capacity" integer,
    "room__operating_status" character varying(25),
    "room__created_at" timestamp with time zone,
    "room__floor_number" integer,
    "room__description" text,
    "room__status_reason" text,
    "room__expected_ready_at" timestamp with time zone,
    "room__mr_code" character varying(40),
    CONSTRAINT "lab_required_room" CHECK (NOT (kind = 'room') OR ("room__id" IS NOT NULL AND "room__branch_id" IS NOT NULL AND "room__room_type_id" IS NOT NULL AND "room__code" IS NOT NULL AND "room__name" IS NOT NULL AND "room__capacity" IS NOT NULL AND "room__operating_status" IS NOT NULL AND "room__created_at" IS NOT NULL AND "room__floor_number" IS NOT NULL AND "room__description" IS NOT NULL AND "room__status_reason" IS NOT NULL AND "room__mr_code" IS NOT NULL)),
    CONSTRAINT "lab_excluded_room" CHECK ((kind = 'room') OR ("room__id" IS NULL AND "room__branch_id" IS NULL AND "room__room_type_id" IS NULL AND "room__code" IS NULL AND "room__name" IS NULL AND "room__capacity" IS NULL AND "room__operating_status" IS NULL AND "room__created_at" IS NULL AND "room__floor_number" IS NULL AND "room__description" IS NULL AND "room__status_reason" IS NULL AND "room__expected_ready_at" IS NULL AND "room__mr_code" IS NULL))
);
CREATE TABLE "gcmb_store"."price_offer" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_price_offer" CHECK (kind IN ('price_rule', 'combo')),
    "price_rule__id" uuid,
    "price_rule__room_type_id" uuid,
    "price_rule__branch_id" uuid,
    "price_rule__name" character varying(200),
    "price_rule__valid_from" date,
    "price_rule__valid_to" date,
    "price_rule__day_kind" character varying(20),
    "price_rule__specific_date" date,
    "price_rule__minute_from" integer,
    "price_rule__minute_to" integer,
    "price_rule__hourly_price" numeric(18,0),
    "price_rule__overtime_hourly_price" numeric(18,0),
    "price_rule__billing_step_minutes" integer,
    "price_rule__priority" integer,
    "price_rule__active" boolean,
    "price_rule__created_at" timestamp with time zone,
    "price_rule__code" character varying(60),
    "price_rule__version" integer,
    "price_rule__weekdays" smallint[],
    CONSTRAINT "lab_required_price_rule" CHECK (NOT (kind = 'price_rule') OR ("price_rule__id" IS NOT NULL AND "price_rule__room_type_id" IS NOT NULL AND "price_rule__name" IS NOT NULL AND "price_rule__valid_from" IS NOT NULL AND "price_rule__day_kind" IS NOT NULL AND "price_rule__minute_from" IS NOT NULL AND "price_rule__minute_to" IS NOT NULL AND "price_rule__hourly_price" IS NOT NULL AND "price_rule__overtime_hourly_price" IS NOT NULL AND "price_rule__billing_step_minutes" IS NOT NULL AND "price_rule__priority" IS NOT NULL AND "price_rule__active" IS NOT NULL AND "price_rule__created_at" IS NOT NULL AND "price_rule__code" IS NOT NULL AND "price_rule__version" IS NOT NULL AND "price_rule__weekdays" IS NOT NULL)),
    CONSTRAINT "lab_excluded_price_rule" CHECK ((kind = 'price_rule') OR ("price_rule__id" IS NULL AND "price_rule__room_type_id" IS NULL AND "price_rule__branch_id" IS NULL AND "price_rule__name" IS NULL AND "price_rule__valid_from" IS NULL AND "price_rule__valid_to" IS NULL AND "price_rule__day_kind" IS NULL AND "price_rule__specific_date" IS NULL AND "price_rule__minute_from" IS NULL AND "price_rule__minute_to" IS NULL AND "price_rule__hourly_price" IS NULL AND "price_rule__overtime_hourly_price" IS NULL AND "price_rule__billing_step_minutes" IS NULL AND "price_rule__priority" IS NULL AND "price_rule__active" IS NULL AND "price_rule__created_at" IS NULL AND "price_rule__code" IS NULL AND "price_rule__version" IS NULL AND "price_rule__weekdays" IS NULL)),
    "combo__id" uuid,
    "combo__code" character varying(60),
    "combo__version" integer,
    "combo__room_type_id" uuid,
    "combo__name" character varying(200),
    "combo__duration_minutes" integer,
    "combo__price" numeric(18,0),
    "combo__deposit_required" numeric(18,0),
    "combo__overtime_hourly_price" numeric(18,0),
    "combo__valid_from" timestamp with time zone,
    "combo__valid_to" timestamp with time zone,
    "combo__active" boolean,
    "combo__created_at" timestamp with time zone,
    "combo__mode" character varying(20),
    "combo__branch_id" uuid,
    "combo__day_group" character varying(20),
    "combo__minute_from" integer,
    "combo__minute_to" integer,
    "combo__min_guests" integer,
    "combo__max_guests" integer,
    "combo__included_description" text,
    "combo__priority" integer,
    "combo__included_fnb_quantity" integer,
    "combo__included_food_quantity" integer,
    CONSTRAINT "lab_required_combo" CHECK (NOT (kind = 'combo') OR ("combo__id" IS NOT NULL AND "combo__code" IS NOT NULL AND "combo__version" IS NOT NULL AND "combo__room_type_id" IS NOT NULL AND "combo__name" IS NOT NULL AND "combo__duration_minutes" IS NOT NULL AND "combo__price" IS NOT NULL AND "combo__deposit_required" IS NOT NULL AND "combo__overtime_hourly_price" IS NOT NULL AND "combo__valid_from" IS NOT NULL AND "combo__active" IS NOT NULL AND "combo__created_at" IS NOT NULL AND "combo__mode" IS NOT NULL AND "combo__day_group" IS NOT NULL AND "combo__minute_from" IS NOT NULL AND "combo__minute_to" IS NOT NULL AND "combo__min_guests" IS NOT NULL AND "combo__included_description" IS NOT NULL AND "combo__priority" IS NOT NULL AND "combo__included_fnb_quantity" IS NOT NULL AND "combo__included_food_quantity" IS NOT NULL)),
    CONSTRAINT "lab_excluded_combo" CHECK ((kind = 'combo') OR ("combo__id" IS NULL AND "combo__code" IS NULL AND "combo__version" IS NULL AND "combo__room_type_id" IS NULL AND "combo__name" IS NULL AND "combo__duration_minutes" IS NULL AND "combo__price" IS NULL AND "combo__deposit_required" IS NULL AND "combo__overtime_hourly_price" IS NULL AND "combo__valid_from" IS NULL AND "combo__valid_to" IS NULL AND "combo__active" IS NULL AND "combo__created_at" IS NULL AND "combo__mode" IS NULL AND "combo__branch_id" IS NULL AND "combo__day_group" IS NULL AND "combo__minute_from" IS NULL AND "combo__minute_to" IS NULL AND "combo__min_guests" IS NULL AND "combo__max_guests" IS NULL AND "combo__included_description" IS NULL AND "combo__priority" IS NULL AND "combo__included_fnb_quantity" IS NULL AND "combo__included_food_quantity" IS NULL))
);
CREATE TABLE "gcmb_store"."offer_item" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_offer_item" CHECK (kind IN ('combo_item', 'booking_combo_item')),
    "combo_item__id" uuid,
    "combo_item__combo_id" uuid,
    "combo_item__menu_item_id" uuid,
    "combo_item__quantity" numeric(18,3),
    "combo_item__created_at" timestamp with time zone,
    "combo_item__menu_item_code" character varying(60),
    "combo_item__menu_item_name" character varying(200),
    "combo_item__menu_item_category" character varying(200),
    CONSTRAINT "lab_required_combo_item" CHECK (NOT (kind = 'combo_item') OR ("combo_item__id" IS NOT NULL AND "combo_item__combo_id" IS NOT NULL AND "combo_item__menu_item_id" IS NOT NULL AND "combo_item__quantity" IS NOT NULL AND "combo_item__created_at" IS NOT NULL AND "combo_item__menu_item_code" IS NOT NULL AND "combo_item__menu_item_name" IS NOT NULL AND "combo_item__menu_item_category" IS NOT NULL)),
    CONSTRAINT "lab_excluded_combo_item" CHECK ((kind = 'combo_item') OR ("combo_item__id" IS NULL AND "combo_item__combo_id" IS NULL AND "combo_item__menu_item_id" IS NULL AND "combo_item__quantity" IS NULL AND "combo_item__created_at" IS NULL AND "combo_item__menu_item_code" IS NULL AND "combo_item__menu_item_name" IS NULL AND "combo_item__menu_item_category" IS NULL)),
    "booking_combo_item__id" uuid,
    "booking_combo_item__booking_id" uuid,
    "booking_combo_item__combo_item_id" uuid,
    "booking_combo_item__menu_item_id" uuid,
    "booking_combo_item__item_name_snapshot" character varying(200),
    "booking_combo_item__included_quantity" numeric(18,3),
    "booking_combo_item__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_booking_combo_item" CHECK (NOT (kind = 'booking_combo_item') OR ("booking_combo_item__id" IS NOT NULL AND "booking_combo_item__booking_id" IS NOT NULL AND "booking_combo_item__menu_item_id" IS NOT NULL AND "booking_combo_item__item_name_snapshot" IS NOT NULL AND "booking_combo_item__included_quantity" IS NOT NULL AND "booking_combo_item__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_booking_combo_item" CHECK ((kind = 'booking_combo_item') OR ("booking_combo_item__id" IS NULL AND "booking_combo_item__booking_id" IS NULL AND "booking_combo_item__combo_item_id" IS NULL AND "booking_combo_item__menu_item_id" IS NULL AND "booking_combo_item__item_name_snapshot" IS NULL AND "booking_combo_item__included_quantity" IS NULL AND "booking_combo_item__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."booking" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_booking" CHECK (kind IN ('booking', 'booking_hourly_meter', 'deposit', 'bill', 'tax_invoice_request')),
    "booking__id" uuid,
    "booking__branch_id" uuid,
    "booking__code" character varying(60),
    "booking__contact_name" character varying(200),
    "booking__contact_phone" character varying(30),
    "booking__channel" character varying(20),
    "booking__planned_start" timestamp with time zone,
    "booking__planned_end" timestamp with time zone,
    "booking__actual_checkin" timestamp with time zone,
    "booking__actual_checkout" timestamp with time zone,
    "booking__status" character varying(20),
    "booking__cancelled_at" timestamp with time zone,
    "booking__cancellation_reason" text,
    "booking__refund_cutoff_minutes" integer,
    "booking__created_by" uuid,
    "booking__note" text,
    "booking__created_at" timestamp with time zone,
    "booking__guest_count" integer,
    "booking__combo_included_drink_quantity" integer,
    "booking__combo_included_food_quantity" integer,
    "booking__room_type_id" uuid,
    CONSTRAINT "lab_required_booking" CHECK (NOT (kind = 'booking') OR ("booking__id" IS NOT NULL AND "booking__branch_id" IS NOT NULL AND "booking__code" IS NOT NULL AND "booking__contact_name" IS NOT NULL AND "booking__channel" IS NOT NULL AND "booking__planned_start" IS NOT NULL AND "booking__planned_end" IS NOT NULL AND "booking__status" IS NOT NULL AND "booking__refund_cutoff_minutes" IS NOT NULL AND "booking__created_by" IS NOT NULL AND "booking__created_at" IS NOT NULL AND "booking__guest_count" IS NOT NULL AND "booking__combo_included_drink_quantity" IS NOT NULL AND "booking__combo_included_food_quantity" IS NOT NULL)),
    CONSTRAINT "lab_excluded_booking" CHECK ((kind = 'booking') OR ("booking__id" IS NULL AND "booking__branch_id" IS NULL AND "booking__code" IS NULL AND "booking__contact_name" IS NULL AND "booking__contact_phone" IS NULL AND "booking__channel" IS NULL AND "booking__planned_start" IS NULL AND "booking__planned_end" IS NULL AND "booking__actual_checkin" IS NULL AND "booking__actual_checkout" IS NULL AND "booking__status" IS NULL AND "booking__cancelled_at" IS NULL AND "booking__cancellation_reason" IS NULL AND "booking__refund_cutoff_minutes" IS NULL AND "booking__created_by" IS NULL AND "booking__note" IS NULL AND "booking__created_at" IS NULL AND "booking__guest_count" IS NULL AND "booking__combo_included_drink_quantity" IS NULL AND "booking__combo_included_food_quantity" IS NULL AND "booking__room_type_id" IS NULL)),
    "booking_hourly_meter__id" uuid,
    "booking_hourly_meter__booking_id" uuid,
    "booking_hourly_meter__allocation_id" uuid,
    "booking_hourly_meter__price_rule_id" uuid,
    "booking_hourly_meter__started_at" timestamp with time zone,
    "booking_hourly_meter__billed_from" timestamp with time zone,
    "booking_hourly_meter__original_allocation_end" timestamp with time zone,
    "booking_hourly_meter__reserved_until" timestamp with time zone,
    "booking_hourly_meter__hourly_price" numeric(18,0),
    "booking_hourly_meter__status" character varying(20),
    "booking_hourly_meter__stopped_at" timestamp with time zone,
    "booking_hourly_meter__billed_minutes" integer,
    "booking_hourly_meter__amount" numeric(18,0),
    "booking_hourly_meter__started_by" uuid,
    "booking_hourly_meter__stopped_by" uuid,
    CONSTRAINT "lab_required_booking_hourly_meter" CHECK (NOT (kind = 'booking_hourly_meter') OR ("booking_hourly_meter__id" IS NOT NULL AND "booking_hourly_meter__booking_id" IS NOT NULL AND "booking_hourly_meter__allocation_id" IS NOT NULL AND "booking_hourly_meter__price_rule_id" IS NOT NULL AND "booking_hourly_meter__started_at" IS NOT NULL AND "booking_hourly_meter__billed_from" IS NOT NULL AND "booking_hourly_meter__original_allocation_end" IS NOT NULL AND "booking_hourly_meter__reserved_until" IS NOT NULL AND "booking_hourly_meter__hourly_price" IS NOT NULL AND "booking_hourly_meter__status" IS NOT NULL AND "booking_hourly_meter__started_by" IS NOT NULL)),
    CONSTRAINT "lab_excluded_booking_hourly_meter" CHECK ((kind = 'booking_hourly_meter') OR ("booking_hourly_meter__id" IS NULL AND "booking_hourly_meter__booking_id" IS NULL AND "booking_hourly_meter__allocation_id" IS NULL AND "booking_hourly_meter__price_rule_id" IS NULL AND "booking_hourly_meter__started_at" IS NULL AND "booking_hourly_meter__billed_from" IS NULL AND "booking_hourly_meter__original_allocation_end" IS NULL AND "booking_hourly_meter__reserved_until" IS NULL AND "booking_hourly_meter__hourly_price" IS NULL AND "booking_hourly_meter__status" IS NULL AND "booking_hourly_meter__stopped_at" IS NULL AND "booking_hourly_meter__billed_minutes" IS NULL AND "booking_hourly_meter__amount" IS NULL AND "booking_hourly_meter__started_by" IS NULL AND "booking_hourly_meter__stopped_by" IS NULL)),
    "deposit__id" uuid,
    "deposit__booking_id" uuid,
    "deposit__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_deposit" CHECK (NOT (kind = 'deposit') OR ("deposit__id" IS NOT NULL AND "deposit__booking_id" IS NOT NULL AND "deposit__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_deposit" CHECK ((kind = 'deposit') OR ("deposit__id" IS NULL AND "deposit__booking_id" IS NULL AND "deposit__created_at" IS NULL)),
    "bill__id" uuid,
    "bill__booking_id" uuid,
    "bill__branch_id" uuid,
    "bill__number" character varying(60),
    "bill__status" character varying(20),
    "bill__gross_amount" numeric(18,0),
    "bill__discount_amount" numeric(18,0),
    "bill__discount_reference" character varying(200),
    "bill__discount_reason" text,
    "bill__discount_by" uuid,
    "bill__net_amount" numeric(18,0),
    "bill__issued_at" timestamp with time zone,
    "bill__completed_at" timestamp with time zone,
    "bill__created_at" timestamp with time zone,
    "bill__checkout_at" timestamp with time zone,
    "bill__inspection_note" text,
    "bill__issued_by" uuid,
    "bill__planned_cash" numeric(18,0),
    "bill__planned_cash_tendered" numeric(18,0),
    "bill__checkout_rounding_adjustment" numeric(18,0),
    CONSTRAINT "lab_required_bill" CHECK (NOT (kind = 'bill') OR ("bill__id" IS NOT NULL AND "bill__booking_id" IS NOT NULL AND "bill__branch_id" IS NOT NULL AND "bill__number" IS NOT NULL AND "bill__status" IS NOT NULL AND "bill__gross_amount" IS NOT NULL AND "bill__discount_amount" IS NOT NULL AND "bill__net_amount" IS NOT NULL AND "bill__created_at" IS NOT NULL AND "bill__inspection_note" IS NOT NULL AND "bill__planned_cash" IS NOT NULL AND "bill__planned_cash_tendered" IS NOT NULL AND "bill__checkout_rounding_adjustment" IS NOT NULL)),
    CONSTRAINT "lab_excluded_bill" CHECK ((kind = 'bill') OR ("bill__id" IS NULL AND "bill__booking_id" IS NULL AND "bill__branch_id" IS NULL AND "bill__number" IS NULL AND "bill__status" IS NULL AND "bill__gross_amount" IS NULL AND "bill__discount_amount" IS NULL AND "bill__discount_reference" IS NULL AND "bill__discount_reason" IS NULL AND "bill__discount_by" IS NULL AND "bill__net_amount" IS NULL AND "bill__issued_at" IS NULL AND "bill__completed_at" IS NULL AND "bill__created_at" IS NULL AND "bill__checkout_at" IS NULL AND "bill__inspection_note" IS NULL AND "bill__issued_by" IS NULL AND "bill__planned_cash" IS NULL AND "bill__planned_cash_tendered" IS NULL AND "bill__checkout_rounding_adjustment" IS NULL)),
    "tax_invoice_request__booking_id" uuid,
    "tax_invoice_request__buyer_name" character varying(200),
    "tax_invoice_request__tax_code" character varying(30),
    "tax_invoice_request__buyer_address" character varying(2000),
    "tax_invoice_request__contact_email" character varying(254),
    "tax_invoice_request__status" character varying(30),
    "tax_invoice_request__note" character varying(2000),
    "tax_invoice_request__delivery_result" character varying(2000),
    "tax_invoice_request__version" bigint,
    "tax_invoice_request__created_by" uuid,
    "tax_invoice_request__updated_by" uuid,
    "tax_invoice_request__created_at" timestamp with time zone,
    "tax_invoice_request__updated_at" timestamp with time zone,
    CONSTRAINT "lab_required_tax_invoice_request" CHECK (NOT (kind = 'tax_invoice_request') OR ("tax_invoice_request__booking_id" IS NOT NULL AND "tax_invoice_request__buyer_name" IS NOT NULL AND "tax_invoice_request__status" IS NOT NULL AND "tax_invoice_request__note" IS NOT NULL AND "tax_invoice_request__delivery_result" IS NOT NULL AND "tax_invoice_request__version" IS NOT NULL AND "tax_invoice_request__created_by" IS NOT NULL AND "tax_invoice_request__updated_by" IS NOT NULL AND "tax_invoice_request__created_at" IS NOT NULL AND "tax_invoice_request__updated_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_tax_invoice_request" CHECK ((kind = 'tax_invoice_request') OR ("tax_invoice_request__booking_id" IS NULL AND "tax_invoice_request__buyer_name" IS NULL AND "tax_invoice_request__tax_code" IS NULL AND "tax_invoice_request__buyer_address" IS NULL AND "tax_invoice_request__contact_email" IS NULL AND "tax_invoice_request__status" IS NULL AND "tax_invoice_request__note" IS NULL AND "tax_invoice_request__delivery_result" IS NULL AND "tax_invoice_request__version" IS NULL AND "tax_invoice_request__created_by" IS NULL AND "tax_invoice_request__updated_by" IS NULL AND "tax_invoice_request__created_at" IS NULL AND "tax_invoice_request__updated_at" IS NULL))
);
CREATE TABLE "gcmb_store"."room_allocation" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_room_allocation" CHECK (kind IN ('room_allocation')),
    "room_allocation__id" uuid,
    "room_allocation__branch_id" uuid,
    "room_allocation__booking_id" uuid,
    "room_allocation__room_id" uuid,
    "room_allocation__starts_at" timestamp with time zone,
    "room_allocation__ends_at" timestamp with time zone,
    "room_allocation__actual_start" timestamp with time zone,
    "room_allocation__actual_end" timestamp with time zone,
    "room_allocation__state" character varying(20),
    "room_allocation__change_reason" text,
    "room_allocation__change_cause" character varying(20),
    "room_allocation__created_by" uuid,
    "room_allocation__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_room_allocation" CHECK (NOT (kind = 'room_allocation') OR ("room_allocation__id" IS NOT NULL AND "room_allocation__branch_id" IS NOT NULL AND "room_allocation__booking_id" IS NOT NULL AND "room_allocation__room_id" IS NOT NULL AND "room_allocation__starts_at" IS NOT NULL AND "room_allocation__ends_at" IS NOT NULL AND "room_allocation__state" IS NOT NULL AND "room_allocation__created_by" IS NOT NULL AND "room_allocation__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_room_allocation" CHECK ((kind = 'room_allocation') OR ("room_allocation__id" IS NULL AND "room_allocation__branch_id" IS NULL AND "room_allocation__booking_id" IS NULL AND "room_allocation__room_id" IS NULL AND "room_allocation__starts_at" IS NULL AND "room_allocation__ends_at" IS NULL AND "room_allocation__actual_start" IS NULL AND "room_allocation__actual_end" IS NULL AND "room_allocation__state" IS NULL AND "room_allocation__change_reason" IS NULL AND "room_allocation__change_cause" IS NULL AND "room_allocation__created_by" IS NULL AND "room_allocation__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."sale_line" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_sale_line" CHECK (kind IN ('booking_charge', 'order_line', 'bill_line')),
    "booking_charge__id" uuid,
    "booking_charge__booking_id" uuid,
    "booking_charge__allocation_id" uuid,
    "booking_charge__price_rule_id" uuid,
    "booking_charge__combo_id" uuid,
    "booking_charge__kind" character varying(20),
    "booking_charge__description" character varying(200),
    "booking_charge__quantity" numeric(18,3),
    "booking_charge__unit_price" numeric(18,0),
    "booking_charge__amount" numeric(18,0),
    "booking_charge__pricing_snapshot" jsonb,
    "booking_charge__status" character varying(20),
    "booking_charge__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_booking_charge" CHECK (NOT (kind = 'booking_charge') OR ("booking_charge__id" IS NOT NULL AND "booking_charge__booking_id" IS NOT NULL AND "booking_charge__kind" IS NOT NULL AND "booking_charge__description" IS NOT NULL AND "booking_charge__quantity" IS NOT NULL AND "booking_charge__unit_price" IS NOT NULL AND "booking_charge__amount" IS NOT NULL AND "booking_charge__pricing_snapshot" IS NOT NULL AND "booking_charge__status" IS NOT NULL AND "booking_charge__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_booking_charge" CHECK ((kind = 'booking_charge') OR ("booking_charge__id" IS NULL AND "booking_charge__booking_id" IS NULL AND "booking_charge__allocation_id" IS NULL AND "booking_charge__price_rule_id" IS NULL AND "booking_charge__combo_id" IS NULL AND "booking_charge__kind" IS NULL AND "booking_charge__description" IS NULL AND "booking_charge__quantity" IS NULL AND "booking_charge__unit_price" IS NULL AND "booking_charge__amount" IS NULL AND "booking_charge__pricing_snapshot" IS NULL AND "booking_charge__status" IS NULL AND "booking_charge__created_at" IS NULL)),
    "order_line__id" uuid,
    "order_line__order_id" uuid,
    "order_line__branch_id" uuid,
    "order_line__booking_id" uuid,
    "order_line__menu_item_id" uuid,
    "order_line__booking_combo_item_id" uuid,
    "order_line__name_snapshot" character varying(200),
    "order_line__quantity" numeric(18,3),
    "order_line__unit_price" numeric(18,0),
    "order_line__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_order_line" CHECK (NOT (kind = 'order_line') OR ("order_line__id" IS NOT NULL AND "order_line__order_id" IS NOT NULL AND "order_line__branch_id" IS NOT NULL AND "order_line__booking_id" IS NOT NULL AND "order_line__menu_item_id" IS NOT NULL AND "order_line__name_snapshot" IS NOT NULL AND "order_line__quantity" IS NOT NULL AND "order_line__unit_price" IS NOT NULL AND "order_line__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_order_line" CHECK ((kind = 'order_line') OR ("order_line__id" IS NULL AND "order_line__order_id" IS NULL AND "order_line__branch_id" IS NULL AND "order_line__booking_id" IS NULL AND "order_line__menu_item_id" IS NULL AND "order_line__booking_combo_item_id" IS NULL AND "order_line__name_snapshot" IS NULL AND "order_line__quantity" IS NULL AND "order_line__unit_price" IS NULL AND "order_line__created_at" IS NULL)),
    "bill_line__id" uuid,
    "bill_line__bill_id" uuid,
    "bill_line__booking_charge_id" uuid,
    "bill_line__order_line_id" uuid,
    "bill_line__description" character varying(200),
    "bill_line__quantity" numeric(18,3),
    "bill_line__unit_price" numeric(18,0),
    "bill_line__amount" numeric(18,0),
    "bill_line__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_bill_line" CHECK (NOT (kind = 'bill_line') OR ("bill_line__id" IS NOT NULL AND "bill_line__bill_id" IS NOT NULL AND "bill_line__description" IS NOT NULL AND "bill_line__quantity" IS NOT NULL AND "bill_line__unit_price" IS NOT NULL AND "bill_line__amount" IS NOT NULL AND "bill_line__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_bill_line" CHECK ((kind = 'bill_line') OR ("bill_line__id" IS NULL AND "bill_line__bill_id" IS NULL AND "bill_line__booking_charge_id" IS NULL AND "bill_line__order_line_id" IS NULL AND "bill_line__description" IS NULL AND "bill_line__quantity" IS NULL AND "bill_line__unit_price" IS NULL AND "bill_line__amount" IS NULL AND "bill_line__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."customer_money_record" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_customer_money_record" CHECK (kind IN ('payment_request', 'payment', 'checkout_cash_reclassification', 'deposit_entry', 'refund_request')),
    "payment_request__id" uuid,
    "payment_request__branch_id" uuid,
    "payment_request__booking_id" uuid,
    "payment_request__bill_id" uuid,
    "payment_request__account_id" uuid,
    "payment_request__purpose" character varying(20),
    "payment_request__reference_code" character varying(80),
    "payment_request__expected_amount" numeric(18,0),
    "payment_request__expires_at" timestamp with time zone,
    "payment_request__status" character varying(20),
    "payment_request__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_payment_request" CHECK (NOT (kind = 'payment_request') OR ("payment_request__id" IS NOT NULL AND "payment_request__branch_id" IS NOT NULL AND "payment_request__booking_id" IS NOT NULL AND "payment_request__account_id" IS NOT NULL AND "payment_request__purpose" IS NOT NULL AND "payment_request__reference_code" IS NOT NULL AND "payment_request__expected_amount" IS NOT NULL AND "payment_request__expires_at" IS NOT NULL AND "payment_request__status" IS NOT NULL AND "payment_request__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payment_request" CHECK ((kind = 'payment_request') OR ("payment_request__id" IS NULL AND "payment_request__branch_id" IS NULL AND "payment_request__booking_id" IS NULL AND "payment_request__bill_id" IS NULL AND "payment_request__account_id" IS NULL AND "payment_request__purpose" IS NULL AND "payment_request__reference_code" IS NULL AND "payment_request__expected_amount" IS NULL AND "payment_request__expires_at" IS NULL AND "payment_request__status" IS NULL AND "payment_request__created_at" IS NULL)),
    "payment__id" uuid,
    "payment__branch_id" uuid,
    "payment__booking_id" uuid,
    "payment__bill_id" uuid,
    "payment__purpose" character varying(20),
    "payment__method" character varying(20),
    "payment__amount" numeric(18,0),
    "payment__cash_tendered" numeric(18,0),
    "payment__cash_change" numeric(18,0),
    "payment__request_id" uuid,
    "payment__bank_transaction_id" uuid,
    "payment__received_at" timestamp with time zone,
    "payment__received_by" uuid,
    "payment__idempotency_key" character varying(100),
    "payment__created_at" timestamp with time zone,
    "payment__receipt_reference" character varying(120),
    CONSTRAINT "lab_required_payment" CHECK (NOT (kind = 'payment') OR ("payment__id" IS NOT NULL AND "payment__branch_id" IS NOT NULL AND "payment__booking_id" IS NOT NULL AND "payment__purpose" IS NOT NULL AND "payment__method" IS NOT NULL AND "payment__amount" IS NOT NULL AND "payment__received_at" IS NOT NULL AND "payment__idempotency_key" IS NOT NULL AND "payment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payment" CHECK ((kind = 'payment') OR ("payment__id" IS NULL AND "payment__branch_id" IS NULL AND "payment__booking_id" IS NULL AND "payment__bill_id" IS NULL AND "payment__purpose" IS NULL AND "payment__method" IS NULL AND "payment__amount" IS NULL AND "payment__cash_tendered" IS NULL AND "payment__cash_change" IS NULL AND "payment__request_id" IS NULL AND "payment__bank_transaction_id" IS NULL AND "payment__received_at" IS NULL AND "payment__received_by" IS NULL AND "payment__idempotency_key" IS NULL AND "payment__created_at" IS NULL AND "payment__receipt_reference" IS NULL)),
    "checkout_cash_reclassification__payment_id" uuid,
    "checkout_cash_reclassification__reason" text,
    "checkout_cash_reclassification__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_checkout_cash_reclassification" CHECK (NOT (kind = 'checkout_cash_reclassification') OR ("checkout_cash_reclassification__payment_id" IS NOT NULL AND "checkout_cash_reclassification__reason" IS NOT NULL AND "checkout_cash_reclassification__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_checkout_cash_reclassification" CHECK ((kind = 'checkout_cash_reclassification') OR ("checkout_cash_reclassification__payment_id" IS NULL AND "checkout_cash_reclassification__reason" IS NULL AND "checkout_cash_reclassification__created_at" IS NULL)),
    "deposit_entry__id" uuid,
    "deposit_entry__deposit_id" uuid,
    "deposit_entry__kind" character varying(20),
    "deposit_entry__amount" numeric(18,0),
    "deposit_entry__payment_id" uuid,
    "deposit_entry__bill_id" uuid,
    "deposit_entry__refund_id" uuid,
    "deposit_entry__actor_id" uuid,
    "deposit_entry__reason" text,
    "deposit_entry__idempotency_key" character varying(100),
    "deposit_entry__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_deposit_entry" CHECK (NOT (kind = 'deposit_entry') OR ("deposit_entry__id" IS NOT NULL AND "deposit_entry__deposit_id" IS NOT NULL AND "deposit_entry__kind" IS NOT NULL AND "deposit_entry__amount" IS NOT NULL AND "deposit_entry__reason" IS NOT NULL AND "deposit_entry__idempotency_key" IS NOT NULL AND "deposit_entry__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_deposit_entry" CHECK ((kind = 'deposit_entry') OR ("deposit_entry__id" IS NULL AND "deposit_entry__deposit_id" IS NULL AND "deposit_entry__kind" IS NULL AND "deposit_entry__amount" IS NULL AND "deposit_entry__payment_id" IS NULL AND "deposit_entry__bill_id" IS NULL AND "deposit_entry__refund_id" IS NULL AND "deposit_entry__actor_id" IS NULL AND "deposit_entry__reason" IS NULL AND "deposit_entry__idempotency_key" IS NULL AND "deposit_entry__created_at" IS NULL)),
    "refund_request__id" uuid,
    "refund_request__branch_id" uuid,
    "refund_request__booking_id" uuid,
    "refund_request__deposit_id" uuid,
    "refund_request__overpayment_transaction_id" uuid,
    "refund_request__kind" character varying(20),
    "refund_request__amount" numeric(18,0),
    "refund_request__reason" text,
    "refund_request__beneficiary_name" character varying(200),
    "refund_request__bank_name" character varying(200),
    "refund_request__bank_account" character varying(60),
    "refund_request__requested_by" uuid,
    "refund_request__status" character varying(20),
    "refund_request__processed_by" uuid,
    "refund_request__paid_at" timestamp with time zone,
    "refund_request__external_reference" character varying(200),
    "refund_request__evidence_id" uuid,
    "refund_request__created_at" timestamp with time zone,
    "refund_request__checkout_bill_id" uuid,
    CONSTRAINT "lab_required_refund_request" CHECK (NOT (kind = 'refund_request') OR ("refund_request__id" IS NOT NULL AND "refund_request__branch_id" IS NOT NULL AND "refund_request__booking_id" IS NOT NULL AND "refund_request__kind" IS NOT NULL AND "refund_request__amount" IS NOT NULL AND "refund_request__reason" IS NOT NULL AND "refund_request__beneficiary_name" IS NOT NULL AND "refund_request__bank_name" IS NOT NULL AND "refund_request__bank_account" IS NOT NULL AND "refund_request__requested_by" IS NOT NULL AND "refund_request__status" IS NOT NULL AND "refund_request__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_refund_request" CHECK ((kind = 'refund_request') OR ("refund_request__id" IS NULL AND "refund_request__branch_id" IS NULL AND "refund_request__booking_id" IS NULL AND "refund_request__deposit_id" IS NULL AND "refund_request__overpayment_transaction_id" IS NULL AND "refund_request__kind" IS NULL AND "refund_request__amount" IS NULL AND "refund_request__reason" IS NULL AND "refund_request__beneficiary_name" IS NULL AND "refund_request__bank_name" IS NULL AND "refund_request__bank_account" IS NULL AND "refund_request__requested_by" IS NULL AND "refund_request__status" IS NULL AND "refund_request__processed_by" IS NULL AND "refund_request__paid_at" IS NULL AND "refund_request__external_reference" IS NULL AND "refund_request__evidence_id" IS NULL AND "refund_request__created_at" IS NULL AND "refund_request__checkout_bill_id" IS NULL))
);
CREATE TABLE "gcmb_store"."recipient_event" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_recipient_event" CHECK (kind IN ('tax_invoice_read', 'finance_recurring_expense_notice', 'cash_closing_notification')),
    "tax_invoice_read__booking_id" uuid,
    "tax_invoice_read__user_id" uuid,
    "tax_invoice_read__read_at" timestamp with time zone,
    CONSTRAINT "lab_required_tax_invoice_read" CHECK (NOT (kind = 'tax_invoice_read') OR ("tax_invoice_read__booking_id" IS NOT NULL AND "tax_invoice_read__user_id" IS NOT NULL AND "tax_invoice_read__read_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_tax_invoice_read" CHECK ((kind = 'tax_invoice_read') OR ("tax_invoice_read__booking_id" IS NULL AND "tax_invoice_read__user_id" IS NULL AND "tax_invoice_read__read_at" IS NULL)),
    "finance_recurring_expense_notice__id" uuid,
    "finance_recurring_expense_notice__period_id" uuid,
    "finance_recurring_expense_notice__recipient_id" uuid,
    "finance_recurring_expense_notice__reminder_type" character varying(16),
    "finance_recurring_expense_notice__reminder_date" date,
    "finance_recurring_expense_notice__message" character varying(500),
    "finance_recurring_expense_notice__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_finance_recurring_expense_notice" CHECK (NOT (kind = 'finance_recurring_expense_notice') OR ("finance_recurring_expense_notice__id" IS NOT NULL AND "finance_recurring_expense_notice__period_id" IS NOT NULL AND "finance_recurring_expense_notice__recipient_id" IS NOT NULL AND "finance_recurring_expense_notice__reminder_type" IS NOT NULL AND "finance_recurring_expense_notice__reminder_date" IS NOT NULL AND "finance_recurring_expense_notice__message" IS NOT NULL AND "finance_recurring_expense_notice__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_recurring_expense_notice" CHECK ((kind = 'finance_recurring_expense_notice') OR ("finance_recurring_expense_notice__id" IS NULL AND "finance_recurring_expense_notice__period_id" IS NULL AND "finance_recurring_expense_notice__recipient_id" IS NULL AND "finance_recurring_expense_notice__reminder_type" IS NULL AND "finance_recurring_expense_notice__reminder_date" IS NULL AND "finance_recurring_expense_notice__message" IS NULL AND "finance_recurring_expense_notice__created_at" IS NULL)),
    "cash_closing_notification__id" uuid,
    "cash_closing_notification__closing_id" uuid,
    "cash_closing_notification__report_version" integer,
    "cash_closing_notification__recipient_id" uuid,
    "cash_closing_notification__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_cash_closing_notification" CHECK (NOT (kind = 'cash_closing_notification') OR ("cash_closing_notification__id" IS NOT NULL AND "cash_closing_notification__closing_id" IS NOT NULL AND "cash_closing_notification__report_version" IS NOT NULL AND "cash_closing_notification__recipient_id" IS NOT NULL AND "cash_closing_notification__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_closing_notification" CHECK ((kind = 'cash_closing_notification') OR ("cash_closing_notification__id" IS NULL AND "cash_closing_notification__closing_id" IS NULL AND "cash_closing_notification__report_version" IS NULL AND "cash_closing_notification__recipient_id" IS NULL AND "cash_closing_notification__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."product" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_product" CHECK (kind IN ('inventory_item', 'stock_balance', 'menu_item')),
    "inventory_item__id" uuid,
    "inventory_item__branch_id" uuid,
    "inventory_item__sku" character varying(60),
    "inventory_item__name" character varying(200),
    "inventory_item__unit_id" uuid,
    "inventory_item__tracking_mode" character varying(20),
    "inventory_item__active" boolean,
    "inventory_item__created_at" timestamp with time zone,
    "inventory_item__category" character varying(100),
    CONSTRAINT "lab_required_inventory_item" CHECK (NOT (kind = 'inventory_item') OR ("inventory_item__id" IS NOT NULL AND "inventory_item__branch_id" IS NOT NULL AND "inventory_item__sku" IS NOT NULL AND "inventory_item__name" IS NOT NULL AND "inventory_item__unit_id" IS NOT NULL AND "inventory_item__tracking_mode" IS NOT NULL AND "inventory_item__active" IS NOT NULL AND "inventory_item__created_at" IS NOT NULL AND "inventory_item__category" IS NOT NULL)),
    CONSTRAINT "lab_excluded_inventory_item" CHECK ((kind = 'inventory_item') OR ("inventory_item__id" IS NULL AND "inventory_item__branch_id" IS NULL AND "inventory_item__sku" IS NULL AND "inventory_item__name" IS NULL AND "inventory_item__unit_id" IS NULL AND "inventory_item__tracking_mode" IS NULL AND "inventory_item__active" IS NULL AND "inventory_item__created_at" IS NULL AND "inventory_item__category" IS NULL)),
    "stock_balance__id" uuid,
    "stock_balance__inventory_item_id" uuid,
    "stock_balance__quantity" numeric(18,3),
    "stock_balance__minimum_quantity" numeric(18,3),
    "stock_balance__version" bigint,
    "stock_balance__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_stock_balance" CHECK (NOT (kind = 'stock_balance') OR ("stock_balance__id" IS NOT NULL AND "stock_balance__inventory_item_id" IS NOT NULL AND "stock_balance__quantity" IS NOT NULL AND "stock_balance__minimum_quantity" IS NOT NULL AND "stock_balance__version" IS NOT NULL AND "stock_balance__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_stock_balance" CHECK ((kind = 'stock_balance') OR ("stock_balance__id" IS NULL AND "stock_balance__inventory_item_id" IS NULL AND "stock_balance__quantity" IS NULL AND "stock_balance__minimum_quantity" IS NULL AND "stock_balance__version" IS NULL AND "stock_balance__created_at" IS NULL)),
    "menu_item__id" uuid,
    "menu_item__branch_id" uuid,
    "menu_item__code" character varying(60),
    "menu_item__name" character varying(200),
    "menu_item__category" character varying(200),
    "menu_item__kind" character varying(20),
    "menu_item__inventory_item_id" uuid,
    "menu_item__sale_price" numeric(18,0),
    "menu_item__active" boolean,
    "menu_item__created_at" timestamp with time zone,
    "menu_item__deleted_at" timestamp with time zone,
    "menu_item__deleted_by" uuid,
    "menu_item__description" character varying(1000),
    "menu_item__image_object_key" character varying(100),
    "menu_item__image_original_name" character varying(200),
    "menu_item__image_mime_type" character varying(120),
    CONSTRAINT "lab_required_menu_item" CHECK (NOT (kind = 'menu_item') OR ("menu_item__id" IS NOT NULL AND "menu_item__branch_id" IS NOT NULL AND "menu_item__code" IS NOT NULL AND "menu_item__name" IS NOT NULL AND "menu_item__category" IS NOT NULL AND "menu_item__kind" IS NOT NULL AND "menu_item__sale_price" IS NOT NULL AND "menu_item__active" IS NOT NULL AND "menu_item__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_menu_item" CHECK ((kind = 'menu_item') OR ("menu_item__id" IS NULL AND "menu_item__branch_id" IS NULL AND "menu_item__code" IS NULL AND "menu_item__name" IS NULL AND "menu_item__category" IS NULL AND "menu_item__kind" IS NULL AND "menu_item__inventory_item_id" IS NULL AND "menu_item__sale_price" IS NULL AND "menu_item__active" IS NULL AND "menu_item__created_at" IS NULL AND "menu_item__deleted_at" IS NULL AND "menu_item__deleted_by" IS NULL AND "menu_item__description" IS NULL AND "menu_item__image_object_key" IS NULL AND "menu_item__image_original_name" IS NULL AND "menu_item__image_mime_type" IS NULL))
);
CREATE TABLE "gcmb_store"."fb_order" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_fb_order" CHECK (kind IN ('fb_order')),
    "fb_order__id" uuid,
    "fb_order__branch_id" uuid,
    "fb_order__booking_id" uuid,
    "fb_order__allocation_id" uuid,
    "fb_order__channel" character varying(20),
    "fb_order__created_by" uuid,
    "fb_order__qr_session_id" uuid,
    "fb_order__status" character varying(20),
    "fb_order__accepted_by" uuid,
    "fb_order__accepted_at" timestamp with time zone,
    "fb_order__served_at" timestamp with time zone,
    "fb_order__idempotency_key" character varying(100),
    "fb_order__created_at" timestamp with time zone,
    "fb_order__assigned_employee_id" uuid,
    CONSTRAINT "lab_required_fb_order" CHECK (NOT (kind = 'fb_order') OR ("fb_order__id" IS NOT NULL AND "fb_order__branch_id" IS NOT NULL AND "fb_order__booking_id" IS NOT NULL AND "fb_order__allocation_id" IS NOT NULL AND "fb_order__channel" IS NOT NULL AND "fb_order__status" IS NOT NULL AND "fb_order__idempotency_key" IS NOT NULL AND "fb_order__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_fb_order" CHECK ((kind = 'fb_order') OR ("fb_order__id" IS NULL AND "fb_order__branch_id" IS NULL AND "fb_order__booking_id" IS NULL AND "fb_order__allocation_id" IS NULL AND "fb_order__channel" IS NULL AND "fb_order__created_by" IS NULL AND "fb_order__qr_session_id" IS NULL AND "fb_order__status" IS NULL AND "fb_order__accepted_by" IS NULL AND "fb_order__accepted_at" IS NULL AND "fb_order__served_at" IS NULL AND "fb_order__idempotency_key" IS NULL AND "fb_order__created_at" IS NULL AND "fb_order__assigned_employee_id" IS NULL))
);
CREATE TABLE "gcmb_store"."stock_document" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_stock_document" CHECK (kind IN ('stock_receipt', 'stock_receipt_line')),
    "stock_receipt__id" uuid,
    "stock_receipt__branch_id" uuid,
    "stock_receipt__code" character varying(60),
    "stock_receipt__supplier_name" character varying(200),
    "stock_receipt__supplier_invoice" character varying(200),
    "stock_receipt__expense_id" uuid,
    "stock_receipt__received_at" timestamp with time zone,
    "stock_receipt__status" character varying(20),
    "stock_receipt__posted_by" uuid,
    "stock_receipt__posted_at" timestamp with time zone,
    "stock_receipt__created_at" timestamp with time zone,
    "stock_receipt__evidence_object_key" character varying(255),
    "stock_receipt__evidence_original_name" character varying(200),
    "stock_receipt__evidence_mime_type" character varying(100),
    "stock_receipt__receipt_name" character varying(200),
    CONSTRAINT "lab_required_stock_receipt" CHECK (NOT (kind = 'stock_receipt') OR ("stock_receipt__id" IS NOT NULL AND "stock_receipt__branch_id" IS NOT NULL AND "stock_receipt__code" IS NOT NULL AND "stock_receipt__supplier_name" IS NOT NULL AND "stock_receipt__received_at" IS NOT NULL AND "stock_receipt__status" IS NOT NULL AND "stock_receipt__created_at" IS NOT NULL AND "stock_receipt__receipt_name" IS NOT NULL)),
    CONSTRAINT "lab_excluded_stock_receipt" CHECK ((kind = 'stock_receipt') OR ("stock_receipt__id" IS NULL AND "stock_receipt__branch_id" IS NULL AND "stock_receipt__code" IS NULL AND "stock_receipt__supplier_name" IS NULL AND "stock_receipt__supplier_invoice" IS NULL AND "stock_receipt__expense_id" IS NULL AND "stock_receipt__received_at" IS NULL AND "stock_receipt__status" IS NULL AND "stock_receipt__posted_by" IS NULL AND "stock_receipt__posted_at" IS NULL AND "stock_receipt__created_at" IS NULL AND "stock_receipt__evidence_object_key" IS NULL AND "stock_receipt__evidence_original_name" IS NULL AND "stock_receipt__evidence_mime_type" IS NULL AND "stock_receipt__receipt_name" IS NULL)),
    "stock_receipt_line__id" uuid,
    "stock_receipt_line__receipt_id" uuid,
    "stock_receipt_line__branch_id" uuid,
    "stock_receipt_line__inventory_item_id" uuid,
    "stock_receipt_line__quantity" numeric(18,3),
    "stock_receipt_line__unit_cost" numeric(18,0),
    "stock_receipt_line__created_at" timestamp with time zone,
    "stock_receipt_line__expiry_date" date,
    CONSTRAINT "lab_required_stock_receipt_line" CHECK (NOT (kind = 'stock_receipt_line') OR ("stock_receipt_line__id" IS NOT NULL AND "stock_receipt_line__receipt_id" IS NOT NULL AND "stock_receipt_line__branch_id" IS NOT NULL AND "stock_receipt_line__inventory_item_id" IS NOT NULL AND "stock_receipt_line__quantity" IS NOT NULL AND "stock_receipt_line__unit_cost" IS NOT NULL AND "stock_receipt_line__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_stock_receipt_line" CHECK ((kind = 'stock_receipt_line') OR ("stock_receipt_line__id" IS NULL AND "stock_receipt_line__receipt_id" IS NULL AND "stock_receipt_line__branch_id" IS NULL AND "stock_receipt_line__inventory_item_id" IS NULL AND "stock_receipt_line__quantity" IS NULL AND "stock_receipt_line__unit_cost" IS NULL AND "stock_receipt_line__created_at" IS NULL AND "stock_receipt_line__expiry_date" IS NULL))
);
CREATE TABLE "gcmb_store"."stock_movement" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_stock_movement" CHECK (kind IN ('stock_movement')),
    "stock_movement__id" uuid,
    "stock_movement__inventory_item_id" uuid,
    "stock_movement__kind" character varying(20),
    "stock_movement__quantity_delta" numeric(18,3),
    "stock_movement__quantity_before" numeric(18,3),
    "stock_movement__quantity_after" numeric(18,3),
    "stock_movement__unit_cost" numeric(18,0),
    "stock_movement__receipt_line_id" uuid,
    "stock_movement__order_line_id" uuid,
    "stock_movement__reverses_id" uuid,
    "stock_movement__reason" text,
    "stock_movement__actor_id" uuid,
    "stock_movement__idempotency_key" character varying(100),
    "stock_movement__created_at" timestamp with time zone,
    "stock_movement__evidence_object_key" character varying(255),
    "stock_movement__evidence_original_name" character varying(200),
    "stock_movement__evidence_mime_type" character varying(100),
    "stock_movement__occurred_at" timestamp with time zone,
    CONSTRAINT "lab_required_stock_movement" CHECK (NOT (kind = 'stock_movement') OR ("stock_movement__id" IS NOT NULL AND "stock_movement__inventory_item_id" IS NOT NULL AND "stock_movement__kind" IS NOT NULL AND "stock_movement__quantity_delta" IS NOT NULL AND "stock_movement__quantity_before" IS NOT NULL AND "stock_movement__quantity_after" IS NOT NULL AND "stock_movement__reason" IS NOT NULL AND "stock_movement__actor_id" IS NOT NULL AND "stock_movement__idempotency_key" IS NOT NULL AND "stock_movement__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_stock_movement" CHECK ((kind = 'stock_movement') OR ("stock_movement__id" IS NULL AND "stock_movement__inventory_item_id" IS NULL AND "stock_movement__kind" IS NULL AND "stock_movement__quantity_delta" IS NULL AND "stock_movement__quantity_before" IS NULL AND "stock_movement__quantity_after" IS NULL AND "stock_movement__unit_cost" IS NULL AND "stock_movement__receipt_line_id" IS NULL AND "stock_movement__order_line_id" IS NULL AND "stock_movement__reverses_id" IS NULL AND "stock_movement__reason" IS NULL AND "stock_movement__actor_id" IS NULL AND "stock_movement__idempotency_key" IS NULL AND "stock_movement__created_at" IS NULL AND "stock_movement__evidence_object_key" IS NULL AND "stock_movement__evidence_original_name" IS NULL AND "stock_movement__evidence_mime_type" IS NULL AND "stock_movement__occurred_at" IS NULL))
);
CREATE TABLE "gcmb_store"."asset" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_asset" CHECK (kind IN ('asset')),
    "asset__id" uuid,
    "asset__code" character varying(120),
    "asset__category_id" uuid,
    "asset__branch_id" uuid,
    "asset__room_id" uuid,
    "asset__location_note" character varying(200),
    "asset__name" character varying(200),
    "asset__serial_number" character varying(200),
    "asset__purchase_date" date,
    "asset__purchase_value" numeric(18,0),
    "asset__expense_id" uuid,
    "asset__status" character varying(20),
    "asset__created_at" timestamp with time zone,
    "asset__active" boolean,
    "asset__warranty_expiry" date,
    "asset__image_attachment_id" uuid,
    CONSTRAINT "lab_required_asset" CHECK (NOT (kind = 'asset') OR ("asset__id" IS NOT NULL AND "asset__code" IS NOT NULL AND "asset__category_id" IS NOT NULL AND "asset__branch_id" IS NOT NULL AND "asset__name" IS NOT NULL AND "asset__status" IS NOT NULL AND "asset__created_at" IS NOT NULL AND "asset__active" IS NOT NULL)),
    CONSTRAINT "lab_excluded_asset" CHECK ((kind = 'asset') OR ("asset__id" IS NULL AND "asset__code" IS NULL AND "asset__category_id" IS NULL AND "asset__branch_id" IS NULL AND "asset__room_id" IS NULL AND "asset__location_note" IS NULL AND "asset__name" IS NULL AND "asset__serial_number" IS NULL AND "asset__purchase_date" IS NULL AND "asset__purchase_value" IS NULL AND "asset__expense_id" IS NULL AND "asset__status" IS NULL AND "asset__created_at" IS NULL AND "asset__active" IS NULL AND "asset__warranty_expiry" IS NULL AND "asset__image_attachment_id" IS NULL))
);
CREATE TABLE "gcmb_store"."asset_case" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_asset_case" CHECK (kind IN ('asset_incident', 'asset_repair', 'asset_transfer')),
    "asset_incident__id" uuid,
    "asset_incident__asset_id" uuid,
    "asset_incident__branch_id" uuid,
    "asset_incident__reported_by" uuid,
    "asset_incident__description" text,
    "asset_incident__evidence_id" uuid,
    "asset_incident__room_unusable" boolean,
    "asset_incident__handling_plan" character varying(20),
    "asset_incident__assessed_by" uuid,
    "asset_incident__assessed_at" timestamp with time zone,
    "asset_incident__assessment_note" text,
    "asset_incident__replacement_asset_id" uuid,
    "asset_incident__status" character varying(20),
    "asset_incident__created_at" timestamp with time zone,
    "asset_incident__severity" character varying(16),
    "asset_incident__priority" character varying(16),
    "asset_incident__expected_completion_on" date,
    "asset_incident__proposed_solution" text,
    "asset_incident__closed_by" uuid,
    "asset_incident__closed_at" timestamp with time zone,
    "asset_incident__service_provider" character varying(200),
    "asset_incident__replacement_details" text,
    "asset_incident__estimated_cost" numeric(18,0),
    "asset_incident__affected_room_id" uuid,
    CONSTRAINT "lab_required_asset_incident" CHECK (NOT (kind = 'asset_incident') OR ("asset_incident__id" IS NOT NULL AND "asset_incident__asset_id" IS NOT NULL AND "asset_incident__branch_id" IS NOT NULL AND "asset_incident__reported_by" IS NOT NULL AND "asset_incident__description" IS NOT NULL AND "asset_incident__room_unusable" IS NOT NULL AND "asset_incident__status" IS NOT NULL AND "asset_incident__created_at" IS NOT NULL AND "asset_incident__severity" IS NOT NULL AND "asset_incident__priority" IS NOT NULL)),
    CONSTRAINT "lab_excluded_asset_incident" CHECK ((kind = 'asset_incident') OR ("asset_incident__id" IS NULL AND "asset_incident__asset_id" IS NULL AND "asset_incident__branch_id" IS NULL AND "asset_incident__reported_by" IS NULL AND "asset_incident__description" IS NULL AND "asset_incident__evidence_id" IS NULL AND "asset_incident__room_unusable" IS NULL AND "asset_incident__handling_plan" IS NULL AND "asset_incident__assessed_by" IS NULL AND "asset_incident__assessed_at" IS NULL AND "asset_incident__assessment_note" IS NULL AND "asset_incident__replacement_asset_id" IS NULL AND "asset_incident__status" IS NULL AND "asset_incident__created_at" IS NULL AND "asset_incident__severity" IS NULL AND "asset_incident__priority" IS NULL AND "asset_incident__expected_completion_on" IS NULL AND "asset_incident__proposed_solution" IS NULL AND "asset_incident__closed_by" IS NULL AND "asset_incident__closed_at" IS NULL AND "asset_incident__service_provider" IS NULL AND "asset_incident__replacement_details" IS NULL AND "asset_incident__estimated_cost" IS NULL AND "asset_incident__affected_room_id" IS NULL)),
    "asset_repair__id" uuid,
    "asset_repair__incident_id" uuid,
    "asset_repair__vendor_name" character varying(200),
    "asset_repair__planned_cost" numeric(18,0),
    "asset_repair__actual_cost" numeric(18,0),
    "asset_repair__started_at" timestamp with time zone,
    "asset_repair__finished_at" timestamp with time zone,
    "asset_repair__outcome" text,
    "asset_repair__verified_by" uuid,
    "asset_repair__verified_at" timestamp with time zone,
    "asset_repair__expense_id" uuid,
    "asset_repair__evidence_id" uuid,
    "asset_repair__created_at" timestamp with time zone,
    "asset_repair__invoice_attachment_id" uuid,
    "asset_repair__transfer_attachment_id" uuid,
    "asset_repair__asset_condition" character varying(20),
    CONSTRAINT "lab_required_asset_repair" CHECK (NOT (kind = 'asset_repair') OR ("asset_repair__id" IS NOT NULL AND "asset_repair__incident_id" IS NOT NULL AND "asset_repair__vendor_name" IS NOT NULL AND "asset_repair__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_asset_repair" CHECK ((kind = 'asset_repair') OR ("asset_repair__id" IS NULL AND "asset_repair__incident_id" IS NULL AND "asset_repair__vendor_name" IS NULL AND "asset_repair__planned_cost" IS NULL AND "asset_repair__actual_cost" IS NULL AND "asset_repair__started_at" IS NULL AND "asset_repair__finished_at" IS NULL AND "asset_repair__outcome" IS NULL AND "asset_repair__verified_by" IS NULL AND "asset_repair__verified_at" IS NULL AND "asset_repair__expense_id" IS NULL AND "asset_repair__evidence_id" IS NULL AND "asset_repair__created_at" IS NULL AND "asset_repair__invoice_attachment_id" IS NULL AND "asset_repair__transfer_attachment_id" IS NULL AND "asset_repair__asset_condition" IS NULL)),
    "asset_transfer__id" uuid,
    "asset_transfer__asset_id" uuid,
    "asset_transfer__from_branch_id" uuid,
    "asset_transfer__to_branch_id" uuid,
    "asset_transfer__to_room_id" uuid,
    "asset_transfer__initiated_by" uuid,
    "asset_transfer__reason" text,
    "asset_transfer__handed_over_by" uuid,
    "asset_transfer__handed_over_at" timestamp with time zone,
    "asset_transfer__received_by" uuid,
    "asset_transfer__received_at" timestamp with time zone,
    "asset_transfer__status" character varying(20),
    "asset_transfer__created_at" timestamp with time zone,
    "asset_transfer__transfer_date" date,
    CONSTRAINT "lab_required_asset_transfer" CHECK (NOT (kind = 'asset_transfer') OR ("asset_transfer__id" IS NOT NULL AND "asset_transfer__asset_id" IS NOT NULL AND "asset_transfer__from_branch_id" IS NOT NULL AND "asset_transfer__to_branch_id" IS NOT NULL AND "asset_transfer__initiated_by" IS NOT NULL AND "asset_transfer__reason" IS NOT NULL AND "asset_transfer__status" IS NOT NULL AND "asset_transfer__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_asset_transfer" CHECK ((kind = 'asset_transfer') OR ("asset_transfer__id" IS NULL AND "asset_transfer__asset_id" IS NULL AND "asset_transfer__from_branch_id" IS NULL AND "asset_transfer__to_branch_id" IS NULL AND "asset_transfer__to_room_id" IS NULL AND "asset_transfer__initiated_by" IS NULL AND "asset_transfer__reason" IS NULL AND "asset_transfer__handed_over_by" IS NULL AND "asset_transfer__handed_over_at" IS NULL AND "asset_transfer__received_by" IS NULL AND "asset_transfer__received_at" IS NULL AND "asset_transfer__status" IS NULL AND "asset_transfer__created_at" IS NULL AND "asset_transfer__transfer_date" IS NULL))
);
CREATE TABLE "gcmb_store"."shift_record" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_shift_record" CHECK (kind IN ('shift_template', 'scheduled_shift', 'shift_assignment', 'attendance', 'attendance_issue')),
    "shift_template__id" uuid,
    "shift_template__code" character varying(60),
    "shift_template__start_minute" integer,
    "shift_template__end_minute" integer,
    "shift_template__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_shift_template" CHECK (NOT (kind = 'shift_template') OR ("shift_template__id" IS NOT NULL AND "shift_template__code" IS NOT NULL AND "shift_template__start_minute" IS NOT NULL AND "shift_template__end_minute" IS NOT NULL AND "shift_template__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_shift_template" CHECK ((kind = 'shift_template') OR ("shift_template__id" IS NULL AND "shift_template__code" IS NULL AND "shift_template__start_minute" IS NULL AND "shift_template__end_minute" IS NULL AND "shift_template__created_at" IS NULL)),
    "scheduled_shift__id" uuid,
    "scheduled_shift__branch_id" uuid,
    "scheduled_shift__template_id" uuid,
    "scheduled_shift__work_date" date,
    "scheduled_shift__starts_at" timestamp with time zone,
    "scheduled_shift__ends_at" timestamp with time zone,
    "scheduled_shift__capacity" integer,
    "scheduled_shift__status" character varying(20),
    "scheduled_shift__created_by" uuid,
    "scheduled_shift__created_at" timestamp with time zone,
    "scheduled_shift__version" bigint,
    CONSTRAINT "lab_required_scheduled_shift" CHECK (NOT (kind = 'scheduled_shift') OR ("scheduled_shift__id" IS NOT NULL AND "scheduled_shift__branch_id" IS NOT NULL AND "scheduled_shift__template_id" IS NOT NULL AND "scheduled_shift__work_date" IS NOT NULL AND "scheduled_shift__starts_at" IS NOT NULL AND "scheduled_shift__ends_at" IS NOT NULL AND "scheduled_shift__capacity" IS NOT NULL AND "scheduled_shift__status" IS NOT NULL AND "scheduled_shift__created_by" IS NOT NULL AND "scheduled_shift__created_at" IS NOT NULL AND "scheduled_shift__version" IS NOT NULL)),
    CONSTRAINT "lab_excluded_scheduled_shift" CHECK ((kind = 'scheduled_shift') OR ("scheduled_shift__id" IS NULL AND "scheduled_shift__branch_id" IS NULL AND "scheduled_shift__template_id" IS NULL AND "scheduled_shift__work_date" IS NULL AND "scheduled_shift__starts_at" IS NULL AND "scheduled_shift__ends_at" IS NULL AND "scheduled_shift__capacity" IS NULL AND "scheduled_shift__status" IS NULL AND "scheduled_shift__created_by" IS NULL AND "scheduled_shift__created_at" IS NULL AND "scheduled_shift__version" IS NULL)),
    "shift_assignment__id" uuid,
    "shift_assignment__shift_id" uuid,
    "shift_assignment__employee_id" uuid,
    "shift_assignment__source" character varying(20),
    "shift_assignment__status" character varying(20),
    "shift_assignment__assigned_by" uuid,
    "shift_assignment__cancelled_at" timestamp with time zone,
    "shift_assignment__reason" text,
    "shift_assignment__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_shift_assignment" CHECK (NOT (kind = 'shift_assignment') OR ("shift_assignment__id" IS NOT NULL AND "shift_assignment__shift_id" IS NOT NULL AND "shift_assignment__employee_id" IS NOT NULL AND "shift_assignment__source" IS NOT NULL AND "shift_assignment__status" IS NOT NULL AND "shift_assignment__assigned_by" IS NOT NULL AND "shift_assignment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_shift_assignment" CHECK ((kind = 'shift_assignment') OR ("shift_assignment__id" IS NULL AND "shift_assignment__shift_id" IS NULL AND "shift_assignment__employee_id" IS NULL AND "shift_assignment__source" IS NULL AND "shift_assignment__status" IS NULL AND "shift_assignment__assigned_by" IS NULL AND "shift_assignment__cancelled_at" IS NULL AND "shift_assignment__reason" IS NULL AND "shift_assignment__created_at" IS NULL)),
    "attendance__id" uuid,
    "attendance__assignment_id" uuid,
    "attendance__period_id" uuid,
    "attendance__actual_in" timestamp with time zone,
    "attendance__actual_out" timestamp with time zone,
    "attendance__break_minutes" integer,
    "attendance__worked_minutes" integer,
    "attendance__exception_note" text,
    "attendance__recorded_by" uuid,
    "attendance__created_at" timestamp with time zone,
    "attendance__status" character varying(20),
    "attendance__version" bigint,
    CONSTRAINT "lab_required_attendance" CHECK (NOT (kind = 'attendance') OR ("attendance__id" IS NOT NULL AND "attendance__assignment_id" IS NOT NULL AND "attendance__period_id" IS NOT NULL AND "attendance__break_minutes" IS NOT NULL AND "attendance__worked_minutes" IS NOT NULL AND "attendance__recorded_by" IS NOT NULL AND "attendance__created_at" IS NOT NULL AND "attendance__status" IS NOT NULL AND "attendance__version" IS NOT NULL)),
    CONSTRAINT "lab_excluded_attendance" CHECK ((kind = 'attendance') OR ("attendance__id" IS NULL AND "attendance__assignment_id" IS NULL AND "attendance__period_id" IS NULL AND "attendance__actual_in" IS NULL AND "attendance__actual_out" IS NULL AND "attendance__break_minutes" IS NULL AND "attendance__worked_minutes" IS NULL AND "attendance__exception_note" IS NULL AND "attendance__recorded_by" IS NULL AND "attendance__created_at" IS NULL AND "attendance__status" IS NULL AND "attendance__version" IS NULL)),
    "attendance_issue__id" uuid,
    "attendance_issue__attendance_id" uuid,
    "attendance_issue__reported_by" uuid,
    "attendance_issue__description" text,
    "attendance_issue__status" character varying(20),
    "attendance_issue__resolved_by" uuid,
    "attendance_issue__resolved_at" timestamp with time zone,
    "attendance_issue__resolution" text,
    "attendance_issue__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_attendance_issue" CHECK (NOT (kind = 'attendance_issue') OR ("attendance_issue__id" IS NOT NULL AND "attendance_issue__attendance_id" IS NOT NULL AND "attendance_issue__reported_by" IS NOT NULL AND "attendance_issue__description" IS NOT NULL AND "attendance_issue__status" IS NOT NULL AND "attendance_issue__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_attendance_issue" CHECK ((kind = 'attendance_issue') OR ("attendance_issue__id" IS NULL AND "attendance_issue__attendance_id" IS NULL AND "attendance_issue__reported_by" IS NULL AND "attendance_issue__description" IS NULL AND "attendance_issue__status" IS NULL AND "attendance_issue__resolved_by" IS NULL AND "attendance_issue__resolved_at" IS NULL AND "attendance_issue__resolution" IS NULL AND "attendance_issue__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."period_control" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_period_control" CHECK (kind IN ('attendance_period', 'employee_attendance_closing', 'payroll_period', 'financial_period')),
    "attendance_period__id" uuid,
    "attendance_period__branch_id" uuid,
    "attendance_period__month" date,
    "attendance_period__status" character varying(20),
    "attendance_period__closed_by" uuid,
    "attendance_period__closed_at" timestamp with time zone,
    "attendance_period__created_at" timestamp with time zone,
    "attendance_period__version" bigint,
    CONSTRAINT "lab_required_attendance_period" CHECK (NOT (kind = 'attendance_period') OR ("attendance_period__id" IS NOT NULL AND "attendance_period__branch_id" IS NOT NULL AND "attendance_period__month" IS NOT NULL AND "attendance_period__status" IS NOT NULL AND "attendance_period__created_at" IS NOT NULL AND "attendance_period__version" IS NOT NULL)),
    CONSTRAINT "lab_excluded_attendance_period" CHECK ((kind = 'attendance_period') OR ("attendance_period__id" IS NULL AND "attendance_period__branch_id" IS NULL AND "attendance_period__month" IS NULL AND "attendance_period__status" IS NULL AND "attendance_period__closed_by" IS NULL AND "attendance_period__closed_at" IS NULL AND "attendance_period__created_at" IS NULL AND "attendance_period__version" IS NULL)),
    "employee_attendance_closing__period_id" uuid,
    "employee_attendance_closing__employee_id" uuid,
    "employee_attendance_closing__closed_by" uuid,
    "employee_attendance_closing__closed_at" timestamp with time zone,
    "employee_attendance_closing__source_snapshot" jsonb,
    CONSTRAINT "lab_required_employee_attendance_closing" CHECK (NOT (kind = 'employee_attendance_closing') OR ("employee_attendance_closing__period_id" IS NOT NULL AND "employee_attendance_closing__employee_id" IS NOT NULL AND "employee_attendance_closing__closed_by" IS NOT NULL AND "employee_attendance_closing__closed_at" IS NOT NULL AND "employee_attendance_closing__source_snapshot" IS NOT NULL)),
    CONSTRAINT "lab_excluded_employee_attendance_closing" CHECK ((kind = 'employee_attendance_closing') OR ("employee_attendance_closing__period_id" IS NULL AND "employee_attendance_closing__employee_id" IS NULL AND "employee_attendance_closing__closed_by" IS NULL AND "employee_attendance_closing__closed_at" IS NULL AND "employee_attendance_closing__source_snapshot" IS NULL)),
    "payroll_period__id" uuid,
    "payroll_period__month" date,
    "payroll_period__status" character varying(20),
    "payroll_period__confirmed_by" uuid,
    "payroll_period__confirmed_at" timestamp with time zone,
    "payroll_period__created_at" timestamp with time zone,
    "payroll_period__version" bigint,
    CONSTRAINT "lab_required_payroll_period" CHECK (NOT (kind = 'payroll_period') OR ("payroll_period__id" IS NOT NULL AND "payroll_period__month" IS NOT NULL AND "payroll_period__status" IS NOT NULL AND "payroll_period__created_at" IS NOT NULL AND "payroll_period__version" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payroll_period" CHECK ((kind = 'payroll_period') OR ("payroll_period__id" IS NULL AND "payroll_period__month" IS NULL AND "payroll_period__status" IS NULL AND "payroll_period__confirmed_by" IS NULL AND "payroll_period__confirmed_at" IS NULL AND "payroll_period__created_at" IS NULL AND "payroll_period__version" IS NULL)),
    "financial_period__id" uuid,
    "financial_period__month" date,
    "financial_period__status" character varying(20),
    "financial_period__closed_by" uuid,
    "financial_period__closed_at" timestamp with time zone,
    "financial_period__created_at" timestamp with time zone,
    "financial_period__close_note" character varying(1000),
    CONSTRAINT "lab_required_financial_period" CHECK (NOT (kind = 'financial_period') OR ("financial_period__id" IS NOT NULL AND "financial_period__month" IS NOT NULL AND "financial_period__status" IS NOT NULL AND "financial_period__created_at" IS NOT NULL AND "financial_period__close_note" IS NOT NULL)),
    CONSTRAINT "lab_excluded_financial_period" CHECK ((kind = 'financial_period') OR ("financial_period__id" IS NULL AND "financial_period__month" IS NULL AND "financial_period__status" IS NULL AND "financial_period__closed_by" IS NULL AND "financial_period__closed_at" IS NULL AND "financial_period__created_at" IS NULL AND "financial_period__close_note" IS NULL))
);
CREATE TABLE "gcmb_store"."effective_rule" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_effective_rule" CHECK (kind IN ('employee_pay_rate', 'branch_employee_pay_rate', 'payroll_setting', 'operating_policy', 'payroll_calendar_year', 'payroll_calendar')),
    "employee_pay_rate__id" uuid,
    "employee_pay_rate__employee_id" uuid,
    "employee_pay_rate__valid_from" date,
    "employee_pay_rate__valid_to" date,
    "employee_pay_rate__hourly_rate" numeric(18,0),
    "employee_pay_rate__changed_by" uuid,
    "employee_pay_rate__reason" text,
    "employee_pay_rate__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_employee_pay_rate" CHECK (NOT (kind = 'employee_pay_rate') OR ("employee_pay_rate__id" IS NOT NULL AND "employee_pay_rate__employee_id" IS NOT NULL AND "employee_pay_rate__valid_from" IS NOT NULL AND "employee_pay_rate__hourly_rate" IS NOT NULL AND "employee_pay_rate__changed_by" IS NOT NULL AND "employee_pay_rate__reason" IS NOT NULL AND "employee_pay_rate__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_employee_pay_rate" CHECK ((kind = 'employee_pay_rate') OR ("employee_pay_rate__id" IS NULL AND "employee_pay_rate__employee_id" IS NULL AND "employee_pay_rate__valid_from" IS NULL AND "employee_pay_rate__valid_to" IS NULL AND "employee_pay_rate__hourly_rate" IS NULL AND "employee_pay_rate__changed_by" IS NULL AND "employee_pay_rate__reason" IS NULL AND "employee_pay_rate__created_at" IS NULL)),
    "branch_employee_pay_rate__branch_id" uuid,
    "branch_employee_pay_rate__employee_id" uuid,
    "branch_employee_pay_rate__effective_from" date,
    "branch_employee_pay_rate__hourly_rate" numeric(15,0),
    CONSTRAINT "lab_required_branch_employee_pay_rate" CHECK (NOT (kind = 'branch_employee_pay_rate') OR ("branch_employee_pay_rate__branch_id" IS NOT NULL AND "branch_employee_pay_rate__employee_id" IS NOT NULL AND "branch_employee_pay_rate__effective_from" IS NOT NULL AND "branch_employee_pay_rate__hourly_rate" IS NOT NULL)),
    CONSTRAINT "lab_excluded_branch_employee_pay_rate" CHECK ((kind = 'branch_employee_pay_rate') OR ("branch_employee_pay_rate__branch_id" IS NULL AND "branch_employee_pay_rate__employee_id" IS NULL AND "branch_employee_pay_rate__effective_from" IS NULL AND "branch_employee_pay_rate__hourly_rate" IS NULL)),
    "payroll_setting__effective_from" date,
    "payroll_setting__normal_multiplier" numeric(10,4),
    "payroll_setting__rest_multiplier" numeric(10,4),
    "payroll_setting__holiday_multiplier" numeric(10,4),
    "payroll_setting__night_rate" numeric(10,4),
    "payroll_setting__changed_by" uuid,
    "payroll_setting__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_payroll_setting" CHECK (NOT (kind = 'payroll_setting') OR ("payroll_setting__effective_from" IS NOT NULL AND "payroll_setting__normal_multiplier" IS NOT NULL AND "payroll_setting__rest_multiplier" IS NOT NULL AND "payroll_setting__holiday_multiplier" IS NOT NULL AND "payroll_setting__night_rate" IS NOT NULL AND "payroll_setting__changed_by" IS NOT NULL AND "payroll_setting__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payroll_setting" CHECK ((kind = 'payroll_setting') OR ("payroll_setting__effective_from" IS NULL AND "payroll_setting__normal_multiplier" IS NULL AND "payroll_setting__rest_multiplier" IS NULL AND "payroll_setting__holiday_multiplier" IS NULL AND "payroll_setting__night_rate" IS NULL AND "payroll_setting__changed_by" IS NULL AND "payroll_setting__created_at" IS NULL)),
    "operating_policy__id" uuid,
    "operating_policy__policy_key" character varying(40),
    "operating_policy__amount" numeric(14,0),
    "operating_policy__effective_from" date,
    "operating_policy__changed_by" uuid,
    "operating_policy__changed_at" timestamp with time zone,
    "operating_policy__reason" character varying(500),
    "operating_policy__threshold_hours" integer,
    CONSTRAINT "lab_required_operating_policy" CHECK (NOT (kind = 'operating_policy') OR ("operating_policy__id" IS NOT NULL AND "operating_policy__policy_key" IS NOT NULL AND "operating_policy__amount" IS NOT NULL AND "operating_policy__effective_from" IS NOT NULL AND "operating_policy__changed_at" IS NOT NULL AND "operating_policy__reason" IS NOT NULL)),
    CONSTRAINT "lab_excluded_operating_policy" CHECK ((kind = 'operating_policy') OR ("operating_policy__id" IS NULL AND "operating_policy__policy_key" IS NULL AND "operating_policy__amount" IS NULL AND "operating_policy__effective_from" IS NULL AND "operating_policy__changed_by" IS NULL AND "operating_policy__changed_at" IS NULL AND "operating_policy__reason" IS NULL AND "operating_policy__threshold_hours" IS NULL)),
    "payroll_calendar_year__year" integer,
    "payroll_calendar_year__confirmed_by" uuid,
    "payroll_calendar_year__confirmed_at" timestamp with time zone,
    CONSTRAINT "lab_required_payroll_calendar_year" CHECK (NOT (kind = 'payroll_calendar_year') OR ("payroll_calendar_year__year" IS NOT NULL AND "payroll_calendar_year__confirmed_by" IS NOT NULL AND "payroll_calendar_year__confirmed_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payroll_calendar_year" CHECK ((kind = 'payroll_calendar_year') OR ("payroll_calendar_year__year" IS NULL AND "payroll_calendar_year__confirmed_by" IS NULL AND "payroll_calendar_year__confirmed_at" IS NULL)),
    "payroll_calendar__work_date" date,
    "payroll_calendar__day_kind" character varying(10),
    "payroll_calendar__description" character varying(500),
    "payroll_calendar__changed_by" uuid,
    CONSTRAINT "lab_required_payroll_calendar" CHECK (NOT (kind = 'payroll_calendar') OR ("payroll_calendar__work_date" IS NOT NULL AND "payroll_calendar__day_kind" IS NOT NULL AND "payroll_calendar__description" IS NOT NULL AND "payroll_calendar__changed_by" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payroll_calendar" CHECK ((kind = 'payroll_calendar') OR ("payroll_calendar__work_date" IS NULL AND "payroll_calendar__day_kind" IS NULL AND "payroll_calendar__description" IS NULL AND "payroll_calendar__changed_by" IS NULL))
);
CREATE TABLE "gcmb_store"."payroll_calculation" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_payroll_calculation" CHECK (kind IN ('branch_payroll_submission', 'payroll_entry', 'payroll_component')),
    "branch_payroll_submission__period_id" uuid,
    "branch_payroll_submission__employee_id" uuid,
    "branch_payroll_submission__branch_id" uuid,
    "branch_payroll_submission__minutes" bigint,
    "branch_payroll_submission__wage" numeric(18,0),
    "branch_payroll_submission__bonus" numeric(18,0),
    "branch_payroll_submission__penalty" numeric(18,0),
    "branch_payroll_submission__reason" text,
    "branch_payroll_submission__source_snapshot" jsonb,
    "branch_payroll_submission__submitted_by" uuid,
    "branch_payroll_submission__submitted_at" timestamp with time zone,
    CONSTRAINT "lab_required_branch_payroll_submission" CHECK (NOT (kind = 'branch_payroll_submission') OR ("branch_payroll_submission__period_id" IS NOT NULL AND "branch_payroll_submission__employee_id" IS NOT NULL AND "branch_payroll_submission__branch_id" IS NOT NULL AND "branch_payroll_submission__minutes" IS NOT NULL AND "branch_payroll_submission__wage" IS NOT NULL AND "branch_payroll_submission__bonus" IS NOT NULL AND "branch_payroll_submission__penalty" IS NOT NULL AND "branch_payroll_submission__reason" IS NOT NULL AND "branch_payroll_submission__source_snapshot" IS NOT NULL AND "branch_payroll_submission__submitted_by" IS NOT NULL AND "branch_payroll_submission__submitted_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_branch_payroll_submission" CHECK ((kind = 'branch_payroll_submission') OR ("branch_payroll_submission__period_id" IS NULL AND "branch_payroll_submission__employee_id" IS NULL AND "branch_payroll_submission__branch_id" IS NULL AND "branch_payroll_submission__minutes" IS NULL AND "branch_payroll_submission__wage" IS NULL AND "branch_payroll_submission__bonus" IS NULL AND "branch_payroll_submission__penalty" IS NULL AND "branch_payroll_submission__reason" IS NULL AND "branch_payroll_submission__source_snapshot" IS NULL AND "branch_payroll_submission__submitted_by" IS NULL AND "branch_payroll_submission__submitted_at" IS NULL)),
    "payroll_entry__id" uuid,
    "payroll_entry__period_id" uuid,
    "payroll_entry__employee_id" uuid,
    "payroll_entry__gross_amount" numeric(18,0),
    "payroll_entry__deduction_amount" numeric(18,0),
    "payroll_entry__net_amount" numeric(18,0),
    "payroll_entry__bank_name_snapshot" character varying(200),
    "payroll_entry__bank_account_snapshot" character varying(60),
    "payroll_entry__bank_holder_snapshot" character varying(200),
    "payroll_entry__created_at" timestamp with time zone,
    "payroll_entry__submitted_branch_id" uuid,
    CONSTRAINT "lab_required_payroll_entry" CHECK (NOT (kind = 'payroll_entry') OR ("payroll_entry__id" IS NOT NULL AND "payroll_entry__period_id" IS NOT NULL AND "payroll_entry__employee_id" IS NOT NULL AND "payroll_entry__gross_amount" IS NOT NULL AND "payroll_entry__deduction_amount" IS NOT NULL AND "payroll_entry__net_amount" IS NOT NULL AND "payroll_entry__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payroll_entry" CHECK ((kind = 'payroll_entry') OR ("payroll_entry__id" IS NULL AND "payroll_entry__period_id" IS NULL AND "payroll_entry__employee_id" IS NULL AND "payroll_entry__gross_amount" IS NULL AND "payroll_entry__deduction_amount" IS NULL AND "payroll_entry__net_amount" IS NULL AND "payroll_entry__bank_name_snapshot" IS NULL AND "payroll_entry__bank_account_snapshot" IS NULL AND "payroll_entry__bank_holder_snapshot" IS NULL AND "payroll_entry__created_at" IS NULL AND "payroll_entry__submitted_branch_id" IS NULL)),
    "payroll_component__id" uuid,
    "payroll_component__payroll_entry_id" uuid,
    "payroll_component__branch_id" uuid,
    "payroll_component__attendance_id" uuid,
    "payroll_component__pay_rate_id" uuid,
    "payroll_component__kind" character varying(25),
    "payroll_component__minutes" integer,
    "payroll_component__hourly_rate_snapshot" numeric(18,0),
    "payroll_component__multiplier" numeric(18,4),
    "payroll_component__amount" numeric(18,0),
    "payroll_component__calculation_snapshot" jsonb,
    "payroll_component__reason" text,
    "payroll_component__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_payroll_component" CHECK (NOT (kind = 'payroll_component') OR ("payroll_component__id" IS NOT NULL AND "payroll_component__payroll_entry_id" IS NOT NULL AND "payroll_component__branch_id" IS NOT NULL AND "payroll_component__kind" IS NOT NULL AND "payroll_component__minutes" IS NOT NULL AND "payroll_component__hourly_rate_snapshot" IS NOT NULL AND "payroll_component__multiplier" IS NOT NULL AND "payroll_component__amount" IS NOT NULL AND "payroll_component__calculation_snapshot" IS NOT NULL AND "payroll_component__reason" IS NOT NULL AND "payroll_component__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_payroll_component" CHECK ((kind = 'payroll_component') OR ("payroll_component__id" IS NULL AND "payroll_component__payroll_entry_id" IS NULL AND "payroll_component__branch_id" IS NULL AND "payroll_component__attendance_id" IS NULL AND "payroll_component__pay_rate_id" IS NULL AND "payroll_component__kind" IS NULL AND "payroll_component__minutes" IS NULL AND "payroll_component__hourly_rate_snapshot" IS NULL AND "payroll_component__multiplier" IS NULL AND "payroll_component__amount" IS NULL AND "payroll_component__calculation_snapshot" IS NULL AND "payroll_component__reason" IS NULL AND "payroll_component__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."payroll_disbursement" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_payroll_disbursement" CHECK (kind IN ('salary_advance', 'advance_application', 'salary_payment', 'salary_payment_evidence', 'salary_payment_batch', 'salary_payment_batch_evidence')),
    "salary_advance__id" uuid,
    "salary_advance__employee_id" uuid,
    "salary_advance__period_id" uuid,
    "salary_advance__branch_id" uuid,
    "salary_advance__amount" numeric(18,0),
    "salary_advance__status" character varying(20),
    "salary_advance__paid_at" timestamp with time zone,
    "salary_advance__processed_by" uuid,
    "salary_advance__external_reference" character varying(200),
    "salary_advance__idempotency_key" character varying(100),
    "salary_advance__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_salary_advance" CHECK (NOT (kind = 'salary_advance') OR ("salary_advance__id" IS NOT NULL AND "salary_advance__employee_id" IS NOT NULL AND "salary_advance__period_id" IS NOT NULL AND "salary_advance__branch_id" IS NOT NULL AND "salary_advance__amount" IS NOT NULL AND "salary_advance__status" IS NOT NULL AND "salary_advance__processed_by" IS NOT NULL AND "salary_advance__idempotency_key" IS NOT NULL AND "salary_advance__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_salary_advance" CHECK ((kind = 'salary_advance') OR ("salary_advance__id" IS NULL AND "salary_advance__employee_id" IS NULL AND "salary_advance__period_id" IS NULL AND "salary_advance__branch_id" IS NULL AND "salary_advance__amount" IS NULL AND "salary_advance__status" IS NULL AND "salary_advance__paid_at" IS NULL AND "salary_advance__processed_by" IS NULL AND "salary_advance__external_reference" IS NULL AND "salary_advance__idempotency_key" IS NULL AND "salary_advance__created_at" IS NULL)),
    "advance_application__id" uuid,
    "advance_application__advance_id" uuid,
    "advance_application__payroll_entry_id" uuid,
    "advance_application__amount" numeric(18,0),
    "advance_application__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_advance_application" CHECK (NOT (kind = 'advance_application') OR ("advance_application__id" IS NOT NULL AND "advance_application__advance_id" IS NOT NULL AND "advance_application__payroll_entry_id" IS NOT NULL AND "advance_application__amount" IS NOT NULL AND "advance_application__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_advance_application" CHECK ((kind = 'advance_application') OR ("advance_application__id" IS NULL AND "advance_application__advance_id" IS NULL AND "advance_application__payroll_entry_id" IS NULL AND "advance_application__amount" IS NULL AND "advance_application__created_at" IS NULL)),
    "salary_payment__id" uuid,
    "salary_payment__payroll_entry_id" uuid,
    "salary_payment__amount" numeric(18,0),
    "salary_payment__status" character varying(20),
    "salary_payment__paid_at" timestamp with time zone,
    "salary_payment__external_reference" character varying(200),
    "salary_payment__failure_reason" text,
    "salary_payment__processed_by" uuid,
    "salary_payment__idempotency_key" character varying(100),
    "salary_payment__created_at" timestamp with time zone,
    "salary_payment__batch_id" uuid,
    CONSTRAINT "lab_required_salary_payment" CHECK (NOT (kind = 'salary_payment') OR ("salary_payment__id" IS NOT NULL AND "salary_payment__payroll_entry_id" IS NOT NULL AND "salary_payment__amount" IS NOT NULL AND "salary_payment__status" IS NOT NULL AND "salary_payment__processed_by" IS NOT NULL AND "salary_payment__idempotency_key" IS NOT NULL AND "salary_payment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_salary_payment" CHECK ((kind = 'salary_payment') OR ("salary_payment__id" IS NULL AND "salary_payment__payroll_entry_id" IS NULL AND "salary_payment__amount" IS NULL AND "salary_payment__status" IS NULL AND "salary_payment__paid_at" IS NULL AND "salary_payment__external_reference" IS NULL AND "salary_payment__failure_reason" IS NULL AND "salary_payment__processed_by" IS NULL AND "salary_payment__idempotency_key" IS NULL AND "salary_payment__created_at" IS NULL AND "salary_payment__batch_id" IS NULL)),
    "salary_payment_evidence__payment_id" uuid,
    "salary_payment_evidence__object_key" text,
    "salary_payment_evidence__original_name" character varying(200),
    "salary_payment_evidence__mime_type" character varying(100),
    "salary_payment_evidence__byte_size" bigint,
    "salary_payment_evidence__sha256" character varying(64),
    "salary_payment_evidence__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_salary_payment_evidence" CHECK (NOT (kind = 'salary_payment_evidence') OR ("salary_payment_evidence__payment_id" IS NOT NULL AND "salary_payment_evidence__object_key" IS NOT NULL AND "salary_payment_evidence__original_name" IS NOT NULL AND "salary_payment_evidence__mime_type" IS NOT NULL AND "salary_payment_evidence__byte_size" IS NOT NULL AND "salary_payment_evidence__sha256" IS NOT NULL AND "salary_payment_evidence__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_salary_payment_evidence" CHECK ((kind = 'salary_payment_evidence') OR ("salary_payment_evidence__payment_id" IS NULL AND "salary_payment_evidence__object_key" IS NULL AND "salary_payment_evidence__original_name" IS NULL AND "salary_payment_evidence__mime_type" IS NULL AND "salary_payment_evidence__byte_size" IS NULL AND "salary_payment_evidence__sha256" IS NULL AND "salary_payment_evidence__created_at" IS NULL)),
    "salary_payment_batch__id" uuid,
    "salary_payment_batch__payroll_period_id" uuid,
    "salary_payment_batch__branch_id" uuid,
    "salary_payment_batch__payment_date" date,
    "salary_payment_batch__bank_name" character varying(200),
    "salary_payment_batch__external_reference" character varying(200),
    "salary_payment_batch__created_by" uuid,
    "salary_payment_batch__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_salary_payment_batch" CHECK (NOT (kind = 'salary_payment_batch') OR ("salary_payment_batch__id" IS NOT NULL AND "salary_payment_batch__payroll_period_id" IS NOT NULL AND "salary_payment_batch__branch_id" IS NOT NULL AND "salary_payment_batch__payment_date" IS NOT NULL AND "salary_payment_batch__created_by" IS NOT NULL AND "salary_payment_batch__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_salary_payment_batch" CHECK ((kind = 'salary_payment_batch') OR ("salary_payment_batch__id" IS NULL AND "salary_payment_batch__payroll_period_id" IS NULL AND "salary_payment_batch__branch_id" IS NULL AND "salary_payment_batch__payment_date" IS NULL AND "salary_payment_batch__bank_name" IS NULL AND "salary_payment_batch__external_reference" IS NULL AND "salary_payment_batch__created_by" IS NULL AND "salary_payment_batch__created_at" IS NULL)),
    "salary_payment_batch_evidence__batch_id" uuid,
    "salary_payment_batch_evidence__object_key" text,
    "salary_payment_batch_evidence__original_name" character varying(200),
    "salary_payment_batch_evidence__mime_type" character varying(100),
    "salary_payment_batch_evidence__byte_size" bigint,
    "salary_payment_batch_evidence__sha256" character varying(64),
    "salary_payment_batch_evidence__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_salary_payment_batch_evidence" CHECK (NOT (kind = 'salary_payment_batch_evidence') OR ("salary_payment_batch_evidence__batch_id" IS NOT NULL AND "salary_payment_batch_evidence__object_key" IS NOT NULL AND "salary_payment_batch_evidence__original_name" IS NOT NULL AND "salary_payment_batch_evidence__mime_type" IS NOT NULL AND "salary_payment_batch_evidence__byte_size" IS NOT NULL AND "salary_payment_batch_evidence__sha256" IS NOT NULL AND "salary_payment_batch_evidence__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_salary_payment_batch_evidence" CHECK ((kind = 'salary_payment_batch_evidence') OR ("salary_payment_batch_evidence__batch_id" IS NULL AND "salary_payment_batch_evidence__object_key" IS NULL AND "salary_payment_batch_evidence__original_name" IS NULL AND "salary_payment_batch_evidence__mime_type" IS NULL AND "salary_payment_batch_evidence__byte_size" IS NULL AND "salary_payment_batch_evidence__sha256" IS NULL AND "salary_payment_batch_evidence__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."financial_account" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_financial_account" CHECK (kind IN ('financial_account')),
    "financial_account__id" uuid,
    "financial_account__code" character varying(60),
    "financial_account__name" character varying(200),
    "financial_account__kind" character varying(25),
    "financial_account__branch_id" uuid,
    "financial_account__bank_name" character varying(200),
    "financial_account__bank_account_number" character varying(60),
    "financial_account__account_holder" character varying(200),
    "financial_account__active" boolean,
    "financial_account__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_financial_account" CHECK (NOT (kind = 'financial_account') OR ("financial_account__id" IS NOT NULL AND "financial_account__code" IS NOT NULL AND "financial_account__name" IS NOT NULL AND "financial_account__kind" IS NOT NULL AND "financial_account__active" IS NOT NULL AND "financial_account__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_financial_account" CHECK ((kind = 'financial_account') OR ("financial_account__id" IS NULL AND "financial_account__code" IS NULL AND "financial_account__name" IS NULL AND "financial_account__kind" IS NULL AND "financial_account__branch_id" IS NULL AND "financial_account__bank_name" IS NULL AND "financial_account__bank_account_number" IS NULL AND "financial_account__account_holder" IS NULL AND "financial_account__active" IS NULL AND "financial_account__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."bank_transaction" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_bank_transaction" CHECK (kind IN ('bank_transaction')),
    "bank_transaction__id" uuid,
    "bank_transaction__account_id" uuid,
    "bank_transaction__provider" character varying(30),
    "bank_transaction__external_id" character varying(120),
    "bank_transaction__direction" character varying(10),
    "bank_transaction__amount" numeric(18,0),
    "bank_transaction__transfer_content" text,
    "bank_transaction__occurred_at" timestamp with time zone,
    "bank_transaction__match_status" character varying(20),
    "bank_transaction__raw_payload" jsonb,
    "bank_transaction__created_at" timestamp with time zone,
    "bank_transaction__exception_reason" character varying(40),
    "bank_transaction__resolution_status" character varying(20),
    "bank_transaction__resolved_at" timestamp with time zone,
    "bank_transaction__resolved_by" uuid,
    "bank_transaction__resolution_note" character varying(1000),
    CONSTRAINT "lab_required_bank_transaction" CHECK (NOT (kind = 'bank_transaction') OR ("bank_transaction__id" IS NOT NULL AND "bank_transaction__account_id" IS NOT NULL AND "bank_transaction__provider" IS NOT NULL AND "bank_transaction__external_id" IS NOT NULL AND "bank_transaction__direction" IS NOT NULL AND "bank_transaction__amount" IS NOT NULL AND "bank_transaction__transfer_content" IS NOT NULL AND "bank_transaction__occurred_at" IS NOT NULL AND "bank_transaction__match_status" IS NOT NULL AND "bank_transaction__raw_payload" IS NOT NULL AND "bank_transaction__created_at" IS NOT NULL AND "bank_transaction__resolution_status" IS NOT NULL)),
    CONSTRAINT "lab_excluded_bank_transaction" CHECK ((kind = 'bank_transaction') OR ("bank_transaction__id" IS NULL AND "bank_transaction__account_id" IS NULL AND "bank_transaction__provider" IS NULL AND "bank_transaction__external_id" IS NULL AND "bank_transaction__direction" IS NULL AND "bank_transaction__amount" IS NULL AND "bank_transaction__transfer_content" IS NULL AND "bank_transaction__occurred_at" IS NULL AND "bank_transaction__match_status" IS NULL AND "bank_transaction__raw_payload" IS NULL AND "bank_transaction__created_at" IS NULL AND "bank_transaction__exception_reason" IS NULL AND "bank_transaction__resolution_status" IS NULL AND "bank_transaction__resolved_at" IS NULL AND "bank_transaction__resolved_by" IS NULL AND "bank_transaction__resolution_note" IS NULL))
);
CREATE TABLE "gcmb_store"."cash_closing_record" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_cash_closing_record" CHECK (kind IN ('daily_cash_closing', 'cash_closing_report', 'cash_closing_report_revision', 'cash_reconciliation', 'cash_closing_handover', 'cash_closing_evidence', 'cash_closing_revision_evidence')),
    "daily_cash_closing__id" uuid,
    "daily_cash_closing__branch_id" uuid,
    "daily_cash_closing__account_id" uuid,
    "daily_cash_closing__business_date" date,
    "daily_cash_closing__opening_amount" numeric(18,0),
    "daily_cash_closing__cash_in" numeric(18,0),
    "daily_cash_closing__cash_out" numeric(18,0),
    "daily_cash_closing__expected_closing" numeric(18,0),
    "daily_cash_closing__actual_closing" numeric(18,0),
    "daily_cash_closing__variance" numeric(18,0),
    "daily_cash_closing__explanation" text,
    "daily_cash_closing__status" character varying(20),
    "daily_cash_closing__submitted_by" uuid,
    "daily_cash_closing__submitted_at" timestamp with time zone,
    "daily_cash_closing__created_at" timestamp with time zone,
    "daily_cash_closing__source_snapshot" jsonb,
    CONSTRAINT "lab_required_daily_cash_closing" CHECK (NOT (kind = 'daily_cash_closing') OR ("daily_cash_closing__id" IS NOT NULL AND "daily_cash_closing__branch_id" IS NOT NULL AND "daily_cash_closing__account_id" IS NOT NULL AND "daily_cash_closing__business_date" IS NOT NULL AND "daily_cash_closing__opening_amount" IS NOT NULL AND "daily_cash_closing__cash_in" IS NOT NULL AND "daily_cash_closing__cash_out" IS NOT NULL AND "daily_cash_closing__expected_closing" IS NOT NULL AND "daily_cash_closing__actual_closing" IS NOT NULL AND "daily_cash_closing__variance" IS NOT NULL AND "daily_cash_closing__status" IS NOT NULL AND "daily_cash_closing__submitted_by" IS NOT NULL AND "daily_cash_closing__created_at" IS NOT NULL AND "daily_cash_closing__source_snapshot" IS NOT NULL)),
    CONSTRAINT "lab_excluded_daily_cash_closing" CHECK ((kind = 'daily_cash_closing') OR ("daily_cash_closing__id" IS NULL AND "daily_cash_closing__branch_id" IS NULL AND "daily_cash_closing__account_id" IS NULL AND "daily_cash_closing__business_date" IS NULL AND "daily_cash_closing__opening_amount" IS NULL AND "daily_cash_closing__cash_in" IS NULL AND "daily_cash_closing__cash_out" IS NULL AND "daily_cash_closing__expected_closing" IS NULL AND "daily_cash_closing__actual_closing" IS NULL AND "daily_cash_closing__variance" IS NULL AND "daily_cash_closing__explanation" IS NULL AND "daily_cash_closing__status" IS NULL AND "daily_cash_closing__submitted_by" IS NULL AND "daily_cash_closing__submitted_at" IS NULL AND "daily_cash_closing__created_at" IS NULL AND "daily_cash_closing__source_snapshot" IS NULL)),
    "cash_closing_report__closing_id" uuid,
    "cash_closing_report__revision" integer,
    "cash_closing_report__state" character varying(25),
    CONSTRAINT "lab_required_cash_closing_report" CHECK (NOT (kind = 'cash_closing_report') OR ("cash_closing_report__closing_id" IS NOT NULL AND "cash_closing_report__revision" IS NOT NULL AND "cash_closing_report__state" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_closing_report" CHECK ((kind = 'cash_closing_report') OR ("cash_closing_report__closing_id" IS NULL AND "cash_closing_report__revision" IS NULL AND "cash_closing_report__state" IS NULL)),
    "cash_closing_report_revision__closing_id" uuid,
    "cash_closing_report_revision__revision" integer,
    "cash_closing_report_revision__payload" jsonb,
    "cash_closing_report_revision__submitted_by" uuid,
    "cash_closing_report_revision__submitted_at" timestamp with time zone,
    CONSTRAINT "lab_required_cash_closing_report_revision" CHECK (NOT (kind = 'cash_closing_report_revision') OR ("cash_closing_report_revision__closing_id" IS NOT NULL AND "cash_closing_report_revision__revision" IS NOT NULL AND "cash_closing_report_revision__payload" IS NOT NULL AND "cash_closing_report_revision__submitted_by" IS NOT NULL AND "cash_closing_report_revision__submitted_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_closing_report_revision" CHECK ((kind = 'cash_closing_report_revision') OR ("cash_closing_report_revision__closing_id" IS NULL AND "cash_closing_report_revision__revision" IS NULL AND "cash_closing_report_revision__payload" IS NULL AND "cash_closing_report_revision__submitted_by" IS NULL AND "cash_closing_report_revision__submitted_at" IS NULL)),
    "cash_reconciliation__id" uuid,
    "cash_reconciliation__closing_id" uuid,
    "cash_reconciliation__reviewed_by" uuid,
    "cash_reconciliation__decision" character varying(25),
    "cash_reconciliation__note" text,
    "cash_reconciliation__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_cash_reconciliation" CHECK (NOT (kind = 'cash_reconciliation') OR ("cash_reconciliation__id" IS NOT NULL AND "cash_reconciliation__closing_id" IS NOT NULL AND "cash_reconciliation__reviewed_by" IS NOT NULL AND "cash_reconciliation__decision" IS NOT NULL AND "cash_reconciliation__note" IS NOT NULL AND "cash_reconciliation__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_reconciliation" CHECK ((kind = 'cash_reconciliation') OR ("cash_reconciliation__id" IS NULL AND "cash_reconciliation__closing_id" IS NULL AND "cash_reconciliation__reviewed_by" IS NULL AND "cash_reconciliation__decision" IS NULL AND "cash_reconciliation__note" IS NULL AND "cash_reconciliation__created_at" IS NULL)),
    "cash_closing_handover__closing_id" uuid,
    "cash_closing_handover__account_id" uuid,
    "cash_closing_handover__requested_by" uuid,
    "cash_closing_handover__requested_at" timestamp with time zone,
    "cash_closing_handover__received_by" uuid,
    "cash_closing_handover__received_at" timestamp with time zone,
    CONSTRAINT "lab_required_cash_closing_handover" CHECK (NOT (kind = 'cash_closing_handover') OR ("cash_closing_handover__closing_id" IS NOT NULL AND "cash_closing_handover__account_id" IS NOT NULL AND "cash_closing_handover__requested_by" IS NOT NULL AND "cash_closing_handover__requested_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_closing_handover" CHECK ((kind = 'cash_closing_handover') OR ("cash_closing_handover__closing_id" IS NULL AND "cash_closing_handover__account_id" IS NULL AND "cash_closing_handover__requested_by" IS NULL AND "cash_closing_handover__requested_at" IS NULL AND "cash_closing_handover__received_by" IS NULL AND "cash_closing_handover__received_at" IS NULL)),
    "cash_closing_evidence__closing_id" uuid,
    "cash_closing_evidence__original_name" character varying(200),
    "cash_closing_evidence__mime_type" character varying(100),
    "cash_closing_evidence__object_key" character varying(200),
    CONSTRAINT "lab_required_cash_closing_evidence" CHECK (NOT (kind = 'cash_closing_evidence') OR ("cash_closing_evidence__closing_id" IS NOT NULL AND "cash_closing_evidence__original_name" IS NOT NULL AND "cash_closing_evidence__mime_type" IS NOT NULL AND "cash_closing_evidence__object_key" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_closing_evidence" CHECK ((kind = 'cash_closing_evidence') OR ("cash_closing_evidence__closing_id" IS NULL AND "cash_closing_evidence__original_name" IS NULL AND "cash_closing_evidence__mime_type" IS NULL AND "cash_closing_evidence__object_key" IS NULL)),
    "cash_closing_revision_evidence__closing_id" uuid,
    "cash_closing_revision_evidence__revision" integer,
    "cash_closing_revision_evidence__original_name" character varying(200),
    "cash_closing_revision_evidence__mime_type" character varying(100),
    "cash_closing_revision_evidence__object_key" character varying(200),
    CONSTRAINT "lab_required_cash_closing_revision_evidence" CHECK (NOT (kind = 'cash_closing_revision_evidence') OR ("cash_closing_revision_evidence__closing_id" IS NOT NULL AND "cash_closing_revision_evidence__revision" IS NOT NULL AND "cash_closing_revision_evidence__original_name" IS NOT NULL AND "cash_closing_revision_evidence__mime_type" IS NOT NULL AND "cash_closing_revision_evidence__object_key" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_closing_revision_evidence" CHECK ((kind = 'cash_closing_revision_evidence') OR ("cash_closing_revision_evidence__closing_id" IS NULL AND "cash_closing_revision_evidence__revision" IS NULL AND "cash_closing_revision_evidence__original_name" IS NULL AND "cash_closing_revision_evidence__mime_type" IS NULL AND "cash_closing_revision_evidence__object_key" IS NULL))
);
CREATE TABLE "gcmb_store"."drawer_operation" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_drawer_operation" CHECK (kind IN ('cash_drawer_funding', 'cash_drawer_remittance', 'shift_cash_dispatch', 'shift_cash_handover')),
    "cash_drawer_funding__id" uuid,
    "cash_drawer_funding__code" character varying(60),
    "cash_drawer_funding__branch_id" uuid,
    "cash_drawer_funding__account_id" uuid,
    "cash_drawer_funding__amount" numeric(18,0),
    "cash_drawer_funding__reason" text,
    "cash_drawer_funding__status" character varying(20),
    "cash_drawer_funding__requested_by" uuid,
    "cash_drawer_funding__requested_at" timestamp with time zone,
    "cash_drawer_funding__idempotency_key" uuid,
    "cash_drawer_funding__processed_by" uuid,
    "cash_drawer_funding__processed_at" timestamp with time zone,
    "cash_drawer_funding__payment_reference" character varying(200),
    "cash_drawer_funding__resolution_note" text,
    "cash_drawer_funding__recipient_name" character varying(200),
    "cash_drawer_funding__recipient_bank_name" character varying(200),
    "cash_drawer_funding__recipient_bank_account" character varying(60),
    "cash_drawer_funding__recipient_bank_holder" character varying(200),
    "cash_drawer_funding__evidence_original_name" character varying(255),
    "cash_drawer_funding__evidence_mime_type" character varying(100),
    "cash_drawer_funding__evidence_object_key" text,
    CONSTRAINT "lab_required_cash_drawer_funding" CHECK (NOT (kind = 'cash_drawer_funding') OR ("cash_drawer_funding__id" IS NOT NULL AND "cash_drawer_funding__code" IS NOT NULL AND "cash_drawer_funding__branch_id" IS NOT NULL AND "cash_drawer_funding__account_id" IS NOT NULL AND "cash_drawer_funding__amount" IS NOT NULL AND "cash_drawer_funding__reason" IS NOT NULL AND "cash_drawer_funding__status" IS NOT NULL AND "cash_drawer_funding__requested_by" IS NOT NULL AND "cash_drawer_funding__requested_at" IS NOT NULL AND "cash_drawer_funding__idempotency_key" IS NOT NULL AND "cash_drawer_funding__payment_reference" IS NOT NULL AND "cash_drawer_funding__resolution_note" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_drawer_funding" CHECK ((kind = 'cash_drawer_funding') OR ("cash_drawer_funding__id" IS NULL AND "cash_drawer_funding__code" IS NULL AND "cash_drawer_funding__branch_id" IS NULL AND "cash_drawer_funding__account_id" IS NULL AND "cash_drawer_funding__amount" IS NULL AND "cash_drawer_funding__reason" IS NULL AND "cash_drawer_funding__status" IS NULL AND "cash_drawer_funding__requested_by" IS NULL AND "cash_drawer_funding__requested_at" IS NULL AND "cash_drawer_funding__idempotency_key" IS NULL AND "cash_drawer_funding__processed_by" IS NULL AND "cash_drawer_funding__processed_at" IS NULL AND "cash_drawer_funding__payment_reference" IS NULL AND "cash_drawer_funding__resolution_note" IS NULL AND "cash_drawer_funding__recipient_name" IS NULL AND "cash_drawer_funding__recipient_bank_name" IS NULL AND "cash_drawer_funding__recipient_bank_account" IS NULL AND "cash_drawer_funding__recipient_bank_holder" IS NULL AND "cash_drawer_funding__evidence_original_name" IS NULL AND "cash_drawer_funding__evidence_mime_type" IS NULL AND "cash_drawer_funding__evidence_object_key" IS NULL)),
    "cash_drawer_remittance__id" uuid,
    "cash_drawer_remittance__account_id" uuid,
    "cash_drawer_remittance__branch_id" uuid,
    "cash_drawer_remittance__occurred_at" timestamp with time zone,
    "cash_drawer_remittance__amount" numeric(18,0),
    "cash_drawer_remittance__reason" text,
    "cash_drawer_remittance__reference" character varying(200),
    "cash_drawer_remittance__recorded_by" uuid,
    "cash_drawer_remittance__idempotency_key" uuid,
    "cash_drawer_remittance__created_at" timestamp with time zone,
    "cash_drawer_remittance__balance_before" numeric(18,0),
    "cash_drawer_remittance__full_sweep" boolean,
    "cash_drawer_remittance__source_business_date" date,
    CONSTRAINT "lab_required_cash_drawer_remittance" CHECK (NOT (kind = 'cash_drawer_remittance') OR ("cash_drawer_remittance__id" IS NOT NULL AND "cash_drawer_remittance__account_id" IS NOT NULL AND "cash_drawer_remittance__branch_id" IS NOT NULL AND "cash_drawer_remittance__occurred_at" IS NOT NULL AND "cash_drawer_remittance__amount" IS NOT NULL AND "cash_drawer_remittance__reason" IS NOT NULL AND "cash_drawer_remittance__reference" IS NOT NULL AND "cash_drawer_remittance__recorded_by" IS NOT NULL AND "cash_drawer_remittance__idempotency_key" IS NOT NULL AND "cash_drawer_remittance__created_at" IS NOT NULL AND "cash_drawer_remittance__full_sweep" IS NOT NULL)),
    CONSTRAINT "lab_excluded_cash_drawer_remittance" CHECK ((kind = 'cash_drawer_remittance') OR ("cash_drawer_remittance__id" IS NULL AND "cash_drawer_remittance__account_id" IS NULL AND "cash_drawer_remittance__branch_id" IS NULL AND "cash_drawer_remittance__occurred_at" IS NULL AND "cash_drawer_remittance__amount" IS NULL AND "cash_drawer_remittance__reason" IS NULL AND "cash_drawer_remittance__reference" IS NULL AND "cash_drawer_remittance__recorded_by" IS NULL AND "cash_drawer_remittance__idempotency_key" IS NULL AND "cash_drawer_remittance__created_at" IS NULL AND "cash_drawer_remittance__balance_before" IS NULL AND "cash_drawer_remittance__full_sweep" IS NULL AND "cash_drawer_remittance__source_business_date" IS NULL)),
    "shift_cash_dispatch__id" uuid,
    "shift_cash_dispatch__branch_id" uuid,
    "shift_cash_dispatch__business_date" date,
    "shift_cash_dispatch__shift_number" smallint,
    "shift_cash_dispatch__expected_amount" numeric(18,0),
    "shift_cash_dispatch__actual_amount" numeric(18,0),
    "shift_cash_dispatch__variance" numeric(18,0) GENERATED ALWAYS AS (CASE WHEN kind = 'shift_cash_dispatch' THEN ("shift_cash_dispatch__actual_amount" - "shift_cash_dispatch__expected_amount") END) STORED,
    "shift_cash_dispatch__source_revision" uuid,
    "shift_cash_dispatch__source_snapshot" jsonb,
    "shift_cash_dispatch__note" text,
    "shift_cash_dispatch__status" character varying(20),
    "shift_cash_dispatch__handed_by" uuid,
    "shift_cash_dispatch__handed_at" timestamp with time zone,
    "shift_cash_dispatch__resolved_by" uuid,
    "shift_cash_dispatch__resolved_at" timestamp with time zone,
    "shift_cash_dispatch__resolution" text,
    CONSTRAINT "lab_required_shift_cash_dispatch" CHECK (NOT (kind = 'shift_cash_dispatch') OR ("shift_cash_dispatch__id" IS NOT NULL AND "shift_cash_dispatch__branch_id" IS NOT NULL AND "shift_cash_dispatch__business_date" IS NOT NULL AND "shift_cash_dispatch__shift_number" IS NOT NULL AND "shift_cash_dispatch__expected_amount" IS NOT NULL AND "shift_cash_dispatch__actual_amount" IS NOT NULL AND "shift_cash_dispatch__source_revision" IS NOT NULL AND "shift_cash_dispatch__source_snapshot" IS NOT NULL AND "shift_cash_dispatch__note" IS NOT NULL AND "shift_cash_dispatch__status" IS NOT NULL AND "shift_cash_dispatch__handed_by" IS NOT NULL AND "shift_cash_dispatch__handed_at" IS NOT NULL AND "shift_cash_dispatch__resolution" IS NOT NULL)),
    CONSTRAINT "lab_excluded_shift_cash_dispatch" CHECK ((kind = 'shift_cash_dispatch') OR ("shift_cash_dispatch__id" IS NULL AND "shift_cash_dispatch__branch_id" IS NULL AND "shift_cash_dispatch__business_date" IS NULL AND "shift_cash_dispatch__shift_number" IS NULL AND "shift_cash_dispatch__expected_amount" IS NULL AND "shift_cash_dispatch__actual_amount" IS NULL AND "shift_cash_dispatch__variance" IS NULL AND "shift_cash_dispatch__source_revision" IS NULL AND "shift_cash_dispatch__source_snapshot" IS NULL AND "shift_cash_dispatch__note" IS NULL AND "shift_cash_dispatch__status" IS NULL AND "shift_cash_dispatch__handed_by" IS NULL AND "shift_cash_dispatch__handed_at" IS NULL AND "shift_cash_dispatch__resolved_by" IS NULL AND "shift_cash_dispatch__resolved_at" IS NULL AND "shift_cash_dispatch__resolution" IS NULL)),
    "shift_cash_handover__id" uuid,
    "shift_cash_handover__branch_id" uuid,
    "shift_cash_handover__business_date" date,
    "shift_cash_handover__shift_number" smallint,
    "shift_cash_handover__expected_amount" numeric(18,0),
    "shift_cash_handover__actual_amount" numeric(18,0),
    "shift_cash_handover__variance" numeric(18,0) GENERATED ALWAYS AS (CASE WHEN kind = 'shift_cash_handover' THEN ("shift_cash_handover__actual_amount" - "shift_cash_handover__expected_amount") END) STORED,
    "shift_cash_handover__source_revision" uuid,
    "shift_cash_handover__source_snapshot" jsonb,
    "shift_cash_handover__note" text,
    "shift_cash_handover__status" character varying(20),
    "shift_cash_handover__received_by" uuid,
    "shift_cash_handover__received_at" timestamp with time zone,
    "shift_cash_handover__resolved_by" uuid,
    "shift_cash_handover__resolved_at" timestamp with time zone,
    "shift_cash_handover__resolution" text,
    CONSTRAINT "lab_required_shift_cash_handover" CHECK (NOT (kind = 'shift_cash_handover') OR ("shift_cash_handover__id" IS NOT NULL AND "shift_cash_handover__branch_id" IS NOT NULL AND "shift_cash_handover__business_date" IS NOT NULL AND "shift_cash_handover__shift_number" IS NOT NULL AND "shift_cash_handover__expected_amount" IS NOT NULL AND "shift_cash_handover__actual_amount" IS NOT NULL AND "shift_cash_handover__source_revision" IS NOT NULL AND "shift_cash_handover__source_snapshot" IS NOT NULL AND "shift_cash_handover__note" IS NOT NULL AND "shift_cash_handover__status" IS NOT NULL AND "shift_cash_handover__received_by" IS NOT NULL AND "shift_cash_handover__received_at" IS NOT NULL AND "shift_cash_handover__resolution" IS NOT NULL)),
    CONSTRAINT "lab_excluded_shift_cash_handover" CHECK ((kind = 'shift_cash_handover') OR ("shift_cash_handover__id" IS NULL AND "shift_cash_handover__branch_id" IS NULL AND "shift_cash_handover__business_date" IS NULL AND "shift_cash_handover__shift_number" IS NULL AND "shift_cash_handover__expected_amount" IS NULL AND "shift_cash_handover__actual_amount" IS NULL AND "shift_cash_handover__variance" IS NULL AND "shift_cash_handover__source_revision" IS NULL AND "shift_cash_handover__source_snapshot" IS NULL AND "shift_cash_handover__note" IS NULL AND "shift_cash_handover__status" IS NULL AND "shift_cash_handover__received_by" IS NULL AND "shift_cash_handover__received_at" IS NULL AND "shift_cash_handover__resolved_by" IS NULL AND "shift_cash_handover__resolved_at" IS NULL AND "shift_cash_handover__resolution" IS NULL))
);
CREATE TABLE "gcmb_store"."fund_transfer_record" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_fund_transfer_record" CHECK (kind IN ('fund_transfer', 'finance_fund_transfer')),
    "fund_transfer__id" uuid,
    "fund_transfer__from_account_id" uuid,
    "fund_transfer__to_account_id" uuid,
    "fund_transfer__kind" character varying(20),
    "fund_transfer__amount" numeric(18,0),
    "fund_transfer__status" character varying(20),
    "fund_transfer__occurred_at" timestamp with time zone,
    "fund_transfer__external_reference" character varying(200),
    "fund_transfer__processed_by" uuid,
    "fund_transfer__idempotency_key" character varying(100),
    "fund_transfer__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_fund_transfer" CHECK (NOT (kind = 'fund_transfer') OR ("fund_transfer__id" IS NOT NULL AND "fund_transfer__to_account_id" IS NOT NULL AND "fund_transfer__kind" IS NOT NULL AND "fund_transfer__amount" IS NOT NULL AND "fund_transfer__status" IS NOT NULL AND "fund_transfer__processed_by" IS NOT NULL AND "fund_transfer__idempotency_key" IS NOT NULL AND "fund_transfer__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_fund_transfer" CHECK ((kind = 'fund_transfer') OR ("fund_transfer__id" IS NULL AND "fund_transfer__from_account_id" IS NULL AND "fund_transfer__to_account_id" IS NULL AND "fund_transfer__kind" IS NULL AND "fund_transfer__amount" IS NULL AND "fund_transfer__status" IS NULL AND "fund_transfer__occurred_at" IS NULL AND "fund_transfer__external_reference" IS NULL AND "fund_transfer__processed_by" IS NULL AND "fund_transfer__idempotency_key" IS NULL AND "fund_transfer__created_at" IS NULL)),
    "finance_fund_transfer__id" uuid,
    "finance_fund_transfer__code" character varying(40),
    "finance_fund_transfer__amount" numeric(14,2),
    "finance_fund_transfer__sent_on" date,
    "finance_fund_transfer__transfer_reference" character varying(200),
    "finance_fund_transfer__sent_by" uuid,
    "finance_fund_transfer__sent_at" timestamp with time zone,
    "finance_fund_transfer__received_by" uuid,
    "finance_fund_transfer__received_at" timestamp with time zone,
    "finance_fund_transfer__status" character varying(24),
    CONSTRAINT "lab_required_finance_fund_transfer" CHECK (NOT (kind = 'finance_fund_transfer') OR ("finance_fund_transfer__id" IS NOT NULL AND "finance_fund_transfer__code" IS NOT NULL AND "finance_fund_transfer__amount" IS NOT NULL AND "finance_fund_transfer__sent_on" IS NOT NULL AND "finance_fund_transfer__sent_by" IS NOT NULL AND "finance_fund_transfer__sent_at" IS NOT NULL AND "finance_fund_transfer__status" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_fund_transfer" CHECK ((kind = 'finance_fund_transfer') OR ("finance_fund_transfer__id" IS NULL AND "finance_fund_transfer__code" IS NULL AND "finance_fund_transfer__amount" IS NULL AND "finance_fund_transfer__sent_on" IS NULL AND "finance_fund_transfer__transfer_reference" IS NULL AND "finance_fund_transfer__sent_by" IS NULL AND "finance_fund_transfer__sent_at" IS NULL AND "finance_fund_transfer__received_by" IS NULL AND "finance_fund_transfer__received_at" IS NULL AND "finance_fund_transfer__status" IS NULL))
);
CREATE TABLE "gcmb_store"."expense_record" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_expense_record" CHECK (kind IN ('expense', 'finance_expense_request', 'finance_recurring_expense', 'finance_recurring_expense_period')),
    "expense__id" uuid,
    "expense__branch_id" uuid,
    "expense__code" character varying(60),
    "expense__category_id" uuid,
    "expense__class_snapshot" character varying(10),
    "expense__kind" character varying(20),
    "expense__payment_source" character varying(20),
    "expense__personal_payer_id" uuid,
    "expense__requested_by" uuid,
    "expense__recipient_name" character varying(200),
    "expense__recipient_bank" character varying(200),
    "expense__recipient_account" character varying(60),
    "expense__reason" text,
    "expense__amount" numeric(18,0),
    "expense__approved_amount" numeric(18,0),
    "expense__recognized_on" date,
    "expense__approval_threshold_snapshot" numeric(18,0),
    "expense__status" character varying(20),
    "expense__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_expense" CHECK (NOT (kind = 'expense') OR ("expense__id" IS NOT NULL AND "expense__branch_id" IS NOT NULL AND "expense__code" IS NOT NULL AND "expense__category_id" IS NOT NULL AND "expense__class_snapshot" IS NOT NULL AND "expense__kind" IS NOT NULL AND "expense__payment_source" IS NOT NULL AND "expense__requested_by" IS NOT NULL AND "expense__recipient_name" IS NOT NULL AND "expense__reason" IS NOT NULL AND "expense__amount" IS NOT NULL AND "expense__recognized_on" IS NOT NULL AND "expense__approval_threshold_snapshot" IS NOT NULL AND "expense__status" IS NOT NULL AND "expense__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_expense" CHECK ((kind = 'expense') OR ("expense__id" IS NULL AND "expense__branch_id" IS NULL AND "expense__code" IS NULL AND "expense__category_id" IS NULL AND "expense__class_snapshot" IS NULL AND "expense__kind" IS NULL AND "expense__payment_source" IS NULL AND "expense__personal_payer_id" IS NULL AND "expense__requested_by" IS NULL AND "expense__recipient_name" IS NULL AND "expense__recipient_bank" IS NULL AND "expense__recipient_account" IS NULL AND "expense__reason" IS NULL AND "expense__amount" IS NULL AND "expense__approved_amount" IS NULL AND "expense__recognized_on" IS NULL AND "expense__approval_threshold_snapshot" IS NULL AND "expense__status" IS NULL AND "expense__created_at" IS NULL)),
    "finance_expense_request__id" uuid,
    "finance_expense_request__code" character varying(40),
    "finance_expense_request__kind" character varying(20),
    "finance_expense_request__branch_id" uuid,
    "finance_expense_request__category_id" uuid,
    "finance_expense_request__amount" numeric(14,2),
    "finance_expense_request__expense_on" date,
    "finance_expense_request__description" character varying(1000),
    "finance_expense_request__beneficiary_name" character varying(160),
    "finance_expense_request__bank_account" character varying(80),
    "finance_expense_request__bank_name" character varying(120),
    "finance_expense_request__requested_by" uuid,
    "finance_expense_request__requested_at" timestamp with time zone,
    "finance_expense_request__status" character varying(32),
    "finance_expense_request__accountant_reviewed_by" uuid,
    "finance_expense_request__accountant_reviewed_at" timestamp with time zone,
    "finance_expense_request__head_office_reviewed_by" uuid,
    "finance_expense_request__head_office_reviewed_at" timestamp with time zone,
    "finance_expense_request__paid_by" uuid,
    "finance_expense_request__paid_at" timestamp with time zone,
    "finance_expense_request__paid_reference" character varying(200),
    "finance_expense_request__category_type" character varying(5),
    "finance_expense_request__recognition_mode" character varying(12),
    "finance_expense_request__allocation_months" integer,
    "finance_expense_request__allocation_start" date,
    "finance_expense_request__origin" character varying(24),
    "finance_expense_request__idempotency_key" uuid,
    "finance_expense_request__payment_method" character varying(8),
    "finance_expense_request__paid_payment_method" character varying(8),
    "finance_expense_request__approval_threshold_amount" numeric(14,0),
    CONSTRAINT "lab_required_finance_expense_request" CHECK (NOT (kind = 'finance_expense_request') OR ("finance_expense_request__id" IS NOT NULL AND "finance_expense_request__code" IS NOT NULL AND "finance_expense_request__kind" IS NOT NULL AND "finance_expense_request__branch_id" IS NOT NULL AND "finance_expense_request__category_id" IS NOT NULL AND "finance_expense_request__amount" IS NOT NULL AND "finance_expense_request__expense_on" IS NOT NULL AND "finance_expense_request__description" IS NOT NULL AND "finance_expense_request__beneficiary_name" IS NOT NULL AND "finance_expense_request__bank_account" IS NOT NULL AND "finance_expense_request__bank_name" IS NOT NULL AND "finance_expense_request__requested_by" IS NOT NULL AND "finance_expense_request__requested_at" IS NOT NULL AND "finance_expense_request__status" IS NOT NULL AND "finance_expense_request__category_type" IS NOT NULL AND "finance_expense_request__recognition_mode" IS NOT NULL AND "finance_expense_request__origin" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_expense_request" CHECK ((kind = 'finance_expense_request') OR ("finance_expense_request__id" IS NULL AND "finance_expense_request__code" IS NULL AND "finance_expense_request__kind" IS NULL AND "finance_expense_request__branch_id" IS NULL AND "finance_expense_request__category_id" IS NULL AND "finance_expense_request__amount" IS NULL AND "finance_expense_request__expense_on" IS NULL AND "finance_expense_request__description" IS NULL AND "finance_expense_request__beneficiary_name" IS NULL AND "finance_expense_request__bank_account" IS NULL AND "finance_expense_request__bank_name" IS NULL AND "finance_expense_request__requested_by" IS NULL AND "finance_expense_request__requested_at" IS NULL AND "finance_expense_request__status" IS NULL AND "finance_expense_request__accountant_reviewed_by" IS NULL AND "finance_expense_request__accountant_reviewed_at" IS NULL AND "finance_expense_request__head_office_reviewed_by" IS NULL AND "finance_expense_request__head_office_reviewed_at" IS NULL AND "finance_expense_request__paid_by" IS NULL AND "finance_expense_request__paid_at" IS NULL AND "finance_expense_request__paid_reference" IS NULL AND "finance_expense_request__category_type" IS NULL AND "finance_expense_request__recognition_mode" IS NULL AND "finance_expense_request__allocation_months" IS NULL AND "finance_expense_request__allocation_start" IS NULL AND "finance_expense_request__origin" IS NULL AND "finance_expense_request__idempotency_key" IS NULL AND "finance_expense_request__payment_method" IS NULL AND "finance_expense_request__paid_payment_method" IS NULL AND "finance_expense_request__approval_threshold_amount" IS NULL)),
    "finance_recurring_expense__id" uuid,
    "finance_recurring_expense__branch_id" uuid,
    "finance_recurring_expense__category_id" uuid,
    "finance_recurring_expense__beneficiary_name" character varying(160),
    "finance_recurring_expense__bank_account" character varying(80),
    "finance_recurring_expense__bank_name" character varying(120),
    "finance_recurring_expense__due_day" smallint,
    "finance_recurring_expense__monthly_amount" numeric,
    "finance_recurring_expense__expected_amount" numeric,
    "finance_recurring_expense__expense_belongs_to" character varying(16),
    "finance_recurring_expense__start_month" date,
    "finance_recurring_expense__end_month" date,
    "finance_recurring_expense__reminder_days" smallint,
    "finance_recurring_expense__status" character varying(12),
    "finance_recurring_expense__created_by" uuid,
    "finance_recurring_expense__updated_by" uuid,
    "finance_recurring_expense__created_at" timestamp with time zone,
    "finance_recurring_expense__updated_at" timestamp with time zone,
    "finance_recurring_expense__terminated_at" timestamp with time zone,
    CONSTRAINT "lab_required_finance_recurring_expense" CHECK (NOT (kind = 'finance_recurring_expense') OR ("finance_recurring_expense__id" IS NOT NULL AND "finance_recurring_expense__branch_id" IS NOT NULL AND "finance_recurring_expense__category_id" IS NOT NULL AND "finance_recurring_expense__beneficiary_name" IS NOT NULL AND "finance_recurring_expense__bank_account" IS NOT NULL AND "finance_recurring_expense__bank_name" IS NOT NULL AND "finance_recurring_expense__due_day" IS NOT NULL AND "finance_recurring_expense__expense_belongs_to" IS NOT NULL AND "finance_recurring_expense__start_month" IS NOT NULL AND "finance_recurring_expense__reminder_days" IS NOT NULL AND "finance_recurring_expense__status" IS NOT NULL AND "finance_recurring_expense__created_by" IS NOT NULL AND "finance_recurring_expense__updated_by" IS NOT NULL AND "finance_recurring_expense__created_at" IS NOT NULL AND "finance_recurring_expense__updated_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_recurring_expense" CHECK ((kind = 'finance_recurring_expense') OR ("finance_recurring_expense__id" IS NULL AND "finance_recurring_expense__branch_id" IS NULL AND "finance_recurring_expense__category_id" IS NULL AND "finance_recurring_expense__beneficiary_name" IS NULL AND "finance_recurring_expense__bank_account" IS NULL AND "finance_recurring_expense__bank_name" IS NULL AND "finance_recurring_expense__due_day" IS NULL AND "finance_recurring_expense__monthly_amount" IS NULL AND "finance_recurring_expense__expected_amount" IS NULL AND "finance_recurring_expense__expense_belongs_to" IS NULL AND "finance_recurring_expense__start_month" IS NULL AND "finance_recurring_expense__end_month" IS NULL AND "finance_recurring_expense__reminder_days" IS NULL AND "finance_recurring_expense__status" IS NULL AND "finance_recurring_expense__created_by" IS NULL AND "finance_recurring_expense__updated_by" IS NULL AND "finance_recurring_expense__created_at" IS NULL AND "finance_recurring_expense__updated_at" IS NULL AND "finance_recurring_expense__terminated_at" IS NULL)),
    "finance_recurring_expense_period__id" uuid,
    "finance_recurring_expense_period__recurring_id" uuid,
    "finance_recurring_expense_period__period_month" date,
    "finance_recurring_expense_period__due_date" date,
    "finance_recurring_expense_period__branch_id" uuid,
    "finance_recurring_expense_period__category_id" uuid,
    "finance_recurring_expense_period__beneficiary_name" character varying(160),
    "finance_recurring_expense_period__bank_account" character varying(80),
    "finance_recurring_expense_period__bank_name" character varying(120),
    "finance_recurring_expense_period__amount" numeric,
    "finance_recurring_expense_period__default_amount" numeric,
    "finance_recurring_expense_period__expected_amount" numeric,
    "finance_recurring_expense_period__reminder_days" smallint,
    "finance_recurring_expense_period__status" character varying(12),
    "finance_recurring_expense_period__request_id" uuid,
    "finance_recurring_expense_period__skip_reason" character varying(1000),
    "finance_recurring_expense_period__created_at" timestamp with time zone,
    "finance_recurring_expense_period__updated_at" timestamp with time zone,
    CONSTRAINT "lab_required_finance_recurring_expense_period" CHECK (NOT (kind = 'finance_recurring_expense_period') OR ("finance_recurring_expense_period__id" IS NOT NULL AND "finance_recurring_expense_period__recurring_id" IS NOT NULL AND "finance_recurring_expense_period__period_month" IS NOT NULL AND "finance_recurring_expense_period__due_date" IS NOT NULL AND "finance_recurring_expense_period__branch_id" IS NOT NULL AND "finance_recurring_expense_period__category_id" IS NOT NULL AND "finance_recurring_expense_period__beneficiary_name" IS NOT NULL AND "finance_recurring_expense_period__bank_account" IS NOT NULL AND "finance_recurring_expense_period__bank_name" IS NOT NULL AND "finance_recurring_expense_period__reminder_days" IS NOT NULL AND "finance_recurring_expense_period__status" IS NOT NULL AND "finance_recurring_expense_period__created_at" IS NOT NULL AND "finance_recurring_expense_period__updated_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_recurring_expense_period" CHECK ((kind = 'finance_recurring_expense_period') OR ("finance_recurring_expense_period__id" IS NULL AND "finance_recurring_expense_period__recurring_id" IS NULL AND "finance_recurring_expense_period__period_month" IS NULL AND "finance_recurring_expense_period__due_date" IS NULL AND "finance_recurring_expense_period__branch_id" IS NULL AND "finance_recurring_expense_period__category_id" IS NULL AND "finance_recurring_expense_period__beneficiary_name" IS NULL AND "finance_recurring_expense_period__bank_account" IS NULL AND "finance_recurring_expense_period__bank_name" IS NULL AND "finance_recurring_expense_period__amount" IS NULL AND "finance_recurring_expense_period__default_amount" IS NULL AND "finance_recurring_expense_period__expected_amount" IS NULL AND "finance_recurring_expense_period__reminder_days" IS NULL AND "finance_recurring_expense_period__status" IS NULL AND "finance_recurring_expense_period__request_id" IS NULL AND "finance_recurring_expense_period__skip_reason" IS NULL AND "finance_recurring_expense_period__created_at" IS NULL AND "finance_recurring_expense_period__updated_at" IS NULL))
);
CREATE TABLE "gcmb_store"."expense_detail" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_expense_detail" CHECK (kind IN ('expense_line', 'expense_approval', 'expense_payment', 'finance_expense_allocation', 'finance_request_stock_receipt')),
    "expense_line__id" uuid,
    "expense_line__expense_id" uuid,
    "expense_line__description" character varying(200),
    "expense_line__quantity" numeric(18,3),
    "expense_line__unit_price" numeric(18,0),
    "expense_line__amount" numeric(18,0),
    "expense_line__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_expense_line" CHECK (NOT (kind = 'expense_line') OR ("expense_line__id" IS NOT NULL AND "expense_line__expense_id" IS NOT NULL AND "expense_line__description" IS NOT NULL AND "expense_line__quantity" IS NOT NULL AND "expense_line__unit_price" IS NOT NULL AND "expense_line__amount" IS NOT NULL AND "expense_line__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_expense_line" CHECK ((kind = 'expense_line') OR ("expense_line__id" IS NULL AND "expense_line__expense_id" IS NULL AND "expense_line__description" IS NULL AND "expense_line__quantity" IS NULL AND "expense_line__unit_price" IS NULL AND "expense_line__amount" IS NULL AND "expense_line__created_at" IS NULL)),
    "expense_approval__id" uuid,
    "expense_approval__expense_id" uuid,
    "expense_approval__actor_id" uuid,
    "expense_approval__role_snapshot" character varying(60),
    "expense_approval__decision" character varying(20),
    "expense_approval__approved_amount" numeric(18,0),
    "expense_approval__note" text,
    "expense_approval__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_expense_approval" CHECK (NOT (kind = 'expense_approval') OR ("expense_approval__id" IS NOT NULL AND "expense_approval__expense_id" IS NOT NULL AND "expense_approval__actor_id" IS NOT NULL AND "expense_approval__role_snapshot" IS NOT NULL AND "expense_approval__decision" IS NOT NULL AND "expense_approval__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_expense_approval" CHECK ((kind = 'expense_approval') OR ("expense_approval__id" IS NULL AND "expense_approval__expense_id" IS NULL AND "expense_approval__actor_id" IS NULL AND "expense_approval__role_snapshot" IS NULL AND "expense_approval__decision" IS NULL AND "expense_approval__approved_amount" IS NULL AND "expense_approval__note" IS NULL AND "expense_approval__created_at" IS NULL)),
    "expense_payment__id" uuid,
    "expense_payment__expense_id" uuid,
    "expense_payment__account_id" uuid,
    "expense_payment__amount" numeric(18,0),
    "expense_payment__status" character varying(20),
    "expense_payment__external_reference" character varying(200),
    "expense_payment__paid_at" timestamp with time zone,
    "expense_payment__processed_by" uuid,
    "expense_payment__idempotency_key" character varying(100),
    "expense_payment__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_expense_payment" CHECK (NOT (kind = 'expense_payment') OR ("expense_payment__id" IS NOT NULL AND "expense_payment__expense_id" IS NOT NULL AND "expense_payment__account_id" IS NOT NULL AND "expense_payment__amount" IS NOT NULL AND "expense_payment__status" IS NOT NULL AND "expense_payment__processed_by" IS NOT NULL AND "expense_payment__idempotency_key" IS NOT NULL AND "expense_payment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_expense_payment" CHECK ((kind = 'expense_payment') OR ("expense_payment__id" IS NULL AND "expense_payment__expense_id" IS NULL AND "expense_payment__account_id" IS NULL AND "expense_payment__amount" IS NULL AND "expense_payment__status" IS NULL AND "expense_payment__external_reference" IS NULL AND "expense_payment__paid_at" IS NULL AND "expense_payment__processed_by" IS NULL AND "expense_payment__idempotency_key" IS NULL AND "expense_payment__created_at" IS NULL)),
    "finance_expense_allocation__id" uuid,
    "finance_expense_allocation__request_id" uuid,
    "finance_expense_allocation__branch_id" uuid,
    "finance_expense_allocation__category_id" uuid,
    "finance_expense_allocation__period_month" date,
    "finance_expense_allocation__seq" integer,
    "finance_expense_allocation__amount" bigint,
    "finance_expense_allocation__status" character varying(12),
    "finance_expense_allocation__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_finance_expense_allocation" CHECK (NOT (kind = 'finance_expense_allocation') OR ("finance_expense_allocation__id" IS NOT NULL AND "finance_expense_allocation__request_id" IS NOT NULL AND "finance_expense_allocation__branch_id" IS NOT NULL AND "finance_expense_allocation__category_id" IS NOT NULL AND "finance_expense_allocation__period_month" IS NOT NULL AND "finance_expense_allocation__seq" IS NOT NULL AND "finance_expense_allocation__amount" IS NOT NULL AND "finance_expense_allocation__status" IS NOT NULL AND "finance_expense_allocation__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_expense_allocation" CHECK ((kind = 'finance_expense_allocation') OR ("finance_expense_allocation__id" IS NULL AND "finance_expense_allocation__request_id" IS NULL AND "finance_expense_allocation__branch_id" IS NULL AND "finance_expense_allocation__category_id" IS NULL AND "finance_expense_allocation__period_month" IS NULL AND "finance_expense_allocation__seq" IS NULL AND "finance_expense_allocation__amount" IS NULL AND "finance_expense_allocation__status" IS NULL AND "finance_expense_allocation__created_at" IS NULL)),
    "finance_request_stock_receipt__request_id" uuid,
    "finance_request_stock_receipt__receipt_id" uuid,
    "finance_request_stock_receipt__amount" numeric(14,2),
    "finance_request_stock_receipt__active" boolean,
    CONSTRAINT "lab_required_finance_request_stock_receipt" CHECK (NOT (kind = 'finance_request_stock_receipt') OR ("finance_request_stock_receipt__request_id" IS NOT NULL AND "finance_request_stock_receipt__receipt_id" IS NOT NULL AND "finance_request_stock_receipt__amount" IS NOT NULL AND "finance_request_stock_receipt__active" IS NOT NULL)),
    CONSTRAINT "lab_excluded_finance_request_stock_receipt" CHECK ((kind = 'finance_request_stock_receipt') OR ("finance_request_stock_receipt__request_id" IS NULL AND "finance_request_stock_receipt__receipt_id" IS NULL AND "finance_request_stock_receipt__amount" IS NULL AND "finance_request_stock_receipt__active" IS NULL))
);
CREATE TABLE "gcmb_store"."ledger_transaction" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_ledger_transaction" CHECK (kind IN ('financial_transaction', 'business_adjustment')),
    "financial_transaction__id" uuid,
    "financial_transaction__period_id" uuid,
    "financial_transaction__booking_date" date,
    "financial_transaction__occurred_at" timestamp with time zone,
    "financial_transaction__kind" character varying(25),
    "financial_transaction__payment_id" uuid,
    "financial_transaction__refund_id" uuid,
    "financial_transaction__expense_payment_id" uuid,
    "financial_transaction__salary_payment_id" uuid,
    "financial_transaction__salary_advance_id" uuid,
    "financial_transaction__fund_transfer_id" uuid,
    "financial_transaction__adjusts_transaction_id" uuid,
    "financial_transaction__reason" text,
    "financial_transaction__created_by" uuid,
    "financial_transaction__idempotency_key" character varying(100),
    "financial_transaction__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_financial_transaction" CHECK (NOT (kind = 'financial_transaction') OR ("financial_transaction__id" IS NOT NULL AND "financial_transaction__period_id" IS NOT NULL AND "financial_transaction__booking_date" IS NOT NULL AND "financial_transaction__occurred_at" IS NOT NULL AND "financial_transaction__kind" IS NOT NULL AND "financial_transaction__reason" IS NOT NULL AND "financial_transaction__idempotency_key" IS NOT NULL AND "financial_transaction__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_financial_transaction" CHECK ((kind = 'financial_transaction') OR ("financial_transaction__id" IS NULL AND "financial_transaction__period_id" IS NULL AND "financial_transaction__booking_date" IS NULL AND "financial_transaction__occurred_at" IS NULL AND "financial_transaction__kind" IS NULL AND "financial_transaction__payment_id" IS NULL AND "financial_transaction__refund_id" IS NULL AND "financial_transaction__expense_payment_id" IS NULL AND "financial_transaction__salary_payment_id" IS NULL AND "financial_transaction__salary_advance_id" IS NULL AND "financial_transaction__fund_transfer_id" IS NULL AND "financial_transaction__adjusts_transaction_id" IS NULL AND "financial_transaction__reason" IS NULL AND "financial_transaction__created_by" IS NULL AND "financial_transaction__idempotency_key" IS NULL AND "financial_transaction__created_at" IS NULL)),
    "business_adjustment__id" uuid,
    "business_adjustment__period_id" uuid,
    "business_adjustment__branch_id" uuid,
    "business_adjustment__bill_id" uuid,
    "business_adjustment__expense_id" uuid,
    "business_adjustment__amount_signed" numeric(18,0),
    "business_adjustment__reason" text,
    "business_adjustment__created_by" uuid,
    "business_adjustment__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_business_adjustment" CHECK (NOT (kind = 'business_adjustment') OR ("business_adjustment__id" IS NOT NULL AND "business_adjustment__period_id" IS NOT NULL AND "business_adjustment__branch_id" IS NOT NULL AND "business_adjustment__amount_signed" IS NOT NULL AND "business_adjustment__reason" IS NOT NULL AND "business_adjustment__created_by" IS NOT NULL AND "business_adjustment__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_business_adjustment" CHECK ((kind = 'business_adjustment') OR ("business_adjustment__id" IS NULL AND "business_adjustment__period_id" IS NULL AND "business_adjustment__branch_id" IS NULL AND "business_adjustment__bill_id" IS NULL AND "business_adjustment__expense_id" IS NULL AND "business_adjustment__amount_signed" IS NULL AND "business_adjustment__reason" IS NULL AND "business_adjustment__created_by" IS NULL AND "business_adjustment__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."financial_entry" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_financial_entry" CHECK (kind IN ('financial_entry')),
    "financial_entry__id" uuid,
    "financial_entry__transaction_id" uuid,
    "financial_entry__account_id" uuid,
    "financial_entry__branch_id" uuid,
    "financial_entry__amount_signed" numeric(18,0),
    "financial_entry__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_financial_entry" CHECK (NOT (kind = 'financial_entry') OR ("financial_entry__id" IS NOT NULL AND "financial_entry__transaction_id" IS NOT NULL AND "financial_entry__account_id" IS NOT NULL AND "financial_entry__amount_signed" IS NOT NULL AND "financial_entry__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_financial_entry" CHECK ((kind = 'financial_entry') OR ("financial_entry__id" IS NULL AND "financial_entry__transaction_id" IS NULL AND "financial_entry__account_id" IS NULL AND "financial_entry__branch_id" IS NULL AND "financial_entry__amount_signed" IS NULL AND "financial_entry__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."report_io" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_report_io" CHECK (kind IN ('source_import_batch', 'source_import_record', 'export_job')),
    "source_import_batch__id" uuid,
    "source_import_batch__branch_id" uuid,
    "source_import_batch__source_system" character varying(40),
    "source_import_batch__source_file" text,
    "source_import_batch__source_sha256" character(64),
    "source_import_batch__period_start" date,
    "source_import_batch__period_end" date,
    "source_import_batch__row_count" integer,
    "source_import_batch__imported_at" timestamp with time zone,
    CONSTRAINT "lab_required_source_import_batch" CHECK (NOT (kind = 'source_import_batch') OR ("source_import_batch__id" IS NOT NULL AND "source_import_batch__branch_id" IS NOT NULL AND "source_import_batch__source_system" IS NOT NULL AND "source_import_batch__source_file" IS NOT NULL AND "source_import_batch__source_sha256" IS NOT NULL AND "source_import_batch__period_start" IS NOT NULL AND "source_import_batch__period_end" IS NOT NULL AND "source_import_batch__row_count" IS NOT NULL AND "source_import_batch__imported_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_source_import_batch" CHECK ((kind = 'source_import_batch') OR ("source_import_batch__id" IS NULL AND "source_import_batch__branch_id" IS NULL AND "source_import_batch__source_system" IS NULL AND "source_import_batch__source_file" IS NULL AND "source_import_batch__source_sha256" IS NULL AND "source_import_batch__period_start" IS NULL AND "source_import_batch__period_end" IS NULL AND "source_import_batch__row_count" IS NULL AND "source_import_batch__imported_at" IS NULL)),
    "source_import_record__id" uuid,
    "source_import_record__batch_id" uuid,
    "source_import_record__branch_id" uuid,
    "source_import_record__record_type" character varying(40),
    "source_import_record__source_sheet" text,
    "source_import_record__source_row" integer,
    "source_import_record__business_date" date,
    "source_import_record__source_key" text,
    "source_import_record__payload" jsonb,
    "source_import_record__imported_at" timestamp with time zone,
    CONSTRAINT "lab_required_source_import_record" CHECK (NOT (kind = 'source_import_record') OR ("source_import_record__id" IS NOT NULL AND "source_import_record__batch_id" IS NOT NULL AND "source_import_record__branch_id" IS NOT NULL AND "source_import_record__record_type" IS NOT NULL AND "source_import_record__source_sheet" IS NOT NULL AND "source_import_record__source_row" IS NOT NULL AND "source_import_record__business_date" IS NOT NULL AND "source_import_record__payload" IS NOT NULL AND "source_import_record__imported_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_source_import_record" CHECK ((kind = 'source_import_record') OR ("source_import_record__id" IS NULL AND "source_import_record__batch_id" IS NULL AND "source_import_record__branch_id" IS NULL AND "source_import_record__record_type" IS NULL AND "source_import_record__source_sheet" IS NULL AND "source_import_record__source_row" IS NULL AND "source_import_record__business_date" IS NULL AND "source_import_record__source_key" IS NULL AND "source_import_record__payload" IS NULL AND "source_import_record__imported_at" IS NULL)),
    "export_job__id" uuid,
    "export_job__kind" character varying(25),
    "export_job__payroll_period_id" uuid,
    "export_job__requested_by" uuid,
    "export_job__filters" jsonb,
    "export_job__status" character varying(20),
    "export_job__attachment_id" uuid,
    "export_job__completed_at" timestamp with time zone,
    "export_job__created_at" timestamp with time zone,
    CONSTRAINT "lab_required_export_job" CHECK (NOT (kind = 'export_job') OR ("export_job__id" IS NOT NULL AND "export_job__kind" IS NOT NULL AND "export_job__requested_by" IS NOT NULL AND "export_job__filters" IS NOT NULL AND "export_job__status" IS NOT NULL AND "export_job__created_at" IS NOT NULL)),
    CONSTRAINT "lab_excluded_export_job" CHECK ((kind = 'export_job') OR ("export_job__id" IS NULL AND "export_job__kind" IS NULL AND "export_job__payroll_period_id" IS NULL AND "export_job__requested_by" IS NULL AND "export_job__filters" IS NULL AND "export_job__status" IS NULL AND "export_job__attachment_id" IS NULL AND "export_job__completed_at" IS NULL AND "export_job__created_at" IS NULL))
);
CREATE TABLE "gcmb_store"."equipment_asset_code_counter" (
    kind text NOT NULL,
    CONSTRAINT "lab_kind_equipment_asset_code_counter" CHECK (kind IN ('equipment_asset_code_counter')),
    "equipment_asset_code_counter__branch_code" character varying(60),
    "equipment_asset_code_counter__last_number" numeric(53,0),
    CONSTRAINT "lab_required_equipment_asset_code_counter" CHECK (NOT (kind = 'equipment_asset_code_counter') OR ("equipment_asset_code_counter__branch_code" IS NOT NULL AND "equipment_asset_code_counter__last_number" IS NOT NULL)),
    CONSTRAINT "lab_excluded_equipment_asset_code_counter" CHECK ((kind = 'equipment_asset_code_counter') OR ("equipment_asset_code_counter__branch_code" IS NULL AND "equipment_asset_code_counter__last_number" IS NULL))
);

-- 2. Copy every row of every original table
INSERT INTO gcmb_store."branch" (kind, "branch__id", "branch__code", "branch__name", "branch__address", "branch__phone", "branch__timezone", "branch__status", "branch__opened_on", "branch__closed_on", "branch__created_at", "branch__notes", "branch__status_reason", "branch__updated_at")
  SELECT 'branch', "id", "code", "name", "address", "phone", "timezone", "status", "opened_on", "closed_on", "created_at", "notes", "status_reason", "updated_at" FROM gcmb."branch";
INSERT INTO gcmb_store."access_catalog" (kind, "role__id", "role__code", "role__name", "role__created_at")
  SELECT 'role', "id", "code", "name", "created_at" FROM gcmb."role";
INSERT INTO gcmb_store."access_catalog" (kind, "permission__id", "permission__code", "permission__name", "permission__created_at")
  SELECT 'permission', "id", "code", "name", "created_at" FROM gcmb."permission";
INSERT INTO gcmb_store."assignment" (kind, "role_permission__id", "role_permission__role_id", "role_permission__permission_id", "role_permission__scope", "role_permission__created_at")
  SELECT 'role_permission', "id", "role_id", "permission_id", "scope", "created_at" FROM gcmb."role_permission";
INSERT INTO gcmb_store."assignment" (kind, "branch_manager_assignment__branch_id", "branch_manager_assignment__user_id", "branch_manager_assignment__assigned_by", "branch_manager_assignment__assigned_at")
  SELECT 'branch_manager_assignment', "branch_id", "user_id", "assigned_by", "assigned_at" FROM gcmb."branch_manager_assignment";
INSERT INTO gcmb_store."assignment" (kind, "employee_assignment__id", "employee_assignment__employee_id", "employee_assignment__branch_id", "employee_assignment__valid_from", "employee_assignment__valid_to", "employee_assignment__is_branch_manager", "employee_assignment__assigned_by", "employee_assignment__reason", "employee_assignment__created_at")
  SELECT 'employee_assignment', "id", "employee_id", "branch_id", "valid_from", "valid_to", "is_branch_manager", "assigned_by", "reason", "created_at" FROM gcmb."employee_assignment";
INSERT INTO gcmb_store."user_account" (kind, "user_account__id", "user_account__username", "user_account__email", "user_account__password_hash", "user_account__role_id", "user_account__status", "user_account__failed_login_count", "user_account__locked_until", "user_account__last_login_at", "user_account__password_changed_at", "user_account__created_at", "user_account__branch_id")
  SELECT 'user_account', "id", "username", "email", "password_hash", "role_id", "status", "failed_login_count", "locked_until", "last_login_at", "password_changed_at", "created_at", "branch_id" FROM gcmb."user_account";
INSERT INTO gcmb_store."employee" (kind, "employee__id", "employee__code", "employee__user_id", "employee__full_name", "employee__identity_number", "employee__phone", "employee__address", "employee__bank_name", "employee__bank_account", "employee__bank_holder", "employee__hired_on", "employee__resigned_on", "employee__status", "employee__created_at", "employee__position", "employee__contact_email", "employee__notes", "employee__version")
  SELECT 'employee', "id", "code", "user_id", "full_name", "identity_number", "phone", "address", "bank_name", "bank_account", "bank_holder", "hired_on", "resigned_on", "status", "created_at", "position", "contact_email", "notes", "version" FROM gcmb."employee";
INSERT INTO gcmb_store."security_record" (kind, "auth_token__id", "auth_token__user_id", "auth_token__token_hash", "auth_token__kind", "auth_token__expires_at", "auth_token__used_at", "auth_token__revoked_at", "auth_token__created_at", "auth_token__code_hash", "auth_token__failed_attempts", "auth_token__selected_branch_id")
  SELECT 'auth_token', "id", "user_id", "token_hash", "kind", "expires_at", "used_at", "revoked_at", "created_at", "code_hash", "failed_attempts", "selected_branch_id" FROM gcmb."auth_token";
INSERT INTO gcmb_store."security_record" (kind, "auth_rate_limit__bucket_key", "auth_rate_limit__window_start", "auth_rate_limit__attempts")
  SELECT 'auth_rate_limit', "bucket_key", "window_start", "attempts" FROM gcmb."auth_rate_limit";
INSERT INTO gcmb_store."security_record" (kind, "room_qr_session__id", "room_qr_session__booking_id", "room_qr_session__allocation_id", "room_qr_session__token_hash", "room_qr_session__expires_at", "room_qr_session__revoked_at", "room_qr_session__created_at")
  SELECT 'room_qr_session', "id", "booking_id", "allocation_id", "token_hash", "expires_at", "revoked_at", "created_at" FROM gcmb."room_qr_session";
INSERT INTO gcmb_store."activity_history" (kind, "audit_event__id", "audit_event__actor_id", "audit_event__branch_id", "audit_event__action", "audit_event__entity_type", "audit_event__entity_id", "audit_event__before_data", "audit_event__after_data", "audit_event__reason", "audit_event__request_id", "audit_event__created_at")
  SELECT 'audit_event', "id", "actor_id", "branch_id", "action", "entity_type", "entity_id", "before_data", "after_data", "reason", "request_id", "created_at" FROM gcmb."audit_event";
INSERT INTO gcmb_store."activity_history" (kind, "room_operating_status_history__id", "room_operating_status_history__room_id", "room_operating_status_history__branch_id", "room_operating_status_history__previous_status", "room_operating_status_history__new_status", "room_operating_status_history__reason", "room_operating_status_history__expected_ready_at", "room_operating_status_history__changed_by", "room_operating_status_history__changed_at")
  SELECT 'room_operating_status_history', "id", "room_id", "branch_id", "previous_status", "new_status", "reason", "expected_ready_at", "changed_by", "changed_at" FROM gcmb."room_operating_status_history";
INSERT INTO gcmb_store."activity_history" (kind, "booking_event__id", "booking_event__booking_id", "booking_event__actor_id", "booking_event__event_type", "booking_event__reason", "booking_event__details", "booking_event__created_at")
  SELECT 'booking_event', "id", "booking_id", "actor_id", "event_type", "reason", "details", "created_at" FROM gcmb."booking_event";
INSERT INTO gcmb_store."activity_history" (kind, "finance_request_history__id", "finance_request_history__request_id", "finance_request_history__actor_id", "finance_request_history__action", "finance_request_history__note", "finance_request_history__created_at")
  SELECT 'finance_request_history', "id", "request_id", "actor_id", "action", "note", "created_at" FROM gcmb."finance_request_history";
INSERT INTO gcmb_store."activity_history" (kind, "asset_incident_progress__id", "asset_incident_progress__incident_id", "asset_incident_progress__logged_by", "asset_incident_progress__status", "asset_incident_progress__note", "asset_incident_progress__expected_completion_on", "asset_incident_progress__created_at")
  SELECT 'asset_incident_progress', "id", "incident_id", "logged_by", "status", "note", "expected_completion_on", "created_at" FROM gcmb."asset_incident_progress";
INSERT INTO gcmb_store."file_record" (kind, "attachment__id", "attachment__object_key", "attachment__original_name", "attachment__mime_type", "attachment__byte_size", "attachment__sha256", "attachment__uploaded_by", "attachment__created_at")
  SELECT 'attachment', "id", "object_key", "original_name", "mime_type", "byte_size", "sha256", "uploaded_by", "created_at" FROM gcmb."attachment";
INSERT INTO gcmb_store."file_record" (kind, "finance_attachment__id", "finance_attachment__owner_type", "finance_attachment__owner_id", "finance_attachment__kind", "finance_attachment__object_key", "finance_attachment__original_name", "finance_attachment__mime_type", "finance_attachment__byte_size", "finance_attachment__sha256", "finance_attachment__created_by", "finance_attachment__created_at")
  SELECT 'finance_attachment', "id", "owner_type", "owner_id", "kind", "object_key", "original_name", "mime_type", "byte_size", "sha256", "created_by", "created_at" FROM gcmb."finance_attachment";
INSERT INTO gcmb_store."file_record" (kind, "expense_evidence__id", "expense_evidence__expense_id", "expense_evidence__attachment_id", "expense_evidence__kind", "expense_evidence__created_at")
  SELECT 'expense_evidence', "id", "expense_id", "attachment_id", "kind", "created_at" FROM gcmb."expense_evidence";
INSERT INTO gcmb_store."catalog_entry" (kind, "room_type__id", "room_type__code", "room_type__name", "room_type__mode", "room_type__capacity", "room_type__description", "room_type__active", "room_type__created_at")
  SELECT 'room_type', "id", "code", "name", "mode", "capacity", "description", "active", "created_at" FROM gcmb."room_type";
INSERT INTO gcmb_store."catalog_entry" (kind, "unit__id", "unit__code", "unit__name", "unit__created_at")
  SELECT 'unit', "id", "code", "name", "created_at" FROM gcmb."unit";
INSERT INTO gcmb_store."catalog_entry" (kind, "asset_category__id", "asset_category__branch_id", "asset_category__code", "asset_category__name", "asset_category__active", "asset_category__created_at", "asset_category__description")
  SELECT 'asset_category', "id", "branch_id", "code", "name", "active", "created_at", "description" FROM gcmb."asset_category";
INSERT INTO gcmb_store."catalog_entry" (kind, "expense_category__id", "expense_category__code", "expense_category__name", "expense_category__class", "expense_category__active", "expense_category__created_at")
  SELECT 'expense_category', "id", "code", "name", "class", "active", "created_at" FROM gcmb."expense_category";
INSERT INTO gcmb_store."catalog_entry" (kind, "finance_expense_category__id", "finance_expense_category__code", "finance_expense_category__name", "finance_expense_category__description", "finance_expense_category__active", "finance_expense_category__created_by", "finance_expense_category__created_at", "finance_expense_category__updated_at", "finance_expense_category__cost_type", "finance_expense_category__category_group", "finance_expense_category__cost_nature", "finance_expense_category__recognition_mode", "finance_expense_category__default_allocation_months", "finance_expense_category__invoice_required", "finance_expense_category__reimbursement_allowed")
  SELECT 'finance_expense_category', "id", "code", "name", "description", "active", "created_by", "created_at", "updated_at", "cost_type", "category_group", "cost_nature", "recognition_mode", "default_allocation_months", "invoice_required", "reimbursement_allowed" FROM gcmb."finance_expense_category";
INSERT INTO gcmb_store."room" (kind, "room__id", "room__branch_id", "room__room_type_id", "room__code", "room__name", "room__capacity", "room__operating_status", "room__created_at", "room__floor_number", "room__description", "room__status_reason", "room__expected_ready_at", "room__mr_code")
  SELECT 'room', "id", "branch_id", "room_type_id", "code", "name", "capacity", "operating_status", "created_at", "floor_number", "description", "status_reason", "expected_ready_at", "mr_code" FROM gcmb."room";
INSERT INTO gcmb_store."price_offer" (kind, "price_rule__id", "price_rule__room_type_id", "price_rule__branch_id", "price_rule__name", "price_rule__valid_from", "price_rule__valid_to", "price_rule__day_kind", "price_rule__specific_date", "price_rule__minute_from", "price_rule__minute_to", "price_rule__hourly_price", "price_rule__overtime_hourly_price", "price_rule__billing_step_minutes", "price_rule__priority", "price_rule__active", "price_rule__created_at", "price_rule__code", "price_rule__version", "price_rule__weekdays")
  SELECT 'price_rule', "id", "room_type_id", "branch_id", "name", "valid_from", "valid_to", "day_kind", "specific_date", "minute_from", "minute_to", "hourly_price", "overtime_hourly_price", "billing_step_minutes", "priority", "active", "created_at", "code", "version", "weekdays" FROM gcmb."price_rule";
INSERT INTO gcmb_store."price_offer" (kind, "combo__id", "combo__code", "combo__version", "combo__room_type_id", "combo__name", "combo__duration_minutes", "combo__price", "combo__deposit_required", "combo__overtime_hourly_price", "combo__valid_from", "combo__valid_to", "combo__active", "combo__created_at", "combo__mode", "combo__branch_id", "combo__day_group", "combo__minute_from", "combo__minute_to", "combo__min_guests", "combo__max_guests", "combo__included_description", "combo__priority", "combo__included_fnb_quantity", "combo__included_food_quantity")
  SELECT 'combo', "id", "code", "version", "room_type_id", "name", "duration_minutes", "price", "deposit_required", "overtime_hourly_price", "valid_from", "valid_to", "active", "created_at", "mode", "branch_id", "day_group", "minute_from", "minute_to", "min_guests", "max_guests", "included_description", "priority", "included_fnb_quantity", "included_food_quantity" FROM gcmb."combo";
INSERT INTO gcmb_store."offer_item" (kind, "combo_item__id", "combo_item__combo_id", "combo_item__menu_item_id", "combo_item__quantity", "combo_item__created_at", "combo_item__menu_item_code", "combo_item__menu_item_name", "combo_item__menu_item_category")
  SELECT 'combo_item', "id", "combo_id", "menu_item_id", "quantity", "created_at", "menu_item_code", "menu_item_name", "menu_item_category" FROM gcmb."combo_item";
INSERT INTO gcmb_store."offer_item" (kind, "booking_combo_item__id", "booking_combo_item__booking_id", "booking_combo_item__combo_item_id", "booking_combo_item__menu_item_id", "booking_combo_item__item_name_snapshot", "booking_combo_item__included_quantity", "booking_combo_item__created_at")
  SELECT 'booking_combo_item', "id", "booking_id", "combo_item_id", "menu_item_id", "item_name_snapshot", "included_quantity", "created_at" FROM gcmb."booking_combo_item";
INSERT INTO gcmb_store."booking" (kind, "booking__id", "booking__branch_id", "booking__code", "booking__contact_name", "booking__contact_phone", "booking__channel", "booking__planned_start", "booking__planned_end", "booking__actual_checkin", "booking__actual_checkout", "booking__status", "booking__cancelled_at", "booking__cancellation_reason", "booking__refund_cutoff_minutes", "booking__created_by", "booking__note", "booking__created_at", "booking__guest_count", "booking__combo_included_drink_quantity", "booking__combo_included_food_quantity", "booking__room_type_id")
  SELECT 'booking', "id", "branch_id", "code", "contact_name", "contact_phone", "channel", "planned_start", "planned_end", "actual_checkin", "actual_checkout", "status", "cancelled_at", "cancellation_reason", "refund_cutoff_minutes", "created_by", "note", "created_at", "guest_count", "combo_included_drink_quantity", "combo_included_food_quantity", "room_type_id" FROM gcmb."booking";
INSERT INTO gcmb_store."booking" (kind, "booking_hourly_meter__id", "booking_hourly_meter__booking_id", "booking_hourly_meter__allocation_id", "booking_hourly_meter__price_rule_id", "booking_hourly_meter__started_at", "booking_hourly_meter__billed_from", "booking_hourly_meter__original_allocation_end", "booking_hourly_meter__reserved_until", "booking_hourly_meter__hourly_price", "booking_hourly_meter__status", "booking_hourly_meter__stopped_at", "booking_hourly_meter__billed_minutes", "booking_hourly_meter__amount", "booking_hourly_meter__started_by", "booking_hourly_meter__stopped_by")
  SELECT 'booking_hourly_meter', "id", "booking_id", "allocation_id", "price_rule_id", "started_at", "billed_from", "original_allocation_end", "reserved_until", "hourly_price", "status", "stopped_at", "billed_minutes", "amount", "started_by", "stopped_by" FROM gcmb."booking_hourly_meter";
INSERT INTO gcmb_store."booking" (kind, "deposit__id", "deposit__booking_id", "deposit__created_at")
  SELECT 'deposit', "id", "booking_id", "created_at" FROM gcmb."deposit";
INSERT INTO gcmb_store."booking" (kind, "bill__id", "bill__booking_id", "bill__branch_id", "bill__number", "bill__status", "bill__gross_amount", "bill__discount_amount", "bill__discount_reference", "bill__discount_reason", "bill__discount_by", "bill__net_amount", "bill__issued_at", "bill__completed_at", "bill__created_at", "bill__checkout_at", "bill__inspection_note", "bill__issued_by", "bill__planned_cash", "bill__planned_cash_tendered", "bill__checkout_rounding_adjustment")
  SELECT 'bill', "id", "booking_id", "branch_id", "number", "status", "gross_amount", "discount_amount", "discount_reference", "discount_reason", "discount_by", "net_amount", "issued_at", "completed_at", "created_at", "checkout_at", "inspection_note", "issued_by", "planned_cash", "planned_cash_tendered", "checkout_rounding_adjustment" FROM gcmb."bill";
INSERT INTO gcmb_store."booking" (kind, "tax_invoice_request__booking_id", "tax_invoice_request__buyer_name", "tax_invoice_request__tax_code", "tax_invoice_request__buyer_address", "tax_invoice_request__contact_email", "tax_invoice_request__status", "tax_invoice_request__note", "tax_invoice_request__delivery_result", "tax_invoice_request__version", "tax_invoice_request__created_by", "tax_invoice_request__updated_by", "tax_invoice_request__created_at", "tax_invoice_request__updated_at")
  SELECT 'tax_invoice_request', "booking_id", "buyer_name", "tax_code", "buyer_address", "contact_email", "status", "note", "delivery_result", "version", "created_by", "updated_by", "created_at", "updated_at" FROM gcmb."tax_invoice_request";
INSERT INTO gcmb_store."room_allocation" (kind, "room_allocation__id", "room_allocation__branch_id", "room_allocation__booking_id", "room_allocation__room_id", "room_allocation__starts_at", "room_allocation__ends_at", "room_allocation__actual_start", "room_allocation__actual_end", "room_allocation__state", "room_allocation__change_reason", "room_allocation__change_cause", "room_allocation__created_by", "room_allocation__created_at")
  SELECT 'room_allocation', "id", "branch_id", "booking_id", "room_id", "starts_at", "ends_at", "actual_start", "actual_end", "state", "change_reason", "change_cause", "created_by", "created_at" FROM gcmb."room_allocation";
INSERT INTO gcmb_store."sale_line" (kind, "booking_charge__id", "booking_charge__booking_id", "booking_charge__allocation_id", "booking_charge__price_rule_id", "booking_charge__combo_id", "booking_charge__kind", "booking_charge__description", "booking_charge__quantity", "booking_charge__unit_price", "booking_charge__amount", "booking_charge__pricing_snapshot", "booking_charge__status", "booking_charge__created_at")
  SELECT 'booking_charge', "id", "booking_id", "allocation_id", "price_rule_id", "combo_id", "kind", "description", "quantity", "unit_price", "amount", "pricing_snapshot", "status", "created_at" FROM gcmb."booking_charge";
INSERT INTO gcmb_store."sale_line" (kind, "order_line__id", "order_line__order_id", "order_line__branch_id", "order_line__booking_id", "order_line__menu_item_id", "order_line__booking_combo_item_id", "order_line__name_snapshot", "order_line__quantity", "order_line__unit_price", "order_line__created_at")
  SELECT 'order_line', "id", "order_id", "branch_id", "booking_id", "menu_item_id", "booking_combo_item_id", "name_snapshot", "quantity", "unit_price", "created_at" FROM gcmb."order_line";
INSERT INTO gcmb_store."sale_line" (kind, "bill_line__id", "bill_line__bill_id", "bill_line__booking_charge_id", "bill_line__order_line_id", "bill_line__description", "bill_line__quantity", "bill_line__unit_price", "bill_line__amount", "bill_line__created_at")
  SELECT 'bill_line', "id", "bill_id", "booking_charge_id", "order_line_id", "description", "quantity", "unit_price", "amount", "created_at" FROM gcmb."bill_line";
INSERT INTO gcmb_store."customer_money_record" (kind, "payment_request__id", "payment_request__branch_id", "payment_request__booking_id", "payment_request__bill_id", "payment_request__account_id", "payment_request__purpose", "payment_request__reference_code", "payment_request__expected_amount", "payment_request__expires_at", "payment_request__status", "payment_request__created_at")
  SELECT 'payment_request', "id", "branch_id", "booking_id", "bill_id", "account_id", "purpose", "reference_code", "expected_amount", "expires_at", "status", "created_at" FROM gcmb."payment_request";
INSERT INTO gcmb_store."customer_money_record" (kind, "payment__id", "payment__branch_id", "payment__booking_id", "payment__bill_id", "payment__purpose", "payment__method", "payment__amount", "payment__cash_tendered", "payment__cash_change", "payment__request_id", "payment__bank_transaction_id", "payment__received_at", "payment__received_by", "payment__idempotency_key", "payment__created_at", "payment__receipt_reference")
  SELECT 'payment', "id", "branch_id", "booking_id", "bill_id", "purpose", "method", "amount", "cash_tendered", "cash_change", "request_id", "bank_transaction_id", "received_at", "received_by", "idempotency_key", "created_at", "receipt_reference" FROM gcmb."payment";
INSERT INTO gcmb_store."customer_money_record" (kind, "checkout_cash_reclassification__payment_id", "checkout_cash_reclassification__reason", "checkout_cash_reclassification__created_at")
  SELECT 'checkout_cash_reclassification', "payment_id", "reason", "created_at" FROM gcmb."checkout_cash_reclassification";
INSERT INTO gcmb_store."customer_money_record" (kind, "deposit_entry__id", "deposit_entry__deposit_id", "deposit_entry__kind", "deposit_entry__amount", "deposit_entry__payment_id", "deposit_entry__bill_id", "deposit_entry__refund_id", "deposit_entry__actor_id", "deposit_entry__reason", "deposit_entry__idempotency_key", "deposit_entry__created_at")
  SELECT 'deposit_entry', "id", "deposit_id", "kind", "amount", "payment_id", "bill_id", "refund_id", "actor_id", "reason", "idempotency_key", "created_at" FROM gcmb."deposit_entry";
INSERT INTO gcmb_store."customer_money_record" (kind, "refund_request__id", "refund_request__branch_id", "refund_request__booking_id", "refund_request__deposit_id", "refund_request__overpayment_transaction_id", "refund_request__kind", "refund_request__amount", "refund_request__reason", "refund_request__beneficiary_name", "refund_request__bank_name", "refund_request__bank_account", "refund_request__requested_by", "refund_request__status", "refund_request__processed_by", "refund_request__paid_at", "refund_request__external_reference", "refund_request__evidence_id", "refund_request__created_at", "refund_request__checkout_bill_id")
  SELECT 'refund_request', "id", "branch_id", "booking_id", "deposit_id", "overpayment_transaction_id", "kind", "amount", "reason", "beneficiary_name", "bank_name", "bank_account", "requested_by", "status", "processed_by", "paid_at", "external_reference", "evidence_id", "created_at", "checkout_bill_id" FROM gcmb."refund_request";
INSERT INTO gcmb_store."recipient_event" (kind, "tax_invoice_read__booking_id", "tax_invoice_read__user_id", "tax_invoice_read__read_at")
  SELECT 'tax_invoice_read', "booking_id", "user_id", "read_at" FROM gcmb."tax_invoice_read";
INSERT INTO gcmb_store."recipient_event" (kind, "finance_recurring_expense_notice__id", "finance_recurring_expense_notice__period_id", "finance_recurring_expense_notice__recipient_id", "finance_recurring_expense_notice__reminder_type", "finance_recurring_expense_notice__reminder_date", "finance_recurring_expense_notice__message", "finance_recurring_expense_notice__created_at")
  SELECT 'finance_recurring_expense_notice', "id", "period_id", "recipient_id", "reminder_type", "reminder_date", "message", "created_at" FROM gcmb."finance_recurring_expense_notice";
INSERT INTO gcmb_store."recipient_event" (kind, "cash_closing_notification__id", "cash_closing_notification__closing_id", "cash_closing_notification__report_version", "cash_closing_notification__recipient_id", "cash_closing_notification__created_at")
  SELECT 'cash_closing_notification', "id", "closing_id", "report_version", "recipient_id", "created_at" FROM gcmb."cash_closing_notification";
INSERT INTO gcmb_store."product" (kind, "inventory_item__id", "inventory_item__branch_id", "inventory_item__sku", "inventory_item__name", "inventory_item__unit_id", "inventory_item__tracking_mode", "inventory_item__active", "inventory_item__created_at", "inventory_item__category")
  SELECT 'inventory_item', "id", "branch_id", "sku", "name", "unit_id", "tracking_mode", "active", "created_at", "category" FROM gcmb."inventory_item";
INSERT INTO gcmb_store."product" (kind, "stock_balance__id", "stock_balance__inventory_item_id", "stock_balance__quantity", "stock_balance__minimum_quantity", "stock_balance__version", "stock_balance__created_at")
  SELECT 'stock_balance', "id", "inventory_item_id", "quantity", "minimum_quantity", "version", "created_at" FROM gcmb."stock_balance";
INSERT INTO gcmb_store."product" (kind, "menu_item__id", "menu_item__branch_id", "menu_item__code", "menu_item__name", "menu_item__category", "menu_item__kind", "menu_item__inventory_item_id", "menu_item__sale_price", "menu_item__active", "menu_item__created_at", "menu_item__deleted_at", "menu_item__deleted_by", "menu_item__description", "menu_item__image_object_key", "menu_item__image_original_name", "menu_item__image_mime_type")
  SELECT 'menu_item', "id", "branch_id", "code", "name", "category", "kind", "inventory_item_id", "sale_price", "active", "created_at", "deleted_at", "deleted_by", "description", "image_object_key", "image_original_name", "image_mime_type" FROM gcmb."menu_item";
INSERT INTO gcmb_store."fb_order" (kind, "fb_order__id", "fb_order__branch_id", "fb_order__booking_id", "fb_order__allocation_id", "fb_order__channel", "fb_order__created_by", "fb_order__qr_session_id", "fb_order__status", "fb_order__accepted_by", "fb_order__accepted_at", "fb_order__served_at", "fb_order__idempotency_key", "fb_order__created_at", "fb_order__assigned_employee_id")
  SELECT 'fb_order', "id", "branch_id", "booking_id", "allocation_id", "channel", "created_by", "qr_session_id", "status", "accepted_by", "accepted_at", "served_at", "idempotency_key", "created_at", "assigned_employee_id" FROM gcmb."fb_order";
INSERT INTO gcmb_store."stock_document" (kind, "stock_receipt__id", "stock_receipt__branch_id", "stock_receipt__code", "stock_receipt__supplier_name", "stock_receipt__supplier_invoice", "stock_receipt__expense_id", "stock_receipt__received_at", "stock_receipt__status", "stock_receipt__posted_by", "stock_receipt__posted_at", "stock_receipt__created_at", "stock_receipt__evidence_object_key", "stock_receipt__evidence_original_name", "stock_receipt__evidence_mime_type", "stock_receipt__receipt_name")
  SELECT 'stock_receipt', "id", "branch_id", "code", "supplier_name", "supplier_invoice", "expense_id", "received_at", "status", "posted_by", "posted_at", "created_at", "evidence_object_key", "evidence_original_name", "evidence_mime_type", "receipt_name" FROM gcmb."stock_receipt";
INSERT INTO gcmb_store."stock_document" (kind, "stock_receipt_line__id", "stock_receipt_line__receipt_id", "stock_receipt_line__branch_id", "stock_receipt_line__inventory_item_id", "stock_receipt_line__quantity", "stock_receipt_line__unit_cost", "stock_receipt_line__created_at", "stock_receipt_line__expiry_date")
  SELECT 'stock_receipt_line', "id", "receipt_id", "branch_id", "inventory_item_id", "quantity", "unit_cost", "created_at", "expiry_date" FROM gcmb."stock_receipt_line";
INSERT INTO gcmb_store."stock_movement" (kind, "stock_movement__id", "stock_movement__inventory_item_id", "stock_movement__kind", "stock_movement__quantity_delta", "stock_movement__quantity_before", "stock_movement__quantity_after", "stock_movement__unit_cost", "stock_movement__receipt_line_id", "stock_movement__order_line_id", "stock_movement__reverses_id", "stock_movement__reason", "stock_movement__actor_id", "stock_movement__idempotency_key", "stock_movement__created_at", "stock_movement__evidence_object_key", "stock_movement__evidence_original_name", "stock_movement__evidence_mime_type", "stock_movement__occurred_at")
  SELECT 'stock_movement', "id", "inventory_item_id", "kind", "quantity_delta", "quantity_before", "quantity_after", "unit_cost", "receipt_line_id", "order_line_id", "reverses_id", "reason", "actor_id", "idempotency_key", "created_at", "evidence_object_key", "evidence_original_name", "evidence_mime_type", "occurred_at" FROM gcmb."stock_movement";
INSERT INTO gcmb_store."asset" (kind, "asset__id", "asset__code", "asset__category_id", "asset__branch_id", "asset__room_id", "asset__location_note", "asset__name", "asset__serial_number", "asset__purchase_date", "asset__purchase_value", "asset__expense_id", "asset__status", "asset__created_at", "asset__active", "asset__warranty_expiry", "asset__image_attachment_id")
  SELECT 'asset', "id", "code", "category_id", "branch_id", "room_id", "location_note", "name", "serial_number", "purchase_date", "purchase_value", "expense_id", "status", "created_at", "active", "warranty_expiry", "image_attachment_id" FROM gcmb."asset";
INSERT INTO gcmb_store."asset_case" (kind, "asset_incident__id", "asset_incident__asset_id", "asset_incident__branch_id", "asset_incident__reported_by", "asset_incident__description", "asset_incident__evidence_id", "asset_incident__room_unusable", "asset_incident__handling_plan", "asset_incident__assessed_by", "asset_incident__assessed_at", "asset_incident__assessment_note", "asset_incident__replacement_asset_id", "asset_incident__status", "asset_incident__created_at", "asset_incident__severity", "asset_incident__priority", "asset_incident__expected_completion_on", "asset_incident__proposed_solution", "asset_incident__closed_by", "asset_incident__closed_at", "asset_incident__service_provider", "asset_incident__replacement_details", "asset_incident__estimated_cost", "asset_incident__affected_room_id")
  SELECT 'asset_incident', "id", "asset_id", "branch_id", "reported_by", "description", "evidence_id", "room_unusable", "handling_plan", "assessed_by", "assessed_at", "assessment_note", "replacement_asset_id", "status", "created_at", "severity", "priority", "expected_completion_on", "proposed_solution", "closed_by", "closed_at", "service_provider", "replacement_details", "estimated_cost", "affected_room_id" FROM gcmb."asset_incident";
INSERT INTO gcmb_store."asset_case" (kind, "asset_repair__id", "asset_repair__incident_id", "asset_repair__vendor_name", "asset_repair__planned_cost", "asset_repair__actual_cost", "asset_repair__started_at", "asset_repair__finished_at", "asset_repair__outcome", "asset_repair__verified_by", "asset_repair__verified_at", "asset_repair__expense_id", "asset_repair__evidence_id", "asset_repair__created_at", "asset_repair__invoice_attachment_id", "asset_repair__transfer_attachment_id", "asset_repair__asset_condition")
  SELECT 'asset_repair', "id", "incident_id", "vendor_name", "planned_cost", "actual_cost", "started_at", "finished_at", "outcome", "verified_by", "verified_at", "expense_id", "evidence_id", "created_at", "invoice_attachment_id", "transfer_attachment_id", "asset_condition" FROM gcmb."asset_repair";
INSERT INTO gcmb_store."asset_case" (kind, "asset_transfer__id", "asset_transfer__asset_id", "asset_transfer__from_branch_id", "asset_transfer__to_branch_id", "asset_transfer__to_room_id", "asset_transfer__initiated_by", "asset_transfer__reason", "asset_transfer__handed_over_by", "asset_transfer__handed_over_at", "asset_transfer__received_by", "asset_transfer__received_at", "asset_transfer__status", "asset_transfer__created_at", "asset_transfer__transfer_date")
  SELECT 'asset_transfer', "id", "asset_id", "from_branch_id", "to_branch_id", "to_room_id", "initiated_by", "reason", "handed_over_by", "handed_over_at", "received_by", "received_at", "status", "created_at", "transfer_date" FROM gcmb."asset_transfer";
INSERT INTO gcmb_store."shift_record" (kind, "shift_template__id", "shift_template__code", "shift_template__start_minute", "shift_template__end_minute", "shift_template__created_at")
  SELECT 'shift_template', "id", "code", "start_minute", "end_minute", "created_at" FROM gcmb."shift_template";
INSERT INTO gcmb_store."shift_record" (kind, "scheduled_shift__id", "scheduled_shift__branch_id", "scheduled_shift__template_id", "scheduled_shift__work_date", "scheduled_shift__starts_at", "scheduled_shift__ends_at", "scheduled_shift__capacity", "scheduled_shift__status", "scheduled_shift__created_by", "scheduled_shift__created_at", "scheduled_shift__version")
  SELECT 'scheduled_shift', "id", "branch_id", "template_id", "work_date", "starts_at", "ends_at", "capacity", "status", "created_by", "created_at", "version" FROM gcmb."scheduled_shift";
INSERT INTO gcmb_store."shift_record" (kind, "shift_assignment__id", "shift_assignment__shift_id", "shift_assignment__employee_id", "shift_assignment__source", "shift_assignment__status", "shift_assignment__assigned_by", "shift_assignment__cancelled_at", "shift_assignment__reason", "shift_assignment__created_at")
  SELECT 'shift_assignment', "id", "shift_id", "employee_id", "source", "status", "assigned_by", "cancelled_at", "reason", "created_at" FROM gcmb."shift_assignment";
INSERT INTO gcmb_store."shift_record" (kind, "attendance__id", "attendance__assignment_id", "attendance__period_id", "attendance__actual_in", "attendance__actual_out", "attendance__break_minutes", "attendance__worked_minutes", "attendance__exception_note", "attendance__recorded_by", "attendance__created_at", "attendance__status", "attendance__version")
  SELECT 'attendance', "id", "assignment_id", "period_id", "actual_in", "actual_out", "break_minutes", "worked_minutes", "exception_note", "recorded_by", "created_at", "status", "version" FROM gcmb."attendance";
INSERT INTO gcmb_store."shift_record" (kind, "attendance_issue__id", "attendance_issue__attendance_id", "attendance_issue__reported_by", "attendance_issue__description", "attendance_issue__status", "attendance_issue__resolved_by", "attendance_issue__resolved_at", "attendance_issue__resolution", "attendance_issue__created_at")
  SELECT 'attendance_issue', "id", "attendance_id", "reported_by", "description", "status", "resolved_by", "resolved_at", "resolution", "created_at" FROM gcmb."attendance_issue";
INSERT INTO gcmb_store."period_control" (kind, "attendance_period__id", "attendance_period__branch_id", "attendance_period__month", "attendance_period__status", "attendance_period__closed_by", "attendance_period__closed_at", "attendance_period__created_at", "attendance_period__version")
  SELECT 'attendance_period', "id", "branch_id", "month", "status", "closed_by", "closed_at", "created_at", "version" FROM gcmb."attendance_period";
INSERT INTO gcmb_store."period_control" (kind, "employee_attendance_closing__period_id", "employee_attendance_closing__employee_id", "employee_attendance_closing__closed_by", "employee_attendance_closing__closed_at", "employee_attendance_closing__source_snapshot")
  SELECT 'employee_attendance_closing', "period_id", "employee_id", "closed_by", "closed_at", "source_snapshot" FROM gcmb."employee_attendance_closing";
INSERT INTO gcmb_store."period_control" (kind, "payroll_period__id", "payroll_period__month", "payroll_period__status", "payroll_period__confirmed_by", "payroll_period__confirmed_at", "payroll_period__created_at", "payroll_period__version")
  SELECT 'payroll_period', "id", "month", "status", "confirmed_by", "confirmed_at", "created_at", "version" FROM gcmb."payroll_period";
INSERT INTO gcmb_store."period_control" (kind, "financial_period__id", "financial_period__month", "financial_period__status", "financial_period__closed_by", "financial_period__closed_at", "financial_period__created_at", "financial_period__close_note")
  SELECT 'financial_period', "id", "month", "status", "closed_by", "closed_at", "created_at", "close_note" FROM gcmb."financial_period";
INSERT INTO gcmb_store."effective_rule" (kind, "employee_pay_rate__id", "employee_pay_rate__employee_id", "employee_pay_rate__valid_from", "employee_pay_rate__valid_to", "employee_pay_rate__hourly_rate", "employee_pay_rate__changed_by", "employee_pay_rate__reason", "employee_pay_rate__created_at")
  SELECT 'employee_pay_rate', "id", "employee_id", "valid_from", "valid_to", "hourly_rate", "changed_by", "reason", "created_at" FROM gcmb."employee_pay_rate";
INSERT INTO gcmb_store."effective_rule" (kind, "branch_employee_pay_rate__branch_id", "branch_employee_pay_rate__employee_id", "branch_employee_pay_rate__effective_from", "branch_employee_pay_rate__hourly_rate")
  SELECT 'branch_employee_pay_rate', "branch_id", "employee_id", "effective_from", "hourly_rate" FROM gcmb."branch_employee_pay_rate";
INSERT INTO gcmb_store."effective_rule" (kind, "payroll_setting__effective_from", "payroll_setting__normal_multiplier", "payroll_setting__rest_multiplier", "payroll_setting__holiday_multiplier", "payroll_setting__night_rate", "payroll_setting__changed_by", "payroll_setting__created_at")
  SELECT 'payroll_setting', "effective_from", "normal_multiplier", "rest_multiplier", "holiday_multiplier", "night_rate", "changed_by", "created_at" FROM gcmb."payroll_setting";
INSERT INTO gcmb_store."effective_rule" (kind, "operating_policy__id", "operating_policy__policy_key", "operating_policy__amount", "operating_policy__effective_from", "operating_policy__changed_by", "operating_policy__changed_at", "operating_policy__reason", "operating_policy__threshold_hours")
  SELECT 'operating_policy', "id", "policy_key", "amount", "effective_from", "changed_by", "changed_at", "reason", "threshold_hours" FROM gcmb."operating_policy";
INSERT INTO gcmb_store."effective_rule" (kind, "payroll_calendar_year__year", "payroll_calendar_year__confirmed_by", "payroll_calendar_year__confirmed_at")
  SELECT 'payroll_calendar_year', "year", "confirmed_by", "confirmed_at" FROM gcmb."payroll_calendar_year";
INSERT INTO gcmb_store."effective_rule" (kind, "payroll_calendar__work_date", "payroll_calendar__day_kind", "payroll_calendar__description", "payroll_calendar__changed_by")
  SELECT 'payroll_calendar', "work_date", "day_kind", "description", "changed_by" FROM gcmb."payroll_calendar";
INSERT INTO gcmb_store."payroll_calculation" (kind, "branch_payroll_submission__period_id", "branch_payroll_submission__employee_id", "branch_payroll_submission__branch_id", "branch_payroll_submission__minutes", "branch_payroll_submission__wage", "branch_payroll_submission__bonus", "branch_payroll_submission__penalty", "branch_payroll_submission__reason", "branch_payroll_submission__source_snapshot", "branch_payroll_submission__submitted_by", "branch_payroll_submission__submitted_at")
  SELECT 'branch_payroll_submission', "period_id", "employee_id", "branch_id", "minutes", "wage", "bonus", "penalty", "reason", "source_snapshot", "submitted_by", "submitted_at" FROM gcmb."branch_payroll_submission";
INSERT INTO gcmb_store."payroll_calculation" (kind, "payroll_entry__id", "payroll_entry__period_id", "payroll_entry__employee_id", "payroll_entry__gross_amount", "payroll_entry__deduction_amount", "payroll_entry__net_amount", "payroll_entry__bank_name_snapshot", "payroll_entry__bank_account_snapshot", "payroll_entry__bank_holder_snapshot", "payroll_entry__created_at", "payroll_entry__submitted_branch_id")
  SELECT 'payroll_entry', "id", "period_id", "employee_id", "gross_amount", "deduction_amount", "net_amount", "bank_name_snapshot", "bank_account_snapshot", "bank_holder_snapshot", "created_at", "submitted_branch_id" FROM gcmb."payroll_entry";
INSERT INTO gcmb_store."payroll_calculation" (kind, "payroll_component__id", "payroll_component__payroll_entry_id", "payroll_component__branch_id", "payroll_component__attendance_id", "payroll_component__pay_rate_id", "payroll_component__kind", "payroll_component__minutes", "payroll_component__hourly_rate_snapshot", "payroll_component__multiplier", "payroll_component__amount", "payroll_component__calculation_snapshot", "payroll_component__reason", "payroll_component__created_at")
  SELECT 'payroll_component', "id", "payroll_entry_id", "branch_id", "attendance_id", "pay_rate_id", "kind", "minutes", "hourly_rate_snapshot", "multiplier", "amount", "calculation_snapshot", "reason", "created_at" FROM gcmb."payroll_component";
INSERT INTO gcmb_store."payroll_disbursement" (kind, "salary_advance__id", "salary_advance__employee_id", "salary_advance__period_id", "salary_advance__branch_id", "salary_advance__amount", "salary_advance__status", "salary_advance__paid_at", "salary_advance__processed_by", "salary_advance__external_reference", "salary_advance__idempotency_key", "salary_advance__created_at")
  SELECT 'salary_advance', "id", "employee_id", "period_id", "branch_id", "amount", "status", "paid_at", "processed_by", "external_reference", "idempotency_key", "created_at" FROM gcmb."salary_advance";
INSERT INTO gcmb_store."payroll_disbursement" (kind, "advance_application__id", "advance_application__advance_id", "advance_application__payroll_entry_id", "advance_application__amount", "advance_application__created_at")
  SELECT 'advance_application', "id", "advance_id", "payroll_entry_id", "amount", "created_at" FROM gcmb."advance_application";
INSERT INTO gcmb_store."payroll_disbursement" (kind, "salary_payment__id", "salary_payment__payroll_entry_id", "salary_payment__amount", "salary_payment__status", "salary_payment__paid_at", "salary_payment__external_reference", "salary_payment__failure_reason", "salary_payment__processed_by", "salary_payment__idempotency_key", "salary_payment__created_at", "salary_payment__batch_id")
  SELECT 'salary_payment', "id", "payroll_entry_id", "amount", "status", "paid_at", "external_reference", "failure_reason", "processed_by", "idempotency_key", "created_at", "batch_id" FROM gcmb."salary_payment";
INSERT INTO gcmb_store."payroll_disbursement" (kind, "salary_payment_evidence__payment_id", "salary_payment_evidence__object_key", "salary_payment_evidence__original_name", "salary_payment_evidence__mime_type", "salary_payment_evidence__byte_size", "salary_payment_evidence__sha256", "salary_payment_evidence__created_at")
  SELECT 'salary_payment_evidence', "payment_id", "object_key", "original_name", "mime_type", "byte_size", "sha256", "created_at" FROM gcmb."salary_payment_evidence";
INSERT INTO gcmb_store."payroll_disbursement" (kind, "salary_payment_batch__id", "salary_payment_batch__payroll_period_id", "salary_payment_batch__branch_id", "salary_payment_batch__payment_date", "salary_payment_batch__bank_name", "salary_payment_batch__external_reference", "salary_payment_batch__created_by", "salary_payment_batch__created_at")
  SELECT 'salary_payment_batch', "id", "payroll_period_id", "branch_id", "payment_date", "bank_name", "external_reference", "created_by", "created_at" FROM gcmb."salary_payment_batch";
INSERT INTO gcmb_store."payroll_disbursement" (kind, "salary_payment_batch_evidence__batch_id", "salary_payment_batch_evidence__object_key", "salary_payment_batch_evidence__original_name", "salary_payment_batch_evidence__mime_type", "salary_payment_batch_evidence__byte_size", "salary_payment_batch_evidence__sha256", "salary_payment_batch_evidence__created_at")
  SELECT 'salary_payment_batch_evidence', "batch_id", "object_key", "original_name", "mime_type", "byte_size", "sha256", "created_at" FROM gcmb."salary_payment_batch_evidence";
INSERT INTO gcmb_store."financial_account" (kind, "financial_account__id", "financial_account__code", "financial_account__name", "financial_account__kind", "financial_account__branch_id", "financial_account__bank_name", "financial_account__bank_account_number", "financial_account__account_holder", "financial_account__active", "financial_account__created_at")
  SELECT 'financial_account', "id", "code", "name", "kind", "branch_id", "bank_name", "bank_account_number", "account_holder", "active", "created_at" FROM gcmb."financial_account";
INSERT INTO gcmb_store."bank_transaction" (kind, "bank_transaction__id", "bank_transaction__account_id", "bank_transaction__provider", "bank_transaction__external_id", "bank_transaction__direction", "bank_transaction__amount", "bank_transaction__transfer_content", "bank_transaction__occurred_at", "bank_transaction__match_status", "bank_transaction__raw_payload", "bank_transaction__created_at", "bank_transaction__exception_reason", "bank_transaction__resolution_status", "bank_transaction__resolved_at", "bank_transaction__resolved_by", "bank_transaction__resolution_note")
  SELECT 'bank_transaction', "id", "account_id", "provider", "external_id", "direction", "amount", "transfer_content", "occurred_at", "match_status", "raw_payload", "created_at", "exception_reason", "resolution_status", "resolved_at", "resolved_by", "resolution_note" FROM gcmb."bank_transaction";
INSERT INTO gcmb_store."cash_closing_record" (kind, "daily_cash_closing__id", "daily_cash_closing__branch_id", "daily_cash_closing__account_id", "daily_cash_closing__business_date", "daily_cash_closing__opening_amount", "daily_cash_closing__cash_in", "daily_cash_closing__cash_out", "daily_cash_closing__expected_closing", "daily_cash_closing__actual_closing", "daily_cash_closing__variance", "daily_cash_closing__explanation", "daily_cash_closing__status", "daily_cash_closing__submitted_by", "daily_cash_closing__submitted_at", "daily_cash_closing__created_at", "daily_cash_closing__source_snapshot")
  SELECT 'daily_cash_closing', "id", "branch_id", "account_id", "business_date", "opening_amount", "cash_in", "cash_out", "expected_closing", "actual_closing", "variance", "explanation", "status", "submitted_by", "submitted_at", "created_at", "source_snapshot" FROM gcmb."daily_cash_closing";
INSERT INTO gcmb_store."cash_closing_record" (kind, "cash_closing_report__closing_id", "cash_closing_report__revision", "cash_closing_report__state")
  SELECT 'cash_closing_report', "closing_id", "revision", "state" FROM gcmb."cash_closing_report";
INSERT INTO gcmb_store."cash_closing_record" (kind, "cash_closing_report_revision__closing_id", "cash_closing_report_revision__revision", "cash_closing_report_revision__payload", "cash_closing_report_revision__submitted_by", "cash_closing_report_revision__submitted_at")
  SELECT 'cash_closing_report_revision', "closing_id", "revision", "payload", "submitted_by", "submitted_at" FROM gcmb."cash_closing_report_revision";
INSERT INTO gcmb_store."cash_closing_record" (kind, "cash_reconciliation__id", "cash_reconciliation__closing_id", "cash_reconciliation__reviewed_by", "cash_reconciliation__decision", "cash_reconciliation__note", "cash_reconciliation__created_at")
  SELECT 'cash_reconciliation', "id", "closing_id", "reviewed_by", "decision", "note", "created_at" FROM gcmb."cash_reconciliation";
INSERT INTO gcmb_store."cash_closing_record" (kind, "cash_closing_handover__closing_id", "cash_closing_handover__account_id", "cash_closing_handover__requested_by", "cash_closing_handover__requested_at", "cash_closing_handover__received_by", "cash_closing_handover__received_at")
  SELECT 'cash_closing_handover', "closing_id", "account_id", "requested_by", "requested_at", "received_by", "received_at" FROM gcmb."cash_closing_handover";
INSERT INTO gcmb_store."cash_closing_record" (kind, "cash_closing_evidence__closing_id", "cash_closing_evidence__original_name", "cash_closing_evidence__mime_type", "cash_closing_evidence__object_key")
  SELECT 'cash_closing_evidence', "closing_id", "original_name", "mime_type", "object_key" FROM gcmb."cash_closing_evidence";
INSERT INTO gcmb_store."cash_closing_record" (kind, "cash_closing_revision_evidence__closing_id", "cash_closing_revision_evidence__revision", "cash_closing_revision_evidence__original_name", "cash_closing_revision_evidence__mime_type", "cash_closing_revision_evidence__object_key")
  SELECT 'cash_closing_revision_evidence', "closing_id", "revision", "original_name", "mime_type", "object_key" FROM gcmb."cash_closing_revision_evidence";
INSERT INTO gcmb_store."drawer_operation" (kind, "cash_drawer_funding__id", "cash_drawer_funding__code", "cash_drawer_funding__branch_id", "cash_drawer_funding__account_id", "cash_drawer_funding__amount", "cash_drawer_funding__reason", "cash_drawer_funding__status", "cash_drawer_funding__requested_by", "cash_drawer_funding__requested_at", "cash_drawer_funding__idempotency_key", "cash_drawer_funding__processed_by", "cash_drawer_funding__processed_at", "cash_drawer_funding__payment_reference", "cash_drawer_funding__resolution_note", "cash_drawer_funding__recipient_name", "cash_drawer_funding__recipient_bank_name", "cash_drawer_funding__recipient_bank_account", "cash_drawer_funding__recipient_bank_holder", "cash_drawer_funding__evidence_original_name", "cash_drawer_funding__evidence_mime_type", "cash_drawer_funding__evidence_object_key")
  SELECT 'cash_drawer_funding', "id", "code", "branch_id", "account_id", "amount", "reason", "status", "requested_by", "requested_at", "idempotency_key", "processed_by", "processed_at", "payment_reference", "resolution_note", "recipient_name", "recipient_bank_name", "recipient_bank_account", "recipient_bank_holder", "evidence_original_name", "evidence_mime_type", "evidence_object_key" FROM gcmb."cash_drawer_funding";
INSERT INTO gcmb_store."drawer_operation" (kind, "cash_drawer_remittance__id", "cash_drawer_remittance__account_id", "cash_drawer_remittance__branch_id", "cash_drawer_remittance__occurred_at", "cash_drawer_remittance__amount", "cash_drawer_remittance__reason", "cash_drawer_remittance__reference", "cash_drawer_remittance__recorded_by", "cash_drawer_remittance__idempotency_key", "cash_drawer_remittance__created_at", "cash_drawer_remittance__balance_before", "cash_drawer_remittance__full_sweep", "cash_drawer_remittance__source_business_date")
  SELECT 'cash_drawer_remittance', "id", "account_id", "branch_id", "occurred_at", "amount", "reason", "reference", "recorded_by", "idempotency_key", "created_at", "balance_before", "full_sweep", "source_business_date" FROM gcmb."cash_drawer_remittance";
INSERT INTO gcmb_store."drawer_operation" (kind, "shift_cash_dispatch__id", "shift_cash_dispatch__branch_id", "shift_cash_dispatch__business_date", "shift_cash_dispatch__shift_number", "shift_cash_dispatch__expected_amount", "shift_cash_dispatch__actual_amount", "shift_cash_dispatch__source_revision", "shift_cash_dispatch__source_snapshot", "shift_cash_dispatch__note", "shift_cash_dispatch__status", "shift_cash_dispatch__handed_by", "shift_cash_dispatch__handed_at", "shift_cash_dispatch__resolved_by", "shift_cash_dispatch__resolved_at", "shift_cash_dispatch__resolution")
  SELECT 'shift_cash_dispatch', "id", "branch_id", "business_date", "shift_number", "expected_amount", "actual_amount", "source_revision", "source_snapshot", "note", "status", "handed_by", "handed_at", "resolved_by", "resolved_at", "resolution" FROM gcmb."shift_cash_dispatch";
INSERT INTO gcmb_store."drawer_operation" (kind, "shift_cash_handover__id", "shift_cash_handover__branch_id", "shift_cash_handover__business_date", "shift_cash_handover__shift_number", "shift_cash_handover__expected_amount", "shift_cash_handover__actual_amount", "shift_cash_handover__source_revision", "shift_cash_handover__source_snapshot", "shift_cash_handover__note", "shift_cash_handover__status", "shift_cash_handover__received_by", "shift_cash_handover__received_at", "shift_cash_handover__resolved_by", "shift_cash_handover__resolved_at", "shift_cash_handover__resolution")
  SELECT 'shift_cash_handover', "id", "branch_id", "business_date", "shift_number", "expected_amount", "actual_amount", "source_revision", "source_snapshot", "note", "status", "received_by", "received_at", "resolved_by", "resolved_at", "resolution" FROM gcmb."shift_cash_handover";
INSERT INTO gcmb_store."fund_transfer_record" (kind, "fund_transfer__id", "fund_transfer__from_account_id", "fund_transfer__to_account_id", "fund_transfer__kind", "fund_transfer__amount", "fund_transfer__status", "fund_transfer__occurred_at", "fund_transfer__external_reference", "fund_transfer__processed_by", "fund_transfer__idempotency_key", "fund_transfer__created_at")
  SELECT 'fund_transfer', "id", "from_account_id", "to_account_id", "kind", "amount", "status", "occurred_at", "external_reference", "processed_by", "idempotency_key", "created_at" FROM gcmb."fund_transfer";
INSERT INTO gcmb_store."fund_transfer_record" (kind, "finance_fund_transfer__id", "finance_fund_transfer__code", "finance_fund_transfer__amount", "finance_fund_transfer__sent_on", "finance_fund_transfer__transfer_reference", "finance_fund_transfer__sent_by", "finance_fund_transfer__sent_at", "finance_fund_transfer__received_by", "finance_fund_transfer__received_at", "finance_fund_transfer__status")
  SELECT 'finance_fund_transfer', "id", "code", "amount", "sent_on", "transfer_reference", "sent_by", "sent_at", "received_by", "received_at", "status" FROM gcmb."finance_fund_transfer";
INSERT INTO gcmb_store."expense_record" (kind, "expense__id", "expense__branch_id", "expense__code", "expense__category_id", "expense__class_snapshot", "expense__kind", "expense__payment_source", "expense__personal_payer_id", "expense__requested_by", "expense__recipient_name", "expense__recipient_bank", "expense__recipient_account", "expense__reason", "expense__amount", "expense__approved_amount", "expense__recognized_on", "expense__approval_threshold_snapshot", "expense__status", "expense__created_at")
  SELECT 'expense', "id", "branch_id", "code", "category_id", "class_snapshot", "kind", "payment_source", "personal_payer_id", "requested_by", "recipient_name", "recipient_bank", "recipient_account", "reason", "amount", "approved_amount", "recognized_on", "approval_threshold_snapshot", "status", "created_at" FROM gcmb."expense";
INSERT INTO gcmb_store."expense_record" (kind, "finance_expense_request__id", "finance_expense_request__code", "finance_expense_request__kind", "finance_expense_request__branch_id", "finance_expense_request__category_id", "finance_expense_request__amount", "finance_expense_request__expense_on", "finance_expense_request__description", "finance_expense_request__beneficiary_name", "finance_expense_request__bank_account", "finance_expense_request__bank_name", "finance_expense_request__requested_by", "finance_expense_request__requested_at", "finance_expense_request__status", "finance_expense_request__accountant_reviewed_by", "finance_expense_request__accountant_reviewed_at", "finance_expense_request__head_office_reviewed_by", "finance_expense_request__head_office_reviewed_at", "finance_expense_request__paid_by", "finance_expense_request__paid_at", "finance_expense_request__paid_reference", "finance_expense_request__category_type", "finance_expense_request__recognition_mode", "finance_expense_request__allocation_months", "finance_expense_request__allocation_start", "finance_expense_request__origin", "finance_expense_request__idempotency_key", "finance_expense_request__payment_method", "finance_expense_request__paid_payment_method", "finance_expense_request__approval_threshold_amount")
  SELECT 'finance_expense_request', "id", "code", "kind", "branch_id", "category_id", "amount", "expense_on", "description", "beneficiary_name", "bank_account", "bank_name", "requested_by", "requested_at", "status", "accountant_reviewed_by", "accountant_reviewed_at", "head_office_reviewed_by", "head_office_reviewed_at", "paid_by", "paid_at", "paid_reference", "category_type", "recognition_mode", "allocation_months", "allocation_start", "origin", "idempotency_key", "payment_method", "paid_payment_method", "approval_threshold_amount" FROM gcmb."finance_expense_request";
INSERT INTO gcmb_store."expense_record" (kind, "finance_recurring_expense__id", "finance_recurring_expense__branch_id", "finance_recurring_expense__category_id", "finance_recurring_expense__beneficiary_name", "finance_recurring_expense__bank_account", "finance_recurring_expense__bank_name", "finance_recurring_expense__due_day", "finance_recurring_expense__monthly_amount", "finance_recurring_expense__expected_amount", "finance_recurring_expense__expense_belongs_to", "finance_recurring_expense__start_month", "finance_recurring_expense__end_month", "finance_recurring_expense__reminder_days", "finance_recurring_expense__status", "finance_recurring_expense__created_by", "finance_recurring_expense__updated_by", "finance_recurring_expense__created_at", "finance_recurring_expense__updated_at", "finance_recurring_expense__terminated_at")
  SELECT 'finance_recurring_expense', "id", "branch_id", "category_id", "beneficiary_name", "bank_account", "bank_name", "due_day", "monthly_amount", "expected_amount", "expense_belongs_to", "start_month", "end_month", "reminder_days", "status", "created_by", "updated_by", "created_at", "updated_at", "terminated_at" FROM gcmb."finance_recurring_expense";
INSERT INTO gcmb_store."expense_record" (kind, "finance_recurring_expense_period__id", "finance_recurring_expense_period__recurring_id", "finance_recurring_expense_period__period_month", "finance_recurring_expense_period__due_date", "finance_recurring_expense_period__branch_id", "finance_recurring_expense_period__category_id", "finance_recurring_expense_period__beneficiary_name", "finance_recurring_expense_period__bank_account", "finance_recurring_expense_period__bank_name", "finance_recurring_expense_period__amount", "finance_recurring_expense_period__default_amount", "finance_recurring_expense_period__expected_amount", "finance_recurring_expense_period__reminder_days", "finance_recurring_expense_period__status", "finance_recurring_expense_period__request_id", "finance_recurring_expense_period__skip_reason", "finance_recurring_expense_period__created_at", "finance_recurring_expense_period__updated_at")
  SELECT 'finance_recurring_expense_period', "id", "recurring_id", "period_month", "due_date", "branch_id", "category_id", "beneficiary_name", "bank_account", "bank_name", "amount", "default_amount", "expected_amount", "reminder_days", "status", "request_id", "skip_reason", "created_at", "updated_at" FROM gcmb."finance_recurring_expense_period";
INSERT INTO gcmb_store."expense_detail" (kind, "expense_line__id", "expense_line__expense_id", "expense_line__description", "expense_line__quantity", "expense_line__unit_price", "expense_line__amount", "expense_line__created_at")
  SELECT 'expense_line', "id", "expense_id", "description", "quantity", "unit_price", "amount", "created_at" FROM gcmb."expense_line";
INSERT INTO gcmb_store."expense_detail" (kind, "expense_approval__id", "expense_approval__expense_id", "expense_approval__actor_id", "expense_approval__role_snapshot", "expense_approval__decision", "expense_approval__approved_amount", "expense_approval__note", "expense_approval__created_at")
  SELECT 'expense_approval', "id", "expense_id", "actor_id", "role_snapshot", "decision", "approved_amount", "note", "created_at" FROM gcmb."expense_approval";
INSERT INTO gcmb_store."expense_detail" (kind, "expense_payment__id", "expense_payment__expense_id", "expense_payment__account_id", "expense_payment__amount", "expense_payment__status", "expense_payment__external_reference", "expense_payment__paid_at", "expense_payment__processed_by", "expense_payment__idempotency_key", "expense_payment__created_at")
  SELECT 'expense_payment', "id", "expense_id", "account_id", "amount", "status", "external_reference", "paid_at", "processed_by", "idempotency_key", "created_at" FROM gcmb."expense_payment";
INSERT INTO gcmb_store."expense_detail" (kind, "finance_expense_allocation__id", "finance_expense_allocation__request_id", "finance_expense_allocation__branch_id", "finance_expense_allocation__category_id", "finance_expense_allocation__period_month", "finance_expense_allocation__seq", "finance_expense_allocation__amount", "finance_expense_allocation__status", "finance_expense_allocation__created_at")
  SELECT 'finance_expense_allocation', "id", "request_id", "branch_id", "category_id", "period_month", "seq", "amount", "status", "created_at" FROM gcmb."finance_expense_allocation";
INSERT INTO gcmb_store."expense_detail" (kind, "finance_request_stock_receipt__request_id", "finance_request_stock_receipt__receipt_id", "finance_request_stock_receipt__amount", "finance_request_stock_receipt__active")
  SELECT 'finance_request_stock_receipt', "request_id", "receipt_id", "amount", "active" FROM gcmb."finance_request_stock_receipt";
INSERT INTO gcmb_store."ledger_transaction" (kind, "financial_transaction__id", "financial_transaction__period_id", "financial_transaction__booking_date", "financial_transaction__occurred_at", "financial_transaction__kind", "financial_transaction__payment_id", "financial_transaction__refund_id", "financial_transaction__expense_payment_id", "financial_transaction__salary_payment_id", "financial_transaction__salary_advance_id", "financial_transaction__fund_transfer_id", "financial_transaction__adjusts_transaction_id", "financial_transaction__reason", "financial_transaction__created_by", "financial_transaction__idempotency_key", "financial_transaction__created_at")
  SELECT 'financial_transaction', "id", "period_id", "booking_date", "occurred_at", "kind", "payment_id", "refund_id", "expense_payment_id", "salary_payment_id", "salary_advance_id", "fund_transfer_id", "adjusts_transaction_id", "reason", "created_by", "idempotency_key", "created_at" FROM gcmb."financial_transaction";
INSERT INTO gcmb_store."ledger_transaction" (kind, "business_adjustment__id", "business_adjustment__period_id", "business_adjustment__branch_id", "business_adjustment__bill_id", "business_adjustment__expense_id", "business_adjustment__amount_signed", "business_adjustment__reason", "business_adjustment__created_by", "business_adjustment__created_at")
  SELECT 'business_adjustment', "id", "period_id", "branch_id", "bill_id", "expense_id", "amount_signed", "reason", "created_by", "created_at" FROM gcmb."business_adjustment";
INSERT INTO gcmb_store."financial_entry" (kind, "financial_entry__id", "financial_entry__transaction_id", "financial_entry__account_id", "financial_entry__branch_id", "financial_entry__amount_signed", "financial_entry__created_at")
  SELECT 'financial_entry', "id", "transaction_id", "account_id", "branch_id", "amount_signed", "created_at" FROM gcmb."financial_entry";
INSERT INTO gcmb_store."report_io" (kind, "source_import_batch__id", "source_import_batch__branch_id", "source_import_batch__source_system", "source_import_batch__source_file", "source_import_batch__source_sha256", "source_import_batch__period_start", "source_import_batch__period_end", "source_import_batch__row_count", "source_import_batch__imported_at")
  SELECT 'source_import_batch', "id", "branch_id", "source_system", "source_file", "source_sha256", "period_start", "period_end", "row_count", "imported_at" FROM gcmb."source_import_batch";
INSERT INTO gcmb_store."report_io" (kind, "source_import_record__id", "source_import_record__batch_id", "source_import_record__branch_id", "source_import_record__record_type", "source_import_record__source_sheet", "source_import_record__source_row", "source_import_record__business_date", "source_import_record__source_key", "source_import_record__payload", "source_import_record__imported_at")
  SELECT 'source_import_record', "id", "batch_id", "branch_id", "record_type", "source_sheet", "source_row", "business_date", "source_key", "payload", "imported_at" FROM gcmb."source_import_record";
INSERT INTO gcmb_store."report_io" (kind, "export_job__id", "export_job__kind", "export_job__payroll_period_id", "export_job__requested_by", "export_job__filters", "export_job__status", "export_job__attachment_id", "export_job__completed_at", "export_job__created_at")
  SELECT 'export_job', "id", "kind", "payroll_period_id", "requested_by", "filters", "status", "attachment_id", "completed_at", "created_at" FROM gcmb."export_job";
INSERT INTO gcmb_store."equipment_asset_code_counter" (kind, "equipment_asset_code_counter__branch_code", "equipment_asset_code_counter__last_number")
  SELECT 'equipment_asset_code_counter', "branch_code", "last_number" FROM gcmb."equipment_asset_code_counter";
DO $$
DECLARE r record; a bigint; b bigint;
BEGIN
  FOR r IN SELECT * FROM (VALUES ('branch', 'branch'), ('role', 'access_catalog'), ('permission', 'access_catalog'), ('role_permission', 'assignment'), ('branch_manager_assignment', 'assignment'), ('employee_assignment', 'assignment'), ('user_account', 'user_account'), ('employee', 'employee'), ('auth_token', 'security_record'), ('auth_rate_limit', 'security_record'), ('room_qr_session', 'security_record'), ('audit_event', 'activity_history'), ('room_operating_status_history', 'activity_history'), ('booking_event', 'activity_history'), ('finance_request_history', 'activity_history'), ('asset_incident_progress', 'activity_history'), ('attachment', 'file_record'), ('finance_attachment', 'file_record'), ('expense_evidence', 'file_record'), ('room_type', 'catalog_entry'), ('unit', 'catalog_entry'), ('asset_category', 'catalog_entry'), ('expense_category', 'catalog_entry'), ('finance_expense_category', 'catalog_entry'), ('room', 'room'), ('price_rule', 'price_offer'), ('combo', 'price_offer'), ('combo_item', 'offer_item'), ('booking_combo_item', 'offer_item'), ('booking', 'booking'), ('booking_hourly_meter', 'booking'), ('deposit', 'booking'), ('bill', 'booking'), ('tax_invoice_request', 'booking'), ('room_allocation', 'room_allocation'), ('booking_charge', 'sale_line'), ('order_line', 'sale_line'), ('bill_line', 'sale_line'), ('payment_request', 'customer_money_record'), ('payment', 'customer_money_record'), ('checkout_cash_reclassification', 'customer_money_record'), ('deposit_entry', 'customer_money_record'), ('refund_request', 'customer_money_record'), ('tax_invoice_read', 'recipient_event'), ('finance_recurring_expense_notice', 'recipient_event'), ('cash_closing_notification', 'recipient_event'), ('inventory_item', 'product'), ('stock_balance', 'product'), ('menu_item', 'product'), ('fb_order', 'fb_order'), ('stock_receipt', 'stock_document'), ('stock_receipt_line', 'stock_document'), ('stock_movement', 'stock_movement'), ('asset', 'asset'), ('asset_incident', 'asset_case'), ('asset_repair', 'asset_case'), ('asset_transfer', 'asset_case'), ('shift_template', 'shift_record'), ('scheduled_shift', 'shift_record'), ('shift_assignment', 'shift_record'), ('attendance', 'shift_record'), ('attendance_issue', 'shift_record'), ('attendance_period', 'period_control'), ('employee_attendance_closing', 'period_control'), ('payroll_period', 'period_control'), ('financial_period', 'period_control'), ('employee_pay_rate', 'effective_rule'), ('branch_employee_pay_rate', 'effective_rule'), ('payroll_setting', 'effective_rule'), ('operating_policy', 'effective_rule'), ('payroll_calendar_year', 'effective_rule'), ('payroll_calendar', 'effective_rule'), ('branch_payroll_submission', 'payroll_calculation'), ('payroll_entry', 'payroll_calculation'), ('payroll_component', 'payroll_calculation'), ('salary_advance', 'payroll_disbursement'), ('advance_application', 'payroll_disbursement'), ('salary_payment', 'payroll_disbursement'), ('salary_payment_evidence', 'payroll_disbursement'), ('salary_payment_batch', 'payroll_disbursement'), ('salary_payment_batch_evidence', 'payroll_disbursement'), ('financial_account', 'financial_account'), ('bank_transaction', 'bank_transaction'), ('daily_cash_closing', 'cash_closing_record'), ('cash_closing_report', 'cash_closing_record'), ('cash_closing_report_revision', 'cash_closing_record'), ('cash_reconciliation', 'cash_closing_record'), ('cash_closing_handover', 'cash_closing_record'), ('cash_closing_evidence', 'cash_closing_record'), ('cash_closing_revision_evidence', 'cash_closing_record'), ('cash_drawer_funding', 'drawer_operation'), ('cash_drawer_remittance', 'drawer_operation'), ('shift_cash_dispatch', 'drawer_operation'), ('shift_cash_handover', 'drawer_operation'), ('fund_transfer', 'fund_transfer_record'), ('finance_fund_transfer', 'fund_transfer_record'), ('expense', 'expense_record'), ('finance_expense_request', 'expense_record'), ('finance_recurring_expense', 'expense_record'), ('finance_recurring_expense_period', 'expense_record'), ('expense_line', 'expense_detail'), ('expense_approval', 'expense_detail'), ('expense_payment', 'expense_detail'), ('finance_expense_allocation', 'expense_detail'), ('finance_request_stock_receipt', 'expense_detail'), ('financial_transaction', 'ledger_transaction'), ('business_adjustment', 'ledger_transaction'), ('financial_entry', 'financial_entry'), ('source_import_batch', 'report_io'), ('source_import_record', 'report_io'), ('export_job', 'report_io'), ('equipment_asset_code_counter', 'equipment_asset_code_counter')) v(t, c) LOOP
    EXECUTE format('SELECT count(*) FROM gcmb.%I', r.t) INTO a;
    EXECUTE format('SELECT count(*) FROM gcmb_store.%I WHERE kind = %L', r.c, r.t) INTO b;
    IF a <> b THEN RAISE EXCEPTION 'Row count mismatch for %: % vs %', r.t, a, b; END IF;
  END LOOP;
END $$;

-- 3. Keys and constraints (same names as before)
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "advance_application_pkey" UNIQUE ("advance_application__id");
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_pkey" UNIQUE ("asset__id");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "asset_category_pkey" UNIQUE ("asset_category__id");
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_pkey" UNIQUE ("asset_incident__id");
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "asset_incident_progress_pkey" UNIQUE ("asset_incident_progress__id");
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_pkey" UNIQUE ("asset_repair__id");
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_pkey" UNIQUE ("asset_transfer__id");
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "attachment_pkey" UNIQUE ("attachment__id");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_pkey" UNIQUE ("attendance__id");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_issue_pkey" UNIQUE ("attendance_issue__id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "attendance_period_pkey" UNIQUE ("attendance_period__id");
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "audit_event_pkey" UNIQUE ("audit_event__id");
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_rate_limit_pkey" UNIQUE ("auth_rate_limit__bucket_key");
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_token_pkey" UNIQUE ("auth_token__id");
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_pkey" UNIQUE ("bank_transaction__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_pkey" UNIQUE ("bill__id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_pkey" UNIQUE ("bill_line__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_pkey" UNIQUE ("booking__id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_pkey" UNIQUE ("booking_charge__id");
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "booking_combo_item_pkey" UNIQUE ("booking_combo_item__id");
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "booking_event_pkey" UNIQUE ("booking_event__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_pkey" UNIQUE ("booking_hourly_meter__id");
ALTER TABLE "gcmb_store"."branch" ADD CONSTRAINT "branch_pkey" UNIQUE ("branch__id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "branch_employee_pay_rate_pkey" UNIQUE ("branch_employee_pay_rate__branch_id", "branch_employee_pay_rate__employee_id", "branch_employee_pay_rate__effective_from");
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "branch_manager_assignment_pkey" UNIQUE ("branch_manager_assignment__branch_id", "branch_manager_assignment__user_id");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_pkey" UNIQUE ("branch_payroll_submission__period_id", "branch_payroll_submission__employee_id", "branch_payroll_submission__branch_id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_pkey" UNIQUE ("business_adjustment__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_evidence_pkey" UNIQUE ("cash_closing_evidence__closing_id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_handover_pkey" UNIQUE ("cash_closing_handover__closing_id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "cash_closing_notification_pkey" UNIQUE ("cash_closing_notification__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_pkey" UNIQUE ("cash_closing_report__closing_id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_revision_pkey" UNIQUE ("cash_closing_report_revision__closing_id", "cash_closing_report_revision__revision");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_revision_evidence_pkey" UNIQUE ("cash_closing_revision_evidence__closing_id", "cash_closing_revision_evidence__revision");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_pkey" UNIQUE ("cash_drawer_funding__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_pkey" UNIQUE ("cash_drawer_remittance__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_reconciliation_pkey" UNIQUE ("cash_reconciliation__id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "checkout_cash_reclassification_pkey" UNIQUE ("checkout_cash_reclassification__payment_id");
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_pkey" UNIQUE ("combo__id");
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "combo_item_pkey" UNIQUE ("combo_item__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_pkey" UNIQUE ("daily_cash_closing__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "deposit_pkey" UNIQUE ("deposit__id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_pkey" UNIQUE ("deposit_entry__id");
ALTER TABLE "gcmb_store"."employee" ADD CONSTRAINT "employee_pkey" UNIQUE ("employee__id");
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "employee_assignment_pkey" UNIQUE ("employee_assignment__id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "employee_attendance_closing_pkey" UNIQUE ("employee_attendance_closing__period_id", "employee_attendance_closing__employee_id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "employee_pay_rate_pkey" UNIQUE ("employee_pay_rate__id");
ALTER TABLE "gcmb_store"."equipment_asset_code_counter" ADD CONSTRAINT "equipment_asset_code_counter_pkey" UNIQUE ("equipment_asset_code_counter__branch_code");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_pkey" UNIQUE ("expense__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_approval_pkey" UNIQUE ("expense_approval__id");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "expense_category_pkey" UNIQUE ("expense_category__id");
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "expense_evidence_pkey" UNIQUE ("expense_evidence__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_line_pkey" UNIQUE ("expense_line__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_pkey" UNIQUE ("expense_payment__id");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "export_job_pkey" UNIQUE ("export_job__id");
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_pkey" UNIQUE ("fb_order__id");
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "finance_attachment_pkey" UNIQUE ("finance_attachment__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_pkey" UNIQUE ("finance_expense_allocation__id");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_pkey" UNIQUE ("finance_expense_category__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_pkey" UNIQUE ("finance_expense_request__id");
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "finance_fund_transfer_pkey" UNIQUE ("finance_fund_transfer__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_pkey" UNIQUE ("finance_recurring_expense__id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "finance_recurring_expense_notice_pkey" UNIQUE ("finance_recurring_expense_notice__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_pkey" UNIQUE ("finance_recurring_expense_period__id");
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "finance_request_history_pkey" UNIQUE ("finance_request_history__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_request_stock_receipt_pkey" UNIQUE ("finance_request_stock_receipt__request_id", "finance_request_stock_receipt__receipt_id");
ALTER TABLE "gcmb_store"."financial_account" ADD CONSTRAINT "financial_account_pkey" UNIQUE ("financial_account__id");
ALTER TABLE "gcmb_store"."financial_entry" ADD CONSTRAINT "financial_entry_pkey" UNIQUE ("financial_entry__id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "financial_period_pkey" UNIQUE ("financial_period__id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_pkey" UNIQUE ("financial_transaction__id");
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_pkey" UNIQUE ("fund_transfer__id");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "inventory_item_pkey" UNIQUE ("inventory_item__id");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_pkey" UNIQUE ("menu_item__id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "operating_policy_pkey" UNIQUE ("operating_policy__id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_pkey" UNIQUE ("order_line__id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_pkey" UNIQUE ("payment__id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_pkey" UNIQUE ("payment_request__id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_calendar_pkey" UNIQUE ("payroll_calendar__work_date");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_calendar_year_pkey" UNIQUE ("payroll_calendar_year__year");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_component_pkey" UNIQUE ("payroll_component__id");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_entry_pkey" UNIQUE ("payroll_entry__id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "payroll_period_pkey" UNIQUE ("payroll_period__id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_setting_pkey" UNIQUE ("payroll_setting__effective_from");
ALTER TABLE "gcmb_store"."access_catalog" ADD CONSTRAINT "permission_pkey" UNIQUE ("permission__id");
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_pkey" UNIQUE ("price_rule__id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_pkey" UNIQUE ("refund_request__id");
ALTER TABLE "gcmb_store"."access_catalog" ADD CONSTRAINT "role_pkey" UNIQUE ("role__id");
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "role_permission_pkey" UNIQUE ("role_permission__id");
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_pkey" UNIQUE ("room__id");
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_pkey" UNIQUE ("room_allocation__id");
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "room_operating_status_history_pkey" UNIQUE ("room_operating_status_history__id");
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "room_qr_session_pkey" UNIQUE ("room_qr_session__id");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "room_type_pkey" UNIQUE ("room_type__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_pkey" UNIQUE ("salary_advance__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_pkey" UNIQUE ("salary_payment__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_pkey" UNIQUE ("salary_payment_batch__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_evidence_pkey" UNIQUE ("salary_payment_batch_evidence__batch_id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_evidence_pkey" UNIQUE ("salary_payment_evidence__payment_id");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "scheduled_shift_pkey" UNIQUE ("scheduled_shift__id");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_assignment_pkey" UNIQUE ("shift_assignment__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_pkey" UNIQUE ("shift_cash_dispatch__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_pkey" UNIQUE ("shift_cash_handover__id");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_template_pkey" UNIQUE ("shift_template__id");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_batch_pkey" UNIQUE ("source_import_batch__id");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_record_pkey" UNIQUE ("source_import_record__id");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "stock_balance_pkey" UNIQUE ("stock_balance__id");
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_pkey" UNIQUE ("stock_movement__id");
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_pkey" UNIQUE ("stock_receipt__id");
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_line_pkey" UNIQUE ("stock_receipt_line__id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "tax_invoice_read_pkey" UNIQUE ("tax_invoice_read__booking_id", "tax_invoice_read__user_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "tax_invoice_request_pkey" UNIQUE ("tax_invoice_request__booking_id");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "unit_pkey" UNIQUE ("unit__id");
ALTER TABLE "gcmb_store"."user_account" ADD CONSTRAINT "user_account_pkey" UNIQUE ("user_account__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "advance_application_advance_id_key" UNIQUE ("advance_application__advance_id");
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_code_key" UNIQUE ("asset__code");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "asset_category_branch_id_code_key" UNIQUE ("asset_category__branch_id", "asset_category__code");
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "attachment_object_key_key" UNIQUE ("attachment__object_key");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_assignment_id_key" UNIQUE ("attendance__assignment_id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "attendance_period_branch_id_month_key" UNIQUE ("attendance_period__branch_id", "attendance_period__month");
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_token_token_hash_key" UNIQUE ("auth_token__token_hash");
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_provider_account_id_external_id_key" UNIQUE ("bank_transaction__provider", "bank_transaction__account_id", "bank_transaction__external_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_booking_id_key" UNIQUE ("bill__booking_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_id_booking_id_key" UNIQUE ("bill__id", "bill__booking_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_id_branch_id_key" UNIQUE ("bill__id", "bill__branch_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_number_key" UNIQUE ("bill__number");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_booking_charge_id_key" UNIQUE ("bill_line__booking_charge_id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_order_line_id_key" UNIQUE ("bill_line__order_line_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_code_key" UNIQUE ("booking__code");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_id_branch_id_key" UNIQUE ("booking__id", "booking__branch_id");
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "booking_combo_item_booking_id_menu_item_id_key" UNIQUE ("booking_combo_item__booking_id", "booking_combo_item__menu_item_id");
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "booking_combo_item_id_booking_id_key" UNIQUE ("booking_combo_item__id", "booking_combo_item__booking_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_booking_id_key" UNIQUE ("booking_hourly_meter__booking_id");
ALTER TABLE "gcmb_store"."branch" ADD CONSTRAINT "branch_code_key" UNIQUE ("branch__code");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "cash_closing_notification_once" UNIQUE ("cash_closing_notification__closing_id", "cash_closing_notification__report_version", "cash_closing_notification__recipient_id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_code_key" UNIQUE ("cash_drawer_funding__code");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_idempotency_key_key" UNIQUE ("cash_drawer_funding__idempotency_key");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_idempotency_key_key" UNIQUE ("cash_drawer_remittance__idempotency_key");
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_code_version_key" UNIQUE ("combo__code", "combo__version");
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "combo_item_combo_id_menu_item_id_key" UNIQUE ("combo_item__combo_id", "combo_item__menu_item_id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_account_id_business_date_key" UNIQUE ("daily_cash_closing__account_id", "daily_cash_closing__business_date");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "deposit_booking_id_key" UNIQUE ("deposit__booking_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_idempotency_key_key" UNIQUE ("deposit_entry__idempotency_key");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_payment_id_key" UNIQUE ("deposit_entry__payment_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_refund_id_key" UNIQUE ("deposit_entry__refund_id");
ALTER TABLE "gcmb_store"."employee" ADD CONSTRAINT "employee_code_key" UNIQUE ("employee__code");
ALTER TABLE "gcmb_store"."employee" ADD CONSTRAINT "employee_identity_number_key" UNIQUE ("employee__identity_number");
ALTER TABLE "gcmb_store"."employee" ADD CONSTRAINT "employee_user_id_key" UNIQUE ("employee__user_id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_code_key" UNIQUE ("expense__code");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "expense_category_code_key" UNIQUE ("expense_category__code");
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "expense_evidence_expense_id_attachment_id_key" UNIQUE ("expense_evidence__expense_id", "expense_evidence__attachment_id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_idempotency_key_key" UNIQUE ("expense_payment__idempotency_key");
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_id_booking_id_key" UNIQUE ("fb_order__id", "fb_order__booking_id");
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_id_branch_id_key" UNIQUE ("fb_order__id", "fb_order__branch_id");
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_idempotency_key_key" UNIQUE ("fb_order__idempotency_key");
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "finance_attachment_object_key_key" UNIQUE ("finance_attachment__object_key");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_request_id_period_month_key" UNIQUE ("finance_expense_allocation__request_id", "finance_expense_allocation__period_month");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_request_id_seq_key" UNIQUE ("finance_expense_allocation__request_id", "finance_expense_allocation__seq");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_code_key" UNIQUE ("finance_expense_category__code");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_name_key" UNIQUE ("finance_expense_category__name");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_code_key" UNIQUE ("finance_expense_request__code");
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "finance_fund_transfer_code_key" UNIQUE ("finance_fund_transfer__code");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "finance_recurring_expense_notice_unique" UNIQUE ("finance_recurring_expense_notice__period_id", "finance_recurring_expense_notice__recipient_id", "finance_recurring_expense_notice__reminder_type", "finance_recurring_expense_notice__reminder_date");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_request_id_key" UNIQUE ("finance_recurring_expense_period__request_id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_unique" UNIQUE ("finance_recurring_expense_period__recurring_id", "finance_recurring_expense_period__period_month");
ALTER TABLE "gcmb_store"."financial_account" ADD CONSTRAINT "financial_account_code_key" UNIQUE ("financial_account__code");
ALTER TABLE "gcmb_store"."financial_entry" ADD CONSTRAINT "financial_entry_transaction_id_account_id_branch_id_key" UNIQUE ("financial_entry__transaction_id", "financial_entry__account_id", "financial_entry__branch_id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "financial_period_month_key" UNIQUE ("financial_period__month");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_expense_payment_id_key" UNIQUE ("financial_transaction__expense_payment_id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_fund_transfer_id_key" UNIQUE ("financial_transaction__fund_transfer_id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_idempotency_key_key" UNIQUE ("financial_transaction__idempotency_key");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_payment_id_key" UNIQUE ("financial_transaction__payment_id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_refund_id_key" UNIQUE ("financial_transaction__refund_id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_salary_advance_id_key" UNIQUE ("financial_transaction__salary_advance_id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_salary_payment_id_key" UNIQUE ("financial_transaction__salary_payment_id");
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_idempotency_key_key" UNIQUE ("fund_transfer__idempotency_key");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "inventory_item_branch_id_sku_key" UNIQUE ("inventory_item__branch_id", "inventory_item__sku");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "inventory_item_id_branch_id_key" UNIQUE ("inventory_item__id", "inventory_item__branch_id");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_branch_id_code_key" UNIQUE ("menu_item__branch_id", "menu_item__code");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_id_branch_id_key" UNIQUE ("menu_item__id", "menu_item__branch_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_bank_transaction_id_key" UNIQUE ("payment__bank_transaction_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_id_booking_id_key" UNIQUE ("payment__id", "payment__booking_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_idempotency_key_key" UNIQUE ("payment__idempotency_key");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_id_key" UNIQUE ("payment__request_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_id_booking_id_key" UNIQUE ("payment_request__id", "payment_request__booking_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_reference_code_key" UNIQUE ("payment_request__reference_code");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_entry_period_id_employee_id_key" UNIQUE ("payroll_entry__period_id", "payroll_entry__employee_id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "payroll_period_month_key" UNIQUE ("payroll_period__month");
ALTER TABLE "gcmb_store"."access_catalog" ADD CONSTRAINT "permission_code_key" UNIQUE ("permission__code");
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_code_version_unique" UNIQUE ("price_rule__code", "price_rule__version");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_checkout_bill_unique" UNIQUE ("refund_request__checkout_bill_id");
ALTER TABLE "gcmb_store"."access_catalog" ADD CONSTRAINT "role_code_key" UNIQUE ("role__code");
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "role_permission_role_id_permission_id_key" UNIQUE ("role_permission__role_id", "role_permission__permission_id");
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_branch_id_code_key" UNIQUE ("room__branch_id", "room__code");
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_id_branch_id_key" UNIQUE ("room__id", "room__branch_id");
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_id_booking_id_key" UNIQUE ("room_allocation__id", "room_allocation__booking_id");
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "room_qr_session_token_hash_key" UNIQUE ("room_qr_session__token_hash");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "room_type_code_key" UNIQUE ("room_type__code");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_idempotency_key_key" UNIQUE ("salary_advance__idempotency_key");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_idempotency_key_key" UNIQUE ("salary_payment__idempotency_key");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "scheduled_shift_branch_id_template_id_work_date_key" UNIQUE ("scheduled_shift__branch_id", "scheduled_shift__template_id", "scheduled_shift__work_date");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_branch_id_business_date_shift_number_key" UNIQUE ("shift_cash_dispatch__branch_id", "shift_cash_dispatch__business_date", "shift_cash_dispatch__shift_number");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_branch_id_business_date_shift_number_key" UNIQUE ("shift_cash_handover__branch_id", "shift_cash_handover__business_date", "shift_cash_handover__shift_number");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_template_code_key" UNIQUE ("shift_template__code");
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_template_start_minute_end_minute_key" UNIQUE ("shift_template__start_minute", "shift_template__end_minute");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_batch_branch_id_source_system_source_sha256_key" UNIQUE ("source_import_batch__branch_id", "source_import_batch__source_system", "source_import_batch__source_sha256");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_record_batch_id_source_sheet_source_row_key" UNIQUE ("source_import_record__batch_id", "source_import_record__source_sheet", "source_import_record__source_row");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "stock_balance_inventory_item_id_key" UNIQUE ("stock_balance__inventory_item_id");
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_idempotency_key_key" UNIQUE ("stock_movement__idempotency_key");
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_code_key" UNIQUE ("stock_receipt__code");
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_id_branch_id_key" UNIQUE ("stock_receipt__id", "stock_receipt__branch_id");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "unit_code_key" UNIQUE ("unit__code");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "advance_application_amount_check" CHECK (NOT (kind = 'advance_application') OR (("advance_application__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_purchase_value_check" CHECK (NOT (kind = 'asset') OR ((("asset__purchase_value" IS NULL) OR ("asset__purchase_value" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_status_check" CHECK (NOT (kind = 'asset') OR ((("asset__status")::text = ANY ((ARRAY['IN_USE'::character varying, 'BROKEN'::character varying, 'REPAIRING'::character varying, 'IN_TRANSIT'::character varying, 'RETIRED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "ck_asset_warranty_expiry" CHECK (NOT (kind = 'asset') OR ((("asset__warranty_expiry" IS NULL) OR ("asset__purchase_date" IS NULL) OR ("asset__warranty_expiry" >= "asset__purchase_date"))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_handling_plan_check" CHECK (NOT (kind = 'asset_incident') OR ((("asset_incident__handling_plan" IS NULL) OR (("asset_incident__handling_plan")::text = ANY ((ARRAY['REPAIR'::character varying, 'REPLACE'::character varying, 'NO_ACTION'::character varying])::text[])))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "ck_asset_incident_priority" CHECK (NOT (kind = 'asset_incident') OR ((("asset_incident__priority")::text = ANY ((ARRAY['LOW'::character varying, 'NORMAL'::character varying, 'HIGH'::character varying, 'URGENT'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "ck_asset_incident_severity" CHECK (NOT (kind = 'asset_incident') OR ((("asset_incident__severity")::text = ANY ((ARRAY['LOW'::character varying, 'MEDIUM'::character varying, 'HIGH'::character varying, 'CRITICAL'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "ck_asset_incident_status_v37" CHECK (NOT (kind = 'asset_incident') OR ((("asset_incident__status")::text = ANY ((ARRAY['REPORTED'::character varying, 'WAITING_APPROVAL'::character varying, 'REJECTED'::character varying, 'ASSESSED'::character varying, 'IN_PROGRESS'::character varying, 'VERIFIED'::character varying, 'CLOSED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_actual_cost_check" CHECK (NOT (kind = 'asset_repair') OR ((("asset_repair__actual_cost" IS NULL) OR ("asset_repair__actual_cost" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_asset_condition_check" CHECK (NOT (kind = 'asset_repair') OR ((("asset_repair__asset_condition")::text = ANY ((ARRAY['IN_USE'::character varying, 'REPAIRING'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_check" CHECK (NOT (kind = 'asset_repair') OR ((("asset_repair__finished_at" IS NULL) OR (("asset_repair__started_at" IS NOT NULL) AND ("asset_repair__finished_at" >= "asset_repair__started_at")))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_planned_cost_check" CHECK (NOT (kind = 'asset_repair') OR ((("asset_repair__planned_cost" IS NULL) OR ("asset_repair__planned_cost" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_check" CHECK (NOT (kind = 'asset_transfer') OR (("asset_transfer__from_branch_id" <> "asset_transfer__to_branch_id")));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_check1" CHECK (NOT (kind = 'asset_transfer') OR ((("asset_transfer__received_at" IS NULL) OR (("asset_transfer__handed_over_at" IS NOT NULL) AND ("asset_transfer__received_at" >= "asset_transfer__handed_over_at")))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_check2" CHECK (NOT (kind = 'asset_transfer') OR (((("asset_transfer__status")::text <> 'COMPLETED'::text) OR (("asset_transfer__received_at" IS NOT NULL) AND ("asset_transfer__received_by" IS NOT NULL) AND ("asset_transfer__handed_over_by" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_status_check" CHECK (NOT (kind = 'asset_transfer') OR ((("asset_transfer__status")::text = ANY ((ARRAY['REQUESTED'::character varying, 'IN_TRANSIT'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "attachment_byte_size_check" CHECK (NOT (kind = 'attachment') OR (("attachment__byte_size" >= 0)));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_check" CHECK (NOT (kind = 'attendance') OR ((("attendance__break_minutes" >= 0) AND ("attendance__worked_minutes" >= 0))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_check1" CHECK (NOT (kind = 'attendance') OR ((("attendance__actual_out" IS NULL) OR (("attendance__actual_in" IS NOT NULL) AND ("attendance__actual_out" >= "attendance__actual_in")))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_status_valid" CHECK (NOT (kind = 'attendance') OR ((("attendance__status")::text = ANY ((ARRAY['WORKED'::character varying, 'ABSENT'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_issue_status_check" CHECK (NOT (kind = 'attendance_issue') OR ((("attendance_issue__status")::text = ANY ((ARRAY['OPEN'::character varying, 'RESOLVED'::character varying, 'REJECTED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "attendance_period_check" CHECK (NOT (kind = 'attendance_period') OR (((("attendance_period__status")::text <> 'CLOSED'::text) OR (("attendance_period__closed_by" IS NOT NULL) AND ("attendance_period__closed_at" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "attendance_period_month_check" CHECK (NOT (kind = 'attendance_period') OR (("attendance_period__month" = (date_trunc('month'::text, ("attendance_period__month")::timestamp with time zone))::date)));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "attendance_period_status_check" CHECK (NOT (kind = 'attendance_period') OR ((("attendance_period__status")::text = ANY ((ARRAY['OPEN'::character varying, 'CLOSED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_rate_limit_attempts_check" CHECK (NOT (kind = 'auth_rate_limit') OR (("auth_rate_limit__attempts" > 0)));
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_token_check" CHECK (NOT (kind = 'auth_token') OR (("auth_token__expires_at" > "auth_token__created_at")));
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_token_failed_attempts_check" CHECK (NOT (kind = 'auth_token') OR (("auth_token__failed_attempts" >= 0)));
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_token_kind_check" CHECK (NOT (kind = 'auth_token') OR ((("auth_token__kind")::text = ANY ((ARRAY['SESSION'::character varying, 'PASSWORD_RESET'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_amount_check" CHECK (NOT (kind = 'bank_transaction') OR (("bank_transaction__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_direction_check" CHECK (NOT (kind = 'bank_transaction') OR ((("bank_transaction__direction")::text = ANY ((ARRAY['IN'::character varying, 'OUT'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_match_status_check" CHECK (NOT (kind = 'bank_transaction') OR ((("bank_transaction__match_status")::text = ANY ((ARRAY['UNMATCHED'::character varying, 'MATCHED'::character varying, 'EXCEPTION'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_resolution_status_check" CHECK (NOT (kind = 'bank_transaction') OR ((("bank_transaction__resolution_status")::text = ANY ((ARRAY['UNRESOLVED'::character varying, 'RESOLVED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "sepay_exception_resolution_complete" CHECK (NOT (kind = 'bank_transaction') OR ((((("bank_transaction__resolution_status")::text = 'UNRESOLVED'::text) AND ("bank_transaction__resolved_at" IS NULL) AND ("bank_transaction__resolved_by" IS NULL) AND ("bank_transaction__resolution_note" IS NULL)) OR ((("bank_transaction__resolution_status")::text = 'RESOLVED'::text) AND ("bank_transaction__resolved_at" IS NOT NULL) AND ("bank_transaction__resolved_by" IS NOT NULL) AND ("bank_transaction__resolution_note" IS NOT NULL) AND (length(TRIM(BOTH FROM "bank_transaction__resolution_note")) > 0)))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_check" CHECK (NOT (kind = 'bill') OR ((("bill__gross_amount" >= (0)::numeric) AND ("bill__discount_amount" >= (0)::numeric) AND ("bill__discount_amount" <= "bill__gross_amount"))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_check1" CHECK (NOT (kind = 'bill') OR (("bill__net_amount" = ("bill__gross_amount" - "bill__discount_amount"))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_planned_cash_valid" CHECK (NOT (kind = 'bill') OR ((("bill__planned_cash" >= (0)::numeric) AND ("bill__planned_cash_tendered" >= "bill__planned_cash") AND (("bill__planned_cash" > (0)::numeric) OR ("bill__planned_cash_tendered" = (0)::numeric)))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_status_check" CHECK (NOT (kind = 'bill') OR ((("bill__status")::text = ANY ((ARRAY['DRAFT'::character varying, 'ISSUED'::character varying, 'SETTLED'::character varying, 'VOID'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_check" CHECK (NOT (kind = 'bill_line') OR ((("bill_line__quantity" > (0)::numeric) AND ("bill_line__unit_price" >= (0)::numeric) AND ("bill_line__amount" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_check1" CHECK (NOT (kind = 'bill_line') OR ((num_nonnulls("bill_line__booking_charge_id", "bill_line__order_line_id") = 1)));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_check" CHECK (NOT (kind = 'booking') OR (("booking__planned_end" > "booking__planned_start")));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_check1" CHECK (NOT (kind = 'booking') OR ((("booking__actual_checkout" IS NULL) OR (("booking__actual_checkin" IS NOT NULL) AND ("booking__actual_checkout" >= "booking__actual_checkin")))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_guest_count_check" CHECK (NOT (kind = 'booking') OR (("booking__guest_count" > 0)));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_refund_cutoff_minutes_check" CHECK (NOT (kind = 'booking') OR (("booking__refund_cutoff_minutes" >= 0)));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_status_check" CHECK (NOT (kind = 'booking') OR ((("booking__status")::text = ANY ((ARRAY['DRAFT'::character varying, 'CONFIRMED'::character varying, 'IN_HOUSE'::character varying, 'COMPLETED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "ck_booking_combo_drink_quantity_range" CHECK (NOT (kind = 'booking') OR ((("booking__combo_included_drink_quantity" >= 0) AND ("booking__combo_included_drink_quantity" <= 20))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "ck_booking_combo_food_quantity_range" CHECK (NOT (kind = 'booking') OR ((("booking__combo_included_food_quantity" >= 0) AND ("booking__combo_included_food_quantity" <= 20))));
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_check" CHECK (NOT (kind = 'booking_charge') OR ((("booking_charge__quantity" > (0)::numeric) AND ("booking_charge__unit_price" >= (0)::numeric) AND ("booking_charge__amount" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_status_check" CHECK (NOT (kind = 'booking_charge') OR ((("booking_charge__status")::text = ANY ((ARRAY['ACTIVE'::character varying, 'SUPERSEDED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "booking_combo_item_included_quantity_check" CHECK (NOT (kind = 'booking_combo_item') OR (("booking_combo_item__included_quantity" > (0)::numeric)));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_check" CHECK (NOT (kind = 'booking_hourly_meter') OR ((("booking_hourly_meter__reserved_until" > "booking_hourly_meter__billed_from") AND ("booking_hourly_meter__hourly_price" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_check1" CHECK (NOT (kind = 'booking_hourly_meter') OR ((((("booking_hourly_meter__status")::text = 'RUNNING'::text) AND ("booking_hourly_meter__stopped_at" IS NULL) AND ("booking_hourly_meter__billed_minutes" IS NULL) AND ("booking_hourly_meter__amount" IS NULL) AND ("booking_hourly_meter__stopped_by" IS NULL)) OR ((("booking_hourly_meter__status")::text = 'STOPPED'::text) AND ("booking_hourly_meter__stopped_at" IS NOT NULL) AND ("booking_hourly_meter__billed_minutes" IS NOT NULL) AND ("booking_hourly_meter__billed_minutes" >= 0) AND ("booking_hourly_meter__amount" IS NOT NULL) AND ("booking_hourly_meter__amount" >= (0)::numeric) AND ("booking_hourly_meter__stopped_by" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_status_check" CHECK (NOT (kind = 'booking_hourly_meter') OR ((("booking_hourly_meter__status")::text = ANY ((ARRAY['RUNNING'::character varying, 'STOPPED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."branch" ADD CONSTRAINT "branch_check" CHECK (NOT (kind = 'branch') OR ((("branch__closed_on" IS NULL) OR ("branch__opened_on" IS NULL) OR ("branch__closed_on" >= "branch__opened_on"))));
ALTER TABLE "gcmb_store"."branch" ADD CONSTRAINT "branch_status_check" CHECK (NOT (kind = 'branch') OR ((("branch__status")::text = ANY ((ARRAY['ACTIVE'::character varying, 'SUSPENDED'::character varying, 'CLOSED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "branch_employee_pay_rate_hourly_rate_check" CHECK (NOT (kind = 'branch_employee_pay_rate') OR (("branch_employee_pay_rate__hourly_rate" > (0)::numeric)));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_bonus_check" CHECK (NOT (kind = 'branch_payroll_submission') OR (("branch_payroll_submission__bonus" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_minutes_check" CHECK (NOT (kind = 'branch_payroll_submission') OR (("branch_payroll_submission__minutes" >= 0)));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_penalty_check" CHECK (NOT (kind = 'branch_payroll_submission') OR (("branch_payroll_submission__penalty" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_wage_check" CHECK (NOT (kind = 'branch_payroll_submission') OR (("branch_payroll_submission__wage" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_amount_signed_check" CHECK (NOT (kind = 'business_adjustment') OR (("business_adjustment__amount_signed" <> (0)::numeric)));
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_check" CHECK (NOT (kind = 'business_adjustment') OR ((num_nonnulls("business_adjustment__bill_id", "business_adjustment__expense_id") = 1)));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_handover_check" CHECK (NOT (kind = 'cash_closing_handover') OR ((("cash_closing_handover__received_by" IS NULL) = ("cash_closing_handover__received_at" IS NULL))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_handover_check1" CHECK (NOT (kind = 'cash_closing_handover') OR ((("cash_closing_handover__received_at" IS NULL) OR ("cash_closing_handover__received_at" >= "cash_closing_handover__requested_at"))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_state_check" CHECK (NOT (kind = 'cash_closing_report') OR ((("cash_closing_report__state")::text = ANY ((ARRAY['SUBMITTED'::character varying, 'NEEDS_EXPLANATION'::character varying, 'RECONCILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_revision_revision_check" CHECK (NOT (kind = 'cash_closing_report_revision') OR (("cash_closing_report_revision__revision" > 0)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_amount_check" CHECK (NOT (kind = 'cash_drawer_funding') OR ((("cash_drawer_funding__amount" >= (500000)::numeric) AND ("cash_drawer_funding__amount" <= (1000000)::numeric))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_check" CHECK (NOT (kind = 'cash_drawer_funding') OR ((((("cash_drawer_funding__status")::text = 'REQUESTED'::text) AND ("cash_drawer_funding__processed_by" IS NULL) AND ("cash_drawer_funding__processed_at" IS NULL)) OR ((("cash_drawer_funding__status")::text <> 'REQUESTED'::text) AND ("cash_drawer_funding__processed_by" IS NOT NULL) AND ("cash_drawer_funding__processed_at" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_check1" CHECK (NOT (kind = 'cash_drawer_funding') OR (((("cash_drawer_funding__status")::text <> 'REJECTED'::text) OR (length(TRIM(BOTH FROM "cash_drawer_funding__resolution_note")) > 0))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_reason_check" CHECK (NOT (kind = 'cash_drawer_funding') OR ((length(TRIM(BOTH FROM "cash_drawer_funding__reason")) > 0)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_status_check" CHECK (NOT (kind = 'cash_drawer_funding') OR ((("cash_drawer_funding__status")::text = ANY ((ARRAY['REQUESTED'::character varying, 'PAID'::character varying, 'REJECTED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "complete_drawer_payment_evidence" CHECK (NOT (kind = 'cash_drawer_funding') OR (((("cash_drawer_funding__evidence_object_key" IS NULL) AND ("cash_drawer_funding__evidence_original_name" IS NULL) AND ("cash_drawer_funding__evidence_mime_type" IS NULL)) OR (("cash_drawer_funding__evidence_object_key" IS NOT NULL) AND ("cash_drawer_funding__evidence_original_name" IS NOT NULL) AND ("cash_drawer_funding__evidence_mime_type" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "complete_drawer_recipient" CHECK (NOT (kind = 'cash_drawer_funding') OR (((("cash_drawer_funding__recipient_name" IS NULL) AND ("cash_drawer_funding__recipient_bank_name" IS NULL) AND ("cash_drawer_funding__recipient_bank_account" IS NULL) AND ("cash_drawer_funding__recipient_bank_holder" IS NULL)) OR (("cash_drawer_funding__recipient_name" IS NOT NULL) AND ("cash_drawer_funding__recipient_bank_name" IS NOT NULL) AND ("cash_drawer_funding__recipient_bank_account" IS NOT NULL) AND ("cash_drawer_funding__recipient_bank_holder" IS NOT NULL) AND (length(TRIM(BOTH FROM "cash_drawer_funding__recipient_name")) > 0) AND (length(TRIM(BOTH FROM "cash_drawer_funding__recipient_bank_name")) > 0) AND (("cash_drawer_funding__recipient_bank_account")::text ~ '^[A-Za-z0-9]{3,60}$'::text) AND (length(TRIM(BOTH FROM "cash_drawer_funding__recipient_bank_holder")) > 0)))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_amount_check" CHECK (NOT (kind = 'cash_drawer_remittance') OR (("cash_drawer_remittance__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_check" CHECK (NOT (kind = 'cash_drawer_remittance') OR (("cash_drawer_remittance__balance_before" >= "cash_drawer_remittance__amount")));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_reason_check" CHECK (NOT (kind = 'cash_drawer_remittance') OR ((length(TRIM(BOTH FROM "cash_drawer_remittance__reason")) > 0)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "full_drawer_sweep_balance" CHECK (NOT (kind = 'cash_drawer_remittance') OR (((NOT "cash_drawer_remittance__full_sweep") OR (("cash_drawer_remittance__balance_before" IS NOT NULL) AND ("cash_drawer_remittance__balance_before" = "cash_drawer_remittance__amount")))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_reconciliation_decision_check" CHECK (NOT (kind = 'cash_reconciliation') OR ((("cash_reconciliation__decision")::text = ANY ((ARRAY['NEEDS_EXPLANATION'::character varying, 'RECONCILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "ck_combo_included_fnb_quantity_nonnegative" CHECK (NOT (kind = 'combo') OR (("combo__included_fnb_quantity" >= 0)));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "ck_combo_included_food_quantity_range" CHECK (NOT (kind = 'combo') OR ((("combo__included_food_quantity" >= 0) AND ("combo__included_food_quantity" <= 20))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_check" CHECK (NOT (kind = 'combo') OR ((("combo__version" > 0) AND ("combo__duration_minutes" > 0))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_check1" CHECK (NOT (kind = 'combo') OR ((("combo__price" >= (0)::numeric) AND ("combo__deposit_required" >= (0)::numeric) AND ("combo__overtime_hourly_price" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_check2" CHECK (NOT (kind = 'combo') OR ((("combo__valid_to" IS NULL) OR ("combo__valid_to" > "combo__valid_from"))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_day_group_check" CHECK (NOT (kind = 'combo') OR ((("combo__day_group")::text = ANY ((ARRAY['ALL'::character varying, 'MON_THU'::character varying, 'FRI_SUN'::character varying, 'WEEKDAY'::character varying, 'WEEKEND'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_guest_range_check" CHECK (NOT (kind = 'combo') OR ((("combo__min_guests" > 0) AND (("combo__max_guests" IS NULL) OR ("combo__max_guests" >= "combo__min_guests")))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_mode_check" CHECK (NOT (kind = 'combo') OR ((("combo__mode")::text = ANY ((ARRAY['CINEMA'::character varying, 'MUSIC_BOX'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_schedule_check" CHECK (NOT (kind = 'combo') OR (((("combo__minute_from" >= 0) AND ("combo__minute_from" <= 1439)) AND (("combo__minute_to" >= 1) AND ("combo__minute_to" <= 1440)) AND ("combo__minute_from" <> "combo__minute_to"))));
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "combo_item_quantity_check" CHECK (NOT (kind = 'combo_item') OR (("combo_item__quantity" > (0)::numeric)));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_check" CHECK (NOT (kind = 'daily_cash_closing') OR ((("daily_cash_closing__opening_amount" >= (0)::numeric) AND ("daily_cash_closing__cash_in" >= (0)::numeric) AND ("daily_cash_closing__cash_out" >= (0)::numeric) AND ("daily_cash_closing__actual_closing" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_check1" CHECK (NOT (kind = 'daily_cash_closing') OR (("daily_cash_closing__expected_closing" = (("daily_cash_closing__opening_amount" + "daily_cash_closing__cash_in") - "daily_cash_closing__cash_out"))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_check2" CHECK (NOT (kind = 'daily_cash_closing') OR (("daily_cash_closing__variance" = ("daily_cash_closing__actual_closing" - "daily_cash_closing__expected_closing"))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_check3" CHECK (NOT (kind = 'daily_cash_closing') OR (((("daily_cash_closing__status")::text <> 'RECONCILED'::text) OR ("daily_cash_closing__variance" = (0)::numeric) OR (length(TRIM(BOTH FROM "daily_cash_closing__explanation")) > 0))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_status_check" CHECK (NOT (kind = 'daily_cash_closing') OR ((("daily_cash_closing__status")::text = ANY ((ARRAY['DRAFT'::character varying, 'SUBMITTED'::character varying, 'RECONCILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "explained_reconciled_variance" CHECK (NOT (kind = 'daily_cash_closing') OR (((("daily_cash_closing__status")::text <> 'RECONCILED'::text) OR ("daily_cash_closing__variance" = (0)::numeric) OR (COALESCE(length(TRIM(BOTH FROM "daily_cash_closing__explanation")), 0) > 0))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_amount_check" CHECK (NOT (kind = 'deposit_entry') OR (("deposit_entry__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_check" CHECK (NOT (kind = 'deposit_entry') OR ((((("deposit_entry__kind")::text = 'RECEIVE'::text) AND ("deposit_entry__payment_id" IS NOT NULL) AND ("deposit_entry__bill_id" IS NULL) AND ("deposit_entry__refund_id" IS NULL)) OR ((("deposit_entry__kind")::text = 'APPLY'::text) AND ("deposit_entry__payment_id" IS NULL) AND ("deposit_entry__bill_id" IS NOT NULL) AND ("deposit_entry__refund_id" IS NULL)) OR ((("deposit_entry__kind")::text = 'REFUND'::text) AND ("deposit_entry__payment_id" IS NULL) AND ("deposit_entry__bill_id" IS NULL) AND ("deposit_entry__refund_id" IS NOT NULL)) OR ((("deposit_entry__kind")::text = 'FORFEIT'::text) AND ("deposit_entry__payment_id" IS NULL) AND ("deposit_entry__bill_id" IS NULL) AND ("deposit_entry__refund_id" IS NULL)))));
ALTER TABLE "gcmb_store"."employee" ADD CONSTRAINT "employee_check" CHECK (NOT (kind = 'employee') OR ((("employee__resigned_on" IS NULL) OR ("employee__resigned_on" >= "employee__hired_on"))));
ALTER TABLE "gcmb_store"."employee" ADD CONSTRAINT "employee_status_check" CHECK (NOT (kind = 'employee') OR ((("employee__status")::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying, 'RESIGNED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "employee_assignment_check" CHECK (NOT (kind = 'employee_assignment') OR ((("employee_assignment__valid_to" IS NULL) OR ("employee_assignment__valid_to" > "employee_assignment__valid_from"))));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "employee_pay_rate_check" CHECK (NOT (kind = 'employee_pay_rate') OR ((("employee_pay_rate__valid_to" IS NULL) OR ("employee_pay_rate__valid_to" > "employee_pay_rate__valid_from"))));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "employee_pay_rate_hourly_rate_check" CHECK (NOT (kind = 'employee_pay_rate') OR (("employee_pay_rate__hourly_rate" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."equipment_asset_code_counter" ADD CONSTRAINT "equipment_asset_code_counter_last_number_check" CHECK (NOT (kind = 'equipment_asset_code_counter') OR (("equipment_asset_code_counter__last_number" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_check" CHECK (NOT (kind = 'expense') OR ((("expense__amount" > (0)::numeric) AND ("expense__approval_threshold_snapshot" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_check1" CHECK (NOT (kind = 'expense') OR ((("expense__approved_amount" IS NULL) OR (("expense__approved_amount" > (0)::numeric) AND ("expense__approved_amount" <= "expense__amount")))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_check2" CHECK (NOT (kind = 'expense') OR ((((("expense__kind")::text = 'REIMBURSEMENT'::text) AND (("expense__payment_source")::text = 'PERSONAL'::text) AND ("expense__personal_payer_id" IS NOT NULL)) OR ((("expense__kind")::text = 'PAYMENT'::text) AND (("expense__payment_source")::text = ANY ((ARRAY['CENTRAL'::character varying, 'BRANCH_FUND'::character varying])::text[])) AND ("expense__personal_payer_id" IS NULL)))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_class_snapshot_check" CHECK (NOT (kind = 'expense') OR ((("expense__class_snapshot")::text = ANY ((ARRAY['OPEX'::character varying, 'CAPEX'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_status_check" CHECK (NOT (kind = 'expense') OR ((("expense__status")::text = ANY ((ARRAY['DRAFT'::character varying, 'SUBMITTED'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'PAID'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_approval_approved_amount_check" CHECK (NOT (kind = 'expense_approval') OR ((("expense_approval__approved_amount" IS NULL) OR ("expense_approval__approved_amount" > (0)::numeric))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_approval_decision_check" CHECK (NOT (kind = 'expense_approval') OR ((("expense_approval__decision")::text = ANY ((ARRAY['APPROVE'::character varying, 'REJECT'::character varying, 'RETURN'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "expense_category_class_check" CHECK (NOT (kind = 'expense_category') OR ((("expense_category__class")::text = ANY ((ARRAY['OPEX'::character varying, 'CAPEX'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_line_check" CHECK (NOT (kind = 'expense_line') OR ((("expense_line__quantity" > (0)::numeric) AND ("expense_line__unit_price" >= (0)::numeric) AND ("expense_line__amount" = round(("expense_line__quantity" * "expense_line__unit_price"), 0)))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_amount_check" CHECK (NOT (kind = 'expense_payment') OR (("expense_payment__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_check" CHECK (NOT (kind = 'expense_payment') OR (((("expense_payment__status")::text <> 'PAID'::text) OR ("expense_payment__paid_at" IS NOT NULL))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_status_check" CHECK (NOT (kind = 'expense_payment') OR ((("expense_payment__status")::text = ANY ((ARRAY['PENDING'::character varying, 'PAID'::character varying, 'FAILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "export_job_check" CHECK (NOT (kind = 'export_job') OR (((("export_job__kind")::text = 'PAYROLL'::text) = ("export_job__payroll_period_id" IS NOT NULL))));
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "export_job_kind_check" CHECK (NOT (kind = 'export_job') OR ((("export_job__kind")::text = ANY ((ARRAY['PAYROLL'::character varying, 'TAX_SOURCE'::character varying, 'EXPENSE_EVIDENCE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "export_job_status_check" CHECK (NOT (kind = 'export_job') OR ((("export_job__status")::text = ANY ((ARRAY['PENDING'::character varying, 'COMPLETED'::character varying, 'FAILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_check" CHECK (NOT (kind = 'fb_order') OR ((((("fb_order__channel")::text = 'STAFF'::text) AND ("fb_order__created_by" IS NOT NULL) AND ("fb_order__qr_session_id" IS NULL)) OR ((("fb_order__channel")::text = 'ROOM_QR'::text) AND ("fb_order__qr_session_id" IS NOT NULL) AND ("fb_order__created_by" IS NULL)))));
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_status_check" CHECK (NOT (kind = 'fb_order') OR ((("fb_order__status")::text = ANY ((ARRAY['PENDING'::character varying, 'ACCEPTED'::character varying, 'SERVED'::character varying, 'REJECTED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "finance_attachment_byte_size_check" CHECK (NOT (kind = 'finance_attachment') OR (("finance_attachment__byte_size" > 0)));
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "finance_attachment_kind_check" CHECK (NOT (kind = 'finance_attachment') OR ((("finance_attachment__kind")::text = ANY ((ARRAY['TRANSFER_PROOF'::character varying, 'INVOICE'::character varying, 'PAYMENT_PROOF'::character varying, 'ADJUSTMENT_EVIDENCE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "finance_attachment_owner_type_check" CHECK (NOT (kind = 'finance_attachment') OR ((("finance_attachment__owner_type")::text = ANY ((ARRAY['FUND_TRANSFER'::character varying, 'EXPENSE_REQUEST'::character varying, 'FINANCIAL_TRANSACTION'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_amount_check" CHECK (NOT (kind = 'finance_expense_allocation') OR (("finance_expense_allocation__amount" > 0)));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_period_month_check" CHECK (NOT (kind = 'finance_expense_allocation') OR (("finance_expense_allocation__period_month" = (date_trunc('month'::text, ("finance_expense_allocation__period_month")::timestamp with time zone))::date)));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_seq_check" CHECK (NOT (kind = 'finance_expense_allocation') OR ((("finance_expense_allocation__seq" >= 1) AND ("finance_expense_allocation__seq" <= 60))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_status_check" CHECK (NOT (kind = 'finance_expense_allocation') OR ((("finance_expense_allocation__status")::text = ANY ((ARRAY['SCHEDULED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_allocation_months_check" CHECK (NOT (kind = 'finance_expense_category') OR ((((("finance_expense_category__recognition_mode")::text = 'IMMEDIATE'::text) AND ("finance_expense_category__default_allocation_months" IS NULL)) OR ((("finance_expense_category__recognition_mode")::text = 'ALLOCATED'::text) AND (("finance_expense_category__default_allocation_months" >= 2) AND ("finance_expense_category__default_allocation_months" <= 60))))));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_category_group_check" CHECK (NOT (kind = 'finance_expense_category') OR ((("finance_expense_category__category_group")::text = ANY ((ARRAY['RENT'::character varying, 'UTILITIES'::character varying, 'INGREDIENTS'::character varying, 'MAINTENANCE'::character varying, 'MARKETING'::character varying, 'EQUIPMENT'::character varying, 'OTHER'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_cost_nature_check" CHECK (NOT (kind = 'finance_expense_category') OR ((("finance_expense_category__cost_nature")::text = ANY ((ARRAY['FIXED'::character varying, 'VARIABLE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_cost_type_check" CHECK (NOT (kind = 'finance_expense_category') OR ((("finance_expense_category__cost_type")::text = ANY ((ARRAY['OPEX'::character varying, 'CAPEX'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_recognition_mode_check" CHECK (NOT (kind = 'finance_expense_category') OR ((("finance_expense_category__recognition_mode")::text = ANY ((ARRAY['IMMEDIATE'::character varying, 'ALLOCATED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_allocation_check" CHECK (NOT (kind = 'finance_expense_request') OR ((((("finance_expense_request__recognition_mode")::text = 'IMMEDIATE'::text) AND ("finance_expense_request__allocation_months" IS NULL) AND ("finance_expense_request__allocation_start" IS NULL)) OR ((("finance_expense_request__recognition_mode")::text = 'ALLOCATED'::text) AND (("finance_expense_request__allocation_months" >= 2) AND ("finance_expense_request__allocation_months" <= 60)) AND (("finance_expense_request__allocation_start" IS NULL) OR (EXTRACT(day FROM "finance_expense_request__allocation_start") = (1)::numeric))))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_allocation_integer_check" CHECK (NOT (kind = 'finance_expense_request') OR (((("finance_expense_request__recognition_mode")::text <> 'ALLOCATED'::text) OR ("finance_expense_request__amount" = trunc("finance_expense_request__amount")))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_allocation_paid_check" CHECK (NOT (kind = 'finance_expense_request') OR (((("finance_expense_request__status")::text <> 'PAID'::text) OR (("finance_expense_request__recognition_mode")::text <> 'ALLOCATED'::text) OR ("finance_expense_request__allocation_start" IS NOT NULL))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_amount_check" CHECK (NOT (kind = 'finance_expense_request') OR (("finance_expense_request__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_category_type_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__category_type")::text = ANY ((ARRAY['OPEX'::character varying, 'CAPEX'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_check" CHECK (NOT (kind = 'finance_expense_request') OR ((((("finance_expense_request__status")::text = 'PAID'::text) AND ("finance_expense_request__paid_by" IS NOT NULL) AND ("finance_expense_request__paid_at" IS NOT NULL)) OR ((("finance_expense_request__status")::text <> 'PAID'::text) AND ("finance_expense_request__paid_by" IS NULL) AND ("finance_expense_request__paid_at" IS NULL)))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_kind_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__kind")::text = ANY ((ARRAY['PAYMENT'::character varying, 'REIMBURSEMENT'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_origin_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__origin")::text = ANY ((ARRAY['BRANCH_MANAGER'::character varying, 'ACCOUNTANT_DIRECT'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_recognition_mode_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__recognition_mode")::text = ANY ((ARRAY['IMMEDIATE'::character varying, 'ALLOCATED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_status_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__status")::text = ANY ((ARRAY['WAITING_ACCOUNTANT'::character varying, 'WAITING_HEAD_OFFICE'::character varying, 'APPROVED_TO_PAY'::character varying, 'REJECTED'::character varying, 'PAID'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_request_method_on_payment_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__paid_payment_method" IS NULL) OR (("finance_expense_request__status")::text = 'PAID'::text))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_request_new_payment_method_check" CHECK (NOT (kind = 'finance_expense_request') OR (((("finance_expense_request__status")::text <> 'PAID'::text) OR ("finance_expense_request__payment_method" IS NULL) OR ("finance_expense_request__paid_payment_method" IS NOT NULL))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_request_paid_payment_method_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__paid_payment_method")::text = ANY ((ARRAY['CASH'::character varying, 'BANK'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_request_payment_method_check" CHECK (NOT (kind = 'finance_expense_request') OR ((("finance_expense_request__payment_method")::text = ANY ((ARRAY['CASH'::character varying, 'BANK'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "finance_fund_transfer_amount_check" CHECK (NOT (kind = 'finance_fund_transfer') OR (("finance_fund_transfer__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "finance_fund_transfer_check" CHECK (NOT (kind = 'finance_fund_transfer') OR ((((("finance_fund_transfer__status")::text = 'WAITING_CONFIRMATION'::text) AND ("finance_fund_transfer__received_by" IS NULL) AND ("finance_fund_transfer__received_at" IS NULL)) OR ((("finance_fund_transfer__status")::text = 'RECEIVED'::text) AND ("finance_fund_transfer__received_by" IS NOT NULL) AND ("finance_fund_transfer__received_at" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "finance_fund_transfer_status_check" CHECK (NOT (kind = 'finance_fund_transfer') OR ((("finance_fund_transfer__status")::text = ANY ((ARRAY['WAITING_CONFIRMATION'::character varying, 'RECEIVED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_bank_account_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((length(btrim(("finance_recurring_expense__bank_account")::text)) > 0)));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_bank_name_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((length(btrim(("finance_recurring_expense__bank_name")::text)) > 0)));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_beneficiary_name_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((length(btrim(("finance_recurring_expense__beneficiary_name")::text)) > 0)));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_due_day_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__due_day" >= 1) AND ("finance_recurring_expense__due_day" <= 31))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_end_month_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__end_month" IS NULL) OR ("finance_recurring_expense__end_month" = (date_trunc('month'::text, ("finance_recurring_expense__end_month")::timestamp with time zone))::date))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_expected_amount_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__expected_amount" IS NULL) OR (("finance_recurring_expense__expected_amount" > (0)::numeric) AND ("finance_recurring_expense__expected_amount" = trunc("finance_recurring_expense__expected_amount"))))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_expense_belongs_to_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__expense_belongs_to")::text = ANY ((ARRAY['SAME_MONTH'::character varying, 'PREVIOUS_MONTH'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_month_range_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__end_month" IS NULL) OR ("finance_recurring_expense__end_month" >= "finance_recurring_expense__start_month"))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_monthly_amount_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__monthly_amount" IS NULL) OR (("finance_recurring_expense__monthly_amount" > (0)::numeric) AND ("finance_recurring_expense__monthly_amount" = trunc("finance_recurring_expense__monthly_amount"))))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_reminder_days_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__reminder_days" >= 0) AND ("finance_recurring_expense__reminder_days" <= 31))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_start_month_check" CHECK (NOT (kind = 'finance_recurring_expense') OR (("finance_recurring_expense__start_month" = (date_trunc('month'::text, ("finance_recurring_expense__start_month")::timestamp with time zone))::date)));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_status_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((("finance_recurring_expense__status")::text = ANY ((ARRAY['ACTIVE'::character varying, 'TERMINATED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_termination_check" CHECK (NOT (kind = 'finance_recurring_expense') OR ((((("finance_recurring_expense__status")::text = 'ACTIVE'::text) AND ("finance_recurring_expense__terminated_at" IS NULL)) OR ((("finance_recurring_expense__status")::text = 'TERMINATED'::text) AND ("finance_recurring_expense__terminated_at" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "finance_recurring_expense_notice_reminder_type_check" CHECK (NOT (kind = 'finance_recurring_expense_notice') OR ((("finance_recurring_expense_notice__reminder_type")::text = ANY ((ARRAY['BEFORE_DUE'::character varying, 'DUE'::character varying, 'OVERDUE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_amount_check" CHECK (NOT (kind = 'finance_recurring_expense_period') OR ((("finance_recurring_expense_period__amount" IS NULL) OR (("finance_recurring_expense_period__amount" > (0)::numeric) AND ("finance_recurring_expense_period__amount" = trunc("finance_recurring_expense_period__amount"))))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_default_amount_check" CHECK (NOT (kind = 'finance_recurring_expense_period') OR ((("finance_recurring_expense_period__default_amount" IS NULL) OR (("finance_recurring_expense_period__default_amount" > (0)::numeric) AND ("finance_recurring_expense_period__default_amount" = trunc("finance_recurring_expense_period__default_amount"))))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_expected_amount_check" CHECK (NOT (kind = 'finance_recurring_expense_period') OR ((("finance_recurring_expense_period__expected_amount" IS NULL) OR (("finance_recurring_expense_period__expected_amount" > (0)::numeric) AND ("finance_recurring_expense_period__expected_amount" = trunc("finance_recurring_expense_period__expected_amount"))))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_period_month_check" CHECK (NOT (kind = 'finance_recurring_expense_period') OR (("finance_recurring_expense_period__period_month" = (date_trunc('month'::text, ("finance_recurring_expense_period__period_month")::timestamp with time zone))::date)));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_reminder_days_check" CHECK (NOT (kind = 'finance_recurring_expense_period') OR ((("finance_recurring_expense_period__reminder_days" >= 0) AND ("finance_recurring_expense_period__reminder_days" <= 31))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_state_check" CHECK (NOT (kind = 'finance_recurring_expense_period') OR ((((("finance_recurring_expense_period__status")::text = 'PENDING'::text) AND ("finance_recurring_expense_period__request_id" IS NULL) AND ("finance_recurring_expense_period__skip_reason" IS NULL)) OR ((("finance_recurring_expense_period__status")::text = 'PAID'::text) AND ("finance_recurring_expense_period__request_id" IS NOT NULL) AND ("finance_recurring_expense_period__amount" IS NOT NULL) AND ("finance_recurring_expense_period__skip_reason" IS NULL)) OR ((("finance_recurring_expense_period__status")::text = 'SKIPPED'::text) AND ("finance_recurring_expense_period__request_id" IS NULL) AND ("finance_recurring_expense_period__skip_reason" IS NOT NULL) AND (length(btrim(("finance_recurring_expense_period__skip_reason")::text)) > 0)))));
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_status_check" CHECK (NOT (kind = 'finance_recurring_expense_period') OR ((("finance_recurring_expense_period__status")::text = ANY ((ARRAY['PENDING'::character varying, 'PAID'::character varying, 'SKIPPED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_request_stock_receipt_amount_check" CHECK (NOT (kind = 'finance_request_stock_receipt') OR (("finance_request_stock_receipt__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."financial_account" ADD CONSTRAINT "financial_account_check" CHECK (NOT (kind = 'financial_account') OR (((("financial_account__kind")::text <> ALL ((ARRAY['BRANCH_FUND'::character varying, 'CASH_DRAWER'::character varying])::text[])) OR ("financial_account__branch_id" IS NOT NULL))));
ALTER TABLE "gcmb_store"."financial_account" ADD CONSTRAINT "financial_account_kind_check" CHECK (NOT (kind = 'financial_account') OR ((("financial_account__kind")::text = ANY ((ARRAY['CENTRAL_FUND'::character varying, 'BRANCH_FUND'::character varying, 'CASH_DRAWER'::character varying, 'BANK'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."financial_entry" ADD CONSTRAINT "financial_entry_amount_signed_check" CHECK (NOT (kind = 'financial_entry') OR (("financial_entry__amount_signed" <> (0)::numeric)));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "financial_period_check" CHECK (NOT (kind = 'financial_period') OR (((("financial_period__status")::text <> 'CLOSED'::text) OR (("financial_period__closed_by" IS NOT NULL) AND ("financial_period__closed_at" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "financial_period_month_check" CHECK (NOT (kind = 'financial_period') OR (("financial_period__month" = (date_trunc('month'::text, ("financial_period__month")::timestamp with time zone))::date)));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "financial_period_status_check" CHECK (NOT (kind = 'financial_period') OR ((("financial_period__status")::text = ANY ((ARRAY['OPEN'::character varying, 'CLOSED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_check" CHECK (NOT (kind = 'financial_transaction') OR ((((("financial_transaction__kind")::text = 'OPENING'::text) AND (num_nonnulls("financial_transaction__payment_id", "financial_transaction__refund_id", "financial_transaction__expense_payment_id", "financial_transaction__salary_payment_id", "financial_transaction__salary_advance_id", "financial_transaction__fund_transfer_id", "financial_transaction__adjusts_transaction_id") = 0)) OR ((("financial_transaction__kind")::text <> 'OPENING'::text) AND (num_nonnulls("financial_transaction__payment_id", "financial_transaction__refund_id", "financial_transaction__expense_payment_id", "financial_transaction__salary_payment_id", "financial_transaction__salary_advance_id", "financial_transaction__fund_transfer_id", "financial_transaction__adjusts_transaction_id") = 1)))));
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_check1" CHECK (NOT (kind = 'financial_transaction') OR (((("financial_transaction__payment_id" IS NULL) OR (("financial_transaction__kind")::text = 'PAYMENT'::text)) AND (("financial_transaction__refund_id" IS NULL) OR (("financial_transaction__kind")::text = 'REFUND'::text)) AND (("financial_transaction__expense_payment_id" IS NULL) OR (("financial_transaction__kind")::text = 'EXPENSE'::text)) AND (("financial_transaction__salary_payment_id" IS NULL) OR (("financial_transaction__kind")::text = 'SALARY'::text)) AND (("financial_transaction__salary_advance_id" IS NULL) OR (("financial_transaction__kind")::text = 'ADVANCE'::text)) AND (("financial_transaction__fund_transfer_id" IS NULL) OR (("financial_transaction__kind")::text = 'TRANSFER'::text)) AND (("financial_transaction__adjusts_transaction_id" IS NULL) OR (("financial_transaction__kind")::text = 'ADJUSTMENT'::text)))));
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_kind_check" CHECK (NOT (kind = 'financial_transaction') OR ((("financial_transaction__kind")::text = ANY ((ARRAY['PAYMENT'::character varying, 'REFUND'::character varying, 'EXPENSE'::character varying, 'SALARY'::character varying, 'ADVANCE'::character varying, 'TRANSFER'::character varying, 'OPENING'::character varying, 'ADJUSTMENT'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_amount_check" CHECK (NOT (kind = 'fund_transfer') OR (("fund_transfer__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_check" CHECK (NOT (kind = 'fund_transfer') OR ((("fund_transfer__from_account_id" IS NULL) OR ("fund_transfer__from_account_id" <> "fund_transfer__to_account_id"))));
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_check1" CHECK (NOT (kind = 'fund_transfer') OR ((((("fund_transfer__kind")::text = 'HEAD_OFFICE'::text) AND ("fund_transfer__from_account_id" IS NULL)) OR ((("fund_transfer__kind")::text = ANY ((ARRAY['ALLOCATION'::character varying, 'RETURN'::character varying, 'REMITTANCE'::character varying])::text[])) AND ("fund_transfer__from_account_id" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_status_check" CHECK (NOT (kind = 'fund_transfer') OR ((("fund_transfer__status")::text = ANY ((ARRAY['PENDING'::character varying, 'COMPLETED'::character varying, 'FAILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "inventory_item_tracking_mode_check" CHECK (NOT (kind = 'inventory_item') OR ((("inventory_item__tracking_mode")::text = ANY ((ARRAY['AUTO_ON_SALE'::character varying, 'MANUAL'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "ck_menu_item_deleted_actor" CHECK (NOT (kind = 'menu_item') OR ((("menu_item__deleted_at" IS NULL) = ("menu_item__deleted_by" IS NULL))));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "ck_menu_item_deleted_inactive" CHECK (NOT (kind = 'menu_item') OR ((("menu_item__deleted_at" IS NULL) OR ("menu_item__active" = false))));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "ck_menu_item_image_metadata" CHECK (NOT (kind = 'menu_item') OR (((("menu_item__image_object_key" IS NULL) AND ("menu_item__image_original_name" IS NULL) AND ("menu_item__image_mime_type" IS NULL)) OR (("menu_item__image_object_key" IS NOT NULL) AND ("menu_item__image_original_name" IS NOT NULL) AND ("menu_item__image_mime_type" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_check" CHECK (NOT (kind = 'menu_item') OR (((("menu_item__kind")::text = 'PACKAGED'::text) = ("menu_item__inventory_item_id" IS NOT NULL))));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_kind_check" CHECK (NOT (kind = 'menu_item') OR ((("menu_item__kind")::text = ANY ((ARRAY['PACKAGED'::character varying, 'PREPARED'::character varying, 'SERVICE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_sale_price_check" CHECK (NOT (kind = 'menu_item') OR (("menu_item__sale_price" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "operating_policy_amount_check" CHECK (NOT (kind = 'operating_policy') OR (("operating_policy__amount" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "operating_policy_policy_key_check" CHECK (NOT (kind = 'operating_policy') OR ((("operating_policy__policy_key")::text = ANY ((ARRAY['NIGHT_SHIFT_PREMIUM'::character varying, 'PAYMENT_APPROVAL_LIMIT'::character varying, 'ATTENDANCE_REWARD'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "operating_policy_threshold_hours_check" CHECK (NOT (kind = 'operating_policy') OR (CASE WHEN (("operating_policy__policy_key")::text = 'ATTENDANCE_REWARD'::text) THEN (("operating_policy__threshold_hours" IS NOT NULL) AND (("operating_policy__threshold_hours" >= 1) AND ("operating_policy__threshold_hours" <= 744))) ELSE ("operating_policy__threshold_hours" IS NULL) END));
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_check" CHECK (NOT (kind = 'order_line') OR ((("order_line__quantity" > (0)::numeric) AND ("order_line__unit_price" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_check1" CHECK (NOT (kind = 'order_line') OR ((("order_line__booking_combo_item_id" IS NULL) OR ("order_line__unit_price" = (0)::numeric))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_amount_check" CHECK (NOT (kind = 'payment') OR (("payment__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_check" CHECK (NOT (kind = 'payment') OR ((((("payment__purpose")::text = 'DEPOSIT'::text) AND ("payment__bill_id" IS NULL)) OR ((("payment__purpose")::text = 'BILL'::text) AND ("payment__bill_id" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_method_fields_check" CHECK (NOT (kind = 'payment') OR ((((("payment__method")::text = 'BANK_TRANSFER'::text) AND ("payment__request_id" IS NOT NULL) AND ("payment__bank_transaction_id" IS NOT NULL) AND ("payment__cash_tendered" IS NULL) AND ("payment__cash_change" IS NULL) AND ("payment__receipt_reference" IS NULL)) OR ((("payment__method")::text = 'CASH'::text) AND ("payment__request_id" IS NULL) AND ("payment__bank_transaction_id" IS NULL) AND ("payment__cash_tendered" IS NOT NULL) AND ("payment__cash_change" IS NOT NULL) AND ("payment__cash_tendered" >= "payment__amount") AND ("payment__cash_change" = ("payment__cash_tendered" - "payment__amount"))) OR ((("payment__method")::text = ANY ((ARRAY['MANUAL_TRANSFER'::character varying, 'CARD'::character varying, 'QR'::character varying])::text[])) AND ("payment__request_id" IS NULL) AND ("payment__bank_transaction_id" IS NULL) AND ("payment__cash_tendered" IS NULL) AND ("payment__cash_change" IS NULL) AND ("payment__received_by" IS NOT NULL) AND (("payment__receipt_reference" IS NULL) OR (NULLIF(btrim(("payment__receipt_reference")::text), ''::text) IS NOT NULL))))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_purpose_method_check" CHECK (NOT (kind = 'payment') OR ((((("payment__purpose")::text = 'DEPOSIT'::text) AND (("payment__method")::text = ANY ((ARRAY['BANK_TRANSFER'::character varying, 'MANUAL_TRANSFER'::character varying, 'CASH'::character varying, 'CARD'::character varying, 'QR'::character varying])::text[]))) OR ((("payment__purpose")::text = 'BILL'::text) AND (("payment__method")::text = ANY ((ARRAY['BANK_TRANSFER'::character varying, 'CASH'::character varying])::text[]))))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_check" CHECK (NOT (kind = 'payment_request') OR ((("payment_request__expected_amount" > (0)::numeric) AND ("payment_request__expires_at" > "payment_request__created_at"))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_check1" CHECK (NOT (kind = 'payment_request') OR ((((("payment_request__purpose")::text = 'DEPOSIT'::text) AND ("payment_request__bill_id" IS NULL)) OR ((("payment_request__purpose")::text = 'BILL'::text) AND ("payment_request__bill_id" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_status_check" CHECK (NOT (kind = 'payment_request') OR ((("payment_request__status")::text = ANY ((ARRAY['PENDING'::character varying, 'SETTLED'::character varying, 'EXPIRED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_calendar_day_kind_check" CHECK (NOT (kind = 'payroll_calendar') OR ((("payroll_calendar__day_kind")::text = ANY ((ARRAY['HOLIDAY'::character varying, 'REST'::character varying, 'NORMAL'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_calendar_year_year_check" CHECK (NOT (kind = 'payroll_calendar_year') OR ((("payroll_calendar_year__year" >= 2000) AND ("payroll_calendar_year__year" <= 9998))));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_component_check" CHECK (NOT (kind = 'payroll_component') OR ((("payroll_component__minutes" >= 0) AND ("payroll_component__hourly_rate_snapshot" >= (0)::numeric) AND ("payroll_component__multiplier" >= (0)::numeric) AND ("payroll_component__amount" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_component_kind_check" CHECK (NOT (kind = 'payroll_component') OR ((("payroll_component__kind")::text = ANY ((ARRAY['BASE'::character varying, 'OVERTIME'::character varying, 'NIGHT'::character varying, 'ADDITION'::character varying, 'DEDUCTION'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_entry_check" CHECK (NOT (kind = 'payroll_entry') OR ((("payroll_entry__gross_amount" >= (0)::numeric) AND ("payroll_entry__deduction_amount" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_entry_check1" CHECK (NOT (kind = 'payroll_entry') OR ((("payroll_entry__net_amount" = ("payroll_entry__gross_amount" - "payroll_entry__deduction_amount")) AND ("payroll_entry__net_amount" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "payroll_period_check" CHECK (NOT (kind = 'payroll_period') OR (((("payroll_period__status")::text <> 'CONFIRMED'::text) OR (("payroll_period__confirmed_by" IS NOT NULL) AND ("payroll_period__confirmed_at" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "payroll_period_month_check" CHECK (NOT (kind = 'payroll_period') OR (("payroll_period__month" = (date_trunc('month'::text, ("payroll_period__month")::timestamp with time zone))::date)));
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "payroll_period_status_check" CHECK (NOT (kind = 'payroll_period') OR ((("payroll_period__status")::text = ANY ((ARRAY['DRAFT'::character varying, 'CONFIRMED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_setting_holiday_multiplier_check" CHECK (NOT (kind = 'payroll_setting') OR (("payroll_setting__holiday_multiplier" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_setting_night_rate_check" CHECK (NOT (kind = 'payroll_setting') OR (("payroll_setting__night_rate" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_setting_normal_multiplier_check" CHECK (NOT (kind = 'payroll_setting') OR (("payroll_setting__normal_multiplier" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_setting_rest_multiplier_check" CHECK (NOT (kind = 'payroll_setting') OR (("payroll_setting__rest_multiplier" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_check" CHECK (NOT (kind = 'price_rule') OR ((("price_rule__valid_to" IS NULL) OR ("price_rule__valid_to" > "price_rule__valid_from"))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_check1" CHECK (NOT (kind = 'price_rule') OR ((("price_rule__minute_from" >= 0) AND ("price_rule__minute_to" <= 1440) AND ("price_rule__minute_to" > "price_rule__minute_from"))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_check2" CHECK (NOT (kind = 'price_rule') OR ((("price_rule__hourly_price" >= (0)::numeric) AND ("price_rule__overtime_hourly_price" >= (0)::numeric) AND ("price_rule__billing_step_minutes" > 0))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_check3" CHECK (NOT (kind = 'price_rule') OR (((("price_rule__day_kind")::text = 'SPECIFIC'::text) = ("price_rule__specific_date" IS NOT NULL))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_day_kind_check" CHECK (NOT (kind = 'price_rule') OR ((("price_rule__day_kind")::text = ANY ((ARRAY['ALL'::character varying, 'WEEKDAY'::character varying, 'WEEKEND'::character varying, 'HOLIDAY'::character varying, 'SPECIFIC'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_version_check" CHECK (NOT (kind = 'price_rule') OR (("price_rule__version" > 0)));
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_weekdays_check" CHECK (NOT (kind = 'price_rule') OR (((cardinality("price_rule__weekdays") >= 1) AND (cardinality("price_rule__weekdays") <= 7))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_amount_check" CHECK (NOT (kind = 'refund_request') OR (("refund_request__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_check" CHECK (NOT (kind = 'refund_request') OR ((((("refund_request__kind")::text = 'DEPOSIT'::text) AND ("refund_request__deposit_id" IS NOT NULL) AND ("refund_request__overpayment_transaction_id" IS NULL)) OR ((("refund_request__kind")::text = 'OVERPAYMENT'::text) AND ("refund_request__deposit_id" IS NULL) AND ("refund_request__overpayment_transaction_id" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_check1" CHECK (NOT (kind = 'refund_request') OR (((("refund_request__status")::text <> 'PAID'::text) OR (("refund_request__paid_at" IS NOT NULL) AND ("refund_request__processed_by" IS NOT NULL)))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_checkout_deposit_check" CHECK (NOT (kind = 'refund_request') OR ((("refund_request__checkout_bill_id" IS NULL) OR (("refund_request__kind")::text = 'DEPOSIT'::text))));
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_status_check" CHECK (NOT (kind = 'refund_request') OR ((("refund_request__status")::text = ANY ((ARRAY['REQUESTED'::character varying, 'APPROVED'::character varying, 'PROCESSING'::character varying, 'PAID'::character varying, 'REJECTED'::character varying, 'FAILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."access_catalog" ADD CONSTRAINT "role_code_check" CHECK (NOT (kind = 'role') OR ((("role__code")::text = ANY ((ARRAY['HEAD_OFFICE_MANAGER'::character varying, 'BRANCH_MANAGER'::character varying, 'RECEPTIONIST'::character varying, 'ACCOUNTANT'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "role_permission_scope_check" CHECK (NOT (kind = 'role_permission') OR ((("role_permission__scope")::text = ANY ((ARRAY['CHAIN'::character varying, 'BRANCH'::character varying, 'SELF'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_capacity_check" CHECK (NOT (kind = 'room') OR (("room__capacity" > 0)));
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_floor_number_check" CHECK (NOT (kind = 'room') OR ((("room__floor_number" >= '-5'::integer) AND ("room__floor_number" <= 100))));
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_operating_status_check" CHECK (NOT (kind = 'room') OR ((("room__operating_status")::text = ANY ((ARRAY['AVAILABLE'::character varying, 'CLEANING'::character varying, 'UNDER_MAINTENANCE'::character varying, 'INACTIVE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_operating_status_without_cleaning_check" CHECK (NOT (kind = 'room') OR ((("room__operating_status")::text = ANY ((ARRAY['AVAILABLE'::character varying, 'UNDER_MAINTENANCE'::character varying, 'INACTIVE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_change_cause_check" CHECK (NOT (kind = 'room_allocation') OR ((("room_allocation__change_cause" IS NULL) OR (("room_allocation__change_cause")::text = ANY ((ARRAY['CUSTOMER'::character varying, 'BRANCH_FAULT'::character varying])::text[])))));
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_check" CHECK (NOT (kind = 'room_allocation') OR (("room_allocation__ends_at" > "room_allocation__starts_at")));
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_check1" CHECK (NOT (kind = 'room_allocation') OR ((("room_allocation__actual_end" IS NULL) OR (("room_allocation__actual_start" IS NOT NULL) AND ("room_allocation__actual_end" >= "room_allocation__actual_start")))));
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_state_check" CHECK (NOT (kind = 'room_allocation') OR ((("room_allocation__state")::text = ANY ((ARRAY['RESERVED'::character varying, 'OCCUPIED'::character varying, 'FINISHED'::character varying, 'RELEASED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "room_operating_status_history_new_status_check" CHECK (NOT (kind = 'room_operating_status_history') OR ((("room_operating_status_history__new_status")::text = ANY ((ARRAY['AVAILABLE'::character varying, 'CLEANING'::character varying, 'UNDER_MAINTENANCE'::character varying, 'INACTIVE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "room_operating_status_history_previous_status_check" CHECK (NOT (kind = 'room_operating_status_history') OR ((("room_operating_status_history__previous_status")::text = ANY ((ARRAY['AVAILABLE'::character varying, 'CLEANING'::character varying, 'UNDER_MAINTENANCE'::character varying, 'INACTIVE'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "room_qr_session_check" CHECK (NOT (kind = 'room_qr_session') OR (("room_qr_session__expires_at" > "room_qr_session__created_at")));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "room_type_capacity_check" CHECK (NOT (kind = 'room_type') OR (("room_type__capacity" > 0)));
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "room_type_mode_check" CHECK (NOT (kind = 'room_type') OR ((("room_type__mode")::text = ANY ((ARRAY['CINEMA'::character varying, 'MUSIC_BOX'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_amount_check" CHECK (NOT (kind = 'salary_advance') OR (("salary_advance__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_check" CHECK (NOT (kind = 'salary_advance') OR (((("salary_advance__status")::text <> 'PAID'::text) OR ("salary_advance__paid_at" IS NOT NULL))));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_status_check" CHECK (NOT (kind = 'salary_advance') OR ((("salary_advance__status")::text = ANY ((ARRAY['PENDING'::character varying, 'PAID'::character varying, 'FAILED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_amount_check" CHECK (NOT (kind = 'salary_payment') OR (("salary_payment__amount" > (0)::numeric)));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_check" CHECK (NOT (kind = 'salary_payment') OR (((("salary_payment__status")::text <> 'PAID'::text) OR ("salary_payment__paid_at" IS NOT NULL))));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_status_check" CHECK (NOT (kind = 'salary_payment') OR ((("salary_payment__status")::text = ANY ((ARRAY['PENDING'::character varying, 'PAID'::character varying, 'FAILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_evidence_byte_size_check" CHECK (NOT (kind = 'salary_payment_batch_evidence') OR ((("salary_payment_batch_evidence__byte_size" > 0) AND ("salary_payment_batch_evidence__byte_size" <= 20000000))));
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_evidence_byte_size_check" CHECK (NOT (kind = 'salary_payment_evidence') OR ((("salary_payment_evidence__byte_size" > 0) AND ("salary_payment_evidence__byte_size" <= 20000000))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "scheduled_shift_check" CHECK (NOT (kind = 'scheduled_shift') OR ((("scheduled_shift__ends_at" > "scheduled_shift__starts_at") AND ("scheduled_shift__capacity" > 0))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "scheduled_shift_status_check" CHECK (NOT (kind = 'scheduled_shift') OR ((("scheduled_shift__status")::text = ANY ((ARRAY['OPEN'::character varying, 'CLOSED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_assignment_source_check" CHECK (NOT (kind = 'shift_assignment') OR ((("shift_assignment__source")::text = ANY ((ARRAY['SELF'::character varying, 'MANAGER'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_assignment_status_check" CHECK (NOT (kind = 'shift_assignment') OR ((("shift_assignment__status")::text = ANY ((ARRAY['CONFIRMED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_actual_amount_check" CHECK (NOT (kind = 'shift_cash_dispatch') OR (("shift_cash_dispatch__actual_amount" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_check" CHECK (NOT (kind = 'shift_cash_dispatch') OR (((("shift_cash_dispatch__actual_amount" = "shift_cash_dispatch__expected_amount") AND (("shift_cash_dispatch__status")::text = 'MATCHED'::text)) OR (("shift_cash_dispatch__actual_amount" <> "shift_cash_dispatch__expected_amount") AND (("shift_cash_dispatch__status")::text = ANY ((ARRAY['DISCREPANCY'::character varying, 'RESOLVED'::character varying])::text[])) AND (length(TRIM(BOTH FROM "shift_cash_dispatch__note")) > 0)))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_check1" CHECK (NOT (kind = 'shift_cash_dispatch') OR ((((("shift_cash_dispatch__status")::text = 'RESOLVED'::text) AND ("shift_cash_dispatch__resolved_by" IS NOT NULL) AND ("shift_cash_dispatch__resolved_at" IS NOT NULL) AND (length(TRIM(BOTH FROM "shift_cash_dispatch__resolution")) > 0)) OR ((("shift_cash_dispatch__status")::text <> 'RESOLVED'::text) AND ("shift_cash_dispatch__resolved_by" IS NULL) AND ("shift_cash_dispatch__resolved_at" IS NULL) AND ("shift_cash_dispatch__resolution" = ''::text)))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_note_check" CHECK (NOT (kind = 'shift_cash_dispatch') OR ((length("shift_cash_dispatch__note") <= 2000)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_resolution_check" CHECK (NOT (kind = 'shift_cash_dispatch') OR ((length("shift_cash_dispatch__resolution") <= 2000)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_shift_number_check" CHECK (NOT (kind = 'shift_cash_dispatch') OR ((("shift_cash_dispatch__shift_number" >= 1) AND ("shift_cash_dispatch__shift_number" <= 4))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_status_check" CHECK (NOT (kind = 'shift_cash_dispatch') OR ((("shift_cash_dispatch__status")::text = ANY ((ARRAY['MATCHED'::character varying, 'DISCREPANCY'::character varying, 'RESOLVED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_actual_amount_check" CHECK (NOT (kind = 'shift_cash_handover') OR (("shift_cash_handover__actual_amount" >= (0)::numeric)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_check" CHECK (NOT (kind = 'shift_cash_handover') OR (((("shift_cash_handover__actual_amount" = "shift_cash_handover__expected_amount") AND (("shift_cash_handover__status")::text = 'MATCHED'::text)) OR (("shift_cash_handover__actual_amount" <> "shift_cash_handover__expected_amount") AND (("shift_cash_handover__status")::text = ANY ((ARRAY['DISCREPANCY'::character varying, 'RESOLVED'::character varying])::text[])) AND (length(TRIM(BOTH FROM "shift_cash_handover__note")) > 0)))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_check1" CHECK (NOT (kind = 'shift_cash_handover') OR ((((("shift_cash_handover__status")::text = 'RESOLVED'::text) AND ("shift_cash_handover__resolved_by" IS NOT NULL) AND ("shift_cash_handover__resolved_at" IS NOT NULL) AND (length(TRIM(BOTH FROM "shift_cash_handover__resolution")) > 0)) OR ((("shift_cash_handover__status")::text <> 'RESOLVED'::text) AND ("shift_cash_handover__resolved_by" IS NULL) AND ("shift_cash_handover__resolved_at" IS NULL) AND ("shift_cash_handover__resolution" = ''::text)))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_note_check" CHECK (NOT (kind = 'shift_cash_handover') OR ((length("shift_cash_handover__note") <= 2000)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_resolution_check" CHECK (NOT (kind = 'shift_cash_handover') OR ((length("shift_cash_handover__resolution") <= 2000)));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_shift_number_check" CHECK (NOT (kind = 'shift_cash_handover') OR ((("shift_cash_handover__shift_number" >= 1) AND ("shift_cash_handover__shift_number" <= 4))));
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_status_check" CHECK (NOT (kind = 'shift_cash_handover') OR ((("shift_cash_handover__status")::text = ANY ((ARRAY['MATCHED'::character varying, 'DISCREPANCY'::character varying, 'RESOLVED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_template_check" CHECK (NOT (kind = 'shift_template') OR (((((("shift_template__start_minute" = 0) AND ("shift_template__end_minute" = 420)) OR (("shift_template__start_minute" = 420) AND ("shift_template__end_minute" = 720))) OR (("shift_template__start_minute" = 720) AND ("shift_template__end_minute" = 1080))) OR (("shift_template__start_minute" = 1080) AND ("shift_template__end_minute" = 1440)))));
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_batch_check" CHECK (NOT (kind = 'source_import_batch') OR (("source_import_batch__period_end" >= "source_import_batch__period_start")));
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_batch_row_count_check" CHECK (NOT (kind = 'source_import_batch') OR (("source_import_batch__row_count" >= 0)));
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_record_source_row_check" CHECK (NOT (kind = 'source_import_record') OR (("source_import_record__source_row" > 0)));
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "stock_balance_check" CHECK (NOT (kind = 'stock_balance') OR ((("stock_balance__quantity" >= (0)::numeric) AND ("stock_balance__minimum_quantity" >= (0)::numeric) AND ("stock_balance__version" >= 0))));
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_check" CHECK (NOT (kind = 'stock_movement') OR ((("stock_movement__quantity_after" = ("stock_movement__quantity_before" + "stock_movement__quantity_delta")) AND ("stock_movement__quantity_after" >= (0)::numeric) AND ("stock_movement__quantity_before" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_check1" CHECK (NOT (kind = 'stock_movement') OR (((("stock_movement__kind")::text <> 'RECEIPT'::text) OR (("stock_movement__receipt_line_id" IS NOT NULL) AND ("stock_movement__quantity_delta" > (0)::numeric)))));
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_check2" CHECK (NOT (kind = 'stock_movement') OR (((("stock_movement__kind")::text <> 'SALE'::text) OR (("stock_movement__order_line_id" IS NOT NULL) AND ("stock_movement__quantity_delta" < (0)::numeric)))));
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_kind_check" CHECK (NOT (kind = 'stock_movement') OR ((("stock_movement__kind")::text = ANY ((ARRAY['OPENING'::character varying, 'RECEIPT'::character varying, 'SALE'::character varying, 'ADJUSTMENT'::character varying, 'RETURN'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_quantity_delta_check" CHECK (NOT (kind = 'stock_movement') OR (("stock_movement__quantity_delta" <> (0)::numeric)));
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_status_check" CHECK (NOT (kind = 'stock_receipt') OR ((("stock_receipt__status")::text = ANY ((ARRAY['DRAFT'::character varying, 'POSTED'::character varying, 'CANCELLED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_line_check" CHECK (NOT (kind = 'stock_receipt_line') OR ((("stock_receipt_line__quantity" > (0)::numeric) AND ("stock_receipt_line__unit_cost" >= (0)::numeric))));
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "tax_invoice_request_status_check" CHECK (NOT (kind = 'tax_invoice_request') OR ((("tax_invoice_request__status")::text = ANY ((ARRAY['REQUESTED'::character varying, 'PREPARING'::character varying, 'ISSUED'::character varying, 'DELIVERED'::character varying, 'DELIVERY_FAILED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."user_account" ADD CONSTRAINT "user_account_failed_login_count_check" CHECK (NOT (kind = 'user_account') OR (("user_account__failed_login_count" >= 0)));
ALTER TABLE "gcmb_store"."user_account" ADD CONSTRAINT "user_account_status_check" CHECK (NOT (kind = 'user_account') OR ((("user_account__status")::text = ANY ((ARRAY['ACTIVE'::character varying, 'LOCKED'::character varying, 'REVOKED'::character varying])::text[]))));
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "no_branch_manager_overlap" EXCLUDE USING gist ("employee_assignment__branch_id" WITH =, tstzrange("employee_assignment__valid_from", "employee_assignment__valid_to", '[)'::text) WITH &&) WHERE (kind = 'employee_assignment' AND ("employee_assignment__is_branch_manager"));
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "no_home_branch_overlap" EXCLUDE USING gist ("employee_assignment__employee_id" WITH =, tstzrange("employee_assignment__valid_from", "employee_assignment__valid_to", '[)'::text) WITH &&) WHERE (kind = 'employee_assignment');
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "no_pay_rate_overlap" EXCLUDE USING gist ("employee_pay_rate__employee_id" WITH =, daterange("employee_pay_rate__valid_from", "employee_pay_rate__valid_to", '[)'::text) WITH &&) WHERE (kind = 'employee_pay_rate');
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "no_booking_parallel_rooms" EXCLUDE USING gist ("room_allocation__booking_id" WITH =, tstzrange("room_allocation__starts_at", "room_allocation__ends_at", '[)'::text) WITH &&) WHERE (kind = 'room_allocation' AND ((("room_allocation__state")::text = ANY ((ARRAY['RESERVED'::character varying, 'OCCUPIED'::character varying, 'FINISHED'::character varying])::text[])))) DEFERRABLE;
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "no_room_overlap" EXCLUDE USING gist ("room_allocation__room_id" WITH =, tstzrange("room_allocation__starts_at", "room_allocation__ends_at", '[)'::text) WITH &&) WHERE (kind = 'room_allocation' AND ((("room_allocation__state")::text = ANY ((ARRAY['RESERVED'::character varying, 'OCCUPIED'::character varying])::text[])))) DEFERRABLE;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "advance_application_advance_id_fkey" FOREIGN KEY ("advance_application__advance_id") REFERENCES "gcmb_store"."payroll_disbursement" ("salary_advance__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "advance_application_payroll_entry_id_fkey" FOREIGN KEY ("advance_application__payroll_entry_id") REFERENCES "gcmb_store"."payroll_calculation" ("payroll_entry__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_branch_id_fkey" FOREIGN KEY ("asset__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_category_id_fkey" FOREIGN KEY ("asset__category_id") REFERENCES "gcmb_store"."catalog_entry" ("asset_category__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_expense_id_fkey" FOREIGN KEY ("asset__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_room_id_branch_id_fkey" FOREIGN KEY ("asset__room_id", "asset__branch_id") REFERENCES "gcmb_store"."room" ("room__id", "room__branch_id");
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "asset_room_id_fkey" FOREIGN KEY ("asset__room_id") REFERENCES "gcmb_store"."room" ("room__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset" ADD CONSTRAINT "fk_asset_image_attachment" FOREIGN KEY ("asset__image_attachment_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "asset_category_branch_id_fkey" FOREIGN KEY ("asset_category__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_affected_room_id_fkey" FOREIGN KEY ("asset_incident__affected_room_id") REFERENCES "gcmb_store"."room" ("room__id") ON DELETE SET NULL;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_assessed_by_fkey" FOREIGN KEY ("asset_incident__assessed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_asset_id_fkey" FOREIGN KEY ("asset_incident__asset_id") REFERENCES "gcmb_store"."asset" ("asset__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_branch_id_fkey" FOREIGN KEY ("asset_incident__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_evidence_id_fkey" FOREIGN KEY ("asset_incident__evidence_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_replacement_asset_id_fkey" FOREIGN KEY ("asset_incident__replacement_asset_id") REFERENCES "gcmb_store"."asset" ("asset__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_incident_reported_by_fkey" FOREIGN KEY ("asset_incident__reported_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "asset_incident_progress_incident_id_fkey" FOREIGN KEY ("asset_incident_progress__incident_id") REFERENCES "gcmb_store"."asset_case" ("asset_incident__id");
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_evidence_id_fkey" FOREIGN KEY ("asset_repair__evidence_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_expense_id_fkey" FOREIGN KEY ("asset_repair__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_incident_id_fkey" FOREIGN KEY ("asset_repair__incident_id") REFERENCES "gcmb_store"."asset_case" ("asset_incident__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_invoice_attachment_id_fkey" FOREIGN KEY ("asset_repair__invoice_attachment_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_transfer_attachment_id_fkey" FOREIGN KEY ("asset_repair__transfer_attachment_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_repair_verified_by_fkey" FOREIGN KEY ("asset_repair__verified_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_asset_id_fkey" FOREIGN KEY ("asset_transfer__asset_id") REFERENCES "gcmb_store"."asset" ("asset__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_from_branch_id_fkey" FOREIGN KEY ("asset_transfer__from_branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_handed_over_by_fkey" FOREIGN KEY ("asset_transfer__handed_over_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_initiated_by_fkey" FOREIGN KEY ("asset_transfer__initiated_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_received_by_fkey" FOREIGN KEY ("asset_transfer__received_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_to_branch_id_fkey" FOREIGN KEY ("asset_transfer__to_branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_to_room_id_fkey" FOREIGN KEY ("asset_transfer__to_room_id") REFERENCES "gcmb_store"."room" ("room__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."asset_case" ADD CONSTRAINT "asset_transfer_to_room_id_to_branch_id_fkey" FOREIGN KEY ("asset_transfer__to_room_id", "asset_transfer__to_branch_id") REFERENCES "gcmb_store"."room" ("room__id", "room__branch_id");
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "attachment_uploaded_by_fkey" FOREIGN KEY ("attachment__uploaded_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_assignment_id_fkey" FOREIGN KEY ("attendance__assignment_id") REFERENCES "gcmb_store"."shift_record" ("shift_assignment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_period_id_fkey" FOREIGN KEY ("attendance__period_id") REFERENCES "gcmb_store"."period_control" ("attendance_period__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_recorded_by_fkey" FOREIGN KEY ("attendance__recorded_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_issue_attendance_id_fkey" FOREIGN KEY ("attendance_issue__attendance_id") REFERENCES "gcmb_store"."shift_record" ("attendance__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_issue_reported_by_fkey" FOREIGN KEY ("attendance_issue__reported_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "attendance_issue_resolved_by_fkey" FOREIGN KEY ("attendance_issue__resolved_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "attendance_period_branch_id_fkey" FOREIGN KEY ("attendance_period__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "attendance_period_closed_by_fkey" FOREIGN KEY ("attendance_period__closed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "audit_event_actor_id_fkey" FOREIGN KEY ("audit_event__actor_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "audit_event_branch_id_fkey" FOREIGN KEY ("audit_event__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_token_selected_branch_id_fkey" FOREIGN KEY ("auth_token__selected_branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "auth_token_user_id_fkey" FOREIGN KEY ("auth_token__user_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_account_id_fkey" FOREIGN KEY ("bank_transaction__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."bank_transaction" ADD CONSTRAINT "bank_transaction_resolved_by_fkey" FOREIGN KEY ("bank_transaction__resolved_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_booking_id_branch_id_fkey" FOREIGN KEY ("bill__booking_id", "bill__branch_id") REFERENCES "gcmb_store"."booking" ("booking__id", "booking__branch_id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_booking_id_fkey" FOREIGN KEY ("bill__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_branch_id_fkey" FOREIGN KEY ("bill__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_discount_by_fkey" FOREIGN KEY ("bill__discount_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "bill_issued_by_fkey" FOREIGN KEY ("bill__issued_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_bill_id_fkey" FOREIGN KEY ("bill_line__bill_id") REFERENCES "gcmb_store"."booking" ("bill__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_booking_charge_id_fkey" FOREIGN KEY ("bill_line__booking_charge_id") REFERENCES "gcmb_store"."sale_line" ("booking_charge__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "bill_line_order_line_id_fkey" FOREIGN KEY ("bill_line__order_line_id") REFERENCES "gcmb_store"."sale_line" ("order_line__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_branch_id_fkey" FOREIGN KEY ("booking__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_created_by_fkey" FOREIGN KEY ("booking__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_room_type_id_fkey" FOREIGN KEY ("booking__room_type_id") REFERENCES "gcmb_store"."catalog_entry" ("room_type__id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_allocation_id_booking_id_fkey" FOREIGN KEY ("booking_charge__allocation_id", "booking_charge__booking_id") REFERENCES "gcmb_store"."room_allocation" ("room_allocation__id", "room_allocation__booking_id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_allocation_id_fkey" FOREIGN KEY ("booking_charge__allocation_id") REFERENCES "gcmb_store"."room_allocation" ("room_allocation__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_booking_id_fkey" FOREIGN KEY ("booking_charge__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_combo_id_fkey" FOREIGN KEY ("booking_charge__combo_id") REFERENCES "gcmb_store"."price_offer" ("combo__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "booking_charge_price_rule_id_fkey" FOREIGN KEY ("booking_charge__price_rule_id") REFERENCES "gcmb_store"."price_offer" ("price_rule__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "booking_combo_item_booking_id_fkey" FOREIGN KEY ("booking_combo_item__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "booking_combo_item_combo_item_id_fkey" FOREIGN KEY ("booking_combo_item__combo_item_id") REFERENCES "gcmb_store"."offer_item" ("combo_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "booking_combo_item_menu_item_id_fkey" FOREIGN KEY ("booking_combo_item__menu_item_id") REFERENCES "gcmb_store"."product" ("menu_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "booking_event_actor_id_fkey" FOREIGN KEY ("booking_event__actor_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "booking_event_booking_id_fkey" FOREIGN KEY ("booking_event__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_allocation_id_fkey" FOREIGN KEY ("booking_hourly_meter__allocation_id") REFERENCES "gcmb_store"."room_allocation" ("room_allocation__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_booking_id_fkey" FOREIGN KEY ("booking_hourly_meter__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_price_rule_id_fkey" FOREIGN KEY ("booking_hourly_meter__price_rule_id") REFERENCES "gcmb_store"."price_offer" ("price_rule__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_started_by_fkey" FOREIGN KEY ("booking_hourly_meter__started_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "booking_hourly_meter_stopped_by_fkey" FOREIGN KEY ("booking_hourly_meter__stopped_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "branch_employee_pay_rate_branch_id_fkey" FOREIGN KEY ("branch_employee_pay_rate__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "branch_employee_pay_rate_employee_id_fkey" FOREIGN KEY ("branch_employee_pay_rate__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id");
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "fk_branch_manager_assignment_assigner" FOREIGN KEY ("branch_manager_assignment__assigned_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "fk_branch_manager_assignment_branch" FOREIGN KEY ("branch_manager_assignment__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "fk_branch_manager_assignment_user" FOREIGN KEY ("branch_manager_assignment__user_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_branch_id_fkey" FOREIGN KEY ("branch_payroll_submission__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_employee_id_fkey" FOREIGN KEY ("branch_payroll_submission__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_period_id_fkey" FOREIGN KEY ("branch_payroll_submission__period_id") REFERENCES "gcmb_store"."period_control" ("payroll_period__id");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "branch_payroll_submission_submitted_by_fkey" FOREIGN KEY ("branch_payroll_submission__submitted_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_bill_id_fkey" FOREIGN KEY ("business_adjustment__bill_id") REFERENCES "gcmb_store"."booking" ("bill__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_branch_id_fkey" FOREIGN KEY ("business_adjustment__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_created_by_fkey" FOREIGN KEY ("business_adjustment__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_expense_id_fkey" FOREIGN KEY ("business_adjustment__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "business_adjustment_period_id_fkey" FOREIGN KEY ("business_adjustment__period_id") REFERENCES "gcmb_store"."period_control" ("financial_period__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_evidence_closing_id_fkey" FOREIGN KEY ("cash_closing_evidence__closing_id") REFERENCES "gcmb_store"."cash_closing_record" ("daily_cash_closing__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_handover_account_id_fkey" FOREIGN KEY ("cash_closing_handover__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_handover_closing_id_fkey" FOREIGN KEY ("cash_closing_handover__closing_id") REFERENCES "gcmb_store"."cash_closing_record" ("daily_cash_closing__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_handover_received_by_fkey" FOREIGN KEY ("cash_closing_handover__received_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_handover_requested_by_fkey" FOREIGN KEY ("cash_closing_handover__requested_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "cash_closing_notification_closing_id_fkey" FOREIGN KEY ("cash_closing_notification__closing_id") REFERENCES "gcmb_store"."cash_closing_record" ("daily_cash_closing__id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "cash_closing_notification_recipient_id_fkey" FOREIGN KEY ("cash_closing_notification__recipient_id") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_closing_id_fkey" FOREIGN KEY ("cash_closing_report__closing_id") REFERENCES "gcmb_store"."cash_closing_record" ("daily_cash_closing__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_closing_id_revision_fkey" FOREIGN KEY ("cash_closing_report__closing_id", "cash_closing_report__revision") REFERENCES "gcmb_store"."cash_closing_record" ("cash_closing_report_revision__closing_id", "cash_closing_report_revision__revision");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_revision_closing_id_fkey" FOREIGN KEY ("cash_closing_report_revision__closing_id") REFERENCES "gcmb_store"."cash_closing_record" ("daily_cash_closing__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_report_revision_submitted_by_fkey" FOREIGN KEY ("cash_closing_report_revision__submitted_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_closing_revision_evidence_closing_id_revision_fkey" FOREIGN KEY ("cash_closing_revision_evidence__closing_id", "cash_closing_revision_evidence__revision") REFERENCES "gcmb_store"."cash_closing_record" ("cash_closing_report_revision__closing_id", "cash_closing_report_revision__revision");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_account_id_fkey" FOREIGN KEY ("cash_drawer_funding__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_branch_id_fkey" FOREIGN KEY ("cash_drawer_funding__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_processed_by_fkey" FOREIGN KEY ("cash_drawer_funding__processed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_funding_requested_by_fkey" FOREIGN KEY ("cash_drawer_funding__requested_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_account_id_fkey" FOREIGN KEY ("cash_drawer_remittance__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_branch_id_fkey" FOREIGN KEY ("cash_drawer_remittance__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "cash_drawer_remittance_recorded_by_fkey" FOREIGN KEY ("cash_drawer_remittance__recorded_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_reconciliation_closing_id_fkey" FOREIGN KEY ("cash_reconciliation__closing_id") REFERENCES "gcmb_store"."cash_closing_record" ("daily_cash_closing__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "cash_reconciliation_reviewed_by_fkey" FOREIGN KEY ("cash_reconciliation__reviewed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "checkout_cash_reclassification_payment_id_fkey" FOREIGN KEY ("checkout_cash_reclassification__payment_id") REFERENCES "gcmb_store"."customer_money_record" ("payment__id");
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_branch_id_fkey" FOREIGN KEY ("combo__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "combo_room_type_id_fkey" FOREIGN KEY ("combo__room_type_id") REFERENCES "gcmb_store"."catalog_entry" ("room_type__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "combo_item_combo_id_fkey" FOREIGN KEY ("combo_item__combo_id") REFERENCES "gcmb_store"."price_offer" ("combo__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."offer_item" ADD CONSTRAINT "combo_item_menu_item_id_fkey" FOREIGN KEY ("combo_item__menu_item_id") REFERENCES "gcmb_store"."product" ("menu_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_account_id_fkey" FOREIGN KEY ("daily_cash_closing__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_branch_id_fkey" FOREIGN KEY ("daily_cash_closing__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."cash_closing_record" ADD CONSTRAINT "daily_cash_closing_submitted_by_fkey" FOREIGN KEY ("daily_cash_closing__submitted_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "deposit_booking_id_fkey" FOREIGN KEY ("deposit__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_actor_id_fkey" FOREIGN KEY ("deposit_entry__actor_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_bill_id_fkey" FOREIGN KEY ("deposit_entry__bill_id") REFERENCES "gcmb_store"."booking" ("bill__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_deposit_id_fkey" FOREIGN KEY ("deposit_entry__deposit_id") REFERENCES "gcmb_store"."booking" ("deposit__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_payment_id_fkey" FOREIGN KEY ("deposit_entry__payment_id") REFERENCES "gcmb_store"."customer_money_record" ("payment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "deposit_entry_refund_id_fkey" FOREIGN KEY ("deposit_entry__refund_id") REFERENCES "gcmb_store"."customer_money_record" ("refund_request__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."employee" ADD CONSTRAINT "employee_user_id_fkey" FOREIGN KEY ("employee__user_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "employee_assignment_assigned_by_fkey" FOREIGN KEY ("employee_assignment__assigned_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "employee_assignment_branch_id_fkey" FOREIGN KEY ("employee_assignment__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "employee_assignment_employee_id_fkey" FOREIGN KEY ("employee_assignment__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "employee_attendance_closing_closed_by_fkey" FOREIGN KEY ("employee_attendance_closing__closed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "employee_attendance_closing_employee_id_fkey" FOREIGN KEY ("employee_attendance_closing__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "employee_attendance_closing_period_id_fkey" FOREIGN KEY ("employee_attendance_closing__period_id") REFERENCES "gcmb_store"."period_control" ("attendance_period__id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "employee_pay_rate_changed_by_fkey" FOREIGN KEY ("employee_pay_rate__changed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "employee_pay_rate_employee_id_fkey" FOREIGN KEY ("employee_pay_rate__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_branch_id_fkey" FOREIGN KEY ("expense__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_category_id_fkey" FOREIGN KEY ("expense__category_id") REFERENCES "gcmb_store"."catalog_entry" ("expense_category__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_personal_payer_id_fkey" FOREIGN KEY ("expense__personal_payer_id") REFERENCES "gcmb_store"."employee" ("employee__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "expense_requested_by_fkey" FOREIGN KEY ("expense__requested_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_approval_actor_id_fkey" FOREIGN KEY ("expense_approval__actor_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_approval_expense_id_fkey" FOREIGN KEY ("expense_approval__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "expense_evidence_attachment_id_fkey" FOREIGN KEY ("expense_evidence__attachment_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "expense_evidence_expense_id_fkey" FOREIGN KEY ("expense_evidence__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_line_expense_id_fkey" FOREIGN KEY ("expense_line__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_account_id_fkey" FOREIGN KEY ("expense_payment__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_expense_id_fkey" FOREIGN KEY ("expense_payment__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "expense_payment_processed_by_fkey" FOREIGN KEY ("expense_payment__processed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "export_job_attachment_id_fkey" FOREIGN KEY ("export_job__attachment_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "export_job_payroll_period_id_fkey" FOREIGN KEY ("export_job__payroll_period_id") REFERENCES "gcmb_store"."period_control" ("payroll_period__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "export_job_requested_by_fkey" FOREIGN KEY ("export_job__requested_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_accepted_by_fkey" FOREIGN KEY ("fb_order__accepted_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_allocation_id_booking_id_fkey" FOREIGN KEY ("fb_order__allocation_id", "fb_order__booking_id") REFERENCES "gcmb_store"."room_allocation" ("room_allocation__id", "room_allocation__booking_id");
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_allocation_id_fkey" FOREIGN KEY ("fb_order__allocation_id") REFERENCES "gcmb_store"."room_allocation" ("room_allocation__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_booking_id_branch_id_fkey" FOREIGN KEY ("fb_order__booking_id", "fb_order__branch_id") REFERENCES "gcmb_store"."booking" ("booking__id", "booking__branch_id");
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_booking_id_fkey" FOREIGN KEY ("fb_order__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_branch_id_fkey" FOREIGN KEY ("fb_order__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_created_by_fkey" FOREIGN KEY ("fb_order__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fb_order_qr_session_id_fkey" FOREIGN KEY ("fb_order__qr_session_id") REFERENCES "gcmb_store"."security_record" ("room_qr_session__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fb_order" ADD CONSTRAINT "fk_fb_order_assigned_employee" FOREIGN KEY ("fb_order__assigned_employee_id") REFERENCES "gcmb_store"."employee" ("employee__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."file_record" ADD CONSTRAINT "finance_attachment_created_by_fkey" FOREIGN KEY ("finance_attachment__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_branch_id_fkey" FOREIGN KEY ("finance_expense_allocation__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_category_id_fkey" FOREIGN KEY ("finance_expense_allocation__category_id") REFERENCES "gcmb_store"."catalog_entry" ("finance_expense_category__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_expense_allocation_request_id_fkey" FOREIGN KEY ("finance_expense_allocation__request_id") REFERENCES "gcmb_store"."expense_record" ("finance_expense_request__id");
ALTER TABLE "gcmb_store"."catalog_entry" ADD CONSTRAINT "finance_expense_category_created_by_fkey" FOREIGN KEY ("finance_expense_category__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_accountant_reviewed_by_fkey" FOREIGN KEY ("finance_expense_request__accountant_reviewed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_branch_id_fkey" FOREIGN KEY ("finance_expense_request__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_category_id_fkey" FOREIGN KEY ("finance_expense_request__category_id") REFERENCES "gcmb_store"."catalog_entry" ("finance_expense_category__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_head_office_reviewed_by_fkey" FOREIGN KEY ("finance_expense_request__head_office_reviewed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_paid_by_fkey" FOREIGN KEY ("finance_expense_request__paid_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_expense_request_requested_by_fkey" FOREIGN KEY ("finance_expense_request__requested_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "finance_fund_transfer_received_by_fkey" FOREIGN KEY ("finance_fund_transfer__received_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "finance_fund_transfer_sent_by_fkey" FOREIGN KEY ("finance_fund_transfer__sent_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_branch_id_fkey" FOREIGN KEY ("finance_recurring_expense__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_category_id_fkey" FOREIGN KEY ("finance_recurring_expense__category_id") REFERENCES "gcmb_store"."catalog_entry" ("finance_expense_category__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_created_by_fkey" FOREIGN KEY ("finance_recurring_expense__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_updated_by_fkey" FOREIGN KEY ("finance_recurring_expense__updated_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "finance_recurring_expense_notice_period_id_fkey" FOREIGN KEY ("finance_recurring_expense_notice__period_id") REFERENCES "gcmb_store"."expense_record" ("finance_recurring_expense_period__id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "finance_recurring_expense_notice_recipient_id_fkey" FOREIGN KEY ("finance_recurring_expense_notice__recipient_id") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_branch_id_fkey" FOREIGN KEY ("finance_recurring_expense_period__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_category_id_fkey" FOREIGN KEY ("finance_recurring_expense_period__category_id") REFERENCES "gcmb_store"."catalog_entry" ("finance_expense_category__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_recurring_id_fkey" FOREIGN KEY ("finance_recurring_expense_period__recurring_id") REFERENCES "gcmb_store"."expense_record" ("finance_recurring_expense__id");
ALTER TABLE "gcmb_store"."expense_record" ADD CONSTRAINT "finance_recurring_expense_period_request_id_fkey" FOREIGN KEY ("finance_recurring_expense_period__request_id") REFERENCES "gcmb_store"."expense_record" ("finance_expense_request__id");
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "finance_request_history_actor_id_fkey" FOREIGN KEY ("finance_request_history__actor_id") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "finance_request_history_request_id_fkey" FOREIGN KEY ("finance_request_history__request_id") REFERENCES "gcmb_store"."expense_record" ("finance_expense_request__id");
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_request_stock_receipt_receipt_id_fkey" FOREIGN KEY ("finance_request_stock_receipt__receipt_id") REFERENCES "gcmb_store"."stock_document" ("stock_receipt__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."expense_detail" ADD CONSTRAINT "finance_request_stock_receipt_request_id_fkey" FOREIGN KEY ("finance_request_stock_receipt__request_id") REFERENCES "gcmb_store"."expense_record" ("finance_expense_request__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."financial_account" ADD CONSTRAINT "financial_account_branch_id_fkey" FOREIGN KEY ("financial_account__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."financial_entry" ADD CONSTRAINT "financial_entry_account_id_fkey" FOREIGN KEY ("financial_entry__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."financial_entry" ADD CONSTRAINT "financial_entry_branch_id_fkey" FOREIGN KEY ("financial_entry__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."financial_entry" ADD CONSTRAINT "financial_entry_transaction_id_fkey" FOREIGN KEY ("financial_entry__transaction_id") REFERENCES "gcmb_store"."ledger_transaction" ("financial_transaction__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "financial_period_closed_by_fkey" FOREIGN KEY ("financial_period__closed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_adjusts_transaction_id_fkey" FOREIGN KEY ("financial_transaction__adjusts_transaction_id") REFERENCES "gcmb_store"."ledger_transaction" ("financial_transaction__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_created_by_fkey" FOREIGN KEY ("financial_transaction__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_expense_payment_id_fkey" FOREIGN KEY ("financial_transaction__expense_payment_id") REFERENCES "gcmb_store"."expense_detail" ("expense_payment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_fund_transfer_id_fkey" FOREIGN KEY ("financial_transaction__fund_transfer_id") REFERENCES "gcmb_store"."fund_transfer_record" ("fund_transfer__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_payment_id_fkey" FOREIGN KEY ("financial_transaction__payment_id") REFERENCES "gcmb_store"."customer_money_record" ("payment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_period_id_fkey" FOREIGN KEY ("financial_transaction__period_id") REFERENCES "gcmb_store"."period_control" ("financial_period__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_refund_id_fkey" FOREIGN KEY ("financial_transaction__refund_id") REFERENCES "gcmb_store"."customer_money_record" ("refund_request__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_salary_advance_id_fkey" FOREIGN KEY ("financial_transaction__salary_advance_id") REFERENCES "gcmb_store"."payroll_disbursement" ("salary_advance__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."ledger_transaction" ADD CONSTRAINT "financial_transaction_salary_payment_id_fkey" FOREIGN KEY ("financial_transaction__salary_payment_id") REFERENCES "gcmb_store"."payroll_disbursement" ("salary_payment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_from_account_id_fkey" FOREIGN KEY ("fund_transfer__from_account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_processed_by_fkey" FOREIGN KEY ("fund_transfer__processed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."fund_transfer_record" ADD CONSTRAINT "fund_transfer_to_account_id_fkey" FOREIGN KEY ("fund_transfer__to_account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "inventory_item_branch_id_fkey" FOREIGN KEY ("inventory_item__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "inventory_item_unit_id_fkey" FOREIGN KEY ("inventory_item__unit_id") REFERENCES "gcmb_store"."catalog_entry" ("unit__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "fk_menu_item_deleted_by" FOREIGN KEY ("menu_item__deleted_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_branch_id_fkey" FOREIGN KEY ("menu_item__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_inventory_item_id_branch_id_fkey" FOREIGN KEY ("menu_item__inventory_item_id", "menu_item__branch_id") REFERENCES "gcmb_store"."product" ("inventory_item__id", "inventory_item__branch_id");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "menu_item_inventory_item_id_fkey" FOREIGN KEY ("menu_item__inventory_item_id") REFERENCES "gcmb_store"."product" ("inventory_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "operating_policy_changed_by_fkey" FOREIGN KEY ("operating_policy__changed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_booking_combo_item_id_booking_id_fkey" FOREIGN KEY ("order_line__booking_combo_item_id", "order_line__booking_id") REFERENCES "gcmb_store"."offer_item" ("booking_combo_item__id", "booking_combo_item__booking_id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_booking_combo_item_id_fkey" FOREIGN KEY ("order_line__booking_combo_item_id") REFERENCES "gcmb_store"."offer_item" ("booking_combo_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_booking_id_fkey" FOREIGN KEY ("order_line__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_branch_id_fkey" FOREIGN KEY ("order_line__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_menu_item_id_branch_id_fkey" FOREIGN KEY ("order_line__menu_item_id", "order_line__branch_id") REFERENCES "gcmb_store"."product" ("menu_item__id", "menu_item__branch_id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_menu_item_id_fkey" FOREIGN KEY ("order_line__menu_item_id") REFERENCES "gcmb_store"."product" ("menu_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_order_id_booking_id_fkey" FOREIGN KEY ("order_line__order_id", "order_line__booking_id") REFERENCES "gcmb_store"."fb_order" ("fb_order__id", "fb_order__booking_id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_order_id_branch_id_fkey" FOREIGN KEY ("order_line__order_id", "order_line__branch_id") REFERENCES "gcmb_store"."fb_order" ("fb_order__id", "fb_order__branch_id");
ALTER TABLE "gcmb_store"."sale_line" ADD CONSTRAINT "order_line_order_id_fkey" FOREIGN KEY ("order_line__order_id") REFERENCES "gcmb_store"."fb_order" ("fb_order__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_bank_transaction_id_fkey" FOREIGN KEY ("payment__bank_transaction_id") REFERENCES "gcmb_store"."bank_transaction" ("bank_transaction__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_bill_id_booking_id_fkey" FOREIGN KEY ("payment__bill_id", "payment__booking_id") REFERENCES "gcmb_store"."booking" ("bill__id", "bill__booking_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_bill_id_fkey" FOREIGN KEY ("payment__bill_id") REFERENCES "gcmb_store"."booking" ("bill__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_booking_id_branch_id_fkey" FOREIGN KEY ("payment__booking_id", "payment__branch_id") REFERENCES "gcmb_store"."booking" ("booking__id", "booking__branch_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_booking_id_fkey" FOREIGN KEY ("payment__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_branch_id_fkey" FOREIGN KEY ("payment__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_received_by_fkey" FOREIGN KEY ("payment__received_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_id_booking_id_fkey" FOREIGN KEY ("payment__request_id", "payment__booking_id") REFERENCES "gcmb_store"."customer_money_record" ("payment_request__id", "payment_request__booking_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_id_fkey" FOREIGN KEY ("payment__request_id") REFERENCES "gcmb_store"."customer_money_record" ("payment_request__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_account_id_fkey" FOREIGN KEY ("payment_request__account_id") REFERENCES "gcmb_store"."financial_account" ("financial_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_bill_id_booking_id_fkey" FOREIGN KEY ("payment_request__bill_id", "payment_request__booking_id") REFERENCES "gcmb_store"."booking" ("bill__id", "bill__booking_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_bill_id_fkey" FOREIGN KEY ("payment_request__bill_id") REFERENCES "gcmb_store"."booking" ("bill__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_booking_id_branch_id_fkey" FOREIGN KEY ("payment_request__booking_id", "payment_request__branch_id") REFERENCES "gcmb_store"."booking" ("booking__id", "booking__branch_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_booking_id_fkey" FOREIGN KEY ("payment_request__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "payment_request_branch_id_fkey" FOREIGN KEY ("payment_request__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_calendar_changed_by_fkey" FOREIGN KEY ("payroll_calendar__changed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_calendar_year_confirmed_by_fkey" FOREIGN KEY ("payroll_calendar_year__confirmed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_component_attendance_id_fkey" FOREIGN KEY ("payroll_component__attendance_id") REFERENCES "gcmb_store"."shift_record" ("attendance__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_component_branch_id_fkey" FOREIGN KEY ("payroll_component__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_component_pay_rate_id_fkey" FOREIGN KEY ("payroll_component__pay_rate_id") REFERENCES "gcmb_store"."effective_rule" ("employee_pay_rate__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_component_payroll_entry_id_fkey" FOREIGN KEY ("payroll_component__payroll_entry_id") REFERENCES "gcmb_store"."payroll_calculation" ("payroll_entry__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_entry_employee_id_fkey" FOREIGN KEY ("payroll_entry__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_entry_period_id_fkey" FOREIGN KEY ("payroll_entry__period_id") REFERENCES "gcmb_store"."period_control" ("payroll_period__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_calculation" ADD CONSTRAINT "payroll_entry_submitted_branch_id_fkey" FOREIGN KEY ("payroll_entry__submitted_branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."period_control" ADD CONSTRAINT "payroll_period_confirmed_by_fkey" FOREIGN KEY ("payroll_period__confirmed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."effective_rule" ADD CONSTRAINT "payroll_setting_changed_by_fkey" FOREIGN KEY ("payroll_setting__changed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_branch_id_fkey" FOREIGN KEY ("price_rule__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."price_offer" ADD CONSTRAINT "price_rule_room_type_id_fkey" FOREIGN KEY ("price_rule__room_type_id") REFERENCES "gcmb_store"."catalog_entry" ("room_type__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_booking_id_branch_id_fkey" FOREIGN KEY ("refund_request__booking_id", "refund_request__branch_id") REFERENCES "gcmb_store"."booking" ("booking__id", "booking__branch_id");
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_booking_id_fkey" FOREIGN KEY ("refund_request__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_branch_id_fkey" FOREIGN KEY ("refund_request__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_checkout_bill_fk" FOREIGN KEY ("refund_request__checkout_bill_id", "refund_request__booking_id") REFERENCES "gcmb_store"."booking" ("bill__id", "bill__booking_id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_deposit_id_fkey" FOREIGN KEY ("refund_request__deposit_id") REFERENCES "gcmb_store"."booking" ("deposit__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_evidence_id_fkey" FOREIGN KEY ("refund_request__evidence_id") REFERENCES "gcmb_store"."file_record" ("attachment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_overpayment_transaction_id_fkey" FOREIGN KEY ("refund_request__overpayment_transaction_id") REFERENCES "gcmb_store"."bank_transaction" ("bank_transaction__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_processed_by_fkey" FOREIGN KEY ("refund_request__processed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."customer_money_record" ADD CONSTRAINT "refund_request_requested_by_fkey" FOREIGN KEY ("refund_request__requested_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "role_permission_permission_id_fkey" FOREIGN KEY ("role_permission__permission_id") REFERENCES "gcmb_store"."access_catalog" ("permission__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."assignment" ADD CONSTRAINT "role_permission_role_id_fkey" FOREIGN KEY ("role_permission__role_id") REFERENCES "gcmb_store"."access_catalog" ("role__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_branch_id_fkey" FOREIGN KEY ("room__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."room" ADD CONSTRAINT "room_room_type_id_fkey" FOREIGN KEY ("room__room_type_id") REFERENCES "gcmb_store"."catalog_entry" ("room_type__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_booking_id_branch_id_fkey" FOREIGN KEY ("room_allocation__booking_id", "room_allocation__branch_id") REFERENCES "gcmb_store"."booking" ("booking__id", "booking__branch_id");
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_booking_id_fkey" FOREIGN KEY ("room_allocation__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_branch_id_fkey" FOREIGN KEY ("room_allocation__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_created_by_fkey" FOREIGN KEY ("room_allocation__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_room_id_branch_id_fkey" FOREIGN KEY ("room_allocation__room_id", "room_allocation__branch_id") REFERENCES "gcmb_store"."room" ("room__id", "room__branch_id");
ALTER TABLE "gcmb_store"."room_allocation" ADD CONSTRAINT "room_allocation_room_id_fkey" FOREIGN KEY ("room_allocation__room_id") REFERENCES "gcmb_store"."room" ("room__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "room_operating_status_history_changed_by_fkey" FOREIGN KEY ("room_operating_status_history__changed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."activity_history" ADD CONSTRAINT "room_operating_status_history_room_id_branch_id_fkey" FOREIGN KEY ("room_operating_status_history__room_id", "room_operating_status_history__branch_id") REFERENCES "gcmb_store"."room" ("room__id", "room__branch_id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "room_qr_session_allocation_id_booking_id_fkey" FOREIGN KEY ("room_qr_session__allocation_id", "room_qr_session__booking_id") REFERENCES "gcmb_store"."room_allocation" ("room_allocation__id", "room_allocation__booking_id");
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "room_qr_session_allocation_id_fkey" FOREIGN KEY ("room_qr_session__allocation_id") REFERENCES "gcmb_store"."room_allocation" ("room_allocation__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."security_record" ADD CONSTRAINT "room_qr_session_booking_id_fkey" FOREIGN KEY ("room_qr_session__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_branch_id_fkey" FOREIGN KEY ("salary_advance__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_employee_id_fkey" FOREIGN KEY ("salary_advance__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_period_id_fkey" FOREIGN KEY ("salary_advance__period_id") REFERENCES "gcmb_store"."period_control" ("payroll_period__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_advance_processed_by_fkey" FOREIGN KEY ("salary_advance__processed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_id_fkey" FOREIGN KEY ("salary_payment__batch_id") REFERENCES "gcmb_store"."payroll_disbursement" ("salary_payment_batch__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_payroll_entry_id_fkey" FOREIGN KEY ("salary_payment__payroll_entry_id") REFERENCES "gcmb_store"."payroll_calculation" ("payroll_entry__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_processed_by_fkey" FOREIGN KEY ("salary_payment__processed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_branch_id_fkey" FOREIGN KEY ("salary_payment_batch__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_created_by_fkey" FOREIGN KEY ("salary_payment_batch__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_payroll_period_id_fkey" FOREIGN KEY ("salary_payment_batch__payroll_period_id") REFERENCES "gcmb_store"."period_control" ("payroll_period__id");
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_batch_evidence_batch_id_fkey" FOREIGN KEY ("salary_payment_batch_evidence__batch_id") REFERENCES "gcmb_store"."payroll_disbursement" ("salary_payment_batch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."payroll_disbursement" ADD CONSTRAINT "salary_payment_evidence_payment_id_fkey" FOREIGN KEY ("salary_payment_evidence__payment_id") REFERENCES "gcmb_store"."payroll_disbursement" ("salary_payment__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "scheduled_shift_branch_id_fkey" FOREIGN KEY ("scheduled_shift__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "scheduled_shift_created_by_fkey" FOREIGN KEY ("scheduled_shift__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "scheduled_shift_template_id_fkey" FOREIGN KEY ("scheduled_shift__template_id") REFERENCES "gcmb_store"."shift_record" ("shift_template__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_assignment_assigned_by_fkey" FOREIGN KEY ("shift_assignment__assigned_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_assignment_employee_id_fkey" FOREIGN KEY ("shift_assignment__employee_id") REFERENCES "gcmb_store"."employee" ("employee__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."shift_record" ADD CONSTRAINT "shift_assignment_shift_id_fkey" FOREIGN KEY ("shift_assignment__shift_id") REFERENCES "gcmb_store"."shift_record" ("scheduled_shift__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_branch_id_fkey" FOREIGN KEY ("shift_cash_dispatch__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_handed_by_fkey" FOREIGN KEY ("shift_cash_dispatch__handed_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_dispatch_resolved_by_fkey" FOREIGN KEY ("shift_cash_dispatch__resolved_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_branch_id_fkey" FOREIGN KEY ("shift_cash_handover__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_received_by_fkey" FOREIGN KEY ("shift_cash_handover__received_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."drawer_operation" ADD CONSTRAINT "shift_cash_handover_resolved_by_fkey" FOREIGN KEY ("shift_cash_handover__resolved_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_batch_branch_id_fkey" FOREIGN KEY ("source_import_batch__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_record_batch_id_fkey" FOREIGN KEY ("source_import_record__batch_id") REFERENCES "gcmb_store"."report_io" ("source_import_batch__id");
ALTER TABLE "gcmb_store"."report_io" ADD CONSTRAINT "source_import_record_branch_id_fkey" FOREIGN KEY ("source_import_record__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."product" ADD CONSTRAINT "stock_balance_inventory_item_id_fkey" FOREIGN KEY ("stock_balance__inventory_item_id") REFERENCES "gcmb_store"."product" ("inventory_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_actor_id_fkey" FOREIGN KEY ("stock_movement__actor_id") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_inventory_item_id_fkey" FOREIGN KEY ("stock_movement__inventory_item_id") REFERENCES "gcmb_store"."product" ("inventory_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_order_line_id_fkey" FOREIGN KEY ("stock_movement__order_line_id") REFERENCES "gcmb_store"."sale_line" ("order_line__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_receipt_line_id_fkey" FOREIGN KEY ("stock_movement__receipt_line_id") REFERENCES "gcmb_store"."stock_document" ("stock_receipt_line__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_movement" ADD CONSTRAINT "stock_movement_reverses_id_fkey" FOREIGN KEY ("stock_movement__reverses_id") REFERENCES "gcmb_store"."stock_movement" ("stock_movement__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_branch_id_fkey" FOREIGN KEY ("stock_receipt__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_expense_id_fkey" FOREIGN KEY ("stock_receipt__expense_id") REFERENCES "gcmb_store"."expense_record" ("expense__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_posted_by_fkey" FOREIGN KEY ("stock_receipt__posted_by") REFERENCES "gcmb_store"."user_account" ("user_account__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_line_branch_id_fkey" FOREIGN KEY ("stock_receipt_line__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_line_inventory_item_id_branch_id_fkey" FOREIGN KEY ("stock_receipt_line__inventory_item_id", "stock_receipt_line__branch_id") REFERENCES "gcmb_store"."product" ("inventory_item__id", "inventory_item__branch_id");
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_line_inventory_item_id_fkey" FOREIGN KEY ("stock_receipt_line__inventory_item_id") REFERENCES "gcmb_store"."product" ("inventory_item__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_line_receipt_id_branch_id_fkey" FOREIGN KEY ("stock_receipt_line__receipt_id", "stock_receipt_line__branch_id") REFERENCES "gcmb_store"."stock_document" ("stock_receipt__id", "stock_receipt__branch_id");
ALTER TABLE "gcmb_store"."stock_document" ADD CONSTRAINT "stock_receipt_line_receipt_id_fkey" FOREIGN KEY ("stock_receipt_line__receipt_id") REFERENCES "gcmb_store"."stock_document" ("stock_receipt__id") ON DELETE RESTRICT;
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "tax_invoice_read_booking_id_fkey" FOREIGN KEY ("tax_invoice_read__booking_id") REFERENCES "gcmb_store"."booking" ("tax_invoice_request__booking_id");
ALTER TABLE "gcmb_store"."recipient_event" ADD CONSTRAINT "tax_invoice_read_user_id_fkey" FOREIGN KEY ("tax_invoice_read__user_id") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "tax_invoice_request_booking_id_fkey" FOREIGN KEY ("tax_invoice_request__booking_id") REFERENCES "gcmb_store"."booking" ("booking__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "tax_invoice_request_created_by_fkey" FOREIGN KEY ("tax_invoice_request__created_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."booking" ADD CONSTRAINT "tax_invoice_request_updated_by_fkey" FOREIGN KEY ("tax_invoice_request__updated_by") REFERENCES "gcmb_store"."user_account" ("user_account__id");
ALTER TABLE "gcmb_store"."user_account" ADD CONSTRAINT "user_account_branch_id_fkey" FOREIGN KEY ("user_account__branch_id") REFERENCES "gcmb_store"."branch" ("branch__id");
ALTER TABLE "gcmb_store"."user_account" ADD CONSTRAINT "user_account_role_id_fkey" FOREIGN KEY ("user_account__role_id") REFERENCES "gcmb_store"."access_catalog" ("role__id") ON DELETE RESTRICT;

-- 4. Replace original tables by views
DROP VIEW gcmb."v_expense_recognition", gcmb."v_deposit_balance", gcmb."v_cash_variance_alert", gcmb."v_bill_balance", gcmb."v_account_balance", gcmb."drawer_funding_movement", gcmb."daily_till_movement", gcmb."cash_handover_movement";
DROP FUNCTION gcmb.room_has_blocking_incident(uuid,uuid);
DROP TABLE gcmb."branch", gcmb."role", gcmb."permission", gcmb."role_permission", gcmb."branch_manager_assignment", gcmb."employee_assignment", gcmb."user_account", gcmb."employee", gcmb."auth_token", gcmb."auth_rate_limit", gcmb."room_qr_session", gcmb."audit_event", gcmb."room_operating_status_history", gcmb."booking_event", gcmb."finance_request_history", gcmb."asset_incident_progress", gcmb."attachment", gcmb."finance_attachment", gcmb."expense_evidence", gcmb."room_type", gcmb."unit", gcmb."asset_category", gcmb."expense_category", gcmb."finance_expense_category", gcmb."room", gcmb."price_rule", gcmb."combo", gcmb."combo_item", gcmb."booking_combo_item", gcmb."booking", gcmb."booking_hourly_meter", gcmb."deposit", gcmb."bill", gcmb."tax_invoice_request", gcmb."room_allocation", gcmb."booking_charge", gcmb."order_line", gcmb."bill_line", gcmb."payment_request", gcmb."payment", gcmb."checkout_cash_reclassification", gcmb."deposit_entry", gcmb."refund_request", gcmb."tax_invoice_read", gcmb."finance_recurring_expense_notice", gcmb."cash_closing_notification", gcmb."inventory_item", gcmb."stock_balance", gcmb."menu_item", gcmb."fb_order", gcmb."stock_receipt", gcmb."stock_receipt_line", gcmb."stock_movement", gcmb."asset", gcmb."asset_incident", gcmb."asset_repair", gcmb."asset_transfer", gcmb."shift_template", gcmb."scheduled_shift", gcmb."shift_assignment", gcmb."attendance", gcmb."attendance_issue", gcmb."attendance_period", gcmb."employee_attendance_closing", gcmb."payroll_period", gcmb."financial_period", gcmb."employee_pay_rate", gcmb."branch_employee_pay_rate", gcmb."payroll_setting", gcmb."operating_policy", gcmb."payroll_calendar_year", gcmb."payroll_calendar", gcmb."branch_payroll_submission", gcmb."payroll_entry", gcmb."payroll_component", gcmb."salary_advance", gcmb."advance_application", gcmb."salary_payment", gcmb."salary_payment_evidence", gcmb."salary_payment_batch", gcmb."salary_payment_batch_evidence", gcmb."financial_account", gcmb."bank_transaction", gcmb."daily_cash_closing", gcmb."cash_closing_report", gcmb."cash_closing_report_revision", gcmb."cash_reconciliation", gcmb."cash_closing_handover", gcmb."cash_closing_evidence", gcmb."cash_closing_revision_evidence", gcmb."cash_drawer_funding", gcmb."cash_drawer_remittance", gcmb."shift_cash_dispatch", gcmb."shift_cash_handover", gcmb."fund_transfer", gcmb."finance_fund_transfer", gcmb."expense", gcmb."finance_expense_request", gcmb."finance_recurring_expense", gcmb."finance_recurring_expense_period", gcmb."expense_line", gcmb."expense_approval", gcmb."expense_payment", gcmb."finance_expense_allocation", gcmb."finance_request_stock_receipt", gcmb."financial_transaction", gcmb."business_adjustment", gcmb."financial_entry", gcmb."source_import_batch", gcmb."source_import_record", gcmb."export_job", gcmb."equipment_asset_code_counter";
CREATE VIEW gcmb."branch" AS SELECT "branch__id" AS "id", "branch__code" AS "code", "branch__name" AS "name", "branch__address" AS "address", "branch__phone" AS "phone", "branch__timezone" AS "timezone", "branch__status" AS "status", "branch__opened_on" AS "opened_on", "branch__closed_on" AS "closed_on", "branch__created_at" AS "created_at", "branch__notes" AS "notes", "branch__status_reason" AS "status_reason", "branch__updated_at" AS "updated_at" FROM gcmb_store."branch" WHERE kind = 'branch';
ALTER VIEW gcmb."branch" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."branch" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."branch" ALTER COLUMN "notes" SET DEFAULT ''::text;
ALTER VIEW gcmb."branch" ALTER COLUMN "status_reason" SET DEFAULT ''::text;
ALTER VIEW gcmb."branch" ALTER COLUMN "updated_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."role" AS SELECT "role__id" AS "id", "role__code" AS "code", "role__name" AS "name", "role__created_at" AS "created_at" FROM gcmb_store."access_catalog" WHERE kind = 'role';
ALTER VIEW gcmb."role" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."role" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."permission" AS SELECT "permission__id" AS "id", "permission__code" AS "code", "permission__name" AS "name", "permission__created_at" AS "created_at" FROM gcmb_store."access_catalog" WHERE kind = 'permission';
ALTER VIEW gcmb."permission" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."permission" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."role_permission" AS SELECT "role_permission__id" AS "id", "role_permission__role_id" AS "role_id", "role_permission__permission_id" AS "permission_id", "role_permission__scope" AS "scope", "role_permission__created_at" AS "created_at" FROM gcmb_store."assignment" WHERE kind = 'role_permission';
ALTER VIEW gcmb."role_permission" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."role_permission" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."branch_manager_assignment" AS SELECT "branch_manager_assignment__branch_id" AS "branch_id", "branch_manager_assignment__user_id" AS "user_id", "branch_manager_assignment__assigned_by" AS "assigned_by", "branch_manager_assignment__assigned_at" AS "assigned_at" FROM gcmb_store."assignment" WHERE kind = 'branch_manager_assignment';
ALTER VIEW gcmb."branch_manager_assignment" ALTER COLUMN "assigned_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."employee_assignment" AS SELECT "employee_assignment__id" AS "id", "employee_assignment__employee_id" AS "employee_id", "employee_assignment__branch_id" AS "branch_id", "employee_assignment__valid_from" AS "valid_from", "employee_assignment__valid_to" AS "valid_to", "employee_assignment__is_branch_manager" AS "is_branch_manager", "employee_assignment__assigned_by" AS "assigned_by", "employee_assignment__reason" AS "reason", "employee_assignment__created_at" AS "created_at" FROM gcmb_store."assignment" WHERE kind = 'employee_assignment';
ALTER VIEW gcmb."employee_assignment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."employee_assignment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."user_account" AS SELECT "user_account__id" AS "id", "user_account__username" AS "username", "user_account__email" AS "email", "user_account__password_hash" AS "password_hash", "user_account__role_id" AS "role_id", "user_account__status" AS "status", "user_account__failed_login_count" AS "failed_login_count", "user_account__locked_until" AS "locked_until", "user_account__last_login_at" AS "last_login_at", "user_account__password_changed_at" AS "password_changed_at", "user_account__created_at" AS "created_at", "user_account__branch_id" AS "branch_id" FROM gcmb_store."user_account" WHERE kind = 'user_account';
ALTER VIEW gcmb."user_account" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."user_account" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."employee" AS SELECT "employee__id" AS "id", "employee__code" AS "code", "employee__user_id" AS "user_id", "employee__full_name" AS "full_name", "employee__identity_number" AS "identity_number", "employee__phone" AS "phone", "employee__address" AS "address", "employee__bank_name" AS "bank_name", "employee__bank_account" AS "bank_account", "employee__bank_holder" AS "bank_holder", "employee__hired_on" AS "hired_on", "employee__resigned_on" AS "resigned_on", "employee__status" AS "status", "employee__created_at" AS "created_at", "employee__position" AS "position", "employee__contact_email" AS "contact_email", "employee__notes" AS "notes", "employee__version" AS "version" FROM gcmb_store."employee" WHERE kind = 'employee';
ALTER VIEW gcmb."employee" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."employee" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."employee" ALTER COLUMN "position" SET DEFAULT 'OTHER'::character varying;
ALTER VIEW gcmb."employee" ALTER COLUMN "notes" SET DEFAULT ''::text;
ALTER VIEW gcmb."employee" ALTER COLUMN "version" SET DEFAULT 0;
CREATE VIEW gcmb."auth_token" AS SELECT "auth_token__id" AS "id", "auth_token__user_id" AS "user_id", "auth_token__token_hash" AS "token_hash", "auth_token__kind" AS "kind", "auth_token__expires_at" AS "expires_at", "auth_token__used_at" AS "used_at", "auth_token__revoked_at" AS "revoked_at", "auth_token__created_at" AS "created_at", "auth_token__code_hash" AS "code_hash", "auth_token__failed_attempts" AS "failed_attempts", "auth_token__selected_branch_id" AS "selected_branch_id" FROM gcmb_store."security_record" WHERE kind = 'auth_token';
ALTER VIEW gcmb."auth_token" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."auth_token" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."auth_token" ALTER COLUMN "failed_attempts" SET DEFAULT 0;
CREATE VIEW gcmb."auth_rate_limit" AS SELECT "auth_rate_limit__bucket_key" AS "bucket_key", "auth_rate_limit__window_start" AS "window_start", "auth_rate_limit__attempts" AS "attempts" FROM gcmb_store."security_record" WHERE kind = 'auth_rate_limit';
CREATE VIEW gcmb."room_qr_session" AS SELECT "room_qr_session__id" AS "id", "room_qr_session__booking_id" AS "booking_id", "room_qr_session__allocation_id" AS "allocation_id", "room_qr_session__token_hash" AS "token_hash", "room_qr_session__expires_at" AS "expires_at", "room_qr_session__revoked_at" AS "revoked_at", "room_qr_session__created_at" AS "created_at" FROM gcmb_store."security_record" WHERE kind = 'room_qr_session';
ALTER VIEW gcmb."room_qr_session" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."room_qr_session" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."audit_event" AS SELECT "audit_event__id" AS "id", "audit_event__actor_id" AS "actor_id", "audit_event__branch_id" AS "branch_id", "audit_event__action" AS "action", "audit_event__entity_type" AS "entity_type", "audit_event__entity_id" AS "entity_id", "audit_event__before_data" AS "before_data", "audit_event__after_data" AS "after_data", "audit_event__reason" AS "reason", "audit_event__request_id" AS "request_id", "audit_event__created_at" AS "created_at" FROM gcmb_store."activity_history" WHERE kind = 'audit_event';
ALTER VIEW gcmb."audit_event" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."audit_event" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."room_operating_status_history" AS SELECT "room_operating_status_history__id" AS "id", "room_operating_status_history__room_id" AS "room_id", "room_operating_status_history__branch_id" AS "branch_id", "room_operating_status_history__previous_status" AS "previous_status", "room_operating_status_history__new_status" AS "new_status", "room_operating_status_history__reason" AS "reason", "room_operating_status_history__expected_ready_at" AS "expected_ready_at", "room_operating_status_history__changed_by" AS "changed_by", "room_operating_status_history__changed_at" AS "changed_at" FROM gcmb_store."activity_history" WHERE kind = 'room_operating_status_history';
ALTER VIEW gcmb."room_operating_status_history" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."room_operating_status_history" ALTER COLUMN "reason" SET DEFAULT ''::text;
ALTER VIEW gcmb."room_operating_status_history" ALTER COLUMN "changed_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."booking_event" AS SELECT "booking_event__id" AS "id", "booking_event__booking_id" AS "booking_id", "booking_event__actor_id" AS "actor_id", "booking_event__event_type" AS "event_type", "booking_event__reason" AS "reason", "booking_event__details" AS "details", "booking_event__created_at" AS "created_at" FROM gcmb_store."activity_history" WHERE kind = 'booking_event';
ALTER VIEW gcmb."booking_event" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."booking_event" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_request_history" AS SELECT "finance_request_history__id" AS "id", "finance_request_history__request_id" AS "request_id", "finance_request_history__actor_id" AS "actor_id", "finance_request_history__action" AS "action", "finance_request_history__note" AS "note", "finance_request_history__created_at" AS "created_at" FROM gcmb_store."activity_history" WHERE kind = 'finance_request_history';
ALTER VIEW gcmb."finance_request_history" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_request_history" ALTER COLUMN "note" SET DEFAULT ''::character varying;
ALTER VIEW gcmb."finance_request_history" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."asset_incident_progress" AS SELECT "asset_incident_progress__id" AS "id", "asset_incident_progress__incident_id" AS "incident_id", "asset_incident_progress__logged_by" AS "logged_by", "asset_incident_progress__status" AS "status", "asset_incident_progress__note" AS "note", "asset_incident_progress__expected_completion_on" AS "expected_completion_on", "asset_incident_progress__created_at" AS "created_at" FROM gcmb_store."activity_history" WHERE kind = 'asset_incident_progress';
ALTER VIEW gcmb."asset_incident_progress" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."asset_incident_progress" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."attachment" AS SELECT "attachment__id" AS "id", "attachment__object_key" AS "object_key", "attachment__original_name" AS "original_name", "attachment__mime_type" AS "mime_type", "attachment__byte_size" AS "byte_size", "attachment__sha256" AS "sha256", "attachment__uploaded_by" AS "uploaded_by", "attachment__created_at" AS "created_at" FROM gcmb_store."file_record" WHERE kind = 'attachment';
ALTER VIEW gcmb."attachment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."attachment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_attachment" AS SELECT "finance_attachment__id" AS "id", "finance_attachment__owner_type" AS "owner_type", "finance_attachment__owner_id" AS "owner_id", "finance_attachment__kind" AS "kind", "finance_attachment__object_key" AS "object_key", "finance_attachment__original_name" AS "original_name", "finance_attachment__mime_type" AS "mime_type", "finance_attachment__byte_size" AS "byte_size", "finance_attachment__sha256" AS "sha256", "finance_attachment__created_by" AS "created_by", "finance_attachment__created_at" AS "created_at" FROM gcmb_store."file_record" WHERE kind = 'finance_attachment';
ALTER VIEW gcmb."finance_attachment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_attachment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."expense_evidence" AS SELECT "expense_evidence__id" AS "id", "expense_evidence__expense_id" AS "expense_id", "expense_evidence__attachment_id" AS "attachment_id", "expense_evidence__kind" AS "kind", "expense_evidence__created_at" AS "created_at" FROM gcmb_store."file_record" WHERE kind = 'expense_evidence';
ALTER VIEW gcmb."expense_evidence" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."expense_evidence" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."room_type" AS SELECT "room_type__id" AS "id", "room_type__code" AS "code", "room_type__name" AS "name", "room_type__mode" AS "mode", "room_type__capacity" AS "capacity", "room_type__description" AS "description", "room_type__active" AS "active", "room_type__created_at" AS "created_at" FROM gcmb_store."catalog_entry" WHERE kind = 'room_type';
ALTER VIEW gcmb."room_type" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."room_type" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."unit" AS SELECT "unit__id" AS "id", "unit__code" AS "code", "unit__name" AS "name", "unit__created_at" AS "created_at" FROM gcmb_store."catalog_entry" WHERE kind = 'unit';
ALTER VIEW gcmb."unit" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."unit" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."asset_category" AS SELECT "asset_category__id" AS "id", "asset_category__branch_id" AS "branch_id", "asset_category__code" AS "code", "asset_category__name" AS "name", "asset_category__active" AS "active", "asset_category__created_at" AS "created_at", "asset_category__description" AS "description" FROM gcmb_store."catalog_entry" WHERE kind = 'asset_category';
ALTER VIEW gcmb."asset_category" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."asset_category" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."asset_category" ALTER COLUMN "description" SET DEFAULT ''::character varying;
CREATE VIEW gcmb."expense_category" AS SELECT "expense_category__id" AS "id", "expense_category__code" AS "code", "expense_category__name" AS "name", "expense_category__class" AS "class", "expense_category__active" AS "active", "expense_category__created_at" AS "created_at" FROM gcmb_store."catalog_entry" WHERE kind = 'expense_category';
ALTER VIEW gcmb."expense_category" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."expense_category" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_expense_category" AS SELECT "finance_expense_category__id" AS "id", "finance_expense_category__code" AS "code", "finance_expense_category__name" AS "name", "finance_expense_category__description" AS "description", "finance_expense_category__active" AS "active", "finance_expense_category__created_by" AS "created_by", "finance_expense_category__created_at" AS "created_at", "finance_expense_category__updated_at" AS "updated_at", "finance_expense_category__cost_type" AS "cost_type", "finance_expense_category__category_group" AS "category_group", "finance_expense_category__cost_nature" AS "cost_nature", "finance_expense_category__recognition_mode" AS "recognition_mode", "finance_expense_category__default_allocation_months" AS "default_allocation_months", "finance_expense_category__invoice_required" AS "invoice_required", "finance_expense_category__reimbursement_allowed" AS "reimbursement_allowed" FROM gcmb_store."catalog_entry" WHERE kind = 'finance_expense_category';
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "description" SET DEFAULT ''::character varying;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "active" SET DEFAULT true;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "updated_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "cost_type" SET DEFAULT 'OPEX'::character varying;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "category_group" SET DEFAULT 'OTHER'::character varying;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "cost_nature" SET DEFAULT 'VARIABLE'::character varying;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "recognition_mode" SET DEFAULT 'IMMEDIATE'::character varying;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "invoice_required" SET DEFAULT false;
ALTER VIEW gcmb."finance_expense_category" ALTER COLUMN "reimbursement_allowed" SET DEFAULT true;
CREATE VIEW gcmb."room" AS SELECT "room__id" AS "id", "room__branch_id" AS "branch_id", "room__room_type_id" AS "room_type_id", "room__code" AS "code", "room__name" AS "name", "room__capacity" AS "capacity", "room__operating_status" AS "operating_status", "room__created_at" AS "created_at", "room__floor_number" AS "floor_number", "room__description" AS "description", "room__status_reason" AS "status_reason", "room__expected_ready_at" AS "expected_ready_at", "room__mr_code" AS "mr_code" FROM gcmb_store."room" WHERE kind = 'room';
ALTER VIEW gcmb."room" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."room" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."room" ALTER COLUMN "floor_number" SET DEFAULT 1;
ALTER VIEW gcmb."room" ALTER COLUMN "description" SET DEFAULT ''::text;
ALTER VIEW gcmb."room" ALTER COLUMN "status_reason" SET DEFAULT ''::text;
ALTER VIEW gcmb."room" ALTER COLUMN "mr_code" SET DEFAULT ('MR-'::text || upper(replace((gen_random_uuid())::text, '-'::text, ''::text)));
CREATE VIEW gcmb."price_rule" AS SELECT "price_rule__id" AS "id", "price_rule__room_type_id" AS "room_type_id", "price_rule__branch_id" AS "branch_id", "price_rule__name" AS "name", "price_rule__valid_from" AS "valid_from", "price_rule__valid_to" AS "valid_to", "price_rule__day_kind" AS "day_kind", "price_rule__specific_date" AS "specific_date", "price_rule__minute_from" AS "minute_from", "price_rule__minute_to" AS "minute_to", "price_rule__hourly_price" AS "hourly_price", "price_rule__overtime_hourly_price" AS "overtime_hourly_price", "price_rule__billing_step_minutes" AS "billing_step_minutes", "price_rule__priority" AS "priority", "price_rule__active" AS "active", "price_rule__created_at" AS "created_at", "price_rule__code" AS "code", "price_rule__version" AS "version", "price_rule__weekdays" AS "weekdays" FROM gcmb_store."price_offer" WHERE kind = 'price_rule';
ALTER VIEW gcmb."price_rule" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."price_rule" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."price_rule" ALTER COLUMN "version" SET DEFAULT 1;
ALTER VIEW gcmb."price_rule" ALTER COLUMN "weekdays" SET DEFAULT ARRAY[(1)::smallint, (2)::smallint, (3)::smallint, (4)::smallint, (5)::smallint, (6)::smallint, (7)::smallint];
CREATE VIEW gcmb."combo" AS SELECT "combo__id" AS "id", "combo__code" AS "code", "combo__version" AS "version", "combo__room_type_id" AS "room_type_id", "combo__name" AS "name", "combo__duration_minutes" AS "duration_minutes", "combo__price" AS "price", "combo__deposit_required" AS "deposit_required", "combo__overtime_hourly_price" AS "overtime_hourly_price", "combo__valid_from" AS "valid_from", "combo__valid_to" AS "valid_to", "combo__active" AS "active", "combo__created_at" AS "created_at", "combo__mode" AS "mode", "combo__branch_id" AS "branch_id", "combo__day_group" AS "day_group", "combo__minute_from" AS "minute_from", "combo__minute_to" AS "minute_to", "combo__min_guests" AS "min_guests", "combo__max_guests" AS "max_guests", "combo__included_description" AS "included_description", "combo__priority" AS "priority", "combo__included_fnb_quantity" AS "included_fnb_quantity", "combo__included_food_quantity" AS "included_food_quantity" FROM gcmb_store."price_offer" WHERE kind = 'combo';
ALTER VIEW gcmb."combo" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."combo" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."combo" ALTER COLUMN "day_group" SET DEFAULT 'ALL'::character varying;
ALTER VIEW gcmb."combo" ALTER COLUMN "minute_from" SET DEFAULT 0;
ALTER VIEW gcmb."combo" ALTER COLUMN "minute_to" SET DEFAULT 1440;
ALTER VIEW gcmb."combo" ALTER COLUMN "min_guests" SET DEFAULT 1;
ALTER VIEW gcmb."combo" ALTER COLUMN "included_description" SET DEFAULT ''::text;
ALTER VIEW gcmb."combo" ALTER COLUMN "priority" SET DEFAULT 100;
ALTER VIEW gcmb."combo" ALTER COLUMN "included_fnb_quantity" SET DEFAULT 0;
ALTER VIEW gcmb."combo" ALTER COLUMN "included_food_quantity" SET DEFAULT 0;
CREATE VIEW gcmb."combo_item" AS SELECT "combo_item__id" AS "id", "combo_item__combo_id" AS "combo_id", "combo_item__menu_item_id" AS "menu_item_id", "combo_item__quantity" AS "quantity", "combo_item__created_at" AS "created_at", "combo_item__menu_item_code" AS "menu_item_code", "combo_item__menu_item_name" AS "menu_item_name", "combo_item__menu_item_category" AS "menu_item_category" FROM gcmb_store."offer_item" WHERE kind = 'combo_item';
ALTER VIEW gcmb."combo_item" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."combo_item" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."booking_combo_item" AS SELECT "booking_combo_item__id" AS "id", "booking_combo_item__booking_id" AS "booking_id", "booking_combo_item__combo_item_id" AS "combo_item_id", "booking_combo_item__menu_item_id" AS "menu_item_id", "booking_combo_item__item_name_snapshot" AS "item_name_snapshot", "booking_combo_item__included_quantity" AS "included_quantity", "booking_combo_item__created_at" AS "created_at" FROM gcmb_store."offer_item" WHERE kind = 'booking_combo_item';
ALTER VIEW gcmb."booking_combo_item" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."booking_combo_item" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."booking" AS SELECT "booking__id" AS "id", "booking__branch_id" AS "branch_id", "booking__code" AS "code", "booking__contact_name" AS "contact_name", "booking__contact_phone" AS "contact_phone", "booking__channel" AS "channel", "booking__planned_start" AS "planned_start", "booking__planned_end" AS "planned_end", "booking__actual_checkin" AS "actual_checkin", "booking__actual_checkout" AS "actual_checkout", "booking__status" AS "status", "booking__cancelled_at" AS "cancelled_at", "booking__cancellation_reason" AS "cancellation_reason", "booking__refund_cutoff_minutes" AS "refund_cutoff_minutes", "booking__created_by" AS "created_by", "booking__note" AS "note", "booking__created_at" AS "created_at", "booking__guest_count" AS "guest_count", "booking__combo_included_drink_quantity" AS "combo_included_drink_quantity", "booking__combo_included_food_quantity" AS "combo_included_food_quantity", "booking__room_type_id" AS "room_type_id" FROM gcmb_store."booking" WHERE kind = 'booking';
ALTER VIEW gcmb."booking" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."booking" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."booking" ALTER COLUMN "guest_count" SET DEFAULT 1;
ALTER VIEW gcmb."booking" ALTER COLUMN "combo_included_drink_quantity" SET DEFAULT 0;
ALTER VIEW gcmb."booking" ALTER COLUMN "combo_included_food_quantity" SET DEFAULT 0;
CREATE VIEW gcmb."booking_hourly_meter" AS SELECT "booking_hourly_meter__id" AS "id", "booking_hourly_meter__booking_id" AS "booking_id", "booking_hourly_meter__allocation_id" AS "allocation_id", "booking_hourly_meter__price_rule_id" AS "price_rule_id", "booking_hourly_meter__started_at" AS "started_at", "booking_hourly_meter__billed_from" AS "billed_from", "booking_hourly_meter__original_allocation_end" AS "original_allocation_end", "booking_hourly_meter__reserved_until" AS "reserved_until", "booking_hourly_meter__hourly_price" AS "hourly_price", "booking_hourly_meter__status" AS "status", "booking_hourly_meter__stopped_at" AS "stopped_at", "booking_hourly_meter__billed_minutes" AS "billed_minutes", "booking_hourly_meter__amount" AS "amount", "booking_hourly_meter__started_by" AS "started_by", "booking_hourly_meter__stopped_by" AS "stopped_by" FROM gcmb_store."booking" WHERE kind = 'booking_hourly_meter';
ALTER VIEW gcmb."booking_hourly_meter" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."booking_hourly_meter" ALTER COLUMN "status" SET DEFAULT 'RUNNING'::character varying;
CREATE VIEW gcmb."deposit" AS SELECT "deposit__id" AS "id", "deposit__booking_id" AS "booking_id", "deposit__created_at" AS "created_at" FROM gcmb_store."booking" WHERE kind = 'deposit';
ALTER VIEW gcmb."deposit" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."deposit" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."bill" AS SELECT "bill__id" AS "id", "bill__booking_id" AS "booking_id", "bill__branch_id" AS "branch_id", "bill__number" AS "number", "bill__status" AS "status", "bill__gross_amount" AS "gross_amount", "bill__discount_amount" AS "discount_amount", "bill__discount_reference" AS "discount_reference", "bill__discount_reason" AS "discount_reason", "bill__discount_by" AS "discount_by", "bill__net_amount" AS "net_amount", "bill__issued_at" AS "issued_at", "bill__completed_at" AS "completed_at", "bill__created_at" AS "created_at", "bill__checkout_at" AS "checkout_at", "bill__inspection_note" AS "inspection_note", "bill__issued_by" AS "issued_by", "bill__planned_cash" AS "planned_cash", "bill__planned_cash_tendered" AS "planned_cash_tendered", "bill__checkout_rounding_adjustment" AS "checkout_rounding_adjustment" FROM gcmb_store."booking" WHERE kind = 'bill';
ALTER VIEW gcmb."bill" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."bill" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."bill" ALTER COLUMN "inspection_note" SET DEFAULT ''::text;
ALTER VIEW gcmb."bill" ALTER COLUMN "planned_cash" SET DEFAULT 0;
ALTER VIEW gcmb."bill" ALTER COLUMN "planned_cash_tendered" SET DEFAULT 0;
ALTER VIEW gcmb."bill" ALTER COLUMN "checkout_rounding_adjustment" SET DEFAULT 0;
CREATE VIEW gcmb."tax_invoice_request" AS SELECT "tax_invoice_request__booking_id" AS "booking_id", "tax_invoice_request__buyer_name" AS "buyer_name", "tax_invoice_request__tax_code" AS "tax_code", "tax_invoice_request__buyer_address" AS "buyer_address", "tax_invoice_request__contact_email" AS "contact_email", "tax_invoice_request__status" AS "status", "tax_invoice_request__note" AS "note", "tax_invoice_request__delivery_result" AS "delivery_result", "tax_invoice_request__version" AS "version", "tax_invoice_request__created_by" AS "created_by", "tax_invoice_request__updated_by" AS "updated_by", "tax_invoice_request__created_at" AS "created_at", "tax_invoice_request__updated_at" AS "updated_at" FROM gcmb_store."booking" WHERE kind = 'tax_invoice_request';
ALTER VIEW gcmb."tax_invoice_request" ALTER COLUMN "status" SET DEFAULT 'REQUESTED'::character varying;
ALTER VIEW gcmb."tax_invoice_request" ALTER COLUMN "note" SET DEFAULT ''::character varying;
ALTER VIEW gcmb."tax_invoice_request" ALTER COLUMN "delivery_result" SET DEFAULT ''::character varying;
ALTER VIEW gcmb."tax_invoice_request" ALTER COLUMN "version" SET DEFAULT 0;
ALTER VIEW gcmb."tax_invoice_request" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."tax_invoice_request" ALTER COLUMN "updated_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."room_allocation" AS SELECT "room_allocation__id" AS "id", "room_allocation__branch_id" AS "branch_id", "room_allocation__booking_id" AS "booking_id", "room_allocation__room_id" AS "room_id", "room_allocation__starts_at" AS "starts_at", "room_allocation__ends_at" AS "ends_at", "room_allocation__actual_start" AS "actual_start", "room_allocation__actual_end" AS "actual_end", "room_allocation__state" AS "state", "room_allocation__change_reason" AS "change_reason", "room_allocation__change_cause" AS "change_cause", "room_allocation__created_by" AS "created_by", "room_allocation__created_at" AS "created_at" FROM gcmb_store."room_allocation" WHERE kind = 'room_allocation';
ALTER VIEW gcmb."room_allocation" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."room_allocation" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."booking_charge" AS SELECT "booking_charge__id" AS "id", "booking_charge__booking_id" AS "booking_id", "booking_charge__allocation_id" AS "allocation_id", "booking_charge__price_rule_id" AS "price_rule_id", "booking_charge__combo_id" AS "combo_id", "booking_charge__kind" AS "kind", "booking_charge__description" AS "description", "booking_charge__quantity" AS "quantity", "booking_charge__unit_price" AS "unit_price", "booking_charge__amount" AS "amount", "booking_charge__pricing_snapshot" AS "pricing_snapshot", "booking_charge__status" AS "status", "booking_charge__created_at" AS "created_at" FROM gcmb_store."sale_line" WHERE kind = 'booking_charge';
ALTER VIEW gcmb."booking_charge" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."booking_charge" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."order_line" AS SELECT "order_line__id" AS "id", "order_line__order_id" AS "order_id", "order_line__branch_id" AS "branch_id", "order_line__booking_id" AS "booking_id", "order_line__menu_item_id" AS "menu_item_id", "order_line__booking_combo_item_id" AS "booking_combo_item_id", "order_line__name_snapshot" AS "name_snapshot", "order_line__quantity" AS "quantity", "order_line__unit_price" AS "unit_price", "order_line__created_at" AS "created_at" FROM gcmb_store."sale_line" WHERE kind = 'order_line';
ALTER VIEW gcmb."order_line" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."order_line" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."bill_line" AS SELECT "bill_line__id" AS "id", "bill_line__bill_id" AS "bill_id", "bill_line__booking_charge_id" AS "booking_charge_id", "bill_line__order_line_id" AS "order_line_id", "bill_line__description" AS "description", "bill_line__quantity" AS "quantity", "bill_line__unit_price" AS "unit_price", "bill_line__amount" AS "amount", "bill_line__created_at" AS "created_at" FROM gcmb_store."sale_line" WHERE kind = 'bill_line';
ALTER VIEW gcmb."bill_line" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."bill_line" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."payment_request" AS SELECT "payment_request__id" AS "id", "payment_request__branch_id" AS "branch_id", "payment_request__booking_id" AS "booking_id", "payment_request__bill_id" AS "bill_id", "payment_request__account_id" AS "account_id", "payment_request__purpose" AS "purpose", "payment_request__reference_code" AS "reference_code", "payment_request__expected_amount" AS "expected_amount", "payment_request__expires_at" AS "expires_at", "payment_request__status" AS "status", "payment_request__created_at" AS "created_at" FROM gcmb_store."customer_money_record" WHERE kind = 'payment_request';
ALTER VIEW gcmb."payment_request" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."payment_request" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."payment" AS SELECT "payment__id" AS "id", "payment__branch_id" AS "branch_id", "payment__booking_id" AS "booking_id", "payment__bill_id" AS "bill_id", "payment__purpose" AS "purpose", "payment__method" AS "method", "payment__amount" AS "amount", "payment__cash_tendered" AS "cash_tendered", "payment__cash_change" AS "cash_change", "payment__request_id" AS "request_id", "payment__bank_transaction_id" AS "bank_transaction_id", "payment__received_at" AS "received_at", "payment__received_by" AS "received_by", "payment__idempotency_key" AS "idempotency_key", "payment__created_at" AS "created_at", "payment__receipt_reference" AS "receipt_reference" FROM gcmb_store."customer_money_record" WHERE kind = 'payment';
ALTER VIEW gcmb."payment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."payment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."checkout_cash_reclassification" AS SELECT "checkout_cash_reclassification__payment_id" AS "payment_id", "checkout_cash_reclassification__reason" AS "reason", "checkout_cash_reclassification__created_at" AS "created_at" FROM gcmb_store."customer_money_record" WHERE kind = 'checkout_cash_reclassification';
ALTER VIEW gcmb."checkout_cash_reclassification" ALTER COLUMN "reason" SET DEFAULT 'Tiền mặt checkout cũ được chuyển về phân bổ tạm bởi V13'::text;
ALTER VIEW gcmb."checkout_cash_reclassification" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."deposit_entry" AS SELECT "deposit_entry__id" AS "id", "deposit_entry__deposit_id" AS "deposit_id", "deposit_entry__kind" AS "kind", "deposit_entry__amount" AS "amount", "deposit_entry__payment_id" AS "payment_id", "deposit_entry__bill_id" AS "bill_id", "deposit_entry__refund_id" AS "refund_id", "deposit_entry__actor_id" AS "actor_id", "deposit_entry__reason" AS "reason", "deposit_entry__idempotency_key" AS "idempotency_key", "deposit_entry__created_at" AS "created_at" FROM gcmb_store."customer_money_record" WHERE kind = 'deposit_entry';
ALTER VIEW gcmb."deposit_entry" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."deposit_entry" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."refund_request" AS SELECT "refund_request__id" AS "id", "refund_request__branch_id" AS "branch_id", "refund_request__booking_id" AS "booking_id", "refund_request__deposit_id" AS "deposit_id", "refund_request__overpayment_transaction_id" AS "overpayment_transaction_id", "refund_request__kind" AS "kind", "refund_request__amount" AS "amount", "refund_request__reason" AS "reason", "refund_request__beneficiary_name" AS "beneficiary_name", "refund_request__bank_name" AS "bank_name", "refund_request__bank_account" AS "bank_account", "refund_request__requested_by" AS "requested_by", "refund_request__status" AS "status", "refund_request__processed_by" AS "processed_by", "refund_request__paid_at" AS "paid_at", "refund_request__external_reference" AS "external_reference", "refund_request__evidence_id" AS "evidence_id", "refund_request__created_at" AS "created_at", "refund_request__checkout_bill_id" AS "checkout_bill_id" FROM gcmb_store."customer_money_record" WHERE kind = 'refund_request';
ALTER VIEW gcmb."refund_request" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."refund_request" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."tax_invoice_read" AS SELECT "tax_invoice_read__booking_id" AS "booking_id", "tax_invoice_read__user_id" AS "user_id", "tax_invoice_read__read_at" AS "read_at" FROM gcmb_store."recipient_event" WHERE kind = 'tax_invoice_read';
ALTER VIEW gcmb."tax_invoice_read" ALTER COLUMN "read_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_recurring_expense_notice" AS SELECT "finance_recurring_expense_notice__id" AS "id", "finance_recurring_expense_notice__period_id" AS "period_id", "finance_recurring_expense_notice__recipient_id" AS "recipient_id", "finance_recurring_expense_notice__reminder_type" AS "reminder_type", "finance_recurring_expense_notice__reminder_date" AS "reminder_date", "finance_recurring_expense_notice__message" AS "message", "finance_recurring_expense_notice__created_at" AS "created_at" FROM gcmb_store."recipient_event" WHERE kind = 'finance_recurring_expense_notice';
ALTER VIEW gcmb."finance_recurring_expense_notice" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_recurring_expense_notice" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."cash_closing_notification" AS SELECT "cash_closing_notification__id" AS "id", "cash_closing_notification__closing_id" AS "closing_id", "cash_closing_notification__report_version" AS "report_version", "cash_closing_notification__recipient_id" AS "recipient_id", "cash_closing_notification__created_at" AS "created_at" FROM gcmb_store."recipient_event" WHERE kind = 'cash_closing_notification';
ALTER VIEW gcmb."cash_closing_notification" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."inventory_item" AS SELECT "inventory_item__id" AS "id", "inventory_item__branch_id" AS "branch_id", "inventory_item__sku" AS "sku", "inventory_item__name" AS "name", "inventory_item__unit_id" AS "unit_id", "inventory_item__tracking_mode" AS "tracking_mode", "inventory_item__active" AS "active", "inventory_item__created_at" AS "created_at", "inventory_item__category" AS "category" FROM gcmb_store."product" WHERE kind = 'inventory_item';
ALTER VIEW gcmb."inventory_item" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."inventory_item" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."inventory_item" ALTER COLUMN "category" SET DEFAULT 'Chưa phân nhóm'::character varying;
CREATE VIEW gcmb."stock_balance" AS SELECT "stock_balance__id" AS "id", "stock_balance__inventory_item_id" AS "inventory_item_id", "stock_balance__quantity" AS "quantity", "stock_balance__minimum_quantity" AS "minimum_quantity", "stock_balance__version" AS "version", "stock_balance__created_at" AS "created_at" FROM gcmb_store."product" WHERE kind = 'stock_balance';
ALTER VIEW gcmb."stock_balance" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."stock_balance" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."menu_item" AS SELECT "menu_item__id" AS "id", "menu_item__branch_id" AS "branch_id", "menu_item__code" AS "code", "menu_item__name" AS "name", "menu_item__category" AS "category", "menu_item__kind" AS "kind", "menu_item__inventory_item_id" AS "inventory_item_id", "menu_item__sale_price" AS "sale_price", "menu_item__active" AS "active", "menu_item__created_at" AS "created_at", "menu_item__deleted_at" AS "deleted_at", "menu_item__deleted_by" AS "deleted_by", "menu_item__description" AS "description", "menu_item__image_object_key" AS "image_object_key", "menu_item__image_original_name" AS "image_original_name", "menu_item__image_mime_type" AS "image_mime_type" FROM gcmb_store."product" WHERE kind = 'menu_item';
ALTER VIEW gcmb."menu_item" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."menu_item" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."fb_order" AS SELECT "fb_order__id" AS "id", "fb_order__branch_id" AS "branch_id", "fb_order__booking_id" AS "booking_id", "fb_order__allocation_id" AS "allocation_id", "fb_order__channel" AS "channel", "fb_order__created_by" AS "created_by", "fb_order__qr_session_id" AS "qr_session_id", "fb_order__status" AS "status", "fb_order__accepted_by" AS "accepted_by", "fb_order__accepted_at" AS "accepted_at", "fb_order__served_at" AS "served_at", "fb_order__idempotency_key" AS "idempotency_key", "fb_order__created_at" AS "created_at", "fb_order__assigned_employee_id" AS "assigned_employee_id" FROM gcmb_store."fb_order" WHERE kind = 'fb_order';
ALTER VIEW gcmb."fb_order" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."fb_order" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."stock_receipt" AS SELECT "stock_receipt__id" AS "id", "stock_receipt__branch_id" AS "branch_id", "stock_receipt__code" AS "code", "stock_receipt__supplier_name" AS "supplier_name", "stock_receipt__supplier_invoice" AS "supplier_invoice", "stock_receipt__expense_id" AS "expense_id", "stock_receipt__received_at" AS "received_at", "stock_receipt__status" AS "status", "stock_receipt__posted_by" AS "posted_by", "stock_receipt__posted_at" AS "posted_at", "stock_receipt__created_at" AS "created_at", "stock_receipt__evidence_object_key" AS "evidence_object_key", "stock_receipt__evidence_original_name" AS "evidence_original_name", "stock_receipt__evidence_mime_type" AS "evidence_mime_type", "stock_receipt__receipt_name" AS "receipt_name" FROM gcmb_store."stock_document" WHERE kind = 'stock_receipt';
ALTER VIEW gcmb."stock_receipt" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."stock_receipt" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."stock_receipt" ALTER COLUMN "receipt_name" SET DEFAULT 'Phiếu nhập kho'::character varying;
CREATE VIEW gcmb."stock_receipt_line" AS SELECT "stock_receipt_line__id" AS "id", "stock_receipt_line__receipt_id" AS "receipt_id", "stock_receipt_line__branch_id" AS "branch_id", "stock_receipt_line__inventory_item_id" AS "inventory_item_id", "stock_receipt_line__quantity" AS "quantity", "stock_receipt_line__unit_cost" AS "unit_cost", "stock_receipt_line__created_at" AS "created_at", "stock_receipt_line__expiry_date" AS "expiry_date" FROM gcmb_store."stock_document" WHERE kind = 'stock_receipt_line';
ALTER VIEW gcmb."stock_receipt_line" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."stock_receipt_line" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."stock_movement" AS SELECT "stock_movement__id" AS "id", "stock_movement__inventory_item_id" AS "inventory_item_id", "stock_movement__kind" AS "kind", "stock_movement__quantity_delta" AS "quantity_delta", "stock_movement__quantity_before" AS "quantity_before", "stock_movement__quantity_after" AS "quantity_after", "stock_movement__unit_cost" AS "unit_cost", "stock_movement__receipt_line_id" AS "receipt_line_id", "stock_movement__order_line_id" AS "order_line_id", "stock_movement__reverses_id" AS "reverses_id", "stock_movement__reason" AS "reason", "stock_movement__actor_id" AS "actor_id", "stock_movement__idempotency_key" AS "idempotency_key", "stock_movement__created_at" AS "created_at", "stock_movement__evidence_object_key" AS "evidence_object_key", "stock_movement__evidence_original_name" AS "evidence_original_name", "stock_movement__evidence_mime_type" AS "evidence_mime_type", "stock_movement__occurred_at" AS "occurred_at" FROM gcmb_store."stock_movement" WHERE kind = 'stock_movement';
ALTER VIEW gcmb."stock_movement" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."stock_movement" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."asset" AS SELECT "asset__id" AS "id", "asset__code" AS "code", "asset__category_id" AS "category_id", "asset__branch_id" AS "branch_id", "asset__room_id" AS "room_id", "asset__location_note" AS "location_note", "asset__name" AS "name", "asset__serial_number" AS "serial_number", "asset__purchase_date" AS "purchase_date", "asset__purchase_value" AS "purchase_value", "asset__expense_id" AS "expense_id", "asset__status" AS "status", "asset__created_at" AS "created_at", "asset__active" AS "active", "asset__warranty_expiry" AS "warranty_expiry", "asset__image_attachment_id" AS "image_attachment_id" FROM gcmb_store."asset" WHERE kind = 'asset';
ALTER VIEW gcmb."asset" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."asset" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."asset" ALTER COLUMN "active" SET DEFAULT true;
CREATE VIEW gcmb."asset_incident" AS SELECT "asset_incident__id" AS "id", "asset_incident__asset_id" AS "asset_id", "asset_incident__branch_id" AS "branch_id", "asset_incident__reported_by" AS "reported_by", "asset_incident__description" AS "description", "asset_incident__evidence_id" AS "evidence_id", "asset_incident__room_unusable" AS "room_unusable", "asset_incident__handling_plan" AS "handling_plan", "asset_incident__assessed_by" AS "assessed_by", "asset_incident__assessed_at" AS "assessed_at", "asset_incident__assessment_note" AS "assessment_note", "asset_incident__replacement_asset_id" AS "replacement_asset_id", "asset_incident__status" AS "status", "asset_incident__created_at" AS "created_at", "asset_incident__severity" AS "severity", "asset_incident__priority" AS "priority", "asset_incident__expected_completion_on" AS "expected_completion_on", "asset_incident__proposed_solution" AS "proposed_solution", "asset_incident__closed_by" AS "closed_by", "asset_incident__closed_at" AS "closed_at", "asset_incident__service_provider" AS "service_provider", "asset_incident__replacement_details" AS "replacement_details", "asset_incident__estimated_cost" AS "estimated_cost", "asset_incident__affected_room_id" AS "affected_room_id" FROM gcmb_store."asset_case" WHERE kind = 'asset_incident';
ALTER VIEW gcmb."asset_incident" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."asset_incident" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."asset_incident" ALTER COLUMN "severity" SET DEFAULT 'MEDIUM'::character varying;
ALTER VIEW gcmb."asset_incident" ALTER COLUMN "priority" SET DEFAULT 'NORMAL'::character varying;
CREATE VIEW gcmb."asset_repair" AS SELECT "asset_repair__id" AS "id", "asset_repair__incident_id" AS "incident_id", "asset_repair__vendor_name" AS "vendor_name", "asset_repair__planned_cost" AS "planned_cost", "asset_repair__actual_cost" AS "actual_cost", "asset_repair__started_at" AS "started_at", "asset_repair__finished_at" AS "finished_at", "asset_repair__outcome" AS "outcome", "asset_repair__verified_by" AS "verified_by", "asset_repair__verified_at" AS "verified_at", "asset_repair__expense_id" AS "expense_id", "asset_repair__evidence_id" AS "evidence_id", "asset_repair__created_at" AS "created_at", "asset_repair__invoice_attachment_id" AS "invoice_attachment_id", "asset_repair__transfer_attachment_id" AS "transfer_attachment_id", "asset_repair__asset_condition" AS "asset_condition" FROM gcmb_store."asset_case" WHERE kind = 'asset_repair';
ALTER VIEW gcmb."asset_repair" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."asset_repair" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."asset_transfer" AS SELECT "asset_transfer__id" AS "id", "asset_transfer__asset_id" AS "asset_id", "asset_transfer__from_branch_id" AS "from_branch_id", "asset_transfer__to_branch_id" AS "to_branch_id", "asset_transfer__to_room_id" AS "to_room_id", "asset_transfer__initiated_by" AS "initiated_by", "asset_transfer__reason" AS "reason", "asset_transfer__handed_over_by" AS "handed_over_by", "asset_transfer__handed_over_at" AS "handed_over_at", "asset_transfer__received_by" AS "received_by", "asset_transfer__received_at" AS "received_at", "asset_transfer__status" AS "status", "asset_transfer__created_at" AS "created_at", "asset_transfer__transfer_date" AS "transfer_date" FROM gcmb_store."asset_case" WHERE kind = 'asset_transfer';
ALTER VIEW gcmb."asset_transfer" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."asset_transfer" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."shift_template" AS SELECT "shift_template__id" AS "id", "shift_template__code" AS "code", "shift_template__start_minute" AS "start_minute", "shift_template__end_minute" AS "end_minute", "shift_template__created_at" AS "created_at" FROM gcmb_store."shift_record" WHERE kind = 'shift_template';
ALTER VIEW gcmb."shift_template" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."shift_template" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."scheduled_shift" AS SELECT "scheduled_shift__id" AS "id", "scheduled_shift__branch_id" AS "branch_id", "scheduled_shift__template_id" AS "template_id", "scheduled_shift__work_date" AS "work_date", "scheduled_shift__starts_at" AS "starts_at", "scheduled_shift__ends_at" AS "ends_at", "scheduled_shift__capacity" AS "capacity", "scheduled_shift__status" AS "status", "scheduled_shift__created_by" AS "created_by", "scheduled_shift__created_at" AS "created_at", "scheduled_shift__version" AS "version" FROM gcmb_store."shift_record" WHERE kind = 'scheduled_shift';
ALTER VIEW gcmb."scheduled_shift" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."scheduled_shift" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."scheduled_shift" ALTER COLUMN "version" SET DEFAULT 0;
CREATE VIEW gcmb."shift_assignment" AS SELECT "shift_assignment__id" AS "id", "shift_assignment__shift_id" AS "shift_id", "shift_assignment__employee_id" AS "employee_id", "shift_assignment__source" AS "source", "shift_assignment__status" AS "status", "shift_assignment__assigned_by" AS "assigned_by", "shift_assignment__cancelled_at" AS "cancelled_at", "shift_assignment__reason" AS "reason", "shift_assignment__created_at" AS "created_at" FROM gcmb_store."shift_record" WHERE kind = 'shift_assignment';
ALTER VIEW gcmb."shift_assignment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."shift_assignment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."attendance" AS SELECT "attendance__id" AS "id", "attendance__assignment_id" AS "assignment_id", "attendance__period_id" AS "period_id", "attendance__actual_in" AS "actual_in", "attendance__actual_out" AS "actual_out", "attendance__break_minutes" AS "break_minutes", "attendance__worked_minutes" AS "worked_minutes", "attendance__exception_note" AS "exception_note", "attendance__recorded_by" AS "recorded_by", "attendance__created_at" AS "created_at", "attendance__status" AS "status", "attendance__version" AS "version" FROM gcmb_store."shift_record" WHERE kind = 'attendance';
ALTER VIEW gcmb."attendance" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."attendance" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."attendance" ALTER COLUMN "status" SET DEFAULT 'WORKED'::character varying;
ALTER VIEW gcmb."attendance" ALTER COLUMN "version" SET DEFAULT 1;
CREATE VIEW gcmb."attendance_issue" AS SELECT "attendance_issue__id" AS "id", "attendance_issue__attendance_id" AS "attendance_id", "attendance_issue__reported_by" AS "reported_by", "attendance_issue__description" AS "description", "attendance_issue__status" AS "status", "attendance_issue__resolved_by" AS "resolved_by", "attendance_issue__resolved_at" AS "resolved_at", "attendance_issue__resolution" AS "resolution", "attendance_issue__created_at" AS "created_at" FROM gcmb_store."shift_record" WHERE kind = 'attendance_issue';
ALTER VIEW gcmb."attendance_issue" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."attendance_issue" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."attendance_period" AS SELECT "attendance_period__id" AS "id", "attendance_period__branch_id" AS "branch_id", "attendance_period__month" AS "month", "attendance_period__status" AS "status", "attendance_period__closed_by" AS "closed_by", "attendance_period__closed_at" AS "closed_at", "attendance_period__created_at" AS "created_at", "attendance_period__version" AS "version" FROM gcmb_store."period_control" WHERE kind = 'attendance_period';
ALTER VIEW gcmb."attendance_period" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."attendance_period" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."attendance_period" ALTER COLUMN "version" SET DEFAULT 0;
CREATE VIEW gcmb."employee_attendance_closing" AS SELECT "employee_attendance_closing__period_id" AS "period_id", "employee_attendance_closing__employee_id" AS "employee_id", "employee_attendance_closing__closed_by" AS "closed_by", "employee_attendance_closing__closed_at" AS "closed_at", "employee_attendance_closing__source_snapshot" AS "source_snapshot" FROM gcmb_store."period_control" WHERE kind = 'employee_attendance_closing';
ALTER VIEW gcmb."employee_attendance_closing" ALTER COLUMN "closed_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."payroll_period" AS SELECT "payroll_period__id" AS "id", "payroll_period__month" AS "month", "payroll_period__status" AS "status", "payroll_period__confirmed_by" AS "confirmed_by", "payroll_period__confirmed_at" AS "confirmed_at", "payroll_period__created_at" AS "created_at", "payroll_period__version" AS "version" FROM gcmb_store."period_control" WHERE kind = 'payroll_period';
ALTER VIEW gcmb."payroll_period" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."payroll_period" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."payroll_period" ALTER COLUMN "version" SET DEFAULT 0;
CREATE VIEW gcmb."financial_period" AS SELECT "financial_period__id" AS "id", "financial_period__month" AS "month", "financial_period__status" AS "status", "financial_period__closed_by" AS "closed_by", "financial_period__closed_at" AS "closed_at", "financial_period__created_at" AS "created_at", "financial_period__close_note" AS "close_note" FROM gcmb_store."period_control" WHERE kind = 'financial_period';
ALTER VIEW gcmb."financial_period" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."financial_period" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."financial_period" ALTER COLUMN "close_note" SET DEFAULT ''::character varying;
CREATE VIEW gcmb."employee_pay_rate" AS SELECT "employee_pay_rate__id" AS "id", "employee_pay_rate__employee_id" AS "employee_id", "employee_pay_rate__valid_from" AS "valid_from", "employee_pay_rate__valid_to" AS "valid_to", "employee_pay_rate__hourly_rate" AS "hourly_rate", "employee_pay_rate__changed_by" AS "changed_by", "employee_pay_rate__reason" AS "reason", "employee_pay_rate__created_at" AS "created_at" FROM gcmb_store."effective_rule" WHERE kind = 'employee_pay_rate';
ALTER VIEW gcmb."employee_pay_rate" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."employee_pay_rate" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."branch_employee_pay_rate" AS SELECT "branch_employee_pay_rate__branch_id" AS "branch_id", "branch_employee_pay_rate__employee_id" AS "employee_id", "branch_employee_pay_rate__effective_from" AS "effective_from", "branch_employee_pay_rate__hourly_rate" AS "hourly_rate" FROM gcmb_store."effective_rule" WHERE kind = 'branch_employee_pay_rate';
CREATE VIEW gcmb."payroll_setting" AS SELECT "payroll_setting__effective_from" AS "effective_from", "payroll_setting__normal_multiplier" AS "normal_multiplier", "payroll_setting__rest_multiplier" AS "rest_multiplier", "payroll_setting__holiday_multiplier" AS "holiday_multiplier", "payroll_setting__night_rate" AS "night_rate", "payroll_setting__changed_by" AS "changed_by", "payroll_setting__created_at" AS "created_at" FROM gcmb_store."effective_rule" WHERE kind = 'payroll_setting';
ALTER VIEW gcmb."payroll_setting" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."operating_policy" AS SELECT "operating_policy__id" AS "id", "operating_policy__policy_key" AS "policy_key", "operating_policy__amount" AS "amount", "operating_policy__effective_from" AS "effective_from", "operating_policy__changed_by" AS "changed_by", "operating_policy__changed_at" AS "changed_at", "operating_policy__reason" AS "reason", "operating_policy__threshold_hours" AS "threshold_hours" FROM gcmb_store."effective_rule" WHERE kind = 'operating_policy';
ALTER VIEW gcmb."operating_policy" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."operating_policy" ALTER COLUMN "changed_at" SET DEFAULT clock_timestamp();
CREATE VIEW gcmb."payroll_calendar_year" AS SELECT "payroll_calendar_year__year" AS "year", "payroll_calendar_year__confirmed_by" AS "confirmed_by", "payroll_calendar_year__confirmed_at" AS "confirmed_at" FROM gcmb_store."effective_rule" WHERE kind = 'payroll_calendar_year';
ALTER VIEW gcmb."payroll_calendar_year" ALTER COLUMN "confirmed_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."payroll_calendar" AS SELECT "payroll_calendar__work_date" AS "work_date", "payroll_calendar__day_kind" AS "day_kind", "payroll_calendar__description" AS "description", "payroll_calendar__changed_by" AS "changed_by" FROM gcmb_store."effective_rule" WHERE kind = 'payroll_calendar';
CREATE VIEW gcmb."branch_payroll_submission" AS SELECT "branch_payroll_submission__period_id" AS "period_id", "branch_payroll_submission__employee_id" AS "employee_id", "branch_payroll_submission__branch_id" AS "branch_id", "branch_payroll_submission__minutes" AS "minutes", "branch_payroll_submission__wage" AS "wage", "branch_payroll_submission__bonus" AS "bonus", "branch_payroll_submission__penalty" AS "penalty", "branch_payroll_submission__reason" AS "reason", "branch_payroll_submission__source_snapshot" AS "source_snapshot", "branch_payroll_submission__submitted_by" AS "submitted_by", "branch_payroll_submission__submitted_at" AS "submitted_at" FROM gcmb_store."payroll_calculation" WHERE kind = 'branch_payroll_submission';
ALTER VIEW gcmb."branch_payroll_submission" ALTER COLUMN "submitted_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."payroll_entry" AS SELECT "payroll_entry__id" AS "id", "payroll_entry__period_id" AS "period_id", "payroll_entry__employee_id" AS "employee_id", "payroll_entry__gross_amount" AS "gross_amount", "payroll_entry__deduction_amount" AS "deduction_amount", "payroll_entry__net_amount" AS "net_amount", "payroll_entry__bank_name_snapshot" AS "bank_name_snapshot", "payroll_entry__bank_account_snapshot" AS "bank_account_snapshot", "payroll_entry__bank_holder_snapshot" AS "bank_holder_snapshot", "payroll_entry__created_at" AS "created_at", "payroll_entry__submitted_branch_id" AS "submitted_branch_id" FROM gcmb_store."payroll_calculation" WHERE kind = 'payroll_entry';
ALTER VIEW gcmb."payroll_entry" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."payroll_entry" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."payroll_component" AS SELECT "payroll_component__id" AS "id", "payroll_component__payroll_entry_id" AS "payroll_entry_id", "payroll_component__branch_id" AS "branch_id", "payroll_component__attendance_id" AS "attendance_id", "payroll_component__pay_rate_id" AS "pay_rate_id", "payroll_component__kind" AS "kind", "payroll_component__minutes" AS "minutes", "payroll_component__hourly_rate_snapshot" AS "hourly_rate_snapshot", "payroll_component__multiplier" AS "multiplier", "payroll_component__amount" AS "amount", "payroll_component__calculation_snapshot" AS "calculation_snapshot", "payroll_component__reason" AS "reason", "payroll_component__created_at" AS "created_at" FROM gcmb_store."payroll_calculation" WHERE kind = 'payroll_component';
ALTER VIEW gcmb."payroll_component" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."payroll_component" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."salary_advance" AS SELECT "salary_advance__id" AS "id", "salary_advance__employee_id" AS "employee_id", "salary_advance__period_id" AS "period_id", "salary_advance__branch_id" AS "branch_id", "salary_advance__amount" AS "amount", "salary_advance__status" AS "status", "salary_advance__paid_at" AS "paid_at", "salary_advance__processed_by" AS "processed_by", "salary_advance__external_reference" AS "external_reference", "salary_advance__idempotency_key" AS "idempotency_key", "salary_advance__created_at" AS "created_at" FROM gcmb_store."payroll_disbursement" WHERE kind = 'salary_advance';
ALTER VIEW gcmb."salary_advance" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."salary_advance" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."advance_application" AS SELECT "advance_application__id" AS "id", "advance_application__advance_id" AS "advance_id", "advance_application__payroll_entry_id" AS "payroll_entry_id", "advance_application__amount" AS "amount", "advance_application__created_at" AS "created_at" FROM gcmb_store."payroll_disbursement" WHERE kind = 'advance_application';
ALTER VIEW gcmb."advance_application" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."advance_application" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."salary_payment" AS SELECT "salary_payment__id" AS "id", "salary_payment__payroll_entry_id" AS "payroll_entry_id", "salary_payment__amount" AS "amount", "salary_payment__status" AS "status", "salary_payment__paid_at" AS "paid_at", "salary_payment__external_reference" AS "external_reference", "salary_payment__failure_reason" AS "failure_reason", "salary_payment__processed_by" AS "processed_by", "salary_payment__idempotency_key" AS "idempotency_key", "salary_payment__created_at" AS "created_at", "salary_payment__batch_id" AS "batch_id" FROM gcmb_store."payroll_disbursement" WHERE kind = 'salary_payment';
ALTER VIEW gcmb."salary_payment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."salary_payment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."salary_payment_evidence" AS SELECT "salary_payment_evidence__payment_id" AS "payment_id", "salary_payment_evidence__object_key" AS "object_key", "salary_payment_evidence__original_name" AS "original_name", "salary_payment_evidence__mime_type" AS "mime_type", "salary_payment_evidence__byte_size" AS "byte_size", "salary_payment_evidence__sha256" AS "sha256", "salary_payment_evidence__created_at" AS "created_at" FROM gcmb_store."payroll_disbursement" WHERE kind = 'salary_payment_evidence';
ALTER VIEW gcmb."salary_payment_evidence" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."salary_payment_batch" AS SELECT "salary_payment_batch__id" AS "id", "salary_payment_batch__payroll_period_id" AS "payroll_period_id", "salary_payment_batch__branch_id" AS "branch_id", "salary_payment_batch__payment_date" AS "payment_date", "salary_payment_batch__bank_name" AS "bank_name", "salary_payment_batch__external_reference" AS "external_reference", "salary_payment_batch__created_by" AS "created_by", "salary_payment_batch__created_at" AS "created_at" FROM gcmb_store."payroll_disbursement" WHERE kind = 'salary_payment_batch';
ALTER VIEW gcmb."salary_payment_batch" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."salary_payment_batch_evidence" AS SELECT "salary_payment_batch_evidence__batch_id" AS "batch_id", "salary_payment_batch_evidence__object_key" AS "object_key", "salary_payment_batch_evidence__original_name" AS "original_name", "salary_payment_batch_evidence__mime_type" AS "mime_type", "salary_payment_batch_evidence__byte_size" AS "byte_size", "salary_payment_batch_evidence__sha256" AS "sha256", "salary_payment_batch_evidence__created_at" AS "created_at" FROM gcmb_store."payroll_disbursement" WHERE kind = 'salary_payment_batch_evidence';
ALTER VIEW gcmb."salary_payment_batch_evidence" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."financial_account" AS SELECT "financial_account__id" AS "id", "financial_account__code" AS "code", "financial_account__name" AS "name", "financial_account__kind" AS "kind", "financial_account__branch_id" AS "branch_id", "financial_account__bank_name" AS "bank_name", "financial_account__bank_account_number" AS "bank_account_number", "financial_account__account_holder" AS "account_holder", "financial_account__active" AS "active", "financial_account__created_at" AS "created_at" FROM gcmb_store."financial_account" WHERE kind = 'financial_account';
ALTER VIEW gcmb."financial_account" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."financial_account" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."bank_transaction" AS SELECT "bank_transaction__id" AS "id", "bank_transaction__account_id" AS "account_id", "bank_transaction__provider" AS "provider", "bank_transaction__external_id" AS "external_id", "bank_transaction__direction" AS "direction", "bank_transaction__amount" AS "amount", "bank_transaction__transfer_content" AS "transfer_content", "bank_transaction__occurred_at" AS "occurred_at", "bank_transaction__match_status" AS "match_status", "bank_transaction__raw_payload" AS "raw_payload", "bank_transaction__created_at" AS "created_at", "bank_transaction__exception_reason" AS "exception_reason", "bank_transaction__resolution_status" AS "resolution_status", "bank_transaction__resolved_at" AS "resolved_at", "bank_transaction__resolved_by" AS "resolved_by", "bank_transaction__resolution_note" AS "resolution_note" FROM gcmb_store."bank_transaction" WHERE kind = 'bank_transaction';
ALTER VIEW gcmb."bank_transaction" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."bank_transaction" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."bank_transaction" ALTER COLUMN "resolution_status" SET DEFAULT 'UNRESOLVED'::character varying;
CREATE VIEW gcmb."daily_cash_closing" AS SELECT "daily_cash_closing__id" AS "id", "daily_cash_closing__branch_id" AS "branch_id", "daily_cash_closing__account_id" AS "account_id", "daily_cash_closing__business_date" AS "business_date", "daily_cash_closing__opening_amount" AS "opening_amount", "daily_cash_closing__cash_in" AS "cash_in", "daily_cash_closing__cash_out" AS "cash_out", "daily_cash_closing__expected_closing" AS "expected_closing", "daily_cash_closing__actual_closing" AS "actual_closing", "daily_cash_closing__variance" AS "variance", "daily_cash_closing__explanation" AS "explanation", "daily_cash_closing__status" AS "status", "daily_cash_closing__submitted_by" AS "submitted_by", "daily_cash_closing__submitted_at" AS "submitted_at", "daily_cash_closing__created_at" AS "created_at", "daily_cash_closing__source_snapshot" AS "source_snapshot" FROM gcmb_store."cash_closing_record" WHERE kind = 'daily_cash_closing';
ALTER VIEW gcmb."daily_cash_closing" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."daily_cash_closing" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."daily_cash_closing" ALTER COLUMN "source_snapshot" SET DEFAULT '[]'::jsonb;
CREATE VIEW gcmb."cash_closing_report" AS SELECT "cash_closing_report__closing_id" AS "closing_id", "cash_closing_report__revision" AS "revision", "cash_closing_report__state" AS "state" FROM gcmb_store."cash_closing_record" WHERE kind = 'cash_closing_report';
CREATE VIEW gcmb."cash_closing_report_revision" AS SELECT "cash_closing_report_revision__closing_id" AS "closing_id", "cash_closing_report_revision__revision" AS "revision", "cash_closing_report_revision__payload" AS "payload", "cash_closing_report_revision__submitted_by" AS "submitted_by", "cash_closing_report_revision__submitted_at" AS "submitted_at" FROM gcmb_store."cash_closing_record" WHERE kind = 'cash_closing_report_revision';
ALTER VIEW gcmb."cash_closing_report_revision" ALTER COLUMN "submitted_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."cash_reconciliation" AS SELECT "cash_reconciliation__id" AS "id", "cash_reconciliation__closing_id" AS "closing_id", "cash_reconciliation__reviewed_by" AS "reviewed_by", "cash_reconciliation__decision" AS "decision", "cash_reconciliation__note" AS "note", "cash_reconciliation__created_at" AS "created_at" FROM gcmb_store."cash_closing_record" WHERE kind = 'cash_reconciliation';
ALTER VIEW gcmb."cash_reconciliation" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."cash_reconciliation" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."cash_closing_handover" AS SELECT "cash_closing_handover__closing_id" AS "closing_id", "cash_closing_handover__account_id" AS "account_id", "cash_closing_handover__requested_by" AS "requested_by", "cash_closing_handover__requested_at" AS "requested_at", "cash_closing_handover__received_by" AS "received_by", "cash_closing_handover__received_at" AS "received_at" FROM gcmb_store."cash_closing_record" WHERE kind = 'cash_closing_handover';
ALTER VIEW gcmb."cash_closing_handover" ALTER COLUMN "requested_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."cash_closing_evidence" AS SELECT "cash_closing_evidence__closing_id" AS "closing_id", "cash_closing_evidence__original_name" AS "original_name", "cash_closing_evidence__mime_type" AS "mime_type", "cash_closing_evidence__object_key" AS "object_key" FROM gcmb_store."cash_closing_record" WHERE kind = 'cash_closing_evidence';
CREATE VIEW gcmb."cash_closing_revision_evidence" AS SELECT "cash_closing_revision_evidence__closing_id" AS "closing_id", "cash_closing_revision_evidence__revision" AS "revision", "cash_closing_revision_evidence__original_name" AS "original_name", "cash_closing_revision_evidence__mime_type" AS "mime_type", "cash_closing_revision_evidence__object_key" AS "object_key" FROM gcmb_store."cash_closing_record" WHERE kind = 'cash_closing_revision_evidence';
CREATE VIEW gcmb."cash_drawer_funding" AS SELECT "cash_drawer_funding__id" AS "id", "cash_drawer_funding__code" AS "code", "cash_drawer_funding__branch_id" AS "branch_id", "cash_drawer_funding__account_id" AS "account_id", "cash_drawer_funding__amount" AS "amount", "cash_drawer_funding__reason" AS "reason", "cash_drawer_funding__status" AS "status", "cash_drawer_funding__requested_by" AS "requested_by", "cash_drawer_funding__requested_at" AS "requested_at", "cash_drawer_funding__idempotency_key" AS "idempotency_key", "cash_drawer_funding__processed_by" AS "processed_by", "cash_drawer_funding__processed_at" AS "processed_at", "cash_drawer_funding__payment_reference" AS "payment_reference", "cash_drawer_funding__resolution_note" AS "resolution_note", "cash_drawer_funding__recipient_name" AS "recipient_name", "cash_drawer_funding__recipient_bank_name" AS "recipient_bank_name", "cash_drawer_funding__recipient_bank_account" AS "recipient_bank_account", "cash_drawer_funding__recipient_bank_holder" AS "recipient_bank_holder", "cash_drawer_funding__evidence_original_name" AS "evidence_original_name", "cash_drawer_funding__evidence_mime_type" AS "evidence_mime_type", "cash_drawer_funding__evidence_object_key" AS "evidence_object_key" FROM gcmb_store."drawer_operation" WHERE kind = 'cash_drawer_funding';
ALTER VIEW gcmb."cash_drawer_funding" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."cash_drawer_funding" ALTER COLUMN "status" SET DEFAULT 'REQUESTED'::character varying;
ALTER VIEW gcmb."cash_drawer_funding" ALTER COLUMN "requested_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."cash_drawer_funding" ALTER COLUMN "payment_reference" SET DEFAULT ''::character varying;
ALTER VIEW gcmb."cash_drawer_funding" ALTER COLUMN "resolution_note" SET DEFAULT ''::text;
CREATE VIEW gcmb."cash_drawer_remittance" AS SELECT "cash_drawer_remittance__id" AS "id", "cash_drawer_remittance__account_id" AS "account_id", "cash_drawer_remittance__branch_id" AS "branch_id", "cash_drawer_remittance__occurred_at" AS "occurred_at", "cash_drawer_remittance__amount" AS "amount", "cash_drawer_remittance__reason" AS "reason", "cash_drawer_remittance__reference" AS "reference", "cash_drawer_remittance__recorded_by" AS "recorded_by", "cash_drawer_remittance__idempotency_key" AS "idempotency_key", "cash_drawer_remittance__created_at" AS "created_at", "cash_drawer_remittance__balance_before" AS "balance_before", "cash_drawer_remittance__full_sweep" AS "full_sweep", "cash_drawer_remittance__source_business_date" AS "source_business_date" FROM gcmb_store."drawer_operation" WHERE kind = 'cash_drawer_remittance';
ALTER VIEW gcmb."cash_drawer_remittance" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."cash_drawer_remittance" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."cash_drawer_remittance" ALTER COLUMN "full_sweep" SET DEFAULT false;
CREATE VIEW gcmb."shift_cash_dispatch" AS SELECT "shift_cash_dispatch__id" AS "id", "shift_cash_dispatch__branch_id" AS "branch_id", "shift_cash_dispatch__business_date" AS "business_date", "shift_cash_dispatch__shift_number" AS "shift_number", "shift_cash_dispatch__expected_amount" AS "expected_amount", "shift_cash_dispatch__actual_amount" AS "actual_amount", "shift_cash_dispatch__variance" AS "variance", "shift_cash_dispatch__source_revision" AS "source_revision", "shift_cash_dispatch__source_snapshot" AS "source_snapshot", "shift_cash_dispatch__note" AS "note", "shift_cash_dispatch__status" AS "status", "shift_cash_dispatch__handed_by" AS "handed_by", "shift_cash_dispatch__handed_at" AS "handed_at", "shift_cash_dispatch__resolved_by" AS "resolved_by", "shift_cash_dispatch__resolved_at" AS "resolved_at", "shift_cash_dispatch__resolution" AS "resolution" FROM gcmb_store."drawer_operation" WHERE kind = 'shift_cash_dispatch';
ALTER VIEW gcmb."shift_cash_dispatch" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."shift_cash_dispatch" ALTER COLUMN "note" SET DEFAULT ''::text;
ALTER VIEW gcmb."shift_cash_dispatch" ALTER COLUMN "handed_at" SET DEFAULT clock_timestamp();
ALTER VIEW gcmb."shift_cash_dispatch" ALTER COLUMN "resolution" SET DEFAULT ''::text;
CREATE VIEW gcmb."shift_cash_handover" AS SELECT "shift_cash_handover__id" AS "id", "shift_cash_handover__branch_id" AS "branch_id", "shift_cash_handover__business_date" AS "business_date", "shift_cash_handover__shift_number" AS "shift_number", "shift_cash_handover__expected_amount" AS "expected_amount", "shift_cash_handover__actual_amount" AS "actual_amount", "shift_cash_handover__variance" AS "variance", "shift_cash_handover__source_revision" AS "source_revision", "shift_cash_handover__source_snapshot" AS "source_snapshot", "shift_cash_handover__note" AS "note", "shift_cash_handover__status" AS "status", "shift_cash_handover__received_by" AS "received_by", "shift_cash_handover__received_at" AS "received_at", "shift_cash_handover__resolved_by" AS "resolved_by", "shift_cash_handover__resolved_at" AS "resolved_at", "shift_cash_handover__resolution" AS "resolution" FROM gcmb_store."drawer_operation" WHERE kind = 'shift_cash_handover';
ALTER VIEW gcmb."shift_cash_handover" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."shift_cash_handover" ALTER COLUMN "note" SET DEFAULT ''::text;
ALTER VIEW gcmb."shift_cash_handover" ALTER COLUMN "received_at" SET DEFAULT clock_timestamp();
ALTER VIEW gcmb."shift_cash_handover" ALTER COLUMN "resolution" SET DEFAULT ''::text;
CREATE VIEW gcmb."fund_transfer" AS SELECT "fund_transfer__id" AS "id", "fund_transfer__from_account_id" AS "from_account_id", "fund_transfer__to_account_id" AS "to_account_id", "fund_transfer__kind" AS "kind", "fund_transfer__amount" AS "amount", "fund_transfer__status" AS "status", "fund_transfer__occurred_at" AS "occurred_at", "fund_transfer__external_reference" AS "external_reference", "fund_transfer__processed_by" AS "processed_by", "fund_transfer__idempotency_key" AS "idempotency_key", "fund_transfer__created_at" AS "created_at" FROM gcmb_store."fund_transfer_record" WHERE kind = 'fund_transfer';
ALTER VIEW gcmb."fund_transfer" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."fund_transfer" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_fund_transfer" AS SELECT "finance_fund_transfer__id" AS "id", "finance_fund_transfer__code" AS "code", "finance_fund_transfer__amount" AS "amount", "finance_fund_transfer__sent_on" AS "sent_on", "finance_fund_transfer__transfer_reference" AS "transfer_reference", "finance_fund_transfer__sent_by" AS "sent_by", "finance_fund_transfer__sent_at" AS "sent_at", "finance_fund_transfer__received_by" AS "received_by", "finance_fund_transfer__received_at" AS "received_at", "finance_fund_transfer__status" AS "status" FROM gcmb_store."fund_transfer_record" WHERE kind = 'finance_fund_transfer';
ALTER VIEW gcmb."finance_fund_transfer" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_fund_transfer" ALTER COLUMN "sent_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."expense" AS SELECT "expense__id" AS "id", "expense__branch_id" AS "branch_id", "expense__code" AS "code", "expense__category_id" AS "category_id", "expense__class_snapshot" AS "class_snapshot", "expense__kind" AS "kind", "expense__payment_source" AS "payment_source", "expense__personal_payer_id" AS "personal_payer_id", "expense__requested_by" AS "requested_by", "expense__recipient_name" AS "recipient_name", "expense__recipient_bank" AS "recipient_bank", "expense__recipient_account" AS "recipient_account", "expense__reason" AS "reason", "expense__amount" AS "amount", "expense__approved_amount" AS "approved_amount", "expense__recognized_on" AS "recognized_on", "expense__approval_threshold_snapshot" AS "approval_threshold_snapshot", "expense__status" AS "status", "expense__created_at" AS "created_at" FROM gcmb_store."expense_record" WHERE kind = 'expense';
ALTER VIEW gcmb."expense" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."expense" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_expense_request" AS SELECT "finance_expense_request__id" AS "id", "finance_expense_request__code" AS "code", "finance_expense_request__kind" AS "kind", "finance_expense_request__branch_id" AS "branch_id", "finance_expense_request__category_id" AS "category_id", "finance_expense_request__amount" AS "amount", "finance_expense_request__expense_on" AS "expense_on", "finance_expense_request__description" AS "description", "finance_expense_request__beneficiary_name" AS "beneficiary_name", "finance_expense_request__bank_account" AS "bank_account", "finance_expense_request__bank_name" AS "bank_name", "finance_expense_request__requested_by" AS "requested_by", "finance_expense_request__requested_at" AS "requested_at", "finance_expense_request__status" AS "status", "finance_expense_request__accountant_reviewed_by" AS "accountant_reviewed_by", "finance_expense_request__accountant_reviewed_at" AS "accountant_reviewed_at", "finance_expense_request__head_office_reviewed_by" AS "head_office_reviewed_by", "finance_expense_request__head_office_reviewed_at" AS "head_office_reviewed_at", "finance_expense_request__paid_by" AS "paid_by", "finance_expense_request__paid_at" AS "paid_at", "finance_expense_request__paid_reference" AS "paid_reference", "finance_expense_request__category_type" AS "category_type", "finance_expense_request__recognition_mode" AS "recognition_mode", "finance_expense_request__allocation_months" AS "allocation_months", "finance_expense_request__allocation_start" AS "allocation_start", "finance_expense_request__origin" AS "origin", "finance_expense_request__idempotency_key" AS "idempotency_key", "finance_expense_request__payment_method" AS "payment_method", "finance_expense_request__paid_payment_method" AS "paid_payment_method", "finance_expense_request__approval_threshold_amount" AS "approval_threshold_amount" FROM gcmb_store."expense_record" WHERE kind = 'finance_expense_request';
ALTER VIEW gcmb."finance_expense_request" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_expense_request" ALTER COLUMN "requested_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."finance_expense_request" ALTER COLUMN "category_type" SET DEFAULT 'OPEX'::character varying;
ALTER VIEW gcmb."finance_expense_request" ALTER COLUMN "recognition_mode" SET DEFAULT 'IMMEDIATE'::character varying;
ALTER VIEW gcmb."finance_expense_request" ALTER COLUMN "origin" SET DEFAULT 'BRANCH_MANAGER'::character varying;
CREATE VIEW gcmb."finance_recurring_expense" AS SELECT "finance_recurring_expense__id" AS "id", "finance_recurring_expense__branch_id" AS "branch_id", "finance_recurring_expense__category_id" AS "category_id", "finance_recurring_expense__beneficiary_name" AS "beneficiary_name", "finance_recurring_expense__bank_account" AS "bank_account", "finance_recurring_expense__bank_name" AS "bank_name", "finance_recurring_expense__due_day" AS "due_day", "finance_recurring_expense__monthly_amount" AS "monthly_amount", "finance_recurring_expense__expected_amount" AS "expected_amount", "finance_recurring_expense__expense_belongs_to" AS "expense_belongs_to", "finance_recurring_expense__start_month" AS "start_month", "finance_recurring_expense__end_month" AS "end_month", "finance_recurring_expense__reminder_days" AS "reminder_days", "finance_recurring_expense__status" AS "status", "finance_recurring_expense__created_by" AS "created_by", "finance_recurring_expense__updated_by" AS "updated_by", "finance_recurring_expense__created_at" AS "created_at", "finance_recurring_expense__updated_at" AS "updated_at", "finance_recurring_expense__terminated_at" AS "terminated_at" FROM gcmb_store."expense_record" WHERE kind = 'finance_recurring_expense';
ALTER VIEW gcmb."finance_recurring_expense" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_recurring_expense" ALTER COLUMN "reminder_days" SET DEFAULT 3;
ALTER VIEW gcmb."finance_recurring_expense" ALTER COLUMN "status" SET DEFAULT 'ACTIVE'::character varying;
ALTER VIEW gcmb."finance_recurring_expense" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."finance_recurring_expense" ALTER COLUMN "updated_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_recurring_expense_period" AS SELECT "finance_recurring_expense_period__id" AS "id", "finance_recurring_expense_period__recurring_id" AS "recurring_id", "finance_recurring_expense_period__period_month" AS "period_month", "finance_recurring_expense_period__due_date" AS "due_date", "finance_recurring_expense_period__branch_id" AS "branch_id", "finance_recurring_expense_period__category_id" AS "category_id", "finance_recurring_expense_period__beneficiary_name" AS "beneficiary_name", "finance_recurring_expense_period__bank_account" AS "bank_account", "finance_recurring_expense_period__bank_name" AS "bank_name", "finance_recurring_expense_period__amount" AS "amount", "finance_recurring_expense_period__default_amount" AS "default_amount", "finance_recurring_expense_period__expected_amount" AS "expected_amount", "finance_recurring_expense_period__reminder_days" AS "reminder_days", "finance_recurring_expense_period__status" AS "status", "finance_recurring_expense_period__request_id" AS "request_id", "finance_recurring_expense_period__skip_reason" AS "skip_reason", "finance_recurring_expense_period__created_at" AS "created_at", "finance_recurring_expense_period__updated_at" AS "updated_at" FROM gcmb_store."expense_record" WHERE kind = 'finance_recurring_expense_period';
ALTER VIEW gcmb."finance_recurring_expense_period" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_recurring_expense_period" ALTER COLUMN "status" SET DEFAULT 'PENDING'::character varying;
ALTER VIEW gcmb."finance_recurring_expense_period" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
ALTER VIEW gcmb."finance_recurring_expense_period" ALTER COLUMN "updated_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."expense_line" AS SELECT "expense_line__id" AS "id", "expense_line__expense_id" AS "expense_id", "expense_line__description" AS "description", "expense_line__quantity" AS "quantity", "expense_line__unit_price" AS "unit_price", "expense_line__amount" AS "amount", "expense_line__created_at" AS "created_at" FROM gcmb_store."expense_detail" WHERE kind = 'expense_line';
ALTER VIEW gcmb."expense_line" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."expense_line" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."expense_approval" AS SELECT "expense_approval__id" AS "id", "expense_approval__expense_id" AS "expense_id", "expense_approval__actor_id" AS "actor_id", "expense_approval__role_snapshot" AS "role_snapshot", "expense_approval__decision" AS "decision", "expense_approval__approved_amount" AS "approved_amount", "expense_approval__note" AS "note", "expense_approval__created_at" AS "created_at" FROM gcmb_store."expense_detail" WHERE kind = 'expense_approval';
ALTER VIEW gcmb."expense_approval" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."expense_approval" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."expense_payment" AS SELECT "expense_payment__id" AS "id", "expense_payment__expense_id" AS "expense_id", "expense_payment__account_id" AS "account_id", "expense_payment__amount" AS "amount", "expense_payment__status" AS "status", "expense_payment__external_reference" AS "external_reference", "expense_payment__paid_at" AS "paid_at", "expense_payment__processed_by" AS "processed_by", "expense_payment__idempotency_key" AS "idempotency_key", "expense_payment__created_at" AS "created_at" FROM gcmb_store."expense_detail" WHERE kind = 'expense_payment';
ALTER VIEW gcmb."expense_payment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."expense_payment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_expense_allocation" AS SELECT "finance_expense_allocation__id" AS "id", "finance_expense_allocation__request_id" AS "request_id", "finance_expense_allocation__branch_id" AS "branch_id", "finance_expense_allocation__category_id" AS "category_id", "finance_expense_allocation__period_month" AS "period_month", "finance_expense_allocation__seq" AS "seq", "finance_expense_allocation__amount" AS "amount", "finance_expense_allocation__status" AS "status", "finance_expense_allocation__created_at" AS "created_at" FROM gcmb_store."expense_detail" WHERE kind = 'finance_expense_allocation';
ALTER VIEW gcmb."finance_expense_allocation" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."finance_expense_allocation" ALTER COLUMN "status" SET DEFAULT 'SCHEDULED'::character varying;
ALTER VIEW gcmb."finance_expense_allocation" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."finance_request_stock_receipt" AS SELECT "finance_request_stock_receipt__request_id" AS "request_id", "finance_request_stock_receipt__receipt_id" AS "receipt_id", "finance_request_stock_receipt__amount" AS "amount", "finance_request_stock_receipt__active" AS "active" FROM gcmb_store."expense_detail" WHERE kind = 'finance_request_stock_receipt';
ALTER VIEW gcmb."finance_request_stock_receipt" ALTER COLUMN "active" SET DEFAULT true;
CREATE VIEW gcmb."financial_transaction" AS SELECT "financial_transaction__id" AS "id", "financial_transaction__period_id" AS "period_id", "financial_transaction__booking_date" AS "booking_date", "financial_transaction__occurred_at" AS "occurred_at", "financial_transaction__kind" AS "kind", "financial_transaction__payment_id" AS "payment_id", "financial_transaction__refund_id" AS "refund_id", "financial_transaction__expense_payment_id" AS "expense_payment_id", "financial_transaction__salary_payment_id" AS "salary_payment_id", "financial_transaction__salary_advance_id" AS "salary_advance_id", "financial_transaction__fund_transfer_id" AS "fund_transfer_id", "financial_transaction__adjusts_transaction_id" AS "adjusts_transaction_id", "financial_transaction__reason" AS "reason", "financial_transaction__created_by" AS "created_by", "financial_transaction__idempotency_key" AS "idempotency_key", "financial_transaction__created_at" AS "created_at" FROM gcmb_store."ledger_transaction" WHERE kind = 'financial_transaction';
ALTER VIEW gcmb."financial_transaction" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."financial_transaction" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."business_adjustment" AS SELECT "business_adjustment__id" AS "id", "business_adjustment__period_id" AS "period_id", "business_adjustment__branch_id" AS "branch_id", "business_adjustment__bill_id" AS "bill_id", "business_adjustment__expense_id" AS "expense_id", "business_adjustment__amount_signed" AS "amount_signed", "business_adjustment__reason" AS "reason", "business_adjustment__created_by" AS "created_by", "business_adjustment__created_at" AS "created_at" FROM gcmb_store."ledger_transaction" WHERE kind = 'business_adjustment';
ALTER VIEW gcmb."business_adjustment" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."business_adjustment" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."financial_entry" AS SELECT "financial_entry__id" AS "id", "financial_entry__transaction_id" AS "transaction_id", "financial_entry__account_id" AS "account_id", "financial_entry__branch_id" AS "branch_id", "financial_entry__amount_signed" AS "amount_signed", "financial_entry__created_at" AS "created_at" FROM gcmb_store."financial_entry" WHERE kind = 'financial_entry';
ALTER VIEW gcmb."financial_entry" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."financial_entry" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."source_import_batch" AS SELECT "source_import_batch__id" AS "id", "source_import_batch__branch_id" AS "branch_id", "source_import_batch__source_system" AS "source_system", "source_import_batch__source_file" AS "source_file", "source_import_batch__source_sha256" AS "source_sha256", "source_import_batch__period_start" AS "period_start", "source_import_batch__period_end" AS "period_end", "source_import_batch__row_count" AS "row_count", "source_import_batch__imported_at" AS "imported_at" FROM gcmb_store."report_io" WHERE kind = 'source_import_batch';
ALTER VIEW gcmb."source_import_batch" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."source_import_batch" ALTER COLUMN "imported_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."source_import_record" AS SELECT "source_import_record__id" AS "id", "source_import_record__batch_id" AS "batch_id", "source_import_record__branch_id" AS "branch_id", "source_import_record__record_type" AS "record_type", "source_import_record__source_sheet" AS "source_sheet", "source_import_record__source_row" AS "source_row", "source_import_record__business_date" AS "business_date", "source_import_record__source_key" AS "source_key", "source_import_record__payload" AS "payload", "source_import_record__imported_at" AS "imported_at" FROM gcmb_store."report_io" WHERE kind = 'source_import_record';
ALTER VIEW gcmb."source_import_record" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."source_import_record" ALTER COLUMN "imported_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."export_job" AS SELECT "export_job__id" AS "id", "export_job__kind" AS "kind", "export_job__payroll_period_id" AS "payroll_period_id", "export_job__requested_by" AS "requested_by", "export_job__filters" AS "filters", "export_job__status" AS "status", "export_job__attachment_id" AS "attachment_id", "export_job__completed_at" AS "completed_at", "export_job__created_at" AS "created_at" FROM gcmb_store."report_io" WHERE kind = 'export_job';
ALTER VIEW gcmb."export_job" ALTER COLUMN "id" SET DEFAULT gen_random_uuid();
ALTER VIEW gcmb."export_job" ALTER COLUMN "created_at" SET DEFAULT CURRENT_TIMESTAMP;
CREATE VIEW gcmb."equipment_asset_code_counter" AS SELECT "equipment_asset_code_counter__branch_code" AS "branch_code", "equipment_asset_code_counter__last_number" AS "last_number" FROM gcmb_store."equipment_asset_code_counter" WHERE kind = 'equipment_asset_code_counter';
CREATE OR REPLACE FUNCTION gcmb.room_has_blocking_incident(room uuid, branch uuid)
 RETURNS boolean
 LANGUAGE sql
 STABLE
RETURN (EXISTS (SELECT 1 FROM (gcmb.asset_incident i JOIN gcmb.asset a ON ((a.id = i.asset_id))) WHERE ((i.affected_room_id = room_has_blocking_incident.room) AND (i.branch_id = room_has_blocking_incident.branch) AND i.room_unusable AND (((i.status)::text = ANY (ARRAY[('REPORTED'::character varying)::text, ('WAITING_APPROVAL'::character varying)::text, ('ASSESSED'::character varying)::text, ('IN_PROGRESS'::character varying)::text])) OR (((i.status)::text = ANY (ARRAY[('VERIFIED'::character varying)::text, ('CLOSED'::character varying)::text])) AND ((a.status)::text = ANY (ARRAY[('BROKEN'::character varying)::text, ('REPAIRING'::character varying)::text])))))));

-- 6. Inserts through a view fill only that kind's columns; derive the discriminator from them.
CREATE FUNCTION gcmb_store.assign_kind() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE k text; j jsonb;
BEGIN
  IF NEW.kind IS NOT NULL THEN RETURN NEW; END IF;
  IF TG_NARGS = 1 THEN NEW.kind := TG_ARGV[0]; RETURN NEW; END IF;
  j := jsonb_strip_nulls(to_jsonb(NEW));
  FOREACH k IN ARRAY TG_ARGV LOOP
    IF EXISTS (SELECT 1 FROM jsonb_object_keys(j) x WHERE left(x, length(k) + 2) = k || '__') THEN
      NEW.kind := k; RETURN NEW;
    END IF;
  END LOOP;
  RAISE EXCEPTION 'Cannot determine row kind for gcmb_store.%', TG_TABLE_NAME;
END $fn$;
CREATE FUNCTION gcmb_store.unprefix(j jsonb, k text) RETURNS jsonb LANGUAGE sql IMMUTABLE AS $fn$
  SELECT coalesce(jsonb_object_agg(substr(key, length(k) + 3), value), '{}'::jsonb)
  FROM jsonb_each(j) WHERE left(key, length(k) + 2) = k || '__'
$fn$;
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."branch" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('branch');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."access_catalog" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('role', 'permission');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."assignment" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('role_permission', 'branch_manager_assignment', 'employee_assignment');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."user_account" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('user_account');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."employee" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('employee');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."security_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('auth_token', 'auth_rate_limit', 'room_qr_session');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."activity_history" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('audit_event', 'room_operating_status_history', 'booking_event', 'finance_request_history', 'asset_incident_progress');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."file_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('attachment', 'finance_attachment', 'expense_evidence');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."catalog_entry" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('room_type', 'unit', 'asset_category', 'expense_category', 'finance_expense_category');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."room" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('room');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."price_offer" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('price_rule', 'combo');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."offer_item" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('combo_item', 'booking_combo_item');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."booking" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('booking', 'booking_hourly_meter', 'deposit', 'bill', 'tax_invoice_request');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."room_allocation" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('room_allocation');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."sale_line" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('booking_charge', 'order_line', 'bill_line');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."customer_money_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('payment_request', 'payment', 'checkout_cash_reclassification', 'deposit_entry', 'refund_request');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."recipient_event" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('tax_invoice_read', 'finance_recurring_expense_notice', 'cash_closing_notification');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."product" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('inventory_item', 'stock_balance', 'menu_item');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."fb_order" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('fb_order');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."stock_document" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('stock_receipt', 'stock_receipt_line');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."stock_movement" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('stock_movement');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."asset" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('asset');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."asset_case" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('asset_incident', 'asset_repair', 'asset_transfer');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."shift_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('shift_template', 'scheduled_shift', 'shift_assignment', 'attendance', 'attendance_issue');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."period_control" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('attendance_period', 'employee_attendance_closing', 'payroll_period', 'financial_period');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."effective_rule" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('employee_pay_rate', 'branch_employee_pay_rate', 'payroll_setting', 'operating_policy', 'payroll_calendar_year', 'payroll_calendar');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."payroll_calculation" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('branch_payroll_submission', 'payroll_entry', 'payroll_component');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."payroll_disbursement" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('salary_advance', 'advance_application', 'salary_payment', 'salary_payment_evidence', 'salary_payment_batch', 'salary_payment_batch_evidence');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."financial_account" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('financial_account');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."bank_transaction" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('bank_transaction');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."cash_closing_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('daily_cash_closing', 'cash_closing_report', 'cash_closing_report_revision', 'cash_reconciliation', 'cash_closing_handover', 'cash_closing_evidence', 'cash_closing_revision_evidence');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."drawer_operation" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('cash_drawer_funding', 'cash_drawer_remittance', 'shift_cash_dispatch', 'shift_cash_handover');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."fund_transfer_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('fund_transfer', 'finance_fund_transfer');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."expense_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('expense', 'finance_expense_request', 'finance_recurring_expense', 'finance_recurring_expense_period');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."expense_detail" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('expense_line', 'expense_approval', 'expense_payment', 'finance_expense_allocation', 'finance_request_stock_receipt');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."ledger_transaction" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('financial_transaction', 'business_adjustment');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."financial_entry" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('financial_entry');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."report_io" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('source_import_batch', 'source_import_record', 'export_job');
CREATE TRIGGER "_assign_kind" BEFORE INSERT ON gcmb_store."equipment_asset_code_counter" FOR EACH ROW EXECUTE FUNCTION gcmb_store.assign_kind('equipment_asset_code_counter');

-- 7. Secondary indexes (unique ones unchanged in predicate; others in multi-kind tables limited to their kind)
CREATE INDEX booking_unassigned_room_type_period_idx ON gcmb_store."booking" USING btree ("booking__branch_id", "booking__room_type_id", "booking__planned_start", "booking__planned_end") WHERE (kind = 'booking') AND (("booking__status")::text = 'CONFIRMED'::text);
CREATE INDEX cash_closing_notification_recipient ON gcmb_store."recipient_event" USING btree ("cash_closing_notification__recipient_id", "cash_closing_notification__created_at" DESC) WHERE (kind = 'cash_closing_notification');
CREATE INDEX cash_drawer_remittance_by_day ON gcmb_store."drawer_operation" USING btree ("cash_drawer_remittance__account_id", "cash_drawer_remittance__occurred_at") WHERE (kind = 'cash_drawer_remittance');
CREATE INDEX finance_attachment_transaction_history ON gcmb_store."file_record" USING btree ("finance_attachment__owner_id", "finance_attachment__created_at", "finance_attachment__id") WHERE (kind = 'finance_attachment') AND (("finance_attachment__owner_type")::text = 'FINANCIAL_TRANSACTION'::text);
CREATE INDEX finance_expense_allocation_branch_period ON gcmb_store."expense_detail" USING btree ("finance_expense_allocation__branch_id", "finance_expense_allocation__period_month", "finance_expense_allocation__status") WHERE (kind = 'finance_expense_allocation');
CREATE UNIQUE INDEX finance_expense_request_direct_idempotency ON gcmb_store."expense_record" USING btree ("finance_expense_request__idempotency_key") WHERE ((("finance_expense_request__origin")::text = 'ACCOUNTANT_DIRECT'::text) AND ("finance_expense_request__idempotency_key" IS NOT NULL));
CREATE INDEX finance_history_request ON gcmb_store."activity_history" USING btree ("finance_request_history__request_id", "finance_request_history__created_at") WHERE (kind = 'finance_request_history');
CREATE UNIQUE INDEX finance_recurring_expense_active_identity ON gcmb_store."expense_record" USING btree ("finance_recurring_expense__branch_id", "finance_recurring_expense__category_id", lower(btrim(("finance_recurring_expense__beneficiary_name")::text))) WHERE (("finance_recurring_expense__status")::text = 'ACTIVE'::text);
CREATE INDEX finance_recurring_expense_branch_status ON gcmb_store."expense_record" USING btree ("finance_recurring_expense__branch_id", "finance_recurring_expense__status", "finance_recurring_expense__category_id") WHERE (kind = 'finance_recurring_expense');
CREATE INDEX finance_recurring_expense_notice_recipient ON gcmb_store."recipient_event" USING btree ("finance_recurring_expense_notice__recipient_id", "finance_recurring_expense_notice__created_at" DESC) WHERE (kind = 'finance_recurring_expense_notice');
CREATE INDEX finance_recurring_expense_period_branch_due ON gcmb_store."expense_record" USING btree ("finance_recurring_expense_period__branch_id", "finance_recurring_expense_period__due_date", "finance_recurring_expense_period__status") WHERE (kind = 'finance_recurring_expense_period');
CREATE INDEX finance_recurring_expense_period_month_status ON gcmb_store."expense_record" USING btree ("finance_recurring_expense_period__period_month", "finance_recurring_expense_period__status", "finance_recurring_expense_period__recurring_id") WHERE (kind = 'finance_recurring_expense_period');
CREATE INDEX finance_request_branch_history ON gcmb_store."expense_record" USING btree ("finance_expense_request__branch_id", "finance_expense_request__requested_at" DESC) WHERE (kind = 'finance_expense_request');
CREATE INDEX finance_request_category ON gcmb_store."expense_record" USING btree ("finance_expense_request__category_id") WHERE (kind = 'finance_expense_request');
CREATE INDEX finance_request_status_queue ON gcmb_store."expense_record" USING btree ("finance_expense_request__status", "finance_expense_request__requested_at") WHERE (kind = 'finance_expense_request');
CREATE UNIQUE INDEX finance_request_stock_receipt_active ON gcmb_store."expense_detail" USING btree ("finance_request_stock_receipt__receipt_id") WHERE "finance_request_stock_receipt__active";
CREATE INDEX ix_advance_application_advance_id ON gcmb_store."payroll_disbursement" USING btree ("advance_application__advance_id") WHERE (kind = 'advance_application');
CREATE INDEX ix_advance_application_payroll_entry_id ON gcmb_store."payroll_disbursement" USING btree ("advance_application__payroll_entry_id") WHERE (kind = 'advance_application');
CREATE INDEX ix_asset_branch_id ON gcmb_store."asset" USING btree ("asset__branch_id");
CREATE INDEX ix_asset_category_branch_id ON gcmb_store."catalog_entry" USING btree ("asset_category__branch_id") WHERE (kind = 'asset_category');
CREATE INDEX ix_asset_category_id ON gcmb_store."asset" USING btree ("asset__category_id");
CREATE INDEX ix_asset_expense_id ON gcmb_store."asset" USING btree ("asset__expense_id");
CREATE INDEX ix_asset_image_attachment_id ON gcmb_store."asset" USING btree ("asset__image_attachment_id");
CREATE INDEX ix_asset_incident_affected_room ON gcmb_store."asset_case" USING btree ("asset_incident__affected_room_id") WHERE (kind = 'asset_incident') AND ("asset_incident__affected_room_id" IS NOT NULL);
CREATE INDEX ix_asset_incident_assessed_by ON gcmb_store."asset_case" USING btree ("asset_incident__assessed_by") WHERE (kind = 'asset_incident');
CREATE INDEX ix_asset_incident_asset_id ON gcmb_store."asset_case" USING btree ("asset_incident__asset_id") WHERE (kind = 'asset_incident');
CREATE INDEX ix_asset_incident_branch_id ON gcmb_store."asset_case" USING btree ("asset_incident__branch_id") WHERE (kind = 'asset_incident');
CREATE INDEX ix_asset_incident_evidence_id ON gcmb_store."asset_case" USING btree ("asset_incident__evidence_id") WHERE (kind = 'asset_incident');
CREATE INDEX ix_asset_incident_progress_incident ON gcmb_store."activity_history" USING btree ("asset_incident_progress__incident_id", "asset_incident_progress__created_at") WHERE (kind = 'asset_incident_progress');
CREATE INDEX ix_asset_incident_replacement_asset_id ON gcmb_store."asset_case" USING btree ("asset_incident__replacement_asset_id") WHERE (kind = 'asset_incident');
CREATE INDEX ix_asset_incident_reported_by ON gcmb_store."asset_case" USING btree ("asset_incident__reported_by") WHERE (kind = 'asset_incident');
CREATE INDEX ix_asset_repair_evidence_id ON gcmb_store."asset_case" USING btree ("asset_repair__evidence_id") WHERE (kind = 'asset_repair');
CREATE INDEX ix_asset_repair_expense_id ON gcmb_store."asset_case" USING btree ("asset_repair__expense_id") WHERE (kind = 'asset_repair');
CREATE INDEX ix_asset_repair_incident_id ON gcmb_store."asset_case" USING btree ("asset_repair__incident_id") WHERE (kind = 'asset_repair');
CREATE INDEX ix_asset_repair_invoice_attachment_id ON gcmb_store."asset_case" USING btree ("asset_repair__invoice_attachment_id") WHERE (kind = 'asset_repair');
CREATE INDEX ix_asset_repair_transfer_attachment_id ON gcmb_store."asset_case" USING btree ("asset_repair__transfer_attachment_id") WHERE (kind = 'asset_repair');
CREATE INDEX ix_asset_repair_verified_by ON gcmb_store."asset_case" USING btree ("asset_repair__verified_by") WHERE (kind = 'asset_repair');
CREATE INDEX ix_asset_room_id ON gcmb_store."asset" USING btree ("asset__room_id");
CREATE INDEX ix_asset_transfer_asset_id ON gcmb_store."asset_case" USING btree ("asset_transfer__asset_id") WHERE (kind = 'asset_transfer');
CREATE INDEX ix_asset_transfer_from_branch_id ON gcmb_store."asset_case" USING btree ("asset_transfer__from_branch_id") WHERE (kind = 'asset_transfer');
CREATE INDEX ix_asset_transfer_handed_over_by ON gcmb_store."asset_case" USING btree ("asset_transfer__handed_over_by") WHERE (kind = 'asset_transfer');
CREATE INDEX ix_asset_transfer_initiated_by ON gcmb_store."asset_case" USING btree ("asset_transfer__initiated_by") WHERE (kind = 'asset_transfer');
CREATE INDEX ix_asset_transfer_received_by ON gcmb_store."asset_case" USING btree ("asset_transfer__received_by") WHERE (kind = 'asset_transfer');
CREATE INDEX ix_asset_transfer_to_branch_id ON gcmb_store."asset_case" USING btree ("asset_transfer__to_branch_id") WHERE (kind = 'asset_transfer');
CREATE INDEX ix_asset_transfer_to_room_id ON gcmb_store."asset_case" USING btree ("asset_transfer__to_room_id") WHERE (kind = 'asset_transfer');
CREATE INDEX ix_attachment_uploaded_by ON gcmb_store."file_record" USING btree ("attachment__uploaded_by") WHERE (kind = 'attachment');
CREATE INDEX ix_attendance_assignment_id ON gcmb_store."shift_record" USING btree ("attendance__assignment_id") WHERE (kind = 'attendance');
CREATE INDEX ix_attendance_issue_attendance_id ON gcmb_store."shift_record" USING btree ("attendance_issue__attendance_id") WHERE (kind = 'attendance_issue');
CREATE INDEX ix_attendance_issue_reported_by ON gcmb_store."shift_record" USING btree ("attendance_issue__reported_by") WHERE (kind = 'attendance_issue');
CREATE INDEX ix_attendance_issue_resolved_by ON gcmb_store."shift_record" USING btree ("attendance_issue__resolved_by") WHERE (kind = 'attendance_issue');
CREATE INDEX ix_attendance_period_branch_id ON gcmb_store."period_control" USING btree ("attendance_period__branch_id") WHERE (kind = 'attendance_period');
CREATE INDEX ix_attendance_period_closed_by ON gcmb_store."period_control" USING btree ("attendance_period__closed_by") WHERE (kind = 'attendance_period');
CREATE INDEX ix_attendance_period_id ON gcmb_store."shift_record" USING btree ("attendance__period_id") WHERE (kind = 'attendance');
CREATE INDEX ix_attendance_recorded_by ON gcmb_store."shift_record" USING btree ("attendance__recorded_by") WHERE (kind = 'attendance');
CREATE INDEX ix_audit_event_actor_id ON gcmb_store."activity_history" USING btree ("audit_event__actor_id") WHERE (kind = 'audit_event');
CREATE INDEX ix_audit_event_branch_id ON gcmb_store."activity_history" USING btree ("audit_event__branch_id") WHERE (kind = 'audit_event');
CREATE INDEX ix_audit_financial_period_changes ON gcmb_store."activity_history" USING btree ("audit_event__entity_id", "audit_event__created_at" DESC) WHERE (kind = 'audit_event') AND ((("audit_event__entity_type")::text = 'FINANCIAL_PERIOD'::text) AND (("audit_event__action")::text = ANY (ARRAY[('CLOSE_FINANCIAL_PERIOD'::character varying)::text, ('REOPEN_FINANCIAL_PERIOD'::character varying)::text])));
CREATE INDEX ix_audit_time ON gcmb_store."activity_history" USING btree ("audit_event__branch_id", "audit_event__created_at" DESC) WHERE (kind = 'audit_event');
CREATE INDEX ix_auth_token_user_id ON gcmb_store."security_record" USING btree ("auth_token__user_id") WHERE (kind = 'auth_token');
CREATE INDEX ix_auth_token_user_kind ON gcmb_store."security_record" USING btree ("auth_token__user_id", "auth_token__kind", "auth_token__created_at" DESC) WHERE (kind = 'auth_token');
CREATE INDEX ix_bank_transaction_account_id ON gcmb_store."bank_transaction" USING btree ("bank_transaction__account_id");
CREATE INDEX ix_bank_unmatched ON gcmb_store."bank_transaction" USING btree ("bank_transaction__occurred_at") WHERE (("bank_transaction__match_status")::text <> 'MATCHED'::text);
CREATE INDEX ix_bill_booking_id ON gcmb_store."booking" USING btree ("bill__booking_id") WHERE (kind = 'bill');
CREATE INDEX ix_bill_branch_id ON gcmb_store."booking" USING btree ("bill__branch_id") WHERE (kind = 'bill');
CREATE INDEX ix_bill_discount_by ON gcmb_store."booking" USING btree ("bill__discount_by") WHERE (kind = 'bill');
CREATE INDEX ix_bill_line_bill_id ON gcmb_store."sale_line" USING btree ("bill_line__bill_id") WHERE (kind = 'bill_line');
CREATE INDEX ix_bill_line_booking_charge_id ON gcmb_store."sale_line" USING btree ("bill_line__booking_charge_id") WHERE (kind = 'bill_line');
CREATE INDEX ix_bill_line_order_line_id ON gcmb_store."sale_line" USING btree ("bill_line__order_line_id") WHERE (kind = 'bill_line');
CREATE INDEX ix_booking_branch_id ON gcmb_store."booking" USING btree ("booking__branch_id") WHERE (kind = 'booking');
CREATE INDEX ix_booking_branch_time ON gcmb_store."booking" USING btree ("booking__branch_id", "booking__planned_start", "booking__planned_end") WHERE (kind = 'booking');
CREATE INDEX ix_booking_charge_allocation_id ON gcmb_store."sale_line" USING btree ("booking_charge__allocation_id") WHERE (kind = 'booking_charge');
CREATE INDEX ix_booking_charge_booking_id ON gcmb_store."sale_line" USING btree ("booking_charge__booking_id") WHERE (kind = 'booking_charge');
CREATE INDEX ix_booking_charge_combo_id ON gcmb_store."sale_line" USING btree ("booking_charge__combo_id") WHERE (kind = 'booking_charge');
CREATE INDEX ix_booking_charge_price_rule_id ON gcmb_store."sale_line" USING btree ("booking_charge__price_rule_id") WHERE (kind = 'booking_charge');
CREATE INDEX ix_booking_combo_item_booking_id ON gcmb_store."offer_item" USING btree ("booking_combo_item__booking_id") WHERE (kind = 'booking_combo_item');
CREATE INDEX ix_booking_combo_item_combo_item_id ON gcmb_store."offer_item" USING btree ("booking_combo_item__combo_item_id") WHERE (kind = 'booking_combo_item');
CREATE INDEX ix_booking_combo_item_menu_item_id ON gcmb_store."offer_item" USING btree ("booking_combo_item__menu_item_id") WHERE (kind = 'booking_combo_item');
CREATE INDEX ix_booking_created_by ON gcmb_store."booking" USING btree ("booking__created_by") WHERE (kind = 'booking');
CREATE INDEX ix_booking_event_actor_id ON gcmb_store."activity_history" USING btree ("booking_event__actor_id") WHERE (kind = 'booking_event');
CREATE INDEX ix_booking_event_booking_id ON gcmb_store."activity_history" USING btree ("booking_event__booking_id") WHERE (kind = 'booking_event');
CREATE INDEX ix_branch_manager_assignment_user ON gcmb_store."assignment" USING btree ("branch_manager_assignment__user_id") WHERE (kind = 'branch_manager_assignment');
CREATE INDEX ix_business_adjustment_bill_id ON gcmb_store."ledger_transaction" USING btree ("business_adjustment__bill_id") WHERE (kind = 'business_adjustment');
CREATE INDEX ix_business_adjustment_branch_id ON gcmb_store."ledger_transaction" USING btree ("business_adjustment__branch_id") WHERE (kind = 'business_adjustment');
CREATE INDEX ix_business_adjustment_created_by ON gcmb_store."ledger_transaction" USING btree ("business_adjustment__created_by") WHERE (kind = 'business_adjustment');
CREATE INDEX ix_business_adjustment_expense_id ON gcmb_store."ledger_transaction" USING btree ("business_adjustment__expense_id") WHERE (kind = 'business_adjustment');
CREATE INDEX ix_business_adjustment_period_id ON gcmb_store."ledger_transaction" USING btree ("business_adjustment__period_id") WHERE (kind = 'business_adjustment');
CREATE INDEX ix_cash_reconciliation_closing_id ON gcmb_store."cash_closing_record" USING btree ("cash_reconciliation__closing_id") WHERE (kind = 'cash_reconciliation');
CREATE INDEX ix_cash_reconciliation_reviewed_by ON gcmb_store."cash_closing_record" USING btree ("cash_reconciliation__reviewed_by") WHERE (kind = 'cash_reconciliation');
CREATE INDEX ix_combo_branch_id ON gcmb_store."price_offer" USING btree ("combo__branch_id") WHERE (kind = 'combo');
CREATE INDEX ix_combo_item_combo_id ON gcmb_store."offer_item" USING btree ("combo_item__combo_id") WHERE (kind = 'combo_item');
CREATE INDEX ix_combo_item_menu_identity ON gcmb_store."offer_item" USING btree (lower(("combo_item__menu_item_name")::text), lower(("combo_item__menu_item_category")::text)) WHERE (kind = 'combo_item');
CREATE INDEX ix_combo_item_menu_item_code ON gcmb_store."offer_item" USING btree ("combo_item__menu_item_code") WHERE (kind = 'combo_item');
CREATE INDEX ix_combo_item_menu_item_id ON gcmb_store."offer_item" USING btree ("combo_item__menu_item_id") WHERE (kind = 'combo_item');
CREATE INDEX ix_combo_room_mode_active ON gcmb_store."price_offer" USING btree ("combo__mode", "combo__active", "combo__priority", "combo__minute_from") WHERE (kind = 'combo');
CREATE INDEX ix_combo_room_type_id ON gcmb_store."price_offer" USING btree ("combo__room_type_id") WHERE (kind = 'combo');
CREATE INDEX ix_daily_cash_closing_account_id ON gcmb_store."cash_closing_record" USING btree ("daily_cash_closing__account_id") WHERE (kind = 'daily_cash_closing');
CREATE INDEX ix_daily_cash_closing_branch_id ON gcmb_store."cash_closing_record" USING btree ("daily_cash_closing__branch_id") WHERE (kind = 'daily_cash_closing');
CREATE INDEX ix_daily_cash_closing_submitted_by ON gcmb_store."cash_closing_record" USING btree ("daily_cash_closing__submitted_by") WHERE (kind = 'daily_cash_closing');
CREATE INDEX ix_deposit_booking_id ON gcmb_store."booking" USING btree ("deposit__booking_id") WHERE (kind = 'deposit');
CREATE INDEX ix_deposit_entry_actor_id ON gcmb_store."customer_money_record" USING btree ("deposit_entry__actor_id") WHERE (kind = 'deposit_entry');
CREATE INDEX ix_deposit_entry_bill_id ON gcmb_store."customer_money_record" USING btree ("deposit_entry__bill_id") WHERE (kind = 'deposit_entry');
CREATE INDEX ix_deposit_entry_deposit_id ON gcmb_store."customer_money_record" USING btree ("deposit_entry__deposit_id") WHERE (kind = 'deposit_entry');
CREATE INDEX ix_deposit_entry_payment_id ON gcmb_store."customer_money_record" USING btree ("deposit_entry__payment_id") WHERE (kind = 'deposit_entry');
CREATE INDEX ix_deposit_entry_refund_id ON gcmb_store."customer_money_record" USING btree ("deposit_entry__refund_id") WHERE (kind = 'deposit_entry');
CREATE INDEX ix_employee_assignment_assigned_by ON gcmb_store."assignment" USING btree ("employee_assignment__assigned_by") WHERE (kind = 'employee_assignment');
CREATE INDEX ix_employee_assignment_branch_id ON gcmb_store."assignment" USING btree ("employee_assignment__branch_id") WHERE (kind = 'employee_assignment');
CREATE INDEX ix_employee_assignment_employee_id ON gcmb_store."assignment" USING btree ("employee_assignment__employee_id") WHERE (kind = 'employee_assignment');
CREATE INDEX ix_employee_pay_rate_changed_by ON gcmb_store."effective_rule" USING btree ("employee_pay_rate__changed_by") WHERE (kind = 'employee_pay_rate');
CREATE INDEX ix_employee_pay_rate_employee_id ON gcmb_store."effective_rule" USING btree ("employee_pay_rate__employee_id") WHERE (kind = 'employee_pay_rate');
CREATE INDEX ix_employee_staff_search ON gcmb_store."employee" USING btree ("employee__status", "employee__full_name", "employee__id");
CREATE INDEX ix_employee_user_id ON gcmb_store."employee" USING btree ("employee__user_id");
CREATE INDEX ix_expense_approval_actor_id ON gcmb_store."expense_detail" USING btree ("expense_approval__actor_id") WHERE (kind = 'expense_approval');
CREATE INDEX ix_expense_approval_expense_id ON gcmb_store."expense_detail" USING btree ("expense_approval__expense_id") WHERE (kind = 'expense_approval');
CREATE INDEX ix_expense_branch_id ON gcmb_store."expense_record" USING btree ("expense__branch_id") WHERE (kind = 'expense');
CREATE INDEX ix_expense_category_id ON gcmb_store."expense_record" USING btree ("expense__category_id") WHERE (kind = 'expense');
CREATE INDEX ix_expense_evidence_attachment_id ON gcmb_store."file_record" USING btree ("expense_evidence__attachment_id") WHERE (kind = 'expense_evidence');
CREATE INDEX ix_expense_evidence_expense_id ON gcmb_store."file_record" USING btree ("expense_evidence__expense_id") WHERE (kind = 'expense_evidence');
CREATE INDEX ix_expense_line_expense_id ON gcmb_store."expense_detail" USING btree ("expense_line__expense_id") WHERE (kind = 'expense_line');
CREATE INDEX ix_expense_payment_account_id ON gcmb_store."expense_detail" USING btree ("expense_payment__account_id") WHERE (kind = 'expense_payment');
CREATE INDEX ix_expense_payment_expense_id ON gcmb_store."expense_detail" USING btree ("expense_payment__expense_id") WHERE (kind = 'expense_payment');
CREATE INDEX ix_expense_payment_processed_by ON gcmb_store."expense_detail" USING btree ("expense_payment__processed_by") WHERE (kind = 'expense_payment');
CREATE INDEX ix_expense_personal_payer_id ON gcmb_store."expense_record" USING btree ("expense__personal_payer_id") WHERE (kind = 'expense');
CREATE INDEX ix_expense_requested_by ON gcmb_store."expense_record" USING btree ("expense__requested_by") WHERE (kind = 'expense');
CREATE INDEX ix_export_job_attachment_id ON gcmb_store."report_io" USING btree ("export_job__attachment_id") WHERE (kind = 'export_job');
CREATE INDEX ix_export_job_payroll_period_id ON gcmb_store."report_io" USING btree ("export_job__payroll_period_id") WHERE (kind = 'export_job');
CREATE INDEX ix_export_job_requested_by ON gcmb_store."report_io" USING btree ("export_job__requested_by") WHERE (kind = 'export_job');
CREATE INDEX ix_fb_order_accepted_by ON gcmb_store."fb_order" USING btree ("fb_order__accepted_by");
CREATE INDEX ix_fb_order_allocation_id ON gcmb_store."fb_order" USING btree ("fb_order__allocation_id");
CREATE INDEX ix_fb_order_assigned_employee_status ON gcmb_store."fb_order" USING btree ("fb_order__assigned_employee_id", "fb_order__status", "fb_order__created_at" DESC);
CREATE INDEX ix_fb_order_booking_id ON gcmb_store."fb_order" USING btree ("fb_order__booking_id");
CREATE INDEX ix_fb_order_branch_id ON gcmb_store."fb_order" USING btree ("fb_order__branch_id");
CREATE INDEX ix_fb_order_created_by ON gcmb_store."fb_order" USING btree ("fb_order__created_by");
CREATE INDEX ix_fb_order_qr_session_id ON gcmb_store."fb_order" USING btree ("fb_order__qr_session_id");
CREATE INDEX ix_financial_account_branch_id ON gcmb_store."financial_account" USING btree ("financial_account__branch_id");
CREATE INDEX ix_financial_entry_account_id ON gcmb_store."financial_entry" USING btree ("financial_entry__account_id");
CREATE INDEX ix_financial_entry_branch_id ON gcmb_store."financial_entry" USING btree ("financial_entry__branch_id");
CREATE INDEX ix_financial_entry_transaction_id ON gcmb_store."financial_entry" USING btree ("financial_entry__transaction_id");
CREATE INDEX ix_financial_period_closed_by ON gcmb_store."period_control" USING btree ("financial_period__closed_by") WHERE (kind = 'financial_period');
CREATE INDEX ix_financial_posting ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__period_id", "financial_transaction__booking_date") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_adjusts_transaction_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__adjusts_transaction_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_created_by ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__created_by") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_expense_payment_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__expense_payment_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_fund_transfer_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__fund_transfer_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_payment_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__payment_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_period_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__period_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_refund_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__refund_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_salary_advance_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__salary_advance_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_financial_transaction_salary_payment_id ON gcmb_store."ledger_transaction" USING btree ("financial_transaction__salary_payment_id") WHERE (kind = 'financial_transaction');
CREATE INDEX ix_fund_transfer_from_account_id ON gcmb_store."fund_transfer_record" USING btree ("fund_transfer__from_account_id") WHERE (kind = 'fund_transfer');
CREATE INDEX ix_fund_transfer_processed_by ON gcmb_store."fund_transfer_record" USING btree ("fund_transfer__processed_by") WHERE (kind = 'fund_transfer');
CREATE INDEX ix_fund_transfer_to_account_id ON gcmb_store."fund_transfer_record" USING btree ("fund_transfer__to_account_id") WHERE (kind = 'fund_transfer');
CREATE INDEX ix_inventory_item_branch_id ON gcmb_store."product" USING btree ("inventory_item__branch_id") WHERE (kind = 'inventory_item');
CREATE INDEX ix_inventory_item_unit_id ON gcmb_store."product" USING btree ("inventory_item__unit_id") WHERE (kind = 'inventory_item');
CREATE INDEX ix_menu_item_branch_active_name ON gcmb_store."product" USING btree ("menu_item__branch_id", "menu_item__active", lower(("menu_item__name")::text)) WHERE (kind = 'menu_item') AND ("menu_item__deleted_at" IS NULL);
CREATE INDEX ix_menu_item_branch_id ON gcmb_store."product" USING btree ("menu_item__branch_id") WHERE (kind = 'menu_item');
CREATE INDEX ix_menu_item_inventory_item_id ON gcmb_store."product" USING btree ("menu_item__inventory_item_id") WHERE (kind = 'menu_item');
CREATE INDEX ix_order_line_booking_combo_item_id ON gcmb_store."sale_line" USING btree ("order_line__booking_combo_item_id") WHERE (kind = 'order_line');
CREATE INDEX ix_order_line_booking_id ON gcmb_store."sale_line" USING btree ("order_line__booking_id") WHERE (kind = 'order_line');
CREATE INDEX ix_order_line_branch_id ON gcmb_store."sale_line" USING btree ("order_line__branch_id") WHERE (kind = 'order_line');
CREATE INDEX ix_order_line_menu_item_id ON gcmb_store."sale_line" USING btree ("order_line__menu_item_id") WHERE (kind = 'order_line');
CREATE INDEX ix_order_line_order_id ON gcmb_store."sale_line" USING btree ("order_line__order_id") WHERE (kind = 'order_line');
CREATE INDEX ix_order_pending ON gcmb_store."fb_order" USING btree ("fb_order__branch_id", "fb_order__created_at") WHERE (("fb_order__status")::text = 'PENDING'::text);
CREATE INDEX ix_payment_bank_transaction_id ON gcmb_store."customer_money_record" USING btree ("payment__bank_transaction_id") WHERE (kind = 'payment');
CREATE INDEX ix_payment_bill_id ON gcmb_store."customer_money_record" USING btree ("payment__bill_id") WHERE (kind = 'payment');
CREATE INDEX ix_payment_booking_id ON gcmb_store."customer_money_record" USING btree ("payment__booking_id") WHERE (kind = 'payment');
CREATE INDEX ix_payment_branch_id ON gcmb_store."customer_money_record" USING btree ("payment__branch_id") WHERE (kind = 'payment');
CREATE INDEX ix_payment_received_by ON gcmb_store."customer_money_record" USING btree ("payment__received_by") WHERE (kind = 'payment');
CREATE INDEX ix_payment_request_account_id ON gcmb_store."customer_money_record" USING btree ("payment_request__account_id") WHERE (kind = 'payment_request');
CREATE INDEX ix_payment_request_bill_id ON gcmb_store."customer_money_record" USING btree ("payment_request__bill_id") WHERE (kind = 'payment_request');
CREATE INDEX ix_payment_request_booking_id ON gcmb_store."customer_money_record" USING btree ("payment_request__booking_id") WHERE (kind = 'payment_request');
CREATE INDEX ix_payment_request_branch_id ON gcmb_store."customer_money_record" USING btree ("payment_request__branch_id") WHERE (kind = 'payment_request');
CREATE INDEX ix_payment_request_id ON gcmb_store."customer_money_record" USING btree ("payment__request_id") WHERE (kind = 'payment');
CREATE INDEX ix_payroll_component_attendance_id ON gcmb_store."payroll_calculation" USING btree ("payroll_component__attendance_id") WHERE (kind = 'payroll_component');
CREATE INDEX ix_payroll_component_branch_id ON gcmb_store."payroll_calculation" USING btree ("payroll_component__branch_id") WHERE (kind = 'payroll_component');
CREATE INDEX ix_payroll_component_pay_rate_id ON gcmb_store."payroll_calculation" USING btree ("payroll_component__pay_rate_id") WHERE (kind = 'payroll_component');
CREATE INDEX ix_payroll_component_payroll_entry_id ON gcmb_store."payroll_calculation" USING btree ("payroll_component__payroll_entry_id") WHERE (kind = 'payroll_component');
CREATE INDEX ix_payroll_entry_employee_id ON gcmb_store."payroll_calculation" USING btree ("payroll_entry__employee_id") WHERE (kind = 'payroll_entry');
CREATE INDEX ix_payroll_entry_period_id ON gcmb_store."payroll_calculation" USING btree ("payroll_entry__period_id") WHERE (kind = 'payroll_entry');
CREATE INDEX ix_payroll_period_confirmed_by ON gcmb_store."period_control" USING btree ("payroll_period__confirmed_by") WHERE (kind = 'payroll_period');
CREATE INDEX ix_price_rule_branch_id ON gcmb_store."price_offer" USING btree ("price_rule__branch_id") WHERE (kind = 'price_rule');
CREATE INDEX ix_price_rule_catalog ON gcmb_store."price_offer" USING btree ("price_rule__branch_id", "price_rule__room_type_id", "price_rule__active", "price_rule__valid_from") WHERE (kind = 'price_rule');
CREATE INDEX ix_price_rule_room_type_id ON gcmb_store."price_offer" USING btree ("price_rule__room_type_id") WHERE (kind = 'price_rule');
CREATE INDEX ix_refund_request_booking_id ON gcmb_store."customer_money_record" USING btree ("refund_request__booking_id") WHERE (kind = 'refund_request');
CREATE INDEX ix_refund_request_branch_id ON gcmb_store."customer_money_record" USING btree ("refund_request__branch_id") WHERE (kind = 'refund_request');
CREATE INDEX ix_refund_request_deposit_id ON gcmb_store."customer_money_record" USING btree ("refund_request__deposit_id") WHERE (kind = 'refund_request');
CREATE INDEX ix_refund_request_evidence_id ON gcmb_store."customer_money_record" USING btree ("refund_request__evidence_id") WHERE (kind = 'refund_request');
CREATE INDEX ix_refund_request_overpayment_transaction_id ON gcmb_store."customer_money_record" USING btree ("refund_request__overpayment_transaction_id") WHERE (kind = 'refund_request');
CREATE INDEX ix_refund_request_processed_by ON gcmb_store."customer_money_record" USING btree ("refund_request__processed_by") WHERE (kind = 'refund_request');
CREATE INDEX ix_refund_request_requested_by ON gcmb_store."customer_money_record" USING btree ("refund_request__requested_by") WHERE (kind = 'refund_request');
CREATE INDEX ix_role_permission_permission_id ON gcmb_store."assignment" USING btree ("role_permission__permission_id") WHERE (kind = 'role_permission');
CREATE INDEX ix_role_permission_role_id ON gcmb_store."assignment" USING btree ("role_permission__role_id") WHERE (kind = 'role_permission');
CREATE INDEX ix_room_allocation_booking_id ON gcmb_store."room_allocation" USING btree ("room_allocation__booking_id");
CREATE INDEX ix_room_allocation_branch_id ON gcmb_store."room_allocation" USING btree ("room_allocation__branch_id");
CREATE INDEX ix_room_allocation_created_by ON gcmb_store."room_allocation" USING btree ("room_allocation__created_by");
CREATE INDEX ix_room_allocation_room_id ON gcmb_store."room_allocation" USING btree ("room_allocation__room_id");
CREATE INDEX ix_room_branch_floor ON gcmb_store."room" USING btree ("room__branch_id", "room__floor_number", "room__code");
CREATE INDEX ix_room_branch_id ON gcmb_store."room" USING btree ("room__branch_id");
CREATE INDEX ix_room_qr_session_allocation_id ON gcmb_store."security_record" USING btree ("room_qr_session__allocation_id") WHERE (kind = 'room_qr_session');
CREATE INDEX ix_room_qr_session_booking_id ON gcmb_store."security_record" USING btree ("room_qr_session__booking_id") WHERE (kind = 'room_qr_session');
CREATE INDEX ix_room_room_type_id ON gcmb_store."room" USING btree ("room__room_type_id");
CREATE INDEX ix_room_status_history_room ON gcmb_store."activity_history" USING btree ("room_operating_status_history__room_id", "room_operating_status_history__changed_at" DESC) WHERE (kind = 'room_operating_status_history');
CREATE INDEX ix_salary_advance_branch_id ON gcmb_store."payroll_disbursement" USING btree ("salary_advance__branch_id") WHERE (kind = 'salary_advance');
CREATE INDEX ix_salary_advance_employee_id ON gcmb_store."payroll_disbursement" USING btree ("salary_advance__employee_id") WHERE (kind = 'salary_advance');
CREATE INDEX ix_salary_advance_period_id ON gcmb_store."payroll_disbursement" USING btree ("salary_advance__period_id") WHERE (kind = 'salary_advance');
CREATE INDEX ix_salary_advance_processed_by ON gcmb_store."payroll_disbursement" USING btree ("salary_advance__processed_by") WHERE (kind = 'salary_advance');
CREATE INDEX ix_salary_payment_batch_id ON gcmb_store."payroll_disbursement" USING btree ("salary_payment__batch_id") WHERE (kind = 'salary_payment') AND ("salary_payment__batch_id" IS NOT NULL);
CREATE INDEX ix_salary_payment_history_date ON gcmb_store."payroll_disbursement" USING btree (COALESCE("salary_payment__paid_at", "salary_payment__created_at")) WHERE (kind = 'salary_payment');
CREATE INDEX ix_salary_payment_payroll_entry_id ON gcmb_store."payroll_disbursement" USING btree ("salary_payment__payroll_entry_id") WHERE (kind = 'salary_payment');
CREATE INDEX ix_salary_payment_processed_by ON gcmb_store."payroll_disbursement" USING btree ("salary_payment__processed_by") WHERE (kind = 'salary_payment');
CREATE INDEX ix_scheduled_shift_branch_id ON gcmb_store."shift_record" USING btree ("scheduled_shift__branch_id") WHERE (kind = 'scheduled_shift');
CREATE INDEX ix_scheduled_shift_created_by ON gcmb_store."shift_record" USING btree ("scheduled_shift__created_by") WHERE (kind = 'scheduled_shift');
CREATE INDEX ix_scheduled_shift_template_id ON gcmb_store."shift_record" USING btree ("scheduled_shift__template_id") WHERE (kind = 'scheduled_shift');
CREATE INDEX ix_shift_assignment_assigned_by ON gcmb_store."shift_record" USING btree ("shift_assignment__assigned_by") WHERE (kind = 'shift_assignment');
CREATE INDEX ix_shift_assignment_employee_id ON gcmb_store."shift_record" USING btree ("shift_assignment__employee_id") WHERE (kind = 'shift_assignment');
CREATE INDEX ix_shift_assignment_shift_id ON gcmb_store."shift_record" USING btree ("shift_assignment__shift_id") WHERE (kind = 'shift_assignment');
CREATE INDEX ix_shift_branch_week ON gcmb_store."shift_record" USING btree ("scheduled_shift__branch_id", "scheduled_shift__work_date") WHERE (kind = 'scheduled_shift');
CREATE INDEX ix_source_import_record_branch_date ON gcmb_store."report_io" USING btree ("source_import_record__branch_id", "source_import_record__business_date", "source_import_record__record_type") WHERE (kind = 'source_import_record');
CREATE INDEX ix_stock_balance_inventory_item_id ON gcmb_store."product" USING btree ("stock_balance__inventory_item_id") WHERE (kind = 'stock_balance');
CREATE INDEX ix_stock_movement_actor_id ON gcmb_store."stock_movement" USING btree ("stock_movement__actor_id");
CREATE INDEX ix_stock_movement_inventory_item_id ON gcmb_store."stock_movement" USING btree ("stock_movement__inventory_item_id");
CREATE INDEX ix_stock_movement_order_line_id ON gcmb_store."stock_movement" USING btree ("stock_movement__order_line_id");
CREATE INDEX ix_stock_movement_receipt_line_id ON gcmb_store."stock_movement" USING btree ("stock_movement__receipt_line_id");
CREATE INDEX ix_stock_movement_reverses_id ON gcmb_store."stock_movement" USING btree ("stock_movement__reverses_id");
CREATE INDEX ix_stock_receipt_branch_id ON gcmb_store."stock_document" USING btree ("stock_receipt__branch_id") WHERE (kind = 'stock_receipt');
CREATE INDEX ix_stock_receipt_expense_id ON gcmb_store."stock_document" USING btree ("stock_receipt__expense_id") WHERE (kind = 'stock_receipt');
CREATE INDEX ix_stock_receipt_line_branch_id ON gcmb_store."stock_document" USING btree ("stock_receipt_line__branch_id") WHERE (kind = 'stock_receipt_line');
CREATE INDEX ix_stock_receipt_line_inventory_item_id ON gcmb_store."stock_document" USING btree ("stock_receipt_line__inventory_item_id") WHERE (kind = 'stock_receipt_line');
CREATE INDEX ix_stock_receipt_line_receipt_id ON gcmb_store."stock_document" USING btree ("stock_receipt_line__receipt_id") WHERE (kind = 'stock_receipt_line');
CREATE INDEX ix_stock_receipt_posted_by ON gcmb_store."stock_document" USING btree ("stock_receipt__posted_by") WHERE (kind = 'stock_receipt');
CREATE INDEX ix_tax_invoice_updated ON gcmb_store."booking" USING btree ("tax_invoice_request__updated_at" DESC) WHERE (kind = 'tax_invoice_request');
CREATE INDEX ix_user_account_role_id ON gcmb_store."user_account" USING btree ("user_account__role_id");
CREATE UNIQUE INDEX one_pending_cash_handover ON gcmb_store."cash_closing_record" USING btree ("cash_closing_handover__account_id") WHERE ("cash_closing_handover__received_at" IS NULL);
CREATE UNIQUE INDEX one_pending_drawer_funding ON gcmb_store."drawer_operation" USING btree ("cash_drawer_funding__account_id") WHERE (("cash_drawer_funding__status")::text = 'REQUESTED'::text);
CREATE INDEX operating_policy_effective ON gcmb_store."effective_rule" USING btree ("operating_policy__policy_key", "operating_policy__effective_from" DESC, "operating_policy__changed_at" DESC) WHERE (kind = 'operating_policy');
CREATE INDEX shift_cash_dispatch_pending ON gcmb_store."drawer_operation" USING btree ("shift_cash_dispatch__branch_id", "shift_cash_dispatch__business_date") WHERE (kind = 'shift_cash_dispatch') AND (("shift_cash_dispatch__status")::text = 'DISCREPANCY'::text);
CREATE INDEX shift_cash_handover_pending ON gcmb_store."drawer_operation" USING btree ("shift_cash_handover__branch_id", "shift_cash_handover__business_date") WHERE (kind = 'shift_cash_handover') AND (("shift_cash_handover__status")::text = 'DISCREPANCY'::text);
CREATE UNIQUE INDEX uq_active_asset_transfer ON gcmb_store."asset_case" USING btree ("asset_transfer__asset_id") WHERE (("asset_transfer__status")::text = ANY (ARRAY[('REQUESTED'::character varying)::text, ('IN_TRANSIT'::character varying)::text]));
CREATE UNIQUE INDEX uq_active_assignment ON gcmb_store."shift_record" USING btree ("shift_assignment__shift_id", "shift_assignment__employee_id") WHERE (("shift_assignment__status")::text = 'CONFIRMED'::text);
CREATE UNIQUE INDEX uq_active_stay ON gcmb_store."room_allocation" USING btree ("room_allocation__booking_id") WHERE (("room_allocation__state")::text = 'OCCUPIED'::text);
CREATE UNIQUE INDEX uq_expense_paid ON gcmb_store."expense_detail" USING btree ("expense_payment__expense_id") WHERE (("expense_payment__status")::text = 'PAID'::text);
CREATE UNIQUE INDEX uq_expense_pending ON gcmb_store."expense_detail" USING btree ("expense_payment__expense_id") WHERE (("expense_payment__status")::text = 'PENDING'::text);
CREATE UNIQUE INDEX uq_room_mr_code ON gcmb_store."room" USING btree ("room__mr_code");
CREATE UNIQUE INDEX uq_salary_paid ON gcmb_store."payroll_disbursement" USING btree ("salary_payment__payroll_entry_id") WHERE (("salary_payment__status")::text = 'PAID'::text);
CREATE UNIQUE INDEX uq_salary_pending ON gcmb_store."payroll_disbursement" USING btree ("salary_payment__payroll_entry_id") WHERE (("salary_payment__status")::text = 'PENDING'::text);
CREATE UNIQUE INDEX uq_stock_receipt_post ON gcmb_store."stock_movement" USING btree ("stock_movement__receipt_line_id") WHERE (("stock_movement__kind")::text = 'RECEIPT'::text);
CREATE UNIQUE INDEX uq_stock_sale_post ON gcmb_store."stock_movement" USING btree ("stock_movement__order_line_id") WHERE (("stock_movement__kind")::text = 'SALE'::text);
CREATE UNIQUE INDEX uq_user_email_ci ON gcmb_store."user_account" USING btree (lower(("user_account__email")::text));
CREATE UNIQUE INDEX uq_user_username_ci ON gcmb_store."user_account" USING btree (lower(("user_account__username")::text));
CREATE UNIQUE INDEX ux_asset_category_global_code ON gcmb_store."catalog_entry" USING btree ("asset_category__code") WHERE ("asset_category__branch_id" IS NULL);

-- 8. Business triggers moved to the physical tables, scoped to their kind
CREATE FUNCTION gcmb_store."guard_attendance_change__attendance"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."attendance"; old_row gcmb."attendance";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'attendance' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'attendance' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."attendance", gcmb_store.unprefix(to_jsonb(NEW), 'attendance')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."attendance", gcmb_store.unprefix(to_jsonb(OLD), 'attendance')); END IF;
  DECLARE r record; s text;
BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF TG_OP<>'INSERT' THEN
    SELECT x.employee_id,t.branch_id,t.work_date INTO r FROM gcmb.shift_assignment x
      JOIN gcmb.scheduled_shift t ON t.id=x.shift_id WHERE x.id=old_row.assignment_id;
    SELECT status INTO s FROM gcmb.attendance_period WHERE id=old_row.period_id FOR SHARE;
    IF s IS DISTINCT FROM 'OPEN' OR gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Closed employee attendance cannot be edited'; END IF;
  END IF;
  IF TG_OP<>'DELETE' THEN
    SELECT x.employee_id,t.branch_id,t.work_date INTO r FROM gcmb.shift_assignment x
      JOIN gcmb.scheduled_shift t ON t.id=x.shift_id WHERE x.id=new_row.assignment_id;
    SELECT status INTO s FROM gcmb.attendance_period WHERE id=new_row.period_id FOR SHARE;
    IF s IS DISTINCT FROM 'OPEN' OR gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Employee attendance month is closed'; END IF;
    IF NOT EXISTS(SELECT 1 FROM gcmb.attendance_period p WHERE p.id=new_row.period_id AND p.branch_id=r.branch_id
      AND p.month=date_trunc('month',r.work_date)::date) THEN RAISE EXCEPTION 'Attendance period does not match shift'; END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END;
END $fn$;
CREATE TRIGGER "attendance_lock" BEFORE INSERT OR DELETE OR UPDATE ON gcmb_store."shift_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_attendance_change__attendance"();
CREATE FUNCTION gcmb_store."guard_attendance_issue_change__attendance_issue"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."attendance_issue"; old_row gcmb."attendance_issue";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'attendance_issue' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'attendance_issue' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."attendance_issue", gcmb_store.unprefix(to_jsonb(NEW), 'attendance_issue')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."attendance_issue", gcmb_store.unprefix(to_jsonb(OLD), 'attendance_issue')); END IF;
  DECLARE r record;
BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF TG_OP<>'INSERT' THEN
    SELECT x.employee_id,s.branch_id,s.work_date INTO r FROM gcmb.attendance a
      JOIN gcmb.shift_assignment x ON x.id=a.assignment_id JOIN gcmb.scheduled_shift s ON s.id=x.shift_id
      WHERE a.id=old_row.attendance_id;
    IF gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Closed employee attendance issues cannot be edited'; END IF;
  END IF;
  IF TG_OP<>'DELETE' THEN
    SELECT x.employee_id,s.branch_id,s.work_date INTO r FROM gcmb.attendance a
      JOIN gcmb.shift_assignment x ON x.id=a.assignment_id JOIN gcmb.scheduled_shift s ON s.id=x.shift_id
      WHERE a.id=new_row.attendance_id;
    IF gcmb.employee_month_closed(r.branch_id,r.employee_id,r.work_date)
      THEN RAISE EXCEPTION 'Employee attendance month is closed'; END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END;
END $fn$;
CREATE TRIGGER "attendance_issue_lock" BEFORE INSERT OR DELETE OR UPDATE ON gcmb_store."shift_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_attendance_issue_change__attendance_issue"();
CREATE FUNCTION gcmb_store."no_reopen_period__attendance_period"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."attendance_period"; old_row gcmb."attendance_period";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'attendance_period' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'attendance_period' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."attendance_period", gcmb_store.unprefix(to_jsonb(NEW), 'attendance_period')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."attendance_period", gcmb_store.unprefix(to_jsonb(OLD), 'attendance_period')); END IF;
  BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Periods are retained'; END IF;
  IF old_row.status IN ('CLOSED','CONFIRMED') THEN RAISE EXCEPTION 'Final period is immutable'; END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "lock_attendance_period" BEFORE DELETE OR UPDATE ON gcmb_store."period_control" FOR EACH ROW EXECUTE FUNCTION gcmb_store."no_reopen_period__attendance_period"();
CREATE FUNCTION gcmb_store."reject_history_mutation__audit_event"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."audit_event"; old_row gcmb."audit_event";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'audit_event' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'audit_event' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."audit_event", gcmb_store.unprefix(to_jsonb(NEW), 'audit_event')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."audit_event", gcmb_store.unprefix(to_jsonb(OLD), 'audit_event')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'audit_event'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_audit" BEFORE DELETE OR UPDATE ON gcmb_store."activity_history" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__audit_event"();
CREATE FUNCTION gcmb_store."require_active_branch__booking"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."booking"; old_row gcmb."booking";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'booking' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'booking' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."booking", gcmb_store.unprefix(to_jsonb(NEW), 'booking')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."booking", gcmb_store.unprefix(to_jsonb(OLD), 'booking')); END IF;
  DECLARE branch_status text;
BEGIN
    SELECT status INTO branch_status FROM gcmb.branch WHERE id=new_row.branch_id FOR SHARE;
    IF branch_status IS DISTINCT FROM 'ACTIVE' THEN
        RAISE EXCEPTION 'Cơ sở đã tạm ngừng hoặc đóng; không được phát sinh nghiệp vụ mới.'
            USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "booking_active_branch" BEFORE INSERT ON gcmb_store."booking" FOR EACH ROW EXECUTE FUNCTION gcmb_store."require_active_branch__booking"();
CREATE FUNCTION gcmb_store."guard_checkout_charge__booking_charge"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."booking_charge"; old_row gcmb."booking_charge";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'booking_charge' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'booking_charge' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."booking_charge", gcmb_store.unprefix(to_jsonb(NEW), 'booking_charge')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."booking_charge", gcmb_store.unprefix(to_jsonb(OLD), 'booking_charge')); END IF;
  DECLARE target uuid;
BEGIN
    IF TG_OP='DELETE' THEN target=old_row.booking_id; ELSE target=new_row.booking_id; END IF;
    PERFORM id FROM gcmb.booking WHERE id=target FOR UPDATE;
    IF EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=target AND status IN ('ISSUED','SETTLED')) THEN
        RAISE EXCEPTION 'Bill đã chốt; không được thay đổi phí hoặc order.' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
END $fn$;
CREATE TRIGGER "checkout_guard_charge" BEFORE INSERT OR DELETE OR UPDATE ON gcmb_store."sale_line" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_checkout_charge__booking_charge"();
CREATE FUNCTION gcmb_store."reject_history_mutation__booking_event"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."booking_event"; old_row gcmb."booking_event";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'booking_event' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'booking_event' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."booking_event", gcmb_store.unprefix(to_jsonb(NEW), 'booking_event')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."booking_event", gcmb_store.unprefix(to_jsonb(OLD), 'booking_event')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'booking_event'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_booking_event" BEFORE DELETE OR UPDATE ON gcmb_store."activity_history" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__booking_event"();
CREATE FUNCTION gcmb_store."enforce_branch_manager_limit__branch_manager_assignment"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."branch_manager_assignment"; old_row gcmb."branch_manager_assignment";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'branch_manager_assignment' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'branch_manager_assignment' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."branch_manager_assignment", gcmb_store.unprefix(to_jsonb(NEW), 'branch_manager_assignment')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."branch_manager_assignment", gcmb_store.unprefix(to_jsonb(OLD), 'branch_manager_assignment')); END IF;
  DECLARE previous_user uuid; manager_count integer;
BEGIN
    PERFORM pg_advisory_xact_lock(1300261013);
    PERFORM id FROM gcmb.branch WHERE id=new_row.branch_id FOR UPDATE;
    IF TG_OP='UPDATE' THEN previous_user := old_row.user_id; END IF;
    SELECT count(*) INTO manager_count FROM gcmb.branch_manager_assignment
        WHERE branch_id=new_row.branch_id AND user_id IS DISTINCT FROM previous_user;
    IF manager_count >= 2 THEN
        RAISE EXCEPTION 'A branch may have at most two managers' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "branch_manager_limit" BEFORE INSERT OR UPDATE ON gcmb_store."assignment" FOR EACH ROW EXECUTE FUNCTION gcmb_store."enforce_branch_manager_limit__branch_manager_assignment"();
CREATE FUNCTION gcmb_store."require_open_financial_period__business_adjustment"() RETURNS trigger LANGUAGE plpgsql SET search_path = gcmb, pg_catalog AS $fn$
DECLARE new_row gcmb."business_adjustment"; old_row gcmb."business_adjustment";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'business_adjustment' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'business_adjustment' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."business_adjustment", gcmb_store.unprefix(to_jsonb(NEW), 'business_adjustment')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."business_adjustment", gcmb_store.unprefix(to_jsonb(OLD), 'business_adjustment')); END IF;
  DECLARE p financial_period%ROWTYPE;
BEGIN
  SELECT * INTO p FROM financial_period WHERE id=new_row.period_id FOR SHARE;
  IF p.id IS NULL OR p.status <> 'OPEN' THEN RAISE EXCEPTION 'Financial period is closed or absent'; END IF;
  IF 'business_adjustment'::name='financial_transaction' THEN
    IF date_trunc('month',new_row.booking_date)::date <> p.month THEN RAISE EXCEPTION 'Posting date does not match financial period'; END IF;
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "business_adjustment_period_guard" BEFORE INSERT ON gcmb_store."ledger_transaction" FOR EACH ROW EXECUTE FUNCTION gcmb_store."require_open_financial_period__business_adjustment"();
CREATE FUNCTION gcmb_store."reject_history_mutation__business_adjustment"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."business_adjustment"; old_row gcmb."business_adjustment";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'business_adjustment' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'business_adjustment' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."business_adjustment", gcmb_store.unprefix(to_jsonb(NEW), 'business_adjustment')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."business_adjustment", gcmb_store.unprefix(to_jsonb(OLD), 'business_adjustment')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'business_adjustment'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_business_adjustment" BEFORE DELETE OR UPDATE ON gcmb_store."ledger_transaction" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__business_adjustment"();
CREATE FUNCTION gcmb_store."protect_cash_handover__cash_closing_handover"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."cash_closing_handover"; old_row gcmb."cash_closing_handover";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'cash_closing_handover' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'cash_closing_handover' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."cash_closing_handover", gcmb_store.unprefix(to_jsonb(NEW), 'cash_closing_handover')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."cash_closing_handover", gcmb_store.unprefix(to_jsonb(OLD), 'cash_closing_handover')); END IF;
  BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Cash handovers are retained'; END IF;
  IF TG_OP='INSERT' THEN
    IF new_row.received_at IS NOT NULL OR NOT EXISTS (
      SELECT 1 FROM gcmb.daily_cash_closing c
      WHERE c.id=new_row.closing_id AND c.account_id=new_row.account_id AND c.status IN ('SUBMITTED','RECONCILED')
    ) THEN RAISE EXCEPTION 'Invalid cash handover'; END IF;
  ELSE
    IF old_row.received_at IS NOT NULL OR new_row.received_at IS NULL OR
      (to_jsonb(new_row)-'received_by'-'received_at') IS DISTINCT FROM
      (to_jsonb(old_row)-'received_by'-'received_at') THEN
      RAISE EXCEPTION 'Cash handover receipt is immutable';
    END IF;
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "cash_handover_history" BEFORE INSERT OR DELETE OR UPDATE ON gcmb_store."cash_closing_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."protect_cash_handover__cash_closing_handover"();
CREATE FUNCTION gcmb_store."guard_till_report_state__cash_closing_report"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."cash_closing_report"; old_row gcmb."cash_closing_report";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'cash_closing_report' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'cash_closing_report' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."cash_closing_report", gcmb_store.unprefix(to_jsonb(NEW), 'cash_closing_report')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."cash_closing_report", gcmb_store.unprefix(to_jsonb(OLD), 'cash_closing_report')); END IF;
  BEGIN
  IF TG_OP='DELETE' OR old_row.state='RECONCILED' THEN RAISE EXCEPTION 'Final till report is immutable'; END IF;
  IF NOT ((old_row.state='SUBMITTED' AND new_row.state IN ('NEEDS_EXPLANATION','RECONCILED') AND new_row.revision=old_row.revision)
    OR (old_row.state='NEEDS_EXPLANATION' AND new_row.state='SUBMITTED' AND new_row.revision=old_row.revision+1))
    OR new_row.closing_id<>old_row.closing_id THEN RAISE EXCEPTION 'Invalid till report transition'; END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "guard_till_state" BEFORE DELETE OR UPDATE ON gcmb_store."cash_closing_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_till_report_state__cash_closing_report"();
CREATE FUNCTION gcmb_store."retain_till_report_history__cash_closing_report_revision"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."cash_closing_report_revision"; old_row gcmb."cash_closing_report_revision";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'cash_closing_report_revision' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'cash_closing_report_revision' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."cash_closing_report_revision", gcmb_store.unprefix(to_jsonb(NEW), 'cash_closing_report_revision')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."cash_closing_report_revision", gcmb_store.unprefix(to_jsonb(OLD), 'cash_closing_report_revision')); END IF;
  BEGIN RAISE EXCEPTION 'Till report history is immutable'; END;
END $fn$;
CREATE TRIGGER "retain_till_revision" BEFORE DELETE OR UPDATE ON gcmb_store."cash_closing_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."retain_till_report_history__cash_closing_report_revision"();
CREATE FUNCTION gcmb_store."retain_till_report_history__cash_closing_revision_evidence"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."cash_closing_revision_evidence"; old_row gcmb."cash_closing_revision_evidence";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'cash_closing_revision_evidence' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'cash_closing_revision_evidence' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."cash_closing_revision_evidence", gcmb_store.unprefix(to_jsonb(NEW), 'cash_closing_revision_evidence')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."cash_closing_revision_evidence", gcmb_store.unprefix(to_jsonb(OLD), 'cash_closing_revision_evidence')); END IF;
  BEGIN RAISE EXCEPTION 'Till report history is immutable'; END;
END $fn$;
CREATE TRIGGER "retain_till_evidence" BEFORE DELETE OR UPDATE ON gcmb_store."cash_closing_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."retain_till_report_history__cash_closing_revision_evidence"();
CREATE FUNCTION gcmb_store."protect_drawer_funding__cash_drawer_funding"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."cash_drawer_funding"; old_row gcmb."cash_drawer_funding";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'cash_drawer_funding' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'cash_drawer_funding' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."cash_drawer_funding", gcmb_store.unprefix(to_jsonb(NEW), 'cash_drawer_funding')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."cash_drawer_funding", gcmb_store.unprefix(to_jsonb(OLD), 'cash_drawer_funding')); END IF;
  BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Drawer funding history is retained'; END IF;
  IF old_row.status<>'REQUESTED' THEN RAISE EXCEPTION 'Settled drawer funding is immutable'; END IF;
  IF new_row.status='REQUESTED' AND old_row.recipient_name IS NULL AND new_row.recipient_name IS NOT NULL
    AND length(trim(new_row.recipient_name))>0 AND length(trim(new_row.recipient_bank_name))>0
    AND new_row.recipient_bank_account ~ '^[A-Za-z0-9]{3,60}$' AND length(trim(new_row.recipient_bank_holder))>0
    AND (to_jsonb(new_row)-ARRAY['recipient_name','recipient_bank_name','recipient_bank_account','recipient_bank_holder'])
      IS NOT DISTINCT FROM
      (to_jsonb(old_row)-ARRAY['recipient_name','recipient_bank_name','recipient_bank_account','recipient_bank_holder']) THEN
    RETURN NEW;
  END IF;
  IF new_row.status NOT IN ('PAID','REJECTED') OR
    (to_jsonb(new_row)-ARRAY['status','processed_by','processed_at','payment_reference','resolution_note',
      'evidence_original_name','evidence_mime_type','evidence_object_key']) IS DISTINCT FROM
    (to_jsonb(old_row)-ARRAY['status','processed_by','processed_at','payment_reference','resolution_note',
      'evidence_original_name','evidence_mime_type','evidence_object_key']) THEN
    RAISE EXCEPTION 'Drawer funding may be settled only once';
  END IF;
  IF new_row.status='PAID' AND (new_row.recipient_name IS NULL OR new_row.recipient_bank_name IS NULL
    OR new_row.recipient_bank_account IS NULL OR new_row.recipient_bank_holder IS NULL
    OR (length(trim(new_row.payment_reference))=0 AND new_row.evidence_object_key IS NULL)) THEN
    RAISE EXCEPTION 'Drawer payment requires recipient and payment reference or evidence';
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "retain_drawer_funding" BEFORE DELETE OR UPDATE ON gcmb_store."drawer_operation" FOR EACH ROW EXECUTE FUNCTION gcmb_store."protect_drawer_funding__cash_drawer_funding"();
CREATE FUNCTION gcmb_store."retain_till_report_history__cash_drawer_remittance"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."cash_drawer_remittance"; old_row gcmb."cash_drawer_remittance";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'cash_drawer_remittance' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'cash_drawer_remittance' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."cash_drawer_remittance", gcmb_store.unprefix(to_jsonb(NEW), 'cash_drawer_remittance')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."cash_drawer_remittance", gcmb_store.unprefix(to_jsonb(OLD), 'cash_drawer_remittance')); END IF;
  BEGIN RAISE EXCEPTION 'Till report history is immutable'; END;
END $fn$;
CREATE TRIGGER "retain_cash_remittance" BEFORE DELETE OR UPDATE ON gcmb_store."drawer_operation" FOR EACH ROW EXECUTE FUNCTION gcmb_store."retain_till_report_history__cash_drawer_remittance"();
CREATE FUNCTION gcmb_store."reject_history_mutation__checkout_cash_reclassification"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."checkout_cash_reclassification"; old_row gcmb."checkout_cash_reclassification";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'checkout_cash_reclassification' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'checkout_cash_reclassification' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."checkout_cash_reclassification", gcmb_store.unprefix(to_jsonb(NEW), 'checkout_cash_reclassification')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."checkout_cash_reclassification", gcmb_store.unprefix(to_jsonb(OLD), 'checkout_cash_reclassification')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'checkout_cash_reclassification'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_checkout_cash_reclassification" BEFORE DELETE OR UPDATE ON gcmb_store."customer_money_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__checkout_cash_reclassification"();
CREATE FUNCTION gcmb_store."protect_submitted_cash_closing__daily_cash_closing"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."daily_cash_closing"; old_row gcmb."daily_cash_closing";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'daily_cash_closing' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'daily_cash_closing' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."daily_cash_closing", gcmb_store.unprefix(to_jsonb(NEW), 'daily_cash_closing')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."daily_cash_closing", gcmb_store.unprefix(to_jsonb(OLD), 'daily_cash_closing')); END IF;
  BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Cash closings are retained'; END IF;
  IF old_row.status IN ('SUBMITTED','RECONCILED') AND
    (to_jsonb(new_row)-'status') IS DISTINCT FROM (to_jsonb(old_row)-'status') THEN
    RAISE EXCEPTION 'Submitted cash closing figures are immutable';
  END IF;
  IF old_row.status='RECONCILED' AND new_row.status<>old_row.status THEN
    RAISE EXCEPTION 'Reconciled cash closing is immutable';
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "cash_closing_history" BEFORE DELETE OR UPDATE ON gcmb_store."cash_closing_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."protect_submitted_cash_closing__daily_cash_closing"();
CREATE FUNCTION gcmb_store."validate_deposit_entry__deposit_entry"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."deposit_entry"; old_row gcmb."deposit_entry";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'deposit_entry' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'deposit_entry' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."deposit_entry", gcmb_store.unprefix(to_jsonb(NEW), 'deposit_entry')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."deposit_entry", gcmb_store.unprefix(to_jsonb(OLD), 'deposit_entry')); END IF;
  DECLARE
  d gcmb.deposit%ROWTYPE;
  bal numeric;
  p gcmb.payment%ROWTYPE;
  f gcmb.refund_request%ROWTYPE;
  bid uuid;
BEGIN
  SELECT * INTO d FROM gcmb.deposit WHERE id = new_row.deposit_id FOR UPDATE;
  IF d.id IS NULL THEN RAISE EXCEPTION 'Missing deposit account'; END IF;

  SELECT COALESCE(SUM(CASE WHEN kind = 'RECEIVE' THEN amount ELSE -amount END), 0)
    INTO bal FROM gcmb.deposit_entry WHERE deposit_id = d.id;

  IF new_row.kind = 'RECEIVE' THEN
    SELECT * INTO p FROM gcmb.payment WHERE id = new_row.payment_id;
    IF p.id IS NULL OR p.purpose <> 'DEPOSIT' OR p.booking_id <> d.booking_id OR p.amount <> new_row.amount THEN
      RAISE EXCEPTION 'Invalid deposit receipt source';
    END IF;
  ELSE
    IF new_row.amount > bal THEN RAISE EXCEPTION 'Deposit over-consumption'; END IF;
    IF new_row.kind = 'APPLY' THEN
      SELECT booking_id INTO bid FROM gcmb.bill WHERE id = new_row.bill_id;
      IF bid IS DISTINCT FROM d.booking_id THEN RAISE EXCEPTION 'Deposit and bill belong to different bookings'; END IF;
    ELSIF new_row.kind = 'REFUND' THEN
      SELECT * INTO f FROM gcmb.refund_request WHERE id = new_row.refund_id;
      IF f.id IS NULL OR f.deposit_id IS DISTINCT FROM d.id OR f.status <> 'PAID' OR f.amount <> new_row.amount THEN
        RAISE EXCEPTION 'Refund is not confirmed or has an invalid source';
      END IF;
    END IF;
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "guard_deposit" BEFORE INSERT ON gcmb_store."customer_money_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."validate_deposit_entry__deposit_entry"();
CREATE FUNCTION gcmb_store."reject_history_mutation__deposit_entry"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."deposit_entry"; old_row gcmb."deposit_entry";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'deposit_entry' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'deposit_entry' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."deposit_entry", gcmb_store.unprefix(to_jsonb(NEW), 'deposit_entry')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."deposit_entry", gcmb_store.unprefix(to_jsonb(OLD), 'deposit_entry')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'deposit_entry'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_deposit_entry" BEFORE DELETE OR UPDATE ON gcmb_store."customer_money_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__deposit_entry"();
CREATE FUNCTION gcmb_store."lock_inactive_employee_account__employee"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."employee"; old_row gcmb."employee";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'employee' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'employee' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."employee", gcmb_store.unprefix(to_jsonb(NEW), 'employee')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."employee", gcmb_store.unprefix(to_jsonb(OLD), 'employee')); END IF;
  BEGIN
    IF new_row.status <> 'ACTIVE' AND new_row.user_id IS NOT NULL THEN
        UPDATE gcmb.user_account SET status='REVOKED' WHERE id=new_row.user_id;
        UPDATE gcmb.auth_token SET revoked_at=CURRENT_TIMESTAMP
            WHERE user_id=new_row.user_id AND revoked_at IS NULL;
    END IF;
    RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "employee_account_status" AFTER INSERT OR UPDATE OF "employee__status", "employee__user_id" ON gcmb_store."employee" FOR EACH ROW EXECUTE FUNCTION gcmb_store."lock_inactive_employee_account__employee"();
CREATE FUNCTION gcmb_store."retain_employee_closing__employee_attendance_closing"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."employee_attendance_closing"; old_row gcmb."employee_attendance_closing";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'employee_attendance_closing' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'employee_attendance_closing' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."employee_attendance_closing", gcmb_store.unprefix(to_jsonb(NEW), 'employee_attendance_closing')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."employee_attendance_closing", gcmb_store.unprefix(to_jsonb(OLD), 'employee_attendance_closing')); END IF;
  BEGIN RAISE EXCEPTION 'Closed employee attendance history is immutable'; END;
END $fn$;
CREATE TRIGGER "retain_employee_closing" BEFORE DELETE OR UPDATE ON gcmb_store."period_control" FOR EACH ROW EXECUTE FUNCTION gcmb_store."retain_employee_closing__employee_attendance_closing"();
CREATE FUNCTION gcmb_store."reject_history_mutation__expense_approval"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."expense_approval"; old_row gcmb."expense_approval";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'expense_approval' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'expense_approval' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."expense_approval", gcmb_store.unprefix(to_jsonb(NEW), 'expense_approval')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."expense_approval", gcmb_store.unprefix(to_jsonb(OLD), 'expense_approval')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'expense_approval'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_expense_approval" BEFORE DELETE OR UPDATE ON gcmb_store."expense_detail" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__expense_approval"();
CREATE FUNCTION gcmb_store."guard_checkout_charge__fb_order"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."fb_order"; old_row gcmb."fb_order";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'fb_order' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'fb_order' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."fb_order", gcmb_store.unprefix(to_jsonb(NEW), 'fb_order')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."fb_order", gcmb_store.unprefix(to_jsonb(OLD), 'fb_order')); END IF;
  DECLARE target uuid;
BEGIN
    IF TG_OP='DELETE' THEN target=old_row.booking_id; ELSE target=new_row.booking_id; END IF;
    PERFORM id FROM gcmb.booking WHERE id=target FOR UPDATE;
    IF EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=target AND status IN ('ISSUED','SETTLED')) THEN
        RAISE EXCEPTION 'Bill đã chốt; không được thay đổi phí hoặc order.' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
END $fn$;
CREATE TRIGGER "checkout_guard_order_header" BEFORE INSERT OR DELETE OR UPDATE ON gcmb_store."fb_order" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_checkout_charge__fb_order"();
CREATE FUNCTION gcmb_store."validate_financial_entry__financial_entry"() RETURNS trigger LANGUAGE plpgsql SET search_path = gcmb, pg_catalog AS $fn$
DECLARE new_row gcmb."financial_entry"; old_row gcmb."financial_entry";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'financial_entry' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'financial_entry' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."financial_entry", gcmb_store.unprefix(to_jsonb(NEW), 'financial_entry')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."financial_entry", gcmb_store.unprefix(to_jsonb(OLD), 'financial_entry')); END IF;
  DECLARE p financial_period%ROWTYPE; t financial_transaction%ROWTYPE; a financial_account%ROWTYPE;
BEGIN
  SELECT * INTO t FROM financial_transaction WHERE id=new_row.transaction_id;
  SELECT * INTO p FROM financial_period WHERE id=t.period_id FOR SHARE;
  SELECT * INTO a FROM financial_account WHERE id=new_row.account_id;
  IF p.id IS NULL OR p.status <> 'OPEN' THEN RAISE EXCEPTION 'Cannot add entries to a closed period'; END IF;
  IF a.branch_id IS NOT NULL AND new_row.branch_id IS DISTINCT FROM a.branch_id THEN
    RAISE EXCEPTION 'Entry attribution does not match account branch';
  END IF;
  IF t.kind='PAYMENT' AND NOT EXISTS (SELECT 1 FROM payment WHERE id=t.payment_id AND branch_id=new_row.branch_id) THEN
    RAISE EXCEPTION 'Customer collection must retain originating branch';
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "financial_entry_guard" BEFORE INSERT ON gcmb_store."financial_entry" FOR EACH ROW EXECUTE FUNCTION gcmb_store."validate_financial_entry__financial_entry"();
CREATE FUNCTION gcmb_store."reject_history_mutation__financial_entry"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."financial_entry"; old_row gcmb."financial_entry";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'financial_entry' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'financial_entry' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."financial_entry", gcmb_store.unprefix(to_jsonb(NEW), 'financial_entry')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."financial_entry", gcmb_store.unprefix(to_jsonb(OLD), 'financial_entry')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'financial_entry'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_financial_entry" BEFORE DELETE OR UPDATE ON gcmb_store."financial_entry" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__financial_entry"();
CREATE FUNCTION gcmb_store."guard_financial_period_change__financial_period"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."financial_period"; old_row gcmb."financial_period";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'financial_period' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'financial_period' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."financial_period", gcmb_store.unprefix(to_jsonb(NEW), 'financial_period')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."financial_period", gcmb_store.unprefix(to_jsonb(OLD), 'financial_period')); END IF;
  BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Periods are retained';
    END IF;
    IF old_row.status = 'CLOSED' AND (
        new_row.status <> 'OPEN' OR new_row.closed_by IS NOT NULL OR new_row.closed_at IS NOT NULL
        OR new_row.close_note <> '' OR new_row.id IS DISTINCT FROM old_row.id
        OR new_row.month IS DISTINCT FROM old_row.month OR new_row.created_at IS DISTINCT FROM old_row.created_at
    ) THEN
        RAISE EXCEPTION 'A closed financial period can only be reopened';
    END IF;
    RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "lock_financial_period" BEFORE DELETE OR UPDATE ON gcmb_store."period_control" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_financial_period_change__financial_period"();
CREATE FUNCTION gcmb_store."require_open_financial_period__financial_transaction"() RETURNS trigger LANGUAGE plpgsql SET search_path = gcmb, pg_catalog AS $fn$
DECLARE new_row gcmb."financial_transaction"; old_row gcmb."financial_transaction";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'financial_transaction' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'financial_transaction' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."financial_transaction", gcmb_store.unprefix(to_jsonb(NEW), 'financial_transaction')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."financial_transaction", gcmb_store.unprefix(to_jsonb(OLD), 'financial_transaction')); END IF;
  DECLARE p financial_period%ROWTYPE;
BEGIN
  SELECT * INTO p FROM financial_period WHERE id=new_row.period_id FOR SHARE;
  IF p.id IS NULL OR p.status <> 'OPEN' THEN RAISE EXCEPTION 'Financial period is closed or absent'; END IF;
  IF 'financial_transaction'::name='financial_transaction' THEN
    IF date_trunc('month',new_row.booking_date)::date <> p.month THEN RAISE EXCEPTION 'Posting date does not match financial period'; END IF;
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "financial_period_guard" BEFORE INSERT ON gcmb_store."ledger_transaction" FOR EACH ROW EXECUTE FUNCTION gcmb_store."require_open_financial_period__financial_transaction"();
CREATE FUNCTION gcmb_store."reject_history_mutation__financial_transaction"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."financial_transaction"; old_row gcmb."financial_transaction";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'financial_transaction' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'financial_transaction' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."financial_transaction", gcmb_store.unprefix(to_jsonb(NEW), 'financial_transaction')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."financial_transaction", gcmb_store.unprefix(to_jsonb(OLD), 'financial_transaction')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'financial_transaction'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_financial_transaction" BEFORE DELETE OR UPDATE ON gcmb_store."ledger_transaction" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__financial_transaction"();
CREATE FUNCTION gcmb_store."guard_checkout_charge__order_line"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."order_line"; old_row gcmb."order_line";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'order_line' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'order_line' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."order_line", gcmb_store.unprefix(to_jsonb(NEW), 'order_line')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."order_line", gcmb_store.unprefix(to_jsonb(OLD), 'order_line')); END IF;
  DECLARE target uuid;
BEGIN
    IF TG_OP='DELETE' THEN target=old_row.booking_id; ELSE target=new_row.booking_id; END IF;
    PERFORM id FROM gcmb.booking WHERE id=target FOR UPDATE;
    IF EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=target AND status IN ('ISSUED','SETTLED')) THEN
        RAISE EXCEPTION 'Bill đã chốt; không được thay đổi phí hoặc order.' USING ERRCODE='23514';
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END;
END $fn$;
CREATE TRIGGER "checkout_guard_order" BEFORE INSERT OR DELETE OR UPDATE ON gcmb_store."sale_line" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_checkout_charge__order_line"();
CREATE FUNCTION gcmb_store."reject_history_mutation__payment"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."payment"; old_row gcmb."payment";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'payment' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'payment' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."payment", gcmb_store.unprefix(to_jsonb(NEW), 'payment')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."payment", gcmb_store.unprefix(to_jsonb(OLD), 'payment')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'payment'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_payment" BEFORE DELETE OR UPDATE ON gcmb_store."customer_money_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__payment"();
CREATE FUNCTION gcmb_store."validate_customer_payment__payment"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."payment"; old_row gcmb."payment";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'payment' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'payment' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."payment", gcmb_store.unprefix(to_jsonb(NEW), 'payment')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."payment", gcmb_store.unprefix(to_jsonb(OLD), 'payment')); END IF;
  DECLARE
  r gcmb.payment_request%ROWTYPE;
  b gcmb.bank_transaction%ROWTYPE;
BEGIN
  IF new_row.method = 'BANK_TRANSFER' THEN
    SELECT * INTO r FROM gcmb.payment_request WHERE id = new_row.request_id FOR UPDATE;
    SELECT * INTO b FROM gcmb.bank_transaction WHERE id = new_row.bank_transaction_id FOR UPDATE;
    IF r.id IS NULL OR b.id IS NULL OR r.status <> 'PENDING' OR b.match_status <> 'UNMATCHED'
       OR b.direction <> 'IN' OR b.account_id <> r.account_id OR b.amount <> r.expected_amount
       OR new_row.amount <> r.expected_amount OR new_row.purpose <> r.purpose
       OR new_row.booking_id <> r.booking_id OR new_row.branch_id <> r.branch_id
       OR new_row.bill_id IS DISTINCT FROM r.bill_id THEN
      RAISE EXCEPTION 'Invalid, duplicated or mismatched payment';
    END IF;
    UPDATE gcmb.payment_request SET status = 'SETTLED' WHERE id = r.id;
    UPDATE gcmb.bank_transaction SET match_status = 'MATCHED' WHERE id = b.id;
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "validate_payment" BEFORE INSERT ON gcmb_store."customer_money_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."validate_customer_payment__payment"();
CREATE FUNCTION gcmb_store."protect_payroll_period__payroll_period"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."payroll_period"; old_row gcmb."payroll_period";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'payroll_period' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'payroll_period' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."payroll_period", gcmb_store.unprefix(to_jsonb(NEW), 'payroll_period')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."payroll_period", gcmb_store.unprefix(to_jsonb(OLD), 'payroll_period')); END IF;
  BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Payroll periods are retained'; END IF;
  IF old_row.status='CONFIRMED' AND ((to_jsonb(new_row)-'version') IS DISTINCT FROM (to_jsonb(old_row)-'version') OR new_row.version<>old_row.version+1) THEN
    RAISE EXCEPTION 'Confirmed payroll approval is immutable';
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "lock_payroll_period" BEFORE DELETE OR UPDATE ON gcmb_store."period_control" FOR EACH ROW EXECUTE FUNCTION gcmb_store."protect_payroll_period__payroll_period"();
CREATE FUNCTION gcmb_store."require_active_branch__room"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."room"; old_row gcmb."room";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'room' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'room' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."room", gcmb_store.unprefix(to_jsonb(NEW), 'room')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."room", gcmb_store.unprefix(to_jsonb(OLD), 'room')); END IF;
  DECLARE branch_status text;
BEGIN
    SELECT status INTO branch_status FROM gcmb.branch WHERE id=new_row.branch_id FOR SHARE;
    IF branch_status IS DISTINCT FROM 'ACTIVE' THEN
        RAISE EXCEPTION 'Cơ sở đã tạm ngừng hoặc đóng; không được phát sinh nghiệp vụ mới.'
            USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "room_active_branch" BEFORE INSERT OR UPDATE ON gcmb_store."room" FOR EACH ROW EXECUTE FUNCTION gcmb_store."require_active_branch__room"();
CREATE FUNCTION gcmb_store."guard_checkout_allocation__room_allocation"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."room_allocation"; old_row gcmb."room_allocation";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'room_allocation' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'room_allocation' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."room_allocation", gcmb_store.unprefix(to_jsonb(NEW), 'room_allocation')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."room_allocation", gcmb_store.unprefix(to_jsonb(OLD), 'room_allocation')); END IF;
  BEGIN
    PERFORM id FROM gcmb.booking WHERE id=new_row.booking_id FOR UPDATE;
    IF EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=new_row.booking_id AND status IN ('ISSUED','SETTLED'))
       AND NOT (TG_OP='UPDATE' AND new_row.state='FINISHED' AND
           EXISTS(SELECT 1 FROM gcmb.bill WHERE booking_id=new_row.booking_id AND status='SETTLED')) THEN
        RAISE EXCEPTION 'Booking đang checkout; không được đổi phòng hoặc gia hạn.' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "checkout_guard_allocation" BEFORE INSERT OR UPDATE ON gcmb_store."room_allocation" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_checkout_allocation__room_allocation"();
CREATE FUNCTION gcmb_store."guard_employee_closed_shift__scheduled_shift"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."scheduled_shift"; old_row gcmb."scheduled_shift";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'scheduled_shift' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'scheduled_shift' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."scheduled_shift", gcmb_store.unprefix(to_jsonb(NEW), 'scheduled_shift')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."scheduled_shift", gcmb_store.unprefix(to_jsonb(OLD), 'scheduled_shift')); END IF;
  BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF EXISTS(SELECT 1 FROM gcmb.shift_assignment x WHERE x.shift_id=old_row.id
    AND gcmb.employee_month_closed(old_row.branch_id,x.employee_id,old_row.work_date)) THEN
    IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Shift has finalized attendance'; END IF;
    IF new_row.branch_id<>old_row.branch_id OR new_row.work_date<>old_row.work_date OR new_row.template_id<>old_row.template_id
      OR new_row.starts_at<>old_row.starts_at OR new_row.ends_at<>old_row.ends_at OR new_row.status='CANCELLED'
      THEN RAISE EXCEPTION 'Shift with finalized attendance is immutable'; END IF;
  END IF;
  IF TG_OP='DELETE' THEN RETURN OLD; END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "employee_closed_shift" BEFORE DELETE OR UPDATE ON gcmb_store."shift_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_employee_closed_shift__scheduled_shift"();
CREATE FUNCTION gcmb_store."guard_closed_employee_assignment__shift_assignment"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."shift_assignment"; old_row gcmb."shift_assignment";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'shift_assignment' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'shift_assignment' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."shift_assignment", gcmb_store.unprefix(to_jsonb(NEW), 'shift_assignment')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."shift_assignment", gcmb_store.unprefix(to_jsonb(OLD), 'shift_assignment')); END IF;
  DECLARE s record;
BEGIN
  PERFORM pg_advisory_xact_lock(1300261013);
  IF TG_OP<>'INSERT' THEN
    SELECT branch_id,work_date INTO s FROM gcmb.scheduled_shift WHERE id=old_row.shift_id;
    IF gcmb.employee_month_closed(s.branch_id,old_row.employee_id,s.work_date)
      THEN RAISE EXCEPTION 'Closed employee assignments cannot change'; END IF;
  END IF;
  IF TG_OP<>'DELETE' THEN
    SELECT branch_id,work_date INTO s FROM gcmb.scheduled_shift WHERE id=new_row.shift_id;
    IF gcmb.employee_month_closed(s.branch_id,new_row.employee_id,s.work_date)
      THEN RAISE EXCEPTION 'Employee cannot receive new shifts in a closed month'; END IF;
    RETURN NEW;
  END IF;
  RETURN OLD;
END;
END $fn$;
CREATE TRIGGER "closed_employee_assignment" BEFORE INSERT OR DELETE OR UPDATE ON gcmb_store."shift_record" FOR EACH ROW EXECUTE FUNCTION gcmb_store."guard_closed_employee_assignment__shift_assignment"();
CREATE FUNCTION gcmb_store."protect_shift_cash_handover__shift_cash_dispatch"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."shift_cash_dispatch"; old_row gcmb."shift_cash_dispatch";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'shift_cash_dispatch' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'shift_cash_dispatch' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."shift_cash_dispatch", gcmb_store.unprefix(to_jsonb(NEW), 'shift_cash_dispatch')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."shift_cash_dispatch", gcmb_store.unprefix(to_jsonb(OLD), 'shift_cash_dispatch')); END IF;
  BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Cash handover history is retained'; END IF;
  IF old_row.status<>'DISCREPANCY' OR new_row.status<>'RESOLVED' OR
    (to_jsonb(new_row)-ARRAY['status','resolved_by','resolved_at','resolution','variance']) IS DISTINCT FROM
    (to_jsonb(old_row)-ARRAY['status','resolved_by','resolved_at','resolution','variance']) THEN
    RAISE EXCEPTION 'Only the resolution of a discrepant handover may change';
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "retain_shift_cash_dispatch" BEFORE DELETE OR UPDATE ON gcmb_store."drawer_operation" FOR EACH ROW EXECUTE FUNCTION gcmb_store."protect_shift_cash_handover__shift_cash_dispatch"();
CREATE FUNCTION gcmb_store."protect_shift_cash_handover__shift_cash_handover"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."shift_cash_handover"; old_row gcmb."shift_cash_handover";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'shift_cash_handover' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'shift_cash_handover' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."shift_cash_handover", gcmb_store.unprefix(to_jsonb(NEW), 'shift_cash_handover')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."shift_cash_handover", gcmb_store.unprefix(to_jsonb(OLD), 'shift_cash_handover')); END IF;
  BEGIN
  IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Cash handover history is retained'; END IF;
  IF old_row.status<>'DISCREPANCY' OR new_row.status<>'RESOLVED' OR
    (to_jsonb(new_row)-ARRAY['status','resolved_by','resolved_at','resolution','variance']) IS DISTINCT FROM
    (to_jsonb(old_row)-ARRAY['status','resolved_by','resolved_at','resolution','variance']) THEN
    RAISE EXCEPTION 'Only the resolution of a discrepant handover may change';
  END IF;
  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "retain_shift_cash_handover" BEFORE DELETE OR UPDATE ON gcmb_store."drawer_operation" FOR EACH ROW EXECUTE FUNCTION gcmb_store."protect_shift_cash_handover__shift_cash_handover"();
CREATE FUNCTION gcmb_store."reject_history_mutation__stock_movement"() RETURNS trigger LANGUAGE plpgsql AS $fn$
DECLARE new_row gcmb."stock_movement"; old_row gcmb."stock_movement";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'stock_movement' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'stock_movement' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."stock_movement", gcmb_store.unprefix(to_jsonb(NEW), 'stock_movement')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."stock_movement", gcmb_store.unprefix(to_jsonb(OLD), 'stock_movement')); END IF;
  BEGIN
  RAISE EXCEPTION 'Append-only table %: create an explicit correction instead', 'stock_movement'::name;
END;
END $fn$;
CREATE TRIGGER "immutable_stock_movement" BEFORE DELETE OR UPDATE ON gcmb_store."stock_movement" FOR EACH ROW EXECUTE FUNCTION gcmb_store."reject_history_mutation__stock_movement"();
CREATE FUNCTION gcmb_store."post_stock_movement__stock_movement"() RETURNS trigger LANGUAGE plpgsql SET search_path = pg_catalog AS $fn$
DECLARE new_row gcmb."stock_movement"; old_row gcmb."stock_movement";
BEGIN
  IF TG_OP = 'DELETE' THEN
    IF OLD.kind <> 'stock_movement' THEN RETURN OLD; END IF;
  ELSIF NEW.kind <> 'stock_movement' THEN RETURN NEW; END IF;
  IF TG_OP <> 'DELETE' THEN new_row := jsonb_populate_record(NULL::gcmb."stock_movement", gcmb_store.unprefix(to_jsonb(NEW), 'stock_movement')); END IF;
  IF TG_OP <> 'INSERT' THEN old_row := jsonb_populate_record(NULL::gcmb."stock_movement", gcmb_store.unprefix(to_jsonb(OLD), 'stock_movement')); END IF;
  DECLARE
  q numeric;
  src record;
BEGIN
  SELECT quantity INTO q
    FROM gcmb.stock_balance
    WHERE inventory_item_id = new_row.inventory_item_id
    FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Create stock_balance=0 before first movement';
  END IF;

  IF q <> new_row.quantity_before
      OR new_row.quantity_after <> q + new_row.quantity_delta
      OR new_row.quantity_after < 0 THEN
    RAISE EXCEPTION 'Stale or negative stock movement';
  END IF;

  IF new_row.kind = 'RECEIPT' THEN
    SELECT l.inventory_item_id, l.quantity, r.status INTO src
      FROM gcmb.stock_receipt_line l
      JOIN gcmb.stock_receipt r ON r.id = l.receipt_id
      WHERE l.id = new_row.receipt_line_id;

    IF NOT FOUND
        OR src.inventory_item_id <> new_row.inventory_item_id
        OR src.quantity <> new_row.quantity_delta
        OR src.status <> 'POSTED' THEN
      RAISE EXCEPTION 'Invalid stock receipt source';
    END IF;
  ELSIF new_row.kind = 'SALE' THEN
    SELECT m.inventory_item_id, l.quantity, o.status, i.tracking_mode INTO src
      FROM gcmb.order_line l
      JOIN gcmb.fb_order o ON o.id = l.order_id
      JOIN gcmb.menu_item m ON m.id = l.menu_item_id
      JOIN gcmb.inventory_item i ON i.id = m.inventory_item_id
      WHERE l.id = new_row.order_line_id;

    IF NOT FOUND
        OR src.inventory_item_id <> new_row.inventory_item_id
        OR -src.quantity <> new_row.quantity_delta
        OR src.status NOT IN ('ACCEPTED', 'SERVED')
        OR src.tracking_mode <> 'AUTO_ON_SALE' THEN
      RAISE EXCEPTION 'Invalid stock sale source';
    END IF;
  END IF;

  UPDATE gcmb.stock_balance
    SET quantity = new_row.quantity_after, version = version + 1
    WHERE inventory_item_id = new_row.inventory_item_id;

  RETURN NEW;
END;
END $fn$;
CREATE TRIGGER "stock_post" BEFORE INSERT ON gcmb_store."stock_movement" FOR EACH ROW EXECUTE FUNCTION gcmb_store."post_stock_movement__stock_movement"();
DROP FUNCTION gcmb."guard_attendance_change"(), gcmb."guard_attendance_issue_change"(), gcmb."no_reopen_period"(), gcmb."reject_history_mutation"(), gcmb."require_active_branch"(), gcmb."guard_checkout_charge"(), gcmb."enforce_branch_manager_limit"(), gcmb."require_open_financial_period"(), gcmb."protect_cash_handover"(), gcmb."guard_till_report_state"(), gcmb."retain_till_report_history"(), gcmb."protect_drawer_funding"(), gcmb."protect_submitted_cash_closing"(), gcmb."validate_deposit_entry"(), gcmb."lock_inactive_employee_account"(), gcmb."retain_employee_closing"(), gcmb."validate_financial_entry"(), gcmb."guard_financial_period_change"(), gcmb."validate_customer_payment"(), gcmb."protect_payroll_period"(), gcmb."guard_checkout_allocation"(), gcmb."guard_employee_closed_shift"(), gcmb."guard_closed_employee_assignment"(), gcmb."protect_shift_cash_handover"(), gcmb."post_stock_movement"();

-- 9. Reporting views recreated unchanged
CREATE VIEW gcmb."cash_handover_movement" AS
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
CREATE VIEW gcmb."daily_till_movement" AS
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
CREATE VIEW gcmb."drawer_funding_movement" AS
SELECT (id)::text AS id,
    account_id,
    processed_at AS "time",
    amount,
    'DRAWER_FUNDING'::text AS kind,
    ('Cấp tiền két - '::text || (code)::text) AS description
   FROM gcmb.cash_drawer_funding
  WHERE ((status)::text = 'PAID'::text);
CREATE VIEW gcmb."v_account_balance" AS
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
CREATE VIEW gcmb."v_bill_balance" AS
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
CREATE VIEW gcmb."v_cash_variance_alert" AS
SELECT id,
    branch_id,
    business_date,
    variance,
    explanation,
    status
   FROM gcmb.daily_cash_closing
  WHERE ((variance <> (0)::numeric) AND ((status)::text <> 'RECONCILED'::text));
CREATE VIEW gcmb."v_deposit_balance" AS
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
CREATE VIEW gcmb."v_expense_recognition" AS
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

-- 10. Final check: 39 physical tables remain in the business schemas.
DO $$
BEGIN
  IF (SELECT count(*) FROM pg_class WHERE relkind = 'r' AND relnamespace IN ('gcmb'::regnamespace, 'gcmb_store'::regnamespace)) <> 39 THEN
    RAISE EXCEPTION 'Expected 39 physical tables after consolidation';
  END IF;
END $$;

-- 11. Fresh planner statistics; without them report queries pick poor plans on the new tables.
ANALYZE gcmb_store."branch", gcmb_store."access_catalog", gcmb_store."assignment", gcmb_store."user_account", gcmb_store."employee", gcmb_store."security_record", gcmb_store."activity_history", gcmb_store."file_record", gcmb_store."catalog_entry", gcmb_store."room", gcmb_store."price_offer", gcmb_store."offer_item", gcmb_store."booking", gcmb_store."room_allocation", gcmb_store."sale_line", gcmb_store."customer_money_record", gcmb_store."recipient_event", gcmb_store."product", gcmb_store."fb_order", gcmb_store."stock_document", gcmb_store."stock_movement", gcmb_store."asset", gcmb_store."asset_case", gcmb_store."shift_record", gcmb_store."period_control", gcmb_store."effective_rule", gcmb_store."payroll_calculation", gcmb_store."payroll_disbursement", gcmb_store."financial_account", gcmb_store."bank_transaction", gcmb_store."cash_closing_record", gcmb_store."drawer_operation", gcmb_store."fund_transfer_record", gcmb_store."expense_record", gcmb_store."expense_detail", gcmb_store."ledger_transaction", gcmb_store."financial_entry", gcmb_store."report_io", gcmb_store."equipment_asset_code_counter";
