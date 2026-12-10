# Архитектура системы

## Обзор

Приложение «Личный кабинет управления счетами» построено на платформе
**Spring Boot 3.3 + Kotlin 2.0 + Gradle 8.10** (backend) с React SPA на фронтенде.
Backend следует модульной архитектуре в одном Spring Boot приложении с выделением
функциональных модулей и общих слоёв (security, persistence, messaging, audit).

## C4 Model — Level 1: System Context

```
[Пользователь] ──> [Web SPA (React)] ──> [Spring Boot API (Kotlin)] ──> [Внешние сервисы]
                                                  │                            │
                                                  │                            ├─ SMS-провайдер (OTP)
                                                  │                            ├─ Платёжный шлюз (P2P)
                                                  │                            └─ Эквайринг (токенизация PAN)
                                                  │
                                                  ├─> [PostgreSQL]  (оперативные данные)
                                                  ├─> [Redis]       (кэш балансов)
                                                  └─> [RabbitMQ]    (очередь уведомлений)
```

## C4 Model — Level 2: Containers

| Контейнер | Технология | Назначение |
|-----------|------------|------------|
| Web Frontend | React 18 + TypeScript + Vite + Material UI | SPA-клиент (личный кабинет) |
| Backend API | Kotlin 2.0 + Spring Boot 3.3 + Gradle | REST API, бизнес-логика, безопасность |
| Spring Security | OAuth2 Resource Server, JWT (HMAC-SHA256) | Stateless auth + 2FA |
| Spring Data JPA | Hibernate 6 | ORM для PostgreSQL, идемпотентные операции через `@Lock(PESSIMISTIC_WRITE)` |
| Spring Data Redis | Lettuce connection, Spring Cache abstraction | Кэш балансов (TTL=5s) |
| Spring AMQP | RabbitTemplate + `@RabbitListener` | Асинхронная отправка уведомлений (DLX + retry) |
| Flyway | Flyway Core + PostgreSQL plugin | Управление миграциями схемы БД |
| Springdoc OpenAPI | Springdoc + Swagger UI | Автогенерация API-документации |
| Spring Actuator | Micrometer + Prometheus | Метрики и health checks |
| PostgreSQL 15 | SQL | Оперативные данные (users, accounts, transactions, audit_log) |
| Redis 7 | In-memory cache | Кэш балансов (TTL=5s), кэш сессий |
| RabbitMQ 3 | AMQP | Асинхронные уведомления (DLX + retry, ручной ack) |

## Spring-конфигурация

Конфигурация загружается из `application.yml` и переменных окружения:

```yaml
spring:
  datasource:           # PostgreSQL (HikariCP pool, max=20)
  jpa:                  # Hibernate (ddl-auto: validate — схему управляет Flyway)
  flyway:               # locations: classpath:db/migration
  data:
    redis:              # Lettuce, pool max-active=16
  rabbitmq:             # listener.simple: manual ack, prefetch=10, retry 3 attempts
  security:
    oauth2:
      resourceserver:
        jwt:            # secret-key, access-ttl=PT15M, refresh-ttl=P30D
```

Type-safe binding через `@ConfigurationProperties` (`AppProperties`, `JwtProperties`).

## Идемпотентность переводов

Клиент передаёт заголовок `Idempotency-Key: <uuid>` при вызове `POST /api/transfers`.
`TransfersController` передаёт ключ в `TransfersService.executeTransfer`:

1. `transactionRepository.findByIdempotencyKeyAndUserId(key, userId)` — если запись есть,
   возвращается существующий результат без повторных действий.
2. Иначе выполняется новый перевод с записью ключа в `transactions.idempotency_key`.
3. Уникальный индекс на `(idempotency_key, user_id)` гарантирует защиту на уровне БД.

## Оптимистичная блокировка балансов

`AccountsService.adjustBalanceWithLock(accountId, delta, expectedVersion)`:

