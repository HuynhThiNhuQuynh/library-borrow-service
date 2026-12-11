/*
 * FILE: InternalApiKeyServiceTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Unit Testing
 *
 * VAI TRÒ:
 * - Kiểm tra xác thực Internal API Key.
 * - Kiểm tra danh tính của từng Service.
 * - Kiểm tra các cấu hình khóa không hợp lệ.
 *
 * LƯU Ý:
 * - Chỉ sử dụng khóa giả lập trong Test.
 * - Không phụ thuộc vào biến môi trường thực tế.
 * - Không cần khởi động Spring Boot.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.InternalService;
import com.library.borrow_service.exception.BusinessException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class InternalApiKeyServiceTests {

    // Các khóa giả lập, chỉ dùng trong kiểm thử.
    private static final String USER_KEY =
            "TEST_ONLY_USER_SERVICE_KEY_1234567890";

    private static final String BOOK_KEY =
            "TEST_ONLY_BOOK_SERVICE_KEY_1234567890";

    private static final String ADMIN_KEY =
            "TEST_ONLY_ADMIN_SERVICE_KEY_1234567890";

    private static final String JWT_SECRET =
            "TEST_ONLY_JWT_SECRET_LIBHUB_1234567890";

    private InternalApiKeyService internalApiKeyService;

    /*
     * Khởi tạo Service trước mỗi Test Case.
     */
    @BeforeEach
    void setUp() {

        internalApiKeyService =
                new InternalApiKeyService(
                        USER_KEY,
                        BOOK_KEY,
                        ADMIN_KEY,
                        JWT_SECRET
                );
    }

    // KEY-01: Xác thực User Service.
    @Test
    void shouldAuthenticateUserService() {

        InternalService service =
                internalApiKeyService.authenticate(USER_KEY);

        assertEquals(InternalService.USER, service);
        assertEquals("SERVICE_USER", service.getAuthority());
    }

    // KEY-02: Xác thực Book Service.
    @Test
    void shouldAuthenticateBookService() {

        InternalService service =
                internalApiKeyService.authenticate(BOOK_KEY);

        assertEquals(InternalService.BOOK, service);
        assertEquals("SERVICE_BOOK", service.getAuthority());
    }

    // KEY-03: Xác thực Admin Service.
    @Test
    void shouldAuthenticateAdminService() {

        InternalService service =
                internalApiKeyService.authenticate(ADMIN_KEY);

        assertEquals(InternalService.ADMIN, service);
        assertEquals("SERVICE_ADMIN", service.getAuthority());
    }

    // KEY-04: Khóa không chính xác.
    @Test
    void shouldRejectInvalidKey() {

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> internalApiKeyService.authenticate(
                        "invalid-test-key"
                )
        );

        assertEquals(
                ErrorCode.UNAUTHORIZED,
                exception.getErrorCode()
        );
    }

    // KEY-05: Khóa rỗng.
    @Test
    void shouldRejectEmptyKey() {

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> internalApiKeyService.authenticate("")
        );

        assertEquals(
                ErrorCode.UNAUTHORIZED,
                exception.getErrorCode()
        );
    }

    // KEY-06: Hai Service dùng chung một khóa.
    @Test
    void shouldRejectDuplicateKeys() {

        assertThrows(
                IllegalStateException.class,
                () -> new InternalApiKeyService(
                        USER_KEY,
                        USER_KEY,
                        ADMIN_KEY,
                        JWT_SECRET
                )
        );
    }

    // KEY-07: Internal API Key trùng JWT Secret.
    @Test
    void shouldRejectKeyMatchingJwtSecret() {

        assertThrows(
                IllegalStateException.class,
                () -> new InternalApiKeyService(
                        JWT_SECRET,
                        BOOK_KEY,
                        ADMIN_KEY,
                        JWT_SECRET
                )
        );
    }

    // KEY-08: Khóa không đạt độ dài tối thiểu.
    @Test
    void shouldRejectShortKey() {

        assertThrows(
                IllegalStateException.class,
                () -> new InternalApiKeyService(
                        "short-key",
                        BOOK_KEY,
                        ADMIN_KEY,
                        JWT_SECRET
                )
        );
    }
}