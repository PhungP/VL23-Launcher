package vn.navara.launcher

import android.content.Context
import android.location.Location
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

// ===== Cảnh báo giao thông =====
// Nguồn dữ liệu: OpenStreetMap (qua Overpass API, cần mạng) + các điểm camera do chính bạn lưu (lưu trong máy).
// - Giới hạn tốc độ: ghép vị trí vào đúng đoạn đường và chiều đi bằng dữ liệu OSM lưu trong máy (SpeedStore,
//   SpeedMatcher, SpeedLimit). Không đủ căn cứ thì không hiện con số chắc chắn và không kêu (không đoán).
// - Camera / biển giới hạn tốc độ: các nút có trong OSM trong bán kính 1,5 km, chỉ báo khi ở phía trước xe.
// - Điểm của bạn: bấm "Lưu cam" lúc đi qua camera, lần sau sẽ được báo trước.
// Chỉ là hỗ trợ tham khảo, luôn ưu tiên biển báo thực tế trên đường.

// kind: 0 camera tốc độ, 1 camera giám sát khác, 2 điểm do bạn lưu, 3 biển giới hạn tốc độ
data class Poi(val lat: Double, val lng: Double, val kind: Int, val limit: Int? = null, val brg: Float? = null)

data class TrafficState(
    val speed: LimitInfo = LimitInfo(),
    val poi: Poi? = null,
    val poiDist: Int = 0,
    val pois: List<Poi> = emptyList(),
    val online: Boolean = true,
    val debug: String = "",
)

// Tình trạng kho dữ liệu đường offline (hiện ở Cài đặt)
data class RoadData(val cells: Int = 0, val bytes: Long = 0, val pending: Int = 0, val message: String = "", val stats: String = "")

// Tình trạng Goong (hiện ở Cài đặt)
data class GoongStatus(val today: Int = 0, val month: Int = 0, val total: Int = 0, val message: String = "")

// Vượt quá giới hạn từ 4 km/h trở lên thì cảnh báo
fun overLimit(spd: Int, lim: Int?): Boolean = lim != null && spd > lim + 3

private fun angDiff(a: Float, b: Float): Float {
    var d = abs(a - b) % 360f
    if (d > 180f) d = 360f - d
    return d
}

object TrafficAlert {
    private const val API = "https://overpass-api.de/api/interpreter"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile var enabled = true
    @Volatile private var cams: List<Poi> = emptyList()
    @Volatile private var mine: List<Poi> = emptyList()
    @Volatile private var speed = LimitInfo()
    @Volatile private var debug = ""
    @Volatile private var online = true
    val state = MutableStateFlow(TrafficState())
    val data = MutableStateFlow(RoadData())

    private var store: RoadStore? = null
    private val osm = OsmSpeedLimitProvider()
    @Volatile private var goong: GoongSpeedLimitProvider? = null
    private var meter: UsageMeter? = null
    @Volatile private var goongConfig = GoongConfig()
    @Volatile private var goongForce = false
    private val providers: List<SpeedLimitProvider>
        get() = listOfNotNull(osm, goong, GofaSpeedLimitProvider())    // GOFA: chưa được cấp quyền, không trả gì
    val goongStatus = MutableStateFlow(GoongStatus())
    private var log: SpeedLog? = null
    @Volatile var logging = false
    private var app: Context? = null

    fun configureGoong(c: GoongConfig) {
        goongConfig = c
        goong?.config = c
        refreshGoong()
    }

    // Người dùng yêu cầu hỏi lại Goong cho đường đang đi (tính vào ngân sách)
    fun refreshGoongNow() { goongForce = true }

    private fun day() = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    private fun refreshGoong() {
        val m = meter ?: return
        val d = day()
        val note = goong?.message.orEmpty()
        val near = if (goongConfig.active && m.nearLimit(d, goongConfig)) "Sắp chạm ngân sách Goong. " else ""
        goongStatus.value = GoongStatus(m.today(d), m.month(d), m.total(), near + note)
    }

    fun coverageReport() {
        val s = store ?: return
        data.value = data.value.copy(stats = "Đang thống kê…")
        scope.launch { val t = coverageText(coverage(s.cells()) { s.read(it) }); data.value = data.value.copy(stats = t) }
    }

