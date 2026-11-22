package ru.dcaa.students;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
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
        Map<String, Set<String>> declared = new HashMap<>();
        paths.properties().forEach(path -> path.getValue().properties().forEach(operation ->
                declared.put(operation.getKey().toUpperCase() + " " + path.getKey(),
                        new TreeSet<>(operation.getValue().get("responses").propertyNames()))));

        assertThat(declared).isEqualTo(RESPONSE_CODES);
    }

    @Test
    void admitDeclaresLocation() {
        assertThat(paths.at("/~1api~1students/post/responses/201/headers/Location").isMissingNode()).isFalse();
    }

    @Test
    void everySuccessWithBodyIsStudentJson() {
        paths.forEach(path -> path.forEach(operation -> operation.get("responses").properties().forEach(response -> {
            if (response.getKey().startsWith("2") && !response.getKey().equals("204")) {
                JsonNode schema = response.getValue().at("/content/application~1json/schema");
                JsonNode student = schema.has("items") ? schema.get("items") : schema;
                assertThat(student.at("/$ref").asString()).as(response.getKey())
                        .isEqualTo("#/components/schemas/StudentResponse");
            }
        })));
    }

    @Test
    void everyErrorIsProblemDetail() {
        paths.forEach(path -> path.forEach(operation -> operation.get("responses").properties().forEach(response -> {
            if (response.getKey().startsWith("4")) {
                JsonNode content = response.getValue().get("content");
                assertThat(content.propertyNames()).as(response.getKey()).containsExactly("application/problem+json");
                assertThat(content.at("/application~1problem+json/schema/$ref").asString())
                        .isEqualTo("#/components/schemas/ProblemDetail");
            }
        })));
    }
}
