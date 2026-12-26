package vn.navara.launcher

import org.json.JSONArray
import org.json.JSONObject

// ===== Máy tính hành trình (thuần Kotlin, kiểm thử được) =====
// Nguồn tốc độ theo VehicleSnapshot: OBD khi còn mới, nếu không thì GPS. Quãng đường = tích phân tốc độ theo thời gian,
// chỉ giữa hai mẫu liên tiếp cùng nguồn (không trộn OBD và GPS trong một đoạn).

data class TripRecord(
    val id: String,
    val startTime: Long,
    val endTime: Long?,
    val distanceKm: Double = 0.0,
    val drivingTimeMs: Long = 0L,
    val elapsedTimeMs: Long = 0L,
    val maxSpeedKmh: Double = 0.0,
    val obdKm: Double = 0.0,
    val gpsKm: Double = 0.0,
    val speedSamples: Long = 0L,          // 0 = chưa từng có số đo tốc độ: quãng đường là "không có", không phải 0
) {
    /** Tốc độ trung bình khi xe chạy (không tính thời gian đứng yên). null = chưa đủ dữ liệu. */
    val averageSpeedKmh: Double? get() = if (drivingTimeMs < 1000L) null else distanceKm / (drivingTimeMs / 3_600_000.0)
    val distanceSource: String get() = when {
        obdKm > 0.0 && gpsKm > 0.0 -> "OBD+GPS"
        obdKm > 0.0 -> "OBD"
        gpsKm > 0.0 -> "GPS"
        else -> "—"
    }
}

class TripComputer {
    var current: TripRecord? = null; private set
    var history: List<TripRecord> = emptyList(); private set
    /** Tốc độ hiện tại, null = không có dữ liệu tin cậy. */
    var speedKmh: Double? = null; private set
    var speedSource: String = ""; private set

    private var lastMono = -1L          // nhịp trước (đồng hồ đơn điệu)
    private var prevSpeed: Double? = null
    private var prevAt = 0L
    private var prevSource = ""
    private var rejects = 0

    fun start(wallMs: Long) {
        if (current != null) return
        current = TripRecord(id = wallMs.toString(), startTime = wallMs, endTime = null)
        resetSampling()
    }

    /** Kết thúc chuyến và lưu vào lịch sử. Chuyến không đi được mét nào thì bỏ. */
    fun end(wallMs: Long) {
        val c = current ?: return
        if (c.distanceKm > 0.0 || c.drivingTimeMs > 0L) history = (listOf(c.copy(endTime = wallMs)) + history).take(MAX_HISTORY)
        current = null
        resetSampling()
    }

    /** Xoá số liệu chuyến hiện tại, bắt đầu lại từ bây giờ (không lưu lịch sử). */
    fun reset(wallMs: Long) {
        if (current == null) return
        current = null
        start(wallMs)
    }

    fun clearHistory() { history = emptyList() }

