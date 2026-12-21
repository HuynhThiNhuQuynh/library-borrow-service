/*
 * FILE: JwtService.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 * VAI TRÒ:
 * - Xác minh access token RS256 bằng PUBLIC KEY của User Service.
 * - Kiểm tra issuer, audience, kid, typ, sub, sid, iat và exp.
 * - Lấy quyền từ phiên đã introspect, không lấy role từ JWT hoặc HTTP Header.
 * - Không lưu, sử dụng hoặc yêu cầu RSA private key.
 */
package com.library.borrow_service.security;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.client.user.TokenIntrospectionClient;
import io.jsonwebtoken.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

@Service
public class JwtService {
    private final JwtParser parser;
    private final String keyId;
    private final TokenIntrospectionClient introspection;

    public JwtService(@Value("${jwt.public-key-location}") Resource publicKey,
                      @Value("${jwt.issuer}") String issuer,
                      @Value("${jwt.audience}") String audience,
                      @Value("${jwt.key-id}") String keyId,
                      TokenIntrospectionClient introspection) {
        this.keyId = keyId;
        this.introspection = introspection;
        if (issuer.isBlank() || audience.isBlank() || keyId.isBlank()) {
            throw new IllegalStateException("Missing JWT configuration");
        }
        this.parser = Jwts.parser().verifyWith(readPublicKey(publicKey))
                .clockSkewSeconds(30).requireIssuer(issuer).requireAudience(audience).build();
    }

    // Phân tích PEM chuẩn SubjectPublicKeyInfo, không chấp nhận private key.
    private static RSAPublicKey readPublicKey(Resource resource) {
        try (var stream = resource.getInputStream()) {
            String pem = new String(stream.readAllBytes(), StandardCharsets.US_ASCII).trim();
            String begin = "-----BEGIN PUBLIC KEY-----";
            String end = "-----END PUBLIC KEY-----";
            if (!pem.startsWith(begin) || !pem.endsWith(end)) {
                throw new IllegalArgumentException("Expected RSA public key PEM");
            }
            String body = pem.substring(begin.length(), pem.length() - end.length())
                    .replaceAll("\\s", "");
            var key = (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(body)));
            if (key.getModulus().bitLength() < 2048) {
                throw new IllegalArgumentException("RSA key too short");
            }
            return key;
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot load valid RSA public key from jwt.public-key-location");
        }
    }

    // Chỉ sử dụng claims sau khi kiểm tra chữ ký; không introspect token lỗi.
    public AuthenticatedUser validateAndExtract(String token) {
        if (token == null || token.isBlank()) throw unauthorized();
        final String subject;
        final String sessionId;
        final Integer userId;
        try {
            Jws<Claims> jws = parser.parseSignedClaims(token);
            var header = jws.getHeader();
            if (!"RS256".equals(header.getAlgorithm())
                    || !"at+jwt".equals(header.getType())
                    || !keyId.equals(header.getKeyId())) throw unauthorized();

            Claims claims = jws.getPayload();
            subject = claims.getSubject();
            sessionId = claims.get("sid", String.class);
            Date issuedAt = claims.getIssuedAt();
            Date expiresAt = claims.getExpiration();
            if (subject == null || !subject.matches("[1-9][0-9]{0,9}")
                    || sessionId == null || !sessionId.matches("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
                    || issuedAt == null || expiresAt == null
                    || issuedAt.toInstant().isAfter(Instant.now().plusSeconds(30))
                    || !expiresAt.toInstant().isAfter(Instant.now().minusSeconds(30))
                    || !expiresAt.after(issuedAt)
                    || expiresAt.toInstant().isAfter(issuedAt.toInstant().plusSeconds(3600))) throw unauthorized();
            userId = Integer.valueOf(subject);
        } catch (JwtException | IllegalArgumentException ex) {
            throw unauthorized();
        }

        // Tách lời gọi mạng khỏi khối catch JWT: lỗi User Service phải trả 503, không biến thành 401.
        var roles = introspection.getActiveRoles(token, subject, sessionId);
        if (roles == null || roles.isEmpty()) throw new BusinessException(ErrorCode.FORBIDDEN);
        return new AuthenticatedUser(userId, subject, roles, sessionId);
    }

    private BusinessException unauthorized() {
        return new BusinessException(ErrorCode.UNAUTHORIZED);
    }
}
