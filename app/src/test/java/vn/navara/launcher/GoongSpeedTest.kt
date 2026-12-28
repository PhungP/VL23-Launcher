package vn.navara.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.cos

// Goong được thay bằng client giả: không gửi request thật. Đây KHÔNG phải bằng chứng API thật hoạt động.
class GoongSpeedTest {
    @get:Rule val tmp = TemporaryFolder()

    private val lat0 = 21.0200
    private val lon0 = 105.8200
    private val now = 1_800_000_000_000L
    private val day = "2027-01-15"
    private fun lat(n: Double) = lat0 + n / 110574.0
    private fun lon(e: Double) = lon0 + e / (111320.0 * cos(Math.toRadians(lat0)))

    private fun road(id: Long, vararg pts: Pair<Int, Int>, tags: Map<String, String> = emptyMap(), at: Long = now) = RoadSegment(
        id, DoubleArray(pts.size) { lat(pts[it].second.toDouble()) }, DoubleArray(pts.size) { lon(pts[it].first.toDouble()) },
        mapOf("highway" to "primary") + tags, at
    )
    private fun limit(v: Int) = mapOf("maxspeed" to v.toString())
    private fun fix(e: Double, n: Double, t: Long = 1000, brg: Float? = 90f, acc: Float = 6f) = GpsFix(lat(n), lon(e), acc, 12f, brg, t)

    private val main = road(1, 0 to 0, 2000 to 0)

    private class MemUsage : UsageStore {
        val map = HashMap<String, Int>()
        override fun read(name: String) = map[name] ?: 0
        override fun write(name: String, value: Int) { map[name] = value }
    }

    private fun body(speed: Any?, e: Double = 50.0, n: Double = 0.0, brg: Double = 90.0) =
        "{\"name\":\"X\",\"bearing\":$brg,\"latitude\":${lat(n)},\"longitude\":${lon(e)}," +
            (if (speed == null) "" else "\"max_speed\":$speed,") + "\"distance\":3.0}"

    private class Fake(var reply: () -> HttpReply) : GoongClient {
        var calls = 0
        override fun get(lat: Double, lon: Double, bearing: Int, key: String): HttpReply { calls++; return reply() }
    }

    private val on = GoongConfig(enabled = true, key = "k")
    private fun provider(client: GoongClient, config: GoongConfig = on, usage: UsageStore = MemUsage()) =
        GoongSpeedLimitProvider(client, UsageMeter(usage), config)

    private fun GoongSpeedLimitProvider.ask(t: Long = now, road: RoadSegment = main, e: Double = 50.0, force: Boolean = false) =
        fetch(road, 1, lat(0.0), lon(e), 90.0, t, day, force)

    private fun eval(roads: List<RoadSegment>, g: GoongSpeedLimitProvider, f: GpsFix = fix(50.0, 0.0), at: Long = now) =
        evaluate(RoadMatcher().match(f, roads), f, listOf(OsmSpeedLimitProvider(), g), at, 720)

    // ----- Đọc phản hồi -----
    @Test fun parsesDocumentedSample() {
        val a = parseGoong("""{"name":"Cầu Giấy","bearing":304.41342,"latitude":21.030470130002836,"longitude":105.8011716979998,"id_sy":17453,"max_speed":60,"distance":14.48}""")!!
        assertEquals(60, a.maxSpeed)
        assertEquals("Cầu Giấy", a.name)
    }

    @Test fun rejectsGarbageAndOutOfRange() {
        assertNull(parseGoong("<html>"))
        assertNull(parseGoong("{\"error\":\"x\"}"))
        assertNull(parseGoong(body(0))!!.maxSpeed)
        assertNull(parseGoong(body(999))!!.maxSpeed)
    }

    // ----- Kết hợp với OSM -----
    @Test fun goongAloneIsMediumNeverHigh() {
        val g = provider(Fake { HttpReply(200, body(60)) })
        assertEquals(GoongOutcome.OK, g.ask())
        val r = eval(listOf(main), g)
        assertEquals(60, r.limit)
        assertEquals("Goong", r.source)
        assertEquals(Confidence.MEDIUM, r.confidence)
    }

    @Test fun agreementKeepsHigh() {
        val osmRoad = road(1, 0 to 0, 2000 to 0, tags = limit(60))
        val g = provider(Fake { HttpReply(200, body(60)) })
        g.ask(road = osmRoad)
        assertEquals(Confidence.HIGH, eval(listOf(osmRoad), g).confidence)
    }

