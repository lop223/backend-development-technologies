# Лабораторна робота №10: Resilience

## Мета роботи

Забезпечити відмовостійкість мікросервісної взаємодії (`helpdesk-system` → `user-service`), захист від дублювання даних при повторних клієнтських запитах та координацію запланованих завдань у багатоінстансному середовищі:
- ізолювати виклики до `user-service` за допомогою патернів **Retry**, **Circuit Breaker** та **Fallback** (Resilience4j) без змін у бізнес-логіці сервісів і контролерів;
- реалізувати механізм **Idempotency-Key** для безпечного повторення запиту створення заявки (`POST /api/tickets`);
- захистити `@Scheduled`-завдання розподіленим блокуванням у PostgreSQL за допомогою **ShedLock**, щоб у кластері з кількох інстансів завдання виконувалося лише на одному вузлі.

## Структура проєкту

- `user-grpc-contract` — спільний модуль Protobuf/gRPC-контрактів;
- `helpdesk-system` — сервіс заявок і категорій (основний порт `8081`, додатковий інстанс `helpdesk-system-2` на порту `8084` у профілі `ha`);
- `user-service` — сервіс користувачів (HTTP-порт `8082`, gRPC-порт `9092`);
- `notification-service` — сервіс сповіщень та обробки подій RabbitMQ (порт `8083`).

---

## 1. Resilience4j для міжсервісної взаємодії

### Архітектура (Decorator Pattern)

Усі три бізнес-дії звернення до `user-service` (`UserByIdLookup#getById`, `UserByUsernameLookup#getByUsername`, `UsersDirectoryLookup#getAll`) огорнуті декоратором `ResilientUserLookupDecorator`:
- Декоратор реалізує всі три порт-інтерфейси та реєструється як `@Primary` бін у `ResilientUserClientConfig`, огортаючи активний транспортний адаптер (`HttpUserLookupAdapter` або `GrpcUserLookupAdapter`).
- Сервіси (`TicketServiceImpl`) та контролери (`TicketWebController`) залишаються незмінними і не містять залежностей чи анотацій Resilience4j.

### Налаштовані механізми

1. **Порядок аспектів:**
  - `circuit-breaker-aspect-order: 1` (зовнішній шар);
  - `retry-aspect-order: 2` (внутрішній шар).
    Завдяки такому порядку при розімкненому вимикачі запит одразу потрапляє у fallback без повторних спроб і без звернення до `user-service`.

2. **Retry:**
  - застосовується **лише** до тимчасових помилок (`RemoteServiceUnavailableException`);
  - `ResourceNotFoundException` (`404`) додано до `ignore-exceptions` і повторно не виконується.

3. **Circuit Breaker:**
  - відстежує `RemoteServiceUnavailableException` (`record-exceptions`), ігнорує `ResourceNotFoundException` (`ignore-exceptions`);
  - після досягнення порогу відмов переходить у стан `OPEN`, блокує виклики до `user-service`, після завершення очікування переходить у `HALF_OPEN` для пробних запитів і повертається в `CLOSED` при успішній роботі.

4. **Fallback та обробка винятків:**
  - коли автоматичний вимикач у стані `OPEN` (`CallNotPermittedException`), fallback генерує власний виняток `UserServiceCircuitOpenException` (окремий від `RemoteServiceUnavailableException`);
  - `GlobalExceptionHandler` перехоплює `UserServiceCircuitOpenException` і повертає HTTP **`503 Service Unavailable`** із повідомленням причини.

5. **Логування подій (`ResilienceEventLoggingConfig`):**
  - реєструє слухачі на `RetryRegistry` (`onRetry`, `onError`, `onSuccess`) — окремий запис у логах для кожної повторної спроби;
  - реєструє слухачі на `CircuitBreakerRegistry` (`onStateTransition`, `onCallNotPermitted`) — окремий запис для кожного переходу стану вимикача (`CLOSED -> OPEN -> HALF_OPEN -> CLOSED`).

### Параметри конфігурації (`helpdesk-system/src/main/resources/application.yml`)

| Компонент | Параметр | Значення |
|---|---|---|
| `resilience4j.retry` (`userService`) | `max-attempts` | `3` |
| `resilience4j.retry` (`userService`) | `wait-duration` | `500ms` |
| `resilience4j.circuitbreaker` (`userService`) | `sliding-window-type` | `COUNT_BASED` |
| `resilience4j.circuitbreaker` (`userService`) | `sliding-window-size` | `6` |
| `resilience4j.circuitbreaker` (`userService`) | `minimum-number-of-calls` | `4` |
| `resilience4j.circuitbreaker` (`userService`) | `failure-rate-threshold` | `50` |
| `resilience4j.circuitbreaker` (`userService`) | `wait-duration-in-open-state` | `15s` |
| `resilience4j.circuitbreaker` (`userService`) | `permitted-number-of-calls-in-half-open-state` | `2` |

