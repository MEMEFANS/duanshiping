package com.gongmu.app.data

const val DEMO_PHONE = "13800138000"
const val DEMO_SMS_CODE = "123456"

val AVATAR_COLORS = listOf(
    "#F25A36",
    "#D8A44B",
    "#2E9B8F",
    "#4A78C2",
    "#8A6FD1",
    "#6F9B6A",
)

private val PHONE_REGEX = Regex("^1[3-9]\\d{9}$")

fun normalizePhone(raw: String): String = raw.filter(Char::isDigit).take(11)

fun isValidPhone(phone: String): Boolean = PHONE_REGEX.matches(phone)

fun maskPhone(phone: String): String =
    if (phone.length == 11) "${phone.take(3)} **** ${phone.takeLast(4)}" else phone

sealed interface PhoneAuthResult {
    data class LoggedIn(val user: UserProfile) : PhoneAuthResult
    data class NeedsProfile(val phone: String) : PhoneAuthResult
}
