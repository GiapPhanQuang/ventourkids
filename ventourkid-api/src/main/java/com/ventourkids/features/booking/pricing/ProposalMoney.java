package com.ventourkids.features.booking.pricing;

import java.math.BigDecimal;

/**
 * Expected contract money: HS × đơn giá HS + GV × đơn giá GV + PH × đơn giá PH.
 * Đơn giá GV/PH = 0 nghĩa là miễn phí (FOC).
 */
public final class ProposalMoney {

    private ProposalMoney() {
    }

    public static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    public static BigDecimal line(int count, BigDecimal unitPrice) {
        return nz(unitPrice).multiply(BigDecimal.valueOf(count));
    }

    public static BigDecimal expectedTotal(
            int numberOfStudents, BigDecimal pricePerStudent,
            int numberOfTeachers, BigDecimal pricePerTeacher,
            int numberOfParents, BigDecimal pricePerParent) {
        return line(numberOfStudents, pricePerStudent)
                .add(line(numberOfTeachers, pricePerTeacher))
                .add(line(numberOfParents, pricePerParent));
    }
}
