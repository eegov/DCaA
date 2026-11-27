# Tasks

## 0. Подтверждение плана

- [x] 0.1 Пользователь прочитал proposal, дельту, design и tasks. Его ответ записан в proposal строкой
  «Решение пользователя: план одобрен? → <ответ>» отдельным коммитом (только текст) до первого коммита тестов или кода
  в `src/`. Проверка: в `git log` этот коммит идёт раньше коммита теста из 1.1

## 1. Номер зачётки вне журнала

- [x] 1.1 `StudentApiIT`: параметризованный тест `takenRecordBookIsNotLogged` на оба сценария требования
  «Номер зачётки не попадает в журнал» (`POST /api/students` с занятым номером и `PUT /api/students/{id}` с номером
  другого студента), номер `Q5-A`, вывод перехватывает `OutputCaptureExtension`. Тест проверяет 409 и то, что вывод
  не содержит `Q5-A`. Запустить до исправления:
  `.\mvnw.cmd verify "-Dit.test=StudentApiIT#takenRecordBookIsNotLogged" "-Dtest=NoSuchTest" "-Dsurefire.failIfNoSpecifiedTests=false"`.
  Ожидаемо падают оба случая на проверке журнала, а не на статусе; число падений и строку из вывода записать
  в коммит теста
- [x] 1.2 `application.yaml`: `spring.datasource.hikari.data-source-properties.logServerErrorDetail: false`
  с комментарием, зачем. Проверка: команда из 1.1 проходит, в `target/failsafe-reports` и выводе прогона
  нет `already exists`, остальные тесты `StudentApiIT` проходят (`-Dit.test=StudentApiIT`)
- [x] 1.3 Ручная проверка в контейнере: сервис из ветки в своём Compose-проекте на свободных портах, контейнеры
  проекта `dcaa` не трогать.
  `$env:DB_PORT="55442"; $env:APP_PORT="8091"; docker compose -p dcaa-logs --profile app up -d --build`,
  два `POST /api/students` с номером `Q5-A` (второй даёт 409), затем
  `docker compose -p dcaa-logs logs app | Select-String "Q5-A"` ничего не находит, а
  `docker compose -p dcaa-logs logs app | Select-String "uq_students_record_book"` находит предупреждение Hibernate.
  После проверки `docker compose -p dcaa-logs --profile app down` (`-v` запрещает хук `guard.js`). Результат записать под задачей
  Проверено на Windows 11 (образ собран из ветки, БД на 55442, сервис на 8091): первый `POST` вернул 201,
  второй 409 с `"detail":"Номер зачётки Q5-A уже занят"`. В журнале `app` ноль строк с `Q5-A`, есть
  `WARN ... org.hibernate.orm.jdbc.error : ERROR: duplicate key value violates unique constraint "uq_students_record_book"`
  без `Detail`. В журнале `db` одна строка с `Q5-A` (`DETAIL` сервера, вне рамок, см. design.md, Open Questions).
  Volume `dcaa-logs_students-data` остался после `down`

## 2. Проверка

- [x] 2.1 `openspec validate fix-log-record-book --strict` проходит
- [x] 2.2 `./mvnw verify` проходит до ревью
- [x] 2.3 Ревью в чистом контексте (скилл `code-review`): раунды, пока в последнем нет blocker и major
- [x] 2.4 Схлопывание и проверка правок по нему (шаги 4-6 скилла `code-review`), затем повторный `./mvnw verify`
  проходит на итоговом коде ветки

## 3. Исправления по ревью, раунд 1 (`docs/reviews/fix-log-record-book.md`)

- [x] 3.1 Проверка журнала из 1.1 перенесена в `admitWithTakenRecordBookReturns409` и
  `updateWithRecordBookOfAnotherStudentReturns409` (номер `Q5-A`), `takenRecordBookIsNotLogged` удалён: теперь журнал
  проверяется там же, где ответ и состояние БД. С `logServerErrorDetail: "true"` оба теста падают на проверке журнала,
  без него `StudentApiIT` проходит (п. 2, п. 5)
- [x] 3.2 `proposal.md`: абзац о журнале PostgreSQL заменён ссылкой на design.md, убрано утверждение о проверке
  агентом преподавателя; `design.md`: решение о тесте описывает перенос, в Open Questions записан вопрос пользователю (п. 12)

## 4. Исправления по ревью, схлопывание

- [x] 4.1 `design.md`: удалены история переноса теста из решения о тесте и абзац Context про `@ServiceConnection`,
  который повторял решение «Свойство задаётся в настройках пула» (п. 1, п. 2)
- [x] 4.2 `proposal.md`: из Out of scope убрана строка о теге пересдачи, она остаётся в Workflow follow-up (п. 3)
- [x] 4.3 Javadoc `admitWithTakenRecordBookReturns409` и `updateWithRecordBookOfAnotherStudentReturns409` сокращён
  до ссылки на сценарий; `./mvnw verify` проходит, 103 теста (п. 4)

## Workflow follow-up

- Архивировать изменение, влить `fix/log-record-book` в dev через `git merge --no-ff` по разрешению пользователя.
- Журнал PostgreSQL (design.md, Open Questions): отдельное изменение после слияния `feature/app-healthcheck`,
  если пользователь решит закрывать.
- Тег пересдачи ставит пользователь.
