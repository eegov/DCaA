package ru.dcaa.students.error;

import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Ошибки в формате ProblemDetail (RFC 9457).
 * Базовый класс уже отдаёт правильные статусы для стандартных ошибок Spring MVC
 * (некорректный JSON, неизвестный метод, неподдерживаемый Content-Type),
 * здесь добавлены только ошибки предметной области и список ошибочных полей.
 */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(NotFoundException.class)
    ProblemDetail handleNotFound(NotFoundException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
    }

    /**
     * Сбой запроса к сервису отчётов: RestTemplate в сервисе один, поэтому других источников этого исключения нет.
     * Клиенту уходит только код и общее описание, адрес сервиса и причина остаются в журнале.
     */
    @ExceptionHandler(RestClientException.class)
    ProblemDetail handleReportsFailure(RestClientException exception) {
        log.warn("Запрос к сервису отчётов не удался", exception);
        if (exception instanceof ResourceAccessException && isReadTimeout(exception)) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.GATEWAY_TIMEOUT, "Сервис отчётов не ответил вовремя");
        }
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Сервис отчётов недоступен или вернул некорректный ответ");
    }

    /**
     * Сервис отчётов принял запрос, но не ответил за read-timeout. Под RestTemplate работает JDK HttpClient,
     * он сообщает о таймауте HttpTimeoutException. Таймаут соединения (его подкласс) значит, что сервис недоступен:
     * так в Docker-сети выглядит остановленный контейнер, это 502.
     */
    private static boolean isReadTimeout(Throwable exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof HttpTimeoutException && !(cause instanceof HttpConnectTimeoutException)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
                                                                  HttpHeaders headers, HttpStatusCode status,
                                                                  WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : exception.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(jsonFieldName(error.getField()), error.getDefaultMessage());
        }
        ProblemDetail body = exception.getBody();
        body.setProperty("errors", errors);
        return handleExceptionInternal(exception, body, headers, status, request);
    }

    /** JSON запросов плоский, поэтому путь Java-объекта personalData.lastName показываем клиенту как lastName. */
    private static String jsonFieldName(String path) {
        return path.substring(path.lastIndexOf('.') + 1);
    }
}
