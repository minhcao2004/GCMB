# Table Definitions

GCMB Report 4 · PostgreSQL V86

GCMB V86 stores 39 physical tables in gcmb_store. The definitions below cover all 1,189 physical columns and 314 foreign-key constraints. The compatibility views in gcmb expose 112 business record types.

The kind column selects the relevant set of business columns. For example, gcmb_store.booking records with kind = 'bill' are exposed by gcmb.bill. The logical bill.booking_id is stored as bill__booking_id. The physical design enforces identity through unique indexes. Column types and key endpoints use the PostgreSQL catalog names.

## Column rules

- **NN** PostgreSQL NOT NULL on the physical column.
- **REQ** Non-null value required for the column's record kind by its lab_required CHECK.
- **UK** Column participates in a unique index. A unique index can use a single column, a composite key, an expression or a predicate.
- **FK** Column participates in a foreign key. Read the key's full source and target column lists in the relationship table.
- **CHECK** Column participates in the record-kind list or a business validation CHECK.
- **EXCL** Column participates in an exclusion constraint.

See [schema-v86.md](schema-v86.md) for exact CHECK and index definitions and foreign-key actions.

## 3.4.1 FE-01 System Configuration Management

Holds branches, accounts, access grants, room configuration, prices and combo items. Shared histories, security records and attachment metadata also serve other features.

### 3.4.1.1 branch

Defines a branch and its operating status, contact details and timezone. Bookings, rooms, staff assignments and financial records use the branch as their operating scope.

**Record types and views** `branch`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `branch__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `branch__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `branch__name` | `character varying(200)` | REQ | Display name. |
| `branch__address` | `text` | REQ | Address. |
| `branch__phone` | `character varying(30)` | — | Phone number. |
| `branch__timezone` | `character varying(60)` | REQ | Time zone. |
| `branch__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `branch__opened_on` | `date` | CHECK | Opening date. |
| `branch__closed_on` | `date` | CHECK | Closing date. |
| `branch__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `branch__notes` | `text` | REQ | Notes. |
| `branch__status_reason` | `text` | REQ | Reason for the current status. |
| `branch__updated_at` | `timestamp with time zone` | REQ | Timestamp of the latest update. |

### 3.4.1.2 access_catalog

Stores application roles and permissions. Account roles and role–permission grants point to the corresponding kinds in this table.

**Record types and views** `permission`, `role`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `role__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `role__code` | `character varying(60)` | REQ, UK, CHECK | Business code used to identify the record. |
| `role__name` | `character varying(200)` | REQ | Display name. |
| `role__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `permission__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `permission__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `permission__name` | `character varying(200)` | REQ | Display name. |
| `permission__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

### 3.4.1.3 assignment

Stores role–permission grants, manager–branch links and employee branch assignments. Each kind has its own grant or assignment key.

**Record types and views** `branch_manager_assignment`, `employee_assignment`, `role_permission`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `role_permission__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `role_permission__role_id` | `uuid` | REQ, UK, FK | Role. |
| `role_permission__permission_id` | `uuid` | REQ, UK, FK | Identifier of the associated permission. |
| `role_permission__scope` | `character varying(20)` | REQ, CHECK | Organizational scope at which the role grants this permission. |
| `role_permission__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `branch_manager_assignment__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `branch_manager_assignment__user_id` | `uuid` | REQ, UK, FK | Branch manager. |
| `branch_manager_assignment__assigned_by` | `uuid` | REQ, FK | User who made the assignment. |
| `branch_manager_assignment__assigned_at` | `timestamp with time zone` | REQ | Assignment timestamp. |
| `employee_assignment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `employee_assignment__employee_id` | `uuid` | REQ, FK, EXCL | Identifier of the associated employee. |
| `employee_assignment__branch_id` | `uuid` | REQ, FK, EXCL | Operating branch associated with the record. |
| `employee_assignment__valid_from` | `timestamp with time zone` | REQ, CHECK | Start of the period during which this record applies. |
| `employee_assignment__valid_to` | `timestamp with time zone` | CHECK | End of the period during which this record applies. |
| `employee_assignment__is_branch_manager` | `boolean` | REQ | Whether this record is marked as branch manager. |
| `employee_assignment__assigned_by` | `uuid` | REQ, FK | User who performed the assigned action. |
| `employee_assignment__reason` | `text` | — | Business reason recorded for the action. |
| `employee_assignment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `employee_assignment__assigned_by` | `user_account(user_account__id)` | `employee_assignment_assigned_by_fkey` |
| `employee_assignment__branch_id` | `branch(branch__id)` | `employee_assignment_branch_id_fkey` |
| `employee_assignment__employee_id` | `employee(employee__id)` | `employee_assignment_employee_id_fkey` |
| `branch_manager_assignment__assigned_by` | `user_account(user_account__id)` | `fk_branch_manager_assignment_assigner` |
| `branch_manager_assignment__branch_id` | `branch(branch__id)` | `fk_branch_manager_assignment_branch` |
| `branch_manager_assignment__user_id` | `user_account(user_account__id)` | `fk_branch_manager_assignment_user` |
| `role_permission__permission_id` | `access_catalog(permission__id)` | `role_permission_permission_id_fkey` |
| `role_permission__role_id` | `access_catalog(role__id)` | `role_permission_role_id_fkey` |

### 3.4.1.4 user_account

Stores login identity and password verification data, the assigned role, and the optional default operating branch.

**Record types and views** `user_account`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `user_account__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `user_account__username` | `character varying(100)` | REQ, UK | Login username. |
| `user_account__email` | `character varying(254)` | REQ, UK | Email address. |
| `user_account__password_hash` | `text` | REQ | Hash used to verify the account password. |
| `user_account__role_id` | `uuid` | REQ, FK | Role. |
| `user_account__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `user_account__failed_login_count` | `integer` | REQ, CHECK | Number of failed login attempts. |
| `user_account__locked_until` | `timestamp with time zone` | — | Account unlock time. |
| `user_account__last_login_at` | `timestamp with time zone` | — | Most recent login. |
| `user_account__password_changed_at` | `timestamp with time zone` | — | Most recent password change. |
| `user_account__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `user_account__branch_id` | `uuid` | FK | Operating branch associated with the record. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `user_account__branch_id` | `branch(branch__id)` | `user_account_branch_id_fkey` |
| `user_account__role_id` | `access_catalog(role__id)` | `user_account_role_id_fkey` |

### 3.4.1.5 security_record

Stores authentication tokens, rate-limit state and QR sessions for rooms. Room QR sessions link guest F&B access to the active room allocation.

**Record types and views** `auth_rate_limit`, `auth_token`, `room_qr_session`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `auth_token__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `auth_token__user_id` | `uuid` | REQ, FK | Account that owns the token. |
| `auth_token__token_hash` | `text` | REQ, UK | Hash of the issued token. |
| `auth_token__kind` | `character varying(20)` | REQ, CHECK | Business classification used by the workflow. |
| `auth_token__expires_at` | `timestamp with time zone` | REQ, CHECK | Expiration timestamp. |
| `auth_token__used_at` | `timestamp with time zone` | — | Timestamp when used. |
| `auth_token__revoked_at` | `timestamp with time zone` | — | Timestamp when revoked. |
| `auth_token__created_at` | `timestamp with time zone` | REQ, CHECK | Timestamp when the record was created. |
| `auth_token__code_hash` | `text` | — | Hash used to verify the authentication code. |
| `auth_token__failed_attempts` | `integer` | REQ, CHECK | Number of failed verification attempts. |
| `auth_token__selected_branch_id` | `uuid` | FK | Identifier of the associated selected branch. |
| `auth_rate_limit__bucket_key` | `character varying(100)` | REQ, UK | Rate-limit bucket key. |
| `auth_rate_limit__window_start` | `timestamp with time zone` | REQ | Start of the rate-limit window. |
| `auth_rate_limit__attempts` | `integer` | REQ, CHECK | Number of attempts. |
| `room_qr_session__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `room_qr_session__booking_id` | `uuid` | REQ, FK | Identifier of the associated booking. |
| `room_qr_session__allocation_id` | `uuid` | REQ, FK | Identifier of the associated allocation. |
| `room_qr_session__token_hash` | `text` | REQ, UK | Hash of the issued token. |
| `room_qr_session__expires_at` | `timestamp with time zone` | REQ, CHECK | Timestamp of the expires event. |
| `room_qr_session__revoked_at` | `timestamp with time zone` | — | Timestamp of the revoked event. |
| `room_qr_session__created_at` | `timestamp with time zone` | REQ, CHECK | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `auth_token__selected_branch_id` | `branch(branch__id)` | `auth_token_selected_branch_id_fkey` |
| `auth_token__user_id` | `user_account(user_account__id)` | `auth_token_user_id_fkey` |
| `room_qr_session__allocation_id, room_qr_session__booking_id` | `room_allocation(room_allocation__id, room_allocation__booking_id)` | `room_qr_session_allocation_id_booking_id_fkey` |
| `room_qr_session__allocation_id` | `room_allocation(room_allocation__id)` | `room_qr_session_allocation_id_fkey` |
| `room_qr_session__booking_id` | `booking(booking__id)` | `room_qr_session_booking_id_fkey` |

### 3.4.1.6 activity_history

Stores audit events, room status changes, booking events, finance request history and equipment incident progress. Type-specific references point to the affected records.

**Record types and views** `asset_incident_progress`, `audit_event`, `booking_event`, `finance_request_history`, `room_operating_status_history`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `audit_event__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `audit_event__actor_id` | `uuid` | FK | User who performed the action. |
| `audit_event__branch_id` | `uuid` | FK | Operating branch associated with the record. |
| `audit_event__action` | `character varying(60)` | REQ | Action performed. |
| `audit_event__entity_type` | `character varying(60)` | REQ | Entity type. |
| `audit_event__entity_id` | `uuid` | — | Identifier of the affected record, interpreted using entity_type. |
| `audit_event__before_data` | `jsonb` | — | Data before the change. |
| `audit_event__after_data` | `jsonb` | — | Data after the change. |
| `audit_event__reason` | `text` | — | Business reason recorded for the action. |
| `audit_event__request_id` | `character varying(100)` | — | Request identifier. |
| `audit_event__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `room_operating_status_history__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `room_operating_status_history__room_id` | `uuid` | REQ, FK | Identifier of the associated room. |
| `room_operating_status_history__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `room_operating_status_history__previous_status` | `character varying(25)` | REQ, CHECK | Previous status selected from the supported values. |
| `room_operating_status_history__new_status` | `character varying(25)` | REQ, CHECK | New status selected from the supported values. |
| `room_operating_status_history__reason` | `text` | REQ | Business reason recorded for the action. |
| `room_operating_status_history__expected_ready_at` | `timestamp with time zone` | — | Timestamp of the expected ready event. |
| `room_operating_status_history__changed_by` | `uuid` | REQ, FK | User who performed the changed action. |
| `room_operating_status_history__changed_at` | `timestamp with time zone` | REQ | Timestamp of the changed event. |
| `booking_event__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `booking_event__booking_id` | `uuid` | REQ, FK | Booking. |
| `booking_event__actor_id` | `uuid` | REQ, FK | User who performed the event. |
| `booking_event__event_type` | `character varying(60)` | REQ | Event type. |
| `booking_event__reason` | `text` | — | Business reason recorded for the action. |
| `booking_event__details` | `jsonb` | REQ | Event details. |
| `booking_event__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_request_history__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_request_history__request_id` | `uuid` | REQ, FK | Identifier of the associated request. |
| `finance_request_history__actor_id` | `uuid` | REQ, FK | Identifier of the associated actor. |
| `finance_request_history__action` | `character varying(32)` | REQ | Action recorded for this finance request history. |
| `finance_request_history__note` | `character varying(1000)` | REQ | Additional information recorded by the operator. |
| `finance_request_history__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `asset_incident_progress__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `asset_incident_progress__incident_id` | `uuid` | REQ, FK | Identifier of the associated incident. |
| `asset_incident_progress__logged_by` | `uuid` | REQ | User who performed the logged action. |
| `asset_incident_progress__status` | `character varying(20)` | REQ | Current lifecycle status. |
| `asset_incident_progress__note` | `text` | REQ | Additional information recorded by the operator. |
| `asset_incident_progress__expected_completion_on` | `date` | — | Calendar date recorded for expected completion. |
| `asset_incident_progress__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `asset_incident_progress__incident_id` | `asset_case(asset_incident__id)` | `asset_incident_progress_incident_id_fkey` |
| `audit_event__actor_id` | `user_account(user_account__id)` | `audit_event_actor_id_fkey` |
| `audit_event__branch_id` | `branch(branch__id)` | `audit_event_branch_id_fkey` |
| `booking_event__actor_id` | `user_account(user_account__id)` | `booking_event_actor_id_fkey` |
| `booking_event__booking_id` | `booking(booking__id)` | `booking_event_booking_id_fkey` |
| `finance_request_history__actor_id` | `user_account(user_account__id)` | `finance_request_history_actor_id_fkey` |
| `finance_request_history__request_id` | `expense_record(finance_expense_request__id)` | `finance_request_history_request_id_fkey` |
| `room_operating_status_history__changed_by` | `user_account(user_account__id)` | `room_operating_status_history_changed_by_fkey` |
| `room_operating_status_history__room_id, room_operating_status_history__branch_id` | `room(room__id, room__branch_id)` | `room_operating_status_history_room_id_branch_id_fkey` |

### 3.4.1.7 file_record

Stores file metadata for attachments, financial documents and expense evidence. The object key locates the file in the configured storage provider.

**Record types and views** `attachment`, `expense_evidence`, `finance_attachment`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `attachment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `attachment__object_key` | `text` | REQ, UK | Storage key used by the backend to retrieve the file bytes. |
| `attachment__original_name` | `character varying(200)` | REQ | Original uploaded filename. |
| `attachment__mime_type` | `character varying(100)` | REQ | Media type of the uploaded file. |
| `attachment__byte_size` | `bigint` | REQ, CHECK | Size of the file in bytes. |
| `attachment__sha256` | `character varying(64)` | REQ | Hexadecimal SHA-256 checksum of the file contents. |
| `attachment__uploaded_by` | `uuid` | REQ, FK | User who uploaded the file. |
| `attachment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_attachment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_attachment__owner_type` | `character varying(24)` | REQ, CHECK | Discriminator identifying the type of linked finance record. |
| `finance_attachment__owner_id` | `uuid` | REQ | ID of the finance record selected by owner_type. |
| `finance_attachment__kind` | `character varying(24)` | REQ, CHECK | Business classification used by the workflow. |
| `finance_attachment__object_key` | `character varying(260)` | REQ, UK | Storage key used by the backend to retrieve the file bytes. |
| `finance_attachment__original_name` | `character varying(200)` | REQ | Original uploaded filename. |
| `finance_attachment__mime_type` | `character varying(100)` | REQ | Media type of the uploaded file. |
| `finance_attachment__byte_size` | `bigint` | REQ, CHECK | Size of the file in bytes. |
| `finance_attachment__sha256` | `character(64)` | REQ | Hexadecimal SHA-256 checksum of the file contents. |
| `finance_attachment__created_by` | `uuid` | REQ, FK | User who performed the created action. |
| `finance_attachment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `expense_evidence__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `expense_evidence__expense_id` | `uuid` | REQ, UK, FK | Identifier of the associated expense. |
| `expense_evidence__attachment_id` | `uuid` | REQ, UK, FK | Identifier of the corresponding attachment metadata record. |
| `expense_evidence__kind` | `character varying(60)` | REQ | Business classification used by the workflow. |
| `expense_evidence__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `attachment__uploaded_by` | `user_account(user_account__id)` | `attachment_uploaded_by_fkey` |
| `expense_evidence__attachment_id` | `file_record(attachment__id)` | `expense_evidence_attachment_id_fkey` |
| `expense_evidence__expense_id` | `expense_record(expense__id)` | `expense_evidence_expense_id_fkey` |
| `finance_attachment__created_by` | `user_account(user_account__id)` | `finance_attachment_created_by_fkey` |

### 3.4.1.8 catalog_entry

Stores room types, units, equipment categories and both expense category catalogs. Business rows use the key of the matching category kind.

**Record types and views** `asset_category`, `expense_category`, `finance_expense_category`, `room_type`, `unit`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `room_type__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `room_type__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `room_type__name` | `character varying(200)` | REQ | Display name. |
| `room_type__mode` | `character varying(20)` | REQ, CHECK | Mode selected from the supported values. |
| `room_type__capacity` | `integer` | REQ, CHECK | Capacity. |
| `room_type__description` | `text` | — | Descriptive details for the record. |
| `room_type__active` | `boolean` | REQ | Whether the record is active. |
| `room_type__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `unit__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `unit__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `unit__name` | `character varying(200)` | REQ | Display name. |
| `unit__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `asset_category__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `asset_category__branch_id` | `uuid` | UK, FK | Operating branch associated with the record. |
| `asset_category__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `asset_category__name` | `character varying(200)` | REQ | Display name. |
| `asset_category__active` | `boolean` | REQ | Whether the record is active. |
| `asset_category__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `asset_category__description` | `character varying(500)` | REQ | Descriptive details for the record. |
| `expense_category__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `expense_category__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `expense_category__name` | `character varying(200)` | REQ | Display name. |
| `expense_category__class` | `character varying(10)` | REQ, CHECK | Class selected from the supported values. |
| `expense_category__active` | `boolean` | REQ | Whether the record is active. |
| `expense_category__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_expense_category__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_expense_category__code` | `character varying(40)` | REQ, UK | Business code used to identify the record. |
| `finance_expense_category__name` | `character varying(120)` | REQ, UK | Display name. |
| `finance_expense_category__description` | `character varying(500)` | REQ | Descriptive details for the record. |
| `finance_expense_category__active` | `boolean` | REQ | Whether the record is active. |
| `finance_expense_category__created_by` | `uuid` | REQ, FK | User who performed the created action. |
| `finance_expense_category__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_expense_category__updated_at` | `timestamp with time zone` | REQ | Timestamp of the latest update. |
| `finance_expense_category__cost_type` | `character varying(5)` | REQ, CHECK | Cost type selected from the supported values. |
| `finance_expense_category__category_group` | `character varying(20)` | REQ, CHECK | Category group selected from the supported values. |
| `finance_expense_category__cost_nature` | `character varying(10)` | REQ, CHECK | Nature of the cost for expense classification. |
| `finance_expense_category__recognition_mode` | `character varying(12)` | REQ, CHECK | Rule used to recognize the expense amount over time. |
| `finance_expense_category__default_allocation_months` | `integer` | CHECK | Default number of allocation months for the category. |
| `finance_expense_category__invoice_required` | `boolean` | REQ | Whether the category requires invoice evidence. |
| `finance_expense_category__reimbursement_allowed` | `boolean` | REQ | Whether this expense category permits reimbursement. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `asset_category__branch_id` | `branch(branch__id)` | `asset_category_branch_id_fkey` |
| `finance_expense_category__created_by` | `user_account(user_account__id)` | `finance_expense_category_created_by_fkey` |

