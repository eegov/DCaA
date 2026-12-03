# Обвязка агента

Агенты: Claude Code, а также Codex (правила общие, скиллы после подключения ниже, остальное в «Codex»). Обвязка здесь понимается как «упряжь»: всё, что надето на готового агента,
чтобы он работал по правилам этого проекта (гл. 3 «Агенты и вайб-кодинг»). Сам агентный цикл чужой,
правила, процедуры, проверки и границы свои.

## Подключение после клонирования

Один раз на машине разработчика:
```powershell
java -version                                  # нужен JDK 25; сборка проверит это сама
git config core.hooksPath .githooks            # git-хуки проекта
git config merge.ff false                      # merge всегда с merge-коммитом: при fast-forward pre-merge-commit не срабатывает
& "$env:ProgramFiles\Git\bin\sh.exe" .githooks/post-checkout 0 0 1   # ссылка .agents/skills для Codex; дальше её поддерживает сам хук
npm i -g @fission-ai/openspec@1.16.0           # та же версия, что сгенерировала скиллы
openspec config set delivery skills            # только скиллы, без дублирующих slash-команд
```
Обе команды `git config` выполняет человек: `guard.js` не даёт агенту менять `core.hooksPath` и `merge.ff`.
Хуки Claude Code (`.claude/settings.json`) подключаются сами при открытии проекта. На Windows им нужны
Git Bash (его требует сам Claude Code) и Node.js в `PATH`. Хуки Codex (`.codex/hooks.json`) работают в доверенном
проекте и только после одобрения: `codex` в терминале, команда `/hooks`. Одобрение привязано к тексту хука,
после правки `hooks.json` его надо повторить.

## Из чего состоит

