package vn.navara.launcher

import org.junit.Assert.*
import org.junit.Test

class TripComputerTest {
    private fun spd(v: Float?, src: String = "OBD", st: DataStatus = if (src == "GPS") DataStatus.GPS else DataStatus.REAL_TIME) =
        Reading(v, "km/h", if (v == null) DataStatus.UNAVAILABLE else st, 1, src)

    private fun drive(t: TripComputer, from: Int, to: Int, v: Float?, src: String = "OBD") {
        for (s in from..to) t.tick(s * 1000L, spd(v, src))
    }

    private fun started() = TripComputer().also { it.start(1_000) }

    @Test fun distanceDrivingTimeAndAverage() {
        val t = started()
        drive(t, 0, 360, 60f)           // 6 phút ở 60 km/h
        drive(t, 361, 361, 30f); drive(t, 362, 362, 0f)
        drive(t, 363, 422, 0f)          // đứng yên 1 phút
        val c = t.current!!
        assertEquals(6.0, c.distanceKm, 0.03)
        assertEquals(361_000.0, c.drivingTimeMs.toDouble(), 1500.0)
        assertEquals(422_000L, c.elapsedTimeMs)
        assertEquals(60.0, c.averageSpeedKmh!!, 0.3)
        assertEquals(60.0, c.maxSpeedKmh, 0.0)
        assertEquals("OBD", c.distanceSource)
    }

    @Test fun noSpeedIsUnavailableNotZero() {
        val t = started()
        drive(t, 0, 10, null)
        assertNull(t.speedKmh); assertNull(t.current!!.averageSpeedKmh)
        assertEquals(0L, t.current!!.speedSamples)
    }

    @Test fun staleSpeedIsIgnored() {
        val t = started()
        for (s in 0..10) t.tick(s * 1000L, spd(80f, st = DataStatus.STALE))
        assertEquals(0.0, t.current!!.distanceKm, 0.0)
    }

    @Test fun implausibleJumpsAreRejected() {
        val t = started()
        drive(t, 0, 10, 50f)
        t.tick(11_000, spd(200f)); assertNull(t.speedKmh)
        t.tick(12_000, spd(400f)); assertNull(t.speedKmh)
        drive(t, 13, 20, 50f)
        assertEquals(50.0, t.current!!.maxSpeedKmh, 0.0)
        assertTrue(t.current!!.distanceKm < 0.3)
    }

    @Test fun missingSamplesAndRepeatedTicksDoNotDoubleCount() {
        val t = started()
        t.tick(0, spd(36f)); t.tick(1000, spd(36f)); t.tick(1000, spd(36f))
        assertEquals(0.01, t.current!!.distanceKm, 1e-9)
        t.tick(60_000, spd(36f))        // gián đoạn 59 giây: không bù quãng đường
        assertEquals(0.01, t.current!!.distanceKm, 1e-9)
    }

    @Test fun sourcesAreNotMixedInsideOneSegment() {
        val t = started()
        drive(t, 0, 10, 36f, "OBD"); drive(t, 11, 20, 36f, "GPS")
        val c = t.current!!
        assertEquals(0.10, c.obdKm, 1e-9); assertEquals(0.09, c.gpsKm, 1e-9)
        assertEquals("OBD+GPS", c.distanceSource)
    }

    @Test fun activeTripRecoversWithoutDuplicatingDistance() {
        val a = started()
        drive(a, 0, 100, 36f)
        val b = TripComputer()
        b.restore(a.toJson(savedWallMs = 101_000), wallMs = 161_000)
        assertEquals(a.current!!.distanceKm, b.current!!.distanceKm, 1e-9)
        assertEquals(a.current!!.elapsedTimeMs + 60_000, b.current!!.elapsedTimeMs)
        assertEquals(a.current!!.drivingTimeMs, b.current!!.drivingTimeMs)
        b.tick(5_000_000, spd(36f))     // mẫu đầu sau khi mở lại chỉ làm mốc
        assertEquals(a.current!!.distanceKm, b.current!!.distanceKm, 1e-9)
        // đồng hồ bị lùi: không cộng thời gian âm
        val c = TripComputer(); c.restore(a.toJson(101_000), wallMs = 5_000)
        assertEquals(a.current!!.elapsedTimeMs, c.current!!.elapsedTimeMs)
    }

    @Test fun endSavesHistoryAndResetClears() {
        val t = started()
        drive(t, 0, 10, 36f)
        t.reset(20_000); assertEquals(0.0, t.current!!.distanceKm, 0.0); assertTrue(t.history.isEmpty())
        drive(t, 30, 40, 36f)
        t.end(50_000)
        assertNull(t.current); assertEquals(50_000L, t.history.single().endTime)
        t.start(60_000); t.end(61_000)          // chuyến rỗng không lưu
        assertEquals(1, t.history.size)
        val r = TripComputer(); r.restore(t.toJson(0), 0)
        assertEquals(t.history, r.history)
    }

    @Test fun tripContinuesWhenDataIsLost() {
        val t = started()
        drive(t, 0, 10, 36f); drive(t, 11, 600, null)
        assertNotNull(t.current); assertTrue(t.history.isEmpty())
    }

    @Test(expected = Exception::class) fun corruptFileThrows() { TripComputer().restore("{oops", 0) }
}
