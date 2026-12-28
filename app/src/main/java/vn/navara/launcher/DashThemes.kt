package vn.navara.launcher

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// Bốn bố cục Home. Mỗi giao diện: back (dưới ảnh xe), car (vị trí ảnh xe), front (trên ảnh xe), slots và music (vùng chạm).
class DashLayout(
    val back: Pen.(DashData, Float) -> Unit,
    val car: (Float) -> Rect,
    val front: Pen.(DashData, Float) -> Unit,
    val slots: (Float) -> List<SlotRect>,
    val music: (Float) -> MusicRect,
    val tyres: (Float) -> List<Rect>,
    val song: (Float) -> SongSpec
)

class SongSpec(val x: Float, val baseline: Float, val w: Float, val size: Float, val weight: Int, val italic: Boolean, val ink: Color, val sub: Color)

fun dashLayout(kind: Int): DashLayout = when (kind) { 6 -> ORANGE; 7 -> CYBER; 8 -> PREMIUM; else -> SU35 }

private fun tyreRects(cx: Float, cy: Float, dx: Float, dy: Float) = (0..3).map { i ->
    val x = cx + (if (i % 2 == 1) dx else -dx) - 29
    val y = cy + (if (i < 2) -dy else dy) - 14
    Rect(x, y, x + 58, y + 28)
}

private fun sweep(d: DashData, a0: Float, a1: Float, v: Int): Float = a0 + (a1 - a0) * v.coerceIn(0, d.rpmMax) / d.rpmMax

// ======================= SU-35: thang đứng hai bên, la bàn băng ngang =======================
private object Su {
    val bg = Color(0xFF070B12); val cy = Color(0xFF35E6DC); val cy2 = Color(0xFF159FA9); val ink = Color(0xFFF1F7F8)
    val sub = Color(0xFF8CA9B0); val warn = Color(0xFFFFB547); val crit = Color(0xFFFF4D4D); val panel = Color(0xFF0A131D)
    fun hot(m: DashMetric) = when (m.warn) { 2 -> crit; 1 -> warn; else -> null }

    fun Pen.panelBox(x: Float, y: Float, w: Float, h: Float, hot: Color? = null) {
        val c = min(11f, h * .24f)
        val col = hot ?: cy
        val p = poly(x + c, y, x + w, y, x + w, y + h - c, x + w - c, y + h, x, y + h, x, y + c)
        fill(p, panel.copy(alpha = .9f))
        stroke(p, hot ?: cy2, if (hot != null) 1.4f else .9f)
        stroke(open(x, y + c + 10, x, y + c, x + c, y, x + c + 18, y), col, 2f)
        stroke(open(x + w, y + h - c - 10, x + w, y + h - c, x + w - c, y + h, x + w - c - 18, y + h), col, 2f)
    }

    fun Pen.cell(x: Float, y: Float, w: Float, h: Float, m: DashMetric) {
        val hot = hot(m)
        panelBox(x, y, w, h, hot)
        text(x + 14, y + 17, m.short, 9.5f, sub, 700, ls = 1f, maxW = w - 20)
        value(x + 14, y + h - 12, m.value, 27f, hot ?: ink, 600, m.unit, 11f, sub)
    }

    // Thang đứng kiểu thang tốc độ / độ cao trên HUD máy bay
    fun Pen.tape(x: Float, m: DashMetric, left: Boolean) {
        val top = 98f; val h = 196f
        val ax = if (left) x + 46 else x + 26
        val out = if (left) -1f else 1f
        val (lo, hi, step) = when (m.key) {
            "boost" -> Triple(0f, 2.5f, .25f)
            "coolant" -> Triple(40f, 120f, 10f)
            else -> Triple(m.lo, m.hi, (m.hi - m.lo) / 10f)
        }
        val v = m.value.replace(',', '.').toFloatOrNull()
        fun yv(a: Float) = top + h - h * (a.coerceIn(lo, hi) - lo) / (hi - lo)
        val hot = if (m.warn == 2) crit else null
        text(x + 36, top - 10, m.short + " " + m.unit, 9.5f, sub, 700, anchor = 1, ls = 1f)
        line(ax, top, ax, top + h, cy2)
        if (step > 0f) {
            val n = ((hi - lo) / step).roundToInt()
            for (i in 0..n) {
                val a = lo + i * step
                val y = yv(a)
                val major = i % 2 == 0
                line(ax, y, ax + out * (if (major) 9 else 5), y, cy2, if (major) 1.2f else .8f)
                if (major) {
                    val lbl = if (a == a.roundToInt().toFloat()) a.roundToInt().toString() else "%.1f".format(a).replace('.', ',')
                    text(ax + out * 13, y + 3.5f, lbl, 9.5f, sub, 600, anchor = if (left) 2 else 0)
                }
            }
        }
        if (m.key == "coolant") rect(ax - out * 5 - 2, top, 4f, yv(105f) - top, crit)
        if (v != null) rect(ax - out * 5 - 2, yv(v), 4f, top + h - yv(v), hot ?: cy)
        val y = if (v == null) top + h / 2 else yv(v)
        val bx = if (left) ax - 46 else ax - 2
        val box = if (left) poly(bx, y - 16, ax - 8, y - 16, ax + 2, y, ax - 8, y + 16, bx, y + 16)
        else poly(ax - 2, y, ax + 8, y - 16, bx + 50, y - 16, bx + 50, y + 16, ax + 8, y + 16)
        shape(box, panel, hot ?: cy, 1.4f)
        text(if (left) ax - 24 else ax + 28, y + 8, m.value, 21f, hot ?: ink, 700, anchor = 1)
    }
}

