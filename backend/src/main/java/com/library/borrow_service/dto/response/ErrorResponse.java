/*
 * FILE: ErrorResponse.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Response
 *
 * VAI TRÒ:
 * - Định nghĩa cấu trúc JSON phản hồi khi API xảy ra lỗi.
 * - Đảm bảo Web và Android nhận được dữ liệu lỗi thống nhất.
 * - Tuân thủ hai trường error và message trong API Contract.
 *
 * LƯU Ý:
 * - Không chứa Stack Trace.
 * - Không chứa thông tin kết nối cơ sở dữ liệu.
 * - Không tiết lộ JWT, mật khẩu hoặc thông tin nội bộ.
 */

package com.library.borrow_service.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

// Không đưa các trường có giá trị null vào JSON Response.
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(

        // Mã lỗi để Frontend nhận diện và xử lý.
        String error,

        // Thông báo lỗi có thể hiển thị cho người dùng.
        String message,

        // Danh sách lỗi chi tiết theo từng trường dữ liệu.
        // Chỉ sử dụng khi Request DTO vi phạm Validation.
        Map<String, String> details

) {

    /**
     * Constructor dành cho lỗi nghiệp vụ thông thường.
     *
     * Không cần truyền details nếu lỗi không liên quan
     * đến việc kiểm tra các trường dữ liệu đầu vào.
     */
    public ErrorResponse(String error, String message) {
        this(error, message, null);
    }
}