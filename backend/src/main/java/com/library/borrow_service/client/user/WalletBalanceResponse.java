/*
 * FILE: WalletBalanceResponse.java
 * MODULE: LibHub - Borrow Service
 * VAI TRÒ: Nhận số dư khả dụng và số dư đang giữ.
 * Không truy cập trực tiếp UserDB.
 */
package com.library.borrow_service.client.user;

/** Hai số dư là chuỗi số nguyên VND không âm; không phải số dư riêng của phiếu. */
public record WalletBalanceResponse(String availableBalance, String heldBalance) {}
