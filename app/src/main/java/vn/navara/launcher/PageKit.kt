package vn.navara.launcher

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

// ===== Thành phần chung của các trang theo mockup (design-proposal/pages), chỉ dùng cho SU-35, Orange, Cyber, Clock Premium =====

fun Theme.cap(s: String): String = if (kind in 5..7) s.uppercase(Locale("vi")) else s
// màu nhấn phụ cho đường kẻ và viền theo mockup (SU-35 xanh đậm, Orange vàng cam, Cyber tím, Premium xanh nhạt)
val Theme.line2: Color get() = when (kind) { 5 -> blue; 6 -> Color(0xFFFFC15C); else -> accent2 }
val Theme.titleSpacing: TextUnit get() = when (kind) { 5 -> 2.sp; 7 -> 1.sp; else -> 0.sp }
val Theme.titleWeight: FontWeight get() = when (kind) { 6 -> FontWeight.Black; 8 -> FontWeight.Medium; else -> FontWeight.Bold }
val Theme.numWeight: FontWeight get() = when (kind) { 5 -> FontWeight.SemiBold; 6 -> FontWeight.Black; 7 -> FontWeight.Medium; else -> FontWeight.Light }
val Theme.slant: FontStyle get() = if (kind == 6) FontStyle.Italic else FontStyle.Normal

// Nền trang: SU-35 lưới đứng mờ, Orange gạch chéo, Cyber và Premium quầng sáng
fun Modifier.themePageBackground(t: Theme): Modifier = drawBehind {
    drawRect(t.bg)
    val d = density
    when (t.kind) {
        5 -> { var x = 0f; while (x <= size.width) { drawLine(t.accent.copy(alpha = 0.05f), Offset(x, 0f), Offset(x, size.height), d); x += 32 * d } }
        6 -> { var x = -size.height; while (x < size.width) { drawLine(Color.White.copy(alpha = 0.025f), Offset(x, size.height), Offset(x + size.height, 0f), d); x += 14 * d } }
        7 -> drawRect(Brush.radialGradient(listOf(t.accent.copy(alpha = 0.09f), Color.Transparent), Offset(size.width * 0.3f, size.height * 0.45f), size.width * 0.6f))
        8 -> drawRect(Brush.radialGradient(listOf(Color(0xFF14213F), t.bg), Offset(size.width * 0.5f, size.height * 0.3f), size.width * 0.65f))
    }
}

@Composable
fun ThemeText(text: String, size: TextUnit, modifier: Modifier = Modifier, color: Color? = null, spacing: TextUnit? = null) {
    val t = LocalTheme.current
    Text(t.cap(text), color = color ?: t.ink, fontSize = size, fontWeight = t.titleWeight, fontStyle = t.slant, letterSpacing = spacing ?: t.titleSpacing, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

// Nút theo khung của giao diện: chính (nền màu nhấn) hoặc phụ (nền tối, viền màu nhấn)
@Composable
fun ThemeButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false, size: TextUnit = 15.sp, height: Dp = 36.dp, pad: Dp = 14.dp, onClick: () -> Unit) {
    val t = LocalTheme.current
    Box(
        modifier.height(height).themeSurface(t, if (primary) t.accent else t.panel, if (primary) t.accent else t.accent.copy(alpha = 0.85f), 1.2f)
            .clickable(onClick = onClick).padding(horizontal = pad),
        contentAlignment = Alignment.Center
    ) { Text(t.cap(label), color = if (primary) t.onAccent else t.ink, fontSize = size, fontWeight = FontWeight.ExtraBold, maxLines = 1) }
}

// Đầu trang phủ (Hành trình, Sức khoẻ xe): tiêu đề trái, nút Đóng phải, vạch ngăn
@Composable
fun ThemeHeader(title: String, close: () -> Unit) {
    val t = LocalTheme.current
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ThemeText(title, 21.sp, Modifier.weight(1f))
            ThemeButton("Đóng", primary = true, size = 14.sp, height = 32.dp, onClick = close)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(1.2.dp).drawBehind { drawRect(t.line2.copy(alpha = 0.8f)) })
    }
}

// Ô số: nhãn trên, giá trị lớn + đơn vị nhỏ ở dưới, thanh mức (nếu có)
@Composable
fun ThemeTile(label: String, value: String, unit: String, modifier: Modifier, f: Float? = null, hot: Boolean = false, note: String = "", size: TextUnit = 30.sp) {
    val t = LocalTheme.current
    Column(modifier.card(special = hot).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(t.cap(label), color = t.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (note.isNotEmpty()) Text(note, color = t.muted, fontSize = 11.sp, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = if (hot) t.accent else t.ink, fontSize = size, lineHeight = size, fontWeight = t.numWeight, fontStyle = t.slant, maxLines = 1)
            if (unit.isNotEmpty()) Text("  $unit", color = t.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
        }
        if (f != null) Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(3.dp).drawBehind {
            drawRect(t.ink.copy(alpha = 0.14f))
            drawRect(if (hot) t.accent2 else t.accent, size = Size(this.size.width * f.coerceIn(0f, 1f), this.size.height))
        })
    }
}
