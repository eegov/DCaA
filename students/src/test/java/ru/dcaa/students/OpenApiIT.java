package ru.dcaa.students;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Сценарии service-runtime «Коды ответов операций», «Ответ на приём», «Схема ошибки», «Схема ошибки совпадает с ответом»
 * и схема тела успешных ответов из требования «Документация API»:
 * описание OpenAPI сверяется с таблицей кодов из спецификации, а не с самим собой.
 * Сервис отчётов в этом тесте недоступен (закрытый порт), чтобы получить настоящий ответ 502.
 */
@SpringBootTest(properties = "spring.http.clients.connect-timeout=10s")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class OpenApiIT {

    /** Таблица из сценария «Коды ответов операций» (openspec/specs/service-runtime/spec.md). */
    private static final Map<String, Set<String>> RESPONSE_CODES = Map.of(
            "POST /api/students", Set.of("201", "400", "409"),
            "GET /api/students", Set.of("200"),
            "GET /api/students/{id}", Set.of("200", "400", "404"),
            "PUT /api/students/{id}", Set.of("200", "400", "404", "409"),
            "POST /api/students/{id}/transfer", Set.of("200", "400", "404", "409"),
            "POST /api/students/{id}/expel", Set.of("200", "400", "404"),
            "DELETE /api/students/{id}", Set.of("204", "400", "404"),
            "GET /api/students/report", Set.of("200", "502", "504"));

    /** Списки студентов: остальные успешные ответы с телом отдают одного студента. */
    private static final Set<String> LISTS = Set.of("GET /api/students", "GET /api/students/report");

    @DynamicPropertySource
    static void closedReportsUrl(DynamicPropertyRegistry registry) {
        registry.add("reports.url", () -> "http://localhost:" + closedPort());
    }

    @Autowired
    MockMvcTester mvc;

    JsonNode apiDocs;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void readApiDocs() {
        apiDocs = json(mvc.get().uri("/v3/api-docs").exchange());
    }

    @Test
    void everyOperationDeclaresExactlyItsResponseCodes() {
        Map<String, Set<String>> declared = responses().stream()
                .collect(groupingBy(Response::operation, mapping(Response::code, toSet())));

        assertThat(declared).isEqualTo(RESPONSE_CODES);
    }

    @Test
    void admitDeclaresLocation() {
        assertThat(apiDocs.at("/paths/~1api~1students/post/responses/201/headers/Location").isMissingNode()).isFalse();
    }

    /** Списки отдают массив студентов, остальные успешные ответы с телом одного студента. */
    @Test
    void everySuccessWithBodyIsStudentJson() {
        for (Response response : responses()) {
            if (response.code().startsWith("2") && !response.code().equals("204")) {
                JsonNode schema = response.node().at("/content/application~1json/schema");
                JsonNode student = LISTS.contains(response.operation()) ? schema.path("items") : schema;
                assertThat(student.at("/$ref").asString()).as(response.operation())
                        .isEqualTo("#/components/schemas/StudentResponse");
            }
        }
    }

    @Test
    void everyErrorIsProblemDetail() {
        for (Response response : responses()) {
            if (response.code().startsWith("4") || response.code().startsWith("5")) {
                JsonNode content = response.node().get("content");
                assertThat(content.propertyNames()).as(response.operation() + " " + response.code())
                        .containsExactly("application/problem+json");
                assertThat(content.at("/application~1problem+json/schema/$ref").asString())
                        .isEqualTo("#/components/schemas/ProblemDetail");
            }
        }
    }

    /** Сервис кладёт поля ошибки на верхний уровень тела, поэтому вложенного properties в схеме нет. */
    @Test
    void problemSchemaListsTopLevelFields() {
        JsonNode problem = apiDocs.at("/components/schemas/ProblemDetail");

        assertThat(problem.get("properties").propertyNames())
                .containsExactlyInAnyOrder("type", "title", "status", "detail", "instance", "errors");
        assertThat(problem.at("/properties/errors/type").asString()).isEqualTo("object");
        assertThat(problem.at("/properties/errors/additionalProperties/type").asString()).isEqualTo("string");
    }

    /** Документ сверяется с ответом сервиса: каждое поле тела ошибки проверки полей объявлено в схеме. */
    @Test
    void problemSchemaDeclaresEveryFieldOfInvalidFieldsResponse() {
        MvcTestResult result = admit("{\"lastName\": \" \"}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(json(result).propertyNames()).contains("errors");
        assertEveryFieldDeclaredInProblemSchema(result);
    }

    @Test
    void problemSchemaDeclaresEveryFieldOfNotFoundResponse() {
        MvcTestResult result = mvc.get().uri("/api/students/{id}", 999).exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertEveryFieldDeclaredInProblemSchema(result);
    }

    @Test
    void problemSchemaDeclaresEveryFieldOfConflictResponse() {
        // Тот же контекст и ту же БД использует StudentApiIT: после него номер «100» может быть уже занят.
        jdbc.execute("TRUNCATE students RESTART IDENTITY");
        String student = """
                {"recordBookNumber": "100", "lastName": "Иванов", "firstName": "Иван",
                 "groupName": "ПИбд-41", "course": 4}
                """;
        assertThat(admit(student)).hasStatus(HttpStatus.CREATED);

        MvcTestResult result = admit(student);

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertEveryFieldDeclaredInProblemSchema(result);
    }

    @Test
    void problemSchemaDeclaresEveryFieldOfBadGatewayResponse() {
        MvcTestResult result = mvc.get().uri("/api/students/report").exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_GATEWAY);
        assertEveryFieldDeclaredInProblemSchema(result);
    }

    /** Каждое поле верхнего уровня реального тела ошибки объявлено в схеме ProblemDetail документа. */
    private void assertEveryFieldDeclaredInProblemSchema(MvcTestResult result) {
        assertThat(apiDocs.at("/components/schemas/ProblemDetail/properties").propertyNames())
                .containsAll(json(result).propertyNames());
    }

    private MvcTestResult admit(String json) {
        return mvc.post().uri("/api/students").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private static JsonNode json(MvcTestResult result) {
        return JsonMapper.shared().readTree(result.getResponse().getContentAsByteArray());
    }

    /** Все ответы всех операций документа: операция в виде «POST /api/students», код и узел ответа из документа. */
    private List<Response> responses() {
        List<Response> responses = new ArrayList<>();
        apiDocs.get("paths").properties().forEach(path -> path.getValue().properties().forEach(operation ->
                operation.getValue().get("responses").properties().forEach(response -> responses.add(new Response(
                        operation.getKey().toUpperCase() + " " + path.getKey(), response.getKey(), response.getValue())))));
        return responses;
    }

    /** Порт, который только что был свободен и закрыт: соединение с ним отклоняется. */
    private static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Response(String operation, String code, JsonNode node) {
    }
}
