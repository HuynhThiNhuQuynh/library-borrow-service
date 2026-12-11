/*
 * FILE: SecurityIntegrationTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Integration Testing
 *
 * VAI TRÒ:
 * - Kiểm thử SecurityFilterChain thực tế.
 * - Kiểm tra JWT Authentication Filter.
 * - Kiểm tra Internal API Key Filter.
 * - Kiểm tra phân quyền RBAC.
 * - Kiểm tra Response lỗi HTTP 401 và 403.
 *
 * PHẠM VI:
 * - Sử dụng Spring Boot Test và MockMvc.
 * - Sử dụng Controller giả lập.
 * - Không gọi các Service bên ngoài.
 * - Không thực hiện nghiệp vụ mượn trả sách.
 *
 * LƯU Ý:
 * - Khóa kiểm thử được cấu hình riêng.
 * - Không sử dụng JWT Secret thực tế của nhóm.
 */

package com.library.borrow_service.security;

import io.jsonwebtoken.Jwts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/*
 * @SpringBootTest:
 * Khởi động ApplicationContext thực tế của Borrow Service.
 *
 * properties:
 * Ghi đè các khóa bảo mật bằng giá trị dành riêng cho Test.
 * Không thay đổi application.yml của ứng dụng.
 *
 * @Import:
 * Đưa Test Controller vào ApplicationContext kiểm thử.
 */
@SpringBootTest(properties = {

        "jwt.secret=TEST_ONLY_JWT_SECRET_LIBHUB_1234567890",

        "jwt.issuer=libhub-user-service",

        "jwt.audience=libhub-api",

        "internal-security.user-service-key="
                + "TEST_ONLY_USER_SERVICE_KEY_1234567890",

        "internal-security.book-service-key="
                + "TEST_ONLY_BOOK_SERVICE_KEY_1234567890",

        "internal-security.admin-service-key="
                + "TEST_ONLY_ADMIN_SERVICE_KEY_1234567890"
})
@Import(SecurityIntegrationTests.TestController.class)
class SecurityIntegrationTests {

    // Các khóa phải khớp với cấu hình Test phía trên.
    private static final String JWT_SECRET =
            "TEST_ONLY_JWT_SECRET_LIBHUB_1234567890";

    private static final String USER_KEY =
            "TEST_ONLY_USER_SERVICE_KEY_1234567890";

    private static final String BOOK_KEY =
            "TEST_ONLY_BOOK_SERVICE_KEY_1234567890";

    private static final String ADMIN_KEY =
            "TEST_ONLY_ADMIN_SERVICE_KEY_1234567890";

    private static final String INTERNAL_HEADER =
            "X-Internal-Api-Key";

    // Các Endpoint sử dụng trong kiểm thử.
    private static final String BORROWS =
            "/api/v1/borrows";

    private static final String APPROVE =
            "/api/v1/borrows/1/approve";

    private static final String INTERNAL_COUNT =
            "/api/v1/internal/borrows/unreturned-count";

