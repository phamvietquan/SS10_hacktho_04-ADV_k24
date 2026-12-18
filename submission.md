# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 04
- **Họ và tên:** Phạm Viết Quân
- **Lớp:** CNTT1
- **Link repository GitHub:** https://github.com/phamvietquan/SS10_hacktho_04-ADV_k24
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17.0.12 (Gradle toolchain; máy cài song song JDK 21.0.10), Node.js v22.19.0 (npm 10.9.3)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp trả sách bị hỏng nhẹ (mục 4.3):

```text
- Quy ước dự án cho agent: docs/project-rules.md
- Tài liệu đặc tả (trường hợp biên, phạm vi không làm, quy tắc tự quyết): docs/spec.md
- Kế hoạch chia việc từng bước và cách kiểm chứng: docs/plan.md
- Quy tắc tự quyết cho trường hợp trả sách bị hỏng nhẹ (MINOR_DAMAGE, mục 4.3):
  Tệp docs/spec.md, mục "5.2. Business Rule Decision – Returning a Book with MINOR_DAMAGE (Quy tắc tự quyết)"
  (Tóm tắt: thu phí hỏng nhẹ damageFee = 20% giá sách chia nguyên VND, không cộng vào tổng phạt báo cáo; không được thưởng +10 điểm dù đúng hạn và bị trừ thêm 5 điểm — đúng hạn/trễ 1–3 ngày: -5 điểm, trễ >= 4 ngày: -15 điểm, điểm thành viên không xuống dưới 0).
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tìm sách, lọc theo thành viên, nhận sách)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tìm `harry`, tìm có khoảng trắng ở đầu, lọc thành viên kết hợp trạng thái, `memberId` sai, nhận sách chưa tới ngày, nhận sách hết hạn giữ, phiếu không tồn tại).

```shell
(Lệnh hoặc thao tác đã chạy)
```

```text
(Kết quả)
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: gia hạn phiếu chưa quá hạn, phiếu quá hạn 1–3 ngày, quá hạn 4–5 ngày, quá hạn trên 5 ngày, vượt hạn mức 10 ngày của thành viên, gia hạn lần 3, `extraDays` sai, xem lịch sử.

```shell
(Lệnh hoặc thao tác đã chạy)
```

```text
(Kết quả)
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả sách và báo cáo)

Ghi các ca: trả đúng hạn (cộng điểm), trả trễ 1–3 ngày, trả trễ từ 4 ngày, phạt chạm trần giá sách, điểm về 0, `condition` sai, trả phiếu chưa nhận sách, trả sách hỏng nhẹ (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
(Lệnh hoặc thao tác đã chạy)
```

