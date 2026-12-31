/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.launcher3.settings.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** The brushed steel of the ring in the logo. */
private val Steel =
    arrayOf(
        0f to Color(0xFFEEF3F7),
        0.22f to Color(0xFF8E9BA6),
        0.42f to Color(0xFF5F6C77),
        0.62f to Color(0xFFC3CED7),
        0.82f to Color(0xFF66737E),
        1f to Color(0xFFEEF3F7),
    )

internal val RingSize = 256.dp
private val TrackRadius = 111.dp
private val TrackWidth = 16.dp

/** The dial starts and ends with the same distance from its lowest point. */
private const val DIAL_START = -150f
private const val DIAL_SWEEP = 300f

/** One number that the ring changes. */
internal class RingDial(
    val key: String,
    val title: String,
    val value: Int,
    val min: Int,
    val max: Int,
    val interval: Int,
    /** The value it had at first, or null. */
    val default: Int?,
    val format: (Int) -> String,
    val onChange: (Int) -> Unit,
    val onFinish: () -> Unit,
) {
    private val span = (max - min).coerceAtLeast(1).toFloat()

    fun angle(number: Int): Float = DIAL_START + (number - min) / span * DIAL_SWEEP

    fun valueAt(degrees: Float): Int {
        val raw = min + (degrees - DIAL_START) / DIAL_SWEEP * span
        // The default value holds the finger a little.
        if (default != null && abs(raw - default) < span * 0.015f) return default
        return step(raw)
    }

    fun step(raw: Float): Int =
        (min + ((raw - min) / interval).roundToInt() * interval).coerceIn(min, max)

    /** How many clicks the finger feels on the whole way. */
    fun click(number: Int): Int = ((number - min) / (span / 20).coerceAtLeast(1f)).toInt()
}

/** A direction in degrees, clockwise from the top, as a distance from the center. */
private fun direction(degrees: Float, radius: Float): Offset {
    val angle = (degrees - 90f) * PI.toFloat() / 180f
    return Offset(cos(angle) * radius, sin(angle) * radius)
}

private fun DrawScope.steel(radius: Float, width: Float) =
    rotate(-60f) {
        drawCircle(
            Brush.sweepGradient(colorStops = Steel, center = center),
            radius,
            style = Stroke(width),
        )
    }

/** Follows a finger that starts on the ring and not in the middle of it. */
private suspend fun PointerInputScope.followRing(
    onTurn: (degrees: Float) -> Unit,
    onFinish: () -> Unit,
) = awaitEachGesture {
    val down = awaitFirstDown()
    val center = Offset(size.width / 2f, size.height / 2f)
    fun turned(position: Offset): Float {
        val away = position - center
        val degrees = atan2(away.y, away.x) * 180f / PI.toFloat() + 90f
        return if (degrees > 180f) degrees - 360f else degrees
    }
    val distance = (down.position - center).let { hypot(it.x, it.y) }
    if (distance !in 82.dp.toPx()..142.dp.toPx()) return@awaitEachGesture
    down.consume()
    onTurn(turned(down.position))
    drag(down.id) {
        it.consume()
        onTurn(turned(it.position))
    }
    onFinish()
}

/**
 * The ring of the logo with a light in the color of the theme behind it. With a [dial] it is the
 * knob for a number, and what that number changes is in the middle.
 */
@Composable
internal fun SettingsRing(
    dial: RingDial?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(dial)
    val shown by
        animateFloatAsState(
            if (dial != null) 1f else 0f,
            MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "ring_dial",
        )
    val angle by
        animateFloatAsState(
            dial?.let { it.angle(it.value) } ?: DIAL_START,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "ring_angle",
        )
    val mark by
        animateFloatAsState(
            dial?.default?.let(dial::angle) ?: DIAL_START,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "ring_mark",
        )
    val track = colors.surfaceContainerLowest.copy(alpha = 0.62f)
    val glow = colors.primaryContainer
    Box(
        modifier.requiredSize(RingSize).drawBehind {
            val reach = size.minDimension * 0.68f
            drawCircle(
                Brush.radialGradient(
                    listOf(glow.copy(alpha = 0.7f), glow.copy(alpha = 0f)),
                    center,
                    reach,
                ),
                reach,
            )
            val width = 5.dp.toPx()
            steel((size.minDimension - width) / 2 - 1.dp.toPx(), width)
        },
        contentAlignment = Alignment.Center,
    ) {
        content()
        val action =
            if (dial == null) Modifier
            else
                Modifier.pointerInput(Unit) {
                        followRing(
                            onTurn = { raw ->
                                val now = current ?: return@followRing
                                val from = now.angle(now.value)
                                // Below the dial is nothing to choose, it must not jump over that.
                                val far = abs(raw) > -DIAL_START || abs(raw - from) > 200f
                                val held =
                                    if (!far) raw else if (from > 0f) -DIAL_START else DIAL_START
                                val new = now.valueAt(held)
                                if (new != now.value) {
                                    if (new == now.default) {
                                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    } else if (now.click(new) != now.click(now.value)) {
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.SegmentFrequentTick
                                        )
                                    }
                                    now.onChange(new)
                                }
                            },
                            onFinish = { current?.onFinish() },
                        )
                    }
                    .semantics {
                        contentDescription = dial.title
                        stateDescription = dial.format(dial.value)
                        progressBarRangeInfo =
                            ProgressBarRangeInfo(
                                dial.value.toFloat(),
                                dial.min.toFloat()..dial.max.toFloat(),
                            )
                        setProgress {
                            dial.onChange(dial.step(it))
                            dial.onFinish()
                            true
                        }
                    }
        Canvas(Modifier.requiredSize(RingSize).then(action)) {
            if (shown <= 0f) return@Canvas
            val width = TrackWidth.toPx()
            val radius = TrackRadius.toPx()
            val corner = Offset(center.x - radius, center.y - radius)
            val area = Size(radius * 2, radius * 2)
            val stroke = Stroke(width, cap = StrokeCap.Round)
            drawArc(
                track.copy(alpha = track.alpha * shown),
                DIAL_START - 90f,
                DIAL_SWEEP,
                false,
                corner,
                area,
                style = stroke,
            )
            val turned = angle.coerceIn(DIAL_START, -DIAL_START)
            if (turned > DIAL_START + 0.5f) {
                drawArc(
                    colors.primary.copy(alpha = shown),
                    DIAL_START - 90f,
                    turned - DIAL_START,
                    false,
                    corner,
                    area,
                    style = stroke,
                )
            }
            if (dial?.default != null) {
                drawCircle(
                    (if (turned > mark) colors.onPrimary else colors.onSurface).copy(
                        alpha = 0.75f * shown
                    ),
                    2.5.dp.toPx(),
                    center + direction(mark, radius),
                )
            }
            val handle = center + direction(turned, radius)
            drawCircle(
                Color.Black.copy(alpha = 0.22f * shown),
                15.dp.toPx(),
                handle + Offset(0f, 1.dp.toPx()),
            )
            drawCircle(Color.White.copy(alpha = shown), 14.dp.toPx(), handle)
            drawCircle(colors.primary.copy(alpha = shown), 5.dp.toPx(), handle)
        }
    }
}
