/*
 * FILE: BorrowDetailResponse.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Response
 *
 * VAI TRÒ:
 * - Trả thông tin một đầu sách thuộc phiếu mượn.
 * - Cung cấp số lượng và đơn giá tại thời điểm tạo phiếu.
 * - Tách dữ liệu trả về API khỏi Entity BorrowDetail.
 *
 * LƯU Ý:
 * - Không trả trực tiếp đối tượng BorrowTicket lồng bên trong.
 * - Tránh phụ thuộc vào cơ chế Lazy Loading của Hibernate.
 */

package com.library.borrow_service.dto.response;

import java.math.BigDecimal;

public record BorrowDetailResponse(

        // Mã chi tiết phiếu mượn.
        Integer detailId,

        // Mã sách tham chiếu đến Book Service.
        Integer bookId,

        // Số lượng bản sao được mượn.
        Integer quantity,

        // Đơn giá thuê được lưu tại thời điểm tạo phiếu.
        BigDecimal unitRentalPrice,

        // Đơn giá cọc được lưu tại thời điểm tạo phiếu.
        BigDecimal unitDepositPrice

) {
}