package vn.navara.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Hai màn hình phủ: Máy tính hành trình và Sức khoẻ xe. Mở từ trang OBD hoặc Cài đặt > Xe và OBD.

private fun num(v: Double?, dec: Int) = if (v == null) "—" else String.format(Locale.US, "%." + dec + "f", v)
private fun dur(ms: Long): String { val s = ms / 1000; return String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) }
private fun date(ms: Long) = SimpleDateFormat("dd/MM HH:mm", Locale.US).format(Date(ms))

@Composable
private fun OverlayPage(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val t = LocalTheme.current
    BackHandler(onBack = close)
    Box(Modifier.fillMaxSize().then(if (t.isHud) Modifier.themePageBackground(t) else Modifier.background(if (t.p.dark || t.mono != 0) t.bg else t.panel)).clickable { }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 8.dp)) {
            if (t.isHud) ThemeHeader(title, close)
            else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = t.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                ActionBtn("Đóng", onClick = close)
            }
            Spacer(Modifier.height(6.dp))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
        }
    }
}

@Composable
private fun ActionBtn(text: String, primary: Boolean = true, onClick: () -> Unit) {
    val t = LocalTheme.current
    if (t.isHud) { ThemeButton(text, primary = primary, onClick = onClick); return }
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(t.accent).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(text, color = t.onAccent, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun Cell(label: String, value: String, modifier: Modifier, note: String = "", f: Float? = null) {
    val t = LocalTheme.current
    if (t.isHud) {
        // tách đơn vị ra chữ nhỏ khi giá trị là số ("18,4 km")
        val cut = value.lastIndexOf(' ').takeIf { it > 0 && (value.first().isDigit() || value.first() == '—') } ?: value.length
        Column(modifier) {
            ThemeTile(label, value.substring(0, cut), value.substring(cut).trim(), Modifier.fillMaxWidth().height(if (f != null) 86.dp else 68.dp), f = f, size = 26.sp)
            if (note.isNotEmpty()) Text(note, color = t.muted, fontSize = 12.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp))
        }
        return
    }
    Column(modifier.clip(RoundedCornerShape(10.dp)).background(t.panelHi).padding(horizontal = 10.dp, vertical = 6.dp)) {
        Text(label, color = t.muted, fontSize = 14.sp, maxLines = 1)
        Text(value, color = t.ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        if (note.isNotEmpty()) Text(note, color = t.muted, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun Line(text: String, strong: Boolean = false) {
    val t = LocalTheme.current
    if (t.isHud && strong) { ThemeText(text, 15.sp); return }
    Text(text, color = if (strong) t.ink else t.muted, fontSize = if (strong) 18.sp else 15.sp, fontWeight = if (strong) FontWeight.Bold else FontWeight.Normal)
}

@Composable
private fun MainMetricCell(modifier: Modifier) {
    val o by ObdManager.data.collectAsState()
    val ok = o.status == ObdManager.OK
    if (Vehicles.current.turbo > 0) Cell("Turbo Boost", num(o.boost?.takeIf { ok }?.toDouble(), 2) + " bar", modifier, if (ok) "từ OBD" else "không có dữ liệu")
    else Cell("Bướm ga", num(o.ex["throttle"]?.takeIf { ok }?.toDouble(), 0) + " %", modifier, if (ok) "từ OBD" else "không có dữ liệu")
}

@Composable
fun TripScreen(close: () -> Unit) {
    val s by Trips.state.collectAsState()
    var confirm by remember { mutableStateOf("") }     // thao tác xoá cần bấm lần hai
    LaunchedEffect(confirm) { if (confirm.isNotEmpty()) { delay(4000); confirm = "" } }
    OverlayPage("Máy tính hành trình", close) {
        val c = s.current
        val measured = c != null && c.speedSamples > 0
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (LocalTheme.current.isHud) MainMetricCell(Modifier.weight(1f))   // bốn giao diện mới: thay tốc độ bằng boost / bướm ga
            else Cell("Tốc độ hiện tại", num(s.speedKmh, 0) + " km/h", Modifier.weight(1f), if (s.speedKmh == null) "không có dữ liệu" else "nguồn " + s.speedSource)
            Cell("Quãng đường", num(if (measured) c!!.distanceKm else null, 1) + " km", Modifier.weight(1f), if (c != null) "nguồn " + c.distanceSource else "")
            Cell("Tốc độ lớn nhất", num(if (measured) c!!.maxSpeedKmh else null, 0) + " km/h", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Cell("Thời gian lái", if (c == null) "—" else dur(c.drivingTimeMs), Modifier.weight(1f))
            Cell("Thời gian trôi qua", if (c == null) "—" else dur(c.elapsedTimeMs), Modifier.weight(1f))
            Cell("TB khi chạy", num(c?.averageSpeedKmh, 0) + " km/h", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (c == null) ActionBtn("Bắt đầu chuyến") { Trips.start() }
            else {
                ActionBtn("Kết thúc và lưu") { Trips.end() }
                ActionBtn(if (confirm == "reset") "Bấm lần nữa để xoá" else "Đặt lại", primary = false) {
                    if (confirm == "reset") { Trips.reset(); confirm = "" } else confirm = "reset"
                }
                Line("Bắt đầu " + date(c.startTime))
            }
        }
        Line("Lịch sử chuyến đi", true)
        if (s.history.isEmpty()) Line("Chưa có chuyến nào được lưu.")
        val th = LocalTheme.current
        for (r in s.history) {
            if (th.isHud) Column(Modifier.fillMaxWidth().card().padding(horizontal = 14.dp, vertical = 7.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(date(r.startTime) + (r.endTime?.let { " → " + date(it) } ?: ""), color = th.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(num(r.distanceKm, 1) + " km · lái " + dur(r.drivingTimeMs), color = th.ink, fontSize = 14.sp)
                }
                Text("TB " + num(r.averageSpeedKmh, 0) + " · max " + num(r.maxSpeedKmh, 0) + " km/h · " + r.distanceSource, color = th.muted, fontSize = 12.sp)
            }
            else Line(
                date(r.startTime) + (r.endTime?.let { " → " + date(it) } ?: "") + "  •  " + num(r.distanceKm, 1) + " km  •  lái " + dur(r.drivingTimeMs) +
                    "  •  TB " + num(r.averageSpeedKmh, 0) + "  •  max " + num(r.maxSpeedKmh, 0) + " km/h  •  " + r.distanceSource
            )
        }
        if (s.history.isNotEmpty()) Row {
            ActionBtn(if (confirm == "hist") "Bấm lần nữa để xoá" else "Xoá lịch sử") {
                if (confirm == "hist") { Trips.clearHistory(); confirm = "" } else confirm = "hist"
            }
        }
        Line("Quãng đường tính từ tốc độ OBD (GPS khi OBD không có), nên có thể lệch so với đồng hồ xe. Chỉ ghi khi ứng dụng đang chạy.")
    }
}

@Composable
fun HealthScreen(close: () -> Unit) {
    val ctx = LocalContext.current
    val d by ObdManager.data.collectAsState()
    val dtc by ObdManager.dtc.collectAsState()
    val now by produceState(monoMs()) { while (true) { value = monoMs(); delay(1000) } }
    // build ở mỗi lần vẽ để giá trị mới cập nhật ngay; `now` bảo đảm vẫn vẽ lại khi không còn dữ liệu
    val h = VehicleHealth.build(d, maxOf(now, monoMs()))
    OverlayPage("Sức khoẻ xe", close) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Cell("Kết nối OBD", h.connectionState.label, Modifier.weight(1f))
            Cell("Liên lạc ECU", if (h.ecuResponding) "Đang trả lời" else "Không có", Modifier.weight(1f))
        }
        Line(d.status)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in h.metrics) Cell(m.label, m.valueText(), Modifier.weight(1f), m.statusText(),
                f = m.reading.value?.toFloat()?.let { when (m.unit) { "V" -> (it - 10f) / 5f; "%" -> it / 100f; else -> it / 120f } } ?: 0f)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionBtn(if (dtc.busy) "Đang đọc…" else "Đọc mã lỗi") { if (!dtc.busy) ObdManager.requestDtc() }
            if (ObdManager.manualOff) ActionBtn("Kết nối lại", primary = false) { ObdManager.restart(ctx, loadPrefs(ctx).obdSource) }
            else {
                ActionBtn("Kết nối lại", primary = false) { ObdManager.restart(ctx, loadPrefs(ctx).obdSource) }
                ActionBtn("Ngắt OBD", primary = false) { ObdManager.disconnect() }
            }
        }
        if (dtc.error.isNotEmpty()) Text(dtc.error, color = Color(0xFFE8383D), fontSize = 16.sp)
        if (dtc.scannedAtMs > 0L) {
            Line("Lần quét: " + date(dtc.scannedAtMs))
            CodeList("Mã đã lưu", dtc.stored)
            CodeList("Mã đang chờ xác nhận", dtc.pending)
            CodeList("Mã vĩnh viễn", dtc.permanent)
            Line("Không thấy mã không có nghĩa là xe không có lỗi: chỉ đọc hộp điều khiển động cơ và chỉ các mã OBD-II tiêu chuẩn.")
        }
        Line("Ứng dụng chỉ đọc, không xoá mã lỗi, và không thay thế cảnh báo của xe.")
    }
}

@Composable
private fun CodeList(title: String, list: DtcList?) {
    if (list == null) return
    val codes = list.codes
    Line(title + ": " + when { codes == null -> "không đọc được (" + list.note + ")"; codes.isEmpty() -> "không có mã nào được trả về"; else -> "${codes.size} mã" }, true)
    codes?.forEach { Line(it + "  —  " + Dtc.describe(it)) }
}
