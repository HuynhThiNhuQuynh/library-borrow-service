/*
 * FILE: TokenIntrospectionClientTests.java
 * VAI TRÒ: Kiểm tra form-urlencoded, dữ liệu bare JSON, phiên và lỗi User.
 */
package com.library.borrow_service.client.user;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.exception.BusinessException;
import org.junit.jupiter.api.*;
import org.springframework.http.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class TokenIntrospectionClientTests {
    private MockRestServiceServer server;
    private TokenIntrospectionClient client;
    @BeforeEach void setup() {
        var b = RestClient.builder().baseUrl("http://localhost:15001")
                .defaultHeader("X-Internal-Api-Key","TEST_ONLY_BORROW_TO_USER_KEY_123456789");
        server = MockRestServiceServer.bindTo(b).build();
        client = new TokenIntrospectionClient(b.build());
    }
    @AfterEach void verify() { server.verify(); }
    private void reply(String json) {
        server.expect(requestTo("http://localhost:15001/api/v1/internal/oauth2/introspect"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Api-Key","TEST_ONLY_BORROW_TO_USER_KEY_123456789"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().string("token=test.jwt&token_type_hint=access_token"))
                .andRespond(withSuccess(json,MediaType.APPLICATION_JSON));
    }
    private void error(ErrorCode expected) {
        assertEquals(expected,assertThrows(BusinessException.class,
                () -> client.getActiveRoles("test.jwt","3","test-sid")).getErrorCode());
    }
    @Test void active() {
        reply("{\"active\":true,\"sub\":\"3\",\"sid\":\"test-sid\",\"roles\":[\"READER\",\"LIBRARIAN\"]}");
        assertEquals(Set.of(UserRole.READER,UserRole.LIBRARIAN),client.getActiveRoles("test.jwt","3","test-sid"));
    }
    @Test void inactive() { reply("{\"active\":false}"); error(ErrorCode.UNAUTHORIZED); }
    @Test void mismatchedIdentity() {
        reply("{\"active\":true,\"sub\":\"4\",\"sid\":\"test-sid\",\"roles\":[\"READER\"]}");
        error(ErrorCode.UNAUTHORIZED);
    }
    @Test void malformed() { reply("{\"data\":{\"active\":true}}"); error(ErrorCode.SERVICE_UNAVAILABLE); }
    @Test void noPermission() {
        server.expect(requestTo("http://localhost:15001/api/v1/internal/oauth2/introspect"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));
        error(ErrorCode.SERVICE_UNAVAILABLE);
    }
}
