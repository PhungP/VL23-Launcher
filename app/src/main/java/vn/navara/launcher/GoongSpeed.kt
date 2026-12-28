package vn.navara.launcher

import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

// Goong Speed Limit API (nguồn bổ sung, người dùng tự bật và tự nhập khoá). Không phụ thuộc Android để kiểm thử trên JVM.
// Theo tài liệu: https://help.goong.io/kb/rest-api/speed-limit/speed-limit-canh-bao-gioi-han-toc-do/
//   GET https://speedlimit.goong.io/api/v1/speedlimit?lat=&lon=&bearing=&api_key=
// CHƯA kiểm chứng bằng khoá thật (xem docs/speed-limit/GOONG_INTEGRATION.md).
// Kết quả chỉ giữ trong RAM: tài liệu không nói có được lưu lại hay dùng offline.

const val GOONG_SPEED_URL = "https://speedlimit.goong.io/api/v1/speedlimit"
const val GOONG_SOURCE = "Goong"

data class GoongConfig(
    val enabled: Boolean = false,
    val key: String = "",
    val dailyBudget: Int = 100,
    val monthlyBudget: Int = 1000,
    val perSecond: Int = 1,
    val preferGoong: Boolean = true,     // khi khác OSM thì hiện số của nguồn nào (vẫn không cảnh báo)
) {
    val active: Boolean get() = enabled && key.isNotBlank()
}

data class GoongAnswer(val maxSpeed: Int?, val name: String, val bearing: Double?, val lat: Double?, val lon: Double?)

// null = không phải phản hồi hợp lệ. Trường "distance" không dùng: tài liệu ghi km nhưng số mẫu khớp với mét.
fun parseGoong(body: String): GoongAnswer? = try {
    val j = JSONObject(body)
    fun num(k: String): Double? = j.optDouble(k).takeIf { !it.isNaN() }
    if (!j.has("max_speed") && !j.has("latitude")) null
    else GoongAnswer(
        num("max_speed")?.takeIf { it == Math.floor(it) && it >= 5 && it <= 150 }?.toInt(),
        j.optString("name"), num("bearing"), num("latitude"), num("longitude"),
    )
} catch (e: org.json.JSONException) {
    null
}

// Chỉ nhận câu trả lời nếu điểm Goong trả về nằm trên đúng đường đã ghép và cùng hướng
fun goongRejectReason(a: GoongAnswer, road: RoadSegment, bearing: Double): String? {
    if (a.maxSpeed == null) return "thiếu max_speed"
    val la = a.lat ?: return "thiếu toạ độ"
    val lo = a.lon ?: return "thiếu toạ độ"
    if (project(road, la, lo).distM > 20.0) return "điểm trả về không nằm trên đường đang đi"
    val b = a.bearing ?: return "thiếu hướng"
    if (headingDiff(b, bearing) > 45.0) return "hướng không khớp"
    return null
}

data class HttpReply(val code: Int, val body: String)

// Ném IOException khi mất mạng hoặc quá thời gian
fun interface GoongClient {
    fun get(lat: Double, lon: Double, bearing: Int, key: String): HttpReply
}

// Nơi lưu bộ đếm lượt gọi (SharedPreferences trên máy)
interface UsageStore {
    fun read(name: String): Int
    fun write(name: String, value: Int)
}

// Đếm số request đã gửi theo ngày, tháng và tổng. Đây là giới hạn của ứng dụng, không thay cho hạn mức của Goong.
class UsageMeter(private val store: UsageStore) {
    fun today(day: String) = store.read("d_$day")
    fun month(day: String) = store.read("m_" + day.take(7))
    fun total() = store.read("total")

    fun allowed(day: String, c: GoongConfig) = today(day) < c.dailyBudget && month(day) < c.monthlyBudget

    fun nearLimit(day: String, c: GoongConfig) = today(day) * 10 >= c.dailyBudget * 8 || month(day) * 10 >= c.monthlyBudget * 8

    @Synchronized
    fun count(day: String) {
        store.write("d_$day", today(day) + 1)
        store.write("m_" + day.take(7), month(day) + 1)
        store.write("total", total() + 1)
    }
}

enum class GoongOutcome { OK, REJECTED, ERROR, AUTH, RATE_LIMITED, BUDGET, SKIPPED }

private data class Cached(val value: Int?, val at: Long, val lat: Double, val lon: Double, val ttlMs: Long)

private const val HOUR = 3_600_000L

