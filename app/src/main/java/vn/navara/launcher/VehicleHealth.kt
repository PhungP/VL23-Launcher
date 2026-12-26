package vn.navara.launcher

// ===== Sức khoẻ xe: chỉ tổng hợp từ dữ liệu OBD dùng chung (thuần Kotlin, kiểm thử được) =====

data class HealthMetric(val label: String, val unit: String, val reading: Reading) {
    /** Chuỗi hiển thị; không bao giờ đổi "không có" thành 0. */
    fun valueText(): String = reading.value?.let {
        (if (unit == "V") "%.1f".format(java.util.Locale.US, it) else "%.0f".format(java.util.Locale.US, it)) + " " + unit
    } ?: "—"

    fun statusText(): String = when (reading.status) {
        DataStatus.STALE -> "Quá hạn (" + (ageMs / 1000) + " giây trước)"
        DataStatus.REAL_TIME -> "Trực tiếp • " + reading.source
        else -> reading.status.label
    }

    var ageMs = 0L; internal set
}

data class VehicleHealthSnapshot(
    val timestampMs: Long,
    val connectionState: ObdLink,
    val ecuResponding: Boolean,
    val metrics: List<HealthMetric>,
)

object VehicleHealth {
    fun build(d: ObdData, now: Long): VehicleHealthSnapshot {
        fun metric(label: String, unit: String, key: String, pid: String?): HealthMetric {
            val s = d.samples[key]
            val reading = when {
                s != null -> Reading.classify(s.value, unit, s.source, DataKind.MEASURED, s.atMs, now, s.ttlMs)
                pid != null && d.supportedPids != null && pid !in d.supportedPids -> Reading(null, unit, DataStatus.UNSUPPORTED, 0L, "OBD")
                else -> Reading.unavailable(unit, "OBD")
            }
            return HealthMetric(label, unit, reading).also { if (s != null) it.ageMs = now - s.atMs }
        }
        val ecu = d.link == ObdLink.DATA && listOf("rpm", "speed").any { d.samples[it]?.fresh(now) == true }
        return VehicleHealthSnapshot(
            now, d.link, ecu,
            listOf(
                metric("Điện áp ắc quy", "V", "volt", null),
                metric("Nhiệt độ nước làm mát", "°C", "coolant", "05"),
                metric("Nhiệt độ khí nạp", "°C", "iat", "0F"),
                metric("Tải động cơ", "%", "load04", "04"),
            ),
        )
    }
}
