package com.ventourkids.config;

import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Gives infrastructure classes created outside normal Spring injection a safe
 * way to read Spring Environment properties, including values loaded from .env.
 */
@Component
public class SpringEnvironmentHolder implements EnvironmentAware {
    private static volatile Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        SpringEnvironmentHolder.environment = environment;
    }

    public static String getProperty(String key) {
        Environment current = environment;
        return current == null ? null : current.getProperty(key);
    }
}
