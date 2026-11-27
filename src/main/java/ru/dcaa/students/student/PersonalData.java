package ru.dcaa.students.student;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Данные студента, которые задаются при приёме и меняются редактированием.
 * Длины совпадают со столбцами таблицы students (001-create-students.sql); @Size считает их в единицах UTF-16.
 */
record PersonalData(
        @Schema(example = "20231234") @NotBlank @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 20)
        String recordBookNumber,
        @Schema(example = "Иванов") @NotBlank @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 100)
        String lastName,
        @Schema(example = "Иван") @NotBlank @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 100)
        String firstName,
        @Schema(example = "Иванович") @Pattern(regexp = STORABLE_TEXT, message = NOT_STORABLE) @Size(max = 100)
        String middleName,
        @Schema(example = "ПИбд-41") @NotBlank @Pattern(regexp = TEXT, message = NO_TEXT) @Size(max = 20)
        String groupName) {

    /** Символ, который PostgreSQL хранит как есть: не NUL (его текст не хранит) и не непарный суррогат (станет «?»). */
    private static final String STORABLE = "[^\\x00\\p{Cs}]";

    /** Строка только из таких символов, в том числе пустая: для необязательного отчества. */
    static final String STORABLE_TEXT = STORABLE + "*";
    static final String NOT_STORABLE = "must not contain NUL or unpaired surrogates";

    /**
     * Хранимая строка, где есть символ, не пробельный ни по Unicode ((?U)\s, в том числе U+00A0), ни по Java.
     * @NotBlank рядом нужен ради null и пробелов по Java; неразрывные пробелы он пропускает, их ловит это правило.
     */
    static final String TEXT = "(?U)" + STORABLE + "*[^\\s\\p{javaWhitespace}\\x00\\p{Cs}]" + STORABLE + "*";
    static final String NO_TEXT = "must contain visible text without NUL or unpaired surrogates";
}
