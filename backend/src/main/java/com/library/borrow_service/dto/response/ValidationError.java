
package com.library.borrow_service.dto.response;

/**
 * FILE: ValidationError.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Response
 *
 * VAI TRÒ:
 * Đại diện cho một lỗi kiểm tra dữ liệu đầu vào.
 *
 * @param field Tên trường dữ liệu không hợp lệ.
 * @param code Mã ràng buộc Validation bị vi phạm.
 */
public record ValidationError(
        String field,
        String code
) {
}
