/*
 * FILE: RestClientConfig.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Configuration
 *
 * VAI TRÒ:
 * - Khởi tạo HTTP Client cho từng Service phụ thuộc.
 * - Cấu hình Base URL, HTTP Header và Timeout.
 * - Tái sử dụng phương thức khởi tạo HTTP Client.
 * - Tự động gắn Internal API Key khi gửi Request.
 *
 * NGUYÊN TẮC:
 * - Sử dụng REST API đồng bộ.
 * - Trao đổi dữ liệu JSON.
 * - Mỗi Service có HTTP Client riêng.
 * - Không tự động chuyển hướng HTTP Request.
 * - Không gửi Request nếu thiếu API Key.
 * - Không tự động Retry tại tầng cấu hình.
 */

package com.library.borrow_service.config;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.ExternalService;
import com.library.borrow_service.exception.BusinessException;

import org.springframework.boot.context.properties.EnableConfigurationProperties;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

/*
 * @Configuration:
 * Khai báo class cấu hình Spring.
 *
 * @EnableConfigurationProperties:
 * Đăng ký ExternalServiceProperties thành Spring Bean
 * và ánh xạ cấu hình từ application.yml.
 */
@Configuration
@EnableConfigurationProperties(
        ExternalServiceProperties.class
)
public class RestClientConfig {

    // Header xác thực giao tiếp liên Service.
    private static final String INTERNAL_API_KEY_HEADER =
            "X-Internal-Api-Key";

    // Cấu hình các Service phụ thuộc.
    private final ExternalServiceProperties properties;

    /**
     * Constructor Injection.
     *
     * @param properties Cấu hình giao tiếp liên Service.
     */
    public RestClientConfig(
            ExternalServiceProperties properties
    ) {
        this.properties = properties;
    }

    /**
     * Tạo HTTP Client nền dùng chung.
     *
     * @return JDK HttpClient đã cấu hình.
     */
    @Bean
    public HttpClient externalHttpClient() {

        // Kiểm tra Connect Timeout hợp lệ.
        validateTimeout(
                properties.connectTimeout(),
                "connect-timeout"
        );

        return HttpClient.newBuilder()

                // Giới hạn thời gian thiết lập kết nối.
                .connectTimeout(
                        properties.connectTimeout()
                )

                // Không tự động chuyển hướng sang URL khác.
                // Tránh gửi khóa xác thực đến đích ngoài dự kiến.
                .followRedirects(
                        HttpClient.Redirect.NEVER
                )

                .build();
    }

    /**
     * Tạo RestClient cho User & Wallet Service.
     *
     * @param builder RestClient Builder do Spring quản lý.
     * @param externalHttpClient HTTP Client nền.
     * @return RestClient dành riêng cho User Service.
     */
    @Bean("userRestClient")
    public RestClient userRestClient(
            RestClient.Builder builder,
            HttpClient externalHttpClient
    ) {

        return createRestClient(
                builder,
                externalHttpClient,
                ExternalService.USER
        );
    }

    /**
     * Tạo RestClient cho Book & E-Reading Service.
     *
     * @param builder RestClient Builder do Spring quản lý.
     * @param externalHttpClient HTTP Client nền.
     * @return RestClient dành riêng cho Book Service.
     */
    @Bean("bookRestClient")
    public RestClient bookRestClient(
            RestClient.Builder builder,
            HttpClient externalHttpClient
    ) {

        return createRestClient(
                builder,
                externalHttpClient,
                ExternalService.BOOK
        );
    }

    /**
     * Tạo RestClient cho System Admin Service.
     *
     * @param builder RestClient Builder do Spring quản lý.
     * @param externalHttpClient HTTP Client nền.
     * @return RestClient dành riêng cho Admin Service.
     */
    @Bean("adminRestClient")
    public RestClient adminRestClient(
            RestClient.Builder builder,
            HttpClient externalHttpClient
    ) {

        return createRestClient(
                builder,
                externalHttpClient,
                ExternalService.ADMIN
        );
    }

    /**
     * Phương thức dùng chung để tạo RestClient.
     *
     * @param builder RestClient Builder.
     * @param httpClient HTTP Client nền.
     * @param service Service đích.
     * @return RestClient đã được cấu hình.
     */
    private RestClient createRestClient(
            RestClient.Builder builder,
            HttpClient httpClient,
            ExternalService service
    ) {

        // ==========================================
        // 1. LẤY CẤU HÌNH SERVICE
        // ==========================================

        ExternalServiceProperties.ServiceEndpoint endpoint =
                properties.getService(service);

        if (endpoint == null) {
            throw new IllegalStateException(
                    "Missing configuration for " + service.name()
            );
        }

        // Kiểm tra URL hợp lệ.
        validateBaseUrl(endpoint.baseUrl(), service);

        // Kiểm tra Read Timeout hợp lệ.
        validateTimeout(
                properties.readTimeout(),
                "read-timeout"
        );

        // ==========================================
        // 2. CẤU HÌNH HTTP REQUEST FACTORY
        // ==========================================

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);

