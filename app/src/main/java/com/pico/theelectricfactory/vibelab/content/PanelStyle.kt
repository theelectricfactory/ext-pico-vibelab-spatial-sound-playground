package com.pico.theelectricfactory.vibelab.content

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.haptic.controllerHapticFeedback
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.layout.offset
import com.pico.theelectricfactory.vibelab.R
import com.pico.theelectricfactory.vibelab.theme.GeistFontFamily
import com.pico.theelectricfactory.vibelab.theme.GeistMonoFontFamily
import com.pico.theelectricfactory.vibelab.theme.NotoSansScFontFamily
import com.pico.theelectricfactory.vibelab.theme.uiFontFamily

/*
 * The single place the panels' look is defined.
 *
 * Nothing below is specific to one panel: a panel is a [PanelSurface] or a [ToolbarSurface], every
 * tappable thing on one is a [PillButton] or a toolbar button, and all of them read the tokens here. Change a value or a
 * modifier chain in this file and every panel in the app follows — that is the point. Panel files
 * hold content and nothing else.
 *
 * The look: a dark, opaque surface with a hairline border, and cards and buttons that float a
 * little in front of it ([FLOATING_CARD_Z_OFFSET]) for real depth.
 *
 * Text comes in through parameters, already in the app's language (`localizedString`). Any text
 * style here that names its own font family wraps it in [uiFontFamily], so Chinese text gets the
 * Chinese face; digits-only text (numbers, "3 / 10") keeps its mono font in every language.
 *
 * Tapping needs no input plumbing: PICO OS delivers ray and hand hits on a panel as ordinary
 * pointer events, so buttons are plain Compose click handling. Each one carries the same spatial
 * recipe — [spatialHoverEffect] (the hover highlight, composited by the OS so ray, hand and eye all
 * trigger it), `LocalIndication` (press glow) and [controllerHapticFeedback] (controller rumble) —
 * in this order: depth and shape first, hover before `clickable` so both cover the same rounded
 * area, then decoration, then padding.
 */

// ---------------------------------------------------------------------------------------------
// Tokens
// ---------------------------------------------------------------------------------------------

/** The instructions panel: wide enough for three cards side by side. */
internal val INSTRUCTIONS_PANEL_WIDTH = 880.dp

/** Width of a short confirmation panel ([ExitConfirmPanel]). */
internal val CONFIRM_PANEL_WIDTH = 560.dp

internal val PANEL_CORNER_RADIUS = 40.dp
internal val PANEL_CARD_CORNER_RADIUS = 24.dp
internal val ICON_TILE_CORNER_RADIUS = 14.dp

/** Cards and buttons sit this far in front of the panel surface. */
internal val FLOATING_CARD_Z_OFFSET = 16.dp

internal val ICON_TILE_SIZE = 60.dp
internal val PANEL_ICON_SIZE = 26.dp

/** Longest line of body text, so paragraphs don't run the full panel width. */
internal val PANEL_BODY_MAX_WIDTH = 660.dp

internal val PANEL_SURFACE = Color(0xFF1C1C1F) // panel surface
internal val CARD_SURFACE = Color(0xFF232326) // card surface
internal val ICON_TILE_SURFACE = Color(0xFF2E2E33) // icon tile
internal val PILL_SURFACE = Color(0xFFF4F4F5) // primary pill
internal val PILL_CONTENT = Color(0xFF18181B) // pill label/icon

/** The iridescent dot in front of the eyebrow label. */
internal val EYEBROW_DOT_BRUSH =
    Brush.linearGradient(
        listOf(
            Color(0xFFB6F09C), // eyebrow dot
            Color(0xFFF5E37A), // eyebrow dot
            Color(0xFFC9A7FF), // eyebrow dot
            Color(0xFF8EC5FF), // eyebrow dot
        )
    )

/** Eyebrow labels and card numbers are monospaced in the design. */
internal val PANEL_MONO_FONT = FontFamily.Monospace

