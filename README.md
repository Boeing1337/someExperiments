# FinTech Personal Cabinet — Личный кабинет управления счетами

Учебно-демонстрационное FinTech-веб-приложение, реализованное в рамках
**производственной (эксплуатационной) практики** по направлению
02.03.03 «Математическое обеспечение и администрирование информационных систем»,
профиль «Разработка программного обеспечения (Full-stack разработка)»,
АНО ВО «Московский университет «Синергия».

## Назначение

Веб-приложение «Личный кабинет управления счетами» имитирует клиентскую часть
банка для физических лиц и обеспечивает:

- аутентификацию пользователя (JWT + 2FA через OTP);
- просмотр списка счетов и балансов;
- переводы между собственными счетами и P2P-переводы по номеру телефона;
- историю операций с фильтрами и пагинацией;
- аналитику расходов с категоризацией;
- экспорт выписки в CSV;
- push/SMS/email-уведомления.

## Технологический стек

| Слой | Технологии |
|------|------------|
| **Backend** | **Kotlin 2.0, Spring Boot 3.3, Gradle 8.10 (Kotlin DSL)**, Spring Web, Spring Security (JWT OAuth2 Resource Server), Spring Data JPA + Hibernate, Spring Data Redis, Spring AMQP (RabbitMQ), Flyway, Springdoc OpenAPI 3 |
| Frontend | React 18, TypeScript 5, Redux Toolkit + RTK Query, Material UI v5, Vite |
| Database | PostgreSQL 15 (с партицированием и индексами GIN) |
| Cache | Redis 7 (Spring Cache abstraction, TTL 5 сек) |
| Message queue | RabbitMQ 3 (DLX + retry, ручной ack) |
| Auth | JWT HMAC-SHA256 (access 15 мин + refresh 30 дней с rotation), 2FA OTP |
| Tests | JUnit 5 (Jupiter), MockK, Spring MockMvc, SpringMockK, Testcontainers (PostgreSQL), JaCoCo (порог покрытия 70 %) |
| DevOps | Docker, docker-compose, GitLab CI, ktlint (статический анализ), Flyway миграции |

## Структура репозитория

```
labra/
├── backend/                          # Kotlin + Spring Boot + Gradle
│   ├── build.gradle.kts             # build-скрипт Gradle Kotlin DSL
│   ├── settings.gradle.kts
│   ├── Dockerfile                   # многоэтапная сборка (Gradle build → Eclipse Temurin JRE 21)
│   ├── gradle/wrapper/              # Gradle Wrapper
│   ├── src/
│   │   ├── main/
│   │   │   ├── kotlin/fintech/cabinet/
│   │   │   │   ├── CabinetApplication.kt      # @SpringBootApplication
│   │   │   │   ├── config/
│   │   │   │   │   ├── AppProperties.kt       # @ConfigurationProperties
│   │   │   │   │   ├── JwtProperties.kt
│   │   │   │   │   ├── JwtUtil.kt             # HMAC-SHA256 issue/verify
│   │   │   │   │   ├── SecurityConfig.kt      # Spring Security + JWT
│   │   │   │   │   ├── RedisConfig.kt         # RedisTemplate + CacheManager
│   │   │   │   │   └── RabbitConfig.kt        # Exchange, Queue, DLQ
│   │   │   │   ├── modules/
│   │   │   │   │   ├── auth/                  # AuthService + AuthController + DTO
│   │   │   │   │   ├── accounts/             # AccountsService + Controller
│   │   │   │   │   ├── transfers/            # TransfersService + Controller (идемпотентные)
│   │   │   │   │   ├── analytics/            # AnalyticsService + Controller (экспорт CSV)
│   │   │   │   │   └── notifications/        # NotificationsConsumer (RabbitMQ)
│   │   │   │   ├── db/
│   │   │   │   │   ├── entities/             # JPA-сущности (User, Account, Transaction, …)
│   │   │   │   │   └── repositories/         # Spring Data JPA репозитории
│   │   │   │   ├── audit/AuditLogFilter.kt  # OncePerRequestFilter
│   │   │   │   └── common/                   # AppException + GlobalExceptionHandler
│   │   │   └── resources/
│   │   │       ├── application.yml           # конфигурация Spring Boot
│   │   │       └── db/migration/V001__init.sql  # Flyway-миграция
│   │   └── test/kotlin/fintech/cabinet/
│   │       └── AuthServiceTest.kt
│   └── .dockerignore
├── frontend/                         # React + TypeScript + Vite
│   ├── src/
│   │   ├── App.tsx                  # Routes
│   │   ├── main.tsx                 # Entry point + ThemeProvider
│   │   ├── pages/                   # Login, Dashboard, Transfers, History, Analytics
│   │   ├── components/Layout.tsx
│   │   ├── store/                   # Redux Toolkit (auth slice)
│   │   └── api/api.ts              # RTK Query endpoints
│   ├── Dockerfile
│   ├── nginx.conf
│   ├── package.json
│   ├── tsconfig.json
│   └── vite.config.ts
├── database/migrations/001_init.sql  # SQL-схема (исходная)
├── docs/
│   ├── architecture.md
│   ├── api.md
│   └── runbook.md
├── .env.example
├── docker-compose.yml
├── .gitlab-ci.yml
└── README.md
```

