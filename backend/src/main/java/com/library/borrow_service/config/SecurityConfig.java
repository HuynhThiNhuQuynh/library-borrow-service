/*
 * FILE: SecurityConfig.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Configuration
 *
 * VAI TRÒ:
 * - Cấu hình Spring Security cho Borrow Service.
 * - Đăng ký các Security Filter.
 * - Phân quyền truy cập REST API theo RBAC.
 * - Bảo vệ các API giao tiếp nội bộ.
 * - Cấu hình xác thực Stateless.
 * - Chuẩn hóa lỗi HTTP 401 và 403.
 *
 * NGUYÊN TẮC:
 * - Không sử dụng Session để lưu trạng thái đăng nhập.
 * - Không sử dụng Form Login hoặc HTTP Basic.
 * - Phân biệt ROLE_* và SERVICE_*.
 * - Chỉ cấp quyền cho các Endpoint đã xác định.
 * - Từ chối mặc định các Endpoint còn lại.
 */

package com.library.borrow_service.config;

import com.library.borrow_service.security.CustomAccessDeniedHandler;
import com.library.borrow_service.security.CustomAuthenticationEntryPoint;
import com.library.borrow_service.security.InternalApiKeyFilter;
import com.library.borrow_service.security.InternalApiKeyService;
import com.library.borrow_service.security.JwtAuthenticationFilter;
import com.library.borrow_service.security.JwtService;

