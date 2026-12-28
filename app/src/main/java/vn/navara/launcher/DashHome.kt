package vn.navara.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

// ===== Home của bốn giao diện mới: ráp số liệu thật, vẽ bằng DashThemes, thêm vùng chạm và bảng chọn thông số =====

// Honda Accord: Home nào cũng hiện áp suất bốn lốp (cảm biến TPMS Bluetooth)
fun isAccord(): Boolean = Vehicles.current.let { it.brand.equals("Honda", true) && it.model.contains("Accord", true) }

private fun dashDefaults(kind: Int): List<String> {
    val main = if (Vehicles.current.turbo > 0) "boost" else "throttle"
    return when (kind) {
        6 -> listOf(main, "coolant", "kml", "load", "iat", "volt")
        7 -> listOf(main, "coolant", "load", "volt", "iat", "kml")
        else -> listOf(main, "coolant", "load", "iat", "volt", "kml")
    }
}

private fun parseDashSlots(s: String): Map<Int, List<String>> = s.split(";").mapNotNull { e ->
    val kv = e.split("=")
    val k = kv.getOrNull(0)?.toIntOrNull()
    if (kv.size == 2 && k != null) k to kv[1].split(",") else null
}.toMap()

private fun dashSlotKeys(p: UiPrefs, kind: Int): List<String> {
    val saved = parseDashSlots(p.dashSlots)[kind].orEmpty()
    val pool = homePool(Vehicles.current).map { it.key } + "kml"
    return dashDefaults(kind).mapIndexed { i, def -> saved.getOrNull(i)?.takeIf { it in pool } ?: def }
}

private fun dashSlotName(key: String): String = if (key == "kml") "TIÊU THỤ (km/l)" else homeMetric(key).label

// Tên cũ trong danh sách ẩn (Cài đặt > Ô trên HUD) ứng với khoá thông số
private fun hideName(key: String) = when (key) { "iat" -> "intake"; "kml" -> "fuel"; else -> key }

private fun dashNum(v: Float, dec: Int) = String.format(Locale.US, "%." + dec + "f", v).replace('.', ',')

private fun dashMetric(key: String, obd: ObdData, tp: Map<String, TpmsWheel>, gps: GpsState): DashMetric {
    val ok = obd.status == ObdManager.OK
    val m = if (key == "kml") HomeMetric("kml", "TIÊU THỤ", "km/l", 1, hi = 25f) else homeMetric(key)
    val v: Float? = if (!ok && !isObdFree(key)) null
    else if (key == "kml") obd.ex["lper100"]?.takeIf { it > 0.1f }?.let { 100f / it }
    else homeMetricValue(obd, key, tp, gps)
    val (lo, hi) = metricRange(m, 0)
    val f = if (v == null) 0f else when (key) {
        "coolant" -> (v - 40f) / 80f
        "volt" -> (v - 10f) / 5f
        "boost" -> v / 2f
        else -> if (hi > lo) (v - lo) / (hi - lo) else 0.7f
    }
    val warn = if (v != null && m.warn != null && v >= m.warn) 2 else 0
    val (short, icon) = when (key) {
        "boost" -> "BOOST" to "speed"
        "load" -> "TẢI MÁY" to "load"
        "coolant" -> "NƯỚC LÀM MÁT" to "coolant"
        "volt" -> "ẮC QUY" to "volt"
        "iat" -> "KHÍ NẠP" to "intake"
        "kml", "fuelRate", "lper100", "fuelLevel" -> (if (key == "fuelLevel") "MỨC XĂNG DẦU" else "TIÊU THỤ") to "fuel"
        else -> m.label to "speed"
    }
    return DashMetric(key, m.label, short, v?.let { dashNum(it, m.dec) } ?: "--", m.unit.let { if (it == "BAR") "bar" else it }, icon, f.coerceIn(0f, 1f), warn, lo, if (key == "boost") 2.5f else hi)
}

