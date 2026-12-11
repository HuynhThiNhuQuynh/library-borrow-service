/*
 * FILE: ExternalServiceProperties.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Configuration
 *
 * VAI TRÒ:
 * - Ánh xạ cấu hình external-services từ application.yml.
 * - Quản lý URL và API Key của từng Service.
 * - Quản lý thời gian chờ kết nối và phản hồi HTTP.
 *
 * NGUYÊN TẮC:
 * - Không hard-code địa chỉ triển khai trong Java.
 * - Không hard-code khóa bí mật.
 * - Cho phép thay đổi cấu hình bằng biến môi trường.
 * - Không đưa API Key vào Log.
 */

package com.library.borrow_service.config;

import com.library.borrow_service.enums.ExternalService;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/*
 * @ConfigurationProperties:
 * Tự động ánh xạ các thuộc tính có tiền tố
 * external-services trong application.yml.
 *
 * Java Record:
 * Dùng để lưu cấu hình bất biến sau khi khởi tạo.
 */
@ConfigurationProperties(prefix = "external-services")
public record ExternalServiceProperties(

        // Thời gian chờ thiết lập kết nối HTTP.
        Duration connectTimeout,

        // Thời gian chờ phản hồi HTTP.
        Duration readTimeout,

        // Cấu hình User & Wallet Service.
        ServiceEndpoint user,

        // Cấu hình Book & E-Reading Service.
        ServiceEndpoint book,

        // Cấu hình System Admin Service.
        ServiceEndpoint admin

) {

    /**
     * Cấu hình của một Service phụ thuộc.
     *
     * @param baseUrl Địa chỉ gốc của Service.
     * @param apiKey Khóa xác thực Request gửi đi.
     */
    public record ServiceEndpoint(

            URI baseUrl,

            String apiKey

    ) {

        /**
         * Ghi đè toString để tránh vô tình
         * hiển thị API Key khi ghi Log.
         *
         * @return Thông tin cấu hình đã che khóa.
         */
        @Override
        public String toString() {
            return "ServiceEndpoint[apiKey=REDACTED]";
        }
    }

    /**
     * Lấy cấu hình theo Service cần gọi.
     *
     * @param service Service đích.
     * @return Cấu hình URL và API Key tương ứng.
     */
    public ServiceEndpoint getService(
            ExternalService service
    ) {

        return switch (service) {

            case USER -> user;

            case BOOK -> book;

            case ADMIN -> admin;
        };
    }
}