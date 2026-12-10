# Runbook — инструкции для дежурного

## Контакты

- Дежурный SRE: Telegram-канал `@fintech_oncall`
- Руководитель разработки: ___ (заполнить)
- Сотрудник ИБ: ___ (заполнить)

## Метрики и мониторинг

- **Grafana**: http://localhost:3001 (admin/admin) — дашборды API, БД, Redis, RabbitMQ
- **Prometheus**: http://localhost:9090 — сбор метрик
- **Alertmanager**: http://localhost:9093 — правила алертов
- **Jaeger**: http://localhost:16686 — distributed tracing

## SLO

- Доступность API: ≥ 99.9% за 30 дней
- Время ответа API (P95): ≤ 200 мс
- Доля ошибок 5xx: ≤ 0.1%

## Частые инциденты

### 1. PostgreSQL: высокая нагрузка на чтение балансов

**Симптомы:** P95 > 200 мс, растущая очередь запросов к БД.

**Действия:**
1. Проверить, что кэш Redis работает (`redis-cli ping`).
2. Увеличить TTL кэша балансов с 5 до 15 секунд.
3. Включить read-реплики (PgBouncer read/write split).
4. Проверить долгие запросы: `SELECT * FROM pg_stat_activity WHERE state='active';`

### 2. RabbitMQ: рост очереди notifications

**Симптомы:** длина очереди > 1000, рост DLQ.

**Действия:**
1. Проверить worker: `docker-compose logs backend | grep 'Notifications worker'`.
2. Проверить SMS-провайдера (если завис).
3. При необходимости масштабировать workers (увеличить `prefetch` и количество реплик).
4. Изучить DLQ: `rabbitmqadmin get queue=notifications.dlq`.

### 3. JWT: массовые 401 ошибки

**Симптомы:** Рост 401 в логах, жалобы пользователей на выкидывание из приложения.

**Действия:**
1. Проверить валидность `JWT_ACCESS_SECRET` (не был ли он изменён).
2. Проверить время на сервере (`timedatectl status`).
3. Проверить количество записей в `refresh_tokens` с `revoked_at IS NULL`:
   `SELECT COUNT(*) FROM refresh_tokens WHERE revoked_at IS NULL;`

### 4. Не работают переводы — все 409 Concurrent-Modification

**Симптомы:** Все POST /api/transfers возвращают 409.

**Действия:**
1. Проверить целостность версий: `SELECT id, version FROM accounts WHERE user_id = '...';`
2. Если версии рассинхронизированы — выполнить `UPDATE accounts SET version = version + 1 WHERE id = '...';` вручную.
3. Перепроверить клиентский код (frontend) — он должен читать актуальную версию перед отправкой.

## Бэкапы

- **PostgreSQL**: ежедневно в 02:00, PITR включён, копия в S3-совместимое хранилище.
- **Redis**: snapshot каждые 5 минут (RDB), AOF выключен.
- **Конфигурация**: в Git (за исключением .env).

Восстановление из бэкапа:
```bash
# Остановить приложение
docker-compose stop backend
# Восстановить из бэкапа
pg_restore -d fintech_app /backups/fintech_2025-12-05.dump
# Перезапустить
docker-compose up -d backend
```

## Развертывание (deploy)

### Staging
1. Push в ветку `main` запускает GitLab CI pipeline.
2. После успешных тестов — авто-деплой в staging.
3. e2e-тесты (Playwright) прогоняются автоматически.

### Production
1. Ручное подтверждение в GitLab CI после проверки staging.
2. Canary-релиз на 10% трафика на 30 минут.
3. При отсутствии ошибок — полный rollout.
4. При росте 5xx > 1% — авто-rollback.

## Процедуры реагирования на инциденты ИБ

### Подозрение на утечку данных

1. Зафиксировать инцидент в журнале (`audit_log`).
2. Уведомить сотрудника ИБ в течение 15 минут.
3. Подготовить уведомление в Роскомнадзор (ФЗ-152, ст. 21) — в течение 24 часов.
4. Подготовить уведомление в Банк России (Положение 423-П) — в течение 1 рабочего дня.

### Компрометация учётных данных

1. Заблокировать пользователя (`UPDATE users SET is_active = FALSE WHERE id = '...';`).
2. Отозвать все refresh-токены (`UPDATE refresh_tokens SET revoked_at = NOW() WHERE user_id = '...';`).
3. Зафиксировать в `audit_log`.
4. Уведомить пользователя.
