# Tasks

## 1. Строгие типы в теле запроса

- [ ] 1.1 Матрица типов в `StudentApiIT` (`@MethodSource`): каждое из пяти строковых полей получает `123`, `1.5`, `true`,
  `[]`, `{}` на приёме, редактировании и переводе (`groupName`); `course` получает `"3"`, `2.9`, `true` на приёме и переводе.
  Проверка: 400 с ProblemDetail, после приёма `count()` равен нулю, после редактирования и перевода `row(id)` равен строке
  до запроса. Матрица заменяет `nonIntegerCourseOnAdmitReturns400` и `nonIntegerCourseOnTransferReturns400`
- [ ] 1.2 Тест сценария «Отчество null»: приём и редактирование с `"middleName": null` проходят, в БД `middle_name` пустой
- [ ] 1.3 Матрица запущена до исправления через failsafe (`-Dit.test=StudentApiIT`) и падает на строковых полях;
  число упавших случаев записано в коммит теста
- [ ] 1.4 `JacksonConfiguration`: `JsonMapperBuilderCustomizer` с `CoercionAction.Fail` для `LogicalType.Textual`
  и входных форм `Integer`, `Float`, `Boolean`; комментарий у `allow-coercion-of-scalars` в `application.yaml`
  объясняет, почему строки настроены отдельно. Проверка: матрица из 1.1 и тест из 1.2 проходят
- [ ] 1.5 Тест сценариев «Нечисловой идентификатор» (400 и `application/problem+json` для `GET /api/students/abc`
  и `POST /api/students/abc/transfer`) и «Изменение неизвестного студента» (уже есть `modifyingUnknownStudentReturns404`)
- [ ] 1.6 Ручная проверка на сервисе, запущенном локально против Docker-базы: `POST /api/students` с `"firstName": 123`
  и с `"groupName": true` отвечает 400, `SELECT count(*) FROM students` в контейнере `db` не вырос; корректный приём отвечает 201

## 2. Коды ответов в OpenAPI

- [ ] 2.1 `OpenApiIT`: разбирает `/v3/api-docs`, сравнивает карту «метод и путь → коды» с таблицей сценария
  «Коды ответов операций» на равенство; у 201 приёма есть заголовок `Location` и схема студента; каждый 400, 404, 409
  описан `application/problem+json` со ссылкой на схему ProblemDetail. Тест запущен до исправления и падает
- [ ] 2.2 Аннотации `@ApiResponse` на всех операциях `StudentController` по таблице сценария. Проверка: `OpenApiIT` проходит
- [ ] 2.3 Ручная проверка: `/v3/api-docs` на запущенном сервисе показывает у `POST /api/students` коды 201, 400, 409,
  в Swagger UI у операции видны те же ответы, а Try it out с повторным номером зачётки возвращает 409

## 3. Документация

- [ ] 3.1 README: короткий сквозной пример через Swagger UI (принять студента, прочитать по `id`, перевести) с телами
  для Try it out; пример пройден на запущенном сервисе как написан

## 4. Проверка

- [ ] 4.1 `openspec validate fix-lab1-contract --strict` проходит
- [ ] 4.2 Ревью в чистом контексте (скилл `code-review`)
- [ ] 4.3 `./mvnw verify` проходит

## Workflow follow-up

- Архивировать изменение, влить `fix/lab1-contract` в dev через `git merge --no-ff` по разрешению пользователя.
- Тег пересдачи ставит пользователь.
