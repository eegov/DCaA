package ru.dcaa.reports;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Настоящая PostgreSQL в контейнере, тот же тег, что в compose.yaml и тестах сервиса студентов.
 * {@link ServiceConnection} передаёт Spring адрес контейнера, тесты не подключаются к БД из .env.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:18.7");
    }
}
