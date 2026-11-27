# Ревью fix/lab1-input-classes, раунд 1
Прогон: `./mvnw verify` → BUILD SUCCESS; тестов 175 (StudentTest 5, MigrationIT 2, OpenApiIT 8, ConcurrentExpelIT 1, StudentApiIT 159), упало 0. `openspec validate --all --strict` → 3 passed.

| № | Вопрос | Ответ | Доказательство | Важность |
|---|---|---|---|---|
| 1 | Выполнено каждое требование лабы 1? | ДА | Ветка меняет только `OpenApiIT`, `StudentApiIT` и файлы OpenSpec (`git diff dev...HEAD --stat`); `src/main`, `compose.yaml`, `Dockerfile`, README не тронуты. Liquibase и одна таблица: `MigrationIT`; Swagger: `swaggerAndOpenApiAreAvailable`, `OpenApiIT` (запуском) | — |
| 2 | Каждый сценарий покрыт тестом со статусом, телом и БД? | НЕТ | Все клетки таблицы ниже покрыты и зелёные (запуском). Неполные проверки (чтением): (а) `admitAcceptsBoundaryCourseAndLongestValues` (`StudentApiIT.java:94-97`), `updateAcceptsLongestValues` (`:198-203`), `transferAcceptsBoundaryCourseAndLongestGroup` (`:257-263`), `admitWithoutMiddleNameIsAccepted` (`:440-445`), `updateWithoutMiddleNameClearsIt` (`:206-211`) проверяют статус и БД, но не тело ответа: регрессия, при которой ответ отдаёт другие значения, чем сохранены, пройдёт. (б) «В `errors` перечислены ровно нарушившие поля» при нескольких полях сразу проверено только для приёма (`:79-90`, `:390-407`); для PUT (`lastName: ""` и `groupName: ""` вместе) и transfer (`course: 7` и `groupName: ""` вместе) теста нет | minor |
| 3 | Нет лишнего сверх спецификации и лабы? | ДА | Новых классов `src/main`, полей, эндпоинтов и зависимостей нет (`git diff dev...HEAD --stat`, `pom.xml` не менялся). Каждый новый тест соответствует сценарию дельты (чтением) | — |
| 4 | Ошибки не проглатываются и не превращаются в 500 без причины? | НЕТ | Нарушено требование «Формат ошибок» основной спеки: «Ошибки клиента не превращаются в 500». Проверено запуском `target/students.jar` на 18081 против временного `postgres:18`: `POST /api/students` с `"lastName": "Ив\u0000анов"` (JSON-escape) → 500, тело `{"timestamp","status":500,"error","path"}`, не `application/problem+json`; `POST /api/students/1/transfer` с `"groupName": "A\u0000B"` → 500. В журнале `PSQLException: invalid byte sequence for encoding "UTF8": 0x00` → `DataIntegrityViolationException`, которое `StudentService.saveChecked` (`StudentService.java:76-78`) пробрасывает, а у перевода оно всплывает на коммите. `PUT` идёт через тот же `saveChecked`, поэтому даёт то же (чтением, запуском не проверял). Bean Validation NUL пропускает, тестов на этот класс ввода нет. Сырой байт `0x00` в теле даёт 400, это правильно | blocker |
| 5 | Нет дублирования логики и копипасты? | НЕТ | `OpenApiIT.java:126-127`, `:135-136`, `:150-151`: одна и та же проверка `ProblemDetail/properties ... containsAll(body.propertyNames())` три раза. `OpenApiIT.admit` и тело студента (`:141-156`) повторяют `StudentApiIT.post` и `admitJson` (`StudentApiIT.java:509-530`) (чтением) | minor |
| 6 | Нет мёртвого кода и конфигурации? | НЕТ | `@AfterEach cleanTable` в `OpenApiIT.java:61-65` ничего не защищает. В `verify.log` контейнер `postgres:18` создан трижды на четыре IT-класса, строки `Starting StudentApiIT` нет: `StudentApiIT` берёт контекст и БД `OpenApiIT`, а `MigrationIT` (без `@AutoConfigureMockMvc`) живёт в своём контейнере и строки `students` не читает. Изоляцию с `StudentApiIT` держит `TRUNCATE` в `@BeforeEach` (`:57`). Удалить `@AfterEach` вместе с комментарием (запуском, по журналу) | minor |
| 7 | Валидация на границе? | ДА | Ограничения в DTO: `PersonalData.java`, `AdmitStudentRequest.java`, `TransferStudentRequest.java`; типы в `JacksonConfiguration.java`; сервис ввод не проверяет (чтением). Пробелы в правилах описаны в п. 4 и 10 | — |
| 8 | Схему создаёт только Liquibase, `ddl-auto: validate`? | ДА | `application.yaml:15`; changelog не менялся; `MigrationIT` (запуском) | — |
| 9 | Бизнес-правила тестируются без запуска системы? | ДА | `StudentTest` без БД (5 тестов), остальное через MockMvc и Testcontainers в `verify` (запуском) | — |
| 10 | Нет ошибок логики, гонок и пропущенных крайних случаев? | НЕТ | Проверено запуском на 18081 (см. п. 4). (а) `POST /api/students` с `"lastName": "  "` (неразрывные пробелы) → 201, в БД фамилия из пробелов; дельта «Некорректные поля» обещает 400 на «строку из одних пробелов». `@NotBlank` обрезает только символы до U+0020, матрица (`StudentApiIT.java:357`) проверяет лишь ASCII `"   "`. (б) `POST /api/students` с `groupName` из 11 эмодзи (11 символов) → 400 `size must be between 0 and 20`, хотя дельта отклоняет только «длиннее 20 символов», а `VARCHAR(20)` их примет: `@Size` считает UTF-16 единицы. По той же причине 20 эмодзи нарушат «Граничные значения». Нужно либо уточнить в спеке, что такое пробел и символ, либо привести правила к спеке. NUL см. п. 4 | major |
| 11 | По README можно с нуля запустить оба режима за 10 минут? | ДА | README, `compose.yaml`, `Dockerfile`, `.env.example` ветка не меняла (`git diff dev...HEAD --stat`, чтением); `target/students.jar` с `DB_HOST`/`DB_PORT` из окружения стартовал за 19 с (запуском) | — |
| 12 | Документация без воды, повторов и устаревших утверждений? | НЕТ | (а) Комментарий `OpenApiIT.java:61` и `tasks.md` 4.1 утверждают, что `MigrationIT` работает «на той же БД»; по `verify.log` это неверно (см. п. 6). (б) `design.md`, Risks: «время после изменения записать в коммит из задачи 5.1», в сообщении `5194342` времени нет. (в) `tasks.md` 1.1 называет матрицу `invalidFields`, в коде `invalidFieldValues` (`StudentApiIT.java:348`) (чтением) | minor |
| 13 | Нет секретов, логов, артефактов? | ДА | `git ls-files`: нет `.env`, `target/`, `*.log`, кроме `maven-wrapper.jar`; `.gitignore` их закрывает. Неотслеживаемые `.postman/`, `postman/` в ветку не попали (`git status`) | — |
| 14 | Коммиты в Conventional Commits, каждый делает одно? | ДА | `af9b55b`, `441d803`, `bcd31c5` `docs(openspec)` только файлы изменения; `5194342` `test` только два теста, с итогом прогона в сообщении (`git log dev..HEAD --stat`) | — |
| 15 | Контракт API: ответы сервиса, OpenAPI и тесты совпадают? | ДА | Объявлено (`StudentController` и `OpenApiIT.everyOperationDeclaresExactlyItsResponseCodes`) и проверено тестами (`StudentApiIT`): `POST /api/students` 201 с `Location` (`admitCreatesActiveStudent`, `admitDeclaresLocation`), 400, 409; `GET /api/students` 200; `GET /{id}` 200, 400 (`nonNumericIdReturns400`), 404; `PUT /{id}` 200, 400, 404, 409; `transfer` 200, 400, 404, 409; `expel` 200, 400, 404; `DELETE` 204, 400, 404. Схемы: успешные `StudentResponse` (`everySuccessWithBodyIsStudentJson`), ошибки ProblemDetail (`everyErrorIsProblemDetail`), поля реальных тел 400, 404, 409 объявлены в схеме (`OpenApiIT.java:118-152`). 415, 406, 405, 500 спека разрешает не объявлять; ошибочный 500 из п. 4 к контракту не относится (запуском и чтением) | — |

