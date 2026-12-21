/*
 * FILE: BorrowPageResponse.java
 * VAI TRÒ: Dữ liệu phân trang ổn định cho Web/Android; page bắt đầu từ 1.
 */
package com.library.borrow_service.dto.response;

import java.util.List;
public record BorrowPageResponse(List<BorrowTicketResponse> items, int page, int limit,
                                 long totalItems, int totalPages) {}
