/* FILE: RejectBorrowResponse.java - Phản hồi từ chối theo Excel V2. */
package com.library.borrow_service.dto.response;
import com.library.borrow_service.enums.BorrowStatus;
import java.math.BigDecimal;
import java.time.Instant;
public record RejectBorrowResponse(Integer ticketId, BorrowStatus status, BigDecimal refundedAmount,
        Integer rejectedBy, Instant rejectedAt, String rejectReason) {}
