# Tasks

## 1. Многомодульная структура

- [x] 1.1 До переноса кода: `guard.js` охраняет changelog в `students/src/main/resources/db/changelog/` и ищет влитые changeset в dev по старому и новому пути; `pre-merge-commit` сравнивает пути по glob-шаблонам из design.md; ручная проверка после 1.2: `guard.js` отклоняет Edit `students/src/main/resources/db/changelog/001-create-students.sql`, пробное вливание `chore/*` с правкой `students/src/` отклоняется хуком
- [x] 1.2 Корневой `pom.xml` становится агрегатором (`packaging pom`, модули `students`, `reports`, `gateway`), в корне enforcer, surefire и failsafe с mockito `-javaagent` и `-Xshare:off`, `maven-dependency-plugin` с целью `properties`, пустое свойство `<argLine/>`, `workingDirectory` для `spring-boot-maven-plugin` в `pluginManagement`; `src/` переносится в `students/src/` через `git mv`, у `students/pom.xml` прежние зависимости (включая actuator) и `finalName`; `./mvnw verify` проходит, все тесты students (`StudentApiIT`, `MigrationIT`, `OpenApiIT`, `HealthIT`, `ConcurrentExpelIT`, `StudentTest`) зелёные без правок тестов
- [x] 1.3 Документы обвязки следуют за путями и портами: `AGENTS.md`, `docs/harness.md` (включая примеры проверки `guard.js`), комментарии в `.githooks/pre-merge-commit`, `.claude/agents/reviewer.md`, `.codex/agents/reviewer.toml`, скилл `code-review`; `git grep -nE "8080|src/"` вне `openspec/changes/archive` и `docs/reviews` не находит устаревших путей и портов

## 2. Сервис отчётов

- [x] 2.1 Модуль `reports` (webmvc, jdbc, postgresql; `liquibase-core` и Testcontainers в scope test, test resource `../students/src/main/resources` с include `db/**`), `server.port: 8082`, тот же `.env` и datasource, что у `students`, без Liquibase в runtime; `./mvnw -pl reports -am compile` проходит, `mvn dependency:tree -pl reports` не показывает Liquibase в scope compile или runtime
- [x] 2.2 `GET /api/reports/students` на `JdbcClient`: все студенты по `id` со всеми полями; `ReportApiIT` на `postgres:18.7` (тот же тег, что в `compose.yaml` и тестах students) и на схеме из changelog студентов покрывает сценарии «Отчёт по студентам» (активные и отчисленные, порядок, поля), «Пустая БД», «Старт сервиса отчётов» (в схеме только `students` и таблицы Liquibase), «Изменяющий запрос» (405, записи не изменились)
- [x] 2.3 Сценарий «Изменения видны сразу»: ручная проверка на запущенных `students` и `reports`: после приёма и отчисления через сервис студентов отчёт без перезапуска показывает новую запись со статусом `EXPELLED`; Newman на контейнерном стеке подтвердил оба состояния: отчёт сразу показал новую запись как `ACTIVE`, после отчисления как `EXPELLED`

## 3. Шлюз

- [x] 3.1 Модуль `gateway`: BOM Spring Cloud 2025.1.4, `spring-cloud-starter-gateway-server-webmvc`, `server.port: 8080`, маршруты `/api/students`, `/api/students/**` и `/api/reports/**` под `spring.cloud.gateway.server.webmvc.routes` с адресами из `STUDENTS_URL` и `REPORTS_URL`, `trusted-proxies` для `X-Forwarded-*`; `./mvnw -pl gateway -am compile` проходит
- [x] 3.2 `GatewayRoutingTest` с заглушками на `HttpServer`: метод, путь, query, тело и статус доходят без изменений для обоих маршрутов, до заглушки доходит `X-Forwarded-Host`, 404 и 409 с `application/problem+json` возвращаются как есть, неизвестный путь даёт 404 и не доходит до заглушек; тест проходит в `./mvnw -pl gateway test` без Docker
- [x] 3.3 `students`: `server.forward-headers-strategy: framework`; новый тест в `StudentApiIT`: `POST /api/students` с `X-Forwarded-Host: localhost:8080` даёт `Location` `http://localhost:8080/api/students/{id}`; прежний тест на `Location` без заголовков проходит

## 4. Запуск