### 3.4.1.9 room

Defines a physical room at a branch, including its room type, capacity and operating status. Room allocations and equipment records can refer to it.

**Record types and views** `room`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `room__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `room__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `room__room_type_id` | `uuid` | REQ, FK | Room type. |
| `room__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `room__name` | `character varying(200)` | REQ | Display name. |
| `room__capacity` | `integer` | REQ, CHECK | Capacity. |
| `room__operating_status` | `character varying(25)` | REQ, CHECK | Operating status selected from the supported values. |
| `room__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `room__floor_number` | `integer` | REQ, CHECK | Floor number. |
| `room__description` | `text` | REQ | Descriptive details for the record. |
| `room__status_reason` | `text` | REQ | Reason for the current status. |
| `room__expected_ready_at` | `timestamp with time zone` | — | Expected time the room will be ready. |
| `room__mr_code` | `character varying(40)` | REQ, UK | Stable random room code used in public QR links. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `room__branch_id` | `branch(branch__id)` | `room_branch_id_fkey` |
| `room__room_type_id` | `catalog_entry(room_type__id)` | `room_room_type_id_fkey` |

### 3.4.1.10 price_offer

Stores hourly price rules and combo offers. Booking charges retain the price rule or combo used for the quote where applicable.

**Record types and views** `combo`, `price_rule`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `price_rule__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `price_rule__room_type_id` | `uuid` | REQ, FK | Room type. |
| `price_rule__branch_id` | `uuid` | FK | Operating branch associated with the record. |
| `price_rule__name` | `character varying(200)` | REQ | Display name. |
| `price_rule__valid_from` | `date` | REQ, CHECK | Start of the period during which this record applies. |
| `price_rule__valid_to` | `date` | CHECK | End of the period during which this record applies. |
| `price_rule__day_kind` | `character varying(20)` | REQ, CHECK | Day kind selected from the supported values. |
| `price_rule__specific_date` | `date` | CHECK | Specific date, when applicable. |
| `price_rule__minute_from` | `integer` | REQ, CHECK | Start minute. |
| `price_rule__minute_to` | `integer` | REQ, CHECK | End minute. |
| `price_rule__hourly_price` | `numeric(18,0)` | REQ, CHECK | Hourly price. |
| `price_rule__overtime_hourly_price` | `numeric(18,0)` | REQ, CHECK | Overtime hourly price. |
| `price_rule__billing_step_minutes` | `integer` | REQ, CHECK | Billing interval in minutes. |
| `price_rule__priority` | `integer` | REQ | Rule priority. |
| `price_rule__active` | `boolean` | REQ | Whether the record is active. |
| `price_rule__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `price_rule__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `price_rule__version` | `integer` | REQ, UK, CHECK | Revision or version number. |
| `price_rule__weekdays` | `smallint[]` | REQ, CHECK | Applicable days of the week. |
| `combo__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `combo__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `combo__version` | `integer` | REQ, UK, CHECK | Revision or version number. |
| `combo__room_type_id` | `uuid` | REQ, FK | Room type. |
| `combo__name` | `character varying(200)` | REQ | Display name. |
| `combo__duration_minutes` | `integer` | REQ, CHECK | Duration. |
| `combo__price` | `numeric(18,0)` | REQ, CHECK | Price. |
| `combo__deposit_required` | `numeric(18,0)` | REQ, CHECK | Required deposit. |
| `combo__overtime_hourly_price` | `numeric(18,0)` | REQ, CHECK | Overtime hourly price. |
| `combo__valid_from` | `timestamp with time zone` | REQ, CHECK | Start of the period during which this record applies. |
| `combo__valid_to` | `timestamp with time zone` | CHECK | End of the period during which this record applies. |
| `combo__active` | `boolean` | REQ | Whether the record is active. |
| `combo__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `combo__mode` | `character varying(20)` | REQ, CHECK | Mode selected from the supported values. |
| `combo__branch_id` | `uuid` | FK | Operating branch associated with the record. |
| `combo__day_group` | `character varying(20)` | REQ, CHECK | Applicable day group. |
| `combo__minute_from` | `integer` | REQ, CHECK | Start minute. |
| `combo__minute_to` | `integer` | REQ, CHECK | End minute. |
| `combo__min_guests` | `integer` | REQ, CHECK | Minimum number of guests. |
| `combo__max_guests` | `integer` | CHECK | Maximum number of guests. |
| `combo__included_description` | `text` | REQ | Included items or services. |
| `combo__priority` | `integer` | REQ | Priority. |
| `combo__included_fnb_quantity` | `integer` | REQ, CHECK | Included fnb quantity recorded for this combo. |
| `combo__included_food_quantity` | `integer` | REQ, CHECK | Included food quantity recorded for this combo. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `combo__branch_id` | `branch(branch__id)` | `combo_branch_id_fkey` |
| `combo__room_type_id` | `catalog_entry(room_type__id)` | `combo_room_type_id_fkey` |
| `price_rule__branch_id` | `branch(branch__id)` | `price_rule_branch_id_fkey` |
| `price_rule__room_type_id` | `catalog_entry(room_type__id)` | `price_rule_room_type_id_fkey` |

### 3.4.1.11 offer_item

Stores menu items included in a combo and the corresponding quantities or snapshots recorded for a booking.

**Record types and views** `booking_combo_item`, `combo_item`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `combo_item__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `combo_item__combo_id` | `uuid` | REQ, UK, FK | Combo. |
| `combo_item__menu_item_id` | `uuid` | REQ, UK, FK | Menu item included in the combo. |
| `combo_item__quantity` | `numeric(18,3)` | REQ, CHECK | Quantity recorded in the item’s configured unit. |
| `combo_item__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `combo_item__menu_item_code` | `character varying(60)` | REQ | Menu item code recorded for this combo item. |
| `combo_item__menu_item_name` | `character varying(200)` | REQ | Menu item name recorded for this combo item. |
| `combo_item__menu_item_category` | `character varying(200)` | REQ | Menu item category recorded for this combo item. |
| `booking_combo_item__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `booking_combo_item__booking_id` | `uuid` | REQ, UK, FK | Identifier of the associated booking. |
| `booking_combo_item__combo_item_id` | `uuid` | FK | Identifier of the associated combo item. |
| `booking_combo_item__menu_item_id` | `uuid` | REQ, UK, FK | Identifier of the associated menu item. |
| `booking_combo_item__item_name_snapshot` | `character varying(200)` | REQ | Item name captured when the record was produced. |
| `booking_combo_item__included_quantity` | `numeric(18,3)` | REQ, CHECK | Included quantity recorded for this booking combo item. |
| `booking_combo_item__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `booking_combo_item__booking_id` | `booking(booking__id)` | `booking_combo_item_booking_id_fkey` |
| `booking_combo_item__combo_item_id` | `offer_item(combo_item__id)` | `booking_combo_item_combo_item_id_fkey` |
| `booking_combo_item__menu_item_id` | `product(menu_item__id)` | `booking_combo_item_menu_item_id_fkey` |
| `combo_item__combo_id` | `price_offer(combo__id)` | `combo_item_combo_id_fkey` |
| `combo_item__menu_item_id` | `product(menu_item__id)` | `combo_item_menu_item_id_fkey` |

## 3.4.2 FE-02 Service Management

Holds reservations, room assignments, sale lines, deposits, payment and refund records, bills and invoice-related data.

### 3.4.2.1 booking

Stores booking headers, hourly meters, deposit accounts, bills and tax invoice requests in separate row kinds. Bill VAT details and meInvoice state belong to the bill and tax request kinds, respectively.

**Record types and views** `bill`, `booking`, `booking_hourly_meter`, `deposit`, `tax_invoice_request`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `booking__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `booking__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `booking__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `booking__contact_name` | `character varying(200)` | REQ | Customer contact name. |
| `booking__contact_phone` | `character varying(30)` | — | Contact phone number. |
| `booking__channel` | `character varying(20)` | REQ | Booking channel. |
| `booking__planned_start` | `timestamp with time zone` | REQ, CHECK | Planned start time. |
| `booking__planned_end` | `timestamp with time zone` | REQ, CHECK | Planned end time. |
| `booking__actual_checkin` | `timestamp with time zone` | CHECK | Actual check-in time. |
| `booking__actual_checkout` | `timestamp with time zone` | CHECK | Actual check-out time. |
| `booking__status` | `character varying(20)` | REQ, CHECK | Reservation state: DRAFT, CONFIRMED, IN_HOUSE, COMPLETED or CANCELLED. |
| `booking__cancelled_at` | `timestamp with time zone` | — | Cancellation timestamp. |
| `booking__cancellation_reason` | `text` | — | Cancellation reason. |
| `booking__refund_cutoff_minutes` | `integer` | REQ, CHECK | Refund cutoff in minutes. |
| `booking__created_by` | `uuid` | REQ, FK | User who created the booking. |
| `booking__note` | `text` | — | Additional information recorded by the operator. |
| `booking__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `booking__guest_count` | `integer` | REQ, CHECK | Number of guests. |
| `booking__combo_included_drink_quantity` | `integer` | REQ, CHECK | Drink quantity covered by the booking’s combo. |
| `booking__combo_included_food_quantity` | `integer` | REQ, CHECK | Food quantity covered by the booking’s combo. |
| `booking__room_type_id` | `uuid` | FK | Room category reserved for the booking when recorded. |
| `booking_hourly_meter__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `booking_hourly_meter__booking_id` | `uuid` | REQ, UK, FK | At most one meter per booking. |
| `booking_hourly_meter__allocation_id` | `uuid` | REQ, FK | Room allocation. |
| `booking_hourly_meter__price_rule_id` | `uuid` | REQ, FK | Price rule. |
| `booking_hourly_meter__started_at` | `timestamp with time zone` | REQ | Meter start time. |
| `booking_hourly_meter__billed_from` | `timestamp with time zone` | REQ, CHECK | Start of billable time. |
| `booking_hourly_meter__original_allocation_end` | `timestamp with time zone` | REQ | Original allocation end time. |
| `booking_hourly_meter__reserved_until` | `timestamp with time zone` | REQ, CHECK | Time reserved until. |
| `booking_hourly_meter__hourly_price` | `numeric(18,0)` | REQ, CHECK | Hourly price. |
| `booking_hourly_meter__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `booking_hourly_meter__stopped_at` | `timestamp with time zone` | CHECK | Meter stop time. |
| `booking_hourly_meter__billed_minutes` | `integer` | CHECK | Billable minutes. |
| `booking_hourly_meter__amount` | `numeric(18,0)` | CHECK | Monetary amount recorded for the transaction or line. |
| `booking_hourly_meter__started_by` | `uuid` | REQ, FK | User who started the meter. |
| `booking_hourly_meter__stopped_by` | `uuid` | FK, CHECK | User who stopped the meter. |
| `deposit__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `deposit__booking_id` | `uuid` | REQ, UK, FK | At most one deposit ledger per booking. |
| `deposit__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `bill__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `bill__booking_id` | `uuid` | REQ, UK, FK | At most one bill per booking. |
| `bill__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `bill__number` | `character varying(60)` | REQ, UK | Bill number. |
| `bill__status` | `character varying(20)` | REQ, CHECK | Bill state: DRAFT, ISSUED, SETTLED or VOID. |
| `bill__gross_amount` | `numeric(18,0)` | REQ, CHECK | Amount before discount. |
| `bill__discount_amount` | `numeric(18,0)` | REQ, CHECK | Discount amount. |
| `bill__discount_reference` | `character varying(200)` | — | Discount reference. |
| `bill__discount_reason` | `text` | — | Reason for discount. |
| `bill__discount_by` | `uuid` | FK | User who applied the discount. |
| `bill__net_amount` | `numeric(18,0)` | REQ, CHECK | Bill amount after discounts and before deposit application and checkout rounding. |
| `bill__issued_at` | `timestamp with time zone` | — | Issue timestamp. |
| `bill__completed_at` | `timestamp with time zone` | — | Completion timestamp. |
| `bill__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `bill__checkout_at` | `timestamp with time zone` | — | Checkout timestamp. |
| `bill__inspection_note` | `text` | REQ | Room inspection notes. |
| `bill__issued_by` | `uuid` | FK | User who issued the bill. |
| `bill__planned_cash` | `numeric(18,0)` | REQ, CHECK | Planned cash recorded for this bill. |
| `bill__planned_cash_tendered` | `numeric(18,0)` | REQ, CHECK | Planned cash tendered recorded for this bill. |
| `bill__checkout_rounding_adjustment` | `numeric(18,0)` | REQ | Rounding adjustment recorded at checkout. |
| `tax_invoice_request__booking_id` | `uuid` | REQ, UK, FK | Identifier of the associated booking. |
| `tax_invoice_request__buyer_name` | `character varying(200)` | REQ | Buyer name recorded for this tax invoice request. |
| `tax_invoice_request__tax_code` | `character varying(30)` | — | Buyer tax identifier supplied for the invoice. |
| `tax_invoice_request__buyer_address` | `character varying(2000)` | — | Buyer address recorded for this tax invoice request. |
| `tax_invoice_request__contact_email` | `character varying(254)` | — | Contact email recorded for this tax invoice request. |
| `tax_invoice_request__status` | `character varying(30)` | REQ, CHECK | Current lifecycle status. |
| `tax_invoice_request__note` | `character varying(2000)` | REQ | Additional information recorded by the operator. |
| `tax_invoice_request__delivery_result` | `character varying(2000)` | REQ | Result recorded after sending or delivering the tax invoice. |
| `tax_invoice_request__version` | `bigint` | REQ | Revision or version number. |
| `tax_invoice_request__created_by` | `uuid` | REQ, FK | User who performed the created action. |
| `tax_invoice_request__updated_by` | `uuid` | REQ, FK | User who performed the updated action. |
| `tax_invoice_request__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `tax_invoice_request__updated_at` | `timestamp with time zone` | REQ | Timestamp of the latest update. |
| `tax_invoice_request__einvoice` | `jsonb` | CHECK | Structured meInvoice state for the tax invoice request, including available issuance or delivery metadata. |
| `bill__vat_amount` | `numeric(18,0)` | CHECK | Additional VAT amount stored on the bill. It is zero for new bills under the current VAT-inclusive checkout policy. |
| `bill__vat_snapshot` | `jsonb` | CHECK | Frozen VAT calculation for the issued bill, including per-line classification, taxable base and embedded VAT. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `bill__booking_id, bill__branch_id` | `booking(booking__id, booking__branch_id)` | `bill_booking_id_branch_id_fkey` |
| `bill__booking_id` | `booking(booking__id)` | `bill_booking_id_fkey` |
| `bill__branch_id` | `branch(branch__id)` | `bill_branch_id_fkey` |
| `bill__discount_by` | `user_account(user_account__id)` | `bill_discount_by_fkey` |
| `bill__issued_by` | `user_account(user_account__id)` | `bill_issued_by_fkey` |
| `booking__branch_id` | `branch(branch__id)` | `booking_branch_id_fkey` |
| `booking__created_by` | `user_account(user_account__id)` | `booking_created_by_fkey` |
| `booking_hourly_meter__allocation_id` | `room_allocation(room_allocation__id)` | `booking_hourly_meter_allocation_id_fkey` |
| `booking_hourly_meter__booking_id` | `booking(booking__id)` | `booking_hourly_meter_booking_id_fkey` |
| `booking_hourly_meter__price_rule_id` | `price_offer(price_rule__id)` | `booking_hourly_meter_price_rule_id_fkey` |
| `booking_hourly_meter__started_by` | `user_account(user_account__id)` | `booking_hourly_meter_started_by_fkey` |
| `booking_hourly_meter__stopped_by` | `user_account(user_account__id)` | `booking_hourly_meter_stopped_by_fkey` |
| `booking__room_type_id` | `catalog_entry(room_type__id)` | `booking_room_type_id_fkey` |
| `deposit__booking_id` | `booking(booking__id)` | `deposit_booking_id_fkey` |
| `tax_invoice_request__booking_id` | `booking(booking__id)` | `tax_invoice_request_booking_id_fkey` |
| `tax_invoice_request__created_by` | `user_account(user_account__id)` | `tax_invoice_request_created_by_fkey` |
| `tax_invoice_request__updated_by` | `user_account(user_account__id)` | `tax_invoice_request_updated_by_fkey` |

### 3.4.2.2 room_allocation

Connects each allocated room interval to a booking and branch. Composite references preserve branch consistency, and exclusion rules protect overlapping active allocations.

