package com.xnotes.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.core.model.Rgba
import com.xnotes.core.tools.Tool
import com.xnotes.core.tools.ToolConversions
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

/**
 * One pinned pen: a stroke tool carrying its own colour and width, held apart from the toolbar's ink
 * so a fat black pen and a thin blue one can sit side by side without touching the swatches.
 */
internal data class PinnedPen(
    val tool: Tool,
    val color: Rgba,
    val width: Double,
    val stabilize: Boolean,
)

/** Pins, in memory and mirrored to a small preference file so they survive a restart. */
internal val pinnedPens = mutableStateListOf<PinnedPen>()

private const val PREFS_NAME = "pinned_pens"
private const val PREFS_KEY = "pins"

private fun pinsPrefs(ctx: Context) = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

private fun savePins(ctx: Context) {
    val text = pinnedPens.joinToString("\n") {
        "${it.tool.name}|${it.color.toArgb()}|${it.width}|${if (it.stabilize) 1 else 0}"
    }
    pinsPrefs(ctx).edit().putString(PREFS_KEY, text).apply()
}

private fun loadPins(ctx: Context) {
    val raw = pinsPrefs(ctx).getString(PREFS_KEY, null) ?: return
    val read = raw.split("\n").mapNotNull { line ->
        val f = line.split("|")
        if (f.size < 4) return@mapNotNull null
        val tool = Tool.values().firstOrNull { it.name == f[0] } ?: return@mapNotNull null
        val argb = f[1].toIntOrNull() ?: return@mapNotNull null
        val w = f[2].toDoubleOrNull() ?: return@mapNotNull null
        PinnedPen(
            tool,
            Rgba((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, (argb ushr 24) and 0xFF),
            w,
            f[3] == "1",
        )
    }
    pinnedPens.clear()
    pinnedPens.addAll(read)
}

@Composable
private fun strokeIcon(tool: Tool): ImageVector? = when (tool) {
    Tool.PEN -> ImageVector.vectorResource(R.drawable.ic_stroke_regular)
    Tool.DASHED -> ImageVector.vectorResource(R.drawable.ic_stroke_dashed)
    Tool.CALLIGRAPHY -> ImageVector.vectorResource(R.drawable.ic_stroke_calligraphy)
    Tool.SPEED -> ImageVector.vectorResource(R.drawable.ic_stroke_speed)
    Tool.TAPER -> ImageVector.vectorResource(R.drawable.ic_stroke_taper)
    Tool.HIGHLIGHTER -> ImageVector.vectorResource(R.drawable.ic_stroke_highlighter)
    else -> XnotesIcons.eraser
}

/** Arm a pin: its tool, its ink, its own width and stabilisation. */
internal fun applyPin(editor: InfiniteEditor, pin: PinnedPen) {
    editor.armTool(pin.tool)
    editor.armInkColor(pin.color)
    val base = editor.toolConfig(pin.tool)
    editor.updateToolConfig(
        pin.tool,
        base.copy(
            baseWidth = ToolConversions.snapWidth(pin.tool, pin.width),
            stabilize = pin.stabilize,
        ),
    )
}

/** Pins the armed stroke tool with the ink and width it has right now; pressing it again drops it. */
@Composable
internal fun PinCurrentButton(editor: InfiniteEditor) {
    val palette = LocalPalette.current
    val ctx = LocalContext.current
    val tool = editor.tool
    if (!tool.isStroke) return
    val cfg = editor.toolConfig(tool)
    val ink = cfg.colorOverride ?: editor.inkColor
    val already = pinnedPens.any {
        it.tool == tool && it.color == ink && it.width == cfg.baseWidth && it.stabilize == cfg.stabilize
    }
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                val at = pinnedPens.indexOfFirst {
                    it.tool == tool && it.color == ink && it.width == cfg.baseWidth && it.stabilize == cfg.stabilize
                }
                if (at >= 0) pinnedPens.removeAt(at)
                else pinnedPens.add(PinnedPen(tool, ink, cfg.baseWidth, cfg.stabilize))
                savePins(ctx)
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            if (already) "•" else "＋",
            color = if (already) palette.accent.toComposeColor() else palette.text.toComposeColor(),
            fontSize = 18.sp,
        )
    }
}

/**
 * The pinned pens: its own short pill beside the bar. The first tap selects a pen, the second opens
 * a small panel for it, so a pinned pen is tuned without leaving it.
 */
