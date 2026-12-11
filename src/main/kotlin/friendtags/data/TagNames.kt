package friendtags.data

import java.util.Locale

object TagNames {
    const val MAX_LENGTH = 32

    // Letters (any language), digits, spaces and _ . + - :
    // Commas are left out because tags are shown as "(tag1, tag2)".
    private val ALLOWED = Regex("[\\p{L}\\p{N} _.+:-]+")
    private val SPACES = Regex("\\s+")

    /**
     * Returns the tag in lowercase with single spaces, or null if it is empty,
     * too long or has other characters.
     */
    fun normalize(input: String): String? {
        val tag = input.trim().replace(SPACES, " ").lowercase(Locale.ROOT)
        return tag.takeIf { it.length in 1..MAX_LENGTH && ALLOWED.matches(it) }
    }

    const val SHORT_RULES = "Use letters, digits, spaces and _ . + - : (max $MAX_LENGTH)"
    const val RULES = "Tags can use letters, digits, spaces and _ . + - : (up to $MAX_LENGTH characters)."
}
