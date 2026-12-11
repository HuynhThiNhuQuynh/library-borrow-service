/*
 * FILE: JwtServiceTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Unit Testing
 *
 * VAI TRÒ:
 * - Kiểm thử chức năng xác thực JWT của JwtService.
 * - Kiểm tra chữ ký, thời hạn và các Claims bắt buộc.
 * - Đảm bảo JWT không hợp lệ bị từ chối.
 *
 * PHẠM VI:
 * - Không khởi động Spring Boot.
 * - Không kết nối PostgreSQL.
 * - Không gọi User Service thực tế.
 *
 * LƯU Ý:
 * - Các khóa trong file chỉ phục vụ kiểm thử.
 * - Tuyệt đối không sử dụng các khóa này khi triển khai.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.UserRole;
import com.library.borrow_service.exception.BusinessException;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTests {

    // Khóa giả lập dành riêng cho Unit Test.
    private static final String TEST_SECRET =
            "TEST_ONLY_JWT_SECRET_LIBHUB_1234567890";

    // Khóa khác dùng để kiểm tra chữ ký không hợp lệ.
    private static final String WRONG_SECRET =
            "TEST_ONLY_WRONG_SECRET_LIBHUB_12345678";

    // Issuer và Audience theo hợp đồng JWT hiện tại.
    private static final String ISSUER =
            "libhub-user-service";

    private static final String AUDIENCE =
            "libhub-api";

    private JwtService jwtService;

    /*
     * @BeforeEach:
     * Khởi tạo JwtService mới trước mỗi Test Case.
     * Không phụ thuộc vào Spring ApplicationContext.
     */
    @BeforeEach
    void setUp() {

        jwtService = new JwtService(
                TEST_SECRET,
                ISSUER,
                AUDIENCE
        );
    }

    // JWT-01: JWT hợp lệ.
    @Test
    void shouldExtractValidJwt() {

        String token = signToken(
                validTokenBuilder(),
                TEST_SECRET
        );

        AuthenticatedUser user =
                jwtService.validateAndExtract(token);

        // Kiểm tra danh tính được trích xuất.
        assertEquals(3, user.userId());
        assertEquals("3", user.subject());
        assertEquals(UserRole.READER, user.role());
        assertNotNull(user.tokenId());
    }

    // JWT-02: JWT đã hết hạn.
    @Test
    void shouldRejectExpiredJwt() {

        String token = signToken(
                validTokenBuilder()
                        .issuedAt(Date.from(
                                Instant.now().minusSeconds(3600)
                        ))
                        .expiration(Date.from(
                                Instant.now().minusSeconds(60)
                        )),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-03: JWT được ký bằng khóa khác.
    @Test
    void shouldRejectWrongSignature() {

        String token = signToken(
                validTokenBuilder(),
                WRONG_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-04: Issuer không đúng.
    @Test
    void shouldRejectWrongIssuer() {

        String token = signToken(
                validTokenBuilder()
                        .issuer("unknown-service"),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-05: Audience không đúng.
    @Test
    void shouldRejectWrongAudience() {

        String token = signToken(
                validTokenBuilder()
                        .audience()
                        .clear()
                        .add("unknown-api")
                        .and(),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-06: JWT thiếu Claim userId.
    @Test
    void shouldRejectMissingUserId() {

        String token = signToken(
                validTokenBuilder()
                        .claim("userId", null),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-07: Role không thuộc hệ thống LibHub.
    @Test
    void shouldRejectInvalidRole() {

        String token = signToken(
                validTokenBuilder()
                        .claim("role", "UNKNOWN_ROLE"),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-08: Subject không khớp với userId.
    @Test
    void shouldRejectMismatchedSubject() {

        String token = signToken(
                validTokenBuilder()
                        .subject("999"),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-09: Chuỗi không đúng định dạng JWT.
    @Test
    void shouldRejectMalformedJwt() {

        assertUnauthorized("invalid.jwt.token");
    }

    // JWT-10: Token rỗng.
    @Test
    void shouldRejectEmptyJwt() {

        assertUnauthorized("");
    }

    // JWT-11: JWT thiếu mã định danh jti.
    @Test
    void shouldRejectMissingTokenId() {

        String token = signToken(
                validTokenBuilder()
                        .id(null),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    // JWT-12: JWT không có thời hạn hết hiệu lực.
    @Test
    void shouldRejectMissingExpiration() {

        String token = signToken(
                validTokenBuilder()
                        .expiration(null),
                TEST_SECRET
        );

        assertUnauthorized(token);
    }

    /**
     * Tạo JwtBuilder chứa bộ Claims hợp lệ mặc định.
     *
     * Các Test Case có thể thay đổi từng Claim
     * để kiểm tra những trường hợp không hợp lệ.
     *
     * @return JwtBuilder chưa được ký.
     */
    private JwtBuilder validTokenBuilder() {

        Instant now = Instant.now();

        return Jwts.builder()
                .issuer(ISSUER)
                .audience()
                    .add(AUDIENCE)
                    .and()
                .subject("3")
                .claim("userId", 3)
                .claim("role", "READER")
                .id(UUID.randomUUID().toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(
                        now.plusSeconds(1800)
                ));
    }

    /**
     * Ký JWT bằng thuật toán HS256.
     *
     * @param builder Bộ Claims cần ký.
     * @param secret Khóa giả lập dùng để ký.
     * @return Chuỗi JWT hoàn chỉnh.
     */
    private String signToken(
            JwtBuilder builder,
            String secret
    ) {

        SecretKey key = new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );

        return builder
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Kiểm tra JWT không hợp lệ phải phát sinh
     * BusinessException với mã UNAUTHORIZED.
     *
     * @param token JWT cần kiểm tra.
     */
    private void assertUnauthorized(String token) {

        BusinessException exception = assertThrows(
                BusinessException.class,
                () -> jwtService.validateAndExtract(token)
        );

        assertEquals(
                ErrorCode.UNAUTHORIZED,
                exception.getErrorCode()
        );

        assertEquals(
                401,
                exception.getErrorCode()
                        .getHttpStatus().value()
        );
    }
}