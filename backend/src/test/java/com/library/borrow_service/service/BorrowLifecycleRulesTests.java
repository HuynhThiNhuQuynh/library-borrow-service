/* FILE: BorrowLifecycleRulesTests.java - Kiểm thử tính phạt và điều kiện trả. */
package com.library.borrow_service.service;

import com.library.borrow_service.client.book.BookStockContracts.StockItem;
import com.library.borrow_service.dto.request.ReturnItemConditionRequest;
import com.library.borrow_service.enums.ReturnCondition;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BorrowLifecycleRulesTests {
    private static final Instant DUE=Instant.parse("2026-12-20T00:00:00Z");
    private static BigDecimal money(String s){return new BigDecimal(s);}
    @Test void beforeAndAtDueNoFine() {
        assertEquals(0,BorrowLifecycleRules.overdueDays(DUE,DUE));
        assertEquals(0,BorrowLifecycleRules.overdueDays(DUE,DUE.minusSeconds(1)));
    }
    @Test void overdueRoundsUpPer24Hours() {
        assertEquals(1,BorrowLifecycleRules.overdueDays(DUE,DUE.plusNanos(1)));
        assertEquals(1,BorrowLifecycleRules.overdueDays(DUE,DUE.plusSeconds(86400)));
        assertEquals(2,BorrowLifecycleRules.overdueDays(DUE,DUE.plusSeconds(86401)));
    }
    @Test void partialDepositDeduction() {
        var result=BorrowLifecycleRules.settle(DUE,DUE.plusSeconds(60),money("10000"),money("150000"));
        assertEquals(0,money("10000").compareTo(result.fineAmount()));
        assertEquals(0,money("10000").compareTo(result.collected()));
        assertEquals(0,money("140000").compareTo(result.refunded()));
        assertEquals(0,result.outstanding().signum());
    }
    @Test void fineAboveDepositLeavesOutstanding() {
        var result=BorrowLifecycleRules.settle(DUE,DUE.plusSeconds(86401),money("10000"),money("5000"));
        assertEquals(0,money("20000").compareTo(result.fineAmount()));
        assertEquals(0,money("5000").compareTo(result.collected()));
        assertEquals(0,money("15000").compareTo(result.outstanding()));
        assertEquals(0,result.refunded().signum());
    }
    @Test void exemptDepositStillRecordsFine() {
        var result=BorrowLifecycleRules.settle(DUE,DUE.plusSeconds(1),money("10000"),BigDecimal.ZERO);
        assertEquals(0,result.collected().signum());
        assertEquals(0,money("10000").compareTo(result.outstanding()));
    }
    @Test void rateRoundsTotalToWholeVnd() {
        var result=BorrowLifecycleRules.settle(DUE,DUE.plusSeconds(1),money("1000.50"),money("2000"));
        assertEquals(0,money("1001").compareTo(result.fineAmount()));
    }
    @Test void damagedAndLostRejectedBeforeStock() {
        for(var condition:List.of(ReturnCondition.DAMAGED,ReturnCondition.LOST)) {
            var item = new ReturnItemConditionRequest(7,condition,money("1000"));
            assertEquals(ErrorCode.INVALID_REQUEST,assertThrows(BusinessException.class,
                    ()->BorrowLifecycleRules.conditions(List.of(item))).getErrorCode());
        }
    }
    @Test void goodCannotHaveDamageFeeOrDuplicate() {
        var good=new ReturnItemConditionRequest(7,ReturnCondition.GOOD,BigDecimal.ZERO);
        assertThrows(BusinessException.class,()->BorrowLifecycleRules.conditions(List.of(good,good)));
        assertThrows(BusinessException.class,()->BorrowLifecycleRules.conditions(List.of(
                new ReturnItemConditionRequest(7,ReturnCondition.GOOD,BigDecimal.ONE))));
    }
    @Test void returnMustIncludeEveryBook() {
        var conditions=BorrowLifecycleRules.conditions(List.of(
                new ReturnItemConditionRequest(7,ReturnCondition.GOOD,BigDecimal.ZERO)));
        assertThrows(BusinessException.class,()->BorrowLifecycleRules.checkAllItems(
                List.of(new StockItem(7,2),new StockItem(8,1)),conditions));
    }
}
