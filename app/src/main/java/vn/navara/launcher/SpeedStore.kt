package vn.navara.launcher

import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.cos
import kotlin.math.floor

// Kho đường offline: chia Việt Nam thành ô 0.05 độ (~5,5 km), mỗi ô một tệp nén.
// Ghi ra tệp tạm rồi đổi tên nên cập nhật lỗi không làm hỏng dữ liệu cũ. Chỉ giữ vài ô trong RAM.

data class Cell(val y: Int, val x: Int) {
    val south get() = y * SIZE
    val west get() = x * SIZE
    val fileName get() = "c_${y}_$x.bin"

    companion object {
        const val SIZE = 0.05
        fun of(lat: Double, lon: Double) = Cell(floor(lat / SIZE).toInt(), floor(lon / SIZE).toInt())

        // Các ô nằm trong bán kính margin mét quanh điểm (1 đến 4 ô khi margin nhỏ)
        fun around(lat: Double, lon: Double, marginM: Double): List<Cell> {
            val dy = marginM / 110574.0
            val dx = marginM / (111320.0 * cos(Math.toRadians(lat)))
            val a = of(lat - dy, lon - dx)
            val b = of(lat + dy, lon + dx)
            return (a.y..b.y).flatMap { y -> (a.x..b.x).map { x -> Cell(y, x) } }
        }
    }
}

private const val DRIVABLE = "^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|service|road|" +
    "motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$"

// Lấy MỌI đường xe chạy được (kể cả đường chưa có maxspeed) để không gán nhầm giới hạn của đường bên cạnh
fun cellQuery(c: Cell): String {
    val box = String.format(java.util.Locale.US, "%.4f,%.4f,%.4f,%.4f", c.south, c.west, c.south + Cell.SIZE, c.west + Cell.SIZE)
    return "[out:json][timeout:60][maxsize:67108864];way[\"highway\"~\"$DRIVABLE\"]($box);out tags geom;"
}

// Trả null khi phản hồi không hoàn chỉnh (Overpass báo lỗi qua "remark") để không ghi đè dữ liệu tốt
fun parseOverpassWays(json: String, fetchedAt: Long): List<RoadSegment>? {
    val j = JSONObject(json)
    if (j.has("remark")) return null
    val els = j.optJSONArray("elements") ?: return null
    val out = ArrayList<RoadSegment>(els.length())
    for (i in 0 until els.length()) {
        val e = els.getJSONObject(i)
        if (e.optString("type") != "way") continue
        val g = e.optJSONArray("geometry") ?: continue
        val tg = e.optJSONObject("tags") ?: continue
        if (g.length() < 2) continue
        val lat = DoubleArray(g.length())
        val lon = DoubleArray(g.length())
        for (k in 0 until g.length()) {
            val p = g.getJSONObject(k)
            lat[k] = p.getDouble("lat")
            lon[k] = p.getDouble("lon")
        }
        val tags = HashMap<String, String>()
        for (key in RoadSegment.KEEP) if (tg.has(key)) tags[key] = tg.getString(key)
        out.add(RoadSegment(e.getLong("id"), lat, lon, tags, fetchedAt))
    }
    return out
}

