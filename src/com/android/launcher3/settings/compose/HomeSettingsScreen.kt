/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.android.launcher3.settings.compose

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.preference.TwoStatePreference
import androidx.recyclerview.widget.RecyclerView
import com.android.launcher3.R
import com.android.launcher3.settings.*
import com.android.launcher3.settings.preferences.ColorPreference
import com.android.launcher3.settings.preferences.CustomSeekBarPreference
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The setting itself, or the switch that has to be on before it can be seen. */
private fun visibleKey(root: PreferenceGroup, key: String): String {
    var pref = root.findPreference<Preference>(key)
    val seen = mutableSetOf<String>()
    while (pref != null && !pref.isUsable()) {
        val parent = pref.dependency ?: break
        if (!seen.add(parent)) break
        pref = root.findPreference(parent)
    }
    return pref?.key ?: key
}

/** All settings below [group] whose name or description has the [query] in it. */
private fun matches(group: PreferenceGroup, query: String): List<Preference> =
    (0 until group.preferenceCount)
        .map(group::getPreference)
        .filter { it.isUsable() }
        .flatMap { pref ->
            when {
                pref is PreferenceGroup && pref.preferenceCount > 0 -> matches(pref, query)
                "${pref.title ?: ""} ${pref.summary ?: ""}".contains(query, ignoreCase = true) ->
                    listOf(pref)
                else -> emptyList()
            }
        }

private fun screenForKey(group: PreferenceGroup, key: String): PreferenceScreen? {
    for (index in 0 until group.preferenceCount) {
        val pref = group.getPreference(index)
        if (pref.key == key) return group as? PreferenceScreen
        if (pref is PreferenceGroup) {
            val found = screenForKey(pref, key)
            if (found != null) return found
            if (pref.findPreference<Preference>(key) != null) return group as? PreferenceScreen
        }
    }
    return null
}

private fun parentScreenKey(root: PreferenceScreen, key: String): String =
    screenForKey(root, key)?.takeIf { it !== root && it.key != key }?.key.orEmpty()

/** What a page of the settings remembers, also while another one is on the screen. */
@Stable
internal class SettingsPageState(screenKey: String = "", query: String = "") {
    var screenKey by mutableStateOf(screenKey)
    var query by mutableStateOf(query)
    var revision by mutableIntStateOf(0)

    /** The setting whose options are unfolded. */
    var choice by mutableStateOf("")

    /** The open part of every screen, and the number on the ring for every part. */
    private val open = mutableStateMapOf<String, String>()
    private val number = mutableStateMapOf<String, String>()

    /** The screen that was open last, it is needed for the way back. */
    var lastScreen = screenKey

    /** How much room every screen needs, in pixels. */
    val heights = mutableStateMapOf<String, Int>()

    fun section(screen: String, sections: List<SettingsSection>): SettingsSection? =
        if (open[screen] == CLOSED && sections.size > 1) null
        else
            sections.find { it.id == open[screen] }
                // A long part would hide all others, so it waits for a tap.
                ?: sections.firstOrNull()?.takeIf {
                    sections.size == 1 || it.settings.size <= OPEN_AT_FIRST
                }

    /** Without a [section] all parts are closed. */
    fun open(screen: String, section: SettingsSection?) {
        open[screen] = section?.id ?: CLOSED
        choice = ""
    }

    fun slider(section: SettingsSection?): CustomSeekBarPreference? =
        section?.sliders?.let { all ->
            all.find { it.key == number[section.id] } ?: all.firstOrNull()
        }

    fun select(section: SettingsSection, key: String) {
        number[section.id] = key
    }

    companion object {
        private const val CLOSED = "-"
        private const val OPEN_AT_FIRST = 7

        private fun MutableMap<String, String>.toList() = ArrayList(flatMap { listOf(it.key, it.value) })

        private fun MutableMap<String, String>.read(list: Any) {
            (list as List<*>).chunked(2).forEach { (key, value) ->
                put(key as String, value as String)
            }
        }

        val Saver =
            listSaver<SettingsPageState, Any>(
                save = {
                    listOf(it.screenKey, it.query, it.choice, it.open.toList(), it.number.toList())
                },
                restore = {
                    SettingsPageState(it[0] as String, it[1] as String).apply {
                        choice = it[2] as String
                        open.read(it[3])
                        number.read(it[4])
                    }
                },
            )
    }
}

private fun siblingTag(tab: SettingsTab) = "settings_page_${tab.name}"

