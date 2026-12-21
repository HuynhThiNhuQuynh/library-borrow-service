/*
 * FILE: BorrowLifecycleRules.java
 * VAI TRÒ: Kiểm tra đầu vào thủ thư và tính quyết toán theo chính sách snapshot.
 * Chỉ GOOD được chấp nhận ở V2: API RETURN Book hiện yêu cầu hoàn đủ mọi bản
 * vào kho có thể mượn; DAMAGED/LOST chưa có cơ chế riêng.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.client.book.BookStockContracts.StockItem;
import com.library.borrow_service.dto.request.ReturnItemConditionRequest;
import com.library.borrow_service.entity.BorrowDetail;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import java.math.*;
import java.time.*;
import java.util.*;

public final class BorrowLifecycleRules {
    private BorrowLifecycleRules() {}
    private static final BigDecimal MAX = new BigDecimal("9999999999.99");
    public record Settlement(int overdueDays, BigDecimal overdueFine, BigDecimal damageFee,
                             BigDecimal fineAmount, BigDecimal collected, BigDecimal refunded) {
        public BigDecimal outstanding() { return fineAmount.subtract(collected); }
    }

    public static String note(String note, boolean required) {
        if ((required && (note == null || note.isBlank()))
                || (note != null && (note.length() > 250 || note.indexOf(0) >= 0))) throw invalid();
        return note;
    }

    public static List<ReturnItemConditionRequest> conditions(List<ReturnItemConditionRequest> items) {
        if (items == null || items.isEmpty() || items.size() > 100) throw invalid();
        Set<Integer> ids = new HashSet<>();
        for (var item : items) {
            if (item == null || item.bookId() == null || item.bookId() <= 0
                    || item.condition() == null || !ids.add(item.bookId())
                    || item.damageFee() == null || item.damageFee().signum() < 0) throw invalid();
            if (item.condition() != ReturnCondition.GOOD)
                throw new BusinessException(ErrorCode.INVALID_REQUEST,
                        "Book Service chưa hỗ trợ nhập kho sách hỏng hoặc mất. Chưa thực hiện trả phiếu.");
            if (item.damageFee().signum() != 0) throw invalid();
        }
        return items.stream().map(i -> new ReturnItemConditionRequest(i.bookId(),i.condition(),BigDecimal.ZERO))
                .sorted(Comparator.comparing(ReturnItemConditionRequest::bookId)).toList();
    }

    public static List<StockItem> stockItems(List<BorrowDetail> details) {
        if (details == null || details.isEmpty() || details.size() > 100) throw conflicting();
        Set<Integer> ids = new HashSet<>();
        for (BorrowDetail d : details) {
            if (d == null || d.getBookId() == null || d.getBookId() <= 0 ||
                    d.getQuantity() == null || d.getQuantity() <= 0 || !ids.add(d.getBookId())) throw conflicting();
        }
        return details.stream().map(d -> new StockItem(d.getBookId(),d.getQuantity()))
                .sorted(Comparator.comparing(StockItem::bookId)).toList();
    }

    public static void checkAllItems(List<StockItem> expected,List<ReturnItemConditionRequest> returned) {
        if (!expected.stream().map(StockItem::bookId).toList().equals(
                returned.stream().map(ReturnItemConditionRequest::bookId).toList())) throw invalid();
    }

    public static int overdueDays(Instant due, Instant returned) {
        if (due == null || returned == null) throw conflicting();
        if (!returned.isAfter(due)) return 0;
        Duration delay = Duration.between(due,returned);
        long wholeDays = delay.toDays();
        long days = wholeDays + (delay.minusDays(wholeDays).isZero() ? 0 : 1);
        if (days > Integer.MAX_VALUE) throw conflicting();
        return (int)days;
    }

    public static Settlement settle(Instant due, Instant returned, BigDecimal rate, BigDecimal deposit) {
        checkMoney(rate);
        checkMoney(deposit);
        try { deposit = deposit.setScale(0,RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw conflicting(); }
        int days = overdueDays(due,returned);
        // Chính sách tiền phạt theo ngày của cả phiếu; làm tròn tổng phí về VND nguyên.
        BigDecimal overdue = rate.multiply(BigDecimal.valueOf(days)).setScale(0,RoundingMode.HALF_UP);
        checkMoney(overdue);
        BigDecimal collected = overdue.min(deposit);
        return new Settlement(days,overdue,BigDecimal.ZERO,overdue,collected,deposit.subtract(collected));
    }

    public static void checkMoney(BigDecimal amount) {
        if (amount == null || amount.signum() < 0 || amount.compareTo(MAX) > 0) throw conflicting();
        try { amount.setScale(2,RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw conflicting(); }
    }
    public static void checkDeposit(BigDecimal deposit, DepositStatus status) {
        checkMoney(deposit);
        try { deposit.setScale(0,RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw conflicting(); }
        if (deposit.signum() == 0 ? status != DepositStatus.NONE : status != DepositStatus.HOLDING)
            throw conflicting();
    }

    private static BusinessException invalid() { return new BusinessException(ErrorCode.INVALID_REQUEST); }
    private static BusinessException conflicting() { return new BusinessException(ErrorCode.DATA_CONFLICT); }
}
