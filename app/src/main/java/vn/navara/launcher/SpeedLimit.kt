package vn.navara.launcher

// Nguồn dữ liệu (provider), quy tắc ưu tiên, mức tin cậy và chống nhấp nháy.

enum class Confidence { UNKNOWN, LOW, MEDIUM, HIGH }

// VERIFIED chỉ dành cho nguồn đã đối chiếu biển báo ngoài thực địa. OSM luôn là MAP_DATA.
enum class Verification { VERIFIED, MAP_DATA }

data class LimitClaim(
    val value: Int,
    val source: String,
    val verification: Verification,
    val dataTimeMs: Long,
    val unsure: Boolean = false,
    val maxConfidence: Confidence = Confidence.HIGH,   // trần tin cậy của nguồn
)

interface SpeedLimitProvider {
    val source: String
    val priority: Int          // số lớn được ưu tiên
    // Giới hạn của đường đã ghép, theo chiều xe. null = nguồn này không biết.
    fun claim(road: RoadSegment, direction: Int, nowMs: Long, minuteOfDay: Int): LimitClaim?
}

class OsmSpeedLimitProvider : SpeedLimitProvider {
    override val source = "OpenStreetMap"
    override val priority = 10
    override fun claim(road: RoadSegment, direction: Int, nowMs: Long, minuteOfDay: Int): LimitClaim? {
        val t = tagLimit(road.tags, direction, minuteOfDay)
        return t.value?.let { LimitClaim(it, source, Verification.MAP_DATA, road.fetchedAt, t.unsure) }
    }
}

// Chỗ cắm cho dữ liệu GOFA. GOFA chưa công bố API giới hạn tốc độ (xem docs/speed-limit/GOFA.md) nên
// không có endpoint nào ở đây; khi chưa có client được cấp phép thì provider không trả gì.
fun interface GofaClient {
    fun limitFor(road: RoadSegment, direction: Int): Int?
}

class GofaSpeedLimitProvider(private val client: GofaClient? = null) : SpeedLimitProvider {
    override val source = "GOFA"
    override val priority = 20
    override fun claim(road: RoadSegment, direction: Int, nowMs: Long, minuteOfDay: Int): LimitClaim? =
        client?.limitFor(road, direction)?.let { LimitClaim(it, source, Verification.MAP_DATA, nowMs) }
}

data class Resolved(
    val claim: LimitClaim?,
    val conflict: String? = null,
    val cap: Confidence = Confidence.HIGH,        // trần tin cậy của các nguồn cùng nói giá trị này
    val values: Map<String, Int> = emptyMap(),    // giá trị từng nguồn, để so sánh
)

// Nguồn ưu tiên cao thắng; không lấy lớn nhất hay nhỏ nhất. Khác nhau thì ghi nhận xung đột.
fun resolveClaims(providers: List<SpeedLimitProvider>, road: RoadSegment, direction: Int, nowMs: Long, minuteOfDay: Int): Resolved {
    val claims = providers.sortedByDescending { it.priority }.mapNotNull { it.claim(road, direction, nowMs, minuteOfDay) }
    val top = claims.firstOrNull() ?: return Resolved(null)
    val other = claims.firstOrNull { it.value != top.value }
    return Resolved(
        top, other?.let { "${top.source} ${top.value} ≠ ${it.source} ${it.value}" },
        claims.filter { it.value == top.value }.maxOf { it.maxConfidence },
        claims.associate { it.source to it.value },
    )
}

data class LimitInfo(
    val limit: Int? = null,
    val confidence: Confidence = Confidence.UNKNOWN,
    val source: String = "",
    val roadId: Long = 0,
    val roadName: String = "",
    val direction: Int = 0,
    val distanceM: Int = 0,
    val accuracyM: Int = 0,
    val dataTimeMs: Long = 0,
    val verification: Verification = Verification.MAP_DATA,
    val conflict: String? = null,
    val reason: String = "",      // vì sao chưa chắc chắn (phục vụ gỡ lỗi)
) {
    // Chỉ cảnh báo âm thanh / nháy đỏ khi đủ tin cậy
    val alertLimit: Int? get() = if (confidence >= Confidence.MEDIUM) limit else null
}

private const val DAY = 86_400_000L

