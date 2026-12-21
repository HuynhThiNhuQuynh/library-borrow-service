/*
 * FILE: BorrowCreationRecoveryScheduler.java
 * VAI TRÒ: Replay thao tác CREATE đã lưu nếu mất phản hồi/crash.
 * Mặc định TẮT khi chưa kiểm thử idempotency với Book/User thật.
 * Bật bằng borrow.create.recovery.enabled=true sau tích hợp.
 */
package com.library.borrow_service.scheduler;

import com.library.borrow_service.enums.OperationState;
import com.library.borrow_service.enums.OperationType;
import com.library.borrow_service.repository.BorrowOperationRepository;
import com.library.borrow_service.service.BorrowCreationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.Set;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "borrow.create.recovery.enabled", havingValue = "true")
public class BorrowCreationRecoveryScheduler {
    private static final Logger log = LoggerFactory.getLogger(BorrowCreationRecoveryScheduler.class);
    private final BorrowOperationRepository operations;
    private final BorrowCreationService creation;

    public BorrowCreationRecoveryScheduler(BorrowOperationRepository operations, BorrowCreationService creation) {
        this.operations = operations;
        this.creation = creation;
    }
    @Scheduled(fixedDelayString = "${borrow.create.recovery.interval-ms:30000}")
    public void retry() {
        Instant now = Instant.now();
        // Tránh đua với request đang chạy; mọi bước vẫn khóa DB khi thực hiện.
        for (Integer id : operations.recoverable(OperationType.CREATE,
                Set.of(OperationState.RUNNING, OperationState.RETRY_REQUIRED),
                now, now.minusSeconds(30), 20, PageRequest.of(0, 20))) {
            try { creation.resume(id); }
            catch (RuntimeException ex) {
                log.warn("CREATE recovery ticket {} not completed: {}", id, ex.getClass().getSimpleName());
            }
        }
    }
}
