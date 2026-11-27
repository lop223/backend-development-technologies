<!DOCTYPE html>
<html lang="uk">
<head>
    <meta charset="UTF-8" />
    <title>Акт опрацювання заявки #${report.ticketId}</title>
    <style>
        <#include "styles.css">
    </style>
</head>
<body>
<div class="doc-header">
    <table class="header-table">
        <tr>
            <td>
                <p class="brand-title">HELPDESK SYSTEM</p>
                <p class="brand-subtitle">Офіційний акт опрацювання заявки (фіксований ідемпотентний документ)</p>
            </td>
            <td class="doc-meta">
                <div class="doc-number">Акт № ${report.documentNumber}</div>
                <div>Дата випуску: ${report.generatedAtFormatted}</div>
                <div>Часова зона: ${report.timeZoneLabel}</div>
            </td>
        </tr>
    </table>
</div>

<div class="description-box">
    <strong>Унікальний ідентифікатор генерації (Generation ID):</strong>
    <span class="uuid-badge">${report.generationId}</span>
</div>

<div class="section-title">Параметри опрацювання заявки</div>
<table class="info-grid">
    <tr>
        <td class="info-label">Заявка</td>
        <td class="info-value">#${report.ticketId} — ${report.title}</td>
        <td class="info-label">Категорія</td>
        <td class="info-value">${report.categoryName}</td>
    </tr>
    <tr>
        <td class="info-label">Статус заявки</td>
        <td class="info-value">${report.statusLabel}</td>
        <td class="info-label">Пріоритет</td>
        <td class="info-value">${report.priorityLabel}</td>
    </tr>
    <tr>
        <td class="info-label">Ініціатор</td>
        <td class="info-value">${report.createdByUsername}</td>
        <td class="info-label">Відповідальний</td>
        <td class="info-value">${report.assignedToUsername}</td>
    </tr>
    <tr>
        <td class="info-label">Створено</td>
        <td class="info-value">${report.createdAtFormatted}</td>
        <td class="info-label">Останнє оновлення</td>
        <td class="info-value">${report.updatedAtFormatted}</td>
    </tr>
    <tr>
        <td class="info-label">Дедлайн SLA</td>
        <td class="info-value">${report.slaDeadlineFormatted}</td>
        <td class="info-label">Дотримання SLA</td>
        <td class="info-value"><strong>${report.slaComplianceLabel}</strong></td>
    </tr>
</table>

<div class="section-title">Фінансовий підсумок акту</div>
<table class="data-table">
    <thead>
    <tr>
        <th style="width: 7%;" class="text-center">№</th>
        <th style="width: 35%;">Позиція</th>
        <th style="width: 28%;">Коментар</th>
        <th style="width: 10%;" class="text-right">К-сть</th>
        <th style="width: 10%;" class="text-right">Тариф</th>
        <th style="width: 10%;" class="text-right">Сума</th>
    </tr>
    </thead>
    <tbody>
    <#list report.items as item>
        <tr>
            <td class="text-center">${item.lineNumber}</td>
            <td>${item.serviceName}</td>
            <td>${item.details}</td>
            <td class="text-right">${item.quantityFormatted}</td>
            <td class="text-right">${item.unitPriceFormatted}</td>
            <td class="text-right">${item.lineTotalFormatted}</td>
        </tr>
    </#list>
    </tbody>
</table>

<div class="summary-wrapper">
    <table class="summary-table">
        <tr>
            <td class="summary-label">Сума без знижки</td>
            <td class="text-right">${report.subtotalFormatted}</td>
        </tr>
        <tr>
            <td class="summary-label">Знижка (${report.discountPercentFormatted})</td>
            <td class="text-right">-${report.discountAmountFormatted}</td>
        </tr>
        <tr>
            <td class="summary-label">Підстава знижки</td>
            <td class="text-right">${report.discountReason}</td>
        </tr>
        <tr class="summary-total">
            <td>Затверджена сума акту</td>
            <td class="text-right">${report.totalAmountFormatted}</td>
        </tr>
    </table>
</div>

<div class="footer-note">
    Цей акт збережено на сервері для забезпечення ідемпотентності. При повторному запиті повертається саме цей примірник (Generation ID: ${report.generationId}).
</div>
</body>
</html>