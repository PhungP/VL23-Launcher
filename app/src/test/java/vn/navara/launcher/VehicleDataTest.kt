package vn.navara.launcher

import org.junit.Assert.*
import org.junit.Test

class VehicleDataTest {
    private fun sample(k: String, v: Float, at: Long) = k to PidSample(v, at, PidTtl.of(k), "OBD")
    private fun snap(obd: Map<String, PidSample>, now: Long) =
        Snapshots.build(RawInputs(obd, null, true, false, false, 0, 0L, emptyMap(), true), now)

    @Test fun onePidAnsweringDoesNotRefreshAnother() {
        val obd = mapOf(sample("coolant", 90f, 1_000), sample("rpm", 1500f, 21_000), sample("speed", 40f, 21_000))
        val s = snap(obd, 21_500)
        assertEquals(DataStatus.REAL_TIME, s.rpm.status)
        assertEquals(DataStatus.STALE, s.coolant.status)
        assertFalse(s.coolant.trusted)
    }

    @Test fun missingPidIsUnavailableNotZero() {
        val s = snap(mapOf(sample("rpm", 1500f, 0)), 100)
        assertNull(s.coolant.value); assertNull(s.speed.value)
    }

    @Test fun staleCoolantRaisesNothingWhileRpmStaysFresh() {
        val e = AlertEngine()
        var t = 100_000L
        val raised = ArrayList<Alert>()
        while (t <= 140_000) {
            // nhiệt độ nguy hiểm đọc một lần duy nhất ở t = -20 s, vòng tua vẫn về đều
            raised += e.evaluate(snap(mapOf(sample("coolant", 130f, 80_000), sample("rpm", 1500f, t)), t)); t += 1000
        }
        assertTrue(raised.none { it.kind == AlertKind.ENGINE_TEMP_CRIT })
    }

    @Test fun staleGapDoesNotCountTowardsClearingAlert() {
        val e = AlertEngine()
        fun at(t: Long, v: Float, age: Long = 0) = e.evaluate(snap(mapOf(sample("coolant", v, t - age)), t))
        fun warn() = e.active.count { it.kind == AlertKind.ENGINE_TEMP_WARN }
        for (t in 100_000L..105_000L step 1000) at(t, 108f)
        at(106_000, 90f)                                    // bắt đầu đếm để tắt
        for (t in 107_000L..130_000L step 1000) at(t, 90f, age = 60_000)   // mất dữ liệu
        at(131_000, 90f)
        assertEquals(1, warn())                   // phải bình thường liên tục 3 giây mới tắt
        for (t in 132_000L..134_000L step 1000) at(t, 90f)
        assertEquals(0, warn())
    }

    @Test fun linkTransitions() {
        var l = ObdLink.DISCONNECTED.on(ObdEvent.START)
        assertEquals(ObdLink.CONNECTING, l)
        l = l.on(ObdEvent.ADAPTER_OPENED); assertEquals(ObdLink.ADAPTER_CONNECTED, l)
        l = l.on(ObdEvent.ECU_INIT); assertEquals(ObdLink.ECU_INIT, l)
        assertEquals(ObdLink.ECU_INIT, l.on(ObdEvent.DATA_EXPIRED))
        l = l.on(ObdEvent.DATA); assertEquals(ObdLink.DATA, l)
        l = l.on(ObdEvent.DATA_EXPIRED); assertEquals(ObdLink.STALE, l)
        l = l.on(ObdEvent.DATA); assertEquals(ObdLink.DATA, l)
        l = l.on(ObdEvent.LINK_LOST); assertEquals(ObdLink.RECONNECTING, l)
        l = l.on(ObdEvent.BT_UNAVAILABLE); assertEquals(ObdLink.ERROR, l)
        assertEquals(ObdLink.ADAPTER_CONNECTED, l.on(ObdEvent.ADAPTER_OPENED))
    }

    @Test fun manualDisconnectIgnoresLateEvents() {
        val l = ObdLink.DATA.on(ObdEvent.MANUAL_STOP)
        for (e in ObdEvent.values().filter { it != ObdEvent.START }) assertEquals(ObdLink.DISCONNECTED, l.on(e))
        assertEquals(ObdLink.CONNECTING, l.on(ObdEvent.START))
    }

    // ----- PID 0x78: A = mặt nạ cảm biến, B C = cảm biến 1, (256B + C) / 10 - 40 -----
    @Test fun egtMultiFrameReplyIsReassembled() {
        val raw = "00B\r0:41780F177006\r1:4000000000AAAA\r"
        assertEquals(listOf(0x0F, 0x17, 0x70, 0x06, 0x40, 0, 0, 0, 0), ObdManager.parse(raw, "78"))
    }

