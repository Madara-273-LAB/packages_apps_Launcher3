/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.android.launcher3.settings.compose

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceGroup
import androidx.preference.TwoStatePreference
import com.android.launcher3.R
import com.android.launcher3.settings.CaddyCardSelectorPreference
import com.android.launcher3.settings.preferences.ColorPreference
import com.android.launcher3.settings.preferences.CustomSeekBarPreference

/** Settings that belong together. Only one part of a page is open. */
internal class SettingsSection(val id: String, val title: String, val settings: List<Preference>) {
    val sliders = settings.filterIsInstance<CustomSeekBarPreference>()

    /** What is inside, for a part that is closed. */
    val hint = settings.mapNotNull { it.title?.toString() }.joinToString(" · ")
}

/** A setting that needs a switch which is off has nothing to show. */
internal fun Preference.isUsable(): Boolean = isVisible && (dependency == null || isEnabled)

internal fun sections(group: PreferenceGroup): List<SettingsSection> {
    val result = mutableListOf<SettingsSection>()
    val loose = mutableListOf<Preference>()
    fun PreferenceGroup.shown() =
        (0 until preferenceCount).map(::getPreference).filter { it.isUsable() }
    group.shown().forEach { pref ->
        if (pref is PreferenceCategory) {
            val settings = pref.shown()
            if (settings.isNotEmpty()) {
                val title = pref.title?.toString().orEmpty()
                result += SettingsSection(pref.key ?: title, title, settings)
            }
        } else loose += pref
    }
    if (loose.isEmpty()) return result
    // A setting without a part of its own is at the end of the last one.
    val last = result.removeLastOrNull()
    result +=
        SettingsSection(
            last?.id ?: "all",
            last?.title.orEmpty(),
            last?.settings.orEmpty() + loose,
        )
    return result
}

private const val NARROW_TITLE = 34

internal fun Preference.isTile(): Boolean =
    this is TwoStatePreference && this !is CaddyCardSelectorPreference

/** One setting, or two switches side by side. */
internal fun lines(settings: List<Preference>): List<List<Preference>> {
    val result = mutableListOf<List<Preference>>()
    fun narrow(pref: Preference?) =
        pref != null && pref.isTile() && (pref.title?.length ?: 0) <= NARROW_TITLE
    var index = 0
    while (index < settings.size) {
        val count = if (narrow(settings[index]) && narrow(settings.getOrNull(index + 1))) 2 else 1
        result += settings.subList(index, index + count).toList()
        index += count
    }
    return result
}

internal val SectionShape = RoundedCornerShape(28.dp)
internal val SectionSpacing = 8.dp

@Composable
internal fun IconCircle(icon: ImageVector, size: Dp, container: Color, content: Color) {
    Box(Modifier.size(size).background(container, CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(size * 0.54f), tint = content)
    }
}

