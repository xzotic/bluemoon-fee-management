# Architecture and ERD

## 1. Overview

```
Browser (React + Vite, :5173)
        │  HTTPS/JSON, header  Authorization: Bearer <JWT>
        ▼
Spring Boot REST API (:8080)  /api/v1/**
  controller → service → repository (Spring Data JPA)
        │
        ▼
MySQL 8  (database bluemoon_db)
```

- **Authentication:** `POST /api/v1/auth/login` returns a JWT. `SecurityConfig` contains a filter that reads the `Authorization` header, validates the token with `JwtService` and sets the logged-in user. All endpoints except login and register require a valid token; otherwise the API answers `401`.
- **Frontend:** `AuthContext` keeps the logged-in user and stores the token in `localStorage` (`bluemoon_token`). `ProtectedRoute` blocks pages when not signed in. `Layout` provides the shared sidebar and header; each module adds its pages under it in `App.jsx`. `api/authApi.js` exports a shared axios instance that attaches the token to every request.
- **Packages:** `com.bluemoon.BluemoonApplication` is the entry point in the root package. Each module is a sub-package `com.bluemoon.<module>` with `controller / service / repository / entity / dto`. The existing example is `com.bluemoon.auth`.
- **Schema rule:** Hibernate runs with `ddl-auto=validate`, so entities must match `database/schema.sql` exactly.

## 2. Modules and owners

| Module | Backend package | URL prefix | Frontend route | Tables |
|---|---|---|---|---|
| Accounts | `com.bluemoon.auth` | `/api/v1/auth` | `/login`, `/register`, `/profile` | `users` |
| Residents & apartments | `com.bluemoon.resident` | `/api/v1/apartments`, `/households`, `/residents` (+ `/residents/{id}/changes`) | `/residents` | `apartments`, `households`, `residents`, `residency_changes` |
| Fees & collection | `com.bluemoon.fee` | `/api/v1/fee-items`, `/api/v1/fee-collections` | `/fees` | `fee_items`, `fee_collections`, `fee_payments` |
| Statistics | `com.bluemoon.statistics` | `/api/v1/statistics` | `/statistics` | read-only on the fee tables (see `docs/STATISTICS_MODULE.md`) |
| v2.0 extras | `com.bluemoon.extras` | `/api/v1/vehicles`, `/api/v1/vehicles/parking-fees`, `/api/v1/utilities` | `/extras/vehicles`, `/extras/parking`, `/extras/utilities` | `vehicles`, `utility_settings`, `utility_tariffs`, `meter_readings` (see `docs/EXTRAS_MODULE.md`) |

## 3. Entity relationship diagram (current schema)

```mermaid
erDiagram
    users ||--o{ fee_items : "created_by"
    users ||--o{ fee_collections : "collected_by"
    apartments ||--o{ households : "has"
    households ||--o{ residents : "has members"
    residents ||--o{ residency_changes : "history"
    households ||--o{ fee_collections : "owes"
    fee_items ||--o{ fee_collections : "generates"
    fee_collections ||--o{ fee_payments : "paid by"
    users ||--o{ fee_payments : "collected_by"
    households ||--o{ vehicles : "registers"
    households ||--o{ meter_readings : "has readings"

    users {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar full_name
        varchar email UK
        varchar phone
        varchar status
        boolean is_active
        timestamp created_at
        timestamp updated_at
    }
    apartments {
        bigint id PK
        varchar room_code UK
        int floor_number
        decimal area_m2
        varchar apartment_type
        varchar owner_name
    }
    households {
        bigint id PK
        bigint apartment_id FK
        varchar head_of_household
        varchar phone
        date move_in_date
    }
    residents {
        bigint id PK
        bigint household_id FK
        varchar full_name
        varchar id_number
        date date_of_birth
        varchar residency_status
        varchar note
    }
    residency_changes {
        bigint id PK
        bigint resident_id FK
        varchar change_type
        date from_date
        date to_date
        varchar reason
        varchar recorded_by
        timestamp created_at
    }
    vehicles {
        bigint id PK
        bigint household_id FK
        varchar vehicle_type
        varchar license_plate UK
        timestamp created_at
    }
    utility_settings {
        varchar utility_type PK
        varchar unit
        decimal vat_percent
        decimal env_fee_percent
        varchar note
    }
    utility_tariffs {
        bigint id PK
        varchar utility_type
        int tier_no
        decimal from_qty
        decimal to_qty
        decimal unit_price
    }
    meter_readings {
        bigint id PK
        bigint household_id FK
        varchar utility_type
        varchar billing_cycle
        decimal previous_index
        decimal current_index
        decimal consumption
        decimal amount
    }
    fee_items {
        bigint id PK
        varchar name
        varchar category
        varchar billing_type
        decimal unit_price
        varchar billing_cycle
        varchar description
        date due_date
        bigint created_by FK
        timestamp created_at
    }
    fee_payments {
        bigint id PK
        bigint collection_id FK
        decimal amount
        timestamp paid_at
        bigint collected_by FK
        varchar note
    }
    fee_collections {
        bigint id PK
        bigint fee_item_id FK
        bigint household_id FK
        decimal amount_due
        decimal amount_paid
        varchar status
        timestamp paid_at
        bigint collected_by FK
    }
```

