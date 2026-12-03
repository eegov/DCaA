package ru.dcaa.reports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Сценарии спецификации student-reports на схеме из changelog сервиса студентов, записи тест вставляет SQL-ом.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
class ReportApiIT {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void cleanTable() {
        jdbc.execute("TRUNCATE students RESTART IDENTITY");
    }

    @Test
    void reportListsAllStudentsInCreationOrderWithAllFields() {
        insert("200", "Петрова", "Анна", "Сергеевна", "ИВТ-21", 3, "EXPELLED");
        insert("100", "Иванов", "Иван", null, "ИВТ-11", 1, "ACTIVE");

        MvcTestResult result = mvc.get().uri("/api/reports/students").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().isStrictlyEqualTo("""
                [
                  {"id": 1, "recordBookNumber": "200", "lastName": "Петрова", "firstName": "Анна",
                   "middleName": "Сергеевна", "groupName": "ИВТ-21", "course": 3, "status": "EXPELLED"},
                  {"id": 2, "recordBookNumber": "100", "lastName": "Иванов", "firstName": "Иван",
                   "middleName": null, "groupName": "ИВТ-11", "course": 1, "status": "ACTIVE"}
                ]""");
    }

    @Test
    void emptyTableGivesEmptyList() {
        MvcTestResult result = mvc.get().uri("/api/reports/students").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().isStrictlyEqualTo("[]");
    }

    /** Запись и смену статуса делает SQL вместо сервиса студентов: отчёт читает БД при каждом запросе. */
    @Test
    void changesAreVisibleWithoutRestart() {
        insert("100", "Иванов", "Иван", null, "ИВТ-11", 1, "ACTIVE");
        assertThat(mvc.get().uri("/api/reports/students").exchange()).bodyJson().extractingPath("$.length()").isEqualTo(1);

        insert("200", "Петрова", "Анна", null, "ИВТ-21", 3, "ACTIVE");
        jdbc.update("UPDATE students SET status = 'EXPELLED' WHERE record_book_number = '100'");

        MvcTestResult result = mvc.get().uri("/api/reports/students").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$[*].recordBookNumber").isEqualTo(List.of("100", "200"));
        assertThat(result).bodyJson().extractingPath("$[0].status").isEqualTo("EXPELLED");
    }

    @Test
    void serviceStartLeavesOnlyStudentsSchema() {
        var tables = jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'public'", String.class);

        assertThat(tables).containsExactlyInAnyOrder("students", "databasechangelog", "databasechangeloglock");
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PUT", "DELETE"})
    void modifyingRequestIsRejectedAndChangesNothing(String method) {
        insert("100", "Иванов", "Иван", null, "ИВТ-11", 1, "ACTIVE");
        List<Map<String, Object>> before = jdbc.queryForList("SELECT * FROM students ORDER BY id");

        MvcTestResult result = mvc.perform(request(HttpMethod.valueOf(method), "/api/reports/students")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"recordBookNumber\": \"300\"}"));

        assertThat(result).hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(result).headers().hasValue("Content-Type", MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(405);
        assertThat(jdbc.queryForList("SELECT * FROM students ORDER BY id")).isEqualTo(before);
    }

    private void insert(String recordBook, String lastName, String firstName, String middleName,
                        String group, int course, String status) {
        jdbc.update("""
                INSERT INTO students (record_book_number, last_name, first_name, middle_name, group_name, course, status)
                VALUES (?, ?, ?, ?, ?, ?, ?)""", recordBook, lastName, firstName, middleName, group, course, status);
    }
}
