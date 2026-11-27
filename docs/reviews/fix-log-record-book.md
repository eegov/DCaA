# Ревью fix/log-record-book, раунд 1
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 105 (surefire 5, failsafe 100), упало 0.
Дополнительно запуском: тот же `verify` только для `StudentApiIT#takenRecordBookIsNotLogged` с
`SPRING_APPLICATION_JSON` = `logServerErrorDetail: "true"` → BUILD FAILURE, 2 из 2 упали на `doesNotContain("Q5-A")`
(`Detail: Key (record_book_number)=(Q5-A) already exists.`). В отчёте failsafe вывод случая `[2]` (UPDATE) содержит
только свою строку `Detail` (09.792), а строки случая `[1]` (09.276) в нём нет, то есть каждый случай ловит утечку сам.

Таблица «статус × операция» (student-records, проверено чтением `StudentApiIT`, все тесты прошли в `verify`):

| Статус | GET {id} | PUT | transfer | expel | DELETE |
|---|---|---|---|---|---|
| ACTIVE | 200 `getReturnsStudent` | 200 `updateChangesPersonalDataAndGroup`; чужой номер 409 `updateWithRecordBookOfAnotherStudentReturns409`, `takenRecordBookIsNotLogged[UPDATE]` | 200 `transferChangesCourseAndGroup`; тот же курс 409 `transferToCurrentCourseReturns409` | 200 `expelKeepsRecordWithCourseAndGroup` | 204 `deleteRemovesRecord` |
| EXPELLED | 200 `getReturnsExpelledStudent` | 409 `updateExpelledReturns409` | 409 `transferExpelledReturns409` | 200 `repeatedExpelReturns200AndKeepsRecord` | 204 `deleteRemovesExpelledRecord` |
| нет записи | 404 `getUnknownReturns404` | 404 `modifyingUnknownStudentReturns404` | 404 там же | 404 там же | 404 там же |

Приём: 201 `admitCreatesActiveStudent`, занятый номер 409 `admitWithTakenRecordBookReturns409`, `takenRecordBookIsNotLogged[ADMIT]`.
Отчисление во время редактирования: `ConcurrentExpelIT`.

