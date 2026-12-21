/*
 * FILE: WalletReleaseResponse.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ: Nhận kết quả giao dịch ví RELEASE.
 * Không truy cập trực tiếp UserDB.
 */
package com.library.borrow_service.client.user;

/** transactionId: ID giao dịch int64; availableDelta và heldDelta:
 * mức thay đổi số dư bằng chuỗi VND có dấu, không phải số dư cuối. */
public record WalletReleaseResponse(Long transactionId, String availableDelta, String heldDelta) {}
