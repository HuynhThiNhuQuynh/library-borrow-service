/*
 * FILE: CreateBorrowRequest.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: DTO Request
 * USE CASE: UC-10 - Tao phieu muon sach
 *
 * VAI TRÒ:
 * - Tiếp nhận dữ liệu tạo phiếu mượn từ Web và Android.
 * - Kiểm tra số ngày mượn, ghi chú và danh sách sách.
 * - Chuyển dữ liệu hợp lệ đến tầng Service xử lý nghiệp vụ.
 *
 * NGUYÊN TẮC BẢO MẬT:
 * - userId trong request chỉ được giữ để tương thích API Contract.
 * - Danh tính độc giả phải được xác định từ JWT đã xác thực.
 * - Không sử dụng userId trong body để xác định chủ phiếu.
 *
 * LƯU Ý:
 * - Giới hạn số ngày và số lượng sách theo hạng FREE/VIP
 *   sẽ được kiểm tra tại tầng Service.
 */

package com.library.borrow_service.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateBorrowRequest(

        // Trường tương thích với API Contract hiện tại.
        // Không bắt buộc vì danh tính thực tế được lấy từ JWT.
        Integer userId,

        // Số ngày độc giả muốn mượn sách.
        // Tùy chọn; null lấy maxBorrowDays từ gói. Nếu có, phải dương.
        // Giới hạn tối đa được lấy từ System Admin Service.
        @Positive(message = "So ngay muon phai lon hon 0")
        Integer borrowDays,

        // Ghi chú bổ sung của độc giả.
        // Không bắt buộc, nhưng tối đa 250 ký tự,
        // tương ứng với cột Note trong BorrowTickets.
        @Size(
                max = 250,
                message = "Ghi chu khong duoc vuot qua 250 ky tu"
        )
        String note,

        // Danh sách các đầu sách muốn mượn.
        // NotEmpty: không được null hoặc rỗng.
        // NotNull: từng phần tử không được null.
        // Valid: kiểm tra bookId và quantity của từng phần tử.
        @NotEmpty(message = "Phai chon it nhat mot dau sach")
        @Size(max = 100, message = "Toi da 100 dau sach")
        List<@NotNull @Valid BorrowItemRequest> items

) {
}