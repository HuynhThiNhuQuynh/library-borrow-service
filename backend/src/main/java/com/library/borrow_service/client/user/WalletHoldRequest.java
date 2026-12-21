/*
 * FILE: WalletHoldRequest.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ: Đóng gói yêu cầu giữ cọc.
 * Không truy cập trực tiếp UserDB.
 */
package com.library.borrow_service.client.user;

/** userId: chủ ví; borrowReference: tham chiếu phiếu ổn định;
 * operationKey: mã thao tác đã lưu, giữ nguyên khi gửi lại.
 * amount: chuỗi số nguyên VND dương. */
public record WalletHoldRequest(Integer userId, String borrowReference, String operationKey, String amount) {}