**Record types and views** `room_allocation`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `room_allocation__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `room_allocation__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `room_allocation__booking_id` | `uuid` | REQ, UK, FK, EXCL | Booking. |
| `room_allocation__room_id` | `uuid` | REQ, FK, EXCL | Room. |
| `room_allocation__starts_at` | `timestamp with time zone` | REQ, CHECK | Planned start time. |
| `room_allocation__ends_at` | `timestamp with time zone` | REQ, CHECK | Planned end time. |
| `room_allocation__actual_start` | `timestamp with time zone` | CHECK | Actual start time. |
| `room_allocation__actual_end` | `timestamp with time zone` | CHECK | Actual end time. |
| `room_allocation__state` | `character varying(20)` | REQ, CHECK | Allocation state: RESERVED, OCCUPIED, FINISHED or RELEASED. |
| `room_allocation__change_reason` | `text` | — | Reason for changing the allocation. |
| `room_allocation__change_cause` | `character varying(20)` | CHECK | Change cause selected from the supported values. |
| `room_allocation__created_by` | `uuid` | REQ, FK | User who created the allocation. |
| `room_allocation__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `room_allocation__booking_id, room_allocation__branch_id` | `booking(booking__id, booking__branch_id)` | `room_allocation_booking_id_branch_id_fkey` |
| `room_allocation__booking_id` | `booking(booking__id)` | `room_allocation_booking_id_fkey` |
| `room_allocation__branch_id` | `branch(branch__id)` | `room_allocation_branch_id_fkey` |
| `room_allocation__created_by` | `user_account(user_account__id)` | `room_allocation_created_by_fkey` |
| `room_allocation__room_id, room_allocation__branch_id` | `room(room__id, room__branch_id)` | `room_allocation_room_id_branch_id_fkey` |
| `room_allocation__room_id` | `room(room__id)` | `room_allocation_room_id_fkey` |

### 3.4.2.3 sale_line

Stores booking charges, F&B order lines and finalized bill lines. A bill line can trace its source to a room charge or order line in the same physical table.

**Record types and views** `bill_line`, `booking_charge`, `order_line`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `booking_charge__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `booking_charge__booking_id` | `uuid` | REQ, FK | Booking. |
| `booking_charge__allocation_id` | `uuid` | FK | Related room allocation. |
| `booking_charge__price_rule_id` | `uuid` | FK | Applied price rule. |
| `booking_charge__combo_id` | `uuid` | FK | Applied combo. |
| `booking_charge__kind` | `character varying(20)` | REQ | Business classification used by the workflow. |
| `booking_charge__description` | `character varying(200)` | REQ | Descriptive details for the record. |
| `booking_charge__quantity` | `numeric(18,3)` | REQ, CHECK | Quantity recorded in the item’s configured unit. |
| `booking_charge__unit_price` | `numeric(18,0)` | REQ, CHECK | Selling price per unit on the line. |
| `booking_charge__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `booking_charge__pricing_snapshot` | `jsonb` | REQ | Snapshot of pricing details. |
| `booking_charge__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `booking_charge__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `order_line__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `order_line__order_id` | `uuid` | REQ, FK | F&B order header that owns this item line. |
| `order_line__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `order_line__booking_id` | `uuid` | REQ, FK | Booking. |
| `order_line__menu_item_id` | `uuid` | REQ, FK | Menu item. |
| `order_line__booking_combo_item_id` | `uuid` | FK, CHECK | Booking-level combo entitlement applied to this item, when applicable. |
| `order_line__name_snapshot` | `character varying(200)` | REQ | Item name at the time of ordering. |
| `order_line__quantity` | `numeric(18,3)` | REQ, CHECK | Quantity recorded in the item’s configured unit. |
| `order_line__unit_price` | `numeric(18,0)` | REQ, CHECK | Selling price per unit on the line. |
| `order_line__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `bill_line__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `bill_line__bill_id` | `uuid` | REQ, FK | Bill. |
| `bill_line__booking_charge_id` | `uuid` | UK, FK, CHECK | Booking charge. |
| `bill_line__order_line_id` | `uuid` | UK, FK, CHECK | Order line. |
| `bill_line__description` | `character varying(200)` | REQ | Descriptive details for the record. |
| `bill_line__quantity` | `numeric(18,3)` | REQ, CHECK | Quantity recorded in the item’s configured unit. |
| `bill_line__unit_price` | `numeric(18,0)` | REQ, CHECK | Selling price per unit on the line. |
| `bill_line__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `bill_line__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `bill_line__bill_id` | `booking(bill__id)` | `bill_line_bill_id_fkey` |
| `bill_line__booking_charge_id` | `sale_line(booking_charge__id)` | `bill_line_booking_charge_id_fkey` |
| `bill_line__order_line_id` | `sale_line(order_line__id)` | `bill_line_order_line_id_fkey` |
| `booking_charge__allocation_id, booking_charge__booking_id` | `room_allocation(room_allocation__id, room_allocation__booking_id)` | `booking_charge_allocation_id_booking_id_fkey` |
| `booking_charge__allocation_id` | `room_allocation(room_allocation__id)` | `booking_charge_allocation_id_fkey` |
| `booking_charge__booking_id` | `booking(booking__id)` | `booking_charge_booking_id_fkey` |
| `booking_charge__combo_id` | `price_offer(combo__id)` | `booking_charge_combo_id_fkey` |
| `booking_charge__price_rule_id` | `price_offer(price_rule__id)` | `booking_charge_price_rule_id_fkey` |
| `order_line__booking_combo_item_id, order_line__booking_id` | `offer_item(booking_combo_item__id, booking_combo_item__booking_id)` | `order_line_booking_combo_item_id_booking_id_fkey` |
| `order_line__booking_combo_item_id` | `offer_item(booking_combo_item__id)` | `order_line_booking_combo_item_id_fkey` |
| `order_line__booking_id` | `booking(booking__id)` | `order_line_booking_id_fkey` |
| `order_line__branch_id` | `branch(branch__id)` | `order_line_branch_id_fkey` |
| `order_line__menu_item_id, order_line__branch_id` | `product(menu_item__id, menu_item__branch_id)` | `order_line_menu_item_id_branch_id_fkey` |
| `order_line__menu_item_id` | `product(menu_item__id)` | `order_line_menu_item_id_fkey` |
| `order_line__order_id, order_line__booking_id` | `fb_order(fb_order__id, fb_order__booking_id)` | `order_line_order_id_booking_id_fkey` |
| `order_line__order_id, order_line__branch_id` | `fb_order(fb_order__id, fb_order__branch_id)` | `order_line_order_id_branch_id_fkey` |
| `order_line__order_id` | `fb_order(fb_order__id)` | `order_line_order_id_fkey` |

### 3.4.2.4 customer_money_record

Stores customer payment requests, received payments, deposit movements, refund requests and checkout cash reclassifications. Its links trace the booking, bill, bank event or other money record when applicable.

**Record types and views** `checkout_cash_reclassification`, `deposit_entry`, `payment`, `payment_request`, `refund_request`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `payment_request__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `payment_request__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `payment_request__booking_id` | `uuid` | REQ, UK, FK | Booking. |
| `payment_request__bill_id` | `uuid` | FK, CHECK | Bill for a checkout payment request. Deposit requests leave this field empty. |
| `payment_request__account_id` | `uuid` | REQ, FK | Receiving account. |
| `payment_request__purpose` | `character varying(20)` | REQ, CHECK | Purpose recorded for this payment request. |
| `payment_request__reference_code` | `character varying(80)` | REQ, UK | Reconciliation reference. |
| `payment_request__expected_amount` | `numeric(18,0)` | REQ, CHECK | Expected amount. |
| `payment_request__expires_at` | `timestamp with time zone` | REQ, CHECK | Expiration timestamp. |
| `payment_request__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `payment_request__created_at` | `timestamp with time zone` | REQ, CHECK | Timestamp when the record was created. |
| `payment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `payment__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `payment__booking_id` | `uuid` | REQ, UK, FK | Booking. |
| `payment__bill_id` | `uuid` | FK, CHECK | Bill. |
| `payment__purpose` | `character varying(20)` | REQ, CHECK | Purpose selected from the supported values. |
| `payment__method` | `character varying(20)` | REQ, CHECK | Method selected from the supported values. |
| `payment__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `payment__cash_tendered` | `numeric(18,0)` | CHECK | Cash received from customer. |
| `payment__cash_change` | `numeric(18,0)` | CHECK | Change returned. |
| `payment__request_id` | `uuid` | UK, FK, CHECK | Payment request. |
| `payment__bank_transaction_id` | `uuid` | UK, FK, CHECK | Bank transaction. |
| `payment__received_at` | `timestamp with time zone` | REQ | Payment receipt timestamp. |
| `payment__received_by` | `uuid` | FK, CHECK | User who received the payment. |
| `payment__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `payment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `payment__receipt_reference` | `character varying(120)` | CHECK | Receipt reference selected from the supported values. |
| `checkout_cash_reclassification__payment_id` | `uuid` | REQ, UK, FK | Identifier of the associated payment. |
| `checkout_cash_reclassification__reason` | `text` | REQ | Business reason recorded for the action. |
| `checkout_cash_reclassification__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `deposit_entry__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `deposit_entry__deposit_id` | `uuid` | REQ, FK | Deposit ledger. |
| `deposit_entry__kind` | `character varying(20)` | REQ, CHECK | Deposit movement: RECEIVE, APPLY, REFUND or FORFEIT. |
| `deposit_entry__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `deposit_entry__payment_id` | `uuid` | UK, FK, CHECK | Payment that received the deposit. |
| `deposit_entry__bill_id` | `uuid` | FK, CHECK | Bill where the deposit is applied. |
| `deposit_entry__refund_id` | `uuid` | UK, FK, CHECK | Deposit refund request. |
| `deposit_entry__actor_id` | `uuid` | FK | User who performed the action. |
| `deposit_entry__reason` | `text` | REQ | Business reason recorded for the action. |
| `deposit_entry__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `deposit_entry__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `refund_request__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `refund_request__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `refund_request__booking_id` | `uuid` | REQ, FK | Booking. |
| `refund_request__deposit_id` | `uuid` | FK, CHECK | Deposit, when refunding a deposit. |
| `refund_request__overpayment_transaction_id` | `uuid` | FK, CHECK | Transaction, when refunding an overpayment. |
| `refund_request__kind` | `character varying(20)` | REQ, CHECK | Business classification used by the workflow. |
| `refund_request__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `refund_request__reason` | `text` | REQ | Business reason recorded for the action. |
| `refund_request__beneficiary_name` | `character varying(200)` | REQ | Recipient name. |
| `refund_request__bank_name` | `character varying(200)` | REQ | Name of the bank for the associated account. |
| `refund_request__bank_account` | `character varying(60)` | REQ | Bank account number used for the transfer or payout. |
| `refund_request__requested_by` | `uuid` | REQ, FK | User who submitted the request. |
| `refund_request__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `refund_request__processed_by` | `uuid` | FK, CHECK | User who processed the transaction or request. |
| `refund_request__paid_at` | `timestamp with time zone` | CHECK | Refund payment timestamp. |
| `refund_request__external_reference` | `character varying(200)` | — | Reference supplied by an external system or transaction. |
| `refund_request__evidence_id` | `uuid` | FK | Supporting attachment. |
| `refund_request__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `refund_request__checkout_bill_id` | `uuid` | UK, FK, CHECK | Bill associated with a refund initiated at checkout, when applicable. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `checkout_cash_reclassification__payment_id` | `customer_money_record(payment__id)` | `checkout_cash_reclassification_payment_id_fkey` |
| `deposit_entry__actor_id` | `user_account(user_account__id)` | `deposit_entry_actor_id_fkey` |
| `deposit_entry__bill_id` | `booking(bill__id)` | `deposit_entry_bill_id_fkey` |
| `deposit_entry__deposit_id` | `booking(deposit__id)` | `deposit_entry_deposit_id_fkey` |
| `deposit_entry__payment_id` | `customer_money_record(payment__id)` | `deposit_entry_payment_id_fkey` |
| `deposit_entry__refund_id` | `customer_money_record(refund_request__id)` | `deposit_entry_refund_id_fkey` |
| `payment__bank_transaction_id` | `bank_transaction(bank_transaction__id)` | `payment_bank_transaction_id_fkey` |
| `payment__bill_id, payment__booking_id` | `booking(bill__id, bill__booking_id)` | `payment_bill_id_booking_id_fkey` |
| `payment__bill_id` | `booking(bill__id)` | `payment_bill_id_fkey` |
| `payment__booking_id, payment__branch_id` | `booking(booking__id, booking__branch_id)` | `payment_booking_id_branch_id_fkey` |
| `payment__booking_id` | `booking(booking__id)` | `payment_booking_id_fkey` |
| `payment__branch_id` | `branch(branch__id)` | `payment_branch_id_fkey` |
| `payment__received_by` | `user_account(user_account__id)` | `payment_received_by_fkey` |
| `payment_request__account_id` | `financial_account(financial_account__id)` | `payment_request_account_id_fkey` |
| `payment_request__bill_id, payment_request__booking_id` | `booking(bill__id, bill__booking_id)` | `payment_request_bill_id_booking_id_fkey` |
| `payment_request__bill_id` | `booking(bill__id)` | `payment_request_bill_id_fkey` |
| `payment_request__booking_id, payment_request__branch_id` | `booking(booking__id, booking__branch_id)` | `payment_request_booking_id_branch_id_fkey` |
| `payment_request__booking_id` | `booking(booking__id)` | `payment_request_booking_id_fkey` |
| `payment_request__branch_id` | `branch(branch__id)` | `payment_request_branch_id_fkey` |
| `payment__request_id, payment__booking_id` | `customer_money_record(payment_request__id, payment_request__booking_id)` | `payment_request_id_booking_id_fkey` |
| `payment__request_id` | `customer_money_record(payment_request__id)` | `payment_request_id_fkey` |
| `refund_request__booking_id, refund_request__branch_id` | `booking(booking__id, booking__branch_id)` | `refund_request_booking_id_branch_id_fkey` |
| `refund_request__booking_id` | `booking(booking__id)` | `refund_request_booking_id_fkey` |
| `refund_request__branch_id` | `branch(branch__id)` | `refund_request_branch_id_fkey` |
| `refund_request__checkout_bill_id, refund_request__booking_id` | `booking(bill__id, bill__booking_id)` | `refund_request_checkout_bill_fk` |
| `refund_request__deposit_id` | `booking(deposit__id)` | `refund_request_deposit_id_fkey` |
| `refund_request__evidence_id` | `file_record(attachment__id)` | `refund_request_evidence_id_fkey` |
| `refund_request__overpayment_transaction_id` | `bank_transaction(bank_transaction__id)` | `refund_request_overpayment_transaction_id_fkey` |
| `refund_request__processed_by` | `user_account(user_account__id)` | `refund_request_processed_by_fkey` |
| `refund_request__requested_by` | `user_account(user_account__id)` | `refund_request_requested_by_fkey` |

### 3.4.2.5 recipient_event

Stores per-user invoice reads, recurring expense notices and cash closing notifications. Each kind identifies a distinct business record and recipient.

**Record types and views** `cash_closing_notification`, `finance_recurring_expense_notice`, `tax_invoice_read`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `tax_invoice_read__booking_id` | `uuid` | REQ, UK, FK | Booking whose tax invoice request the user marked as read. |
| `tax_invoice_read__user_id` | `uuid` | REQ, UK, FK | Identifier of the associated user. |
| `tax_invoice_read__read_at` | `timestamp with time zone` | REQ | Timestamp when the user marked the tax invoice request as read. |
| `finance_recurring_expense_notice__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_recurring_expense_notice__period_id` | `uuid` | REQ, UK, FK | Identifier of the associated period. |
| `finance_recurring_expense_notice__recipient_id` | `uuid` | REQ, UK, FK | Identifier of the associated recipient. |
| `finance_recurring_expense_notice__reminder_type` | `character varying(16)` | REQ, UK, CHECK | Reminder type selected from the supported values. |
| `finance_recurring_expense_notice__reminder_date` | `date` | REQ, UK | Calendar date recorded for reminder. |
| `finance_recurring_expense_notice__message` | `character varying(500)` | REQ | Message recorded for this finance recurring expense notice. |
| `finance_recurring_expense_notice__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `cash_closing_notification__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `cash_closing_notification__closing_id` | `uuid` | REQ, UK, FK | Identifier of the associated closing. |
| `cash_closing_notification__report_version` | `integer` | REQ, UK | Report version recorded for this cash closing notification. |
| `cash_closing_notification__recipient_id` | `uuid` | REQ, UK, FK | Identifier of the associated recipient. |
| `cash_closing_notification__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `cash_closing_notification__closing_id` | `cash_closing_record(daily_cash_closing__id)` | `cash_closing_notification_closing_id_fkey` |
| `cash_closing_notification__recipient_id` | `user_account(user_account__id)` | `cash_closing_notification_recipient_id_fkey` |
| `finance_recurring_expense_notice__period_id` | `expense_record(finance_recurring_expense_period__id)` | `finance_recurring_expense_notice_period_id_fkey` |
| `finance_recurring_expense_notice__recipient_id` | `user_account(user_account__id)` | `finance_recurring_expense_notice_recipient_id_fkey` |
| `tax_invoice_read__booking_id` | `booking(tax_invoice_request__booking_id)` | `tax_invoice_read_booking_id_fkey` |
| `tax_invoice_read__user_id` | `user_account(user_account__id)` | `tax_invoice_read_user_id_fkey` |

## 3.4.3 FE-03 Resource Management

Holds room F&B orders, products, inventory receipts and stock movements. Equipment incidents, repairs and transfers share the asset case store.

### 3.4.3.1 product

Stores catalog items used for inventory, current stock balances and sellable menu items. Menu items linked to inventory can generate stock movements when ordered.

