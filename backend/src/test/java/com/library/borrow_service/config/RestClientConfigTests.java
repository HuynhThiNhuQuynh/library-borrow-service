/*
 * FILE: RestClientConfigTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Configuration Testing
 *
 * VAI TRÒ:
 * - Kiểm tra cấu hình giao tiếp liên Service.
 * - Kiểm tra khả năng khởi tạo RestClient.
 * - Kiểm tra cấu hình Timeout.
 * - Kiểm tra cơ chế bảo vệ API Key.
 *
 * PHẠM VI:
 * - Không gọi User, Book hoặc Admin Service thực tế.
 * - Không thay đổi dữ liệu BorrowDB.
 * - Sử dụng cấu hình và khóa giả lập.
 */

package com.library.borrow_service.config;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.ExternalService;
import com.library.borrow_service.exception.BusinessException;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

/*
 * Ghi đè cấu hình bằng dữ liệu kiểm thử.
 * Không sử dụng khóa bí mật thực tế của nhóm.
 */
@SpringBootTest(properties = {

        "jwt.secret=TEST_ONLY_JWT_SECRET_LIBHUB_1234567890",

        "internal-security.user-service-key="
                + "TEST_ONLY_USER_SERVICE_KEY_1234567890",

        "internal-security.book-service-key="
                + "TEST_ONLY_BOOK_SERVICE_KEY_1234567890",

        "internal-security.admin-service-key="
                + "TEST_ONLY_ADMIN_SERVICE_KEY_1234567890",

        "external-services.connect-timeout=3s",

        "external-services.read-timeout=3s",

        "external-services.user.base-url="
                + "http://127.0.0.1:15001",

        "external-services.user.api-key="
                + "TEST_ONLY_BORROW_TO_USER_KEY_1234567890",

        "external-services.book.base-url="
                + "http://127.0.0.1:15002",

        "external-services.book.api-key="
                + "TEST_ONLY_BORROW_TO_BOOK_KEY_1234567890",

        "external-services.admin.base-url="
                + "http://127.0.0.1:15004",

        "external-services.admin.api-key="
                + "TEST_ONLY_BORROW_TO_ADMIN_KEY_1234567890"
})
class RestClientConfigTests {

    // Cấu hình được Spring Boot ánh xạ từ Properties.
    @Autowired
    private ExternalServiceProperties properties;

    // HTTP Client nền.
    @Autowired
    private HttpClient externalHttpClient;

    // @Qualifier xác định đúng RestClient Bean
    // vì ApplicationContext có nhiều Bean cùng kiểu.

    @Autowired
    @Qualifier("userRestClient")
    private RestClient userRestClient;

    @Autowired
    @Qualifier("bookRestClient")
    private RestClient bookRestClient;

    @Autowired
    @Qualifier("adminRestClient")
    private RestClient adminRestClient;

    // HTTP-01: Kiểm tra cấu hình User Service.
    @Test
    void shouldBindUserServiceProperties() {

        var endpoint = properties.getService(
                ExternalService.USER
        );

        assertEquals(
                URI.create("http://127.0.0.1:15001"),
                endpoint.baseUrl()
        );

        assertEquals(
                "TEST_ONLY_BORROW_TO_USER_KEY_1234567890",
                endpoint.apiKey()
        );
    }

    // HTTP-02: Kiểm tra cấu hình Book Service.
    @Test
    void shouldBindBookServiceProperties() {

        var endpoint = properties.getService(
                ExternalService.BOOK
        );

        assertEquals(
                URI.create("http://127.0.0.1:15002"),
                endpoint.baseUrl()
        );

        assertEquals(
                "TEST_ONLY_BORROW_TO_BOOK_KEY_1234567890",
                endpoint.apiKey()
        );
    }

    // HTTP-03: Kiểm tra cấu hình Admin Service.
    @Test
    void shouldBindAdminServiceProperties() {

        var endpoint = properties.getService(
                ExternalService.ADMIN
        );

        assertEquals(
                URI.create("http://127.0.0.1:15004"),
                endpoint.baseUrl()
        );

        assertEquals(
                "TEST_ONLY_BORROW_TO_ADMIN_KEY_1234567890",
                endpoint.apiKey()
        );
    }

    // HTTP-04: Kiểm tra cấu hình Timeout.
    @Test
    void shouldConfigureTimeouts() {

        assertEquals(
                Duration.ofSeconds(3),
                properties.connectTimeout()
        );

        assertEquals(
                Duration.ofSeconds(3),
                properties.readTimeout()
        );

        assertEquals(
                Duration.ofSeconds(3),
                externalHttpClient.connectTimeout()
                        .orElseThrow()
        );

        assertEquals(
                HttpClient.Redirect.NEVER,
                externalHttpClient.followRedirects()
        );
    }

    // HTTP-05: Khởi tạo đủ ba RestClient Bean.
    @Test
    void shouldCreateSeparateRestClients() {

        assertNotNull(userRestClient);
        assertNotNull(bookRestClient);
        assertNotNull(adminRestClient);

        // Đảm bảo ba Client là các đối tượng riêng biệt.
        assertNotSame(userRestClient, bookRestClient);
        assertNotSame(userRestClient, adminRestClient);
        assertNotSame(bookRestClient, adminRestClient);
    }

    // HTTP-06: Không hiển thị API Key qua toString.
    @Test
    void shouldHideApiKeysFromToString() {

        String configuration = properties.toString();

        assertFalse(
                configuration.contains(
                        properties.user().apiKey()
                )
        );

        assertFalse(
                configuration.contains(
                        properties.book().apiKey()
                )
        );

        assertFalse(
                configuration.contains(
                        properties.admin().apiKey()
                )
        );

        assertTrue(configuration.contains("REDACTED"));
    }

    // HTTP-07: Không gửi Request nếu thiếu API Key.
    @Test
    void shouldRejectRequestWithoutApiKey() {

        // Tạo cấu hình giả lập thiếu User Service Key.
        var missingKeyProperties =
                new ExternalServiceProperties(

                        Duration.ofSeconds(3),

                        Duration.ofSeconds(3),

                        new ExternalServiceProperties
                                .ServiceEndpoint(
                                        URI.create(
                                                "http://127.0.0.1:15001"
                                        ),
                                        ""
                                ),

                        properties.book(),

                        properties.admin()
                );

        RestClientConfig config =
                new RestClientConfig(missingKeyProperties);

        RestClient client = config.userRestClient(
                RestClient.builder(),
                config.externalHttpClient()
        );

        // Interceptor phải từ chối trước khi gửi HTTP.
        BusinessException exception = assertThrows(
                BusinessException.class,

                () -> client.get()
                        .uri("/api/v1/internal/users/3")
                        .retrieve()
                        .toBodilessEntity()
        );

        assertEquals(
                ErrorCode.SERVICE_UNAVAILABLE,
                exception.getErrorCode()
        );
    }

    // HTTP-08: Không gửi khóa đến máy chủ ngoài dự kiến.
    @Test
    void shouldRejectDifferentDestination() {

        // URL tuyệt đối khác port đã cấu hình.
        // Interceptor phải chặn trước khi gửi Request.
        BusinessException exception = assertThrows(
                BusinessException.class,

                () -> userRestClient.get()
                        .uri(
                                "http://127.0.0.1:15999/test"
                        )
                        .retrieve()
                        .toBodilessEntity()
        );

        assertEquals(
                ErrorCode.SERVICE_UNAVAILABLE,
                exception.getErrorCode()
        );
    }
}