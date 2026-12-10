/*
 * FILE: BorrowItemRequest.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Request
 *
 * VAI TRÒ:
 * - Tiếp nhận thông tin của một đầu sách cần mượn.
 * - Kiểm tra mã sách và số lượng sách hợp lệ.
 * - Là thành phần con trong yêu cầu tạo phiếu mượn.
 *
 * LƯU Ý:
 * - Không tiếp nhận đơn giá thuê hoặc tiền cọc từ Client.
 * - Giá sách phải được lấy trực tiếp từ Book Service
 *   để tránh việc Client tự ý thay đổi giá.
 */

package com.library.borrow_service.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record BorrowItemRequest(

        // Mã sách tham chiếu đến Book Service.
        // Bắt buộc tồn tại và phải là số nguyên dương.
        @NotNull(message = "Ma sach khong duoc de trong")
        @Positive(message = "Ma sach phai lon hon 0")
        Integer bookId,

        // Số lượng bản sao của đầu sách cần mượn.
        // Không cho phép mượn số lượng bằng 0 hoặc số âm.
        @NotNull(message = "So luong khong duoc de trong")
        @Positive(message = "So luong phai lon hon 0")
        Integer quantity

) {
}