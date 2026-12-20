package id.trackit.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationContentTest {
    @Test
    fun onlyEnabledSourceAppsAreAccepted() {
        assertEquals("id.dana", resolveSource("id.dana", null, emptySet(), false))
        assertEquals("ovo.id", resolveSource("ovo.id", "id.dana#1", emptySet(), true))
        assertNull(resolveSource("id.dana", null, setOf("id.dana"), true))
        assertNull(resolveSource("id.dana.copy", "id.dana#1", emptySet(), true))
    }

    @Test
    fun onlyDebugShellCanImitateAnEnabledSource() {
        val shell = "com.android.shell"
        assertEquals("id.dana", resolveSource(shell, "id.dana#1", emptySet(), true))
        assertNull(resolveSource(shell, "id.dana#1", emptySet(), false))
        assertNull(resolveSource(shell, "id.dana#1", setOf("id.dana"), true))
        for (tag in listOf(null, "", "#1", "chat", "id.dana.fake#1", "ID.DANA#1", "com.android.shell#1")) {
            assertNull(resolveSource(shell, tag, emptySet(), true))
        }
    }

    @Test
    fun expandedBodyRetainsDistinctShortTextWithoutRepeatingPreviews() {
        val big = StringBuilder("Pembayaran berhasil Rp25.000")
        for (preview in listOf("Pembayaran berhasil", "Pembayaran…", "berhasil", big.toString())) {
            assertEquals(big.toString(), notificationText(big, preview, null, null))
        }
        assertEquals(
            "$big\nToko Kopi",
            notificationText(big, StringBuilder("Toko Kopi"), arrayOf("older"), null),
        )
    }

    @Test
    fun sharedLinesAppearOnceAndConflictingAmountsReachParser() {
        assertEquals(
            "Pembayaran\nRp1.000\nToko Kopi",
            notificationText("Pembayaran\nRp1.000", "Rp1.000\nToko Kopi", null, null),
        )
        assertEquals(
            "Rp1.000.000\nRp1.000",
            notificationText("Rp1.000.000", "Rp1.000", null, null),
        )
        assertEquals("Rp10\nRp100", notificationText("Rp10", "Rp100", null, null))
    }

    @Test
    fun blankFieldsFallBackToShortThenLinesAndNewestMessage() {
        val lines = arrayOf(StringBuilder("satu"), StringBuilder("dua"))
        assertEquals("short", notificationText(" ", "short", lines, null))
        assertEquals("satu\ndua", notificationText(null, " ", lines, null))
        assertEquals("new", notificationText(null, null, null, StringBuilder("new")))
        assertEquals("new", notificationText(null, "new", null, "new"))
        assertEquals("paid\nnew", notificationText("paid", null, null, "new"))
        assertEquals("", notificationText(null, null, null, null))
    }
}
