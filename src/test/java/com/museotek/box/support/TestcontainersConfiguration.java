package com.museotek.box.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Real PostgreSQL for {@code @SpringBootTest}s, not an approximation. {@code @ServiceConnection}
 * makes Spring Boot wire {@code spring.datasource.*} to it itself — no manual
 * {@code @DynamicPropertySource} for the datasource, and no H2 dialect quirks to worry about
 * diverging from what production actually runs against.
 * <p>
 * One container for the whole test run: every Spring test context gets the same instance, instead
 * of starting its own Postgres and running every Liquibase changeset again (minutes per run). Spring
 * must not stop it when a context closes ({@code destroyMethod = ""}); Testcontainers' Ryuk removes
 * it when the JVM exits. Contexts share the database, so a test must not count on it being empty.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"));

    @Bean(destroyMethod = "")
    @ServiceConnection
    PostgreSQLContainer<?> postgresContainer() {
        return POSTGRES;
    }
}
