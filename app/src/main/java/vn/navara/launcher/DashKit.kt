package vn.navara.launcher

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathParser
import kotlin.math.cos
import kotlin.math.sin

// ===== Bộ vẽ dùng chung cho Home của bốn giao diện mới (SU-35, Orange, Cyber, Clock Premium) =====
// Toạ độ theo khung thiết kế cao 384 đơn vị, rộng 640 (800×480) hoặc 682,67 (1280×720), đúng như mockup đã duyệt.

// Một thông số ở một ô: đã định dạng sẵn để vẽ
class DashMetric(
    val key: String, val label: String, val short: String, val value: String, val unit: String,
    val icon: String, val f: Float, val warn: Int,   // warn: 0 thường, 1 cảnh báo, 2 nguy cấp
    val lo: Float, val hi: Float
)

class DashData(
    val time: String, val temp: String, val weather: String, val place: String, val sunny: Boolean,
    val song: String, val artist: String, val songTime: String, val prog: Float, val playing: Boolean, val media: Boolean, val art: ImageBitmap?,
    val ok: Boolean, val rpm: Int, val rpmMax: Int, val rpmRed: Int, val shift: Boolean,
    val gear: String, val gears: Int, val heading: Int?, val headingName: String,
    val tpms: List<String>?, val tpmsLow: List<Boolean>, val tpmsUnit: String, val tpmsOff: Boolean,
    val slots: List<DashMetric?>    // null = người dùng đã ẩn thông số này
) {
    val rpmText get() = if (ok) rpm.toString() else "----"
    val headText get() = headingName + (heading?.let { " " + it.toString().padStart(3, '0') + "°" } ?: "")
    val weatherPlace get() = place + (if (weather.isNotEmpty()) " · $weather" else "")
}

// Vùng chạm: ô thông số (nhấn giữ để đổi) và ba nút nhạc
class SlotRect(val index: Int, val x: Float, val y: Float, val w: Float, val h: Float)
class MusicRect(val cx: Float, val y: Float, val gap: Float)

private val DASH_ICONS = mapOf(
    "cloud" to "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 10.91 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96z",
    "pin" to "M12 2C8.13 2 5 5.13 5 9c0 5.25 7 13 7 13s7-7.75 7-13c0-3.87-3.13-7-7-7zm0 9.5c-1.38 0-2.5-1.12-2.5-2.5s1.12-2.5 2.5-2.5 2.5 1.12 2.5 2.5-1.12 2.5-2.5 2.5z",
    "note" to "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z",
    "prev" to "M6 6h2v12H6zm3.5 6l8.5 6V6z", "next" to "M6 18l8.5-6L6 6v12zM16 6v12h2V6h-2z",
    "play" to "M8 5v14l11-7z", "pause" to "M6 19h4V5H6v14zm8-14v14h4V5h-4z",
    "load" to "M20.38 8.57l-1.23 1.85a8 8 0 0 1-.22 7.58H5.07A8 8 0 0 1 15.58 6.85l1.85-1.23A10 10 0 0 0 3.35 19a2 2 0 0 0 1.72 1h13.85a2 2 0 0 0 1.74-1 10 10 0 0 0-.27-10.44zm-9.79 6.84a2 2 0 0 0 2.83 0l5.66-8.49-8.49 5.66a2 2 0 0 0 0 2.83z",
    "coolant" to "M15 13V5c0-1.66-1.34-3-3-3S9 3.34 9 5v8c-1.21.91-2 2.37-2 4 0 2.76 2.24 5 5 5s5-2.24 5-5c0-1.63-.79-3.09-2-4zm-4-8c0-.55.45-1 1-1s1 .45 1 1h-1v1h1v2h-1v1h1v2h-2V5z",
    "volt" to "M15.67 4H14V2h-4v2H8.33C7.6 4 7 4.6 7 5.33v15.33C7 21.4 7.6 22 8.33 22h7.33c.74 0 1.34-.6 1.34-1.33V5.33C17 4.6 16.4 4 15.67 4zM11 20v-5.5H9L13 7v5.5h2L11 20z",
    "intake" to "M22 11h-4.17l3.24-3.24-1.41-1.42L15 11h-2V9l4.66-4.66-1.42-1.41L13 6.17V2h-2v4.17L7.76 2.93 6.34 4.34 11 9v2H9L4.34 6.34 2.93 7.76 6.17 11H2v2h4.17l-3.24 3.24 1.41 1.42L9 13h2v2l-4.66 4.66 1.42 1.41L11 17.83V22h2v-4.17l3.24 3.24 1.42-1.41L13 15v-2h2l4.66 4.66 1.41-1.42L17.83 13H22z",
    "fuel" to "M19.77 7.23l.01-.01-3.72-3.72L15 4.56l2.11 2.11c-.94.36-1.61 1.26-1.61 2.33 0 1.38 1.12 2.5 2.5 2.5.36 0 .69-.08 1-.21v7.21c0 .55-.45 1-1 1s-1-.45-1-1V14c0-1.1-.9-2-2-2h-1V5c0-1.1-.9-2-2-2H6c-1.1 0-2 .9-2 2v16h10v-7.5h1.5v5c0 1.38 1.12 2.5 2.5 2.5s2.5-1.12 2.5-2.5V9c0-.69-.28-1.32-.73-1.77zM12 10H6V5h6v5z",
    "speed" to "M12 4a10 10 0 0 0-8.66 15h17.32A10 10 0 0 0 12 4zm0 2a8 8 0 0 1 7.42 11H4.58A8 8 0 0 1 12 6zm4.5 3.1l-5.8 3.7a1.7 1.7 0 1 0 2.1 2.1z",
)

