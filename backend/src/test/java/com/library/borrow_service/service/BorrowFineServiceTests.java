/* FILE: BorrowFineServiceTests.java - Kiểm tra số tiền, khoảng thời gian và quyền service.
 * Các kiểm thử thuần mock, không kết nối PostgreSQL hoặc service thật.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.repository.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BorrowFineServiceTests {
    private final BorrowTicketRepository tickets = mock(BorrowTicketRepository.class);
    private final BorrowFineReportRepository reports = mock(BorrowFineReportRepository.class);
    private final BorrowFineService service = new BorrowFineService(tickets,reports,"Asia/Ho_Chi_Minh");

    @Test void emptyReportReturnsZeroTotals() {
        LocalDate from = LocalDate.of(2026,12,1), to = from.plusDays(30);
        when(reports.totalsByReturnDay(from.atStartOfDay(),to.plusDays(1).atStartOfDay())).thenReturn(List.of());
        var stats = service.stats(InternalService.ADMIN,from,to,"MONTH");
        assertEquals(0,stats.summary().totalFinedTickets());
        assertEquals(BigDecimal.ZERO,stats.summary().totalFineAmount());
        assertEquals(BigDecimal.ZERO,stats.summary().totalFineOutstanding());
        assertTrue(stats.breakdown().isEmpty());
        verifyNoInteractions(tickets);
    }

    @Test void layerServiceRejectsNonAdminServiceAndNoPrincipal() {
        LocalDate now = LocalDate.now();
        for (Object principal : new Object[]{null, InternalService.USER, InternalService.BOOK, UserRole.ADMIN}) {
            assertEquals(ErrorCode.FORBIDDEN, assertThrows(BusinessException.class,
                    () -> service.detail(principal,1)).getErrorCode());
            assertEquals(ErrorCode.FORBIDDEN, assertThrows(BusinessException.class,
                    () -> service.list(principal,null,null,null,1,20)).getErrorCode());
            assertEquals(ErrorCode.FORBIDDEN, assertThrows(BusinessException.class,
                    () -> service.stats(principal,now,now,"DAY")).getErrorCode());
        }
        verifyNoInteractions(tickets,reports);
    }

    @Test void fineStatusDistinguishesAllFourStates() {
        assertEquals(FineStatus.NONE,FineStatus.from(BigDecimal.ZERO,BigDecimal.ZERO));
        assertEquals(FineStatus.UNPAID,FineStatus.from(BigDecimal.TEN,BigDecimal.ZERO));
        assertEquals(FineStatus.PARTIAL,FineStatus.from(BigDecimal.TEN,BigDecimal.ONE));
        assertEquals(FineStatus.PAID,FineStatus.from(BigDecimal.TEN,new BigDecimal("10.00")));
    }
}