/**
 * The fragments of all tabs. They only hold the settings, the pager shows them. The others are made
 * one by one after the first page is on the screen, so that opening the settings stays quick.
 */
@Composable
private fun rememberTabPages(
    host: ComposePreferenceFragment,
    own: SettingsTab,
): Map<SettingsTab, ComposePreferenceFragment> {
    val manager = host.parentFragmentManager
    val pages =
        remember(host) {
            mutableStateMapOf<SettingsTab, ComposePreferenceFragment>().apply {
                SettingsTab.entries.forEach { tab ->
                    (manager.findFragmentByTag(siblingTag(tab)) as? ComposePreferenceFragment)
                        ?.let { put(tab, it) }
                }
                put(own, host)
            }
        }
    LaunchedEffect(host) {
        SettingsTab.entries
            .filter { it !in pages }
            .sortedBy { abs(it.ordinal - own.ordinal) }
            .forEach { tab ->
                repeat(2) { withFrameNanos {} }
                if (manager.isStateSaved || manager.isDestroyed) return@LaunchedEffect
                val page =
                    manager.fragmentFactory.instantiate(
                        host.requireContext().classLoader,
                        tab.fragment.name,
                    ) as ComposePreferenceFragment
                // The link that opened the activity is only for its own page.
                page.arguments =
                    Bundle().apply { putString(SettingsActivity.EXTRA_FRAGMENT_ROOT_KEY, "") }
                manager.beginTransaction().add(page, siblingTag(tab)).commitNow()
                pages[tab] = page
            }
    }
    return pages
}

