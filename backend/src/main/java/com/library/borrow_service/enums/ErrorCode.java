/*
 * FILE: ErrorCode.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Enumeration
 *
 * VAI TRÒ:
 * - Quản lý tập trung các mã lỗi của Borrow Service.
 * - Ánh xạ mỗi mã lỗi với một HTTP Status tương ứng.
 * - Cung cấp thông báo lỗi mặc định cho Client.
 * - Đảm bảo các Controller và Service sử dụng
 *   thống nhất mã lỗi trong toàn bộ hệ thống.
 *
 * LƯU Ý:
 * - Enum này không phải là Entity.
 * - Không ánh xạ hoặc lưu trữ trực tiếp trong BorrowDB.
 */

package com.library.borrow_service.enums;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    // =====================================================
    // NHÓM 1: LỖI DỮ LIỆU ĐẦU VÀO - HTTP 400
    // =====================================================

    VALIDATION_ERROR(
            HttpStatus.BAD_REQUEST,
            "Dữ liệu đầu vào không hợp lệ"
    ),

    INVALID_REQUEST(
            HttpStatus.BAD_REQUEST,
            "Yêu cầu không đúng định dạng"
    ),

    INSUFFICIENT_DEPOSIT_BALANCE(
            HttpStatus.BAD_REQUEST,
            "Số dư ví không đủ để đặt cọc"
    ),

    BORROW_LIMIT_EXCEEDED(
            HttpStatus.BAD_REQUEST,
            "Vượt quá số lượng sách được phép mượn"
    ),

    BORROW_DAYS_EXCEEDED(
            HttpStatus.BAD_REQUEST,
            "Vượt quá số ngày được phép mượn"
    ),

    // =====================================================
    // NHÓM 2: LỖI XÁC THỰC VÀ PHÂN QUYỀN
    // =====================================================

    UNAUTHORIZED(
            HttpStatus.UNAUTHORIZED,
            "Phiên đăng nhập không hợp lệ hoặc đã hết hạn"
    ),

    FORBIDDEN(
            HttpStatus.FORBIDDEN,
            "Bạn không có quyền thực hiện chức năng này"
    ),

    ACCOUNT_INACTIVE(
            HttpStatus.FORBIDDEN,
            "Tài khoản không ở trạng thái hoạt động"
    ),

    // =====================================================
    // NHÓM 3: KHÔNG TÌM THẤY TÀI NGUYÊN - HTTP 404
    // =====================================================

    BORROW_TICKET_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy phiếu mượn"
    ),

    BOOK_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy sách"
    ),

    RESOURCE_NOT_FOUND(
            HttpStatus.NOT_FOUND,
            "Không tìm thấy tài nguyên yêu cầu"
    ),

    // =====================================================
    // NHÓM 4: XUNG ĐỘT NGHIỆP VỤ - HTTP 409
    // =====================================================

    OVERDUE_BORROW_EXISTS(
            HttpStatus.CONFLICT,
            "Độc giả đang có phiếu mượn quá hạn"
    ),

    INSUFFICIENT_STOCK(
            HttpStatus.CONFLICT,
            "Sách vừa hết tồn kho khả dụng"
    ),

    INVALID_BORROW_STATUS(
            HttpStatus.CONFLICT,
            "Trạng thái phiếu không cho phép thực hiện thao tác"
    ),

    DATA_CONFLICT(
            HttpStatus.CONFLICT,
            "Dữ liệu đang bị xung đột"
    ),

    // =====================================================
    // NHÓM 5: LỖI PHƯƠNG THỨC VÀ ĐỊNH DẠNG HTTP
    // =====================================================

    METHOD_NOT_ALLOWED(
            HttpStatus.METHOD_NOT_ALLOWED,
            "Phương thức HTTP không được hỗ trợ"
    ),

    UNSUPPORTED_MEDIA_TYPE(
            HttpStatus.UNSUPPORTED_MEDIA_TYPE,
            "Định dạng dữ liệu không được hỗ trợ"
    ),

    // =====================================================
    // NHÓM 6: LỖI HỆ THỐNG VÀ LIÊN SERVICE
    // =====================================================

    SERVICE_UNAVAILABLE(
            HttpStatus.SERVICE_UNAVAILABLE,
            "Hệ thống đang bận, vui lòng thử lại sau ít phút"
    ),

    INTERNAL_SERVER_ERROR(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "Đã xảy ra lỗi nội bộ hệ thống"
    );

    // HTTP Status tương ứng với từng mã lỗi.
    private final HttpStatus httpStatus;

    // Thông báo mặc định được trả về Client.
    private final String message;

    // Constructor khởi tạo thông tin cho mỗi phần tử Enum.
    ErrorCode(HttpStatus httpStatus, String message) {
        this.httpStatus = httpStatus;
        this.message = message;
    }

    // Lấy HTTP Status để xây dựng HTTP Response.
    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    // Lấy nội dung thông báo lỗi mặc định.
    public String getMessage() {
        return message;
    }
}