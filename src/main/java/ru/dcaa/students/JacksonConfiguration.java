package ru.dcaa.students;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

/**
 * Строгий разбор текстовых полей: число, дробь или boolean в строковом поле дают 400, а не строку "123".
 * {@code allow-coercion-of-scalars: false} в application.yaml действует только на числа, boolean и даты,
 * а для текста Jackson по умолчанию переводит любое скалярное значение в строку. Свойства для этой настройки
 * в Spring Boot нет, поэтому она задаётся здесь, для всего JsonMapper, которым MVC читает тело запроса.
 */
@Configuration(proxyBeanMethods = false)
class JacksonConfiguration {

    @Bean
    JsonMapperBuilderCustomizer strictTextualFields() {
        return builder -> builder.withCoercionConfig(LogicalType.Textual, config -> config
                .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail));
    }
}
