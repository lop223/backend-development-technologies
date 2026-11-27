<!DOCTYPE html>
<html lang="uk">
<head>
    <meta charset="UTF-8" />
    <title>${report.reportTitle}</title>
    <style>
        <#include "styles.css">
    </style>
</head>
<body>
<div class="doc-header">
    <table class="header-table">
        <tr>
            <td>
                <p class="brand-title">HELPDESK SYSTEM • АДМІНІСТРАТИВНИЙ ЗВІТ</p>
                <p class="brand-subtitle">${report.reportTitle}</p>
            </td>
            <td class="doc-meta">
                <div>Сформовано: ${report.generatedAtFormatted}</div>
                <div>Часова зона: ${report.timeZoneLabel}</div>
                <div>Записів: ${report.totalCount} (ліміт PDF: ${report.maxLimit})</div>
            </td>
        </tr>
    </table>
</div>

<table class="kpi-table">
    <tr>
        <td><span class="kpi-value">${report.totalCount}</span>Усього заявок</td>
        <td><span class="kpi-value">${report.newCount}</span>Нові (NEW)</td>
        <td><span class="kpi-value">${report.inProgressCount}</span>В роботі</td>
        <td><span class="kpi-value">${report.resolvedCount}</span>Вирішені</td>
        <td><span class="kpi-value">${report.closedCount}</span>Закриті</td>
    </tr>
</table>

<div class="section-title">Реєстр заявок</div>
<table class="data-table">
    <thead>
    <tr>
        <th style="width: 5%;" class="text-center">№</th>
        <th style="width: 6%;" class="text-center">ID</th>
        <th style="width: 23%;">Тема заявки</th>
        <th style="width: 13%;">Категорія</th>
        <th style="width: 10%;">Пріоритет</th>
        <th style="width: 10%;">Статус</th>
        <th style="width: 10%;">Автор</th>
        <th style="width: 11%;">Виконавець</th>
        <th style="width: 12%;" class="text-right">Вартість</th>
    </tr>
    </thead>
    <tbody>
    <#if (report.rows?size == 0)>
        <tr>
            <td colspan="9" class="text-center">Заявки відсутні</td>
        </tr>
    <#else>
        <#list report.rows as row>
            <tr>
                <td class="text-center">${row.rowNumber}</td>
                <td class="text-center">#${row.id}</td>
                <td>${row.title}</td>
                <td>${row.categoryName}</td>
                <td>${row.priorityLabel}</td>
                <td>${row.statusLabel}</td>
                <td>${row.createdByUsername}</td>
                <td>${row.assignedToUsername}</td>
                <td class="text-right">${row.totalAmountFormatted}</td>
            </tr>
        </#list>
    </#if>
    </tbody>
</table>

<div class="summary-wrapper">
    <table class="summary-table">
        <tr class="summary-total">
            <td>Сумарна оцінка за реєстром</td>
            <td class="text-right">${report.grandTotalFormatted}</td>
        </tr>
    </table>
</div>

<div class="footer-note">
    Для вивантаження великих масивів даних без обмеження кількості рядків використовуйте потоковий CSV-експорт (/api/reports/tickets/csv).
</div>
</body>
</html>