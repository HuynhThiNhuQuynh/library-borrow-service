/*
 * FILE: JwtTestSupport.java
 * VAI TRÒ: Tạo RSA keypair chỉ phục vụ test; ghi public key vào thư mục tạm.
 * Không lưu private key của User Service, không yêu cầu JWT_SECRET khi test.
 */
package com.library.borrow_service.security;

import io.jsonwebtoken.Jwts;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.core.io.ByteArrayResource;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Date;
import java.time.Instant;

public abstract class JwtTestSupport {
    public static final String ISSUER = "urn:library:user-service";
    public static final String AUDIENCE = "library-api";
    public static final String KID = "user-access-v1";
    public static final String SID = "9a08ade9-fcd7-4333-8278-1b43a16202a1";
    public static final KeyPair KEYS;
    public static final byte[] PUBLIC_PEM;
    private static final Path PUBLIC_PATH;
    static {
        try {
            var gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            KEYS = gen.generateKeyPair();
            PUBLIC_PEM = ("-----BEGIN PUBLIC KEY-----\n"
                    + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(KEYS.getPublic().getEncoded())
                    + "\n-----END PUBLIC KEY-----\n").getBytes(StandardCharsets.US_ASCII);
            PUBLIC_PATH = Files.createTempFile("libhub-test-public-", ".pem");
            Files.write(PUBLIC_PATH, PUBLIC_PEM);
            PUBLIC_PATH.toFile().deleteOnExit();
        } catch (Exception ex) { throw new ExceptionInInitializerError(ex); }
    }
    @DynamicPropertySource
    static void testPublicKey(DynamicPropertyRegistry registry) {
        registry.add("jwt.public-key-location", () -> PUBLIC_PATH.toUri().toString());
        registry.add("internal-security.user-service-key", () -> "TEST_ONLY_USER_SERVICE_KEY_1234567890");
        registry.add("internal-security.book-service-key", () -> "TEST_ONLY_BOOK_SERVICE_KEY_1234567890");
        registry.add("internal-security.admin-service-key", () -> "TEST_ONLY_ADMIN_SERVICE_KEY_1234567890");
    }
    public static ByteArrayResource keyResource() { return new ByteArrayResource(PUBLIC_PEM); }
    public static io.jsonwebtoken.JwtBuilder tokenBuilder() {
        Instant now = Instant.now().minusSeconds(1);
        return Jwts.builder().header().keyId(KID).type("at+jwt").and()
                .issuer(ISSUER).audience().add(AUDIENCE).and()
                .subject("3").claim("sid",SID).issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(3600)));
    }
    public static String sign(io.jsonwebtoken.JwtBuilder b) {
        return b.signWith(KEYS.getPrivate(), Jwts.SIG.RS256).compact();
    }
}
