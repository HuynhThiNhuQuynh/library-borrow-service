/*
 * FILE: AuthenticatedUser.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 * VAI TRÒ: Danh tính đã xác thực gồm User ID, sub, sid và tập quyền
 * chính thức do User Service trả về từ phiên còn hiệu lực.
 */
package com.library.borrow_service.security;

import com.library.borrow_service.enums.UserRole;
import java.util.Set;

public record AuthenticatedUser(Integer userId, String subject,
                                Set<UserRole> roles, String sessionId) {
    public AuthenticatedUser {
        roles = Set.copyOf(roles);
    }

    public boolean hasRole(UserRole role) {
        return roles.contains(role);
    }

    public boolean isOwner(Integer ownerId) {
        return userId != null && userId.equals(ownerId);
    }
}