// ---------------------------------------------------------------------------------------------
// Surface and text
// ---------------------------------------------------------------------------------------------

/**
 * The surface every panel is built on: dark, opaque, hairline border.
 *
 * It is opaque by design, so there is no material under it: a Stage attachment has none.
 */
@Composable
internal fun PanelSurface(
    width: Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(PANEL_CORNER_RADIUS)
    Column(
        modifier =
            modifier
                .width(width)
                .clip(shape)
                // Opaque on purpose: the design is a solid dark card, no glass behind it
                .background(PANEL_SURFACE)
                .border(1.dp, PicoTheme.colorScheme.dividerLine, shape)
                .padding(horizontal = 56.dp, vertical = 52.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        content = content,
    )
}

/** A small monospaced, uppercase label above the title, led by the iridescent dot. */
@Composable
internal fun PanelEyebrow(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(EYEBROW_DOT_BRUSH))
        Spacer(Modifier.width(10.dp))
        Text(
            text = text.uppercase(),
            style =
                PicoTheme.typography.labelMedium.copy(
                    fontFamily = uiFontFamily(PANEL_MONO_FONT),
                    letterSpacing = 1.5.sp,
                ),
            color = PicoTheme.colorScheme.labelSecondary,
        )
    }
}

/** A panel's heading. */
@Composable
internal fun PanelTitle(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.displayMedium.copy(fontWeight = FontWeight.Medium),
        color = PicoTheme.colorScheme.labelPrimary,
    )
}

/** A paragraph under the title. */
@Composable
internal fun PanelBody(text: String) {
    Text(
        text = text,
        modifier = Modifier.widthIn(max = PANEL_BODY_MAX_WIDTH),
        style = PicoTheme.typography.bodyLargeMultiline,
        color = PicoTheme.colorScheme.labelSecondary,
    )
}

/** A quiet note, e.g. next to a button. */
@Composable
internal fun PanelHint(text: String) {
    Text(
        text = text,
        style = PicoTheme.typography.bodyMedium,
        color = PicoTheme.colorScheme.labelTertiary,
    )
}

// ---------------------------------------------------------------------------------------------
// Cards
// ---------------------------------------------------------------------------------------------

/** Depth and shape of an [InfoCard]; [cardDecoration] adds fill and border. */
private fun Modifier.floatingCard(): Modifier {
    val shape = RoundedCornerShape(PANEL_CARD_CORNER_RADIUS)
    return this.offset(z = FLOATING_CARD_Z_OFFSET).clip(shape)
}

@Composable
private fun Modifier.cardDecoration(): Modifier {
    val shape = RoundedCornerShape(PANEL_CARD_CORNER_RADIUS)
    return this.background(CARD_SURFACE).border(1.dp, PicoTheme.colorScheme.dividerLine, shape)
}

/** A row of [InfoCard]s, all the same height. */
@Composable
internal fun InfoCardRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        content = content,
    )
}

/**
 * A numbered, non-tappable card: icon tile and number on top, then title and text. Shares the
 * row's width with its siblings.
 */
