# Замер производительности

Сколько отвечает `GET /api/students` при разном числе студентов и сколько длится старт сервиса с миграцией.
Список отдаётся целиком, без страниц, поэтому время ответа и его размер растут вместе с таблицей.

## Как повторить

Команды для PowerShell, сервис и БД в Docker (как в README, раздел «Запуск»).

1. Поднять сервис на чистой БД и посмотреть время старта и миграции:
   ```powershell
   docker compose --profile app up -d --build
   docker compose logs app | Select-String "ran successfully|Started StudentsApplication"
   ```
   Строка `ChangeSet ... ran successfully in N ms` показывает время миграции, `Started StudentsApplication in N seconds`
   время старта целиком. На уже заполненной БД миграция не выполняется, в логе будет `Previously run: 1`.

2. Залить N студентов (здесь 10 000). Скрипт `docs/sql/seed-students-n.sql` берёт N из переменной psql `n`:
   ```powershell
   docker compose cp docs/sql/seed-students-n.sql db:/tmp/seed-n.sql
   docker compose exec db psql -U students -d students -v n=10000 -f /tmp/seed-n.sql
   ```
   Перед следующим объёмом старые записи удалить:
   ```powershell
   docker compose exec db psql -U students -d students -c "DELETE FROM students WHERE record_book_number LIKE 'PERF-%'"
   ```

3. Замерить список: три запроса на прогрев, потом двадцать замеров, медиана, минимум и максимум в миллисекундах:
   ```powershell
   1..3 | ForEach-Object { curl.exe -s -o NUL http://localhost:8080/api/students }
   $t = 1..20 | ForEach-Object { [double](curl.exe -s -o NUL -w "%{time_total}" http://localhost:8080/api/students) * 1000 } | Sort-Object
   "медиана {0:N0} мс, мин {1:N0}, макс {2:N0}" -f (($t[9] + $t[10]) / 2), $t[0], $t[-1]
   curl.exe -s -o NUL -w "%{size_download} байт`n" http://localhost:8080/api/students
   docker stats --no-stream --format "{{.MemUsage}}" dcaa-app-1
   ```
   В Linux и macOS то же самое делает
   `for i in $(seq 20); do curl -s -o /dev/null -w "%{time_total}\n" http://localhost:8080/api/students; done | sort -n`.

Время `time_total` у curl включает выборку из БД, сборку JSON и передачу ответа через порт, опубликованный Docker.

Чтобы не задеть рабочие контейнеры, замер ниже снят в отдельном проекте Compose: `docker compose -p dcaa-perf ...`,
с `DB_PORT=55491` и `APP_PORT=8091` в окружении. Тогда в командах выше `-p dcaa-perf` добавляется к каждой
`docker compose`, порт в адресе меняется на 8091, а контейнер называется `dcaa-perf-app-1`.

## Окружение

Замер 27 ноября 2026 года.

- Windows 11 Pro (сборка 26300), Intel Core i5-12450H (8 ядер, 12 потоков), 15,7 ГБ памяти.
- Docker Desktop, Docker Engine 29.8.2 на WSL2 (ядро 6.18.33.2). Виртуальной машине Docker доступны 12 CPU и 7,6 ГиБ.
- Сервис в контейнере из `Dockerfile`: Temurin JRE 25.0.5.1, Spring Boot 4.1.2. Размер кучи не задан,
  JVM взяла четверть памяти виртуальной машины: до 1,9 ГиБ.
- PostgreSQL 18.7 (образ `postgres:18`).
- curl 8.22.0 для Windows, запросы с хоста.

## Результаты

### Список студентов

20 запросов после трёх на прогрев, кроме миллиона. Размер ответа в десятичных единицах (1 МБ = 10⁶ байт).
Память: что показал `docker stats` для контейнера сервиса после замеров.

| Студентов | Размер ответа | Медиана | Мин | Макс | Память контейнера |
|---|---|---|---|---|---|
| 100 | 17 КБ | 12 мс | 9 мс | 32 мс | 338 МиБ |
| 10 000 | 1,7 МБ | 59 мс | 29 мс | 97 мс | 362 МиБ |
| 30 000 | 5,2 МБ | 124 мс | 91 мс | 175 мс | 461 МиБ |
| 100 000 | 17,3 МБ | 374 мс | 301 мс | 512 мс | 791 МиБ |
| 1 000 000 | 172,7 МБ | три запроса: 6 943, 16 332 и 4 746 мс | | | 1,4-1,8 ГиБ |

Числа плавают от прогона к прогону: в первом прогоне той же командой на 100 000 студентов медиана была 577 мс
(от 355 до 1 108 мс). На миллионе все три ответа пришли с кодом 200, но память контейнера дошла до 1,8 ГиБ
при потолке кучи 1,9 ГиБ.

### Старт и миграция

| Запуск | Миграция `001-create-students` | `Started StudentsApplication in` |
|---|---|---|
| Чистая БД, первый старт сразу после сборки образа | 37 мс | 13,3 с |
| Чистая БД, образ уже собран | 20 мс | 6,3 с |
| Перезапуск, в БД 1 000 000 студентов, миграция не нужна | не выполнялась | 7,1 с |

Миграция занимает десятки миллисекунд из нескольких секунд старта: единственный changeset создаёт пустую таблицу.
От числа строк время старта не зависит, потому что Liquibase при старте только сверяет журнал `databasechangelog`.
