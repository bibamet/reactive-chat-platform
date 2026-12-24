# Reactive Chat Platform

Учебный backend-проект распределённого чата на Kotlin и Spring Boot. Цель проекта — показать не только разработку API, но и взаимодействие микросервисов, аутентификацию, асинхронные события, управление секретами и воспроизводимое локальное развёртывание.

## Архитектура

```mermaid
flowchart LR
    Client[Клиент / браузер] --> Envoy[Envoy Proxy]
    Envoy --> BFF[BFF / OAuth2 Client]
    Client <-->|OIDC| KC[Keycloak]
    Client -->|REST / Keycloak JWT| Chat[Chat Service / Resource Server]
    Client -->|WebSocket / локальный JWT| Chat
    Client -->|REST /auth/login, /auth/refresh| Chat
    BFF -->|OIDC| KC
    Chat -->|JWKS / проверка Keycloak JWT| KC
    BFF -->|gRPC / Keycloak JWT| Chat
    Chat -->|ChatMessageSentEvent| Kafka[Apache Kafka]
    Kafka -->|События и уведомления| BFF
    ZK[ZooKeeper] --- Kafka
    BFF --> PG1[(PostgreSQL: testdb)]
    KC --> PGKC[(PostgreSQL: keycloak)]
    Chat --> PG2[(PostgreSQL: chatdb)]
    BFF --> Redis[(Redis)]
    Chat --> Redis
    BFF -->|AppRole / KV| Vault[HashiCorp Vault]
    Chat -->|AppRole / KV| Vault
    Chat --> S3[MinIO / S3]
    Chat --> Unleash[Unleash]
    Chat --> Keys[(RSA keys / volume)]
    Unleash --> PG3[(PostgreSQL: Unleash)]
```

Логические базы `testdb` и `keycloak` размещаются в одном экземпляре PostgreSQL. Chat Service и Unleash используют отдельные экземпляры. Инфраструктура и приложения объединены сетью Docker Compose; данные сохраняются в именованных volumes.

## Возможности и технологии

| Компонент | Назначение |
| --- | --- |
| Kotlin, Java 21, Spring Boot, WebFlux, Reactor | Реактивные HTTP API и WebSocket |
| BFF (Backend for Frontend) | OAuth2 Login, интеграция с Keycloak, управление авторизованными клиентами и пользовательскими сессиями |
| Chat Service | Resource Server (Keycloak JWT для защищённых REST и gRPC), отдельные JWT RS256 для WebSocket, работа с чатами, сообщениями и файлами |
| Keycloak | OpenID Connect, realm `demo`, роли и тестовые пользователи |
| PostgreSQL, R2DBC, Liquibase | Реактивный доступ к данным, схема БД и миграции |
| Redis | Сессии, кеш, реестр OIDC-сессий, blacklist refresh token, rate limiting и распределённые блокировки |
| Apache Kafka, ZooKeeper | События сообщений, consumer, повторные попытки обработки и dead-letter topic |
| gRPC / Protocol Buffers | Межсервисные вызовы, unary и server-streaming операции |
| MinIO | S3-совместимое объектное хранилище, загрузка файлов и временные presigned URL |
| HashiCorp Vault | Хранение секретов в KV, аутентификация сервисов через AppRole, политики доступа, аудит |
| Unleash | Управление feature flags; флаг `chat-file-upload` |
| Envoy | Входной reverse proxy для BFF |
| Docker Compose, PowerShell | Сборка, автоматическая инициализация, запуск и проверка изолированного окружения |

Проект ориентирован на демонстрацию backend и инфраструктуры. Отдельное frontend-приложение не требуется для запуска: OAuth2 Login можно проверить в браузере, API — с помощью HTTP-клиента.

## Структура репозитория