@Composable
internal fun PinnedPensCluster(editor: InfiniteEditor) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { if (pinnedPens.isEmpty()) loadPins(ctx) }
    if (pinnedPens.isEmpty()) return
    val palette = LocalPalette.current
    var armed by remember { mutableStateOf(-1) }
    var open by remember { mutableStateOf(-1) }
    val pill = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .padding(horizontal = 6.dp)
            .clip(pill)
            .background(palette.panel.toComposeColor().copy(alpha = 0.9f))
            .border(1.dp, palette.border.toComposeColor().copy(alpha = 0.7f), pill)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        pinnedPens.forEachIndexed { index, pin ->
            val icon = strokeIcon(pin.tool)
            if (icon != null) {
                val selected = armed == index
                Box {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (selected) palette.border.toComposeColor().copy(alpha = 0.35f)
                                else palette.panel.toComposeColor().copy(alpha = 0f)
                            )
                            .clickable {
                                applyPin(editor, pin)
                                if (armed == index) open = index else armed = index
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            icon,
                            contentDescription = stringResource(pin.tool.labelRes),
                            tint = palette.text.toComposeColor(),
                            modifier = Modifier.size(21.dp),
                        )
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .padding(2.dp)
                                .size(pinDot(pin.width))
                                .clip(CircleShape)
                                .background(pin.color.toComposeColor())
                                .border(1.dp, palette.panel.toComposeColor(), CircleShape),
                        )
                    }
                    DropdownMenu(expanded = open == index, onDismissRequest = { open = -1 }) {
                        PinnedPenPanel(editor, index) { open = -1 }
                    }
                }
            }
        }
    }
}

/** A dot that grows with the pen, so two pins of one tool differ by size as well as hue. */
private fun pinDot(width: Double) = (6.0 + width * 0.35).coerceIn(7.0, 14.0).dp

/** Size, stability and colour: the three things worth changing on a pen that is already pinned. */
@Composable
private fun PinnedPenPanel(editor: InfiniteEditor, index: Int, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    val ctx = LocalContext.current
    val pin = pinnedPens.getOrNull(index) ?: return
    var width by remember(index) { mutableStateOf(pin.width.toFloat()) }
    var steady by remember(index) { mutableStateOf(pin.stabilize) }
    fun store(next: PinnedPen) {
        if (index !in pinnedPens.indices) return
        pinnedPens[index] = next
        applyPin(editor, next)
        savePins(ctx)
    }
    Column(Modifier.width(230.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(
            stringResource(pin.tool.labelRes) + " · ryz",
            color = palette.text.toComposeColor(),
            fontSize = 14.sp,
        )
        Spacer(Modifier.size(8.dp))
        val stops = ToolConversions.widthStops(ToolConversions.widthRange(pin.tool))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.caption_width),
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                modifier = Modifier.width(72.dp),
            )
            Slider(
                value = width,
                onValueChange = {
                    width = it
                    store(pinnedPens[index].copy(width = ToolConversions.snapWidth(pin.tool, it.toDouble())))
                },
                valueRange = stops.first().toFloat()..stops.last().toFloat(),
                modifier = Modifier.weight(1f),
            )
            Text(
                if (width % 1f == 0f) width.toInt().toString() else "%.1f".format(width),
                color = palette.text.toComposeColor(),
                fontSize = 12.sp,
                modifier = Modifier.width(30.dp),
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.caption_stabilization),
                color = palette.textDim.toComposeColor(),
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = steady, onCheckedChange = { steady = it; store(pinnedPens[index].copy(stabilize = it)) })
        }
        Spacer(Modifier.size(6.dp))
        Text(stringResource(R.string.caption_colour), color = palette.textDim.toComposeColor(), fontSize = 12.sp)
        Spacer(Modifier.size(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            editor.hostToolbarColors.take(editor.hostToolbarColorCount).forEach { c ->
                val on = c == pin.color
                Box(
                    Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(c.toComposeColor())
                        .border(
                            if (on) 2.dp else 1.dp,
                            if (on) palette.text.toComposeColor() else palette.border.toComposeColor(),
                            CircleShape,
                        )
                        .clickable { store(pinnedPens[index].copy(color = c)) },
                )
            }
        }
        Spacer(Modifier.size(6.dp))
        Text(
            stringResource(R.string.done),
            color = palette.accent.toComposeColor(),
            fontSize = 13.sp,
            modifier = Modifier.clickable { onDismiss() }.padding(vertical = 6.dp),
        )
    }
}