    fun markMatchError(): Boolean = log?.mark() == true
    fun exportLog(): String = app?.let { a -> log?.export(a) } ?: "Chưa có nhật ký"
    private val wanted = java.util.concurrent.ConcurrentLinkedQueue<Cell>()          // ô người dùng yêu cầu tải trước

    fun start(ctx: Context) {
        if (job?.isActive == true) return
        val app = ctx.applicationContext
        this.app = app
        val usage = app.getSharedPreferences("goong_usage", Context.MODE_PRIVATE)
        val m = UsageMeter(object : UsageStore {
            override fun read(name: String) = usage.getInt(name, 0)
            override fun write(name: String, value: Int) { usage.edit().putInt(name, value).apply() }
        })
        meter = m
        goong = GoongSpeedLimitProvider(goongHttp(app), m, goongConfig)
        log = SpeedLog(File(app.filesDir, "speedlog.csv"))
        refreshGoong()
        mine = loadMine(app)
        val s = RoadStore(File(app.filesDir, "roads"))
        store = s
        job = scope.launch {
            launch { refreshData(s); camLoop() }
            launch { matchLoop(s) }
            launch { downloadLoop(s) }
            launch { nearestLoop() }
        }
    }

    // Tải trước vùng khoảng 15 x 15 km quanh vị trí để dùng khi mất mạng
    fun downloadAround(): Boolean {
        val l = LocationHolder.loc.value ?: return false
        val s = store ?: return false
        val here = Cell.of(l.latitude, l.longitude)
        wanted.clear()   // bấm lại thì không xếp trùng
        for (dy in -1..1) for (dx in -1..1) wanted.add(Cell(here.y + dy, here.x + dx))
        for (dy in -2..2) for (dx in -2..2) Cell(here.y + dy, here.x + dx).let { if (!s.has(it) && it !in wanted) wanted.add(it) }
        data.value = data.value.copy(pending = wanted.size, message = "Đang chờ tải " + wanted.size + " ô")
        return true
    }

    private fun refreshData(s: RoadStore, message: String = data.value.message) {
        data.value = data.value.copy(cells = s.cellCount(), bytes = s.sizeBytes(), pending = wanted.size, message = message)
    }

    private fun overpass(q: String): JSONObject? = try {
        val c = URL(API + "?data=" + URLEncoder.encode(q, "UTF-8")).openConnection() as HttpURLConnection
        c.connectTimeout = 6000
        c.readTimeout = 12000
        c.setRequestProperty("User-Agent", APP_UA)
        if (c.responseCode != 200) null else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
    } catch (e: Exception) {
        Log.d("Traffic", "overpass: " + e.message)
        null
    }

