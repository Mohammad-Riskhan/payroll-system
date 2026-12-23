# LankaPay: Sri Lankan payroll system

Payroll for a single company in Sri Lanka: employees, attendance, leave, loans, monthly payroll with EPF, ETF and APIT, payslips and bank transfer files.

| Folder | Contents |
| --- | --- |
| `payroll/` | Backend: Java 17, Spring Boot 3.3, MySQL 8, Flyway |
| `pay-roll-system-f/` | Frontend: React 19, Vite 8 |

## Setup

You need Java 17, Node.js 20.19+ or 22.12+, and MySQL 8.

1. **Configure the backend.** Copy `payroll/.env.example` to `payroll/.env` and set `DB_PASSWORD` and `JWT_SECRET`. The `.env` file is ignored by git; never commit it.
2. **Start the backend** on http://localhost:8080. The first start creates the `payroll` database, its tables and the demo data.

   ```
   cd payroll
   ./mvnw spring-boot:run
   ```

   On Windows Command Prompt use `mvnw.cmd spring-boot:run`.
3. **Start the frontend** on http://localhost:5173.

   ```
   cd pay-roll-system-f
   npm install
   npm run dev
   ```

### Demo accounts

The first start creates `admin`, `hrmanager`, `payrollofficer`, `accountant`, `deptmanager` and `employee`, all with the password `Admin@123`. The login page offers them only on the development server. The public site offers `admin`, with full access for every visitor and the password in `pay-roll-system-f/.env.production`; remove that line to stop it.

**Before real use**, set `ADMIN_INITIAL_PASSWORD` to replace the password of `admin`, and disable the other demo accounts (`is_active = 0` in the `users` table).

## Environment variables

Backend, in `payroll/.env` or the real environment:

| Variable | Required | Meaning |
| --- | --- | --- |
| `DB_PASSWORD` | yes | Database password |
| `JWT_SECRET` | yes | Key that signs logins, at least 32 characters (`openssl rand -hex 32`) |
| `DB_URL` | no | JDBC address; default is `payroll` on localhost:3306 |
| `DB_USERNAME` | no | Database user; default `root` |
| `ADMIN_INITIAL_PASSWORD` | no | Replaces the demo password of the administrators on the next start. A password already changed is kept. |
| `CORS_ALLOWED_ORIGINS` | no | Browser addresses of the frontend, separated by commas; default is localhost, ports 5173 and 3000 |
| `SERVER_PORT` | no | Port of the backend; default `8080` |
| `TEST_DB_URL` | no | Database for the tests; default is `payroll_test` on localhost |

Frontend, in `pay-roll-system-f/.env.local`:

| Variable | Required | Meaning |
| --- | --- | --- |
| `VITE_API_BASE_URL` | no | Backend address; default `http://localhost:8080/api/v1` |

`npm run build` uses `https://payrollbk.riskhan.me/api/v1` from `.env.production` instead. To build for another backend, set `VITE_API_BASE_URL` in `.env.production.local`.

The backend does not start while a required variable is missing, or while `JWT_SECRET` is too short, and says which one. To run it on a server, see [payroll/deploy](payroll/deploy/README.md).

## Features

- **Employees:** personal, bank and salary details, recurring allowances and deductions. Leavers get a last working day instead of being deleted.
- **Attendance and overtime** per month. Closed once that month's payroll is locked.
- **Leave:** requests, approval and cancellation against yearly balances.
- **Loans:** recovered monthly through payroll until repaid, never taking net pay below zero.
- **Payroll:** calculate as often as needed, then lock. A locked payroll and its payslips no longer change.
- **Statutory rules** with start and end dates, so each month uses the rates in force at the time.
- **Reports:** payslips, EPF Form C and a bank transfer file for locked payrolls.
- **Self-service:** employees see their own payslips, attendance, leave and loans, and apply for leave. HR creates the login from the employee list.
- **Audit trail** of who changed what.

### How pay is worked out

- **Net pay** = gross pay − no-pay − EPF 8% − APIT − other deductions − loan installments.
- **EPF and ETF** apply to basic salary plus EPF-liable allowances, less no-pay. The employer adds EPF 12% and ETF 3%.
- **Overtime** = basic salary / 240 × 1.5 × hours.
- **No-pay** = basic salary / 22 × days.
- **Joiners and leavers** get basic salary and allowances for the calendar days they were employed.
- **APIT** from April 2025: the first 150,000 a month is free, then 6% on 83,333.33, 18%, 24% and 30% on 41,666.67 each, and 36% on the rest.

To correct a locked month, add a one-month salary component in a later month. For tax taken in excess use *Prior Period Tax Adjustment*, which is paid without EPF or tax.

### Who can do what

| Role | Access |
| --- | --- |
| Super admin | Everything |
| HR manager | Employees, salary components, attendance, leave, loans, employee logins; views payroll |
| Payroll officer | Calculates and locks payroll, statutory rules, reports, bank files; views attendance |
| Accountant | Loans, reports, bank files, audit trail; views payroll |
| Department manager | Employee list, attendance, leave |
| Employee | Own records only |

## Checks

```
cd payroll && ./mvnw test
cd pay-roll-system-f && npm run lint && npm run build
```

The backend tests need MySQL. They use their own `payroll_test` database and never touch `payroll`.

GitHub Actions runs the same checks on every push and pull request to `development` and `main`, and can deploy `main`: see [payroll/deploy/CI-CD.md](payroll/deploy/CI-CD.md).
