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
 * - Kiểm tra Response lỗi HTTP 401 và 403 theo ApiResponse.
 * - Kiểm tra success, messageCode, message và data = null.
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

import com.library.borrow_service.client.user.TokenIntrospectionClient;
import com.library.borrow_service.service.BorrowQueryService;
import com.library.borrow_service.service.BorrowCreationService;
import com.library.borrow_service.service.BorrowLifecycleService;
import com.library.borrow_service.dto.response.ApproveBorrowResponse;
import com.library.borrow_service.dto.response.RejectBorrowResponse;
import com.library.borrow_service.dto.response.ReturnBorrowResponse;
import com.library.borrow_service.dto.response.CreateBorrowResponse;
import com.library.borrow_service.enums.BorrowStatus;
import com.library.borrow_service.enums.MembershipTier;
import java.math.BigDecimal;
import com.library.borrow_service.dto.response.BorrowPageResponse;
import com.library.borrow_service.dto.response.UnreturnedCountResponse;
import com.library.borrow_service.enums.UserRole;
import com.library.borrow_service.enums.InternalService;
import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.enums.ErrorCode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;


import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.nullValue;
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




        "internal-security.user-service-key="
                + "TEST_ONLY_USER_SERVICE_KEY_1234567890",

        "internal-security.book-service-key="
                + "TEST_ONLY_BOOK_SERVICE_KEY_1234567890",

        "internal-security.admin-service-key="
                + "TEST_ONLY_ADMIN_SERVICE_KEY_1234567890"
})
@Import(SecurityIntegrationTests.TestController.class)
class SecurityIntegrationTests extends JwtTestSupport {

    // Các khóa phải khớp với cấu hình Test phía trên.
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

    // Endpoint xem danh sách phiếu mượn của độc giả đang đăng nhập.
    private static final String MY_BORROWS =
            "/api/v1/borrows/me";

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

    @MockitoBean
    private TokenIntrospectionClient introspection;

    @MockitoBean
    private BorrowQueryService queryService;

    @MockitoBean
    private BorrowCreationService creation;

    @MockitoBean
    private BorrowLifecycleService lifecycle;
    private MockMvc mockMvc;

    /*
     * Khởi tạo MockMvc với Spring Security thực tế.
     * Không cần mở HTTP Server tại port 5003.
     */
    @BeforeEach
    void setUp() {

        var page = new BorrowPageResponse(List.of(), 1, 20, 0, 0);
        when(queryService.listAll(any(),isNull(),isNull(),eq(1),eq(20))).thenReturn(page);
        when(queryService.myBorrows(any(),isNull(),eq(1),eq(20))).thenReturn(page);
        when(queryService.countUnreturned(eq(InternalService.ADMIN),eq(3))).thenReturn(new UnreturnedCountResponse(3, 2));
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
                .andExpect(unauthorizedResponse());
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
                .andExpect(unauthorizedResponse());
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
                .andExpect(unauthorizedResponse());
    }

