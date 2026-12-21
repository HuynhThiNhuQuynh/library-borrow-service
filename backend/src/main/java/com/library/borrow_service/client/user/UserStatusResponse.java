/*
 * FILE: UserStatusResponse.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ: Nhận thông tin độc giả, không chứa số dư ví.
 * Không truy cập trực tiếp UserDB.
 */
package com.library.borrow_service.client.user;

import com.library.borrow_service.enums.MembershipTier;
import java.time.Instant;
import java.util.List;
/** Thông tin tài khoản; id là mã người dùng, roles là danh sách quyền,
 * vipExpiredAt là thời điểm hết hạn đã lưu, có thể null. */
public record UserStatusResponse(Integer id, String userName, String fullName,
        String status, List<String> roles, MembershipTier membershipTier, Instant vipExpiredAt) {
    /** Tài khoản đang hoạt động. */
    public boolean isActive() { return "ACTIVE".equals(status); }
    /** Có quyền độc giả; tầng nghiệp vụ quyết định cho phép mượn. */
    public boolean isReader() { return roles != null && roles.contains("READER"); }
}
