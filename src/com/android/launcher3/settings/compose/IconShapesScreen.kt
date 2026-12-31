/*
 * Copyright (C) 2026 crDroid Android Project
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.android.launcher3.settings.compose

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.util.Log
import android.view.View
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherAppState
import com.android.launcher3.LauncherPrefChangeListener
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.R
import com.android.launcher3.customization.IconDatabase
import com.android.launcher3.customization.IconSurface
import com.android.launcher3.graphics.ShapeDelegate
import com.android.launcher3.graphics.ShapeDelegate.Companion.pickBestShape
import com.android.launcher3.graphics.ThemeManager
import com.android.launcher3.icons.BitmapInfo.Companion.FLAG_NO_BADGE
import com.android.launcher3.icons.BitmapInfo.Companion.FLAG_THEMED
import com.android.launcher3.icons.GraphicsUtils
import com.android.launcher3.icons.cache.CacheLookupFlag.Companion.DEFAULT_LOOKUP_FLAG
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.settings.preferences.PreviewWallpaper
import com.android.launcher3.shapes.*
import com.android.launcher3.util.ComponentKey
import com.android.launcher3.util.Executors.MAIN_EXECUTOR
import com.android.launcher3.util.Executors.MODEL_EXECUTOR
import java.text.NumberFormat
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Observe both values, including changes made while the editor is a separate activity. */
@Composable
internal fun shapeRevision(): Int {
    val context = LocalContext.current
    val items = remember {
        arrayOf(
            ShapeTarget.ICON.shapePref,
            ShapeTarget.ICON.customShapePref,
            ShapeTarget.FOLDER.shapePref,
            ShapeTarget.FOLDER.customShapePref,
            ThemeManager.PREF_RESHAPE_PACK_ICONS,
            ThemeManager.PREF_CIRCULAR_EXPANDED_FOLDERS,
        )
    }
    var revision by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val prefs = LauncherPrefs.get(context)
        var active = true
        val listener = LauncherPrefChangeListener { key ->
            if (
                items.any { it.sharedPrefKey == key } ||
                    key == IconDatabase.KEY_ICON_PACK ||
                    key == IconDatabase.KEY_DRAWER_ICON_PACK
            ) {
                MAIN_EXECUTOR.execute { if (active) revision++ }
            }
        }
        prefs.addListener(listener, *items)
        val shapeSubscription =
            ThemeManager.INSTANCE.get(context).iconShapeData.forEach(MAIN_EXECUTOR) {
                if (active) revision++
            }
        onDispose {
            shapeSubscription.close()
            active = false
            prefs.removeListener(listener, *items)
        }
    }
    return revision
}