1. `accountRepository.findByIdForUpdate(id)` — `@Lock(LockModeType.PESSIMISTIC_WRITE)`,
   что соответствует `SELECT ... FOR UPDATE` в PostgreSQL;
2. Проверка `account.version == expectedVersion`;
3. `account.balance += delta; account.version += 1`;
4. Если версия изменилась — выбрасывается `OptimisticLockException`,
   в сервисе переводов транслируется в HTTP 409 `concurrent_modification`.

Дополнительно — `@CacheEvict("balances", key = "#accountId")` автоматически
инвалидирует кэш Redis при изменении баланса.

## Кэширование балансов

- `AccountsService.getBalance()` помечен `@Cacheable("balances", key = "#accountId")`;
- Spring Data Redis автоматически проверяет кэш и при промахе выполняет запрос к БД;
- TTL кэша — 5 секунд (`RedisCacheConfiguration.entryTtl`);
- При `adjustBalanceWithLock` — `@CacheEvict` удаляет ключ.

## Партицирование транзакций

Таблица `transactions` партицирована по месяцам (`PARTITION BY RANGE (created_at)`),
см. `V001__init.sql`. Это обеспечивает:
- быстрый поиск по дате (scan только нужной партиции);
- лёгкое архивирование старых данных (detach + move to cold storage);
- параллельные агрегаты по разным периодам.

## Журналирование и аудит

- Структурированные логи через `kotlin-logging` (SLF4J под капотом Spring Boot Logback);
- `AuditLogFilter extends OncePerRequestFilter` — для каждого чувствительного запроса
  (POST/PUT/PATCH/DELETE на `/api/transfers`, `/api/accounts`, `/api/auth/*`)
  асинхронно через `Thread.startVirtualThread` (Java 21 virtual threads) пишет запись
  в append-only таблицу `audit_log` (user_id, action, IP, User-Agent, метаданные);
- Запись — fire-and-forget, не блокирует HTTP-ответ.

## Безопасность

- **TLS 1.3** с HSTS (для prod; в dev — HTTP);
- Шифрование чувствительных данных в покое AES-256-GCM (pgcrypto в PostgreSQL);
- **JWT HMAC-SHA256** (access 15 мин + refresh 30 дней с rotation);
- **2FA через OTP**: 6-значный код, SHA-256 hash, TTL 5 минут, max 3 попытки;
- **Spring Security filter chain** — все endpoints, кроме публичных, требуют Bearer JWT;
- **Rate limiting** через `OncePerRequestFilter` (на базе Redis): 100 req/мин на API,
  10 попыток входа/15 минут;
- CORS ограничен `app.cors.allowed-origins`;
- Password hashing — `BCryptPasswordEncoder(rounds = 12)`;
- Secrets — через переменные окружения (в проде — HashiCorp Vault + Spring Cloud Vault).

## Соответствие регуляторным нормам

| Норма | Как реализовано |
|-------|-----------------|
| ФЗ-152 «О персональных данных» | Согласие при регистрации, журнал доступа (audit_log), удаление по требованию |
| ФЗ-115 (антиотмывочное) | Идентификация при регистрации, передача метаданных в АБС комплаенса |
| ФЗ-161 «О национальной платёжной системе» | Идемпотентность переводов, аудит операций |
| Положения ЦБ № 719-П, № 716-П | TLS 1.3, шифрование в покое, RBAC, audit log |
| PCI DSS | Scope минимизирован — PAN не хранится, токенизация во внешнем сервисе |
| ФЗ-63 об ЭЦП | Поддержка webhook-подписей с HMAC-SHA256 |

## Масштабируемость

- Spring Boot приложение stateless — горизонтальное масштабирование через k8s Deployment (HPA по CPU/RPS);
- PostgreSQL: read-реплики + PgBouncer (read/write split) для масштабирования чтения;
- Redis Cluster для кэша;
- RabbitMQ: prefetch=10 на consumer, при росте очереди — масштабирование числа replicas;
- HikariCP pool max=20 connections per instance.