@Composable
internal fun RowScope.InfoCard(number: String, icon: Painter, title: String, body: String) {
    Column(
        modifier =
            Modifier.weight(1f)
                .fillMaxHeight()
                .floatingCard()
                .cardDecoration()
                .padding(26.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon)
            Spacer(Modifier.weight(1f))
            Text(
                text = number,
                style = PicoTheme.typography.labelMedium.copy(fontFamily = PANEL_MONO_FONT),
                color = PicoTheme.colorScheme.labelTertiary,
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(
            text = title,
            style = PicoTheme.typography.titleMedium,
            color = PicoTheme.colorScheme.labelPrimary,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = PicoTheme.typography.bodyMediumMultiline,
            color = PicoTheme.colorScheme.labelSecondary,
        )
    }
}

/** A line glyph on a rounded tile. */
@Composable
private fun IconTile(icon: Painter) {
    Box(
        modifier =
            Modifier.size(ICON_TILE_SIZE)
                .clip(RoundedCornerShape(ICON_TILE_CORNER_RADIUS))
                .background(ICON_TILE_SURFACE),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(PANEL_ICON_SIZE),
            tint = PicoTheme.colorScheme.labelPrimary,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Actions
// ---------------------------------------------------------------------------------------------

/**
 * The bottom row of a panel: the main action and an optional note beside it, and [trailing]
 * secondary actions pushed to the far end.
 */
@Composable
internal fun PanelActionRow(
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The main action and its note take what the trailing buttons leave, so a long note wraps
        // instead of squeezing them.
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = trailing,
        )
    }
}

/**
 * A pill button that floats in front of the panel like the cards do: light for the primary action,
 * dark ([secondary]) for the one beside it. Both have the same height, so they line up.
 */
@Composable
internal fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    secondary: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val content = if (secondary) PicoTheme.colorScheme.labelPrimary else PILL_CONTENT
    Row(
        modifier =
            modifier
                .offset(z = FLOATING_CARD_Z_OFFSET)
                .clip(CircleShape)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .then(
                    if (secondary) {
                        Modifier.background(TOOLBAR_BUTTON_SURFACE)
                            .border(1.dp, TOOLBAR_BUTTON_BORDER, CircleShape)
                    } else {
                        Modifier.background(PILL_SURFACE)
                    }
                )
                .padding(horizontal = 36.dp, vertical = 22.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                painter = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = content,
            )
            Spacer(Modifier.width(14.dp))
        }
        Text(
            text = label,
            style = PicoTheme.typography.titleSmall,
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * A quiet secondary action for a panel's [PanelActionRow]: no fill, a small icon and a secondary
 * label, so it never outweighs the [PillButton] it sits next to. A fill shows only on hover.
 * [labelFont] overrides the label's font (the language switch, whose label is in the other
 * language); [contentDescription] replaces the label for accessibility.
 */
@Composable
internal fun PanelTextButton(
    label: String,
    icon: Painter,
    onClick: () -> Unit,
    labelFont: FontFamily? = null,
    contentDescription: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier =
            Modifier.clip(CircleShape)
                .spatialHoverEffect()
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Button,
                    onClick = onClick,
                )
                .controllerHapticFeedback(interactionSource = interactionSource)
                .then(
                    if (contentDescription == null) Modifier
                    else Modifier.semantics { this.contentDescription = contentDescription }
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = PicoTheme.colorScheme.labelSecondary,
        )
        Spacer(Modifier.width(10.dp))
        val style = PicoTheme.typography.bodyMedium
        Text(
            text = label,
            style = style.copy(fontFamily = labelFont ?: style.fontFamily),
            color = PicoTheme.colorScheme.labelSecondary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The language switch as a [PanelTextButton]; see [ToolbarLanguageButton] for the label font. */
@Composable
internal fun PanelLanguageButton(label: String, contentDescription: String, onClick: () -> Unit) {
    PanelTextButton(
        label = label,
        icon = painterResource(R.drawable.ic_language),
        onClick = onClick,
        labelFont = NotoSansScFontFamily,
        contentDescription = contentDescription,
    )
}

/**
 * The bottom row of a confirmation: a [secondary][PillButton] choice and the primary one, side by
 * side and equally wide, across the whole panel.
 */
@Composable
internal fun PanelChoiceRow(
    secondaryLabel: String,
    secondaryIcon: Painter,
    onSecondary: () -> Unit,
    primaryLabel: String,
    primaryIcon: Painter,
    onPrimary: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PillButton(
            label = secondaryLabel,
            onClick = onSecondary,
            modifier = Modifier.weight(1f),
            icon = secondaryIcon,
            secondary = true,
        )
        PillButton(
            label = primaryLabel,
            onClick = onPrimary,
            modifier = Modifier.weight(1f),
            icon = primaryIcon,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Toolbar
// ---------------------------------------------------------------------------------------------

internal val TOOLBAR_SURFACE = Color(0xFF1B1B1E) // toolbar capsule
internal val TOOLBAR_BUTTON_SURFACE = Color(0xFF2A2A2E) // toolbar button
internal val TOOLBAR_BUTTON_BORDER = Color(0x1FFFFFFF) // button rim
/**
 * Overall size of the Settings toolbar — every measure below and its text scale with it. The
 * toolbar is ~400 × 96 dp at 1.0.
 */
private const val TOOLBAR_SCALE = 1.2f

private fun tb(value: Number): Dp = (value.toFloat() * TOOLBAR_SCALE).dp

internal val TOOLBAR_BUTTON_HEIGHT = tb(72)
internal val TOOLBAR_ICON_SIZE = tb(28)

/** A capsule holding a row of toolbar buttons, e.g. Settings. */
@Composable
internal fun ToolbarSurface(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier =
            modifier
                .clip(CircleShape)
                // Opaque on purpose: the design is a solid dark capsule, no glass behind it
                .background(TOOLBAR_SURFACE)
                .border(1.dp, PicoTheme.colorScheme.dividerLine, CircleShape)
                .padding(tb(12)),
        horizontalArrangement = Arrangement.spacedBy(tb(12)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A round, icon-only toolbar button. */
@Composable
internal fun ToolbarIconButton(
    icon: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = Modifier.size(TOOLBAR_BUTTON_HEIGHT).then(modifier).toolbarButton(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(TOOLBAR_ICON_SIZE),
            tint = PicoTheme.colorScheme.labelPrimary,
        )
    }
}

/**
 * The language switch: a [ToolbarButton] whose label names the language it switches *to*, written
 * in that language ("中文" / "English"). That label is in the other language from the rest of the UI,
 * so it always uses Noto Sans SC, which has both Chinese and Latin glyphs.
 */
@Composable
internal fun ToolbarLanguageButton(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolbarButton(
        label = label,
        icon = painterResource(R.drawable.ic_language),
        onClick = onClick,
        modifier = modifier,
        labelFont = NotoSansScFontFamily,
        contentDescription = contentDescription,
    )
}

/**
 * A pill toolbar button with an icon and a label. [contentDescription], when given, replaces the
 * label for accessibility — for a label that doesn't say enough on its own.
 */
@Composable
internal fun ToolbarButton(
    label: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    labelFont: FontFamily? = null,
    contentDescription: String? = null,
) {
    Row(
        modifier =
            Modifier.height(TOOLBAR_BUTTON_HEIGHT)
                .then(modifier)
                .then(
                    if (contentDescription == null) Modifier
                    else Modifier.semantics { this.contentDescription = contentDescription }
                )
                .toolbarButton(onClick)
                .padding(horizontal = tb(40)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            modifier = Modifier.size(TOOLBAR_ICON_SIZE),
            tint = PicoTheme.colorScheme.labelPrimary,
        )
        Spacer(Modifier.width(tb(16)))
        val style = PicoTheme.typography.titleMedium
        Text(
            text = label,
            style =
                style.copy(
                    fontSize = style.fontSize * TOOLBAR_SCALE,
                    fontFamily = labelFont ?: style.fontFamily,
                ),
            color = PicoTheme.colorScheme.labelPrimary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** The floating, tappable capsule both toolbar buttons share. */
@Composable
private fun Modifier.toolbarButton(onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this.offset(z = FLOATING_CARD_Z_OFFSET)
        .clip(CircleShape)
        .spatialHoverEffect()
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            role = Role.Button,
            onClick = onClick,
        )
        .controllerHapticFeedback(interactionSource = interactionSource)
        .background(TOOLBAR_BUTTON_SURFACE)
        .border(1.dp, TOOLBAR_BUTTON_BORDER, CircleShape)
}

// ---------------------------------------------------------------------------------------------
// Object controller
// ---------------------------------------------------------------------------------------------

/**
 * Design px → dp. One factor for the whole controller, so its size is tuned in one place: 20%
 * smaller than the instructions panel's ratio (1280 px → 880 dp = 0.6875).
 */
private const val DESIGN_PX = 0.55f

private fun px(value: Number): Dp = (value.toFloat() * DESIGN_PX).dp

private fun pxSp(value: Number) = (value.toFloat() * DESIGN_PX).sp

internal val SSP_INK = Color(0xFF0A0A0D) // Ink
internal val SSP_TEXT = Color(0xFFF4F4F6) // Text
private val SSP_SURFACE = Color(0xEB16161C) // Surface #16161C · 92%
private val SSP_STROKE = Color(0x1FFFFFFF) // Stroke #FFFFFF · 12%

/** The spectral accent — "sound is ON" — with the design's stops. */
private val SSP_SPECTRUM_STOPS =
    arrayOf(
        0.14286f to Color(0xFFFFB547), // spectrum
        0.32143f to Color(0xFFB6F36B), // spectrum
        0.5f to Color(0xFFC9F7EA), // spectrum
        0.67857f to Color(0xFFB9A6FF), // spectrum
        0.85714f to Color(0xFFFF8FC7), // spectrum
    )

/** Diagonal, top-left → bottom-right, like the design's 133–135° gradients. */
private val SSP_SPECTRUM =
    Brush.linearGradient(*SSP_SPECTRUM_STOPS, start = Offset.Zero, end = Offset.Infinite)

/** The 7% top sheen over the surface. */
private val SSP_SHEEN =
    Brush.verticalGradient(
        0f to Color(0x12FFFFFF), // sheen white · 7%
        0.5f to Color(0x00FFFFFF), // sheen white · 0%
    )

/** Volume meter bar colours, step 1 → 8, and the unlit bar. */
private val SSP_METER_COLORS =
    listOf(
        Color(0xFFFFB547), // meter bar 1
        Color(0xFFD5D85C), // meter bar 2
        Color(0xFFB9F47D), // meter bar 3
        Color(0xFFC4F6C6), // meter bar 4
        Color(0xFFC4E0F0), // meter bar 5
        Color(0xFFBBB2FC), // meter bar 6
        Color(0xFFD79CE7), // meter bar 7
        Color(0xFFFF8FC7), // meter bar 8
    )
private val SSP_METER_UNLIT = Color(0x24FFFFFF) // meter unlit · 14%

/** Mini-waveform bar heights (design px) of the five sound chips. */
private val SOUND_CHIP_WAVEFORMS =
    listOf(
        listOf(10, 20, 30, 20, 10),
        listOf(30, 10, 30, 10, 30),
        listOf(8, 14, 22, 30, 36),
        listOf(30, 32, 34, 32, 30), // 4 · Drone
        listOf(14, 28, 14, 28, 14),
        listOf(34, 8, 20, 8, 28), // 6 · Wood
        listOf(22, 10, 22, 10, 22), // 7 · Arp
        listOf(28, 12, 36, 10, 22), // 8 · Kalimba
        listOf(8, 8, 26, 8, 8), // 9 · Drops
        listOf(32, 6, 32, 6, 32), // 10 · Bass
    )

/** Sound chips per row: five, as in the design; more sounds wrap to a second row. */
private const val SOUND_CHIPS_PER_ROW = 5

/** A sound chip's width (px), as in the design. */
private const val SOUND_CHIP_WIDTH = 104

/** Disabled controls (object off) fade to this — 35% for buttons, 30% for the meter. */
private const val SSP_DISABLED_ALPHA = 0.35f
private const val SSP_METER_DISABLED_ALPHA = 0.30f

private fun Modifier.sspSurface(shape: Shape): Modifier =
    this.clip(shape)
        // Opaque on purpose: the design is 92% solid glass with a baked sheen, no blur
        .background(SSP_SURFACE)
        .background(SSP_SHEEN)
        .border(px(2), SSP_STROKE, shape)

/**
 * The tappable recipe every controller button shares: depth, shape, hover, press glow, haptics.
 * A disabled button keeps its look at [SSP_DISABLED_ALPHA] and ignores taps.
 */
@Composable
private fun Modifier.sspButton(shape: Shape, enabled: Boolean, onClick: () -> Unit): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this.offset(z = FLOATING_CARD_Z_OFFSET)
        .alpha(if (enabled) 1f else SSP_DISABLED_ALPHA)
        .clip(shape)
        .spatialHoverEffect(enabled = enabled)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
        )
        .controllerHapticFeedback(interactionSource = interactionSource)
}

private val SSP_CAPTION =
    TextStyle(fontFamily = GeistMonoFontFamily, fontWeight = FontWeight.Medium, fontSize = pxSp(22))

/** The per-object panel: sound picker on top, power and volume below. */
@Composable
internal fun ObjectControllerSurface(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier =
            Modifier.sspSurface(RoundedCornerShape(px(60)))
                // Roomier than the design's 24/28/20 px, so the chips don't crowd the corners.
                .padding(horizontal = px(44), vertical = px(40)),
        verticalArrangement = Arrangement.spacedBy(px(20)),
        content = content,
    )
}

/**
 * A group's title ("TONES", "BEATS") on the left, the selected sound ("3 / 10") on the right — empty
 * when the selection is in the other group. With the object off the value dims like the disabled
 * controls below it.
 */
@Composable
internal fun ControllerHeader(label: String, value: String, enabled: Boolean) {
    Row(
        modifier = Modifier.width(px(608)),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label.uppercase(),
            style =
                SSP_CAPTION.copy(
                    fontFamily = uiFontFamily(GeistMonoFontFamily),
                    letterSpacing = pxSp(2.2),
                ),
            color = SSP_TEXT.copy(alpha = 0.5f),
        )
        Text(
            text = value,
            modifier = Modifier.alpha(if (enabled) 1f else SSP_DISABLED_ALPHA),
            style = SSP_CAPTION.copy(letterSpacing = pxSp(1.32)),
            color = SSP_TEXT.copy(alpha = 0.85f),
        )
    }
}

/** The row of five [SoundChip]s. */
@Composable
internal fun SoundChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.width(px(608)),
        horizontalArrangement = Arrangement.SpaceBetween,
        content = content,
    )
}

/**
 * [count] sound chips in rows of [SOUND_CHIPS_PER_ROW]; [chip] draws the chip for a 0-based index.
 * A short last row keeps the same chip spacing as the full ones.
 */
@Composable
internal fun SoundChipGrid(count: Int, chip: @Composable (index: Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(px(12))) {
        (0 until count).chunked(SOUND_CHIPS_PER_ROW).forEach { row ->
            SoundChipRow {
                row.forEach { chip(it) }
                repeat(SOUND_CHIPS_PER_ROW - row.size) { Spacer(Modifier.width(px(SOUND_CHIP_WIDTH))) }
            }
        }
    }
}

/**
 * One of an object's sounds: its own mini-waveform plus its number. Selected = spectral fill
 * with dark ink. [index] is 0-based; the chip shows `index + 1`.
 */
@Composable
internal fun SoundChip(index: Int, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(px(32))
    val ink = if (selected) SSP_INK else SSP_TEXT.copy(alpha = 0.7f)
    Column(
        modifier =
            Modifier.size(px(SOUND_CHIP_WIDTH), px(112))
                .sspButton(shape, enabled, onClick)
                .then(
                    if (selected) Modifier.background(SSP_SPECTRUM)
                    else
                        Modifier.background(Color(0x0DFFFFFF)) // chip · 5%
                            .border(px(2), SSP_STROKE, shape)
                ),
        verticalArrangement = Arrangement.spacedBy(px(10), Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.height(px(36)),
            horizontalArrangement = Arrangement.spacedBy(px(5)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SOUND_CHIP_WAVEFORMS[index].forEach { h ->
                Box(Modifier.size(px(6), px(h)).clip(RoundedCornerShape(px(3))).background(ink))
            }
        }
        Text(
            text = "${index + 1}",
            style = SSP_CAPTION,
            color = if (selected) SSP_INK.copy(alpha = 0.85f) else SSP_TEXT.copy(alpha = 0.5f),
        )
    }
}

/** The full-width hairline between the sound picker and the controls. */
@Composable
internal fun ControllerDivider() {
    Box(Modifier.size(px(608), px(2)).background(Color(0x1AFFFFFF))) // divider · 10%
}

/** Power, volume − / meter / + — the bottom row. */
@Composable
internal fun ControllerControlsRow(content: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(px(24)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * Sound on/off. On = spectral fill, dark icon. Off = hollow glass and a dim icon — dimmed below
 * 50% on purpose, so off reads as off.
 */
@Composable
internal fun PowerToggle(isOn: Boolean, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier =
            Modifier.size(px(112))
                .sspButton(CircleShape, enabled = true, onClick = onClick)
                .then(
                    if (isOn) Modifier.background(SSP_SPECTRUM)
                    else
                        Modifier.background(Color(0x0DFFFFFF)) // power off · 5%
                            .border(px(2), Color(0x2EFFFFFF), CircleShape) // power off rim · 18%
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ssp_power),
            contentDescription = contentDescription,
            modifier = Modifier.size(px(48)),
            tint = if (isOn) SSP_INK else SSP_TEXT.copy(alpha = 0.35f),
        )
    }
}

/** The short vertical hairline after the power toggle. */
@Composable
internal fun ControllerVerticalDivider() {
    Box(Modifier.size(px(2), px(72)).background(Color(0x1FFFFFFF))) // divider · 12%
}

/** Round 96 px glass button for a single icon (volume − / +). */
@Composable
internal fun RoundIconButton(
    icon: Painter,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier.size(px(96))
                .sspButton(CircleShape, enabled, onClick)
                .background(Color(0x14FFFFFF)) // icon button · 8%
                .border(px(2), Color(0x24FFFFFF), CircleShape), // icon button rim · 14%
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(px(44)),
            tint = SSP_TEXT,
        )
    }
}