| № | Вопрос | Ответ | Доказательство | Важность |
|---|---|---|---|---|
| 1 | Требования лабы 1 выполнены? | ДА | Ветка меняет только `application.yaml:11-15` и `StudentApiIT`; Liquibase, одна таблица (`MigrationIT`), Swagger (`StudentApiIT#swaggerAndOpenApiAreAvailable`), CRUD прошли в `verify` (запуском); запуск в Compose с образом из ветки записан в `tasks.md` 1.3 (чтением) | |
| 2 | Каждый сценарий покрыт тестом со статусом, телом и состоянием БД? | НЕТ | Таблица выше заполнена целиком. Но `takenRecordBookIsNotLogged` (`StudentApiIT.java:394-405`) проверяет 409, тело ProblemDetail и журнал, а состояние БД не проверяет, хотя требование (`specs/service-runtime/spec.md:5`) отсылает к ответу из `student-records`, где «запись не создаётся / не меняется». Сценарий: при приёме с занятым номером тест пройдёт, даже если вторая запись создастся. Сейчас это ловят только соседние `admitWithTakenRecordBookReturns409:90` и `updateWithRecordBookOfAnotherStudentReturns409:218` (чтением) | minor |
| 3 | Нет лишнего кода, полей, зависимостей? | ДА | `git diff dev...HEAD --stat`: одно свойство драйвера и один тест, новых зависимостей нет (`OutputCaptureExtension` из `spring-boot-test`, уже в `pom.xml`) | |
| 4 | Ошибки не проглатываются и не становятся 500 без причины? | ДА | `StudentService.java:70-80` без изменений; свойство убирает из текста `SQLException` только `Detail`, SQLState и имя ограничения в журнале остались (`verify.log`: `ERROR: duplicate key value violates unique constraint "uq_students_record_book"`), 409 по-прежнему выбирается (запуском) | |
| 5 | Нет дублирования логики и копипасты? | НЕТ | `takenRecordBookIsNotLogged` повторяет те же два запроса, что `admitWithTakenRecordBookReturns409` (`:84-91`) и `updateWithRecordBookOfAnotherStudentReturns409` (`:213-219`), с тем же `assertProblem(..., CONFLICT)`; отличие только в номере и проверке журнала. Проще добавить параметр `CapturedOutput` и `doesNotContain` в эти два теста, сменив номер на заметный, и удалить новый тест: заодно закрывается п. 2 (чтением) | minor |
| 6 | Нет мёртвого кода и конфигурации? | ДА | `logServerErrorDetail` действует: с `true` тест падает, с `false` проходит (запуском) | |
| 7 | Вход проверяется на границе? | ДА | Новых входных данных нет; DTO и Bean Validation не тронуты (`git diff dev...HEAD --stat`) | |
| 8 | Схема только через Liquibase, `ddl-auto: validate`? | ДА | `application.yaml:19`, changelog не тронут; `MigrationIT` прошёл (запуском) | |
| 9 | Бизнес-правила тестируются без ручного запуска системы? | ДА | `StudentTest` (surefire) и `*IT` на Testcontainers в `verify` (запуском) | |
| 10 | Нет ошибок логики, гонок, пропущенных случаев? | ДА | Свойство задано в пуле Hikari, поэтому действует и на соединение из `@ServiceConnection` (проверено мутацией), и на сервис в контейнере (тот же `application.yaml`, `tasks.md` 1.3). Перехват вывода в тесте шире «времени обработки запроса» из сценария, то есть строже. Liquibase берёт тот же `DataSource`, его ошибки тоже теряют `Detail`, это принятый риск в `design.md:69-71` (чтением) | |
| 11 | По README можно запустить в обоих режимах за 10 минут? | ДА | README не менялся; команды для Docker и локального режима полные (чтением). Отдельно сервис не поднимал | |
| 12 | Документация без воды, повторов и устаревших утверждений? | НЕТ | (а) Абзац о журнале PostgreSQL почти дословно дважды: `proposal.md:43-49` (Out of scope) и `design.md:77-88`; оставить в одном месте и сослаться. (б) Решение пользователя «Сценарий и тест» повторено в `proposal.md:18-19` и `design.md:58-60`. (в) `proposal.md:14-15` «агент преподавателя по тегу `lab1` … ставит ⚠️»: утверждение о проверке третьим лицом в репозитории, который он видит, источника в репозитории нет; достаточно «номер зачётки идентифицирует студента». (г) `proposal.md:49` обещает «вопрос пользователю в design.md, Open Questions», а там нет вопроса, только факты и вывод «Ответ пользователя не меняет задачи» (чтением) | minor |
| 13 | Нет секретов, логов, артефактов? | ДА | `git ls-files`: нет `target/`, `.env`, `*.log` (запуском) | |
| 14 | Коммиты в Conventional Commits, каждый делает одно? | ДА | `git log dev..HEAD`: `docs(openspec)`, `test:`, `fix:`; тест (`fbb1cfe`) и исправление (`f1cf85f`) раздельно, в теле теста записано падение 2 из 2 до исправления (запуском) | |
| 15 | Ответы API совпадают в коде, OpenAPI и тестах? | ДА | Ветка API не меняет. `OpenApiIT#everyOperationDeclaresExactlyItsResponseCodes` сверяет `/v3/api-docs` с таблицей `service-runtime`, `admitDeclaresLocation` объявленный `Location`; каждый объявленный код получен в `StudentApiIT` (таблица выше, плюс 400 `nonNumericIdReturns400`, `Location` в `admitCreatesActiveStudent:62`); недокументированных кодов, кроме разрешённых 405/406/415/500, контроллер и `ApiExceptionHandler` не дают (запуском и чтением) | |

Итог: блокирующих 0, важных 0, мелких 3.
Главное, что нужно исправить: слить `takenRecordBookIsNotLogged` с двумя существующими тестами 409 (проверка журнала там же, где проверка БД) и убрать повторы и утверждение о проверке преподавателя из `proposal.md` и `design.md`.

Решения автора по minor раунда 1:
- П. 2 и п. 5 исправлены: отдельный `takenRecordBookIsNotLogged` удалён, проверка журнала (`CapturedOutput`, `doesNotContain("Q5-A")`) добавлена в `admitWithTakenRecordBookReturns409` и `updateWithRecordBookOfAnotherStudentReturns409`, номер в них `Q5-A`. С `logServerErrorDetail: "true"` через `SPRING_APPLICATION_JSON` оба падают на проверке журнала (2 из 2), без него `StudentApiIT` проходит, 89 тестов.
- П. 12 (а), (в), (г) исправлены: в `proposal.md` вместо абзаца о журнале PostgreSQL ссылка на design.md; утверждение о проверке агентом преподавателя убрано; в Open Questions записан вопрос пользователю.
- П. 12 (б) не исправлено, потому что `openspec/config.yaml` требует помечать решение пользователя и в proposal, и в Decisions design.