## 4. Access control

There are no separate roles: every approved account can use every feature. New accounts must be accepted first.

| Account status | What it can do |
|---|---|
| `PENDING` (just registered) | Sign in, see and edit its own profile (`/api/v1/auth/**`). Every other endpoint returns `403`, and the frontend shows the waiting-for-approval screen. |
| `APPROVED` | Everything: residents, fees and payments, statistics, v2.0 services, and the account review screen (`/api/v1/accounts`). |
| `REJECTED` | Same as `PENDING`; the screen says the account was refused. An approved account can approve it again later. |

Any approved account can approve or reject the others (`POST /api/v1/accounts/{id}/approve|reject`). Nobody can review their own account, and the last approved account cannot be locked, so the board can never lock itself out. The JWT filter reads the status from the database on every request, so a decision takes effect at once, even for tokens that are already issued. In the frontend, `ProtectedRoute` shows `PendingApprovalPage` instead of the app while `user.status !== "APPROVED"`.

The seed accounts `admin` and `thukyc1` are approved; `nguoimoi` is pending, to demonstrate the flow. For a database created before this change, run `database/migrations/2026-12-10-account-approval.sql`.

## 5. Key business rules

- **Mandatory fees** (service, management): `amount_due = unit_price × apartments.area_m2`, per month (`billing_cycle` like `2026-11`).
- **Voluntary contributions:** collected per round, the household chooses the amount.
- **Payment status:** `UNPAID`, `PARTIAL`, `PAID`. Every payment is a row in `fee_payments`; `fee_collections.amount_paid` is their sum. Overpayment is rejected (400).
- **One row per household per fee** (`UNIQUE(fee_item_id, household_id)`).
- **Price limits:** service fee 2,500–16,500 VND/m²; management fee from 7,000 VND/m².
- **Locks:** once a fee has collections, its category/type/price cannot change and it cannot be deleted (409). A collection with payments cannot be deleted (409).
- **Residency status:** `THUONG_TRU`, `TAM_TRU`, `TAM_VANG`.
- **v2.0 parking:** motorbike 70,000 VND and car 1,200,000 VND per vehicle per month, one `fee_items` row per month (`category=PARKING`, `billing_type=PER_VEHICLE`).
- **v2.0 utilities:** electricity and water are priced from meter readings with progressive tiers plus VAT and environment fee; internet is a typed amount. Each month is a `fee_items` row (`ELECTRICITY`, `WATER`, `INTERNET`, `billing_type=MANUAL`). The fee page of Member 3 collects the money; these items are created and edited only under `/extras`.

## 6. Main flow

Register → sign in → create a fee item → press “Sinh danh sách” (`POST /fee-items/{id}/generate-collections`) to create a `fee_collections` row for each household → record payments (`POST /fee-collections/{id}/pay`) → statistics read `fee_collections` and `fee_payments`.

## 7. Residents module notes

- **Apartment types:** `RESIDENTIAL`, `KIOT`, `PENTHOUSE` (validated). Floors 1 to 30.
- **Residency events:** `POST /api/v1/residents/{id}/changes` records an event with dates (`TAM_TRU`, `TAM_VANG`, `TRO_VE`, `CHUYEN_DEN`, `CHUYEN_DI`, `KHAC`) and updates the resident's current status; `GET` returns the history, newest first.
- **Errors:** every error returns JSON `{ "status": ..., "message": ... }` (see `GlobalExceptionHandler`), which the frontend displays.
- **Export:** the residents page exports apartments, households and residents to CSV (Excel-compatible) and can print the lists.
