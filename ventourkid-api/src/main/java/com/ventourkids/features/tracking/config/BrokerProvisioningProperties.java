package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@ConfigurationProperties(prefix = "ventourkids.tracking.broker-provisioning")
public class BrokerProvisioningProperties {
    private boolean enabled;
    private String brokerUrl = "ssl://localhost:8883";
    private String adminUsername;
    private String adminPassword;
    private String clientId = "ventourkids-provisioner";
    private String trustStore;
    private String trustStorePassword;
    private String trustStoreType = "PKCS12";
    private Duration timeout = Duration.ofSeconds(10);

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean value) { enabled = value; }
    public String getBrokerUrl() { return brokerUrl; }
    public void setBrokerUrl(String value) { brokerUrl = value; }
    public String getAdminUsername() { return adminUsername; }
    public void setAdminUsername(String value) { adminUsername = value; }
    public String getAdminPassword() { return adminPassword; }
    public void setAdminPassword(String value) { adminPassword = value; }
    public String getClientId() { return clientId; }
    public void setClientId(String value) { clientId = value; }
    public String getTrustStore() { return trustStore; }
    public void setTrustStore(String value) { trustStore = value; }
    public String getTrustStorePassword() { return trustStorePassword; }
    public void setTrustStorePassword(String value) { trustStorePassword = value; }
    public String getTrustStoreType() { return trustStoreType; }
    public void setTrustStoreType(String value) { trustStoreType = value; }
    public Duration getTimeout() { return timeout; }
    public void setTimeout(Duration value) { timeout = value; }
}
