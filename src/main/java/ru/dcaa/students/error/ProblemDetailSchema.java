package ru.dcaa.students.error;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/**
 * Тело ошибки для описания OpenAPI, в рантайме не используется. Обработчики отдают ProblemDetail, и Jackson пишет
 * его дополнительные свойства на верхний уровень тела, а springdoc по полям класса рисует их вложенным объектом
 * properties. Этот record описывает тело так, как его получает клиент. type и instance по RFC 9457 это ссылки,
 * сервис пишет в instance относительный путь, поэтому формат uri-reference, а не uri.
 */
@Schema(name = "ProblemDetail", description = "Ошибка в формате RFC 9457")
public record ProblemDetailSchema(
        @Schema(format = "uri-reference", description = "Тип ошибки; при значении about:blank сервис поле не пишет")
        String type,
        String title,
        int status,
        String detail,
        @Schema(format = "uri-reference", description = "Путь запроса") String instance,
        @Schema(description = "Только у ошибки проверки полей: имя поля запроса и сообщение")
        Map<String, String> errors) {
}
