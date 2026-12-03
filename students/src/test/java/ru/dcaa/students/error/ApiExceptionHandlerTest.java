package ru.dcaa.students.error;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpConnectTimeoutException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.ResourceAccessException;

/**
 * Таймаут соединения с сервисом отчётов: остановленный контейнер в Docker-сети не отклоняет соединение,
 * а молчит, поэтому сценарий «Сервис отчётов остановлен» приходит именно так. В тесте сеть не нужна.
 */
class ApiExceptionHandlerTest {

    @Test
    void connectTimeoutMeansReportsServiceUnavailable() {
        var exception = new ResourceAccessException("I/O error", new HttpConnectTimeoutException("HTTP connect timed out"));

        assertThat(new ApiExceptionHandler().handleReportsFailure(exception).getStatus())
                .isEqualTo(HttpStatus.BAD_GATEWAY.value());
    }
}
