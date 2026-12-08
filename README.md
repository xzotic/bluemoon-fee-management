# BlueMoon Apartment Fee & Resident Management

A web application that helps the management board of the BlueMoon apartment building keep track of residents, define the fees households owe, record payments and see where collection stands. It replaces the paper ledgers and Excel sheets the board uses today.

Built as a course project for *Introduction to Software Engineering*.

## Features

**Version 1.0**
- **Accounts:** register, sign in, edit your profile and change your password. All other features require a signed-in account.
- **Apartments and residents:** apartments, households and their members, plus residency changes such as temporary stay and temporary absence.
- **Fee management:** create fees, either mandatory and based on apartment area (service fee, management fee) or voluntary contributions (charity and community funds). Only administrators can create, edit or delete fees.
- **Fee collection:** record payments per household and view payment history.
- **Search and statistics:** look up households, residents and payments, and see summaries of collected and outstanding amounts.

**Version 2.0**
- Parking fees per registered vehicle (motorbike 70,000 VND, car 1,200,000 VND per month).
- Electricity and water billed from meter readings with progressive tiers, and internet fees, collected on behalf of the providers. The water price list in the sample data is only an example: replace it with your supplier's tariff.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA |
| Authentication | JWT (stateless) |
| Frontend | React 18, React Router, Axios, Vite |
| Database | MySQL 8 |

## Getting started

### Requirements
- [Git](https://git-scm.com/)
- [JDK 21](https://adoptium.net/)
- [Node.js 18+](https://nodejs.org/) (20 LTS recommended)
- [MySQL 8](https://dev.mysql.com/downloads/mysql/)

Maven is not required; the included Maven wrapper downloads it on first run.

### 1. Clone the repository
```bash
git clone https://github.com/<ORG_OR_USER>/<REPO_NAME>.git
cd <REPO_NAME>
```

### 2. Create the database
Start MySQL, then load the schema and the sample data:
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
Open `http://localhost:5173` and sign in with the sample account:

| Username | Password |
|---|---|
| `admin` | `Admin@123` |

Accounts created through the register page are regular members. Only `admin` (role `BQT_ADMIN`) can create, edit or delete fee items, apartments, households and residents; members can view and search, and record fee payments.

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

Base URL: `http://localhost:8080/api/v1`. Protected endpoints expect the header `Authorization: Bearer <token>`.

| Method | Path | Auth | Description |
|---|---|---|---|
| POST | `/auth/register` | no | Create an account |
| POST | `/auth/login` | no | Sign in and receive a token |
| GET | `/auth/me` | yes | Current user's profile |
| PUT | `/auth/profile` | yes | Update profile |
| PUT | `/auth/change-password` | yes | Change password |
| GET/POST/PUT/DELETE | `/fee-items` | yes (write: admin) | Fee items |
| POST | `/fee-items/{id}/generate-collections` | admin | Create amounts due for all households |
| GET | `/fee-collections` | yes | List/filter collections (`feeItemId`, `householdId`, `status`, `keyword`) |
| GET | `/fee-collections/history` | yes | Payment history |
| GET | `/fee-collections/notice` | yes | Fee notice for one household |
| POST | `/fee-collections/{id}/pay` | yes | Record a payment |
| GET | `/statistics/overview`, `/monthly`, `/by-category`, `/voluntary-campaigns`, `/details` | yes | Statistics (see `docs/STATISTICS_MODULE.md`) |
| GET | `/statistics/export/excel`, `/statistics/export/csv` | yes | Download the report |
| GET/POST/PUT/DELETE | `/vehicles` | yes (write: admin) | Registered vehicles |
| POST | `/vehicles/parking-fees/generate` | admin | Create the month's parking fee |
| GET/PUT/DELETE | `/utilities/bills`, `/utilities/meter-readings` | yes (write: admin) | Electricity, water, internet (see `docs/EXTRAS_MODULE.md`) |

Endpoints for the other modules are added under the same base URL as they are built.

## Contributing

1. Branch from `develop`: `git checkout -b feature/<module>-<short-name>`.
2. Commit with a clear prefix (`feat:`, `fix:`, `docs:`, `refactor:`, `test:`).
3. Push and open a Pull Request into `develop`. Another team member reviews it before it is merged.
4. `main` holds the stable version; nobody pushes to it or to `develop` directly.

Keep schema changes in `database/schema.sql`. The backend validates tables against the entities at startup, so after someone changes the schema everyone resets their local database: drop the old one, then run `schema.sql` and `seed.sql` again as in step 2.
```sql
DROP DATABASE IF EXISTS bluemoon_db;
```
Run that line in MySQL Workbench or in the `mysql -u root -p` prompt. Module conventions are described in `docs/ARCHITECTURE.md`.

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
| `./mvnw: Permission denied` | Run `chmod +x backend/mvnw`. |
| PowerShell: `Unknown lifecycle phase ".run.profiles=local"` | Quote the argument: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`. |
| PowerShell: `The '<' operator is reserved` | Use `cmd /c "mysql -u root -p < database\schema.sql"` or MySQL Workbench. |

## Team

BlueMoon project team: five members, each owning one module (accounts, residents, fee collection, statistics, v2.0 extensions and QA).
