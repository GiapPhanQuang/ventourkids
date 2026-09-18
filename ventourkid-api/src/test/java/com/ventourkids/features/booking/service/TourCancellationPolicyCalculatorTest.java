package com.ventourkids.features.booking.service;

import com.ventourkids.features.booking.entity.TourCancellationGrounds;
import com.ventourkids.features.booking.entity.TourCancellationPolicyBand;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class TourCancellationPolicyCalculatorTest {

    private static final BigDecimal DEPOSIT = new BigDecimal("10000000.00");
    private static final BigDecimal PAID = new BigDecimal("10000000.00");

    @Test
    void school_gte14_refundsPaidMinusFixedFee() {
        var quote = TourCancellationPolicyCalculator.quote(
                TourCancellationGrounds.SCHOOL, 14, DEPOSIT, PAID,
                new BigDecimal("500000"), BigDecimal.ZERO);
        assertThat(quote.band()).isEqualTo(TourCancellationPolicyBand.GTE14);
        assertThat(quote.suggestedRefund()).isEqualByComparingTo("9500000.00");
    }

    @Test
    void school_d7_13_keepsHalfDeposit() {
        var quote = TourCancellationPolicyCalculator.quote(
                TourCancellationGrounds.SCHOOL, 10, DEPOSIT, PAID, BigDecimal.ZERO, BigDecimal.ZERO);
        assertThat(quote.band()).isEqualTo(TourCancellationPolicyBand.D7_13);
        assertThat(quote.suggestedRefund()).isEqualByComparingTo("5000000.00");
    }

    @Test
    void school_d3_6_keepsFullDeposit() {
        var quote = TourCancellationPolicyCalculator.quote(
                TourCancellationGrounds.SCHOOL, 5, DEPOSIT, PAID, BigDecimal.ZERO, BigDecimal.ZERO);
        assertThat(quote.band()).isEqualTo(TourCancellationPolicyBand.D3_6);
        assertThat(quote.suggestedRefund()).isEqualByComparingTo("0.00");
    }

    @Test
    void school_lt3_noRefund() {
        var quote = TourCancellationPolicyCalculator.quote(
                TourCancellationGrounds.SCHOOL, 2, DEPOSIT, PAID, BigDecimal.ZERO, BigDecimal.ZERO);
        assertThat(quote.band()).isEqualTo(TourCancellationPolicyBand.LT3);
        assertThat(quote.suggestedRefund()).isEqualByComparingTo("0.00");
    }

    @Test
    void forceMajeure_refundsPaidMinusNonRefundable() {
        var quote = TourCancellationPolicyCalculator.quote(
                TourCancellationGrounds.FORCE_MAJEURE, 2, DEPOSIT, PAID,
                BigDecimal.ZERO, new BigDecimal("1000000"));
        assertThat(quote.band()).isEqualTo(TourCancellationPolicyBand.FULL_REFUND);
        assertThat(quote.suggestedRefund()).isEqualByComparingTo("9000000.00");
    }

    @Test
    void operatorFault_ignoresDayBand() {
        var quote = TourCancellationPolicyCalculator.quote(
                TourCancellationGrounds.OPERATOR_FAULT, 1, DEPOSIT, PAID, BigDecimal.ZERO, BigDecimal.ZERO);
        assertThat(quote.band()).isEqualTo(TourCancellationPolicyBand.FULL_REFUND);
        assertThat(quote.suggestedRefund()).isEqualByComparingTo(PAID);
    }
}
