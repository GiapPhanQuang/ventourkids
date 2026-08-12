package com.ventourkids;

import com.ventourkids.features.aiassistant.config.AiProperties;
import com.ventourkids.features.booking.config.ContractOcrProperties;
import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.integration.email.EmailProperties;
import com.ventourkids.integration.map4d.Map4dProperties;
import com.ventourkids.integration.openai.OpenAiProperties;
import com.ventourkids.integration.sms.SmsProperties;
import com.ventourkids.security.jwt.JwtProperties;
import com.ventourkids.features.parent.config.ParentInvitationProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableScheduling
@EnableAsync
@EnableConfigurationProperties({
                AiProperties.class,
                ContractOcrProperties.class,
                AuthProperties.class,
                EmailProperties.class,
                OpenAiProperties.class,
                JwtProperties.class,
                SmsProperties.class,
                Map4dProperties.class,
                ParentInvitationProperties.class,
                com.ventourkids.features.tracking.config.BrokerProvisioningProperties.class,
                com.ventourkids.features.tracking.config.GeofenceCheckpointProperties.class,
                com.ventourkids.features.tracking.config.UnwiredLabsProperties.class,
                com.ventourkids.features.tracking.mqtt.MqttConfig.class
})
public class VentourKidsApplication {

        public static void main(String[] args) {
                SpringApplication.run(VentourKidsApplication.class, args);
        }

}
