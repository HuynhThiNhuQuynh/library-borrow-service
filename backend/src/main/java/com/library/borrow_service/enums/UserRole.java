/*
 * FILE: UserRole.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Enumeration
 *
 * VAI TRÒ:
 * - Định nghĩa các vai trò người dùng trong hệ thống.
 * - Chuẩn hóa dữ liệu Role nhận được từ phiên đã introspect.
 * - Hỗ trợ cơ chế phân quyền RBAC của Spring Security.
 *
 * LƯU Ý:
 * - Không phải Entity và không lưu trong BorrowDB.
 * - Thông tin vai trò chính thức thuộc User Service.
 * - ADMIN không mặc định kế thừa quyền LIBRARIAN.
 */

package com.library.borrow_service.enums;

public enum UserRole {

    // Độc giả: tạo phiếu và xem dữ liệu mượn cá nhân.
    READER,

    // Thủ thư: duyệt, từ chối và xác nhận trả sách.
    LIBRARIAN,

    // Quản trị viên: quản trị và xem dữ liệu theo quyền.
    ADMIN;

    /**
     * Chuyển vai trò nghiệp vụ sang định dạng Authority
     * được sử dụng trong Spring Security.
     *
     * Ví dụ:
     * READER -> ROLE_READER
     * LIBRARIAN -> ROLE_LIBRARIAN
     * ADMIN -> ROLE_ADMIN
     *
     * @return Tên Authority tương ứng với vai trò.
     */
    public String getAuthority() {
        return "ROLE_" + name();
    }
}