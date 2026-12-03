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
