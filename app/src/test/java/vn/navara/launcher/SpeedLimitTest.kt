package vn.navara.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.cos

// Tình huống mô phỏng đường Việt Nam. Toạ độ tính bằng mét (đông, bắc) quanh một điểm ở Hà Nội.
class SpeedLimitTest {
    @get:Rule val tmp = TemporaryFolder()

    private val lat0 = 21.0200
    private val lon0 = 105.8200
    private val now = 1_800_000_000_000L
    private fun lat(n: Double) = lat0 + n / 110574.0
    private fun lon(e: Double) = lon0 + e / (111320.0 * cos(Math.toRadians(lat0)))

    private fun road(id: Long, vararg pts: Pair<Int, Int>, at: Long = now, tags: Map<String, String> = emptyMap()) = RoadSegment(
        id, DoubleArray(pts.size) { lat(pts[it].second.toDouble()) }, DoubleArray(pts.size) { lon(pts[it].first.toDouble()) },
        mapOf("highway" to "primary") + tags, at
    )
    private fun limit(v: Int) = mapOf("maxspeed" to v.toString())

    private fun fix(e: Double, n: Double, brg: Float?, t: Long, acc: Float = 6f, spd: Float = 12f) =
        GpsFix(lat(n), lon(e), acc, spd, brg, t)

    private val osm = listOf<SpeedLimitProvider>(OsmSpeedLimitProvider(), GofaSpeedLimitProvider())

    // Chạy một chuỗi vị trí qua toàn bộ chuỗi ghép đường + đánh giá + chống nhấp nháy
    private fun drive(roads: List<RoadSegment>, fixes: List<GpsFix>, providers: List<SpeedLimitProvider> = osm): LimitInfo {
        val m = RoadMatcher()
        val s = LimitStabilizer()
        var out = LimitInfo()
        for (f in fixes) out = s.push(evaluate(m.match(f, roads), f, providers, now, 12 * 60))
        return out
    }
    // Đi thẳng về phía đông dọc n mét
    private fun east(n: Double, acc: Float = 6f, from: Int = 0, count: Int = 6) =
        (0 until count).map { fix(from + it * 12.0, n, 90f, 1000L * (it + 1), acc) }

    @Test fun matchesRoadUnderVehicle() {
        val r = drive(listOf(road(1, 0 to 0, 500 to 0, tags = limit(60))), east(1.0))
        assertEquals(60, r.limit)
        assertEquals(Confidence.HIGH, r.confidence)
        assertEquals(60, r.alertLimit)
        assertEquals(Verification.MAP_DATA, r.verification)
        assertEquals(1L, r.roadId)
    }

