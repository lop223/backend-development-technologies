# Лабораторна робота №11: Auditing

## Мета роботи

Забезпечити прозорий аудит змін даних, повне версіонування сутностей та безпечний пакетний імпорт довідників у системі Helpdesk:
- відстежувати автора і час створення/оновлення трьох основних сутностей (`Ticket`, `Category`, `AppUser`) через **Spring Data JPA Auditing** та `AuditorAware` із `SecurityContext` (з коректною обробкою відсутності користувача);
- зберігати повну історію версій сутностей через **Hibernate Envers** із кастомною таблицею ревізій `revinfo` (номер, час, автор), виключенням менш цінного поля через `@NotAudited` та REST-ендпоінтами перегляду історії для `ADMIN`;
- реалізувати **chunk-oriented Spring Batch job** імпорту категорій із CSV з перевіркою правил, створенням/оновленням/фільтрацією незмінених рядків, лімітом пропусків (skip) із логуванням номера рядка та причини, власною технічною identity імпорту, захистом від дублікатів (`409 Conflict` + параметр `force`) та захистом імені файлу від path traversal;
- керувати схемою таблиць аудиту, Envers, Spring Batch і тригерного версіонування виключно через міграції **Liquibase**;
- (* бонус) реалізувати версіонування сутностей на рівні PostgreSQL за допомогою PL/pgSQL-функції та тригерів.

---

## 1. Spring Data JPA Auditing (`createdAt`, `createdBy`, `updatedAt`, `updatedBy`)

- **Охоплені сутності:**
  - `Ticket` та `Category` (`helpdesk-system`, спільний `@MappedSuperclass` `AuditableEntity` з `@EntityListeners(AuditingEntityListener.class)`);
  - `AppUser` (`user-service`, `@EntityListeners(AuditingEntityListener.class)`).
- **Отримання користувача (`SpringSecurityAuditorAware`):**
  - зчитує `Authentication` із `SecurityContextHolder`;
  - для REST API (`Jwt`) використовує claim `preferred_username`, для Web UI (`OidcUser`) — `preferredUsername`, для технічних/batch-токенів — `Authentication#getName()`;
  - якщо `Authentication` відсутня (`null`), неавтентифікована або є `AnonymousAuthenticationToken`, повертається технічне значення **`SYSTEM`** (це запобігає появі `null` або `"anonymousUser"` під час роботи Quartz/ShedLock-завдань чи системних операцій).
- **Конфігурація:** `@EnableJpaAuditing(auditorAwareRef = "auditorProvider")` винесено в окремий клас `JpaAuditingConfig` (без прив’язки до `@SpringBootApplication`), щоб не ламати web-slice тести.

---

## 2. Історія змін через Hibernate Envers та `@NotAudited`

- **Ревізії (`AuditRevisionEntity` + `AuditRevisionListener`):**
  - таблиця `revinfo` зберігає `rev` (номер ревізії), `revtstmp` (час ревізії) та `username` (автор ревізії, отриманий через `SpringSecurityAuditorAware`).
- **Таблиці історії:** `category_aud`, `ticket_aud` (`helpdesk-system`) та `app_user_aud` (`user-service`), створені міграціями Liquibase (`011-create-envers-tables.yaml` та `user-service-004-create-envers-tables`). Увімкнено `org.hibernate.envers.store_data_at_delete=true`, щоб фіксувати стан сутності навіть при видаленні (`DEL`).
- **Виключене поле (`@NotAudited`):**
  - виключено поле **`updatedAt`** у `AuditableEntity` та `AppUser`;
  - **обґрунтування:** кожна ревізія в `revinfo` вже містить точну мітку часу `revtstmp`, тому дублювати `updated_at` в таблицях `*_aud` при кожній зміні недоцільно з погляду обсягу БД та інформаційної цінності. Водночас в основних таблицях `updated_at` збережено для швидких поточних запитів.
- **Ендпоінти перегляду історії (лише для `ADMIN`):**
  - `GET /api/tickets/{id}/history` (`helpdesk-system`)
  - `GET /api/categories/{id}/history` (`helpdesk-system`)
  - `GET /api/users/{id}/history` (`user-service`)

---

## 3. Chunk-oriented Spring Batch імпорт CSV (`CategoryImportJobConfig`)

### Архітектура та конфігурація
- **Схема Spring Batch:** створена Liquibase-міграцією `012-create-spring-batch-tables.sql`, у `application.properties` задано `spring.batch.jdbc.initialize-schema=never` та `spring.batch.job.enabled=false`.
- **Параметри конфігурації (`application.properties`):**
  - `app.batch.category-import.chunk-size=5`
  - `app.batch.category-import.skip-limit=10`
  - `app.batch.category-import.storage-dir=${java.io.tmpdir}/helpdesk-imports`
  - `spring.servlet.multipart.max-file-size=20MB`, `spring.servlet.multipart.max-request-size=20MB`
- **Етапи чанку:**
  1. **Reader (`FlatFileItemReader<CategoryCsvRow>`):** `@StepScope`, читає завантажений CSV-файл, пропускає заголовок (`linesToSkip=1`), зберігає номер рядка у `CategoryCsvRow`.
  2. **Processor (`CategoryImportProcessor`):**
    - перевіряє правила (`name` не порожній, `<= 100` символів; `description` `<= 500` символів; при порушенні кидає `InvalidCsvRowException` із номером рядка);
    - нову категорію створює;
    - наявну категорію зі зміненим описом оновлює;
    - незмінену категорію відфільтровує (повертає `null`, збільшуючи `filterCount`).
  3. **Writer:** у межах чанку дедуплікує записи за `name` та зберігає через `CategoryRepository#saveAll`.
