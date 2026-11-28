# service-runtime Specification

## Purpose

Как сервис учёта студентов создаёт схему БД, документирует API и запускается локально и в Docker.

## Requirements

### Requirement: Схема через миграции
Система SHALL создавать схему БД миграциями Liquibase при старте. В БД ровно одна предметная таблица `students`,
кроме служебных таблиц Liquibase. ORM схему не создаёт и не меняет.

#### Scenario: Старт на пустой БД
- **WHEN** сервис запускается на пустой БД
- **THEN** в схеме появляются таблицы `students`, `databasechangelog`, `databasechangeloglock` и больше никаких

### Requirement: Документация API
Система SHALL публиковать Swagger UI и описание OpenAPI со всеми операциями над студентами.
Каждая операция в описании объявляет ровно те коды ответа, которые она возвращает по сценариям `student-records`:
успешный ответ со схемой тела, ошибки со схемой ProblemDetail и типом `application/problem+json`.
Ответы, которые фреймворк отдаёт на любом адресе независимо от операции (405 на неподдерживаемый метод,
406, 415 на неподдерживаемый `Content-Type`, 500), в описании операций не объявляются.

#### Scenario: Swagger
- **WHEN** клиент открывает `/swagger-ui.html` и `/v3/api-docs`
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
- **WHEN** клиент отправляет `POST /api/students` с некорректными полями и получает 400
- **THEN** каждое поле верхнего уровня в теле ответа объявлено в схеме ProblemDetail

### Requirement: Кроссплатформенность
Система SHALL собираться и запускаться на Windows, Linux и macOS одними и теми же шагами;
различается только имя Maven Wrapper (`mvnw.cmd` или `mvnw`).

#### Scenario: Свежий клон
- **WHEN** разработчик клонирует репозиторий на любой из трёх ОС
- **THEN** Maven Wrapper запускается без ручной правки прав и переводов строк, и команды из README выполняются как написано

### Requirement: Запуск в Docker-сети
Система SHALL запускаться в контейнере в одной Docker-сети с БД и обращаться к БД по имени сервиса.
Compose SHALL считать контейнер сервиса готовым (`healthy`) только тогда, когда сервис отвечает на проверку готовности.

#### Scenario: Полный контейнерный запуск
- **WHEN** разработчик выполняет `docker compose --profile app up -d --build`
- **THEN** сервис подключается к `db:5432` внутри сети `students` и отвечает на `GET /api/students`

#### Scenario: Готовность контейнера сервиса
- **WHEN** разработчик выполняет `docker compose --profile app up -d --build --wait`
- **THEN** команда завершается с кодом 0 после того, как сервис начал отвечать на `GET /actuator/health`
- **AND** `docker compose --profile app ps` показывает у `app` и у `db` состояние `healthy`

#### Scenario: Потеря БД
- **WHEN** после готовности сервиса разработчик останавливает контейнер `db`
- **THEN** не позже чем через 60 с `docker compose --profile app ps` показывает `app` в состоянии `unhealthy`

### Requirement: Локальный запуск с БД в контейнере
Система SHALL запускаться локально (JVM на хосте) с PostgreSQL в Docker-контейнере.

#### Scenario: Локальный сервис и контейнерная БД
- **WHEN** разработчик выполняет `docker compose up -d db` и запускает сервис через Maven Wrapper
- **THEN** сервис подключается к БД через опубликованный порт и отвечает на `GET /api/students`

### Requirement: Проверка готовности
Система SHALL отвечать на `GET /actuator/health` кодом 200 и полем `status`, равным `UP`, когда она принимает
HTTP-запросы и может получить соединение с БД. Из эндпоинтов actuator по HTTP система SHALL публиковать только `health`.

#### Scenario: Сервис готов
- **WHEN** сервис запущен и подключён к БД, клиент выполняет `GET /actuator/health`
- **THEN** ответ 200, поле `status` равно `UP`, полей `components` и `details` в теле нет

#### Scenario: Только health
- **WHEN** клиент выполняет `GET /actuator/env` или `GET /actuator/beans`
- **THEN** ответ 404

### Requirement: Точные версии образов
Система SHALL собираться, запускаться и тестироваться на образах, заданных тегом с точной версией: PostgreSQL
с патч-версией, JDK и JRE с полной версией сборки. Compose и интеграционные тесты SHALL использовать один тег PostgreSQL.
Каждый образ SHALL быть опубликован для `linux/amd64` и `linux/arm64`.

#### Scenario: Теги в репозитории
- **WHEN** проверяющий ищет имена образов в `compose.yaml`, `Dockerfile` и исходниках тестов
- **THEN** каждый образ указан тегом с полной версией, плавающих тегов вида `postgres:18` или `eclipse-temurin:25-jre` нет
- **AND** тег PostgreSQL в `compose.yaml` и в тестах совпадает

#### Scenario: Обе архитектуры
- **WHEN** проверяющий читает манифест каждого тега в Docker Hub
- **THEN** манифест содержит платформы `linux/amd64` и `linux/arm64`
