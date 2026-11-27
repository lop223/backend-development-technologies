# Лабораторна робота 9: міжсервісна взаємодія через HTTP та gRPC

## Мета роботи

Реалізувати компактну, ізольовану та добре протестовану міжсервісну взаємодію між `helpdesk-system` (сервіс A) та `user-service` (сервіс B) за принципом «Порти й Адаптери», забезпечивши:
- незалежність бізнес-логіки від протоколу передачі даних (`HTTP` або `gRPC`);
- можливість перемикання транспорту через конфігурацію з обов’язковою fail-fast перевіркою на старті;
- явні тайм-аути та граничні терміни виконання (`deadline`);
- уніфіковану обробку транспортних помилок із трансформацією у HTTP-статуси `404` та `503`.

## Структура проєкту

Кореневий Maven-проєкт об’єднує чотири модулі:

- `user-grpc-contract` — спільний модуль Protobuf/gRPC-контрактів;
- `helpdesk-system` — сервіс заявок і категорій (HTTP-порт `8081`);
- `user-service` — сервіс користувачів (HTTP-порт `8082`, gRPC-порт `9092`);
- `notification-service` — сервіс сповіщень та обробки подій RabbitMQ (порт `8083`).

Бізнес-сервіси, як і раніше, не залежать від коду один одного. І `helpdesk-system`, і `user-service` підключають лише модуль контрактів `user-grpc-contract`.

## Три бізнес-дії та порти

Визначено три сценарії, у яких `helpdesk-system` запитує дані в `user-service`:

1. **Пошук користувача за ID** (`UserByIdLookup#getById`) — перевірка виконавця та збагачення заявок іменами автора й виконавця у `TicketServiceImpl`.
2. **Пошук користувача за іменем** (`UserByUsernameLookup#getByUsername`) — визначення ID автора під час створення заявки у `TicketServiceImpl`.
3. **Отримання списку користувачів** (`UsersDirectoryLookup#getAll`) — заповнення списку доступних виконавців у UI-формі (`TicketWebController`).

Контролери та сервіси працюють виключно з цими трьома інтерфейсами-портами та DTO `UserReference(Long id, String username)`, не знаючи, яким саме транспортом виконується виклик.

## Контракт gRPC (`user-grpc-contract`)

Контракт описано у файлі `user-grpc-contract/src/main/proto/user_service.proto` (сервіс `UserLookupGrpcService` з методами `GetAllUsers`, `GetUserById`, `GetUserByUsername`).
Java-класи та gRPC-заглушки генеруються автоматично під час збірки (`protobuf-maven-plugin` + `protoc-gen-grpc-java`) у каталог `target/generated-sources/protobuf` і не зберігаються в Git.

## Реалізація адаптерів і сервера

### HTTP-адаптер (`helpdesk-system`)
- Декларативний клієнт `UserHttpExchangeClient` побудовано на основі Spring `@HttpExchange` / `@GetExchange` поверх `RestClient` та `HttpServiceProxyFactory` (`UserHttpClientConfig`).
- Через `SimpleClientHttpRequestFactory` явно задано `connect-timeout` і `read-timeout`.
- Заголовок `X-Internal-Token` автоматично додається до кожного запиту.
- `HttpUserLookupAdapter` реалізує всі три порти.

### gRPC-сервер (`user-service`)
- `UserGrpcService` обробляє RPC-запити; у разі відсутності користувача повертає gRPC-статус `NOT_FOUND`, для некоректних аргументів — `INVALID_ARGUMENT`.
- `InternalTokenGrpcInterceptor` перевіряє `X-Internal-Token` у gRPC-метаданих (`UNAUTHENTICATED` при невалідному токені).
- `UserGrpcServerLifecycle` (`SmartLifecycle`) запускає та коректно зупиняє gRPC-сервер разом із Spring-контекстом на порту з конфігурації (`grpc.server.port`). За замовчуванням gRPC-сервер вимкнено (`grpc.server.enabled=false`).

### gRPC-адаптер (`helpdesk-system`)
- `UserGrpcClientConfig` створює `ManagedChannel` за хостом і портом із конфігурації (із закриттям при зупинці контексту) та додає `X-Internal-Token` у метадані.
- `GrpcUserLookupAdapter` реалізує всі три порти та на **кожний окремий RPC-виклик** встановлює `deadline` через `.withDeadlineAfter(...)`.

## Вибір транспорту (Fail-Fast) та обробка помилок

- Вибір адаптера визначається властивістю `services.user.transport` (`http` або `grpc`) через `UserClientTransportProperties` та `@ConditionalOnProperty`.
- Якщо вказано невідоме або порожнє значення, застосунок **завершує запуск з помилкою конфігурації** замість мовчазного вибору адаптера за замовчуванням.
- Обидва адаптери повністю ізолюють транспортні винятки (`RestClientException`, `RestClientResponseException`, `StatusRuntimeException`):
    - HTTP `404` / gRPC `NOT_FOUND` -> `ResourceNotFoundException` -> HTTP `404 Not Found` у `GlobalExceptionHandler`;
    - відмова з’єднання, тайм-аут, `DEADLINE_EXCEEDED`, HTTP `5xx`, не-404 помилки або інші gRPC-статуси -> `RemoteServiceUnavailableException` -> HTTP `503 Service Unavailable` у `GlobalExceptionHandler`.

## Конфігурація

### `helpdesk-system` (`application.properties`)
| Властивість | Змінна оточення | Локальне значення за замовчуванням |
|---|---|---|
| `services.user.transport` | `USER_SERVICE_TRANSPORT` | `http` |
| `services.user.base-url` | `USER_SERVICE_URL` / `SERVICES_USER_BASE_URL` | `http://localhost:8082` |
| `services.user.http.connect-timeout` | `USER_SERVICE_HTTP_CONNECT_TIMEOUT` | `2s` |
| `services.user.http.read-timeout` | `USER_SERVICE_HTTP_READ_TIMEOUT` | `4s` |
| `services.user.grpc.host` | `USER_SERVICE_GRPC_HOST` | `localhost` |
| `services.user.grpc.port` | `USER_SERVICE_GRPC_PORT` | `9092` |
| `services.user.grpc.deadline` | `USER_SERVICE_GRPC_DEADLINE` | `3s` |

### `user-service` (`application.yml`)
| Властивість | Змінна оточення | Локальне значення за замовчуванням |
|---|---|---|
| `grpc.server.enabled` | `USER_GRPC_SERVER_ENABLED` | `false` |
| `grpc.server.port` | `USER_GRPC_SERVER_PORT` | `9092` |

У `docker-compose.yml` для `user-service` gRPC-сервер вмикається (`USER_GRPC_SERVER_ENABLED=true`), а `helpdesk-system` використовує `user-service:8082` (REST) і `user-service:9092` (gRPC) з перемиканням через `USER_SERVICE_TRANSPORT`.

## Запуск

Переконайтеся, що файл `.env` у корені проєкту заповнений, після чого перевірте конфігурацію та запустіть систему:

```powershell
docker compose config -q
docker compose up -d --build