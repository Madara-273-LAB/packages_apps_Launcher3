/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.launcher3.settings.compose

import android.content.SharedPreferences
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.android.internal.graphics.drawable.AxBlurCustomization
import com.android.launcher3.R
import com.android.launcher3.Utilities
import com.android.launcher3.customization.IconSurface
import com.android.launcher3.util.ComponentKey
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private class PreviewApp(val icon: Painter?, val label: String)

/** The stored values, with the one under the finger on top of them. */
private class PreviewValues(
    private val prefs: SharedPreferences?,
    private val live: Map<String, Int>,
) {
    fun int(key: String, default: Int): Int =
        live[key] ?: runCatching { prefs?.getInt(key, default) }.getOrNull() ?: default

    val drawerGlass: Boolean
        get() = on("pref_app_drawer_glass", false)

    /** Whether the finger is on this number. */
    fun moves(key: String): Boolean = key in live

    fun on(key: String, default: Boolean): Boolean =
        runCatching { prefs?.getBoolean(key, default) }.getOrNull() ?: default

    fun text(key: String, default: String): String =
        runCatching { prefs?.getString(key, default) }.getOrNull() ?: default
}

/** Everything that changes how the icons look. */
private val lookKeys =
    listOf(
        "pref_home_themed_icons",
        "pref_drawer_themed_icons",
        "themed_icons",
        "themed_icon_background_color",
        "themed_icon_foreground_color",
        "themed_icon_color_preset",
        "themed_icon_scale",
        "pref_icon_pack",
        "pref_drawer_icon_pack",
    )

/** What the phone in the ring shows. */
internal enum class PreviewScene {
    HOME,
    DRAWER,
    RECENTS,
    PAGES,
    FIND,
}

/** The scene for the part of the settings that is open. */
internal fun previewScene(tab: SettingsTab?, screenKey: String, keys: Set<String>): PreviewScene =
    when {
        screenKey == "pref_universal_search" -> PreviewScene.FIND
        "pref_workspace_page_transition" in keys -> PreviewScene.PAGES
        tab == SettingsTab.DRAWER || "pref_drawer_themed_icons" in keys -> PreviewScene.DRAWER
        tab == SettingsTab.RECENTS -> PreviewScene.RECENTS
        else -> PreviewScene.HOME
    }

/** A small phone with the real home screen, it follows every change of the settings below it. */
@Composable
internal fun SettingsLivePreview(
    scene: PreviewScene,
    prefs: SharedPreferences?,
    live: Map<String, Int>,
    revision: Int,
    modifier: Modifier = Modifier,
) {
    val values = remember(prefs, revision, live.toMap()) { PreviewValues(prefs, live) }
    val desktop = rememberDesktop(revision)
    val shapes = shapeRevision()
    val look =
        remember(prefs, revision, shapes) {
            prefs?.all.orEmpty().filterKeys { it in lookKeys } to shapes
        }
    val homeIcons = rememberDesktopIcons(desktop?.apps, IconSurface.HOME, look)
    val drawerIcons = rememberDesktopIcons(desktop?.drawer, IconSurface.DRAWER, look)
    // The blur has a place of its own only while its number moves.
    val blur by
        animateDpAsState(
            when {
                scene == PreviewScene.DRAWER && values.drawerGlass -> 8.dp
                else -> ((live["pref_blur_depth"] ?: 0) / 12f).dp
            },
            label = "preview_blur",
        )
    SettingsPhone(rememberSettingsWallpaper(), modifier, blur) {
        if (desktop == null) return@SettingsPhone
        fun List<DesktopApp>.with(icons: Map<ComponentKey, Shot>) = map {
            PreviewApp(icons[it.key] ?: it.icon, it.label)
        }
        val listed = remember(desktop, drawerIcons) { desktop.drawer.with(drawerIcons) }
        Crossfade(scene, Modifier.matchParentSize(), label = "settings_preview") { shown ->
            when (shown) {
                PreviewScene.HOME ->
                    Box(Modifier.fillMaxSize()) {
                        DesktopPage(desktop, desktop.page, values, homeIcons)
                        DesktopDock(desktop, values, homeIcons)
                    }
                PreviewScene.DRAWER -> DrawerPreview(values, desktop, listed)
                PreviewScene.RECENTS ->
                    RecentsPreview(
                        values,
                        remember(desktop, homeIcons) {
                            (desktop.apps.with(homeIcons).filter { it.icon != null } + listed).take(3)
                        },
                    )
                PreviewScene.PAGES -> PagesPreview(values, desktop, homeIcons)
                PreviewScene.FIND -> FindPreview(values, desktop, listed)
            }
        }
    }
}

