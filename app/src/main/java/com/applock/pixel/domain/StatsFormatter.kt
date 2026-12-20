package com.applock.pixel.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FormattedMathFact(
    val expression: String,
    val typeLabel: String,
    val type: MathProblemType?
)

object StatsFormatter {

    fun formatDuration(durationMillis: Long): String {
        val totalSeconds = (durationMillis.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        return when {
            hours > 0 -> "${hours} ч ${minutes} мин"
            minutes > 0 -> "${minutes} мин ${seconds} сек"
            else -> "${seconds} сек"
        }
    }

    fun formatDateTime(epochMillis: Long, locale: Locale = Locale("ru")): String {
        val formatter = SimpleDateFormat("d MMM, HH:mm", locale)
        return formatter.format(Date(epochMillis))
    }

    fun formatMathFact(progressKey: String): FormattedMathFact {
        val parts = progressKey.split(":", limit = 2)
        val rawType = if (parts.size == 2) parts[0] else ""
        val rawFact = if (parts.size == 2) parts[1] else progressKey

        val type = runCatching { MathProblemType.valueOf(rawType) }.getOrNull()
        val addends = rawFact.split("+")
            .mapNotNull { it.trim().toIntOrNull() }
        val sum = addends.takeIf { it.isNotEmpty() }?.sum()

        val expression = when {
            addends.isEmpty() -> rawFact.replace("+", " + ")
            type == MathProblemType.MISSING_ADDEND && sum != null ->
                "${addends.joinToString(" + ")} = $sum"
            else -> "${addends.joinToString(" + ")} = ?"
        }

        val typeLabel = when (type) {
            MathProblemType.ADDITION -> "Сложение"
            MathProblemType.DOUBLING -> "Удвоение"
            MathProblemType.MISSING_ADDEND -> "Проп. слагаемое"
            null -> "Пример"
        }

        return FormattedMathFact(
            expression = expression,
            typeLabel = typeLabel,
            type = type
        )
    }
}