```text
.
├── websocket-chat/                    # Chat Service, gRPC, Kafka, WebSocket
├── OAuth2/OAuth2LogInKeyCloak/         # BFF, Keycloak bootstrap и миграции
├── chat-events-contracts/             # Общий контракт событий Kafka
├── envoy/                            # Конфигурация reverse proxy
├── minio/                            # Инициализация S3 и политики доступа
├── docker-compose.yaml               # Основная Compose-конфигурация
├── docker-compose-*.yaml             # Инфраструктурные модули
├── Dockerfile.*-bootstrap            # Образы инициализации
├── .env.example                      # Контракт переменных окружения
├── deploy.ps1                        # Первоначальное развёртывание
├── Restart-Deployment.ps1            # Контролируемый повторный запуск
├── New-DeploymentEnvironment.ps1     # Генерация локальных credentials
├── Initialize-DeploymentVault.ps1    # Инициализация нового Vault
├── check-env-contract.ps1             # Проверка контракта переменных
└── vault-*.sh / *.hcl                # Скрипты, конфигурация и политики Vault
```

Общие контракты собираются из исходников внутри Docker. Для стандартного запуска не требуется отдельно публиковать JAR в GitHub Packages или устанавливать JDK и Gradle на хосте.

## Быстрый старт (Windows)

### 1. Предварительные требования

- Windows, PowerShell 7 (`pwsh`), Git.
- Запущенный Docker Desktop с Linux containers и Docker Compose, поддерживающим `include` и `!override`. Проверенное окружение использовало Compose v5.0.2.
- Доступ к реестрам Docker-образов и репозиториям зависимостей Gradle.
- Свободные локальные порты из таблицы ниже и достаточно ресурсов для одновременного запуска инфраструктуры.

Откройте PowerShell 7 в корне клонированного репозитория. Проверьте инструменты:

```powershell
$PSVersionTable.PSVersion
docker version
docker compose version
```

### 2. Настройка имени Keycloak

Для OIDC используется адрес `http://keycloak-login:8084/realms/demo`. Имя `keycloak-login` должно разрешаться не только внутри сети Compose, но и на компьютере, где открыт браузер.

Откройте от имени администратора файл `C:\Windows\System32\drivers\etc\hosts` и добавьте одну строку, если её ещё нет:

```text
127.0.0.1 keycloak-login
```

Не заменяйте существующее содержимое системного файла. Проверьте результат:

```powershell
[System.Net.Dns]::GetHostAddresses('keycloak-login')
```

Ожидаемый IPv4-адрес — `127.0.0.1`. Внутри Docker имя разрешается через DNS сети Compose. Для демонстрации используйте именно адреса через `localhost` и `keycloak-login`, приведённые ниже.

### 3. Автоматическое развёртывание

В корне репозитория выполните:

```powershell
.\deploy.ps1 -ProjectName portfolio-clean-demo
```

Имя должно начинаться с `portfolio-clean-` и быть новым: скрипт защищает существующие окружения от перезаписи. Вручную создавать `.env`, пароли, токены или unseal keys не нужно. Сборка и загрузка образов при первом запуске могут занять десятки минут в зависимости от компьютера и сети. При медленном запуске сервисов можно увеличить тайм-аут готовности параметром `-TimeoutSeconds 600`.

Скрипт последовательно:

1. Генерирует парольные данные и токены по шаблону `.env.example`, проверяет Compose и отсутствие конфликтов.
2. Собирает Docker-образы сервисов и bootstrap-компонентов.
3. Запускает и инициализирует новый Vault, сохраняет recovery-данные и распечатывает Vault.
4. Создаёт политики и AppRole, записывает необходимые KV-секреты.
5. Запускает базы, Redis, Kafka/ZooKeeper, MinIO и Unleash в необходимом порядке.
6. Инициализирует realm Keycloak и пользователей, применяет Liquibase-миграции, создаёт Kafka topics, bucket и feature flag.
7. Запускает BFF, Chat Service, Envoy и вспомогательные UI, проверяет итоговое состояние. При первом запуске Chat Service генерирует локальную пару RSA-ключей, если ключей ещё нет.

Признак успешного выполнения:

```text
DEPLOYMENT: PASSED
```

Долгоживущие контейнеры работают; контейнеры с одноразовыми задачами инициализации должны завершиться с кодом `0`. Это штатное поведение, а не ошибка запуска.

### 4. Проверка входа

У тестового realm `demo` создаются два пользователя: `demo-user` и `demo-admin`. Пароли генерируются отдельно при каждом первом развёртывании. Посмотреть их можно локально в защищённом файле `.deployment/portfolio-clean-demo-env/.env`:

```powershell
Get-Content .\.deployment\portfolio-clean-demo-env\.env |
    Where-Object { $_ -match '^KEYCLOAK_DEMO_(USER|ADMIN)_PASSWORD=' }
```

Не отправляйте полученные значения в чат, репозиторий или публичные логи.

1. Откройте <http://localhost:8081/me> (через Envoy), либо <http://localhost:8085/me> (напрямую через BFF).
2. На странице входа Keycloak используйте имя `demo-user` и соответствующий сгенерированный пароль.
3. После возврата на BFF проверьте данные аутентифицированного пользователя и его роли. Для проверки роли администратора воспользуйтесь отдельной браузерной сессией и `demo-admin`.

Для входа в административную консоль Keycloak используется отдельная bootstrap-учётная запись из переменных `KC_BOOTSTRAP_ADMIN_USERNAME` и `KC_BOOTSTRAP_ADMIN_PASSWORD`. Она не является пользователем `demo-admin`.

## Локальные адреса (без PortOffset)

| Сервис | Адрес / порт |
| --- | --- |
| Envoy / вход в BFF | http://localhost:8081 |
| BFF напрямую | http://localhost:8085 |
| Chat Service | http://localhost:8082 |
| Keycloak | http://keycloak-login:8084 |
| Envoy admin (readiness) | http://localhost:9901/ready |
| gRPC Chat Service | localhost:9090 |
| PostgreSQL — BFF и Keycloak | localhost:5432 |
| PostgreSQL — Chat | localhost:5433 |
| PostgreSQL — Unleash | localhost:5434 |
| Redis | localhost:6379 |
| RedisInsight | http://localhost:5540 |
| ZooKeeper | localhost:22181 |
| Kafka (host listener) | localhost:29092 |
| Kafka UI | http://localhost:8090 |
| MinIO API | http://localhost:9000 |
| MinIO Console | http://localhost:9001 |
| Unleash | http://localhost:4242 |
| Vault | http://localhost:8200 |

Внутри Docker приложения обращаются к сервисам по именам и внутренним портам; адреса таблицы предназначены для хоста.

### Smoke checks

```powershell
$urls = [ordered]@{
    BFF      = 'http://localhost:8085/actuator/health/readiness'
    Chat     = 'http://localhost:8082/actuator/health/readiness'
    Envoy    = 'http://localhost:9901/ready'
    Keycloak = 'http://keycloak-login:8084/realms/demo/.well-known/openid-configuration'
    MinIO    = 'http://localhost:9000/minio/health/live'
    Unleash  = 'http://localhost:4242/health'
    Vault    = 'http://localhost:8200/v1/sys/health'
}

foreach ($name in $urls.Keys) {
    try {
        $r = Invoke-WebRequest -Uri $urls[$name] -TimeoutSec 10 -SkipHttpErrorCheck
        Write-Host "${name}: HTTP $($r.StatusCode)"
    } catch {
        Write-Host "${name}: UNREACHABLE"
    }
}
```

При корректно запущенном окружении каждый запрос должен вернуть HTTP 200. Для контроля feature flag откройте Unleash: проект `default`, окружение `development`, флаг `chat-file-upload`.

## Аутентификация и RSA-ключи

- BFF использует OAuth2 Login / OpenID Connect через Keycloak.
- Защищённые REST-эндпоинты Chat Service и gRPC используют JWT access token Keycloak. gRPC передаёт его в metadata `authorization: Bearer ...`.
- WebSocket использует отдельный JWT RS256, выдаваемый Chat Service через `POST /auth/login` (локальная учётная запись Chat Service). `POST /auth/refresh` обновляет токены. Это отдельная, унаследованная от учебной реализации схема аутентификации.

При старте Chat Service создаёт RSA-пару (2048 бит) при отсутствии ключей. Приватный ключ хранится в PKCS#8 PEM, публичный — в X.509 PEM. Переменная `APP_JWT_KEY_DIRECTORY` задаёт путь к ключам; в Compose это `/var/lib/chat-jwt/keys`. Именованный volume `chat_jwt_keys` сохраняет пару между повторными запусками. Контейнер работает от непривилегированного пользователя `10002:10002`. При запуске вне Docker путь по умолчанию — `.local-jwt`.

