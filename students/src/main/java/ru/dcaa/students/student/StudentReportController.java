package ru.dcaa.students.student;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Arrays;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import ru.dcaa.students.error.ProblemDetailSchema;

/**
 * Отчёт сервис студентов не строит сам, а получает у сервиса отчётов через RestTemplate.
 * Сбои вызова (RestClientException) переводит в 502 и 504 ApiExceptionHandler.
 */
@RestController
@RequestMapping("/api/students")
@Tag(name = "Студенты")
class StudentReportController {

    private static final String PROBLEM = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    private final RestTemplate reports;

    StudentReportController(RestTemplate reports) {
        this.reports = reports;
    }

    @GetMapping("/report")
    @Operation(summary = "Отчёт: список студентов, полученный у сервиса отчётов")
    @ApiResponse(responseCode = "200", description = "Список студентов в порядке приёма")
    @ApiResponse(responseCode = "502", description = "Сервис отчётов недоступен или ответил ошибкой",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "504", description = "Сервис отчётов не ответил вовремя",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    List<StudentResponse> report() {
        StudentResponse[] students = reports.getForObject("/api/reports/students", StudentResponse[].class);
        // Пустое тело, null, [null] и запись без полей Jackson разбирает без ошибки, но списком студентов они не являются.
        if (students == null || !Arrays.stream(students).allMatch(StudentReportController::isStudent)) {
            throw new RestClientException("Сервис отчётов вернул не список студентов");
        }
        return List.of(students);
    }

    /** Все поля, которые в таблице NOT NULL; отчество необязательное. Запись без курса Jackson сам не разбирает. */
    private static boolean isStudent(StudentResponse student) {
        return student != null && student.id() != null && student.recordBookNumber() != null
                && student.lastName() != null && student.firstName() != null && student.groupName() != null
                && student.course() > 0 && student.status() != null;
    }
}
