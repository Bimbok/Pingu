package com.pingu.image.ui.viewer.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.hypot

internal enum class CropAspectPreset(
    val label: String,
    val aspectRatio: Float?,
    val isCircle: Boolean = false,
    val isRounded: Boolean = false
) {
    FREE("Free", null),
    ROUNDED("Rounded", null, isRounded = true),
    SQUARE("1:1", 1f),
    CIRCLE("Circle", 1f, isCircle = true),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_3_2("3:2", 3f / 2f),
    RATIO_2_3("2:3", 2f / 3f)
}

internal enum class CropDragHandle {
    NONE,
    MOVE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    TOP,
    RIGHT,
    BOTTOM
}

internal fun fitAspectCropBox(
    current: Rect,
    preset: CropAspectPreset,
    imageAspect: Float
): Rect {
    val targetAspect = preset.aspectRatio ?: return current
    val normRatio = targetAspect / imageAspect

    val maxW = minOf(1f, normRatio)
    val maxH = minOf(1f, 1f / normRatio)
    val w = (maxW * 0.8f).coerceIn(0.01f, maxW)
    val h = (w / normRatio).coerceIn(0.01f, maxH)

    val cx = ((current.left + current.right) / 2f).coerceIn(w / 2f, 1f - w / 2f)
    val cy = ((current.top + current.bottom) / 2f).coerceIn(h / 2f, 1f - h / 2f)

    return Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
}

internal fun detectDragHandle(
    touch: Offset,
    leftPx: Float,
    topPx: Float,
    rightPx: Float,
    bottomPx: Float,
    hitRadiusPx: Float
): CropDragHandle {
    val corners = listOf(
        CropDragHandle.TOP_LEFT to Offset(leftPx, topPx),
        CropDragHandle.TOP_RIGHT to Offset(rightPx, topPx),
        CropDragHandle.BOTTOM_LEFT to Offset(leftPx, bottomPx),
        CropDragHandle.BOTTOM_RIGHT to Offset(rightPx, bottomPx)
    )

    corners
        .map { (handle, pt) -> handle to hypot(touch.x - pt.x, touch.y - pt.y) }
        .filter { (_, dist) -> dist <= hitRadiusPx }
        .minByOrNull { (_, dist) -> dist }
        ?.let { return it.first }

    val inVerticalRange = touch.y in (topPx - hitRadiusPx)..(bottomPx + hitRadiusPx)
    val inHorizontalRange = touch.x in (leftPx - hitRadiusPx)..(rightPx + hitRadiusPx)

    val edges = buildList {
        if (inVerticalRange) {
            add(CropDragHandle.LEFT to abs(touch.x - leftPx))
            add(CropDragHandle.RIGHT to abs(touch.x - rightPx))
        }
        if (inHorizontalRange) {
            add(CropDragHandle.TOP to abs(touch.y - topPx))
            add(CropDragHandle.BOTTOM to abs(touch.y - bottomPx))
        }
    }
    edges
        .filter { (_, dist) -> dist <= hitRadiusPx }
        .minByOrNull { (_, dist) -> dist }
        ?.let { return it.first }

    if (touch.x in leftPx..rightPx && touch.y in topPx..bottomPx) {
        return CropDragHandle.MOVE
    }

    return CropDragHandle.NONE
}

internal fun updateCropRect(
    current: Rect,
    handle: CropDragHandle,
    dx: Float,
    dy: Float,
    dxPx: Float,
    dyPx: Float,
    normRatio: Float?,
    minW: Float,
    minH: Float
): Rect {
    if (handle == CropDragHandle.MOVE) {
        val w = current.width
        val h = current.height
        val newLeft = (current.left + dx).coerceIn(0f, 1f - w)
        val newTop = (current.top + dy).coerceIn(0f, 1f - h)
        return Rect(newLeft, newTop, newLeft + w, newTop + h)
    }
    if (normRatio != null) {
        return resizeWithAspectRatio(
            handle = handle,
            left = current.left,
            top = current.top,
            right = current.right,
            bottom = current.bottom,
            dx = dx,
            dy = dy,
            dxPx = dxPx,
            dyPx = dyPx,
            normRatio = normRatio,
            minW = minW,
            minH = minH
        )
    }

    var left = current.left
    var top = current.top
    var right = current.right
    var bottom = current.bottom

    if (handle == CropDragHandle.LEFT || handle == CropDragHandle.TOP_LEFT || handle == CropDragHandle.BOTTOM_LEFT) {
        left = (left + dx).coerceIn(0f, right - minW)
    }
    if (handle == CropDragHandle.RIGHT || handle == CropDragHandle.TOP_RIGHT || handle == CropDragHandle.BOTTOM_RIGHT) {
        right = (right + dx).coerceIn(left + minW, 1f)
    }
    if (handle == CropDragHandle.TOP || handle == CropDragHandle.TOP_LEFT || handle == CropDragHandle.TOP_RIGHT) {
        top = (top + dy).coerceIn(0f, bottom - minH)
    }
    if (handle == CropDragHandle.BOTTOM || handle == CropDragHandle.BOTTOM_LEFT || handle == CropDragHandle.BOTTOM_RIGHT) {
        bottom = (bottom + dy).coerceIn(top + minH, 1f)
    }
    return Rect(left, top, right, bottom)
}

