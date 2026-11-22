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
- [ ] 1.3 Ручная проверка: сервис из ветки на свободном порту против временного `docker run --rm postgres:18`;
  в `/v3/api-docs` схема `ProblemDetail` с полями из 1.1 и без `properties`, в Swagger UI пример ответа 400
  у `POST /api/students` показывает `errors` на верхнем уровне. Результат записать под задачей

## 2. Mockito агентом в сборке

- [x] 2.1 `pom.xml`: `maven-dependency-plugin` с целью `properties`, пустое свойство `<argLine/>`, у surefire и failsafe
  `<argLine>@{argLine} -javaagent:${org.mockito:mockito-core:jar}</argLine>` по разделу 0.3 javadoc `Mockito` 5.23.0.
  Проверка: в выводе `./mvnw verify` и в `target/*-reports` нет «Mockito is currently self-attaching»
  и «A Java agent has been loaded dynamically»
- [x] 2.2 `-Xshare:off` в `argLine` surefire и failsafe. Проверка: после `./mvnw clean verify` ни вывод,
  ни `target/*-reports` не содержат «Sharing is only supported for boot loader classes»

## 3. Проверка

- [ ] 3.1 `openspec validate fix-error-schema --strict` проходит
- [ ] 3.2 `./mvnw verify` проходит до ревью
- [ ] 3.3 Ревью в чистом контексте (скилл `code-review`): раунды, пока в последнем нет blocker и major
- [ ] 3.4 Схлопывание и проверка правок по нему (шаги 4-6 скилла `code-review`), затем повторный `./mvnw verify`
  проходит на итоговом коде ветки

## Workflow follow-up

- Архивировать изменение, влить `fix/error-schema-mockito-agent` в dev через `git merge --no-ff` по разрешению пользователя.
- Тег пересдачи ставит пользователь.