/** A size of the real screen on the phone in the ring. */
private fun Desktop.toDp(px: Number): Dp = PhoneScreenWidth * (px.toFloat() / width)

/** Draws [items] in the pixels of the real screen. */
@Composable
private fun DesktopItems(
    desktop: Desktop,
    items: List<DesktopItem>,
    icons: Map<ComponentKey, Shot>,
    iconScale: Float,
    /** Without names it is null. */
    textScale: Float?,
    modifier: Modifier = Modifier,
    behind: DrawScope.() -> Unit = {},
) {
    val paint = remember { TextPaint(Paint.ANTI_ALIAS_FLAG) }
    Canvas(modifier.fillMaxSize()) {
        scale(size.width / desktop.width, Offset.Zero) {
            behind()
            items.forEach { drawItem(it, icons, iconScale, textScale, paint) }
        }
    }
}

private fun DrawScope.drawItem(
    item: DesktopItem,
    icons: Map<ComponentKey, Shot>,
    iconScale: Float,
    textScale: Float?,
    paint: TextPaint,
) {
    val middle = Offset(item.width / 2, item.height / 2)
    withTransform({
        translate(item.left, item.top)
        rotate(item.rotation, middle)
        scale(item.scaleX, item.scaleY, middle)
    }) {
        val scale = if (item.icon) iconScale else 1f
        val picture = Size(item.area.width() * scale, item.area.height() * scale)
        val painter = item.app?.key?.let(icons::get) ?: item.picture
        if (painter != null) {
            translate(
                item.area.exactCenterX() - picture.width / 2,
                item.area.exactCenterY() - picture.height / 2,
            ) {
                with(painter) { draw(picture) }
            }
        }
        val label = item.app?.label
        if (textScale == null || label.isNullOrEmpty() || item.labelSize == 0f) return@withTransform
        paint.textSize = item.labelSize * textScale
        paint.color = item.labelColor.toArgb()
        val text = TextUtils.ellipsize(label, paint, item.width, TextUtils.TruncateAt.END)
        val top = item.labelTop + (picture.height - item.area.height()) / 2
        drawIntoCanvas {
            it.nativeCanvas.drawText(
                text,
                0,
                text.length,
                middle.x - paint.measureText(text, 0, text.length) / 2,
                top - paint.ascent(),
                paint,
            )
        }
    }
}

@Composable
private fun DesktopPage(
    desktop: Desktop,
    items: List<DesktopItem>,
    values: PreviewValues,
    icons: Map<ComponentKey, Shot>,
) {
    val glance = values.on("pref_quickspace", true)
    DesktopItems(
        desktop,
        remember(items, glance) { items.filter { glance || !it.glance } },
        icons,
        desktop.iconScale * values.int("pref_custom_icon_size", 100),
        if (values.on("pref_desktop_show_labels", true))
            desktop.textScale * values.int("pref_custom_font_size", 100)
        else null,
    )
    if (glance && items === desktop.page && desktop.firstPage && items.none { it.glance }) {
        Glance(values)
    }
}

/** The date, until the launcher comes back with everything that belongs there. */
@Composable
private fun Glance(values: PreviewValues) {
    val now = Date()
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEMMMd")
    Label(
        DateFormat.format(pattern, now).toString(),
        12f,
        if (values.on("pref_at_a_glance_black", false)) Color.Black else Color.White,
        Modifier.padding(start = 18.dp, top = 32.dp),
        FontWeight.Medium,
    )
}

/** The numbers of the search bar. While one of them moves the bar is drawn from them. */
private val searchKeys =
    listOf("pref_search_radius_size", "pref_hotseat_qsb_opacity", "pref_hotseat_qsb_stroke_width")

