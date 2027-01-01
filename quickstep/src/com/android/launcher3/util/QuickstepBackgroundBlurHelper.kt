/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.util

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.provider.Settings
import android.view.View
import com.android.internal.graphics.drawable.AxBlurCustomization
import com.android.internal.graphics.drawable.AxBlurRimPainter
import com.android.internal.graphics.drawable.BackgroundBlurDrawable
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.dagger.ActivityContextSingleton
import com.android.launcher3.util.WindowBlurState.WINDOW_BLUR_STATE
import com.android.launcher3.views.ActivityContext
import javax.inject.Inject
import javax.inject.Named

/**
 * Quickstep implementation of the helper class that creates and updates the blur drawable used for
 * the homescreen popup and customization bottom sheets.
 */
@ActivityContextSingleton
class QuickstepBackgroundBlurHelper
@Inject
constructor(
    private val activityContext: ActivityContext,
    @Named(WINDOW_BLUR_STATE) private val blurState: ListenableRef<Boolean>,
) : BlurBackgroundHelper() {

    private val context = activityContext.asContext()
    private val customization = AxBlurCustomization.getInstance(context)
    private val rimPainter = AxBlurRimPainter()
    private val drawerRimPainter = AxBlurRimPainter()
    private val popupBlurRadius = context.resources.getDimension(R.dimen.popup_blur_radius)

    override fun isBlurEnabled(): Boolean = blurState.value

    override fun isPopupBlurEnabled(): Boolean = isBlurEnabled()

    override fun createBottomSheetBlurBackground(background: Drawable, view: View): Drawable? {
        val dragLayer = activityContext.dragLayer
        val blurSettings = customization.state
        if (
            !isDialogBlurEnabled() ||
                !dragLayer.isHardwareAccelerated ||
                dragLayer.width == 0 ||
                dragLayer.height == 0 ||
                background !is GradientDrawable
        ) {
            return null
        }
        val viewRoot = dragLayer.viewRootImpl ?: return null
        val surface =
            background.constantState?.newDrawable()?.mutate() as? GradientDrawable ?: return null
        val radii = getBlurCornerRadii(surface, view)
        val blurRadius = resolveDialogBlurRadius(blurSettings)
        val blurDrawable =
            viewRoot.createBackgroundBlurDrawable()?.apply {
                setVisible(false, false)
                setBlurRadius(blurRadius.toInt())
                radii.applyTo(this)
            } ?: return null

        surface.setColor(blurSettings.resolveSurfaceColor(context))

        return object : LayerDrawable(arrayOf(blurDrawable, surface)) {
            private val cornerRadii = radii.toArray()

            override fun onBoundsChange(bounds: Rect) {
                super.onBoundsChange(bounds)
                background.bounds = bounds
            }

            override fun draw(canvas: Canvas) {
                if (!isVisible) {
                    return
                }
                // Software snapshots must not disable a blur region still used on screen.
                if (!canvas.isHardwareAccelerated) {
                    background.draw(canvas)
                    return
                }
                if (!isDialogBlurEnabled()) {
                    blurDrawable.setVisible(false, false)
                    background.draw(canvas)
                    return
                }
                blurDrawable.setVisible(true, false)
                blurDrawable.bounds = bounds
                blurDrawable.draw(canvas)
                surface.draw(canvas)
                if (blurSettings.rim.enabled) {
                    rimPainter.draw(
                        canvas,
                        blurSettings.rim,
                        context.resources.displayMetrics.density,
                        bounds.left.toFloat(),
                        bounds.top.toFloat(),
                        bounds.right.toFloat(),
                        bounds.bottom.toFloat(),
                        0f,
                        cornerRadii,
                        largeRimAlpha(blurSettings.rim),
                    )
                }
            }
        }
    }

    override fun applyPopupBlurBackground(view: View) {
        if (!isPopupBlurEnabled()) {
            return
        }
        val surfaceDrawable = view.background ?: return
        if (
            surfaceDrawable is LayerDrawable &&
                surfaceDrawable.numberOfLayers > 1 &&
                surfaceDrawable.getDrawable(0) is BackgroundBlurDrawable
        ) {
            return
        }

        val viewRoot = activityContext.dragLayer.viewRootImpl ?: return
        val surface = surfaceDrawable.mutate()
        val blurSettings = customization.state
        val radii = getBlurCornerRadii(surface, view)
        val blurDrawable =
            viewRoot.createBackgroundBlurDrawable()?.apply {
                setBlurRadius(resolveDialogBlurRadius(blurSettings).toInt())
                radii.applyTo(this)
                setVisible(true, false)
            } ?: return
        view.background =
            object : LayerDrawable(arrayOf(blurDrawable, surface)) {
                override fun draw(canvas: Canvas) {
                    if (canvas.isHardwareAccelerated) {
                        super.draw(canvas)
                        if (blurSettings.rim.enabled) {
                            rimPainter.draw(
                                canvas,
                                blurSettings.rim,
                                context.resources.displayMetrics.density,
                                bounds.left.toFloat(),
                                bounds.top.toFloat(),
                                bounds.right.toFloat(),
                                bounds.bottom.toFloat(),
                                0f,
                                radii.toArray(),
                                surface.alpha,
                            )
                        }
                    } else {
                        surface.draw(canvas)
                    }
                }
            }
        view.invalidate()
    }

    private data class BlurCornerRadii(
        val topLeft: Float,
        val topRight: Float,
        val bottomLeft: Float,
        val bottomRight: Float,
    ) {
        fun toArray() =
            floatArrayOf(
                topLeft,
                topLeft,
                topRight,
                topRight,
                bottomRight,
                bottomRight,
                bottomLeft,
                bottomLeft,
            )

        fun applyTo(blurDrawable: BackgroundBlurDrawable) {
            blurDrawable.setCornerRadius(topLeft, topRight, bottomLeft, bottomRight)
        }
    }

    private fun getBlurCornerRadii(drawable: Drawable, view: View): BlurCornerRadii {
        if (drawable is GradientDrawable) {
            drawable.cornerRadii?.let { radii ->
                if (radii.size >= 8) {
                    return BlurCornerRadii(
                        maxOf(radii[0], radii[1]),
                        maxOf(radii[2], radii[3]),
                        maxOf(radii[6], radii[7]),
                        maxOf(radii[4], radii[5]),
                    )
                }
            }
            val radius = drawable.cornerRadius
            if (radius > 0f) {
                return BlurCornerRadii(radius, radius, radius, radius)
            }
        }
        val fallback = Themes.getDialogCornerRadius(view.context)
        return BlurCornerRadii(fallback, fallback, fallback, fallback)
    }

    override fun getPopupBlurSurfaceColor(fallbackColor: Int): Int {
        if (!isPopupBlurEnabled() || fallbackColor == Color.TRANSPARENT) {
            return fallbackColor
        }
        return customization.state.resolveSurfaceColor(context)
    }

    override fun isDrawerGlass(): Boolean =
        isPopupBlurEnabled() && LauncherPrefs.APP_DRAWER_GLASS.get(context)

    override fun getDrawerGlassColor(): Int = customization.state.resolveSurfaceColor(context)

    override fun getDrawerBlurRadius(): Float = resolveDialogBlurRadius(customization.state)

    override fun drawDrawerRim(canvas: Canvas, bounds: RectF, radius: Float) {
        val rim = customization.state.rim
        // Around the whole screen even a faint light would be seen as a frame
        if (!rim.enabled || rim.style == AxBlurCustomization.RIM_STYLE_SOFT_GLASS) return
        canvas.save()
        canvas.translate(bounds.left, bounds.top)
        drawerRimPainter.draw(
            canvas,
            rim,
            context.resources.displayMetrics.density,
            0f,
            0f,
            bounds.width(),
            bounds.height(),
            radius,
            null,
            largeRimAlpha(rim),
        )
        canvas.restore()
    }

    override fun addGlassListener(listener: Runnable) = customization.addListener(listener)

    override fun removeGlassListener(listener: Runnable) = customization.removeListener(listener)

    private fun isDialogBlurEnabled(): Boolean =
        isBlurEnabled() &&
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.DIALOG_BLUR_ENABLED,
                0,
            ) != 0

    private fun resolveDialogBlurRadius(state: AxBlurCustomization.State): Float =
        state.resolveRadius(context, popupBlurRadius)

    /** A bright line around most of the screen distracts. The soft glass has none, it fades. */
    private fun largeRimAlpha(rim: AxBlurCustomization.Rim): Int =
        if (rim.style == AxBlurCustomization.RIM_STYLE_SOFT_GLASS) LARGE_SOFT_RIM_ALPHA
        else LARGE_RIM_ALPHA

    private companion object {
        const val LARGE_RIM_ALPHA = 64
        const val LARGE_SOFT_RIM_ALPHA = 170
    }
}
