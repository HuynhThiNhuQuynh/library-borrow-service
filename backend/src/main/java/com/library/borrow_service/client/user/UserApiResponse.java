/*
 * FILE: UserApiResponse.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ: Đọc cấu trúc phản hồi liên dịch vụ.
 * Không truy cập trực tiếp UserDB.
 */
package com.library.borrow_service.client.user;

/** Envelope nhận từ User Service; không dùng mã lỗi nội bộ Borrow để giải mã. */
public record UserApiResponse<T>(Boolean success, String messageCode, String message, T data) {}
