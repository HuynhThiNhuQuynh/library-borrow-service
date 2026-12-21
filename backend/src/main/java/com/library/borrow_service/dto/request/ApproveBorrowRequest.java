/* FILE: ApproveBorrowRequest.java - Ghi chú duyệt; danh tính thủ thư lấy từ JWT. */
package com.library.borrow_service.dto.request;
import jakarta.validation.constraints.Size;
public record ApproveBorrowRequest(@Size(max = 250) String librarianNote) {}
