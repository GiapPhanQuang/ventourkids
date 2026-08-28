package com.ventourkids.integration.email;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

class SmtpSendThrottleTest {

    @Test
    void awaitTurn_enforcesMinimumGap() {
        SmtpSendThrottle throttle = new SmtpSendThrottle(
                new EmailProperties(null, new EmailProperties.Smtp(50, 0, 0), null));
        long started = System.currentTimeMillis();
        throttle.awaitTurn();
        throttle.awaitTurn();
        long elapsed = System.currentTimeMillis() - started;
        assertThatCode(() -> {}).doesNotThrowAnyException();
        org.assertj.core.api.Assertions.assertThat(elapsed).isGreaterThanOrEqualTo(45L);
    }

    @Test
    void awaitTurn_skipsWhenIntervalZero() {
        SmtpSendThrottle throttle = new SmtpSendThrottle(
                new EmailProperties(null, new EmailProperties.Smtp(0, 0, 0), null));
        long started = System.currentTimeMillis();
        throttle.awaitTurn();
        throttle.awaitTurn();
        long elapsed = System.currentTimeMillis() - started;
        org.assertj.core.api.Assertions.assertThat(elapsed).isLessThan(40L);
    }
}
