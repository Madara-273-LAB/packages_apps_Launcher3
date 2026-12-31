/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.android.launcher3.settings.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import com.android.launcher3.settings.ComposePreferenceFragment
import com.android.launcher3.settings.SettingsAppDrawer
import com.android.launcher3.settings.SettingsHomescreen
import com.android.launcher3.settings.SettingsIcons
import com.android.launcher3.settings.SettingsMisc
import com.android.launcher3.settings.SettingsRecents
import com.android.launcher3.settings.preferences.CustomSeekBarPreference
import kotlin.math.abs
import kotlin.math.roundToInt

/** The pages of the settings. Each one keeps its own activity for the links from outside. */
internal enum class SettingsTab(
    val fragment: Class<out ComposePreferenceFragment>,
    val label: Int,
    val icon: ImageVector,
) {
    ICONS(
        SettingsIcons.IconsSettingsFragment::class.java,
        R.string.icons_category_title,
        Icons.Rounded.Palette,
    ),
    HOME(
        SettingsHomescreen.HomescreenSettingsFragment::class.java,
        R.string.settings_tab_home,
        Icons.Rounded.Home,
    ),
    DRAWER(
        SettingsAppDrawer.AppDrawerSettingsFragment::class.java,
        R.string.settings_tab_drawer,
        Icons.Rounded.Apps,
    ),
    RECENTS(
        SettingsRecents.RecentsSettingsFragment::class.java,
        R.string.recents_category_title,
        Icons.Rounded.ViewCarousel,
    ),
    MISC(
        SettingsMisc.MiscSettingsFragment::class.java,
        R.string.misc_category_title,
        Icons.Rounded.Tune,
    );

    companion object {
        fun of(fragment: ComposePreferenceFragment): SettingsTab? =
            entries.find { it.fragment == fragment.javaClass }
    }
}

/** The bar at the bottom. The mark in it follows the finger that moves the pages. */
@Composable
internal fun SettingsTabs(
    current: SettingsTab,
    position: () -> Float,
    onSelect: (SettingsTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val count = SettingsTab.entries.size
    Row(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(30.dp))
            .padding(5.dp)
            .drawBehind {
                val width = size.width / count
                val place =
                    if (layoutDirection == LayoutDirection.Rtl) count - 1 - position()
                    else position()
                drawRoundRect(
                    colors.primary,
                    Offset(place * width, 0f),
                    Size(width, size.height),
                    CornerRadius(25.dp.toPx()),
                )
            }
            .selectableGroup()
    ) {
        SettingsTab.entries.forEach { tab ->
            val selected = tab == current
            val content by
                animateColorAsState(
                    if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    MaterialTheme.motionScheme.fastEffectsSpec(),
                    label = "tab_content",
                )
            Column(
                Modifier.weight(1f)
                    .heightIn(min = 54.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .selectable(selected, role = Role.Tab) { if (!selected) onSelect(tab) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Icon(tab.icon, null, Modifier.size(22.dp), tint = content)
                Text(
                    stringResource(tab.label),
                    color = content,
                    style =
                        if (selected) MaterialTheme.typography.labelSmallEmphasized
                        else MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal val ControlShape = RoundedCornerShape(20.dp)
private val SliderHeight = 60.dp

/** A slider as tall as a row, for a window that is too low for the ring. */
@Composable
internal fun ThickSlider(
    pref: CustomSeekBarPreference,
    revision: Int,
    highlighted: Boolean,
    onPreview: (Int?) -> Unit,
    onChanged: (undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stored = remember(pref, revision) { pref.value }
    var value by remember(pref, stored) { mutableIntStateOf(stored) }
    val enabled = remember(pref, revision) { pref.isEnabled }
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val title = pref.title?.toString().orEmpty()
    val span = (pref.max - pref.min).coerceAtLeast(1).toFloat()
    val hasDefault = pref.hasDefaultValue()
    val changed = hasDefault && value != pref.defaultValue
    val reset = stringResource(R.string.settings_reset_value, pref.formatValue(pref.defaultValue))
    val track = if (highlighted) colors.tertiaryContainer else SettingsGlass.inner

    fun commit(new: Int) {
        val old = pref.value
        pref.commitValue(new)
        value = pref.value
        onPreview(null)
        if (pref.value != old) onChanged { pref.commitValue(old) }
    }

    Column(modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.38f)) {
        Box(contentAlignment = Alignment.CenterEnd) {
            Slider(
                value = value.coerceIn(pref.min, pref.max).toFloat(),
                onValueChange = { raw ->
                    var new =
                        (pref.min + ((raw - pref.min) / pref.interval).roundToInt() * pref.interval)
                            .coerceIn(pref.min, pref.max)
                    // The default value holds the finger a little.
                    if (hasDefault && abs(raw - pref.defaultValue) < span * 0.015f) {
                        new = pref.defaultValue
                    }
                    if (new != value) {
                        if (hasDefault && new == pref.defaultValue) {
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        value = new
                        onPreview(new)
                    }
                },
                onValueChangeFinished = { commit(value) },
                valueRange = pref.min.toFloat()..pref.max.toFloat(),
                enabled = enabled,
                modifier =
                    Modifier.fillMaxWidth().height(SliderHeight).semantics {
                        contentDescription = title
                        stateDescription = pref.formatValue(value)
                    },
                thumb = { Spacer(Modifier.size(1.dp, SliderHeight)) },
                track = {
                    Row(
                        Modifier.fillMaxWidth()
                            .height(SliderHeight)
                            .clip(ControlShape)
                            .background(track)
                            .drawBehind {
                                val rtl =
                                    layoutDirection == LayoutDirection.Rtl
                                fun x(v: Int) = size.width * (v - pref.min) / span
                                val end = x(value).coerceIn(10.dp.toPx(), size.width)
                                val line = 4.dp.toPx()
                                drawRect(
                                    colors.primaryContainer,
                                    Offset(if (rtl) size.width - end else 0f, 0f),
                                    Size(end, size.height),
                                )
                                drawRect(
                                    colors.primary,
                                    Offset(if (rtl) size.width - end else end - line, 0f),
                                    Size(line, size.height),
                                )
                                if (hasDefault) {
                                    val dot =
                                        x(pref.defaultValue)
                                            .coerceIn(12.dp.toPx(), size.width - 12.dp.toPx())
                                    drawCircle(
                                        colors.onSurface.copy(alpha = 0.7f),
                                        2.dp.toPx(),
                                        Offset(
                                            if (rtl) size.width - dot else dot,
                                            size.height - 8.dp.toPx(),
                                        ),
                                    )
                                }
                            }
                            .padding(start = 18.dp, end = if (changed) 58.dp else 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            title,
                            Modifier.weight(1f),
                            color = colors.onSurface,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            pref.formatValue(value),
                            color = colors.onSurface,
                            style =
                                MaterialTheme.typography.titleSmallEmphasized.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                        )
                    }
                },
            )
            if (changed && enabled) {
                // Up to the edge, a tap next to a smaller button would move the slider.
                Box(
                    Modifier.size(56.dp, SliderHeight).clip(ControlShape).clickable(
                        role = Role.Button
                    ) {
                        commit(pref.defaultValue)
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Restore, reset, tint = colors.primary)
                }
            }
        }
        pref.summary
            ?.toString()
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                Text(
                    it,
                    Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
    }
}
