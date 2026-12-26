package vn.navara.launcher

// ===== Lớp dữ liệu xe dùng chung (thuần Kotlin, kiểm thử được) =====
// Mỗi thông số giữ giá trị, thời điểm nhận và hạn dùng RIÊNG: PID này trả lời không làm "mới" PID khác.

/** Đồng hồ đơn điệu (ms): không nhảy khi Tbox chỉnh giờ theo mạng / GPS. */
fun monoMs(): Long = System.nanoTime() / 1_000_000L

/** Một giá trị hợp lệ vừa đọc được. Giá trị sai / bị lọc không tạo mẫu nên không làm mới thời điểm. */
data class PidSample(val value: Float, val atMs: Long, val ttlMs: Long, val source: String) {
    fun fresh(nowMs: Long) = nowMs - atMs <= ttlMs
}

/** Hạn dùng theo nhịp hỏi của từng nhóm thông số. */
object PidTtl {
    const val FAST = 3_000L      // vòng tua, tốc độ: hỏi mỗi vòng
    const val MID = 6_000L       // MAP / tăng áp, PID nuôi thanh tải: hỏi cách vòng
    const val WATCH = 15_000L    // nhiệt độ nước, khí nạp, tải PID 04, điện áp: được đảm bảo hỏi vài giây một lần
    const val SLOW = 120_000L    // thông số còn lại hỏi xoay vòng, có thể vài chục giây mới tới lượt
    const val TORQUE = 6_000L    // nguồn Torque Pro

    fun of(key: String): Long = when (key) {
        "rpm", "speed" -> FAST
        "map", "boost", "pedal", "torque" -> MID
        "coolant", "iat", "load04", "volt" -> WATCH
        else -> SLOW
    }
}

/** Trạng thái kết nối OBD. Nối được Bluetooth (ADAPTER_CONNECTED) chưa có nghĩa là ECU đã trả lời. */
enum class ObdLink(val label: String) {
    DISCONNECTED("Đã ngắt"),
    CONNECTING("Đang kết nối"),
    ADAPTER_CONNECTED("Đã nối adapter"),
    ECU_INIT("Đang khởi tạo ECU"),
    DATA("Đang có dữ liệu"),
    STALE("Dữ liệu quá hạn"),
    RECONNECTING("Đang nối lại"),
    ERROR("Lỗi");

    fun on(e: ObdEvent): ObdLink = when {
        e == ObdEvent.MANUAL_STOP -> DISCONNECTED
        e == ObdEvent.START -> CONNECTING
        this == DISCONNECTED -> DISCONNECTED          // đã ngắt thủ công: bỏ qua sự kiện đến muộn
        else -> when (e) {
            ObdEvent.BT_UNAVAILABLE, ObdEvent.ADAPTER_NOT_FOUND -> ERROR
            ObdEvent.ADAPTER_OPENED -> ADAPTER_CONNECTED
            ObdEvent.ECU_INIT -> ECU_INIT
            ObdEvent.DATA -> DATA
            ObdEvent.DATA_EXPIRED -> if (this == DATA) STALE else this
            ObdEvent.LINK_LOST -> RECONNECTING
            else -> this
        }
    }
}

enum class ObdEvent { START, BT_UNAVAILABLE, ADAPTER_NOT_FOUND, ADAPTER_OPENED, ECU_INIT, DATA, DATA_EXPIRED, LINK_LOST, MANUAL_STOP }

/**
 * Ghép trả lời của ELM327 (ATH0) thành các bản tin hex. Trả lời CAN nhiều khung có dạng:
 *   00B / 0:417803... / 1:...   (dòng đầu là số byte, các dòng sau đánh số khung)
 * Khung thiếu (bản tin chưa đủ số byte) bị bỏ.
 */
fun elmMessages(raw: String): List<String> {
    val out = ArrayList<String>()
    var want = 0
    val buf = StringBuilder()
    fun hex(s: String) = s.isNotEmpty() && s.all { it in '0'..'9' || it in 'A'..'F' }
    for (line0 in raw.uppercase().split('\r', '\n')) {
        val line = line0.replace(" ", "").trim()
        if (line.length >= 2 && line[1] == ':') {
            val part = line.substring(2)
            if (want > 0 && hex(part)) {
                buf.append(part)
                if (buf.length >= want) { out.add(buf.substring(0, want)); want = 0; buf.clear() }
            }
        } else if (line.length == 3 && hex(line)) {
            want = line.toInt(16) * 2
            buf.clear()
        } else if (hex(line)) out.add(line)
    }
    return out
}
