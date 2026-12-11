/*
 * FILE: InternalApiKeyFilter.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 *
 * VAI TRÒ:
 * - Đọc Header X-Internal-Api-Key.
 * - Xác thực danh tính Service gửi Request.
 * - Thiết lập Authority SERVICE_*.
 * - Đưa danh tính Service vào SecurityContext.
 *
 * NGUYÊN TẮC:
 * - Không lưu API Key trong Credentials.
 * - Không ghi API Key vào Log.
 * - Không chấp nhận đồng thời JWT và Internal API Key.
 * - Không tự quyết định quyền truy cập Endpoint.
 *
 * LƯU Ý:
 * - Không sử dụng @Component.
 * - Filter được đăng ký trong SecurityConfig.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.enums.InternalService;
import com.library.borrow_service.exception.BusinessException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

public class InternalApiKeyFilter
        extends OncePerRequestFilter {

    // Header bảo mật nội bộ thống nhất của LibHub.
    private static final String INTERNAL_API_KEY_HEADER =
            "X-Internal-Api-Key";

    // Service chịu trách nhiệm xác thực API Key.
    private final InternalApiKeyService internalApiKeyService;

    // Thành phần xử lý lỗi HTTP 401.
    private final AuthenticationEntryPoint authenticationEntryPoint;

    /**
     * Constructor Injection.
     *
     * @param internalApiKeyService Service xác thực khóa.
     * @param authenticationEntryPoint Thành phần xử lý 401.
     */
    public InternalApiKeyFilter(
            InternalApiKeyService internalApiKeyService,
            AuthenticationEntryPoint authenticationEntryPoint
    ) {
        this.internalApiKeyService = internalApiKeyService;
        this.authenticationEntryPoint = authenticationEntryPoint;
    }

    /**
     * Xử lý thông tin xác thực nội bộ trên HTTP Request.
     *
     * @param request HTTP Request hiện tại.
     * @param response HTTP Response trả về.
     * @param filterChain Chuỗi Filter tiếp theo.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // ==========================================
        // 1. ĐỌC INTERNAL API KEY HEADER
        // ==========================================

        List<String> apiKeyHeaders =
                Collections.list(
                        request.getHeaders(
                                INTERNAL_API_KEY_HEADER
                        )
                );

        // Không có API Key:
        // Chuyển Request đến Filter tiếp theo.
        // JwtAuthenticationFilter sẽ xử lý JWT nếu có.
        if (apiKeyHeaders.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        // ==========================================
        // 2. KIỂM TRA HEADER XÁC THỰC
        // ==========================================

        // Không chấp nhận nhiều Internal API Key Header.
        if (apiKeyHeaders.size() != 1) {
            rejectRequest(request, response);
            return;
        }

        // Không chấp nhận đồng thời hai cơ chế xác thực.
        // Tránh nhầm lẫn danh tính người dùng và Service.
        if (request.getHeader(HttpHeaders.AUTHORIZATION)
                != null) {

            rejectRequest(request, response);
            return;
        }

        // Lấy khóa từ Header.
        String apiKey = apiKeyHeaders.get(0);

        // ==========================================
        // 3. XÁC THỰC DANH TÍNH SERVICE
        // ==========================================

        InternalService authenticatedService;

        try {

            // Xác định Service dựa trên API Key.
            authenticatedService =
                    internalApiKeyService.authenticate(apiKey);

        } catch (BusinessException ex) {

            // Khóa không hợp lệ.
            rejectRequest(request, response);
            return;
        }

        // ==========================================
        // 4. THIẾT LẬP AUTHORITY
        // ==========================================

        SimpleGrantedAuthority authority =
                new SimpleGrantedAuthority(
                        authenticatedService.getAuthority()
                );

        // ==========================================
        // 5. TẠO AUTHENTICATION
        // ==========================================

        // Principal: danh tính Service.
        // Credentials: null, không lưu khóa bí mật.
        // Authorities: quyền SERVICE_* tương ứng.
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        authenticatedService,
                        null,
                        List.of(authority)
                );

        // ==========================================
        // 6. THIẾT LẬP SECURITY CONTEXT
        // ==========================================

        SecurityContext securityContext =
                SecurityContextHolder.createEmptyContext();

        securityContext.setAuthentication(authentication);

        SecurityContextHolder.setContext(securityContext);

        // ==========================================
        // 7. TIẾP TỤC CHUỖI FILTER
        // ==========================================

        // JwtAuthenticationFilter sẽ nhận thấy
        // Request đã được xác thực và không ghi đè.
        filterChain.doFilter(request, response);
    }

    /**
     * Từ chối Request có thông tin xác thực không hợp lệ.
     *
     * @param request HTTP Request hiện tại.
     * @param response HTTP Response trả về Client.
     */
    private void rejectRequest(
            HttpServletRequest request,
            HttpServletResponse response
    ) throws IOException, ServletException {

        // Xóa thông tin xác thực khỏi Context.
        SecurityContextHolder.clearContext();

        // Trả về HTTP 401 theo cấu trúc ErrorResponse.
        authenticationEntryPoint.commence(
                request,
                response,
                new BadCredentialsException(
                        "Invalid internal authentication"
                )
        );
    }
}