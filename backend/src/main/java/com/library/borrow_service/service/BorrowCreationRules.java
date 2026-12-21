/*
 * FILE: BorrowCreationRules.java
 * VAI TRÒ: Kiểm tra request tạo phiếu, tạo fingerprint ổn định, tính cọc VND.
 * Không gọi DB, không gọi service bên ngoài; dễ kiểm thử đơn vị.
 */
package com.library.borrow_service.service;

import com.library.borrow_service.dto.request.BorrowItemRequest;
import com.library.borrow_service.dto.request.CreateBorrowRequest;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

public final class BorrowCreationRules {
    private BorrowCreationRules() {}
    private static final BigDecimal MAX_DEPOSIT = new BigDecimal("9999999999.99");
    private static final BigDecimal MAX_RENTAL = new BigDecimal("99999999.99");

    public static String key(String provided) {
        if (provided == null) return UUID.randomUUID().toString();
        // Chỉ ASCII in được, không có dấu cách; không trim để giữ đúng định danh.
        if (!provided.matches("[!-~]{1,100}")) throw error(ErrorCode.INVALID_REQUEST);
        return provided;
    }

    public static List<BorrowItemRequest> validate(Integer userId, CreateBorrowRequest request) {
        if (userId == null || userId <= 0 || request == null ||
                (request.borrowDays() != null && request.borrowDays() <= 0) ||
                (request.note() != null && (request.note().length() > 250 || request.note().indexOf(0) >= 0)) ||
                request.items() == null || request.items().isEmpty() || request.items().size() > 100)
            throw error(ErrorCode.INVALID_REQUEST);
        if (request.userId() != null && !userId.equals(request.userId())) throw error(ErrorCode.FORBIDDEN);
        Set<Integer> ids = new HashSet<>();
        for (BorrowItemRequest item : request.items()) {
            if (item == null || item.bookId() == null || item.bookId() <= 0 || item.quantity() == null ||
                    item.quantity() <= 0 || !ids.add(item.bookId())) throw error(ErrorCode.INVALID_REQUEST);
        }
        // Sắp xếp để cùng nội dung khác thứ tự tạo ra cùng fingerprint & payload.
        return request.items().stream().sorted(Comparator.comparing(BorrowItemRequest::bookId)).toList();
    }

    public static String fingerprint(CreateBorrowRequest request, List<BorrowItemRequest> sorted) {
        String note = request.note();
        StringBuilder canonical = new StringBuilder("create-v1|")
                .append(request.borrowDays() == null ? "default" : request.borrowDays())
                .append('|').append(note == null ? "-1:" : note.length() + ":" + note).append('|');
        sorted.forEach(i -> canonical.append(i.bookId()).append(':').append(i.quantity()).append(';'));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    public static int days(Integer requested, int maxDays) {
        int selected = requested == null ? maxDays : requested;
        if (selected <= 0 || selected > maxDays) throw error(ErrorCode.BORROW_DAYS_EXCEEDED);
        return selected;
    }

    public static void checkLimit(long alreadyOpen, List<BorrowItemRequest> items, int maxBooks) {
        long requested = items.stream().mapToLong(BorrowItemRequest::quantity).sum();
        if (alreadyOpen < 0 || alreadyOpen > maxBooks || requested > (long) maxBooks - alreadyOpen)
            throw error(ErrorCode.BORROW_LIMIT_EXCEEDED);
    }

    public static BigDecimal depositPrice(BigDecimal amount) { return databaseMoney(amount, MAX_DEPOSIT); }
    public static BigDecimal rentalPrice(BigDecimal amount) { return databaseMoney(amount, MAX_RENTAL); }
    public static BigDecimal policyFine(BigDecimal amount) { return databaseMoney(amount, MAX_DEPOSIT); }
    public static BigDecimal discountPercent(BigDecimal amount) {
        return databaseMoney(amount, new BigDecimal("100.00"));
    }

    private static BigDecimal databaseMoney(BigDecimal value, BigDecimal max) {
        if (value == null || value.signum() < 0 || value.compareTo(max) > 0) throw error(ErrorCode.SERVICE_UNAVAILABLE);
        try { return value.setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException ex) { throw error(ErrorCode.SERVICE_UNAVAILABLE); }
    }

    public static BigDecimal originalDeposit(BigDecimal total) {
        return databaseMoney(total, MAX_DEPOSIT);
    }

    // Làm tròn HALF_UP đến VND nguyên (User Wallet nhận chuỗi số nguyên).
    public static BigDecimal lockedDeposit(BigDecimal original, BigDecimal discount) {
        BigDecimal locked = original.multiply(BigDecimal.valueOf(100).subtract(discount))
                .movePointLeft(2).setScale(0, RoundingMode.HALF_UP);
        return databaseMoney(locked, MAX_DEPOSIT);
    }

    public static String walletAmount(BigDecimal amount) {
        return amount.setScale(0, RoundingMode.UNNECESSARY).toPlainString();
    }

    private static BusinessException error(ErrorCode code) { return new BusinessException(code); }
}