@Composable
private fun DesktopDock(
    desktop: Desktop,
    values: PreviewValues,
    icons: Map<ComponentKey, Shot>,
) {
    val context = LocalContext.current
    val count =
        values.int("pref_dock_icon_count", -1).takeIf {
            it in 2..7 && values.on("pref_dock_custom_icon_count", false)
        } ?: desktop.dockColumns
    val cell = desktop.dockWidth / count
    val items =
        remember(desktop, count) {
            if (count == desktop.dockColumns) desktop.dock
            else
                desktop.dock.take(count).mapIndexed { index, item ->
                    item.movedTo(desktop.dockLeft + cell * index + (cell - item.width) / 2)
                }
        }
    val iconScale =
        (desktop.iconScale * values.int("pref_custom_icon_size", 100))
            .coerceAtMost(cell * 0.94f / desktop.iconSize)
    val plate =
        Color(context.getColor(R.color.appseat_color))
            .copy(alpha = values.int("pref_hotseat_opacity", 40).coerceIn(0, 100) / 100f)
    val square = remember { context.resources.getDimension(R.dimen.hotseat_rounded_square_corner_radius) }
    val round by
        animateFloatAsState(
            if (values.text("pref_hotseat_shape", "capsule") == "capsule") 1f else 0f,
            label = "preview_dock",
        )
    val shown = values.on("pref_show_hotseat_bg", false) && items.isNotEmpty()
    DesktopItems(desktop, items, icons, iconScale, null) {
        if (!shown) return@DesktopItems
        // The same room around the icons as on the real one.
        val half = desktop.iconSize * iconScale / 2
        val rows = items.map { it.top + it.area.exactCenterY() }
        val columns = items.map { it.left + it.area.exactCenterX() }
        val left = columns.min() - half - 14 * desktop.density
        val top = rows.min() - half - 10 * desktop.density
        val size =
            Size(
                columns.max() + half + 14 * desktop.density - left,
                rows.max() + half + 10 * desktop.density - top,
            )
        val radius = size.minDimension / 2
        val corner = CornerRadius(lerp(minOf(square, radius), radius, round.coerceIn(0f, 1f)))
        drawRoundRect(plate, Offset(left, top), size, corner)
        drawRoundRect(
            Color.White.copy(alpha = 0.14f),
            Offset(left, top),
            size,
            corner,
            style = Stroke(desktop.density),
        )
    }
    val place = desktop.search ?: return
    if (!values.on("pref_dock_search", true)) return
    val compact = values.on("pref_compact_search_bar", false)
    val google = values.on("pref_qsb_style_google", true) && !compact
    val known =
        compact == desktop.searchCompact &&
            (desktop.searchGoogle == null || desktop.searchGoogle == google)
    // One that is not on the screen yet: the short one is in the middle.
    val width = desktop.toDp(if (known) place.width() else desktop.width * if (compact) 0.4f else 0.84f)
    val area =
        Modifier.offset(
                if (known) desktop.toDp(place.left) else (PhoneScreenWidth - width) / 2,
                desktop.toDp(place.top),
            )
            .size(width, desktop.toDp(place.height()))
    if (known && desktop.searchPicture != null && searchKeys.none(values::moves)) {
        Image(desktop.searchPicture, null, area)
        return
    }
    val radius = if (google) 100 else values.int("pref_search_radius_size", 100)
    val shape = RoundedCornerShape(desktop.toDp(place.height()) / 2 * (radius / 100f))
    val stroke = if (google) 0 else values.int("pref_hotseat_qsb_stroke_width", 0)
    SearchBar(
        area
            .clip(shape)
            .background(
                plate(if (google) 1f else values.int("pref_hotseat_qsb_opacity", 100) / 100f)
            )
            .then(
                if (stroke > 0)
                    Modifier.border(
                        desktop.toDp(stroke * desktop.density),
                        MaterialTheme.colorScheme.primary,
                        shape,
                    )
                else Modifier
            ),
        text = !compact,
    )
}

/** The phone is a picture, so its text does not follow the font size of the system. */
@Composable private fun fixed(size: Float): TextUnit = with(LocalDensity.current) { size.dp.toSp() }

@Composable
private fun Label(
    text: String,
    size: Float,
    color: Color = Color.White,
    modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal,
) {
    Text(
        text,
        modifier,
        color = color,
        fontSize = fixed(size),
        lineHeight = fixed(size * 1.2f),
        fontWeight = weight,
        letterSpacing = 0.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun AppIcon(app: PreviewApp, size: Dp, label: Float?, color: Color = Color.White) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        app.icon?.let { Image(it, null, Modifier.size(size)) } ?: Spacer(Modifier.size(size))
        if (label != null) {
            Label(app.label, label, color, Modifier.padding(start = 1.dp, top = 2.dp, end = 1.dp))
        }
    }
}

