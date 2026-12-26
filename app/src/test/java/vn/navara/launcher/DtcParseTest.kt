package vn.navara.launcher

import org.junit.Assert.*
import org.junit.Test

class DtcParseTest {
    private fun codes(raw: String, svc: Int = 0x03, can: Boolean? = null) = Dtc.parse(raw, svc, can).codes

    @Test fun decodesAllFourFamilies() {
        assertEquals("P0133", Dtc.decode(0x01, 0x33))
        assertEquals("C0300", Dtc.decode(0x43, 0x00))
        assertEquals("B0001", Dtc.decode(0x80, 0x01))
        assertEquals("U0100", Dtc.decode(0xC1, 0x00))
        assertEquals("P3FFF", Dtc.decode(0x3F, 0xFF))
    }

    @Test fun canTwoCodes() = assertEquals(listOf("P0133", "P0134"), codes("43 02 01 33 01 34 00", can = true))
    @Test fun canNoCodes() = assertEquals(emptyList<String>(), codes("43 00", can = true))

    @Test fun canMultiFrame() = assertEquals(
        listOf("P0133", "P0134", "P0135", "P0136"),
        codes("00A\r0:430401330134\r1:01350136AAAAAA\r", can = true))

    @Test fun incompleteMultiFrameIsNotEmptyList() = assertNull(codes("00A\r0:430401330134\r", can = true))

    // Giao thức cũ: không có byte đếm, mỗi dòng 3 cặp, nhiều dòng
    @Test fun legacyLines() = assertEquals(
        listOf("P0133", "P0171", "P0300", "C0300"),
        codes("43 01 33 01 71 03 00\r43 43 00 00 00 00 00\r", can = false))

    @Test fun pendingAndPermanentHeaders() {
        assertEquals(listOf("P0420"), codes("47 01 04 20", 0x07, true))
        assertEquals(listOf("P0420"), codes("4A 01 04 20", 0x0A, true))
    }

    // Không trả lời / lỗi KHÔNG được hiểu là "không có mã lỗi"
    @Test fun failuresAreNotEmpty() {
        for (r in listOf("NO DATA", "UNABLE TO CONNECT", "CAN ERROR", "?", "", "7F 07 11"))
            assertNull(r, codes(r))
    }

    @Test fun descriptionFallsBackByFamily() {
        assertTrue(Dtc.describe("P0300").contains("Bỏ máy"))
        assertTrue(Dtc.describe("P1234").contains("hãng"))
        assertTrue(Dtc.describe("B0001").startsWith("Thân xe"))
    }
}
