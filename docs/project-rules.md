# BookNest Library – Project Rules & Agent Conventions

This document defines concrete, verifiable rules that every coding agent and developer must follow when working on `booknest-library`.

---

## 1. Scope & Protected Files

| Rule | Verification |
|---|---|
| **Do NOT modify `sample-agent.diff`** (used for Section 4.4 code review). | `git diff 2106247 -- sample-agent.diff` produces empty output. |
| **Do NOT modify `booknest-library/database/init.sql`** or `booknest-library/.env.example`. | `git diff 2106247 -- booknest-library/database/init.sql booknest-library/.env.example` produces empty output. |
| **Do NOT change `BOOKNEST_TODAY`** (`2026-12-22`) in `.env` or `application.properties`. | `GET /api/health` returns `"today": "2026-12-22"`. |
| **Do NOT commit secrets or build artifacts** (`.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`, `.idea/`). | `git ls-files` contains none of those paths and `git status` is clean. |

---

## 2. Backend Conventions (Java 17 + Spring Boot 3 + MySQL 8)

1. **Architecture layering:**
   - Controllers (`com.booknest.controller`) handle HTTP routing, query/body extraction, and response envelopes only.
   - Business rules and transactions live in Service classes (`com.booknest.service`).
   - Database access lives in Spring Data JPA Repositories (`com.booknest.repository`).
   - JPA Entities (`com.booknest.model`) map cleanly to MySQL tables using `spring.jpa.hibernate.ddl-auto=update`.
2. **Naming:**
   - All new files, classes, methods, variables, JSON fields, tables, and columns must use clear, meaningful English names.
   - Java uses `camelCase` / `PascalCase`; MySQL tables and columns use `snake_case`.
3. **No hard-coded sample data:**
   - Never hard-code book IDs, member IDs, book prices, daily fines, dates, or points from `init.sql`.
   - Always compute `today` via `loanService.getToday()` (configured from `BOOKNEST_TODAY`).
   - Always fetch prices, daily fines, and current points dynamically from the database.
4. **Error handling contract:**
   - All business/validation errors must throw `ApiException(HttpStatus, message)` and return JSON `{ "error": "..." }`:
     - `400 Bad Request`: missing, malformed, wrong type, or out-of-range input.
     - `404 Not Found`: loan or member ID does not exist.
     - `409 Conflict`: invalid loan status transition or business rule violation (hold window, max renewals, overdue > 5 days, member 10-day quota, max 3 active loans).
   - Strictly validate JSON numeric fields (e.g., `extraDays` must be a JSON integer, rejecting floats like `2.5` or strings like `"3"`).
5. **Data integrity & money/points rules:**
   - All monetary amounts (`price`, `dailyFine`, `renewalFine`, `lateFine`, `damageFee`, `fine`, `totalFine`) are non-negative integers in VND.
   - Member `points` is an integer and must never drop below `0`.
   - Write operations that modify multiple records/tables (renewal + `renewal_logs`, return + `members.points`) must be annotated with `@Transactional`.
   - Existing endpoints (`GET /api/books`, `GET /api/members`, `GET /api/loans`, `POST /api/loans`, `GET /api/health`) must remain backward-compatible.

---

## 3. Database Conventions

1. Existing tables (`books`, `members`, `loans`) already contain all needed columns; do not alter existing column semantics.
2. Any new table (e.g., `renewal_logs`) must be automatically created by Hibernate (`ddl-auto=update`) on application startup so re-running `database/init.sql` followed by `gradlew bootRun` works seamlessly with zero manual DDL steps.

---

## 4. Frontend Conventions (React + Vite)

1. All backend HTTP calls must be centralized in `frontend/src/api/loansApi.js`.
2. Keep the UI clean, responsive, and consistent with existing `styles.css`.
3. Every mutation (create, pickup, renew, return) must refresh backend state so data persists across page reloads (`F5`).
4. Display server error messages clearly in the banner when API requests fail.
5. **Verification:**
   - `npm run build` in `booknest-library/frontend/` must exit with code `0` and zero errors.
   - Browser DevTools Console must have zero red errors during normal flows.

---

## 5. Git & Verification Workflow

1. First commit must be the untouched starter-kit baseline.
2. Implement incrementally with at least 3 meaningful commits following progress (docs/spec → 4.1 → 4.2 → 4.3 → verification & submission).
3. Every task must be verified against the live Spring Boot + MySQL + React stack (and JUnit tests where applicable) before being marked complete.
4. All evidence recorded in `submission.md` must come from real command executions against the initialized `booknest_db` database.