private val SU35 = DashLayout(
    back = { _, w ->
        val cx = w / 2
        rect(0f, 0f, w, 384f, Su.bg)
        glow(cx, 225f, 240f, Su.cy.copy(alpha = .10f), w)
        for ((p, sg) in listOf((4f to 4f) to (1 to 1), (w - 4 to 4f) to (-1 to 1), (4f to 380f) to (1 to -1), (w - 4 to 380f) to (-1 to -1)))
            stroke(open(p.first + sg.first * 14, p.second, p.first, p.second, p.first, p.second + sg.second * 14), Su.cy2, 1.2f)
    },
    car = { w -> Rect(w / 2 - 170, 126f, w / 2 + 170, 308f) },
    front = { d, w ->
        with(Su) {
            val cx = w / 2
            for (sx in listOf(1f, -1f)) for (sy in listOf(1f, -1f)) {
                val x = cx - sx * 150
                val y = if (sy > 0) 146f else 282f
                stroke(open(x + sx * 16, y, x, y, x, y + sy * 16), cy.copy(alpha = .7f), 1.2f)
            }
            // la bàn băng ngang
            val hd = d.heading ?: 0
            val names = mapOf(0 to "B", 45 to "ĐB", 90 to "Đ", 135 to "ĐN", 180 to "N", 225 to "TN", 270 to "T", 315 to "TB")
            line(cx - 115, 26f, cx + 115, 26f, cy2, .8f)
            for (a in -180 until 540 step 15) {
                val x = cx + (a - hd) * 1.7f
                if (x < cx - 114 || x > cx + 114) continue
                val k = ((a % 360) + 360) % 360
                line(x, 26f, x, if (k % 45 == 0) 19f else 22f, cy2)
                if (k % 45 == 0 && kotlin.math.abs(x - cx) > 30) text(x, 15f, names[k] ?: "", 10f, sub, 700, anchor = 1)
            }
            fill(poly(cx, 27f, cx - 5, 34f, cx + 5, 34f), cy)
            rect(cx - 26, 4f, 52f, 15f, bg); frame(cx - 26, 4f, 52f, 15f, cy)
            text(cx, 15.5f, d.heading?.let { it.toString().padStart(3, '0') + "°" } ?: "--", 11f, ink, 700, anchor = 1)
            // cung vòng tua
            val cyy = 170f; val r = 118f
            fun a(v: Int) = sweep(d, 200f, 340f, v)
            arc(cx, cyy, r, 200f, 340f, cy2.copy(alpha = .7f), 1f)
            arc(cx, cyy, r - 7, 200f, 340f, cy2.copy(alpha = .14f), 8f)
            if (d.ok && d.rpm > 0) {
                arc(cx, cyy, r - 7, 200f, a(min(d.rpm, d.rpmRed)), cy, 8f)
                if (d.rpm > d.rpmRed) arc(cx, cyy, r - 7, a(d.rpmRed), a(d.rpm), if (d.shift) crit else warn, 8f)
            }
            arc(cx, cyy, r + 4, a(d.rpmRed), 340f, crit, 3f)
            for (v in 0..d.rpmMax step 250) {
                val major = v % 1000 == 0
                val p = polar(cx, cyy, r, a(v)); val q = polar(cx, cyy, r - (if (major) 16 else 13), a(v))
                line(p.x, p.y, q.x, q.y, if (major) ink else bg, if (major) 1.6f else 1f)
                if (major) { val t = polar(cx, cyy, r - 25, a(v)); text(t.x, t.y + 4, (v / 1000).toString(), 11f, if (v >= d.rpmRed) crit else sub, 700, anchor = 1) }
            }
            digits(d.rpmText, cx, 92f, 31f, if (d.shift) crit else ink, 3.2f)
            if (d.shift) { rect(cx - 36, 128f, 72f, 14f, crit); text(cx, 138.5f, "SHIFT UP", 10.5f, bg, 800, anchor = 1, ls = 2f) }
            else text(cx, 137f, "VÒNG/PHÚT", 9.5f, sub, 600, anchor = 1, ls = 2.5f)
            // giờ
            if (d.time.isNotEmpty()) {
                panelBox(12f, 10f, 152f, 60f)
                digits(d.time.take(2), 39f, 20f, 24f, ink, 2.4f)
                rect(59f, 26f, 2.6f, 2.6f, cy); rect(59f, 36f, 2.6f, 2.6f, cy)
                digits(d.time.takeLast(2), 82f, 20f, 24f, ink, 2.4f)
                icon(if (d.sunny) "sun" else "cloud", 108f, 18f, 17f, sub)
                text(156f, 45f, d.temp, 12.5f, ink, 700, anchor = 2)
                icon("pin", 20f, 52f, 10f, cy)
                text(33f, 61f, d.weatherPlace, 10f, sub, 600, maxW = 126f)
            }
            if (d.song.isNotEmpty()) {
                val mx = w - 180
                panelBox(mx, 10f, 168f, 62f)
                icon("note", mx + 8, 18f, 16f, cy)
                text(mx + 28, 43f, d.songTime, 9.5f, sub, 600)
                controls(mx + 100, 50f, d.playing, cy, cy, bg)
            }
            d.slots[0]?.let { tape(12f, it, true) }
            d.slots[1]?.let { tape(w - 84, it, false) }
            tyres(d, cx, 216f, 122f, 40f, 2f, panel, cy2, ink, sub, warn)
            val cw = min(122f, (cx - 66) / 2 - 4)
            val xs = floatArrayOf(12f, 18 + cw, w - 18 - 2 * cw, w - 12 - cw)
            for (i in 0..3) d.slots[i + 2]?.let { cell(xs[i], 316f, cw, 58f, it) }
            // cấp số
            val gy = 288f
            shape(poly(cx - 34, gy, cx + 34, gy, cx + 48, gy + 14, cx + 48, gy + 74, cx + 34, gy + 88, cx - 34, gy + 88, cx - 48, gy + 74, cx - 48, gy + 14), panel.copy(alpha = .95f), cy, 1.4f)
            text(cx, gy + 13, "GEAR", 9.5f, sub, 700, anchor = 1, ls = 3.5f)
            digits(d.gear, cx, gy + 20, 46f, cy, 5.5f)
            val n = d.gears
            for (i in 1..n) {
                val on = i.toString() == d.gear
                val x = cx + (i - (n + 1) / 2f) * 12
                text(x, gy + 81, i.toString(), 9f, if (on) ink else sub.copy(alpha = .55f), if (on) 900 else 500, anchor = 1)
                if (on) rect(x - 5, gy + 84, 10f, 2f, cy)
            }
        }
    },
    slots = { w ->
        val cx = w / 2
        val cw = min(122f, (cx - 66) / 2 - 4)
        listOf(SlotRect(0, 4f, 84f, 80f, 214f), SlotRect(1, w - 84, 84f, 80f, 214f),
            SlotRect(2, 12f, 316f, cw, 58f), SlotRect(3, 18 + cw, 316f, cw, 58f),
            SlotRect(4, w - 18 - 2 * cw, 316f, cw, 58f), SlotRect(5, w - 12 - cw, 316f, cw, 58f))
    },
    music = { w -> MusicRect(w - 80, 50f, 36f) },
    tyres = { w -> tyreRects(w / 2, 216f, 122f, 40f) },
    song = { w -> SongSpec(w - 152, 29f, 132f, 12f, 700, false, Su.ink, Su.sub) }
)