@Composable
internal fun HomeSettingsScreen(host: ComposePreferenceFragment) {
    val context = host.requireContext()
    val root = host.getPreferenceScreen()
    val overview = host is SettingsActivity.LauncherSettingsFragment
    val own = remember(host) { SettingsTab.of(host) }
    val highlight =
        host.arguments?.getString(SettingsActivity.EXTRA_FRAGMENT_HIGHLIGHT_KEY)
            ?: host.requireActivity().intent
                .getStringExtra(SettingsActivity.EXTRA_FRAGMENT_HIGHLIGHT_KEY)
    val hostState =
        rememberSaveable(saver = SettingsPageState.Saver) {
            val screen = host.requestedScreen ?: highlight?.let { screenForKey(root, it)?.key }
            SettingsPageState(screen.orEmpty())
        }
    val states =
        SettingsTab.entries.associateWith { tab ->
            key(tab) {
                if (tab == own) hostState
                else rememberSaveable(saver = SettingsPageState.Saver) { SettingsPageState() }
            }
        }
    val pages = if (own != null) rememberTabPages(host, own) else emptyMap()
    val pager = rememberPagerState(own?.ordinal ?: 0) { SettingsTab.entries.size }
    val tab = if (own != null) SettingsTab.entries[pager.currentPage] else null
    val fragment = tab?.let { pages[it] } ?: host
    val state = tab?.let { states.getValue(it) } ?: hostState
    val screen =
        fragment.getPreferenceScreen().findPreference<PreferenceScreen>(state.screenKey)
            ?: fragment.getPreferenceScreen()
    val title =
        when {
            state.screenKey.isNotEmpty() -> screen.title?.toString().orEmpty()
            overview -> stringResource(R.string.label_search)
            tab != null -> stringResource(R.string.settings_launcher_title)
            else -> screen.title?.toString() ?: host.requireActivity().title.toString()
        }
    val live = remember { mutableStateMapOf<String, Int>() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<Job?>(null) }
    val undoLabel = stringResource(R.string.settings_undo)
    fun changed(pref: Preference, undo: () -> Unit) {
        message?.cancel()
        message =
            scope.launch {
                val result =
                    snackbar.showSnackbar(
                        context.getString(R.string.settings_changed, pref.title ?: ""),
                        undoLabel,
                        duration = SnackbarDuration.Short,
                    )
                if (result == SnackbarResult.ActionPerformed) undo()
            }
    }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val goBack: () -> Unit = {
        when {
            state.query.isNotEmpty() -> state.query = ""
            state.screenKey.isNotEmpty() ->
                state.screenKey = parentScreenKey(fragment.getPreferenceScreen(), state.screenKey)
            host.parentFragmentManager.backStackEntryCount > 0 ->
                host.parentFragmentManager.popBackStack()
            else -> host.requireActivity().finish()
        }
    }
    BackHandler(state.query.isNotEmpty() || state.screenKey.isNotEmpty(), goBack)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets =
            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        topBar = {
            SettingsTopAppBar(
                title = title,
                onBack = goBack,
                scrollBehavior = scroll,
                actions = {
                    if (tab != null) {
                        FilledTonalIconButton(
                            onClick = {
                                context.startActivity(
                                    Intent(context, SettingsActivity::class.java)
                                        .putExtra(SettingsActivity.EXTRA_SEARCH, true)
                                )
                            },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.padding(end = 12.dp).size(48.dp),
                            colors =
                                IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceBright,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                        ) {
                            Icon(Icons.Rounded.Search, stringResource(R.string.label_search))
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (tab != null) {
                val insets = WindowInsets.safeDrawing
                Column(
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AnimatedVisibility(state.screenKey.isEmpty()) {
                        SettingsTabs(
                            SettingsTab.entries[pager.targetPage],
                            position = { pager.currentPage + pager.currentPageOffsetFraction },
                            onSelect = { scope.launch { pager.animateScrollToPage(it.ordinal) } },
                            modifier =
                                Modifier.widthIn(max = PageWidth)
                                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                        )
                    }
                    Spacer(Modifier.windowInsetsBottomHeight(insets))
                }
            }
        },
        snackbarHost = {
            SnackbarHost(snackbar) {
                Snackbar(
                    it,
                    shape = ControlShape,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                )
            }
        },
    ) { padding ->
        val area = Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()
        if (overview) {
            SearchPage(host, hostState, area.then(settingsEntryMotion()))
            return@Scaffold
        }
        val depths =
            (states.values + hostState).distinct().associateWith {
                animateFloatAsState(
                    if (it.screenKey.isEmpty()) 0f else 1f,
                    MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "settings_depth",
                )
            }
        val list: @Composable (ring: Boolean) -> Unit = { ring ->
            if (tab == null) {
                SettingsPage(
                    host,
                    hostState,
                    highlight,
                    live,
                    ring,
                    ::changed,
                    Modifier.fillMaxSize().then(settingsEntryMotion()),
                )
            } else {
                HorizontalPager(
                    pager,
                    Modifier.fillMaxSize(),
                    // All pages stay ready, otherwise the swipe would wait for the next one.
                    beyondViewportPageCount = SettingsTab.entries.size - 1,
                    userScrollEnabled = state.screenKey.isEmpty(),
                    key = { SettingsTab.entries[it].name },
                ) { index ->
                    val pageTab = SettingsTab.entries[index]
                    val page = pages[pageTab]
                    if (page == null) Spacer(Modifier.fillMaxSize())
                    else
                        SettingsPage(
                            page,
                            states.getValue(pageTab),
                            highlight.takeIf { page === host },
                            live,
                            ring,
                            ::changed,
                            Modifier.fillMaxSize(),
                        )
                }
            }
        }
        // A low window, such as a phone on its side, keeps its room for the settings.
        if (LocalConfiguration.current.screenHeightDp < 600) {
            Box(area) { list(false) }
            return@Scaffold
        }
        fun height(page: SettingsPageState): Float {
            val top = page.heights[""] ?: 0
            // While a screen closes, its name is already gone.
            val sub = page.heights[page.screenKey.ifEmpty { page.lastScreen }] ?: top
            return lerp(top.toFloat(), sub.toFloat(), depths.getValue(page).value)
        }
        StageLayout(
            listHeight = {
                if (tab == null) height(hostState)
                else {
                    val offset = pager.currentPageOffsetFraction
                    val next = pager.currentPage + if (offset < 0f) -1 else 1
                    val here = height(states.getValue(SettingsTab.entries[pager.currentPage]))
                    val there =
                        SettingsTab.entries.getOrNull(next)?.let { height(states.getValue(it)) }
                    lerp(here, there ?: here, abs(offset))
                }
            },
            stage = {
                PageStage(
                    tab,
                    screen,
                    state,
                    live,
                    host.getPreferenceManager().sharedPreferences,
                    states.values.sumOf { it.revision },
                    ::changed,
                )
            },
            list = { list(true) },
            modifier = area,
        )
    }
}

/** The ring for the open part of the page, with the numbers of that part in its corners. */
@Composable
private fun PageStage(
    tab: SettingsTab?,
    screen: PreferenceScreen,
    state: SettingsPageState,
    live: MutableMap<String, Int>,
    prefs: SharedPreferences?,
    revision: Int,
    onChange: (Preference, undo: () -> Unit) -> Unit,
) {
    val key = state.screenKey
    val parts = remember(screen, revision) { sections(screen) }
    val section = state.section(key, parts)
    val slider = state.slider(section)
    val dial =
        slider?.let { pref ->
            dialOf(pref, live) { value ->
                commit(pref, value, live, state) { undo -> onChange(pref, undo) }
            }
        }
    val sliders = section?.sliders.orEmpty()
    SettingsStage(
        dial,
        if (sliders.size < 2) emptyList()
        else
            sliders.map { pref ->
                val value = live[pref.key] ?: pref.value
                StageKnob(
                    pref.key,
                    pref.title?.toString().orEmpty(),
                    pref.formatNumber(value),
                    pref.formatValue(value),
                    settingsIcon(pref.key),
                )
            },
        onSelect = { knob -> section?.let { state.select(it, knob.key) } },
    ) {
        SettingsLivePreview(
            previewScene(tab, key, section?.settings.orEmpty().mapNotNull { it.key }.toSet()),
            prefs,
            live,
            revision,
        )
    }
}

private fun dialOf(
    pref: CustomSeekBarPreference,
    live: MutableMap<String, Int>,
    onFinish: (Int) -> Unit = {},
) =
    RingDial(
        key = pref.key,
        title = pref.title?.toString().orEmpty(),
        value = live[pref.key] ?: pref.value,
        min = pref.min,
        max = pref.max,
        interval = pref.interval,
        default = pref.defaultValue.takeIf { pref.hasDefaultValue() },
        format = pref::formatValue,
        onChange = { live[pref.key] = it },
        onFinish = { live[pref.key]?.let(onFinish) },
    )

private fun commit(
    pref: CustomSeekBarPreference,
    value: Int,
    live: MutableMap<String, Int>,
    state: SettingsPageState,
    onChange: (undo: () -> Unit) -> Unit,
) {
    val old = pref.value
    pref.commitValue(value)
    live.remove(pref.key)
    if (pref.value == old) return
    state.revision++
    onChange {
        pref.commitValue(old)
        state.revision++
    }
}

private val PageWidth = 640.dp

/** Keeps the page up to date with changes from outside of it. */
@Composable
private fun ObserveSettings(fragment: ComposePreferenceFragment, state: SettingsPageState) {
    val root = fragment.getPreferenceScreen()
    val view = LocalView.current
    DisposableEffect(fragment, root) {
        var observing = true
        val adapters = mutableListOf<PreferenceGroupAdapter>()
        fun observe(group: PreferenceGroup) {
            if (group is PreferenceScreen) {
                adapters +=
                    object : PreferenceGroupAdapter(group) {
                        override fun onPreferenceChange(preference: Preference) {
                            super.onPreferenceChange(preference)
                            if (observing) state.revision++
                        }
                    }
            }
            for (index in 0 until group.preferenceCount) {
                (group.getPreference(index) as? PreferenceGroup)?.let(::observe)
            }
        }
        observe(root)
        val observer =
            object : RecyclerView.AdapterDataObserver() {
                override fun onChanged() {
                    state.revision++
                }

                override fun onItemRangeChanged(start: Int, count: Int) {
                    state.revision++
                }

                override fun onItemRangeChanged(start: Int, count: Int, payload: Any?) {
                    state.revision++
                }

                override fun onItemRangeInserted(start: Int, count: Int) {
                    state.revision++
                }

                override fun onItemRangeRemoved(start: Int, count: Int) {
                    state.revision++
                }
            }
        adapters.forEach { it.registerAdapterDataObserver(observer) }
        val lifecycle = fragment.viewLifecycleOwner.lifecycle
        val preferences = fragment.getPreferenceManager().sharedPreferences
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
                view.post { state.revision++ }
            }
        preferences?.registerOnSharedPreferenceChangeListener(listener)
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) state.revision++
        }
        lifecycle.addObserver(lifecycleObserver)
        onDispose {
            observing = false
            adapters.forEach { it.unregisterAdapterDataObserver(observer) }
            preferences?.unregisterOnSharedPreferenceChangeListener(listener)
            lifecycle.removeObserver(lifecycleObserver)
        }
    }
}

