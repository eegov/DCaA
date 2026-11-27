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
        @Schema(example = "20231234") @NotNull @Pattern(regexp = HAS_TEXT, message = NO_TEXT)
        @Pattern(regexp = NO_NUL, message = HAS_NUL) @Size(max = 20) String recordBookNumber,
        @Schema(example = "Иванов") @NotNull @Pattern(regexp = HAS_TEXT, message = NO_TEXT)
        @Pattern(regexp = NO_NUL, message = HAS_NUL) @Size(max = 100) String lastName,
        @Schema(example = "Иван") @NotNull @Pattern(regexp = HAS_TEXT, message = NO_TEXT)
        @Pattern(regexp = NO_NUL, message = HAS_NUL) @Size(max = 100) String firstName,
        @Schema(example = "Иванович")
        @Pattern(regexp = NO_NUL, message = HAS_NUL) @Size(max = 100) String middleName,
        @Schema(example = "ПИбд-41") @NotNull @Pattern(regexp = HAS_TEXT, message = NO_TEXT)
        @Pattern(regexp = NO_NUL, message = HAS_NUL) @Size(max = 20) String groupName) {

    /**
     * Хотя бы один не пробельный символ Unicode. @NotBlank считает пробелами только символы до U+0020
     * и пропускает строку из неразрывных пробелов. (?U) включает классы Unicode, (?s) пускает перевод строки в «.».
     */
    static final String HAS_TEXT = "(?Us).*\\S.*";
    static final String NO_TEXT = "must not be blank";

    /** PostgreSQL не хранит U+0000 в тексте: без этого правила такая строка давала 500 при записи. */
    static final String NO_NUL = "[^\\x00]*";
    static final String HAS_NUL = "must not contain NUL (U+0000)";
}