    // Ghép đường và xác định giới hạn hoàn toàn từ dữ liệu trong máy (không gọi mạng)
    private suspend fun matchLoop(s: RoadStore) {
        val matcher = RoadMatcher()
        val stable = LimitStabilizer()
        var lastFix = 0L
        var road = 0L
        var steady = 0
        var asking: Job? = null
        while (true) {
            delay(500)
            val l = LocationHolder.loc.value
            if (!enabled || l == null || !hasFix(l) || !l.hasAccuracy()) {
                matcher.reset(); stable.reset(); speed = LimitInfo(reason = "chưa có GPS"); debug = ""; publish()
                continue
            }
            if (l.elapsedRealtimeNanos == lastFix) {
                // GPS im lặng quá 5 giây: không giữ giá trị cũ
                if (android.os.SystemClock.elapsedRealtimeNanos() - lastFix > 5_000_000_000L && speed.limit != null) {
                    stable.reset(); speed = LimitInfo(reason = "GPS gián đoạn"); debug = ""; publish()
                }
                continue
            }
            lastFix = l.elapsedRealtimeNanos
            try {
                val now = System.currentTimeMillis()
                val fix = GpsFix(l.latitude, l.longitude, l.accuracy, if (l.hasSpeed()) l.speed else 0f,
                    if (l.hasBearing()) l.bearing else null, l.elapsedRealtimeNanos / 1_000_000L)
                val roads = s.roadsNear(fix.lat, fix.lon)
                if (roads == null) {
                    matcher.reset()
                    speed = stable.push(LimitInfo(accuracyM = fix.accuracy.toInt(), reason = "chưa tải dữ liệu khu vực này"))
                    debug = "Ô " + Cell.of(fix.lat, fix.lon).fileName + ": chưa có dữ liệu"
                } else {
                    val m = matcher.match(fix, roads)
                    val c = java.util.Calendar.getInstance()
                    val minute = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE)
                    val raw = evaluate(m, fix, providers, now, minute)
                    speed = stable.push(raw)
                    debug = debugText(fix, m, raw)

                    val best = m.best
                    steady = if (best != null && best.road.id == road) steady + 1 else 0
                    road = best?.road?.id ?: 0L
                    val g = goong
                    val bearing = m.bearing
                    if (best != null && g != null && bearing != null && goongConfig.active && asking?.isActive != true) {
                        val force = goongForce
                        // Chỉ hỏi khi chắc đang ở đường nào (3 lần liền, không có đường tranh chấp) và OSM thiếu hoặc không chắc
                        val own = osm.claim(best.road, best.direction, now, minute)
                        val needed = own == null || own.unsure || now - own.dataTimeMs > 180L * 86_400_000L
                        val clear = steady >= 3 && m.rivals.isEmpty() && fix.accuracy <= 25f && best.distM <= 20.0 && fix.speed > 3f
                        if (force || (needed && clear && g.wants(best.road, best.direction, fix.lat, fix.lon, now))) {
                            goongForce = false
                            asking = scope.launch {
                                g.fetch(best.road, best.direction, fix.lat, fix.lon, bearing, System.currentTimeMillis(), day(), force)
                                refreshGoong()
                            }
                        }
                    }
                    if (logging) log?.add(fix, raw, speed, best?.let { resolveClaims(providers, it.road, it.direction, now, minute).values } ?: emptyMap())
                }
            } catch (e: Exception) {
                Log.w("Traffic", "match", e)
                speed = LimitInfo(reason = "lỗi ghép đường")
            }
            publish()
        }
    }

    private fun debugText(f: GpsFix, m: MatchResult, raw: LimitInfo): String {
        val us = java.util.Locale.US
        val head = String.format(us, "GPS %.5f,%.5f ±%.0fm  %.0f km/h  hướng %s", f.lat, f.lon, f.accuracy, f.speed * 3.6f,
            m.bearing?.let { it.toInt().toString() + "°" } ?: "?")
        val list = m.candidates.take(4).mapIndexed { i, c ->
            String.format(us, "%s #%d %s %s d=%.0fm lệch=%s cp=%.1f gh=%s", if (i == 0) "►" else " ", c.road.id,
                if (c.direction > 0) "→" else "←", c.road.name.ifEmpty { c.road.roadType }.take(22), c.distM,
                c.headingDiff?.let { it.toInt().toString() + "°" } ?: "?", c.cost,
                resolveClaims(providers, c.road, c.direction, System.currentTimeMillis(), 0).claim?.value?.toString() ?: "-")
        }
        val out = "Kết quả: " + (raw.limit ?: "-") + " " + raw.confidence + (if (raw.reason.isNotEmpty()) " (" + raw.reason + ")" else "")
        return (listOf(head) + list + out).joinToString("\n")
    }

    // Tải dữ liệu đường khi có mạng: mỗi lần một ô, cách nhau ít nhất 10 giây, lỗi thì giãn dần
    private suspend fun downloadLoop(s: RoadStore) {
        var backoff = 30_000L
        while (true) {
            delay(2000)
            if (!enabled) continue
            val l = LocationHolder.loc.value
            val manual = wanted.peek()
            // Đứng ở ô đang thiếu thì tải ngay; ô làm sẵn xung quanh cũng tự tải dần
            val auto = if (l != null && hasFix(l) && (!l.hasAccuracy() || l.accuracy < 200f))
                cellsToFetch(s, l.latitude, l.longitude, if (l.hasBearing() && l.speed > 3f) l.bearing.toDouble() else null,
                    System.currentTimeMillis()).firstOrNull() else null
            // Ô đang đứng mà chưa có dữ liệu được ưu tiên trước hàng đợi tải tay
            val here = l?.let { Cell.of(it.latitude, it.longitude) }
            val cell = (if (auto != null && auto == here && !s.has(auto)) auto else manual ?: auto) ?: continue
            val ok = try { fetchCell(s, cell) } catch (e: Exception) { Log.d("Traffic", "cell: " + e.message); false }
            if (ok) {
                wanted.remove(cell)
                backoff = 30_000L
                refreshData(s, if (wanted.isEmpty()) "Đã cập nhật dữ liệu" else "Còn " + wanted.size + " ô")
                delay(10_000)
            } else {
                // Ô yêu cầu tay bị lỗi thì xếp xuống cuối, không chặn các ô khác (kể cả ô xe đang đứng)
                if (cell == manual) { wanted.remove(cell); wanted.add(cell) }
                refreshData(s, "Không tải được, sẽ thử lại (kiểm tra mạng)")
                delay(backoff)
                backoff = (backoff * 2).coerceAtMost(600_000L)
            }
        }
    }

    private fun fetchCell(s: RoadStore, c: Cell): Boolean {
        val con = URL(API).openConnection() as HttpURLConnection
        try {
            con.connectTimeout = 8000
            con.readTimeout = 70_000
            con.doOutput = true
            con.setRequestProperty("User-Agent", APP_UA)
            con.outputStream.use { it.write(("data=" + URLEncoder.encode(cellQuery(c), "UTF-8")).toByteArray()) }
            if (con.responseCode != 200) { Log.w("Traffic", "cell " + c.fileName + ": HTTP " + con.responseCode); return false }
            val now = System.currentTimeMillis()
            val roads = parseOverpassWays(con.inputStream.bufferedReader().use { it.readText() }, now) ?: return false
            s.save(c, roads, now)
            Log.i("Traffic", "cell " + c.fileName + ": " + roads.size + " đường")
            return true
        } finally {
            con.disconnect()
        }
    }

    // Camera quanh xe (mỗi ~700 m), cần mạng
    private suspend fun camLoop() {
        var camAt: Location? = null
        var camTime = 0L
        var camOk = false
        while (true) {
            delay(2000)
            val now = System.currentTimeMillis()
            val l = LocationHolder.loc.value
            if (!enabled) { cams = emptyList(); camAt = null; continue }
            if (l == null || !hasFix(l) || (l.hasAccuracy() && l.accuracy > 35f)) continue
            val cMoved = camAt?.distanceTo(l) ?: Float.MAX_VALUE
            if (camAt == null || cMoved > 700f || (!camOk && now - camTime > 30_000L)) {
                camAt = l
                camTime = now
                val a = "around:1500,${l.latitude},${l.longitude}"
                val q = "[out:json][timeout:10];(node($a)[\"highway\"=\"speed_camera\"];node($a)[\"enforcement\"];node($a)[\"traffic_sign\"~\"maxspeed\"];);out;"
                val j = overpass(q)
                if (j != null) { camOk = true; online = true; cams = parseCams(j) } else { camOk = false; online = false }
            }
        }
    }

    private fun parseCams(j: JSONObject): List<Poi> {
        val out = ArrayList<Poi>()
        val els = j.optJSONArray("elements") ?: return out
        for (i in 0 until els.length()) {
            val e = els.getJSONObject(i)
            if (e.optString("type") != "node") continue
            val tg = e.optJSONObject("tags") ?: continue
            val hw = tg.optString("highway", "")
            val enf = tg.optString("enforcement", "")
            val ts = tg.optString("traffic_sign", "")
            val kind = when {
                hw == "speed_camera" || enf == "maxspeed" -> 0
                enf.isNotEmpty() -> 1
                ts.contains("maxspeed") -> 3
                else -> continue
            }
            out.add(Poi(e.getDouble("lat"), e.getDouble("lon"), kind, parseMaxspeed(tg.optString("maxspeed", ""))))
        }
        return out
    }

    // Mỗi lần có vị trí mới: tìm điểm cảnh báo gần nhất nằm phía trước xe
    private suspend fun nearestLoop() {
        LocationHolder.loc.collect { l ->
            if (!enabled || l == null) {
                state.value = TrafficState()
                return@collect
            }
            val all = cams + mine
            var best: Poi? = null
            var bd = Float.MAX_VALUE
            val moving = hasFix(l) && l.hasBearing() && l.speed > 2.2f
            if (moving) {
                val range = (l.speed * 14f).coerceIn(250f, 700f)
                val r = FloatArray(3)
                for (p in all) {
                    Location.distanceBetween(l.latitude, l.longitude, p.lat, p.lng, r)
                    val d = r[0]
                    val maxD = if (p.kind == 3) minOf(range, 350f) else range
                    if (d > maxD || d >= bd) continue
                    if (angDiff(r[1], l.bearing) > 45f) continue
                    val pb = p.brg
                    if (pb != null && angDiff(pb, l.bearing) > 60f) continue
                    best = p
                    bd = d
                }
            }
            state.value = TrafficState(speed, best, if (best != null) bd.toInt() else 0, all, online, debug)
        }
    }

    private fun publish() {
        state.update { if (enabled) it.copy(speed = speed, debug = debug, online = online) else TrafficState() }
    }

    // ----- Điểm camera do người dùng lưu -----
    private fun loadMine(ctx: Context): List<Poi> = try {
        val f = File(ctx.filesDir, "alerts.txt")
        if (!f.exists()) emptyList() else f.readLines().mapNotNull { line ->
            val p = line.split(",")
            if (p.size < 3) null else Poi(p[0].toDouble(), p[1].toDouble(), 2, null, p.getOrNull(3)?.toFloatOrNull())
        }
    } catch (e: Exception) { emptyList() }

    private fun saveMine(ctx: Context) {
        runCatching {
            File(ctx.applicationContext.filesDir, "alerts.txt")
                .writeText(mine.joinToString("\n") { "${it.lat},${it.lng},2,${it.brg ?: ""}" })
        }
    }

    fun addMine(ctx: Context, l: Location?): Boolean {
        if (l == null || !hasFix(l)) return false
        val b = if (l.hasBearing() && l.speed > 2f) l.bearing else null
        mine = mine + Poi(l.latitude, l.longitude, 2, null, b)
        saveMine(ctx)
        return true
    }

    fun undoMine(ctx: Context): Boolean {
        if (mine.isEmpty()) return false
        mine = mine.dropLast(1)
        saveMine(ctx)
        return true
    }

    fun beep() {
        Log.i("Traffic", "beep")
        scope.launch {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 450)
                delay(800)
                tg.release()
            } catch (e: Exception) { }
        }
    }
}

