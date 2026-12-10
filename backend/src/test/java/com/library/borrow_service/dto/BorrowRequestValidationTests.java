/*
 * FILE: BorrowRequestValidationTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Validation Testing
 *
 * VAI TRÒ:
 * - Kiểm tra các ràng buộc Validation của Request DTO.
 * - Phát hiện dữ liệu đầu vào không hợp lệ.
 * - Đảm bảo dữ liệu sai bị phát hiện trước tầng nghiệp vụ.
 *
 * LƯU Ý:
 * - Không khởi tạo Spring Application Context.
 * - Không kết nối PostgreSQL.
 * - Không gọi API của các Service khác.
 */

package com.library.borrow_service.dto;

import com.library.borrow_service.dto.request.BorrowItemRequest;
import com.library.borrow_service.dto.request.CreateBorrowRequest;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BorrowRequestValidationTests {

    // Factory dùng để khởi tạo bộ kiểm tra Validation.
    private static ValidatorFactory factory;

    // Validator thực hiện kiểm tra các annotation trên DTO.
    private static Validator validator;

    // Khởi tạo Validator một lần trước khi chạy toàn bộ test.
    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    // Giải phóng tài nguyên sau khi hoàn thành kiểm thử.
    @AfterAll
    static void tearDown() {
        factory.close();
    }

    // DTO-01: Dữ liệu tạo phiếu hợp lệ.
    @Test
    void testValidRequest() {

        CreateBorrowRequest request = new CreateBorrowRequest(
                null,
                14,
                "Nhan sach tai quay",
                List.of(new BorrowItemRequest(1, 1))
        );

        // Không được phát hiện bất kỳ vi phạm nào.
        assertTrue(validator.validate(request).isEmpty());
    }

    // DTO-02: Số ngày mượn bằng 0.
    @Test
    void testInvalidBorrowDays() {

        CreateBorrowRequest request = new CreateBorrowRequest(
                null,
                0,
                null,
                List.of(new BorrowItemRequest(1, 1))
        );

        // Phải phát hiện lỗi tại trường borrowDays.
        assertTrue(validator.validate(request).stream()
                .anyMatch(v -> v.getPropertyPath()
                        .toString().equals("borrowDays")));
    }

    // DTO-03: Danh sách sách rỗng.
    @Test
    void testEmptyItems() {

        CreateBorrowRequest request = new CreateBorrowRequest(
                null, 14, null, List.of()
        );

        // Phải phát hiện lỗi tại trường items.
        assertTrue(validator.validate(request).stream()
                .anyMatch(v -> v.getPropertyPath()
                        .toString().equals("items")));
    }

    // DTO-04: Ghi chú vượt quá 250 ký tự.
    @Test
    void testInvalidNoteLength() {

        CreateBorrowRequest request = new CreateBorrowRequest(
                null,
                14,
                "A".repeat(251),
                List.of(new BorrowItemRequest(1, 1))
        );

        // Phải phát hiện lỗi tại trường note.
        assertTrue(validator.validate(request).stream()
                .anyMatch(v -> v.getPropertyPath()
                        .toString().equals("note")));
    }

    // DTO-05: Số lượng sách là số âm.
    @Test
    void testInvalidQuantity() {

        CreateBorrowRequest request = new CreateBorrowRequest(
                null,
                14,
                null,
                List.of(new BorrowItemRequest(1, -1))
        );

        // Kiểm tra Validation lồng trong danh sách items.
        assertTrue(validator.validate(request).stream()
                .anyMatch(v -> v.getPropertyPath()
                        .toString().endsWith("quantity")));
    }

    // DTO-06: Mã sách không hợp lệ.
    @Test
    void testInvalidBookId() {

        CreateBorrowRequest request = new CreateBorrowRequest(
                null,
                14,
                null,
                List.of(new BorrowItemRequest(0, 1))
        );

        // Phải phát hiện bookId không phải số nguyên dương.
        assertTrue(validator.validate(request).stream()
                .anyMatch(v -> v.getPropertyPath()
                        .toString().endsWith("bookId")));
    }

    // DTO-07: Không cung cấp số ngày mượn.
    @Test
    void testNullBorrowDays() {

        CreateBorrowRequest request = new CreateBorrowRequest(
                null,
                null,
                null,
                List.of(new BorrowItemRequest(1, 1))
        );

        // Kiểm tra ràng buộc NotNull.
        assertTrue(validator.validate(request).stream()
                .anyMatch(v -> v.getPropertyPath()
                        .toString().equals("borrowDays")));
    }
}