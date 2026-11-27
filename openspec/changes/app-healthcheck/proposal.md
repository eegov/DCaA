# Proposal

## Why

Оценка лабы 1 по коммиту `cc81fca` сняла балл в критерии «Docker Compose и воспроизводимость» за две вещи.
Первая: у сервиса `app` нет healthcheck, а статус `Up` сам по себе не подтверждает, что HTTP уже отвечает.
Вторая: образы заданы плавающими тегами (`postgres:18`, `eclipse-temurin:25-jdk`, `eclipse-temurin:25-jre`),
поэтому тот же коммит через месяц соберётся на других версиях PostgreSQL и JDK.

Решение пользователя: healthcheck сервиса app вернуть или только записать, почему его нет? → Вернуть.

Решение пользователя: фиксировать образы точным тегом или digest? → Точным тегом.

Решение пользователя: проба через curl, установленный в образ, или через bash и `/dev/tcp`? → Оставить curl.

Решение пользователя: план одобрен? → Одобрен.

## What Changes

- Сервис публикует `GET /actuator/health`: 200 и `status` `UP`, когда он принимает HTTP-запросы и получает соединение с БД.
  Остальные эндпоинты actuator (`env`, `beans` и другие) по HTTP недоступны.
- В `compose.yaml` у `app` появляется healthcheck по этому адресу: `docker compose ps` показывает `app` в состоянии
  `healthy`, а `docker compose --profile app up -d --build --wait` возвращается только тогда, когда сервис отвечает.
- В runtime-образ ставится `curl`: в `eclipse-temurin:25.0.5.1_2-jre` нет ни `curl`, ни `wget` (проверено запуском).
- Образы фиксируются точными тегами: `postgres:18.7` в `compose.yaml` и в Testcontainers,
  `eclipse-temurin:25.0.5.1_2-jdk` и `eclipse-temurin:25.0.5.1_2-jre` в `Dockerfile`.
- README: команда полного запуска получает `--wait`, и рядом сказано, как увидеть `healthy`.

## Capabilities

### New Capabilities
<!-- нет -->

### Modified Capabilities
- `service-runtime`: контейнерный запуск сообщает о готовности сервиса через healthcheck; появляются требования
  «Проверка готовности» (эндпоинт health) и «Точные версии образов».

## Out of scope

- digest вместо тега и автоматическое обновление тегов (Renovate, Dependabot): пользователь выбрал точный тег.
- Healthcheck для режима «сервис локально, БД в Docker»: там сервис запускает Maven на хосте, Compose его не видит.
- `depends_on` на `app`: сервиса, который ждал бы `app`, в лабе 1 нет; шлюз и другие сервисы появятся в следующих лабах.
- Детали health (`show-details`), отдельный порт management, настройка readiness и liveness probes для Kubernetes,
  метрики и другие эндпоинты actuator: лаба 1 их не требует. Подпути `/actuator/health/liveness` и `/readiness`
  Spring Boot публикует сам по умолчанию, изменение их не настраивает и не выключает (design.md).
- Healthcheck `db` и его параметры: он уже есть и работает.
- Фиксация версии пакета `curl` в образе: см. design.md, Risks.

## Impact

`pom.xml` (зависимость `spring-boot-starter-actuator`), `Dockerfile`, `compose.yaml`,
`PostgresTestConfiguration.java`, новый интеграционный тест, README. Контракт `/api/students` и схема БД не меняются.