    /*
     * ApplicationContext chứa các Bean thực tế,
     * bao gồm SecurityConfig và các Security Filter.
     */
    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    /*
     * Khởi tạo MockMvc với Spring Security thực tế.
     * Không cần mở HTTP Server tại port 5003.
     */
    @BeforeEach
    void setUp() {

        mockMvc = MockMvcBuilders
                .webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    // SEC-01: Không có JWT.
    @Test
    void shouldRejectUnauthenticatedRequest()
            throws Exception {

        mockMvc.perform(get(BORROWS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error")
                        .value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").exists());
    }

    // SEC-02: JWT sai định dạng.
    @Test
    void shouldRejectMalformedJwt()
            throws Exception {

        mockMvc.perform(
                    get(BORROWS)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    "Bearer invalid.jwt.token"
                            )
                )
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error")
                        .value("UNAUTHORIZED"));
    }

    // SEC-03: JWT hết hạn.
    @Test
    void shouldRejectExpiredJwt()
            throws Exception {

        String token = createToken("LIBRARIAN", true);

        mockMvc.perform(
                    get(BORROWS)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    "Bearer " + token
                            )
                )
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error")
                        .value("UNAUTHORIZED"));
    }

    // SEC-04: Reader được phép tạo phiếu mượn.
    @Test
    void shouldAllowReaderToCreateBorrow()
            throws Exception {

        mockMvc.perform(
                    post(BORROWS)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("READER")
                            )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(3))
                .andExpect(jsonPath("$.role").value("READER"));
    }

    // SEC-05: Reader không được xem toàn bộ phiếu mượn.
    @Test
    void shouldRejectReaderListingAllBorrows()
            throws Exception {

        mockMvc.perform(
                    get(BORROWS)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("READER")
                            )
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("FORBIDDEN"));
    }

    // SEC-06: Librarian được xem danh sách phiếu.
    @Test
    void shouldAllowLibrarianToListBorrows()
            throws Exception {

        mockMvc.perform(
                    get(BORROWS)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("LIBRARIAN")
                            )
                )
                .andExpect(status().isOk());
    }

    // SEC-07: Admin được xem danh sách phiếu.
    @Test
    void shouldAllowAdminToListBorrows()
            throws Exception {

        mockMvc.perform(
                    get(BORROWS)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("ADMIN")
                            )
                )
                .andExpect(status().isOk());
    }

    // SEC-08: Reader không được duyệt phiếu.
    @Test
    void shouldRejectReaderApprovingBorrow()
            throws Exception {

        mockMvc.perform(
                    put(APPROVE)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("READER")
                            )
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("FORBIDDEN"));
    }

    // SEC-09: Librarian được duyệt phiếu.
    @Test
    void shouldAllowLibrarianToApproveBorrow()
            throws Exception {

        mockMvc.perform(
                    put(APPROVE)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("LIBRARIAN")
                            )
                )
                .andExpect(status().isOk());
    }

    // SEC-10: Admin không được duyệt phiếu.
    @Test
    void shouldRejectAdminApprovingBorrow()
            throws Exception {

        mockMvc.perform(
                    put(APPROVE)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("ADMIN")
                            )
                )
                .andExpect(status().isForbidden());
    }

    // SEC-11: Internal API Key không hợp lệ.
    @Test
    void shouldRejectInvalidInternalKey()
            throws Exception {

        mockMvc.perform(
                    get(INTERNAL_COUNT)
                            .param("userId", "3")
                            .header(
                                    INTERNAL_HEADER,
                                    "invalid-test-key"
                            )
                )
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error")
                        .value("UNAUTHORIZED"));
    }

    // SEC-12: Admin Service được gọi API nội bộ.
    @Test
    void shouldAllowAdminService()
            throws Exception {

        mockMvc.perform(
                    get(INTERNAL_COUNT)
                            .param("userId", "3")
                            .header(INTERNAL_HEADER, ADMIN_KEY)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.service")
                        .value("ADMIN"));
    }

    // SEC-13: User Service không có quyền gọi API này.
    @Test
    void shouldRejectUserService()
            throws Exception {

        mockMvc.perform(
                    get(INTERNAL_COUNT)
                            .param("userId", "3")
                            .header(INTERNAL_HEADER, USER_KEY)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error")
                        .value("FORBIDDEN"));
    }

    // SEC-14: Book Service không có quyền gọi API này.
    @Test
    void shouldRejectBookService()
            throws Exception {

        mockMvc.perform(
                    get(INTERNAL_COUNT)
                            .param("userId", "3")
                            .header(INTERNAL_HEADER, BOOK_KEY)
                )
                .andExpect(status().isForbidden());
    }

    // SEC-15: Không chấp nhận đồng thời JWT và API Key.
    @Test
    void shouldRejectMultipleAuthenticationMethods()
            throws Exception {

        mockMvc.perform(
                    get(INTERNAL_COUNT)
                            .param("userId", "3")
                            .header(INTERNAL_HEADER, ADMIN_KEY)
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("ADMIN")
                            )
                )
                .andExpect(status().isUnauthorized());
    }

    // SEC-16: Endpoint chưa được cấp quyền.
    @Test
    void shouldRejectUnconfiguredEndpoint()
            throws Exception {

        mockMvc.perform(
                    get("/api/v1/test/unconfigured")
                            .header(
                                    HttpHeaders.AUTHORIZATION,
                                    bearer("ADMIN")
                            )
                )
                .andExpect(status().isForbidden());
    }

    /**
     * Tạo JWT giả lập theo vai trò.
     *
     * @param role Vai trò cần kiểm thử.
     * @param expired true nếu cần JWT hết hạn.
     * @return Chuỗi JWT đã ký.
     */
    private String createToken(
            String role,
            boolean expired
    ) {

        Instant now = Instant.now();

        Instant issuedAt = expired
                ? now.minusSeconds(3600)
                : now;

        Instant expiration = expired
                ? now.minusSeconds(60)
                : now.plusSeconds(1800);

        SecretKey key = new SecretKeySpec(
                JWT_SECRET.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );

        return Jwts.builder()
                .issuer("libhub-user-service")
                .audience()
                    .add("libhub-api")
                    .and()
                .subject("3")
                .claim("userId", 3)
                .claim("role", role)
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiration))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Tạo giá trị Authorization Header.
     *
     * @param role Vai trò người dùng giả lập.
     * @return Bearer Token hợp lệ.
     */
    private String bearer(String role) {

        return "Bearer " + createToken(role, false);
    }

    /*
     * TEST CONTROLLER
     *
     * Chỉ phục vụ kiểm thử tầng bảo mật.
     * Không thực hiện nghiệp vụ thực tế.
     * Không truy vấn hoặc thay đổi BorrowDB.
     *
     * HTTP 200 ở đây chỉ có nghĩa là Request
     * đã vượt qua tầng xác thực và phân quyền.
     */
    @RestController
    static class TestController {

        // Giả lập API tạo phiếu mượn.
        @PostMapping("/api/v1/borrows")
        public Map<String, Object> createBorrow(
                Authentication authentication
        ) {

            // Lấy danh tính đã được JWT Filter xác thực.
            AuthenticatedUser user =
                    (AuthenticatedUser)
                            authentication.getPrincipal();

            return Map.of(
                    "userId", user.userId(),
                    "role", user.role().name()
            );
        }

        // Giả lập API xem danh sách phiếu.
        @GetMapping("/api/v1/borrows")
        public Map<String, Object> listBorrows() {

            return Map.of("success", true);
        }

        // Giả lập API duyệt phiếu mượn.
        @PutMapping("/api/v1/borrows/{id}/approve")
        public Map<String, Object> approveBorrow() {

            return Map.of("success", true);
        }

        // Giả lập API nội bộ dành cho Admin Service.
        @GetMapping(
                "/api/v1/internal/borrows/unreturned-count"
        )
        public Map<String, Object> countUnreturned(
                Authentication authentication
        ) {

            // Principal lúc này là danh tính Service.
            return Map.of(
                    "service",
                    authentication.getPrincipal().toString()
            );
        }

        // Endpoint giả lập chưa được cấp quyền.
        @GetMapping("/api/v1/test/unconfigured")
        public Map<String, Object> unconfigured() {

            return Map.of("success", true);
        }
    }
}