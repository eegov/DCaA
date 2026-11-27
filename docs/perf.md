# Замер производительности

Сколько отвечает `GET /api/students` при разном числе студентов и сколько длится старт сервиса с миграцией.
Список отдаётся целиком, без страниц, поэтому время ответа и его размер растут вместе с таблицей.

## Как повторить

Замер идёт в отдельном проекте Compose `dcaa-perf` со своими портами и volume, рабочие контейнеры и данные
он не трогает. Команды для PowerShell, сервис и БД в Docker.

1. Задать порты и поднять сервис на чистой БД:
   ```powershell
   $env:DB_PORT = '55491'; $env:APP_PORT = '8091'
   docker compose -p dcaa-perf --profile app up -d --build
   docker compose -p dcaa-perf logs -f app
   ```
   Когда в логе появится `Started StudentsApplication in N seconds`, выйти из `logs -f` (Ctrl+C).
   Время миграции в строке `ChangeSet db/changelog/001-create-students.sql::... ran successfully in Nms`.

2. Залить N студентов (здесь 10 000) и перезапустить сервис, чтобы память JVM не копилась от прошлых объёмов.
   Скрипт `docs/sql/seed-students-n.sql` берёт N из переменной psql `n`:
   ```powershell
   docker compose -p dcaa-perf cp docs/sql/seed-students-n.sql db:/tmp/seed-n.sql
   docker compose -p dcaa-perf exec db psql -U students -d students -c "DELETE FROM students WHERE record_book_number LIKE 'PERF-%'"
   docker compose -p dcaa-perf exec db psql -U students -d students -v n=10000 -f /tmp/seed-n.sql
   docker compose -p dcaa-perf restart app
   docker compose -p dcaa-perf logs --since 1m app | Select-String "Previously run|Started StudentsApplication"
   ```
   Нужна последняя строка `Started`: если она старше перезапуска, повторить команду через несколько секунд.
   После перезапуска миграция не выполняется, в логе будет `Previously run:` со значением 1.

3. Замерить список: три запроса на прогрев, потом двадцать замеров, медиана, минимум и максимум в миллисекундах,
   размер ответа в байтах и память контейнера сервиса:
   ```powershell
   $url = 'http://localhost:8091/api/students'
   1..3 | ForEach-Object { curl.exe -s -o NUL $url }
   $t = 1..20 | ForEach-Object { [double](curl.exe -s -o NUL -w "%{time_total}" $url) * 1000 } | Sort-Object
   "медиана {0:N0} мс, мин {1:N0}, макс {2:N0}" -f (($t[9] + $t[10]) / 2), $t[0], $t[-1]
   curl.exe -s -o NUL -w "%{size_download}\n" $url
   docker stats --no-stream --format "{{.MemUsage}}" dcaa-perf-app-1
   ```
   `curl.exe` здесь штатный из Windows (`C:\Windows\System32\curl.exe`). Время `time_total` включает выборку из БД,
   сборку JSON и передачу ответа через порт, опубликованный Docker.

   В Linux и macOS вместо `$env:...` пишется `export DB_PORT=55491 APP_PORT=8091`, а замер выглядит так:
   ```bash
   url=http://localhost:8091/api/students
   for i in 1 2 3; do curl -s -o /dev/null $url; done
   for i in $(seq 20); do curl -s -o /dev/null -w "%{time_total}\n" $url; done | sort -n |
     awk '{a[NR]=$1*1000} END {printf "медиана %.0f мс, мин %.0f, макс %.0f\n", (a[10]+a[11])/2, a[1], a[NR]}'
   curl -s -o /dev/null -w "%{size_download}\n" $url
   docker stats --no-stream --format "{{.MemUsage}}" dcaa-perf-app-1
   ```

4. Старт на чистой БД при уже собранном образе: удалить volume проекта и поднять снова без `--build`:
   ```powershell
   docker compose -p dcaa-perf --profile app down -v
   docker compose -p dcaa-perf --profile app up -d
   ```

5. Убрать проект после замера (удаляются только контейнеры и данные `dcaa-perf`):
   ```powershell
   docker compose -p dcaa-perf --profile app down -v
   ```

## Окружение

Замер 27 ноября 2026 года.

