package com.applock.pixel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import kotlin.math.hypot

const val PATTERN_LOCK_TEST_TAG = "pattern_lock"

@Composable
fun PatternLockView(
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    onPatternComplete: (List<Int>) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val selectedNodes = remember { mutableStateListOf<Int>() }
    var currentDragOffset by remember { mutableStateOf<Offset?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val errorColor = MaterialTheme.colorScheme.error
    val inactiveColor = MaterialTheme.colorScheme.outlineVariant
    val activeColor = if (isError) errorColor else primaryColor

    fun getNodeCenters(size: IntSize): List<Offset> {
        if (size.width == 0 || size.height == 0) return emptyList()
        val cellW = size.width / 3f
        val cellH = size.height / 3f
        return List(9) { index ->
            val row = index / 3
            val col = index % 3
            Offset(
                x = cellW * col + cellW / 2f,
                y = cellH * row + cellH / 2f
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag(PATTERN_LOCK_TEST_TAG)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        selectedNodes.clear()
                        currentDragOffset = startOffset
                        val centers = getNodeCenters(canvasSize)
                        val hitRadius = (canvasSize.width / 3f) * 0.36f
                        centers.forEachIndexed { idx, center ->
                            if (hypot(startOffset.x - center.x, startOffset.y - center.y) <= hitRadius) {
                                selectedNodes.add(idx)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val pos = change.position
                        currentDragOffset = pos
                        val centers = getNodeCenters(canvasSize)
                        val hitRadius = (canvasSize.width / 3f) * 0.36f
                        centers.forEachIndexed { idx, center ->
                            if (idx !in selectedNodes &&
                                hypot(pos.x - center.x, pos.y - center.y) <= hitRadius
                            ) {
                                selectedNodes.add(idx)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        currentDragOffset = null
                        if (selectedNodes.isNotEmpty()) {
                            onPatternComplete(selectedNodes.toList())
                        }
                        selectedNodes.clear()
                    },
                    onDragCancel = {
                        currentDragOffset = null
                        selectedNodes.clear()
                    }
                )
            }
    ) {
        val centers = getNodeCenters(IntSize(size.width.toInt(), size.height.toInt()))
        if (centers.isEmpty()) return@Canvas

        val lineColor = activeColor.copy(alpha = 0.65f)
        val strokeWidth = size.width * 0.025f

        for (i in 0 until selectedNodes.size - 1) {
            val from = centers[selectedNodes[i]]
            val to = centers[selectedNodes[i + 1]]
            drawLine(
                color = lineColor,
                start = from,
                end = to,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }

        val lastNode = selectedNodes.lastOrNull()
        val dragPos = currentDragOffset
        if (lastNode != null && dragPos != null) {
            drawLine(
                color = lineColor.copy(alpha = 0.4f),
                start = centers[lastNode],
                end = dragPos,
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }

        val outerRadius = size.width * 0.06f
        val innerRadius = size.width * 0.024f

        centers.forEachIndexed { index, center ->
            val isSelected = index in selectedNodes
            if (isSelected) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.2f),
                    radius = outerRadius * 1.4f,
                    center = center
                )
            }
            drawCircle(
                color = if (isSelected) activeColor else inactiveColor,
                radius = if (isSelected) innerRadius * 1.3f else innerRadius,
                center = center
            )
        }
    }
}
