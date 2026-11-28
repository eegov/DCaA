package ru.dcaa.students.student;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Данные студента, которые задаются при приёме и меняются редактированием.
 * Длины совпадают со столбцами таблицы students (001-create-students.sql); @Size считает их в единицах UTF-16.
 */
record PersonalData(
        @Schema(example = "20231234") @NotNull @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 20)
        String recordBookNumber,
        @Schema(example = "Иванов") @NotNull @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 100)
        String lastName,
        @Schema(example = "Иван") @NotNull @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 100)
        String firstName,
        @Schema(example = "Иванович") @Pattern(regexp = STORABLE_TEXT, message = NOT_STORABLE) @Size(max = 100)
        String middleName,
        @Schema(example = "ПИбд-41") @NotNull @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 20)
        String groupName) {

    /** Символ, который PostgreSQL хранит как есть: не NUL (его текст не хранит) и не непарный суррогат (станет «?»). */
    private static final String STORABLE = "[^\\x00\\p{Cs}]";

    private static final String STORABLE_TEXT = STORABLE + "*";
    private static final String NOT_STORABLE = "must not contain NUL or unpaired surrogates";

    /**
     * Хранимая строка с хотя бы одним символом, не пробельным ни по Unicode ((?U)\s, в том числе U+00A0),
     * ни по Java (\p{javaWhitespace}, в том числе U+001C-U+001F). Пустую строку тоже отклоняет.
     */
    static final String TEXT = "(?U)" + STORABLE + "*[^\\s\\p{javaWhitespace}\\x00\\p{Cs}]" + STORABLE + "*";
    static final String NO_TEXT = "must contain visible text without NUL or unpaired surrogates";
}
