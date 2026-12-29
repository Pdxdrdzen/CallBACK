package com.callback.backend.integration;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/** Te same wersje obrazów co w {@code docker-compose.yml}. */
@TestConfiguration(proxyBeanMethods = false)
class TestInfrastructure {

    static final String POSTGRES_IMAGE = "postgres:15";
    static final String RABBITMQ_IMAGE = "rabbitmq:3-management";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer(POSTGRES_IMAGE);
    }

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitmq() {
        return new RabbitMQContainer(RABBITMQ_IMAGE);
    }
}