// ======================= ORANGE: dải tua ngang, số cấp khổng lồ =======================
private object Or {
    val bg = Color(0xFF090909); val o = Color(0xFFFF941F); val o2 = Color(0xFFC96712); val hi = Color(0xFFFFC15C)
    val ink = Color(0xFFFFFFFF); val sub = Color(0xFFA9A9A9); val crit = Color(0xFFFF3535); val panel = Color(0xFF151515)

    fun Pen.panelBox(x: Float, y: Float, w: Float, h: Float, accent: Color? = null) {
        val s = min(12f, h * .25f)
        val col = accent ?: o
        shape(poly(x + s, y, x + w, y, x + w, y + h - s, x + w - s, y + h, x, y + h, x, y + s), panel.copy(alpha = .95f), Color(0xFF2E2E2E))
        rect(x, y + s, 3.5f, h - s, col)
        line(x + 3.5f, y + h - .8f, x + w * .55f, y + h - .8f, col, 1.6f)
    }
    fun Pen.cell(x: Float, y: Float, w: Float, h: Float, m: DashMetric) {
        val hot = when (m.warn) { 2 -> crit; 1 -> hi; else -> null }
        panelBox(x, y, w, h, hot)
        text(x + 11, y + 16, m.short, 9.5f, sub, 700, ls = .5f, maxW = w - 16)
        value(x + 11, y + h - 11, m.value, 26f, hot ?: ink, 900, m.unit, 10.5f, sub, it = true)
    }
}

