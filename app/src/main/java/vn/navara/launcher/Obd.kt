package vn.navara.launcher

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException
import java.util.UUID
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

data class ObdData(
    val speed: Int = 0,
    val rpm: Int = 0,
    val coolant: Int? = null,
    val load: Int? = null,
    val intake: Int? = null,
    val volt: Float? = null,
    val boost: Float? = null,
    val ambient: Int? = null,
    val gear: Int? = null,        // số đang cài (1..7)
    val gearEst: Boolean = false, // true = suy ra từ vòng tua/tốc độ, không phải đọc trực tiếp từ xe
    val ex: Map<String, Float> = emptyMap(),   // mọi thông số mở rộng đọc được từ xe (khoá theo tên) cho trang theo dõi OBD
    val pidCount: Int = 0,                      // số PID mà xe báo là hỗ trợ
    val status: String = "Chưa kết nối OBD",
    val link: ObdLink = ObdLink.DISCONNECTED,
    val samples: Map<String, PidSample> = emptyMap(),   // giá trị hợp lệ gần nhất của từng thông số, mỗi cái một thời điểm
    val supportedPids: Set<String>? = null,             // null = chưa biết xe hỗ trợ PID nào
) {
    /** Xoá khỏi giao diện các giá trị đã quá hạn (mẫu vẫn giữ để màn hình Sức khoẻ xe ghi "Quá hạn"). */
    fun expired(now: Long): ObdData {
        fun old(k: String) = samples[k]?.let { !it.fresh(now) } ?: false
        val drop = HashSet<String>()
        for (k in ex.keys) if (old(k)) drop.add(k)
        if (old("status")) { drop.add("mil"); drop.add("dtc") }
        if (old("torque")) { drop.add("torqueNm"); drop.add("power") }
        if (old("fuelRate") || old("speed")) drop.add("lper100")
        return copy(
            coolant = if (old("coolant")) null else coolant, load = if (old("load")) null else load,
            intake = if (old("iat")) null else intake, volt = if (old("volt")) null else volt,
            boost = if (old("boost")) null else boost, ambient = if (old("ambient")) null else ambient,
            ex = if (drop.isEmpty()) ex else ex - drop,
        )
    }
}

interface Transport {
    val label: String
    suspend fun request(cmd: String, timeoutMs: Long = 3000): String
    fun close()
}

private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
private val CCC: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

// Tên adapter thường gặp (iCar/Vgate hay hiện là "Android-Vlink" hoặc "IOS-Vlink")
fun looksLikeObd(name: String?) =
    name != null && Regex("icar|vgate|obd|elm|v-link|vlink", RegexOption.IGNORE_CASE).containsMatchIn(name)

// Một thông số OBD mode 01: pid, tên khoá, số byte dữ liệu tối thiểu, công thức giải mã (SAE J1979)
private class Pid(val pid: String, val key: String, val n: Int, val f: (List<Int>) -> Float)

private fun u16(b: List<Int>) = b[0] * 256 + b[1]

private val PIDS = listOf(
    Pid("0C", "rpm", 2) { u16(it) / 4f },
    Pid("0D", "speed", 1) { it[0].toFloat() },
    Pid("0B", "map", 1) { it[0].toFloat() },
    Pid("04", "load04", 1) { it[0] * 100f / 255f },
    Pid("49", "pedal", 1) { it[0] * 100f / 255f },
    Pid("62", "torque", 1) { it[0] - 125f },
    Pid("05", "coolant", 1) { it[0] - 40f },
    Pid("0F", "iat", 1) { it[0] - 40f },
    Pid("5C", "oil", 1) { it[0] - 40f },
    Pid("10", "maf", 2) { u16(it) / 100f },
    Pid("11", "throttle", 1) { it[0] * 100f / 255f },
    Pid("78", "egt", 3) { (it[1] * 256 + it[2]) / 10f - 40f },
    Pid("23", "rail", 2) { u16(it) * 0.01f },
    Pid("5E", "fuelRate", 2) { u16(it) / 20f },
    Pid("61", "torqueDemand", 1) { it[0] - 125f },
    Pid("8E", "friction", 1) { it[0] - 125f },
    Pid("63", "torqueRef", 2) { u16(it).toFloat() },
    Pid("0E", "timing", 1) { it[0] / 2f - 64f },
    Pid("2C", "egr", 1) { it[0] * 100f / 255f },
    Pid("43", "abs43", 2) { u16(it) * 100f / 255f },
    Pid("46", "ambient", 1) { it[0] - 40f },
    Pid("33", "baro", 1) { it[0].toFloat() },
    Pid("42", "ctrlVolt", 2) { u16(it) / 1000f },
    Pid("2F", "fuelLevel", 1) { it[0] * 100f / 255f },
    Pid("1F", "runtime", 2) { u16(it).toFloat() },
    Pid("31", "distClear", 2) { u16(it).toFloat() },
    Pid("21", "distMil", 2) { u16(it).toFloat() },
    Pid("30", "warmups", 1) { it[0].toFloat() },
    Pid("A6", "odo", 4) { ((it[0].toLong() shl 24) or (it[1].toLong() shl 16) or (it[2].toLong() shl 8) or it[3].toLong()) / 10f },
    Pid("4A", "pedalE", 1) { it[0] * 100f / 255f },
    Pid("4C", "throttleCmd", 1) { it[0] * 100f / 255f },
    Pid("45", "relThrottle", 1) { it[0] * 100f / 255f },
    Pid("5D", "injTiming", 2) { u16(it) / 128f - 210f },
    Pid("0A", "fuelPress", 1) { it[0] * 3f },
    // PID của xe xăng: hiệu chỉnh nhiên liệu ngắn/dài hạn, nhiệt độ bộ xúc tác, hệ số lambda lệnh
    Pid("06", "stft", 1) { (it[0] - 128) * 100f / 128f },
    Pid("07", "ltft", 1) { (it[0] - 128) * 100f / 128f },
    Pid("3C", "catTemp", 2) { u16(it) / 10f - 40f },
    Pid("44", "lambda", 2) { u16(it) * 2f / 65536f },
    Pid("01", "status", 1) { it[0].toFloat() },
)

