# BookNest Library – Functional & Technical Specification

## 1. System Baseline & Shared Business Rules

- **System current date (`TODAY`):** Read dynamically from `BOOKNEST_TODAY` in `.env` (default `2026-12-22`).
- **Loan lifecycle statuses:** `RESERVED`, `BORROWED`, `RETURNED`, `CANCELLED`.
- **Active loans:** `RESERVED` or `BORROWED` (maximum `3` active loans per member).
- **Due date on creation:** `dueDate = borrowDate + 14 days`.
- **Late days formula:**
  ```text
  lateDays = max(DAYS.between(dueDate, TODAY), 0)
  ```
  Returning or renewing on `dueDate` (or earlier) means `lateDays = 0`.
- **Shared late fine formula** (used for both renewal fine and return late fine):
  - If `lateDays <= 0`: `fine = 0`.
  - Days `1..3`: `1 × book.dailyFine` per day.
  - Days `4+`: `2 × book.dailyFine` per day.
  - Per-calculation cap: `fine = min(rawFine, book.price)`.
  - Formula:
    ```text
    singleDays = min(lateDays, 3)
    doubleDays = max(lateDays - 3, 0)
    fine = min(singleDays * dailyFine + doubleDays * 2 * dailyFine, bookPrice)
    ```
- **Error response format:** `{ "error": "<clear English message>" }` with HTTP status `400`, `404`, or `409`.

---

## 2. Out of Scope (Phạm vi không làm)

To avoid scope creep and breaking grading expectations, the following are explicitly **excluded**:
- Managing physical copy counts / inventory stock per book title.
- User authentication, login, roles, or authorization.
- CRUD screens/APIs for books or members (only existing list APIs + points updates on return).
- Cancelling loans (API or UI) or deleting loans/history records.
- Ranking, leaderboards, or alternative sorting orders in the member report (must strictly sort by `memberId` ascending).
- Changing `database/init.sql`, `sample-agent.diff`, or `BOOKNEST_TODAY`.

---

## 3. Feature 4.1 – Book Title Search Fix, Member Filter & Loan Pickup

### 3.1. `GET /api/loans`
Query parameters (all optional, combinable):
- `status`: `RESERVED | BORROWED | RETURNED | CANCELLED` (invalid value → `400`).
- `keyword`: book title substring search.
  - Trim leading and trailing whitespace.
  - Case-insensitive matching (`Locale.ROOT`).
  - Whitespace-only `keyword` is treated as empty (no keyword filter applied).
- `memberId`: filter loans belonging to a member.
  - Must be a positive whole number (`^[1-9]\d{0,17}$`); otherwise → `400`.
  - Member must exist in `members`; otherwise → `404`.
- Result ordering: ascending by `loan.id` (`{ "loans": [...] }`).

### 3.2. `POST /api/loans/{id}/pickup`
Transitions a loan from `RESERVED` to `BORROWED`.
- Loan not found → `404`.
- Loan status is not `RESERVED` → `409`.
- Hold window check (3-day hold): allowed only when `borrowDate <= TODAY <= borrowDate + 2 days`.
  - `TODAY < borrowDate` (too early) → `409`.
  - `TODAY > borrowDate + 2 days` (hold expired) → `409`.
- On success: sets `status = BORROWED`; keeps `borrowDate` and `dueDate` unchanged; returns `200 OK` with `{ "loan": <Loan> }`.

### 3.3. Frontend (4.1)
- Add member dropdown filter alongside status dropdown and keyword input.
- Add **"Nhận sách"** action button on `RESERVED` rows; display feedback banner and reload list/members.