private val ORANGE = DashLayout(
    back = { d, w ->
        with(Or) {
            rect(0f, 0f, w, 384f, bg)
            var x = -384f
            while (x < w) { line(x, 384f, x + 384, 0f, Color.White.copy(alpha = .025f), .5f); x += 7 }
            glow(w / 2, 270f, 220f, o.copy(alpha = .13f), w)
            // dải tua: 30 khối cao dần
            val n = 30
            val x0 = 12f
            val step = (w - 24) / n
            fun topAt(t: Float) = 34 - 24 * sin(min(1f, t * 1.15f) * (PI / 2).toFloat())
            for (i in 0 until n) {
                val v = (i + 1f) * d.rpmMax / n
                val red = v > d.rpmRed
                val lit = d.ok && d.rpm >= v - d.rpmMax / n / 2f
                val col = if (lit) { if (red || d.shift) crit else if (i > 17) hi else o } else if (red) Color(0xFF4A1414) else Color(0xFF242424)
                val a = x0 + i * step
                val b = a + step - 2.4f
                fill(poly(a + 5, topAt(i.toFloat() / n), b + 5, topAt((i + 1f) / n), b, 52f, a, 52f), col)
            }
            for (v in 0..d.rpmMax step 1000) {
                val end = v + 1000 > d.rpmMax
                text(x0 + (w - 24) * v / d.rpmMax + (if (v == 0) 2 else if (v == d.rpmMax) -2 else 0), 67f, (v / 1000).toString(), 13f,
                    if (v >= d.rpmRed) crit else ink, 900, anchor = if (v == 0) 0 else if (end) 2 else 1, it = true)
            }
        }
    },
    car = { w -> Rect(158f, 92f, w - 194, 300f) },
    front = { d, w ->
        with(Or) {
            val cx = w / 2
            navArrow(cx - 62, 76f, 15f, hi, o2, (d.heading ?: 0).toFloat())
            text(cx - 42, 88f, d.headText, 12f, ink, 800)
            for (s in listOf(-1f, 1f)) for ((dy, len, sw, op) in listOf(listOf(0f, 60f, 1.8f, 1f), listOf(8f, 40f, 1.2f, .55f)))
                line(cx + s * 70, 298 + dy, cx + s * (70 + len), 298 + dy, o.copy(alpha = op), sw)
            // số cấp khổng lồ
            shape(poly(28f, 80f, 156f, 80f, 138f, 260f, 10f, 260f), Color(0xFF101010).copy(alpha = .95f), o2, 1.2f)
            fill(poly(28f, 80f, 156f, 80f, 155f, 88f, 27f, 88f), if (d.shift) crit else o)
            text(81f, 232f, if (d.gear == "-") "–" else d.gear, 160f, if (d.shift) crit else ink, 900, anchor = 1, it = true)
            text(72f, 253f, "SỐ", 10.5f, sub, 800, anchor = 1, ls = 4f)
            val rpmText = d.rpmText
            text(14f, 300f, rpmText, 38f, if (d.shift) crit else ink, 900, it = true)
            text(maxOf(96f, 20 + width(rpmText, 38f, 900, it = true)), 299f, if (d.shift) "SHIFT UP" else "VÒNG/PHÚT", 10f, if (d.shift) crit else sub, 800, ls = 1.5f)
            // thông số chính bên phải
            val rx = w - 188
            d.slots[0]?.let { b ->
                panelBox(rx, 76f, 176f, 112f)
                rect(rx + 4, 77f, 171f, 110f, Brush.horizontalGradient(listOf(o.copy(alpha = 0f), o.copy(alpha = .26f)), startX = rx + 4, endX = rx + 175))
                text(rx + 14, 96f, b.label, 10.5f, hi, 800, ls = 1.5f, maxW = 150f)
                val big = if (b.value.length > 4) 52f else 66f
                text(rx + 14, 157f, b.value, big, if (b.warn == 2) crit else ink, 900, it = true)
                text(rx + 164, 156f, b.unit, 13f, sub, 700, anchor = 2)
                for (i in 0 until 16) fill(poly(rx + 16 + i * 9.5f, 167f, rx + 23 + i * 9.5f, 167f, rx + 20 + i * 9.5f, 178f, rx + 13 + i * 9.5f, 178f),
                    if (i < (b.f * 16).roundToInt()) (if (i > 11) crit else o) else Color(0xFF2A2A2A))
            }
            d.slots[1]?.let { cell(rx, 194f, 176f, 54f, it) }
            d.slots[2]?.let { cell(rx, 254f, 176f, 54f, it) }
            tyres(d, 158 + (w - 352) / 2, 200f, (w - 352) / 2 - 30, 70f, 2f, panel, Color(0xFF444444), ink, sub, hi)
            // hàng dưới
            if (d.time.isNotEmpty()) {
                panelBox(12f, 316f, 144f, 60f)
                text(22f, 347f, d.time, 31f, ink, 900, it = true)
                icon(if (d.sunny) "sun" else "cloud", 103f, 323f, 16f, o)
                text(148f, 351f, d.temp, 12f, ink, 800, anchor = 2)
                icon("pin", 21f, 359f, 10f, o)
                text(34f, 368f, d.weatherPlace, 9.5f, sub, 600, maxW = 116f)
            }
            val mw = 172f
            val mx = w - 12 - mw
            val cw = (mx - 6 - 162 - 12) / 3
            for (i in 0..2) d.slots[i + 3]?.let { cell(162 + i * (cw + 6), 316f, cw, 60f, it) }
            if (d.song.isNotEmpty()) {
                panelBox(mx, 316f, mw, 60f)
                text(mx + 12, 344f, d.songTime, 9.5f, sub, 600)
                controls(mx + mw / 2, 352f, d.playing, ink, o, Color.Black, 40f)
            }
        }
    },
    slots = { w ->
        val rx = w - 188
        val mx = w - 184
        val cw = (mx - 6 - 162 - 12) / 3
        listOf(SlotRect(0, rx, 76f, 176f, 112f), SlotRect(1, rx, 194f, 176f, 54f), SlotRect(2, rx, 254f, 176f, 54f)) +
            (0..2).map { SlotRect(it + 3, 162 + it * (cw + 6), 316f, cw, 60f) }
    },
    music = { w -> MusicRect(w - 12 - 86, 352f, 40f) },
    tyres = { w -> tyreRects(158 + (w - 352) / 2, 200f, (w - 352) / 2 - 30, 70f) },
    song = { w -> SongSpec(w - 172, 332f, 152f, 12f, 800, true, Or.ink, Or.sub) }
)

