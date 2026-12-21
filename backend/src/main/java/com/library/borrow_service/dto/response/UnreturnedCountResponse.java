/*
 * FILE: UnreturnedCountResponse.java
 * VAI TRÒ: Trả count cho Admin để kiểm tra trước khi xóa tài khoản.
 */
package com.library.borrow_service.dto.response;
public record UnreturnedCountResponse(Integer userId, long count) {}
