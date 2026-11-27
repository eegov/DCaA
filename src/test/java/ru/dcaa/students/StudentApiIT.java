package ru.dcaa.students;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Сценарии спецификаций student-records и service-runtime (документация API, журнал).
 * Тесты проверяют статус и тело ответа, а тесты изменяющих операций ещё и состояние БД.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class StudentApiIT {

    private static final JsonMapper JSON = JsonMapper.shared();

    enum BodyOperation { ADMIT, UPDATE, TRANSFER }

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void cleanTable() {
        jdbc.execute("TRUNCATE students RESTART IDENTITY");
    }

    // --- Приём студента ---

    @Test
    void admitCreatesActiveStudent() {
        MvcTestResult result = post("/api/students", admitJson("100"));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).headers().hasValue("Location", "http://localhost/api/students/1");
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(1);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
        assertThat(row(1)).containsEntry("last_name", "Иванов").containsEntry("course", 4)
                .containsEntry("status", "ACTIVE");
    }

    @Test
    void admitWithInvalidFieldsReturns400AndListsFields() {
        String json = """
                {"recordBookNumber": "100", "lastName": " ", "firstName": "Иван",
                 "groupName": "ПИбд-41", "course": 7}
                """;

        MvcTestResult result = post("/api/students", json);

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors").asMap().containsOnlyKeys("lastName", "course");
        assertThat(count()).isZero();
    }

    @Test
    void admitWithTakenRecordBookReturns409() {
        admit("100");

        MvcTestResult result = post("/api/students", admitJson("100"));

        assertProblem(result, HttpStatus.CONFLICT);
        assertThat(count()).isEqualTo(1);
    }

    // --- Просмотр ---

    @Test
    void listReturnsAllStudentsInCreationOrderIncludingExpelled() {
        admit("100");
        long second = admit("200");
        expel(second);

        MvcTestResult result = mvc.get().uri("/api/students").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$[*].recordBookNumber").asArray().containsExactly("100", "200");
        assertThat(result).bodyJson().extractingPath("$[1].status").isEqualTo("EXPELLED");
    }

    @Test
    void getReturnsStudent() {
        long id = admit("100");

        MvcTestResult result = get(id);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.recordBookNumber").isEqualTo("100");
        assertThat(result).bodyJson().extractingPath("$.groupName").isEqualTo("ПИбд-41");
    }

    @Test
    void getReturnsExpelledStudent() {
        long id = admit("100");
        expel(id);

        MvcTestResult result = get(id);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("EXPELLED");
    }

    @Test
    void getUnknownReturns404() {
        assertProblem(get(999), HttpStatus.NOT_FOUND);
    }

    @Test
    void nonNumericIdReturns400() {
        long id = admit("100");
        Map<String, Object> before = row(id);

        assertProblem(mvc.get().uri("/api/students/abc").exchange(), HttpStatus.BAD_REQUEST);
        assertProblem(put("/api/students/abc", updateJson("101")), HttpStatus.BAD_REQUEST);
        assertProblem(post("/api/students/abc/transfer", transferJson(3)), HttpStatus.BAD_REQUEST);
        assertProblem(mvc.post().uri("/api/students/abc/expel").exchange(), HttpStatus.BAD_REQUEST);
        assertProblem(mvc.delete().uri("/api/students/abc").exchange(), HttpStatus.BAD_REQUEST);
        assertThat(count()).isEqualTo(1);
        assertThat(row(id)).isEqualTo(before);
    }

    @Test
    void modifyingUnknownStudentReturns404() {
        long id = admit("100");
        Map<String, Object> before = row(id);

        assertProblem(put("/api/students/999", updateJson("101")), HttpStatus.NOT_FOUND);
        assertProblem(transfer(999, 3), HttpStatus.NOT_FOUND);
        assertProblem(expel(999), HttpStatus.NOT_FOUND);
        assertProblem(delete(999), HttpStatus.NOT_FOUND);
        assertThat(count()).isEqualTo(1);
        assertThat(row(id)).isEqualTo(before);
    }

    // --- Редактирование ---

    @Test
    void updateChangesPersonalDataAndGroup() {
        long id = admit("100");

        MvcTestResult result = put("/api/students/" + id, updateJson("101"));

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.lastName").isEqualTo("Петров");
        assertThat(result).bodyJson().extractingPath("$.middleName").isNull();
        assertThat(result).bodyJson().extractingPath("$.course").isEqualTo(4);
        assertThat(row(id)).containsEntry("record_book_number", "101")
                .containsEntry("last_name", "Петров")
                .containsEntry("group_name", "ПИбд-42")
                .containsEntry("middle_name", null)
                .containsEntry("course", 4);
    }

    @Test
    void updateWithInvalidFieldsReturns400AndKeepsRecord() {
        long id = admit("100");
        String json = updateJson("101").replace("\"Петров\"", "\" \"");

        MvcTestResult result = put("/api/students/" + id, json);

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors").asMap().containsOnlyKeys("lastName");
        assertThat(row(id)).containsEntry("record_book_number", "100").containsEntry("last_name", "Иванов");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"course\": 1", "\"status\": \"ACTIVE\""})
    void updateWithCourseOrStatusReturns400AndKeepsRecord(String extraField) {
        long id = admit("100");
        String json = updateJson("101").replace("}", ", " + extraField + "}");

        assertProblem(put("/api/students/" + id, json), HttpStatus.BAD_REQUEST);
        assertThat(row(id)).containsEntry("record_book_number", "100").containsEntry("course", 4);
    }

    @Test
    void updateExpelledReturns409() {
        long id = admit("100");
        expel(id);

        assertProblem(put("/api/students/" + id, updateJson("101")), HttpStatus.CONFLICT);
        assertThat(row(id)).containsEntry("record_book_number", "100");
    }

    @Test
    void updateWithRecordBookOfAnotherStudentReturns409() {
        admit("100");
        long id = admit("200");

        assertProblem(put("/api/students/" + id, updateJson("100")), HttpStatus.CONFLICT);
        assertThat(row(id)).containsEntry("record_book_number", "200");
    }

    // --- Перевод на курс ---

    @Test
    void transferChangesCourseAndGroup() {
        long id = admit("100");

        MvcTestResult result = transfer(id, 3);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.course").isEqualTo(3);
        assertThat(result).bodyJson().extractingPath("$.groupName").isEqualTo("ПИбд-31");
        assertThat(row(id)).containsEntry("course", 3).containsEntry("group_name", "ПИбд-31");
    }

    @Test
    void transferWithInvalidFieldsReturns400AndKeepsRecord() {
        long id = admit("100");

        MvcTestResult result = transfer(id, 7);

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors").asMap().containsOnlyKeys("course");
        assertThat(row(id)).containsEntry("course", 4).containsEntry("group_name", "ПИбд-41");
    }

    @Test
    void transferToCurrentCourseReturns409() {
        long id = admit("100");

        assertProblem(transfer(id, 4), HttpStatus.CONFLICT);
        assertThat(row(id)).containsEntry("course", 4).containsEntry("group_name", "ПИбд-41");
    }

    @Test
    void transferExpelledReturns409() {
        long id = admit("100");
        expel(id);

        assertProblem(transfer(id, 3), HttpStatus.CONFLICT);
        assertThat(row(id)).containsEntry("course", 4);
    }

    // --- Отчисление ---

    @Test
    void expelKeepsRecordWithCourseAndGroup() {
        long id = admit("100");

        MvcTestResult result = expel(id);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("EXPELLED");
        assertThat(row(id)).containsEntry("status", "EXPELLED")
                .containsEntry("course", 4)
                .containsEntry("group_name", "ПИбд-41");
    }

    @Test
    void repeatedExpelReturns200AndKeepsRecord() {
        long id = admit("100");
        expel(id);
        Map<String, Object> before = row(id);

        MvcTestResult result = expel(id);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("EXPELLED");
        assertThat(row(id)).isEqualTo(before);
    }

    // --- Удаление ---

    @Test
    void deleteRemovesRecord() {
        long id = admit("100");

        assertThat(delete(id)).hasStatus(HttpStatus.NO_CONTENT);
        assertProblem(get(id), HttpStatus.NOT_FOUND);
        assertThat(count()).isZero();
    }

    @Test
    void deleteRemovesExpelledRecord() {
        long id = admit("100");
        expel(id);

        assertThat(delete(id)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(count()).isZero();
    }

    // --- Формат ошибок ---

    @Test
    void malformedJsonReturns400() {
        assertProblem(post("/api/students", "это не JSON"), HttpStatus.BAD_REQUEST);
        assertThat(count()).isZero();
    }

    @Test
    void unknownFieldReturns400() {
        String json = admitJson("100").replace("}", ", \"extra\": 1}");

        assertProblem(post("/api/students", json), HttpStatus.BAD_REQUEST);
        assertThat(count()).isZero();
    }

    /**
     * Сценарии «Текстовое поле не строкой» и «Курс не целым числом»: каждое поле тела получает каждое значение
     * чужого типа на каждой операции, где это поле есть.
     */
    static Stream<Arguments> valuesOfAnotherType() {
        List<String> notStrings = List.of("123", "1.5", "true", "[]", "{}");
        List<String> notIntegers = List.of("\"3\"", "2.9", "true");
        Stream.Builder<Arguments> rows = Stream.builder();
        for (String field : List.of("recordBookNumber", "lastName", "firstName", "middleName", "groupName")) {
            for (String value : notStrings) {
                rows.add(Arguments.of(BodyOperation.ADMIT, field, value));
                rows.add(Arguments.of(BodyOperation.UPDATE, field, value));
            }
        }
        for (String value : notStrings) {
            rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", value));
        }
        for (String value : notIntegers) {
            rows.add(Arguments.of(BodyOperation.ADMIT, "course", value));
            rows.add(Arguments.of(BodyOperation.TRANSFER, "course", value));
        }
        return rows.build();
    }

    @ParameterizedTest(name = "{0}: {1} = {2}")
    @MethodSource("valuesOfAnotherType")
    void valueOfAnotherTypeReturns400AndChangesNothing(BodyOperation operation, String field, String value) {
        if (operation == BodyOperation.ADMIT) {
            assertProblem(post("/api/students", withField(admitJson("100"), field, value)), HttpStatus.BAD_REQUEST);
            assertThat(count()).isZero();
            return;
        }
        long id = admit("100");
        Map<String, Object> before = row(id);

        MvcTestResult result = operation == BodyOperation.UPDATE
                ? put("/api/students/" + id, withField(updateJson("101"), field, value))
                : post("/api/students/" + id + "/transfer", withField(transferJson(3), field, value));

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(row(id)).isEqualTo(before);
    }

    @Test
    void nullMiddleNameIsAccepted() {
        String json = admitJson("100").replace("\"Иванович\"", "null");

        MvcTestResult result = post("/api/students", json);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.middleName").isNull();
        assertThat(row(1)).containsEntry("middle_name", null);
    }

    @Test
    void unsupportedMethodReturns405() {
        long id = admit("100");

        assertProblem(mvc.patch().uri("/api/students/{id}", id).exchange(), HttpStatus.METHOD_NOT_ALLOWED);
    }

    // --- Журнал ---

    /**
     * Сценарии «Занятый номер при приёме» и «Занятый номер при редактировании» (service-runtime).
     * Номер заметный: строка вроде 100 встречается в журнале и без конфликта.
     */
    @ParameterizedTest
    @EnumSource(names = {"ADMIT", "UPDATE"})
    void takenRecordBookIsNotLogged(BodyOperation operation, CapturedOutput output) {
        admit("Q5-A");

        MvcTestResult result = operation == BodyOperation.ADMIT
                ? post("/api/students", admitJson("Q5-A"))
                : put("/api/students/" + admit("200"), updateJson("Q5-A"));

        assertProblem(result, HttpStatus.CONFLICT);
        assertThat(output).doesNotContain("Q5-A");
    }

    // --- Документация API ---

    @Test
    void swaggerAndOpenApiAreAvailable() {
        assertThat(mvc.get().uri("/swagger-ui.html").exchange())
                .hasStatus(HttpStatus.FOUND).hasRedirectedUrl("/swagger-ui/index.html");
        assertThat(mvc.get().uri("/swagger-ui/index.html").exchange()).hasStatusOk();

        // Пути и коды ответов в описании проверяет OpenApiIT.
        assertThat(mvc.get().uri("/v3/api-docs").exchange()).hasStatusOk();
    }

    // --- Вспомогательные методы ---

    /** Ошибка в формате RFC 9457: нужный статус, тип application/problem+json, поля status, title, detail. */
    private static void assertProblem(MvcTestResult result, HttpStatus status) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
        assertThat(result).bodyJson().extractingPath("$.title").isNotNull();
        assertThat(result).bodyJson().extractingPath("$.detail").isNotNull();
    }

    private long admit(String recordBookNumber) {
        assertThat(post("/api/students", admitJson(recordBookNumber))).hasStatus(HttpStatus.CREATED);
        return jdbc.queryForObject("select id from students where record_book_number = ?", Long.class,
                recordBookNumber);
    }

    private MvcTestResult get(long id) {
        return mvc.get().uri("/api/students/{id}", id).exchange();
    }

    private MvcTestResult delete(long id) {
        return mvc.delete().uri("/api/students/{id}", id).exchange();
    }

    private MvcTestResult expel(long id) {
        return mvc.post().uri("/api/students/{id}/expel", id).exchange();
    }

    private MvcTestResult transfer(long id, int course) {
        return post("/api/students/" + id + "/transfer", transferJson(course));
    }

    private MvcTestResult post(String uri, String json) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private MvcTestResult put(String uri, String json) {
        return mvc.put().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private Map<String, Object> row(long id) {
        return jdbc.queryForMap("select * from students where id = ?", id);
    }

    private long count() {
        return jdbc.queryForObject("select count(*) from students", Long.class);
    }

    private static String admitJson(String recordBookNumber) {
        return """
                {"recordBookNumber": "%s", "lastName": "Иванов", "firstName": "Иван",
                 "middleName": "Иванович", "groupName": "ПИбд-41", "course": 4}
                """.formatted(recordBookNumber);
    }

    /** Тело, в котором поле field заменено JSON-значением value. */
    private static String withField(String json, String field, String value) {
        ObjectNode body = (ObjectNode) JSON.readTree(json);
        body.set(field, JSON.readTree(value));
        return JSON.writeValueAsString(body);
    }

    private static String transferJson(int course) {
        return "{\"course\": %d, \"groupName\": \"ПИбд-%d1\"}".formatted(course, course);
    }

    private static String updateJson(String recordBookNumber) {
        return """
                {"recordBookNumber": "%s", "lastName": "Петров", "firstName": "Пётр",
                 "middleName": null, "groupName": "ПИбд-42"}
                """.formatted(recordBookNumber);
    }
}