// ======================= CYBER: đồng hồ cơ lớn bên trái, xe và mô-đun bên phải =======================
private object Cb {
    val bg = Color(0xFF080D13); val c = Color(0xFF47DCEB); val steel = Color(0xFFA8B8C5); val c2 = Color(0xFF287F91)
    val ink = Color(0xFFE9F1F5); val sub = Color(0xFF8396A3); val vio = Color(0xFFB38CFF); val crit = Color(0xFFFF5252); val panel = Color(0xFF0C141C)
    const val RX = 302f

    fun oct(x: Float, y: Float, w: Float, h: Float, c: Float) =
        poly(x + c, y, x + w - c, y, x + w, y + c, x + w, y + h - c, x + w - c, y + h, x + c, y + h, x, y + h - c, x, y + c)

    fun Pen.plate(x: Float, y: Float, w: Float, h: Float, hot: Color? = null) {
        val cut = min(10f, h * .2f)
        fill(oct(x, y, w, h, cut), Brush.linearGradient(0f to steel, .35f to Color(0xFF4A5865), .7f to Color(0xFF232C35), 1f to Color(0xFF6F808E), start = Offset(x, y), end = Offset(x + w, y + h)))
        shape(oct(x + 2.5f, y + 2.5f, w - 5, h - 5, cut - 1.5f), panel, hot ?: c2, if (hot != null) 1.6f else 1f)
        circle(x + cut + 1, y + 1.3f, 1.3f, bg); circle(x + w - cut - 1, y + h - 1.3f, 1.3f, bg)
    }
    fun Pen.cell(x: Float, y: Float, w: Float, h: Float, m: DashMetric) {
        val hot = when (m.warn) { 2 -> crit; 1 -> vio; else -> null }
        plate(x, y, w, h, hot)
        text(x + 11, y + 15, m.short, 9.5f, sub, 700, ls = .5f, maxW = w - 16)
        value(x + 11, y + h - 12, m.value, 25f, hot ?: ink, 500, m.unit, 10.5f, steel)
        val sw = (w - 22) / 10
        for (i in 0 until 10) rect(x + 11 + i * sw, y + h - 8, sw - 2, 2.4f, if (i < (m.f * 10).roundToInt()) (hot ?: c) else Color(0xFF2A3845))
    }
}

