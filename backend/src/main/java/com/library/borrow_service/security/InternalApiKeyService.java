/*
 * FILE: InternalApiKeyService.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 *
 * VAI TRÒ:
 * - Quản lý các Internal API Key của Borrow Service.
 * - Xác thực danh tính Service gọi API nội bộ.
 * - Kiểm tra tính hợp lệ của cấu hình bảo mật.
 *
 * NGUYÊN TẮC:
 * - Không hard-code khóa bí mật.
 * - Không ghi khóa bí mật vào Log.
 * - Mỗi Service sử dụng một khóa riêng.
 * - Không sử dụng JWT Secret làm Internal API Key.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.InternalService;
import com.library.borrow_service.exception.BusinessException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.EnumMap;
import java.util.Map;

// Đăng ký thành Spring Bean thuộc tầng Service.
@Service
public class InternalApiKeyService {

    // Độ dài tối thiểu của khóa sau khi chuyển thành byte.
    private static final int MIN_KEY_LENGTH = 32;

    // Ánh xạ danh tính Service với khóa tương ứng.
    private final Map<InternalService, byte[]> serviceKeys;

    /**
     * Đọc cấu hình khóa từ application.yml.
     *
     * Các giá trị thực tế được cung cấp thông qua
     * biến môi trường của hệ điều hành.
     *
     * @param userServiceKey Khóa của User Service.
     * @param bookServiceKey Khóa của Book Service.
     * @param adminServiceKey Khóa của Admin Service.
     * @param jwtSecret Khóa JWT dùng để kiểm tra trùng lặp.
     */
    public InternalApiKeyService(

            @Value("${internal-security.user-service-key}")
            String userServiceKey,

            @Value("${internal-security.book-service-key}")
            String bookServiceKey,

            @Value("${internal-security.admin-service-key}")
            String adminServiceKey,

            @Value("${jwt.secret}")
            String jwtSecret

    ) {

        // Kiểm tra từng khóa trước khi sử dụng.
        validateKey(userServiceKey, "User Service");
        validateKey(bookServiceKey, "Book Service");
        validateKey(adminServiceKey, "Admin Service");

        // Không cho phép nhiều Service dùng chung một khóa.
        if (userServiceKey.equals(bookServiceKey)
                || userServiceKey.equals(adminServiceKey)
                || bookServiceKey.equals(adminServiceKey)) {

            throw new IllegalStateException(
                    "Internal API Keys must be different"
            );
        }

        // Không cho phép dùng JWT Secret làm API Key.
        if (userServiceKey.equals(jwtSecret)
                || bookServiceKey.equals(jwtSecret)
                || adminServiceKey.equals(jwtSecret)) {

            throw new IllegalStateException(
                    "Internal API Keys must not match JWT Secret"
            );
        }

        // EnumMap phù hợp với dữ liệu có khóa là Enum.
        Map<InternalService, byte[]> keys =
                new EnumMap<>(InternalService.class);

        // Lưu khóa dưới dạng mảng byte để so sánh.
        keys.put(
                InternalService.USER,
                userServiceKey.getBytes(StandardCharsets.UTF_8)
        );

        keys.put(
                InternalService.BOOK,
                bookServiceKey.getBytes(StandardCharsets.UTF_8)
        );

        keys.put(
                InternalService.ADMIN,
                adminServiceKey.getBytes(StandardCharsets.UTF_8)
        );

        // Tạo Map không cho phép thêm hoặc xóa phần tử.
        this.serviceKeys = Map.copyOf(keys);
    }

    /**
     * Xác thực Internal API Key nhận từ Request.
     *
     * @param apiKey Giá trị Header X-Internal-Api-Key.
     * @return Danh tính Service đã được xác thực.
     * @throws BusinessException Nếu khóa không hợp lệ.
     */
    public InternalService authenticate(String apiKey) {

        // Từ chối khóa null hoặc rỗng.
        if (apiKey == null || apiKey.isBlank()) {
            throw new BusinessException(
                    ErrorCode.UNAUTHORIZED
            );
        }

        // Chuyển khóa nhận được thành mảng byte.
        byte[] providedKey =
                apiKey.getBytes(StandardCharsets.UTF_8);

        InternalService authenticatedService = null;

        // So sánh với tất cả khóa đã cấu hình.
        for (Map.Entry<InternalService, byte[]> entry
                : serviceKeys.entrySet()) {

            // MessageDigest.isEqual giúp giảm rủi ro
            // rò rỉ thông tin qua thời gian so sánh.
            if (MessageDigest.isEqual(
                    entry.getValue(),
                    providedKey
            )) {

                authenticatedService = entry.getKey();
            }
        }

        // Không tìm thấy Service tương ứng.
        if (authenticatedService == null) {
            throw new BusinessException(
                    ErrorCode.UNAUTHORIZED
            );
        }

        // Trả về danh tính Service hợp lệ.
        return authenticatedService;
    }

    /**
     * Kiểm tra cấu hình khóa khi ứng dụng khởi động.
     *
     * @param key Khóa cần kiểm tra.
     * @param serviceName Tên Service tương ứng.
     */
    private void validateKey(
            String key,
            String serviceName
    ) {

        if (key == null
                || key.isBlank()
                || key.getBytes(StandardCharsets.UTF_8).length
                    < MIN_KEY_LENGTH) {

            // Không đưa giá trị khóa vào thông báo lỗi.
            throw new IllegalStateException(
                    "Invalid Internal API Key configuration: "
                            + serviceName
            );
        }
    }
}