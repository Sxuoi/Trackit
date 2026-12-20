package id.trackit.data

import id.trackit.core.RawNotification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FingerprintTest {
    private val raw = RawNotification("ovo.id", "Caf\u00e9", "body\n\uD83D\uDCB3", 1_700_000_000_123L)

    @Test
    fun matchesStableSha256WithUtf8ByteLengthsAndBigEndianTime() {
        assertEquals(
            "c5ae33e93afb0aeb2668e9ee77f07b9f57684236e05f8dbd6bd11393269c055f",
            notificationFingerprint("key|42", raw),
        )
    }

    @Test
    fun everyInputParticipatesInTheFingerprint() {
        val baseline = notificationFingerprint("key", raw)
        assertEquals(baseline, notificationFingerprint("key", raw.copy()))
        assertNotEquals(baseline, notificationFingerprint("Key", raw))
        for (changed in listOf(
            raw.copy(packageName = "id.dana"),
            raw.copy(title = "Cafe"),
            raw.copy(text = raw.text + " "),
            raw.copy(postedAtMillis = raw.postedAtMillis + 1),
            raw.copy(postedAtMillis = raw.postedAtMillis + (1L shl 32)),
        )) {
            assertNotEquals(baseline, notificationFingerprint("key", changed))
        }
    }

    @Test
    fun fieldBoundariesSurviveEmptyValuesAndEmbeddedDelimiters() {
        for (separator in listOf("", "|", "\u0000", "\n")) {
            assertNotEquals(
                notificationFingerprint("key", raw.copy(title = "a" + separator + "b", text = "")),
                notificationFingerprint("key", raw.copy(title = "a", text = "b" + separator)),
            )
            assertNotEquals(
                notificationFingerprint("k", raw.copy(packageName = "a" + separator + "b")),
                notificationFingerprint("b" + separator + "k", raw.copy(packageName = "a")),
            )
        }
    }
}
