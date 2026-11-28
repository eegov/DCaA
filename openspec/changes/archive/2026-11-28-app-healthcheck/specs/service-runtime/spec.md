# Spec Delta

## MODIFIED Requirements

### Requirement: Запуск в Docker-сети
Система SHALL запускаться в контейнере в одной Docker-сети с БД и обращаться к БД по имени сервиса.
Compose SHALL считать контейнер сервиса готовым (`healthy`) только тогда, когда сервис отвечает на проверку готовности.

#### Scenario: Полный контейнерный запуск
- **WHEN** разработчик выполняет `docker compose --profile app up -d --build`
- **THEN** сервис подключается к `db:5432` внутри сети `students` и отвечает на `GET /api/students`

#### Scenario: Готовность контейнера сервиса
- **WHEN** разработчик выполняет `docker compose --profile app up -d --build --wait`
- **THEN** команда завершается с кодом 0 после того, как сервис начал отвечать на `GET /actuator/health`
- **AND** `docker compose --profile app ps` показывает у `app` и у `db` состояние `healthy`

#### Scenario: Потеря БД
- **WHEN** после готовности сервиса разработчик останавливает контейнер `db`
- **THEN** не позже чем через 60 с `docker compose --profile app ps` показывает `app` в состоянии `unhealthy`

## ADDED Requirements

### Requirement: Проверка готовности
Система SHALL отвечать на `GET /actuator/health` кодом 200 и полем `status`, равным `UP`, когда она принимает
HTTP-запросы и может получить соединение с БД. Из эндпоинтов actuator по HTTP система SHALL публиковать только `health`.

#### Scenario: Сервис готов
- **WHEN** сервис запущен и подключён к БД, клиент выполняет `GET /actuator/health`
- **THEN** ответ 200, поле `status` равно `UP`, полей `components` и `details` в теле нет

#### Scenario: Только health
- **WHEN** клиент выполняет `GET /actuator/env` или `GET /actuator/beans`
- **THEN** ответ 404

### Requirement: Точные версии образов
Система SHALL собираться, запускаться и тестироваться на образах, заданных тегом с точной версией: PostgreSQL
с патч-версией, JDK и JRE с полной версией сборки. Compose и интеграционные тесты SHALL использовать один тег PostgreSQL.
Каждый образ SHALL быть опубликован для `linux/amd64` и `linux/arm64`.

#### Scenario: Теги в репозитории
- **WHEN** проверяющий ищет имена образов в `compose.yaml`, `Dockerfile` и исходниках тестов
- **THEN** каждый образ указан тегом с полной версией, плавающих тегов вида `postgres:18` или `eclipse-temurin:25-jre` нет
- **AND** тег PostgreSQL в `compose.yaml` и в тестах совпадает

#### Scenario: Обе архитектуры
- **WHEN** проверяющий читает манифест каждого тега в Docker Hub
- **THEN** манифест содержит платформы `linux/amd64` и `linux/arm64`
