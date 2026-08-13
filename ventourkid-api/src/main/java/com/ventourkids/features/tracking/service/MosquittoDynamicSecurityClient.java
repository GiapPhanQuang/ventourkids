package com.ventourkids.features.tracking.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ventourkids.features.tracking.config.BrokerProvisioningProperties;
import com.ventourkids.features.tracking.mqtt.MqttSslSupport;
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken;
import org.eclipse.paho.client.mqttv3.MqttCallback;
import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class MosquittoDynamicSecurityClient {
    private static final String CONTROL_TOPIC = "$CONTROL/dynamic-security/v1";
    private static final String RESPONSE_TOPIC = CONTROL_TOPIC + "/response";
    private static final String DEVICE_ROLE_PREFIX = "ventourkids-gps-telemetry-";

    private final BrokerProvisioningProperties properties;
    private final ObjectMapper objectMapper;
    private final Object dynsecLock = new Object();

    public MosquittoDynamicSecurityClient(
            BrokerProvisioningProperties properties,
            ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    /** Compatibility wrapper used by DeviceRegistryService. */
    public boolean provisionClient(String username, String password) {
        if (!isEnabled()) {
            return false;
        }
        provision(username, password, username);
        return true;
    }

    public boolean revokeClient(String username) {
        if (!isEnabled()) {
            return false;
        }
        disable(username);
        return true;
    }

    public void provision(String username, String password, String clientId) {
        requireConfigured();
        synchronized (dynsecLock) {
            String deviceRole = ensureDeviceRole(username);
            JsonNode create = execute(List.of(command(
                    "createClient",
                    "username", username,
                    "password", password,
                    "clientid", clientId,
                    "textname", "VentourKids GPS " + username)));
            if (hasError(create, "already exists")) {
                assertSuccessful(execute(List.of(
                        command("setClientPassword", "username", username, "password", password),
                        command("setClientId", "username", username, "clientid", clientId),
                        command("enableClient", "username", username))), false);
            } else {
                assertSuccessful(create, false);
            }
            ensureClientHasDeviceRole(username, deviceRole);
        }
    }

    public void disable(String username) {
        requireConfigured();
        synchronized (dynsecLock) {
            JsonNode response = execute(List.of(command("disableClient", "username", username)));
            if (!hasError(response, "not found")) {
                assertSuccessful(response, false);
            }
        }
    }

    /**
     * Dynamic Security on the deployed Mosquitto 2.0.x does not reliably expand %u
     * for publish ACLs. Use a role scoped to the broker username instead, so the ACL
     * remains least-privilege and the device can publish only its own telemetry topic.
     */
    private String ensureDeviceRole(String username) {
        String roleName = DEVICE_ROLE_PREFIX + username;
        executeAllowingAlreadyExists(List.of(
                command("createRole", "rolename", roleName),
                command("addRoleACL", "rolename", roleName,
                        "acltype", "publishClientSend",
                        "topic", "ventourkids/v1/devices/" + username + "/telemetry",
                        "allow", true, "priority", 10),
                command("addRoleACL", "rolename", roleName,
                        "acltype", "publishClientSend",
                        "topic", "ventourkids/tracking/devices/" + username + "/telemetry",
                        "allow", true, "priority", 9)));
        return roleName;
    }

    private void ensureClientHasDeviceRole(String username, String roleName) {
        if (clientHasRole(username, roleName)) {
            return;
        }
        JsonNode response = execute(List.of(command(
                "addClientRole",
                "username", username,
                "rolename", roleName,
                "priority", 10)));
        // Mosquitto returns "Internal error" when the role is already attached.
        if (hasCommandError(response, "addClientRole", "internal error")
                || hasError(response, "already exists")) {
            if (clientHasRole(username, roleName)) {
                return;
            }
        }
        assertSuccessful(response, true);
        if (!clientHasRole(username, roleName)) {
            throw new IllegalStateException(
                    "Mosquitto client " + username + " is missing role " + roleName + " after addClientRole");
        }
    }

    private boolean clientHasRole(String username, String roleName) {
        JsonNode response = execute(List.of(command("getClient", "username", username)));
        if (hasError(response, "not found")) {
            return false;
        }
        assertSuccessful(response, false);
        JsonNode roles = response.path("responses").path(0).path("data").path("client").path("roles");
        if (!roles.isArray()) {
            return false;
        }
        for (JsonNode role : roles) {
            if (roleName.equalsIgnoreCase(role.path("rolename").asText(""))) {
                return true;
            }
        }
        return false;
    }

    private JsonNode execute(List<Map<String, Object>> commands) {
        MqttClient client = null;
        try {
            String correlationPrefix = UUID.randomUUID().toString();
            List<Map<String, Object>> correlated = new ArrayList<>();
            for (int index = 0; index < commands.size(); index++) {
                Map<String, Object> command = new LinkedHashMap<>(commands.get(index));
                command.put("correlationData", correlationPrefix + ":" + index);
                correlated.add(command);
            }
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<String> response = new AtomicReference<>();
            client = new MqttClient(properties.getBrokerUrl(),
                    properties.getClientId() + "-" + UUID.randomUUID(), new MemoryPersistence());
            client.setCallback(new MqttCallback() {
                @Override public void connectionLost(Throwable cause) { }
                @Override public void deliveryComplete(IMqttDeliveryToken token) { }
                @Override public void messageArrived(String topic, MqttMessage message) {
                    String candidate = new String(message.getPayload(), StandardCharsets.UTF_8);
                    if (matchesCorrelation(candidate, correlationPrefix)) {
                        response.set(candidate);
                        latch.countDown();
                    }
                }
            });
            client.connect(options());
            client.subscribe(RESPONSE_TOPIC, 1);
            byte[] payload = objectMapper.writeValueAsBytes(Map.of("commands", correlated));
            MqttMessage message = new MqttMessage(payload);
            message.setQos(1);
            client.publish(CONTROL_TOPIC, message);
            if (!latch.await(properties.getTimeout().toMillis(), TimeUnit.MILLISECONDS)) {
                throw new IllegalStateException("Timed out waiting for Mosquitto dynamic-security response");
            }
            return objectMapper.readTree(response.get());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Mosquitto provisioning was interrupted", exception);
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            String detail = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
            throw new IllegalStateException("Mosquitto dynamic-security command failed: " + detail, exception);
        } finally {
            disconnect(client);
        }
    }

    private boolean matchesCorrelation(String response, String correlationPrefix) {
        try {
            JsonNode responses = objectMapper.readTree(response).path("responses");
            if (!responses.isArray()) {
                return false;
            }
            for (JsonNode item : responses) {
                if (item.path("correlationData").asText("").startsWith(correlationPrefix + ":")) {
                    return true;
                }
            }
            return false;
        } catch (Exception exception) {
            return false;
        }
    }

    private MqttConnectOptions options() {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setUserName(properties.getAdminUsername());
        options.setPassword(properties.getAdminPassword().toCharArray());
        options.setAutomaticReconnect(false);
        options.setCleanSession(true);
        options.setConnectionTimeout((int) Math.max(1, properties.getTimeout().toSeconds()));
        options.setKeepAliveInterval(30);
        if (properties.getTrustStore() != null && !properties.getTrustStore().isBlank()) {
            options.setSocketFactory(MqttSslSupport.socketFactory(
                    properties.getTrustStore(),
                    properties.getTrustStorePassword(),
                    properties.getTrustStoreType()));
            options.setHttpsHostnameVerificationEnabled(true);
        }
        return options;
    }

    private void executeAllowingAlreadyExists(List<Map<String, Object>> commands) {
        assertSuccessful(execute(commands), true);
    }

    private void assertSuccessful(JsonNode response, boolean allowAlreadyExists) {
        JsonNode responses = response == null ? null : response.get("responses");
        if (responses == null || !responses.isArray()) {
            throw new IllegalStateException("Mosquitto returned an invalid dynamic-security response");
        }
        for (JsonNode item : responses) {
            String error = item.path("error").asText("");
            if (!error.isBlank() && !(allowAlreadyExists
                    && error.toLowerCase(Locale.ROOT).contains("already exists"))) {
                throw new IllegalStateException("Mosquitto rejected command "
                        + item.path("command").asText("unknown") + ": " + error);
            }
        }
    }

    private boolean hasError(JsonNode response, String fragment) {
        JsonNode responses = response == null ? null : response.get("responses");
        if (responses == null || !responses.isArray()) {
            return false;
        }
        for (JsonNode item : responses) {
            if (item.path("error").asText("").toLowerCase(Locale.ROOT)
                    .contains(fragment.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasCommandError(JsonNode response, String command, String fragment) {
        JsonNode responses = response == null ? null : response.get("responses");
        if (responses == null || !responses.isArray()) {
            return false;
        }
        for (JsonNode item : responses) {
            if (!command.equalsIgnoreCase(item.path("command").asText(""))) {
                continue;
            }
            if (item.path("error").asText("").toLowerCase(Locale.ROOT)
                    .contains(fragment.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    private static Map<String, Object> command(String name, Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException(
                    "Dynsec command '" + name + "' requires an even number of key/value args, got "
                            + keyValues.length);
        }
        Map<String, Object> command = new LinkedHashMap<>();
        command.put("command", name);
        for (int index = 0; index < keyValues.length; index += 2) {
            command.put(String.valueOf(keyValues[index]), keyValues[index + 1]);
        }
        return command;
    }

    private void requireConfigured() {
        if (!properties.isEnabled()) {
            throw new IllegalStateException("Broker provisioning is disabled");
        }
        if (properties.getAdminUsername() == null || properties.getAdminUsername().isBlank()
                || properties.getAdminPassword() == null || properties.getAdminPassword().isBlank()) {
            throw new IllegalStateException("MQTT dynamic-security service credentials are not configured");
        }
        if (!properties.getBrokerUrl().startsWith("ssl://")
                && !properties.getBrokerUrl().startsWith("wss://")) {
            throw new IllegalStateException("MQTT dynamic-security broker URL must use TLS");
        }
    }

    private void disconnect(MqttClient client) {
        if (client == null) {
            return;
        }
        try {
            if (client.isConnected()) {
                client.disconnectForcibly(1_000L, 1_000L);
            }
            client.close();
        } catch (MqttException ignored) {
            // best-effort cleanup
        }
    }
}