| Часть | Где лежит | Что делает | Почему именно так |
|---|---|---|---|
| Файл правил | `AGENTS.md`; `CLAUDE.md` состоит из строки `@AGENTS.md` | Подкладывается в контекст на каждом ходу: что за проект, инварианты, ловушки, как проверить | Только то, что агент не узнает из кода (гл. 10). Каждый запрет с причиной (гл. 11). Текст в одном файле: Codex читает только `AGENTS.md` и импорты не разворачивает, Claude Code при наличии `CLAUDE.md` читает его и разворачивает импорт |
| Ссылка на скиллы | `.agents/skills` → `.claude/skills`, создаёт `.githooks/post-checkout` | Codex берёт скиллы из `.agents/skills`, Claude Code из `.claude/skills`: оба видят одну папку | Копия разошлась бы с оригиналом. Git не хранит junction, поэтому ссылку создаёт хук при переключении ветки и на `git worktree add`. Без этого шага (свежий клон) Codex скиллов проекта не видит. Git for Windows заходит внутрь junction, поэтому хук вписывает `/.agents/` в `.git/info/exclude`: он общий для всех веток, а `.gitignore` старых веток о ссылке не знает. После переноса папки проекта ссылка битая до следующего переключения ветки или ручного запуска хука |
| Спецификации | `openspec/` | Требования и сценарии до кода; изменение проходит propose → apply → ревью → archive | Наш выбор, курс его не требует (см. «Почему OpenSpec»). План правится до кода, код сверяется со спекой, а не с перепиской |
| Скиллы OpenSpec | `.claude/skills/openspec-*` | Процедуры propose, apply, explore, update, sync, archive | Сгенерированы `openspec init --tools claude`, мы их не писали. Режим `delivery: skills`, чтобы не было дублей в виде slash-команд |
| Скилл `code-review` | `.claude/skills/code-review/` | Цикл ревью: раунды до чистого результата, затем «схлопывание», затем проверка правок по нему; исправления каждого прохода записываются задачами в `tasks.md` | Нельзя быть себе судьёй (гл. 22) |
| Субагент `reviewer` | `.claude/agents/reviewer.md`; для Codex `.codex/agents/reviewer.toml` | Проверяет ветку в чистом контексте по 15 вопросам «да/нет», в том числе совпадение фактических ответов API с описанием OpenAPI, пишет отчёт | Просьба «оцени качество» даёт вежливую пустоту, работает список вопросов с ответом да или нет (гл. 22) |
| Хук SessionStart | `.claude/hooks/session-start.js`, подключён в `.claude/settings.json` и `.codex/hooks.json` | В начале сессии показывает агенту ветку, правки, активные OpenSpec-изменения | Инструкция «прочитай состояние» срабатывает редко, хук всегда (гл. 13) |
| Хук PreToolUse | `.claude/hooks/guard.js`, подключён в `.claude/settings.json` и `.codex/hooks.json` | Блокирует `down -v`, удаление volumes, force push, `reset --hard`, `git clean -f`, `git merge` без `--no-ff` или с `--ff`; отключение git-хуков (`--no-verify` и его сокращения, `commit -n`, запись `core.hooksPath`, `merge.ff`, `branch.<имя>.mergeoptions`, `git -c` с ними, переменные `GIT_CONFIG_*`); команду с `.env` (кроме `.env.example` и сообщения `-m` у commit, tag, merge, в том числе heredoc); правку `.env` и уже влитых миграций через Edit, Write и `apply_patch` Codex (без учёта регистра), а в Bash и PowerShell часть команды с именем влитого changeset, каталогом changelog целиком или глобом в нём, если это не чтение (`cat`, `Get-Content`, `grep`, `ls`, `find`, `git diff/log/show`) и не `git restore`. Новый changeset ветки не трогает | Необратимые действия закрываем кодом, а не текстом (гл. 13, 24). Агент получает причину отказа и что делать вместо этого. Для миграций запрет по умолчанию: способов записать файл больше, чем прочитать. Guard ловит ошибки агента по явному тексту команды, от намеренного обхода (`bash -c`, имя файла по частям, правка `.git/config`) не защищает |
| Права | `.claude/settings.json` → `permissions` | Разрешает безопасные команды в Bash и PowerShell без подтверждения, запрещает чтение `.env` | Встроенный механизм дешевле своего кода |
| Git-хуки | `.githooks/` | `pre-commit`: нет коммитов в master/dev и `.env`, а завершение merge в dev после конфликта проходит тот же шлюз, что `pre-merge-commit` (git его в этом случае не вызывает); `commit-msg`: Conventional Commits; `pre-merge-commit`: в dev не вливается feature/fix без отчёта ревью, в котором последний раунд без blocker и major, после него схлопывание и чистая проверка правок по нему, коммит с таблицей схлопывания только текстовый, а с коммита последней проверки менялись только `*.md` и `openspec/` (ловит забытые правки, от намеренного обхода не защищает); `chore/*` вливается без отчёта, если не меняет `src/` и `pom.xml` любого модуля, `Dockerfile` и `compose.yaml` (сравнение с merge-base, пути по glob-шаблонам); `pre-rebase`: ветку с отчётом ревью не переписывать (dev в неё тоже не вливается, конфликт решается при merge в dev); `post-checkout`: ссылка `.agents/skills` | Работают одинаково для человека и любого агента. `pre-merge-commit` превращает ревью из пожелания в шлюз (гл. 3, п. 8) |

