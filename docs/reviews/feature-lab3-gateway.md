# Ревью feature/lab3-gateway, раунд 1
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 257 (students 6 unit + 234 IT, reports 7, gateway 10), упало 0.

| № | Вопрос | Ответ | Доказательство | Важность |
|---|---|---|---|---|
| 1 | Выполнено каждое требование лабы 3? | ДА | «Убрать прямой доступ ко второму сервису»: у `reports` нет `ports` (`compose.yaml:63`), маршрут `reports` удалён из шлюза, остался только `Path=/api/students,/api/students/**` (`gateway/src/main/resources/application.yaml:23`), `GatewayRoutingTest.reportsPathGives404AndReachesNoService` зелёный. «Список для отчёта через ресттемплейт из первого сервиса»: `StudentReportController.java:43` (`RestTemplate.getForObject`), бин из `RestTemplateBuilder` (`ReportsClientConfiguration.java`), `StudentReportIT` зелёный. Проверено чтением и запуском. | |
| 2 | Каждый сценарий спецификации покрыт тестом со статусом, телом и состоянием БД? | НЕТ | Сценарий «Отчёт через шлюз» (`specs/student-reports/spec.md`, «WHEN клиент запрашивает `GET /api/students/report` у шлюза THEN 200 и список из общей БД») не покрыт ни одним тестом в `verify`: `GatewayRoutingTest` проверяет пути `/api/students`, `/api/students/7`, `/api/students/7/expel` (`GatewayRoutingTest.java:74`), но не `/api/students/report`; `StudentReportIT` идёт на заглушке. Единственная запланированная сквозная проверка, Newman по коллекции (`tasks.md:18`, задача 3.3), не отмечена выполненной. Сценарий: `StudentResponse` разошёлся с телом настоящего сервиса отчётов (design.md, Risks) → клиент через шлюз получает 502 на каждый отчёт, `verify` зелёный. Остальные сценарии покрыты (таблица ниже). Проверено чтением и запуском. | major |
| 3 | Нет лишнего кода, эндпоинтов, полей, зависимостей? | ДА | Новое: один эндпоинт, один бин, обработчик `RestClientException`, зависимость `spring-boot-starter-restclient` (нужна для `RestTemplateBuilder` в Boot 4), всё по design.md. Проверено чтением. | |
| 4 | Ошибки не проглатываются и не превращаются в 500 без причины? | ДА | Любой `RestClientException` даёт 502/504 с записью WARN (`ApiExceptionHandler.java:48`); пустое тело, `null`, `[null]` переводятся в 502 (`StudentReportController.java:45`), тест `unparsableReportGives502` (`StudentReportIT.java:138`). Проверено чтением и запуском. | |
| 5 | Нет дублирования и копипасты? | НЕТ | `closedPort()` скопирован дословно вместе с javadoc: `StudentReportIT.java:189` и `OpenApiIT.java:189`. Проверено чтением. | minor |
| 6 | Нет мёртвого кода и конфигурации? | ДА | `REPORTS_URL`/`REPORTS_PORT` убраны из шлюза, `.env.example`, Compose; заглушка отчётов убрана из `GatewayRoutingTest`. `git grep -nE "8082\|/api/reports\|REPORTS_"` вне архива находит только живые места. Проверено командой. | |
| 7 | Входные данные проверяются на границе? | ДА | У `GET /api/students/report` нет входных данных; `PUT`/`DELETE /api/students/report` отклоняет конвертация `{id}` до сервиса (400, `StudentReportIT.java:110`). Проверено чтением и запуском. | |
| 8 | Схему создаёт только Liquibase, `ddl-auto: validate`? | ДА | Changelog не менялся, `students/src/main/resources/application.yaml` `ddl-auto: validate`; `MigrationIT` зелёный. Проверено чтением и запуском. | |
| 9 | Бизнес-правила тестируются без ручного запуска системы? | ДА | `StudentReportIT` на заглушке `HttpServer` (502, 504, разбор, адрес в теле), `ApiExceptionHandlerTest` без сети (таймаут соединения → 502), `GatewayRoutingTest` без Docker. Проверено запуском. | |
| 10 | Нет ошибок логики и пропущенных крайних случаев? | НЕТ | Проверка «не список студентов» частичная: `[null]` отсекается (`StudentReportController.java:45`), а объект без обязательных полей проходит. Опыт с Jackson 3.1.7 (`FAIL_ON_UNKNOWN_PROPERTIES` как в сервисе): `[{"course":3}]` → `StudentResponse[id=null, recordBookNumber=null, ..., course=3, status=null]` без ошибки. Сценарий: сервис отчётов отвечает 200 `[{"course":3}]` → клиент получает 200 со студентом без `id` и `status` вместо 502 по требованию «Сбой сервиса отчётов» («ответ, который не разбирается как список студентов»). Либо убрать частную проверку `[null]` и принять, что Jackson проверяет только форму, либо закрыть весь класс одной проверкой обязательных полей. Проверено опытом в scratchpad. | minor |
| 11 | По README можно с нуля запустить оба режима? | ДА | Docker (`README.md:56`), локально три сервиса (`:67`–`:70`), проверка `curl.exe`/`curl` (`:76`–`:80`), закрытый порт (`:107`–`:108`). Проверено чтением, время не измерял. | |
| 12 | Документация без устаревших утверждений? | НЕТ | `README.md:50`: шлюз «Запросы к обоим сервисам по одному адресу», а маршрут к сервису отчётов удалён. `README.md:155`: «`GatewayRoutingTest` проверяет шлюз на двух HTTP-заглушках», заглушка теперь одна. Проверено чтением. | minor |
| 13 | Нет секретов, логов, артефактов? | ДА | В diff ветки только исходники, конфиги и документы. Неотслеживаемые `postman/`, `.postman/` в коммиты не попали. Проверено `git diff dev...HEAD --stat`, `git status`. | |
| 14 | Коммиты в Conventional Commits, каждый делает одно? | НЕТ | `f77c1c2 feat(compose): keep the reports service internal, document lab 3` кроме Compose и документов меняет поведение сервиса студентов: таймаут соединения теперь 502 (`ApiExceptionHandler`), проверка `null`/`[null]` (`StudentReportController`), правку спецификации и тесты. `352170e feat(students)` заодно удаляет маршрут шлюза. Проверено `git log --stat dev..HEAD`. | minor |
| 15 | Совпадают фактические ответы, OpenAPI и тесты? | ДА | `GET /api/students/report`: сервис отдаёт 200, 502, 504 (контроллер, `ApiExceptionHandler.java:48`); объявлены 200 (массив `StudentResponse`), 502, 504 (`problem+json`, `ProblemDetailSchema`) и сверены с таблицей спецификации (`OpenApiIT.java:50`, `:88`, `:100`); проверены 200 (`StudentReportIT.java:74`, `:90`), 502 (`:126`, `:138`, `:169`, `OpenApiIT.java:158`), 504 (`StudentReportIT.java:145`). 405 на `POST` это ответ фреймворка, спецификация разрешает не объявлять. `PUT`/`DELETE /api/students/report` попадают в операции `/{id}`, где 400 объявлен. Остальные операции не менялись, `OpenApiIT` и `StudentApiIT` зелёные. Заголовков у новой операции нет. Проверено чтением и запуском. | |

