package com.ventourkids.integration.email;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
public class EmailAsyncConfig {

    @Bean(name = "emailSendExecutor")
    public Executor emailSendExecutor(EmailProperties emailProperties) {
        EmailProperties.Async async = emailProperties.async();
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(async.resolvedCorePoolSize());
        executor.setMaxPoolSize(async.resolvedMaxPoolSize());
        executor.setQueueCapacity(async.resolvedQueueCapacity());
        executor.setThreadNamePrefix("email-send-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}