// Đánh giá một lần ghép đường
fun evaluate(m: MatchResult, fix: GpsFix, providers: List<SpeedLimitProvider>, nowMs: Long, minuteOfDay: Int): LimitInfo {
    val acc = fix.accuracy.toInt()
    if (fix.accuracy > 50f) return LimitInfo(accuracyM = acc, reason = "GPS quá kém")
    val b = m.best ?: return LimitInfo(accuracyM = acc, reason = "không có đường gần vị trí")
    val r = resolveClaims(providers, b.road, b.direction, nowMs, minuteOfDay)
    val info = LimitInfo(
        roadId = b.road.id, roadName = b.road.name, direction = b.direction, distanceM = b.distM.toInt(), accuracyM = acc,
        conflict = r.conflict,
    )
    val c = r.claim ?: return info.copy(reason = "đường này chưa có maxspeed")

    val low = ArrayList<String>()
    // Đường sát nút có giới hạn khác (hoặc không rõ) thì không được coi là chắc
    if (m.rivals.any { resolveClaims(providers, it.road, it.direction, nowMs, minuteOfDay).claim?.value != c.value })
        low.add("nhiều đường ứng viên")
    // Đường trên cao / bên dưới chồng lên nhau: GPS không phân biệt được tầng
    if (m.candidates.drop(1).any { stacked(b, it, fix) && resolveClaims(providers, it.road, it.direction, nowMs, minuteOfDay).claim?.value != c.value })
        low.add("đường khác tầng ở cùng chỗ")
    // Hai nguồn nói khác nhau và không nguồn nào được xác minh: không cảnh báo
    if (r.conflict != null && c.verification != Verification.VERIFIED) low.add("hai nguồn khác nhau")
    if (fix.accuracy > 25f) low.add("sai số GPS lớn")
    if (b.distM > maxOf(20.0, fix.accuracy * 1.2)) low.add("xa đường")
    val hd = b.headingDiff
    if (hd == null) low.add("chưa rõ hướng") else if (hd > 35.0) low.add("lệch hướng")
    if (c.unsure) low.add("giới hạn có điều kiện")
    if (nowMs - c.dataTimeMs > 180 * DAY) low.add("dữ liệu quá cũ")

    val conf = when {
        low.isNotEmpty() -> Confidence.LOW
        r.cap == Confidence.HIGH && r.conflict == null && fix.accuracy <= 10f && b.distM <= 12.0 && (hd ?: 180.0) <= 20.0 &&
            m.rivals.isEmpty() && nowMs - c.dataTimeMs <= 60 * DAY -> Confidence.HIGH
        else -> Confidence.MEDIUM
    }
    return info.copy(
        limit = c.value, confidence = conf, source = c.source, dataTimeMs = c.dataTimeMs,
        verification = c.verification, reason = low.joinToString(", "),
    )
}

private fun layerOf(r: RoadSegment): Int =
    r.tags["layer"]?.toIntOrNull() ?: if (r.tags["bridge"] != null && r.tags["bridge"] != "no") 1
    else if (r.tags["tunnel"] != null && r.tags["tunnel"] != "no") -1 else 0

private fun stacked(best: Candidate, other: Candidate, fix: GpsFix): Boolean =
    layerOf(best.road) != layerOf(other.road) && !connected(best.road, other.road) &&
        other.distM <= maxOf(15.0, fix.accuracy * 1.5) && (other.headingDiff ?: 0.0) <= 35.0

// Chống nhấp nháy: giá trị mới phải lặp lại 2 lần mới đổi; mất căn cứ thì giữ tối đa 2 lần rồi mới bỏ.
// HIGH cần thêm 3 lần liên tiếp cùng giá trị.
class LimitStabilizer {
    private var shown = LimitInfo()
    private var pendingKey: Pair<Int?, Boolean>? = null
    private var pendingCount = 0
    private var sameCount = 0
    private var misses = 0

    fun reset() { shown = LimitInfo(); pendingKey = null; pendingCount = 0; sameCount = 0; misses = 0 }

    private fun key(i: LimitInfo) = i.limit to (i.confidence >= Confidence.MEDIUM)

    fun push(n: LimitInfo): LimitInfo {
        if (key(n) == key(shown)) {
            pendingKey = null; pendingCount = 0; misses = 0; sameCount++
            shown = n
        } else {
            if (key(n) == pendingKey) pendingCount++ else { pendingKey = key(n); pendingCount = 1 }
            val losing = !key(n).second && key(shown).second
            misses++
            if (pendingCount >= (if (losing) 3 else 2)) {
                shown = n; pendingKey = null; pendingCount = 0; misses = 0; sameCount = 1
            } else if (misses >= 4) {
                // Kết quả đổi liên tục: không giữ giá trị cũ, cũng không chọn đại giá trị mới
                shown = LimitInfo(accuracyM = n.accuracyM, reason = "kết quả chưa ổn định")
                pendingKey = null; pendingCount = 0; misses = 0; sameCount = 0
            }
        }
        return if (shown.confidence == Confidence.HIGH && sameCount < 3) shown.copy(confidence = Confidence.MEDIUM) else shown
    }
}

// Âm báo vượt tốc độ: bật khi quá giới hạn từ 4 km/h, chỉ tắt khi đã về bằng hoặc dưới giới hạn (tránh bật tắt ở ngưỡng),
// và hai tiếng cách nhau ít nhất 8 giây. limit = null (không đủ tin cậy, mất GPS) thì im.
class OverspeedAlert(private val repeatMs: Long = 8000L) {
    var over = false
        private set
    private var lastBeep: Long? = null

    // true = cần kêu ngay bây giờ
    fun update(speed: Int, limit: Int?, soundOn: Boolean, nowMs: Long): Boolean {
        over = limit != null && speed > limit + (if (over) 0 else 3)
        if (!over || !soundOn) return false
        val last = lastBeep
        if (last != null && nowMs - last < repeatMs) return false
        lastBeep = nowMs
        return true
    }
}
