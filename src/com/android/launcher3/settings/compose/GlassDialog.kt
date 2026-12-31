/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.launcher3.settings.compose

import android.graphics.drawable.GradientDrawable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

private val DialogCorner = 28.dp

/**
 * An [AlertDialog] whose window has the background instead of the content. The system then draws
 * the same glass there as in every other dialog, and the plain color while the blur is off.
 */
@Composable
internal fun GlassAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    val color = AlertDialogDefaults.containerColor.toArgb()
    val corner = with(LocalDensity.current) { DialogCorner.toPx() }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        title = {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                window?.setBackgroundDrawable(
                    GradientDrawable().apply {
                        setColor(color)
                        cornerRadius = corner
                    }
                )
            }
            title()
        },
        text = text,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
    )
}
