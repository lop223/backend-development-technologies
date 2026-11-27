<!DOCTYPE html>
<html lang="uk">
<head>
    <meta charset="UTF-8" />
    <title>Підтвердження заявки #${report.ticketId}</title>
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
                <p class="brand-subtitle">Квитанція-підтвердження реєстрації та розрахунку сервісної заявки</p>
            </td>
            <td class="doc-meta">
                <div class="doc-number">Документ № ${report.documentNumber}</div>
                <div>Сформовано: ${report.generatedAtFormatted}</div>
                <div>Часова зона: ${report.timeZoneLabel}</div>
            </td>
        </tr>
    </table>
</div>

<div class="section-title">Відомості про заявку</div>
<table class="info-grid">
    <tr>
        <td class="info-label">Номер заявки</td>
        <td class="info-value">#${report.ticketId}</td>
        <td class="info-label">Категорія</td>
        <td class="info-value">${report.categoryName}</td>
    </tr>
    <tr>
        <td class="info-label">Тема</td>
        <td class="info-value">${report.title}</td>
        <td class="info-label">Пріоритет</td>
        <td class="info-value">${report.priorityLabel}</td>
    </tr>
    <tr>
        <td class="info-label">Статус</td>
        <td class="info-value">${report.statusLabel}</td>
        <td class="info-label">Виконавець</td>
        <td class="info-value">${report.assignedToUsername}</td>
    </tr>
    <tr>
        <td class="info-label">Заявник</td>
        <td class="info-value">${report.createdByUsername}</td>
        <td class="info-label">Дата створення</td>
        <td class="info-value">${report.createdAtFormatted}</td>
    </tr>
    <tr>
        <td class="info-label">Дедлайн SLA</td>
        <td class="info-value" colspan="3">${report.slaDeadlineFormatted} (${report.timeZoneLabel})</td>
    </tr>
</table>

<div class="description-box">
    <strong>Опис проблеми:</strong> ${report.description}
</div>

<div class="section-title">Специфікація сервісних робіт</div>
<table class="data-table">
    <thead>
    <tr>
        <th style="width: 6%;" class="text-center">№</th>
        <th style="width: 34%;">Найменування послуги</th>
        <th style="width: 28%;">Деталізація</th>
        <th style="width: 10%;" class="text-right">К-сть</th>
        <th style="width: 11%;" class="text-right">Тариф</th>
        <th style="width: 11%;" class="text-right">Сума</th>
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
            <td class="summary-label">Проміжний підсумок</td>
            <td class="text-right">${report.subtotalFormatted}</td>
        </tr>
        <tr>
            <td class="summary-label">Знижка (${report.discountPercentFormatted})</td>
            <td class="text-right">-${report.discountAmountFormatted}</td>
        </tr>
        <tr>
            <td class="summary-label">Умова знижки</td>
            <td class="text-right">${report.discountReason}</td>
        </tr>
        <tr class="summary-total">
            <td>Підсумок до сплати</td>
            <td class="text-right">${report.totalAmountFormatted}</td>
        </tr>
    </table>
</div>

<div class="footer-note">
    Документ сформовано автоматично системою Helpdesk System. Усі дати наведено у часовій зоні ${report.timeZoneLabel}.
</div>
</body>
</html>