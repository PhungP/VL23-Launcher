package vn.navara.launcher

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Nhật ký sự cố lưu trên máy: lỗi làm app thoát và lý do Android đóng app ở các lần trước (đơ, thiếu bộ nhớ...).
// Dùng để tìm nguyên nhân khi xe bị đơ; không gửi đi đâu.
object CrashLog {
    private const val FILE = "crash.log"
    private const val MAX = 12000
    @Volatile private var installed = false

    private fun time(ms: Long) = SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date(ms))

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { th, e ->
            runCatching {
                val f = File(app.filesDir, FILE)
                val old = if (f.exists()) f.readText() else ""
                f.writeText((time(System.currentTimeMillis()) + " [" + th.name + "] " + e.stackTraceToString().take(2000) + "\n" + old).take(MAX))
            }
            prev?.uncaughtException(th, e)
        }
    }

    // Lý do các lần app bị đóng gần đây do Android ghi lại (Android 11 trở lên)
    fun exits(ctx: Context): List<String> {
        if (Build.VERSION.SDK_INT < 30) return emptyList()
        return runCatching {
            val am = ctx.getSystemService(ActivityManager::class.java)
            am.getHistoricalProcessExitReasons(ctx.packageName, 0, 10).mapNotNull { i ->
                val why = when (i.reason) {
                    ApplicationExitInfo.REASON_ANR -> "App không phản hồi (đơ)"
                    ApplicationExitInfo.REASON_CRASH -> "Lỗi trong app"
                    ApplicationExitInfo.REASON_CRASH_NATIVE -> "Lỗi thư viện gốc (bản đồ, đồ hoạ)"
                    ApplicationExitInfo.REASON_LOW_MEMORY -> "Máy thiếu bộ nhớ"
                    ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Dùng quá nhiều tài nguyên"
                    ApplicationExitInfo.REASON_SIGNALED -> "Hệ thống buộc dừng"
                    else -> return@mapNotNull null
                }
                time(i.timestamp) + "  " + why + (i.description?.let { ": " + it.take(160) } ?: "")
            }
        }.getOrDefault(emptyList())
    }

    fun read(ctx: Context): String = runCatching { File(ctx.filesDir, FILE).readText() }.getOrDefault("")
    fun clear(ctx: Context) { runCatching { File(ctx.filesDir, FILE).delete() } }
}