Таблица к п. 2, «статус студента × операция → ответ» (тесты `StudentApiIT`, если не указано иное; все зелёные запуском):

| Статус | Операция | Ответ | Тест |
|---|---|---|---|
| нет записи | приём корректный | 201, `Location`, `ACTIVE` | `admitCreatesActiveStudent` |
| нет записи | приём с некорректным полем (26 строк) | 400, `errors` ровно это поле, `count()` 0 | `invalidFieldReturns400ListsItAndChangesNothing[ADMIT]` |
| нет записи | приём с двумя некорректными полями, `{}`, `{"course":4}` | 400, ровно нарушившие поля | `admitWithInvalidFieldsReturns400AndListsFields`, `emptyAdmitBodyListsEveryRequiredField`, `admitWithOnlyCourseListsMissingPersonalData` |
| нет записи | приём на границах (курс 1 и 6, длины 20 и 100) | 201, значения в БД | `admitAcceptsBoundaryCourseAndLongestValues` |
| нет записи | приём без отчества / с `null` | 201, `middle_name` NULL | `admitWithoutMiddleNameIsAccepted`, `nullMiddleNameIsAccepted` |
| нет записи | приём с чужим типом / лишним полем | 400, `count()` 0 | `valueOfAnotherTypeReturns400AndChangesNothing`, `unknownFieldReturns400AndChangesNothing[ADMIT]` |
| нет записи | приём с занятым номером | 409 | `admitWithTakenRecordBookReturns409` |
| нет записи | GET / PUT / transfer / expel / DELETE | 404 | `getUnknownReturns404`, `modifyingUnknownStudentReturns404` |
| любой | нечисловой `{id}` на пяти операциях | 400 | `nonNumericIdReturns400` |
| ACTIVE | GET, список | 200 | `getReturnsStudent`, `listReturnsAllStudentsInCreationOrderIncludingExpelled` |
| ACTIVE | PUT корректный / без отчества / на границах | 200, БД | `updateChangesPersonalDataAndGroup`, `updateWithoutMiddleNameClearsIt`, `updateAcceptsLongestValues` |
| ACTIVE | PUT с некорректным полем (21 строка) | 400, ровно это поле, строка прежняя | `invalidFieldReturns400ListsItAndChangesNothing[UPDATE]` |
| ACTIVE | PUT с `course`/`status`, чужим типом, лишним полем | 400, строка прежняя | `updateWithCourseOrStatusReturns400AndKeepsRecord`, `valueOfAnotherType...`, `unknownField...[UPDATE]` |
| ACTIVE | PUT чужого номера | 409 | `updateWithRecordBookOfAnotherStudentReturns409` |
| ACTIVE | transfer корректный / на границах | 200, БД | `transferChangesCourseAndGroup`, `transferAcceptsBoundaryCourseAndLongestGroup` |
| ACTIVE | transfer с некорректным полем (10 строк) | 400, ровно это поле, строка прежняя | `invalidFieldReturns400ListsItAndChangesNothing[TRANSFER]` |
| ACTIVE | transfer с чужим типом, лишним полем | 400, строка прежняя | `valueOfAnotherType...`, `unknownField...[TRANSFER]` |
| ACTIVE | transfer на текущий курс | 409 | `transferToCurrentCourseReturns409` |
| ACTIVE | expel / expel во время PUT | 200 / итог `EXPELLED` | `expelKeepsRecordWithCourseAndGroup`, `ConcurrentExpelIT` |
| ACTIVE | DELETE | 204, затем GET 404 | `deleteRemovesRecord` |
| EXPELLED | GET | 200 | `getReturnsExpelledStudent` |
| EXPELLED | PUT / transfer | 409 | `updateExpelledReturns409`, `transferExpelledReturns409` |
| EXPELLED | expel | 200, строка прежняя | `repeatedExpelReturns200AndKeepsRecord` |
| EXPELLED | DELETE | 204 | `deleteRemovesExpelledRecord` |

Итог: блокирующих 1, важных 1, мелких 4.
Главное, что нужно исправить: NUL (`\u0000`) в любом строковом поле даёт 500 вместо 400 на приёме и переводе, а по коду и на редактировании (п. 4); строка из неразрывных пробелов принимается как фамилия, а длина считается в UTF-16, а не в символах (п. 10). Оба случая сначала записать в дельту, затем тест, затем исправление.

Решения автора по раунду 1:
- п. 4, 10: исправлено (дельта, тест `6bc318c` до исправления, исправление `aac9105`). По длине пользователь выбрал уточнить спеку: длина считается в единицах UTF-16, код не меняется.
- п. 2, 6, 12: исправлено.
- п. 5: повтор проверки схемы убран. `OpenApiIT.admit` и тело студента не исправлено, потому что это другой тестовый класс с одним вызовом, а общий класс тестовых помощников ради одного метода был бы абстракцией без второго применения.
