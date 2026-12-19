package ir.khamooshi.app.unlock

/** Pure rules for the emergency unlock. */
object UnlockRules {
    const val MIN_REASON_LENGTH = 40
    const val UNLOCK_MINUTES = 10L
    const val WARNING_BEFORE_END_MS = 60_000L

    /**
     * Wait before the next unlock tonight. The first wait is [base] minutes (5 unless the user
     * changed it), the second twice that and the third and later four times.
     */
    fun waitMinutes(unlocksSoFarTonight: Int, base: Int = 5): Int {
        val b = base.coerceAtLeast(1)
        return when {
            unlocksSoFarTonight <= 0 -> b
            unlocksSoFarTonight == 1 -> b * 2
            else -> b * 4
        }
    }

    sealed interface ReasonCheck {
        data object Ok : ReasonCheck
        data class TooShort(val length: Int) : ReasonCheck
        data object Repetitive : ReasonCheck
        data object SameAsBefore : ReasonCheck
    }

    /** Length as the user sees it: trimmed, with runs of spaces counted once. */
    fun visibleLength(text: String): Int = text.trim().replace(Regex("\\s+"), " ").length

    fun checkReason(text: String, previousNormalized: Set<String>): ReasonCheck {
        val length = visibleLength(text)
        if (length < MIN_REASON_LENGTH) return ReasonCheck.TooShort(length)
        if (isRepetitive(text)) return ReasonCheck.Repetitive
        if (normalize(text) in previousNormalized) return ReasonCheck.SameAsBefore
        return ReasonCheck.Ok
    }

    /** Runs like "ههههه" or text made of very few different letters. */
    fun isRepetitive(text: String): Boolean {
        val letters = normalize(text)
        if (Regex("(.)\\1{3,}").containsMatchIn(letters)) return true
        if (letters.toSet().size < 8) return true
        // The same short chunk copied again and again, like "سلام سلام سلام".
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return words.size >= 4 && words.map { normalize(it) }.toSet().size * 3 <= words.size
    }

    /**
     * Makes typing differences irrelevant: Arabic and Persian ی/ک, half-spaces and spaces, Persian,
     * Arabic and Latin digits, diacritics, tatweel, punctuation and letter case.
     */
    fun normalize(text: String): String = buildString(text.length) {
        for (c in text) {
            val mapped = when (c) {
                'ي', 'ى', 'ئ' -> 'ی'
                'ك' -> 'ک'
                'ۀ', 'ة' -> 'ه'
                'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                'ؤ' -> 'و'
                in '۰'..'۹' -> '0' + (c - '۰')
                in '٠'..'٩' -> '0' + (c - '٠')
                else -> c
            }
            if (mapped.isWhitespace() || mapped in IGNORED || mapped in '\u064B'..'\u065F' || mapped == '\u0670') continue
            append(mapped.lowercaseChar())
        }
    }

    private val IGNORED = setOf(
        '\u200C', '\u200D', '\u200E', '\u200F', '\u00A0', 'ـ',
        '.', '،', ',', ':', '؛', ';', '!', '؟', '?', '«', '»', '"', '\'', '-', '(', ')',
    )

    /** The sentence to type in step 3. [clock] is already formatted, for example "۰۰:۴۸". */
    fun sentence(clock: String, partOfDay: String, appName: String): String =
        "ساعت $clock ${partOfDay}ه و من دارم از خوابم می‌زنم که $appName رو باز کنم."

    fun typedMatches(typed: String, sentence: String): Boolean =
        normalize(typed).isNotEmpty() && normalize(typed) == normalize(sentence)
}
