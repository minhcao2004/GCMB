# Tham chiếu schema vật lý GCMB V86

Catalog PostgreSQL xác nhận **39 bảng, 1.189 cột, 314 khóa ngoại, 112 view tương thích và 8 view báo cáo**. Các tên trong mục lục thuộc `gcmb_store`. Các tên bản ghi ở từng mục truy cập qua `gcmb.<kind>`.

`kind` phân biệt các loại bản ghi cùng bảng. Cột nullable ở mức vật lý có thể bắt buộc theo `CHECK` khi `kind` tương ứng. Các chỉ mục có tên kết thúc bằng `_pkey` được liệt kê theo thuộc tính UNIQUE trong catalog.

## Mục lục

- **FE-01 Quản trị và cấu hình** [branch](#branch), [access_catalog](#access_catalog), [assignment](#assignment), [user_account](#user_account), [security_record](#security_record), [activity_history](#activity_history), [file_record](#file_record), [catalog_entry](#catalog_entry), [room](#room), [price_offer](#price_offer), [offer_item](#offer_item)
- **FE-02 Đặt phòng và thanh toán** [booking](#booking), [room_allocation](#room_allocation), [sale_line](#sale_line), [customer_money_record](#customer_money_record), [recipient_event](#recipient_event)
- **FE-03 F&B, kho và thiết bị** [product](#product), [fb_order](#fb_order), [stock_document](#stock_document), [stock_movement](#stock_movement), [asset](#asset), [asset_case](#asset_case), [equipment_asset_code_counter](#equipment_asset_code_counter)
- **FE-04 Nhân sự và tiền lương** [employee](#employee), [shift_record](#shift_record), [period_control](#period_control), [effective_rule](#effective_rule), [payroll_calculation](#payroll_calculation), [payroll_disbursement](#payroll_disbursement)
- **FE-05 Tài chính và báo cáo** [financial_account](#financial_account), [bank_transaction](#bank_transaction), [cash_closing_record](#cash_closing_record), [drawer_operation](#drawer_operation), [fund_transfer_record](#fund_transfer_record), [expense_record](#expense_record), [expense_detail](#expense_detail), [ledger_transaction](#ledger_transaction), [financial_entry](#financial_entry), [report_io](#report_io)

## View báo cáo

`gcmb.cash_handover_movement`, `gcmb.daily_till_movement`, `gcmb.drawer_funding_movement`, `gcmb.v_account_balance`, `gcmb.v_bill_balance`, `gcmb.v_cash_variance_alert`, `gcmb.v_deposit_balance`, `gcmb.v_expense_recognition`.

## branch

Branch identity, operating status and business timezone.

**Loại bản ghi** `branch`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `branch__id` | `uuid` |  |
| `branch__code` | `character varying(60)` |  |
| `branch__name` | `character varying(200)` |  |
| `branch__address` | `text` |  |
| `branch__phone` | `character varying(30)` |  |
| `branch__timezone` | `character varying(60)` |  |
| `branch__status` | `character varying(20)` |  |
| `branch__opened_on` | `date` |  |
| `branch__closed_on` | `date` |  |
| `branch__created_at` | `timestamp with time zone` |  |
| `branch__notes` | `text` |  |
| `branch__status_reason` | `text` |  |
| `branch__updated_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX branch_code_key ON gcmb_store.branch USING btree (branch__code)`
- `CREATE UNIQUE INDEX branch_pkey ON gcmb_store.branch USING btree (branch__id)`

### Khóa ngoại đi ra

Bảng không có khóa ngoại đi ra.

### Ràng buộc khác

- `branch_check`
  `CHECK (NOT kind = 'branch'::text OR branch__closed_on IS NULL OR branch__opened_on IS NULL OR branch__closed_on >= branch__opened_on)`
- `branch_code_key`
  `UNIQUE (branch__code)`
- `branch_kind_not_null`
  `NOT NULL kind`
- `branch_pkey`
  `UNIQUE (branch__id)`
- `branch_status_check`
  `CHECK (NOT kind = 'branch'::text OR (branch__status::text = ANY (ARRAY['ACTIVE'::character varying::text, 'SUSPENDED'::character varying::text, 'CLOSED'::character varying::text])))`
- `lab_excluded_branch`
  `CHECK (kind = 'branch'::text OR branch__id IS NULL AND branch__code IS NULL AND branch__name IS NULL AND branch__address IS NULL AND branch__phone IS NULL AND branch__timezone IS NULL AND branch__status IS NULL AND branch__opened_on IS NULL AND branch__closed_on IS NULL AND branch__created_at IS NULL AND branch__notes IS NULL AND branch__status_reason IS NULL AND branch__updated_at IS NULL)`
- `lab_kind_branch`
  `CHECK (kind = 'branch'::text)`
- `lab_required_branch`
  `CHECK (NOT kind = 'branch'::text OR branch__id IS NOT NULL AND branch__code IS NOT NULL AND branch__name IS NOT NULL AND branch__address IS NOT NULL AND branch__timezone IS NOT NULL AND branch__status IS NOT NULL AND branch__created_at IS NOT NULL AND branch__notes IS NOT NULL AND branch__status_reason IS NOT NULL AND branch__updated_at IS NOT NULL)`

## access_catalog

Roles and permissions.

**Loại bản ghi** `permission`, `role`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `role__id` | `uuid` |  |
| `role__code` | `character varying(60)` |  |
| `role__name` | `character varying(200)` |  |
| `role__created_at` | `timestamp with time zone` |  |
| `permission__id` | `uuid` |  |
| `permission__code` | `character varying(60)` |  |
| `permission__name` | `character varying(200)` |  |
| `permission__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX permission_code_key ON gcmb_store.access_catalog USING btree (permission__code)`
- `CREATE UNIQUE INDEX permission_pkey ON gcmb_store.access_catalog USING btree (permission__id)`
- `CREATE UNIQUE INDEX role_code_key ON gcmb_store.access_catalog USING btree (role__code)`
- `CREATE UNIQUE INDEX role_pkey ON gcmb_store.access_catalog USING btree (role__id)`

### Khóa ngoại đi ra

Bảng không có khóa ngoại đi ra.

### Ràng buộc khác

- `access_catalog_kind_not_null`
  `NOT NULL kind`
- `lab_excluded_permission`
  `CHECK (kind = 'permission'::text OR permission__id IS NULL AND permission__code IS NULL AND permission__name IS NULL AND permission__created_at IS NULL)`
- `lab_excluded_role`
  `CHECK (kind = 'role'::text OR role__id IS NULL AND role__code IS NULL AND role__name IS NULL AND role__created_at IS NULL)`
- `lab_kind_access_catalog`
  `CHECK (kind = ANY (ARRAY['role'::text, 'permission'::text]))`
- `lab_required_permission`
  `CHECK (NOT kind = 'permission'::text OR permission__id IS NOT NULL AND permission__code IS NOT NULL AND permission__name IS NOT NULL AND permission__created_at IS NOT NULL)`
- `lab_required_role`
  `CHECK (NOT kind = 'role'::text OR role__id IS NOT NULL AND role__code IS NOT NULL AND role__name IS NOT NULL AND role__created_at IS NOT NULL)`
- `permission_code_key`
  `UNIQUE (permission__code)`
- `permission_pkey`
  `UNIQUE (permission__id)`
- `role_code_check`
  `CHECK (NOT kind = 'role'::text OR (role__code::text = ANY (ARRAY['HEAD_OFFICE_MANAGER'::character varying::text, 'BRANCH_MANAGER'::character varying::text, 'RECEPTIONIST'::character varying::text, 'ACCOUNTANT'::character varying::text])))`
- `role_code_key`
  `UNIQUE (role__code)`
- `role_pkey`
  `UNIQUE (role__id)`

## assignment

Role permissions, branch managers and employee-to-branch assignments.

**Loại bản ghi** `branch_manager_assignment`, `employee_assignment`, `role_permission`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `role_permission__id` | `uuid` |  |
| `role_permission__role_id` | `uuid` |  |
| `role_permission__permission_id` | `uuid` |  |
| `role_permission__scope` | `character varying(20)` |  |
| `role_permission__created_at` | `timestamp with time zone` |  |
| `branch_manager_assignment__branch_id` | `uuid` |  |
| `branch_manager_assignment__user_id` | `uuid` |  |
| `branch_manager_assignment__assigned_by` | `uuid` |  |
| `branch_manager_assignment__assigned_at` | `timestamp with time zone` |  |
| `employee_assignment__id` | `uuid` |  |
| `employee_assignment__employee_id` | `uuid` |  |
| `employee_assignment__branch_id` | `uuid` |  |
| `employee_assignment__valid_from` | `timestamp with time zone` |  |
| `employee_assignment__valid_to` | `timestamp with time zone` |  |
| `employee_assignment__is_branch_manager` | `boolean` |  |
| `employee_assignment__assigned_by` | `uuid` |  |
| `employee_assignment__reason` | `text` |  |
| `employee_assignment__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX branch_manager_assignment_pkey ON gcmb_store.assignment USING btree (branch_manager_assignment__branch_id, branch_manager_assignment__user_id)`
- `CREATE UNIQUE INDEX employee_assignment_pkey ON gcmb_store.assignment USING btree (employee_assignment__id)`
- `CREATE UNIQUE INDEX role_permission_pkey ON gcmb_store.assignment USING btree (role_permission__id)`
- `CREATE UNIQUE INDEX role_permission_role_id_permission_id_key ON gcmb_store.assignment USING btree (role_permission__role_id, role_permission__permission_id)`

### Khóa ngoại đi ra

- `employee_assignment_assigned_by_fkey`
  `FOREIGN KEY (employee_assignment__assigned_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `employee_assignment_branch_id_fkey`
  `FOREIGN KEY (employee_assignment__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `employee_assignment_employee_id_fkey`
  `FOREIGN KEY (employee_assignment__employee_id) REFERENCES gcmb_store.employee(employee__id) ON DELETE RESTRICT`
- `fk_branch_manager_assignment_assigner`
  `FOREIGN KEY (branch_manager_assignment__assigned_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `fk_branch_manager_assignment_branch`
  `FOREIGN KEY (branch_manager_assignment__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `fk_branch_manager_assignment_user`
  `FOREIGN KEY (branch_manager_assignment__user_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `role_permission_permission_id_fkey`
  `FOREIGN KEY (role_permission__permission_id) REFERENCES gcmb_store.access_catalog(permission__id) ON DELETE RESTRICT`
- `role_permission_role_id_fkey`
  `FOREIGN KEY (role_permission__role_id) REFERENCES gcmb_store.access_catalog(role__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `assignment_kind_not_null`
  `NOT NULL kind`
- `branch_manager_assignment_pkey`
  `UNIQUE (branch_manager_assignment__branch_id, branch_manager_assignment__user_id)`
- `employee_assignment_check`
  `CHECK (NOT kind = 'employee_assignment'::text OR employee_assignment__valid_to IS NULL OR employee_assignment__valid_to > employee_assignment__valid_from)`
- `employee_assignment_pkey`
  `UNIQUE (employee_assignment__id)`
- `lab_excluded_branch_manager_assignment`
  `CHECK (kind = 'branch_manager_assignment'::text OR branch_manager_assignment__branch_id IS NULL AND branch_manager_assignment__user_id IS NULL AND branch_manager_assignment__assigned_by IS NULL AND branch_manager_assignment__assigned_at IS NULL)`
- `lab_excluded_employee_assignment`
  `CHECK (kind = 'employee_assignment'::text OR employee_assignment__id IS NULL AND employee_assignment__employee_id IS NULL AND employee_assignment__branch_id IS NULL AND employee_assignment__valid_from IS NULL AND employee_assignment__valid_to IS NULL AND employee_assignment__is_branch_manager IS NULL AND employee_assignment__assigned_by IS NULL AND employee_assignment__reason IS NULL AND employee_assignment__created_at IS NULL)`
- `lab_excluded_role_permission`
  `CHECK (kind = 'role_permission'::text OR role_permission__id IS NULL AND role_permission__role_id IS NULL AND role_permission__permission_id IS NULL AND role_permission__scope IS NULL AND role_permission__created_at IS NULL)`
- `lab_kind_assignment`
  `CHECK (kind = ANY (ARRAY['role_permission'::text, 'branch_manager_assignment'::text, 'employee_assignment'::text]))`
- `lab_required_branch_manager_assignment`
  `CHECK (NOT kind = 'branch_manager_assignment'::text OR branch_manager_assignment__branch_id IS NOT NULL AND branch_manager_assignment__user_id IS NOT NULL AND branch_manager_assignment__assigned_by IS NOT NULL AND branch_manager_assignment__assigned_at IS NOT NULL)`
- `lab_required_employee_assignment`
  `CHECK (NOT kind = 'employee_assignment'::text OR employee_assignment__id IS NOT NULL AND employee_assignment__employee_id IS NOT NULL AND employee_assignment__branch_id IS NOT NULL AND employee_assignment__valid_from IS NOT NULL AND employee_assignment__is_branch_manager IS NOT NULL AND employee_assignment__assigned_by IS NOT NULL AND employee_assignment__created_at IS NOT NULL)`
- `lab_required_role_permission`
  `CHECK (NOT kind = 'role_permission'::text OR role_permission__id IS NOT NULL AND role_permission__role_id IS NOT NULL AND role_permission__permission_id IS NOT NULL AND role_permission__scope IS NOT NULL AND role_permission__created_at IS NOT NULL)`
- `no_branch_manager_overlap`
  `EXCLUDE USING gist (employee_assignment__branch_id WITH =, tstzrange(employee_assignment__valid_from, employee_assignment__valid_to, '[)'::text) WITH &&) WHERE (kind = 'employee_assignment'::text AND employee_assignment__is_branch_manager)`
- `no_home_branch_overlap`
  `EXCLUDE USING gist (employee_assignment__employee_id WITH =, tstzrange(employee_assignment__valid_from, employee_assignment__valid_to, '[)'::text) WITH &&) WHERE (kind = 'employee_assignment'::text)`
- `role_permission_pkey`
  `UNIQUE (role_permission__id)`
- `role_permission_role_id_permission_id_key`
  `UNIQUE (role_permission__role_id, role_permission__permission_id)`
- `role_permission_scope_check`
  `CHECK (NOT kind = 'role_permission'::text OR (role_permission__scope::text = ANY (ARRAY['CHAIN'::character varying::text, 'BRANCH'::character varying::text, 'SELF'::character varying::text])))`

## user_account

Credentials, role and default branch scope.

**Loại bản ghi** `user_account`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `user_account__id` | `uuid` |  |
| `user_account__username` | `character varying(100)` |  |
| `user_account__email` | `character varying(254)` |  |
| `user_account__password_hash` | `text` |  |
| `user_account__role_id` | `uuid` |  |
| `user_account__status` | `character varying(20)` |  |
| `user_account__failed_login_count` | `integer` |  |
| `user_account__locked_until` | `timestamp with time zone` |  |
| `user_account__last_login_at` | `timestamp with time zone` |  |
| `user_account__password_changed_at` | `timestamp with time zone` |  |
| `user_account__created_at` | `timestamp with time zone` |  |
| `user_account__branch_id` | `uuid` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX uq_user_email_ci ON gcmb_store.user_account USING btree (lower((user_account__email)::text))`
- `CREATE UNIQUE INDEX uq_user_username_ci ON gcmb_store.user_account USING btree (lower((user_account__username)::text))`
- `CREATE UNIQUE INDEX user_account_pkey ON gcmb_store.user_account USING btree (user_account__id)`

### Khóa ngoại đi ra

- `user_account_branch_id_fkey`
  `FOREIGN KEY (user_account__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `user_account_role_id_fkey`
  `FOREIGN KEY (user_account__role_id) REFERENCES gcmb_store.access_catalog(role__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `lab_excluded_user_account`
  `CHECK (kind = 'user_account'::text OR user_account__id IS NULL AND user_account__username IS NULL AND user_account__email IS NULL AND user_account__password_hash IS NULL AND user_account__role_id IS NULL AND user_account__status IS NULL AND user_account__failed_login_count IS NULL AND user_account__locked_until IS NULL AND user_account__last_login_at IS NULL AND user_account__password_changed_at IS NULL AND user_account__created_at IS NULL AND user_account__branch_id IS NULL)`
- `lab_kind_user_account`
  `CHECK (kind = 'user_account'::text)`
- `lab_required_user_account`
  `CHECK (NOT kind = 'user_account'::text OR user_account__id IS NOT NULL AND user_account__username IS NOT NULL AND user_account__email IS NOT NULL AND user_account__password_hash IS NOT NULL AND user_account__role_id IS NOT NULL AND user_account__status IS NOT NULL AND user_account__failed_login_count IS NOT NULL AND user_account__created_at IS NOT NULL)`
- `user_account_failed_login_count_check`
  `CHECK (NOT kind = 'user_account'::text OR user_account__failed_login_count >= 0)`
- `user_account_kind_not_null`
  `NOT NULL kind`
- `user_account_pkey`
  `UNIQUE (user_account__id)`
- `user_account_status_check`
  `CHECK (NOT kind = 'user_account'::text OR (user_account__status::text = ANY (ARRAY['ACTIVE'::character varying::text, 'LOCKED'::character varying::text, 'REVOKED'::character varying::text])))`

## security_record

Authentication tokens, throttling and room QR sessions.

**Loại bản ghi** `auth_rate_limit`, `auth_token`, `room_qr_session`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `auth_token__id` | `uuid` |  |
| `auth_token__user_id` | `uuid` |  |
| `auth_token__token_hash` | `text` |  |
| `auth_token__kind` | `character varying(20)` |  |
| `auth_token__expires_at` | `timestamp with time zone` |  |
| `auth_token__used_at` | `timestamp with time zone` |  |
| `auth_token__revoked_at` | `timestamp with time zone` |  |
| `auth_token__created_at` | `timestamp with time zone` |  |
| `auth_token__code_hash` | `text` |  |
| `auth_token__failed_attempts` | `integer` |  |
| `auth_token__selected_branch_id` | `uuid` |  |
| `auth_rate_limit__bucket_key` | `character varying(100)` |  |
| `auth_rate_limit__window_start` | `timestamp with time zone` |  |
| `auth_rate_limit__attempts` | `integer` |  |
| `room_qr_session__id` | `uuid` |  |
| `room_qr_session__booking_id` | `uuid` |  |
| `room_qr_session__allocation_id` | `uuid` |  |
| `room_qr_session__token_hash` | `text` |  |
| `room_qr_session__expires_at` | `timestamp with time zone` |  |
| `room_qr_session__revoked_at` | `timestamp with time zone` |  |
| `room_qr_session__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX auth_rate_limit_pkey ON gcmb_store.security_record USING btree (auth_rate_limit__bucket_key)`
- `CREATE UNIQUE INDEX auth_token_pkey ON gcmb_store.security_record USING btree (auth_token__id)`
- `CREATE UNIQUE INDEX auth_token_token_hash_key ON gcmb_store.security_record USING btree (auth_token__token_hash)`
- `CREATE UNIQUE INDEX room_qr_session_pkey ON gcmb_store.security_record USING btree (room_qr_session__id)`
- `CREATE UNIQUE INDEX room_qr_session_token_hash_key ON gcmb_store.security_record USING btree (room_qr_session__token_hash)`

### Khóa ngoại đi ra

- `auth_token_selected_branch_id_fkey`
  `FOREIGN KEY (auth_token__selected_branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `auth_token_user_id_fkey`
  `FOREIGN KEY (auth_token__user_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `room_qr_session_allocation_id_booking_id_fkey`
  `FOREIGN KEY (room_qr_session__allocation_id, room_qr_session__booking_id) REFERENCES gcmb_store.room_allocation(room_allocation__id, room_allocation__booking_id)`
- `room_qr_session_allocation_id_fkey`
  `FOREIGN KEY (room_qr_session__allocation_id) REFERENCES gcmb_store.room_allocation(room_allocation__id) ON DELETE RESTRICT`
- `room_qr_session_booking_id_fkey`
  `FOREIGN KEY (room_qr_session__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `auth_rate_limit_attempts_check`
  `CHECK (NOT kind = 'auth_rate_limit'::text OR auth_rate_limit__attempts > 0)`
- `auth_rate_limit_pkey`
  `UNIQUE (auth_rate_limit__bucket_key)`
- `auth_token_check`
  `CHECK (NOT kind = 'auth_token'::text OR auth_token__expires_at > auth_token__created_at)`
- `auth_token_failed_attempts_check`
  `CHECK (NOT kind = 'auth_token'::text OR auth_token__failed_attempts >= 0)`
- `auth_token_kind_check`
  `CHECK (NOT kind = 'auth_token'::text OR (auth_token__kind::text = ANY (ARRAY['SESSION'::character varying::text, 'PASSWORD_RESET'::character varying::text])))`
- `auth_token_pkey`
  `UNIQUE (auth_token__id)`
- `auth_token_token_hash_key`
  `UNIQUE (auth_token__token_hash)`
- `lab_excluded_auth_rate_limit`
  `CHECK (kind = 'auth_rate_limit'::text OR auth_rate_limit__bucket_key IS NULL AND auth_rate_limit__window_start IS NULL AND auth_rate_limit__attempts IS NULL)`
- `lab_excluded_auth_token`
  `CHECK (kind = 'auth_token'::text OR auth_token__id IS NULL AND auth_token__user_id IS NULL AND auth_token__token_hash IS NULL AND auth_token__kind IS NULL AND auth_token__expires_at IS NULL AND auth_token__used_at IS NULL AND auth_token__revoked_at IS NULL AND auth_token__created_at IS NULL AND auth_token__code_hash IS NULL AND auth_token__failed_attempts IS NULL AND auth_token__selected_branch_id IS NULL)`
- `lab_excluded_room_qr_session`
  `CHECK (kind = 'room_qr_session'::text OR room_qr_session__id IS NULL AND room_qr_session__booking_id IS NULL AND room_qr_session__allocation_id IS NULL AND room_qr_session__token_hash IS NULL AND room_qr_session__expires_at IS NULL AND room_qr_session__revoked_at IS NULL AND room_qr_session__created_at IS NULL)`
- `lab_kind_security_record`
  `CHECK (kind = ANY (ARRAY['auth_token'::text, 'auth_rate_limit'::text, 'room_qr_session'::text]))`
- `lab_required_auth_rate_limit`
  `CHECK (NOT kind = 'auth_rate_limit'::text OR auth_rate_limit__bucket_key IS NOT NULL AND auth_rate_limit__window_start IS NOT NULL AND auth_rate_limit__attempts IS NOT NULL)`
- `lab_required_auth_token`
  `CHECK (NOT kind = 'auth_token'::text OR auth_token__id IS NOT NULL AND auth_token__user_id IS NOT NULL AND auth_token__token_hash IS NOT NULL AND auth_token__kind IS NOT NULL AND auth_token__expires_at IS NOT NULL AND auth_token__created_at IS NOT NULL AND auth_token__failed_attempts IS NOT NULL)`
- `lab_required_room_qr_session`
  `CHECK (NOT kind = 'room_qr_session'::text OR room_qr_session__id IS NOT NULL AND room_qr_session__booking_id IS NOT NULL AND room_qr_session__allocation_id IS NOT NULL AND room_qr_session__token_hash IS NOT NULL AND room_qr_session__expires_at IS NOT NULL AND room_qr_session__created_at IS NOT NULL)`
- `room_qr_session_check`
  `CHECK (NOT kind = 'room_qr_session'::text OR room_qr_session__expires_at > room_qr_session__created_at)`
- `room_qr_session_pkey`
  `UNIQUE (room_qr_session__id)`
- `room_qr_session_token_hash_key`
  `UNIQUE (room_qr_session__token_hash)`
- `security_record_kind_not_null`
  `NOT NULL kind`

## activity_history

Audit and operational events from bookings, rooms, finance and assets.

**Loại bản ghi** `asset_incident_progress`, `audit_event`, `booking_event`, `finance_request_history`, `room_operating_status_history`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `audit_event__id` | `uuid` |  |
| `audit_event__actor_id` | `uuid` |  |
| `audit_event__branch_id` | `uuid` |  |
| `audit_event__action` | `character varying(60)` |  |
| `audit_event__entity_type` | `character varying(60)` |  |
| `audit_event__entity_id` | `uuid` |  |
| `audit_event__before_data` | `jsonb` |  |
| `audit_event__after_data` | `jsonb` |  |
| `audit_event__reason` | `text` |  |
| `audit_event__request_id` | `character varying(100)` |  |
| `audit_event__created_at` | `timestamp with time zone` |  |
| `room_operating_status_history__id` | `uuid` |  |
| `room_operating_status_history__room_id` | `uuid` |  |
| `room_operating_status_history__branch_id` | `uuid` |  |
| `room_operating_status_history__previous_status` | `character varying(25)` |  |
| `room_operating_status_history__new_status` | `character varying(25)` |  |
| `room_operating_status_history__reason` | `text` |  |
| `room_operating_status_history__expected_ready_at` | `timestamp with time zone` |  |
| `room_operating_status_history__changed_by` | `uuid` |  |
| `room_operating_status_history__changed_at` | `timestamp with time zone` |  |
| `booking_event__id` | `uuid` |  |
| `booking_event__booking_id` | `uuid` |  |
| `booking_event__actor_id` | `uuid` |  |
| `booking_event__event_type` | `character varying(60)` |  |
| `booking_event__reason` | `text` |  |
| `booking_event__details` | `jsonb` |  |
| `booking_event__created_at` | `timestamp with time zone` |  |
| `finance_request_history__id` | `uuid` |  |
| `finance_request_history__request_id` | `uuid` |  |
| `finance_request_history__actor_id` | `uuid` |  |
| `finance_request_history__action` | `character varying(32)` |  |
| `finance_request_history__note` | `character varying(1000)` |  |
| `finance_request_history__created_at` | `timestamp with time zone` |  |
| `asset_incident_progress__id` | `uuid` |  |
| `asset_incident_progress__incident_id` | `uuid` |  |
| `asset_incident_progress__logged_by` | `uuid` |  |
| `asset_incident_progress__status` | `character varying(20)` |  |
| `asset_incident_progress__note` | `text` |  |
| `asset_incident_progress__expected_completion_on` | `date` |  |
| `asset_incident_progress__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX asset_incident_progress_pkey ON gcmb_store.activity_history USING btree (asset_incident_progress__id)`
- `CREATE UNIQUE INDEX audit_event_pkey ON gcmb_store.activity_history USING btree (audit_event__id)`
- `CREATE UNIQUE INDEX booking_event_pkey ON gcmb_store.activity_history USING btree (booking_event__id)`
- `CREATE UNIQUE INDEX finance_request_history_pkey ON gcmb_store.activity_history USING btree (finance_request_history__id)`
- `CREATE UNIQUE INDEX room_operating_status_history_pkey ON gcmb_store.activity_history USING btree (room_operating_status_history__id)`

### Khóa ngoại đi ra

- `asset_incident_progress_incident_id_fkey`
  `FOREIGN KEY (asset_incident_progress__incident_id) REFERENCES gcmb_store.asset_case(asset_incident__id)`
- `audit_event_actor_id_fkey`
  `FOREIGN KEY (audit_event__actor_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `audit_event_branch_id_fkey`
  `FOREIGN KEY (audit_event__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `booking_event_actor_id_fkey`
  `FOREIGN KEY (booking_event__actor_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `booking_event_booking_id_fkey`
  `FOREIGN KEY (booking_event__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `finance_request_history_actor_id_fkey`
  `FOREIGN KEY (finance_request_history__actor_id) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_request_history_request_id_fkey`
  `FOREIGN KEY (finance_request_history__request_id) REFERENCES gcmb_store.expense_record(finance_expense_request__id)`
- `room_operating_status_history_changed_by_fkey`
  `FOREIGN KEY (room_operating_status_history__changed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `room_operating_status_history_room_id_branch_id_fkey`
  `FOREIGN KEY (room_operating_status_history__room_id, room_operating_status_history__branch_id) REFERENCES gcmb_store.room(room__id, room__branch_id) ON DELETE RESTRICT`

### Ràng buộc khác

- `activity_history_kind_not_null`
  `NOT NULL kind`
- `asset_incident_progress_pkey`
  `UNIQUE (asset_incident_progress__id)`
- `audit_event_pkey`
  `UNIQUE (audit_event__id)`
- `booking_event_pkey`
  `UNIQUE (booking_event__id)`
- `finance_request_history_pkey`
  `UNIQUE (finance_request_history__id)`
- `lab_excluded_asset_incident_progress`
  `CHECK (kind = 'asset_incident_progress'::text OR asset_incident_progress__id IS NULL AND asset_incident_progress__incident_id IS NULL AND asset_incident_progress__logged_by IS NULL AND asset_incident_progress__status IS NULL AND asset_incident_progress__note IS NULL AND asset_incident_progress__expected_completion_on IS NULL AND asset_incident_progress__created_at IS NULL)`
- `lab_excluded_audit_event`
  `CHECK (kind = 'audit_event'::text OR audit_event__id IS NULL AND audit_event__actor_id IS NULL AND audit_event__branch_id IS NULL AND audit_event__action IS NULL AND audit_event__entity_type IS NULL AND audit_event__entity_id IS NULL AND audit_event__before_data IS NULL AND audit_event__after_data IS NULL AND audit_event__reason IS NULL AND audit_event__request_id IS NULL AND audit_event__created_at IS NULL)`
- `lab_excluded_booking_event`
  `CHECK (kind = 'booking_event'::text OR booking_event__id IS NULL AND booking_event__booking_id IS NULL AND booking_event__actor_id IS NULL AND booking_event__event_type IS NULL AND booking_event__reason IS NULL AND booking_event__details IS NULL AND booking_event__created_at IS NULL)`
- `lab_excluded_finance_request_history`
  `CHECK (kind = 'finance_request_history'::text OR finance_request_history__id IS NULL AND finance_request_history__request_id IS NULL AND finance_request_history__actor_id IS NULL AND finance_request_history__action IS NULL AND finance_request_history__note IS NULL AND finance_request_history__created_at IS NULL)`
- `lab_excluded_room_operating_status_history`
  `CHECK (kind = 'room_operating_status_history'::text OR room_operating_status_history__id IS NULL AND room_operating_status_history__room_id IS NULL AND room_operating_status_history__branch_id IS NULL AND room_operating_status_history__previous_status IS NULL AND room_operating_status_history__new_status IS NULL AND room_operating_status_history__reason IS NULL AND room_operating_status_history__expected_ready_at IS NULL AND room_operating_status_history__changed_by IS NULL AND room_operating_status_history__changed_at IS NULL)`
- `lab_kind_activity_history`
  `CHECK (kind = ANY (ARRAY['audit_event'::text, 'room_operating_status_history'::text, 'booking_event'::text, 'finance_request_history'::text, 'asset_incident_progress'::text]))`
- `lab_required_asset_incident_progress`
  `CHECK (NOT kind = 'asset_incident_progress'::text OR asset_incident_progress__id IS NOT NULL AND asset_incident_progress__incident_id IS NOT NULL AND asset_incident_progress__logged_by IS NOT NULL AND asset_incident_progress__status IS NOT NULL AND asset_incident_progress__note IS NOT NULL AND asset_incident_progress__created_at IS NOT NULL)`
- `lab_required_audit_event`
  `CHECK (NOT kind = 'audit_event'::text OR audit_event__id IS NOT NULL AND audit_event__action IS NOT NULL AND audit_event__entity_type IS NOT NULL AND audit_event__created_at IS NOT NULL)`
- `lab_required_booking_event`
  `CHECK (NOT kind = 'booking_event'::text OR booking_event__id IS NOT NULL AND booking_event__booking_id IS NOT NULL AND booking_event__actor_id IS NOT NULL AND booking_event__event_type IS NOT NULL AND booking_event__details IS NOT NULL AND booking_event__created_at IS NOT NULL)`
- `lab_required_finance_request_history`
  `CHECK (NOT kind = 'finance_request_history'::text OR finance_request_history__id IS NOT NULL AND finance_request_history__request_id IS NOT NULL AND finance_request_history__actor_id IS NOT NULL AND finance_request_history__action IS NOT NULL AND finance_request_history__note IS NOT NULL AND finance_request_history__created_at IS NOT NULL)`
- `lab_required_room_operating_status_history`
  `CHECK (NOT kind = 'room_operating_status_history'::text OR room_operating_status_history__id IS NOT NULL AND room_operating_status_history__room_id IS NOT NULL AND room_operating_status_history__branch_id IS NOT NULL AND room_operating_status_history__previous_status IS NOT NULL AND room_operating_status_history__new_status IS NOT NULL AND room_operating_status_history__reason IS NOT NULL AND room_operating_status_history__changed_by IS NOT NULL AND room_operating_status_history__changed_at IS NOT NULL)`
- `room_operating_status_history_new_status_check`
  `CHECK (NOT kind = 'room_operating_status_history'::text OR (room_operating_status_history__new_status::text = ANY (ARRAY['AVAILABLE'::character varying::text, 'CLEANING'::character varying::text, 'UNDER_MAINTENANCE'::character varying::text, 'INACTIVE'::character varying::text])))`
- `room_operating_status_history_pkey`
  `UNIQUE (room_operating_status_history__id)`
- `room_operating_status_history_previous_status_check`
  `CHECK (NOT kind = 'room_operating_status_history'::text OR (room_operating_status_history__previous_status::text = ANY (ARRAY['AVAILABLE'::character varying::text, 'CLEANING'::character varying::text, 'UNDER_MAINTENANCE'::character varying::text, 'INACTIVE'::character varying::text])))`

## file_record

Shared attachment metadata, finance attachments and expense evidence.

**Loại bản ghi** `attachment`, `expense_evidence`, `finance_attachment`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `attachment__id` | `uuid` |  |
| `attachment__object_key` | `text` |  |
| `attachment__original_name` | `character varying(200)` |  |
| `attachment__mime_type` | `character varying(100)` |  |
| `attachment__byte_size` | `bigint` |  |
| `attachment__sha256` | `character varying(64)` |  |
| `attachment__uploaded_by` | `uuid` |  |
| `attachment__created_at` | `timestamp with time zone` |  |
| `finance_attachment__id` | `uuid` |  |
| `finance_attachment__owner_type` | `character varying(24)` |  |
| `finance_attachment__owner_id` | `uuid` |  |
| `finance_attachment__kind` | `character varying(24)` |  |
| `finance_attachment__object_key` | `character varying(260)` |  |
| `finance_attachment__original_name` | `character varying(200)` |  |
| `finance_attachment__mime_type` | `character varying(100)` |  |
| `finance_attachment__byte_size` | `bigint` |  |
| `finance_attachment__sha256` | `character(64)` |  |
| `finance_attachment__created_by` | `uuid` |  |
| `finance_attachment__created_at` | `timestamp with time zone` |  |
| `expense_evidence__id` | `uuid` |  |
| `expense_evidence__expense_id` | `uuid` |  |
| `expense_evidence__attachment_id` | `uuid` |  |
| `expense_evidence__kind` | `character varying(60)` |  |
| `expense_evidence__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX attachment_object_key_key ON gcmb_store.file_record USING btree (attachment__object_key)`
- `CREATE UNIQUE INDEX attachment_pkey ON gcmb_store.file_record USING btree (attachment__id)`
- `CREATE UNIQUE INDEX expense_evidence_expense_id_attachment_id_key ON gcmb_store.file_record USING btree (expense_evidence__expense_id, expense_evidence__attachment_id)`
- `CREATE UNIQUE INDEX expense_evidence_pkey ON gcmb_store.file_record USING btree (expense_evidence__id)`
- `CREATE UNIQUE INDEX finance_attachment_object_key_key ON gcmb_store.file_record USING btree (finance_attachment__object_key)`
- `CREATE UNIQUE INDEX finance_attachment_pkey ON gcmb_store.file_record USING btree (finance_attachment__id)`

### Khóa ngoại đi ra

- `attachment_uploaded_by_fkey`
  `FOREIGN KEY (attachment__uploaded_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `expense_evidence_attachment_id_fkey`
  `FOREIGN KEY (expense_evidence__attachment_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`
- `expense_evidence_expense_id_fkey`
  `FOREIGN KEY (expense_evidence__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `finance_attachment_created_by_fkey`
  `FOREIGN KEY (finance_attachment__created_by) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `attachment_byte_size_check`
  `CHECK (NOT kind = 'attachment'::text OR attachment__byte_size >= 0)`
- `attachment_object_key_key`
  `UNIQUE (attachment__object_key)`
- `attachment_pkey`
  `UNIQUE (attachment__id)`
- `expense_evidence_expense_id_attachment_id_key`
  `UNIQUE (expense_evidence__expense_id, expense_evidence__attachment_id)`
- `expense_evidence_pkey`
  `UNIQUE (expense_evidence__id)`
- `file_record_kind_not_null`
  `NOT NULL kind`
- `finance_attachment_byte_size_check`
  `CHECK (NOT kind = 'finance_attachment'::text OR finance_attachment__byte_size > 0)`
- `finance_attachment_kind_check`
  `CHECK (NOT kind = 'finance_attachment'::text OR (finance_attachment__kind::text = ANY (ARRAY['TRANSFER_PROOF'::character varying::text, 'INVOICE'::character varying::text, 'PAYMENT_PROOF'::character varying::text, 'ADJUSTMENT_EVIDENCE'::character varying::text])))`
- `finance_attachment_object_key_key`
  `UNIQUE (finance_attachment__object_key)`
- `finance_attachment_owner_type_check`
  `CHECK (NOT kind = 'finance_attachment'::text OR (finance_attachment__owner_type::text = ANY (ARRAY['FUND_TRANSFER'::character varying::text, 'EXPENSE_REQUEST'::character varying::text, 'FINANCIAL_TRANSACTION'::character varying::text])))`
- `finance_attachment_pkey`
  `UNIQUE (finance_attachment__id)`
- `lab_excluded_attachment`
  `CHECK (kind = 'attachment'::text OR attachment__id IS NULL AND attachment__object_key IS NULL AND attachment__original_name IS NULL AND attachment__mime_type IS NULL AND attachment__byte_size IS NULL AND attachment__sha256 IS NULL AND attachment__uploaded_by IS NULL AND attachment__created_at IS NULL)`
- `lab_excluded_expense_evidence`
  `CHECK (kind = 'expense_evidence'::text OR expense_evidence__id IS NULL AND expense_evidence__expense_id IS NULL AND expense_evidence__attachment_id IS NULL AND expense_evidence__kind IS NULL AND expense_evidence__created_at IS NULL)`
- `lab_excluded_finance_attachment`
  `CHECK (kind = 'finance_attachment'::text OR finance_attachment__id IS NULL AND finance_attachment__owner_type IS NULL AND finance_attachment__owner_id IS NULL AND finance_attachment__kind IS NULL AND finance_attachment__object_key IS NULL AND finance_attachment__original_name IS NULL AND finance_attachment__mime_type IS NULL AND finance_attachment__byte_size IS NULL AND finance_attachment__sha256 IS NULL AND finance_attachment__created_by IS NULL AND finance_attachment__created_at IS NULL)`
- `lab_kind_file_record`
  `CHECK (kind = ANY (ARRAY['attachment'::text, 'finance_attachment'::text, 'expense_evidence'::text]))`
- `lab_required_attachment`
  `CHECK (NOT kind = 'attachment'::text OR attachment__id IS NOT NULL AND attachment__object_key IS NOT NULL AND attachment__original_name IS NOT NULL AND attachment__mime_type IS NOT NULL AND attachment__byte_size IS NOT NULL AND attachment__sha256 IS NOT NULL AND attachment__uploaded_by IS NOT NULL AND attachment__created_at IS NOT NULL)`
- `lab_required_expense_evidence`
  `CHECK (NOT kind = 'expense_evidence'::text OR expense_evidence__id IS NOT NULL AND expense_evidence__expense_id IS NOT NULL AND expense_evidence__attachment_id IS NOT NULL AND expense_evidence__kind IS NOT NULL AND expense_evidence__created_at IS NOT NULL)`
- `lab_required_finance_attachment`
  `CHECK (NOT kind = 'finance_attachment'::text OR finance_attachment__id IS NOT NULL AND finance_attachment__owner_type IS NOT NULL AND finance_attachment__owner_id IS NOT NULL AND finance_attachment__kind IS NOT NULL AND finance_attachment__object_key IS NOT NULL AND finance_attachment__original_name IS NOT NULL AND finance_attachment__mime_type IS NOT NULL AND finance_attachment__byte_size IS NOT NULL AND finance_attachment__sha256 IS NOT NULL AND finance_attachment__created_by IS NOT NULL AND finance_attachment__created_at IS NOT NULL)`

## catalog_entry

Room types, units, asset categories and expense categories.

**Loại bản ghi** `asset_category`, `expense_category`, `finance_expense_category`, `room_type`, `unit`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `room_type__id` | `uuid` |  |
| `room_type__code` | `character varying(60)` |  |
| `room_type__name` | `character varying(200)` |  |
| `room_type__mode` | `character varying(20)` |  |
| `room_type__capacity` | `integer` |  |
| `room_type__description` | `text` |  |
| `room_type__active` | `boolean` |  |
| `room_type__created_at` | `timestamp with time zone` |  |
| `unit__id` | `uuid` |  |
| `unit__code` | `character varying(60)` |  |
| `unit__name` | `character varying(200)` |  |
| `unit__created_at` | `timestamp with time zone` |  |
| `asset_category__id` | `uuid` |  |
| `asset_category__branch_id` | `uuid` |  |
| `asset_category__code` | `character varying(60)` |  |
| `asset_category__name` | `character varying(200)` |  |
| `asset_category__active` | `boolean` |  |
| `asset_category__created_at` | `timestamp with time zone` |  |
| `asset_category__description` | `character varying(500)` |  |
| `expense_category__id` | `uuid` |  |
| `expense_category__code` | `character varying(60)` |  |
| `expense_category__name` | `character varying(200)` |  |
| `expense_category__class` | `character varying(10)` |  |
| `expense_category__active` | `boolean` |  |
| `expense_category__created_at` | `timestamp with time zone` |  |
| `finance_expense_category__id` | `uuid` |  |
| `finance_expense_category__code` | `character varying(40)` |  |
| `finance_expense_category__name` | `character varying(120)` |  |
| `finance_expense_category__description` | `character varying(500)` |  |
| `finance_expense_category__active` | `boolean` |  |
| `finance_expense_category__created_by` | `uuid` |  |
| `finance_expense_category__created_at` | `timestamp with time zone` |  |
| `finance_expense_category__updated_at` | `timestamp with time zone` |  |
| `finance_expense_category__cost_type` | `character varying(5)` |  |
| `finance_expense_category__category_group` | `character varying(20)` |  |
| `finance_expense_category__cost_nature` | `character varying(10)` |  |
| `finance_expense_category__recognition_mode` | `character varying(12)` |  |
| `finance_expense_category__default_allocation_months` | `integer` |  |
| `finance_expense_category__invoice_required` | `boolean` |  |
| `finance_expense_category__reimbursement_allowed` | `boolean` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX asset_category_branch_id_code_key ON gcmb_store.catalog_entry USING btree (asset_category__branch_id, asset_category__code)`
- `CREATE UNIQUE INDEX asset_category_pkey ON gcmb_store.catalog_entry USING btree (asset_category__id)`
- `CREATE UNIQUE INDEX expense_category_code_key ON gcmb_store.catalog_entry USING btree (expense_category__code)`
- `CREATE UNIQUE INDEX expense_category_pkey ON gcmb_store.catalog_entry USING btree (expense_category__id)`
- `CREATE UNIQUE INDEX finance_expense_category_code_key ON gcmb_store.catalog_entry USING btree (finance_expense_category__code)`
- `CREATE UNIQUE INDEX finance_expense_category_name_key ON gcmb_store.catalog_entry USING btree (finance_expense_category__name)`
- `CREATE UNIQUE INDEX finance_expense_category_pkey ON gcmb_store.catalog_entry USING btree (finance_expense_category__id)`
- `CREATE UNIQUE INDEX room_type_code_key ON gcmb_store.catalog_entry USING btree (room_type__code)`
- `CREATE UNIQUE INDEX room_type_pkey ON gcmb_store.catalog_entry USING btree (room_type__id)`
- `CREATE UNIQUE INDEX unit_code_key ON gcmb_store.catalog_entry USING btree (unit__code)`
- `CREATE UNIQUE INDEX unit_pkey ON gcmb_store.catalog_entry USING btree (unit__id)`
- `CREATE UNIQUE INDEX ux_asset_category_global_code ON gcmb_store.catalog_entry USING btree (asset_category__code) WHERE (asset_category__branch_id IS NULL)`

### Khóa ngoại đi ra

- `asset_category_branch_id_fkey`
  `FOREIGN KEY (asset_category__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `finance_expense_category_created_by_fkey`
  `FOREIGN KEY (finance_expense_category__created_by) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `asset_category_branch_id_code_key`
  `UNIQUE (asset_category__branch_id, asset_category__code)`
- `asset_category_pkey`
  `UNIQUE (asset_category__id)`
- `catalog_entry_kind_not_null`
  `NOT NULL kind`
- `expense_category_class_check`
  `CHECK (NOT kind = 'expense_category'::text OR (expense_category__class::text = ANY (ARRAY['OPEX'::character varying::text, 'CAPEX'::character varying::text])))`
- `expense_category_code_key`
  `UNIQUE (expense_category__code)`
- `expense_category_pkey`
  `UNIQUE (expense_category__id)`
- `finance_expense_category_allocation_months_check`
  `CHECK (NOT kind = 'finance_expense_category'::text OR finance_expense_category__recognition_mode::text = 'IMMEDIATE'::text AND finance_expense_category__default_allocation_months IS NULL OR finance_expense_category__recognition_mode::text = 'ALLOCATED'::text AND finance_expense_category__default_allocation_months >= 2 AND finance_expense_category__default_allocation_months <= 60)`
- `finance_expense_category_category_group_check`
  `CHECK (NOT kind = 'finance_expense_category'::text OR (finance_expense_category__category_group::text = ANY (ARRAY['RENT'::character varying::text, 'UTILITIES'::character varying::text, 'INGREDIENTS'::character varying::text, 'MAINTENANCE'::character varying::text, 'MARKETING'::character varying::text, 'EQUIPMENT'::character varying::text, 'OTHER'::character varying::text])))`
- `finance_expense_category_code_key`
  `UNIQUE (finance_expense_category__code)`
- `finance_expense_category_cost_nature_check`
  `CHECK (NOT kind = 'finance_expense_category'::text OR (finance_expense_category__cost_nature::text = ANY (ARRAY['FIXED'::character varying::text, 'VARIABLE'::character varying::text])))`
- `finance_expense_category_cost_type_check`
  `CHECK (NOT kind = 'finance_expense_category'::text OR (finance_expense_category__cost_type::text = ANY (ARRAY['OPEX'::character varying::text, 'CAPEX'::character varying::text])))`
- `finance_expense_category_name_key`
  `UNIQUE (finance_expense_category__name)`
- `finance_expense_category_pkey`
  `UNIQUE (finance_expense_category__id)`
- `finance_expense_category_recognition_mode_check`
  `CHECK (NOT kind = 'finance_expense_category'::text OR (finance_expense_category__recognition_mode::text = ANY (ARRAY['IMMEDIATE'::character varying::text, 'ALLOCATED'::character varying::text])))`
- `lab_excluded_asset_category`
  `CHECK (kind = 'asset_category'::text OR asset_category__id IS NULL AND asset_category__branch_id IS NULL AND asset_category__code IS NULL AND asset_category__name IS NULL AND asset_category__active IS NULL AND asset_category__created_at IS NULL AND asset_category__description IS NULL)`
- `lab_excluded_expense_category`
  `CHECK (kind = 'expense_category'::text OR expense_category__id IS NULL AND expense_category__code IS NULL AND expense_category__name IS NULL AND expense_category__class IS NULL AND expense_category__active IS NULL AND expense_category__created_at IS NULL)`
- `lab_excluded_finance_expense_category`
  `CHECK (kind = 'finance_expense_category'::text OR finance_expense_category__id IS NULL AND finance_expense_category__code IS NULL AND finance_expense_category__name IS NULL AND finance_expense_category__description IS NULL AND finance_expense_category__active IS NULL AND finance_expense_category__created_by IS NULL AND finance_expense_category__created_at IS NULL AND finance_expense_category__updated_at IS NULL AND finance_expense_category__cost_type IS NULL AND finance_expense_category__category_group IS NULL AND finance_expense_category__cost_nature IS NULL AND finance_expense_category__recognition_mode IS NULL AND finance_expense_category__default_allocation_months IS NULL AND finance_expense_category__invoice_required IS NULL AND finance_expense_category__reimbursement_allowed IS NULL)`
- `lab_excluded_room_type`
  `CHECK (kind = 'room_type'::text OR room_type__id IS NULL AND room_type__code IS NULL AND room_type__name IS NULL AND room_type__mode IS NULL AND room_type__capacity IS NULL AND room_type__description IS NULL AND room_type__active IS NULL AND room_type__created_at IS NULL)`
- `lab_excluded_unit`
  `CHECK (kind = 'unit'::text OR unit__id IS NULL AND unit__code IS NULL AND unit__name IS NULL AND unit__created_at IS NULL)`
- `lab_kind_catalog_entry`
  `CHECK (kind = ANY (ARRAY['room_type'::text, 'unit'::text, 'asset_category'::text, 'expense_category'::text, 'finance_expense_category'::text]))`
- `lab_required_asset_category`
  `CHECK (NOT kind = 'asset_category'::text OR asset_category__id IS NOT NULL AND asset_category__code IS NOT NULL AND asset_category__name IS NOT NULL AND asset_category__active IS NOT NULL AND asset_category__created_at IS NOT NULL AND asset_category__description IS NOT NULL)`
- `lab_required_expense_category`
  `CHECK (NOT kind = 'expense_category'::text OR expense_category__id IS NOT NULL AND expense_category__code IS NOT NULL AND expense_category__name IS NOT NULL AND expense_category__class IS NOT NULL AND expense_category__active IS NOT NULL AND expense_category__created_at IS NOT NULL)`
- `lab_required_finance_expense_category`
  `CHECK (NOT kind = 'finance_expense_category'::text OR finance_expense_category__id IS NOT NULL AND finance_expense_category__code IS NOT NULL AND finance_expense_category__name IS NOT NULL AND finance_expense_category__description IS NOT NULL AND finance_expense_category__active IS NOT NULL AND finance_expense_category__created_by IS NOT NULL AND finance_expense_category__created_at IS NOT NULL AND finance_expense_category__updated_at IS NOT NULL AND finance_expense_category__cost_type IS NOT NULL AND finance_expense_category__category_group IS NOT NULL AND finance_expense_category__cost_nature IS NOT NULL AND finance_expense_category__recognition_mode IS NOT NULL AND finance_expense_category__invoice_required IS NOT NULL AND finance_expense_category__reimbursement_allowed IS NOT NULL)`
- `lab_required_room_type`
  `CHECK (NOT kind = 'room_type'::text OR room_type__id IS NOT NULL AND room_type__code IS NOT NULL AND room_type__name IS NOT NULL AND room_type__mode IS NOT NULL AND room_type__capacity IS NOT NULL AND room_type__active IS NOT NULL AND room_type__created_at IS NOT NULL)`
- `lab_required_unit`
  `CHECK (NOT kind = 'unit'::text OR unit__id IS NOT NULL AND unit__code IS NOT NULL AND unit__name IS NOT NULL AND unit__created_at IS NOT NULL)`
- `room_type_capacity_check`
  `CHECK (NOT kind = 'room_type'::text OR room_type__capacity > 0)`
- `room_type_code_key`
  `UNIQUE (room_type__code)`
- `room_type_mode_check`
  `CHECK (NOT kind = 'room_type'::text OR (room_type__mode::text = ANY (ARRAY['CINEMA'::character varying::text, 'MUSIC_BOX'::character varying::text])))`
- `room_type_pkey`
  `UNIQUE (room_type__id)`
- `unit_code_key`
  `UNIQUE (unit__code)`
- `unit_pkey`
  `UNIQUE (unit__id)`

## room

Room identity, branch, category, capacity and operating status.

**Loại bản ghi** `room`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `room__id` | `uuid` |  |
| `room__branch_id` | `uuid` |  |
| `room__room_type_id` | `uuid` |  |
| `room__code` | `character varying(60)` |  |
| `room__name` | `character varying(200)` |  |
| `room__capacity` | `integer` |  |
| `room__operating_status` | `character varying(25)` |  |
| `room__created_at` | `timestamp with time zone` |  |
| `room__floor_number` | `integer` |  |
| `room__description` | `text` |  |
| `room__status_reason` | `text` |  |
| `room__expected_ready_at` | `timestamp with time zone` |  |
| `room__mr_code` | `character varying(40)` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX room_branch_id_code_key ON gcmb_store.room USING btree (room__branch_id, room__code)`
- `CREATE UNIQUE INDEX room_id_branch_id_key ON gcmb_store.room USING btree (room__id, room__branch_id)`
- `CREATE UNIQUE INDEX room_pkey ON gcmb_store.room USING btree (room__id)`
- `CREATE UNIQUE INDEX uq_room_mr_code ON gcmb_store.room USING btree (room__mr_code)`

### Khóa ngoại đi ra

- `room_branch_id_fkey`
  `FOREIGN KEY (room__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `room_room_type_id_fkey`
  `FOREIGN KEY (room__room_type_id) REFERENCES gcmb_store.catalog_entry(room_type__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `lab_excluded_room`
  `CHECK (kind = 'room'::text OR room__id IS NULL AND room__branch_id IS NULL AND room__room_type_id IS NULL AND room__code IS NULL AND room__name IS NULL AND room__capacity IS NULL AND room__operating_status IS NULL AND room__created_at IS NULL AND room__floor_number IS NULL AND room__description IS NULL AND room__status_reason IS NULL AND room__expected_ready_at IS NULL AND room__mr_code IS NULL)`
- `lab_kind_room`
  `CHECK (kind = 'room'::text)`
- `lab_required_room`
  `CHECK (NOT kind = 'room'::text OR room__id IS NOT NULL AND room__branch_id IS NOT NULL AND room__room_type_id IS NOT NULL AND room__code IS NOT NULL AND room__name IS NOT NULL AND room__capacity IS NOT NULL AND room__operating_status IS NOT NULL AND room__created_at IS NOT NULL AND room__floor_number IS NOT NULL AND room__description IS NOT NULL AND room__status_reason IS NOT NULL AND room__mr_code IS NOT NULL)`
- `room_branch_id_code_key`
  `UNIQUE (room__branch_id, room__code)`
- `room_capacity_check`
  `CHECK (NOT kind = 'room'::text OR room__capacity > 0)`
- `room_floor_number_check`
  `CHECK (NOT kind = 'room'::text OR room__floor_number >= '-5'::integer AND room__floor_number <= 100)`
- `room_id_branch_id_key`
  `UNIQUE (room__id, room__branch_id)`
- `room_kind_not_null`
  `NOT NULL kind`
- `room_operating_status_check`
  `CHECK (NOT kind = 'room'::text OR (room__operating_status::text = ANY (ARRAY['AVAILABLE'::character varying::text, 'CLEANING'::character varying::text, 'UNDER_MAINTENANCE'::character varying::text, 'INACTIVE'::character varying::text])))`
- `room_operating_status_without_cleaning_check`
  `CHECK (NOT kind = 'room'::text OR (room__operating_status::text = ANY (ARRAY['AVAILABLE'::character varying::text, 'UNDER_MAINTENANCE'::character varying::text, 'INACTIVE'::character varying::text])))`
- `room_pkey`
  `UNIQUE (room__id)`

## price_offer

Branch/global hourly pricing and combo offers.

**Loại bản ghi** `combo`, `price_rule`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `price_rule__id` | `uuid` |  |
| `price_rule__room_type_id` | `uuid` |  |
| `price_rule__branch_id` | `uuid` |  |
| `price_rule__name` | `character varying(200)` |  |
| `price_rule__valid_from` | `date` |  |
| `price_rule__valid_to` | `date` |  |
| `price_rule__day_kind` | `character varying(20)` |  |
| `price_rule__specific_date` | `date` |  |
| `price_rule__minute_from` | `integer` |  |
| `price_rule__minute_to` | `integer` |  |
| `price_rule__hourly_price` | `numeric(18,0)` |  |
| `price_rule__overtime_hourly_price` | `numeric(18,0)` |  |
| `price_rule__billing_step_minutes` | `integer` |  |
| `price_rule__priority` | `integer` |  |
| `price_rule__active` | `boolean` |  |
| `price_rule__created_at` | `timestamp with time zone` |  |
| `price_rule__code` | `character varying(60)` |  |
| `price_rule__version` | `integer` |  |
| `price_rule__weekdays` | `smallint[]` |  |
| `combo__id` | `uuid` |  |
| `combo__code` | `character varying(60)` |  |
| `combo__version` | `integer` |  |
| `combo__room_type_id` | `uuid` |  |
| `combo__name` | `character varying(200)` |  |
| `combo__duration_minutes` | `integer` |  |
| `combo__price` | `numeric(18,0)` |  |
| `combo__deposit_required` | `numeric(18,0)` |  |
| `combo__overtime_hourly_price` | `numeric(18,0)` |  |
| `combo__valid_from` | `timestamp with time zone` |  |
| `combo__valid_to` | `timestamp with time zone` |  |
| `combo__active` | `boolean` |  |
| `combo__created_at` | `timestamp with time zone` |  |
| `combo__mode` | `character varying(20)` |  |
| `combo__branch_id` | `uuid` |  |
| `combo__day_group` | `character varying(20)` |  |
| `combo__minute_from` | `integer` |  |
| `combo__minute_to` | `integer` |  |
| `combo__min_guests` | `integer` |  |
| `combo__max_guests` | `integer` |  |
| `combo__included_description` | `text` |  |
| `combo__priority` | `integer` |  |
| `combo__included_fnb_quantity` | `integer` |  |
| `combo__included_food_quantity` | `integer` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX combo_code_version_key ON gcmb_store.price_offer USING btree (combo__code, combo__version)`
- `CREATE UNIQUE INDEX combo_pkey ON gcmb_store.price_offer USING btree (combo__id)`
- `CREATE UNIQUE INDEX price_rule_code_version_unique ON gcmb_store.price_offer USING btree (price_rule__code, price_rule__version)`
- `CREATE UNIQUE INDEX price_rule_pkey ON gcmb_store.price_offer USING btree (price_rule__id)`

### Khóa ngoại đi ra

- `combo_branch_id_fkey`
  `FOREIGN KEY (combo__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `combo_room_type_id_fkey`
  `FOREIGN KEY (combo__room_type_id) REFERENCES gcmb_store.catalog_entry(room_type__id) ON DELETE RESTRICT`
- `price_rule_branch_id_fkey`
  `FOREIGN KEY (price_rule__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `price_rule_room_type_id_fkey`
  `FOREIGN KEY (price_rule__room_type_id) REFERENCES gcmb_store.catalog_entry(room_type__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `ck_combo_included_fnb_quantity_nonnegative`
  `CHECK (NOT kind = 'combo'::text OR combo__included_fnb_quantity >= 0)`
- `ck_combo_included_food_quantity_range`
  `CHECK (NOT kind = 'combo'::text OR combo__included_food_quantity >= 0 AND combo__included_food_quantity <= 20)`
- `combo_check`
  `CHECK (NOT kind = 'combo'::text OR combo__version > 0 AND combo__duration_minutes > 0)`
- `combo_check1`
  `CHECK (NOT kind = 'combo'::text OR combo__price >= 0::numeric AND combo__deposit_required >= 0::numeric AND combo__overtime_hourly_price >= 0::numeric)`
- `combo_check2`
  `CHECK (NOT kind = 'combo'::text OR combo__valid_to IS NULL OR combo__valid_to > combo__valid_from)`
- `combo_code_version_key`
  `UNIQUE (combo__code, combo__version)`
- `combo_day_group_check`
  `CHECK (NOT kind = 'combo'::text OR (combo__day_group::text = ANY (ARRAY['ALL'::character varying::text, 'MON_THU'::character varying::text, 'FRI_SUN'::character varying::text, 'WEEKDAY'::character varying::text, 'WEEKEND'::character varying::text])))`
- `combo_guest_range_check`
  `CHECK (NOT kind = 'combo'::text OR combo__min_guests > 0 AND (combo__max_guests IS NULL OR combo__max_guests >= combo__min_guests))`
- `combo_mode_check`
  `CHECK (NOT kind = 'combo'::text OR (combo__mode::text = ANY (ARRAY['CINEMA'::character varying::text, 'MUSIC_BOX'::character varying::text])))`
- `combo_pkey`
  `UNIQUE (combo__id)`
- `combo_schedule_check`
  `CHECK (NOT kind = 'combo'::text OR combo__minute_from >= 0 AND combo__minute_from <= 1439 AND combo__minute_to >= 1 AND combo__minute_to <= 1440 AND combo__minute_from <> combo__minute_to)`
- `lab_excluded_combo`
  `CHECK (kind = 'combo'::text OR combo__id IS NULL AND combo__code IS NULL AND combo__version IS NULL AND combo__room_type_id IS NULL AND combo__name IS NULL AND combo__duration_minutes IS NULL AND combo__price IS NULL AND combo__deposit_required IS NULL AND combo__overtime_hourly_price IS NULL AND combo__valid_from IS NULL AND combo__valid_to IS NULL AND combo__active IS NULL AND combo__created_at IS NULL AND combo__mode IS NULL AND combo__branch_id IS NULL AND combo__day_group IS NULL AND combo__minute_from IS NULL AND combo__minute_to IS NULL AND combo__min_guests IS NULL AND combo__max_guests IS NULL AND combo__included_description IS NULL AND combo__priority IS NULL AND combo__included_fnb_quantity IS NULL AND combo__included_food_quantity IS NULL)`
- `lab_excluded_price_rule`
  `CHECK (kind = 'price_rule'::text OR price_rule__id IS NULL AND price_rule__room_type_id IS NULL AND price_rule__branch_id IS NULL AND price_rule__name IS NULL AND price_rule__valid_from IS NULL AND price_rule__valid_to IS NULL AND price_rule__day_kind IS NULL AND price_rule__specific_date IS NULL AND price_rule__minute_from IS NULL AND price_rule__minute_to IS NULL AND price_rule__hourly_price IS NULL AND price_rule__overtime_hourly_price IS NULL AND price_rule__billing_step_minutes IS NULL AND price_rule__priority IS NULL AND price_rule__active IS NULL AND price_rule__created_at IS NULL AND price_rule__code IS NULL AND price_rule__version IS NULL AND price_rule__weekdays IS NULL)`
- `lab_kind_price_offer`
  `CHECK (kind = ANY (ARRAY['price_rule'::text, 'combo'::text]))`
- `lab_required_combo`
  `CHECK (NOT kind = 'combo'::text OR combo__id IS NOT NULL AND combo__code IS NOT NULL AND combo__version IS NOT NULL AND combo__room_type_id IS NOT NULL AND combo__name IS NOT NULL AND combo__duration_minutes IS NOT NULL AND combo__price IS NOT NULL AND combo__deposit_required IS NOT NULL AND combo__overtime_hourly_price IS NOT NULL AND combo__valid_from IS NOT NULL AND combo__active IS NOT NULL AND combo__created_at IS NOT NULL AND combo__mode IS NOT NULL AND combo__day_group IS NOT NULL AND combo__minute_from IS NOT NULL AND combo__minute_to IS NOT NULL AND combo__min_guests IS NOT NULL AND combo__included_description IS NOT NULL AND combo__priority IS NOT NULL AND combo__included_fnb_quantity IS NOT NULL AND combo__included_food_quantity IS NOT NULL)`
- `lab_required_price_rule`
  `CHECK (NOT kind = 'price_rule'::text OR price_rule__id IS NOT NULL AND price_rule__room_type_id IS NOT NULL AND price_rule__name IS NOT NULL AND price_rule__valid_from IS NOT NULL AND price_rule__day_kind IS NOT NULL AND price_rule__minute_from IS NOT NULL AND price_rule__minute_to IS NOT NULL AND price_rule__hourly_price IS NOT NULL AND price_rule__overtime_hourly_price IS NOT NULL AND price_rule__billing_step_minutes IS NOT NULL AND price_rule__priority IS NOT NULL AND price_rule__active IS NOT NULL AND price_rule__created_at IS NOT NULL AND price_rule__code IS NOT NULL AND price_rule__version IS NOT NULL AND price_rule__weekdays IS NOT NULL)`
- `price_offer_kind_not_null`
  `NOT NULL kind`
- `price_rule_check`
  `CHECK (NOT kind = 'price_rule'::text OR price_rule__valid_to IS NULL OR price_rule__valid_to > price_rule__valid_from)`
- `price_rule_check1`
  `CHECK (NOT kind = 'price_rule'::text OR price_rule__minute_from >= 0 AND price_rule__minute_to <= 1440 AND price_rule__minute_to > price_rule__minute_from)`
- `price_rule_check2`
  `CHECK (NOT kind = 'price_rule'::text OR price_rule__hourly_price >= 0::numeric AND price_rule__overtime_hourly_price >= 0::numeric AND price_rule__billing_step_minutes > 0)`
- `price_rule_check3`
  `CHECK (NOT kind = 'price_rule'::text OR (price_rule__day_kind::text = 'SPECIFIC'::text) = (price_rule__specific_date IS NOT NULL))`
- `price_rule_code_version_unique`
  `UNIQUE (price_rule__code, price_rule__version)`
- `price_rule_day_kind_check`
  `CHECK (NOT kind = 'price_rule'::text OR (price_rule__day_kind::text = ANY (ARRAY['ALL'::character varying::text, 'WEEKDAY'::character varying::text, 'WEEKEND'::character varying::text, 'HOLIDAY'::character varying::text, 'SPECIFIC'::character varying::text])))`
- `price_rule_pkey`
  `UNIQUE (price_rule__id)`
- `price_rule_version_check`
  `CHECK (NOT kind = 'price_rule'::text OR price_rule__version > 0)`
- `price_rule_weekdays_check`
  `CHECK (NOT kind = 'price_rule'::text OR cardinality(price_rule__weekdays) >= 1 AND cardinality(price_rule__weekdays) <= 7)`

## offer_item

Combo menu inclusions and booking-level offer snapshots.

**Loại bản ghi** `booking_combo_item`, `combo_item`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `combo_item__id` | `uuid` |  |
| `combo_item__combo_id` | `uuid` |  |
| `combo_item__menu_item_id` | `uuid` |  |
| `combo_item__quantity` | `numeric(18,3)` |  |
| `combo_item__created_at` | `timestamp with time zone` |  |
| `combo_item__menu_item_code` | `character varying(60)` |  |
| `combo_item__menu_item_name` | `character varying(200)` |  |
| `combo_item__menu_item_category` | `character varying(200)` |  |
| `booking_combo_item__id` | `uuid` |  |
| `booking_combo_item__booking_id` | `uuid` |  |
| `booking_combo_item__combo_item_id` | `uuid` |  |
| `booking_combo_item__menu_item_id` | `uuid` |  |
| `booking_combo_item__item_name_snapshot` | `character varying(200)` |  |
| `booking_combo_item__included_quantity` | `numeric(18,3)` |  |
| `booking_combo_item__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX booking_combo_item_booking_id_menu_item_id_key ON gcmb_store.offer_item USING btree (booking_combo_item__booking_id, booking_combo_item__menu_item_id)`
- `CREATE UNIQUE INDEX booking_combo_item_id_booking_id_key ON gcmb_store.offer_item USING btree (booking_combo_item__id, booking_combo_item__booking_id)`
- `CREATE UNIQUE INDEX booking_combo_item_pkey ON gcmb_store.offer_item USING btree (booking_combo_item__id)`
- `CREATE UNIQUE INDEX combo_item_combo_id_menu_item_id_key ON gcmb_store.offer_item USING btree (combo_item__combo_id, combo_item__menu_item_id)`
- `CREATE UNIQUE INDEX combo_item_pkey ON gcmb_store.offer_item USING btree (combo_item__id)`

### Khóa ngoại đi ra

- `booking_combo_item_booking_id_fkey`
  `FOREIGN KEY (booking_combo_item__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `booking_combo_item_combo_item_id_fkey`
  `FOREIGN KEY (booking_combo_item__combo_item_id) REFERENCES gcmb_store.offer_item(combo_item__id) ON DELETE RESTRICT`
- `booking_combo_item_menu_item_id_fkey`
  `FOREIGN KEY (booking_combo_item__menu_item_id) REFERENCES gcmb_store.product(menu_item__id) ON DELETE RESTRICT`
- `combo_item_combo_id_fkey`
  `FOREIGN KEY (combo_item__combo_id) REFERENCES gcmb_store.price_offer(combo__id) ON DELETE RESTRICT`
- `combo_item_menu_item_id_fkey`
  `FOREIGN KEY (combo_item__menu_item_id) REFERENCES gcmb_store.product(menu_item__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `booking_combo_item_booking_id_menu_item_id_key`
  `UNIQUE (booking_combo_item__booking_id, booking_combo_item__menu_item_id)`
- `booking_combo_item_id_booking_id_key`
  `UNIQUE (booking_combo_item__id, booking_combo_item__booking_id)`
- `booking_combo_item_included_quantity_check`
  `CHECK (NOT kind = 'booking_combo_item'::text OR booking_combo_item__included_quantity > 0::numeric)`
- `booking_combo_item_pkey`
  `UNIQUE (booking_combo_item__id)`
- `combo_item_combo_id_menu_item_id_key`
  `UNIQUE (combo_item__combo_id, combo_item__menu_item_id)`
- `combo_item_pkey`
  `UNIQUE (combo_item__id)`
- `combo_item_quantity_check`
  `CHECK (NOT kind = 'combo_item'::text OR combo_item__quantity > 0::numeric)`
- `lab_excluded_booking_combo_item`
  `CHECK (kind = 'booking_combo_item'::text OR booking_combo_item__id IS NULL AND booking_combo_item__booking_id IS NULL AND booking_combo_item__combo_item_id IS NULL AND booking_combo_item__menu_item_id IS NULL AND booking_combo_item__item_name_snapshot IS NULL AND booking_combo_item__included_quantity IS NULL AND booking_combo_item__created_at IS NULL)`
- `lab_excluded_combo_item`
  `CHECK (kind = 'combo_item'::text OR combo_item__id IS NULL AND combo_item__combo_id IS NULL AND combo_item__menu_item_id IS NULL AND combo_item__quantity IS NULL AND combo_item__created_at IS NULL AND combo_item__menu_item_code IS NULL AND combo_item__menu_item_name IS NULL AND combo_item__menu_item_category IS NULL)`
- `lab_kind_offer_item`
  `CHECK (kind = ANY (ARRAY['combo_item'::text, 'booking_combo_item'::text]))`
- `lab_required_booking_combo_item`
  `CHECK (NOT kind = 'booking_combo_item'::text OR booking_combo_item__id IS NOT NULL AND booking_combo_item__booking_id IS NOT NULL AND booking_combo_item__menu_item_id IS NOT NULL AND booking_combo_item__item_name_snapshot IS NOT NULL AND booking_combo_item__included_quantity IS NOT NULL AND booking_combo_item__created_at IS NOT NULL)`
- `lab_required_combo_item`
  `CHECK (NOT kind = 'combo_item'::text OR combo_item__id IS NOT NULL AND combo_item__combo_id IS NOT NULL AND combo_item__menu_item_id IS NOT NULL AND combo_item__quantity IS NOT NULL AND combo_item__created_at IS NOT NULL AND combo_item__menu_item_code IS NOT NULL AND combo_item__menu_item_name IS NOT NULL AND combo_item__menu_item_category IS NOT NULL)`
- `offer_item_kind_not_null`
  `NOT NULL kind`

## booking

Reservation, deposit account, hourly meter, bill and tax invoice request.

**Loại bản ghi** `bill`, `booking`, `booking_hourly_meter`, `deposit`, `tax_invoice_request`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `booking__id` | `uuid` |  |
| `booking__branch_id` | `uuid` |  |
| `booking__code` | `character varying(60)` |  |
| `booking__contact_name` | `character varying(200)` |  |
| `booking__contact_phone` | `character varying(30)` |  |
| `booking__channel` | `character varying(20)` |  |
| `booking__planned_start` | `timestamp with time zone` |  |
| `booking__planned_end` | `timestamp with time zone` |  |
| `booking__actual_checkin` | `timestamp with time zone` |  |
| `booking__actual_checkout` | `timestamp with time zone` |  |
| `booking__status` | `character varying(20)` |  |
| `booking__cancelled_at` | `timestamp with time zone` |  |
| `booking__cancellation_reason` | `text` |  |
| `booking__refund_cutoff_minutes` | `integer` |  |
| `booking__created_by` | `uuid` |  |
| `booking__note` | `text` |  |
| `booking__created_at` | `timestamp with time zone` |  |
| `booking__guest_count` | `integer` |  |
| `booking__combo_included_drink_quantity` | `integer` |  |
| `booking__combo_included_food_quantity` | `integer` |  |
| `booking__room_type_id` | `uuid` |  |
| `booking_hourly_meter__id` | `uuid` |  |
| `booking_hourly_meter__booking_id` | `uuid` |  |
| `booking_hourly_meter__allocation_id` | `uuid` |  |
| `booking_hourly_meter__price_rule_id` | `uuid` |  |
| `booking_hourly_meter__started_at` | `timestamp with time zone` |  |
| `booking_hourly_meter__billed_from` | `timestamp with time zone` |  |
| `booking_hourly_meter__original_allocation_end` | `timestamp with time zone` |  |
| `booking_hourly_meter__reserved_until` | `timestamp with time zone` |  |
| `booking_hourly_meter__hourly_price` | `numeric(18,0)` |  |
| `booking_hourly_meter__status` | `character varying(20)` |  |
| `booking_hourly_meter__stopped_at` | `timestamp with time zone` |  |
| `booking_hourly_meter__billed_minutes` | `integer` |  |
| `booking_hourly_meter__amount` | `numeric(18,0)` |  |
| `booking_hourly_meter__started_by` | `uuid` |  |
| `booking_hourly_meter__stopped_by` | `uuid` |  |
| `deposit__id` | `uuid` |  |
| `deposit__booking_id` | `uuid` |  |
| `deposit__created_at` | `timestamp with time zone` |  |
| `bill__id` | `uuid` |  |
| `bill__booking_id` | `uuid` |  |
| `bill__branch_id` | `uuid` |  |
| `bill__number` | `character varying(60)` |  |
| `bill__status` | `character varying(20)` |  |
| `bill__gross_amount` | `numeric(18,0)` |  |
| `bill__discount_amount` | `numeric(18,0)` |  |
| `bill__discount_reference` | `character varying(200)` |  |
| `bill__discount_reason` | `text` |  |
| `bill__discount_by` | `uuid` |  |
| `bill__net_amount` | `numeric(18,0)` |  |
| `bill__issued_at` | `timestamp with time zone` |  |
| `bill__completed_at` | `timestamp with time zone` |  |
| `bill__created_at` | `timestamp with time zone` |  |
| `bill__checkout_at` | `timestamp with time zone` |  |
| `bill__inspection_note` | `text` |  |
| `bill__issued_by` | `uuid` |  |
| `bill__planned_cash` | `numeric(18,0)` |  |
| `bill__planned_cash_tendered` | `numeric(18,0)` |  |
| `bill__checkout_rounding_adjustment` | `numeric(18,0)` |  |
| `tax_invoice_request__booking_id` | `uuid` |  |
| `tax_invoice_request__buyer_name` | `character varying(200)` |  |
| `tax_invoice_request__tax_code` | `character varying(30)` |  |
| `tax_invoice_request__buyer_address` | `character varying(2000)` |  |
| `tax_invoice_request__contact_email` | `character varying(254)` |  |
| `tax_invoice_request__status` | `character varying(30)` |  |
| `tax_invoice_request__note` | `character varying(2000)` |  |
| `tax_invoice_request__delivery_result` | `character varying(2000)` |  |
| `tax_invoice_request__version` | `bigint` |  |
| `tax_invoice_request__created_by` | `uuid` |  |
| `tax_invoice_request__updated_by` | `uuid` |  |
| `tax_invoice_request__created_at` | `timestamp with time zone` |  |
| `tax_invoice_request__updated_at` | `timestamp with time zone` |  |
| `tax_invoice_request__einvoice` | `jsonb` |  |
| `bill__vat_amount` | `numeric(18,0)` |  |
| `bill__vat_snapshot` | `jsonb` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX bill_booking_id_key ON gcmb_store.booking USING btree (bill__booking_id)`
- `CREATE UNIQUE INDEX bill_id_booking_id_key ON gcmb_store.booking USING btree (bill__id, bill__booking_id)`
- `CREATE UNIQUE INDEX bill_id_branch_id_key ON gcmb_store.booking USING btree (bill__id, bill__branch_id)`
- `CREATE UNIQUE INDEX bill_number_key ON gcmb_store.booking USING btree (bill__number)`
- `CREATE UNIQUE INDEX bill_pkey ON gcmb_store.booking USING btree (bill__id)`
- `CREATE UNIQUE INDEX booking_code_key ON gcmb_store.booking USING btree (booking__code)`
- `CREATE UNIQUE INDEX booking_hourly_meter_booking_id_key ON gcmb_store.booking USING btree (booking_hourly_meter__booking_id)`
- `CREATE UNIQUE INDEX booking_hourly_meter_pkey ON gcmb_store.booking USING btree (booking_hourly_meter__id)`
- `CREATE UNIQUE INDEX booking_id_branch_id_key ON gcmb_store.booking USING btree (booking__id, booking__branch_id)`
- `CREATE UNIQUE INDEX booking_pkey ON gcmb_store.booking USING btree (booking__id)`
- `CREATE UNIQUE INDEX deposit_booking_id_key ON gcmb_store.booking USING btree (deposit__booking_id)`
- `CREATE UNIQUE INDEX deposit_pkey ON gcmb_store.booking USING btree (deposit__id)`
- `CREATE UNIQUE INDEX tax_invoice_request_pkey ON gcmb_store.booking USING btree (tax_invoice_request__booking_id)`

### Khóa ngoại đi ra

- `bill_booking_id_branch_id_fkey`
  `FOREIGN KEY (bill__booking_id, bill__branch_id) REFERENCES gcmb_store.booking(booking__id, booking__branch_id)`
- `bill_booking_id_fkey`
  `FOREIGN KEY (bill__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `bill_branch_id_fkey`
  `FOREIGN KEY (bill__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `bill_discount_by_fkey`
  `FOREIGN KEY (bill__discount_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `bill_issued_by_fkey`
  `FOREIGN KEY (bill__issued_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `booking_branch_id_fkey`
  `FOREIGN KEY (booking__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `booking_created_by_fkey`
  `FOREIGN KEY (booking__created_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `booking_hourly_meter_allocation_id_fkey`
  `FOREIGN KEY (booking_hourly_meter__allocation_id) REFERENCES gcmb_store.room_allocation(room_allocation__id) ON DELETE RESTRICT`
- `booking_hourly_meter_booking_id_fkey`
  `FOREIGN KEY (booking_hourly_meter__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `booking_hourly_meter_price_rule_id_fkey`
  `FOREIGN KEY (booking_hourly_meter__price_rule_id) REFERENCES gcmb_store.price_offer(price_rule__id) ON DELETE RESTRICT`
- `booking_hourly_meter_started_by_fkey`
  `FOREIGN KEY (booking_hourly_meter__started_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `booking_hourly_meter_stopped_by_fkey`
  `FOREIGN KEY (booking_hourly_meter__stopped_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `booking_room_type_id_fkey`
  `FOREIGN KEY (booking__room_type_id) REFERENCES gcmb_store.catalog_entry(room_type__id)`
- `deposit_booking_id_fkey`
  `FOREIGN KEY (deposit__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `tax_invoice_request_booking_id_fkey`
  `FOREIGN KEY (tax_invoice_request__booking_id) REFERENCES gcmb_store.booking(booking__id)`
- `tax_invoice_request_created_by_fkey`
  `FOREIGN KEY (tax_invoice_request__created_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `tax_invoice_request_updated_by_fkey`
  `FOREIGN KEY (tax_invoice_request__updated_by) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `bill_booking_id_key`
  `UNIQUE (bill__booking_id)`
- `bill_check`
  `CHECK (NOT kind = 'bill'::text OR bill__gross_amount >= 0::numeric AND bill__discount_amount >= 0::numeric AND bill__discount_amount <= bill__gross_amount)`
- `bill_check1`
  `CHECK (NOT kind = 'bill'::text OR bill__net_amount = (bill__gross_amount - bill__discount_amount))`
- `bill_id_booking_id_key`
  `UNIQUE (bill__id, bill__booking_id)`
- `bill_id_branch_id_key`
  `UNIQUE (bill__id, bill__branch_id)`
- `bill_number_key`
  `UNIQUE (bill__number)`
- `bill_pkey`
  `UNIQUE (bill__id)`
- `bill_planned_cash_valid`
  `CHECK (NOT kind = 'bill'::text OR bill__planned_cash >= 0::numeric AND bill__planned_cash_tendered >= bill__planned_cash AND (bill__planned_cash > 0::numeric OR bill__planned_cash_tendered = 0::numeric))`
- `bill_status_check`
  `CHECK (NOT kind = 'bill'::text OR (bill__status::text = ANY (ARRAY['DRAFT'::character varying::text, 'ISSUED'::character varying::text, 'SETTLED'::character varying::text, 'VOID'::character varying::text])))`
- `bill_vat_snapshot_check`
  `CHECK (bill__vat_amount IS NULL AND bill__vat_snapshot IS NULL OR kind = 'bill'::text AND bill__vat_amount IS NOT NULL AND bill__vat_snapshot IS NOT NULL AND bill__vat_amount >= 0::numeric AND jsonb_typeof(bill__vat_snapshot) = 'object'::text AND bill__vat_snapshot ?& ARRAY['vatAmount'::text, 'preTaxAmount'::text, 'totalAmount'::text, 'priceBasis'::text, 'method'::text, 'gross'::text, 'discount'::text, 'lines'::text] AND (bill__vat_snapshot ->> 'priceBasis'::text) = 'EXCLUSIVE'::text AND (bill__vat_snapshot ->> 'method'::text) = 'DEDUCTION'::text AND jsonb_typeof(bill__vat_snapshot -> 'vatAmount'::text) = 'number'::text AND jsonb_typeof(bill__vat_snapshot -> 'preTaxAmount'::text) = 'number'::text AND jsonb_typeof(bill__vat_snapshot -> 'totalAmount'::text) = 'number'::text AND jsonb_typeof(bill__vat_snapshot -> 'gross'::text) = 'number'::text AND jsonb_typeof(bill__vat_snapshot -> 'discount'::text) = 'number'::text AND jsonb_typeof(bill__vat_snapshot -> 'lines'::text) = 'array'::text AND ((bill__vat_snapshot ->> 'gross'::text)::numeric) = bill__gross_amount AND ((bill__vat_snapshot ->> 'discount'::text)::numeric) = bill__discount_amount AND ((bill__vat_snapshot ->> 'vatAmount'::text)::numeric) = bill__vat_amount AND ((bill__vat_snapshot ->> 'totalAmount'::text)::numeric) = (bill__net_amount + bill__vat_amount) AND ((bill__vat_snapshot ->> 'preTaxAmount'::text)::numeric) = bill__net_amount)`
- `booking_check`
  `CHECK (NOT kind = 'booking'::text OR booking__planned_end > booking__planned_start)`
- `booking_check1`
  `CHECK (NOT kind = 'booking'::text OR booking__actual_checkout IS NULL OR booking__actual_checkin IS NOT NULL AND booking__actual_checkout >= booking__actual_checkin)`
- `booking_code_key`
  `UNIQUE (booking__code)`
- `booking_guest_count_check`
  `CHECK (NOT kind = 'booking'::text OR booking__guest_count > 0)`
- `booking_hourly_meter_booking_id_key`
  `UNIQUE (booking_hourly_meter__booking_id)`
- `booking_hourly_meter_check`
  `CHECK (NOT kind = 'booking_hourly_meter'::text OR booking_hourly_meter__reserved_until > booking_hourly_meter__billed_from AND booking_hourly_meter__hourly_price >= 0::numeric)`
- `booking_hourly_meter_check1`
  `CHECK (NOT kind = 'booking_hourly_meter'::text OR booking_hourly_meter__status::text = 'RUNNING'::text AND booking_hourly_meter__stopped_at IS NULL AND booking_hourly_meter__billed_minutes IS NULL AND booking_hourly_meter__amount IS NULL AND booking_hourly_meter__stopped_by IS NULL OR booking_hourly_meter__status::text = 'STOPPED'::text AND booking_hourly_meter__stopped_at IS NOT NULL AND booking_hourly_meter__billed_minutes IS NOT NULL AND booking_hourly_meter__billed_minutes >= 0 AND booking_hourly_meter__amount IS NOT NULL AND booking_hourly_meter__amount >= 0::numeric AND booking_hourly_meter__stopped_by IS NOT NULL)`
- `booking_hourly_meter_pkey`
  `UNIQUE (booking_hourly_meter__id)`
- `booking_hourly_meter_status_check`
  `CHECK (NOT kind = 'booking_hourly_meter'::text OR (booking_hourly_meter__status::text = ANY (ARRAY['RUNNING'::character varying::text, 'STOPPED'::character varying::text])))`
- `booking_id_branch_id_key`
  `UNIQUE (booking__id, booking__branch_id)`
- `booking_kind_not_null`
  `NOT NULL kind`
- `booking_pkey`
  `UNIQUE (booking__id)`
- `booking_refund_cutoff_minutes_check`
  `CHECK (NOT kind = 'booking'::text OR booking__refund_cutoff_minutes >= 0)`
- `booking_status_check`
  `CHECK (NOT kind = 'booking'::text OR (booking__status::text = ANY (ARRAY['DRAFT'::character varying::text, 'CONFIRMED'::character varying::text, 'IN_HOUSE'::character varying::text, 'COMPLETED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `ck_booking_combo_drink_quantity_range`
  `CHECK (NOT kind = 'booking'::text OR booking__combo_included_drink_quantity >= 0 AND booking__combo_included_drink_quantity <= 20)`
- `ck_booking_combo_food_quantity_range`
  `CHECK (NOT kind = 'booking'::text OR booking__combo_included_food_quantity >= 0 AND booking__combo_included_food_quantity <= 20)`
- `deposit_booking_id_key`
  `UNIQUE (deposit__booking_id)`
- `deposit_pkey`
  `UNIQUE (deposit__id)`
- `lab_excluded_bill`
  `CHECK (kind = 'bill'::text OR bill__id IS NULL AND bill__booking_id IS NULL AND bill__branch_id IS NULL AND bill__number IS NULL AND bill__status IS NULL AND bill__gross_amount IS NULL AND bill__discount_amount IS NULL AND bill__discount_reference IS NULL AND bill__discount_reason IS NULL AND bill__discount_by IS NULL AND bill__net_amount IS NULL AND bill__issued_at IS NULL AND bill__completed_at IS NULL AND bill__created_at IS NULL AND bill__checkout_at IS NULL AND bill__inspection_note IS NULL AND bill__issued_by IS NULL AND bill__planned_cash IS NULL AND bill__planned_cash_tendered IS NULL AND bill__checkout_rounding_adjustment IS NULL)`
- `lab_excluded_booking`
  `CHECK (kind = 'booking'::text OR booking__id IS NULL AND booking__branch_id IS NULL AND booking__code IS NULL AND booking__contact_name IS NULL AND booking__contact_phone IS NULL AND booking__channel IS NULL AND booking__planned_start IS NULL AND booking__planned_end IS NULL AND booking__actual_checkin IS NULL AND booking__actual_checkout IS NULL AND booking__status IS NULL AND booking__cancelled_at IS NULL AND booking__cancellation_reason IS NULL AND booking__refund_cutoff_minutes IS NULL AND booking__created_by IS NULL AND booking__note IS NULL AND booking__created_at IS NULL AND booking__guest_count IS NULL AND booking__combo_included_drink_quantity IS NULL AND booking__combo_included_food_quantity IS NULL AND booking__room_type_id IS NULL)`
- `lab_excluded_booking_hourly_meter`
  `CHECK (kind = 'booking_hourly_meter'::text OR booking_hourly_meter__id IS NULL AND booking_hourly_meter__booking_id IS NULL AND booking_hourly_meter__allocation_id IS NULL AND booking_hourly_meter__price_rule_id IS NULL AND booking_hourly_meter__started_at IS NULL AND booking_hourly_meter__billed_from IS NULL AND booking_hourly_meter__original_allocation_end IS NULL AND booking_hourly_meter__reserved_until IS NULL AND booking_hourly_meter__hourly_price IS NULL AND booking_hourly_meter__status IS NULL AND booking_hourly_meter__stopped_at IS NULL AND booking_hourly_meter__billed_minutes IS NULL AND booking_hourly_meter__amount IS NULL AND booking_hourly_meter__started_by IS NULL AND booking_hourly_meter__stopped_by IS NULL)`
- `lab_excluded_deposit`
  `CHECK (kind = 'deposit'::text OR deposit__id IS NULL AND deposit__booking_id IS NULL AND deposit__created_at IS NULL)`
- `lab_excluded_tax_invoice_request`
  `CHECK (kind = 'tax_invoice_request'::text OR tax_invoice_request__booking_id IS NULL AND tax_invoice_request__buyer_name IS NULL AND tax_invoice_request__tax_code IS NULL AND tax_invoice_request__buyer_address IS NULL AND tax_invoice_request__contact_email IS NULL AND tax_invoice_request__status IS NULL AND tax_invoice_request__note IS NULL AND tax_invoice_request__delivery_result IS NULL AND tax_invoice_request__version IS NULL AND tax_invoice_request__created_by IS NULL AND tax_invoice_request__updated_by IS NULL AND tax_invoice_request__created_at IS NULL AND tax_invoice_request__updated_at IS NULL)`
- `lab_kind_booking`
  `CHECK (kind = ANY (ARRAY['booking'::text, 'booking_hourly_meter'::text, 'deposit'::text, 'bill'::text, 'tax_invoice_request'::text]))`
- `lab_required_bill`
  `CHECK (NOT kind = 'bill'::text OR bill__id IS NOT NULL AND bill__booking_id IS NOT NULL AND bill__branch_id IS NOT NULL AND bill__number IS NOT NULL AND bill__status IS NOT NULL AND bill__gross_amount IS NOT NULL AND bill__discount_amount IS NOT NULL AND bill__net_amount IS NOT NULL AND bill__created_at IS NOT NULL AND bill__inspection_note IS NOT NULL AND bill__planned_cash IS NOT NULL AND bill__planned_cash_tendered IS NOT NULL AND bill__checkout_rounding_adjustment IS NOT NULL)`
- `lab_required_booking`
  `CHECK (NOT kind = 'booking'::text OR booking__id IS NOT NULL AND booking__branch_id IS NOT NULL AND booking__code IS NOT NULL AND booking__contact_name IS NOT NULL AND booking__channel IS NOT NULL AND booking__planned_start IS NOT NULL AND booking__planned_end IS NOT NULL AND booking__status IS NOT NULL AND booking__refund_cutoff_minutes IS NOT NULL AND booking__created_by IS NOT NULL AND booking__created_at IS NOT NULL AND booking__guest_count IS NOT NULL AND booking__combo_included_drink_quantity IS NOT NULL AND booking__combo_included_food_quantity IS NOT NULL)`
- `lab_required_booking_hourly_meter`
  `CHECK (NOT kind = 'booking_hourly_meter'::text OR booking_hourly_meter__id IS NOT NULL AND booking_hourly_meter__booking_id IS NOT NULL AND booking_hourly_meter__allocation_id IS NOT NULL AND booking_hourly_meter__price_rule_id IS NOT NULL AND booking_hourly_meter__started_at IS NOT NULL AND booking_hourly_meter__billed_from IS NOT NULL AND booking_hourly_meter__original_allocation_end IS NOT NULL AND booking_hourly_meter__reserved_until IS NOT NULL AND booking_hourly_meter__hourly_price IS NOT NULL AND booking_hourly_meter__status IS NOT NULL AND booking_hourly_meter__started_by IS NOT NULL)`
- `lab_required_deposit`
  `CHECK (NOT kind = 'deposit'::text OR deposit__id IS NOT NULL AND deposit__booking_id IS NOT NULL AND deposit__created_at IS NOT NULL)`
- `lab_required_tax_invoice_request`
  `CHECK (NOT kind = 'tax_invoice_request'::text OR tax_invoice_request__booking_id IS NOT NULL AND tax_invoice_request__buyer_name IS NOT NULL AND tax_invoice_request__status IS NOT NULL AND tax_invoice_request__note IS NOT NULL AND tax_invoice_request__delivery_result IS NOT NULL AND tax_invoice_request__version IS NOT NULL AND tax_invoice_request__created_by IS NOT NULL AND tax_invoice_request__updated_by IS NOT NULL AND tax_invoice_request__created_at IS NOT NULL AND tax_invoice_request__updated_at IS NOT NULL)`
- `tax_invoice_einvoice_object`
  `CHECK (tax_invoice_request__einvoice IS NULL OR kind = 'tax_invoice_request'::text AND jsonb_typeof(tax_invoice_request__einvoice) = 'object'::text)`
- `tax_invoice_request_pkey`
  `UNIQUE (tax_invoice_request__booking_id)`
- `tax_invoice_request_status_check`
  `CHECK (NOT kind = 'tax_invoice_request'::text OR (tax_invoice_request__status::text = ANY (ARRAY['REQUESTED'::character varying::text, 'PREPARING'::character varying::text, 'ISSUED'::character varying::text, 'DELIVERED'::character varying::text, 'DELIVERY_FAILED'::character varying::text])))`

## room_allocation

Room occupancy intervals and allocation history.

**Loại bản ghi** `room_allocation`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `room_allocation__id` | `uuid` |  |
| `room_allocation__branch_id` | `uuid` |  |
| `room_allocation__booking_id` | `uuid` |  |
| `room_allocation__room_id` | `uuid` |  |
| `room_allocation__starts_at` | `timestamp with time zone` |  |
| `room_allocation__ends_at` | `timestamp with time zone` |  |
| `room_allocation__actual_start` | `timestamp with time zone` |  |
| `room_allocation__actual_end` | `timestamp with time zone` |  |
| `room_allocation__state` | `character varying(20)` |  |
| `room_allocation__change_reason` | `text` |  |
| `room_allocation__change_cause` | `character varying(20)` |  |
| `room_allocation__created_by` | `uuid` |  |
| `room_allocation__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX room_allocation_id_booking_id_key ON gcmb_store.room_allocation USING btree (room_allocation__id, room_allocation__booking_id)`
- `CREATE UNIQUE INDEX room_allocation_pkey ON gcmb_store.room_allocation USING btree (room_allocation__id)`
- `CREATE UNIQUE INDEX uq_active_stay ON gcmb_store.room_allocation USING btree (room_allocation__booking_id) WHERE ((room_allocation__state)::text = 'OCCUPIED'::text)`

### Khóa ngoại đi ra

- `room_allocation_booking_id_branch_id_fkey`
  `FOREIGN KEY (room_allocation__booking_id, room_allocation__branch_id) REFERENCES gcmb_store.booking(booking__id, booking__branch_id)`
- `room_allocation_booking_id_fkey`
  `FOREIGN KEY (room_allocation__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `room_allocation_branch_id_fkey`
  `FOREIGN KEY (room_allocation__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `room_allocation_created_by_fkey`
  `FOREIGN KEY (room_allocation__created_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `room_allocation_room_id_branch_id_fkey`
  `FOREIGN KEY (room_allocation__room_id, room_allocation__branch_id) REFERENCES gcmb_store.room(room__id, room__branch_id)`
- `room_allocation_room_id_fkey`
  `FOREIGN KEY (room_allocation__room_id) REFERENCES gcmb_store.room(room__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `lab_excluded_room_allocation`
  `CHECK (kind = 'room_allocation'::text OR room_allocation__id IS NULL AND room_allocation__branch_id IS NULL AND room_allocation__booking_id IS NULL AND room_allocation__room_id IS NULL AND room_allocation__starts_at IS NULL AND room_allocation__ends_at IS NULL AND room_allocation__actual_start IS NULL AND room_allocation__actual_end IS NULL AND room_allocation__state IS NULL AND room_allocation__change_reason IS NULL AND room_allocation__change_cause IS NULL AND room_allocation__created_by IS NULL AND room_allocation__created_at IS NULL)`
- `lab_kind_room_allocation`
  `CHECK (kind = 'room_allocation'::text)`
- `lab_required_room_allocation`
  `CHECK (NOT kind = 'room_allocation'::text OR room_allocation__id IS NOT NULL AND room_allocation__branch_id IS NOT NULL AND room_allocation__booking_id IS NOT NULL AND room_allocation__room_id IS NOT NULL AND room_allocation__starts_at IS NOT NULL AND room_allocation__ends_at IS NOT NULL AND room_allocation__state IS NOT NULL AND room_allocation__created_by IS NOT NULL AND room_allocation__created_at IS NOT NULL)`
- `no_booking_parallel_rooms`
  `EXCLUDE USING gist (room_allocation__booking_id WITH =, tstzrange(room_allocation__starts_at, room_allocation__ends_at, '[)'::text) WITH &&) WHERE (kind = 'room_allocation'::text AND (room_allocation__state::text = ANY (ARRAY['RESERVED'::character varying::text, 'OCCUPIED'::character varying::text, 'FINISHED'::character varying::text]))) DEFERRABLE`
- `no_room_overlap`
  `EXCLUDE USING gist (room_allocation__room_id WITH =, tstzrange(room_allocation__starts_at, room_allocation__ends_at, '[)'::text) WITH &&) WHERE (kind = 'room_allocation'::text AND (room_allocation__state::text = ANY (ARRAY['RESERVED'::character varying::text, 'OCCUPIED'::character varying::text]))) DEFERRABLE`
- `room_allocation_change_cause_check`
  `CHECK (NOT kind = 'room_allocation'::text OR room_allocation__change_cause IS NULL OR (room_allocation__change_cause::text = ANY (ARRAY['CUSTOMER'::character varying::text, 'BRANCH_FAULT'::character varying::text])))`
- `room_allocation_check`
  `CHECK (NOT kind = 'room_allocation'::text OR room_allocation__ends_at > room_allocation__starts_at)`
- `room_allocation_check1`
  `CHECK (NOT kind = 'room_allocation'::text OR room_allocation__actual_end IS NULL OR room_allocation__actual_start IS NOT NULL AND room_allocation__actual_end >= room_allocation__actual_start)`
- `room_allocation_id_booking_id_key`
  `UNIQUE (room_allocation__id, room_allocation__booking_id)`
- `room_allocation_kind_not_null`
  `NOT NULL kind`
- `room_allocation_pkey`
  `UNIQUE (room_allocation__id)`
- `room_allocation_state_check`
  `CHECK (NOT kind = 'room_allocation'::text OR (room_allocation__state::text = ANY (ARRAY['RESERVED'::character varying::text, 'OCCUPIED'::character varying::text, 'FINISHED'::character varying::text, 'RELEASED'::character varying::text])))`

## sale_line

Room charges, F&B order items and finalized bill lines.

**Loại bản ghi** `bill_line`, `booking_charge`, `order_line`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `booking_charge__id` | `uuid` |  |
| `booking_charge__booking_id` | `uuid` |  |
| `booking_charge__allocation_id` | `uuid` |  |
| `booking_charge__price_rule_id` | `uuid` |  |
| `booking_charge__combo_id` | `uuid` |  |
| `booking_charge__kind` | `character varying(20)` |  |
| `booking_charge__description` | `character varying(200)` |  |
| `booking_charge__quantity` | `numeric(18,3)` |  |
| `booking_charge__unit_price` | `numeric(18,0)` |  |
| `booking_charge__amount` | `numeric(18,0)` |  |
| `booking_charge__pricing_snapshot` | `jsonb` |  |
| `booking_charge__status` | `character varying(20)` |  |
| `booking_charge__created_at` | `timestamp with time zone` |  |
| `order_line__id` | `uuid` |  |
| `order_line__order_id` | `uuid` |  |
| `order_line__branch_id` | `uuid` |  |
| `order_line__booking_id` | `uuid` |  |
| `order_line__menu_item_id` | `uuid` |  |
| `order_line__booking_combo_item_id` | `uuid` |  |
| `order_line__name_snapshot` | `character varying(200)` |  |
| `order_line__quantity` | `numeric(18,3)` |  |
| `order_line__unit_price` | `numeric(18,0)` |  |
| `order_line__created_at` | `timestamp with time zone` |  |
| `bill_line__id` | `uuid` |  |
| `bill_line__bill_id` | `uuid` |  |
| `bill_line__booking_charge_id` | `uuid` |  |
| `bill_line__order_line_id` | `uuid` |  |
| `bill_line__description` | `character varying(200)` |  |
| `bill_line__quantity` | `numeric(18,3)` |  |
| `bill_line__unit_price` | `numeric(18,0)` |  |
| `bill_line__amount` | `numeric(18,0)` |  |
| `bill_line__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX bill_line_booking_charge_id_key ON gcmb_store.sale_line USING btree (bill_line__booking_charge_id)`
- `CREATE UNIQUE INDEX bill_line_order_line_id_key ON gcmb_store.sale_line USING btree (bill_line__order_line_id)`
- `CREATE UNIQUE INDEX bill_line_pkey ON gcmb_store.sale_line USING btree (bill_line__id)`
- `CREATE UNIQUE INDEX booking_charge_pkey ON gcmb_store.sale_line USING btree (booking_charge__id)`
- `CREATE UNIQUE INDEX order_line_pkey ON gcmb_store.sale_line USING btree (order_line__id)`

### Khóa ngoại đi ra

- `bill_line_bill_id_fkey`
  `FOREIGN KEY (bill_line__bill_id) REFERENCES gcmb_store.booking(bill__id) ON DELETE RESTRICT`
- `bill_line_booking_charge_id_fkey`
  `FOREIGN KEY (bill_line__booking_charge_id) REFERENCES gcmb_store.sale_line(booking_charge__id) ON DELETE RESTRICT`
- `bill_line_order_line_id_fkey`
  `FOREIGN KEY (bill_line__order_line_id) REFERENCES gcmb_store.sale_line(order_line__id) ON DELETE RESTRICT`
- `booking_charge_allocation_id_booking_id_fkey`
  `FOREIGN KEY (booking_charge__allocation_id, booking_charge__booking_id) REFERENCES gcmb_store.room_allocation(room_allocation__id, room_allocation__booking_id)`
- `booking_charge_allocation_id_fkey`
  `FOREIGN KEY (booking_charge__allocation_id) REFERENCES gcmb_store.room_allocation(room_allocation__id) ON DELETE RESTRICT`
- `booking_charge_booking_id_fkey`
  `FOREIGN KEY (booking_charge__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `booking_charge_combo_id_fkey`
  `FOREIGN KEY (booking_charge__combo_id) REFERENCES gcmb_store.price_offer(combo__id) ON DELETE RESTRICT`
- `booking_charge_price_rule_id_fkey`
  `FOREIGN KEY (booking_charge__price_rule_id) REFERENCES gcmb_store.price_offer(price_rule__id) ON DELETE RESTRICT`
- `order_line_booking_combo_item_id_booking_id_fkey`
  `FOREIGN KEY (order_line__booking_combo_item_id, order_line__booking_id) REFERENCES gcmb_store.offer_item(booking_combo_item__id, booking_combo_item__booking_id)`
- `order_line_booking_combo_item_id_fkey`
  `FOREIGN KEY (order_line__booking_combo_item_id) REFERENCES gcmb_store.offer_item(booking_combo_item__id) ON DELETE RESTRICT`
- `order_line_booking_id_fkey`
  `FOREIGN KEY (order_line__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `order_line_branch_id_fkey`
  `FOREIGN KEY (order_line__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `order_line_menu_item_id_branch_id_fkey`
  `FOREIGN KEY (order_line__menu_item_id, order_line__branch_id) REFERENCES gcmb_store.product(menu_item__id, menu_item__branch_id)`
- `order_line_menu_item_id_fkey`
  `FOREIGN KEY (order_line__menu_item_id) REFERENCES gcmb_store.product(menu_item__id) ON DELETE RESTRICT`
- `order_line_order_id_booking_id_fkey`
  `FOREIGN KEY (order_line__order_id, order_line__booking_id) REFERENCES gcmb_store.fb_order(fb_order__id, fb_order__booking_id)`
- `order_line_order_id_branch_id_fkey`
  `FOREIGN KEY (order_line__order_id, order_line__branch_id) REFERENCES gcmb_store.fb_order(fb_order__id, fb_order__branch_id)`
- `order_line_order_id_fkey`
  `FOREIGN KEY (order_line__order_id) REFERENCES gcmb_store.fb_order(fb_order__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `bill_line_booking_charge_id_key`
  `UNIQUE (bill_line__booking_charge_id)`
- `bill_line_check`
  `CHECK (NOT kind = 'bill_line'::text OR bill_line__quantity > 0::numeric AND bill_line__unit_price >= 0::numeric AND bill_line__amount >= 0::numeric)`
- `bill_line_check1`
  `CHECK (NOT kind = 'bill_line'::text OR num_nonnulls(bill_line__booking_charge_id, bill_line__order_line_id) = 1)`
- `bill_line_order_line_id_key`
  `UNIQUE (bill_line__order_line_id)`
- `bill_line_pkey`
  `UNIQUE (bill_line__id)`
- `booking_charge_check`
  `CHECK (NOT kind = 'booking_charge'::text OR booking_charge__quantity > 0::numeric AND booking_charge__unit_price >= 0::numeric AND booking_charge__amount >= 0::numeric)`
- `booking_charge_pkey`
  `UNIQUE (booking_charge__id)`
- `booking_charge_status_check`
  `CHECK (NOT kind = 'booking_charge'::text OR (booking_charge__status::text = ANY (ARRAY['ACTIVE'::character varying::text, 'SUPERSEDED'::character varying::text])))`
- `lab_excluded_bill_line`
  `CHECK (kind = 'bill_line'::text OR bill_line__id IS NULL AND bill_line__bill_id IS NULL AND bill_line__booking_charge_id IS NULL AND bill_line__order_line_id IS NULL AND bill_line__description IS NULL AND bill_line__quantity IS NULL AND bill_line__unit_price IS NULL AND bill_line__amount IS NULL AND bill_line__created_at IS NULL)`
- `lab_excluded_booking_charge`
  `CHECK (kind = 'booking_charge'::text OR booking_charge__id IS NULL AND booking_charge__booking_id IS NULL AND booking_charge__allocation_id IS NULL AND booking_charge__price_rule_id IS NULL AND booking_charge__combo_id IS NULL AND booking_charge__kind IS NULL AND booking_charge__description IS NULL AND booking_charge__quantity IS NULL AND booking_charge__unit_price IS NULL AND booking_charge__amount IS NULL AND booking_charge__pricing_snapshot IS NULL AND booking_charge__status IS NULL AND booking_charge__created_at IS NULL)`
- `lab_excluded_order_line`
  `CHECK (kind = 'order_line'::text OR order_line__id IS NULL AND order_line__order_id IS NULL AND order_line__branch_id IS NULL AND order_line__booking_id IS NULL AND order_line__menu_item_id IS NULL AND order_line__booking_combo_item_id IS NULL AND order_line__name_snapshot IS NULL AND order_line__quantity IS NULL AND order_line__unit_price IS NULL AND order_line__created_at IS NULL)`
- `lab_kind_sale_line`
  `CHECK (kind = ANY (ARRAY['booking_charge'::text, 'order_line'::text, 'bill_line'::text]))`
- `lab_required_bill_line`
  `CHECK (NOT kind = 'bill_line'::text OR bill_line__id IS NOT NULL AND bill_line__bill_id IS NOT NULL AND bill_line__description IS NOT NULL AND bill_line__quantity IS NOT NULL AND bill_line__unit_price IS NOT NULL AND bill_line__amount IS NOT NULL AND bill_line__created_at IS NOT NULL)`
- `lab_required_booking_charge`
  `CHECK (NOT kind = 'booking_charge'::text OR booking_charge__id IS NOT NULL AND booking_charge__booking_id IS NOT NULL AND booking_charge__kind IS NOT NULL AND booking_charge__description IS NOT NULL AND booking_charge__quantity IS NOT NULL AND booking_charge__unit_price IS NOT NULL AND booking_charge__amount IS NOT NULL AND booking_charge__pricing_snapshot IS NOT NULL AND booking_charge__status IS NOT NULL AND booking_charge__created_at IS NOT NULL)`
- `lab_required_order_line`
  `CHECK (NOT kind = 'order_line'::text OR order_line__id IS NOT NULL AND order_line__order_id IS NOT NULL AND order_line__branch_id IS NOT NULL AND order_line__booking_id IS NOT NULL AND order_line__menu_item_id IS NOT NULL AND order_line__name_snapshot IS NOT NULL AND order_line__quantity IS NOT NULL AND order_line__unit_price IS NOT NULL AND order_line__created_at IS NOT NULL)`
- `order_line_check`
  `CHECK (NOT kind = 'order_line'::text OR order_line__quantity > 0::numeric AND order_line__unit_price >= 0::numeric)`
- `order_line_check1`
  `CHECK (NOT kind = 'order_line'::text OR order_line__booking_combo_item_id IS NULL OR order_line__unit_price = 0::numeric)`
- `order_line_pkey`
  `UNIQUE (order_line__id)`
- `sale_line_kind_not_null`
  `NOT NULL kind`

## customer_money_record

Payment requests, payments, deposit movements, refunds and cash reclassification.

**Loại bản ghi** `checkout_cash_reclassification`, `deposit_entry`, `payment`, `payment_request`, `refund_request`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `payment_request__id` | `uuid` |  |
| `payment_request__branch_id` | `uuid` |  |
| `payment_request__booking_id` | `uuid` |  |
| `payment_request__bill_id` | `uuid` |  |
| `payment_request__account_id` | `uuid` |  |
| `payment_request__purpose` | `character varying(20)` |  |
| `payment_request__reference_code` | `character varying(80)` |  |
| `payment_request__expected_amount` | `numeric(18,0)` |  |
| `payment_request__expires_at` | `timestamp with time zone` |  |
| `payment_request__status` | `character varying(20)` |  |
| `payment_request__created_at` | `timestamp with time zone` |  |
| `payment__id` | `uuid` |  |
| `payment__branch_id` | `uuid` |  |
| `payment__booking_id` | `uuid` |  |
| `payment__bill_id` | `uuid` |  |
| `payment__purpose` | `character varying(20)` |  |
| `payment__method` | `character varying(20)` |  |
| `payment__amount` | `numeric(18,0)` |  |
| `payment__cash_tendered` | `numeric(18,0)` |  |
| `payment__cash_change` | `numeric(18,0)` |  |
| `payment__request_id` | `uuid` |  |
| `payment__bank_transaction_id` | `uuid` |  |
| `payment__received_at` | `timestamp with time zone` |  |
| `payment__received_by` | `uuid` |  |
| `payment__idempotency_key` | `character varying(100)` |  |
| `payment__created_at` | `timestamp with time zone` |  |
| `payment__receipt_reference` | `character varying(120)` |  |
| `checkout_cash_reclassification__payment_id` | `uuid` |  |
| `checkout_cash_reclassification__reason` | `text` |  |
| `checkout_cash_reclassification__created_at` | `timestamp with time zone` |  |
| `deposit_entry__id` | `uuid` |  |
| `deposit_entry__deposit_id` | `uuid` |  |
| `deposit_entry__kind` | `character varying(20)` |  |
| `deposit_entry__amount` | `numeric(18,0)` |  |
| `deposit_entry__payment_id` | `uuid` |  |
| `deposit_entry__bill_id` | `uuid` |  |
| `deposit_entry__refund_id` | `uuid` |  |
| `deposit_entry__actor_id` | `uuid` |  |
| `deposit_entry__reason` | `text` |  |
| `deposit_entry__idempotency_key` | `character varying(100)` |  |
| `deposit_entry__created_at` | `timestamp with time zone` |  |
| `refund_request__id` | `uuid` |  |
| `refund_request__branch_id` | `uuid` |  |
| `refund_request__booking_id` | `uuid` |  |
| `refund_request__deposit_id` | `uuid` |  |
| `refund_request__overpayment_transaction_id` | `uuid` |  |
| `refund_request__kind` | `character varying(20)` |  |
| `refund_request__amount` | `numeric(18,0)` |  |
| `refund_request__reason` | `text` |  |
| `refund_request__beneficiary_name` | `character varying(200)` |  |
| `refund_request__bank_name` | `character varying(200)` |  |
| `refund_request__bank_account` | `character varying(60)` |  |
| `refund_request__requested_by` | `uuid` |  |
| `refund_request__status` | `character varying(20)` |  |
| `refund_request__processed_by` | `uuid` |  |
| `refund_request__paid_at` | `timestamp with time zone` |  |
| `refund_request__external_reference` | `character varying(200)` |  |
| `refund_request__evidence_id` | `uuid` |  |
| `refund_request__created_at` | `timestamp with time zone` |  |
| `refund_request__checkout_bill_id` | `uuid` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX checkout_cash_reclassification_pkey ON gcmb_store.customer_money_record USING btree (checkout_cash_reclassification__payment_id)`
- `CREATE UNIQUE INDEX deposit_entry_idempotency_key_key ON gcmb_store.customer_money_record USING btree (deposit_entry__idempotency_key)`
- `CREATE UNIQUE INDEX deposit_entry_payment_id_key ON gcmb_store.customer_money_record USING btree (deposit_entry__payment_id)`
- `CREATE UNIQUE INDEX deposit_entry_pkey ON gcmb_store.customer_money_record USING btree (deposit_entry__id)`
- `CREATE UNIQUE INDEX deposit_entry_refund_id_key ON gcmb_store.customer_money_record USING btree (deposit_entry__refund_id)`
- `CREATE UNIQUE INDEX payment_bank_transaction_id_key ON gcmb_store.customer_money_record USING btree (payment__bank_transaction_id)`
- `CREATE UNIQUE INDEX payment_id_booking_id_key ON gcmb_store.customer_money_record USING btree (payment__id, payment__booking_id)`
- `CREATE UNIQUE INDEX payment_idempotency_key_key ON gcmb_store.customer_money_record USING btree (payment__idempotency_key)`
- `CREATE UNIQUE INDEX payment_pkey ON gcmb_store.customer_money_record USING btree (payment__id)`
- `CREATE UNIQUE INDEX payment_request_id_booking_id_key ON gcmb_store.customer_money_record USING btree (payment_request__id, payment_request__booking_id)`
- `CREATE UNIQUE INDEX payment_request_id_key ON gcmb_store.customer_money_record USING btree (payment__request_id)`
- `CREATE UNIQUE INDEX payment_request_pkey ON gcmb_store.customer_money_record USING btree (payment_request__id)`
- `CREATE UNIQUE INDEX payment_request_reference_code_key ON gcmb_store.customer_money_record USING btree (payment_request__reference_code)`
- `CREATE UNIQUE INDEX refund_request_checkout_bill_unique ON gcmb_store.customer_money_record USING btree (refund_request__checkout_bill_id)`
- `CREATE UNIQUE INDEX refund_request_pkey ON gcmb_store.customer_money_record USING btree (refund_request__id)`

### Khóa ngoại đi ra

- `checkout_cash_reclassification_payment_id_fkey`
  `FOREIGN KEY (checkout_cash_reclassification__payment_id) REFERENCES gcmb_store.customer_money_record(payment__id)`
- `deposit_entry_actor_id_fkey`
  `FOREIGN KEY (deposit_entry__actor_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `deposit_entry_bill_id_fkey`
  `FOREIGN KEY (deposit_entry__bill_id) REFERENCES gcmb_store.booking(bill__id) ON DELETE RESTRICT`
- `deposit_entry_deposit_id_fkey`
  `FOREIGN KEY (deposit_entry__deposit_id) REFERENCES gcmb_store.booking(deposit__id) ON DELETE RESTRICT`
- `deposit_entry_payment_id_fkey`
  `FOREIGN KEY (deposit_entry__payment_id) REFERENCES gcmb_store.customer_money_record(payment__id) ON DELETE RESTRICT`
- `deposit_entry_refund_id_fkey`
  `FOREIGN KEY (deposit_entry__refund_id) REFERENCES gcmb_store.customer_money_record(refund_request__id) ON DELETE RESTRICT`
- `payment_bank_transaction_id_fkey`
  `FOREIGN KEY (payment__bank_transaction_id) REFERENCES gcmb_store.bank_transaction(bank_transaction__id) ON DELETE RESTRICT`
- `payment_bill_id_booking_id_fkey`
  `FOREIGN KEY (payment__bill_id, payment__booking_id) REFERENCES gcmb_store.booking(bill__id, bill__booking_id)`
- `payment_bill_id_fkey`
  `FOREIGN KEY (payment__bill_id) REFERENCES gcmb_store.booking(bill__id) ON DELETE RESTRICT`
- `payment_booking_id_branch_id_fkey`
  `FOREIGN KEY (payment__booking_id, payment__branch_id) REFERENCES gcmb_store.booking(booking__id, booking__branch_id)`
- `payment_booking_id_fkey`
  `FOREIGN KEY (payment__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `payment_branch_id_fkey`
  `FOREIGN KEY (payment__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `payment_received_by_fkey`
  `FOREIGN KEY (payment__received_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `payment_request_account_id_fkey`
  `FOREIGN KEY (payment_request__account_id) REFERENCES gcmb_store.financial_account(financial_account__id) ON DELETE RESTRICT`
- `payment_request_bill_id_booking_id_fkey`
  `FOREIGN KEY (payment_request__bill_id, payment_request__booking_id) REFERENCES gcmb_store.booking(bill__id, bill__booking_id)`
- `payment_request_bill_id_fkey`
  `FOREIGN KEY (payment_request__bill_id) REFERENCES gcmb_store.booking(bill__id) ON DELETE RESTRICT`
- `payment_request_booking_id_branch_id_fkey`
  `FOREIGN KEY (payment_request__booking_id, payment_request__branch_id) REFERENCES gcmb_store.booking(booking__id, booking__branch_id)`
- `payment_request_booking_id_fkey`
  `FOREIGN KEY (payment_request__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `payment_request_branch_id_fkey`
  `FOREIGN KEY (payment_request__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `payment_request_id_booking_id_fkey`
  `FOREIGN KEY (payment__request_id, payment__booking_id) REFERENCES gcmb_store.customer_money_record(payment_request__id, payment_request__booking_id)`
- `payment_request_id_fkey`
  `FOREIGN KEY (payment__request_id) REFERENCES gcmb_store.customer_money_record(payment_request__id) ON DELETE RESTRICT`
- `refund_request_booking_id_branch_id_fkey`
  `FOREIGN KEY (refund_request__booking_id, refund_request__branch_id) REFERENCES gcmb_store.booking(booking__id, booking__branch_id)`
- `refund_request_booking_id_fkey`
  `FOREIGN KEY (refund_request__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `refund_request_branch_id_fkey`
  `FOREIGN KEY (refund_request__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `refund_request_checkout_bill_fk`
  `FOREIGN KEY (refund_request__checkout_bill_id, refund_request__booking_id) REFERENCES gcmb_store.booking(bill__id, bill__booking_id) ON DELETE RESTRICT`
- `refund_request_deposit_id_fkey`
  `FOREIGN KEY (refund_request__deposit_id) REFERENCES gcmb_store.booking(deposit__id) ON DELETE RESTRICT`
- `refund_request_evidence_id_fkey`
  `FOREIGN KEY (refund_request__evidence_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`
- `refund_request_overpayment_transaction_id_fkey`
  `FOREIGN KEY (refund_request__overpayment_transaction_id) REFERENCES gcmb_store.bank_transaction(bank_transaction__id) ON DELETE RESTRICT`
- `refund_request_processed_by_fkey`
  `FOREIGN KEY (refund_request__processed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `refund_request_requested_by_fkey`
  `FOREIGN KEY (refund_request__requested_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `checkout_cash_reclassification_pkey`
  `UNIQUE (checkout_cash_reclassification__payment_id)`
- `customer_money_record_kind_not_null`
  `NOT NULL kind`
- `deposit_entry_amount_check`
  `CHECK (NOT kind = 'deposit_entry'::text OR deposit_entry__amount > 0::numeric)`
- `deposit_entry_check`
  `CHECK (NOT kind = 'deposit_entry'::text OR deposit_entry__kind::text = 'RECEIVE'::text AND deposit_entry__payment_id IS NOT NULL AND deposit_entry__bill_id IS NULL AND deposit_entry__refund_id IS NULL OR deposit_entry__kind::text = 'APPLY'::text AND deposit_entry__payment_id IS NULL AND deposit_entry__bill_id IS NOT NULL AND deposit_entry__refund_id IS NULL OR deposit_entry__kind::text = 'REFUND'::text AND deposit_entry__payment_id IS NULL AND deposit_entry__bill_id IS NULL AND deposit_entry__refund_id IS NOT NULL OR deposit_entry__kind::text = 'FORFEIT'::text AND deposit_entry__payment_id IS NULL AND deposit_entry__bill_id IS NULL AND deposit_entry__refund_id IS NULL)`
- `deposit_entry_idempotency_key_key`
  `UNIQUE (deposit_entry__idempotency_key)`
- `deposit_entry_payment_id_key`
  `UNIQUE (deposit_entry__payment_id)`
- `deposit_entry_pkey`
  `UNIQUE (deposit_entry__id)`
- `deposit_entry_refund_id_key`
  `UNIQUE (deposit_entry__refund_id)`
- `lab_excluded_checkout_cash_reclassification`
  `CHECK (kind = 'checkout_cash_reclassification'::text OR checkout_cash_reclassification__payment_id IS NULL AND checkout_cash_reclassification__reason IS NULL AND checkout_cash_reclassification__created_at IS NULL)`
- `lab_excluded_deposit_entry`
  `CHECK (kind = 'deposit_entry'::text OR deposit_entry__id IS NULL AND deposit_entry__deposit_id IS NULL AND deposit_entry__kind IS NULL AND deposit_entry__amount IS NULL AND deposit_entry__payment_id IS NULL AND deposit_entry__bill_id IS NULL AND deposit_entry__refund_id IS NULL AND deposit_entry__actor_id IS NULL AND deposit_entry__reason IS NULL AND deposit_entry__idempotency_key IS NULL AND deposit_entry__created_at IS NULL)`
- `lab_excluded_payment`
  `CHECK (kind = 'payment'::text OR payment__id IS NULL AND payment__branch_id IS NULL AND payment__booking_id IS NULL AND payment__bill_id IS NULL AND payment__purpose IS NULL AND payment__method IS NULL AND payment__amount IS NULL AND payment__cash_tendered IS NULL AND payment__cash_change IS NULL AND payment__request_id IS NULL AND payment__bank_transaction_id IS NULL AND payment__received_at IS NULL AND payment__received_by IS NULL AND payment__idempotency_key IS NULL AND payment__created_at IS NULL AND payment__receipt_reference IS NULL)`
- `lab_excluded_payment_request`
  `CHECK (kind = 'payment_request'::text OR payment_request__id IS NULL AND payment_request__branch_id IS NULL AND payment_request__booking_id IS NULL AND payment_request__bill_id IS NULL AND payment_request__account_id IS NULL AND payment_request__purpose IS NULL AND payment_request__reference_code IS NULL AND payment_request__expected_amount IS NULL AND payment_request__expires_at IS NULL AND payment_request__status IS NULL AND payment_request__created_at IS NULL)`
- `lab_excluded_refund_request`
  `CHECK (kind = 'refund_request'::text OR refund_request__id IS NULL AND refund_request__branch_id IS NULL AND refund_request__booking_id IS NULL AND refund_request__deposit_id IS NULL AND refund_request__overpayment_transaction_id IS NULL AND refund_request__kind IS NULL AND refund_request__amount IS NULL AND refund_request__reason IS NULL AND refund_request__beneficiary_name IS NULL AND refund_request__bank_name IS NULL AND refund_request__bank_account IS NULL AND refund_request__requested_by IS NULL AND refund_request__status IS NULL AND refund_request__processed_by IS NULL AND refund_request__paid_at IS NULL AND refund_request__external_reference IS NULL AND refund_request__evidence_id IS NULL AND refund_request__created_at IS NULL AND refund_request__checkout_bill_id IS NULL)`
- `lab_kind_customer_money_record`
  `CHECK (kind = ANY (ARRAY['payment_request'::text, 'payment'::text, 'checkout_cash_reclassification'::text, 'deposit_entry'::text, 'refund_request'::text]))`
- `lab_required_checkout_cash_reclassification`
  `CHECK (NOT kind = 'checkout_cash_reclassification'::text OR checkout_cash_reclassification__payment_id IS NOT NULL AND checkout_cash_reclassification__reason IS NOT NULL AND checkout_cash_reclassification__created_at IS NOT NULL)`
- `lab_required_deposit_entry`
  `CHECK (NOT kind = 'deposit_entry'::text OR deposit_entry__id IS NOT NULL AND deposit_entry__deposit_id IS NOT NULL AND deposit_entry__kind IS NOT NULL AND deposit_entry__amount IS NOT NULL AND deposit_entry__reason IS NOT NULL AND deposit_entry__idempotency_key IS NOT NULL AND deposit_entry__created_at IS NOT NULL)`
- `lab_required_payment`
  `CHECK (NOT kind = 'payment'::text OR payment__id IS NOT NULL AND payment__branch_id IS NOT NULL AND payment__booking_id IS NOT NULL AND payment__purpose IS NOT NULL AND payment__method IS NOT NULL AND payment__amount IS NOT NULL AND payment__received_at IS NOT NULL AND payment__idempotency_key IS NOT NULL AND payment__created_at IS NOT NULL)`
- `lab_required_payment_request`
  `CHECK (NOT kind = 'payment_request'::text OR payment_request__id IS NOT NULL AND payment_request__branch_id IS NOT NULL AND payment_request__booking_id IS NOT NULL AND payment_request__account_id IS NOT NULL AND payment_request__purpose IS NOT NULL AND payment_request__reference_code IS NOT NULL AND payment_request__expected_amount IS NOT NULL AND payment_request__expires_at IS NOT NULL AND payment_request__status IS NOT NULL AND payment_request__created_at IS NOT NULL)`
- `lab_required_refund_request`
  `CHECK (NOT kind = 'refund_request'::text OR refund_request__id IS NOT NULL AND refund_request__branch_id IS NOT NULL AND refund_request__booking_id IS NOT NULL AND refund_request__kind IS NOT NULL AND refund_request__amount IS NOT NULL AND refund_request__reason IS NOT NULL AND refund_request__beneficiary_name IS NOT NULL AND refund_request__bank_name IS NOT NULL AND refund_request__bank_account IS NOT NULL AND refund_request__requested_by IS NOT NULL AND refund_request__status IS NOT NULL AND refund_request__created_at IS NOT NULL)`
- `payment_amount_check`
  `CHECK (NOT kind = 'payment'::text OR payment__amount > 0::numeric)`
- `payment_bank_transaction_id_key`
  `UNIQUE (payment__bank_transaction_id)`
- `payment_check`
  `CHECK (NOT kind = 'payment'::text OR payment__purpose::text = 'DEPOSIT'::text AND payment__bill_id IS NULL OR payment__purpose::text = 'BILL'::text AND payment__bill_id IS NOT NULL)`
- `payment_id_booking_id_key`
  `UNIQUE (payment__id, payment__booking_id)`
- `payment_idempotency_key_key`
  `UNIQUE (payment__idempotency_key)`
- `payment_method_fields_check`
  `CHECK (NOT kind = 'payment'::text OR payment__method::text = 'BANK_TRANSFER'::text AND payment__request_id IS NOT NULL AND payment__bank_transaction_id IS NOT NULL AND payment__cash_tendered IS NULL AND payment__cash_change IS NULL AND payment__receipt_reference IS NULL OR payment__method::text = 'CASH'::text AND payment__request_id IS NULL AND payment__bank_transaction_id IS NULL AND payment__cash_tendered IS NOT NULL AND payment__cash_change IS NOT NULL AND payment__cash_tendered >= payment__amount AND payment__cash_change = (payment__cash_tendered - payment__amount) OR (payment__method::text = ANY (ARRAY['MANUAL_TRANSFER'::character varying::text, 'CARD'::character varying::text, 'QR'::character varying::text])) AND payment__request_id IS NULL AND payment__bank_transaction_id IS NULL AND payment__cash_tendered IS NULL AND payment__cash_change IS NULL AND payment__received_by IS NOT NULL AND (payment__receipt_reference IS NULL OR NULLIF(btrim(payment__receipt_reference::text), ''::text) IS NOT NULL))`
- `payment_pkey`
  `UNIQUE (payment__id)`
- `payment_purpose_method_check`
  `CHECK (NOT kind = 'payment'::text OR payment__purpose::text = 'DEPOSIT'::text AND (payment__method::text = ANY (ARRAY['BANK_TRANSFER'::character varying::text, 'MANUAL_TRANSFER'::character varying::text, 'CASH'::character varying::text, 'CARD'::character varying::text, 'QR'::character varying::text])) OR payment__purpose::text = 'BILL'::text AND (payment__method::text = ANY (ARRAY['BANK_TRANSFER'::character varying::text, 'CASH'::character varying::text])))`
- `payment_request_check`
  `CHECK (NOT kind = 'payment_request'::text OR payment_request__expected_amount > 0::numeric AND payment_request__expires_at > payment_request__created_at)`
- `payment_request_check1`
  `CHECK (NOT kind = 'payment_request'::text OR payment_request__purpose::text = 'DEPOSIT'::text AND payment_request__bill_id IS NULL OR payment_request__purpose::text = 'BILL'::text AND payment_request__bill_id IS NOT NULL)`
- `payment_request_id_booking_id_key`
  `UNIQUE (payment_request__id, payment_request__booking_id)`
- `payment_request_id_key`
  `UNIQUE (payment__request_id)`
- `payment_request_pkey`
  `UNIQUE (payment_request__id)`
- `payment_request_reference_code_key`
  `UNIQUE (payment_request__reference_code)`
- `payment_request_status_check`
  `CHECK (NOT kind = 'payment_request'::text OR (payment_request__status::text = ANY (ARRAY['PENDING'::character varying::text, 'SETTLED'::character varying::text, 'EXPIRED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `refund_request_amount_check`
  `CHECK (NOT kind = 'refund_request'::text OR refund_request__amount > 0::numeric)`
- `refund_request_check`
  `CHECK (NOT kind = 'refund_request'::text OR refund_request__kind::text = 'DEPOSIT'::text AND refund_request__deposit_id IS NOT NULL AND refund_request__overpayment_transaction_id IS NULL OR refund_request__kind::text = 'OVERPAYMENT'::text AND refund_request__deposit_id IS NULL AND refund_request__overpayment_transaction_id IS NOT NULL)`
- `refund_request_check1`
  `CHECK (NOT kind = 'refund_request'::text OR refund_request__status::text <> 'PAID'::text OR refund_request__paid_at IS NOT NULL AND refund_request__processed_by IS NOT NULL)`
- `refund_request_checkout_bill_unique`
  `UNIQUE (refund_request__checkout_bill_id)`
- `refund_request_checkout_deposit_check`
  `CHECK (NOT kind = 'refund_request'::text OR refund_request__checkout_bill_id IS NULL OR refund_request__kind::text = 'DEPOSIT'::text)`
- `refund_request_pkey`
  `UNIQUE (refund_request__id)`
- `refund_request_status_check`
  `CHECK (NOT kind = 'refund_request'::text OR (refund_request__status::text = ANY (ARRAY['REQUESTED'::character varying::text, 'APPROVED'::character varying::text, 'PROCESSING'::character varying::text, 'PAID'::character varying::text, 'REJECTED'::character varying::text, 'FAILED'::character varying::text])))`

## recipient_event

Per-user reads and notifications for invoices, recurring expenses and cash closings.

**Loại bản ghi** `cash_closing_notification`, `finance_recurring_expense_notice`, `tax_invoice_read`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `tax_invoice_read__booking_id` | `uuid` |  |
| `tax_invoice_read__user_id` | `uuid` |  |
| `tax_invoice_read__read_at` | `timestamp with time zone` |  |
| `finance_recurring_expense_notice__id` | `uuid` |  |
| `finance_recurring_expense_notice__period_id` | `uuid` |  |
| `finance_recurring_expense_notice__recipient_id` | `uuid` |  |
| `finance_recurring_expense_notice__reminder_type` | `character varying(16)` |  |
| `finance_recurring_expense_notice__reminder_date` | `date` |  |
| `finance_recurring_expense_notice__message` | `character varying(500)` |  |
| `finance_recurring_expense_notice__created_at` | `timestamp with time zone` |  |
| `cash_closing_notification__id` | `uuid` |  |
| `cash_closing_notification__closing_id` | `uuid` |  |
| `cash_closing_notification__report_version` | `integer` |  |
| `cash_closing_notification__recipient_id` | `uuid` |  |
| `cash_closing_notification__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX cash_closing_notification_once ON gcmb_store.recipient_event USING btree (cash_closing_notification__closing_id, cash_closing_notification__report_version, cash_closing_notification__recipient_id)`
- `CREATE UNIQUE INDEX cash_closing_notification_pkey ON gcmb_store.recipient_event USING btree (cash_closing_notification__id)`
- `CREATE UNIQUE INDEX finance_recurring_expense_notice_pkey ON gcmb_store.recipient_event USING btree (finance_recurring_expense_notice__id)`
- `CREATE UNIQUE INDEX finance_recurring_expense_notice_unique ON gcmb_store.recipient_event USING btree (finance_recurring_expense_notice__period_id, finance_recurring_expense_notice__recipient_id, finance_recurring_expense_notice__reminder_type, finance_recurring_expense_notice__reminder_date)`
- `CREATE UNIQUE INDEX tax_invoice_read_pkey ON gcmb_store.recipient_event USING btree (tax_invoice_read__booking_id, tax_invoice_read__user_id)`

### Khóa ngoại đi ra

- `cash_closing_notification_closing_id_fkey`
  `FOREIGN KEY (cash_closing_notification__closing_id) REFERENCES gcmb_store.cash_closing_record(daily_cash_closing__id)`
- `cash_closing_notification_recipient_id_fkey`
  `FOREIGN KEY (cash_closing_notification__recipient_id) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_recurring_expense_notice_period_id_fkey`
  `FOREIGN KEY (finance_recurring_expense_notice__period_id) REFERENCES gcmb_store.expense_record(finance_recurring_expense_period__id)`
- `finance_recurring_expense_notice_recipient_id_fkey`
  `FOREIGN KEY (finance_recurring_expense_notice__recipient_id) REFERENCES gcmb_store.user_account(user_account__id)`
- `tax_invoice_read_booking_id_fkey`
  `FOREIGN KEY (tax_invoice_read__booking_id) REFERENCES gcmb_store.booking(tax_invoice_request__booking_id)`
- `tax_invoice_read_user_id_fkey`
  `FOREIGN KEY (tax_invoice_read__user_id) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `cash_closing_notification_once`
  `UNIQUE (cash_closing_notification__closing_id, cash_closing_notification__report_version, cash_closing_notification__recipient_id)`
- `cash_closing_notification_pkey`
  `UNIQUE (cash_closing_notification__id)`
- `finance_recurring_expense_notice_pkey`
  `UNIQUE (finance_recurring_expense_notice__id)`
- `finance_recurring_expense_notice_reminder_type_check`
  `CHECK (NOT kind = 'finance_recurring_expense_notice'::text OR (finance_recurring_expense_notice__reminder_type::text = ANY (ARRAY['BEFORE_DUE'::character varying::text, 'DUE'::character varying::text, 'OVERDUE'::character varying::text])))`
- `finance_recurring_expense_notice_unique`
  `UNIQUE (finance_recurring_expense_notice__period_id, finance_recurring_expense_notice__recipient_id, finance_recurring_expense_notice__reminder_type, finance_recurring_expense_notice__reminder_date)`
- `lab_excluded_cash_closing_notification`
  `CHECK (kind = 'cash_closing_notification'::text OR cash_closing_notification__id IS NULL AND cash_closing_notification__closing_id IS NULL AND cash_closing_notification__report_version IS NULL AND cash_closing_notification__recipient_id IS NULL AND cash_closing_notification__created_at IS NULL)`
- `lab_excluded_finance_recurring_expense_notice`
  `CHECK (kind = 'finance_recurring_expense_notice'::text OR finance_recurring_expense_notice__id IS NULL AND finance_recurring_expense_notice__period_id IS NULL AND finance_recurring_expense_notice__recipient_id IS NULL AND finance_recurring_expense_notice__reminder_type IS NULL AND finance_recurring_expense_notice__reminder_date IS NULL AND finance_recurring_expense_notice__message IS NULL AND finance_recurring_expense_notice__created_at IS NULL)`
- `lab_excluded_tax_invoice_read`
  `CHECK (kind = 'tax_invoice_read'::text OR tax_invoice_read__booking_id IS NULL AND tax_invoice_read__user_id IS NULL AND tax_invoice_read__read_at IS NULL)`
- `lab_kind_recipient_event`
  `CHECK (kind = ANY (ARRAY['tax_invoice_read'::text, 'finance_recurring_expense_notice'::text, 'cash_closing_notification'::text]))`
- `lab_required_cash_closing_notification`
  `CHECK (NOT kind = 'cash_closing_notification'::text OR cash_closing_notification__id IS NOT NULL AND cash_closing_notification__closing_id IS NOT NULL AND cash_closing_notification__report_version IS NOT NULL AND cash_closing_notification__recipient_id IS NOT NULL AND cash_closing_notification__created_at IS NOT NULL)`
- `lab_required_finance_recurring_expense_notice`
  `CHECK (NOT kind = 'finance_recurring_expense_notice'::text OR finance_recurring_expense_notice__id IS NOT NULL AND finance_recurring_expense_notice__period_id IS NOT NULL AND finance_recurring_expense_notice__recipient_id IS NOT NULL AND finance_recurring_expense_notice__reminder_type IS NOT NULL AND finance_recurring_expense_notice__reminder_date IS NOT NULL AND finance_recurring_expense_notice__message IS NOT NULL AND finance_recurring_expense_notice__created_at IS NOT NULL)`
- `lab_required_tax_invoice_read`
  `CHECK (NOT kind = 'tax_invoice_read'::text OR tax_invoice_read__booking_id IS NOT NULL AND tax_invoice_read__user_id IS NOT NULL AND tax_invoice_read__read_at IS NOT NULL)`
- `recipient_event_kind_not_null`
  `NOT NULL kind`
- `tax_invoice_read_pkey`
  `UNIQUE (tax_invoice_read__booking_id, tax_invoice_read__user_id)`

## product

Inventory items, stock balances and menu items.

**Loại bản ghi** `inventory_item`, `menu_item`, `stock_balance`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `inventory_item__id` | `uuid` |  |
| `inventory_item__branch_id` | `uuid` |  |
| `inventory_item__sku` | `character varying(60)` |  |
| `inventory_item__name` | `character varying(200)` |  |
| `inventory_item__unit_id` | `uuid` |  |
| `inventory_item__tracking_mode` | `character varying(20)` |  |
| `inventory_item__active` | `boolean` |  |
| `inventory_item__created_at` | `timestamp with time zone` |  |
| `inventory_item__category` | `character varying(100)` |  |
| `stock_balance__id` | `uuid` |  |
| `stock_balance__inventory_item_id` | `uuid` |  |
| `stock_balance__quantity` | `numeric(18,3)` |  |
| `stock_balance__minimum_quantity` | `numeric(18,3)` |  |
| `stock_balance__version` | `bigint` |  |
| `stock_balance__created_at` | `timestamp with time zone` |  |
| `menu_item__id` | `uuid` |  |
| `menu_item__branch_id` | `uuid` |  |
| `menu_item__code` | `character varying(60)` |  |
| `menu_item__name` | `character varying(200)` |  |
| `menu_item__category` | `character varying(200)` |  |
| `menu_item__kind` | `character varying(20)` |  |
| `menu_item__inventory_item_id` | `uuid` |  |
| `menu_item__sale_price` | `numeric(18,0)` |  |
| `menu_item__active` | `boolean` |  |
| `menu_item__created_at` | `timestamp with time zone` |  |
| `menu_item__deleted_at` | `timestamp with time zone` |  |
| `menu_item__deleted_by` | `uuid` |  |
| `menu_item__description` | `character varying(1000)` |  |
| `menu_item__image_object_key` | `character varying(100)` |  |
| `menu_item__image_original_name` | `character varying(200)` |  |
| `menu_item__image_mime_type` | `character varying(120)` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX inventory_item_branch_id_sku_key ON gcmb_store.product USING btree (inventory_item__branch_id, inventory_item__sku)`
- `CREATE UNIQUE INDEX inventory_item_id_branch_id_key ON gcmb_store.product USING btree (inventory_item__id, inventory_item__branch_id)`
- `CREATE UNIQUE INDEX inventory_item_pkey ON gcmb_store.product USING btree (inventory_item__id)`
- `CREATE UNIQUE INDEX menu_item_branch_id_code_key ON gcmb_store.product USING btree (menu_item__branch_id, menu_item__code)`
- `CREATE UNIQUE INDEX menu_item_id_branch_id_key ON gcmb_store.product USING btree (menu_item__id, menu_item__branch_id)`
- `CREATE UNIQUE INDEX menu_item_pkey ON gcmb_store.product USING btree (menu_item__id)`
- `CREATE UNIQUE INDEX stock_balance_inventory_item_id_key ON gcmb_store.product USING btree (stock_balance__inventory_item_id)`
- `CREATE UNIQUE INDEX stock_balance_pkey ON gcmb_store.product USING btree (stock_balance__id)`

### Khóa ngoại đi ra

- `fk_menu_item_deleted_by`
  `FOREIGN KEY (menu_item__deleted_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `inventory_item_branch_id_fkey`
  `FOREIGN KEY (inventory_item__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `inventory_item_unit_id_fkey`
  `FOREIGN KEY (inventory_item__unit_id) REFERENCES gcmb_store.catalog_entry(unit__id) ON DELETE RESTRICT`
- `menu_item_branch_id_fkey`
  `FOREIGN KEY (menu_item__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `menu_item_inventory_item_id_branch_id_fkey`
  `FOREIGN KEY (menu_item__inventory_item_id, menu_item__branch_id) REFERENCES gcmb_store.product(inventory_item__id, inventory_item__branch_id)`
- `menu_item_inventory_item_id_fkey`
  `FOREIGN KEY (menu_item__inventory_item_id) REFERENCES gcmb_store.product(inventory_item__id) ON DELETE RESTRICT`
- `stock_balance_inventory_item_id_fkey`
  `FOREIGN KEY (stock_balance__inventory_item_id) REFERENCES gcmb_store.product(inventory_item__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `ck_menu_item_deleted_actor`
  `CHECK (NOT kind = 'menu_item'::text OR (menu_item__deleted_at IS NULL) = (menu_item__deleted_by IS NULL))`
- `ck_menu_item_deleted_inactive`
  `CHECK (NOT kind = 'menu_item'::text OR menu_item__deleted_at IS NULL OR menu_item__active = false)`
- `ck_menu_item_image_metadata`
  `CHECK (NOT kind = 'menu_item'::text OR menu_item__image_object_key IS NULL AND menu_item__image_original_name IS NULL AND menu_item__image_mime_type IS NULL OR menu_item__image_object_key IS NOT NULL AND menu_item__image_original_name IS NOT NULL AND menu_item__image_mime_type IS NOT NULL)`
- `inventory_item_branch_id_sku_key`
  `UNIQUE (inventory_item__branch_id, inventory_item__sku)`
- `inventory_item_id_branch_id_key`
  `UNIQUE (inventory_item__id, inventory_item__branch_id)`
- `inventory_item_pkey`
  `UNIQUE (inventory_item__id)`
- `inventory_item_tracking_mode_check`
  `CHECK (NOT kind = 'inventory_item'::text OR (inventory_item__tracking_mode::text = ANY (ARRAY['AUTO_ON_SALE'::character varying::text, 'MANUAL'::character varying::text])))`
- `lab_excluded_inventory_item`
  `CHECK (kind = 'inventory_item'::text OR inventory_item__id IS NULL AND inventory_item__branch_id IS NULL AND inventory_item__sku IS NULL AND inventory_item__name IS NULL AND inventory_item__unit_id IS NULL AND inventory_item__tracking_mode IS NULL AND inventory_item__active IS NULL AND inventory_item__created_at IS NULL AND inventory_item__category IS NULL)`
- `lab_excluded_menu_item`
  `CHECK (kind = 'menu_item'::text OR menu_item__id IS NULL AND menu_item__branch_id IS NULL AND menu_item__code IS NULL AND menu_item__name IS NULL AND menu_item__category IS NULL AND menu_item__kind IS NULL AND menu_item__inventory_item_id IS NULL AND menu_item__sale_price IS NULL AND menu_item__active IS NULL AND menu_item__created_at IS NULL AND menu_item__deleted_at IS NULL AND menu_item__deleted_by IS NULL AND menu_item__description IS NULL AND menu_item__image_object_key IS NULL AND menu_item__image_original_name IS NULL AND menu_item__image_mime_type IS NULL)`
- `lab_excluded_stock_balance`
  `CHECK (kind = 'stock_balance'::text OR stock_balance__id IS NULL AND stock_balance__inventory_item_id IS NULL AND stock_balance__quantity IS NULL AND stock_balance__minimum_quantity IS NULL AND stock_balance__version IS NULL AND stock_balance__created_at IS NULL)`
- `lab_kind_product`
  `CHECK (kind = ANY (ARRAY['inventory_item'::text, 'stock_balance'::text, 'menu_item'::text]))`
- `lab_required_inventory_item`
  `CHECK (NOT kind = 'inventory_item'::text OR inventory_item__id IS NOT NULL AND inventory_item__branch_id IS NOT NULL AND inventory_item__sku IS NOT NULL AND inventory_item__name IS NOT NULL AND inventory_item__unit_id IS NOT NULL AND inventory_item__tracking_mode IS NOT NULL AND inventory_item__active IS NOT NULL AND inventory_item__created_at IS NOT NULL AND inventory_item__category IS NOT NULL)`
- `lab_required_menu_item`
  `CHECK (NOT kind = 'menu_item'::text OR menu_item__id IS NOT NULL AND menu_item__branch_id IS NOT NULL AND menu_item__code IS NOT NULL AND menu_item__name IS NOT NULL AND menu_item__category IS NOT NULL AND menu_item__kind IS NOT NULL AND menu_item__sale_price IS NOT NULL AND menu_item__active IS NOT NULL AND menu_item__created_at IS NOT NULL)`
- `lab_required_stock_balance`
  `CHECK (NOT kind = 'stock_balance'::text OR stock_balance__id IS NOT NULL AND stock_balance__inventory_item_id IS NOT NULL AND stock_balance__quantity IS NOT NULL AND stock_balance__minimum_quantity IS NOT NULL AND stock_balance__version IS NOT NULL AND stock_balance__created_at IS NOT NULL)`
- `menu_item_branch_id_code_key`
  `UNIQUE (menu_item__branch_id, menu_item__code)`
- `menu_item_check`
  `CHECK (NOT kind = 'menu_item'::text OR (menu_item__kind::text = 'PACKAGED'::text) = (menu_item__inventory_item_id IS NOT NULL))`
- `menu_item_id_branch_id_key`
  `UNIQUE (menu_item__id, menu_item__branch_id)`
- `menu_item_kind_check`
  `CHECK (NOT kind = 'menu_item'::text OR (menu_item__kind::text = ANY (ARRAY['PACKAGED'::character varying::text, 'PREPARED'::character varying::text, 'SERVICE'::character varying::text])))`
- `menu_item_pkey`
  `UNIQUE (menu_item__id)`
- `menu_item_sale_price_check`
  `CHECK (NOT kind = 'menu_item'::text OR menu_item__sale_price >= 0::numeric)`
- `product_kind_not_null`
  `NOT NULL kind`
- `stock_balance_check`
  `CHECK (NOT kind = 'stock_balance'::text OR stock_balance__quantity >= 0::numeric AND stock_balance__minimum_quantity >= 0::numeric AND stock_balance__version >= 0)`
- `stock_balance_inventory_item_id_key`
  `UNIQUE (stock_balance__inventory_item_id)`
- `stock_balance_pkey`
  `UNIQUE (stock_balance__id)`

## fb_order

Room-linked orders and assigned serving employees.

**Loại bản ghi** `fb_order`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `fb_order__id` | `uuid` |  |
| `fb_order__branch_id` | `uuid` |  |
| `fb_order__booking_id` | `uuid` |  |
| `fb_order__allocation_id` | `uuid` |  |
| `fb_order__channel` | `character varying(20)` |  |
| `fb_order__created_by` | `uuid` |  |
| `fb_order__qr_session_id` | `uuid` |  |
| `fb_order__status` | `character varying(20)` |  |
| `fb_order__accepted_by` | `uuid` |  |
| `fb_order__accepted_at` | `timestamp with time zone` |  |
| `fb_order__served_at` | `timestamp with time zone` |  |
| `fb_order__idempotency_key` | `character varying(100)` |  |
| `fb_order__created_at` | `timestamp with time zone` |  |
| `fb_order__assigned_employee_id` | `uuid` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX fb_order_id_booking_id_key ON gcmb_store.fb_order USING btree (fb_order__id, fb_order__booking_id)`
- `CREATE UNIQUE INDEX fb_order_id_branch_id_key ON gcmb_store.fb_order USING btree (fb_order__id, fb_order__branch_id)`
- `CREATE UNIQUE INDEX fb_order_idempotency_key_key ON gcmb_store.fb_order USING btree (fb_order__idempotency_key)`
- `CREATE UNIQUE INDEX fb_order_pkey ON gcmb_store.fb_order USING btree (fb_order__id)`

### Khóa ngoại đi ra

- `fb_order_accepted_by_fkey`
  `FOREIGN KEY (fb_order__accepted_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `fb_order_allocation_id_booking_id_fkey`
  `FOREIGN KEY (fb_order__allocation_id, fb_order__booking_id) REFERENCES gcmb_store.room_allocation(room_allocation__id, room_allocation__booking_id)`
- `fb_order_allocation_id_fkey`
  `FOREIGN KEY (fb_order__allocation_id) REFERENCES gcmb_store.room_allocation(room_allocation__id) ON DELETE RESTRICT`
- `fb_order_booking_id_branch_id_fkey`
  `FOREIGN KEY (fb_order__booking_id, fb_order__branch_id) REFERENCES gcmb_store.booking(booking__id, booking__branch_id)`
- `fb_order_booking_id_fkey`
  `FOREIGN KEY (fb_order__booking_id) REFERENCES gcmb_store.booking(booking__id) ON DELETE RESTRICT`
- `fb_order_branch_id_fkey`
  `FOREIGN KEY (fb_order__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `fb_order_created_by_fkey`
  `FOREIGN KEY (fb_order__created_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `fb_order_qr_session_id_fkey`
  `FOREIGN KEY (fb_order__qr_session_id) REFERENCES gcmb_store.security_record(room_qr_session__id) ON DELETE RESTRICT`
- `fk_fb_order_assigned_employee`
  `FOREIGN KEY (fb_order__assigned_employee_id) REFERENCES gcmb_store.employee(employee__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `fb_order_check`
  `CHECK (NOT kind = 'fb_order'::text OR fb_order__channel::text = 'STAFF'::text AND fb_order__created_by IS NOT NULL AND fb_order__qr_session_id IS NULL OR fb_order__channel::text = 'ROOM_QR'::text AND fb_order__qr_session_id IS NOT NULL AND fb_order__created_by IS NULL)`
- `fb_order_id_booking_id_key`
  `UNIQUE (fb_order__id, fb_order__booking_id)`
- `fb_order_id_branch_id_key`
  `UNIQUE (fb_order__id, fb_order__branch_id)`
- `fb_order_idempotency_key_key`
  `UNIQUE (fb_order__idempotency_key)`
- `fb_order_kind_not_null`
  `NOT NULL kind`
- `fb_order_pkey`
  `UNIQUE (fb_order__id)`
- `fb_order_status_check`
  `CHECK (NOT kind = 'fb_order'::text OR (fb_order__status::text = ANY (ARRAY['PENDING'::character varying::text, 'ACCEPTED'::character varying::text, 'SERVED'::character varying::text, 'REJECTED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `lab_excluded_fb_order`
  `CHECK (kind = 'fb_order'::text OR fb_order__id IS NULL AND fb_order__branch_id IS NULL AND fb_order__booking_id IS NULL AND fb_order__allocation_id IS NULL AND fb_order__channel IS NULL AND fb_order__created_by IS NULL AND fb_order__qr_session_id IS NULL AND fb_order__status IS NULL AND fb_order__accepted_by IS NULL AND fb_order__accepted_at IS NULL AND fb_order__served_at IS NULL AND fb_order__idempotency_key IS NULL AND fb_order__created_at IS NULL AND fb_order__assigned_employee_id IS NULL)`
- `lab_kind_fb_order`
  `CHECK (kind = 'fb_order'::text)`
- `lab_required_fb_order`
  `CHECK (NOT kind = 'fb_order'::text OR fb_order__id IS NOT NULL AND fb_order__branch_id IS NOT NULL AND fb_order__booking_id IS NOT NULL AND fb_order__allocation_id IS NOT NULL AND fb_order__channel IS NOT NULL AND fb_order__status IS NOT NULL AND fb_order__idempotency_key IS NOT NULL AND fb_order__created_at IS NOT NULL)`

## stock_document

Stock receipt headers and lines.

**Loại bản ghi** `stock_receipt`, `stock_receipt_line`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `stock_receipt__id` | `uuid` |  |
| `stock_receipt__branch_id` | `uuid` |  |
| `stock_receipt__code` | `character varying(60)` |  |
| `stock_receipt__supplier_name` | `character varying(200)` |  |
| `stock_receipt__supplier_invoice` | `character varying(200)` |  |
| `stock_receipt__expense_id` | `uuid` |  |
| `stock_receipt__received_at` | `timestamp with time zone` |  |
| `stock_receipt__status` | `character varying(20)` |  |
| `stock_receipt__posted_by` | `uuid` |  |
| `stock_receipt__posted_at` | `timestamp with time zone` |  |
| `stock_receipt__created_at` | `timestamp with time zone` |  |
| `stock_receipt__evidence_object_key` | `character varying(255)` |  |
| `stock_receipt__evidence_original_name` | `character varying(200)` |  |
| `stock_receipt__evidence_mime_type` | `character varying(100)` |  |
| `stock_receipt__receipt_name` | `character varying(200)` |  |
| `stock_receipt_line__id` | `uuid` |  |
| `stock_receipt_line__receipt_id` | `uuid` |  |
| `stock_receipt_line__branch_id` | `uuid` |  |
| `stock_receipt_line__inventory_item_id` | `uuid` |  |
| `stock_receipt_line__quantity` | `numeric(18,3)` |  |
| `stock_receipt_line__unit_cost` | `numeric(18,0)` |  |
| `stock_receipt_line__created_at` | `timestamp with time zone` |  |
| `stock_receipt_line__expiry_date` | `date` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX stock_receipt_code_key ON gcmb_store.stock_document USING btree (stock_receipt__code)`
- `CREATE UNIQUE INDEX stock_receipt_id_branch_id_key ON gcmb_store.stock_document USING btree (stock_receipt__id, stock_receipt__branch_id)`
- `CREATE UNIQUE INDEX stock_receipt_line_pkey ON gcmb_store.stock_document USING btree (stock_receipt_line__id)`
- `CREATE UNIQUE INDEX stock_receipt_pkey ON gcmb_store.stock_document USING btree (stock_receipt__id)`

### Khóa ngoại đi ra

- `stock_receipt_branch_id_fkey`
  `FOREIGN KEY (stock_receipt__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `stock_receipt_expense_id_fkey`
  `FOREIGN KEY (stock_receipt__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `stock_receipt_line_branch_id_fkey`
  `FOREIGN KEY (stock_receipt_line__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `stock_receipt_line_inventory_item_id_branch_id_fkey`
  `FOREIGN KEY (stock_receipt_line__inventory_item_id, stock_receipt_line__branch_id) REFERENCES gcmb_store.product(inventory_item__id, inventory_item__branch_id)`
- `stock_receipt_line_inventory_item_id_fkey`
  `FOREIGN KEY (stock_receipt_line__inventory_item_id) REFERENCES gcmb_store.product(inventory_item__id) ON DELETE RESTRICT`
- `stock_receipt_line_receipt_id_branch_id_fkey`
  `FOREIGN KEY (stock_receipt_line__receipt_id, stock_receipt_line__branch_id) REFERENCES gcmb_store.stock_document(stock_receipt__id, stock_receipt__branch_id)`
- `stock_receipt_line_receipt_id_fkey`
  `FOREIGN KEY (stock_receipt_line__receipt_id) REFERENCES gcmb_store.stock_document(stock_receipt__id) ON DELETE RESTRICT`
- `stock_receipt_posted_by_fkey`
  `FOREIGN KEY (stock_receipt__posted_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `lab_excluded_stock_receipt`
  `CHECK (kind = 'stock_receipt'::text OR stock_receipt__id IS NULL AND stock_receipt__branch_id IS NULL AND stock_receipt__code IS NULL AND stock_receipt__supplier_name IS NULL AND stock_receipt__supplier_invoice IS NULL AND stock_receipt__expense_id IS NULL AND stock_receipt__received_at IS NULL AND stock_receipt__status IS NULL AND stock_receipt__posted_by IS NULL AND stock_receipt__posted_at IS NULL AND stock_receipt__created_at IS NULL AND stock_receipt__evidence_object_key IS NULL AND stock_receipt__evidence_original_name IS NULL AND stock_receipt__evidence_mime_type IS NULL AND stock_receipt__receipt_name IS NULL)`
- `lab_excluded_stock_receipt_line`
  `CHECK (kind = 'stock_receipt_line'::text OR stock_receipt_line__id IS NULL AND stock_receipt_line__receipt_id IS NULL AND stock_receipt_line__branch_id IS NULL AND stock_receipt_line__inventory_item_id IS NULL AND stock_receipt_line__quantity IS NULL AND stock_receipt_line__unit_cost IS NULL AND stock_receipt_line__created_at IS NULL AND stock_receipt_line__expiry_date IS NULL)`
- `lab_kind_stock_document`
  `CHECK (kind = ANY (ARRAY['stock_receipt'::text, 'stock_receipt_line'::text]))`
- `lab_required_stock_receipt`
  `CHECK (NOT kind = 'stock_receipt'::text OR stock_receipt__id IS NOT NULL AND stock_receipt__branch_id IS NOT NULL AND stock_receipt__code IS NOT NULL AND stock_receipt__supplier_name IS NOT NULL AND stock_receipt__received_at IS NOT NULL AND stock_receipt__status IS NOT NULL AND stock_receipt__created_at IS NOT NULL AND stock_receipt__receipt_name IS NOT NULL)`
- `lab_required_stock_receipt_line`
  `CHECK (NOT kind = 'stock_receipt_line'::text OR stock_receipt_line__id IS NOT NULL AND stock_receipt_line__receipt_id IS NOT NULL AND stock_receipt_line__branch_id IS NOT NULL AND stock_receipt_line__inventory_item_id IS NOT NULL AND stock_receipt_line__quantity IS NOT NULL AND stock_receipt_line__unit_cost IS NOT NULL AND stock_receipt_line__created_at IS NOT NULL)`
- `stock_document_kind_not_null`
  `NOT NULL kind`
- `stock_receipt_code_key`
  `UNIQUE (stock_receipt__code)`
- `stock_receipt_id_branch_id_key`
  `UNIQUE (stock_receipt__id, stock_receipt__branch_id)`
- `stock_receipt_line_check`
  `CHECK (NOT kind = 'stock_receipt_line'::text OR stock_receipt_line__quantity > 0::numeric AND stock_receipt_line__unit_cost >= 0::numeric)`
- `stock_receipt_line_pkey`
  `UNIQUE (stock_receipt_line__id)`
- `stock_receipt_pkey`
  `UNIQUE (stock_receipt__id)`
- `stock_receipt_status_check`
  `CHECK (NOT kind = 'stock_receipt'::text OR (stock_receipt__status::text = ANY (ARRAY['DRAFT'::character varying::text, 'POSTED'::character varying::text, 'CANCELLED'::character varying::text])))`

## stock_movement

Stock receipts, sales, returns and adjustments.

**Loại bản ghi** `stock_movement`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `stock_movement__id` | `uuid` |  |
| `stock_movement__inventory_item_id` | `uuid` |  |
| `stock_movement__kind` | `character varying(20)` |  |
| `stock_movement__quantity_delta` | `numeric(18,3)` |  |
| `stock_movement__quantity_before` | `numeric(18,3)` |  |
| `stock_movement__quantity_after` | `numeric(18,3)` |  |
| `stock_movement__unit_cost` | `numeric(18,0)` |  |
| `stock_movement__receipt_line_id` | `uuid` |  |
| `stock_movement__order_line_id` | `uuid` |  |
| `stock_movement__reverses_id` | `uuid` |  |
| `stock_movement__reason` | `text` |  |
| `stock_movement__actor_id` | `uuid` |  |
| `stock_movement__idempotency_key` | `character varying(100)` |  |
| `stock_movement__created_at` | `timestamp with time zone` |  |
| `stock_movement__evidence_object_key` | `character varying(255)` |  |
| `stock_movement__evidence_original_name` | `character varying(200)` |  |
| `stock_movement__evidence_mime_type` | `character varying(100)` |  |
| `stock_movement__occurred_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX stock_movement_idempotency_key_key ON gcmb_store.stock_movement USING btree (stock_movement__idempotency_key)`
- `CREATE UNIQUE INDEX stock_movement_pkey ON gcmb_store.stock_movement USING btree (stock_movement__id)`
- `CREATE UNIQUE INDEX uq_stock_receipt_post ON gcmb_store.stock_movement USING btree (stock_movement__receipt_line_id) WHERE ((stock_movement__kind)::text = 'RECEIPT'::text)`
- `CREATE UNIQUE INDEX uq_stock_sale_post ON gcmb_store.stock_movement USING btree (stock_movement__order_line_id) WHERE ((stock_movement__kind)::text = 'SALE'::text)`

### Khóa ngoại đi ra

- `stock_movement_actor_id_fkey`
  `FOREIGN KEY (stock_movement__actor_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `stock_movement_inventory_item_id_fkey`
  `FOREIGN KEY (stock_movement__inventory_item_id) REFERENCES gcmb_store.product(inventory_item__id) ON DELETE RESTRICT`
- `stock_movement_order_line_id_fkey`
  `FOREIGN KEY (stock_movement__order_line_id) REFERENCES gcmb_store.sale_line(order_line__id) ON DELETE RESTRICT`
- `stock_movement_receipt_line_id_fkey`
  `FOREIGN KEY (stock_movement__receipt_line_id) REFERENCES gcmb_store.stock_document(stock_receipt_line__id) ON DELETE RESTRICT`
- `stock_movement_reverses_id_fkey`
  `FOREIGN KEY (stock_movement__reverses_id) REFERENCES gcmb_store.stock_movement(stock_movement__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `lab_excluded_stock_movement`
  `CHECK (kind = 'stock_movement'::text OR stock_movement__id IS NULL AND stock_movement__inventory_item_id IS NULL AND stock_movement__kind IS NULL AND stock_movement__quantity_delta IS NULL AND stock_movement__quantity_before IS NULL AND stock_movement__quantity_after IS NULL AND stock_movement__unit_cost IS NULL AND stock_movement__receipt_line_id IS NULL AND stock_movement__order_line_id IS NULL AND stock_movement__reverses_id IS NULL AND stock_movement__reason IS NULL AND stock_movement__actor_id IS NULL AND stock_movement__idempotency_key IS NULL AND stock_movement__created_at IS NULL AND stock_movement__evidence_object_key IS NULL AND stock_movement__evidence_original_name IS NULL AND stock_movement__evidence_mime_type IS NULL AND stock_movement__occurred_at IS NULL)`
- `lab_kind_stock_movement`
  `CHECK (kind = 'stock_movement'::text)`
- `lab_required_stock_movement`
  `CHECK (NOT kind = 'stock_movement'::text OR stock_movement__id IS NOT NULL AND stock_movement__inventory_item_id IS NOT NULL AND stock_movement__kind IS NOT NULL AND stock_movement__quantity_delta IS NOT NULL AND stock_movement__quantity_before IS NOT NULL AND stock_movement__quantity_after IS NOT NULL AND stock_movement__reason IS NOT NULL AND stock_movement__actor_id IS NOT NULL AND stock_movement__idempotency_key IS NOT NULL AND stock_movement__created_at IS NOT NULL)`
- `stock_movement_check`
  `CHECK (NOT kind = 'stock_movement'::text OR stock_movement__quantity_after = (stock_movement__quantity_before + stock_movement__quantity_delta) AND stock_movement__quantity_after >= 0::numeric AND stock_movement__quantity_before >= 0::numeric)`
- `stock_movement_check1`
  `CHECK (NOT kind = 'stock_movement'::text OR stock_movement__kind::text <> 'RECEIPT'::text OR stock_movement__receipt_line_id IS NOT NULL AND stock_movement__quantity_delta > 0::numeric)`
- `stock_movement_check2`
  `CHECK (NOT kind = 'stock_movement'::text OR stock_movement__kind::text <> 'SALE'::text OR stock_movement__order_line_id IS NOT NULL AND stock_movement__quantity_delta < 0::numeric)`
- `stock_movement_idempotency_key_key`
  `UNIQUE (stock_movement__idempotency_key)`
- `stock_movement_kind_check`
  `CHECK (NOT kind = 'stock_movement'::text OR (stock_movement__kind::text = ANY (ARRAY['OPENING'::character varying::text, 'RECEIPT'::character varying::text, 'SALE'::character varying::text, 'ADJUSTMENT'::character varying::text, 'RETURN'::character varying::text])))`
- `stock_movement_kind_not_null`
  `NOT NULL kind`
- `stock_movement_pkey`
  `UNIQUE (stock_movement__id)`
- `stock_movement_quantity_delta_check`
  `CHECK (NOT kind = 'stock_movement'::text OR stock_movement__quantity_delta <> 0::numeric)`

## asset

Individual assets, branch/location and condition.

**Loại bản ghi** `asset`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `asset__id` | `uuid` |  |
| `asset__code` | `character varying(120)` |  |
| `asset__category_id` | `uuid` |  |
| `asset__branch_id` | `uuid` |  |
| `asset__room_id` | `uuid` |  |
| `asset__location_note` | `character varying(200)` |  |
| `asset__name` | `character varying(200)` |  |
| `asset__serial_number` | `character varying(200)` |  |
| `asset__purchase_date` | `date` |  |
| `asset__purchase_value` | `numeric(18,0)` |  |
| `asset__expense_id` | `uuid` |  |
| `asset__status` | `character varying(20)` |  |
| `asset__created_at` | `timestamp with time zone` |  |
| `asset__active` | `boolean` |  |
| `asset__warranty_expiry` | `date` |  |
| `asset__image_attachment_id` | `uuid` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX asset_code_key ON gcmb_store.asset USING btree (asset__code)`
- `CREATE UNIQUE INDEX asset_pkey ON gcmb_store.asset USING btree (asset__id)`

### Khóa ngoại đi ra

- `asset_branch_id_fkey`
  `FOREIGN KEY (asset__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `asset_category_id_fkey`
  `FOREIGN KEY (asset__category_id) REFERENCES gcmb_store.catalog_entry(asset_category__id) ON DELETE RESTRICT`
- `asset_expense_id_fkey`
  `FOREIGN KEY (asset__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `asset_room_id_branch_id_fkey`
  `FOREIGN KEY (asset__room_id, asset__branch_id) REFERENCES gcmb_store.room(room__id, room__branch_id)`
- `asset_room_id_fkey`
  `FOREIGN KEY (asset__room_id) REFERENCES gcmb_store.room(room__id) ON DELETE RESTRICT`
- `fk_asset_image_attachment`
  `FOREIGN KEY (asset__image_attachment_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `asset_code_key`
  `UNIQUE (asset__code)`
- `asset_kind_not_null`
  `NOT NULL kind`
- `asset_pkey`
  `UNIQUE (asset__id)`
- `asset_purchase_value_check`
  `CHECK (NOT kind = 'asset'::text OR asset__purchase_value IS NULL OR asset__purchase_value >= 0::numeric)`
- `asset_status_check`
  `CHECK (NOT kind = 'asset'::text OR (asset__status::text = ANY (ARRAY['IN_USE'::character varying::text, 'BROKEN'::character varying::text, 'REPAIRING'::character varying::text, 'IN_TRANSIT'::character varying::text, 'RETIRED'::character varying::text])))`
- `ck_asset_warranty_expiry`
  `CHECK (NOT kind = 'asset'::text OR asset__warranty_expiry IS NULL OR asset__purchase_date IS NULL OR asset__warranty_expiry >= asset__purchase_date)`
- `lab_excluded_asset`
  `CHECK (kind = 'asset'::text OR asset__id IS NULL AND asset__code IS NULL AND asset__category_id IS NULL AND asset__branch_id IS NULL AND asset__room_id IS NULL AND asset__location_note IS NULL AND asset__name IS NULL AND asset__serial_number IS NULL AND asset__purchase_date IS NULL AND asset__purchase_value IS NULL AND asset__expense_id IS NULL AND asset__status IS NULL AND asset__created_at IS NULL AND asset__active IS NULL AND asset__warranty_expiry IS NULL AND asset__image_attachment_id IS NULL)`
- `lab_kind_asset`
  `CHECK (kind = 'asset'::text)`
- `lab_required_asset`
  `CHECK (NOT kind = 'asset'::text OR asset__id IS NOT NULL AND asset__code IS NOT NULL AND asset__category_id IS NOT NULL AND asset__branch_id IS NOT NULL AND asset__name IS NOT NULL AND asset__status IS NOT NULL AND asset__created_at IS NOT NULL AND asset__active IS NOT NULL)`

## asset_case

Equipment incidents, repairs and transfers.

**Loại bản ghi** `asset_incident`, `asset_repair`, `asset_transfer`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `asset_incident__id` | `uuid` |  |
| `asset_incident__asset_id` | `uuid` |  |
| `asset_incident__branch_id` | `uuid` |  |
| `asset_incident__reported_by` | `uuid` |  |
| `asset_incident__description` | `text` |  |
| `asset_incident__evidence_id` | `uuid` |  |
| `asset_incident__room_unusable` | `boolean` |  |
| `asset_incident__handling_plan` | `character varying(20)` |  |
| `asset_incident__assessed_by` | `uuid` |  |
| `asset_incident__assessed_at` | `timestamp with time zone` |  |
| `asset_incident__assessment_note` | `text` |  |
| `asset_incident__replacement_asset_id` | `uuid` |  |
| `asset_incident__status` | `character varying(20)` |  |
| `asset_incident__created_at` | `timestamp with time zone` |  |
| `asset_incident__severity` | `character varying(16)` |  |
| `asset_incident__priority` | `character varying(16)` |  |
| `asset_incident__expected_completion_on` | `date` |  |
| `asset_incident__proposed_solution` | `text` |  |
| `asset_incident__closed_by` | `uuid` |  |
| `asset_incident__closed_at` | `timestamp with time zone` |  |
| `asset_incident__service_provider` | `character varying(200)` |  |
| `asset_incident__replacement_details` | `text` |  |
| `asset_incident__estimated_cost` | `numeric(18,0)` |  |
| `asset_incident__affected_room_id` | `uuid` |  |
| `asset_repair__id` | `uuid` |  |
| `asset_repair__incident_id` | `uuid` |  |
| `asset_repair__vendor_name` | `character varying(200)` |  |
| `asset_repair__planned_cost` | `numeric(18,0)` |  |
| `asset_repair__actual_cost` | `numeric(18,0)` |  |
| `asset_repair__started_at` | `timestamp with time zone` |  |
| `asset_repair__finished_at` | `timestamp with time zone` |  |
| `asset_repair__outcome` | `text` |  |
| `asset_repair__verified_by` | `uuid` |  |
| `asset_repair__verified_at` | `timestamp with time zone` |  |
| `asset_repair__expense_id` | `uuid` |  |
| `asset_repair__evidence_id` | `uuid` |  |
| `asset_repair__created_at` | `timestamp with time zone` |  |
| `asset_repair__invoice_attachment_id` | `uuid` |  |
| `asset_repair__transfer_attachment_id` | `uuid` |  |
| `asset_repair__asset_condition` | `character varying(20)` |  |
| `asset_transfer__id` | `uuid` |  |
| `asset_transfer__asset_id` | `uuid` |  |
| `asset_transfer__from_branch_id` | `uuid` |  |
| `asset_transfer__to_branch_id` | `uuid` |  |
| `asset_transfer__to_room_id` | `uuid` |  |
| `asset_transfer__initiated_by` | `uuid` |  |
| `asset_transfer__reason` | `text` |  |
| `asset_transfer__handed_over_by` | `uuid` |  |
| `asset_transfer__handed_over_at` | `timestamp with time zone` |  |
| `asset_transfer__received_by` | `uuid` |  |
| `asset_transfer__received_at` | `timestamp with time zone` |  |
| `asset_transfer__status` | `character varying(20)` |  |
| `asset_transfer__created_at` | `timestamp with time zone` |  |
| `asset_transfer__transfer_date` | `date` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX asset_incident_pkey ON gcmb_store.asset_case USING btree (asset_incident__id)`
- `CREATE UNIQUE INDEX asset_repair_pkey ON gcmb_store.asset_case USING btree (asset_repair__id)`
- `CREATE UNIQUE INDEX asset_transfer_pkey ON gcmb_store.asset_case USING btree (asset_transfer__id)`
- `CREATE UNIQUE INDEX uq_active_asset_transfer ON gcmb_store.asset_case USING btree (asset_transfer__asset_id) WHERE ((asset_transfer__status)::text = ANY (ARRAY[('REQUESTED'::character varying)::text, ('IN_TRANSIT'::character varying)::text]))`

### Khóa ngoại đi ra

- `asset_incident_affected_room_id_fkey`
  `FOREIGN KEY (asset_incident__affected_room_id) REFERENCES gcmb_store.room(room__id) ON DELETE SET NULL`
- `asset_incident_assessed_by_fkey`
  `FOREIGN KEY (asset_incident__assessed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `asset_incident_asset_id_fkey`
  `FOREIGN KEY (asset_incident__asset_id) REFERENCES gcmb_store.asset(asset__id) ON DELETE RESTRICT`
- `asset_incident_branch_id_fkey`
  `FOREIGN KEY (asset_incident__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `asset_incident_evidence_id_fkey`
  `FOREIGN KEY (asset_incident__evidence_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`
- `asset_incident_replacement_asset_id_fkey`
  `FOREIGN KEY (asset_incident__replacement_asset_id) REFERENCES gcmb_store.asset(asset__id) ON DELETE RESTRICT`
- `asset_incident_reported_by_fkey`
  `FOREIGN KEY (asset_incident__reported_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `asset_repair_evidence_id_fkey`
  `FOREIGN KEY (asset_repair__evidence_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`
- `asset_repair_expense_id_fkey`
  `FOREIGN KEY (asset_repair__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `asset_repair_incident_id_fkey`
  `FOREIGN KEY (asset_repair__incident_id) REFERENCES gcmb_store.asset_case(asset_incident__id) ON DELETE RESTRICT`
- `asset_repair_invoice_attachment_id_fkey`
  `FOREIGN KEY (asset_repair__invoice_attachment_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`
- `asset_repair_transfer_attachment_id_fkey`
  `FOREIGN KEY (asset_repair__transfer_attachment_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`
- `asset_repair_verified_by_fkey`
  `FOREIGN KEY (asset_repair__verified_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `asset_transfer_asset_id_fkey`
  `FOREIGN KEY (asset_transfer__asset_id) REFERENCES gcmb_store.asset(asset__id) ON DELETE RESTRICT`
- `asset_transfer_from_branch_id_fkey`
  `FOREIGN KEY (asset_transfer__from_branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `asset_transfer_handed_over_by_fkey`
  `FOREIGN KEY (asset_transfer__handed_over_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `asset_transfer_initiated_by_fkey`
  `FOREIGN KEY (asset_transfer__initiated_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `asset_transfer_received_by_fkey`
  `FOREIGN KEY (asset_transfer__received_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `asset_transfer_to_branch_id_fkey`
  `FOREIGN KEY (asset_transfer__to_branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `asset_transfer_to_room_id_fkey`
  `FOREIGN KEY (asset_transfer__to_room_id) REFERENCES gcmb_store.room(room__id) ON DELETE RESTRICT`
- `asset_transfer_to_room_id_to_branch_id_fkey`
  `FOREIGN KEY (asset_transfer__to_room_id, asset_transfer__to_branch_id) REFERENCES gcmb_store.room(room__id, room__branch_id)`

### Ràng buộc khác

- `asset_case_kind_not_null`
  `NOT NULL kind`
- `asset_incident_handling_plan_check`
  `CHECK (NOT kind = 'asset_incident'::text OR asset_incident__handling_plan IS NULL OR (asset_incident__handling_plan::text = ANY (ARRAY['REPAIR'::character varying::text, 'REPLACE'::character varying::text, 'NO_ACTION'::character varying::text])))`
- `asset_incident_pkey`
  `UNIQUE (asset_incident__id)`
- `asset_repair_actual_cost_check`
  `CHECK (NOT kind = 'asset_repair'::text OR asset_repair__actual_cost IS NULL OR asset_repair__actual_cost >= 0::numeric)`
- `asset_repair_asset_condition_check`
  `CHECK (NOT kind = 'asset_repair'::text OR (asset_repair__asset_condition::text = ANY (ARRAY['IN_USE'::character varying::text, 'REPAIRING'::character varying::text])))`
- `asset_repair_check`
  `CHECK (NOT kind = 'asset_repair'::text OR asset_repair__finished_at IS NULL OR asset_repair__started_at IS NOT NULL AND asset_repair__finished_at >= asset_repair__started_at)`
- `asset_repair_pkey`
  `UNIQUE (asset_repair__id)`
- `asset_repair_planned_cost_check`
  `CHECK (NOT kind = 'asset_repair'::text OR asset_repair__planned_cost IS NULL OR asset_repair__planned_cost >= 0::numeric)`
- `asset_transfer_check`
  `CHECK (NOT kind = 'asset_transfer'::text OR asset_transfer__from_branch_id <> asset_transfer__to_branch_id)`
- `asset_transfer_check1`
  `CHECK (NOT kind = 'asset_transfer'::text OR asset_transfer__received_at IS NULL OR asset_transfer__handed_over_at IS NOT NULL AND asset_transfer__received_at >= asset_transfer__handed_over_at)`
- `asset_transfer_check2`
  `CHECK (NOT kind = 'asset_transfer'::text OR asset_transfer__status::text <> 'COMPLETED'::text OR asset_transfer__received_at IS NOT NULL AND asset_transfer__received_by IS NOT NULL AND asset_transfer__handed_over_by IS NOT NULL)`
- `asset_transfer_pkey`
  `UNIQUE (asset_transfer__id)`
- `asset_transfer_status_check`
  `CHECK (NOT kind = 'asset_transfer'::text OR (asset_transfer__status::text = ANY (ARRAY['REQUESTED'::character varying::text, 'IN_TRANSIT'::character varying::text, 'COMPLETED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `ck_asset_incident_priority`
  `CHECK (NOT kind = 'asset_incident'::text OR (asset_incident__priority::text = ANY (ARRAY['LOW'::character varying::text, 'NORMAL'::character varying::text, 'HIGH'::character varying::text, 'URGENT'::character varying::text])))`
- `ck_asset_incident_severity`
  `CHECK (NOT kind = 'asset_incident'::text OR (asset_incident__severity::text = ANY (ARRAY['LOW'::character varying::text, 'MEDIUM'::character varying::text, 'HIGH'::character varying::text, 'CRITICAL'::character varying::text])))`
- `ck_asset_incident_status_v37`
  `CHECK (NOT kind = 'asset_incident'::text OR (asset_incident__status::text = ANY (ARRAY['REPORTED'::character varying::text, 'WAITING_APPROVAL'::character varying::text, 'REJECTED'::character varying::text, 'ASSESSED'::character varying::text, 'IN_PROGRESS'::character varying::text, 'VERIFIED'::character varying::text, 'CLOSED'::character varying::text])))`
- `lab_excluded_asset_incident`
  `CHECK (kind = 'asset_incident'::text OR asset_incident__id IS NULL AND asset_incident__asset_id IS NULL AND asset_incident__branch_id IS NULL AND asset_incident__reported_by IS NULL AND asset_incident__description IS NULL AND asset_incident__evidence_id IS NULL AND asset_incident__room_unusable IS NULL AND asset_incident__handling_plan IS NULL AND asset_incident__assessed_by IS NULL AND asset_incident__assessed_at IS NULL AND asset_incident__assessment_note IS NULL AND asset_incident__replacement_asset_id IS NULL AND asset_incident__status IS NULL AND asset_incident__created_at IS NULL AND asset_incident__severity IS NULL AND asset_incident__priority IS NULL AND asset_incident__expected_completion_on IS NULL AND asset_incident__proposed_solution IS NULL AND asset_incident__closed_by IS NULL AND asset_incident__closed_at IS NULL AND asset_incident__service_provider IS NULL AND asset_incident__replacement_details IS NULL AND asset_incident__estimated_cost IS NULL AND asset_incident__affected_room_id IS NULL)`
- `lab_excluded_asset_repair`
  `CHECK (kind = 'asset_repair'::text OR asset_repair__id IS NULL AND asset_repair__incident_id IS NULL AND asset_repair__vendor_name IS NULL AND asset_repair__planned_cost IS NULL AND asset_repair__actual_cost IS NULL AND asset_repair__started_at IS NULL AND asset_repair__finished_at IS NULL AND asset_repair__outcome IS NULL AND asset_repair__verified_by IS NULL AND asset_repair__verified_at IS NULL AND asset_repair__expense_id IS NULL AND asset_repair__evidence_id IS NULL AND asset_repair__created_at IS NULL AND asset_repair__invoice_attachment_id IS NULL AND asset_repair__transfer_attachment_id IS NULL AND asset_repair__asset_condition IS NULL)`
- `lab_excluded_asset_transfer`
  `CHECK (kind = 'asset_transfer'::text OR asset_transfer__id IS NULL AND asset_transfer__asset_id IS NULL AND asset_transfer__from_branch_id IS NULL AND asset_transfer__to_branch_id IS NULL AND asset_transfer__to_room_id IS NULL AND asset_transfer__initiated_by IS NULL AND asset_transfer__reason IS NULL AND asset_transfer__handed_over_by IS NULL AND asset_transfer__handed_over_at IS NULL AND asset_transfer__received_by IS NULL AND asset_transfer__received_at IS NULL AND asset_transfer__status IS NULL AND asset_transfer__created_at IS NULL AND asset_transfer__transfer_date IS NULL)`
- `lab_kind_asset_case`
  `CHECK (kind = ANY (ARRAY['asset_incident'::text, 'asset_repair'::text, 'asset_transfer'::text]))`
- `lab_required_asset_incident`
  `CHECK (NOT kind = 'asset_incident'::text OR asset_incident__id IS NOT NULL AND asset_incident__asset_id IS NOT NULL AND asset_incident__branch_id IS NOT NULL AND asset_incident__reported_by IS NOT NULL AND asset_incident__description IS NOT NULL AND asset_incident__room_unusable IS NOT NULL AND asset_incident__status IS NOT NULL AND asset_incident__created_at IS NOT NULL AND asset_incident__severity IS NOT NULL AND asset_incident__priority IS NOT NULL)`
- `lab_required_asset_repair`
  `CHECK (NOT kind = 'asset_repair'::text OR asset_repair__id IS NOT NULL AND asset_repair__incident_id IS NOT NULL AND asset_repair__vendor_name IS NOT NULL AND asset_repair__created_at IS NOT NULL)`
- `lab_required_asset_transfer`
  `CHECK (NOT kind = 'asset_transfer'::text OR asset_transfer__id IS NOT NULL AND asset_transfer__asset_id IS NOT NULL AND asset_transfer__from_branch_id IS NOT NULL AND asset_transfer__to_branch_id IS NOT NULL AND asset_transfer__initiated_by IS NOT NULL AND asset_transfer__reason IS NOT NULL AND asset_transfer__status IS NOT NULL AND asset_transfer__created_at IS NOT NULL)`

## equipment_asset_code_counter

Last equipment asset code number per branch business code.

**Loại bản ghi** `equipment_asset_code_counter`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `equipment_asset_code_counter__branch_code` | `character varying(60)` |  |
| `equipment_asset_code_counter__last_number` | `numeric(53,0)` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX equipment_asset_code_counter_pkey ON gcmb_store.equipment_asset_code_counter USING btree (equipment_asset_code_counter__branch_code)`

### Khóa ngoại đi ra

Bảng không có khóa ngoại đi ra.

### Ràng buộc khác

- `equipment_asset_code_counter_kind_not_null`
  `NOT NULL kind`
- `equipment_asset_code_counter_last_number_check`
  `CHECK (NOT kind = 'equipment_asset_code_counter'::text OR equipment_asset_code_counter__last_number >= 0::numeric)`
- `equipment_asset_code_counter_pkey`
  `UNIQUE (equipment_asset_code_counter__branch_code)`
- `lab_excluded_equipment_asset_code_counter`
  `CHECK (kind = 'equipment_asset_code_counter'::text OR equipment_asset_code_counter__branch_code IS NULL AND equipment_asset_code_counter__last_number IS NULL)`
- `lab_kind_equipment_asset_code_counter`
  `CHECK (kind = 'equipment_asset_code_counter'::text)`
- `lab_required_equipment_asset_code_counter`
  `CHECK (NOT kind = 'equipment_asset_code_counter'::text OR equipment_asset_code_counter__branch_code IS NOT NULL AND equipment_asset_code_counter__last_number IS NOT NULL)`

## employee

Employee profile, account association and payout details.

**Loại bản ghi** `employee`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `employee__id` | `uuid` |  |
| `employee__code` | `character varying(60)` |  |
| `employee__user_id` | `uuid` |  |
| `employee__full_name` | `character varying(200)` |  |
| `employee__identity_number` | `character varying(30)` |  |
| `employee__phone` | `character varying(30)` |  |
| `employee__address` | `text` |  |
| `employee__bank_name` | `character varying(200)` |  |
| `employee__bank_account` | `character varying(60)` |  |
| `employee__bank_holder` | `character varying(200)` |  |
| `employee__hired_on` | `date` |  |
| `employee__resigned_on` | `date` |  |
| `employee__status` | `character varying(20)` |  |
| `employee__created_at` | `timestamp with time zone` |  |
| `employee__position` | `character varying(60)` |  |
| `employee__contact_email` | `character varying(254)` |  |
| `employee__notes` | `text` |  |
| `employee__version` | `bigint` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX employee_code_key ON gcmb_store.employee USING btree (employee__code)`
- `CREATE UNIQUE INDEX employee_identity_number_key ON gcmb_store.employee USING btree (employee__identity_number)`
- `CREATE UNIQUE INDEX employee_pkey ON gcmb_store.employee USING btree (employee__id)`
- `CREATE UNIQUE INDEX employee_user_id_key ON gcmb_store.employee USING btree (employee__user_id)`

### Khóa ngoại đi ra

- `employee_user_id_fkey`
  `FOREIGN KEY (employee__user_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `employee_check`
  `CHECK (NOT kind = 'employee'::text OR employee__resigned_on IS NULL OR employee__resigned_on >= employee__hired_on)`
- `employee_code_key`
  `UNIQUE (employee__code)`
- `employee_identity_number_key`
  `UNIQUE (employee__identity_number)`
- `employee_kind_not_null`
  `NOT NULL kind`
- `employee_pkey`
  `UNIQUE (employee__id)`
- `employee_status_check`
  `CHECK (NOT kind = 'employee'::text OR (employee__status::text = ANY (ARRAY['ACTIVE'::character varying::text, 'INACTIVE'::character varying::text, 'RESIGNED'::character varying::text])))`
- `employee_user_id_key`
  `UNIQUE (employee__user_id)`
- `lab_excluded_employee`
  `CHECK (kind = 'employee'::text OR employee__id IS NULL AND employee__code IS NULL AND employee__user_id IS NULL AND employee__full_name IS NULL AND employee__identity_number IS NULL AND employee__phone IS NULL AND employee__address IS NULL AND employee__bank_name IS NULL AND employee__bank_account IS NULL AND employee__bank_holder IS NULL AND employee__hired_on IS NULL AND employee__resigned_on IS NULL AND employee__status IS NULL AND employee__created_at IS NULL AND employee__position IS NULL AND employee__contact_email IS NULL AND employee__notes IS NULL AND employee__version IS NULL)`
- `lab_kind_employee`
  `CHECK (kind = 'employee'::text)`
- `lab_required_employee`
  `CHECK (NOT kind = 'employee'::text OR employee__id IS NOT NULL AND employee__code IS NOT NULL AND employee__full_name IS NOT NULL AND employee__hired_on IS NOT NULL AND employee__status IS NOT NULL AND employee__created_at IS NOT NULL AND employee__position IS NOT NULL AND employee__notes IS NOT NULL AND employee__version IS NOT NULL)`

## shift_record

Shift templates, schedules, assignments, attendance and attendance issues.

**Loại bản ghi** `attendance`, `attendance_issue`, `scheduled_shift`, `shift_assignment`, `shift_template`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `shift_template__id` | `uuid` |  |
| `shift_template__code` | `character varying(60)` |  |
| `shift_template__start_minute` | `integer` |  |
| `shift_template__end_minute` | `integer` |  |
| `shift_template__created_at` | `timestamp with time zone` |  |
| `scheduled_shift__id` | `uuid` |  |
| `scheduled_shift__branch_id` | `uuid` |  |
| `scheduled_shift__template_id` | `uuid` |  |
| `scheduled_shift__work_date` | `date` |  |
| `scheduled_shift__starts_at` | `timestamp with time zone` |  |
| `scheduled_shift__ends_at` | `timestamp with time zone` |  |
| `scheduled_shift__capacity` | `integer` |  |
| `scheduled_shift__status` | `character varying(20)` |  |
| `scheduled_shift__created_by` | `uuid` |  |
| `scheduled_shift__created_at` | `timestamp with time zone` |  |
| `scheduled_shift__version` | `bigint` |  |
| `shift_assignment__id` | `uuid` |  |
| `shift_assignment__shift_id` | `uuid` |  |
| `shift_assignment__employee_id` | `uuid` |  |
| `shift_assignment__source` | `character varying(20)` |  |
| `shift_assignment__status` | `character varying(20)` |  |
| `shift_assignment__assigned_by` | `uuid` |  |
| `shift_assignment__cancelled_at` | `timestamp with time zone` |  |
| `shift_assignment__reason` | `text` |  |
| `shift_assignment__created_at` | `timestamp with time zone` |  |
| `attendance__id` | `uuid` |  |
| `attendance__assignment_id` | `uuid` |  |
| `attendance__period_id` | `uuid` |  |
| `attendance__actual_in` | `timestamp with time zone` |  |
| `attendance__actual_out` | `timestamp with time zone` |  |
| `attendance__break_minutes` | `integer` |  |
| `attendance__worked_minutes` | `integer` |  |
| `attendance__exception_note` | `text` |  |
| `attendance__recorded_by` | `uuid` |  |
| `attendance__created_at` | `timestamp with time zone` |  |
| `attendance__status` | `character varying(20)` |  |
| `attendance__version` | `bigint` |  |
| `attendance_issue__id` | `uuid` |  |
| `attendance_issue__attendance_id` | `uuid` |  |
| `attendance_issue__reported_by` | `uuid` |  |
| `attendance_issue__description` | `text` |  |
| `attendance_issue__status` | `character varying(20)` |  |
| `attendance_issue__resolved_by` | `uuid` |  |
| `attendance_issue__resolved_at` | `timestamp with time zone` |  |
| `attendance_issue__resolution` | `text` |  |
| `attendance_issue__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX attendance_assignment_id_key ON gcmb_store.shift_record USING btree (attendance__assignment_id)`
- `CREATE UNIQUE INDEX attendance_issue_pkey ON gcmb_store.shift_record USING btree (attendance_issue__id)`
- `CREATE UNIQUE INDEX attendance_pkey ON gcmb_store.shift_record USING btree (attendance__id)`
- `CREATE UNIQUE INDEX scheduled_shift_branch_id_template_id_work_date_key ON gcmb_store.shift_record USING btree (scheduled_shift__branch_id, scheduled_shift__template_id, scheduled_shift__work_date)`
- `CREATE UNIQUE INDEX scheduled_shift_pkey ON gcmb_store.shift_record USING btree (scheduled_shift__id)`
- `CREATE UNIQUE INDEX shift_assignment_pkey ON gcmb_store.shift_record USING btree (shift_assignment__id)`
- `CREATE UNIQUE INDEX shift_template_code_key ON gcmb_store.shift_record USING btree (shift_template__code)`
- `CREATE UNIQUE INDEX shift_template_pkey ON gcmb_store.shift_record USING btree (shift_template__id)`
- `CREATE UNIQUE INDEX shift_template_start_minute_end_minute_key ON gcmb_store.shift_record USING btree (shift_template__start_minute, shift_template__end_minute)`
- `CREATE UNIQUE INDEX uq_active_assignment ON gcmb_store.shift_record USING btree (shift_assignment__shift_id, shift_assignment__employee_id) WHERE ((shift_assignment__status)::text = 'CONFIRMED'::text)`

### Khóa ngoại đi ra

- `attendance_assignment_id_fkey`
  `FOREIGN KEY (attendance__assignment_id) REFERENCES gcmb_store.shift_record(shift_assignment__id) ON DELETE RESTRICT`
- `attendance_issue_attendance_id_fkey`
  `FOREIGN KEY (attendance_issue__attendance_id) REFERENCES gcmb_store.shift_record(attendance__id) ON DELETE RESTRICT`
- `attendance_issue_reported_by_fkey`
  `FOREIGN KEY (attendance_issue__reported_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `attendance_issue_resolved_by_fkey`
  `FOREIGN KEY (attendance_issue__resolved_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `attendance_period_id_fkey`
  `FOREIGN KEY (attendance__period_id) REFERENCES gcmb_store.period_control(attendance_period__id) ON DELETE RESTRICT`
- `attendance_recorded_by_fkey`
  `FOREIGN KEY (attendance__recorded_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `scheduled_shift_branch_id_fkey`
  `FOREIGN KEY (scheduled_shift__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `scheduled_shift_created_by_fkey`
  `FOREIGN KEY (scheduled_shift__created_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `scheduled_shift_template_id_fkey`
  `FOREIGN KEY (scheduled_shift__template_id) REFERENCES gcmb_store.shift_record(shift_template__id) ON DELETE RESTRICT`
- `shift_assignment_assigned_by_fkey`
  `FOREIGN KEY (shift_assignment__assigned_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `shift_assignment_employee_id_fkey`
  `FOREIGN KEY (shift_assignment__employee_id) REFERENCES gcmb_store.employee(employee__id) ON DELETE RESTRICT`
- `shift_assignment_shift_id_fkey`
  `FOREIGN KEY (shift_assignment__shift_id) REFERENCES gcmb_store.shift_record(scheduled_shift__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `attendance_assignment_id_key`
  `UNIQUE (attendance__assignment_id)`
- `attendance_check`
  `CHECK (NOT kind = 'attendance'::text OR attendance__break_minutes >= 0 AND attendance__worked_minutes >= 0)`
- `attendance_check1`
  `CHECK (NOT kind = 'attendance'::text OR attendance__actual_out IS NULL OR attendance__actual_in IS NOT NULL AND attendance__actual_out >= attendance__actual_in)`
- `attendance_issue_pkey`
  `UNIQUE (attendance_issue__id)`
- `attendance_issue_status_check`
  `CHECK (NOT kind = 'attendance_issue'::text OR (attendance_issue__status::text = ANY (ARRAY['OPEN'::character varying::text, 'RESOLVED'::character varying::text, 'REJECTED'::character varying::text])))`
- `attendance_pkey`
  `UNIQUE (attendance__id)`
- `attendance_status_valid`
  `CHECK (NOT kind = 'attendance'::text OR (attendance__status::text = ANY (ARRAY['WORKED'::character varying::text, 'ABSENT'::character varying::text])))`
- `lab_excluded_attendance`
  `CHECK (kind = 'attendance'::text OR attendance__id IS NULL AND attendance__assignment_id IS NULL AND attendance__period_id IS NULL AND attendance__actual_in IS NULL AND attendance__actual_out IS NULL AND attendance__break_minutes IS NULL AND attendance__worked_minutes IS NULL AND attendance__exception_note IS NULL AND attendance__recorded_by IS NULL AND attendance__created_at IS NULL AND attendance__status IS NULL AND attendance__version IS NULL)`
- `lab_excluded_attendance_issue`
  `CHECK (kind = 'attendance_issue'::text OR attendance_issue__id IS NULL AND attendance_issue__attendance_id IS NULL AND attendance_issue__reported_by IS NULL AND attendance_issue__description IS NULL AND attendance_issue__status IS NULL AND attendance_issue__resolved_by IS NULL AND attendance_issue__resolved_at IS NULL AND attendance_issue__resolution IS NULL AND attendance_issue__created_at IS NULL)`
- `lab_excluded_scheduled_shift`
  `CHECK (kind = 'scheduled_shift'::text OR scheduled_shift__id IS NULL AND scheduled_shift__branch_id IS NULL AND scheduled_shift__template_id IS NULL AND scheduled_shift__work_date IS NULL AND scheduled_shift__starts_at IS NULL AND scheduled_shift__ends_at IS NULL AND scheduled_shift__capacity IS NULL AND scheduled_shift__status IS NULL AND scheduled_shift__created_by IS NULL AND scheduled_shift__created_at IS NULL AND scheduled_shift__version IS NULL)`
- `lab_excluded_shift_assignment`
  `CHECK (kind = 'shift_assignment'::text OR shift_assignment__id IS NULL AND shift_assignment__shift_id IS NULL AND shift_assignment__employee_id IS NULL AND shift_assignment__source IS NULL AND shift_assignment__status IS NULL AND shift_assignment__assigned_by IS NULL AND shift_assignment__cancelled_at IS NULL AND shift_assignment__reason IS NULL AND shift_assignment__created_at IS NULL)`
- `lab_excluded_shift_template`
  `CHECK (kind = 'shift_template'::text OR shift_template__id IS NULL AND shift_template__code IS NULL AND shift_template__start_minute IS NULL AND shift_template__end_minute IS NULL AND shift_template__created_at IS NULL)`
- `lab_kind_shift_record`
  `CHECK (kind = ANY (ARRAY['shift_template'::text, 'scheduled_shift'::text, 'shift_assignment'::text, 'attendance'::text, 'attendance_issue'::text]))`
- `lab_required_attendance`
  `CHECK (NOT kind = 'attendance'::text OR attendance__id IS NOT NULL AND attendance__assignment_id IS NOT NULL AND attendance__period_id IS NOT NULL AND attendance__break_minutes IS NOT NULL AND attendance__worked_minutes IS NOT NULL AND attendance__recorded_by IS NOT NULL AND attendance__created_at IS NOT NULL AND attendance__status IS NOT NULL AND attendance__version IS NOT NULL)`
- `lab_required_attendance_issue`
  `CHECK (NOT kind = 'attendance_issue'::text OR attendance_issue__id IS NOT NULL AND attendance_issue__attendance_id IS NOT NULL AND attendance_issue__reported_by IS NOT NULL AND attendance_issue__description IS NOT NULL AND attendance_issue__status IS NOT NULL AND attendance_issue__created_at IS NOT NULL)`
- `lab_required_scheduled_shift`
  `CHECK (NOT kind = 'scheduled_shift'::text OR scheduled_shift__id IS NOT NULL AND scheduled_shift__branch_id IS NOT NULL AND scheduled_shift__template_id IS NOT NULL AND scheduled_shift__work_date IS NOT NULL AND scheduled_shift__starts_at IS NOT NULL AND scheduled_shift__ends_at IS NOT NULL AND scheduled_shift__capacity IS NOT NULL AND scheduled_shift__status IS NOT NULL AND scheduled_shift__created_by IS NOT NULL AND scheduled_shift__created_at IS NOT NULL AND scheduled_shift__version IS NOT NULL)`
- `lab_required_shift_assignment`
  `CHECK (NOT kind = 'shift_assignment'::text OR shift_assignment__id IS NOT NULL AND shift_assignment__shift_id IS NOT NULL AND shift_assignment__employee_id IS NOT NULL AND shift_assignment__source IS NOT NULL AND shift_assignment__status IS NOT NULL AND shift_assignment__assigned_by IS NOT NULL AND shift_assignment__created_at IS NOT NULL)`
- `lab_required_shift_template`
  `CHECK (NOT kind = 'shift_template'::text OR shift_template__id IS NOT NULL AND shift_template__code IS NOT NULL AND shift_template__start_minute IS NOT NULL AND shift_template__end_minute IS NOT NULL AND shift_template__created_at IS NOT NULL)`
- `scheduled_shift_branch_id_template_id_work_date_key`
  `UNIQUE (scheduled_shift__branch_id, scheduled_shift__template_id, scheduled_shift__work_date)`
- `scheduled_shift_check`
  `CHECK (NOT kind = 'scheduled_shift'::text OR scheduled_shift__ends_at > scheduled_shift__starts_at AND scheduled_shift__capacity > 0)`
- `scheduled_shift_pkey`
  `UNIQUE (scheduled_shift__id)`
- `scheduled_shift_status_check`
  `CHECK (NOT kind = 'scheduled_shift'::text OR (scheduled_shift__status::text = ANY (ARRAY['OPEN'::character varying::text, 'CLOSED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `shift_assignment_pkey`
  `UNIQUE (shift_assignment__id)`
- `shift_assignment_source_check`
  `CHECK (NOT kind = 'shift_assignment'::text OR (shift_assignment__source::text = ANY (ARRAY['SELF'::character varying::text, 'MANAGER'::character varying::text])))`
- `shift_assignment_status_check`
  `CHECK (NOT kind = 'shift_assignment'::text OR (shift_assignment__status::text = ANY (ARRAY['CONFIRMED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `shift_record_kind_not_null`
  `NOT NULL kind`
- `shift_template_check`
  `CHECK (NOT kind = 'shift_template'::text OR shift_template__start_minute = 0 AND shift_template__end_minute = 420 OR shift_template__start_minute = 420 AND shift_template__end_minute = 720 OR shift_template__start_minute = 720 AND shift_template__end_minute = 1080 OR shift_template__start_minute = 1080 AND shift_template__end_minute = 1440)`
- `shift_template_code_key`
  `UNIQUE (shift_template__code)`
- `shift_template_pkey`
  `UNIQUE (shift_template__id)`
- `shift_template_start_minute_end_minute_key`
  `UNIQUE (shift_template__start_minute, shift_template__end_minute)`

## period_control

Attendance closing, payroll periods and financial period controls.

**Loại bản ghi** `attendance_period`, `employee_attendance_closing`, `financial_period`, `payroll_period`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `attendance_period__id` | `uuid` |  |
| `attendance_period__branch_id` | `uuid` |  |
| `attendance_period__month` | `date` |  |
| `attendance_period__status` | `character varying(20)` |  |
| `attendance_period__closed_by` | `uuid` |  |
| `attendance_period__closed_at` | `timestamp with time zone` |  |
| `attendance_period__created_at` | `timestamp with time zone` |  |
| `attendance_period__version` | `bigint` |  |
| `employee_attendance_closing__period_id` | `uuid` |  |
| `employee_attendance_closing__employee_id` | `uuid` |  |
| `employee_attendance_closing__closed_by` | `uuid` |  |
| `employee_attendance_closing__closed_at` | `timestamp with time zone` |  |
| `employee_attendance_closing__source_snapshot` | `jsonb` |  |
| `payroll_period__id` | `uuid` |  |
| `payroll_period__month` | `date` |  |
| `payroll_period__status` | `character varying(20)` |  |
| `payroll_period__confirmed_by` | `uuid` |  |
| `payroll_period__confirmed_at` | `timestamp with time zone` |  |
| `payroll_period__created_at` | `timestamp with time zone` |  |
| `payroll_period__version` | `bigint` |  |
| `financial_period__id` | `uuid` |  |
| `financial_period__month` | `date` |  |
| `financial_period__status` | `character varying(20)` |  |
| `financial_period__closed_by` | `uuid` |  |
| `financial_period__closed_at` | `timestamp with time zone` |  |
| `financial_period__created_at` | `timestamp with time zone` |  |
| `financial_period__close_note` | `character varying(1000)` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX attendance_period_branch_id_month_key ON gcmb_store.period_control USING btree (attendance_period__branch_id, attendance_period__month)`
- `CREATE UNIQUE INDEX attendance_period_pkey ON gcmb_store.period_control USING btree (attendance_period__id)`
- `CREATE UNIQUE INDEX employee_attendance_closing_pkey ON gcmb_store.period_control USING btree (employee_attendance_closing__period_id, employee_attendance_closing__employee_id)`
- `CREATE UNIQUE INDEX financial_period_month_key ON gcmb_store.period_control USING btree (financial_period__month)`
- `CREATE UNIQUE INDEX financial_period_pkey ON gcmb_store.period_control USING btree (financial_period__id)`
- `CREATE UNIQUE INDEX payroll_period_month_key ON gcmb_store.period_control USING btree (payroll_period__month)`
- `CREATE UNIQUE INDEX payroll_period_pkey ON gcmb_store.period_control USING btree (payroll_period__id)`

### Khóa ngoại đi ra

- `attendance_period_branch_id_fkey`
  `FOREIGN KEY (attendance_period__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `attendance_period_closed_by_fkey`
  `FOREIGN KEY (attendance_period__closed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `employee_attendance_closing_closed_by_fkey`
  `FOREIGN KEY (employee_attendance_closing__closed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `employee_attendance_closing_employee_id_fkey`
  `FOREIGN KEY (employee_attendance_closing__employee_id) REFERENCES gcmb_store.employee(employee__id)`
- `employee_attendance_closing_period_id_fkey`
  `FOREIGN KEY (employee_attendance_closing__period_id) REFERENCES gcmb_store.period_control(attendance_period__id)`
- `financial_period_closed_by_fkey`
  `FOREIGN KEY (financial_period__closed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `payroll_period_confirmed_by_fkey`
  `FOREIGN KEY (payroll_period__confirmed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `attendance_period_branch_id_month_key`
  `UNIQUE (attendance_period__branch_id, attendance_period__month)`
- `attendance_period_check`
  `CHECK (NOT kind = 'attendance_period'::text OR attendance_period__status::text <> 'CLOSED'::text OR attendance_period__closed_by IS NOT NULL AND attendance_period__closed_at IS NOT NULL)`
- `attendance_period_month_check`
  `CHECK (NOT kind = 'attendance_period'::text OR attendance_period__month = date_trunc('month'::text, attendance_period__month::timestamp with time zone)::date)`
- `attendance_period_pkey`
  `UNIQUE (attendance_period__id)`
- `attendance_period_status_check`
  `CHECK (NOT kind = 'attendance_period'::text OR (attendance_period__status::text = ANY (ARRAY['OPEN'::character varying::text, 'CLOSED'::character varying::text])))`
- `employee_attendance_closing_pkey`
  `UNIQUE (employee_attendance_closing__period_id, employee_attendance_closing__employee_id)`
- `financial_period_check`
  `CHECK (NOT kind = 'financial_period'::text OR financial_period__status::text <> 'CLOSED'::text OR financial_period__closed_by IS NOT NULL AND financial_period__closed_at IS NOT NULL)`
- `financial_period_month_check`
  `CHECK (NOT kind = 'financial_period'::text OR financial_period__month = date_trunc('month'::text, financial_period__month::timestamp with time zone)::date)`
- `financial_period_month_key`
  `UNIQUE (financial_period__month)`
- `financial_period_pkey`
  `UNIQUE (financial_period__id)`
- `financial_period_status_check`
  `CHECK (NOT kind = 'financial_period'::text OR (financial_period__status::text = ANY (ARRAY['OPEN'::character varying::text, 'CLOSED'::character varying::text])))`
- `lab_excluded_attendance_period`
  `CHECK (kind = 'attendance_period'::text OR attendance_period__id IS NULL AND attendance_period__branch_id IS NULL AND attendance_period__month IS NULL AND attendance_period__status IS NULL AND attendance_period__closed_by IS NULL AND attendance_period__closed_at IS NULL AND attendance_period__created_at IS NULL AND attendance_period__version IS NULL)`
- `lab_excluded_employee_attendance_closing`
  `CHECK (kind = 'employee_attendance_closing'::text OR employee_attendance_closing__period_id IS NULL AND employee_attendance_closing__employee_id IS NULL AND employee_attendance_closing__closed_by IS NULL AND employee_attendance_closing__closed_at IS NULL AND employee_attendance_closing__source_snapshot IS NULL)`
- `lab_excluded_financial_period`
  `CHECK (kind = 'financial_period'::text OR financial_period__id IS NULL AND financial_period__month IS NULL AND financial_period__status IS NULL AND financial_period__closed_by IS NULL AND financial_period__closed_at IS NULL AND financial_period__created_at IS NULL AND financial_period__close_note IS NULL)`
- `lab_excluded_payroll_period`
  `CHECK (kind = 'payroll_period'::text OR payroll_period__id IS NULL AND payroll_period__month IS NULL AND payroll_period__status IS NULL AND payroll_period__confirmed_by IS NULL AND payroll_period__confirmed_at IS NULL AND payroll_period__created_at IS NULL AND payroll_period__version IS NULL)`
- `lab_kind_period_control`
  `CHECK (kind = ANY (ARRAY['attendance_period'::text, 'employee_attendance_closing'::text, 'payroll_period'::text, 'financial_period'::text]))`
- `lab_required_attendance_period`
  `CHECK (NOT kind = 'attendance_period'::text OR attendance_period__id IS NOT NULL AND attendance_period__branch_id IS NOT NULL AND attendance_period__month IS NOT NULL AND attendance_period__status IS NOT NULL AND attendance_period__created_at IS NOT NULL AND attendance_period__version IS NOT NULL)`
- `lab_required_employee_attendance_closing`
  `CHECK (NOT kind = 'employee_attendance_closing'::text OR employee_attendance_closing__period_id IS NOT NULL AND employee_attendance_closing__employee_id IS NOT NULL AND employee_attendance_closing__closed_by IS NOT NULL AND employee_attendance_closing__closed_at IS NOT NULL AND employee_attendance_closing__source_snapshot IS NOT NULL)`
- `lab_required_financial_period`
  `CHECK (NOT kind = 'financial_period'::text OR financial_period__id IS NOT NULL AND financial_period__month IS NOT NULL AND financial_period__status IS NOT NULL AND financial_period__created_at IS NOT NULL AND financial_period__close_note IS NOT NULL)`
- `lab_required_payroll_period`
  `CHECK (NOT kind = 'payroll_period'::text OR payroll_period__id IS NOT NULL AND payroll_period__month IS NOT NULL AND payroll_period__status IS NOT NULL AND payroll_period__created_at IS NOT NULL AND payroll_period__version IS NOT NULL)`
- `payroll_period_check`
  `CHECK (NOT kind = 'payroll_period'::text OR payroll_period__status::text <> 'CONFIRMED'::text OR payroll_period__confirmed_by IS NOT NULL AND payroll_period__confirmed_at IS NOT NULL)`
- `payroll_period_month_check`
  `CHECK (NOT kind = 'payroll_period'::text OR payroll_period__month = date_trunc('month'::text, payroll_period__month::timestamp with time zone)::date)`
- `payroll_period_month_key`
  `UNIQUE (payroll_period__month)`
- `payroll_period_pkey`
  `UNIQUE (payroll_period__id)`
- `payroll_period_status_check`
  `CHECK (NOT kind = 'payroll_period'::text OR (payroll_period__status::text = ANY (ARRAY['DRAFT'::character varying::text, 'CONFIRMED'::character varying::text])))`
- `period_control_kind_not_null`
  `NOT NULL kind`

## effective_rule

Effective-dated rates, payroll rules, calendars and operating policies.

**Loại bản ghi** `branch_employee_pay_rate`, `employee_pay_rate`, `operating_policy`, `payroll_calendar`, `payroll_calendar_year`, `payroll_setting`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `employee_pay_rate__id` | `uuid` |  |
| `employee_pay_rate__employee_id` | `uuid` |  |
| `employee_pay_rate__valid_from` | `date` |  |
| `employee_pay_rate__valid_to` | `date` |  |
| `employee_pay_rate__hourly_rate` | `numeric(18,0)` |  |
| `employee_pay_rate__changed_by` | `uuid` |  |
| `employee_pay_rate__reason` | `text` |  |
| `employee_pay_rate__created_at` | `timestamp with time zone` |  |
| `branch_employee_pay_rate__branch_id` | `uuid` |  |
| `branch_employee_pay_rate__employee_id` | `uuid` |  |
| `branch_employee_pay_rate__effective_from` | `date` |  |
| `branch_employee_pay_rate__hourly_rate` | `numeric(15,0)` |  |
| `payroll_setting__effective_from` | `date` |  |
| `payroll_setting__normal_multiplier` | `numeric(10,4)` |  |
| `payroll_setting__rest_multiplier` | `numeric(10,4)` |  |
| `payroll_setting__holiday_multiplier` | `numeric(10,4)` |  |
| `payroll_setting__night_rate` | `numeric(10,4)` |  |
| `payroll_setting__changed_by` | `uuid` |  |
| `payroll_setting__created_at` | `timestamp with time zone` |  |
| `operating_policy__id` | `uuid` |  |
| `operating_policy__policy_key` | `character varying(40)` |  |
| `operating_policy__amount` | `numeric(14,0)` |  |
| `operating_policy__effective_from` | `date` |  |
| `operating_policy__changed_by` | `uuid` |  |
| `operating_policy__changed_at` | `timestamp with time zone` |  |
| `operating_policy__reason` | `character varying(500)` |  |
| `operating_policy__threshold_hours` | `integer` |  |
| `payroll_calendar_year__year` | `integer` |  |
| `payroll_calendar_year__confirmed_by` | `uuid` |  |
| `payroll_calendar_year__confirmed_at` | `timestamp with time zone` |  |
| `payroll_calendar__work_date` | `date` |  |
| `payroll_calendar__day_kind` | `character varying(10)` |  |
| `payroll_calendar__description` | `character varying(500)` |  |
| `payroll_calendar__changed_by` | `uuid` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX branch_employee_pay_rate_pkey ON gcmb_store.effective_rule USING btree (branch_employee_pay_rate__branch_id, branch_employee_pay_rate__employee_id, branch_employee_pay_rate__effective_from)`
- `CREATE UNIQUE INDEX employee_pay_rate_pkey ON gcmb_store.effective_rule USING btree (employee_pay_rate__id)`
- `CREATE UNIQUE INDEX operating_policy_pkey ON gcmb_store.effective_rule USING btree (operating_policy__id)`
- `CREATE UNIQUE INDEX payroll_calendar_pkey ON gcmb_store.effective_rule USING btree (payroll_calendar__work_date)`
- `CREATE UNIQUE INDEX payroll_calendar_year_pkey ON gcmb_store.effective_rule USING btree (payroll_calendar_year__year)`
- `CREATE UNIQUE INDEX payroll_setting_pkey ON gcmb_store.effective_rule USING btree (payroll_setting__effective_from)`

### Khóa ngoại đi ra

- `branch_employee_pay_rate_branch_id_fkey`
  `FOREIGN KEY (branch_employee_pay_rate__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `branch_employee_pay_rate_employee_id_fkey`
  `FOREIGN KEY (branch_employee_pay_rate__employee_id) REFERENCES gcmb_store.employee(employee__id)`
- `employee_pay_rate_changed_by_fkey`
  `FOREIGN KEY (employee_pay_rate__changed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `employee_pay_rate_employee_id_fkey`
  `FOREIGN KEY (employee_pay_rate__employee_id) REFERENCES gcmb_store.employee(employee__id) ON DELETE RESTRICT`
- `operating_policy_changed_by_fkey`
  `FOREIGN KEY (operating_policy__changed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `payroll_calendar_changed_by_fkey`
  `FOREIGN KEY (payroll_calendar__changed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `payroll_calendar_year_confirmed_by_fkey`
  `FOREIGN KEY (payroll_calendar_year__confirmed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `payroll_setting_changed_by_fkey`
  `FOREIGN KEY (payroll_setting__changed_by) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `branch_employee_pay_rate_hourly_rate_check`
  `CHECK (NOT kind = 'branch_employee_pay_rate'::text OR branch_employee_pay_rate__hourly_rate > 0::numeric)`
- `branch_employee_pay_rate_pkey`
  `UNIQUE (branch_employee_pay_rate__branch_id, branch_employee_pay_rate__employee_id, branch_employee_pay_rate__effective_from)`
- `effective_rule_kind_not_null`
  `NOT NULL kind`
- `employee_pay_rate_check`
  `CHECK (NOT kind = 'employee_pay_rate'::text OR employee_pay_rate__valid_to IS NULL OR employee_pay_rate__valid_to > employee_pay_rate__valid_from)`
- `employee_pay_rate_hourly_rate_check`
  `CHECK (NOT kind = 'employee_pay_rate'::text OR employee_pay_rate__hourly_rate >= 0::numeric)`
- `employee_pay_rate_pkey`
  `UNIQUE (employee_pay_rate__id)`
- `lab_excluded_branch_employee_pay_rate`
  `CHECK (kind = 'branch_employee_pay_rate'::text OR branch_employee_pay_rate__branch_id IS NULL AND branch_employee_pay_rate__employee_id IS NULL AND branch_employee_pay_rate__effective_from IS NULL AND branch_employee_pay_rate__hourly_rate IS NULL)`
- `lab_excluded_employee_pay_rate`
  `CHECK (kind = 'employee_pay_rate'::text OR employee_pay_rate__id IS NULL AND employee_pay_rate__employee_id IS NULL AND employee_pay_rate__valid_from IS NULL AND employee_pay_rate__valid_to IS NULL AND employee_pay_rate__hourly_rate IS NULL AND employee_pay_rate__changed_by IS NULL AND employee_pay_rate__reason IS NULL AND employee_pay_rate__created_at IS NULL)`
- `lab_excluded_operating_policy`
  `CHECK (kind = 'operating_policy'::text OR operating_policy__id IS NULL AND operating_policy__policy_key IS NULL AND operating_policy__amount IS NULL AND operating_policy__effective_from IS NULL AND operating_policy__changed_by IS NULL AND operating_policy__changed_at IS NULL AND operating_policy__reason IS NULL AND operating_policy__threshold_hours IS NULL)`
- `lab_excluded_payroll_calendar`
  `CHECK (kind = 'payroll_calendar'::text OR payroll_calendar__work_date IS NULL AND payroll_calendar__day_kind IS NULL AND payroll_calendar__description IS NULL AND payroll_calendar__changed_by IS NULL)`
- `lab_excluded_payroll_calendar_year`
  `CHECK (kind = 'payroll_calendar_year'::text OR payroll_calendar_year__year IS NULL AND payroll_calendar_year__confirmed_by IS NULL AND payroll_calendar_year__confirmed_at IS NULL)`
- `lab_excluded_payroll_setting`
  `CHECK (kind = 'payroll_setting'::text OR payroll_setting__effective_from IS NULL AND payroll_setting__normal_multiplier IS NULL AND payroll_setting__rest_multiplier IS NULL AND payroll_setting__holiday_multiplier IS NULL AND payroll_setting__night_rate IS NULL AND payroll_setting__changed_by IS NULL AND payroll_setting__created_at IS NULL)`
- `lab_kind_effective_rule`
  `CHECK (kind = ANY (ARRAY['employee_pay_rate'::text, 'branch_employee_pay_rate'::text, 'payroll_setting'::text, 'operating_policy'::text, 'payroll_calendar_year'::text, 'payroll_calendar'::text]))`
- `lab_required_branch_employee_pay_rate`
  `CHECK (NOT kind = 'branch_employee_pay_rate'::text OR branch_employee_pay_rate__branch_id IS NOT NULL AND branch_employee_pay_rate__employee_id IS NOT NULL AND branch_employee_pay_rate__effective_from IS NOT NULL AND branch_employee_pay_rate__hourly_rate IS NOT NULL)`
- `lab_required_employee_pay_rate`
  `CHECK (NOT kind = 'employee_pay_rate'::text OR employee_pay_rate__id IS NOT NULL AND employee_pay_rate__employee_id IS NOT NULL AND employee_pay_rate__valid_from IS NOT NULL AND employee_pay_rate__hourly_rate IS NOT NULL AND employee_pay_rate__changed_by IS NOT NULL AND employee_pay_rate__reason IS NOT NULL AND employee_pay_rate__created_at IS NOT NULL)`
- `lab_required_operating_policy`
  `CHECK (NOT kind = 'operating_policy'::text OR operating_policy__id IS NOT NULL AND operating_policy__policy_key IS NOT NULL AND operating_policy__amount IS NOT NULL AND operating_policy__effective_from IS NOT NULL AND operating_policy__changed_at IS NOT NULL AND operating_policy__reason IS NOT NULL)`
- `lab_required_payroll_calendar`
  `CHECK (NOT kind = 'payroll_calendar'::text OR payroll_calendar__work_date IS NOT NULL AND payroll_calendar__day_kind IS NOT NULL AND payroll_calendar__description IS NOT NULL AND payroll_calendar__changed_by IS NOT NULL)`
- `lab_required_payroll_calendar_year`
  `CHECK (NOT kind = 'payroll_calendar_year'::text OR payroll_calendar_year__year IS NOT NULL AND payroll_calendar_year__confirmed_by IS NOT NULL AND payroll_calendar_year__confirmed_at IS NOT NULL)`
- `lab_required_payroll_setting`
  `CHECK (NOT kind = 'payroll_setting'::text OR payroll_setting__effective_from IS NOT NULL AND payroll_setting__normal_multiplier IS NOT NULL AND payroll_setting__rest_multiplier IS NOT NULL AND payroll_setting__holiday_multiplier IS NOT NULL AND payroll_setting__night_rate IS NOT NULL AND payroll_setting__changed_by IS NOT NULL AND payroll_setting__created_at IS NOT NULL)`
- `no_pay_rate_overlap`
  `EXCLUDE USING gist (employee_pay_rate__employee_id WITH =, daterange(employee_pay_rate__valid_from, employee_pay_rate__valid_to, '[)'::text) WITH &&) WHERE (kind = 'employee_pay_rate'::text)`
- `operating_policy_amount_check`
  `CHECK (NOT kind = 'operating_policy'::text OR operating_policy__amount >= 0::numeric)`
- `operating_policy_pkey`
  `UNIQUE (operating_policy__id)`
- `operating_policy_policy_key_check`
  `CHECK (NOT kind = 'operating_policy'::text OR (operating_policy__policy_key::text = ANY (ARRAY['NIGHT_SHIFT_PREMIUM'::character varying::text, 'PAYMENT_APPROVAL_LIMIT'::character varying::text, 'ATTENDANCE_REWARD'::character varying::text])))`
- `operating_policy_threshold_hours_check`
  `CHECK (NOT kind = 'operating_policy'::text OR
CASE
    WHEN operating_policy__policy_key::text = 'ATTENDANCE_REWARD'::text THEN operating_policy__threshold_hours IS NOT NULL AND operating_policy__threshold_hours >= 1 AND operating_policy__threshold_hours <= 744
    ELSE operating_policy__threshold_hours IS NULL
END)`
- `payroll_calendar_day_kind_check`
  `CHECK (NOT kind = 'payroll_calendar'::text OR (payroll_calendar__day_kind::text = ANY (ARRAY['HOLIDAY'::character varying::text, 'REST'::character varying::text, 'NORMAL'::character varying::text])))`
- `payroll_calendar_pkey`
  `UNIQUE (payroll_calendar__work_date)`
- `payroll_calendar_year_pkey`
  `UNIQUE (payroll_calendar_year__year)`
- `payroll_calendar_year_year_check`
  `CHECK (NOT kind = 'payroll_calendar_year'::text OR payroll_calendar_year__year >= 2000 AND payroll_calendar_year__year <= 9998)`
- `payroll_setting_holiday_multiplier_check`
  `CHECK (NOT kind = 'payroll_setting'::text OR payroll_setting__holiday_multiplier >= 0::numeric)`
- `payroll_setting_night_rate_check`
  `CHECK (NOT kind = 'payroll_setting'::text OR payroll_setting__night_rate >= 0::numeric)`
- `payroll_setting_normal_multiplier_check`
  `CHECK (NOT kind = 'payroll_setting'::text OR payroll_setting__normal_multiplier >= 0::numeric)`
- `payroll_setting_pkey`
  `UNIQUE (payroll_setting__effective_from)`
- `payroll_setting_rest_multiplier_check`
  `CHECK (NOT kind = 'payroll_setting'::text OR payroll_setting__rest_multiplier >= 0::numeric)`

## payroll_calculation

Branch submissions, payroll entries and components.

**Loại bản ghi** `branch_payroll_submission`, `payroll_component`, `payroll_entry`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `branch_payroll_submission__period_id` | `uuid` |  |
| `branch_payroll_submission__employee_id` | `uuid` |  |
| `branch_payroll_submission__branch_id` | `uuid` |  |
| `branch_payroll_submission__minutes` | `bigint` |  |
| `branch_payroll_submission__wage` | `numeric(18,0)` |  |
| `branch_payroll_submission__bonus` | `numeric(18,0)` |  |
| `branch_payroll_submission__penalty` | `numeric(18,0)` |  |
| `branch_payroll_submission__reason` | `text` |  |
| `branch_payroll_submission__source_snapshot` | `jsonb` |  |
| `branch_payroll_submission__submitted_by` | `uuid` |  |
| `branch_payroll_submission__submitted_at` | `timestamp with time zone` |  |
| `payroll_entry__id` | `uuid` |  |
| `payroll_entry__period_id` | `uuid` |  |
| `payroll_entry__employee_id` | `uuid` |  |
| `payroll_entry__gross_amount` | `numeric(18,0)` |  |
| `payroll_entry__deduction_amount` | `numeric(18,0)` |  |
| `payroll_entry__net_amount` | `numeric(18,0)` |  |
| `payroll_entry__bank_name_snapshot` | `character varying(200)` |  |
| `payroll_entry__bank_account_snapshot` | `character varying(60)` |  |
| `payroll_entry__bank_holder_snapshot` | `character varying(200)` |  |
| `payroll_entry__created_at` | `timestamp with time zone` |  |
| `payroll_entry__submitted_branch_id` | `uuid` |  |
| `payroll_component__id` | `uuid` |  |
| `payroll_component__payroll_entry_id` | `uuid` |  |
| `payroll_component__branch_id` | `uuid` |  |
| `payroll_component__attendance_id` | `uuid` |  |
| `payroll_component__pay_rate_id` | `uuid` |  |
| `payroll_component__kind` | `character varying(25)` |  |
| `payroll_component__minutes` | `integer` |  |
| `payroll_component__hourly_rate_snapshot` | `numeric(18,0)` |  |
| `payroll_component__multiplier` | `numeric(18,4)` |  |
| `payroll_component__amount` | `numeric(18,0)` |  |
| `payroll_component__calculation_snapshot` | `jsonb` |  |
| `payroll_component__reason` | `text` |  |
| `payroll_component__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX branch_payroll_submission_pkey ON gcmb_store.payroll_calculation USING btree (branch_payroll_submission__period_id, branch_payroll_submission__employee_id, branch_payroll_submission__branch_id)`
- `CREATE UNIQUE INDEX payroll_component_pkey ON gcmb_store.payroll_calculation USING btree (payroll_component__id)`
- `CREATE UNIQUE INDEX payroll_entry_period_id_employee_id_key ON gcmb_store.payroll_calculation USING btree (payroll_entry__period_id, payroll_entry__employee_id)`
- `CREATE UNIQUE INDEX payroll_entry_pkey ON gcmb_store.payroll_calculation USING btree (payroll_entry__id)`

### Khóa ngoại đi ra

- `branch_payroll_submission_branch_id_fkey`
  `FOREIGN KEY (branch_payroll_submission__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `branch_payroll_submission_employee_id_fkey`
  `FOREIGN KEY (branch_payroll_submission__employee_id) REFERENCES gcmb_store.employee(employee__id)`
- `branch_payroll_submission_period_id_fkey`
  `FOREIGN KEY (branch_payroll_submission__period_id) REFERENCES gcmb_store.period_control(payroll_period__id)`
- `branch_payroll_submission_submitted_by_fkey`
  `FOREIGN KEY (branch_payroll_submission__submitted_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `payroll_component_attendance_id_fkey`
  `FOREIGN KEY (payroll_component__attendance_id) REFERENCES gcmb_store.shift_record(attendance__id) ON DELETE RESTRICT`
- `payroll_component_branch_id_fkey`
  `FOREIGN KEY (payroll_component__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `payroll_component_pay_rate_id_fkey`
  `FOREIGN KEY (payroll_component__pay_rate_id) REFERENCES gcmb_store.effective_rule(employee_pay_rate__id) ON DELETE RESTRICT`
- `payroll_component_payroll_entry_id_fkey`
  `FOREIGN KEY (payroll_component__payroll_entry_id) REFERENCES gcmb_store.payroll_calculation(payroll_entry__id) ON DELETE RESTRICT`
- `payroll_entry_employee_id_fkey`
  `FOREIGN KEY (payroll_entry__employee_id) REFERENCES gcmb_store.employee(employee__id) ON DELETE RESTRICT`
- `payroll_entry_period_id_fkey`
  `FOREIGN KEY (payroll_entry__period_id) REFERENCES gcmb_store.period_control(payroll_period__id) ON DELETE RESTRICT`
- `payroll_entry_submitted_branch_id_fkey`
  `FOREIGN KEY (payroll_entry__submitted_branch_id) REFERENCES gcmb_store.branch(branch__id)`

### Ràng buộc khác

- `branch_payroll_submission_bonus_check`
  `CHECK (NOT kind = 'branch_payroll_submission'::text OR branch_payroll_submission__bonus >= 0::numeric)`
- `branch_payroll_submission_minutes_check`
  `CHECK (NOT kind = 'branch_payroll_submission'::text OR branch_payroll_submission__minutes >= 0)`
- `branch_payroll_submission_penalty_check`
  `CHECK (NOT kind = 'branch_payroll_submission'::text OR branch_payroll_submission__penalty >= 0::numeric)`
- `branch_payroll_submission_pkey`
  `UNIQUE (branch_payroll_submission__period_id, branch_payroll_submission__employee_id, branch_payroll_submission__branch_id)`
- `branch_payroll_submission_wage_check`
  `CHECK (NOT kind = 'branch_payroll_submission'::text OR branch_payroll_submission__wage >= 0::numeric)`
- `lab_excluded_branch_payroll_submission`
  `CHECK (kind = 'branch_payroll_submission'::text OR branch_payroll_submission__period_id IS NULL AND branch_payroll_submission__employee_id IS NULL AND branch_payroll_submission__branch_id IS NULL AND branch_payroll_submission__minutes IS NULL AND branch_payroll_submission__wage IS NULL AND branch_payroll_submission__bonus IS NULL AND branch_payroll_submission__penalty IS NULL AND branch_payroll_submission__reason IS NULL AND branch_payroll_submission__source_snapshot IS NULL AND branch_payroll_submission__submitted_by IS NULL AND branch_payroll_submission__submitted_at IS NULL)`
- `lab_excluded_payroll_component`
  `CHECK (kind = 'payroll_component'::text OR payroll_component__id IS NULL AND payroll_component__payroll_entry_id IS NULL AND payroll_component__branch_id IS NULL AND payroll_component__attendance_id IS NULL AND payroll_component__pay_rate_id IS NULL AND payroll_component__kind IS NULL AND payroll_component__minutes IS NULL AND payroll_component__hourly_rate_snapshot IS NULL AND payroll_component__multiplier IS NULL AND payroll_component__amount IS NULL AND payroll_component__calculation_snapshot IS NULL AND payroll_component__reason IS NULL AND payroll_component__created_at IS NULL)`
- `lab_excluded_payroll_entry`
  `CHECK (kind = 'payroll_entry'::text OR payroll_entry__id IS NULL AND payroll_entry__period_id IS NULL AND payroll_entry__employee_id IS NULL AND payroll_entry__gross_amount IS NULL AND payroll_entry__deduction_amount IS NULL AND payroll_entry__net_amount IS NULL AND payroll_entry__bank_name_snapshot IS NULL AND payroll_entry__bank_account_snapshot IS NULL AND payroll_entry__bank_holder_snapshot IS NULL AND payroll_entry__created_at IS NULL AND payroll_entry__submitted_branch_id IS NULL)`
- `lab_kind_payroll_calculation`
  `CHECK (kind = ANY (ARRAY['branch_payroll_submission'::text, 'payroll_entry'::text, 'payroll_component'::text]))`
- `lab_required_branch_payroll_submission`
  `CHECK (NOT kind = 'branch_payroll_submission'::text OR branch_payroll_submission__period_id IS NOT NULL AND branch_payroll_submission__employee_id IS NOT NULL AND branch_payroll_submission__branch_id IS NOT NULL AND branch_payroll_submission__minutes IS NOT NULL AND branch_payroll_submission__wage IS NOT NULL AND branch_payroll_submission__bonus IS NOT NULL AND branch_payroll_submission__penalty IS NOT NULL AND branch_payroll_submission__reason IS NOT NULL AND branch_payroll_submission__source_snapshot IS NOT NULL AND branch_payroll_submission__submitted_by IS NOT NULL AND branch_payroll_submission__submitted_at IS NOT NULL)`
- `lab_required_payroll_component`
  `CHECK (NOT kind = 'payroll_component'::text OR payroll_component__id IS NOT NULL AND payroll_component__payroll_entry_id IS NOT NULL AND payroll_component__branch_id IS NOT NULL AND payroll_component__kind IS NOT NULL AND payroll_component__minutes IS NOT NULL AND payroll_component__hourly_rate_snapshot IS NOT NULL AND payroll_component__multiplier IS NOT NULL AND payroll_component__amount IS NOT NULL AND payroll_component__calculation_snapshot IS NOT NULL AND payroll_component__reason IS NOT NULL AND payroll_component__created_at IS NOT NULL)`
- `lab_required_payroll_entry`
  `CHECK (NOT kind = 'payroll_entry'::text OR payroll_entry__id IS NOT NULL AND payroll_entry__period_id IS NOT NULL AND payroll_entry__employee_id IS NOT NULL AND payroll_entry__gross_amount IS NOT NULL AND payroll_entry__deduction_amount IS NOT NULL AND payroll_entry__net_amount IS NOT NULL AND payroll_entry__created_at IS NOT NULL)`
- `payroll_calculation_kind_not_null`
  `NOT NULL kind`
- `payroll_component_check`
  `CHECK (NOT kind = 'payroll_component'::text OR payroll_component__minutes >= 0 AND payroll_component__hourly_rate_snapshot >= 0::numeric AND payroll_component__multiplier >= 0::numeric AND payroll_component__amount >= 0::numeric)`
- `payroll_component_kind_check`
  `CHECK (NOT kind = 'payroll_component'::text OR (payroll_component__kind::text = ANY (ARRAY['BASE'::character varying::text, 'OVERTIME'::character varying::text, 'NIGHT'::character varying::text, 'ADDITION'::character varying::text, 'DEDUCTION'::character varying::text])))`
- `payroll_component_pkey`
  `UNIQUE (payroll_component__id)`
- `payroll_entry_check`
  `CHECK (NOT kind = 'payroll_entry'::text OR payroll_entry__gross_amount >= 0::numeric AND payroll_entry__deduction_amount >= 0::numeric)`
- `payroll_entry_check1`
  `CHECK (NOT kind = 'payroll_entry'::text OR payroll_entry__net_amount = (payroll_entry__gross_amount - payroll_entry__deduction_amount) AND payroll_entry__net_amount >= 0::numeric)`
- `payroll_entry_period_id_employee_id_key`
  `UNIQUE (payroll_entry__period_id, payroll_entry__employee_id)`
- `payroll_entry_pkey`
  `UNIQUE (payroll_entry__id)`

## payroll_disbursement

Salary advances, deductions, payouts, batches and proof metadata.

**Loại bản ghi** `advance_application`, `salary_advance`, `salary_payment`, `salary_payment_batch`, `salary_payment_batch_evidence`, `salary_payment_evidence`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `salary_advance__id` | `uuid` |  |
| `salary_advance__employee_id` | `uuid` |  |
| `salary_advance__period_id` | `uuid` |  |
| `salary_advance__branch_id` | `uuid` |  |
| `salary_advance__amount` | `numeric(18,0)` |  |
| `salary_advance__status` | `character varying(20)` |  |
| `salary_advance__paid_at` | `timestamp with time zone` |  |
| `salary_advance__processed_by` | `uuid` |  |
| `salary_advance__external_reference` | `character varying(200)` |  |
| `salary_advance__idempotency_key` | `character varying(100)` |  |
| `salary_advance__created_at` | `timestamp with time zone` |  |
| `advance_application__id` | `uuid` |  |
| `advance_application__advance_id` | `uuid` |  |
| `advance_application__payroll_entry_id` | `uuid` |  |
| `advance_application__amount` | `numeric(18,0)` |  |
| `advance_application__created_at` | `timestamp with time zone` |  |
| `salary_payment__id` | `uuid` |  |
| `salary_payment__payroll_entry_id` | `uuid` |  |
| `salary_payment__amount` | `numeric(18,0)` |  |
| `salary_payment__status` | `character varying(20)` |  |
| `salary_payment__paid_at` | `timestamp with time zone` |  |
| `salary_payment__external_reference` | `character varying(200)` |  |
| `salary_payment__failure_reason` | `text` |  |
| `salary_payment__processed_by` | `uuid` |  |
| `salary_payment__idempotency_key` | `character varying(100)` |  |
| `salary_payment__created_at` | `timestamp with time zone` |  |
| `salary_payment__batch_id` | `uuid` |  |
| `salary_payment_evidence__payment_id` | `uuid` |  |
| `salary_payment_evidence__object_key` | `text` |  |
| `salary_payment_evidence__original_name` | `character varying(200)` |  |
| `salary_payment_evidence__mime_type` | `character varying(100)` |  |
| `salary_payment_evidence__byte_size` | `bigint` |  |
| `salary_payment_evidence__sha256` | `character varying(64)` |  |
| `salary_payment_evidence__created_at` | `timestamp with time zone` |  |
| `salary_payment_batch__id` | `uuid` |  |
| `salary_payment_batch__payroll_period_id` | `uuid` |  |
| `salary_payment_batch__branch_id` | `uuid` |  |
| `salary_payment_batch__payment_date` | `date` |  |
| `salary_payment_batch__bank_name` | `character varying(200)` |  |
| `salary_payment_batch__external_reference` | `character varying(200)` |  |
| `salary_payment_batch__created_by` | `uuid` |  |
| `salary_payment_batch__created_at` | `timestamp with time zone` |  |
| `salary_payment_batch_evidence__batch_id` | `uuid` |  |
| `salary_payment_batch_evidence__object_key` | `text` |  |
| `salary_payment_batch_evidence__original_name` | `character varying(200)` |  |
| `salary_payment_batch_evidence__mime_type` | `character varying(100)` |  |
| `salary_payment_batch_evidence__byte_size` | `bigint` |  |
| `salary_payment_batch_evidence__sha256` | `character varying(64)` |  |
| `salary_payment_batch_evidence__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX advance_application_advance_id_key ON gcmb_store.payroll_disbursement USING btree (advance_application__advance_id)`
- `CREATE UNIQUE INDEX advance_application_pkey ON gcmb_store.payroll_disbursement USING btree (advance_application__id)`
- `CREATE UNIQUE INDEX salary_advance_idempotency_key_key ON gcmb_store.payroll_disbursement USING btree (salary_advance__idempotency_key)`
- `CREATE UNIQUE INDEX salary_advance_pkey ON gcmb_store.payroll_disbursement USING btree (salary_advance__id)`
- `CREATE UNIQUE INDEX salary_payment_batch_evidence_pkey ON gcmb_store.payroll_disbursement USING btree (salary_payment_batch_evidence__batch_id)`
- `CREATE UNIQUE INDEX salary_payment_batch_pkey ON gcmb_store.payroll_disbursement USING btree (salary_payment_batch__id)`
- `CREATE UNIQUE INDEX salary_payment_evidence_pkey ON gcmb_store.payroll_disbursement USING btree (salary_payment_evidence__payment_id)`
- `CREATE UNIQUE INDEX salary_payment_idempotency_key_key ON gcmb_store.payroll_disbursement USING btree (salary_payment__idempotency_key)`
- `CREATE UNIQUE INDEX salary_payment_pkey ON gcmb_store.payroll_disbursement USING btree (salary_payment__id)`
- `CREATE UNIQUE INDEX uq_salary_paid ON gcmb_store.payroll_disbursement USING btree (salary_payment__payroll_entry_id) WHERE ((salary_payment__status)::text = 'PAID'::text)`
- `CREATE UNIQUE INDEX uq_salary_pending ON gcmb_store.payroll_disbursement USING btree (salary_payment__payroll_entry_id) WHERE ((salary_payment__status)::text = 'PENDING'::text)`

### Khóa ngoại đi ra

- `advance_application_advance_id_fkey`
  `FOREIGN KEY (advance_application__advance_id) REFERENCES gcmb_store.payroll_disbursement(salary_advance__id) ON DELETE RESTRICT`
- `advance_application_payroll_entry_id_fkey`
  `FOREIGN KEY (advance_application__payroll_entry_id) REFERENCES gcmb_store.payroll_calculation(payroll_entry__id) ON DELETE RESTRICT`
- `salary_advance_branch_id_fkey`
  `FOREIGN KEY (salary_advance__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `salary_advance_employee_id_fkey`
  `FOREIGN KEY (salary_advance__employee_id) REFERENCES gcmb_store.employee(employee__id) ON DELETE RESTRICT`
- `salary_advance_period_id_fkey`
  `FOREIGN KEY (salary_advance__period_id) REFERENCES gcmb_store.period_control(payroll_period__id) ON DELETE RESTRICT`
- `salary_advance_processed_by_fkey`
  `FOREIGN KEY (salary_advance__processed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `salary_payment_batch_branch_id_fkey`
  `FOREIGN KEY (salary_payment_batch__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `salary_payment_batch_created_by_fkey`
  `FOREIGN KEY (salary_payment_batch__created_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `salary_payment_batch_evidence_batch_id_fkey`
  `FOREIGN KEY (salary_payment_batch_evidence__batch_id) REFERENCES gcmb_store.payroll_disbursement(salary_payment_batch__id) ON DELETE RESTRICT`
- `salary_payment_batch_id_fkey`
  `FOREIGN KEY (salary_payment__batch_id) REFERENCES gcmb_store.payroll_disbursement(salary_payment_batch__id)`
- `salary_payment_batch_payroll_period_id_fkey`
  `FOREIGN KEY (salary_payment_batch__payroll_period_id) REFERENCES gcmb_store.period_control(payroll_period__id)`
- `salary_payment_evidence_payment_id_fkey`
  `FOREIGN KEY (salary_payment_evidence__payment_id) REFERENCES gcmb_store.payroll_disbursement(salary_payment__id) ON DELETE RESTRICT`
- `salary_payment_payroll_entry_id_fkey`
  `FOREIGN KEY (salary_payment__payroll_entry_id) REFERENCES gcmb_store.payroll_calculation(payroll_entry__id) ON DELETE RESTRICT`
- `salary_payment_processed_by_fkey`
  `FOREIGN KEY (salary_payment__processed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `advance_application_advance_id_key`
  `UNIQUE (advance_application__advance_id)`
- `advance_application_amount_check`
  `CHECK (NOT kind = 'advance_application'::text OR advance_application__amount > 0::numeric)`
- `advance_application_pkey`
  `UNIQUE (advance_application__id)`
- `lab_excluded_advance_application`
  `CHECK (kind = 'advance_application'::text OR advance_application__id IS NULL AND advance_application__advance_id IS NULL AND advance_application__payroll_entry_id IS NULL AND advance_application__amount IS NULL AND advance_application__created_at IS NULL)`
- `lab_excluded_salary_advance`
  `CHECK (kind = 'salary_advance'::text OR salary_advance__id IS NULL AND salary_advance__employee_id IS NULL AND salary_advance__period_id IS NULL AND salary_advance__branch_id IS NULL AND salary_advance__amount IS NULL AND salary_advance__status IS NULL AND salary_advance__paid_at IS NULL AND salary_advance__processed_by IS NULL AND salary_advance__external_reference IS NULL AND salary_advance__idempotency_key IS NULL AND salary_advance__created_at IS NULL)`
- `lab_excluded_salary_payment`
  `CHECK (kind = 'salary_payment'::text OR salary_payment__id IS NULL AND salary_payment__payroll_entry_id IS NULL AND salary_payment__amount IS NULL AND salary_payment__status IS NULL AND salary_payment__paid_at IS NULL AND salary_payment__external_reference IS NULL AND salary_payment__failure_reason IS NULL AND salary_payment__processed_by IS NULL AND salary_payment__idempotency_key IS NULL AND salary_payment__created_at IS NULL AND salary_payment__batch_id IS NULL)`
- `lab_excluded_salary_payment_batch`
  `CHECK (kind = 'salary_payment_batch'::text OR salary_payment_batch__id IS NULL AND salary_payment_batch__payroll_period_id IS NULL AND salary_payment_batch__branch_id IS NULL AND salary_payment_batch__payment_date IS NULL AND salary_payment_batch__bank_name IS NULL AND salary_payment_batch__external_reference IS NULL AND salary_payment_batch__created_by IS NULL AND salary_payment_batch__created_at IS NULL)`
- `lab_excluded_salary_payment_batch_evidence`
  `CHECK (kind = 'salary_payment_batch_evidence'::text OR salary_payment_batch_evidence__batch_id IS NULL AND salary_payment_batch_evidence__object_key IS NULL AND salary_payment_batch_evidence__original_name IS NULL AND salary_payment_batch_evidence__mime_type IS NULL AND salary_payment_batch_evidence__byte_size IS NULL AND salary_payment_batch_evidence__sha256 IS NULL AND salary_payment_batch_evidence__created_at IS NULL)`
- `lab_excluded_salary_payment_evidence`
  `CHECK (kind = 'salary_payment_evidence'::text OR salary_payment_evidence__payment_id IS NULL AND salary_payment_evidence__object_key IS NULL AND salary_payment_evidence__original_name IS NULL AND salary_payment_evidence__mime_type IS NULL AND salary_payment_evidence__byte_size IS NULL AND salary_payment_evidence__sha256 IS NULL AND salary_payment_evidence__created_at IS NULL)`
- `lab_kind_payroll_disbursement`
  `CHECK (kind = ANY (ARRAY['salary_advance'::text, 'advance_application'::text, 'salary_payment'::text, 'salary_payment_evidence'::text, 'salary_payment_batch'::text, 'salary_payment_batch_evidence'::text]))`
- `lab_required_advance_application`
  `CHECK (NOT kind = 'advance_application'::text OR advance_application__id IS NOT NULL AND advance_application__advance_id IS NOT NULL AND advance_application__payroll_entry_id IS NOT NULL AND advance_application__amount IS NOT NULL AND advance_application__created_at IS NOT NULL)`
- `lab_required_salary_advance`
  `CHECK (NOT kind = 'salary_advance'::text OR salary_advance__id IS NOT NULL AND salary_advance__employee_id IS NOT NULL AND salary_advance__period_id IS NOT NULL AND salary_advance__branch_id IS NOT NULL AND salary_advance__amount IS NOT NULL AND salary_advance__status IS NOT NULL AND salary_advance__processed_by IS NOT NULL AND salary_advance__idempotency_key IS NOT NULL AND salary_advance__created_at IS NOT NULL)`
- `lab_required_salary_payment`
  `CHECK (NOT kind = 'salary_payment'::text OR salary_payment__id IS NOT NULL AND salary_payment__payroll_entry_id IS NOT NULL AND salary_payment__amount IS NOT NULL AND salary_payment__status IS NOT NULL AND salary_payment__processed_by IS NOT NULL AND salary_payment__idempotency_key IS NOT NULL AND salary_payment__created_at IS NOT NULL)`
- `lab_required_salary_payment_batch`
  `CHECK (NOT kind = 'salary_payment_batch'::text OR salary_payment_batch__id IS NOT NULL AND salary_payment_batch__payroll_period_id IS NOT NULL AND salary_payment_batch__branch_id IS NOT NULL AND salary_payment_batch__payment_date IS NOT NULL AND salary_payment_batch__created_by IS NOT NULL AND salary_payment_batch__created_at IS NOT NULL)`
- `lab_required_salary_payment_batch_evidence`
  `CHECK (NOT kind = 'salary_payment_batch_evidence'::text OR salary_payment_batch_evidence__batch_id IS NOT NULL AND salary_payment_batch_evidence__object_key IS NOT NULL AND salary_payment_batch_evidence__original_name IS NOT NULL AND salary_payment_batch_evidence__mime_type IS NOT NULL AND salary_payment_batch_evidence__byte_size IS NOT NULL AND salary_payment_batch_evidence__sha256 IS NOT NULL AND salary_payment_batch_evidence__created_at IS NOT NULL)`
- `lab_required_salary_payment_evidence`
  `CHECK (NOT kind = 'salary_payment_evidence'::text OR salary_payment_evidence__payment_id IS NOT NULL AND salary_payment_evidence__object_key IS NOT NULL AND salary_payment_evidence__original_name IS NOT NULL AND salary_payment_evidence__mime_type IS NOT NULL AND salary_payment_evidence__byte_size IS NOT NULL AND salary_payment_evidence__sha256 IS NOT NULL AND salary_payment_evidence__created_at IS NOT NULL)`
- `payroll_disbursement_kind_not_null`
  `NOT NULL kind`
- `salary_advance_amount_check`
  `CHECK (NOT kind = 'salary_advance'::text OR salary_advance__amount > 0::numeric)`
- `salary_advance_check`
  `CHECK (NOT kind = 'salary_advance'::text OR salary_advance__status::text <> 'PAID'::text OR salary_advance__paid_at IS NOT NULL)`
- `salary_advance_idempotency_key_key`
  `UNIQUE (salary_advance__idempotency_key)`
- `salary_advance_pkey`
  `UNIQUE (salary_advance__id)`
- `salary_advance_status_check`
  `CHECK (NOT kind = 'salary_advance'::text OR (salary_advance__status::text = ANY (ARRAY['PENDING'::character varying::text, 'PAID'::character varying::text, 'FAILED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `salary_payment_amount_check`
  `CHECK (NOT kind = 'salary_payment'::text OR salary_payment__amount > 0::numeric)`
- `salary_payment_batch_evidence_byte_size_check`
  `CHECK (NOT kind = 'salary_payment_batch_evidence'::text OR salary_payment_batch_evidence__byte_size > 0 AND salary_payment_batch_evidence__byte_size <= 20000000)`
- `salary_payment_batch_evidence_pkey`
  `UNIQUE (salary_payment_batch_evidence__batch_id)`
- `salary_payment_batch_pkey`
  `UNIQUE (salary_payment_batch__id)`
- `salary_payment_check`
  `CHECK (NOT kind = 'salary_payment'::text OR salary_payment__status::text <> 'PAID'::text OR salary_payment__paid_at IS NOT NULL)`
- `salary_payment_evidence_byte_size_check`
  `CHECK (NOT kind = 'salary_payment_evidence'::text OR salary_payment_evidence__byte_size > 0 AND salary_payment_evidence__byte_size <= 20000000)`
- `salary_payment_evidence_pkey`
  `UNIQUE (salary_payment_evidence__payment_id)`
- `salary_payment_idempotency_key_key`
  `UNIQUE (salary_payment__idempotency_key)`
- `salary_payment_pkey`
  `UNIQUE (salary_payment__id)`
- `salary_payment_status_check`
  `CHECK (NOT kind = 'salary_payment'::text OR (salary_payment__status::text = ANY (ARRAY['PENDING'::character varying::text, 'PAID'::character varying::text, 'FAILED'::character varying::text])))`

## financial_account

Operating cash and bank accounts.

**Loại bản ghi** `financial_account`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `financial_account__id` | `uuid` |  |
| `financial_account__code` | `character varying(60)` |  |
| `financial_account__name` | `character varying(200)` |  |
| `financial_account__kind` | `character varying(25)` |  |
| `financial_account__branch_id` | `uuid` |  |
| `financial_account__bank_name` | `character varying(200)` |  |
| `financial_account__bank_account_number` | `character varying(60)` |  |
| `financial_account__account_holder` | `character varying(200)` |  |
| `financial_account__active` | `boolean` |  |
| `financial_account__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX financial_account_code_key ON gcmb_store.financial_account USING btree (financial_account__code)`
- `CREATE UNIQUE INDEX financial_account_pkey ON gcmb_store.financial_account USING btree (financial_account__id)`

### Khóa ngoại đi ra

- `financial_account_branch_id_fkey`
  `FOREIGN KEY (financial_account__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `financial_account_check`
  `CHECK (NOT kind = 'financial_account'::text OR (financial_account__kind::text <> ALL (ARRAY['BRANCH_FUND'::character varying::text, 'CASH_DRAWER'::character varying::text])) OR financial_account__branch_id IS NOT NULL)`
- `financial_account_code_key`
  `UNIQUE (financial_account__code)`
- `financial_account_kind_check`
  `CHECK (NOT kind = 'financial_account'::text OR (financial_account__kind::text = ANY (ARRAY['CENTRAL_FUND'::character varying::text, 'BRANCH_FUND'::character varying::text, 'CASH_DRAWER'::character varying::text, 'BANK'::character varying::text])))`
- `financial_account_kind_not_null`
  `NOT NULL kind`
- `financial_account_pkey`
  `UNIQUE (financial_account__id)`
- `lab_excluded_financial_account`
  `CHECK (kind = 'financial_account'::text OR financial_account__id IS NULL AND financial_account__code IS NULL AND financial_account__name IS NULL AND financial_account__kind IS NULL AND financial_account__branch_id IS NULL AND financial_account__bank_name IS NULL AND financial_account__bank_account_number IS NULL AND financial_account__account_holder IS NULL AND financial_account__active IS NULL AND financial_account__created_at IS NULL)`
- `lab_kind_financial_account`
  `CHECK (kind = 'financial_account'::text)`
- `lab_required_financial_account`
  `CHECK (NOT kind = 'financial_account'::text OR financial_account__id IS NOT NULL AND financial_account__code IS NOT NULL AND financial_account__name IS NOT NULL AND financial_account__kind IS NOT NULL AND financial_account__active IS NOT NULL AND financial_account__created_at IS NOT NULL)`

## bank_transaction

Incoming bank events and exception resolution.

**Loại bản ghi** `bank_transaction`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `bank_transaction__id` | `uuid` |  |
| `bank_transaction__account_id` | `uuid` |  |
| `bank_transaction__provider` | `character varying(30)` |  |
| `bank_transaction__external_id` | `character varying(120)` |  |
| `bank_transaction__direction` | `character varying(10)` |  |
| `bank_transaction__amount` | `numeric(18,0)` |  |
| `bank_transaction__transfer_content` | `text` |  |
| `bank_transaction__occurred_at` | `timestamp with time zone` |  |
| `bank_transaction__match_status` | `character varying(20)` |  |
| `bank_transaction__raw_payload` | `jsonb` |  |
| `bank_transaction__created_at` | `timestamp with time zone` |  |
| `bank_transaction__exception_reason` | `character varying(40)` |  |
| `bank_transaction__resolution_status` | `character varying(20)` |  |
| `bank_transaction__resolved_at` | `timestamp with time zone` |  |
| `bank_transaction__resolved_by` | `uuid` |  |
| `bank_transaction__resolution_note` | `character varying(1000)` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX bank_transaction_pkey ON gcmb_store.bank_transaction USING btree (bank_transaction__id)`
- `CREATE UNIQUE INDEX bank_transaction_provider_account_id_external_id_key ON gcmb_store.bank_transaction USING btree (bank_transaction__provider, bank_transaction__account_id, bank_transaction__external_id)`

### Khóa ngoại đi ra

- `bank_transaction_account_id_fkey`
  `FOREIGN KEY (bank_transaction__account_id) REFERENCES gcmb_store.financial_account(financial_account__id) ON DELETE RESTRICT`
- `bank_transaction_resolved_by_fkey`
  `FOREIGN KEY (bank_transaction__resolved_by) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `bank_transaction_amount_check`
  `CHECK (NOT kind = 'bank_transaction'::text OR bank_transaction__amount > 0::numeric)`
- `bank_transaction_direction_check`
  `CHECK (NOT kind = 'bank_transaction'::text OR (bank_transaction__direction::text = ANY (ARRAY['IN'::character varying::text, 'OUT'::character varying::text])))`
- `bank_transaction_kind_not_null`
  `NOT NULL kind`
- `bank_transaction_match_status_check`
  `CHECK (NOT kind = 'bank_transaction'::text OR (bank_transaction__match_status::text = ANY (ARRAY['UNMATCHED'::character varying::text, 'MATCHED'::character varying::text, 'EXCEPTION'::character varying::text])))`
- `bank_transaction_pkey`
  `UNIQUE (bank_transaction__id)`
- `bank_transaction_provider_account_id_external_id_key`
  `UNIQUE (bank_transaction__provider, bank_transaction__account_id, bank_transaction__external_id)`
- `bank_transaction_resolution_status_check`
  `CHECK (NOT kind = 'bank_transaction'::text OR (bank_transaction__resolution_status::text = ANY (ARRAY['UNRESOLVED'::character varying::text, 'RESOLVED'::character varying::text])))`
- `lab_excluded_bank_transaction`
  `CHECK (kind = 'bank_transaction'::text OR bank_transaction__id IS NULL AND bank_transaction__account_id IS NULL AND bank_transaction__provider IS NULL AND bank_transaction__external_id IS NULL AND bank_transaction__direction IS NULL AND bank_transaction__amount IS NULL AND bank_transaction__transfer_content IS NULL AND bank_transaction__occurred_at IS NULL AND bank_transaction__match_status IS NULL AND bank_transaction__raw_payload IS NULL AND bank_transaction__created_at IS NULL AND bank_transaction__exception_reason IS NULL AND bank_transaction__resolution_status IS NULL AND bank_transaction__resolved_at IS NULL AND bank_transaction__resolved_by IS NULL AND bank_transaction__resolution_note IS NULL)`
- `lab_kind_bank_transaction`
  `CHECK (kind = 'bank_transaction'::text)`
- `lab_required_bank_transaction`
  `CHECK (NOT kind = 'bank_transaction'::text OR bank_transaction__id IS NOT NULL AND bank_transaction__account_id IS NOT NULL AND bank_transaction__provider IS NOT NULL AND bank_transaction__external_id IS NOT NULL AND bank_transaction__direction IS NOT NULL AND bank_transaction__amount IS NOT NULL AND bank_transaction__transfer_content IS NOT NULL AND bank_transaction__occurred_at IS NOT NULL AND bank_transaction__match_status IS NOT NULL AND bank_transaction__raw_payload IS NOT NULL AND bank_transaction__created_at IS NOT NULL AND bank_transaction__resolution_status IS NOT NULL)`
- `sepay_exception_resolution_complete`
  `CHECK (NOT kind = 'bank_transaction'::text OR bank_transaction__resolution_status::text = 'UNRESOLVED'::text AND bank_transaction__resolved_at IS NULL AND bank_transaction__resolved_by IS NULL AND bank_transaction__resolution_note IS NULL OR bank_transaction__resolution_status::text = 'RESOLVED'::text AND bank_transaction__resolved_at IS NOT NULL AND bank_transaction__resolved_by IS NOT NULL AND bank_transaction__resolution_note IS NOT NULL AND length(TRIM(BOTH FROM bank_transaction__resolution_note)) > 0)`

## cash_closing_record

Daily cash balances, reports, versions, reconciliation and evidence.

**Loại bản ghi** `cash_closing_evidence`, `cash_closing_handover`, `cash_closing_report`, `cash_closing_report_revision`, `cash_closing_revision_evidence`, `cash_reconciliation`, `daily_cash_closing`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `daily_cash_closing__id` | `uuid` |  |
| `daily_cash_closing__branch_id` | `uuid` |  |
| `daily_cash_closing__account_id` | `uuid` |  |
| `daily_cash_closing__business_date` | `date` |  |
| `daily_cash_closing__opening_amount` | `numeric(18,0)` |  |
| `daily_cash_closing__cash_in` | `numeric(18,0)` |  |
| `daily_cash_closing__cash_out` | `numeric(18,0)` |  |
| `daily_cash_closing__expected_closing` | `numeric(18,0)` |  |
| `daily_cash_closing__actual_closing` | `numeric(18,0)` |  |
| `daily_cash_closing__variance` | `numeric(18,0)` |  |
| `daily_cash_closing__explanation` | `text` |  |
| `daily_cash_closing__status` | `character varying(20)` |  |
| `daily_cash_closing__submitted_by` | `uuid` |  |
| `daily_cash_closing__submitted_at` | `timestamp with time zone` |  |
| `daily_cash_closing__created_at` | `timestamp with time zone` |  |
| `daily_cash_closing__source_snapshot` | `jsonb` |  |
| `cash_closing_report__closing_id` | `uuid` |  |
| `cash_closing_report__revision` | `integer` |  |
| `cash_closing_report__state` | `character varying(25)` |  |
| `cash_closing_report_revision__closing_id` | `uuid` |  |
| `cash_closing_report_revision__revision` | `integer` |  |
| `cash_closing_report_revision__payload` | `jsonb` |  |
| `cash_closing_report_revision__submitted_by` | `uuid` |  |
| `cash_closing_report_revision__submitted_at` | `timestamp with time zone` |  |
| `cash_reconciliation__id` | `uuid` |  |
| `cash_reconciliation__closing_id` | `uuid` |  |
| `cash_reconciliation__reviewed_by` | `uuid` |  |
| `cash_reconciliation__decision` | `character varying(25)` |  |
| `cash_reconciliation__note` | `text` |  |
| `cash_reconciliation__created_at` | `timestamp with time zone` |  |
| `cash_closing_handover__closing_id` | `uuid` |  |
| `cash_closing_handover__account_id` | `uuid` |  |
| `cash_closing_handover__requested_by` | `uuid` |  |
| `cash_closing_handover__requested_at` | `timestamp with time zone` |  |
| `cash_closing_handover__received_by` | `uuid` |  |
| `cash_closing_handover__received_at` | `timestamp with time zone` |  |
| `cash_closing_evidence__closing_id` | `uuid` |  |
| `cash_closing_evidence__original_name` | `character varying(200)` |  |
| `cash_closing_evidence__mime_type` | `character varying(100)` |  |
| `cash_closing_evidence__object_key` | `character varying(200)` |  |
| `cash_closing_revision_evidence__closing_id` | `uuid` |  |
| `cash_closing_revision_evidence__revision` | `integer` |  |
| `cash_closing_revision_evidence__original_name` | `character varying(200)` |  |
| `cash_closing_revision_evidence__mime_type` | `character varying(100)` |  |
| `cash_closing_revision_evidence__object_key` | `character varying(200)` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX cash_closing_evidence_pkey ON gcmb_store.cash_closing_record USING btree (cash_closing_evidence__closing_id)`
- `CREATE UNIQUE INDEX cash_closing_handover_pkey ON gcmb_store.cash_closing_record USING btree (cash_closing_handover__closing_id)`
- `CREATE UNIQUE INDEX cash_closing_report_pkey ON gcmb_store.cash_closing_record USING btree (cash_closing_report__closing_id)`
- `CREATE UNIQUE INDEX cash_closing_report_revision_pkey ON gcmb_store.cash_closing_record USING btree (cash_closing_report_revision__closing_id, cash_closing_report_revision__revision)`
- `CREATE UNIQUE INDEX cash_closing_revision_evidence_pkey ON gcmb_store.cash_closing_record USING btree (cash_closing_revision_evidence__closing_id, cash_closing_revision_evidence__revision)`
- `CREATE UNIQUE INDEX cash_reconciliation_pkey ON gcmb_store.cash_closing_record USING btree (cash_reconciliation__id)`
- `CREATE UNIQUE INDEX daily_cash_closing_account_id_business_date_key ON gcmb_store.cash_closing_record USING btree (daily_cash_closing__account_id, daily_cash_closing__business_date)`
- `CREATE UNIQUE INDEX daily_cash_closing_pkey ON gcmb_store.cash_closing_record USING btree (daily_cash_closing__id)`
- `CREATE UNIQUE INDEX one_pending_cash_handover ON gcmb_store.cash_closing_record USING btree (cash_closing_handover__account_id) WHERE (cash_closing_handover__received_at IS NULL)`

### Khóa ngoại đi ra

- `cash_closing_evidence_closing_id_fkey`
  `FOREIGN KEY (cash_closing_evidence__closing_id) REFERENCES gcmb_store.cash_closing_record(daily_cash_closing__id)`
- `cash_closing_handover_account_id_fkey`
  `FOREIGN KEY (cash_closing_handover__account_id) REFERENCES gcmb_store.financial_account(financial_account__id)`
- `cash_closing_handover_closing_id_fkey`
  `FOREIGN KEY (cash_closing_handover__closing_id) REFERENCES gcmb_store.cash_closing_record(daily_cash_closing__id)`
- `cash_closing_handover_received_by_fkey`
  `FOREIGN KEY (cash_closing_handover__received_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `cash_closing_handover_requested_by_fkey`
  `FOREIGN KEY (cash_closing_handover__requested_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `cash_closing_report_closing_id_fkey`
  `FOREIGN KEY (cash_closing_report__closing_id) REFERENCES gcmb_store.cash_closing_record(daily_cash_closing__id)`
- `cash_closing_report_closing_id_revision_fkey`
  `FOREIGN KEY (cash_closing_report__closing_id, cash_closing_report__revision) REFERENCES gcmb_store.cash_closing_record(cash_closing_report_revision__closing_id, cash_closing_report_revision__revision)`
- `cash_closing_report_revision_closing_id_fkey`
  `FOREIGN KEY (cash_closing_report_revision__closing_id) REFERENCES gcmb_store.cash_closing_record(daily_cash_closing__id)`
- `cash_closing_report_revision_submitted_by_fkey`
  `FOREIGN KEY (cash_closing_report_revision__submitted_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `cash_closing_revision_evidence_closing_id_revision_fkey`
  `FOREIGN KEY (cash_closing_revision_evidence__closing_id, cash_closing_revision_evidence__revision) REFERENCES gcmb_store.cash_closing_record(cash_closing_report_revision__closing_id, cash_closing_report_revision__revision)`
- `cash_reconciliation_closing_id_fkey`
  `FOREIGN KEY (cash_reconciliation__closing_id) REFERENCES gcmb_store.cash_closing_record(daily_cash_closing__id) ON DELETE RESTRICT`
- `cash_reconciliation_reviewed_by_fkey`
  `FOREIGN KEY (cash_reconciliation__reviewed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `daily_cash_closing_account_id_fkey`
  `FOREIGN KEY (daily_cash_closing__account_id) REFERENCES gcmb_store.financial_account(financial_account__id) ON DELETE RESTRICT`
- `daily_cash_closing_branch_id_fkey`
  `FOREIGN KEY (daily_cash_closing__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `daily_cash_closing_submitted_by_fkey`
  `FOREIGN KEY (daily_cash_closing__submitted_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `cash_closing_evidence_pkey`
  `UNIQUE (cash_closing_evidence__closing_id)`
- `cash_closing_handover_check`
  `CHECK (NOT kind = 'cash_closing_handover'::text OR (cash_closing_handover__received_by IS NULL) = (cash_closing_handover__received_at IS NULL))`
- `cash_closing_handover_check1`
  `CHECK (NOT kind = 'cash_closing_handover'::text OR cash_closing_handover__received_at IS NULL OR cash_closing_handover__received_at >= cash_closing_handover__requested_at)`
- `cash_closing_handover_pkey`
  `UNIQUE (cash_closing_handover__closing_id)`
- `cash_closing_record_kind_not_null`
  `NOT NULL kind`
- `cash_closing_report_pkey`
  `UNIQUE (cash_closing_report__closing_id)`
- `cash_closing_report_revision_pkey`
  `UNIQUE (cash_closing_report_revision__closing_id, cash_closing_report_revision__revision)`
- `cash_closing_report_revision_revision_check`
  `CHECK (NOT kind = 'cash_closing_report_revision'::text OR cash_closing_report_revision__revision > 0)`
- `cash_closing_report_state_check`
  `CHECK (NOT kind = 'cash_closing_report'::text OR (cash_closing_report__state::text = ANY (ARRAY['SUBMITTED'::character varying::text, 'NEEDS_EXPLANATION'::character varying::text, 'RECONCILED'::character varying::text])))`
- `cash_closing_revision_evidence_pkey`
  `UNIQUE (cash_closing_revision_evidence__closing_id, cash_closing_revision_evidence__revision)`
- `cash_reconciliation_decision_check`
  `CHECK (NOT kind = 'cash_reconciliation'::text OR (cash_reconciliation__decision::text = ANY (ARRAY['NEEDS_EXPLANATION'::character varying::text, 'RECONCILED'::character varying::text])))`
- `cash_reconciliation_pkey`
  `UNIQUE (cash_reconciliation__id)`
- `daily_cash_closing_account_id_business_date_key`
  `UNIQUE (daily_cash_closing__account_id, daily_cash_closing__business_date)`
- `daily_cash_closing_check`
  `CHECK (NOT kind = 'daily_cash_closing'::text OR daily_cash_closing__opening_amount >= 0::numeric AND daily_cash_closing__cash_in >= 0::numeric AND daily_cash_closing__cash_out >= 0::numeric AND daily_cash_closing__actual_closing >= 0::numeric)`
- `daily_cash_closing_check1`
  `CHECK (NOT kind = 'daily_cash_closing'::text OR daily_cash_closing__expected_closing = (daily_cash_closing__opening_amount + daily_cash_closing__cash_in - daily_cash_closing__cash_out))`
- `daily_cash_closing_check2`
  `CHECK (NOT kind = 'daily_cash_closing'::text OR daily_cash_closing__variance = (daily_cash_closing__actual_closing - daily_cash_closing__expected_closing))`
- `daily_cash_closing_check3`
  `CHECK (NOT kind = 'daily_cash_closing'::text OR daily_cash_closing__status::text <> 'RECONCILED'::text OR daily_cash_closing__variance = 0::numeric OR length(TRIM(BOTH FROM daily_cash_closing__explanation)) > 0)`
- `daily_cash_closing_pkey`
  `UNIQUE (daily_cash_closing__id)`
- `daily_cash_closing_status_check`
  `CHECK (NOT kind = 'daily_cash_closing'::text OR (daily_cash_closing__status::text = ANY (ARRAY['DRAFT'::character varying::text, 'SUBMITTED'::character varying::text, 'RECONCILED'::character varying::text])))`
- `explained_reconciled_variance`
  `CHECK (NOT kind = 'daily_cash_closing'::text OR daily_cash_closing__status::text <> 'RECONCILED'::text OR daily_cash_closing__variance = 0::numeric OR COALESCE(length(TRIM(BOTH FROM daily_cash_closing__explanation)), 0) > 0)`
- `lab_excluded_cash_closing_evidence`
  `CHECK (kind = 'cash_closing_evidence'::text OR cash_closing_evidence__closing_id IS NULL AND cash_closing_evidence__original_name IS NULL AND cash_closing_evidence__mime_type IS NULL AND cash_closing_evidence__object_key IS NULL)`
- `lab_excluded_cash_closing_handover`
  `CHECK (kind = 'cash_closing_handover'::text OR cash_closing_handover__closing_id IS NULL AND cash_closing_handover__account_id IS NULL AND cash_closing_handover__requested_by IS NULL AND cash_closing_handover__requested_at IS NULL AND cash_closing_handover__received_by IS NULL AND cash_closing_handover__received_at IS NULL)`
- `lab_excluded_cash_closing_report`
  `CHECK (kind = 'cash_closing_report'::text OR cash_closing_report__closing_id IS NULL AND cash_closing_report__revision IS NULL AND cash_closing_report__state IS NULL)`
- `lab_excluded_cash_closing_report_revision`
  `CHECK (kind = 'cash_closing_report_revision'::text OR cash_closing_report_revision__closing_id IS NULL AND cash_closing_report_revision__revision IS NULL AND cash_closing_report_revision__payload IS NULL AND cash_closing_report_revision__submitted_by IS NULL AND cash_closing_report_revision__submitted_at IS NULL)`
- `lab_excluded_cash_closing_revision_evidence`
  `CHECK (kind = 'cash_closing_revision_evidence'::text OR cash_closing_revision_evidence__closing_id IS NULL AND cash_closing_revision_evidence__revision IS NULL AND cash_closing_revision_evidence__original_name IS NULL AND cash_closing_revision_evidence__mime_type IS NULL AND cash_closing_revision_evidence__object_key IS NULL)`
- `lab_excluded_cash_reconciliation`
  `CHECK (kind = 'cash_reconciliation'::text OR cash_reconciliation__id IS NULL AND cash_reconciliation__closing_id IS NULL AND cash_reconciliation__reviewed_by IS NULL AND cash_reconciliation__decision IS NULL AND cash_reconciliation__note IS NULL AND cash_reconciliation__created_at IS NULL)`
- `lab_excluded_daily_cash_closing`
  `CHECK (kind = 'daily_cash_closing'::text OR daily_cash_closing__id IS NULL AND daily_cash_closing__branch_id IS NULL AND daily_cash_closing__account_id IS NULL AND daily_cash_closing__business_date IS NULL AND daily_cash_closing__opening_amount IS NULL AND daily_cash_closing__cash_in IS NULL AND daily_cash_closing__cash_out IS NULL AND daily_cash_closing__expected_closing IS NULL AND daily_cash_closing__actual_closing IS NULL AND daily_cash_closing__variance IS NULL AND daily_cash_closing__explanation IS NULL AND daily_cash_closing__status IS NULL AND daily_cash_closing__submitted_by IS NULL AND daily_cash_closing__submitted_at IS NULL AND daily_cash_closing__created_at IS NULL AND daily_cash_closing__source_snapshot IS NULL)`
- `lab_kind_cash_closing_record`
  `CHECK (kind = ANY (ARRAY['daily_cash_closing'::text, 'cash_closing_report'::text, 'cash_closing_report_revision'::text, 'cash_reconciliation'::text, 'cash_closing_handover'::text, 'cash_closing_evidence'::text, 'cash_closing_revision_evidence'::text]))`
- `lab_required_cash_closing_evidence`
  `CHECK (NOT kind = 'cash_closing_evidence'::text OR cash_closing_evidence__closing_id IS NOT NULL AND cash_closing_evidence__original_name IS NOT NULL AND cash_closing_evidence__mime_type IS NOT NULL AND cash_closing_evidence__object_key IS NOT NULL)`
- `lab_required_cash_closing_handover`
  `CHECK (NOT kind = 'cash_closing_handover'::text OR cash_closing_handover__closing_id IS NOT NULL AND cash_closing_handover__account_id IS NOT NULL AND cash_closing_handover__requested_by IS NOT NULL AND cash_closing_handover__requested_at IS NOT NULL)`
- `lab_required_cash_closing_report`
  `CHECK (NOT kind = 'cash_closing_report'::text OR cash_closing_report__closing_id IS NOT NULL AND cash_closing_report__revision IS NOT NULL AND cash_closing_report__state IS NOT NULL)`
- `lab_required_cash_closing_report_revision`
  `CHECK (NOT kind = 'cash_closing_report_revision'::text OR cash_closing_report_revision__closing_id IS NOT NULL AND cash_closing_report_revision__revision IS NOT NULL AND cash_closing_report_revision__payload IS NOT NULL AND cash_closing_report_revision__submitted_by IS NOT NULL AND cash_closing_report_revision__submitted_at IS NOT NULL)`
- `lab_required_cash_closing_revision_evidence`
  `CHECK (NOT kind = 'cash_closing_revision_evidence'::text OR cash_closing_revision_evidence__closing_id IS NOT NULL AND cash_closing_revision_evidence__revision IS NOT NULL AND cash_closing_revision_evidence__original_name IS NOT NULL AND cash_closing_revision_evidence__mime_type IS NOT NULL AND cash_closing_revision_evidence__object_key IS NOT NULL)`
- `lab_required_cash_reconciliation`
  `CHECK (NOT kind = 'cash_reconciliation'::text OR cash_reconciliation__id IS NOT NULL AND cash_reconciliation__closing_id IS NOT NULL AND cash_reconciliation__reviewed_by IS NOT NULL AND cash_reconciliation__decision IS NOT NULL AND cash_reconciliation__note IS NOT NULL AND cash_reconciliation__created_at IS NOT NULL)`
- `lab_required_daily_cash_closing`
  `CHECK (NOT kind = 'daily_cash_closing'::text OR daily_cash_closing__id IS NOT NULL AND daily_cash_closing__branch_id IS NOT NULL AND daily_cash_closing__account_id IS NOT NULL AND daily_cash_closing__business_date IS NOT NULL AND daily_cash_closing__opening_amount IS NOT NULL AND daily_cash_closing__cash_in IS NOT NULL AND daily_cash_closing__cash_out IS NOT NULL AND daily_cash_closing__expected_closing IS NOT NULL AND daily_cash_closing__actual_closing IS NOT NULL AND daily_cash_closing__variance IS NOT NULL AND daily_cash_closing__status IS NOT NULL AND daily_cash_closing__submitted_by IS NOT NULL AND daily_cash_closing__created_at IS NOT NULL AND daily_cash_closing__source_snapshot IS NOT NULL)`

## drawer_operation

Drawer replenishment, remittances and shift cash dispatch/receipt.

**Loại bản ghi** `cash_drawer_funding`, `cash_drawer_remittance`, `shift_cash_dispatch`, `shift_cash_handover`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `cash_drawer_funding__id` | `uuid` |  |
| `cash_drawer_funding__code` | `character varying(60)` |  |
| `cash_drawer_funding__branch_id` | `uuid` |  |
| `cash_drawer_funding__account_id` | `uuid` |  |
| `cash_drawer_funding__amount` | `numeric(18,0)` |  |
| `cash_drawer_funding__reason` | `text` |  |
| `cash_drawer_funding__status` | `character varying(20)` |  |
| `cash_drawer_funding__requested_by` | `uuid` |  |
| `cash_drawer_funding__requested_at` | `timestamp with time zone` |  |
| `cash_drawer_funding__idempotency_key` | `uuid` |  |
| `cash_drawer_funding__processed_by` | `uuid` |  |
| `cash_drawer_funding__processed_at` | `timestamp with time zone` |  |
| `cash_drawer_funding__payment_reference` | `character varying(200)` |  |
| `cash_drawer_funding__resolution_note` | `text` |  |
| `cash_drawer_funding__recipient_name` | `character varying(200)` |  |
| `cash_drawer_funding__recipient_bank_name` | `character varying(200)` |  |
| `cash_drawer_funding__recipient_bank_account` | `character varying(60)` |  |
| `cash_drawer_funding__recipient_bank_holder` | `character varying(200)` |  |
| `cash_drawer_funding__evidence_original_name` | `character varying(255)` |  |
| `cash_drawer_funding__evidence_mime_type` | `character varying(100)` |  |
| `cash_drawer_funding__evidence_object_key` | `text` |  |
| `cash_drawer_remittance__id` | `uuid` |  |
| `cash_drawer_remittance__account_id` | `uuid` |  |
| `cash_drawer_remittance__branch_id` | `uuid` |  |
| `cash_drawer_remittance__occurred_at` | `timestamp with time zone` |  |
| `cash_drawer_remittance__amount` | `numeric(18,0)` |  |
| `cash_drawer_remittance__reason` | `text` |  |
| `cash_drawer_remittance__reference` | `character varying(200)` |  |
| `cash_drawer_remittance__recorded_by` | `uuid` |  |
| `cash_drawer_remittance__idempotency_key` | `uuid` |  |
| `cash_drawer_remittance__created_at` | `timestamp with time zone` |  |
| `cash_drawer_remittance__balance_before` | `numeric(18,0)` |  |
| `cash_drawer_remittance__full_sweep` | `boolean` |  |
| `cash_drawer_remittance__source_business_date` | `date` |  |
| `shift_cash_dispatch__id` | `uuid` |  |
| `shift_cash_dispatch__branch_id` | `uuid` |  |
| `shift_cash_dispatch__business_date` | `date` |  |
| `shift_cash_dispatch__shift_number` | `smallint` |  |
| `shift_cash_dispatch__expected_amount` | `numeric(18,0)` |  |
| `shift_cash_dispatch__actual_amount` | `numeric(18,0)` |  |
| `shift_cash_dispatch__variance` | `numeric(18,0)` |  |
| `shift_cash_dispatch__source_revision` | `uuid` |  |
| `shift_cash_dispatch__source_snapshot` | `jsonb` |  |
| `shift_cash_dispatch__note` | `text` |  |
| `shift_cash_dispatch__status` | `character varying(20)` |  |
| `shift_cash_dispatch__handed_by` | `uuid` |  |
| `shift_cash_dispatch__handed_at` | `timestamp with time zone` |  |
| `shift_cash_dispatch__resolved_by` | `uuid` |  |
| `shift_cash_dispatch__resolved_at` | `timestamp with time zone` |  |
| `shift_cash_dispatch__resolution` | `text` |  |
| `shift_cash_handover__id` | `uuid` |  |
| `shift_cash_handover__branch_id` | `uuid` |  |
| `shift_cash_handover__business_date` | `date` |  |
| `shift_cash_handover__shift_number` | `smallint` |  |
| `shift_cash_handover__expected_amount` | `numeric(18,0)` |  |
| `shift_cash_handover__actual_amount` | `numeric(18,0)` |  |
| `shift_cash_handover__variance` | `numeric(18,0)` |  |
| `shift_cash_handover__source_revision` | `uuid` |  |
| `shift_cash_handover__source_snapshot` | `jsonb` |  |
| `shift_cash_handover__note` | `text` |  |
| `shift_cash_handover__status` | `character varying(20)` |  |
| `shift_cash_handover__received_by` | `uuid` |  |
| `shift_cash_handover__received_at` | `timestamp with time zone` |  |
| `shift_cash_handover__resolved_by` | `uuid` |  |
| `shift_cash_handover__resolved_at` | `timestamp with time zone` |  |
| `shift_cash_handover__resolution` | `text` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX cash_drawer_funding_code_key ON gcmb_store.drawer_operation USING btree (cash_drawer_funding__code)`
- `CREATE UNIQUE INDEX cash_drawer_funding_idempotency_key_key ON gcmb_store.drawer_operation USING btree (cash_drawer_funding__idempotency_key)`
- `CREATE UNIQUE INDEX cash_drawer_funding_pkey ON gcmb_store.drawer_operation USING btree (cash_drawer_funding__id)`
- `CREATE UNIQUE INDEX cash_drawer_remittance_idempotency_key_key ON gcmb_store.drawer_operation USING btree (cash_drawer_remittance__idempotency_key)`
- `CREATE UNIQUE INDEX cash_drawer_remittance_pkey ON gcmb_store.drawer_operation USING btree (cash_drawer_remittance__id)`
- `CREATE UNIQUE INDEX one_pending_drawer_funding ON gcmb_store.drawer_operation USING btree (cash_drawer_funding__account_id) WHERE ((cash_drawer_funding__status)::text = 'REQUESTED'::text)`
- `CREATE UNIQUE INDEX shift_cash_dispatch_branch_id_business_date_shift_number_key ON gcmb_store.drawer_operation USING btree (shift_cash_dispatch__branch_id, shift_cash_dispatch__business_date, shift_cash_dispatch__shift_number)`
- `CREATE UNIQUE INDEX shift_cash_dispatch_pkey ON gcmb_store.drawer_operation USING btree (shift_cash_dispatch__id)`
- `CREATE UNIQUE INDEX shift_cash_handover_branch_id_business_date_shift_number_key ON gcmb_store.drawer_operation USING btree (shift_cash_handover__branch_id, shift_cash_handover__business_date, shift_cash_handover__shift_number)`
- `CREATE UNIQUE INDEX shift_cash_handover_pkey ON gcmb_store.drawer_operation USING btree (shift_cash_handover__id)`

### Khóa ngoại đi ra

- `cash_drawer_funding_account_id_fkey`
  `FOREIGN KEY (cash_drawer_funding__account_id) REFERENCES gcmb_store.financial_account(financial_account__id)`
- `cash_drawer_funding_branch_id_fkey`
  `FOREIGN KEY (cash_drawer_funding__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `cash_drawer_funding_processed_by_fkey`
  `FOREIGN KEY (cash_drawer_funding__processed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `cash_drawer_funding_requested_by_fkey`
  `FOREIGN KEY (cash_drawer_funding__requested_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `cash_drawer_remittance_account_id_fkey`
  `FOREIGN KEY (cash_drawer_remittance__account_id) REFERENCES gcmb_store.financial_account(financial_account__id)`
- `cash_drawer_remittance_branch_id_fkey`
  `FOREIGN KEY (cash_drawer_remittance__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `cash_drawer_remittance_recorded_by_fkey`
  `FOREIGN KEY (cash_drawer_remittance__recorded_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `shift_cash_dispatch_branch_id_fkey`
  `FOREIGN KEY (shift_cash_dispatch__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `shift_cash_dispatch_handed_by_fkey`
  `FOREIGN KEY (shift_cash_dispatch__handed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `shift_cash_dispatch_resolved_by_fkey`
  `FOREIGN KEY (shift_cash_dispatch__resolved_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `shift_cash_handover_branch_id_fkey`
  `FOREIGN KEY (shift_cash_handover__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `shift_cash_handover_received_by_fkey`
  `FOREIGN KEY (shift_cash_handover__received_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `shift_cash_handover_resolved_by_fkey`
  `FOREIGN KEY (shift_cash_handover__resolved_by) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `cash_drawer_funding_amount_check`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR cash_drawer_funding__amount >= 500000::numeric AND cash_drawer_funding__amount <= 1000000::numeric)`
- `cash_drawer_funding_check`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR cash_drawer_funding__status::text = 'REQUESTED'::text AND cash_drawer_funding__processed_by IS NULL AND cash_drawer_funding__processed_at IS NULL OR cash_drawer_funding__status::text <> 'REQUESTED'::text AND cash_drawer_funding__processed_by IS NOT NULL AND cash_drawer_funding__processed_at IS NOT NULL)`
- `cash_drawer_funding_check1`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR cash_drawer_funding__status::text <> 'REJECTED'::text OR length(TRIM(BOTH FROM cash_drawer_funding__resolution_note)) > 0)`
- `cash_drawer_funding_code_key`
  `UNIQUE (cash_drawer_funding__code)`
- `cash_drawer_funding_idempotency_key_key`
  `UNIQUE (cash_drawer_funding__idempotency_key)`
- `cash_drawer_funding_pkey`
  `UNIQUE (cash_drawer_funding__id)`
- `cash_drawer_funding_reason_check`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR length(TRIM(BOTH FROM cash_drawer_funding__reason)) > 0)`
- `cash_drawer_funding_status_check`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR (cash_drawer_funding__status::text = ANY (ARRAY['REQUESTED'::character varying::text, 'PAID'::character varying::text, 'REJECTED'::character varying::text])))`
- `cash_drawer_remittance_amount_check`
  `CHECK (NOT kind = 'cash_drawer_remittance'::text OR cash_drawer_remittance__amount > 0::numeric)`
- `cash_drawer_remittance_check`
  `CHECK (NOT kind = 'cash_drawer_remittance'::text OR cash_drawer_remittance__balance_before >= cash_drawer_remittance__amount)`
- `cash_drawer_remittance_idempotency_key_key`
  `UNIQUE (cash_drawer_remittance__idempotency_key)`
- `cash_drawer_remittance_pkey`
  `UNIQUE (cash_drawer_remittance__id)`
- `cash_drawer_remittance_reason_check`
  `CHECK (NOT kind = 'cash_drawer_remittance'::text OR length(TRIM(BOTH FROM cash_drawer_remittance__reason)) > 0)`
- `complete_drawer_payment_evidence`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR cash_drawer_funding__evidence_object_key IS NULL AND cash_drawer_funding__evidence_original_name IS NULL AND cash_drawer_funding__evidence_mime_type IS NULL OR cash_drawer_funding__evidence_object_key IS NOT NULL AND cash_drawer_funding__evidence_original_name IS NOT NULL AND cash_drawer_funding__evidence_mime_type IS NOT NULL)`
- `complete_drawer_recipient`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR cash_drawer_funding__recipient_name IS NULL AND cash_drawer_funding__recipient_bank_name IS NULL AND cash_drawer_funding__recipient_bank_account IS NULL AND cash_drawer_funding__recipient_bank_holder IS NULL OR cash_drawer_funding__recipient_name IS NOT NULL AND cash_drawer_funding__recipient_bank_name IS NOT NULL AND cash_drawer_funding__recipient_bank_account IS NOT NULL AND cash_drawer_funding__recipient_bank_holder IS NOT NULL AND length(TRIM(BOTH FROM cash_drawer_funding__recipient_name)) > 0 AND length(TRIM(BOTH FROM cash_drawer_funding__recipient_bank_name)) > 0 AND cash_drawer_funding__recipient_bank_account::text ~ '^[A-Za-z0-9]{3,60}$'::text AND length(TRIM(BOTH FROM cash_drawer_funding__recipient_bank_holder)) > 0)`
- `drawer_operation_kind_not_null`
  `NOT NULL kind`
- `full_drawer_sweep_balance`
  `CHECK (NOT kind = 'cash_drawer_remittance'::text OR NOT cash_drawer_remittance__full_sweep OR cash_drawer_remittance__balance_before IS NOT NULL AND cash_drawer_remittance__balance_before = cash_drawer_remittance__amount)`
- `lab_excluded_cash_drawer_funding`
  `CHECK (kind = 'cash_drawer_funding'::text OR cash_drawer_funding__id IS NULL AND cash_drawer_funding__code IS NULL AND cash_drawer_funding__branch_id IS NULL AND cash_drawer_funding__account_id IS NULL AND cash_drawer_funding__amount IS NULL AND cash_drawer_funding__reason IS NULL AND cash_drawer_funding__status IS NULL AND cash_drawer_funding__requested_by IS NULL AND cash_drawer_funding__requested_at IS NULL AND cash_drawer_funding__idempotency_key IS NULL AND cash_drawer_funding__processed_by IS NULL AND cash_drawer_funding__processed_at IS NULL AND cash_drawer_funding__payment_reference IS NULL AND cash_drawer_funding__resolution_note IS NULL AND cash_drawer_funding__recipient_name IS NULL AND cash_drawer_funding__recipient_bank_name IS NULL AND cash_drawer_funding__recipient_bank_account IS NULL AND cash_drawer_funding__recipient_bank_holder IS NULL AND cash_drawer_funding__evidence_original_name IS NULL AND cash_drawer_funding__evidence_mime_type IS NULL AND cash_drawer_funding__evidence_object_key IS NULL)`
- `lab_excluded_cash_drawer_remittance`
  `CHECK (kind = 'cash_drawer_remittance'::text OR cash_drawer_remittance__id IS NULL AND cash_drawer_remittance__account_id IS NULL AND cash_drawer_remittance__branch_id IS NULL AND cash_drawer_remittance__occurred_at IS NULL AND cash_drawer_remittance__amount IS NULL AND cash_drawer_remittance__reason IS NULL AND cash_drawer_remittance__reference IS NULL AND cash_drawer_remittance__recorded_by IS NULL AND cash_drawer_remittance__idempotency_key IS NULL AND cash_drawer_remittance__created_at IS NULL AND cash_drawer_remittance__balance_before IS NULL AND cash_drawer_remittance__full_sweep IS NULL AND cash_drawer_remittance__source_business_date IS NULL)`
- `lab_excluded_shift_cash_dispatch`
  `CHECK (kind = 'shift_cash_dispatch'::text OR shift_cash_dispatch__id IS NULL AND shift_cash_dispatch__branch_id IS NULL AND shift_cash_dispatch__business_date IS NULL AND shift_cash_dispatch__shift_number IS NULL AND shift_cash_dispatch__expected_amount IS NULL AND shift_cash_dispatch__actual_amount IS NULL AND shift_cash_dispatch__variance IS NULL AND shift_cash_dispatch__source_revision IS NULL AND shift_cash_dispatch__source_snapshot IS NULL AND shift_cash_dispatch__note IS NULL AND shift_cash_dispatch__status IS NULL AND shift_cash_dispatch__handed_by IS NULL AND shift_cash_dispatch__handed_at IS NULL AND shift_cash_dispatch__resolved_by IS NULL AND shift_cash_dispatch__resolved_at IS NULL AND shift_cash_dispatch__resolution IS NULL)`
- `lab_excluded_shift_cash_handover`
  `CHECK (kind = 'shift_cash_handover'::text OR shift_cash_handover__id IS NULL AND shift_cash_handover__branch_id IS NULL AND shift_cash_handover__business_date IS NULL AND shift_cash_handover__shift_number IS NULL AND shift_cash_handover__expected_amount IS NULL AND shift_cash_handover__actual_amount IS NULL AND shift_cash_handover__variance IS NULL AND shift_cash_handover__source_revision IS NULL AND shift_cash_handover__source_snapshot IS NULL AND shift_cash_handover__note IS NULL AND shift_cash_handover__status IS NULL AND shift_cash_handover__received_by IS NULL AND shift_cash_handover__received_at IS NULL AND shift_cash_handover__resolved_by IS NULL AND shift_cash_handover__resolved_at IS NULL AND shift_cash_handover__resolution IS NULL)`
- `lab_kind_drawer_operation`
  `CHECK (kind = ANY (ARRAY['cash_drawer_funding'::text, 'cash_drawer_remittance'::text, 'shift_cash_dispatch'::text, 'shift_cash_handover'::text]))`
- `lab_required_cash_drawer_funding`
  `CHECK (NOT kind = 'cash_drawer_funding'::text OR cash_drawer_funding__id IS NOT NULL AND cash_drawer_funding__code IS NOT NULL AND cash_drawer_funding__branch_id IS NOT NULL AND cash_drawer_funding__account_id IS NOT NULL AND cash_drawer_funding__amount IS NOT NULL AND cash_drawer_funding__reason IS NOT NULL AND cash_drawer_funding__status IS NOT NULL AND cash_drawer_funding__requested_by IS NOT NULL AND cash_drawer_funding__requested_at IS NOT NULL AND cash_drawer_funding__idempotency_key IS NOT NULL AND cash_drawer_funding__payment_reference IS NOT NULL AND cash_drawer_funding__resolution_note IS NOT NULL)`
- `lab_required_cash_drawer_remittance`
  `CHECK (NOT kind = 'cash_drawer_remittance'::text OR cash_drawer_remittance__id IS NOT NULL AND cash_drawer_remittance__account_id IS NOT NULL AND cash_drawer_remittance__branch_id IS NOT NULL AND cash_drawer_remittance__occurred_at IS NOT NULL AND cash_drawer_remittance__amount IS NOT NULL AND cash_drawer_remittance__reason IS NOT NULL AND cash_drawer_remittance__reference IS NOT NULL AND cash_drawer_remittance__recorded_by IS NOT NULL AND cash_drawer_remittance__idempotency_key IS NOT NULL AND cash_drawer_remittance__created_at IS NOT NULL AND cash_drawer_remittance__full_sweep IS NOT NULL)`
- `lab_required_shift_cash_dispatch`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR shift_cash_dispatch__id IS NOT NULL AND shift_cash_dispatch__branch_id IS NOT NULL AND shift_cash_dispatch__business_date IS NOT NULL AND shift_cash_dispatch__shift_number IS NOT NULL AND shift_cash_dispatch__expected_amount IS NOT NULL AND shift_cash_dispatch__actual_amount IS NOT NULL AND shift_cash_dispatch__source_revision IS NOT NULL AND shift_cash_dispatch__source_snapshot IS NOT NULL AND shift_cash_dispatch__note IS NOT NULL AND shift_cash_dispatch__status IS NOT NULL AND shift_cash_dispatch__handed_by IS NOT NULL AND shift_cash_dispatch__handed_at IS NOT NULL AND shift_cash_dispatch__resolution IS NOT NULL)`
- `lab_required_shift_cash_handover`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR shift_cash_handover__id IS NOT NULL AND shift_cash_handover__branch_id IS NOT NULL AND shift_cash_handover__business_date IS NOT NULL AND shift_cash_handover__shift_number IS NOT NULL AND shift_cash_handover__expected_amount IS NOT NULL AND shift_cash_handover__actual_amount IS NOT NULL AND shift_cash_handover__source_revision IS NOT NULL AND shift_cash_handover__source_snapshot IS NOT NULL AND shift_cash_handover__note IS NOT NULL AND shift_cash_handover__status IS NOT NULL AND shift_cash_handover__received_by IS NOT NULL AND shift_cash_handover__received_at IS NOT NULL AND shift_cash_handover__resolution IS NOT NULL)`
- `shift_cash_dispatch_actual_amount_check`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR shift_cash_dispatch__actual_amount >= 0::numeric)`
- `shift_cash_dispatch_branch_id_business_date_shift_number_key`
  `UNIQUE (shift_cash_dispatch__branch_id, shift_cash_dispatch__business_date, shift_cash_dispatch__shift_number)`
- `shift_cash_dispatch_check`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR shift_cash_dispatch__actual_amount = shift_cash_dispatch__expected_amount AND shift_cash_dispatch__status::text = 'MATCHED'::text OR shift_cash_dispatch__actual_amount <> shift_cash_dispatch__expected_amount AND (shift_cash_dispatch__status::text = ANY (ARRAY['DISCREPANCY'::character varying::text, 'RESOLVED'::character varying::text])) AND length(TRIM(BOTH FROM shift_cash_dispatch__note)) > 0)`
- `shift_cash_dispatch_check1`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR shift_cash_dispatch__status::text = 'RESOLVED'::text AND shift_cash_dispatch__resolved_by IS NOT NULL AND shift_cash_dispatch__resolved_at IS NOT NULL AND length(TRIM(BOTH FROM shift_cash_dispatch__resolution)) > 0 OR shift_cash_dispatch__status::text <> 'RESOLVED'::text AND shift_cash_dispatch__resolved_by IS NULL AND shift_cash_dispatch__resolved_at IS NULL AND shift_cash_dispatch__resolution = ''::text)`
- `shift_cash_dispatch_note_check`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR length(shift_cash_dispatch__note) <= 2000)`
- `shift_cash_dispatch_pkey`
  `UNIQUE (shift_cash_dispatch__id)`
- `shift_cash_dispatch_resolution_check`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR length(shift_cash_dispatch__resolution) <= 2000)`
- `shift_cash_dispatch_shift_number_check`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR shift_cash_dispatch__shift_number >= 1 AND shift_cash_dispatch__shift_number <= 4)`
- `shift_cash_dispatch_status_check`
  `CHECK (NOT kind = 'shift_cash_dispatch'::text OR (shift_cash_dispatch__status::text = ANY (ARRAY['MATCHED'::character varying::text, 'DISCREPANCY'::character varying::text, 'RESOLVED'::character varying::text])))`
- `shift_cash_handover_actual_amount_check`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR shift_cash_handover__actual_amount >= 0::numeric)`
- `shift_cash_handover_branch_id_business_date_shift_number_key`
  `UNIQUE (shift_cash_handover__branch_id, shift_cash_handover__business_date, shift_cash_handover__shift_number)`
- `shift_cash_handover_check`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR shift_cash_handover__actual_amount = shift_cash_handover__expected_amount AND shift_cash_handover__status::text = 'MATCHED'::text OR shift_cash_handover__actual_amount <> shift_cash_handover__expected_amount AND (shift_cash_handover__status::text = ANY (ARRAY['DISCREPANCY'::character varying::text, 'RESOLVED'::character varying::text])) AND length(TRIM(BOTH FROM shift_cash_handover__note)) > 0)`
- `shift_cash_handover_check1`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR shift_cash_handover__status::text = 'RESOLVED'::text AND shift_cash_handover__resolved_by IS NOT NULL AND shift_cash_handover__resolved_at IS NOT NULL AND length(TRIM(BOTH FROM shift_cash_handover__resolution)) > 0 OR shift_cash_handover__status::text <> 'RESOLVED'::text AND shift_cash_handover__resolved_by IS NULL AND shift_cash_handover__resolved_at IS NULL AND shift_cash_handover__resolution = ''::text)`
- `shift_cash_handover_note_check`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR length(shift_cash_handover__note) <= 2000)`
- `shift_cash_handover_pkey`
  `UNIQUE (shift_cash_handover__id)`
- `shift_cash_handover_resolution_check`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR length(shift_cash_handover__resolution) <= 2000)`
- `shift_cash_handover_shift_number_check`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR shift_cash_handover__shift_number >= 1 AND shift_cash_handover__shift_number <= 4)`
- `shift_cash_handover_status_check`
  `CHECK (NOT kind = 'shift_cash_handover'::text OR (shift_cash_handover__status::text = ANY (ARRAY['MATCHED'::character varying::text, 'DISCREPANCY'::character varying::text, 'RESOLVED'::character varying::text])))`

## fund_transfer_record

Account-to-account transfers and the accountant's incoming fund.

**Loại bản ghi** `finance_fund_transfer`, `fund_transfer`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `fund_transfer__id` | `uuid` |  |
| `fund_transfer__from_account_id` | `uuid` |  |
| `fund_transfer__to_account_id` | `uuid` |  |
| `fund_transfer__kind` | `character varying(20)` |  |
| `fund_transfer__amount` | `numeric(18,0)` |  |
| `fund_transfer__status` | `character varying(20)` |  |
| `fund_transfer__occurred_at` | `timestamp with time zone` |  |
| `fund_transfer__external_reference` | `character varying(200)` |  |
| `fund_transfer__processed_by` | `uuid` |  |
| `fund_transfer__idempotency_key` | `character varying(100)` |  |
| `fund_transfer__created_at` | `timestamp with time zone` |  |
| `finance_fund_transfer__id` | `uuid` |  |
| `finance_fund_transfer__code` | `character varying(40)` |  |
| `finance_fund_transfer__amount` | `numeric(14,2)` |  |
| `finance_fund_transfer__sent_on` | `date` |  |
| `finance_fund_transfer__transfer_reference` | `character varying(200)` |  |
| `finance_fund_transfer__sent_by` | `uuid` |  |
| `finance_fund_transfer__sent_at` | `timestamp with time zone` |  |
| `finance_fund_transfer__received_by` | `uuid` |  |
| `finance_fund_transfer__received_at` | `timestamp with time zone` |  |
| `finance_fund_transfer__status` | `character varying(24)` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX finance_fund_transfer_code_key ON gcmb_store.fund_transfer_record USING btree (finance_fund_transfer__code)`
- `CREATE UNIQUE INDEX finance_fund_transfer_pkey ON gcmb_store.fund_transfer_record USING btree (finance_fund_transfer__id)`
- `CREATE UNIQUE INDEX fund_transfer_idempotency_key_key ON gcmb_store.fund_transfer_record USING btree (fund_transfer__idempotency_key)`
- `CREATE UNIQUE INDEX fund_transfer_pkey ON gcmb_store.fund_transfer_record USING btree (fund_transfer__id)`

### Khóa ngoại đi ra

- `finance_fund_transfer_received_by_fkey`
  `FOREIGN KEY (finance_fund_transfer__received_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_fund_transfer_sent_by_fkey`
  `FOREIGN KEY (finance_fund_transfer__sent_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `fund_transfer_from_account_id_fkey`
  `FOREIGN KEY (fund_transfer__from_account_id) REFERENCES gcmb_store.financial_account(financial_account__id) ON DELETE RESTRICT`
- `fund_transfer_processed_by_fkey`
  `FOREIGN KEY (fund_transfer__processed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `fund_transfer_to_account_id_fkey`
  `FOREIGN KEY (fund_transfer__to_account_id) REFERENCES gcmb_store.financial_account(financial_account__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `finance_fund_transfer_amount_check`
  `CHECK (NOT kind = 'finance_fund_transfer'::text OR finance_fund_transfer__amount > 0::numeric)`
- `finance_fund_transfer_check`
  `CHECK (NOT kind = 'finance_fund_transfer'::text OR finance_fund_transfer__status::text = 'WAITING_CONFIRMATION'::text AND finance_fund_transfer__received_by IS NULL AND finance_fund_transfer__received_at IS NULL OR finance_fund_transfer__status::text = 'RECEIVED'::text AND finance_fund_transfer__received_by IS NOT NULL AND finance_fund_transfer__received_at IS NOT NULL)`
- `finance_fund_transfer_code_key`
  `UNIQUE (finance_fund_transfer__code)`
- `finance_fund_transfer_pkey`
  `UNIQUE (finance_fund_transfer__id)`
- `finance_fund_transfer_status_check`
  `CHECK (NOT kind = 'finance_fund_transfer'::text OR (finance_fund_transfer__status::text = ANY (ARRAY['WAITING_CONFIRMATION'::character varying::text, 'RECEIVED'::character varying::text])))`
- `fund_transfer_amount_check`
  `CHECK (NOT kind = 'fund_transfer'::text OR fund_transfer__amount > 0::numeric)`
- `fund_transfer_check`
  `CHECK (NOT kind = 'fund_transfer'::text OR fund_transfer__from_account_id IS NULL OR fund_transfer__from_account_id <> fund_transfer__to_account_id)`
- `fund_transfer_check1`
  `CHECK (NOT kind = 'fund_transfer'::text OR fund_transfer__kind::text = 'HEAD_OFFICE'::text AND fund_transfer__from_account_id IS NULL OR (fund_transfer__kind::text = ANY (ARRAY['ALLOCATION'::character varying::text, 'RETURN'::character varying::text, 'REMITTANCE'::character varying::text])) AND fund_transfer__from_account_id IS NOT NULL)`
- `fund_transfer_idempotency_key_key`
  `UNIQUE (fund_transfer__idempotency_key)`
- `fund_transfer_pkey`
  `UNIQUE (fund_transfer__id)`
- `fund_transfer_record_kind_not_null`
  `NOT NULL kind`
- `fund_transfer_status_check`
  `CHECK (NOT kind = 'fund_transfer'::text OR (fund_transfer__status::text = ANY (ARRAY['PENDING'::character varying::text, 'COMPLETED'::character varying::text, 'FAILED'::character varying::text])))`
- `lab_excluded_finance_fund_transfer`
  `CHECK (kind = 'finance_fund_transfer'::text OR finance_fund_transfer__id IS NULL AND finance_fund_transfer__code IS NULL AND finance_fund_transfer__amount IS NULL AND finance_fund_transfer__sent_on IS NULL AND finance_fund_transfer__transfer_reference IS NULL AND finance_fund_transfer__sent_by IS NULL AND finance_fund_transfer__sent_at IS NULL AND finance_fund_transfer__received_by IS NULL AND finance_fund_transfer__received_at IS NULL AND finance_fund_transfer__status IS NULL)`
- `lab_excluded_fund_transfer`
  `CHECK (kind = 'fund_transfer'::text OR fund_transfer__id IS NULL AND fund_transfer__from_account_id IS NULL AND fund_transfer__to_account_id IS NULL AND fund_transfer__kind IS NULL AND fund_transfer__amount IS NULL AND fund_transfer__status IS NULL AND fund_transfer__occurred_at IS NULL AND fund_transfer__external_reference IS NULL AND fund_transfer__processed_by IS NULL AND fund_transfer__idempotency_key IS NULL AND fund_transfer__created_at IS NULL)`
- `lab_kind_fund_transfer_record`
  `CHECK (kind = ANY (ARRAY['fund_transfer'::text, 'finance_fund_transfer'::text]))`
- `lab_required_finance_fund_transfer`
  `CHECK (NOT kind = 'finance_fund_transfer'::text OR finance_fund_transfer__id IS NOT NULL AND finance_fund_transfer__code IS NOT NULL AND finance_fund_transfer__amount IS NOT NULL AND finance_fund_transfer__sent_on IS NOT NULL AND finance_fund_transfer__sent_by IS NOT NULL AND finance_fund_transfer__sent_at IS NOT NULL AND finance_fund_transfer__status IS NOT NULL)`
- `lab_required_fund_transfer`
  `CHECK (NOT kind = 'fund_transfer'::text OR fund_transfer__id IS NOT NULL AND fund_transfer__to_account_id IS NOT NULL AND fund_transfer__kind IS NOT NULL AND fund_transfer__amount IS NOT NULL AND fund_transfer__status IS NOT NULL AND fund_transfer__processed_by IS NOT NULL AND fund_transfer__idempotency_key IS NOT NULL AND fund_transfer__created_at IS NOT NULL)`

## expense_record

Expenses, operational requests and recurring cost schedules.

**Loại bản ghi** `expense`, `finance_expense_request`, `finance_recurring_expense`, `finance_recurring_expense_period`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `expense__id` | `uuid` |  |
| `expense__branch_id` | `uuid` |  |
| `expense__code` | `character varying(60)` |  |
| `expense__category_id` | `uuid` |  |
| `expense__class_snapshot` | `character varying(10)` |  |
| `expense__kind` | `character varying(20)` |  |
| `expense__payment_source` | `character varying(20)` |  |
| `expense__personal_payer_id` | `uuid` |  |
| `expense__requested_by` | `uuid` |  |
| `expense__recipient_name` | `character varying(200)` |  |
| `expense__recipient_bank` | `character varying(200)` |  |
| `expense__recipient_account` | `character varying(60)` |  |
| `expense__reason` | `text` |  |
| `expense__amount` | `numeric(18,0)` |  |
| `expense__approved_amount` | `numeric(18,0)` |  |
| `expense__recognized_on` | `date` |  |
| `expense__approval_threshold_snapshot` | `numeric(18,0)` |  |
| `expense__status` | `character varying(20)` |  |
| `expense__created_at` | `timestamp with time zone` |  |
| `finance_expense_request__id` | `uuid` |  |
| `finance_expense_request__code` | `character varying(40)` |  |
| `finance_expense_request__kind` | `character varying(20)` |  |
| `finance_expense_request__branch_id` | `uuid` |  |
| `finance_expense_request__category_id` | `uuid` |  |
| `finance_expense_request__amount` | `numeric(14,2)` |  |
| `finance_expense_request__expense_on` | `date` |  |
| `finance_expense_request__description` | `character varying(1000)` |  |
| `finance_expense_request__beneficiary_name` | `character varying(160)` |  |
| `finance_expense_request__bank_account` | `character varying(80)` |  |
| `finance_expense_request__bank_name` | `character varying(120)` |  |
| `finance_expense_request__requested_by` | `uuid` |  |
| `finance_expense_request__requested_at` | `timestamp with time zone` |  |
| `finance_expense_request__status` | `character varying(32)` |  |
| `finance_expense_request__accountant_reviewed_by` | `uuid` |  |
| `finance_expense_request__accountant_reviewed_at` | `timestamp with time zone` |  |
| `finance_expense_request__head_office_reviewed_by` | `uuid` |  |
| `finance_expense_request__head_office_reviewed_at` | `timestamp with time zone` |  |
| `finance_expense_request__paid_by` | `uuid` |  |
| `finance_expense_request__paid_at` | `timestamp with time zone` |  |
| `finance_expense_request__paid_reference` | `character varying(200)` |  |
| `finance_expense_request__category_type` | `character varying(5)` |  |
| `finance_expense_request__recognition_mode` | `character varying(12)` |  |
| `finance_expense_request__allocation_months` | `integer` |  |
| `finance_expense_request__allocation_start` | `date` |  |
| `finance_expense_request__origin` | `character varying(24)` |  |
| `finance_expense_request__idempotency_key` | `uuid` |  |
| `finance_expense_request__payment_method` | `character varying(8)` |  |
| `finance_expense_request__paid_payment_method` | `character varying(8)` |  |
| `finance_expense_request__approval_threshold_amount` | `numeric(14,0)` |  |
| `finance_recurring_expense__id` | `uuid` |  |
| `finance_recurring_expense__branch_id` | `uuid` |  |
| `finance_recurring_expense__category_id` | `uuid` |  |
| `finance_recurring_expense__beneficiary_name` | `character varying(160)` |  |
| `finance_recurring_expense__bank_account` | `character varying(80)` |  |
| `finance_recurring_expense__bank_name` | `character varying(120)` |  |
| `finance_recurring_expense__due_day` | `smallint` |  |
| `finance_recurring_expense__monthly_amount` | `numeric` |  |
| `finance_recurring_expense__expected_amount` | `numeric` |  |
| `finance_recurring_expense__expense_belongs_to` | `character varying(16)` |  |
| `finance_recurring_expense__start_month` | `date` |  |
| `finance_recurring_expense__end_month` | `date` |  |
| `finance_recurring_expense__reminder_days` | `smallint` |  |
| `finance_recurring_expense__status` | `character varying(12)` |  |
| `finance_recurring_expense__created_by` | `uuid` |  |
| `finance_recurring_expense__updated_by` | `uuid` |  |
| `finance_recurring_expense__created_at` | `timestamp with time zone` |  |
| `finance_recurring_expense__updated_at` | `timestamp with time zone` |  |
| `finance_recurring_expense__terminated_at` | `timestamp with time zone` |  |
| `finance_recurring_expense_period__id` | `uuid` |  |
| `finance_recurring_expense_period__recurring_id` | `uuid` |  |
| `finance_recurring_expense_period__period_month` | `date` |  |
| `finance_recurring_expense_period__due_date` | `date` |  |
| `finance_recurring_expense_period__branch_id` | `uuid` |  |
| `finance_recurring_expense_period__category_id` | `uuid` |  |
| `finance_recurring_expense_period__beneficiary_name` | `character varying(160)` |  |
| `finance_recurring_expense_period__bank_account` | `character varying(80)` |  |
| `finance_recurring_expense_period__bank_name` | `character varying(120)` |  |
| `finance_recurring_expense_period__amount` | `numeric` |  |
| `finance_recurring_expense_period__default_amount` | `numeric` |  |
| `finance_recurring_expense_period__expected_amount` | `numeric` |  |
| `finance_recurring_expense_period__reminder_days` | `smallint` |  |
| `finance_recurring_expense_period__status` | `character varying(12)` |  |
| `finance_recurring_expense_period__request_id` | `uuid` |  |
| `finance_recurring_expense_period__skip_reason` | `character varying(1000)` |  |
| `finance_recurring_expense_period__created_at` | `timestamp with time zone` |  |
| `finance_recurring_expense_period__updated_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX expense_code_key ON gcmb_store.expense_record USING btree (expense__code)`
- `CREATE UNIQUE INDEX expense_pkey ON gcmb_store.expense_record USING btree (expense__id)`
- `CREATE UNIQUE INDEX finance_expense_request_code_key ON gcmb_store.expense_record USING btree (finance_expense_request__code)`
- `CREATE UNIQUE INDEX finance_expense_request_direct_idempotency ON gcmb_store.expense_record USING btree (finance_expense_request__idempotency_key) WHERE (((finance_expense_request__origin)::text = 'ACCOUNTANT_DIRECT'::text) AND (finance_expense_request__idempotency_key IS NOT NULL))`
- `CREATE UNIQUE INDEX finance_expense_request_pkey ON gcmb_store.expense_record USING btree (finance_expense_request__id)`
- `CREATE UNIQUE INDEX finance_recurring_expense_active_identity ON gcmb_store.expense_record USING btree (finance_recurring_expense__branch_id, finance_recurring_expense__category_id, lower(btrim((finance_recurring_expense__beneficiary_name)::text))) WHERE ((finance_recurring_expense__status)::text = 'ACTIVE'::text)`
- `CREATE UNIQUE INDEX finance_recurring_expense_period_pkey ON gcmb_store.expense_record USING btree (finance_recurring_expense_period__id)`
- `CREATE UNIQUE INDEX finance_recurring_expense_period_request_id_key ON gcmb_store.expense_record USING btree (finance_recurring_expense_period__request_id)`
- `CREATE UNIQUE INDEX finance_recurring_expense_period_unique ON gcmb_store.expense_record USING btree (finance_recurring_expense_period__recurring_id, finance_recurring_expense_period__period_month)`
- `CREATE UNIQUE INDEX finance_recurring_expense_pkey ON gcmb_store.expense_record USING btree (finance_recurring_expense__id)`

### Khóa ngoại đi ra

- `expense_branch_id_fkey`
  `FOREIGN KEY (expense__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `expense_category_id_fkey`
  `FOREIGN KEY (expense__category_id) REFERENCES gcmb_store.catalog_entry(expense_category__id) ON DELETE RESTRICT`
- `expense_personal_payer_id_fkey`
  `FOREIGN KEY (expense__personal_payer_id) REFERENCES gcmb_store.employee(employee__id) ON DELETE RESTRICT`
- `expense_requested_by_fkey`
  `FOREIGN KEY (expense__requested_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `finance_expense_request_accountant_reviewed_by_fkey`
  `FOREIGN KEY (finance_expense_request__accountant_reviewed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_expense_request_branch_id_fkey`
  `FOREIGN KEY (finance_expense_request__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `finance_expense_request_category_id_fkey`
  `FOREIGN KEY (finance_expense_request__category_id) REFERENCES gcmb_store.catalog_entry(finance_expense_category__id)`
- `finance_expense_request_head_office_reviewed_by_fkey`
  `FOREIGN KEY (finance_expense_request__head_office_reviewed_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_expense_request_paid_by_fkey`
  `FOREIGN KEY (finance_expense_request__paid_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_expense_request_requested_by_fkey`
  `FOREIGN KEY (finance_expense_request__requested_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_recurring_expense_branch_id_fkey`
  `FOREIGN KEY (finance_recurring_expense__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `finance_recurring_expense_category_id_fkey`
  `FOREIGN KEY (finance_recurring_expense__category_id) REFERENCES gcmb_store.catalog_entry(finance_expense_category__id)`
- `finance_recurring_expense_created_by_fkey`
  `FOREIGN KEY (finance_recurring_expense__created_by) REFERENCES gcmb_store.user_account(user_account__id)`
- `finance_recurring_expense_period_branch_id_fkey`
  `FOREIGN KEY (finance_recurring_expense_period__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `finance_recurring_expense_period_category_id_fkey`
  `FOREIGN KEY (finance_recurring_expense_period__category_id) REFERENCES gcmb_store.catalog_entry(finance_expense_category__id)`
- `finance_recurring_expense_period_recurring_id_fkey`
  `FOREIGN KEY (finance_recurring_expense_period__recurring_id) REFERENCES gcmb_store.expense_record(finance_recurring_expense__id)`
- `finance_recurring_expense_period_request_id_fkey`
  `FOREIGN KEY (finance_recurring_expense_period__request_id) REFERENCES gcmb_store.expense_record(finance_expense_request__id)`
- `finance_recurring_expense_updated_by_fkey`
  `FOREIGN KEY (finance_recurring_expense__updated_by) REFERENCES gcmb_store.user_account(user_account__id)`

### Ràng buộc khác

- `expense_check`
  `CHECK (NOT kind = 'expense'::text OR expense__amount > 0::numeric AND expense__approval_threshold_snapshot >= 0::numeric)`
- `expense_check1`
  `CHECK (NOT kind = 'expense'::text OR expense__approved_amount IS NULL OR expense__approved_amount > 0::numeric AND expense__approved_amount <= expense__amount)`
- `expense_check2`
  `CHECK (NOT kind = 'expense'::text OR expense__kind::text = 'REIMBURSEMENT'::text AND expense__payment_source::text = 'PERSONAL'::text AND expense__personal_payer_id IS NOT NULL OR expense__kind::text = 'PAYMENT'::text AND (expense__payment_source::text = ANY (ARRAY['CENTRAL'::character varying::text, 'BRANCH_FUND'::character varying::text])) AND expense__personal_payer_id IS NULL)`
- `expense_class_snapshot_check`
  `CHECK (NOT kind = 'expense'::text OR (expense__class_snapshot::text = ANY (ARRAY['OPEX'::character varying::text, 'CAPEX'::character varying::text])))`
- `expense_code_key`
  `UNIQUE (expense__code)`
- `expense_pkey`
  `UNIQUE (expense__id)`
- `expense_record_kind_not_null`
  `NOT NULL kind`
- `expense_status_check`
  `CHECK (NOT kind = 'expense'::text OR (expense__status::text = ANY (ARRAY['DRAFT'::character varying::text, 'SUBMITTED'::character varying::text, 'APPROVED'::character varying::text, 'REJECTED'::character varying::text, 'PAID'::character varying::text, 'CANCELLED'::character varying::text])))`
- `finance_expense_request_allocation_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__recognition_mode::text = 'IMMEDIATE'::text AND finance_expense_request__allocation_months IS NULL AND finance_expense_request__allocation_start IS NULL OR finance_expense_request__recognition_mode::text = 'ALLOCATED'::text AND finance_expense_request__allocation_months >= 2 AND finance_expense_request__allocation_months <= 60 AND (finance_expense_request__allocation_start IS NULL OR EXTRACT(day FROM finance_expense_request__allocation_start) = 1::numeric))`
- `finance_expense_request_allocation_integer_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__recognition_mode::text <> 'ALLOCATED'::text OR finance_expense_request__amount = trunc(finance_expense_request__amount))`
- `finance_expense_request_allocation_paid_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__status::text <> 'PAID'::text OR finance_expense_request__recognition_mode::text <> 'ALLOCATED'::text OR finance_expense_request__allocation_start IS NOT NULL)`
- `finance_expense_request_amount_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__amount > 0::numeric)`
- `finance_expense_request_category_type_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR (finance_expense_request__category_type::text = ANY (ARRAY['OPEX'::character varying::text, 'CAPEX'::character varying::text])))`
- `finance_expense_request_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__status::text = 'PAID'::text AND finance_expense_request__paid_by IS NOT NULL AND finance_expense_request__paid_at IS NOT NULL OR finance_expense_request__status::text <> 'PAID'::text AND finance_expense_request__paid_by IS NULL AND finance_expense_request__paid_at IS NULL)`
- `finance_expense_request_code_key`
  `UNIQUE (finance_expense_request__code)`
- `finance_expense_request_kind_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR (finance_expense_request__kind::text = ANY (ARRAY['PAYMENT'::character varying::text, 'REIMBURSEMENT'::character varying::text])))`
- `finance_expense_request_origin_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR (finance_expense_request__origin::text = ANY (ARRAY['BRANCH_MANAGER'::character varying::text, 'ACCOUNTANT_DIRECT'::character varying::text])))`
- `finance_expense_request_pkey`
  `UNIQUE (finance_expense_request__id)`
- `finance_expense_request_recognition_mode_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR (finance_expense_request__recognition_mode::text = ANY (ARRAY['IMMEDIATE'::character varying::text, 'ALLOCATED'::character varying::text])))`
- `finance_expense_request_status_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR (finance_expense_request__status::text = ANY (ARRAY['WAITING_ACCOUNTANT'::character varying::text, 'WAITING_HEAD_OFFICE'::character varying::text, 'APPROVED_TO_PAY'::character varying::text, 'REJECTED'::character varying::text, 'PAID'::character varying::text])))`
- `finance_recurring_expense_bank_account_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR length(btrim(finance_recurring_expense__bank_account::text)) > 0)`
- `finance_recurring_expense_bank_name_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR length(btrim(finance_recurring_expense__bank_name::text)) > 0)`
- `finance_recurring_expense_beneficiary_name_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR length(btrim(finance_recurring_expense__beneficiary_name::text)) > 0)`
- `finance_recurring_expense_due_day_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__due_day >= 1 AND finance_recurring_expense__due_day <= 31)`
- `finance_recurring_expense_end_month_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__end_month IS NULL OR finance_recurring_expense__end_month = date_trunc('month'::text, finance_recurring_expense__end_month::timestamp with time zone)::date)`
- `finance_recurring_expense_expected_amount_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__expected_amount IS NULL OR finance_recurring_expense__expected_amount > 0::numeric AND finance_recurring_expense__expected_amount = trunc(finance_recurring_expense__expected_amount))`
- `finance_recurring_expense_expense_belongs_to_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR (finance_recurring_expense__expense_belongs_to::text = ANY (ARRAY['SAME_MONTH'::character varying::text, 'PREVIOUS_MONTH'::character varying::text])))`
- `finance_recurring_expense_month_range_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__end_month IS NULL OR finance_recurring_expense__end_month >= finance_recurring_expense__start_month)`
- `finance_recurring_expense_monthly_amount_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__monthly_amount IS NULL OR finance_recurring_expense__monthly_amount > 0::numeric AND finance_recurring_expense__monthly_amount = trunc(finance_recurring_expense__monthly_amount))`
- `finance_recurring_expense_period_amount_check`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__amount IS NULL OR finance_recurring_expense_period__amount > 0::numeric AND finance_recurring_expense_period__amount = trunc(finance_recurring_expense_period__amount))`
- `finance_recurring_expense_period_default_amount_check`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__default_amount IS NULL OR finance_recurring_expense_period__default_amount > 0::numeric AND finance_recurring_expense_period__default_amount = trunc(finance_recurring_expense_period__default_amount))`
- `finance_recurring_expense_period_expected_amount_check`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__expected_amount IS NULL OR finance_recurring_expense_period__expected_amount > 0::numeric AND finance_recurring_expense_period__expected_amount = trunc(finance_recurring_expense_period__expected_amount))`
- `finance_recurring_expense_period_period_month_check`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__period_month = date_trunc('month'::text, finance_recurring_expense_period__period_month::timestamp with time zone)::date)`
- `finance_recurring_expense_period_pkey`
  `UNIQUE (finance_recurring_expense_period__id)`
- `finance_recurring_expense_period_reminder_days_check`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__reminder_days >= 0 AND finance_recurring_expense_period__reminder_days <= 31)`
- `finance_recurring_expense_period_request_id_key`
  `UNIQUE (finance_recurring_expense_period__request_id)`
- `finance_recurring_expense_period_state_check`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__status::text = 'PENDING'::text AND finance_recurring_expense_period__request_id IS NULL AND finance_recurring_expense_period__skip_reason IS NULL OR finance_recurring_expense_period__status::text = 'PAID'::text AND finance_recurring_expense_period__request_id IS NOT NULL AND finance_recurring_expense_period__amount IS NOT NULL AND finance_recurring_expense_period__skip_reason IS NULL OR finance_recurring_expense_period__status::text = 'SKIPPED'::text AND finance_recurring_expense_period__request_id IS NULL AND finance_recurring_expense_period__skip_reason IS NOT NULL AND length(btrim(finance_recurring_expense_period__skip_reason::text)) > 0)`
- `finance_recurring_expense_period_status_check`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR (finance_recurring_expense_period__status::text = ANY (ARRAY['PENDING'::character varying::text, 'PAID'::character varying::text, 'SKIPPED'::character varying::text])))`
- `finance_recurring_expense_period_unique`
  `UNIQUE (finance_recurring_expense_period__recurring_id, finance_recurring_expense_period__period_month)`
- `finance_recurring_expense_pkey`
  `UNIQUE (finance_recurring_expense__id)`
- `finance_recurring_expense_reminder_days_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__reminder_days >= 0 AND finance_recurring_expense__reminder_days <= 31)`
- `finance_recurring_expense_start_month_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__start_month = date_trunc('month'::text, finance_recurring_expense__start_month::timestamp with time zone)::date)`
- `finance_recurring_expense_status_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR (finance_recurring_expense__status::text = ANY (ARRAY['ACTIVE'::character varying::text, 'TERMINATED'::character varying::text])))`
- `finance_recurring_expense_termination_check`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__status::text = 'ACTIVE'::text AND finance_recurring_expense__terminated_at IS NULL OR finance_recurring_expense__status::text = 'TERMINATED'::text AND finance_recurring_expense__terminated_at IS NOT NULL)`
- `finance_request_method_on_payment_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__paid_payment_method IS NULL OR finance_expense_request__status::text = 'PAID'::text)`
- `finance_request_new_payment_method_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__status::text <> 'PAID'::text OR finance_expense_request__payment_method IS NULL OR finance_expense_request__paid_payment_method IS NOT NULL)`
- `finance_request_paid_payment_method_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR (finance_expense_request__paid_payment_method::text = ANY (ARRAY['CASH'::character varying::text, 'BANK'::character varying::text])))`
- `finance_request_payment_method_check`
  `CHECK (NOT kind = 'finance_expense_request'::text OR (finance_expense_request__payment_method::text = ANY (ARRAY['CASH'::character varying::text, 'BANK'::character varying::text])))`
- `lab_excluded_expense`
  `CHECK (kind = 'expense'::text OR expense__id IS NULL AND expense__branch_id IS NULL AND expense__code IS NULL AND expense__category_id IS NULL AND expense__class_snapshot IS NULL AND expense__kind IS NULL AND expense__payment_source IS NULL AND expense__personal_payer_id IS NULL AND expense__requested_by IS NULL AND expense__recipient_name IS NULL AND expense__recipient_bank IS NULL AND expense__recipient_account IS NULL AND expense__reason IS NULL AND expense__amount IS NULL AND expense__approved_amount IS NULL AND expense__recognized_on IS NULL AND expense__approval_threshold_snapshot IS NULL AND expense__status IS NULL AND expense__created_at IS NULL)`
- `lab_excluded_finance_expense_request`
  `CHECK (kind = 'finance_expense_request'::text OR finance_expense_request__id IS NULL AND finance_expense_request__code IS NULL AND finance_expense_request__kind IS NULL AND finance_expense_request__branch_id IS NULL AND finance_expense_request__category_id IS NULL AND finance_expense_request__amount IS NULL AND finance_expense_request__expense_on IS NULL AND finance_expense_request__description IS NULL AND finance_expense_request__beneficiary_name IS NULL AND finance_expense_request__bank_account IS NULL AND finance_expense_request__bank_name IS NULL AND finance_expense_request__requested_by IS NULL AND finance_expense_request__requested_at IS NULL AND finance_expense_request__status IS NULL AND finance_expense_request__accountant_reviewed_by IS NULL AND finance_expense_request__accountant_reviewed_at IS NULL AND finance_expense_request__head_office_reviewed_by IS NULL AND finance_expense_request__head_office_reviewed_at IS NULL AND finance_expense_request__paid_by IS NULL AND finance_expense_request__paid_at IS NULL AND finance_expense_request__paid_reference IS NULL AND finance_expense_request__category_type IS NULL AND finance_expense_request__recognition_mode IS NULL AND finance_expense_request__allocation_months IS NULL AND finance_expense_request__allocation_start IS NULL AND finance_expense_request__origin IS NULL AND finance_expense_request__idempotency_key IS NULL AND finance_expense_request__payment_method IS NULL AND finance_expense_request__paid_payment_method IS NULL AND finance_expense_request__approval_threshold_amount IS NULL)`
- `lab_excluded_finance_recurring_expense`
  `CHECK (kind = 'finance_recurring_expense'::text OR finance_recurring_expense__id IS NULL AND finance_recurring_expense__branch_id IS NULL AND finance_recurring_expense__category_id IS NULL AND finance_recurring_expense__beneficiary_name IS NULL AND finance_recurring_expense__bank_account IS NULL AND finance_recurring_expense__bank_name IS NULL AND finance_recurring_expense__due_day IS NULL AND finance_recurring_expense__monthly_amount IS NULL AND finance_recurring_expense__expected_amount IS NULL AND finance_recurring_expense__expense_belongs_to IS NULL AND finance_recurring_expense__start_month IS NULL AND finance_recurring_expense__end_month IS NULL AND finance_recurring_expense__reminder_days IS NULL AND finance_recurring_expense__status IS NULL AND finance_recurring_expense__created_by IS NULL AND finance_recurring_expense__updated_by IS NULL AND finance_recurring_expense__created_at IS NULL AND finance_recurring_expense__updated_at IS NULL AND finance_recurring_expense__terminated_at IS NULL)`
- `lab_excluded_finance_recurring_expense_period`
  `CHECK (kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__id IS NULL AND finance_recurring_expense_period__recurring_id IS NULL AND finance_recurring_expense_period__period_month IS NULL AND finance_recurring_expense_period__due_date IS NULL AND finance_recurring_expense_period__branch_id IS NULL AND finance_recurring_expense_period__category_id IS NULL AND finance_recurring_expense_period__beneficiary_name IS NULL AND finance_recurring_expense_period__bank_account IS NULL AND finance_recurring_expense_period__bank_name IS NULL AND finance_recurring_expense_period__amount IS NULL AND finance_recurring_expense_period__default_amount IS NULL AND finance_recurring_expense_period__expected_amount IS NULL AND finance_recurring_expense_period__reminder_days IS NULL AND finance_recurring_expense_period__status IS NULL AND finance_recurring_expense_period__request_id IS NULL AND finance_recurring_expense_period__skip_reason IS NULL AND finance_recurring_expense_period__created_at IS NULL AND finance_recurring_expense_period__updated_at IS NULL)`
- `lab_kind_expense_record`
  `CHECK (kind = ANY (ARRAY['expense'::text, 'finance_expense_request'::text, 'finance_recurring_expense'::text, 'finance_recurring_expense_period'::text]))`
- `lab_required_expense`
  `CHECK (NOT kind = 'expense'::text OR expense__id IS NOT NULL AND expense__branch_id IS NOT NULL AND expense__code IS NOT NULL AND expense__category_id IS NOT NULL AND expense__class_snapshot IS NOT NULL AND expense__kind IS NOT NULL AND expense__payment_source IS NOT NULL AND expense__requested_by IS NOT NULL AND expense__recipient_name IS NOT NULL AND expense__reason IS NOT NULL AND expense__amount IS NOT NULL AND expense__recognized_on IS NOT NULL AND expense__approval_threshold_snapshot IS NOT NULL AND expense__status IS NOT NULL AND expense__created_at IS NOT NULL)`
- `lab_required_finance_expense_request`
  `CHECK (NOT kind = 'finance_expense_request'::text OR finance_expense_request__id IS NOT NULL AND finance_expense_request__code IS NOT NULL AND finance_expense_request__kind IS NOT NULL AND finance_expense_request__branch_id IS NOT NULL AND finance_expense_request__category_id IS NOT NULL AND finance_expense_request__amount IS NOT NULL AND finance_expense_request__expense_on IS NOT NULL AND finance_expense_request__description IS NOT NULL AND finance_expense_request__beneficiary_name IS NOT NULL AND finance_expense_request__bank_account IS NOT NULL AND finance_expense_request__bank_name IS NOT NULL AND finance_expense_request__requested_by IS NOT NULL AND finance_expense_request__requested_at IS NOT NULL AND finance_expense_request__status IS NOT NULL AND finance_expense_request__category_type IS NOT NULL AND finance_expense_request__recognition_mode IS NOT NULL AND finance_expense_request__origin IS NOT NULL)`
- `lab_required_finance_recurring_expense`
  `CHECK (NOT kind = 'finance_recurring_expense'::text OR finance_recurring_expense__id IS NOT NULL AND finance_recurring_expense__branch_id IS NOT NULL AND finance_recurring_expense__category_id IS NOT NULL AND finance_recurring_expense__beneficiary_name IS NOT NULL AND finance_recurring_expense__bank_account IS NOT NULL AND finance_recurring_expense__bank_name IS NOT NULL AND finance_recurring_expense__due_day IS NOT NULL AND finance_recurring_expense__expense_belongs_to IS NOT NULL AND finance_recurring_expense__start_month IS NOT NULL AND finance_recurring_expense__reminder_days IS NOT NULL AND finance_recurring_expense__status IS NOT NULL AND finance_recurring_expense__created_by IS NOT NULL AND finance_recurring_expense__updated_by IS NOT NULL AND finance_recurring_expense__created_at IS NOT NULL AND finance_recurring_expense__updated_at IS NOT NULL)`
- `lab_required_finance_recurring_expense_period`
  `CHECK (NOT kind = 'finance_recurring_expense_period'::text OR finance_recurring_expense_period__id IS NOT NULL AND finance_recurring_expense_period__recurring_id IS NOT NULL AND finance_recurring_expense_period__period_month IS NOT NULL AND finance_recurring_expense_period__due_date IS NOT NULL AND finance_recurring_expense_period__branch_id IS NOT NULL AND finance_recurring_expense_period__category_id IS NOT NULL AND finance_recurring_expense_period__beneficiary_name IS NOT NULL AND finance_recurring_expense_period__bank_account IS NOT NULL AND finance_recurring_expense_period__bank_name IS NOT NULL AND finance_recurring_expense_period__reminder_days IS NOT NULL AND finance_recurring_expense_period__status IS NOT NULL AND finance_recurring_expense_period__created_at IS NOT NULL AND finance_recurring_expense_period__updated_at IS NOT NULL)`

## expense_detail

Expense lines, approvals, payments, allocations and stock-receipt links.

**Loại bản ghi** `expense_approval`, `expense_line`, `expense_payment`, `finance_expense_allocation`, `finance_request_stock_receipt`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `expense_line__id` | `uuid` |  |
| `expense_line__expense_id` | `uuid` |  |
| `expense_line__description` | `character varying(200)` |  |
| `expense_line__quantity` | `numeric(18,3)` |  |
| `expense_line__unit_price` | `numeric(18,0)` |  |
| `expense_line__amount` | `numeric(18,0)` |  |
| `expense_line__created_at` | `timestamp with time zone` |  |
| `expense_approval__id` | `uuid` |  |
| `expense_approval__expense_id` | `uuid` |  |
| `expense_approval__actor_id` | `uuid` |  |
| `expense_approval__role_snapshot` | `character varying(60)` |  |
| `expense_approval__decision` | `character varying(20)` |  |
| `expense_approval__approved_amount` | `numeric(18,0)` |  |
| `expense_approval__note` | `text` |  |
| `expense_approval__created_at` | `timestamp with time zone` |  |
| `expense_payment__id` | `uuid` |  |
| `expense_payment__expense_id` | `uuid` |  |
| `expense_payment__account_id` | `uuid` |  |
| `expense_payment__amount` | `numeric(18,0)` |  |
| `expense_payment__status` | `character varying(20)` |  |
| `expense_payment__external_reference` | `character varying(200)` |  |
| `expense_payment__paid_at` | `timestamp with time zone` |  |
| `expense_payment__processed_by` | `uuid` |  |
| `expense_payment__idempotency_key` | `character varying(100)` |  |
| `expense_payment__created_at` | `timestamp with time zone` |  |
| `finance_expense_allocation__id` | `uuid` |  |
| `finance_expense_allocation__request_id` | `uuid` |  |
| `finance_expense_allocation__branch_id` | `uuid` |  |
| `finance_expense_allocation__category_id` | `uuid` |  |
| `finance_expense_allocation__period_month` | `date` |  |
| `finance_expense_allocation__seq` | `integer` |  |
| `finance_expense_allocation__amount` | `bigint` |  |
| `finance_expense_allocation__status` | `character varying(12)` |  |
| `finance_expense_allocation__created_at` | `timestamp with time zone` |  |
| `finance_request_stock_receipt__request_id` | `uuid` |  |
| `finance_request_stock_receipt__receipt_id` | `uuid` |  |
| `finance_request_stock_receipt__amount` | `numeric(14,2)` |  |
| `finance_request_stock_receipt__active` | `boolean` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX expense_approval_pkey ON gcmb_store.expense_detail USING btree (expense_approval__id)`
- `CREATE UNIQUE INDEX expense_line_pkey ON gcmb_store.expense_detail USING btree (expense_line__id)`
- `CREATE UNIQUE INDEX expense_payment_idempotency_key_key ON gcmb_store.expense_detail USING btree (expense_payment__idempotency_key)`
- `CREATE UNIQUE INDEX expense_payment_pkey ON gcmb_store.expense_detail USING btree (expense_payment__id)`
- `CREATE UNIQUE INDEX finance_expense_allocation_pkey ON gcmb_store.expense_detail USING btree (finance_expense_allocation__id)`
- `CREATE UNIQUE INDEX finance_expense_allocation_request_id_period_month_key ON gcmb_store.expense_detail USING btree (finance_expense_allocation__request_id, finance_expense_allocation__period_month)`
- `CREATE UNIQUE INDEX finance_expense_allocation_request_id_seq_key ON gcmb_store.expense_detail USING btree (finance_expense_allocation__request_id, finance_expense_allocation__seq)`
- `CREATE UNIQUE INDEX finance_request_stock_receipt_active ON gcmb_store.expense_detail USING btree (finance_request_stock_receipt__receipt_id) WHERE finance_request_stock_receipt__active`
- `CREATE UNIQUE INDEX finance_request_stock_receipt_pkey ON gcmb_store.expense_detail USING btree (finance_request_stock_receipt__request_id, finance_request_stock_receipt__receipt_id)`
- `CREATE UNIQUE INDEX uq_expense_paid ON gcmb_store.expense_detail USING btree (expense_payment__expense_id) WHERE ((expense_payment__status)::text = 'PAID'::text)`
- `CREATE UNIQUE INDEX uq_expense_pending ON gcmb_store.expense_detail USING btree (expense_payment__expense_id) WHERE ((expense_payment__status)::text = 'PENDING'::text)`

### Khóa ngoại đi ra

- `expense_approval_actor_id_fkey`
  `FOREIGN KEY (expense_approval__actor_id) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `expense_approval_expense_id_fkey`
  `FOREIGN KEY (expense_approval__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `expense_line_expense_id_fkey`
  `FOREIGN KEY (expense_line__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `expense_payment_account_id_fkey`
  `FOREIGN KEY (expense_payment__account_id) REFERENCES gcmb_store.financial_account(financial_account__id) ON DELETE RESTRICT`
- `expense_payment_expense_id_fkey`
  `FOREIGN KEY (expense_payment__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `expense_payment_processed_by_fkey`
  `FOREIGN KEY (expense_payment__processed_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `finance_expense_allocation_branch_id_fkey`
  `FOREIGN KEY (finance_expense_allocation__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `finance_expense_allocation_category_id_fkey`
  `FOREIGN KEY (finance_expense_allocation__category_id) REFERENCES gcmb_store.catalog_entry(finance_expense_category__id)`
- `finance_expense_allocation_request_id_fkey`
  `FOREIGN KEY (finance_expense_allocation__request_id) REFERENCES gcmb_store.expense_record(finance_expense_request__id)`
- `finance_request_stock_receipt_receipt_id_fkey`
  `FOREIGN KEY (finance_request_stock_receipt__receipt_id) REFERENCES gcmb_store.stock_document(stock_receipt__id) ON DELETE RESTRICT`
- `finance_request_stock_receipt_request_id_fkey`
  `FOREIGN KEY (finance_request_stock_receipt__request_id) REFERENCES gcmb_store.expense_record(finance_expense_request__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `expense_approval_approved_amount_check`
  `CHECK (NOT kind = 'expense_approval'::text OR expense_approval__approved_amount IS NULL OR expense_approval__approved_amount > 0::numeric)`
- `expense_approval_decision_check`
  `CHECK (NOT kind = 'expense_approval'::text OR (expense_approval__decision::text = ANY (ARRAY['APPROVE'::character varying::text, 'REJECT'::character varying::text, 'RETURN'::character varying::text])))`
- `expense_approval_pkey`
  `UNIQUE (expense_approval__id)`
- `expense_detail_kind_not_null`
  `NOT NULL kind`
- `expense_line_check`
  `CHECK (NOT kind = 'expense_line'::text OR expense_line__quantity > 0::numeric AND expense_line__unit_price >= 0::numeric AND expense_line__amount = round(expense_line__quantity * expense_line__unit_price, 0))`
- `expense_line_pkey`
  `UNIQUE (expense_line__id)`
- `expense_payment_amount_check`
  `CHECK (NOT kind = 'expense_payment'::text OR expense_payment__amount > 0::numeric)`
- `expense_payment_check`
  `CHECK (NOT kind = 'expense_payment'::text OR expense_payment__status::text <> 'PAID'::text OR expense_payment__paid_at IS NOT NULL)`
- `expense_payment_idempotency_key_key`
  `UNIQUE (expense_payment__idempotency_key)`
- `expense_payment_pkey`
  `UNIQUE (expense_payment__id)`
- `expense_payment_status_check`
  `CHECK (NOT kind = 'expense_payment'::text OR (expense_payment__status::text = ANY (ARRAY['PENDING'::character varying::text, 'PAID'::character varying::text, 'FAILED'::character varying::text])))`
- `finance_expense_allocation_amount_check`
  `CHECK (NOT kind = 'finance_expense_allocation'::text OR finance_expense_allocation__amount > 0)`
- `finance_expense_allocation_period_month_check`
  `CHECK (NOT kind = 'finance_expense_allocation'::text OR finance_expense_allocation__period_month = date_trunc('month'::text, finance_expense_allocation__period_month::timestamp with time zone)::date)`
- `finance_expense_allocation_pkey`
  `UNIQUE (finance_expense_allocation__id)`
- `finance_expense_allocation_request_id_period_month_key`
  `UNIQUE (finance_expense_allocation__request_id, finance_expense_allocation__period_month)`
- `finance_expense_allocation_request_id_seq_key`
  `UNIQUE (finance_expense_allocation__request_id, finance_expense_allocation__seq)`
- `finance_expense_allocation_seq_check`
  `CHECK (NOT kind = 'finance_expense_allocation'::text OR finance_expense_allocation__seq >= 1 AND finance_expense_allocation__seq <= 60)`
- `finance_expense_allocation_status_check`
  `CHECK (NOT kind = 'finance_expense_allocation'::text OR (finance_expense_allocation__status::text = ANY (ARRAY['SCHEDULED'::character varying::text, 'CANCELLED'::character varying::text])))`
- `finance_request_stock_receipt_amount_check`
  `CHECK (NOT kind = 'finance_request_stock_receipt'::text OR finance_request_stock_receipt__amount > 0::numeric)`
- `finance_request_stock_receipt_pkey`
  `UNIQUE (finance_request_stock_receipt__request_id, finance_request_stock_receipt__receipt_id)`
- `lab_excluded_expense_approval`
  `CHECK (kind = 'expense_approval'::text OR expense_approval__id IS NULL AND expense_approval__expense_id IS NULL AND expense_approval__actor_id IS NULL AND expense_approval__role_snapshot IS NULL AND expense_approval__decision IS NULL AND expense_approval__approved_amount IS NULL AND expense_approval__note IS NULL AND expense_approval__created_at IS NULL)`
- `lab_excluded_expense_line`
  `CHECK (kind = 'expense_line'::text OR expense_line__id IS NULL AND expense_line__expense_id IS NULL AND expense_line__description IS NULL AND expense_line__quantity IS NULL AND expense_line__unit_price IS NULL AND expense_line__amount IS NULL AND expense_line__created_at IS NULL)`
- `lab_excluded_expense_payment`
  `CHECK (kind = 'expense_payment'::text OR expense_payment__id IS NULL AND expense_payment__expense_id IS NULL AND expense_payment__account_id IS NULL AND expense_payment__amount IS NULL AND expense_payment__status IS NULL AND expense_payment__external_reference IS NULL AND expense_payment__paid_at IS NULL AND expense_payment__processed_by IS NULL AND expense_payment__idempotency_key IS NULL AND expense_payment__created_at IS NULL)`
- `lab_excluded_finance_expense_allocation`
  `CHECK (kind = 'finance_expense_allocation'::text OR finance_expense_allocation__id IS NULL AND finance_expense_allocation__request_id IS NULL AND finance_expense_allocation__branch_id IS NULL AND finance_expense_allocation__category_id IS NULL AND finance_expense_allocation__period_month IS NULL AND finance_expense_allocation__seq IS NULL AND finance_expense_allocation__amount IS NULL AND finance_expense_allocation__status IS NULL AND finance_expense_allocation__created_at IS NULL)`
- `lab_excluded_finance_request_stock_receipt`
  `CHECK (kind = 'finance_request_stock_receipt'::text OR finance_request_stock_receipt__request_id IS NULL AND finance_request_stock_receipt__receipt_id IS NULL AND finance_request_stock_receipt__amount IS NULL AND finance_request_stock_receipt__active IS NULL)`
- `lab_kind_expense_detail`
  `CHECK (kind = ANY (ARRAY['expense_line'::text, 'expense_approval'::text, 'expense_payment'::text, 'finance_expense_allocation'::text, 'finance_request_stock_receipt'::text]))`
- `lab_required_expense_approval`
  `CHECK (NOT kind = 'expense_approval'::text OR expense_approval__id IS NOT NULL AND expense_approval__expense_id IS NOT NULL AND expense_approval__actor_id IS NOT NULL AND expense_approval__role_snapshot IS NOT NULL AND expense_approval__decision IS NOT NULL AND expense_approval__created_at IS NOT NULL)`
- `lab_required_expense_line`
  `CHECK (NOT kind = 'expense_line'::text OR expense_line__id IS NOT NULL AND expense_line__expense_id IS NOT NULL AND expense_line__description IS NOT NULL AND expense_line__quantity IS NOT NULL AND expense_line__unit_price IS NOT NULL AND expense_line__amount IS NOT NULL AND expense_line__created_at IS NOT NULL)`
- `lab_required_expense_payment`
  `CHECK (NOT kind = 'expense_payment'::text OR expense_payment__id IS NOT NULL AND expense_payment__expense_id IS NOT NULL AND expense_payment__account_id IS NOT NULL AND expense_payment__amount IS NOT NULL AND expense_payment__status IS NOT NULL AND expense_payment__processed_by IS NOT NULL AND expense_payment__idempotency_key IS NOT NULL AND expense_payment__created_at IS NOT NULL)`
- `lab_required_finance_expense_allocation`
  `CHECK (NOT kind = 'finance_expense_allocation'::text OR finance_expense_allocation__id IS NOT NULL AND finance_expense_allocation__request_id IS NOT NULL AND finance_expense_allocation__branch_id IS NOT NULL AND finance_expense_allocation__category_id IS NOT NULL AND finance_expense_allocation__period_month IS NOT NULL AND finance_expense_allocation__seq IS NOT NULL AND finance_expense_allocation__amount IS NOT NULL AND finance_expense_allocation__status IS NOT NULL AND finance_expense_allocation__created_at IS NOT NULL)`
- `lab_required_finance_request_stock_receipt`
  `CHECK (NOT kind = 'finance_request_stock_receipt'::text OR finance_request_stock_receipt__request_id IS NOT NULL AND finance_request_stock_receipt__receipt_id IS NOT NULL AND finance_request_stock_receipt__amount IS NOT NULL AND finance_request_stock_receipt__active IS NOT NULL)`

## ledger_transaction

Posted ledger events and business adjustments.

**Loại bản ghi** `business_adjustment`, `financial_transaction`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `financial_transaction__id` | `uuid` |  |
| `financial_transaction__period_id` | `uuid` |  |
| `financial_transaction__booking_date` | `date` |  |
| `financial_transaction__occurred_at` | `timestamp with time zone` |  |
| `financial_transaction__kind` | `character varying(25)` |  |
| `financial_transaction__payment_id` | `uuid` |  |
| `financial_transaction__refund_id` | `uuid` |  |
| `financial_transaction__expense_payment_id` | `uuid` |  |
| `financial_transaction__salary_payment_id` | `uuid` |  |
| `financial_transaction__salary_advance_id` | `uuid` |  |
| `financial_transaction__fund_transfer_id` | `uuid` |  |
| `financial_transaction__adjusts_transaction_id` | `uuid` |  |
| `financial_transaction__reason` | `text` |  |
| `financial_transaction__created_by` | `uuid` |  |
| `financial_transaction__idempotency_key` | `character varying(100)` |  |
| `financial_transaction__created_at` | `timestamp with time zone` |  |
| `business_adjustment__id` | `uuid` |  |
| `business_adjustment__period_id` | `uuid` |  |
| `business_adjustment__branch_id` | `uuid` |  |
| `business_adjustment__bill_id` | `uuid` |  |
| `business_adjustment__expense_id` | `uuid` |  |
| `business_adjustment__amount_signed` | `numeric(18,0)` |  |
| `business_adjustment__reason` | `text` |  |
| `business_adjustment__created_by` | `uuid` |  |
| `business_adjustment__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX business_adjustment_pkey ON gcmb_store.ledger_transaction USING btree (business_adjustment__id)`
- `CREATE UNIQUE INDEX financial_transaction_expense_payment_id_key ON gcmb_store.ledger_transaction USING btree (financial_transaction__expense_payment_id)`
- `CREATE UNIQUE INDEX financial_transaction_fund_transfer_id_key ON gcmb_store.ledger_transaction USING btree (financial_transaction__fund_transfer_id)`
- `CREATE UNIQUE INDEX financial_transaction_idempotency_key_key ON gcmb_store.ledger_transaction USING btree (financial_transaction__idempotency_key)`
- `CREATE UNIQUE INDEX financial_transaction_payment_id_key ON gcmb_store.ledger_transaction USING btree (financial_transaction__payment_id)`
- `CREATE UNIQUE INDEX financial_transaction_pkey ON gcmb_store.ledger_transaction USING btree (financial_transaction__id)`
- `CREATE UNIQUE INDEX financial_transaction_refund_id_key ON gcmb_store.ledger_transaction USING btree (financial_transaction__refund_id)`
- `CREATE UNIQUE INDEX financial_transaction_salary_advance_id_key ON gcmb_store.ledger_transaction USING btree (financial_transaction__salary_advance_id)`
- `CREATE UNIQUE INDEX financial_transaction_salary_payment_id_key ON gcmb_store.ledger_transaction USING btree (financial_transaction__salary_payment_id)`

### Khóa ngoại đi ra

- `business_adjustment_bill_id_fkey`
  `FOREIGN KEY (business_adjustment__bill_id) REFERENCES gcmb_store.booking(bill__id) ON DELETE RESTRICT`
- `business_adjustment_branch_id_fkey`
  `FOREIGN KEY (business_adjustment__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `business_adjustment_created_by_fkey`
  `FOREIGN KEY (business_adjustment__created_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `business_adjustment_expense_id_fkey`
  `FOREIGN KEY (business_adjustment__expense_id) REFERENCES gcmb_store.expense_record(expense__id) ON DELETE RESTRICT`
- `business_adjustment_period_id_fkey`
  `FOREIGN KEY (business_adjustment__period_id) REFERENCES gcmb_store.period_control(financial_period__id) ON DELETE RESTRICT`
- `financial_transaction_adjusts_transaction_id_fkey`
  `FOREIGN KEY (financial_transaction__adjusts_transaction_id) REFERENCES gcmb_store.ledger_transaction(financial_transaction__id) ON DELETE RESTRICT`
- `financial_transaction_created_by_fkey`
  `FOREIGN KEY (financial_transaction__created_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `financial_transaction_expense_payment_id_fkey`
  `FOREIGN KEY (financial_transaction__expense_payment_id) REFERENCES gcmb_store.expense_detail(expense_payment__id) ON DELETE RESTRICT`
- `financial_transaction_fund_transfer_id_fkey`
  `FOREIGN KEY (financial_transaction__fund_transfer_id) REFERENCES gcmb_store.fund_transfer_record(fund_transfer__id) ON DELETE RESTRICT`
- `financial_transaction_payment_id_fkey`
  `FOREIGN KEY (financial_transaction__payment_id) REFERENCES gcmb_store.customer_money_record(payment__id) ON DELETE RESTRICT`
- `financial_transaction_period_id_fkey`
  `FOREIGN KEY (financial_transaction__period_id) REFERENCES gcmb_store.period_control(financial_period__id) ON DELETE RESTRICT`
- `financial_transaction_refund_id_fkey`
  `FOREIGN KEY (financial_transaction__refund_id) REFERENCES gcmb_store.customer_money_record(refund_request__id) ON DELETE RESTRICT`
- `financial_transaction_salary_advance_id_fkey`
  `FOREIGN KEY (financial_transaction__salary_advance_id) REFERENCES gcmb_store.payroll_disbursement(salary_advance__id) ON DELETE RESTRICT`
- `financial_transaction_salary_payment_id_fkey`
  `FOREIGN KEY (financial_transaction__salary_payment_id) REFERENCES gcmb_store.payroll_disbursement(salary_payment__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `business_adjustment_amount_signed_check`
  `CHECK (NOT kind = 'business_adjustment'::text OR business_adjustment__amount_signed <> 0::numeric)`
- `business_adjustment_check`
  `CHECK (NOT kind = 'business_adjustment'::text OR num_nonnulls(business_adjustment__bill_id, business_adjustment__expense_id) = 1)`
- `business_adjustment_pkey`
  `UNIQUE (business_adjustment__id)`
- `financial_transaction_check`
  `CHECK (NOT kind = 'financial_transaction'::text OR financial_transaction__kind::text = 'OPENING'::text AND num_nonnulls(financial_transaction__payment_id, financial_transaction__refund_id, financial_transaction__expense_payment_id, financial_transaction__salary_payment_id, financial_transaction__salary_advance_id, financial_transaction__fund_transfer_id, financial_transaction__adjusts_transaction_id) = 0 OR financial_transaction__kind::text <> 'OPENING'::text AND num_nonnulls(financial_transaction__payment_id, financial_transaction__refund_id, financial_transaction__expense_payment_id, financial_transaction__salary_payment_id, financial_transaction__salary_advance_id, financial_transaction__fund_transfer_id, financial_transaction__adjusts_transaction_id) = 1)`
- `financial_transaction_check1`
  `CHECK (NOT kind = 'financial_transaction'::text OR (financial_transaction__payment_id IS NULL OR financial_transaction__kind::text = 'PAYMENT'::text) AND (financial_transaction__refund_id IS NULL OR financial_transaction__kind::text = 'REFUND'::text) AND (financial_transaction__expense_payment_id IS NULL OR financial_transaction__kind::text = 'EXPENSE'::text) AND (financial_transaction__salary_payment_id IS NULL OR financial_transaction__kind::text = 'SALARY'::text) AND (financial_transaction__salary_advance_id IS NULL OR financial_transaction__kind::text = 'ADVANCE'::text) AND (financial_transaction__fund_transfer_id IS NULL OR financial_transaction__kind::text = 'TRANSFER'::text) AND (financial_transaction__adjusts_transaction_id IS NULL OR financial_transaction__kind::text = 'ADJUSTMENT'::text))`
- `financial_transaction_expense_payment_id_key`
  `UNIQUE (financial_transaction__expense_payment_id)`
- `financial_transaction_fund_transfer_id_key`
  `UNIQUE (financial_transaction__fund_transfer_id)`
- `financial_transaction_idempotency_key_key`
  `UNIQUE (financial_transaction__idempotency_key)`
- `financial_transaction_kind_check`
  `CHECK (NOT kind = 'financial_transaction'::text OR (financial_transaction__kind::text = ANY (ARRAY['PAYMENT'::character varying::text, 'REFUND'::character varying::text, 'EXPENSE'::character varying::text, 'SALARY'::character varying::text, 'ADVANCE'::character varying::text, 'TRANSFER'::character varying::text, 'OPENING'::character varying::text, 'ADJUSTMENT'::character varying::text])))`
- `financial_transaction_payment_id_key`
  `UNIQUE (financial_transaction__payment_id)`
- `financial_transaction_pkey`
  `UNIQUE (financial_transaction__id)`
- `financial_transaction_refund_id_key`
  `UNIQUE (financial_transaction__refund_id)`
- `financial_transaction_salary_advance_id_key`
  `UNIQUE (financial_transaction__salary_advance_id)`
- `financial_transaction_salary_payment_id_key`
  `UNIQUE (financial_transaction__salary_payment_id)`
- `lab_excluded_business_adjustment`
  `CHECK (kind = 'business_adjustment'::text OR business_adjustment__id IS NULL AND business_adjustment__period_id IS NULL AND business_adjustment__branch_id IS NULL AND business_adjustment__bill_id IS NULL AND business_adjustment__expense_id IS NULL AND business_adjustment__amount_signed IS NULL AND business_adjustment__reason IS NULL AND business_adjustment__created_by IS NULL AND business_adjustment__created_at IS NULL)`
- `lab_excluded_financial_transaction`
  `CHECK (kind = 'financial_transaction'::text OR financial_transaction__id IS NULL AND financial_transaction__period_id IS NULL AND financial_transaction__booking_date IS NULL AND financial_transaction__occurred_at IS NULL AND financial_transaction__kind IS NULL AND financial_transaction__payment_id IS NULL AND financial_transaction__refund_id IS NULL AND financial_transaction__expense_payment_id IS NULL AND financial_transaction__salary_payment_id IS NULL AND financial_transaction__salary_advance_id IS NULL AND financial_transaction__fund_transfer_id IS NULL AND financial_transaction__adjusts_transaction_id IS NULL AND financial_transaction__reason IS NULL AND financial_transaction__created_by IS NULL AND financial_transaction__idempotency_key IS NULL AND financial_transaction__created_at IS NULL)`
- `lab_kind_ledger_transaction`
  `CHECK (kind = ANY (ARRAY['financial_transaction'::text, 'business_adjustment'::text]))`
- `lab_required_business_adjustment`
  `CHECK (NOT kind = 'business_adjustment'::text OR business_adjustment__id IS NOT NULL AND business_adjustment__period_id IS NOT NULL AND business_adjustment__branch_id IS NOT NULL AND business_adjustment__amount_signed IS NOT NULL AND business_adjustment__reason IS NOT NULL AND business_adjustment__created_by IS NOT NULL AND business_adjustment__created_at IS NOT NULL)`
- `lab_required_financial_transaction`
  `CHECK (NOT kind = 'financial_transaction'::text OR financial_transaction__id IS NOT NULL AND financial_transaction__period_id IS NOT NULL AND financial_transaction__booking_date IS NOT NULL AND financial_transaction__occurred_at IS NOT NULL AND financial_transaction__kind IS NOT NULL AND financial_transaction__reason IS NOT NULL AND financial_transaction__idempotency_key IS NOT NULL AND financial_transaction__created_at IS NOT NULL)`
- `ledger_transaction_kind_not_null`
  `NOT NULL kind`

## financial_entry

Signed entries posted to accounts and optionally scoped to a branch.

**Loại bản ghi** `financial_entry`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `financial_entry__id` | `uuid` |  |
| `financial_entry__transaction_id` | `uuid` |  |
| `financial_entry__account_id` | `uuid` |  |
| `financial_entry__branch_id` | `uuid` |  |
| `financial_entry__amount_signed` | `numeric(18,0)` |  |
| `financial_entry__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX financial_entry_pkey ON gcmb_store.financial_entry USING btree (financial_entry__id)`
- `CREATE UNIQUE INDEX financial_entry_transaction_id_account_id_branch_id_key ON gcmb_store.financial_entry USING btree (financial_entry__transaction_id, financial_entry__account_id, financial_entry__branch_id)`

### Khóa ngoại đi ra

- `financial_entry_account_id_fkey`
  `FOREIGN KEY (financial_entry__account_id) REFERENCES gcmb_store.financial_account(financial_account__id) ON DELETE RESTRICT`
- `financial_entry_branch_id_fkey`
  `FOREIGN KEY (financial_entry__branch_id) REFERENCES gcmb_store.branch(branch__id) ON DELETE RESTRICT`
- `financial_entry_transaction_id_fkey`
  `FOREIGN KEY (financial_entry__transaction_id) REFERENCES gcmb_store.ledger_transaction(financial_transaction__id) ON DELETE RESTRICT`

### Ràng buộc khác

- `financial_entry_amount_signed_check`
  `CHECK (NOT kind = 'financial_entry'::text OR financial_entry__amount_signed <> 0::numeric)`
- `financial_entry_kind_not_null`
  `NOT NULL kind`
- `financial_entry_pkey`
  `UNIQUE (financial_entry__id)`
- `financial_entry_transaction_id_account_id_branch_id_key`
  `UNIQUE (financial_entry__transaction_id, financial_entry__account_id, financial_entry__branch_id)`
- `lab_excluded_financial_entry`
  `CHECK (kind = 'financial_entry'::text OR financial_entry__id IS NULL AND financial_entry__transaction_id IS NULL AND financial_entry__account_id IS NULL AND financial_entry__branch_id IS NULL AND financial_entry__amount_signed IS NULL AND financial_entry__created_at IS NULL)`
- `lab_kind_financial_entry`
  `CHECK (kind = 'financial_entry'::text)`
- `lab_required_financial_entry`
  `CHECK (NOT kind = 'financial_entry'::text OR financial_entry__id IS NOT NULL AND financial_entry__transaction_id IS NOT NULL AND financial_entry__account_id IS NOT NULL AND financial_entry__amount_signed IS NOT NULL AND financial_entry__created_at IS NOT NULL)`

## report_io

Source import lineage and export job records.

**Loại bản ghi** `export_job`, `source_import_batch`, `source_import_record`

| Cột vật lý | Kiểu PostgreSQL | NOT NULL vật lý |
| --- | --- | --- |
| `kind` | `text` | Có |
| `source_import_batch__id` | `uuid` |  |
| `source_import_batch__branch_id` | `uuid` |  |
| `source_import_batch__source_system` | `character varying(40)` |  |
| `source_import_batch__source_file` | `text` |  |
| `source_import_batch__source_sha256` | `character(64)` |  |
| `source_import_batch__period_start` | `date` |  |
| `source_import_batch__period_end` | `date` |  |
| `source_import_batch__row_count` | `integer` |  |
| `source_import_batch__imported_at` | `timestamp with time zone` |  |
| `source_import_record__id` | `uuid` |  |
| `source_import_record__batch_id` | `uuid` |  |
| `source_import_record__branch_id` | `uuid` |  |
| `source_import_record__record_type` | `character varying(40)` |  |
| `source_import_record__source_sheet` | `text` |  |
| `source_import_record__source_row` | `integer` |  |
| `source_import_record__business_date` | `date` |  |
| `source_import_record__source_key` | `text` |  |
| `source_import_record__payload` | `jsonb` |  |
| `source_import_record__imported_at` | `timestamp with time zone` |  |
| `export_job__id` | `uuid` |  |
| `export_job__kind` | `character varying(25)` |  |
| `export_job__payroll_period_id` | `uuid` |  |
| `export_job__requested_by` | `uuid` |  |
| `export_job__filters` | `jsonb` |  |
| `export_job__status` | `character varying(20)` |  |
| `export_job__attachment_id` | `uuid` |  |
| `export_job__completed_at` | `timestamp with time zone` |  |
| `export_job__created_at` | `timestamp with time zone` |  |

### Chỉ mục duy nhất

- `CREATE UNIQUE INDEX export_job_pkey ON gcmb_store.report_io USING btree (export_job__id)`
- `CREATE UNIQUE INDEX source_import_batch_branch_id_source_system_source_sha256_key ON gcmb_store.report_io USING btree (source_import_batch__branch_id, source_import_batch__source_system, source_import_batch__source_sha256)`
- `CREATE UNIQUE INDEX source_import_batch_pkey ON gcmb_store.report_io USING btree (source_import_batch__id)`
- `CREATE UNIQUE INDEX source_import_record_batch_id_source_sheet_source_row_key ON gcmb_store.report_io USING btree (source_import_record__batch_id, source_import_record__source_sheet, source_import_record__source_row)`
- `CREATE UNIQUE INDEX source_import_record_pkey ON gcmb_store.report_io USING btree (source_import_record__id)`

### Khóa ngoại đi ra

- `export_job_attachment_id_fkey`
  `FOREIGN KEY (export_job__attachment_id) REFERENCES gcmb_store.file_record(attachment__id) ON DELETE RESTRICT`
- `export_job_payroll_period_id_fkey`
  `FOREIGN KEY (export_job__payroll_period_id) REFERENCES gcmb_store.period_control(payroll_period__id) ON DELETE RESTRICT`
- `export_job_requested_by_fkey`
  `FOREIGN KEY (export_job__requested_by) REFERENCES gcmb_store.user_account(user_account__id) ON DELETE RESTRICT`
- `source_import_batch_branch_id_fkey`
  `FOREIGN KEY (source_import_batch__branch_id) REFERENCES gcmb_store.branch(branch__id)`
- `source_import_record_batch_id_fkey`
  `FOREIGN KEY (source_import_record__batch_id) REFERENCES gcmb_store.report_io(source_import_batch__id)`
- `source_import_record_branch_id_fkey`
  `FOREIGN KEY (source_import_record__branch_id) REFERENCES gcmb_store.branch(branch__id)`

### Ràng buộc khác

- `export_job_check`
  `CHECK (NOT kind = 'export_job'::text OR (export_job__kind::text = 'PAYROLL'::text) = (export_job__payroll_period_id IS NOT NULL))`
- `export_job_kind_check`
  `CHECK (NOT kind = 'export_job'::text OR (export_job__kind::text = ANY (ARRAY['PAYROLL'::character varying::text, 'TAX_SOURCE'::character varying::text, 'EXPENSE_EVIDENCE'::character varying::text])))`
- `export_job_pkey`
  `UNIQUE (export_job__id)`
- `export_job_status_check`
  `CHECK (NOT kind = 'export_job'::text OR (export_job__status::text = ANY (ARRAY['PENDING'::character varying::text, 'COMPLETED'::character varying::text, 'FAILED'::character varying::text])))`
- `lab_excluded_export_job`
  `CHECK (kind = 'export_job'::text OR export_job__id IS NULL AND export_job__kind IS NULL AND export_job__payroll_period_id IS NULL AND export_job__requested_by IS NULL AND export_job__filters IS NULL AND export_job__status IS NULL AND export_job__attachment_id IS NULL AND export_job__completed_at IS NULL AND export_job__created_at IS NULL)`
- `lab_excluded_source_import_batch`
  `CHECK (kind = 'source_import_batch'::text OR source_import_batch__id IS NULL AND source_import_batch__branch_id IS NULL AND source_import_batch__source_system IS NULL AND source_import_batch__source_file IS NULL AND source_import_batch__source_sha256 IS NULL AND source_import_batch__period_start IS NULL AND source_import_batch__period_end IS NULL AND source_import_batch__row_count IS NULL AND source_import_batch__imported_at IS NULL)`
- `lab_excluded_source_import_record`
  `CHECK (kind = 'source_import_record'::text OR source_import_record__id IS NULL AND source_import_record__batch_id IS NULL AND source_import_record__branch_id IS NULL AND source_import_record__record_type IS NULL AND source_import_record__source_sheet IS NULL AND source_import_record__source_row IS NULL AND source_import_record__business_date IS NULL AND source_import_record__source_key IS NULL AND source_import_record__payload IS NULL AND source_import_record__imported_at IS NULL)`
- `lab_kind_report_io`
  `CHECK (kind = ANY (ARRAY['source_import_batch'::text, 'source_import_record'::text, 'export_job'::text]))`
- `lab_required_export_job`
  `CHECK (NOT kind = 'export_job'::text OR export_job__id IS NOT NULL AND export_job__kind IS NOT NULL AND export_job__requested_by IS NOT NULL AND export_job__filters IS NOT NULL AND export_job__status IS NOT NULL AND export_job__created_at IS NOT NULL)`
- `lab_required_source_import_batch`
  `CHECK (NOT kind = 'source_import_batch'::text OR source_import_batch__id IS NOT NULL AND source_import_batch__branch_id IS NOT NULL AND source_import_batch__source_system IS NOT NULL AND source_import_batch__source_file IS NOT NULL AND source_import_batch__source_sha256 IS NOT NULL AND source_import_batch__period_start IS NOT NULL AND source_import_batch__period_end IS NOT NULL AND source_import_batch__row_count IS NOT NULL AND source_import_batch__imported_at IS NOT NULL)`
- `lab_required_source_import_record`
  `CHECK (NOT kind = 'source_import_record'::text OR source_import_record__id IS NOT NULL AND source_import_record__batch_id IS NOT NULL AND source_import_record__branch_id IS NOT NULL AND source_import_record__record_type IS NOT NULL AND source_import_record__source_sheet IS NOT NULL AND source_import_record__source_row IS NOT NULL AND source_import_record__business_date IS NOT NULL AND source_import_record__payload IS NOT NULL AND source_import_record__imported_at IS NOT NULL)`
- `report_io_kind_not_null`
  `NOT NULL kind`
- `source_import_batch_branch_id_source_system_source_sha256_key`
  `UNIQUE (source_import_batch__branch_id, source_import_batch__source_system, source_import_batch__source_sha256)`
- `source_import_batch_check`
  `CHECK (NOT kind = 'source_import_batch'::text OR source_import_batch__period_end >= source_import_batch__period_start)`
- `source_import_batch_pkey`
  `UNIQUE (source_import_batch__id)`
- `source_import_batch_row_count_check`
  `CHECK (NOT kind = 'source_import_batch'::text OR source_import_batch__row_count >= 0)`
- `source_import_record_batch_id_source_sheet_source_row_key`
  `UNIQUE (source_import_record__batch_id, source_import_record__source_sheet, source_import_record__source_row)`
- `source_import_record_pkey`
  `UNIQUE (source_import_record__id)`
- `source_import_record_source_row_check`
  `CHECK (NOT kind = 'source_import_record'::text OR source_import_record__source_row > 0)`

