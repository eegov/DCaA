package ru.dcaa.students.student;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;
import ru.dcaa.students.error.ProblemDetailSchema;

/**
 * Коды ответов в аннотациях повторяют сценарии student-records, OpenApiIT сверяет их с таблицей из service-runtime.
 * Ошибки описаны схемой ProblemDetailSchema: так тело ошибки из ApiExceptionHandler видит клиент.
 */
@RestController
@RequestMapping("/api/students")
@Tag(name = "Студенты")
class StudentController {

    private static final String PROBLEM = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    private final StudentService service;

    StudentController(StudentService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Принять студента")
    @ApiResponse(responseCode = "201", description = "Студент принят",
            headers = @Header(name = "Location", description = "Адрес новой записи", schema = @Schema(type = "string")))
    @ApiResponse(responseCode = "400", description = "Некорректные поля или значение другого типа",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "409", description = "Номер зачётки занят",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    ResponseEntity<StudentResponse> admit(@Valid @RequestBody AdmitStudentRequest request,
                                          UriComponentsBuilder uri) {
        Student student = service.admit(request);
        return ResponseEntity
                .created(uri.path("/api/students/{id}").buildAndExpand(student.getId()).toUri())
                .body(StudentResponse.from(student));
    }

    @GetMapping
    @Operation(summary = "Список всех студентов в порядке приёма")
    List<StudentResponse> findAll() {
        return service.findAll().stream().map(StudentResponse::from).toList();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Студент по идентификатору")
    @ApiResponse(responseCode = "200", description = "Студент")
    @ApiResponse(responseCode = "400", description = "Идентификатор не целое число",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "404", description = "Студента нет",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    StudentResponse get(@PathVariable long id) {
        return StudentResponse.from(service.get(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Изменить номер зачётки, ФИО и группу")
    @ApiResponse(responseCode = "200", description = "Данные изменены")
    @ApiResponse(responseCode = "400", description = "Некорректные поля, лишнее поле или идентификатор не целое число",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "404", description = "Студента нет",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "409", description = "Студент отчислен или номер зачётки занят",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    StudentResponse update(@PathVariable long id, @Valid @RequestBody PersonalData request) {
        return StudentResponse.from(service.update(id, request));
    }

    @PostMapping("/{id}/transfer")
    @Operation(summary = "Перевести на курс")
    @ApiResponse(responseCode = "200", description = "Студент переведён")
    @ApiResponse(responseCode = "400", description = "Некорректные поля или идентификатор не целое число",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "404", description = "Студента нет",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "409", description = "Студент отчислен или уже учится на этом курсе",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    StudentResponse transfer(@PathVariable long id, @Valid @RequestBody TransferStudentRequest request) {
        return StudentResponse.from(service.transfer(id, request));
    }

    @PostMapping("/{id}/expel")
    @Operation(summary = "Отчислить (запись сохраняется)")
    @ApiResponse(responseCode = "200", description = "Студент отчислен, в том числе повторно")
    @ApiResponse(responseCode = "400", description = "Идентификатор не целое число",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "404", description = "Студента нет",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    StudentResponse expel(@PathVariable long id) {
        return StudentResponse.from(service.expel(id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить запись")
    @ApiResponse(responseCode = "204", description = "Запись удалена")
    @ApiResponse(responseCode = "400", description = "Идентификатор не целое число",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    @ApiResponse(responseCode = "404", description = "Студента нет",
            content = @Content(mediaType = PROBLEM, schema = @Schema(implementation = ProblemDetailSchema.class)))
    void delete(@PathVariable long id) {
        service.delete(id);
    }
}
