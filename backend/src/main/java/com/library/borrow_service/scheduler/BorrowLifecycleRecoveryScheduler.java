/* FILE: BorrowLifecycleRecoveryScheduler.java - Replay journal đợt 3.
 * Mặc định tắt; chỉ kích hoạt sau khi kiểm thử idempotency với service thật.
 */
package com.library.borrow_service.scheduler;

import com.library.borrow_service.enums.*;
import com.library.borrow_service.repository.BorrowOperationRepository;
import com.library.borrow_service.service.BorrowLifecycleService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.List;
import java.util.Set;

@Component
@EnableScheduling
@ConditionalOnProperty(name="borrow.lifecycle.recovery.enabled",havingValue="true")
public class BorrowLifecycleRecoveryScheduler {
    private static final Logger log=LoggerFactory.getLogger(BorrowLifecycleRecoveryScheduler.class);
    private final BorrowOperationRepository operations;
    private final BorrowLifecycleService lifecycle;
    public BorrowLifecycleRecoveryScheduler(BorrowOperationRepository operations,BorrowLifecycleService lifecycle) {
        this.operations=operations; this.lifecycle=lifecycle;
    }
    @Scheduled(fixedDelayString="${borrow.lifecycle.recovery.interval-ms:30000}")
    public void retry() {
        Instant now=Instant.now();
        for(OperationType type:List.of(OperationType.APPROVE,OperationType.REJECT,OperationType.RETURN)) {
            for(Integer id:operations.recoverable(type,Set.of(OperationState.RUNNING,OperationState.RETRY_REQUIRED),
                    now,now.minusSeconds(30),20,PageRequest.of(0,20))) {
                try { lifecycle.resume(id,type); }
                catch(RuntimeException ex) { log.warn("Recovery {} ticket {} not completed: {}",type,id,ex.getClass().getSimpleName()); }
            }
        }
    }
}