Таблица «статус студента × операция → ожидаемый ответ» (статус влияет только на содержимое отчёта):

| Статус | Операция | Ожидается | Тест |
|---|---|---|---|
| `ACTIVE` | `GET /api/students/report` у сервиса студентов | 200, студент со статусом `ACTIVE` | `StudentReportIT.java:74` (заглушка) |
| `EXPELLED` | `GET /api/students/report` у сервиса студентов | 200, студент со статусом `EXPELLED` | `StudentReportIT.java:74` (заглушка) |
| нет студентов | `GET /api/students/report` | 200, `[]` | `StudentReportIT.java:90` |
| `ACTIVE`, `EXPELLED` | `GET /api/students/report` через шлюз, настоящие сервисы | 200, статус из общей БД | нет (Newman, задача 3.3 не выполнена) |
| любой | `POST /api/students/report` | 405, сервис отчётов не вызван | `StudentReportIT.java:100` |
| любой | `PUT`, `DELETE /api/students/report` | 400 `problem+json`, БД без изменений | `StudentReportIT.java:110` |
| — | шлюз `GET /api/reports/students` | 404, до сервисов не доходит | `GatewayRoutingTest.reportsPathGives404AndReachesNoService` |
| — | сбой сервиса отчётов: отказ, 500, кривое тело, молчание | 502, 502, 502, 504, без адреса, запись в журнале | `StudentReportIT.java:169`, `:126`, `:138`, `:145` |

Сценарии Compose («Полный контейнерный запуск», «Прямой доступ к сервисам», «Сервис отчётов остановлен») проверены вручную, задачи 3.1 и 3.2 отмечены.

