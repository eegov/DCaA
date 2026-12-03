package ru.dcaa.students;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Сценарии «Отчёт через сервис студентов» и «Сбой сервиса отчётов» (student-reports). Сервис отчётов заменяет
 * заглушка на HttpServer из JDK: на ней можно задать ошибку, кривое тело и молчание дольше таймаута.
 * Таймаут чтения в тесте 1 с вместо 5 с, чтобы тест 504 шёл быстро.
 */
@SpringBootTest(properties = "spring.http.clients.read-timeout=1s")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class StudentReportIT {

    private static final String REPORT = "/api/students/report";
    private static final ReportsStub REPORTS = new ReportsStub();

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @DynamicPropertySource
    static void reportsUrl(DynamicPropertyRegistry registry) {
        registry.add("REPORTS_URL", REPORTS::url);
    }

    @AfterAll
    static void stopStub() {
        REPORTS.server.stop(0);
    }

    @BeforeEach
    void reset() {
        REPORTS.reset();
        jdbc.execute("TRUNCATE students RESTART IDENTITY");
    }

    @Test
    void reportReturnsStudentsFromReportsServiceInSameOrder() {
        String report = """
                [{"id":2,"recordBookNumber":"200","lastName":"Петрова","firstName":"Анна","middleName":"Сергеевна",
                  "groupName":"ИВТ-21","course":3,"status":"EXPELLED"},
                 {"id":1,"recordBookNumber":"100","lastName":"Иванов","firstName":"Иван","middleName":null,
                  "groupName":"ИВТ-11","course":1,"status":"ACTIVE"}]""";
        REPORTS.respond(200, report, Duration.ZERO);

        MvcTestResult result = mvc.get().uri(REPORT).exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().isStrictlyEqualTo(report);
        assertThat(REPORTS.requests.get()).isEqualTo(1);
    }

    @Test
    void emptyReportGivesEmptyList() {
        REPORTS.respond(200, "[]", Duration.ZERO);

        MvcTestResult result = mvc.get().uri(REPORT).exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().isStrictlyEqualTo("[]");
    }

    @Test
    void postOnReportPathIsNotAllowedAndDoesNotCallReportsService() {
        MvcTestResult result = mvc.post().uri(REPORT).contentType(MediaType.APPLICATION_JSON).content("{}").exchange();

        assertThat(result).hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(REPORTS.requests.get()).isZero();
    }

    /** Для PUT и DELETE путь отчёта подходит только под /{id}, а слово report не число. */
    @ParameterizedTest
    @ValueSource(strings = {"PUT", "DELETE"})
    void putAndDeleteOnReportPathGive400AndChangeNothing(String method) {
        jdbc.update("""
                INSERT INTO students (record_book_number, last_name, first_name, group_name, course, status)
                VALUES ('100', 'Иванов', 'Иван', 'ИВТ-11', 1, 'ACTIVE')""");
        List<Map<String, Object>> before = jdbc.queryForList("SELECT * FROM students ORDER BY id");

        MvcTestResult result = mvc.method(HttpMethod.valueOf(method)).uri(REPORT)
                .contentType(MediaType.APPLICATION_JSON).content("{}").exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).headers().hasValue("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(jdbc.queryForList("SELECT * FROM students ORDER BY id")).isEqualTo(before);
        assertThat(REPORTS.requests.get()).isZero();
    }

    @Test
    void reportsServiceErrorGives502WithoutItsBody(CapturedOutput output) {
        REPORTS.respond(500, "{\"secret\":\"внутренняя ошибка сервиса отчётов\"}", Duration.ZERO);

        MvcTestResult result = mvc.get().uri(REPORT).exchange();

        assertGatewayProblem(result, HttpStatus.BAD_GATEWAY, REPORTS.url());
        assertThat(result).body().asString().doesNotContain("secret").doesNotContain("внутренняя");
        assertThat(output).contains("Запрос к сервису отчётов не удался");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"id\":1}", "не json", "[{\"id\":1,\"status\":\"UNKNOWN\"}]"})
    void unparsableReportGives502(String body) {
        REPORTS.respond(200, body, Duration.ZERO);

        assertGatewayProblem(mvc.get().uri(REPORT).exchange(), HttpStatus.BAD_GATEWAY, REPORTS.url());
    }

    @Test
    void silentReportsServiceGives504BeforeItAnswers(CapturedOutput output) {
        REPORTS.respond(200, "[]", Duration.ofSeconds(3));

        long started = System.nanoTime();
        MvcTestResult result = mvc.get().uri(REPORT).exchange();
        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertGatewayProblem(result, HttpStatus.GATEWAY_TIMEOUT, REPORTS.url());
        assertThat(elapsed).isLessThan(Duration.ofSeconds(3));
        assertThat(output).contains("Запрос к сервису отчётов не удался");
    }

    /**
     * Сервис отчётов не принимает соединения. Таймаут соединения увеличен: Windows отклоняет соединение
     * с закрытым портом localhost не сразу, а после повторов, и при 2 с тест мог бы получить таймаут, то есть 504.
     */
    @Nested
    @TestPropertySource(properties = "spring.http.clients.connect-timeout=10s")
    class ReportsServiceDown {

        private static final String CLOSED_URL = "http://localhost:" + closedPort();

        @DynamicPropertySource
        static void closedReportsUrl(DynamicPropertyRegistry registry) {
            registry.add("reports.url", () -> CLOSED_URL);
        }

        @Test
        void unavailableReportsServiceGives502(CapturedOutput output) {
            MvcTestResult result = mvc.get().uri(REPORT).exchange();

            assertGatewayProblem(result, HttpStatus.BAD_GATEWAY, CLOSED_URL);
            assertThat(output).contains("Запрос к сервису отчётов не удался");
        }
    }

    /** Тело problem+json с кодом, заголовком и описанием и без адреса сервиса отчётов. */
    private static void assertGatewayProblem(MvcTestResult result, HttpStatus status, String reportsUrl) {
        assertThat(result).hasStatus(status);
        assertThat(result).headers().hasValue("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo(status.getReasonPhrase());
        assertThat(result).bodyJson().extractingPath("$.detail").asString().isNotBlank();
        String port = reportsUrl.substring(reportsUrl.lastIndexOf(':') + 1);
        assertThat(result).body().asString().doesNotContain(reportsUrl).doesNotContain(":" + port);
    }

    /** Порт, который только что был свободен и закрыт: соединение с ним отклоняется. */
    private static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Заглушка сервиса отчётов: на GET /api/reports/students отвечает заданными кодом и телом после задержки. */
    static final class ReportsStub {

        final HttpServer server;
        final AtomicInteger requests = new AtomicInteger();
        private volatile int status;
        private volatile String body;
        private volatile Duration delay;

        ReportsStub() {
            try {
                server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            // Свой поток на запрос: молчащий ответ теста 504 не задерживает следующие тесты.
            server.setExecutor(Executors.newCachedThreadPool());
            server.createContext("/api/reports/students", exchange -> {
                requests.incrementAndGet();
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                try {
                    exchange.sendResponseHeaders(status, bytes.length);
                    exchange.getResponseBody().write(bytes);
                } catch (IOException ignored) {
                    // клиент уже ушёл по таймауту
                }
                exchange.close();
            });
            server.start();
        }

        String url() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        void respond(int status, String body, Duration delay) {
            this.status = status;
            this.body = body;
            this.delay = delay;
        }

        void reset() {
            requests.set(0);
            respond(200, "[]", Duration.ZERO);
        }
    }
}
