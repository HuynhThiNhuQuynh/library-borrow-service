/*
 * FILE: AuthenticatedUser.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Security
 *
 * VAI TRÒ:
 * - Đại diện cho danh tính người dùng đã được xác thực.
 * - Lưu thông tin cần thiết được trích xuất từ JWT.
 * - Cung cấp userId và role cho Controller, Service.
 * - Hỗ trợ kiểm tra quyền sở hữu tài nguyên theo BR-16.
 *
 * LƯU Ý:
 * - Không phải Entity.
 * - Không lưu dữ liệu vào BorrowDB.
 * - Không chứa mật khẩu, JWT Secret hoặc số dư ví.
 * - Chỉ được khởi tạo từ Token đã xác thực hợp lệ.
 */

package com.library.borrow_service.security;

import com.library.borrow_service.enums.UserRole;

public record AuthenticatedUser(

        // ID người dùng trong UserDB.
        Integer userId,

        // Định danh người dùng trong JWT Claim sub.
        String subject,

        // Vai trò đã được xác thực từ JWT.
        UserRole role,

        // Định danh duy nhất của Access Token.
        String tokenId

) {

    /**
     * Kiểm tra người dùng có vai trò được yêu cầu hay không.
     *
     * @param requiredRole Vai trò cần kiểm tra.
     * @return true nếu người dùng có đúng vai trò.
     */
    public boolean hasRole(UserRole requiredRole) {
        return role == requiredRole;
    }

    /**
     * Kiểm tra tài nguyên có thuộc sở hữu người dùng không.
     *
     * Sử dụng khi kiểm tra quyền xem phiếu mượn cá nhân.
     *
     * @param ownerId ID chủ sở hữu tài nguyên.
     * @return true nếu ID chủ sở hữu trùng với userId.
     */
    public boolean isOwner(Integer ownerId) {
        return userId != null && userId.equals(ownerId);
    }
}