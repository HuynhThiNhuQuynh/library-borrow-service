/*
 * FILE: BorrowQueryService.java
 * VAI TRÒ:
 * - Đọc phiếu, danh sách, lịch sử và thống kê; không gọi Book/User để ghi dữ liệu.
 * - Kiểm tra quyền sở hữu ngay tại tầng service.
 * - Sử dụng phân trang DB; đọc items theo lô tránh N+1.
 * - Chuyển giờ Việt Nam từ LocalDateTime sang UTC khi trả API.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.dto.response.*;
import com.library.borrow_service.entity.BorrowDetail;
import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.repository.BorrowDetailRepository;
import com.library.borrow_service.repository.BorrowTicketRepository;
import com.library.borrow_service.security.AuthenticatedUser;
import jakarta.persistence.criteria.Predicate;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class BorrowQueryService {
    public static final Set<BorrowStatus> OPEN = Set.of(BorrowStatus.PENDING, BorrowStatus.APPROVED, BorrowStatus.OVERDUE);
    private final BorrowTicketRepository tickets;
    private final BorrowDetailRepository details;
    private final ZoneId zone;

    public BorrowQueryService(BorrowTicketRepository tickets, BorrowDetailRepository details,
                              @Value("${borrow.time-zone:Asia/Ho_Chi_Minh}") String zone) {
        this.tickets = tickets;
        this.details = details;
        this.zone = ZoneId.of(zone);
    }

    public BorrowTicketResponse get(Integer id, AuthenticatedUser actor) {
        requirePositive(id);
        if (actor == null || (!actor.hasRole(UserRole.READER) && !actor.hasRole(UserRole.LIBRARIAN)))
            throw forbidden();
        BorrowTicket ticket = tickets.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.BORROW_TICKET_NOT_FOUND));
        // Admin đơn thuần không được cấp endpoint này; Reader không được xem phiếu người khác.
        if (!actor.hasRole(UserRole.LIBRARIAN) && !actor.isOwner(ticket.getUserId())) throw forbidden();
        if (!ticket.isVisible()) throw new BusinessException(ErrorCode.BORROW_TICKET_NOT_FOUND);
        return map(ticket, details.findByBorrowTicket_Id(id), now());
    }

    public BorrowPageResponse listAll(AuthenticatedUser actor, Integer userId, BorrowStatus status, int page, int limit) {
        if (actor == null || (!actor.hasRole(UserRole.ADMIN) && !actor.hasRole(UserRole.LIBRARIAN)))
            throw forbidden();
        return list(userId, status, page, limit);
    }

    public BorrowPageResponse myBorrows(AuthenticatedUser actor, BorrowStatus status, int page, int limit) {
        if (actor == null || !actor.hasRole(UserRole.READER)) throw forbidden();
        return list(actor.userId(), status, page, limit);
    }

    public BorrowPageResponse history(Object actor, Integer userId, BorrowStatus status, int page, int limit) {
        requirePositive(userId);
        if (actor != InternalService.ADMIN) {
            if (!(actor instanceof AuthenticatedUser u)
                    || !(u.hasRole(UserRole.ADMIN) || u.hasRole(UserRole.LIBRARIAN)
                        || (u.hasRole(UserRole.READER) && u.isOwner(userId)))) throw forbidden();
        }
        return list(userId, status, page, limit);
    }

    private BorrowPageResponse list(Integer userId, BorrowStatus status, int page, int limit) {
        if (userId != null) requirePositive(userId);
        if (page < 1 || limit < 1 || limit > 100 || (long)(page - 1) * limit > Integer.MAX_VALUE)
            throw invalid();
        LocalDateTime now = now();
        Specification<BorrowTicket> spec = (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(root.<CreationState>get("creationState").in(CreationState.LEGACY, CreationState.READY));
            if (userId != null) conditions.add(cb.equal(root.get("userId"), userId));
            if (status == BorrowStatus.OVERDUE) {
                conditions.add(cb.or(cb.equal(root.get("status"), BorrowStatus.OVERDUE),
                        cb.and(cb.equal(root.get("status"), BorrowStatus.APPROVED),
                               cb.lessThan(root.<LocalDateTime>get("dueDate"), now))));
            } else if (status == BorrowStatus.APPROVED) {
                conditions.add(cb.equal(root.get("status"), BorrowStatus.APPROVED));
                conditions.add(cb.greaterThanOrEqualTo(root.<LocalDateTime>get("dueDate"), now));
            } else if (status != null) conditions.add(cb.equal(root.get("status"), status));
            return cb.and(conditions.toArray(Predicate[]::new));
        };
        var result = tickets.findAll(spec, PageRequest.of(page - 1, limit,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")));
        var ids = result.getContent().stream().map(BorrowTicket::getId).toList();
        Map<Integer, List<BorrowDetail>> byTicket = ids.isEmpty() ? Map.of()
                : details.findByBorrowTicket_IdInOrderByIdAsc(ids).stream()
                .collect(Collectors.groupingBy(d -> d.getBorrowTicket().getId()));
        var rows = result.getContent().stream()
                .map(t -> map(t, byTicket.getOrDefault(t.getId(), List.of()), now)).toList();
        return new BorrowPageResponse(rows, page, limit, result.getTotalElements(), result.getTotalPages());
    }

    public UnreturnedCountResponse countUnreturned(Object actor, Integer userId) {
        requireAdminService(actor);
        requirePositive(userId);
        return new UnreturnedCountResponse(userId, tickets.countByUserIdAndStatusIn(userId, OPEN));
    }

    public BorrowStatsResponse stats(Object actor, Instant from, Instant to, String granularity) {
        requireAdminService(actor);
        if (from == null || to == null || from.isAfter(to)
                || from.isBefore(Instant.parse("2000-01-01T00:00:00Z"))
                || to.isAfter(Instant.parse("2200-01-01T00:00:00Z"))
                || Duration.between(from,to).compareTo(Duration.ofDays(367)) > 0) throw invalid();
        if (granularity == null) throw invalid();
        String g = granularity.toUpperCase(Locale.ROOT);
        if (!Set.of("HOUR","DAY","WEEK","MONTH").contains(g)) throw invalid();
        // Chặn việc yêu cầu quá nhiều cột theo giờ.
        if ("HOUR".equals(g) && Duration.between(from,to).compareTo(Duration.ofDays(31)) > 0) throw invalid();

        LocalDateTime now = now();
        LocalDateTime firstMonth = YearMonth.from(now).minusMonths(11).atDay(1).atStartOfDay();
        Map<YearMonth,Long> monthly = new TreeMap<>();
        for (var t : tickets.findCreatedTimes(firstMonth, now)) monthly.merge(YearMonth.from(t), 1L, Long::sum);
        List<BorrowStatsResponse.MonthCount> byMonth = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            YearMonth m = YearMonth.from(firstMonth).plusMonths(i);
            byMonth.add(new BorrowStatsResponse.MonthCount(m.toString(), monthly.getOrDefault(m, 0L)));
        }

        Map<LocalDateTime, Long> buckets = new TreeMap<>();
        for (var t : tickets.findCreatedTimes(LocalDateTime.ofInstant(from, zone), LocalDateTime.ofInstant(to, zone))) {
            buckets.merge(bucket(t,g), 1L, Long::sum);
        }
        var series = buckets.entrySet().stream()
                .map(e -> new BorrowStatsResponse.BucketCount(instant(e.getKey()), e.getValue())).toList();
        BigDecimal fine = tickets.sumOutstandingConfirmedFine();
        return new BorrowStatsResponse(tickets.countVisible(), tickets.countByStatusIn(OPEN),
                tickets.countEffectiveOverdue(BorrowStatus.OVERDUE, BorrowStatus.APPROVED, now),
                fine == null ? BigDecimal.ZERO : fine, byMonth, series);
    }

    private LocalDateTime bucket(LocalDateTime t, String g) {
        return switch (g) {
            case "HOUR" -> t.truncatedTo(ChronoUnit.HOURS);
            case "DAY" -> t.toLocalDate().atStartOfDay();
            case "WEEK" -> t.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
            default -> t.toLocalDate().withDayOfMonth(1).atStartOfDay();
        };
    }

    private BorrowTicketResponse map(BorrowTicket t, List<BorrowDetail> items, LocalDateTime now) {
        var mapped = items.stream().map(d -> new BorrowDetailResponse(d.getId(), d.getBookId(), d.getQuantity(),
                d.getUnitRentalPrice(), d.getUnitDepositPrice())).toList();
        BorrowStatus current = t.getStatus() == BorrowStatus.APPROVED && t.getDueDate().isBefore(now)
                ? BorrowStatus.OVERDUE : t.getStatus();
        return new BorrowTicketResponse(t.getId(), t.getUserId(), instant(t.getBorrowDate()), instant(t.getDueDate()),
                instant(t.getReturnDate()), t.getTotalDepositAmount(), t.getFineAmount(), t.getDepositStatus(),
                current, t.getNote(), instant(t.getCreatedAt()), instant(t.getUpdatedAt()), mapped);
    }

    private LocalDateTime now() { return LocalDateTime.now(zone); }
    private Instant instant(LocalDateTime t) { return t == null ? null : t.atZone(zone).toInstant(); }
    private void requirePositive(Integer id) { if (id == null || id <= 0) throw invalid(); }
    private void requireAdminService(Object actor) { if (actor != InternalService.ADMIN) throw forbidden(); }
    private BusinessException invalid() { return new BusinessException(ErrorCode.INVALID_REQUEST); }
    private BusinessException forbidden() { return new BusinessException(ErrorCode.FORBIDDEN); }
}
