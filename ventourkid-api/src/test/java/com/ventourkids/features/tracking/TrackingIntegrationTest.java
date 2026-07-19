package com.ventourkids.features.tracking;

import com.ventourkids.features.tracking.dto.RestTelemetryRequest;
import com.ventourkids.features.tracking.service.TelemetryService;
import com.ventourkids.features.tracking.testutil.TelemetryTestFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Integration test skeleton for the GPS Tracking ingestion pipeline.
 *
 * Prerequisites (infra via Testcontainers):
 *  - PostgreSQL 16   → real schema migrations (Flyway / Liquibase) applied
 *  - Redis 7         → SSE ticket cache + rate limiting
 *  - Kafka (Confluent) → async telemetry ingestion
 *
 * Tests are tagged @Tag("integration") so they can be excluded from the fast
 * unit-test suite via Maven:
 *   mvn test -Dgroups="!integration"
 *
 * To run them explicitly:
 *   mvn failsafe:integration-test -Dgroups="integration"
 *
 * NOTE: Mosquitto (MQTT broker) requires a native image not easily
 * containerised in unit CI; MQTT integration is covered separately by
 * docker-compose-based E2E tests in /e2e/.
 */
@Tag("integration")
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TrackingIntegrationTest {

    // ── Containers ───────────────────────────────────────────────────────────────

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("postgres:16-alpine"))
            .withDatabaseName("ventourkids_test")
            .withUsername("test")
            .withPassword("test");

    @Container
    @SuppressWarnings("resource")
    static GenericContainer<?> redis = new GenericContainer<>(
            DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    @Container
    static KafkaContainer kafka = new KafkaContainer(
            DockerImageName.parse("confluentinc/cp-kafka:7.6.0"));

    // ── Dynamic properties ────────────────────────────────────────────────────────

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        // Database
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);

        // Redis
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));

        // Kafka
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);

        // Disable Mosquitto connection in tests (MQTT integration tested separately)
        registry.add("tracking.mqtt.enabled", () -> "false");
    }

    // ── Dependencies ──────────────────────────────────────────────────────────────

    @Autowired
    TelemetryService telemetryService;

    // ── Tests ─────────────────────────────────────────────────────────────────────

    /**
     * Smoke test: application context loads with all three infrastructure containers.
     * This validates that Flyway migrations apply cleanly, all beans wire up,
     * and the Kafka listener container starts.
     */
    @Test
    void applicationContextLoads() {
        // If we reach here, @SpringBootTest succeeded — context is healthy
    }

    /**
     * TODO: Ingest a valid telemetry packet via REST and verify:
     *  - TelemetryEvent is persisted in PostgreSQL
     *  - GpsDevice.trackerState transitions to ACTIVE
     *  - TelemetryIngestionLog is written
     *  - Downstream Kafka message is published
     *
     * Blocked on: test-grade GpsDevice + credential fixture seed data
     */
    @Test
    void ingestValidRestTelemetry_persistsEventAndUpdatesDeviceState() {
        // TODO implement with a seeded GpsDevice row
        // RestTelemetryRequest req = TelemetryTestFactory.validRequest();
        // assertThatCode(() -> telemetryService.ingestFromRest(req)).doesNotThrowAnyException();
    }

    /**
     * TODO: Verify MQTT broker failover:
     *  - Start Mosquitto container A, publish a packet, kill A
     *  - Confirm reconnect to Mosquitto container B within 5 s
     *  - Verify buffered MQTT packet is replayed after reconnect
     *
     * Blocked on: mosquitto Docker image + dynamic security plugin support in Testcontainers
     */
    @Test
    void mqttBrokerFailover_reconnectsAndReplayesBufferedPackets() {
        // TODO
    }

    /**
     * TODO: Kafka QoS duplication scenario:
     *  - Publish the same eventId twice to the tracking topic
     *  - Confirm TelemetryService deduplicates (existsByDeviceAndEventId check)
     *  - Confirm only one TelemetryEvent row exists in DB
     *
     * Blocked on: Kafka producer/consumer fixture setup
     */
    @Test
    void kafkaDuplicateDelivery_deduplicatedByEventId() {
        // TODO
    }

    /**
     * TODO: Load baseline — 500 devices × 1 packet each, p95 < 300 ms
     *
     * Tool: JMeter DSL or Gatling — to be added as a separate module.
     */
    @Test
    void loadBaseline_500Devices_p95Under300Ms() {
        // TODO — placeholder, will be extracted to perf-test module
    }
}
