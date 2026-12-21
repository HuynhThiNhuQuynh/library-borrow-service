/*
 * FILE: BorrowCreationService.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ:
 * - Tạo phiếu bằng luồng nhiều transaction cục bộ, không giả định @Transactional
 *   có thể rollback BookDB/UserDB.
 * - Lưu requestId/operationKey, version và phase trước mọi thao tác ghi từ xa.
 * - Retry đúng payload khi mất phản hồi; chỉ bù trừ khi biết trạng thái chắc chắn.
 * - Ẩn CREATING/FAILED khỏi API truy vấn; chỉ READY khi giữ kho và cọc thành công.
 *
 * Mỗi bước dùng một transaction độc lập và khóa hàng BorrowOperations.
 * Nếu mất phản hồi hoặc lỗi commit, gửi lại cùng key để replay ở service đích.
 * Không lưu credential trong payload. PostgreSQL advisory lock chỉ bảo vệ quota
 * khi khởi tạo phiếu, không thay thế idempotency của Book và User.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.client.admin.AdminServiceClient;
import com.library.borrow_service.client.book.BookServiceClient;
import com.library.borrow_service.client.book.BookStockContracts.*;
import com.library.borrow_service.client.user.*;
import com.library.borrow_service.dto.request.*;
import com.library.borrow_service.dto.response.CreateBorrowResponse;
import com.library.borrow_service.entity.*;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.repository.*;
import com.library.borrow_service.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service
public class BorrowCreationService {
    static final String RESERVE = "RESERVE_STOCK";
    static final String HOLD = "HOLD_DEPOSIT";
    static final String RELEASE_WALLET = "RELEASE_WALLET";
    static final String RELEASE_STOCK = "RELEASE_STOCK";
    private static final String DONE = "DONE";
    private static final String FAILED = "FAILED";
    private static final int MAX_STEPS = 8;

    private final BorrowTicketRepository tickets;
    private final BorrowDetailRepository details;
    private final BorrowOperationRepository operations;
    private final AdminServiceClient admin;
    private final BookServiceClient book;
    private final UserServiceClient user;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ObjectMapper mapper;
    private final ZoneId zone;

    public BorrowCreationService(BorrowTicketRepository tickets, BorrowDetailRepository details,
            BorrowOperationRepository operations, AdminServiceClient admin, BookServiceClient book,
            UserServiceClient user, JdbcTemplate jdbc, PlatformTransactionManager manager,
            ObjectMapper mapper, @Value("${borrow.time-zone:Asia/Ho_Chi_Minh}") String zone) {
        this.tickets = tickets;
        this.details = details;
        this.operations = operations;
        this.admin = admin;
        this.book = book;
        this.user = user;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.zone = ZoneId.of(zone);
        this.tx = new TransactionTemplate(manager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // JSON lưu đúng version từ GET và hạn trả ban đầu để replay response 201.
    public record CreatePlan(ReserveRequest reserveRequest, Instant initialDueDate,
                             Instant expiresAt, ErrorCode finalError, Long holdTransactionId,
                             Long refundTransactionId) {
        CreatePlan reserved(Instant expiry) {
            return new CreatePlan(reserveRequest, initialDueDate, expiry, finalError, holdTransactionId, refundTransactionId);
        }
        CreatePlan failed(ErrorCode error) {
            return new CreatePlan(reserveRequest, initialDueDate, expiresAt, error, holdTransactionId, refundTransactionId);
        }
        CreatePlan held(Long id) {
            return new CreatePlan(reserveRequest, initialDueDate, expiresAt, finalError, id, refundTransactionId);
        }
        CreatePlan refunded(Long id) {
            return new CreatePlan(reserveRequest, initialDueDate, expiresAt, finalError, holdTransactionId, id);
        }
    }

    private record Step(CreateBorrowResponse response, ErrorCode error) {
        static Step next() { return new Step(null, null); }
        static Step failed(ErrorCode code) { return new Step(null, code); }
        static Step completed(CreateBorrowResponse response) { return new Step(response, null); }
    }

    public CreateBorrowResponse create(AuthenticatedUser actor, CreateBorrowRequest request, String providedKey) {
        if (actor == null || !actor.hasRole(UserRole.READER)) throw error(ErrorCode.FORBIDDEN);
        Integer userId = actor.userId();
        List<BorrowItemRequest> items = BorrowCreationRules.validate(userId, request);
        String key = BorrowCreationRules.key(providedKey);
        String hash = BorrowCreationRules.fingerprint(request, items);
        Integer ticketId = Objects.requireNonNull(tx.execute(status -> start(userId, request, items, key, hash)));
        return resume(ticketId);
    }

    /**
     * Phục hồi thao tác đã lưu; không nhận userId hoặc payload mới. Scheduler chỉ
     * gọi cho CREATE chưa kết thúc. Controller không cấp endpoint recovery công khai.
     */
    public CreateBorrowResponse resume(Integer ticketId) {
        for (int i = 0; i < MAX_STEPS; i++) {
            Step step = Objects.requireNonNull(tx.execute(status -> advance(ticketId)));
            if (step.error() != null) throw error(step.error());
            if (step.response() != null) return step.response();
        }
        throw error(ErrorCode.SERVICE_UNAVAILABLE);
    }

    private Integer start(Integer userId, CreateBorrowRequest request, List<BorrowItemRequest> items,
                          String key, String hash) {
        // Cùng độc giả không thể đồng thời vượt quota bằng hai request khác key.
        // Advisory lock tự giải phóng khi commit/rollback.
        jdbc.query("select pg_advisory_xact_lock(?, ?)",
                (ResultSetExtractor<Void>) rs -> { rs.next(); return null; }, 410033, userId);

        var existing = tickets.findByUserIdAndCreateRequestKey(userId, key);
        if (existing.isPresent()) {
            if (!hash.equals(existing.get().getCreateRequestHash())) throw error(ErrorCode.DATA_CONFLICT);
            return existing.get().getId();
        }

        UserStatusResponse account = user.getUserStatus(userId);
        if (!account.isActive()) throw error(ErrorCode.ACCOUNT_INACTIVE);
        if (!account.isReader()) throw error(ErrorCode.FORBIDDEN);
        var policy = admin.getPackage(account.membershipTier());
        int days = BorrowCreationRules.days(request.borrowDays(), policy.maxBorrowDays());
        LocalDateTime now = LocalDateTime.now(zone);
        if (tickets.countUserEffectiveOverdue(userId, BorrowStatus.OVERDUE, BorrowStatus.APPROVED, now) > 0)
            throw error(ErrorCode.OVERDUE_BORROW_EXISTS);
        BorrowCreationRules.checkLimit(details.countOpenCopies(userId, BorrowQueryService.OPEN), items, policy.maxBorrowBooks());

        var reserves = new ArrayList<ReserveItem>();
        var provisional = new ArrayList<BorrowDetail>();
        // Chỉ đọc từ Book, chưa thực hiện bất kỳ thao tác ghi từ xa nào.
        for (BorrowItemRequest item : items) {
            BookInfo info = book.getBook(item.bookId());
            if (!"ACTIVE".equals(info.status()) || info.availableToBorrow() < item.quantity())
                throw error(ErrorCode.INSUFFICIENT_STOCK);
            reserves.add(new ReserveItem(item.bookId(), item.quantity(), info.version()));
            var d = new BorrowDetail();
            d.setBookId(item.bookId());
            d.setQuantity(item.quantity());
            d.setUnitRentalPrice(BorrowCreationRules.rentalPrice(info.rentalPrice()));
            d.setUnitDepositPrice(BorrowCreationRules.depositPrice(info.depositPrice()));
            if (info.title() != null && info.title().length() <= 500) d.setBookTitleSnapshot(info.title());
            provisional.add(d);
        }
        // Kiểm tra giới hạn cột trước khi yêu cầu giữ kho.
        BigDecimal total = sumOriginal(provisional);
        var discount = BorrowCreationRules.discountPercent(policy.depositDiscountPercent());
        BorrowCreationRules.lockedDeposit(total, discount);

        BorrowTicket ticket = new BorrowTicket();
        ticket.setUserId(userId);
        ticket.setBorrowDate(now);
        ticket.setDueDate(now.plusDays(days));
        ticket.setStatus(BorrowStatus.PENDING);
        ticket.setDepositStatus(DepositStatus.NONE); // chưa HOLD
        ticket.setCreationState(CreationState.CREATING);
        ticket.setBorrowReference("borrow-" + UUID.randomUUID());
        ticket.setCreateRequestKey(key);
        ticket.setCreateRequestHash(hash);
        ticket.setMembershipTierApplied(policy.membershipTier());
        ticket.setBorrowDays(days);
        ticket.setPackageVersion(policy.version());
        ticket.setDepositDiscountPercent(discount);
        ticket.setOverdueFinePerDay(BorrowCreationRules.policyFine(policy.overdueFinePerDay()));
        ticket.setNote(request.note());
        ticket = tickets.saveAndFlush(ticket);
        for (BorrowDetail d : provisional) d.setBorrowTicket(ticket);
        details.saveAll(provisional); // quota tính cả sách đang giữ chỗ.

        BorrowOperation operation = new BorrowOperation();
        operation.setBorrowTicketId(ticket.getId());
        operation.setOperationType(OperationType.CREATE);
        operation.setPhase(RESERVE);
        operation.setPayload(write(new CreatePlan(new ReserveRequest(ticket.getBorrowReference(), userId, List.copyOf(reserves)),
                ticket.getDueDate().atZone(zone).toInstant(), null, null, null, null)));
        operations.save(operation);
        return ticket.getId();
    }

    private Step advance(Integer ticketId) {
        // Khóa hàng cho từng remote write; các lần retry song song phải chờ nhau.
        BorrowOperation op = operations.lockForStep(ticketId, OperationType.CREATE)
                .orElseThrow(() -> error(ErrorCode.DATA_CONFLICT));
        BorrowTicket ticket = tickets.findById(ticketId)
                .orElseThrow(() -> error(ErrorCode.BORROW_TICKET_NOT_FOUND));
        CreatePlan plan = mapper.readValue(op.getPayload(), CreatePlan.class);
        if (op.getOperationState() == OperationState.COMPLETED) return completed(ticket, plan);
        if (op.getOperationState() == OperationState.FAILED)
            return Step.failed(plan.finalError() == null ? ErrorCode.DATA_CONFLICT : plan.finalError());
        if (ticket.getCreationState() != CreationState.CREATING) throw error(ErrorCode.DATA_CONFLICT);

        op.setAttemptCount(Math.addExact(op.getAttemptCount(), 1));
        op.setOperationState(OperationState.RUNNING);
        op.setLastErrorCode(null);
        op.setNextRetryAt(null);
        try {
            return switch (op.getPhase()) {
                case RESERVE -> reserve(ticket, op, plan);
                case HOLD -> hold(ticket, op, plan);
                case RELEASE_WALLET -> releaseWallet(ticket, op, plan);
                case RELEASE_STOCK -> releaseStock(ticket, op, plan);
                default -> throw error(ErrorCode.DATA_CONFLICT);
            };
        } catch (BusinessException ex) {
            // Bất kỳ lỗi chưa rõ remote đã ghi hay chưa: không tự kết luận thất bại
            // hay bù trừ. Lưu phase và replay đúng idempotency key ở lần tiếp theo.
            op.setOperationState(OperationState.RETRY_REQUIRED);
            op.setLastErrorCode(ex.getErrorCode().name());
            op.setNextRetryAt(Instant.now().plusSeconds(Math.min(300L, 5L * op.getAttemptCount())));
            return Step.failed(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    private Step reserve(BorrowTicket t, BorrowOperation op, CreatePlan plan) {
        ReserveResponse reserved;
        try {
            reserved = book.reserveStock(plan.reserveRequest());
        } catch (BusinessException ex) {
            // Chắc chắn không giữ cọc khi chưa có kết quả reserve.
            // INSUFFICIENT_STOCK/BOOK_NOT_FOUND là lỗi nghiệp vụ Book trả về.
            // DATA_CONFLICT có thể là reservation đã đổi trạng thái: không tự suy diễn.
            if (op.getAttemptCount() == 1 && (ex.getErrorCode() == ErrorCode.INSUFFICIENT_STOCK
                    || ex.getErrorCode() == ErrorCode.BOOK_NOT_FOUND))
                return fail(t, op, plan.failed(ex.getErrorCode()));
            throw ex;
        }
        t.setReservationId(reserved.reservationId());
        plan = plan.reserved(reserved.expiresAt());
        op.setPayload(write(plan));

        var rows = details.findByBorrowTicket_Id(t.getId());
        Map<Integer, ReservedItem> actual = new HashMap<>();
        reserved.items().forEach(i -> actual.put(i.bookId(), i));
        try {
            // Giá tại reservation là nguồn chính thức, không dùng giá provisional.
            BigDecimal original = BigDecimal.ZERO;
            for (BorrowDetail d : rows) {
                ReservedItem line = actual.get(d.getBookId());
                if (line == null || !d.getQuantity().equals(line.quantity()))
                    throw error(ErrorCode.SERVICE_UNAVAILABLE);
                BigDecimal deposit = BorrowCreationRules.depositPrice(line.depositPrice());
                BorrowCreationRules.rentalPrice(line.rentalPrice());
                original = original.add(deposit.multiply(BigDecimal.valueOf(d.getQuantity())));
            }
            if (rows.size() != actual.size()) throw error(ErrorCode.SERVICE_UNAVAILABLE);
            original = BorrowCreationRules.originalDeposit(original);
            BigDecimal locked = BorrowCreationRules.lockedDeposit(original, t.getDepositDiscountPercent());
            for (BorrowDetail d : rows) {
                ReservedItem line = actual.get(d.getBookId());
                d.setUnitDepositPrice(BorrowCreationRules.depositPrice(line.depositPrice()));
                d.setUnitRentalPrice(BorrowCreationRules.rentalPrice(line.rentalPrice()));
            }
            t.setOriginalDepositAmount(original);
            t.setTotalDepositAmount(locked);
        } catch (BusinessException ex) {
            // Đã biết reservation ID và chắc chắn chưa khóa ví: chỉ giải phóng kho.
            return beginCompensation(op, plan, ex.getErrorCode(), RELEASE_STOCK);
        }
        if (expired(plan)) return beginCompensation(op, plan, ErrorCode.DATA_CONFLICT, RELEASE_STOCK);
        op.setPhase(HOLD);
        return Step.next();
    }

    private Step hold(BorrowTicket t, BorrowOperation op, CreatePlan plan) {
        if (t.getTotalDepositAmount().signum() > 0) {
            try {
                // HOLD tự kiểm tra số dư nguyên tử; không dựa vào GET wallet vốn có race.
                var result = user.holdDeposit(new WalletHoldRequest(t.getUserId(), t.getBorrowReference(),
                        t.getBorrowReference() + ":hold", BorrowCreationRules.walletAmount(t.getTotalDepositAmount())));
                plan = plan.held(result.transactionId());
                op.setPayload(write(plan));
                t.setDepositStatus(DepositStatus.HOLDING);
            } catch (BusinessException ex) {
                if (ex.getErrorCode() == ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE)
                    return beginCompensation(op, plan, ex.getErrorCode(), RELEASE_STOCK);
                // Ví có thể đã giữ tiền dù timeout; tuyệt đối không release kho tại đây.
                throw ex;
            }
        }
        // Nếu reservation hết hạn trong lúc giữ ví, giải phóng ví trước rồi kho.
        if (expired(plan)) return beginCompensation(op, plan, ErrorCode.DATA_CONFLICT,
                t.getDepositStatus() == DepositStatus.HOLDING ? RELEASE_WALLET : RELEASE_STOCK);

        t.setCreationState(CreationState.READY);
        op.setPhase(DONE);
        op.setOperationState(OperationState.COMPLETED);
        return completed(t, plan);
    }

    private Step releaseWallet(BorrowTicket t, BorrowOperation op, CreatePlan plan) {
        var result = user.releaseDeposit(new WalletReleaseRequest(t.getUserId(), t.getBorrowReference(),
                t.getBorrowReference() + ":create-release"));
        if (!BorrowCreationRules.walletAmount(t.getTotalDepositAmount()).equals(result.availableDelta()))
            throw error(ErrorCode.WALLET_TRANSACTION_CONFLICT);
        t.setRefundedAmount(t.getTotalDepositAmount());
        t.setDepositStatus(DepositStatus.RELEASED);
        op.setPayload(write(plan.refunded(result.transactionId())));
        op.setPhase(RELEASE_STOCK);
        return Step.next();
    }

    private Step releaseStock(BorrowTicket t, BorrowOperation op, CreatePlan plan) {
        var released = book.releaseStock(new ReleaseRequest(t.getReservationId(), "BORROW_CREATE_FAILED"));
        Map<Integer,Integer> expected = new HashMap<>(), actual = new HashMap<>();
        plan.reserveRequest().items().forEach(i -> expected.put(i.bookId(), i.quantity()));
        for (var item : released.items()) {
            if (actual.putIfAbsent(item.bookId(), item.releasedQuantity()) != null)
                throw error(ErrorCode.DATA_CONFLICT);
        }
        if (!expected.equals(actual)) throw error(ErrorCode.DATA_CONFLICT);
        return fail(t, op, plan);
    }

    private Step beginCompensation(BorrowOperation op, CreatePlan plan, ErrorCode cause, String phase) {
        op.setPayload(write(plan.failed(cause)));
        op.setPhase(phase);
        return Step.next();
    }

    private Step fail(BorrowTicket t, BorrowOperation op, CreatePlan plan) {
        ErrorCode code = plan.finalError() == null ? ErrorCode.DATA_CONFLICT : plan.finalError();
        t.setCreationState(CreationState.FAILED);
        t.setStatus(BorrowStatus.REJECTED); // bản ghi nội bộ, không xuất hiện khi GET.
        op.setOperationState(OperationState.FAILED);
        op.setPhase(FAILED);
        op.setPayload(write(plan.failed(code)));
        op.setLastErrorCode(code.name());
        return Step.failed(code);
    }

    private Step completed(BorrowTicket t, CreatePlan plan) {
        // Replay đúng kết quả tạo ban đầu, kể cả khi phiếu sau đó đã được duyệt.
        return Step.completed(new CreateBorrowResponse(t.getId(), BorrowStatus.PENDING,
                t.getMembershipTierApplied(), t.getOriginalDepositAmount(), t.getDepositDiscountPercent(),
                t.getTotalDepositAmount(), plan.initialDueDate()));
    }

    private boolean expired(CreatePlan plan) {
        return plan.expiresAt() != null && !plan.expiresAt().isAfter(Instant.now());
    }
    private BigDecimal sumOriginal(List<BorrowDetail> rows) {
        return BorrowCreationRules.originalDeposit(rows.stream()
                .map(d -> d.getUnitDepositPrice().multiply(BigDecimal.valueOf(d.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }
    private String write(CreatePlan plan) { return mapper.writeValueAsString(plan); }
    private static BusinessException error(ErrorCode code) { return new BusinessException(code); }
}
