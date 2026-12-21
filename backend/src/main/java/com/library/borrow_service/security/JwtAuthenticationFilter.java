/*
 * FILE: JwtAuthenticationFilter.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 *
 * VAI TRÒ:
 * - Tiếp nhận HTTP Request.
 * - Trích xuất Bearer Token từ Authorization Header.
 * - Gọi JwtService để xác thực JWT.
 * - Chuyển AuthenticatedUser thành Authentication.
 * - Thiết lập danh tính trong SecurityContext.
 *
 * NGUYÊN TẮC:
 * - Không tự cấp phát JWT.
 * - Không tự xác thực chữ ký thay cho JwtService.
 * - Không tin tưởng userId từ Request Body.
 * - Không lưu mật khẩu hoặc JWT trong Credentials.
 * - Không ghi Token hoặc khóa bí mật vào Log.
 *
 * LƯU Ý:
 * - Không sử dụng @Component cho Filter này.
 * - Filter sẽ được đăng ký trong SecurityConfig
 *   tại Giai đoạn 7C.
 * - Tránh đăng ký Filter trùng lặp.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.exception.BusinessException;
import com.library.borrow_service.dto.response.ApiResponse;
import com.library.borrow_service.enums.ErrorCode;
import org.springframework.http.MediaType;
import tools.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

/*
 * OncePerRequestFilter:
 * Đảm bảo Filter được thực thi một lần trong
 * mỗi Request dispatch phù hợp.
 */
