
package com.library.borrow_service.enums;

/**
 * Vai trò:
 * Định nghĩa danh sách mã phản hồi thành công
 * của Borrow Service.
 *
 * Trách nhiệm:
 * - Chuẩn hóa trường messageCode trong JSON Response.
 * - Cung cấp thông báo tiếng Việt tương ứng.
 * - Tránh khai báo chuỗi mã thành công rải rác
 *   trong Controller và Service.
 */
public enum SuccessCode {

    // UC-10: Tạo phiếu mượn sách.
    BORROW_CREATE_SUCCESS(
        "Tạo phiếu mượn thành công"
    ),

    // Lấy danh sách phiếu mượn.
    BORROW_LIST_SUCCESS(
        "Lấy danh sách phiếu mượn thành công"
    ),

    // Lấy thông tin chi tiết một phiếu mượn.
    BORROW_GET_SUCCESS(
        "Lấy thông tin phiếu mượn thành công"
    ),

    // UC-11: Thủ thư duyệt phiếu mượn.
    BORROW_APPROVE_SUCCESS(
        "Duyệt phiếu mượn thành công"
    ),

    // Thủ thư từ chối phiếu mượn.
    BORROW_REJECT_SUCCESS(
        "Từ chối phiếu mượn thành công"
    ),

    // UC-12: Xác nhận trả sách.
    BORROW_RETURN_SUCCESS(
        "Xác nhận trả sách thành công"
    ),

    // UC-13: Xem lịch sử mượn trả.
    BORROW_HISTORY_SUCCESS(
        "Lấy lịch sử mượn trả thành công"
    ),

    // Lấy danh sách phiếu mượn quá hạn.
    BORROW_OVERDUE_LIST_SUCCESS(
        "Lấy danh sách phiếu mượn quá hạn thành công"
    ),

    // API nội bộ: Đếm số phiếu chưa hoàn tất.
    BORROW_UNRETURNED_COUNT_SUCCESS(
        "Đếm số phiếu chưa hoàn tất thành công"
    ),

    // API nội bộ: Thống kê nghiệp vụ mượn trả.
    BORROW_STATS_SUCCESS(
        "Lấy thống kê mượn trả thành công"
    ),

    BORROW_FINE_LIST_SUCCESS("Lấy danh sách tiền phạt thành công"),

    BORROW_FINE_STATS_SUCCESS("Lấy thống kê tiền phạt thành công"),

    BORROW_FINE_GET_SUCCESS("Lấy chi tiết tiền phạt thành công");

    /**
     * Thông báo mặc định tương ứng với mã thành công.
     */
    private final String message;

    /**
     * Khởi tạo mã thành công.
     *
     * @param message Thông báo tiếng Việt.
     */
    SuccessCode(String message) {
        this.message = message;
    }

    /**
     * Lấy thông báo mặc định của mã thành công.
     *
     * @return Nội dung thông báo.
     */
    public String getMessage() {
        return message;
    }
}
