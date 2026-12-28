package vn.navara.launcher

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Gọi Goong qua HTTPS. Không ghi URL ra log vì có chứa khoá API.
// Riêng bản debug: tệp files/goong-test-url.txt cho phép trỏ sang máy chủ giả để thử trên emulator mà không tốn lượt thật.
fun goongHttp(app: Context) = GoongClient { lat, lon, bearing, key ->
    val test = if (BuildConfig.DEBUG) File(app.filesDir, "goong-test-url.txt").takeIf { it.isFile }?.readText()?.trim() else null
    val url = (test ?: GOONG_SPEED_URL) + "?lat=" + lat + "&lon=" + lon + "&bearing=" + bearing + "&api_key=" + URLEncoder.encode(key, "UTF-8")
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 5000
        c.readTimeout = 5000
        c.setRequestProperty("User-Agent", APP_UA)
        val code = c.responseCode
        HttpReply(code, if (code == 200) c.inputStream.bufferedReader().use { it.readText() } else "")
    } finally {
        c.disconnect()
    }
}