    @Test fun egtDecodesSensor1AndHonoursSupportBit() {
        ObdManager.applyResponse("78", "41 78 01 17 70 00 00 00 00 00 00", 1000)
        assertEquals(560f, ObdManager.data.value.samples.getValue("egt").value, 0.01f)
        ObdManager.applyResponse("78", "41 78 02 00 00 17 70 00 00 00 00", 2000)   // không có cảm biến 1
        assertEquals(1000L, ObdManager.data.value.samples.getValue("egt").atMs)
    }

    @Test fun onlyValidResponsesUpdateTimestamp() {
        ObdManager.applyResponse("05", "41 05 82", 1000)
        ObdManager.applyResponse("0F", "41 0F 50", 9000)
        ObdManager.applyResponse("05", "41 05 00", 9000)      // 0 = không có dữ liệu
        ObdManager.applyResponse("05", "NO DATA", 9500)
        val s = ObdManager.data.value.samples
        assertEquals(1000L, s.getValue("coolant").atMs)
        assertEquals(9000L, s.getValue("iat").atMs)
    }

    @Test fun expiredValuesLeaveDisplayFieldsButKeepSample() {
        val d = ObdData(coolant = 90, volt = 13.8f, ex = mapOf("coolant" to 90f, "oil" to 80f),
            samples = mapOf(sample("coolant", 90f, 0), sample("volt", 13.8f, 20_000), sample("oil", 80f, 0)))
        val e = d.expired(20_000)
        assertNull(e.coolant); assertEquals(13.8f, e.volt)
        assertEquals(setOf("oil"), e.ex.keys)       // oil hỏi thưa nên hạn dài hơn
        assertTrue("coolant" in e.samples)
    }

    @Test fun healthShowsUnsupportedStaleAndUnavailable() {
        val d = ObdData(link = ObdLink.DATA, supportedPids = setOf("05", "0C", "0D", "04"),
            samples = mapOf(sample("coolant", 90f, 1_000), sample("rpm", 800f, 31_000)))
        val h = VehicleHealth.build(d, 31_000)
        val (volt, coolant, iat, load) = h.metrics
        assertEquals(DataStatus.STALE, coolant.reading.status); assertTrue(coolant.statusText().contains("30 giây"))
        assertEquals(DataStatus.UNSUPPORTED, iat.reading.status); assertEquals("—", iat.valueText())
        assertEquals(DataStatus.UNAVAILABLE, load.reading.status); assertEquals("—", load.valueText())
        assertEquals("—", volt.valueText())
        assertTrue(h.ecuResponding)
        assertFalse(VehicleHealth.build(d.copy(link = ObdLink.ADAPTER_CONNECTED), 31_000).ecuResponding)
    }

    @Test fun healthWithNoDataAtAll() {
        val h = VehicleHealth.build(ObdData(), 1000)
        assertEquals(ObdLink.DISCONNECTED, h.connectionState)
        assertTrue(h.metrics.all { it.valueText() == "—" && it.reading.status == DataStatus.UNAVAILABLE })
    }

    @Test fun coreDataGoingSilentMarksLinkStale() {
        ObdManager.applyResponse("0C", "41 0C 1A F8", 500_000)
        ObdManager.applyResponse("0D", "41 0D 30", 500_000)
        ObdManager.refreshState(501_000)
        assertEquals(ObdLink.DISCONNECTED, ObdManager.data.value.link)   // chưa START: không tự nhảy sang DATA
        assertEquals(ObdManager.OK, ObdManager.data.value.status)
        ObdManager.refreshState(510_000)
        assertEquals(1726, ObdManager.data.value.rpm)                    // không biến thành 0
    }

    @Test fun rpmIsAskedAgainAfterEveryTwoOtherRequests() {
        assertEquals(listOf("rpm", "spd", "rpm", "map", "iat", "rpm", "x"), ObdManager.interleaveRpm(listOf("rpm", "spd", "map", "iat", "x")))
        assertEquals(listOf("rpm", "spd"), ObdManager.interleaveRpm(listOf("rpm", "spd")))
    }

    @Test fun onlySingleFramePidsUseTheQuickForm() {
        assertEquals("010C1", ObdManager.pidCommand("0C", true))
        assertEquals("010C", ObdManager.pidCommand("0C", false))
        assertEquals("0178", ObdManager.pidCommand("78", true))
    }
}
