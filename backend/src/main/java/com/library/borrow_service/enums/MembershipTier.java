/*
 * FILE: MembershipTier.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Enumeration
 *
 * VAI TRÒ:
 * - Định nghĩa các hạng thành viên trong hệ thống LibHub.
 * - Hỗ trợ tiếp nhận thông tin hạng thẻ từ User Service.
 * - Xác định chính sách mượn tương ứng từ Admin Service.
 *
 * LƯU Ý:
 * - Không lưu cứng số ngày mượn, số lượng sách hoặc
 *   tỷ lệ giảm tiền cọc trong Enum này.
 * - Những chính sách trên do Admin Service quản lý.
 */

package com.library.borrow_service.enums;

public enum MembershipTier {

    // Thành viên sử dụng gói miễn phí.
    FREE,

    // Thành viên sử dụng gói nâng cấp VIP.
    VIP
}