package com.xnotes.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import kotlin.math.roundToInt

/**
 * One pinned pen: a stroke tool with its own colour and width, held apart from the toolbar's ink.
 * Two pins of the same pen are allowed as long as they differ, so a fat black pen and a thin blue
 * one can sit side by side without changing the swatches.
 */
internal data class PinnedPen(
    val tool: Tool,
    val color: Rgba,
    val width: Double,
    val stabilize: Boolean,
)

/** Pins for this run. Held in memory so the bar keeps its pens while moving between notes. */
internal val pinnedPens = mutableStateListOf<PinnedPen>()

@Composable
private fun strokeIcon(tool: Tool): ImageVector? = when (tool) {
    Tool.PEN -> ImageVector.vectorResource(R.drawable.ic_stroke_regular)
    Tool.DASHED -> ImageVector.vectorResource(R.drawable.ic_stroke_dashed)
    Tool.CALLIGRAPHY -> ImageVector.vectorResource(R.drawable.ic_stroke_calligraphy)
    Tool.SPEED -> ImageVector.vectorResource(R.drawable.ic_stroke_speed)
    Tool.TAPER -> ImageVector.vectorResource(R.drawable.ic_stroke_taper)
    Tool.HIGHLIGHTER -> ImageVector.vectorResource(R.drawable.ic_stroke_highlighter)
    Tool.ERASER -> XnotesIcons.eraser
    else -> null
}

/** Arm a pin: its tool, its ink, and its own width and stabilisation. */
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

/** The pin button: pins the armed stroke tool with the ink and width it has right now. */
@Composable
internal fun PinCurrentButton(editor: InfiniteEditor) {
    val palette = LocalPalette.current
    val tool = editor.tool
    if (!tool.isStroke) return
    val already = pinnedPens.any { it.tool == tool }
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                val cfg = editor.toolConfig(tool)
                val ink = cfg.colorOverride ?: editor.inkColor
                val pin = PinnedPen(tool, ink, cfg.baseWidth, cfg.stabilize)
                val same = pinnedPens.indexOfFirst {
                    it.tool == pin.tool && it.color == pin.color && it.width == pin.width && it.stabilize == pin.stabilize
                }
                if (same >= 0) pinnedPens.removeAt(same) else pinnedPens.add(pin)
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
 * The pinned pens: a short column beside the bar. The first tap selects a pen, the second opens a
 * small panel with just its size and stability, so a pinned pen can be tuned without leaving it.
 */
@Composable
internal fun PinnedPensCluster(editor: InfiniteEditor) {
    if (pinnedPens.isEmpty()) return
    val palette = LocalPalette.current
    var armed by remember { mutableStateOf(-1) }
    var open by remember { mutableStateOf(-1) }
    Column(
        Modifier.padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        pinnedPens.forEachIndexed { index, pin ->
            val icon = strokeIcon(pin.tool) ?: return@forEachIndexed
            val selected = armed == index
            Box {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) palette.border.toComposeColor().copy(alpha = 0.35f) else palette.panel.toComposeColor().copy(alpha = 0f))
                        .border(
                            1.dp,
                            if (selected) palette.accent.toComposeColor() else palette.border.toComposeColor().copy(alpha = 0.5f),
                            RoundedCornerShape(12.dp),
                        )
                        .clickable {
                            if (armed == index) {
                                applyPin(editor, pin)
                                open = index
                            } else {
                                applyPin(editor, pin)
                                armed = index
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        icon,
                        contentDescription = stringResource(pin.tool.labelRes),
                        tint = palette.text.toComposeColor(),
                        modifier = Modifier.size(22.dp),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(pinDot(pin.width))
                            .clip(CircleShape)
                            .background(pin.color.toComposeColor())
                            .border(1.dp, palette.panel.toComposeColor(), CircleShape),
                    )
                }
                DropdownMenu(expanded = open == index, onDismissRequest = { open = -1 }) {
                    PinnedPenPanel(editor, pin) { open = -1 }
                }
            }
        }
    }
}

/** A dot that grows with the pen, so two pins of one tool are tellable apart by size as well as hue. */
private fun pinDot(width: Double) = (6.0 + width * 0.55).coerceIn(7.0, 14.0).dp

/** Size and stability only: the two things worth changing on a pen that is already pinned. */
@Composable
private fun PinnedPenPanel(editor: InfiniteEditor, pin: PinnedPen, onDismiss: () -> Unit) {
    val palette = LocalPalette.current
    var width by remember { mutableStateOf(pin.width.toFloat()) }
    var steady by remember { mutableStateOf(pin.stabilize) }
    fun emit() {
        val base = editor.toolConfig(pin.tool)
        editor.updateToolConfig(
            pin.tool,
            base.copy(baseWidth = ToolConversions.snapWidth(pin.tool, width.toDouble()), stabilize = steady),
        )
        val at = pinnedPens.indexOfFirst {
            it.tool == pin.tool && it.color == pin.color && it.width == pin.width && it.stabilize == pin.stabilize
        }
        if (at >= 0) pinnedPens[at] = pinnedPens[at].copy(width = width.toDouble(), stabilize = steady)
    }
    Column(Modifier.width(220.dp).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(
            stringResource(pin.tool.labelRes),
            color = palette.text.toComposeColor(),
            fontSize = 14.sp,
        )
        Spacer(Modifier.size(8.dp))
        val range = ToolConversions.widthRange(pin.tool)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.caption_width), color = palette.textDim.toComposeColor(), fontSize = 12.sp, modifier = Modifier.width(74.dp))
            Slider(
                value = width,
                onValueChange = { width = it; emit() },
                valueRange = range.start.toFloat()..range.endInclusive.toFloat(),
                modifier = Modifier.weight(1f),
            )
            Text(width.roundToInt().toString(), color = palette.text.toComposeColor(), fontSize = 12.sp, modifier = Modifier.width(26.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.caption_stabilization), color = palette.textDim.toComposeColor(), fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = steady, onCheckedChange = { steady = it; emit() })
        }
        Spacer(Modifier.size(4.dp))
        Text(
            stringResource(R.string.done),
            color = palette.accent.toComposeColor(),
            fontSize = 13.sp,
            modifier = Modifier.clickable { onDismiss() }.padding(vertical = 6.dp),
        )
    }
}
