/*
 * FILE: ExternalService.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Enum
 *
 * VAI TRÒ:
 * - Định nghĩa các Service phụ thuộc của Borrow Service.
 * - Xác định đích đến của HTTP Request gửi đi.
 * - Hỗ trợ ghi nhận lỗi giao tiếp liên Service.
 *
 * PHÂN BIỆT:
 * - InternalService: danh tính Service gọi vào Borrow.
 * - ExternalService: Service được Borrow gọi đến.
 */

package com.library.borrow_service.enums;

public enum ExternalService {

    // Dịch vụ quản lý tài khoản và ví tiền.
    USER("User & Wallet Service"),

    // Dịch vụ quản lý sách và đọc Ebook.
    BOOK("Book & E-Reading Service"),

    // Dịch vụ quản trị và cấu hình hệ thống.
    ADMIN("System Admin Service");

    // Tên hiển thị của Service.
    private final String displayName;

    /**
     * Constructor của Enum.
     *
     * @param displayName Tên đầy đủ của Service.
     */
    ExternalService(String displayName) {
        this.displayName = displayName;
    }

    /**
     * Lấy tên hiển thị của Service.
     *
     * @return Tên đầy đủ của Service.
     */
    public String getDisplayName() {
        return displayName;
    }
}