private val CYBER = DashLayout(
    back = { _, w ->
        with(Cb) {
            rect(0f, 0f, w, 384f, bg)
            glow(150f, 196f, 220f, c.copy(alpha = .10f), w)
            shape(poly(RX - 6, 70f, w, 70f, w, 264f, RX + 20, 264f, RX - 6, 238f), Color(0xFF0B121A), Color(0xFF1B2732))
        }
    },
    car = { w -> Rect(Cb.RX + 6, 78f, w - 16, 258f) },
    front = { d, w ->
        with(Cb) {
            val rx = RX
            val rw = w - rx - 10
            for ((px, py, sg) in listOf(Triple(rx, 72f, 1 to 1), Triple(rx + rw, 72f, -1 to 1), Triple(rx, 262f, 1 to -1), Triple(rx + rw, 262f, -1 to -1))) {
                val (sx, sy) = sg
                stroke(open(px, py + sy * 40, px, py + sy * 20, px + sx * 20, py, px + sx * 46, py), steel, 3f)
                circle(px + sx * 7.5f, py + sy * 12.5f, 2f, c)
            }
            navArrow(rx + 22, 80f, 16f, Color(0xFFB9F4FA), c2, (d.heading ?: 0).toFloat())
            text(rx + 43, 93f, d.headText, 12f, ink, 700)
            // đồng hồ cơ: vành 30 răng, quét 270 độ
            val cx = 150f; val cyy = 196f; val a0 = 135f; val a1 = 405f
            val n = 30
            val step = (a1 - a0) / n
            fun a(v: Int) = sweep(d, a0, a1, v)
            circle(cx, cyy, 146f, Color(0xFF0B121A)); ring(cx, cyy, 146f, Color(0xFF1B2732))
            arc(cx, cyy, 128f, a0 - 2, a1 + 2, Color(0xFF1A2530), 24f)
            arc(cx, cyy, 112f, a0 - 2, a1 + 2, steel, 1.8f)
            for (i in 0 until n) {
                val v = (i + 1f) * d.rpmMax / n
                val red = v > d.rpmRed
                val lit = d.ok && d.rpm >= v - d.rpmMax / n / 2f
                val col = if (lit) { if (red || d.shift) crit else c } else if (red) Color(0xFF4C2027) else Color(0xFF35434F)
                val s = a0 + i * step
                val p = listOf(polar(cx, cyy, 120f, s + .6f), polar(cx, cyy, 142f, s + 1.6f), polar(cx, cyy, 142f, s + step - 1.6f), polar(cx, cyy, 120f, s + step - .6f))
                fill(poly(p[0].x, p[0].y, p[1].x, p[1].y, p[2].x, p[2].y, p[3].x, p[3].y), col)
            }
            for (v in 0..d.rpmMax step 1000) {
                val p = polar(cx, cyy, 112f, a(v)); val q = polar(cx, cyy, 104f, a(v)); val t = polar(cx, cyy, 93f, a(v))
                line(p.x, p.y, q.x, q.y, steel, 1.8f)
                text(t.x, t.y + 4.5f, (v / 1000).toString(), 13f, if (v >= d.rpmRed) crit else steel, 700, anchor = 1)
            }
            val cur = d.gear.toIntOrNull() ?: 0
            val gy = 182f
            circle(cx, gy, 66f, Color(0xFF0B121A)); ring(cx, gy, 66f, Color(0xFF2A3845))
            val half = 180f / d.gears - 4.7f
            for (i in 1..d.gears) {
                val ang = 270 + (i - (d.gears + 1) / 2f) * 360 / d.gears
                sector(cx, gy, 48f, 64f, ang - half, ang + half, if (i == cur) vio else Color(0xFF35434F))
                val t = polar(cx, gy, 56f, ang)
                text(t.x, t.y + 3.6f, i.toString(), 10.5f, if (i == cur) bg else steel, 800, anchor = 1)
            }
            circle(cx, gy, 44f, panel); ring(cx, gy, 44f, steel, 2f)
            text(cx, gy - 24, "SỐ", 9f, sub, 700, anchor = 1, ls = 2f)
            digits(d.gear, cx, gy - 18, 48f, ink, 7f)
            shape(oct(cx - 58, 260f, 116f, 42f, 12f), panel, c2, 1.2f)
            digits(d.rpmText, cx, 267f, 28f, if (d.shift) crit else ink, 4.4f)
            if (d.shift) { rect(cx - 38, 307f, 76f, 14f, crit); text(cx, 317.5f, "SHIFT UP", 10.5f, bg, 800, anchor = 1, ls = 2f) }
            else text(cx, 316f, "VÒNG/PHÚT", 9.5f, sub, 600, anchor = 1, ls = 2.5f)
            stroke(open(cx + 100, 92f, cx + 124, 72f, rx, 72f), c2)
            circle(rx, 72f, 2.4f, c)
            // giờ và nhạc
            if (d.time.isNotEmpty()) {
                plate(rx, 8f, 140f, 58f)
                text(rx + 11, 39f, d.time, 31f, ink, 500, ls = 1f)
                icon(if (d.sunny) "sun" else "cloud", rx + 98, 15f, 16f, steel)
                text(rx + 131, 43f, d.temp, 12f, ink, 700, anchor = 2)
                icon("pin", rx + 10, 48f, 10f, c)
                text(rx + 23, 56.5f, d.weatherPlace, 9.5f, sub, 600, maxW = 110f)
            }
            val mx = rx + 146
            val mw = w - 10 - mx
            if (d.song.isNotEmpty()) {
                plate(mx, 8f, mw, 58f)
                text(mx + 12, 36f, d.songTime, 9.5f, sub, 600)
                controls(mx + mw / 2, 41f, d.playing, steel, c, bg, 40f)
                rect(mx + 12, 61f, (mw - 24) * d.prog, 1.6f, c)
            }
            tyres(d, rx + rw / 2, 182f, rw / 2 - 40, 58f, 4f, panel, c2, ink, sub, vio)
            val cw = (rw - 12) / 3
            for (i in 0..5) d.slots[i]?.let { cell(rx + (i % 3) * (cw + 6), 268f + (i / 3) * 55, cw, 52f, it) }
        }
    },
    slots = { w ->
        val cw = (w - Cb.RX - 10 - 12) / 3
        (0..5).map { SlotRect(it, Cb.RX + (it % 3) * (cw + 6), 268f + (it / 3) * 55, cw, 52f) }
    },
    music = { w -> val mx = Cb.RX + 146; MusicRect(mx + (w - 10 - mx) / 2, 41f, 40f) },
    tyres = { w -> val rw = w - Cb.RX - 10; tyreRects(Cb.RX + rw / 2, 182f, rw / 2 - 40, 58f) },
    song = { w -> val mx = Cb.RX + 146; SongSpec(mx + 12, 24f, w - 10 - mx - 22, 12f, 700, false, Cb.ink, Cb.sub) }
)

