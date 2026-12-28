package vn.navara.launcher

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.util.Locale

// Nhật ký ghép đường và so sánh nguồn, chỉ ghi khi bật "Hiện thông tin ghép đường". Chứa toạ độ đã đi:
// chỉ nằm trong máy, người dùng tự xuất. Ghi một dòng khi đường / kết quả đổi, quay vòng ở 2 MB.
class SpeedLog(private val file: File) {
    private var lastKey = ""
    private var lastRow = ""

    @Synchronized
    fun add(f: GpsFix, raw: LimitInfo, shown: LimitInfo, sources: Map<String, Int>) {
        val row = String.format(Locale.US, "%.6f,%.6f,%.0f,%.0f,%s,%d,%s,%d,%s,%s,%s,%s,%s",
            f.lat, f.lon, f.accuracy, f.speed * 3.6f, f.bearing?.toInt()?.toString() ?: "", raw.roadId,
            raw.roadName.replace(',', ' '), raw.direction, sources["OpenStreetMap"]?.toString() ?: "",
            sources[GOONG_SOURCE]?.toString() ?: "", shown.limit?.toString() ?: "", shown.confidence, raw.reason.replace(',', ';'))
        lastRow = row
        val key = "${raw.roadId}|${raw.direction}|${shown.limit}|${shown.confidence}|${sources.values}"
        if (key == lastKey) return
        lastKey = key
        write("", row)
    }

    // Người ngồi cạnh đánh dấu chỗ ghép sai
    @Synchronized
    fun mark(): Boolean {
        if (lastRow.isEmpty()) return false
        write("ĐÁNH DẤU", lastRow)
        return true
    }

    private fun write(mark: String, row: String) {
        runCatching {
            if (file.length() > 2 * 1024 * 1024) file.renameTo(File(file.path + ".1"))
            if (!file.exists()) file.writeText("time,mark,lat,lon,accuracy_m,speed_kmh,bearing,road_id,road,direction,osm,goong,shown,confidence,reason\n")
            val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(java.util.Date())
            file.appendText("$time,$mark,$row\n")
        }
    }

    // Android 10 trở lên: chép vào thư mục Tải xuống; thấp hơn: thư mục riêng của ứng dụng trên bộ nhớ ngoài
    @Synchronized
    fun export(ctx: Context): String {
        if (!file.isFile) return "Chưa có nhật ký (bật \"Hiện thông tin ghép đường\" rồi đi thử)"
        val name = "vl23-speedlog-" + java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(java.util.Date()) + ".csv"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, "text/csv") }
                val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw java.io.IOException()
                ctx.contentResolver.openOutputStream(uri)!!.use { o -> file.inputStream().use { it.copyTo(o) } }
                "Đã lưu vào Tải xuống: $name"
            } else {
                val out = File(ctx.getExternalFilesDir(null), name)
                file.copyTo(out, overwrite = true)
                "Đã lưu: " + out.path
            }
        } catch (e: Exception) {
            "Không xuất được nhật ký"
        }
    }
}
