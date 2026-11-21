# Design

## Context

После лабы 1 репозиторий это один Maven-проект Spring Boot 4.1.2 (Java 25) в корне: `src/`, `pom.xml`, `Dockerfile`,
`compose.yaml` с сервисами `db` и `app` (профиль `app`) в сети `students`. Схему создаёт Liquibase из
`src/main/resources/db/changelog/`, Hibernate работает в `ddl-auto: validate`. Обвязка привязана к этим путям:
`.githooks/pre-merge-commit` сравнивает `src pom.xml Dockerfile compose.yaml`, `.claude/hooks/guard.js` охраняет
`src/main/resources/db/changelog/` и ищет влитые changeset через `git ls-tree dev`. Мотивация в proposal.md.

## Goals / Non-Goals

**Goals:** три сервиса в одном репозитории с одной командой сборки и проверки; сервис студентов не меняет поведение;
каждый новый сценарий проверяется тестом или записанной ручной проверкой.

**Non-Goals:** общий модуль с DTO для нескольких сервисов; service discovery (Eureka, Consul); отдельная роль БД
только на чтение для сервиса отчётов; healthcheck и actuator у сервисов.

## Decisions

- **Многомодульный Maven.** Решение пользователя: как разложить три сервиса по репозиторию → многомодульный проект.
  Корневой `pom.xml` с `packaging pom` наследует `spring-boot-starter-parent` и перечисляет модули `students`,
  `reports`, `gateway`. `maven-enforcer-plugin` и `maven-failsafe-plugin` переезжают в корень, их получают все модули.
  Один `./mvnw verify` в корне собирает и тестирует всё. Maven Wrapper и `.mvn/` остаются в корне.
  Альтернатива «корень остаётся сервисом студентов, остальные в подкаталогах» не требует переноса,
  но даёт три отдельные сборки и три запуска тестов.
- **Перенос `src/` в `students/src/` через `git mv`.** История файлов сохраняется. Пакет `ru.dcaa.students`
  и путь changelog в classpath (`db/changelog/...`) не меняются. Liquibase идентифицирует changeset по id, автору
  и пути файла; путь берётся относительно classpath, поэтому на уже инициализированной БД 001 не применяется повторно
  и checksum не меняется. Это проверяется на существующем volume (см. tasks).
- **Spring Cloud 2025.1.4 и Gateway Server WebMVC.** По метаданным start.spring.io (`/actuator/info`, `bom-ranges`,
  проверено 2026-11-20) release train 2025.1.4 совместим с Spring Boot `>=4.0.0 and <4.2.0-M1`, то есть с 4.1.2.
  Для этой версии Initializr предлагает два стартера: `spring-cloud-starter-gateway-server-webmvc` и
  `spring-cloud-starter-gateway-server-webflux`. Берём WebMVC: тот же сервлетный стек, что у сервисов,
  без реактивной модели, которую пришлось бы объяснять на защите. BOM `spring-cloud-dependencies`
  подключается только в `gateway/pom.xml`: остальным модулям Spring Cloud не нужен.
- **Маршруты шлюза в `application.yaml`**, без Java-конфигурации: два маршрута по предикату `Path`
  (`/api/students`, `/api/students/**` и `/api/reports/**`), адреса сервисов из переменных `STUDENTS_URL` и
  `REPORTS_URL` со значениями по умолчанию `http://localhost:8081` и `http://localhost:8082`. Путь передаётся без
  переписывания. Маршруты задаются под `spring.cloud.gateway.server.webmvc.routes` (пример в документации
  Spring Cloud Gateway 4.3, страница фильтра `PreserveHostHeader`; приложение к той же документации называет ещё
  `spring.cloud.gateway.mvc.routes`, поэтому имя подтверждает тест). Путь без маршрута обрабатывает сам Spring MVC
  и отвечает 404.
