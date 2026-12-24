package com.applock.pixel.data

import com.applock.pixel.domain.EmojiCategory
import com.applock.pixel.domain.MemoryGameState
import kotlinx.serialization.Serializable

@Serializable
data class MemorySettings(
    val columns: Int = MemoryGameState.DEFAULT_COLUMNS,
    val rows: Int = MemoryGameState.DEFAULT_ROWS,
    val mismatchDelayMs: Long = DEFAULT_MISMATCH_DELAY_MS,
    val completionDelayMs: Long = DEFAULT_COMPLETION_DELAY_MS,
    val previewSeconds: Int = DEFAULT_PREVIEW_SECONDS,
    val enabledCategories: Set<EmojiCategory> = DEFAULT_ENABLED_CATEGORIES
) {
    fun sanitized(): MemorySettings = copy(
        columns = columns.coerceIn(MemoryGameState.MIN_COLUMNS, MemoryGameState.MAX_COLUMNS),
        rows = rows.coerceIn(MemoryGameState.MIN_ROWS, MemoryGameState.MAX_ROWS),
        mismatchDelayMs = mismatchDelayMs.coerceIn(MIN_MISMATCH_DELAY_MS, MAX_MISMATCH_DELAY_MS),
        completionDelayMs = completionDelayMs.coerceIn(MIN_COMPLETION_DELAY_MS, MAX_COMPLETION_DELAY_MS),
        previewSeconds = previewSeconds.coerceIn(MIN_PREVIEW_SECONDS, MAX_PREVIEW_SECONDS),
        enabledCategories = enabledCategories.ifEmpty { DEFAULT_ENABLED_CATEGORIES }
    )

    fun toggleCategory(category: EmojiCategory): MemorySettings {
        val current = sanitized().enabledCategories
        val updated = if (category in current) {
            if (current.size <= 1) current else current - category
        } else {
            current + category
        }
        return sanitized().copy(enabledCategories = updated)
    }

    companion object {
        const val MIN_MISMATCH_DELAY_MS = 250L
        const val MAX_MISMATCH_DELAY_MS = 3000L
        const val DEFAULT_MISMATCH_DELAY_MS = 700L

        const val MIN_COMPLETION_DELAY_MS = 100L
        const val MAX_COMPLETION_DELAY_MS = 2000L
        const val DEFAULT_COMPLETION_DELAY_MS = 350L

        const val MIN_PREVIEW_SECONDS = 0
        const val MAX_PREVIEW_SECONDS = 10
        const val DEFAULT_PREVIEW_SECONDS = 0

        val DEFAULT_ENABLED_CATEGORIES: Set<EmojiCategory> = EmojiCategory.entries.toSet()
    }
}
