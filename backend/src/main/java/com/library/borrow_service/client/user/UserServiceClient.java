/*
 * FILE: UserServiceClient.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ: Gọi 5 API User & Wallet, kiểm tra contract và ánh xạ lỗi.
 * Không truy cập trực tiếp UserDB.
 */
package com.library.borrow_service.client.user;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.util.Set;
import java.util.function.Supplier;

/** Spring Bean dùng RestClient đã cấu hình tại 8A; không tự retry. */
@Component
public class UserServiceClient {
    private static final Logger log = LoggerFactory.getLogger(UserServiceClient.class);
    private static final String USERS = "/api/v1/internal/users/{userId}";
    private static final String WALLET = "/api/v1/internal/wallet/";
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    /** Inject đúng Client của User Service và bộ đọc JSON của Spring Boot. */
    public UserServiceClient(@Qualifier("userRestClient") RestClient restClient, ObjectMapper objectMapper) {
        this.restClient = restClient;
        this.objectMapper = objectMapper;
    }

    /** Tra cứu tài khoản theo ID; kiểm tra danh tính và dữ liệu bắt buộc. */
    public UserStatusResponse getUserStatus(Integer userId) {
        validateId(userId);
        var data = execute("GET_USER_STATUS", "USER_GET_SUCCESS", () -> restClient.get()
                .uri(USERS, userId).retrieve().body(new ParameterizedTypeReference<UserApiResponse<UserStatusResponse>>() {}));
        if (!userId.equals(data.id()) || data.status() == null || !Set.of("ACTIVE", "BANNED").contains(data.status())
                || data.membershipTier() == null || data.roles() == null || data.roles().stream().anyMatch(r -> r == null || r.isBlank())
                || data.userName() == null || data.fullName() == null) throw invalidResponse("GET_USER_STATUS");
        return data;
    }

    /** Tra cứu số dư; chỉ là ảnh chụp tức thời, không thay thế kiểm tra nguyên tử của HOLD. */
    public WalletBalanceResponse getWalletBalance(Integer userId) {
        validateId(userId);
        var data = execute("GET_WALLET", "WALLET_GET_SUCCESS", () -> restClient.get()
                .uri(USERS + "/wallet", userId).retrieve().body(new ParameterizedTypeReference<UserApiResponse<WalletBalanceResponse>>() {}));
        if (!nonNegative(data.availableBalance()) || !nonNegative(data.heldBalance())) throw invalidResponse("GET_WALLET");
        return data;
    }

    /** Giữ đúng số tiền yêu cầu. Không gọi với số tiền 0 (miễn cọc). */
    public WalletHoldResponse holdDeposit(WalletHoldRequest request) {
        if (request == null) throw invalidRequest();
        validateReference(request.userId(), request.borrowReference(), request.operationKey());
        long amount = positiveAmount(request.amount());
        var data = execute("HOLD_DEPOSIT", "WALLET_HOLD_SUCCESS", () -> restClient.post().uri(WALLET + "hold")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve()
                .body(new ParameterizedTypeReference<UserApiResponse<WalletHoldResponse>>() {}));
        if (!validTransaction(data.transactionId()) || !Long.toString(-amount).equals(data.availableDelta())
                || !Long.toString(amount).equals(data.heldDelta())) throw invalidResponse("HOLD_DEPOSIT");
        return data;
    }

    /** Hoàn toàn bộ khoản còn giữ. Không gọi sau khi đã khấu trừ hết cọc. */
    public WalletReleaseResponse releaseDeposit(WalletReleaseRequest request) {
        if (request == null) throw invalidRequest();
        validateReference(request.userId(), request.borrowReference(), request.operationKey());
        var data = execute("RELEASE_DEPOSIT", "WALLET_RELEASE_SUCCESS", () -> restClient.post().uri(WALLET + "release")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve()
                .body(new ParameterizedTypeReference<UserApiResponse<WalletReleaseResponse>>() {}));
        if (!validTransaction(data.transactionId()) || !positive(data.availableDelta())
                || !("-" + data.availableDelta()).equals(data.heldDelta())) throw invalidResponse("RELEASE_DEPOSIT");
        return data;
    }

    /** Khấu trừ từ khoản giữ; số dư khả dụng không thay đổi. */
    public WalletDeductResponse deductDeposit(WalletDeductRequest request) {
        if (request == null) throw invalidRequest();
        validateReference(request.userId(), request.borrowReference(), request.operationKey());
        long amount = positiveAmount(request.amount());
        var data = execute("DEDUCT_DEPOSIT", "WALLET_DEDUCT_SUCCESS", () -> restClient.post().uri(WALLET + "deduct")
                .contentType(MediaType.APPLICATION_JSON).body(request).retrieve()
                .body(new ParameterizedTypeReference<UserApiResponse<WalletDeductResponse>>() {}));
        if (!validTransaction(data.transactionId()) || !"0".equals(data.availableDelta())
                || !Long.toString(-amount).equals(data.heldDelta())) throw invalidResponse("DEDUCT_DEPOSIT");
        return data;
    }

