/*
 * FILE: BorrowCreationServiceTests.java - Test điều phối CREATE bằng mock.
 * Không gọi User/Book/Admin thật; không tạo phiếu/cọc thật.
 * Mock repository giữ cùng entity trong bộ nhớ để kiểm tra phase và replay.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.client.admin.*;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class BorrowCreationServiceTests {
    private BorrowTicketRepository tickets;
    private BorrowDetailRepository details;
    private BorrowOperationRepository ops;
    private AdminServiceClient admin;
    private UserServiceClient user;
    private BookServiceClient book;
    private BorrowCreationService service;

    private BorrowTicket ticket;
    private BorrowOperation operation;
    private final List<BorrowDetail> rows = new ArrayList<>();
    private final AuthenticatedUser reader = new AuthenticatedUser(3, "3", Set.of(UserRole.READER), "session");
    private final CreateBorrowRequest request = new CreateBorrowRequest(null, null, null, List.of(new BorrowItemRequest(7, 2)));

    @BeforeEach void setup() {
        tickets = mock(BorrowTicketRepository.class); details = mock(BorrowDetailRepository.class);
        ops = mock(BorrowOperationRepository.class); admin = mock(AdminServiceClient.class);
        user = mock(UserServiceClient.class); book = mock(BookServiceClient.class);
        var tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenAnswer(inv -> new SimpleTransactionStatus());
        service = new BorrowCreationService(tickets, details, ops, admin, book, user, mock(JdbcTemplate.class),
                tx, new ObjectMapper(), "Asia/Ho_Chi_Minh");

        when(tickets.findByUserIdAndCreateRequestKey(eq(3), anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(1);
            return ticket != null && key.equals(ticket.getCreateRequestKey()) ? Optional.of(ticket) : Optional.empty();
        });
        when(tickets.saveAndFlush(any(BorrowTicket.class))).thenAnswer(inv -> {
            ticket = inv.getArgument(0); ticket.setId(42); return ticket;
        });
        when(tickets.findById(42)).thenAnswer(inv -> Optional.ofNullable(ticket));
        when(details.saveAll(anyList())).thenAnswer(inv -> {
            List<BorrowDetail> list = inv.getArgument(0); rows.addAll(list); return list;
        });
        when(details.findByBorrowTicket_Id(42)).thenReturn(rows);
        when(ops.save(any(BorrowOperation.class))).thenAnswer(inv -> {
            operation = inv.getArgument(0); return operation;
        });
        when(ops.lockForStep(42, OperationType.CREATE)).thenAnswer(inv -> Optional.ofNullable(operation));

        when(user.getUserStatus(3)).thenReturn(new UserStatusResponse(3, "reader", "Reader", "ACTIVE",
                List.of("READER"), MembershipTier.VIP, null));
        when(admin.getPackage(MembershipTier.VIP)).thenReturn(new MembershipPackageResponse(1, MembershipTier.VIP,
                5, 14, new BigDecimal("50"), new BigDecimal("10000"), 2));
        when(book.getBook(7)).thenReturn(new BookInfo(7,"ACTIVE",4,1L,BigDecimal.ZERO,
                new BigDecimal("50000"),"Test title"));
        // Giá giữ kho khác giá GET: phải dùng snapshot do reserve trả về.
        when(book.reserveStock(any())).thenReturn(new ReserveResponse(9,"HELD",null,
                List.of(new ReservedItem(7,2,BigDecimal.ZERO,new BigDecimal("60000"),2L))));
        when(user.holdDeposit(any())).thenReturn(new WalletHoldResponse(12L,"-60000","60000"));
        when(book.releaseStock(any())).thenReturn(new ReleaseResponse(9,"RELEASED",List.of(new ReleasedItem(7,2))));
    }

    @Test void createUsesReservationPriceAndPolicy() {
        var result = service.create(reader,request,"key-1");
        assertEquals(42,result.ticketId());
        assertEquals(BorrowStatus.PENDING,result.status());
        assertEquals(0,new BigDecimal("120000").compareTo(result.originalDeposit()));
        assertEquals(0,new BigDecimal("60000").compareTo(result.lockedDepositAmount()));
        assertEquals(14,ticket.getBorrowDays());
        assertEquals(9,ticket.getReservationId());
        assertEquals(CreationState.READY,ticket.getCreationState());
        assertEquals(DepositStatus.HOLDING,ticket.getDepositStatus());
        assertEquals(OperationState.COMPLETED,operation.getOperationState());
        assertEquals(0,new BigDecimal("60000").compareTo(rows.get(0).getUnitDepositPrice()));
        verify(user).holdDeposit(new WalletHoldRequest(3,ticket.getBorrowReference(),
                ticket.getBorrowReference()+":hold","60000"));
    }

    @Test void sameKeyDoesNotReserveOrHoldTwice() {
        var first = service.create(reader,request,"key-1");
        assertEquals(first,service.create(reader,request,"key-1"));
        verify(book,times(1)).reserveStock(any());
        verify(user,times(1)).holdDeposit(any());
        assertEquals(ErrorCode.DATA_CONFLICT,assertThrows(BusinessException.class,
                () -> service.create(reader,new CreateBorrowRequest(null,7,null,request.items()),"key-1")).getErrorCode());
    }

    @Test void walletTimeoutRetriesExactKeyAndDoesNotReleaseStock() {
        when(user.holdDeposit(any())).thenThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE))
                .thenReturn(new WalletHoldResponse(12L,"-60000","60000"));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE,assertThrows(BusinessException.class,
                () -> service.create(reader,request,"key-1")).getErrorCode());
        assertEquals(CreationState.CREATING,ticket.getCreationState());
        assertEquals(OperationState.RETRY_REQUIRED,operation.getOperationState());
        assertEquals(BorrowCreationService.HOLD,operation.getPhase());
        verify(book,never()).releaseStock(any());
        assertEquals(42,service.create(reader,request,"key-1").ticketId());
        verify(book,times(1)).reserveStock(any());
        ArgumentCaptor<WalletHoldRequest> captor = ArgumentCaptor.forClass(WalletHoldRequest.class);
        verify(user,times(2)).holdDeposit(captor.capture());
        assertEquals(captor.getAllValues().get(0),captor.getAllValues().get(1));
    }

    @Test void reserveTimeoutReusesOriginalRequestAndVersion() {
        var reserve = new ReserveResponse(9,"HELD",null,List.of(
                new ReservedItem(7,2,BigDecimal.ZERO,new BigDecimal("60000"),2L)));
        when(book.reserveStock(any())).thenThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE))
                .thenReturn(reserve);
        assertThrows(BusinessException.class, () -> service.create(reader,request,"key-1"));
        assertEquals(BorrowCreationService.RESERVE,operation.getPhase());
        verify(user,never()).holdDeposit(any());
        service.create(reader,request,"key-1");
        ArgumentCaptor<ReserveRequest> captor = ArgumentCaptor.forClass(ReserveRequest.class);
        verify(book,times(2)).reserveStock(captor.capture());
        assertEquals(captor.getAllValues().get(0),captor.getAllValues().get(1));
        assertEquals(1L,captor.getValue().items().get(0).version());
    }

    @Test void insufficientDepositCompensatesStock() {
        when(user.holdDeposit(any())).thenThrow(new BusinessException(ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE));
        assertEquals(ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE,assertThrows(BusinessException.class,
                () -> service.create(reader,request,"key-1")).getErrorCode());
        verify(book).releaseStock(new ReleaseRequest(9,"BORROW_CREATE_FAILED"));
        verify(user,never()).releaseDeposit(any());
        assertEquals(CreationState.FAILED,ticket.getCreationState());
        assertEquals(OperationState.FAILED,operation.getOperationState());
    }

    @Test void failedCompensationCanResumeWithoutHoldingAgain() {
        when(user.holdDeposit(any())).thenThrow(new BusinessException(ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE));
        when(book.releaseStock(any())).thenThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE))
                .thenReturn(new ReleaseResponse(9,"RELEASED",List.of(new ReleasedItem(7,2))));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE,assertThrows(BusinessException.class,
                () -> service.create(reader,request,"key-1")).getErrorCode());
        assertEquals(BorrowCreationService.RELEASE_STOCK,operation.getPhase());
        assertEquals(ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE,assertThrows(BusinessException.class,
                () -> service.create(reader,request,"key-1")).getErrorCode());
        verify(user,times(1)).holdDeposit(any());
        verify(book,times(2)).releaseStock(any());
        assertEquals(CreationState.FAILED,ticket.getCreationState());
    }

    @Test void zeroDepositDoesNotCallWallet() {
        when(admin.getPackage(MembershipTier.VIP)).thenReturn(new MembershipPackageResponse(1,MembershipTier.VIP,
                5,14,new BigDecimal("100"),BigDecimal.ZERO,2));
        var result=service.create(reader,request,"key-1");
        assertEquals(0,result.lockedDepositAmount().signum());
        assertEquals(DepositStatus.NONE,ticket.getDepositStatus());
        verify(user,never()).holdDeposit(any());
    }

    @Test void expiredReservationDoesNotHoldDeposit() {
        when(book.reserveStock(any())).thenReturn(new ReserveResponse(9,"HELD",Instant.now().minusSeconds(5),
                List.of(new ReservedItem(7,2,BigDecimal.ZERO,new BigDecimal("60000"),2L))));
        assertEquals(ErrorCode.DATA_CONFLICT,assertThrows(BusinessException.class,
                () -> service.create(reader,request,"key-1")).getErrorCode());
        verify(user,never()).holdDeposit(any());
        verify(book).releaseStock(any());
        assertEquals(CreationState.FAILED,ticket.getCreationState());
    }

    @Test void existingCopiesPreventExceedingLimit() {
        when(details.countOpenCopies(3,BorrowQueryService.OPEN)).thenReturn(4L);
        assertEquals(ErrorCode.BORROW_LIMIT_EXCEEDED,assertThrows(BusinessException.class,
                () -> service.create(reader,request,"key-1")).getErrorCode());
        verify(book,never()).reserveStock(any()); verify(user,never()).holdDeposit(any());
    }

    @Test void overduePreventsNewBorrow() {
        when(tickets.countUserEffectiveOverdue(eq(3),eq(BorrowStatus.OVERDUE),eq(BorrowStatus.APPROVED),any()))
                .thenReturn(1L);
        assertEquals(ErrorCode.OVERDUE_BORROW_EXISTS,assertThrows(BusinessException.class,
                () -> service.create(reader,request,"key-1")).getErrorCode());
        verify(book,never()).reserveStock(any());
    }
}
