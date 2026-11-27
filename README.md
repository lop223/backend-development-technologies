# Лабораторна робота №12: Reporting

## Мета роботи

Реалізувати у системі Helpdesk (`helpdesk-system`) підсистему формування друкованих документів та аналітичних звітів:
- видача клієнтського PDF-документа (квитанції-підтвердження заявки) через **FreeMarker** та **OpenHTMLtoPDF** з винесеними в окремий файл стилями (`#include "styles.css"`), окремими Print DTO та обчисленням дат, часової зони, знижок і підсумків у Java;
- підтримка української кирилиці через вбудований шрифт **Noto Sans** із перевіркою його наявності та гліфів під час старту програми (`fail-fast`);
- багатосторінковий адміністративний PDF-звіт із нумерацією сторінок, повторенням шапки таблиці на кожній сторінці та перевіркою ліміту записів із конфігурації;
- атомарний рендеринг у буфер (при помилці шаблону чи рендерингу клієнт отримує JSON-помилку, а не напівпорожній PDF);
- потоковий експорт усіх заявок у **CSV** для адміністратора (`StreamingResponseBody` + пакетне читання через `PageRequest`), щоб вивантаження не вичерпувало пам’ять і не блокувало сервіс;
- персистентно ідемпотентний експорт другого PDF-документа (акту опрацювання заявки), який зберігається на диску та в БД і повертається користувачеві навіть після повного перезапуску програми.

---

## 1. Використані бібліотеки (перевірено актуальні версії на Maven Central)

- **`org.freemarker:freemarker:2.3.35`** — підключено напряму з ізольованим біном `reportFreemarkerConfig`, щоб не конфліктувати з Thymeleaf Web UI. Увімкнено `HTMLOutputFormat` для `.ftlh` та `TemplateExceptionHandler.RETHROW_HANDLER`.
- **`io.github.openhtmltopdf:openhtmltopdf-pdfbox:1.1.117`** та **`openhtmltopdf-slf4j:1.1.117`** — підтримуваний форк OpenHTMLtoPDF на базі Apache PDFBox 3.

---

## 2. Шаблони, `#include`, Print DTO та обчислення в Java

- **Print DTO** (шаблони ніколи не отримують JPA entity):
  - `TicketConfirmationReportDto` (`ticket-confirmation.ftlh`) — квитанція заявки;
  - `AdminTicketListReportDto` (`admin-tickets-report.ftlh`) — адміністративний реєстр;
  - `TicketServiceActReportDto` (`ticket-act.ftlh`) — офіційний акт опрацювання з `generationId`.
- **Стилі через `#include`:** спільний файл `templates/reports/styles.css` підключається всередині `<style><#include "styles.css"></style>`.
- **Обчислення в Java (`ReportDataAssembler`):**
  - перетворення дат у конфігуровану часову зону (`app.reporting.time-zone`, за замовчуванням `Europe/Kyiv`);
  - розрахунок дедлайнів SLA (`HIGH` — 4 год, `MEDIUM` — 24 год, `LOW` — 72 год) та статусу дотримання SLA;
  - формування рядків специфікації, обчислення знижок (`LOW` -10%, `RESOLVED`/`CLOSED` -5%, комбіновано до 15%) та підсумків у `BigDecimal`.

---

## 3. Українська кирилиця та перевірка шрифту при старті

- У ресурсах `helpdesk-system/src/main/resources/fonts/` вбудовано `NotoSans-Regular.ttf` та `NotoSans-Bold.ttf`.
- `ReportFontValidator` (`InitializingBean`) при запуску програми перевіряє існування файлів, їхню непорожність і наявність гліфів української абетки (включно з `Ґ`, `Є`, `І`, `Ї`, `№`) через `TTFParser`. Якщо шрифт відсутній або пошкоджений — запуск переривається з `IllegalStateException`.
- `PdfRenderingService` вбудовує обидва накреслення (`400` і `700`) у `PdfRendererBuilder`.

---

## 4. Надійність, адміністративний PDF із лімітом та потоковий CSV

- **Без напівпорожніх файлів:** HTML генерується у `StringWriter`, а PDF — у `ByteArrayOutputStream`. При помилці `TemplateException` або рендерингу виникає `ReportGenerationException`, і `GlobalExceptionHandler` повертає `500` з `Content-Type: application/json`.
- **Адміністративний PDF (`GET /api/reports/tickets/admin-pdf`, роль `ADMIN`):**
  - `@page` додає в колонтитул `"Сторінка X з Y"`;
  - `thead { display: table-header-group; }` повторює шапку таблиці на кожній сторінці;
  - перед завантаженням даних перевіряється `app.reporting.admin-pdf-max-records` (за замовчуванням `100`). При перевищенні повертається **`422 Unprocessable Entity`** із JSON-підказкою перейти на CSV-експорт.
