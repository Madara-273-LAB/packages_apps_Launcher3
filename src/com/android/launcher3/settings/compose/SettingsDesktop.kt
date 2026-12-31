/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
package com.android.launcher3.settings.compose

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Picture
import android.graphics.Rect
import android.graphics.RectF
import android.util.Log
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import com.android.launcher3.BubbleTextView
import com.android.launcher3.CellLayout
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.LauncherSettings
import com.android.launcher3.R
import com.android.launcher3.allapps.AppInfoComparator
import com.android.launcher3.allapps.BaseAllAppsAdapter
import com.android.launcher3.customization.IconSurface
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.icons.IconShape
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.qsb.QsbGoogleOuterLayout
import com.android.launcher3.qsb.QsbLayout
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widget.RoundedCornerEnforcement
import java.lang.ref.SoftReference
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val TAG = "SettingsDesktop"

/** The phone in the ring is never larger than half of the real one. */
private const val PICTURE_SCALE = 0.5f
private const val DRAWER_ROWS = 8

/** Lets the window of the settings arrive before it takes a new picture. */
private const val REFRESH_DELAY_MS = 450L

/**
 * A small picture of something that is [width] x [height] pixels large. It is recorded at once and
 * becomes a bitmap later, away from the main thread.
 */
internal class Shot(width: Int, height: Int, draw: (Canvas) -> Unit) : Painter() {
    private var picture: Picture? =
        Picture().apply {
            val canvas =
                beginRecording(
                    ceil(width * PICTURE_SCALE).toInt().coerceAtLeast(1),
                    ceil(height * PICTURE_SCALE).toInt().coerceAtLeast(1),
                )
            canvas.scale(PICTURE_SCALE, PICTURE_SCALE)
            draw(canvas)
            endRecording()
        }
    private var image: ImageBitmap? = null

    override val intrinsicSize = Size.Unspecified

    fun develop(): Shot {
        picture?.let {
            val bitmap = Bitmap.createBitmap(it)
            // It is drawn much smaller, without these its lines would flicker.
            bitmap.setHasMipMap(true)
            image = bitmap.asImageBitmap()
        }
        picture = null
        return this
    }

    override fun DrawScope.onDraw() {
        image?.let {
            drawImage(
                it,
                dstSize =
                    IntSize(
                        size.width.roundToInt().coerceAtLeast(1),
                        size.height.roundToInt().coerceAtLeast(1),
                    ),
                filterQuality = FilterQuality.Medium,
            )
        }
    }
}

/** An app of the home screen or of the drawer. */
internal class DesktopApp(val key: ComponentKey?, val label: String, val icon: Shot? = null)

/** One thing on the home screen. All numbers are pixels of the real one. */
internal class DesktopItem(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotation: Float,
    /** The icon, or a picture of the whole thing. */
    val picture: Shot?,
    /** The place of the picture in this thing. */
    val area: Rect,
    /** It is an icon or a folder, so it follows the size of the icons. */
    val icon: Boolean,
    val app: DesktopApp?,
    val labelTop: Float = 0f,
    val labelSize: Float = 0f,
    val labelColor: Color = Color.White,
    /** The clock and the date above the first page. */
    val glance: Boolean = false,
) {
    fun movedTo(left: Float) =
        DesktopItem(
            left, top, width, height, scaleX, scaleY, rotation, picture, area, icon, app,
            labelTop, labelSize, labelColor, glance,
        )
}