@Composable
internal fun IconShapesScreen(onBack: () -> Unit, target: ShapeTarget = ShapeTarget.ICON) {
    val context = LocalContext.current
    val revision = shapeRevision()
    val prefs = LauncherPrefs.get(context)
    val custom = remember(revision, target) { target.customShape(prefs) }
    val current =
        remember(revision, target) { IconShapeSettingsActivity.currentShape(context, target) }
    val circularFolders =
        remember(revision) { prefs.get(ThemeManager.PREF_CIRCULAR_EXPANDED_FOLDERS) }
    ShapeScaffold(
        stringResource(target.title),
        onBack,
        stage = { SettingsStage(null, emptyList(), {}) { ShapePreview(null, target) } },
    ) {
        if (target == ShapeTarget.FOLDER) CircularFoldersOption(circularFolders)
        val shapes = buildList {
            add(null)
            custom?.let { add(it.toModel()) }
            addAll(ShapesProvider.iconShapes)
        }
        Column(
            Modifier.fillMaxWidth().glass(SectionShape).padding(10.dp).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.icon_shape_presets),
                    Modifier.weight(1f).semantics { heading() },
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                )
                Text(
                    stringResource(current?.titleId ?: target.defaultLabel),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            shapes.chunked(SHAPES_IN_ROW).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach {
                        ShapeOption(it, current?.key == it?.key, target, Modifier.weight(1f))
                    }
                    repeat(SHAPES_IN_ROW - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth()
                .glass(SectionShape)
                .clickable(role = Role.Button) {
                    context.startActivity(
                        IconShapeSettingsActivity.createEditorIntent(context, target)
                    )
                }
                .heightIn(min = 62.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val colors = MaterialTheme.colorScheme
            IconCircle(
                if (custom == null) Icons.Rounded.Add else Icons.Rounded.Edit,
                40.dp,
                colors.primary.copy(alpha = 0.16f),
                colors.primary,
            )
            Text(
                stringResource(if (custom == null) target.customCreate else target.customEdit),
                Modifier.weight(1f),
                color = colors.onSurface,
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                null,
                tint = colors.onSurfaceVariant,
            )
        }
        if (target == ShapeTarget.FOLDER) {
            Text(
                stringResource(R.string.folder_shape_normal_only),
                Modifier.padding(horizontal = 14.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private const val SHAPES_IN_ROW = 5

@Composable
private fun CircularFoldersOption(checked: Boolean) {
    val prefs = LauncherPrefs.get(LocalContext.current)
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .glass(SectionShape)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = { prefs.put(ThemeManager.PREF_CIRCULAR_EXPANDED_FOLDERS, it) },
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.folder_shape_circular_expanded_title),
                color = colors.onSurface,
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
            Text(
                stringResource(R.string.folder_shape_circular_expanded_summary),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(checked, onCheckedChange = null, colors = settingsSwitchColors())
    }
}

@Composable
private fun ShapeOption(
    shape: IconShapeModel?,
    selected: Boolean,
    target: ShapeTarget,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val name = stringResource(shape?.titleId ?: target.defaultLabel)
    Box(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) colors.primaryContainer else SettingsGlass.inner)
            .then(
                if (selected) Modifier.border(2.dp, colors.primary, RoundedCornerShape(18.dp))
                else Modifier
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                    LauncherPrefs.get(context).put(target.shapePref, shape?.key.orEmpty())
                },
            )
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        ShapeOutline(shape?.pathString ?: defaultPreviewPath(context, target))
        if (shape == null) {
            Icon(
                Icons.Rounded.PhoneAndroid,
                null,
                Modifier.size(16.dp),
                tint = colors.onSurfaceVariant,
            )
        } else if (shape.key == CustomIconShape.KEY) {
            Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
        }
    }
}

/** A corner of the shape: its name and the way to read and to change it. */
private enum class Corner(
    val title: Int,
    val get: (CustomIconShape) -> ShapeCorner,
    val set: (CustomIconShape, ShapeCorner) -> CustomIconShape,
) {
    TOP_LEFT(
        R.string.icon_shape_corner_top_left,
        { it.topLeft },
        { shape, corner -> shape.copy(topLeft = corner) },
    ),
    TOP_RIGHT(
        R.string.icon_shape_corner_top_right,
        { it.topRight },
        { shape, corner -> shape.copy(topRight = corner) },
    ),
    BOTTOM_LEFT(
        R.string.icon_shape_corner_bottom_left,
        { it.bottomLeft },
        { shape, corner -> shape.copy(bottomLeft = corner) },
    ),
    BOTTOM_RIGHT(
        R.string.icon_shape_corner_bottom_right,
        { it.bottomRight },
        { shape, corner -> shape.copy(bottomRight = corner) },
    ),
}

@Composable
internal fun IconShapeEditorScreen(onBack: () -> Unit, target: ShapeTarget = ShapeTarget.ICON) {
    val context = LocalContext.current
    val revision = shapeRevision()
    val saved = remember(revision, target) { target.customShape(LauncherPrefs.get(context)) }
    var serialized by rememberSaveable {
        mutableStateOf((saved ?: CustomIconShape.DEFAULT).serialize())
    }
    val draft =
        remember(serialized) { CustomIconShape.parse(serialized) ?: CustomIconShape.DEFAULT }
    val canApply = draft.needsApply(saved, target.shapePref.get(context))
    var place by rememberSaveable { mutableStateOf(Corner.TOP_LEFT) }
    val corner = place.get(draft)
    val percent = remember { NumberFormat.getPercentInstance() }
    fun format(value: Int) = percent.format(value / 100.0)
    fun change(new: ShapeCorner) {
        serialized = place.set(draft, new).serialize()
    }
    val dial =
        RingDial(
            key = place.name,
            title = stringResource(place.title),
            value = (corner.size * 100).roundToInt(),
            min = 0,
            max = 100,
            interval = 1,
            default = null,
            format = ::format,
            onChange = { change(corner.copy(size = it / 100f)) },
            onFinish = {},
        )
    ShapeScaffold(
        stringResource(target.customTitle),
        onBack,
        actions = {
            TextButton(
                enabled = canApply,
                onClick = {
                    LauncherPrefs.get(context)
                        .put(
                            target.customShapePref to draft.serialize(),
                            target.shapePref to CustomIconShape.KEY,
                        )
                    onBack()
                },
            ) {
                Text(stringResource(R.string.icon_shape_apply))
            }
        },
        stage = {
            SettingsStage(
                dial,
                Corner.entries.map {
                    val text = format((it.get(draft).size * 100).roundToInt())
                    StageKnob(it.name, stringResource(it.title), text, text)
                },
                onSelect = { place = Corner.valueOf(it.key) },
                places = CornerPlaces,
            ) {
                ShapePreview(draft.pathString, target)
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().glass(SectionShape).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
        ) {
            NumberStrip(dial, null, false, { change(corner.copy(size = it / 100f)) })
            Column(
                Modifier.fillMaxWidth()
                    .clip(ControlShape)
                    .background(SettingsGlass.inner)
                    .padding(6.dp)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CornerStyle.entries.forEach { style ->
                    OptionRow(
                        stringResource(
                            when (style) {
                                CornerStyle.ROUND -> R.string.icon_shape_corner_round
                                CornerStyle.SMOOTH -> R.string.icon_shape_corner_smooth
                                CornerStyle.CUT -> R.string.icon_shape_corner_cut
                            }
                        ),
                        selected = corner.style == style,
                    ) {
                        change(corner.copy(style = style))
                    }
                }
            }
        }
    }
}

@Composable
private fun ShapeScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    stage: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets =
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        topBar = {
            SettingsTopAppBar(title, onBack, TopAppBarDefaults.pinnedScrollBehavior(), actions)
        },
    ) { padding ->
        val scroll = rememberScrollState()
        var height by remember { mutableIntStateOf(0) }
        // Without the ring there is no way to change a corner, so a low window scrolls it along.
        val tall = LocalConfiguration.current.screenHeightDp >= 600
        val list: @Composable () -> Unit = {
            Column(
                Modifier.fillMaxSize().fadingEdges(scroll).verticalScroll(scroll),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (!tall) Box(Modifier.fillMaxWidth().height(280.dp)) { stage() }
                Column(
                    Modifier.onSizeChanged { height = it.height }
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(SectionSpacing),
                    content = content,
                )
            }
        }
        val area = Modifier.fillMaxSize().padding(padding)
        if (tall) StageLayout({ height.toFloat() }, stage, list, area)
        else Box(area) { list() }
    }
}

@Composable
private fun ShapeOutline(path: String, modifier: Modifier = Modifier.size(40.dp)) {
    val context = LocalContext.current
    val drawable = remember(context, path) { IconShapePreviewDrawable(context, path) }
    AndroidView(
        factory = {
            ImageView(it).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        },
        modifier = modifier,
        update = { it.setImageDrawable(drawable) },
    )
}

private fun defaultPreviewPath(context: Context, target: ShapeTarget): String {
    if (target == ShapeTarget.ICON) return ""
    return ThemeManager.INSTANCE.get(context).iconState.iconMask
}

/** The wallpaper card of the folder covers. Loading follows the composition. */
@Composable
internal fun SettingsPreviewCard(content: @Composable (ImageView?) -> Unit) {
    val context = LocalContext.current
    var wallpaperView by remember { mutableStateOf<ImageView?>(null) }
    val wallpaper by
        produceState<android.graphics.drawable.Drawable?>(null, context) {
            value =
                withContext(Dispatchers.IO) { PreviewWallpaper.load(context.applicationContext) }
        }
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Box(Modifier.fillMaxWidth()) {
            AndroidView(
                factory = {
                    ImageView(it).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }.also { view -> wallpaperView = view }
                },
                modifier = Modifier.matchParentSize(),
                update = { it.setImageDrawable(wallpaper) },
            )
            content(wallpaperView.takeIf { wallpaper != null })
        }
    }
}