@Composable
private fun AppRow(
    apps: List<PreviewApp>,
    size: Dp,
    label: Float?,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    count: Int = apps.size,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { index ->
            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                apps.getOrNull(index)?.let { AppIcon(it, size, label, color) }
            }
        }
    }
}

/** A search bar for the places where the launcher has not made its own one yet. */
@Composable
private fun SearchBar(modifier: Modifier = Modifier, text: Boolean = true) {
    val context = LocalContext.current
    val google = remember(context) { Utilities.isGSAEnabled(context) }
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.fillMaxWidth().height(28.dp).padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (google) {
            Image(painterResource(R.drawable.ic_super_g_color), null, Modifier.size(13.dp))
            Spacer(Modifier.weight(1f))
            if (text) Image(painterResource(R.drawable.ic_mic_color), null, Modifier.size(12.dp))
            Image(painterResource(R.drawable.ic_lens_color), null, Modifier.size(12.dp))
        } else {
            Icon(Icons.Rounded.Search, null, Modifier.size(14.dp), tint = ink)
            if (text) Label(stringResource(R.string.settings_preview_dock_search), 10f, ink)
        }
    }
}

/** The bright surface of the settings may be glass, here it gets its own transparency. */
@Composable
private fun plate(alpha: Float = 1f): Color =
    MaterialTheme.colorScheme.surfaceBright.copy(alpha = alpha.coerceIn(0f, 1f))

@Composable
private fun drawerColor(values: PreviewValues, alpha: Float): Color {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    if (values.drawerGlass) {
        return Color(AxBlurCustomization.getInstance(context).state.resolveSurfaceColor(context))
    }
    val color =
        if (values.on("pref_app_drawer_custom_color_enabled", false))
            Color(
                values.int(
                    if (dark) "pref_app_drawer_custom_color_dark"
                    else "pref_app_drawer_custom_color_light",
                    if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE,
                )
            )
        else MaterialTheme.colorScheme.surfaceContainer
    return color.copy(alpha = alpha)
}