Итог: блокирующих 0, важных 1, мелких 4.
Главное, что нужно исправить: закрыть сценарий «Отчёт через шлюз» прогоном Newman по коллекции (задача 3.3) и отметить результат; поправить `README.md:50` и `:155`; решить, что делать с частичной проверкой `[null]`.

Решения по раунду 1:
- п. 2 исправлено частично: `GatewayRoutingTest` проверяет, что `/api/students/report` уходит в сервис студентов. Форма ответа закреплена с двух сторон одним JSON: `ReportApiIT` проверяет поля ответа сервиса отчётов, `StudentReportIT` разбирает тот же набор полей. Цепочка на настоящих сервисах проверена вручную на отдельном Compose-проекте (200 на отчёт, 404 на старый путь, 502 при `stop reports`, 504 при `pause reports`). Пользователь разрешил Newman: `npx newman@6 run docs/postman/dcaa.postman_collection.json` на отдельном Compose-проекте с кодом ветки прошёл 8 запросов и 14 проверок без ошибок, задача 3.3 отмечена.
- п. 5 исправлено: адрес закрытого порта в общем `ClosedPort`.
- п. 10 исправлено: контроллер проверяет у каждого элемента все поля, которые в таблице NOT NULL, и курс больше 0; тест на `[{"course":3}]`.
- п. 12 исправлено: строки README о шлюзе и заглушках.
- п. 14 не исправлено, потому что разбивка коммитов потребовала бы переписать историю ветки, а rebase в проекте запрещён (`.githooks/pre-rebase`).

# Ревью feature/lab3-gateway, раунд 2
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 259 (students 6 unit + 235 IT, reports 7, gateway 11), упало 0.