private fun resizeWithAspectRatio(
    handle: CropDragHandle,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    dx: Float,
    dy: Float,
    dxPx: Float,
    dyPx: Float,
    normRatio: Float,
    minW: Float,
    minH: Float
): Rect {
    val minAllowedW = maxOf(minW, minH * normRatio)

    return when (handle) {
        CropDragHandle.LEFT, CropDragHandle.RIGHT -> {
            val isLeft = handle == CropDragHandle.LEFT
            val anchorX = if (isLeft) right else left
            val wMax = if (isLeft) anchorX else 1f - anchorX
            val cy = (top + bottom) / 2f
            val maxAllowedW = minOf(wMax, 2f * minOf(cy, 1f - cy) * normRatio)

            val rawW = if (isLeft) right - (left + dx) else (right + dx) - left
            val w = rawW.coerceIn(minAllowedW.coerceAtMost(maxAllowedW), maxAllowedW)
            val h = w / normRatio

            val newLeft = if (isLeft) anchorX - w else anchorX
            val newRight = if (isLeft) anchorX else anchorX + w
            Rect(newLeft, cy - h / 2f, newRight, cy + h / 2f)
        }
        CropDragHandle.TOP, CropDragHandle.BOTTOM -> {
            val isTop = handle == CropDragHandle.TOP
            val anchorY = if (isTop) bottom else top
            val hMax = if (isTop) anchorY else 1f - anchorY
            val cx = (left + right) / 2f
            val maxAllowedW = minOf(2f * minOf(cx, 1f - cx), hMax * normRatio)

            val rawH = if (isTop) bottom - (top + dy) else (bottom + dy) - top
            val w = (rawH * normRatio).coerceIn(minAllowedW.coerceAtMost(maxAllowedW), maxAllowedW)
            val h = w / normRatio

            val newTop = if (isTop) anchorY - h else anchorY
            val newBottom = if (isTop) anchorY else anchorY + h
            Rect(cx - w / 2f, newTop, cx + w / 2f, newBottom)
        }
        CropDragHandle.TOP_LEFT,
        CropDragHandle.TOP_RIGHT,
        CropDragHandle.BOTTOM_LEFT,
        CropDragHandle.BOTTOM_RIGHT -> {
            val isLeft = handle == CropDragHandle.TOP_LEFT || handle == CropDragHandle.BOTTOM_LEFT
            val isTop = handle == CropDragHandle.TOP_LEFT || handle == CropDragHandle.TOP_RIGHT

            val anchorX = if (isLeft) right else left
            val anchorY = if (isTop) bottom else top
            val wMax = if (isLeft) anchorX else 1f - anchorX
            val hMax = if (isTop) anchorY else 1f - anchorY
            val maxAllowedW = minOf(wMax, hMax * normRatio)

            val wFromX = if (isLeft) right - (left + dx) else (right + dx) - left
            val hFromY = if (isTop) bottom - (top + dy) else (bottom + dy) - top
            val desiredW = if (abs(dxPx) >= abs(dyPx)) wFromX else hFromY * normRatio

            val w = desiredW.coerceIn(minAllowedW.coerceAtMost(maxAllowedW), maxAllowedW)
            val h = w / normRatio

            val newLeft = if (isLeft) anchorX - w else anchorX
            val newRight = if (isLeft) anchorX else anchorX + w
            val newTop = if (isTop) anchorY - h else anchorY
            val newBottom = if (isTop) anchorY else anchorY + h
            Rect(newLeft, newTop, newRight, newBottom)
        }
        else -> Rect(left, top, right, bottom)
    }
}
