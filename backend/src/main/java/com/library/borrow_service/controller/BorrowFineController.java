/* FILE: BorrowFineController.java - Ba API tiền phạt nội bộ dùng bởi Admin Service.
 * SecurityConfig kiểm tra SERVICE_ADMIN; service xác minh lại danh tính.
 */
package com.library.borrow_service.controller;

import com.library.borrow_service.dto.response.ApiResponse;
import com.library.borrow_service.dto.response.BorrowFineResponses.*;
import com.library.borrow_service.enums.SuccessCode;
import com.library.borrow_service.service.BorrowFineService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/internal")
public class BorrowFineController {
    private final BorrowFineService service;

    public BorrowFineController(BorrowFineService service) { this.service = service; }

    @GetMapping("/borrows/fines")
    public ApiResponse<Page> list(Authentication auth,
            @RequestParam(name = "userId", required = false) Integer userId,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        return ApiResponse.success(SuccessCode.BORROW_FINE_LIST_SUCCESS,
                service.list(auth.getPrincipal(), userId, from, to, page, limit));
    }

    @GetMapping("/stats/fines")
    public ApiResponse<Stats> stats(Authentication auth,
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam("granularity") String granularity) {
        return ApiResponse.success(SuccessCode.BORROW_FINE_STATS_SUCCESS,
                service.stats(auth.getPrincipal(), from, to, granularity));
    }

    @GetMapping("/borrows/{id}/fine")
    public ApiResponse<Detail> detail(Authentication auth, @PathVariable("id") Integer id) {
        return ApiResponse.success(SuccessCode.BORROW_FINE_GET_SUCCESS,
                service.detail(auth.getPrincipal(), id));
    }
}