        // Thiết lập thời gian chờ phản hồi.
        requestFactory.setReadTimeout(
                properties.readTimeout()
        );

        // ==========================================
        // 3. XÂY DỰNG REST CLIENT
        // ==========================================

        // clone() tránh thay đổi cấu hình Builder gốc
        // khi khởi tạo Client cho các Service khác.
        return builder.clone()

                // Địa chỉ gốc của Service đích.
                .baseUrl(endpoint.baseUrl().toString())

                // Sử dụng HTTP Request Factory đã cấu hình.
                .requestFactory(requestFactory)

                // Yêu cầu Service trả về JSON.
                .defaultHeader(
                        HttpHeaders.ACCEPT,
                        MediaType.APPLICATION_JSON_VALUE
                )

                // ==================================
                // 4. XÁC THỰC REQUEST GỬI ĐI
                // ==================================

                .requestInterceptor(
                        (request, body, execution) -> {

                            // Chỉ gửi khóa đến đúng Service.
                            // Ngăn URL tuyệt đối ghi đè Base URL
                            // và làm rò rỉ khóa sang máy chủ khác.
                            if (!isSameOrigin(
                                    endpoint.baseUrl(),
                                    request.getURI()
                            )) {

                                throw new BusinessException(
                                        ErrorCode.SERVICE_UNAVAILABLE
                                );
                            }

                            String apiKey = endpoint.apiKey();

                            // Cho phép ứng dụng khởi động khi
                            // chưa có khóa gửi đi chính thức.
                            //
                            // Tuy nhiên, không gửi HTTP Request
                            // nếu khóa chưa được cấu hình.
                            if (apiKey == null
                                    || apiKey.isBlank()) {

                                throw new BusinessException(
                                        ErrorCode.SERVICE_UNAVAILABLE
                                );
                            }

                            // Gắn API Key tương ứng Service.
                            // set() ghi đè giá trị Header cũ,
                            // tránh gửi nhiều API Key.
                            request.getHeaders().set(
                                    INTERNAL_API_KEY_HEADER,
                                    apiKey
                            );

                            // Không tự động chuyển tiếp JWT
                            // của người dùng sang Service khác.
                            request.getHeaders().remove(
                                    HttpHeaders.AUTHORIZATION
                            );

                            // Gửi HTTP Request.
                            return execution.execute(
                                    request,
                                    body
                            );
                        }
                )

                // Hoàn tất cấu hình RestClient.
                .build();
    }

    /**
     * Kiểm tra URL gốc của Service.
     *
     * @param uri URL cần kiểm tra.
     * @param service Service tương ứng.
     */
    private void validateBaseUrl(
            URI uri,
            ExternalService service
    ) {

        if (uri == null
                || uri.getHost() == null
                || uri.getScheme() == null
                || !List.of("http", "https")
                        .contains(uri.getScheme())
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null) {

            throw new IllegalStateException(
                    "Invalid base URL for " + service.name()
            );
        }
    }

    /**
     * Kiểm tra Timeout phải lớn hơn 0.
     *
     * @param timeout Giá trị thời gian chờ.
     * @param propertyName Tên thuộc tính cấu hình.
     */
    private void validateTimeout(
            Duration timeout,
            String propertyName
    ) {

        if (timeout == null
                || timeout.isZero()
                || timeout.isNegative()) {

            throw new IllegalStateException(
                    "Invalid timeout: " + propertyName
            );
        }
    }

    /**
     * Kiểm tra hai URL có cùng giao thức,
     * tên máy chủ và cổng hay không.
     *
     * @param baseUrl URL gốc đã cấu hình.
     * @param requestUrl URL của Request thực tế.
     * @return true nếu cùng đích máy chủ.
     */
    private boolean isSameOrigin(
            URI baseUrl,
            URI requestUrl
    ) {

        return requestUrl.getScheme() != null

                && requestUrl.getHost() != null

                && baseUrl.getScheme().equalsIgnoreCase(
                        requestUrl.getScheme()
                )

                && baseUrl.getHost().equalsIgnoreCase(
                        requestUrl.getHost()
                )

                && effectivePort(baseUrl)
                        == effectivePort(requestUrl)

                && requestUrl.getUserInfo() == null;
    }

    /**
     * Xác định port thực tế của URL.
     *
     * HTTP mặc định: 80.
     * HTTPS mặc định: 443.
     *
     * @param uri URL cần xác định port.
     * @return Port thực tế.
     */
    private int effectivePort(URI uri) {

        if (uri.getPort() != -1) {
            return uri.getPort();
        }

        return "https".equalsIgnoreCase(uri.getScheme())
                ? 443
                : 80;
    }
}