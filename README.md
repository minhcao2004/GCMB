# GCMB — GenZ Cinema & Music Box Management System

 is a centralized web application for managing the GenZ Cinema & Music Box chain. It connects room bookings, F&B orders, inventory, equipment, staff, payroll, and financial operations across branches.

The project aims to reduce duplicate data entry and manual reconciliation caused by operational data being spread across KiotViet, spreadsheets, and manual records.

**FPT University Capstone Project · SEP490-G12**  
**Architecture:** Modular Monolith + Feature-based Structure  
**Stack:** React (JavaScript/JSX + plain CSS), Java 17, Spring Boot, PostgreSQL

**Database hiện hành:** Project dùng **39 bảng vật lý trong `gcmb_store`**, theo file `gcmb-39-erd.sql`, ở `127.0.0.1:55459/gcmb`. Xem [cấu hình, nguồn dữ liệu và hướng dẫn pgAdmin](docs/Database%2039%20Tables%20Active.md). Cụm PostgreSQL nằm tại `backend/data/postgres-schema39`; schema `gcmb` giữ120 view tương thích/báo cáo. Dữ liệu lấy từ bản112 bảng còn nguyên, không dùng seed thử; giới hạn thời điểm dữ liệu được ghi rõ trong tài liệu. [Biên bản phương án cũ](docs/Schema39%20Migration.md) được giữ để đối chiếu.

> This README describes the agreed project structure and development setup. Feature descriptions represent the planned scope, not a completion checklist. The source repository was not supplied for verification; configuration examples below must match the actual `pom.xml`, `package.json`, and API implementation.

## Table of Contents

Tích hợp hóa đơn điện tử: [Hóa đơn GTGT qua SePay eInvoice](docs/MISA%20meInvoice%20Integration.md).

Phân công phục vụ F&B: [Trạng thái sẵn sàng/bận của nhân viên trong ca](docs/Food%20Order%20Staff%20Availability.md).

