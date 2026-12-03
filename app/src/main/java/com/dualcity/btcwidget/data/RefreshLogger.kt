package com.dualcity.btcwidget.data

import android.content.Context
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object RefreshLogger {

    private const val LOG_FILE_NAME = "refresh_log.txt"
    const val MAX_LINES = 1000

    private val lock = Any()
    private val timestampFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

    fun formatEntry(
        dateTime: ZonedDateTime,
        mode: String,
        cityName: String?,
        latitude: Double?,
        longitude: Double?,
        detail: String? = null
    ): String {
        val ts = dateTime.format(timestampFormatter)
        val locationPart = when {
            !cityName.isNullOrBlank() && latitude != null && longitude != null ->
                String.format(Locale.US, "%s (%.4f, %.4f)", cityName, latitude, longitude)
            !cityName.isNullOrBlank() -> cityName
            latitude != null && longitude != null ->
                String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
            else -> "Location unavailable"
        }
        return buildString {
            append(ts)
            append(" | ")
            append(mode)
            append(" | ")
            append(locationPart)
            if (!detail.isNullOrBlank()) {
                append(" | ")
                append(detail)
            }
        }
    }

    fun trimLines(lines: List<String>, maxLines: Int = MAX_LINES): List<String> {
        if (maxLines <= 0) return emptyList()
        return if (lines.size <= maxLines) lines else lines.takeLast(maxLines)
    }

    fun append(
        context: Context,
        mode: String,
        location: ResolvedLocation?,
        detail: String? = null,
        dateTime: ZonedDateTime = ZonedDateTime.now()
    ) {
        val entry = formatEntry(
            dateTime = dateTime,
            mode = mode,
            cityName = location?.cityName,
            latitude = location?.latitude,
            longitude = location?.longitude,
            detail = detail
        )
        synchronized(lock) {
            runCatching {
                val file = logFile(context)
                val existing = if (file.exists()) {
                    file.readLines().filter { it.isNotBlank() }
                } else {
                    emptyList()
                }
                val updated = trimLines(existing + entry, MAX_LINES)
                file.writeText(updated.joinToString("\n", postfix = "\n"))
            }
        }
    }

    fun readLines(context: Context): List<String> = synchronized(lock) {
        runCatching {
            val file = logFile(context)
            if (!file.exists()) return emptyList()
            file.readLines().filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    fun readFullText(context: Context): String {
        val lines = readLines(context)
        return if (lines.isEmpty()) "" else lines.joinToString("\n", postfix = "\n")
    }

    fun clear(context: Context) {
        synchronized(lock) {
            runCatching {
                val file = logFile(context)
                if (file.exists()) file.delete()
            }
        }
    }

    fun suggestedFileName(dateTime: ZonedDateTime = ZonedDateTime.now()): String {
        val stamp = dateTime.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US))
        return "dualcity_refresh_log_$stamp.txt"
    }

    private fun logFile(context: Context): File =
        File(context.applicationContext.filesDir, LOG_FILE_NAME)
}
