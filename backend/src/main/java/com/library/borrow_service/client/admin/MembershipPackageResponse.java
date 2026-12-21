/*
 * FILE: MembershipPackageResponse.java
 * VAI TRÒ: Dữ liệu chính sách mượn trả từ Admin Service.
 */
package com.library.borrow_service.client.admin;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.library.borrow_service.enums.MembershipTier;
import java.math.BigDecimal;

@JsonIgnoreProperties(ignoreUnknown = true)
public record MembershipPackageResponse(
        Integer id, MembershipTier membershipTier, Integer maxBorrowBooks,
        Integer maxBorrowDays, BigDecimal depositDiscountPercent,
        BigDecimal overdueFinePerDay, Integer version) {}
