package vn.navara.launcher

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.io.File

// Các trang của launcher (id) và thứ tự mặc định
val PAGE_IDS = listOf("home", "map", "music", "telemetry", "apps")

// Chuỗi thứ tự đã lưu -> danh sách đủ các trang, mỗi trang đúng một lần (thiếu thì bổ sung cuối, lạ thì bỏ)
fun parsePageOrder(s: String): List<String> {
    val got = s.split(",").map { it.trim() }.filter { it in PAGE_IDS }.distinct()
    return got + PAGE_IDS.filter { it !in got }
}

fun pageName(id: String): String = when (id) {
    "home" -> "Trang chủ (OBD)"
    "telemetry" -> "Thông số OBD (xe đua)"
    "apps" -> "Ứng dụng"
    "map" -> "Bản đồ"
    else -> "Nhạc"
}

data class UiPrefs(
    val dark: Boolean = true,
    val accent: Int = 0xFFFF8A1F.toInt(),
    val accent2: Int = 0xFF2F7BFF.toInt(),
    val iconSize: Int = 1,   // 0..3: nhỏ, vừa, lớn, rất lớn
    val textSize: Int = 1,   // 0..3: nhỏ, vừa, lớn, rất lớn
    val bgStyle: Int = 0,    // 0 trơn, 1 đường đồng mức, 2 chuyển màu, 3 ảnh
    val cardStyle: Int = 0,  // 0 đặc, 1 viền mỏng, 2 kính mờ
    val dim: Int = 1,        // độ tối của ảnh nền 0..2
    val obdSource: Int = 0,  // 0 kết nối trực tiếp, 1 Torque Pro
    val hideBar: Boolean = true,
    val whiteIcons: Boolean = true,
    val navaraIcons: Boolean = true,    // biểu tượng ứng dụng đồng nhất kiểu Navara (trắng/cam/xanh)
    val titleBar: Boolean = false,
    val autoStart: Boolean = true,
    val trafficAlert: Boolean = true,   // cảnh báo giới hạn tốc độ / camera
    val alertSound: Boolean = true,     // âm báo khi cảnh báo
    val speedDebug: Boolean = false,    // hiện thông tin ghép đường để thử nghiệm
    val goongSpeed: Boolean = false,    // hỏi Goong Speed Limit API khi OSM thiếu (dùng goongApiKey, có thể tính phí)
    val goongDaily: Int = 100,          // ngân sách request mỗi ngày
    val goongMonthly: Int = 1000,       // ngân sách request mỗi tháng
    val goongRps: Int = 1,              // tối đa request mỗi giây
    val goongFirst: Boolean = true,     // khi khác OSM thì hiện số của Goong
    val pageOrder: String = "home,map,music,telemetry,apps",  // thứ tự các trang khi vuốt
    val obdTiles: String = "",         // thông số hiển thị ở trang theo dõi OBD: rỗng = mặc định, "-" = không hiện gì, hoặc danh sách khoá
    val loadSource: Int = 0,            // nguồn thanh engine load: 0 tự động, 1 tính toán, 2 chân ga, 3 mô-men
    val mapEngine: Int = 0,             // công cụ bản đồ: 0 MapLibre + MapTiler (cần khoá), 1 OSM đơn giản, 2 Google Maps (cần khoá), 3 MapLibre + Goong (cần khoá)
    val mapTilerKey: String = "",       // khoá API MapTiler nhập trong Cài đặt (nếu trống dùng khoá khai báo lúc build)
    val gearTrim: Int = 2,              // hiệu chỉnh cấp số: 0..4 = -6%, -3%, 0, +3%, +6%
    val mapMarker: Int = 1,             // biểu tượng xe trên bản đồ: 0 xe bán tải, 1 tam giác (mặc định)
    val mapHeadingUp: Boolean = true,   // bản đồ xoay theo hướng xe (xe luôn hướng lên), mặc định bật
    val mapStyle: Int = 0,              // bản đồ trang 3: 0 theo giao diện, 1 luôn sáng, 2 luôn tối
    val skin: Int = 0,                  // bộ giao diện cho mọi trang: 0 đồng hồ xe, 5 SU-35 Combat, 6 Orange Racing, 7 Cyber Mechanical, 8 Clock Premium (Robot 3, SciFi 4 và 1, 2 đã bỏ)
    val mapTheme: Int = 0,              // kiểu bản đồ MapTiler: 0 Streets, 1 OpenStreetMap, 2 Bright
    val mapTilt: Boolean = true,        // nghiêng bản đồ 3D khi xoay theo hướng xe (MapLibre)
    val carImg: Int = 0,                // hình xe ở trang 1: 0 ảnh Navara, 1 ảnh riêng, 2 khung dây, 3 bóng xe
    val carVer: Int = 0,                // tăng mỗi khi chọn ảnh xe riêng mới (để nạp lại ảnh)
    val gearStyle: Int = 0,             // cách hiện cấp số ở trang 1: 0 số thể thao, 1 ô cấp số
    val homeTiles: String = "rpm,load,coolant,boost,iat,volt",   // các ô thông số ở trang 1 (nửa đầu cột trái từ trên xuống, nửa sau cột phải); thiếu thì lấy theo mặc định
    val homeText: Int = 0,              // màu chữ ở trang 1: 0 theo giao diện, 1..8 theo bảng HOME_COLORS
    val homeLine: Int = 0,              // màu viền các hộp ở trang 1
    val homeGear: Int = 0,              // màu số cấp ở trang 1
    val carPhoto: Int = 0,              // ảnh đang chọn trong danh sách ảnh của hồ sơ xe
    val googleKey: String = "",         // khoá API Google Maps (Maps JavaScript API) do người dùng nhập
    val mapTraffic: Boolean = true,     // hiện lớp giao thông trên bản đồ Google
    val goongMapKey: String = "",       // khoá Maptiles của Goong (vẽ bản đồ) do người dùng nhập
    val goongApiKey: String = "",  // khoá API của Goong do người dùng nhập: tìm địa chỉ (Geocoding), và chỉ đường nếu bật goongRoute
    val goongRoute: Boolean = false,    // chỉ đường bằng Goong Direction (tắt = dùng OSRM, không tốn hạn mức Goong)
    val vehicle: String = "nissan_navara_2023_vl",   // hồ sơ xe đang chọn (Vehicles.kt)
    val glass: Int = 3,                 // độ trong suốt của khung/ô: 0 đặc ... 4 trong suốt hoàn toàn
    val frameShape: Int = 0,            // hình khung: 0 vát góc, 1 bo tròn, 2 lục giác, 3 vuông
    val homeOffsets: String = "",       // vị trí đã kéo của các ô ở trang 1: "id=dx,dy;..." (dp)
    val iconBlue: Boolean = false,      // biểu tượng ứng dụng: xanh kết hợp trắng theo tông đồng hồ xe
    val mapDock: Boolean = false,       // luôn hiện thanh dock trên bản đồ; tắt thì dock chỉ hiện khi chạm bản đồ
    val navVoice: Boolean = true,       // đọc chỉ dẫn dẫn đường bằng giọng nói
    val homeLayout: Int = 0,            // bố cục trang 1 (bộ Đồng hồ xe): 0 bố cục mới (ảnh xe + 6 ô), 1 thể thao (đồng hồ vòng tua dạng cung)
    val hudHide: String = "",           // các ô HUD đã tắt, ngăn bằng dấu phẩy: time, music, load, speed, coolant, intake, volt, fuel, tpms
    val hudSwitch: Boolean = false,     // hiện ba nút [1] [2] [3] chuyển nhanh bộ HUD ở góc trang 1
    val tileBorder: Int = 2,            // độ dày viền ô thông số (trang 1 và trang OBD): 0 không viền, 1 mảnh, 2 vừa (như các bản trước), 3 dày, 4 rất dày
    val obdStyle: Int = 0,              // kiểu hiển thị thông số ở trang OBD: 0 thẻ (số và thanh nhỏ), 1..6 = số, kim, cung, thanh, số điện tử, đồ thị
    val obdCols: Int = 4,               // số cột thông số ở trang OBD (3..6)
    val homeCount: Int = 6,             // số ô thông số ở trang 1 (2..10), chia hai cột trái và phải
    val homeThick: Int = 3,             // độ dày ô: 0 rất mỏng, 1 mỏng, 2 vừa, 3 dày (đầy hàng, như các bản trước)
    val homeStyle: Int = 0,             // kiểu hiển thị mặc định của ô: 0 số, 1 đồng hồ kim, 2 đồng hồ cung, 3 thanh, 4 số điện tử, 5 đồ thị
    val homeStyles: String = "",        // kiểu riêng từng ô: "t0=1;t3=4"
    val homeSizes: String = "",         // kích thước riêng từng ô (hệ số rộng, cao so với ô gốc): "t0=1.2,0.9"
    val screenMode: Int = 0,            // màn hình xe: 0 = 800×480 (Navara), 1 = 1280×720 (Honda Accord)
    val tpmsOn: Boolean = false,        // đọc cảm biến áp suất lốp (TPMS) mua ngoài qua Bluetooth
    val tpmsUnit: Int = 0,              // đơn vị áp suất lốp: 0 bar, 1 psi, 2 kPa
    val tpmsMap: String = "",           // gán cảm biến cho bánh xe: "FL=AA:BB:CC:DD:EE:FF;FR=..." (FL trước trái, FR trước phải, RL sau trái, RR sau phải)
    val tpmsAbs: Boolean = true,        // cảm biến báo áp suất tuyệt đối: trừ áp khí quyển để ra áp suất lốp
    val tpmsTrim: Int = 0,              // hiệu chỉnh áp suất lốp, đơn vị 0,01 bar (âm hoặc dương)
    val tpmsLow: Int = 20,              // ngưỡng áp suất thấp, đơn vị 0,1 bar
    val tpmsHigh: Int = 32,             // ngưỡng áp suất cao, đơn vị 0,1 bar
    val dashSlots: String = "",         // thông số từng ô trên Home của giao diện 5..8: "5=boost,coolant,...;6=..." (rỗng = mặc định)
)

