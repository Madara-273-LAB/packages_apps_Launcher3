/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.android.launcher3.settings.compose

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

@Composable
internal fun SettingsSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        shape = CircleShape,
        singleLine = true,
        placeholder = { Text(stringResource(R.string.label_search)) },
        leadingIcon = { Icon(Icons.Rounded.Search, null) },
        trailingIcon = {
            if (value.isNotEmpty())
                IconButton(shapes = IconButtonDefaults.shapes(), onClick = { onValueChange("") }) {
                    Icon(
                        Icons.Rounded.Close,
                        stringResource(R.string.widgets_full_sheet_cancel_button_description),
                    )
                }
        },
        colors =
            OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceBright,
                unfocusedContainerColor = colors.surfaceBright,
                focusedTextColor = colors.onSurface,
                unfocusedTextColor = colors.onSurface,
                focusedLeadingIconColor = colors.onSurfaceVariant,
                unfocusedLeadingIconColor = colors.onSurfaceVariant,
                focusedTrailingIconColor = colors.onSurfaceVariant,
                unfocusedTrailingIconColor = colors.onSurfaceVariant,
                focusedPlaceholderColor = colors.onSurfaceVariant,
                unfocusedPlaceholderColor = colors.onSurfaceVariant,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outlineVariant.copy(alpha = 0.7f),
            ),
    )
}

@Composable
internal fun settingsSwitchColors(): SwitchColors {
    val colors = MaterialTheme.colorScheme
    return SwitchDefaults.colors(
        checkedThumbColor = colors.primary,
        checkedTrackColor = colors.primaryContainer,
        checkedIconColor = colors.onPrimary,
        uncheckedThumbColor = colors.outline,
        uncheckedTrackColor = colors.surfaceVariant,
        uncheckedIconColor = colors.onSurfaceVariant,
    )
}

