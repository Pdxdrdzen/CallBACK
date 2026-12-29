package com.callback.backend.integration;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Test całej aplikacji na prawdziwym PostgreSQL i RabbitMQ w kontenerach. Używa konfiguracji produkcyjnej
 * (migracje Flyway, {@code ddl-auto=validate}, ponowienia i DLQ), a nie ustawień testów na H2.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag("integration")
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestInfrastructure.class)
@TestPropertySource(locations = "file:src/main/resources/application.properties", properties = {
        "DB_USER=unused", "DB_PASSWORD=unused", "RABBITMQ_USERNAME=unused", "RABBITMQ_PASSWORD=unused",
        "JWT_SECRET=test-only-secret-not-for-production-0123456789",
        "spring.rabbitmq.listener.simple.auto-startup=true",
        "callback.rate-limit.enabled=false"
})
public @interface IntegrationTest {
}