| № | Вопрос | Ответ | Доказательство | Важность |
|---|---|---|---|---|
| 1 | Выполнено каждое требование лабы 3? | ДА | Порт `reports` не публикуется (`compose.yaml:63`), маршрута к отчётам у шлюза нет (`gateway/src/main/resources/application.yaml:20-23`), `GatewayRoutingTest.java:84` даёт 404. Отчёт через RestTemplate: `StudentReportController.java:43`, бин `ReportsClientConfiguration.java:17`. Проверено чтением и запуском. | |
| 2 | Каждый сценарий покрыт тестом со статусом, телом и БД? | ДА | Таблица ниже, клеток без теста нет. Клетка «через шлюз» в `verify` покрыта по звеньям: маршрут `/api/students/report` (`GatewayRoutingTest.java:75`), разбор того же набора полей (`StudentReportIT.java:73`), ответ сервиса отчётов из БД (`ReportApiIT.java:50`); целиком её закрывает коллекция Postman (`docs/postman/dcaa.postman_collection.json:87`, `:127`, статус и запись в отчёте после приёма и отчисления). Прогон Newman записан автором (`0dd3371`), мной не повторялся. Проверено чтением и запуском `verify`. | |
| 3 | Нет лишнего кода, эндпоинтов, полей, зависимостей? | ДА | После раунда 1 добавлены только `ClosedPort`, проверка полей `isStudent` (`StudentReportController.java:52`, закрывает требование «не разбирается как список студентов») и путь в `GatewayRoutingTest`. Проверено `git diff dbed079..HEAD`. | |
| 4 | Ошибки не проглатываются и не становятся 500 без причины? | ДА | `ApiExceptionHandler.java:48-56`: любой `RestClientException` пишется в WARN и даёт 502/504; неполный ответ переводится в `RestClientException` (`StudentReportController.java:45-46`). Проверено чтением и запуском. | |
| 5 | Нет дублирования и копипасты? | ДА | `closedPort()` вынесен в `ClosedPort.java`, используется в `OpenApiIT.java:55` и `StudentReportIT.java:160`. Проверено чтением. | |
| 6 | Нет мёртвого кода и конфигурации? | ДА | `git grep -nE "8082\|/api/reports\|REPORTS_"` вне архива, `docs/reviews` и активного изменения находит только живые места (README, compose, коллекция, тесты, сервис отчётов). `openspec/specs/*` ещё лабы 2, их обновит archive. Проверено командой. | |
| 7 | Входные данные проверяются на границе? | ДА | У `GET /api/students/report` входа нет; `PUT`/`DELETE` на этом пути отсекает конвертация `{id}` (`StudentReportIT.java:109`). Проверено чтением и запуском. | |
| 8 | Схему создаёт только Liquibase, `ddl-auto: validate`? | ДА | `students/src/main/resources/application.yaml:28`, changelog в ветке не менялся (`git diff dev...HEAD --stat`). Проверено чтением и запуском (`MigrationIT`). | |
| 9 | Бизнес-правила тестируются без ручного запуска? | ДА | `StudentReportIT` на заглушке `HttpServer`, `ApiExceptionHandlerTest` без сети, `GatewayRoutingTest` без Docker. Проверено запуском. | |
| 10 | Нет ошибок логики и пропущенных крайних случаев? | ДА | `[null]`, `null`, пустое тело и `[{"course":3}]` дают 502 (`StudentReportIT.java:136`). Таймаут чтения и соединения различаются по типу причины (`ApiExceptionHandler.java:63-69`); по байткоду `JdkClientHttpRequest$TimeoutHandler` из spring-web 7.0.10 таймер чтения при срабатывании бросает `HttpTimeoutException`, это 504, тест `StudentReportIT.java:144`. Проверено чтением, запуском и `javap`. | |
| 11 | По README можно с нуля запустить оба режима? | ДА | Docker `README.md:56`, локально `:67-70`, проверка `:76-80`, закрытый порт `:107-108`. Текст «`no port 8082/tcp`» (`:105`) не проверял: стек не запущен. Время не измерял. Проверено чтением. | |
| 12 | Документация без устаревших и неверных утверждений? | НЕТ | `StudentReportController.java:51`: «Курс без значения Jackson читает как 0» неверно. Опыт на jackson-databind 3.1.7 (scratchpad): `FAIL_ON_NULL_FOR_PRIMITIVES` по умолчанию `true`, `[{"id":1,"recordBookNumber":"1","status":"ACTIVE"}]` в record с `int course` даёт `MismatchedInputException: Cannot map null into type int`; Boot 4.1.2 это не меняет (`spring.jackson.use-jackson2-defaults` по умолчанию `false`, в проекте не задан). Поведение верное (ответ всё равно 502), неверна только причина в комментарии: `course() > 0` ловит явный `"course":0` и отрицательные значения. `README.md:32`: «`GET /api/reports/students` внутри Docker-сети», а в локальном режиме запрос идёт на `localhost:8082` (`:52` это уточняет). Проверено опытом и чтением. | minor |
| 13 | Нет секретов, логов, артефактов? | ДА | В diff только исходники, конфиги и документы; `postman/`, `.postman/` не отслеживаются. Проверено `git diff dev...HEAD --stat`, `git status`. | |
| 14 | Коммиты в Conventional Commits, каждый делает одно? | НЕТ | Находка раунда 1 остаётся (`f77c1c2`, `352170e`). Новый `5b6f738 fix: apply review round 1` тоже собирает несколько дел: рефакторинг тестов (`ClosedPort`), новое поведение (`isStudent`), правку README и теста шлюза. Проверено `git log --stat dbed079..HEAD`. | minor |
| 15 | Совпадают фактические ответы, OpenAPI и тесты? | ДА | `GET /api/students/report`: сервис отдаёт 200, 502, 504 (`StudentReportController.java:42`, `ApiExceptionHandler.java:48`); объявлены те же три (`StudentReportController.java:37-41`), сверены с таблицей спецификации (`OpenApiIT.java:48`, `:72`), схема 200 массив `StudentResponse` (`OpenApiIT.java:86`), 502/504 `problem+json` (`:98`), поля тела 502 объявлены в схеме (`:156`); проверены 200 (`StudentReportIT.java:73`, `:89`), 502 (`:125`, `:137`, `:168`), 504 (`:144`). 405 на `POST` разрешено не объявлять; `PUT`/`DELETE` уходят в `/{id}`, где 400 объявлен. Заголовков у операции нет. Остальные операции не менялись. Проверено чтением и запуском. | |

Таблица «статус студента × операция → ожидаемый ответ» (статус влияет только на содержимое отчёта):

