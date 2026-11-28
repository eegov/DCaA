package ru.dcaa.reports;

import liquibase.Contexts;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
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
        var postgres = new PostgreSQLContainer("postgres:18.7");
        postgres.start();
        // Схема готова раньше, чем контекст создаст DataSource: сервис отчётов стартует на ней, как в Compose.
        try (var resources = new ClassLoaderResourceAccessor();
             var migration = new Liquibase("db/changelog/db.changelog-master.yaml", resources,
                     new JdbcConnection(postgres.createConnection("")))) {
            migration.update(new Contexts());
        } catch (Exception failure) {
            postgres.stop();
            throw new IllegalStateException("Не удалось подготовить схему сервиса студентов", failure);
        }
        return postgres;
    }
}