    @Test fun conflictIsRecordedAndNotAlerted() {
        val osmRoad = road(1, 0 to 0, 2000 to 0, tags = limit(50))
        for ((prefer, shown) in listOf(true to 80, false to 50)) {
            val g = provider(Fake { HttpReply(200, body(80)) }, on.copy(preferGoong = prefer))
            g.ask(road = osmRoad)
            val r = eval(listOf(osmRoad), g)
            assertEquals(shown, r.limit)
            assertEquals(Confidence.LOW, r.confidence)
            assertNull(r.alertLimit)
            assertNotNull(r.conflict)
        }
    }

    @Test fun answerForAnotherRoadIsRejected() {
        val g = provider(Fake { HttpReply(200, body(90, n = 60.0)) })      // điểm trả về cách đường 60 m
        assertEquals(GoongOutcome.REJECTED, g.ask())
        assertNull(eval(listOf(main), g).limit)
    }

    @Test fun oppositeBearingAndMissingValueAreRejected() {
        assertEquals(GoongOutcome.REJECTED, provider(Fake { HttpReply(200, body(60, brg = 270.0)) }).ask())
        assertEquals(GoongOutcome.REJECTED, provider(Fake { HttpReply(200, body(null)) }).ask())
    }

    // ----- Lỗi, cache, ngân sách -----
    @Test fun timeoutRetriesOnceThenGivesUp() {
        val c = Fake { throw java.net.SocketTimeoutException() }
        val g = provider(c)
        assertEquals(GoongOutcome.ERROR, g.ask(now))
        assertFalse(g.wants(main, 1, lat(0.0), lon(50.0), now + 10_000))   // còn trong thời gian chờ
        assertEquals(GoongOutcome.ERROR, g.ask(now + 31_000))
        assertEquals(GoongOutcome.SKIPPED, g.ask(now + 120_000))
        assertEquals(2, c.calls)
    }

    @Test fun httpErrors() {
        val c = Fake { HttpReply(500, "") }
        assertEquals(GoongOutcome.ERROR, provider(c).ask())
        val auth = provider(Fake { HttpReply(403, "") })
        assertEquals(GoongOutcome.AUTH, auth.ask())
        assertFalse(auth.wants(main, 1, lat(0.0), lon(50.0), now + 99_000))   // khoá sai: không gọi nữa
        auth.config = on.copy(key = "khac")
        assertTrue(auth.wants(main, 1, lat(0.0), lon(50.0), now + 99_000))
        val rate = provider(Fake { HttpReply(429, "") })
        assertEquals(GoongOutcome.RATE_LIMITED, rate.ask())
        assertFalse(rate.wants(main, 1, lat(0.0), lon(50.0), now + 60_000))
    }

    @Test fun sameRoadIsNotAskedAgainUntilFarOrExpired() {
        val c = Fake { HttpReply(200, body(60)) }
        val g = provider(c)
        g.ask(now)
        repeat(100) { g.ask(now + 5000L + it * 1000) }
        assertEquals(1, c.calls)
        assertTrue(g.wants(main, -1, lat(0.0), lon(50.0), now + 200_000))     // chiều ngược: khoá cache riêng
        assertTrue(g.wants(main, 1, lat(0.0), lon(700.0), now + 200_000))     // đi xa hơn 500 m
        assertTrue(g.wants(main, 1, lat(0.0), lon(50.0), now + 25 * 3_600_000L))
        assertNull(g.claim(main, 1, now + 25 * 3_600_000L, 0))                // hết hạn thì không dùng
    }

    @Test fun budgetStopsCallsAndSurvivesRestart() {
        val usage = MemUsage()
        val cfg = on.copy(dailyBudget = 2)
        val c = Fake { HttpReply(200, body(60)) }
        val g = provider(c, cfg, usage)
        g.ask(now)
        g.ask(now + 10_000, road(2, 0 to 0, 2000 to 0))
        assertEquals(GoongOutcome.BUDGET, g.ask(now + 20_000, road(3, 0 to 0, 2000 to 0)))
        val restarted = provider(c, cfg, usage)           // khởi động lại: cache mất, bộ đếm còn
        assertEquals(GoongOutcome.BUDGET, restarted.ask(now + 30_000))
        assertEquals(2, c.calls)
        assertEquals(2, UsageMeter(usage).total())
        assertTrue(UsageMeter(usage).nearLimit(day, cfg))
        assertTrue(UsageMeter(usage).allowed("2027-01-16", cfg))
        assertFalse(UsageMeter(usage).allowed("2027-01-16", cfg.copy(monthlyBudget = 2)))
    }

