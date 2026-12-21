/*
 * FILE: BorrowQueryServiceTests.java
 * VAI TRÒ: Test quyền sở hữu, số phiếu còn mở và thống kê không gọi DB thật.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.repository.*;
import com.library.borrow_service.security.AuthenticatedUser;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import java.math.BigDecimal;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BorrowQueryServiceTests {
    private BorrowTicketRepository tickets;
    private BorrowDetailRepository details;
    private BorrowQueryService service;
    private AuthenticatedUser reader = new AuthenticatedUser(3,"3",Set.of(UserRole.READER),"test");
    @BeforeEach void setup(){
        tickets=mock(BorrowTicketRepository.class);
        details=mock(BorrowDetailRepository.class);
        service=new BorrowQueryService(tickets,details,"Asia/Ho_Chi_Minh");
    }
    private BorrowTicket ticket(int owner){
        var t=new BorrowTicket();
        t.setId(42);t.setUserId(owner);t.setStatus(BorrowStatus.APPROVED);
        t.setDueDate(LocalDateTime.of(2020,1,1,0,0));
        return t;
    }
    @Test void rejectsOtherReadersTicket(){
        when(tickets.findById(42)).thenReturn(Optional.of(ticket(4)));
        assertEquals(ErrorCode.FORBIDDEN,assertThrows(BusinessException.class,()->service.get(42,reader)).getErrorCode());
        verifyNoInteractions(details);
    }
    @Test void ownTicketEffectiveOverdue(){
        when(tickets.findById(42)).thenReturn(Optional.of(ticket(3)));
        when(details.findByBorrowTicket_Id(42)).thenReturn(List.of());
        assertEquals(BorrowStatus.OVERDUE,service.get(42,reader).status());
        assertEquals(Instant.parse("2019-12-31T17:00:00Z"),service.get(42,reader).dueDate());
    }
    @Test void missingTicket(){
        when(tickets.findById(42)).thenReturn(Optional.empty());
        assertEquals(ErrorCode.BORROW_TICKET_NOT_FOUND,assertThrows(BusinessException.class,()->service.get(42,reader)).getErrorCode());
    }
    @Test void adminCountOnlyOpen(){
        when(tickets.countByUserIdAndStatusIn(3,BorrowQueryService.OPEN)).thenReturn(4L);
        assertEquals(4,service.countUnreturned(InternalService.ADMIN,3).count());
        assertEquals(Set.of(BorrowStatus.PENDING,BorrowStatus.APPROVED,BorrowStatus.OVERDUE),BorrowQueryService.OPEN);
    }
    @Test void noUserCount(){
        assertEquals(ErrorCode.FORBIDDEN,assertThrows(BusinessException.class,()->service.countUnreturned(reader,3)).getErrorCode());
        verifyNoInteractions(tickets);
    }
    @Test void readerCannotReadHistoryOfSomeoneElse(){
        assertEquals(ErrorCode.FORBIDDEN,assertThrows(BusinessException.class,()->service.history(reader,4,null,1,20)).getErrorCode());
        verifyNoInteractions(tickets);
    }
    @Test void invalidPagination(){
        assertEquals(ErrorCode.INVALID_REQUEST,assertThrows(BusinessException.class,()->service.myBorrows(reader,null,0,20)).getErrorCode());
    }
    @Test void statsCompatibleWithAdmin(){
        when(tickets.findCreatedTimes(any(),any())).thenReturn(List.of(LocalDateTime.of(2026,12,20,10,35)));
        when(tickets.countVisible()).thenReturn(10L);
        when(tickets.countByStatusIn(BorrowQueryService.OPEN)).thenReturn(4L);
        when(tickets.countEffectiveOverdue(eq(BorrowStatus.OVERDUE),eq(BorrowStatus.APPROVED),any())).thenReturn(2L);
        when(tickets.sumOutstandingConfirmedFine()).thenReturn(BigDecimal.valueOf(5000));
        var data=service.stats(InternalService.ADMIN,Instant.parse("2026-12-20T00:00:00Z"),Instant.parse("2026-12-20T12:00:00Z"),"HOUR");
        assertEquals(10,data.totalTickets());assertEquals(4,data.unreturned());assertEquals(2,data.overdue());
        assertEquals(12,data.byMonth().size());
        assertEquals(BigDecimal.valueOf(5000),data.unpaidFine());
        assertEquals(Instant.parse("2026-12-20T03:00:00Z"),data.series().get(0).start());
    }

    @Test void creatingTicketIsNotPublic(){
        var pending = ticket(3);
        pending.setCreationState(CreationState.CREATING);
        when(tickets.findById(42)).thenReturn(Optional.of(pending));
        assertEquals(ErrorCode.BORROW_TICKET_NOT_FOUND,assertThrows(BusinessException.class,
                () -> service.get(42,reader)).getErrorCode());
        verifyNoInteractions(details);
    }
}