import jakarta.servlet.DispatcherType;
import tools.jackson.databind.ObjectMapper;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/*
 * @Configuration:
 * Khai báo class chứa cấu hình Spring.
 *
 * @EnableWebSecurity:
 * Kích hoạt cấu hình bảo mật Web.
 *
 * @EnableMethodSecurity:
 * Cho phép sử dụng @PreAuthorize tại Controller
 * hoặc Service khi cần kiểm tra quyền bổ sung.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /**
     * Xây dựng chuỗi Filter bảo mật cho Borrow Service.
     *
     * @param http Đối tượng cấu hình HTTP Security.
     * @param jwtService Service xác thực JWT.
     * @param internalApiKeyService Service xác thực API Key.
     * @param authenticationEntryPoint Thành phần xử lý 401.
     * @param accessDeniedHandler Thành phần xử lý 403.
     *
     * @return SecurityFilterChain đã được cấu hình.
     * @throws Exception Nếu xảy ra lỗi cấu hình bảo mật.
     */
    @Bean
    public SecurityFilterChain securityFilterChain(

            HttpSecurity http,

            JwtService jwtService,

            InternalApiKeyService internalApiKeyService,

            CustomAuthenticationEntryPoint
                    authenticationEntryPoint,

            CustomAccessDeniedHandler
                    accessDeniedHandler,
            ObjectMapper objectMapper

    ) throws Exception {

        // ==========================================
        // 1. KHỞI TẠO SECURITY FILTER
        // ==========================================

        JwtAuthenticationFilter jwtAuthenticationFilter =
                new JwtAuthenticationFilter(
                        jwtService,
                        authenticationEntryPoint,
                        objectMapper
                );

        InternalApiKeyFilter internalApiKeyFilter =
                new InternalApiKeyFilter(
                        internalApiKeyService,
                        authenticationEntryPoint
                );

        http

                // ==================================
                // 2. CẤU HÌNH REST API STATELESS
                // ==================================

                // Tắt CSRF vì API sử dụng Bearer Token
                // và API Key, không xác thực bằng Cookie.
                .csrf(AbstractHttpConfigurer::disable)

                // Không sử dụng trang đăng nhập mặc định.
                .formLogin(AbstractHttpConfigurer::disable)

                // Không sử dụng HTTP Basic Authentication.
                .httpBasic(AbstractHttpConfigurer::disable)

                // Không sử dụng cơ chế Logout mặc định.
                // Thu hồi JWT do User Service quản lý.
                .logout(AbstractHttpConfigurer::disable)

                // Không lưu Request để chuyển hướng đăng nhập.
                .requestCache(AbstractHttpConfigurer::disable)

                // Không tạo Session để lưu Authentication.
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                // ==================================
                // 3. XỬ LÝ NGOẠI LỆ BẢO MẬT
                // ==================================

                .exceptionHandling(exception -> exception

                        // Chưa xác thực hoặc xác thực thất bại.
                        .authenticationEntryPoint(
                                authenticationEntryPoint
                        )

                        // Đã xác thực nhưng không đủ quyền.
                        .accessDeniedHandler(
                                accessDeniedHandler
                        )
                )

                // ==================================
                // 4. PHÂN QUYỀN TRUY CẬP API
                // ==================================

                .authorizeHttpRequests(auth -> auth

                        // Cho phép xử lý Error Dispatch nội bộ
                        // để tránh ghi đè lỗi HTTP ban đầu.
                        .dispatcherTypeMatchers(
                                DispatcherType.ERROR
                        ).permitAll()

                        // --------------------------
                        // API NỘI BỘ
                        // --------------------------

                        // Admin Service kiểm tra số phiếu
                        // chưa trả trước khi xóa tài khoản.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/internal/borrows/unreturned-count"
                        ).hasAuthority("SERVICE_ADMIN")

                        // Admin Service lấy dữ liệu thống kê.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/internal/stats/borrows"
                        ).hasAuthority("SERVICE_ADMIN")

                        // Đợt 4: chỉ Admin Service có quyền đọc tiền phạt đã quyết toán.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/internal/borrows/fines",
                                "/api/v1/internal/borrows/{id}/fine",
                                "/api/v1/internal/stats/fines"
                        ).hasAuthority("SERVICE_ADMIN")

                        // Từ chối API nội bộ chưa được cấp quyền.
                        .requestMatchers(
                                "/api/v1/internal/**"
                        ).denyAll()

                        // --------------------------
                        // UC-10: TẠO PHIẾU MƯỢN
                        // --------------------------

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/borrows"
                        ).hasAuthority("ROLE_READER")

                        // --------------------------
                        // QUẢN LÝ DANH SÁCH PHIẾU
                        // --------------------------

                        // Thủ thư và Quản trị viên được phép
                        // xem danh sách toàn bộ phiếu mượn.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/borrows"
                        ).hasAnyAuthority(
                                "ROLE_LIBRARIAN",
                                "ROLE_ADMIN"
                        )

                        // Danh sách phiếu quá hạn.
                        // Phải khai báo trước đường dẫn /{id}.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/borrows/overdue"
                        ).hasAnyAuthority(
                                "ROLE_LIBRARIAN",
                                "ROLE_ADMIN"
                        )

                        // --------------------------
                        // UC-13: PHIẾU MƯỢN CÁ NHÂN
                        // --------------------------

                        // Độc giả xem danh sách phiếu mượn
                        // và lịch sử mượn trả của bản thân.
                        //
                        // UserId phải được lấy từ JWT đã
                        // xác thực và introspection tại tầng Controller/Service.
                        // Không sử dụng UserId do Client cung cấp
                        // để xác định chủ sở hữu của danh sách.
                        //
                        // Chỉ ROLE_READER được phép truy cập.
                        // Librarian, Admin và các Service nội bộ
                        // không được phép sử dụng Endpoint này.
                        //
                        // Phải khai báo trước /borrows/{id}
                        // để tránh khớp nhầm "me" thành ID.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/borrows/me"
                        ).hasAuthority("ROLE_READER")

                        // Xem chi tiết phiếu mượn.
                        // Thủ thư được xem phiếu của các độc giả.
                        // Độc giả chỉ được xem phiếu của bản thân.
                        // Kiểm tra quyền sở hữu tại tầng nghiệp vụ.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/borrows/{id}"
                        ).hasAnyAuthority(
                                "ROLE_READER",
                                "ROLE_LIBRARIAN"
                        )

                        // --------------------------
                        // UC-11: DUYỆT / TỪ CHỐI
                        // --------------------------

                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/v1/borrows/{id}/approve",
                                "/api/v1/borrows/{id}/reject"
                        ).hasAuthority("ROLE_LIBRARIAN")

                        // --------------------------
                        // UC-12: XÁC NHẬN TRẢ SÁCH
                        // --------------------------

                        .requestMatchers(
                                HttpMethod.PUT,
                                "/api/v1/borrows/{id}/return"
                        ).hasAuthority("ROLE_LIBRARIAN")

                        // --------------------------
                        // UC-13: LỊCH SỬ MƯỢN TRẢ
                        // --------------------------

                        // Reader chỉ được xem lịch sử của mình.
                        // Librarian và Admin được xem lịch sử
                        // của các độc giả theo quyền quản lý.
                        //
                        // SERVICE_ADMIN được phép gọi nội bộ
                        // bằng Internal API Key.
                        //
                        // Quyền sở hữu của Reader sẽ được
                        // kiểm tra bổ sung tại tầng nghiệp vụ.
                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/users/{userId}/borrows"
                        ).hasAnyAuthority(
                                "ROLE_READER",
                                "ROLE_LIBRARIAN",
                                "ROLE_ADMIN",
                                "SERVICE_ADMIN"
                        )

                        // --------------------------
                        // DEFAULT DENY
                        // --------------------------

                        // Không tự động mở quyền cho các
                        // Endpoint chưa được định nghĩa.
                        .anyRequest().denyAll()
                )

                // ==================================
                // 5. ĐĂNG KÝ SECURITY FILTER
                // ==================================

                // JWT Filter đứng trước Filter xác thực
                // Username/Password mặc định.
                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                )

                // Internal API Key Filter đứng trước JWT Filter.
                .addFilterBefore(
                        internalApiKeyFilter,
                        JwtAuthenticationFilter.class
                );

        // Hoàn tất cấu hình Spring Security.
        return http.build();
    }
}