**Record types and views** `inventory_item`, `menu_item`, `stock_balance`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `inventory_item__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `inventory_item__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `inventory_item__sku` | `character varying(60)` | REQ, UK | Stock keeping unit. |
| `inventory_item__name` | `character varying(200)` | REQ | Display name. |
| `inventory_item__unit_id` | `uuid` | REQ, FK | Unit of measure. |
| `inventory_item__tracking_mode` | `character varying(20)` | REQ, CHECK | Tracking mode selected from the supported values. |
| `inventory_item__active` | `boolean` | REQ | Whether the record is active. |
| `inventory_item__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `inventory_item__category` | `character varying(100)` | REQ | Category recorded for this inventory item. |
| `stock_balance__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `stock_balance__inventory_item_id` | `uuid` | REQ, UK, FK | Identifier of the associated inventory item. |
| `stock_balance__quantity` | `numeric(18,3)` | REQ, CHECK | Quantity recorded in the item’s configured unit. |
| `stock_balance__minimum_quantity` | `numeric(18,3)` | REQ, CHECK | Minimum stock level used for inventory monitoring. |
| `stock_balance__version` | `bigint` | REQ, CHECK | Revision or version number. |
| `stock_balance__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `menu_item__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `menu_item__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `menu_item__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `menu_item__name` | `character varying(200)` | REQ | Display name. |
| `menu_item__category` | `character varying(200)` | REQ | Category. |
| `menu_item__kind` | `character varying(20)` | REQ, CHECK | Business classification used by the workflow. |
| `menu_item__inventory_item_id` | `uuid` | FK, CHECK | Related inventory item, if applicable. |
| `menu_item__sale_price` | `numeric(18,0)` | REQ, CHECK | Sale price. |
| `menu_item__active` | `boolean` | REQ, CHECK | Whether the record is active. |
| `menu_item__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `menu_item__deleted_at` | `timestamp with time zone` | CHECK | Timestamp when the record was soft-deleted. |
| `menu_item__deleted_by` | `uuid` | FK, CHECK | User who performed the deleted action. |
| `menu_item__description` | `character varying(1000)` | — | Descriptive details for the record. |
| `menu_item__image_object_key` | `character varying(100)` | CHECK | Storage key for the image file. |
| `menu_item__image_original_name` | `character varying(200)` | CHECK | Original filename of the image file. |
| `menu_item__image_mime_type` | `character varying(120)` | CHECK | Media type of the image file. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `menu_item__deleted_by` | `user_account(user_account__id)` | `fk_menu_item_deleted_by` |
| `inventory_item__branch_id` | `branch(branch__id)` | `inventory_item_branch_id_fkey` |
| `inventory_item__unit_id` | `catalog_entry(unit__id)` | `inventory_item_unit_id_fkey` |
| `menu_item__branch_id` | `branch(branch__id)` | `menu_item_branch_id_fkey` |
| `menu_item__inventory_item_id, menu_item__branch_id` | `product(inventory_item__id, inventory_item__branch_id)` | `menu_item_inventory_item_id_branch_id_fkey` |
| `menu_item__inventory_item_id` | `product(inventory_item__id)` | `menu_item_inventory_item_id_fkey` |
| `stock_balance__inventory_item_id` | `product(inventory_item__id)` | `stock_balance_inventory_item_id_fkey` |

### 3.4.3.2 fb_order

Stores room F&B order headers, booking and allocation references, optional QR session, assigned employee and service status.

**Record types and views** `fb_order`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `fb_order__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `fb_order__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `fb_order__booking_id` | `uuid` | REQ, UK, FK | Identifier of the associated booking. |
| `fb_order__allocation_id` | `uuid` | REQ, FK | Identifier of the associated allocation. |
| `fb_order__channel` | `character varying(20)` | REQ, CHECK | Channel recorded for this fb order. |
| `fb_order__created_by` | `uuid` | FK, CHECK | User who performed the created action. |
| `fb_order__qr_session_id` | `uuid` | FK, CHECK | Room QR session that originated the order. |
| `fb_order__status` | `character varying(20)` | REQ, CHECK | Order state: PENDING, ACCEPTED, SERVED, REJECTED or CANCELLED. |
| `fb_order__accepted_by` | `uuid` | FK | User who accepted the submitted order. |
| `fb_order__accepted_at` | `timestamp with time zone` | — | Timestamp of the accepted event. |
| `fb_order__served_at` | `timestamp with time zone` | — | Timestamp of the served event. |
| `fb_order__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `fb_order__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `fb_order__assigned_employee_id` | `uuid` | FK | On-duty employee assigned to serve the order. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `fb_order__accepted_by` | `user_account(user_account__id)` | `fb_order_accepted_by_fkey` |
| `fb_order__allocation_id, fb_order__booking_id` | `room_allocation(room_allocation__id, room_allocation__booking_id)` | `fb_order_allocation_id_booking_id_fkey` |
| `fb_order__allocation_id` | `room_allocation(room_allocation__id)` | `fb_order_allocation_id_fkey` |
| `fb_order__booking_id, fb_order__branch_id` | `booking(booking__id, booking__branch_id)` | `fb_order_booking_id_branch_id_fkey` |
| `fb_order__booking_id` | `booking(booking__id)` | `fb_order_booking_id_fkey` |
| `fb_order__branch_id` | `branch(branch__id)` | `fb_order_branch_id_fkey` |
| `fb_order__created_by` | `user_account(user_account__id)` | `fb_order_created_by_fkey` |
| `fb_order__qr_session_id` | `security_record(room_qr_session__id)` | `fb_order_qr_session_id_fkey` |
| `fb_order__assigned_employee_id` | `employee(employee__id)` | `fk_fb_order_assigned_employee` |

### 3.4.3.3 stock_document

Stores stock receipt headers and receipt lines. Lines identify inventory items and record received quantities, costs and related receipt details.

**Record types and views** `stock_receipt`, `stock_receipt_line`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `stock_receipt__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `stock_receipt__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `stock_receipt__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `stock_receipt__supplier_name` | `character varying(200)` | REQ | Supplier name recorded for this stock receipt. |
| `stock_receipt__supplier_invoice` | `character varying(200)` | — | Supplier’s invoice number for the received stock. |
| `stock_receipt__expense_id` | `uuid` | FK | Identifier of the associated expense. |
| `stock_receipt__received_at` | `timestamp with time zone` | REQ | Timestamp of the received event. |
| `stock_receipt__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `stock_receipt__posted_by` | `uuid` | FK | User who performed the posted action. |
| `stock_receipt__posted_at` | `timestamp with time zone` | — | Timestamp of the posted event. |
| `stock_receipt__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `stock_receipt__evidence_object_key` | `character varying(255)` | — | Storage key for the evidence file. |
| `stock_receipt__evidence_original_name` | `character varying(200)` | — | Original filename of the evidence file. |
| `stock_receipt__evidence_mime_type` | `character varying(100)` | — | Media type of the evidence file. |
| `stock_receipt__receipt_name` | `character varying(200)` | REQ | Display name assigned to the stock receipt. |
| `stock_receipt_line__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `stock_receipt_line__receipt_id` | `uuid` | REQ, FK | Identifier of the associated receipt. |
| `stock_receipt_line__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `stock_receipt_line__inventory_item_id` | `uuid` | REQ, FK | Identifier of the associated inventory item. |
| `stock_receipt_line__quantity` | `numeric(18,3)` | REQ, CHECK | Quantity recorded in the item’s configured unit. |
| `stock_receipt_line__unit_cost` | `numeric(18,0)` | REQ, CHECK | Acquisition cost per unit. |
| `stock_receipt_line__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `stock_receipt_line__expiry_date` | `date` | — | Stock expiration date recorded when receiving the item. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `stock_receipt__branch_id` | `branch(branch__id)` | `stock_receipt_branch_id_fkey` |
| `stock_receipt__expense_id` | `expense_record(expense__id)` | `stock_receipt_expense_id_fkey` |
| `stock_receipt_line__branch_id` | `branch(branch__id)` | `stock_receipt_line_branch_id_fkey` |
| `stock_receipt_line__inventory_item_id, stock_receipt_line__branch_id` | `product(inventory_item__id, inventory_item__branch_id)` | `stock_receipt_line_inventory_item_id_branch_id_fkey` |
| `stock_receipt_line__inventory_item_id` | `product(inventory_item__id)` | `stock_receipt_line_inventory_item_id_fkey` |
| `stock_receipt_line__receipt_id, stock_receipt_line__branch_id` | `stock_document(stock_receipt__id, stock_receipt__branch_id)` | `stock_receipt_line_receipt_id_branch_id_fkey` |
| `stock_receipt_line__receipt_id` | `stock_document(stock_receipt__id)` | `stock_receipt_line_receipt_id_fkey` |
| `stock_receipt__posted_by` | `user_account(user_account__id)` | `stock_receipt_posted_by_fkey` |

### 3.4.3.4 stock_movement

Stores inventory quantity changes with before and after balances. A movement can reference a receipt line, an order line or a previous movement that it reverses.

**Record types and views** `stock_movement`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `stock_movement__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `stock_movement__inventory_item_id` | `uuid` | REQ, FK | Identifier of the associated inventory item. |
| `stock_movement__kind` | `character varying(20)` | REQ, CHECK | Movement category such as receipt, issue or adjustment. |
| `stock_movement__quantity_delta` | `numeric(18,3)` | REQ, CHECK | Signed quantity change made by this inventory movement. |
| `stock_movement__quantity_before` | `numeric(18,3)` | REQ, CHECK | Inventory quantity immediately before the movement. |
| `stock_movement__quantity_after` | `numeric(18,3)` | REQ, CHECK | Inventory quantity immediately after the movement. |
| `stock_movement__unit_cost` | `numeric(18,0)` | — | Acquisition cost per unit. |
| `stock_movement__receipt_line_id` | `uuid` | UK, FK, CHECK | Identifier of the associated receipt line. |
| `stock_movement__order_line_id` | `uuid` | UK, FK, CHECK | Identifier of the associated order line. |
| `stock_movement__reverses_id` | `uuid` | FK | Previous inventory movement reversed by this record. |
| `stock_movement__reason` | `text` | REQ | Business reason recorded for the action. |
| `stock_movement__actor_id` | `uuid` | REQ, FK | Identifier of the associated actor. |
| `stock_movement__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `stock_movement__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `stock_movement__evidence_object_key` | `character varying(255)` | — | Storage key for the evidence file. |
| `stock_movement__evidence_original_name` | `character varying(200)` | — | Original filename of the evidence file. |
| `stock_movement__evidence_mime_type` | `character varying(100)` | — | Media type of the evidence file. |
| `stock_movement__occurred_at` | `timestamp with time zone` | — | Timestamp when the source event occurred. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `stock_movement__actor_id` | `user_account(user_account__id)` | `stock_movement_actor_id_fkey` |
| `stock_movement__inventory_item_id` | `product(inventory_item__id)` | `stock_movement_inventory_item_id_fkey` |
| `stock_movement__order_line_id` | `sale_line(order_line__id)` | `stock_movement_order_line_id_fkey` |
| `stock_movement__receipt_line_id` | `stock_document(stock_receipt_line__id)` | `stock_movement_receipt_line_id_fkey` |
| `stock_movement__reverses_id` | `stock_movement(stock_movement__id)` | `stock_movement_reverses_id_fkey` |

### 3.4.3.5 asset

Stores a specific equipment unit, its category, current branch and optional room, condition and supporting references.

**Record types and views** `asset`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `asset__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `asset__code` | `character varying(120)` | REQ, UK | Business code used to identify the record. |
| `asset__category_id` | `uuid` | REQ, FK | Identifier of the associated category. |
| `asset__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `asset__room_id` | `uuid` | FK | Identifier of the associated room. |
| `asset__location_note` | `character varying(200)` | — | Location note recorded for this asset. |
| `asset__name` | `character varying(200)` | REQ | Display name. |
| `asset__serial_number` | `character varying(200)` | — | Serial number recorded for this asset. |
| `asset__purchase_date` | `date` | CHECK | Calendar date recorded for purchase. |
| `asset__purchase_value` | `numeric(18,0)` | CHECK | Purchase value recorded for this asset. |
| `asset__expense_id` | `uuid` | FK | Identifier of the associated expense. |
| `asset__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `asset__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `asset__active` | `boolean` | REQ | Whether the record is active. |
| `asset__warranty_expiry` | `date` | CHECK | Warranty expiry recorded for this asset. |
| `asset__image_attachment_id` | `uuid` | FK | Identifier of the associated image attachment. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `asset__branch_id` | `branch(branch__id)` | `asset_branch_id_fkey` |
| `asset__category_id` | `catalog_entry(asset_category__id)` | `asset_category_id_fkey` |
| `asset__expense_id` | `expense_record(expense__id)` | `asset_expense_id_fkey` |
| `asset__room_id, asset__branch_id` | `room(room__id, room__branch_id)` | `asset_room_id_branch_id_fkey` |
| `asset__room_id` | `room(room__id)` | `asset_room_id_fkey` |
| `asset__image_attachment_id` | `file_record(attachment__id)` | `fk_asset_image_attachment` |

### 3.4.3.6 asset_case

Stores equipment incidents, repairs and transfers. The incident identifies the affected asset, the repair records a resolution, and the transfer tracks movement between branches.

**Record types and views** `asset_incident`, `asset_repair`, `asset_transfer`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `asset_incident__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `asset_incident__asset_id` | `uuid` | REQ, FK | Identifier of the associated asset. |
| `asset_incident__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `asset_incident__reported_by` | `uuid` | REQ, FK | User who performed the reported action. |
| `asset_incident__description` | `text` | REQ | Descriptive details for the record. |
| `asset_incident__evidence_id` | `uuid` | FK | Identifier of the associated evidence. |
| `asset_incident__room_unusable` | `boolean` | REQ | Whether the incident makes the room unavailable for use. |
| `asset_incident__handling_plan` | `character varying(20)` | CHECK | Handling plan selected from the supported values. |
| `asset_incident__assessed_by` | `uuid` | FK | User who performed the assessed action. |
| `asset_incident__assessed_at` | `timestamp with time zone` | — | Timestamp of the assessed event. |
| `asset_incident__assessment_note` | `text` | — | Assessment note recorded for this asset incident. |
| `asset_incident__replacement_asset_id` | `uuid` | FK | Equipment asset selected as a substitute for the incident. |
| `asset_incident__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `asset_incident__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `asset_incident__severity` | `character varying(16)` | REQ, CHECK | Severity selected from the supported values. |
| `asset_incident__priority` | `character varying(16)` | REQ, CHECK | Priority selected from the supported values. |
| `asset_incident__expected_completion_on` | `date` | — | Calendar date recorded for expected completion. |
| `asset_incident__proposed_solution` | `text` | — | Proposed solution recorded for this asset incident. |
| `asset_incident__closed_by` | `uuid` | — | User who performed the closed action. |
| `asset_incident__closed_at` | `timestamp with time zone` | — | Timestamp of the closed event. |
| `asset_incident__service_provider` | `character varying(200)` | — | Service provider recorded for this asset incident. |
| `asset_incident__replacement_details` | `text` | — | Replacement details recorded for this asset incident. |
| `asset_incident__estimated_cost` | `numeric(18,0)` | — | Estimated cost recorded for this asset incident. |
| `asset_incident__affected_room_id` | `uuid` | FK | Room reported as affected by this equipment incident, when recorded. |
| `asset_repair__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `asset_repair__incident_id` | `uuid` | REQ, FK | Identifier of the associated incident. |
| `asset_repair__vendor_name` | `character varying(200)` | REQ | Vendor name recorded for this asset repair. |
| `asset_repair__planned_cost` | `numeric(18,0)` | CHECK | Planned cost recorded for this asset repair. |
| `asset_repair__actual_cost` | `numeric(18,0)` | CHECK | Actual cost recorded for this asset repair. |
| `asset_repair__started_at` | `timestamp with time zone` | CHECK | Timestamp of the started event. |
| `asset_repair__finished_at` | `timestamp with time zone` | CHECK | Timestamp of the finished event. |
| `asset_repair__outcome` | `text` | — | Outcome recorded for this asset repair. |
| `asset_repair__verified_by` | `uuid` | FK | User who performed the verified action. |
| `asset_repair__verified_at` | `timestamp with time zone` | — | Timestamp of the verified event. |
| `asset_repair__expense_id` | `uuid` | FK | Identifier of the associated expense. |
| `asset_repair__evidence_id` | `uuid` | FK | Identifier of the associated evidence. |
| `asset_repair__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `asset_repair__invoice_attachment_id` | `uuid` | FK | Identifier of the associated invoice attachment. |
| `asset_repair__transfer_attachment_id` | `uuid` | FK | Identifier of the associated transfer attachment. |
| `asset_repair__asset_condition` | `character varying(20)` | CHECK | Equipment condition recorded with the repair outcome. |
| `asset_transfer__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `asset_transfer__asset_id` | `uuid` | REQ, UK, FK | Identifier of the associated asset. |
| `asset_transfer__from_branch_id` | `uuid` | REQ, FK, CHECK | Branch the asset is transferred from. |
| `asset_transfer__to_branch_id` | `uuid` | REQ, FK, CHECK | Branch the asset is transferred to. |
| `asset_transfer__to_room_id` | `uuid` | FK | Identifier of the associated to room. |
| `asset_transfer__initiated_by` | `uuid` | REQ, FK | User who performed the initiated action. |
| `asset_transfer__reason` | `text` | REQ | Business reason recorded for the action. |
| `asset_transfer__handed_over_by` | `uuid` | FK, CHECK | User who performed the handed over action. |
| `asset_transfer__handed_over_at` | `timestamp with time zone` | CHECK | Timestamp of the handed over event. |
| `asset_transfer__received_by` | `uuid` | FK, CHECK | User who performed the received action. |
| `asset_transfer__received_at` | `timestamp with time zone` | CHECK | Timestamp of the received event. |
| `asset_transfer__status` | `character varying(20)` | REQ, CHECK | Transfer state: REQUESTED, IN_TRANSIT, COMPLETED or CANCELLED. |
| `asset_transfer__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `asset_transfer__transfer_date` | `date` | — | Business date selected for the equipment transfer. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `asset_incident__affected_room_id` | `room(room__id)` | `asset_incident_affected_room_id_fkey` |
| `asset_incident__assessed_by` | `user_account(user_account__id)` | `asset_incident_assessed_by_fkey` |
| `asset_incident__asset_id` | `asset(asset__id)` | `asset_incident_asset_id_fkey` |
| `asset_incident__branch_id` | `branch(branch__id)` | `asset_incident_branch_id_fkey` |
| `asset_incident__evidence_id` | `file_record(attachment__id)` | `asset_incident_evidence_id_fkey` |
| `asset_incident__replacement_asset_id` | `asset(asset__id)` | `asset_incident_replacement_asset_id_fkey` |
| `asset_incident__reported_by` | `user_account(user_account__id)` | `asset_incident_reported_by_fkey` |
| `asset_repair__evidence_id` | `file_record(attachment__id)` | `asset_repair_evidence_id_fkey` |
| `asset_repair__expense_id` | `expense_record(expense__id)` | `asset_repair_expense_id_fkey` |
| `asset_repair__incident_id` | `asset_case(asset_incident__id)` | `asset_repair_incident_id_fkey` |
| `asset_repair__invoice_attachment_id` | `file_record(attachment__id)` | `asset_repair_invoice_attachment_id_fkey` |
| `asset_repair__transfer_attachment_id` | `file_record(attachment__id)` | `asset_repair_transfer_attachment_id_fkey` |
| `asset_repair__verified_by` | `user_account(user_account__id)` | `asset_repair_verified_by_fkey` |
| `asset_transfer__asset_id` | `asset(asset__id)` | `asset_transfer_asset_id_fkey` |
| `asset_transfer__from_branch_id` | `branch(branch__id)` | `asset_transfer_from_branch_id_fkey` |
| `asset_transfer__handed_over_by` | `user_account(user_account__id)` | `asset_transfer_handed_over_by_fkey` |
| `asset_transfer__initiated_by` | `user_account(user_account__id)` | `asset_transfer_initiated_by_fkey` |
| `asset_transfer__received_by` | `user_account(user_account__id)` | `asset_transfer_received_by_fkey` |
| `asset_transfer__to_branch_id` | `branch(branch__id)` | `asset_transfer_to_branch_id_fkey` |
| `asset_transfer__to_room_id` | `room(room__id)` | `asset_transfer_to_room_id_fkey` |
| `asset_transfer__to_room_id, asset_transfer__to_branch_id` | `room(room__id, room__branch_id)` | `asset_transfer_to_room_id_to_branch_id_fkey` |

