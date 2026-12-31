/*
 * SPDX-FileCopyrightText: 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */
@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.android.launcher3.settings.compose

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.hypot
import kotlin.math.roundToInt

/** The least room for the ring, for a list that is longer than the screen. */
internal val StageMinHeight = 200.dp

/** The ring has its own size when it is alone in this height. */
private val StageHeight = 272.dp
private const val STAGE_MAX_SCALE = 1.9f

private val KnobSize = 60.dp
private val KnobEdge = 16.dp

/**
 * The ring above a list. The list says how much it needs, and the ring takes all that is left, so
 * a short list does not leave an empty screen behind.
 */
@Composable
internal fun StageLayout(
    listHeight: () -> Float,
    stage: @Composable () -> Unit,
    list: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp = StageMinHeight,
) {
    Layout(
        contents = listOf(stage, list),
        modifier = modifier,
    ) { (stageParts, listParts), constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val least = minHeight.roundToPx().coerceAtMost(height)
        // The list never has to be measured again when the ring grows. It only moves.
        val room = Constraints.fixed(width, height - least)
        val lists = listParts.map { it.measure(room) }
        val top = (height - listHeight().roundToInt()).coerceIn(least, height)
        val stages = stageParts.map { it.measure(Constraints.fixed(width, top)) }
        layout(width, height) {
            stages.forEach { it.place(0, 0) }
            lists.forEach { it.place(0, top) }
        }
    }
}

/** A number next to the ring. The ring belongs to the selected one. */
internal class StageKnob(
    val key: String,
    val title: String,
    /** Short enough for the circle. */
    val value: String,
    /** The same for a screen reader. */
    val state: String,
    /** Tells the numbers apart, their names are too long for the corners. */
    val icon: ImageVector? = null,
)

/** Where the knobs of a page are, the thumb reaches the lower ones first. */
internal val KnobPlaces =
    listOf(Alignment.BottomStart, Alignment.BottomEnd, Alignment.TopStart, Alignment.TopEnd)

/** Every knob next to the corner that it changes. */
internal val CornerPlaces =
    listOf(
        AbsoluteAlignment.TopLeft,
        AbsoluteAlignment.TopRight,
        AbsoluteAlignment.BottomLeft,
        AbsoluteAlignment.BottomRight,
    )