- **`Location` через шлюз.** Сервис студентов строит `Location` из адреса входящего запроса. Без поправки клиент
  шлюза получил бы `http://students:8081/...` в Docker или адрес мимо шлюза локально. Шлюз передаёт `X-Forwarded-*`,
  сервис студентов их учитывает (`server.forward-headers-strategy: framework`). По документации Spring Cloud Gateway 4.3
  (страница HTTP headers filters) фильтр `X-Forwarded` у WebMVC-шлюза выключен, пока не задано
  `spring.cloud.gateway.server.webmvc.trusted-proxies` (регулярное выражение); в приложении к документации то же
  свойство названо `spring.cloud.gateway.mvc.trusted-proxies` со значением по умолчанию `true`, документация
  противоречит сама себе, поэтому свойство задаётся явно, а результат проверяет тест. Значение покрывает loopback
  и частные адреса (запрос из Postman в контейнер приходит с адреса моста Docker). Сервис студентов доверяет
  `X-Forwarded-*` от любого клиента: при прямом доступе клиент может подменить хост в `Location` только себе же,
  для лабы это приемлемо, а прямой доступ закрывает лаба 3.
  Альтернатива: записать в рамки, что `Location` указывает на сам сервис. Отклонена: на проверке через Postman
  ссылка на внутренний адрес видна сразу.
- **Порты.** Решение пользователя: порт шлюза → шлюз 8080, `students` 8081, `reports` 8082. Каждый сервис задаёт
  `server.port` в своём `application.yaml`; в контейнерах внутренние порты те же, что на хосте, так проще
  сверять адреса. В `.env.example` переменные `GATEWAY_PORT`, `STUDENTS_PORT`, `REPORTS_PORT` управляют только
  публикацией на хосте; `APP_PORT` удаляется.
- **Сервис отчётов на `JdbcClient`, без JPA.** Один запрос `SELECT ... FROM students ORDER BY id` в record с теми же
  именами полей, что `StudentResponse` сервиса студентов, поэтому JSON у отчёта и списка студентов одной формы.
  JPA с `ddl-auto: validate` проверил бы схему при старте, но тогда сервис отчётов падал бы, если стартовал раньше,
  чем сервис студентов применил миграции (в Compose нет healthcheck сервиса студентов, его убрали в лабе 1).
  С `JdbcClient` сервис стартует на любой БД, а расхождение со схемой ловит интеграционный тест на реальном changelog.
  Порядок по `id` совпадает с порядком создания: id выдаёт `GENERATED ALWAYS AS IDENTITY`.
  Liquibase у сервиса отчётов в runtime нет, своих таблиц нет, требование «одна таблица в БД» сохраняется.
- **DTO отчёта дублирует поля `StudentResponse`, общего модуля нет.** Сервисы развёртываются отдельно, общий модуль
  связал бы их сборки ради одного record. Совпадение формы проверяют тесты обоих сервисов.
- **Только чтение.** Контроллер отчётов объявляет только `GET`, остальные методы Spring MVC отклоняет кодом 405.
  Формат ошибок у сервиса отчётов стандартный ProblemDetail Spring (`spring.mvc.problemdetails.enabled: true`),
  без своего обработчика.
- **Тест сервиса отчётов на схеме из changelog студентов.** `ReportApiIT` поднимает PostgreSQL через Testcontainers
  и применяет Liquibase в тестовом контексте. В Spring Boot 4 автоконфигурация Liquibase вынесена в отдельный модуль,
  поэтому в scope `test` подключается `spring-boot-starter-liquibase`, как в `students`, а не голый `liquibase-core`.
  Test resource: каталог `../students/src/main/resources` с include `db/**`, так changelog попадает в classpath
  по пути `db/changelog/db.changelog-master.yaml`, где его ищет Boot. Объявление `testResources` заменяет
  значение по умолчанию, поэтому `src/test/resources` перечисляется в нём тоже. Тест идёт на той же схеме,
  что в проде, и падает при переименовании столбца в сервисе студентов. Данные тест вставляет SQL-ом в `students`.
- **Тест шлюза без Docker.** `GatewayRoutingTest` поднимает две заглушки на `com.sun.net.httpserver.HttpServer`
  (JDK, без новых зависимостей) на случайных портах, направляет на них `STUDENTS_URL` и `REPORTS_URL`
  и проверяет, что метод, путь, тело и статус доходят без изменений, до заглушки доходит `X-Forwarded-Host`,
  а неизвестный путь даёт 404. Что сервис студентов строит `Location` из `X-Forwarded-*`, проверяет `StudentApiIT`.
  Сквозная проверка через настоящие сервисы ручная, через Postman-коллекцию.
