/*
 * FILE: OverdueScheduler.java
 * VAI TRÒ: Chuyển APPROVED quá hạn thành OVERDUE bằng cập nhật có điều kiện.
 * Chưa tự tính/khấu trừ tiền phạt; bật sau khi nghiệp vụ ghi được tích hợp.
 */
package com.library.borrow_service.scheduler;

import com.library.borrow_service.enums.BorrowStatus;
import com.library.borrow_service.repository.BorrowTicketRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Component
@EnableScheduling
@ConditionalOnProperty(name="borrow.overdue.enabled", havingValue="true")
public class OverdueScheduler {
    private final BorrowTicketRepository tickets;
    private final ZoneId zone;
    public OverdueScheduler(BorrowTicketRepository tickets,
                           @Value("${borrow.time-zone:Asia/Ho_Chi_Minh}") String zone) {
        this.tickets = tickets;
        this.zone = ZoneId.of(zone);
    }

    @Scheduled(fixedDelayString="${borrow.overdue.interval-ms:60000}")
    @Transactional
    public void markOverdue() {
        tickets.markOverdue(BorrowStatus.APPROVED, BorrowStatus.OVERDUE, LocalDateTime.now(zone));
    }
}
