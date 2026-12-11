/*
 * FILE: CustomAuthenticationEntryPoint.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 *
 * VAI TRÒ:
 * - Xử lý lỗi xác thực trong Spring Security.
 * - Trả về HTTP 401 Unauthorized.
 * - Chuẩn hóa Response lỗi theo ErrorResponse.
 *
 * NGUYÊN TẮC:
 * - Không tiết lộ thông tin kỹ thuật của JWT.
 * - Không trả về Token hoặc khóa bí mật.
 * - Không chuyển hướng Client đến trang đăng nhập.
 * - Trả về JSON phù hợp với kiến trúc REST API.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.dto.response.ErrorResponse;
import com.library.borrow_service.enums.ErrorCode;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/*
 * @Component:
 * Đăng ký class này thành Spring Bean để có thể
 * sử dụng trong SecurityConfig và các Security Filter.
 */
@Component
public class CustomAuthenticationEntryPoint
        implements AuthenticationEntryPoint {

    // Đối tượng chuyển đổi Java Object thành JSON.
    private final ObjectMapper objectMapper;

    /**
     * Constructor Injection.
     *
     * @param objectMapper Bộ chuyển đổi JSON
     * được Spring Boot quản lý.
     */
    public CustomAuthenticationEntryPoint(
            ObjectMapper objectMapper
    ) {
        this.objectMapper = objectMapper;
    }

    /**
     * Được gọi khi Request không có thông tin
     * xác thực hợp lệ.
     *
     * @param request HTTP Request hiện tại.
     * @param response HTTP Response trả về Client.
     * @param authException Ngoại lệ xác thực.
     *
     * @throws IOException Nếu xảy ra lỗi ghi Response.
     * @throws ServletException Nếu xảy ra lỗi Servlet.
     */
    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException, ServletException {

        // Không ghi lại nếu Response đã được gửi.
        if (response.isCommitted()) {
            return;
        }

        // Sử dụng mã lỗi thống nhất từ Giai đoạn 6.
        ErrorCode errorCode = ErrorCode.UNAUTHORIZED;

        // Thiết lập HTTP Status 401.
        response.setStatus(
                errorCode.getHttpStatus().value()
        );

        // Thiết lập kiểu dữ liệu trả về là JSON.
        response.setContentType(
                MediaType.APPLICATION_JSON_VALUE
        );

        // Đảm bảo hiển thị tiếng Việt chính xác.
        response.setCharacterEncoding(
                StandardCharsets.UTF_8.name()
        );

        // Thông báo API hỗ trợ xác thực Bearer Token.
        response.setHeader(
                "WWW-Authenticate",
                "Bearer"
        );

        // Tạo Response lỗi chuẩn.
        ErrorResponse errorResponse = new ErrorResponse(
                errorCode.name(),
                errorCode.getMessage()
        );

        // Chuyển ErrorResponse thành JSON
        // và ghi trực tiếp vào HTTP Response.
        objectMapper.writeValue(
                response.getOutputStream(),
                errorResponse
        );
    }
}