- Windows 11 Pro (сборка 26300), Intel Core i5-12450H (8 ядер, 12 потоков), 15,7 ГБ памяти.
- Docker Desktop, Docker Engine 29.8.2 на WSL2 (ядро 6.18.33.2). Виртуальной машине Docker доступны 12 CPU и 7,6 ГиБ.
- Сервис в контейнере из `Dockerfile`: Temurin JRE 25.0.5.1, Spring Boot 4.1.2. Размер кучи не задан,
  JVM взяла четверть памяти виртуальной машины: до 1,9 ГиБ (`MaxHeapSize` 2 046 820 352 байта).
- PostgreSQL 18.7 (образ `postgres:18`).
- curl 8.22.0 для Windows, запросы с хоста.

## Результаты

### Список студентов

Перед каждым объёмом сервис перезапускался, потом три запроса на прогрев и 20 замеров (на миллионе 3 замера).
Размер ответа в десятичных единицах (1 МБ = 10⁶ байт). Память: что показал `docker stats` для контейнера сервиса
после замеров. Это вся память процесса (куча, metaspace, стеки потоков, буферы), а не заполненность кучи.

| Студентов | Размер ответа | Медиана | Мин | Макс | Память контейнера |
|---|---|---|---|---|---|
| 100 | 17 КБ | 22 мс | 8 мс | 57 мс | 308 МиБ |
| 10 000 | 1,7 МБ | 43 мс | 27 мс | 127 мс | 332 МиБ |
| 30 000 | 5,2 МБ | 123 мс | 104 мс | 221 мс | 525 МиБ |
| 100 000 | 17,3 МБ | 426 мс | 342 мс | 1 403 мс | 790 МиБ |
| 1 000 000 | 173,6 МБ | 4 014 мс | 3 802 мс | 4 675 мс | 2 021 МиБ |

Числа плавают от прогона к прогону. 10 000 студентов я мерил трижды подряд: медианы 43, 50 и 44 мс. Ещё два прогона
при проверке команд этого документа дали 54 и 46 мс.
100 000 дважды: 426 и 369 мс. На миллионе все ответы пришли с кодом 200. Заполненность кучи не измерялась,
поэтому запас до `OutOfMemoryError` неизвестен.

### Старт и миграция

| Запуск | Миграция `001-create-students` | `Started StudentsApplication in` |
|---|---|---|
| Чистая БД, образ уже собран (шаг 4) | 20 мс | 6,3 с |
| Перезапуск после заливки, от 100 до 1 000 000 студентов (шаг 2) | не выполнялась | от 5,3 до 6,7 с |

Миграция занимает десятки миллисекунд из нескольких секунд старта: единственный changeset создаёт пустую таблицу.
С миллионом строк сервис стартовал за 6,7 с, с сотней за 5,8 с: при старте Liquibase сверяет только
журнал `databasechangelog`, а таблицу студентов не читает.

Чистую БД для этого замера я получил не через `down -v`, а новым именем проекта (`-p dcaa-perf-clean`):
у нового проекта свой пустой volume, результат тот же.

## Границы применимости

Список без пагинации годится, пока в таблице не больше 10 000 студентов. После этого `GET /api/students`
надо пересматривать: добавлять страницы или фильтры отдельным изменением OpenSpec, потому что это меняет поведение API.

Критерий: медиана ответа до 100 мс на машине из раздела «Окружение». Порог я выбрал сам, по оценке
Якоба Нильсена: 0,1 с это предел, при котором пользователю кажется, что система отвечает сразу
([Response Times: The 3 Important Limits](https://www.nngroup.com/articles/response-times-3-important-limits/)).
По таблице выше:

- на 10 000 студентов медиана от 43 до 54 мс в пяти прогонах, ответ 1,7 МБ;
- на 30 000 уже 123 мс и 5,2 МБ, порог пройден;
- на 100 000 ответ весит 17,3 МБ, медиана 369 и 426 мс в двух прогонах;
- на миллионе запрос идёт около 4 с, а контейнер сервиса занимает почти 2 ГиБ.

Между 10 000 и 30 000 точек нет, поэтому где именно медиана переходит 100 мс, не измерено.
Предел взят по последней точке, где критерий выполнен с запасом. Учебный сид `docs/sql/seed-students.sql`
на 100 записей в него укладывается.
