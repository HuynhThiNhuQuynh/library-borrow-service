/* FILE: BorrowFineResponses.java - Các DTO JSON của ba API tiền phạt cho Admin Service.
 * Dữ liệu tiền là BigDecimal (VND), thời điểm là Instant UTC. Không trả Entity ra ngoài.
 */
package com.library.borrow_service.dto.response;

import com.library.borrow_service.enums.FineStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class BorrowFineResponses {
    private BorrowFineResponses() {}

    public record Item(Integer ticketId, Integer userId, Instant returnDate, Integer overdueDays,
                       BigDecimal overdueFine, BigDecimal damageFee, BigDecimal fineAmount,
                       BigDecimal collectedAmount, BigDecimal outstandingAmount, FineStatus fineStatus) {}

    public record Page(List<Item> items, int page, int limit, long totalItems, int totalPages) {}

    public record Detail(Integer ticketId, Integer userId, Instant returnDate, Integer overdueDays,
                         BigDecimal overdueFine, BigDecimal damageFee, BigDecimal fineAmount,
                         BigDecimal collectedAmount, BigDecimal outstandingAmount, FineStatus fineStatus,
                         Instant dueDate, BigDecimal totalDepositAmount, BigDecimal refundedAmount) {}

    public record Summary(long totalFinedTickets, BigDecimal totalOverdueFine,
                          BigDecimal totalDamageFee, BigDecimal totalFineAmount,
                          BigDecimal totalFineCollected, BigDecimal totalFineOutstanding) {}

    public record Period(String period, long totalFinedTickets, BigDecimal totalOverdueFine,
                         BigDecimal totalDamageFee, BigDecimal totalFineAmount,
                         BigDecimal totalFineCollected, BigDecimal totalFineOutstanding) {}

    public record Stats(LocalDate from, LocalDate to, String granularity,
                        Summary summary, List<Period> breakdown) {}
}