    // SEC-04: Reader được phép tạo phiếu mượn.
    @Test
    void shouldAllowReaderToCreateBorrow()
            throws Exception {

        when(creation.create(argThat(actor -> actor != null && actor.isOwner(3)), any(), eq("test-create-3")))
                .thenReturn(new CreateBorrowResponse(10, BorrowStatus.PENDING, MembershipTier.FREE,
                    BigDecimal.valueOf(100000), BigDecimal.ZERO, BigDecimal.valueOf(100000),
                    Instant.parse("2026-12-31T00:00:00Z")));
        mockMvc.perform(post(BORROWS)
                .header(HttpHeaders.AUTHORIZATION, bearer("READER"))
                .header("Idempotency-Key", "test-create-3")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"items\":[{\"bookId\":1,\"quantity\":1}]}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotency-Key", "test-create-3"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.messageCode").value("BORROW_CREATE_SUCCESS"))
                .andExpect(jsonPath("$.data.ticketId").value(10));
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
                .andExpect(forbiddenResponse());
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
                .andExpect(forbiddenResponse());
    }

    // SEC-09: Librarian được duyệt phiếu.
    @Test
    void shouldAllowLibrarianToApproveBorrow()
            throws Exception {

        Instant now = Instant.parse("2026-12-20T00:00:00Z");
        when(lifecycle.approve(any(),eq(1),isNull())).thenReturn(new ApproveBorrowResponse(1,
                BorrowStatus.APPROVED,3,now,null,now,now.plusSeconds(14*86400L)));
        mockMvc.perform(put(APPROVE).header(HttpHeaders.AUTHORIZATION,bearer("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageCode").value("BORROW_APPROVE_SUCCESS"))
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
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
                .andExpect(status().isForbidden())
                .andExpect(forbiddenResponse());
    }


    @Test
    void readerCannotRejectOrReturn() throws Exception {
        for(String action : List.of("reject","return")) {
            mockMvc.perform(put("/api/v1/borrows/1/"+action)
                    .header(HttpHeaders.AUTHORIZATION,bearer("READER")))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(lifecycle);
    }

    @Test
    void librarianCanReject() throws Exception {
        when(lifecycle.reject(any(),eq(1),any())).thenReturn(new RejectBorrowResponse(1,
                BorrowStatus.REJECTED,BigDecimal.valueOf(150000),3,Instant.parse("2026-12-20T00:00:00Z"),"Không giao sách"));
        mockMvc.perform(put("/api/v1/borrows/1/reject")
                .header(HttpHeaders.AUTHORIZATION,bearer("LIBRARIAN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"rejectReason\":\"Không giao sách\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messageCode").value("BORROW_REJECT_SUCCESS"));
    }

    @Test
    void librarianCanReturn() throws Exception {
        when(lifecycle.returnBorrow(any(),eq(1),any())).thenReturn(new ReturnBorrowResponse(1,
                BorrowStatus.RETURNED,Instant.parse("2026-12-20T00:00:00Z"),1,
                BigDecimal.valueOf(150000),BigDecimal.valueOf(10000),BigDecimal.ZERO,
                BigDecimal.valueOf(10000),BigDecimal.valueOf(10000),BigDecimal.ZERO,BigDecimal.valueOf(140000)));
        mockMvc.perform(put("/api/v1/borrows/1/return")
                .header(HttpHeaders.AUTHORIZATION,bearer("LIBRARIAN"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"itemsCondition\":[{\"bookId\":1,\"condition\":\"GOOD\",\"damageFee\":0}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messageCode").value("BORROW_RETURN_SUCCESS"))
                .andExpect(jsonPath("$.data.refundedAmount").value(140000));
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
                .andExpect(unauthorizedResponse());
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
                .andExpect(jsonPath("$.data.count").value(2));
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
                .andExpect(forbiddenResponse());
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
                .andExpect(status().isForbidden())
                .andExpect(forbiddenResponse());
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
                .andExpect(status().isUnauthorized())
                .andExpect(unauthorizedResponse());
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
                .andExpect(status().isForbidden())
                .andExpect(forbiddenResponse());
    }

    // SEC-17: Chưa xác thực không được xem phiếu mượn cá nhân.
    @Test
    void shouldRejectUnauthenticatedMyBorrows() throws Exception {
        mockMvc.perform(get(MY_BORROWS))
                .andExpect(status().isUnauthorized())
                .andExpect(unauthorizedResponse());
    }

    // SEC-18: Reader được xem phiếu của mình bằng danh tính từ JWT.
    @Test
    void shouldAllowReaderToListMyBorrows() throws Exception {
        mockMvc.perform(get(MY_BORROWS)
                        .header(HttpHeaders.AUTHORIZATION, bearer("READER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(1));
    }

    // SEC-19: Librarian không được truy cập Endpoint dành riêng cho Reader.
    @Test
    void shouldRejectLibrarianListingMyBorrows() throws Exception {
        mockMvc.perform(get(MY_BORROWS)
                        .header(HttpHeaders.AUTHORIZATION, bearer("LIBRARIAN")))
                .andExpect(status().isForbidden())
                .andExpect(forbiddenResponse());
    }

    // SEC-20: Admin không được truy cập Endpoint dành riêng cho Reader.
    @Test
    void shouldRejectAdminListingMyBorrows() throws Exception {
        mockMvc.perform(get(MY_BORROWS)
                        .header(HttpHeaders.AUTHORIZATION, bearer("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(forbiddenResponse());
    }

    // SEC-21: API Key hợp lệ không thay thế quyền ROLE_READER.
    @Test
    void shouldRejectAdminServiceListingMyBorrows() throws Exception {
        mockMvc.perform(get(MY_BORROWS)
                        .header(INTERNAL_HEADER, ADMIN_KEY))
                .andExpect(status().isForbidden())
                .andExpect(forbiddenResponse());
    }

    /**
     * Kiểm tra cấu trúc JSON lỗi chung của LibHub.
     * @param messageCode Mã lỗi mong đợi.
     * @return Matcher kiểm tra bốn trường ApiResponse và loại bỏ trường cũ.
     */
    private ResultMatcher errorResponse(String messageCode) {
        return result -> {
            content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON).match(result);
            jsonPath("$.success").value(false).match(result);
            jsonPath("$.messageCode").value(messageCode).match(result);
            jsonPath("$.message").isNotEmpty().match(result);
            // Kiểm tra data tồn tại ngay cả khi giá trị là null.
            jsonPath("$.data").hasJsonPath().match(result);
            jsonPath("$.data").value(nullValue()).match(result);
            jsonPath("$.error").doesNotHaveJsonPath().match(result);
            jsonPath("$.details").doesNotHaveJsonPath().match(result);
        };
    }

    /**
     * Kiểm tra JSON lỗi 401 và header xác thực Bearer.
     * HTTP Status được kiểm tra riêng trong từng test.
     */
    private ResultMatcher unauthorizedResponse() {
        return result -> {
            errorResponse("UNAUTHORIZED").match(result);
            header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer").match(result);
        };
    }

    /** Kiểm tra JSON lỗi phân quyền 403. */
    private ResultMatcher forbiddenResponse() {
        return errorResponse("FORBIDDEN");
    }

    /**
     * Tạo JWT giả lập theo vai trò.
     *
     * @param role Vai trò cần kiểm thử.
     * @param expired true nếu cần JWT hết hạn.
     * @return Chuỗi JWT đã ký.
     */
    private String createToken(String role, boolean expired) {
        var builder = tokenBuilder();
        if (expired) {
            Instant now = Instant.now();
            builder.issuedAt(Date.from(now.minusSeconds(3600))).expiration(Date.from(now.minusSeconds(100)));
        }
        String token = sign(builder);
        when(introspection.getActiveRoles(token, "3", SID)).thenReturn(Set.of(UserRole.valueOf(role)));
        return token;
    }

    @Test
    void shouldReturn503IfIntrospectionUnavailable() throws Exception {
        String token = sign(tokenBuilder());
        when(introspection.getActiveRoles(token, "3", SID))
            .thenThrow(new BusinessException(ErrorCode.SERVICE_UNAVAILABLE));
        mockMvc.perform(get(MY_BORROWS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isServiceUnavailable()).andExpect(errorResponse("SERVICE_UNAVAILABLE"));
    }

    @Test
    void shouldReturn401IfSessionRevoked() throws Exception {
        String token = sign(tokenBuilder());
        when(introspection.getActiveRoles(token, "3", SID))
            .thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED));
        mockMvc.perform(get(MY_BORROWS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized()).andExpect(unauthorizedResponse());
    }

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

        // Giả lập API nội bộ dành cho Admin Service.
        @GetMapping("/api/v1/test/unconfigured")
        public Map<String, Object> unconfigured() {

            return Map.of("success", true);
        }
    }
}