/** The home screen of this phone. All sizes are pixels of the real one. */
internal class Desktop(
    val width: Int,
    val height: Int,
    val density: Float,
    /** The page that was open, and the one next to it. */
    val page: List<DesktopItem>,
    val nextPage: List<DesktopItem>,
    val dock: List<DesktopItem>,
    val dockColumns: Int,
    val dockLeft: Float,
    val dockWidth: Float,
    val search: Rect?,
    val searchPicture: Shot?,
    /** The kind of search bar in the picture. The launcher has to restart for another one. */
    val searchCompact: Boolean,
    /** Null for a bar that has no choice of the style. */
    val searchGoogle: Boolean?,
    /** The page has the place for the clock and the date. */
    val firstPage: Boolean,
    val drawer: List<DesktopApp>,
    val drawerColumns: Int,
    val drawerIconSize: Int,
    val drawerTextSize: Float,
    val drawerCellHeight: Int,
    val drawerSearch: Rect?,
    val drawerSearchPicture: Shot?,
    val iconSize: Int,
    /** How large the icons and names here are for one percent of their settings. */
    val iconScale: Float,
    val textScale: Float,
    val rowScale: Float,
) {
    val apps: List<DesktopApp> =
        (dock + page + nextPage).mapNotNull { it.app }.filter { it.key != null }

    private fun develop(): Desktop {
        (page + nextPage + dock).forEach { it.picture?.develop() }
        drawer.forEach { it.icon?.develop() }
        searchPicture?.develop()
        drawerSearchPicture?.develop()
        return this
    }

    companion object {
        private var kept = SoftReference<Desktop>(null)

        /** Kept while the settings switch between their pages. */
        val last: Desktop?
            get() = kept.get()

        /** The home screen of the launcher if it is there, otherwise the one from before. */
        suspend fun load(context: Context): Desktop {
            val launcher = Launcher.ACTIVITY_TRACKER.getCreatedContext<Launcher>()
            val new =
                launcher?.let {
                    runCatching { capture(it) }
                        .onFailure { e -> Log.w(TAG, "The home screen cannot be read", e) }
                        .getOrNull()
                }
            val ready =
                withContext(Dispatchers.Default) {
                    runCatching { new?.invoke()?.develop() }
                        .onFailure { e -> Log.w(TAG, "The pictures cannot be made", e) }
                        .getOrNull()
                }
            val desktop = ready ?: last ?: sample(context)
            kept = SoftReference(desktop)
            return desktop
        }

        /** Reads the views. The rest does not need the main thread and is left for later. */
        private fun capture(launcher: Launcher): (() -> Desktop)? {
            val root = launcher.dragLayer
            val workspace = launcher.workspace
            if (root.width == 0 || root.width > root.height) return null
            fun page(index: Int): List<DesktopItem> {
                val layout = workspace.getChildAt(index) as? CellLayout ?: return emptyList()
                return items(
                    layout,
                    (workspace.left + layout.left - workspace.getScrollForPage(index)).toFloat(),
                    (workspace.top + layout.top).toFloat(),
                )
            }
            val current = workspace.nextPage
            val page = page(current)
            val hotseat = launcher.hotseat
            val dock =
                items(hotseat, hotseat.left.toFloat(), hotseat.top.toFloat()).sortedBy { it.left }
            // While the launcher waits for its next layout it has nothing to show.
            if (page.isEmpty() && dock.isEmpty()) return null
            val next = if (current + 1 < workspace.childCount) current + 1 else current - 1
            val bar =
                hotseat.qsb?.takeIf { it.visibility == View.VISIBLE && it.width > 0 && it.height > 0 }
            val search =
                bar?.let {
                    val x = hotseat.left + it.left
                    val y = hotseat.top + it.top + it.translationY.roundToInt()
                    Rect(x, y, x + it.width, y + it.height)
                }
            val profile = launcher.deviceProfile
            val columns = profile.numShownAllAppsColumns.coerceAtLeast(1)
            val listed =
                launcher.appsView.personalAppList.adapterItems
                    .filter { it.viewType == BaseAllAppsAdapter.VIEW_TYPE_ICON }
                    .mapNotNull { it.itemInfo }
            val apps = listed.ifEmpty { launcher.appsView.appsStore.apps.toList() }
            val barPicture = bar?.let { view -> Shot(view.width, view.height) { view.draw(it) } }
            val drawerBar =
                launcher.appsView.searchView?.takeIf {
                    it.visibility == View.VISIBLE && it.width > 0 && it.height > 0
                }
            val drawerBarPicture =
                drawerBar?.let { view -> Shot(view.width, view.height) { view.draw(it) } }
            // The launcher may still have the sizes from before the last change.
            val home = profile.workspaceIconProfile
            val chosen =
                InvariantDeviceProfile.INSTANCE.get(launcher)
                    .getDeviceProfile(launcher)
                    .workspaceIconProfile
            fun scale(now: Number, before: Number, percent: Int) =
                now.toFloat() / before.toFloat().coerceAtLeast(1f) / percent.coerceAtLeast(1)
            val nextPage = page(next).ifEmpty { page }
            return {
                Desktop(
                    root.width,
                    root.height,
                    launcher.resources.displayMetrics.density,
                    page,
                    nextPage,
                    dock,
                    hotseat.countX,
                    (hotseat.left + hotseat.shortcutsAndWidgets.left).toFloat(),
                    hotseat.shortcutsAndWidgets.width.toFloat(),
                    search,
                    barPicture,
                    hotseat.isCompactSearchBarEnabled,
                    when (hotseat.qsb) {
                        is QsbGoogleOuterLayout -> true
                        is QsbLayout -> false
                        else -> null
                    },
                    current == 0,
                    // The order may be a new one that the launcher does not have yet.
                    apps
                        .sortedWith(AppInfoComparator(launcher))
                        .take(columns * DRAWER_ROWS)
                        .map { it.toApp(launcher, IconSurface.DRAWER) },
                    columns,
                    profile.allAppsProfile.iconSizePx,
                    profile.allAppsProfile.iconTextSizePx,
                    profile.allAppsProfile.cellHeightPx,
                    drawerBar?.let { Rect(it.left, it.top, it.right, it.bottom) },
                    drawerBarPicture,
                    home.iconSizePx,
                    scale(chosen.iconSizePx, home.iconSizePx, LauncherPrefs.ICON_SIZE.get(launcher)),
                    scale(
                        chosen.iconTextSizePx,
                        home.iconTextSizePx,
                        LauncherPrefs.FONT_SIZE.get(launcher),
                    ),
                    scale(1, 1, LauncherPrefs.ROW_HEIGHT.get(launcher)),
                )
            }
        }

        /** With a [surface] the app brings its own icon, otherwise it is in the view already. */
        private fun ItemInfo.toApp(context: Context, surface: IconSurface? = null) =
            DesktopApp(
                componentKey.takeIf {
                    itemType == LauncherSettings.Favorites.ITEM_TYPE_APPLICATION
                },
                title?.toString().orEmpty(),
                (this as? ItemInfoWithIcon)
                    ?.takeIf { surface != null && !it.bitmap.isLowRes }
                    ?.shot(
                        context,
                        surface ?: IconSurface.HOME,
                        ThemeManager.INSTANCE.get(context).iconShapeData.value,
                    ),
            )

        private fun items(layout: CellLayout, x: Float, y: Float): List<DesktopItem> {
            val container = layout.shortcutsAndWidgets
            return (0 until container.childCount).mapNotNull { index ->
                val view = container.getChildAt(index)
                if (view.visibility != View.VISIBLE || view.width == 0 || view.height == 0) null
                else
                    runCatching {
                            item(
                                view,
                                x + container.left + view.left + view.translationX,
                                y + container.top + view.top + view.translationY,
                            )
                        }
                        .onFailure { Log.w(TAG, "No picture of $view", it) }
                        .getOrNull()
            }
        }

        private fun item(view: View, x: Float, y: Float): DesktopItem {
            val info = view.tag as? ItemInfo
            val area = Rect(0, 0, view.width, view.height)
            var picture: Shot? = null
            var app: DesktopApp? = null
            var text: BubbleTextView? = null
            var labelTop = 0f
            val large = info != null && (info.spanX > 1 || info.spanY > 1)
            if (view is BubbleTextView && !large) {
                view.getIconBounds(area)
                view.icon?.constantState?.newDrawable()?.let { icon ->
                    icon.setBounds(0, 0, area.width(), area.height())
                    picture = Shot(area.width(), area.height()) { icon.draw(it) }
                }
                app = info?.toApp(view.context)
                text = view
                labelTop = (area.bottom + view.compoundDrawablePadding).toFloat()
            } else if (view is FolderIcon) {
                view.getPreviewBounds(area)
                val name = view.folderName
                app = DesktopApp(null, name.text?.toString().orEmpty())
                text = name
                labelTop = (name.top + name.paddingTop).toFloat()
            }
            return DesktopItem(
                x,
                y,
                view.width.toFloat(),
                view.height.toFloat(),
                view.scaleX,
                view.scaleY,
                view.rotation,
                picture ?: picture(view, area),
                area,
                icon = text != null && !large,
                app = app,
                labelTop = labelTop,
                labelSize = text?.textSize ?: 0f,
                labelColor = text?.let { Color(it.currentTextColor).copy(alpha = 1f) } ?: Color.White,
                glance = view.id == R.id.reserved_container_workspace,
            )
        }

        private fun picture(view: View, area: Rect): Shot {
            // The outline of a view is not a part of what it draws.
            val radius =
                if (view is LauncherAppWidgetHostView)
                    RoundedCornerEnforcement.computeEnforcedRadius(view.context)
                else 0f
            return Shot(area.width(), area.height()) { canvas ->
                canvas.translate(-area.left.toFloat(), -area.top.toFloat())
                if (radius > 0f) {
                    canvas.clipPath(
                        Path().apply {
                            addRoundRect(RectF(area), radius, radius, Path.Direction.CW)
                        }
                    )
                }
                view.draw(canvas)
            }
        }

        /** The first apps in rows, for settings that were opened without a home screen. */
        private suspend fun sample(context: Context): Desktop {
            val profile = InvariantDeviceProfile.INSTANCE.get(context).getDeviceProfile(context)
            val columns = profile.numShownAllAppsColumns.coerceAtLeast(1)
            val apps =
                loadPreviewApps(context, columns * DRAWER_ROWS, IconSurface.DRAWER).map {
                    it.toApp(context)
                }
            val width = profile.deviceProperties.widthPx
            val height = profile.deviceProperties.heightPx
            val size = profile.workspaceIconProfile.iconSizePx
            val text = profile.workspaceIconProfile.iconTextSizePx.toFloat()
            val cell = width / 4f
            fun place(app: DesktopApp, column: Int, top: Float): DesktopItem {
                val left = ((cell - size) / 2).roundToInt()
                return DesktopItem(
                    column * cell, top, cell, size * 1.6f, 1f, 1f, 0f, null,
                    Rect(left, 0, left + size, size), true, app, size * 1.12f, text,
                )
            }
            fun row(from: Int, top: Float) =
                apps.drop(from).take(4).mapIndexed { column, app ->
                    place(app, column, height * top)
                }
            return Desktop(
                width, height, context.resources.displayMetrics.density,
                row(0, 0.55f) + row(4, 0.67f), row(8, 0.55f) + row(12, 0.67f), row(16, 0.82f), 4,
                0f, width.toFloat(), null, null, false, null, false, apps, columns, profile.allAppsProfile.iconSizePx,
                profile.allAppsProfile.iconTextSizePx, profile.allAppsProfile.cellHeightPx, null, null, size,
                1f / LauncherPrefs.ICON_SIZE.get(context).coerceAtLeast(1),
                1f / LauncherPrefs.FONT_SIZE.get(context).coerceAtLeast(1),
                1f / LauncherPrefs.ROW_HEIGHT.get(context).coerceAtLeast(1),
            )
        }
    }
}

