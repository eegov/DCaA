# Spec Delta

## MODIFIED Requirements

### Requirement: Схема через миграции
Сервис студентов SHALL создавать схему БД миграциями Liquibase при старте. В БД ровно одна предметная таблица `students`,
кроме служебных таблиц Liquibase. ORM схему не создаёт и не меняет. Остальные сервисы системы схему не создают и не меняют.

#### Scenario: Старт на пустой БД
- **WHEN** сервис студентов запускается на пустой БД
- **THEN** в схеме появляются таблицы `students`, `databasechangelog`, `databasechangeloglock` и больше никаких

### Requirement: Документация API
Сервис студентов SHALL публиковать Swagger UI и OpenAPI со всеми операциями над студентами.
Каждая операция в описании объявляет ровно те коды ответа, которые она возвращает по сценариям `student-records`:
успешный ответ со схемой тела, ошибки со схемой ProblemDetail и типом `application/problem+json`.
Ответы, которые фреймворк отдаёт на любом адресе независимо от операции (405 на неподдерживаемый метод,
406, 415 на неподдерживаемый `Content-Type`, 500), в описании операций не объявляются.

#### Scenario: Swagger
- **WHEN** клиент открывает `http://localhost:8081/swagger-ui.html` и `http://localhost:8081/v3/api-docs`
- **THEN** страница Swagger доступна, а OpenAPI содержит пути `/api/students` и `/api/students/{id}`

#### Scenario: Коды ответов операций
- **WHEN** клиент читает `/v3/api-docs`
- **THEN** операции объявляют такие коды и никаких других:
  `POST /api/students`: 201, 400, 409;
  `GET /api/students`: 200;
  `GET /api/students/{id}`: 200, 400, 404;
  `PUT /api/students/{id}`: 200, 400, 404, 409;
  `POST /api/students/{id}/transfer`: 200, 400, 404, 409;
  `POST /api/students/{id}/expel`: 200, 400, 404;
  `DELETE /api/students/{id}`: 204, 400, 404

#### Scenario: Ответ на приём
- **WHEN** клиент читает описание `POST /api/students`
- **THEN** ответ 201 содержит заголовок `Location` и схему студента

#### Scenario: Схема ошибки
- **WHEN** клиент читает описание любого ответа 400, 404 или 409
- **THEN** ответ описан типом `application/problem+json` со схемой ProblemDetail
- **AND** схема ProblemDetail содержит на верхнем уровне поля `type`, `title`, `status`, `detail`, `instance`
  и необязательное поле `errors`: объект, где ключ это имя поля запроса, а значение текст сообщения
- **AND** вложенного объекта `properties` в схеме нет

#### Scenario: Схема ошибки совпадает с ответом
- **WHEN** клиент получает 400 на `POST /api/students` с некорректными полями, 404 на `GET /api/students/{id}`
  неизвестного студента или 409 на `POST /api/students` с занятым номером зачётки
- **THEN** каждое поле верхнего уровня в теле ответа объявлено в схеме ProblemDetail

### Requirement: Запуск в Docker-сети
Система SHALL запускаться в контейнерах в одной Docker-сети с БД: сервис студентов, сервис отчётов и шлюз.
Сервисы обращаются к БД, а шлюз к сервисам по именам сервисов Compose. Шлюз публикуется на порту 8080,
сервис студентов на 8081, сервис отчётов на 8082.
Compose SHALL считать контейнер сервиса студентов готовым (`healthy`) только тогда, когда сервис отвечает
на проверку готовности. Сервис отчётов и шлюз Compose запускает после того, как сервис студентов стал `healthy`.

#### Scenario: Полный контейнерный запуск
- **WHEN** разработчик выполняет `docker compose --profile app up -d --build`
- **THEN** сервисы студентов и отчётов подключаются к `db:5432` внутри сети `students`,
  шлюз на порту 8080 отвечает на `GET /api/students` и `GET /api/reports/students`

#### Scenario: Прямой доступ к сервисам
- **WHEN** система запущена в контейнерах
- **THEN** сервис студентов отвечает на `GET /api/students` на порту 8081, а сервис отчётов на `GET /api/reports/students` на порту 8082

#### Scenario: Готовность контейнера сервиса
- **WHEN** разработчик выполняет `docker compose --profile app up -d --build --wait`
- **THEN** команда завершается с кодом 0 после того, как сервис студентов начал отвечать на `GET /actuator/health`
- **AND** `docker compose --profile app ps` показывает у `students` и у `db` состояние `healthy`

#### Scenario: Потеря БД
- **WHEN** после готовности сервиса студентов разработчик останавливает контейнер `db`
- **THEN** не позже чем через 60 с `docker compose --profile app ps` показывает `students` в состоянии `unhealthy`

### Requirement: Локальный запуск с БД в контейнере
Система SHALL запускаться локально (три сервиса в JVM на хосте) с PostgreSQL в Docker-контейнере.
Порты те же, что в контейнерном режиме.

#### Scenario: Локальный сервис и контейнерная БД
- **WHEN** разработчик выполняет `docker compose up -d db` и запускает через Maven Wrapper сервис студентов, сервис отчётов и шлюз
- **THEN** сервисы подключаются к БД через опубликованный порт, шлюз на порту 8080 отвечает на `GET /api/students` и `GET /api/reports/students`

### Requirement: Проверка готовности
Сервис студентов SHALL отвечать на `GET /actuator/health` кодом 200 и полем `status`, равным `UP`, когда он принимает
HTTP-запросы и может получить соединение с БД. Из эндпоинтов actuator по HTTP сервис студентов SHALL публиковать только `health`.

#### Scenario: Сервис готов
- **WHEN** сервис студентов запущен и подключён к БД, клиент выполняет `GET /actuator/health` на порту 8081
- **THEN** ответ 200, поле `status` равно `UP`, полей `components` и `details` в теле нет

#### Scenario: Только health
- **WHEN** клиент выполняет `GET /actuator/env` или `GET /actuator/beans` у сервиса студентов
- **THEN** ответ 404