- **Потоковий CSV (`GET /api/reports/tickets/csv`, роль `ADMIN`):**
  - повертається через `StreamingResponseBody` з UTF-8 BOM (для коректного відкриття в Excel) та пакетним читанням з БД (`PageRequest` по `app.reporting.csv-batch-size=500`, `@EntityGraph(attributePaths = "category")`), не утримуючи всі записи в пам’яті.

---

## 5. Другий PDF-документ із персистентною ідемпотентністю

- Ендпоінт `POST /api/reports/tickets/{id}/act-pdf` (опціональний заголовок `Idempotency-Key`) генерує **Акт опрацювання заявки** з унікальним `generationId` (UUID) та часом випуску.
- Файл атомарно зберігається на диск (`app.reporting.storage-dir`, у Docker — persistent volume `helpdesk_reports_data:/app/reports`), а метадані (`report_key`, `generation_id`, `file_path`, `sha256`, `file_size`) — у таблицю `generated_pdf_report` (міграція Liquibase `014-create-generated-pdf-report-table.yaml`).
- При повторному запиті (зокрема **після перезапуску сервісу**) повертається збережений із диска файл без повторного рендерингу, із заголовками `X-Report-Cached: true`, тим самим `X-Report-Generation-Id` та `X-Report-Sha256`.

---

## Перевірка та запуск

### 1. Запуск тестів

```powershell
mvn clean test
```

Нові тести у `helpdesk-system/src/test/java/` перевіряють:
- `ReportFontValidatorTest` — валідацію наявності та гліфів українських шрифтів при старті;
- `ReportDataAssemblerTest` — Java-обчислення часової зони, SLA, знижок і підсумків;
- `PdfRenderingServiceTest` — реальний рендеринг PDF (через Apache PDFBox 3), читабельність українського тексту (`Ґ`, `Є`, `І`, `Ї`), багатосторінковість із нумерацією та відсутність напівпорожніх файлів при помилці шаблону;
- `TicketReportServiceTest` — перевищення ліміту адмін-звіту, збереження і повернення ідемпотентного PDF після імітації перезапуску, потоковий CSV батчами;
- `ReportControllerTest` — HTTP-відповіді `200`, `422 JSON`, `500 JSON`, заголовки ідемпотентності та `StreamingResponseBody`.

### 2. Перевірка в Docker Compose

```powershell
docker compose up -d --build
```

1. **Клієнтський PDF (квитанція заявки #1):**

```powershell
curl.exe -o ticket-1-confirmation.pdf `
  -H "Authorization: Bearer $USER_TOKEN" `
  "http://localhost:8081/api/reports/tickets/1/confirmation-pdf"
```

2. **Адміністративний PDF та потоковий CSV (з `ADMIN_TOKEN`):**

```powershell
curl.exe -o admin-tickets.pdf `
  -H "Authorization: Bearer $ADMIN_TOKEN" `
  "http://localhost:8081/api/reports/tickets/admin-pdf"

curl.exe -o tickets-export.csv `
  -H "Authorization: Bearer $ADMIN_TOKEN" `
  "http://localhost:8081/api/reports/tickets/csv"
```

*(Для перевірки ліміту можна запустити контейнер із `APP_REPORTING_ADMIN_PDF_MAX_RECORDS=1` — за наявності 2+ заявок сервер поверне `422` JSON замість PDF.)*

3. **Демонстрація ідемпотентності другого PDF після перезапуску програми (пп. 7–8):**

```powershell
# Перший запит: створює та зберігає документ (X-Report-Cached: false)
curl.exe -D headers-before.txt -o act-before.pdf -X POST `
  -H "Authorization: Bearer $USER_TOKEN" `
  -H "Idempotency-Key: lab12-demo-1" `
  "http://localhost:8081/api/reports/tickets/1/act-pdf"

# Перезапуск сервісу
docker compose restart helpdesk-system

# Запит після перезапуску: повертає той самий файл (X-Report-Cached: true, ідентичні Generation-Id і SHA-256)
curl.exe -D headers-after.txt -o act-after.pdf -X POST `
  -H "Authorization: Bearer $USER_TOKEN" `
  -H "Idempotency-Key: lab12-demo-1" `
  "http://localhost:8081/api/reports/tickets/1/act-pdf"

Get-FileHash act-before.pdf, act-after.pdf -Algorithm SHA256
```

Значення `X-Report-Generation-Id`, `X-Report-Sha256` та SHA-256 файлів `act-before.pdf` і `act-after.pdf` будуть **повністю ідентичними**, а у `headers-after.txt` буде `X-Report-Cached: true`.