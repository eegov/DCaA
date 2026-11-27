# Tasks

## 0. Подтверждение плана

- [x] 0.1 Пользователь прочитал proposal, дельту, design и tasks. Его ответ записан в proposal строкой
  «Решение пользователя: план одобрен? → <ответ>» отдельным коммитом (только текст) до первого коммита
  в `src/`, `pom.xml`, `Dockerfile` или `compose.yaml`. Проверка: в `git log` этот коммит идёт раньше коммита из 1.1

## 1. Точные теги образов

- [x] 1.1 `compose.yaml`: `postgres:18.7`; `PostgresTestConfiguration.java`: `new PostgreSQLContainer("postgres:18.7")`.
- [x] 1.2 `Dockerfile`: `eclipse-temurin:25.0.5.1_2-jdk` в стадии сборки и `eclipse-temurin:25.0.5.1_2-jre` в runtime-стадии.
  Проверка сценария «Теги в репозитории» для 1.1 и 1.2: `git grep -n -E "(postgres|temurin):" -- compose.yaml Dockerfile src`
  находит ровно четыре строки, все с тегами выше
- [x] 1.3 Сценарий «Обе архитектуры», ручная проверка: для трёх тегов
  `docker buildx imagetools inspect <образ>` (или `docker manifest inspect`) показывает `linux/amd64` и `linux/arm64`

## 2. Эндпоинт health

- [x] 2.1 `pom.xml`: зависимость `spring-boot-starter-actuator` без версии; `application.yaml` не меняется.
  Проверка: `./mvnw -q dependency:tree -Dincludes=org.springframework.boot:spring-boot-starter-actuator` её показывает
- [x] 2.2 Интеграционный тест `HealthIT` (MockMvc, `PostgresTestConfiguration`): сценарий «Сервис готов» (200,
  `status` равен `UP`, нет `components` и `details`) и сценарий «Только health» (`/actuator/env` и `/actuator/beans` дают 404).
  Проверка: `./mvnw verify -Dit.test=HealthIT` проходит, а `OpenApiIT` проходит без правок (actuator не попал в OpenAPI)

## 3. Healthcheck контейнера

- [x] 3.1 `Dockerfile`, runtime-стадия до `USER 10001`: установка `curl` из apt с `--no-install-recommends`
  и очисткой `/var/lib/apt/lists`. Проверка: `docker build -t dcaa-healthcheck-app .` проходит,
  `docker run --rm --entrypoint curl dcaa-healthcheck-app --version` печатает версию
- [x] 3.2 `compose.yaml`, сервис `app`: `healthcheck` с `["CMD", "curl", "-fsS", "http://localhost:8080/actuator/health"]`,
  `interval: 5s`, `timeout: 3s`, `retries: 3`, `start_period: 60s`. Проверка: `docker compose --profile app config -q` проходит
- [x] 3.3 Сценарии «Полный контейнерный запуск» и «Готовность контейнера сервиса», ручная проверка в отдельном
  проекте Compose, не трогая контейнеры `dcaa`: `$env:DB_PORT="55433"; $env:APP_PORT="8081";
  docker compose -p dcaa-healthcheck --profile app up -d --build --wait` завершается с кодом 0,
  `docker compose -p dcaa-healthcheck --profile app ps` показывает `healthy` у `app` и `db`,
  `curl.exe http://localhost:8081/api/students` отвечает 200
- [x] 3.4 Сценарий «Потеря БД», ручная проверка в том же проекте: `docker stop dcaa-healthcheck-db-1`
  (не `docker compose stop db`: Compose может остановить вместе с БД и зависящий от неё `app`), через 60 с `docker compose -p dcaa-healthcheck --profile app ps` показывает `app` в состоянии `unhealthy`.
  В конце `docker compose -p dcaa-healthcheck --profile app down` (без `-v`: удаление volume запрещает хук проекта)

## 4. Документация

- [x] 4.1 README, раздел «Запуск»: команда полного запуска `docker compose --profile app up -d --build --wait`
  и одно предложение, что команда возвращается, когда сервис ответил на проверку готовности, а `docker compose --profile app ps`
  показывает `healthy`. Проверка: команда из README выполняется как написано (прогон из 3.3)

## 5. Проверка

- [x] 5.1 `openspec validate app-healthcheck --strict` проходит
- [ ] 5.2 Ревью в чистом контексте (скилл `code-review`)
- [ ] 5.3 `./mvnw verify` проходит

## Workflow follow-up

- Архивировать изменение и влить `feature/app-healthcheck` в dev через `git merge --no-ff`.
- Тег только по просьбе пользователя.

## 6. Исправления по ревью, раунд 1

- [x] 6.1 Объяснение пробы: в `compose.yaml` и design сказано, что без БД проба падает по `timeout: 3s`, а не на 503; время до `unhealthy` в design по замеру (п. 10, 12)
- [x] 6.2 Подпути `/actuator/health/liveness` и `/readiness` из умолчаний Spring Boot описаны в design и в Out of scope proposal (п. 3, 12)

## 7. Исправления по ревью, схлопывание

- [x] 7.1 `HealthIT` проверяет тело через `bodyJson()`, как `StudentApiIT`, без ручного разбора JSON (п. 1)
- [x] 7.2 design: убраны расчёт времени до `unhealthy` (остались замеры), повтор довода «лаба 1 не требует», устаревший абзац об образах и будущее время у `OpenApiIT`; два абзаца об умолчаниях actuator слиты в один (п. 2, 3, 5, 6, 7)
- [x] 7.3 proposal: про умолчания actuator осталась только ссылка на design (п. 4)
