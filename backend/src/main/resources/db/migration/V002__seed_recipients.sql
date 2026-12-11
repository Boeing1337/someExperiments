-- Демо-клиенты для P2P-переводов: 10 пользователей, пароль у всех Test12345!
-- (hash скопирован с заведённого через /auth/register пользователя с тем же паролем).
-- Идемпотентно по обоим уникальным ключам (email и phone).

INSERT INTO fintech.users (email, phone, password_hash, first_name, last_name, is_active, is_verified, two_factor_enabled)
SELECT v.email, v.phone, v.password_hash, v.first_name, v.last_name, true, true, true
FROM (VALUES
    ('alice@test.local',   '+79001112233', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Alice', 'Testova'),
    ('bob@test.local',     '+79001114444', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Bob',   'Testov'),
    ('carol@test.local',   '+79001116666', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Carol', 'Testova'),
    ('dave@test.local',    '+79001118888', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Dave',  'Testov'),
    ('erin@test.local',    '+79001111111', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Erin',  'Testova'),
    ('frank@test.local',   '+79001113333', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Frank', 'Testov'),
    ('grace@test.local',   '+79001115555', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Grace', 'Testova'),
    ('heidi@test.local',   '+79001117777', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Heidi', 'Testova'),
    ('ivan@test.local',    '+79001119999', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Ivan',  'Testov'),
    ('judy@test.local',    '+79001110000', '$2a$12$JuyiL4Eng.gGbWrlTuEo0.xDmvshsxkyyj4Es9Z5MGaESjPGiwFU6', 'Judy',  'Testova')
) AS v(email, phone, password_hash, first_name, last_name)
WHERE NOT EXISTS (SELECT 1 FROM fintech.users u WHERE u.email = v.email)
  AND NOT EXISTS (SELECT 1 FROM fintech.users u WHERE u.phone = v.phone);

-- У каждого демо-клиента — по одному активному счёту с деньгами для входящих P2P.
INSERT INTO fintech.accounts (user_id, name, type, currency, balance, status)
SELECT u.id, 'Основная карта', 'debit', 'RUB', 1000::numeric, 'active'
FROM fintech.users u
WHERE u.email LIKE '%@test.local'
  AND NOT EXISTS (SELECT 1 FROM fintech.accounts a WHERE a.user_id = u.id);