    @Test fun parallelRoadWithHigherLimitIsNotChosen() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, tags = limit(50)), road(2, 0 to 20, 500 to 20, tags = limit(90)))
        val r = drive(roads, east(1.0))
        assertEquals(50, r.limit)
        assertEquals(1L, r.roadId)
    }

    @Test fun parallelRoadsTooCloseForGpsAreNotAlerted() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, tags = limit(50)), road(2, 0 to 10, 500 to 10, tags = limit(90)))
        val r = drive(roads, east(5.0, acc = 10f))
        assertNull(r.alertLimit)
    }

    @Test fun roadWithoutMaxspeedDoesNotBorrowNeighbourValue() {
        val roads = listOf(road(1, 0 to 0, 500 to 0), road(2, 0 to 16, 500 to 16, tags = limit(80)))
        val r = drive(roads, east(0.0))
        assertNull(r.limit)
        assertEquals(Confidence.UNKNOWN, r.confidence)
    }

    @Test fun crossingRoadIsIgnoredByHeading() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, tags = limit(40)), road(2, 36 to -200, 36 to 200, tags = limit(80)))
        val r = drive(roads, east(0.0))
        assertEquals(40, r.limit)
    }

    @Test fun twoWayRoadUsesVehicleDirection() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, tags = mapOf("maxspeed:forward" to "60", "maxspeed:backward" to "40")))
        assertEquals(60, drive(roads, east(0.0)).limit)
        val west = (0 until 6).map { fix(400.0 - it * 12, 0.0, 270f, 1000L * (it + 1)) }
        assertEquals(40, drive(roads, west).limit)
    }

    @Test fun oppositeCarriagewayIsRejected() {
        val roads = listOf(
            road(1, 0 to 0, 500 to 0, tags = limit(60) + ("oneway" to "yes")),
            road(2, 500 to 12, 0 to 12, tags = limit(40) + ("oneway" to "yes")),
        )
        val r = drive(roads, east(5.0, acc = 10f))
        assertEquals(1L, r.roadId)
        assertEquals(60, r.limit)
    }

    @Test fun mainRoadIsKeptPastAForkingSideRoad() {
        val roads = listOf(
            road(1, 0 to 0, 100 to 0, tags = limit(60)), road(2, 100 to 0, 500 to 0, tags = limit(60)),
            road(3, 100 to 0, 300 to 70, tags = limit(30)),
        )
        val r = drive(roads, (0 until 20).map { fix(20.0 + it * 12, 0.0, 90f, 1000L * (it + 1)) })
        assertEquals(60, r.limit)
        assertEquals(2L, r.roadId)
    }

    @Test fun limitChangesAfterTwoConsistentFixes() {
        val roads = listOf(road(1, 0 to 0, 100 to 0, tags = limit(60)), road(2, 100 to 0, 600 to 0, tags = limit(40)))
        val m = RoadMatcher()
        val s = LimitStabilizer()
        val seen = (0 until 25).map { i ->
            val f = fix(10.0 + i * 12, 0.0, 90f, 1000L * (i + 1))
            s.push(evaluate(m.match(f, roads), f, osm, now, 0)).limit
        }
        assertEquals(60, seen[4])
        assertEquals(40, seen.last())
        // không nhấp nháy: chỉ đổi từ 60 sang 40 một lần (cho phép một đoạn chuyển tiếp chưa chắc)
        assertTrue(seen.filterNotNull().zipWithNext().count { it.first != it.second } == 1)
    }

    @Test fun poorGpsNeverAlerts() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, tags = limit(60)))
        assertNull(drive(roads, east(0.0, acc = 35f)).alertLimit)
        val bad = drive(roads, east(0.0, acc = 80f))
        assertNull(bad.limit)
        assertEquals(Confidence.UNKNOWN, bad.confidence)
    }

    @Test fun unknownHeadingIsOnlyLowConfidence() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, tags = limit(60)))
        val r = drive(roads, (1..4).map { fix(100.0, 0.0, null, 1000L * it, spd = 0f) })
        assertEquals(Confidence.LOW, r.confidence)
        assertNull(r.alertLimit)
    }

    @Test fun stoppingKeepsLastHeading() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, tags = limit(60)))
        val stopped = (7..10).map { fix(60.0, 0.0, 10f, 1000L * it, spd = 0f) }   // hướng rác khi đứng yên
        assertEquals(60, drive(roads, east(0.0) + stopped).alertLimit)
    }

    @Test fun maxspeedParsing() {
        assertEquals(60, parseMaxspeed("60"))
        assertEquals(50, parseMaxspeed("50 km/h"))
        assertEquals(48, parseMaxspeed("30 mph"))
        for (bad in listOf(null, "", "none", "VN:urban", "50;60", "walk")) assertNull(bad, parseMaxspeed(bad))
    }

    @Test fun conditionalLimits() {
        val t = mapOf("maxspeed" to "60", "maxspeed:conditional" to "40 @ (22:00-05:00)")
        assertEquals(TagLimit(40), tagLimit(t, 1, 23 * 60))
        assertEquals(TagLimit(60), tagLimit(t, 1, 12 * 60))
        assertTrue(tagLimit(t + ("maxspeed:conditional" to "40 @ wet"), 1, 0).unsure)
    }

    @Test fun providerPriorityAndConflictAreRecorded() {
        val r = road(1, 0 to 0, 500 to 0, tags = limit(60))
        val gofaMock = GofaSpeedLimitProvider(GofaClient { _, _ -> 50 })
        val out = resolveClaims(listOf(OsmSpeedLimitProvider(), gofaMock), r, 1, now, 0)
        assertEquals(50, out.claim!!.value)
        assertEquals("GOFA", out.claim!!.source)
        assertNotNull(out.conflict)
        val same = resolveClaims(listOf(OsmSpeedLimitProvider(), GofaSpeedLimitProvider(GofaClient { _, _ -> 60 })), r, 1, now, 0)
        assertNull(same.conflict)
        // GOFA chưa được cấp quyền: không trả dữ liệu
        assertNull(GofaSpeedLimitProvider().claim(r, 1, now, 0))
    }

    @Test fun veryOldDataIsLowConfidence() {
        val roads = listOf(road(1, 0 to 0, 500 to 0, at = now - 200L * 86_400_000L, tags = limit(60)))
        assertEquals(Confidence.LOW, drive(roads, east(0.0)).confidence)
    }

    private fun store() = RoadStore(File(tmp.root, "roads"))
    private val cell = Cell.of(21.0200, 105.8200)

    @Test fun offlineCacheSurvivesRestart() {
        val saved = road(7, 0 to 0, 500 to 0, tags = limit(60) + ("name" to "Đường Láng"))
        store().save(cell, listOf(saved), now)
        val again = store()          // đối tượng mới = khởi động lại, không có mạng
        val roads = again.roadsNear(lat(0.0), lon(10.0))!!.toList()
        assertEquals("Đường Láng", roads[0].name)
        assertEquals(now, roads[0].fetchedAt)
        assertEquals(lat(0.0), roads[0].lat[0], 1e-6)
        assertEquals(60, drive(roads, east(0.0)).limit)
    }

    @Test fun missingAreaIsUnknownNotGuessed() {
        assertNull(store().roadsNear(lat(0.0), lon(0.0)))
    }

    @Test fun corruptFileIsDroppedAndRefetched() {
        val s = store()
        s.save(cell, listOf(road(1, 0 to 0, 500 to 0)), now)
        File(tmp.root, "roads/" + cell.fileName).writeText("hỏng")
        assertNull(s.read(cell))
        assertTrue(cell in cellsToFetch(s, lat(0.0), lon(0.0), null, now))
    }

    @Test fun failedUpdateResponseIsNotStored() {
        assertNull(parseOverpassWays("""{"remark":"runtime error: timeout","elements":[]}""", now))
        val ok = parseOverpassWays(
            """{"elements":[{"type":"way","id":5,"geometry":[{"lat":21.0,"lon":105.8},{"lat":21.001,"lon":105.8}],
            "tags":{"highway":"trunk","maxspeed":"80","surface":"asphalt"}}]}""", now)!!
        assertEquals(5L, ok[0].id)
        assertNull(ok[0].tags["surface"])
    }

    @Test fun fetchesOnlyMissingOrExpiredCells() {
        val s = store()
        assertEquals(cell, cellsToFetch(s, lat(0.0), lon(0.0), 90.0, now).first())
        s.save(cell, emptyList(), now)
        assertTrue(cell !in cellsToFetch(s, lat(0.0), lon(0.0), null, now))
        assertTrue(cell in cellsToFetch(s, lat(0.0), lon(0.0), null, now + 31L * 86_400_000L))
    }

    @Test fun queryIncludesRoadsWithoutMaxspeed() {
        assertTrue("maxspeed" !in cellQuery(cell))
        assertTrue("residential" in cellQuery(cell))
    }

    @Test fun onlyConfidentResultsCanAlert() {
        assertNull(LimitInfo(limit = 50, confidence = Confidence.LOW).alertLimit)
        assertTrue(!overLimit(90, LimitInfo(limit = 50, confidence = Confidence.LOW).alertLimit))
        assertTrue(overLimit(90, LimitInfo(limit = 50, confidence = Confidence.MEDIUM).alertLimit))
    }
}