    /** Kiểm tra envelope và chuẩn hóa lỗi HTTP/kết nối. Không log dữ liệu ví hoặc khóa. */
    private <T> T execute(String operation, String expectedCode, Supplier<UserApiResponse<T>> action) {
        try {
            var response = action.get();
            if (response == null || !Boolean.TRUE.equals(response.success()) || !expectedCode.equals(response.messageCode())
                    || response.message() == null || response.data() == null) throw invalidResponse(operation);
            return response.data();
        } catch (RestClientResponseException ex) {
            log.warn("User Service operation {} returned HTTP {}", operation, ex.getStatusCode().value());
            throw new BusinessException(mapRemoteError(ex));
        } catch (RestClientException ex) {
            log.warn("User Service operation {} failed: {}", operation, ex.getClass().getSimpleName());
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE);
        }
    }

    /** Chỉ ánh xạ mã lỗi đã biết; lỗi xác thực liên dịch vụ không phải lỗi đăng nhập độc giả. */
    private ErrorCode mapRemoteError(RestClientResponseException ex) {
        String code = readRemoteError(ex);
        return switch (ex.getStatusCode().value()) {
            case 400 -> switch (code) {
                case "VALIDATION_ERROR", "INVALID_REQUEST" -> ErrorCode.INVALID_REQUEST;
                default -> ErrorCode.SERVICE_UNAVAILABLE;
            };
            case 404 -> switch (code) {
                case "USER_NOT_FOUND" -> ErrorCode.USER_NOT_FOUND;
                case "DEPOSIT_HOLD_NOT_FOUND" -> ErrorCode.WALLET_HOLD_NOT_FOUND;
                default -> ErrorCode.SERVICE_UNAVAILABLE;
            };
            case 409 -> switch (code) {
                case "INSUFFICIENT_WALLET_BALANCE" -> ErrorCode.INSUFFICIENT_DEPOSIT_BALANCE;
                case "DEPOSIT_HOLD_ALREADY_EXISTS", "DEPOSIT_HOLD_ALREADY_CLOSED", "IDEMPOTENCY_CONFLICT", "INSUFFICIENT_HELD_AMOUNT" -> ErrorCode.WALLET_TRANSACTION_CONFLICT;
                default -> ErrorCode.SERVICE_UNAVAILABLE;
            };
            default -> ErrorCode.SERVICE_UNAVAILABLE;
        };
    }

    /** Đọc messageCode từ envelope lỗi; không chuyển tiếp thông báo không tin cậy. */
    private String readRemoteError(RestClientResponseException ex) {
        try {
            JsonNode root = objectMapper.readTree(ex.getResponseBodyAsString());
            if (root == null || !root.path("success").isBoolean() || root.path("success").asBoolean()) return "";
            JsonNode code = root.get("messageCode");
            return code != null && code.isTextual() ? code.asText() : "";
        } catch (Exception ignored) { return ""; }
    }

    /** ID dương; tham chiếu và key không rỗng, không chứa NUL, không tự sửa key. */
    private void validateReference(Integer id, String reference, String key) {
        validateId(id);
        if (!validReference(reference) || !validReference(key)) throw invalidRequest();
    }
    private boolean validReference(String value) { return value != null && !value.isBlank() && value.indexOf(0) < 0; }
    private void validateId(Integer id) { if (id == null || id <= 0) throw invalidRequest(); }
    private boolean validTransaction(Long id) { return id != null && id > 0; }
    /** Kiểm tra định dạng số nguyên VND và giới hạn BIGINT, không làm tròn. */
    private boolean nonNegative(String value) {
        if (value == null || !value.matches("0|[1-9][0-9]{0,18}")) return false;
        try { Long.parseLong(value); return true; } catch (NumberFormatException ex) { return false; }
    }
    private boolean positive(String value) { return nonNegative(value) && !"0".equals(value); }
    private long positiveAmount(String value) { if (!positive(value)) throw invalidRequest(); return Long.parseLong(value); }
    private BusinessException invalidRequest() { return new BusinessException(ErrorCode.INVALID_REQUEST); }
    private BusinessException invalidResponse(String operation) {
        log.warn("Invalid response from User Service: {}", operation);
        return new BusinessException(ErrorCode.SERVICE_UNAVAILABLE);
    }
}