object ObdManager {
    const val OK = "OBD đã kết nối"
    private val _data = MutableStateFlow(ObdData())
    val data: StateFlow<ObdData> = _data

    // Mã lỗi: đọc xen vào vòng hỏi thông số, chỉ khi nối trực tiếp adapter OBD (không qua Torque). Không bao giờ xoá mã.
    val dtc = MutableStateFlow(DtcState())
    @Volatile private var dtcWant = false

    fun requestDtc() {
        if (source == 1) { dtc.value = DtcState(error = "Đọc mã lỗi cần nối trực tiếp adapter OBD, không dùng được với nguồn Torque Pro"); return }
        if (_data.value.link != ObdLink.DATA) { dtc.value = DtcState(error = "Chưa có liên lạc với ECU, hãy bật điện hoặc nổ máy rồi thử lại"); return }
        dtc.value = DtcState(busy = true)
        dtcWant = true
    }

    private suspend fun readDtc(t: Transport) {
        try {
            // ATDPN: số giao thức ("A6" = tự động, số 6). 6..C là CAN, định dạng mã lỗi khác các giao thức cũ
            val pn = soft(t, "ATDPN", 2000)?.trim()?.uppercase()?.removePrefix("A")?.firstOrNull()
            val can = pn?.digitToIntOrNull(16)?.let { it >= 6 }
            suspend fun read(svc: Int): DtcList =
                soft(t, "%02X".format(svc), 6000)?.let { Dtc.parse(it, svc, can) } ?: DtcList(null, "Hết giờ chờ ECU")
            val s = read(0x03); val p = read(0x07); val perm = read(0x0A)
            dtc.value = DtcState(scannedAtMs = System.currentTimeMillis(), stored = s, pending = p, permanent = perm,
                error = if (s.codes == null) "Không đọc được mã lỗi đã lưu: " + s.note else "")
        } finally {
            if (dtc.value.busy) dtcFailed("Mất kết nối khi đang đọc mã lỗi")
        }
    }

    private fun dtcFailed(why: String) { dtcWant = false; dtc.value = DtcState(error = why) }

    private const val ECU_TRIES = 10
    private const val EMPTY_LIMIT = 30
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var source = 0
    /** Lần cuối nhận được dữ liệu thật từ ECU / Torque (để biết dữ liệu còn mới hay đã cũ). */
    @Volatile var lastRxMs = 0L; private set
    private var baro = 101

    // Nguồn cho thanh "engine load": 0 tự động (mô-men → chân ga → tính toán), 1 tính toán PID 04, 2 chân ga PID 49, 3 mô-men PID 62
    @Volatile var loadSource = 0

    // Bộ lọc loại giá trị nhảy bất thường (ví dụ nhiệt độ nước đột ngột về -40°C)
    private val lastGood = HashMap<String, Float>()
    private val pending = HashMap<String, Pair<Float, Int>>()
    private val med = ArrayDeque<Float>()
    private var suffix = ""   // "1" = bảo ELM327 chỉ chờ 1 phản hồi, nhanh hơn
    private var rr = 0
    private var zeroRpm = 0   // số lần liên tiếp đọc ra vòng tua 0

    // ---- Số đang cài ----
    // Hộp số tự động 7 cấp Navara NP300 (tỉ số theo tài liệu Nissan), cầu 3.357. Chu vi lốp 255/60R18 ~ 2.398 m.
    // Nếu lắp lốp khác, sửa TIRE_M (mét) cho khớp thì số hiển thị mới chuẩn.
    // Bảng tỉ số, cầu cuối và chu vi lốp lấy từ hồ sơ xe đang chọn (Cài đặt > Hồ sơ xe)
    @Volatile private var prof: VehicleProfile = Vehicles.current
    private val GEAR: DoubleArray get() = prof.gearRatios
    private val FINAL_DRIVE: Double get() = prof.finalDrive
    private val TIRE_M: Double get() = prof.tireM
    private var a4Fail = 0          // số lần PID 01A4 (số thực tế theo chuẩn J1979) không có phản hồi
    private var hwGear: Int? = null // số đọc trực tiếp từ xe qua PID 01A4 (nếu xe hỗ trợ)
    private var gCand: Int? = null
    private var gCnt = 0

    private fun st(m: String, e: ObdEvent? = null) = _data.update { it.copy(status = m, link = if (e == null) it.link else it.link.on(e)) }

    /** Người dùng tự ngắt: không tự nối lại cho tới khi bấm kết nối (restart). */
    @Volatile var manualOff = false; private set

