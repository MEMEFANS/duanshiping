package com.gongmu.app.util

import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

const val DAY_MS = 86_400_000L

fun formatMoney(amount: Int): String =
    "¥" + NumberFormat.getNumberInstance(Locale.CHINA).format(amount)

fun formatCompactMoney(amount: Int): String {
    if (amount < 10_000) return formatMoney(amount)
    val wan = amount / 10_000.0
    val text = String.format(Locale.CHINA, "%.1f", wan).removeSuffix(".0")
    return "¥${text}万"
}

fun formatCount(value: Int): String =
    NumberFormat.getNumberInstance(Locale.CHINA).format(value)

fun formatFollower(value: Int): String =
    if (value >= 10_000) {
        String.format(Locale.CHINA, "%.1f 万", value / 10_000.0).replace(".0 ", " ")
    } else {
        formatCount(value)
    }

fun percentValue(raised: Int, goal: Int): Float {
    if (goal <= 0) return 0f
    return (raised.toFloat() / goal.toFloat()).coerceIn(0f, 1f)
}

fun percentLabel(raised: Int, goal: Int, decimals: Boolean = false): String {
    if (goal <= 0) return "0%"
    val percent = (raised.toDouble() / goal.toDouble()) * 100.0
    return if (decimals) {
        String.format(Locale.CHINA, "%.1f%%", percent)
    } else {
        "${percent.roundToInt()}%"
    }
}

fun daysLeft(endAt: Long, now: Long = System.currentTimeMillis()): Int {
    val remaining = endAt - now
    if (remaining <= 0) return 0
    return ceil(remaining.toDouble() / DAY_MS.toDouble()).toInt()
}

fun formatDate(epoch: Long, pattern: String = "yyyy.MM.dd"): String =
    Instant.ofEpochMilli(epoch)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern(pattern, Locale.CHINA))

fun formatMonthDay(epoch: Long): String = formatDate(epoch, "M月d日")

fun formatDateCn(epoch: Long): String = formatDate(epoch, "yyyy年M月d日")

fun formatDateTime(epoch: Long): String = formatDate(epoch, "yyyy.MM.dd HH:mm")

fun relativeDay(epoch: Long, now: Long = System.currentTimeMillis()): String {
    val zone = ZoneId.systemDefault()
    val from = Instant.ofEpochMilli(epoch).atZone(zone).toLocalDate()
    val to = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(from, to)
    return when {
        days <= 0L -> "今天"
        days == 1L -> "昨天"
        days < 30L -> "${days} 天前"
        else -> formatDateCn(epoch)
    }
}

fun deliveryText(orderText: String?): String = orderText ?: "无需回报，感谢你的支持"
