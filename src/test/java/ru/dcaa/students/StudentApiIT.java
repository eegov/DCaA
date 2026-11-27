package ru.dcaa.students;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.core.json.JsonWriteFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Сценарии спецификаций student-records и service-runtime (документация API).
 * Тесты проверяют статус и тело ответа, а тесты изменяющих операций ещё и состояние БД.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class StudentApiIT {

    private static final JsonMapper JSON = JsonMapper.shared();

    /**
     * Пишет тела из withValue только ASCII-символами, остальное JSON-escape последовательностями. Иначе непарный
     * суррогат превращается в «?» ещё в тесте, когда MockMvc кодирует строку тела в UTF-8, и до сервиса не доходит.
     */
    private static final JsonMapper ASCII_JSON = JsonMapper.builder().enable(JsonWriteFeature.ESCAPE_NON_ASCII).build();

    /** Значение для withValue: поле убирается из тела. */
    private static final String ABSENT = null;

    /** Значения ровно предельной длины столбцов из 001-create-students.sql. */
    private static final String LONGEST_RECORD_BOOK = "1".repeat(20);
    private static final String LONGEST_NAME = "Я".repeat(100);
    private static final String LONGEST_GROUP = "Г".repeat(20);
    private static final Map<String, Object> LONGEST_ROW = Map.of(
            "record_book_number", LONGEST_RECORD_BOOK, "last_name", LONGEST_NAME, "first_name", LONGEST_NAME,
            "middle_name", LONGEST_NAME, "group_name", LONGEST_GROUP);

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

    @ParameterizedTest
    @ValueSource(ints = {1, 6})
    void admitAcceptsBoundaryCourseAndLongestValues(int course) {
        MvcTestResult result = post("/api/students", longestPersonalDataJson(course));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertLongestInBody(result);
        assertThat(result).bodyJson().extractingPath("$.course").isEqualTo(course);
        assertThat(row(1)).containsAllEntriesOf(LONGEST_ROW).containsEntry("course", course);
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
    void updateAcceptsLongestValues() {
        long id = admit("100");

        MvcTestResult result = put("/api/students/" + id, longestPersonalDataJson(null));

        assertThat(result).hasStatusOk();
        assertLongestInBody(result);
        assertThat(row(id)).containsAllEntriesOf(LONGEST_ROW);
    }

    @Test
    void updateWithoutMiddleNameClearsIt() {
        long id = admit("100");

        MvcTestResult result = put("/api/students/" + id, withValue(updateJson("101"), "middleName", ABSENT));

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.middleName").isNull();
        assertThat(row(id)).containsEntry("middle_name", null);
    }

    @Test
    void updateWithSeveralInvalidFieldsListsThemAll() {
        long id = admit("100");
        Map<String, Object> before = row(id);
        String json = withValue(withValue(updateJson("101"), "lastName", "\"\""), "groupName", "\"\"");

        MvcTestResult result = put("/api/students/" + id, json);

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors").asMap().containsOnlyKeys("lastName", "groupName");
        assertThat(row(id)).isEqualTo(before);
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

    @ParameterizedTest
    @ValueSource(ints = {1, 6})
    void transferAcceptsBoundaryCourseAndLongestGroup(int course) {
        long id = admit("100");
        String json = JSON.writeValueAsString(Map.of("course", course, "groupName", LONGEST_GROUP));

        MvcTestResult result = post("/api/students/" + id + "/transfer", json);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.course").isEqualTo(course);
        assertThat(result).bodyJson().extractingPath("$.groupName").isEqualTo(LONGEST_GROUP);
        assertThat(row(id)).containsEntry("course", course).containsEntry("group_name", LONGEST_GROUP);
    }

    @Test
    void transferWithSeveralInvalidFieldsListsThemAll() {
        long id = admit("100");
        Map<String, Object> before = row(id);

        MvcTestResult result = post("/api/students/" + id + "/transfer", "{\"course\": 7, \"groupName\": \"\"}");

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors").asMap().containsOnlyKeys("course", "groupName");
        assertThat(row(id)).isEqualTo(before);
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

    @ParameterizedTest
    @EnumSource(BodyOperation.class)
    void unknownFieldReturns400AndChangesNothing(BodyOperation operation) {
        assertBodyRejected(operation, json -> withValue(json, "extra", "1"));
    }

    /**
     * Сценарии «Некорректные поля» приёма, редактирования и перевода: каждое поле получает каждый класс
     * некорректного значения на каждой операции, где это поле есть. Ответ перечисляет ровно это поле.
     */
    static Stream<Arguments> invalidFieldValues() {
        String longRecordBookOrGroup = "\"" + "1".repeat(21) + "\"";
        String longName = "\"" + "Я".repeat(101) + "\"";
        // JSON-escape, а не символы в исходнике: так в файле нет ни NUL, ни невидимых пробелов.
        String unicodeBlanks = "\"\\u00a0\\u2003\\u3000\"";
        String withNul = "\"A\\u0000B\"";
        String separators = "\"\\u001c\\u001f\"";
        String loneSurrogate = "\"A\\ud800B\"";
        String elevenEmoji = "\"" + "\\ud83d\\ude00".repeat(11) + "\"";
        Stream.Builder<Arguments> rows = Stream.builder();
        for (BodyOperation operation : List.of(BodyOperation.ADMIT, BodyOperation.UPDATE)) {
            for (String field : List.of("recordBookNumber", "lastName", "firstName", "groupName")) {
                rows.add(Arguments.of(operation, field, "нет поля", ABSENT));
                rows.add(Arguments.of(operation, field, "null", "null"));
                rows.add(Arguments.of(operation, field, "пустая строка", "\"\""));
                rows.add(Arguments.of(operation, field, "пробелы", "\"   \""));
                rows.add(Arguments.of(operation, field, "пробелы Unicode", unicodeBlanks));
                rows.add(Arguments.of(operation, field, "разделители", separators));
            }
            for (String field : List.of("recordBookNumber", "lastName", "firstName", "middleName", "groupName")) {
                rows.add(Arguments.of(operation, field, "NUL", withNul));
                rows.add(Arguments.of(operation, field, "непарный суррогат", loneSurrogate));
            }
            rows.add(Arguments.of(operation, "groupName", "11 эмодзи", elevenEmoji));
            rows.add(Arguments.of(operation, "recordBookNumber", "21 символ", longRecordBookOrGroup));
            rows.add(Arguments.of(operation, "groupName", "21 символ", longRecordBookOrGroup));
            for (String field : List.of("lastName", "firstName", "middleName")) {
                rows.add(Arguments.of(operation, field, "101 символ", longName));
            }
        }
        for (BodyOperation operation : List.of(BodyOperation.ADMIT, BodyOperation.TRANSFER)) {
            rows.add(Arguments.of(operation, "course", "нет поля", ABSENT));
            rows.add(Arguments.of(operation, "course", "null", "null"));
            for (String course : List.of("0", "-1", "7")) {
                rows.add(Arguments.of(operation, "course", course, course));
            }
        }
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "нет поля", ABSENT));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "null", "null"));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "пустая строка", "\"\""));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "пробелы", "\"   \""));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "пробелы Unicode", unicodeBlanks));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "разделители", separators));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "NUL", withNul));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "непарный суррогат", loneSurrogate));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "11 эмодзи", elevenEmoji));
        rows.add(Arguments.of(BodyOperation.TRANSFER, "groupName", "21 символ", longRecordBookOrGroup));
        return rows.build();
    }

    @ParameterizedTest(name = "{0}: {1} = {2}")
    @MethodSource("invalidFieldValues")
    void invalidFieldReturns400ListsItAndChangesNothing(BodyOperation operation, String field, String label,
                                                        String value) {
        MvcTestResult result = assertBodyRejected(operation, json -> withValue(json, field, value));

        assertThat(result).bodyJson().extractingPath("$.errors").asMap().containsOnlyKeys(field);
    }

    @Test
    void emptyAdmitBodyListsEveryRequiredField() {
        MvcTestResult result = post("/api/students", "{}");

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors").asMap()
                .containsOnlyKeys("recordBookNumber", "lastName", "firstName", "groupName", "course");
        assertThat(count()).isZero();
    }

    @Test
    void admitWithOnlyCourseListsMissingPersonalData() {
        MvcTestResult result = post("/api/students", "{\"course\": 4}");

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors").asMap()
                .containsOnlyKeys("recordBookNumber", "lastName", "firstName", "groupName");
        assertThat(count()).isZero();
    }

    /**
     * Сценарии «Текстовое поле не строкой» и «Курс не целым числом»: каждое поле тела получает каждое значение
     * чужого типа на каждой операции, где это поле есть.
     */
    static Stream<Arguments> valuesOfAnotherType() {
        List<String> notStrings = List.of("123", "1.5", "true", "[]", "{}");
        List<String> notIntegers = List.of("\"3\"", "2.9", "true", "[]", "{}");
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
        assertBodyRejected(operation, json -> withValue(json, field, value));
    }

    @Test
    void admitWithoutMiddleNameIsAccepted() {
        MvcTestResult result = post("/api/students", withValue(admitJson("100"), "middleName", ABSENT));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.middleName").isNull();
        assertThat(row(1)).containsEntry("middle_name", null);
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

    /**
     * Отправляет корректное тело операции, испорченное change, и проверяет 400 и то, что строка в БД
     * не создана (приём) или осталась прежней (редактирование и перевод студента на курсе 4).
     */
    private MvcTestResult assertBodyRejected(BodyOperation operation, UnaryOperator<String> change) {
        if (operation == BodyOperation.ADMIT) {
            MvcTestResult result = post("/api/students", change.apply(admitJson("100")));
            assertProblem(result, HttpStatus.BAD_REQUEST);
            assertThat(count()).isZero();
            return result;
        }
        long id = admit("100");
        Map<String, Object> before = row(id);

        MvcTestResult result = operation == BodyOperation.UPDATE
                ? put("/api/students/" + id, change.apply(updateJson("101")))
                : post("/api/students/" + id + "/transfer", change.apply(transferJson(3)));

        assertProblem(result, HttpStatus.BAD_REQUEST);
        assertThat(row(id)).isEqualTo(before);
        return result;
    }

    /** Тело, в котором поле field заменено JSON-значением value, а при value == ABSENT удалено. */
    private static String withValue(String json, String field, String value) {
        ObjectNode body = (ObjectNode) JSON.readTree(json);
        if (value == ABSENT) {
            body.remove(field);
        } else {
            body.set(field, JSON.readTree(value));
        }
        return ASCII_JSON.writeValueAsString(body);
    }

    /** Ответ отдаёт те же значения предельной длины, что сохранены в БД. */
    private static void assertLongestInBody(MvcTestResult result) {
        assertThat(result).bodyJson().extractingPath("$.recordBookNumber").isEqualTo(LONGEST_RECORD_BOOK);
        assertThat(result).bodyJson().extractingPath("$.lastName").isEqualTo(LONGEST_NAME);
        assertThat(result).bodyJson().extractingPath("$.firstName").isEqualTo(LONGEST_NAME);
        assertThat(result).bodyJson().extractingPath("$.middleName").isEqualTo(LONGEST_NAME);
        assertThat(result).bodyJson().extractingPath("$.groupName").isEqualTo(LONGEST_GROUP);
    }

    /** Данные студента ровно предельной длины столбцов; course добавляется, если не null (приём). */
    private static String longestPersonalDataJson(Integer course) {
        Map<String, Object> body = new LinkedHashMap<>(Map.of(
                "recordBookNumber", LONGEST_RECORD_BOOK, "lastName", LONGEST_NAME, "firstName", LONGEST_NAME,
                "middleName", LONGEST_NAME, "groupName", LONGEST_GROUP));
        if (course != null) {
            body.put("course", course);
        }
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