fun loadPrefs(c: Context): UiPrefs {
    val s = c.getSharedPreferences("ui", Context.MODE_PRIVATE)
    if (s.getInt("ver", 0) < 2) {
        // Bản 0.3: biểu tượng xe mặc định là tam giác và bản đồ mặc định xoay theo hướng xe. Áp dụng một lần cho cả máy đã cài bản cũ.
        s.edit().putInt("mapMarker", 1).putBoolean("mapHeadingUp", true).putInt("ver", 2).apply()
    }
    if (s.getInt("ver", 0) < 3) {
        // Bản 0.35: nút 2D/3D chuyển vào Cài đặt, bản đồ mặc định 3D. Áp dụng một lần, sau đó giữ theo người dùng chọn.
        s.edit().putBoolean("mapTilt", true).putInt("ver", 3).apply()
    }
    // Đã bỏ trợ lý AI: xoá khoá API còn lưu trên máy
    if (s.contains("geminiKey") || s.contains("aiCfg")) s.edit().remove("geminiKey").remove("aiCfg").remove("geminiModel").remove("aiProvider").apply()
    val d = UiPrefs()
    return UiPrefs(
        dark = s.getBoolean("dark", d.dark),
        accent = s.getInt("accent", d.accent),
        accent2 = s.getInt("accent2", d.accent2),
        iconSize = s.getInt("iconSize", d.iconSize),
        textSize = s.getInt("textSize", d.textSize),
        bgStyle = s.getInt("bgStyle", d.bgStyle),
        cardStyle = s.getInt("cardStyle", d.cardStyle),
        dim = s.getInt("dim", d.dim),
        obdSource = s.getInt("obdSource", d.obdSource),
        hideBar = s.getBoolean("hideBar", d.hideBar),
        whiteIcons = s.getBoolean("whiteIcons", d.whiteIcons),
        navaraIcons = s.getBoolean("navaraIcons", d.navaraIcons),
        titleBar = s.getBoolean("titleBar", d.titleBar),
        autoStart = s.getBoolean("autoStart", d.autoStart),
        trafficAlert = s.getBoolean("trafficAlert", d.trafficAlert),
        alertSound = s.getBoolean("alertSound", d.alertSound),
        speedDebug = s.getBoolean("speedDebug", d.speedDebug),
        goongSpeed = s.getBoolean("goongSpeed", d.goongSpeed),
        goongDaily = s.getInt("goongDaily", d.goongDaily),
        goongMonthly = s.getInt("goongMonthly", d.goongMonthly),
        goongRps = s.getInt("goongRps", d.goongRps),
        goongFirst = s.getBoolean("goongFirst", d.goongFirst),
        mapStyle = s.getInt("mapStyle", d.mapStyle),
        mapHeadingUp = s.getBoolean("mapHeadingUp", d.mapHeadingUp),
        pageOrder = (s.getString("pageOrder", null) ?: d.pageOrder).let { if (it == "home,telemetry,apps,map,music" || it == "home,apps,map,music,telemetry") d.pageOrder else it },  // thứ tự mặc định cũ -> mặc định mới
        loadSource = s.getInt("loadSource", d.loadSource).coerceIn(0, 3),
        mapEngine = s.getInt("mapEngine", d.mapEngine).coerceIn(0, 3),
        mapTilerKey = s.getString("mapTilerKey", d.mapTilerKey) ?: d.mapTilerKey,
        gearTrim = s.getInt("gearTrim", d.gearTrim).coerceIn(0, 4),
        obdTiles = s.getString("obdTiles", d.obdTiles) ?: d.obdTiles,
        mapMarker = if (s.getInt("mapMarker", d.mapMarker) == 1) 1 else 0,  // giá trị cũ (đã bỏ chấm tròn) quy về xe bán tải
        skin = s.getInt("skin", d.skin).let { if (it in 5..8) it else 0 },   // Robot (3) và SciFi (4) đã bỏ từ 0.28: về Đồng hồ
        mapTheme = s.getInt("mapTheme", d.mapTheme).coerceIn(0, 2),
        mapTilt = s.getBoolean("mapTilt", d.mapTilt),
        homeLayout = s.getInt("homeLayout", d.homeLayout).coerceIn(0, 1),
        homeCount = s.getInt("homeCount", d.homeCount).coerceIn(2, 10),
        hudHide = s.getString("hudHide", d.hudHide) ?: d.hudHide,
        hudSwitch = s.getBoolean("hudSwitch", d.hudSwitch),
        tileBorder = s.getInt("tileBorder", d.tileBorder).coerceIn(0, 4),
        obdStyle = s.getInt("obdStyle", d.obdStyle).coerceIn(0, 6),
        obdCols = s.getInt("obdCols", d.obdCols).coerceIn(3, 6),
        homeThick = s.getInt("homeThick", d.homeThick).coerceIn(0, 3),
        homeStyle = s.getInt("homeStyle", d.homeStyle).coerceIn(0, 5),
        homeStyles = s.getString("homeStyles", d.homeStyles) ?: d.homeStyles,
        homeSizes = s.getString("homeSizes", d.homeSizes) ?: d.homeSizes,
        // Máy chưa từng chọn: lấy theo hồ sơ xe đang dùng (Honda Accord = 1280×720, còn lại 800×480)
        screenMode = if (s.contains("screenMode")) s.getInt("screenMode", 0).coerceIn(0, 1) else if ((s.getString("vehicle", "") ?: "").contains("honda")) 1 else 0,
        tpmsOn = s.getBoolean("tpmsOn", d.tpmsOn),
        tpmsUnit = s.getInt("tpmsUnit", d.tpmsUnit).coerceIn(0, 2),
        tpmsMap = s.getString("tpmsMap", d.tpmsMap) ?: d.tpmsMap,
        tpmsAbs = s.getBoolean("tpmsAbs", d.tpmsAbs),
        tpmsTrim = s.getInt("tpmsTrim", d.tpmsTrim).coerceIn(-60, 60),
        tpmsLow = s.getInt("tpmsLow", d.tpmsLow).coerceIn(5, 40),
        tpmsHigh = s.getInt("tpmsHigh", d.tpmsHigh).coerceIn(10, 60),
        dashSlots = s.getString("dashSlots", d.dashSlots) ?: d.dashSlots,
        navVoice = s.getBoolean("navVoice", d.navVoice),
        mapDock = s.getBoolean("mapDock", d.mapDock),
        iconBlue = s.getBoolean("iconBlue", d.iconBlue),
        glass = s.getInt("glass", d.glass).coerceIn(0, 4),
        vehicle = s.getString("vehicle", d.vehicle) ?: d.vehicle,
        carPhoto = s.getInt("carPhoto", d.carPhoto).coerceAtLeast(0),
        homeText = s.getInt("homeText", d.homeText).coerceIn(0, HOME_COLORS.size),
        homeLine = s.getInt("homeLine", d.homeLine).coerceIn(0, HOME_COLORS.size),
        homeGear = s.getInt("homeGear", d.homeGear).coerceIn(0, HOME_COLORS.size),
        goongMapKey = s.getString("goongMapKey", d.goongMapKey) ?: d.goongMapKey,
        googleKey = s.getString("googleKey", d.googleKey) ?: d.googleKey,
        mapTraffic = s.getBoolean("mapTraffic", d.mapTraffic),
        goongApiKey = s.getString("goongApiKey", d.goongApiKey) ?: d.goongApiKey,
        goongRoute = s.getBoolean("goongRoute", d.goongRoute),
        frameShape = s.getInt("frameShape", d.frameShape).coerceIn(0, 3),
        homeOffsets = s.getString("homeOffsets", d.homeOffsets) ?: d.homeOffsets,
        carImg = s.getInt("carImg", d.carImg).coerceIn(0, 3),
        carVer = s.getInt("carVer", d.carVer),
        gearStyle = s.getInt("gearMode", if (s.getInt("gearStyle", 0) == 3) 1 else 0).coerceIn(0, 1),
        homeTiles = s.getString("homeTiles", d.homeTiles) ?: d.homeTiles,
    )
}