class GoongSpeedLimitProvider(
    private val client: GoongClient,
    private val meter: UsageMeter,
    @Volatile var config: GoongConfig = GoongConfig(),
) : SpeedLimitProvider {
    override val source = GOONG_SOURCE
    override val priority: Int get() = if (config.preferGoong) 20 else 5     // OSM = 10

    private val cache = ConcurrentHashMap<String, Cached>()
    private val failures = HashMap<String, Int>()
    private var lastCall = 0L
    private var pausedUntil = 0L
    private var badKey = ""

    @Volatile var message = ""
        private set

    private fun key(road: RoadSegment, direction: Int) = "${road.id}:$direction"

    override fun claim(road: RoadSegment, direction: Int, nowMs: Long, minuteOfDay: Int): LimitClaim? {
        if (!config.enabled) return null
        val c = cache[key(road, direction)] ?: return null
        if (nowMs - c.at > c.ttlMs) return null
        // Chưa đối chiếu thực địa: một mình Goong tối đa MEDIUM
        return c.value?.let { LimitClaim(it, source, Verification.MAP_DATA, c.at, maxConfidence = Confidence.MEDIUM) }
    }

    // Có nên tốn một lượt gọi cho vị trí này không (chưa tính ngân sách)
    fun wants(road: RoadSegment, direction: Int, lat: Double, lon: Double, nowMs: Long): Boolean {
        val cfg = config
        if (!cfg.active || cfg.key == badKey || nowMs < pausedUntil) return false
        if (nowMs - lastCall < maxOf(3000L, 1000L / cfg.perSecond.coerceAtLeast(1))) return false
        val c = cache[key(road, direction)] ?: return true
        if (nowMs - c.at > c.ttlMs) return true
        // Cùng một đường rất dài: đi xa điểm đã hỏi thì giới hạn có thể đã đổi
        return metres(c.lat, c.lon, lat, lon) > 500.0
    }

    // Gọi một lần (chặn luồng, chỉ gọi từ luồng nền). force = người dùng bấm làm mới.
    @Synchronized
    fun fetch(road: RoadSegment, direction: Int, lat: Double, lon: Double, bearing: Double, nowMs: Long, day: String, force: Boolean = false): GoongOutcome {
        val cfg = config
        if (!cfg.active) return GoongOutcome.SKIPPED
        if (force) { badKey = ""; pausedUntil = 0 }
        if (!force && !wants(road, direction, lat, lon, nowMs)) return GoongOutcome.SKIPPED
        if (force && nowMs - lastCall < 3000L) return GoongOutcome.SKIPPED
        if (!meter.allowed(day, cfg)) { message = "Đã đạt ngân sách gọi Goong, tạm ngừng"; return GoongOutcome.BUDGET }
        val k = key(road, direction)
        lastCall = nowMs
        meter.count(day)      // tính cả request lỗi để không gọi quá mức
        val reply = try {
            client.get(lat, lon, Math.round(bearing).toInt() % 360, cfg.key)
        } catch (e: java.io.IOException) {
            return failed(k, lat, lon, nowMs, "Không gọi được Goong (mạng hoặc quá thời gian)")
        }
        return when {
            reply.code == 401 || reply.code == 403 -> {
                badKey = cfg.key
                message = "Goong từ chối khoá (HTTP ${reply.code}): kiểm tra khoá và quyền dùng Speed Limit API"
                GoongOutcome.AUTH
            }
            reply.code == 429 -> {
                pausedUntil = nowMs + HOUR
                message = "Goong báo quá hạn mức (HTTP 429), nghỉ 1 giờ"
                GoongOutcome.RATE_LIMITED
            }
            reply.code != 200 -> failed(k, lat, lon, nowMs, "Goong trả lỗi HTTP ${reply.code}")
            else -> {
                failures.remove(k)
                val a = parseGoong(reply.body)
                val why = if (a == null) "phản hồi không đúng định dạng" else goongRejectReason(a, road, bearing)
                if (why == null) {
                    cache[k] = Cached(a!!.maxSpeed, nowMs, lat, lon, 24 * HOUR)
                    message = "Goong: ${a.maxSpeed} (${a.name})"
                    GoongOutcome.OK
                } else {
                    cache[k] = Cached(null, nowMs, lat, lon, HOUR)    // nhớ cả câu trả lời không dùng được
                    message = "Bỏ kết quả Goong: $why"
                    GoongOutcome.REJECTED
                }
            }
        }
    }

    // Lỗi tạm thời: thử lại tối đa một lần sau 30 giây, hỏng tiếp thì bỏ qua đường này 1 giờ
    private fun failed(k: String, lat: Double, lon: Double, nowMs: Long, text: String): GoongOutcome {
        val n = (failures[k] ?: 0) + 1
        failures[k] = n
        message = text
        if (n >= 2) { failures.remove(k); cache[k] = Cached(null, nowMs, lat, lon, HOUR) }
        else pausedUntil = nowMs + 30_000L
        return GoongOutcome.ERROR
    }

    private fun metres(a: Double, b: Double, c: Double, d: Double): Double =
        Math.hypot((c - a) * 110574.0, (d - b) * 111320.0 * Math.cos(Math.toRadians(a)))
}
