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
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import com.android.launcher3.dagger.ActivityContextSingleton
import javax.inject.Inject

/**
 * Helper class that creates and updates the blur drawable used for the homescreen popup and
 * customization bottom sheets.
 */
@ActivityContextSingleton
open class BlurBackgroundHelper
@Inject
constructor() {

    open fun isBlurEnabled() = false

    open fun isPopupBlurEnabled() = isBlurEnabled()

    open fun applyPopupBlurBackground(view: View) {}

    open fun getPopupBlurSurfaceColor(fallbackColor: Int) = fallbackColor

    /** Called before attaching a sheet so its backdrop does not include the sheet itself. */
    open fun createBottomSheetBlurBackground(background: Drawable, view: View): Drawable? = null

    /** Whether the app list is made of the same glass as the menus. */
    open fun isDrawerGlass() = false

    open fun getDrawerGlassColor(): Int = Color.TRANSPARENT

    open fun getDrawerBlurRadius(): Float = 0f

    /** Draws the rim of the glass, in the bounds of a sheet with round corners. */
    open fun drawDrawerRim(canvas: Canvas, bounds: RectF, radius: Float) {}

    /** Calls the listener now and whenever the glass changes. */
    open fun addGlassListener(listener: Runnable) {}

    open fun removeGlassListener(listener: Runnable) {}
}
