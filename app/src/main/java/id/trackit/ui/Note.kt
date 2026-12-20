package id.trackit.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.trackit.core.Direction
import kotlin.math.PI
import kotlin.math.sin

/** Rupiah notes by the colour everyone in Indonesia knows them by. Largest first. */
internal enum class Note(val value: Long) {
    Rp100K(100_000), Rp50K(50_000), Rp20K(20_000), Rp10K(10_000), Rp5K(5_000), Rp2K(2_000), Rp1K(1_000);

    companion object {
        /** The largest note that fits into [amountIdr], or null below Rp1.000. */
        fun of(amountIdr: Long): Note? = entries.firstOrNull { it.value <= amountIdr }
    }
}

/**
 * An abstract banknote in the colour of the amount. Solid for money out, outlined for money in, dashed and neutral
 * when the amount or direction is unknown. Decorative: the amount beside it carries the meaning.
 */
@Composable
internal fun NoteMark(
    amountIdr: Long?,
    direction: Direction?,
    modifier: Modifier = Modifier,
    corner: Dp = 3.dp,
    onInk: Boolean = false,
) {
    val palette = MaterialTheme.trackit
    val neutral = if (onInk) palette.onInkMuted else MaterialTheme.colorScheme.outline
    val note = amountIdr?.let(Note::of)
    val color = note?.let { (if (onInk) palette.notesOnInk else palette.notes)[it] } ?: neutral
    val solid = direction == Direction.OUT && amountIdr != null
    val line = if (solid) (if (onInk) Color(0xFF10141F) else palette.onNote).copy(alpha = 0.42f) else color.copy(alpha = 0.6f)
    Spacer(
        modifier.drawWithCache {
            val radius = CornerRadius(corner.toPx())
            val hair = (size.height * 0.035f).coerceIn(0.75.dp.toPx(), 1.5.dp.toPx())
            val edge = 1.25.dp.toPx()
            val outline = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), radius)) }
            val unknown = direction == null || amountIdr == null
            onDrawBehind {
                if (solid) drawPath(outline, color)
                if (!unknown) {
                    clipPath(outline) {
                        // Overlapping tilted ellipses: the simplest form of a banknote's guilloche rosette.
                        val oval = Size(size.width * 0.54f, size.height * 0.62f)
                        val count = if (size.width > 120.dp.toPx()) 15 else 6
                        repeat(count) { i ->
                            val x = size.width * (0.27f + 0.46f * i / (count - 1))
                            val center = Offset(x, size.height / 2)
                            rotate(-24f, center) {
                                drawOval(line, center - Offset(oval.width / 2, oval.height / 2), oval, style = Stroke(hair))
                            }
                        }
                    }
                }
                if (!solid) {
                    val dash = if (unknown) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.5.dp.toPx())) else null
                    drawRoundRect(
                        color, Offset(edge / 2, edge / 2), Size(size.width - edge, size.height - edge), radius,
                        style = Stroke(edge, pathEffect = dash),
                    )
                }
            }
        },
    )
}

/** Bands of interlaced waves, like the fine background print of a banknote. Draw it behind content on ink. */
internal fun Modifier.securityPrint(color: Color, strands: Int = 18): Modifier = drawWithCache {
    val hair = Stroke(0.8.dp.toPx())
    val step = 4.dp.toPx()
    val paths = List(strands) { strand ->
        Path().apply {
            val phase = strand * 2 * PI / strands
            var x = -step
            while (x <= size.width + step) {
                val t = x / size.width
                // The envelope swells and narrows across the width, which is what makes the strands weave.
                val envelope = size.height * (0.10 + 0.26 * sin(PI * (t * 1.4 + 0.1)).let { it * it })
                val y = size.height * (0.62 - 0.22 * t) + envelope * sin(t * 2 * PI * 1.5 + phase)
                if (x < 0) moveTo(x, y.toFloat()) else lineTo(x, y.toFloat())
                x += step
            }
        }
    }
    onDrawBehind { paths.forEach { drawPath(it, color, style = hair) } }
}
