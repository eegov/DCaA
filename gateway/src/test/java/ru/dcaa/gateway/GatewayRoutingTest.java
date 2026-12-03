package ru.dcaa.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Сценарии api-gateway на заглушках сервисов (HttpServer из JDK, без Docker): шлюз передаёт запрос как есть
 * и возвращает ответ сервиса как есть. Что сервис студентов строит Location из заголовков переадресации, проверяет StudentApiIT.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "gateway.public-url=" + GatewayRoutingTest.PUBLIC_URL)
class GatewayRoutingTest {

    /** Публичный адрес шлюза из настройки: нарочно не совпадает с адресом, по которому тест обращается к шлюзу. */
    static final String PUBLIC_URL = "http://gateway.test:8080";
    private static final String CRLF = "\r\n";

    private static final Stub STUDENTS = new Stub();
    private static final Stub REPORTS = new Stub();
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @LocalServerPort
    int port;

    @DynamicPropertySource
    static void serviceUrls(DynamicPropertyRegistry registry) {
        registry.add("STUDENTS_URL", STUDENTS::url);
        registry.add("REPORTS_URL", REPORTS::url);
    }

    @AfterAll
    static void stopStubs() {
        STUDENTS.server.stop(0);
        REPORTS.server.stop(0);
    }

    @BeforeEach
    void resetStubs() {
        STUDENTS.reset();
        REPORTS.reset();
    }

    @Test
    void studentRequestReachesStudentsServiceUnchanged() throws Exception {
        STUDENTS.respond(201, "application/json", "{\"id\":1}");

        HttpResponse<String> response = send("POST", "/api/students?source=test", "{\"lastName\":\"Иванов\"}");

        assertThat(response.statusCode()).isEqualTo(201);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
        assertThat(response.body()).isEqualTo("{\"id\":1}");
        Received received = STUDENTS.received.get();
        assertThat(received.method()).isEqualTo("POST");
        assertThat(received.pathAndQuery()).isEqualTo("/api/students?source=test");
        assertThat(received.body()).isEqualTo("{\"lastName\":\"Иванов\"}");
        assertThat(REPORTS.received.get()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/students", "/api/students/7", "/api/students/7/expel"})
    void studentPathsGoToStudentsService(String path) throws Exception {
        STUDENTS.respond(200, "application/json", "[]");

        assertThat(send("GET", path, null).statusCode()).isEqualTo(200);
        assertThat(STUDENTS.received.get().pathAndQuery()).isEqualTo(path);
    }

    @Test
    void reportRequestReachesReportsService() throws Exception {
        REPORTS.respond(200, "application/json", "[{\"id\":1}]");

        HttpResponse<String> response = send("GET", "/api/reports/students", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("[{\"id\":1}]");
        assertThat(REPORTS.received.get().method()).isEqualTo("GET");
        assertThat(REPORTS.received.get().pathAndQuery()).isEqualTo("/api/reports/students");
        assertThat(STUDENTS.received.get()).isNull();
    }

    /** Клиент присылает свои заголовки переадресации: до сервиса доходит только публичный адрес шлюза. */
    @Test
    void serviceGetsGatewayAddressInsteadOfClientForwardingHeaders() throws Exception {
        STUDENTS.respond(201, "application/json", "{}");

        send("POST", "/api/students", "{}",
                "Forwarded", "proto=https;host=evil.example", "X-Forwarded-Host", "evil.example");

        assertGatewayAddress(STUDENTS.received.get());
    }

    /** Host клиента не попадает к сервису: иначе клиент сам задавал бы адрес в Location. */
    @ParameterizedTest
    @ValueSource(strings = {"evil.example", "evil.example:9999"})
    void serviceGetsGatewayAddressInsteadOfClientHost(String host) throws Exception {
        STUDENTS.respond(201, "application/json", "{}");

        String statusLine = sendWithHost(host);

        assertThat(statusLine).startsWith("HTTP/1.1 201");
        assertGatewayAddress(STUDENTS.received.get());
    }

    private static void assertGatewayAddress(Received received) {
        assertThat(received.forwardedHost()).isEqualTo("gateway.test:8080");
        assertThat(received.forwardedPort()).isEqualTo("8080");
        assertThat(received.forwardedProto()).isEqualTo("http");
        assertThat(received.forwarded()).contains("host=\"gateway.test:8080\"").contains("proto=http")
                .doesNotContain("evil");
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 409})
    void serviceErrorIsReturnedAsIs(int status) throws Exception {
        String problem = "{\"title\":\"Ошибка\",\"status\":" + status + "}";
        STUDENTS.respond(status, "application/problem+json", problem);

        HttpResponse<String> response = send("GET", "/api/students/42", null);

        assertThat(response.statusCode()).isEqualTo(status);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat(response.body()).isEqualTo(problem);
    }

    @Test
    void unknownPathGives404AndReachesNoService() throws Exception {
        assertThat(send("GET", "/api/unknown", null).statusCode()).isEqualTo(404);
        assertThat(STUDENTS.received.get()).isNull();
        assertThat(REPORTS.received.get()).isNull();
    }

    private HttpResponse<String> send(String method, String path, String body, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
        if (headers.length > 0) {
            request.headers(headers);
        }
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        return CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    /** HttpClient из JDK не даёт задать Host, поэтому запрос пишется в сокет руками. Возвращает строку статуса. */
    private String sendWithHost(String host) throws IOException {
        try (Socket socket = new Socket("localhost", port)) {
            String request = String.join(CRLF, "POST /api/students HTTP/1.1", "Host: " + host,
                    "Content-Type: application/json", "Content-Length: 2", "Connection: close", "", "{}");
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
            return response.substring(0, response.indexOf(CRLF));
        }
    }

    /** forwarded: все значения заголовка Forwarded через запятую, null если заголовка нет. */
    record Received(String method, String pathAndQuery, String body, String forwardedHost, String forwardedPort,
                    String forwardedProto, String forwarded) {
    }

    /** Заглушка сервиса: запоминает последний запрос и отвечает заданными статусом, типом и телом. */
    static final class Stub {

        final HttpServer server;
        final AtomicReference<Received> received = new AtomicReference<>();
        private volatile int status;
        private volatile String contentType;
        private volatile String body;

        Stub() {
            try {
                server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            server.createContext("/", exchange -> {
                URI uri = exchange.getRequestURI();
                String pathAndQuery = uri.getRawQuery() == null ? uri.getRawPath() : uri.getRawPath() + "?" + uri.getRawQuery();
                received.set(new Received(exchange.getRequestMethod(), pathAndQuery,
                        new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8),
                        exchange.getRequestHeaders().getFirst("X-Forwarded-Host"),
                        exchange.getRequestHeaders().getFirst("X-Forwarded-Port"),
                        exchange.getRequestHeaders().getFirst("X-Forwarded-Proto"),
                        exchange.getRequestHeaders().containsKey("Forwarded")
                                ? String.join(",", exchange.getRequestHeaders().get("Forwarded")) : null));
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", contentType);
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
        }

        String url() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        void respond(int status, String contentType, String body) {
            this.status = status;
            this.contentType = contentType;
            this.body = body;
        }

        void reset() {
            received.set(null);
            respond(200, "application/json", "{}");
        }
    }
}
