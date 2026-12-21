/*
 * FILE: BorrowStatsResponse.java
 * VAI TRÒ: Đúng các trường borrowStatsSchema của Admin Service.
 * unpaidFine là tổng tiền phạt đã quyết toán còn thiếu; không gồm phạt ước tính.
 */
package com.library.borrow_service.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record BorrowStatsResponse(long totalTickets, long unreturned, long overdue,
                                  BigDecimal unpaidFine, List<MonthCount> byMonth,
                                  List<BucketCount> series) {
    public record MonthCount(String month, long count) {}
    public record BucketCount(Instant start, long count) {}
}
