package vn.navara.launcher

// ===== Mã lỗi OBD-II: CHỈ ĐỌC (dịch vụ 03, 07, 0A). Ứng dụng không xoá mã, không gửi lệnh điều khiển ECU. =====

/** Kết quả đọc một dịch vụ: codes == null nghĩa là KHÔNG đọc được (khác với danh sách rỗng). */
data class DtcList(val codes: List<String>?, val note: String = "")

data class DtcState(
    val busy: Boolean = false,
    val scannedAtMs: Long = 0L,          // giờ đồng hồ, để hiển thị
    val error: String = "",
    val stored: DtcList? = null,         // 03: mã đã lưu
    val pending: DtcList? = null,        // 07: mã đang chờ xác nhận
    val permanent: DtcList? = null,      // 0A: mã vĩnh viễn (nhiều xe không hỗ trợ)
)

object Dtc {
    /** Hai byte -> mã. 2 bit đầu chọn chữ P C B U, 2 bit tiếp là chữ số, còn lại là 3 chữ số hex. */
    fun decode(a: Int, b: Int): String =
        "PCBU"[(a shr 6) and 3].toString() + ((a shr 4) and 3) + Integer.toHexString(a and 0xF).uppercase() + "%02X".format(b)

    /**
     * @param service 0x03, 0x07 hoặc 0x0A
     * @param can true = giao thức CAN (byte đầu là số mã), false = giao thức cũ (mỗi dòng 3 cặp byte), null = tự đoán
     */
    fun parse(raw: String, service: Int = 0x03, can: Boolean? = null): DtcList {
        val up = raw.uppercase()
        val head = "%02X".format(service + 0x40)
        val msgs = elmMessages(raw).filter { it.startsWith(head) }
        if (msgs.isEmpty()) {
            val why = when {
                up.replace(" ", "").contains("NODATA") -> "ECU không trả lời dịch vụ này"
                up.replace(" ", "").startsWith("7F") -> "ECU từ chối / không hỗ trợ"
                else -> "Trả lời không hợp lệ: " + raw.trim().take(30)
            }
            return DtcList(null, why)
        }
        val out = LinkedHashSet<String>()
        for (m in msgs) {
            val bytes = m.substring(2).chunked(2).filter { it.length == 2 }.map { it.toInt(16) }
            if (bytes.isEmpty()) continue
            val isCan = can ?: (bytes.size % 2 == 1)
            val pairs = if (isCan) bytes.drop(1).take(bytes[0] * 2) else bytes
            if (isCan && pairs.size < bytes[0] * 2) return DtcList(null, "Trả lời bị thiếu byte")
            for (p in pairs.chunked(2)) if (p.size == 2 && (p[0] != 0 || p[1] != 0)) out.add(decode(p[0], p[1]))
        }
        return DtcList(out.toList())
    }

    private val KNOWN = mapOf(
        "P0087" to "Áp suất nhiên liệu ray quá thấp", "P0088" to "Áp suất nhiên liệu ray quá cao",
        "P0101" to "Cảm biến lưu lượng khí nạp (MAF) bất thường", "P0113" to "Cảm biến nhiệt độ khí nạp: tín hiệu cao",
        "P0117" to "Cảm biến nhiệt độ nước: tín hiệu thấp", "P0118" to "Cảm biến nhiệt độ nước: tín hiệu cao",
        "P0128" to "Nước làm mát không đạt nhiệt độ làm việc (van hằng nhiệt)", "P0133" to "Cảm biến oxy phản ứng chậm (dãy 1, cảm biến 1)",
        "P0171" to "Hỗn hợp nhiên liệu quá nghèo (dãy 1)", "P0172" to "Hỗn hợp nhiên liệu quá đậm (dãy 1)",
        "P0234" to "Áp suất tăng áp quá cao", "P0299" to "Áp suất tăng áp thấp",
        "P0300" to "Bỏ máy ngẫu nhiên nhiều xy lanh", "P0301" to "Bỏ máy xy lanh 1", "P0302" to "Bỏ máy xy lanh 2",
        "P0303" to "Bỏ máy xy lanh 3", "P0304" to "Bỏ máy xy lanh 4", "P0335" to "Cảm biến vị trí trục khuỷu",
        "P0401" to "Lưu lượng tuần hoàn khí xả (EGR) không đủ", "P0420" to "Hiệu suất bộ xúc tác thấp (dãy 1)",
        "P0442" to "Rò rỉ nhỏ hệ thống hơi nhiên liệu", "P0455" to "Rò rỉ lớn hệ thống hơi nhiên liệu",
        "P0500" to "Cảm biến tốc độ xe", "P0562" to "Điện áp hệ thống thấp", "P0563" to "Điện áp hệ thống cao",
        "P2002" to "Hiệu suất bộ lọc hạt diesel (DPF) thấp", "P2463" to "Bộ lọc hạt diesel tích nhiều muội",
        "U0100" to "Mất liên lạc với bộ điều khiển động cơ", "U0101" to "Mất liên lạc với bộ điều khiển hộp số",
        "U0121" to "Mất liên lạc với bộ điều khiển ABS",
    )

    fun describe(code: String): String {
        KNOWN[code]?.let { return it }
        val family = when (code.firstOrNull()) {
            'P' -> "Động cơ / truyền động"; 'C' -> "Khung gầm"; 'B' -> "Thân xe"; 'U' -> "Mạng liên lạc giữa các hộp điều khiển"
            else -> "Không rõ"
        }
        val d = code.getOrNull(1)
        val owner = if (d == '1' || (d == '3' && code.startsWith("P3") && (code.getOrNull(2) ?: '0') < '4')) "mã riêng của hãng" else "chưa có mô tả, tra theo tài liệu sửa chữa"
        return "$family: $owner"
    }
}
