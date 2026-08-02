package com.ventourkids.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Bật @Scheduled cho mọi môi trường TRỪ profile "test".
 *
 * <p>Trong integration test (@ActiveProfiles("test")), các job nền (GPS signal refresh,
 * ES outbox relay, broker provisioning, invitation expiry, incident auto-escalate...) KHÔNG
 * được đăng ký → test tất định, không nhiễu log, không tác dụng phụ ra external.
 * Prod/dev vẫn chạy scheduling bình thường.
 */
@Configuration
@EnableScheduling
@Profile("!test")
public class SchedulingConfig {
}
