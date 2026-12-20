package id.trackit.data

import id.trackit.core.Direction
import id.trackit.core.SourceApps
import kotlin.math.abs

internal data class DuplicateCandidate(
    val id: Long,
    val amountIdr: Long,
    val direction: Direction,
    val sourcePackage: String,
    val notificationKey: String,
    val title: String,
    val text: String,
    val occurredAtMillis: Long,
    val duplicateOfId: Long?,
    val hasDuplicateFromIncomingPackage: Boolean,
)

internal class DuplicateMatcher(
    private val amountIdr: Long,
    private val direction: Direction,
    private val sourcePackage: String,
    private val notificationKey: String,
    private val title: String,
    private val text: String,
    private val occurredAtMillis: Long,
) {
    private val family = SourceApps.find(sourcePackage)?.family
    val earliest = occurredAtMillis.coerceAtLeast(Long.MIN_VALUE + SIBLING_WINDOW) - SIBLING_WINDOW
    val latest = occurredAtMillis.coerceAtMost(Long.MAX_VALUE - SIBLING_WINDOW) + SIBLING_WINDOW

    fun findOriginal(candidates: List<DuplicateCandidate>): Long? =
        candidates.asSequence()
            .filter(::matches)
            // An exact repost is stronger evidence than a nearby sibling notification.
            .minWithOrNull(
                compareBy<DuplicateCandidate> { it.sourcePackage != sourcePackage }
                    .thenBy { abs(it.occurredAtMillis - occurredAtMillis) }
                    .thenBy { it.id },
            )?.id

    private fun matches(candidate: DuplicateCandidate): Boolean {
        if (candidate.duplicateOfId != null || candidate.amountIdr != amountIdr ||
            candidate.direction != direction || candidate.occurredAtMillis !in earliest..latest
        ) return false

        if (candidate.sourcePackage == sourcePackage) {
            return candidate.notificationKey == notificationKey &&
                candidate.title == title && candidate.text == text &&
                abs(candidate.occurredAtMillis - occurredAtMillis) <= REPOST_WINDOW
        }
        return !candidate.hasDuplicateFromIncomingPackage && family != null &&
            SourceApps.find(candidate.sourcePackage)?.family == family
    }

    private companion object {
        const val REPOST_WINDOW = 60_000L
        const val SIBLING_WINDOW = 180_000L
    }
}
