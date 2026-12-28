package vn.navara.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ===== Cài đặt > Giao diện > Đổi giao diện: 5 thẻ xem trước, vẽ bằng chính mã giao diện với số liệu mẫu =====

class ThemeChoice(val skin: Int, val name: String, val sub: String, val desc: String, val color: Color)

val THEME_CHOICES = listOf(
    ThemeChoice(5, "SU-35", "Combat Tactical HUD", "Thang boost, nước và la bàn kiểu máy bay", Color(0xFF35E6DC)),
    ThemeChoice(6, "Orange", "Motorsport Racing HUD", "Dải tua ngang, số cấp khổng lồ", Color(0xFFFF941F)),
    ThemeChoice(7, "Cyber", "Futuristic Mechanical HUD", "Đồng hồ cơ lớn, mô-đun công nghiệp", Color(0xFF47DCEB)),
    ThemeChoice(0, "Clock Classic", "Classic Original", "Đồng hồ tua, ảnh xe (bố cục Thể thao)", Color(0xFFFF7A1A)),
    ThemeChoice(8, "Clock Premium", "Luxury Automotive", "Giờ lớn, hai mặt đồng hồ", Color(0xFF4D83FF)),
)

fun themeChoice(skin: Int): ThemeChoice = THEME_CHOICES.firstOrNull { it.skin == skin } ?: THEME_CHOICES[3]

private val SAMPLE_OBD = ObdData(speed = 62, rpm = 2150, coolant = 87, load = 38, intake = 41, volt = 14.1f, boost = 0.62f, gear = 4, ex = mapOf("lper100" to 7.2f, "throttle" to 24f), status = ObdManager.OK)

// Home thu nhỏ của một giao diện
@Composable
internal fun ThemePreview(p: UiPrefs, skin: Int, modifier: Modifier) {
    val theme = remember(p, skin) { Theme(p.copy(skin = skin), null) }
    val wide = if (p.screenMode == 1) 682.67f else 640f
    BoxWithConstraints(modifier.background(theme.bg).clipToBounds(), contentAlignment = Alignment.Center) {
        val px = minOf(constraints.maxWidth / wide, constraints.maxHeight / 384f)   // thu vừa cả khung, không cắt mép
        CompositionLocalProvider(LocalTheme provides theme, LocalDensity provides Density(px, theme.scale)) {
            Box(Modifier.requiredSize(wide.dp, 384.dp)) {
                if (skin == 0) HomeSport(SAMPLE_OBD, MediaInfo(title = "Thành phố ngủ quên", hasAccess = true, playing = true), {}, Nav(0, {}, {}, {}, PAGE_IDS))
                else {
                    val layout = dashLayout(skin)
                    val d = sampleDashData(SAMPLE_OBD, p, skin)
                    Canvas(Modifier.fillMaxSize()) { val k = size.height / 384f; scale(k, k, Offset.Zero) { layout.back(Pen(this), d, wide) } }
                    val car = layout.car(wide)
                    Box(Modifier.requiredSize(wide.dp, 384.dp)) {
                        CarImage(Modifier.align(Alignment.TopStart).padding(start = car.left.dp, top = car.top.dp).requiredSize(car.width.dp, car.height.dp), 0.82f)
                    }
                    Canvas(Modifier.fillMaxSize()) {
                        val k = size.height / 384f
                        scale(k, k, Offset.Zero) {
                            val pen = Pen(this)
                            layout.front(pen, d, wide)
                            val s = layout.song(wide)
                            pen.text(s.x, s.baseline, d.song, s.size, s.ink, s.weight, it = s.italic, maxW = s.w)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ThemePicker(p: UiPrefs, onPick: (Int) -> Unit, onClose: () -> Unit) {
    val t = LocalTheme.current
    BackHandler { onClose() }
    // chữ không phóng theo cỡ chữ để đủ chỗ cho cả 5 thẻ trên một màn hình
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
    Column(
        Modifier.fillMaxSize().background(t.bg)
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
            .verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("‹ Giao diện", color = t.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(t.panelHi).clickable { onClose() }.padding(horizontal = 14.dp, vertical = 7.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text("Chọn giao diện", color = t.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold) }
            Text("Chạm thẻ để đổi ngay", color = t.muted, fontSize = 11.sp)
        }
        for (row in THEME_CHOICES.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (c in row) {
                val on = p.skin == c.skin
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(t.panel)
                        .border(if (on) 3.dp else 1.dp, if (on) c.color else t.line, RoundedCornerShape(9.dp))
                ) {
                    Box {
                        ThemePreview(p, c.skin, Modifier.fillMaxWidth().aspectRatio(1.75f))
                        Box(Modifier.matchParentSize().clickable { onPick(c.skin) })
                    }
                    Column(Modifier.fillMaxWidth().background(t.panel).clickable { onPick(c.skin) }.padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(c.name + if (on) "  ✓" else "", color = t.ink, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        Text(c.sub, color = c.color, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(c.desc, color = t.muted, fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (row.size < 3) Box(Modifier.weight(1f))
        }
    }
    }
}
