/*
 * FILE: BorrowTicketResponse.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Response
 *
 * VAI TRÒ:
 * - Trả thông tin đầy đủ của một phiếu mượn sách.
 * - Cung cấp trạng thái phiếu và trạng thái tiền cọc.
 * - Trả danh sách các sách thuộc phiếu mượn.
 * - Hỗ trợ các chức năng quản lý và lịch sử mượn trả.
 *
 * LƯU Ý:
 * - Không trả trực tiếp Entity BorrowTicket ra REST API.
 * - Không chứa mật khẩu, JWT hoặc thông tin nhạy cảm.
 * - Dữ liệu phải được kiểm tra quyền truy cập trước khi trả về.
 */

package com.library.borrow_service.dto.response;

import com.library.borrow_service.enums.BorrowStatus;
import com.library.borrow_service.enums.DepositStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record BorrowTicketResponse(

        // Mã phiếu mượn.
        Integer ticketId,

        // Mã độc giả sở hữu phiếu mượn.
        Integer userId,

        // Thời điểm mượn sách.
        Instant borrowDate,

        // Hạn trả sách.
        Instant dueDate,

        // Thời điểm trả sách thực tế.
        // Có thể null nếu sách chưa được trả.
        Instant returnDate,

        // Tổng tiền cọc được ghi nhận trong BorrowDB.
        BigDecimal totalDepositAmount,

        // Tổng tiền phạt của phiếu mượn.
        BigDecimal fineAmount,

        // Trạng thái xử lý khoản tiền cọc.
        DepositStatus depositStatus,

        // Trạng thái nghiệp vụ hiện tại của phiếu.
        BorrowStatus status,

        // Ghi chú của phiếu mượn.
        String note,

        // Thời điểm tạo bản ghi.
        Instant createdAt,

        // Thời điểm cập nhật bản ghi gần nhất.
        Instant updatedAt,

        // Danh sách các đầu sách thuộc phiếu mượn.
        List<BorrowDetailResponse> items

) {
}