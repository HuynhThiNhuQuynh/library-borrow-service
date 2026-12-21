/*
 * FILE: BookStockContracts.java
 * VAI TRÒ: DTO theo API tồn kho Book Service hiện hành.
 * reserve dùng requestId + version; apply BORROW/RETURN dùng ticketId.
 * Response giữ giá snapshot của Book, không lấy giá do Reader nhập.
 */
package com.library.borrow_service.client.book;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class BookStockContracts {
    private BookStockContracts() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BookInfo(Integer id, String status, Integer availableToBorrow,
                           Long version, BigDecimal rentalPrice, BigDecimal depositPrice, String title) {
        // Giữ tương thích các test/client sử dụng DTO cũ.
        public BookInfo(Integer id, String status, Integer availableToBorrow, Long version,
                        BigDecimal rentalPrice, BigDecimal depositPrice) {
            this(id, status, availableToBorrow, version, rentalPrice, depositPrice, null);
        }
    }
    public record ReserveItem(Integer bookId, Integer quantity, Long version) {}
    public record ReserveRequest(String requestId, Integer userId, List<ReserveItem> items) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReservedItem(Integer bookId, Integer quantity, BigDecimal rentalPrice,
                               BigDecimal depositPrice, Long version) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReserveResponse(Integer reservationId, String status, Instant expiresAt,
                                  List<ReservedItem> items) {}
    public record ReleaseRequest(Integer reservationId, String reason) {}
    public record ReleasedItem(Integer bookId, Integer releasedQuantity) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ReleaseResponse(Integer reservationId, String status, List<ReleasedItem> items) {}
    public record StockItem(Integer bookId, Integer quantity) {}
    public enum TransactionType { BORROW, RETURN }
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record ApplyRequest(Integer referenceId, TransactionType transactionType,
                               Integer reservationId, List<StockItem> items, String note) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AppliedItem(Integer bookId, Integer changeQuantity, Integer availableQuantity,
                             Integer reservedQuantity, Integer availableToBorrow, Long version) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ApplyResponse(Integer referenceId, TransactionType transactionType,
                                Integer reservationId, String status, List<AppliedItem> items) {}
}