| Статус | Операция | Ожидается | Тест |
|---|---|---|---|
| `ACTIVE`, `EXPELLED` | `GET /api/students/report` у сервиса студентов | 200, те же студенты в том же порядке, все поля | `StudentReportIT.java:73` (заглушка) |
| нет студентов | `GET /api/students/report` | 200, `[]` | `StudentReportIT.java:89` |
| `ACTIVE` после приёма, `EXPELLED` после отчисления | `GET /api/students/report` через шлюз, настоящие сервисы | 200, статус из общей БД | Postman/Newman (`dcaa.postman_collection.json:87`, `:127`); по звеньям в `verify`: `GatewayRoutingTest.java:75`, `StudentReportIT.java:73`, `ReportApiIT.java:50` |
| любой | `POST /api/students/report` | 405, сервис отчётов не вызван | `StudentReportIT.java:99` |
| любой | `PUT`, `DELETE /api/students/report` | 400 `problem+json`, БД без изменений | `StudentReportIT.java:109` |
| — | шлюз `GET /api/reports/students` | 404, до сервисов не доходит | `GatewayRoutingTest.java:84` |
| — | сбой: отказ, 500, кривое тело, неполная запись, молчание | 502, 502, 502, 502, 504, без адреса, запись в журнале | `StudentReportIT.java:168`, `:125`, `:137`, `:137`, `:144` |
| — | таймаут соединения (остановленный контейнер) | 502 | `ApiExceptionHandlerTest.java:17` |

Итог: блокирующих 0, важных 0, мелких 2.
Главное, что нужно исправить: комментарий `StudentReportController.java:51` о курсе (Jackson 3 отклоняет запись без `course`, проверка `> 0` нужна только для явного 0 и отрицательных); уточнить `README.md:32` для локального режима.

Решения по раунду 2:
- п. 12 исправлено: комментарий у `isStudent` говорит, что запись без курса Jackson не разбирает сам; README называет адрес сервиса отчётов только для контейнеров.
- п. 14 не исправлено, потому что разбивка коммитов потребовала бы переписать историю ветки, а rebase в проекте запрещён (`.githooks/pre-rebase`).

# Схлопывание feature/lab3-gateway
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 259 (students 6 unit + 235 IT, reports 7, gateway 11), упало 0.

| № | Что лишнее | Где (файл:строка) | Что удалить или упростить |
|---|---|---|---|
| 1 | Лишнее условие `exception instanceof ResourceAccessException`: `isReadTimeout` и так обходит цепочку причин, а `HttpTimeoutException` от `JdkClientHttpRequest$TimeoutHandler` приходит только из ожидания ответа, которое RestTemplate всегда заворачивает в `ResourceAccessException` (проверено чтением байткода spring-web 7.0.10) | `students/src/main/java/ru/dcaa/students/error/ApiExceptionHandler.java:128` | Оставить `if (isReadTimeout(exception))`, удалить импорт `ResourceAccessException` (`:18`) |
| 2 | `student.course() > 0` противоречит своему javadoc «все поля, которые в таблице NOT NULL»: `int` не бывает `null`, это частичная проверка диапазона (курс 7 проходит), ни один тест её не задевает (`[{"course":3}]` в `StudentReportIT.java:136` отсекается по другим полям) | `students/src/main/java/ru/dcaa/students/student/StudentReportController.java:51`, `:55` | Удалить `&& student.course() > 0`; в javadoc оставить причину, почему курса нет в списке: «запись без курса Jackson не разбирает сам» |
| 3 | Устаревшее после раунда 1 утверждение: «Логики, кроме вызова, нет», а в контроллере появилась проверка полей `isStudent`; абзац о разборе в `StudentResponse` говорит, что всё проверяют строгие конвертеры | `openspec/changes/lab3-gateway/design.md:106`, `:97`–`:100` | Заменить на одну фразу: кроме вызова контроллер проверяет NOT NULL поля каждой записи, потому что `null`, `[null]` и запись без полей Jackson разбирает без ошибки |
| 4 | Двойная проверка адреса: `doesNotContain(reportsUrl)` поглощается `doesNotContain(":" + port)`, адрес всегда содержит `:порт` | `students/src/test/java/ru/dcaa/students/StudentReportIT.java:184` | Удалить `.doesNotContain(reportsUrl)` |
| 5 | Два одинаковых теста «404 и запрос не дошёл до заглушки», отличаются только путём | `gateway/src/test/java/ru/dcaa/gateway/GatewayRoutingTest.java:82`–`:87` и `:131`–`:135` | Один `@ParameterizedTest` с `@ValueSource(strings = {"/api/unknown", "/api/reports/students"})`; заодно `stopStubs`/`resetStubs` (`:49`, `:54`) назвать в единственном числе, заглушка одна |
| 6 | Один и тот же комментарий дважды: про списки и одного студента | `students/src/test/java/ru/dcaa/students/OpenApiIT.java:50` и `:84` | Оставить javadoc у метода `:84`, у константы `LISTS` удалить |
| 7 | README дважды пересказывает цепочку «сервис студентов берёт список у сервиса отчётов»: во вступлении и в абзаце о БД | `README.md:4`–`:5` и `:32` | Во вступлении оставить «В лабораторной 3 сервис отчётов закрыт снаружи», остальное есть в `:32` |
| 8 | Факт «порт сервиса отчётов наружу закрыт» записан в Compose двумя комментариями | `compose.yaml:35` и `:63` | Удалить комментарий в `:35`, оставить `:63` на месте, где был `ports` |

