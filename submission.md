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
# Nạp lại dữ liệu mẫu gốc (init.sql) và kiểm tra sức khỏe hệ thống
curl.exe -s http://localhost:8080/api/health

# 1. Tìm không phân biệt chữ hoa/thường: "harry"
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans?keyword=harry"

# 2. Tìm có khoảng trắng hai đầu: "  Clean Code  "
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans?keyword=%20%20Clean%20Code%20%20"

# 3. Từ khóa chỉ có khoảng trắng: "   " (coi như không tìm -> đủ 20 phiếu)
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans?keyword=%20%20%20"

# 4. Kết hợp status + memberId + keyword
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans?status=RESERVED&memberId=1&keyword=harry"

# 5. Ca lỗi lọc thành viên: memberId sai (0, abc -> 400), không tồn tại (999 -> 404)
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans?memberId=0"
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans?memberId=abc"
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans?memberId=999"

# 6. Nhận sách hợp lệ (ngày 1 của hạn giữ #1: 2026-12-22; ngày 3 của hạn giữ #4: 2026-12-20)
curl.exe -s -w " HTTP %{http_code}\n" -X POST "http://localhost:8080/api/loans/1/pickup"
curl.exe -s -w " HTTP %{http_code}\n" -X POST "http://localhost:8080/api/loans/4/pickup"

# 7. Ca lỗi nhận sách: chưa tới ngày (#2: 12-24 -> 409), hết hạn giữ (#3: 12-18 -> 409), sai trạng thái (#5 BORROWED -> 409), không tồn tại (#999 -> 404)
curl.exe -s -w " HTTP %{http_code}\n" -X POST "http://localhost:8080/api/loans/2/pickup"
curl.exe -s -w " HTTP %{http_code}\n" -X POST "http://localhost:8080/api/loans/3/pickup"
curl.exe -s -w " HTTP %{http_code}\n" -X POST "http://localhost:8080/api/loans/5/pickup"
curl.exe -s -w " HTTP %{http_code}\n" -X POST "http://localhost:8080/api/loans/999/pickup"
```

```text
Health: {"today":"2026-12-22","ok":true} HTTP 200

1. keyword=harry -> HTTP 200, trả 6 phiếu: #1, #6, #10, #13, #14, #20 (Harry Potter and the Chamber of Secrets / Prisoner of Azkaban).
2. keyword=%20%20Clean%20Code%20%20 -> HTTP 200, trả 3 phiếu: #2, #9, #15 (Clean Code).
3. keyword=%20%20%20 -> HTTP 200, trả đủ 20 phiếu (ID 1..20).
4. status=RESERVED&memberId=1&keyword=harry -> HTTP 200:
   {"loans":[{"id":1,"book":{"id":3,"title":"Harry Potter and the Chamber of Secrets",...},"member":{"id":1,"fullName":"Nguyen Thu Trang","points":40},"borrowDate":"2026-12-22","dueDate":"2027-01-05","status":"RESERVED",...}]}
5. memberId=0   -> {"error":"memberId must be a positive integer"} HTTP 400
   memberId=abc -> {"error":"memberId must be a positive integer"} HTTP 400
   memberId=999 -> {"error":"Member not found"} HTTP 404
6. POST /api/loans/1/pickup -> HTTP 200:
   {"loan":{"id":1,...,"borrowDate":"2026-12-22","dueDate":"2027-01-05","status":"BORROWED",...}}
   POST /api/loans/4/pickup -> HTTP 200:
   {"loan":{"id":4,...,"borrowDate":"2026-12-20","dueDate":"2027-01-03","status":"BORROWED",...}}
7. POST /api/loans/2/pickup   -> {"error":"Loan can only be picked up from borrowDate to borrowDate + 2 days"} HTTP 409
   POST /api/loans/3/pickup   -> {"error":"Loan can only be picked up from borrowDate to borrowDate + 2 days"} HTTP 409
   POST /api/loans/5/pickup   -> {"error":"Only RESERVED loans can be picked up"} HTTP 409
   POST /api/loans/999/pickup -> {"error":"Loan not found"} HTTP 404