private val iconCache = HashMap<String, Path>()
private fun iconPath(name: String): Path = iconCache.getOrPut(name) {
    PathParser().parsePathString(DASH_ICONS[name] ?: DASH_ICONS.getValue("speed")).toPath().apply { fillType = PathFillType.EvenOdd }
}

private val faceCache = HashMap<String, Typeface>()
private fun face(weight: Int, italic: Boolean, wide: Boolean): Typeface = faceCache.getOrPut("$weight$italic$wide") {
    Typeface.create(Typeface.create(if (wide) "sans-serif" else "sans-serif-condensed", Typeface.NORMAL), weight, italic)
}

// Chữ số dạng nét, lưới 4×7
private val DIGITS: Map<Char, List<List<Float>>> = mapOf(
    '0' to listOf(listOf(1f,0f,3f,0f,4f,1f,4f,6f,3f,7f,1f,7f,0f,6f,0f,1f,1f,0f)),
    '1' to listOf(listOf(.9f,1.4f,2.6f,0f,2.6f,7f)),
    '2' to listOf(listOf(0f,1f,1f,0f,3f,0f,4f,1f,4f,2.6f,0f,5.8f,0f,7f,4f,7f)),
    '3' to listOf(listOf(0f,0f,3f,0f,4f,1f,4f,2.5f,3f,3.5f,1.2f,3.5f), listOf(3f,3.5f,4f,4.5f,4f,6f,3f,7f,0f,7f)),
    '4' to listOf(listOf(3f,7f,3f,0f,0f,4.8f,4f,4.8f)),
    '5' to listOf(listOf(4f,0f,0f,0f,0f,3.2f,3f,3.2f,4f,4.2f,4f,6f,3f,7f,0f,7f)),
    '6' to listOf(listOf(3.6f,0f,1f,0f,0f,1f,0f,6f,1f,7f,3f,7f,4f,6f,4f,4.4f,3f,3.4f,0f,3.4f)),
    '7' to listOf(listOf(0f,0f,4f,0f,4f,1f,1.4f,7f)),
    '8' to listOf(listOf(1f,0f,3f,0f,4f,1f,4f,2.5f,3f,3.5f,1f,3.5f,0f,2.5f,0f,1f,1f,0f), listOf(1f,3.5f,0f,4.5f,0f,6f,1f,7f,3f,7f,4f,6f,4f,4.5f,3f,3.5f)),
    '9' to listOf(listOf(4f,3.6f,1f,3.6f,0f,2.6f,0f,1f,1f,0f,3f,0f,4f,1f,4f,6f,3f,7f,.4f,7f)),
    '-' to listOf(listOf(.5f,3.5f,3.5f,3.5f)),
)

fun polar(cx: Float, cy: Float, r: Float, deg: Float): Offset {
    val a = Math.toRadians(deg.toDouble())
    return Offset(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat())
}

fun poly(vararg p: Float): Path = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
    close()
}

fun open(vararg p: Float): Path = Path().apply {
    moveTo(p[0], p[1])
    var i = 2
    while (i < p.size) { lineTo(p[i], p[i + 1]); i += 2 }
}