- **Skip з лімітом та логуванням (`CategoryImportSkipListener`):**
  - пропускає помилки парсингу (`FlatFileParseException`) і помилки валідації (`InvalidCsvRowException`) у межах `skipLimit`;
  - кожен пропуск логується із зазначенням фази (`READ`/`PROCESS`/`WRITE`), **номера рядка CSV** та **причини**.
- **Власна identity імпорту (`BatchAuditIdentityListener`):**
  - перед виконанням кроку встановлює в `SecurityContextHolder` технічну автентифікацію **`batch-import`** (`ROLE_BATCH_IMPORT`), а після завершення відновлює контекст;
  - завдяки цьому в колонках `created_by`/`updated_by` та в `revinfo.username` фіксується, що зміну виконав саме пакетний імпорт, а не людина.

### REST API імпорту (лише `ADMIN`)
- `POST /api/imports/categories` (`multipart/form-data`, поля `file` та опціональне `force=false`):
  - запускає job асинхронно (`asyncJobLauncher` на базі `TaskExecutorJobLauncher`) і одразу повертає **`202 Accepted`** із `executionId`;
  - обчислює SHA-256 вмісту файлу як ідентифікуючий `JobParameter` — повторне завантаження того самого файлу при `force=false` відхиляється зі статусом **`409 Conflict`**; при `force=true` додається унікальний `reimportRunId` для свідомого повторного запуску;
  - `ImportFileStorageService` захищає ім'я файлу від **path traversal** (заборона `..`, `/`, `\`, `:`, null-байтів, суворий allow-list `<name>.csv` і перевірка `targetPath.startsWith(baseDir)`).
- `GET /api/imports/categories/{executionId}`:
  - повертає статус виконання (`STARTING`, `STARTED`, `COMPLETED`, `FAILED`) та лічильники **`readCount`**, **`writeCount`**, **`filterCount`**, **`skipCount`**.

---

## 4. (* Бонус) Версіонування сутностей на рівні PostgreSQL

- Міграція `013-create-db-trigger-versioning.sql` створює:
  - таблицю `entity_db_version_history` (`table_name`, `entity_id`, `version_number`, `operation`, `changed_at`, `changed_by`, `db_user`, `old_data JSONB`, `new_data JSONB`);
  - PL/pgSQL-функцію `fn_track_entity_db_version()` з `pg_advisory_xact_lock` для безпечного інкременту `version_number`;
  - тригери `trg_ticket_db_version` та `trg_category_db_version` (`AFTER INSERT OR UPDATE OR DELETE`).
- Доступний read-only ендпоінт для `ADMIN`: `GET /api/db-versions/{tableName}/{entityId}` (`tableName` ∈ `{ticket, category}`).

---

## Перевірка та запуск

### 1. Запуск тестів
```powershell
mvn clean test
```
Покриття включає тести для:
- `SpringSecurityAuditorAware` (`Jwt`, `OidcUser`, `batch-import`, відсутність користувача / `AnonymousAuthenticationToken` -> `SYSTEM`);
- `AuditHistoryController` та наявності `@NotAudited` на `updatedAt`;
- `CategoryImportProcessor`, `CategoryCsvReaderTest`, `BatchAuditIdentityListener`, `ImportFileStorageService` (path traversal), `CategoryImportService` (`409` та `force=true`, лічильники), `CategoryImportController` (`202`, `409`, `400`);
- `DbVersionHistoryController`.

### 2. Перевірка в Docker Compose
```powershell
docker compose up -d --build
```

Приклад CSV-файлу (`categories.csv`):
```csv
name,description
Cloud,Хмарні сервіси та інфраструктура
Мережа,"Проблеми з мережею, VPN та Wi-Fi"
,Порожня назва буде пропущена і залогована
НекоректнийРядокБезКоми
```

1. **Запуск імпорту (`ADMIN` JWT-токен):**
```powershell
curl.exe -i -X POST "http://localhost:8081/api/imports/categories" `
  -H "Authorization: Bearer $ADMIN_TOKEN" `
  -F "file=@categories.csv"
```
Очікувана відповідь: **`202 Accepted`** з `executionId`.

2. **Перевірка статусу та лічильників:**
```powershell
curl.exe -s "http://localhost:8081/api/imports/categories/1" `
  -H "Authorization: Bearer $ADMIN_TOKEN"
```
У відповіді відобразяться `readCount`, `writeCount`, `filterCount` та `skipCount`.

3. **Перевірка повторного імпорту (`409 Conflict` і `force=true`):**
- Повторний запит без `force=true` поверне **`409 Conflict`**.
- Запит з `?force=true` запустить імпорт повторно (`202 Accepted`), а незмінені рядки будуть відфільтровані (`filterCount`).

4. **Перевірка історії Envers та DB-тригерів:**
```powershell
curl.exe -s "http://localhost:8081/api/categories/1/history" -H "Authorization: Bearer $ADMIN_TOKEN"
curl.exe -s "http://localhost:8081/api/tickets/1/history" -H "Authorization: Bearer $ADMIN_TOKEN"
curl.exe -s "http://localhost:8081/api/db-versions/category/1" -H "Authorization: Bearer $ADMIN_TOKEN"
```
У записах історії для змін, зроблених імпортом, у полі `revisionAuthor` / `createdBy` / `updatedBy` буде вказано **`batch-import`**.