    @Test fun disabledOrNoKeyNeverCalls() {
        val c = Fake { HttpReply(200, body(60)) }
        assertEquals(GoongOutcome.SKIPPED, provider(c, GoongConfig(enabled = false, key = "k")).ask(force = true))
        assertEquals(GoongOutcome.SKIPPED, provider(c, GoongConfig(enabled = true, key = "")).ask(force = true))
        assertEquals(0, c.calls)
    }

    @Test fun turningOffStopsUsingCachedValue() {
        val g = provider(Fake { HttpReply(200, body(60)) })
        g.ask()
        g.config = on.copy(enabled = false)
        assertNull(g.claim(main, 1, now, 0))
    }

    // ----- Âm báo -----
    @Test fun alertThresholdRepeatAndRelease() {
        val a = OverspeedAlert()
        assertFalse(a.update(63, 60, true, 0))
        assertTrue(a.update(64, 60, true, 1000))
        assertFalse(a.update(65, 60, true, 2000))     // chưa đủ 8 s
        assertFalse(a.update(62, 60, true, 3000))     // vẫn còn trên giới hạn
        assertTrue(a.over)
        assertFalse(a.update(64, 60, true, 4000))     // dao động quanh ngưỡng không kêu lại ngay
        assertTrue(a.update(64, 60, true, 9000))
        assertFalse(a.update(60, 60, true, 10_000))
        assertFalse(a.over)
    }

    @Test fun silentWithoutReliableLimitOrSound() {
        val a = OverspeedAlert()
        assertFalse(a.update(120, null, true, 0))
        assertFalse(a.update(120, LimitInfo(limit = 60, confidence = Confidence.LOW).alertLimit, true, 1000))
        assertFalse(a.update(120, 60, false, 2000))
    }

    // ----- Ghép đường bổ sung -----
    private fun drive(roads: List<RoadSegment>, fixes: List<GpsFix>): LimitInfo {
        val m = RoadMatcher()
        val s = LimitStabilizer()
        var out = LimitInfo()
        for (f in fixes) out = s.push(evaluate(m.match(f, roads), f, listOf(OsmSpeedLimitProvider()), now, 720))
        return out
    }

    @Test fun stackedElevatedRoadIsNotGuessed() {
        val roads = listOf(
            road(1, 0 to 0, 500 to 0, tags = limit(60)),
            road(2, 0 to 2, 500 to 2, tags = limit(80) + ("layer" to "1") + ("bridge" to "yes")),
        )
        assertNull(drive(roads, (0..8).map { fix(it * 12.0, 1.0, 1000L * (it + 1)) }).alertLimit)
    }

    @Test fun uTurnSwitchesDirection() {
        val r = road(1, 0 to 0, 500 to 0, tags = mapOf("maxspeed:forward" to "60", "maxspeed:backward" to "40"))
        val go = (0..5).map { fix(it * 12.0, 0.0, 1000L * (it + 1)) }
        val back = (0..5).map { fix(60.0 - it * 12.0, 0.0, 1000L * (it + 7), brg = 270f) }
        val out = drive(listOf(r), go + back)
        assertEquals(40, out.limit)
        assertEquals(-1, out.direction)
    }

    @Test fun flappingResultsDoNotKeepOldValue() {
        val s = LimitStabilizer()
        val good = LimitInfo(60, Confidence.HIGH)
        repeat(4) { s.push(good) }
        var out = good
        repeat(6) { out = s.push(if (it % 2 == 0) LimitInfo() else LimitInfo(40, Confidence.LOW)) }
        assertNull(out.alertLimit)
    }

    // ----- Kho offline và thống kê -----
    @Test fun coverageCountsByTypeDirectionAndSurvivesCorruptFile() {
        val dir = tmp.newFolder("roads")
        val store = RoadStore(dir)
        val c = Cell.of(lat0, lon0)
        store.save(c, listOf(
            road(1, 0 to 0, 100 to 0, tags = limit(50)),
            road(2, 0 to 9, 100 to 9, tags = mapOf("maxspeed:forward" to "40")),
            road(3, 0 to 18, 100 to 18, tags = mapOf("highway" to "residential")),
        ), now)
        File(dir, "c_1_1.bin").writeText("hong")
        assertEquals(2, store.cells().size)
        val cov = coverage(store.cells()) { store.read(it) }
        assertEquals(3, cov.all.total)
        assertEquals(2, cov.all.withLimit)
        assertEquals(1, cov.all.directional)
        assertEquals(0, cov.byType["residential"]!!.withLimit)
        assertEquals(listOf(c), store.cells())            // tệp hỏng đã bị xoá để tải lại
        assertTrue(coverageText(cov).contains("2/3"))
    }
}
