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
| Fees & collection | `com.bluemoon.fee` (suggested) | `/api/v1/fee-items`, `/collections` | `/fees` | `fee_items`, `fee_collections` |
| Statistics | `com.bluemoon.statistics` (suggested) | `/api/v1/statistics` | `/statistics` | read-only on the tables above |
| v2.0 extras | `com.bluemoon.extras` (suggested) | `/api/v1/vehicles`, `/utilities` | `/extras` | new: `vehicles`, utility charges |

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

    users {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar full_name
        varchar email UK
        varchar phone
        varchar role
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
    fee_items {
        bigint id PK
        varchar name
        varchar category
        varchar billing_type
        decimal unit_price
        varchar billing_cycle
        varchar description
        bigint created_by FK
        timestamp created_at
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

The assignment statement does not define separate roles: every Management Board (BQT) member signs in and uses the system. We add one rule on top of it:

| Action | Who |
|---|---|
| Create, edit, delete fee items (`POST/PUT/PATCH/DELETE /api/v1/fee-items/**`) | `BQT_ADMIN` only (enforced in `SecurityConfig`, others get `403`) |
| Everything else (view fees, record payments, residents, statistics, own profile) | any signed-in user |

New accounts get `BQT_MEMBER`; the seed account `admin` is `BQT_ADMIN`. Keep fee-item URLs under `/api/v1/fee-items` so the rule applies. In the frontend, hide the create/edit/delete buttons when `user.role !== "BQT_ADMIN"`.

## 5. Key business rules

- **Mandatory fees** (service, management): `amount_due = unit_price × apartments.area_m2`, per month (`billing_cycle` like `2026-11`).
- **Voluntary contributions:** collected per round, the household chooses the amount.
- **Payment status:** `UNPAID`, `PAID` (optionally `PARTIAL`).
- **Residency status:** `THUONG_TRU`, `TAM_TRU`, `TAM_VANG`.
- **v2.0 parking:** motorbike 70,000 VND and car 1,200,000 VND per vehicle per month.

## 6. Main flow

Register → sign in → create a fee item → system creates a `fee_collections` row for each household → record payments → statistics read `fee_collections`.

## 7. Residents module notes

- **Apartment types:** `RESIDENTIAL`, `KIOT`, `PENTHOUSE` (validated). Floors 1 to 30.
- **Residency events:** `POST /api/v1/residents/{id}/changes` records an event with dates (`TAM_TRU`, `TAM_VANG`, `TRO_VE`, `CHUYEN_DEN`, `CHUYEN_DI`, `KHAC`) and updates the resident's current status; `GET` returns the history, newest first.
- **Errors:** every error returns JSON `{ "status": ..., "message": ... }` (see `GlobalExceptionHandler`), which the frontend displays.
- **Export:** the residents page exports apartments, households and residents to CSV (Excel-compatible) and can print the lists.
