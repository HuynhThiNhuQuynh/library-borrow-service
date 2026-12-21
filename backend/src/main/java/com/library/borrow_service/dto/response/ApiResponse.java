
package com.library.borrow_service.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.enums.SuccessCode;

import java.util.Objects;

/**
 * Vai trò:
 * Định nghĩa cấu trúc JSON Response chung
 * cho toàn bộ API của Borrow Service.
 *
 * Cấu trúc được đồng bộ theo User Service:
 * - success: Kết quả xử lý.
 * - messageCode: Mã thành công hoặc mã lỗi.
 * - message: Thông báo.
 * - data: Dữ liệu trả về.
 *
 * @param <T> Kiểu dữ liệu được chứa trong trường data.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ApiResponse<T>(

    boolean success,
    String messageCode,
    String message,
    T data

) {

    /**
     * Compact constructor của Java Record.
     *
     * Đảm bảo messageCode và message không được null.
     * Trường data được phép null.
     */
    public ApiResponse {
        Objects.requireNonNull(
            messageCode,
            "messageCode must not be null"
        );

        Objects.requireNonNull(
            message,
            "message must not be null"
        );
    }

    /**
     * Tạo Response cho trường hợp thành công.
     *
     * @param code Mã thành công đã được định nghĩa.
     * @param data Dữ liệu nghiệp vụ trả về.
     * @param <T> Kiểu dữ liệu.
     * @return Response có success = true.
     */
    public static <T> ApiResponse<T> success(
        SuccessCode code,
        T data
    ) {
        return new ApiResponse<>(
            true,
            code.name(),
            code.getMessage(),
            data
        );
    }

    /**
     * Tạo Response lỗi với thông báo mặc định.
     *
     * @param code Mã lỗi nghiệp vụ hoặc hệ thống.
     * @param data Dữ liệu bổ sung của lỗi, nếu có.
     * @param <T> Kiểu dữ liệu bổ sung.
     * @return Response có success = false.
     */
    public static <T> ApiResponse<T> failure(
        ErrorCode code,
        T data
    ) {
        return new ApiResponse<>(
            false,
            code.name(),
            code.getMessage(),
            data
        );
    }

    /**
     * Tạo Response lỗi với thông báo tùy chỉnh.
     *
     * Sử dụng khi cần cung cấp thông báo cụ thể
     * hơn thông báo mặc định của ErrorCode.
     *
     * Ví dụ: Thông báo số tiền còn thiếu để đặt cọc.
     *
     * @param code Mã lỗi.
     * @param message Thông báo lỗi cụ thể.
     * @param data Dữ liệu bổ sung.
     * @param <T> Kiểu dữ liệu bổ sung.
     * @return Response lỗi.
     */
    public static <T> ApiResponse<T> failure(
        ErrorCode code,
        String message,
        T data
    ) {
        return new ApiResponse<>(
            false,
            code.name(),
            message,
            data
        );
    }

    /**
     * Ghi đè toString để hạn chế việc vô tình
     * ghi dữ liệu nghiệp vụ vào log hệ thống.
     *
     * Không hiển thị nội dung trường data.
     */
    @Override
    public String toString() {
        return "ApiResponse[success=" + success
            + ", messageCode=" + messageCode
            + ", data=REDACTED]";
    }
}
