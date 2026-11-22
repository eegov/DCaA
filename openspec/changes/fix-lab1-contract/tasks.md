# Tasks

## 1. Строгие типы в теле запроса

- [x] 1.1 Матрица типов в `StudentApiIT` (`@MethodSource`): каждое из пяти строковых полей получает `123`, `1.5`, `true`,
  `[]`, `{}` на приёме, редактировании и переводе (`groupName`); `course` получает `"3"`, `2.9`, `true` на приёме и переводе.
  Проверка: 400 с ProblemDetail, после приёма `count()` равен нулю, после редактирования и перевода `row(id)` равен строке
  до запроса. Матрица заменяет `nonIntegerCourseOnAdmitReturns400` и `nonIntegerCourseOnTransferReturns400`
- [x] 1.2 Тест сценария «Отчество null»: приём и редактирование с `"middleName": null` проходят, в БД `middle_name` пустой
- [x] 1.3 Матрица запущена до исправления через failsafe (`-Dit.test=StudentApiIT`) и падает на строковых полях;
  число упавших случаев записано в коммит теста
- [x] 1.4 `JacksonConfiguration`: `JsonMapperBuilderCustomizer` с `CoercionAction.Fail` для `LogicalType.Textual`
  и входных форм `Integer`, `Float`, `Boolean`; комментарий у `allow-coercion-of-scalars` в `application.yaml`
  объясняет, почему строки настроены отдельно. Проверка: матрица из 1.1 и тест из 1.2 проходят
- [x] 1.5 Тест сценариев «Нечисловой идентификатор» (400 и `application/problem+json` для `GET /api/students/abc`
  и `POST /api/students/abc/transfer`) и «Изменение неизвестного студента» (уже есть `modifyingUnknownStudentReturns404`)
- [x] 1.6 Ручная проверка на сервисе, запущенном локально против Docker-базы: `POST /api/students` с `"firstName": 123`
  и с `"groupName": true` отвечает 400, `SELECT count(*) FROM students` в контейнере `db` не вырос; корректный приём отвечает 201
  Проверено на Windows 11 (сервис из ветки на 8081, временный `postgres:18` на 55433): оба запроса 400
  `application/problem+json`, `count(*)` остался 0, корректный приём 201 с `Location`

## 2. Коды ответов в OpenAPI

- [x] 2.1 `OpenApiIT`: разбирает `/v3/api-docs`, сравнивает карту «метод и путь → коды» с таблицей сценария
  «Коды ответов операций» на равенство; у 201 приёма есть заголовок `Location` и схема студента; каждый 400, 404, 409
  описан `application/problem+json` со ссылкой на схему ProblemDetail. Тест запущен до исправления и падает
- [x] 2.2 Аннотации `@ApiResponse` на всех операциях `StudentController` по таблице сценария. Проверка: `OpenApiIT` проходит
- [x] 2.3 Ручная проверка: `/v3/api-docs` на запущенном сервисе показывает у `POST /api/students` коды 201, 400, 409,
  в Swagger UI у операции видны те же ответы, а Try it out с повторным номером зачётки возвращает 409
  Проверено там же: у всех семи операций в `/v3/api-docs` коды из таблицы, успех `application/json`,
  ошибки `application/problem+json`; в Swagger UI первый Execute 201, повторный 409

## 3. Тест гонки редактирования и отчисления

- [x] 3.1 `ConcurrentExpelIT`: шпион `StudentRepository` останавливает `StudentService.update` после чтения записи,
  отчисление идёт в другом потоке, редактирование отпускается, когда отчисление завершилось или ждёт блокировку
  (`pg_stat_activity`); итоговый `status` в БД `EXPELLED`. Проверка: тест проходит с блокировкой
- [x] 3.2 Временно, локально и без коммита убрать `@Lock` у `findForUpdateById`: тест падает со статусом `ACTIVE`;
  вернуть `@Lock` (`git diff` пустой по `StudentRepository.java`), результат обоих прогонов записать в коммит теста

## 4. Документация

- [x] 4.1 README: короткий сквозной пример через Swagger UI (принять студента, прочитать по `id`, перевести) с телами
  для Try it out; пример пройден на запущенном сервисе как написан
  Проверено там же в Swagger UI: 201 и 409 при повторе, 200 на чтение, 200 на перевод и 409 при повторе,
  400 на имя числом

## 5. Проверка

- [x] 5.1 `openspec validate fix-lab1-contract --strict` проходит
- [x] 5.2 `./mvnw verify` проходит до ревью
- [x] 5.3 Ревью в чистом контексте (скилл `code-review`): правки по каждому раунду проверяет следующий раунд ревьюера,
  а не автор; раунды идут, пока в последнем нет blocker и major
- [x] 5.4 Проход схлопывания после последнего раунда, правки по нему записаны в отчёт и `tasks.md`,
  затем повторный `./mvnw verify` проходит на итоговом коде ветки

## 6. Исправления по ревью, раунд 1 (`docs/reviews/fix-lab1-contract.md`)

- [x] 6.1 `nullMiddleNameIsAccepted` проверяет `middleName: null` в теле ответа, `nonNumericIdReturns400` проверяет,
  что запись в БД не изменилась, `ConcurrentExpelIT` проверяет результаты редактирования и отчисления (п. 2)
- [x] 6.2 `OpenApiIT.everySuccessWithBodyIsStudentJson`: каждый успешный ответ с телом описан `application/json`
  со схемой `StudentResponse` (п. 2)
- [x] 6.3 Из `swaggerAndOpenApiAreAvailable` убрана проверка путей, её перекрывает `OpenApiIT` (п. 5)
- [x] 6.4 `ConcurrentExpelIT` падает, если редактирование не дождалось сигнала теста; без `@Lock` тест по-прежнему
  падает со статусом `ACTIVE` (п. 10)
- [x] 6.5 Из `design.md` убран пункт о ручной проверке на машине автора (п. 12)

## 7. Исправления по ревью, раунд 2

- [x] 7.1 `updateChangesPersonalDataAndGroup` проверяет `middleName: null` в теле ответа, `modifyingUnknownStudentReturns404`
  проверяет, что строка существующего студента не изменилась (п. 2)
- [x] 7.2 `OpenApiIT`: массив студентов ожидается только у `GET /api/students`, обход ответов собран в `responses()`;
  `JsonMapper.shared()` в обоих тестах (п. 2, 5)

## 8. Исправления по ревью, схлопывание

- [x] 8.1 Тело перевода в `StudentApiIT` строит один `transferJson(int course)`, константа `TRANSFER_JSON` удалена (п. 1)
- [x] 8.2 Javadoc `withField` и `OpenApiIT.responses()` описывают то, что код делает; повтор комментария
  в `ConcurrentExpelIT` удалён (п. 2, 3, 4)

## Workflow follow-up

- Архивировать изменение, влить `fix/lab1-contract` в dev через `git merge --no-ff` по разрешению пользователя.
- Тег пересдачи ставит пользователь.
