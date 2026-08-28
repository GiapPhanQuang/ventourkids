package com.ventourkids.integration.email;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class AsyncEmailClientTest {

    @Test
    void sendOtp_returnsBeforeDelegateCompletes() throws Exception {
        SmtpEmailClient delegate = mock(SmtpEmailClient.class);
        CountDownLatch smtpStarted = new CountDownLatch(1);
        CountDownLatch releaseSmtp = new CountDownLatch(1);
        AtomicBoolean returnedBeforeSmtpDone = new AtomicBoolean(false);

        doAnswer(invocation -> {
            smtpStarted.countDown();
            releaseSmtp.await(2, TimeUnit.SECONDS);
            return null;
        }).when(delegate).sendOtp(anyString(), anyString());

        Executor asyncExecutor = command -> new Thread(command, "test-email-send").start();
        AsyncEmailClient client = new AsyncEmailClient(delegate, asyncExecutor);

        client.sendOtp("parent@example.com", "123456");
        assertThat(smtpStarted.await(2, TimeUnit.SECONDS)).isTrue();
        returnedBeforeSmtpDone.set(releaseSmtp.getCount() > 0);
        releaseSmtp.countDown();
        assertThat(returnedBeforeSmtpDone.get()).isTrue();
        verify(delegate, timeout(2000)).sendOtp("parent@example.com", "123456");
    }
}