fun savePrefs(c: Context, p: UiPrefs) {
    c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit()
        .putBoolean("dark", p.dark).putInt("accent", p.accent).putInt("accent2", p.accent2)
        .putInt("iconSize", p.iconSize).putInt("textSize", p.textSize).putInt("bgStyle", p.bgStyle)
        .putInt("cardStyle", p.cardStyle).putInt("dim", p.dim).putInt("obdSource", p.obdSource)
        .putBoolean("hideBar", p.hideBar).putBoolean("whiteIcons", p.whiteIcons).putBoolean("navaraIcons", p.navaraIcons)
        .putBoolean("titleBar", p.titleBar).putBoolean("autoStart", p.autoStart)
        .putBoolean("trafficAlert", p.trafficAlert).putBoolean("alertSound", p.alertSound).putBoolean("speedDebug", p.speedDebug).putBoolean("goongSpeed", p.goongSpeed).putInt("goongDaily", p.goongDaily).putInt("goongMonthly", p.goongMonthly).putInt("goongRps", p.goongRps).putBoolean("goongFirst", p.goongFirst).putInt("mapStyle", p.mapStyle).putBoolean("mapHeadingUp", p.mapHeadingUp).putInt("mapMarker", p.mapMarker)
        .putString("pageOrder", p.pageOrder).putInt("loadSource", p.loadSource).putString("obdTiles", p.obdTiles)
        .putInt("mapEngine", p.mapEngine).putString("mapTilerKey", p.mapTilerKey).putInt("gearTrim", p.gearTrim)
        .putInt("skin", p.skin).putInt("mapTheme", p.mapTheme).putBoolean("mapTilt", p.mapTilt).putInt("homeLayout", p.homeLayout).putBoolean("navVoice", p.navVoice).putBoolean("mapDock", p.mapDock).putBoolean("iconBlue", p.iconBlue).putString("vehicle", p.vehicle).putInt("carPhoto", p.carPhoto).putInt("homeText", p.homeText).putInt("homeLine", p.homeLine).putInt("homeGear", p.homeGear).putString("googleKey", p.googleKey).putBoolean("mapTraffic", p.mapTraffic).putString("goongMapKey", p.goongMapKey).putString("goongApiKey", p.goongApiKey).putBoolean("goongRoute", p.goongRoute).putInt("glass", p.glass).putInt("frameShape", p.frameShape).putString("homeOffsets", p.homeOffsets)
        .putInt("carImg", p.carImg).putInt("carVer", p.carVer).putInt("gearMode", p.gearStyle).putString("homeTiles", p.homeTiles)
        .putInt("homeCount", p.homeCount).putString("hudHide", p.hudHide).putBoolean("hudSwitch", p.hudSwitch).putInt("tileBorder", p.tileBorder).putInt("obdStyle", p.obdStyle).putInt("obdCols", p.obdCols).putInt("homeThick", p.homeThick).putInt("homeStyle", p.homeStyle)
        .putString("homeStyles", p.homeStyles).putString("homeSizes", p.homeSizes).putInt("screenMode", p.screenMode)
        .putBoolean("tpmsOn", p.tpmsOn).putInt("tpmsUnit", p.tpmsUnit).putString("tpmsMap", p.tpmsMap)
        .putBoolean("tpmsAbs", p.tpmsAbs).putInt("tpmsTrim", p.tpmsTrim).putInt("tpmsLow", p.tpmsLow).putInt("tpmsHigh", p.tpmsHigh)
        .putString("dashSlots", p.dashSlots).apply()
}

