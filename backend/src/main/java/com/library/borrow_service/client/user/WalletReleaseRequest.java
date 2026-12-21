/*
 * FILE: WalletReleaseRequest.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ: Đóng gói yêu cầu hoàn cọc.
 * Không truy cập trực tiếp UserDB.
 */
package com.library.borrow_service.client.user;

/** userId: chủ ví; borrowReference: tham chiếu phiếu ổn định;
 * operationKey: mã thao tác đã lưu, giữ nguyên khi gửi lại.
 * Không gửi amount; User Service tự xác định khoản còn giữ. */
public record WalletReleaseRequest(Integer userId, String borrowReference, String operationKey) {}
