/*
 * FILE: CreateBorrowResponse.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Response
 * USE CASE: UC-10 - Tao phieu muon sach
 *
 * VAI TRÒ:
 * - Trả kết quả sau khi tạo phiếu mượn thành công.
 * - Cung cấp thông tin hạng thành viên được áp dụng.
 * - Hiển thị tiền cọc ban đầu, tỷ lệ giảm và tiền cọc thực tế.
 * - Cung cấp hạn trả sách cho Web và Android.
 *
 * LƯU Ý:
 * - Dữ liệu do Backend tính toán.
 * - Không lấy các giá trị tài chính trực tiếp từ Client.
 */

package com.library.borrow_service.dto.response;

import com.library.borrow_service.enums.BorrowStatus;
import com.library.borrow_service.enums.MembershipTier;

import java.math.BigDecimal;
import java.time.Instant;

public record CreateBorrowResponse(

        // Mã phiếu mượn được PostgreSQL cấp.
        Integer ticketId,

        // Trạng thái phiếu sau khi tạo thành công.
        BorrowStatus status,

        // Hạng thành viên được áp dụng khi tạo phiếu.
        MembershipTier membershipTierApplied,

        // Tổng tiền cọc trước khi áp dụng ưu đãi.
        BigDecimal originalDeposit,

        // Tỷ lệ phần trăm giảm tiền cọc.
        // Ví dụ: 50 tương ứng với giảm 50%.
        BigDecimal discountPercent,

        // Số tiền cọc thực tế đã được khóa trong ví.
        BigDecimal lockedDepositAmount,

        // Hạn trả sách dưới dạng thời điểm UTC.
        // Instant hỗ trợ biểu diễn thời gian có hậu tố Z
        // như trong API Contract của nhóm.
        Instant dueDate

) {
}