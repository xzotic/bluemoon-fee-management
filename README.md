# BlueMoon Apartment Fee & Resident Management

A web application that helps the management board of the BlueMoon apartment building keep track of residents, define the fees households owe, record payments and see where collection stands. It replaces the paper ledgers and Excel sheets the board uses today.

Built as a course project for *Introduction to Software Engineering*.

## Features

**Version 1.0**
- **Accounts:** register, sign in, edit your profile and change your password. A new account waits on an approval screen until an approved member accepts it; approved accounts can use every feature.
- **Apartments and residents:** apartments, households and their members, plus residency changes such as temporary stay and temporary absence.
- **Fee management:** create fees, either mandatory and based on apartment area (service fee, management fee) or voluntary contributions (charity and community funds).
  - Service fee: 2,500 to 16,500 VND per m² per month. Management fee: at least 7,000 VND per m² per month.
  - Each monthly fee belongs to one month (for example `2026-12`), and there is at most one service fee and one management fee per month, so no household is billed twice.
  - A contribution round may name a month, a quarter (`2026-Q4`), a year or no period at all.
  - Once any household has been billed, the fee's category and price can no longer be changed.
- **Fee collection:** generate the amount due for every household in one step (area × price), record full or partial payments, view payment history and print a household's fee notice.
- **Search and statistics:** look up households, residents and payments, see collected and outstanding amounts by month, by category and per contribution round, and export the report to Excel or CSV.

**Version 2.0**
- Parking fees per registered vehicle (motorbike 70,000 VND, car 1,200,000 VND per month).
- Electricity and water billed from meter readings with progressive tiers, and internet fees, collected on behalf of the providers. The water price list in the sample data is only an example: replace it with your supplier's tariff.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA |
| Authentication | JWT (stateless) |
| Frontend | React 18, React Router, Axios, Vite |
| Database | MySQL 8 or newer |

## Getting started

