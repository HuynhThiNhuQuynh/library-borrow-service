/*
 * FILE: DepositStatus.java
 * MODULE: Borrow & Return Service - LibHub
 * LAYER: Enumeration
 *
 * VAI TRÒ:
 * - Định nghĩa các trạng thái tiền cọc của phiếu mượn.
 * - Theo dõi vòng đời khoản tiền cọc trong User & Wallet Service.
 * - Đồng bộ trạng thái nghiệp vụ với cột DepositStatus
 *   trong bảng BorrowTickets.
 */

package com.library.borrow_service.enums;

public enum DepositStatus {

    // Không phát sinh tiền cọc.
    // Áp dụng khi khoản tiền cọc phải giữ bằng 0,
    // ví dụ thành viên VIP được miễn 100% tiền cọc.
    NONE,

    // Tiền cọc đang được giữ trong ví của độc giả.
    HOLDING,

    // Khoản tiền cọc đã được giải phóng.
    // Ví dụ: phiếu bị từ chối hoặc trả sách không bị phạt.
    RELEASED,

    // Tiền cọc đã bị khấu trừ theo kết quả quyết toán.
    DEDUCTED
}