/*
 * FILE: BorrowFineService.java - Nghiệp vụ đọc tiền phạt đã quyết toán.
 * - Không gọi ví/kho, không tự thu tiền, không sửa phiếu mượn.
 * - Chỉ Admin Service đã xác thực được đọc.
 * - Lọc/thống kê theo ngày trả Việt Nam; dữ liệu thời điểm trả ra UTC.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.dto.response.BorrowFineResponses.*;
import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.repository.BorrowFineReportRepository;
import com.library.borrow_service.repository.BorrowTicketRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class BorrowFineService {
    private final BorrowTicketRepository tickets;
    private final BorrowFineReportRepository reports;
    private final ZoneId zone;

    public BorrowFineService(BorrowTicketRepository tickets, BorrowFineReportRepository reports,
                             @Value("${borrow.time-zone:Asia/Ho_Chi_Minh}") String zone) {
        this.tickets = tickets;
        this.reports = reports;
        this.zone = ZoneId.of(zone);
    }

    // Danh sách chỉ bao gồm phạt > 0; from/to có thể bỏ trống độc lập.
    public Page list(Object actor, Integer userId, LocalDate from, LocalDate to, int page, int limit) {
        requireAdmin(actor);
        validateRange(from, to);
        if ((userId != null && userId <= 0) || page < 1 || limit < 1 || limit > 100
                || (long) (page - 1) * limit > Integer.MAX_VALUE) throw invalid();
        LocalDateTime start = from == null ? null : from.atStartOfDay();
        LocalDateTime end = to == null ? null : to.plusDays(1).atStartOfDay();
        Specification<BorrowTicket> spec = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.equal(root.get("creationState"), CreationState.READY));
            conditions.add(cb.equal(root.get("status"), BorrowStatus.RETURNED));
            conditions.add(cb.greaterThan(root.<BigDecimal>get("fineAmount"), BigDecimal.ZERO));
            if (userId != null) conditions.add(cb.equal(root.get("userId"), userId));
            if (start != null) conditions.add(cb.greaterThanOrEqualTo(root.<LocalDateTime>get("returnDate"), start));
            if (end != null) conditions.add(cb.lessThan(root.<LocalDateTime>get("returnDate"), end));
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        var result = tickets.findAll(spec, PageRequest.of(page - 1, limit,
                Sort.by(Sort.Direction.DESC, "returnDate", "id")));
        return new Page(result.getContent().stream().map(this::item).toList(), page, limit,
                result.getTotalElements(), result.getTotalPages());
    }

    // Chi tiết phiếu đã trả không phạt cũng trả 200, FineStatus.NONE.
    public Detail detail(Object actor, Integer id) {
        requireAdmin(actor);
        if (id == null || id <= 0) throw invalid();
        BorrowTicket ticket = tickets.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.BORROW_TICKET_NOT_FOUND));
        if (ticket.getCreationState() != CreationState.READY || ticket.getStatus() != BorrowStatus.RETURNED)
            throw new BusinessException(ErrorCode.INVALID_BORROW_STATUS);
        Item item = item(ticket);
        return new Detail(item.ticketId(), item.userId(), item.returnDate(), item.overdueDays(), item.overdueFine(),
                item.damageFee(), item.fineAmount(), item.collectedAmount(), item.outstandingAmount(), item.fineStatus(),
                instant(ticket.getDueDate()), ticket.getTotalDepositAmount(), ticket.getRefundedAmount());
    }

    // Các mốc tuần/tháng/năm được nhóm từ tổng theo ngày trong PostgreSQL.
    // Breakdown chỉ chứa kỳ thực sự phát sinh phạt; kỳ rỗng trả summary = 0.
    public Stats stats(Object actor, LocalDate from, LocalDate to, String granularity) {
        requireAdmin(actor);
        if (from == null || to == null || granularity == null) throw invalid();
        validateRange(from, to);
        String g = granularity.toUpperCase(Locale.ROOT);
        if (!Set.of("DAY", "WEEK", "MONTH", "YEAR").contains(g)) throw invalid();

        Totals overall = new Totals();
        Map<String, Totals> periods = new TreeMap<>();
        for (var day : reports.totalsByReturnDay(from.atStartOfDay(), to.plusDays(1).atStartOfDay())) {
            LocalDate date = LocalDate.of(day.getReportYear(), day.getReportMonth(), day.getReportDay());
            String period = periodOf(date, g);
            periods.computeIfAbsent(period, key -> new Totals()).add(day);
            overall.add(day);
        }
        List<Period> breakdown = periods.entrySet().stream()
                .map(entry -> entry.getValue().period(entry.getKey())).toList();
        return new Stats(from, to, g, overall.summary(), breakdown);
    }

    private Item item(BorrowTicket t) {
        BigDecimal fine = t.getFineAmount();
        BigDecimal collected = t.getFinePaidAmount();
        return new Item(t.getId(), t.getUserId(), instant(t.getReturnDate()), t.getOverdueDays(),
                t.getOverdueFineAmount(), t.getDamageFeeAmount(), fine, collected,
                fine.subtract(collected), FineStatus.from(fine, collected));
    }

    private Instant instant(LocalDateTime date) {
        return date == null ? null : date.atZone(zone).toInstant();
    }

    private String periodOf(LocalDate date, String granularity) {
        return switch (granularity) {
            case "DAY" -> date.toString();
            case "WEEK" -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
            case "MONTH" -> YearMonth.from(date).toString();
            case "YEAR" -> String.format(Locale.ROOT, "%04d", date.getYear());
            default -> throw invalid();
        };
    }

    // Giới hạn theo năm lịch ISO bốn chữ số, không hạn chế số tháng/năm báo cáo.
    private void validateRange(LocalDate from, LocalDate to) {
        if ((from != null && (from.getYear() < 1 || from.getYear() > 9999))
                || (to != null && (to.getYear() < 1 || to.getYear() > 9999))
                || (from != null && to != null && from.isAfter(to))) throw invalid();
    }

    private void requireAdmin(Object actor) {
        if (actor != InternalService.ADMIN) throw new BusinessException(ErrorCode.FORBIDDEN);
    }
    private BusinessException invalid() { return new BusinessException(ErrorCode.INVALID_REQUEST); }

    private static final class Totals {
        private long count;
        private BigDecimal overdue = BigDecimal.ZERO;
        private BigDecimal damage = BigDecimal.ZERO;
        private BigDecimal fine = BigDecimal.ZERO;
        private BigDecimal collected = BigDecimal.ZERO;

        void add(BorrowFineReportRepository.DailyTotals row) {
            count += row.getTicketCount();
            overdue = overdue.add(row.getOverdueFine());
            damage = damage.add(row.getDamageFee());
            fine = fine.add(row.getFineAmount());
            collected = collected.add(row.getCollected());
        }

        Summary summary() {
            return new Summary(count, overdue, damage, fine, collected, fine.subtract(collected));
        }

        Period period(String key) {
            return new Period(key, count, overdue, damage, fine, collected, fine.subtract(collected));
        }
    }
}
