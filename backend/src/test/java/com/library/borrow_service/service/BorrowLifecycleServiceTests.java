/* FILE: BorrowLifecycleServiceTests.java - Điều phối đợt 3 với mock, không ghi ví/kho thật. */
package com.library.borrow_service.service;

import com.library.borrow_service.client.book.BookServiceClient;
import com.library.borrow_service.client.book.BookStockContracts.*;
import com.library.borrow_service.client.user.*;
import com.library.borrow_service.dto.request.*;
import com.library.borrow_service.entity.*;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.repository.*;
import com.library.borrow_service.security.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BorrowLifecycleServiceTests {
    private BorrowTicket ticket;
    private BorrowDetail row;
    private BorrowOperationRepository ops;
    private BookServiceClient book;
    private UserServiceClient user;
    private BorrowLifecycleService service;
    private final Map<OperationType,BorrowOperation> journal=new EnumMap<>(OperationType.class);
    private final AuthenticatedUser staff=new AuthenticatedUser(2,"2",Set.of(UserRole.LIBRARIAN),"staff");
    private final AuthenticatedUser reader=new AuthenticatedUser(3,"3",Set.of(UserRole.READER),"reader");
    private final ZoneId zone=ZoneId.of("Asia/Ho_Chi_Minh");
    private final ReturnBorrowRequest request=new ReturnBorrowRequest("Sách nguyên vẹn",List.of(
            new ReturnItemConditionRequest(7,ReturnCondition.GOOD,BigDecimal.ZERO)));

    @BeforeEach void setup() {
        var tickets=mock(BorrowTicketRepository.class);
        var details=mock(BorrowDetailRepository.class);
        ops=mock(BorrowOperationRepository.class); book=mock(BookServiceClient.class); user=mock(UserServiceClient.class);
        var tx=mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenAnswer(inv->new SimpleTransactionStatus());
        service=new BorrowLifecycleService(tickets,details,ops,book,user,new ObjectMapper(),tx,zone.getId());

        ticket=new BorrowTicket();
        ticket.setId(42); ticket.setUserId(3); ticket.setCreationState(CreationState.READY);
        ticket.setStatus(BorrowStatus.PENDING); ticket.setReservationId(9); ticket.setBorrowReference("borrow-test-42");
        ticket.setBorrowDays(14); ticket.setDepositStatus(DepositStatus.HOLDING);
        ticket.setTotalDepositAmount(BigDecimal.valueOf(150000)); ticket.setOverdueFinePerDay(BigDecimal.valueOf(10000));
        ticket.setDueDate(LocalDateTime.now(zone).plusDays(14));
        row=new BorrowDetail(); row.setBookId(7); row.setQuantity(2); row.setBorrowTicket(ticket);
        when(tickets.lockForCommand(42)).thenReturn(Optional.of(ticket));
        when(details.findByBorrowTicket_Id(42)).thenReturn(List.of(row));

        when(ops.findByBorrowTicketIdAndOperationType(eq(42),any(OperationType.class)))
                .thenAnswer(inv->Optional.ofNullable(journal.get((OperationType)inv.getArgument(1))));
        when(ops.lockForStep(eq(42),any(OperationType.class)))
                .thenAnswer(inv->Optional.ofNullable(journal.get((OperationType)inv.getArgument(1))));
        when(ops.existsByBorrowTicketIdAndOperationStateIn(eq(42),anyCollection()))
                .thenAnswer(inv->journal.values().stream().anyMatch(o->Set.of(OperationState.RUNNING,
                        OperationState.RETRY_REQUIRED).contains(o.getOperationState())));
        when(ops.save(any(BorrowOperation.class))).thenAnswer(inv->{
            BorrowOperation op=inv.getArgument(0);journal.put(op.getOperationType(),op);return op;
        });
        when(book.applyStock(any())).thenAnswer(inv->{
            ApplyRequest r=inv.getArgument(0); boolean borrow=r.transactionType()==TransactionType.BORROW;
            return new ApplyResponse(42,r.transactionType(),r.reservationId(),borrow?"COMMITTED":"RETURNED",
                    List.of(new AppliedItem(7,borrow?-2:2,4,0,4,2L)));
        });
        when(book.releaseStock(any())).thenReturn(new ReleaseResponse(9,"RELEASED",List.of(new ReleasedItem(7,2))));
        when(user.releaseDeposit(any())).thenReturn(new WalletReleaseResponse(10L,"150000","-150000"));
        when(user.deductDeposit(any())).thenAnswer(inv->{
            WalletDeductRequest req=inv.getArgument(0);
            return new WalletDeductResponse(11L,"0","-"+req.amount());
        });
    }

    void approvedWithDue(LocalDateTime due) {
        ticket.setStatus(BorrowStatus.APPROVED); ticket.setApprovedAt(due.minusDays(14));
        ticket.setApprovedBy(2); ticket.setDueDate(due);
    }

    @Test void approveCommitsStockAndResetsDates() {
        var result=service.approve(staff,42,new ApproveBorrowRequest("Đã giao"));
        assertEquals(BorrowStatus.APPROVED,ticket.getStatus());
        assertEquals(2,ticket.getApprovedBy());
        assertEquals(result.approvedAt().plus(14,ChronoUnit.DAYS),result.dueDate());
        assertEquals(OperationState.COMPLETED,journal.get(OperationType.APPROVE).getOperationState());
        verify(book).applyStock(new ApplyRequest(42,TransactionType.BORROW,9,List.of(new StockItem(7,2)),"Đã giao"));
        verifyNoInteractions(user);
        assertEquals(result,service.approve(staff,42,new ApproveBorrowRequest("Đã giao")));
        verify(book,times(1)).applyStock(any());
    }

    @Test void approveConflictAllowsReject() {
        doThrow(new BusinessException(ErrorCode.DATA_CONFLICT))
        .when(book).applyStock(any());
        assertEquals(ErrorCode.DATA_CONFLICT,assertThrows(BusinessException.class,
                ()->service.approve(staff,42,new ApproveBorrowRequest(null))).getErrorCode());
        assertEquals(BorrowStatus.PENDING,ticket.getStatus());
        assertEquals(OperationState.FAILED,journal.get(OperationType.APPROVE).getOperationState());
        service.reject(staff,42,new RejectBorrowRequest("Reservation hết hạn"));
        assertEquals(BorrowStatus.REJECTED,ticket.getStatus());
    }

    @Test
    void ambiguousApproveBlocksOppositeActionAndRetriesSamePayload() {
        var applied = new ApplyResponse(
                42, TransactionType.BORROW, 9, "COMMITTED",
                List.of(new AppliedItem(7, -2, 4, 0, 4, 2L))
        );

        doThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE))
                .doReturn(applied)
                .when(book).applyStock(any());

        assertEquals(ErrorCode.SERVICE_UNAVAILABLE,
                assertThrows(BusinessException.class,
                        () -> service.approve(staff, 42,
                                new ApproveBorrowRequest(null)))
                        .getErrorCode());

        assertEquals(ErrorCode.DATA_CONFLICT,
                assertThrows(BusinessException.class,
                        () -> service.reject(staff, 42,
                                new RejectBorrowRequest("Không giao")))
                        .getErrorCode());

        verify(book, never()).releaseStock(any());

        service.approve(staff, 42, new ApproveBorrowRequest(null));

        var captor = ArgumentCaptor.forClass(ApplyRequest.class);

        verify(book, times(2)).applyStock(captor.capture());

        assertEquals(
                captor.getAllValues().get(0),
                captor.getAllValues().get(1)
        );
    }

    @Test void rejectReleasesStockThenFullDeposit() {
        var result=service.reject(staff,42,new RejectBorrowRequest("Không giao"));
        assertEquals(0,BigDecimal.valueOf(150000).compareTo(result.refundedAmount()));
        assertEquals(BorrowStatus.REJECTED,ticket.getStatus());
        assertEquals(DepositStatus.RELEASED,ticket.getDepositStatus());
        var order=inOrder(book,user);
        order.verify(book).releaseStock(new ReleaseRequest(9,"Không giao"));
        order.verify(user).releaseDeposit(new WalletReleaseRequest(3,"borrow-test-42","borrow-test-42:reject-release"));
        assertEquals(result,service.reject(staff,42,new RejectBorrowRequest("Không giao")));
        verify(user,times(1)).releaseDeposit(any());
    }

    @Test void rejectWalletTimeoutDoesNotReleaseStockAgain() {
        when(user.releaseDeposit(any())).thenThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE))
                .thenReturn(new WalletReleaseResponse(10L,"150000","-150000"));
        assertThrows(BusinessException.class,()->service.reject(staff,42,new RejectBorrowRequest("Không giao")));
        assertEquals(BorrowLifecycleService.REJECT_REFUND,journal.get(OperationType.REJECT).getPhase());
        assertEquals(BorrowStatus.PENDING,ticket.getStatus());
        service.reject(staff,42,new RejectBorrowRequest("Không giao"));
        verify(book,times(1)).releaseStock(any()); verify(user,times(2)).releaseDeposit(any());
    }

    @Test void returnOverdueDeductsThenRefunds() {
        approvedWithDue(LocalDateTime.now(zone).minusHours(1));
        when(user.releaseDeposit(any())).thenReturn(new WalletReleaseResponse(10L,"140000","-140000"));
        var result=service.returnBorrow(staff,42,request);
        assertEquals(1,result.overdueDays());
        assertEquals(0,BigDecimal.valueOf(10000).compareTo(result.fineAmount()));
        assertEquals(0,BigDecimal.valueOf(140000).compareTo(result.refundedAmount()));
        assertEquals(0,result.outstandingAmount().signum());
        assertEquals(BorrowStatus.RETURNED,ticket.getStatus()); assertEquals(DepositStatus.DEDUCTED,ticket.getDepositStatus());
        assertEquals(ReturnCondition.GOOD,row.getReturnCondition());
        var order=inOrder(book,user);
        order.verify(book).applyStock(new ApplyRequest(42,TransactionType.RETURN,null,List.of(new StockItem(7,2)),request.returnNote()));
        order.verify(user).deductDeposit(new WalletDeductRequest(3,"borrow-test-42","borrow-test-42:return-deduct","10000"));
        order.verify(user).releaseDeposit(new WalletReleaseRequest(3,"borrow-test-42","borrow-test-42:return-release"));
        assertEquals(result,service.returnBorrow(staff,42,request));
        verify(user,times(1)).deductDeposit(any());
    }

    @Test void onTimeReturnRefundsAllWithoutDeduct() {
        approvedWithDue(LocalDateTime.now(zone).plusDays(1));
        var result=service.returnBorrow(staff,42,request);
        assertEquals(0,result.overdueDays()); assertEquals(0,result.fineAmount().signum());
        assertEquals(0,BigDecimal.valueOf(150000).compareTo(result.refundedAmount()));
        verify(user,never()).deductDeposit(any()); verify(user).releaseDeposit(any());
    }

    @Test void fineExceedsDepositNeverDebitsOutsideHold() {
        approvedWithDue(LocalDateTime.now(zone).minusHours(25));
        ticket.setTotalDepositAmount(BigDecimal.valueOf(5000));
        var result=service.returnBorrow(staff,42,request);
        assertEquals(0,BigDecimal.valueOf(20000).compareTo(result.fineAmount()));
        assertEquals(0,BigDecimal.valueOf(5000).compareTo(result.collectedAmount()));
        assertEquals(0,BigDecimal.valueOf(15000).compareTo(result.outstandingAmount()));
        assertEquals(0,result.refundedAmount().signum());
        verify(user).deductDeposit(new WalletDeductRequest(3,"borrow-test-42","borrow-test-42:return-deduct","5000"));
        verify(user,never()).releaseDeposit(any());
    }

    @Test void zeroDepositRecordsUnpaidFineWithoutWalletWrite() {
        approvedWithDue(LocalDateTime.now(zone).minusHours(1));
        ticket.setTotalDepositAmount(BigDecimal.ZERO); ticket.setDepositStatus(DepositStatus.NONE);
        var result=service.returnBorrow(staff,42,request);
        assertEquals(0,BigDecimal.valueOf(10000).compareTo(result.outstandingAmount()));
        assertEquals(DepositStatus.NONE,ticket.getDepositStatus());
        verifyNoInteractions(user);
    }

    @Test void returnRefundTimeoutDoesNotApplyStockOrDeductAgain() {
        approvedWithDue(LocalDateTime.now(zone).minusHours(1));
        when(user.releaseDeposit(any())).thenThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE))
                .thenReturn(new WalletReleaseResponse(10L,"140000","-140000"));
        assertThrows(BusinessException.class,()->service.returnBorrow(staff,42,request));
        assertEquals(BorrowStatus.APPROVED,ticket.getStatus());
        assertEquals(BorrowLifecycleService.RETURN_REFUND,journal.get(OperationType.RETURN).getPhase());
        assertEquals(BorrowStatus.RETURNED,service.returnBorrow(staff,42,request).status());
        verify(book,times(1)).applyStock(any()); verify(user,times(1)).deductDeposit(any());
        verify(user,times(2)).releaseDeposit(any());
    }

    @Test void changedPayloadConflictsEvenAfterSuccess() {
        service.approve(staff,42,new ApproveBorrowRequest("A"));
        assertEquals(ErrorCode.DATA_CONFLICT,assertThrows(BusinessException.class,
                ()->service.approve(staff,42,new ApproveBorrowRequest("B"))).getErrorCode());
    }

    @Test void legacyAndWrongRoleNeverWriteRemote() {
        ticket.setCreationState(CreationState.LEGACY);
        assertEquals(ErrorCode.INVALID_BORROW_STATUS,assertThrows(BusinessException.class,
                ()->service.approve(staff,42,new ApproveBorrowRequest(null))).getErrorCode());
        assertEquals(ErrorCode.FORBIDDEN,assertThrows(BusinessException.class,
                ()->service.approve(reader,42,new ApproveBorrowRequest(null))).getErrorCode());
        verifyNoInteractions(book,user);
    }

    @Test void damagedOrMissingBookRejectedBeforeRemote() {
        approvedWithDue(LocalDateTime.now(zone).plusDays(1));
        for(var condition:List.of(ReturnCondition.DAMAGED,ReturnCondition.LOST)) {
            var bad=new ReturnBorrowRequest(null,List.of(new ReturnItemConditionRequest(7,condition,BigDecimal.ZERO)));
            assertEquals(ErrorCode.INVALID_REQUEST,assertThrows(BusinessException.class,
                    ()->service.returnBorrow(staff,42,bad)).getErrorCode());
        }
        var missing=new ReturnBorrowRequest(null,List.of(new ReturnItemConditionRequest(8,ReturnCondition.GOOD,BigDecimal.ZERO)));
        assertEquals(ErrorCode.INVALID_REQUEST,assertThrows(BusinessException.class,
                ()->service.returnBorrow(staff,42,missing)).getErrorCode());
        verifyNoInteractions(book,user);
    }
}