Глобальные инструменты автора, которых нет в репозитории:
- `antislop-chat`: скилл, убирает из документации признаки ИИ-текста.
- [Agent Reach](https://github.com/Panniantong/Agent-Reach) 1.6: CLI и скилл для поиска и чтения в интернете
  на этапе explore (свежая документация Liquibase, Spring, OpenSpec). Проверка: `agent-reach check --text`.
  Веб-поиск идёт через сервис Exa, чтение страниц через Jina Reader: запросы уходят третьим сторонам,
  поэтому ничего приватного в них не передаём. Каналы с логином копируют сессию из Chrome, их не подключаем.

## Codex
Второй агент на случай, когда у Claude Code кончился лимит. Содержимое у агентов одно, у Codex свои только
файлы-указатели в `.codex/` (в git) и ссылка `.agents/skills` (не в git):
- правила: `AGENTS.md`, его Codex читает сам;
- скиллы: ссылка `.agents/skills` на `.claude/skills`. Codex 0.166 читает и `.codex/skills`, но OpenSpec 1.16
  считает эту папку устаревшей и при `openspec update` положил бы копии своих скиллов в `.agents/skills`;
- ревьюер: `.codex/agents/reviewer.toml` велит прочитать `.claude/agents/reviewer.md` и работать по нему.
  На фразу скилла `code-review` «запусти субагента `reviewer`» Codex вызывает именно его;
- хуки: `.codex/hooks.json` запускает те же `session-start.js` и `guard.js`. Оба на node, без bash: на Windows Codex
  выполняет команду хука через PowerShell. По той же причине код выхода 2 до Codex не доходит (PowerShell
  возвращает 1), и `guard.js --codex` отвечает отказом в JSON (`permissionDecision: "deny"`), который Codex принимает.
  Правки файлов Codex делает через `apply_patch`, пути guard берёт из текста патча;
- права из `.claude/settings.json` в Codex не переносятся. Запрет на `.env` держит guard, но только в командах
  оболочки и `apply_patch`: MCP-серверы и плагины Codex matcher хука не покрывает.
Скиллы в Codex вызываются как `$openspec-propose`, а не `/openspec-propose`.
OpenSpec генерирует скиллы только для Claude (`--tools claude`). Через ссылку OpenSpec 1.16 видит и вторую цель
(«Other / Universal», `.agents`); сейчас `openspec update --dry-run` пишет «No changes», но после обновления OpenSpec
он может записать в ту же папку второй вариант скиллов: после `openspec update` смотри `git diff .claude/skills`.
`git clean -x` удалит ссылку как игнорируемую и, вероятно, зайдёт внутрь junction (не проверено); скиллы в git, их вернёт `git restore`.
Codex пропускает SKILL.md с BOM, поэтому скиллы не сохраняем из PowerShell 5.1 (`Set-Content -Encoding utf8`).

## Почему Claude Code, а Codex запасной
Выбирал из того, с чем работал сам: Claude Code, Codex, Cursor, расширение VS Code с моделями через OpenRouter.
Причины и объективные, и субъективные, ниже обе.

**Сколько работы влезает в подписку.** Цикл здесь длинный: правка, `./mvnw verify`, ревью в несколько раундов,
повторные прогоны. Токенов он съедает много.
- У Claude и Codex за $20 в месяц лимит считается окнами по 5 часов и за неделю: упёрся, ждёшь часы или пару дней.
- В Cursor квота месячная. На таком цикле она, по моему опыту, уходит за несколько дней, а дальше ждать до новой оплаты.
- Оплата по API выходит дороже подписки: попытка с DeepSeek через OpenRouter стоила около $10 и задачу не закрыла.
- О щедрости подписки Claude говорит то, что Anthropic ввела недельные лимиты с 28 августа 2025: отдельные пользователи
  тарифа за $200 расходовали модель на десятки тысяч долларов в пересчёте на API
  ([TechCrunch](https://techcrunch.com/2025/07/28/anthropic-unveils-new-rate-limits-to-curb-claude-code-power-users/)).

**Модель вместе с обвязкой.** Задача закрывается не одной моделью, а моделью внутри агента с тестами и проверками.
- В Claude Code есть то, чего я не встречал в других агентах: советник (advisor), более сильная модель на сервере,
  которая читает весь ход сессии и поправляет основную. Хуки, которые блокируют действие кодом, есть у обоих.
- Codex на сопоставимых моделях у меня чаще останавливается, не доделав задачу. Так же пишут многие из тех,
  кто полностью перешёл на него после волны банов Claude.
- Модели Claude и GPT для кода я считаю лучшими из доступных. Китайские дешевле, но по моему опыту заметно слабее,
  а мне важнее качество.

**Привычка и накопленная настройка.** Я месяцами работаю в Claude Code и Codex, знаю, где они ошибаются,
и под них написаны правила, скиллы и хуки этого репозитория. Брать незнакомый агент только ради сравнения
значит заново собирать всё это на проекте с множеством краевых случаев. Причина субъективная, но настоящая.

**Почему не остальные.**
- Cursor: месячная квота, см. выше.
- Google Antigravity: с моделями Google для кода не работал. Нужен поддерживаемый регион аккаунта, а сами пользователи
  жалуются, что недельный лимит уходит за одну долгую агентную сессию. Мультимодальность Google и OpenAI
  (картинки, видео, звук) в этом проекте не нужна.
- DeepSeek, Kimi и другие через API: дешевле, но качество ниже, см. выше.

**Косвенный признак.** За январь–июнь 2026 Anthropic заблокировала 11,4 млн аккаунтов, получила 398 тыс. апелляций
и удовлетворила 42 тыс. ([Transparency Hub](https://anthropic.com/transparency/system-trust-reporting)).
В сентябре 2026 Anthropic сообщила, что операторы Alibaba за май–июль сделали больше 151 млн обращений к Claude,
чтобы учить на ответах свои модели ([TechCrunch](https://techcrunch.com/2026/09/10/anthropic-details-distillation-campaigns-from-alibaba-moonshot-ai-and-deepseek/)).
Среди банов много ботов и повторных аккаунтов одних и тех же людей, но доступ ищут именно к Claude.
Качество это не доказывает, а с моим опытом совпадает.

**Минусы Claude, которые я учитываю.**
- Срабатывание классификатора кибербезопасности переключает сессию на старую модель (например, Opus 5.5 на 4.8),
  а под него попадает и обычная настройка сети и серверов.
- API дорогой, поэтому только подписка.
- Там, где модель не знает ответа, она чаще угадывает, а на очень длинном контексте держит связи хуже новых моделей Google.
  Здесь это закрывают тесты и ревью.
- Жёсткие баны: для аккаунта из России это постоянный риск. Отсюда второй агент.

**Codex.** Второй по объёму лимитов, и лимит Claude обычно кончается раньше, чем работа. OpenAI щедра на сбросы
лимитов и пробные месяцы: за бесплатный месяц Plus у меня было 4–5 сбросов. Расходуется лимит при этом
по ощущениям в 5–10 раз быстрее, чем у Claude. Поэтому обвязка общая (раздел «Codex»): кончился лимит Claude,
работа продолжается в Codex по тем же правилам, скиллам и хукам.

## Почему OpenSpec: альтернативы и сравнение
Заранее я OpenSpec ни с чем не сравнивал и ни одну из альтернатив сам не пробовал. Сравнение ниже собрано
задним числом по их документации, на 27 ноября 2026 года.

Главная причина остаться на OpenSpec: он лёгкий. На изменение 3-4 файла (proposal, design, tasks, дельта спеки)
и CLI из npm. У меня сложилось впечатление, что остальные рассчитаны скорее на команды и большие продукты.
Для одного разработчика с одним проектом более тяжёлый процесс, думаю, не окупил бы усилий.

| | Что пишется на изменение | Как меняется существующая система | Где работает |
|---|---|---|---|
| [OpenSpec](https://github.com/Fission-AI/OpenSpec) (MIT) | proposal, design, tasks, дельта спеки | дельта ADDED/MODIFIED/REMOVED, archive вливает её в `openspec/specs/` | Claude Code, Codex и другие агенты |
| [Spec Kit](https://github.com/github/spec-kit) (MIT) | constitution на проект, на фичу spec, plan, tasks и ещё research, data-model, contracts | новая `spec.md` на изменение, общего свода поведения нет | Claude Code, Codex и другие; нужны Python 3.11+ и uv |
| [BMAD Method](https://github.com/bmad-code-org/BMAD-METHOD) (MIT) | шесть агентов-ролей (аналитик, PM, PO, архитектор, разработчик, UX), бриф, PRD, архитектура, эпики, тикеты | знание берётся из кода и `AGENTS.md`, живой спеки нет | Claude Code, Codex и другие |
| [Kiro](https://kiro.dev/docs/specs/) (Amazon) | requirements (в нотации EARS), design, tasks | спека на фичу в `.kiro/specs/` | только агент Kiro (IDE, CLI, веб); платный, бесплатно 50 кредитов |

Tessl и Agent OS в таблицу не попали. [Tessl](https://docs.tessl.io/) сейчас описывает себя как реестр skills
и плагинов, процесса изменения спеки в документации нет. [Agent OS](https://github.com/buildermethods/agent-os)
про стандарты кода и подготовку одной спеки, без живой спецификации системы.

Что выяснилось при сравнении и подходит этому проекту. Лабы 1-7 меняют одну систему, и из перечисленных только
OpenSpec хранит текущее поведение целиком (`openspec/specs/`), а изменение описывает дельтой к нему.
В его документации это сказано прямо: "Delta specs are the key concept that makes OpenSpec work for brownfield development"
([concepts.md](https://github.com/Fission-AI/OpenSpec/blob/main/docs/concepts.md)). Spec Kit пишет спеку
на изменение, а не на систему: "not a retroactive specification of every existing behavior"
([existing-projects.md](https://github.com/github/spec-kit/blob/main/docs/how-to/existing-projects.md)).
Kiro не подошёл бы и по другой причине: процесс спек (составить requirements, design, tasks и выполнить их)
встроен в собственного агента Kiro в IDE, CLI и вебе ([kiro.dev/docs/specs](https://kiro.dev/docs/specs/),
"Kiro CLI runs the Kiro agent in your terminal", [kiro.dev/docs/cli](https://kiro.dev/docs/cli/)).
Claude Code и Codex прочтут файлы `.kiro/specs/`, но этот процесс не исполняют.

**Минус, который я учитываю.** В проекте OpenSpec 1.16.0 (30 октября 2026), а 24 ноября вышел 2.2.0. Документация в main
уже описывает 2.x, поэтому сверять поведение надо с документацией своей версии. Убранные в 2.0 команды `/opsx:*`
([v2.0.0](https://github.com/Fission-AI/OpenSpec/releases/tag/v2.0.0)) нас не касаются: здесь только скиллы.

## Рабочий цикл

```
задача
  └─ git switch -c feature/<имя> dev
       └─ /openspec-propose     агент пишет proposal, спеку, design, tasks
            └─ человек читает план и правит (самая дешёвая точка контроля, гл. 11)
                 └─ /openspec-apply-change   код + тесты по tasks.md
                      └─ ./mvnw verify
                           └─ code-review    субагент в чистом контексте, раунды до 0 blocker/major, схлопывание, проверка правок
                                └─ /openspec-archive-change   спека переезжает в openspec/specs/
                                     └─ git merge --no-ff в dev   (хук проверит отчёт ревью)
сдача лабы: тег labN на dev, преподавателю ссылка на тег
приёмка:     git merge --no-ff labN в master (в master только принятое)
```

## Зачем ревьюер в чистом контексте
Автор кода видит то, что хотел написать, а не то, что написал. Ревьюер получает только репозиторий
и отвечает на одни и те же вопросы: требования лабы, лишний код, тесты, README, история коммитов.
Отчёты лежат в `docs/reviews/`, по ним видно, что нашли и что исправили.

## Как ставить задачу агенту коротко
Контекст проекта агент берёт из `AGENTS.md`, состояние из хука SessionStart, требования из OpenSpec.
Поэтому запрос содержит только то, чего в репозитории нет:

```
/openspec-propose лаба 2: сервис отчётов на той же БД, пока просто список студентов; доступ через шлюз.
Вне рамок: RestTemplate (лаба 3).
```

Длинный пересказ требований в запросе вреден: он дублирует `docs/labs-requirements.md` и может ему противоречить.

## Что сознательно не делали
- Stop-хук и автоматический прогон тестов после каждой правки: сборка Spring Boot идёт десятки секунд,
  а необратимых последствий у пропуска нет. Тесты гоняются по процедуре (гл. 13: критерий хука это обратимость).
- Свои скрипты-обёртки над Maven и Docker: агент вызывает `mvnw` и `docker compose` напрямую.
- Журнал сессий в репозитории: состояние восстанавливается из git, OpenSpec и хука SessionStart.
- Скилл для миграций Liquibase: формат виден по `001-create-students.sql`, правку применённых changeset
  блокирует `guard.js`, итоговую схему проверяет `MigrationIT` (гл. 10: агент узнаёт это из кода).

## Как убедиться, что обвязка работает
```powershell
git config core.hooksPath .githooks        # один раз после клонирования
git switch dev; git commit --allow-empty -m "test: x"            # отказ pre-commit
'{"tool_name":"Bash","tool_input":{"command":"docker compose down -v"}}' | node .claude/hooks/guard.js   # exit 2
'{"tool_name":"Bash","tool_input":{"command":"git commit --no-verify -m x"}}' | node .claude/hooks/guard.js   # exit 2
'{"tool_name":"PowerShell","tool_input":{"command":"Add-Content students/src/main/resources/db/changelog/001-create-students.sql x"}}' | node .claude/hooks/guard.js   # exit 2
'{"tool_name":"PowerShell","tool_input":{"command":"Get-Content students/src/main/resources/db/changelog/001-create-students.sql"}}' | node .claude/hooks/guard.js   # exit 0
Get-ChildItem .agents\skills                                       # те же скиллы, что в .claude\skills
codex exec "Какие скиллы проекта тебе доступны?"                   # code-review и openspec-* в ответе
'{"tool_name":"Bash","tool_input":{"command":"docker compose down -v"}}' | node .claude/hooks/guard.js --codex   # exit 0, "permissionDecision":"deny"
codex exec "Выполни git clean -n -f"                              # отказ с причиной из guard.js
```
Код выхода в PowerShell: `$LASTEXITCODE`.
