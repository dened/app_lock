package com.applock.pixel.ui.adaptive

import kotlin.math.min

enum class WindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

data class AdaptiveWindowLayout(
    val widthClass: WindowWidthClass,
    val useNavigationRail: Boolean,
    val useTwoPaneMath: Boolean
)

/**
 * Layout decisions are based on the current app window, not on the physical display.
 * Phone landscape has an expanded width but a compact height, so it keeps the
 * single-column math layout and only gains the navigation rail.
 */
fun adaptiveWindowLayout(widthDp: Float, heightDp: Float): AdaptiveWindowLayout {
    val widthClass = when {
        widthDp < 600f -> WindowWidthClass.COMPACT
        widthDp < 840f -> WindowWidthClass.MEDIUM
        else -> WindowWidthClass.EXPANDED
    }
    return AdaptiveWindowLayout(
        widthClass = widthClass,
        useNavigationRail = widthClass != WindowWidthClass.COMPACT,
        useTwoPaneMath = widthDp >= 840f && heightDp >= 480f
    )
}

const val PATTERN_LOCK_MAX_SIZE_DP = 300f
const val PATTERN_LOCK_MIN_SIZE_DP = 120f
const val PATTERN_LOCK_SIDE_BY_SIDE_MIN_WIDTH_DP = 600f
const val PATTERN_LOCK_SHORT_HEIGHT_DP = 520f
const val PATTERN_LOCK_SIDE_BY_SIDE_HORIZONTAL_PADDING_DP = 24f
const val PATTERN_LOCK_SIDE_BY_SIDE_VERTICAL_PADDING_DP = 16f
const val PATTERN_LOCK_SIDE_BY_SIDE_GAP_DP = 24f
const val PATTERN_LOCK_SIDE_BY_SIDE_MAX_WIDTH_FRACTION = 0.42f
const val PATTERN_LOCK_MAX_CONTENT_WIDTH_DP = 440f

data class PatternLockLayout(
    val useSideBySide: Boolean,
    val patternSizeDp: Float,
    val compact: Boolean
)

private fun estimateTextLines(
    textLength: Int,
    fontSizeSp: Float,
    fontScale: Float,
    availableWidthDp: Float
): Int {
    if (availableWidthDp <= 0f) return 1
    val estimatedWidth = textLength.coerceAtLeast(1) * fontSizeSp * fontScale * 0.6f
    val lines = kotlin.math.ceil(estimatedWidth / availableWidthDp).toInt()
    return lines.coerceIn(1, 3)
}

/**
 * Sizes the 3x3 pattern grid for the current app window so the whole grid stays
 * visible in short landscape windows:
 * - wide + short windows put the grid beside the header and biometric button;
 * - other windows keep the single-column layout, but shrink the grid to the height
 *   left after the header/button (taking fontScale into account).
 * The containing screen still scrolls as a fallback for extremely large fonts or
 * unusually small windows.
 */
