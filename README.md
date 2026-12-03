# DCaA: учёт студентов

Лабораторные работы по курсу «Распределённые вычисления и приложения», вариант 2.
В лабораторной 2 к сервису учёта студентов добавлены сервис отчётов и шлюз. В лабораторной 3 сервис отчётов
закрыт снаружи: отчёт отдаёт сервис студентов, а список он получает у сервиса отчётов через RestTemplate.

- Требования: [docs/labs-requirements.md](docs/labs-requirements.md)
- Спецификация поведения: [openspec/specs/](openspec/specs/); изменение лабы 1 с решениями и задачами:
  [openspec/changes/archive/2026-11-20-lab1-students-service/](openspec/changes/archive/2026-11-20-lab1-students-service/)
- Как устроена агентская обвязка и как её подключить после клонирования: [docs/harness.md](docs/harness.md)

## Операции через шлюз

| Операция | Запрос |
|---|---|
| Принять студента | `POST /api/students` |
| Список / один студент | `GET /api/students`, `GET /api/students/{id}` |
| Изменить зачётку, ФИО, группу | `PUT /api/students/{id}` |
| Перевести на курс | `POST /api/students/{id}/transfer` |
| Отчислить (запись остаётся) | `POST /api/students/{id}/expel` |
| Удалить запись | `DELETE /api/students/{id}` |
| Отчёт со всеми студентами, включая отчисленных | `GET /api/students/report` |

Курс от 1 до 6, статус `ACTIVE` или `EXPELLED`. Отчисленного нельзя редактировать и переводить,
перевод возможен только на другой курс. Поля, которых нет в описании операции, отклоняются.
Ошибки возвращаются в формате `application/problem+json`: 400 некорректные данные, 404 нет студента, 409 конфликт.
Отчёт: 502, если сервис отчётов недоступен или ответил ошибкой, 504, если он принял запрос, но не ответил за 5 с.

В БД одна таблица `students`. Её создаёт Liquibase при старте
(`students/src/main/resources/db/changelog/`), Hibernate только сверяет сущность со схемой.
Сервис отчётов читает ту же таблицу и возвращает записи по возрастанию идентификатора.
Сервис студентов запрашивает у него этот список (`GET /api/reports/students`, в контейнерах по адресу `reports:8082`) и отдаёт клиенту.

## Что нужно установить

Работает одинаково на Windows, Linux и macOS. Различается только имя Maven Wrapper:
`.\mvnw.cmd` в PowerShell, `./mvnw` в bash/zsh.

- Docker Desktop или Docker Engine с Compose v2: для БД и интеграционных тестов.
- JDK 25: для запуска сервисов на хосте и тестов. Укажите каталог JDK 25 в `JAVA_HOME`.
  Maven ставить не нужно.

Настройки по умолчанию лежат в `.env.example`. Чтобы их поменять (например, если порт 5432 занят),
скопируйте файл в `.env` и правьте там. Этот файл читают Compose и сервисы при локальном запуске.

## Запуск

| Сервис | Адрес на хосте | Назначение |
|---|---|---|
| `gateway` | `http://localhost:8080` | Все запросы клиента, включая отчёт; передаёт их сервису студентов |
| `students` | `http://localhost:8081` | Операции над студентами, Swagger и проверка готовности |
| `reports` | только внутри сети (локально `http://localhost:8082`) | Список для отчёта, его запрашивает сервис студентов |

**Всё в Docker.** Сервисы и БД находятся в сети `students`. Имя БД внутри сети для подключения: `db`.
```powershell
docker compose --profile app up -d --build --wait
```
Compose ждёт готовности `db` и `students`. Команда `docker compose --profile app ps` показывает
у обоих состояние `healthy`. У `gateway` и `reports` нет проверок готовности. Если сразу после запуска
запрос не проходит, дождитесь сообщений `Started GatewayApplication` и `Started ReportsApplication` в логах.

При переходе с лабы 1 добавьте к команде запуска `--remove-orphans`,
чтобы Compose убрал старый контейнер `app`, занимавший порт шлюза.

**Сервисы локально, БД в Docker.** Поднимите БД, затем запустите каждый сервис в отдельном терминале из корня проекта.
```powershell
docker compose up -d db
.\mvnw.cmd -pl students spring-boot:run
.\mvnw.cmd -pl reports spring-boot:run
.\mvnw.cmd -pl gateway spring-boot:run
```

Оба запроса через шлюз возвращают массив студентов. На пустой БД массивы пустые.

```powershell
curl.exe http://localhost:8080/api/students
curl.exe http://localhost:8080/api/students/report
```

В Linux и macOS используйте `curl` в обеих командах.