### 3.4.3.7 equipment_asset_code_counter

Stores the last number allocated for equipment codes by branch business code.

**Record types and views** `equipment_asset_code_counter`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `equipment_asset_code_counter__branch_code` | `character varying(60)` | REQ, UK | Branch business code used to scope the equipment sequence. |
| `equipment_asset_code_counter__last_number` | `numeric(53,0)` | REQ, CHECK | Most recent sequence value allocated for equipment codes in the branch. |

## 3.4.4 FE-04 Workforce Management

Holds employees, shift and attendance records, effective rules, payroll calculations and salary disbursements.

### 3.4.4.1 employee

Stores staff identity, employment status and payout details, with an optional link to the employee's GCMB account.

**Record types and views** `employee`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `employee__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `employee__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `employee__user_id` | `uuid` | UK, FK | Identifier of the associated user. |
| `employee__full_name` | `character varying(200)` | REQ | Full name recorded for this employee. |
| `employee__identity_number` | `character varying(30)` | UK | Identity document number recorded for the employee. |
| `employee__phone` | `character varying(30)` | — | Phone recorded for this employee. |
| `employee__address` | `text` | — | Address recorded for this employee. |
| `employee__bank_name` | `character varying(200)` | — | Name of the bank for the associated account. |
| `employee__bank_account` | `character varying(60)` | — | Bank account number used for the transfer or payout. |
| `employee__bank_holder` | `character varying(200)` | — | Name of the bank account holder. |
| `employee__hired_on` | `date` | REQ, CHECK | Calendar date recorded for hired. |
| `employee__resigned_on` | `date` | CHECK | Calendar date recorded for resigned. |
| `employee__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `employee__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `employee__position` | `character varying(60)` | REQ | Position recorded for this employee. |
| `employee__contact_email` | `character varying(254)` | — | Contact email recorded for this employee. |
| `employee__notes` | `text` | REQ | Notes recorded for this employee. |
| `employee__version` | `bigint` | REQ | Revision or version number. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `employee__user_id` | `user_account(user_account__id)` | `employee_user_id_fkey` |

### 3.4.4.2 shift_record

Stores shift templates, dated schedules, employee shift assignments, attendance and attendance issues across separate kinds.

**Record types and views** `attendance`, `attendance_issue`, `scheduled_shift`, `shift_assignment`, `shift_template`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `shift_template__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `shift_template__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `shift_template__start_minute` | `integer` | REQ, UK, CHECK | Start minute used by the workflow. |
| `shift_template__end_minute` | `integer` | REQ, UK, CHECK | End minute used by the workflow. |
| `shift_template__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `scheduled_shift__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `scheduled_shift__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `scheduled_shift__template_id` | `uuid` | REQ, UK, FK | Identifier of the associated template. |
| `scheduled_shift__work_date` | `date` | REQ, UK | Calendar date of the work shift. |
| `scheduled_shift__starts_at` | `timestamp with time zone` | REQ, CHECK | Timestamp of the starts event. |
| `scheduled_shift__ends_at` | `timestamp with time zone` | REQ, CHECK | Timestamp of the ends event. |
| `scheduled_shift__capacity` | `integer` | REQ, CHECK | Capacity recorded for this scheduled shift. |
| `scheduled_shift__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `scheduled_shift__created_by` | `uuid` | REQ, FK | User who performed the created action. |
| `scheduled_shift__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `scheduled_shift__version` | `bigint` | REQ | Revision or version number. |
| `shift_assignment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `shift_assignment__shift_id` | `uuid` | REQ, UK, FK | Identifier of the associated shift. |
| `shift_assignment__employee_id` | `uuid` | REQ, UK, FK | Identifier of the associated employee. |
| `shift_assignment__source` | `character varying(20)` | REQ, CHECK | Source selected from the supported values. |
| `shift_assignment__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `shift_assignment__assigned_by` | `uuid` | REQ, FK | User who performed the assigned action. |
| `shift_assignment__cancelled_at` | `timestamp with time zone` | — | Timestamp of the cancelled event. |
| `shift_assignment__reason` | `text` | — | Business reason recorded for the action. |
| `shift_assignment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `attendance__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `attendance__assignment_id` | `uuid` | REQ, UK, FK | Identifier of the associated assignment. |
| `attendance__period_id` | `uuid` | REQ, FK | Identifier of the associated period. |
| `attendance__actual_in` | `timestamp with time zone` | CHECK | Timestamp when the employee actually started work. |
| `attendance__actual_out` | `timestamp with time zone` | CHECK | Timestamp when the employee actually finished work. |
| `attendance__break_minutes` | `integer` | REQ, CHECK | Minutes deducted for breaks. |
| `attendance__worked_minutes` | `integer` | REQ, CHECK | Number of minutes of work recorded. |
| `attendance__exception_note` | `text` | — | Exception note recorded for this attendance. |
| `attendance__recorded_by` | `uuid` | REQ, FK | User who entered or recorded this information. |
| `attendance__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `attendance__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `attendance__version` | `bigint` | REQ | Revision or version number. |
| `attendance_issue__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `attendance_issue__attendance_id` | `uuid` | REQ, FK | Identifier of the associated attendance. |
| `attendance_issue__reported_by` | `uuid` | REQ, FK | User who performed the reported action. |
| `attendance_issue__description` | `text` | REQ | Descriptive details for the record. |
| `attendance_issue__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `attendance_issue__resolved_by` | `uuid` | FK | User who performed the resolved action. |
| `attendance_issue__resolved_at` | `timestamp with time zone` | — | Timestamp of the resolved event. |
| `attendance_issue__resolution` | `text` | — | Resolution recorded for the issue or variance. |
| `attendance_issue__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `attendance__assignment_id` | `shift_record(shift_assignment__id)` | `attendance_assignment_id_fkey` |
| `attendance_issue__attendance_id` | `shift_record(attendance__id)` | `attendance_issue_attendance_id_fkey` |
| `attendance_issue__reported_by` | `user_account(user_account__id)` | `attendance_issue_reported_by_fkey` |
| `attendance_issue__resolved_by` | `user_account(user_account__id)` | `attendance_issue_resolved_by_fkey` |
| `attendance__period_id` | `period_control(attendance_period__id)` | `attendance_period_id_fkey` |
| `attendance__recorded_by` | `user_account(user_account__id)` | `attendance_recorded_by_fkey` |
| `scheduled_shift__branch_id` | `branch(branch__id)` | `scheduled_shift_branch_id_fkey` |
| `scheduled_shift__created_by` | `user_account(user_account__id)` | `scheduled_shift_created_by_fkey` |
| `scheduled_shift__template_id` | `shift_record(shift_template__id)` | `scheduled_shift_template_id_fkey` |
| `shift_assignment__assigned_by` | `user_account(user_account__id)` | `shift_assignment_assigned_by_fkey` |
| `shift_assignment__employee_id` | `employee(employee__id)` | `shift_assignment_employee_id_fkey` |
| `shift_assignment__shift_id` | `shift_record(scheduled_shift__id)` | `shift_assignment_shift_id_fkey` |

### 3.4.4.3 period_control

Stores attendance periods, employee closing snapshots, payroll periods and finance period closure state. Financial postings reference the financial-period kind.

**Record types and views** `attendance_period`, `employee_attendance_closing`, `financial_period`, `payroll_period`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `attendance_period__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `attendance_period__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `attendance_period__month` | `date` | REQ, UK, CHECK | Month covered by the branch attendance period. |
| `attendance_period__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `attendance_period__closed_by` | `uuid` | FK, CHECK | User who performed the closed action. |
| `attendance_period__closed_at` | `timestamp with time zone` | CHECK | Timestamp of the closed event. |
| `attendance_period__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `attendance_period__version` | `bigint` | REQ | Revision or version number. |
| `employee_attendance_closing__period_id` | `uuid` | REQ, UK, FK | Identifier of the associated period. |
| `employee_attendance_closing__employee_id` | `uuid` | REQ, UK, FK | Identifier of the associated employee. |
| `employee_attendance_closing__closed_by` | `uuid` | REQ, FK | User who performed the closed action. |
| `employee_attendance_closing__closed_at` | `timestamp with time zone` | REQ | Timestamp of the closed event. |
| `employee_attendance_closing__source_snapshot` | `jsonb` | REQ | Point-in-time source values retained for traceability. |
| `payroll_period__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `payroll_period__month` | `date` | REQ, UK, CHECK | Month covered by the payroll cycle. |
| `payroll_period__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `payroll_period__confirmed_by` | `uuid` | FK, CHECK | User who performed the confirmed action. |
| `payroll_period__confirmed_at` | `timestamp with time zone` | CHECK | Timestamp of the confirmed event. |
| `payroll_period__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `payroll_period__version` | `bigint` | REQ | Revision or version number. |
| `financial_period__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `financial_period__month` | `date` | REQ, UK, CHECK | Month covered by the accounting period. |
| `financial_period__status` | `character varying(20)` | REQ, CHECK | Whether the financial period is OPEN or CLOSED. |
| `financial_period__closed_by` | `uuid` | FK, CHECK | User who performed the closed action. |
| `financial_period__closed_at` | `timestamp with time zone` | CHECK | Timestamp of the closed event. |
| `financial_period__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `financial_period__close_note` | `character varying(1000)` | REQ | Close note recorded for this financial period. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `attendance_period__branch_id` | `branch(branch__id)` | `attendance_period_branch_id_fkey` |
| `attendance_period__closed_by` | `user_account(user_account__id)` | `attendance_period_closed_by_fkey` |
| `employee_attendance_closing__closed_by` | `user_account(user_account__id)` | `employee_attendance_closing_closed_by_fkey` |
| `employee_attendance_closing__employee_id` | `employee(employee__id)` | `employee_attendance_closing_employee_id_fkey` |
| `employee_attendance_closing__period_id` | `period_control(attendance_period__id)` | `employee_attendance_closing_period_id_fkey` |
| `financial_period__closed_by` | `user_account(user_account__id)` | `financial_period_closed_by_fkey` |
| `payroll_period__confirmed_by` | `user_account(user_account__id)` | `payroll_period_confirmed_by_fkey` |

### 3.4.4.4 effective_rule

Stores hourly rate history, branch rates, payroll settings, calendars and effective-dated operating policies used by workforce and finance calculations.

**Record types and views** `branch_employee_pay_rate`, `employee_pay_rate`, `operating_policy`, `payroll_calendar`, `payroll_calendar_year`, `payroll_setting`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `employee_pay_rate__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `employee_pay_rate__employee_id` | `uuid` | REQ, FK, EXCL | Identifier of the associated employee. |
| `employee_pay_rate__valid_from` | `date` | REQ, CHECK | Start of the period during which this record applies. |
| `employee_pay_rate__valid_to` | `date` | CHECK | End of the period during which this record applies. |
| `employee_pay_rate__hourly_rate` | `numeric(18,0)` | REQ, CHECK | Base pay per hour at the applicable rate. |
| `employee_pay_rate__changed_by` | `uuid` | REQ, FK | User who performed the changed action. |
| `employee_pay_rate__reason` | `text` | REQ | Business reason recorded for the action. |
| `employee_pay_rate__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `branch_employee_pay_rate__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `branch_employee_pay_rate__employee_id` | `uuid` | REQ, UK, FK | Identifier of the associated employee. |
| `branch_employee_pay_rate__effective_from` | `date` | REQ, UK | Date from which the rate or setting applies. |
| `branch_employee_pay_rate__hourly_rate` | `numeric(15,0)` | REQ, CHECK | Base pay per hour at the applicable rate. |
| `payroll_setting__effective_from` | `date` | REQ, UK | Date from which the rate or setting applies. |
| `payroll_setting__normal_multiplier` | `numeric(10,4)` | REQ, CHECK | Normal multiplier recorded for this payroll setting. |
| `payroll_setting__rest_multiplier` | `numeric(10,4)` | REQ, CHECK | Rest multiplier recorded for this payroll setting. |
| `payroll_setting__holiday_multiplier` | `numeric(10,4)` | REQ, CHECK | Holiday multiplier recorded for this payroll setting. |
| `payroll_setting__night_rate` | `numeric(10,4)` | REQ, CHECK | Night rate recorded for this payroll setting. |
| `payroll_setting__changed_by` | `uuid` | REQ, FK | User who performed the changed action. |
| `payroll_setting__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `operating_policy__id` | `uuid` | REQ, UK | Identifier of this effective-dated policy record. |
| `operating_policy__policy_key` | `character varying(40)` | REQ, CHECK | Policy identifier used by the application to select the applicable rule. |
| `operating_policy__amount` | `numeric(14,0)` | REQ, CHECK | Configured monetary value of the rule, such as an approval threshold or attendance reward. |
| `operating_policy__effective_from` | `date` | REQ | First business date on which this policy version applies. |
| `operating_policy__changed_by` | `uuid` | FK | Account that saved this policy version. |
| `operating_policy__changed_at` | `timestamp with time zone` | REQ | Timestamp when this policy version was saved. |
| `operating_policy__reason` | `character varying(500)` | REQ | Reason recorded for the policy change. |
| `operating_policy__threshold_hours` | `integer` | CHECK | Monthly attendance-hours threshold for an attendance reward. |
| `payroll_calendar_year__year` | `integer` | REQ, UK, CHECK | Year recorded for this payroll calendar year. |
| `payroll_calendar_year__confirmed_by` | `uuid` | REQ, FK | User who performed the confirmed action. |
| `payroll_calendar_year__confirmed_at` | `timestamp with time zone` | REQ | Timestamp of the confirmed event. |
| `payroll_calendar__work_date` | `date` | REQ, UK | Calendar date of the work shift. |
| `payroll_calendar__day_kind` | `character varying(10)` | REQ, CHECK | Calendar class used to determine the applicable payroll rate. |
| `payroll_calendar__description` | `character varying(500)` | REQ | Descriptive details for the record. |
| `payroll_calendar__changed_by` | `uuid` | REQ, FK | User who performed the changed action. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `branch_employee_pay_rate__branch_id` | `branch(branch__id)` | `branch_employee_pay_rate_branch_id_fkey` |
| `branch_employee_pay_rate__employee_id` | `employee(employee__id)` | `branch_employee_pay_rate_employee_id_fkey` |
| `employee_pay_rate__changed_by` | `user_account(user_account__id)` | `employee_pay_rate_changed_by_fkey` |
| `employee_pay_rate__employee_id` | `employee(employee__id)` | `employee_pay_rate_employee_id_fkey` |
| `operating_policy__changed_by` | `user_account(user_account__id)` | `operating_policy_changed_by_fkey` |
| `payroll_calendar__changed_by` | `user_account(user_account__id)` | `payroll_calendar_changed_by_fkey` |
| `payroll_calendar_year__confirmed_by` | `user_account(user_account__id)` | `payroll_calendar_year_confirmed_by_fkey` |
| `payroll_setting__changed_by` | `user_account(user_account__id)` | `payroll_setting_changed_by_fkey` |

### 3.4.4.5 payroll_calculation

Stores branch salary submissions, employee payroll results and components of each calculation. Components can trace to attendance and pay rates.

**Record types and views** `branch_payroll_submission`, `payroll_component`, `payroll_entry`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `branch_payroll_submission__period_id` | `uuid` | REQ, UK, FK | Identifier of the associated period. |
| `branch_payroll_submission__employee_id` | `uuid` | REQ, UK, FK | Identifier of the associated employee. |
| `branch_payroll_submission__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `branch_payroll_submission__minutes` | `bigint` | REQ, CHECK | Number of minutes included in the payroll component or submission. |
| `branch_payroll_submission__wage` | `numeric(18,0)` | REQ, CHECK | Wage recorded for this branch payroll submission. |
| `branch_payroll_submission__bonus` | `numeric(18,0)` | REQ, CHECK | Bonus recorded for this branch payroll submission. |
| `branch_payroll_submission__penalty` | `numeric(18,0)` | REQ, CHECK | Penalty recorded for this branch payroll submission. |
| `branch_payroll_submission__reason` | `text` | REQ | Business reason recorded for the action. |
| `branch_payroll_submission__source_snapshot` | `jsonb` | REQ | Point-in-time source values retained for traceability. |
| `branch_payroll_submission__submitted_by` | `uuid` | REQ, FK | User who submitted the record. |
| `branch_payroll_submission__submitted_at` | `timestamp with time zone` | REQ | Timestamp when the record was submitted. |
| `payroll_entry__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `payroll_entry__period_id` | `uuid` | REQ, UK, FK | Identifier of the associated period. |
| `payroll_entry__employee_id` | `uuid` | REQ, UK, FK | Identifier of the associated employee. |
| `payroll_entry__gross_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for gross. |
| `payroll_entry__deduction_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for deduction. |
| `payroll_entry__net_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for net. |
| `payroll_entry__bank_name_snapshot` | `character varying(200)` | — | Bank name recorded when the payroll entry was calculated. |
| `payroll_entry__bank_account_snapshot` | `character varying(60)` | — | Bank account number recorded when the payroll entry was calculated. |
| `payroll_entry__bank_holder_snapshot` | `character varying(200)` | — | Payee name recorded when the payroll entry was calculated. |
| `payroll_entry__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `payroll_entry__submitted_branch_id` | `uuid` | FK | Identifier of the associated submitted branch. |
| `payroll_component__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `payroll_component__payroll_entry_id` | `uuid` | REQ, FK | Identifier of the associated payroll entry. |
| `payroll_component__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `payroll_component__attendance_id` | `uuid` | FK | Identifier of the associated attendance. |
| `payroll_component__pay_rate_id` | `uuid` | FK | Identifier of the associated pay rate. |
| `payroll_component__kind` | `character varying(25)` | REQ, CHECK | Business classification used by the workflow. |
| `payroll_component__minutes` | `integer` | REQ, CHECK | Number of minutes included in the payroll component or submission. |
| `payroll_component__hourly_rate_snapshot` | `numeric(18,0)` | REQ, CHECK | Hourly pay rate applied to this calculation. |
| `payroll_component__multiplier` | `numeric(18,4)` | REQ, CHECK | Wage multiplier applied to the hourly rate. |
| `payroll_component__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `payroll_component__calculation_snapshot` | `jsonb` | REQ | Inputs and results retained for tracing the calculation. |
| `payroll_component__reason` | `text` | REQ | Business reason recorded for the action. |
| `payroll_component__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `branch_payroll_submission__branch_id` | `branch(branch__id)` | `branch_payroll_submission_branch_id_fkey` |
| `branch_payroll_submission__employee_id` | `employee(employee__id)` | `branch_payroll_submission_employee_id_fkey` |
| `branch_payroll_submission__period_id` | `period_control(payroll_period__id)` | `branch_payroll_submission_period_id_fkey` |
| `branch_payroll_submission__submitted_by` | `user_account(user_account__id)` | `branch_payroll_submission_submitted_by_fkey` |
| `payroll_component__attendance_id` | `shift_record(attendance__id)` | `payroll_component_attendance_id_fkey` |
| `payroll_component__branch_id` | `branch(branch__id)` | `payroll_component_branch_id_fkey` |
| `payroll_component__pay_rate_id` | `effective_rule(employee_pay_rate__id)` | `payroll_component_pay_rate_id_fkey` |
| `payroll_component__payroll_entry_id` | `payroll_calculation(payroll_entry__id)` | `payroll_component_payroll_entry_id_fkey` |
| `payroll_entry__employee_id` | `employee(employee__id)` | `payroll_entry_employee_id_fkey` |
| `payroll_entry__period_id` | `period_control(payroll_period__id)` | `payroll_entry_period_id_fkey` |
| `payroll_entry__submitted_branch_id` | `branch(branch__id)` | `payroll_entry_submitted_branch_id_fkey` |

### 3.4.4.6 payroll_disbursement

Stores salary advances, advance applications, individual salary payments, payment batches and the evidence for both individual and batch payments.

**Record types and views** `advance_application`, `salary_advance`, `salary_payment`, `salary_payment_batch`, `salary_payment_batch_evidence`, `salary_payment_evidence`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `salary_advance__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `salary_advance__employee_id` | `uuid` | REQ, FK | Identifier of the associated employee. |
| `salary_advance__period_id` | `uuid` | REQ, FK | Identifier of the associated period. |
| `salary_advance__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `salary_advance__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `salary_advance__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `salary_advance__paid_at` | `timestamp with time zone` | CHECK | Timestamp of the paid event. |
| `salary_advance__processed_by` | `uuid` | REQ, FK | User who processed the transaction or request. |
| `salary_advance__external_reference` | `character varying(200)` | — | Reference supplied by an external system or transaction. |
| `salary_advance__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `salary_advance__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `advance_application__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `advance_application__advance_id` | `uuid` | REQ, UK, FK | Identifier of the associated advance. |
| `advance_application__payroll_entry_id` | `uuid` | REQ, FK | Identifier of the associated payroll entry. |
| `advance_application__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `advance_application__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `salary_payment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `salary_payment__payroll_entry_id` | `uuid` | REQ, UK, FK | Identifier of the associated payroll entry. |
| `salary_payment__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `salary_payment__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `salary_payment__paid_at` | `timestamp with time zone` | CHECK | Timestamp of the paid event. |
| `salary_payment__external_reference` | `character varying(200)` | — | Reference supplied by an external system or transaction. |
| `salary_payment__failure_reason` | `text` | — | Failure reason recorded for this salary payment. |
| `salary_payment__processed_by` | `uuid` | REQ, FK | User who processed the transaction or request. |
| `salary_payment__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `salary_payment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `salary_payment__batch_id` | `uuid` | FK | Transfer batch containing this salary payment, when paid in a batch. |
| `salary_payment_evidence__payment_id` | `uuid` | REQ, UK, FK | Identifier of the associated payment. |
| `salary_payment_evidence__object_key` | `text` | REQ | Storage key used by the backend to retrieve the file bytes. |
| `salary_payment_evidence__original_name` | `character varying(200)` | REQ | Original uploaded filename. |
| `salary_payment_evidence__mime_type` | `character varying(100)` | REQ | Media type of the uploaded file. |
| `salary_payment_evidence__byte_size` | `bigint` | REQ, CHECK | Size of the file in bytes. |
| `salary_payment_evidence__sha256` | `character varying(64)` | REQ | Hexadecimal SHA-256 checksum of the file contents. |
| `salary_payment_evidence__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `salary_payment_batch__id` | `uuid` | REQ, UK | Identifier of the salary payment batch. |
| `salary_payment_batch__payroll_period_id` | `uuid` | REQ, FK | Payroll period paid by the batch. |
| `salary_payment_batch__branch_id` | `uuid` | REQ, FK | Operating branch of the employees selected for the batch. |
| `salary_payment_batch__payment_date` | `date` | REQ | Business date of the batch payment. |
| `salary_payment_batch__bank_name` | `character varying(200)` | — | Name of the transferring bank recorded with the batch, when supplied. |
| `salary_payment_batch__external_reference` | `character varying(200)` | — | External bank or transfer reference recorded with the batch, when supplied. |
| `salary_payment_batch__created_by` | `uuid` | REQ, FK | Account that recorded the batch. |
| `salary_payment_batch__created_at` | `timestamp with time zone` | REQ | Timestamp when the batch was recorded. |
| `salary_payment_batch_evidence__batch_id` | `uuid` | REQ, UK, FK | Salary payment batch covered by this evidence. |
| `salary_payment_batch_evidence__object_key` | `text` | REQ | Storage key for the batch payment proof. |
| `salary_payment_batch_evidence__original_name` | `character varying(200)` | REQ | Original file name of the payment proof. |
| `salary_payment_batch_evidence__mime_type` | `character varying(100)` | REQ | Media type of the proof file. |
| `salary_payment_batch_evidence__byte_size` | `bigint` | REQ, CHECK | Size of the payment proof in bytes. |
| `salary_payment_batch_evidence__sha256` | `character varying(64)` | REQ | SHA-256 digest of the proof file. |
| `salary_payment_batch_evidence__created_at` | `timestamp with time zone` | REQ | Timestamp when the proof metadata was stored. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `advance_application__advance_id` | `payroll_disbursement(salary_advance__id)` | `advance_application_advance_id_fkey` |
| `advance_application__payroll_entry_id` | `payroll_calculation(payroll_entry__id)` | `advance_application_payroll_entry_id_fkey` |
| `salary_advance__branch_id` | `branch(branch__id)` | `salary_advance_branch_id_fkey` |
| `salary_advance__employee_id` | `employee(employee__id)` | `salary_advance_employee_id_fkey` |
| `salary_advance__period_id` | `period_control(payroll_period__id)` | `salary_advance_period_id_fkey` |
| `salary_advance__processed_by` | `user_account(user_account__id)` | `salary_advance_processed_by_fkey` |
| `salary_payment_batch__branch_id` | `branch(branch__id)` | `salary_payment_batch_branch_id_fkey` |
| `salary_payment_batch__created_by` | `user_account(user_account__id)` | `salary_payment_batch_created_by_fkey` |
| `salary_payment_batch_evidence__batch_id` | `payroll_disbursement(salary_payment_batch__id)` | `salary_payment_batch_evidence_batch_id_fkey` |
| `salary_payment__batch_id` | `payroll_disbursement(salary_payment_batch__id)` | `salary_payment_batch_id_fkey` |
| `salary_payment_batch__payroll_period_id` | `period_control(payroll_period__id)` | `salary_payment_batch_payroll_period_id_fkey` |
| `salary_payment_evidence__payment_id` | `payroll_disbursement(salary_payment__id)` | `salary_payment_evidence_payment_id_fkey` |
| `salary_payment__payroll_entry_id` | `payroll_calculation(payroll_entry__id)` | `salary_payment_payroll_entry_id_fkey` |
| `salary_payment__processed_by` | `user_account(user_account__id)` | `salary_payment_processed_by_fkey` |

