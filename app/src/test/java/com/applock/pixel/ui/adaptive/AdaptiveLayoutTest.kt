package com.applock.pixel.ui.adaptive

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun `phone portrait keeps bottom navigation and single column math`() {
        val layout = adaptiveWindowLayout(widthDp = 412f, heightDp = 915f)

        assertEquals(WindowWidthClass.COMPACT, layout.widthClass)
        assertFalse(layout.useNavigationRail)
        assertFalse(layout.useTwoPaneMath)
    }

    @Test
    fun `tablet portrait uses navigation rail but single column math`() {
        val layout = adaptiveWindowLayout(widthDp = 800f, heightDp = 1280f)

        assertEquals(WindowWidthClass.MEDIUM, layout.widthClass)
        assertTrue(layout.useNavigationRail)
        assertFalse(layout.useTwoPaneMath)
    }

    @Test
    fun `tablet landscape uses two pane math`() {
        for ((width, height) in listOf(1024f to 640f, 1280f to 800f)) {
            val layout = adaptiveWindowLayout(widthDp = width, heightDp = height)

            assertEquals(WindowWidthClass.EXPANDED, layout.widthClass)
            assertTrue(layout.useNavigationRail)
            assertTrue(layout.useTwoPaneMath)
        }
    }

    @Test
    fun `phone landscape gets a rail but stays single column because height is compact`() {
        val layout = adaptiveWindowLayout(widthDp = 915f, heightDp = 412f)

        assertTrue(layout.useNavigationRail)
        assertFalse(layout.useTwoPaneMath)
    }

    @Test
    fun `board fits every supported grid size inside phone and tablet areas`() {
        val areas = listOf(
            360f to 520f,
            412f to 700f,
            800f to 900f,
            640f to 420f,
            1024f to 499f,
            1280f to 650f
        )

        for ((availableWidth, availableHeight) in areas) {
            for (columns in 2..6) {
                for (rows in 2..8) {
                    val board = calculateMemoryBoardLayout(
                        availableWidthDp = availableWidth,
                        availableHeightDp = availableHeight,
                        columns = columns,
                        rows = rows
                    )

                    assertTrue("width overflow at ${columns}x$rows in $availableWidth x $availableHeight", board.boardWidthDp <= availableWidth + 0.01f)
                    assertTrue("height overflow at ${columns}x$rows in $availableWidth x $availableHeight", board.boardHeightDp <= availableHeight + 0.01f)
                    assertTrue("tile disappeared at ${columns}x$rows", board.tileWidthDp > 0f)
                    assertEquals(
                        "tile aspect changed at ${columns}x$rows",
                        MEMORY_TILE_ASPECT_RATIO,
                        board.tileWidthDp / board.tileHeightDp,
                        0.0001f
                    )
                }
            }
        }
    }

    @Test
    fun `landscape tablet board is height limited instead of stretched`() {
        val board = calculateMemoryBoardLayout(
            availableWidthDp = 1000f,
            availableHeightDp = 500f,
            columns = 5,
            rows = 6
        )

        assertTrue(board.boardWidthDp < 500f)
        assertTrue(board.boardHeightDp <= 500f)
        assertTrue(board.tileHeightDp > board.tileWidthDp)
    }

    @Test
    fun `short landscape phone puts full pattern grid beside the header`() {
        for (height in listOf(363f, 411f)) {
            val layout = calculatePatternLockLayout(
                widthDp = 923f,
                heightDp = height,
                fontScale = 1f,
                hasBiometricButton = true
            )

            assertTrue(layout.useSideBySide)
            assertTrue(layout.compact)
            assertEquals(PATTERN_LOCK_MAX_SIZE_DP, layout.patternSizeDp, 0.01f)
        }
    }

    @Test
    fun `side by side pattern always fits inside the padded window height`() {
        val windows = listOf(
            640f to 320f,
            640f to 360f,
            800f to 360f,
            923f to 363f,
            1024f to 411f,
            1280f to 480f
        )

        for ((width, height) in windows) {
            val layout = calculatePatternLockLayout(
                widthDp = width,
                heightDp = height,
                fontScale = 1f,
                hasBiometricButton = true
            )

            assertTrue("expected side by side at $width x $height", layout.useSideBySide)
            assertTrue("pattern disappeared at $width x $height", layout.patternSizeDp > 0f)
            assertTrue(
                "pattern taller than window at $width x $height: ${layout.patternSizeDp}",
                layout.patternSizeDp <=
                    height - PATTERN_LOCK_SIDE_BY_SIDE_VERTICAL_PADDING_DP * 2f + 0.01f
            )
            assertTrue(layout.patternSizeDp <= PATTERN_LOCK_MAX_SIZE_DP + 0.01f)
        }
    }

    @Test
    fun `phone portrait keeps the full 300dp single column pattern`() {
        for (width in listOf(360f, 412f, 480f)) {
            val layout = calculatePatternLockLayout(
                widthDp = width,
                heightDp = 915f,
                fontScale = 1f,
                hasBiometricButton = true
            )

            assertFalse(layout.useSideBySide)
            assertFalse(layout.compact)
            assertEquals(PATTERN_LOCK_MAX_SIZE_DP, layout.patternSizeDp, 0.01f)
        }
    }

    @Test
    fun `tablet portrait and tall landscape keep single column pattern`() {
        val portrait = calculatePatternLockLayout(
            widthDp = 800f,
            heightDp = 1280f,
            fontScale = 1f,
            hasBiometricButton = true
        )
        val landscape = calculatePatternLockLayout(
            widthDp = 1280f,
            heightDp = 800f,
            fontScale = 1f,
            hasBiometricButton = true
        )

        assertFalse(portrait.useSideBySide)
        assertEquals(PATTERN_LOCK_MAX_SIZE_DP, portrait.patternSizeDp, 0.01f)
        assertFalse(landscape.useSideBySide)
        assertEquals(PATTERN_LOCK_MAX_SIZE_DP, landscape.patternSizeDp, 0.01f)
    }

    @Test
    fun `large font shrinks single column pattern instead of pushing it off screen`() {
        val normal = calculatePatternLockLayout(
            widthDp = 360f,
            heightDp = 600f,
            fontScale = 1f,
            hasBiometricButton = true
        )
        val large = calculatePatternLockLayout(
            widthDp = 360f,
            heightDp = 600f,
            fontScale = 2f,
            hasBiometricButton = true
        )

        assertFalse(normal.useSideBySide)
        assertEquals(PATTERN_LOCK_MAX_SIZE_DP, normal.patternSizeDp, 0.01f)
        assertFalse(large.useSideBySide)
        assertTrue(large.patternSizeDp < normal.patternSizeDp)
        assertTrue(large.patternSizeDp >= PATTERN_LOCK_MIN_SIZE_DP)
    }

    @Test
    fun `narrow short window uses compact single column with fitted pattern`() {
        val layout = calculatePatternLockLayout(
            widthDp = 400f,
            heightDp = 400f,
            fontScale = 1f,
            hasBiometricButton = true
        )

        assertFalse(layout.useSideBySide)
        assertTrue(layout.compact)
        assertTrue(layout.patternSizeDp < PATTERN_LOCK_MAX_SIZE_DP)
        assertTrue(layout.patternSizeDp >= PATTERN_LOCK_MIN_SIZE_DP)
    }

    @Test
    fun `short landscape without biometric button keeps the full pattern`() {
        val layout = calculatePatternLockLayout(
            widthDp = 923f,
            heightDp = 363f,
            fontScale = 1f,
            hasBiometricButton = false
        )

        assertTrue(layout.useSideBySide)
        assertEquals(PATTERN_LOCK_MAX_SIZE_DP, layout.patternSizeDp, 0.01f)
    }

    @Test
    fun `large font in short landscape keeps the pattern at full height`() {
        val layout = calculatePatternLockLayout(
            widthDp = 923f,
            heightDp = 363f,
            fontScale = 2.5f,
            hasBiometricButton = true
        )

        assertTrue(layout.useSideBySide)
        assertEquals(PATTERN_LOCK_MAX_SIZE_DP, layout.patternSizeDp, 0.01f)
    }

    @Test
    fun `smallest supported grid still uses space available when not height limited`() {
        val board = calculateMemoryBoardLayout(
            availableWidthDp = 400f,
            availableHeightDp = 1000f,
            columns = 2,
            rows = 2
        )

        assertEquals(400f, board.boardWidthDp, 0.01f)
    }
}