    // Đổi sang hồ sơ xe khác: dùng bảng tỉ số mới, bỏ kết quả cấp số cũ để tính lại từ đầu
    fun applyProfile(p: VehicleProfile) {
        val protoChanged = p.obdProtocol != prof.obdProtocol
        prof = p
        priIdx = 0
        hwGear = null; a4Fail = 0; gCand = null; gCnt = 0; kEma = 0.0
        _data.update { it.copy(gear = null, gearEst = true) }
        // Đổi giao thức OBD cố định thì phải khởi tạo lại adapter; các thay đổi khác giữ nguyên kết nối
        if (protoChanged && source == 0 && !manualOff) appCtx?.let { restart(it, source) }
    }

    // Gọi khi dựng giao diện: đang chạy đúng nguồn rồi thì giữ nguyên kết nối, không ngắt nối lại
    fun ensure(ctx: Context, src: Int) {
        if (source == src && (manualOff || job?.isActive == true)) return
        restart(ctx, src)
    }

    // Socket đang nối dở: connect() chặn luồng, không huỷ được bằng coroutine nên phải đóng socket để nhả ra
    @Volatile private var connecting: BluetoothSocket? = null

    @Volatile private var generation = 0

    fun disconnect() {
        manualOff = true
        stopJob()
        if (dtc.value.busy) dtcFailed("Đã ngắt OBD")
        _data.value = ObdData(status = "Đã ngắt OBD (bấm Kết nối lại để dùng)", link = ObdLink.DISCONNECTED)
    }

    private fun stopJob() {
        generation++
        job?.cancel()
        connecting?.let { runCatching { it.close() } }
        TorqueServer.stop()
        job = null
    }

    fun restart(ctx: Context, src: Int) {
        stopJob()
        manualOff = false
        if (dtc.value.busy) dtcFailed("Đã khởi động lại kết nối OBD")
        source = src
        a4Fail = 0; hwGear = null; gCand = null; gCnt = 0
        lastGood.clear(); pending.clear(); med.clear(); suffix = ""; rr = 0; zeroRpm = 0; gearNullSince = 0L; kEma = 0.0
        _data.value = ObdData(link = ObdLink.DISCONNECTED.on(ObdEvent.START))
        lastRxMs = 0L
        stats.reset(); adapterLabel = ""
        start(ctx)
    }

    @Volatile private var appCtx: Context? = null
    private var priIdx = 0

    fun start(ctx: Context) {
        appCtx = ctx.applicationContext
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        job = scope.launch { if (source == 1) runTorque() else runDirect(app) }
    }

    // ---------- Nguồn Torque Pro (web upload) ----------
    private suspend fun runTorque() {
        st("Torque Pro: chờ dữ liệu…")
        TorqueServer.start(scope) { fromTorque(it) }
        while (currentCoroutineContext().isActive) {
            delay(2000)
            val hit = TorqueServer.lastHit
            if (hit == 0L) st("Torque Pro: chưa nhận dữ liệu (bật Upload trong Torque)")
            else {
                val now = monoMs()
                _data.update { d ->
                    if (d.samples.values.none { it.fresh(now) })
                        d.expired(now).copy(status = "Torque Pro: mất dữ liệu", link = d.link.on(ObdEvent.DATA_EXPIRED))
                    else d.expired(now)
                }
            }
        }
    }

    internal fun fromTorque(m: Map<String, String>, now: Long = monoMs()) {
        fun f(k: String) = m[k]?.toFloatOrNull()?.takeIf { it.isFinite() }
        val got = HashMap<String, PidSample>()
        fun put(key: String, v: Float?) { if (v != null) got[key] = PidSample(v, now, PidTtl.TORQUE, "Torque") }
        val rpm = f("kc")?.takeIf { it in 0f..9000f }
        val speed = f("kd")?.takeIf { it in 0f..300f }
        val coolant = f("k5")?.takeIf { it > -35f && it < 200f }
        val load = f("k4")?.takeIf { it in 0f..100f }
        val iat = f("kf")
        val ambient = f("k46")
        val volt = f("k42") ?: f("kff1238")
        val boost = f("kb")?.let { ((it - (f("k33") ?: 101f)) / 100f).coerceAtLeast(0f) }
        put("rpm", rpm); put("speed", speed); put("coolant", coolant); put("load", load); put("load04", load)
        put("iat", iat); put("ambient", ambient); put("volt", volt); put("boost", boost)
        if (got.isEmpty()) return     // gói không có thông số nào dùng được: không coi là dữ liệu mới
        lastRxMs = System.currentTimeMillis()
        _data.update { d ->
            d.copy(
                rpm = rpm?.toInt() ?: d.rpm, speed = speed?.toInt() ?: d.speed,
                coolant = coolant?.toInt() ?: d.coolant, load = load?.toInt() ?: d.load,
                intake = iat?.toInt() ?: d.intake, ambient = ambient?.toInt() ?: d.ambient,
                volt = volt ?: d.volt, boost = boost ?: d.boost,
                samples = d.samples + got, status = OK, link = d.link.on(ObdEvent.DATA),
            )
        }
        updateGear()
    }

