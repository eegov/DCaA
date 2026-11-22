# Tasks

## 1. Схема ошибки в OpenAPI

- [x] 1.1 `OpenApiIT`: схема `ProblemDetail` содержит на верхнем уровне ровно `type`, `title`, `status`, `detail`,
  `instance`, `errors`; `errors` описан объектом со строковыми `additionalProperties`; ни одна схема
  в `components.schemas` не содержит свойства `properties`; ответ на `POST /api/students` с некорректными полями
  (400) не содержит ключей верхнего уровня, которых нет в схеме. Тест запущен до исправления через failsafe
  (`-Dit.test=OpenApiIT`) и падает на `properties`; что упало, записано в коммит теста
- [x] 1.2 Record `ProblemDetailSchema` с `@Schema(name = "ProblemDetail")` в пакете `error`, все ответы 400, 404, 409
  в `StudentController` ссылаются на него. Проверка: `OpenApiIT` проходит, `$ref` у ответов по-прежнему
  `#/components/schemas/ProblemDetail`
- [x] 1.3 Ручная проверка: сервис из ветки на свободном порту против временного `docker run --rm postgres:18`;
  в `/v3/api-docs` схема `ProblemDetail` с полями из 1.1 и без `properties`, в Swagger UI пример ответа 400
  у `POST /api/students` показывает `errors` на верхнем уровне. Результат записать под задачей
  Проверено на Windows 11 (сервис из ветки на 8081, временный `postgres:18` на 55433): в `/v3/api-docs` схема
  `ProblemDetail` с полями `type`, `title`, `status`, `detail`, `instance`, `errors` (`additionalProperties`
  строкового типа), ни у одной схемы нет вложенного `properties`, все 14 ответов 4xx ссылаются на
  `#/components/schemas/ProblemDetail`. В Swagger UI пример ответов 400 и 409 у `POST /api/students` с `errors`
  на верхнем уровне. Фактический ответ на некорректные поля: `detail`, `instance`, `status`, `title`, `errors`
- [x] 1.4 Найдено при 1.3: Swagger UI показывал пример `instance` как `https://example.com/`, потому что поле
  было объявлено форматом `uri`, а сервис пишет относительный путь. `type` и `instance` в `ProblemDetailSchema`
  объявлены форматом `uri-reference`, `OpenApiIT` проверяет формат `instance`; на старом record проверка падает
  (`expected: "uri-reference" but was: "uri"`), после правки проходит, Swagger UI показывает `path/index.html`

## 2. Mockito агентом в сборке

- [x] 2.1 `pom.xml`: `maven-dependency-plugin` с целью `properties`, пустое свойство `<argLine/>`, у surefire и failsafe
  `<argLine>@{argLine} -javaagent:${org.mockito:mockito-core:jar}</argLine>` по разделу 0.3 javadoc `Mockito` 5.23.0.
  Проверка: в выводе `./mvnw verify` и в `target/*-reports` нет «Mockito is currently self-attaching»
  и «A Java agent has been loaded dynamically»
- [x] 2.2 `-Xshare:off` в `argLine` surefire и failsafe. Проверка: после `./mvnw clean verify` ни вывод,
  ни `target/*-reports` не содержат «Sharing is only supported for boot loader classes»

## 3. Проверка

- [x] 3.1 `openspec validate fix-error-schema --strict` проходит
- [x] 3.2 `./mvnw verify` проходит до ревью
- [x] 3.3 Ревью в чистом контексте (скилл `code-review`): раунды, пока в последнем нет blocker и major
- [x] 3.4 Схлопывание и проверка правок по нему (шаги 4-6 скилла `code-review`), затем повторный `./mvnw verify`
  проходит на итоговом коде ветки

## 4. Исправления по ревью, раунд 1 (`docs/reviews/fix-error-schema-mockito-agent.md`)

- [x] 4.1 Путь к агенту Mockito в `argLine` surefire и failsafe взят в кавычки: с jar в каталоге с пробелами
  (`-Dorg.mockito:mockito-core:jar=.../agent dir with space/...`) `./mvnw test` проходит, форк получает весь путь (п. 10)
- [x] 4.2 `design.md`, Risks: без цели `properties` в `-javaagent` попадает строка `${org.mockito:mockito-core:jar}`,
  а не пустой путь (п. 12)

## 5. Исправления по ревью, раунд 2

- [x] 5.1 `design.md`, Decisions: `argLine` записан с кавычками вокруг пути к агенту, как в `pom.xml` (п. 12)

## 6. Исправления по ревью, схлопывание

- [x] 6.1 Из `OpenApiIT.problemSchemaListsTopLevelFields` убран цикл по всем схемам `components.schemas` из задачи 1.1:
  класс Spring получает имя `ProblemDetail` и падает на проверке состава (п. 2)
- [x] 6.2 Формат `uri-reference` из задачи 1.4 снят: `type` и `instance` в `ProblemDetailSchema` строки без формата,
  проверка формата удалена; на сервисе `/v3/api-docs` не объявляет формат, Swagger UI показывает `"instance": "string"` (п. 3)
- [x] 6.3 Поле `paths` в `OpenApiIT` удалено, тест читает `apiDocs` (п. 4)
- [x] 6.4 Строка javadoc `StudentController` о схеме ошибки удалена (п. 5)

## 7. Исправления по ревью, проверка правок

- [x] 7.1 `design.md`, Decisions: проверка состава ловит класс Spring, когда на него ссылаются все ответы;
  при одной такой ссылке имя `ProblemDetail` остаётся за record и документ верен (п. 4)

## Workflow follow-up

- Архивировать изменение, влить `fix/error-schema-mockito-agent` в dev через `git merge --no-ff` по разрешению пользователя.
- Тег пересдачи ставит пользователь.