## Быстрый старт (через Docker)

```bash
# 1. Клонировать репозиторий
git clone https://github.com/Boeing1337/labra.git
cd labra

# 2. Подготовить .env
cp .env.example .env
# при необходимости отредактируйте значения

# 3. Поднять инфраструктуру (PostgreSQL, Redis, RabbitMQ, backend, frontend)
docker-compose up -d

# 4. Backend при старте автоматически применяет Flyway-миграции —
#    отдельный шаг миграции не требуется.

# 5. Открыть приложение
# Frontend: http://localhost:3000
# Backend API: http://localhost:4000/api
# Swagger UI: http://localhost:4000/api/docs
# Actuator health: http://localhost:4000/actuator/health
# RabbitMQ Management: http://localhost:15672 (guest/guest)
```

## Локальная разработка без Docker

### Backend (Kotlin + Gradle)

Требуется JDK 21 и Gradle 8.10 (или используйте Gradle Wrapper).

```bash
cd backend
./gradlew bootRun    # запускает Spring Boot на http://localhost:4000
# или через Docker-образ Gradle, если Gradle не установлен:
# docker run --rm -v "$PWD":/work -w /work -p 4000:4000 gradle:8.10-jdk21-alpine gradle bootRun
```

### Frontend (React + Vite)

```bash
cd frontend
npm install
npm run dev    # запускает Vite dev server на http://localhost:3000
```

### Сборка и тесты backend

```bash
cd backend
./gradlew build               # сборка + unit-тесты + ktlint + JaCoCo отчёт
./gradlew test                # только тесты
./gradlew jacocoTestReport    # отчёт покрытия (build/reports/jacoco/test/html/index.html)
./gradlew ktlintCheck         # статический анализ
./gradlew bootJar             # собирает build/libs/fintech-cabinet-backend.jar
./gradlew flywayInfo          # статус миграций
./gradlew flywayMigrate       # применение миграций вручную
```

## Основные эндпоинты API

| Метод | Путь | Описание | Auth |
|-------|------|----------|------|
| POST | `/api/auth/register` | Регистрация нового пользователя | — |
| POST | `/api/auth/login` | Вход (возвращает JWT или OTP-челлендж) | — |
| POST | `/api/auth/otp/verify` | Подтверждение OTP (2FA) | — |
| POST | `/api/auth/refresh` | Обновление пары токенов (rotation) | — |
| GET  | `/api/accounts` | Список счетов пользователя | JWT |
| POST | `/api/accounts` | Создание нового счёта | JWT |
| GET  | `/api/accounts/:id/balance` | Баланс счёта (с кэшем Redis) | JWT |
| POST | `/api/transfers` | Перевод (between own / P2P), заголовок `Idempotency-Key` | JWT |
| GET  | `/api/transfers/history` | История с пагинацией и фильтрами | JWT |
| GET  | `/api/analytics/spending` | Агрегаты расходов по категориям | JWT |
| GET  | `/api/analytics/export` | Экспорт выписки в CSV | JWT |

Полная спецификация — в [docs/api.md](docs/api.md) и Swagger UI по адресу `/api/docs`.

## Архитектура

Подробное описание — в [docs/architecture.md](docs/architecture.md). Кратко:

- **Spring Boot** + Spring Security (stateless JWT OAuth2 Resource Server);
- **Spring Data JPA + Hibernate** для работы с PostgreSQL, идемпотентные переводы через `@Lock(PESSIMISTIC_WRITE)`;
- **Spring Data Redis** (Spring Cache abstraction) — кэш балансов с TTL 5 секунд, инвалидация через `@CacheEvict` при изменении;
- **Spring AMQP (RabbitTemplate + `@RabbitListener`)** для асинхронных уведомлений с DLX и ручным ack;
- **Flyway** для управления миграциями схемы БД;
- **Springdoc OpenAPI 3** — автогенерация Swagger UI;
- **Actuator** — health/metrics/prometheus endpoints;
- **Audit log** через `OncePerRequestFilter` (виртуальные потоки Java 21 для fire-and-forget записи).

## Соответствие регуляторным нормам

- **ФЗ-152** «О персональных данных»: согласие на обработку ПД, журнал доступа (audit_log), удаление по требованию;
- **ФЗ-115** (антиотмывочное законодательство): обязательная идентификация, передача в АБС комплаенса;
- **ФЗ-161** «О национальной платёжной системе»: идемпотентность переводов;
- **Положения ЦБ РФ № 719-П и № 716-П**: TLS 1.3, шифрование в покое, RBAC, audit log;
- **PCI DSS**: scope минимизирован через токенизацию карточных данных во внешнем PCI-сервисе.

## Автор

Обучающийся группы **ОБОз-42310МОрпо**
АНО ВО «Московский университет «Синергия»,
факультет информационных технологий,
профиль «Разработка программного обеспечения (Full-stack разработка)».

## Лицензия

Учебный проект. Использование в коммерческих целях не предполагается.
#   s o m e E x p e r i m e n t s  
 #   s o m e E x p e r i m e n t s  
 