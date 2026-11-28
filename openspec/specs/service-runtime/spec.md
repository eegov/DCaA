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
- **WHEN** клиент получает 400 на `POST /api/students` с некорректными полями, 404 на `GET /api/students/{id}`
  неизвестного студента или 409 на `POST /api/students` с занятым номером зачётки
- **THEN** каждое поле верхнего уровня в теле ответа объявлено в схеме ProblemDetail

### Requirement: Кроссплатформенность
Система SHALL собираться и запускаться на Windows, Linux и macOS одними и теми же шагами;
различается только имя Maven Wrapper (`mvnw.cmd` или `mvnw`).

#### Scenario: Свежий клон
- **WHEN** разработчик клонирует репозиторий на любой из трёх ОС
- **THEN** Maven Wrapper запускается без ручной правки прав и переводов строк, и команды из README выполняются как написано

### Requirement: Запуск в Docker-сети
Система SHALL запускаться в контейнере в одной Docker-сети с БД и обращаться к БД по имени сервиса.

#### Scenario: Полный контейнерный запуск
- **WHEN** разработчик выполняет `docker compose --profile app up -d --build`
- **THEN** сервис подключается к `db:5432` внутри сети `students` и отвечает на `GET /api/students`

### Requirement: Локальный запуск с БД в контейнере
Система SHALL запускаться локально (JVM на хосте) с PostgreSQL в Docker-контейнере.

#### Scenario: Локальный сервис и контейнерная БД
- **WHEN** разработчик выполняет `docker compose up -d db` и запускает сервис через Maven Wrapper
- **THEN** сервис подключается к БД через опубликованный порт и отвечает на `GET /api/students`
