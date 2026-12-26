package vn.navara.launcher

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.Executors

// Nối TripComputer với ứng dụng: nhận tốc độ từ VehicleMonitor (không mở kết nối OBD riêng), lưu tệp trips.json.
data class TripUiState(val current: TripRecord? = null, val history: List<TripRecord> = emptyList(), val speedKmh: Double? = null, val speedSource: String = "")

object Trips {
    private val computer = TripComputer()
    private val _state = MutableStateFlow(TripUiState())
    val state: StateFlow<TripUiState> = _state
    private var file: File? = null
    private var lastSaveMono = 0L
    private val io = Executors.newSingleThreadExecutor()   // ghi tệp ngoài luồng giao diện, lần lượt

    fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.filesDir, "trips.json")
        file = f
        if (!f.exists()) return
        try {
            computer.restore(f.readText(), System.currentTimeMillis())
        } catch (e: Exception) {
            Log.w("Trip", "tệp hành trình hỏng: " + e.message)
            runCatching { f.renameTo(File(f.parentFile, "trips.bad.json")) }
        }
        publish()
    }

    fun tick(monoMs: Long, wallMs: Long, speed: Reading) {
        computer.tick(monoMs, speed)
        publish()
        if (computer.current != null && monoMs - lastSaveMono >= 5_000L) { lastSaveMono = monoMs; save(wallMs) }
    }

    fun start() = change { computer.start(it) }
    fun end() = change { computer.end(it) }
    fun reset() = change { computer.reset(it) }
    fun clearHistory() = change { computer.clearHistory() }

    private fun change(f: (Long) -> Unit) {
        val now = System.currentTimeMillis()
        f(now)
        publish()
        save(now)
    }

    private fun publish() { _state.value = TripUiState(computer.current, computer.history, computer.speedKmh, computer.speedSource) }

    private fun save(wallMs: Long) {
        val f = file ?: return
        val text = computer.toJson(wallMs)
        io.execute {
            try {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(f)) Log.w("Trip", "không đổi tên được tệp tạm")
            } catch (e: Exception) { Log.w("Trip", "không lưu được: " + e.message) }
        }
    }
}