// Bảng màu chọn cho chữ, viền và số cấp ở trang 1 (chỉ số 0 = theo giao diện)
val HOME_COLORS = listOf(
    Color(0xFFFFFFFF), Color(0xFF38B6FF), Color(0xFF00E5FF), Color(0xFF39FF88),
    Color(0xFFFFD34D), Color(0xFFFF7A1A), Color(0xFFFF4D5E), Color(0xFFB26BFF)
)

// Bộ giao diện (p.skin): 0 = kiểu đồng hồ xe Navara (nền đen, dải xanh dương, chọn thì cam, viền xanh lá cho ô đặc biệt),
// 1 = điện tử mặt đen chữ trắng, 2 = điện tử mặt trắng chữ đen (mono != 0),
// 5 = SU-35 Combat, 6 = Orange Racing, 7 = Cyber Mechanical, 8 = Clock Premium
// Bốn bộ này đổi toàn bộ bảng màu và kiểu khung cho mọi trang; trang 1 là màn hình HUD (xem Hud.kt).
class Theme(val p: UiPrefs, val bgImage: ImageBitmap?) {
    val kind = if (p.skin in 5..8) p.skin else 0
    // Bốn giao diện có Home riêng (DashHome.kt) và khung, màu riêng cho mọi trang
    val isHud = kind >= 5
    val glowLike = kind == 5 || kind == 6                   // khung có quầng sáng neon (SU-35, Orange)
    val robotLike = kind == 7                                // khung kim loại có đinh tán (Cyberpunk)
    val mono = if (kind == 1 || kind == 2) kind else 0
    val bg = when (kind) { 2 -> Color.White; 5 -> Color(0xFF070B12); 6 -> Color(0xFF090909); 7 -> Color(0xFF080D13); 8 -> Color(0xFF080D18); else -> Color.Black }
    val panel = when (kind) { 1 -> Color(0xFF121212); 2 -> Color(0xFFF0F0F0); 5 -> Color(0xFF0A131D); 6 -> Color(0xFF151515); 7 -> Color(0xFF0C141C); 8 -> Color(0xFF0E1524); else -> Color(0xFF06091A) }
    val panelHi = when (kind) { 1 -> Color(0xFF242424); 2 -> Color(0xFFDDDDDD); 5 -> Color(0xFF12303A); 6 -> Color(0xFF2A2A2A); 7 -> Color(0xFF1B2732); 8 -> Color(0xFF1C2942); else -> Color(0xFF1B2030) }
    val ink = when (kind) { 1 -> Color.White; 2 -> Color.Black; 5 -> Color(0xFFF1F7F8); 6 -> Color(0xFFFFFFFF); 7 -> Color(0xFFE9F1F5); 8 -> Color(0xFFF5F7FC); else -> Color(0xFFF4F6FA) }
    val muted = when (kind) { 1 -> Color(0xFF9A9A9A); 2 -> Color(0xFF555555); 5 -> Color(0xFF8CA9B0); 6 -> Color(0xFFA9A9A9); 7 -> Color(0xFF8396A3); 8 -> Color(0xFF929FB5); else -> Color(0xFFAAB3C5) }
    val accent = when (kind) { 1, 2 -> ink; 5 -> Color(0xFF35E6DC); 6 -> Color(0xFFFF941F); 7 -> Color(0xFF47DCEB); 8 -> Color(0xFF4D83FF); else -> Color(0xFFFF7A1A) }   // màu "đang chọn"
    val accent2 = when (kind) { 1, 2 -> ink; 5 -> Color(0xFFFFB547); 6 -> Color(0xFFFF3535); 7 -> Color(0xFFB38CFF); 8 -> Color(0xFF83B5FF); else -> Color(0xFF2B5CFF) }
    val blue = when (kind) { 1, 2 -> ink.copy(alpha = 0.5f); 5 -> Color(0xFF159FA9); 6 -> Color(0xFFC96712); 7 -> Color(0xFF287F91); 8 -> Color(0xFF3A66CC); else -> Color(0xFF2B5CFF) }
    val blueLight = when (kind) { 1, 2 -> ink.copy(alpha = 0.5f); 5 -> Color(0xFF35E6DC); 6 -> Color(0xFFFFC15C); 7 -> Color(0xFFA8B8C5); 8 -> Color(0xFF83B5FF); else -> Color(0xFF38B6FF) }
    val blueDeep = when (kind) { 1, 2 -> ink.copy(alpha = 0.35f); 5 -> Color(0xFF0D5C63); 6 -> Color(0xFF7A3E0A); 7 -> Color(0xFF35434F); 8 -> Color(0xFF24407F); else -> Color(0xFF1239D6) }
    val green = when (kind) { 1, 2 -> ink; 5 -> Color(0xFF39FF88); 6 -> Color(0xFFFFC15C); 7 -> Color(0xFF4ADE80); 8 -> Color(0xFF2DD36F); else -> Color(0xFF2DD36F) }   // viền ô đặc biệt
    val onAccent = if (accent.luminance() > 0.3f) Color(0xFF0A0A14) else Color.White
    val onAccent2 = if (accent2.luminance() > 0.45f) Color(0xFF0A0A14) else Color.White   // chữ trên nền màu phụ
    // Màu và kiểu khung dùng cho bộ có khung (mono = 0)
    val line = when (kind) { 5 -> Color(0xFF159FA9); 6 -> Color(0xFF3A3A3A); 7 -> Color(0xFF287F91); 8 -> Color(0xFF283750); else -> Color(0xFF2C4A8A) }                 // viền khung
    val fill = when (kind) { 5 -> listOf(Color(0xFF0E1B27), Color(0xFF0A131D)); 6 -> listOf(Color(0xFF1A1A1A), Color(0xFF121212)); 7 -> listOf(Color(0xFF121C26), Color(0xFF0C141C)); 8 -> listOf(Color(0xFF131C30), Color(0xFF0B1120)); else -> listOf(Color(0xFF0B1A3D), Color(0xFF050D24)) }
    val label = when (kind) { 5 -> Color(0xFF35E6DC); 6 -> Color(0xFFFFC15C); 7 -> Color(0xFF47DCEB); 8 -> Color(0xFF83B5FF); else -> Color(0xFF7F9AD0) }                 // nhãn nhỏ
    val glow = when (kind) { 5 -> Color(0xFF35E6DC); 6 -> Color(0xFFFF941F); 7 -> Color(0xFF47DCEB); 8 -> Color(0xFF4D83FF); else -> Color(0xFF3D8BFF) }                  // màu số cấp đang cài
    val homeBg = when (kind) {
        5 -> listOf(Color(0xFF04141A), Color(0xFF030A0E), Color(0xFF010305))
        6 -> listOf(Color(0xFF2A170C), Color(0xFF120A06), Color(0xFF050303))
        7 -> listOf(Color(0xFF1A222B), Color(0xFF0A0F14), Color(0xFF04070A))
        else -> listOf(Color(0xFF0E2C5C), Color(0xFF071634), Color(0xFF02050F))
    }
    val frameFill = when (kind) { 5 -> Color(0x66020E12); 6 -> Color(0x66100A06); 7 -> Color(0x73101419); 8 -> Color(0x730B1120); else -> Color(0x73050C20) }
    val frameLine = when (kind) { 5 -> Color(0xFF0A6C78); 6 -> Color(0xFF6A3315); 7 -> Color(0xFF3B4452); 8 -> Color(0xFF283750); else -> Color(0xFF1F3560) }
    val cutScale = if (kind == 7) 1.5f else 1f                // Cyberpunk vát góc to hơn
    val rowHi = when (kind) { 5 -> listOf(Color(0xFF0F3138), Color(0xFF0A1C24)); 6 -> listOf(Color(0xFF2E2012), Color(0xFF1C140C)); 7 -> listOf(Color(0xFF22313D), Color(0xFF141F29)); 8 -> listOf(Color(0xFF1C2942), Color(0xFF121B2E)); else -> listOf(Color(0xFF0A1B5C), Color(0xFF050E33)) }
    val rowLo = when (kind) { 5 -> Color(0xFF070D14); 6 -> Color(0xFF0E0E0E); 7 -> Color(0xFF0A1118); 8 -> Color(0xFF0A101D); else -> Color(0xFF030717) }
    // Khung trong suốt: nhân độ trong của màu nền khung theo p.glass để nhìn xuyên ra hình nền phía sau
    val pa = floatArrayOf(1f, 0.6f, 0.35f, 0.15f, 0f)[p.glass.coerceIn(0, 4)]
    val panelG = panel.copy(alpha = panel.alpha * pa)
    val fillG = fill.map { it.copy(alpha = it.alpha * pa) }
    val frameFillG = frameFill.copy(alpha = frameFill.alpha * pa)
    // Màu tuỳ chọn ở trang 1 (không chọn thì theo giao diện)
    private val hText: Color? = if (p.homeText in 1..HOME_COLORS.size) HOME_COLORS[p.homeText - 1] else null
    val hInk: Color = hText ?: ink
    val hMuted: Color = hText?.copy(alpha = 0.7f) ?: muted
    val hLabel: Color = hText?.copy(alpha = 0.8f) ?: label
    val hIcon: Color = hText ?: blueLight
    val homeLineC: Color? = if (p.homeLine in 1..HOME_COLORS.size) HOME_COLORS[p.homeLine - 1] else null
    val hGear: Color = if (p.homeGear in 1..HOME_COLORS.size) HOME_COLORS[p.homeGear - 1] else glow
    val pageBg = when (kind) { 5 -> listOf(Color(0xFF0C1822), Color(0xFF070B12)); 6 -> listOf(Color(0xFF17100A), Color(0xFF090909)); 7 -> listOf(Color(0xFF101A23), Color(0xFF080D13)); 8 -> listOf(Color(0xFF121C33), Color(0xFF080D18)); else -> listOf(Color(0xFF06103A), Color(0xFF01030C)) }
    val scale = floatArrayOf(0.95f, 1.1f, 1.25f, 1.4f)[p.textSize.coerceIn(0, 3)]
    val iconDp = intArrayOf(52, 60, 72, 84)[p.iconSize.coerceIn(0, 3)]
}

// Font chữ gọn kiểu đồng hồ xe: dùng họ chữ condensed có sẵn của Android (Roboto Condensed)
val ClusterFont = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Normal),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.SemiBold),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
)

val LocalTheme = compositionLocalOf { Theme(UiPrefs(), null) }

fun loadBg(ctx: Context): ImageBitmap? = try {
    val f = File(ctx.filesDir, "bg.jpg")
    if (!f.exists()) null else {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var s = 1
        while (o.outWidth / s > 1600) s *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })?.asImageBitmap()
    }
} catch (e: Exception) { null }
