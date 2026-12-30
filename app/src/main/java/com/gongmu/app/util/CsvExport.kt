package com.gongmu.app.util

import com.gongmu.app.data.Project

fun csvEscape(value: String): String {
    // Spreadsheet apps execute cells that start with = + - @ (or a leading
    // tab/CR/LF). Supporter names, tier titles and order fields are server/user
    // controlled, so neutralise formula-looking cells with a leading apostrophe
    // that Excel/Sheets/LibreOffice treat as literal text.
    val firstSignificant = value.trimStart().firstOrNull()
    val formulaLike = firstSignificant != null && firstSignificant in "=+-@\t\r\n"
    val safe = if (formulaLike) "'$value" else value
    val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
}

/** Builds an Excel-friendly UTF-8 CSV from the project's public supporter records. */
fun buildSupportersCsv(project: Project): String {
    val header = listOf("序号", "支持者", "支持档位", "支持金额（元）", "支持时间", "公开状态")
    val rows = project.backers
        .sortedByDescending { it.createdAt }
        .mapIndexed { index, backer ->
            listOf(
                (index + 1).toString(),
                if (backer.anonymous) "匿名支持者" else backer.userName,
                backer.tierTitle,
                backer.amount.toString(),
                formatDateTime(backer.createdAt),
                if (backer.anonymous) "匿名" else "公开",
            ).joinToString(",") { csvEscape(it) }
        }
    return "\uFEFF" + (listOf(header.joinToString(",")) + rows).joinToString("\r\n")
}

/** Order/support-detail export: one row per public support record with an export order id. */
fun buildOrdersCsv(project: Project): String {
    val header = listOf("订单编号", "支持者", "支持档位", "支持金额（元）", "支持时间", "订单状态")
    val rows = project.backers
        .sortedByDescending { it.createdAt }
        .mapIndexed { index, backer ->
            listOf(
                "GM-${project.id}-${index + 1}",
                if (backer.anonymous) "匿名支持者" else backer.userName,
                backer.tierTitle,
                backer.amount.toString(),
                formatDateTime(backer.createdAt),
                "已支持",
            ).joinToString(",") { csvEscape(it) }
        }
    return "\uFEFF" + (listOf(header.joinToString(",")) + rows).joinToString("\r\n")
}
