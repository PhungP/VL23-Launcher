@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package vn.navara.launcher

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.math.sqrt

// ---------- Khung vát góc kiểu đồng hồ xe ----------

// Khung lục giác: hai đầu nhọn trái phải
class HexShape(private val cut: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(size.width / 4f)
        val p = Path().apply {
            moveTo(c, 0f); lineTo(size.width - c, 0f); lineTo(size.width, size.height / 2f)
            lineTo(size.width - c, size.height); lineTo(c, size.height); lineTo(0f, size.height / 2f); close()
        }
        return Outline.Generic(p)
    }
}

class Chamfer(private val cut: Dp, private val left: Boolean, private val right: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val c = with(density) { cut.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2f)
        val w = size.width
        val h = size.height
        val p = Path().apply {
            moveTo(if (left) c else 0f, 0f)
            lineTo(if (right) w - c else w, 0f)
            if (right) lineTo(w, c)
            lineTo(w, if (right) h - c else h)
            if (right) lineTo(w - c, h)
            lineTo(if (left) c else 0f, h)
            if (left) lineTo(0f, h - c)
            lineTo(0f, if (left) c else 0f)
            close()
        }
        return Outline.Generic(p)
    }
}

val ClusterLine = Color(0xFF2C4A8A)
private val ClusterFill = listOf(Color(0xFF0B1A3D), Color(0xFF050D24))
private val Label = Color(0xFF7F9AD0)
private val GearBlue = Color(0xFF3D8BFF)

// Khung bo vát hai bên (left/right = có vát góc phía đó), nền xanh đen và viền xanh dương mảnh
@Composable
fun Modifier.panel(cut: Dp = 14.dp, left: Boolean = true, right: Boolean = true, line: Color? = null, border: Float = -1f): Modifier {
    val t = LocalTheme.current
    if (t.isHud) return this.themeFrame(t, line, border)
    val shape: Shape = if (t.mono != 0) Chamfer(cut, left, right) else when (t.p.frameShape) {
        1 -> RoundedCornerShape(14.dp)
        2 -> HexShape(18.dp)
        3 -> RectangleShape
        else -> Chamfer(cut * t.cutScale, left, right)
    }
    val c = line ?: (if (t.mono == 0) t.line else t.ink.copy(alpha = 0.45f))
    var m = this.clip(shape)
        .background(if (t.mono == 0) Brush.verticalGradient(t.fillG) else SolidColor(t.panelG))
    // Độ dày viền: border < 0 là mặc định của bộ giao diện; border = 0 là không viền
    val bw = if (border >= 0f) border else if (t.glowLike) 1.5f else 2f
    if (bw > 0f) {
        if (t.glowLike) m = m.border((bw + 3.5f).dp, c.copy(alpha = 0.18f), shape)   // SU-35 và Orange: quầng sáng neon quanh khung
        m = m.border(bw.dp, c, shape)
    }
    if (t.robotLike) {   // HUD Cyberpunk: hai đinh tán ở giữa hai cạnh bên
        m = m.drawBehind {
            val col = Color(0xFF9AA4B2)
            val o = 6.dp.toPx()
            drawCircle(col, 2.2.dp.toPx(), Offset(o, size.height / 2f))
            drawCircle(col, 2.2.dp.toPx(), Offset(size.width - o, size.height / 2f))
        }
    }
    return m
}