    /** Gọi khoảng 1 lần / giây. */
    fun tick(monoMs: Long, speed: Reading) {
        val dt = if (lastMono < 0L) 0L else monoMs - lastMono
        if (lastMono >= 0L && dt <= 0L) return          // cùng một nhịp gọi hai lần: không cộng trùng
        lastMono = monoMs

        var v = speed.value?.toDouble()?.takeIf { speed.trusted && it.isFinite() && it in 0.0..MAX_KMH }
        // Bước nhảy phi lý (hơn 40 km/h mỗi giây): bỏ mẫu; lặp lại nhiều lần thì nhận làm mốc mới nhưng không cộng đoạn đó
        var jumped = false
        val p = prevSpeed
        if (v != null && p != null && speed.source == prevSource) {
            val secs = maxOf(1.0, (monoMs - prevAt) / 1000.0)
            if (Math.abs(v - p) > MAX_STEP_KMH_PER_S * secs) {
                if (++rejects < 3) v = null else jumped = true
            }
        }
        speedKmh = v
        speedSource = if (v == null) "" else speed.source
        val c = current
        if (c != null) {
            var n = c.copy(elapsedTimeMs = c.elapsedTimeMs + maxOf(0L, dt))
            if (v != null) {
                n = n.copy(speedSamples = n.speedSamples + 1, maxSpeedKmh = if (jumped) n.maxSpeedKmh else maxOf(n.maxSpeedKmh, v))
                // Chỉ cộng khi có hai mẫu tin cậy liền nhau, cùng nguồn, không cách quá xa
                if (!jumped && p != null && prevSource == speed.source && dt in 1..MAX_GAP_MS && monoMs - prevAt <= MAX_GAP_MS) {
                    val avg = (p + v) / 2.0
                    if (avg >= MOVING_KMH) {
                        val km = avg * dt / 3_600_000.0
                        n = n.copy(
                            distanceKm = n.distanceKm + km, drivingTimeMs = n.drivingTimeMs + dt,
                            obdKm = n.obdKm + if (speed.source == "OBD") km else 0.0,
                            gpsKm = n.gpsKm + if (speed.source == "GPS") km else 0.0,
                        )
                    }
                }
            }
            current = n
        }
        if (v != null) { prevSpeed = v; prevAt = monoMs; prevSource = speed.source; rejects = 0 }
    }

    private fun resetSampling() { prevSpeed = null; prevSource = ""; rejects = 0 }

    // ----- Lưu / khôi phục -----
    fun toJson(savedWallMs: Long): String = JSONObject().apply {
        put("saved", savedWallMs)
        current?.let { put("current", json(it)) }
        put("history", JSONArray().also { a -> history.forEach { a.put(json(it)) } })
    }.toString()

    /**
     * Khôi phục sau khi mở lại app. Chuyến đang chạy được giữ nguyên quãng đường và thời gian lái; thời gian app tắt
     * chỉ cộng vào "thời gian trôi qua" (nếu đồng hồ hợp lý). Ném lỗi nếu dữ liệu hỏng.
     */
    fun restore(text: String, wallMs: Long) {
        val o = JSONObject(text)
        val saved = o.optLong("saved", 0L)
        val gap = (wallMs - saved).takeIf { saved > 0L && it in 0L..MAX_RESTORE_GAP_MS } ?: 0L
        val h = o.optJSONArray("history")
        history = if (h == null) emptyList() else (0 until h.length()).map { record(h.getJSONObject(it)) }
        current = o.optJSONObject("current")?.let { record(it) }?.let { it.copy(elapsedTimeMs = it.elapsedTimeMs + gap) }
        lastMono = -1L
        resetSampling()
    }

    private fun json(r: TripRecord) = JSONObject().apply {
        put("id", r.id); put("start", r.startTime); r.endTime?.let { put("end", it) }
        put("km", r.distanceKm); put("driveMs", r.drivingTimeMs); put("elapsedMs", r.elapsedTimeMs)
        put("max", r.maxSpeedKmh); put("obdKm", r.obdKm); put("gpsKm", r.gpsKm); put("samples", r.speedSamples)
    }

    private fun record(o: JSONObject) = TripRecord(
        id = o.getString("id"), startTime = o.getLong("start"), endTime = if (o.has("end")) o.getLong("end") else null,
        distanceKm = o.getDouble("km"), drivingTimeMs = o.getLong("driveMs"), elapsedTimeMs = o.getLong("elapsedMs"),
        maxSpeedKmh = o.getDouble("max"), obdKm = o.optDouble("obdKm", 0.0), gpsKm = o.optDouble("gpsKm", 0.0),
        speedSamples = o.optLong("samples", 0L),
    )

    companion object {
        const val MAX_KMH = 250.0
        const val MAX_STEP_KMH_PER_S = 40.0
        const val MOVING_KMH = 3.0              // dưới mức này coi là đứng yên (GPS đứng yên vẫn trôi vài km/h)
        const val MAX_GAP_MS = 5_000L
        const val MAX_HISTORY = 50
        const val MAX_RESTORE_GAP_MS = 7L * 24 * 3_600_000L
    }
}
