# API — краткое описание

Полная спецификация в OpenAPI 3.0 доступна по адресу `/api/docs` (Swagger UI)
после запуска приложения.

## Базовый URL

```
http://localhost:4000/api
```

## Аутентификация

Все защищённые эндпоинты требуют заголовок:

```
Authorization: Bearer <accessToken>
```

`accessToken` выдаётся в ответе `POST /api/auth/login` (или `POST /api/auth/otp/verify`,
если включена 2FA). TTL access-токена — 15 минут.

Для обновления — `POST /api/auth/refresh` с `refreshToken` в теле (ротация: старый
refresh-токен отменяется, выдаётся новая пара).

## Эндпоинты

### Auth

#### POST /auth/register
Регистрация нового пользователя. После регистрации высылается OTP на телефон.

**Body:**
```json
{
  "email": "user@example.com",
  "phone": "+79991234567",
  "password": "Test12345!",
  "firstName": "Иван",
  "lastName": "Иванов",
  "middleName": "Иванович"
}
```

**Response 201:**
```json
{
  "user": { "id": "uuid", "email": "...", "phone": "..." },
  "otpRequired": true
}
```

#### POST /auth/login
**Body:** `{ "email": "...", "password": "..." }`

**Response 200** (если 2FA выключена):
```json
{
  "user": { "id": "...", "email": "..." },
  "accessToken": "...",
  "refreshToken": "...",
  "expiresIn": 900
}
```

**Response 200** (если 2FA включена):
```json
{
  "otpRequired": true,
  "userId": "uuid",
  "message": "OTP code sent to your phone"
}
```

#### POST /auth/otp/verify
**Body:** `{ "userId": "uuid", "code": "123456", "purpose": "login" }`

**Response 200:** токены как в /login.

#### POST /auth/refresh
**Body:** `{ "refreshToken": "..." }`

**Response 200:** новая пара токенов.

### Accounts (требуют Bearer)

#### GET /accounts
Список счетов текущего пользователя.

**Response 200:** `{ "accounts": [...] }`

#### POST /accounts
Создать новый счёт.

**Body:** `{ "name": "Накопительный", "type": "savings", "currency": "RUB" }`

#### GET /accounts/:id/balance
Баланс счёта (с Redis-кэшем).

### Transfers (требуют Bearer)

#### POST /transfers
Выполнить перевод. **Идемпотентный** — передавайте заголовок `Idempotency-Key: <uuid>`.

**Body (между своими счетами):**
```json
{
  "fromAccountId": "uuid",
  "toAccountId": "uuid",
  "amount": 1000.50,
  "currency": "RUB",
  "description": "На накопительный"
}
```

**Body (P2P по телефону):**
```json
{
  "fromAccountId": "uuid",
  "counterpartyPhone": "+79991234567",
  "amount": 500,
  "description": "Возвращаю долг"
}
```

**Response 201:**
```json
{
  "transfer": {
    "id": "uuid",
    "status": "completed",
    "amount": 1000.5,
    "currency": "RUB",
    "createdAt": "2025-12-05T10:00:00.000Z"
  }
}
```

#### GET /transfers/history
Пагинированная история операций с фильтрами.

**Query:** `?from=ISO&to=ISO&minAmount=100&maxAmount=10000&category=uuid&limit=50&offset=0`

### Analytics (требуют Bearer)

#### GET /analytics/spending
Расходы по категориям за период.

**Query:** `?from=ISO&to=ISO`

**Response 200:**
```json
{
  "total": "12500.00",
  "categories": [
    { "categoryName": "Продукты", "totalSpent": "5000.00", "count": 12, "percentage": 40.0 },
    { "categoryName": "Транспорт", "totalSpent": "3000.00", "count": 5, "percentage": 24.0 }
  ]
}
```

#### GET /analytics/export
Экспорт выписки в CSV (PDF — в разработке).

**Query:** `?from=ISO&to=ISO&format=csv`

**Response 200:** `Content-Type: text/csv`, `Content-Disposition: attachment; filename="statement.csv"`

## Коды ошибок

| Код | Описание |
|-----|----------|
| 400 | validation_error — некорректные данные в запросе |
| 401 | invalid_token / invalid_credentials / invalid_refresh_token |
| 403 | forbidden — нет прав на ресурс |
| 404 | not_found — ресурс не существует |
| 409 | already_exists / concurrent_modification |
| 429 | rate_limit_exceeded / otp_max_attempts |
| 500 | internal_error |