### Requirements
- [Git](https://git-scm.com/)
- [JDK 21](https://adoptium.net/)
- [Node.js 18+](https://nodejs.org/) (20 LTS recommended)
- [MySQL 8 or newer](https://dev.mysql.com/downloads/mysql/)

Maven is not required; the included Maven wrapper downloads it on first run.

### 1. Clone the repository
```bash
git clone https://github.com/xzotic/bluemoon-fee-management.git
cd bluemoon-fee-management
```

### 2. Create the database
Start MySQL, then load the schema and the sample data (39 apartments, 36 households, about 110 residents, fees and payments from September to December 2026, vehicles, meter readings and contribution rounds):
```bash
mysql -u root -p < database/schema.sql
mysql -u root -p < database/seed.sql
```

On Windows PowerShell the `<` operator does not work. Run these from the project root instead (or use MySQL Workbench: *File > Open SQL Script*, run `schema.sql`, then `seed.sql`):
```powershell
cmd /c "mysql -u root -p < database\schema.sql"
cmd /c "mysql -u root -p < database\seed.sql"
```

### 3. Configure and start the backend
Copy the example configuration and fill in your own MySQL password and a random JWT secret of at least 32 characters:

```bash
# macOS / Linux / Git Bash
cp backend/src/main/resources/application.properties.example \
   backend/src/main/resources/application-local.properties
```
```powershell
# Windows PowerShell
copy backend\src\main\resources\application.properties.example backend\src\main\resources\application-local.properties
```

Then run:
```bash
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```
```powershell
# Windows PowerShell (the quotes are required)
cd backend
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```
The API is now available at `http://localhost:8080`. The `application-local.properties` file holds secrets and is git-ignored, so never commit it.

### 4. Start the frontend
In a second terminal:
```bash
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173` and sign in with one of the sample accounts. They all use the password `Admin@123`:

| Username | Status |
|---|---|
| `admin`, `thukyc1`, `ketoan` | Approved: can use the whole application |
| `nguoimoi`, `phamthuha` | Pending: see the waiting-for-approval screen |
| `khongro` | Rejected |

Every approved account can use the whole application. An account created through the register page starts as **pending**: it can sign in but only sees a waiting-for-approval screen until an approved member accepts it under *Hệ thống → Duyệt tài khoản*. Nobody can approve their own account.

The sample data covers September to November 2026 in full. December's parking fees and electricity and water readings are left empty so you can try entering them.

To point the frontend at a different API address, create `frontend/.env.local` with `VITE_API_BASE_URL=http://host:port/api/v1`.

### 5. Run the tests (optional)
```bash
cd backend
./mvnw test          # Windows: .\mvnw.cmd test
```

## Project structure

```
.
├── backend/     Spring Boot REST API (controller / service / repository / entity / dto)
├── frontend/    React single-page application
├── database/    schema.sql (tables) and seed.sql (sample data)
└── docs/        project documents (ARCHITECTURE.md has the architecture, conventions and ER diagram)
```

## API overview

Base URL: `http://localhost:8080/api/v1`. Protected endpoints expect the header `Authorization: Bearer <token>`. "yes" means an **approved** account; a pending account only reaches `/auth/*`.

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/register` | no | Create an account (starts pending) |
| POST | `/auth/login` | no | Sign in and receive a token |
| GET | `/auth/me` | yes | Current user's profile |
| PUT | `/auth/profile` | yes | Update profile |
| PUT | `/auth/change-password` | yes | Change password |
| GET | `/accounts`, `/accounts/pending-count` | yes | Accounts and their approval status |
| POST | `/accounts/{id}/approve`, `/accounts/{id}/reject` | yes | Accept or refuse an account (not your own) |
| GET/POST/PUT/DELETE | `/fee-items` | yes | Fee items |
| POST | `/fee-items/{id}/generate-collections` | yes | Create amounts due for all households |
| GET | `/fee-collections` | yes | List/filter collections (`feeItemId`, `householdId`, `status`, `keyword`) |
| GET | `/fee-collections/history` | yes | Payment history |
| GET | `/fee-collections/notice` | yes | Fee notice for one household |
| POST | `/fee-collections/{id}/pay` | yes | Record a payment |
| GET | `/statistics/overview`, `/monthly`, `/by-category`, `/voluntary-campaigns`, `/details` | yes | Statistics (see `docs/STATISTICS_MODULE.md`) |
| GET | `/statistics/export/excel`, `/statistics/export/csv` | yes | Download the report |
| GET/POST/PUT/DELETE | `/vehicles` | yes | Registered vehicles |
| POST | `/vehicles/parking-fees/generate` | yes | Create the month's parking fee |
| GET/PUT/DELETE | `/utilities/bills`, `/utilities/meter-readings`, `/utilities/tariffs` | yes | Electricity, water, internet and their price lists (see `docs/EXTRAS_MODULE.md`) |

Endpoints for the other modules are added under the same base URL as they are built.

## Contributing

1. Each member works on their own branch (`dev_mem2` … `dev_mem5`). Before starting, bring it up to date with `main`: `git pull origin main`.
2. Commit with a clear prefix (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`), using your own GitHub account.
3. Push your branch and open a Pull Request into `main`. Another team member reviews it before it is merged.
4. `main` holds the stable version; nobody pushes to it directly.

Keep schema changes in `database/schema.sql`. The backend validates tables against the entities at startup, so after someone changes the schema everyone resets their local database: drop the old one, then run `schema.sql` and `seed.sql` again as in step 2.
```sql
DROP DATABASE IF EXISTS bluemoon_db;
```
Run that line in MySQL Workbench or in the `mysql -u root -p` prompt. If you would rather keep your data, run the matching files in `database/migrations/` instead (for the account approval change: `2026-12-10-account-approval.sql`). Module conventions are described in `docs/ARCHITECTURE.md`.

## Troubleshooting

| Problem | Fix |
|---|---|
| `Access denied for user` | Check the MySQL username and password in `application-local.properties`. |
| Backend fails with a schema validation error | Your database is out of date. Reset it as shown above. |
| `Could not resolve placeholder 'app.jwt.secret'` | The backend was started without `-Dspring-boot.run.profiles=local`, or the local file is missing. |
| Port 8080 already in use | Stop the other program, or change `server.port` in your local file and set `VITE_API_BASE_URL`. |
| Wrong Java version | `java -version` must report 21. |
| CORS error in the browser | Open the app at exactly `http://localhost:5173`. |
| `Unable to find a single main class` | An old `AuthApplication.java` is left over. Delete `backend/src/main/java/com/bluemoon/auth/AuthApplication.java` (the entry point is `com.bluemoon.BluemoonApplication`) and run `mvnw clean`. |
| A contribution round for `2026-Q4` shows under December in the monthly statistics | Expected: a round named by quarter is counted in the quarter's last month. Choose *Theo ngày thực thu* on the statistics page to see the month the money came in. |
| `./mvnw: Permission denied` | Run `chmod +x backend/mvnw`. |
| PowerShell: `Unknown lifecycle phase ".run.profiles=local"` | Quote the argument: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`. |
| PowerShell: `The '<' operator is reserved` | Use `cmd /c "mysql -u root -p < database\schema.sql"` or MySQL Workbench. |

## Team

BlueMoon project team: five members, each owning one module (accounts, residents, fee collection, statistics, v2.0 extensions and QA).