@Composable
internal fun LayoutPreview(
    kind: String,
    variant: Int,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
) {
    val ink = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.tertiaryContainer
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRoundRect(paper, cornerRadius = CornerRadius(corner.toPx()))
        val margin = w * 0.13f
        fun pill(x: Float, y: Float, width: Float, height: Float, color: Color = ink) {
            drawRoundRect(color, Offset(x, y), Size(width, height), CornerRadius(height / 2))
        }
        when (kind) {
            "pref_recents_style" -> {
                val width = w * if (variant == 2) .52f else .64f
                val shift = w * .14f
                drawRoundRect(
                    accent,
                    Offset(margin + shift, h * .14f),
                    Size(width, h * .67f),
                    CornerRadius(14.dp.toPx()),
                )
                drawRoundRect(
                    ink.copy(alpha = .75f),
                    Offset(margin, h * .2f),
                    Size(width, h * .64f),
                    CornerRadius(14.dp.toPx()),
                )
                pill(w * .38f, h * .9f, w * .24f, h * .025f)
            }
            "pref_sleep_gesture_animation_style" -> {
                val tap = Offset(w * .5f, h * .6f)
                val edge = CornerRadius(corner.toPx())
                pill(margin, h * .1f, w * .4f, h * .04f)
                repeat(3) { row ->
                    repeat(3) { col ->
                        drawCircle(
                            ink.copy(alpha = .55f),
                            w * .055f,
                            Offset(w * (.26f + col * .24f), h * (.3f + row * .17f)),
                        )
                    }
                }
                when (variant) {
                    1 -> {
                        val rx = w * .24f
                        val ry = h * .17f
                        val hole = Path()
                        repeat(40) { i ->
                            val a = i / 40f * 2f * PI.toFloat()
                            val j = 1f + .09f * sin(a * 5f) + .05f * sin(a * 11f + 1f)
                            val x = tap.x + cos(a) * rx * j
                            val y = tap.y + sin(a) * ry * j
                            if (i == 0) hole.moveTo(x, y) else hole.lineTo(x, y)
                        }
                        hole.close()
                        clipPath(hole, ClipOp.Difference) {
                            drawRoundRect(Color.Black, cornerRadius = edge)
                        }
                        drawPath(hole, ink.copy(alpha = .3f), style = Stroke(5.dp.toPx()))
                        drawPath(hole, ink, style = Stroke(1.5.dp.toPx()))
                        repeat(6) { i ->
                            val a = i * 1.1f + .4f
                            drawCircle(
                                ink.copy(alpha = .7f),
                                w * .012f,
                                Offset(tap.x + cos(a) * rx * 1.35f, tap.y + sin(a) * ry * 1.35f),
                            )
                        }
                    }
                    2 -> {
                        val radius = w * .3f
                        drawCircle(Color.Black, radius, tap)
                        drawCircle(ink.copy(alpha = .3f), radius, tap, style = Stroke(6.dp.toPx()))
                        drawCircle(ink, radius, tap, style = Stroke(2.dp.toPx()))
                    }
                    3 -> {
                        val spokes = 9
                        val rim = Array(spokes) { i ->
                            val a = (i + .35f * sin(i * 2.3f)) / spokes * 2f * PI.toFloat()
                            Offset(tap.x + cos(a) * w * .2f, tap.y + sin(a) * w * .2f)
                        }
                        repeat(spokes) { i ->
                            if (i % 3 == 0) {
                                val shard = Path()
                                shard.moveTo(tap.x, tap.y)
                                shard.lineTo(rim[i].x, rim[i].y)
                                shard.lineTo(rim[(i + 1) % spokes].x, rim[(i + 1) % spokes].y)
                                shard.close()
                                drawPath(shard, Color.Black)
                            }
                            val a = (i + .35f * sin(i * 2.3f)) / spokes * 2f * PI.toFloat()
                            drawLine(
                                ink,
                                tap,
                                Offset(tap.x + cos(a) * w * .4f, tap.y + sin(a) * w * .4f),
                                1.dp.toPx(),
                            )
                            drawLine(ink, rim[i], rim[(i + 1) % spokes], 1.dp.toPx())
                        }
                    }
                    4 -> {
                        drawRoundRect(Color.Black, cornerRadius = edge)
                        val pillSize = Size(w * .4f, h * .04f)
                        val pillCorner = CornerRadius(h * .02f)
                        listOf(3.dp.toPx() to .3f, 1.5.dp.toPx() to 1f).forEach { (width, alpha) ->
                            drawRoundRect(
                                ink.copy(alpha = alpha),
                                Offset(margin, h * .1f),
                                pillSize,
                                pillCorner,
                                style = Stroke(width),
                            )
                            repeat(3) { row ->
                                repeat(3) { col ->
                                    drawCircle(
                                        ink.copy(alpha = alpha),
                                        w * .055f,
                                        Offset(w * (.26f + col * .24f), h * (.3f + row * .17f)),
                                        style = Stroke(width),
                                    )
                                }
                            }
                        }
                    }
                    5 -> {
                        drawRoundRect(Color.Black, cornerRadius = edge)
                        val step = w * .09f
                        val reach = w * .62f
                        var row = 0
                        var y = step * .5f
                        while (y < h - step * .5f) {
                            var x = if (row % 2 == 0) step * .5f else step
                            while (x < w - step * .5f) {
                                val fade = 1f - (Offset(x, y) - tap).getDistance() / reach
                                if (fade > 0f) {
                                    drawCircle(ink, step * .45f * fade, Offset(x, y))
                                }
                                x += step
                            }
                            y += step * .87f
                            row++
                        }
                    }
                    6 -> {
                        drawRoundRect(ink.copy(alpha = .45f), cornerRadius = edge)
                        repeat(5) { ring ->
                            drawCircle(Color.White.copy(alpha = .3f), w * (.4f - ring * .07f), tap)
                        }
                    }
                    7 -> {
                        drawRoundRect(Color(0xFF3A0B52), cornerRadius = edge)
                        pill(margin, h * .1f, w * .4f, h * .04f, Color(0xFFE0263F))
                        repeat(3) { row ->
                            repeat(3) { col ->
                                val center = Offset(w * (.26f + col * .24f), h * (.3f + row * .17f))
                                drawCircle(Color(0xFFFF8A00), w * .055f, center)
                                drawCircle(Color(0xFFFFEB4D), w * .025f, center)
                            }
                        }
                    }
                    8 -> {
                        val foldX = w * .66f
                        val foldY = h * .58f
                        val peeled = Path()
                        peeled.moveTo(0f, 0f)
                        peeled.lineTo(foldX, 0f)
                        peeled.lineTo(0f, foldY)
                        peeled.close()
                        clipPath(peeled) { drawRoundRect(Color.Black, cornerRadius = edge) }
                        val k = 2f * foldX * foldY / (foldX * foldX + foldY * foldY)
                        val flap = Path()
                        flap.moveTo(foldX, 0f)
                        flap.lineTo(0f, foldY)
                        flap.lineTo(k * foldY, k * foldX)
                        flap.close()
                        drawPath(flap, Color.Black.copy(alpha = .25f), style = Stroke(4.dp.toPx()))
                        drawPath(flap, accent)
                        drawPath(flap, ink, style = Stroke(1.dp.toPx()))
                    }
                    9 -> {
                        repeat(4) { ring ->
                            drawCircle(
                                ink.copy(alpha = .55f - ring * .12f),
                                w * (.15f + ring * .08f),
                                tap,
                                style = Stroke(1.5.dp.toPx()),
                            )
                        }
                        drawCircle(Color.Black, w * .13f, tap)
                    }
                    else -> {
                        drawRoundRect(Color.Black, cornerRadius = edge)
                        repeat(3) { ring ->
                            drawCircle(
                                ink.copy(alpha = .15f + ring * .2f),
                                w * (.34f - ring * .1f),
                                tap,
                                style = Stroke(1.5.dp.toPx()),
                            )
                        }
                        drawCircle(paper, w * .07f, tap)
                        drawCircle(ink, w * .03f, tap)
                    }
                }
            }
            "pref_quickspace_style" -> {
                if (variant == 2) {
                    pill(margin, h * .18f, w * .28f, h * .22f, accent)
                    pill(margin, h * .46f, w * .28f, h * .22f)
                } else {
                    pill(margin, h * .22f, w * .5f, h * .09f)
                    pill(margin, h * .37f, w * .64f, h * .04f, ink.copy(alpha = .5f))
                    if (variant == 1) pill(margin, h * .52f, w * .4f, h * .04f, accent)
                }
            }
            else -> {
                val home = kind == "home" || kind == "pref_app_drawer_style" && variant == 4
                val sheet = kind == "pref_app_drawer_style" && variant == 0
                val folders = kind == "caddy" && variant == 1
                if (folders) {
                    drawRoundRect(
                        ink.copy(alpha = .16f),
                        Offset(margin, h * .08f),
                        Size(w - margin * 2, h * .18f),
                        CornerRadius(8.dp.toPx()),
                    )
                    repeat(4) { dot ->
                        drawCircle(ink, w * .045f, Offset(w * (.23f + dot * .18f), h * .17f))
                    }
                    pill(margin, h * .88f, w - margin * 2, h * .06f, accent)
                } else if (home) {
                    pill(margin, h * .1f, w * .4f, h * .04f)
                    pill(margin, h * .18f, w * .55f, h * .025f, accent)
                    pill(margin * .7f, h * .87f, w - margin * 1.4f, h * .08f, accent)
                } else {
                    pill(margin, h * .1f, w - margin * 2, h * .09f, accent)
                }
                if (sheet) pill(w * .4f, h * .035f, w * .2f, h * .02f, ink.copy(alpha = .4f))
                val list = kind == "pref_app_drawer_style" && variant == 2
                val columns = if (list) 1 else if (folders) 2 else 4
                val rowCount = if (folders) 2 else if (home) 3 else 4
                repeat(rowCount) { row ->
                    repeat(columns) { col ->
                        val x = margin + col * (w - margin * 2) / columns
                        val y = h * .3f + row * h * if (folders) .27f else .15f
                        if (folders) {
                            drawRoundRect(
                                ink.copy(alpha = .16f),
                                Offset(x, y),
                                Size(w * .3f, h * .23f),
                                CornerRadius(8.dp.toPx()),
                            )
                            pill(x + w * .04f, y + h * .025f, w * .16f, h * .014f)
                            repeat(3) { dot ->
                                drawCircle(
                                    ink,
                                    w * .035f,
                                    Offset(
                                        x + w * (.085f + dot % 2 * .13f),
                                        y + h * (.085f + dot / 2 * .09f),
                                    ),
                                )
                            }
                            repeat(4) { dot ->
                                drawCircle(
                                    ink,
                                    w * .012f,
                                    Offset(
                                        x + w * (.185f + dot % 2 * .055f),
                                        y + h * (.15f + dot / 2 * .045f),
                                    ),
                                )
                            }
                        } else {
                            drawCircle(
                                ink.copy(alpha = if (row == 0) 1f else .55f),
                                w * .055f,
                                Offset(x + w * .055f, y),
                            )
                            if (list) pill(x + w * .19f, y - h * .017f, w * .45f, h * .035f)
                        }
                    }
                }
                if (kind == "pref_app_drawer_style" && variant == 3) {
                    repeat(3) {
                        drawCircle(
                            ink.copy(alpha = if (it == 0) 1f else .3f),
                            w * .018f,
                            Offset(w * (.42f + it * .08f), h * .92f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun settingsEntryMotion(): Modifier {
    var entered by rememberSaveable { mutableStateOf(false) }
    val alpha = remember { Animatable(if (entered) 1f else 0f) }
    val offset = remember { Animatable(if (entered) 0f else 24f) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val density = LocalDensity.current.density
    LaunchedEffect(Unit) {
        entered = true
        launch { alpha.animateTo(1f, effects) }
        offset.animateTo(0f, spatial)
    }
    return Modifier.graphicsLayer {
        this.alpha = alpha.value
        translationY = offset.value * density
    }
}