@Composable
private fun rememberDashData(obd: ObdData, media: MediaInfo, p: UiPrefs, kind: Int): DashData {
    val tp by TpmsManager.wheels.collectAsState()
    val w by WeatherManager.state.collectAsState()
    val gps = rememberGps()
    val heading = rememberHeading()
    val time = clockText()
    val hide = p.hudHide.split(",").toSet()
    val ok = obd.status == ObdManager.OK
    val v = Vehicles.current
    val accord = isAccord()
    val showTpms = (accord || p.tpmsOn) && "tpms" !in hide
    val unit = p.tpmsUnit
    val bars = TPMS_WHEELS.map { k -> if (p.tpmsOn) tpmsValue(tp, "tpms$k") else null }
    val title = media.title
    fun mmss(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return String.format(Locale.US, "%02d:%02d", s / 60, s % 60) }
    val rpm = smoothF(obd.rpm.toFloat(), 200).toInt().coerceIn(0, 9999)
    return DashData(
        time = if ("time" in hide) "" else time,
        temp = w?.let { "${it.temp}°C" } ?: "--",
        weather = w?.let { weatherText(it.code) } ?: "",
        place = w?.place?.ifEmpty { null } ?: "--",
        sunny = w?.code in 0..1,
        song = if ("music" in hide) "" else title.ifEmpty { "Chưa có nhạc đang phát" },
        artist = media.artist,
        songTime = if (title.isEmpty()) "--:-- / --:--" else mmss(media.pos) + " / " + mmss(media.dur),
        prog = if (title.isNotEmpty() && media.dur > 0) (media.pos.toFloat() / media.dur).coerceIn(0f, 1f) else 0f,
        playing = media.playing,
        media = title.isNotEmpty(),
        art = media.art,
        ok = ok,
        rpm = if (ok) rpm else 0,
        rpmMax = v.rpmMax,
        rpmRed = v.rpmRed,
        shift = ok && obd.rpm >= v.rpmMax * 0.8f,
        gear = if (ok) (obd.gear?.toString() ?: "-") else "-",
        gears = v.gearRatios.size.takeIf { it > 0 } ?: 6,
        heading = heading?.let { (((it % 360f) + 360f) % 360f).toInt() },
        headingName = headingLabel(heading),
        tpms = if (showTpms) bars.map { b -> b?.let { dashNum(tpmsConv(it, unit), tpmsDec(unit).coerceAtMost(1)) } ?: "--" } else null,
        tpmsLow = bars.map { b -> b != null && (b * 10f < p.tpmsLow || b * 10f > p.tpmsHigh) },
        tpmsUnit = tpmsUnitLabel(unit),
        tpmsOff = accord && !p.tpmsOn,
        slots = dashSlotKeys(p, kind).map { k -> if (hideName(k) in hide) null else dashMetric(k, obd, tp, gps) }
    )
}

// Số liệu mẫu cho ảnh xem trước trong Cài đặt (không đụng OBD, thời tiết, nhạc thật)
fun sampleDashData(obd: ObdData, p: UiPrefs, kind: Int): DashData {
    val gps = GpsState()
    val v = Vehicles.current
    return DashData(
        time = "21:07", temp = "28°C", weather = "Nhiều mây", place = "Quận 1", sunny = false,
        song = "Thành phố ngủ quên", artist = "Ngọc Linh", songTime = "01:24 / 04:05", prog = .34f, playing = true, media = true, art = null,
        ok = true, rpm = obd.rpm, rpmMax = v.rpmMax, rpmRed = v.rpmRed, shift = false,
        gear = obd.gear.toString(), gears = v.gearRatios.size.takeIf { it > 0 } ?: 6, heading = 42, headingName = "Đông Bắc",
        tpms = if (isAccord()) List(4) { "2,3" } else null, tpmsLow = List(4) { false }, tpmsUnit = "bar", tpmsOff = false,
        slots = dashSlotKeys(p, kind).map { dashMetric(it, obd, emptyMap(), gps) }
    )
}

