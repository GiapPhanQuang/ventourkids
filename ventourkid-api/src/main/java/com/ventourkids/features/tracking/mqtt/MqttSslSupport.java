package com.ventourkids.features.tracking.mqtt;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Locale;

/**
 * Builds TLS socket factories for MQTT clients from a PKCS12/JKS trust store or a PEM/DER CA file.
 * Prefer {@link org.eclipse.paho.client.mqttv3.MqttConnectOptions#setSocketFactory}
 * over IBM {@code com.ibm.ssl.*} properties for reliable OpenJDK behavior.
 */
public final class MqttSslSupport {
    private MqttSslSupport() {
    }

    public static SSLSocketFactory socketFactory(
            String trustStorePath,
            String trustStorePassword,
            String trustStoreType) {
        if (trustStorePath == null || trustStorePath.isBlank()) {
            throw new IllegalArgumentException("MQTT trust store path is required for TLS");
        }
        try {
            KeyStore trustStore = loadTrustMaterial(Path.of(trustStorePath), trustStorePassword, trustStoreType);
            if (trustStore.size() == 0) {
                throw new IllegalStateException(
                        "MQTT trust store is empty (0 entries): " + trustStorePath
                                + " — regenerate with keytool -importcert from ca.crt");
            }
            TrustManagerFactory trustManagers = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            trustManagers.init(trustStore);
            SSLContext context = SSLContext.getInstance("TLSv1.2");
            context.init(null, trustManagers.getTrustManagers(), null);
            return context.getSocketFactory();
        } catch (IllegalStateException | IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Failed to initialize MQTT TLS from trust store " + trustStorePath + ": "
                            + exception.getMessage(),
                    exception);
        }
    }

    private static KeyStore loadTrustMaterial(
            Path path,
            String trustStorePassword,
            String trustStoreType) throws Exception {
        String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (fileName.endsWith(".crt") || fileName.endsWith(".pem") || fileName.endsWith(".cer")) {
            return keyStoreFromCertificateFile(path);
        }

        String type = (trustStoreType == null || trustStoreType.isBlank()) ? "PKCS12" : trustStoreType;
        KeyStore trustStore = KeyStore.getInstance(type);
        char[] password = trustStorePassword == null ? new char[0] : trustStorePassword.toCharArray();
        try (InputStream input = Files.newInputStream(path)) {
            trustStore.load(input, password);
        }
        if (trustStore.size() == 0) {
            Path siblingCa = path.getParent() == null ? null : path.getParent().resolve("ca.crt");
            if (siblingCa != null && Files.isRegularFile(siblingCa)) {
                return keyStoreFromCertificateFile(siblingCa);
            }
        }
        return trustStore;
    }

    private static KeyStore keyStoreFromCertificateFile(Path certificatePath) throws Exception {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        X509Certificate certificate;
        try (InputStream input = Files.newInputStream(certificatePath)) {
            certificate = (X509Certificate) factory.generateCertificate(input);
        }
        KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
        trustStore.load(null, null);
        trustStore.setCertificateEntry("mqtt-ca", certificate);
        return trustStore;
    }
}
