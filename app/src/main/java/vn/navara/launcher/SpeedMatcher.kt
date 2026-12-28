package vn.navara.launcher

// Map matching: chọn đúng đoạn đường và chiều xe từ chuỗi vị trí GPS.
// Mỗi ứng viên (đường + chiều) có một "chi phí" = lệch khoảng cách + lệch hướng + chi phí chuyển từ ứng viên trước
// (giữ nguyên đường rẻ nhất, sang đường nối trực tiếp rẻ, nhảy sang đường không nối đắt). Chi phí thấp nhất thắng.

data class GpsFix(
    val lat: Double,
    val lon: Double,
    val accuracy: Float,      // mét
    val speed: Float,         // m/s
    val bearing: Float?,      // độ, null khi máy không cung cấp
    val timeMs: Long,
)

data class Candidate(
    val road: RoadSegment,
    val direction: Int,       // +1 xuôi, -1 ngược
    val distM: Double,
    val headingDiff: Double?, // null khi không có hướng đáng tin
    val cost: Double,
)

data class MatchResult(
    val candidates: List<Candidate>,   // xếp theo chi phí tăng dần
    val bearing: Double?,              // hướng đã dùng để ghép
) {
    val best: Candidate? get() = candidates.firstOrNull()
    // Ứng viên sát nút với ứng viên tốt nhất: không đủ căn cứ để loại
    val rivals: List<Candidate> get() = best?.let { b -> candidates.drop(1).filter { it.cost - b.cost < RIVAL_MARGIN } } ?: emptyList()

    companion object { const val RIVAL_MARGIN = 1.5 }
}

class RoadMatcher {
    private var prev: List<Candidate> = emptyList()
    private var prevTime = 0L
    private var lastBearing: Double? = null
    private var lastBearingTime = 0L

    fun reset() { prev = emptyList(); lastBearing = null }

    fun match(fix: GpsFix, roads: Collection<RoadSegment>): MatchResult {
        if (fix.timeMs - prevTime > 10_000L) prev = emptyList()
        // Hướng GPS chỉ đáng tin khi xe đang lăn bánh; dừng đèn đỏ thì dùng hướng gần nhất (tối đa 2 phút)
        if (fix.bearing != null && fix.speed > 2.0f) { lastBearing = fix.bearing.toDouble(); lastBearingTime = fix.timeMs }
        val brg = lastBearing?.takeIf { fix.timeMs - lastBearingTime <= 120_000L }

        val sigma = maxOf(fix.accuracy.toDouble(), 6.0)
        val radius = (fix.accuracy * 1.5 + 15.0).coerceIn(25.0, 60.0)
        val found = ArrayList<Candidate>()
        for (r in roads) {
            val p = project(r, fix.lat, fix.lon)
            if (p.distM > radius) continue
            val dirs = if (r.oneway != 0) listOf(r.oneway) else listOf(1, -1)
            var pick: Candidate? = null
            for (dir in dirs) {
                val az = if (dir > 0) p.azimuth else (p.azimuth + 180.0) % 360.0
                val hd = brg?.let { headingDiff(it, az) }
                var cost = 0.5 * (p.distM / sigma) * (p.distM / sigma)
                if (hd != null) cost += 0.5 * (hd / 30.0) * (hd / 30.0)
                if (prev.isNotEmpty()) cost += prev.minOf { it.cost * DECAY + transition(it, r, dir) }
                val c = Candidate(r, dir, p.distM, hd, cost)
                if (pick == null || c.cost < pick.cost) pick = c
            }
            if (pick != null) found.add(pick)
        }
        found.sortBy { it.cost }
        // Trừ chi phí nhỏ nhất để không cộng dồn mãi
        val base = found.firstOrNull()?.cost ?: 0.0
        val norm = found.take(8).map { it.copy(cost = it.cost - base) }
        prev = norm
        prevTime = fix.timeMs
        return MatchResult(norm, brg)
    }

    private fun transition(from: Candidate, to: RoadSegment, dir: Int): Double = when {
        from.road.id == to.id -> if (from.direction == dir) 0.0 else 3.0
        connected(from.road, to) -> 0.5
        else -> 4.0
    }

    private companion object { const val DECAY = 0.6 }
}

// Hai đường nối nhau khi có chung một nút (OSM dùng đúng cùng toạ độ). Cầu vượt không chung nút với đường dưới.
internal fun connected(a: RoadSegment, b: RoadSegment): Boolean {
    for (i in a.lat.indices) for (j in b.lat.indices)
        if (a.lat[i] == b.lat[j] && a.lon[i] == b.lon[j]) return true
    return false
}