/** A part of the page. A tap on its header opens or closes it. */
@Composable
internal fun SectionCard(
    section: SettingsSection,
    header: Boolean,
    open: Boolean,
    onToggle: () -> Unit,
    onHeaderHeight: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by
        animateColorAsState(
            if (open) colors.primary else colors.primary.copy(alpha = 0.16f),
            effects,
            label = "section_icon_container",
        )
    val ink by
        animateColorAsState(
            if (open) colors.onPrimary else colors.primary,
            effects,
            label = "section_icon",
        )
    Column(modifier.fillMaxWidth().glass(SectionShape)) {
        if (header) {
            Row(
                Modifier.fillMaxWidth()
                    .onSizeChanged { onHeaderHeight(it.height) }
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics {
                        heading()
                        if (open) collapse { onToggle(); true } else expand { onToggle(); true }
                    }
                    .heightIn(min = 62.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IconCircle(settingsIcon(section.id), 40.dp, container, ink)
                Column(Modifier.weight(1f)) {
                    Text(
                        section.title,
                        color = colors.onSurface,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                    AnimatedVisibility(!open) {
                        Text(
                            section.hint,
                            color = colors.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val turn by
                    animateFloatAsState(
                        if (open) 180f else 0f,
                        MaterialTheme.motionScheme.defaultSpatialSpec(),
                        label = "section_arrow",
                    )
                Icon(
                    Icons.Rounded.ExpandMore,
                    null,
                    Modifier.rotate(turn),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
        AnimatedVisibility(
            open,
            enter =
                expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit =
                shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
                    .padding(top = if (header) 0.dp else 10.dp),
                verticalArrangement = Arrangement.spacedBy(SectionSpacing),
                content = content,
            )
        }
    }
}

/** A setting that comes with its switch unfolds, the ones that were here before are just there. */
@Composable
internal fun ArrivingLine(settled: Boolean, content: @Composable () -> Unit) {
    val shown = remember { MutableTransitionState(!settled).apply { targetState = true } }
    AnimatedVisibility(
        shown,
        enter =
            expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
    ) {
        content()
    }
}

@Composable
private fun rowColor(marked: Boolean): Color {
    val color by
        animateColorAsState(
            if (marked) MaterialTheme.colorScheme.tertiaryContainer else SettingsGlass.inner,
            MaterialTheme.motionScheme.fastEffectsSpec(),
            label = "row_color",
        )
    return color
}

/** The number that the ring changes, for single steps and for the way back. */
@Composable
internal fun NumberStrip(
    dial: RingDial,
    summary: String?,
    marked: Boolean,
    onCommit: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val value = dial.value
    Column(
        modifier.fillMaxWidth().clip(ControlShape).background(rowColor(marked)).padding(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StepButton(
                Icons.Rounded.Remove,
                stringResource(R.string.settings_less),
                value > dial.min,
            ) {
                onCommit((value - dial.interval).coerceAtLeast(dial.min))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    dial.title,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    dial.format(value),
                    color = colors.onSurface,
                    style =
                        MaterialTheme.typography.titleMediumEmphasized.copy(
                            fontFeatureSettings = "tnum"
                        ),
                )
            }
            val default = dial.default
            AnimatedVisibility(default != null && value != default) {
                StepButton(
                    Icons.Rounded.Restore,
                    stringResource(R.string.settings_reset_value, dial.format(default ?: value)),
                    true,
                ) {
                    default?.let(onCommit)
                }
            }
            StepButton(
                Icons.Rounded.Add,
                stringResource(R.string.settings_more),
                value < dial.max,
            ) {
                onCommit((value + dial.interval).coerceAtMost(dial.max))
            }
        }
        if (!summary.isNullOrEmpty()) {
            Text(
                summary,
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StepButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(CircleShape)
            .background(colors.primary.copy(alpha = 0.16f))
            .clickable(enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size(22.dp), tint = colors.primary)
    }
}

internal fun TwoStatePreference.currentSummary(): String =
    ((if (isChecked) summaryOn else summaryOff) ?: summary)?.toString().orEmpty()

/** A switch as a tile. A narrow one has no room for the description and shows it on a long press. */
@Composable
internal fun SwitchTile(
    pref: TwoStatePreference,
    wide: Boolean,
    marked: Boolean,
    revision: Int,
    onChanged: (undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val checked = remember(pref, revision) { pref.isChecked }
    val enabled = remember(pref, revision) { pref.isEnabled }
    val summary = pref.currentSummary()
    val colors = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by
        animateColorAsState(
            when {
                marked -> colors.tertiaryContainer
                checked -> colors.primaryContainer
                else -> SettingsGlass.inner
            },
            spec,
            label = "tile_container",
        )
    val content by
        animateColorAsState(
            when {
                marked -> colors.onTertiaryContainer
                checked -> colors.onPrimaryContainer
                else -> colors.onSurface
            },
            spec,
            label = "tile_content",
        )
    val circle by
        animateColorAsState(
            if (checked) colors.primary else colors.onSurface.copy(alpha = 0.1f),
            spec,
            label = "tile_circle",
        )
    val ink by
        animateColorAsState(
            if (checked) colors.onPrimary else colors.onSurfaceVariant,
            spec,
            label = "tile_icon",
        )
    Row(
        modifier
            .heightIn(min = 60.dp)
            .alpha(if (enabled) 1f else 0.38f)
            .clip(ControlShape)
            .background(container)
            .combinedClickable(
                enabled = enabled,
                role = Role.Switch,
                onLongClick =
                    if (wide || summary.isEmpty()) null
                    else {
                        { Toast.makeText(context, summary, Toast.LENGTH_LONG).show() }
                    },
                onClick = {
                    val old = pref.isChecked
                    pref.performClick()
                    if (pref.isChecked != old) {
                        onChanged { if (pref.isChecked != old) pref.performClick() }
                    }
                },
            )
            .semantics { toggleableState = ToggleableState(checked) }
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconCircle(settingsIcon(pref.key), 34.dp, circle, ink)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                pref.title?.toString().orEmpty(),
                color = content,
                style = MaterialTheme.typography.labelLargeEmphasized,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (wide && summary.isNotEmpty()) {
                Text(
                    summary,
                    color = content.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private val visualPreferences =
    setOf(
        "pref_app_drawer_style",
        "pref_quickspace_style",
        "pref_recents_style",
        "pref_sleep_gesture_animation_style",
    )

/** The options of a setting, with the way to read and to change it. */
internal class Choice(
    val labels: List<String>,
    val selected: Int,
    /** The kind of picture for the options, or null. */
    val picture: String?,
    val select: (Int) -> Boolean,
)

@Composable
internal fun choiceOf(pref: Preference): Choice? =
    when {
        pref is CaddyCardSelectorPreference -> {
            val list = pref.sharedPreferences?.getBoolean(pref.key, true) ?: true
            Choice(
                listOf(stringResource(R.string.feed_default), stringResource(R.string.caddy_beta)),
                if (list) 0 else 1,
                "caddy",
            ) { index ->
                pref.callChangeListener(index == 0).also {
                    if (it) pref.sharedPreferences?.edit()?.putBoolean(pref.key, index == 0)?.apply()
                }
            }
        }
        pref is ListPreference && pref.entries != null && pref.entryValues != null ->
            Choice(
                pref.entries.map { it.toString() },
                pref.findIndexOfValue(pref.value),
                pref.key.takeIf { it in visualPreferences },
            ) { index ->
                val value = pref.entryValues[index].toString()
                pref.callChangeListener(value).also { if (it) pref.value = value }
            }
        else -> null
    }

/** The options unfold below their setting, one under the other. */
@Composable
internal fun ChoiceRow(
    pref: Preference,
    choice: Choice,
    expanded: Boolean,
    marked: Boolean,
    onExpand: () -> Unit,
    onChanged: (undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val enabled = pref.isEnabled
    val title =
        if (pref is CaddyCardSelectorPreference) stringResource(R.string.drawer_list_title)
        else pref.title?.toString().orEmpty()
    val state =
        stringResource(
            if (expanded) R.string.settings_options_shown else R.string.settings_options_hidden
        )
    val rotation by
        animateFloatAsState(
            if (expanded) 180f else 0f,
            MaterialTheme.motionScheme.fastSpatialSpec(),
            label = "choice_arrow",
        )
    Column(
        modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.38f)
            .clip(ControlShape)
            .background(rowColor(marked))
    ) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(
                    enabled,
                    onClickLabel = stringResource(R.string.settings_all_options),
                    role = Role.Button,
                    onClick = onExpand,
                )
                .semantics { stateDescription = state }
                .heightIn(min = 60.dp)
                .padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconCircle(
                settingsIcon(pref.key),
                34.dp,
                colors.onSurface.copy(alpha = 0.1f),
                colors.onSurfaceVariant,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    title,
                    color = colors.onSurface,
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
                choice.labels.getOrNull(choice.selected)?.let {
                    Text(
                        it,
                        color = colors.primary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Icon(
                Icons.Rounded.ExpandMore,
                null,
                Modifier.rotate(rotation),
                tint = colors.onSurfaceVariant,
            )
        }
        AnimatedVisibility(
            expanded,
            enter =
                expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()) +
                    fadeIn(MaterialTheme.motionScheme.defaultEffectsSpec()),
            exit =
                shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()) +
                    fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()),
        ) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                choice.labels.forEachIndexed { index, label ->
                    OptionRow(
                        label,
                        selected = index == choice.selected,
                        enabled = enabled,
                        picture =
                            choice.picture?.let { kind ->
                                {
                                    LayoutPreview(
                                        kind,
                                        index,
                                        Modifier.size(44.dp, 60.dp),
                                        corner = 9.dp,
                                    )
                                }
                            },
                    ) {
                        val old = choice.selected
                        if (index != old && choice.select(index)) {
                            onChanged { if (old >= 0) choice.select(old) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OptionRow(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    picture: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by
        animateColorAsState(
            if (selected) colors.primaryContainer else colors.primaryContainer.copy(alpha = 0f),
            spec,
            label = "option_container",
        )
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .selectable(selected, enabled, Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = if (picture != null) 6.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        picture?.invoke()
        Text(
            label,
            Modifier.weight(1f),
            color = if (selected) colors.onPrimaryContainer else colors.onSurface,
            style =
                if (selected) MaterialTheme.typography.bodyLargeEmphasized
                else MaterialTheme.typography.bodyLarge,
        )
        if (selected) {
            Box(
                Modifier.size(24.dp).background(colors.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = colors.onPrimary)
            }
        }
    }
}

/** A setting with a page or a window of its own. */
@Composable
internal fun EntryRow(
    pref: Preference,
    marked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .alpha(if (pref.isEnabled) 1f else 0.38f)
            .clip(ControlShape)
            .background(rowColor(marked))
            .then(
                if (pref.isSelectable)
                    Modifier.clickable(pref.isEnabled, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .heightIn(min = 60.dp)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconCircle(
            settingsIcon(pref.key),
            34.dp,
            colors.onSurface.copy(alpha = 0.1f),
            colors.onSurfaceVariant,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                pref.title?.toString().orEmpty(),
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
            pref.summary
                ?.toString()
                ?.takeIf { it.isNotEmpty() }
                ?.let {
                    Text(
                        it,
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
        }
        when {
            pref is ColorPreference ->
                Box(
                    Modifier.size(30.dp)
                        .background(Color(pref.value), CircleShape)
                        .glassRim(CircleShape)
                )
            pref.isSelectable ->
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    null,
                    tint = colors.onSurfaceVariant,
                )
        }
    }
}