/** The home screen, read again after every change of the settings. */
@Composable
internal fun rememberDesktop(revision: Int): Desktop? {
    val context = LocalContext.current.applicationContext
    val desktop by
        produceState(Desktop.last, context, revision) {
            if (value == null) withFrameNanos {} else delay(REFRESH_DELAY_MS)
            value = Desktop.load(context)
        }
    return desktop
}

/** The icons that were loaded last, for the next page of the settings. */
private val loaded = mutableMapOf<IconSurface, SoftReference<Map<ComponentKey, Shot>>>()

/** The [apps] with the [look] that is chosen now, also before the home screen itself has it. */
@Composable
internal fun rememberDesktopIcons(
    apps: List<DesktopApp>?,
    surface: IconSurface,
    look: Any,
): Map<ComponentKey, Shot> {
    val context = LocalContext.current.applicationContext
    val keys = remember(apps) { apps.orEmpty().mapNotNull { it.key }.distinct() }
    val icons by
        produceState(loaded[surface]?.get().orEmpty(), keys, surface, look) {
            if (keys.isEmpty()) return@produceState
            val shape = ThemeManager.INSTANCE.get(context).iconShapeData.value
            val items = loadPreviewApps(context, keys.size, surface, keys)
            value =
                withContext(Dispatchers.Default) {
                    buildMap {
                        items.forEach { item ->
                            item.componentKey?.let {
                                put(it, item.shot(context, surface, shape).develop())
                            }
                        }
                    }
                }
            loaded[surface] = SoftReference(value)
        }
    return icons
}

private fun ItemInfoWithIcon.shot(context: Context, surface: IconSurface, shape: IconShape): Shot {
    val flags = resolveIconCreationFlags(context, surface.getThemeFlag(context))
    val icon = bitmap.newIcon(context, flags, if (supportsCustomShapes(flags)) shape else null)
    val size = InvariantDeviceProfile.INSTANCE.get(context).iconBitmapSize
    icon.setBounds(0, 0, size, size)
    return Shot(size, size) { icon.draw(it) }
}
