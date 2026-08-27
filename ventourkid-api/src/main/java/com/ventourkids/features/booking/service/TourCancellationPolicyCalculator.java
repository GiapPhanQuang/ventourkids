package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import com.ventourkids.features.booking.entity.TourCancellationPolicyBand;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure calculator for late-tour cancellation refund suggestions.
 * Does not touch persistence or payment rails.
 */
public final class TourCancellationPolicyCalculator {

    private TourCancellationPolicyCalculator() {
    }

    public record Quote(
            TourCancellationPolicyBand band,
            String description,
            BigDecimal suggestedRefund,
            BigDecimal retainedAmount) {
    }

    public static TourCancellationPolicyBand resolveBand(TourCancellationGrounds grounds, int daysUntilTour) {
        if (grounds == TourCancellationGrounds.OPERATOR_FAULT
                || grounds == TourCancellationGrounds.FORCE_MAJEURE) {
            return TourCancellationPolicyBand.FULL_REFUND;
        }
        if (daysUntilTour >= 14) {
            return TourCancellationPolicyBand.GTE14;
        }
        if (daysUntilTour >= 7) {
            return TourCancellationPolicyBand.D7_13;
        }
        if (daysUntilTour >= 3) {
            return TourCancellationPolicyBand.D3_6;
        }
        return TourCancellationPolicyBand.LT3;
    }

    public static Quote quote(
            TourCancellationGrounds grounds,
            int daysUntilTour,
            BigDecimal deposit,
            BigDecimal paid,
            BigDecimal fixedFee,
            BigDecimal nonRefundableCost) {
        BigDecimal safeDeposit = nz(deposit);
        BigDecimal safePaid = nz(paid);
        BigDecimal safeFixed = nz(fixedFee);
        BigDecimal safeNonRefundable = nz(nonRefundableCost);

        TourCancellationPolicyBand band = resolveBand(grounds, daysUntilTour);

        if (band == TourCancellationPolicyBand.FULL_REFUND) {
            BigDecimal refund = safePaid.subtract(safeNonRefundable).max(BigDecimal.ZERO);
            return new Quote(band, "Hoàn số đã thu trừ chi phí bắt buộc không hoàn",
                    money(refund), money(safePaid.subtract(refund)));
        }

        return switch (band) {
            case GTE14 -> {
                BigDecimal refund = safePaid.subtract(safeFixed).max(BigDecimal.ZERO);
                yield new Quote(band, "Hoàn 100% đã thu trừ phí cố định",
                        money(refund), money(safePaid.subtract(refund)));
            }
            case D7_13 -> {
                BigDecimal keep = safeDeposit.multiply(new BigDecimal("0.5")).setScale(2, RoundingMode.HALF_UP);
                BigDecimal refund = safePaid.subtract(keep).max(BigDecimal.ZERO);
                yield new Quote(band, "Giữ 50% cọc", money(refund), money(safePaid.subtract(refund)));
            }
            case D3_6 -> {
                BigDecimal refund = safePaid.subtract(safeDeposit).max(BigDecimal.ZERO);
                yield new Quote(band, "Giữ 100% cọc", money(refund), money(safePaid.subtract(refund)));
            }
            case LT3 -> new Quote(band, "Không hoàn", BigDecimal.ZERO.setScale(2), money(safePaid));
            default -> new Quote(band, "Không hoàn", BigDecimal.ZERO.setScale(2), money(safePaid));
        };
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal money(BigDecimal value) {
        return nz(value).setScale(2, RoundingMode.HALF_UP);
    }
}
