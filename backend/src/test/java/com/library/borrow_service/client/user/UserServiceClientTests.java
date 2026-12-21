/*
 * FILE: UserServiceClientTests.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: External Service Client Testing
 *
 * VAI TRÒ:
 * - Kiểm thử UserServiceClient bằng HTTP giả lập.
 * - Kiểm tra Request, Response và Header.
 * - Kiểm tra ánh xạ lỗi liên dịch vụ.
 * - Kiểm tra tính nhất quán của operationKey.
 *
 * NGUYÊN TẮC:
 * - Không gọi User Service thực tế.
 * - Không truy cập hoặc thay đổi BorrowDB.
 * - Không thực hiện giao dịch tiền thật.
 * - Chỉ sử dụng API Key và dữ liệu giả lập.
 */

package com.library.borrow_service.client.user;

import com.library.borrow_service.config.ExternalServiceProperties;
import com.library.borrow_service.config.RestClientConfig;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.MembershipTier;
import com.library.borrow_service.exception.BusinessException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.ObjectMapper;


import java.net.URI;
import java.net.SocketTimeoutException;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class UserServiceClientTests {

    // ==========================================
    // 1. DỮ LIỆU KIỂM THỬ
    // ==========================================

    private static final String BASE_URL =
            "http://localhost:15001";

    // API Key giả lập, không sử dụng khóa thực tế.
    private static final String API_KEY =
            "test-borrow-to-user-api-key-123456789";

    private static final String USER_URL =
            BASE_URL + "/api/v1/internal/users/3";

    private static final String HOLD_URL =
            BASE_URL + "/api/v1/internal/wallet/hold";

    private static final String RELEASE_URL =
            BASE_URL + "/api/v1/internal/wallet/release";

    private static final String DEDUCT_URL =
            BASE_URL + "/api/v1/internal/wallet/deduct";

    private static final String WALLET_URL = USER_URL + "/wallet";
    private MockRestServiceServer server;

    private UserServiceClient client;

    // ==========================================
    // 2. KHỞI TẠO MÔI TRƯỜNG KIỂM THỬ
    // ==========================================

    /**
     * Khởi tạo lại Client và Mock Server trước mỗi Test.
     *
     * @BeforeEach:
     * Đảm bảo mỗi Test Case hoạt động độc lập,
     * không sử dụng lại trạng thái của Test trước.
     */
    @BeforeEach
    void setUp() {

        // Tạo cấu hình Service giả lập.
        ExternalServiceProperties.ServiceEndpoint endpoint =
                new ExternalServiceProperties.ServiceEndpoint(
                        URI.create(BASE_URL),
                        API_KEY
                );

        ExternalServiceProperties properties =
                new ExternalServiceProperties(
                        Duration.ofSeconds(3),
                        Duration.ofSeconds(3),
                        endpoint,
                        endpoint,
                        endpoint
                );

        // Tái sử dụng cấu hình RestClient của project.
        RestClientConfig config =
                new RestClientConfig(properties);

        RestClient configuredClient =
                config.userRestClient(
                        RestClient.builder(),
                        config.externalHttpClient()
                );

        // Sao chép cấu hình Client để gắn Mock Server.
        RestClient.Builder builder =
                configuredClient.mutate();

        // Chặn HTTP Request và trả Response giả lập.
        server = MockRestServiceServer
                .bindTo(builder)
                .build();

        // Khởi tạo Client cần kiểm thử.
        client = new UserServiceClient(
                builder.build(),
                new ObjectMapper()
        );
    }

    /**
     * Kiểm tra tất cả HTTP Request mong đợi
     * đã được thực hiện sau mỗi Test Case.
     */
    @AfterEach
    void verifyRequests() {
        server.verify();
    }

    // Các test dùng HTTP giả lập, không chứng minh giao dịch thực tế đã commit.
    private static final String USER = """
        {"id":3,"userName":"reader3","fullName":"Reader Three","status":"ACTIVE","roles":["READER"],"membershipTier":"VIP","vipExpiredAt":"2030-01-01T00:00:00Z"}
        """;
    private static final String HOLD = """
        {"transactionId":18,"availableDelta":"-150000","heldDelta":"150000"}
        """;
    private static final String RELEASE = """
        {"transactionId":19,"availableDelta":"130000","heldDelta":"-130000"}
        """;
    private static final String DEDUCT = """
        {"transactionId":20,"availableDelta":"0","heldDelta":"-20000"}
        """;
    /** Tạo envelope thành công đúng contract. */
    private String ok(String code, String data) {
        return "{\"success\":true,\"messageCode\":\"" + code + "\",\"message\":\"OK\",\"data\":" + data + "}";
    }
    private void reply(String url, String code, String data) {
        server.expect(requestTo(url)).andRespond(withSuccess(ok(code,data), MediaType.APPLICATION_JSON));
    }
    private WalletHoldRequest hold() { return new WalletHoldRequest(3,"borrow-105","borrow-hold-105","150000"); }
    private WalletReleaseRequest release() { return new WalletReleaseRequest(3,"borrow-105","borrow-release-105"); }
    private WalletDeductRequest deduct() { return new WalletDeductRequest(3,"borrow-105","borrow-deduct-105","20000"); }
    /** Kiểm tra lỗi đã được ánh xạ sang mã lỗi Borrow. */
    private void assertError(ErrorCode code, Runnable action) {
        assertEquals(code, assertThrows(BusinessException.class, action::run).getErrorCode());
    }
    private void mockError(String url, HttpMethod method, HttpStatus status, String code) {
        server.expect(requestTo(url)).andExpect(method(method)).andRespond(withStatus(status).contentType(MediaType.APPLICATION_JSON)
            .body("{\"success\":false,\"messageCode\":\""+code+"\",\"message\":\"Error\",\"data\":null}"));
    }
    /** Đọc tài khoản và quyền từ envelope. */
    @Test
    void shouldGetActiveUser() {
        server.expect(requestTo(USER_URL)).andExpect(method(HttpMethod.GET)).andExpect(header("X-Internal-Api-Key",API_KEY)).andExpect(headerDoesNotExist("Authorization")).andRespond(withSuccess(ok("USER_GET_SUCCESS",USER),MediaType.APPLICATION_JSON));
        var data=client.getUserStatus(3); assertEquals(3,data.id()); assertTrue(data.isActive()); assertTrue(data.isReader()); assertEquals(MembershipTier.VIP,data.membershipTier());
    }

    /** Tài khoản bị khóa vẫn trả HTTP 200. */
    @Test
    void shouldGetBannedUser() {
        reply(USER_URL,"USER_GET_SUCCESS",USER.replace("ACTIVE","BANNED")); assertFalse(client.getUserStatus(3).isActive());
    }

    /** ID không hợp lệ không gửi HTTP. */
    @Test
    void shouldRejectInvalidId() {
        assertError(ErrorCode.INVALID_REQUEST,()->client.getUserStatus(0));
    }

    /** Không chấp nhận nhầm danh tính. */
    @Test
    void shouldRejectWrongId() {
        reply(USER_URL,"USER_GET_SUCCESS",USER.replace("\"id\":3","\"id\":99")); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Thiếu roles là sai contract. */
    @Test
    void shouldRejectMissingRoles() {
        reply(USER_URL,"USER_GET_SUCCESS",USER.replace("[\"READER\"]","null")); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Đọc số dư ví riêng. */
    @Test
    void shouldGetWallet() {
        reply(WALLET_URL,"WALLET_GET_SUCCESS","{\"availableBalance\":\"500000\",\"heldBalance\":\"0\"}"); assertEquals("500000",client.getWalletBalance(3).availableBalance());
    }

    /** Thiếu số dư không được chấp nhận. */
    @Test
    void shouldRejectMissingBalance() {
        reply(WALLET_URL,"WALLET_GET_SUCCESS","{\"heldBalance\":\"0\"}"); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getWalletBalance(3));
    }

    /** Số dư không âm. */
    @Test
    void shouldRejectNegativeBalance() {
        reply(WALLET_URL,"WALLET_GET_SUCCESS","{\"availableBalance\":\"-1\",\"heldBalance\":\"0\"}"); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getWalletBalance(3));
    }

    /** Kiểm tra body, key và delta HOLD. */
    @Test
    void shouldHoldSuccessfully() {
        server.expect(requestTo(HOLD_URL)).andExpect(method(HttpMethod.POST)).andExpect(header("X-Internal-Api-Key",API_KEY)).andExpect(headerDoesNotExist("Idempotency-Key")).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andExpect(jsonPath("$.userId").value(3)).andExpect(jsonPath("$.borrowReference").value("borrow-105")).andExpect(jsonPath("$.operationKey").value("borrow-hold-105")).andExpect(jsonPath("$.amount").value("150000")).andExpect(jsonPath("$.ticketId").doesNotHaveJsonPath()).andRespond(withSuccess(ok("WALLET_HOLD_SUCCESS",HOLD),MediaType.APPLICATION_JSON));
        assertEquals("-150000",client.holdDeposit(hold()).availableDelta());
    }

    /** Kiểm tra body, key và delta RELEASE. */
    @Test
    void shouldReleaseSuccessfully() {
        server.expect(requestTo(RELEASE_URL)).andExpect(method(HttpMethod.POST)).andExpect(header("X-Internal-Api-Key",API_KEY)).andExpect(headerDoesNotExist("Idempotency-Key")).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andExpect(jsonPath("$.userId").value(3)).andExpect(jsonPath("$.borrowReference").value("borrow-105")).andExpect(jsonPath("$.operationKey").value("borrow-release-105")).andExpect(jsonPath("$.amount").doesNotHaveJsonPath()).andExpect(jsonPath("$.ticketId").doesNotHaveJsonPath()).andRespond(withSuccess(ok("WALLET_RELEASE_SUCCESS",RELEASE),MediaType.APPLICATION_JSON));
        assertEquals("130000",client.releaseDeposit(release()).availableDelta());
    }

    /** Kiểm tra body, key và delta DEDUCT. */
    @Test
    void shouldDeductSuccessfully() {
        server.expect(requestTo(DEDUCT_URL)).andExpect(method(HttpMethod.POST)).andExpect(header("X-Internal-Api-Key",API_KEY)).andExpect(headerDoesNotExist("Idempotency-Key")).andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)).andExpect(jsonPath("$.userId").value(3)).andExpect(jsonPath("$.borrowReference").value("borrow-105")).andExpect(jsonPath("$.operationKey").value("borrow-deduct-105")).andExpect(jsonPath("$.amount").value("20000")).andExpect(jsonPath("$.ticketId").doesNotHaveJsonPath()).andRespond(withSuccess(ok("WALLET_DEDUCT_SUCCESS",DEDUCT),MediaType.APPLICATION_JSON));
        assertEquals("0",client.deductDeposit(deduct()).availableDelta());
    }

    /** Từ chối 0, số lẻ, âm, tràn BIGINT. */
    @Test
    void shouldRejectInvalidAmounts() {
        for(String amount: new String[]{"0","1.5","-1","01","9223372036854775808"}) assertError(ErrorCode.INVALID_REQUEST,()->client.holdDeposit(new WalletHoldRequest(3,"borrow-105","key",amount)));
    }

    /** Key rỗng không gửi HTTP. */
    @Test
    void shouldRejectBlankKey() {
        assertError(ErrorCode.INVALID_REQUEST,()->client.releaseDeposit(new WalletReleaseRequest(3,"borrow-105"," ")));
    }

    /** Delta giữ cọc phải khớp yêu cầu. */
    @Test
    void shouldRejectWrongHoldDelta() {
        reply(HOLD_URL,"WALLET_HOLD_SUCCESS",HOLD.replace("150000","100000")); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.holdDeposit(hold()));
    }

    /** Hai delta hoàn cọc phải đối nhau. */
    @Test
    void shouldRejectWrongReleaseDelta() {
        reply(RELEASE_URL,"WALLET_RELEASE_SUCCESS",RELEASE.replace("-130000","-1")); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.releaseDeposit(release()));
    }

    /** Khấu trừ không thay đổi số dư khả dụng. */
    @Test
    void shouldRejectWrongDeductDelta() {
        reply(DEDUCT_URL,"WALLET_DEDUCT_SUCCESS",DEDUCT.replace("\"0\"","\"1\"")); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.deductDeposit(deduct()));
    }

    /** Mã thành công phải đúng thao tác. */
    @Test
    void shouldRejectWrongCode() {
        reply(HOLD_URL,"WALLET_RELEASE_SUCCESS",HOLD); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.holdDeposit(hold()));
    }

    /** Envelope thiếu dữ liệu. */
    @Test
    void shouldRejectNullData() {
        reply(USER_URL,"USER_GET_SUCCESS","null"); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Ánh xạ lỗi USER_NOT_FOUND. */
    @Test
    void shouldMapUserNotFound() {
        mockError(USER_URL,HttpMethod.GET,HttpStatus.NOT_FOUND,"USER_NOT_FOUND"); assertError(ErrorCode.USER_NOT_FOUND,()->client.getUserStatus(3));
    }

    /** Ánh xạ lỗi INSUFFICIENT_WALLET_BALANCE. */
    @Test
    void shouldMapInsufficientBalance() {
        mockError(HOLD_URL,HttpMethod.POST,HttpStatus.CONFLICT,"INSUFFICIENT_WALLET_BALANCE"); assertError(ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE,()->client.holdDeposit(hold()));
    }

    /** Ánh xạ lỗi DEPOSIT_HOLD_NOT_FOUND. */
    @Test
    void shouldMapHoldNotFound() {
        mockError(RELEASE_URL,HttpMethod.POST,HttpStatus.NOT_FOUND,"DEPOSIT_HOLD_NOT_FOUND"); assertError(ErrorCode.WALLET_HOLD_NOT_FOUND,()->client.releaseDeposit(release()));
    }

    /** Ánh xạ lỗi IDEMPOTENCY_CONFLICT. */
    @Test
    void shouldMapConflict() {
        mockError(DEDUCT_URL,HttpMethod.POST,HttpStatus.CONFLICT,"IDEMPOTENCY_CONFLICT"); assertError(ErrorCode.WALLET_TRANSACTION_CONFLICT,()->client.deductDeposit(deduct()));
    }

    /** Ánh xạ lỗi DEPOSIT_HOLD_ALREADY_CLOSED. */
    @Test
    void shouldMapClosed() {
        mockError(RELEASE_URL,HttpMethod.POST,HttpStatus.CONFLICT,"DEPOSIT_HOLD_ALREADY_CLOSED"); assertError(ErrorCode.WALLET_TRANSACTION_CONFLICT,()->client.releaseDeposit(release()));
    }

    /** Ánh xạ lỗi INSUFFICIENT_HELD_AMOUNT. */
    @Test
    void shouldMapInsufficientHeld() {
        mockError(DEDUCT_URL,HttpMethod.POST,HttpStatus.CONFLICT,"INSUFFICIENT_HELD_AMOUNT"); assertError(ErrorCode.WALLET_TRANSACTION_CONFLICT,()->client.deductDeposit(deduct()));
    }

    /** Ánh xạ lỗi UNAUTHORIZED. */
    @Test
    void shouldMapUnauthorized() {
        mockError(USER_URL,HttpMethod.GET,HttpStatus.UNAUTHORIZED,"UNAUTHORIZED"); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Ánh xạ lỗi FORBIDDEN. */
    @Test
    void shouldMapForbidden() {
        mockError(USER_URL,HttpMethod.GET,HttpStatus.FORBIDDEN,"FORBIDDEN"); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Ánh xạ lỗi INTERNAL_ERROR. */
    @Test
    void shouldMapInternalError() {
        mockError(USER_URL,HttpMethod.GET,HttpStatus.INTERNAL_SERVER_ERROR,"INTERNAL_ERROR"); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Ánh xạ lỗi SERVICE_UNAVAILABLE. */
    @Test
    void shouldMapUnavailable() {
        mockError(USER_URL,HttpMethod.GET,HttpStatus.SERVICE_UNAVAILABLE,"SERVICE_UNAVAILABLE"); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Ánh xạ lỗi VALIDATION_ERROR. */
    @Test
    void shouldMapValidation() {
        mockError(HOLD_URL,HttpMethod.POST,HttpStatus.BAD_REQUEST,"VALIDATION_ERROR"); assertError(ErrorCode.INVALID_REQUEST,()->client.holdDeposit(hold()));
    }

    /** Lỗi không phải JSON. */
    @Test
    void shouldHandleNonJson() {
        server.expect(requestTo(USER_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST).body("Unexpected error")); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Timeout không tự retry. */
    @Test
    void shouldHandleTimeout() {
        server.expect(requestTo(USER_URL)).andRespond(request->{throw new SocketTimeoutException("Simulated timeout");}); assertError(ErrorCode.SERVICE_UNAVAILABLE,()->client.getUserStatus(3));
    }

    /** Gửi lại cùng thao tác phải giữ nguyên key và nội dung. */
    @Test
    void shouldReuseOperationKey() {
        for(int i=0;i<2;i++) server.expect(requestTo(HOLD_URL)).andExpect(jsonPath("$.operationKey").value("borrow-hold-105")).andExpect(jsonPath("$.amount").value("150000")).andRespond(withSuccess(ok("WALLET_HOLD_SUCCESS",HOLD),MediaType.APPLICATION_JSON)); assertEquals(client.holdDeposit(hold()),client.holdDeposit(hold()));
    }
}
