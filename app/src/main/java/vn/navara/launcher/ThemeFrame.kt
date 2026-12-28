package vn.navara.launcher

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.min

// ===== Khung của bốn giao diện mới cho mọi trang (thẻ, ô, nút), đúng kiểu ô trên Home =====
// SU-35: cắt chéo hai góc, ngoặc sáng ở góc. Orange: cắt chéo, vạch cam bên trái. Cyber: bát giác viền kim loại. Premium: bo tròn viền mảnh.

private fun cutOf(w: Float, h: Float, max: Float, f: Float) = min(max, min(w, h) * f)

private fun themeShape(kind: Int, density: Float): Shape = if (kind == 8) RoundedCornerShape(12.dp) else GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    if (kind == 7) {
        val c = cutOf(w, h, 10 * density, .2f)
        moveTo(c, 0f); lineTo(w - c, 0f); lineTo(w, c); lineTo(w, h - c); lineTo(w - c, h); lineTo(c, h); lineTo(0f, h - c); lineTo(0f, c)
    } else {
        val c = cutOf(w, h, (if (kind == 6) 12 else 11) * density, .25f)
        moveTo(c, 0f); lineTo(w, 0f); lineTo(w, h - c); lineTo(w - c, h); lineTo(0f, h); lineTo(0f, c)
    }
    close()
}

// highlight: màu viền khi đang chọn hoặc ô đặc biệt (null = viền thường của giao diện). border = 0 là không viền.
fun Modifier.themeFrame(t: Theme, highlight: Color?, border: Float = -1f): Modifier =
    this.drawWithContent {
        val d = density
        val shape = themeShape(t.kind, d)
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = when (outline) {
            is androidx.compose.ui.graphics.Outline.Generic -> outline.path
            is androidx.compose.ui.graphics.Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
            is androidx.compose.ui.graphics.Outline.Rectangle -> Path().apply { addRect(outline.rect) }
        }
        val alpha = t.pa.coerceAtLeast(0f)
        drawPath(path, Brush.verticalGradient(t.fill.map { it.copy(alpha = it.alpha * alpha) }))
        drawContent()
        if (border == 0f && highlight == null) return@drawWithContent
        val bw = (if (border > 0f) border else 1f) * d
        val w = size.width
        val h = size.height
        val line = highlight ?: t.line
        when (t.kind) {
            5 -> {
                drawPath(path, line, style = Stroke(if (highlight != null) 2 * d else bw))
                val c = cutOf(w, h, 11 * d, .25f)
                val col = highlight ?: t.accent
                val k = 2 * d
                drawLine(col, Offset(k / 2, min(h, c + 10 * d)), Offset(k / 2, c), k)
                drawLine(col, Offset(0f, c), Offset(c, 0f), k)
                drawLine(col, Offset(c, k / 2), Offset(min(w, c + 18 * d), k / 2), k)
                drawLine(col, Offset(w - k / 2, maxOf(0f, h - c - 10 * d)), Offset(w - k / 2, h - c), k)
                drawLine(col, Offset(w, h - c), Offset(w - c, h), k)
                drawLine(col, Offset(w - c, h - k / 2), Offset(maxOf(0f, w - c - 18 * d), h - k / 2), k)
            }
            6 -> {
                drawPath(path, line, style = Stroke(if (highlight != null) 2 * d else bw))
                val c = cutOf(w, h, 12 * d, .25f)
                val col = highlight ?: t.accent
                drawRect(col, Offset(0f, c), Size(3.5f * d, h - c))
                drawLine(col, Offset(3.5f * d, h - d), Offset(w * .55f, h - d), 1.6f * d)
            }
            7 -> {
                drawPath(path, Brush.linearGradient(listOf(Color(0xFFA8B8C5), Color(0xFF4A5865), Color(0xFF232C35), Color(0xFF6F808E))), style = Stroke(4 * d))
                drawPath(path, highlight ?: t.line, style = Stroke((if (highlight != null) 2f else 1f) * d))
            }
            else -> drawRoundRect(line, cornerRadius = CornerRadius(12 * d), style = Stroke(if (highlight != null) 2 * d else bw))
        }
    }.clip(RoundedCornerShape(0.dp))

// Nền đặc theo hình khung của giao diện (nút, ô cấp số, mục đang chọn, nút trên bản đồ)
fun Modifier.themeSurface(t: Theme, fill: Color, line: Color? = null, width: Float = 1f): Modifier = drawBehind {
    val outline = themeShape(t.kind, density).createOutline(size, layoutDirection, this)
    drawOutline(outline, fill)
    if (line != null) drawOutline(outline, line, style = Stroke(width * density))
}
