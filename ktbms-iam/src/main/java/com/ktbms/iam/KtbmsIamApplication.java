package com.ktbms.iam;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * KTBMS Identity & Account Management Module
 * Implements UC-AUTH-01..07 per KTBMS-IAM-IMP-001
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class KtbmsIamApplication {

    public static void main(String[] args) {
        SpringApplication.run(KtbmsIamApplication.class, args);
    }
}
