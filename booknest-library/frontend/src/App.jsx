import { useEffect, useState } from "react";
import {
  createLoan,
  fetchBooks,
  fetchHealth,
  fetchLoanDetail,
  fetchLoans,
  fetchMemberReport,
  fetchMembers,
  pickUpLoan,
  renewLoan,
  returnLoan,
} from "./api/loansApi";

const INITIAL_FORM = {
  memberId: "1",
  bookId: "1",
  borrowDate: "2026-12-24",
};

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  BORROWED: "Đang mượn",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [books, setBooks] = useState([]);
  const [members, setMembers] = useState([]);
  const [loans, setLoans] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", memberId: "", keyword: "" });
  const [banner, setBanner] = useState(null);
  const [renewTarget, setRenewTarget] = useState(null);
  const [extraDays, setExtraDays] = useState(3);
  const [returnTarget, setReturnTarget] = useState(null);
  const [returnCondition, setReturnCondition] = useState("GOOD");
  const [historyPanel, setHistoryPanel] = useState(null);
  const [reportRange, setReportRange] = useState({ from: "2026-12-01", to: "2026-12-21" });
  const [reportData, setReportData] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, loansData, membersData] = await Promise.all([
        fetchHealth(),
        fetchLoans(nextFilters),
        fetchMembers(),
      ]);
      setToday(healthData.today);
      setLoans(loansData.loans);
      setMembers(membersData.members);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchBooks()
      .then((data) => setBooks(data.books))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createLoan({ ...form, memberId: Number(form.memberId), bookId: Number(form.bookId) });
      setBanner({ type: "ok", text: `Đã tạo phiếu mượn #${data.loan.id}, hạn trả ${data.loan.dueDate}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handlePickup(loanId) {
    try {
      await pickUpLoan(loanId);
      setBanner({ type: "ok", text: `Đã nhận sách cho phiếu #${loanId}` });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleRenewSubmit(event) {
    event.preventDefault();
    if (!renewTarget) return;
    try {
      const data = await renewLoan(renewTarget.id, extraDays);
      setBanner({
        type: "ok",
        text: `Đã gia hạn phiếu #${data.loan.id} đến ${data.loan.dueDate} (phạt lần này: ${money(data.fine)})`,
      });
      setHistoryPanel({ loan: data.loan, history: data.history });
      setRenewTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleViewHistory(loanId) {
    try {
      const data = await fetchLoanDetail(loanId);
      setHistoryPanel(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleReturnSubmit(event) {
    event.preventDefault();
    if (!returnTarget) return;
    try {
      const data = await returnLoan(returnTarget.id, returnCondition);
      const l = data.loan;
      const ptsText = l.pointsChange > 0 ? `+${l.pointsChange}` : `${l.pointsChange}`;
      const damageText = l.damageFee > 0 ? `, phí hỏng nhẹ: ${money(l.damageFee)}` : "";
      setBanner({
        type: "ok",
        text: `Đã trả phiếu #${l.id} (${l.returnCondition}) · Phạt trễ: ${money(l.lateFine)}${damageText} · Điểm: ${ptsText}`,
      });
      setReturnTarget(null);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleFetchReport(event) {
    event.preventDefault();
    try {
      const data = await fetchMemberReport(reportRange.from, reportRange.to);
      setReportData(data);
      setBanner(null);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value };
    setFilters(next);
    refreshList(next);
  }

  return (
    <div>
      <h1>BookNest</h1>
      <div className="meta">Quản lý mượn sách thư viện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo phiếu mượn (đặt giữ sách)</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.memberId} onChange={(e) => setForm({ ...form, memberId: e.target.value })}>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                {member.fullName} ({member.points} điểm)
              </option>
            ))}
          </select>
          <select value={form.bookId} onChange={(e) => setForm({ ...form, bookId: e.target.value })}>
            {books.map((book) => (
              <option key={book.id} value={book.id}>
                {book.title}
              </option>
            ))}
          </select>
          <label>
            Ngày hẹn lấy <input type="date" value={form.borrowDate} onChange={(e) => setForm({ ...form, borrowDate: e.target.value })} />
          </label>
          <button type="submit">Tạo phiếu</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select value={filters.memberId} onChange={(e) => changeFilter("memberId", e.target.value)}>
            <option value="">Tất cả thành viên</option>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                #{member.id} - {member.fullName}
              </option>
            ))}
          </select>
          <input
            placeholder="Tìm theo tên sách"
            value={filters.keyword}
            onChange={(e) => changeFilter("keyword", e.target.value)}
          />
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Sách</th><th>Thành viên</th><th>Ngày mượn</th><th>Hạn trả</th><th>Gia hạn</th><th>Phạt</th><th>Điểm / Tình trạng</th><th>Trạng thái</th><th>Hành động</th>
            </tr>
          </thead>
          <tbody>
            {loans.map((loan) => (
              <tr key={loan.id}>
                <td>{loan.id}</td>
                <td>{loan.book?.title}</td>
                <td>{loan.member?.fullName}</td>
                <td>{loan.borrowDate}</td>
                <td>{loan.dueDate}</td>
                <td>{loan.renewalCount} lần ({loan.renewedDays} ngày)</td>
                <td>
                  {money(loan.renewalFine + loan.lateFine)}
                  {loan.damageFee > 0 && <div className="sub-note">Phí hỏng: {money(loan.damageFee)}</div>}
                </td>
                <td>
                  {loan.status === "RETURNED" ? (
                    <>
                      <span>{loan.pointsChange > 0 ? `+${loan.pointsChange}` : loan.pointsChange} điểm</span>
                      <div className="sub-note">{loan.returnCondition} · {loan.returnedDate}</div>
                    </>
                  ) : (
                    "—"
                  )}
                </td>
                <td>{STATUS_LABELS[loan.status] || loan.status}</td>
                <td className="actions-cell">
                  {loan.status === "RESERVED" && (
                    <button type="button" className="btn-sm" onClick={() => handlePickup(loan.id)}>
                      Nhận sách
                    </button>
                  )}
                  {loan.status === "BORROWED" && (
                    <>
                      <button
                        type="button"
                        className="btn-sm"
                        onClick={() => {
                          setReturnTarget(null);
                          setRenewTarget(loan);
                          setExtraDays(3);
                        }}
                      >
                        Gia hạn
                      </button>
                      <button
                        type="button"
                        className="btn-sm accent"
                        onClick={() => {
                          setRenewTarget(null);
                          setReturnTarget(loan);
                          setReturnCondition("GOOD");
                        }}
                      >
                        Trả sách
                      </button>
                    </>
                  )}
                  <button
                    type="button"
                    className="btn-sm secondary"
                    onClick={() => handleViewHistory(loan.id)}
                  >
                    Lịch sử
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {renewTarget && (
        <div className="card">
          <h3>Gia hạn phiếu #{renewTarget.id} — {renewTarget.book?.title}</h3>
          <form className="inline-form" onSubmit={handleRenewSubmit}>
            <label>
              Số ngày thêm (1–7):{" "}
              <input
                type="number"
                min={1}
                max={7}
                value={extraDays}
                onChange={(e) => setExtraDays(Number(e.target.value))}
              />
            </label>
            <button type="submit">Xác nhận gia hạn</button>
            <button type="button" className="secondary" onClick={() => setRenewTarget(null)}>
              Đóng
            </button>
          </form>
        </div>
      )}

      {returnTarget && (
        <div className="card">
          <h3>Trả sách phiếu #{returnTarget.id} — {returnTarget.book?.title}</h3>
          <form className="inline-form" onSubmit={handleReturnSubmit}>
            <label>
              Tình trạng sách:{" "}
              <select
                value={returnCondition}
                onChange={(e) => setReturnCondition(e.target.value)}
              >
                <option value="GOOD">GOOD (Bình thường)</option>
                <option value="MINOR_DAMAGE">MINOR_DAMAGE (Hỏng nhẹ · phí 20% giá sách, -5 điểm)</option>
              </select>
            </label>
            <button type="submit" className="accent">Xác nhận trả sách</button>
            <button type="button" className="secondary" onClick={() => setReturnTarget(null)}>
              Đóng
            </button>
          </form>
        </div>
      )}

      {historyPanel && (
        <div className="card">
          <div className="panel-header">
            <h3>
              Lịch sử gia hạn phiếu #{historyPanel.loan.id} — {historyPanel.loan.book?.title}
            </h3>
            <button type="button" className="btn-sm secondary" onClick={() => setHistoryPanel(null)}>
              Đóng
            </button>
          </div>
          {historyPanel.history.length === 0 ? (
            <div className="meta">Chưa có bản ghi lịch sử gia hạn nào trong hệ thống.</div>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th><th>Hạn cũ</th><th>Hạn mới</th><th>Số ngày thêm</th><th>Phạt</th><th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {historyPanel.history.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.oldDueDate}</td>
                    <td>{item.newDueDate}</td>
                    <td>{item.extraDays}</td>
                    <td>{money(item.fine)}</td>
                    <td>{item.renewedAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      <div className="card">
        <h3>Báo cáo theo thành viên</h3>
        <form className="inline-form report-form" onSubmit={handleFetchReport}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {reportData && (
          <>
            <div className="meta">
              Khoảng ngày: {reportData.from} đến {reportData.to} (chỉ tính phiếu đã trả; tổng phạt = phạt gia hạn + phạt trễ)
            </div>
            {reportData.rows.length === 0 ? (
              <div className="meta">Không có phiếu trả nào trong khoảng ngày này.</div>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Mã TV</th><th>Thành viên</th><th>Số phiếu đã trả</th><th>Số phiếu trả trễ</th><th>Tổng phạt</th>
                  </tr>
                </thead>
                <tbody>
                  {reportData.rows.map((row) => (
                    <tr key={row.memberId}>
                      <td>{row.memberId}</td>
                      <td>{row.memberName}</td>
                      <td>{row.returnedCount}</td>
                      <td>{row.lateCount}</td>
                      <td>{money(row.totalFine)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </>
        )}
      </div>
    </div>
  );
}