// ======================= CLOCK PREMIUM: giờ lớn ở giữa, hai mặt đồng hồ =======================
private object Pr {
    val bg = Color(0xFF080D18); val p = Color(0xFF4D83FF); val a = Color(0xFF83B5FF); val ink = Color(0xFFF5F7FC)
    val sub = Color(0xFF929FB5); val line = Color(0xFF283750); val panel = Color(0xFF0E1524); val warn = Color(0xFFF0B45A); val crit = Color(0xFFFF5C5C)

    fun Pen.dial(cx: Float, cy: Float, f: Float, redF: Float?, hot: Color?) {
        val r = 82f; val a0 = 135f; val span = 270f
        s.drawCircle(Brush.radialGradient(listOf(Color(0xFF16213A), Color(0xFF0A101E)), center = Offset(cx, cy - 20), radius = 110f), 94f, Offset(cx, cy))
        ring(cx, cy, 94f, line)
        arc(cx, cy, r, a0, a0 + span, line, 5f, StrokeCap.Round)
        if (redF != null) arc(cx, cy, r, a0 + span * redF, a0 + span, Color(0xFF5C2B36), 5f, StrokeCap.Round)
        if (f > 0f) {
            arc(cx, cy, r, a0, a0 + span * f, hot ?: p, 5f, StrokeCap.Round)
            val e = polar(cx, cy, r, a0 + span * f)
            circle(e.x, e.y, 6f, ink); circle(e.x, e.y, 2.8f, hot ?: p)
        }
    }
}