# Схлопывание fix/log-record-book
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 103 (surefire 5, failsafe 98), упало 0. В выводе прогона ноль строк с `Q5-A`.

| № | Что лишнее | Где (файл:строка) | Что удалить или упростить |
|---|---|---|---|
| 1 | История правок по ревью в решении: «Сначала проверка была отдельным параметризованным тестом (задача 1.1), по ревью её перенесли в эти два теста». Design описывает итоговое решение, а историю уже хранят `tasks.md` 3.1 и отчёт ревью | `openspec/changes/fix-log-record-book/design.md:66-67` | Удалить это предложение |
| 2 | Абзац Context о том, что `@ServiceConnection` подменяет JDBC URL, повторён в решении «Свойство задаётся в настройках пула», и только там он что-то объясняет | `design.md:20-21` и `design.md:50-52` | Удалить абзац из Context, оставить в Decisions |
| 3 | «Тег пересдачи ставит пользователь» дважды: в Out of scope и в Workflow follow-up. Это не рамка изменения, а шаг процесса | `proposal.md:49`, `tasks.md:56` | Убрать из `proposal.md:49`, оставить в follow-up |
| 4 | Javadoc у двух тестов 409 после названия сценария пересказывает проверку под ним («номер не попадает в журнал» = `doesNotContain("Q5-A")`) | `src/test/java/ru/dcaa/students/StudentApiIT.java:82`, `:213` | Сократить до ссылки на сценарий: `/** Ещё сценарий «Занятый номер при приёме» (service-runtime). */` и так же для редактирования |

Решения автора по схлопыванию: убраны все четыре пункта. Из `design.md` удалены история переноса теста (п. 1) и абзац Context про `@ServiceConnection` (п. 2), из Out of scope в `proposal.md` строка о теге пересдачи (п. 3), javadoc двух тестов 409 сокращён до ссылки на сценарий (п. 4). После правок `./mvnw verify` → BUILD SUCCESS, 103 теста (surefire 5, failsafe 98), строк с `Q5-A` в выводе ноль.

# Проверка правок fix/log-record-book
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 103 (surefire 5, failsafe 98), упало 0. `Q5-A` в выводе прогона 0 строк и ни в одном файле `target/failsafe-reports/`, при этом 2 строки `duplicate key` в выводе есть, то есть журнал Hibernate в вывод попадает.

| № | Вопрос | Ответ | Доказательство | Важность |
|---|---|---|---|---|
| 1 | Каждое «убрано» сделано так, как записано? | ДА | `git diff 5264033..HEAD`: п. 1 удалено предложение о задаче 1.1 из `design.md:63`; п. 2 удалён абзац Context про `@ServiceConnection`, объяснение осталось в решении `design.md:48-49` (grep); п. 3 строка о теге удалена из `proposal.md` (grep по `proposal.md` пуст), в follow-up осталась `tasks.md:64`; п. 4 javadoc `StudentApiIT.java:82` и `:213` сокращён до ссылки на сценарий («из service-runtime» вместо предложенного «(service-runtime)», смысл тот же). Числа автора (103 теста, ноль `Q5-A`) совпали с прогоном (запуском и чтением) | |
| 2 | В diff нет изменений сверх решений, кроме отчёта и `tasks.md`? | ДА | `git diff 5264033..HEAD --stat`: `design.md`, `proposal.md`, `StudentApiIT.java`, отчёт, `tasks.md` (раздел 4); каждый hunk в `design.md`, `proposal.md`, `StudentApiIT.java` относится к пунктам 1-4 (чтением) | |
| 3 | Правки не ослабили проверки? | ДА | В `StudentApiIT.java` изменены только две строки javadoc; `assertProblem(..., CONFLICT)`, `count()` / `row(id)` и `doesNotContain("Q5-A")` в `:89-91` и `:219-221` не тронуты; оба теста прошли в `verify` (чтением и запуском) | |

Итог: блокирующих 0, важных 0, мелких 0.