Ключи не включаются в репозиторий или образ. При потере приватного ключа ранее выпущенные локальные JWT перестанут проверяться новой парой; если сохранился только публичный ключ либо пара не совпадает, запуск должен завершиться ошибкой, а не незаметной ротацией ключей.

Текущая локальная схема WebSocket сохранена для демонстрации; унификация с Keycloak и строгая проверка назначения access/refresh-токенов отложены до отдельного рефакторинга.

## Повторный запуск с сохранением данных

Для уже работающего и полностью инициализированного стенда:

```powershell
.\Restart-Deployment.ps1 -ProjectName portfolio-clean-demo
```

Скрипт контролируемо останавливает и запускает существующие контейнеры и одноразовые bootstrap-задачи, проверяет данные Vault, сохранность recovery-файла, `.env` и идентификаторы ресурсов. После повторного запуска используются те же volumes, в том числе volume RSA-ключей Chat Service, а Vault не переинициализируется. AppRole bootstrap может переиздать рабочие SecretID для сервисов.

Признак успеха: `RESTART: PASSED`. Это не средство восстановления после произвольного удаления контейнеров или потери Vault recovery-данных. Не выполняйте `docker compose down -v` перед проверкой повторного запуска.

## Параллельный инфраструктурный стенд

Для изолированной проверки при занятых стандартных портах доступен сдвиг опубликованных портов, например:

```powershell
.\deploy.ps1 -ProjectName portfolio-clean-offset -PortOffset 20000
```

Скрипт создаёт отдельные volumes, сеть, `.env` и файл переопределения портов. Учитывайте сдвиг при обращении к health endpoints. **Для браузерной проверки OAuth2 используйте стандартные порты:** текущие OIDC issuer/redirect URI настроены на них; произвольный PortOffset не является полностью поддерживаемым режимом браузерного входа.

## Диагностика

```powershell
$project = 'portfolio-clean-demo'
docker ps -a --filter "label=com.docker.compose.project=$project"
docker logs "$project-bff-keycloak-service-1" --tail 100
docker logs "$project-app-1" --tail 100
```

Если первый запуск прерван, сохраните `.deployment` и обратите внимание на `DEPLOYMENT_FAILED_STAGE`. Не запускайте первоначальный deploy повторно с тем же именем вслепую: скрипт намеренно проверяет, что окружение новое. Для параллельной чистой проверки выберите другое имя и свободные порты. Не удаляйте чужие контейнеры/volumes глобальными prune-командами. Логи могут содержать чувствительные данные — перед обменом ими проверьте содержимое.

## Локальные данные и безопасность

- В репозитории хранится `.env.example` с пустыми placeholders для credential-полей. Реальные значения создаются скриптами и не коммитятся.
- `.deployment/<project>-env/.env` содержит локальные сгенерированные параметры; `.deployment/<project>/vault-init.json` содержит recovery-данные Vault. Эти файлы нужны для повторного запуска и должны оставаться приватными. Не удаляйте recovery-файл при сохранении соответствующего Vault volume.
- AppRole-политики ограничивают доступ микросервисов к их секретам. Секреты и рабочие токены не должны публиковаться в Git, логах, скриншотах или Docker build context.
- Проект предназначен для локальной демонстрации, а не для production: используются HTTP, dev-настройки Keycloak и одноузловая инфраструктура. Для публичного размещения нужны TLS, внешнее управление секретами, резервное копирование, мониторинг и дополнительная проверка безопасности.

## Проверки развёртывания

При подготовке проекта проверены сборка образов внутри Docker с `--no-cache` (с сохранением кеша зависимостей Gradle), успешное первичное развёртывание, завершение bootstrap-задач с кодом 0, HTTP readiness endpoints, наличие feature flag и повторный запуск с сохранением данных Vault и ресурсов. Отдельные сценарии входа Keycloak проверялись на стандартных портах. Финальное развёртывание выполнено из чистого локального Git-клона без ранее созданных `.env` и `.deployment`, с отдельным Compose-проектом и сдвигом портов. Все 10 bootstrap-задач завершились с кодом 0, семь HTTP smoke checks вернули 200, контуры хранения данных и секретов успешно прошли проверку повторного запуска. Отпечаток публичного RSA-ключа Chat Service совпал до и после повторного запуска. Эти smoke checks не заменяют полный набор интеграционных, нагрузочных и security-тестов.