// Vẽ bên trong DrawScope đã thu phóng về đơn vị thiết kế
class Pen(val s: DrawScope) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun rect(x: Float, y: Float, w: Float, h: Float, c: Color, rx: Float = 0f) {
        if (w <= 0f || h <= 0f) return
        if (rx > 0f) s.drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(rx)) else s.drawRect(c, Offset(x, y), Size(w, h))
    }
    fun rect(x: Float, y: Float, w: Float, h: Float, b: Brush, rx: Float = 0f) {
        if (rx > 0f) s.drawRoundRect(b, Offset(x, y), Size(w, h), CornerRadius(rx)) else s.drawRect(b, Offset(x, y), Size(w, h))
    }
    fun frame(x: Float, y: Float, w: Float, h: Float, c: Color, sw: Float = 1f, rx: Float = 0f) {
        s.drawRoundRect(c, Offset(x, y), Size(w, h), CornerRadius(rx), style = Stroke(sw))
    }
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, c: Color, sw: Float = 1f) { s.drawLine(c, Offset(x1, y1), Offset(x2, y2), sw) }
    fun fill(p: Path, c: Color) { s.drawPath(p, c) }
    fun fill(p: Path, b: Brush) { s.drawPath(p, b) }
    fun stroke(p: Path, c: Color, sw: Float = 1f) { s.drawPath(p, c, style = Stroke(sw)) }
    fun shape(p: Path, fill: Color, line: Color, sw: Float = 1f) { fill(p, fill); stroke(p, line, sw) }
    fun circle(cx: Float, cy: Float, r: Float, c: Color) { s.drawCircle(c, r, Offset(cx, cy)) }
    fun ring(cx: Float, cy: Float, r: Float, c: Color, sw: Float = 1f) { s.drawCircle(c, r, Offset(cx, cy), style = Stroke(sw)) }
    fun glow(cx: Float, cy: Float, r: Float, c: Color, w: Float) {
        s.drawRect(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), center = Offset(cx, cy), radius = r), Offset.Zero, Size(w, 384f))
    }
    fun arc(cx: Float, cy: Float, r: Float, a0: Float, a1: Float, c: Color, sw: Float, cap: StrokeCap = StrokeCap.Butt) {
        if (a1 <= a0) return
        s.drawArc(c, a0, a1 - a0, false, Offset(cx - r, cy - r), Size(2 * r, 2 * r), style = Stroke(sw, cap = cap))
    }
    // hình quạt vành khuyên
    fun sector(cx: Float, cy: Float, r0: Float, r1: Float, a0: Float, a1: Float, c: Color) {
        arc(cx, cy, (r0 + r1) / 2f, a0, a1, c, r1 - r0)
    }

    fun width(str: String, size: Float, w: Int = 400, it: Boolean = false, ls: Float = 0f, wide: Boolean = false): Float {
        setup(size, w, it, ls, wide)
        return paint.measureText(str)
    }
    private fun setup(size: Float, w: Int, it: Boolean, ls: Float, wide: Boolean) {
        paint.textSize = size
        paint.typeface = face(w, it, wide)
        paint.letterSpacing = ls / size
    }
    // anchor: 0 trái, 1 giữa, 2 phải. maxW > 0: cắt bớt bằng dấu … cho vừa
    fun text(x: Float, y: Float, str: String, size: Float, c: Color, w: Int = 400, anchor: Int = 0, it: Boolean = false, ls: Float = 0f, wide: Boolean = false, maxW: Float = 0f) {
        setup(size, w, it, ls, wide)
        var out = str
        if (maxW > 0f && paint.measureText(out) > maxW) {
            val n = paint.breakText(out, true, maxW - paint.measureText("…"), null)
            out = out.take(n).trimEnd() + "…"
        }
        paint.color = c.toArgb()
        paint.textAlign = when (anchor) { 1 -> Paint.Align.CENTER; 2 -> Paint.Align.RIGHT; else -> Paint.Align.LEFT }
        s.drawIntoCanvas { it.nativeCanvas.drawText(out, x, y, paint) }
    }
    // số + đơn vị nằm ngay sau số
    fun value(x: Float, y: Float, v: String, size: Float, c: Color, w: Int, unit: String, unitSize: Float, unitColor: Color, it: Boolean = false) {
        text(x, y, v, size, c, w, it = it)
        text(x + width(v, size, w, it) + 3f, y, unit, unitSize, unitColor, 600)
    }

    fun digits(str: String, cx: Float, top: Float, h: Float, c: Color, sw: Float) {
        val k = h / 7f
        val dw = 4 * k
        val gap = 1.7f * k
        var x = cx - (str.length * dw + (str.length - 1) * gap) / 2f
        for (ch in str) {
            for (l in DIGITS[ch].orEmpty()) {
                val p = Path()
                var i = 0
                while (i < l.size) {
                    if (i == 0) p.moveTo(x + l[0] * k, top + l[1] * k) else p.lineTo(x + l[i] * k, top + l[i + 1] * k)
                    i += 2
                }
                stroke(p, c, sw)
            }
            x += dw + gap
        }
    }

    fun icon(name: String, x: Float, y: Float, size: Float, c: Color) {
        if (name == "sun") {
            val cx = x + size / 2; val cy = y + size / 2
            circle(cx, cy, size * .22f, c)
            for (i in 0 until 8) {
                val a = polar(cx, cy, size * .33f, i * 45f); val b = polar(cx, cy, size * .47f, i * 45f)
                line(a.x, a.y, b.x, b.y, c, size * .09f)
            }
            return
        }
        s.translate(x, y) { scale(size / 24f, size / 24f, Offset.Zero) { drawPath(iconPath(name), c) } }
    }
    fun navArrow(x: Float, y: Float, size: Float, light: Color, dark: Color, deg: Float) {
        s.rotate(deg, Offset(x + size / 2, y + size / 2)) {
            val k = size / 512f
            drawPath(poly(x + 254 * k, y + 4 * k, x + 46 * k, y + 500 * k, x + 254 * k, y + 385 * k), light)
            drawPath(poly(x + 258 * k, y + 4 * k, x + 466 * k, y + 500 * k, x + 258 * k, y + 385 * k), dark)
        }
    }
    // Ảnh bìa nhỏ, cắt vuông
    fun image(img: ImageBitmap, x: Float, y: Float, size: Float) {
        val b = img.asAndroidBitmap()
        val side = minOf(b.width, b.height)
        val src = android.graphics.Rect((b.width - side) / 2, (b.height - side) / 2, (b.width + side) / 2, (b.height + side) / 2)
        s.drawIntoCanvas { it.nativeCanvas.drawBitmap(b, src, android.graphics.RectF(x, y, x + size, y + size), null) }
    }
    fun clip(r: Rect, block: () -> Unit) { s.clipRect(r.left, r.top, r.right, r.bottom) { block() } }

    // Nút nhạc: bài trước, phát/dừng trong vòng tròn, bài sau
    fun controls(cx: Float, y: Float, playing: Boolean, c: Color, playBg: Color, playInk: Color, gap: Float = 36f) {
        icon("prev", cx - gap - 8, y, 16f, c)
        circle(cx, y + 8, 10.5f, playBg)
        icon(if (playing) "pause" else "play", cx - 6.5f, y + 1.5f, 13f, playInk)
        icon("next", cx + gap - 8, y, 16f, c)
    }

    // Áp suất bốn lốp ở bốn góc quanh xe
    fun tyres(d: DashData, cx: Float, cy: Float, dx: Float, dy: Float, r: Float, fill: Color, line: Color, ink: Color, sub: Color, warn: Color) {
        val v = d.tpms ?: return
        listOf("FL", "FR", "RL", "RR").forEachIndexed { i, name ->
            val x = cx + (if (i % 2 == 1) dx else -dx) - 29
            val y = cy + (if (i < 2) -dy else dy) - 14
            val low = d.tpmsLow[i]
            rect(x, y, 58f, 28f, fill.copy(alpha = 0.92f), r)
            frame(x, y, 58f, 28f, if (low) warn else line, if (low) 1.6f else 1f, r)
            text(x + 7, y + 11, name, 9f, sub, 700)
            text(x + 7, y + 24, v[i], 14f, if (low) warn else ink, 700)
            text(x + 34, y + 24, d.tpmsUnit, 9f, sub, 600)
        }
        if (d.tpmsOff) text(cx, cy + dy + 28, "TPMS đang tắt · chạm ô lốp để bật", 9.5f, sub, 600, anchor = 1)
    }
}
