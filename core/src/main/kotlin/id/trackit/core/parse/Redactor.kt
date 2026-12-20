package id.trackit.core.parse

internal val security = Regex(
    """(?i)\b(?:otp|pin|m-?pin|cvv|cvc|passcode|password|kata sandi|one[ -]time (?:password|code|pin)|""" +
        """verifikasi|verification|kode (?:rahasia|akses|keamanan|autentikasi|login|aktivasi)|security|""" +
        """keamanan|login|log in|sensitive notification content hidden|konten notifikasi sensitif disembunyikan)\b"""
)

object Redactor {
    private const val MONTH = "(?:jan(?:uari|uary)?|feb(?:ruari|ruary)?|mar(?:et|ch)?|apr(?:il)?|mei|may|" +
        "jun[ie]?|jul[ie]?|agu(?:stus)?|aug(?:ust)?|sep(?:tember)?|okt(?:ober)?|oct(?:ober)?|" +
        "nov(?:ember)?|des(?:ember)?|dec(?:ember)?)"
    private val dateOrTime = Regex(
        """(?i)(?<!\d)(?:\d{1,2}[- ]$MONTH[- ]\d{4}|$MONTH \d{1,2},? \d{4}|""" +
            """\d{4}[-/.]\d{1,2}[-/.]\d{1,2}|\d{1,2}[-/.]\d{1,2}[-/.](?:\d{4}|\d{2})|""" +
            """(?:[01]?\d|2[0-3])[:.][0-5]\d(?:[:.][0-5]\d)?)(?!\d)"""
    )
    private val number = Regex("""\+?\d++(?:[ .()\p{Zs}-]{1,3}\d++)*+""")
    private val shortCode = Regex("""(?i)\b[a-z0-9]{4,10}\b""")

    fun redact(text: String): String {
        val sensitive = security.containsMatchIn(text) || text.trim().matches(bareCode)
        // Protect complete spans first so a phone number next to a date cannot absorb its year.
        return buildString(text.length) {
            var start = 0
            for (match in protected.findAll(text)) {
                append(mask(text.substring(start, match.range.first), sensitive))
                append(match.value)
                start = match.range.last + 1
            }
            append(mask(text.substring(start), sensitive))
        }
    }

    private val bareCode = Regex("""\d{4,6}""")
    private val protected = Regex("${currency.pattern}|${dateOrTime.pattern}")

    private fun mask(text: String, sensitive: Boolean): String {
        val masked = number.replace(text) { match ->
            val digits = match.value.filter(Char::isDigit)
            when {
                sensitive && digits.length in 4..8 -> "****"
                digits.length >= 7 -> "****" + digits.takeLast(4)
                else -> match.value
            }
        }
        if (!sensitive) return masked
        return shortCode.replace(masked) {
            if (it.value.any(Char::isDigit) && it.value.any(Char::isLetter)) "****" else it.value
        }
    }
}
