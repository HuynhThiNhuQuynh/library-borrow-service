/* FILE: ReturnItemConditionRequest.java - Tình trạng từng đầu sách khi trả toàn bộ phiếu. */
package com.library.borrow_service.dto.request;
import com.library.borrow_service.enums.ReturnCondition;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record ReturnItemConditionRequest(
        @NotNull @Positive Integer bookId,
        @NotNull ReturnCondition condition,
        @NotNull @DecimalMin("0") BigDecimal damageFee) {}
