package ru.dcaa.students.student;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.restclient.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

/**
 * RestTemplate для запросов к сервису отчётов. Builder от Spring Boot уже несёт JSON-настройки приложения
 * и таймауты из spring.http.clients, здесь задаётся только базовый адрес сервиса.
 */
@Configuration(proxyBeanMethods = false)
class ReportsClientConfiguration {

    @Bean
    RestTemplate reportsRestTemplate(RestTemplateBuilder builder, @Value("${reports.url}") String reportsUrl) {
        return builder.rootUri(reportsUrl).build();
    }
}
