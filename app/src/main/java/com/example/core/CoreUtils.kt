package com.example.core

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

object TaskLockDateUtils {
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val arabicDateFormat = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar"))
    private val shortDateFormat = SimpleDateFormat("d MMM", Locale("ar"))
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale("ar"))

    fun todayIso(): String = isoFormat.format(Date())

    fun dayIsoOffset(daysBack: Int): String {
        val millis = System.currentTimeMillis() - (daysBack * 86_400_000L)
        return isoFormat.format(Date(millis))
    }

    fun todayArabic(): String = arabicDateFormat.format(Date())

    fun formatShortDate(millis: Long): String {
        if (millis <= 0L) return "غير محدد"
        return shortDateFormat.format(Date(millis))
    }

    fun formatClock(seconds: Long): String {
        val total = seconds.coerceAtLeast(0L)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
    }

    fun formatMinutesArabic(minutes: Int): String {
        if (minutes <= 0) return "0 د"
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "$h س $m د"
            h > 0 -> "$h ساعة"
            else -> "$m دقيقة"
        }
    }

    fun formatTime(millis: Long): String = timeFormat.format(Date(millis))

    fun arabicDayLabel(daysBack: Int): String {
        val millis = System.currentTimeMillis() - (daysBack * 86_400_000L)
        return SimpleDateFormat("EEE", Locale("ar")).format(Date(millis))
    }
}

object HashUtils {
    fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Text(text: String): String = sha256(text.toByteArray(Charsets.UTF_8))

    fun safeDocId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-\\.]"), "_").take(120).ifBlank { "item" }
    }
}