Заголовок `Location` в ответах через шлюз строится по переменной окружения `GATEWAY_PUBLIC_URL`
(по умолчанию `http://localhost:8080`, в Compose `http://localhost:<GATEWAY_PORT>`), а не по заголовку `Host` запроса.
Клиент с другой машины получит ссылку на `localhost`, пока в переменной не указан адрес, по которому он обращается к шлюзу.

Swagger UI доступен по адресу [localhost:8081/swagger-ui.html](http://localhost:8081/swagger-ui.html).
Проверка готовности сервиса студентов доступна по адресу [localhost:8081/actuator/health](http://localhost:8081/actuator/health).

Контейнеры останавливает `docker compose --profile app down`, данные при этом остаются в volume.
С флагом `-v` volume удалится вместе с данными.

Если сервис не стартует с ошибкой `password authentication failed`, значит volume создан раньше с другим
паролем: образ PostgreSQL берёт пароль из `.env` только при первой инициализации пустого volume.
Помогает `docker compose --profile app down -v` и снова `up` (данные при этом удалятся).

## Проверка через Postman

Импортируйте [коллекцию DCaA](docs/postman/dcaa.postman_collection.json) и запустите её через Collection Runner.
Коллекция принимает и отчисляет студента через шлюз, сверяет `Location` и статус в отчёте,
проверяет, что старый путь отчёта `/api/reports/students` через шлюз закрыт (404), неизвестный маршрут
и прямой доступ к сервису студентов. Каждый прогон создаёт отдельную запись.
Если меняли порты публикации в Compose, обновите переменные коллекции `gateway` и `students`.

Что сервис отчётов снаружи недоступен, Postman показать не может (закрытый порт он считает ошибкой соединения),
поэтому это проверяется руками. Первая команда отвечает `no port 8082/tcp`, вторая завершается ошибкой соединения:
```powershell
docker compose --profile app port reports 8082
curl.exe http://localhost:8082/api/reports/students
```
Без сервиса отчётов (`docker compose stop reports`) отчёт через шлюз отвечает 502, после `docker compose start reports` снова 200.

## Пример через Swagger UI

В Swagger UI у каждой операции есть кнопка **Try it out**, после неё **Execute** отправляет запрос,
а ниже видны код ответа, заголовки и тело.

1. `POST /api/students`: Try it out, Execute с готовым примером тела. Ответ 201, в заголовке `location`
   адрес новой записи, в теле `id` и статус `ACTIVE`. Повторный Execute с тем же номером зачётки даёт 409.
2. `GET /api/students/{id}`: в поле `id` число из ответа шага 1. Ответ 200 с тем же студентом.
3. `POST /api/students/{id}/transfer`: тот же `id` и тело
   ```json
   {"course": 3, "groupName": "ПИбд-31"}
   ```
   Ответ 200, у студента курс 3 и новая группа. Тот же запрос ещё раз даёт 409: студент уже на 3 курсе.
4. Ошибка типа: в теле шага 1 замените `"Иван"` на `123`. Ответ 400, запись не создаётся:
   имя должно быть строкой.

Коды ответов каждой операции перечислены в её разделе **Responses**, ошибки там описаны схемой `ProblemDetail`.

## Как заглянуть в БД

Таблицу `students` создаёт Liquibase при первом старте сервиса, поэтому до запуска сервиса БД пустая.
psql запускается внутри контейнера `db`, ставить его на компьютер не нужно.
В командах ниже `students` это `DB_USER` и `DB_NAME` по умолчанию; если меняли их в `.env`, подставьте свои значения.
```powershell
docker compose exec db psql -U students -d students
```
Внутри psql: `\dt` показывает таблицы, `\d students` структуру, `SELECT * FROM students;` данные, `\q` выход.

Тестовые данные (100 студентов) лежат в `docs/sql/seed-students.sql`. Файл нужно сначала скопировать в контейнер:
```powershell
docker compose cp docs/sql/seed-students.sql db:/tmp/seed.sql
docker compose exec db psql -U students -d students -f /tmp/seed.sql
```
Удалить их: `DELETE FROM students WHERE record_book_number LIKE 'SEED-%';` внутри psql.

Список `GET /api/students` отдаётся без страниц. Сколько он отвечает на 100-1 000 000 студентов и до какого
объёма это приемлемо: [docs/perf.md](docs/perf.md).

## Тесты

```powershell
.\mvnw.cmd verify
```
`StudentTest` проверяет правила без БД, а `GatewayRoutingTest` проверяет шлюз на HTTP-заглушке сервиса студентов.
Интеграционные `*IT` поднимают свою PostgreSQL через Testcontainers,
поэтому нужен запущенный Docker. Рабочую БД тесты не трогают.

## Почему такой стек

Решения с причинами, включая выбор Java 25 и Spring Boot: [design.md](openspec/changes/archive/2026-11-20-lab1-students-service/design.md).
