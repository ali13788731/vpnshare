package ir.mrpc.hotshare.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * The HotShare mark: two devices (nodes), a smart connecting path and a small data dot travelling on it.
 * [progress] 0..1 plays the intro: nodes appear (0-0.4), the path is drawn (0.3-0.8), the dot lands (0.8-1).
 * Geometry is the same as brand/icon.svg, the launcher icon and the Windows icon.
 */
@Composable
fun LogoGlyph(modifier: Modifier, color: Color, accent: Color = Mint, progress: Float = 1f) {
    Canvas(modifier) {
        // logo bounds in the 512 design grid: x 102..410, y 164..348
        val k = size.minDimension / 308f
        val ox = (size.width - 308f * k) / 2f
        val oy = (size.height - 184f * k) / 2f
        fun p(x: Float, y: Float) = Offset(ox + (x - 102f) * k, oy + (y - 164f) * k)
        val n1 = (progress / 0.35f).coerceIn(0f, 1f)
        val n2 = ((progress - 0.1f) / 0.3f).coerceIn(0f, 1f)
        val pathT = ((progress - 0.3f) / 0.5f).coerceIn(0f, 1f)
        val dotT = ((progress - 0.8f) / 0.2f).coerceIn(0f, 1f)

        val full = Path().apply {
            moveTo(p(196f, 300f).x, p(196f, 300f).y)
            cubicTo(p(282f, 300f).x, p(282f, 300f).y, p(230f, 212f).x, p(230f, 212f).y, p(316f, 212f).x, p(316f, 212f).y)
        }
        if (pathT > 0f) {
            val m = PathMeasure().apply { setPath(full, false) }
            val seg = Path()
            m.getSegment(0f, m.length * pathT, seg, true)
            drawPath(seg, color, style = Stroke(24f * k, cap = StrokeCap.Round))
        }
        if (n1 > 0f) drawCircle(color, 48f * k * n1, p(150f, 300f))
        if (n2 > 0f) drawCircle(color, 48f * k * n2, p(362f, 212f))
        if (dotT > 0f) {
            drawCircle(color, 25f * k * dotT, p(256f, 256f))
            drawCircle(accent, 17f * k * dotT, p(256f, 256f))
        }
    }
}