private fun ComposePreferenceFragment.open(pref: Preference, state: SettingsPageState) {
    try {
        when {
            pref is ColorPreference ||
                pref is SearchProviderPreference ||
                pref is SearchSectionOrderPreference ||
                pref is NotificationDotsPreference && pref.fragment != null ||
                pref.key == "pref_clear_home_screen" ||
                pref.key == "pref_restart" -> dialogPreference = pref
            else -> pref.performClick()
        }
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.activity_not_found, Toast.LENGTH_SHORT).show()
    }
    state.revision++
}

@Composable
private fun PageDialog(fragment: ComposePreferenceFragment, state: SettingsPageState) {
    fragment.dialogPreference?.let { preference ->
        SettingsDialog(
            preference,
            onDismiss = {
                fragment.dialogPreference = null
                state.revision++
            },
        )
    }
}

/** The parts of one page, with the pages that open from it. */
@Composable
private fun SettingsPage(
    fragment: ComposePreferenceFragment,
    state: SettingsPageState,
    highlight: String?,
    live: MutableMap<String, Int>,
    ring: Boolean,
    onChange: (Preference, undo: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val root = fragment.getPreferenceScreen()
    val revision = state.revision
    ObserveSettings(fragment, state)
    LaunchedEffect(fragment.requestedScreen) {
        fragment.requestedScreen?.let {
            state.screenKey = it
            fragment.requestedScreen = null
        }
    }
    fun changed(pref: Preference, undo: () -> Unit) {
        state.revision++
        onChange(pref) {
            undo()
            state.revision++
        }
    }

    val holder = rememberSaveableStateHolder()
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    AnimatedContent(
        targetState = state.screenKey,
        modifier = modifier,
        transitionSpec = {
            val sign = if (targetState.isEmpty()) -direction else direction
            (slideInHorizontally(spatial) { sign * it / 5 } + fadeIn(effects)) togetherWith
                (slideOutHorizontally(spatial) { -sign * it / 8 } + fadeOut(effects)) using
                null
        },
        contentAlignment = Alignment.TopCenter,
        label = "settings_screen",
    ) { key ->
        holder.SaveableStateProvider(key) {
            val current = root.findPreference<PreferenceScreen>(key) ?: root
            val parts = remember(current, revision) { sections(current) }
            val section = state.section(key, parts)
            val scroll = rememberScrollState()
            val headers = remember { mutableMapOf<String, Int>() }
            val gap = with(LocalDensity.current) { SectionSpacing.roundToPx() }
            val target =
                remember(highlight, revision) { highlight?.let { visibleKey(root, it) } }
            val requester = remember { BringIntoViewRequester() }
            var highlighted by rememberSaveable { mutableStateOf(false) }
            var showHighlight by remember { mutableStateOf(false) }
            LaunchedEffect(target, current, parts.size) {
                if (target == null || highlighted) return@LaunchedEffect
                val part =
                    parts.find { part -> part.settings.any { it.key == target } }
                        ?: return@LaunchedEffect
                state.open(key, part)
                if (part.sliders.any { it.key == target }) state.select(part, target)
                highlighted = true
                showHighlight = true
                // The part has to be open before the setting in it has a place.
                delay(500)
                requester.bringIntoView()
                delay(1500)
                showHighlight = false
            }
            // All parts above the open one are closed, so its place is known before it is there.
            var shown by remember { mutableStateOf(section?.id) }
            LaunchedEffect(section?.id) {
                if (shown == section?.id) return@LaunchedEffect
                shown = section?.id
                if (showHighlight) return@LaunchedEffect
                val above = if (section == null) emptyList() else parts.takeWhile { it.id != section.id }
                scroll.animateScrollTo(above.sumOf { (headers[it.id] ?: 0) + gap })
            }

            @Composable
            fun Setting(line: List<Preference>, modifier: Modifier) {
                val pref = line.first()
                val marked = showHighlight && pref.key == target
                val choice = choiceOf(pref)
                when {
                    pref.isTile() ->
                        Row(
                            modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(SectionSpacing),
                        ) {
                            line.forEach { item ->
                                SwitchTile(
                                    item as TwoStatePreference,
                                    wide = line.size == 1,
                                    marked = showHighlight && item.key == target,
                                    revision = revision,
                                    onChanged = { changed(item, it) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                        }
                    pref is CustomSeekBarPreference ->
                        ThickSlider(
                            pref,
                            revision,
                            marked,
                            onPreview = {
                                if (it == null) live.remove(pref.key) else live[pref.key] = it
                            },
                            onChanged = { changed(pref, it) },
                            modifier = modifier,
                        )
                    choice != null ->
                        ChoiceRow(
                            pref,
                            choice,
                            expanded = state.choice == pref.key,
                            marked = marked,
                            onExpand = {
                                state.choice = if (state.choice == pref.key) "" else pref.key
                            },
                            onChanged = { changed(pref, it) },
                            modifier = modifier,
                        )
                    else ->
                        EntryRow(pref, marked, { fragment.open(pref, state) }, modifier)
                }
            }

            Column(
                Modifier.fillMaxSize().fadingEdges(scroll).verticalScroll(scroll),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.onSizeChanged {
                            state.heights[key] = it.height
                            if (key.isNotEmpty()) state.lastScreen = key
                        }
                        .widthIn(max = PageWidth)
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(SectionSpacing),
                ) {
                    parts.forEach { part ->
                        key(part.id) {
                            SectionCard(
                                part,
                                header = parts.size > 1,
                                open = part.id == section?.id,
                                onToggle = {
                                    state.open(key, part.takeIf { it.id != section?.id })
                                },
                                onHeaderHeight = { headers[part.id] = it },
                            ) {
                                var settled by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) { settled = true }
                                val slider = state.slider(part).takeIf { ring }
                                if (slider != null) {
                                    NumberStrip(
                                        dialOf(slider, live),
                                        slider.summary?.toString(),
                                        marked = showHighlight && slider.key == target,
                                        onCommit = { value ->
                                            commit(slider, value, live, state) {
                                                onChange(slider, it)
                                            }
                                        },
                                        modifier = Modifier.marking(slider.key == target, requester),
                                    )
                                }
                                val rest =
                                    if (ring) part.settings.filter { it !is CustomSeekBarPreference }
                                    else part.settings
                                lines(rest).forEach { line ->
                                    key(line.first().key ?: line.first().title) {
                                        ArrivingLine(settled) {
                                            Setting(
                                                line,
                                                Modifier.marking(
                                                    target != null && line.any { it.key == target },
                                                    requester,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    PageDialog(fragment, state)
}

private fun Modifier.marking(target: Boolean, requester: BringIntoViewRequester): Modifier =
    if (target) bringIntoViewRequester(requester) else this

/** All settings of the launcher, found by their name. */
@Composable
private fun SearchPage(
    fragment: ComposePreferenceFragment,
    state: SettingsPageState,
    modifier: Modifier = Modifier,
) {
    val root = fragment.getPreferenceScreen()
    val context = fragment.requireContext()
    var query by state::query
    val revision = state.revision
    ObserveSettings(fragment, state)
    val searchIndex by
        produceState<List<SettingsSearchResult>?>(null, context) {
            value = withContext(Dispatchers.IO) { settingsSearchIndex(context) }
        }
    val listState = rememberLazyListState()
    val pages = remember(root, revision) { sections(root) }
    val found = remember(root, query, revision) { matches(root, query.trim()) }
    val searchResults =
        remember(searchIndex, query) { searchSettings(searchIndex.orEmpty(), query) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    LaunchedEffect(query) { if (query.isNotBlank()) listState.scrollToItem(0) }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.widthIn(max = PageWidth).fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
        ) {
            item("search") {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }
                SettingsSearchField(
                    value = query,
                    onValueChange = { query = it },
                    modifier =
                        Modifier.fillMaxWidth().padding(bottom = 6.dp).focusRequester(focus),
                )
            }
            if (query.isBlank()) {
                items(pages, key = { "page_${it.id}" }) { page ->
                    SectionCard(page, header = false, open = true, onToggle = {}, onHeaderHeight = {}) {
                        page.settings.forEach { pref ->
                            EntryRow(pref, false, { fragment.open(pref, state) })
                        }
                    }
                }
                return@LazyColumn
            }
            if (searchIndex == null) {
                item("search_loading") {
                    Box(
                        Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator()
                    }
                }
            }
            items(found, key = { "page_${it.key}" }) { pref ->
                EntryRow(
                    pref,
                    false,
                    { fragment.open(pref, state) },
                    Modifier.animateItem(effects, spatial, effects),
                )
            }
            items(searchResults, key = { it.id }) { result ->
                SettingsSearchResultRow(
                    result,
                    onClick = {
                        try {
                            result.open(context)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(
                                    context,
                                    R.string.activity_not_found,
                                    Toast.LENGTH_SHORT,
                                )
                                .show()
                        }
                    },
                    modifier = Modifier.animateItem(effects, spatial, effects),
                )
            }
            if (found.isEmpty() && searchResults.isEmpty() && searchIndex != null) {
                item("empty") {
                    Text(
                        stringResource(R.string.settings_no_results, query.trim()),
                        Modifier.fillMaxWidth().padding(40.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
    PageDialog(fragment, state)
}