// Toàn màn hình: không có thanh điều hướng; vuốt ngang để sang trang khác
@Composable
fun DashHome(obd: ObdData, media: MediaInfo, onGrant: () -> Unit, nav: Nav) {
    val t = LocalTheme.current
    val upd = LocalPrefUpdate.current
    val kind = t.kind
    val layout = dashLayout(kind)
    val d = rememberDashData(obd, media, t.p, kind)
    var editing by remember { mutableStateOf<Int?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().background(t.bg)) {
        val u = maxHeight / 384f                // một đơn vị thiết kế
        val w = maxWidth / u                    // bề ngang theo đơn vị thiết kế
        fun at(x: Float, y: Float, wd: Float, h: Float) = Modifier.offset(u * x, u * y).size(u * wd, u * h)
        fun part(draw: Pen.(DashData, Float) -> Unit): @Composable () -> Unit = {
            Canvas(Modifier.fillMaxSize()) { val k = size.height / 384f; scale(k, k, Offset.Zero) { Pen(this).draw(d, w) } }
        }
        part(layout.back)()
        val car = layout.car(w)
        CarImage(at(car.left, car.top, car.width, car.height), 0.82f)
        part(layout.front)()

        // tên bài hát: chữ chạy khi dài
        if (d.song.isNotEmpty()) {
            val s = layout.song(w)
            val fs = with(LocalDensity.current) { (u * s.size).toSp() }
            Text(
                d.song, color = if (d.media) s.ink else s.sub, fontSize = fs, lineHeight = fs, fontWeight = FontWeight(s.weight),
                fontStyle = if (s.italic) FontStyle.Italic else FontStyle.Normal, maxLines = 1, softWrap = false,
                modifier = Modifier.offset(u * s.x, u * (s.baseline - s.size)).width(u * s.w).basicMarquee(iterations = Int.MAX_VALUE, velocity = 40.dp)
            )
            val m = layout.music(w)
            val c = media.controller
            val open = { if (!media.hasAccess) onGrant() else nav.order.indexOf("music").let { if (it >= 0) nav.go(it) } }
            Box(at(s.x, s.baseline - s.size - 4, s.w, s.size + 8).clickable { open() })
            Box(at(m.cx - m.gap - 17, m.y - 6, 34f, 28f).clickable { c?.transportControls?.skipToPrevious() })
            Box(at(m.cx - 16, m.y - 6, 32f, 28f).clickable { if (d.playing) c?.transportControls?.pause() else c?.transportControls?.play() })
            Box(at(m.cx + m.gap - 17, m.y - 6, 34f, 28f).clickable { c?.transportControls?.skipToNext() })
        }
        // ô thông số: nhấn giữ để đổi
        for (s in layout.slots(w)) if (d.slots[s.index] != null)
            Box(at(s.x, s.y, s.w, s.h).combinedClickable(onClick = {}, onLongClick = { editing = s.index }))
        if (d.tpms != null && d.tpmsOff) for (r in layout.tyres(w)) Box(at(r.left, r.top, r.width, r.height).clickable { nav.settings() })

        // Nút chuyển nhanh giữa các giao diện (tắt mặc định, bật trong Cài đặt)
        if (t.p.hudSwitch) Row(Modifier.align(Alignment.BottomCenter), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (n in 1..4) {
                val on = kind == 4 + n
                Box(
                    Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(if (on) t.accent else Color(0xCC000000))
                        .border(1.dp, if (on) t.accent else Color(0x55FFFFFF), RoundedCornerShape(5.dp)).clickable { upd(t.p.copy(skin = 4 + n)) },
                    contentAlignment = Alignment.Center
                ) { Text(n.toString(), color = if (on) t.onAccent else Color(0xCCFFFFFF), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
        editing?.let { i ->
            SlotPicker(dashSlotKeys(t.p, kind)[i], { editing = null }) { key ->
                val keys = dashSlotKeys(t.p, kind).toMutableList().also { it[i] = key }
                val all = parseDashSlots(t.p.dashSlots) + (kind to keys)
                upd(t.p.copy(dashSlots = all.entries.joinToString(";") { "${it.key}=" + it.value.joinToString(",") }))
                editing = null
            }
        }
    }
}

@Composable
private fun SlotPicker(current: String, close: () -> Unit, pick: (String) -> Unit) {
    val t = LocalTheme.current
    BackHandler { close() }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable { close() }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(380.dp).padding(vertical = 24.dp).clip(RoundedCornerShape(14.dp)).background(t.panel)
                .border(2.dp, t.accent, RoundedCornerShape(14.dp)).clickable { }.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Ô này hiển thị gì?", color = t.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("Đóng", color = t.ink, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(t.panelHi).clickable { close() }.padding(horizontal = 14.dp, vertical = 6.dp))
            }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in (homePool(Vehicles.current).map { it.key } + "kml").chunked(2)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (k in row) {
                            val on = k == current
                            Text(
                                dashSlotName(k), color = if (on) t.onAccent else t.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(if (on) t.accent else t.panelHi).clickable { pick(k) }.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// Cụm bốn lốp gọn cho Home kiểu thể thao (Clock Classic) khi xe là Honda Accord
@Composable
fun TpmsStrip(openSettings: () -> Unit) {
    val t = LocalTheme.current
    val p = t.p
    val tp by TpmsManager.wheels.collectAsState()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (k in TPMS_WHEELS) {
            val bar = if (p.tpmsOn) tpmsValue(tp, "tpms$k") else null
            val temp = if (p.tpmsOn) tpmsValue(tp, "tpms${k}t") else null
            val low = bar != null && (bar * 10f < p.tpmsLow || bar * 10f > p.tpmsHigh)
            Column(
                Modifier.weight(1f).card(RoundedCornerShape(10.dp)).clickable { openSettings() }.padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(k + (temp?.let { " · ${it.toInt()}°C" } ?: ""), color = t.muted, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
                Text(
                    if (!p.tpmsOn) "TẮT" else bar?.let { dashNum(tpmsConv(it, p.tpmsUnit), tpmsDec(p.tpmsUnit)) + " " + tpmsUnitLabel(p.tpmsUnit) } ?: "--",
                    color = if (low) t.accent else t.ink, fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
                )
            }
        }
    }
}