fun calculatePatternLockLayout(
    widthDp: Float,
    heightDp: Float,
    fontScale: Float = 1f,
    hasBiometricButton: Boolean = true,
    hasAddToUnlockedOption: Boolean = false,
    titleTextLength: Int = 20,
    statusTextLength: Int = 24
): PatternLockLayout {
    val safeWidth = widthDp.coerceAtLeast(0f)
    val safeHeight = heightDp.coerceAtLeast(0f)
    val safeFontScale = fontScale.coerceAtLeast(0f)
    val shortWindow = safeHeight < PATTERN_LOCK_SHORT_HEIGHT_DP

    if (safeWidth >= PATTERN_LOCK_SIDE_BY_SIDE_MIN_WIDTH_DP && shortWindow) {
        val availableHeight = (
            safeHeight - PATTERN_LOCK_SIDE_BY_SIDE_VERTICAL_PADDING_DP * 2f
        ).coerceAtLeast(0f)
        val maxByWidth = safeWidth * PATTERN_LOCK_SIDE_BY_SIDE_MAX_WIDTH_FRACTION
        val size = minOf(PATTERN_LOCK_MAX_SIZE_DP, availableHeight, maxByWidth)
        return PatternLockLayout(
            useSideBySide = true,
            patternSizeDp = size.coerceAtLeast(0f),
            compact = true
        )
    }

    val compact = shortWindow
    val verticalPadding = if (compact) 12f else 20f
    val horizontalPadding = if (compact) 16f else 24f
    val iconSize = if (compact) 36f else 48f
    val topSpacer = if (compact) 6f else 12f
    val titleSpacer = if (compact) 2f else 6f
    val statusSpacer = if (compact) 10f else 24f
    val bioSpacer = if (compact) 10f else 20f
    val contentWidth = (
        minOf(safeWidth, PATTERN_LOCK_MAX_CONTENT_WIDTH_DP) - horizontalPadding * 2f
    ).coerceAtLeast(0f)
    val titleLines = estimateTextLines(titleTextLength, 24f, safeFontScale, contentWidth)
    val statusLines = estimateTextLines(statusTextLength, 14f, safeFontScale, contentWidth)
    val titleHeight = titleLines * 32f * safeFontScale
    val statusHeight = statusLines * 20f * safeFontScale
    val bioHeight = if (hasBiometricButton) {
        bioSpacer + maxOf(40f, 24f * safeFontScale + 16f)
    } else {
        0f
    }
    val addToUnlockedHeight = if (hasAddToUnlockedOption) {
        (if (compact) 8f else 12f) + maxOf(40f, 20f * safeFontScale + 16f)
    } else {
        0f
    }
    val reservedHeight = verticalPadding * 2f + iconSize + topSpacer + titleHeight +
        titleSpacer + statusHeight + statusSpacer + bioHeight + addToUnlockedHeight
    val availableWidth = (safeWidth - horizontalPadding * 2f).coerceAtLeast(0f)
    val availableHeight = (safeHeight - reservedHeight).coerceAtLeast(0f)
    val size = minOf(PATTERN_LOCK_MAX_SIZE_DP, availableWidth, availableHeight)
    return PatternLockLayout(
        useSideBySide = false,
        patternSizeDp = size.coerceAtLeast(PATTERN_LOCK_MIN_SIZE_DP),
        compact = compact
    )
}

const val MEMORY_TILE_ASPECT_RATIO = 0.85f
const val MEMORY_BOARD_SPACING_DP = 4f
const val MEMORY_BOARD_PADDING_DP = 2f

data class MemoryBoardLayout(
    val tileWidthDp: Float,
    val tileHeightDp: Float,
    val boardWidthDp: Float,
    val boardHeightDp: Float
)

/**
 * Fits the complete board into the available area without scrolling.
 * Tiles always keep [MEMORY_TILE_ASPECT_RATIO], so on wide landscape windows the
 * board is limited by height instead of stretching every tile across the screen.
 */
fun calculateMemoryBoardLayout(
    availableWidthDp: Float,
    availableHeightDp: Float,
    columns: Int,
    rows: Int,
    tileAspectRatio: Float = MEMORY_TILE_ASPECT_RATIO,
    spacingDp: Float = MEMORY_BOARD_SPACING_DP,
    paddingDp: Float = MEMORY_BOARD_PADDING_DP
): MemoryBoardLayout {
    val safeColumns = columns.coerceAtLeast(1)
    val safeRows = rows.coerceAtLeast(1)
    val safeAspectRatio = tileAspectRatio.coerceAtLeast(0.01f)
    val availableWidth = availableWidthDp.coerceAtLeast(0f)
    val availableHeight = availableHeightDp.coerceAtLeast(0f)

    val widthForTile =
        (availableWidth - paddingDp * 2f - spacingDp * (safeColumns - 1)) / safeColumns
    val heightForTile =
        (availableHeight - paddingDp * 2f - spacingDp * (safeRows - 1)) / safeRows
    val tileWidth = min(widthForTile, heightForTile * safeAspectRatio).coerceAtLeast(0f)
    val tileHeight = tileWidth / safeAspectRatio

    return MemoryBoardLayout(
        tileWidthDp = tileWidth,
        tileHeightDp = tileHeight,
        boardWidthDp = tileWidth * safeColumns + spacingDp * (safeColumns - 1) + paddingDp * 2f,
        boardHeightDp = tileHeight * safeRows + spacingDp * (safeRows - 1) + paddingDp * 2f
    )
}