Kiểm tra giao diện React (http://localhost:5173): lọc tên sách "harry" (6 phiếu), chọn thành viên "#1 - Nguyen Thu Trang" (5 phiếu), bấm "Nhận sách" trên phiếu #1 chuyển sang "Đang mượn" kèm banner xanh, không có lỗi đỏ trên Console.
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: gia hạn phiếu chưa quá hạn, phiếu quá hạn 1–3 ngày, quá hạn 4–5 ngày, quá hạn trên 5 ngày, vượt hạn mức 10 ngày của thành viên, gia hạn lần 3, `extraDays` sai, xem lịch sử.

```shell
# 1. Gia hạn phiếu chưa quá hạn (#5, hạn 2026-12-24, +3 ngày -> hạn 2026-12-27, phạt 0)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":3}' "http://localhost:8080/api/loans/5/renew"

# 2. Gia hạn lần 2 trên cùng phiếu (#5, +2 ngày -> hạn 2026-12-29, renewalCount=2) & chặn lần 3 (-> 409)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":2}' "http://localhost:8080/api/loans/5/renew"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":1}' "http://localhost:8080/api/loans/5/renew"

# 3. Gia hạn phiếu quá hạn 1–3 ngày (#6, hạn 2026-12-19, quá hạn 3 ngày, dailyFine 5000, +7 ngày -> hạn 2026-12-29, phạt 15000)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":7}' "http://localhost:8080/api/loans/6/renew"

# 4. Quá hạn 4–5 ngày (init.sql không có phiếu quá hạn 4–5 ngày tại TODAY=2026-12-22; kiểm chứng tự động bằng JUnit với dueDate=2026-12-18, 4 ngày quá hạn -> phạt 3*5000 + 1*10000 = 25000)
.\gradlew.bat test --tests com.booknest.service.LoanServiceTest.renewLoan_overdue4To5DaysAndExact10DayQuotaAndHistoryOldDueDate

# 5. Quá hạn trên 5 ngày (#7, quá hạn 7 ngày -> 409)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":3}' "http://localhost:8080/api/loans/7/renew"

# 6. Hạn mức 10 ngày của thành viên #3 (phiếu #9 BORROWED đã gia hạn 7 ngày; #17 RETURNED không tính): #10 thêm 4 ngày (-> 409), thêm 3 ngày (= 10 -> 200)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":4}' "http://localhost:8080/api/loans/10/renew"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":3}' "http://localhost:8080/api/loans/10/renew"

# 7. Gia hạn lần 3 (#9 đã gia hạn 2 lần -> 409), sai trạng thái (#2 RESERVED -> 409), không tồn tại (#999 -> 404)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":1}' "http://localhost:8080/api/loans/9/renew"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":3}' "http://localhost:8080/api/loans/2/renew"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":3}' "http://localhost:8080/api/loans/999/renew"

# 8. extraDays sai (2.5, "3", 8 -> 400)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":2.5}' "http://localhost:8080/api/loans/11/renew"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":\"3\"}' "http://localhost:8080/api/loans/11/renew"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":8}' "http://localhost:8080/api/loans/11/renew"

# 9. Xem lịch sử qua API và kiểm tra trực tiếp bảng renewal_logs trong MySQL
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/loans/5"
mysql -u root -p -D booknest_db -e "SELECT * FROM renewal_logs ORDER BY id;"
```

```text
1. Renew #5 (+3d) -> HTTP 200:
   {"loan":{"id":5,...,"dueDate":"2026-12-27","renewalCount":1,"renewedDays":3,"renewalFine":0,...},"fine":0,"history":[{"id":1,"loanId":5,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"renewedAt":"2026-12-22"}]}
2. Renew #5 lần 2 (+2d) -> HTTP 200:
   dueDate="2026-12-29", renewalCount=2, renewedDays=5, fine=0, history có 2 bản ghi (12-24->12-27 và 12-27->12-29).
   Renew #5 lần 3 (+1d) -> {"error":"Maximum renewal count (2) reached for this loan"} HTTP 409
3. Renew #6 (quá hạn 3 ngày, +7d) -> HTTP 200:
   {"loan":{"id":6,...,"dueDate":"2026-12-29","renewalCount":1,"renewedDays":7,"renewalFine":15000,...},"fine":15000,"history":[{"id":3,"loanId":6,"oldDueDate":"2026-12-19","newDueDate":"2026-12-29","extraDays":7,"fine":15000,"renewedAt":"2026-12-22"}]}
4. JUnit quá hạn 4–5 ngày (dueDate=2026-12-18, dailyFine=5000, +3d) -> BUILD SUCCESSFUL (fine=25000, newDueDate=2026-12-25, oldDueDate=2026-12-18).
5. Renew #7 (quá hạn 7 ngày) -> {"error":"Loan is more than 5 days overdue and cannot be renewed"} HTTP 409
6. Renew #10 (+4d -> tổng 11) -> {"error":"Member renewal quota (10 days across BORROWED loans) exceeded"} HTTP 409
   Renew #10 (+3d -> tổng 10) -> HTTP 200: dueDate="2026-12-29", renewalCount=1, renewedDays=3, fine=0.
7. Renew #9 (lần 3)  -> {"error":"Maximum renewal count (2) reached for this loan"} HTTP 409
   Renew #2 (RESERVED) -> {"error":"Only BORROWED loans can be renewed"} HTTP 409
   Renew #999          -> {"error":"Loan not found"} HTTP 404
8. extraDays=2.5 / "3" / 8 -> đều trả {"error":"extraDays must be a whole number from 1 to 7"} HTTP 400
9. Bảng renewal_logs trong MySQL:
   id  extra_days  fine   loan_id  new_due_date  old_due_date  renewed_at
   1   3           0      5        2026-12-27    2026-12-24    2026-12-22
   2   2           0      5        2026-12-29    2026-12-27    2026-12-22
   3   7           15000  6        2026-12-29    2026-12-19    2026-12-22
   4   3           0      10       2026-12-29    2026-12-26    2026-12-22

Kiểm tra giao diện React + F5 reload: gia hạn phiếu #10 (+3 ngày), F5 tải lại trang, bấm "Lịch sử" trên phiếu #10 vẫn hiển thị đầy đủ bản ghi 2026-12-26 -> 2026-12-29 (lưu trong MySQL).
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả sách và báo cáo)

Ghi các ca: trả đúng hạn (cộng điểm), trả trễ 1–3 ngày, trả trễ từ 4 ngày, phạt chạm trần giá sách, điểm về 0, `condition` sai, trả phiếu chưa nhận sách, trả sách hỏng nhẹ (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# (Đã dừng Backend -> nạp lại init.sql gốc -> bật lại Backend để kiểm chứng 4.3 trên dữ liệu sạch)

# 1. Báo cáo trên dữ liệu init.sql gốc (from=2026-12-01, to=2026-12-21) & các ca sai tham số (-> 400)
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-01&to=2026-12-21"
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-02-30&to=2026-12-21"
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-22&to=2026-12-01"
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-01"

# 2. Trả trễ >= 4 ngày + điểm chạm 0 (#7, trễ 7 ngày, TV #5 có 8 điểm -> về 0, pointsChange=-8, lateFine=33000)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"condition\":\"GOOD\"}' "http://localhost:8080/api/loans/7/return"

# 3. Trả đúng hạn (#20, hạn 2026-12-22, mặc định GOOD -> lateFine=0, pointsChange=+10, TV #5 từ 0 -> 10 điểm)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{}' "http://localhost:8080/api/loans/20/return"

# 4. Trả trễ 1–3 ngày (#6, trễ 3 ngày, dailyFine 5000 -> lateFine=15000, pointsChange=0, TV #2 giữ 15 điểm)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"condition\":\"GOOD\"}' "http://localhost:8080/api/loans/6/return"

# 5. Phạt chạm trần giá sách (#8, trễ 22 ngày: tính ra 123000 > giá sách 79000 -> lateFine=79000, pointsChange=-10)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"condition\":\"GOOD\"}' "http://localhost:8080/api/loans/8/return"

# 6. Trả sách hỏng nhẹ MINOR_DAMAGE theo quyết định ở docs/spec.md (#5, đúng hạn, giá sách 86000 -> damageFee=17200, lateFine=0, pointsChange=-5, TV #1 từ 40 -> 35)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"condition\":\"MINOR_DAMAGE\"}' "http://localhost:8080/api/loans/5/return"

# 7. Kiểm tra báo cáo ngày 2026-12-22 chứng minh damageFee (17200) KHÔNG cộng vào totalFine
curl.exe -s -w " HTTP %{http_code}\n" "http://localhost:8080/api/reports/members?from=2026-12-22&to=2026-12-22"

# 8. Ca lỗi: condition sai (-> 400), trả phiếu RESERVED (#1 -> 409), không tồn tại (#999 -> 404), gia hạn/nhận sách sau RETURNED (#5 -> 409)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"condition\":\"BROKEN\"}' "http://localhost:8080/api/loans/10/return"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{}' "http://localhost:8080/api/loans/1/return"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{}' "http://localhost:8080/api/loans/999/return"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"extraDays\":2}' "http://localhost:8080/api/loans/5/renew"
curl.exe -s -w " HTTP %{http_code}\n" -X POST "http://localhost:8080/api/loans/5/pickup"

# 9. Kiểm tra chức năng có sẵn vẫn chạy đúng (chặn TV #3 đủ 3 phiếu -> 409; tạo mới cho TV #2 -> 201)
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"memberId\":3,\"bookId\":1,\"borrowDate\":\"2026-12-23\"}' "http://localhost:8080/api/loans"
curl.exe -s -w " HTTP %{http_code}\n" -X POST -H "Content-Type: application/json" -d '{\"memberId\":2,\"bookId\":1,\"borrowDate\":\"2026-12-23\"}' "http://localhost:8080/api/loans"
```

```text
1. Report 2026-12-01..2026-12-21 -> HTTP 200:
   {"to":"2026-12-21","from":"2026-12-01","rows":[
     {"memberId":1,"memberName":"Nguyen Thu Trang","returnedCount":1,"lateCount":0,"totalFine":0},
     {"memberId":2,"memberName":"Le Minh Khoa","returnedCount":1,"lateCount":1,"totalFine":70000},
     {"memberId":3,"memberName":"Pham Bao Ngoc","returnedCount":1,"lateCount":1,"totalFine":56000},
     {"memberId":4,"memberName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":10000}
   ]}
   Report 2026-02-30  -> {"error":"from is not a valid calendar date"} HTTP 400
   Report from > to   -> {"error":"from date must not be after to date"} HTTP 400
   Report thiếu to    -> {"error":"to must be a valid YYYY-MM-DD date"} HTTP 400
2. Return #7 GOOD -> HTTP 200: status="RETURNED", lateFine=33000, damageFee=0, pointsChange=-8, member.points=0, returnedDate="2026-12-22".
3. Return #20 {}  -> HTTP 200: status="RETURNED", returnCondition="GOOD", lateFine=0, pointsChange=10, member.points=10, returnedDate="2026-12-22".
4. Return #6 GOOD -> HTTP 200: status="RETURNED", lateFine=15000, pointsChange=0, member.points=15, returnedDate="2026-12-22".
5. Return #8 GOOD -> HTTP 200: status="RETURNED", lateFine=79000 (trần giá sách), pointsChange=-10, member.points=15, returnedDate="2026-12-22".
6. Return #5 MINOR_DAMAGE -> HTTP 200: status="RETURNED", returnCondition="MINOR_DAMAGE", lateFine=0, damageFee=17200, pointsChange=-5, member.points=35, returnedDate="2026-12-22".
7. Report 2026-12-22..2026-12-22 -> HTTP 200:
   {"to":"2026-12-22","from":"2026-12-22","rows":[
     {"memberId":1,"memberName":"Nguyen Thu Trang","returnedCount":1,"lateCount":0,"totalFine":0},
     {"memberId":2,"memberName":"Le Minh Khoa","returnedCount":1,"lateCount":1,"totalFine":15000},
     {"memberId":4,"memberName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":79000},
     {"memberId":5,"memberName":"Vo Thanh Tam","returnedCount":2,"lateCount":1,"totalFine":33000}
   ]}
8. condition="BROKEN" -> {"error":"condition must be GOOD or MINOR_DAMAGE"} HTTP 400
   Return #1 (RESERVED) -> {"error":"Only BORROWED loans can be returned"} HTTP 409
   Return #999          -> {"error":"Loan not found"} HTTP 404
   Renew #5 (RETURNED)  -> {"error":"Only BORROWED loans can be renewed"} HTTP 409
   Pickup #5 (RETURNED) -> {"error":"Only RESERVED loans can be picked up"} HTTP 409
9. Create loan TV #3 -> {"error":"A member holds at most 3 loans (RESERVED or BORROWED)"} HTTP 409
   Create loan TV #2 -> {"loan":{"id":21,...,"status":"RESERVED","dueDate":"2027-01-06",...}} HTTP 201

Kiểm tra giao diện React (http://localhost:5173): bấm "Trả sách" phiếu #11 (GOOD) cập nhật "Đã trả" + "+10 điểm"; bấm "Xem báo cáo" 2026-12-01..2026-12-21 hiển thị đủ 4 dòng (TV #3: 1 phiếu trả, 1 phiếu trễ, 56.000 VND); 0 lỗi đỏ Console.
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
a94af3d docs: add sample-agent diff review and submission report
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
 submission.md                                      |  66 ++++-
 17 files changed, 1501 insertions(+), 20 deletions(-)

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
