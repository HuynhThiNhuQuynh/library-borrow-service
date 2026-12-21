/* FILE: BorrowFineReportRepository.java - Tổng hợp tiền phạt theo ngày trả ngay trong DB.
 * Chỉ đọc dữ liệu READY/RETURNED có phạt thực tế. Không đọc phạt tạm tính/LEGACY.
 * Không tải toàn bộ phiếu vào heap để thống kê, chỉ trả mỗi ngày một dòng tổng hợp.
 */
package com.library.borrow_service.repository;

import com.library.borrow_service.entity.BorrowTicket;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface BorrowFineReportRepository extends Repository<BorrowTicket, Integer> {
    interface DailyTotals {
        Integer getReportYear();
        Integer getReportMonth();
        Integer getReportDay();
        Long getTicketCount();
        BigDecimal getOverdueFine();
        BigDecimal getDamageFee();
        BigDecimal getFineAmount();
        BigDecimal getCollected();
    }

    // LocalDateTime ở DB là giờ VN; nhóm theo ngày VN, khoảng [from, toExclusive).
    @Query("""
            select year(t.returnDate) as reportYear,
                   month(t.returnDate) as reportMonth,
                   day(t.returnDate) as reportDay,
                   count(t) as ticketCount,
                   sum(t.overdueFineAmount) as overdueFine,
                   sum(t.damageFeeAmount) as damageFee,
                   sum(t.fineAmount) as fineAmount,
                   sum(t.finePaidAmount) as collected
            from BorrowTicket t
            where t.creationState = com.library.borrow_service.enums.CreationState.READY
                and t.status = com.library.borrow_service.enums.BorrowStatus.RETURNED
                and t.fineAmount > 0 and t.returnDate >= :from and t.returnDate < :toExclusive
            group by year(t.returnDate), month(t.returnDate), day(t.returnDate)
            """)
    List<DailyTotals> totalsByReturnDay(@Param("from") LocalDateTime from,
                                         @Param("toExclusive") LocalDateTime toExclusive);
}
