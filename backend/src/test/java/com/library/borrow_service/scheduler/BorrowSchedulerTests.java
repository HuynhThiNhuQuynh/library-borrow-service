/* FILE: BorrowSchedulerTests.java - Kiểm thử lịch đánh dấu quá hạn và replay journal.
 * Mock repository/service, không bật lịch chạy nền và không gọi ví/kho thật.
 */
package com.library.borrow_service.scheduler;

import com.library.borrow_service.enums.*;
import com.library.borrow_service.repository.*;
import com.library.borrow_service.service.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import java.time.*;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BorrowSchedulerTests {
    @Test void overdueOnlyUpdatesApprovedWithVietnamTime() {
        var tickets = mock(BorrowTicketRepository.class);
        var scheduler = new OverdueScheduler(tickets, "Asia/Ho_Chi_Minh");
        var zone = ZoneId.of("Asia/Ho_Chi_Minh");
        LocalDateTime start = LocalDateTime.now(zone);
        scheduler.markOverdue();
        var time = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(tickets).markOverdue(eq(BorrowStatus.APPROVED), eq(BorrowStatus.OVERDUE), time.capture());
        assertFalse(time.getValue().isBefore(start));
        assertFalse(time.getValue().isAfter(LocalDateTime.now(zone)));
        verifyNoMoreInteractions(tickets);
    }

    @Test void createRetriesOnlyRecoverableJournalAndContinuesAfterOneFailure() {
        var operations = mock(BorrowOperationRepository.class);
        var creation = mock(BorrowCreationService.class);
        when(operations.recoverable(eq(OperationType.CREATE),
                eq(Set.of(OperationState.RUNNING, OperationState.RETRY_REQUIRED)),
                any(Instant.class),any(Instant.class),eq(20),eq(PageRequest.of(0,20))))
                .thenReturn(List.of(1,2));
        doThrow(new IllegalStateException("mock")).when(creation).resume(1);
        new BorrowCreationRecoveryScheduler(operations, creation).retry();
        verify(creation).resume(1);
        verify(creation).resume(2);
        verifyNoMoreInteractions(creation);
    }

    @Test void lifecycleRetriesApproveRejectReturnIndependently() {
        var operations = mock(BorrowOperationRepository.class);
        var lifecycle = mock(BorrowLifecycleService.class);
        for (OperationType type : List.of(OperationType.APPROVE, OperationType.REJECT, OperationType.RETURN)) {
            when(operations.recoverable(eq(type),
                    eq(Set.of(OperationState.RUNNING, OperationState.RETRY_REQUIRED)),
                    any(Instant.class),any(Instant.class),eq(20),eq(PageRequest.of(0,20))))
                    .thenReturn(List.of(type.ordinal()+1));
        }
        doThrow(new IllegalStateException("mock")).when(lifecycle).resume(OperationType.APPROVE.ordinal()+1,OperationType.APPROVE);
        new BorrowLifecycleRecoveryScheduler(operations, lifecycle).retry();
        for (OperationType type : List.of(OperationType.APPROVE, OperationType.REJECT, OperationType.RETURN))
            verify(lifecycle).resume(type.ordinal()+1,type);
        verifyNoMoreInteractions(lifecycle);
    }
}