Что сделано по схлопыванию: убраны все 8 мест. Условие `instanceof ResourceAccessException` (п. 1), проверка `course() > 0` (п. 2), поглощённая проверка адреса в `StudentReportIT` (п. 4), повтор комментария в `OpenApiIT` (п. 6), повтор во вступлении README (п. 7) и комментарий в `compose.yaml:35` (п. 8) удалены; design.md описывает проверку полей в контроллере (п. 3); два теста 404 шлюза сведены в один параметризованный, методы заглушки названы в единственном числе (п. 5). Оставлено: ничего. `./mvnw verify` после правок: BUILD SUCCESS.

# Проверка правок feature/lab3-gateway
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 259 (students 6 unit + 235 IT, reports 7, gateway 11), упало 0. Число то же, что до правок.

| № | Вопрос | Ответ | Доказательство | Важность |
|---|---|---|---|---|
| 1 | Каждое «убрано»/«исправлено» сделано так, как записано? | НЕТ | П. 1, 2, 4–8 сделаны: `ApiExceptionHandler.java:50` без `instanceof`, импорт удалён; `StudentReportController.java:52` без `course() > 0`, javadoc `:51` о причине; `StudentReportIT.java:184` без `doesNotContain(reportsUrl)`; `GatewayRoutingTest.java:125`–`:127` один `@ParameterizedTest` на два пути, `stopStub`/`resetStub` (`:49`, `:54`); у `LISTS` в `OpenApiIT.java:50` комментария нет, javadoc у метода остался; вступление README (`:4`–`:5`) без пересказа цепочки; `compose.yaml:35` без комментария, `:63` на месте. `git grep` старых имён (`reportsPathGives404AndReachesNoService`, `stopStubs`, `resetStubs`, `course() > 0`) вне `docs/reviews` ничего не находит. П. 3 сделан наполовину: строка схлопывания называет два места, `design.md:106` и `:97`–`:100`; переписан только абзац у `:106`, а `:97` по-прежнему говорит «Так сервис студентов проверяет, что пришёл именно список студентов» про разбор в `StudentResponse`, хотя `null`, `[null]` и запись без полей отсекает проверка в контроллере. Запись автора «Оставлено: ничего» с этим расходится. Проверено `git diff ec3a898..HEAD` и чтением. | minor |
| 2 | В diff нет изменений сверх таблицы и решений, кроме отчёта и `tasks.md`? | ДА | `git diff ec3a898..HEAD --stat`: 10 файлов, каждый относится к п. 1–8, плюс отчёт и `tasks.md` (C.1–C.4). Во вступлении README оставлено чуть больше предложенного («и отчёт отдаёт сервис студентов»), это в рамках п. 7. Проверено командой и чтением. | |
| 3 | Правки не ослабили проверки в тестах? | ДА | `GatewayRoutingTest.java:127`: оба пути проверяются теми же утверждениями (404 и заглушка не вызвана), число тестов шлюза 11, как до правок. `StudentReportIT.java:184`: оба адреса, с которыми вызывается `assertGatewayProblem` (`ClosedPort.url()` и `Stub.url()`, `:225`), имеют вид `http://localhost:<порт>`, поэтому `doesNotContain(":" + port)` поглощает удалённую проверку. `OpenApiIT.java:50`: удалён только комментарий. Удаление `course() > 0` не задевает тестов: `git grep` не находит тела с `"course":0` или отрицательным курсом, `[{"course":3}]` (`StudentReportIT.java:136`) отсекается по другим полям и даёт 502 в прогоне. Проверено чтением и запуском `verify`. | |

Итог: блокирующих 0, важных 0, мелких 1.

Решения по проверке правок:
- п. 1 исправлено: design.md в абзаце «Ответ разбирается в `StudentResponse`» говорит, что пустое тело, `null` и записи без полей отсекает проверка в контроллере, а не разбор. Правка только в `*.md`, повторная проверка не нужна.
- Замечание вне таблицы (таймаут чтения при разборе тела теперь даёт 504): оставлено, потому что сервис отчётов в этом случае тоже не ответил вовремя, это и есть сценарий 504.
