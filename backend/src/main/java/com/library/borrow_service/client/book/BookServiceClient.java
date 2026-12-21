/*
 * FILE: BookServiceClient.java
 * VAI TRÒ: Gọi Book Service để đọc sách và quản lý reservation/tồn kho.
 * Không tự retry lệnh ghi: tầng điều phối phải lưu định danh ổn định khi retry.
 */
package com.library.borrow_service.client.book;

import com.library.borrow_service.client.ExternalApiResponse;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.exception.BusinessException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.util.*;
import java.util.function.Supplier;
import static com.library.borrow_service.client.book.BookStockContracts.*;

@Component
public class BookServiceClient {
    private static final String BOOKS = "/api/v1/books";
    private final RestClient client;
    public BookServiceClient(@Qualifier("bookRestClient") RestClient client) { this.client = client; }

    public BookInfo getBook(Integer id) {
        require(positive(id));
        var book = execute(true, ErrorCode.INSUFFICIENT_STOCK, () -> client.get().uri(BOOKS + "/{id}", id)
                .retrieve().body(new ParameterizedTypeReference<ExternalApiResponse<BookInfo>>() {}));
        if (!id.equals(book.id()) || book.status() == null || book.availableToBorrow() == null
                || book.availableToBorrow() < 0 || !version(book.version())
                || !money(book.rentalPrice()) || !money(book.depositPrice())) throw unavailable();
        return book;
    }

    public ReserveResponse reserveStock(ReserveRequest request) {
        require(request != null && positive(request.userId()) && text(request.requestId(),100)
                && request.items() != null && !request.items().isEmpty() && request.items().size() <= 100);
        Map<Integer,Integer> expected = new HashMap<>();
        for (var i : request.items()) {
            require(i != null && positive(i.bookId()) && positive(i.quantity()) && version(i.version())
                    && expected.putIfAbsent(i.bookId(), i.quantity()) == null);
        }
        var data = execute(true, ErrorCode.INSUFFICIENT_STOCK, () -> client.post().uri(BOOKS + "/reserve-stock")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve()
                .body(new ParameterizedTypeReference<ExternalApiResponse<ReserveResponse>>() {}));
        if (!positive(data.reservationId()) || data.status() == null || data.items() == null) throw unavailable();
        if (!"HELD".equals(data.status())) throw new BusinessException(ErrorCode.DATA_CONFLICT);
        Map<Integer,Integer> actual = new HashMap<>();
        for (var i : data.items()) {
            if (i == null || !positive(i.bookId()) || !positive(i.quantity()) || !version(i.version())
                    || !money(i.rentalPrice()) || !money(i.depositPrice())
                    || actual.putIfAbsent(i.bookId(), i.quantity()) != null) throw unavailable();
        }
        if (!actual.equals(expected)) throw unavailable();
        return data;
    }

    public ReleaseResponse releaseStock(ReleaseRequest request) {
        require(request != null && positive(request.reservationId()) && text(request.reason(),250));
        var data = execute(false, ErrorCode.DATA_CONFLICT, () -> client.post().uri(BOOKS + "/release-stock")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve()
                .body(new ParameterizedTypeReference<ExternalApiResponse<ReleaseResponse>>() {}));
        if (!request.reservationId().equals(data.reservationId()) || data.status() == null
                || !Set.of("RELEASED","EXPIRED").contains(data.status()) || data.items() == null
                || data.items().isEmpty() || data.items().stream().anyMatch(i -> i == null
                    || !positive(i.bookId()) || !positive(i.releasedQuantity()))) throw unavailable();
        return data;
    }

    public ApplyResponse applyStock(ApplyRequest request) {
        require(request != null && positive(request.referenceId()) && request.transactionType() != null
                && request.items() != null && !request.items().isEmpty() && request.items().size() <= 100
                && (request.note() == null || request.note().length() <= 250));
        boolean borrow = request.transactionType() == TransactionType.BORROW;
        require(borrow ? positive(request.reservationId()) : request.reservationId() == null);
        Map<Integer,Integer> expected = new HashMap<>();
        for (var i : request.items()) {
            require(i != null && positive(i.bookId()) && positive(i.quantity())
                    && expected.putIfAbsent(i.bookId(), borrow ? -i.quantity() : i.quantity()) == null);
        }
        var data = execute(false, ErrorCode.DATA_CONFLICT, () -> client.patch().uri(BOOKS + "/stock")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve()
                .body(new ParameterizedTypeReference<ExternalApiResponse<ApplyResponse>>() {}));
        if (!request.referenceId().equals(data.referenceId()) || request.transactionType() != data.transactionType()
                || !(borrow ? "COMMITTED" : "RETURNED").equals(data.status())
                || (borrow && !request.reservationId().equals(data.reservationId())) || data.items() == null)
            throw unavailable();
        Map<Integer,Integer> actual = new HashMap<>();
        for (var i : data.items()) {
            if (i == null || !positive(i.bookId()) || i.changeQuantity() == null
                    || i.availableQuantity() == null || i.availableQuantity() < 0
                    || actual.putIfAbsent(i.bookId(), i.changeQuantity()) != null) throw unavailable();
        }
        if (!expected.equals(actual)) throw unavailable();
        return data;
    }

    private <T> T execute(boolean bookLookup, ErrorCode conflict, Supplier<ExternalApiResponse<T>> call) {
        try {
            var response = call.get();
            if (response == null || !Boolean.TRUE.equals(response.success()) || response.data() == null) throw unavailable();
            return response.data();
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 404 && bookLookup) throw new BusinessException(ErrorCode.BOOK_NOT_FOUND);
            if (status == 409) throw new BusinessException(conflict);
            throw unavailable(); // API key không hợp lệ, lỗi HTTP/JSON hoặc mất kết nối
        } catch (RestClientException ex) { throw unavailable(); }
    }
    private static boolean positive(Integer i) { return i != null && i > 0; }
    private static boolean version(Long v) { return v != null && v > 0 && v <= 9007199254740991L; }
    private static boolean money(BigDecimal v) { return v != null && v.signum() >= 0; }
    private static boolean text(String s, int length) { return s != null && !s.isBlank() && s.length() <= length; }
    private static void require(boolean valid) { if (!valid) throw new BusinessException(ErrorCode.INVALID_REQUEST); }
    private static BusinessException unavailable() { return new BusinessException(ErrorCode.SERVICE_UNAVAILABLE); }
}
