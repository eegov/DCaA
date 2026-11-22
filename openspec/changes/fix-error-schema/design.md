# Design

## Context

Ошибки сервиса отдаёт `ApiExceptionHandler` в виде класса Spring `ProblemDetail`. Дополнительные свойства класс хранит
в поле `properties`, а Jackson при записи разворачивает их на верхний уровень тела. Поэтому ответ на некорректные поля
выглядит как `{"detail": ..., "instance": ..., "status": 400, "title": "Bad Request", "errors": {...}}`, а ответ
на нечисловой `{id}` такой же, только без `errors`. Поле `type` в обоих ответах отсутствует: при значении по умолчанию
`about:blank` Spring его не пишет.

springdoc 3.2.0 строит схему по полям Java-класса и о развороте ничего не знает. Все 14 ответов 400, 404 и 409
в `StudentController` объявлены как `@Schema(implementation = ProblemDetail.class)`, отсюда вложенный `properties`
в документе.

Mockito 5.23.0 (версию задаёт Spring Boot 4.1.2) включает inline mock maker. Без агента в сборке он подключает себя
к JVM сам, и JDK 25 об этом предупреждает. Версии `maven-dependency-plugin` (3.10.0), surefire и failsafe (3.5.6)
задаёт родительский POM Spring Boot, `argLine` нигде в сборке не определён.

## Goals / Non-Goals

**Goals:** документ описывает ошибку так, как её видит клиент, и `verify` падает, если схема и ответ разойдутся снова;
вывод `verify` без предупреждений JVM о подключении агента.

**Non-Goals:** менять тело ошибки или `ApiExceptionHandler`; объявлять `required` у полей схемы ошибки
(см. proposal.md, Out of scope).

## Decisions

- **Схему описывает отдельный record только для документации.** `ProblemDetailSchema` в пакете `error`
  с полями `type`, `title`, `status`, `detail`, `instance` и `Map<String, String> errors`, аннотация
  `@Schema(name = "ProblemDetail")`. Аннотации ответов в `StudentController` ссылаются на него вместо класса Spring.
  `type` и `instance` объявлены строками формата `uri-reference`: по RFC 9457 это ссылки, и сервис пишет
  в `instance` относительный путь (`/api/students`). Формат `uri`, который springdoc выводит из `java.net.URI`,
  требует абсолютного адреса, и Swagger UI рисовал пример `https://example.com/`.
  `Map<String, String>` springdoc описывает как объект с `additionalProperties` строкового типа, то есть ровно
  «имя поля → сообщение». В рантайме record не используется, обработчик по-прежнему возвращает `ProblemDetail`.
  Альтернативы:
  - `OpenApiCustomizer`, который правит готовую схему (удаляет `properties`, добавляет `errors`): описание ошибки
    ушло бы в код, который переписывает JSON-дерево, и его труднее прочитать, чем record с полями;
  - `SpringDocUtils.getConfig().replaceWithClass(ProblemDetail.class, ...)`: тот же record, но подмена глобальная
    и незаметная из контроллера;
  - отдавать record из обработчика вместо `ProblemDetail`: меняет рантайм ради документа и дублирует то,
    что Spring уже делает для стандартных ошибок MVC.
- **Имя схемы остаётся `ProblemDetail`** (решение пользователя: как назвать схему ошибки в документе? → оставить
  `ProblemDetail`). `$ref` у ответов не меняется, сценарий «Коды ответов операций» и текст требования тоже.
- **Проверка документа против ответа.** Кроме состава схемы, `OpenApiIT` отправляет `POST /api/students`
  с некорректными полями и проверяет, что каждый ключ верхнего уровня тела объявлен в схеме `ProblemDetail`.
  Так тест сверяет документ с сервисом, а не с самим собой, и ловит любое новое свойство, которое обработчик
  положит в ответ, а документ не опишет. Отдельно тест проверяет, что ни одна схема в `components.schemas`
  не содержит свойства `properties`: если springdoc где-то снова нарисует класс Spring, это будет видно.
- **Mockito агентом по разделу 0.3 его документации.** Цель `properties` у `maven-dependency-plugin` выставляет
  свойство `org.mockito:mockito-core:jar` с путём к jar, `argLine` у surefire и failsafe:
  `@{argLine} -javaagent:"${org.mockito:mockito-core:jar}"`. Кавычек в документации нет, они нужны для пути
  к `.m2` с пробелом. Пустое свойство `<argLine/>` в `<properties>` нужно, потому что без него surefire
  оставит `@{argLine}` как есть и форк JVM упадёт (там же в документации).
  Альтернатива `-XX:+EnableDynamicAgentLoading` прячет предупреждение, но оставляет самоподключение, которое
  Mockito называет временным, а сама опция по документации не стандартизована.
- **`-Xshare:off` в том же `argLine`** (решение пользователя: что делать с оставшейся строкой «Sharing is only supported
  for boot loader classes because bootstrap classpath has been appended»? → `-Xshare:off` в `argLine`).
  Пробный прогон с агентом убрал два предупреждения о самоподключении, а эта строка осталась. Её печатает HotSpot
  (`classLoaderExt.cpp`, `append_boot_classpath`), когда к bootstrap classpath добавляют jar в работающей JVM
  при включённом CDS-архиве. Mockito 5.23.0 делает это всегда, в том числе при `-javaagent`
  (`InlineDelegateByteBuddyMockMaker`, `appendToBootstrapClassLoaderSearch`), issue mockito#3111 открыт без ответа
  мейнтейнеров. `-Xshare:off` выключает CDS только в форках тестов: условие предупреждения больше не выполняется,
  цена в чуть более медленном старте форка. Альтернативы:
  - `-XX:-PrintWarnings`: глушит все предупреждения JVM в тестах, включая будущие полезные;
  - оставить строку: вывод `verify` по-прежнему не чистый.

## Risks / Trade-offs

- [Record повторяет поля `ProblemDetail` вручную] → если обработчик начнёт класть новое свойство, тест сверки
  с ответом на некорректные поля упадёт. Свойство, которое появится только в другой ошибке, эта проверка не увидит.
- [Путь к jar Mockito берётся из свойства, которое выставляет `maven-dependency-plugin`] → если цель `properties`
  не выполнится раньше тестов, `-javaagent` получит строку `${org.mockito:mockito-core:jar}` вместо пути, и `verify` упадёт сразу, а не молча.
