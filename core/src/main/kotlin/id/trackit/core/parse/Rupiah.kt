package id.trackit.core.parse

internal val currency = Regex("""(?i)\b(?:rp\.?|idr)[\s\p{Zs}]*([0-9]++(?:[.,][0-9]++)*+)""")

internal fun wholeRupiah(number: String): Long? {
    if (number.length !in 1..32) return null
    val separator = number.indexOfLast { it == '.' || it == ',' }
    val decimal = separator >= 0 && number.length - separator - 1 in 1..2
    val integer = if (decimal) number.substring(0, separator) else number
    val groups = integer.split('.', ',')
    if (groups.size > 1) {
        val grouping = integer[groups.first().length]
        if (groups.first().length !in 1..3 || groups.drop(1).any { it.length != 3 }) return null
        if (integer.any { !it.isDigit() && it != grouping }) return null
        if (decimal && number[separator] == grouping) return null
    }

    val units = groups.joinToString("").toLongOrNull() ?: return null
    // The first sen digit alone determines half-up rounding for a positive amount.
    if (decimal && number[separator + 1] >= '5') {
        return if (units == Long.MAX_VALUE) null else units + 1
    }
    return units.takeIf { it > 0 }
}