## 3.4.5 FE-05 Business Performance Management

Holds financial accounts, bank transactions, cash closing, drawer activity, expenses, transfers, ledger entries and reporting lineage.

### 3.4.5.1 financial_account

Stores the account records used for branch cash, bank transactions and other ledger entries. The kind of financial account is carried in its business fields.

**Record types and views** `financial_account`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `financial_account__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `financial_account__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `financial_account__name` | `character varying(200)` | REQ | Display name. |
| `financial_account__kind` | `character varying(25)` | REQ, CHECK | Business classification used by the workflow. |
| `financial_account__branch_id` | `uuid` | FK, CHECK | Operating branch associated with the record. |
| `financial_account__bank_name` | `character varying(200)` | — | Name of the bank for the associated account. |
| `financial_account__bank_account_number` | `character varying(60)` | — | Bank account number. |
| `financial_account__account_holder` | `character varying(200)` | — | Account holder. |
| `financial_account__active` | `boolean` | REQ | Whether the record is active. |
| `financial_account__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `financial_account__branch_id` | `branch(branch__id)` | `financial_account_branch_id_fkey` |

### 3.4.5.2 bank_transaction

Stores incoming banking events and the metadata used to match, review and resolve them. Customer payments can refer to the originating event.

**Record types and views** `bank_transaction`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `bank_transaction__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `bank_transaction__account_id` | `uuid` | REQ, UK, FK | Receiving account. |
| `bank_transaction__provider` | `character varying(30)` | REQ, UK | Provider. |
| `bank_transaction__external_id` | `character varying(120)` | REQ, UK | External transaction identifier. |
| `bank_transaction__direction` | `character varying(10)` | REQ, CHECK | Direction selected from the supported values. |
| `bank_transaction__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `bank_transaction__transfer_content` | `text` | REQ | Transfer description. |
| `bank_transaction__occurred_at` | `timestamp with time zone` | REQ | Timestamp when the source event occurred. |
| `bank_transaction__match_status` | `character varying(20)` | REQ, CHECK | Match status selected from the supported values. |
| `bank_transaction__raw_payload` | `jsonb` | REQ | Original payload retained from the bank transaction provider. |
| `bank_transaction__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `bank_transaction__exception_reason` | `character varying(40)` | — | Exception reason recorded for this bank transaction. |
| `bank_transaction__resolution_status` | `character varying(20)` | REQ, CHECK | Resolution status selected from the supported values. |
| `bank_transaction__resolved_at` | `timestamp with time zone` | CHECK | Timestamp of the resolved event. |
| `bank_transaction__resolved_by` | `uuid` | FK, CHECK | User who performed the resolved action. |
| `bank_transaction__resolution_note` | `character varying(1000)` | CHECK | Explanation recorded when resolving or rejecting the request. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `bank_transaction__account_id` | `financial_account(financial_account__id)` | `bank_transaction_account_id_fkey` |
| `bank_transaction__resolved_by` | `user_account(user_account__id)` | `bank_transaction_resolved_by_fkey` |

### 3.4.5.3 cash_closing_record

Stores branch cash closings, handover and reconciliation records, evidence and report revisions. The current report points to the chosen closing revision through a composite key.

