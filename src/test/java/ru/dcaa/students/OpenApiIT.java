package ru.dcaa.students;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;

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
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Сценарии service-runtime «Коды ответов операций», «Ответ на приём» и «Схема ошибки»
 * и схема тела успешных ответов из требования «Документация API»:
 * описание OpenAPI сверяется с таблицей кодов из спецификации, а не с самим собой.
 */
@SpringBootTest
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
            "DELETE /api/students/{id}", Set.of("204", "400", "404"));

    @Autowired
    MockMvcTester mvc;

    JsonNode paths;

    @BeforeEach
    void readApiDocs() {
        byte[] body = mvc.get().uri("/v3/api-docs").exchange().getResponse().getContentAsByteArray();
        paths = JsonMapper.shared().readTree(body).get("paths");
    }

    @Test
    void everyOperationDeclaresExactlyItsResponseCodes() {
        Map<String, Set<String>> declared = responses().stream()
                .collect(groupingBy(Response::operation, mapping(Response::code, toSet())));

        assertThat(declared).isEqualTo(RESPONSE_CODES);
    }

    @Test
    void admitDeclaresLocation() {
        assertThat(paths.at("/~1api~1students/post/responses/201/headers/Location").isMissingNode()).isFalse();
    }

    /** Список отдаёт массив студентов, остальные успешные ответы с телом одного студента. */
    @Test
    void everySuccessWithBodyIsStudentJson() {
        for (Response response : responses()) {
            if (response.code().startsWith("2") && !response.code().equals("204")) {
                JsonNode schema = response.node().at("/content/application~1json/schema");
                JsonNode student = response.operation().equals("GET /api/students") ? schema.path("items") : schema;
                assertThat(student.at("/$ref").asString()).as(response.operation())
                        .isEqualTo("#/components/schemas/StudentResponse");
            }
        }
    }

    @Test
    void everyErrorIsProblemDetail() {
        for (Response response : responses()) {
            if (response.code().startsWith("4")) {
                JsonNode content = response.node().get("content");
                assertThat(content.propertyNames()).as(response.operation() + " " + response.code())
                        .containsExactly("application/problem+json");
                assertThat(content.at("/application~1problem+json/schema/$ref").asString())
                        .isEqualTo("#/components/schemas/ProblemDetail");
            }
        }
    }

    /** Все ответы всех операций документа: операция в виде «POST /api/students», код и узел ответа из документа. */
    private List<Response> responses() {
        List<Response> responses = new ArrayList<>();
        paths.properties().forEach(path -> path.getValue().properties().forEach(operation ->
                operation.getValue().get("responses").properties().forEach(response -> responses.add(new Response(
                        operation.getKey().toUpperCase() + " " + path.getKey(), response.getKey(), response.getValue())))));
        return responses;
    }

    private record Response(String operation, String code, JsonNode node) {
    }
}