- **Один `Dockerfile` с аргументом `MODULE`.** Сборка мультимодульного проекта требует корневой `pom.xml` в контексте,
  поэтому контекст у всех трёх образов корень репозитория. Сначала копируются `.mvn`, `mvnw`, корневой и модульные
  `pom.xml` (слой зависимостей кешируется), затем исходники, затем `./mvnw -pl $MODULE -am package -DskipTests`.
  Runtime-стадия прежняя: JRE 25, пользователь 10001. Альтернатива «Dockerfile в каждом модуле» даёт три почти
  одинаковых файла.
- **Compose.** Сервис `app` переименован в `students`; добавлены `reports` и `gateway`. Все три в профиле `app`
  и в сети `students`. `students` и `reports` ждут `db` (`service_healthy`), `gateway` ждёт старта обоих сервисов
  (`service_started`). Шлюз получает `STUDENTS_URL=http://students:8081`, `REPORTS_URL=http://reports:8082`.
  Порты публикуются на `127.0.0.1`, как в лабе 1.
- **`.env` при локальном запуске модуля.** `spring-boot:run` по умолчанию запускает приложение из каталога модуля,
  и `optional:file:.env` не находит `.env` в корне. В корневом `pluginManagement` для `spring-boot-maven-plugin`
  задаётся `workingDirectory` = `${maven.multiModuleProjectDirectory}`: все модули запускаются из корня
  и читают один `.env`. Локальный запуск: `.\mvnw.cmd -pl students spring-boot:run` и так же для `reports`, `gateway`,
  каждый в своём терминале.
- **Postman.** Решение пользователя: проверка через Postman → коллекция `docs/postman/dcaa.postman_collection.json`
  (формат v2.1). Переменные `gateway`, `students`, `reports` с адресами по умолчанию. Запросы через шлюз: приём,
  список, отчисление студента, отчёт, неизвестный путь; напрямую: список студентов и отчёт. У запросов через шлюз
  есть тесты Postman на статус. Коллекция импортируется в Postman и запускается через Collection Runner.
- **Обвязка.** `pre-merge-commit` сравнивает пути по шаблону, а не по списку модулей: `':(glob)**/src/**'`,
  `':(glob)**/pom.xml'`, `':(glob)**/Dockerfile'`, `compose.yaml`. Сервисы лаб 4-7 попадут под проверку без правки хука.
  В `guard.js` каталог changelog становится `students/src/main/resources/db/changelog/`; поиск влитых changeset
  смотрит в dev оба пути (старый и новый), иначе до вливания этой ветки перенесённый 001 остался бы без защиты.
  `CLAUDE.md`, `docs/harness.md`, `.claude/agents/reviewer.md` и скилл `code-review` правятся там, где называют `src/`.
- **README.** Таблица операций дополняется отчётом, адреса через шлюз на 8080, Swagger на 8081, раздел про
  Postman. Команды сначала для PowerShell.

## Risks / Trade-offs

- [Перенос `src/` ломает пути в обвязке и документах] → задача на поиск `src/` по репозиторию (кроме архива OpenSpec)
  и правку каждого места; хуки проверяются ручным прогоном.
- [Liquibase сочтёт 001 новым changeset на старом volume] → проверка на volume лабы 1: сервис студентов стартует,
  в `databasechangelog` одна строка 001 с прежним `filename`.
- [Тест отчётов зависит от пути к ресурсам другого модуля] → путь один, задан в `reports/pom.xml`;
  при переносе changelog тест упадёт сразу, а не молча пройдёт.
- [Шлюз стартует раньше сервисов в Compose] → шлюз не ходит к сервисам при старте, первый запрос до готовности
  сервиса получит ошибку шлюза; для лабы это приемлемо, обработка недоступности вне рамок.
- [Порт 8080 теперь у шлюза] → адрес Swagger из лабы 1 (`:8080/swagger-ui.html`) устаревает;
  README и коллекция называют новые адреса.
- [Spring Cloud 2025.1.x объявлен до Boot 4.2] → при переходе на Boot 4.2 нужен train 2026.0; в этой лабе
  версия Boot не меняется.

## Migration Plan

Существующий volume `students-data` подходит без изменений: схема та же, changelog тот же. После вливания
разработчик пересобирает образы (`docker compose --profile app up -d --build`); контейнер `app` из лабы 1
Compose оставит сиротой, его убирает `docker compose --profile app up -d --build --remove-orphans`.
Откат: вернуть dev на коммит до вливания, volume совместим в обе стороны.
Тег `lab1` остаётся на прежней структуре (один модуль, сервис на 8080); показ лабы 1 по тегу эта ветка не затрагивает.
