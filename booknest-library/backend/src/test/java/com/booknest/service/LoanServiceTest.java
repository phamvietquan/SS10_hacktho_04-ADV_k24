package com.booknest.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.booknest.dto.MemberReportRow;
import com.booknest.exception.ApiException;
import com.booknest.model.Book;
import com.booknest.model.Loan;
import com.booknest.model.LoanStatus;
import com.booknest.model.Member;
import com.booknest.model.RenewalLog;
import com.booknest.repository.BookRepository;
import com.booknest.repository.LoanRepository;
import com.booknest.repository.MemberRepository;
import com.booknest.repository.RenewalLogRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {
  @Mock private LoanRepository loanRepository;
  @Mock private BookRepository bookRepository;
  @Mock private MemberRepository memberRepository;
  @Mock private RenewalLogRepository renewalLogRepository;

  private LoanService loanService;

  @BeforeEach
  void setUp() {
    loanService = new LoanService(
        loanRepository, bookRepository, memberRepository, renewalLogRepository, "2026-12-22");
  }

  private static Book book(Long id, String title, int price, int dailyFine) {
    Book b = new Book();
    b.setId(id);
    b.setTitle(title);
    b.setAuthor("Author");
    b.setPrice(price);
    b.setDailyFine(dailyFine);
    return b;
  }

  private static Member member(Long id, String name, int points) {
    Member m = new Member();
    m.setId(id);
    m.setFullName(name);
    m.setPoints(points);
    return m;
  }

  private static Loan loan(Long id, Book b, Member m, String borrowDate, String dueDate, LoanStatus status) {
    Loan l = new Loan();
    l.setId(id);
    l.setBook(b);
    l.setMember(m);
    l.setBorrowDate(LocalDate.parse(borrowDate));
    l.setDueDate(LocalDate.parse(dueDate));
    l.setStatus(status);
    return l;
  }

  @Test
  void calculateLateFine_coversZeroSingleDoubleAndCap() {
    assertEquals(0, LoanService.calculateLateFine(4000, 100000, 0));
    assertEquals(0, LoanService.calculateLateFine(4000, 100000, -2));
    assertEquals(12000, LoanService.calculateLateFine(4000, 100000, 3));
    assertEquals(28000, LoanService.calculateLateFine(4000, 100000, 5));
    // 22 days late on dailyFine 3000 -> 3*3000 + 19*6000 = 123000, capped at 79000
    assertEquals(79000, LoanService.calculateLateFine(3000, 79000, 22));
  }

  @Test
  void listLoans_trimsCaseInsensitiveAndCombinesFilters() {
    Member m1 = member(1L, "Alice", 10);
    Member m2 = member(2L, "Bob", 10);
    Book hp = book(3L, "Harry Potter and the Chamber of Secrets", 150000, 5000);
    Book cc = book(5L, "Clean Code", 320000, 10000);
    Loan l1 = loan(1L, hp, m1, "2026-12-22", "2027-01-05", LoanStatus.RESERVED);
    Loan l2 = loan(2L, cc, m2, "2026-12-24", "2027-01-07", LoanStatus.RESERVED);

    when(loanRepository.findAllByOrderByIdAsc()).thenReturn(List.of(l1, l2));
    when(memberRepository.existsById(1L)).thenReturn(true);

    assertEquals(1, loanService.listLoans(null, "harry", null).size());
    assertEquals(1, loanService.listLoans(null, "  Clean Code  ", null).size());
    assertEquals(2, loanService.listLoans(null, "   ", null).size());
    assertEquals(1, loanService.listLoans("RESERVED", "  harry ", "1").size());
  }

  @Test
  void listLoans_validatesMemberId() {
    ApiException badZero = assertThrows(ApiException.class, () -> loanService.listLoans(null, null, "0"));
    assertEquals(HttpStatus.BAD_REQUEST, badZero.getStatus());

    ApiException badAlpha = assertThrows(ApiException.class, () -> loanService.listLoans(null, null, "abc"));
    assertEquals(HttpStatus.BAD_REQUEST, badAlpha.getStatus());

    when(memberRepository.existsById(99L)).thenReturn(false);
    ApiException notFound = assertThrows(ApiException.class, () -> loanService.listLoans(null, null, "99"));
    assertEquals(HttpStatus.NOT_FOUND, notFound.getStatus());
  }

  @Test
  void pickUpLoan_respectsHoldWindowAndStatus() {
    Book b = book(1L, "Book", 100000, 3000);
    Member m = member(1L, "Alice", 10);

    // Valid on exact last hold day (borrowDate = 2026-12-20, today = 2026-12-22)
    Loan valid = loan(4L, b, m, "2026-12-20", "2027-01-03", LoanStatus.RESERVED);
    when(loanRepository.findById(4L)).thenReturn(Optional.of(valid));
    when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
    Loan picked = loanService.pickUpLoan(4L);
    assertEquals(LoanStatus.BORROWED, picked.getStatus());
    assertEquals(LocalDate.parse("2026-12-20"), picked.getBorrowDate());
    assertEquals(LocalDate.parse("2027-01-03"), picked.getDueDate());

    // Too early (borrowDate = 2026-12-24) -> 409
    Loan early = loan(2L, b, m, "2026-12-24", "2027-01-07", LoanStatus.RESERVED);
    when(loanRepository.findById(2L)).thenReturn(Optional.of(early));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(2L)).getStatus());

    // Hold expired (borrowDate = 2026-12-19 -> last hold 12-21, today 12-22) -> 409
    Loan expired = loan(3L, b, m, "2026-12-19", "2027-01-02", LoanStatus.RESERVED);
    when(loanRepository.findById(3L)).thenReturn(Optional.of(expired));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.pickUpLoan(3L)).getStatus());
  }

  @Test
  void renewLoan_overdue4To5DaysAndExact10DayQuotaAndHistoryOldDueDate() {
    Book b = book(7L, "HP3", 160000, 5000);
    Member m = member(3L, "Ngoc", 5);
    Loan existingBorrowed = loan(9L, b, m, "2026-12-08", "2026-12-29", LoanStatus.BORROWED);
    existingBorrowed.setRenewedDays(7);
    existingBorrowed.setRenewalCount(2);

    // 4 days overdue (due 2026-12-18, today 2026-12-22): fine = 3*5000 + 1*10000 = 25000
    Loan target = loan(10L, b, m, "2026-12-04", "2026-12-18", LoanStatus.BORROWED);
    when(loanRepository.findById(10L)).thenReturn(Optional.of(target));
    when(loanRepository.findByMemberIdAndStatus(3L, LoanStatus.BORROWED))
        .thenReturn(List.of(existingBorrowed, target));
    when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
    List<RenewalLog> savedLogs = new ArrayList<>();
    when(renewalLogRepository.save(any(RenewalLog.class))).thenAnswer(inv -> {
      RenewalLog log = inv.getArgument(0);
      savedLogs.add(log);
      return log;
    });
    when(renewalLogRepository.findByLoanIdOrderByIdAsc(10L)).thenReturn(savedLogs);

    // 7 + 4 = 11 -> 409
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(10L, 4)).getStatus());

    // 7 + 3 = 10 -> allowed!
    Map<String, Object> result = loanService.renewLoan(10L, 3);
    assertEquals(25000, result.get("fine"));
    Loan updated = (Loan) result.get("loan");
    assertEquals(LocalDate.parse("2026-12-25"), updated.getDueDate()); // TODAY (12-22) + 3
    assertEquals(1, updated.getRenewalCount());
    assertEquals(3, updated.getRenewedDays());
    assertEquals(25000, updated.getRenewalFine());

    ArgumentCaptor<RenewalLog> captor = ArgumentCaptor.forClass(RenewalLog.class);
    verify(renewalLogRepository).save(captor.capture());
    assertEquals(LocalDate.parse("2026-12-18"), captor.getValue().getOldDueDate());
    assertEquals(LocalDate.parse("2026-12-25"), captor.getValue().getNewDueDate());
  }

  @Test
  void renewLoan_blocksNonBorrowedOverdue6AndThirdRenewal() {
    Book b = book(1L, "Book", 100000, 3000);
    Member m = member(1L, "Alice", 10);

    Loan reserved = loan(1L, b, m, "2026-12-22", "2027-01-05", LoanStatus.RESERVED);
    when(loanRepository.findById(1L)).thenReturn(Optional.of(reserved));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(1L, 3)).getStatus());

    Loan overdue6 = loan(7L, b, m, "2026-12-02", "2026-12-16", LoanStatus.BORROWED);
    when(loanRepository.findById(7L)).thenReturn(Optional.of(overdue6));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(7L, 3)).getStatus());

    Loan maxed = loan(9L, b, m, "2026-12-08", "2026-12-29", LoanStatus.BORROWED);
    maxed.setRenewalCount(2);
    when(loanRepository.findById(9L)).thenReturn(Optional.of(maxed));
    assertEquals(HttpStatus.CONFLICT, assertThrows(ApiException.class, () -> loanService.renewLoan(9L, 1)).getStatus());
  }

  @Test
  void returnLoan_handlesGoodLateCapPointsFloorAndMinorDamageRule() {
    when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));
    when(memberRepository.save(any(Member.class))).thenAnswer(inv -> inv.getArgument(0));

    // GOOD on time -> +10 points
    Book b2 = book(2L, "Win Friends", 86000, 3000);
    Member m1 = member(1L, "Trang", 40);
    Loan l5 = loan(5L, b2, m1, "2026-12-10", "2026-12-24", LoanStatus.BORROWED);
    when(loanRepository.findById(5L)).thenReturn(Optional.of(l5));
    Loan ret5 = loanService.returnLoan(5L, "GOOD");
    assertEquals(LoanStatus.RETURNED, ret5.getStatus());
    assertEquals(0, ret5.getLateFine());
    assertEquals(0, ret5.getDamageFee());
    assertEquals(10, ret5.getPointsChange());
    assertEquals(50, m1.getPoints());

    // MINOR_DAMAGE on time -> 20% fee (17200), -5 points (no +10 bonus)
    Member m1b = member(1L, "Trang", 40);
    Loan l5b = loan(50L, b2, m1b, "2026-12-10", "2026-12-24", LoanStatus.BORROWED);
    when(loanRepository.findById(50L)).thenReturn(Optional.of(l5b));
    Loan ret5b = loanService.returnLoan(50L, "MINOR_DAMAGE");
    assertEquals(17200, ret5b.getDamageFee());
    assertEquals(0, ret5b.getLateFine());
    assertEquals(-5, ret5b.getPointsChange());
    assertEquals(35, m1b.getPoints());

    // GOOD late >= 4 days with low member points -> floor at 0, pointsChange = -8
    Book b6 = book(6L, "Little Prince", 45000, 3000);
    Member m5 = member(5L, "Tam", 8);
    Loan l7 = loan(7L, b6, m5, "2026-12-01", "2026-12-15", LoanStatus.BORROWED);
    when(loanRepository.findById(7L)).thenReturn(Optional.of(l7));
    Loan ret7 = loanService.returnLoan(7L, "GOOD");
    assertEquals(33000, ret7.getLateFine());
    assertEquals(-8, ret7.getPointsChange());
    assertEquals(0, m5.getPoints());
  }

  @Test
  void getMemberReport_excludesDamageFeeAndSortsByMemberIdAsc() {
    Book b = book(4L, "Sapiens", 240000, 8000);
    Member m3 = member(3L, "Ngoc", 5);
    Member m1 = member(1L, "Trang", 40);

    Loan l17 = loan(17L, b, m3, "2026-11-10", "2026-12-03", LoanStatus.RETURNED);
    l17.setRenewalFine(16000);
    l17.setLateFine(40000);
    l17.setDamageFee(48000); // MUST NOT be added to totalFine
    l17.setReturnedDate(LocalDate.parse("2026-12-07"));

    Loan l16 = loan(16L, b, m1, "2026-11-28", "2026-12-12", LoanStatus.RETURNED);
    l16.setReturnedDate(LocalDate.parse("2026-12-12"));

    when(loanRepository.findByStatusAndReturnedDateBetween(
            LoanStatus.RETURNED, LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-21")))
        .thenReturn(List.of(l17, l16));

    Map<String, Object> report = loanService.getMemberReport("2026-12-01", "2026-12-21");
    @SuppressWarnings("unchecked")
    List<MemberReportRow> rows = (List<MemberReportRow>) report.get("rows");
    assertEquals(2, rows.size());
    assertEquals(1L, rows.get(0).memberId());
    assertEquals(0, rows.get(0).lateCount());
    assertEquals(0, rows.get(0).totalFine());
    assertEquals(3L, rows.get(1).memberId());
    assertEquals(1, rows.get(1).lateCount());
    assertEquals(56000, rows.get(1).totalFine());

    // Invalid date range -> 400
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> loanService.getMemberReport("2026-12-22", "2026-12-01")).getStatus());
    assertEquals(
        HttpStatus.BAD_REQUEST,
        assertThrows(ApiException.class, () -> loanService.getMemberReport("2026-02-30", "2026-12-01")).getStatus());
  }
}