/** Eight bars, growing; bars up to [level] lit in the spectrum, the rest unlit. */
@Composable
internal fun VolumeMeter(level: Int, enabled: Boolean) {
    Row(
        modifier = Modifier.alpha(if (enabled) 1f else SSP_METER_DISABLED_ALPHA),
        horizontalArrangement = Arrangement.spacedBy(px(10)),
        verticalAlignment = Alignment.Bottom,
    ) {
        SSP_METER_COLORS.forEachIndexed { i, color ->
            Box(
                Modifier.size(px(16), px(32 + 8 * i))
                    .clip(RoundedCornerShape(px(8)))
                    .background(if (i < level) color else SSP_METER_UNLIT)
            )
        }
    }
}

/** What the controller collapses to while its object is grabbed: "Moving · Release to place". */
@Composable
internal fun MovingChip(label: String, hint: String) {
    Row(
        modifier =
            Modifier.height(px(104))
                .sspSurface(RoundedCornerShape(px(52)))
                .padding(start = px(32), end = px(40)),
        horizontalArrangement = Arrangement.spacedBy(px(16)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ssp_move),
            contentDescription = null,
            modifier = Modifier.size(px(40)),
            tint = SSP_TEXT,
        )
        val body = TextStyle(fontFamily = uiFontFamily(GeistFontFamily), fontSize = pxSp(32))
        Text(label, style = body.copy(fontWeight = FontWeight.Medium), color = SSP_TEXT)
        Text("·", style = body, color = SSP_TEXT.copy(alpha = 0.3f))
        Text(hint, style = body, color = SSP_TEXT.copy(alpha = 0.55f))
    }
}
