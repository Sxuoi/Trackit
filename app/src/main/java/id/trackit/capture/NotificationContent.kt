package id.trackit.capture

import id.trackit.core.SourceApps

private const val SHELL_PACKAGE = "com.android.shell"

internal fun acceptsPackage(packageName: String, debug: Boolean): Boolean =
    if (packageName == SHELL_PACKAGE) debug else SourceApps.find(packageName) != null

/**
 * The source app's package, or null when the notification must be ignored. Debug builds let the adb shell imitate
 * a source through the tag, e.g. "id.dana#1": Android keeps the tag when it hides a notification's title and text.
 */
internal fun resolveSource(packageName: String, tag: String?, disabledPackages: Set<String>, debug: Boolean): String? {
    if (!acceptsPackage(packageName, debug)) return null
    val source = if (packageName == SHELL_PACKAGE) tag?.substringBefore('#') else packageName
    return source?.takeIf { SourceApps.find(it) != null && it !in disabledPackages }
}

internal fun notificationText(
    big: CharSequence?,
    short: CharSequence?,
    lines: Array<out CharSequence?>?,
    newestMessage: CharSequence?,
): String {
    val expanded = big?.toString()?.takeUnless { it.isBlank() }
    val compact = short?.toString()?.takeUnless { it.isBlank() }
    val body = when {
        expanded != null -> mergeText(expanded, compact)
        compact != null -> compact
        else -> lines.orEmpty().filterNotNull().joinToString("\n")
    }
    return mergeText(body, newestMessage?.toString())
}

private fun mergeText(first: String, second: String?): String {
    if (second.isNullOrBlank()) return first
    if (first.isBlank()) return second
    if (first.includesText(second.trim())) return first
    if (second.includesText(first.trim())) return second
    val additional = second.lineSequence().filterNot { first.includesText(it.trim()) }.joinToString("\n")
    return if (additional.isBlank()) first else "$first\n$additional"
}

private fun String.includesText(part: String): Boolean {
    if (part.endsWith("…") || part.endsWith("...")) {
        return contains(part.removeSuffix("…").removeSuffix("...").trimEnd())
    }
    if (!contains(part)) return false
    // A complete amount can also be the prefix of a different amount, e.g. Rp1.000 and Rp1.000.000.
    if (part.lastOrNull()?.isDigit() != true) return true
    return Regex("""${Regex.escape(part)}(?![.,]?\d)""").containsMatchIn(this)
}
