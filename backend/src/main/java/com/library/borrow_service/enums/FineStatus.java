/* FILE: FineStatus.java - Trạng thái thu tiền phạt, suy ra từ số đã thu; không lưu thêm cột DB. */
package com.library.borrow_service.enums;

import java.math.BigDecimal;

public enum FineStatus {
    NONE, UNPAID, PARTIAL, PAID;

    public static FineStatus from(BigDecimal fine, BigDecimal collected) {
        if (fine.signum() == 0) return NONE;
        if (collected.signum() == 0) return UNPAID;
        return collected.compareTo(fine) >= 0 ? PAID : PARTIAL;
    }
}