private val PREMIUM = DashLayout(
    back = { _, w ->
        with(Pr) {
            val cx = w / 2
            rect(0f, 0f, w, 384f, bg)
            glow(cx, 210f, 250f, Color(0xFF1B2C55).copy(alpha = .75f), w)
            s.drawOval(Brush.radialGradient(listOf(p.copy(alpha = .28f), p.copy(alpha = 0f)), center = Offset(cx, 285f), radius = 150f),
                Offset(cx - 150, 257f), androidx.compose.ui.geometry.Size(300f, 56f))
        }
    },
    car = { w -> Rect(w / 2 - 138, 104f, w / 2 + 138, 300f) },
    front = { d, w ->
        with(Pr) {
            val cx = w / 2
            rect(cx - 130, 298f, 260f, .8f, Brush.horizontalGradient(listOf(a.copy(alpha = 0f), a.copy(alpha = .7f), a.copy(alpha = 0f)), startX = cx - 130, endX = cx + 130))
            if (d.time.isNotEmpty()) {
                text(cx, 68f, d.time, 66f, ink, 200, anchor = 1, ls = 1f)
                val info = (d.temp + " " + d.weather).trim() + " · " + d.place
                val iw = min(width(info, 11.5f, 500), 220f)
                icon(if (d.sunny) "sun" else "cloud", cx - iw / 2 - 18, 76f, 14f, a)
                text(cx, 87.5f, info, 11.5f, sub, 500, anchor = 1, maxW = 220f)
            }
            navArrow(16f, 18f, 26f, a, p, (d.heading ?: 0).toFloat())
            text(49f, 30f, d.headingName, 14f, ink, 600)
            d.heading?.let { text(49f, 44f, it.toString().padStart(3, '0') + "°", 10.5f, sub, 500) }
            if (d.song.isNotEmpty()) {
                val mx = w - 192
                rect(mx, 10f, 180f, 68f, Brush.verticalGradient(listOf(Color(0xF2131C30), Color(0xF20B1120)), startY = 10f, endY = 78f), 10f)
                frame(mx, 10f, 180f, 68f, line, 1f, 10f)
                if (d.art != null) image(d.art, mx + 8, 18f, 34f) else {
                    rect(mx + 8, 18f, 34f, 34f, Brush.linearGradient(listOf(Color(0xFF3A5FB8), Color(0xFF141E38)), start = Offset(mx + 8, 18f), end = Offset(mx + 42, 52f)), 6f)
                    icon("note", mx + 15, 25f, 20f, ink)
                }
                text(mx + 49, 45f, if (d.media && d.artist.isNotEmpty()) d.artist else d.songTime, 10f, sub, maxW = 36f + (if (d.media) 0f else 60f))
                controls(mx + 122, 53f, d.playing, ink, p, Color.White)
                rect(mx + 8, 73f, 164 * d.prog, 1.6f, a, .8f)
            }
            // mặt trái: vòng tua và cấp số
            val lx = 108f; val ry = 196f; val rxx = w - 108
            dial(lx, ry, if (d.ok) d.rpm.toFloat() / d.rpmMax else 0f, d.rpmRed.toFloat() / d.rpmMax, if (d.shift) crit else null)
            for (v in 0..d.rpmMax step 1000) {
                val t = polar(lx, ry, 66f, 135 + 270f * v / d.rpmMax)
                text(t.x, t.y + 3.8f, (v / 1000).toString(), 10.5f, if (v >= d.rpmRed) crit else sub, 500, anchor = 1)
            }
            text(lx, ry - 29, "SỐ", 9f, sub, 600, anchor = 1, ls = 3f)
            text(lx, ry + 18, if (d.gear == "-") "–" else d.gear, 58f, ink, 200, anchor = 1)
            text(lx, ry + 56, d.rpmText, 24f, if (d.shift) crit else ink, 300, anchor = 1)
            text(lx, ry + 70, if (d.shift) "CHUYỂN SỐ" else "VÒNG/PHÚT", 9f, if (d.shift) crit else sub, 600, anchor = 1, ls = 2f)
            // mặt phải: thông số chính
            d.slots[0]?.let { b ->
                dial(rxx, ry, b.f, null, if (b.warn == 2) crit else null)
                for (i in 0..5) {
                    val t = polar(rxx, ry, 66f, 135f + 54 * i)
                    val v = b.lo + (b.hi - b.lo) * i / 5f
                    val lbl = if (v == v.roundToInt().toFloat()) v.roundToInt().toString() else "%.1f".format(v).replace('.', ',')
                    text(t.x, t.y + 3.8f, lbl, 10f, sub, 500, anchor = 1)
                }
                text(rxx, ry - 25, b.label, 9f, sub, 600, anchor = 1, ls = 1.5f, maxW = 110f)
                text(rxx, ry + 17, b.value, if (b.value.length > 4) 34f else 42f, ink, 200, anchor = 1)
                text(rxx, ry + 33, b.unit, 11f, sub, 500, anchor = 1)
            }
            tyres(d, cx, 196f, 88f, 62f, 7f, panel, line, ink, sub, warn)
            // hàng số dưới cùng
            val cw = (w - 24) / 5
            rect(12f, 312f, w - 24, 62f, panel, 12f)
            frame(12f, 312f, w - 24, 62f, line, 1f, 12f)
            for (i in 0..4) {
                val x = 12 + i * cw
                if (i > 0) line(x, 322f, x, 364f, line)
                val m = d.slots[i + 1] ?: continue
                val hot = when (m.warn) { 2 -> crit; 1 -> warn; else -> null }
                icon(m.icon, x + 12, 320f, 13f, hot ?: a)
                text(x + 30, 330.5f, m.short, 9.5f, sub, 600, ls = .5f, maxW = cw - 34)
                value(x + 12, 361f, m.value, 28f, hot ?: ink, 300, m.unit, 10.5f, sub)
                rect(x + 12, 367f, cw - 24, 1.8f, line, .9f)
                rect(x + 12, 367f, (cw - 24) * m.f, 1.8f, hot ?: p, .9f)
            }
        }
    },
    slots = { w ->
        val cw = (w - 24) / 5
        listOf(SlotRect(0, w - 202, 102f, 188f, 188f)) + (0..4).map { SlotRect(it + 1, 12 + it * cw, 312f, cw, 62f) }
    },
    music = { w -> MusicRect(w - 70, 53f, 36f) },
    tyres = { w -> tyreRects(w / 2, 196f, 88f, 62f) },
    song = { w -> SongSpec(w - 143, 29f, 124f, 12f, 600, false, Pr.ink, Pr.sub) }
)
