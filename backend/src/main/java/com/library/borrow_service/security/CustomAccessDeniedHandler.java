/*
 * FILE: CustomAccessDeniedHandler.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 *
 * VAI TRÒ:
 * - Xử lý lỗi phân quyền trong Spring Security.
 * - Trả về HTTP 403 Forbidden.
 * - Chuẩn hóa Response theo ErrorResponse.
 *
 * TRƯỜNG HỢP SỬ DỤNG:
 * - Người dùng đã xác thực nhưng không đủ quyền.
 * - Vai trò không được phép truy cập API.
 * - Service nội bộ không được cấp quyền
 *   truy cập Endpoint tương ứng.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.dto.response.ApiResponse;
import com.library.borrow_service.enums.ErrorCode;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

// Đăng ký class thành Spring Bean.
@Component
public class CustomAccessDeniedHandler
        implements AccessDeniedHandler {

    // Bộ chuyển đổi Java Object thành JSON.
    private final ObjectMapper objectMapper;

    /**
     * Constructor Injection.
     *
     * @param objectMapper Bộ chuyển đổi JSON
     * được Spring Boot quản lý.
     */
    public CustomAccessDeniedHandler(
            ObjectMapper objectMapper
    ) {
        this.objectMapper = objectMapper;
    }

    /**
     * Xử lý Request bị từ chối do không đủ quyền.
     *
     * @param request HTTP Request hiện tại.
     * @param response HTTP Response trả về Client.
     * @param accessDeniedException Ngoại lệ phân quyền.
     *
     * @throws IOException Nếu xảy ra lỗi ghi Response.
     * @throws ServletException Nếu xảy ra lỗi Servlet.
     */
    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException, ServletException {

        // Không ghi lại nếu Response đã được gửi.
        if (response.isCommitted()) {
            return;
        }

        // Lấy mã lỗi phân quyền thống nhất.
        ErrorCode errorCode = ErrorCode.FORBIDDEN;

        // Thiết lập HTTP Status 403.
        response.setStatus(
                errorCode.getHttpStatus().value()
        );

        // Thiết lập định dạng JSON.
        response.setContentType(
                MediaType.APPLICATION_JSON_VALUE
        );

        // Hỗ trợ nội dung tiếng Việt.
        response.setCharacterEncoding(
                StandardCharsets.UTF_8.name()
        );

        // Tạo Response lỗi phân quyền theo cấu trúc chung.
        ApiResponse<?> errorResponse = ApiResponse.failure(
                errorCode,
                null
        );

        // Chuyển đối tượng lỗi thành JSON
        // và gửi về Client.
        objectMapper.writeValue(
                response.getOutputStream(),
                errorResponse
        );
    }
}