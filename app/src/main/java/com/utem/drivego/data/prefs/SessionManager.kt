package com.utem.drivego.data.prefs

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate

/**
 * Module 1 (Member 1): SharedPreferences Manager
 * Handles user login session, "Remember Me", Dark Mode theme, and Currency preferences.
 */
class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "drivego_prefs"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_USER_ROLE = "user_role"
        private const val KEY_REMEMBER_ME = "remember_me"
        private const val KEY_SAVED_EMAIL = "saved_email"
        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_CURRENCY = "preferred_currency"
        private const val KEY_USD_RATE = "cached_usd_rate"
        private const val KEY_SGD_RATE = "cached_sgd_rate"
        private const val KEY_RATE_DATE = "cached_rate_date"
        private const val KEY_SENT_REMINDERS = "sent_reminders"
        private const val KEY_CLAIMED_PROMO = "claimed_promo_code"

        const val ROLE_USER = "USER"
        const val ROLE_ADMIN = "ADMIN"
    }

    fun saveLoginSession(
        userId: Long,
        fullName: String,
        email: String,
        role: String,
        rememberMe: Boolean
    ) {
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, true)
            putLong(KEY_USER_ID, userId)
            putString(KEY_USER_NAME, fullName)
            putString(KEY_USER_EMAIL, email)
            putString(KEY_USER_ROLE, role)
            putBoolean(KEY_REMEMBER_ME, rememberMe)
            if (rememberMe) {
                putString(KEY_SAVED_EMAIL, email)
            } else {
                remove(KEY_SAVED_EMAIL)
            }
            if (role == ROLE_ADMIN) {
                remove(KEY_CLAIMED_PROMO)
            }
            apply()
        }
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    fun getUserId(): Long = prefs.getLong(KEY_USER_ID, -1L)

    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "Guest") ?: "Guest"

    fun getUserEmail(): String = prefs.getString(KEY_USER_EMAIL, "") ?: ""

    fun getUserRole(): String = prefs.getString(KEY_USER_ROLE, ROLE_USER) ?: ROLE_USER

    fun isAdmin(): Boolean = getUserRole() == ROLE_ADMIN

    fun isRememberMe(): Boolean = prefs.getBoolean(KEY_REMEMBER_ME, false)

    fun getSavedEmail(): String = prefs.getString(KEY_SAVED_EMAIL, "") ?: ""

    fun updateUserName(newName: String) {
        prefs.edit().putString(KEY_USER_NAME, newName).apply()
    }

    fun setDarkMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply()
        applySavedTheme()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean(KEY_DARK_MODE, false)

    fun applySavedTheme() {
        val mode = if (isDarkMode()) {
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            AppCompatDelegate.MODE_NIGHT_NO
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun setPreferredCurrency(currency: String) {
        prefs.edit().putString(KEY_CURRENCY, currency).apply()
    }

    fun getPreferredCurrency(): String = prefs.getString(KEY_CURRENCY, "MYR") ?: "MYR"

    /** Admin always views accounting totals in company base currency (MYR). */
    fun getEffectiveCurrency(): String = if (isAdmin()) "MYR" else getPreferredCurrency()

    fun saveExchangeRates(usdRate: Double, sgdRate: Double, apiDate: String = "") {
        prefs.edit()
            .putFloat(KEY_USD_RATE, usdRate.toFloat())
            .putFloat(KEY_SGD_RATE, sgdRate.toFloat())
            .apply {
                if (apiDate.isNotEmpty()) {
                    putString(KEY_RATE_DATE, apiDate)
                }
            }
            .apply()
    }

    fun getUsdRate(): Double = prefs.getFloat(KEY_USD_RATE, 0.225f).toDouble()

    fun getSgdRate(): Double = prefs.getFloat(KEY_SGD_RATE, 0.302f).toDouble()

    fun getRateDate(): String = prefs.getString(KEY_RATE_DATE, "Cached") ?: "Cached"

    fun formatPrice(amountMyr: Double): String {
        return when (getEffectiveCurrency()) {
            "USD" -> String.format("$%.2f", amountMyr * getUsdRate())
            "SGD" -> String.format("S$%.2f", amountMyr * getSgdRate())
            else -> String.format("RM %.2f", amountMyr)
        }
    }

    fun formatMyrReference(amountMyr: Double): String {
        return String.format("RM %.2f", amountMyr)
    }

    fun getSentReminders(): Set<String> =
        prefs.getStringSet(KEY_SENT_REMINDERS, emptySet())?.toSet() ?: emptySet()

    fun saveSentReminders(keys: Set<String>) {
        prefs.edit().putStringSet(KEY_SENT_REMINDERS, keys).apply()
    }

    fun setClaimedPromoCode(code: String) {
        prefs.edit().putString(KEY_CLAIMED_PROMO, code.trim().uppercase()).apply()
    }

    fun getClaimedPromoCode(): String = prefs.getString(KEY_CLAIMED_PROMO, "") ?: ""

    fun clearClaimedPromoCode() {
        prefs.edit().remove(KEY_CLAIMED_PROMO).apply()
    }

    fun logout() {
        val remember = isRememberMe()
        val savedEmail = getSavedEmail()
        prefs.edit().apply {
            putBoolean(KEY_IS_LOGGED_IN, false)
            remove(KEY_USER_ID)
            remove(KEY_USER_NAME)
            remove(KEY_USER_EMAIL)
            remove(KEY_USER_ROLE)
            remove(KEY_CLAIMED_PROMO)
            if (remember) {
                putString(KEY_SAVED_EMAIL, savedEmail)
            }
            apply()
        }
    }
}
