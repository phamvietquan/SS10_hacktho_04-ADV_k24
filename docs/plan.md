# BookNest Library – Step-by-Step Implementation Plan

Each step is small, independently verifiable, and maps to clean Git commits.

---

## Step 0: Git Baseline & Pre-Work Documentation
- **Goal:** Establish a clean Git repository rooted at `starter-kit/` with commit #1 being the untouched starter-kit, then add project rules, specification (including `MINOR_DAMAGE` decision), and this plan.
- **Files:**
  - `docs/project-rules.md`
  - `docs/spec.md`
  - `docs/plan.md`
- **Verification:**
  - `git log --oneline` shows untouched starter-kit as commit #1.
  - `git status --ignored` confirms `booknest-library/.env` is ignored and untracked.
  - All rules, edge cases, out-of-scope items, and `MINOR_DAMAGE` decision are documented.
- **Commit:** `docs: add project rules, specification, and implementation plan`

---

## Step 1: Feature 4.1 – Search Fix, Member Filter & Pickup (Backend + Frontend)
- **Goal:** Fix case-insensitive trimmed book search, add `memberId` filter to `GET /api/loans`, implement `POST /api/loans/{id}/pickup`, and add UI controls.
- **Files to modify:**
  - `booknest-library/backend/src/main/java/com/booknest/controller/LoanController.java`
  - `booknest-library/backend/src/main/java/com/booknest/service/LoanService.java`
  - `booknest-library/frontend/src/api/loansApi.js`
  - `booknest-library/frontend/src/App.jsx`
  - `booknest-library/frontend/src/styles.css`
- **Verification:**
  - Automated unit/service tests for search trimming, case-insensitivity, whitespace-only keyword, `memberId` validation (`400`/`404`), combined filters, pickup hold window (`borrowDate..borrowDate+2`), invalid status (`409`), and missing loan (`404`).
  - Live `curl` tests against `localhost:8080` and UI check on `localhost:5173`.
- **Commit:** `feat(4.1): fix book search, add member filter and loan pickup`

---

## Step 2: Feature 4.2 – Loan Renewal with Overdue Fine & MySQL History (Backend + DB + Frontend)
- **Goal:** Add `renewal_logs` table via JPA entity, implement `POST /api/loans/{id}/renew` and `GET /api/loans/{id}`, and add Renewal & History UI.
- **Files to add/modify:**
  - `booknest-library/backend/src/main/java/com/booknest/model/RenewalLog.java` (new)
  - `booknest-library/backend/src/main/java/com/booknest/repository/RenewalLogRepository.java` (new)
  - `booknest-library/backend/src/main/java/com/booknest/repository/LoanRepository.java`
  - `booknest-library/backend/src/main/java/com/booknest/controller/LoanController.java`
  - `booknest-library/backend/src/main/java/com/booknest/service/LoanService.java`
  - `booknest-library/frontend/src/api/loansApi.js`
  - `booknest-library/frontend/src/App.jsx`
  - `booknest-library/frontend/src/styles.css`
- **Verification:**
  - Unit tests for shared late fine calculation (0 days, 1–3 days, 4–5 days, capped at book price), strict `extraDays` validation (`400`), status check (`409`), overdue > 5 days (`409`), max 2 renewals (`409` on 3rd), 10-day member quota across `BORROWED` loans only (10 allowed, 11 rejected), and accurate `oldDueDate`/`newDueDate` persistence in `renewal_logs`.
  - Live `curl` tests and browser reload (`F5`) verification confirming renewal history persists in MySQL.
- **Commit:** `feat(4.2): implement loan renewal with late fine and MySQL history`

---

## Step 3: Feature 4.3 – Book Return, Reward Points, `MINOR_DAMAGE` & Member Report (Backend + Frontend)
- **Goal:** Implement `POST /api/loans/{id}/return` (supporting `GOOD` and decided `MINOR_DAMAGE` rules) and `GET /api/reports/members`, plus full React UI.
- **Files to add/modify:**
  - `booknest-library/backend/src/main/java/com/booknest/dto/MemberReportRow.java` (new)
  - `booknest-library/backend/src/main/java/com/booknest/controller/ReportController.java` (new)
  - `booknest-library/backend/src/main/java/com/booknest/controller/LoanController.java`
  - `booknest-library/backend/src/main/java/com/booknest/service/LoanService.java`
  - `booknest-library/frontend/src/api/loansApi.js`
  - `booknest-library/frontend/src/App.jsx`
  - `booknest-library/frontend/src/styles.css`
- **Verification:**
  - Unit tests for return on time (`+10`), 1–3 days late (`0`), 4+ days late (`-10` floored at `0`), fine cap at book price, `MINOR_DAMAGE` (`20%` damage fee, `-5` / `-15` points floored at `0`), invalid condition (`400`), post-return pickup/renew blocked (`409`), and report aggregation/validation/exclusion of `damageFee`.
  - Live `curl` tests on `init.sql` and UI verification (report table & member points refresh).
- **Commit:** `feat(4.3): implement book return, reward points, minor damage rule, and member report`

---

## Step 4: End-to-End Verification, Code Review (`sample-agent.diff`) & Submission
- **Goal:** Run full Gradle test suite, run `npm run build`, reset MySQL with `init.sql`, execute real API + UI flows to capture genuine evidence, document the 3 bugs in `sample-agent.diff`, and complete `submission.md`.
- **Files to modify:**
  - `booknest-library/backend/src/test/java/com/booknest/service/LoanServiceTest.java` (unit/mock tests)
  - `submission.md`
- **Verification:**
  - `.\gradlew.bat test` passes 100%.
  - `npm run build` in `frontend/` passes with 0 errors.
  - Real `curl` outputs against live `http://localhost:8080` match recorded evidence in `submission.md`.
  - Browser end-to-end test confirms zero red console errors and persistence across `F5`.
  - `git status` is clean, `git diff --stat <first-commit> HEAD` shows zero out-of-scope edits, and `.env` / build artifacts are never tracked.
- **Commit:** `docs: complete sample-agent diff review and live verification submission`
