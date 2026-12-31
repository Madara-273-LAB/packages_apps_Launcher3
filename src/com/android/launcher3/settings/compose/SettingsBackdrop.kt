/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.launcher3.settings.compose

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.TransitionDrawable
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "SettingsWallpaper"
private const val MAX_SIZE = 900
private const val BLUR_WIDTH = 90
private const val BLUR_RADIUS = 7
private const val FADE_MS = 220

/** The wallpaper in the size of a preview, and once more with nothing but its colors left. */
internal class SettingsWallpaper
private constructor(val image: ImageBitmap, val blurred: Bitmap, val brightness: Float) {

    companion object {
        private var id = -1
        @Volatile private var last: SettingsWallpaper? = null

        /** What was loaded before, so that the next page does not start with an empty picture. */
        val cached: SettingsWallpaper?
            get() = last

        suspend fun load(context: Context): SettingsWallpaper? =
            withContext(Dispatchers.IO) { read(context.applicationContext) }

        @Synchronized
        private fun read(context: Context): SettingsWallpaper? =
            runCatching {
                    val manager = WallpaperManager.getInstance(context)
                    val current = manager.getWallpaperId(WallpaperManager.FLAG_SYSTEM)
                    last?.takeIf { current == id }?.let { return@runCatching it }
                    val drawable = manager.drawable ?: return@runCatching null
                    val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 720
                    val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1280
                    val scale = minOf(1f, MAX_SIZE.toFloat() / maxOf(width, height))
                    val image =
                        drawable.toBitmap(
                            (width * scale).roundToInt().coerceAtLeast(1),
                            (height * scale).roundToInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                    // The manager keeps the full picture for as long as this process lives.
                    manager.forgetLoadedWallpaper()
                    val pixels = blur(image)
                    SettingsWallpaper(image.asImageBitmap(), pixels, brightness(pixels)).also {
                        id = current
                        last = it
                    }
                }
                .onFailure { Log.w(TAG, "The wallpaper cannot be read", it) }
                .getOrNull()

        private fun brightness(image: Bitmap): Float {
            val pixels = IntArray(image.width * image.height)
            image.getPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            val sum =
                pixels.sumOf {
                    0.3 * (it shr 16 and 0xFF) + 0.59 * (it shr 8 and 0xFF) + 0.11 * (it and 0xFF)
                }
            return (sum / pixels.size / 255).toFloat()
        }

        /** Three times an average of the neighbors looks like a real blur. */
        private fun blur(image: Bitmap): Bitmap {
            val width = BLUR_WIDTH
            val height = (image.height * width / image.width).coerceIn(1, 4 * width)
            val small = image.scale(width, height)
            var pixels = IntArray(width * height)
            small.getPixels(pixels, 0, width, 0, 0, width, height)
            repeat(3) {
                // Every pass turns the picture, so two of them are both directions.
                pixels = blurRows(pixels, width, height)
                pixels = blurRows(pixels, height, width)
            }
            return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }

        private fun blurRows(pixels: IntArray, width: Int, height: Int): IntArray {
            val result = IntArray(pixels.size)
            val count = 2 * BLUR_RADIUS + 1
            for (y in 0 until height) {
                val row = y * width
                fun at(x: Int) = pixels[row + x.coerceIn(0, width - 1)]
                var red = 0
                var green = 0
                var blue = 0
                for (x in -BLUR_RADIUS..BLUR_RADIUS) {
                    val color = at(x)
                    red += color shr 16 and 0xFF
                    green += color shr 8 and 0xFF
                    blue += color and 0xFF
                }
                for (x in 0 until width) {
                    result[x * height + y] =
                        0xFF shl 24 or
                            (red / count shl 16) or
                            (green / count shl 8) or
                            blue / count
                    val old = at(x - BLUR_RADIUS)
                    val new = at(x + BLUR_RADIUS + 1)
                    red += (new shr 16 and 0xFF) - (old shr 16 and 0xFF)
                    green += (new shr 8 and 0xFF) - (old shr 8 and 0xFF)
                    blue += (new and 0xFF) - (old and 0xFF)
                }
            }
            return result
        }
    }
}

@Composable
internal fun rememberSettingsWallpaper(): SettingsWallpaper? {
    val context = LocalContext.current
    val wallpaper by
        produceState(SettingsWallpaper.cached, context) {
            value = SettingsWallpaper.load(context) ?: value
        }
    return wallpaper
}

/** The colors of the wallpaper below everything, shaded so that the text stays easy to read. */
private class BackdropDrawable(private val image: Bitmap, private val shade: Color) : Drawable() {
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val target = RectF()

    override fun draw(canvas: Canvas) {
        val area = bounds
        val fit = maxOf(area.width() / image.width.toFloat(), area.height() / image.height.toFloat())
        val x = area.exactCenterX() - image.width * fit / 2
        val y = area.exactCenterY() - image.height * fit / 2
        target.set(x, y, x + image.width * fit, y + image.height * fit)
        val save = canvas.save()
        canvas.clipRect(area)
        canvas.drawBitmap(image, null, target, paint)
        canvas.drawColor(shade.copy(alpha = shade.alpha * paint.alpha / 255f).toArgb())
        canvas.restoreToCount(save)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun getAlpha() = paint.alpha

    override fun setColorFilter(filter: ColorFilter?) {
        paint.colorFilter = filter
    }

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

private tailrec fun Context.activity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.activity()
        else -> null
    }

/**
 * The window has the backdrop, so a page that opens or moves away never takes it along. Without a
 * wallpaper that can be read the window has the plain color, and the result is false.
 */
@Composable
internal fun SettingsBackdrop(base: Color): Boolean {
    val window = LocalContext.current.activity()?.window ?: return false
    val late = remember { SettingsWallpaper.cached == null }
    val wallpaper = rememberSettingsWallpaper()
    val dark = isSystemInDarkTheme()
    DisposableEffect(window, wallpaper, base, dark) {
        if (wallpaper == null) {
            window.setBackgroundDrawable(ColorDrawable(base.toArgb()))
        } else {
            val far = if (dark) wallpaper.brightness else 1f - wallpaper.brightness
            val shade = (1f - 0.17f / far.coerceAtLeast(0.01f)).coerceIn(0.56f, 0.86f)
            val backdrop = BackdropDrawable(wallpaper.blurred, base.copy(alpha = shade))
            if (late) {
                val change = TransitionDrawable(arrayOf(ColorDrawable(base.toArgb()), backdrop))
                window.setBackgroundDrawable(change)
                change.startTransition(FADE_MS)
            } else {
                window.setBackgroundDrawable(backdrop)
            }
        }
        onDispose {}
    }
    return wallpaper != null
}

/** How the parts of a page look on the backdrop. A card has the bright surface of the theme. */
internal object SettingsGlass {
    /** For something that lies in a card. */
    val inner: Color
        @Composable
        get() =
            if (isSystemInDarkTheme()) Color.Black.copy(alpha = 0.28f)
            else Color.White.copy(alpha = 0.5f)

    val rim: Brush
        @Composable
        get() =
            if (isSystemInDarkTheme()) {
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))
                )
            } else {
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.95f), Color.White.copy(alpha = 0.35f))
                )
            }
}

/** A piece of glass with a thin edge that catches the light from above. */
@Composable
internal fun Modifier.glass(
    shape: Shape,
    color: Color = MaterialTheme.colorScheme.surfaceBright,
): Modifier = clip(shape).background(color).glassRim(shape)

@Composable
internal fun Modifier.glassRim(shape: Shape): Modifier = border(1.dp, SettingsGlass.rim, shape)
