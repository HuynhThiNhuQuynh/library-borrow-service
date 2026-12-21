
package com.library.borrow_service.dto.response;

import java.util.List;

/**
 * FILE: ValidationErrorData.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Response
 *
 * VAI TRÒ:
 * Đóng gói danh sách lỗi Validation trong trường data.
 *
 * @param errors Danh sách các lỗi dữ liệu đầu vào.
 */
public record ValidationErrorData(
        List<ValidationError> errors
) {
    public ValidationErrorData {
        // Tạo danh sách bất biến để tránh thay đổi
        // nội dung lỗi sau khi khởi tạo Response.
        errors = List.copyOf(errors);
    }
}
