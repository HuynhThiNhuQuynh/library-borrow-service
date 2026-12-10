/*
 * FILE: JwtService.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 *
 * VAI TRÒ:
 * - Xác thực chữ ký JWT do User Service cấp phát.
 * - Chỉ chấp nhận Token sử dụng thuật toán HS256.
 * - Kiểm tra Issuer, Audience và thời hạn Token.
 * - Kiểm tra các Claims bắt buộc.
 * - Chuyển dữ liệu JWT thành AuthenticatedUser.
 *
 * NGUYÊN TẮC:
 * - Borrow Service không cấp phát JWT.
 * - Không tin cậy Claims trước khi xác thực chữ ký.
 * - Không sử dụng userId từ Request Body làm danh tính.
 * - Không ghi JWT hoặc khóa bí mật vào Log.
 *
 * LƯU Ý:
 * - Tương thích với thư viện JJWT 0.12.6.
 * - Không sử dụng sig().clear() để tránh lỗi khởi tạo.
 * - Xác thực JWT cục bộ không thay thế Token Introspection.
 * - Gateway chịu trách nhiệm kiểm tra trạng thái phiên
 *   trong kiến trúc triển khai chính thức.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.UserRole;
import com.library.borrow_service.exception.BusinessException;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

// Đăng ký JwtService vào Spring Application Context.
@Service
public class JwtService {

    // Bộ phân tích JWT được khởi tạo một lần
    // và tái sử dụng cho các Request.
    private final JwtParser jwtParser;

    /**
     * Constructor Injection.
     *
     * Đọc các thuộc tính JWT từ application.yml
     * và khởi tạo bộ xác thực Token.
     *
     * @param secret Khóa bí mật xác thực chữ ký JWT.
     * @param issuer Dịch vụ cấp phát Token hợp lệ.
     * @param audience Đối tượng sử dụng Token hợp lệ.
     */
    public JwtService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.issuer}") String issuer,
            @Value("${jwt.audience}") String audience
    ) {

        // ==========================================
        // 1. KIỂM TRA CẤU HÌNH JWT SECRET
        // ==========================================

        // Không cho phép khóa bí mật rỗng.
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException(
                    "JWT Secret must not be empty"
            );
        }

        // Chuyển khóa bí mật thành mảng byte UTF-8.
        byte[] keyBytes =
                secret.getBytes(StandardCharsets.UTF_8);

        // HS256 yêu cầu khóa tối thiểu 256 bit (32 byte).
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                    "JWT Secret must contain at least 32 bytes"
            );
        }

        // Tạo khóa HMAC sử dụng thuật toán HmacSHA256.
        SecretKey signingKey = new SecretKeySpec(
                keyBytes,
                "HmacSHA256"
        );

        // ==========================================
        // 2. KHỞI TẠO JWT PARSER
        // ==========================================

        // Không gọi sig().clear() vì có thể gây lỗi
        // danh sách thuật toán rỗng trong JJWT 0.12.6.
        //
        // Thuật toán HS256 sẽ được kiểm tra bắt buộc
        // sau khi xác thực chữ ký và trước khi sử dụng
        // bất kỳ thông tin danh tính nào từ Token.

        this.jwtParser = Jwts.parser()

                // Sử dụng khóa để xác thực chữ ký JWT.
                .verifyWith(signingKey)

                // Kiểm tra nguồn cấp phát Token.
                .requireIssuer(issuer)

                // Kiểm tra đối tượng sử dụng Token.
                .requireAudience(audience)

                // Hoàn thành cấu hình JWT Parser.
                .build();
    }

    /**
     * Xác thực JWT và trích xuất danh tính người dùng.
     *
     * Các bước:
     * 1. Kiểm tra Token không rỗng.
     * 2. Xác thực chữ ký, Issuer và Audience.
     * 3. Kiểm tra thuật toán HS256.
     * 4. Kiểm tra các Claims bắt buộc.
     * 5. Kiểm tra thời hạn Token.
     * 6. Chuyển đổi role thành UserRole.
     * 7. Trả về AuthenticatedUser.
     *
     * @param token JWT dạng chuỗi, không gồm tiền tố Bearer.
     * @return Danh tính người dùng đã xác thực.
     * @throws BusinessException Nếu Token không hợp lệ.
     */
    public AuthenticatedUser validateAndExtract(String token) {

        // ==========================================
        // 1. KIỂM TRA TOKEN ĐẦU VÀO
        // ==========================================

        if (token == null || token.isBlank()) {
            throw new BusinessException(
                    ErrorCode.UNAUTHORIZED
            );
        }

        try {

            // ======================================
            // 2. XÁC THỰC CHỮ KÝ JWT
            // ======================================

            // Phân tích và xác thực JWT có chữ ký.
            // Không chấp nhận JWT không được ký.
            Jws<Claims> signedClaims =
                    jwtParser.parseSignedClaims(token);

            // ======================================
            // 3. KIỂM TRA THUẬT TOÁN CHỮ KÝ
            // ======================================

            // Chỉ chấp nhận HS256 theo thiết kế LibHub.
            // Từ chối mọi thuật toán khác trước khi
            // sử dụng thông tin danh tính từ Token.
            String algorithm =
                    signedClaims.getHeader().getAlgorithm();

            if (!"HS256".equals(algorithm)) {
                throw new BusinessException(
                        ErrorCode.UNAUTHORIZED
                );
            }

            // ======================================
            // 4. TRÍCH XUẤT CLAIMS
            // ======================================

            // Chỉ sử dụng Claims sau khi xác thực
            // chữ ký và kiểm tra thuật toán thành công.
            Claims claims = signedClaims.getPayload();

            // ID người dùng trong UserDB.
            Integer userId =
                    claims.get("userId", Integer.class);

            // Định danh người dùng.
            String subject = claims.getSubject();

            // Vai trò người dùng.
            String roleValue =
                    claims.get("role", String.class);

            // Định danh duy nhất của Token.
            String tokenId = claims.getId();

            // Thời điểm cấp phát Token.
            Date issuedAt = claims.getIssuedAt();

            // Thời điểm Token hết hạn.
            Date expiration = claims.getExpiration();

            // ======================================
            // 5. KIỂM TRA CLAIMS BẮT BUỘC
            // ======================================

            if (userId == null || userId <= 0
                    || subject == null || subject.isBlank()
                    || roleValue == null || roleValue.isBlank()
                    || tokenId == null || tokenId.isBlank()
                    || issuedAt == null
                    || expiration == null) {

                throw new BusinessException(
                        ErrorCode.UNAUTHORIZED
                );
            }

            // Theo hợp đồng JWT đề xuất của LibHub,
            // sub là userId biểu diễn dưới dạng String.
            if (!subject.equals(userId.toString())) {
                throw new BusinessException(
                        ErrorCode.UNAUTHORIZED
                );
            }

            // ======================================
            // 6. KIỂM TRA THỜI HẠN TOKEN
            // ======================================

            // Lấy thời điểm hiện tại của hệ thống.
            Instant now = Instant.now();

            // Từ chối các trường hợp:
            // - Token được cấp trong tương lai.
            // - Token đã hết hạn.
            // - Thời điểm hết hạn không hợp lệ.
            if (issuedAt.toInstant().isAfter(now)
                    || !expiration.toInstant().isAfter(now)
                    || !expiration.after(issuedAt)) {

                throw new BusinessException(
                        ErrorCode.UNAUTHORIZED
                );
            }

            // ======================================
            // 7. KIỂM TRA VAI TRÒ NGƯỜI DÙNG
            // ======================================

            // Chỉ chấp nhận các vai trò:
            // READER, LIBRARIAN và ADMIN.
            UserRole role = UserRole.valueOf(roleValue);

            // ======================================
            // 8. TẠO DANH TÍNH ĐÃ XÁC THỰC
            // ======================================

            // Trả về thông tin người dùng để Filter
            // đưa vào Spring SecurityContext.
            return new AuthenticatedUser(
                    userId,
                    subject,
                    role,
                    tokenId
            );

        } catch (JwtException | IllegalArgumentException ex) {

            // Xử lý các trường hợp:
            // - JWT hết hạn.
            // - JWT sai chữ ký.
            // - JWT sai định dạng.
            // - JWT sai Issuer hoặc Audience.
            // - Claims sai kiểu dữ liệu.
            // - Vai trò không hợp lệ.
            //
            // Không trả thông tin kỹ thuật chi tiết
            // hoặc dữ liệu bí mật cho Client.

            throw new BusinessException(
                    ErrorCode.UNAUTHORIZED,
                    ex
            );
        }
    }
}