/*
 * FILE: BorrowSettlementRepositoryTests.java
 * Kiểm tra constraint RETURNED và tổng phạt còn thiếu trên PostgreSQL V2.
 * Test rollback các dữ liệu thêm mới, không gọi các service thật.
 */
package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowTicket;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.security.JwtTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class BorrowSettlementRepositoryTests extends JwtTestSupport {
    @Autowired BorrowTicketRepository tickets;
    private BigDecimal sum() {
        BigDecimal v=tickets.sumOutstandingConfirmedFine();
        return v==null ? BigDecimal.ZERO : v;
    }
    @Test void confirmedOutstandingIsIncludedButLegacyIsExcluded() {
        BigDecimal before=sum();
        LocalDateTime now=LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        var t=new BorrowTicket();
        t.setUserId(1_987_654_321); t.setBorrowDate(now.minusDays(16)); t.setDueDate(now.minusHours(25));
        t.setCreationState(CreationState.READY); t.setReservationId(1_987_654_322);
        t.setBorrowReference("test-"+UUID.randomUUID()); t.setCreateRequestKey(UUID.randomUUID().toString());
        t.setCreateRequestHash("a".repeat(64)); t.setMembershipTierApplied(MembershipTier.FREE);
        t.setBorrowDays(14); t.setPackageVersion(1); t.setOriginalDepositAmount(BigDecimal.valueOf(10000));
        t.setDepositDiscountPercent(BigDecimal.ZERO); t.setOverdueFinePerDay(BigDecimal.valueOf(10000));
        t.setTotalDepositAmount(BigDecimal.valueOf(10000));
        t.setApprovedBy(2); t.setApprovedAt(now.minusDays(16));
        t.setReturnDate(now); t.setReturnedBy(2); t.setOverdueDays(2);
        t.setOverdueFineAmount(BigDecimal.valueOf(20000)); t.setDamageFeeAmount(BigDecimal.ZERO);
        t.setFineAmount(BigDecimal.valueOf(20000)); t.setFinePaidAmount(BigDecimal.valueOf(10000));
        t.setRefundedAmount(BigDecimal.ZERO); t.setDepositStatus(DepositStatus.DEDUCTED);
        t.setStatus(BorrowStatus.RETURNED); tickets.saveAndFlush(t);
        var legacy=new BorrowTicket(); legacy.setUserId(1_987_654_321); legacy.setDueDate(now.minusDays(1));
        legacy.setReturnDate(now); legacy.setStatus(BorrowStatus.RETURNED); legacy.setFineAmount(BigDecimal.valueOf(5000));
        tickets.saveAndFlush(legacy);
        assertEquals(0,before.add(BigDecimal.valueOf(10000)).compareTo(sum()));
    }
}
