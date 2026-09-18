package com.ventourkids.integration.email;

import org.springframework.stereotype.Component;

/**
 * Serializes SMTP sends with a minimum gap — reduces Gmail {@code 454 Too many login attempts}
 * when many consent/OTP mails are queued at once.
 */
@Component
public class SmtpSendThrottle {

    private final long minIntervalMs;
    private final Object lock = new Object();
    private long lastSentAtNanos;

    public SmtpSendThrottle(EmailProperties emailProperties) {
        this.minIntervalMs = emailProperties.smtp().resolvedMinSendIntervalMs();
    }

    /** Blocks until this thread may open the next SMTP send. */
    public void awaitTurn() {
        if (minIntervalMs <= 0) {
            return;
        }
        synchronized (lock) {
            long now = System.nanoTime();
            if (lastSentAtNanos > 0) {
                long elapsedMs = (now - lastSentAtNanos) / 1_000_000L;
                long waitMs = minIntervalMs - elapsedMs;
                if (waitMs > 0) {
                    sleep(waitMs);
                }
            }
            lastSentAtNanos = System.nanoTime();
        }
    }

    private static void sleep(long waitMs) {
        try {
            Thread.sleep(waitMs);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