    // ---------- Kết nối trực tiếp ----------
    private suspend fun runDirect(app: Context) {
        delay(600)
        while (currentCoroutineContext().isActive) {
            var t: Transport? = null
            var lbl = ""
            var err = ""
            try {
                val ad = BluetoothAdapter.getDefaultAdapter()
                if (ad == null || !ad.isEnabled) {
                    st(if (ad == null) "Thiết bị không có Bluetooth" else "Bluetooth đang tắt", ObdEvent.BT_UNAVAILABLE)
                    delay(5000)
                    continue
                }
                st("Đang tìm adapter OBD…")
                t = openClassic() ?: openBle(app)
                currentCoroutineContext().ensureActive()
                if (t == null) {
                    st("Không thấy adapter OBD (kiểm tra tên, nguồn, quyền)", ObdEvent.ADAPTER_NOT_FOUND)
                    delay(5000)
                    continue
                }
                lbl = t.label
                adapterLabel = lbl
                st("Đã nối $lbl, đang khởi tạo…", ObdEvent.ADAPTER_OPENED)
                delay(400)
                for (c in listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATAT1", "ATSP" + prof.obdProtocol.coerceIn(0, 9))) {
                    try {
                        Log.d("Obd", c + " -> " + t.request(c, if (c == "ATZ") 6000 else 3000))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        throw IOException(c + ": " + e.message)
                    }
                }
                // Dò giao thức có thể mất vài giây đến hơn 10 giây, nên chờ lâu và không ngắt kết nối
                var ecu = false
                var tries = 0
                while (!ecu) {
                    // Đường Bluetooth có thể chết mà không báo lỗi (chỉ hết giờ mãi): thử đủ lâu thì nối lại từ đầu
                    if (++tries > ECU_TRIES) throw IOException("ECU không trả lời")
                    st("Đang kết nối ECU… (bật điện hoặc nổ máy)", ObdEvent.ECU_INIT)
                    val r = soft(t, "0100", 15000)
                    ecu = r != null && r.replace(" ", "").contains("4100")
                    if (!ecu) delay(2500)
                }
                lockEcu(t)
                poll(t)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                err = e.javaClass.simpleName + ": " + e.message
                Log.d("Obd", err)
            } finally {
                t?.close()
            }
            if (lbl.isNotEmpty()) stats.disconnect()
            currentCoroutineContext().ensureActive()
            if (dtc.value.busy) dtcFailed("Mất kết nối khi đang đọc mã lỗi")
            _data.update { ObdData(status = "Mất kết nối ($err) $lbl", link = it.link.on(ObdEvent.LINK_LOST)) }
            delay(3000)
        }
    }

    /** Thống kê kết nối cho màn hình chẩn đoán OBD. */
    val stats = ObdStats()
    @Volatile var adapterLabel = ""; private set

    private suspend fun soft(t: Transport, cmd: String, ms: Long): String? {
        val t0 = System.currentTimeMillis()
        return try {
            t.request(cmd, ms).also { stats.success(System.currentTimeMillis(), System.currentTimeMillis() - t0) }
        } catch (e: IOException) {
            if (e.message == "timeout") { stats.timeout(); null } else { stats.error(); throw e }
        }
    }

