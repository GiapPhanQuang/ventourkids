package com.ventourkids.features.tracking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "ventourkids.tracking.broker-provisioning")
public class BrokerProvisioningProperties {
    private boolean enabled;
    private String brokerUrl = "ssl://localhost:8883";
    private String publicBrokerUrl = "ssl://localhost:8883";
    private String adminUsername;
    private String adminPassword;
    private String clientId = "ventourkids-provisioner";
    private String trustStore;
    private String trustStorePassword;
    private String trustStoreType = "PKCS12";
    private Duration timeout = Duration.ofSeconds(10);
    private Duration retryDelay = Duration.ofSeconds(5);

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean value) { enabled = value; }
    public String getBrokerUrl() { return brokerUrl; }
    public void setBrokerUrl(String value) { brokerUrl = value; }
    public String getPublicBrokerUrl() { return publicBrokerUrl; }
    public void setPublicBrokerUrl(String value) { publicBrokerUrl = value; }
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
    public Duration getRetryDelay() { return retryDelay; }
    public void setRetryDelay(Duration value) { retryDelay = value; }
}
