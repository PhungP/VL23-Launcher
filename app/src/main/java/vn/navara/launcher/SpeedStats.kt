package vn.navara.launcher

// Độ phủ dữ liệu trong kho offline. Có maxspeed KHÔNG có nghĩa là đúng với biển ngoài đường.

data class Tally(var total: Int = 0, var withLimit: Int = 0, var directional: Int = 0) {
    val percent: Int get() = if (total == 0) 0 else Math.round(withLimit * 100f / total)
}

data class Coverage(val all: Tally, val byType: Map<String, Tally>, val byCell: Map<Cell, Tally>)

// Đường nằm trên nhiều ô chỉ được đếm một lần trong tổng và theo loại; theo ô thì ô nào chứa cũng đếm
fun coverage(cells: List<Cell>, read: (Cell) -> List<RoadSegment>?): Coverage {
    val all = Tally()
    val types = HashMap<String, Tally>()
    val byCell = LinkedHashMap<Cell, Tally>()
    val seen = HashSet<Long>()
    fun add(t: Tally, limit: Boolean, dir: Boolean) { t.total++; if (limit) t.withLimit++; if (dir) t.directional++ }
    for (c in cells) {
        val roads = read(c) ?: continue
        val cellTally = byCell.getOrPut(c) { Tally() }
        for (r in roads) {
            val dir = parseMaxspeed(r.tags["maxspeed:forward"]) != null || parseMaxspeed(r.tags["maxspeed:backward"]) != null
            val limit = dir || parseMaxspeed(r.tags["maxspeed"]) != null
            add(cellTally, limit, dir)
            if (!seen.add(r.id)) continue
            add(all, limit, dir)
            add(types.getOrPut(r.roadType.removeSuffix("_link")) { Tally() }, limit, dir)
        }
    }
    return Coverage(all, types, byCell)
}

fun coverageText(c: Coverage): String {
    if (c.all.total == 0) return "Chưa có dữ liệu để thống kê"
    fun line(name: String, t: Tally) = "$name: ${t.withLimit}/${t.total} (${t.percent}%)"
    val types = c.byType.entries.sortedByDescending { it.value.total }.joinToString("; ") { line(it.key, it.value) }
    val cells = c.byCell.entries.joinToString("; ") {
        line(String.format(java.util.Locale.US, "%.2f,%.2f", it.key.south, it.key.west), it.value)
    }
    return line("Có maxspeed", c.all) + ", theo chiều: ${c.all.directional}.\nTheo loại đường: $types.\nTheo ô: $cells."
}
