/* FILE: ReturnBorrowResponse.java - Kết quả quyết toán thật sau khi trả thành công. */
package com.library.borrow_service.dto.response;
import com.library.borrow_service.enums.BorrowStatus;
import java.math.BigDecimal;
import java.time.Instant;
public record ReturnBorrowResponse(Integer ticketId, BorrowStatus status, Instant returnDate,
        Integer overdueDays, BigDecimal totalDepositAmount, BigDecimal overdueFine,
        BigDecimal damageFee, BigDecimal fineAmount, BigDecimal collectedAmount,
        BigDecimal outstandingAmount, BigDecimal refundedAmount) {}
