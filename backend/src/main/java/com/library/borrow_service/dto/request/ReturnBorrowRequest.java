/* FILE: ReturnBorrowRequest.java - Phải trả đủ toàn bộ các đầu sách trong phiếu. */
package com.library.borrow_service.dto.request;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record ReturnBorrowRequest(@Size(max = 250) String returnNote,
        @NotEmpty @Size(max = 100) List<@Valid @NotNull ReturnItemConditionRequest> itemsCondition) {}
