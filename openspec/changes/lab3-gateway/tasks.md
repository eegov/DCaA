# Tasks

## 1. Шлюз

- [x] 1.1 Из `gateway/src/main/resources/application.yaml` удалён маршрут `reports`; `GatewayRoutingTest` без заглушки сервиса отчётов и без `REPORTS_URL`, новый тест: `GET /api/reports/students` через шлюз даёт 404 и не доходит до заглушки студентов, статус проверяется без формата тела; `./mvnw -pl gateway test` проходит без Docker

## 2. Сервис студентов

- [x] 2.1 `students/pom.xml`: `spring-boot-starter-restclient`; `students/src/main/resources/application.yaml`: `reports.url: ${REPORTS_URL:http://localhost:8082}`, `spring.http.clients.connect-timeout: 2s`, `spring.http.clients.read-timeout: 5s`; бин RestTemplate из `RestTemplateBuilder` с `rootUri`; `./mvnw -pl students -am compile` проходит, `./mvnw -pl students dependency:tree` показывает, что Apache HttpClient 5, Jetty Client и Reactor Netty не подключены (движок JDK `HttpClient`), иначе design.md поправлен под фактический движок
- [x] 2.2 `StudentReportController` с `GET /api/students/report`; `StudentReportIT` на заглушке `HttpServer` покрывает сценарии «Отчёт у сервиса студентов» (порядок, все поля, активный и отчисленный), «Пустой отчёт», «Другие методы на пути отчёта» (`POST` 405 без обращения к заглушке, `PUT` и `DELETE` 400 `application/problem+json`, БД не меняется); `./mvnw -pl students verify` проходит
- [x] 2.3 Обработка `ResourceAccessException` и `RestClientException` в `ApiExceptionHandler`: `StudentReportIT` покрывает «Сервис отчётов недоступен» (закрытый порт, 502), «Сервис отчётов ответил ошибкой» (500, 502, тело заглушки не попадает в ответ), «Ответ не разбирается» (502), «Сервис отчётов не ответил вовремя» (`read-timeout` 1 с в тесте, заглушка молчит 3 с, 504 быстрее 3 с), «Ответ не раскрывает внутренний адрес» (тело без адреса заглушки, журнал содержит запись о сбое); `./mvnw -pl students verify` проходит
- [x] 2.4 OpenAPI для `GET /api/students/report`: 200 массив `StudentResponse`, 502 и 504 с `ProblemDetailSchema`; `OpenApiIT`: строка в таблице кодов, схема массива для отчёта, все поля тела 502 объявлены в схеме ProblemDetail (`REPORTS_URL` на закрытый порт); сценарии «Swagger», «Коды ответов операций», «Схема ошибки», «Схема ошибки совпадает с ответом»; `./mvnw -pl students verify` проходит

## 3. Запуск

- [x] 3.1 `compose.yaml` и `.env.example` по design.md (у `reports` нет `ports`, у `students` есть `REPORTS_URL`, у `gateway` нет `REPORTS_URL` и `depends_on: reports`, нет `REPORTS_PORT`); проверено на Windows 11 на отдельном Compose-проекте (`-p`, свои порты хоста): `up -d --build --wait` завершается с кодом 0, `students` и `db` в `healthy`; шлюз отвечает 200 на `GET /api/students` и `GET /api/students/report`, 404 на `GET /api/reports/students`; сервис студентов на своём порту отвечает на `GET /api/students`; `docker compose port reports 8082` пуст, соединение с 8082 на хосте не устанавливается; `docker compose stop reports` даёт 502 `application/problem+json` через шлюз, после `start` снова 200; `docker compose pause reports` даёт через шлюз 504 от сервиса студентов примерно через 5 с (шлюз не обрывает раньше), после `unpause` снова 200; после `stop db` не позже чем через 60 с `students` в `unhealthy`
- [x] 3.2 Локальный режим на Windows 11: `docker compose up -d db`, `.\mvnw.cmd -pl students spring-boot:run`, так же `reports` и `gateway` в отдельных терминалах; шлюз отвечает 200 на `GET /api/students` и `GET /api/students/report`
- [x] 3.3 Postman-коллекция `docs/postman/dcaa.postman_collection.json` по design.md: имя «DCaA. Лабораторная 3», отчёт через шлюз по новому пути после приёма (`ACTIVE`) и после отчисления (`EXPELLED`), `GET {{gateway}}/api/reports/students` с тестом только на статус 404, без переменной `reports` и прямого запроса к сервису отчётов; Newman на контейнерном стеке из 3.1 проходит все тесты без ошибок
- [x] 3.4 README: таблица операций с `GET /api/students/report`, порты (сервис отчётов внутренний, в локальном режиме 8082 на хосте), команды проверки для PowerShell и `curl` для Linux и macOS, раздел Postman, поведение при недоступном сервисе отчётов; команды из README выполнены на Windows 11
- [x] 3.5 `AGENTS.md`: строка о текущей лабе называет лабу 3; `git grep -nE "8082|/api/reports"` вне `openspec/changes/archive`, `openspec/changes/lab3-gateway` и `docs/reviews` не находит устаревших упоминаний доступа к сервису отчётов снаружи

## 4. Проверка

- [x] 4.1 `./mvnw verify` в корне проходит на Windows 11 с Docker Desktop: тесты всех трёх модулей
- [x] 4.2 Ревью в чистом контексте (скилл `code-review`): последний раунд без blocker и major, проход «схлопывания» и проверка правок проведены, отчёт `docs/reviews/feature-lab3-gateway.md`
- [x] 4.3 После исправлений по ревью `./mvnw verify` проходит

## Исправления по ревью, раунд 1

- [x] R1.1 `GatewayRoutingTest` проверяет маршрут `/api/students/report` в сервис студентов (п. 2)
- [x] R1.2 `closedPort()` из `StudentReportIT` и `OpenApiIT` вынесен в `ClosedPort` (п. 5)
- [x] R1.3 Отчёт проверяет обязательные поля каждого элемента, запись без полей даёт 502, тест в `StudentReportIT` (п. 10)
- [x] R1.5 Коллекция Postman прогнана через Newman на контейнерном стеке, задача 3.3 закрыта (п. 2)
- [x] R1.4 README: назначение шлюза и число заглушек в `GatewayRoutingTest` (п. 12)

## Исправления по ревью, раунд 2

- [x] R2.1 Комментарий к проверке полей отчёта и адрес сервиса отчётов в README (п. 12)

## Исправления по ревью, схлопывание

- [x] C.1 Лишние условие в `ApiExceptionHandler` и проверка курса в контроллере удалены (п. 1, 2)
- [x] C.2 design.md описывает проверку полей ответа в контроллере (п. 3)
- [x] C.3 Тесты: поглощённая проверка адреса, повтор комментария, два теста 404 шлюза сведены в один (п. 4, 5, 6)
- [x] C.4 Повторы в README и `compose.yaml` убраны (п. 7, 8)

## Исправления по ревью, проверка правок

- [x] E.1 design.md: проверку пустого тела и записей без полей делает контроллер, а не разбор (п. 1)

## Workflow follow-up

- Архивировать изменение (`/openspec-archive-change`) после ревью.
- Влить `feature/lab3-gateway` в dev через `git merge --no-ff`; `pre-merge-commit` проверит отчёт ревью.
- Тег `lab3`, push и вливание в master только по команде пользователя.