- [About the Project](#about-the-project)
- [Features](#features)
- [Tech Stack](#tech-stack)
- [Architecture](#architecture)
- [Project Structure](#project-structure)
- [Getting Started](#getting-started)
- [Configuration](#configuration)
- [Usage](#usage)
- [Testing](#testing)
- [Contributing](#contributing)
- [Documentation](#documentation)
- [Team](#team)
- [License](#license)

## About the Project

GCMB brings branch operations and financial records into one system. Its goals are to prevent conflicting room assignments, standardize operational workflows, maintain transaction history, and provide consistent branch and chain-level reporting.

Access is controlled by both business role and branch scope.

| User | Main responsibilities |
| --- | --- |
| Head Office Manager | Manage branches, shared configuration, access rights, major approvals, and chain reports. |
| Branch Manager | Manage branch rooms, stock, equipment, shifts, attendance, expenses, and daily cash closing. |
| Receptionist | Handle bookings, check-in/out, deposits, payments, F&B orders, and personal shift information. |
| Accountant | Process refunds, funds, expenses, reimbursements, reconciliation, payroll, and financial reports. |
| Customer | View the F&B menu and submit orders using an in-room QR code. |

Customer interaction is limited to in-room F&B ordering. Room reservations received through social channels are entered by staff.

## Features

| ID | Feature | Planned capabilities |
| --- | --- | --- |
| FE-01 | System Administration and Configuration | Accounts, role and branch access, password recovery, audit logs, branches, room categories, rooms, time-based pricing, and combo packages. |
| FE-02 | Booking and Room Operations | Walk-in and advance bookings, availability checks, cancellation, check-in/out, room changes, extensions, no-shows, deposits, refunds, billing, and payments. |
| FE-03 | F&B, Inventory and Equipment Management | Menu and room-linked orders, QR ordering, stock receipts and adjustments, equipment assets, incident reports, repairs, and equipment transfers. |
| FE-04 | Workforce and Payroll Management | Staff records and branch assignments, shifts, attendance, monthly attendance closing, payroll, salary advances, Excel export, and salary payment records. |
| FE-05 | Financial Management and Reporting | Cash closing and reconciliation, funds, expenses, approvals, reimbursements, financial-period closing, dashboards, reports, and tax-accounting data export. |

The current scope excludes a customer booking portal, hardware barcode-scanner integration, statutory tax report generation, recipe/BOM-based ingredient management, content licensing management, and regulatory or safety compliance enforcement.

## Tech Stack

| Area | Technology |
| --- | --- |
| Frontend | React with Create React App, JavaScript, JSX, plain CSS |
| Backend | Java 17, Spring Boot, Maven Wrapper |
| Database | PostgreSQL with version-controlled SQL migration scripts |
| Communication | REST API with JSON |
| External integrations | SePay payments, email service, SePay eInvoice |
| Version control | Git and GitHub |
| Testing | JUnit and API testing tools such as Postman |
| Deployment target | Docker on VPS/Cloud |

Dependency versions are defined in `backend/pom.xml`, `frontend/package.json`, and the frontend lockfile. Use the versions committed by the team.

## Architecture

GCMB uses a Web Client–Server architecture. The React frontend calls the centralized Spring Boot REST API, and the backend accesses PostgreSQL and external services.


The backend is deployed as one application. Its ten peer feature packages are `auth`, `accounts`, `audit`, `branch`, `pricing`, `booking`, `inventory`, `workforce`, `dashboard`, and `finance`. Each feature keeps its own technical layers. The five feature areas above describe business scope, not a required Java package hierarchy. Frontend organization is maintained separately.


- Keep business rules, authorization, and branch-scope checks in backend services.
- Use DTOs for API requests and responses.
- Expose explicit service operations when modules need to collaborate.
- Keep business-specific code and supporting technical classes within their owning feature. The current backend does not introduce `shared/` or `infrastructure/` packages.

## Project Structure


The tree below reflects the current repositcd D:\DO_AN_2026\GCMB\frontend
npm.cmd startory structure. Dashboard reporting, financial transaction adjustments, financial-period closing, cash closing, payroll, funds, expenses, approvals, and reimbursements are active capabilities.

```text
GCMB/
├── backend/
│   ├── src/main/java/com/gcmb/backend/
│   │   ├── auth/
│   │   ├── accounts/
│   │   ├── audit/
│   │   ├── branch/
│   │   ├── pricing/
│   │   ├── booking/
│   │   ├── dashboard/
│   │   ├── inventory/
│   │   ├── workforce/
│   │   ├── finance/
│   │   └── BackendApplication.java
│   ├── src/main/resources/
│   │   ├── application.yaml
│   │   ├── application-dev.yml
│   │   ├── application-prod.yml
│   │   ├── db/migration/
│   │   ├── db/migration-equipment-first/
│   │   ├── db/migration-notifications-first/
│   │   ├── db/migration-checkout-first/
│   │   └── db/migration-salary-first/
│   ├── src/test/
│   ├── .mvn/wrapper/
│   ├── pom.xml
│   ├── mvnw
│   └── mvnw.cmd
├── frontend/
│   ├── public/
│   ├── src/
│   │   ├── features/
│   │   │   ├── auth/
│   │   │   ├── backoffice/
│   │   │   ├── booking/
│   │   │   ├── branch/
│   │   │   ├── dashboard/
│   │   │   ├── finance/
│   │   │   ├── inventory/
│   │   │   ├── workforce/
│   │   │   ├── landing/
│   │   │   └── pricing/
│   │   ├── shared/
│   │   │   ├── components/
│   │   │   ├── styles/
│   │   │   └── utils/
│   │   ├── layouts/
│   │   ├── routes/
│   │   ├── api/
│   │   ├── assets/
│   │   │   ├── images/
│   │   │   ├── icons/
│   │   │   └── styles/
│   │   ├── App.js
│   │   ├── App.css
│   │   ├── index.js
│   │   └── index.css
│   ├── package.json
│   └── package-lock.json
└── README.md
```

| Module | Ownership |
| --- | --- |
| `auth` | Login/logout, sessions, password recovery/change, security configuration, recovery email, and head-office dashboard navigation restored from the URL, including the operating-policy screen. |
| `accounts` | User accounts, personal profiles, roles, and access management. |
| `audit` | Mutation audit recording and audit-history lookup. |
| `shared` (frontend) | Shared admin `AppShell` for the head-office manager, branch manager, receptionist, and accountant with per-audience collapsed-sidebar persistence; presentational UI primitives for buttons, form controls, overlays, data tables, feedback, and page composition, styled with centralized design tokens and without business logic. |
| `branch` | Branches, manager assignments, rooms, room operating status, and branch-manager dashboard navigation restored from the URL. The dashboard renders one selected feature at a time and keeps scrolling inside the content area without a visible vertical scrollbar. |
| `pricing` | Room types, room prices, pricing rules, and combo packages. |
| `booking` | Reservations by room type with the physical room selected at check-in, walk-in check-in, room sessions, deposits and deposit refund processing, checkout bills, customer payments, and tax invoice request tracking. |
| `inventory` | F&B catalog, guest QR menu and orders, reception order handling and service assignment, inventory items, stock receipts with supplier and item expiry dates, adjustments, movement history, equipment assets, incidents, and transfers. |
| `workforce` | Staff records, branch assignments and transfers, shift schedules, attendance, and payroll. |
| `dashboard` | Head-office chain overview with day/month/year controls, five KPIs and a chart comparing the selected and previous periods alongside financial and operational alerts on wide screens, loss labels, independent margin and occupancy scales, a detailed comparison table, branch ranking and a branch table with financial results, occupancy and status, pending approvals, and a draggable notification bell for unread operational alerts linked to the relevant reports or branch/equipment screens; accountant finance reports with month/year/date-range/branch filters, income and expense charts, payment methods, source-import and paid-expense detail, category and branch drill-down, and CSV/XLSX export; branch-manager performance summaries with revenue, bill and F&B totals, room usage, low-stock and incident summaries; financial-period operations and accountant Excel export with UC-123 performance summary and UC-125 recorded-ledger detail. |
| `finance` (frontend) | Accountant fund and expense workflows with cash or bank payment selection, receipt-linked reimbursements, configurable expense categories, one-time direct expenses, recurring expense templates and idempotent monthly payment cycles with in-app reminders, allocation schedules, cash closing, payroll, financial-period closing, transaction adjustments, tax-accounting export screens, and head-office operating-policy configuration. |
| `finance` (backend) | Chain-wide funds, configurable expense categories, direct and approved expenses with recorded payment methods, receipt-linked reimbursements, recurring templates and idempotent payment periods, daily in-app reminders, allocated recognition, approvals, cash reconciliation, financial transactions, period closing, and effective-dated operating-policy history for night premiums and branch payment approval limits. |

F&B charges are linked to an active booking and included in its checkout bill. Order processing and inventory updates belong to `inventory`; bill calculation belongs to `booking`. Accountant responsibilities span `booking`, `workforce`, and `finance`.

Checkout keeps F&B items on the payment bill at their listed prices. GCMB applies the project's room VAT rate of 8% to the F&B total after discounts and records one F&B summary in `bill.vat_snapshot.fnb`. The VAT is included in the listed prices. SePay uses the summary as one **Tiền món F&B** line in Sandbox and Production. For an unissued bill with a VAT snapshot missing the F&B amounts, GCMB derives the missing summary from the settled bill. [Payment and e-invoice workflow](docs/MISA%20meInvoice%20Integration.md)

Within a backend feature, create `controller/`, `service/`, `repository/`, `entity/`, and `dto/` as needed. Within a frontend feature, use `pages/`, `components/`, `services/`, `hooks/`, and `styles/` as needed.

The backend `dashboard` package places HTTP endpoints in `controller/`, report and assistant services in `service/`, JDBC queries in `repository/`, Excel and CSV generation in `export/`, and the report cache and its invalidation filter in `cache/`. Dashboard tests follow the packages of the controllers and services they cover.

Backend package reorganization (24/10/2026): the former `backoffice/` directory and `com.gcmb.backend.administration.*` declarations are replaced by the six peer packages above. All existing classes are retained. `branch`, `pricing`, and `booking` keep their existing responsibilities; this change does not extract a `rooms` module or change API routes, database schema, or business behavior. Tests follow the same package hierarchy.

`auth` has six direct subpackages: `controller`, `dto`, `repository`, `service`, `security`, and `exception`. Request/response records and `LoginResult` live in `dto`; internal JDBC models `Account` and `Reset` live in `repository/model`; `AuthMapper` lives in `repository`; `AuthValidation` lives in `service`; `AuthSecurity` and `AuthSettings` live in `security`. Internal models and `LoginResult` are not automatically exposed as HTTP responses by their package location.

Frontend account management lives in `frontend/src/features/backoffice/accounts/`: `pages/` contains `AccountsPage` and `AuditLogPage`; `components/` contains account dialogs and the password form; `services/` contains API clients; `styles/` contains CSS. `CreateAccountDrawer` remains inside `pages/AccountsPage.js`. The parent dashboard remains at `frontend/src/features/auth/components/HeadOfficeDashboard.js`.

### Tách tầng repository và quy ước đặt tên (25/11/2026)

- **Quy tắc backend:** mọi câu SQL/`JdbcTemplate` chỉ nằm trong package `repository` của từng module. Controller và service không inject `JdbcTemplate`; service gọi repository qua các method có tên nghiệp vụ (`findPeriodEntries`, `lockOpenPeriod`, `insertPayrollOutflow`…). Đây là refactor cấu trúc, không đổi API, schema, câu SQL hay quy tắc nghiệp vụ.
- Repository mới: `booking/repository/{CheckoutRepository,TaxInvoiceRepository}`, `finance/repository/{CashClosingRepository,DrawerFundingRepository,FinanceAccessRepository,FinanceRepository,FinancialPeriodRepository,ShiftCashHandoverRepository,RecurringExpenseRepository}`, `audit/repository/MutationAuditRepository`, `branch/repository/BranchRepository`, `pricing/repository/RoomCatalogRepository`, `workforce/repository/PayrollRepository`, `dashboard/repository/{DashboardRepository,MonthlyPerformanceRepository,AccountingWorkbookRepository,BusinessAssistantRepository,FinancialReportRepository}`. `AccountantFund` chuyển từ `finance/service` sang `finance/repository`.
- `DashboardController` và `FinancialController` không còn SQL trực tiếp. Điều chỉnh bút toán (`POST /api/v1/accounting/transactions/{id}/adjustments`) chuyển từ `FinancialController.adjust` sang `dashboard/FinancialTransactionAdjustmentService`; controller chỉ nhận request và gọi service. Request/response, thông báo lỗi, audit `ADJUST_FINANCIAL_TRANSACTION` và việc xóa file chứng từ khi giao dịch thất bại giữ nguyên.
- `PayrollService`: xóa ba method private không còn được gọi (`rebuild`, `earned`, `policy`) của luồng kế toán tự tính lương cũ; các API của luồng đó vẫn trả 403 như trước.
- **Đặt tên Java:** không dùng biến một ký tự ngoài chỉ số vòng lặp (`i`, `j`); `ResultSet` đặt là `resultSet`, tham số dòng của `RowMapper` là `rowNumber`; command/tham số nghiệp vụ dùng tên đầy đủ (`command`, `monthStart`, `payrollPeriod`, `branchId`).
- **Frontend:** file CSS đặt theo kebab-case (`account-access.css`, `account-profile.css`, `cash-handover.css`, `incoming-room-order-dialog.css`, `accountant-dashboard.css`); component dùng đuôi `.js` (bỏ `.jsx`). `features/dashboard/` được chia thành `pages/` (màn hình định tuyến), `components/` (biểu đồ, bộ lọc, bảng báo cáo dùng lại) và `styles/`. Đã xóa các file không còn được import: `PerformanceDashboard.js`, `MonthlyPerformanceSummary.js` + `monthly-performance-summary.css` (chỉ màn đó dùng), dữ liệu giả `executiveDashboardData.js` và `branch/components/branchDashboardMockData.js`. Biến/tham số một ký tự được đổi theo ngữ cảnh (`row`, `branch`, `response`, `previousRevision`, `left`/`right` cho hàm so sánh); giữ `e` cho sự kiện, `i`/`j` cho chỉ số và `x`/`y` cho tọa độ biểu đồ.

## Getting Started

### Prerequisites

- JDK 17; `JAVA_HOME` must point to the JDK.
- Node.js and npm compatible with the committed frontend dependencies.
- PostgreSQL running locally.
- Git.

Maven Wrapper is used, so a separate Maven installation is optional. Docker is optional for local development and is used for the planned container deployment.

### 1. Clone the repository

Replace `YOUR_REPOSITORY_URL` with the team's Git repository URL. The final argument sets the local folder name.

```bash
git clone YOUR_REPOSITORY_URL GCMB
cd GCMB
```

### 2. Create a development database

Run the following in pgAdmin Query Tool or `psql` using a PostgreSQL administrator account. Replace the example password before executing.

```sql
CREATE USER GCMB_dev WITH PASSWORD 'REPLACE_WITH_LOCAL_PASSWORD';
CREATE DATABASE GCMB OWNER GCMB_dev;
```

PostgreSQL is separate from SQL Server. GCMB uses the PostgreSQL database and connection settings below.

### 3. Configure and run the backend

Ensure `application-dev.yml` uses the [configuration example](#configuration) below, or adjust the environment variables to match the project's existing configuration.

**Windows PowerShell — from the repository root:**

```powershell
cd backend
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:DB_URL = "jdbc:postgresql://localhost:5432/GCMB"
$env:DB_USERNAME = "GCMB_dev"
$env:DB_PASSWORD = "REPLACE_WITH_LOCAL_PASSWORD"
.\mvnw.cmd spring-boot:run
```

**macOS/Linux — from the repository root:**

```bash
cd backend
export SPRING_PROFILES_ACTIVE=dev
export DB_URL='jdbc:postgresql://localhost:5432/GCMB'
export DB_USERNAME='GCMB_dev'
export DB_PASSWORD='REPLACE_WITH_LOCAL_PASSWORD'
./mvnw spring-boot:run
```

The example configuration runs the backend at **http://localhost:8080**. Keep this terminal open.

### 4. Configure and run the frontend

For single-terminal development, put the backend settings in `backend/.env` using `backend/.env.example` as a template. Start PostgreSQL, then run the following from the repository root. `npm start` reads `backend/.env`, starts Spring Boot, and starts React with an `/api/v1` proxy once the backend is ready.

**Windows PowerShell:**

```powershell
cd frontend
npm.cmd ci
npm.cmd start
```

**macOS/Linux:**

```bash
cd frontend
npm ci
npm start
```

Open **http://localhost:3000/dang-nhap**. The launcher connects using `backend/.env`; the schema39 operating-data target is `127.0.0.1:55459/gcmb`, as described in the [schema39 migration record](docs/Schema39%20Migration.md). The launcher starts a configured local cluster when `GCMB_LOCAL_PGDATA` and `GCMB_LOCAL_PG_CTL` are set. The [earlier V83 cutover record](docs/Flyway%20V66-V67%20Compatibility.md#database-local-hợp-nhất-tại-cổng-5432-01122026) describes the separate database at `5432`; select Flyway locations from the history of the database actually being used.

If you already started Spring Boot in step 3, run `npm.cmd run start:frontend` on Windows or `npm run start:frontend` on macOS/Linux. Use `frontend/.env.local` with `REACT_APP_API_BASE_URL=http://localhost:8080/api/v1` if you need to set the API URL for that standalone frontend.

On Windows, running `npm.cmd start` again reuses this checkout's healthy backend on `8080` and frontend proxy on `3000`. The launcher prints the existing login URL and exits successfully. A port held by another application or an incomplete GCMB session still produces a port conflict.

### Troubleshooting

Backend entry point: `com.gcmb.backend.BackendApplication`, tại `backend/src/main/java/com/gcmb/backend/BackendApplication.java`. Maven chỉ định lớp này trong `pom.xml`; cấu hình Run của IDE cũng cần dùng đúng tên package. Nếu IDE còn chọn `com.gcmb.BackendApplication`, xóa cấu hình Run cũ và chọn lại lớp hiện tại.

| Problem | Check or action |
| --- | --- |
| PowerShell blocks `npm.ps1` | Use `npm.cmd` as shown above. |
| Backend cannot connect to PostgreSQL | Check the database service, port, database name, username, and password. For `127.0.0.1:55433`, see the [Windows startup settings for the restored database](docs/Local%20Database%20Reset%202026-11-13.md#khởi-động-cụm-dữ-liệu-đã-khôi-phục-trên-windows). |
| Backend reports a missing table | Confirm the database migrations have been configured and applied. |
| Flyway reports duplicate migration versions | Start with `npm.cmd start` from `frontend/` to rebuild the generated migration resources. Load the shared location plus one V66/V67 location and one V68–V73 location. Avoid Maven `clean` when PostgreSQL data lives under `backend/target/`. |
| Flyway reports a checksum mismatch or `relation "salary_payment_batch" already exists` | Read `public.flyway_schema_history` and select the matching locations using the [Flyway compatibility guide](docs/Flyway%20V66-V67%20Compatibility.md). Keep validation enabled and preserve the recorded history. |
| Frontend cannot call the API | Check the backend is running, the API base path is correct, and backend CORS allows `http://localhost:3000`. |
| A form still receives an old validation error after updating the backend | Stop the current development session and run `npm.cmd start` from `frontend/` again. The launcher disables Spring DevTools restart, so changed Java rules only take effect in a new backend process. |
| Frontend reports `Unexpected token` at `<<<<<<< HEAD` or a duplicated declaration after a merge | Compare both versions of the reported file and resolve the conflicting code. Check for remaining markers and run `npm.cmd run build` from `frontend/`. |
| Java version mismatch | Check `java -version`, `JAVA_HOME`, and the IDE project SDK; use JDK 17. |
| `Unresolved compilation problem` at `BackendApplication.main` while Maven says `Nothing to compile` | Stop the development servers, run `.\mvnw.cmd clean compile` from `backend/`, then run `npm.cmd start` from `frontend/`. This rebuilds generated classes after an IDE compilation or entry-point package change. Ensure the IDE uses `com.gcmb.backend.BackendApplication`. |

## Configuration

### VPS deployment

The repository includes `compose.yaml`, backend/frontend Dockerfiles, and the `prod` profile for a single VPS. Follow [VPS Deployment](docs/VPS%20Deployment.md) for private first-time setup, HTTPS, persistent uploads, updates, and backups. Copy `deploy/vps.env.example` to the root `.env` on the VPS; do not use local development secrets or expose seeded accounts before changing their passwords.

The demo deployed on 13/11/2026 is available at [GCMB demo](https://gcmb.103.78.1.178.sslip.io). See [deployment record](docs/VPS%20Deployment%202026-11-13.md) for the copied local data, checks, backup locations, and remaining integration setup. Local and VPS data are independent after the snapshot.

| File | Purpose |
| --- | --- |
| `application.yaml` | Common backend settings. |
| `application-dev.yml` | Local development settings. |
| `application-prod.yml` | Production settings using environment-supplied secrets. |
| `frontend/.env.local` | Local frontend configuration; exclude from Git. |

Example `backend/src/main/resources/application-dev.yml`:

```yaml
server:
  port: 8080

spring:
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5432/GCMB}
    username: ${DB_USERNAME:GCMB_dev}
    password: ${DB_PASSWORD}
```

Set the active profile through `SPRING_PROFILES_ACTIVE`. The `npm start` launcher reads `backend/.env`. For direct Spring Boot startup, supply variables through the terminal, IDE run configuration, or deployment environment.

The `npm start` launcher passes `-Dmaven.test.skip=true` to Maven, skipping both backend test compilation and execution during startup. Test files remain available for `.\mvnw.cmd test` (Windows) or `./mvnw test` (macOS/Linux). For direct backend startup with the same behavior, run `.\mvnw.cmd "-Dmaven.test.skip=true" spring-boot:run` or `./mvnw -Dmaven.test.skip=true spring-boot:run`. Using only `-DskipTests` still compiles tests.

Keep database passwords and SePay, email, and cloud-storage credentials outside source control. Frontend `REACT_APP_*` variables are exposed in the browser bundle and must contain only public configuration.

### Report cache

Dashboard and report aggregates (repositories in `backend/.../dashboard/repository/`) are cached in backend memory for `gcmb.report-cache.ttl-seconds` (environment `GCMB_REPORT_CACHE_TTL_SECONDS`, default `300`; `0` disables the cache). Every authenticated `POST`/`PUT`/`PATCH`/`DELETE` under `/api/` (whether it succeeds or fails) clears the whole cache before and after the request, except `/api/v1/auth/**` and business-assistant chat, so in-app changes appear on the next dashboard load. Changes made directly in the database, or by the nightly recurring-expense job, appear after the TTL. The cache is per backend process; running several backend instances would need a shared cache.

The dashboard pages (head office, accountant, branch manager) and the business assistant also keep the last response in browser-tab memory only (not `localStorage`/`sessionStorage`). Reopening a page shows those figures immediately and replaces them when the new response arrives. Login, logout and branch switching clear this memory. Reception room and booking screens are not cached because they show live status.

### Database migrations

Store shared schema changes under `backend/src/main/resources/db/migration/`. For Flyway, use names such as `V1__create_initial_schema.sql` and `V2__add_booking_indexes.sql`. V66/V67 and V68–V73 are covered by separate history locations. Shared versions resume at V74. See the [Flyway compatibility guide](docs/Flyway%20V66-V67%20Compatibility.md).

Migration ownership: V21 and V22 are the F&B menu migrations; V30 and V31 are the equipment category and asset migrations. V30/V31 use idempotent DDL because some development databases already contain those schema changes from the earlier V21/V22 numbering. For those existing databases, reconcile Flyway history before startup; do not reset the schema or change domain data. The `npm start` launcher rebuilds generated migration resources under `backend/target/classes/db/` before Maven starts.

In the default `db/migration-equipment-first` history, V66 initializes equipment code counters from history by branch code. The first asset in an uninitialized series requires a starting code or number. Later assets receive their `ASSET-{BRANCH_CODE}-{SERIAL}` automatically when saved. See [equipment asset management](docs/Equipment%20Assets%20UC65-UC69.md#quy-tắc-cấp-mã-thiết-bị).

V67 in that default history creates cash-closing notification storage. Some existing databases applied V66 notifications and V67 equipment instead; they must select `db/migration-notifications-first` through `SPRING_FLYWAY_LOCATIONS`. Preserve the script versions and contents recorded by each database rather than renumbering them. The earlier cash-closing notification migration was moved from V59 because that version is occupied by salary payment evidence.

For V68, the default is `db/migration-checkout-first`. If the database already recorded `V68__salary_payment_batches.sql`, select `db/migration-salary-first`. When setting `SPRING_FLYWAY_LOCATIONS`, include `db/migration` and both history selections, each with the `classpath:` prefix.

The directory alone does not run migrations. If the team selects Flyway, configure its compatible dependencies in `pom.xml`, including PostgreSQL support where required. With Flyway enabled, migrations can run at backend startup. Keep schema generation under migration control; use Hibernate `ddl-auto: validate` when the migrated schema is ready.

Add a new migration for changes to an already-shared schema. Preserve applied migrations and test changes against a development database.

V84 (02/12/2026) stores all business data in 39 physical tables in schema `gcmb_store`; the 112 former `gcmb` table names remain as updatable views, so application SQL is unchanged. Later migrations must alter the `gcmb_store` table (`<kind>__<column>`) and recreate the matching view instead of altering `gcmb.<table>`. See [Database 39 tables (V84)](docs/Database%2039%20Tables%20V84.md).

Khôi phục tính tương thích Flyway (11/11/2026): giữ nội dung đã phát hành tại các phiên bản V32–V40; các migration payroll mới được đặt tiếp theo ở V41–V43. Không đổi SQL của các migration V32–V40 đã áp dụng. V3–V5 được khôi phục theo checksum của database phát triển đang dùng: V3 `1759023455`, V4 `2097460310`, V5 `-262747397`; phần khác biệt trước đó chỉ là chú thích đầu file. Không chạy `repair` để đánh dấu migration mới là đã áp dụng. Nếu một database khác có checksum V3–V5 khác, so sánh lịch sử của database và nội dung SQL trước khi sửa checksum; không xóa schema hoặc dữ liệu.

Đối chiếu database local sau merge (11/11/2026): lịch sử thực tế còn lưu payroll ở V32–V33, combo/thiết bị ở V34–V41 và payroll parts ở V42. Đã so sánh đủ 42 migration: SQL của các file chuyển phiên bản không đổi, V3–V5 chỉ khác chú thích copyright so với commit `d143a7b`. Đã sao lưu lịch sử vào `backend/target/flyway-history-before-20261111.json`, rồi chuyển metadata sang đúng phiên bản/file hiện tại bằng [script đối chiếu có điều kiện](backend/scripts/reconcile_legacy_flyway_20261111.sql). Bản sao lưu chỉ nằm trên máy local; cần lưu ra nơi riêng trước khi xóa `target`.

- Script chỉ chấp nhận đúng lịch sử cũ gồm V1–V42 thành công và 14 bộ phiên bản/tên file/checksum đã xác minh; chạy trên lịch sử khác hoặc chạy lại sẽ bị từ chối. Dừng backend, sao lưu lịch sử và đối chiếu toàn bộ checksum/SQL với source trước khi dùng cho môi trường khác. Chạy bằng `psql -X -v ON_ERROR_STOP=1 -f backend/scripts/reconcile_legacy_flyway_20261111.sql` với cấu hình kết nối của môi trường đó; không truyền mật khẩu qua tham số dòng lệnh.
- Script không chạy SQL nghiệp vụ và không đánh dấu V40 finance là đã áp dụng. Vì lịch sử sau đối chiếu đã có V43, phải chạy Flyway một lần với `outOfOrder=true` để áp dụng riêng V40 còn thiếu; kiểm tra chỉ V40 ở trạng thái pending trước khi chạy. Sau đó khởi động lại với `outOfOrder=false` như cấu hình mặc định. Database local đã hoàn tất cả hai bước, không cần chạy lại script hay bật tùy chọn này lâu dài.
- `FinancialController` dùng `AS "month"` cho alias tháng ở cả danh sách kỳ và phản hồi chốt kỳ, giữ nguyên khóa JSON `month`; sửa lỗi PostgreSQL `syntax error at or near "month"`. Không đổi API hay quy tắc chốt kỳ.
- Kiểm tra: backend biên dịch thành công; khởi động với cấu hình Flyway mặc định xác thực đủ 43 migration; gọi danh sách/chốt kỳ qua controller trên PostgreSQL thật thành công, toàn bộ dữ liệu thử đã rollback. Bộ unit test tổng: 180 test, 11 failure, 5 error, 1 skipped ở các test tài khoản/auth ngoài phạm vi sửa lỗi này; chưa sửa các lỗi test đó.

## Usage

Cơ sở tạm ngừng có thể mở lại bằng **Mở lại cơ sở** và xác nhận; hệ thống ghi nhật ký `REACTIVATE_BRANCH`, chuyển về ACTIVE và xóa lý do trạng thái hiện tại, giữ lịch sử tạm ngừng. API: `POST /api/v1/head-office/branches/{id}/reactivate` dành cho quản lý cấp cao, chỉ nhận cơ sở SUSPENDED (gọi lại với ACTIVE không đổi dữ liệu). Màn cơ sở không còn nút **Đóng cơ sở**; bản ghi CLOSED cũ vẫn được giữ để tra cứu. Lịch sử sửa thông tin không dùng lại lý do tạm ngừng; ghi chú vận hành và lý do trạng thái là hai thông tin riêng. Không cần migration.

### Tổng quan Quản lý cấp cao

Mở **Tổng quan** để xem sáu chỉ số, xu hướng kinh doanh, cảnh báo ưu tiên, Top 5 cơ sở, cơ cấu doanh thu và bảng so sánh. Chọn ngày, tháng hoặc năm và phạm vi toàn chuỗi hoặc một cơ sở. Bấm tên trong Top 5 hoặc trong bảng để chuyển sang cơ sở đó. Để quay lại phạm vi toàn chuỗi, chọn **Toàn chuỗi** trong **Phạm vi báo cáo**. Bảng hỗ trợ tìm tên hoặc mã cơ sở, sắp xếp và phân trang. **Xuất CSV** tải báo cáo tài chính theo kỳ và phạm vi ở đầu trang.

Doanh thu, chi phí, lợi nhuận và biên lợi nhuận theo kỳ đã chọn. **Cơ cấu doanh thu** dùng thanh toán hóa đơn theo phương thức và cọc tịch thu trong kỳ, từ `GET /api/v1/head-office/dashboard/revenue-mix`. Lượt đặt, tỷ lệ lấp đầy và các khối phân tích phòng dùng tháng vận hành được ghi trên màn hình. Khi xem theo năm, tháng vận hành là tháng hiện tại đối với năm nay hoặc tháng 12 đối với năm đã qua.

`GET /api/v1/head-office/dashboard` bổ sung `hourlyOccupancy` (số lượt phòng có khách theo thứ và giờ trong khung 08:00–20:00) và `roomTypePerformance` (lượt phòng đã sử dụng, tiền phòng và thời lượng trung bình theo loại). Hai trường theo tháng báo cáo và theo `branchId` khi được cung cấp. Nguồn khách vẫn có bộ lọc riêng. Đề nghị chi chờ duyệt phản ánh trạng thái hiện tại trong phạm vi cơ sở đang xem.

### Checkout, bill và SePay (14/10/2026)

Lễ tân chọn phòng đang sử dụng → **Checkout & lập bill**. Kiểm tra tiền phòng theo giá đã xác nhận, F&B đã SERVED (không tính lại món combo giá 0), phụ phí có lý do và xác nhận đã kiểm tra phòng. **Tiếp tục thanh toán** chốt bill và thời điểm ngừng tính sử dụng; sau đó phí/order/đổi phòng/gia hạn bị khóa. Khách trả sớm vẫn giữ các khoản booking đã xác nhận; không tự tính lại bằng bảng giá mới. Nếu đã quá giờ mà chưa có phiên giờ lẻ, cần xác nhận gia hạn trước; đồng hồ giờ lẻ đang chạy được dừng bằng service hiện hành khi chốt bill.

Giá phòng, đồ ăn, thức uống và phụ thu dịch vụ đã bao gồm VAT. Màn **Thanh toán** ẩn dòng **VAT cộng thêm** khi số tiền bằng 0. Phiếu in ghi **VAT đã bao gồm trong giá dịch vụ**. Khi khách cần hóa đơn GTGT, lễ tân ghi yêu cầu và email. Kế toán xem trước, xác nhận phát hành qua SePay eInvoice, tra cứu trạng thái hóa đơn và xem lịch sử email đã lưu. Trên Sandbox, SePay mô phỏng phát hành và lịch sử gửi. [Luồng checkout và hóa đơn SePay eInvoice](docs/MISA%20meInvoice%20Integration.md)

Trong thanh toán chọn **Tiền mặt**, **SePay** hoặc **Kết hợp**. Phần tiền mặt nhập khi tạo QR được lưu thành phân bổ tạm trên bill, chưa tạo payment và không hiển thị là đã thu. **Đổi phương thức** hủy QR cũ, xóa toàn bộ phân bổ tạm và đưa form về tổng bill ban đầu. Bill 170.000đ nhập tạm 50.000đ tiền mặt + QR 120.000đ: sau đặt lại vẫn cần thanh toán 170.000đ, không giữ 50.000đ. Khi SePay đã xác nhận chuyển khoản hoặc có khoản thu thực tế, không cho đặt lại. Webhook của mã đã hủy được lưu EXCEPTION, không cộng vào bill; hủy QR không hủy giao dịch tại ngân hàng. Lễ tân bấm **Hoàn tất thanh toán** mới ghi tiền mặt, tiền khách đưa và tiền thừa trong cùng giao dịch kết thúc bill. Trường readyToComplete cho biết tổng khoản thu thực tế + tiền mặt dự kiến bằng đúng net_amount; tổng paid vẫn chỉ gồm payment thật. QR có hạn 30 phút, có thể gia hạn cùng mã sau hết hạn. Hoàn tất chuyển bill SETTLED, booking COMPLETED, allocation FINISHED và phòng AVAILABLE (Trống); gửi lặp không thu hai lần. Menu **Thanh toán** tra cứu 100 bill gần nhất của cơ sở; có in bill qua trình duyệt.


Dữ liệu hoàn cọc local (15/10/2026), tài khoản test.rec.ha tại TEST_CS_B: phòng TEST_REFUND_01; BK-20261015-E6426634 cọc 100.000đ và BK-20261015-53FBBC28 cọc 150.000đ đã hủy sớm, có yêu cầu REQUESTED; BK-20261015-D79299DC cọc 80.000đ đã hủy đủ điều kiện, chưa gửi yêu cầu. Thông tin nhận hoàn dùng TEST BANK / 0000000000, hoàn toàn giả lập. Đây là dữ liệu thêm theo yêu cầu trên database local, không phải migration và chưa ghi nhận khoản hoàn thực tế.

### Ghép tiền cọc vào checkout (15/10/2026)

Đã ghép màn Tiền cọc của Thanh vào AppShell chung, giữ cả menu Tiền cọc và Thanh toán. Màn Tiền cọc chờ xác thực trước khi dựng AppShell; thanh tài khoản dùng chung xử lý trường hợp chưa có user và khóa thao tác tài khoản trong thời gian đó. AuthErrors xử lý cả ResponseStatusException và MethodArgumentTypeMismatchException. Các endpoint danh sách/chi tiết/yêu cầu hoàn cọc được giữ cùng MutationAudit của booking.

Khi lập bill, GCMB khóa booking và ví cọc, kiểm tra yêu cầu hoàn đang `REQUESTED`, `APPROVED` hoặc `PROCESSING`, rồi ghi `APPLY` bằng số nhỏ hơn giữa số dư cọc và tổng bill sau giảm giá. Tiền mặt và QR chỉ thu phần còn lại sau áp cọc và làm tròn. Bill 170.000đ với cọc 50.000đ còn phải thu 120.000đ. Nếu cọc bằng hoặc lớn hơn bill, lễ tân hoàn tất mà không cần thu thêm.

Nếu cọc dư, hoàn tất checkout tự tạo một yêu cầu `DEPOSIT` ở trạng thái `REQUESTED` trong cùng giao dịch chốt bill, trả phòng và đổi booking sang `COMPLETED`. Bill 100.000đ với cọc 120.000đ áp dụng 100.000đ và hiển thị **Chờ hoàn cọc · 20.000đ**. Gọi lại thao tác hoàn tất trả về bill hiện có. Kế toán mở **Hoàn tiền cọc**, đối chiếu số hóa đơn, nhập thông tin tài khoản nhận hoàn và ghi nhận sau khi thực trả. Khi đó sổ cọc ghi `REFUND` và sổ quỹ ghi khoản chi hoàn. Yêu cầu hoàn cho booking đã hủy tiếp tục đi theo luồng hiện có.

API preview checkout trả `depositBalance` và `hasPendingRefund`. API bill trả `depositApplied`, `depositRefundAmount` và `depositRefundStatus`. Hàng đợi hoàn cọc trả thêm `checkoutBillNumber` cho yêu cầu từ checkout. Với các yêu cầu này, API ghi nhận hoàn nhận thêm `beneficiaryName`, `bankName`, `bankAccount`. Flyway V68 thêm `refund_request.checkout_bill_id` và bảo đảm mỗi bill có tối đa một yêu cầu hoàn cọc dư.

Customers scan the in-room QR code to view the F&B menu and submit an order for their active room session.

Obtain development accounts through the team's agreed seed or account-provisioning process. No demo credentials are specified here.

V14 seed correction (24/10/2026): the six starter rooms per seeded branch are initial data, not a business limit. Branches can retain existing rooms and add more through room management. V14 no longer requires exactly six rooms or all existing rooms to be AVAILABLE; it retains the service-mode consistency check. Room inserts still use `ON CONFLICT (branch_id, code) DO NOTHING`, preserving existing room details and status. This correction targets databases where V14 has not succeeded. If V14 has already been applied on another environment, coordinate migration history before distributing the edited script; do not reset that database or rewrite its Flyway checksum automatically.

## Testing

Lịch ca lễ tân (08/11/2026): màn Ca làm việc có vùng cuộn dọc cho cả Lịch ca / đăng ký và Công cá nhân trên desktop; bảng lịch cuộn ngang khi màn hình hẹp. Lễ tân dùng chung bố cục, kích thước ô, màu bốn khung ca, thanh chọn tuần, nhãn trạng thái và chú giải với lịch ca quản lý cơ sở trong `ShiftSchedulePage.js`, không dùng bộ CSS riêng. Nội dung và thao tác vẫn theo vai trò: lễ tân đăng ký/xem ca cá nhân; quản lý mở ca, phân công và chấm công. Không thay API hoặc quyền truy cập. File ảnh hưởng: `ShiftSchedulePage.js`, `shifts.css`.

Run commands from the corresponding project directory.

Thông báo lịch ca (08/11/2026): mở chi tiết/phân công, mở chấm công, mở chỉnh lịch hoặc đổi tuần/cơ sở sẽ xóa thông báo thành công của thao tác trước. Đóng hộp thoại không hiển thị thành công và không gọi API phân công. Thông báo mới chỉ được đặt sau khi API lưu thành công. File ảnh hưởng: `ShiftSchedulePage.js`. Không thêm file test theo yêu cầu; bốn kiểm tra hồi quy đã chạy đạt trước khi xóa file test tạm.

- **Ghi nhận chấm công** hiển thị mỗi nhân viên một hàng với **Nhân viên**, **Đi làm**, **Vắng mặt**, **Đi muộn** và **Ghi chú**. Mở từ lịch ca hoặc từ một bản ghi trong ngày sẽ hiện toàn bộ phân công cùng ca. Nút ghi nhận trên trang ngày hiện các phân công trong ngày.
- Tích **Đi muộn** tự chọn **Đi làm** và hiện ô **Tiền phạt (đ)** cạnh ghi chú của người đó. Để trống hoặc nhập 0 nếu chỉ cần đánh dấu. Bỏ tích hoặc chọn **Vắng mặt** sẽ xóa tiền phạt của ca khi lưu. Nhân viên đi muộn vẫn được tính đủ giờ ca.
- **Chi tiết công và lương** tự điền tổng phạt đi muộn theo nhân viên, cơ sở và tháng. Quản lý có thể sửa tổng phạt trước khi gửi kế toán. Phần **Chốt công trước khi gửi lương** nằm cuối hộp thoại, sau số tiền thực nhận. Xem [quy tắc tính phạt và migration V87](docs/Finance%20Fund%20and%20Expense%20Workflow.md#tiền-phạt-đi-muộn).
- Từ **Chi tiết công và lương**, nút **Xem ngày** mở ngày của ca và giới hạn bảng công cùng hộp thoại ghi nhận vào nhân viên đã chọn. Nút **Xem tất cả nhân viên** bỏ giới hạn trong ngày đang xem.
- Chọn trạng thái và ghi chú riêng từng người, sau đó bấm **Lưu chấm công** một lần để lưu các hàng đã nhập hoặc sửa. Dòng đã chốt công hoặc chưa đến giờ bắt đầu ca chỉ xem. Phản ánh vẫn được xử lý theo từng phân công. Việc chốt bảng công tháng vẫn yêu cầu xác nhận.
- Sau khi tháng và các ca trong tháng đã kết thúc, QLCS có thể bấm **Chốt công tháng** để khóa kỳ công chung của cơ sở khi mọi nhân viên đã chốt công, kể cả khi tất cả đã được chốt sớm từ tháng trước. Nếu còn thiếu, màn hình báo mã nhân viên, tên và việc cần xử lý. Thao tác chốt theo người vẫn có thể thực hiện dần.
- `POST /api/v1/branch-management/attendance/month/{month}/close` nhận `employeeIds: []` để chốt kỳ công chung. Backend kiểm tra tháng đã kết thúc, mọi nhân viên đã chốt và không còn công thiếu, công không hợp lệ hoặc phản ánh đang mở, đồng thời đối chiếu `revision` và xác nhận của QLCS. API bảng công tháng trả thêm `canClosePeriod` và `periodCloseBlockReason` phục vụ nút chốt kỳ chung.
- Nút lưu gọi API ghi công lần lượt cho từng phân công. Nếu gặp lỗi giữa chừng, hộp thoại báo số bản ghi đã lưu và giữ phần đang nhập để có thể thử lại. Lỗi xung đột phiên bản yêu cầu tải lại bảng công trước khi sửa tiếp.

| Check | Windows PowerShell | macOS/Linux |
| --- | --- | --- |
| Backend tests (`backend/`) | `.\mvnw.cmd test` | `./mvnw test` |
| Backend verification (`backend/`) | `.\mvnw.cmd verify` | `./mvnw verify` |
| Frontend tests (`frontend/`) | `npm.cmd test -- --watchAll=false` | `npm test -- --watchAll=false` |
| Frontend production build (`frontend/`) | `npm.cmd run build` | `npm run build` |

These commands assume the standard Maven and Create React App scripts are present. Database-dependent tests must use a separate test database and the configuration defined by the test suite.

Prioritize tests for booking conflicts, role and branch access, bill/deposit calculations, stock movements, payroll calculations, and financial reconciliation. API/system tests and UAT should cover complete workflows and their failure cases. Do not use production customer or financial data for testing.

## Contributing

Work on a separate branch and submit a pull request to the team's integration branch. Agree on the integration branch name before adopting a `develop` workflow.

Use descriptive branch names such as `feature/booking-create` or `fix/booking-conflict`. Use concise commit messages such as `feat: add booking creation`, `fix: validate overlapping bookings`, or `docs: update local setup`.

Before opening a pull request:

- Synchronize with the integration branch and resolve conflicts.
- Run checks relevant to the change and report the results.
- Describe the resulting behavior and any required configuration or migration.
- Update documentation when setup, APIs, or behavior changes.
- Check that no secrets or local generated files are included.

Review and test changes before merging. Keep `node_modules/`, `build/`, `target/`, and local environment files out of Git; preserve examples such as `.env.example` and Maven Wrapper files.

Draw.io files (`*.drawio`), their companion files (`*.drawio.*`), and all generated artifacts under `output/sequence-diagrams/` (including ZIP archives and local notes) are excluded by `.gitignore`.

## Documentation

- [GCMB database design through V67](docs/database-design/README.md) — full PostgreSQL ERD, editable Draw.io file, and views by business area.
- [Isolated 39-table prototype](docs/Schema%2039%20Prototype.md) — V83 storage layout, local startup, and API comparison with the 112-table reference.
- [Chuyển dữ liệu vận hành sang schema39](docs/Schema39%20Migration.md) — cấu hình project gốc, đối chiếu dữ liệu, phạm vi kiểm thử và cách quay lại database 112 bảng.

Local database reset (13/11/2026): database `gcmb` trên máy phát triển đã được nạp lại seed V1–V58 theo xác nhận của người dùng, còn 18 cơ sở, 108 phòng và 6 tài khoản; mật khẩu hiện tại của sáu tài khoản được giữ nguyên. Xem [biên bản và vị trí bản sao lưu](docs/Local%20Database%20Reset%202026-11-13.md). Đây là thao tác local, không phải yêu cầu reset các môi trường khác.

Dashboard preview data (22/11/2026): the local `gcmb` database has a clearly marked `PV-DASH` fixture for `qlcs.hoabang`, including linked room/F&B bills and payments, low stock, attendance, and one pending approval. It changes local financial reports and the local approval queue; never run it against production. See [the local database record](docs/Local%20Database%20Reset%202026-11-13.md#bộ-dữ-liệu-xem-trước-dashboard-quản-lý-cơ-sở-và-cấp-cao-22112026) and `backend/scripts/seed_branch_dashboard_preview.sql`.

Real operating data restore record (23/11/2026): the user-provided February–November 2026 dump was restored in a separate local PostgreSQL 18 cluster under ignored `backend/target/` at `55433/gcmb`. This is the source retained for the [schema39 transfer](docs/Schema39%20Migration.md). The existing `localhost:5432/gcmb` database is untouched. See [restore counts and scope](docs/Local%20Database%20Reset%202026-11-13.md#bản-dump-vận-hành-10-tháng-23112026); the dump itself is not committed.

The detailed project references are:

- Report 1 — Project Introduction.
- Report 2 — Project Management Plan.
- GenZ Use Case List.
- GenZ Cinema AS-IS / TO-BE workflows.

- [Room Pricing and Room Management Validation](docs/Room%20Pricing%20and%20Room%20Management%20Validation.md) — backend validation behavior for room types, pricing rules, combo packages, and rooms.
- [Finance Fund and Expense Workflow](docs/Finance%20Fund%20and%20Expense%20Workflow.md) — fund receipt confirmation, category maintenance, branch expense requests, approval thresholds, payment, reimbursement, and evidence access.
- [UI Pagination](docs/UI%20Pagination.md) — quy tắc 5/10 mục mỗi trang, các màn đã tích hợp và phạm vi kiểm tra.
- [Business Assistant](docs/Business%20Assistant.md) — trợ lý QLCC tra cứu báo cáo theo ngày, nhân sự toàn chuỗi, ca làm và chấm công.
- [Database 39 tables (V84)](docs/Database%2039%20Tables%20V84.md) — gộp 112 bảng thành 39 bảng, cách giữ nghiệp vụ và kết quả kiểm thử trên dữ liệu thật.
- [Merge resolution 23/11/2026](docs/Merge%20Resolution%202026-11-23.md) — cách giữ naming convention, kết hợp các luồng và kết quả kiểm tra sau gộp main/Huy.


Keep detailed requirements, design, business rules, and test documentation outside this README. Add repository-relative links when approved documents are placed in `docs/`, or link to their authorized shared location.

README structure reference: [How to Write a Good README File — freeCodeCamp](https://www.freecodecamp.org/news/how-to-write-a-good-readme-file/).

Technical setup references: [Create React App environment variables](https://create-react-app.dev/docs/adding-custom-environment-variables/), [Spring Boot profiles](https://docs.spring.io/spring-boot/reference/features/profiles.html), and [Flyway documentation](https://documentation.red-gate.com/flyway).

## Team

| Name | Project role |
| --- | --- |
| Nguyen Minh Cao | Team Leader |
| Dao Van Huy | Member |
| Cu Thi Huyen Trang | Member |
| Nguyen Van Trong | Member; business stakeholder as Branch Manager |
| Nguyen Tuan Thanh | Member |

**Supervisor:** Nguyen Thi Hanh.

## License

GCMB is developed as an FPT University capstone project. A software license has not been specified in the supplied project materials. The team should agree on usage and distribution terms and add a `LICENSE` file before granting reuse rights.


Reception merge (15/10/2026): màn Phòng giữ bộ lọc ngày và lấy giờ hiện tại cộng 5 phút, không có ô chọn giờ riêng. AppShell dùng giao diện chung và ẩn ô tìm kiếm trên topbar khi màn Phòng đã có ô tìm kiếm. Giữ luồng đổi phòng/gia hạn và nối Checkout & lập bill tới các route thanh toán.

Checkout và thu gọn giao diện (24/10/2026): hoàn tất thanh toán/bill trả phòng trực tiếp về AVAILABLE (Trống), không còn bước Đang dọn hoặc nút Dọn xong. Bỏ API POST /api/v1/reception/rooms/{roomId}/finish-cleaning và không cho chọn CLEANING tại API/giao diện quản lý phòng. V16__retire_room_cleaning_status.sql chuyển phòng CLEANING cũ về AVAILABLE, xóa giờ dự kiến sẵn sàng và thêm ràng buộc không tạo trạng thái CLEANING mới; giữ nguyên booking, allocation và lịch sử trạng thái cũ. Lịch đặt tiếp theo và các kiểm tra trùng phòng vẫn áp dụng. Menu bên trái ở khung lễ tân/kế toán và bảng Phòng đang chọn bên phải có nút thu gọn/mở lại, dùng được bằng bàn phím; thu gọn không mất lựa chọn phòng hay bộ lọc. Trên màn hình nhỏ, menu thu gọn được ẩn thay vì chiếm một cột.

Checkout sớm và đặt lại phòng (24/10/2026): V17__release_finished_room_allocations.sql đồng bộ ràng buộc `no_room_overlap` với kiểm tra phòng trống/tạo booking: chỉ allocation RESERVED hoặc OCCUPIED giữ lịch phòng; FINISHED và RELEASED không chặn booking mới. Sau checkout đã hoàn tất, có thể đặt lại phòng dù giờ trả dự kiến của lượt trước chưa đến. Giữ nguyên toàn bộ mốc giờ và lịch sử booking/allocation; không thay đổi ràng buộc `no_booking_parallel_rooms`. Booking còn CONFIRMED/IN_HOUSE vẫn phải vượt qua kiểm tra trùng lịch hiện hành.

### Cọc QR 30% và nhiều quản lý cơ sở (25/10/2026)

- Khi bật thu cọc, số tiền bằng 30% giá booking do backend báo (combo hoặc tính giờ), làm tròn HALF_UP đến đồng. Đây là quy tắc mới thay cho mức cọc cấu hình riêng của combo trong luồng tạo booking. Không sửa các khoản cọc lịch sử. Tiền mặt chỉ ghi nhận khi lễ tân đã nhận tiền; chuyển khoản không còn ghi nhận thu thủ công lúc tạo booking.
- Chọn Chuyển khoản rồi bấm **Tạo booking & lấy QR cọc**: tạo booking giữ phòng, sau đó hiển thị QR có số tiền và mã tham chiếu riêng. Lưu mã booking trong bản nháp phiên để tải lại trang không tạo booking lần hai. Rời QR vẫn giữ booking; có thể mở **QR cọc 30%** trong chi tiết booking CONFIRMED chưa nhận cọc.
- API mới: `POST /api/v1/reception/bookings/{id}/deposit-payment` tạo/dùng lại yêu cầu cọc; `GET` cùng đường dẫn đọc trạng thái. Giới hạn booking thuộc cơ sở của lễ tân. Phản hồi gồm `status`, `bookingId`, `bookingCode`, `amount`, `receivedAmount`; yêu cầu chưa thu còn có `reference`, `expiresAt`, `bank`, `account`, `holder`, `qrUrl` khi còn hiệu lực. QR có hạn 30 phút; lấy lại QR sẽ hủy yêu cầu cũ đã hết hạn hoặc lệch giá. Không nhận cọc lần hai.
- Dùng cấu hình SePay hiện có: `SEPAY_BANK`, `SEPAY_ACCOUNT_NUMBER`, `SEPAY_ACCOUNT_HOLDER`, `SEPAY_WEBHOOK_KEY` trong `backend/.env`. Webhook `/api/v1/payments/sepay/webhook` xác thực và đối chiếu mã, tài khoản, số tiền, thời gian; chỉ sau đó tạo payment DEPOSIT và bút toán RECEIVE. Gửi lại cùng giao dịch không ghi trùng. Giao dịch sai số tiền, QR cũ, booking đã hủy/check-in hoặc giá đã đổi được lưu EXCEPTION để đối chiếu, không tự ghi nhận cọc. Không nhập khóa webhook trên frontend. Nhật ký mới: PLAN_DEPOSIT_PAYMENT, CONFIRM_SEPAY_DEPOSIT.
- Mỗi cơ sở có tối đa **2 quản lý**, một quản lý có thể phụ trách nhiều cơ sở. Gán thêm giữ nguyên cả các quản lý hiện tại lẫn những cơ sở người đó đang phụ trách. Áp dụng chung cho màn Cơ sở và phân quyền/tạo tài khoản. API cơ sở trả các tên/mã/tài khoản quản lý nối bằng dấu phẩy và `managerCount`, thay trường `managerId` đơn. Thu hồi/chuyển quản lý qua phân quyền tài khoản như trước.
- Migration mới `V18__allow_three_branch_managers.sql` đổi khóa chính phân công thành `(branch_id,user_id)`, giữ UNIQUE user_id và thêm trigger giới hạn 3. Không thay V1–V17 đã chạy; Flyway áp dụng V18 khi backend khởi động. Không tạo thêm file test.

### Quản lý nhiều cơ sở và chọn cơ sở trên dashboard (25/10/2026)

- Đây là cập nhật yêu cầu sau Report 2/3: quan hệ quản lý–cơ sở là nhiều–nhiều; mỗi cơ sở tối đa 2 quản lý. V19__managers_with_multiple_branches.sql bỏ UNIQUE user_id của phân công và bổ sung auth_token.selected_branch_id. Giữ nguyên V18 đã áp dụng và các phân công hiện hữu. Backend cần khởi động lại để Flyway chạy V19 trước khi dùng code mới.
- Màn Tài khoản → Vai trò & phạm vi truy cập: Quản lý cơ sở có thể tích nhiều cơ sở; danh sách gửi trong branchIds của API đổi quyền. Danh sách này thay thế toàn bộ phân công của tài khoản trong một transaction; bỏ chọn là thu hồi quyền tại cơ sở đó. Nếu phân công mới khiến một cơ sở vượt 2 quản lý, từ chối toàn bộ thay đổi. Người dùng cần đăng nhập lại sau khi đổi quyền như trước. branchId vẫn là cơ sở mặc định để tương thích dữ liệu/tài khoản cũ. AccountView bổ sung managedBranchIds và hiển thị tên tất cả cơ sở; lọc tài khoản theo cơ sở xét mọi phân công quản lý.
- Màn Cơ sở → Thêm quản lý chỉ thêm phân công, không chuyển người khỏi cơ sở khác; gọi lại phân công đã tồn tại không tạo trùng. Danh sách ứng viên không bị lặp khi người đó có nhiều cơ sở.
- Dashboard quản lý: dropdown **Cơ sở đang quản lý** cùng hàng với Thông tin tài khoản chỉ liệt kê các cơ sở ACTIVE được phân công. Đổi lựa chọn cập nhật phiên, tiêu đề cơ sở và tải lại dữ liệu, xóa bộ lọc/biểu mẫu phòng cũ. Các menu chưa triển khai vẫn là màn chờ theo phạm vi cơ sở đang chọn.
- API mới cho BRANCH_MANAGER: GET /api/v1/auth/branches trả [{id,name}], POST /api/v1/auth/branch với {branchId} trả Identity của cơ sở đã chọn. Có CSRF và kiểm tra phân công/cơ sở ACTIVE tại server; không thể chọn cơ sở ngoài quyền bằng cách sửa request. Lựa chọn được nhớ theo phiên đăng nhập. Nếu cơ sở bị thu hồi hoặc tạm ngừng, danh tính chọn lại một cơ sở còn hợp lệ; không còn cơ sở nào thì không tiếp tục sử dụng phiên quản lý.
- API phòng quản lý gửi X-GCMB-Branch-Id theo màn hình đang mở. SessionFilter xác minh lại phân công trước khi đặt phạm vi Identity, giúp các tab đang xem cơ sở khác nhau không ghi nhầm dữ liệu khi phiên đổi lựa chọn. Khách API không gửi header dùng cơ sở đang chọn của phiên. Header không tự cấp thêm quyền.
- File ảnh hưởng: branch/BranchAdministrationService, auth/{AuthRepository,AuthService,AuthController,SessionFilter,AuthSecurity}, accounts/{DTO,AccountRepository,AccountAccessService}; frontend BranchManagerDashboard, DashboardTopbar, RoleHomePage, AccountAccessDialog, BranchManagementPage, BranchRoomsPage và các API/styles liên quan. Không thêm file test.

### Bộ lọc tổng quan quản lý cơ sở (23/11/2026)

- Phần tiêu đề **Tổng quan cơ sở** hiển thị tên cơ sở và kỳ báo cáo.
- Năm thẻ **Doanh thu**, **Tổng giao dịch**, **Phòng đang sử dụng**, **Doanh thu F&B** và **Mặt hàng tồn thấp** chia đều chiều rộng mỗi hàng và tự xuống hàng khi thiếu chỗ. Quản lý xem tình trạng chấm công trong mục **Ca làm hôm nay & ngày mai**.
- Trang Tổng quan có phạm vi báo cáo theo ngày, tháng (Tháng 1–12 và năm), năm hoặc khoảng ngày. Doanh thu, giao dịch, F&B, hiệu suất hạng phòng và khung giờ cao điểm bám theo phạm vi này.
- Các thẻ **Doanh thu**, **Tổng giao dịch** và **Doanh thu F&B** hiển thị phần trăm tăng giảm so với ngày, tháng hoặc năm liền trước của cùng cơ sở. Kỳ tháng hoặc năm đang diễn ra đối chiếu theo thời gian tương ứng của kỳ trước. Khoảng ngày tùy chọn đối chiếu với khoảng ngay trước đó có cùng số ngày. Dấu **—** biểu thị kỳ trước thiếu giá trị gốc hoặc có giá trị bằng 0.
- Biểu đồ xu hướng doanh thu có bộ lọc riêng theo tháng, năm hoặc khoảng ngày. Biểu đồ vùng có tooltip theo ngày/tháng; khoảng ngày dài được gom theo tháng để dễ đọc. Khoảng ngày tùy chọn tối đa 366 ngày.
- API `/api/v1/branch-management/dashboard` nhận `scopePeriod`, `scopeFrom`, `scopeTo` cho phạm vi tổng quan và `revenuePeriod`, `revenueDate`, `revenueFrom`, `revenueTo` riêng cho biểu đồ; hai bộ lọc không ghi đè nhau. File ảnh hưởng: `frontend/src/features/branch/components/BranchOverviewDashboard.js`, `frontend/src/features/branch/components/branch-dashboard.css`, `backend/src/main/java/com/gcmb/backend/dashboard/DashboardController.java`.
- API tổng quan hỗ trợ `scopePeriod=DAY` với `scopeFrom` và `scopeTo` cùng ngày. `reportComparison` trả về `from`, `to` và `summary` của kỳ đối chiếu. `summary` gồm `revenue`, `billCount` và `fnbRevenue` theo cùng cách tính với `reportSummary`.

### Nguồn khách và điều hướng Tổng quan (24/11/2026)

- Biểu đồ **Nguồn khách** đếm lượt booking theo kênh Facebook, Zalo, TikTok và Instagram. Khoảng thời gian tính theo ngày nhận phòng dự kiến trong múi giờ của cơ sở. Bỏ qua booking đã hủy và các kênh khác. Biểu đồ hiển thị số 0 cho kênh không có lượt trong kỳ.
- Tổng quan Quản lý cấp cao thay **Cơ cấu thu nhập** bằng **Nguồn khách** với bộ lọc Ngày, Tháng, Năm và Cơ sở riêng. Tổng quan Quản lý cơ sở thêm cùng biểu đồ với bộ lọc Ngày, Tháng, Năm, giới hạn ở cơ sở đang quản lý. Hai màn hình mặc định tháng hiện tại. Mỗi biểu đồ giữ bộ lọc riêng với bộ lọc báo cáo và doanh thu.
- API `GET /api/v1/{head-office|branch-management}/dashboard/customer-sources` nhận `period=DAY|MONTH|YEAR` và `date` tương ứng `YYYY-MM-DD`, `YYYY-MM` hoặc `YYYY`. Quản lý cấp cao có thể gửi `branchId` hoặc xem toàn chuỗi. Quản lý cơ sở dùng cơ sở được xác thực từ phiên và `X-GCMB-Branch-Id`. Phản hồi `sources` gồm bốn mục `{channel, count}`. Triển khai frontend và backend cùng nhau để dùng biểu đồ mới.
- Logo GenZ trên thanh bên dẫn Quản lý cấp cao, Quản lý cơ sở và Kế toán về Tổng quan của vai trò. Với Lễ tân, logo mở danh sách **Booking** tại `/le-tan/bookings`. Mục Tổng quan của Lễ tân đã được bỏ. Đường dẫn cũ `/le-tan/tong-quan` chuyển tiếp về danh sách Booking.
- **Ẩn menu** trên máy tính thu thanh bên về dạng gọn. Quản lý cấp cao và Kế toán vẫn có thể mở từng chức năng bằng biểu tượng. Trên màn hình nhỏ, **Ẩn menu** đóng thanh điều hướng và **Mở menu** mở lại. Trạng thái được ghi nhớ theo vai trò.
- Thanh trên cùng của Quản lý cấp cao, Quản lý cơ sở, Lễ tân và Kế toán ẩn tên đăng nhập cạnh hai nút **Thông tin tài khoản** và **Đăng xuất**.

### Giới hạn hai quản lý và bố trí dropdown (25/10/2026)

- Yêu cầu hiện hành: mỗi cơ sở tối đa 2 quản lý; một quản lý vẫn có thể quản lý nhiều cơ sở. BranchAdministrationService chặn người thứ ba, kể cả khi gán từ màn tài khoản; giao diện phân quyền và bộ đếm cơ sở hiển thị giới hạn 2.
- Dropdown cơ sở nằm cùng hàng với **Thông tin tài khoản** và **Đăng xuất** trên desktop. Trên màn hình nhỏ, các điều khiển có thể xuống hàng để vừa khung.
- V20__limit_two_branch_managers.sql thay hàm trigger giới hạn 3 thành 2, không sửa V18/V19 đã phát hành. Migration kiểm tra phân công hiện hữu và báo cơ sở có quá 2 người để quản lý chủ động chọn người cần thu hồi; không tự xóa phân công. Khởi động lại backend để Flyway áp dụng các migration còn thiếu.
- Theo lựa chọn trực tiếp của người dùng, đã bỏ phân công qlcs.nguyenluongbang tại HN_HOA_BANG trên database local, ghi UNASSIGN_BRANCH_MANAGER. Giữ nguyên tài khoản và phân công tại cơ sở khác. Các môi trường khác cần tự kiểm tra dữ liệu trước khi chạy V20. Không thêm file test.

Hợp nhất giao diện (25/10/2026): `BookingManagementPage` giữ khung chi tiết booking có nút đóng và chế độ hộp thoại trên màn hình nhỏ, đồng thời hỗ trợ QR cọc 30%; rời QR tải lại danh sách và chi tiết để cập nhật tiền cọc. `DashboardTopbar` nhận đồng thời các thuộc tính thu gọn menu (`onToggleSidebar`, `sidebarExpanded`) và vùng chọn cơ sở (`accountHeader`).

### Checkout booking quá giờ (25/10/2026)

- Checkout tự báo phần quá giờ chưa thu từ `plannedEnd` hiện hành (đã gồm thời lượng gia hạn) đến lúc chốt bill, không yêu cầu bật đồng hồ trước. Đơn giá lấy từ cấu hình giá giờ của hạng phòng/cơ sở tại giờ bắt đầu quá hạn; làm tròn thời lượng lên từng phút và làm tròn tiền HALF_UP đến đồng.
- Nếu bật đồng hồ muộn, bổ sung đoạn từ `plannedEnd` đến `billedFrom` theo giá tại `plannedEnd`. Đoạn đồng hồ RUNNING dùng đơn giá đã lưu và tự dừng khi lập bill. Đồng hồ STOPPED giữ nguyên khoản đã ghi và thời điểm dừng; checkout chỉ bổ sung đoạn trước đồng hồ nếu thiếu, không thu lại thời gian đã chốt. Các đoạn được làm tròn phút riêng.
- API preview checkout bổ sung `overtime: [{from,to,minutes,hourlyPrice,amount,priceRuleId}]` và `overtimeAmount`; `lines` và `amount` đã bao gồm các khoản này. Preview chỉ đọc, chưa ghi phí. Request lập bill bổ sung `overtimeConfirmed` và `overtimeAmount`. Backend tính lại bằng giờ máy chủ trong giao dịch có khóa booking; thiếu xác nhận hoặc số tiền thay đổi trả 409, không ghi phí/bill. Gửi lại booking đã có bill trả bill hiện hữu, không thu trùng.
- Màn Checkout hiển thị từng khoảng giờ, đơn giá, tiền phát sinh và ô xác nhận bắt buộc; có nút **Cập nhật tiền phòng**. Khi lập bill gặp 409, tải lại preview và bỏ chọn xác nhận để lễ tân kiểm tra lại. Cần triển khai frontend/backend cùng nhau. Không thêm migration; không tính lại hóa đơn đã lập.
- File ảnh hưởng: `CheckoutDtos.java`, `BookingService.java`, `CheckoutService.java`, `CheckoutPage.js`. Các file test tạo trong đợt sửa này đã được xóa theo yêu cầu; giữ nguyên các test có sẵn.

### Tìm kiếm và tạo món F&B

- Các ô tìm kiếm tra trên nội dung tiếng Việt và tiếng Anh đã lưu, bỏ qua dấu tiếng Việt và chữ hoa/thường. Ví dụ `tran minh chau` tìm được **Trần Minh Châu**, còn `EPSON` tìm được **Epson**.
- Mỗi mặt hàng kho chỉ liên kết với một món chưa bị xóa tại cùng cơ sở. Khi thêm hoặc đổi tên món, hệ thống chặn tên đã có trong thực đơn. Món chế biến hoặc dịch vụ trùng tên hay mã với mặt hàng kho cần được tạo dưới loại **Hàng hóa** và liên kết kho. Các món đã tồn tại vẫn giữ lịch sử sử dụng.

### Giảm giá theo phần trăm khi checkout

- Trước khi lập hóa đơn, Lễ tân nhập mức giảm giá đã được duyệt ở cột chi tiết, ngay sau mục **Phụ phí**. Mức giảm từ 0% đến 100%, tối đa hai chữ số thập phân, áp dụng trên tổng tiền phòng, F&B và phụ phí. Hệ thống làm tròn tiền giảm đến đồng theo HALF_UP, trừ cọc khỏi tổng sau giảm giá rồi làm tròn khoản còn phải thu đến nghìn đồng. Nếu cọc vượt tổng sau giảm, Lễ tân cần xử lý cọc trước khi lập hóa đơn.
- `POST /api/v1/reception/bookings/{id}/checkout` nhận thêm `discountPercent` tùy chọn, mặc định 0%. Backend tính lại giảm giá và đối chiếu số phải thu trước khi lưu. Chi tiết bill và hóa đơn thuế trả thêm `grossAmount` và `discountAmount`. Trường `amount` là tổng sau giảm giá. Lịch sử lập bill ghi tỷ lệ và tiền giảm giá. Triển khai frontend và backend cùng nhau để dùng ô giảm giá.

### Phiếu tính tiền và yêu cầu hóa đơn thuế từ màn Thanh toán

- Lễ tân mở chi tiết bill đã thanh toán và chọn **In hóa đơn**. Trình duyệt in mẫu phiếu đen trắng cho giấy nhiệt 80 mm với logo GenZ, tên và hotline của cơ sở lập bill. Chọn khổ 80 mm trong cài đặt máy in.
- Khi bill đã tất toán (`SETTLED`), Lễ tân có thể chọn **Yêu cầu hóa đơn thuế** bên cạnh nút in. API trả HTTP 409 nếu gửi yêu cầu mới trước khi tất toán. Các yêu cầu đã gửi vẫn có thể tra cứu và xử lý.
- API chi tiết bill trả thêm `branchName`, `branchPhone` và `branchTimezone` từ cơ sở trên hóa đơn. Phiếu in dùng giờ vào/ra theo múi giờ cơ sở, các dòng hàng đã chốt, dòng **Giảm giá** và số tiền theo từng phương thức, gồm cọc đã áp dụng. Hai dòng **F&B** và **Phụ phí** cộng các dòng hàng tương ứng trước giảm giá. Tổng cộng bằng tổng sau giảm giá cộng điều chỉnh làm tròn.

### Tạo tài khoản và thông báo theo Expected UT (02/11/2026)

- UC-04 tạo tài khoản từ các trường được quản lý xác nhận: `employeeId`, `username`, `email`, `password`, `role`, `branchId`. Form có email chỉnh sửa được và dropdown vai trò/cơ sở; chọn nhân viên chỉ gợi ý giá trị ban đầu, backend không ghi đè request bằng hồ sơ. Vai trò toàn chuỗi không nhận `branchId`; vai trò tại cơ sở bắt buộc chọn cơ sở ACTIVE. Giữ kiểm tra nhân viên ACTIVE chưa có tài khoản, email/username duy nhất và chính sách mật khẩu. Không thay dữ liệu tài khoản đã tạo hay thêm migration.
- Quản lý cơ sở chỉ tạo tài khoản RECEPTIONIST cho nhân viên và cơ sở trong phạm vi đang quản lý; bộ lọc, dropdown hoặc sửa request không cấp thêm quyền. Các lỗi quyền tài khoản dùng MSG24 theo thao tác tạo/xem/phân quyền/đổi trạng thái. Lỗi CSRF giữ cách xử lý hiện có, không được coi là lỗi quyền nghiệp vụ.
- Đồng bộ MSG35 cho email trùng, MSG36 cho username ngoài 3–100 ký tự/định dạng, MSG40 có tên cơ sở cho phân công vào cơ sở không hoạt động. Áp dụng cho DEF-UT-055/058/059/063/095/097–099/104–105/107–108 và luồng tạo tài khoản DEF-UT-068–075/088–092.
- File ảnh hưởng: `AccountService`, `AccountAccessService`, `AccountProfileService`, `AccountRepository`, `AuthSecurity` và `AccountsPage.js`. Không thêm hoặc sửa file test; kiểm tra bổ sung trong bộ nhớ. Giữ nguyên DEF-UT-007/010/030/373 để thống nhất sau; không cập nhật sheet UT trong đợt này.
