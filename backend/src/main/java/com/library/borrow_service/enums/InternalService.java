/*
 * FILE: InternalService.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Enum
 *
 * VAI TRÒ:
 * - Định nghĩa danh tính các Service nội bộ.
 * - Phân biệt quyền của Service với quyền người dùng.
 * - Cung cấp Authority cho Spring Security.
 */

package com.library.borrow_service.enums;

public enum InternalService {

    // User & Wallet Service.
    USER,

    // Book & E-Reading Service.
    BOOK,

    // System Admin Service.
    ADMIN;

    /**
     * Chuyển danh tính Service thành Authority.
     *
     * Ví dụ:
     * USER  -> SERVICE_USER
     * BOOK  -> SERVICE_BOOK
     * ADMIN -> SERVICE_ADMIN
     *
     * @return Authority dùng để phân quyền nội bộ.
     */
    public String getAuthority() {
        return "SERVICE_" + name();
    }
}