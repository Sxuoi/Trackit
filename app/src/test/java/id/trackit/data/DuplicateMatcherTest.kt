package id.trackit.data

import id.trackit.core.Direction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DuplicateMatcherTest {
    private val original = DuplicateCandidate(
        id = 11L,
        amountIdr = 5_000_000_000L,
        direction = Direction.OUT,
        sourcePackage = "com.gojek.gopay",
        notificationKey = "key",
        title = "title",
        text = "body",
        occurredAtMillis = 1_700_000_000_000L,
        duplicateOfId = null,
        hasDuplicateFromIncomingPackage = false,
    )
    private val sibling = original.copy(
        id = 22L,
        sourcePackage = "com.gojek.app",
        notificationKey = "another key",
        title = "another title",
        text = "another body",
    )

    private fun matcher(incoming: DuplicateCandidate = original) = DuplicateMatcher(
        incoming.amountIdr, incoming.direction, incoming.sourcePackage, incoming.notificationKey,
        incoming.title, incoming.text, incoming.occurredAtMillis,
    )

    @Test
    fun repostWindowIsInclusiveInEitherTimeOrder() {
        for (delta in listOf(-60_000L, 0L, 60_000L)) {
            val candidate = original.copy(occurredAtMillis = original.occurredAtMillis + delta)
            assertEquals(original.id, matcher().findOriginal(listOf(candidate)))
        }
        for (delta in listOf(-60_001L, 60_001L)) {
            val candidate = original.copy(occurredAtMillis = original.occurredAtMillis + delta)
            assertNull(matcher().findOriginal(listOf(candidate)))
        }
    }

    @Test
    fun samePackageRequiresExactKeyTitleAndBody() {
        val distinct = listOf(
            original.copy(notificationKey = "second payment"),
            original.copy(title = "Title"),
            original.copy(text = "body "),
            original.copy(title = "titl", text = "ebody"),
        )
        assertNull(matcher().findOriginal(distinct))
    }

    @Test
    fun siblingWindowIsInclusiveInEitherTimeOrderRegardlessOfContent() {
        for (delta in listOf(-180_000L, 0L, 180_000L)) {
            val candidate = sibling.copy(occurredAtMillis = original.occurredAtMillis + delta)
            assertEquals(sibling.id, matcher().findOriginal(listOf(candidate)))
        }
        for (delta in listOf(-180_001L, 180_001L)) {
            val candidate = sibling.copy(occurredAtMillis = original.occurredAtMillis + delta)
            assertNull(matcher().findOriginal(listOf(candidate)))
        }
    }

    @Test
    fun bothRulesRequireMatchingAmountDirectionAndOriginal() {
        for (candidate in listOf(original, sibling)) {
            assertNull(
                matcher().findOriginal(
                    listOf(
                        candidate.copy(amountIdr = original.amountIdr + 1),
                        candidate.copy(direction = Direction.IN),
                        candidate.copy(duplicateOfId = 8L),
                    ),
                ),
            )
        }
        assertNull(matcher().findOriginal(emptyList()))
    }

    @Test
    fun unrelatedAppsCannotMatchEvenWithIdenticalContentAndKey() {
        assertNull(matcher().findOriginal(listOf(original.copy(sourcePackage = "ovo.id"))))
        assertNull(
            matcher(original.copy(sourcePackage = "unknown.a"))
                .findOriginal(listOf(original.copy(sourcePackage = "unknown.b"))),
        )
    }

    @Test
    fun siblingMatchUsesSourceRegistryInBothDirections() {
        val bca = original.copy(sourcePackage = "com.bca")
        val myBca = sibling.copy(sourcePackage = "com.bca.mybca.omni.android")
        assertEquals(bca.id, matcher(myBca).findOriginal(listOf(bca)))
        assertEquals(myBca.id, matcher(bca).findOriginal(listOf(myBca)))
    }

    @Test
    fun twoEqualPaymentsCanEachAcceptOneSibling() {
        val second = original.copy(
            id = 12L, notificationKey = "second", occurredAtMillis = original.occurredAtMillis + 5_000,
        )
        assertNull(matcher(second).findOriginal(listOf(original)))
        assertEquals(original.id, matcher(sibling).findOriginal(listOf(second, original)))
        val paired = original.copy(hasDuplicateFromIncomingPackage = true)
        val nextSibling = sibling.copy(notificationKey = "second sibling")
        assertEquals(second.id, matcher(nextSibling).findOriginal(listOf(paired, second)))
        assertNull(matcher(nextSibling).findOriginal(listOf(paired)))
    }

    @Test
    fun sameAppRepostsDoNotUseTheSiblingLimit() {
        val reposted = original.copy(hasDuplicateFromIncomingPackage = true)
        assertEquals(original.id, matcher().findOriginal(listOf(reposted)))
    }

    @Test
    fun exactRepostWinsOverCloserSiblingAndTiesUseLowestId() {
        val repost = original.copy(occurredAtMillis = original.occurredAtMillis - 59_000)
        assertEquals(repost.id, matcher().findOriginal(listOf(sibling, repost)))
        val tie = sibling.copy(id = 2L)
        assertEquals(tie.id, matcher().findOriginal(listOf(sibling, tie)))
        assertEquals(tie.id, matcher().findOriginal(listOf(tie, sibling)))
    }

    @Test
    fun extremeTimestampsCannotWrapIntoTheMatchWindow() {
        val first = original.copy(occurredAtMillis = Long.MIN_VALUE)
        val last = sibling.copy(occurredAtMillis = Long.MAX_VALUE)
        assertEquals(Long.MIN_VALUE, matcher(first).earliest)
        assertEquals(Long.MAX_VALUE, matcher(last).latest)
        assertNull(matcher(first).findOriginal(listOf(last)))
        assertNull(matcher(last).findOriginal(listOf(first)))
    }
}