### 3.4. Edge Cases (4.1)
- `keyword="harry"` matches `"Harry Potter ..."` (case-insensitive).
- `keyword="  Clean Code  "` matches `"Clean Code"` (trimmed).
- `keyword="   "` returns all loans matching other active filters (same as omitted).
- `memberId=0`, `memberId=-1`, `memberId=abc`, `memberId=1.5` → `400`.
- `memberId=999` → `404`.
- `status=RESERVED&memberId=1&keyword=harry` combines all 3 filters accurately.
- Pickup on exact boundary `TODAY == borrowDate` (e.g., loan #1, `2026-12-22`) → succeeds.
- Pickup on exact boundary `TODAY == borrowDate + 2` (e.g., loan #4, `2026-12-20`) → succeeds.
- Pickup on `TODAY == borrowDate + 3` or later (e.g., loan #3, `2026-12-18`) → `409`.
- Pickup before `borrowDate` (e.g., loan #2, `2026-12-24`) → `409`.
- Pickup on `BORROWED`, `RETURNED`, `CANCELLED` loan → `409`.
- Pickup on non-existent loan ID → `404`.

---

## 4. Feature 4.2 – Loan Renewal with Overdue Fine & MySQL History

### 4.1. New Database Table: `renewal_logs`
Created automatically by JPA entity `RenewalLog`:
- `id` (`BIGINT`, PK, auto-increment)
- `loan_id` (`BIGINT`, not null, FK/indexed to `loans.id`)
- `old_due_date` (`DATE`, not null)
- `new_due_date` (`DATE`, not null)
- `extra_days` (`INT`, not null)
- `fine` (`INT`, not null)
- `renewed_at` (`DATE`, not null — records `TODAY`)

### 4.2. `POST /api/loans/{id}/renew`
Request body: JSON `{ "extraDays": <int 1..7> }`.
Validation order & rules:
1. `extraDays` must be present as a JSON integer (`isIntegralNumber() && canConvertToInt()`) in `[1, 7]`. Missing body, missing field, `null`, float (`2.5`), string (`"3"`, `"abc"`), boolean, `< 1`, or `> 7` → `400`.
2. Loan must exist → else `404`.
3. Loan status must be `BORROWED` → else `409` (`RESERVED`, `RETURNED`, `CANCELLED`).
4. Overdue days `overdueDays = max(TODAY - oldDueDate, 0)`:
   - If `overdueDays > 5` (i.e., `>= 6`) → `409`.
   - If `1 <= overdueDays <= 5`: renewal is allowed with late fine.
5. Renewal count limit: `loan.renewalCount < 2`; if `>= 2` (3rd renewal attempt) → `409`.
6. Member renewal day quota:
   - `usedDays = sum(renewedDays)` across **all `BORROWED` loans** of `loan.member.id` (`RETURNED` and `CANCELLED` loans are excluded).
   - If `usedDays + extraDays > 10` → `409` (exact `10` is allowed!).
7. Calculations on success (`@Transactional`):
   - `fine = calculateLateFine(book.dailyFine, book.price, overdueDays)` (`0` when not overdue).
   - `newDueDate = (overdueDays > 0 ? TODAY : oldDueDate).plusDays(extraDays)`.
   - Save `oldDueDate` **before** updating `loan.dueDate`.
   - Update loan: `dueDate = newDueDate`, `renewalCount += 1`, `renewedDays += extraDays`, `renewalFine += fine`.
   - Insert `RenewalLog(loanId, oldDueDate, newDueDate, extraDays, fine, TODAY)`.
   - Return `200 OK`:
     ```json
     {
       "loan": { ... },
       "fine": 15000,
       "history": [ ... ]
     }
     ```
     where `history` is ordered by `id ASC`.

### 4.3. `GET /api/loans/{id}`
Returns loan details and persisted renewal history for UI display / reload:
- Loan not found → `404`.
- Returns `200 OK`: `{ "loan": <Loan>, "history": [<RenewalLog>, ...] }`.

### 4.4. Frontend (4.2)
- Action button **"Gia hạn"** on `BORROWED` rows (inline form or modal to choose `extraDays` from `1..7`).
- Action button **"Lịch sử"** on loan rows to inspect persisted renewal history fetched from `GET /api/loans/{id}` (persists after page reload `F5`).

### 4.5. Edge Cases (4.2)
- `extraDays` = `2.5`, `"3"`, `"abc"`, `0`, `-2`, `8`, `null`, missing body `{}` → `400`.
- Non-existent loan ID → `404`.
- Renewing `RESERVED`, `RETURNED`, `CANCELLED` loan → `409`.
- Renewing loan overdue by 0 days (e.g., #5 due `12-24`, `extraDays=3` → new due `12-27`, `fine=0`; or #20 due `12-22`, `extraDays=2` → new due `12-24`, `fine=0`).
- Renewing loan overdue by 1–3 days (e.g., #6 due `12-19`, 3 days overdue, daily fine `5000`, `extraDays=7` → `fine=15000`, new due `12-29`).
- Renewing loan overdue by 4–5 days (rate doubles from day 4: e.g., 4 days overdue = `3*daily + 1*2*daily`; 5 days overdue = `3*daily + 2*2*daily`, capped at `book.price`).
- Renewing loan overdue by 6+ days (e.g., #7 overdue 7 days, #8 overdue 22 days) → `409`.
- 2nd renewal on same loan succeeds (`renewalCount` `1 -> 2`); 3rd renewal (`renewalCount == 2`, e.g., #9) → `409`.
- Member quota boundary: member 3 has #9 (`BORROWED`, `renewedDays=7`) and #17 (`RETURNED`, `renewedDays=7`, excluded). On #10: `extraDays=3` gives `7+3=10` → succeeds; `extraDays=4` gives `7+4=11` → `409`.
- `oldDueDate` in `renewal_logs` equals the due date **before** renewal, not `newDueDate`.

---

## 5. Feature 4.3 – Book Return, Reward Points, Minor Damage Decision & Member Report

### 5.1. `POST /api/loans/{id}/return`
Request body (optional): `{ "condition": "GOOD" | "MINOR_DAMAGE" }`.
- If body is omitted or `condition` is omitted / `null`, default `condition = "GOOD"`.
- If `condition` is not a string or not `"GOOD"` or `"MINOR_DAMAGE"` (case-sensitive or blank string `""`) → `400`.
- Loan not found → `404`.
- Loan status is not `BORROWED` → `409`.
- Late days & late fine:
  - `lateDays = max(DAYS.between(loan.dueDate, TODAY), 0)`.
  - `lateFine = calculateLateFine(book.dailyFine, book.price, lateDays)`.
- Condition rules (`GOOD`):
  - `damageFee = 0`.
  - Raw points delta:
    - `lateDays == 0`: `+10`
    - `1 <= lateDays <= 3`: `0`
    - `lateDays >= 4`: `-10`
- Condition rules (`MINOR_DAMAGE`): see Section 5.2 below.
- Member points clamping (integer, never negative):
  ```text
  oldPoints = member.points
  newPoints = max(0, oldPoints + rawPointsDelta)
  pointsChange = newPoints - oldPoints
  ```
- Updates (`@Transactional`):
  - `loan.status = RETURNED`
  - `loan.returnedDate = TODAY`
  - `loan.returnCondition = condition`
  - `loan.lateFine = lateFine`
  - `loan.damageFee = damageFee`
  - `loan.pointsChange = pointsChange`
  - `member.points = newPoints`
- Response `200 OK`: `{ "loan": <Loan> }` (includes `status`, `lateFine`, `damageFee`, `pointsChange`, `returnCondition`, `returnedDate`, and updated `member.points`).
- Post-return protection: subsequent pickup or renewal on a `RETURNED` loan returns `409`.

### 5.2. Business Rule Decision – Returning a Book with `MINOR_DAMAGE` (Quy tắc tự quyết)

- **Câu hỏi nghiệp vụ (Open Question):**
  Khi thành viên trả sách có tình trạng hỏng nhẹ (`condition = "MINOR_DAMAGE"`), hệ thống có thu phí hư hỏng (`damageFee`) hay không, thu bao nhiêu, và việc làm hỏng nhẹ sách có ảnh hưởng tới điểm thưởng (`pointsChange`, `members.points`) như thế nào?
- **Quyết định (Decision):**
  1. **Phí hỏng nhẹ (`damageFee`):** Thu **20% giá sách**, tính theo số nguyên VND làm tròn xuống:
     ```text
     damageFee = (book.price * 20) / 100
     ```
     Giá trị này được lưu vào cột `loans.damage_fee`. Phí hỏng nhẹ **không cộng** vào tổng phạt trong báo cáo theo thành viên (báo cáo chỉ cộng `renewalFine + lateFine` theo đúng quy định của đề).
  2. **Ảnh hưởng điểm thưởng (`pointsChange`):**
     - Thành viên **không được cộng `+10` điểm thưởng** kể cả khi trả đúng/trước hạn.
     - Bị **trừ phạt thêm `5` điểm** do làm hỏng sách:
       - Nếu `lateDays == 0` (đúng/trước hạn): mức thay đổi gốc = `-5`.
       - Nếu `1 <= lateDays <= 3`: mức thay đổi gốc = `-5`.
       - Nếu `lateDays >= 4`: mức thay đổi gốc = `-15` (`-10` do trễ từ 4 ngày + `-5` do hỏng nhẹ).
     - Điểm thành viên vẫn tuân thủ quy tắc không âm: `newPoints = max(0, oldPoints + rawDelta)`, và `pointsChange = newPoints - oldPoints`.
  3. **Phạt trễ (`lateFine`):** Vẫn tính bình thường theo công thức phạt trễ chung (tối đa bằng giá sách), độc lập với `damageFee`.
- **Lý do (Rationale):**
  - Mức phí 20% giá sách phản ánh chi phí phục hồi/đóng lại bìa hợp lý trong nghiệp vụ thư viện thực tế, tự động tỉ lệ theo giá trị từng cuốn sách (không hard-code số tiền cố định) và tận dụng đúng cột `damage_fee` đã thiết kế sẵn trong bảng `loans`.
  - Việc không thưởng điểm và trừ thêm 5 điểm tạo tính răn đe nhất quán với hệ thống điểm thưởng, đồng thời bảo toàn bất biến `points >= 0` của hệ thống.
- **Ca kiểm chứng (Verification Test Cases on `init.sql`):**
  - **Ca 1 (Trả đúng hạn + `MINOR_DAMAGE`):** Phiếu `#5` (`BORROWED`, sách `#2` giá `86.000`, thành viên `#1` đang có `40` điểm, `dueDate = 2026-12-24`, `TODAY = 2026-12-22` → trễ `0` ngày).
    - Gọi `POST /api/loans/5/return` với `{"condition":"MINOR_DAMAGE"}`.
    - Kỳ vọng: `200 OK`, `status = "RETURNED"`, `returnCondition = "MINOR_DAMAGE"`, `returnedDate = "2026-12-22"`, `lateFine = 0`, `damageFee = 17200` (`86000 * 20 / 100`), `pointsChange = -5`, thành viên `#1` còn `35` điểm.
  - **Ca 2 (Trễ ≥ 4 ngày + `MINOR_DAMAGE` + điểm chạm trần 0):** Phiếu `#7` (`BORROWED`, sách `#6` giá `45.000`, `dailyFine = 3.000`, thành viên `#5` đang có `8` điểm, `dueDate = 2026-12-15`, trễ `7` ngày).
    - Gọi `POST /api/loans/7/return` với `{"condition":"MINOR_DAMAGE"}`.
    - Kỳ vọng: `lateFine = 3*3000 + 4*6000 = 33000`, `damageFee = 9000` (`45000 * 20 / 100`), raw delta `-15` nhưng thành viên `#5` chỉ có `8` điểm → điểm về `0`, `pointsChange = -8`.

### 5.3. `GET /api/reports/members?from=YYYY-MM-DD&to=YYYY-MM-DD`
- Validation:
  - Both `from` and `to` are required, strictly matching `YYYY-MM-DD` and representing valid calendar dates (`2026-02-30` → `400`).
  - `from.isAfter(to)` → `400`.
- Filtering & Aggregation:
  - Include only loans with `status == RETURNED` and `returnedDate != null` and `!returnedDate.isBefore(from) && !returnedDate.isAfter(to)` (inclusive on both ends).
  - Group by `member.id`; include only members with `returnedCount >= 1` in the date range.
  - For each member row:
    - `memberId`: Long
    - `memberName`: String (`member.fullName`)
    - `returnedCount`: count of returned loans in range
    - `lateCount`: count of those loans where `returnedDate.isAfter(dueDate)`
    - `totalFine`: sum of `renewalFine + lateFine` of those loans (**exclude `damageFee`**)
  - Sort ascending by `memberId`. No ranking column.
- Response `200 OK`:
  ```json
  {
    "from": "2026-12-01",
    "to": "2026-12-21",
    "rows": [
      {
        "memberId": 1,
        "memberName": "Nguyen Thu Trang",
        "returnedCount": 1,
        "lateCount": 0,
        "totalFine": 0
      }
    ]
  }
  ```

### 5.4. Frontend (4.3)
- Action button **"Trả sách"** on `BORROWED` rows with condition selector (`GOOD` / `MINOR_DAMAGE`).
- Display `damageFee` and `pointsChange` cleanly where relevant (loan table & banner feedback), and refresh member points dropdown/list automatically.
- Add **"Báo cáo theo thành viên"** card with `from` and `to` date inputs, button to generate report, and report table (`Mã TV`, `Thành viên`, `Số phiếu đã trả`, `Số phiếu trả trễ`, `Tổng phạt`).

### 5.5. Edge Cases (4.3)
- Return with empty body `{}` or no body → defaults to `GOOD`.
- Return with `condition: "LOST"`, `""`, `123` → `400`.
- Return on `RESERVED`, `RETURNED`, `CANCELLED` → `409`; non-existent ID → `404`.
- Return exact on `dueDate` (`#20`, `2026-12-22`) → `lateDays = 0`, `lateFine = 0`, `+10` points.
- Return 1–3 days late (`#6`, 3 days late) → `lateFine = 15000`, `pointsChange = 0`.
- Return ≥ 4 days late with low member points (`#7`, member 5 has 8 points) → `points` becomes `0`, `pointsChange = -8`.
- Return with raw fine exceeding book price (`#8`, 22 days late: raw `123000` > price `79000`) → `lateFine = 79000`.
- Report missing `from` or `to`, invalid date (`2026-02-30`, `2026-13-01`, `abc`), `from > to` → `400`.
- Report with `from == to` includes loans returned on that exact day.
- Report with no returned loans in range returns `200 OK` with `"rows": []`.
- Report `from=2026-12-01&to=2026-12-21` on `init.sql`: member 3 has `returnedCount=1, lateCount=1, totalFine=56000` (`16000 + 40000`); member 1 has `1, 0, 0` (#16 only, #13 returned `11-30` excluded); member 2 has `1, 1, 70000` (#15); member 4 has `1, 1, 10000` (#14).
