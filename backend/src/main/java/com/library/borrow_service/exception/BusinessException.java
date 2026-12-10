/*
 * FILE: BusinessException.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Exception
 *
 * VAI TRÒ:
 * - Đại diện cho ngoại lệ phát sinh trong quá trình
 *   xử lý nghiệp vụ mượn và trả sách.
 * - Mang theo ErrorCode để GlobalExceptionHandler
 *   xác định HTTP Status và nội dung phản hồi.
 * - Cho phép sử dụng thông báo mặc định hoặc tùy chỉnh.
 *
 * LƯU Ý:
 * - Kế thừa RuntimeException.
 * - Khi ngoại lệ được ném ra khỏi phương thức Transactional,
 *   Spring mặc định sẽ rollback giao dịch CSDL cục bộ.
 * - Không tự động rollback dữ liệu tại các Service khác.
 */

package com.library.borrow_service.exception;

import com.library.borrow_service.enums.ErrorCode;

public class BusinessException extends RuntimeException {

    // Mã lỗi nghiệp vụ phát sinh.
    private final ErrorCode errorCode;

    /**
     * Constructor 1:
     * Sử dụng thông báo mặc định của ErrorCode.
     *
     * Phù hợp với các lỗi không cần bổ sung thông tin.
     */
    public BusinessException(ErrorCode errorCode) {

        // Truyền thông báo vào RuntimeException.
        super(errorCode.getMessage());

        this.errorCode = errorCode;
    }

    /**
     * Constructor 2:
     * Cho phép tùy chỉnh thông báo lỗi.
     *
     * Ví dụ: thông báo cụ thể số tiền cọc còn thiếu.
     */
    public BusinessException(
            ErrorCode errorCode,
            String message
    ) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * Constructor 3:
     * Lưu lại nguyên nhân gốc của ngoại lệ.
     *
     * Sử dụng khi chuyển đổi lỗi kỹ thuật hoặc lỗi
     * từ Service khác thành lỗi của Borrow Service.
     */
    public BusinessException(
            ErrorCode errorCode,
            Throwable cause
    ) {
        super(errorCode.getMessage(), cause);
        this.errorCode = errorCode;
    }

    /**
     * Cung cấp mã lỗi cho GlobalExceptionHandler.
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }
}