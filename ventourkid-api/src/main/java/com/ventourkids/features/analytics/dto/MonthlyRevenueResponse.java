package com.ventourkids.features.analytics.dto;

import java.math.BigDecimal;
import java.util.List;

public record MonthlyRevenueResponse(
        int year,
        String currency,
        List<MonthlyRevenuePoint> months) {

    public record MonthlyRevenuePoint(
            int month,
            BigDecimal revenue,
            long contractCount) {
    }
}