public class JwtAuthenticationFilter
        extends OncePerRequestFilter {

    // Tiền tố của JWT trong Authorization Header.
    private static final String BEARER_PREFIX = "Bearer ";

    // Service chịu trách nhiệm xác thực JWT.
    private final JwtService jwtService;

    // Thành phần xử lý lỗi xác thực HTTP 401.
    private final AuthenticationEntryPoint authenticationEntryPoint;
    private final ObjectMapper objectMapper;

    /**
     * Constructor Injection.
     *
     * @param jwtService Service xác thực JWT.
     * @param authenticationEntryPoint Thành phần
     * xử lý lỗi xác thực.
     */
    public JwtAuthenticationFilter(
            JwtService jwtService,
            AuthenticationEntryPoint authenticationEntryPoint,
            ObjectMapper objectMapper
    ) {
        this.jwtService = jwtService;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.objectMapper = objectMapper;
    }

    /**
     * Xử lý xác thực JWT trên HTTP Request.
     *
     * @param request HTTP Request hiện tại.
     * @param response HTTP Response trả về Client.
     * @param filterChain Chuỗi Filter tiếp theo.
     *
     * @throws ServletException Nếu xảy ra lỗi Servlet.
     * @throws IOException Nếu xảy ra lỗi đọc/ghi HTTP.
     */
    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        // ==========================================
        // 1. KIỂM TRA DANH TÍNH HIỆN TẠI
        // ==========================================

        Authentication currentAuthentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        // Nếu Request đã được xác thực bởi Filter
        // đứng trước, không ghi đè danh tính.
        //
        // Hỗ trợ InternalApiKeyFilter ở phần 7C.
        if (currentAuthentication != null
                && currentAuthentication.isAuthenticated()) {

            filterChain.doFilter(request, response);
            return;
        }

        // ==========================================
        // 2. ĐỌC AUTHORIZATION HEADER
        // ==========================================

        // Lấy toàn bộ giá trị Authorization Header.
        List<String> authorizationHeaders =
                Collections.list(
                        request.getHeaders(
                                HttpHeaders.AUTHORIZATION
                        )
                );

        // Nếu không có Authorization Header,
        // tiếp tục chuỗi Filter.
        //
        // SecurityConfig sẽ quyết định Endpoint
        // có yêu cầu xác thực hay không.
        if (authorizationHeaders.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        // Không chấp nhận nhiều Authorization Header
        // nhằm tránh thông tin xác thực không rõ ràng.
        if (authorizationHeaders.size() != 1) {
            rejectRequest(request, response);
            return;
        }

        String authorizationHeader =
                authorizationHeaders.get(0);

        // ==========================================
        // 3. KIỂM TRA ĐỊNH DẠNG BEARER TOKEN
        // ==========================================

        // Authentication Scheme không phân biệt
        // chữ hoa và chữ thường.
        if (authorizationHeader == null
                || !authorizationHeader.regionMatches(
                        true,
                        0,
                        BEARER_PREFIX,
                        0,
                        BEARER_PREFIX.length()
                )) {

            rejectRequest(request, response);
            return;
        }

        // Loại bỏ tiền tố "Bearer ".
        String token = authorizationHeader
                .substring(BEARER_PREFIX.length())
                .trim();

        // Từ chối Token rỗng.
        if (token.isBlank()) {
            rejectRequest(request, response);
            return;
        }

        // ==========================================
        // 4. XÁC THỰC JWT
        // ==========================================

        AuthenticatedUser authenticatedUser;

        try {

            // JwtService thực hiện:
            // - Xác thực chữ ký.
            // - Kiểm tra thuật toán RS256.
            // - Kiểm tra Issuer và Audience.
            // - Kiểm tra thời hạn.
            // - Kiểm tra các Claims bắt buộc và introspection phiên.
            authenticatedUser =
                    jwtService.validateAndExtract(token);

        } catch (BusinessException ex) {
            ErrorCode code = ex.getErrorCode();
            if (code == ErrorCode.UNAUTHORIZED) {
                rejectRequest(request, response);
            } else {
                // Không biến lỗi hạ tầng xác thực 503 thành JWT không hợp lệ 401.
                SecurityContextHolder.clearContext();
                response.setStatus(code.getHttpStatus().value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                objectMapper.writeValue(response.getOutputStream(), ApiResponse.failure(code, null));
            }
            return;
        }

        // ==========================================
        // 5. CHUYỂN ROLE THÀNH AUTHORITY
        // ==========================================

        // Ví dụ:
        // READER    -> ROLE_READER
        // LIBRARIAN -> ROLE_LIBRARIAN
        // ADMIN     -> ROLE_ADMIN
        var authorities = authenticatedUser.roles().stream()
                .map(role -> new SimpleGrantedAuthority(role.getAuthority()))
                .toList();

        // ==========================================
        // 6. TẠO AUTHENTICATION
        // ==========================================

        // Principal:
        // Danh tính người dùng đã xác thực.
        //
        // Credentials:
        // Đặt null vì không cần lưu JWT hoặc mật khẩu.
        //
        // Authorities:
        // Danh sách quyền của người dùng.
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(
                        authenticatedUser,
                        null,
                        authorities
                );

        // ==========================================
        // 7. THIẾT LẬP SECURITY CONTEXT
        // ==========================================

        // Tạo SecurityContext mới cho Request.
        SecurityContext securityContext =
                SecurityContextHolder.createEmptyContext();

        // Gắn danh tính đã xác thực vào Context.
        securityContext.setAuthentication(authentication);

        // Đưa Context vào Spring Security.
        SecurityContextHolder.setContext(securityContext);

        // ==========================================
        // 8. TIẾP TỤC XỬ LÝ REQUEST
        // ==========================================

        // Chuyển Request sang các Filter tiếp theo.
        // SecurityConfig sẽ thực hiện phân quyền.
        //
        // Không đặt lệnh này trong khối catch lỗi JWT
        // để tránh biến lỗi nghiệp vụ thành HTTP 401.
        filterChain.doFilter(request, response);
    }

    /**
     * Từ chối Request có thông tin xác thực không hợp lệ.
     *
     * @param request HTTP Request hiện tại.
     * @param response HTTP Response trả về Client.
     *
     * @throws IOException Nếu xảy ra lỗi ghi Response.
     * @throws ServletException Nếu xảy ra lỗi Servlet.
     */
    private void rejectRequest(
            HttpServletRequest request,
            HttpServletResponse response
    ) throws IOException, ServletException {

        // Xóa danh tính không hợp lệ khỏi Context.
        SecurityContextHolder.clearContext();

        // Chuyển lỗi cho AuthenticationEntryPoint.
        // Không tiết lộ nguyên nhân kỹ thuật chi tiết.
        authenticationEntryPoint.commence(
                request,
                response,
                new BadCredentialsException(
                        "Invalid authentication credentials"
                )
        );
    }
}