```text
(Kết quả)
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `booknest-library/backend/src/main/java/com/booknest/service/LoanService.java` — hàm `renewLoan` (dòng 282–292 trong `sample-agent.diff`): sau `Loan loan = findLoan(loanId);` **không kiểm tra trạng thái `loan.getStatus() != LoanStatus.BORROWED`**. | Phiếu ở trạng thái `RESERVED`, `RETURNED` hoặc `CANCELLED` vẫn gia hạn được thay vì trả `409 Conflict`. **Ví dụ dữ liệu mẫu (`init.sql`, `TODAY = 2026-12-22`):** gọi `POST /api/loans/1/renew` với `{"extraDays":3}` cho phiếu `#1` (`status = RESERVED`, `dueDate = 2027-01-05`) hoặc phiếu `#12` (`status = CANCELLED`, `dueDate = 2026-12-29`) đều trả `200 OK`, cập nhật `dueDate` và ghi thêm dòng vào `renewal_logs`, vi phạm quy tắc mục 4.2 (chỉ gia hạn được phiếu `BORROWED`). | Ngay sau `Loan loan = findLoan(loanId);`, thêm kiểm tra trạng thái:<br>`if (loan.getStatus() != LoanStatus.BORROWED) { throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be renewed"); }` |
| 2 | `LoanService.java` — hàm `renewLoan` (dòng 299 trong `sample-agent.diff`):<br>`if (usedDays + extraDays >= MEMBER_RENEWAL_DAY_QUOTA)` | Chặn nhầm `409 Conflict` khi tổng số ngày gia hạn của thành viên trên các phiếu `BORROWED` **bằng đúng 10 ngày** (quy tắc mục 4.2 là *không vượt quá 10 ngày*, tức `<= 10` hợp lệ, chỉ `> 10` mới lỗi `409`). **Ví dụ dữ liệu mẫu:** thành viên `#3` (`Pham Bao Ngoc`) có phiếu `#9` (`BORROWED`, `renewedDays = 7`) và phiếu `#10` (`BORROWED`, `renewedDays = 0`). Gọi `POST /api/loans/10/renew` với `{"extraDays":3}` cho tổng `7 + 3 = 10` ngày (đề nêu rõ phiếu `#10` thêm được tối đa 3 ngày), nhưng điều kiện `10 >= 10` lại trả `409`. | Đổi toán tử `>=` thành `>`:<br>`if (usedDays + extraDays > MEMBER_RENEWAL_DAY_QUOTA)` |
| 3 | `LoanService.java` — hàm `renewLoan` (dòng 306 và 314 trong `sample-agent.diff`):<br>Dòng 306 gọi `loan.setDueDate(newDueDate);`, sau đó dòng 314 lại gọi `log.setOldDueDate(loan.getDueDate());`. | Mọi bản ghi lịch sử trong bảng `renewal_logs` (và danh sách `history` trả về) đều bị ghi sai `old_due_date` bằng chính `new_due_date`, làm mất hạn trả cũ trước khi gia hạn. **Ví dụ dữ liệu mẫu:** gia hạn phiếu `#5` (`dueDate` cũ `2026-12-24`) với `{"extraDays":3}` thành hạn mới `2026-12-27`, bản ghi trong `renewal_logs` bị lưu `oldDueDate = "2026-12-27"`, `newDueDate = "2026-12-27"` thay vì `oldDueDate = "2026-12-24"`. | Truyền biến `oldDueDate` đã lưu ở dòng 288 trước khi cập nhật `loan`:<br>`log.setOldDueDate(oldDueDate);` |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
=== git log --oneline ===
b288a36 feat(4.3): implement book return, reward points, minor damage rule, and member report
5095dd0 feat(4.2): implement loan renewal with late fine and MySQL history
a078b35 feat(4.1): fix book search, add member filter and loan pickup
1392c1d docs: add project rules, specification, and implementation plan
2106247 chore: initial untouched starter-kit

=== git diff --stat 2106247 HEAD ===
 .../com/booknest/controller/LoanController.java    |  49 +++-
 .../com/booknest/controller/ReportController.java  |  25 ++
 .../java/com/booknest/dto/MemberReportRow.java     |   8 +
 .../booknest/exception/GlobalExceptionHandler.java |   7 +
 .../main/java/com/booknest/model/RenewalLog.java   |  51 ++++
 .../com/booknest/repository/LoanRepository.java    |   5 +
 .../booknest/repository/RenewalLogRepository.java  |   9 +
 .../java/com/booknest/service/LoanService.java     | 230 ++++++++++++++++-
 .../booknest/controller/LoanControllerTest.java    |  48 ++++
 .../com/booknest/service/LoanServiceTest.java      | 276 ++++++++++++++++++++
 booknest-library/frontend/src/App.jsx              | 286 ++++++++++++++++++++-
 booknest-library/frontend/src/api/loansApi.js      |  42 ++-
 booknest-library/frontend/src/styles.css           |   8 +
 docs/plan.md                                       |  82 ++++++
 docs/project-rules.md                              |  70 +++++
 docs/spec.md                                       | 259 +++++++++++++++++++
 16 files changed, 1445 insertions(+), 10 deletions(-)

=== git status ===
On branch main
nothing to commit, working tree clean

=== npm run build (trong booknest-library/frontend/) ===
> booknest-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.42 kB │ gzip:  0.28 kB
dist/assets/index-DIwaWJdQ.css    1.37 kB │ gzip:  0.61 kB
dist/assets/index-CDXR4dRj.js   152.89 kB │ gzip: 48.90 kB
✓ built in 412ms

Nhận xét phạm vi sửa: Tất cả thay đổi đều nằm gọn trong phạm vi yêu cầu 4.1–4.3 (backend, frontend, unit tests) và tài liệu AI-Driven (`docs/`, `submission.md`). Không có tệp nào bị sửa ngoài phạm vi; `sample-agent.diff`, `database/init.sql`, `.env.example` giữ nguyên tuyệt đối, và `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` không được đưa vào Git.
```