/** Icons and a folder in the ring, on a round piece of the wallpaper. */
@Composable
private fun ShapePreview(path: String?, target: ShapeTarget) {
    val context = LocalContext.current
    val revision = shapeRevision()
    val apps by
        produceState<List<ItemInfoWithIcon>>(emptyList(), context, revision) {
            value = loadPreviewApps(context.applicationContext)
        }
    val theme = ThemeManager.INSTANCE.get(context)
    val renderedPath by
        produceState(path, path) {
            withFrameNanos {}
            value = path
        }
    val drawables =
        remember(apps, renderedPath, target, revision) {
            val size = InvariantDeviceProfile.INSTANCE.get(context).iconBitmapSize
            val shape =
                if (apps.isEmpty()) null
                else if (renderedPath == null || target == ShapeTarget.FOLDER)
                    theme.iconShapeData.value
                else
                    GraphicsUtils.generateIconShape(
                        size,
                        pickBestShape(renderedPath.orEmpty()).getPath(size.toFloat()),
                    )
            val previewApps = if (target == ShapeTarget.FOLDER) apps + apps.take(14) else apps
            previewApps.map { app ->
                val flags =
                    app.resolveIconCreationFlags(
                        context,
                        FLAG_NO_BADGE or if (theme.isIconThemeEnabled) FLAG_THEMED else 0,
                    )
                app.bitmap.newIcon(
                    context,
                    flags,
                    if (app.supportsCustomShapes(flags)) shape else null,
                )
            }
        }
    val folderShape =
        remember(renderedPath, target, revision) {
            val editedPath = renderedPath
            if (
                editedPath != null &&
                    (target == ShapeTarget.FOLDER ||
                        IconShapeSettingsActivity.currentShape(context, ShapeTarget.FOLDER) == null)
            )
                pickBestShape(editedPath)
            else theme.folderShape
        }
    val folderColor =
        context.getColor(
            if (context.resources.configuration.isNightModeActive) R.color.folder_preview_dark
            else R.color.folder_preview_light
        )
    val appDrawables = remember(drawables, apps) { drawables.take(apps.size) }
    val iconSize = InvariantDeviceProfile.INSTANCE.get(context).iconBitmapSize
    val folders =
        remember(appDrawables, folderShape, folderColor) {
            List(2) { index ->
                FolderPreviewDrawable(
                    folderShape,
                    appDrawables.drop(4 + index * 4).take(4),
                    folderColor,
                    iconSize,
                )
            }
        }
    val circularExpandedFolders = theme.useCircularExpandedFolders
    val expandedFolder =
        remember(drawables, folderColor, circularExpandedFolders) {
            FolderPreviewDrawable(
                if (circularExpandedFolders) ShapeDelegate.Circle()
                else ShapeDelegate.RoundedSquare(0.3f),
                drawables.drop(apps.size).take(7),
                folderColor,
                iconSize,
                expanded = true,
            )
        }
    val shown =
        if (target == ShapeTarget.FOLDER)
            listOf(folders[0], appDrawables.getOrNull(0), expandedFolder, folders[1])
        else List(3) { appDrawables.getOrNull(it) } + folders[0]
    Box(
        Modifier.size(196.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        rememberSettingsWallpaper()?.let {
            Image(it.image, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            shown.chunked(2).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    line.forEach { drawable ->
                        if (drawable == null) ShapeOutline(path.orEmpty(), Modifier.size(58.dp))
                        else
                            AndroidView(
                                factory = {
                                    ImageView(it).apply {
                                        scaleType = ImageView.ScaleType.FIT_CENTER
                                    }
                                },
                                modifier = Modifier.size(58.dp),
                                update = { it.setImageDrawable(drawable) },
                            )
                    }
                }
            }
        }
    }
}

