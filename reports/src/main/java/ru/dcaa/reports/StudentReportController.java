package ru.dcaa.reports;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Отчёт по студентам из общей БД. Только чтение: схему создаёт и записи меняет сервис студентов.
 * Объявлен только GET, на остальные методы Spring MVC отвечает 405.
 */
@RestController
@RequestMapping("/api/reports")
class StudentReportController {

    private final JdbcClient jdbc;

    StudentReportController(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Все студенты, включая отчисленных, в порядке создания: id выдаёт GENERATED ALWAYS AS IDENTITY. */
    @GetMapping("/students")
    List<StudentReportRow> students() {
        return jdbc.sql("""
                        SELECT id, record_book_number, last_name, first_name, middle_name, group_name, course, status
                        FROM students
                        ORDER BY id""")
                .query(StudentReportRow.class)
                .list();
    }

    /** Те же имена полей, что у StudentResponse сервиса студентов: JSON отчёта и списка студентов одной формы. */
    record StudentReportRow(
            Long id,
            String recordBookNumber,
            String lastName,
            String firstName,
            String middleName,
            String groupName,
            int course,
            String status) {
    }
}