**Record types and views** `cash_closing_evidence`, `cash_closing_handover`, `cash_closing_report`, `cash_closing_report_revision`, `cash_closing_revision_evidence`, `cash_reconciliation`, `daily_cash_closing`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `daily_cash_closing__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `daily_cash_closing__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `daily_cash_closing__account_id` | `uuid` | REQ, UK, FK | Identifier of the associated account. |
| `daily_cash_closing__business_date` | `date` | REQ, UK | Operating date used for reconciliation and reporting. |
| `daily_cash_closing__opening_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for opening. |
| `daily_cash_closing__cash_in` | `numeric(18,0)` | REQ, CHECK | Cash in recorded for this daily cash closing. |
| `daily_cash_closing__cash_out` | `numeric(18,0)` | REQ, CHECK | Cash out recorded for this daily cash closing. |
| `daily_cash_closing__expected_closing` | `numeric(18,0)` | REQ, CHECK | Cash balance expected at the end of the business day. |
| `daily_cash_closing__actual_closing` | `numeric(18,0)` | REQ, CHECK | Cash physically counted at the end of the business day. |
| `daily_cash_closing__variance` | `numeric(18,0)` | REQ, CHECK | Difference between actual and expected cash. |
| `daily_cash_closing__explanation` | `text` | CHECK | Explanation recorded for this daily cash closing. |
| `daily_cash_closing__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `daily_cash_closing__submitted_by` | `uuid` | REQ, FK | User who submitted the record. |
| `daily_cash_closing__submitted_at` | `timestamp with time zone` | — | Timestamp when the record was submitted. |
| `daily_cash_closing__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `daily_cash_closing__source_snapshot` | `jsonb` | REQ | Point-in-time source values retained for traceability. |
| `cash_closing_report__closing_id` | `uuid` | REQ, UK, FK | Identifier of the associated closing. |
| `cash_closing_report__revision` | `integer` | REQ, FK | Revision number of the closing report. |
| `cash_closing_report__state` | `character varying(25)` | REQ, CHECK | Current workflow state. |
| `cash_closing_report_revision__closing_id` | `uuid` | REQ, UK, FK | Identifier of the associated closing. |
| `cash_closing_report_revision__revision` | `integer` | REQ, UK, CHECK | Revision number of the closing report. |
| `cash_closing_report_revision__payload` | `jsonb` | REQ | Submitted closing report snapshot for this revision. |
| `cash_closing_report_revision__submitted_by` | `uuid` | REQ, FK | User who submitted the record. |
| `cash_closing_report_revision__submitted_at` | `timestamp with time zone` | REQ | Timestamp when the record was submitted. |
| `cash_reconciliation__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `cash_reconciliation__closing_id` | `uuid` | REQ, FK | Identifier of the associated closing. |
| `cash_reconciliation__reviewed_by` | `uuid` | REQ, FK | User who reviewed the record. |
| `cash_reconciliation__decision` | `character varying(25)` | REQ, CHECK | Decision selected from the supported values. |
| `cash_reconciliation__note` | `text` | REQ | Additional information recorded by the operator. |
| `cash_reconciliation__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `cash_closing_handover__closing_id` | `uuid` | REQ, UK, FK | Identifier of the associated closing. |
| `cash_closing_handover__account_id` | `uuid` | REQ, UK, FK | Identifier of the associated account. |
| `cash_closing_handover__requested_by` | `uuid` | REQ, FK | User who submitted the request. |
| `cash_closing_handover__requested_at` | `timestamp with time zone` | REQ, CHECK | Timestamp when the request was submitted. |
| `cash_closing_handover__received_by` | `uuid` | FK, CHECK | User who performed the received action. |
| `cash_closing_handover__received_at` | `timestamp with time zone` | CHECK | Timestamp of the received event. |
| `cash_closing_evidence__closing_id` | `uuid` | REQ, UK, FK | Identifier of the associated closing. |
| `cash_closing_evidence__original_name` | `character varying(200)` | REQ | Original uploaded filename. |
| `cash_closing_evidence__mime_type` | `character varying(100)` | REQ | Media type of the uploaded file. |
| `cash_closing_evidence__object_key` | `character varying(200)` | REQ | Storage key used by the backend to retrieve the file bytes. |
| `cash_closing_revision_evidence__closing_id` | `uuid` | REQ, UK, FK | Identifier of the associated closing. |
| `cash_closing_revision_evidence__revision` | `integer` | REQ, UK, FK | Revision number of the closing report. |
| `cash_closing_revision_evidence__original_name` | `character varying(200)` | REQ | Original uploaded filename. |
| `cash_closing_revision_evidence__mime_type` | `character varying(100)` | REQ | Media type of the uploaded file. |
| `cash_closing_revision_evidence__object_key` | `character varying(200)` | REQ | Storage key used by the backend to retrieve the file bytes. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `cash_closing_evidence__closing_id` | `cash_closing_record(daily_cash_closing__id)` | `cash_closing_evidence_closing_id_fkey` |
| `cash_closing_handover__account_id` | `financial_account(financial_account__id)` | `cash_closing_handover_account_id_fkey` |
| `cash_closing_handover__closing_id` | `cash_closing_record(daily_cash_closing__id)` | `cash_closing_handover_closing_id_fkey` |
| `cash_closing_handover__received_by` | `user_account(user_account__id)` | `cash_closing_handover_received_by_fkey` |
| `cash_closing_handover__requested_by` | `user_account(user_account__id)` | `cash_closing_handover_requested_by_fkey` |
| `cash_closing_report__closing_id` | `cash_closing_record(daily_cash_closing__id)` | `cash_closing_report_closing_id_fkey` |
| `cash_closing_report__closing_id, cash_closing_report__revision` | `cash_closing_record(cash_closing_report_revision__closing_id, cash_closing_report_revision__revision)` | `cash_closing_report_closing_id_revision_fkey` |
| `cash_closing_report_revision__closing_id` | `cash_closing_record(daily_cash_closing__id)` | `cash_closing_report_revision_closing_id_fkey` |
| `cash_closing_report_revision__submitted_by` | `user_account(user_account__id)` | `cash_closing_report_revision_submitted_by_fkey` |
| `cash_closing_revision_evidence__closing_id, cash_closing_revision_evidence__revision` | `cash_closing_record(cash_closing_report_revision__closing_id, cash_closing_report_revision__revision)` | `cash_closing_revision_evidence_closing_id_revision_fkey` |
| `cash_reconciliation__closing_id` | `cash_closing_record(daily_cash_closing__id)` | `cash_reconciliation_closing_id_fkey` |
| `cash_reconciliation__reviewed_by` | `user_account(user_account__id)` | `cash_reconciliation_reviewed_by_fkey` |
| `daily_cash_closing__account_id` | `financial_account(financial_account__id)` | `daily_cash_closing_account_id_fkey` |
| `daily_cash_closing__branch_id` | `branch(branch__id)` | `daily_cash_closing_branch_id_fkey` |
| `daily_cash_closing__submitted_by` | `user_account(user_account__id)` | `daily_cash_closing_submitted_by_fkey` |

### 3.4.5.4 drawer_operation

Stores drawer funding, remittance and shift handover activity. Outgoing and incoming shift records are matched by branch, business date and shift number in the application.

**Record types and views** `cash_drawer_funding`, `cash_drawer_remittance`, `shift_cash_dispatch`, `shift_cash_handover`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `cash_drawer_funding__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `cash_drawer_funding__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `cash_drawer_funding__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `cash_drawer_funding__account_id` | `uuid` | REQ, UK, FK | Identifier of the associated account. |
| `cash_drawer_funding__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `cash_drawer_funding__reason` | `text` | REQ, CHECK | Business reason recorded for the action. |
| `cash_drawer_funding__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `cash_drawer_funding__requested_by` | `uuid` | REQ, FK | User who submitted the request. |
| `cash_drawer_funding__requested_at` | `timestamp with time zone` | REQ | Timestamp when the request was submitted. |
| `cash_drawer_funding__idempotency_key` | `uuid` | REQ, UK | Request key used to identify repeated submissions. |
| `cash_drawer_funding__processed_by` | `uuid` | FK, CHECK | User who processed the transaction or request. |
| `cash_drawer_funding__processed_at` | `timestamp with time zone` | CHECK | Timestamp when the transaction or request was processed. |
| `cash_drawer_funding__payment_reference` | `character varying(200)` | REQ | Bank reference or proof reference for the payment. |
| `cash_drawer_funding__resolution_note` | `text` | REQ, CHECK | Explanation recorded when resolving or rejecting the request. |
| `cash_drawer_funding__recipient_name` | `character varying(200)` | CHECK | Name of the person receiving the payment. |
| `cash_drawer_funding__recipient_bank_name` | `character varying(200)` | CHECK | Name of the recipient’s bank. |
| `cash_drawer_funding__recipient_bank_account` | `character varying(60)` | CHECK | Bank account number used for the recipient’s transfer. |
| `cash_drawer_funding__recipient_bank_holder` | `character varying(200)` | CHECK | Registered holder of the recipient’s bank account. |
| `cash_drawer_funding__evidence_original_name` | `character varying(255)` | CHECK | Original filename of the evidence file. |
| `cash_drawer_funding__evidence_mime_type` | `character varying(100)` | CHECK | Media type of the evidence file. |
| `cash_drawer_funding__evidence_object_key` | `text` | CHECK | Storage key for the evidence file. |
| `cash_drawer_remittance__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `cash_drawer_remittance__account_id` | `uuid` | REQ, FK | Identifier of the associated account. |
| `cash_drawer_remittance__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `cash_drawer_remittance__occurred_at` | `timestamp with time zone` | REQ | Timestamp when the source event occurred. |
| `cash_drawer_remittance__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `cash_drawer_remittance__reason` | `text` | REQ, CHECK | Business reason recorded for the action. |
| `cash_drawer_remittance__reference` | `character varying(200)` | REQ | Reference recorded for this cash drawer remittance. |
| `cash_drawer_remittance__recorded_by` | `uuid` | REQ, FK | User who entered or recorded this information. |
| `cash_drawer_remittance__idempotency_key` | `uuid` | REQ, UK | Request key used to identify repeated submissions. |
| `cash_drawer_remittance__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `cash_drawer_remittance__balance_before` | `numeric(18,0)` | CHECK | Cash drawer balance immediately before the remittance. |
| `cash_drawer_remittance__full_sweep` | `boolean` | REQ, CHECK | Whether the remittance empties the cash drawer balance. |
| `cash_drawer_remittance__source_business_date` | `date` | — | Business date through which the remittance draws eligible drawer cash. |
| `shift_cash_dispatch__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `shift_cash_dispatch__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `shift_cash_dispatch__business_date` | `date` | REQ, UK | Operating date used for reconciliation and reporting. |
| `shift_cash_dispatch__shift_number` | `smallint` | REQ, UK, CHECK | Shift number recorded for this shift cash dispatch. |
| `shift_cash_dispatch__expected_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for expected. |
| `shift_cash_dispatch__actual_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for actual. |
| `shift_cash_dispatch__variance` | `numeric(18,0)` | — | Difference between actual and expected cash. |
| `shift_cash_dispatch__source_revision` | `uuid` | REQ | Source revision recorded for this shift cash dispatch. |
| `shift_cash_dispatch__source_snapshot` | `jsonb` | REQ | Point-in-time source values retained for traceability. |
| `shift_cash_dispatch__note` | `text` | REQ, CHECK | Additional information recorded by the operator. |
| `shift_cash_dispatch__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `shift_cash_dispatch__handed_by` | `uuid` | REQ, FK | User who performed the handed action. |
| `shift_cash_dispatch__handed_at` | `timestamp with time zone` | REQ | Timestamp of the handed event. |
| `shift_cash_dispatch__resolved_by` | `uuid` | FK, CHECK | User who performed the resolved action. |
| `shift_cash_dispatch__resolved_at` | `timestamp with time zone` | CHECK | Timestamp of the resolved event. |
| `shift_cash_dispatch__resolution` | `text` | REQ, CHECK | Resolution recorded for the issue or variance. |
| `shift_cash_handover__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `shift_cash_handover__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `shift_cash_handover__business_date` | `date` | REQ, UK | Operating date used for reconciliation and reporting. |
| `shift_cash_handover__shift_number` | `smallint` | REQ, UK, CHECK | Shift number recorded for this shift cash handover. |
| `shift_cash_handover__expected_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for expected. |
| `shift_cash_handover__actual_amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount for actual. |
| `shift_cash_handover__variance` | `numeric(18,0)` | — | Difference between actual and expected cash. |
| `shift_cash_handover__source_revision` | `uuid` | REQ | Source revision recorded for this shift cash handover. |
| `shift_cash_handover__source_snapshot` | `jsonb` | REQ | Point-in-time source values retained for traceability. |
| `shift_cash_handover__note` | `text` | REQ, CHECK | Additional information recorded by the operator. |
| `shift_cash_handover__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `shift_cash_handover__received_by` | `uuid` | REQ, FK | User who performed the received action. |
| `shift_cash_handover__received_at` | `timestamp with time zone` | REQ | Timestamp of the received event. |
| `shift_cash_handover__resolved_by` | `uuid` | FK, CHECK | User who performed the resolved action. |
| `shift_cash_handover__resolved_at` | `timestamp with time zone` | CHECK | Timestamp of the resolved event. |
| `shift_cash_handover__resolution` | `text` | REQ, CHECK | Resolution recorded for the issue or variance. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `cash_drawer_funding__account_id` | `financial_account(financial_account__id)` | `cash_drawer_funding_account_id_fkey` |
| `cash_drawer_funding__branch_id` | `branch(branch__id)` | `cash_drawer_funding_branch_id_fkey` |
| `cash_drawer_funding__processed_by` | `user_account(user_account__id)` | `cash_drawer_funding_processed_by_fkey` |
| `cash_drawer_funding__requested_by` | `user_account(user_account__id)` | `cash_drawer_funding_requested_by_fkey` |
| `cash_drawer_remittance__account_id` | `financial_account(financial_account__id)` | `cash_drawer_remittance_account_id_fkey` |
| `cash_drawer_remittance__branch_id` | `branch(branch__id)` | `cash_drawer_remittance_branch_id_fkey` |
| `cash_drawer_remittance__recorded_by` | `user_account(user_account__id)` | `cash_drawer_remittance_recorded_by_fkey` |
| `shift_cash_dispatch__branch_id` | `branch(branch__id)` | `shift_cash_dispatch_branch_id_fkey` |
| `shift_cash_dispatch__handed_by` | `user_account(user_account__id)` | `shift_cash_dispatch_handed_by_fkey` |
| `shift_cash_dispatch__resolved_by` | `user_account(user_account__id)` | `shift_cash_dispatch_resolved_by_fkey` |
| `shift_cash_handover__branch_id` | `branch(branch__id)` | `shift_cash_handover_branch_id_fkey` |
| `shift_cash_handover__received_by` | `user_account(user_account__id)` | `shift_cash_handover_received_by_fkey` |
| `shift_cash_handover__resolved_by` | `user_account(user_account__id)` | `shift_cash_handover_resolved_by_fkey` |

### 3.4.5.5 fund_transfer_record

Stores transfers between ledger accounts and transfers into the accountant's operating fund as separate business kinds.

