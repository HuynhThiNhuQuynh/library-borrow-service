/* FILE: ApproveBorrowResponse.java - Phản hồi duyệt theo Excel V2. */
package com.library.borrow_service.dto.response;
import com.library.borrow_service.enums.BorrowStatus;
import java.time.Instant;
public record ApproveBorrowResponse(Integer ticketId, BorrowStatus status, Integer approvedBy,
        Instant approvedAt, String librarianNote, Instant borrowDate, Instant dueDate) {}