    // Xe có nhiều ECU (động cơ, hộp số...) cùng trả lời một lệnh OBD. Nếu lấy dòng trả lời đầu tiên, khi thì được ECU động cơ
    // (vòng tua 800), khi thì ECU khác (0), làm số liệu chập chờn và danh sách PID hỗ trợ đổi liên tục.
    // Ở đây ghim lại ECU động cơ (ưu tiên địa chỉ 7E8) bằng bộ lọc nhận của adapter.
    private suspend fun lockEcu(t: Transport) {
        try {
            soft(t, "ATH1", 2000)
            val r = soft(t, "010C", 3000)
            soft(t, "ATH0", 2000)
            val heads = ArrayList<String>()
            if (r != null) {
                for (line in r.split('\r', '\n')) {
                    val c = line.trim().replace(" ", "").uppercase()
                    // định dạng có tiêu đề CAN 11 bit: [tiêu đề 3 ký tự][độ dài 2 ký tự]410C...
                    if (c.length > 9 && c.indexOf("410C") == 5 && c.substring(0, 3).all { it in '0'..'9' || it in 'A'..'F' }) {
                        heads.add(c.substring(0, 3))
                    }
                }
            }
            Log.d("Obd", "ECU phản hồi 010C: $heads")
            val hdr = heads.firstOrNull { it == "7E8" } ?: heads.minOrNull()
            if (hdr != null) {
                val ok = soft(t, "ATCRA $hdr", 2000)
                Log.d("Obd", "ATCRA $hdr -> $ok")
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            Log.d("Obd", "lockEcu: " + e.message)
        }
    }

    // Hỏi xe PID nào được hỗ trợ (các mặt nạ 0100, 0120, 0140, ...)
    private suspend fun discover(t: Transport): Set<String> {
        val out = HashSet<String>()
        var base = 0
        while (base <= 0xA0) {
            val p = "%02X".format(base)
            val r = soft(t, "01$p", 4000) ?: break
            val b = parse(r, p) ?: break
            if (b.size < 4) break
            val mask = (b[0].toLong() shl 24) or (b[1].toLong() shl 16) or (b[2].toLong() shl 8) or b[3].toLong()
            for (i in 1..32) {
                if (((mask shr (32 - i)) and 1L) == 1L) out.add("%02X".format(base + i))
            }
            if (!out.contains("%02X".format(base + 32))) break
            base += 32
        }
        return out
    }

    // PID nuôi thanh engine load, được hỏi ở mỗi vòng
    private fun loadPid(sup: Set<String>): String = when (loadSource) {
        1 -> "04"
        2 -> if ("49" in sup) "49" else "04"
        3 -> if ("62" in sup) "62" else "04"
        else -> if ("62" in sup) "62" else if ("49" in sup) "49" else "04"
    }

    private suspend fun poll(t: Transport) {
        val sup = HashSet<String>(discover(t))
        val known = if (sup.isEmpty()) null else sup + setOf("0C", "0D")
        if (sup.isEmpty()) sup.addAll(listOf("0B", "05", "04", "0F", "46", "33"))
        sup.addAll(listOf("0C", "0D"))
        _data.update { it.copy(pidCount = sup.size, supportedPids = known) }
        var n = 0
        var fails = 0
        var empty = 0
        var watch = 0
        var quick = true
        while (true) {
            val lp = loadPid(sup)
            val core = listOf("0C", "0D", "0B", lp)
            val watched = listOf("05", "0F", "04").filter { it in sup && it !in core && it !in prof.skipPids }
            val rest = PIDS.filter { it.pid in sup && it.pid !in core && it.pid !in watched && it.pid !in prof.skipPids }
            // Vòng tua + tốc độ được hỏi MỖI vòng (để số đang cài cập nhật nhanh); boost và tải động cơ luân phiên;
            // các thông số khác cứ 3 vòng hỏi một lần. Mỗi vòng chỉ 3 đến 4 lệnh thay vì 5 như trước.
            val list = ArrayList<Pid>()
            PIDS.firstOrNull { it.pid == "0C" }?.let { list.add(it) }
            PIDS.firstOrNull { it.pid == "0D" }?.let { list.add(it) }
            val slow = if (n % 2 == 0) "0B" else lp
            PIDS.firstOrNull { it.pid == slow && it.pid in sup }?.let { list.add(it) }
            // Nhiệt độ nước, khí nạp, tải: cách vòng hỏi một PID, để cảnh báo và Sức khoẻ xe luôn có số mới
            if (watched.isNotEmpty() && n % 2 == 0) {
                PIDS.firstOrNull { it.pid == watched[watch % watched.size] }?.let { list.add(it) }
                watch = (watch + 1) % watched.size
            }
            // PID ưu tiên của hồ sơ xe: xoay vòng, mỗi vòng chẵn hỏi một PID (tối đa 6 PID nên vẫn nhẹ cho adapter)
            val pri = prof.priorityPids.filter { it in sup && it !in core && it !in watched }
            if (pri.isNotEmpty() && n % 2 == 1) {
                PIDS.firstOrNull { it.pid == pri[priIdx % pri.size] }?.let { list.add(it) }
                priIdx = (priIdx + 1) % pri.size
            }
            if (rest.isNotEmpty() && n % 3 == 0) {
                list.add(rest[rr % rest.size])
                rr = (rr + 1) % rest.size
            }
            var got = false
            for (p in interleaveRpm(list)) {
                var r = soft(t, pidCommand(p.pid, quick), 3000)
                // Adapter không hiểu số "1" ở cuối lệnh thì trả "?": bỏ cách hỏi nhanh và hỏi lại kiểu thường
                if (quick && r?.contains('?') == true) { quick = false; r = soft(t, pidCommand(p.pid, false), 3000) }
                if (r == null) {
                    if (++fails >= 6) throw IOException("không phản hồi")
                    continue
                }
                val b = parse(r, p.pid) ?: continue
                fails = 0
                got = true                 // ECU có trả lời; giá trị có hợp lệ hay không do applyPid quyết định
                applyPid(p, b, monoMs())
                if (p.pid == "0D") updateGear()   // vừa có cặp vòng tua và tốc độ mới: tính số ngay, không chờ hết vòng
            }
            updateDerived()
            // Số thực tế theo chuẩn J1979 (PID A4): rất ít xe hỗ trợ, nếu không có thì dùng ước lượng
            if ("A4" in sup && a4Fail < 3 && n % 3 == 0) {
                val r = soft(t, "01A4", 2000)
                val b = if (r == null) null else parse(r, "A4")
                if (b != null && b.size >= 2 && (b[0] and 1) != 0) {
                    a4Fail = 0
                    val g = b[1] ushr 4
                    hwGear = if (g in 1..9) g else null
                } else a4Fail++
            }
            updateGear()
            if (n % 10 == 0) {
                soft(t, "ATRV", 2000)?.let { r ->
                    Regex("[0-9]+\\.?[0-9]*").find(r)?.value?.toFloatOrNull()?.takeIf { it in 5f..20f }?.let { v ->
                        _data.update { it.copy(volt = v, samples = it.samples + ("volt" to PidSample(v, monoMs(), PidTtl.WATCH, "Adapter (ATRV)"))) }
                    }
                }
            }
            if (got) {
                empty = 0
                lastRxMs = System.currentTimeMillis()
            } else {
                empty++
                if (empty >= 6) st("ECU chưa trả dữ liệu (bật điện hoặc nổ máy)")
                // Adapter tự khởi động lại (sụt áp khi đề máy) hoặc kẹt: khởi tạo lại thay vì chờ mãi
                if (empty >= EMPTY_LIMIT) throw IOException("không có dữ liệu, khởi tạo lại adapter")
                delay(300)
            }
            refreshState(monoMs())
            if (dtcWant) { dtcWant = false; readDtc(t) }   // đọc mất vài giây nên làm sau khi đã chốt trạng thái vòng này
            n++
        }
    }

    // PID chắc chắn trả lời gọn trong một khung
    private val ONE_FRAME = setOf("04", "05", "06", "07", "0B", "0C", "0D", "0E", "0F", "10", "11", "2F", "33", "42",
        "45", "46", "47", "49", "4A", "5C", "5E", "61", "62", "63")

    /** Thêm "1" vào cuối lệnh: ELM327 trả ngay khi nhận đủ một phản hồi, không chờ hết thời gian đợi ECU khác. */
    internal fun pidCommand(pid: String, quick: Boolean) = "01" + pid + if (quick && pid in ONE_FRAME) "1" else ""

    /** Chen thêm vòng tua sau mỗi hai lệnh khác để kim được cập nhật đều, không phải chờ hết cả vòng hỏi. */
    internal fun <T> interleaveRpm(list: List<T>): List<T> {
        if (list.size < 3) return list
        val rpm = list.first()
        return list.chunked(2).flatMapIndexed { i, pair -> if (i == 0) pair else listOf(rpm) + pair }
    }

    private const val DISPLAY_GRACE_MS = 6_000L

    /** Sau mỗi vòng: bỏ giá trị quá hạn; chỉ báo "đã kết nối" khi cả vòng tua lẫn tốc độ còn mới. */
    internal fun refreshState(now: Long) {
        _data.update { d ->
            val e = d.expired(now)
            val rpm = d.samples["rpm"]
            val spd = d.samples["speed"]
            when {
                // màn hình chính cho trễ gấp đôi (adapter chậm không bị chớp "--"); cảnh báo và Trip vẫn dùng hạn 3 giây
                rpm != null && spd != null && now - rpm.atMs <= DISPLAY_GRACE_MS && now - spd.atMs <= DISPLAY_GRACE_MS -> e.copy(status = OK, link = e.link.on(ObdEvent.DATA))
                d.link == ObdLink.DATA -> e.copy(status = "OBD: dữ liệu quá hạn", link = e.link.on(ObdEvent.DATA_EXPIRED))
                else -> e
            }
        }
    }

    // ----- Ước lượng cấp số từ tỉ lệ vòng tua / tốc độ -----
    // Hiệu chỉnh theo Cài đặt (0..4 ứng với -6%, -3%, 0, +3%, +6% vòng tua dự kiến trên mỗi km/h)
    @Volatile var gearTrim = 2
    private var kEma = 0.0
    private var gearNullSince = 0L

    // Tốc độ dùng để tính số: ưu tiên tốc độ từ ECU; nếu ECU báo thấp mà GPS thấy xe đang chạy thì dùng GPS
    private fun speedForGear(d: ObdData, now: Long): Float {
        val obdSpeed = if (d.samples["speed"]?.fresh(now) == false) 0 else d.speed
        if (obdSpeed >= 5) return obdSpeed.toFloat()
        val l = LocationHolder.loc.value
        if (l != null && hasFix(l) && l.hasSpeed() && l.speed > 2.5f) return l.speed * 3.6f
        return obdSpeed.toFloat()
    }

    // Tỉ lệ vòng tua / tốc độ (vòng/phút trên mỗi km/h) mong đợi ở số g, có tính hiệu chỉnh trong Cài đặt
    private fun gearK(g: Int): Double =
        GEAR[g - 1] * FINAL_DRIVE * 1000.0 / (60.0 * TIRE_M) * (1.0 + 0.03 * (gearTrim - 2))

    private fun gearErr(k: Double, g: Int): Double = abs(ln(k / gearK(g)))

    // Số hiển thị liền mạch và nhanh:
    // - làm mượt tỉ lệ vòng tua/tốc độ nhẹ tay (mẫu mới chiếm 60%) để theo kịp lúc chuyển số
    // - khớp rất sát (sai lệch dưới 3,5%) thì đổi số ngay; khớp vừa thì cần 2 mẫu liên tiếp (khoảng nửa giây)
    // - xe vừa lăn bánh (dưới 25 km/h) mà vòng tua cao hơn tỉ số số 1 (biến mô trượt) vẫn tính là số 1
    // - lúc chuyển số / đạp côn / xe chậm thì giữ số cũ, chỉ xoá sau 3 giây liên tục không ước lượng được
    private fun updateGear() {
        val hw = hwGear
        if (hw != null) {
            _data.update { it.copy(gear = hw, gearEst = false) }
            return
        }
        if (GEAR.isEmpty()) return   // hồ sơ chung không có bảng tỉ số: chỉ dùng số đọc trực tiếp từ xe (nếu có)
        val now = monoMs()
        val d = _data.value
        val rpmNow = if (d.samples["rpm"]?.fresh(now) == false) 0 else d.rpm
        val spd = speedForGear(d, now)
        if (spd >= 10f && rpmNow >= 600) {
            val k = rpmNow / spd.toDouble()
            kEma = if (kEma <= 0.0) k else kEma * 0.4 + k * 0.6
            var best = 1
            var bestErr = 9.0
            for (g in 1..GEAR.size) {
                val e = gearErr(kEma, g)
                if (e < bestErr) { bestErr = e; best = g }
            }
            if (spd < 25f && kEma > gearK(1) && kEma < gearK(1) * 1.8) { best = 1; bestErr = 0.05 }
            val tol = if (spd < 20f) 0.11 else 0.08
            val cur = d.gear
            var cand: Int? = if (bestErr < tol) best else null
            if (cur != null && cand != null && cand != cur) {
                val curErr = gearErr(kEma, cur)
                if (curErr < tol && bestErr > curErr - 0.025) cand = cur
            }
            if (cand != null) {
                gearNullSince = 0L
                if (cand == gCand) gCnt++ else { gCand = cand; gCnt = 1 }
                val need = if (bestErr < 0.035) 1 else 2
                if (cand != cur && gCnt >= need) _data.update { it.copy(gear = cand, gearEst = true) }
                return
            }
        } else kEma = 0.0
        gCand = null
        gCnt = 0
        if (gearNullSince == 0L) gearNullSince = now
        if (now - gearNullSince > 3000L && _data.value.gear != null) _data.update { it.copy(gear = null, gearEst = true) }
    }

    // Loại giá trị nhảy bất thường: chỉ chấp nhận bước nhảy lớn khi nó lặp lại 3 lần liên tiếp
    private fun stable(key: String, v: Float, maxJump: Float): Float? {
        val prev = lastGood[key]
        if (prev == null || abs(v - prev) <= maxJump) {
            lastGood[key] = v
            pending.remove(key)
            return v
        }
        val pend = pending[key]
        if (pend != null && abs(v - pend.first) <= maxJump) {
            if (pend.second + 1 >= 3) {
                lastGood[key] = v
                pending.remove(key)
                return v
            }
            pending[key] = Pair(pend.first, pend.second + 1)
        } else pending[key] = Pair(v, 1)
        return null
    }

    internal fun applyResponse(pid: String, raw: String, now: Long) {
        val p = PIDS.firstOrNull { it.pid == pid } ?: return
        applyPid(p, parse(raw, pid) ?: return, now)
    }

    private fun applyPid(p: Pid, b: List<Int>, now: Long) {
        if (b.size < p.n) return
        val ttl = PidTtl.of(p.key)
        fun sample(v: Float) = PidSample(v, now, ttl, "OBD")
        // 0x78: byte A là mặt nạ cảm biến được hỗ trợ; bit 0 = cảm biến 1 (2 byte B, C)
        if (p.key == "egt" && (b[0] and 1) == 0) return
        if (p.key == "status") {
            val mil = if ((b[0] and 0x80) != 0) 1f else 0f
            val dtc = (b[0] and 0x7F).toFloat()
            _data.update { it.copy(ex = it.ex + mapOf("mil" to mil, "dtc" to dtc), samples = it.samples + ("status" to sample(dtc))) }
            return
        }
        var v: Float = try { p.f(b) } catch (e: Exception) { return }
        when (p.key) {
            "coolant", "oil", "iat", "ambient" -> {
                if (b[0] == 0) return                       // 0 = không có dữ liệu, sẽ thành -40°C
                if (v < -30f || v > 160f) return
                v = stable(p.key, v, if (p.key == "coolant") 8f else 15f) ?: return
            }
            "egt" -> if (v < -30f || v > 1200f) return
            "runtime", "distClear", "distMil" -> if (b[0] == 255 && b[1] == 255) return   // 0xFFFF = không có dữ liệu
            "load04" -> {
                med.addLast(v)
                while (med.size > 3) med.removeFirst()
                v = med.sorted()[med.size / 2]               // trung vị 3 lần đọc, bỏ nhiễu
            }
            "rpm" -> {
                if (v > 9000f) return
                // Đang nổ máy mà đọc ra 0 một vài lần thường là nhiễu: chỉ tin khi 0 lặp lại 3 lần liên tiếp
                if (v < 50f) {
                    zeroRpm++
                    if (zeroRpm < 3 && _data.value.rpm > 300) return
                } else zeroRpm = 0
            }
            "speed" -> if (v > 300f) return
        }
        _data.update { d ->
            var s = d.samples + (p.key to sample(v))
            if (p.key == "map") s = s + ("boost" to sample(((v - baro) / 100f).coerceAtLeast(0f)))
            val n = d.copy(ex = d.ex + (p.key to v), samples = s)
            when (p.key) {
                "rpm" -> n.copy(rpm = v.roundToInt())
                "speed" -> n.copy(speed = v.roundToInt())
                "map" -> n.copy(boost = ((v - baro) / 100f).coerceAtLeast(0f))
                "coolant" -> n.copy(coolant = v.roundToInt())
                "iat" -> n.copy(intake = v.roundToInt())
                "ambient" -> n.copy(ambient = v.roundToInt())
                "baro" -> { baro = v.roundToInt(); n }
                else -> n
            }
        }
    }

    // Tải động cơ + các giá trị suy ra (mô-men Nm, công suất kW, mức tiêu thụ L/100km)
    private fun updateDerived() {
        _data.update { d ->
            val ex = d.ex
            val l04 = ex["load04"]
            val pedal = ex["pedal"]
            val tq = ex["torque"]?.coerceAtLeast(0f)
            val load: Float? = when (loadSource) {
                1 -> l04
                2 -> pedal ?: l04
                3 -> tq ?: l04
                else -> tq ?: pedal ?: l04
            }
            val extra = HashMap<String, Float>()
            val ref = ex["torqueRef"]
            if (tq != null && ref != null) {
                val nm = tq / 100f * ref
                extra["torqueNm"] = nm
                extra["power"] = nm * d.rpm / 9549f
            }
            val fr = ex["fuelRate"]
            if (fr != null && d.speed >= 5) extra["lper100"] = fr / d.speed * 100f
            // Thanh tải mang đúng thời điểm của PID đã dùng để tính nó
            val from = when (loadSource) {
                1 -> "load04"
                2 -> if (pedal != null) "pedal" else "load04"
                3 -> if (tq != null) "torque" else "load04"
                else -> if (tq != null) "torque" else if (pedal != null) "pedal" else "load04"
            }
            val src = d.samples[from]
            val samples = if (load != null && src != null) d.samples + ("load" to src.copy(value = load.coerceIn(0f, 100f))) else d.samples
            d.copy(load = load?.roundToInt()?.coerceIn(0, 100) ?: d.load, ex = ex + extra, samples = samples)
        }
    }

    fun parse(raw: String, p: String): List<Int>? {
        val m = elmMessages(raw).firstOrNull { it.startsWith("41" + p.uppercase()) } ?: return null
        return m.substring(4).chunked(2).filter { it.length == 2 }.map { it.toInt(16) }
    }

    // Socket nối hỏng PHẢI được đóng: bỏ sót sẽ cạn kênh RFCOMM của Android, sau đó không nối lại được cho tới khi khởi động lại máy
    @SuppressLint("MissingPermission")
    private fun openClassic(): Transport? {
        val ad = BluetoothAdapter.getDefaultAdapter() ?: return null
        if (!ad.isEnabled) return null
        val dev = ad.bondedDevices.firstOrNull { looksLikeObd(it.name) } ?: return null
        runCatching { ad.cancelDiscovery() }
        // Một số adapter ELM327 chỉ nhận kiểu "insecure": thử lần lượt
        val makers = listOf({ dev.createRfcommSocketToServiceRecord(SPP) }, { dev.createInsecureRfcommSocketToServiceRecord(SPP) })
        val gen = generation
        for (make in makers) {
            if (gen != generation) break   // đã yêu cầu nối lại trong lúc đang nối
            var s: BluetoothSocket? = null
            try {
                s = make()
                connecting = s
                s.connect()
                return SocketTransport(s)
            } catch (e: Exception) {
                Log.d("Obd", "classic: " + e.message)
                runCatching { s?.close() }
            } finally {
                connecting = null
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun openBle(ctx: Context): Transport? {
        val ad = BluetoothAdapter.getDefaultAdapter() ?: return null
        if (!ad.isEnabled) return null
        val scanner = ad.bluetoothLeScanner ?: return null
        val found = CompletableDeferred<BluetoothDevice>()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, r: ScanResult) {
                if (looksLikeObd(r.scanRecord?.deviceName ?: r.device.name)) found.complete(r.device)
            }
        }
        val dev = try {
            scanner.startScan(cb)
            withTimeoutOrNull(10000) { found.await() }
        } finally {
            runCatching { scanner.stopScan(cb) }
        } ?: return null
        val t = BleTransport(ctx, dev)
        var ok = false
        try {
            ok = t.connect()
        } finally {
            if (!ok) t.close()   // kể cả khi bị huỷ giữa chừng: không để sót kết nối GATT
        }
        return if (ok) t else null
    }
}

class SocketTransport(private val s: BluetoothSocket) : Transport {
    @SuppressLint("MissingPermission")
    override val label: String = "BT cổ điển " + s.remoteDevice.name
    private val ins = s.inputStream
    private val outs = s.outputStream
    override suspend fun request(cmd: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        while (ins.available() > 0) ins.read()
        outs.write((cmd + "\r").toByteArray()); outs.flush()
        val sb = StringBuilder()
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (ins.available() > 0) {
                val c = ins.read().toChar()
                if (c == '>') return@withContext sb.toString()
                sb.append(c)
            } else delay(10)
        }
        throw IOException("timeout")
    }
    override fun close() { runCatching { s.close() } }
}

@SuppressLint("MissingPermission")
class BleTransport(private val ctx: Context, private val dev: BluetoothDevice) : Transport {
    override var label: String = "BLE " + dev.name
    private var gatt: BluetoothGatt? = null
    private var wr: BluetoothGattCharacteristic? = null
    private val ready = CompletableDeferred<Boolean>()
    private var pending: CompletableDeferred<String>? = null
    @Volatile private var dead = false
    private val buf = StringBuilder()

