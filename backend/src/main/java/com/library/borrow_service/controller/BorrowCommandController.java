/* FILE: BorrowCommandController.java - API ghi nghiệp vụ tạo, duyệt, từ chối, trả phiếu. */
package com.library.borrow_service.controller;

import com.library.borrow_service.dto.request.*;
import com.library.borrow_service.dto.response.*;
import com.library.borrow_service.enums.SuccessCode;
import com.library.borrow_service.security.AuthenticatedUser;
import com.library.borrow_service.service.BorrowCreationRules;
import com.library.borrow_service.service.BorrowCreationService;
import com.library.borrow_service.service.BorrowLifecycleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/borrows")
public class BorrowCommandController {
    private final BorrowCreationService creation;
    private final BorrowLifecycleService lifecycle;
    public BorrowCommandController(BorrowCreationService creation, BorrowLifecycleService lifecycle) {
        this.creation = creation;
        this.lifecycle = lifecycle;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CreateBorrowResponse>> create(
            @AuthenticationPrincipal AuthenticatedUser actor,
            @RequestHeader(value = "Idempotency-Key", required = false) String providedKey,
            @Valid @RequestBody CreateBorrowRequest request) {
        String key = BorrowCreationRules.key(providedKey);
        CreateBorrowResponse response = creation.create(actor, request, key);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Idempotency-Key", key)
                .body(ApiResponse.success(SuccessCode.BORROW_CREATE_SUCCESS, response));
    }

    @PutMapping("/{id}/approve")
    public ApiResponse<ApproveBorrowResponse> approve(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable("id") Integer id, @Valid @RequestBody(required = false) ApproveBorrowRequest request) {
        return ApiResponse.success(SuccessCode.BORROW_APPROVE_SUCCESS,lifecycle.approve(actor,id,request));
    }

    @PutMapping("/{id}/reject")
    public ApiResponse<RejectBorrowResponse> reject(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable("id") Integer id, @Valid @RequestBody RejectBorrowRequest request) {
        return ApiResponse.success(SuccessCode.BORROW_REJECT_SUCCESS,lifecycle.reject(actor,id,request));
    }

    @PutMapping("/{id}/return")
    public ApiResponse<ReturnBorrowResponse> returnBorrow(@AuthenticationPrincipal AuthenticatedUser actor,
            @PathVariable("id") Integer id, @Valid @RequestBody ReturnBorrowRequest request) {
        return ApiResponse.success(SuccessCode.BORROW_RETURN_SUCCESS,lifecycle.returnBorrow(actor,id,request));
    }
}