**Record types and views** `finance_fund_transfer`, `fund_transfer`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `fund_transfer__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `fund_transfer__from_account_id` | `uuid` | FK, CHECK | Account from which the funds are debited. |
| `fund_transfer__to_account_id` | `uuid` | REQ, FK, CHECK | Account to which the funds are credited. |
| `fund_transfer__kind` | `character varying(20)` | REQ, CHECK | Business classification used by the workflow. |
| `fund_transfer__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `fund_transfer__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `fund_transfer__occurred_at` | `timestamp with time zone` | — | Timestamp when the source event occurred. |
| `fund_transfer__external_reference` | `character varying(200)` | — | Reference supplied by an external system or transaction. |
| `fund_transfer__processed_by` | `uuid` | REQ, FK | User who processed the transaction or request. |
| `fund_transfer__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `fund_transfer__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_fund_transfer__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_fund_transfer__code` | `character varying(40)` | REQ, UK | Business code used to identify the record. |
| `finance_fund_transfer__amount` | `numeric(14,2)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `finance_fund_transfer__sent_on` | `date` | REQ | Calendar date recorded for sent. |
| `finance_fund_transfer__transfer_reference` | `character varying(200)` | — | Transfer reference recorded for this finance fund transfer. |
| `finance_fund_transfer__sent_by` | `uuid` | REQ, FK | User who performed the sent action. |
| `finance_fund_transfer__sent_at` | `timestamp with time zone` | REQ | Timestamp of the sent event. |
| `finance_fund_transfer__received_by` | `uuid` | FK, CHECK | User who performed the received action. |
| `finance_fund_transfer__received_at` | `timestamp with time zone` | CHECK | Timestamp of the received event. |
| `finance_fund_transfer__status` | `character varying(24)` | REQ, CHECK | Current lifecycle status. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `finance_fund_transfer__received_by` | `user_account(user_account__id)` | `finance_fund_transfer_received_by_fkey` |
| `finance_fund_transfer__sent_by` | `user_account(user_account__id)` | `finance_fund_transfer_sent_by_fkey` |
| `fund_transfer__from_account_id` | `financial_account(financial_account__id)` | `fund_transfer_from_account_id_fkey` |
| `fund_transfer__processed_by` | `user_account(user_account__id)` | `fund_transfer_processed_by_fkey` |
| `fund_transfer__to_account_id` | `financial_account(financial_account__id)` | `fund_transfer_to_account_id_fkey` |

### 3.4.5.6 expense_record

Stores recorded expenses, payment and reimbursement requests, recurring expense definitions and their due periods.

**Record types and views** `expense`, `finance_expense_request`, `finance_recurring_expense`, `finance_recurring_expense_period`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `expense__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `expense__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `expense__code` | `character varying(60)` | REQ, UK | Business code used to identify the record. |
| `expense__category_id` | `uuid` | REQ, FK | Identifier of the associated category. |
| `expense__class_snapshot` | `character varying(10)` | REQ, CHECK | Class captured when the record was produced. |
| `expense__kind` | `character varying(20)` | REQ, CHECK | Business classification used by the workflow. |
| `expense__payment_source` | `character varying(20)` | REQ, CHECK | Payment source selected from the supported values. |
| `expense__personal_payer_id` | `uuid` | FK, CHECK | Identifier of the associated personal payer. |
| `expense__requested_by` | `uuid` | REQ, FK | User who submitted the request. |
| `expense__recipient_name` | `character varying(200)` | REQ | Name of the person receiving the payment. |
| `expense__recipient_bank` | `character varying(200)` | — | Recipient bank recorded for this expense. |
| `expense__recipient_account` | `character varying(60)` | — | Recipient account recorded for this expense. |
| `expense__reason` | `text` | REQ | Business reason recorded for the action. |
| `expense__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `expense__approved_amount` | `numeric(18,0)` | CHECK | Monetary amount for approved. |
| `expense__recognized_on` | `date` | REQ | Calendar date recorded for recognized. |
| `expense__approval_threshold_snapshot` | `numeric(18,0)` | REQ, CHECK | Approval threshold captured when the record was produced. |
| `expense__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `expense__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_expense_request__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_expense_request__code` | `character varying(40)` | REQ, UK | Business code used to identify the record. |
| `finance_expense_request__kind` | `character varying(20)` | REQ, CHECK | Business classification used by the workflow. |
| `finance_expense_request__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `finance_expense_request__category_id` | `uuid` | REQ, FK | Identifier of the associated category. |
| `finance_expense_request__amount` | `numeric(14,2)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `finance_expense_request__expense_on` | `date` | REQ | Calendar date recorded for expense. |
| `finance_expense_request__description` | `character varying(1000)` | REQ | Descriptive details for the record. |
| `finance_expense_request__beneficiary_name` | `character varying(160)` | REQ | Beneficiary name recorded for this finance expense request. |
| `finance_expense_request__bank_account` | `character varying(80)` | REQ | Bank account number used for the transfer or payout. |
| `finance_expense_request__bank_name` | `character varying(120)` | REQ | Name of the bank for the associated account. |
| `finance_expense_request__requested_by` | `uuid` | REQ, FK | User who submitted the request. |
| `finance_expense_request__requested_at` | `timestamp with time zone` | REQ | Timestamp when the request was submitted. |
| `finance_expense_request__status` | `character varying(32)` | REQ, CHECK | Current lifecycle status. |
| `finance_expense_request__accountant_reviewed_by` | `uuid` | FK | User who performed the accountant reviewed action. |
| `finance_expense_request__accountant_reviewed_at` | `timestamp with time zone` | — | Timestamp of the accountant reviewed event. |
| `finance_expense_request__head_office_reviewed_by` | `uuid` | FK | User who performed the head office reviewed action. |
| `finance_expense_request__head_office_reviewed_at` | `timestamp with time zone` | — | Timestamp of the head office reviewed event. |
| `finance_expense_request__paid_by` | `uuid` | FK, CHECK | User who performed the paid action. |
| `finance_expense_request__paid_at` | `timestamp with time zone` | CHECK | Timestamp of the paid event. |
| `finance_expense_request__paid_reference` | `character varying(200)` | — | Paid reference recorded for this finance expense request. |
| `finance_expense_request__category_type` | `character varying(5)` | REQ, CHECK | Category type selected from the supported values. |
| `finance_expense_request__recognition_mode` | `character varying(12)` | REQ, CHECK | Rule used to recognize the expense amount over time. |
| `finance_expense_request__allocation_months` | `integer` | CHECK | Number of months across which this expense is allocated. |
| `finance_expense_request__allocation_start` | `date` | CHECK | First month used when allocating the expense. |
| `finance_expense_request__origin` | `character varying(24)` | REQ, CHECK | Origin selected from the supported values. |
| `finance_expense_request__idempotency_key` | `uuid` | UK | Request key used to identify repeated submissions. |
| `finance_expense_request__payment_method` | `character varying(8)` | CHECK | Payment method selected from the supported values. |
| `finance_expense_request__paid_payment_method` | `character varying(8)` | CHECK | Paid payment method selected from the supported values. |
| `finance_expense_request__approval_threshold_amount` | `numeric(14,0)` | — | Approval threshold captured for the request when its approval path was determined. |
| `finance_recurring_expense__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_recurring_expense__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `finance_recurring_expense__category_id` | `uuid` | REQ, UK, FK | Identifier of the associated category. |
| `finance_recurring_expense__beneficiary_name` | `character varying(160)` | REQ, UK, CHECK | Beneficiary name recorded for this finance recurring expense. |
| `finance_recurring_expense__bank_account` | `character varying(80)` | REQ, CHECK | Bank account number used for the transfer or payout. |
| `finance_recurring_expense__bank_name` | `character varying(120)` | REQ, CHECK | Name of the bank for the associated account. |
| `finance_recurring_expense__due_day` | `smallint` | REQ, CHECK | Due day recorded for this finance recurring expense. |
| `finance_recurring_expense__monthly_amount` | `numeric` | CHECK | Monetary amount for monthly. |
| `finance_recurring_expense__expected_amount` | `numeric` | CHECK | Monetary amount for expected. |
| `finance_recurring_expense__expense_belongs_to` | `character varying(16)` | REQ, CHECK | Expense attribution used for this recurring cost. |
| `finance_recurring_expense__start_month` | `date` | REQ, CHECK | Start month recorded for this finance recurring expense. |
| `finance_recurring_expense__end_month` | `date` | CHECK | End month recorded for this finance recurring expense. |
| `finance_recurring_expense__reminder_days` | `smallint` | REQ, CHECK | Reminder days recorded for this finance recurring expense. |
| `finance_recurring_expense__status` | `character varying(12)` | REQ, CHECK | Current lifecycle status. |
| `finance_recurring_expense__created_by` | `uuid` | REQ, FK | User who performed the created action. |
| `finance_recurring_expense__updated_by` | `uuid` | REQ, FK | User who performed the updated action. |
| `finance_recurring_expense__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_recurring_expense__updated_at` | `timestamp with time zone` | REQ | Timestamp of the latest update. |
| `finance_recurring_expense__terminated_at` | `timestamp with time zone` | CHECK | Timestamp of the terminated event. |
| `finance_recurring_expense_period__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_recurring_expense_period__recurring_id` | `uuid` | REQ, UK, FK | Identifier of the associated recurring. |
| `finance_recurring_expense_period__period_month` | `date` | REQ, UK, CHECK | Calendar month to which the record applies. |
| `finance_recurring_expense_period__due_date` | `date` | REQ | Calendar date recorded for due. |
| `finance_recurring_expense_period__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `finance_recurring_expense_period__category_id` | `uuid` | REQ, FK | Identifier of the associated category. |
| `finance_recurring_expense_period__beneficiary_name` | `character varying(160)` | REQ | Beneficiary name recorded for this finance recurring expense period. |
| `finance_recurring_expense_period__bank_account` | `character varying(80)` | REQ | Bank account number used for the transfer or payout. |
| `finance_recurring_expense_period__bank_name` | `character varying(120)` | REQ | Name of the bank for the associated account. |
| `finance_recurring_expense_period__amount` | `numeric` | CHECK | Monetary amount recorded for the transaction or line. |
| `finance_recurring_expense_period__default_amount` | `numeric` | CHECK | Monetary amount for default. |
| `finance_recurring_expense_period__expected_amount` | `numeric` | CHECK | Monetary amount for expected. |
| `finance_recurring_expense_period__reminder_days` | `smallint` | REQ, CHECK | Reminder days recorded for this finance recurring expense period. |
| `finance_recurring_expense_period__status` | `character varying(12)` | REQ, CHECK | Current lifecycle status. |
| `finance_recurring_expense_period__request_id` | `uuid` | UK, FK, CHECK | Identifier of the associated request. |
| `finance_recurring_expense_period__skip_reason` | `character varying(1000)` | CHECK | Skip reason recorded for this finance recurring expense period. |
| `finance_recurring_expense_period__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_recurring_expense_period__updated_at` | `timestamp with time zone` | REQ | Timestamp of the latest update. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `expense__branch_id` | `branch(branch__id)` | `expense_branch_id_fkey` |
| `expense__category_id` | `catalog_entry(expense_category__id)` | `expense_category_id_fkey` |
| `expense__personal_payer_id` | `employee(employee__id)` | `expense_personal_payer_id_fkey` |
| `expense__requested_by` | `user_account(user_account__id)` | `expense_requested_by_fkey` |
| `finance_expense_request__accountant_reviewed_by` | `user_account(user_account__id)` | `finance_expense_request_accountant_reviewed_by_fkey` |
| `finance_expense_request__branch_id` | `branch(branch__id)` | `finance_expense_request_branch_id_fkey` |
| `finance_expense_request__category_id` | `catalog_entry(finance_expense_category__id)` | `finance_expense_request_category_id_fkey` |
| `finance_expense_request__head_office_reviewed_by` | `user_account(user_account__id)` | `finance_expense_request_head_office_reviewed_by_fkey` |
| `finance_expense_request__paid_by` | `user_account(user_account__id)` | `finance_expense_request_paid_by_fkey` |
| `finance_expense_request__requested_by` | `user_account(user_account__id)` | `finance_expense_request_requested_by_fkey` |
| `finance_recurring_expense__branch_id` | `branch(branch__id)` | `finance_recurring_expense_branch_id_fkey` |
| `finance_recurring_expense__category_id` | `catalog_entry(finance_expense_category__id)` | `finance_recurring_expense_category_id_fkey` |
| `finance_recurring_expense__created_by` | `user_account(user_account__id)` | `finance_recurring_expense_created_by_fkey` |
| `finance_recurring_expense_period__branch_id` | `branch(branch__id)` | `finance_recurring_expense_period_branch_id_fkey` |
| `finance_recurring_expense_period__category_id` | `catalog_entry(finance_expense_category__id)` | `finance_recurring_expense_period_category_id_fkey` |
| `finance_recurring_expense_period__recurring_id` | `expense_record(finance_recurring_expense__id)` | `finance_recurring_expense_period_recurring_id_fkey` |
| `finance_recurring_expense_period__request_id` | `expense_record(finance_expense_request__id)` | `finance_recurring_expense_period_request_id_fkey` |
| `finance_recurring_expense__updated_by` | `user_account(user_account__id)` | `finance_recurring_expense_updated_by_fkey` |

### 3.4.5.7 expense_detail

Stores expense lines, approvals, payments, allocations and links from expense requests to stock receipts. The record kind identifies the related workflow.

**Record types and views** `expense_approval`, `expense_line`, `expense_payment`, `finance_expense_allocation`, `finance_request_stock_receipt`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `expense_line__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `expense_line__expense_id` | `uuid` | REQ, FK | Identifier of the associated expense. |
| `expense_line__description` | `character varying(200)` | REQ | Descriptive details for the record. |
| `expense_line__quantity` | `numeric(18,3)` | REQ, CHECK | Quantity recorded in the item’s configured unit. |
| `expense_line__unit_price` | `numeric(18,0)` | REQ, CHECK | Selling price per unit on the line. |
| `expense_line__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `expense_line__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `expense_approval__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `expense_approval__expense_id` | `uuid` | REQ, FK | Identifier of the associated expense. |
| `expense_approval__actor_id` | `uuid` | REQ, FK | Identifier of the associated actor. |
| `expense_approval__role_snapshot` | `character varying(60)` | REQ | Role captured when the record was produced. |
| `expense_approval__decision` | `character varying(20)` | REQ, CHECK | Decision selected from the supported values. |
| `expense_approval__approved_amount` | `numeric(18,0)` | CHECK | Monetary amount for approved. |
| `expense_approval__note` | `text` | — | Additional information recorded by the operator. |
| `expense_approval__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `expense_payment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `expense_payment__expense_id` | `uuid` | REQ, UK, FK | Identifier of the associated expense. |
| `expense_payment__account_id` | `uuid` | REQ, FK | Identifier of the associated account. |
| `expense_payment__amount` | `numeric(18,0)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `expense_payment__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `expense_payment__external_reference` | `character varying(200)` | — | Reference supplied by an external system or transaction. |
| `expense_payment__paid_at` | `timestamp with time zone` | CHECK | Timestamp of the paid event. |
| `expense_payment__processed_by` | `uuid` | REQ, FK | User who processed the transaction or request. |
| `expense_payment__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `expense_payment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_expense_allocation__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `finance_expense_allocation__request_id` | `uuid` | REQ, UK, FK | Identifier of the associated request. |
| `finance_expense_allocation__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `finance_expense_allocation__category_id` | `uuid` | REQ, FK | Identifier of the associated category. |
| `finance_expense_allocation__period_month` | `date` | REQ, UK, CHECK | Calendar month to which the record applies. |
| `finance_expense_allocation__seq` | `integer` | REQ, UK, CHECK | Sequence of this allocation within its source request. |
| `finance_expense_allocation__amount` | `bigint` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `finance_expense_allocation__status` | `character varying(12)` | REQ, CHECK | Current lifecycle status. |
| `finance_expense_allocation__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `finance_request_stock_receipt__request_id` | `uuid` | REQ, UK, FK | Identifier of the associated request. |
| `finance_request_stock_receipt__receipt_id` | `uuid` | REQ, UK, FK | Identifier of the associated receipt. |
| `finance_request_stock_receipt__amount` | `numeric(14,2)` | REQ, CHECK | Monetary amount recorded for the transaction or line. |
| `finance_request_stock_receipt__active` | `boolean` | REQ | Whether the record is active. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `expense_approval__actor_id` | `user_account(user_account__id)` | `expense_approval_actor_id_fkey` |
| `expense_approval__expense_id` | `expense_record(expense__id)` | `expense_approval_expense_id_fkey` |
| `expense_line__expense_id` | `expense_record(expense__id)` | `expense_line_expense_id_fkey` |
| `expense_payment__account_id` | `financial_account(financial_account__id)` | `expense_payment_account_id_fkey` |
| `expense_payment__expense_id` | `expense_record(expense__id)` | `expense_payment_expense_id_fkey` |
| `expense_payment__processed_by` | `user_account(user_account__id)` | `expense_payment_processed_by_fkey` |
| `finance_expense_allocation__branch_id` | `branch(branch__id)` | `finance_expense_allocation_branch_id_fkey` |
| `finance_expense_allocation__category_id` | `catalog_entry(finance_expense_category__id)` | `finance_expense_allocation_category_id_fkey` |
| `finance_expense_allocation__request_id` | `expense_record(finance_expense_request__id)` | `finance_expense_allocation_request_id_fkey` |
| `finance_request_stock_receipt__receipt_id` | `stock_document(stock_receipt__id)` | `finance_request_stock_receipt_receipt_id_fkey` |
| `finance_request_stock_receipt__request_id` | `expense_record(finance_expense_request__id)` | `finance_request_stock_receipt_request_id_fkey` |

### 3.4.5.8 ledger_transaction

Stores financial transaction headers and business adjustments. Posting source references can identify payments, refunds, expense payments, salary payments, advances or fund transfers.

**Record types and views** `business_adjustment`, `financial_transaction`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `financial_transaction__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `financial_transaction__period_id` | `uuid` | REQ, FK | Identifier of the associated period. |
| `financial_transaction__booking_date` | `date` | REQ | Calendar date recorded for booking. |
| `financial_transaction__occurred_at` | `timestamp with time zone` | REQ | Timestamp when the source event occurred. |
| `financial_transaction__kind` | `character varying(25)` | REQ, CHECK | Posting source: PAYMENT, REFUND, EXPENSE, SALARY, ADVANCE, TRANSFER, OPENING or ADJUSTMENT. |
| `financial_transaction__payment_id` | `uuid` | UK, FK, CHECK | Identifier of the associated payment. |
| `financial_transaction__refund_id` | `uuid` | UK, FK, CHECK | Identifier of the associated refund. |
| `financial_transaction__expense_payment_id` | `uuid` | UK, FK, CHECK | Identifier of the associated expense payment. |
| `financial_transaction__salary_payment_id` | `uuid` | UK, FK, CHECK | Identifier of the associated salary payment. |
| `financial_transaction__salary_advance_id` | `uuid` | UK, FK, CHECK | Identifier of the associated salary advance. |
| `financial_transaction__fund_transfer_id` | `uuid` | UK, FK, CHECK | Identifier of the associated fund transfer. |
| `financial_transaction__adjusts_transaction_id` | `uuid` | FK, CHECK | Previously posted ledger transaction adjusted by this entry. |
| `financial_transaction__reason` | `text` | REQ | Business reason recorded for the action. |
| `financial_transaction__created_by` | `uuid` | FK | User who performed the created action. |
| `financial_transaction__idempotency_key` | `character varying(100)` | REQ, UK | Request key used to identify repeated submissions. |
| `financial_transaction__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |
| `business_adjustment__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `business_adjustment__period_id` | `uuid` | REQ, FK | Identifier of the associated period. |
| `business_adjustment__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `business_adjustment__bill_id` | `uuid` | FK, CHECK | Identifier of the associated bill. |
| `business_adjustment__expense_id` | `uuid` | FK, CHECK | Identifier of the associated expense. |
| `business_adjustment__amount_signed` | `numeric(18,0)` | REQ, CHECK | Signed amount posted to the account or adjustment. |
| `business_adjustment__reason` | `text` | REQ | Business reason recorded for the action. |
| `business_adjustment__created_by` | `uuid` | REQ, FK | User who performed the created action. |
| `business_adjustment__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `business_adjustment__bill_id` | `booking(bill__id)` | `business_adjustment_bill_id_fkey` |
| `business_adjustment__branch_id` | `branch(branch__id)` | `business_adjustment_branch_id_fkey` |
| `business_adjustment__created_by` | `user_account(user_account__id)` | `business_adjustment_created_by_fkey` |
| `business_adjustment__expense_id` | `expense_record(expense__id)` | `business_adjustment_expense_id_fkey` |
| `business_adjustment__period_id` | `period_control(financial_period__id)` | `business_adjustment_period_id_fkey` |
| `financial_transaction__adjusts_transaction_id` | `ledger_transaction(financial_transaction__id)` | `financial_transaction_adjusts_transaction_id_fkey` |
| `financial_transaction__created_by` | `user_account(user_account__id)` | `financial_transaction_created_by_fkey` |
| `financial_transaction__expense_payment_id` | `expense_detail(expense_payment__id)` | `financial_transaction_expense_payment_id_fkey` |
| `financial_transaction__fund_transfer_id` | `fund_transfer_record(fund_transfer__id)` | `financial_transaction_fund_transfer_id_fkey` |
| `financial_transaction__payment_id` | `customer_money_record(payment__id)` | `financial_transaction_payment_id_fkey` |
| `financial_transaction__period_id` | `period_control(financial_period__id)` | `financial_transaction_period_id_fkey` |
| `financial_transaction__refund_id` | `customer_money_record(refund_request__id)` | `financial_transaction_refund_id_fkey` |
| `financial_transaction__salary_advance_id` | `payroll_disbursement(salary_advance__id)` | `financial_transaction_salary_advance_id_fkey` |
| `financial_transaction__salary_payment_id` | `payroll_disbursement(salary_payment__id)` | `financial_transaction_salary_payment_id_fkey` |

### 3.4.5.9 financial_entry

Stores signed lines for financial postings. Each entry references its transaction and account and can carry branch attribution.

**Record types and views** `financial_entry`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `financial_entry__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `financial_entry__transaction_id` | `uuid` | REQ, UK, FK | Identifier of the associated transaction. |
| `financial_entry__account_id` | `uuid` | REQ, UK, FK | Identifier of the associated account. |
| `financial_entry__branch_id` | `uuid` | UK, FK | Operating branch associated with the record. |
| `financial_entry__amount_signed` | `numeric(18,0)` | REQ, CHECK | Signed amount posted to the account or adjustment. |
| `financial_entry__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `financial_entry__account_id` | `financial_account(financial_account__id)` | `financial_entry_account_id_fkey` |
| `financial_entry__branch_id` | `branch(branch__id)` | `financial_entry_branch_id_fkey` |
| `financial_entry__transaction_id` | `ledger_transaction(financial_transaction__id)` | `financial_entry_transaction_id_fkey` |

### 3.4.5.10 report_io

Stores source import batches, imported source rows and export job records. The batch reference preserves lineage for imported business data.

**Record types and views** `export_job`, `source_import_batch`, `source_import_record`.

| Physical column | PostgreSQL type | Rules | Description |
| --- | --- | --- | --- |
| `kind` | `text` | NN, CHECK | Record discriminator selecting the business row type and its compatibility view. |
| `source_import_batch__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `source_import_batch__branch_id` | `uuid` | REQ, UK, FK | Operating branch associated with the record. |
| `source_import_batch__source_system` | `character varying(40)` | REQ, UK | Source system recorded for this source import batch. |
| `source_import_batch__source_file` | `text` | REQ | Filename or source reference recorded for the import batch. |
| `source_import_batch__source_sha256` | `character(64)` | REQ, UK | SHA-256 checksum of the imported source file. |
| `source_import_batch__period_start` | `date` | REQ, CHECK | Earliest date covered by the import batch. |
| `source_import_batch__period_end` | `date` | REQ, CHECK | Latest date covered by the import batch. |
| `source_import_batch__row_count` | `integer` | REQ, CHECK | Number of rows recorded for the import batch. |
| `source_import_batch__imported_at` | `timestamp with time zone` | REQ | Timestamp of the imported event. |
| `source_import_record__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `source_import_record__batch_id` | `uuid` | REQ, UK, FK | Identifier of the associated batch. |
| `source_import_record__branch_id` | `uuid` | REQ, FK | Operating branch associated with the record. |
| `source_import_record__record_type` | `character varying(40)` | REQ | Record type recorded for this source import record. |
| `source_import_record__source_sheet` | `text` | REQ, UK | Tab name from which the row was imported. |
| `source_import_record__source_row` | `integer` | REQ, UK, CHECK | Row number in the source sheet. |
| `source_import_record__business_date` | `date` | REQ | Operating date used for reconciliation and reporting. |
| `source_import_record__source_key` | `text` | — | Business key retained for identifying the imported row. |
| `source_import_record__payload` | `jsonb` | REQ | Business values imported from the original source row. |
| `source_import_record__imported_at` | `timestamp with time zone` | REQ | Timestamp of the imported event. |
| `export_job__id` | `uuid` | REQ, UK | Unique identifier for the record. |
| `export_job__kind` | `character varying(25)` | REQ, CHECK | Report or dataset requested for export. |
| `export_job__payroll_period_id` | `uuid` | FK, CHECK | Identifier of the associated payroll period. |
| `export_job__requested_by` | `uuid` | REQ, FK | User who submitted the request. |
| `export_job__filters` | `jsonb` | REQ | Filter parameters submitted for the export. |
| `export_job__status` | `character varying(20)` | REQ, CHECK | Current lifecycle status. |
| `export_job__attachment_id` | `uuid` | FK | Identifier of the corresponding attachment metadata record. |
| `export_job__completed_at` | `timestamp with time zone` | — | Timestamp of the completed event. |
| `export_job__created_at` | `timestamp with time zone` | REQ | Timestamp when the record was created. |

**Foreign keys**

| Source column(s) | Referenced table and columns | Constraint |
| --- | --- | --- |
| `export_job__attachment_id` | `file_record(attachment__id)` | `export_job_attachment_id_fkey` |
| `export_job__payroll_period_id` | `period_control(payroll_period__id)` | `export_job_payroll_period_id_fkey` |
| `export_job__requested_by` | `user_account(user_account__id)` | `export_job_requested_by_fkey` |
| `source_import_batch__branch_id` | `branch(branch__id)` | `source_import_batch_branch_id_fkey` |
| `source_import_record__batch_id` | `report_io(source_import_batch__id)` | `source_import_record_batch_id_fkey` |
| `source_import_record__branch_id` | `branch(branch__id)` | `source_import_record_branch_id_fkey` |

## Sources

- [Report 4 – Software Design Specification](https://docs.google.com/document/d/1xMz7Vi0z-2Hu6D7X8tPgaCztSCvVeqxz/edit#heading=h.v4x4lw6q0c2)
- [GCMB PostgreSQL V86 catalog and constraint definitions](schema-v86.md)
- [Current 39-table configuration](../Database%2039%20Tables%20Active.md)
