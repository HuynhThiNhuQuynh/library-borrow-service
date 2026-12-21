/*
 * FILE: BorrowQueryController.java
 * VAI TRÒ: Nhóm API chỉ đọc cho độc giả, thủ thư, quản trị viên và Admin Service.
 * Giá trị page/limit không tin cậy được kiểm tra tại BorrowQueryService.
 */
package com.library.borrow_service.controller;

import com.library.borrow_service.dto.response.*;
import com.library.borrow_service.enums.*;
import com.library.borrow_service.security.AuthenticatedUser;
import com.library.borrow_service.service.BorrowQueryService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestController
@RequestMapping("/api/v1")
public class BorrowQueryController {
    private final BorrowQueryService service;
    public BorrowQueryController(BorrowQueryService service) { this.service = service; }

    @GetMapping("/borrows")
    public ApiResponse<BorrowPageResponse> all(@AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(name="userId",required=false) Integer userId,
            @RequestParam(name="status",required=false) BorrowStatus status,
            @RequestParam(name="page",defaultValue="1") int page,
            @RequestParam(name="limit",defaultValue="20") int limit) {
        return ApiResponse.success(SuccessCode.BORROW_LIST_SUCCESS, service.listAll(actor,userId,status,page,limit));
    }

    @GetMapping("/borrows/me")
    public ApiResponse<BorrowPageResponse> mine(@AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(name="status",required=false) BorrowStatus status,
            @RequestParam(name="page",defaultValue="1") int page,
            @RequestParam(name="limit",defaultValue="20") int limit) {
        return ApiResponse.success(SuccessCode.BORROW_HISTORY_SUCCESS, service.myBorrows(actor,status,page,limit));
    }

    @GetMapping("/borrows/{id}")
    public ApiResponse<BorrowTicketResponse> detail(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable("id") Integer id) {
        return ApiResponse.success(SuccessCode.BORROW_GET_SUCCESS, service.get(id,actor));
    }

    @GetMapping("/borrows/overdue")
    public ApiResponse<BorrowPageResponse> overdue(@AuthenticationPrincipal AuthenticatedUser actor,
            @RequestParam(name="page",defaultValue="1") int page,
            @RequestParam(name="limit",defaultValue="20") int limit) {
        return ApiResponse.success(SuccessCode.BORROW_OVERDUE_LIST_SUCCESS,
                service.listAll(actor,null,BorrowStatus.OVERDUE,page,limit));
    }

    @GetMapping("/users/{userId}/borrows")
    public ApiResponse<BorrowPageResponse> history(Authentication auth, @PathVariable("userId") Integer id,
            @RequestParam(name="status",required=false) BorrowStatus status,
            @RequestParam(name="page",defaultValue="1") int page,
            @RequestParam(name="limit",defaultValue="20") int limit) {
        return ApiResponse.success(SuccessCode.BORROW_HISTORY_SUCCESS,
                service.history(auth.getPrincipal(),id,status,page,limit));
    }

    @GetMapping("/internal/borrows/unreturned-count")
    public ApiResponse<UnreturnedCountResponse> count(Authentication auth, @RequestParam("userId") Integer id) {
        return ApiResponse.success(SuccessCode.BORROW_UNRETURNED_COUNT_SUCCESS, service.countUnreturned(auth.getPrincipal(),id));
    }

    @GetMapping("/internal/stats/borrows")
    public ApiResponse<BorrowStatsResponse> stats(Authentication auth, @RequestParam("from") Instant from,
            @RequestParam("to") Instant to, @RequestParam("granularity") String granularity) {
        return ApiResponse.success(SuccessCode.BORROW_STATS_SUCCESS, service.stats(auth.getPrincipal(),from,to,granularity));
    }
}