    private val cb = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) g.discoverServices()
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) { dead = true; ready.complete(false); pending?.completeExceptionally(IOException("disconnected")) }
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            for (sv in g.services) {
                Log.d("Obd", "svc " + sv.uuid + " chars=" + sv.characteristics.joinToString { it.uuid.toString().take(8) + ":" + it.properties })
            }
            for (s in g.services) {
                val id = s.uuid.toString()
                if (id.startsWith("00001800") || id.startsWith("00001801")) continue
                val w = s.characteristics.firstOrNull {
                    (it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0
                }
                val n = s.characteristics.firstOrNull {
                    (it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
                }
                if (w != null && n != null) {
                    wr = w
                    label = "BLE " + dev.name + " svc=" + id.take(8)
                    g.setCharacteristicNotification(n, true)
                    val d = n.getDescriptor(CCC)
                    if (d != null) { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
                    else ready.complete(true)
                    return
                }
            }
            ready.complete(false)
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { ready.complete(status == BluetoothGatt.GATT_SUCCESS) }
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            synchronized(buf) {
                buf.append(String(c.value))
                if (buf.contains('>')) {
                    pending?.complete(buf.toString().replace(">", ""))
                    buf.clear()
                }
            }
        }
    }

    suspend fun connect(): Boolean {
        gatt = dev.connectGatt(ctx, false, cb, BluetoothDevice.TRANSPORT_LE)
        return withTimeoutOrNull(8000) { ready.await() } == true
    }

    override suspend fun request(cmd: String, timeoutMs: Long): String {
        if (dead) throw IOException("disconnected")
        val d = CompletableDeferred<String>()
        synchronized(buf) { buf.clear(); pending = d }
        val w = wr ?: throw IOException("no characteristic")
        w.writeType = if ((w.properties and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0)
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT else BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        w.value = (cmd + "\r").toByteArray()
        gatt?.writeCharacteristic(w)
        return withTimeoutOrNull(timeoutMs) { d.await() } ?: throw IOException("timeout")
    }

    override fun close() { runCatching { gatt?.disconnect(); gatt?.close() } }
}
