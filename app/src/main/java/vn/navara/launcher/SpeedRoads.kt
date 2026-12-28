package vn.navara.launcher

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

// Dữ liệu đoạn đường OSM (giấy phép ODbL) dùng cho giới hạn tốc độ. Không phụ thuộc Android để kiểm thử được trên JVM.

// Một đường OSM. lat/lon theo đúng thứ tự nút: "chiều xuôi" là chiều đi từ nút đầu tới nút cuối.
class RoadSegment(
    val id: Long,
    val lat: DoubleArray,
    val lon: DoubleArray,
    val tags: Map<String, String>,
    val fetchedAt: Long,      // thời điểm tải dữ liệu (ms)
) {
    val name: String get() = tags["name"] ?: tags["ref"] ?: ""
    val roadType: String get() = tags["highway"] ?: ""

    // +1: một chiều xuôi, -1: một chiều ngược, 0: hai chiều
    val oneway: Int
        get() = when (tags["oneway"]) {
            "yes", "1", "true" -> 1
            "-1", "reverse" -> -1
            "no", "reversible", "alternating" -> 0
            else -> if (roadType == "motorway" || tags["junction"] == "roundabout") 1 else 0
        }

    companion object {
        // Thẻ được lưu lại; thẻ khác bỏ đi cho nhẹ
        val KEEP = listOf(
            "highway", "name", "ref", "oneway", "junction", "lanes", "destination", "layer", "bridge", "tunnel",
            "maxspeed", "maxspeed:forward", "maxspeed:backward", "maxspeed:conditional",
            "maxspeed:forward:conditional", "maxspeed:backward:conditional",
        )
    }
}

// ===== Đọc thẻ maxspeed =====

// Chỉ nhận một con số rõ ràng. "none", "VN:urban", "50;60"... trả null (không đoán).
fun parseMaxspeed(s: String?): Int? {
    val m = Regex("^\\s*(\\d{1,3})\\s*(km/h|kmh|kph|mph)?\\s*$").find(s?.lowercase() ?: return null) ?: return null
    var v = m.groupValues[1].toInt()
    if (m.groupValues[2] == "mph") v = Math.round(v * 1.609f)
    return if (v in 5..150) v else null
}

private val timeRange = Regex("(\\d{1,2}):(\\d{2})\\s*-\\s*(\\d{1,2}):(\\d{2})")

// Kết quả giới hạn theo thẻ: value = null nghĩa là không có; unsure = có điều kiện mà ứng dụng không đánh giá được
data class TagLimit(val value: Int?, val unsure: Boolean = false)

// direction: +1 xe đi xuôi chiều đường, -1 đi ngược. minuteOfDay: giờ địa phương tính bằng phút.
fun tagLimit(tags: Map<String, String>, direction: Int, minuteOfDay: Int): TagLimit {
    val side = if (direction >= 0) "forward" else "backward"
    val base = parseMaxspeed(tags["maxspeed:$side"]) ?: parseMaxspeed(tags["maxspeed"])
    val cond = tags["maxspeed:$side:conditional"] ?: tags["maxspeed:conditional"] ?: return TagLimit(base)
    var value = base
    var unsure = false
    // Dạng hỗ trợ: "50 @ (22:00-05:00); 40 @ 06:00-08:00". Điều kiện khác (thứ, loại xe, thời tiết) coi là không chắc.
    val parts = Regex("([^@;]+)@\\s*(\\([^)]*\\)|[^;]+)").findAll(cond).toList()
    if (parts.isEmpty()) unsure = true
    for (p in parts) {
        val v = parseMaxspeed(p.groupValues[1].trim())
        val text = p.groupValues[2].trim().removePrefix("(").removeSuffix(")")
        val ranges = timeRange.findAll(text).toList()
        val rest = timeRange.replace(text, "").replace(",", "").replace(";", "").trim()
        if (v == null || ranges.isEmpty() || rest.isNotEmpty()) { unsure = true; continue }
        for (r in ranges) {
            val (h1, m1, h2, m2) = r.destructured
            val a = h1.toInt() * 60 + m1.toInt()
            val b = h2.toInt() * 60 + m2.toInt()
            val inside = if (a <= b) minuteOfDay in a until b else minuteOfDay >= a || minuteOfDay < b
            if (inside) value = v
        }
    }
    return TagLimit(value, unsure)
}

// ===== Hình học (xấp xỉ mặt phẳng, đủ chính xác trong vài trăm mét) =====

// Góc lệch giữa hai hướng, 0..180 độ
fun headingDiff(a: Double, b: Double): Double {
    var d = abs(a - b) % 360.0
    if (d > 180.0) d = 360.0 - d
    return d
}

data class Projection(val distM: Double, val azimuth: Double)

// Khoảng cách từ điểm tới đường, và hướng (0 = bắc) của đoạn gần nhất theo thứ tự nút
fun project(seg: RoadSegment, lat: Double, lon: Double): Projection {
    val kx = 111320.0 * cos(Math.toRadians(lat))
    val ky = 110574.0
    var best = Double.MAX_VALUE
    var az = 0.0
    for (i in 0 until seg.lat.size - 1) {
        val ax = (seg.lon[i] - lon) * kx
        val ay = (seg.lat[i] - lat) * ky
        val dx = (seg.lon[i + 1] - seg.lon[i]) * kx
        val dy = (seg.lat[i + 1] - seg.lat[i]) * ky
        val len2 = dx * dx + dy * dy
        if (len2 < 1e-6) continue
        val t = ((-ax * dx - ay * dy) / len2).coerceIn(0.0, 1.0)
        val d = hypot(ax + t * dx, ay + t * dy)
        if (d < best) { best = d; az = (Math.toDegrees(atan2(dx, dy)) + 360.0) % 360.0 }
    }
    return Projection(best, az)
}

// ===== Chỉ mục không gian trong bộ nhớ: ô lưới 0.002 độ (~200 m) =====
class RoadIndex(segments: List<RoadSegment>) {
    private val grid = HashMap<Long, MutableList<RoadSegment>>()

    private fun key(y: Int, x: Int): Long = (y.toLong() shl 32) or (x.toLong() and 0xffffffffL)
    private fun bin(v: Double): Int = Math.floor(v / STEP).toInt()

    init {
        for (s in segments) {
            val done = HashSet<Long>()
            for (i in 0 until s.lat.size - 1) {
                for (y in bin(minOf(s.lat[i], s.lat[i + 1]))..bin(maxOf(s.lat[i], s.lat[i + 1])))
                    for (x in bin(minOf(s.lon[i], s.lon[i + 1]))..bin(maxOf(s.lon[i], s.lon[i + 1]))) {
                        val k = key(y, x)
                        if (done.add(k)) grid.getOrPut(k) { ArrayList() }.add(s)
                    }
            }
        }
    }

    // Các đường có thể nằm trong ~200 m quanh điểm
    fun near(lat: Double, lon: Double): Collection<RoadSegment> {
        val out = LinkedHashMap<Long, RoadSegment>()
        val y = bin(lat)
        val x = bin(lon)
        for (dy in -1..1) for (dx in -1..1) grid[key(y + dy, x + dx)]?.forEach { out[it.id] = it }
        return out.values
    }

    private companion object { const val STEP = 0.002 }
}