/** The icon cache expects its model executor; keep package and bitmap work off the UI thread. */
internal suspend fun loadPreviewApps(
    context: Context,
    count: Int = 20,
    surface: IconSurface = IconSurface.HOME,
    /** The first apps of the alphabet without them. */
    keys: List<ComponentKey>? = null,
): List<ItemInfoWithIcon> =
    suspendCancellableCoroutine { continuation ->
        MODEL_EXECUTOR.execute {
            val apps =
                runCatching {
                        val user = Process.myUserHandle()
                        val launcherApps = context.getSystemService(LauncherApps::class.java)
                        val cache = LauncherAppState.getInstance(context).iconCache
                        val flag =
                            DEFAULT_LOOKUP_FLAG.withUseLowRes(false)
                                .withThemeIcon(surface.isThemed(context))
                        val activities =
                            if (keys != null)
                                keys.mapNotNull { key ->
                                    launcherApps
                                        ?.getActivityList(key.componentName.packageName, key.user)
                                        ?.find { it.componentName == key.componentName }
                                }
                            else
                                launcherApps
                                    ?.getActivityList(null, user)
                                    .orEmpty()
                                    .distinctBy { it.componentName.packageName }
                                    .sortedBy { it.label.toString().lowercase() }
                                    .take(count)
                        activities.map { activity ->
                            val app = AppInfo(context, activity, activity.user)
                            val item: ItemInfoWithIcon =
                                if (surface == IconSurface.DRAWER) app
                                else app.makeWorkspaceItem(context)
                            cache.getTitleAndIcon(item, activity, flag)
                            item
                        }
                    }
                    .onFailure { Log.w("IconShapePreview", "Unable to load preview icons", it) }
                    .getOrDefault(emptyList())
            if (continuation.isActive) continuation.resume(apps)
        }
    }
