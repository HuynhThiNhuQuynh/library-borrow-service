/*
 * FILE: JwtServiceTests.java
 * VAI TRÒ: Kiểm thử RS256, claims, phiên, roles và lỗi phụ thuộc.
 */
package com.library.borrow_service.security;

import com.library.borrow_service.client.user.TokenIntrospectionClient;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.UserRole;
import com.library.borrow_service.exception.BusinessException;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Date;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtServiceTests {
    private TokenIntrospectionClient introspection;
    private JwtService service;
    @BeforeEach void setup() {
        introspection = mock(TokenIntrospectionClient.class);
        service = new JwtService(JwtTestSupport.keyResource(), JwtTestSupport.ISSUER,
                JwtTestSupport.AUDIENCE, JwtTestSupport.KID, introspection);
    }
    private String valid() { return JwtTestSupport.sign(JwtTestSupport.tokenBuilder()); }
    private void rejects(String token) {
        assertEquals(ErrorCode.UNAUTHORIZED, assertThrows(BusinessException.class,
                () -> service.validateAndExtract(token)).getErrorCode());
        verifyNoInteractions(introspection);
    }
    @Test void validTokenRolesComeOnlyFromUser() {
        String t = JwtTestSupport.sign(JwtTestSupport.tokenBuilder().claim("role","ADMIN"));
        when(introspection.getActiveRoles(t,"3",JwtTestSupport.SID)).thenReturn(Set.of(UserRole.READER));
        var u = service.validateAndExtract(t);
        assertEquals(3,u.userId());
        assertEquals(JwtTestSupport.SID,u.sessionId());
        assertEquals(Set.of(UserRole.READER),u.roles());
    }
    @Test void multipleRoles() {
        String t = valid();
        when(introspection.getActiveRoles(t,"3",JwtTestSupport.SID)).thenReturn(Set.of(UserRole.ADMIN,UserRole.LIBRARIAN));
        assertTrue(service.validateAndExtract(t).hasRole(UserRole.LIBRARIAN));
    }
    @Test void malformed() { rejects("wrong.jwt.token"); }
    @Test void empty() { rejects(""); }
    @Test void wrongIssuer() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().issuer("bad"))); }
    @Test void wrongAudience() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().audience().clear().add("bad").and())); }
    @Test void wrongKid() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().header().keyId("bad").and())); }
    @Test void wrongType() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().header().type("JWT").and())); }
    @Test void missingSid() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().claim("sid",null))); }
    @Test void invalidSid() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().claim("sid","bad"))); }
    @Test void invalidSubject() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().subject("0"))); }
    @Test void missingExpiration() { rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().expiration(null))); }
    @Test void expired() {
        Instant i = Instant.now().minusSeconds(100);
        rejects(JwtTestSupport.sign(JwtTestSupport.tokenBuilder().issuedAt(Date.from(i.minusSeconds(60))).expiration(Date.from(i))));
    }
    @Test void wrongSignature() throws Exception {
        var gen = KeyPairGenerator.getInstance("RSA"); gen.initialize(2048);
        rejects(JwtTestSupport.tokenBuilder().signWith(gen.generateKeyPair().getPrivate(),Jwts.SIG.RS256).compact());
    }
    @Test void wrongAlgorithm() {
        rejects(JwtTestSupport.tokenBuilder().signWith(JwtTestSupport.KEYS.getPrivate(), Jwts.SIG.RS512).compact());
    }
    @Test void unavailablePropagates503() {
        String t = valid();
        when(introspection.getActiveRoles(t,"3",JwtTestSupport.SID)).thenThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, assertThrows(BusinessException.class,
                () -> service.validateAndExtract(t)).getErrorCode());
    }
    @Test void revokedPropagates401() {
        String t = valid();
        when(introspection.getActiveRoles(t,"3",JwtTestSupport.SID)).thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED));
        assertEquals(ErrorCode.UNAUTHORIZED,assertThrows(BusinessException.class,
                () -> service.validateAndExtract(t)).getErrorCode());
    }
}
