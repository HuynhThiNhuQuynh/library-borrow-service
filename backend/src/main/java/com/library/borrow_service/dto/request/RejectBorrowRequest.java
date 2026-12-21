/* FILE: RejectBorrowRequest.java - Lý do từ chối bắt buộc. */
package com.library.borrow_service.dto.request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record RejectBorrowRequest(@NotBlank @Size(max = 250) String rejectReason) {}