- [x] 4.1 `students` на `server.port: 8081`; `Dockerfile` с `ARG MODULE`, кешем зависимостей, прежними точными тегами и curl, без `EXPOSE 8080`; `compose.yaml`: `students`, `reports`, `gateway` в профиле `app` и сети `students`, публикация 8080, 8081, 8082 на `127.0.0.1`, healthcheck `students` на `http://localhost:8081/actuator/health`, `reports` и `gateway` ждут `students: service_healthy`, `gateway` ждёт ещё `reports: service_started`; `.env.example` с `GATEWAY_PORT`, `STUDENTS_PORT`, `REPORTS_PORT` вместо `APP_PORT`; проверено на Windows 11: `docker compose --profile app up -d --build --wait` завершается с кодом 0, `ps` показывает `students` и `db` в `healthy`, шлюз на 8080 отвечает на `GET /api/students` и `GET /api/reports/students`, сервисы напрямую на 8081 и 8082, Swagger и `/actuator/health` на 8081; после `docker compose stop db` не позже чем через 60 с `students` в `unhealthy`. Проверено на отдельном Compose-проекте с портами хоста 18080, 18081, 18082. После остановки БД состояние сменилось через 24,1 с
- [x] 4.2 Миграция на существующем volume лабы 1: сервис студентов стартует, `SELECT id, filename FROM databasechangelog` показывает одну строку 001 с прежним `filename`, данные на месте. На отдельном volume, инициализированном образом лабы 1, проверены одна строка `001-create-students`, тот же checksum и доступность созданной в лабе 1 записи через оба маршрута
- [x] 4.3 Локальный режим на Windows 11: `docker compose up -d db`, `.\mvnw.cmd -pl students spring-boot:run`, так же `reports` и `gateway` в отдельных терминалах; все три читают корневой `.env`, шлюз на 8080 отвечает на оба пути. При проверке порт шлюза задан через `SERVER_PORT=18090`, поскольку 8080 занят работающей лабой 1. Оба маршрута дали 200
- [x] 4.4 Postman-коллекция `docs/postman/dcaa.postman_collection.json` (v2.1, переменные `gateway`, `students`, `reports`): запросы через шлюз и напрямую по design.md, тест Postman на приём через шлюз проверяет `Location` с адресом шлюза; проверено: коллекция импортирована в Postman, Collection Runner на контейнерном запуске проходит все тесты. На отдельном Compose-проекте с портами 18080, 18081, 18082 запущены 8 запросов. Настольный Collection Runner и Newman 6.2.2 показали по 15 успешных проверок, ошибок нет
- [x] 4.5 README: три сервиса и порты, отчёт в таблице операций, оба режима запуска с командами для PowerShell, Swagger и `/actuator/health` на 8081, путь changelog `students/src/...`, раздел про Postman; проверено командами из README на Windows 11

## 5. Проверка

- [x] 5.1 `./mvnw verify` в корне проходит на Windows 11 с Docker Desktop: тесты всех трёх модулей
- [x] 5.2 Ревью в чистом контексте (скилл `code-review`): последний раунд без blocker и major, проход «схлопывания» проведён, отчёт `docs/reviews/feature-lab2-reports.md`
- [x] 5.3 После исправлений по ревью `./mvnw verify` проходит

## Исправления по ревью, раунд 1

- [x] Фильтр на входе шлюза удаляет клиентские заголовки переадресации перед маршрутизацией (п. 10).
- [x] Тесты отчётов запускают сервис на готовой схеме и проверяют `ProblemDetail` для 405 (п. 2).
- [x] README указывает команду `curl` для Linux и macOS (п. 11).
- [x] В `AGENTS.md` названы уже добавленные сервисы (п. 12).

## Исправления по ревью, раунд 2

- [x] `GatewayRoutingTest` отправляет через шлюз подменённые `Forwarded` и `X-Forwarded-Host`; заглушка записывает оба заголовка, тест проверяет в обоих адрес шлюза; тест изолированного фильтра убран (п. 2).
- [x] `StudentApiIT` отправляет `Forwarded` вместе с `X-Forwarded-Host`, как шлюз, и проверяет `Location` на адрес шлюза (п. 2).
- [x] Из `reports/pom.xml` убран несуществующий test resource `src/test/resources` (п. 6).
- [x] Комментарии в `reports/pom.xml` и `PostgresTestConfiguration` описывают, кто и когда применяет changelog (п. 12).

## Исправления по ревью, раунд 3

- [x] `design.md` и задача 2.1 описывают тестовые ресурсы reports без `src/test/resources`, а тест шлюза с проверкой `Forwarded` и `X-Forwarded-Host` (п. 12).

## Исправления по ревью, схлопывание

- [x] Шлюз: `trusted-proxies: .*`, без импорта файла окружения; проверено в Docker, что `Location` через шлюз ведёт на шлюз при подменённых заголовках (п. 1, 2).
- [x] `PostgresTestConfiguration` без лишнего `catch`; дублирующий тест шлюза слит с тестом подменённых заголовков; лишние комментарии убраны (п. 3, 4, 8).
- [x] `guard.js` узнаёт влитый changeset по пути внутри `src/main/resources/db/changelog/` любого модуля (п. 5).
- [x] `design.md`: значение `trusted-proxies` и флаг сборки в Dockerfile (п. 1, 7).

## Документация

- [x] `AGENTS.md` и таблица обвязки в `docs/harness.md` называют OpenSpec нашим выбором, а не требованием курса.

## Workflow follow-up

- Архивировать изменение (`/openspec-archive-change`) после ревью.
- Влить `feature/lab2-reports` в dev через `git merge --no-ff`; `pre-merge-commit` проверит отчёт ревью.
- Тег `lab2` и вливание в master только по просьбе пользователя.
