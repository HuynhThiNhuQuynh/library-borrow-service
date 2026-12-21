/*
 * FILE: BorrowLifecycleService.java - Duyệt, từ chối, trả phiếu.
 *
 * Mỗi thao tác PUT có duy nhất journal (ticketId, operationType). Lưu nguyên
 * actor, thời điểm, note, danh sách sách, tiền quyết toán trước remote write.
 * Khóa BorrowTicket trước BorrowOperation nhất quán, chỉ cho một thao tác
 * đang chạy trên mỗi phiếu. Không xử lý phiếu LEGACY/CREATING/FAILED.
 * Mỗi bước dùng transaction độc lập; retry theo ID phiếu / operationKey cũ.
 * Chỉ cập nhật trạng thái nghiệp vụ cuối khi các service đích đã xác nhận.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.client.book.BookServiceClient;
import com.library.borrow_service.client.book.BookStockContracts.*;
import com.library.borrow_service.client.user.*;
import com.library.borrow_service.dto.request.*;
import com.library.borrow_service.dto.response.*;
import com.library.borrow_service.entity.*;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.repository.*;
import com.library.borrow_service.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service
public class BorrowLifecycleService {
    static final String APPROVE_STOCK = "APPROVE_STOCK";
    static final String REJECT_STOCK = "REJECT_STOCK";
    static final String REJECT_REFUND = "REJECT_REFUND";
    static final String RETURN_STOCK = "RETURN_STOCK";
    static final String RETURN_DEDUCT = "RETURN_DEDUCT";
    static final String RETURN_REFUND = "RETURN_REFUND";
    private static final Set<OperationState> INFLIGHT = Set.of(OperationState.RUNNING,OperationState.RETRY_REQUIRED);

    private final BorrowTicketRepository tickets;
    private final BorrowDetailRepository details;
    private final BorrowOperationRepository operations;
    private final BookServiceClient book;
    private final UserServiceClient user;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;
    private final ZoneId zone;

    public BorrowLifecycleService(BorrowTicketRepository tickets, BorrowDetailRepository details,
            BorrowOperationRepository operations, BookServiceClient book, UserServiceClient user,
            ObjectMapper mapper, PlatformTransactionManager manager,
            @Value("${borrow.time-zone:Asia/Ho_Chi_Minh}") String zone) {
        this.tickets=tickets; this.details=details; this.operations=operations; this.book=book; this.user=user;
        this.mapper=mapper; this.zone=ZoneId.of(zone);
        tx=new TransactionTemplate(manager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // Plan từ database là nguồn duy nhất khi replay, kể cả người retry là thủ thư khác.
    public record Plan(Integer actorId, String note, Instant occurredAt, Instant dueDate,
            Integer userId, String borrowReference, Integer reservationId,
            List<StockItem> stockItems, List<ReturnItemConditionRequest> conditions,
            BigDecimal totalDeposit, BorrowLifecycleRules.Settlement settlement,
            Long deductTransactionId, Long releaseTransactionId) {
        Plan deducted(Long id) { return new Plan(actorId,note,occurredAt,dueDate,userId,borrowReference,reservationId,
                stockItems,conditions,totalDeposit,settlement,id,releaseTransactionId); }
        Plan released(Long id) { return new Plan(actorId,note,occurredAt,dueDate,userId,borrowReference,reservationId,
                stockItems,conditions,totalDeposit,settlement,deductTransactionId,id); }
    }

    private record Step(Object receipt, ErrorCode error) {
        static Step next() { return new Step(null,null); }
        static Step done(Object value) { return new Step(value,null); }
        static Step failed(ErrorCode code) { return new Step(null,code); }
    }

    public ApproveBorrowResponse approve(AuthenticatedUser actor,Integer id,ApproveBorrowRequest request) {
        authorize(actor,id);
        String note=BorrowLifecycleRules.note(request == null ? null : request.librarianNote(),false);
        start(actor,id,OperationType.APPROVE,note,List.of());
        return (ApproveBorrowResponse)resume(id,OperationType.APPROVE);
    }

    public RejectBorrowResponse reject(AuthenticatedUser actor,Integer id,RejectBorrowRequest request) {
        authorize(actor,id);
        String reason=BorrowLifecycleRules.note(request == null ? null : request.rejectReason(),true);
        start(actor,id,OperationType.REJECT,reason,List.of());
        return (RejectBorrowResponse)resume(id,OperationType.REJECT);
    }

    public ReturnBorrowResponse returnBorrow(AuthenticatedUser actor,Integer id,ReturnBorrowRequest request) {
        authorize(actor,id);
        if(request == null) throw error(ErrorCode.INVALID_REQUEST);
        String note=BorrowLifecycleRules.note(request.returnNote(),false);
        var conditions=BorrowLifecycleRules.conditions(request.itemsCondition());
        start(actor,id,OperationType.RETURN,note,conditions);
        return (ReturnBorrowResponse)resume(id,OperationType.RETURN);
    }

    private void authorize(AuthenticatedUser actor,Integer id) {
        if(actor == null || !actor.hasRole(UserRole.LIBRARIAN) || actor.userId()==null || actor.userId()<=0)
            throw error(ErrorCode.FORBIDDEN);
        if(id==null || id<=0) throw error(ErrorCode.INVALID_REQUEST);
    }

    private void start(AuthenticatedUser actor,Integer id,OperationType type,String note,
                       List<ReturnItemConditionRequest> conditions) {
        tx.executeWithoutResult(status -> {
            BorrowTicket ticket=lockTicket(id);
            if(ticket.getCreationState()!=CreationState.READY) throw error(ErrorCode.INVALID_BORROW_STATUS);

            var existing=operations.findByBorrowTicketIdAndOperationType(id,type);
            if(existing.isPresent()) {
                Plan previous=read(existing.get());
                // PUT cùng phiếu + thao tác + dữ liệu: replay. Không đổi note/thời điểm
                // sau khi đã bắt đầu, không tăng cọc/phạt lần thứ hai.
                if(!Objects.equals(note,previous.note()) || !Objects.equals(conditions,previous.conditions()))
                    throw error(ErrorCode.DATA_CONFLICT);
                return;
            }
            if(operations.existsByBorrowTicketIdAndOperationStateIn(id,INFLIGHT))
                throw error(ErrorCode.DATA_CONFLICT);
            if(type==OperationType.RETURN
                    ? !Set.of(BorrowStatus.APPROVED,BorrowStatus.OVERDUE).contains(ticket.getStatus())
                    : ticket.getStatus()!=BorrowStatus.PENDING)
                throw error(ErrorCode.INVALID_BORROW_STATUS);

            if(ticket.getUserId()==null || ticket.getUserId()<=0 || ticket.getBorrowReference()==null
                    || ticket.getBorrowReference().isBlank() || ticket.getReservationId()==null
                    || ticket.getReservationId()<=0 || ticket.getBorrowDays()==null || ticket.getBorrowDays()<=0)
                throw error(ErrorCode.DATA_CONFLICT);
            BorrowLifecycleRules.checkDeposit(ticket.getTotalDepositAmount(),ticket.getDepositStatus());
            var stock=BorrowLifecycleRules.stockItems(details.findByBorrowTicket_Id(id));
            Instant at=Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS);
            Instant due;
            BorrowLifecycleRules.Settlement settlement=null;
            if(type==OperationType.APPROVE) {
                // Mốc nghiệp vụ được chốt ở request đầu; replay không kéo dài hạn.
                due=at.atZone(zone).plusDays(ticket.getBorrowDays()).toInstant();
            } else {
                due=ticket.getDueDate()==null ? null : ticket.getDueDate().atZone(zone).toInstant();
            }
            if(type==OperationType.RETURN) {
                if(ticket.getApprovedAt()==null || ticket.getApprovedBy()==null
                        || at.isBefore(ticket.getApprovedAt().atZone(zone).toInstant()))
                    throw error(ErrorCode.DATA_CONFLICT);
                BorrowLifecycleRules.checkAllItems(stock,conditions);
                settlement=BorrowLifecycleRules.settle(due,at,ticket.getOverdueFinePerDay(),ticket.getTotalDepositAmount());
            }
            Plan plan=new Plan(actor.userId(),note,at,due,ticket.getUserId(),ticket.getBorrowReference(),
                    ticket.getReservationId(),stock,conditions,ticket.getTotalDepositAmount(),settlement,null,null);
            var op=new BorrowOperation();
            op.setBorrowTicketId(id); op.setOperationType(type);
            op.setPhase(switch(type) {
                case APPROVE -> APPROVE_STOCK;
                case REJECT -> REJECT_STOCK;
                case RETURN -> RETURN_STOCK;
                default -> throw error(ErrorCode.INVALID_REQUEST);
            });
            op.setPayload(write(plan)); operations.save(op); // commit trước remote write
        });
    }

    /** Chỉ chạy lại thao tác đã được xác thực và lưu trước đó; không tạo lệnh mới. */
    public Object resume(Integer id,OperationType type) {
        if(type==null || type==OperationType.CREATE) throw error(ErrorCode.INVALID_REQUEST);
        for(int i=0;i<5;i++) {
            Step step=Objects.requireNonNull(tx.execute(status -> advance(id,type)));
            if(step.error()!=null) throw error(step.error());
            if(step.receipt()!=null) return step.receipt();
        }
        throw error(ErrorCode.SERVICE_UNAVAILABLE);
    }

    private Step advance(Integer id,OperationType type) {
        BorrowTicket ticket=lockTicket(id);
        BorrowOperation op=operations.lockForStep(id,type).orElseThrow(() -> error(ErrorCode.DATA_CONFLICT));
        Plan plan=read(op);
        if(op.getOperationState()==OperationState.COMPLETED) return Step.done(receipt(id,type,plan));
        if(op.getOperationState()==OperationState.FAILED)
            return Step.failed(op.getLastErrorCode()==null ? ErrorCode.DATA_CONFLICT : ErrorCode.valueOf(op.getLastErrorCode()));
        if(ticket.getCreationState()!=CreationState.READY) throw error(ErrorCode.INVALID_BORROW_STATUS);
        if(type==OperationType.RETURN
                ? !Set.of(BorrowStatus.APPROVED,BorrowStatus.OVERDUE).contains(ticket.getStatus())
                : ticket.getStatus()!=BorrowStatus.PENDING)
            throw error(ErrorCode.INVALID_BORROW_STATUS);

        op.setOperationState(OperationState.RUNNING);
        op.setAttemptCount(Math.addExact(op.getAttemptCount(),1));
        op.setLastErrorCode(null); op.setNextRetryAt(null);
        try {
            return switch(op.getPhase()) {
                case APPROVE_STOCK -> approveStock(ticket,op,plan);
                case REJECT_STOCK -> rejectStock(ticket,op,plan);
                case REJECT_REFUND -> rejectRefund(ticket,op,plan);
                case RETURN_STOCK -> returnStock(ticket,op,plan);
                case RETURN_DEDUCT -> returnDeduct(ticket,op,plan);
                case RETURN_REFUND -> returnRefund(ticket,op,plan);
                default -> throw error(ErrorCode.DATA_CONFLICT);
            };
        } catch(BusinessException ex) {
            // 503/mơ hồ: không đổi trạng thái phiếu hoặc tự thực hiện thao tác đối nghịch.
            // Journal giữ phase và payload để replay; không gửi key mới.
            op.setOperationState(OperationState.RETRY_REQUIRED);
            op.setLastErrorCode(ex.getErrorCode().name());
            op.setNextRetryAt(Instant.now().plusSeconds(Math.min(300L,5L*op.getAttemptCount())));
            return Step.failed(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    private Step approveStock(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        try {
            book.applyStock(new ApplyRequest(ticket.getId(),TransactionType.BORROW,
                    plan.reservationId(),plan.stockItems(),plan.note()));
        } catch(BusinessException ex) {
            // Đối chiếu Book stock.js: kiểm tra replay trước các 409; BORROW đã commit
            // cùng ticket/items trả lại response cũ. 409 xác nhận không thể xuất kho.
            // Không tự đổi phiếu sang REJECTED, thủ thư có thể gọi reject hoàn cọc.
            // 503 là mơ hồ: vẫn giữ RETRY_REQUIRED, không cho reject song song.
            if(ex.getErrorCode()==ErrorCode.DATA_CONFLICT) {
                op.setOperationState(OperationState.FAILED);
                op.setPhase("FAILED");
                op.setLastErrorCode(ex.getErrorCode().name());
                return Step.failed(ex.getErrorCode());
            }
            throw ex;
        }
        ticket.setBorrowDate(local(plan.occurredAt()));
        ticket.setDueDate(local(plan.dueDate()));
        ticket.setApprovedAt(local(plan.occurredAt()));
        ticket.setApprovedBy(plan.actorId());
        ticket.setLibrarianNote(plan.note());
        ticket.setStatus(BorrowStatus.APPROVED);
        return done(ticket,op,OperationType.APPROVE,plan);
    }

    private Step rejectStock(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        var released=book.releaseStock(new ReleaseRequest(plan.reservationId(),plan.note()));
        Map<Integer,Integer> expected=new HashMap<>(),actual=new HashMap<>();
        plan.stockItems().forEach(i->expected.put(i.bookId(),i.quantity()));
        for(var i:released.items()) if(actual.putIfAbsent(i.bookId(),i.releasedQuantity())!=null)
            throw error(ErrorCode.DATA_CONFLICT);
        if(!expected.equals(actual)) throw error(ErrorCode.DATA_CONFLICT);
        if(plan.totalDeposit().signum()>0) { op.setPhase(REJECT_REFUND); return Step.next(); }
        return finishReject(ticket,op,plan);
    }

    private Step rejectRefund(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        var result=user.releaseDeposit(new WalletReleaseRequest(plan.userId(),plan.borrowReference(),
                plan.borrowReference()+":reject-release"));
        verifyRefund(plan.totalDeposit(),result);
        plan=plan.released(result.transactionId());
        op.setPayload(write(plan));
        return finishReject(ticket,op,plan);
    }

    private Step finishReject(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        ticket.setRefundedAmount(plan.totalDeposit());
        ticket.setDepositStatus(plan.totalDeposit().signum()==0 ? DepositStatus.NONE : DepositStatus.RELEASED);
        ticket.setRejectedBy(plan.actorId());
        ticket.setRejectedAt(local(plan.occurredAt()));
        ticket.setRejectReason(plan.note());
        ticket.setStatus(BorrowStatus.REJECTED);
        return done(ticket,op,OperationType.REJECT,plan);
    }

    private Step returnStock(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        book.applyStock(new ApplyRequest(ticket.getId(),TransactionType.RETURN,null,plan.stockItems(),plan.note()));
        if(plan.settlement().collected().signum()>0) { op.setPhase(RETURN_DEDUCT); return Step.next(); }
        if(plan.settlement().refunded().signum()>0) { op.setPhase(RETURN_REFUND); return Step.next(); }
        return finishReturn(ticket,op,plan);
    }

    private Step returnDeduct(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        var result=user.deductDeposit(new WalletDeductRequest(plan.userId(),plan.borrowReference(),
                plan.borrowReference()+":return-deduct",BorrowCreationRules.walletAmount(plan.settlement().collected())));
        plan=plan.deducted(result.transactionId());
        op.setPayload(write(plan));
        if(plan.settlement().refunded().signum()>0) { op.setPhase(RETURN_REFUND); return Step.next(); }
        return finishReturn(ticket,op,plan);
    }

    private Step returnRefund(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        var result=user.releaseDeposit(new WalletReleaseRequest(plan.userId(),plan.borrowReference(),
                plan.borrowReference()+":return-release"));
        verifyRefund(plan.settlement().refunded(),result);
        plan=plan.released(result.transactionId());
        op.setPayload(write(plan));
        return finishReturn(ticket,op,plan);
    }

    private void verifyRefund(BigDecimal expected,WalletReleaseResponse result) {
        // RELEASE không truyền amount; User tự xác định cọc còn giữ, Borrow đối chiếu delta.
        if(!BorrowCreationRules.walletAmount(expected).equals(result.availableDelta()))
            throw error(ErrorCode.WALLET_TRANSACTION_CONFLICT);
    }

    private Step finishReturn(BorrowTicket ticket,BorrowOperation op,Plan plan) {
        var rows=details.findByBorrowTicket_Id(ticket.getId());
        if(!BorrowLifecycleRules.stockItems(rows).equals(plan.stockItems()))
            throw error(ErrorCode.DATA_CONFLICT);
        // Hiện chỉ hỗ trợ GOOD, được kiểm tra toàn bộ trước lúc lập journal.
        for(BorrowDetail row:rows) {
            row.setReturnCondition(ReturnCondition.GOOD);
            row.setDamageFee(BigDecimal.ZERO);
        }
        var s=plan.settlement();
        ticket.setReturnDate(local(plan.occurredAt()));
        ticket.setReturnedBy(plan.actorId());
        ticket.setReturnNote(plan.note());
        ticket.setOverdueDays(s.overdueDays());
        ticket.setOverdueFineAmount(s.overdueFine());
        ticket.setDamageFeeAmount(s.damageFee());
        ticket.setFineAmount(s.fineAmount());
        ticket.setFinePaidAmount(s.collected());
        ticket.setRefundedAmount(s.refunded());
        ticket.setDepositStatus(plan.totalDeposit().signum()==0 ? DepositStatus.NONE :
                s.collected().signum()>0 ? DepositStatus.DEDUCTED : DepositStatus.RELEASED);
        ticket.setStatus(BorrowStatus.RETURNED);
        return done(ticket,op,OperationType.RETURN,plan);
    }

    private Step done(BorrowTicket ticket,BorrowOperation op,OperationType type,Plan plan) {
        op.setOperationState(OperationState.COMPLETED); op.setPhase("DONE");
        // Trả lại kết quả lúc thao tác hoàn thành, không diễn giải theo trạng thái sau này.
        return Step.done(receipt(ticket.getId(),type,plan));
    }

    private Object receipt(Integer id,OperationType type,Plan plan) {
        return switch(type) {
            case APPROVE -> new ApproveBorrowResponse(id,BorrowStatus.APPROVED,plan.actorId(),
                    plan.occurredAt(),plan.note(),plan.occurredAt(),plan.dueDate());
            case REJECT -> new RejectBorrowResponse(id,BorrowStatus.REJECTED,plan.totalDeposit(),
                    plan.actorId(),plan.occurredAt(),plan.note());
            case RETURN -> {
                var s=plan.settlement();
                yield new ReturnBorrowResponse(id,BorrowStatus.RETURNED,plan.occurredAt(),s.overdueDays(),
                        plan.totalDeposit(),s.overdueFine(),s.damageFee(),s.fineAmount(),s.collected(),
                        s.outstanding(),s.refunded());
            }
            default -> throw error(ErrorCode.INVALID_REQUEST);
        };
    }

    private BorrowTicket lockTicket(Integer id) {
        return tickets.lockForCommand(id).orElseThrow(() -> error(ErrorCode.BORROW_TICKET_NOT_FOUND));
    }
    private LocalDateTime local(Instant instant) { return LocalDateTime.ofInstant(instant,zone); }
    private Plan read(BorrowOperation op) { return mapper.readValue(op.getPayload(),Plan.class); }
    private String write(Plan plan) { return mapper.writeValueAsString(plan); }
    private static BusinessException error(ErrorCode code) { return new BusinessException(code); }
}