@Composable
private fun DrawerPreview(values: PreviewValues, desktop: Desktop, apps: List<PreviewApp>) {
    val colors = MaterialTheme.colorScheme
    val style = values.text("pref_app_drawer_style", "normal")
    val sheet = style == "normal"
    val top by animateDpAsState(if (sheet) 22.dp else 0.dp, label = "preview_sheet")
    val columns = desktop.drawerColumns
    val icon = desktop.toDp(desktop.drawerIconSize)
    val text = desktop.toDp(desktop.drawerTextSize).value
    val row =
        desktop.toDp(desktop.drawerCellHeight) * (values.int("pref_row_height", 100) * desktop.rowScale)
    val labels = values.on("pref_drawer_show_labels", true)
    val ink = if (values.on("pref_all_apps_dark_text", false)) Color.Black else colors.onSurface
    val folders = !values.on("pref_drawer_list", true)
    val place = values.text("pref_allapps_search_placement", "top")
    Column(
        Modifier.fillMaxSize()
            .padding(top = top)
            .clip(RoundedCornerShape(topStart = top * 0.8f, topEnd = top * 0.8f))
            .background(drawerColor(values, values.int("pref_app_drawer_opacity", 60) / 100f))
            .padding(top = if (sheet) 8.dp else 28.dp)
    ) {
        if (sheet) {
            Box(
                Modifier.align(Alignment.CenterHorizontally)
                    .size(16.dp, 2.dp)
                    .background(colors.onSurface, CircleShape)
            )
            Spacer(Modifier.height(14.dp))
        }
        if (place == "top") {
            DrawerSearchBar(desktop)
            Spacer(Modifier.height(8.dp))
        }
        Column(
            Modifier.weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 11.dp)
                .clipToBounds()
                // A row that does not fit goes on below the screen as on the real one.
                .wrapContentHeight(Alignment.Top, unbounded = true),
            verticalArrangement = Arrangement.spacedBy(if (folders) 8.dp else 0.dp),
        ) {
            when {
                folders ->
                    apps.chunked(4).take(6).chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { items ->
                                Column(
                                    Modifier.weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(plate(0.7f))
                                        .padding(vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    items.chunked(2).forEach { AppRow(it, 28.dp, null, count = 2) }
                                }
                            }
                        }
                    }
                style == "horizontal_list" ->
                    apps.take(12).forEach { app ->
                        Row(
                            Modifier.height(row * 0.62f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            app.icon?.let { Image(it, null, Modifier.size(icon * 0.8f)) }
                            if (labels) Label(app.label, text * 1.2f, ink)
                        }
                    }
                else ->
                    apps.chunked(columns).forEach { line ->
                        AppRow(
                            line,
                            icon,
                            if (labels) text else null,
                            Modifier.height(row),
                            ink,
                            columns,
                        )
                    }
            }
        }
        if (style == "vertical") {
            Row(
                Modifier.align(Alignment.CenterHorizontally).padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(3) {
                    Box(
                        Modifier.size(5.dp)
                            .background(
                                colors.onSurface.copy(alpha = if (it == 0) 0.9f else 0.35f),
                                CircleShape,
                            )
                    )
                }
            }
        }
        if (place == "bottom") {
            DrawerSearchBar(desktop)
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun DrawerSearchBar(desktop: Desktop) {
    val place = desktop.drawerSearch
    if (place != null && desktop.drawerSearchPicture != null) {
        Image(
            desktop.drawerSearchPicture,
            null,
            Modifier.offset(desktop.toDp(place.left))
                .size(desktop.toDp(place.width()), desktop.toDp(place.height())),
        )
    } else {
        SearchBar(Modifier.padding(horizontal = 18.dp).clip(CircleShape).background(plate(0.92f)))
    }
}

/** Where the three cards lie: the distance from the middle, the size and what is above. */
private class CardPlace(val x: Dp, val scale: Float, val alpha: Float = 1f)

private fun cardPlaces(style: String): List<CardPlace> =
    when (style) {
        "stock" -> listOf(CardPlace((-108).dp, 0.8f), CardPlace(108.dp, 0.8f), CardPlace(0.dp, 1f))
        "staple" -> listOf(CardPlace((-46).dp, 0.8f), CardPlace((-20).dp, 0.9f), CardPlace(16.dp, 1f))
        "ios" -> listOf(CardPlace((-70).dp, 0.88f), CardPlace((-34).dp, 0.94f), CardPlace(20.dp, 1f))
        "oxygen" -> listOf(CardPlace((-132).dp, 0.96f), CardPlace(132.dp, 0.96f), CardPlace(0.dp, 1f))
        else -> listOf(CardPlace((-138).dp, 1f), CardPlace(138.dp, 1f), CardPlace(0.dp, 1f))
    }

@Composable
private fun RecentsPreview(values: PreviewValues, apps: List<PreviewApp>) {
    val colors = MaterialTheme.colorScheme
    // The cards are smaller than on the real screen, so are their corners.
    val shape = RoundedCornerShape((values.int("pref_recents_task_corner_radius", 26) * 0.62f).dp)
    val papers = listOf(colors.secondaryContainer, colors.tertiaryContainer, plate())
    val header = values.text("pref_recents_overview_style", "new")
    Box(
        Modifier.fillMaxSize()
            .background(
                colors.surfaceContainer.copy(alpha = values.int("pref_recents_opacity", 40) / 100f)
            )
    ) {
        cardPlaces(values.text("pref_recents_style", "default")).forEachIndexed { index, place ->
            val x by animateDpAsState(place.x, label = "preview_card")
            val scale by animateFloatAsState(place.scale, label = "preview_card_size")
            Column(
                Modifier.align(Alignment.Center)
                    .offset { IntOffset(x.roundToPx(), (-16).dp.roundToPx()) }
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .width(128.dp)
                    .fillMaxHeight(0.62f),
                horizontalAlignment =
                    if (header == "legacy" || header == "new") Alignment.Start
                    else Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier.height(26.dp).padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    apps.getOrNull(index)?.let {
                        it.icon?.let { icon -> Image(icon, null, Modifier.size(18.dp)) }
                        if (!header.startsWith("icons")) Label(it.label, 9f, colors.onSurface)
                    }
                }
                Column(
                    Modifier.fillMaxSize().clip(shape).background(papers[index]).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(0.6f, 1f, 0.8f).forEach { width ->
                        Box(
                            Modifier.fillMaxWidth(width)
                                .height(7.dp)
                                .background(colors.onSurface.copy(alpha = 0.22f), CircleShape)
                        )
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(
                    "pref_recents_screenshot" to Icons.Rounded.Screenshot,
                    "pref_recents_lens" to Icons.Rounded.CenterFocusStrong,
                    "pref_recents_clear_all" to Icons.Rounded.ClearAll,
                )
                .filter { values.on(it.first, it.first != "pref_recents_lens") }
                .forEach { (_, icon) ->
                    Box(
                        Modifier.size(34.dp).background(plate(0.9f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, null, Modifier.size(18.dp), tint = colors.onSurface)
                    }
                }
        }
    }
}

/** Two pages of the home screen on their way, as the chosen effect moves them. */
@Composable
private fun PagesPreview(
    values: PreviewValues,
    desktop: Desktop,
    icons: Map<ComponentKey, Shot>,
) {
    val style = values.text("pref_workspace_page_transition", "card")
    val way = remember { Animatable(PAGE_REST) }
    var last by remember { mutableStateOf(style) }
    LaunchedEffect(style) {
        // A new effect shows itself once and stops halfway.
        if (style != last) {
            last = style
            way.snapTo(0f)
            way.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
            way.snapTo(0f)
            way.animateTo(PAGE_REST, tween(420, easing = FastOutSlowInEasing))
        }
    }
    val sheet = plate(0.28f)
    Box(Modifier.fillMaxSize().clipToBounds()) {
        listOf(1, 0).forEach { page ->
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        turnPage(style, page - way.value)
                        shape = RoundedCornerShape(18.dp)
                        clip = true
                    }
                    .background(sheet)
            ) {
                DesktopPage(
                    desktop,
                    if (page == 0) desktop.page else desktop.nextPage,
                    values,
                    icons,
                )
            }
        }
        DesktopDock(desktop, values, icons)
    }
}

private const val PAGE_REST = 0.38f

/** [at] is the distance from the middle in pages. */
private fun GraphicsLayerScope.turnPage(style: String, at: Float) {
    cameraDistance = 9f * density
    translationX = at * size.width
    when (style) {
        "card" ->
            if (at < 0f) {
                translationX = at * size.width * 0.25f
                scaleX = 1f + at * 0.25f
                scaleY = scaleX
                alpha = 1f + at * 0.7f
            }
        "roll" -> {
            transformOrigin = TransformOrigin(0.5f, 1f)
            rotationZ = at * 32f
        }
        "cube" -> {
            transformOrigin = TransformOrigin(if (at < 0f) 1f else 0f, 0.5f)
            rotationY = at * 80f
        }
        "flip" -> {
            translationX = 0f
            rotationY = at * 180f
            alpha = if (abs(at) < 0.5f) 1f else 0f
        }
        "tilt" -> {
            rotationY = at * -38f
            scaleX = 1f - abs(at) * 0.14f
            scaleY = scaleX
        }
    }
}

/** What the search can find, one line for each source that is on. */
private val findSources =
    listOf(
        "pref_search_shortcuts",
        "pref_search_conversations",
        "pref_search_contacts",
        "pref_search_qs_tiles",
        "pref_search_settings",
        "pref_search_calculator",
        "pref_search_files",
        "pref_search_photos",
        "pref_search_events",
        "pref_search_quick_actions",
        "pref_search_app_content",
        "pref_search_actions",
    )

@Composable
private fun FindPreview(values: PreviewValues, desktop: Desktop, apps: List<PreviewApp>) {
    val colors = MaterialTheme.colorScheme
    val found = findSources.filter { values.on(it, true) }.take(8)
    Column(
        Modifier.fillMaxSize()
            .background(drawerColor(values, 0.78f))
            .padding(start = 10.dp, end = 10.dp, top = 28.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        SearchBar(Modifier.clip(CircleShape).background(plate(0.92f)))
        AppRow(
            apps.take(desktop.drawerColumns),
            desktop.toDp(desktop.drawerIconSize),
            desktop.toDp(desktop.drawerTextSize).value,
            color = colors.onSurface,
            count = desktop.drawerColumns,
        )
        found.forEachIndexed { index, key ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    Modifier.size(26.dp).background(colors.primaryContainer, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        settingsIcon(key),
                        null,
                        Modifier.size(15.dp),
                        tint = colors.onPrimaryContainer,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(0.9f - index % 3 * 0.17f to 0.75f, 0.45f to 0.32f).forEach {
                        Box(
                            Modifier.fillMaxWidth(it.first)
                                .height(5.dp)
                                .background(colors.onSurface.copy(alpha = it.second), CircleShape)
                        )
                    }
                }
            }
        }
    }
}