// Biển giới hạn tốc độ. HIGH: biển viền đỏ. MEDIUM / LOW: xám, có dấu "?". Quá tốc độ (chỉ MEDIUM trở lên) thì nháy đỏ.
// Chưa xác định: chỉ dấu "?", không hiện con số.
@Composable
fun SpeedSign(info: LimitInfo, flash: Boolean, modifier: Modifier = Modifier) {
    val red = Color(0xFFE8383D)
    val sure = info.limit != null && info.confidence == Confidence.HIGH
    val ring = if (sure || (flash && info.alertLimit != null)) red else Color(0xFF8A8F99)
    val flashing = flash && info.alertLimit != null
    Column(modifier, horizontalAlignment = Alignment.End) {
        Box(
            Modifier.size(66.dp).clip(CircleShape).background(if (flashing) red else Color.White).border(7.dp, ring, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            val text = if (info.limit == null) "?" else info.limit.toString() + if (sure) "" else "?"
            Text(text, color = if (flashing) Color.White else if (sure) Color.Black else Color(0xFF555A63),
                fontSize = if (sure) 28.sp else 22.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Column(
            Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xCC11141C)).padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalAlignment = Alignment.End
        ) {
            val state = when {
                info.limit == null -> "Chưa có dữ liệu"
                info.confidence == Confidence.LOW -> "Độ tin cậy thấp"
                info.verification == Verification.VERIFIED -> "Đã xác minh"
                else -> "Dữ liệu bản đồ" + if (info.confidence == Confidence.HIGH) " • cao" else " • vừa"
            }
            Text(state, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            val sub = listOf(info.roadName, if (info.limit != null) info.source else "").filter { it.isNotEmpty() }.joinToString(" • ")
            if (sub.isNotEmpty()) Text(sub, color = Color(0xFFC8CCD6), fontSize = 11.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 170.dp))
        }
    }
}

@Composable
fun PoiBanner(p: Poi, dist: Int, modifier: Modifier = Modifier) {
    val label = when (p.kind) {
        0 -> "CAMERA TỐC ĐỘ"
        1 -> "CAMERA GIÁM SÁT"
        2 -> "ĐIỂM CẢNH BÁO"
        else -> "BIỂN GIỚI HẠN " + (p.limit?.toString() ?: "")
    }
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFE8383D)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (p.kind == 3) Icons.Filled.Warning else Icons.Filled.Videocam, null, tint = Color.White, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(8.dp))
        Column {
            Text(label, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(
                "còn " + (dist / 10 * 10) + " m" + (if (p.kind != 3 && p.limit != null) " • GH " + p.limit else ""),
                color = Color.White, fontSize = 18.sp
            )
        }
    }
}
