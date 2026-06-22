package com.ventourkids;

import com.ventourkids.features.identity.config.AuthProperties;
import com.ventourkids.integration.email.EmailProperties;
import com.ventourkids.integration.sms.SmsProperties;
import com.ventourkids.security.jwt.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties({
        AuthProperties.class,
        EmailProperties.class,
        JwtProperties.class,
        SmsProperties.class
})
public class VentourKidsApplication {

	public static void main(String[] args) {
		SpringApplication.run(VentourKidsApplication.class, args);
	}

}
