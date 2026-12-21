/*
 * FILE: TokenIntrospectionClient.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: External Service Client
 * VAI TRÒ:
 * - Kiểm tra trạng thái access token và lấy roles từ User Service.
 * - Gửi biểu mẫu RFC 7662; phản hồi không bọc trong data.
 * - User Service cần cấp quyền introspection cho Borrow bằng key riêng.
 * - Lỗi kết nối/cấu hình trả 503; phiên không hoạt động trả 401.
 */
package com.library.borrow_service.client.user;

import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.UserRole;
import com.library.borrow_service.exception.BusinessException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.util.EnumSet;
import java.util.Set;

@Component
public class TokenIntrospectionClient {
    private final RestClient client;

    public TokenIntrospectionClient(@Qualifier("userRestClient") RestClient client) {
        this.client = client;
    }

    public Set<UserRole> getActiveRoles(String token, String subject, String sessionId) {
        var form = new LinkedMultiValueMap<String, String>();
        form.add("token", token);
        form.add("token_type_hint", "access_token");

        final JsonNode body;
        try {
            body = client.post().uri("/api/v1/internal/oauth2/introspect")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(JsonNode.class);
        } catch (RestClientException ex) {
            // Không log token, header, hoặc nội dung trả về chứa dữ liệu người dùng.
            throw unavailable();
        }

        if (body == null || !body.isObject() || !body.path("active").isBoolean()) throw unavailable();
        if (!body.path("active").asBoolean()) throw new BusinessException(ErrorCode.UNAUTHORIZED);
        if (!body.path("sub").isTextual() || !subject.equals(body.path("sub").asText())
                || !body.path("sid").isTextual() || !sessionId.equals(body.path("sid").asText())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        JsonNode roleNodes = body.path("roles");
        if (!roleNodes.isArray()) throw unavailable();
        Set<UserRole> roles = EnumSet.noneOf(UserRole.class);
        for (int i = 0; i < roleNodes.size(); i++) {
            JsonNode node = roleNodes.get(i);
            if (!node.isTextual()) throw unavailable();
            try {
                roles.add(UserRole.valueOf(node.asText()));
            } catch (IllegalArgumentException ex) {
                throw unavailable();
            }
        }
        return Set.copyOf(roles);
    }

    private BusinessException unavailable() {
        return new BusinessException(ErrorCode.SERVICE_UNAVAILABLE);
    }
}