class RoadStore(private val dir: File, private val memCells: Int = 4, private val maxBytes: Long = 250L * 1024 * 1024) {
    private val mem = object : LinkedHashMap<Cell, RoadIndex>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Cell, RoadIndex>?) = size > memCells
    }

    private fun file(c: Cell) = File(dir, c.fileName)

    fun has(c: Cell) = file(c).isFile

    // 0 khi chưa có
    fun fetchedAt(c: Cell): Long = file(c).takeIf { it.isFile }?.lastModified() ?: 0L

    fun cellCount(): Int = dir.listFiles { f -> f.name.endsWith(".bin") }?.size ?: 0
    fun cells(): List<Cell> = dir.listFiles()?.mapNotNull { f ->
        Regex("c_(-?\\d+)_(-?\\d+)\\.bin").matchEntire(f.name)?.destructured?.let { (y, x) -> Cell(y.toInt(), x.toInt()) }
    } ?: emptyList()

    fun sizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L

    @Synchronized
    fun save(c: Cell, roads: List<RoadSegment>, fetchedAt: Long) {
        dir.mkdirs()
        val tmp = File(dir, c.fileName + ".tmp")
        DataOutputStream(GZIPOutputStream(tmp.outputStream()).buffered()).use { o ->
            o.writeInt(VERSION)
            o.writeLong(fetchedAt)
            o.writeInt(roads.size)
            for (r in roads) {
                o.writeLong(r.id)
                o.writeByte(r.tags.size)
                for ((k, v) in r.tags) { o.writeUTF(k); o.writeUTF(v.take(200)) }
                o.writeInt(r.lat.size)
                for (i in r.lat.indices) { o.writeInt(Math.round(r.lat[i] * 1e7).toInt()); o.writeInt(Math.round(r.lon[i] * 1e7).toInt()) }
            }
        }
        if (!tmp.renameTo(file(c))) { tmp.delete(); throw java.io.IOException("không ghi được " + c.fileName) }
        file(c).setLastModified(fetchedAt)
        mem.remove(c)
        trim()
    }

    // Quá dung lượng thì xoá ô cũ nhất
    private fun trim() {
        val files = dir.listFiles { f -> f.name.endsWith(".bin") }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= maxBytes) break
            total -= f.length()
            f.delete()
        }
    }

    fun read(c: Cell): List<RoadSegment>? {
        val f = file(c)
        if (!f.isFile) return null
        return try {
            DataInputStream(GZIPInputStream(f.inputStream()).buffered()).use { i ->
                if (i.readInt() != VERSION) return null
                val at = i.readLong()
                List(i.readInt()) {
                    val id = i.readLong()
                    val tags = HashMap<String, String>()
                    repeat(i.readByte().toInt()) { tags[i.readUTF()] = i.readUTF() }
                    val n = i.readInt()
                    val lat = DoubleArray(n)
                    val lon = DoubleArray(n)
                    for (k in 0 until n) { lat[k] = i.readInt() / 1e7; lon[k] = i.readInt() / 1e7 }
                    RoadSegment(id, lat, lon, tags, at)
                }
            }
        } catch (e: Exception) {
            f.delete()      // tệp hỏng: bỏ để tải lại
            null
        }
    }

    @Synchronized
    private fun index(c: Cell): RoadIndex? = mem[c] ?: read(c)?.let { RoadIndex(it) }?.also { mem[c] = it }

    // Đường quanh vị trí, gộp các ô lân cận và bỏ trùng. null = ô chứa vị trí chưa có dữ liệu.
    fun roadsNear(lat: Double, lon: Double): Collection<RoadSegment>? {
        if (!has(Cell.of(lat, lon))) return null
        val out = LinkedHashMap<Long, RoadSegment>()
        for (c in Cell.around(lat, lon, 200.0)) index(c)?.near(lat, lon)?.forEach { out[it.id] = it }
        return out.values
    }

    private companion object { const val VERSION = 1 }
}

// Thứ tự ô cần tải: ô hiện tại, ô phía trước theo hướng đi, rồi các ô xung quanh. Chỉ tải ô thiếu hoặc quá hạn.
fun cellsToFetch(store: RoadStore, lat: Double, lon: Double, bearing: Double?, nowMs: Long, maxAgeMs: Long = 30L * 86_400_000L): List<Cell> {
    val here = Cell.of(lat, lon)
    val want = LinkedHashSet<Cell>()
    want.add(here)
    if (bearing != null) for (km in listOf(3.0, 6.0)) {
        val d = km * 1000.0
        want.add(Cell.of(lat + d * cos(Math.toRadians(bearing)) / 110574.0,
            lon + d * kotlin.math.sin(Math.toRadians(bearing)) / (111320.0 * cos(Math.toRadians(lat)))))
    }
    for (dy in -1..1) for (dx in -1..1) want.add(Cell(here.y + dy, here.x + dx))
    return want.filter { nowMs - store.fetchedAt(it) > maxAgeMs }
}
