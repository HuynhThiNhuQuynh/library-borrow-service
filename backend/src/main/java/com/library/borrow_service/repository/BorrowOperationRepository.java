/* FILE: BorrowOperationRepository.java - Khóa nhật ký và tìm tác vụ cần phục hồi. */
package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowOperation;
import com.library.borrow_service.enums.OperationState;
import com.library.borrow_service.enums.OperationType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface BorrowOperationRepository extends JpaRepository<BorrowOperation, Long> {
    Optional<BorrowOperation> findByBorrowTicketIdAndOperationType(Integer ticketId, OperationType type);
    boolean existsByBorrowTicketIdAndOperationStateIn(Integer ticketId, Collection<OperationState> states);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from BorrowOperation o where o.borrowTicketId = :ticketId and o.operationType = :type")
    Optional<BorrowOperation> lockForStep(@Param("ticketId") Integer ticketId, @Param("type") OperationType type);

    @Query("select o.borrowTicketId from BorrowOperation o where o.operationType = :type and o.operationState in :states " +
            "and (o.nextRetryAt is null or o.nextRetryAt <= :now) and o.updatedAt <= :staleBefore " +
            "and o.attemptCount < :attemptLimit order by o.updatedAt, o.id")
    List<Integer> recoverable(@Param("type") OperationType type, @Param("states") Collection<OperationState> states,
            @Param("now") Instant now, @Param("staleBefore") Instant staleBefore,
            @Param("attemptLimit") int attemptLimit, Pageable pageable);
}
