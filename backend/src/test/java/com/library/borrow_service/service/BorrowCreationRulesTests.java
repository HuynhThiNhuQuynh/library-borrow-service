/* FILE: BorrowCreationRulesTests.java - Test thuần, không DB hoặc service thật. */
package com.library.borrow_service.service;

import com.library.borrow_service.dto.request.*;
import com.library.borrow_service.enums.ErrorCode;
import com.library.borrow_service.exception.BusinessException;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class BorrowCreationRulesTests {
    private final BorrowItemRequest a = new BorrowItemRequest(1, 2);
    private final BorrowItemRequest b = new BorrowItemRequest(2, 1);

    @Test void sameItemsInDifferentOrderHaveSameFingerprint() {
        var x = new CreateBorrowRequest(null, null, "note", List.of(a,b));
        var y = new CreateBorrowRequest(null, null, "note", List.of(b,a));
        assertEquals(BorrowCreationRules.fingerprint(x, BorrowCreationRules.validate(3,x)),
                BorrowCreationRules.fingerprint(y, BorrowCreationRules.validate(3,y)));
    }
    @Test void payloadChangeChangesFingerprint() {
        var x = new CreateBorrowRequest(null, null, "note", List.of(a));
        var y = new CreateBorrowRequest(null, 14, "note", List.of(a));
        assertNotEquals(BorrowCreationRules.fingerprint(x, BorrowCreationRules.validate(3,x)),
                BorrowCreationRules.fingerprint(y, BorrowCreationRules.validate(3,y)));
    }
    @Test void rejectsDuplicateBooks() {
        var x = new CreateBorrowRequest(null, null, null, List.of(a,a));
        assertEquals(ErrorCode.INVALID_REQUEST, assertThrows(BusinessException.class,
                () -> BorrowCreationRules.validate(3,x)).getErrorCode());
    }
    @Test void rejectsSpoofedUser() {
        var x = new CreateBorrowRequest(4, null, null, List.of(a));
        assertEquals(ErrorCode.FORBIDDEN, assertThrows(BusinessException.class,
                () -> BorrowCreationRules.validate(3,x)).getErrorCode());
    }
    @Test void quotaCountsCopiesNotTickets() {
        BorrowCreationRules.checkLimit(2, List.of(a,b),5);
        assertEquals(ErrorCode.BORROW_LIMIT_EXCEEDED, assertThrows(BusinessException.class,
                () -> BorrowCreationRules.checkLimit(2,List.of(a,b),4)).getErrorCode());
    }
    @Test void missingDaysUsesPolicyMaximum() {
        assertEquals(14,BorrowCreationRules.days(null,14));
        assertEquals(ErrorCode.BORROW_DAYS_EXCEEDED, assertThrows(BusinessException.class,
                () -> BorrowCreationRules.days(15,14)).getErrorCode());
    }
    @Test void discountUsesIntegerVnd() {
        assertEquals("150000",BorrowCreationRules.walletAmount(BorrowCreationRules.lockedDeposit(
                new BigDecimal("300000"),new BigDecimal("50"))));
        assertEquals("51",BorrowCreationRules.walletAmount(BorrowCreationRules.lockedDeposit(
                new BigDecimal("101"),new BigDecimal("50"))));
        assertEquals("0",BorrowCreationRules.walletAmount(BorrowCreationRules.lockedDeposit(
                new BigDecimal("1000"),new BigDecimal("100"))));
    }
    @Test void keyValidation() {
        assertEquals("try-1",BorrowCreationRules.key("try-1"));
        assertNotEquals(BorrowCreationRules.key(null),BorrowCreationRules.key(null));
        assertThrows(BusinessException.class, () -> BorrowCreationRules.key(" "));
        assertThrows(BusinessException.class, () -> BorrowCreationRules.key("a".repeat(101)));
    }
}