@Composable
internal fun SettingsStage(
    dial: RingDial?,
    knobs: List<StageKnob>,
    onSelect: (StageKnob) -> Unit,
    modifier: Modifier = Modifier,
    places: List<Alignment> = KnobPlaces,
    content: @Composable BoxScope.() -> Unit,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val corners by
        animateFloatAsState(
            if (knobs.isEmpty()) 0f else 1f,
            MaterialTheme.motionScheme.defaultSpatialSpec(),
            label = "stage_corners",
        )
    Box(modifier.fillMaxSize().onSizeChanged { size = it }, contentAlignment = Alignment.Center) {
        SettingsRing(
            dial,
            Modifier.graphicsLayer {
                val alone =
                    minOf(
                            size.height / StageHeight.toPx(),
                            (size.width - 32.dp.toPx()) / RingSize.toPx(),
                        )
                        .coerceIn(0.1f, STAGE_MAX_SCALE)
                // The ring grows until it meets the knobs in the corners.
                val x = size.width / 2 - (KnobEdge + KnobSize / 2).toPx()
                val y = (size.height / 2 - (KnobSize / 2 + 4.dp).toPx()).coerceAtLeast(0f)
                val room = (hypot(x, y) - (KnobSize / 2 + 4.dp).toPx()) / (RingSize / 2).toPx()
                val scale = lerp(alone, minOf(alone, room), corners.coerceIn(0f, 1f))
                scaleX = scale
                scaleY = scale
            },
            content,
        )
        knobs.take(places.size).forEachIndexed { index, knob ->
            Knob(
                knob,
                selected = knob.key == dial?.key,
                onClick = { onSelect(knob) },
                modifier =
                    Modifier.align(places[index]).padding(horizontal = KnobEdge, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun Knob(
    knob: StageKnob,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val container by
        animateColorAsState(
            if (selected) colors.primary else colors.surfaceBright.copy(alpha = 0.8f),
            spec,
            label = "knob_container",
        )
    val ink by
        animateColorAsState(
            if (selected) colors.onPrimary else colors.onSurface,
            spec,
            label = "knob_ink",
        )
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .size(KnobSize)
            .glass(CircleShape, container)
            .indicationOf(interaction, ink)
            .selectable(
                selected,
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics {
                contentDescription = knob.title
                stateDescription = knob.state
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        knob.icon?.let { Icon(it, null, Modifier.size(18.dp), tint = ink) }
        Text(
            knob.value,
            Modifier.clearAndSetSemantics {},
            color = ink,
            style = MaterialTheme.typography.titleSmallEmphasized.copy(fontFeatureSettings = "tnum"),
            fontSize = if (knob.icon != null) 13.sp else 14.sp,
            lineHeight = 17.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun Modifier.indicationOf(source: MutableInteractionSource, color: Color): Modifier =
    clip(CircleShape).indication(source, ripple(color = color))

private val PhoneHeight = 192.dp

/** The parts of the phone in the ring are drawn for a screen of this width and made smaller. */
internal val PhoneScreenWidth = 200.dp
private val PhoneShape = RoundedCornerShape(17.dp)

/** A small phone with the shape of this one, its wallpaper and its camera. */
@Composable
internal fun SettingsPhone(
    wallpaper: SettingsWallpaper?,
    modifier: Modifier = Modifier,
    blur: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val configuration = LocalConfiguration.current
    val aspect =
        remember(configuration) {
            val screen = configuration.windowConfiguration.maxBounds
            val sides = listOf(screen.width(), screen.height()).sorted()
            (sides[1] / sides[0].coerceAtLeast(1).toFloat()).coerceIn(1.5f, 2.4f)
        }
    val width = PhoneHeight / aspect
    Box(
        modifier
            .size(width, PhoneHeight)
            .clip(PhoneShape)
            .background(MaterialTheme.colorScheme.secondaryContainer)
            // Only a picture, the controls below tell the same in words.
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        wallpaper?.let {
            Image(
                it.image,
                null,
                Modifier.matchParentSize().blur(blur),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier.requiredSize(PhoneScreenWidth, PhoneScreenWidth * aspect).graphicsLayer {
                scaleX = width / PhoneScreenWidth
                scaleY = scaleX
            },
            content = content,
        )
        Camera(width)
        Box(Modifier.matchParentSize().border(1.5.dp, Color(0xFF55626D), PhoneShape))
    }
}

@Composable
private fun BoxScope.Camera(width: Dp) {
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val place =
        remember(view, configuration) {
            val hole = view.display?.cutout?.boundingRectTop?.takeUnless { it.isEmpty }
            hole?.let { it.exactCenterX() / configuration.windowConfiguration.maxBounds.width() }
        } ?: return
    val x = (width * place).coerceIn(10.dp, width - 10.dp) - 2.5.dp
    Box(
        Modifier.align(AbsoluteAlignment.TopLeft)
            .absoluteOffset(x, 6.dp)
            .size(5.dp)
            .background(Color.Black, CircleShape)
    )
}

/** Lets a list that goes on fade away at its edges. */
internal fun Modifier.fadingEdges(scroll: ScrollState): Modifier =
    graphicsLayer {
            compositingStrategy =
                if (scroll.maxValue > 0) CompositingStrategy.Offscreen
                else CompositingStrategy.Auto
        }
        .drawWithContent {
            drawContent()
            val reach = 18.dp.toPx()
            fun away(distance: Int) = distance.toFloat().coerceIn(0f, reach)
            val above = away(scroll.value)
            val below = away(scroll.maxValue - scroll.value)
            if (above > 0f) {
                drawRect(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = above),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (below > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Black, Color.Transparent),
                        startY = size.height - below,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