---

## 2. Ключ ідемпотентності (`Idempotency-Key`)

- **Захищений ендпоінт:** `POST /api/tickets` із HTTP-заголовком `Idempotency-Key`.
- **Зберігання в БД:** міграція Liquibase `008-create-idempotency-record-table.yaml` створює таблицю `idempotency_record` з унікальним обмеженням `uq_idempotency_username_key` на пару `(username, idempotency_key)`.
- **Реалізація:**
  - `IdempotencyFilter` (підключений у `SecurityConfig` після `AuthorizationFilter`, із вимкненою подвійною servlet-реєстрацією через `FilterRegistrationBean`);
  - `IdempotencyServiceImpl` та `IdempotencyRecordRepository`.
- **Правила роботи:**
  - перший запит користувача з новим `Idempotency-Key` виконується стандартно, а статус і тіло відповіді зберігаються в БД (якщо `httpStatus < 500`);
  - повторний запит того самого користувача з тим самим `Idempotency-Key` одразу повертає збережену відповідь (із заголовком `X-Idempotent-Replay: true`) без повторного створення заявки;
  - однаковий `Idempotency-Key` від двох різних користувачів обробляється як два незалежні запити;
  - відповіді зі статусом **`5xx`** не зберігаються, дозволяючи клієнту безпечно повторити запит;
  - запити без заголовка `Idempotency-Key` працюють у звичному режимі.

---

## 3. Розподілене блокування запланованого завдання (`ShedLock`)

- **Таблиця блокувань:** міграція Liquibase `009-create-shedlock-table.yaml` створює таблицю `shedlock` (`name`, `lock_until`, `locked_at`, `locked_by`).
- **Конфігурація (`ShedLockConfig`):** вмикає `@EnableScheduling` та `@EnableSchedulerLock`, використовує `JdbcTemplateLockProvider` з `.usingDbTime()`.
- **Запланований метод (`TicketPulseScheduledTask#logActiveTicketsPulse`):**
  - запускається за розкладом `fixedRateString = ${app.scheduling.heartbeat-fixed-delay:PT15S}`;
  - захищений анотацією `@SchedulerLock(name = "ticketPulseScheduledTask", lockAtMostFor = "PT30S", lockAtLeastFor = "PT10S")` та перевіркою `LockAssert.assertLocked()`;
  - виводить у лог ідентифікатор інстансу (`app.instance-id`) та поточну кількість заявок у статусах `NEW` і `IN_PROGRESS`.

---

## Запуск і перевірка

### 1. Запуск тестів
```powershell
mvn clean test
```
Покриття включає unit- і Spring-тести для `ResilientUserLookupDecorator`, `ResilienceEventLoggingConfig`, `GlobalExceptionHandler`, `IdempotencyServiceImpl`, `IdempotencyFilter` та `TicketPulseScheduledTask` / `ShedLockConfig`.

### 2. Запуск двох інстансів `helpdesk-system` у Docker Compose
Переконайтеся, що файл `.env` заповнений, та запустіть систему з профілем `ha` (піднімає `helpdesk-system` на `8081` і `helpdesk-system-2` на `8084` із спільною БД `helpdesk-postgres`):
```powershell
docker compose --profile ha up -d --build
```

Перегляд логів обох інстансів для перевірки `ShedLock`:
```powershell
docker compose logs -f helpdesk-system helpdesk-system-2
```
У логах запис `[ShedLock] Instance '...' checked active tickets...` з’являтиметься лише на одному інстансі за цикл.

Перевірка стану блокування в БД:
```powershell
docker compose exec helpdesk-postgres psql -U helpdesk_user -d helpdesk_db -c "SELECT * FROM shedlock;"
```

### 3. Перевірка `Idempotency-Key` і `Resilience4j`
- Повторний `POST /api/tickets` з тим самим `Authorization: Bearer <TOKEN>` і `Idempotency-Key: <KEY>` повертає ту саму збережену відповідь без створення дубліката в таблиці `ticket`.
- Зупинка `user-service` (`docker compose stop user-service`) під час звернень до `/api/tickets` демонструє в логах спроби `Retry`, перехід `CircuitBreaker` у `OPEN`, відповіді `503` із повідомленням про розімкнений вимикач (та відсутність збереження `5xx` у `idempotency_record`), а після запуску `docker compose start user-service` — автоматичне відновлення через `HALF_OPEN` до `CLOSED`.