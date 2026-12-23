package com.utem.drivego.ui

const val PHONE_ERROR_MESSAGE = "Enter 9 or 10 digits after +60, starting with 1 (e.g. 123456789)."

fun isValidPhoneDigits(digits: String): Boolean = Regex("1[0-9]{8,9}").matches(digits)

fun toPhoneDigits(savedPhone: String): String {
    val digits = savedPhone.filter { it in '0'..'9' }
    return when {
        digits.startsWith("60") -> digits.drop(2)
        digits.startsWith("0") -> digits.drop(1)
        else -> digits
    }
}

fun toFullPhone(digits: String): String = "+60$digits"
